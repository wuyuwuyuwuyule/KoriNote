package org.yangdai.kori.presentation.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.graphics.TransformOrigin
import org.yangdai.kori.presentation.screen.settings.AppMotionStyle
import org.yangdai.kori.presentation.theme.DEFAULT_MOTION_SPEED
import org.yangdai.kori.presentation.theme.scaledMotionDuration

const val NAV_ANIMATION_TIME = 300
private const val ProgressThreshold = 0.35f
const val INITIAL_OFFSET_FACTOR = 0.10f

// Silky depth curves: smooth entry deceleration and graceful full-travel exit without abrupt mid-screen cutoff
private val SilkyEnterEasing = CubicBezierEasing(0.20f, 0.88f, 0.24f, 1.0f)
private val SilkyExitEasing = CubicBezierEasing(0.26f, 0.72f, 0.25f, 1.0f)

// Card expand / container transform curves (Xiaomi Notes / iOS inspired)
private val CardExpandEasing = CubicBezierEasing(0.20f, 0.90f, 0.22f, 1.0f)
private val CardCollapseEasing = CubicBezierEasing(0.25f, 0.76f, 0.24f, 1.0f)

// Classic full-width slide curves
private val ClassicSlideEasing = CubicBezierEasing(0.20f, 0.92f, 0.22f, 1.0f)
private val ClassicSlideExitEasing = CubicBezierEasing(0.26f, 0.74f, 0.24f, 1.0f)

// Balanced seek-friendly exit curve when Predictive Back is ON so finger drag tracks
// naturally and releasing the gesture continues seamlessly without a speed conflict or stall.
private val PredictiveExitEasing = CubicBezierEasing(0.32f, 0.52f, 0.25f, 1.0f)

// Gentle S-curve dissolve for outgoing layers so alpha never drops off a cliff
private val SmoothFadeOutEasing = CubicBezierEasing(0.35f, 0.0f, 0.65f, 1.0f)

private val Int.ForOutgoing: Int
    get() = (this * ProgressThreshold).toInt()

private val Int.ForIncoming: Int
    get() = this - this.ForOutgoing

fun appEnterTransition(
    style: AppMotionStyle,
    motionSpeed: Float = DEFAULT_MOTION_SPEED,
    cardOrigin: CardTransitionOrigin? = null
): EnterTransition {
    val dur = scaledMotionDuration(style.transitionDurationMillis, motionSpeed)
    return when (style) {
        AppMotionStyle.MINIMAL_ORIGINAL -> {
            sharedAxisXIn(
                initialOffsetX = { (it * INITIAL_OFFSET_FACTOR).toInt() },
                durationMillis = dur
            )
        }

        AppMotionStyle.SILKY_DEPTH -> {
            slideInHorizontally(
                animationSpec = tween(durationMillis = dur, easing = SilkyEnterEasing),
                initialOffsetX = { (it * 0.36f).toInt() }
            ) + scaleIn(
                animationSpec = tween(durationMillis = dur, easing = SilkyEnterEasing),
                initialScale = 0.975f
            ) + fadeIn(
                animationSpec = tween(
                    durationMillis = (dur * 0.52f).toInt().coerceAtLeast(50),
                    easing = LinearOutSlowInEasing
                )
            )
        }

        AppMotionStyle.CARD_EXPAND -> {
            val pivot = if (cardOrigin != null) {
                TransformOrigin(cardOrigin.pivotX, cardOrigin.pivotY)
            } else {
                TransformOrigin.Center
            }
            val startScale = if (cardOrigin != null) 0.56f else 0.86f
            scaleIn(
                animationSpec = tween(durationMillis = dur, easing = CardExpandEasing),
                initialScale = startScale,
                transformOrigin = pivot
            ) + fadeIn(
                animationSpec = tween(
                    durationMillis = (dur * 0.36f).toInt().coerceAtLeast(45),
                    easing = LinearOutSlowInEasing
                )
            )
        }

        AppMotionStyle.CLASSIC_SLIDE -> {
            slideInHorizontally(
                animationSpec = tween(durationMillis = dur, easing = ClassicSlideEasing),
                initialOffsetX = { it }
            )
        }
    }
}

