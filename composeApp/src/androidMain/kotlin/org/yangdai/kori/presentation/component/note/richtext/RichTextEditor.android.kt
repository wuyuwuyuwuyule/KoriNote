package org.yangdai.kori.presentation.component.note.richtext

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.OpenableColumns
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.webkit.JavascriptInterface
import android.webkit.MimeTypeMap
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.webkit.WebViewAssetLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.yangdai.kori.presentation.component.dialog.ImageViewerDialog
import org.yangdai.kori.presentation.theme.AppConfig
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.roundToInt

private const val RICH_EDITOR_ENTRY_URL =
    "https://${WebViewAssetLoader.DEFAULT_DOMAIN}/assets/rich-editor/index.html"

private const val FILES_BASE_URL =
    "https://${WebViewAssetLoader.DEFAULT_DOMAIN}/files/"

@Serializable
private data class RichEditorThemePayload(
    val darkMode: Boolean,
    val backgroundColor: String,
    val surfaceColor: String,
    val surfaceElevatedColor: String,
    val cardColor: String,
    val textColor: String,
    val secondaryTextColor: String,
    val primaryColor: String,
    val primaryForegroundColor: String,
    val fontScale: Float,
    val fontFamily: String,
    val customFontUrl: String
)

@Serializable
private data class RichEditorAttachmentPayload(
    val src: String,
    val name: String,
    val size: Long,
    val mime: String
)

private val bridgeJson = Json { encodeDefaults = true }

private fun encodeJsString(value: String): String =
    bridgeJson.encodeToString(value)
        .replace("\u2028", "\\u2028")
        .replace("\u2029", "\\u2029")

