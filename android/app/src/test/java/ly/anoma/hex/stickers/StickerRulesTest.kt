package ly.anoma.hex.stickers

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StickerRulesTest {
    private fun bytes(vararg b: Int) = ByteArray(b.size) { b[it].toByte() }
    private val png = bytes(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    private fun chunk(name: String, size: Int) = bytes(0, 0, 0, size) + name.toByteArray() + ByteArray(size + 4)
    private fun webp(flags: Int) = "RIFF".toByteArray() + ByteArray(4) + "WEBPVP8X".toByteArray() + bytes(10, 0, 0, 0, flags) + ByteArray(9)

    @Test fun theBytesSayTheType() {
        assertEquals("image/png", StickerRules.sniff(png))
        assertEquals("image/gif", StickerRules.sniff("GIF89a".toByteArray()))
        assertEquals("image/jpeg", StickerRules.sniff(bytes(0xFF, 0xD8, 0xFF, 0xE1)))
        assertEquals("image/webp", StickerRules.sniff(webp(0)))
        assertNull(StickerRules.sniff("RIFF1234WAVE".toByteArray()))
        assertNull(StickerRules.sniff("<svg/>".toByteArray()))
        assertNull(StickerRules.sniff(ByteArray(0)))
    }

    @Test fun aPhotosDetailsAreFound() {
        assertTrue(StickerRules.mayHoldDetails("image/jpeg", ByteArray(0)))
        assertFalse(StickerRules.mayHoldDetails("image/webp", webp(0x10)))
        assertTrue(StickerRules.mayHoldDetails("image/webp", webp(0x18)))
        assertTrue(StickerRules.mayHoldDetails("image/webp", webp(0x04)))
        assertFalse(StickerRules.mayHoldDetails("image/png", png + chunk("IHDR", 13) + chunk("IDAT", 5)))
        assertTrue(StickerRules.mayHoldDetails("image/png", png + chunk("IHDR", 13) + chunk("eXIf", 5)))
        // A chunk that claims a huge length ends the look, it doesn't loop or throw.
        assertFalse(StickerRules.mayHoldDetails("image/png", png + bytes(0xFF, 0xFF, 0xFF, 0xFF) + "IDAT".toByteArray()))
    }

    @Test fun whatFollowsTheImageIsCutOff() {
        val note = "SEFH{filename: 1700000000000.png}SEFT".toByteArray()
        val gif = "GIF89a".toByteArray() + bytes(1, 0, 1, 0, 0x80, 0, 0) + ByteArray(6) + // a table of two colors
            bytes(0x21, 0xF9, 4, 0, 0x3B, 0, 0, 0) + // an extension with the end's byte inside
            bytes(0x2C, 0, 0, 0, 0, 1, 0, 1, 0, 0, 2, 2, 0x44, 1, 0, 0x3B)
        val webp = "RIFF".toByteArray() + bytes(8, 0, 0, 0) + "WEBPVP8 ".toByteArray()
        val whole = mapOf("image/png" to png + chunk("IHDR", 13) + chunk("IDAT", 5) + chunk("IEND", 0), "image/gif" to gif, "image/webp" to webp)
        for ((type, image) in whole) {
            assertArrayEquals(type, image, StickerRules.trimmed(type, image + note))
            assertArrayEquals(type, image, StickerRules.trimmed(type, image))
            // Cut short: left as it is, without a throw.
            for (n in 0 until image.size) assertArrayEquals(type, image.copyOf(n), StickerRules.trimmed(type, image.copyOf(n)))
        }
        assertArrayEquals(note, StickerRules.trimmed(null, note))
    }

    @Test fun aFieldGetsWhatItTakes() {
        assertEquals("image/webp", StickerRules.sendAs("image/webp", listOf("image/*")))
        assertEquals("image/gif", StickerRules.sendAs("image/gif", listOf("image/png", "IMAGE/GIF")))
        // Not the sticker's own type: its picture as a PNG.
        assertEquals("image/png", StickerRules.sendAs("image/webp", listOf("image/png", "image/gif")))
        assertNull(StickerRules.sendAs("image/webp", listOf("image/gif")))
        assertNull(StickerRules.sendAs("image/png", listOf("text/plain", "video/*")))
        assertNull(StickerRules.sendAs("image/png", emptyList()))
    }

    @Test fun onlyAnOrdinaryCopiedImageIsLookedAt() {
        assertTrue(StickerRules.looksAt(isImage = true, sensitive = false, own = false, secureField = false, noLearning = false))
        assertFalse(StickerRules.looksAt(isImage = false, sensitive = false, own = false, secureField = false, noLearning = false))
        assertFalse(StickerRules.looksAt(isImage = true, sensitive = true, own = false, secureField = false, noLearning = false))
        assertFalse(StickerRules.looksAt(isImage = true, sensitive = false, own = true, secureField = false, noLearning = false))
        assertFalse(StickerRules.looksAt(isImage = true, sensitive = false, own = false, secureField = true, noLearning = false))
        assertFalse(StickerRules.looksAt(isImage = true, sensitive = false, own = false, secureField = false, noLearning = true))
    }

    @Test fun aCutoutIsMoreThanRoundedCorners() {
        assertTrue(StickerRules.cutout(clear = 60_000, total = 250_000))
        assertTrue(StickerRules.cutout(clear = 5, total = 100))
        // A 1080 × 2400 window with 100 px corners.
        assertFalse(StickerRules.cutout(clear = 8_600, total = 1080L * 2400))
        assertFalse(StickerRules.cutout(clear = 0, total = 100))
        assertFalse(StickerRules.cutout(clear = 0, total = 0))
    }

    @Test fun extensionsGoBothWays() {
        for (t in listOf("image/png", "image/gif", "image/jpeg", "image/webp")) assertEquals(t, StickerRules.typeOf(StickerRules.extension(t)))
        assertNull(StickerRules.typeOf("part"))
    }
}
