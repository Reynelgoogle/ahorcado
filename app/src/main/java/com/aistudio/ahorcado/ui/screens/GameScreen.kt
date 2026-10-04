package com.aistudio.ahorcado.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.ahorcado.data.GameRepository
import com.aistudio.ahorcado.domain.logic.HangmanEngine
import com.aistudio.ahorcado.domain.model.GamePhase
import com.aistudio.ahorcado.domain.model.NetMode
import com.aistudio.ahorcado.domain.model.Player
import com.aistudio.ahorcado.domain.model.PublicState
import com.aistudio.ahorcado.ui.components.CountdownRing
import com.aistudio.ahorcado.ui.components.DoodleButton
import com.aistudio.ahorcado.ui.components.DoodleTextField
import com.aistudio.ahorcado.ui.components.ErrorPips
import com.aistudio.ahorcado.ui.components.HangmanFigure
import com.aistudio.ahorcado.ui.components.KeyboardRows
import com.aistudio.ahorcado.ui.components.LetterTile
import com.aistudio.ahorcado.ui.components.PlayerChip
import com.aistudio.ahorcado.ui.components.WordBlanks
import com.aistudio.ahorcado.ui.theme.AhorcadoTheme
import com.aistudio.ahorcado.ui.theme.DoodleColors
import kotlinx.coroutines.delay

private const val LAST_LETTER_VISIBLE_MS = 2200L

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GameScreen() {
    val state by GameRepository.publicState.collectAsState()
    val me by GameRepository.localPlayer.collectAsState()
    val mode by GameRepository.modeFlow.collectAsState()

    val turnPlayer = state.players.find { it.id == state.turnPlayerId }
    val isMyTurn = mode != NetMode.OFFLINE && state.turnPlayerId == me.id
    val playing = state.phase == GamePhase.PLAYING
    // En modo local los dos jugadores comparten el teléfono: ambos escriben.
    val canPlay = playing && (isMyTurn || mode == NetMode.OFFLINE)
    val haptic = LocalHapticFeedback.current

    var showExitConfirm by rememberSaveable { mutableStateOf(false) }
    var showGuessWordDialog by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = state.phase != GamePhase.ROUND_OVER) { showExitConfirm = true }

    // El badge del último intento se oculta solo: antes se quedaba pegado toda
    // la ronda empujando el teclado fuera de la pantalla.
    var showLastLetter by remember { mutableStateOf(false) }
    val lastLetterKey = "${state.lastLetter}|${state.lastPlayerId}|${state.lastCorrect}"
    LaunchedEffect(lastLetterKey) {
        if (state.lastLetter == null) {
            showLastLetter = false
            return@LaunchedEffect
        }
        showLastLetter = true
        delay(LAST_LETTER_VISIBLE_MS)
        showLastLetter = false
    }

    // Cuenta regresiva. Cada dispositivo cuenta con su reloj monótono local
    // (GameRepository.turnRemainingSec), no restando el reloj de pared del host.
    var remainingSec by remember { mutableIntStateOf(0) }
    LaunchedEffect(state.phase, state.turnDeadline, state.turnPlayerId) {
        if (!playing) {
            remainingSec = 0
            return@LaunchedEffect
        }
        while (true) {
            remainingSec = GameRepository.turnRemainingSec()
            delay(400)
        }
    }

    fun playLetter(ch: Char) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (mode == NetMode.OFFLINE) {
            GameRepository.guessAs(ch, state.turnPlayerId)
        } else {
            GameRepository.guess(ch)
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(DoodleColors.Navy)) {
        // ---- zona scrollable: todo lo que no es el teclado ----
        // weight(1f) con fill por defecto: el teclado queda siempre pegado al
        // borde inferior. Con fill = false sobraba hueco debajo cuando el
        // contenido era corto y el teclado flotaba a media pantalla.
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TopBar(onExit = { showExitConfirm = true })

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.players.forEach { p ->
                    PlayerChip(
                        player = p,
                        isTurn = p.id == state.turnPlayerId && playing,
                        isMe = p.id == me.id,
                    )
                }
            }

            if (playing) {
                Spacer(Modifier.height(12.dp))
                TurnBar(
                    mode = mode,
                    isMyTurn = isMyTurn,
                    turnPlayer = turnPlayer,
                    me = me,
                    errors = state.errors,
                    maxErrors = state.maxErrors,
                    remainingSec = remainingSec,
                    totalSec = state.turnSeconds,
                )
            }

            Spacer(Modifier.height(12.dp))

            HangmanFigure(
                errors = state.errors,
                modifier = Modifier
                    .fillMaxWidth(0.55f)
                    .widthIn(max = 260.dp)
                    .padding(vertical = 4.dp),
            )

            if (state.category.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                CategoryBadge(state.category)
            }

            Spacer(Modifier.height(10.dp))

            HintArea(
                hint = state.hint,
                revealed = state.hintRevealed,
                phase = state.phase,
                canReveal = canPlay,
                onReveal = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (mode == NetMode.OFFLINE) {
                        GameRepository.requestHintAs(state.turnPlayerId)
                    } else {
                        GameRepository.requestHint()
                    }
                },
            )

            if (state.pattern.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                WordBlanks(pattern = state.pattern)
            }

            if (canPlay) {
                Spacer(Modifier.height(14.dp))
                DoodleButton(
                    text = "⚡ ¡Arriesgar palabra completa!",
                    onClick = { showGuessWordDialog = true },
                    color = DoodleColors.Gold,
                    contentDescription = "Arriesgar la palabra completa. Si aciertas duplicas los puntos, si fallas pierdes la ronda",
                    modifier = Modifier.fillMaxWidth(0.92f),
                )
            }

            AnimatedVisibility(
                visible = showLastLetter,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
            ) {
                state.lastLetter?.let { letter ->
                    LastLetterBadge(
                        letter = letter,
                        who = state.players.find { it.id == state.lastPlayerId }?.name ?: "",
                        isMeWhoGuessed = state.lastPlayerId == me.id,
                        isCorrect = state.lastCorrect == true,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
        }

        // ---- teclado: pineado abajo, siempre visible, sin scroll ----
        if (playing) {
            KeyboardPanel(
                keys = HangmanEngine.keyStates(state.guessed, state.revealed),
                canPlay = canPlay,
                isMyTurn = isMyTurn,
                turnPlayerName = turnPlayer?.name,
                onLetter = ::playLetter,
            )
        }
    }

    if (showGuessWordDialog) {
        GuessFullWordDialog(
            onDismiss = { showGuessWordDialog = false },
            onConfirm = { word ->
                showGuessWordDialog = false
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (mode == NetMode.OFFLINE) {
                    GameRepository.guessFullWordAs(word, state.turnPlayerId)
                } else {
                    GameRepository.guessFullWord(word)
                }
            },
        )
    }

    if (state.phase == GamePhase.ROUND_OVER) {
        RoundOverDialog(
            state = state,
            me = me,
            isAuthoritative = mode != NetMode.CLIENT,
        )
    }

    if (showExitConfirm) {
        ExitDialog(
            onDismiss = { showExitConfirm = false },
            onConfirm = {
                showExitConfirm = false
                GameRepository.leaveToMenu()
            },
        )
    }
}

