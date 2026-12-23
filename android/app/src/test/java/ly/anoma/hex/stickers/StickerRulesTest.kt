package ly.anoma.hex.stickers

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

    @Test fun aFieldGetsWhatItTakes() {
        assertEquals("image/webp", StickerRules.sendAs("image/webp", listOf("image/*")))
        assertEquals("image/gif", StickerRules.sendAs("image/gif", listOf("image/png", "IMAGE/GIF")))
        // Not the sticker's own type: its picture as a PNG.
        assertEquals("image/png", StickerRules.sendAs("image/webp", listOf("image/png", "image/gif")))
        assertNull(StickerRules.sendAs("image/webp", listOf("image/gif")))
        assertNull(StickerRules.sendAs("image/png", listOf("text/plain", "video/*")))
        assertNull(StickerRules.sendAs("image/png", emptyList()))
    }

    @Test fun extensionsGoBothWays() {
        for (t in listOf("image/png", "image/gif", "image/jpeg", "image/webp")) assertEquals(t, StickerRules.typeOf(StickerRules.extension(t)))
        assertNull(StickerRules.typeOf("part"))
    }
}
