package com.squartor.reader.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.concurrent.locks.ReentrantReadWriteLock
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream
import kotlin.concurrent.read
import kotlin.concurrent.write
import kotlin.math.min

/**
 * Process-wide holder for Application Context / ContentResolver so streaming engines
 * (`EpubStreamEngine`, `TxtStreamEngine`, `SafZipReader`) can open persistable SAF `content://`
 * URIs directly without copying files into internal app storage, while remaining safe (null)
 * in pure JVM unit tests.
 */
object AppContentResolverHolder {
    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext ?: context
    }

    fun contextOrNull(): Context? = appContext

    fun getContext(): Context? = appContext

    fun getContentResolver(): ContentResolver? = appContext?.contentResolver

    fun isContentUri(pathOrUri: String?): Boolean =
        pathOrUri?.trim()?.startsWith("content://", ignoreCase = true) == true
}

data class SafZipEntry(
    val name: String,
    val method: Int,
    val flags: Int,
    val compressedSize: Long,
    val uncompressedSize: Long,
    val localHeaderOffset: Long,
    val isDirectory: Boolean = name.endsWith("/"),
)

/**
 * Pure-Kotlin, thread-safe, random-access ZIP reader operating directly over a seekable
 * [FileChannel] (backed either by a SAF [ParcelFileDescriptor] or a local [RandomAccessFile]).
 *
 * Supports:
 * - Standard EOCD (with arbitrary 0..64KB ZIP comments) + ZIP64 EOCD Locator / Record & Extra Fields
 * - Central Directory random-access indexing
 * - STORED (0) and DEFLATED (8) entries with full multi-chunk inflation (never assuming a single
 *   inflate/read returns the entire payload)
 * - UTF-8 and legacy CJK (GB18030) entry names
 * - LRU caching of open handles with safe lock-protected close so FDs never leak and concurrent
 *   evictions never race with in-flight reads.
 */
