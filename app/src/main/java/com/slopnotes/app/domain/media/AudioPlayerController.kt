package com.slopnotes.app.domain.media

import android.media.MediaPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class AudioPlaybackState(
    val activePath: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1.0f,
)

/**
 * Shared single-track `MediaPlayer` controller so starting one voice note automatically pauses/replaces
 * any previously playing one. Supports seek and `1x` -> `1.5x` -> `2x` playback speed.
 */
class AudioPlayerController(private val scope: CoroutineScope) {
    private var player: MediaPlayer? = null
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(AudioPlaybackState())
    val state: StateFlow<AudioPlaybackState> = _state.asStateFlow()

    fun togglePlay(localPath: String, file: File) {
        val current = _state.value
        val activePlayer = player
        if (current.activePath == localPath && activePlayer != null) {
            if (current.isPlaying) {
                runCatching { activePlayer.pause() }
                stopProgressLoop()
                _state.value = current.copy(isPlaying = false)
            } else {
                applySpeed(activePlayer, current.speed)
                runCatching { activePlayer.start() }
                _state.value = current.copy(isPlaying = true)
                startProgressLoop()
            }
            return
        }

        stop()
        if (!file.exists() || file.length() <= 0L) return

        val nextPlayer = MediaPlayer()
        try {
            nextPlayer.setDataSource(file.absolutePath)
            nextPlayer.prepare()
            val duration = nextPlayer.duration.toLong().coerceAtLeast(0L)
            nextPlayer.setOnCompletionListener {
                stopProgressLoop()
                _state.value = _state.value.copy(isPlaying = false, positionMs = 0L)
                runCatching { nextPlayer.seekTo(0) }
            }
            nextPlayer.setOnErrorListener { _, _, _ ->
                stop()
                true
            }
            val speed = _state.value.speed
            applySpeed(nextPlayer, speed)
            nextPlayer.start()
            player = nextPlayer
            _state.value = AudioPlaybackState(
                activePath = localPath,
                isPlaying = true,
                positionMs = 0L,
                durationMs = duration,
                speed = speed,
            )
            startProgressLoop()
        } catch (_: Exception) {
            runCatching { nextPlayer.release() }
            stop()
        }
    }

    fun seekTo(localPath: String, positionMs: Long) {
        val current = _state.value
        val activePlayer = player
        if (current.activePath != localPath || activePlayer == null) return
        val clamped = positionMs.coerceIn(0L, current.durationMs.coerceAtLeast(0L))
        runCatching { activePlayer.seekTo(clamped.toInt()) }
        _state.value = current.copy(positionMs = clamped)
    }

    fun cycleSpeed() {
        val current = _state.value
        val nextSpeed = when {
            current.speed < 1.25f -> 1.5f
            current.speed < 1.75f -> 2.0f
            else -> 1.0f
        }
        _state.value = current.copy(speed = nextSpeed)
        val activePlayer = player
        if (activePlayer != null && current.isPlaying) {
            applySpeed(activePlayer, nextSpeed)
        }
    }

    fun stopIfPlaying(localPath: String) {
        if (_state.value.activePath == localPath) {
            stop()
        }
    }

    fun stop() {
        stopProgressLoop()
        val old = player
        player = null
        if (old != null) {
            runCatching {
                if (old.isPlaying) old.stop()
            }
            runCatching { old.reset() }
            runCatching { old.release() }
        }
        val keepSpeed = _state.value.speed
        _state.value = AudioPlaybackState(speed = keepSpeed)
    }

    private fun applySpeed(mediaPlayer: MediaPlayer, speed: Float) {
        runCatching {
            val params = mediaPlayer.playbackParams
            params.speed = speed
            mediaPlayer.playbackParams = params
        }
    }

    private fun startProgressLoop() {
        stopProgressLoop()
        progressJob = scope.launch {
            while (isActive) {
                val activePlayer = player ?: break
                val playing = runCatching { activePlayer.isPlaying }.getOrDefault(false)
                if (!playing) break
                val pos = runCatching { activePlayer.currentPosition.toLong() }.getOrDefault(0L)
                _state.value = _state.value.copy(positionMs = pos.coerceAtLeast(0L))
                delay(PROGRESS_POLL_MS)
            }
        }
    }

    private fun stopProgressLoop() {
        progressJob?.cancel()
        progressJob = null
    }

    private companion object {
        const val PROGRESS_POLL_MS = 100L
    }
}
