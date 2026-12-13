package org.yangdai.kori.presentation.component.note.richtext

import android.annotation.SuppressLint
import android.content.Context
import android.content.MutableContextWrapper
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebViewAssetLoader
import java.io.File
import java.util.concurrent.atomic.AtomicLong

internal const val RICH_EDITOR_ENTRY_URL =
    "https://${WebViewAssetLoader.DEFAULT_DOMAIN}/assets/rich-editor/index.html"

internal const val FILES_BASE_URL =
    "https://${WebViewAssetLoader.DEFAULT_DOMAIN}/files/"

internal const val WARMUP_BOOTSTRAP_ID = "warmup"

private const val WARMUP_BOOTSTRAP_JSON =
    """{"bootstrapId":"$WARMUP_BOOTSTRAP_ID","loading":true,"initialHtml":"","readOnly":false}"""

internal interface RichEditorBridgeCallbacks {
    fun onReady(loadedBootstrapId: String)
    fun onFirstPaintReady()
    fun onContentChanged(html: String)
    fun onToolbarConfigChanged(configJson: String)
    fun onEditorStateChanged(stateJson: String)
    fun onEditorContentTapped()
    fun onPickImage()
    fun onPickAttachment()
    fun onImageClick(url: String)
    fun onLinkClick(url: String)
    fun onAttachmentOpen(src: String, name: String, mime: String)
    fun onAttachmentSaveAs(src: String, name: String, mime: String)
    fun onEditingStateChanged(editing: Boolean)
    fun onOutlineChanged(outlineJson: String)
    fun onScrollMetricsChanged(metricsJson: String)
    fun onHideKeyboard()
    fun onRequestKeyboard()
    fun onHapticFeedback()
    fun onExternalLinkClick(url: String)
    fun onRenderProcessCrash()
}

internal class DelegatingRichEditorJsBridge(
    private val mainHandler: Handler,
    private val onPageReadyInternal: () -> Unit
) {
    private val sessionCounter = AtomicLong(0L)

    @Volatile
    private var activeSessionId: Long = 0L

    @Volatile
    private var currentBootstrapJson: String = WARMUP_BOOTSTRAP_JSON

    private var host: RichEditorBridgeCallbacks? = null

    fun attachHost(bootstrapJson: String, callbacks: RichEditorBridgeCallbacks) {
        currentBootstrapJson = bootstrapJson
        activeSessionId = sessionCounter.incrementAndGet()
        host = callbacks
    }

    fun updateBootstrapJson(bootstrapJson: String) {
        currentBootstrapJson = bootstrapJson
    }

    fun detachHost() {
        activeSessionId = sessionCounter.incrementAndGet()
        host = null
        currentBootstrapJson = WARMUP_BOOTSTRAP_JSON
    }

    @Suppress("unused")
    @JavascriptInterface
    fun getInitialBootstrapJson(): String = currentBootstrapJson

    @Suppress("unused")
    @JavascriptInterface
    fun onReady(bootstrapId: String?) {
        val capturedSession = activeSessionId
        val normalizedId = bootstrapId?.takeUnless { it == "undefined" || it == "null" }.orEmpty()
        mainHandler.post {
            onPageReadyInternal()
            if (activeSessionId == capturedSession) {
                host?.onReady(normalizedId)
            }
        }
    }

    @Suppress("unused")
    @JavascriptInterface
    fun onFirstPaintReady() {
        val capturedSession = activeSessionId
        mainHandler.post {
            if (activeSessionId == capturedSession) {
                host?.onFirstPaintReady()
            }
        }
    }

    @Suppress("unused")
    @JavascriptInterface
    fun onContentChanged(html: String) {
        val capturedSession = activeSessionId
        mainHandler.post {
            if (activeSessionId == capturedSession) {
                host?.onContentChanged(html)
            }
        }
    }

    @Suppress("unused")
    @JavascriptInterface
    fun onToolbarConfigChanged(configJson: String) {
        val capturedSession = activeSessionId
        mainHandler.post {
            if (activeSessionId == capturedSession) {
                host?.onToolbarConfigChanged(configJson)
            }
        }
    }

    @Suppress("unused")
    @JavascriptInterface
    fun onEditorStateChanged(stateJson: String) {
        val capturedSession = activeSessionId
        mainHandler.post {
            if (activeSessionId == capturedSession) {
                host?.onEditorStateChanged(stateJson)
            }
        }
    }

    @Suppress("unused")
    @JavascriptInterface
    fun onEditorContentTapped() {
        val capturedSession = activeSessionId
        mainHandler.post {
            if (activeSessionId == capturedSession) {
                host?.onEditorContentTapped()
            }
        }
    }

    @Suppress("unused")
    @JavascriptInterface
    fun onPickImage() {
        val capturedSession = activeSessionId
        mainHandler.post {
            if (activeSessionId == capturedSession) {
                host?.onPickImage()
            }
        }
    }

    @Suppress("unused")
    @JavascriptInterface
    fun onPickAttachment() {
        val capturedSession = activeSessionId
        mainHandler.post {
            if (activeSessionId == capturedSession) {
                host?.onPickAttachment()
            }
        }
    }

    @Suppress("unused")
    @JavascriptInterface
    fun onImageClick(url: String) {
        val capturedSession = activeSessionId
        mainHandler.post {
            if (activeSessionId == capturedSession) {
                host?.onImageClick(url)
            }
        }
    }

    @Suppress("unused")
    @JavascriptInterface
    fun onLinkClick(url: String) {
        val capturedSession = activeSessionId
        mainHandler.post {
            if (activeSessionId == capturedSession) {
                host?.onLinkClick(url)
            }
        }
    }

    @Suppress("unused")
    @JavascriptInterface
    fun onAttachmentOpen(src: String, name: String, mime: String) {
        val capturedSession = activeSessionId
        mainHandler.post {
            if (activeSessionId == capturedSession) {
                host?.onAttachmentOpen(src, name, mime)
            }
        }
    }

    @Suppress("unused")
    @JavascriptInterface
    fun onAttachmentSaveAs(src: String, name: String, mime: String) {
        val capturedSession = activeSessionId
        mainHandler.post {
            if (activeSessionId == capturedSession) {
                host?.onAttachmentSaveAs(src, name, mime)
            }
        }
    }

    @Suppress("unused")
    @JavascriptInterface
    fun onEditingStateChanged(editing: Boolean) {
        val capturedSession = activeSessionId
        mainHandler.post {
            if (activeSessionId == capturedSession) {
                host?.onEditingStateChanged(editing)
            }
        }
    }

    @Suppress("unused")
    @JavascriptInterface
    fun onOutlineChanged(outlineJson: String) {
        val capturedSession = activeSessionId
        mainHandler.post {
            if (activeSessionId == capturedSession) {
                host?.onOutlineChanged(outlineJson)
            }
        }
    }

    @Suppress("unused")
    @JavascriptInterface
    fun onScrollMetricsChanged(metricsJson: String) {
        val capturedSession = activeSessionId
        mainHandler.post {
            if (activeSessionId == capturedSession) {
                host?.onScrollMetricsChanged(metricsJson)
            }
        }
    }

    @Suppress("unused")
    @JavascriptInterface
    fun onHideKeyboard() {
        val capturedSession = activeSessionId
        mainHandler.post {
            if (activeSessionId == capturedSession) {
                host?.onHideKeyboard()
            }
        }
    }

    @Suppress("unused")
    @JavascriptInterface
    fun onRequestKeyboard() {
        val capturedSession = activeSessionId
        mainHandler.post {
            if (activeSessionId == capturedSession) {
                host?.onRequestKeyboard()
            }
        }
    }

    @Suppress("unused")
    @JavascriptInterface
    fun onHapticFeedback() {
        val capturedSession = activeSessionId
        mainHandler.post {
            if (activeSessionId == capturedSession) {
                host?.onHapticFeedback()
            }
        }
    }
}

