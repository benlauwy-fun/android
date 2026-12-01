package com.x8bit.bitwarden.ui.auth.feature.removepassword

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.bitwarden.data.repository.model.Environment
import com.bitwarden.network.model.OrganizationType
import com.bitwarden.ui.platform.base.BaseViewModelTest
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.asText
import com.x8bit.bitwarden.data.auth.datasource.disk.model.OnboardingStatus
import com.x8bit.bitwarden.data.auth.repository.AuthRepository
import com.x8bit.bitwarden.data.auth.repository.model.LeaveOrganizationResult
import com.x8bit.bitwarden.data.auth.repository.model.RemovePasswordResult
import com.x8bit.bitwarden.data.auth.repository.model.UserState
import com.x8bit.bitwarden.data.auth.repository.model.createMockOrganization
import com.x8bit.bitwarden.data.platform.manager.model.FirstTimeState
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class RemovePasswordViewModelTest : BaseViewModelTest() {
    private val mutableUserStateFlow = MutableStateFlow<UserState?>(DEFAULT_USER_STATE)
    private val authRepository: AuthRepository = mockk {
        every { userStateFlow } returns mutableUserStateFlow
        every { logout(reason = any()) } just runs
    }

    @Test
    fun `ContinueClick with blank input should show error dialog`() {
        val viewModel = createViewModel()
        viewModel.trySendAction(RemovePasswordAction.ContinueClick)
        assertEquals(
            DEFAULT_STATE.copy(
                dialogState = RemovePasswordState.DialogState.Error(
                    title = BitwardenString.an_error_has_occurred.asText(),
                    message = BitwardenString.validation_field_required
                        .asText(BitwardenString.master_password.asText()),
                ),
            ),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `ContinueClick with input and remove password error should show error dialog`() = runTest {
        val password = "123"
        val error = Throwable("Fail!")
        val initialState = DEFAULT_STATE.copy(input = password)
        val viewModel = createViewModel(state = initialState)
        coEvery {
            authRepository.removePassword(
                masterPassword = password,
                organizationId = "mockId-1",
                keyConnectorUrl = KEY_CONNECTOR_URL,
            )
        } returns RemovePasswordResult.Error(error = error)

        viewModel.stateFlow.test {
            assertEquals(initialState, awaitItem())
            viewModel.trySendAction(RemovePasswordAction.ContinueClick)
            assertEquals(
                initialState.copy(
                    dialogState = RemovePasswordState.DialogState.Loading(
                        title = BitwardenString.deleting.asText(),
                    ),
                ),
                awaitItem(),
            )
            assertEquals(
                initialState.copy(
                    dialogState = RemovePasswordState.DialogState.Error(
                        title = BitwardenString.an_error_has_occurred.asText(),
                        message = BitwardenString.generic_error_message.asText(),
                        error = error,
                    ),
                ),
                awaitItem(),
            )
        }
    }

    @Test
    @Suppress("MaxLineLength")
    fun `ContinueClick with input and remove password wrong password error with should show error dialog with message`() =
        runTest {
            val password = "123"
            val initialState = DEFAULT_STATE.copy(input = password)
            val viewModel = createViewModel(state = initialState)
            coEvery {
                authRepository.removePassword(
                masterPassword = password,
                organizationId = "mockId-1",
                keyConnectorUrl = KEY_CONNECTOR_URL,
            )
            } returns RemovePasswordResult.WrongPasswordError

            viewModel.stateFlow.test {
                assertEquals(initialState, awaitItem())
                viewModel.trySendAction(RemovePasswordAction.ContinueClick)
                assertEquals(
                    initialState.copy(
                        dialogState = RemovePasswordState.DialogState.Loading(
                            title = BitwardenString.deleting.asText(),
                        ),
                    ),
                    awaitItem(),
                )
                assertEquals(
                    initialState.copy(
                        dialogState = RemovePasswordState.DialogState.Error(
                            title = BitwardenString.an_error_has_occurred.asText(),
                            message = BitwardenString.invalid_master_password.asText(),
                        ),
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `ContinueClick with input and remove password success should dismiss dialog`() = runTest {
        val password = "123"
        val initialState = DEFAULT_STATE.copy(input = password)
        val viewModel = createViewModel(state = initialState)
        coEvery {
            authRepository.removePassword(
                masterPassword = password,
                organizationId = "mockId-1",
                keyConnectorUrl = KEY_CONNECTOR_URL,
            )
        } returns RemovePasswordResult.Success

        viewModel.stateFlow.test {
            assertEquals(initialState, awaitItem())
            viewModel.trySendAction(RemovePasswordAction.ContinueClick)
            assertEquals(
                initialState.copy(
                    dialogState = RemovePasswordState.DialogState.Loading(
                        title = BitwardenString.deleting.asText(),
                    ),
                ),
                awaitItem(),
            )
            assertEquals(initialState, awaitItem())
        }
    }

    @Test
    fun `initial state should skip key connector organizations where the user is an admin`() =
        runTest {
            mutableUserStateFlow.value = DEFAULT_USER_STATE.copy(
                accounts = listOf(
                    DEFAULT_ACCOUNT.copy(
                        organizations = listOf(
                            createMockOrganization(
                                number = 2,
                                name = "Admin org",
                                shouldUseKeyConnector = true,
                                role = OrganizationType.ADMIN,
                                keyConnectorUrl = "admin.example.com",
                            ),
                            createMockOrganization(
                                number = 1,
                                name = ORGANIZATION_NAME,
                                shouldUseKeyConnector = true,
                                role = OrganizationType.USER,
                                keyConnectorUrl = KEY_CONNECTOR_URL,
                            ),
                        ),
                    ),
                ),
            )
            val password = "123"
            coEvery {
                authRepository.removePassword(
                    masterPassword = password,
                    organizationId = "mockId-1",
                    keyConnectorUrl = KEY_CONNECTOR_URL,
                )
            } returns RemovePasswordResult.Success
            val viewModel = createViewModel()

            assertEquals(DEFAULT_STATE, viewModel.stateFlow.value)
            viewModel.trySendAction(RemovePasswordAction.InputChanged(input = password))
            viewModel.trySendAction(RemovePasswordAction.ContinueClick)
            coVerify(exactly = 1) {
                authRepository.removePassword(
                    masterPassword = password,
                    organizationId = "mockId-1",
                    keyConnectorUrl = KEY_CONNECTOR_URL,
                )
            }
        }

    @Test
    fun `ContinueClick without a key connector organization should show error dialog`() {
        val password = "123"
        val initialState = DEFAULT_STATE.copy(
            input = password,
            organizationId = null,
            keyConnectorUrl = null,
        )
        val viewModel = createViewModel(state = initialState)

        viewModel.trySendAction(RemovePasswordAction.ContinueClick)

        assertEquals(
            initialState.copy(
                dialogState = RemovePasswordState.DialogState.Error(
                    title = BitwardenString.an_error_has_occurred.asText(),
                    message = BitwardenString.generic_error_message.asText(),
                ),
            ),
            viewModel.stateFlow.value,
        )
        coVerify(exactly = 0) {
            authRepository.removePassword(
                masterPassword = any(),
                organizationId = any(),
                keyConnectorUrl = any(),
            )
        }
    }

    @Test
    fun `LeaveOrganizationClick should dialog state to LeaveConfirmationPrompt`() = runTest {
        val password = "123"
        val initialState = DEFAULT_STATE.copy(input = password)
        val viewModel = createViewModel(state = initialState)
        coEvery {
            authRepository.removePassword(
                masterPassword = password,
                organizationId = "mockId-1",
                keyConnectorUrl = KEY_CONNECTOR_URL,
            )
        } returns RemovePasswordResult.Success

        viewModel.stateFlow.test {
            assertEquals(initialState, awaitItem())
            viewModel.trySendAction(RemovePasswordAction.LeaveOrganizationClick)
            assertEquals(
                initialState.copy(
                    dialogState = RemovePasswordState.DialogState.LeaveConfirmationPrompt(
                        BitwardenString.leave_organization_name.asText("My org".asText()),
                    ),
                ),
                awaitItem(),
            )
        }
    }

    @Test
    @Suppress("MaxLineLength")
    fun `ConfirmLeaveOrganizationClick with LeaveOrganizationResult Success should leave organization`() =
        runTest {
            coEvery {
                authRepository.leaveOrganization(
                    organizationId = "mockId-1",
                )
            } returns LeaveOrganizationResult.Success
            coEvery {
                authRepository.logout(any())
            } returns Unit

            val viewModel = createViewModel()

            viewModel.eventFlow.test {
                viewModel.trySendAction(RemovePasswordAction.ConfirmLeaveOrganizationClick)
                coVerify { authRepository.leaveOrganization("mockId-1") }

                viewModel.trySendAction(
                    RemovePasswordAction.Internal.ReceiveLeaveOrganizationResult(
                        LeaveOrganizationResult.Success,
                    ),
                )
                coVerify { authRepository.logout(any()) }
            }
        }

    @Test
    fun `ConfirmLeaveOrganizationClick with LeaveOrganizationResult Error should show error`() =
        runTest {
            coEvery {
                authRepository.leaveOrganization(
                    organizationId = "mockId-1",
                )
            } returns LeaveOrganizationResult.Error(error = null)
            coEvery {
                authRepository.logout(any())
            } returns Unit

            val viewModel = createViewModel()

            viewModel.stateFlow.test {
                viewModel.trySendAction(RemovePasswordAction.ConfirmLeaveOrganizationClick)
                assertEquals(DEFAULT_STATE, awaitItem())
                assertEquals(
                    DEFAULT_STATE.copy(
                        dialogState = RemovePasswordState.DialogState.Loading(
                            title = BitwardenString.loading.asText(),
                        ),
                    ),
                    awaitItem(),
                )
                assertEquals(
                    DEFAULT_STATE.copy(
                        dialogState = RemovePasswordState.DialogState.Error(
                            title = BitwardenString.an_error_has_occurred.asText(),
                            message = BitwardenString.generic_error_message.asText(),
                        ),
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun `InputChanged updates the state`() {
        val input = "123"
        val viewModel = createViewModel()
        viewModel.trySendAction(RemovePasswordAction.InputChanged(input = input))
        assertEquals(DEFAULT_STATE.copy(input = input), viewModel.stateFlow.value)
    }

    @Test
    fun `DialogDismiss calls clears the dialog state`() = runTest {
        val initialState = DEFAULT_STATE.copy(
            dialogState = RemovePasswordState.DialogState.Error(
                title = "title".asText(),
                message = "message".asText(),
            ),
        )
        val viewModel = createViewModel(initialState)

        viewModel.stateFlow.test {
            assertEquals(initialState, awaitItem())
            viewModel.trySendAction(RemovePasswordAction.DialogDismiss)
            assertEquals(DEFAULT_STATE, awaitItem())
        }
    }

    private fun createViewModel(
        state: RemovePasswordState? = null,
    ): RemovePasswordViewModel =
        RemovePasswordViewModel(
            authRepository = authRepository,
            savedStateHandle = SavedStateHandle(mapOf("state" to state)),
        )
}

private const val ORGANIZATION_NAME: String = "My org"
private const val KEY_CONNECTOR_URL: String = "bitwarden.com"
private val DEFAULT_STATE = RemovePasswordState(
    input = "",
    dialogState = null,
    description = BitwardenString
        .your_organization_no_longer_requires_a_master_password
        .asText(),
    labelOrg = BitwardenString.organization.asText(),
    orgName = ORGANIZATION_NAME.asText(),
    labelDomain = BitwardenString.key_connector_domain.asText(),
    domainName = KEY_CONNECTOR_URL.asText(),
    organizationId = "mockId-1",
    keyConnectorUrl = KEY_CONNECTOR_URL,
)

private const val USER_ID: String = "user_id"
private val DEFAULT_ACCOUNT = UserState.Account(
    userId = USER_ID,
    name = "Active User",
    email = "active@bitwarden.com",
    environment = Environment.Prod.Us,
    avatarColorHex = "#aa00aa",
    isPremium = true,
    isPremiumFromSelf = true,
    isLoggedIn = true,
    isVaultUnlocked = true,
    needsPasswordReset = false,
    isBiometricsEnabled = false,
    organizations = listOf(
        createMockOrganization(
            number = 1,
            name = ORGANIZATION_NAME,
            shouldUseKeyConnector = true,
            role = OrganizationType.USER,
            keyConnectorUrl = KEY_CONNECTOR_URL,
        ),
    ),
    needsMasterPassword = false,
    trustedDevice = null,
    hasMasterPassword = true,
    isUsingKeyConnector = false,
    onboardingStatus = OnboardingStatus.COMPLETE,
    firstTimeState = FirstTimeState(showImportLoginsCard = true),
    isExportable = true,
    creationDate = null,
)

private val DEFAULT_USER_STATE = UserState(
    activeUserId = USER_ID,
    accounts = listOf(DEFAULT_ACCOUNT),
)
