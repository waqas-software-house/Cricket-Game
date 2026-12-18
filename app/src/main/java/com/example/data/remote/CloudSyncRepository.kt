package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.model.CareerProfile
import com.example.data.model.CloudPlayer
import com.example.data.model.CricketPlayer
import com.example.data.model.CricketTeam
import com.example.data.model.CustomTeamDoc
import com.example.data.model.PlayerRole
import com.example.data.model.SavedMatchDoc
import com.example.data.model.TournamentDoc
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

class CloudSyncRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeCareerProfile(userId: String): Flow<CareerProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        val path = "users/$uid/career/profile"
        emitAll(
            db.collection("users").document(uid).collection("career").document("profile")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(CareerProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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

    suspend fun ensureOrUpdateCareerProfile(
        displayName: String,
        matchesPlayedDelta: Long = 0L,
        matchesWonDelta: Long = 0L,
        runsDelta: Long = 0L,
        wicketsDelta: Long = 0L,
        candidateHighScore: Long = 0L,
        sixesDelta: Long = 0L,
        foursDelta: Long = 0L,
        xpDelta: Long = 0L,
        trophiesDelta: Long = 0L,
        skillBatting: Long? = null,
        skillBowling: Long? = null,
        skillFielding: Long? = null
    ): Result<CareerProfile> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docRef = db.collection("users").document(uid).collection("career").document("profile")
        val path = docRef.path
        return try {
            val existingSnap = docRef.get().await()
            val safeName = displayName.trim().ifBlank { "Apex Striker" }.take(40)
            if (!existingSnap.exists()) {
                val newLevel = (1L + (xpDelta / 250L)).coerceIn(1L, 200L)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "matchesPlayed" to matchesPlayedDelta.coerceAtLeast(0L),
                    "matchesWon" to matchesWonDelta.coerceAtLeast(0L),
                    "totalRuns" to runsDelta.coerceAtLeast(0L),
                    "totalWickets" to wicketsDelta.coerceAtLeast(0L),
                    "highScore" to candidateHighScore.coerceAtLeast(0L),
                    "sixesHit" to sixesDelta.coerceAtLeast(0L),
                    "foursHit" to foursDelta.coerceAtLeast(0L),
                    "xp" to xpDelta.coerceAtLeast(0L),
                    "level" to newLevel,
                    "skillBatting" to (skillBatting ?: 68L).coerceIn(1L, 99L),
                    "skillBowling" to (skillBowling ?: 65L).coerceIn(1L, 99L),
                    "skillFielding" to (skillFielding ?: 66L).coerceIn(1L, 99L),
                    "trophiesWon" to trophiesDelta.coerceAtLeast(0L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                val created = docRef.get().await()
                    .toObject(CareerProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: CareerProfile(userId = uid, displayName = safeName)
                Result.success(created)
            } else {
                val current = existingSnap.toObject(
                    CareerProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: CareerProfile(userId = uid, displayName = safeName)
                val nextXp = (current.xp + xpDelta).coerceAtLeast(0L)
                val nextLevel = (1L + (nextXp / 250L)).coerceIn(1L, 200L)
                val nextHigh = maxOf(current.highScore, candidateHighScore)
                val updates = mapOf(
                    "displayName" to safeName,
                    "matchesPlayed" to (current.matchesPlayed + matchesPlayedDelta).coerceAtLeast(0L),
                    "matchesWon" to (current.matchesWon + matchesWonDelta).coerceAtLeast(0L),
                    "totalRuns" to (current.totalRuns + runsDelta).coerceAtLeast(0L),
                    "totalWickets" to (current.totalWickets + wicketsDelta).coerceAtLeast(0L),
                    "highScore" to nextHigh,
                    "sixesHit" to (current.sixesHit + sixesDelta).coerceAtLeast(0L),
                    "foursHit" to (current.foursHit + foursDelta).coerceAtLeast(0L),
                    "xp" to nextXp,
                    "level" to nextLevel,
                    "skillBatting" to (skillBatting ?: current.skillBatting).coerceIn(1L, 99L),
                    "skillBowling" to (skillBowling ?: current.skillBowling).coerceIn(1L, 99L),
                    "skillFielding" to (skillFielding ?: current.skillFielding).coerceIn(1L, 99L),
                    "trophiesWon" to (current.trophiesWon + trophiesDelta).coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
                val updated = current.copy(
                    displayName = safeName,
                    matchesPlayed = (current.matchesPlayed + matchesPlayedDelta).coerceAtLeast(0L),
                    matchesWon = (current.matchesWon + matchesWonDelta).coerceAtLeast(0L),
                    totalRuns = (current.totalRuns + runsDelta).coerceAtLeast(0L),
                    totalWickets = (current.totalWickets + wicketsDelta).coerceAtLeast(0L),
                    highScore = nextHigh,
                    sixesHit = (current.sixesHit + sixesDelta).coerceAtLeast(0L),
                    foursHit = (current.foursHit + foursDelta).coerceAtLeast(0L),
                    xp = nextXp,
                    level = nextLevel,
                    skillBatting = (skillBatting ?: current.skillBatting).coerceIn(1L, 99L),
                    skillBowling = (skillBowling ?: current.skillBowling).coerceIn(1L, 99L),
                    skillFielding = (skillFielding ?: current.skillFielding).coerceIn(1L, 99L),
                    trophiesWon = (current.trophiesWon + trophiesDelta).coerceAtLeast(0L)
                )
                Result.success(updated)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeCustomTeams(userId: String): Flow<List<CricketTeam>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/custom_teams"
        emitAll(
            db.collection("users").document(uid).collection("custom_teams")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CustomTeamDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .map { doc -> doc.toCricketTeam() }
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

    suspend fun saveCustomTeam(team: CricketTeam): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanName = team.name.trim().take(30)
        val cleanCode = team.shortCode.trim().uppercase().take(4).ifBlank { "CUS" }
        require(cleanName.length >= 2) { "Team name must be at least 2 characters" }
        val docId = team.id.takeIf { it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) }
            ?: "team_${System.currentTimeMillis()}"
        val docRef = db.collection("users").document(uid).collection("custom_teams").document(docId)
        return try {
            val playersPayload = team.players.take(15).ifEmpty {
                listOf(CricketPlayer("p1", "Captain", PlayerRole.BAT, 80, 50, 80))
            }.map { p ->
                mapOf(
                    "name" to p.name.trim().take(30).ifBlank { "Player" },
                    "role" to p.role.name,
                    "rating" to p.battingSkill.coerceIn(40, 99).toLong()
                )
            }
            val existingSnap = docRef.get().await()
            if (!existingSnap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "name" to cleanName,
                    "shortCode" to cleanCode,
                    "primaryColorHex" to team.primaryColorHex,
                    "secondaryColorHex" to team.secondaryColorHex,
                    "battingRating" to team.battingRating.coerceIn(40, 99).toLong(),
                    "bowlingRating" to team.bowlingRating.coerceIn(40, 99).toLong(),
                    "fieldingRating" to team.fieldingRating.coerceIn(40, 99).toLong(),
                    "players" to playersPayload,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf(
                        "name" to cleanName,
                        "shortCode" to cleanCode,
                        "primaryColorHex" to team.primaryColorHex,
                        "secondaryColorHex" to team.secondaryColorHex,
                        "battingRating" to team.battingRating.coerceIn(40, 99).toLong(),
                        "bowlingRating" to team.bowlingRating.coerceIn(40, 99).toLong(),
                        "fieldingRating" to team.fieldingRating.coerceIn(40, 99).toLong(),
                        "players" to playersPayload,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteCustomTeam(teamId: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docRef = db.collection("users").document(uid).collection("custom_teams").document(teamId)
        return try {
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeSavedMatches(userId: String): Flow<List<SavedMatchDoc>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/saved_matches"
        emitAll(
            db.collection("users").document(uid).collection("saved_matches")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(SavedMatchDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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

    suspend fun saveMatchProgress(match: SavedMatchDoc): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docId = match.id.takeIf { it.isNotBlank() && it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) }
            ?: "match_${System.currentTimeMillis()}"
        val docRef = db.collection("users").document(uid).collection("saved_matches").document(docId)
        return try {
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "title" to match.title.trim().take(80).ifBlank { "Cricket Match" },
                    "format" to match.format,
                    "homeTeamName" to match.homeTeamName.trim().take(40).ifBlank { "Home" },
                    "awayTeamName" to match.awayTeamName.trim().take(40).ifBlank { "Away" },
                    "innings" to match.innings.coerceIn(1L, 4L),
                    "runs" to match.runs.coerceAtLeast(0L),
                    "wickets" to match.wickets.coerceIn(0L, 10L),
                    "ballsBowled" to match.ballsBowled.coerceAtLeast(0L),
                    "targetScore" to match.targetScore.coerceAtLeast(0L),
                    "difficulty" to match.difficulty,
                    "weather" to match.weather,
                    "stadiumName" to match.stadiumName.trim().take(60).ifBlank { "Grand Oval" },
                    "completed" to match.completed,
                    "resultSummary" to match.resultSummary.trim().take(140),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf(
                        "innings" to match.innings.coerceIn(1L, 4L),
                        "runs" to match.runs.coerceAtLeast(0L),
                        "wickets" to match.wickets.coerceIn(0L, 10L),
                        "ballsBowled" to match.ballsBowled.coerceAtLeast(0L),
                        "targetScore" to match.targetScore.coerceAtLeast(0L),
                        "completed" to match.completed,
                        "resultSummary" to match.resultSummary.trim().take(140),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeTournaments(userId: String): Flow<List<TournamentDoc>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/tournaments"
        emitAll(
            db.collection("users").document(uid).collection("tournaments")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(TournamentDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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

    suspend fun saveTournament(tournament: TournamentDoc): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docId = tournament.id.takeIf { it.isNotBlank() && it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) }
            ?: "tour_${System.currentTimeMillis()}"
        val docRef = db.collection("users").document(uid).collection("tournaments").document(docId)
        return try {
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "name" to tournament.name.trim().take(50).ifBlank { "World Cup 2026" },
                    "mode" to tournament.mode,
                    "userTeamName" to tournament.userTeamName.trim().take(40).ifBlank { "India Blues" },
                    "stage" to tournament.stage,
                    "matchesPlayed" to tournament.matchesPlayed.coerceAtLeast(0L),
                    "matchesWon" to tournament.matchesWon.coerceAtLeast(0L),
                    "points" to tournament.points.coerceAtLeast(0L),
                    "netRunRate" to tournament.netRunRate,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf(
                        "stage" to tournament.stage,
                        "matchesPlayed" to tournament.matchesPlayed.coerceAtLeast(0L),
                        "matchesWon" to tournament.matchesWon.coerceAtLeast(0L),
                        "points" to tournament.points.coerceAtLeast(0L),
                        "netRunRate" to tournament.netRunRate,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }
}

private fun CustomTeamDoc.toCricketTeam(): CricketTeam {
    val mappedPlayers = players.mapIndexed { idx, cp ->
        val role = PlayerRole.entries.firstOrNull { it.name == cp.role } ?: PlayerRole.BAT
        val rating = cp.rating.toInt().coerceIn(40, 99)
        CricketPlayer(
            id = "${id}_$idx",
            name = cp.name.ifBlank { "Player ${idx + 1}" },
            role = role,
            battingSkill = if (role == PlayerRole.BAT || role == PlayerRole.AR || role == PlayerRole.WK) rating else (rating - 15).coerceAtLeast(35),
            bowlingSkill = if (role == PlayerRole.PACE || role == PlayerRole.SPIN || role == PlayerRole.AR) rating else (rating - 25).coerceAtLeast(30),
            fieldingSkill = rating,
            isLeftHanded = idx % 4 == 1
        )
    }
    return CricketTeam(
        id = id,
        name = name,
        shortCode = shortCode,
        primaryColorHex = primaryColorHex,
        secondaryColorHex = secondaryColorHex,
        battingRating = battingRating.toInt(),
        bowlingRating = bowlingRating.toInt(),
        fieldingRating = fieldingRating.toInt(),
        players = mappedPlayers,
        isCustom = true
    )
}
