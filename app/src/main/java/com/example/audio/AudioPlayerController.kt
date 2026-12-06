package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp
import kotlin.math.sin

data class AudioPlaybackState(
    val activeSongId: String? = null,
    val activeUri: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val errorMessage: String? = null
)

data class AudioMetadata(
    val fileName: String,
    val durationMs: Long
)

class AudioPlayerController(private val scope: CoroutineScope) {
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    private val _playbackState = MutableStateFlow(AudioPlaybackState())
    val playbackState: StateFlow<AudioPlaybackState> = _playbackState.asStateFlow()

    fun togglePlayPause(
        context: Context,
        songId: String,
        audioUriString: String,
        onNewPlayStarted: () -> Unit = {}
    ) {
        if (audioUriString.isBlank()) {
            _playbackState.update {
                it.copy(errorMessage = "Aucun fichier audio associé à ce morceau.")
            }
            return
        }

        val current = _playbackState.value
        val player = mediaPlayer
        if (current.activeSongId == songId && current.activeUri == audioUriString && player != null) {
            try {
                if (player.isPlaying) {
                    player.pause()
                    stopProgressPolling()
                    _playbackState.update { it.copy(isPlaying = false, errorMessage = null) }
                } else {
                    player.start()
                    startProgressPolling()
                    _playbackState.update { it.copy(isPlaying = true, errorMessage = null) }
                }
                return
            } catch (_: IllegalStateException) {
                releasePlayer()
            }
        }

        playUri(context, songId, audioUriString, onNewPlayStarted)
    }

