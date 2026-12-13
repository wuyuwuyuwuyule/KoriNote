package org.yangdai.kori.presentation.navigation

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as colorLerp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.net.toUri
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.dialog
import androidx.navigation.navDeepLink
import androidx.navigation.toRoute
import kfile.PlatformFile
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.pinned
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import org.yangdai.kori.presentation.screen.file.FileScreen
import org.yangdai.kori.presentation.screen.folders.FoldersScreen
import org.yangdai.kori.presentation.screen.main.MainScreen
import org.yangdai.kori.presentation.screen.main.MainViewModel
import org.yangdai.kori.presentation.screen.note.NoteScreen
import org.yangdai.kori.presentation.screen.settings.AppMotionStyle
import org.yangdai.kori.presentation.screen.settings.SettingsScreen
import org.yangdai.kori.presentation.screen.template.TemplateScreen
import org.yangdai.kori.presentation.theme.LocalAppConfig
import org.yangdai.kori.presentation.theme.scaledMotionDuration
import org.yangdai.kori.presentation.util.Constants
import org.yangdai.kori.presentation.util.parseSharedContent
import kotlin.math.roundToInt

private val CardContainerEnterEasing = CubicBezierEasing(0.18f, 0.90f, 0.22f, 1.0f)
private val CardContainerExitEasing = CubicBezierEasing(0.24f, 0.84f, 0.24f, 1.0f)
private val CardContainerPredictiveExitEasing = CubicBezierEasing(0.32f, 0.52f, 0.25f, 1.0f)
private val CardPreviewPinGold = Color(0xFFF5A623)

private fun NavBackStackEntry.noteRouteOrNull(): Screen.Note? =
    runCatching { toRoute<Screen.Note>() }.getOrNull()

private class AnimatedRoundRectShape(
    private val left: Float,
    private val top: Float,
    private val right: Float,
    private val bottom: Float,
    private val cornerRadiusPx: Float
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val safeLeft = left.coerceIn(0f, size.width)
        val safeRight = right.coerceIn(safeLeft, size.width)
        val safeTop = top.coerceIn(0f, size.height)
        val safeBottom = bottom.coerceIn(safeTop, size.height)
        val radius = cornerRadiusPx.coerceAtLeast(0f)
        return Outline.Rounded(
            RoundRect(
                left = safeLeft,
                top = safeTop,
                right = safeRight,
                bottom = safeBottom,
                cornerRadius = CornerRadius(radius, radius)
            )
        )
    }
}

