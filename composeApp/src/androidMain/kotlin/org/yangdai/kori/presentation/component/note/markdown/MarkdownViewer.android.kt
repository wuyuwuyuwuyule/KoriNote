package org.yangdai.kori.presentation.component.note.markdown

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.print.PrintAttributes
import android.print.PrintManager
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.LocalActivity
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.yangdai.kori.presentation.component.dialog.ImageViewerDialog
import org.yangdai.kori.presentation.component.note.markdown.MarkdownDefaults.Placeholders
import org.yangdai.kori.presentation.component.note.markdown.MarkdownDefaults.createScrollToOffsetScript
import org.yangdai.kori.presentation.component.note.markdown.MarkdownDefaults.processMarkdown
import org.yangdai.kori.presentation.theme.AppConfig
import org.yangdai.kori.presentation.util.toHexColor
import java.io.File

private const val PLACEHOLDER_LOAD_ID = "{{LOAD_ID}}"
private val outerBodyOpenRegex = Regex("^<body\\b[^>]*>", RegexOption.IGNORE_CASE)
private val outerBodyCloseRegex = Regex("</body>\\s*$", RegexOption.IGNORE_CASE)

private fun encodeMarkdownHtmlForJs(html: String): String =
    Json.encodeToString(html)
        .replace("\u2028", "\\u2028")
        .replace("\u2029", "\\u2029")

private fun escapeHtmlFallback(raw: String): String =
    "<pre style=\"white-space:pre-wrap;word-break:break-word;\">" +
        raw.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;") +
        "</pre>"

internal fun stripOuterBodyTag(html: String): String {
    val trimmed = html.trim()
    if (trimmed.isEmpty()) return ""
    return trimmed
        .replaceFirst(outerBodyOpenRegex, "")
        .replaceFirst(outerBodyCloseRegex, "")
}

private suspend fun renderMarkdownBodyHtml(markdownText: String): String =
    withContext(Dispatchers.Default) {
        val rawHtml = runCatching {
            processMarkdown(markdownText)
        }.getOrElse {
            escapeHtmlFallback(markdownText)
        }
        stripOuterBodyTag(rawHtml)
    }

