package ly.anoma.hex

import android.content.Context
import android.provider.Settings
import android.text.format.Formatter
import android.view.ContentInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File
import ly.anoma.hex.stickers.StickerSave
import ly.anoma.hex.stickers.StickerShareActivity
import ly.anoma.hex.stickers.Stickers

private const val COLUMNS = 4

/** Labs › Keyboard › Stickers' page: a box that takes images from any keyboard (or a paste), what each one arrived as,
 * and the stickers kept, where a tap on one offers Remove. */
@Composable
internal fun StickersPage() {
    val context = LocalContext.current
    val arrived = remember { mutableStateListOf<String>() }
    var chosen by remember { mutableStateOf<File?>(null) }
    val files = remember(Stickers.version) { Stickers.list(context) }
    Label(stringResource(R.string.stickers_intro), muted = true, size = 14, lines = Int.MAX_VALUE)
    Card {
        val hint = stringResource(R.string.stickers_box_hint)
        AndroidView(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            factory = { StickerBox(it, hint) { line -> arrived.add(0, line); while (arrived.size > 10) arrived.removeAt(10) } })
        Rule()
        Row(Modifier.fillMaxWidth().padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f))
            Action(stringResource(R.string.stickers_switch_keyboard)) {
                context.getSystemService(InputMethodManager::class.java).showInputMethodPicker()
            }
        }
    }
    if (arrived.isNotEmpty()) Card {
        arrived.forEachIndexed { i, line ->
            if (i != 0) Rule()
            Label(line, size = 14, lines = Int.MAX_VALUE, mod = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
        }
    }
    if (files.isNotEmpty()) Card {
        files.chunked(COLUMNS).forEachIndexed { r, row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEachIndexed { c, file ->
                    val name = stringResource(R.string.stickers_one, r * COLUMNS + c + 1)
                    Box(Modifier.weight(1f).aspectRatio(1f)
                        .background(colorResource(if (file == chosen) R.color.pressed else R.color.sheet))
                        .clickable(role = Role.Button) { chosen = if (file == chosen) null else file }
                        .semantics { contentDescription = name }.padding(8.dp)) { Thumb(file) }
                }
                repeat(COLUMNS - row.size) { Box(Modifier.weight(1f)) }
            }
            if (chosen in row) Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f))
                Action(stringResource(R.string.macros_remove)) { chosen?.let { Stickers.remove(context, it) }; chosen = null }
            }
        }
    }
}

@Composable private fun Thumb(file: File) {
    var bitmap by remember(file) { mutableStateOf(Stickers.cachedThumb(file)) }
    LaunchedEffect(file) { if (bitmap == null) Stickers.work.execute { bitmap = Stickers.thumb(file, 256) } }
    bitmap?.let { Image(it.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxSize()) }
}

/** An ordinary text box that tells keyboards it takes images. Each image is kept as a sticker and [say] gets a line on
 * what arrived and from where; text goes in as usual. */
private class StickerBox(context: Context, hintText: String, private val say: (String) -> Unit) : EditText(context) {
    init {
        hint = hintText; background = null; textSize = 16f; maxLines = 3
        setTextColor(context.getColor(R.color.ink)); setHintTextColor(context.getColor(R.color.quiet))
        typeface = resources.getFont(R.font.inter_variable)
        setOnReceiveContentListener(arrayOf("image/*")) { _, payload -> take(payload) }
    }

    /** Keeps the images in [payload] and leaves the rest (text) to the box. [payload] is held until they are read:
     * letting it go ends Hex's permission to read them. */
    private fun take(payload: ContentInfo): ContentInfo? {
        val uris = Stickers.images(context, payload.clip)
        if (uris.isEmpty()) return payload
        val from = if (payload.source == ContentInfo.SOURCE_INPUT_METHOD) keyboard() else context.getString(R.string.stickers_from_clipboard)
        val sentAs = (0 until payload.clip.description.mimeTypeCount).joinToString { payload.clip.description.getMimeType(it) }
        val app = context.applicationContext
        Stickers.work.execute {
            val saves = uris.map { Stickers.save(app, it) }
            post { saves.forEach { say(line(from, sentAs, it)) }; java.lang.ref.Reference.reachabilityFence(payload) }
        }
        return null
    }

    private fun line(from: String, sentAs: String, save: StickerSave): String {
        val result = StickerShareActivity.line(context, listOf(save))
        val image = (save as? StickerSave.Saved)?.image ?: return context.getString(R.string.stickers_arrived_failed, from, sentAs, result)
        return context.getString(R.string.stickers_arrived, from, image.type?.substringAfter('/')?.uppercase() ?: sentAs,
            image.width, image.height, Formatter.formatShortFileSize(context, image.bytes.toLong()),
            context.getString(if (image.animated) R.string.stickers_animated else R.string.stickers_still),
            context.getString(if (image.transparent) R.string.stickers_transparent else R.string.stickers_opaque), result)
    }

    /** The keyboard in use, by name. */
    private fun keyboard(): String {
        val id = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        return context.getSystemService(InputMethodManager::class.java).enabledInputMethodList.firstOrNull { it.id == id }
            ?.loadLabel(context.packageManager)?.toString() ?: id?.substringBefore('/') ?: "?"
    }
}