@SuppressLint("SetJavaScriptEnabled")
@Composable
actual fun RichTextEditor(
    modifier: Modifier,
    noteId: String,
    textFieldState: TextFieldState,
    readOnly: Boolean,
    toolbarConfigJson: String,
    onToolbarConfigChanged: (String) -> Unit,
    printTrigger: MutableState<Boolean>,
    focusTrigger: MutableState<Boolean>,
    blurTrigger: MutableState<Boolean>,
    scrollToTopTrigger: MutableState<Boolean>,
    openCustomizerTrigger: MutableState<Boolean>,
    onEditingStateChanged: (Boolean) -> Unit,
    styles: RichTextEditorStyles,
    appConfig: AppConfig
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    val latestContext by rememberUpdatedState(context)
    val latestNoteId by rememberUpdatedState(noteId)
    val latestTextFieldState by rememberUpdatedState(textFieldState)
    val latestOnToolbarConfigChanged by rememberUpdatedState(onToolbarConfigChanged)
    val latestOnEditingStateChanged by rememberUpdatedState(onEditingStateChanged)

    var webView by remember { mutableStateOf<WebView?>(null) }
    var isEditorReady by remember { mutableStateOf(false) }
    var clickedImageUrl by remember { mutableStateOf<String?>(null) }
    var lastSyncedHtml by remember { mutableStateOf<String?>(null) }
    var lastAppliedToolbarJson by remember { mutableStateOf("") }
    var pendingSaveAsFile by remember { mutableStateOf<File?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 9)
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val dirName = latestNoteId.ifBlank { "rich_images" }
            val imageUrls = uris.mapNotNull { uri ->
                copyPickedImageToInternalStorage(appContext, uri, dirName)
            }
            if (imageUrls.isNotEmpty()) {
                val urlsJson = bridgeJson.encodeToString(imageUrls)
                webView?.evaluateJavascript(
                    "window.KoriEditor && window.KoriEditor.insertImages($urlsJson);",
                    null
                )
            }
        }
    }

    val attachmentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val dirName = latestNoteId.ifBlank { "rich_attachments" }
            val attachments = uris.mapNotNull { uri ->
                copyPickedAttachmentToInternalStorage(appContext, uri, dirName)
            }
            if (attachments.isNotEmpty()) {
                val json = bridgeJson.encodeToString(attachments)
                webView?.evaluateJavascript(
                    "window.KoriEditor && window.KoriEditor.insertAttachments($json);",
                    null
                )
            }
        }
    }

    val saveAttachmentAsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { destUri ->
        val sourceFile = pendingSaveAsFile
        pendingSaveAsFile = null
        if (destUri == null || sourceFile == null || !sourceFile.exists()) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    appContext.contentResolver.openOutputStream(destUri)?.use { out ->
                        sourceFile.inputStream().use { input ->
                            input.copyTo(out)
                        }
                    } != null
                }.getOrDefault(false)
            }
            Toast.makeText(
                appContext,
                if (ok) "已保存附件" else "保存附件失败",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val jsBridge = remember(appContext) {
        RichEditorJsBridge(
            mainHandler = mainHandler,
            onReadyCallback = {
                isEditorReady = true
            },
            onContentChangedCallback = { html ->
                lastSyncedHtml = html
                if (latestTextFieldState.text.toString() != html) {
                    latestTextFieldState.setTextAndPlaceCursorAtEnd(html)
                }
            },
            onToolbarConfigChangedCallback = { json ->
                lastAppliedToolbarJson = json
                latestOnToolbarConfigChanged(json)
            },
            onPickImageCallback = {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onPickAttachmentCallback = {
                attachmentPickerLauncher.launch(arrayOf("*/*"))
            },
            onImageClickCallback = { url ->
                clickedImageUrl = url
            },
            onLinkClickCallback = { url ->
                openExternalLink(latestContext, url)
            },
            onAttachmentOpenCallback = { src, name, mime ->
                openInternalAttachment(latestContext, appContext, src, name, mime)
            },
            onAttachmentSaveAsCallback = { src, name, _ ->
                val resolved = resolveInternalFileFromUrl(appContext, src)
                if (resolved != null && resolved.exists()) {
                    pendingSaveAsFile = resolved
                    saveAttachmentAsLauncher.launch(name.ifBlank { resolved.name })
                } else {
                    Toast.makeText(appContext, "找不到附件文件", Toast.LENGTH_SHORT).show()
                }
            },
            onEditingStateChangedCallback = { editing ->
                latestOnEditingStateChanged(editing)
            }
        )
    }

    val webViewClient = remember(appContext) {
        RichEditorWebViewClient(appContext) { url ->
            openExternalLink(latestContext, url)
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(styles.backgroundColorInt)
                setLayerType(View.LAYER_TYPE_HARDWARE, null)
                clipToOutline = true
                isFocusable = true
                isFocusableInTouchMode = true
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
                overScrollMode = View.OVER_SCROLL_NEVER
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    allowFileAccess = false
                    allowContentAccess = false
                    loadsImagesAutomatically = true
                    builtInZoomControls = false
                    displayZoomControls = false
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    textZoom = 100
                }
                addJavascriptInterface(jsBridge, "AndroidBridge")
                this.webViewClient = webViewClient
                // Consume IME & navigationBars WindowInsets on WebView so Chromium never
                // shrinks visualViewport independently before/during the IME animation.
                ViewCompat.setOnApplyWindowInsetsListener(this) { _, _ ->
                    WindowInsetsCompat.CONSUMED
                }
                webView = this
                loadUrl(RICH_EDITOR_ENTRY_URL)
            }
        },
        update = { wv ->
            wv.setBackgroundColor(styles.backgroundColorInt)
        }
    )

    RichEditorInsetsBridge(
        webView = webView,
        isEditorReady = isEditorReady
    )

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, webView) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                webView?.evaluateJavascript(
                    "window.KoriEditor && window.KoriEditor.flush && window.KoriEditor.flush();",
                    null
                )
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webView?.let { wv ->
                wv.removeJavascriptInterface("AndroidBridge")
                wv.stopLoading()
                wv.loadUrl("about:blank")
                wv.clearHistory()
                wv.destroy()
            }
            webView = null
            isEditorReady = false
        }
    }

    // Sync theme, fontScale, fontFamily, and custom local font URL
    LaunchedEffect(isEditorReady, styles, appConfig, webView) {
        val wv = webView ?: return@LaunchedEffect
        if (!isEditorReady) return@LaunchedEffect
        val customFontUrl = if (appConfig.customFontPath.isNotBlank()) {
            "$FILES_BASE_URL${appConfig.customFontPath.trimStart('/')}"
        } else {
            ""
        }
        val payload = RichEditorThemePayload(
            darkMode = appConfig.darkMode,
            backgroundColor = styles.backgroundColor,
            surfaceColor = styles.surfaceColor,
            surfaceElevatedColor = styles.surfaceElevatedColor,
            cardColor = styles.cardColor,
            textColor = styles.textColor,
            secondaryTextColor = styles.secondaryTextColor,
            primaryColor = styles.primaryColor,
            primaryForegroundColor = styles.primaryForegroundColor,
            fontScale = appConfig.fontScale,
            fontFamily = appConfig.fontFamily.cssKey,
            customFontUrl = customFontUrl
        )
        val themeJson = bridgeJson.encodeToString(payload)
        wv.evaluateJavascript("window.KoriEditor && window.KoriEditor.setTheme($themeJson);", null)
    }

    // Sync read-only mode
    LaunchedEffect(isEditorReady, readOnly, webView) {
        val wv = webView ?: return@LaunchedEffect
        if (!isEditorReady) return@LaunchedEffect
        wv.evaluateJavascript("window.KoriEditor && window.KoriEditor.setReadOnly($readOnly);", null)
    }

    // Sync persisted toolbar configuration from DataStore
    LaunchedEffect(isEditorReady, toolbarConfigJson, webView) {
        val wv = webView ?: return@LaunchedEffect
        if (!isEditorReady || toolbarConfigJson.isBlank()) return@LaunchedEffect
        if (toolbarConfigJson == lastAppliedToolbarJson) return@LaunchedEffect
        lastAppliedToolbarJson = toolbarConfigJson
        val encoded = encodeJsString(toolbarConfigJson)
        wv.evaluateJavascript(
            "window.KoriEditor && window.KoriEditor.setToolbarConfig($encoded);",
            null
        )
    }

    // Sync external content updates (initial DB load, snapshot restore) into WebView
    LaunchedEffect(isEditorReady, webView) {
        val wv = webView ?: return@LaunchedEffect
        if (!isEditorReady) return@LaunchedEffect
        snapshotFlow { textFieldState.text.toString() }
            .collect { currentHtml ->
                if (lastSyncedHtml == null && currentHtml.isEmpty()) {
                    lastSyncedHtml = ""
                    return@collect
                }
                if (currentHtml != lastSyncedHtml) {
                    lastSyncedHtml = currentHtml
                    val encoded = encodeJsString(currentHtml)
                    wv.evaluateJavascript(
                        "window.KoriEditor && window.KoriEditor.setContent($encoded);",
                        null
                    )
                }
            }
    }

    // Focus trigger (e.g. pressing Next/Done in TitleTextField or creating a new note)
    LaunchedEffect(focusTrigger.value, isEditorReady, webView) {
        if (!focusTrigger.value || !isEditorReady) return@LaunchedEffect
        webView?.let { wv ->
            wv.requestFocus()
            wv.evaluateJavascript("window.KoriEditor && window.KoriEditor.focusEditor();", null)
        }
        focusTrigger.value = false
    }

    // Blur trigger (e.g. tapping ✓ Done button in top bar)
    LaunchedEffect(blurTrigger.value, isEditorReady, webView) {
        if (!blurTrigger.value || !isEditorReady) return@LaunchedEffect
        webView?.let { wv ->
            wv.evaluateJavascript("window.KoriEditor && window.KoriEditor.blurEditor();", null)
            wv.clearFocus()
            val imm = wv.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(wv.windowToken, 0)
        }
        blurTrigger.value = false
    }

    // Scroll-to-top trigger (e.g. double-tapping TopAppBar)
    LaunchedEffect(scrollToTopTrigger.value, isEditorReady, webView) {
        if (!scrollToTopTrigger.value || !isEditorReady) return@LaunchedEffect
        webView?.evaluateJavascript("window.KoriEditor && window.KoriEditor.scrollToTop();", null)
        scrollToTopTrigger.value = false
    }

    // Open toolbar customizer modal trigger
    LaunchedEffect(openCustomizerTrigger.value, isEditorReady, webView) {
        if (!openCustomizerTrigger.value || !isEditorReady) return@LaunchedEffect
        webView?.evaluateJavascript(
            "window.KoriEditor && window.KoriEditor.openToolbarCustomizer();",
            null
        )
        openCustomizerTrigger.value = false
    }

    // Print trigger
    LaunchedEffect(printTrigger.value, webView) {
        if (!printTrigger.value) return@LaunchedEffect
        webView?.let { createRichTextPrintJob(it, activity) }
        printTrigger.value = false
    }

    // Native fullscreen image viewer dialog
    clickedImageUrl?.let { url ->
        ImageViewerDialog(
            imageUrl = url,
            onDismissRequest = { clickedImageUrl = null }
        )
    }
}

