// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components.blubber

import okhttp3.Interceptor
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException
import javax.net.ssl.SSLSocketFactory

/**
 * The chat image client: Coil's default client follows
 * redirects to any host and ignores the app's TLS floor.
 */
class BlubberImageLoaderTest {
    private val tls = SSLSocketFactory.getDefault() as SSLSocketFactory
    private val client = hardenedImageHttpClient(tls)

    @Test
    fun `redirects are never followed`() {
        assertFalse(client.followRedirects)
        assertFalse(client.followSslRedirects)
    }

    @Test
    fun `sockets come from the app's TLS factory`() {
        assertSame(tls, client.sslSocketFactory)
    }

    @Test
    fun `a request without TLS is refused`() {
        val guard = client.networkInterceptors.single()
        val chain = chainFor(Request.Builder().url("http://uni.example/pic.png").build())

        assertThrows(IOException::class.java) { guard.intercept(chain) }
    }

    @Test
    fun `an https request goes through`() {
        val guard = client.networkInterceptors.single()

        guard.intercept(chainFor(Request.Builder().url("https://uni.example/pic.png").build()))
    }

    private fun chainFor(request: Request): Interceptor.Chain = io.mockk.mockk(relaxed = true) {
        io.mockk.every { request() } returns request
        io.mockk.every { proceed(any()) } answers {
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK").build()
        }
    }
}
