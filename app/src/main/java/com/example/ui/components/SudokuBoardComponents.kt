package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sudoku.SudokuHint
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalSudokuBoardColors
import com.example.viewmodel.ActiveBoardState

@Composable
fun SudokuGridBoard(
    state: ActiveBoardState,
    onCellSelected: (Int) -> Unit,
    onResumeFromPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    val boardColors = LocalSudokuBoardColors.current
    val selected = state.selectedCell
    val selectedDigit = if (selected != null && selected in 0..80) state.board[selected] else 0
    val selectedRow = selected?.div(9)
    val selectedCol = selected?.rem(9)
    val selectedBox = if (selectedRow != null && selectedCol != null) {
        (selectedRow / 3) * 3 + (selectedCol / 3)
    } else null

    val hintCell = state.activeHint?.cellIndex
    val hintRelated = state.activeHint?.relatedIndices ?: emptySet()

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .testTag("sudoku_board_grid"),
        shape = RoundedCornerShape(16.dp),
        color = boardColors.gridBackground,
        tonalElevation = 3.dp,
        shadowElevation = 6.dp
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val boardSize = maxWidth
            val cellSize = boardSize / 9f
            val digitFontSize = (cellSize.value * 0.56f).coerceIn(16f, 30f).sp
            val noteFontSize = (cellSize.value * 0.23f).coerceIn(7.5f, 11.5f).sp

            if (state.paused) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Pause,
                            contentDescription = "Paused",
                            modifier = Modifier.size(44.dp),
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = "Puzzle Paused",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Button(
                            onClick = onResumeFromPause,
                            modifier = Modifier.testTag("resume_paused_button")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Resume Puzzle")
                        }
                    }
                }
            } else {
                // 9x9 interactive cells
                Column(modifier = Modifier.fillMaxSize()) {
                    for (row in 0 until 9) {
                        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            for (col in 0 until 9) {
                                val index = row * 9 + col
                                val box = (row / 3) * 3 + (col / 3)
                                val digit = state.board[index]
                                val isGiven = state.puzzle[index] != 0
                                val isWrong = digit != 0 && !isGiven && digit != state.solution[index]
                                val isSelected = selected == index
                                val isSameDigit = selectedDigit != 0 && digit == selectedDigit && !isSelected
                                val isPeer = !isSelected && (row == selectedRow || col == selectedCol || box == selectedBox)
                                val isHintTarget = hintCell == index
                                val isHintPeer = index in hintRelated
                                val isLastCoop = state.isCoop && state.lastCoopMoveIndex == index

                                val cellBg = when {
                                    isWrong -> boardColors.cellErrorBg
                                    isHintTarget -> boardColors.cellHintHighlight
                                    isSelected -> boardColors.cellSelected
                                    isSameDigit -> boardColors.cellSameDigit
                                    isLastCoop -> boardColors.cellCoopFlash
                                    isHintPeer -> boardColors.cellHintHighlight.copy(alpha = 0.45f)
                                    isPeer -> boardColors.cellPeer
                                    else -> Color.Transparent
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxSize()
                                        .background(cellBg)
                                        .clickable { onCellSelected(index) }
                                        .testTag("sudoku_cell_$index"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (digit != 0) {
                                        Text(
                                            text = digit.toString(),
                                            fontFamily = JetBrainsMonoFamily,
                                            fontSize = digitFontSize,
                                            fontWeight = if (isGiven) FontWeight.Bold else FontWeight.SemiBold,
                                            color = when {
                                                isWrong -> boardColors.errorDigit
                                                isGiven -> boardColors.givenDigit
                                                else -> boardColors.userDigit
                                            },
                                            textAlign = TextAlign.Center
                                        )
                                    } else {
                                        val mask = state.notes[index]
                                        if (mask != 0) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(1.5.dp),
                                                verticalArrangement = Arrangement.SpaceEvenly
                                            ) {
                                                for (nr in 0 until 3) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth().weight(1f),
                                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        for (nc in 0 until 3) {
                                                            val n = nr * 3 + nc + 1
                                                            val present = (mask and (1 shl n)) != 0
                                                            val highlightNote = present && selectedDigit == n
                                                            Text(
                                                                text = if (present) n.toString() else "",
                                                                fontFamily = JetBrainsMonoFamily,
                                                                fontSize = noteFontSize,
                                                                fontWeight = if (highlightNote) FontWeight.Bold else FontWeight.Normal,
                                                                color = if (highlightNote) boardColors.noteHighlight else boardColors.noteDigit,
                                                                lineHeight = noteFontSize
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Crisp architectural grid lines (thin inner + thick 3x3 box dividers)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stepX = size.width / 9f
                    val stepY = size.height / 9f
                    val thinPx = 1.dp.toPx()
                    val thickPx = 2.4.dp.toPx()

                    for (i in 1 until 9) {
                        val isThick = i % 3 == 0
                        val color = if (isThick) boardColors.thickLine else boardColors.thinLine
                        val stroke = if (isThick) thickPx else thinPx
                        val x = stepX * i
                        val y = stepY * i
                        drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = stroke)
                        drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = stroke)
                    }
                }

                // Outer frame border
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .border(2.dp, boardColors.thickLine, RoundedCornerShape(16.dp))
                )
            }
        }
    }
}

@Composable
fun HintExplanationBanner(
    hint: SudokuHint?,
    onApply: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = hint != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        if (hint != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                tonalElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f),
                        RoundedCornerShape(16.dp)
                    )
                    .testTag("hint_banner")
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Lightbulb,
                                contentDescription = "Hint",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = hint.technique,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(32.dp).testTag("dismiss_hint_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Dismiss hint",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = hint.explanation,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text("Keep Thinking")
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = onApply,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("apply_hint_button")
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Place ${hint.digit}")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SudokuToolBar(
    notesMode: Boolean,
    canUndo: Boolean,
    isCoop: Boolean,
    onUndo: () -> Unit,
    onErase: () -> Unit,
    onToggleNotes: () -> Unit,
    onAutoNotes: () -> Unit,
    onHint: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        ToolActionChip(
            icon = Icons.AutoMirrored.Filled.Undo,
            label = "Undo",
            active = false,
            enabled = canUndo && !isCoop,
            onClick = onUndo,
            testTag = "tool_undo_button",
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(6.dp))
        ToolActionChip(
            icon = Icons.Filled.Backspace,
            label = "Erase",
            active = false,
            enabled = true,
            onClick = onErase,
            testTag = "tool_erase_button",
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(6.dp))
        ToolActionChip(
            icon = Icons.Filled.Edit,
            label = if (notesMode) "Notes ON" else "Notes",
            active = notesMode,
            enabled = true,
            onClick = onToggleNotes,
            testTag = "tool_notes_button",
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(6.dp))
        ToolActionChip(
            icon = Icons.Filled.AutoFixHigh,
            label = "Auto",
            active = false,
            enabled = true,
            onClick = onAutoNotes,
            testTag = "tool_auto_notes_button",
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(6.dp))
        ToolActionChip(
            icon = Icons.Filled.Lightbulb,
            label = "Hint",
            active = false,
            enabled = true,
            accent = true,
            onClick = onHint,
            testTag = "tool_hint_button",
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ToolActionChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    enabled: Boolean,
    accent: Boolean = false,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val bgColor = when {
        active -> MaterialTheme.colorScheme.primaryContainer
        accent -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainer
    }
    val fgColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
        active -> MaterialTheme.colorScheme.onPrimaryContainer
        accent -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        modifier = modifier
            .height(54.dp)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fgColor,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fgColor,
                maxLines = 1
            )
        }
    }
}

