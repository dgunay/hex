package ly.anoma.hex.stickers

import android.content.ClipData
import android.content.ClipDescription
import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.LruCache
import android.view.inputmethod.InputContentInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.concurrent.Executors

/** Hands one sticker at a time to the app it is sent to (res/xml/sticker_files.xml). Its own class, as the words file's
 * provider is androidx's: a manifest holds one provider per class. */
class StickerProvider : FileProvider()

/** What came in, as it arrived: Your stickers says it for each one, to show what another keyboard really sends. */
internal data class StickerImage(val type: String?, val bytes: Int, val width: Int, val height: Int,
                                 val animated: Boolean, val transparent: Boolean)

internal sealed interface StickerSave {
    data class Saved(val image: StickerImage, val already: Boolean, val file: File) : StickerSave
    /** A copied photo or screenshot, which Save copied stickers leaves alone. */
    data object NotCutout : StickerSave
    data object TooLarge : StickerSave
    data object Unreadable : StickerSave
    data object Full : StickerSave
}

/** Labs › Keyboard › Stickers: the images kept in Hex's private files, one file each, named by what they are so the
 * same one is kept once. A file's date is when it was last saved or sent, so the newest come first. Everything that
 * reads or writes an image runs on [work], never the main thread. */
internal object Stickers {
    val work = Executors.newSingleThreadExecutor { Thread(it, "Hex stickers") }
    /** Counts every change, so an open Your stickers page draws again. */
    var version by mutableIntStateOf(0)
        private set

    private fun folder(context: Context) = File(context.filesDir, "stickers")
    private fun type(file: File) = StickerRules.typeOf(file.extension)

    fun list(context: Context): List<File> = folder(context).listFiles().orEmpty()
        .filter { it.isFile && type(it) != null }.map { it to it.lastModified() }
        .sortedWith(compareByDescending<Pair<File, Long>> { it.second }.thenBy { it.first.name }).map { it.first }

    /** The first image in a copy, share or paste, if it has one. Only a content address, and never one of Hex's own:
     * another app could name it to have Hex read its own files. */
    fun source(context: Context, uri: Uri?): Uri? = uri?.takeIf {
        it.scheme == ContentResolver.SCHEME_CONTENT && it.authority?.substringAfterLast('@')?.startsWith(context.packageName) == false
    }

    /** The sticker Save copied stickers kept last, until the sticker panel has offered to undo it. In memory only, and
     * only on the main thread. */
    var fromCopy: File? = null

    private fun seen(context: Context) = context.getSharedPreferences("stickers", Context.MODE_PRIVATE)
    /** When the newest copy Save copied stickers has looked at was made. Kept, so a copy is looked at once however often
     * Hex restarts, and an undone sticker stays gone. */
    fun lookedAt(context: Context) = seen(context).getLong("copy", 0)
    fun looked(context: Context, at: Long) = seen(context).edit().putLong("copy", at).apply()