internal class DelegatingRichEditorWebViewClient(
    appContext: Context
) : WebViewClient() {

    private val assetLoader = WebViewAssetLoader.Builder()
        .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(appContext))
        .addPathHandler(
            "/files/",
            WebViewAssetLoader.InternalStoragePathHandler(appContext, File(appContext.filesDir, ""))
        )
        .build()

    var onExternalLinkClick: ((String) -> Unit)? = null
    var onFatalError: (() -> Unit)? = null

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
        onExternalLinkClick?.invoke(url)
        return true
    }

    override fun onReceivedError(
        view: WebView?,
        request: WebResourceRequest?,
        error: WebResourceError?
    ) {
        super.onReceivedError(view, request, error)
        if (request?.isForMainFrame == true) {
            onFatalError?.invoke()
        }
    }

    override fun onRenderProcessGone(
        view: WebView?,
        detail: RenderProcessGoneDetail?
    ): Boolean {
        onFatalError?.invoke()
        return true
    }
}

internal class PooledRichTextWebView(
    val webView: WebView,
    val contextWrapper: MutableContextWrapper,
    val jsBridge: DelegatingRichEditorJsBridge,
    val webViewClient: DelegatingRichEditorWebViewClient
) {
    var isPageReady: Boolean = false
    var hasError: Boolean = false
    var isDestroyed: Boolean = false
}

object RichTextWebViewPool {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val bootstrapSeq = AtomicLong(0L)

    private var idleEntry: PooledRichTextWebView? = null
    private var activeCount: Int = 0
    private var appContextRef: Context? = null

    internal fun nextBootstrapId(): String = "b${bootstrapSeq.incrementAndGet()}"