fun appExitTransition(
    style: AppMotionStyle,
    motionSpeed: Float = DEFAULT_MOTION_SPEED
): ExitTransition {
    val dur = scaledMotionDuration(style.transitionDurationMillis, motionSpeed)
    return when (style) {
        AppMotionStyle.MINIMAL_ORIGINAL -> {
            sharedAxisXOut(
                targetOffsetX = { -(it * INITIAL_OFFSET_FACTOR).toInt() },
                durationMillis = dur
            )
        }

        AppMotionStyle.SILKY_DEPTH -> {
            slideOutHorizontally(
                animationSpec = tween(durationMillis = dur, easing = SilkyEnterEasing),
                targetOffsetX = { -(it * 0.08f).toInt() }
            ) + scaleOut(
                animationSpec = tween(durationMillis = dur, easing = SilkyEnterEasing),
                targetScale = 0.955f
            ) + fadeOut(
                animationSpec = tween(durationMillis = dur, easing = SilkyEnterEasing),
                targetAlpha = 0.86f
            )
        }

        AppMotionStyle.CARD_EXPAND -> {
            scaleOut(
                animationSpec = tween(durationMillis = dur, easing = CardExpandEasing),
                targetScale = 0.945f
            ) + fadeOut(
                animationSpec = tween(durationMillis = dur, easing = CardExpandEasing),
                targetAlpha = 0.84f
            )
        }

        AppMotionStyle.CLASSIC_SLIDE -> {
            slideOutHorizontally(
                animationSpec = tween(durationMillis = dur, easing = ClassicSlideEasing),
                targetOffsetX = { -(it * 0.22f).toInt() }
            ) + fadeOut(
                animationSpec = tween(durationMillis = dur, easing = ClassicSlideEasing),
                targetAlpha = 0.86f
            )
        }
    }
}

fun appPopEnterTransition(
    style: AppMotionStyle,
    motionSpeed: Float = DEFAULT_MOTION_SPEED,
    predictiveBackEnabled: Boolean = false
): EnterTransition {
    val dur = scaledMotionDuration(style.transitionDurationMillis, motionSpeed)
    return when (style) {
        AppMotionStyle.MINIMAL_ORIGINAL -> {
            sharedAxisXIn(
                initialOffsetX = { -(it * INITIAL_OFFSET_FACTOR).toInt() },
                durationMillis = dur
            )
        }

        AppMotionStyle.SILKY_DEPTH -> {
            val easing = if (predictiveBackEnabled) PredictiveExitEasing else SilkyExitEasing
            slideInHorizontally(
                animationSpec = tween(durationMillis = dur, easing = easing),
                initialOffsetX = { -(it * 0.08f).toInt() }
            ) + scaleIn(
                animationSpec = tween(durationMillis = dur, easing = easing),
                initialScale = 0.955f
            ) + fadeIn(
                animationSpec = tween(durationMillis = dur, easing = easing),
                initialAlpha = 0.86f
            )
        }

        AppMotionStyle.CARD_EXPAND -> {
            val easing = if (predictiveBackEnabled) PredictiveExitEasing else CardCollapseEasing
            scaleIn(
                animationSpec = tween(durationMillis = dur, easing = easing),
                initialScale = 0.945f
            ) + fadeIn(
                animationSpec = tween(durationMillis = dur, easing = easing),
                initialAlpha = 0.84f
            )
        }

        AppMotionStyle.CLASSIC_SLIDE -> {
            val easing = if (predictiveBackEnabled) PredictiveExitEasing else ClassicSlideExitEasing
            slideInHorizontally(
                animationSpec = tween(durationMillis = dur, easing = easing),
                initialOffsetX = { -(it * 0.22f).toInt() }
            ) + fadeIn(
                animationSpec = tween(durationMillis = dur, easing = easing),
                initialAlpha = 0.86f
            )
        }
    }
}