@Composable
private fun TopBar(onExit: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "AHORCADO",
            fontWeight = FontWeight.Black,
            color = DoodleColors.Cream,
            fontSize = 18.sp,
        )
        DoodleButton(
            text = "Salir",
            onClick = onExit,
            color = DoodleColors.NavyDeep,
            textColor = DoodleColors.Cream,
            contentDescription = "Salir de la partida",
        )
    }
}

@Composable
private fun TurnBar(
    mode: NetMode,
    isMyTurn: Boolean,
    turnPlayer: Player?,
    me: Player,
    errors: Int,
    maxErrors: Int,
    remainingSec: Int,
    totalSec: Int,
) {
    val shape = RoundedCornerShape(16.dp)
    val turnBg = if (isMyTurn) DoodleColors.Wood else DoodleColors.NavyDeep
    val turnBorder = if (isMyTurn) DoodleColors.Gold else DoodleColors.Ink

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(turnBg)
            .border(BorderStroke(2.5.dp, turnBorder), shape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = turnLabel(mode, isMyTurn, turnPlayer, me),
                color = if (isMyTurn) DoodleColors.Ink else DoodleColors.Cream,
                fontWeight = FontWeight.Black,
                fontSize = 15.sp,
            )
            Spacer(Modifier.height(6.dp))
            ErrorPips(errors = errors, maxErrors = maxErrors)
        }
        CountdownRing(remainingSec = remainingSec, totalSec = totalSec)
    }
}

