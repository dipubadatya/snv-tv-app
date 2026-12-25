package com.snv.ottplayer.presentation.theme

import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import android.view.KeyEvent
import android.view.SoundEffectConstants
import android.view.View
import android.view.inputmethod.InputMethodManager

/**
 * TV, Smart TV, Fire TV, and PC Remote Navigation + Tactile Audio Feedback helper.
 * Uses Android's ultra-low-latency system sound effects (`STREAM_SYSTEM`) with repeat throttling
 * so D-pad movement and OK clicks feel crisp like a flagship TV launcher without ducking playback audio.
 */
object TvRemoteFeedback {

    private const val MIN_NAV_SOUND_INTERVAL_MS = 55L
    private const val MIN_CLICK_SOUND_INTERVAL_MS = 65L

    @Volatile
    private var lastNavSoundMs: Long = 0L

    @Volatile
    private var lastClickSoundMs: Long = 0L

    fun isConfirmKey(keyCode: Int): Boolean =
        keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
            keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
            keyCode == KeyEvent.KEYCODE_BUTTON_SELECT ||
            keyCode == KeyEvent.KEYCODE_BUTTON_A

    fun isBackKey(keyCode: Int): Boolean =
        keyCode == KeyEvent.KEYCODE_BACK ||
            keyCode == KeyEvent.KEYCODE_ESCAPE ||
            keyCode == KeyEvent.KEYCODE_BUTTON_B

    fun isPlayPauseKey(keyCode: Int): Boolean =
        keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE ||
            keyCode == KeyEvent.KEYCODE_MEDIA_PLAY ||
            keyCode == KeyEvent.KEYCODE_MEDIA_PAUSE ||
            keyCode == KeyEvent.KEYCODE_SPACE

    fun playMoveLeft(view: View?) = playNavigationSound(view, SoundEffectConstants.NAVIGATION_LEFT, AudioManager.FX_FOCUS_NAVIGATION_LEFT)
    fun playMoveRight(view: View?) = playNavigationSound(view, SoundEffectConstants.NAVIGATION_RIGHT, AudioManager.FX_FOCUS_NAVIGATION_RIGHT)
    fun playMoveUp(view: View?) = playNavigationSound(view, SoundEffectConstants.NAVIGATION_UP, AudioManager.FX_FOCUS_NAVIGATION_UP)
    fun playMoveDown(view: View?) = playNavigationSound(view, SoundEffectConstants.NAVIGATION_DOWN, AudioManager.FX_FOCUS_NAVIGATION_DOWN)
    fun playClick(view: View?) = playConfirmSound(view)

    /**
     * Called from Activity `dispatchKeyEvent`: plays native directional/click sound cues
     * immediately on remote D-pad and PC arrow navigation without blocking input delivery.
     */
    fun onActivityDispatchKeyEvent(
        decorView: View?,
        event: KeyEvent,
        isTextInputActive: Boolean = false,
    ) {
        if (decorView == null || event.action != KeyEvent.ACTION_DOWN) return
        val keyCode = event.keyCode
        // Never intercept or add noise while user is typing characters with soft keyboard open
        if (isTextInputActive && keyCode == KeyEvent.KEYCODE_SPACE) return

        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> playMoveLeft(decorView)
            KeyEvent.KEYCODE_DPAD_RIGHT -> playMoveRight(decorView)
            KeyEvent.KEYCODE_DPAD_UP -> playMoveUp(decorView)
            KeyEvent.KEYCODE_DPAD_DOWN -> playMoveDown(decorView)
            KeyEvent.KEYCODE_TAB -> {
                if (event.isShiftPressed) playMoveLeft(decorView) else playMoveRight(decorView)
            }
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_BUTTON_SELECT,
            KeyEvent.KEYCODE_BUTTON_A,
                -> if (event.repeatCount == 0) playConfirmSound(decorView)
            KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_ESCAPE,
            KeyEvent.KEYCODE_BUTTON_B,
                -> if (event.repeatCount == 0) playNavigationSound(decorView, SoundEffectConstants.NAVIGATION_LEFT, AudioManager.FX_KEY_CLICK)
        }
    }

    fun isSoftKeyboardLikelyOpen(context: Context): Boolean {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager ?: return false
        return runCatching { imm.isAcceptingText }.getOrDefault(false)
    }

    private fun playNavigationSound(view: View?, viewEffect: Int, audioFx: Int) {
        if (view == null) return
        val now = SystemClock.uptimeMillis()
        if (now - lastNavSoundMs < MIN_NAV_SOUND_INTERVAL_MS) return
        lastNavSoundMs = now
        val playedViaView = runCatching {
            view.playSoundEffect(viewEffect)
            true
        }.getOrDefault(false)
        if (!playedViaView) {
            val am = view.context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            runCatching { am.playSoundEffect(audioFx, 0.72f) }
        }
    }

    private fun playConfirmSound(view: View?) {
        if (view == null) return
        val now = SystemClock.uptimeMillis()
        if (now - lastClickSoundMs < MIN_CLICK_SOUND_INTERVAL_MS) return
        lastClickSoundMs = now
        val playedViaView = runCatching {
            view.playSoundEffect(SoundEffectConstants.CLICK)
            true
        }.getOrDefault(false)
        if (!playedViaView) {
            val am = view.context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            runCatching { am.playSoundEffect(AudioManager.FX_KEY_CLICK, 0.80f) }
        }
    }
}
