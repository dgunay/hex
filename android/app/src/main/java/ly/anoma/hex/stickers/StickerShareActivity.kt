package ly.anoma.hex.stickers

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import ly.anoma.hex.R

/** Labs › Keyboard › Stickers in Android's share sheet: off in the manifest, on only while the lab is. */
internal object StickerSharing {
    fun setEnabled(context: Context, on: Boolean) = context.packageManager.setComponentEnabledSetting(
        ComponentName(context, StickerShareActivity::class.java),
        if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
        PackageManager.DONT_KILL_APP)
}

/** Save sticker: keeps the shared images, says so, and is gone. It shows no screen; it stays until the images are
 * read, since Android lets Hex read them only while it is here. */
class StickerShareActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uris = shared(intent).mapNotNull { Stickers.source(this, it) }.distinct().take(MOST)
        val app = applicationContext
        Stickers.work.execute {
            val saves = uris.map { Stickers.save(app, it) }
            runOnUiThread {
                Toast.makeText(app, line(app, saves), Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }

    private fun shared(intent: Intent): List<Uri> = when (intent.action) {
        Intent.ACTION_SEND -> listOfNotNull(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM))
        Intent.ACTION_SEND_MULTIPLE ->
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
            else @Suppress("DEPRECATION") intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)).orEmpty().filterNotNull()
        else -> emptyList()
    }

    companion object {
        /** The most images one share keeps. */
        const val MOST = 50

        /** What to say about [saves]: how many are new, else why none is. */
        internal fun line(context: Context, saves: List<StickerSave>): String {
            val new = saves.count { it is StickerSave.Saved && !it.already }
            return when {
                new > 0 -> context.resources.getQuantityString(R.plurals.stickers_saved, new, new)
                saves.any { it is StickerSave.Saved } -> context.getString(R.string.stickers_already)
                StickerSave.Full in saves -> context.getString(R.string.stickers_full, StickerRules.MAX_STICKERS)
                StickerSave.TooLarge in saves -> context.getString(R.string.stickers_too_large)
                else -> context.getString(R.string.stickers_unreadable)
            }
        }
    }
}