@Composable
private fun CardTransitionPreviewOverlay(
    snapshot: CardTransitionSnapshot,
    leftPx: Float,
    topPx: Float,
    widthPx: Float,
    alpha: Float
) {
    val density = LocalDensity.current
    val widthDp = with(density) { widthPx.toDp() }
    Column(
        modifier = Modifier
            .offset { IntOffset(leftPx.roundToInt(), topPx.roundToInt()) }
            .width(widthDp)
            .graphicsLayer { this.alpha = alpha }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = snapshot.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = snapshot.titleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (snapshot.showPreview && snapshot.preview.isNotBlank()) {
            Text(
                text = snapshot.preview,
                style = MaterialTheme.typography.bodyMedium,
                color = snapshot.previewColor,
                maxLines = snapshot.maxPreviewLines,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            modifier = Modifier.padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val dotColor = snapshot.metaColor.copy(alpha = 0.65f)
            if (snapshot.isPinned) {
                Icon(
                    imageVector = Icons.Default.PushPin,
                    contentDescription = null,
                    tint = CardPreviewPinGold,
                    modifier = Modifier.size(12.dp).rotate(42f)
                )
                Text(
                    text = stringResource(Res.string.pinned),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = CardPreviewPinGold,
                    maxLines = 1
                )
                Text(
                    text = "·",
                    style = MaterialTheme.typography.labelSmall,
                    color = dotColor
                )
            }
            if (snapshot.timeLabel.isNotEmpty()) {
                Text(
                    text = snapshot.timeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = snapshot.metaColor,
                    maxLines = 1
                )
            }
            if (snapshot.specialTypeLabel != null) {
                if (snapshot.timeLabel.isNotEmpty()) {
                    Text(
                        text = "·",
                        style = MaterialTheme.typography.labelSmall,
                        color = dotColor
                    )
                }
                Text(
                    text = snapshot.specialTypeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = snapshot.metaColor,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun AnimatedContentScope.CardExpandSurfaceDecorator(
    enabled: Boolean,
    noteId: String?,
    motionSpeed: Float,
    predictiveBackEnabled: Boolean,
    cardTransitionRegistry: CardTransitionRegistry,
    content: @Composable () -> Unit
) {
    var activeOrigin by remember(noteId) {
        mutableStateOf(
            if (enabled) cardTransitionRegistry.resolveForNoteEnter(noteId) else null
        )
    }

    val isExiting = transition.targetState == EnterExitState.PostExit
    var refreshedForExit by remember(noteId) { mutableStateOf(false) }
    if (enabled && isExiting && !refreshedForExit) {
        refreshedForExit = true
        cardTransitionRegistry.resolveForNoteExit(noteId)?.let { exitOrigin ->
            activeOrigin = exitOrigin
        }
    } else if (!isExiting && refreshedForExit) {
        refreshedForExit = false
    }

    val dur = scaledMotionDuration(AppMotionStyle.CARD_EXPAND.transitionDurationMillis, motionSpeed)
    val progress by transition.animateFloat(
        transitionSpec = {
            if (targetState == EnterExitState.Visible) {
                tween(durationMillis = dur, easing = CardContainerEnterEasing)
            } else {
                val exitEasing = if (predictiveBackEnabled) {
                    CardContainerPredictiveExitEasing
                } else {
                    CardContainerExitEasing
                }
                tween(durationMillis = dur, easing = exitEasing)
            }
        },
        label = "cardContainerProgress"
    ) { state ->
        when (state) {
            EnterExitState.Visible -> 1f
            EnterExitState.PreEnter, EnterExitState.PostExit -> 0f
        }
    }

    var rootOffset by remember { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    val density = LocalDensity.current
    val isDark = LocalAppConfig.current.darkMode
    val noteSurfaceColor = MaterialTheme.colorScheme.surface
    val darkCardBorderColor = MaterialTheme.colorScheme.outlineVariant
    val isSettledVisible =
        transition.currentState == EnterExitState.Visible &&
            transition.targetState == EnterExitState.Visible

    val origin = if (enabled) activeOrigin else null
    val p = progress.coerceIn(0f, 1f)
    val shouldRenderTransition = enabled && origin != null && (!isSettledVisible || p < 0.999f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                rootOffset = coords.positionInRoot()
                if (coords.size.width > 0 && coords.size.height > 0) {
                    containerSize = coords.size
                }
            }
    ) {
        // Layer 1: Smooth dim scrim behind the expanding/shrinking opaque card
        if (shouldRenderTransition) {
            val maxScrimAlpha = if (isDark) 0.42f else 0.16f
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = (maxScrimAlpha * p).coerceIn(0f, maxScrimAlpha)))
            )
        }

        val fullW = containerSize.width.takeIf { it > 0 }?.toFloat()
            ?: cardTransitionRegistry.rootWidthPx.takeIf { it > 1f }
            ?: 1080f
        val fullH = containerSize.height.takeIf { it > 0 }?.toFloat()
            ?: cardTransitionRegistry.rootHeightPx.takeIf { it > 1f }
            ?: 2400f

        val clampedStartRect = if (origin != null) {
            val localRect = origin.boundsInRoot.translate(-rootOffset.x, -rootOffset.y)
            val minW = 24f.coerceAtMost(fullW)
            val minH = 24f.coerceAtMost(fullH)
            val startL = localRect.left.coerceIn(0f, (fullW - minW).coerceAtLeast(0f))
            val startR = localRect.right.coerceIn(startL + minW, fullW)
            val startT = localRect.top.coerceIn(0f, (fullH - minH).coerceAtLeast(0f))
            val startB = localRect.bottom.coerceIn(startT + minH, fullH)
            Rect(startL, startT, startR, startB)
        } else {
            Rect(0f, 0f, fullW, fullH)
        }

        val curLeft = lerp(clampedStartRect.left, 0f, p)
        val curTop = lerp(clampedStartRect.top, 0f, p)
        val curRight = lerp(clampedStartRect.right, fullW, p)
        val curBottom = lerp(clampedStartRect.bottom, fullH, p)
        val startCornerPx = with(density) { (origin?.cornerRadiusDp ?: 16f).dp.toPx() }
        val curCornerPx = lerp(startCornerPx, 0f, p)
        val curElevationPx = with(density) { lerp(8f, 0f, p).dp.toPx() }

        val noteContentAlpha = if (!shouldRenderTransition) {
            1f
        } else if (isExiting) {
            ((p - 0.22f) / 0.50f).coerceIn(0f, 1f)
        } else {
            ((p - 0.10f) / 0.40f).coerceIn(0f, 1f)
        }

        val snapshot = origin?.snapshot
        val cardPreviewAlpha = if (!shouldRenderTransition || snapshot == null) {
            0f
        } else if (isExiting) {
            (1f - p / 0.44f).coerceIn(0f, 1f)
        } else {
            (1f - p / 0.34f).coerceIn(0f, 1f)
        }

        // Layer 2: Hardware-clipped opaque rounded container morphing from card bounds -> full screen
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (shouldRenderTransition) {
                        shape = AnimatedRoundRectShape(
                            left = curLeft,
                            top = curTop,
                            right = curRight,
                            bottom = curBottom,
                            cornerRadiusPx = curCornerPx
                        )
                        clip = true
                        shadowElevation = curElevationPx
                    } else {
                        clip = false
                        shadowElevation = 0f
                    }
                }
                .drawWithContent {
                    drawContent()
                    if (shouldRenderTransition && isDark && curCornerPx > 0.5f) {
                        val borderAlpha = (0.28f * (1f - p)).coerceIn(0f, 0.28f)
                        if (borderAlpha > 0.01f) {
                            drawRoundRect(
                                color = darkCardBorderColor.copy(alpha = borderAlpha),
                                topLeft = Offset(curLeft, curTop),
                                size = Size(
                                    (curRight - curLeft).coerceAtLeast(0f),
                                    (curBottom - curTop).coerceAtLeast(0f)
                                ),
                                cornerRadius = CornerRadius(curCornerPx, curCornerPx),
                                style = Stroke(width = 0.75.dp.toPx())
                            )
                        }
                    }
                }
        ) {
            // 2a. 100% solid opaque fill inside the morphing container (prevents text ghosting)
            if (shouldRenderTransition) {
                val startBg = snapshot?.containerColor ?: noteSurfaceColor
                val containerBg = colorLerp(startBg, noteSurfaceColor, p)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(containerBg)
                )
            }

            // 2b. Actual NoteScreen — kept in a fixed tree slot so it is never recreated across transition end
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        if (shouldRenderTransition) {
                            translationX = curLeft
                            translationY = curTop
                            alpha = noteContentAlpha
                        } else {
                            translationX = 0f
                            translationY = 0f
                            alpha = 1f
                        }
                    }
            ) {
                content()
            }

            // 2c. Card snapshot cross-fade overlay aligned to the morphing container's top-left
            if (shouldRenderTransition && snapshot != null && cardPreviewAlpha > 0.005f) {
                CardTransitionPreviewOverlay(
                    snapshot = snapshot,
                    leftPx = curLeft,
                    topPx = curTop,
                    widthPx = (curRight - curLeft).coerceAtLeast(1f),
                    alpha = cardPreviewAlpha
                )
            }
        }
    }
}

