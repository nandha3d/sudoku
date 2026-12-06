package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SportsScore
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.MultiplayerRoom
import com.example.data.UiState
import com.example.sudoku.SudokuDifficulty
import com.example.sudoku.SudokuScoreCalculator
import com.example.ui.components.DifficultyBadge
import com.example.ui.components.HintExplanationBanner
import com.example.ui.components.SudokuGridBoard
import com.example.ui.components.SudokuNumberPad
import com.example.ui.components.SudokuToolBar
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.viewmodel.ActiveBoardState
import com.example.viewmodel.SudokuArenaViewModel

@Composable
fun MultiplayerScreen(
    viewModel: SudokuArenaViewModel,
    modifier: Modifier = Modifier
) {
    val myRoomsState by viewModel.myRoomsState.collectAsStateWithLifecycle()
    val publicRoomsState by viewModel.publicRoomsState.collectAsStateWithLifecycle()
    val activeRoom by viewModel.activeRoom.collectAsStateWithLifecycle()
    val boardState by viewModel.boardState.collectAsStateWithLifecycle()
    val busy by viewModel.roomActionBusy.collectAsStateWithLifecycle()

    var joinCodeInput by remember { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }

    val room = activeRoom
    if (room != null) {
        BackHandler { viewModel.leaveRoomView() }
        if (room.status == "WAITING") {
            WaitingRoomView(
                room = room,
                currentUserId = viewModel.currentUserId,
                onBack = viewModel::leaveRoomView,
                onStartMatch = { viewModel.startMultiplayerMatch(room.roomCode) },
                onCloseRoom = { viewModel.deleteWaitingRoom(room.roomCode) },
                onShareToChat = { viewModel.shareRoomInviteToChat(room) },
                onShowMessage = viewModel::showMessage,
                modifier = modifier
            )
        } else {
            LiveMultiplayerMatchView(
                room = room,
                boardState = boardState,
                currentUserId = viewModel.currentUserId,
                onBack = viewModel::leaveRoomView,
                onSelectCell = viewModel::selectCell,
                onInputDigit = viewModel::inputDigit,
                onErase = viewModel::eraseSelectedCell,
                onUndo = viewModel::undoMove,
                onToggleNotes = viewModel::toggleNotesMode,
                onAutoNotes = viewModel::autoFillAllNotes,
                onRequestHint = viewModel::requestHint,
                onApplyHint = viewModel::applyActiveHint,
                onDismissHint = viewModel::dismissHint,
                modifier = modifier
            )
        }
        return
    }

    if (showCreateDialog) {
        CreateRoomDialog(
            busy = busy,
            onDismiss = { showCreateDialog = false },
            onCreate = { mode, diff, isPublic ->
                viewModel.createMultiplayerRoom(mode, diff, isPublic) {
                    showCreateDialog = false
                }
            }
        )
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Action Card: Create Room + Join by Code across any network
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 3.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Play Across Any Network",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Create a Versus Race or Co-op board & share the 6-char code",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = { showCreateDialog = true },
                                enabled = !busy,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("create_room_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Create")
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = joinCodeInput,
                                onValueChange = { raw ->
                                    joinCodeInput = raw.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }.take(6)
                                },
                                placeholder = { Text("Enter 6-char room code") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("join_room_code_input")
                            )
                            Button(
                                onClick = {
                                    viewModel.joinMultiplayerRoom(joinCodeInput) {
                                        joinCodeInput = ""
                                    }
                                },
                                enabled = joinCodeInput.length == 6 && !busy,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier.height(54.dp).testTag("join_room_submit_button")
                            ) {
                                if (busy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text("Join", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // My Rooms Section
            item {
                Text(
                    text = "Your Matches",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            when (val state = myRoomsState) {
                is UiState.Loading -> {
                    item {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                is UiState.Success -> {
                    if (state.data.isEmpty()) {
                        item {
                            EmptyLobbyPlaceholder(
                                title = "No active friend rooms yet",
                                subtitle = "Create a room above or enter a friend's 6-character code to race or solve together."
                            )
                        }
                    } else {
                        items(state.data, key = { "my_${it.roomCode}" }) { r ->
                            RoomSummaryCard(
                                room = r,
                                actionLabel = when (r.status) {
                                    "WAITING" -> "Lobby"
                                    "PLAYING" -> "Play"
                                    else -> "Results"
                                },
                                onClick = { viewModel.openExistingRoom(r.roomCode) }
                            )
                        }
                    }
                }
            }

            // Open Public Rooms Section
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Public,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Open Public Arena",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            when (val state = publicRoomsState) {
                is UiState.Loading -> {
                    item {
                        Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                is UiState.Success -> {
                    val joinable = state.data.filter { viewModel.currentUserId !in it.memberUids && it.memberUids.size < 4 }
                    if (joinable.isEmpty()) {
                        item {
                            EmptyLobbyPlaceholder(
                                title = "No open public rooms waiting",
                                subtitle = "Create a Public room and post an invite in Find Match chat so players worldwide can join!"
                            )
                        }
                    } else {
                        items(joinable, key = { "pub_${it.roomCode}" }) { r ->
                            RoomSummaryCard(
                                room = r,
                                actionLabel = "Join",
                                onClick = { viewModel.joinMultiplayerRoom(r.roomCode) }
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun CreateRoomDialog(
    busy: Boolean,
    onDismiss: () -> Unit,
    onCreate: (mode: String, difficulty: SudokuDifficulty, isPublic: Boolean) -> Unit
) {
    var selectedMode by remember { mutableStateOf("VERSUS") }
    var selectedDiff by remember { mutableStateOf(SudokuDifficulty.HARD) }
    var publicLobby by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Create Multiplayer Room") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Game Mode", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedMode == "VERSUS",
                        onClick = { selectedMode = "VERSUS" },
                        label = { Text("Versus Race") },
                        leadingIcon = { Icon(Icons.Filled.SportsScore, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("mode_versus_chip")
                    )
                    FilterChip(
                        selected = selectedMode == "COOP",
                        onClick = { selectedMode = "COOP" },
                        label = { Text("Co-op Board") },
                        leadingIcon = { Icon(Icons.Filled.Handshake, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("mode_coop_chip")
                    )
                }

                Text(
                    text = if (selectedMode == "VERSUS") {
                        "Up to 4 friends race on the exact same puzzle with live progress bars."
                    } else {
                        "Solve one shared Sudoku grid together in real time across any network."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text("Difficulty Level", style = MaterialTheme.typography.titleSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(SudokuDifficulty.entries) { diff ->
                        FilterChip(
                            selected = selectedDiff == diff,
                            onClick = { selectedDiff = diff },
                            label = { Text(diff.label) },
                            modifier = Modifier.testTag("room_diff_${diff.name.lowercase()}")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (publicLobby) "Public Arena Lobby" else "Private Invite Only",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = if (publicLobby) "Visible in Open Arena & joinable by code" else "Only friends with the 6-char code can join",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = publicLobby,
                        onCheckedChange = { publicLobby = it },
                        modifier = Modifier.testTag("room_public_switch")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(selectedMode, selectedDiff, publicLobby) },
                enabled = !busy,
                modifier = Modifier.testTag("confirm_create_room_button")
            ) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text("Create Room")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun RoomSummaryCard(
    room: MultiplayerRoom,
    actionLabel: String,
    onClick: () -> Unit
) {
    val diff = SudokuDifficulty.fromRaw(room.difficulty)
    val isCoop = room.mode == "COOP"

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .testTag("room_card_${room.roomCode}")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = room.roomCode,
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    DifficultyBadge(diff.label, diff.tierBadge)
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (isCoop) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = if (isCoop) "CO-OP" else "VERSUS",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isCoop) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Host: ${room.hostName} • ${room.memberUids.size}/4 players • ${room.status}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = onClick,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun WaitingRoomView(
    room: MultiplayerRoom,
    currentUserId: String,
    onBack: () -> Unit,
    onStartMatch: () -> Unit,
    onCloseRoom: () -> Unit,
    onShareToChat: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isHost = room.hostUid == currentUserId
    val diff = SudokuDifficulty.fromRaw(room.difficulty)

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 580.dp)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("waiting_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text("Match Lobby", style = MaterialTheme.typography.headlineSmall)
                }
                DifficultyBadge(diff.label, diff.tierBadge)
            }

            // Shareable Room Code Card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f), RoundedCornerShape(22.dp))
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (room.visibility == "PUBLIC") Icons.Filled.Public else Icons.Filled.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "${if (room.mode == "COOP") "CO-OP SHARED BOARD" else "VERSUS RACE"} • SHARE CODE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = room.roomCode,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 6.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("waiting_room_code_text")
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Sudoku Room Code", room.roomCode))
                                onShowMessage("Copied room code ${room.roomCode}")
                            },
                            modifier = Modifier.testTag("copy_room_code_button")
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy")
                        }
                        OutlinedButton(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        "Join my ${diff.label} Sudoku Arena match! Room Code: ${room.roomCode}"
                                    )
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Invite Friends"))
                            },
                            modifier = Modifier.testTag("share_room_intent_button")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = onShareToChat,
                        modifier = Modifier.testTag("post_invite_lfg_button")
                    ) {
                        Icon(Icons.Filled.Forum, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Post 1-Tap Invite to Global Find Match Chat")
                    }
                }
            }

            // Players Roster
            Text(
                text = "Players (${room.memberUids.size}/4)",
                style = MaterialTheme.typography.titleMedium
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                room.memberUids.forEachIndexed { idx, uid ->
                    val name = room.playerNames[uid] ?: "Player ${idx + 1}"
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = name.take(1).uppercase(),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = if (uid == currentUserId) "$name (You)" else name,
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (uid == room.hostUid) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.tertiaryContainer
                            ) {
                                Text(
                                    text = if (uid == room.hostUid) "HOST" else "READY",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (uid == room.hostUid) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            if (isHost) {
                Button(
                    onClick = onStartMatch,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("start_match_button")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Start Match Now", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onCloseRoom,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("close_room_button")
                ) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Close Waiting Room")
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "Waiting for ${room.hostName} to start the match…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveMultiplayerMatchView(
    room: MultiplayerRoom,
    boardState: ActiveBoardState,
    currentUserId: String,
    onBack: () -> Unit,
    onSelectCell: (Int) -> Unit,
    onInputDigit: (Int) -> Unit,
    onErase: () -> Unit,
    onUndo: () -> Unit,
    onToggleNotes: () -> Unit,
    onAutoNotes: () -> Unit,
    onRequestHint: () -> Unit,
    onApplyHint: () -> Unit,
    onDismissHint: () -> Unit,
    modifier: Modifier = Modifier
) {
    val diff = SudokuDifficulty.fromRaw(room.difficulty)
    val isCoop = room.mode == "COOP"

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("mp_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Leave match view")
                    }
                    Column {
                        Text(
                            text = "${if (isCoop) "Co-op" else "Versus"} • ${room.roomCode}",
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        DifficultyBadge(diff.label, diff.tierBadge)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = SudokuScoreCalculator.formatDuration(boardState.elapsedSec),
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }

            // Live Multiplayer Standings Strip
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isCoop && room.lastMoveBy.isNotBlank()) {
                        Text(
                            text = "Live Board • Last move by ${room.lastMoveBy}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    room.memberUids.forEach { uid ->
                        val name = room.playerNames[uid] ?: "Player"
                        val progress = (room.playerProgress[uid] ?: 0L).toInt()
                        val mistakes = (room.playerMistakes[uid] ?: 0L).toInt()
                        val ratio = if (isCoop) {
                            (progress / 40f).coerceIn(0f, 1f)
                        } else {
                            (progress / 81f).coerceIn(0f, 1f)
                        }
                        val isMe = uid == currentUserId

                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isMe) "$name (You)" else name,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isMe) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isMe) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (isCoop) "+$progress cells • $mistakes err" else "$progress/81 • $mistakes err",
                                    fontFamily = JetBrainsMonoFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            LinearProgressIndicator(
                                progress = { ratio },
                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                                color = if (isMe) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                            )
                        }
                    }
                }
            }

            // Finished Podium Banner
            if (room.status == "FINISHED") {
                val iWon = room.winnerUid == currentUserId || room.winnerUid == "COOP_TEAM"
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (iWon) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth().testTag("mp_finished_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Filled.EmojiEvents,
                            contentDescription = "Winner",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (room.winnerUid == "COOP_TEAM") {
                                "Squad Victory!"
                            } else if (iWon) {
                                "You Won the Race!"
                            } else {
                                "${room.winnerName} Won the Match"
                            },
                            style = MaterialTheme.typography.titleLarge
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (iWon) {
                                "Rating & Multiplayer Win synced to Global Leaderboards!"
                            } else {
                                "Great match! Head back to the lobby for a rematch."
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = onBack, modifier = Modifier.testTag("mp_return_lobby_button")) {
                            Text("Back to Lobby")
                        }
                    }
                }
            }

            // Hint Explanation Banner
            HintExplanationBanner(
                hint = boardState.activeHint,
                onApply = onApplyHint,
                onDismiss = onDismissHint
            )

            // Sudoku Grid
            SudokuGridBoard(
                state = boardState,
                onCellSelected = onSelectCell,
                onResumeFromPause = {}
            )

            // Tool Bar
            SudokuToolBar(
                notesMode = boardState.notesMode,
                canUndo = boardState.undoStack.isNotEmpty(),
                isCoop = isCoop,
                onUndo = onUndo,
                onErase = onErase,
                onToggleNotes = onToggleNotes,
                onAutoNotes = onAutoNotes,
                onHint = onRequestHint
            )

            // Number Pad
            SudokuNumberPad(
                board = boardState.board,
                solution = boardState.solution,
                notesMode = boardState.notesMode,
                onDigitClick = onInputDigit
            )

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun EmptyLobbyPlaceholder(title: String, subtitle: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Filled.Groups,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(32.dp)
            )
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
