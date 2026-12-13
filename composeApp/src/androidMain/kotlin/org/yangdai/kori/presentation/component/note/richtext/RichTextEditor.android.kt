package org.yangdai.kori.presentation.component.note.richtext

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.OpenableColumns
import android.view.HapticFeedbackConstants
import android.view.inputmethod.InputMethodManager
import android.webkit.MimeTypeMap
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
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
private data class RichEditorBootstrapPayload(
    val bootstrapId: String,
    val theme: RichEditorThemePayload,
    val initialHtml: String,
    val readOnly: Boolean,
    val toolbarConfigJson: String,
    val loading: Boolean
)

@Serializable
private data class RichEditorAttachmentPayload(
    val src: String,
    val name: String,
    val size: Long,
    val mime: String
)

@Serializable
private data class RichEditorJsCommandPayload(
    val type: String,
    val tool: String? = null,
    val level: Int? = null,
    val color: String? = null,
    val align: String? = null,
    val action: String? = null,
    val url: String? = null,
    val text: String? = null,
    val scale: Int? = null
)

private val bridgeJson = Json { encodeDefaults = true }

private fun encodeJsString(value: String): String =
    bridgeJson.encodeToString(value)
        .replace("\u2028", "\\u2028")
        .replace("\u2029", "\\u2029")

