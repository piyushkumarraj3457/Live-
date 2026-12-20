package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom

class MapRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val secureRandom = SecureRandom()

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun generateShareCode(): String {
        val chars = SHARE_CODE_ALPHABET
        return buildString(SHARE_CODE_LENGTH) {
            repeat(SHARE_CODE_LENGTH) {
                append(chars[secureRandom.nextInt(chars.length)])
            }
        }
    }

    // --- USER PROFILE ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> =
        db.collection(COL_USERS).document(userId)
            .snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                } else {
                    null
                }
            }
            .catch { error ->
                val firestoreError = error.unwrapFirestoreError()
                if (firestoreError !is FirebaseFirestoreException && error is CancellationException) {
                    throw error
                }
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError, OperationType.GET, "$COL_USERS/$userId")
                }
                throw error
            }

    suspend fun ensureUserProfile(
        displayName: String,
        email: String?,
        photoUrl: String?
    ): Result<UserProfile> {
        var docPath = "$COL_USERS/unauthenticated"
        return try {
            val uid = requireUserId()
            docPath = "$COL_USERS/$uid"
            val docRef = db.collection(COL_USERS).document(uid)
            val existing = docRef.get().await()
            if (existing.exists()) {
                val parsed = existing.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                if (parsed != null) return Result.success(parsed)
            }

            val cleanName = displayName.trim().ifEmpty { "MAP User" }.take(60)
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "displayName" to cleanName,
                "email" to email?.trim()?.take(120)?.takeIf { it.isNotEmpty() },
                "photoUrl" to photoUrl?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "shareAccuracy" to true,
                "historyEnabled" to false,
                "defaultMapMode" to MapMode.DEFAULT.name,
                "defaultExpiryMinutes" to ExpiryOption.HOUR_1.minutes,
                "notificationsEnabled" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }.mapValues { it.value!! }

            docRef.set(payload).await()
            val fresh = docRef.get().await().toObject(
                UserProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: UserProfile(
                id = uid,
                userId = uid,
                displayName = cleanName,
                email = email,
                photoUrl = photoUrl
            )
            Result.success(fresh)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateUserProfile(
        displayName: String? = null,
        phoneNumber: String? = null,
        photoUrl: String? = null,
        shareAccuracy: Boolean? = null,
        historyEnabled: Boolean? = null,
        defaultMapMode: MapMode? = null,
        defaultExpiryMinutes: Long? = null,
        notificationsEnabled: Boolean? = null
    ): Result<Unit> {
        var docPath = "$COL_USERS/unauthenticated"
        return try {
            val uid = requireUserId()
            docPath = "$COL_USERS/$uid"
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            displayName?.let {
                val trimmed = it.trim()
                require(trimmed.length in 1..60) { "Name must be between 1 and 60 characters." }
                updates["displayName"] = trimmed
            }
            phoneNumber?.let {
                val trimmed = it.trim()
                require(trimmed.length <= 20) { "Phone number is too long." }
                updates["phoneNumber"] = trimmed
            }
            photoUrl?.let {
                val trimmed = it.trim()
                require(trimmed.length <= 500) { "Photo URL is too long." }
                updates["photoUrl"] = trimmed
            }
            shareAccuracy?.let { updates["shareAccuracy"] = it }
            historyEnabled?.let { updates["historyEnabled"] = it }
            defaultMapMode?.let { updates["defaultMapMode"] = it.name }
            defaultExpiryMinutes?.let {
                require(it in ALLOWED_EXPIRY_MINUTES) { "Unsupported expiry duration." }
                updates["defaultExpiryMinutes"] = it
            }
            notificationsEnabled?.let { updates["notificationsEnabled"] = it }

            db.collection(COL_USERS).document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- SHARE CODES & LIVE LOCATION SHARING ---

    fun observeOwnShareCodes(ownerUid: String): Flow<List<ShareCodeSession>> =
        db.collection(COL_SHARE_CODES)
            .whereEqualTo("ownerUid", ownerUid)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    ShareCodeSession::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                val firestoreError = error.unwrapFirestoreError()
                if (firestoreError !is FirebaseFirestoreException && error is CancellationException) {
                    throw error
                }
                if (auth.currentUser?.uid == ownerUid) {
                    handleFirestoreError(firestoreError, OperationType.LIST, COL_SHARE_CODES)
                }
                throw error
            }

    suspend fun startShareSession(
        ownerName: String,
        ownerPhotoUrl: String?,
        expiryOption: ExpiryOption,
        shareAccuracy: Boolean,
        initialCoord: LiveCoordinate?,
        existingActiveCode: String? = null
    ): Result<ShareCodeSession> {
        var path = COL_SHARE_CODES
        return try {
            val uid = requireUserId()
            // Revoke previous active code if regenerating
            if (!existingActiveCode.isNullOrBlank() && SHARE_CODE_REGEX.matches(existingActiveCode)) {
                try {
                    db.collection(COL_SHARE_CODES).document(existingActiveCode)
                        .update(
                            mapOf(
                                "status" to ShareCodeSession.STATUS_REVOKED,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                } catch (_: Exception) {
                    // Best-effort revoke before issuing new code
                }
            }

            val code = generateShareCode()
            path = "$COL_SHARE_CODES/$code"
            val expiresAt = System.currentTimeMillis() + expiryOption.minutes * 60_000L
            val cleanName = ownerName.trim().ifEmpty { "MAP User" }.take(60)

            val payload = mutableMapOf<String, Any?>(
                "ownerUid" to uid,
                "ownerName" to cleanName,
                "ownerPhotoUrl" to ownerPhotoUrl?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "code" to code,
                "status" to ShareCodeSession.STATUS_ACTIVE,
                "expiresAtEpochMs" to expiresAt,
                "shareAccuracy" to shareAccuracy,
                "latitude" to initialCoord?.latitude?.takeIf { it in -90.0..90.0 },
                "longitude" to initialCoord?.longitude?.takeIf { it in -180.0..180.0 },
                "accuracyMeters" to initialCoord?.accuracyMeters?.coerceIn(0.0, 50000.0),
                "locationLabel" to initialCoord?.label?.trim()?.take(120)?.takeIf { it.isNotEmpty() },
                "lastLocationAt" to if (initialCoord != null) FieldValue.serverTimestamp() else null,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }.mapValues { it.value!! }

            db.collection(COL_SHARE_CODES).document(code).set(payload).await()
            val session = ShareCodeSession(
                id = code,
                ownerUid = uid,
                ownerName = cleanName,
                ownerPhotoUrl = ownerPhotoUrl,
                code = code,
                status = ShareCodeSession.STATUS_ACTIVE,
                expiresAtEpochMs = expiresAt,
                latitude = initialCoord?.latitude,
                longitude = initialCoord?.longitude,
                accuracyMeters = initialCoord?.accuracyMeters,
                locationLabel = initialCoord?.label,
                shareAccuracy = shareAccuracy
            )
            Result.success(session)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun pushLiveLocation(
        code: String,
        coord: LiveCoordinate,
        ownerName: String,
        ownerPhotoUrl: String?,
        shareAccuracy: Boolean
    ): Result<Unit> {
        val path = "$COL_SHARE_CODES/$code"
        return try {
            requireUserId()
            require(SHARE_CODE_REGEX.matches(code)) { "Invalid share code." }
            val updates = mutableMapOf<String, Any?>(
                "latitude" to coord.latitude.coerceIn(-90.0, 90.0),
                "longitude" to coord.longitude.coerceIn(-180.0, 180.0),
                "accuracyMeters" to coord.accuracyMeters.coerceIn(0.0, 50000.0),
                "locationLabel" to coord.label?.trim()?.take(120)?.takeIf { it.isNotEmpty() },
                "shareAccuracy" to shareAccuracy,
                "ownerName" to ownerName.trim().ifEmpty { "MAP User" }.take(60),
                "ownerPhotoUrl" to ownerPhotoUrl?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "lastLocationAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }.mapValues { it.value!! }

            db.collection(COL_SHARE_CODES).document(code).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateShareExpiry(code: String, expiryOption: ExpiryOption): Result<Unit> {
        val path = "$COL_SHARE_CODES/$code"
        return try {
            requireUserId()
            require(SHARE_CODE_REGEX.matches(code)) { "Invalid share code." }
            val newExpiry = System.currentTimeMillis() + expiryOption.minutes * 60_000L
            db.collection(COL_SHARE_CODES).document(code).update(
                mapOf(
                    "expiresAtEpochMs" to newExpiry,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun revokeShareCode(code: String): Result<Unit> {
        val path = "$COL_SHARE_CODES/$code"
        return try {
            requireUserId()
            require(SHARE_CODE_REGEX.matches(code)) { "Invalid share code." }
            db.collection(COL_SHARE_CODES).document(code).update(
                mapOf(
                    "status" to ShareCodeSession.STATUS_REVOKED,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- FRIENDS & AUTHORIZED SHARING ---

    fun observeFriends(userId: String): Flow<List<FriendEntry>> =
        db.collection(COL_USERS).document(userId).collection(COL_FRIENDS)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    FriendEntry::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                val firestoreError = error.unwrapFirestoreError()
                if (firestoreError !is FirebaseFirestoreException && error is CancellationException) {
                    throw error
                }
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(
                        firestoreError,
                        OperationType.LIST,
                        "$COL_USERS/$userId/$COL_FRIENDS"
                    )
                }
                throw error
            }

    fun observeFriendShareSession(friend: FriendEntry): Flow<FriendLiveStatus> = flow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank() || !SHARE_CODE_REGEX.matches(friend.shareCode)) {
            emit(FriendLiveStatus(friend = friend, state = FriendShareState.EXPIRED_OR_REVOKED))
            return@flow
        }
        emitAll(
            db.collection(COL_SHARE_CODES).document(friend.shareCode)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) {
                        FriendLiveStatus(friend = friend, state = FriendShareState.EXPIRED_OR_REVOKED)
                    } else {
                        val session = snapshot.toObject(
                            ShareCodeSession::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                        when {
                            session == null || !session.isEffectivelyActive() ->
                                FriendLiveStatus(
                                    friend = friend,
                                    session = session,
                                    state = FriendShareState.EXPIRED_OR_REVOKED
                                )
                            session.latitude != null && session.longitude != null ->
                                FriendLiveStatus(
                                    friend = friend,
                                    session = session,
                                    state = FriendShareState.ACTIVE
                                )
                            else ->
                                FriendLiveStatus(
                                    friend = friend,
                                    session = session,
                                    state = FriendShareState.ACTIVE_NO_FIX
                                )
                        }
                    }
                }
                .catch { error ->
                    val unwrapped = error.unwrapFirestoreError()
                    if (unwrapped !is FirebaseFirestoreException && error is CancellationException) {
                        throw error
                    }
                    if (unwrapped.isPermissionDenied()) {
                        emit(
                            FriendLiveStatus(
                                friend = friend,
                                state = FriendShareState.EXPIRED_OR_REVOKED
                            )
                        )
                    } else {
                        handleFirestoreError(
                            unwrapped,
                            OperationType.GET,
                            "$COL_SHARE_CODES/${friend.shareCode}"
                        )
                        emit(FriendLiveStatus(friend = friend, state = FriendShareState.ERROR))
                    }
                }
        )
    }

    suspend fun addFriendByShareCode(rawCode: String): Result<FriendEntry> {
        val sanitized = rawCode.trim().uppercase().replace("-", "").replace(" ", "")
        if (!SHARE_CODE_REGEX.matches(sanitized)) {
            return Result.failure(
                IllegalArgumentException("Enter a valid 8-character share code (letters & digits 2–9).")
            )
        }
        var path = "$COL_SHARE_CODES/$sanitized"
        return try {
            val uid = requireUserId()
            val snapshot = db.collection(COL_SHARE_CODES).document(sanitized).get().await()
            if (!snapshot.exists()) {
                return Result.failure(IllegalArgumentException("Share code not found or has expired."))
            }
            val session = snapshot.toObject(
                ShareCodeSession::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalStateException("Unable to read share code details."))

            if (!session.isEffectivelyActive()) {
                return Result.failure(IllegalStateException("This share code has expired or been revoked."))
            }
            if (session.ownerUid == uid) {
                return Result.failure(IllegalArgumentException("You cannot add your own share code as a friend."))
            }

            val friendDocRef = db.collection(COL_USERS).document(uid)
                .collection(COL_FRIENDS).document(session.ownerUid)
            path = friendDocRef.path
            val existing = friendDocRef.get().await()

            val entry = FriendEntry(
                id = session.ownerUid,
                userId = uid,
                friendUid = session.ownerUid,
                friendName = session.ownerName.take(60),
                friendPhotoUrl = session.ownerPhotoUrl?.take(500),
                shareCode = sanitized
            )

            if (existing.exists()) {
                val updates = mutableMapOf<String, Any?>(
                    "friendName" to entry.friendName,
                    "friendPhotoUrl" to entry.friendPhotoUrl?.takeIf { it.isNotEmpty() },
                    "shareCode" to sanitized,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }.mapValues { it.value!! }
                friendDocRef.update(updates).await()
            } else {
                val payload = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "friendUid" to session.ownerUid,
                    "friendName" to entry.friendName,
                    "friendPhotoUrl" to entry.friendPhotoUrl?.takeIf { it.isNotEmpty() },
                    "shareCode" to sanitized,
                    "addedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }.mapValues { it.value!! }
                friendDocRef.set(payload).await()
            }
            Result.success(entry)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e.isPermissionDenied()) {
                return Result.failure(
                    IllegalStateException("Share code is invalid, expired, or has been revoked.")
                )
            }
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun removeFriend(friendUid: String): Result<Unit> {
        var path = "$COL_USERS/unauthenticated/$COL_FRIENDS/$friendUid"
        return try {
            val uid = requireUserId()
            path = "$COL_USERS/$uid/$COL_FRIENDS/$friendUid"
            db.collection(COL_USERS).document(uid).collection(COL_FRIENDS).document(friendUid)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- OPT-IN LOCATION HISTORY ---

    fun observeLocationHistory(userId: String): Flow<List<LocationHistoryRecord>> =
        db.collection(COL_USERS).document(userId).collection(COL_HISTORY)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    LocationHistoryRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.savedAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                val firestoreError = error.unwrapFirestoreError()
                if (firestoreError !is FirebaseFirestoreException && error is CancellationException) {
                    throw error
                }
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(
                        firestoreError,
                        OperationType.LIST,
                        "$COL_USERS/$userId/$COL_HISTORY"
                    )
                }
                throw error
            }

    suspend fun saveLocationHistory(
        coord: LiveCoordinate,
        placeLabel: String,
        note: String?
    ): Result<Unit> {
        var path = "$COL_USERS/unauthenticated/$COL_HISTORY"
        return try {
            val uid = requireUserId()
            val cleanLabel = placeLabel.trim().ifEmpty { "Saved Location" }.take(120)
            val docRef = db.collection(COL_USERS).document(uid).collection(COL_HISTORY).document()
            path = docRef.path
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "latitude" to coord.latitude.coerceIn(-90.0, 90.0),
                "longitude" to coord.longitude.coerceIn(-180.0, 180.0),
                "accuracyMeters" to coord.accuracyMeters.coerceIn(0.0, 50000.0),
                "placeLabel" to cleanLabel,
                "note" to note?.trim()?.take(200)?.takeIf { it.isNotEmpty() },
                "savedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }.mapValues { it.value!! }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteHistoryRecord(recordId: String): Result<Unit> {
        var path = "$COL_USERS/unauthenticated/$COL_HISTORY/$recordId"
        return try {
            val uid = requireUserId()
            path = "$COL_USERS/$uid/$COL_HISTORY/$recordId"
            db.collection(COL_USERS).document(uid).collection(COL_HISTORY).document(recordId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun clearAllHistory(): Result<Unit> {
        var path = "$COL_USERS/unauthenticated/$COL_HISTORY"
        return try {
            val uid = requireUserId()
            path = "$COL_USERS/$uid/$COL_HISTORY"
            val snapshot = db.collection(COL_USERS).document(uid).collection(COL_HISTORY)
                .get().await()
            val batch = db.batch()
            snapshot.documents.forEach { batch.delete(it.reference) }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    companion object {
        const val COL_USERS = "users"
        const val COL_FRIENDS = "friends"
        const val COL_HISTORY = "locationHistory"
        const val COL_SHARE_CODES = "shareCodes"
        const val SHARE_CODE_LENGTH = 8
        const val SHARE_LINK_BASE = "https://map.aistudio.app/share?code="
        const val DEEP_LINK_BASE = "maptracker://share?code="
        private const val SHARE_CODE_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
        val SHARE_CODE_REGEX = Regex("^[A-Z2-9]{8}$")
        val ALLOWED_EXPIRY_MINUTES = setOf(15L, 60L, 240L, 1440L)

        fun formatCodeForDisplay(code: String): String =
            if (code.length == 8) "${code.substring(0, 4)}-${code.substring(4)}" else code

        fun buildShareLink(code: String): String = "$SHARE_LINK_BASE$code"

        fun buildDeepLink(code: String): String = "$DEEP_LINK_BASE$code"
    }
}
