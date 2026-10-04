package com.aistudio.ahorcado

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.aistudio.ahorcado.data.GameRepository
import com.aistudio.ahorcado.domain.model.GamePhase
import com.aistudio.ahorcado.domain.model.NetMode
import com.aistudio.ahorcado.ui.screens.GameScreen
import com.aistudio.ahorcado.ui.screens.LobbyScreen
import com.aistudio.ahorcado.ui.screens.MenuScreen
import com.aistudio.ahorcado.ui.screens.WordScreen

object Routes {
    const val MENU = "menu"
    const val LOBBY = "lobby"
    const val WORD = "word"
    const val GAME = "game"
}

/**
 * Pantalla correcta según el estado real del juego.
 *
 * La navegación se deriva de aquí y no de los eventos `GoToX`: así rotar,
 * "don't keep activities" o un arranque en frío durante una partida no
 * devuelven al usuario al menú con la ronda viva, y además un evento perdido
 * en segundo plano se recupera solo.
 */
fun routeFor(mode: NetMode, phase: GamePhase): String = when (mode) {
    NetMode.HOST -> when (phase) {
        GamePhase.LOBBY -> Routes.LOBBY
        GamePhase.WORD_PICK -> Routes.WORD
        GamePhase.PLAYING, GamePhase.ROUND_OVER -> Routes.GAME
    }
    NetMode.CLIENT -> when (phase) {
        // El cliente nunca elige palabra: espera en el lobby.
        GamePhase.LOBBY, GamePhase.WORD_PICK -> Routes.LOBBY
        GamePhase.PLAYING, GamePhase.ROUND_OVER -> Routes.GAME
    }
    NetMode.OFFLINE -> when (phase) {
        GamePhase.LOBBY -> Routes.MENU
        GamePhase.WORD_PICK -> Routes.WORD
        GamePhase.PLAYING, GamePhase.ROUND_OVER -> Routes.GAME
    }
}

@Composable
fun GameApp() {
    val navController = rememberNavController()
    val context = LocalContext.current

    val mode by GameRepository.modeFlow.collectAsState()
    val publicState by GameRepository.publicState.collectAsState()

    val correctRoute = routeFor(mode, publicState.phase)
    var currentRoute by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(navController) {
        navController.currentBackStackEntryFlow.collect { entry ->
            currentRoute = entry.destination.route
        }
    }

    LaunchedEffect(correctRoute) {
        if (currentRoute == null || currentRoute == correctRoute) return@LaunchedEffect
        currentRoute = correctRoute
        navController.navigate(correctRoute) {
            popUpTo(navController.graph.startDestinationId) { inclusive = false }
            launchSingleTop = true
        }
    }

    // El repositorio solo emite avisos y toasts; la navegación se deduce del
    // estado para que nunca se contradigan.
    LaunchedEffect(Unit) {
        GameRepository.events.collect { ev ->
            when (ev) {
                is GameRepository.UiEvent.Toast ->
                    Toast.makeText(context, ev.message, Toast.LENGTH_SHORT).show()
                is GameRepository.UiEvent.PlayerJoined ->
                    Toast.makeText(context, "${ev.name} se unió", Toast.LENGTH_SHORT).show()
                is GameRepository.UiEvent.PlayerLeft ->
                    Toast.makeText(context, "${ev.name} salió", Toast.LENGTH_SHORT).show()
                GameRepository.UiEvent.KickedOut ->
                    Toast.makeText(context, "Fuiste expulsado de la sala", Toast.LENGTH_LONG).show()
                GameRepository.UiEvent.RoomFullNotice ->
                    Toast.makeText(context, "Sala llena o partida en curso", Toast.LENGTH_LONG).show()
                GameRepository.UiEvent.HostGone ->
                    Toast.makeText(context, "El anfitrión se desconectó", Toast.LENGTH_LONG).show()
                else -> Unit // GoToMenu / GoToLobby / GoToWord / GoToGame
            }
        }
    }

    // Un único lugar donde se consumen los insets. `safeDrawing` incluye las
    // barras del sistema, el notch y el teclado, así que el área de contenido
    // ya queda por encima del teclado y ninguna pantalla necesita imePadding().
    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        NavHost(
            navController = navController,
            startDestination = currentRoute ?: correctRoute,
        ) {
            composable(Routes.MENU) { MenuScreen() }
            composable(Routes.LOBBY) {
                LobbyScreen(onNavigateToWord = {
                    navController.navigate(Routes.WORD) { launchSingleTop = true }
                })
            }
            composable(Routes.WORD) { WordScreen() }
            composable(Routes.GAME) { GameScreen() }
        }
    }
}