/**
 * Teclado pineado. Cuando no es tu turno se atenúa y muestra por qué, para que
 * el jugador no pulse teclas que no hacen nada sin ninguna explicación.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeyboardPanel(
    keys: Map<Char, HangmanEngine.KeyState>,
    canPlay: Boolean,
    isMyTurn: Boolean,
    turnPlayerName: String?,
    onLetter: (Char) -> Unit,
) {
    val label = when {
        canPlay && isMyTurn -> "Pulsa una letra"
        canPlay -> "Elige letra para ${turnPlayerName ?: "el jugador"}"
        else -> "Espera tu turno"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(DoodleColors.NavyDeep)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            color = if (canPlay) DoodleColors.Cream.copy(alpha = 0.85f) else DoodleColors.Gold,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            modifier = Modifier
                .padding(bottom = 4.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val spacing = 4.dp
            val tile = ((maxWidth - spacing * 6) / 7).coerceIn(32.dp, 46.dp)
            KeyboardRows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
                    row.forEach { ch ->
                        val ks = keys[ch] ?: HangmanEngine.KeyState.UNUSED
                        LetterTile(
                            letter = ch,
                            state = ks,
                            onClick = if (canPlay && ks == HangmanEngine.KeyState.UNUSED) {
                                { onLetter(ch) }
                            } else {
                                null
                            },
                            tileSize = tile,
                            dimmed = !canPlay,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun CategoryBadge(category: String) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(DoodleColors.NavyDeep)
            .border(BorderStroke(1.5.dp, DoodleColors.Cream.copy(alpha = 0.35f)), shape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = category,
            color = DoodleColors.Cream,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 13.sp,
        )
    }
}

private fun turnLabel(
    mode: NetMode,
    isMyTurn: Boolean,
    turnPlayer: Player?,
    me: Player,
): String {
    if (turnPlayer == null) return ""
    return when {
        mode == NetMode.OFFLINE -> "Turno de ${turnPlayer.name}"
        isMyTurn -> "¡Es tu turno, ${me.name}!"
        else -> "Turno de ${turnPlayer.name}…"
    }
}

@Composable
private fun HintArea(
    hint: String,
    revealed: Boolean,
    phase: GamePhase,
    canReveal: Boolean,
    onReveal: () -> Unit,
) {
    if (hint.isBlank() || phase != GamePhase.PLAYING) return
    if (revealed) {
        val shape = RoundedCornerShape(12.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(DoodleColors.Cream)
                .border(BorderStroke(2.5.dp, DoodleColors.Ink), shape)
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Text(
                text = "Pista: $hint",
                color = DoodleColors.Ink,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )
        }
    } else {
        // Antes cualquiera podía revelar la pista en cualquier momento: se la
        // quemaba a toda la mesa. Ahora solo quien tiene el turno.
        DoodleButton(
            text = if (canReveal) "Ver pista" else "Pista disponible en tu turno",
            onClick = onReveal,
            color = if (canReveal) DoodleColors.Cream else DoodleColors.NavyDeep,
            textColor = if (canReveal) DoodleColors.Ink else DoodleColors.Cream.copy(alpha = 0.7f),
            enabled = canReveal,
            contentDescription = "Ver la pista. Se muestra a todos y solo una vez por ronda",
            modifier = Modifier.fillMaxWidth(0.8f),
        )
    }
}

@Composable
private fun LastLetterBadge(
    letter: Char,
    who: String,
    isMeWhoGuessed: Boolean,
    isCorrect: Boolean,
) {
    val shape = RoundedCornerShape(12.dp)
    val bgColor = if (isCorrect) DoodleColors.Leaf else DoodleColors.Brick
    val message = if (isCorrect) {
        if (isMeWhoGuessed) "¡Excelente! La '$letter' sí está." else "¡$who acertó con la '$letter'!"
    } else {
        if (isMeWhoGuessed) "¡Incorrecto! La '$letter' no está." else "$who probó '$letter' y falló."
    }

    Row(
        modifier = Modifier
            .fillMaxWidth(0.92f)
            .padding(top = 12.dp)
            .clip(shape)
            .background(bgColor)
            .border(BorderStroke(2.5.dp, DoodleColors.Ink), shape)
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            text = message,
            // Sobre Leaf y Brick el blanco supera 4.5:1; la tinta no.
            color = DoodleColors.Paper,
            fontWeight = FontWeight.Black,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun GuessFullWordDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var input by rememberSaveable { mutableStateOf("") }
    val letters = HangmanEngine.letterCount(input)
    val canSubmit = letters >= HangmanEngine.MIN_WORD_LEN

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DoodleColors.NavyDeep,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text("Todo o Nada", color = DoodleColors.Gold, fontWeight = FontWeight.Black)
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = "Escribe la palabra secreta completa. Si aciertas, ganas el doble. " +
                        "Si fallas, pierdes la ronda al instante.",
                    color = DoodleColors.Cream.copy(alpha = 0.85f),
                    fontSize = 14.sp,
                )
                Spacer(Modifier.height(14.dp))
                DoodleTextField(
                    value = input,
                    onValueChange = { input = sanitizeWord(it) },
                    placeholder = "Ej. ELEFANTE",
                    label = "PALABRA COMPLETA",
                    imeAction = ImeAction.Done,
                    onImeAction = { if (canSubmit) onConfirm(input) },
                    isError = letters in 1 until HangmanEngine.MIN_WORD_LEN,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (letters in 1 until HangmanEngine.MIN_WORD_LEN) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Mínimo ${HangmanEngine.MIN_WORD_LEN} letras",
                        color = DoodleColors.Gold,
                        fontSize = 12.sp,
                    )
                }
            }
        },
        confirmButton = {
            DoodleButton(
                text = "¡Arriesgar!",
                color = DoodleColors.Brick,
                enabled = canSubmit,
                onClick = { onConfirm(input) },
            )
        },
        dismissButton = {
            DoodleButton(
                text = "Cancelar",
                color = DoodleColors.Cream,
                onClick = onDismiss,
            )
        },
    )
}

@Composable
private fun ExitDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DoodleColors.NavyDeep,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text("¿Salir de la partida?", color = DoodleColors.Cream, fontWeight = FontWeight.Black)
        },
        text = {
            Text(
                "Si sales ahora volverás al menú principal.",
                color = DoodleColors.Cream.copy(alpha = 0.8f),
                fontSize = 14.sp,
            )
        },
        confirmButton = {
            DoodleButton(text = "Salir", color = DoodleColors.Brick, onClick = onConfirm)
        },
        dismissButton = {
            DoodleButton(text = "Seguir jugando", color = DoodleColors.Cream, onClick = onDismiss)
        },
    )
}

@Composable
private fun RoundOverDialog(
    state: PublicState,
    me: Player,
    isAuthoritative: Boolean,
) {
    val won = state.winnerId != null
    val winner = state.players.find { it.id == state.winnerId }
    val sorted = state.players.sortedByDescending { it.score }
    val iWon = state.winnerId == me.id

    // Back siempre resuelve en algo: antes onDismissRequest vacío dejaba al
    // usuario atrapado sin poder cerrar el diálogo.
    BackHandler {
        if (isAuthoritative) GameRepository.rematch() else GameRepository.leaveToMenu()
    }

    AlertDialog(
        onDismissRequest = {
            if (isAuthoritative) GameRepository.rematch() else GameRepository.leaveToMenu()
        },
        containerColor = DoodleColors.NavyDeep,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(
                text = when {
                    iWon -> "¡Ganaste!"
                    won -> "¡${winner?.name ?: ""} adivinó!"
                    else -> "¡Se completó el ahorcado!"
                },
                color = if (iWon) DoodleColors.Gold else DoodleColors.Cream,
                fontWeight = FontWeight.Black,
                fontSize = 20.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "La palabra era:",
                    color = DoodleColors.Cream.copy(alpha = 0.75f),
                    fontSize = 14.sp,
                )
                Spacer(Modifier.height(4.dp))
                val secret = state.secretWord.ifEmpty { state.pattern }
                Text(
                    text = secret,
                    color = DoodleColors.Gold,
                    fontWeight = FontWeight.Black,
                    fontSize = when {
                        secret.length >= 14 -> 16.sp
                        secret.length >= 10 -> 20.sp
                        else -> 26.sp
                    },
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                sorted.forEach { p ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = (if (p.id == me.id) "★ " else "") + p.name,
                            color = DoodleColors.Cream,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Text(
                            text = "${p.score} pts",
                            color = DoodleColors.Wood,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(start = 12.dp),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        },
        confirmButton = {
            if (isAuthoritative) {
                DoodleButton(text = "Nueva ronda", onClick = { GameRepository.rematch() })
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        color = DoodleColors.Wood,
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 3.dp,
                    )
                    Spacer(Modifier.size(10.dp))
                    Text(
                        "Esperando al anfitrión…",
                        color = DoodleColors.Cream.copy(alpha = 0.75f),
                        fontSize = 14.sp,
                    )
                }
            }
        },
        dismissButton = {
            DoodleButton(
                text = "Salir",
                onClick = { GameRepository.leaveToMenu() },
                color = DoodleColors.Cream,
            )
        },
    )
}

/** Deja pasar solo letras del alfabeto y espacios simples entre palabras. */
fun sanitizeWord(raw: String): String {
    val filtered = buildString {
        var lastWasSpace = true
        for (ch in raw.uppercase()) {
            if (ch in HangmanEngine.ALPHABET) {
                append(ch)
                lastWasSpace = false
            } else if (ch == ' ' && !lastWasSpace) {
                append(' ')
                lastWasSpace = true
            }
        }
    }.trim()

    // Recorta a MAX_WORD_LEN letras conservando los espacios que ya hay.
    val out = StringBuilder()
    var letters = 0
    for (ch in filtered) {
        if (ch == ' ') {
            if (letters > 0 && letters < HangmanEngine.MAX_WORD_LEN) out.append(' ')
        } else {
            if (letters >= HangmanEngine.MAX_WORD_LEN) break
            out.append(ch)
            letters++
        }
    }
    return out.toString().trim()
}

