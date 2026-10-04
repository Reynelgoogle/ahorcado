package com.aistudio.ahorcado.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.ahorcado.R
import com.aistudio.ahorcado.data.GameRepository
import com.aistudio.ahorcado.data.UserPreferences
import com.aistudio.ahorcado.ui.components.DoodleButton
import com.aistudio.ahorcado.ui.components.DoodleCard
import com.aistudio.ahorcado.ui.components.DoodleTextField
import com.aistudio.ahorcado.ui.components.DoodleTitle
import com.aistudio.ahorcado.ui.components.StatsDialog
import com.aistudio.ahorcado.ui.rememberNearbyPermissionRequest
import com.aistudio.ahorcado.ui.theme.AhorcadoTheme
import com.aistudio.ahorcado.ui.theme.DoodleColors

private const val MAX_NAME_LEN = 24

@Composable
fun MenuScreen() {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current

    var name by rememberSaveable {
        mutableStateOf(UserPreferences.getPlayerName())
    }
    var showLocalDialog by rememberSaveable { mutableStateOf(false) }
    var showStatsDialog by rememberSaveable { mutableStateOf(false) }
    var showPermissionHelp by rememberSaveable { mutableStateOf(false) }

    // `permissionDenied` habilita un aviso explícito en vez de dejar que el
    // sistema no muestre nada y el usuario piense que la app está rota.
    var permissionDenied by rememberSaveable { mutableStateOf(false) }

    val onDenied = {
        permissionDenied = true
    }

    val createRoom = rememberNearbyPermissionRequest(onDenied = onDenied) {
        permissionDenied = false
        keyboard?.hide()
        UserPreferences.savePlayerName(name)
        GameRepository.hostRoom(context, name)
    }
    val findRooms = rememberNearbyPermissionRequest(onDenied = onDenied) {
        permissionDenied = false
        keyboard?.hide()
        UserPreferences.savePlayerName(name)
        GameRepository.discoverRooms(context, name)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DoodleColors.Navy)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(120.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(DoodleColors.NavyDeep)
                .border(BorderStroke(4.dp, DoodleColors.Ink), RoundedCornerShape(28.dp))
                .padding(6.dp),
        ) {
            Image(
                painter = painterResource(id = R.drawable.icono_ahorcado),
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(22.dp)),
            )
        }
        Spacer(Modifier.height(14.dp))
        DoodleTitle(text = "AHORCADO")
        Text(
            text = "multijugador local · sin internet",
            color = DoodleColors.Cream.copy(alpha = 0.85f),
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
        )
        Spacer(Modifier.height(20.dp))

        DoodleCard(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth(),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                DoodleTextField(
                    value = name,
                    onValueChange = { raw ->
                        // Filtramos en vez de cortar en silencio, y avisamos del
                        // límite de forma visible.
                        name = raw.filter { !it.isWhitespace() }.take(MAX_NAME_LEN)
                        UserPreferences.savePlayerName(name)
                    },
                    placeholder = "Ej. Rey",
                    label = "TU NOMBRE",
                    maxLength = MAX_NAME_LEN,
                    imeAction = ImeAction.Done,
                    onImeAction = { keyboard?.hide() },
                    modifier = Modifier.fillMaxWidth().testTag("player_name_input"),
                )

                if (permissionDenied) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Faltan permisos de Dispositivos Cercanos y Ubicación. " +
                            "Sin ellos no se pueden crear ni encontrar salas.",
                        color = DoodleColors.Gold,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    DoodleButton(
                        text = "Ver cómo activarlos",
                        onClick = { showPermissionHelp = true },
                        color = DoodleColors.NavyDeep,
                        textColor = DoodleColors.Cream,
                        contentDescription = "Ver las instrucciones para activar los permisos",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                }

                Spacer(Modifier.height(14.dp))

                // Antes la acción principal era un control deslizante: no se
                // podía completar con TalkBack, switch access ni teclado, y
                // "slide to unlock" para crear una sala no aporta nada.
                DoodleButton(
                    text = "Crear sala y esperar amigos",
                    onClick = createRoom,
                    modifier = Modifier.fillMaxWidth().testTag("create_room_button"),
                    color = DoodleColors.Wood,
                    contentDescription = "Crear una sala y esperar a que otros se unan",
                )
                Spacer(Modifier.height(8.dp))
                DoodleButton(
                    text = "Buscar salas cercanas",
                    onClick = findRooms,
                    modifier = Modifier.fillMaxWidth().testTag("join_room_button"),
                    color = DoodleColors.Cream,
                    contentDescription = "Buscar salas cercanas y unirse a una",
                )
                Spacer(Modifier.height(8.dp))
                DoodleButton(
                    text = "Juego local (un teléfono)",
                    onClick = { showLocalDialog = true },
                    modifier = Modifier.fillMaxWidth().testTag("local_game_button"),
                    color = DoodleColors.Leaf,
                )
                Spacer(Modifier.height(8.dp))
                DoodleButton(
                    text = "Estadísticas y logros",
                    onClick = { showStatsDialog = true },
                    modifier = Modifier.fillMaxWidth().testTag("stats_button"),
                    color = DoodleColors.Gold,
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        Text(
            text = "Junta a tus amigos cerca: la sala usa Bluetooth y Wi-Fi, sin internet.",
            color = DoodleColors.Cream.copy(alpha = 0.7f),
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
        )
    }

    if (showLocalDialog) {
        LocalPlayersDialog(
            onDismiss = { showLocalDialog = false },
            onStart = { n1, n2 ->
                showLocalDialog = false
                keyboard?.hide()
                GameRepository.startOfflineRoom(listOf(n1, n2))
            },
        )
    }

    if (showStatsDialog) {
        StatsDialog(onDismiss = { showStatsDialog = false })
    }

    if (showPermissionHelp) {
        PermissionHelpDialog(onDismiss = { showPermissionHelp = false })
    }
}

