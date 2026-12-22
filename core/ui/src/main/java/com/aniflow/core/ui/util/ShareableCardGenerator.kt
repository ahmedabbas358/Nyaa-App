package com.aniflow.core.ui.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import androidx.core.content.FileProvider
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

/**
 * Renders a sleek 1080×1350 Obsidian 3×3 anime showcase & stats PNG card
 * and shares it via FileProvider using Android's native Share sheet.
 */
object ShareableCardGenerator {

    suspend fun generateAndShareStatsCard(
        context: Context,
        displayName: String,
        totalAnime: Int,
        totalEpisodes: Int,
        hoursWatched: Double,
        streakDays: Int,
        topGenres: List<String>,
        posterUrls: List<String>
    ): Result<Unit> = runCatching {
        val pngFile = withContext(Dispatchers.IO) {
            val width = 1080
            val height = 1350
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            // Obsidian background gradient
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, width.toFloat(), height.toFloat(),
                    intArrayOf(Color.parseColor("#0B0E17"), Color.parseColor("#13182A"), Color.parseColor("#090B12")),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

            // Header brand + display name
            val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#818CF8")
                textSize = 34f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText("NYAAFLOW • 3×3 SHOWCASE", 64f, 92f, accentPaint)

            val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F8FAFC")
                textSize = 56f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText(displayName.take(22), 64f, 162f, namePaint)

            // 3×3 Poster Grid
            val loader = NyaaFlowImageLoader.get(context)
            val urls = posterUrls.filter { it.isNotBlank() }.distinct().take(9)
            val loadedBitmaps = urls.map { url ->
                runCatching {
                    val req = ImageRequest.Builder(context)
                        .data(url)
                        .allowHardware(false)
                        .size(320, 440)
                        .build()
                    val res = loader.execute(req)
                    if (res is SuccessResult) (res.drawable as? BitmapDrawable)?.bitmap else null
                }.getOrNull()
            }

            val gridLeft = 64f
            val gridTop = 205f
            val gap = 24f
            val cellW = (width - 128f - gap * 2f) / 3f
            val cellH = 262f
            val cardBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1A2033") }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f
                color = Color.parseColor("#2A334E")
            }

            for (row in 0..2) {
                for (col in 0..2) {
                    val idx = row * 3 + col
                    val x = gridLeft + col * (cellW + gap)
                    val y = gridTop + row * (cellH + gap)
                    val rect = RectF(x, y, x + cellW, y + cellH)
                    canvas.drawRoundRect(rect, 20f, 20f, cardBg)
                    val bmp = loadedBitmaps.getOrNull(idx)
                    if (bmp != null) {
                        val save = canvas.save()
                        val clip = Path().apply { addRoundRect(rect, 20f, 20f, Path.Direction.CW) }
                        canvas.clipPath(clip)
                        drawCenterCrop(canvas, bmp, rect)
                        canvas.restoreToCount(save)
                    }
                    canvas.drawRoundRect(rect, 20f, 20f, borderPaint)
                }
            }

            // Stats Tiles
            val statsTop = gridTop + 3 * cellH + 2 * gap + 48f
            val tileGap = 18f
            val tileW = (width - 128f - tileGap * 3f) / 4f
            val tileBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#161C2E") }
            val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#A5B4FC")
                textSize = 42f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val lblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#94A3B8")
                textSize = 22f
                textAlign = Paint.Align.CENTER
            }
            val kpis = listOf(
                "$totalAnime" to "ANIME",
                "$totalEpisodes" to "EPISODES",
                String.format(Locale.US, "%.0fh", hoursWatched) to "WATCHED",
                "${streakDays}d" to "STREAK"
            )
            kpis.forEachIndexed { idx, (value, label) ->
                val x = gridLeft + idx * (tileW + tileGap)
                val r = RectF(x, statsTop, x + tileW, statsTop + 128f)
                canvas.drawRoundRect(r, 20f, 20f, tileBg)
                canvas.drawRoundRect(r, 20f, 20f, borderPaint)
                canvas.drawText(value, r.centerX(), r.top + 62f, valPaint)
                canvas.drawText(label, r.centerX(), r.top + 100f, lblPaint)
            }

            // Top Genres line
            if (topGenres.isNotEmpty()) {
                val genrePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#CBD5E1")
                    textSize = 26f
                }
                canvas.drawText(
                    "Top Genres: ${topGenres.take(4).joinToString("  •  ")}",
                    64f,
                    statsTop + 188f,
                    genrePaint
                )
            }

            val shareDir = File(context.cacheDir, "share").apply { mkdirs() }
            val outFile = File(shareDir, "nyaaflow_3x3_card.png")
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
            }
            bitmap.recycle()
            outFile
        }

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pngFile)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "$displayName — NyaaFlow 3×3")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share 3×3 Card").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    private fun drawCenterCrop(canvas: Canvas, bmp: Bitmap, dst: RectF) {
        val scale = maxOf(dst.width() / bmp.width.toFloat(), dst.height() / bmp.height.toFloat())
        val sw = bmp.width * scale
        val sh = bmp.height * scale
        val left = dst.left + (dst.width() - sw) / 2f
        val top = dst.top + (dst.height() - sh) / 2f
        canvas.drawBitmap(bmp, null, RectF(left, top, left + sw, top + sh), null)
    }
}
