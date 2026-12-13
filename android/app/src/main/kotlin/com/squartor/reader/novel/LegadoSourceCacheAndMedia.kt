package com.squartor.reader.novel

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.squartor.reader.data.EpubBlock
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.toHardwareBitmapOrSelf
import com.squartor.reader.ui.screens.OnlineComicCoverAccentCache
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * 按写入频次节流触发磁盘缓存上限清理（默认上限 150 MB，超限时按最旧修改时间清理至 120 MB）。
 */
internal fun LegadoSourceRepository.maybePruneDiskCache() {
    if (diskCacheWritesSincePrune.incrementAndGet() % LegadoSourceRepository.DISK_CACHE_PRUNE_WRITE_INTERVAL == 0) {
        pruneDiskCacheIfNeeded()
    }
}

internal fun LegadoSourceRepository.pruneDiskCacheIfNeededImpl(
    maxBytes: Long = LegadoSourceRepository.DEFAULT_DISK_CACHE_MAX_BYTES,
    targetBytes: Long = LegadoSourceRepository.DEFAULT_DISK_CACHE_TARGET_BYTES,
) {
    runCatching {
        val dirs = listOf(chaptersCacheDir, coversCacheDir, illustrationsCacheDir)
        val files = ArrayList<File>()
        var totalBytes = 0L
        for (dir in dirs) {
            if (!dir.exists() || !dir.isDirectory) continue
            dir.listFiles()?.forEach { f ->
                if (f.isFile) {
                    val len = f.length()
                    totalBytes += len
                    files.add(f)
                }
            }
        }
        if (totalBytes <= maxBytes) return
        files.sortBy { it.lastModified() }
        val safeTarget = targetBytes.coerceAtMost(maxBytes)
        for (f in files) {
            if (totalBytes <= safeTarget) break
            val len = f.length()
            if (f.delete()) {
                totalBytes = (totalBytes - len).coerceAtLeast(0L)
            }
        }
    }
}

private fun LegadoSourceRepository.chapterCacheFile(cacheKey: String): File =
    File(chaptersCacheDir, "${sha1Hex(cacheKey)}.json")

internal fun LegadoSourceRepository.readCachedChapterBlocksFromDisk(cacheKey: String): List<EpubBlock>? = runCatching {
    val f = chapterCacheFile(cacheKey)
    if (!f.exists() || f.length() < 4L) return null
    val arr = JSONArray(f.readText(Charsets.UTF_8))
    buildList {
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val kind = o.optString("k", "paragraph")
            val rawText = o.optString("t", "")
            val text = if (kind == "paragraph") {
                LegadoRuleEngine.sanitizeNovelParagraphText(rawText)
            } else {
                rawText
            }
            val img = o.optString("img", "").takeIf { it.isNotEmpty() }
            if (kind == "paragraph" && text.isEmpty() && img == null) continue
            add(
                EpubBlock(
                    kind = kind,
                    text = text,
                    imageSrc = img,
                ),
            )
        }
    }.takeIf { it.isNotEmpty() }
}.getOrNull()

internal fun LegadoSourceRepository.writeCachedChapterBlocksToDisk(cacheKey: String, blocks: List<EpubBlock>) {
    runCatching {
        chaptersCacheDir.mkdirs()
        val arr = JSONArray()
        blocks.forEach { b ->
            arr.put(
                JSONObject().apply {
                    put("k", b.kind)
                    put("t", b.text)
                    if (!b.imageSrc.isNullOrBlank()) put("img", b.imageSrc)
                },
            )
        }
        chapterCacheFile(cacheKey).writeText(arr.toString(), Charsets.UTF_8)
        maybePruneDiskCache()
    }
}

internal fun LegadoSourceRepository.getCachedCoverBitmapImpl(sourceUrl: String, coverUrl: String): Bitmap? {
    if (coverUrl.isBlank()) return null
    val key = "$sourceUrl::$coverUrl"
    return synchronized(coverBitmapCacheLock) { coverBitmapCache[key] }?.takeIf { !it.isRecycled }
}

