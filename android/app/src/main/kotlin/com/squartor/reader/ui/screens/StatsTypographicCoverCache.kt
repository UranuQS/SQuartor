package com.squartor.reader.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import com.squartor.reader.model.AppPalette
import com.squartor.reader.data.TraditionalSimplifiedConverter
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import kotlin.math.abs

/**
 * 统计海报墙专用的「无封面 / TXT 出版级排版书封」离屏缓存（Style B：巨字水印杂志海报）。
 *
 * 设计约束：
 * - 色板严格与统计墙深色画布（`#0A0B0F`）及当前主题主色（`palette.primary`）统一，不使用突兀彩虹色；
 *   仅按 `book.id` 施加轻微明度与主题混色微差，让纯 TXT 整墙或混排在彩漫墙中的无封面书都自然融合。
 * - 外围陪衬画格自动走 `StatsPosterWallRenderer` 的 `activeEchoColorFilter`（黑白网点/胶片滤镜），
 *   与周边黑白漫画画格保持 100% 同色调。
 * - 书名与作者排布在中上区，刻意留空底部 28%，避免与聚焦大卡底部进度/按钮或墙面底标重影打架。
 * - 按 48 条有界 LRU 缓存为 `ImageBitmap`，144Hz 墙面滚动阶段零实时文字测量与零分配。
 */
internal object StatsTypographicCoverCache {
    private const val COVER_WIDTH_PX = 420
    private const val COVER_HEIGHT_PX = 592
    private const val MAX_ENTRIES = 48

    private val lock = Any()
    private val cache = object : LinkedHashMap<String, ImageBitmap>(MAX_ENTRIES + 1, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean =
            size > MAX_ENTRIES
    }

    fun clear() {
        synchronized(lock) { cache.clear() }
    }

    fun getOrCreate(
        book: BookEntry,
        palette: AppPalette,
        convertToSimplified: Boolean = false,
    ): ImageBitmap {
        val rawTitle = book.title
            .trim()
            .replace(Regex("\\.(epub|txt|pdf|mobi|azw3|cbz)$", RegexOption.IGNORE_CASE), "")
            .ifBlank { "未命名书籍" }
        val cleanTitle = if (convertToSimplified) {
            TraditionalSimplifiedConverter.toSimplified(rawTitle)
        } else {
            rawTitle
        }
        val rawAuthor = book.author
            .trim()
            .takeIf { it.isNotBlank() && it != "未知" && it != "未知作者" }
            .orEmpty()
        val cleanAuthor = if (convertToSimplified && rawAuthor.isNotEmpty()) {
            TraditionalSimplifiedConverter.toSimplified(rawAuthor)
        } else {
            rawAuthor
        }
        val formatLabel = resolveFormatEyebrow(book)
        val primaryArgb = palette.primary.toArgb()
        val key = "${book.id}|$cleanTitle|$cleanAuthor|$formatLabel|$primaryArgb"

        synchronized(lock) {
            cache[key]?.let { return it }
        }

        val rendered = renderPosterTypographicCover(
            bookId = book.id,
            title = cleanTitle,
            author = cleanAuthor,
            formatLabel = formatLabel,
            primaryColor = palette.primary,
        )
        synchronized(lock) {
            cache[key] = rendered
        }
        return rendered
    }

    private fun resolveFormatEyebrow(book: BookEntry): String = when {
        book.format == BookFormat.txt -> "TXT"
        book.format == BookFormat.pdf -> "PDF"
        book.format == BookFormat.epub -> "EPUB"
        book.format == BookFormat.mobi -> "MOBI"
        book.format == BookFormat.cbz -> "CBZ"
        book.format == BookFormat.webNovel -> "LIGHT NOVEL"
        book.format == BookFormat.webComic -> {
            val src = book.remoteComicMeta?.sourceName?.trim().orEmpty()
            if (src.isNotBlank()) "ONLINE · ${src.uppercase().take(12)}" else "ONLINE COMIC"
        }
        else -> book.format.name.uppercase()
    }

