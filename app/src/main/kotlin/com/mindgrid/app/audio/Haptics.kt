package com.mindgrid.app.audio

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.HapticFeedbackConstants
import android.view.View

enum class Feedback { TAP, STEP, CONNECT, ERROR, PLACE, REMOVE, WIN, HINT, UNDO }

/** Maps gameplay events to haptics and sound, honouring the user's settings. */
class FeedbackPlayer(context: Context, private val sound: SoundFx) {
    private val vibrator: Vibrator? = context.getSystemService(Vibrator::class.java)

    fun play(view: View?, event: Feedback, haptics: Boolean, sounds: Boolean, pitch: Float = 1f) {
        if (haptics) haptic(view, event)
        if (sounds) when (event) {
            Feedback.TAP -> sound.play(Sfx.TAP, 0.45f)
            Feedback.STEP -> sound.play(Sfx.STEP, 0.4f, pitch)
            Feedback.CONNECT -> sound.play(Sfx.CONNECT, 0.6f)
            Feedback.ERROR -> sound.play(Sfx.ERROR, 0.5f)
            Feedback.PLACE -> sound.play(Sfx.PLACE, 0.5f, pitch)
            Feedback.REMOVE -> sound.play(Sfx.TAP, 0.35f, 0.8f)
            Feedback.WIN -> sound.play(Sfx.WIN, 0.7f)
            Feedback.HINT -> sound.play(Sfx.HINT, 0.55f)
            Feedback.UNDO -> sound.play(Sfx.UNDO, 0.4f)
        }
    }

    private fun haptic(view: View?, event: Feedback) {
        when (event) {
            Feedback.WIN -> {
                val v = vibrator ?: return
                if (v.hasVibrator()) v.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK))
            }
            Feedback.ERROR -> view?.performHapticFeedback(
                if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS,
            )
            Feedback.CONNECT -> view?.performHapticFeedback(
                if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY,
            )
            Feedback.STEP -> view?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            else -> view?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }
}