@Composable
private fun RichEditorInsetsBridge(
    webView: WebView?,
    isEditorReady: Boolean
) {
    val density = LocalDensity.current
    val imeInsets = WindowInsets.ime
    val navBarInsets = WindowInsets.navigationBars

    LaunchedEffect(webView, isEditorReady, density) {
        val wv = webView ?: return@LaunchedEffect
        if (!isEditorReady) return@LaunchedEffect
        var lastBottomPx = -1
        var lastNavPx = -1
        snapshotFlow {
            val imePx = imeInsets.getBottom(density)
            val navPx = navBarInsets.getBottom(density)
            Pair(maxOf(imePx, navPx), navPx)
        }.collect { (bottomPx, navPx) ->
            if (bottomPx == lastBottomPx && navPx == lastNavPx) return@collect
            lastBottomPx = bottomPx
            lastNavPx = navPx
            val bottomCss = ((bottomPx * 100f) / density.density).roundToInt() / 100f
            val navCss = ((navPx * 100f) / density.density).roundToInt() / 100f
            wv.evaluateJavascript(
                "window.KoriEditor&&window.KoriEditor.setBottomInset($bottomCss,$navCss);",
                null
            )
        }
    }
}

private class RichEditorJsBridge(
    private val mainHandler: Handler,
    private val onReadyCallback: () -> Unit,
    private val onContentChangedCallback: (String) -> Unit,
    private val onToolbarConfigChangedCallback: (String) -> Unit,
    private val onPickImageCallback: () -> Unit,
    private val onPickAttachmentCallback: () -> Unit,
    private val onImageClickCallback: (String) -> Unit,
    private val onLinkClickCallback: (String) -> Unit,
    private val onAttachmentOpenCallback: (String, String, String) -> Unit,
    private val onAttachmentSaveAsCallback: (String, String, String) -> Unit,
    private val onEditingStateChangedCallback: (Boolean) -> Unit
) {
    @Suppress("unused")
    @JavascriptInterface
    fun onReady() {
        mainHandler.post { onReadyCallback() }
    }

    @Suppress("unused")
    @JavascriptInterface
    fun onContentChanged(html: String) {
        mainHandler.post { onContentChangedCallback(html) }
    }

    @Suppress("unused")
    @JavascriptInterface
    fun onToolbarConfigChanged(configJson: String) {
        mainHandler.post { onToolbarConfigChangedCallback(configJson) }
    }

    @Suppress("unused")
    @JavascriptInterface
    fun onPickImage() {
        mainHandler.post { onPickImageCallback() }
    }

    @Suppress("unused")
    @JavascriptInterface
    fun onPickAttachment() {
        mainHandler.post { onPickAttachmentCallback() }
    }

    @Suppress("unused")
    @JavascriptInterface
    fun onImageClick(url: String) {
        mainHandler.post { onImageClickCallback(url) }
    }

    @Suppress("unused")
    @JavascriptInterface
    fun onLinkClick(url: String) {
        mainHandler.post { onLinkClickCallback(url) }
    }

    @Suppress("unused")
    @JavascriptInterface
    fun onAttachmentOpen(src: String, name: String, mime: String) {
        mainHandler.post { onAttachmentOpenCallback(src, name, mime) }
    }

    @Suppress("unused")
    @JavascriptInterface
    fun onAttachmentSaveAs(src: String, name: String, mime: String) {
        mainHandler.post { onAttachmentSaveAsCallback(src, name, mime) }
    }

    @Suppress("unused")
    @JavascriptInterface
    fun onEditingStateChanged(editing: Boolean) {
        mainHandler.post { onEditingStateChangedCallback(editing) }
    }
}

