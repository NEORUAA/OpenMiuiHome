package com.miui.home.theme.ios

import kotlin.math.abs

/**
 * Pure iOS 27.2 fluid motion and Deck App Switcher constants and laws.
 *
 * Keeps all iOS-specific spring coefficients, corner ratios, and Deck layout
 * equations isolated from the default HyperOS motion and recents paths.
 */
internal const val IOS_TRANSITION_ICON_ROUNDING = 0.26f

internal const val IOS_OPEN_DAMPING = 1.1
internal const val IOS_OPEN_CENTER_RESPONSE = 0.30
internal const val IOS_OPEN_EDGE_RESPONSE = 0.34

internal const val IOS_CRITICALLY_DAMPED_DAMPING = 1.0
internal const val IOS_CRITICALLY_DAMPED_RESPONSE = 0.336

internal const val IOS_CLOSE_LAYOUT_DAMPING = 1.0
internal const val IOS_CLOSE_SCALE_DAMPING = 0.88
internal const val IOS_CLOSE_SCALE_RESPONSE = 0.48

internal const val IOS_OVERVIEW_DAMPING = 0.94
internal const val IOS_OVERVIEW_RESPONSE = 0.531

internal const val IOS_BACKDROP_BLUR_DAMPING = 0.95
internal const val IOS_BACKDROP_BLUR_RESPONSE = 0.36

internal const val IOS_HOME_SCALE_DAMPING = 1.15
internal const val IOS_HOME_SCALE_RESPONSE = 0.42

internal const val IOS_WALLPAPER_SCALE_DAMPING = 1.3
internal const val IOS_WALLPAPER_SCALE_RESPONSE = 0.75
internal const val IOS_TRACKING_DAMPING = 0.86
internal const val IOS_TRACKING_RESPONSE = 0.15

internal const val IOS_SWITCHER_DIMMING_ALPHA = 0.25f

internal const val IOS_DECK_STYLE = "ios_deck"
internal const val IOS_DECK_CARD_SCALE = 0.70f
internal const val IOS_DECK_CENTER_Y_RATIO = 0.49f
internal const val IOS_DECK_DEPTH_STEP = 0.123f
internal const val IOS_DECK_EXP_COEFF_B = 8.5f
internal const val IOS_DECK_EXP_TRANSLATION_DP = 28f
internal const val IOS_DECK_MAGNIFICATION_SLOPE = 0.12f

internal const val IOS_DECK_ICON_SIZE_DP = 29f
internal const val IOS_DECK_ICON_LABEL_GAP_DP = 8f
internal const val IOS_DECK_HEADER_SNAPSHOT_GAP_DP = 10f
internal const val IOS_DECK_HEADER_HEIGHT_DP = 42f
internal const val IOS_DECK_SHADOW_RADIUS_DP = 24f
internal const val IOS_DECK_TOUCHED_SHADOW_RADIUS_DP = 36f
internal const val IOS_DECK_SHADOW_ALPHA = 0.18f
internal const val IOS_DECK_TOUCHED_SHADOW_ALPHA = 0.22f
internal const val IOS_DECK_TOUCHED_SCALE = 1.03f
internal const val IOS_DECK_SNAP_STIFFNESS = 349.68f
internal const val IOS_DECK_KILL_STIFFNESS = 631.65f
internal const val IOS_DECK_TOUCH_DAMPING = 0.975f
internal const val IOS_DECK_TOUCH_STIFFNESS = 322.3f

internal fun iosOpenResponse(relativeY: Double): Double {
    val y = relativeY.coerceIn(0.0, 1.0)
    return IOS_OPEN_CENTER_RESPONSE + (IOS_OPEN_EDGE_RESPONSE - IOS_OPEN_CENTER_RESPONSE) * 2.0 * abs(y - 0.5)
}

internal fun iosCloseLayoutResponse(relativeY: Double): Double {
    val y = relativeY.coerceIn(0.0, 1.0)
    return 0.38 - 0.025 * y
}

internal fun iosClosePositionDamping(relativeY: Double): Double {
    val y = relativeY.coerceIn(0.0, 1.0)
    return 0.80 + 0.06 * y
}

internal fun iosClosePositionResponse(relativeY: Double): Double {
    val y = relativeY.coerceIn(0.0, 1.0)
    return 0.45 + 0.05 * y
}

internal fun iosCloseScaleResponse(relativeY: Double): Double {
    val y = relativeY.coerceIn(0.0, 1.0)
    return 0.46 + 0.04 * y
}

internal fun iosDeckMagnification(depth: Float): Float =
    (1f + depth * IOS_DECK_MAGNIFICATION_SLOPE).coerceAtLeast(0.45f)

internal fun iosDeckTitleAlpha(depth: Float, index: Int, landscape: Boolean = false): Float {
    val negativeDepth = -depth
    val fadeBack = if (index == 0) 1f else 1f - ((negativeDepth - 0.16f) * 8f).coerceIn(0f, 1f)
    val frontOffset = if (landscape) 0.015f else 0.023f
    val frontSlope = if (landscape) 75f else 40f
    val fadeFront = (frontSlope * (negativeDepth - frontOffset)).coerceIn(0f, 1f)
    return (fadeBack * fadeFront).coerceIn(0f, 1f)
}
