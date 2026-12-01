package com.example.utils

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import java.io.File

class VoiceRecorderPlayer(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null
    private var currentOutputFile: File? = null
    private var recordStartTimeMillis: Long = 0L

    fun startRecording(): Result<File> {
        return try {
            stopRecording()
            val file = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(96000)
                setAudioSamplingRate(44100)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = mr
            currentOutputFile = file
            recordStartTimeMillis = System.currentTimeMillis()
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun stopRecording(): Pair<File?, Long> {
        val durationSec = ((System.currentTimeMillis() - recordStartTimeMillis) / 1000L).coerceAtLeast(1L)
        try {
            recorder?.apply {
                stop()
                release()
            }
        } catch (_: Exception) {
            recorder?.release()
        }
        recorder = null
        val file = currentOutputFile
        currentOutputFile = null
        return file to durationSec
    }

    fun playUrl(url: String, onCompletion: () -> Unit, onError: (String) -> Unit) {
        stopPlayback()
        try {
            player = MediaPlayer().apply {
                setDataSource(url)
                setOnPreparedListener { it.start() }
                setOnCompletionListener {
                    stopPlayback()
                    onCompletion()
                }
                setOnErrorListener { _, _, _ ->
                    stopPlayback()
                    onError("Unable to play audio note")
                    true
                }
                prepareAsync()
            }
        } catch (e: Exception) {
            stopPlayback()
            onError(e.localizedMessage ?: "Audio playback failed")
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
}
