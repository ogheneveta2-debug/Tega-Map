package com.example.services

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

data class RecordedVoiceClip(
    val dataUrl: String,
    val durationMs: Long
)

class VoiceClipRecorder(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startTimeMs: Long = 0L

    fun start(): Result<Unit> = runCatching {
        cancel()
        val file = File(context.cacheDir, "voice_msg_${System.currentTimeMillis()}.m4a")
        outputFile = file
        val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
        mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        mediaRecorder.setAudioSamplingRate(16000)
        mediaRecorder.setAudioEncodingBitRate(24000)
        mediaRecorder.setAudioChannels(1)
        mediaRecorder.setMaxDuration(25_000)
        mediaRecorder.setOutputFile(file.absolutePath)
        mediaRecorder.prepare()
        mediaRecorder.start()
        recorder = mediaRecorder
        startTimeMs = System.currentTimeMillis()
    }

    fun stopAndEncode(): Result<RecordedVoiceClip> = runCatching {
        val active = recorder ?: error("No active voice recording.")
        val file = outputFile ?: error("Missing audio output file.")
        val elapsedMs = (System.currentTimeMillis() - startTimeMs).coerceIn(400L, 120_000L)
        runCatching { active.stop() }
        runCatching { active.release() }
        recorder = null

        val bytes = file.readBytes()
        runCatching { file.delete() }
        outputFile = null

        require(bytes.isNotEmpty()) { "Recorded audio clip was empty." }
        val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
        val dataUrl = "data:audio/mp4;base64,$encoded"
        require(dataUrl.length <= 178_000) { "Voice clip exceeded 180 KB limit. Try a shorter message." }
        RecordedVoiceClip(dataUrl = dataUrl, durationMs = elapsedMs)
    }

    fun cancel() {
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        runCatching { outputFile?.delete() }
        outputFile = null
    }
}

class VoiceClipPlayer(private val context: Context) {

    private var mediaPlayer: MediaPlayer? = null
    private var tempFile: File? = null

    private val _playingMessageId = MutableStateFlow<String?>(null)
    val playingMessageId: StateFlow<String?> = _playingMessageId.asStateFlow()

    fun togglePlay(messageId: String, audioDataUrl: String) {
        if (_playingMessageId.value == messageId) {
            stop()
            return
        }
        stop()
        runCatching {
            val base64Part = audioDataUrl.substringAfter("base64,", "")
            require(base64Part.isNotBlank()) { "Invalid audio data" }
            val bytes = Base64.decode(base64Part, Base64.DEFAULT)
            val cache = File(context.cacheDir, "play_voice_${messageId.take(16)}.m4a")
            cache.writeBytes(bytes)
            tempFile = cache

            val player = MediaPlayer().apply {
                setDataSource(cache.absolutePath)
                setOnCompletionListener {
                    stop()
                }
                setOnErrorListener { _, _, _ ->
                    stop()
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = player
            _playingMessageId.value = messageId
        }.onFailure {
            stop()
        }
    }

    fun stop() {
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        runCatching { tempFile?.delete() }
        tempFile = null
        _playingMessageId.value = null
    }
}
