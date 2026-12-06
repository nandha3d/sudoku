package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Player",
    val gamesPlayed: Long = 0L,
    val gamesWon: Long = 0L,
    val multiplayerWins: Long = 0L,
    val currentStreak: Long = 0L,
    val bestStreak: Long = 0L,
    val totalScore: Long = 0L,
    val hintsUsedTotal: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedGame(
    @DocumentId val id: String = "",
    val userId: String = "",
    val difficulty: String = "CLASSIC",
    val puzzle: String = "",
    val solution: String = "",
    val boardState: String = "",
    val notes: String = "",
    val elapsedSec: Long = 0L,
    val mistakes: Long = 0L,
    val hintsUsed: Long = 0L,
    val status: String = "ACTIVE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MultiplayerRoom(
    @DocumentId val id: String = "",
    val roomCode: String = "",
    val hostUid: String = "",
    val hostName: String = "",
    val mode: String = "VERSUS",
    val difficulty: String = "HARD",
    val visibility: String = "PUBLIC",
    val openLobbyKey: String = "PUBLIC_WAITING",
    val status: String = "WAITING",
    val puzzle: String = "",
    val solution: String = "",
    val boardState: String = "",
    val memberUids: List<String> = emptyList(),
    val playerNames: Map<String, String> = emptyMap(),
    val playerProgress: Map<String, Long> = emptyMap(),
    val playerMistakes: Map<String, Long> = emptyMap(),
    val playerHints: Map<String, Long> = emptyMap(),
    val playerFinishSec: Map<String, Long> = emptyMap(),
    val lastMoveBy: String = "",
    val lastMoveIndex: Long = -1L,
    val winnerUid: String = "",
    val winnerName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LeaderboardEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Player",
    val difficulty: String = "ALL",
    val score: Long = 0L,
    val bestTimeSec: Long = 0L,
    val gamesWon: Long = 0L,
    val multiplayerWins: Long = 0L,
    val bestStreak: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Player",
    val channel: String = "GLOBAL",
    val text: String = "",
    val roomCode: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class ChatChannel(val id: String, val label: String, val description: String) {
    GLOBAL("GLOBAL", "Global", "Live arena chat with players worldwide"),
    LFG("LFG", "Find Match", "Share room codes and invite opponents"),
    STRATEGY("STRATEGY", "Strategy", "Discuss X-Wings, chains, and Master tactics");

    companion object {
        fun fromRaw(raw: String): ChatChannel =
            entries.firstOrNull { it.id == raw } ?: GLOBAL
    }
}
