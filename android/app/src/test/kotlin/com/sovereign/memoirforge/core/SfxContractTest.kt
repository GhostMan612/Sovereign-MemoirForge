// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.core

import com.sovereign.memoirforge.repositoryRoot
import java.io.File
import org.junit.Assert.*
import org.junit.Test

/**
 * m-11: every shipped orb SFX file is a decodable Ogg Vorbis stream, not just
 * a file that exists. The audit verified these as Ogg data, Vorbis audio,
 * mono, 24000 Hz by hand; this pins that shape so a corrupt .ogg fails loudly
 * in CI instead of silently at SoundPool.load() time on the device.
 */
class SfxContractTest {
    @Test fun everyRawOggStartsWithOggSAndParsesAsVorbis() {
        val raw = File(repositoryRoot, "android/app/src/main/res/raw")
        val oggs = raw.listFiles { file -> file.extension == "ogg" }.orEmpty()
        assertTrue("Expected shipped .ogg cues in res/raw", oggs.isNotEmpty())
        oggs.forEach { file ->
            val bytes = file.readBytes()
            assertTrue("${file.name}: must start with the OggS magic", bytes.size > 4)
            assertEquals("${file.name}: must start with OggS",
                "OggS", String(bytes.copyOfRange(0, 4), Charsets.US_ASCII))
            val header = findVorbisIdHeader(bytes)
            assertNotNull("${file.name}: no Vorbis identification header found", header)
            val (channels, sampleRate) = header!!
            assertEquals("${file.name}: cues are mono", 1, channels)
            assertEquals("${file.name}: cues are 24000 Hz", 24000, sampleRate)
        }
    }

    /**
     * Finds the Vorbis identification header (`0x01 "vorbis"`) and returns
     * (channels, sampleRate). Layout after the 7 header bytes: version (4 LE),
     * channels (1), sample rate (4 LE).
     */
    private fun findVorbisIdHeader(bytes: ByteArray): Pair<Int, Int>? {
        val marker = byteArrayOf(0x01, 'v'.code.toByte(), 'o'.code.toByte(), 'r'.code.toByte(),
            'b'.code.toByte(), 'i'.code.toByte(), 's'.code.toByte())
        for (start in 0..bytes.size - marker.size - 9) {
            if (!bytes.copyOfRange(start, start + marker.size).contentEquals(marker)) continue
            val offset = start + marker.size
            val channels = bytes[offset + 4].toInt() and 0xff
            val sampleRate = (bytes[offset + 5].toInt() and 0xff) or
                ((bytes[offset + 6].toInt() and 0xff) shl 8) or
                ((bytes[offset + 7].toInt() and 0xff) shl 16) or
                ((bytes[offset + 8].toInt() and 0xff) shl 24)
            return channels to sampleRate
        }
        return null
    }
}