internal fun LegadoSourceRepository.isCoverKnownMissingImpl(sourceUrl: String, coverUrl: String): Boolean {
    if (coverUrl.isBlank()) return true
    return "$sourceUrl::$coverUrl" in knownMissingCovers
}

internal suspend fun LegadoSourceRepository.loadCoverBitmapImpl(sourceUrl: String, coverUrl: String): Bitmap? {
    if (coverUrl.isBlank()) return null
    val cacheKey = "$sourceUrl::$coverUrl"
    synchronized(coverBitmapCacheLock) { coverBitmapCache[cacheKey] }
        ?.takeIf { !it.isRecycled }
        ?.let { return it }
    if (cacheKey in knownMissingCovers) return null
    val ownedDeferred = CompletableDeferred<Bitmap?>()
    val existing = inFlightCoverLoads.putIfAbsent(cacheKey, ownedDeferred)
    if (existing != null) return existing.await()
    var result: Bitmap? = null
    try {
        result = withContext(Dispatchers.IO) {
            val diskFile = File(coversCacheDir, "${sha1Hex(cacheKey)}.img")
            if (diskFile.exists() && diskFile.length() > 64L) {
                val finalized = coverDecodeSemaphore.withPermit {
                    decodeAndFinalizeCover(
                        decodeBounds = { opts -> BitmapFactory.decodeFile(diskFile.absolutePath, opts) },
                        decodeBitmap = { opts -> BitmapFactory.decodeFile(diskFile.absolutePath, opts) },
                    )
                }
                if (finalized != null) {
                    knownMissingCovers.remove(cacheKey)
                    putCoverBitmapLru(cacheKey, finalized)
                    return@withContext finalized
                }
            }
            val src = findSource(sourceUrl)
            val effectiveCoverUrl = if (src != null) rewriteUrlIfSourceRedirected(sourceUrl, src, coverUrl) else coverUrl
            val headers = buildImageHeaders(src, src?.bookSourceUrl ?: sourceUrl, effectiveCoverUrl)
            val resp = runCatching { httpClient.execute("GET", effectiveCoverUrl, headers, null) }.getOrNull()
                ?: return@withContext null
            if (resp.status !in 200..299 || resp.bodyBytes.isEmpty()) {
                knownMissingCovers.add(cacheKey)
                return@withContext null
            }
            runCatching {
                diskFile.parentFile?.mkdirs()
                diskFile.writeBytes(resp.bodyBytes)
                maybePruneDiskCache()
            }
            val finalized = coverDecodeSemaphore.withPermit {
                decodeAndFinalizeCover(
                    decodeBounds = { opts -> BitmapFactory.decodeByteArray(resp.bodyBytes, 0, resp.bodyBytes.size, opts) },
                    decodeBitmap = { opts -> BitmapFactory.decodeByteArray(resp.bodyBytes, 0, resp.bodyBytes.size, opts) },
                )
            }
            if (finalized != null) {
                knownMissingCovers.remove(cacheKey)
                putCoverBitmapLru(cacheKey, finalized)
                return@withContext finalized
            }
            knownMissingCovers.add(cacheKey)
            null
        }
        return result
    } finally {
        inFlightCoverLoads.remove(cacheKey, ownedDeferred)
        if (!ownedDeferred.isCompleted) ownedDeferred.complete(result)
    }
}