    private fun renderPosterTypographicCover(
        bookId: String,
        title: String,
        author: String,
        formatLabel: String,
        primaryColor: Color,
    ): ImageBitmap {
        val w = COVER_WIDTH_PX
        val h = COVER_HEIGHT_PX
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // 按 bookId 做极克制的明度与主题微调（保持和深色统计墙/主题色统一，绝不跳脱）
        val seed = abs(bookId.hashCode())
        val toneVariant = (seed % 4) / 3f // 0f..1f
        val primaryMix = 0.06f + toneVariant * 0.07f // 6%..13% 主题微染
        val topNeutral = lerp(Color(0xFF1E212B), Color(0xFF262A36), toneVariant)
        val botNeutral = lerp(Color(0xFF11131A), Color(0xFF161922), toneVariant)
        val bgTop = lerp(topNeutral, primaryColor, primaryMix).toArgb()
        val bgBottom = lerp(botNeutral, primaryColor, primaryMix * 0.65f).toArgb()
        val accentCol = lerp(primaryColor, Color.White, 0.42f).toArgb()
        val accentGlow = primaryColor.copy(alpha = 0.19f).toArgb()

        // 1) 主题统一底色渐变
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w * 0.75f, h.toFloat(),
                bgTop, bgBottom,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        // 2) 右上柔和主题径向微光
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.84f, h * 0.16f, w * 0.88f,
                intArrayOf(accentGlow, 0x00000000),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), glowPaint)

        // 3) Style B 核心：右下裁切巨幅首字水印纹理
        val watermarkChar = title.firstOrNull { !it.isWhitespace() }?.toString().orEmpty()
        if (watermarkChar.isNotEmpty()) {
            val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x12FFFFFF
                textSize = w * 0.84f
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText(watermarkChar, w * 0.99f, h * 0.82f, wmPaint)
        }

        // 4) 左上极简竖向主题色标 + 格式眉标
        val padX = 32f
        val topY = 44f
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentCol
        }
        canvas.drawRoundRect(RectF(padX, topY, padX + 5f, topY + 62f), 2.5f, 2.5f, barPaint)

        val eyebrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentCol
            textSize = 18f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        canvas.drawText(formatLabel, padX + 18f, topY + 20f, eyebrowPaint)

        // 5) 清晰前景书名（中上区排布，预留底部 28% 给墙面底标与聚焦卡 HUD，永不重影打架）
        val titleWidth = (w - padX * 2f).toInt().coerceAtLeast(120)
        val titleSizePx = when {
            title.length <= 6 -> 44f
            title.length <= 14 -> 38f
            else -> 33f
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF3F5FA.toInt()
            textSize = titleSizePx
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val titleLayout = StaticLayout.Builder.obtain(title, 0, title.length, titlePaint, titleWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(3)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setLineSpacing(6f, 1.08f)
            .build()

        val titleTop = (h * 0.36f).coerceAtLeast(topY + 92f)
        canvas.save()
        canvas.translate(padX, titleTop)
        titleLayout.draw(canvas)
        canvas.restore()

        // 6) 作者名（紧随书名下方，克制柔和灰）
        if (author.isNotEmpty()) {
            val authorPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xB8C2CADB.toInt()
                textSize = 22f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val authorEllipsized = TextUtils.ellipsize(
                author,
                authorPaint,
                titleWidth.toFloat(),
                TextUtils.TruncateAt.END,
            ).toString()
            val authorY = (titleTop + titleLayout.height + 34f).coerceAtMost(h * 0.72f)
            canvas.drawText(authorEllipsized, padX, authorY, authorPaint)
        }

        // 7) 极轻 1px 内缘高光，纯 TXT 整墙相邻画格也有清晰出版分界
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
            color = 0x16FFFFFF
        }
        canvas.drawRect(0.75f, 0.75f, w - 0.75f, h - 0.75f, rimPaint)

        return bitmap.asImageBitmap()
    }
}
