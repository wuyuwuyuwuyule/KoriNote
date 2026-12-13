package org.yangdai.kori.presentation.navigation

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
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

private fun NavBackStackEntry.noteIdOrNull(): String? =
    runCatching { toRoute<Screen.Note>().id }.getOrNull()

@Composable
private fun AnimatedContentScope.CardExpandSurfaceDecorator(
    enabled: Boolean,
    motionSpeed: Float,
    content: @Composable () -> Unit
) {
    if (!enabled) {
        content()
        return
    }
    val dur = scaledMotionDuration(AppMotionStyle.CARD_EXPAND.transitionDurationMillis, motionSpeed)
    val cornerRadius by transition.animateDp(
        transitionSpec = { tween(durationMillis = dur) },
        label = "cardExpandCornerRadius"
    ) { state ->
        when (state) {
            EnterExitState.Visible -> 0.dp
            EnterExitState.PreEnter, EnterExitState.PostExit -> 24.dp
        }
    }
    val elevation by transition.animateDp(
        transitionSpec = { tween(durationMillis = dur) },
        label = "cardExpandElevation"
    ) { state ->
        when (state) {
            EnterExitState.Visible -> 0.dp
            EnterExitState.PreEnter, EnterExitState.PostExit -> 12.dp
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val radiusPx = cornerRadius.toPx()
                if (radiusPx > 0.5f) {
                    shape = RoundedCornerShape(cornerRadius)
                    clip = true
                    shadowElevation = elevation.toPx()
                }
            }
    ) {
        content()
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
                targetState.noteIdOrNull()?.let { cardTransitionRegistry.resolveForNoteEnter(it) }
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
                initialState.noteIdOrNull()?.let { cardTransitionRegistry.resolveForNoteExit(it) }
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

        composable<Screen.Note>(deepLinks = listOf(navDeepLink<Screen.Note>(basePath = "${Constants.DEEP_LINK}/note"))) {
            // When Predictive Back is OFF, intercept system back before NavHost's internal
            // PredictiveBackHandler so the full chosen popExitTransition always plays cleanly.
            // Declared before NoteScreen so inner BackHandlers (outline drawer, toolbar panel) still take priority.
            BackHandler(enabled = !predictiveBackEnabled) {
                navHostController.navigateUp()
            }
            CardExpandSurfaceDecorator(
                enabled = motionStyle == AppMotionStyle.CARD_EXPAND,
                motionSpeed = motionSpeed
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