internal suspend fun LegadoSourceRepository.fetchInlineIllustrationFileImpl(sourceUrl: String, imageUrl: String): File? = withContext(Dispatchers.IO) {
    if (imageUrl.isBlank()) return@withContext null
    val outFile = File(illustrationsCacheDir, "${sha1Hex("$sourceUrl::$imageUrl")}.img")
    if (outFile.exists() && outFile.length() > 64L) return@withContext outFile
    val src = findSource(sourceUrl)
    val effectiveImageUrl = if (src != null) rewriteUrlIfSourceRedirected(sourceUrl, src, imageUrl) else imageUrl
    val headers = buildImageHeaders(src, src?.bookSourceUrl ?: sourceUrl, effectiveImageUrl)
    val resp = runCatching { httpClient.execute("GET", effectiveImageUrl, headers, null) }.getOrNull()
        ?: return@withContext null
    if (resp.status !in 200..299 || resp.bodyBytes.isEmpty()) return@withContext null
    outFile.parentFile?.mkdirs()
    val tmp = File(outFile.parentFile, "${outFile.name}.tmp")
    tmp.writeBytes(resp.bodyBytes)
    if (!tmp.renameTo(outFile)) {
        outFile.writeBytes(resp.bodyBytes)
        tmp.delete()
    }
    maybePruneDiskCache()
    outFile
}

private fun LegadoSourceRepository.buildImageHeaders(
    src: LegadoBookSource?,
    sourceUrl: String,
    imageUrl: String = "",
): Map<String, String> {
    val headers = linkedMapOf<String, String>()
    val srcHost = runCatching { java.net.URL(sourceUrl).host.lowercase() }.getOrDefault("")
    val imgHost = runCatching { java.net.URL(imageUrl).host.lowercase() }.getOrDefault("")
    val sameSite = srcHost.isBlank() || imgHost.isBlank() || srcHost == imgHost || (
        srcHost.split('.').takeLast(2) == imgHost.split('.').takeLast(2)
    )
    if (src != null) {
        effectiveSourceHeaders(src).forEach { (k, v) ->
            if (k.equals("Sec-Fetch-Site", ignoreCase = true)) return@forEach
            if (!sameSite && (k.equals("Cookie", ignoreCase = true) || k.equals("Authorization", ignoreCase = true))) {
                return@forEach
            }
            headers[k] = v
        }
    }
    if (!headers.keys.any { it.equals("Referer", ignoreCase = true) } && sourceUrl.startsWith("http")) {
        headers["Referer"] = sourceUrl
    }
    if (!headers.keys.any { it.equals("User-Agent", ignoreCase = true) }) {
        headers["User-Agent"] = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36"
    }
    return headers
}

private fun decodeAndFinalizeCover(
    decodeBounds: (BitmapFactory.Options) -> Unit,
    decodeBitmap: (BitmapFactory.Options) -> Bitmap?,
): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    decodeBounds(bounds)
    val rawW = bounds.outWidth
    val rawH = bounds.outHeight
    val swBmp = if (rawW <= 0 || rawH <= 0) {
        decodeBitmap(BitmapFactory.Options())
    } else {
        var sample = 1
        while (maxOf(rawW / sample, rawH / sample) >= 720 * 2) sample *= 2
        val decoded = decodeBitmap(
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            },
        ) ?: return null
        val maxCur = maxOf(decoded.width, decoded.height)
        if (maxCur > 720) {
            val scale = 720f / maxCur.toFloat()
            val scaled = runCatching {
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).toInt().coerceAtLeast(1),
                    (decoded.height * scale).toInt().coerceAtLeast(1),
                    true,
                )
            }.getOrNull()
            if (scaled != null && scaled !== decoded) {
                decoded.recycle()
                scaled
            } else {
                decoded
            }
        } else {
            decoded
        }
    } ?: return null
    val accent = runCatching { CoverAssetCache.extractVibrantColorPair(swBmp)?.first }.getOrNull()
    val hwBmp = swBmp.toHardwareBitmapOrSelf(recycleOriginal = true)
    if (accent != null) {
        OnlineComicCoverAccentCache.seedByBitmap(hwBmp, accent)
    }
    return hwBmp
}

private fun sha1Hex(input: String): String {
    val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray(Charsets.UTF_8))
    val sb = StringBuilder(digest.size * 2)
    for (b in digest) sb.append(String.format("%02x", b))
    return sb.toString()
}