fun appPopExitTransition(
    style: AppMotionStyle,
    motionSpeed: Float = DEFAULT_MOTION_SPEED,
    predictiveBackEnabled: Boolean = false,
    cardOrigin: CardTransitionOrigin? = null
): ExitTransition {
    val dur = scaledMotionDuration(style.transitionDurationMillis, motionSpeed)
    return when (style) {
        AppMotionStyle.MINIMAL_ORIGINAL -> {
            sharedAxisXOut(
                targetOffsetX = { (it * INITIAL_OFFSET_FACTOR).toInt() },
                durationMillis = dur
            )
        }

        AppMotionStyle.SILKY_DEPTH -> {
            val easing = if (predictiveBackEnabled) PredictiveExitEasing else SilkyExitEasing
            val fadeDelay = (dur * 0.18f).toInt()
            val fadeDur = (dur - fadeDelay).coerceAtLeast(60)
            slideOutHorizontally(
                animationSpec = tween(durationMillis = dur, easing = easing),
                targetOffsetX = { (it * 0.82f).toInt() }
            ) + scaleOut(
                animationSpec = tween(durationMillis = dur, easing = easing),
                targetScale = 0.96f
            ) + fadeOut(
                animationSpec = tween(
                    durationMillis = fadeDur,
                    delayMillis = fadeDelay,
                    easing = SmoothFadeOutEasing
                )
            )
        }

        AppMotionStyle.CARD_EXPAND -> {
            val easing = if (predictiveBackEnabled) PredictiveExitEasing else CardCollapseEasing
            val pivot = if (cardOrigin != null) {
                TransformOrigin(cardOrigin.pivotX, cardOrigin.pivotY)
            } else {
                TransformOrigin.Center
            }
            val endScale = if (cardOrigin != null) 0.56f else 0.88f
            val fadeDelay = (dur * 0.36f).toInt()
            val fadeDur = (dur - fadeDelay).coerceAtLeast(60)
            scaleOut(
                animationSpec = tween(durationMillis = dur, easing = easing),
                targetScale = endScale,
                transformOrigin = pivot
            ) + fadeOut(
                animationSpec = tween(
                    durationMillis = fadeDur,
                    delayMillis = fadeDelay,
                    easing = SmoothFadeOutEasing
                )
            )
        }

        AppMotionStyle.CLASSIC_SLIDE -> {
            val easing = if (predictiveBackEnabled) PredictiveExitEasing else ClassicSlideExitEasing
            slideOutHorizontally(
                animationSpec = tween(durationMillis = dur, easing = easing),
                targetOffsetX = { it }
            )
        }
    }
}

fun sharedAxisXIn(
    initialOffsetX: (fullWidth: Int) -> Int,
    durationMillis: Int = NAV_ANIMATION_TIME,
): EnterTransition = slideInHorizontally(
    animationSpec = tween(
        durationMillis = durationMillis,
        easing = FastOutSlowInEasing
    ),
    initialOffsetX = initialOffsetX
) + fadeIn(
    animationSpec = tween(
        durationMillis = durationMillis.ForIncoming,
        delayMillis = durationMillis.ForOutgoing,
        easing = LinearOutSlowInEasing
    )
)

fun sharedAxisXOut(
    targetOffsetX: (fullWidth: Int) -> Int,
    durationMillis: Int = NAV_ANIMATION_TIME,
): ExitTransition = slideOutHorizontally(
    animationSpec = tween(
        durationMillis = durationMillis,
        easing = FastOutSlowInEasing
    ),
    targetOffsetX = targetOffsetX
) + fadeOut(
    animationSpec = tween(
        durationMillis = durationMillis.ForOutgoing,
        delayMillis = 0,
        easing = FastOutLinearInEasing
    )
)
