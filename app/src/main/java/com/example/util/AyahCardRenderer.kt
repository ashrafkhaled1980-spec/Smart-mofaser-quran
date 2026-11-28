package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.model.StudioAspectRatio
import com.example.data.model.StudioTheme
import java.io.File
import java.io.FileOutputStream

object AyahCardRenderer {

    fun renderCardBitmap(
        context: Context,
        ayahText: String,
        surahBadge: String,
        tafsirSnippet: String?,
        theme: StudioTheme,
        ratio: StudioAspectRatio,
        fontSizeSp: Float,
        goldAccent: Boolean
    ): Bitmap {
        val w = ratio.widthPx
        val h = ratio.heightPx
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // 1. Background
        when (theme) {
            StudioTheme.EMERALD_ILLUMINATION -> {
                val bgBmp = BitmapFactory.decodeResource(context.resources, R.drawable.img_studio_bg_emerald)
                drawCenterCrop(canvas, bgBmp, w, h)
                canvas.drawColor(0x55041E17)
            }
            StudioTheme.ANDALUSIAN_TWILIGHT -> {
                val bgBmp = BitmapFactory.decodeResource(context.resources, R.drawable.img_studio_bg_twilight)
                drawCenterCrop(canvas, bgBmp, w, h)
                canvas.drawColor(0x66091022)
            }
            StudioTheme.ROYAL_SAPPHIRE -> {
                val paint = Paint().apply {
                    shader = LinearGradient(
                        0f, 0f, w.toFloat(), h.toFloat(),
                        intArrayOf(0xFF0A1633.toInt(), 0xFF13294B.toInt(), 0xFF071126.toInt()),
                        null, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
            }
            StudioTheme.WARM_PARCHMENT -> {
                val paint = Paint().apply {
                    shader = LinearGradient(
                        0f, 0f, 0f, h.toFloat(),
                        intArrayOf(0xFFFBF6EA.toInt(), 0xFFF2E6CE.toInt()),
                        null, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
            }
            StudioTheme.DESERT_SUNSET -> {
                val paint = Paint().apply {
                    shader = LinearGradient(
                        0f, 0f, w.toFloat(), h.toFloat(),
                        intArrayOf(0xFF3E1F13.toInt(), 0xFF7D4523.toInt(), 0xFF28130B.toInt()),
                        null, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
            }
            StudioTheme.OBSIDIAN_MINIMAL -> {
                val paint = Paint().apply {
                    shader = LinearGradient(
                        0f, 0f, 0f, h.toFloat(),
                        intArrayOf(0xFF0F1715.toInt(), 0xFF070C0A.toInt()),
                        null, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
            }
        }

        val isLight = theme == StudioTheme.WARM_PARCHMENT
        val primaryTextColor = if (isLight) 0xFF152922.toInt() else 0xFFFDF8EE.toInt()
        val accentColor = if (goldAccent) {
            if (isLight) 0xFF9C721D.toInt() else 0xFFE6C068.toInt()
        } else {
            if (isLight) 0xFF0B4F3E.toInt() else 0xFF74DEC0.toInt()
        }

        // 2. Ornate Double Islamic Border
        val marginOuter = w * 0.055f
        val marginInner = w * 0.072f
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = accentColor
            strokeWidth = 4f
        }
        canvas.drawRoundRect(
            RectF(marginOuter, marginOuter, w - marginOuter, h - marginOuter),
            28f, 28f, borderPaint
        )
        borderPaint.strokeWidth = 2f
        borderPaint.alpha = 180
        canvas.drawRoundRect(
            RectF(marginInner, marginInner, w - marginInner, h - marginInner),
            20f, 20f, borderPaint
        )

        val amiriTypeface = ResourcesCompat.getFont(context, R.font.amiri) ?: Typeface.SERIF
        val cairoTypeface = ResourcesCompat.getFont(context, R.font.cairo) ?: Typeface.SANS_SERIF

        // 3. Ayah Text
        val contentWidth = (w * 0.78f).toInt()
        val scale = w / 400f
        val ayahPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryTextColor
            textSize = fontSizeSp * scale * 1.15f
            typeface = amiriTypeface
        }
        val ayahLayout = StaticLayout.Builder
            .obtain("﴿ $ayahText ﴾", 0, ayahText.length + 4, ayahPaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(12f, 1.25f)
            .build()

        // 4. Optional Tafsir
        val tafsirLayout = if (!tafsirSnippet.isNullOrBlank()) {
            val tafsirPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = primaryTextColor
                alpha = 215
                textSize = (fontSizeSp * 0.56f).coerceAtLeast(13f) * scale
                typeface = cairoTypeface
            }
            StaticLayout.Builder
                .obtain(tafsirSnippet, 0, tafsirSnippet.length, tafsirPaint, contentWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(6f, 1.15f)
                .build()
        } else null

        val badgeHeight = 64f
        val totalBlockHeight = ayahLayout.height +
            (if (tafsirLayout != null) tafsirLayout.height + 36f else 0f) +
            badgeHeight + 48f

        var currentY = ((h - totalBlockHeight) / 2f).coerceAtLeast(marginInner + 40f)

        canvas.save()
        canvas.translate((w - contentWidth) / 2f, currentY)
        ayahLayout.draw(canvas)
        canvas.restore()
        currentY += ayahLayout.height + 34f

        if (tafsirLayout != null) {
            canvas.save()
            canvas.translate((w - contentWidth) / 2f, currentY)
            tafsirLayout.draw(canvas)
            canvas.restore()
            currentY += tafsirLayout.height + 34f
        }

        // 5. Surah & Verse Pill Badge
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = 36f * (w / 1080f)
            typeface = cairoTypeface
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(surahBadge, w / 2f, currentY + 32f, badgePaint)

        // Subtle Footer Brand
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            alpha = 180
            textSize = 24f * (w / 1080f)
            typeface = cairoTypeface
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("مؤذن ومصحف المفسر الذكي", w / 2f, h - marginInner - 28f, footerPaint)

        return bitmap
    }

    private fun drawCenterCrop(canvas: Canvas, src: Bitmap, targetW: Int, targetH: Int) {
        val srcRatio = src.width.toFloat() / src.height
        val targetRatio = targetW.toFloat() / targetH
        val rect = if (srcRatio > targetRatio) {
            val cropW = (src.height * targetRatio).toInt()
            val left = (src.width - cropW) / 2
            Rect(left, 0, left + cropW, src.height)
        } else {
            val cropH = (src.width / targetRatio).toInt()
            val top = (src.height - cropH) / 2
            Rect(0, top, src.width, top + cropH)
        }
        canvas.drawBitmap(src, rect, Rect(0, 0, targetW, targetH), null)
    }

    fun saveBitmapToGallery(context: Context, bitmap: Bitmap, fileName: String): Boolean {
        return try {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "$fileName.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/MuadhinMushaf")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun shareBitmap(context: Context, bitmap: Bitmap, title: String) {
        val dir = File(context.cacheDir, "cards").apply { mkdirs() }
        val file = File(dir, "ayah_card_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, title))
    }
}
