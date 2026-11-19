package com.squartor.reader

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.PowerManager
import android.os.SystemClock
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.view.View
import android.view.ViewTreeObserver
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
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.reader.ReaderPreloadCache
import com.squartor.reader.ui.screens.trimShelfCoverCache
import com.squartor.reader.ui.state.AppViewModel
import kotlinx.coroutines.launch
import java.io.File

private val MAIN_POWER_SAVE_FILTER = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)

class MainActivity : ComponentActivity() {

    private val viewModel: AppViewModel by viewModels()
    private val powerSaveReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == PowerManager.ACTION_POWER_SAVE_MODE_CHANGED) {
                requestHighestRefreshRate()
            }
        }
    }
    private var powerReceiverRegistered = false
    private var isPowerSaveState by mutableStateOf(false)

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
            val picked = resolvePickedUrisToFiles(uris)
            runOnUiThread {
                if (picked.isNotEmpty()) {
                    viewModel.importFiles(picked)
                } else {
                    viewModel.cancelPreparingImport()
                }
            }
        }.start()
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
        viewModel.notifyPreparingImport("正在扫描文件夹…")
        Thread {
            val picked = mutableListOf<String>()
            val directDir = resolveRealDirectoryFromTreeUri(treeUri)
            if (directDir != null && directDir.isDirectory && directDir.canRead()) {
                directDir.walkTopDown().maxDepth(6).forEach { file ->
                    if (file.isFile && isImportableBookName(file.name) && file.length() > 0L) {
                        picked.add(file.absolutePath)
                    }
                }
            }
            if (picked.isEmpty()) {
                val targetRoot = File(cacheDir, "picked_books/${System.currentTimeMillis()}").apply { mkdirs() }
                DocumentFile.fromTreeUri(this, treeUri)?.let { rootDoc ->
                    scanDocumentFileTree(rootDoc, targetRoot, picked, 0)
                }
            }
            runOnUiThread {
                if (picked.isNotEmpty()) {
                    viewModel.importFiles(picked)
                } else {
                    viewModel.cancelPreparingImport()
                }
            }
        }.start()
    }

    private val pickFontLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK || result.data?.data == null) return@registerForActivityResult
        val uri = result.data!!.data!!
        Thread {
            try {
                val name = displayNameForUri(uri) ?: "custom_font.ttf"
                val targetDir = File(cacheDir, "picked_fonts").apply { mkdirs() }
                val target = File(targetDir, name)
                contentResolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { out -> input.copyTo(out) }
                }
                if (target.exists() && target.length() > 0L) {
                    runOnUiThread { viewModel.importFontFile(target) }
                }
            } catch (_: Throwable) {
            }
        }.start()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val createUptimeMs = SystemClock.uptimeMillis()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
            navigationBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
        )
        super.onCreate(savedInstanceState)
        // Eagerly trigger ViewModel + SharedPreferences async load before Compose setup begins.
        viewModel.books.value
        WindowCompat.setDecorFitsSystemWindows(window, false)
        requestHighestRefreshRate()
        handleIncomingBookIntent(intent)

        setContent {
            SQuartorRootApp(
                viewModel = viewModel,
                isPowerSave = isPowerSaveState,
                onPickBookFiles = ::launchBookFilePicker,
                onPickBookFolder = ::launchBookFolderPicker,
                onPickFontFile = ::launchFontFilePicker,
                onSaveImageToGallery = ::saveImageBytesToGallery,
            )
        }

        val contentView = findViewById<View>(android.R.id.content)
        val isRobolectric = "robolectric".equals(Build.FINGERPRINT, ignoreCase = true)
        if (contentView != null && !isRobolectric) {
            contentView.viewTreeObserver.addOnPreDrawListener(
                object : ViewTreeObserver.OnPreDrawListener {
                    override fun onPreDraw(): Boolean {
                        val timedOut = SystemClock.uptimeMillis() - createUptimeMs >= 1050L
                        val ready = !viewModel.loading.value && viewModel.startupPrewarmReady.value
                        if (ready || timedOut) {
                            contentView.viewTreeObserver.removeOnPreDrawListener(this)
                            return true
                        }
                        return false
                    }
                },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingBookIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        if (!powerReceiverRegistered) {
            runCatching {
                registerReceiver(powerSaveReceiver, MAIN_POWER_SAVE_FILTER)
                powerReceiverRegistered = true
            }
        }
    }

    override fun onResume() {
        super.onResume()
        requestHighestRefreshRate()
    }

    override fun onStop() {
        if (powerReceiverRegistered) {
            runCatching { unregisterReceiver(powerSaveReceiver) }
            powerReceiverRegistered = false
        }
        super.onStop()
    }

    override fun onPause() {
        viewModel.flushPendingPersistence()
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            requestHighestRefreshRate()
        }
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        CoverAssetCache.trimMemory(level)
        trimShelfCoverCache(level)
        ReaderPreloadCache.trimMemory(level)
    }

    private fun launchBookFilePicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(
                Intent.EXTRA_MIME_TYPES,
                arrayOf("application/epub+zip", "text/plain", "application/octet-stream", "*/*"),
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

    private fun launchFontFilePicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            pickFontLauncher.launch(intent)
        } catch (_: Throwable) {
        }
    }

    private fun handleIncomingBookIntent(intent: Intent?) {
        if (intent == null) return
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
                        runOnUiThread { viewModel.importFiles(files) }
                    }
                }
            }.start()
            return
        }
        val uri = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            else -> null
        } ?: return

        Thread {
            val picked = resolvePickedUrisToFiles(listOf(uri))
            if (picked.isNotEmpty()) {
                runOnUiThread { viewModel.importFiles(picked) }
            }
        }.start()
    }

    private fun resolvePickedUrisToFiles(uris: List<Uri>): List<String> {
        val picked = mutableListOf<String>()
        val targetRoot by lazy {
            File(cacheDir, "picked_books/${System.currentTimeMillis()}").apply { mkdirs() }
        }
        for (uri in uris) {
            try {
                val realPath = resolveRealPathFromUri(uri)
                if (realPath != null && File(realPath).exists() && File(realPath).length() > 0L) {
                    picked.add(realPath)
                } else {
                    val displayName = displayNameForUri(uri) ?: "book"
                    if (isImportableBookName(displayName) || isImportableBookUri(uri)) {
                        val target = uniqueTargetFile(targetRoot, displayNameForImport(uri, displayName))
                        contentResolver.openInputStream(uri)?.use { input ->
                            target.outputStream().use { out -> input.copyTo(out) }
                        }
                        if (target.exists() && target.length() > 0L) {
                            picked.add(target.absolutePath)
                        } else {
                            target.delete()
                        }
                    }
                }
            } catch (_: Throwable) {
            }
        }
        return picked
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
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/SQuartor")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                }
                val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@Thread
                contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    contentResolver.update(uri, values, null, null)
                }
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

    private fun scanDocumentFileTree(
        dir: DocumentFile,
        targetDir: File,
        picked: MutableList<String>,
        depth: Int,
    ) {
        if (depth > 6) return
        try {
            for (file in dir.listFiles()) {
                if (file.isDirectory) {
                    scanDocumentFileTree(file, targetDir, picked, depth + 1)
                } else if (file.isFile) {
                    val name = file.name ?: ""
                    val mime = file.type?.lowercase() ?: ""
                    val isBook = isImportableBookName(name) || mime.contains("epub") || mime.startsWith("text/")
                    if (isBook && file.length() > 0L) {
                        val targetName = displayNameForImport(file.uri, name)
                        val output = uniqueTargetFile(targetDir, targetName)
                        contentResolver.openInputStream(file.uri)?.use { input ->
                            output.outputStream().use { out -> input.copyTo(out) }
                        }
                        if (output.exists() && output.length() > 0L) {
                            picked.add(output.absolutePath)
                        } else {
                            output.delete()
                        }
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
        return value.contains(".epub") || value.contains(".txt") || type.contains("epub") || type.startsWith("text/")
    }

    private fun isImportableBookName(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(".epub") || lower.endsWith(".txt")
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
        val isPowerSave = getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
        isPowerSaveState = isPowerSave
        if (isPowerSave) {
            // 低电量模式下不强行锁定高刷 Mode/DecorView 投票，配合系统 60Hz 省电稳帧避免刷新率来回跳变
            window.attributes = window.attributes.apply {
                if (preferredDisplayModeId != 0 || preferredRefreshRate != 0f) {
                    preferredDisplayModeId = 0
                    preferredRefreshRate = 0f
                }
            }
            return
        }
        val currentDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay
        } ?: return
        val currentMode = currentDisplay.mode
        val bestMode = currentDisplay.supportedModes
            .filter {
                it.physicalWidth == currentMode.physicalWidth &&
                    it.physicalHeight == currentMode.physicalHeight
            }
            .maxByOrNull { it.refreshRate } ?: return
        window.attributes = window.attributes.apply {
            preferredDisplayModeId = bestMode.modeId
            preferredRefreshRate = bestMode.refreshRate
        }
    }
}
