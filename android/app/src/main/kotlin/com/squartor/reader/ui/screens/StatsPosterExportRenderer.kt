package com.squartor.reader.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

internal data class PosterTileSpec(
    val id: String,
    val title: String,
    val author: String = "",
    val coverPath: String?,
    val seconds: Int,
    val fallbackArgb: Int,
    val volumeCount: Int = 1,
)

/**
 * Renders a 1080×1440 panoramic gallery PNG where every book cover is preserved at its
 * true uncropped native aspect ratio, sized proportionally by reading time, matching
 * the live StatsScreen `全部` panoramic overview frame.
 */
internal object StatsPosterExportRenderer {

    private const val WIDTH = 1080
    private const val HEIGHT = 1440

    fun renderPng(
        periodTitle: String,
        durationHeadline: String,
        subtitleText: String,
        inputs: List<UncroppedPosterInput>,
        tileSpecs: Map<String, PosterTileSpec>,
        isDark: Boolean,
        accentArgb: Int,
        hideTitles: Boolean = false,
    ): ByteArray {
        val bmp = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgArgb = if (isDark) 0xFF0C0D12.toInt() else 0xFFF5F6FA.toInt()
        canvas.drawColor(bgArgb)

        // Clean editorial header at top
        val headPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDark) 0xFFFFFFFF.toInt() else 0xFF151720.toInt()
            textSize = 54f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(durationHeadline, 48f, 102f, headPaint)

