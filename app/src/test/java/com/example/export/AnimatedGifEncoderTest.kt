package com.example.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class AnimatedGifEncoderTest {

    @Test
    fun encodesMultiFrameLoopingGif89aWithValidStructure() {
        val width = 64
        val height = 48
        val out = ByteArrayOutputStream()
        val encoder = AnimatedGifEncoder(width, height, out)
        encoder.start(loopForever = true)

        val frame1 = IntArray(width * height) { i ->
            val x = i % width
            val y = i / width
            (0xFF shl 24) or ((x * 4) shl 16) or ((y * 5) shl 8) or 0xB0
        }
        val frame2 = IntArray(width * height) { i ->
            val x = i % width
            val y = i / width
            if (x in 16..48 && y in 16..32) 0xFFFFE119.toInt() else 0xFF0C0C12.toInt()
        }

        encoder.addFrame(frame1, delayMs = 50)
        encoder.addFrame(frame2, delayMs = 150)
        encoder.finish()

        val bytes = out.toByteArray()
        assertTrue("Encoded GIF should contain substantial data", bytes.size > 1600)

        // Check GIF89a header
        val header = String(bytes, 0, 6, Charsets.US_ASCII)
        assertEquals("GIF89a", header)

        // Check logical screen width & height (little-endian)
        val encodedWidth = (bytes[6].toInt() and 0xFF) or ((bytes[7].toInt() and 0xFF) shl 8)
        val encodedHeight = (bytes[8].toInt() and 0xFF) or ((bytes[9].toInt() and 0xFF) shl 8)
        assertEquals(width, encodedWidth)
        assertEquals(height, encodedHeight)

        // Check NETSCAPE2.0 looping extension presence
        val asAscii = String(bytes, Charsets.ISO_8859_1)
        assertTrue("GIF should include NETSCAPE2.0 loop block", asAscii.contains("NETSCAPE2.0"))

        // Check GIF trailer byte 0x3B
        assertEquals(0x3B.toByte(), bytes.last())
    }
}
