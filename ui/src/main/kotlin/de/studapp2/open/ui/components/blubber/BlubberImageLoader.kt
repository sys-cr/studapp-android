// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components.blubber

import android.content.Context
import coil.Coil
import coil.ImageLoader
import okhttp3.OkHttpClient
import java.io.IOException
import java.security.KeyStore
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * Makes the app's single image loader follow the same transport rules as the
 * rest of the network stack.
 *
 * Coil's default client follows redirects: [de.studapp2.open.core.domain.blubber.BlubberMediaPolicy]
 * checks only the first URL, so an image on the institution's host could
 * bounce the request to any third party – exactly the read receipt the policy
 * exists to prevent. It also negotiates whatever TLS version the platform
 * offers. Here redirects are refused (a 3xx is a failed image), only https is
 * fetched, and every socket comes from [tlsSocketFactory] (TLS 1.2 minimum).
 *
 * Call once from `Application.onCreate`, before anything draws an image.
 */
fun installHardenedImageLoader(context: Context, tlsSocketFactory: SSLSocketFactory) {
    val appContext = context.applicationContext
    Coil.setImageLoader {
        ImageLoader.Builder(appContext)
            .okHttpClient { hardenedImageHttpClient(tlsSocketFactory) }
            .build()
    }
}

/** The HTTP client behind [installHardenedImageLoader]; internal so a test can hold it to the rules. */
internal fun hardenedImageHttpClient(tlsSocketFactory: SSLSocketFactory): OkHttpClient = OkHttpClient.Builder()
    .followRedirects(false)
    .followSslRedirects(false)
    .sslSocketFactory(tlsSocketFactory, platformTrustManager())
    .addNetworkInterceptor { chain ->
        val request = chain.request()
        // Belt and braces: the policy only passes https, and redirects are off.
        if (!request.isHttps) throw IOException("image request without TLS refused")
        chain.proceed(request)
    }
    .build()

/** The platform's default trust decisions – no pinning, same as every other connection. */
private fun platformTrustManager(): X509TrustManager {
    val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
    factory.init(null as KeyStore?)
    return factory.trustManagers.filterIsInstance<X509TrustManager>().first()
}