    fun warmUp(context: Context) {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        val runWarmup: () -> Unit = {
            if (idleEntry == null && activeCount == 0) {
                runCatching {
                    idleEntry = createEntry(
                        appContext = appCtx,
                        uiContext = appCtx,
                        backgroundColorInt = Color.TRANSPARENT,
                        bootstrapJson = WARMUP_BOOTSTRAP_JSON,
                        callbacks = null
                    )
                }
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runWarmup()
        } else {
            mainHandler.post(runWarmup)
        }
    }

    internal fun acquire(
        uiContext: Context,
        backgroundColorInt: Int,
        bootstrapJson: String,
        callbacks: RichEditorBridgeCallbacks
    ): PooledRichTextWebView {
        val appCtx = uiContext.applicationContext
        appContextRef = appCtx

        val existing = idleEntry
        if (existing != null) {
            idleEntry = null
            if (!existing.hasError && !existing.isDestroyed) {
                (existing.webView.parent as? ViewGroup)?.removeView(existing.webView)
                existing.contextWrapper.baseContext = uiContext
                existing.webView.alpha = 0f
                existing.webView.setBackgroundColor(backgroundColorInt)
                existing.webView.scrollTo(0, 0)
                existing.webViewClient.onExternalLinkClick = { callbacks.onExternalLinkClick(it) }
                existing.webViewClient.onFatalError = {
                    existing.hasError = true
                    callbacks.onRenderProcessCrash()
                }
                existing.jsBridge.attachHost(bootstrapJson, callbacks)
                activeCount++
                return existing
            } else {
                destroyEntry(existing)
            }
        }

        val fresh = createEntry(
            appContext = appCtx,
            uiContext = uiContext,
            backgroundColorInt = backgroundColorInt,
            bootstrapJson = bootstrapJson,
            callbacks = callbacks
        )
        activeCount++
        return fresh
    }

    internal fun release(entry: PooledRichTextWebView) {
        activeCount = (activeCount - 1).coerceAtLeast(0)
        (entry.webView.parent as? ViewGroup)?.removeView(entry.webView)
        val appCtx = appContextRef ?: entry.contextWrapper.applicationContext
        entry.contextWrapper.baseContext = appCtx
        entry.jsBridge.detachHost()
        entry.webViewClient.onExternalLinkClick = null
        entry.webViewClient.onFatalError = {
            entry.hasError = true
            if (idleEntry === entry) {
                idleEntry = null
                destroyEntry(entry)
            }
        }

        if (entry.hasError || entry.isDestroyed || idleEntry != null) {
            destroyEntry(entry)
            return
        }

        entry.webView.clearFocus()
        entry.webView.alpha = 0f
        entry.webView.scrollTo(0, 0)
        entry.webView.setBackgroundColor(Color.TRANSPARENT)
        if (entry.isPageReady) {
            runCatching {
                entry.webView.evaluateJavascript(
                    "window.KoriEditor && window.KoriEditor.resetForPool && window.KoriEditor.resetForPool();",
                    null
                )
            }
        }
        idleEntry = entry
    }

    fun clearIdlePool() {
        val clearAction: () -> Unit = {
            idleEntry?.let { entry ->
                idleEntry = null
                destroyEntry(entry)
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            clearAction()
        } else {
            mainHandler.post(clearAction)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createEntry(
        appContext: Context,
        uiContext: Context,
        backgroundColorInt: Int,
        bootstrapJson: String,
        callbacks: RichEditorBridgeCallbacks?
    ): PooledRichTextWebView {
        val contextWrapper = MutableContextWrapper(uiContext)
        lateinit var entry: PooledRichTextWebView

        val jsBridge = DelegatingRichEditorJsBridge(
            mainHandler = mainHandler,
            onPageReadyInternal = {
                entry.isPageReady = true
                if (idleEntry === entry && !entry.isDestroyed) {
                    runCatching {
                        entry.webView.evaluateJavascript(
                            "window.KoriEditor && window.KoriEditor.resetForPool && window.KoriEditor.resetForPool();",
                            null
                        )
                    }
                }
            }
        )
        if (callbacks != null) {
            jsBridge.attachHost(bootstrapJson, callbacks)
        } else {
            jsBridge.updateBootstrapJson(bootstrapJson)
        }

        val webViewClient = DelegatingRichEditorWebViewClient(appContext).apply {
            if (callbacks != null) {
                onExternalLinkClick = { callbacks.onExternalLinkClick(it) }
                onFatalError = {
                    entry.hasError = true
                    callbacks.onRenderProcessCrash()
                }
            } else {
                onFatalError = {
                    entry.hasError = true
                    if (idleEntry === entry) {
                        idleEntry = null
                        destroyEntry(entry)
                    }
                }
            }
        }

        val webView = WebView(contextWrapper).apply {
            alpha = 0f
            setBackgroundColor(backgroundColorInt)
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
        }

        entry = PooledRichTextWebView(
            webView = webView,
            contextWrapper = contextWrapper,
            jsBridge = jsBridge,
            webViewClient = webViewClient
        )

        webView.loadUrl(RICH_EDITOR_ENTRY_URL)
        return entry
    }

    private fun destroyEntry(entry: PooledRichTextWebView) {
        if (entry.isDestroyed) return
        entry.isDestroyed = true
        entry.isPageReady = false
        runCatching {
            (entry.webView.parent as? ViewGroup)?.removeView(entry.webView)
            entry.jsBridge.detachHost()
            entry.webViewClient.onExternalLinkClick = null
            entry.webViewClient.onFatalError = null
            entry.webView.removeJavascriptInterface("AndroidBridge")
            entry.webView.stopLoading()
            entry.webView.loadUrl("about:blank")
            entry.webView.clearHistory()
            entry.webView.destroy()
        }
    }
}
