package ly.anoma.hex.stickers

/** Labs › Keyboard › Stickers' rules that need no Android: what an image's bytes are, and what a field takes. */
internal object StickerRules {
    /** The largest image Hex reads as a sticker, in bytes. */
    const val MAX_BYTES = 10 * 1024 * 1024
    /** A still image is kept at most this long on its longer side, in pixels. */
    const val MAX_SIDE = 1024
    /** The most stickers Hex keeps. */
    const val MAX_STICKERS = 300

    const val PNG = "image/png"
    const val GIF = "image/gif"
    const val JPEG = "image/jpeg"
    const val WEBP = "image/webp"
    private val extensions = mapOf(PNG to "png", GIF to "gif", JPEG to "jpg", WEBP to "webp")

    fun extension(type: String) = extensions.getValue(type)
    fun typeOf(extension: String) = extensions.entries.firstOrNull { it.value == extension }?.key

    /** The image type the bytes themselves say, whatever the sender called them; null for any other. */
    fun sniff(b: ByteArray): String? = when {
        b.starts(0, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) -> PNG
        b.starts(0, 0x47, 0x49, 0x46, 0x38) -> GIF
        b.starts(0, 0xFF, 0xD8, 0xFF) -> JPEG
        b.starts(0, 0x52, 0x49, 0x46, 0x46) && b.starts(8, 0x57, 0x45, 0x42, 0x50) -> WEBP
        else -> null
    }

    /** [b] without what follows the image itself. Samsung Keyboard adds a note after each sticker's end with the time it
     * was sent, so the same sticker would never be the same file twice, and the note would go along when it is sent on.
     * Left whole when its end isn't found, and for a JPEG, which is drawn again anyway. */
    fun trimmed(type: String?, b: ByteArray): ByteArray {
        val end = when (type) { PNG -> pngEnd(b); WEBP -> webpEnd(b); GIF -> gifEnd(b); else -> null }
        return if (end == null || end >= b.size) b else b.copyOf(end.toInt())
    }

    private fun pngEnd(b: ByteArray): Long? {
        var at = 8L
        while (at + 12 <= b.size) {
            val i = at.toInt()
            at += 12 + (0..3).fold(0L) { n, k -> (n shl 8) or (b[i + k].toLong() and 0xFF) }
            if (b.starts(i + 4, 0x49, 0x45, 0x4E, 0x44)) return at
        }
        return null
    }

    private fun webpEnd(b: ByteArray): Long? {
        if (b.size < 12) return null
        val size = (3 downTo 0).fold(0L) { n, k -> (n shl 8) or (b[4 + k].toLong() and 0xFF) }
        return (8 + size + (size and 1)).takeIf { size >= 4 }
    }

    /** Past the header and color table, a GIF is blocks: 0x21 an extension, 0x2C a picture, 0x3B the end. */
    private fun gifEnd(b: ByteArray): Long? {
        fun at(i: Int) = b.getOrNull(i)?.let { it.toInt() and 0xFF }
        fun table(flags: Int) = if (flags and 0x80 != 0) 3 shl ((flags and 7) + 1) else 0
        var i = 13 + table(at(10) ?: return null)
        while (true) {
            i += when (at(i)) {
                0x3B -> return i + 1L
                0x21 -> 2
                0x2C -> 11 + table(at(i + 9) ?: return null) // the picture's header, table and first code size
                else -> return null
            }
            while (true) {
                val n = at(i) ?: return null
                i += 1 + n
                if (n == 0) break
            }
        }
    }

    /** Whether a still image's bytes may hold a photo's details (where and when it was taken), so it is drawn again
     * without them: every JPEG, a WebP that says it has EXIF or XMP, a PNG with an eXIf or text chunk. */
    fun mayHoldDetails(type: String, b: ByteArray) = when (type) {
        JPEG -> true
        WEBP -> b.starts(12, 0x56, 0x50, 0x38, 0x58) && b.size > 20 && b[20].toInt() and 0x0C != 0
        PNG -> pngChunks(b).any { it == "eXIf" || it == "tEXt" || it == "zTXt" || it == "iTXt" }
        else -> false
    }

    private fun pngChunks(b: ByteArray) = sequence {
        var at = 8L
        while (at + 8 <= b.size) {
            val i = at.toInt()
            val length = (0..3).fold(0L) { n, k -> (n shl 8) or (b[i + k].toLong() and 0xFF) }
            yield(String(b, i + 4, 4, Charsets.ISO_8859_1))
            at += 12 + length
        }
    }

    /** What to send a [type] sticker as in a field that takes [accepted]: as it is when the field takes it, else as a
     * PNG of its (first) picture, else null: the field takes no sticker. */
    fun sendAs(type: String, accepted: List<String>): String? = when {
        accepted.any { matches(it, type) } -> type
        accepted.any { matches(it, PNG) } -> PNG
        else -> null
    }

    /** Save copied stickers: whether a copy is looked at at all, from its description alone. An image only, never one
     * marked sensitive or Hex's own, nor one copied in a password field or a field that asks not to be learned from. */
    fun looksAt(isImage: Boolean, sensitive: Boolean, own: Boolean, secureField: Boolean, noLearning: Boolean) =
        isImage && !sensitive && !own && !secureField && !noLearning

    /** Whether an image with [clear] see-through pixels of [total] is a cutout: at least one in twenty, so a window
     * screenshot, see-through only in its rounded corners, isn't one. */
    fun cutout(clear: Long, total: Long) = total > 0 && clear * 20 >= total

    private fun matches(pattern: String, type: String): Boolean {
        val p = pattern.trim().lowercase()
        return p == type || p == "*/*" || (p.endsWith("/*") && type.startsWith(p.dropLast(1)))
    }

    private fun ByteArray.starts(at: Int, vararg bytes: Int) =
        size >= at + bytes.size && bytes.indices.all { this[at + it].toInt() and 0xFF == bytes[it] }
}
