package com.squartor.reader.ui.state

import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.core.content.ContextCompat
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookStorageMode
import com.squartor.reader.ui.reader.ReaderPreloadCache
import java.io.File
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 「引用原文件」书籍被用户在手机里移动 / 改名 / 删除后的自动找回与兜底：
 * - 打开书时检查原文件是否仍可读；
 * - 不可读则先尝试自动找回（已授权 SAF 目录 + 全文件访问权限下的全盘大小/指纹匹配）；
 * - 仍找不到则标记 [AppViewModel.missingSourceBookId]，阅读页展示「原文件已移动或删除」而不是白屏。
 */
internal fun AppViewModel.hasAllFilesAccessForRecovery(): Boolean {
    val app = getApplication<android.app.Application>()
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Environment.isExternalStorageManager()
    } else {
        ContextCompat.checkSelfPermission(app, android.Manifest.permission.READ_EXTERNAL_STORAGE) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
    }
}

internal fun AppViewModel.checkBookSourceOnOpenImpl(bookId: String) {
    if (bookId.isBlank()) return
    viewModelScope.launch(Dispatchers.IO) {
        recoverMovedBookSourceImpl(bookId)
    }
}

/** 同步（IO 线程内）执行：可访问→清除缺失标记；不可访问→尝试自动找回；失败→标记缺失。 */
internal suspend fun AppViewModel.recoverMovedBookSourceImpl(bookId: String) {
    val book = _books.value.firstOrNull { it.id == bookId } ?: return
    if (repository.isBookSourceAccessible(book)) {
        if (_missingSourceBookId.value == bookId) _missingSourceBookId.value = null
        return
    }
    _sourceRecoveryInProgress.value = true
    try {
        val root = if (hasAllFilesAccessForRecovery()) Environment.getExternalStorageDirectory() else null
        val found = runCatching { repository.locateMovedBookSource(book, root) }.getOrNull()
        if (found != null && repository.isBookSourceAccessible(found)) {
            applyRecoveredBookImpl(found)
            if (_missingSourceBookId.value == bookId) _missingSourceBookId.value = null
        } else {
            _missingSourceBookId.value = bookId
        }
    } finally {
        _sourceRecoveryInProgress.value = false
    }
}

internal fun AppViewModel.applyRecoveredBookImpl(recovered: BookEntry) {
    ReaderPreloadCache.removeBook(recovered.id)
    val merged = synchronized(patchLock) {
        val latestPatched = consumePendingPatchesLocked(_books.value)
        latestPatched.map { current ->
            if (current.id != recovered.id) return@map current
            current.copy(
                sourcePath = recovered.sourcePath,
                sourceUri = recovered.sourceUri,
                storageMode = recovered.storageMode,
                fileSizeBytes = recovered.fileSizeBytes,
                sourceSha256 = recovered.sourceSha256 ?: current.sourceSha256,
                chapters = if (current.chapters.size == recovered.chapters.size) {
                    recovered.chapters.mapIndexed { idx, ch ->
                        ch.copy(cachedPageCount = current.chapters[idx].cachedPageCount)
                    }
                } else {
                    recovered.chapters
                },
            )
        }.also { _books.value = it }
    }
    persistBooksAsync(merged)
}

internal fun AppViewModel.recoverMovedBookWithAllFilesImpl(bookId: String) {
    viewModelScope.launch(Dispatchers.IO) {
        recoverMovedBookSourceImpl(bookId)
        if (_missingSourceBookId.value == bookId) {
            _errorMessage.value = "未找到该文件，可能已被删除"
        }
    }
}

internal fun AppViewModel.relinkMovedBookFromPickedUriImpl(
    bookId: String,
    uri: Uri,
    resolvedDirectFile: File?,
) {
    viewModelScope.launch(Dispatchers.IO) {
        val book = _books.value.firstOrNull { it.id == bookId } ?: return@launch
        _sourceRecoveryInProgress.value = true
        try {
            val relinked = runCatching {
                repository.relinkMovedBookToUri(book, uri, resolvedDirectFile)
            }.getOrNull()
            if (relinked != null) {
                applyRecoveredBookImpl(relinked)
                _missingSourceBookId.value = null
            } else {
                _errorMessage.value = "这个文件无法打开，请确认选的是这本书"
                delay(50L)
            }
        } finally {
            _sourceRecoveryInProgress.value = false
        }
    }
}

/** 启动后低优先级为「引用原文件」书籍补记 SHA-256 指纹，用于日后被移动/改名后的精准找回。 */
internal fun AppViewModel.backfillSourceFingerprintsImpl() {
    viewModelScope.launch(Dispatchers.IO) {
        delay(4_000L)
        val pending = _books.value.filter {
            it.sourceSha256.isNullOrBlank() &&
                it.storageMode == BookStorageMode.LINKED_URI &&
                it.sourcePath.isNotBlank()
        }
        if (pending.isEmpty()) return@launch
        val computed = LinkedHashMap<String, String>()
        for (book in pending) {
            val sha = runCatching { repository.computeBookSourceSha256(book) }.getOrNull()
            if (!sha.isNullOrBlank()) computed[book.id] = sha
            delay(250L)
        }
        if (computed.isEmpty()) return@launch
        val merged = synchronized(patchLock) {
            consumePendingPatchesLocked(_books.value).map { current ->
                val sha = computed[current.id]
                if (sha != null && current.sourceSha256.isNullOrBlank()) current.copy(sourceSha256 = sha) else current
            }.also { _books.value = it }
        }
        persistBooksAsync(merged)
    }
}

internal fun AppViewModel.removeMissingSourceBookImpl(bookId: String) {
    if (_missingSourceBookId.value == bookId) _missingSourceBookId.value = null
    deleteBooks(setOf(bookId))
}