@SuppressLint("SetJavaScriptEnabled")
@Composable
actual fun MarkdownViewer(
    modifier: Modifier,
    textFieldState: TextFieldState,
    firstVisibleCharPositon: Int,
    isSheetVisible: Boolean,
    printTrigger: MutableState<Boolean>,
    isActive: Boolean,
    styles: MarkdownStyles,
    appConfig: AppConfig
) {
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val baseTemplate = remember(styles, appConfig) {
        HTMLTemplate
            .replace(Placeholders.TEXT_COLOR, styles.hexTextColor)
            .replace(Placeholders.BACKGROUND_COLOR, styles.backgroundColor.toHexColor())
            .replace(Placeholders.CODE_BACKGROUND, styles.hexCodeBackgroundColor)
            .replace(Placeholders.PRE_BACKGROUND, styles.hexPreBackgroundColor)
            .replace(Placeholders.QUOTE_BACKGROUND, styles.hexQuoteBackgroundColor)
            .replace(Placeholders.LINK_COLOR, styles.hexLinkColor)
            .replace(Placeholders.BORDER_COLOR, styles.hexBorderColor)
            .replace(Placeholders.COLOR_SCHEME, if (appConfig.darkMode) "dark" else "light")
            .replace(Placeholders.FONT_SCALE, "${(appConfig.fontScale * 100).fastRoundToInt()}%")
    }

    var webView by remember { mutableStateOf<WebView?>(null) }
    var loadSeq by remember { mutableIntStateOf(0) }
    var currentLoadId by remember { mutableStateOf("") }
    var readyLoadId by remember { mutableStateOf("") }
    var lastRenderedMarkdown by remember { mutableStateOf<String?>(null) }
    var clickedImageUrl by remember { mutableStateOf<String?>(null) }

    val wvClient = remember(context) {
        WVClient(
            context = context,
            onMainFrameFinished = {
                if (currentLoadId.isNotEmpty() && readyLoadId != currentLoadId) {
                    readyLoadId = currentLoadId
                }
            }
        )
    }

    val isPageReady = currentLoadId.isNotEmpty() && readyLoadId == currentLoadId

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(styles.backgroundColor)
                setLayerType(View.LAYER_TYPE_HARDWARE, null)
                clipToOutline = true
                isFocusable = isActive
                isFocusableInTouchMode = isActive
                importantForAccessibility = if (isActive) {
                    View.IMPORTANT_FOR_ACCESSIBILITY_YES
                } else {
                    View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                }
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                webViewClient = wvClient
                isVerticalScrollBarEnabled = true
                isHorizontalScrollBarEnabled = false
                settings.apply {
                    allowFileAccess = true
                    allowContentAccess = true
                    domStorageEnabled = true
                    javaScriptEnabled = true
                    loadsImagesAutomatically = true
                    builtInZoomControls = true
                    displayZoomControls = false
                    useWideViewPort = true
                    loadWithOverviewMode = false
                }
                addJavascriptInterface(
                    object {
                        @Suppress("unused")
                        @JavascriptInterface
                        fun onImageClick(urlStr: String) {
                            mainHandler.post {
                                clickedImageUrl = urlStr
                            }
                        }
                    },
                    "imageInterface"
                )
                addJavascriptInterface(
                    object {
                        @Suppress("unused")
                        @JavascriptInterface
                        fun onPageReady(loadId: String) {
                            mainHandler.post {
                                if (loadId.isNotEmpty() && loadId == currentLoadId) {
                                    readyLoadId = loadId
                                }
                            }
                        }
                    },
                    "markdownInterface"
                )
                webView = this
            }
        },
        update = { current ->
            current.setBackgroundColor(styles.backgroundColor)
            current.isFocusable = isActive
            current.isFocusableInTouchMode = isActive
            current.importantForAccessibility = if (isActive) {
                View.IMPORTANT_FOR_ACCESSIBILITY_YES
            } else {
                View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            }
            if (!isActive && current.hasFocus()) {
                current.clearFocus()
            }
            if (webView !== current) {
                webView = current
            }
        },
        onRelease = { current ->
            current.removeJavascriptInterface("imageInterface")
            current.removeJavascriptInterface("markdownInterface")
            current.stopLoading()
            current.loadUrl("about:blank")
            current.destroy()
            if (webView === current) {
                webView = null
            }
        }
    )

    // Bake rendered Markdown HTML directly into the initial document so WebView paints
    // immediately without waiting for an empty-shell -> onPageFinished -> evaluateJavascript round-trip.
    LaunchedEffect(webView, baseTemplate) {
        val currentWebView = webView ?: return@LaunchedEffect
        val initialMarkdown = textFieldState.text.toString()
        val initialBodyHtml = renderMarkdownBodyHtml(initialMarkdown)
        val nextLoadId = "md_${++loadSeq}"
        currentLoadId = nextLoadId
        readyLoadId = ""
        lastRenderedMarkdown = initialMarkdown

        val fullHtml = baseTemplate
            .replace(PLACEHOLDER_LOAD_ID, nextLoadId)
            .replace(Placeholders.CONTENT, initialBodyHtml)

        currentWebView.onResume()
        currentWebView.loadDataWithBaseURL(
            "https://${WebViewAssetLoader.DEFAULT_DOMAIN}/",
            fullHtml,
            "text/html",
            "UTF-8",
            null
        )
        currentWebView.postInvalidateOnAnimation()
    }

    // Push incremental updates whenever Markdown text changes while the viewer is active
    // (dual-pane live editing or switching back into Read Mode after edits).
    LaunchedEffect(webView, isPageReady, currentLoadId, isActive) {
        val currentWebView = webView ?: return@LaunchedEffect
        if (!isPageReady || !isActive) return@LaunchedEffect

        var isFirstEmission = true
        snapshotFlow { textFieldState.text.toString() }
            .collectLatest { markdownText ->
                if (markdownText == lastRenderedMarkdown) {
                    isFirstEmission = false
                    return@collectLatest
                }
                if (isFirstEmission) {
                    isFirstEmission = false
                } else {
                    delay(180L)
                }
                val bodyHtml = renderMarkdownBodyHtml(markdownText)
                val encodedHtmlJson = encodeMarkdownHtmlForJs(bodyHtml)
                val script = """
                    if (typeof updateMarkdownContent === 'function') {
                        updateMarkdownContent($encodedHtmlJson);
                    }
                """.trimIndent()
                currentWebView.evaluateJavascript(script, null)
                lastRenderedMarkdown = markdownText
                currentWebView.postInvalidateOnAnimation()
            }
    }

    LaunchedEffect(firstVisibleCharPositon, webView, isPageReady, isActive) {
        if (!isPageReady || !isActive || firstVisibleCharPositon <= 0) return@LaunchedEffect
        webView?.let {
            val script = firstVisibleCharPositon.createScrollToOffsetScript()
            it.evaluateJavascript(script, null)
        }
    }

    val activity = LocalActivity.current
    LaunchedEffect(printTrigger.value, webView, isPageReady) {
        if (!printTrigger.value || !isPageReady) return@LaunchedEffect
        webView?.let {
            createWebPrintJob(it, activity)
            printTrigger.value = false
        }
    }

    clickedImageUrl?.let {
        ImageViewerDialog(
            onDismissRequest = { clickedImageUrl = null },
            imageUrl = it,
        )
    }
}

private class WVClient(
    context: Context,
    private val onMainFrameFinished: () -> Unit
) : WebViewClient() {

    private val assetLoader = WebViewAssetLoader.Builder()
        .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
        .addPathHandler(
            "/files/",
            WebViewAssetLoader.InternalStoragePathHandler(context, File(context.filesDir, ""))
        )
        .build()

    private val customTabsIntent = CustomTabsIntent.Builder().setShowTitle(true).build()

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val url = request.url.toString()
        if (!url.startsWith("https://${WebViewAssetLoader.DEFAULT_DOMAIN}")) {
            customTabsIntent.launchUrl(view.context, request.url)
        }
        return true
    }

    override fun shouldInterceptRequest(
        view: WebView,
        request: WebResourceRequest
    ): WebResourceResponse? {
        return assetLoader.shouldInterceptRequest(request.url)
    }

    override fun onPageFinished(view: WebView, url: String?) {
        super.onPageFinished(view, url)
        if (!url.isNullOrBlank() && url != "about:blank") {
            onMainFrameFinished()
            view.postInvalidateOnAnimation()
        }
    }

    override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
        return true
    }
}

private fun createWebPrintJob(webView: WebView, activity: Activity?) {
    (activity?.getSystemService(Context.PRINT_SERVICE) as? PrintManager)?.let { printManager ->
        val printAdapter = webView.createPrintDocumentAdapter("markdown_export")
        val builder = PrintAttributes.Builder()
            // 一般为 1 英寸的边距
            .setMinMargins(PrintAttributes.Margins(1000, 1000, 1000, 1000))
            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
        printManager.print("Markdown PDF", printAdapter, builder.build())
    }
}