@Composable
private fun LocalPlayersDialog(onDismiss: () -> Unit, onStart: (String, String) -> Unit) {
    var n1 by rememberSaveable { mutableStateOf(UserPreferences.getPlayerName().ifBlank { "Jugador 1" }) }
    var n2 by rememberSaveable { mutableStateOf("Jugador 2") }
    val canStart = n1.isNotBlank() && n2.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DoodleColors.NavyDeep,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(
                "Juego local",
                color = DoodleColors.Cream,
                fontWeight = FontWeight.Black,
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "El primer jugador crea la palabra en secreto.",
                    color = DoodleColors.Cream.copy(alpha = 0.85f),
                    fontSize = 14.sp,
                )
                Spacer(Modifier.height(14.dp))
                DoodleTextField(
                    value = n1,
                    onValueChange = { n1 = it.filter { c -> !c.isWhitespace() }.take(MAX_NAME_LEN) },
                    placeholder = "Jugador 1",
                    label = "Jugador 1 (crea la palabra)",
                    maxLength = MAX_NAME_LEN,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                DoodleTextField(
                    value = n2,
                    onValueChange = { n2 = it.filter { c -> !c.isWhitespace() }.take(MAX_NAME_LEN) },
                    placeholder = "Jugador 2",
                    label = "Jugador 2 (adivina)",
                    maxLength = MAX_NAME_LEN,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            DoodleButton(
                text = "Empezar",
                onClick = { onStart(n1.trim(), n2.trim()) },
                enabled = canStart,
            )
        },
        dismissButton = {
            DoodleButton(text = "Atrás", onClick = onDismiss, color = DoodleColors.Cream)
        },
    )
}

@Composable
private fun PermissionHelpDialog(onDismiss: () -> Unit) {
    BackHandler(onBack = onDismiss)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DoodleColors.NavyDeep,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text("Permisos necesarios", color = DoodleColors.Cream, fontWeight = FontWeight.Black)
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Para que los teléfonos se encuentren por Bluetooth y Wi-Fi, Android " +
                        "pide estos permisos. Se piden solo al crear o buscar una sala: " +
                        "el juego local y las estadísticas no los necesitan.",
                    color = DoodleColors.Cream.copy(alpha = 0.85f),
                    fontSize = 14.sp,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "Ajustes → Aplicaciones → Ahorcado P2P → Permisos",
                    color = DoodleColors.Gold,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                )
            }
        },
        confirmButton = {
            DoodleButton(text = "Entendido", onClick = onDismiss)
        },
    )
}

// ---------------- Previews ----------------

@Preview(showBackground = true, backgroundColor = 0xFF1B2A5E, widthDp = 360, heightDp = 720)
@Composable
private fun MenuScreenPreview() {
    AhorcadoTheme {
        MenuScreen()
    }
}