// ---------------- Previews ----------------

private val previewState = PublicState(
    phase = GamePhase.PLAYING,
    category = "Animales",
    hint = "Cuello muy largo",
    pattern = "E_E_A_N_E",
    revealed = setOf('E', 'A', 'N'),
    guessed = setOf('E', 'A', 'N', 'Q'),
    errors = 2,
    turnPlayerId = "1",
    creatorId = "0",
    lastLetter = 'Q',
    lastPlayerId = "1",
    lastCorrect = false,
    players = listOf(
        Player(id = "0", name = "Anfitrión", isHost = true, colorIndex = 0, score = 0),
        Player(id = "1", name = "María Jose", colorIndex = 1, score = 70),
        Player(id = "2", name = "Rey", colorIndex = 2, score = 40),
    ),
)

@Preview(showBackground = true, backgroundColor = 0xFF1B2A5E, widthDp = 360, heightDp = 740)
@Composable
private fun GameScreenPreview() {
    AhorcadoTheme {
        GameScreenPreviewBody()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GameScreenPreviewBody() {
    val state = previewState
    val keys = HangmanEngine.keyStates(state.guessed, state.revealed)
    Column(Modifier.fillMaxSize().background(DoodleColors.Navy)) {
        Column(Modifier.weight(1f, fill = false).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            TopBar(onExit = {})
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.players.forEach { p ->
                    PlayerChip(player = p, isTurn = p.id == state.turnPlayerId, isMe = p.id == "1")
                }
            }
            Spacer(Modifier.height(12.dp))
            TurnBar(
                mode = NetMode.HOST,
                isMyTurn = true,
                turnPlayer = state.players[1],
                me = state.players[1],
                errors = state.errors,
                maxErrors = state.maxErrors,
                remainingSec = 12,
                totalSec = 20,
            )
            Spacer(Modifier.height(12.dp))
            HangmanFigure(errors = state.errors, modifier = Modifier.fillMaxWidth(0.55f))
            Spacer(Modifier.height(8.dp))
            CategoryBadge(state.category)
            Spacer(Modifier.height(10.dp))
            HintArea(state.hint, false, state.phase, canReveal = true, onReveal = {})
            Spacer(Modifier.height(12.dp))
            WordBlanks(pattern = state.pattern)
            Spacer(Modifier.height(14.dp))
            DoodleButton(
                text = "⚡ ¡Arriesgar palabra completa!",
                onClick = {},
                color = DoodleColors.Gold,
                modifier = Modifier.fillMaxWidth(0.92f),
            )
            Spacer(Modifier.height(12.dp))
            LastLetterBadge('Q', "María Jose", isMeWhoGuessed = true, isCorrect = false)
            Spacer(Modifier.height(12.dp))
        }
        KeyboardPanel(
            keys = keys,
            canPlay = true,
            isMyTurn = true,
            turnPlayerName = "María Jose",
            onLetter = {},
        )
    }
}