@Composable
fun SudokuNumberPad(
    board: IntArray,
    solution: IntArray,
    notesMode: Boolean,
    onDigitClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val remainingCounts = remember(board.contentHashCode(), solution.contentHashCode()) {
        IntArray(10).also { counts ->
            for (d in 1..9) counts[d] = 9
            for (i in 0 until 81) {
                val v = board[i]
                if (v in 1..9 && v == solution[i]) {
                    counts[v] = (counts[v] - 1).coerceAtLeast(0)
                }
            }
        }
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        for (digit in 1..9) {
            val remaining = remainingCounts[digit]
            val completed = remaining == 0
            val containerColor = when {
                completed -> MaterialTheme.colorScheme.surfaceContainerLow
                notesMode -> MaterialTheme.colorScheme.surfaceContainerHigh
                else -> MaterialTheme.colorScheme.surfaceContainer
            }
            val contentColor = when {
                completed -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                notesMode -> MaterialTheme.colorScheme.secondary
                else -> MaterialTheme.colorScheme.onSurface
            }

            Surface(
                onClick = { onDigitClick(digit) },
                enabled = !completed || notesMode,
                shape = RoundedCornerShape(12.dp),
                color = containerColor,
                tonalElevation = if (completed) 0.dp else 2.dp,
                modifier = Modifier
                    .weight(1f)
                    .height(58.dp)
                    .border(
                        width = 1.dp,
                        color = if (notesMode && !completed) {
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                        shape = RoundedCornerShape(12.dp)
                    )
                    .testTag("digit_key_$digit")
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = digit.toString(),
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        color = contentColor
                    )
                    Text(
                        text = if (completed) "✓" else remaining.toString(),
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        color = if (completed) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun DifficultyBadge(
    difficultyLabel: String,
    tierBadge: String,
    modifier: Modifier = Modifier
) {
    val badgeColor = when (difficultyLabel.uppercase()) {
        "EXTREME" -> MaterialTheme.colorScheme.errorContainer
        "MASTER" -> MaterialTheme.colorScheme.secondaryContainer
        "EXPERT" -> MaterialTheme.colorScheme.primaryContainer
        "HARD" -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val textColor = when (difficultyLabel.uppercase()) {
        "EXTREME" -> MaterialTheme.colorScheme.onErrorContainer
        "MASTER" -> MaterialTheme.colorScheme.onSecondaryContainer
        "EXPERT" -> MaterialTheme.colorScheme.onPrimaryContainer
        "HARD" -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(badgeColor)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(CircleShape)
                .background(textColor.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = tierBadge,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = textColor
            )
        }
        Spacer(Modifier.width(5.dp))
        Text(
            text = difficultyLabel,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = textColor
        )
    }
}