        val subHeadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDark) 0xB8FFFFFF.toInt() else 0xA8222634.toInt()
            textSize = 25f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        canvas.drawText("$periodTitle · $subtitleText", 50f, 146f, subHeadPaint)

        // Clean zero-gap weighted mosaic container filling the poster stage cleanly
        val mosaicBounds = RectF(36f, 184f, WIDTH - 36f, HEIGHT - 96f)
        val layoutRes = UncroppedPosterCanvasLayout.layout(
            items = inputs.take(36),
            granularity = StatsGranularity.All,
            viewportWidth = mosaicBounds.width(),
            viewportHeight = mosaicBounds.height(),
            includeZeroSecondItems = true,
        )

        val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        // Clip the entire zero-gap solid mosaic block cleanly to one subtle rounded gallery rect
        val mosaicClip = Path().apply {
            addRoundRect(mosaicBounds, 20f, 20f, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(mosaicClip)

        for (tile in layoutRes.tiles) {
            val spec = tileSpecs[tile.id] ?: continue
            val tileRect = RectF(
                mosaicBounds.left + tile.x.roundToInt().toFloat(),
                mosaicBounds.top + tile.y.roundToInt().toFloat(),
                mosaicBounds.left + (tile.x + tile.width).roundToInt().toFloat(),
                mosaicBounds.top + (tile.y + tile.height).roundToInt().toFloat(),
            )
            if (tileRect.width() < 4f || tileRect.height() < 4f) continue

            canvas.save()
            canvas.clipRect(tileRect)

            canvas.drawColor(spec.fallbackArgb)

            val coverBmp = spec.coverPath?.let {
                decodeCoverForPoster(it, tileRect.width().roundToInt(), tileRect.height().roundToInt())
            }
            if (coverBmp != null) {
                drawExactFitCover(canvas, coverBmp, tileRect, bmpPaint)
                coverBmp.recycle()
            } else {
                val clothPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        tileRect.left,
                        tileRect.top,
                        tileRect.right,
                        tileRect.bottom,
                        spec.fallbackArgb,
                        0xFF171922.toInt(),
                        Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(tileRect, clothPaint)
            }

            if (!hideTitles && tileRect.width() >= 140f && tileRect.height() >= 160f) {
                val scrimTop = tileRect.bottom - tileRect.height() * 0.36f
                val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        tileRect.left,
                        scrimTop,
                        tileRect.left,
                        tileRect.bottom,
                        intArrayOf(0x0007080D, 0x7007080D, 0xCC07080D.toInt()),
                        floatArrayOf(0f, 0.48f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(tileRect.left, scrimTop, tileRect.right, tileRect.bottom, scrimPaint)

                val pad = (tileRect.width() * 0.06f).coerceIn(10f, 20f)
                val availW = (tileRect.width() - pad * 2f).coerceAtLeast(36f)
                val titleSize = when {
                    tileRect.width() >= 420f -> 30f
                    tileRect.width() >= 280f -> 24f
                    tileRect.width() >= 200f -> 20f
                    else -> 16f
                }
                val subSize = (titleSize * 0.72f).coerceIn(13f, 21f)

                val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xD8FFFFFF.toInt()
                    textSize = subSize
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    setShadowLayer(6f, 0f, 2f, 0xCC000000.toInt())
                }
                val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xF7FFFFFF.toInt()
                    textSize = titleSize
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    setShadowLayer(8f, 0f, 2f, 0xCC000000.toInt())
                }

                val subY = tileRect.bottom - pad
                canvas.drawText(ellipsize(formatPosterDuration(spec.seconds), subPaint, availW), tileRect.left + pad, subY, subPaint)
                val titleY = subY - subSize - 6f
                canvas.drawText(ellipsize(spec.title, titlePaint, availW), tileRect.left + pad, titleY, titlePaint)
            }

            // Top-left series badge
            if (spec.volumeCount > 1 && tileRect.width() >= 160f) {
                val tagText = "系列 · ${spec.volumeCount}卷"
                val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xF0FFFFFF.toInt()
                    textSize = 18f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                val tagW = tagPaint.measureText(tagText) + 18f
                val tagRect = RectF(tileRect.left + 12f, tileRect.top + 12f, tileRect.left + 12f + tagW, tileRect.top + 42f)
                canvas.drawRoundRect(tagRect, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xA60A0C12.toInt() })
                canvas.drawText(tagText, tagRect.left + 9f, tagRect.bottom - 9f, tagPaint)
            }

            // Crisp reference-style dark outer hairline + subtle bright inner bezel
            val outerEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2.5f
                color = 0xCC11131A.toInt()
            }
            val innerEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.2f
                color = 0x38FFFFFF
            }
            canvas.drawRect(tileRect, outerEdge)
            canvas.drawRect(
                tileRect.left + 2f,
                tileRect.top + 2f,
                tileRect.right - 2f,
                tileRect.bottom - 2f,
                innerEdge,
            )

            canvas.restore()
        }
        canvas.restore() // close mosaic outer rounded clip

        // Clean bottom-right watermark
        val dateStamp = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val wmText = "SQuartor · $dateStamp"
        val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDark) 0x99FFFFFF.toInt() else 0x88222634.toInt()
            textSize = 22f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        val wmW = wmPaint.measureText(wmText)
        canvas.drawText(wmText, WIDTH - wmW - 44f, HEIGHT - 40f, wmPaint)

        // Subtle accent dot on bottom-left
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentArgb }
        canvas.drawCircle(54f, HEIGHT - 48f, 7f, dotPaint)

        val baos = ByteArrayOutputStream(256 * 1024)
        bmp.compress(Bitmap.CompressFormat.PNG, 95, baos)
        bmp.recycle()
        return baos.toByteArray()
    }

    private fun decodeCoverForPoster(path: String, reqW: Int, reqH: Int): Bitmap? {
        val f = File(path)
        if (!f.isFile || f.length() <= 0L) return null
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.absolutePath, opts)
            var sample = 1
            val targetMax = maxOf(reqW, reqH, 300)
            while ((opts.outWidth / sample) > targetMax * 2 || (opts.outHeight / sample) > targetMax * 2) {
                sample *= 2
            }
            BitmapFactory.decodeFile(
                f.absolutePath,
                BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                },
            )
        }.getOrNull()
    }

    private fun drawExactFitCover(canvas: Canvas, src: Bitmap, dst: RectF, paint: Paint) {
        val srcRatio = src.width.toFloat() / src.height.toFloat().coerceAtLeast(1f)
        val dstRatio = dst.width() / dst.height().coerceAtLeast(1f)
        val cropRect = if (srcRatio > dstRatio) {
            val cropW = (src.height * dstRatio).roundToInt().coerceIn(1, src.width)
            val left = ((src.width - cropW) / 2).coerceAtLeast(0)
            Rect(left, 0, left + cropW, src.height)
        } else {
            val cropH = (src.width / dstRatio).roundToInt().coerceIn(1, src.height)
            // Portrait head-safe upper-third framing so characters' faces & heads are never sliced
            val top = ((src.height - cropH) * 0.18f).roundToInt().coerceIn(0, (src.height - cropH).coerceAtLeast(0))
            Rect(0, top, src.width, top + cropH)
        }
        canvas.drawBitmap(src, cropRect, dst, paint)
    }

    private fun formatPosterDuration(seconds: Int): String {
        if (seconds <= 0) return "0 分钟"
        val minTotal = roundedDurationMinutes(seconds)
        val h = minTotal / 60
        val m = minTotal % 60
        return when {
            h > 0 && m > 0 -> "${h}小时${m}分"
            h > 0 -> "${h}小时"
            minTotal > 0 -> "${minTotal}分钟"
            else -> "${seconds}秒"
        }
    }

    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end.coerceAtLeast(1)) + "…"
    }
}
