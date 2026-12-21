// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.login

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import de.studapp2.open.core.connect.ConnectLinkParser
import de.studapp2.open.core.connect.ConnectLinkResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class QrFrameDecoderTest {

    private val decoder = QrFrameDecoder()
    private val landing = "https://studip.example.org/plugins.php/appconnect/get#p=7K2M9QX4T8WZ3RBN6FJ5HCDV0A"

    /** A camera-like luminance plane: the code on a white frame, rows padded to [stride]. */
    private fun frame(text: String, size: Int = 400, stride: Int = size + 32): ByteArray {
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 4))
        return ByteArray(stride * size) { i ->
            val x = i % stride
            val y = i / stride
            if (x < size && matrix.get(x, y)) 0 else -1
        }
    }

    @Test
    fun `reads the profile QR code from a padded frame`() {
        val text = decoder.decode(frame(landing), 400, 400, rowStride = 432)
        assertEquals(landing, text)
        val parsed = ConnectLinkParser.parseScanned(text!!, debugBuild = false)
        assertTrue(parsed is ConnectLinkResult.Accepted)
    }

    @Test
    fun `an empty frame or a wrong geometry yields nothing`() {
        assertNull(decoder.decode(ByteArray(400 * 400) { -1 }, 400, 400))
        assertNull(decoder.decode(ByteArray(10), 400, 400))
        assertNull(decoder.decode(ByteArray(0), 0, 0))
        assertNull(decoder.decode(frame(landing), 400, 400, rowStride = 100))
    }

    @Test
    fun `a foreign QR code is read but not accepted as a connect code`() {
        val text = decoder.decode(frame("WIFI:S:campus;T:WPA;P:secret;;"), 400, 400, rowStride = 432)
        val parsed = ConnectLinkParser.parseScanned(text!!, debugBuild = false)
        assertEquals(ConnectLinkResult.Rejected(ConnectLinkResult.Reason.Scheme), parsed)
    }
}
