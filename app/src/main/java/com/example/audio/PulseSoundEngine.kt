package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

enum class NotificationTone(val code: String, val rawResId: Int, val channelId: String) {
    HORIZON("horizon", R.raw.tone_horizon, "pulsechat_default"),
    CRYSTAL("crystal", R.raw.tone_crystal, "pulsechat_msg_crystal"),
    BREEZE("breeze", R.raw.tone_breeze, "pulsechat_msg_breeze"),
    PULSE("pulse", R.raw.tone_pulse, "pulsechat_msg_pulse");

    companion object {
        fun fromCode(code: String?): NotificationTone =
            entries.firstOrNull { it.code == code } ?: HORIZON
    }
}

enum class RingtoneOption(val code: String, val rawResId: Int) {
    HORIZON("horizon_ring", R.raw.ring_horizon),
    AURORA("aurora_ring", R.raw.ring_aurora),
    MODERN("modern_ring", R.raw.ring_modern);

    companion object {
        fun fromCode(code: String?): RingtoneOption =
            entries.firstOrNull { it.code == code } ?: HORIZON
    }
}

/**
 * Low-latency programmatic UI sound effects (AudioTrack PCM), custom modern notification
 * tones, looping incoming call ringtones (MediaPlayer), and gentle vibration patterns.
 */
object PulseSoundEngine {
    private const val SAMPLE_RATE = 22050
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    var soundEffectsMuted: Boolean = false

    @Volatile
    var vibrationEnabled: Boolean = true

    @Volatile
    var selectedNotificationTone: NotificationTone = NotificationTone.HORIZON

    @Volatile
    var selectedRingtone: RingtoneOption = RingtoneOption.HORIZON

    private var ringtonePlayer: MediaPlayer? = null
    private var previewPlayer: MediaPlayer? = null

    fun playClick() {
        if (soundEffectsMuted) return
        playNotesAsync(listOf(Triple(0f, 0.045f, 680f)), masterVolume = 0.14f)
    }

    fun playSendMessage() {
        if (soundEffectsMuted) return
        playNotesAsync(
            listOf(
                Triple(0f, 0.09f, 523.25f),
                Triple(0.055f, 0.14f, 783.99f),
            ),
            masterVolume = 0.20f,
        )
    }

    fun playReceiveMessage(context: Context) {
        if (!soundEffectsMuted) {
            playToneRes(context, selectedNotificationTone.rawResId, volume = 0.45f)
        }
        vibrateShort(context)
    }

    fun playOpenChat() {
        if (soundEffectsMuted) return
        playNotesAsync(
            listOf(
                Triple(0f, 0.07f, 440f),
                Triple(0.045f, 0.11f, 587.33f),
            ),
            masterVolume = 0.15f,
        )
    }

    fun playAcceptFriend() {
        if (!soundEffectsMuted) {
            playNotesAsync(
                listOf(
                    Triple(0f, 0.10f, 523.25f),
                    Triple(0.07f, 0.10f, 659.25f),
                    Triple(0.14f, 0.22f, 783.99f),
                ),
                masterVolume = 0.22f,
            )
        }
        // Subtle tactile confirmation
    }

    fun playDeclineFriend() {
        if (soundEffectsMuted) return
        playNotesAsync(
            listOf(
                Triple(0f, 0.11f, 392f),
                Triple(0.08f, 0.16f, 311.13f),
            ),
            masterVolume = 0.18f,
        )
    }

    fun previewNotificationTone(context: Context, tone: NotificationTone) {
        stopPreview()
        playToneRes(context, tone.rawResId, volume = 0.55f)
    }

    fun previewRingtone(context: Context, ringtone: RingtoneOption) {
        stopPreview()
        try {
            val mp = MediaPlayer.create(context.applicationContext, ringtone.rawResId) ?: return
            mp.setVolume(0.55f, 0.55f)
            mp.isLooping = false
            mp.setOnCompletionListener {
                it.release()
                if (previewPlayer === it) previewPlayer = null
            }
            previewPlayer = mp
            mp.start()
        } catch (_: Exception) {
        }
    }

