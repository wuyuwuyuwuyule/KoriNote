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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import org.yangdai.kori.presentation.screen.settings.AppMotionStyle

const val NAV_ANIMATION_TIME = 300
private const val ProgressThreshold = 0.35f
const val INITIAL_OFFSET_FACTOR = 0.10f

private val ExpressiveDecelerateEasing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
private val ClassicSlideEasing = CubicBezierEasing(0.20f, 0.92f, 0.22f, 1.0f)

private val Int.ForOutgoing: Int
    get() = (this * ProgressThreshold).toInt()

private val Int.ForIncoming: Int
    get() = this - this.ForOutgoing

fun appEnterTransition(style: AppMotionStyle): EnterTransition {
    val dur = style.transitionDurationMillis
    return when (style) {
        AppMotionStyle.SILKY_DEPTH, AppMotionStyle.SNAPPY_DEPTH -> {
            slideInHorizontally(
                animationSpec = tween(durationMillis = dur, easing = ExpressiveDecelerateEasing),
                initialOffsetX = { (it * 0.28f).toInt() }
            ) + scaleIn(
                animationSpec = tween(durationMillis = dur, easing = ExpressiveDecelerateEasing),
                initialScale = 0.985f
            ) + fadeIn(
                animationSpec = tween(durationMillis = (dur * 0.65f).toInt(), easing = LinearOutSlowInEasing)
            )
        }

        AppMotionStyle.CLASSIC_SLIDE -> {
            slideInHorizontally(
                animationSpec = tween(durationMillis = dur, easing = ClassicSlideEasing),
                initialOffsetX = { it }
            )
        }

        AppMotionStyle.ZOOM_FOCUS -> {
            scaleIn(
                animationSpec = tween(durationMillis = dur, easing = ExpressiveDecelerateEasing),
                initialScale = 0.93f
            ) + slideInVertically(
                animationSpec = tween(durationMillis = dur, easing = ExpressiveDecelerateEasing),
                initialOffsetY = { (it * 0.03f).toInt() }
            ) + fadeIn(
                animationSpec = tween(durationMillis = (dur * 0.65f).toInt(), easing = LinearOutSlowInEasing)
            )
        }

        AppMotionStyle.MINIMAL_ORIGINAL -> {
            sharedAxisXIn(
                initialOffsetX = { (it * INITIAL_OFFSET_FACTOR).toInt() },
                durationMillis = dur
            )
        }
    }
}

fun appExitTransition(style: AppMotionStyle): ExitTransition {
    val dur = style.transitionDurationMillis
    return when (style) {
        AppMotionStyle.SILKY_DEPTH, AppMotionStyle.SNAPPY_DEPTH -> {
            slideOutHorizontally(
                animationSpec = tween(durationMillis = dur, easing = ExpressiveDecelerateEasing),
                targetOffsetX = { -(it * 0.06f).toInt() }
            ) + scaleOut(
                animationSpec = tween(durationMillis = dur, easing = ExpressiveDecelerateEasing),
                targetScale = 0.96f
            ) + fadeOut(
                animationSpec = tween(durationMillis = dur, easing = ExpressiveDecelerateEasing),
                targetAlpha = 0.88f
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

        AppMotionStyle.ZOOM_FOCUS -> {
            scaleOut(
                animationSpec = tween(durationMillis = dur, easing = ExpressiveDecelerateEasing),
                targetScale = 0.96f
            ) + fadeOut(
                animationSpec = tween(durationMillis = dur, easing = ExpressiveDecelerateEasing),
                targetAlpha = 0.86f
            )
        }

        AppMotionStyle.MINIMAL_ORIGINAL -> {
            sharedAxisXOut(
                targetOffsetX = { -(it * INITIAL_OFFSET_FACTOR).toInt() },
                durationMillis = dur
            )
        }
    }
}

fun appPopEnterTransition(style: AppMotionStyle): EnterTransition {
    val dur = (style.transitionDurationMillis * 0.9f).toInt().coerceAtLeast(180)
    return when (style) {
        AppMotionStyle.SILKY_DEPTH, AppMotionStyle.SNAPPY_DEPTH -> {
            slideInHorizontally(
                animationSpec = tween(durationMillis = dur, easing = ExpressiveDecelerateEasing),
                initialOffsetX = { -(it * 0.06f).toInt() }
            ) + scaleIn(
                animationSpec = tween(durationMillis = dur, easing = ExpressiveDecelerateEasing),
                initialScale = 0.96f
            ) + fadeIn(
                animationSpec = tween(durationMillis = dur, easing = ExpressiveDecelerateEasing),
                initialAlpha = 0.88f
            )
        }

        AppMotionStyle.CLASSIC_SLIDE -> {
            slideInHorizontally(
                animationSpec = tween(durationMillis = dur, easing = ClassicSlideEasing),
                initialOffsetX = { -(it * 0.22f).toInt() }
            ) + fadeIn(
                animationSpec = tween(durationMillis = dur, easing = ClassicSlideEasing),
                initialAlpha = 0.86f
            )
        }

        AppMotionStyle.ZOOM_FOCUS -> {
            scaleIn(
                animationSpec = tween(durationMillis = dur, easing = ExpressiveDecelerateEasing),
                initialScale = 0.96f
            ) + fadeIn(
                animationSpec = tween(durationMillis = dur, easing = ExpressiveDecelerateEasing),
                initialAlpha = 0.86f
            )
        }

        AppMotionStyle.MINIMAL_ORIGINAL -> {
            sharedAxisXIn(
                initialOffsetX = { -(it * INITIAL_OFFSET_FACTOR).toInt() },
                durationMillis = style.transitionDurationMillis
            )
        }
    }
}

fun appPopExitTransition(style: AppMotionStyle): ExitTransition {
    val dur = (style.transitionDurationMillis * 0.9f).toInt().coerceAtLeast(180)
    return when (style) {
        AppMotionStyle.SILKY_DEPTH, AppMotionStyle.SNAPPY_DEPTH -> {
            slideOutHorizontally(
                animationSpec = tween(durationMillis = dur, easing = ExpressiveDecelerateEasing),
                targetOffsetX = { (it * 0.32f).toInt() }
            ) + scaleOut(
                animationSpec = tween(durationMillis = dur, easing = ExpressiveDecelerateEasing),
                targetScale = 0.985f
            ) + fadeOut(
                animationSpec = tween(durationMillis = (dur * 0.72f).toInt(), easing = FastOutLinearInEasing)
            )
        }

        AppMotionStyle.CLASSIC_SLIDE -> {
            slideOutHorizontally(
                animationSpec = tween(durationMillis = dur, easing = ClassicSlideEasing),
                targetOffsetX = { it }
            )
        }

        AppMotionStyle.ZOOM_FOCUS -> {
            scaleOut(
                animationSpec = tween(durationMillis = dur, easing = ExpressiveDecelerateEasing),
                targetScale = 0.94f
            ) + slideOutVertically(
                animationSpec = tween(durationMillis = dur, easing = ExpressiveDecelerateEasing),
                targetOffsetY = { (it * 0.03f).toInt() }
            ) + fadeOut(
                animationSpec = tween(durationMillis = (dur * 0.72f).toInt(), easing = FastOutLinearInEasing)
            )
        }

        AppMotionStyle.MINIMAL_ORIGINAL -> {
            sharedAxisXOut(
                targetOffsetX = { (it * INITIAL_OFFSET_FACTOR).toInt() },
                durationMillis = style.transitionDurationMillis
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
