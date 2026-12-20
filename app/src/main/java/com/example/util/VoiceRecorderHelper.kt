package com.example.util

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.util.Base64
import java.io.File
import java.io.FileOutputStream

class VoiceRecorderHelper(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var player: MediaPlayer? = null

    fun startRecording(): Boolean {
        return try {
            stopRecording()
            val file = File(context.cacheDir, "media/voice_${System.currentTimeMillis()}.m4a").apply {
                parentFile?.mkdirs()
            }
            outputFile = file
            val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            rec.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(24_000)
                setAudioSamplingRate(16_000)
                setMaxDuration(15_000)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = rec
            true
        } catch (_: Exception) {
            releaseRecorder()
            false
        }
    }

    /** Stops recording and returns (base64, sizeBytes) or null if empty/too large. */
    fun stopRecording(): Pair<String, Long>? {
        val file = outputFile
        return try {
            recorder?.stop()
            releaseRecorder()
            if (file != null && file.exists() && file.length() > 100 && file.length() <= 340_000) {
                val bytes = file.readBytes()
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                file.delete()
                b64 to bytes.size.toLong()
            } else {
                file?.delete()
                null
            }
        } catch (_: Exception) {
            releaseRecorder()
            file?.delete()
            null
        }
    }

    fun cancelRecording() {
        releaseRecorder()
        outputFile?.delete()
        outputFile = null
    }

    fun playBase64Audio(base64: String, messageId: String, onFinished: () -> Unit) {
        try {
            stopPlayback()
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val temp = File(context.cacheDir, "media/play_$messageId.m4a").apply {
                parentFile?.mkdirs()
            }
            FileOutputStream(temp).use { it.write(bytes) }
            val mp = MediaPlayer().apply {
                setDataSource(temp.absolutePath)
                setOnCompletionListener {
                    stopPlayback()
                    onFinished()
                }
                prepare()
                start()
            }
            player = mp
        } catch (_: Exception) {
            stopPlayback()
            onFinished()
        }
    }

    fun stopPlayback() {
        try {
            player?.stop()
        } catch (_: Exception) {
        }
        try {
            player?.release()
        } catch (_: Exception) {
        }
        player = null
    }

    private fun releaseRecorder() {
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
    }

    fun release() {
        cancelRecording()
        stopPlayback()
    }
}
