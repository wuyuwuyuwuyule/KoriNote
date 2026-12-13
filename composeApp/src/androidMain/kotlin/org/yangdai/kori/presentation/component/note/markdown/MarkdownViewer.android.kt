package org.yangdai.kori.presentation.component.note.markdown

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.print.PrintAttributes
import android.print.PrintManager
import android.view.ViewGroup
import android.webkit.JavascriptInterface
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.webkit.WebViewAssetLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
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

@SuppressLint("SetJavaScriptEnabled")
@Composable
actual fun MarkdownViewer(
    modifier: Modifier,
    textFieldState: TextFieldState,
    firstVisibleCharPositon: Int,
    isSheetVisible: Boolean,
    printTrigger: MutableState<Boolean>,
    styles: MarkdownStyles,
    appConfig: AppConfig
) {
    val context = LocalContext.current
    val template = remember(styles, appConfig) {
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
    val wvClient = remember(context) { WVClient(context) }
    val isPageLoaded by wvClient.pageLoaded.collectAsStateWithLifecycle()
    var clickedImageUrl by remember { mutableStateOf<String?>(null) }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(styles.backgroundColor)
                clipToOutline = true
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
                            clickedImageUrl = urlStr
                        }
                    },
                    "imageInterface"
                )
                webView = this
            }
        },
        update = { current ->
            current.setBackgroundColor(styles.backgroundColor)
            if (webView !== current) {
                webView = current
            }
        },
        onRelease = { current ->
            current.stopLoading()
            current.destroy()
            if (webView === current) {
                webView = null
            }
        }
    )

    LaunchedEffect(webView, template) {
        val currentWebView = webView ?: return@LaunchedEffect
        wvClient.resetLoaded()
        currentWebView.loadDataWithBaseURL(
            "https://${WebViewAssetLoader.DEFAULT_DOMAIN}/",
            template,
            "text/html",
            "UTF-8",
            null
        )
    }

    LaunchedEffect(webView, isPageLoaded, template) {
        val currentWebView = webView ?: return@LaunchedEffect
        if (!isPageLoaded) return@LaunchedEffect

        var isFirstEmission = true
        snapshotFlow { textFieldState.text.toString() }
            .collectLatest { markdownText ->
                if (isFirstEmission) {
                    isFirstEmission = false
                } else {
                    delay(200L)
                }
                val encodedHtmlJson = withContext(Dispatchers.Default) {
                    val html = runCatching {
                        processMarkdown(markdownText)
                    }.getOrElse {
                        escapeHtmlFallback(markdownText)
                    }
                    encodeMarkdownHtmlForJs(html)
                }
                val script = """
                    if (typeof updateMarkdownContent === 'function') {
                        updateMarkdownContent($encodedHtmlJson);
                    } else {
                        console.error('updateMarkdownContent function not found');
                    }
                """.trimIndent()
                currentWebView.evaluateJavascript(script, null)
            }
    }

    LaunchedEffect(firstVisibleCharPositon, webView, isPageLoaded) {
        if (!isPageLoaded) return@LaunchedEffect
        webView?.let {
            val script = firstVisibleCharPositon.createScrollToOffsetScript()
            it.evaluateJavascript(script, null)
        }
    }

    val activity = LocalActivity.current
    LaunchedEffect(printTrigger.value, webView, isPageLoaded) {
        if (!printTrigger.value || !isPageLoaded) return@LaunchedEffect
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

private class WVClient(context: Context) : WebViewClient() {

    private val _pageLoaded = MutableStateFlow(false)
    val pageLoaded = _pageLoaded.asStateFlow()

    fun resetLoaded() {
        _pageLoaded.value = false
    }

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

    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
        super.onPageStarted(view, url, favicon)
        _pageLoaded.value = false
    }

    override fun onPageFinished(view: WebView, url: String) {
        super.onPageFinished(view, url)
        _pageLoaded.value = true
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