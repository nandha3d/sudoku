package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ChatChannel
import com.example.data.ChatMessage
import com.example.data.LeaderboardEntry
import com.example.data.MultiplayerRoom
import com.example.data.SavedGame
import com.example.data.SudokuRepository
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.sudoku.MoveSnapshot
import com.example.sudoku.SudokuDifficulty
import com.example.sudoku.SudokuEngine
import com.example.sudoku.SudokuHint
import com.example.sudoku.SudokuHintEngine
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ActiveBoardState(
    val savedGameId: String? = null,
    val roomCode: String? = null,
    val isMultiplayer: Boolean = false,
    val isCoop: Boolean = false,
    val difficulty: SudokuDifficulty = SudokuDifficulty.HARD,
    val puzzle: IntArray = IntArray(81),
    val solution: IntArray = IntArray(81),
    val board: IntArray = IntArray(81),
    val notes: IntArray = IntArray(81),
    val selectedCell: Int? = null,
    val notesMode: Boolean = false,
    val zenMode: Boolean = false,
    val paused: Boolean = false,
    val elapsedSec: Long = 0L,
    val mistakes: Int = 0,
    val maxMistakes: Int = 3,
    val hintsUsed: Int = 0,
    val activeHint: SudokuHint? = null,
    val undoStack: List<MoveSnapshot> = emptyList(),
    val status: String = "IDLE", // IDLE, PLAYING, COMPLETED, FAILED
    val earnedScore: Long? = null,
    val generating: Boolean = false,
    val lastCoopMoveIndex: Int = -1,
    val lastCoopMoveBy: String = ""
) {
    val hasActiveGame: Boolean get() = status != "IDLE" && puzzle.any { it != 0 }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SudokuArenaViewModel(
    private val repository: SudokuRepository,
    val currentUserId: String,
    initialDisplayName: String
) : ViewModel() {

    private val _darkTheme = MutableStateFlow(true)
    val darkTheme: StateFlow<Boolean> = _darkTheme.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _boardState = MutableStateFlow(ActiveBoardState())
    val boardState: StateFlow<ActiveBoardState> = _boardState.asStateFlow()

    private val _activeRoomCode = MutableStateFlow<String?>(null)
    val activeRoomCode: StateFlow<String?> = _activeRoomCode.asStateFlow()

    private val _selectedLeaderboardTier = MutableStateFlow("ALL")
    val selectedLeaderboardTier: StateFlow<String> = _selectedLeaderboardTier.asStateFlow()

    private val _selectedChatChannel = MutableStateFlow(ChatChannel.GLOBAL)
    val selectedChatChannel: StateFlow<ChatChannel> = _selectedChatChannel.asStateFlow()

    private val _roomActionBusy = MutableStateFlow(false)
    val roomActionBusy: StateFlow<Boolean> = _roomActionBusy.asStateFlow()

    private var timerJob: Job? = null
    private var syncedMultiplayerRoomKey: String? = null
    private var recordedMultiplayerFinishCode: String? = null

    val userProfile: StateFlow<UserProfile?> = repository.observeUserProfile(currentUserId)
        .catch { error ->
            val fsError = unwrapOrThrowCancellation(error)
            Log.w(TAG, "Error observing profile", fsError)
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val savedGamesState: StateFlow<UiState<List<SavedGame>>> =
        repository.observeSavedGames(currentUserId).toUiStateFlow("saved games")

    val myRoomsState: StateFlow<UiState<List<MultiplayerRoom>>> =
        repository.observeMyRooms(currentUserId).toUiStateFlow("your rooms")

    val publicRoomsState: StateFlow<UiState<List<MultiplayerRoom>>> =
        repository.observePublicOpenRooms(currentUserId).toUiStateFlow("public rooms")

    val activeRoom: StateFlow<MultiplayerRoom?> = _activeRoomCode
        .flatMapLatest { code ->
            if (code.isNullOrBlank()) flowOf(null)
            else repository.observeRoom(code, currentUserId)
        }
        .catch { error ->
            val fsError = unwrapOrThrowCancellation(error)
            Log.w(TAG, "Error observing room", fsError)
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val leaderboardState: StateFlow<UiState<List<LeaderboardEntry>>> = _selectedLeaderboardTier
        .flatMapLatest { tier -> repository.observeLeaderboard(tier, currentUserId) }
        .toUiStateFlow("leaderboard")

    val chatMessagesState: StateFlow<UiState<List<ChatMessage>>> = _selectedChatChannel
        .flatMapLatest { channel -> repository.observeChatChannel(channel, currentUserId) }
        .toUiStateFlow("chat messages")

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(initialDisplayName)
        }
        // Keep active multiplayer board synchronized with remote room updates
        viewModelScope.launch {
            activeRoom.collect { room ->
                if (room != null) {
                    syncMultiplayerRoomToBoard(room)
                }
            }
        }
    }

    private fun <T> Flow<T>.toUiStateFlow(label: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val rootError = unwrapOrThrowCancellation(error)
                Log.w(TAG, "Error observing $label", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    private fun unwrapOrThrowCancellation(error: Throwable): Throwable {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        return firestoreError ?: error
    }

    fun currentDisplayName(): String {
        val name = userProfile.value?.displayName?.trim()
        return if (!name.isNullOrEmpty()) name else "Sudoku Player"
    }

    fun toggleDarkTheme() {
        _darkTheme.value = !_darkTheme.value
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun updateDisplayName(newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) {
            showMessage("Display name cannot be empty.")
            return
        }
        viewModelScope.launch {
            repository.updateDisplayName(trimmed)
                .onSuccess { showMessage("Profile name updated to $trimmed") }
                .onFailure { showMessage(it.localizedMessage ?: "Failed to update name") }
        }
    }

    // --- SOLO GAME LIFECYCLE ---

    fun startNewSoloGame(difficulty: SudokuDifficulty, zenMode: Boolean = false) {
        _activeRoomCode.value = null
        syncedMultiplayerRoomKey = null
        _boardState.update { it.copy(generating = true, activeHint = null) }
        viewModelScope.launch {
            val generated = withContext(Dispatchers.Default) {
                SudokuEngine.generatePuzzle(difficulty)
            }
            val puzzleArr = SudokuEngine.stringToBoard(generated.puzzle)
            val solutionArr = SudokuEngine.stringToBoard(generated.solution)
            val savedId = repository.createSavedGame(generated).getOrNull()

            _boardState.value = ActiveBoardState(
                savedGameId = savedId,
                roomCode = null,
                isMultiplayer = false,
                isCoop = false,
                difficulty = difficulty,
                puzzle = puzzleArr,
                solution = solutionArr,
                board = puzzleArr.copyOf(),
                notes = IntArray(81),
                selectedCell = puzzleArr.indexOfFirst { it == 0 }.takeIf { it >= 0 },
                notesMode = false,
                zenMode = zenMode,
                paused = false,
                elapsedSec = 0L,
                mistakes = 0,
                maxMistakes = 3,
                hintsUsed = 0,
                status = "PLAYING",
                generating = false
            )
            startTimer()
        }
    }

    fun resumeSavedGame(saved: SavedGame) {
        _activeRoomCode.value = null
        syncedMultiplayerRoomKey = null
        val diff = SudokuDifficulty.fromRaw(saved.difficulty)
        val puzzleArr = SudokuEngine.stringToBoard(saved.puzzle)
        val solutionArr = SudokuEngine.stringToBoard(saved.solution)
        val boardArr = SudokuEngine.stringToBoard(saved.boardState)
        val notesArr = SudokuEngine.stringToNotes(saved.notes)

        _boardState.value = ActiveBoardState(
            savedGameId = saved.id,
            roomCode = null,
            isMultiplayer = false,
            isCoop = false,
            difficulty = diff,
            puzzle = puzzleArr,
            solution = solutionArr,
            board = boardArr,
            notes = notesArr,
            selectedCell = boardArr.indexOfFirst { it == 0 }.takeIf { it >= 0 },
            notesMode = false,
            zenMode = false,
            paused = false,
            elapsedSec = saved.elapsedSec,
            mistakes = saved.mistakes.toInt(),
            maxMistakes = 3,
            hintsUsed = saved.hintsUsed.toInt(),
            status = if (saved.status == "ACTIVE") "PLAYING" else saved.status,
            generating = false
        )
        if (saved.status == "ACTIVE") startTimer()
    }

    fun deleteSavedGame(gameId: String) {
        viewModelScope.launch {
            repository.deleteSavedGame(gameId)
                .onFailure { showMessage(it.localizedMessage ?: "Failed to delete saved game") }
        }
    }

    fun togglePause() {
        val state = _boardState.value
        if (state.isMultiplayer || state.status != "PLAYING") return
        val nextPaused = !state.paused
        _boardState.update { it.copy(paused = nextPaused) }
        if (nextPaused) {
            persistSoloProgress()
        }
    }

    fun toggleNotesMode() {
        _boardState.update { it.copy(notesMode = !it.notesMode) }
    }

    fun toggleZenMode() {
        val state = _boardState.value
        if (state.isMultiplayer) return
        _boardState.update { it.copy(zenMode = !it.zenMode) }
    }

    fun selectCell(index: Int) {
        if (index !in 0..80) return
        _boardState.update { it.copy(selectedCell = index) }
    }

    fun inputDigit(digit: Int) {
        if (digit !in 1..9) return
        val state = _boardState.value
        if (state.status != "PLAYING" || state.paused) return
        val cell = state.selectedCell ?: return
        if (state.puzzle[cell] != 0) return // Given clue is immutable

        // If cell already correctly locked, ignore edits in multiplayer coop
        if (state.isCoop && state.board[cell] == state.solution[cell]) return

        if (state.notesMode) {
            if (state.board[cell] != 0) return
            val bit = 1 shl digit
            val nextNotes = state.notes.copyOf()
            nextNotes[cell] = nextNotes[cell] xor bit
            val nextUndo = (state.undoStack + MoveSnapshot(state.board.copyOf(), state.notes.copyOf())).takeLast(40)
            _boardState.update {
                it.copy(notes = nextNotes, undoStack = nextUndo, activeHint = null)
            }
            if (!state.isMultiplayer) persistSoloProgress()
            return
        }

        val nextBoard = state.board.copyOf()
        val prevValue = nextBoard[cell]
        if (prevValue == digit) return

        val nextUndo = (state.undoStack + MoveSnapshot(state.board.copyOf(), state.notes.copyOf())).takeLast(40)
        nextBoard[cell] = digit
        val isCorrect = state.solution[cell] == digit
        val nextMistakes = if (isCorrect) state.mistakes else state.mistakes + 1
        val nextNotes = if (isCorrect) {
            SudokuEngine.clearPeerNotes(state.notes, cell, digit)
        } else {
            val copy = state.notes.copyOf()
            copy[cell] = 0
            copy
        }

        val solved = SudokuEngine.isSolved(nextBoard, state.solution)
        val failed = !state.isMultiplayer && !state.zenMode && nextMistakes >= state.maxMistakes
        val nextStatus = when {
            solved -> "COMPLETED"
            failed -> "FAILED"
            else -> "PLAYING"
        }

        _boardState.update {
            it.copy(
                board = nextBoard,
                notes = nextNotes,
                mistakes = nextMistakes,
                undoStack = nextUndo,
                activeHint = null,
                status = nextStatus
            )
        }

        if (nextStatus != "PLAYING") stopTimer()

        if (state.isMultiplayer && state.roomCode != null) {
            handleMultiplayerMoveSync(
                roomCode = state.roomCode,
                isCoop = state.isCoop,
                board = nextBoard,
                solution = state.solution,
                cellIndex = cell,
                isCorrect = isCorrect,
                mistakes = nextMistakes,
                hintsUsed = state.hintsUsed,
                hintUsedNow = false,
                solved = solved,
                elapsedSec = state.elapsedSec,
                difficulty = state.difficulty
            )
        } else {
            persistSoloProgress(overrideStatus = if (solved) "COMPLETED" else if (failed) "FAILED" else "ACTIVE")
            if (solved || failed) {
                viewModelScope.launch {
                    val score = repository.recordGameResult(
                        difficulty = state.difficulty,
                        elapsedSec = state.elapsedSec,
                        mistakes = nextMistakes,
                        hintsUsed = state.hintsUsed,
                        won = solved,
                        multiplayerWin = false
                    ).getOrNull()
                    if (solved && score != null) {
                        _boardState.update { it.copy(earnedScore = score) }
                    }
                }
            }
        }
    }

    fun eraseSelectedCell() {
        val state = _boardState.value
        if (state.status != "PLAYING" || state.paused) return
        val cell = state.selectedCell ?: return
        if (state.puzzle[cell] != 0) return
        if (state.isCoop && state.board[cell] == state.solution[cell]) return
        if (state.board[cell] == 0 && state.notes[cell] == 0) return

        val nextUndo = (state.undoStack + MoveSnapshot(state.board.copyOf(), state.notes.copyOf())).takeLast(40)
        val nextBoard = state.board.copyOf()
        val nextNotes = state.notes.copyOf()
        nextBoard[cell] = 0
        nextNotes[cell] = 0

        _boardState.update {
            it.copy(board = nextBoard, notes = nextNotes, undoStack = nextUndo, activeHint = null)
        }
        if (state.isMultiplayer && state.isCoop && state.roomCode != null) {
            viewModelScope.launch {
                repository.submitCoopMove(
                    roomCode = state.roomCode,
                    boardState = SudokuEngine.boardToString(nextBoard),
                    correctCellAdded = false,
                    mistakeMade = false,
                    hintUsed = false,
                    lastMoveBy = currentDisplayName(),
                    lastMoveIndex = cell,
                    solved = false,
                    finishSec = state.elapsedSec
                )
            }
        } else if (!state.isMultiplayer) {
            persistSoloProgress()
        }
    }

    fun undoMove() {
        val state = _boardState.value
        if (state.status != "PLAYING" || state.paused || state.isCoop) return
        val last = state.undoStack.lastOrNull() ?: return
        _boardState.update {
            it.copy(
                board = last.board.copyOf(),
                notes = last.notes.copyOf(),
                undoStack = it.undoStack.dropLast(1),
                activeHint = null
            )
        }
        if (!state.isMultiplayer) persistSoloProgress()
    }

    fun autoFillAllNotes() {
        val state = _boardState.value
        if (state.status != "PLAYING" || state.paused) return
        val nextUndo = (state.undoStack + MoveSnapshot(state.board.copyOf(), state.notes.copyOf())).takeLast(40)
        val computed = SudokuEngine.computeAutoNotes(state.board)
        _boardState.update {
            it.copy(notes = computed, undoStack = nextUndo)
        }
        showMessage("All valid pencil-mark candidates filled.")
        if (!state.isMultiplayer) persistSoloProgress()
    }

    fun requestHint() {
        val state = _boardState.value
        if (state.status != "PLAYING" || state.paused) return
        val hint = SudokuHintEngine.computeHint(
            board = state.board,
            solution = state.solution,
            selectedCell = state.selectedCell
        )
        if (hint == null) {
            showMessage("Puzzle is already solved!")
            return
        }
        _boardState.update {
            it.copy(selectedCell = hint.cellIndex, activeHint = hint)
        }
    }

    fun dismissHint() {
        _boardState.update { it.copy(activeHint = null) }
    }

    fun applyActiveHint() {
        val state = _boardState.value
        val hint = state.activeHint ?: return
        if (state.status != "PLAYING" || state.paused) return

        val nextUndo = (state.undoStack + MoveSnapshot(state.board.copyOf(), state.notes.copyOf())).takeLast(40)
        val nextBoard = state.board.copyOf()
        nextBoard[hint.cellIndex] = hint.digit
        val nextNotes = SudokuEngine.clearPeerNotes(state.notes, hint.cellIndex, hint.digit)
        val nextHints = state.hintsUsed + 1
        val solved = SudokuEngine.isSolved(nextBoard, state.solution)

        _boardState.update {
            it.copy(
                board = nextBoard,
                notes = nextNotes,
                hintsUsed = nextHints,
                undoStack = nextUndo,
                activeHint = null,
                status = if (solved) "COMPLETED" else "PLAYING"
            )
        }

        if (solved) stopTimer()

        if (state.isMultiplayer && state.roomCode != null) {
            handleMultiplayerMoveSync(
                roomCode = state.roomCode,
                isCoop = state.isCoop,
                board = nextBoard,
                solution = state.solution,
                cellIndex = hint.cellIndex,
                isCorrect = true,
                mistakes = state.mistakes,
                hintsUsed = nextHints,
                hintUsedNow = true,
                solved = solved,
                elapsedSec = state.elapsedSec,
                difficulty = state.difficulty
            )
        } else {
            persistSoloProgress(overrideStatus = if (solved) "COMPLETED" else "ACTIVE")
            if (solved) {
                viewModelScope.launch {
                    val score = repository.recordGameResult(
                        difficulty = state.difficulty,
                        elapsedSec = state.elapsedSec,
                        mistakes = state.mistakes,
                        hintsUsed = nextHints,
                        won = true,
                        multiplayerWin = false
                    ).getOrNull()
                    if (score != null) {
                        _boardState.update { it.copy(earnedScore = score) }
                    }
                }
            }
        }
    }

    private fun persistSoloProgress(overrideStatus: String = "ACTIVE") {
        val state = _boardState.value
        val gameId = state.savedGameId ?: return
        if (state.isMultiplayer) return
        viewModelScope.launch {
            repository.updateSavedGame(
                gameId = gameId,
                boardState = SudokuEngine.boardToString(state.board),
                notes = SudokuEngine.notesToString(state.notes),
                elapsedSec = state.elapsedSec,
                mistakes = state.mistakes,
                hintsUsed = state.hintsUsed,
                status = overrideStatus
            )
        }
    }

    // --- MULTIPLAYER ROOMS ---

    fun createMultiplayerRoom(
        mode: String,
        difficulty: SudokuDifficulty,
        publicLobby: Boolean,
        onCreated: (String) -> Unit = {}
    ) {
        _roomActionBusy.value = true
        viewModelScope.launch {
            val puzzle = withContext(Dispatchers.Default) {
                SudokuEngine.generatePuzzle(difficulty)
            }
            val result = repository.createRoom(
                displayName = currentDisplayName(),
                mode = mode,
                difficulty = difficulty,
                publicLobby = publicLobby,
                puzzle = puzzle
            )
            _roomActionBusy.value = false
            result.onSuccess { code ->
                _activeRoomCode.value = code
                showMessage("Room $code created! Share the code with friends.")
                onCreated(code)
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "Could not create room")
            }
        }
    }

    fun joinMultiplayerRoom(code: String, onJoined: (String) -> Unit = {}) {
        val cleaned = code.trim().uppercase()
        if (cleaned.length != 6) {
            showMessage("Enter a valid 6-character room code.")
            return
        }
        _roomActionBusy.value = true
        viewModelScope.launch {
            val result = repository.joinRoom(cleaned, currentDisplayName())
            _roomActionBusy.value = false
            result.onSuccess { room ->
                _activeRoomCode.value = room.roomCode
                showMessage("Joined room ${room.roomCode}!")
                onJoined(room.roomCode)
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "Failed to join room $cleaned")
            }
        }
    }

    fun openExistingRoom(roomCode: String) {
        _activeRoomCode.value = roomCode.trim().uppercase()
    }

    fun leaveRoomView() {
        _activeRoomCode.value = null
        syncedMultiplayerRoomKey = null
        stopTimer()
    }

    fun startMultiplayerMatch(roomCode: String) {
        viewModelScope.launch {
            repository.startRoomMatch(roomCode)
                .onFailure { showMessage(it.localizedMessage ?: "Could not start match") }
        }
    }

    fun deleteWaitingRoom(roomCode: String) {
        viewModelScope.launch {
            repository.deleteWaitingRoom(roomCode)
                .onSuccess {
                    if (_activeRoomCode.value == roomCode) {
                        _activeRoomCode.value = null
                    }
                    showMessage("Room $roomCode closed.")
                }
                .onFailure { showMessage(it.localizedMessage ?: "Could not close room") }
        }
    }

    fun shareRoomInviteToChat(room: MultiplayerRoom) {
        val diffLabel = SudokuDifficulty.fromRaw(room.difficulty).label
        val modeLabel = if (room.mode == "COOP") "Co-op" else "Versus Race"
        val message = "Join my $diffLabel $modeLabel Sudoku match! Tap to enter Room ${room.roomCode}."
        viewModelScope.launch {
            repository.sendChatMessage(
                channel = ChatChannel.LFG,
                displayName = currentDisplayName(),
                text = message,
                roomCode = room.roomCode
            ).onSuccess {
                showMessage("Room invite posted to Find Match chat!")
            }.onFailure {
                showMessage(it.localizedMessage ?: "Failed to post invite")
            }
        }
    }

    private fun syncMultiplayerRoomToBoard(room: MultiplayerRoom) {
        val isCoop = room.mode == "COOP"
        val diff = SudokuDifficulty.fromRaw(room.difficulty)
        val syncKey = "${room.roomCode}_${room.status}"

        if (room.status == "PLAYING") {
            val puzzleArr = SudokuEngine.stringToBoard(room.puzzle)
            val solutionArr = SudokuEngine.stringToBoard(room.solution)
            val remoteBoardArr = SudokuEngine.stringToBoard(room.boardState)

            if (syncedMultiplayerRoomKey != syncKey) {
                syncedMultiplayerRoomKey = syncKey
                val initialBoard = if (isCoop) remoteBoardArr else puzzleArr.copyOf()
                _boardState.value = ActiveBoardState(
                    savedGameId = null,
                    roomCode = room.roomCode,
                    isMultiplayer = true,
                    isCoop = isCoop,
                    difficulty = diff,
                    puzzle = puzzleArr,
                    solution = solutionArr,
                    board = initialBoard,
                    notes = IntArray(81),
                    selectedCell = initialBoard.indexOfFirst { it == 0 }.takeIf { it >= 0 },
                    notesMode = false,
                    zenMode = true,
                    paused = false,
                    elapsedSec = 0L,
                    mistakes = (room.playerMistakes[currentUserId] ?: 0L).toInt(),
                    hintsUsed = (room.playerHints[currentUserId] ?: 0L).toInt(),
                    status = "PLAYING",
                    lastCoopMoveIndex = room.lastMoveIndex.toInt(),
                    lastCoopMoveBy = room.lastMoveBy
                )
                startTimer()
            } else if (isCoop) {
                // Live Co-op remote board sync!
                _boardState.update { current ->
                    if (current.roomCode != room.roomCode) current
                    else {
                        var cleanedNotes = current.notes.copyOf()
                        for (i in 0 until 81) {
                            if (remoteBoardArr[i] != 0 && current.board[i] != remoteBoardArr[i]) {
                                if (remoteBoardArr[i] == solutionArr[i]) {
                                    cleanedNotes = SudokuEngine.clearPeerNotes(cleanedNotes, i, remoteBoardArr[i])
                                } else {
                                    cleanedNotes[i] = 0
                                }
                            }
                        }
                        current.copy(
                            board = remoteBoardArr,
                            notes = cleanedNotes,
                            lastCoopMoveIndex = room.lastMoveIndex.toInt(),
                            lastCoopMoveBy = room.lastMoveBy
                        )
                    }
                }
            }
        } else if (room.status == "FINISHED") {
            stopTimer()
            val cur = _boardState.value
            if (cur.roomCode == room.roomCode && cur.status != "COMPLETED") {
                _boardState.update {
                    it.copy(
                        board = if (isCoop) SudokuEngine.stringToBoard(room.boardState) else it.board,
                        status = "COMPLETED"
                    )
                }
            }
            if (recordedMultiplayerFinishCode != room.roomCode && currentUserId in room.memberUids) {
                recordedMultiplayerFinishCode = room.roomCode
                val iWon = room.winnerUid == currentUserId || room.winnerUid == "COOP_TEAM"
                viewModelScope.launch {
                    val score = repository.recordGameResult(
                        difficulty = diff,
                        elapsedSec = _boardState.value.elapsedSec.coerceAtLeast(1L),
                        mistakes = (room.playerMistakes[currentUserId] ?: 0L).toInt(),
                        hintsUsed = (room.playerHints[currentUserId] ?: 0L).toInt(),
                        won = iWon,
                        multiplayerWin = iWon
                    ).getOrNull()
                    if (score != null && iWon) {
                        _boardState.update { it.copy(earnedScore = score) }
                    }
                }
            }
        }
    }

    private fun handleMultiplayerMoveSync(
        roomCode: String,
        isCoop: Boolean,
        board: IntArray,
        solution: IntArray,
        cellIndex: Int,
        isCorrect: Boolean,
        mistakes: Int,
        hintsUsed: Int,
        hintUsedNow: Boolean,
        solved: Boolean,
        elapsedSec: Long,
        difficulty: SudokuDifficulty
    ) {
        viewModelScope.launch {
            if (isCoop) {
                repository.submitCoopMove(
                    roomCode = roomCode,
                    boardState = SudokuEngine.boardToString(board),
                    correctCellAdded = isCorrect,
                    mistakeMade = !isCorrect,
                    hintUsed = hintUsedNow,
                    lastMoveBy = currentDisplayName(),
                    lastMoveIndex = cellIndex,
                    solved = solved,
                    finishSec = elapsedSec.coerceAtLeast(1L)
                )
            } else {
                val correctCount = SudokuEngine.countCorrectCells(board, solution)
                repository.updateVersusProgress(
                    roomCode = roomCode,
                    progress = correctCount,
                    mistakes = mistakes,
                    hints = hintsUsed,
                    finished = solved,
                    finishSec = elapsedSec.coerceAtLeast(1L),
                    displayName = currentDisplayName()
                )
            }
            if (solved && recordedMultiplayerFinishCode != roomCode) {
                recordedMultiplayerFinishCode = roomCode
                val score = repository.recordGameResult(
                    difficulty = difficulty,
                    elapsedSec = elapsedSec.coerceAtLeast(1L),
                    mistakes = mistakes,
                    hintsUsed = hintsUsed,
                    won = true,
                    multiplayerWin = true
                ).getOrNull()
                if (score != null) {
                    _boardState.update { it.copy(earnedScore = score) }
                }
            }
        }
    }

    // --- LEADERBOARD & CHAT CONTROLS ---

    fun selectLeaderboardTier(tier: String) {
        _selectedLeaderboardTier.value = tier
    }

    fun selectChatChannel(channel: ChatChannel) {
        _selectedChatChannel.value = channel
    }

    fun sendChatMessage(text: String, attachedRoomCode: String = "") {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val channel = _selectedChatChannel.value
        viewModelScope.launch {
            repository.sendChatMessage(
                channel = channel,
                displayName = currentDisplayName(),
                text = trimmed,
                roomCode = attachedRoomCode
            ).onFailure { err ->
                showMessage(err.localizedMessage ?: "Failed to send message")
            }
        }
    }

    fun deleteChatMessage(messageId: String) {
        val channel = _selectedChatChannel.value
        viewModelScope.launch {
            repository.deleteChatMessage(channel, messageId)
                .onFailure { err -> showMessage(err.localizedMessage ?: "Failed to delete message") }
        }
    }

    // --- TIMER ---

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                _boardState.update { state ->
                    if (state.status == "PLAYING" && !state.paused) {
                        state.copy(elapsedSec = state.elapsedSec + 1L)
                    } else {
                        state
                    }
                }
            }
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    override fun onCleared() {
        super.onCleared()
        stopTimer()
    }

    private companion object {
        const val TAG = "SudokuArenaVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
