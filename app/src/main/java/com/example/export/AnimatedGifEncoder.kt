package com.example.export

import java.io.BufferedOutputStream
import java.io.OutputStream
import kotlin.math.max
import kotlin.math.min

/**
 * Fast, pure-Kotlin GIF89a animated GIF encoder with 5-bit RGB median-cut color quantization
 * and zero-allocation flat-table LZW compression.
 */
class AnimatedGifEncoder(
    private val width: Int,
    private val height: Int,
    outputStream: OutputStream
) {
    private val out = BufferedOutputStream(outputStream, 32 * 1024)
    private var headerWritten = false
    private var finished = false

    // Reusable quantization buffers (5-bit per channel = 32,768 buckets)
    private val histogram = IntArray(32768)
    private val bucketToPalette = ByteArray(32768)
    private val paletteRgb = ByteArray(256 * 3)
    private val indexedPixels = ByteArray(width * height)

    // Reusable LZW hash table (prime size 5003 for max 4096 codes)
    private val hashSize = 5003
    private val hashKeys = IntArray(hashSize)
    private val hashCodes = IntArray(hashSize)
    private val subBlock = ByteArray(256)

    fun start(loopForever: Boolean = true) {
        if (headerWritten) return
        headerWritten = true

        // GIF89a header
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))

        // Logical Screen Descriptor (no global color table; each frame writes an adaptive 256-color LCT)
        writeShortLE(width)
        writeShortLE(height)
        out.write(0x70) // Global color table flag = 0, Color res = 7 (8-bit)
        out.write(0x00) // Background color index
        out.write(0x00) // Pixel aspect ratio

        if (loopForever) {
            writeNetscapeLoopExtension()
        }
    }

    /**
     * Adds an ARGB_8888 pixel frame with the specified delay in milliseconds.
     */
    fun addFrame(argbPixels: IntArray, delayMs: Int) {
        require(argbPixels.size == width * height) {
            "Expected ${width * height} pixels, got ${argbPixels.size}"
        }
        if (!headerWritten) start(loopForever = true)

        quantizeFrame(argbPixels)

        // Graphic Control Extension
        val delayCentisecs = max(2, (delayMs + 5) / 10)
        out.write(0x21) // Extension Introducer
        out.write(0xF9) // Graphic Control Label
        out.write(0x04) // Block Size
        out.write(0x04) // Disposal method = 1 (leave in place; full frame overwrites), no transparency
        writeShortLE(delayCentisecs)
        out.write(0x00) // Transparent color index (unused)
        out.write(0x00) // Block Terminator

        // Image Descriptor
        out.write(0x2C)
        writeShortLE(0) // Left
        writeShortLE(0) // Top
        writeShortLE(width)
        writeShortLE(height)
        out.write(0x87) // Local Color Table flag = 1, Interlace = 0, Size = 2^(7+1) = 256 colors

        // Local Color Table (256 * 3 bytes)
        out.write(paletteRgb)

        // LZW compressed pixel indices
        encodeLzw(indexedPixels)
    }

    fun finish() {
        if (finished) return
        finished = true
        if (!headerWritten) start(loopForever = true)
        out.write(0x3B) // GIF Trailer
        out.flush()
    }

    private fun writeNetscapeLoopExtension() {
        out.write(0x21)
        out.write(0xFF)
        out.write(0x0B)
        out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
        out.write(0x03) // Sub-block length
        out.write(0x01) // Sub-block ID
        writeShortLE(0) // Repeat count: 0 = loop forever
        out.write(0x00) // Terminator
    }

    private fun writeShortLE(value: Int) {
        out.write(value and 0xFF)
        out.write((value ushr 8) and 0xFF)
    }

    private class ColorBox(
        val buckets: IntArray,
        val start: Int,
        val end: Int,
        val histogram: IntArray
    ) {
        var rMin = 31
        var rMax = 0
        var gMin = 31
        var gMax = 0
        var bMin = 31
        var bMax = 0
        var pixelCount = 0

        init {
            for (i in start until end) {
                val key = buckets[i]
                val count = histogram[key]
                pixelCount += count
                val r = (key ushr 10) and 0x1F
                val g = (key ushr 5) and 0x1F
                val b = key and 0x1F
                if (r < rMin) rMin = r
                if (r > rMax) rMax = r
                if (g < gMin) gMin = g
                if (g > gMax) gMax = g
                if (b < bMin) bMin = b
                if (b > bMax) bMax = b
            }
        }

        val count: Int get() = end - start

        fun canSplit(): Boolean = count > 1

        fun longestAxis(): Int {
            val rRange = rMax - rMin
            val gRange = gMax - gMin
            val bRange = bMax - bMin
            return when {
                gRange >= rRange && gRange >= bRange -> 1
                rRange >= bRange -> 0
                else -> 2
            }
        }

        fun splitPriority(): Long {
            val maxRange = max(rMax - rMin, max(gMax - gMin, bMax - bMin))
            return maxRange.toLong() * pixelCount.toLong()
        }
    }

    private fun quantizeFrame(argbPixels: IntArray) {
        histogram.fill(0)
        var uniqueCount = 0
        for (i in argbPixels.indices) {
            val px = argbPixels[i]
            val r5 = (px ushr 19) and 0x1F
            val g5 = (px ushr 11) and 0x1F
            val b5 = (px ushr 3) and 0x1F
            val key = (r5 shl 10) or (g5 shl 5) or b5
            if (histogram[key] == 0) uniqueCount++
            histogram[key]++
        }

        val activeBuckets = IntArray(uniqueCount)
        var idx = 0
        for (key in 0 until 32768) {
            if (histogram[key] > 0) {
                activeBuckets[idx++] = key
            }
        }

        val boxes = ArrayList<ColorBox>(256)
        if (uniqueCount > 0) {
            boxes.add(ColorBox(activeBuckets, 0, uniqueCount, histogram))
        }

        while (boxes.size < 256) {
            var bestIdx = -1
            var bestScore = -1L
            for (i in boxes.indices) {
                val box = boxes[i]
                if (box.canSplit()) {
                    val score = box.splitPriority()
                    if (score > bestScore) {
                        bestScore = score
                        bestIdx = i
                    }
                }
            }
            if (bestIdx == -1) break

            val box = boxes.removeAt(bestIdx)
            val axis = box.longestAxis()
            sortBucketsByAxis(activeBuckets, box.start, box.end, axis)

            val halfPixels = box.pixelCount / 2
            var accum = 0
            var splitAt = box.start + 1
            for (i in box.start until box.end - 1) {
                accum += histogram[activeBuckets[i]]
                splitAt = i + 1
                if (accum >= halfPixels) break
            }

            boxes.add(ColorBox(activeBuckets, box.start, splitAt, histogram))
            boxes.add(ColorBox(activeBuckets, splitAt, box.end, histogram))
        }

        paletteRgb.fill(0)
        for (boxIdx in boxes.indices) {
            val box = boxes[boxIdx]
            var rSum = 0L
            var gSum = 0L
            var bSum = 0L
            var total = 0L
            for (i in box.start until box.end) {
                val key = activeBuckets[i]
                val count = histogram[key].toLong()
                val r5 = (key ushr 10) and 0x1F
                val g5 = (key ushr 5) and 0x1F
                val b5 = key and 0x1F
                rSum += ((r5 shl 3) or (r5 ushr 2)) * count
                gSum += ((g5 shl 3) or (g5 ushr 2)) * count
                bSum += ((b5 shl 3) or (b5 ushr 2)) * count
                total += count
                bucketToPalette[key] = boxIdx.toByte()
            }
            val safeTotal = max(1L, total)
            val offset = boxIdx * 3
            paletteRgb[offset] = (rSum / safeTotal).toInt().coerceIn(0, 255).toByte()
            paletteRgb[offset + 1] = (gSum / safeTotal).toInt().coerceIn(0, 255).toByte()
            paletteRgb[offset + 2] = (bSum / safeTotal).toInt().coerceIn(0, 255).toByte()
        }

        for (i in argbPixels.indices) {
            val px = argbPixels[i]
            val r5 = (px ushr 19) and 0x1F
            val g5 = (px ushr 11) and 0x1F
            val b5 = (px ushr 3) and 0x1F
            indexedPixels[i] = bucketToPalette[(r5 shl 10) or (g5 shl 5) or b5]
        }
    }

    /**
     * Counting-sort buckets in [start, end) by the 5-bit channel (0=R, 1=G, 2=B) in O(N).
     */
    private fun sortBucketsByAxis(buckets: IntArray, start: Int, end: Int, axis: Int) {
        val counts = IntArray(32)
        val shift = when (axis) {
            0 -> 10
            1 -> 5
            else -> 0
        }
        for (i in start until end) {
            val channel = (buckets[i] ushr shift) and 0x1F
            counts[channel]++
        }
        var sum = 0
        val offsets = IntArray(32)
        for (c in 0 until 32) {
            offsets[c] = sum
            sum += counts[c]
        }
        val temp = IntArray(end - start)
        for (i in start until end) {
            val key = buckets[i]
            val channel = (key ushr shift) and 0x1F
            temp[offsets[channel]++] = key
        }
        System.arraycopy(temp, 0, buckets, start, temp.size)
    }

    private fun encodeLzw(pixels: ByteArray) {
        val minCodeSize = 8
        out.write(minCodeSize)

        val clearCode = 1 shl minCodeSize // 256
        val eoiCode = clearCode + 1       // 257
        var nextCode = eoiCode + 1        // 258
        var codeSize = minCodeSize + 1    // 9
        var maxCode = (1 shl codeSize)    // 512

        var bitBuffer = 0
        var bitCount = 0
        var blockLen = 0

        fun flushSubBlock() {
            if (blockLen > 0) {
                out.write(blockLen)
                out.write(subBlock, 0, blockLen)
                blockLen = 0
            }
        }

        fun emitCode(code: Int) {
            bitBuffer = bitBuffer or (code shl bitCount)
            bitCount += codeSize
            while (bitCount >= 8) {
                subBlock[blockLen++] = (bitBuffer and 0xFF).toByte()
                if (blockLen == 255) flushSubBlock()
                bitBuffer = bitBuffer ushr 8
                bitCount -= 8
            }
        }

        hashKeys.fill(-1)
        emitCode(clearCode)

        if (pixels.isNotEmpty()) {
            var prefix = pixels[0].toInt() and 0xFF
            for (i in 1 until pixels.size) {
                val suffix = pixels[i].toInt() and 0xFF
                val combinedKey = (prefix shl 8) or suffix
                var slot = ((suffix shl 4) xor prefix) % hashSize
                if (slot < 0) slot += hashSize
                val step = if (slot == 0) 1 else hashSize - slot

                var foundCode = -1
                while (hashKeys[slot] != -1) {
                    if (hashKeys[slot] == combinedKey) {
                        foundCode = hashCodes[slot]
                        break
                    }
                    slot -= step
                    if (slot < 0) slot += hashSize
                }

                if (foundCode != -1) {
                    prefix = foundCode
                } else {
                    emitCode(prefix)
                    if (nextCode < 4096) {
                        hashKeys[slot] = combinedKey
                        hashCodes[slot] = nextCode
                        if (nextCode == maxCode && codeSize < 12) {
                            codeSize++
                            maxCode = 1 shl codeSize
                        }
                        nextCode++
                    } else {
                        emitCode(clearCode)
                        hashKeys.fill(-1)
                        nextCode = eoiCode + 1
                        codeSize = minCodeSize + 1
                        maxCode = 1 shl codeSize
                    }
                    prefix = suffix
                }
            }
            emitCode(prefix)
        }

        emitCode(eoiCode)
        if (bitCount > 0) {
            subBlock[blockLen++] = (bitBuffer and 0xFF).toByte()
            if (blockLen == 255) flushSubBlock()
        }
        flushSubBlock()
        out.write(0x00) // Block terminator
    }
}
