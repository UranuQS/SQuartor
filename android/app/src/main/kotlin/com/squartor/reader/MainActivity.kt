package com.squartor.reader

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.lifecycleScope
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.data.AppContentResolverHolder
import com.squartor.reader.data.PdfPageBitmapCache
import com.squartor.reader.data.SafZipReader
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.novel.LegadoSourceRepository
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.reader.FixedLayoutPageBitmapCache
import com.squartor.reader.ui.reader.MangaHardwareEnhancer
import com.squartor.reader.ui.reader.ReaderGalleryThumbCache
import com.squartor.reader.ui.reader.ReaderImageCache
import com.squartor.reader.ui.reader.ReaderPreloadCache
import com.squartor.reader.ui.screens.FolderScanCoverCache
import com.squartor.reader.ui.screens.OnlineComicBlurredHeaderCache
import com.squartor.reader.ui.screens.StatsMangaHalftoneCache
import com.squartor.reader.ui.screens.trimShelfCoverCache
import com.squartor.reader.ui.state.AppViewModel
import com.squartor.reader.ui.state.FolderScanCandidate
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : ComponentActivity() {

    private val viewModel: AppViewModel by viewModels()

    /**
     * On Android 15+ (API 35+), AOSP BackAnimationController suppresses SystemUI Binder
     * `onBackProgressed` IPC whenever `window.getFrame() == mTouchableArea`, expecting client-side
     * `DecorView.onInterceptTouchEvent(ACTION_MOVE)` to compute progress. OEM gesture layers that
     * drop hardware-touch `ACTION_MOVE` at InputReader once the edge gesture triggers (e.g. Flyme
     * 12) leave app-generated progress frozen at 0. Extending the fullscreen window height by 1
     * offscreen pixel (`FLAG_LAYOUT_NO_LIMITS`) opts into Android's official SystemUI Binder
     * progress path with zero visible gap, while restoring `MATCH_PARENT` in multi-window mode.
     */
    private fun syncPredictiveBackWindowFrame() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        if ("robolectric".equals(Build.FINGERPRINT, ignoreCase = true)) return
        val lp = window.attributes
        val desiredWidth: Int
        val desiredHeight: Int
        val desiredFlags: Int
        val desiredGravity: Int
        val desiredDimAmount: Float
        if (isInMultiWindowMode) {
            desiredWidth = WindowManager.LayoutParams.MATCH_PARENT
            desiredHeight = WindowManager.LayoutParams.MATCH_PARENT
            desiredFlags = lp.flags and
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS.inv() and
                WindowManager.LayoutParams.FLAG_DIM_BEHIND.inv()
            desiredGravity = Gravity.NO_GRAVITY
            desiredDimAmount = 0f
        } else {
            val bounds = windowManager.currentWindowMetrics.bounds
            if (bounds.width() <= 0 || bounds.height() <= 0) return
            desiredWidth = bounds.width()
            desiredHeight = bounds.height() + 1
            // FLAG_DIM_BEHIND with dimAmount=0f keeps WindowState.isDimming() true so AOSP
            // DisplayPolicy continues applying APPEARANCE_LIGHT_STATUS_BARS to this window even
            // though explicit pixel height makes LayoutParams.isFullscreen() return false.
            desiredFlags = lp.flags or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_DIM_BEHIND
            desiredGravity = Gravity.TOP or Gravity.START
            desiredDimAmount = 0f
        }
        if (lp.width != desiredWidth ||
            lp.height != desiredHeight ||
            lp.flags != desiredFlags ||
            lp.gravity != desiredGravity ||
            lp.dimAmount != desiredDimAmount
        ) {
            lp.width = desiredWidth
            lp.height = desiredHeight
            lp.flags = desiredFlags
            lp.gravity = desiredGravity
            lp.dimAmount = desiredDimAmount
            window.attributes = lp
        }
    }

    private data class ResolvedPickedSources(
        val sources: List<String>,
        val sourceUrisByPath: Map<String, String>,
        val displayNamesByPath: Map<String, String>,
        val forceManagedCopyPaths: Set<String>,
    )

    private val pickBooksLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK || result.data == null) return@registerForActivityResult
        val data = result.data!!
        viewModel.notifyPreparingImport("正在读取所选书籍…")
        Thread {
            val uris = mutableListOf<Uri>()
            data.data?.let { uris.add(it) }
            data.clipData?.let { clip ->
                for (i in 0 until clip.itemCount) {
                    uris.add(clip.getItemAt(i).uri)
                }
            }
            val resolved = resolvePickedUrisToSources(uris, allowZeroCopySaf = true)
            runOnUiThread {
                if (resolved.sources.isNotEmpty()) {
                    viewModel.importFiles(
                        paths = resolved.sources,
                        sourceUrisByPath = resolved.sourceUrisByPath,
                        displayNamesByPath = resolved.displayNamesByPath,
                        forceManagedCopyPaths = resolved.forceManagedCopyPaths,
                    )
                } else {
                    viewModel.cancelPreparingImport()
                }
            }
        }.start()
    }

    private var pendingAutoReleaseAfterAllFilesGrant = false
    private var pendingLocateMovedBookId: String? = null
    private var pendingPickMovedBookId: String? = null

    private val pickMovedBookFileLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val bookId = pendingPickMovedBookId
        pendingPickMovedBookId = null
        if (bookId == null || result.resultCode != Activity.RESULT_OK) return@registerForActivityResult
        val uri = result.data?.data ?: return@registerForActivityResult
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Throwable) {
        }
        val directFile = resolveRealPathFromUri(uri)?.let { File(it) }
        viewModel.relinkMovedBookFromPickedUri(bookId, uri, directFile)
    }

    private fun launchPickMovedBookFile(bookId: String) {
        pendingPickMovedBookId = bookId
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        try {
            pickMovedBookFileLauncher.launch(intent)
        } catch (_: Throwable) {
            pendingPickMovedBookId = null
        }
    }

    private fun launchLocateMovedBookWithPermission(bookId: String) {
        if (hasAllFilesAccess()) {
            viewModel.recoverMovedBookWithAllFiles(bookId)
            return
        }
        pendingLocateMovedBookId = bookId
        // 开启「所有文件访问权限」可能会触发进程重建，必须落盘记住待找回的 bookId
        viewModel.repository.savePendingLocateBookId(bookId)
        val appIntent = Intent(
            android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:$packageName"),
        )
        try {
            requestAllFilesPermissionLauncher.launch(appIntent)
        } catch (_: Throwable) {
            try {
                requestAllFilesPermissionLauncher.launch(
                    Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
                )
            } catch (_: Throwable) {
                pendingLocateMovedBookId = null
                viewModel.repository.savePendingLocateBookId(null)
            }
        }
    }

    private fun finishPendingLocateMovedBook() {
        val bookId = pendingLocateMovedBookId ?: viewModel.repository.consumePendingLocateBookId() ?: return
        pendingLocateMovedBookId = null
        viewModel.repository.savePendingLocateBookId(null)
        if (hasAllFilesAccess()) {
            viewModel.recoverMovedBookWithAllFiles(bookId)
        } else {
            Toast.makeText(this, "未开启「所有文件访问权限」，无法自动查找", Toast.LENGTH_SHORT).show()
        }
    }

    private fun resumePendingAllFilesActionsIfGranted() {
        val granted = hasAllFilesAccess()
        val prevGranted = AppViewModel.hasAllFilesAccessFlow.value
        AppViewModel.updateAllFilesAccessState(granted)
        if (!granted) return
        val pendingBookId = pendingLocateMovedBookId ?: viewModel.repository.consumePendingLocateBookId()
        if (pendingBookId != null) {
            pendingLocateMovedBookId = null
            viewModel.repository.savePendingLocateBookId(null)
            viewModel.recoverMovedBookWithAllFiles(pendingBookId)
        } else if (!prevGranted) {
            viewModel.relocateAllMissingLinkedBooks()
        }
        val pendingRelease = pendingAutoReleaseAfterAllFilesGrant || viewModel.repository.consumePendingAutoRelease()
        if (pendingRelease) {
            pendingAutoReleaseAfterAllFilesGrant = false
            viewModel.repository.savePendingAutoRelease(false)
            viewModel.autoReleaseManagedCopiesAllFiles()
        }
    }

    private val pickRelinkFolderLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK || result.data?.data == null) return@registerForActivityResult
        val treeUri = result.data!!.data!!
        try {
            contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        } catch (_: Throwable) {
        }
        viewModel.relinkManagedCopiesFromSafTree(treeUri)
    }

    private val requestAllFilesPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        AppViewModel.updateAllFilesAccessState(hasAllFilesAccess())
        finishPendingLocateMovedBook()
        if (pendingAutoReleaseAfterAllFilesGrant || viewModel.repository.consumePendingAutoRelease()) {
            pendingAutoReleaseAfterAllFilesGrant = false
            viewModel.repository.savePendingAutoRelease(false)
            if (hasAllFilesAccess()) {
                viewModel.autoReleaseManagedCopiesAllFiles()
            } else {
                Toast.makeText(this, "未开启「所有文件访问权限」，无法自动释放", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val pickFolderLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK || result.data?.data == null) return@registerForActivityResult
        val treeUri = result.data!!.data!!
        try {
            contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        } catch (_: Throwable) {
        }
        val directDir = resolveRealDirectoryFromTreeUri(treeUri)
        val canDirectRead = directDir != null && directDir.isDirectory && directDir.canRead()
        val initialFolderName = (
            directDir?.name
                ?: treeUri.lastPathSegment
                ?: "所选文件夹"
            )
            .substringAfterLast(':')
            .substringAfterLast('/')
            .ifBlank { "所选文件夹" }

        // Avoid blocking UI thread with synchronous DocumentFile Binder IPC or flashing a 320dp
        // spinner that snaps to 610dp 14ms mid-open: scan off-thread first and show the spinner
        // fallback ONLY if scanning exceeds 60ms (local folders finish in ~5-15ms -> Frame 0 opens
        // directly at final height with all candidates ready!).
        val scanFinished = AtomicBoolean(false)
        val spinnerShown = AtomicBoolean(false)
        val mainHandler = Handler(Looper.getMainLooper())
        val showSpinnerRunnable = Runnable {
            if (!scanFinished.get() && !isFinishing && !isDestroyed) {
                spinnerShown.set(true)
                viewModel.openFolderScanPreview(initialFolderName)
            }
        }
        mainHandler.postDelayed(showSpinnerRunnable, 60L)

        Thread {
            val found = mutableListOf<FolderScanCandidate>()
            if (canDirectRead) {
                directDir.walkTopDown().maxDepth(6).forEach { file ->
                    if (file.isFile && isImportableBookName(file.name) && file.length() > 0L) {
                        val rel = runCatching {
                            file.parentFile?.relativeToOrSelf(directDir)?.path
                                ?.takeIf { it != "." }
                                ?: ""
                        }.getOrDefault("")
                        val format = file.extension.lowercase().ifBlank { "book" }
                        found.add(
                            FolderScanCandidate(
                                id = file.absolutePath,
                                fileName = file.name,
                                displayTitle = cleanBookTitle(file.nameWithoutExtension).ifBlank { file.nameWithoutExtension },
                                format = format,
                                sizeBytes = file.length(),
                                relativePath = rel,
                                localPath = file.absolutePath,
                                documentUri = null,
                            ),
                        )
                    }
                }
            }
            var rootDoc: DocumentFile? = null
            // Android 11+ 分区存储下直接 File 遍历不可见非媒体文件时，回退 SAF 单次游标批量扫描
            if (found.isEmpty()) {
                val rootTreeId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
                if (!rootTreeId.isNullOrBlank()) {
                    querySafTreeCandidates(treeUri, rootTreeId, "", found, 0)
                }
                if (found.isEmpty()) {
                    rootDoc = DocumentFile.fromTreeUri(this, treeUri)
                    if (rootDoc != null) {
                        scanDocumentFileTreeCandidates(rootDoc, "", found, 0)
                    }
                }
            }
            val resolvedFolderName = if (canDirectRead) {
                initialFolderName
            } else {
                val docName = rootDoc?.name ?: runCatching {
                    DocumentFile.fromTreeUri(this, treeUri)?.name
                }.getOrNull()
                (directDir?.name ?: docName ?: displayNameForUri(treeUri) ?: initialFolderName)
                    .substringAfterLast(':')
                    .substringAfterLast('/')
                    .ifBlank { "所选文件夹" }
            }
            val sorted = found.sortedWith(
                compareBy<FolderScanCandidate> { it.relativePath.lowercase() }
                    .thenBy { it.fileName.lowercase() },
            )
            scanFinished.set(true)
            mainHandler.removeCallbacks(showSpinnerRunnable)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (!spinnerShown.get()) {
                    viewModel.openFolderScanPreviewReady(resolvedFolderName, sorted)
                } else {
                    viewModel.updateFolderScanCandidates(resolvedFolderName, sorted)
                }
            }
        }.start()
    }

    private val pickFontLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@registerForActivityResult
        val data = result.data ?: return@registerForActivityResult
        val uris = buildList {
            val clip = data.clipData
            if (clip != null && clip.itemCount > 0) {
                for (i in 0 until clip.itemCount) {
                    clip.getItemAt(i)?.uri?.let { add(it) }
                }
            } else {
                data.data?.let { add(it) }
            }
        }
        if (uris.isEmpty()) return@registerForActivityResult
        Thread {
            try {
                val imported = com.squartor.reader.ui.theme.importCustomUiFontsFromUris(this, uris)
                if (imported != null) {
                    runOnUiThread {
                        viewModel.registerImportedFont(
                            font = com.squartor.reader.model.ImportedFont(
                                name = imported.displayName,
                                path = imported.filePath,
                            ),
                            applyAsUiFont = false,
                            applyAsReaderFont = true,
                        )
                    }
                } else {
                    runOnUiThread {
                        Toast.makeText(
                            this,
                            "不支持的字体文件格式（仅支持 .ttf / .otf / .ttc）",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            } catch (_: Throwable) {
            }
        }.start()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val createUptimeMs = SystemClock.uptimeMillis()
        // App always cold-starts on Tab 0 (Home), whose top Color-Wash waterfall uses crisp
        // white status-bar icons in both Light and Dark themes — match from Frame 0 to prevent
        // a 500ms black -> white status-bar flash right after the Native Splash lifts.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
        )
        super.onCreate(savedInstanceState)
        AppContentResolverHolder.init(applicationContext)
        MangaHardwareEnhancer.initAssets(applicationContext)
        // Eagerly trigger ViewModel + SharedPreferences async load and CoverAssetCache static state init
        // in the global snapshot before Compose enters its first composition snapshot.
        viewModel.books.value
        com.squartor.reader.ui.glass.CoverAssetCache.versionTick
        WindowCompat.setDecorFitsSystemWindows(window, false)
        syncPredictiveBackWindowFrame()
        requestHighestRefreshRate()
        handleIncomingBookIntent(intent)

        lifecycleScope.launch {
            AppViewModel.relinkFolderRequests.collect {
                launchRelinkFolderPicker()
            }
        }
        lifecycleScope.launch {
            AppViewModel.autoReleaseAllFilesRequests.collect {
                launchAllFilesAutoRelease()
            }
        }
        lifecycleScope.launch {
            AppViewModel.pickMovedBookFileRequests.collect { bookId ->
                launchPickMovedBookFile(bookId)
            }
        }
        lifecycleScope.launch {
            AppViewModel.locateMovedBookWithPermissionRequests.collect { bookId ->
                launchLocateMovedBookWithPermission(bookId)
            }
        }
        lifecycleScope.launch {
            AppViewModel.allFilesPermissionOnlyRequests.collect {
                launchAllFilesPermissionSettingsOnly()
            }
        }
        val isRobolectricBoot = "robolectric".equals(Build.FINGERPRINT, ignoreCase = true)
        if (!isRobolectricBoot) {
            viewModel.evaluateFirstLaunchAllFilesPromptAsync(hasAllFilesAccess())
        } else {
            AppViewModel.updateAllFilesAccessState(hasAllFilesAccess())
        }

        val firstLoadedUiComposed = java.util.concurrent.atomic.AtomicBoolean(false)
        setContent {
            SQuartorRootApp(
                viewModel = viewModel,
                onPickBookFiles = ::launchBookFilePicker,
                onPickBookFolder = ::launchBookFolderPicker,
                onConfirmFolderImport = ::confirmFolderImportCandidates,
                onPickFontFile = ::launchFontFilePicker,
                onSaveImageToGallery = ::saveImageBytesToGallery,
                onStartupFirstFrameReady = {
                    if (firstLoadedUiComposed.compareAndSet(false, true)) {
                        findViewById<View>(android.R.id.content)?.postInvalidateOnAnimation()
                    }
                },
            )
        }

        val isRobolectric = "robolectric".equals(Build.FINGERPRINT, ignoreCase = true)
        if (!isRobolectric) {
            // Android 12+：不注册 setOnExitAnimationListener，避免系统 StartingWindow 移除后再异步
            // 把 SplashScreenView reparent 到 DecorView 引发「闪一下在读页 -> 瞬间回到图标 -> 再进在读页」竞态；
            // 仅通过 onPreDraw 等 Compose 完成真实书目/主题色/封面缓存重组后放行，由 SystemUI 在 SurfaceFlinger 层原子淡出。
            val reportedFullyDrawn = java.util.concurrent.atomic.AtomicBoolean(false)
            val contentView = findViewById<View>(android.R.id.content)
            if (contentView != null) {
                contentView.viewTreeObserver.addOnPreDrawListener(
                    object : ViewTreeObserver.OnPreDrawListener {
                        override fun onPreDraw(): Boolean {
                            val timedOut = SystemClock.uptimeMillis() - createUptimeMs >= 2000L
                            val ready = firstLoadedUiComposed.get() &&
                                !viewModel.loading.value &&
                                viewModel.startupPrewarmReady.value
                            if (ready || timedOut) {
                                contentView.viewTreeObserver.removeOnPreDrawListener(this)
                                if (reportedFullyDrawn.compareAndSet(false, true)) {
                                    runCatching { reportFullyDrawn() }
                                }
                                return true
                            }
                            return false
                        }
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingBookIntent(intent)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        syncPredictiveBackWindowFrame()
    }

    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        syncPredictiveBackWindowFrame()
    }

    override fun onResume() {
        super.onResume()
        resumePendingAllFilesActionsIfGranted()
        syncPredictiveBackWindowFrame()
        requestHighestRefreshRate()
    }

    override fun onPause() {
        viewModel.flushActiveReadingSessionIfAny(endSession = false, synchronousDiskWrite = true)
        viewModel.flushPendingPersistence()
        super.onPause()
    }

    override fun dispatchTouchEvent(ev: android.view.MotionEvent?): Boolean {
        AppInteractionQuietGate.notifyTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        viewModel.notifyReaderUserActivity()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            syncPredictiveBackWindowFrame()
            requestHighestRefreshRate()
        }
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        val code = event.keyCode
        if (code == android.view.KeyEvent.KEYCODE_VOLUME_UP ||
            code == android.view.KeyEvent.KEYCODE_VOLUME_DOWN
        ) {
            val handler = com.squartor.reader.ui.reader.ReaderVolumeKeyBridge.onVolumeKeyAction
            if (handler != null) {
                val isUp = code == android.view.KeyEvent.KEYCODE_VOLUME_UP
                val isDownAction = event.action == android.view.KeyEvent.ACTION_DOWN
                if ((isDownAction || event.action == android.view.KeyEvent.ACTION_UP) &&
                    handler(isUp, isDownAction, event.repeatCount)
                ) {
                    viewModel.notifyReaderUserActivity()
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        CoverAssetCache.trimMemory(level)
        trimShelfCoverCache(level)
        ReaderPreloadCache.trimMemory(level)
        ReaderImageCache.trimMemory(level)
        MangaHardwareEnhancer.trimMemory(level)
        FixedLayoutPageBitmapCache.trimMemory(level)
        PdfPageBitmapCache.trimMemory(level)
        ReaderGalleryThumbCache.trimMemory(level)
        StatsMangaHalftoneCache.trimMemory(level)
        FolderScanCoverCache.trimMemory(level)
        OnlineComicBlurredHeaderCache.trimMemory(level)
        com.squartor.reader.ui.glass.DetailWaterfallGpuBakeCache.trimMemory(level)
        VeneraSourceRepository.trimMemoryIfInitialized(level)
        LegadoSourceRepository.trimMemoryIfInitialized(level)
        if (level >= TRIM_MEMORY_BACKGROUND) {
            SafZipReader.evictAll()
        }
    }

    private fun launchBookFilePicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(
                Intent.EXTRA_MIME_TYPES,
                arrayOf(
                    "application/epub+zip",
                    "application/pdf",
                    "application/vnd.comicbook+zip",
                    "application/x-cbz",
                    "application/x-mobipocket-ebook",
                    "text/plain",
                    "application/octet-stream",
                    "*/*",
                ),
            )
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        try {
            pickBooksLauncher.launch(intent)
        } catch (_: Throwable) {
        }
    }

    private fun launchBookFolderPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)
        }
        try {
            pickFolderLauncher.launch(intent)
        } catch (_: Throwable) {
        }
    }

    private fun hasAllFilesAccess(): Boolean = Environment.isExternalStorageManager()

    private fun launchAllFilesPermissionSettingsOnly() {
        if (hasAllFilesAccess()) {
            AppViewModel.updateAllFilesAccessState(true)
            return
        }
        val appIntent = Intent(
            android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:$packageName"),
        )
        try {
            requestAllFilesPermissionLauncher.launch(appIntent)
        } catch (_: Throwable) {
            try {
                requestAllFilesPermissionLauncher.launch(
                    Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
                )
            } catch (_: Throwable) {
            }
        }
    }

    private fun launchAllFilesAutoRelease() {
        if (hasAllFilesAccess()) {
            viewModel.autoReleaseManagedCopiesAllFiles()
            return
        }
        pendingAutoReleaseAfterAllFilesGrant = true
        viewModel.repository.savePendingAutoRelease(true)
        val appIntent = Intent(
            android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:$packageName"),
        )
        try {
            requestAllFilesPermissionLauncher.launch(appIntent)
        } catch (_: Throwable) {
            try {
                requestAllFilesPermissionLauncher.launch(
                    Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
                )
            } catch (_: Throwable) {
                pendingAutoReleaseAfterAllFilesGrant = false
            }
        }
    }

    private fun launchRelinkFolderPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)
        }
        try {
            pickRelinkFolderLauncher.launch(intent)
        } catch (_: Throwable) {
        }
    }

    /**
     * 当已具备所有文件访问权限且默认导入模式为「引用原文件」时，
     * 将 QQ / 微信等外部「打开方式」传入的临时流直接落盘至 `Documents/SQuartor/`，
     * 避免持续在应用内部产生大体积副本。
     */
    private fun saveIncomingUriToPublicBooksDir(uri: Uri): File? {
        if (!hasAllFilesAccess()) return null
        val publicDir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
            "SQuartor",
        )
        if (!publicDir.exists() && !publicDir.mkdirs()) return null
        if (!publicDir.canWrite()) return null
        val rawName = (displayNameForUri(uri) ?: "book_${System.currentTimeMillis()}.epub")
            .replace(Regex("""[\\/:*?"<>|\r\n]+"""), "_")
            .trim()
            .ifBlank { "book_${System.currentTimeMillis()}.epub" }
        val dot = rawName.lastIndexOf('.')
        val base = if (dot > 0) rawName.substring(0, dot).take(80) else rawName.take(80)
        val ext = if (dot > 0) rawName.substring(dot) else ".epub"
        val tmp = File(publicDir, ".incoming_${System.nanoTime()}.sqtmp")
        return try {
            val digest = java.security.MessageDigest.getInstance("SHA-256")
            var written = 0L
            val buf = ByteArray(64 * 1024)
            contentResolver.openInputStream(uri)?.use { input ->
                tmp.outputStream().use { out ->
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        digest.update(buf, 0, n)
                        written += n
                    }
                    out.flush()
                }
            } ?: return null
            if (written <= 0L) {
                tmp.delete()
                return null
            }
            val newSha = digest.digest().joinToString("") { "%02x".format(it) }
            var dest = File(publicDir, "$base$ext")
            var suffix = 2
            while (dest.exists()) {
                if (dest.isFile && dest.length() == written) {
                    val existingSha = runCatching {
                        val d = java.security.MessageDigest.getInstance("SHA-256")
                        dest.inputStream().use { ins ->
                            while (true) {
                                val r = ins.read(buf)
                                if (r <= 0) break
                                d.update(buf, 0, r)
                            }
                        }
                        d.digest().joinToString("") { "%02x".format(it) }
                    }.getOrNull()
                    if (existingSha == newSha) {
                        tmp.delete()
                        return dest
                    }
                }
                dest = File(publicDir, "$base ($suffix)$ext")
                suffix++
            }
            if (tmp.renameTo(dest)) dest else {
                tmp.delete()
                null
            }
        } catch (_: Throwable) {
            runCatching { tmp.delete() }
            null
        }
    }

    private fun launchFontFilePicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            putExtra(
                Intent.EXTRA_MIME_TYPES,
                arrayOf(
                    "font/ttf",
                    "font/otf",
                    "application/x-font-ttf",
                    "application/x-font-opentype",
                    "application/octet-stream",
                    "*/*",
                ),
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            pickFontLauncher.launch(intent)
        } catch (_: Throwable) {
        }
    }

    private fun handleIncomingBookIntent(intent: Intent?) {
        if (intent == null) return
        val previewDirPath = intent.getStringExtra("preview_dir")
        if (!previewDirPath.isNullOrBlank()) {
            val dir = File(previewDirPath)
            val folderTitle = dir.name.ifBlank { "所选文件夹" }
            val scanFinished = AtomicBoolean(false)
            val spinnerShown = AtomicBoolean(false)
            val mainHandler = Handler(Looper.getMainLooper())
            val showSpinnerRunnable = Runnable {
                if (!scanFinished.get() && !isFinishing && !isDestroyed) {
                    spinnerShown.set(true)
                    viewModel.openFolderScanPreview(folderTitle)
                }
            }
            mainHandler.postDelayed(showSpinnerRunnable, 60L)
            Thread {
                val candidates = if (dir.exists() && dir.isDirectory) {
                    dir.walkTopDown().maxDepth(4)
                        .filter { it.isFile && isImportableBookName(it.name) && it.length() > 0L }
                        .sortedBy { it.name.lowercase() }
                        .map { f ->
                            val ext = f.extension.lowercase().ifEmpty { "epub" }
                            val rawTitle = f.nameWithoutExtension.ifBlank { f.name }
                            FolderScanCandidate(
                                id = f.absolutePath,
                                fileName = f.name,
                                displayTitle = cleanBookTitle(rawTitle).ifBlank { rawTitle },
                                format = ext,
                                sizeBytes = f.length(),
                                relativePath = f.parentFile?.takeIf { it.absolutePath != dir.absolutePath }?.name.orEmpty(),
                                localPath = f.absolutePath,
                            )
                        }
                        .toList()
                } else {
                    emptyList()
                }
                scanFinished.set(true)
                mainHandler.removeCallbacks(showSpinnerRunnable)
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (!spinnerShown.get()) {
                        viewModel.openFolderScanPreviewReady(folderTitle, candidates)
                    } else {
                        viewModel.updateFolderScanCandidates(folderTitle, candidates)
                    }
                }
            }.start()
            return
        }
        val importDirPath = intent.getStringExtra("import_dir")
        if (!importDirPath.isNullOrBlank()) {
            Thread {
                val dir = File(importDirPath)
                if (dir.exists() && dir.isDirectory) {
                    val files = dir.walkTopDown().maxDepth(4)
                        .filter { it.isFile && isImportableBookName(it.name) && it.length() > 0L }
                        .map { it.absolutePath }
                        .toList()
                    if (files.isNotEmpty()) {
                        val folderName = dir.name
                        runOnUiThread { viewModel.importFiles(files, sourceFolderName = folderName) }
                    }
                }
            }.start()
            return
        }
        val uri = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            else -> null
        } ?: return

        Thread {
            val preferLinked = viewModel.style.value.defaultBookStorageMode ==
                com.squartor.reader.model.BookStorageMode.LINKED_URI
            val savedPublicFile = if (preferLinked) saveIncomingUriToPublicBooksDir(uri) else null
            if (savedPublicFile != null) {
                runOnUiThread {
                    viewModel.importFiles(
                        paths = listOf(savedPublicFile.absolutePath),
                        displayNamesByPath = mapOf(savedPublicFile.absolutePath to savedPublicFile.name),
                    )
                }
                return@Thread
            }
            val resolved = resolvePickedUrisToSources(listOf(uri), allowZeroCopySaf = false)
            if (resolved.sources.isNotEmpty()) {
                runOnUiThread {
                    viewModel.importFiles(
                        paths = resolved.sources,
                        sourceUrisByPath = resolved.sourceUrisByPath,
                        displayNamesByPath = resolved.displayNamesByPath,
                        forceManagedCopyPaths = resolved.forceManagedCopyPaths,
                    )
                }
            }
        }.start()
    }

    private fun hasPersistedReadPermissionForUri(uri: Uri): Boolean {
        return runCatching {
            val persisted = contentResolver.persistedUriPermissions
            if (persisted.any { it.isReadPermission && it.uri == uri }) return true
            if (DocumentsContract.isTreeUri(uri)) {
                val targetTreeId = DocumentsContract.getTreeDocumentId(uri)
                val targetAuthority = uri.authority
                persisted.any { perm ->
                    perm.isReadPermission &&
                        perm.uri.authority == targetAuthority &&
                        DocumentsContract.isTreeUri(perm.uri) &&
                        runCatching { DocumentsContract.getTreeDocumentId(perm.uri) == targetTreeId }.getOrDefault(false)
                }
            } else {
                false
            }
        }.getOrDefault(false)
    }

    private fun resolvePickedUrisToSources(
        uris: List<Uri>,
        allowZeroCopySaf: Boolean,
    ): ResolvedPickedSources {
        val picked = mutableListOf<String>()
        val sourceUrisByPath = HashMap<String, String>()
        val displayNamesByPath = HashMap<String, String>()
        val forceManagedCopyPaths = HashSet<String>()
        val targetRoot by lazy {
            File(cacheDir, "picked_books/${System.currentTimeMillis()}").apply { mkdirs() }
        }
        for (uri in uris) {
            try {
                var persistedOk = false
                if (uri.scheme == "content") {
                    persistedOk = runCatching {
                        contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION,
                        )
                        true
                    }.getOrDefault(false) || hasPersistedReadPermissionForUri(uri)
                }
                val realPath = resolveRealPathFromUri(uri)
                if (realPath != null && File(realPath).exists() && File(realPath).length() > 0L) {
                    picked.add(realPath)
                    sourceUrisByPath[realPath] = uri.toString()
                    displayNamesByPath[realPath] = File(realPath).name
                } else if (uri.scheme == "content" && allowZeroCopySaf && persistedOk) {
                    val displayName = displayNameForUri(uri) ?: "book"
                    if (isImportableBookName(displayName) || isImportableBookUri(uri)) {
                        val uriStr = uri.toString()
                        picked.add(uriStr)
                        sourceUrisByPath[uriStr] = uriStr
                        displayNamesByPath[uriStr] = displayNameForImport(uri, displayName)
                    }
                } else {
                    val displayName = displayNameForUri(uri) ?: "book"
                    if (isImportableBookName(displayName) || isImportableBookUri(uri)) {
                        val target = uniqueTargetFile(targetRoot, displayNameForImport(uri, displayName))
                        contentResolver.openInputStream(uri)?.use { input ->
                            target.outputStream().use { out -> input.copyTo(out) }
                        }
                        if (target.exists() && target.length() > 0L) {
                            picked.add(target.absolutePath)
                            if (persistedOk) {
                                sourceUrisByPath[target.absolutePath] = uri.toString()
                            }
                            displayNamesByPath[target.absolutePath] = target.name
                            forceManagedCopyPaths.add(target.absolutePath)
                        } else {
                            target.delete()
                        }
                    }
                }
            } catch (_: Throwable) {
            }
        }
        return ResolvedPickedSources(
            sources = picked,
            sourceUrisByPath = sourceUrisByPath,
            displayNamesByPath = displayNamesByPath,
            forceManagedCopyPaths = forceManagedCopyPaths,
        )
    }

    private fun saveImageBytesToGallery(bytes: ByteArray, ext: String) {
        if (bytes.isEmpty()) return
        Thread {
            try {
                val cleanExt = ext.lowercase().ifBlank { "jpg" }
                val mimeType = when (cleanExt) {
                    "png" -> "image/png"
                    "webp" -> "image/webp"
                    "gif" -> "image/gif"
                    else -> "image/jpeg"
                }
                val fileName = "squartor_${System.currentTimeMillis()}.$cleanExt"
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/SQuartor")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@Thread
                contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                contentResolver.update(uri, values, null, null)
                runOnUiThread {
                    Toast.makeText(this, "图片已保存到相册", Toast.LENGTH_SHORT).show()
                }
            } catch (_: Throwable) {
                runOnUiThread {
                    Toast.makeText(this, "图片保存失败", Toast.LENGTH_SHORT).show()
                }
            }
        }.start()
    }

    private fun confirmFolderImportCandidates(selected: List<FolderScanCandidate>) {
        val sourceFolderName = viewModel.folderScanPreview.value?.folderName
        viewModel.dismissFolderScanPreview()
        if (selected.isEmpty()) return
        viewModel.notifyPreparingImport("正在读取所选书籍…")
        val importStartSeq = viewModel.currentImportSessionSeq()
        Thread {
            val resolvedPaths = mutableListOf<String>()
            val sourceUrisByPath = HashMap<String, String>()
            val displayNamesByPath = HashMap<String, String>()
            val forceManagedCopyPaths = HashSet<String>()
            for (cand in selected) {
                if (viewModel.currentImportSessionSeq() != importStartSeq) return@Thread
                val direct = cand.localPath
                if (direct != null && File(direct).let { it.exists() && it.length() > 0L }) {
                    resolvedPaths.add(direct)
                    cand.documentUri?.let { sourceUrisByPath[direct] = it }
                    displayNamesByPath[direct] = cand.fileName
                    continue
                }
                val uriStr = cand.documentUri ?: continue
                try {
                    val uri = Uri.parse(uriStr)
                    val realPath = resolveRealPathFromUri(uri)
                    if (realPath != null && File(realPath).let { it.exists() && it.length() > 0L }) {
                        resolvedPaths.add(realPath)
                        sourceUrisByPath[realPath] = uriStr
                        displayNamesByPath[realPath] = cand.fileName
                    } else {
                        // Zero-copy SAF tree import: pass content:// URI directly without copying to cacheDir/picked_books
                        resolvedPaths.add(uriStr)
                        sourceUrisByPath[uriStr] = uriStr
                        displayNamesByPath[uriStr] = displayNameForImport(uri, cand.fileName)
                        if (!hasPersistedReadPermissionForUri(uri)) {
                            val persistedIndividual = runCatching {
                                contentResolver.takePersistableUriPermission(
                                    uri,
                                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                                )
                                true
                            }.getOrDefault(false)
                            if (!persistedIndividual) {
                                forceManagedCopyPaths.add(uriStr)
                            }
                        }
                    }
                } catch (_: Throwable) {
                }
            }
            runOnUiThread {
                if (viewModel.currentImportSessionSeq() != importStartSeq) return@runOnUiThread
                if (resolvedPaths.isNotEmpty()) {
                    viewModel.importFiles(
                        paths = resolvedPaths,
                        sourceFolderName = sourceFolderName,
                        sourceUrisByPath = sourceUrisByPath,
                        displayNamesByPath = displayNamesByPath,
                        forceManagedCopyPaths = forceManagedCopyPaths,
                    )
                } else {
                    viewModel.cancelPreparingImport()
                }
            }
        }.start()
    }

    private fun querySafTreeCandidates(
        treeUri: Uri,
        parentDocId: String,
        relPrefix: String,
        out: MutableList<FolderScanCandidate>,
        depth: Int,
    ) {
        if (depth > 6) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
        )
        val subDirs = mutableListOf<Pair<String, String>>()
        try {
            contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
                while (cursor.moveToNext()) {
                    val docId = cursor.getString(idCol) ?: continue
                    val name = cursor.getString(nameCol) ?: ""
                    val mime = cursor.getString(mimeCol)?.lowercase() ?: ""
                    val sizeBytes = if (cursor.isNull(sizeCol)) 0L else cursor.getLong(sizeCol)
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        if (name.isNotBlank()) {
                            val nextPrefix = if (relPrefix.isEmpty()) name else "$relPrefix/$name"
                            subDirs.add(docId to nextPrefix)
                        }
                    } else {
                        val isBook = isImportableBookName(name) || mime.contains("epub") || mime.contains("pdf") || mime.startsWith("text/")
                        if (isBook && sizeBytes > 0L) {
                            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                            val targetName = displayNameForImport(docUri, name)
                            val dot = targetName.lastIndexOf('.')
                            val rawTitle = if (dot > 0) targetName.substring(0, dot) else targetName
                            val ext = if (dot > 0) targetName.substring(dot + 1).lowercase() else "book"
                            out.add(
                                FolderScanCandidate(
                                    id = docUri.toString(),
                                    fileName = targetName,
                                    displayTitle = cleanBookTitle(rawTitle).ifBlank { rawTitle },
                                    format = ext,
                                    sizeBytes = sizeBytes,
                                    relativePath = relPrefix,
                                    localPath = null,
                                    documentUri = docUri.toString(),
                                ),
                            )
                        }
                    }
                }
            }
        } catch (_: Throwable) {
        }
        for ((subId, subRel) in subDirs) {
            querySafTreeCandidates(treeUri, subId, subRel, out, depth + 1)
        }
    }

    private fun scanDocumentFileTreeCandidates(
        dir: DocumentFile,
        relPrefix: String,
        out: MutableList<FolderScanCandidate>,
        depth: Int,
    ) {
        if (depth > 6) return
        try {
            for (file in dir.listFiles()) {
                if (file.isDirectory) {
                    val childName = file.name?.takeIf { it.isNotBlank() } ?: continue
                    val nextPrefix = if (relPrefix.isEmpty()) childName else "$relPrefix/$childName"
                    scanDocumentFileTreeCandidates(file, nextPrefix, out, depth + 1)
                } else if (file.isFile) {
                    val name = file.name ?: ""
                    val mime = file.type?.lowercase() ?: ""
                    val isBook = isImportableBookName(name) || mime.contains("epub") || mime.contains("pdf") || mime.startsWith("text/")
                    val sizeBytes = file.length()
                    if (isBook && sizeBytes > 0L) {
                        val targetName = displayNameForImport(file.uri, name)
                        val dot = targetName.lastIndexOf('.')
                        val rawTitle = if (dot > 0) targetName.substring(0, dot) else targetName
                        val ext = if (dot > 0) targetName.substring(dot + 1).lowercase() else "book"
                        out.add(
                            FolderScanCandidate(
                                id = file.uri.toString(),
                                fileName = targetName,
                                displayTitle = cleanBookTitle(rawTitle).ifBlank { rawTitle },
                                format = ext,
                                sizeBytes = sizeBytes,
                                relativePath = relPrefix,
                                localPath = null,
                                documentUri = file.uri.toString(),
                            ),
                        )
                    }
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun resolveRealPathFromUri(uri: Uri): String? {
        if (uri.scheme == "file") {
            val path = uri.path
            if (path != null && File(path).exists() && File(path).canRead()) return path
        }
        if (uri.scheme == "content") {
            val authority = uri.authority
            val docId = try {
                if (DocumentsContract.isDocumentUri(this, uri)) {
                    DocumentsContract.getDocumentId(uri)
                } else {
                    uri.path?.substringAfter("/document/", "")?.ifEmpty { uri.path?.substringAfter("/tree/", "") }
                }
            } catch (_: Throwable) {
                null
            }
            if (docId != null) {
                if (docId.startsWith("raw:")) {
                    val file = File(docId.removePrefix("raw:"))
                    if (file.exists() && file.canRead()) return file.absolutePath
                }
                if (authority == "com.android.externalstorage.documents") {
                    val split = docId.split(":")
                    val type = split[0]
                    val relPath = if (split.size > 1) split[1] else ""
                    val fullPath = if ("primary".equals(type, ignoreCase = true)) {
                        "${Environment.getExternalStorageDirectory()}/$relPath"
                    } else {
                        "/storage/$type/$relPath"
                    }
                    val file = File(fullPath)
                    if (file.exists() && file.canRead()) return file.absolutePath
                }
            }
        }
        return null
    }

    private fun resolveRealDirectoryFromTreeUri(treeUri: Uri): File? {
        return try {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val split = docId.split(":")
            val type = split[0]
            val relPath = if (split.size > 1) split[1] else ""
            val candidate = if ("primary".equals(type, ignoreCase = true)) {
                File(Environment.getExternalStorageDirectory(), relPath)
            } else {
                File("/storage/$type/$relPath")
            }
            if (candidate.exists() && candidate.isDirectory && candidate.canRead()) candidate else null
        } catch (_: Throwable) {
            null
        }
    }

    private fun displayNameForImport(uri: Uri, fallback: String): String {
        val name = fallback.ifBlank { uri.lastPathSegment ?: "book" }
        if (isImportableBookName(name)) return name
        val lowerMime = contentResolver.getType(uri)?.lowercase() ?: ""
        return when {
            lowerMime.contains("epub") -> "$name.epub"
            lowerMime.contains("comicbook+zip") || lowerMime.contains("x-cbz") -> "$name.cbz"
            lowerMime.contains("mobipocket") -> "$name.mobi"
            lowerMime.contains("pdf") -> "$name.pdf"
            lowerMime.startsWith("text/") -> "$name.txt"
            else -> name
        }
    }

    private fun displayNameForUri(uri: Uri): String? {
        if (uri.scheme == "file") return File(uri.path ?: return null).name
        var cursor: Cursor? = null
        return try {
            cursor = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            if (cursor != null && cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index) else null
            } else null
        } catch (_: Throwable) {
            null
        } finally {
            cursor?.close()
        } ?: uri.lastPathSegment
    }

    private fun isImportableBookUri(uri: Uri): Boolean {
        val value = uri.toString().lowercase()
        val type = contentResolver.getType(uri)?.lowercase() ?: ""
        return value.contains(".epub") ||
            value.contains(".cbz") ||
            value.contains(".mobi") ||
            value.contains(".prc") ||
            value.contains(".azw") ||
            value.contains(".pdf") ||
            value.contains(".txt") ||
            type.contains("epub") ||
            type.contains("comicbook+zip") ||
            type.contains("x-cbz") ||
            type.contains("mobipocket") ||
            type.contains("pdf") ||
            type.startsWith("text/")
    }

    private fun isImportableBookName(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(".epub") ||
            lower.endsWith(".cbz") ||
            lower.endsWith(".mobi") ||
            lower.endsWith(".prc") ||
            lower.endsWith(".azw") ||
            lower.endsWith(".pdf") ||
            lower.endsWith(".txt")
    }

    private fun uniqueTargetFile(targetDir: File, displayName: String): File {
        val cleanName = displayName.replace(Regex("""[\\/:*?"<>|]"""), "_")
        var candidate = File(targetDir, cleanName)
        if (!candidate.exists()) return candidate
        val dot = cleanName.lastIndexOf('.')
        val base = if (dot > 0) cleanName.substring(0, dot) else cleanName
        val ext = if (dot > 0) cleanName.substring(dot) else ""
        var idx = 2
        while (candidate.exists()) {
            candidate = File(targetDir, "$base ($idx)$ext")
            idx++
        }
        return candidate
    }

    private fun requestHighestRefreshRate() {
        val currentDisplay = display ?: return
        val currentMode = currentDisplay.mode
        val bestMode = currentDisplay.supportedModes
            .filter {
                it.physicalWidth == currentMode.physicalWidth &&
                    it.physicalHeight == currentMode.physicalHeight
            }
            .maxByOrNull { it.refreshRate } ?: return
        val attrs = window.attributes
        if (attrs.preferredDisplayModeId != bestMode.modeId || attrs.preferredRefreshRate != bestMode.refreshRate) {
            window.attributes = attrs.apply {
                preferredDisplayModeId = bestMode.modeId
                preferredRefreshRate = bestMode.refreshRate
            }
        }
    }
}