private fun buildThemePayload(
    styles: RichTextEditorStyles,
    appConfig: AppConfig
): RichEditorThemePayload {
    val customFontUrl = if (appConfig.customFontPath.isNotBlank()) {
        "$FILES_BASE_URL${appConfig.customFontPath.trimStart('/')}"
    } else {
        ""
    }
    return RichEditorThemePayload(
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
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
actual fun RichTextEditor(
    modifier: Modifier,
    noteId: String,
    textFieldState: TextFieldState,
    readOnly: Boolean,
    isLoaded: Boolean,
    toolbarConfigJson: String,
    onToolbarConfigChanged: (String) -> Unit,
    controller: RichTextEditorController,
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

    val latestContext by rememberUpdatedState(context)
    val latestNoteId by rememberUpdatedState(noteId)
    val latestTextFieldState by rememberUpdatedState(textFieldState)
    val latestReadOnly by rememberUpdatedState(readOnly)
    val latestIsLoaded by rememberUpdatedState(isLoaded)
    val latestToolbarConfigJson by rememberUpdatedState(toolbarConfigJson)
    val latestController by rememberUpdatedState(controller)
    val latestStyles by rememberUpdatedState(styles)
    val latestAppConfig by rememberUpdatedState(appConfig)
    val latestOnToolbarConfigChanged by rememberUpdatedState(onToolbarConfigChanged)
    val latestOnEditingStateChanged by rememberUpdatedState(onEditingStateChanged)

    var pooledEntry by remember { mutableStateOf<PooledRichTextWebView?>(null) }
    val webView = pooledEntry?.webView
    var isEditorReady by remember { mutableStateOf(false) }
    var isFirstPaintReady by remember { mutableStateOf(false) }
    val mountTimeMs = remember { SystemClock.uptimeMillis() }
    var hasStartedReveal by remember { mutableStateOf(false) }
    var clickedImageUrl by remember { mutableStateOf<String?>(null) }
    var lastSyncedHtml by remember { mutableStateOf<String?>(null) }
    var lastAppliedBgColor by remember { mutableStateOf<Int?>(null) }
    var lastAppliedThemeJson by remember { mutableStateOf<String?>(null) }
    var lastAppliedReadOnly by remember { mutableStateOf<Boolean?>(null) }
    var lastAppliedToolbarJson by remember { mutableStateOf("") }
    var activeBootstrapId by remember { mutableStateOf("") }
    var activeBootstrapJson by remember { mutableStateOf("") }
    var hasDispatchedNoteBootstrap by remember { mutableStateOf(false) }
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
                pooledEntry?.webView?.evaluateJavascript(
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
                pooledEntry?.webView?.evaluateJavascript(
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

    val bridgeCallbacks = remember(appContext) {
        object : RichEditorBridgeCallbacks {
            override fun onReady(loadedBootstrapId: String) {
                isEditorReady = true
                val wv = pooledEntry?.webView ?: return
                if (loadedBootstrapId != activeBootstrapId && activeBootstrapJson.isNotEmpty()) {
                    val encodedBootstrap = encodeJsString(activeBootstrapJson)
                    wv.evaluateJavascript(
                        "window.KoriEditor && window.KoriEditor.prepareForNote($encodedBootstrap);",
                        null
                    )
                }
            }

            override fun onFirstPaintReady() {
                isFirstPaintReady = true
                if (latestIsLoaded) {
                    val wv = pooledEntry?.webView ?: return
                    if (!hasStartedReveal) {
                        hasStartedReveal = true
                        val elapsedMs = SystemClock.uptimeMillis() - mountTimeMs
                        wv.animate().cancel()
                        if (elapsedMs <= 90L) {
                            wv.alpha = 1f
                        } else {
                            wv.animate().alpha(1f).setDuration(90L).start()
                        }
                    }
                }
            }

            override fun onContentChanged(html: String) {
                if (!latestIsLoaded) return
                lastSyncedHtml = html
                if (latestTextFieldState.text.toString() != html) {
                    latestTextFieldState.setTextAndPlaceCursorAtEnd(html)
                }
            }

            override fun onToolbarConfigChanged(configJson: String) {
                lastAppliedToolbarJson = configJson
                latestOnToolbarConfigChanged(configJson)
            }

            override fun onEditorStateChanged(stateJson: String) {
                latestController.updateStateFromJson(stateJson)
            }

            override fun onEditorContentTapped() {
                latestController.onContentTapped()
            }

            override fun onPickImage() {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }

            override fun onPickAttachment() {
                attachmentPickerLauncher.launch(arrayOf("*/*"))
            }

            override fun onImageClick(url: String) {
                clickedImageUrl = url
            }

            override fun onLinkClick(url: String) {
                openExternalLink(latestContext, url)
            }

            override fun onAttachmentOpen(src: String, name: String, mime: String) {
                openInternalAttachment(latestContext, appContext, src, name, mime)
            }

            override fun onAttachmentSaveAs(src: String, name: String, mime: String) {
                val resolved = resolveInternalFileFromUrl(appContext, src)
                if (resolved != null && resolved.exists()) {
                    pendingSaveAsFile = resolved
                    saveAttachmentAsLauncher.launch(name.ifBlank { resolved.name })
                } else {
                    Toast.makeText(appContext, "找不到附件文件", Toast.LENGTH_SHORT).show()
                }
            }

            override fun onEditingStateChanged(editing: Boolean) {
                latestController.isEditing = editing
                latestOnEditingStateChanged(editing)
            }

            override fun onOutlineChanged(outlineJson: String) {
                latestController.updateOutlineFromJson(outlineJson)
            }

            override fun onScrollMetricsChanged(metricsJson: String) {
                latestController.updateScrollMetricsFromJson(metricsJson)
            }

            override fun onHideKeyboard() {
                val wv = pooledEntry?.webView ?: return
                val imm = wv.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.hideSoftInputFromWindow(wv.windowToken, 0)
                if (wv.hasFocus()) {
                    wv.clearFocus()
                }
            }

            override fun onRequestKeyboard() {
                val wv = pooledEntry?.webView ?: return
                wv.requestFocus()
                val imm = wv.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showSoftInput(wv, InputMethodManager.SHOW_IMPLICIT)
            }

            override fun onHapticFeedback() {
                pooledEntry?.webView?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            }

            override fun onExternalLinkClick(url: String) {
                openExternalLink(latestContext, url)
            }

            override fun onRenderProcessCrash() {
                isFirstPaintReady = true
            }
        }
    }

    val isWebViewVisible = isLoaded && isFirstPaintReady

    Box(
        modifier = modifier.background(Color(styles.backgroundColorInt))
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val initialHtml = if (latestIsLoaded) latestTextFieldState.text.toString() else ""
                val themePayload = buildThemePayload(latestStyles, latestAppConfig)
                val themeJson = bridgeJson.encodeToString(themePayload)
                val bootstrapId = RichTextWebViewPool.nextBootstrapId()
                val bootstrapJson = bridgeJson.encodeToString(
                    RichEditorBootstrapPayload(
                        bootstrapId = bootstrapId,
                        theme = themePayload,
                        initialHtml = initialHtml,
                        readOnly = latestReadOnly,
                        toolbarConfigJson = latestToolbarConfigJson,
                        loading = !latestIsLoaded
                    )
                )

                activeBootstrapId = bootstrapId
                activeBootstrapJson = bootstrapJson
                lastAppliedBgColor = latestStyles.backgroundColorInt
                lastAppliedThemeJson = themeJson
                lastAppliedReadOnly = latestReadOnly
                if (latestToolbarConfigJson.isNotBlank()) {
                    lastAppliedToolbarJson = latestToolbarConfigJson
                }
                if (latestIsLoaded) {
                    lastSyncedHtml = initialHtml
                    hasDispatchedNoteBootstrap = true
                }

                val entry = RichTextWebViewPool.acquire(
                    uiContext = ctx,
                    backgroundColorInt = latestStyles.backgroundColorInt,
                    bootstrapJson = bootstrapJson,
                    callbacks = bridgeCallbacks
                )
                pooledEntry = entry

                if (entry.isPageReady) {
                    isEditorReady = true
                    val encodedBootstrap = encodeJsString(bootstrapJson)
                    entry.webView.evaluateJavascript(
                        "window.KoriEditor && window.KoriEditor.prepareForNote($encodedBootstrap);",
                        null
                    )
                }

                entry.webView
            },
            update = { wv ->
                if (lastAppliedBgColor != styles.backgroundColorInt) {
                    lastAppliedBgColor = styles.backgroundColorInt
                    wv.setBackgroundColor(styles.backgroundColorInt)
                }
                if (!isWebViewVisible) {
                    hasStartedReveal = false
                    if (wv.alpha != 0f) {
                        wv.animate().cancel()
                        wv.alpha = 0f
                    }
                } else if (!hasStartedReveal) {
                    hasStartedReveal = true
                    val elapsedMs = SystemClock.uptimeMillis() - mountTimeMs
                    wv.animate().cancel()
                    if (elapsedMs <= 90L) {
                        wv.alpha = 1f
                    } else {
                        wv.animate().alpha(1f).setDuration(90L).start()
                    }
                }
            }
        )
    }

    // Safety reveal fallback in case an unexpected WebView quirk delays onFirstPaintReady
    LaunchedEffect(webView, isLoaded, isFirstPaintReady) {
        if (webView != null && isLoaded && !isFirstPaintReady) {
            delay(1200L)
            if (!isFirstPaintReady) {
                isFirstPaintReady = true
            }
        }
    }

    // If mounted before isLoaded flipped true, dispatch note bootstrap once loaded
    LaunchedEffect(isLoaded, isEditorReady, pooledEntry) {
        val entry = pooledEntry ?: return@LaunchedEffect
        if (!isLoaded || hasDispatchedNoteBootstrap) return@LaunchedEffect
        val initialHtml = textFieldState.text.toString()
        val themePayload = buildThemePayload(styles, appConfig)
        val themeJson = bridgeJson.encodeToString(themePayload)
        val bootstrapId = RichTextWebViewPool.nextBootstrapId()
        val bootstrapJson = bridgeJson.encodeToString(
            RichEditorBootstrapPayload(
                bootstrapId = bootstrapId,
                theme = themePayload,
                initialHtml = initialHtml,
                readOnly = readOnly,
                toolbarConfigJson = toolbarConfigJson,
                loading = false
            )
        )
        activeBootstrapId = bootstrapId
        activeBootstrapJson = bootstrapJson
        lastAppliedThemeJson = themeJson
        lastAppliedReadOnly = readOnly
        if (toolbarConfigJson.isNotBlank()) {
            lastAppliedToolbarJson = toolbarConfigJson
        }
        lastSyncedHtml = initialHtml
        hasDispatchedNoteBootstrap = true
        entry.jsBridge.updateBootstrapJson(bootstrapJson)
        if (isEditorReady) {
            val encodedBootstrap = encodeJsString(bootstrapJson)
            entry.webView.evaluateJavascript(
                "window.KoriEditor && window.KoriEditor.prepareForNote($encodedBootstrap);",
                null
            )
        }
    }

    RichEditorInsetsBridge(
        webView = webView,
        isEditorReady = isEditorReady,
        controller = controller
    )

    DisposableEffect(controller, appContext, activity) {
        val sendJsCommand: (RichEditorJsCommandPayload, Boolean) -> Unit = { payload, ensureViewFocus ->
            val wv = pooledEntry?.webView
            if (wv != null && isEditorReady) {
                if (ensureViewFocus) {
                    latestController.isEditing = true
                    wv.requestFocus()
                }
                val encoded = encodeJsString(bridgeJson.encodeToString(payload))
                wv.evaluateJavascript(
                    "window.KoriEditor && window.KoriEditor.execCommand($encoded);",
                    null
                )
            }
        }
        controller.commandHandler = { command ->
            when (command) {
                is RichEditorCommand.ExecTool -> sendJsCommand(
                    RichEditorJsCommandPayload(type = "tool", tool = command.tool.id),
                    false
                )

                is RichEditorCommand.SetHeading -> sendJsCommand(
                    RichEditorJsCommandPayload(type = "heading", level = command.level),
                    false
                )

                is RichEditorCommand.SetTextColor -> sendJsCommand(
                    RichEditorJsCommandPayload(type = "textColor", color = command.cssColor),
                    false
                )

                is RichEditorCommand.SetHighlightColor -> sendJsCommand(
                    RichEditorJsCommandPayload(type = "highlight", color = command.cssColor),
                    false
                )

                is RichEditorCommand.SetAlign -> sendJsCommand(
                    RichEditorJsCommandPayload(type = "align", align = command.align),
                    false
                )

                is RichEditorCommand.ApplyLink -> sendJsCommand(
                    RichEditorJsCommandPayload(
                        type = "link",
                        action = "apply",
                        url = command.url,
                        text = command.text
                    ),
                    true
                )

                RichEditorCommand.UnsetLink -> sendJsCommand(
                    RichEditorJsCommandPayload(type = "link", action = "unset"),
                    true
                )

                is RichEditorCommand.SetImageScale -> sendJsCommand(
                    RichEditorJsCommandPayload(type = "imageScale", scale = command.scale),
                    false
                )

                RichEditorCommand.DeleteSelection -> sendJsCommand(
                    RichEditorJsCommandPayload(type = "deleteSelection"),
                    false
                )

                is RichEditorCommand.TableAction -> sendJsCommand(
                    RichEditorJsCommandPayload(type = "table", action = command.action),
                    false
                )

                RichEditorCommand.PickImage -> {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }

                RichEditorCommand.PickAttachment -> {
                    attachmentPickerLauncher.launch(arrayOf("*/*"))
                }

                is RichEditorCommand.OpenImageViewer -> {
                    clickedImageUrl = command.url
                }

                is RichEditorCommand.OpenLink -> {
                    openExternalLink(latestContext, command.url)
                }

                is RichEditorCommand.OpenAttachment -> {
                    openInternalAttachment(
                        latestContext,
                        appContext,
                        command.src,
                        command.name,
                        command.mime
                    )
                }

                is RichEditorCommand.SaveAttachmentAs -> {
                    val resolved = resolveInternalFileFromUrl(appContext, command.src)
                    if (resolved != null && resolved.exists()) {
                        pendingSaveAsFile = resolved
                        saveAttachmentAsLauncher.launch(command.name.ifBlank { resolved.name })
                    } else {
                        Toast.makeText(appContext, "找不到附件文件", Toast.LENGTH_SHORT).show()
                    }
                }

                RichEditorCommand.FocusEditor -> {
                    pooledEntry?.webView?.let { wv ->
                        if (isEditorReady && !latestReadOnly) {
                            latestController.isEditing = true
                            wv.requestFocus()
                            wv.evaluateJavascript(
                                "window.KoriEditor && window.KoriEditor.focusEditor();",
                                null
                            )
                        }
                    }
                }

                RichEditorCommand.BlurEditor -> {
                    pooledEntry?.webView?.let { wv ->
                        if (isEditorReady) {
                            wv.evaluateJavascript(
                                "window.KoriEditor && window.KoriEditor.blurEditor();",
                                null
                            )
                        }
                        wv.clearFocus()
                        val imm = wv.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                        imm?.hideSoftInputFromWindow(wv.windowToken, 0)
                    }
                }

                RichEditorCommand.ScrollToTop -> {
                    if (isEditorReady) {
                        pooledEntry?.webView?.evaluateJavascript(
                            "window.KoriEditor && window.KoriEditor.scrollToTop();",
                            null
                        )
                    }
                }

                is RichEditorCommand.ScrollToHeading -> {
                    if (isEditorReady) {
                        pooledEntry?.webView?.evaluateJavascript(
                            "window.KoriEditor && window.KoriEditor.scrollToHeading(${command.index});",
                            null
                        )
                    }
                }

                is RichEditorCommand.ScrollToFraction -> {
                    if (isEditorReady) {
                        val clamped = command.fraction.coerceIn(0f, 1f)
                        pooledEntry?.webView?.evaluateJavascript(
                            "window.KoriEditor && window.KoriEditor.scrollToFraction($clamped);",
                            null
                        )
                    }
                }

                RichEditorCommand.PrintPdf -> {
                    pooledEntry?.webView?.let { createRichTextPrintJob(it, activity) }
                }
            }
        }
        onDispose {
            controller.commandHandler = null
            controller.resetSessionState()
        }
    }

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
            pooledEntry?.let { entry ->
                RichTextWebViewPool.release(entry)
            }
            pooledEntry = null
            isEditorReady = false
            isFirstPaintReady = false
        }
    }

    // Sync subsequent theme, fontScale, fontFamily, and custom local font URL changes
    LaunchedEffect(isEditorReady, styles, appConfig, webView) {
        val wv = webView ?: return@LaunchedEffect
        if (!isEditorReady) return@LaunchedEffect
        val themeJson = bridgeJson.encodeToString(buildThemePayload(styles, appConfig))
        if (themeJson == lastAppliedThemeJson) return@LaunchedEffect
        lastAppliedThemeJson = themeJson
        wv.evaluateJavascript("window.KoriEditor && window.KoriEditor.setTheme($themeJson);", null)
    }

    // Sync subsequent read-only mode toggles
    LaunchedEffect(isEditorReady, readOnly, webView) {
        val wv = webView ?: return@LaunchedEffect
        if (!isEditorReady) return@LaunchedEffect
        if (readOnly == lastAppliedReadOnly) return@LaunchedEffect
        lastAppliedReadOnly = readOnly
        wv.evaluateJavascript("window.KoriEditor && window.KoriEditor.setReadOnly($readOnly);", null)
    }

    // Sync persisted toolbar configuration changes from DataStore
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

    // Sync external content updates (e.g. snapshot restore) into WebView
    LaunchedEffect(isEditorReady, isLoaded, webView) {
        val wv = webView ?: return@LaunchedEffect
        if (!isEditorReady || !isLoaded) return@LaunchedEffect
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
    LaunchedEffect(focusTrigger.value, isEditorReady, isFirstPaintReady, webView) {
        if (!focusTrigger.value || !isEditorReady || !isFirstPaintReady) return@LaunchedEffect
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
    isEditorReady: Boolean,
    controller: RichTextEditorController
) {
    val density = LocalDensity.current
    val imeInsets = WindowInsets.ime
    val navBarInsets = WindowInsets.navigationBars

    LaunchedEffect(webView, isEditorReady, density, controller) {
        val wv = webView ?: return@LaunchedEffect
        if (!isEditorReady) return@LaunchedEffect
        var lastBottomPx = -1
        var lastNavPx = -1
        var hasDispatchedInitial = false
        snapshotFlow {
            val imePx = imeInsets.getBottom(density)
            val navPx = navBarInsets.getBottom(density)
            val barPx = controller.bottomBarOcclusionPx
            Pair(maxOf(barPx, imePx, navPx), navPx)
        }.collectLatest { (bottomPx, navPx) ->
            if (bottomPx == lastBottomPx && navPx == lastNavPx) return@collectLatest
            // Wait briefly for IME / panel animations to settle so WebView isn't
            // interrupted during 60/120fps native toolbar motion.
            if (hasDispatchedInitial) {
                delay(70L)
            }
            hasDispatchedInitial = true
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
