package com.gopinath.friendtrap.ui.common

import com.baniantree.lang.tr
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

enum class ShareChannel(val key: String, val pkg: String?) {
    WHATSAPP("whatsapp", "com.whatsapp"), INSTAGRAM("instagram", "com.instagram.android"),
    TELEGRAM("telegram", "org.telegram.messenger"), MORE("system", null), COPY("copy", null), QR("qr", null)
}

object Sharing {
    fun copy(context: Context, label: String, text: String) {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, text))
    }

    /** Sends text to one app, falling back to the system share sheet if it isn't installed. */
    fun shareText(context: Context, text: String, channel: ShareChannel) {
        val base = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, tr(text)) }
        val pkg = channel.pkg
        if (pkg != null) {
            try { context.startActivity(Intent(base).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return }
            catch (_: ActivityNotFoundException) { if (channel == ShareChannel.WHATSAPP) runCatching {
                context.startActivity(Intent(base).setPackage("com.whatsapp.w4b").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } }
        }
        context.startActivity(Intent.createChooser(base, tr("Share your FriendTrap")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun bitmapUri(context: Context, bitmap: Bitmap, name: String): Uri {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "$name.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return FileProvider.getUriForFile(context, context.packageName + ".files", file)
    }

    /** Instagram Stories share: sticker image on a gradient background, with the link copied for the user to paste. */
    fun shareToInstagramStory(context: Context, image: Bitmap, link: String): Boolean {
        val uri = bitmapUri(context, image, "story")
        val intent = Intent("com.instagram.share.ADD_TO_STORY").apply {
            setDataAndType(uri, "image/png")
            putExtra("interactive_asset_uri", uri)
            putExtra("top_background_color", "#7657F6"); putExtra("bottom_background_color", "#FF5C93")
            putExtra("content_url", link)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            setPackage("com.instagram.android")
        }
        context.grantUriPermission("com.instagram.android", uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        copy(context, "FriendTrap link", link)
        return try { context.startActivity(intent); true } catch (_: ActivityNotFoundException) { false }
    }

    fun shareImage(context: Context, image: Bitmap, text: String, name: String = "friendtrap") {
        val uri = bitmapUri(context, image, name)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"; putExtra(Intent.EXTRA_STREAM, uri); putExtra(Intent.EXTRA_TEXT, tr(text))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, tr("Share")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun openUrl(context: Context, url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun email(context: Context, to: String, subject: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$to?subject=" + Uri.encode(subject))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
