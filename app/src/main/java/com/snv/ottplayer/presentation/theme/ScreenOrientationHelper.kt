package com.snv.ottplayer.presentation.theme

import android.app.Activity
import android.content.pm.ActivityInfo
import com.snv.ottplayer.player.config.DeviceCapabilityDetector

/**
 * Enforces TV-permanent landscape locking while allowing smooth sensor auto-rotation and
 * fullscreen landscape toggling on phones and tablets.
 */
object ScreenOrientationHelper {

    fun isTvDevice(activity: Activity): Boolean =
        DeviceCapabilityDetector.detect(activity).isTv

    fun applyBrowseOrientation(activity: Activity, isTv: Boolean = isTvDevice(activity)) {
        val desired = if (isTv) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        if (activity.requestedOrientation != desired) {
            activity.requestedOrientation = desired
        }
    }

    fun applyPlayerOrientation(
        activity: Activity,
        isTv: Boolean = isTvDevice(activity),
        fullscreenLandscape: Boolean = true,
    ) {
        val desired = when {
            isTv -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            fullscreenLandscape -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        if (activity.requestedOrientation != desired) {
            activity.requestedOrientation = desired
        }
    }

    fun lockPortraitForMobileExit(activity: Activity) {
        if (isTvDevice(activity)) return
        if (activity.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
        }
    }
}
