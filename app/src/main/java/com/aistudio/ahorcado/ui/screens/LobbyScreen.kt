package com.aistudio.ahorcado.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.ahorcado.data.GameRepository
import com.aistudio.ahorcado.domain.logic.HangmanEngine
import com.aistudio.ahorcado.domain.model.FoundHost
import com.aistudio.ahorcado.domain.model.NetMode
import com.aistudio.ahorcado.domain.model.Player
import com.aistudio.ahorcado.ui.components.DoodleButton
import com.aistudio.ahorcado.ui.components.DoodleTitle
import com.aistudio.ahorcado.ui.components.MinTouchTarget
import com.aistudio.ahorcado.ui.components.PlayerChip
import com.aistudio.ahorcado.ui.components.SectionLabel
import com.aistudio.ahorcado.ui.theme.AhorcadoTheme
import com.aistudio.ahorcado.ui.theme.DoodleColors

@Composable
fun LobbyScreen(onNavigateToWord: () -> Unit) {
    BackHandler { GameRepository.leaveToMenu() }
    val mode by GameRepository.modeFlow.collectAsState()
    val state by GameRepository.publicState.collectAsState()
    val me by GameRepository.localPlayer.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DoodleColors.Navy)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (mode) {
            NetMode.HOST -> HostLobby(
                me = me,
                players = state.players,
                onPickWord = onNavigateToWord,
            )
            NetMode.CLIENT -> ClientLobby(
                me = me,
                players = state.players,
            )
            // Antes esto solo decía "Modo local: no hay sala" sin salida útil.
// El modo local nunca pasa por el lobby, pero si se llegara aquí,
            // lo correcto es devolver al menú, donde sí se puede empezar.
            NetMode.OFFLINE -> Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    "El juego local no necesita sala.",
                    color = DoodleColors.Cream,
                    textAlign = TextAlign.Center,
                    fontSize = 15.sp,
                )
                Spacer(Modifier.height(16.dp))
                DoodleButton(
                    text = "Volver al menú",
                    onClick = { GameRepository.leaveToMenu() },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        DoodleButton(
            text = "Salir de la sala",
            onClick = { GameRepository.leaveToMenu() },
            color = DoodleColors.NavyDeep,
            textColor = DoodleColors.Cream,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ColumnScope.HostLobby(
    me: Player,
    players: List<Player>,
    onPickWord: () -> Unit,
) {
    DoodleTitle(text = "SALA", fontSizeSp = 36f)
    Text(
        text = "de ${me.name}",
        color = DoodleColors.Cream,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
    )
    Spacer(Modifier.height(8.dp))
    Text(
        text = "Tus amigos verán esta sala en sus teléfonos.\n¡Ya pueden unirse!",
        color = DoodleColors.Cream.copy(alpha = 0.75f),
        fontSize = 14.sp,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(20.dp))
    SectionLabel("Jugadores (${players.size}/${HangmanEngine.MAX_PLAYERS})")

    if (players.isEmpty()) {
        Spacer(Modifier.height(16.dp))
        Text("Esperando jugadores…", color = DoodleColors.Cream.copy(alpha = 0.6f))
        Spacer(Modifier.weight(1f))
    } else {
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(players, key = { it.id }) { p ->
                PlayerRow(
                    player = p,
                    isMe = p.id == me.id,
                    showKick = p.id != me.id,
                    onKick = { GameRepository.kick(p.id) },
                )
            }
        }
    }

    Spacer(Modifier.height(16.dp))
    DoodleButton(
        text = "Elegir palabra",
        onClick = onPickWord,
        modifier = Modifier.fillMaxWidth(),
        enabled = players.size >= 2,
    )
    if (players.size < 2) {
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Falta al menos ${2 - players.size} jugador más para empezar",
            color = DoodleColors.Cream.copy(alpha = 0.65f),
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ColumnScope.ClientLobby(
    me: Player,
    players: List<Player>,
) {
    val context = LocalContext.current
    val found by GameRepository.foundHosts.collectAsState()
    val scan by GameRepository.scanStatus.collectAsState()
    val joined = players.size > 1

    if (!joined) {
        DoodleTitle(text = "SALAS", fontSizeSp = 36f)
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Toca una sala para unirte.\nActiva Bluetooth y Wi-Fi.",
            color = DoodleColors.Cream.copy(alpha = 0.75f),
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))

        // Antes: si el escaneo fallaba solo salía un Toast y aquí se quedaba un
        // spinner infinito, sin error visible ni forma de reintentar.
        val errorReason = (scan as? GameRepository.ScanStatus.Error)?.reason
        val connectingTo = (scan as? GameRepository.ScanStatus.Connecting)?.endpointId

        when {
            errorReason != null -> {
                EmptyState(
                    icon = "⚠",
                    title = "No se pudo buscar salas",
                    message = errorReason,
                    actions = {
                        DoodleButton(
                            text = "Reintentar",
                            onClick = { GameRepository.retryScan(context) },
                            contentDescription = "Reintentar la búsqueda de salas cercanas",
                        )
                    },
                )
                Spacer(Modifier.weight(1f))
            }

            connectingTo != null -> {
                val host = found.firstOrNull { it.endpointId == connectingTo }
                EmptyState(
                    icon = "⏳",
                    title = "Uniéndote a ${host?.name ?: "la sala"}…",
                    message = "Si no entra en unos segundos, puedes cancelar.",
                    actions = {
                        DoodleButton(
                            text = "Cancelar",
                            onClick = { GameRepository.cancelJoin() },
                            color = DoodleColors.Cream,
                            contentDescription = "Cancelar la conexión a la sala",
                        )
                    },
                )
                Spacer(Modifier.weight(1f))
            }

            found.isEmpty() -> Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.semantics {
                        contentDescription = "Buscando salas cercanas"
                    },
                ) {
                    CircularProgressIndicator(color = DoodleColors.Wood)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Buscando salas cercanas…",
                        color = DoodleColors.Cream.copy(alpha = 0.75f),
                    )
                }
            }

            else -> LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(found, key = { it.endpointId }) { host ->
                    HostRow(
                        host = host,
                        connecting = false,
                        onJoin = { GameRepository.joinRoom(host.endpointId) },
                    )
                }
            }
        }
    } else {
        DoodleTitle(text = "EN SALA", fontSizeSp = 36f)
        Spacer(Modifier.height(8.dp))
        Text(
            "Esperando a que el anfitrión elija la palabra…",
            color = DoodleColors.Cream.copy(alpha = 0.75f),
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        SectionLabel("Jugadores (${players.size}/${HangmanEngine.MAX_PLAYERS})")
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(players, key = { it.id }) { p ->
                PlayerRow(player = p, isMe = p.id == me.id, showKick = false, onKick = {})
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            CircularProgressIndicator(
                color = DoodleColors.Wood,
                modifier = Modifier.size(20.dp),
                strokeWidth = 3.dp,
            )
            Spacer(Modifier.size(10.dp))
            Text(
                "El anfitrión está eligiendo…",
                color = DoodleColors.Cream.copy(alpha = 0.75f),
                fontSize = 14.sp,
            )
        }
        Spacer(Modifier.height(12.dp))
    }
}

