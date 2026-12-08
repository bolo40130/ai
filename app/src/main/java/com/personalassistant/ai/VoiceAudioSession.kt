package com.personalassistant.ai

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Owns the transient voice-capture audio focus and optional platform audio effects.
 * Effects are attached to the AudioRecord session and are always released with focus.
 */
internal class VoiceAudioSession(
    context: Context,
    private val onFocusLost: () -> Unit
) : AutoCloseable {
    private val audioManager = context.applicationContext.getSystemService(AudioManager::class.java)
    private val closed = AtomicBoolean(false)
    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        // AudioManager may deliver a queued focus callback after close(). Ignore it
        // so an old capture session cannot stop a newer recording turn.
        if (!closed.get() && (
            change == AudioManager.AUDIOFOCUS_LOSS ||
                change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT ||
                change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK
            )
        ) {
            onFocusLost()
        }
    }
    private var focusRequest: AudioFocusRequest? = null
    private var legacyFocusRequested = false
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var automaticGainControl: AutomaticGainControl? = null

    /** Returns false when another app prevents this capture session from taking focus. */
    fun acquire(): Boolean {
        if (closed.get()) return false
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setOnAudioFocusChangeListener(focusListener)
                .setWillPauseWhenDucked(true)
                .build()
            focusRequest = request
            audioManager.requestAudioFocus(request)
        } else {
            audioManager.requestAudioFocus(
                focusListener,
                AudioManager.STREAM_VOICE_CALL,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE
            ).also { legacyFocusRequested = it == AudioManager.AUDIOFOCUS_REQUEST_GRANTED }
        }
        return result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    /** Enables supported system effects; unsupported effects are simply omitted. */
    fun attachEffects(audioSessionId: Int) {
        if (closed.get() || audioSessionId <= 0) return
        if (AcousticEchoCanceler.isAvailable()) {
            echoCanceler = runCatching { AcousticEchoCanceler.create(audioSessionId) }
                .getOrNull()?.also { effect -> runCatching { effect.enabled = true } }
        }
        if (NoiseSuppressor.isAvailable()) {
            noiseSuppressor = runCatching { NoiseSuppressor.create(audioSessionId) }
                .getOrNull()?.also { effect -> runCatching { effect.enabled = true } }
        }
        if (AutomaticGainControl.isAvailable()) {
            automaticGainControl = runCatching { AutomaticGainControl.create(audioSessionId) }
                .getOrNull()?.also { effect -> runCatching { effect.enabled = true } }
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        listOfNotNull(echoCanceler, noiseSuppressor, automaticGainControl).forEach { effect ->
            runCatching { effect.enabled = false }
            runCatching { effect.release() }
        }
        echoCanceler = null
        noiseSuppressor = null
        automaticGainControl = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { runCatching { audioManager.abandonAudioFocusRequest(it) } }
            focusRequest = null
        } else if (legacyFocusRequested) {
            runCatching { audioManager.abandonAudioFocus(focusListener) }
            legacyFocusRequested = false
        }
    }
}
