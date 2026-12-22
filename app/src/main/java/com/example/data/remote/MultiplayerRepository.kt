package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.model.MultiplayerRoomDoc
import com.google.firebase.Firebase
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

class MultiplayerRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before multiplayer access.")
    }

    fun observeWaitingLobbies(): Flow<List<MultiplayerRoomDoc>> = flow {
        val uid = requireUserId()
        val path = "multiplayer_matches"
        emitAll(
            db.collection("multiplayer_matches")
                .whereEqualTo("status", "WAITING")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(MultiplayerRoomDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMyMatches(userId: String): Flow<List<MultiplayerRoomDoc>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "multiplayer_matches"
        emitAll(
            db.collection("multiplayer_matches")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(MultiplayerRoomDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeRoom(roomId: String): Flow<MultiplayerRoomDoc?> = flow {
        val uid = requireUserId()
        val path = "multiplayer_matches/$roomId"
        emitAll(
            db.collection("multiplayer_matches").document(roomId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(MultiplayerRoomDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createRoom(
        hostName: String,
        hostTeam: String,
        format: String,
        oversLimit: Int
    ): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val roomCode = (1..6).map { chars.random() }.joinToString("")
        val docRef = db.collection("multiplayer_matches").document(roomCode)
        return try {
            val payload = mapOf(
                "hostId" to uid,
                "hostName" to hostName.trim().take(40).ifBlank { "Host Captain" },
                "hostTeam" to hostTeam.trim().take(40).ifBlank { "India Blues" },
                "memberUids" to listOf(uid),
                "format" to format,
                "oversLimit" to oversLimit.coerceIn(1, 20).toLong(),
                "status" to "WAITING",
                "battingUid" to uid,
                "turnUid" to uid,
                "innings" to 1L,
                "runs" to 0L,
                "wickets" to 0L,
                "ballsBowled" to 0L,
                "firstInningsScore" to 0L,
                "targetScore" to 0L,
                "lastDeliverySummary" to "Match lobby created. Waiting for opponent...",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(roomCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun joinRoom(roomCode: String, guestName: String, guestTeam: String): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val normalized = roomCode.trim().uppercase()
        if (!normalized.matches(Regex("^[A-Z0-9]{4,12}$"))) {
            return Result.failure(IllegalArgumentException("Invalid room code format"))
        }
        val docRef = db.collection("multiplayer_matches").document(normalized)
        return try {
            val snap = docRef.get().await()
            val room = snap.toObject(MultiplayerRoomDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Room $normalized not found"))
            if (room.hostId == uid) {
                return Result.success(normalized)
            }
            if (room.status != "WAITING" || room.guestId != null) {
                return Result.failure(IllegalStateException("Room is already full or active"))
            }
            docRef.update(
                mapOf(
                    "guestId" to uid,
                    "guestName" to guestName.trim().take(40).ifBlank { "Challenger" },
                    "guestTeam" to guestTeam.trim().take(40).ifBlank { "Australia Gold" },
                    "memberUids" to listOf(room.hostId, uid),
                    "status" to "ACTIVE",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(normalized)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun submitDeliveryOutcome(
        room: MultiplayerRoomDoc,
        runsScored: Int,
        isWicket: Boolean,
        isExtra: Boolean,
        summary: String,
        isWideOrNoBall: Boolean = isExtra
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docRef = db.collection("multiplayer_matches").document(room.id)
        return try {
            if (room.status != "ACTIVE") {
                return Result.failure(IllegalStateException("Match is not active"))
            }
            val guestUid = room.guestId ?: return Result.failure(IllegalStateException("Opponent not joined yet"))
            val maxBalls = room.oversLimit.toInt() * 6
            var nextRuns = room.runs + runsScored.coerceAtLeast(0)
            var nextWickets = room.wickets + if (isWicket) 1L else 0L
            // Only wides and no-balls are illegal deliveries; byes and leg-byes still count as legal balls
            var nextBalls = computeNextBallsBowled(room.ballsBowled, isWideOrNoBall)
            var nextInnings = room.innings
            var nextBattingUid = room.battingUid
            var nextFirstScore = room.firstInningsScore
            var nextTarget = room.targetScore
            var nextStatus = "ACTIVE"
            var winnerId: String? = null

            if (room.innings == 1L) {
                if (nextBalls >= maxBalls || nextWickets >= 10L) {
                    nextFirstScore = nextRuns
                    nextTarget = nextRuns + 1L
                    nextInnings = 2L
                    nextBattingUid = if (room.battingUid == room.hostId) guestUid else room.hostId
                    nextRuns = 0L
                    nextWickets = 0L
                    nextBalls = 0L
                }
            } else {
                if (nextRuns >= room.targetScore && room.targetScore > 0L) {
                    nextStatus = "COMPLETED"
                    winnerId = room.battingUid
                } else if (nextBalls >= maxBalls || nextWickets >= 10L) {
                    nextStatus = "COMPLETED"
                    val bowlingUid = if (room.battingUid == room.hostId) guestUid else room.hostId
                    winnerId = when {
                        nextRuns > room.firstInningsScore -> room.battingUid
                        nextRuns < room.firstInningsScore -> bowlingUid
                        else -> "TIE"
                    }
                }
            }

            val nextTurnUid = if (nextStatus == "ACTIVE") nextBattingUid else uid
            val updates = mutableMapOf<String, Any>(
                "status" to nextStatus,
                "turnUid" to nextTurnUid,
                "innings" to nextInnings,
                "battingUid" to nextBattingUid,
                "runs" to nextRuns,
                "wickets" to nextWickets,
                "ballsBowled" to nextBalls,
                "firstInningsScore" to nextFirstScore,
                "targetScore" to nextTarget,
                "lastDeliverySummary" to summary.take(160),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (winnerId != null) {
                updates["winnerId"] = winnerId
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun cancelWaitingRoom(roomId: String): Result<Unit> {
        try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docRef = db.collection("multiplayer_matches").document(roomId)
        return try {
            docRef.update(
                mapOf(
                    "status" to "CANCELLED",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    companion object {
        /**
         * Advances the legal ball count for an innings.
         * Wides and no-balls do not increment ballsBowled; legal deliveries including byes/leg-byes do.
         */
        fun computeNextBallsBowled(currentBalls: Long, isWideOrNoBall: Boolean): Long {
            val safeCurrent = currentBalls.coerceAtLeast(0L)
            return safeCurrent + if (isWideOrNoBall) 0L else 1L
        }
    }
}