private class RichEditorWebViewClient(
    context: Context,
    private val onExternalLinkClick: (String) -> Unit
) : WebViewClient() {

    private val assetLoader = WebViewAssetLoader.Builder()
        .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
        .addPathHandler(
            "/files/",
            WebViewAssetLoader.InternalStoragePathHandler(context, File(context.filesDir, ""))
        )
        .build()

    override fun shouldInterceptRequest(
        view: WebView,
        request: WebResourceRequest
    ): WebResourceResponse? {
        return assetLoader.shouldInterceptRequest(request.url)
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val url = request.url.toString()
        if (url.startsWith("https://${WebViewAssetLoader.DEFAULT_DOMAIN}/")) {
            return false
        }
        onExternalLinkClick(url)
        return true
    }
}

private suspend fun copyPickedImageToInternalStorage(
    context: Context,
    uri: Uri,
    parentDirName: String
): String? = withContext(Dispatchers.IO) {
    try {
        val safeDirName = parentDirName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "rich_images" }
        val parentDir = File(context.filesDir, safeDirName)
        if (!parentDir.exists()) {
            parentDir.mkdirs()
        }

        val mimeType = context.contentResolver.getType(uri).orEmpty()
        val ext = MimeTypeMap.getSingleton()
            .getExtensionFromMimeType(mimeType)
            ?.lowercase()
            ?.takeIf { it.matches(Regex("[a-z0-9]{2,5}")) }
            ?: "jpg"

        val fileName = "IMG_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.$ext"
        val destFile = File(parentDir, fileName)

        val copied = context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output)
            }
            true
        } ?: false

        if (!copied || !destFile.exists() || destFile.length() == 0L) {
            destFile.delete()
            return@withContext null
        }

        "$FILES_BASE_URL$safeDirName/$fileName"
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}

