package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioPlaybackState
import com.example.audio.AudioPlayerController
import com.example.data.model.ArtistProfile
import com.example.data.model.CoverPreset
import com.example.data.model.FeedbackReaction
import com.example.data.model.ListenerFeedback
import com.example.data.model.Song
import com.example.data.model.SongStatus
import com.example.data.model.UiState
import com.example.data.repository.BingwaRepository
import com.example.share.PromoShareHelper
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class StudioViewModel(
    private val repository: BingwaRepository,
    val currentUserId: String
) : ViewModel() {

    private val audioController = AudioPlayerController(viewModelScope)
    val playbackState: StateFlow<AudioPlaybackState> = audioController.playbackState

    private val _selectedSongId = MutableStateFlow<String?>(null)
    val selectedSongId: StateFlow<String?> = _selectedSongId.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    val songsState: StateFlow<UiState<List<Song>>> = repository.observeSongs(currentUserId)
        .map<List<Song>, UiState<List<Song>>> { list ->
            val currentSelected = _selectedSongId.value
            if (list.isNotEmpty() && (currentSelected == null || list.none { it.id == currentSelected })) {
                _selectedSongId.value = list.first().id
            } else if (list.isEmpty()) {
                _selectedSongId.value = null
            }
            UiState.Success(list)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing songs", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Impossible de charger vos chansons."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val artistProfile: StateFlow<ArtistProfile?> = repository.observeArtistProfile(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing artist profile", firestoreError ?: error)
            emit(null)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedSongFeedbackState: StateFlow<UiState<List<ListenerFeedback>>> = _selectedSongId
        .flatMapLatest { songId ->
            if (songId.isNullOrBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeFeedback(currentUserId, songId)
                    .map<List<ListenerFeedback>, UiState<List<ListenerFeedback>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w(TAG, "Error observing feedback", rootError)
                        emit(UiState.Error(rootError.localizedMessage ?: "Erreur lors du chargement des retours."))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    fun selectSong(songId: String) {
        _selectedSongId.value = songId
    }

    fun togglePlayPause(context: Context, song: Song) {
        audioController.togglePlayPause(
            context = context,
            songId = song.id,
            audioUriString = song.localAudioUri,
            onNewPlayStarted = {
                viewModelScope.launch {
                    repository.recordPlay(song.id)
                }
            }
        )
    }

    fun seekTo(positionMs: Long) {
        audioController.seekTo(positionMs)
    }

    fun clearPlaybackError() {
        audioController.clearError()
    }

    fun releaseAudio() {
        audioController.releasePlayer()
    }

    fun saveSong(
        editingSongId: String?,
        title: String,
        artistName: String,
        genre: String,
        promoMessage: String,
        shareLink: String,
        coverPreset: CoverPreset,
        localCoverUri: String,
        localAudioUri: String,
        audioFileName: String,
        durationMs: Long,
        status: SongStatus,
        onSaved: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = if (editingSongId.isNullOrBlank()) {
                repository.createSong(
                    title = title,
                    artistName = artistName,
                    genre = genre,
                    promoMessage = promoMessage,
                    shareLink = shareLink,
                    coverPreset = coverPreset,
                    localCoverUri = localCoverUri,
                    localAudioUri = localAudioUri,
                    audioFileName = audioFileName,
                    durationMs = durationMs,
                    status = status
                )
            } else {
                repository.updateSong(
                    songId = editingSongId,
                    title = title,
                    artistName = artistName,
                    genre = genre,
                    promoMessage = promoMessage,
                    shareLink = shareLink,
                    coverPreset = coverPreset,
                    localCoverUri = localCoverUri,
                    localAudioUri = localAudioUri,
                    audioFileName = audioFileName,
                    durationMs = durationMs,
                    status = status
                ).map { editingSongId }
            }
            _isBusy.value = false
            result.onSuccess { savedId ->
                _selectedSongId.value = savedId
                _events.tryEmit(
                    if (editingSongId.isNullOrBlank()) "Chanson ajoutée à votre plateforme musicale !"
                    else "Chanson mise à jour."
                )
                onSaved(savedId)
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Échec de l'enregistrement.")
            }
        }
    }

    fun deleteSong(song: Song, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            if (playbackState.value.activeSongId == song.id) {
                audioController.releasePlayer()
            }
            val res = repository.deleteSong(song.id)
            _isBusy.value = false
            res.onSuccess {
                _events.tryEmit("« ${song.title} » supprimée.")
                onDeleted()
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Impossible de supprimer la chanson.")
            }
        }
    }

    fun sharePromoCard(context: Context, song: Song) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = PromoShareHelper.sharePromoCard(context, song)
            _isBusy.value = false
            res.onSuccess {
                repository.recordShare(song.id)
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Impossible de générer la carte promo.")
            }
        }
    }

    fun shareAudioFile(context: Context, song: Song) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = PromoShareHelper.shareAudioFile(context, song)
            _isBusy.value = false
            res.onSuccess {
                repository.recordShare(song.id)
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Impossible de partager le fichier audio.")
            }
        }
    }

    fun shareTextAndLink(context: Context, song: Song) {
        viewModelScope.launch {
            try {
                PromoShareHelper.shareTextAndLink(context, song)
                repository.recordShare(song.id)
            } catch (err: Exception) {
                _events.tryEmit(err.localizedMessage ?: "Partage impossible.")
            }
        }
    }

    fun addFeedback(
        songId: String,
        listenerName: String,
        channel: String,
        reaction: FeedbackReaction,
        comment: String,
        rating: Int,
        onAdded: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.addFeedback(
                songId = songId,
                listenerName = listenerName,
                channel = channel,
                reaction = reaction,
                comment = comment,
                rating = rating
            )
            _isBusy.value = false
            res.onSuccess {
                _events.tryEmit("Retour d'écoute enregistré !")
                onAdded()
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Impossible d'enregistrer le retour.")
            }
        }
    }

    fun deleteFeedback(songId: String, feedbackId: String) {
        viewModelScope.launch {
            val res = repository.deleteFeedback(songId, feedbackId)
            res.onSuccess {
                _events.tryEmit("Retour supprimé.")
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Suppression impossible.")
            }
        }
    }

    fun saveArtistProfile(
        stageName: String,
        bio: String,
        defaultShareTagline: String,
        avatarUri: String,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.upsertArtistProfile(
                stageName = stageName,
                bio = bio,
                defaultShareTagline = defaultShareTagline,
                avatarUri = avatarUri
            )
            _isBusy.value = false
            res.onSuccess {
                _events.tryEmit("Profil artiste mis à jour.")
                onSaved()
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Erreur lors de la sauvegarde du profil.")
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        audioController.releasePlayer()
    }

    private companion object {
        const val TAG = "StudioVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