    /** Reads and keeps [uri]'s image; with [cutoutsOnly], only if it has a see-through background. On [work]. */
    fun save(context: Context, uri: Uri, cutoutsOnly: Boolean = false): StickerSave {
        val sent = try { read(context, uri) } catch (_: Exception) { return StickerSave.Unreadable } ?: return StickerSave.TooLarge
        val type = StickerRules.sniff(sent)
        val bytes = StickerRules.trimmed(type, sent)
        if (cutoutsOnly && type == StickerRules.JPEG) return StickerSave.NotCutout // never see-through
        var animated = false
        var width = 0
        var height = 0
        val picture = try {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
                animated = info.isAnimated; width = info.size.width; height = info.size.height
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val scale = StickerRules.MAX_SIDE.toFloat() / maxOf(width, height)
                if (scale < 1f) decoder.setTargetSize((width * scale).toInt().coerceAtLeast(1), (height * scale).toInt().coerceAtLeast(1))
            }
        } catch (_: Exception) { return StickerSave.Unreadable } catch (_: OutOfMemoryError) { return StickerSave.TooLarge }
        val clear = clearPixels(picture)
        if (cutoutsOnly && !StickerRules.cutout(clear, picture.width.toLong() * picture.height)) return StickerSave.NotCutout
        val transparent = clear > 0
        val image = StickerImage(type, sent.size, width, height, animated, transparent)
        val name = MessageDigest.getInstance("SHA-256").digest(bytes).take(12).joinToString("") { "%02x".format(it) }
        val folder = folder(context).apply { mkdirs() }
        list(context).firstOrNull { it.nameWithoutExtension == name }?.let {
            it.setLastModified(System.currentTimeMillis()); version++
            return StickerSave.Saved(image, already = true, it)
        }
        if (list(context).size >= StickerRules.MAX_STICKERS) return StickerSave.Full
        // Kept as it came when it can be; a large still, a kind apps don't take, or a photo that may say where it was
        // taken is drawn again. An animation always stays as it came.
        val asIs = type != null && (animated || (maxOf(width, height) <= StickerRules.MAX_SIDE && !StickerRules.mayHoldDetails(type, bytes)))
        val kept = when { asIs -> type!!; transparent -> StickerRules.PNG; else -> StickerRules.JPEG }
        val part = File(folder, "$name.part")
        return try {
            part.outputStream().use { out ->
                if (asIs) out.write(bytes)
                else picture.compress(if (transparent) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 92, out)
            }
            val file = File(folder, "$name.${StickerRules.extension(kept)}")
            if (!part.renameTo(file)) return StickerSave.Unreadable
            version++
            StickerSave.Saved(image, already = false, file)
        } catch (_: java.io.IOException) { StickerSave.Unreadable } finally { part.delete() }
    }

    /** The whole image, or null past [StickerRules.MAX_BYTES]. */
    private fun read(context: Context, uri: Uri): ByteArray? {
        val out = ByteArrayOutputStream()
        (context.contentResolver.openInputStream(uri) ?: throw java.io.IOException()).use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) return out.toByteArray()
                if (out.size() + n > StickerRules.MAX_BYTES) return null
                out.write(buffer, 0, n)
            }
        }
    }

    private fun clearPixels(b: Bitmap): Long {
        if (!b.hasAlpha()) return 0
        val row = IntArray(b.width)
        return (0 until b.height).sumOf { y -> b.getPixels(row, 0, b.width, 0, y, b.width, 1); row.count { Color.alpha(it) < 128 }.toLong() }
    }

    fun remove(context: Context, file: File) {
        file.delete(); File(stills(context), file.nameWithoutExtension + ".png").delete()
        thumbs.remove(file.name); version++
    }

    /** [file] ready to send to a field that takes [accepted] types, or null when it takes none. On [work]. */
    fun content(context: Context, file: File, accepted: List<String>): InputContentInfo? {
        val type = type(file) ?: return null
        val sent = StickerRules.sendAs(type, accepted) ?: return null
        val out = if (sent == type) file else try { still(context, file) } catch (_: Exception) { return null }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".stickers", out)
        return InputContentInfo(uri, ClipDescription("sticker", arrayOf(sent)), null)
    }

    private fun stills(context: Context) = File(context.cacheDir, "stickers")
    /** [file]'s (first) picture as a PNG, for a field that takes PNG but not the sticker's own type. */
    private fun still(context: Context, file: File): File {
        val out = File(stills(context).apply { mkdirs() }, file.nameWithoutExtension + ".png")
        if (out.length() > 0) return out
        val part = File(out.path + ".part")
        val picture = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { d, _, _ -> d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE }
        part.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (!part.renameTo(out)) throw java.io.IOException()
        return out
    }

    /** Sent just now: it comes first the next time the stickers open. */
    fun used(file: File) { file.setLastModified(System.currentTimeMillis()); version++ }

    private val thumbs = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    fun cachedThumb(file: File): Bitmap? = thumbs.get(file.name)
    /** A small still of [file], at most [side] pixels a side. On [work]. */
    fun thumb(file: File, side: Int): Bitmap? = thumbs.get(file.name) ?: try {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val scale = side.toFloat() / maxOf(info.size.width, info.size.height)
            if (scale < 1f) d.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
        }.also { thumbs.put(file.name, it) }
    } catch (_: Exception) { null }

    /** The images in [clip], for a share, a paste or another keyboard's sticker. */
    fun images(context: Context, clip: ClipData?): List<Uri> =
        (0 until (clip?.itemCount ?: 0)).mapNotNull { source(context, clip!!.getItemAt(it).uri) }
}