    private fun playUri(
        context: Context,
        songId: String,
        audioUriString: String,
        onNewPlayStarted: () -> Unit
    ) {
        releasePlayer()
        val uri = Uri.parse(audioUriString)
        val mp = MediaPlayer()
        try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            mp.setDataSource(context.applicationContext, uri)
            mp.setOnPreparedListener { prepared ->
                val dur = prepared.duration.toLong().coerceAtLeast(0L)
                prepared.start()
                _playbackState.value = AudioPlaybackState(
                    activeSongId = songId,
                    activeUri = audioUriString,
                    isPlaying = true,
                    positionMs = 0L,
                    durationMs = dur,
                    errorMessage = null
                )
                startProgressPolling()
                onNewPlayStarted()
            }
            mp.setOnCompletionListener {
                stopProgressPolling()
                _playbackState.update {
                    it.copy(isPlaying = false, positionMs = it.durationMs)
                }
            }
            mp.setOnErrorListener { _, _, _ ->
                stopProgressPolling()
                _playbackState.update {
                    it.copy(
                        isPlaying = false,
                        errorMessage = "Impossible de lire ce fichier audio."
                    )
                }
                true
            }
            mediaPlayer = mp
            mp.prepareAsync()
        } catch (e: Exception) {
            mp.release()
            mediaPlayer = null
            _playbackState.value = AudioPlaybackState(
                activeSongId = songId,
                activeUri = audioUriString,
                isPlaying = false,
                errorMessage = e.localizedMessage ?: "Fichier audio inaccessible sur cet appareil."
            )
        }
    }

    fun seekTo(positionMs: Long) {
        val player = mediaPlayer ?: return
        try {
            val target = positionMs.coerceIn(0L, _playbackState.value.durationMs.coerceAtLeast(0L))
            player.seekTo(target.toInt())
            _playbackState.update { it.copy(positionMs = target) }
        } catch (_: IllegalStateException) {
        }
    }

    fun clearError() {
        _playbackState.update { it.copy(errorMessage = null) }
    }

    private fun startProgressPolling() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val player = mediaPlayer
                if (player != null) {
                    try {
                        if (player.isPlaying) {
                            _playbackState.update {
                                it.copy(
                                    positionMs = player.currentPosition.toLong().coerceAtLeast(0L),
                                    durationMs = player.duration.toLong().coerceAtLeast(it.durationMs)
                                )
                            }
                        }
                    } catch (_: IllegalStateException) {
                    }
                }
                delay(200L)
            }
        }
    }

    private fun stopProgressPolling() {
        progressJob?.cancel()
        progressJob = null
    }

    fun releasePlayer() {
        stopProgressPolling()
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        _playbackState.value = AudioPlaybackState()
    }

    companion object {
        fun extractAudioMetadata(context: Context, uri: Uri): AudioMetadata {
            var fileName = "morceau_audio"
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0 && cursor.moveToFirst()) {
                    fileName = cursor.getString(nameIndex) ?: fileName
                }
            }
            var durationMs = 0L
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val durStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                durationMs = durStr?.toLongOrNull() ?: 0L
            } catch (_: Exception) {
            } finally {
                try {
                    retriever.release()
                } catch (_: Exception) {
                }
            }
            return AudioMetadata(fileName = fileName, durationMs = durationMs)
        }

        /**
         * Generates a warm plucked acoustic guitar chord progression WAV file inside app cache
         * so artists can test playback and sharing even on a device without local audio files.
         */
        suspend fun createAcousticPreviewWav(context: Context): Pair<Uri, AudioMetadata> =
            withContext(Dispatchers.IO) {
                val dir = File(context.cacheDir, "shared_audio").apply { mkdirs() }
                val file = File(dir, "bingwa_apercu_guitare.wav")
                val sampleRate = 22050
                val durationSeconds = 8
                val numSamples = sampleRate * durationSeconds
                val pcm = ShortArray(numSamples)

                // Warm Afro-acoustic progression: Am9 -> Fmaj7 -> C -> G
                val chords = listOf(
                    listOf(220.0, 261.63, 329.63, 493.88),
                    listOf(174.61, 220.0, 261.63, 329.63),
                    listOf(261.63, 329.63, 392.00, 493.88),
                    listOf(196.00, 246.94, 293.66, 392.00)
                )
                val samplesPerChord = numSamples / chords.size

                for (i in 0 until numSamples) {
                    val chordIdx = (i / samplesPerChord).coerceIn(0, chords.lastIndex)
                    val localSample = i % samplesPerChord
                    val tLocal = localSample.toDouble() / sampleRate
                    val chord = chords[chordIdx]
                    var sampleSum = 0.0
                    chord.forEachIndexed { noteIdx, freq ->
                        val strumOffset = noteIdx * 0.045
                        if (tLocal >= strumOffset) {
                            val t = tLocal - strumOffset
                            val envelope = exp(-2.4 * t) * (1.0 - exp(-90.0 * t))
                            val tone = sin(2.0 * Math.PI * freq * t) +
                                0.35 * sin(4.0 * Math.PI * freq * t) +
                                0.12 * sin(6.0 * Math.PI * freq * t)
                            sampleSum += tone * envelope
                        }
                    }
                    val normalized = (sampleSum / chord.size * 0.65).coerceIn(-0.95, 0.95)
                    pcm[i] = (normalized * Short.MAX_VALUE).toInt().toShort()
                }

                writeWavFile(file, pcm, sampleRate)
                val uri = Uri.fromFile(file)
                uri to AudioMetadata(
                    fileName = "bingwa_apercu_guitare.wav",
                    durationMs = durationSeconds * 1000L
                )
            }

        private fun writeWavFile(file: File, pcm: ShortArray, sampleRate: Int) {
            val dataSize = pcm.size * 2
            val byteRate = sampleRate * 2
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray())
                putInt(36 + dataSize)
                put("WAVE".toByteArray())
                put("fmt ".toByteArray())
                putInt(16)
                putShort(1)
                putShort(1)
                putInt(sampleRate)
                putInt(byteRate)
                putShort(2)
                putShort(16)
                put("data".toByteArray())
                putInt(dataSize)
            }
            FileOutputStream(file).use { out ->
                out.write(header.array())
                val audioBytes = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
                for (s in pcm) audioBytes.putShort(s)
                out.write(audioBytes.array())
            }
        }
    }
}

fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSeconds = ms / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}
