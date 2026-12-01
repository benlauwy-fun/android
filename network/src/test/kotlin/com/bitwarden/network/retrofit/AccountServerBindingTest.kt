package com.bitwarden.network.retrofit

import com.bitwarden.network.interceptor.AuthTokenManager
import com.bitwarden.network.interceptor.AuthTokenProvider
import com.bitwarden.network.interceptor.BaseUrlInterceptors
import com.bitwarden.network.interceptor.BaseUrlsProvider
import com.bitwarden.network.interceptor.CookieInterceptor
import com.bitwarden.network.interceptor.DeviceIdentifierInterceptor
import com.bitwarden.network.interceptor.HeadersInterceptor
import com.bitwarden.network.interceptor.PermissionInterceptor
import com.bitwarden.network.model.AuthTokenData
import com.bitwarden.network.model.NetworkResult
import com.bitwarden.network.provider.RefreshTokenProvider
import com.bitwarden.network.service.IdentityServiceImpl
import com.bitwarden.network.ssl.CertificateProvider
import com.bitwarden.network.util.DeviceModelProvider
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.Interceptor
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import retrofit2.create
import retrofit2.http.GET
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit

/**
 * Verifies that the authenticated clients only send the account's tokens to the server the
 * account belongs to, even when the current environment points to another server.
 */
class AccountServerBindingTest {
    private val server = MockWebServer()
    private var currentServerUrl = CLOUD_URL
    private var authTokenData = createAuthTokenData(serverUrl = CLOUD_URL)
    private val authTokenProvider = object : AuthTokenProvider {
        override fun getAuthTokenDataOrNull(userId: String): AuthTokenData? =
            authTokenData.takeIf { it.userId == userId }

        override fun getAuthTokenDataOrNull(): AuthTokenData = authTokenData
    }
    private val baseUrlsProvider = object : BaseUrlsProvider {
        override fun getBaseApiUrl(): String = "$currentServerUrl/api"
        override fun getBaseIdentityUrl(): String = "$currentServerUrl/identity"
        override fun getBaseEventsUrl(): String = "$currentServerUrl/events"
        override fun getBaseFillAssistUrl(): String? = null
    }
    private val refreshTokenProvider = mockk<RefreshTokenProvider>()
    private val authTokenManager = AuthTokenManager(
        clock = FIXED_CLOCK,
        authTokenProvider = authTokenProvider,
    )
        .apply { refreshTokenProvider = this@AccountServerBindingTest.refreshTokenProvider }
    private val retrofits = RetrofitsImpl(
        authTokenManager = authTokenManager,
        baseUrlInterceptors = BaseUrlInterceptors(baseUrlsProvider = baseUrlsProvider),
        cookieInterceptor = mockk<CookieInterceptor> { mockPassThrough() },
        deviceIdentifierInterceptor = mockk<DeviceIdentifierInterceptor> { mockPassThrough() },
        headersInterceptor = mockk<HeadersInterceptor> { mockPassThrough() },
        json = Json,
        permissionInterceptor = mockk<PermissionInterceptor> { mockPassThrough() },
        certificateProvider = mockk<CertificateProvider> {
            every { chooseClientAlias(any(), any(), any()) } returns ""
            every { getCertificateChain(any()) } returns emptyArray()
            every { getPrivateKey(any()) } returns null
        },
    )
    private val configApi: TestConfigApi by lazy {
        retrofits.authenticatedApiRetrofit.create()
    }

    @BeforeEach
    fun setUp() {
        server.start()
    }

    @AfterEach
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `request to a newly entered server should not carry the account's tokens`() = runTest {
        currentServerUrl = server.url("/").toString().trimEnd('/')
        server.enqueue(MockResponse().setResponseCode(401))

        configApi.getConfig()

        val request = server.takeRequest()
        assertEquals("/api/config", request.path)
        assertNull(request.getHeader("Authorization"))
        assertEquals(1, server.requestCount)
        verify(exactly = 0) { refreshTokenProvider.refreshAccessTokenSynchronously(any()) }
    }

    @Test
    fun `refresh should be sent to the account's identity server, not the current one`() {
        val identityService = IdentityServiceImpl(
            unauthenticatedIdentityApi = retrofits.unauthenticatedIdentityRetrofit.create(),
            json = Json,
            deviceModelProvider = mockk<DeviceModelProvider> {
                every { deviceModel } returns "Test Device"
            },
        )
        currentServerUrl = "http://127.0.0.1:1"
        server.enqueue(MockResponse().setResponseCode(401))

        identityService.refreshTokenSynchronously(
            refreshToken = "refresh_token",
            identityBaseUrl = server.url("/identity").toString(),
        )

        val request = requireNotNull(server.takeRequest(timeout = 5, unit = TimeUnit.SECONDS)) {
            "The refresh request was not sent to the account's identity server."
        }
        assertEquals("/identity/connect/token", request.path)
        assertTrue(request.body.readUtf8().contains("refresh_token=refresh_token"))
    }

    @Test
    fun `request to the account's server should carry the account's access token`() = runTest {
        currentServerUrl = server.url("/").toString().trimEnd('/')
        authTokenData = createAuthTokenData(serverUrl = currentServerUrl)
        server.enqueue(MockResponse().setBody("{}"))

        configApi.getConfig()

        assertEquals("Bearer $ACCESS_TOKEN", server.takeRequest().getHeader("Authorization"))
    }
}

private interface TestConfigApi {
    @GET("config")
    suspend fun getConfig(): NetworkResult<JsonObject>
}

private fun Interceptor.mockPassThrough() {
    val chainSlot = slot<Interceptor.Chain>()
    every { intercept(capture(chainSlot)) } answers {
        chainSlot.captured.proceed(chainSlot.captured.request())
    }
}

private fun createAuthTokenData(serverUrl: String): AuthTokenData = AuthTokenData(
    userId = USER_ID,
    accessToken = ACCESS_TOKEN,
    expiresAtSec = FIXED_CLOCK.instant().epochSecond + 3600L,
    baseApiUrl = "$serverUrl/api",
    baseIdentityUrl = "$serverUrl/identity",
    baseEventsUrl = "$serverUrl/events",
)

private const val CLOUD_URL = "https://vault.bitwarden.com"
private const val USER_ID = "user_id"
private const val ACCESS_TOKEN = "access_token"
private val FIXED_CLOCK: Clock = Clock.fixed(
    Instant.parse("2023-10-27T12:00:00Z"),
    ZoneOffset.UTC,
)