    fun stopPreview() {
        try {
            previewPlayer?.stop()
            previewPlayer?.release()
        } catch (_: Exception) {
        }
        previewPlayer = null
    }

    fun startIncomingCallRingtone(context: Context) {
        stopIncomingCallRingtone()
        if (!soundEffectsMuted) {
            try {
                val mp = MediaPlayer.create(context.applicationContext, selectedRingtone.rawResId)
                if (mp != null) {
                    mp.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    mp.isLooping = true
                    mp.setVolume(0.75f, 0.75f)
                    mp.start()
                    ringtonePlayer = mp
                }
            } catch (_: Exception) {
            }
        }
        startRepeatingCallVibration(context)
    }

    fun stopIncomingCallRingtone(context: Context? = null) {
        try {
            ringtonePlayer?.stop()
            ringtonePlayer?.release()
        } catch (_: Exception) {
        }
        ringtonePlayer = null
        if (context != null) {
            stopVibration(context)
        }
    }

    fun vibrateShort(context: Context) {
        if (!vibrationEnabled) return
        val vibrator = getVibrator(context) ?: return
        try {
            val pattern = longArrayOf(0, 120, 70, 100)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, -1)
            }
        } catch (_: Exception) {
        }
    }

    private fun startRepeatingCallVibration(context: Context) {
        if (!vibrationEnabled) return
        val vibrator = getVibrator(context) ?: return
        try {
            val pattern = longArrayOf(0, 600, 500, 600, 900)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, 0)
            }
        } catch (_: Exception) {
        }
    }

    private fun stopVibration(context: Context) {
        try {
            getVibrator(context)?.cancel()
        } catch (_: Exception) {
        }
    }

    private fun getVibrator(context: Context): Vibrator? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun playToneRes(context: Context, resId: Int, volume: Float) {
        stopPreview()
        try {
            val mp = MediaPlayer.create(context.applicationContext, resId) ?: return
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            mp.setVolume(volume, volume)
            mp.setOnCompletionListener {
                it.release()
                if (previewPlayer === it) previewPlayer = null
            }
            previewPlayer = mp
            mp.start()
        } catch (_: Exception) {
        }
    }

    /**
     * Synthesizes soft harmonic sine-wave UI chimes in PCM16 on a background thread.
     * Triple(startSec, durationSec, freqHz)
     */
    private fun playNotesAsync(notes: List<Triple<Float, Float, Float>>, masterVolume: Float) {
        scope.launch {
            try {
                val totalSec = notes.maxOfOrNull { it.first + it.second } ?: 0.2f
                val totalSamples = (totalSec * SAMPLE_RATE).toInt().coerceAtLeast(1)
                val mix = FloatArray(totalSamples)

                for ((startSec, durSec, freq) in notes) {
                    val startIdx = (startSec * SAMPLE_RATE).toInt()
                    val length = (durSec * SAMPLE_RATE).toInt()
                    for (i in 0 until length) {
                        val idx = startIdx + i
                        if (idx >= totalSamples) break
                        val t = i.toFloat() / SAMPLE_RATE
                        val att = min(1f, t / 0.008f)
                        val env = att * exp(-4.8f * t / durSec.coerceAtLeast(0.03f))
                        val wave = sin(2.0 * PI * freq * t).toFloat() +
                            0.22f * sin(4.0 * PI * freq * t).toFloat()
                        mix[idx] += env * wave * masterVolume
                    }
                }

                val pcm = ShortArray(totalSamples) { i ->
                    val s = mix[i].coerceIn(-1f, 1f)
                    (s * Short.MAX_VALUE).toInt().toShort()
                }

                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                track.write(pcm, 0, pcm.size)
                track.play()
                val sleepMs = ((totalSec * 1000).toLong() + 120L).coerceAtLeast(120L)
                Thread.sleep(sleepMs)
                track.release()
            } catch (_: Exception) {
            }
        }
    }
}
