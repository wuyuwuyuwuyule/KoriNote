package org.yangdai.kori.presentation.theme

import kotlin.math.roundToInt

const val MIN_MOTION_SPEED = 0.5f
const val MAX_MOTION_SPEED = 1.5f
const val DEFAULT_MOTION_SPEED = 1.0f

fun sanitizeMotionSpeed(speed: Float): Float =
    if (speed.isFinite()) speed.coerceIn(MIN_MOTION_SPEED, MAX_MOTION_SPEED) else DEFAULT_MOTION_SPEED

/**
 * Scales an animation duration in milliseconds by the user's motion speed multiplier.
 * Higher speed (e.g. 1.5x) produces shorter durations; lower speed (e.g. 0.5x) produces longer durations.
 */
fun scaledMotionDuration(
    baseMillis: Int,
    speed: Float,
    minMillis: Int = 60
): Int {
    if (baseMillis <= 0) return 0
    val safeSpeed = sanitizeMotionSpeed(speed)
    return (baseMillis / safeSpeed).roundToInt().coerceAtLeast(minMillis)
}

/**
 * Scales spring stiffness so settling speed scales proportionally with [speed].
 * Since natural angular frequency omega = sqrt(k / m), k scales by speed^2.
 */
fun scaledSpringStiffness(
    baseStiffness: Float,
    speed: Float
): Float {
    val safeSpeed = sanitizeMotionSpeed(speed)
    return (baseStiffness * safeSpeed * safeSpeed).coerceIn(140f, 4000f)
}
