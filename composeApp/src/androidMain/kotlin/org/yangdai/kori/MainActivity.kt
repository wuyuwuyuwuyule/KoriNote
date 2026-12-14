package org.yangdai.kori

import android.os.Bundle
import android.os.Looper
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel
import org.yangdai.kori.presentation.component.note.richtext.RichTextWebViewPool
import org.yangdai.kori.presentation.navigation.AppNavHost
import org.yangdai.kori.presentation.screen.LoginOverlayScreen
import org.yangdai.kori.presentation.screen.main.MainViewModel
import org.yangdai.kori.presentation.screen.settings.AppTheme
import org.yangdai.kori.presentation.theme.KoriTheme
import org.yangdai.kori.presentation.util.AppLockManager
import org.yangdai.kori.presentation.util.Constants

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        super.onCreate(savedInstanceState)
        setContent {
            val mainViewModel: MainViewModel = koinViewModel<MainViewModel>()
            val stylePaneState by mainViewModel.stylePaneState.collectAsStateWithLifecycle()
            val securityPaneState by mainViewModel.securityPaneState.collectAsStateWithLifecycle()
            val isUnlocked by AppLockManager.isUnlocked.collectAsStateWithLifecycle()

            LaunchedEffect(securityPaneState.isScreenProtected) {
                window.let { window ->
                    if (securityPaneState.isScreenProtected) {
                        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }
            }

            LaunchedEffect(securityPaneState.keepScreenOn) {
                window.let { window ->
                    if (securityPaneState.keepScreenOn) {
                        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }
            }

            val isSystemInDarkTheme = isSystemInDarkTheme()
            val darkMode by remember(isSystemInDarkTheme) {
                derivedStateOf {
                    when (stylePaneState.theme) {
                        AppTheme.SYSTEM -> isSystemInDarkTheme
                        AppTheme.DARK -> true
                        AppTheme.LIGHT -> false
                    }
                }
            }

            KoriTheme(
                darkMode = darkMode,
                color = stylePaneState.color,
                paletteStyle = stylePaneState.paletteStyle,
                customSeedColor = stylePaneState.customSeedColor,
                pinColorMode = stylePaneState.pinColorMode,
                subFolderPillColorMode = stylePaneState.subFolderPillColorMode,
                subFolderPillFixedColor = stylePaneState.subFolderPillFixedColor,
                amoledMode = stylePaneState.isAppInAmoledMode,
                fontScale = stylePaneState.fontSize,
                fontFamily = stylePaneState.fontFamily,
                customFontPath = stylePaneState.customFontPath,
                scrollbarHapticEnabled = stylePaneState.scrollbarHapticEnabled,
                motionStyle = stylePaneState.motionStyle,
                motionSpeed = stylePaneState.motionSpeed,
                predictiveBackEnabled = stylePaneState.predictiveBackEnabled
            ) {
                val showPassScreen by remember {
                    derivedStateOf {
                        (securityPaneState.password.isNotEmpty() && !isUnlocked) ||
                                securityPaneState.isCreatingPass
                    }
                }
                LaunchedEffect(showPassScreen) {
                    if (!showPassScreen) {
                        mainViewModel.triggerAutoSyncOnLaunch()
                    }
                }
                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner, showPassScreen) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME && !showPassScreen) {
                            mainViewModel.triggerAutoSyncOnLaunch()
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }
                AppNavHost(
                    mainViewModel = mainViewModel,
                    showPassScreen = showPassScreen
                )
                if (showPassScreen) {
                    LoginOverlayScreen(
                        storedPassword = securityPaneState.password,
                        biometricAuthEnabled = securityPaneState.isBiometricEnabled,
                        isCreatingPassword = securityPaneState.isCreatingPass,
                        onCreatingCanceled = {
                            mainViewModel.putPreferenceValue(
                                Constants.Preferences.IS_CREATING_PASSWORD,
                                false
                            )
                        },
                        onPassCreated = {
                            mainViewModel.putPreferenceValue(
                                Constants.Preferences.PASSWORD,
                                it
                            )
                            mainViewModel.putPreferenceValue(
                                Constants.Preferences.IS_CREATING_PASSWORD,
                                false
                            )
                            AppLockManager.unlock()
                        },
                        onAuthenticated = {
                            AppLockManager.unlock()
                        },
                        onAuthenticationNotEnrolled = {
                            mainViewModel.putPreferenceValue(
                                Constants.Preferences.IS_BIOMETRIC_ENABLED,
                                false
                            )
                        }
                    )
                }
            }
        }

        // Stagger singleton rich-text WebView warmup after first frame + initial settle window
        // so Chromium initialization never competes with immediate post-launch scrolling.
        // If the user opens a note earlier, RichTextWebViewPool.acquire() creates one on demand.
        window.decorView.postDelayed({
            if (!isFinishing && !isDestroyed) {
                Looper.myQueue().addIdleHandler {
                    if (!isFinishing && !isDestroyed) {
                        RichTextWebViewPool.warmUp(applicationContext)
                    }
                    false
                }
            }
        }, 700L)
    }
}