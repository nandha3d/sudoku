package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.SavedGame
import com.example.data.UiState
import com.example.data.UserProfile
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
fun PlayScreen(
    viewModel: SudokuArenaViewModel,
    onNavigateToMultiplayer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val profile by viewModel.userProfile.collectAsStateWithLifecycle()
    val savedGamesState by viewModel.savedGamesState.collectAsStateWithLifecycle()
    val boardState by viewModel.boardState.collectAsStateWithLifecycle()

    var showBoard by remember { mutableStateOf(false) }
    var zenModeToggle by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }

    val activeSoloBoard = showBoard && !boardState.isMultiplayer && (boardState.hasActiveGame || boardState.generating)

    if (activeSoloBoard) {
        BackHandler { showBoard = false }
        SoloGamePlayView(
            state = boardState,
            onBack = { showBoard = false },
            onSelectCell = viewModel::selectCell,
            onInputDigit = viewModel::inputDigit,
            onErase = viewModel::eraseSelectedCell,
            onUndo = viewModel::undoMove,
            onToggleNotes = viewModel::toggleNotesMode,
            onAutoNotes = viewModel::autoFillAllNotes,
            onRequestHint = viewModel::requestHint,
            onApplyHint = viewModel::applyActiveHint,
            onDismissHint = viewModel::dismissHint,
            onTogglePause = viewModel::togglePause,
            onStartNew = { diff ->
                viewModel.startNewSoloGame(diff, zenModeToggle)
            },
            modifier = modifier
        )
        return
    }

    if (showRenameDialog) {
        var nameInput by remember(profile) { mutableStateOf(profile?.displayName ?: "") }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Edit Arena Name") },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { if (it.length <= 40) nameInput = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("rename_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateDisplayName(nameInput)
                        showRenameDialog = false
                    },
                    modifier = Modifier.testTag("rename_save_button")
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Profile & Stats Card
            item {
                ArenaProfileHeroCard(
                    profile = profile,
                    onEditName = { showRenameDialog = true },
                    onOpenFriends = onNavigateToMultiplayer
                )
            }

            // Active Cloud-Saved Solo Games
            val activeSaved = (savedGamesState as? UiState.Success)?.data
                ?.filter { it.status == "ACTIVE" }
                .orEmpty()

            if (activeSaved.isNotEmpty()) {
                item {
                    Text(
                        text = "Continue Playing",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                items(activeSaved.take(3), key = { it.id }) { saved ->
                    SavedGameRowCard(
                        saved = saved,
                        onResume = {
                            viewModel.resumeSavedGame(saved)
                            showBoard = true
                        },
                        onDelete = { viewModel.deleteSavedGame(saved.id) }
                    )
                }
            }

            // Solo Challenge Header + Zen Practice toggle
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Solo Challenges",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "5 tiers from Classic to Diabolical Extreme",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Spa,
                            contentDescription = "Zen mode",
                            tint = if (zenModeToggle) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Zen",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(6.dp))
                        Switch(
                            checked = zenModeToggle,
                            onCheckedChange = { zenModeToggle = it },
                            modifier = Modifier.testTag("zen_mode_switch")
                        )
                    }
                }
            }

            // 5 Difficulty Tiers
            items(SudokuDifficulty.entries, key = { it.name }) { diff ->
                DifficultyLaunchCard(
                    difficulty = diff,
                    onStart = {
                        viewModel.startNewSoloGame(diff, zenModeToggle)
                        showBoard = true
                    }
                )
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun ArenaProfileHeroCard(
    profile: UserProfile?,
    onEditName: () -> Unit,
    onOpenFriends: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_arena_hero_1796484379663),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = 0.24f,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f),
                                MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.65f)
                            )
                        )
                    )
            )
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "WELCOME BACK",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = profile?.displayName ?: "Sudoku Player",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            IconButton(
                                onClick = onEditName,
                                modifier = Modifier.size(34.dp).testTag("edit_display_name_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = "Edit display name",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                    Button(
                        onClick = onOpenFriends,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier.testTag("hero_play_friends_button")
                    ) {
                        Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Play Friends", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatMiniPill(
                        label = "Rating",
                        value = "${profile?.totalScore ?: 0}",
                        accent = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                    StatMiniPill(
                        label = "Solved",
                        value = "${profile?.gamesWon ?: 0}",
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    StatMiniPill(
                        label = "MP Wins",
                        value = "${profile?.multiplayerWins ?: 0}",
                        accent = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f)
                    )
                    StatMiniPill(
                        label = "Streak",
                        value = "${profile?.currentStreak ?: 0}",
                        accent = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatMiniPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                fontFamily = JetBrainsMonoFamily,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SavedGameRowCard(
    saved: SavedGame,
    onResume: () -> Unit,
    onDelete: () -> Unit
) {
    val diff = SudokuDifficulty.fromRaw(saved.difficulty)
    val filled = saved.boardState.count { it in '1'..'9' }
    val progress = (filled / 81f).coerceIn(0f, 1f)

    Surface(
        onClick = onResume,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .testTag("saved_game_card_${saved.id}")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DifficultyBadge(diff.label, diff.tierBadge)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = SudokuScoreCalculator.formatDuration(saved.elapsedSec),
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "$filled/81",
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            }
            Spacer(Modifier.width(8.dp))
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_saved_${saved.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Delete saved puzzle",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Resume",
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun DifficultyLaunchCard(
    difficulty: SudokuDifficulty,
    onStart: () -> Unit
) {
    Surface(
        onClick = onStart,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .testTag("launch_difficulty_${difficulty.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DifficultyBadge(difficulty.label, difficulty.tierBadge)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "+${difficulty.baseScore} pts",
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = difficulty.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(12.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Play",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Play ${difficulty.label}",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SoloGamePlayView(
    state: ActiveBoardState,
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
    onTogglePause: () -> Unit,
    onStartNew: (SudokuDifficulty) -> Unit,
    modifier: Modifier = Modifier
) {
    if (state.generating) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Crafting unique ${state.difficulty.label} puzzle…",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }
        return
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top bar: Back, Difficulty, Mistakes, Timer, Pause
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("solo_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to puzzles"
                        )
                    }
                    DifficultyBadge(state.difficulty.label, state.difficulty.tierBadge)
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (!state.zenMode && state.mistakes >= 2) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (state.zenMode) Icons.Filled.Spa else Icons.Filled.Warning,
                                contentDescription = "Mistakes",
                                tint = if (state.zenMode) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (state.zenMode) "Zen (${state.mistakes})" else "${state.mistakes}/${state.maxMistakes}",
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Timer,
                                contentDescription = "Elapsed time",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = SudokuScoreCalculator.formatDuration(state.elapsedSec),
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    IconButton(
                        onClick = onTogglePause,
                        modifier = Modifier.size(36.dp).testTag("solo_pause_button")
                    ) {
                        Icon(
                            imageVector = if (state.paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                            contentDescription = if (state.paused) "Resume" else "Pause"
                        )
                    }
                }
            }

            // Completion / Failure Banner
            if (state.status == "COMPLETED" || state.status == "FAILED") {
                val won = state.status == "COMPLETED"
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (won) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth().testTag("solo_result_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = if (won) Icons.Filled.EmojiEvents else Icons.Filled.LocalFireDepartment,
                            contentDescription = null,
                            tint = if (won) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (won) "${state.difficulty.label} Mastered!" else "3 Mistakes Reached",
                            style = MaterialTheme.typography.titleLarge,
                            color = if (won) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (won) {
                                "Time ${SudokuScoreCalculator.formatDuration(state.elapsedSec)} • Hints ${state.hintsUsed} • +${state.earnedScore ?: state.difficulty.baseScore} Rating synced to Leaderboard"
                            } else {
                                "Try again or enable Zen mode to practice without mistake limits."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (won) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = onBack) {
                                Text("Hub")
                            }
                            Button(
                                onClick = { onStartNew(state.difficulty) },
                                modifier = Modifier.testTag("play_again_button")
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("New ${state.difficulty.label}")
                            }
                        }
                    }
                }
            }

            // Step-by-Step Hint Explanation Banner
            HintExplanationBanner(
                hint = state.activeHint,
                onApply = onApplyHint,
                onDismiss = onDismissHint
            )

            // 9x9 Tactile Sudoku Grid
            SudokuGridBoard(
                state = state,
                onCellSelected = onSelectCell,
                onResumeFromPause = onTogglePause
            )

            // Pro Tool Bar (Undo, Erase, Notes, Auto-Fill Notes, Logical Hint)
            SudokuToolBar(
                notesMode = state.notesMode,
                canUndo = state.undoStack.isNotEmpty(),
                isCoop = false,
                onUndo = onUndo,
                onErase = onErase,
                onToggleNotes = onToggleNotes,
                onAutoNotes = onAutoNotes,
                onHint = onRequestHint
            )

            // 1–9 Number Pad with live remaining counts
            SudokuNumberPad(
                board = state.board,
                solution = state.solution,
                notesMode = state.notesMode,
                onDigitClick = onInputDigit
            )

            Spacer(Modifier.height(12.dp))
        }
    }
}