class SafZipReader private constructor(
    val sourceKey: String,
    val fileSize: Long,
    private val channel: FileChannel,
    private val raf: RandomAccessFile?,
    private val fis: FileInputStream?,
    private val pfd: ParcelFileDescriptor?,
) : Closeable {

    private val rwLock = ReentrantReadWriteLock()

    @Volatile
    private var closed: Boolean = false

    val isClosed: Boolean
        get() = closed

    val entries: List<SafZipEntry>
    private val entryByName: Map<String, SafZipEntry>

    init {
        try {
            val parsed = parseCentralDirectory()
            entries = parsed
            val map = LinkedHashMap<String, SafZipEntry>(parsed.size * 2)
            for (e in parsed) {
                map.putIfAbsent(e.name, e)
            }
            entryByName = map
        } catch (t: Throwable) {
            closeQuietly()
            throw t
        }
    }

    fun getEntry(entryName: String): SafZipEntry? = entryByName[entryName]

    fun readEntryBytes(entryName: String): ByteArray? {
        val entry = entryByName[entryName] ?: return null
        return readEntryBytes(entry)
    }

    fun readEntryBytes(entry: SafZipEntry): ByteArray {
        if (entry.isDirectory) return ByteArray(0)
        val compressed = readCompressedBytes(entry)
        return when (entry.method) {
            METHOD_STORED -> compressed
            METHOD_DEFLATED -> inflateRawDeflate(compressed, entry.uncompressedSize)
            else -> throw IOException("Unsupported ZIP compression method ${entry.method} for ${entry.name}")
        }
    }

    fun openEntryStream(entryName: String): InputStream? {
        val entry = entryByName[entryName] ?: return null
        return openEntryStream(entry)
    }

    fun openEntryStream(entry: SafZipEntry): InputStream {
        if (entry.isDirectory) return ByteArrayInputStream(ByteArray(0))
        val compressed = readCompressedBytes(entry)
        return when (entry.method) {
            METHOD_STORED -> ByteArrayInputStream(compressed)
            METHOD_DEFLATED -> {
                val padded = ByteArray(compressed.size + 1)
                System.arraycopy(compressed, 0, padded, 0, compressed.size)
                OwnedInflaterInputStream(ByteArrayInputStream(padded))
            }
            else -> throw IOException("Unsupported ZIP compression method ${entry.method} for ${entry.name}")
        }
    }

    override fun close() {
        rwLock.write {
            if (closed) return
            closed = true
            closeQuietly()
        }
    }

    private fun closeQuietly() {
        runCatching { channel.close() }
        runCatching { fis?.close() }
        runCatching { pfd?.close() }
        runCatching { raf?.close() }
    }

    private fun readCompressedBytes(entry: SafZipEntry): ByteArray {
        return rwLock.read {
            if (closed) throw ClosedReaderException("SafZipReader already closed: $sourceKey")
            val headerBytes = readFullyAtLocked(entry.localHeaderOffset, LOCAL_FILE_HEADER_MIN_BYTES)
            val lfh = ByteBuffer.wrap(headerBytes).order(ByteOrder.LITTLE_ENDIAN)
            val sig = lfh.getInt(0)
            if (sig != LOCAL_FILE_HEADER_SIG) {
                throw IOException("Invalid ZIP local file header signature for ${entry.name}")
            }
            val nameLen = lfh.getShort(26).toInt() and 0xFFFF
            val extraLen = lfh.getShort(28).toInt() and 0xFFFF
            val dataOffset = entry.localHeaderOffset + LOCAL_FILE_HEADER_MIN_BYTES + nameLen + extraLen
            if (entry.compressedSize < 0L || entry.compressedSize > Int.MAX_VALUE.toLong()) {
                throw IOException("Entry too large to read into memory: ${entry.name} (${entry.compressedSize} bytes)")
            }
            val compSize = entry.compressedSize.toInt()
            if (compSize == 0) return@read ByteArray(0)
            readFullyAtLocked(dataOffset, compSize)
        }
    }

    private fun readFullyAtLocked(position: Long, length: Int): ByteArray {
        if (length <= 0) return ByteArray(0)
        if (position < 0L || position + length > fileSize) {
            throw IOException("ZIP read out of bounds: pos=$position len=$length fileSize=$fileSize")
        }
        val out = ByteArray(length)
        val buf = ByteBuffer.wrap(out)
        var currentPos = position
        while (buf.hasRemaining()) {
            val read = channel.read(buf, currentPos)
            if (read <= 0) {
                throw IOException("Unexpected EOF reading ZIP at offset $currentPos (wanted $length bytes)")
            }
            currentPos += read
        }
        return out
    }

    private fun parseCentralDirectory(): List<SafZipEntry> {
        if (fileSize < EOCD_MIN_BYTES) {
            throw IOException("File too small to be a valid ZIP archive ($fileSize bytes)")
        }
        val scanLen = min(fileSize, (MAX_COMMENT_LENGTH + EOCD_MIN_BYTES).toLong()).toInt()
        val scanStart = fileSize - scanLen
        val tail = readFullyAtLocked(scanStart, scanLen)

        var eocdRelPos = -1
        var i = tail.size - EOCD_MIN_BYTES
        while (i >= 0) {
            if (tail[i] == 0x50.toByte() &&
                tail[i + 1] == 0x4B.toByte() &&
                tail[i + 2] == 0x05.toByte() &&
                tail[i + 3] == 0x06.toByte()
            ) {
                val commentLen = ((tail[i + 20].toInt() and 0xFF) or
                    ((tail[i + 21].toInt() and 0xFF) shl 8))
                if (i + EOCD_MIN_BYTES + commentLen == tail.size) {
                    eocdRelPos = i
                    break
                }
            }
            i--
        }
        if (eocdRelPos < 0) {
            throw IOException("Invalid ZIP: End of Central Directory (EOCD) record not found")
        }

        val eocdAbsPos = scanStart + eocdRelPos
        val eocdBuf = ByteBuffer.wrap(tail, eocdRelPos, EOCD_MIN_BYTES)
            .slice()
            .order(ByteOrder.LITTLE_ENDIAN)
        var totalEntries = (eocdBuf.getShort(10).toInt() and 0xFFFF).toLong()
        var cdSize = eocdBuf.getInt(12).toLong() and 0xFFFFFFFFL
        var cdOffset = eocdBuf.getInt(16).toLong() and 0xFFFFFFFFL

        // Check for ZIP64 EOCD Locator immediately before standard EOCD
        if (eocdAbsPos >= ZIP64_EOCD_LOCATOR_BYTES) {
            val locatorBytes = readFullyAtLocked(eocdAbsPos - ZIP64_EOCD_LOCATOR_BYTES, ZIP64_EOCD_LOCATOR_BYTES)
            val locBuf = ByteBuffer.wrap(locatorBytes).order(ByteOrder.LITTLE_ENDIAN)
            if (locBuf.getInt(0) == ZIP64_EOCD_LOCATOR_SIG) {
                val zip64EocdOffset = locBuf.getLong(8)
                if (zip64EocdOffset in 0L..(fileSize - ZIP64_EOCD_MIN_BYTES)) {
                    val z64Bytes = readFullyAtLocked(zip64EocdOffset, ZIP64_EOCD_MIN_BYTES)
                    val z64Buf = ByteBuffer.wrap(z64Bytes).order(ByteOrder.LITTLE_ENDIAN)
                    if (z64Buf.getInt(0) == ZIP64_EOCD_SIG) {
                        if (totalEntries == 0xFFFFL) {
                            totalEntries = z64Buf.getLong(32)
                        }
                        if (cdSize == 0xFFFFFFFFL) {
                            cdSize = z64Buf.getLong(40)
                        }
                        if (cdOffset == 0xFFFFFFFFL) {
                            cdOffset = z64Buf.getLong(48)
                        }
                    }
                }
            }
        }

        if (cdSize > Int.MAX_VALUE.toLong() || cdOffset < 0L || cdOffset + cdSize > fileSize) {
            throw IOException("Invalid ZIP Central Directory bounds: offset=$cdOffset size=$cdSize fileSize=$fileSize")
        }
        if (cdSize == 0L) return emptyList()

        val cdBytes = readFullyAtLocked(cdOffset, cdSize.toInt())
        val cdBuf = ByteBuffer.wrap(cdBytes).order(ByteOrder.LITTLE_ENDIAN)
        val expectedCount = totalEntries.coerceIn(0L, 262_144L).toInt()
        val parsed = ArrayList<SafZipEntry>(expectedCount.coerceAtLeast(16))

        var pos = 0
        while (pos + CD_HEADER_MIN_BYTES <= cdBytes.size) {
            val sig = cdBuf.getInt(pos)
            if (sig != CD_HEADER_SIG) break
            val flags = cdBuf.getShort(pos + 8).toInt() and 0xFFFF
            val method = cdBuf.getShort(pos + 10).toInt() and 0xFFFF
            var compSize = cdBuf.getInt(pos + 20).toLong() and 0xFFFFFFFFL
            var uncompSize = cdBuf.getInt(pos + 24).toLong() and 0xFFFFFFFFL
            val nameLen = cdBuf.getShort(pos + 28).toInt() and 0xFFFF
            val extraLen = cdBuf.getShort(pos + 30).toInt() and 0xFFFF
            val commentLen = cdBuf.getShort(pos + 32).toInt() and 0xFFFF
            var localHeaderOffset = cdBuf.getInt(pos + 42).toLong() and 0xFFFFFFFFL

            val nameStart = pos + CD_HEADER_MIN_BYTES
            val extraStart = nameStart + nameLen
            val nextPos = extraStart + extraLen + commentLen
            if (nextPos > cdBytes.size) break

            val entryName = decodeEntryName(cdBytes, nameStart, nameLen, (flags and FLAG_UTF8) != 0)

            // Parse ZIP64 extra field (0x0001) if any 32-bit field overflowed
            if (extraLen >= 4 &&
                (uncompSize == 0xFFFFFFFFL || compSize == 0xFFFFFFFFL || localHeaderOffset == 0xFFFFFFFFL)
            ) {
                var ePos = extraStart
                val extraEnd = extraStart + extraLen
                while (ePos + 4 <= extraEnd) {
                    val headerId = cdBuf.getShort(ePos).toInt() and 0xFFFF
                    val dataSize = cdBuf.getShort(ePos + 2).toInt() and 0xFFFF
                    val fieldStart = ePos + 4
                    if (fieldStart + dataSize > extraEnd) break
                    if (headerId == 0x0001) {
                        var cursor = fieldStart
                        if (uncompSize == 0xFFFFFFFFL && cursor + 8 <= fieldStart + dataSize) {
                            uncompSize = cdBuf.getLong(cursor)
                            cursor += 8
                        }
                        if (compSize == 0xFFFFFFFFL && cursor + 8 <= fieldStart + dataSize) {
                            compSize = cdBuf.getLong(cursor)
                            cursor += 8
                        }
                        if (localHeaderOffset == 0xFFFFFFFFL && cursor + 8 <= fieldStart + dataSize) {
                            localHeaderOffset = cdBuf.getLong(cursor)
                        }
                        break
                    }
                    ePos = fieldStart + dataSize
                }
            }

            parsed.add(
                SafZipEntry(
                    name = entryName,
                    method = method,
                    flags = flags,
                    compressedSize = compSize,
                    uncompressedSize = uncompSize,
                    localHeaderOffset = localHeaderOffset,
                    isDirectory = entryName.endsWith("/"),
                ),
            )
            pos = nextPos
        }

        return parsed
    }

    private fun decodeEntryName(bytes: ByteArray, offset: Int, length: Int, utf8Flag: Boolean): String {
        if (length <= 0) return ""
        if (utf8Flag) {
            return String(bytes, offset, length, Charsets.UTF_8)
        }
        // Most EPUB creators encode UTF-8 even without setting GP bit 11; verify strictly first.
        try {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            return decoder.decode(ByteBuffer.wrap(bytes, offset, length)).toString()
        } catch (_: Throwable) {
        }
        return try {
            String(bytes, offset, length, Charset.forName("GB18030"))
        } catch (_: Throwable) {
            String(bytes, offset, length, Charsets.UTF_8)
        }
    }

    private fun inflateRawDeflate(compressed: ByteArray, expectedUncompressedSize: Long): ByteArray {
        val inflater = Inflater(true)
        try {
            // Note: raw deflate (`nowrap = true`) requires one extra dummy byte per JDK Inflater contract
            val padded = ByteArray(compressed.size + 1)
            System.arraycopy(compressed, 0, padded, 0, compressed.size)
            inflater.setInput(padded, 0, padded.size)

            val initialCapacity = expectedUncompressedSize.coerceIn(256L, 4L * 1024L * 1024L).toInt()
            val out = ByteArrayOutputStream(initialCapacity)
            val chunk = ByteArray(16 * 1024)
            while (!inflater.finished()) {
                val count = inflater.inflate(chunk)
                if (count > 0) {
                    out.write(chunk, 0, count)
                } else {
                    if (inflater.needsDictionary()) {
                        throw IOException("Unsupported ZIP deflate preset dictionary")
                    }
                    if (inflater.needsInput()) {
                        break
                    }
                }
            }
            return out.toByteArray()
        } catch (e: IOException) {
            throw e
        } catch (t: Throwable) {
            throw IOException("Failed to inflate ZIP entry", t)
        } finally {
            inflater.end()
        }
    }

    private class OwnedInflaterInputStream(
        input: InputStream,
        private val ownedInflater: Inflater = Inflater(true),
    ) : InflaterInputStream(input, ownedInflater, 8192) {
        @Volatile
        private var ended = false

        override fun close() {
            try {
                super.close()
            } finally {
                if (!ended) {
                    ended = true
                    ownedInflater.end()
                }
            }
        }
    }

    private class ClosedReaderException(message: String) : IOException(message)

    companion object {
        const val METHOD_STORED = 0
        const val METHOD_DEFLATED = 8

        private const val LOCAL_FILE_HEADER_SIG = 0x04034B50
        private const val CD_HEADER_SIG = 0x02014B50
        private const val ZIP64_EOCD_SIG = 0x06064B50
        private const val ZIP64_EOCD_LOCATOR_SIG = 0x07064B50

        private const val LOCAL_FILE_HEADER_MIN_BYTES = 30
        private const val CD_HEADER_MIN_BYTES = 46
        private const val EOCD_MIN_BYTES = 22
        private const val ZIP64_EOCD_LOCATOR_BYTES = 20
        private const val ZIP64_EOCD_MIN_BYTES = 56
        private const val MAX_COMMENT_LENGTH = 65_535
        private const val FLAG_UTF8 = 0x0800

        private const val MAX_CACHED_READERS = 6

        private val cacheLock = Any()
        private val readerCache = LinkedHashMap<String, SafZipReader>(MAX_CACHED_READERS + 2, 0.75f, true)

        fun open(file: File): SafZipReader {
            if (!file.exists() || !file.isFile) {
                throw IOException("ZIP file does not exist: ${file.absolutePath}")
            }
            val raf = RandomAccessFile(file, "r")
            try {
                val channel = raf.channel
                val size = channel.size()
                val key = "${file.absolutePath}:${size}:${file.lastModified()}"
                return SafZipReader(
                    sourceKey = key,
                    fileSize = size,
                    channel = channel,
                    raf = raf,
                    fis = null,
                    pfd = null,
                )
            } catch (t: Throwable) {
                runCatching { raf.close() }
                throw t
            }
        }

        fun open(contentResolver: ContentResolver, uri: Uri): SafZipReader {
            val pfd = contentResolver.openFileDescriptor(uri, "r")
                ?: throw IOException("Unable to open ParcelFileDescriptor for $uri")
            var fis: FileInputStream? = null
            try {
                fis = FileInputStream(pfd.fileDescriptor)
                val channel = fis.channel
                val size = runCatching { channel.size() }.getOrDefault(-1L)
                    .takeIf { it > 0L }
                    ?: pfd.statSize
                if (size < EOCD_MIN_BYTES) {
                    throw IOException("Non-seekable or empty ZIP content URI: $uri (size=$size)")
                }
                return SafZipReader(
                    sourceKey = uri.toString(),
                    fileSize = size,
                    channel = channel,
                    raf = null,
                    fis = fis,
                    pfd = pfd,
                )
            } catch (t: Throwable) {
                runCatching { fis?.close() }
                runCatching { pfd.close() }
                throw t
            }
        }

        fun openPathOrUri(
            pathOrUri: String,
            contentResolver: ContentResolver? = AppContentResolverHolder.getContentResolver(),
        ): SafZipReader {
            val trimmed = pathOrUri.trim()
            if (AppContentResolverHolder.isContentUri(trimmed)) {
                val resolver = contentResolver
                    ?: throw IOException("ContentResolver not initialized for $trimmed")
                return open(resolver, Uri.parse(trimmed))
            }
            return open(File(trimmed))
        }

        /**
         * Borrows a cached seekable [SafZipReader] for [pathOrUri] (local path or SAF `content://` URI),
         * keeping up to [MAX_CACHED_READERS] open handles for `< 5ms` chapter/image random access.
         * Automatically retries once if a cached reader was concurrently evicted.
         */
        fun <T> withReader(
            pathOrUri: String,
            contentResolver: ContentResolver? = AppContentResolverHolder.getContentResolver(),
            block: (SafZipReader) -> T,
        ): T {
            val trimmed = pathOrUri.trim()
            val cacheKey = buildCacheKey(trimmed)
            var attempt = 0
            while (true) {
                val reader = getOrOpenCached(trimmed, cacheKey, contentResolver)
                try {
                    return block(reader)
                } catch (e: ClosedReaderException) {
                    if (attempt++ >= 1) throw e
                    evictKey(cacheKey, reader)
                }
            }
        }

        suspend fun <T> withReaderSuspend(
            pathOrUri: String,
            contentResolver: ContentResolver? = AppContentResolverHolder.getContentResolver(),
            block: suspend (SafZipReader) -> T,
        ): T {
            val trimmed = pathOrUri.trim()
            val cacheKey = buildCacheKey(trimmed)
            var attempt = 0
            while (true) {
                val reader = getOrOpenCached(trimmed, cacheKey, contentResolver)
                try {
                    return block(reader)
                } catch (e: ClosedReaderException) {
                    if (attempt++ >= 1) throw e
                    evictKey(cacheKey, reader)
                }
            }
        }

        fun evict(pathOrUri: String) {
            val trimmed = pathOrUri.trim()
            val toClose = mutableListOf<SafZipReader>()
            synchronized(cacheLock) {
                val iter = readerCache.entries.iterator()
                while (iter.hasNext()) {
                    val e = iter.next()
                    if (e.key == trimmed || e.key.startsWith("$trimmed:")) {
                        toClose.add(e.value)
                        iter.remove()
                    }
                }
            }
            toClose.forEach { runCatching { it.close() } }
        }

        fun evictAll() {
            val toClose: List<SafZipReader>
            synchronized(cacheLock) {
                toClose = readerCache.values.toList()
                readerCache.clear()
            }
            toClose.forEach { runCatching { it.close() } }
        }

        private fun buildCacheKey(trimmedPathOrUri: String): String {
            if (AppContentResolverHolder.isContentUri(trimmedPathOrUri)) {
                return trimmedPathOrUri
            }
            val f = File(trimmedPathOrUri)
            return "${f.absolutePath}:${f.length()}:${f.lastModified()}"
        }

        private fun evictKey(cacheKey: String, expected: SafZipReader) {
            synchronized(cacheLock) {
                if (readerCache[cacheKey] === expected) {
                    readerCache.remove(cacheKey)
                }
            }
            runCatching { expected.close() }
        }

        private fun getOrOpenCached(
            trimmedPathOrUri: String,
            cacheKey: String,
            contentResolver: ContentResolver?,
        ): SafZipReader {
            synchronized(cacheLock) {
                val existing = readerCache[cacheKey]
                if (existing != null && !existing.isClosed) {
                    return existing
                }
                if (existing != null) {
                    readerCache.remove(cacheKey)
                }
            }

            val opened = openPathOrUri(trimmedPathOrUri, contentResolver)
            val toClose = mutableListOf<SafZipReader>()
            val chosen = synchronized(cacheLock) {
                val raced = readerCache[cacheKey]
                if (raced != null && !raced.isClosed) {
                    toClose.add(opened)
                    raced
                } else {
                    readerCache[cacheKey] = opened
                    while (readerCache.size > MAX_CACHED_READERS) {
                        val eldestKey = readerCache.keys.firstOrNull() ?: break
                        readerCache.remove(eldestKey)?.let { toClose.add(it) }
                    }
                    opened
                }
            }
            toClose.forEach { runCatching { it.close() } }
            return chosen
        }
    }
}