@Composable
actual fun AppNavHostCore(
    modifier: Modifier,
    mainViewModel: MainViewModel,
    navHostController: NavHostController
) {
    val appConfig = LocalAppConfig.current
    val motionStyle = appConfig.motionStyle
    val motionSpeed = appConfig.motionSpeed
    val predictiveBackEnabled = appConfig.predictiveBackEnabled
    val cardTransitionRegistry = LocalCardTransitionRegistry.current

    NavHost(
        modifier = modifier,
        navController = navHostController,
        startDestination = Screen.Main,
        enterTransition = {
            val origin = if (motionStyle == AppMotionStyle.CARD_EXPAND) {
                targetState.noteRouteOrNull()?.let { route ->
                    cardTransitionRegistry.resolveForNoteEnter(route.id)
                }
            } else null
            appEnterTransition(
                style = motionStyle,
                motionSpeed = motionSpeed,
                cardOrigin = origin
            )
        },
        exitTransition = {
            appExitTransition(
                style = motionStyle,
                motionSpeed = motionSpeed
            )
        },
        popEnterTransition = {
            appPopEnterTransition(
                style = motionStyle,
                motionSpeed = motionSpeed,
                predictiveBackEnabled = predictiveBackEnabled
            )
        },
        popExitTransition = {
            val origin = if (motionStyle == AppMotionStyle.CARD_EXPAND) {
                initialState.noteRouteOrNull()?.let { route ->
                    cardTransitionRegistry.resolveForNoteExit(route.id)
                }
            } else null
            appPopExitTransition(
                style = motionStyle,
                motionSpeed = motionSpeed,
                predictiveBackEnabled = predictiveBackEnabled,
                cardOrigin = origin
            )
        }
    ) {
        composable<Screen.Main> {
            MainScreen(mainViewModel) { screen ->
                navHostController.navigate(screen)
            }
            val activity = LocalActivity.current
            val context = LocalContext.current.applicationContext
            SideEffect {
                if (activity == null || activity.intent == null) return@SideEffect
                val destination = activity.intent.extras?.getString("KEY_DESTINATION")
                if (destination != null) {
                    if (destination.startsWith("note/"))
                        navHostController.navigate(Screen.Note(id = destination.removePrefix("note/")))
                    else
                        navHostController.navigate(
                            Screen.Note(noteType = destination.removePrefix("note?noteType=").toInt())
                        )
                } else {
                    activity.intent.apply {
                        when (action) {
                            Intent.ACTION_SEND, Intent.ACTION_VIEW, Intent.ACTION_EDIT -> {
                                val sharedContent = parseSharedContent(context)
                                if (sharedContent.uri != null) {
                                    navHostController.navigate(Screen.File(path = sharedContent.uri.toString()))
                                } else if (sharedContent.title.isNotEmpty() || sharedContent.text.isNotEmpty()) {
                                    navHostController.navigate(
                                        Screen.Note(
                                            sharedContentTitle = sharedContent.title,
                                            sharedContentText = sharedContent.text,
                                            noteType = sharedContent.type.ordinal
                                        )
                                    )
                                }
                            }

                            Intent.ACTION_CREATE_NOTE, "com.google.android.gms.actions.CREATE_NOTE" -> {
                                navHostController.navigate(Screen.Note())
                            }

                            else -> {}
                        }
                    }
                }
                activity.intent = null
            }
        }

        composable<Screen.Note>(deepLinks = listOf(navDeepLink<Screen.Note>(basePath = "${Constants.DEEP_LINK}/note"))) { backStackEntry ->
            // When Predictive Back is OFF, intercept system back before NavHost's internal
            // PredictiveBackHandler so the full chosen popExitTransition always plays cleanly.
            // Declared before NoteScreen so inner BackHandlers (outline drawer, toolbar panel) still take priority.
            BackHandler(enabled = !predictiveBackEnabled) {
                navHostController.navigateUp()
            }
            CardExpandSurfaceDecorator(
                enabled = motionStyle == AppMotionStyle.CARD_EXPAND,
                noteId = backStackEntry.noteRouteOrNull()?.id,
                motionSpeed = motionSpeed,
                predictiveBackEnabled = predictiveBackEnabled,
                cardTransitionRegistry = cardTransitionRegistry
            ) {
                NoteScreen(navigateToScreen = { navHostController.navigate(it) }) {
                    navHostController.navigateUp()
                }
            }
        }

        composable<Screen.File> {
            BackHandler(enabled = !predictiveBackEnabled) {
                navHostController.navigateUp()
            }
            val context = LocalContext.current.applicationContext
            val uri = it.toRoute<Screen.File>().path.toUri()
            FileScreen(
                viewModel = koinViewModel { parametersOf(PlatformFile(context, uri)) },
                navigateToScreen = { screen -> navHostController.navigate(screen) }
            ) {
                navHostController.navigateUp()
            }
        }

        composable<Screen.Template>(
            deepLinks = listOf(
                navDeepLink { uriPattern = "${Constants.DEEP_LINK}/template" }
            )
        ) {
            BackHandler(enabled = !predictiveBackEnabled) {
                navHostController.navigateUp()
            }
            TemplateScreen(navigateToScreen = { navHostController.navigate(it) }) {
                navHostController.navigateUp()
            }
        }

        dialog<Screen.Settings>(
            dialogProperties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            ),
            deepLinks = listOf(
                navDeepLink { uriPattern = "${Constants.DEEP_LINK}/settings" }
            )
        ) {
            val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
            SideEffect {
                dialogWindow?.apply {
                    setDimAmount(0.32f)
                }
            }
            SettingsScreen(mainViewModel) {
                navHostController.navigateUp()
            }
        }

        composable<Screen.Folders>(
            deepLinks = listOf(
                navDeepLink { uriPattern = "${Constants.DEEP_LINK}/folders" }
            )
        ) {
            BackHandler(enabled = !predictiveBackEnabled) {
                navHostController.navigateUp()
            }
            FoldersScreen {
                navHostController.navigateUp()
            }
        }
    }
}
