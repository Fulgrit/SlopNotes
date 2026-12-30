package com.slopnotes.app.domain.media

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import com.slopnotes.app.data.db.AttachmentType
import java.io.File

/**
 * Lightweight voice note recorder using the platform `MediaRecorder` (`MPEG_4` / `AAC`, 44.1 kHz,
 * 64 kbps mono `.m4a`). Safely cleans up partial/0-byte files on cancel or interruption.
 */
class VoiceRecorder(
    private val context: Context,
    private val mediaManager: MediaStorageManager,
) {
    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null
    private var startedAtMs: Long = 0L

    var isRecording: Boolean = false
        private set

    fun startRecording(): Boolean {
        if (isRecording) return true
        val outputFile = mediaManager.createVoiceRecordingFile()
        val instance = createRecorder()
        return try {
            instance.setAudioSource(MediaRecorder.AudioSource.MIC)
            instance.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            instance.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            instance.setAudioSamplingRate(SAMPLE_RATE_HZ)
            instance.setAudioEncodingBitRate(BIT_RATE_BPS)
            instance.setAudioChannels(CHANNELS_MONO)
            instance.setOutputFile(outputFile.absolutePath)
            instance.prepare()
            instance.start()

            recorder = instance
            currentFile = outputFile
            startedAtMs = System.currentTimeMillis()
            isRecording = true
            true
        } catch (_: Exception) {
            runCatching { instance.reset() }
            runCatching { instance.release() }
            outputFile.delete()
            recorder = null
            currentFile = null
            isRecording = false
            false
        }
    }

    /** Stops recording and returns the saved `.m4a` metadata, or `null` if recording failed or was empty. */
    fun stopRecording(): StoredMedia? {
        val activeRecorder = recorder
        val outputFile = currentFile
        val elapsedMs = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L)
        recorder = null
        currentFile = null
        isRecording = false

        if (activeRecorder == null || outputFile == null) {
            outputFile?.delete()
            return null
        }

        val stoppedCleanly = try {
            activeRecorder.stop()
            true
        } catch (_: Exception) {
            false
        } finally {
            runCatching { activeRecorder.reset() }
            runCatching { activeRecorder.release() }
        }

        if (!stoppedCleanly || !outputFile.exists() || outputFile.length() <= 0L) {
            outputFile.delete()
            return null
        }

        val durationMs = mediaManager.extractDurationMs(outputFile).takeIf { it > 0L } ?: elapsedMs
        return StoredMedia(
            localPath = mediaManager.relativePathFor(outputFile),
            mimeType = MIME_AUDIO_MP4,
            type = AttachmentType.AUDIO,
            displayName = outputFile.name,
            fileSizeBytes = outputFile.length(),
            durationMs = durationMs,
        )
    }

    /** Stops and releases the recorder and deletes the temporary file. */
    fun cancelRecording() {
        val activeRecorder = recorder
        val outputFile = currentFile
        recorder = null
        currentFile = null
        isRecording = false

        if (activeRecorder != null) {
            runCatching { activeRecorder.stop() }
            runCatching { activeRecorder.reset() }
            runCatching { activeRecorder.release() }
        }
        outputFile?.delete()
    }

    @Suppress("DEPRECATION")
    private fun createRecorder(): MediaRecorder =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            MediaRecorder()
        }

    private companion object {
        const val SAMPLE_RATE_HZ = 44_100
        const val BIT_RATE_BPS = 64_000
        const val CHANNELS_MONO = 1
        const val MIME_AUDIO_MP4 = "audio/mp4"
    }
}
