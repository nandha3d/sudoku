package com.example.data

import android.content.Context
import com.example.R
import com.example.sudoku.GeneratedPuzzle
import com.example.sudoku.SudokuDifficulty
import com.example.sudoku.SudokuEngine
import com.example.sudoku.SudokuScoreCalculator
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

class SudokuRepository(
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
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun sanitizeDisplayName(raw: String?): String {
        val cleaned = raw?.trim()?.take(40).orEmpty()
        return cleaned.ifEmpty { "Sudoku Player" }
    }

    // --- 1. USER PROFILE & STATS ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        if (userId.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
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
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(defaultName: String?): Result<UserProfile> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}"
        return try {
            val userId = requireUserId()
            val docRef = db.collection("users").document(userId)
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                val profile = existingSnap.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserProfile(id = userId, userId = userId, displayName = sanitizeDisplayName(defaultName))
                return Result.success(profile)
            }
            val safeName = sanitizeDisplayName(defaultName ?: auth.currentUser?.displayName)
            val payload = mapOf(
                "userId" to userId,
                "displayName" to safeName,
                "gamesPlayed" to 0L,
                "gamesWon" to 0L,
                "multiplayerWins" to 0L,
                "currentStreak" to 0L,
                "bestStreak" to 0L,
                "totalScore" to 0L,
                "hintsUsedTotal" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(UserProfile(id = userId, userId = userId, displayName = safeName))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateDisplayName(newName: String): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}"
        return try {
            val userId = requireUserId()
            val safeName = sanitizeDisplayName(newName)
            db.collection("users").document(userId)
                .update(
                    mapOf(
                        "displayName" to safeName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordGameResult(
        difficulty: SudokuDifficulty,
        elapsedSec: Long,
        mistakes: Int,
        hintsUsed: Int,
        won: Boolean,
        multiplayerWin: Boolean
    ): Result<Long> {
        val uid = auth.currentUser?.uid
        val userPath = "users/${uid ?: "unauthenticated"}"
        return try {
            val userId = requireUserId()
            val profileRef = db.collection("users").document(userId)
            val profileSnap = profileRef.get().await()
            val currentProfile = if (profileSnap.exists()) {
                profileSnap.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserProfile(id = userId, userId = userId, displayName = sanitizeDisplayName(auth.currentUser?.displayName))
            } else {
                ensureUserProfile(auth.currentUser?.displayName).getOrThrow()
            }

            val earnedScore = if (won) {
                SudokuScoreCalculator.calculateScore(
                    difficulty = difficulty,
                    elapsedSec = elapsedSec,
                    mistakes = mistakes,
                    hintsUsed = hintsUsed,
                    wonMultiplayer = multiplayerWin
                )
            } else {
                0L
            }

            val nextPlayed = (currentProfile.gamesPlayed + 1L).coerceAtMost(1_000_000L)
            val nextWon = (currentProfile.gamesWon + if (won) 1L else 0L).coerceAtMost(1_000_000L)
            val nextMpWins = (currentProfile.multiplayerWins + if (multiplayerWin) 1L else 0L).coerceAtMost(1_000_000L)
            val nextStreak = if (won) (currentProfile.currentStreak + 1L).coerceAtMost(100_000L) else 0L
            val nextBestStreak = maxOf(currentProfile.bestStreak, nextStreak)
            val nextTotalScore = (currentProfile.totalScore + earnedScore).coerceAtMost(100_000_000L)
            val nextHintsTotal = (currentProfile.hintsUsedTotal + hintsUsed.toLong()).coerceAtMost(1_000_000L)

            profileRef.update(
                mapOf(
                    "gamesPlayed" to nextPlayed,
                    "gamesWon" to nextWon,
                    "multiplayerWins" to nextMpWins,
                    "currentStreak" to nextStreak,
                    "bestStreak" to nextBestStreak,
                    "totalScore" to nextTotalScore,
                    "hintsUsedTotal" to nextHintsTotal,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (won) {
                val safeName = sanitizeDisplayName(currentProfile.displayName)
                val safeElapsed = elapsedSec.coerceIn(1L, 864_000L)

                // Upsert difficulty-specific leaderboard entry
                upsertLeaderboardTier(
                    tier = difficulty.name,
                    userId = userId,
                    displayName = safeName,
                    earnedScore = earnedScore,
                    elapsedSec = safeElapsed,
                    wonMultiplayer = multiplayerWin,
                    bestStreak = nextBestStreak,
                    cumulativeScore = false
                )

                // Upsert overall ALL career leaderboard entry
                upsertLeaderboardTier(
                    tier = "ALL",
                    userId = userId,
                    displayName = safeName,
                    earnedScore = nextTotalScore,
                    elapsedSec = safeElapsed,
                    wonMultiplayer = multiplayerWin,
                    bestStreak = nextBestStreak,
                    cumulativeScore = true,
                    totalWinsOverride = nextWon,
                    totalMpWinsOverride = nextMpWins
                )
            }

            Result.success(earnedScore)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userPath)
            Result.failure(e)
        }
    }

    private suspend fun upsertLeaderboardTier(
        tier: String,
        userId: String,
        displayName: String,
        earnedScore: Long,
        elapsedSec: Long,
        wonMultiplayer: Boolean,
        bestStreak: Long,
        cumulativeScore: Boolean,
        totalWinsOverride: Long? = null,
        totalMpWinsOverride: Long? = null
    ) {
        val docRef = db.collection("leaderboards").document(tier)
            .collection("entries").document(userId)
        val existingSnap = docRef.get().await()
        if (existingSnap.exists()) {
            val prev = existingSnap.toObject(
                LeaderboardEntry::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            val prevScore = prev?.score ?: 0L
            val prevBestTime = prev?.bestTimeSec ?: 0L
            val prevWins = prev?.gamesWon ?: 0L
            val prevMpWins = prev?.multiplayerWins ?: 0L
            val prevStreak = prev?.bestStreak ?: 0L

            val nextScore = if (cumulativeScore) earnedScore else maxOf(prevScore, earnedScore)
            val nextBestTime = if (prevBestTime <= 0L) elapsedSec else minOf(prevBestTime, elapsedSec)
            val nextWins = totalWinsOverride ?: (prevWins + 1L)
            val nextMpWins = totalMpWinsOverride ?: (prevMpWins + if (wonMultiplayer) 1L else 0L)

            docRef.update(
                mapOf(
                    "displayName" to displayName,
                    "score" to nextScore.coerceIn(0L, 100_000_000L),
                    "bestTimeSec" to nextBestTime.coerceIn(0L, 864_000L),
                    "gamesWon" to nextWins.coerceIn(0L, 1_000_000L),
                    "multiplayerWins" to nextMpWins.coerceIn(0L, 1_000_000L),
                    "bestStreak" to maxOf(prevStreak, bestStreak).coerceIn(0L, 100_000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            docRef.set(
                mapOf(
                    "userId" to userId,
                    "displayName" to displayName,
                    "difficulty" to tier,
                    "score" to earnedScore.coerceIn(0L, 100_000_000L),
                    "bestTimeSec" to elapsedSec.coerceIn(0L, 864_000L),
                    "gamesWon" to (totalWinsOverride ?: 1L).coerceIn(0L, 1_000_000L),
                    "multiplayerWins" to (totalMpWinsOverride ?: if (wonMultiplayer) 1L else 0L).coerceIn(0L, 1_000_000L),
                    "bestStreak" to bestStreak.coerceIn(0L, 100_000L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    // --- 2. SAVED SOLO GAMES ---

    fun observeSavedGames(userId: String): Flow<List<SavedGame>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/saved_games"
        emitAll(
            db.collection("users").document(userId).collection("saved_games")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        SavedGame::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createSavedGame(puzzle: GeneratedPuzzle): Result<String> {
        val uid = auth.currentUser?.uid
        var path = "users/${uid ?: "unauthenticated"}/saved_games"
        return try {
            val userId = requireUserId()
            val docRef = db.collection("users").document(userId)
                .collection("saved_games").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to userId,
                "difficulty" to puzzle.difficulty.name,
                "puzzle" to puzzle.puzzle,
                "solution" to puzzle.solution,
                "boardState" to puzzle.puzzle,
                "notes" to "",
                "elapsedSec" to 0L,
                "mistakes" to 0L,
                "hintsUsed" to 0L,
                "status" to "ACTIVE",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSavedGame(
        gameId: String,
        boardState: String,
        notes: String,
        elapsedSec: Long,
        mistakes: Int,
        hintsUsed: Int,
        status: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/saved_games/$gameId"
        return try {
            val userId = requireUserId()
            require(gameId.isNotBlank()) { "Saved game ID cannot be blank" }
            require(boardState.length == 81) { "Board state must be 81 chars" }
            db.collection("users").document(userId)
                .collection("saved_games").document(gameId)
                .update(
                    mapOf(
                        "boardState" to boardState,
                        "notes" to notes.take(2000),
                        "elapsedSec" to elapsedSec.coerceIn(0L, 864_000L),
                        "mistakes" to mistakes.toLong().coerceIn(0L, 100L),
                        "hintsUsed" to hintsUsed.toLong().coerceIn(0L, 81L),
                        "status" to status,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSavedGame(gameId: String): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/saved_games/$gameId"
        return try {
            val userId = requireUserId()
            require(gameId.isNotBlank()) { "Saved game ID cannot be blank" }
            db.collection("users").document(userId)
                .collection("saved_games").document(gameId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- 3. REAL-TIME MULTIPLAYER ROOMS ---

    fun observeMyRooms(userId: String): Flow<List<MultiplayerRoom>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "rooms"
        emitAll(
            db.collection("rooms")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        MultiplayerRoom::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observePublicOpenRooms(userId: String): Flow<List<MultiplayerRoom>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "rooms"
        emitAll(
            db.collection("rooms")
                .whereEqualTo("openLobbyKey", "PUBLIC_WAITING")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        MultiplayerRoom::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeRoom(roomCode: String, userId: String): Flow<MultiplayerRoom?> = flow {
        val code = roomCode.trim().uppercase()
        if (code.length != 6 || userId.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "rooms/$code"
        emitAll(
            db.collection("rooms").document(code)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            MultiplayerRoom::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createRoom(
        displayName: String,
        mode: String,
        difficulty: SudokuDifficulty,
        publicLobby: Boolean,
        puzzle: GeneratedPuzzle
    ): Result<String> {
        var path = "rooms"
        return try {
            val userId = requireUserId()
            val safeName = sanitizeDisplayName(displayName)
            val safeMode = if (mode == "COOP") "COOP" else "VERSUS"
            val visibility = if (publicLobby) "PUBLIC" else "PRIVATE"
            val openLobbyKey = if (publicLobby) "PUBLIC_WAITING" else "CLOSED"
            val initialClues = puzzle.puzzle.count { it in '1'..'9' }.toLong()
            val initialProgress = if (safeMode == "VERSUS") initialClues else 0L

            var code = SudokuEngine.generateRoomCode()
            // Ensure unique room code
            for (attempt in 0 until 4) {
                val snap = db.collection("rooms").document(code).get().await()
                if (!snap.exists()) break
                code = SudokuEngine.generateRoomCode()
            }

            val docRef = db.collection("rooms").document(code)
            path = docRef.path

            val payload = mapOf(
                "roomCode" to code,
                "hostUid" to userId,
                "hostName" to safeName,
                "mode" to safeMode,
                "difficulty" to difficulty.name,
                "visibility" to visibility,
                "openLobbyKey" to openLobbyKey,
                "status" to "WAITING",
                "puzzle" to puzzle.puzzle,
                "solution" to puzzle.solution,
                "boardState" to puzzle.puzzle,
                "memberUids" to listOf(userId),
                "playerNames" to mapOf(userId to safeName),
                "playerProgress" to mapOf(userId to initialProgress),
                "playerMistakes" to mapOf(userId to 0L),
                "playerHints" to mapOf(userId to 0L),
                "playerFinishSec" to mapOf(userId to -1L),
                "lastMoveBy" to "",
                "lastMoveIndex" to -1L,
                "winnerUid" to "",
                "winnerName" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinRoom(rawCode: String, displayName: String): Result<MultiplayerRoom> {
        val code = rawCode.trim().uppercase()
        val path = "rooms/$code"
        return try {
            val userId = requireUserId()
            require(code.length == 6 && code.all { it in 'A'..'Z' || it in '0'..'9' }) {
                "Room code must be 6 letters or digits."
            }
            val docRef = db.collection("rooms").document(code)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalArgumentException("Room $code not found. Check the code and try again."))
            }
            val room = snap.toObject(
                MultiplayerRoom::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalStateException("Could not parse room $code."))

            if (userId in room.memberUids) {
                return Result.success(room)
            }
            if (room.status != "WAITING") {
                return Result.failure(IllegalStateException("Match $code has already started."))
            }
            if (room.memberUids.size >= 4) {
                return Result.failure(IllegalStateException("Room $code is already full (4/4 players)."))
            }

            val safeName = sanitizeDisplayName(displayName)
            val initialProgress = if (room.mode == "VERSUS") {
                room.puzzle.count { it in '1'..'9' }.toLong()
            } else {
                0L
            }

            docRef.update(
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(userId),
                    "playerNames.$userId" to safeName,
                    "playerProgress.$userId" to initialProgress,
                    "playerMistakes.$userId" to 0L,
                    "playerHints.$userId" to 0L,
                    "playerFinishSec.$userId" to -1L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val updated = docRef.get().await().toObject(
                MultiplayerRoom::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: room
            Result.success(updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun startRoomMatch(roomCode: String): Result<Unit> {
        val code = roomCode.trim().uppercase()
        val path = "rooms/$code"
        return try {
            requireUserId()
            db.collection("rooms").document(code)
                .update(
                    mapOf(
                        "status" to "PLAYING",
                        "openLobbyKey" to "CLOSED",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateVersusProgress(
        roomCode: String,
        progress: Int,
        mistakes: Int,
        hints: Int,
        finished: Boolean,
        finishSec: Long,
        displayName: String
    ): Result<Unit> {
        val code = roomCode.trim().uppercase()
        val path = "rooms/$code"
        return try {
            val userId = requireUserId()
            val safeName = sanitizeDisplayName(displayName)
            val updates = mutableMapOf<String, Any>(
                "playerProgress.$userId" to progress.toLong().coerceIn(0L, 81L),
                "playerMistakes.$userId" to mistakes.toLong().coerceIn(0L, 100L),
                "playerHints.$userId" to hints.toLong().coerceIn(0L, 81L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (finished) {
                updates["playerFinishSec.$userId"] = finishSec.coerceIn(1L, 864_000L)
                updates["status"] = "FINISHED"
                updates["winnerUid"] = userId
                updates["winnerName"] = safeName
            }
            db.collection("rooms").document(code).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun submitCoopMove(
        roomCode: String,
        boardState: String,
        correctCellAdded: Boolean,
        mistakeMade: Boolean,
        hintUsed: Boolean,
        lastMoveBy: String,
        lastMoveIndex: Int,
        solved: Boolean,
        finishSec: Long
    ): Result<Unit> {
        val code = roomCode.trim().uppercase()
        val path = "rooms/$code"
        return try {
            val userId = requireUserId()
            require(boardState.length == 81) { "Board state must be 81 chars" }
            val updates = mutableMapOf<String, Any>(
                "boardState" to boardState,
                "lastMoveBy" to sanitizeDisplayName(lastMoveBy),
                "lastMoveIndex" to lastMoveIndex.toLong().coerceIn(-1L, 80L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (correctCellAdded) {
                updates["playerProgress.$userId"] = FieldValue.increment(1L)
            }
            if (mistakeMade) {
                updates["playerMistakes.$userId"] = FieldValue.increment(1L)
            }
            if (hintUsed) {
                updates["playerHints.$userId"] = FieldValue.increment(1L)
            }
            if (solved) {
                updates["playerFinishSec.$userId"] = finishSec.coerceIn(1L, 864_000L)
                updates["status"] = "FINISHED"
                updates["winnerUid"] = "COOP_TEAM"
                updates["winnerName"] = "Co-op Squad"
            }
            db.collection("rooms").document(code).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteWaitingRoom(roomCode: String): Result<Unit> {
        val code = roomCode.trim().uppercase()
        val path = "rooms/$code"
        return try {
            requireUserId()
            db.collection("rooms").document(code).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- 4. LEADERBOARDS ---

    fun observeLeaderboard(tier: String, userId: String): Flow<List<LeaderboardEntry>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val safeTier = if (tier in setOf("ALL", "CLASSIC", "HARD", "EXPERT", "MASTER", "EXTREME")) tier else "ALL"
        val path = "leaderboards/$safeTier/entries"
        emitAll(
            db.collection("leaderboards").document(safeTier)
                .collection("entries")
                .orderBy("score", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        LeaderboardEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    // --- 5. GLOBAL CHAT ---

    fun observeChatChannel(channel: ChatChannel, userId: String): Flow<List<ChatMessage>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "chat_channels/${channel.id}/messages"
        emitAll(
            db.collection("chat_channels").document(channel.id)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(60)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).reversed()
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun sendChatMessage(
        channel: ChatChannel,
        displayName: String,
        text: String,
        roomCode: String = ""
    ): Result<Unit> {
        var path = "chat_channels/${channel.id}/messages"
        return try {
            val userId = requireUserId()
            val cleanedText = text.trim().take(300)
            require(cleanedText.isNotEmpty()) { "Message cannot be empty" }
            val cleanedCode = roomCode.trim().uppercase()
            val safeCode = if (cleanedCode.length == 6 && cleanedCode.all { it in 'A'..'Z' || it in '0'..'9' }) {
                cleanedCode
            } else {
                ""
            }
            val docRef = db.collection("chat_channels").document(channel.id)
                .collection("messages").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to userId,
                    "displayName" to sanitizeDisplayName(displayName),
                    "channel" to channel.id,
                    "text" to cleanedText,
                    "roomCode" to safeCode,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteChatMessage(channel: ChatChannel, messageId: String): Result<Unit> {
        val path = "chat_channels/${channel.id}/messages/$messageId"
        return try {
            requireUserId()
            require(messageId.isNotBlank()) { "Message ID cannot be blank" }
            db.collection("chat_channels").document(channel.id)
                .collection("messages").document(messageId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
