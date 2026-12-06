package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.ArtistProfile
import com.example.data.model.CoverPreset
import com.example.data.model.FeedbackReaction
import com.example.data.model.ListenerFeedback
import com.example.data.model.Song
import com.example.data.model.SongStatus
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class BingwaRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Connexion Google requise avant d'accéder à votre plateforme musicale.")
    }

    fun observeArtistProfile(userId: String): Flow<ArtistProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Utilisateur incohérent." }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            ArtistProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertArtistProfile(
        stageName: String,
        bio: String,
        defaultShareTagline: String,
        avatarUri: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val cleanStageName = stageName.trim().ifBlank { "Artiste Bingwa" }.take(80)
            val cleanBio = bio.trim().take(300)
            val cleanTagline = defaultShareTagline.trim().take(200)
            val cleanAvatar = avatarUri.trim().take(500)

            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                docRef.update(
                    mapOf(
                        "stageName" to cleanStageName,
                        "bio" to cleanBio,
                        "defaultShareTagline" to cleanTagline,
                        "avatarUri" to cleanAvatar,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "stageName" to cleanStageName,
                        "bio" to cleanBio,
                        "defaultShareTagline" to cleanTagline,
                        "avatarUri" to cleanAvatar,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeSongs(userId: String): Flow<List<Song>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Utilisateur incohérent." }
        val path = "users/$uid/songs"
        emitAll(
            db.collection("users").document(uid).collection("songs")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Song::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createSong(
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
        status: SongStatus
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/songs"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(100)
            val cleanArtist = artistName.trim().take(80)
            val cleanGenre = genre.trim().ifBlank { "Afro-Acoustic" }.take(40)
            require(cleanTitle.isNotEmpty()) { "Le titre de la chanson est obligatoire." }
            require(cleanArtist.isNotEmpty()) { "Le nom de l'artiste est obligatoire." }

            val docRef = db.collection("users").document(uid).collection("songs").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "artistName" to cleanArtist,
                "genre" to cleanGenre,
                "promoMessage" to promoMessage.trim().take(400),
                "shareLink" to shareLink.trim().take(300),
                "coverPreset" to coverPreset.key,
                "localCoverUri" to localCoverUri.trim().take(500),
                "localAudioUri" to localAudioUri.trim().take(500),
                "audioFileName" to audioFileName.trim().take(180),
                "durationMs" to durationMs.coerceIn(0L, 86_400_000L),
                "shareCount" to 0L,
                "playCount" to 0L,
                "status" to status.key,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateSong(
        songId: String,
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
        status: SongStatus
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/songs/$songId"
        return try {
            val uid = requireUserId()
            require(songId.isNotBlank()) { "Identifiant de chanson invalide." }
            val cleanTitle = title.trim().take(100)
            val cleanArtist = artistName.trim().take(80)
            val cleanGenre = genre.trim().ifBlank { "Afro-Acoustic" }.take(40)
            require(cleanTitle.isNotEmpty()) { "Le titre de la chanson est obligatoire." }
            require(cleanArtist.isNotEmpty()) { "Le nom de l'artiste est obligatoire." }

            val docRef = db.collection("users").document(uid)
                .collection("songs").document(songId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "title" to cleanTitle,
                    "artistName" to cleanArtist,
                    "genre" to cleanGenre,
                    "promoMessage" to promoMessage.trim().take(400),
                    "shareLink" to shareLink.trim().take(300),
                    "coverPreset" to coverPreset.key,
                    "localCoverUri" to localCoverUri.trim().take(500),
                    "localAudioUri" to localAudioUri.trim().take(500),
                    "audioFileName" to audioFileName.trim().take(180),
                    "durationMs" to durationMs.coerceIn(0L, 86_400_000L),
                    "status" to status.key,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordShare(songId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/songs/$songId"
        return try {
            val uid = requireUserId()
            require(songId.isNotBlank()) { "Identifiant de chanson invalide." }
            val docRef = db.collection("users").document(uid)
                .collection("songs").document(songId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "shareCount" to FieldValue.increment(1L),
                    "status" to SongStatus.SHARED.key,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordPlay(songId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/songs/$songId"
        return try {
            val uid = requireUserId()
            require(songId.isNotBlank()) { "Identifiant de chanson invalide." }
            val docRef = db.collection("users").document(uid)
                .collection("songs").document(songId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "playCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSong(songId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/songs/$songId"
        return try {
            val uid = requireUserId()
            require(songId.isNotBlank()) { "Identifiant de chanson invalide." }
            val docRef = db.collection("users").document(uid)
                .collection("songs").document(songId)
            docPath = docRef.path
            // Delete feedback subcollection items first so no orphaned subdocs remain
            val feedbackDocs = docRef.collection("feedback").get().await()
            for (doc in feedbackDocs.documents) {
                doc.reference.delete().await()
            }
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeFeedback(userId: String, songId: String): Flow<List<ListenerFeedback>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Utilisateur incohérent." }
        require(songId.isNotBlank()) { "Identifiant de chanson invalide." }
        val path = "users/$uid/songs/$songId/feedback"
        emitAll(
            db.collection("users").document(uid)
                .collection("songs").document(songId)
                .collection("feedback")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ListenerFeedback::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addFeedback(
        songId: String,
        listenerName: String,
        channel: String,
        reaction: FeedbackReaction,
        comment: String,
        rating: Int
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/songs/$songId/feedback"
        return try {
            val uid = requireUserId()
            require(songId.isNotBlank()) { "Identifiant de chanson invalide." }
            val cleanListener = listenerName.trim().take(60)
            val cleanChannel = channel.trim().ifBlank { "WhatsApp" }.take(30)
            val cleanComment = comment.trim().take(400)
            require(cleanListener.isNotEmpty()) { "Le nom de l'auditeur est obligatoire." }
            require(cleanComment.isNotEmpty()) { "Le commentaire est obligatoire." }

            val docRef = db.collection("users").document(uid)
                .collection("songs").document(songId)
                .collection("feedback").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "songId" to songId,
                    "listenerName" to cleanListener,
                    "channel" to cleanChannel,
                    "reaction" to reaction.key,
                    "comment" to cleanComment,
                    "rating" to rating.coerceIn(1, 5).toLong(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteFeedback(songId: String, feedbackId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/songs/$songId/feedback/$feedbackId"
        return try {
            val uid = requireUserId()
            require(songId.isNotBlank() && feedbackId.isNotBlank()) { "Identifiant invalide." }
            val docRef = db.collection("users").document(uid)
                .collection("songs").document(songId)
                .collection("feedback").document(feedbackId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