private suspend fun copyPickedAttachmentToInternalStorage(
    context: Context,
    uri: Uri,
    parentDirName: String
): RichEditorAttachmentPayload? = withContext(Dispatchers.IO) {
    try {
        val safeDirName = parentDirName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "rich_attachments" }
        val filesSubDir = File(File(context.filesDir, safeDirName), "files")
        if (!filesSubDir.exists()) {
            filesSubDir.mkdirs()
        }

        var originalName = ""
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIdx >= 0) {
                    originalName = cursor.getString(nameIdx).orEmpty()
                }
            }
        }

        val rawMime = context.contentResolver.getType(uri).orEmpty()
        val extFromName = originalName.substringAfterLast('.', "").lowercase()
            .takeIf { originalName.contains('.') && it.matches(Regex("[a-z0-9]{1,8}")) }
        val extFromMime = MimeTypeMap.getSingleton()
            .getExtensionFromMimeType(rawMime)
            ?.lowercase()
            ?.takeIf { it.matches(Regex("[a-z0-9]{1,8}")) }
        val ext = extFromName ?: extFromMime ?: "bin"

        val displayName = originalName.ifBlank { "attachment_${System.currentTimeMillis()}.$ext" }
        val storedFileName = "ATT_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.$ext"
        val destFile = File(filesSubDir, storedFileName)

        val copied = context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output)
            }
            true
        } ?: false

        if (!copied || !destFile.exists()) {
            destFile.delete()
            return@withContext null
        }

        val resolvedMime = rawMime.ifBlank {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        }

        RichEditorAttachmentPayload(
            src = "$FILES_BASE_URL$safeDirName/files/$storedFileName",
            name = displayName,
            size = destFile.length(),
            mime = resolvedMime
        )
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}

private fun resolveInternalFileFromUrl(appContext: Context, url: String): File? {
    val trimmed = url.trim()
    val relative = when {
        trimmed.startsWith(FILES_BASE_URL) -> trimmed.removePrefix(FILES_BASE_URL)
        trimmed.startsWith("/files/") -> trimmed.removePrefix("/files/")
        trimmed.startsWith("file://") -> {
            val f = File(trimmed.toUri().path ?: return null)
            return if (f.exists()) f else null
        }
        else -> return null
    }
    val decodedRel = Uri.decode(relative).trimStart('/')
    val candidate = File(appContext.filesDir, decodedRel)
    val baseCanonical = appContext.filesDir.canonicalPath
    val candidateCanonical = runCatching { candidate.canonicalPath }.getOrNull() ?: return null
    if (!candidateCanonical.startsWith(baseCanonical)) return null
    return candidate
}

private fun openInternalAttachment(
    uiContext: Context,
    appContext: Context,
    src: String,
    name: String,
    mime: String
) {
    val file = resolveInternalFileFromUrl(appContext, src)
    if (file == null || !file.exists()) {
        Toast.makeText(appContext, "找不到附件文件", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        val contentUri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            file
        )
        val ext = name.substringAfterLast('.', file.extension).lowercase()
        val resolvedMime = mime.takeIf { it.isNotBlank() && it != "*/*" }
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: "*/*"

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, resolvedMime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, name.ifBlank { file.name }).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        uiContext.startActivity(chooser)
    } catch (e: Exception) {
        e.printStackTrace()
        Toast.makeText(appContext, "没有可打开此文件的应用", Toast.LENGTH_SHORT).show()
    }
}

private fun openExternalLink(context: Context, url: String) {
    val trimmed = url.trim()
    if (trimmed.isEmpty()) return
    try {
        val uri = trimmed.toUri()
        if (uri.scheme.equals("http", ignoreCase = true) || uri.scheme.equals("https", ignoreCase = true)) {
            val customTabsIntent = CustomTabsIntent.Builder().setShowTitle(true).build()
            customTabsIntent.launchUrl(context, uri)
        } else {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    } catch (_: Exception) {
        try {
            val fallbackIntent = Intent(Intent.ACTION_VIEW, trimmed.toUri()).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallbackIntent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

private fun createRichTextPrintJob(webView: WebView, activity: Activity?) {
    (activity?.getSystemService(Context.PRINT_SERVICE) as? PrintManager)?.let { printManager ->
        val printAdapter = webView.createPrintDocumentAdapter("korinote_rich_text")
        val builder = PrintAttributes.Builder()
            .setMinMargins(PrintAttributes.Margins(1000, 1000, 1000, 1000))
            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
        printManager.print("KoriNote PDF", printAdapter, builder.build())
    }
}
