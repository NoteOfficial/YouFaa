package com.tkofficial.youfaa.player

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build

/**
 * Manages AudioManager focus without blocking playback when the platform audio HAL returns
 * AUDIOFOCUS_REQUEST_FAILED (e.g., headless or restricted emulator audio sessions).
 */
class YouFaaAudioFocusHelper(
    context: Context,
    private val onPauseRequested: () -> Unit,
    private val onResumeRequested: () -> Unit,
    private val onDuckChanged: (Boolean) -> Unit,
) {
    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var focusRequest: AudioFocusRequest? = null
    private var hasGrantedFocus = false
    private var pausedOnTransientLoss = false

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                onDuckChanged(false)
                if (pausedOnTransientLoss) {
                    pausedOnTransientLoss = false
                    onResumeRequested()
                }
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                hasGrantedFocus = false
                pausedOnTransientLoss = false
                onDuckChanged(false)
                onPauseRequested()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                pausedOnTransientLoss = true
                onDuckChanged(false)
                onPauseRequested()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                onDuckChanged(true)
            }
        }
    }

    fun requestFocus() {
        val manager = audioManager ?: return
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build(),
                )
                .setAcceptsDelayedFocusGain(true)
                .setOnAudioFocusChangeListener(focusChangeListener)
                .build()
                .also { focusRequest = it }
            manager.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            manager.requestAudioFocus(
                focusChangeListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN,
            )
        }
        hasGrantedFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        pausedOnTransientLoss = false
    }

    fun abandonFocus() {
        pausedOnTransientLoss = false
        onDuckChanged(false)
        if (!hasGrantedFocus) return
        hasGrantedFocus = false
        val manager = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { manager.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            manager.abandonAudioFocus(focusChangeListener)
        }
    }
}
