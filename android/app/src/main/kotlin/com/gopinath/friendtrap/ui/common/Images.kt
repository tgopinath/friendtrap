package com.gopinath.friendtrap.ui.common

import com.baniantree.lang.tr
import android.graphics.*
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

object QrCode {
    fun bitmap(content: String, size: Int = 720, dark: Int = 0xFF211B35.toInt(), light: Int = Color.WHITE): Bitmap {
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size,
            mapOf(EncodeHintType.MARGIN to 1, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M))
        val pixels = IntArray(size * size) { i -> if (matrix[i % size, i / size]) dark else light }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }
}

/**
 * Draws shareable cards with the platform Canvas (no screenshots of UI), sized for Stories (1080x1920)
 * or square posts. Branding + headline + score ring + link.
 */
object CardRenderer {
    private fun gradient(w: Float, h: Float) = LinearGradient(0f, 0f, w, h, intArrayOf(0xFF7657F6.toInt(), 0xFFB05CE8.toInt(), 0xFFFF5C93.toInt()), null, Shader.TileMode.CLAMP)
    private fun paint(size: Float, bold: Boolean = true, color: Int = Color.WHITE) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size; this.color = color; typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL); textAlign = Paint.Align.CENTER
    }

    private fun wrap(canvas: Canvas, text: String, x: Float, y: Float, maxWidth: Float, p: Paint, lineHeight: Float): Float {
        var line = ""; var cy = y
        // Chinese and Japanese have no spaces, so they wrap between any two characters.
        val cjk = text.any { it in '\u3040'..'\u9fff' }
        (if (cjk) text.map { it.toString() } else text.split(" ")).forEach { word ->
            val test = if (line.isEmpty()) word else if (cjk) line + word else "$line $word"
            if (p.measureText(test) > maxWidth && line.isNotEmpty()) { canvas.drawText(line, x, cy, p); cy += lineHeight; line = word } else line = test
        }
        if (line.isNotEmpty()) { canvas.drawText(line, x, cy, p); cy += lineHeight }
        return cy
    }

    fun resultCard(headline: String, score: Int, categoryLabel: String, link: String, story: Boolean = true): Bitmap {
        val w = 1080; val h = if (story) 1920 else 1080
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { shader = gradient(w.toFloat(), h.toFloat()) })
        val cx = w / 2f
        var y = if (story) 260f else 120f
        c.drawText("FriendTrap", cx, y, paint(64f)); y += 70f
        c.drawText(tr("How well do your friends really know you?"), cx, y, paint(34f, false, 0xDDFFFFFF.toInt()))
        y += if (story) 160f else 60f
        val r = if (story) 260f else 190f
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 44f; strokeCap = Paint.Cap.ROUND; color = 0x40FFFFFF }
        val oval = RectF(cx - r, y, cx + r, y + 2 * r)
        c.drawArc(oval, 0f, 360f, false, ring)
        ring.color = 0xFFFFC857.toInt(); c.drawArc(oval, -90f, 360f * score / 100f, false, ring)
        c.drawText("$score%", cx, y + r + 40f, paint(if (story) 150f else 110f))
        y += 2 * r + 120f
        y = wrap(c, tr(headline), cx, y, w - 160f, paint(if (story) 64f else 52f), if (story) 80f else 64f)
        y += 20f
        c.drawText(tr(categoryLabel), cx, y, paint(44f, false)); y += if (story) 140f else 80f
        val pill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF }
        val lp = paint(36f)
        val lw = lp.measureText(link) + 80f
        c.drawRoundRect(RectF(cx - lw / 2, y - 60f, cx + lw / 2, y + 30f), 45f, 45f, pill)
        c.drawText(link, cx, y, lp)
        return bmp
    }

    fun inviteCard(ownerName: String, quizTitle: String, link: String, qr: Bitmap?): Bitmap {
        val w = 1080; val h = 1920
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { shader = gradient(w.toFloat(), h.toFloat()) })
        val cx = w / 2f
        c.drawText("FriendTrap", cx, 260f, paint(64f))
        var y = 520f
        y = wrap(c, tr("Think you know $ownerName? 😏"), cx, y, w - 160f, paint(80f), 96f)
        y = wrap(c, quizTitle, cx, y + 20f, w - 200f, paint(48f, false), 60f)
        if (qr != null) {
            val s = 560
            val left = cx - s / 2f; val top = y + 80f
            c.drawRoundRect(RectF(left - 30, top - 30, left + s + 30, top + s + 30), 48f, 48f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            c.drawBitmap(Bitmap.createScaledBitmap(qr, s, s, false), left, top, null)
            y = top + s + 140f
        }
        c.drawText(tr("Take the challenge:"), cx, y, paint(40f, false)); y += 70f
        c.drawText(link, cx, y, paint(40f))
        return bmp
    }
}
