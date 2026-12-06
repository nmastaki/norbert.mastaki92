package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class ArtistProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val stageName: String = "",
    val bio: String = "",
    val defaultShareTagline: String = "",
    val avatarUri: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Song(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val artistName: String = "",
    val genre: String = "Afro-Acoustic",
    val promoMessage: String = "",
    val shareLink: String = "",
    val coverPreset: String = CoverPreset.ACOUSTIC.key,
    val localCoverUri: String = "",
    val localAudioUri: String = "",
    val audioFileName: String = "",
    val durationMs: Long = 0L,
    val shareCount: Long = 0L,
    val playCount: Long = 0L,
    val status: String = SongStatus.DRAFT.key,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ListenerFeedback(
    @DocumentId val id: String = "",
    val userId: String = "",
    val songId: String = "",
    val listenerName: String = "",
    val channel: String = "WhatsApp",
    val reaction: String = FeedbackReaction.FIRE.key,
    val comment: String = "",
    val rating: Long = 5L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class CoverPreset(val key: String, val label: String) {
    ACOUSTIC("acoustic", "Guitare Acoustique"),
    ELECTRIC("electric", "Guitare Électrique"),
    STUDIO("studio", "Console Live"),
    CUSTOM("custom", "Ma Photo");

    companion object {
        fun fromKey(raw: String): CoverPreset =
            entries.firstOrNull { it.key == raw } ?: ACOUSTIC
    }
}

enum class SongStatus(val key: String, val label: String) {
    DRAFT("draft", "Brouillon"),
    SHARED("shared", "Partagé");

    companion object {
        fun fromKey(raw: String): SongStatus =
            entries.firstOrNull { it.key == raw } ?: DRAFT
    }
}

enum class FeedbackReaction(val key: String, val emoji: String, val label: String) {
    FIRE("fire", "\uD83D\uDD25", "Coup de cœur"),
    HEART("heart", "\u2764\uFE0F", "Émouvant"),
    HEADPHONES("headphones", "\uD83C\uDFA7", "En boucle"),
    STAR("star", "\u2B50", "Tube assuré");

    companion object {
        fun fromKey(raw: String): FeedbackReaction =
            entries.firstOrNull { it.key == raw } ?: FIRE
    }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