/** Estado vacío con icono, mensaje y una acción de recuperación. */
@Composable
private fun ColumnScope.EmptyState(
    icon: String,
    title: String,
    message: String,
    actions: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = icon, fontSize = 40.sp)
        Spacer(Modifier.height(8.dp))
        Text(
            text = title,
            color = DoodleColors.Gold,
            fontWeight = FontWeight.Black,
            fontSize = 17.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = message,
            color = DoodleColors.Cream.copy(alpha = 0.8f),
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        actions()
    }
}

@Composable
private fun PlayerRow(
    player: Player,
    isMe: Boolean,
    showKick: Boolean,
    onKick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PlayerChip(
            player = player,
            isTurn = false,
            isMe = isMe,
            modifier = Modifier.weight(1f),
        )
        if (showKick) {
            val shape = RoundedCornerShape(10.dp)
            Box(
                modifier = Modifier
                    .size(MinTouchTarget)
                    .clip(shape)
                    .background(DoodleColors.Brick)
                    .border(BorderStroke(2.5.dp, DoodleColors.Ink), shape)
                    .clickable(onClick = onKick)
                    .semantics { contentDescription = "Expulsar a ${player.name} de la sala" },
                contentAlignment = Alignment.Center,
            ) {
                Text("✕", fontWeight = FontWeight.Black, fontSize = 18.sp, color = DoodleColors.Ink)
            }
        }
    }
}

@Composable
private fun HostRow(
    host: FoundHost,
    connecting: Boolean,
    onJoin: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(DoodleColors.Cream)
            .border(BorderStroke(3.dp, DoodleColors.Ink), shape)
            .clickable(enabled = !connecting, onClick = onJoin)
            .defaultMinSize(minHeight = MinTouchTarget + 16.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics {
                contentDescription = "Unirse a la sala de ${host.name}"
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = host.name,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 17.sp,
            color = DoodleColors.Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.size(12.dp))
        if (connecting) {
            CircularProgressIndicator(
                color = DoodleColors.WoodDark,
                modifier = Modifier.size(24.dp),
                strokeWidth = 3.dp,
            )
        } else {
            Text(
                "Unirse →",
                fontWeight = FontWeight.Black,
                color = DoodleColors.WoodDark,
            )
        }
    }
}

// ---------------- Previews ----------------

@Preview(showBackground = true, backgroundColor = 0xFF1B2A5E, widthDp = 360, heightDp = 720)
@Composable
private fun HostRowPreview() {
    AhorcadoTheme {
        Column(Modifier.padding(16.dp)) {
            HostRow(FoundHost("e1", "Sala de Ana"), connecting = false, onJoin = {})
            Spacer(Modifier.height(10.dp))
            HostRow(FoundHost("e2", "LosMosqueteros"), connecting = true, onJoin = {})
            Spacer(Modifier.height(16.dp))
            PlayerRow(
                player = Player(id = "1", name = "María Jose", colorIndex = 1, score = 40),
                isMe = false,
                showKick = true,
                onKick = {},
            )
        }
    }
}