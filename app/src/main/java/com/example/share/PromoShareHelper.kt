package com.example.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.audio.formatDuration
import com.example.data.model.CoverPreset
import com.example.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object PromoShareHelper {

    fun buildShareText(song: Song): String {
        val sb = StringBuilder()
        sb.append("\uD83C\uDFB5 ").append(song.title).append(" — ").append(song.artistName)
        if (song.genre.isNotBlank()) {
            sb.append(" (").append(song.genre).append(")")
        }
        sb.append("\n\n")
        if (song.promoMessage.isNotBlank()) {
            sb.append(song.promoMessage).append("\n\n")
        } else {
            sb.append("Découvre ma nouvelle chanson sur Bingwa Muzika !\n\n")
        }
        if (song.shareLink.isNotBlank()) {
            sb.append("\uD83D\uDD17 Écouter ici : ").append(song.shareLink).append("\n")
        }
        sb.append("Partagé via Bingwa Muzika")
        return sb.toString()
    }

    fun shareTextAndLink(context: Context, song: Song) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "${song.title} — ${song.artistName}")
            putExtra(Intent.EXTRA_TEXT, buildShareText(song))
        }
        val chooser = Intent.createChooser(sendIntent, "Partager ${song.title}")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    suspend fun sharePromoCard(context: Context, song: Song): Result<Unit> = runCatching {
        val cardFile = renderPromoCardPng(context, song)
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            cardFile
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_TEXT, buildShareText(song))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, "Partager la carte promo")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    suspend fun shareAudioFile(context: Context, song: Song): Result<Unit> = runCatching {
        require(song.localAudioUri.isNotBlank()) {
            "Importez d'abord un fichier audio pour l'envoyer."
        }
        val cachedAudio = copyAudioToCache(context, song)
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            cachedAudio
        )
        val mime = context.contentResolver.getType(Uri.parse(song.localAudioUri)) ?: "audio/*"
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_TEXT, buildShareText(song))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, "Envoyer le fichier audio")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    private suspend fun copyAudioToCache(context: Context, song: Song): File =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "shared_audio").apply { mkdirs() }
            val safeName = song.audioFileName
                .ifBlank { "${song.title}.mp3" }
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val destFile = File(dir, safeName)
            val sourceUri = Uri.parse(song.localAudioUri)
            if (sourceUri.scheme == "file" && sourceUri.path == destFile.absolutePath && destFile.exists()) {
                return@withContext destFile
            }
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            } ?: error("Impossible d'ouvrir le fichier audio sélectionné.")
            destFile
        }

    private suspend fun renderPromoCardPng(context: Context, song: Song): File =
        withContext(Dispatchers.IO) {
            val width = 1080
            val height = 1350
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            // Vert forêt & violet électrique gradient backdrop
            val bgPaint = Paint().apply {
                shader = LinearGradient(
                    0f, 0f, width.toFloat(), height.toFloat(),
                    intArrayOf(
                        Color.parseColor("#0A1B13"),
                        Color.parseColor("#163426"),
                        Color.parseColor("#1D1338")
                    ),
                    floatArrayOf(0f, 0.58f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

            // Subtle electric violet glow behind cover
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(56, 157, 78, 255)
            }
            canvas.drawCircle(width * 0.5f, 430f, 380f, glowPaint)

            val outfitFace = ResourcesCompat.getFont(context, R.font.outfit) ?: Typeface.DEFAULT_BOLD
            val bodyFace = ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) ?: Typeface.DEFAULT
            val monoFace = ResourcesCompat.getFont(context, R.font.jetbrains_mono) ?: Typeface.MONOSPACE

            // Top brand pill
            val pillRect = RectF(90f, 70f, 430f, 134f)
            val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(54, 157, 78, 255)
            }
            canvas.drawRoundRect(pillRect, 32f, 32f, pillPaint)
            val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#EADBC8")
                textSize = 30f
                typeface = Typeface.create(outfitFace, Typeface.BOLD)
            }
            canvas.drawText("BINGWA MUZIKA", 122f, 113f, brandPaint)

            // Status / Duration badge on top right
            val badgeText = if (song.durationMs > 0L) formatDuration(song.durationMs) else "NOUVEAU SINGLE"
            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#C2B5A3")
                textSize = 26f
                typeface = monoFace
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText(badgeText, width - 90f, 113f, badgePaint)

            // Square album cover with rounded corners
            val coverSize = 720f
            val coverLeft = (width - coverSize) / 2f
            val coverTop = 180f
            val coverRect = RectF(coverLeft, coverTop, coverLeft + coverSize, coverTop + coverSize)
            val coverBitmap = loadCoverBitmap(context, song)
            if (coverBitmap != null) {
                val saveCount = canvas.save()
                val clipPath = android.graphics.Path().apply {
                    addRoundRect(coverRect, 44f, 44f, android.graphics.Path.Direction.CW)
                }
                canvas.clipPath(clipPath)
                val srcRect = centerCropRect(coverBitmap.width, coverBitmap.height)
                canvas.drawBitmap(coverBitmap, srcRect, coverRect, Paint(Paint.FILTER_BITMAP_FLAG))
                canvas.restoreToCount(saveCount)
                coverBitmap.recycle()
            }

            // Cover electric violet & sand beige border
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 5f
                color = Color.argb(170, 157, 78, 255)
            }
            canvas.drawRoundRect(coverRect, 44f, 44f, borderPaint)

            // Song title
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F6EFE4")
                textSize = 58f
                typeface = Typeface.create(outfitFace, Typeface.BOLD)
            }
            val titleLayout = StaticLayout.Builder
                .obtain(song.title, 0, song.title.length, titlePaint, width - 180)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setMaxLines(2)
                .build()
            canvas.save()
            canvas.translate(90f, 940f)
            titleLayout.draw(canvas)
            canvas.restore()

            // Artist + Genre line
            val artistY = 940f + titleLayout.height + 24f
            val artistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#EADBC8")
                textSize = 34f
                typeface = Typeface.create(bodyFace, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val artistLine = if (song.genre.isNotBlank()) "${song.artistName}  •  ${song.genre}" else song.artistName
            canvas.drawText(artistLine, width / 2f, artistY, artistPaint)

            // Promo quote
            val promoText = song.promoMessage.ifBlank { "Écoutez mon nouveau titre en avant-première !" }
            val promoPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#D6C7B3")
                textSize = 30f
                typeface = bodyFace
            }
            val promoLayout = StaticLayout.Builder
                .obtain(promoText, 0, promoText.length, promoPaint, width - 200)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setMaxLines(3)
                .build()
            canvas.save()
            canvas.translate(100f, artistY + 42f)
            promoLayout.draw(canvas)
            canvas.restore()

            // Decorative soundwave bars at bottom in electric violet
            val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#9D4EFF")
            }
            val barHeights = listOf(16, 30, 48, 28, 56, 38, 62, 42, 52, 26, 44, 22, 34, 18)
            val totalBarsWidth = barHeights.size * 22f
            var barX = (width - totalBarsWidth) / 2f
            val barCenterY = height - 88f
            barHeights.forEach { h ->
                val rect = RectF(barX, barCenterY - h / 2f, barX + 10f, barCenterY + h / 2f)
                canvas.drawRoundRect(rect, 5f, 5f, barPaint)
                barX += 22f
            }

            val outDir = File(context.cacheDir, "shared_cards").apply { mkdirs() }
            val outFile = File(outDir, "bingwa_carte_${song.id.ifBlank { "promo" }}.png")
            FileOutputStream(outFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            bitmap.recycle()
            outFile
        }

    private fun loadCoverBitmap(context: Context, song: Song): Bitmap? {
        if (song.coverPreset == CoverPreset.CUSTOM.key && song.localCoverUri.isNotBlank()) {
            try {
                context.contentResolver.openInputStream(Uri.parse(song.localCoverUri))?.use { stream ->
                    val decoded = BitmapFactory.decodeStream(stream)
                    if (decoded != null) return decoded
                }
            } catch (_: Exception) {
            }
        }
        val resId = when (CoverPreset.fromKey(song.coverPreset)) {
            CoverPreset.ELECTRIC -> R.drawable.img_artist_electric
            CoverPreset.STUDIO -> R.drawable.img_studio_hero
            CoverPreset.ACOUSTIC, CoverPreset.CUSTOM -> R.drawable.img_artist_acoustic
        }
        return BitmapFactory.decodeResource(context.resources, resId)
    }

    private fun centerCropRect(w: Int, h: Int): Rect {
        val side = minOf(w, h)
        val left = (w - side) / 2
        val top = (h - side) / 2
        return Rect(left, top, left + side, top + side)
    }
}
