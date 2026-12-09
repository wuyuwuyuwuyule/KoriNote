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
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.MimeTypeMap
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.browser.customtabs.CustomTabsIntent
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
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
    val fontScale: Float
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
    scrollToTopTrigger: MutableState<Boolean>,
    openCustomizerTrigger: MutableState<Boolean>,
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

    var webView by remember { mutableStateOf<WebView?>(null) }
    var isEditorReady by remember { mutableStateOf(false) }
    var clickedImageUrl by remember { mutableStateOf<String?>(null) }
    var lastSyncedHtml by remember { mutableStateOf<String?>(null) }
    var lastAppliedToolbarJson by remember { mutableStateOf("") }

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
            onImageClickCallback = { url ->
                clickedImageUrl = url
            },
            onLinkClickCallback = { url ->
                openExternalLink(latestContext, url)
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
                webView = this
                loadUrl(RICH_EDITOR_ENTRY_URL)
            }
        },
        update = { wv ->
            wv.setBackgroundColor(styles.backgroundColorInt)
        }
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

    // Sync theme & fontScale whenever styles/appConfig change or editor becomes ready
    LaunchedEffect(isEditorReady, styles, appConfig, webView) {
        val wv = webView ?: return@LaunchedEffect
        if (!isEditorReady) return@LaunchedEffect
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
            fontScale = appConfig.fontScale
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

    // Sync external content updates (initial DB load, snapshot restore, template insert) into WebView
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

    // Focus trigger (e.g. pressing Done in TitleTextField moves cursor into body)
    LaunchedEffect(focusTrigger.value, isEditorReady, webView) {
        if (!focusTrigger.value || !isEditorReady) return@LaunchedEffect
        webView?.let { wv ->
            wv.requestFocus()
            wv.evaluateJavascript("window.KoriEditor && window.KoriEditor.focusEditor();", null)
        }
        focusTrigger.value = false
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

    // Native fullscreen image viewer dialog when user taps "查看大图" or taps image in read-only mode
    clickedImageUrl?.let { url ->
        ImageViewerDialog(
            imageUrl = url,
            onDismissRequest = { clickedImageUrl = null }
        )
    }
}

private class RichEditorJsBridge(
    private val mainHandler: Handler,
    private val onReadyCallback: () -> Unit,
    private val onContentChangedCallback: (String) -> Unit,
    private val onToolbarConfigChangedCallback: (String) -> Unit,
    private val onPickImageCallback: () -> Unit,
    private val onImageClickCallback: (String) -> Unit,
    private val onLinkClickCallback: (String) -> Unit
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
    fun onImageClick(url: String) {
        mainHandler.post { onImageClickCallback(url) }
    }

    @Suppress("unused")
    @JavascriptInterface
    fun onLinkClick(url: String) {
        mainHandler.post { onLinkClickCallback(url) }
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
