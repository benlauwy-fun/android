package com.bitwarden.network.interceptor

import com.bitwarden.network.model.BaseUrlOverride
import okhttp3.Request
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.io.IOException

class BaseUrlInterceptorTest {
    private var baseUrl: String? = null
    private val baseUrlInterceptor = BaseUrlInterceptor { baseUrl }

    @Test
    fun `intercept with a null base URL should proceed with the original request`() {
        val request = Request.Builder().url("http://www.fake.com/").build()
        val chain = FakeInterceptorChain(request)

        val response = baseUrlInterceptor.intercept(chain)

        assertEquals(request, response.request)
        assertEquals("http", response.request.url.scheme)
        assertEquals("www.fake.com", response.request.url.host)
    }

    @Test
    fun `intercept with a non-null base URL should update the base URL used by the request`() {
        baseUrl = "https://api.bitwarden.com"

        val request = Request.Builder().url("http://www.fake.com/").build()
        val chain = FakeInterceptorChain(request)

        val response = baseUrlInterceptor.intercept(chain)

        assertNotEquals(request, response.request)
        assertEquals("https", response.request.url.scheme)
        assertEquals("api.bitwarden.com", response.request.url.host)
    }

    @Test
    fun `intercept with a base URL override should use the override instead of the base URL`() {
        baseUrl = "https://identity.bitwarden.com"

        val request = Request.Builder()
            .url("http://www.fake.com/connect/token")
            .tag(BaseUrlOverride::class.java, BaseUrlOverride("https://vault.example.com/identity"))
            .build()
        val chain = FakeInterceptorChain(request)

        val response = baseUrlInterceptor.intercept(chain)

        assertEquals(
            "https://vault.example.com/identity/connect/token",
            response.request.url.toString(),
        )
    }

    @Test
    fun `intercept with an invalid base URL override should throw instead of using the base URL`() {
        baseUrl = "https://identity.bitwarden.com"

        val request = Request.Builder()
            .url("http://www.fake.com/connect/token")
            .tag(BaseUrlOverride::class.java, BaseUrlOverride("not a url"))
            .build()

        assertThrows<IOException> {
            baseUrlInterceptor.intercept(FakeInterceptorChain(request))
        }
    }
}
