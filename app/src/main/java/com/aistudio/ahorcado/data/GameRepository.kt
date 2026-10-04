package com.aistudio.ahorcado.data

import android.content.Context
import android.util.Log
import com.aistudio.ahorcado.domain.logic.HangmanEngine
import com.aistudio.ahorcado.domain.logic.HangmanEngine.MAX_PLAYERS
import com.aistudio.ahorcado.domain.logic.HangmanEngine.POINTS_PER_LETTER
import com.aistudio.ahorcado.domain.logic.HangmanEngine.TURN_SECONDS
import com.aistudio.ahorcado.domain.logic.HangmanEngine.WIN_BONUS
import com.aistudio.ahorcado.domain.model.FoundHost
import com.aistudio.ahorcado.domain.model.GamePhase
import com.aistudio.ahorcado.domain.model.NetMode
import com.aistudio.ahorcado.domain.model.Player
import com.aistudio.ahorcado.domain.model.PublicState
import com.aistudio.ahorcado.net.MessageProtocol
import com.aistudio.ahorcado.net.NearbyLink
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Fuente única de verdad de la partida.
 *
 * Modelo autoritativo:
 * - En modo HOST y OFFLINE este dispositivo decide todo: valida cada letra
 *   (turno, identidad y fase), lleva el temporizador por deadline y reparte puntos.
 * - En modo CLIENT solo se aplica el estado que envía el host y se le piden
 *   acciones (adivinar, pista).
 * - La palabra secreta vive solo en [secret] (memoria del host) y jamás se
 *   incluye en el estado público durante la ronda.
 */
object GameRepository {

    private const val TAG = "GameRepository"

    sealed interface UiEvent {
        data class Toast(val message: String) : UiEvent
        data object GoToMenu : UiEvent
        data object GoToLobby : UiEvent
        data object GoToWord : UiEvent
        data object GoToGame : UiEvent
        data class PlayerJoined(val name: String) : UiEvent
        data class PlayerLeft(val name: String) : UiEvent
        data object KickedOut : UiEvent
        data object RoomFullNotice : UiEvent
        data object HostGone : UiEvent
    }

    /** Fase de búsqueda de salas, para pintar el lobby en vez de un spinner infinito. */
    sealed interface ScanStatus {
        data object Idle : ScanStatus
        data object Searching : ScanStatus
        data class Error(val reason: String) : ScanStatus
        /** Se pidió la conexión pero el host no respondió. */
        data class Connecting(val endpointId: String) : ScanStatus
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _mode = MutableStateFlow(NetMode.OFFLINE)
    val modeFlow: StateFlow<NetMode> = _mode.asStateFlow()
    var mode: NetMode
        get() = _mode.value
        private set(value) { _mode.value = value }

    private val _localPlayer = MutableStateFlow(Player(id = newId(), name = "Jugador"))
    val localPlayer: StateFlow<Player> = _localPlayer.asStateFlow()

    private val _public = MutableStateFlow(PublicState())
    val publicState: StateFlow<PublicState> = _public.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    private val _foundHosts = MutableStateFlow<List<FoundHost>>(emptyList())
    val foundHosts: StateFlow<List<FoundHost>> = _foundHosts.asStateFlow()

    private val _scanStatus = MutableStateFlow<ScanStatus>(ScanStatus.Idle)
    val scanStatus: StateFlow<ScanStatus> = _scanStatus.asStateFlow()

    /** Palabra secreta: solo existe en el host / modo offline. Nunca viaja en claro. */
    private var secret: String = ""

    /**
     * Reloj monótono local del turno actual. Cada dispositivo lo recalcula a
     * partir de los milisegundos restantes que envía el host, así la cuenta
     * regresiva no depende de que los relojes de pared coincidan.
     */
    private var turnEndsAtElapsed: Long = 0L

    private var turnTotalMs: Long = TURN_SECONDS * 1000L

    /** Solo host: extremo de red -> id de jugador (verificación de identidad). */
    private val endpointToPid = mutableMapOf<String, String>()

    /** Solo cliente: extremo del host. */
    private var hostEndpointId: String? = null

    /** Si true, el próximo PeerLost no genera aviso (expulsión / sala llena / salida). */
    private var suppressPeerLost = false

    private var deadlineJob: Job? = null

    private fun newId(): String = UUID.randomUUID().toString()
    private fun authoritative(): Boolean = mode == NetMode.HOST || mode == NetMode.OFFLINE

    /**
     * Patrón enmascarado "C_S_": información pública, no filtra la palabra.
     * Los espacios se conservan para que "PAPA NOEL" no se muestre como una
     * tirada de 9 casillas sin separación.
     */
    private fun patternFor(secretWord: String, revealed: Set<Char>): String =
        secretWord.map { ch -> if (ch == ' ' || ch in revealed) ch else '_' }.joinToString("")

    /**
     * Segundos que le quedan al turno actual en ESTE dispositivo, calculados con
     * el reloj monótono local. Devuelve [turnTotalMs] cuando no hay turno.
     */
    fun turnRemainingSec(): Int {
        if (_public.value.phase != GamePhase.PLAYING) return 0
        val left = turnEndsAtElapsed - android.os.SystemClock.elapsedRealtime()
        return ((left + 999L) / 1000L).coerceIn(0L, turnTotalMs / 1000L).toInt()
    }

    /** Recalcula el reloj local del turno a partir de un estado recibido o emitido. */
    private fun armLocalClock(state: PublicState) {
        turnTotalMs = state.turnDurationMs.coerceAtLeast(1L)
        val remainingMs = if (state.turnDeadline > 0L) {
            (state.turnDeadline - System.currentTimeMillis()).coerceIn(0L, turnTotalMs)
        } else {
            0L
        }
        turnEndsAtElapsed = android.os.SystemClock.elapsedRealtime() + remainingMs
    }

    // ==================== creación / unión ====================

    fun hostRoom(context: Context, name: String) {
        resetAll()
        mode = NetMode.HOST
        val cleanName = name.ifBlank { "Anfitrión" }.take(24)
        UserPreferences.savePlayerName(cleanName)
        val me = Player(
            id = newId(),
            name = cleanName,
            isHost = true,
            colorIndex = 0,
        )
        _localPlayer.value = me
        _public.value = PublicState(
            phase = GamePhase.LOBBY,
            players = listOf(me),
            creatorId = me.id,
            turnPlayerId = me.id,
        )
        NearbyLink.listener = { ev -> scope.launch { onLinkEvent(ev) } }
        scope.launch(Dispatchers.IO) {
            when (val res = NearbyLink.startHosting(context, me.name)) {
                is NearbyLink.StartResult.Err -> {
                    _scanStatus.value = ScanStatus.Error(res.reason)
                    _events.tryEmit(UiEvent.Toast(res.reason))
                }
                is NearbyLink.StartResult.Ok -> _scanStatus.value = ScanStatus.Searching
            }
        }
        _events.tryEmit(UiEvent.GoToLobby)
    }

    fun discoverRooms(context: Context, name: String) {
        resetAll()
        mode = NetMode.CLIENT
        val cleanName = name.ifBlank { "Jugador" }.take(24)
        UserPreferences.savePlayerName(cleanName)
        val me = Player(id = newId(), name = cleanName)
        _localPlayer.value = me
        _public.value = PublicState(phase = GamePhase.LOBBY, players = listOf(me))
        NearbyLink.listener = { ev -> scope.launch { onLinkEvent(ev) } }
        _scanStatus.value = ScanStatus.Searching
        scope.launch(Dispatchers.IO) {
            when (val res = NearbyLink.startDiscovering(context, me.name)) {
                is NearbyLink.StartResult.Err -> {
                    _scanStatus.value = ScanStatus.Error(res.reason)
                    _events.tryEmit(UiEvent.Toast(res.reason))
                }
                is NearbyLink.StartResult.Ok -> Unit
            }
        }
        _events.tryEmit(UiEvent.GoToLobby)
    }

    /** Reintenta el escaneo tras un error, sin rehacer la sala desde cero. */
    fun retryScan(context: Context) {
        if (mode != NetMode.CLIENT) return
        _scanStatus.value = ScanStatus.Searching
        scope.launch(Dispatchers.IO) {
            when (val res = NearbyLink.startDiscovering(context, _localPlayer.value.name)) {
                is NearbyLink.StartResult.Err -> {
                    _scanStatus.value = ScanStatus.Error(res.reason)
                    _events.tryEmit(UiEvent.Toast(res.reason))
                }
                is NearbyLink.StartResult.Ok -> Unit
            }
        }
    }

    fun joinRoom(endpointId: String) {
        if (mode != NetMode.CLIENT) return
        NearbyLink.stopDiscovery()
        _scanStatus.value = ScanStatus.Connecting(endpointId)
        NearbyLink.connectTo(endpointId)
    }

    /** Cancela un intento de conexi�n: la fila deja de quedar en spinner eterno. */
    fun cancelJoin() {
        if (mode != NetMode.CLIENT) return
        if (_scanStatus.value is ScanStatus.Connecting) NearbyLink.stopDiscovery()
        _scanStatus.value = ScanStatus.Searching
    }

    /** Juego local en este teléfono: el primer nombre crea la palabra. */
    fun startOfflineRoom(names: List<String>) {
        resetAll()
        mode = NetMode.OFFLINE
        val clean = names.map { it.ifBlank { "Jugador" }.take(24) }.take(MAX_PLAYERS)
        require(clean.size >= 2) { "Se necesitan al menos 2 jugadores" }
        clean.firstOrNull()?.let { UserPreferences.savePlayerName(it) }
        val players = clean.mapIndexed { i, n ->
            Player(id = newId(), name = n, isHost = i == 0, colorIndex = i % MAX_PLAYERS)
        }
        _localPlayer.value = players.first()
        _public.value = PublicState(
            phase = GamePhase.WORD_PICK,
            players = players,
            creatorId = players.first().id,
            turnPlayerId = players.first().id,
        )
        _events.tryEmit(UiEvent.GoToWord)
    }

    // ==================== flujo de ronda ====================

    fun pickWord(raw: String, category: String, hint: String): HangmanEngine.WordValidation {
        val validation = HangmanEngine.validateWord(raw)
        if (validation !is HangmanEngine.WordValidation.Ok) return validation
        if (!authoritative()) {
            return HangmanEngine.WordValidation.Err("Solo el anfitrión elige la palabra")
        }
        val s = _public.value
        if (s.phase != GamePhase.WORD_PICK && s.phase != GamePhase.LOBBY) {
            return HangmanEngine.WordValidation.Err("La ronda ya empezó")
        }

        secret = validation.normalized
        val ids = s.players.map { it.id }
        val firstTurn = HangmanEngine.nextTurnId(ids, s.creatorId, s.creatorId) ?: s.creatorId
        val now = System.currentTimeMillis()
        val next = s.copy(
            phase = GamePhase.PLAYING,
            wordLength = HangmanEngine.letterCount(secret),
            pattern = patternFor(secret, emptySet()),
            category = category.ifBlank { "General" }.take(24),
            hint = hint.trim().take(120),
            hintRevealed = false,
            revealed = emptySet(),
            guessed = emptySet(),
            errors = 0,
            turnPlayerId = firstTurn,
            turnDeadline = now + TURN_SECONDS * 1000L,
            turnDurationMs = TURN_SECONDS * 1000L,
            turnSeconds = TURN_SECONDS,
            lastLetter = null,
            lastPlayerId = null,
            lastCorrect = null,
            winnerId = null,
            secretWord = "",
        )
        setAndBroadcast(next)
        if (mode == NetMode.HOST) NearbyLink.stopAdvertising()
        armDeadline()
        _events.tryEmit(UiEvent.GoToGame)
        return validation
    }

    fun guess(letter: Char) = guessAs(letter, _localPlayer.value.id)

    fun guessAs(letter: Char, playerId: String) {
        val l = letter.uppercaseChar()
        if (l !in HangmanEngine.ALPHABET) return
        when (mode) {
            NetMode.HOST, NetMode.OFFLINE -> applyAuthoritativeGuess(l, playerId)
            NetMode.CLIENT -> {
                val host = hostEndpointId ?: return
                NearbyLink.send(MessageProtocol.guess(playerId, l), listOf(host))
            }
        }
    }

    /** Arriesgar palabra completa (Todo o Nada). */
    fun guessFullWord(word: String) = guessFullWordAs(word, _localPlayer.value.id)

    fun guessFullWordAs(word: String, playerId: String) {
        val normalized = HangmanEngine.normalizeWord(word.trim())
        if (normalized.length < HangmanEngine.MIN_WORD_LEN) return
        when (mode) {
            NetMode.HOST, NetMode.OFFLINE -> applyAuthoritativeFullWordGuess(normalized, playerId)
            NetMode.CLIENT -> {
                val host = hostEndpointId ?: return
                NearbyLink.send(MessageProtocol.guessWord(playerId, normalized), listOf(host))
            }
        }
    }

    fun requestHint() = requestHintAs(_localPlayer.value.id)

    /**
     * La pista es un recurso de la ronda: solo la puede gastar quien tiene el
     * turno. Antes cualquiera la revelaba para toda la mesa en cualquier momento.
     */
    fun requestHintAs(playerId: String) {
        val s = _public.value
        if (s.phase != GamePhase.PLAYING || s.hintRevealed || s.hint.isBlank()) return
        if (s.turnPlayerId != playerId) return
        when (mode) {
            NetMode.HOST, NetMode.OFFLINE -> setAndBroadcast(s.copy(hintRevealed = true))
            NetMode.CLIENT -> {
                val host = hostEndpointId ?: return
                NearbyLink.send(MessageProtocol.hint(playerId), listOf(host))
            }
        }
    }

    fun kick(playerId: String) {
        if (mode != NetMode.HOST) return
        val endpoint = endpointToPid.entries.firstOrNull { it.value == playerId }?.key
        if (endpoint != null) {
            NearbyLink.send(MessageProtocol.kicked(), listOf(endpoint))
            scope.launch {
                delay(400)
                NearbyLink.disconnectPeer(endpoint)
            }
        }
        removePlayer(playerId, announce = true)
    }

    fun rematch() {
        if (!authoritative()) return
        deadlineJob?.cancel()
        secret = ""
        val s = _public.value
        val next = s.copy(
            phase = GamePhase.WORD_PICK,
            wordLength = 0,
            pattern = "",
            hint = "",
            hintRevealed = false,
            revealed = emptySet(),
            guessed = emptySet(),
            errors = 0,
            turnPlayerId = s.creatorId,
            turnDeadline = 0L,
            lastLetter = null,
            lastPlayerId = null,
            lastCorrect = null,
            winnerId = null,
            secretWord = "",
        )
        setAndBroadcast(next)
        if (mode == NetMode.HOST) {
            scope.launch(Dispatchers.IO) {
                NearbyLink.startHosting(
                    appContext ?: return@launch,
                    _localPlayer.value.name,
                )
            }
        }
        _events.tryEmit(UiEvent.GoToWord)
    }

    fun leaveToMenu() {
        val pid = _localPlayer.value.id
        if (mode == NetMode.CLIENT) {
            hostEndpointId?.let { NearbyLink.send(MessageProtocol.leave(pid), listOf(it)) }
        }
        resetAll()
        _events.tryEmit(UiEvent.GoToMenu)
    }

    // ==================== red (host) ====================

    private fun onLinkEvent(ev: NearbyLink.LinkEvent) {
        when (ev) {
            is NearbyLink.LinkEvent.PeerConnected -> onPeerConnected(ev.endpointId)
            is NearbyLink.LinkEvent.PeerLost -> onPeerLost(ev.endpointId)
            is NearbyLink.LinkEvent.BytesReceived -> onBytes(ev.endpointId, ev.bytes)
            is NearbyLink.LinkEvent.EndpointFound ->
                if (mode == NetMode.CLIENT) {
                    val cur = _foundHosts.value
                    if (cur.none { it.endpointId == ev.endpointId }) {
                        _foundHosts.value = cur + FoundHost(ev.endpointId, ev.name)
                    }
                }
            is NearbyLink.LinkEvent.EndpointLost ->
                if (mode == NetMode.CLIENT) {
                    _foundHosts.value = _foundHosts.value.filter { it.endpointId != ev.endpointId }
                }
        }
    }

    private fun onPeerConnected(endpointId: String) {
        if (mode == NetMode.HOST) {
            Log.d(TAG, "Extremo conectado: $endpointId (esperando HELLO)")
        } else if (mode == NetMode.CLIENT) {
            if (hostEndpointId == null) {
                hostEndpointId = endpointId
                NearbyLink.send(
                    MessageProtocol.hello(_localPlayer.value.id, _localPlayer.value.name),
                    listOf(endpointId),
                )
            }
        }
    }

    private fun onPeerLost(endpointId: String) {
        if (mode == NetMode.HOST) {
            val pid = endpointToPid.remove(endpointId) ?: return
            val s = _public.value
            if (s.phase == GamePhase.LOBBY || s.phase == GamePhase.WORD_PICK) {
                removePlayer(pid, announce = true)
            } else {
                val players = s.players.map {
                    if (it.id == pid) it.copy(connected = false) else it
                }
                var next = s.copy(players = players)
                if (s.turnPlayerId == pid) {
                    val ids = players.filter { it.connected }.map { it.id }
                    next = next.copy(
                        turnPlayerId = HangmanEngine.nextTurnId(ids, s.creatorId, pid)
                            ?: ids.firstOrNull().orEmpty(),
                        turnDeadline = System.currentTimeMillis() + TURN_SECONDS * 1000L,
                        turnDurationMs = TURN_SECONDS * 1000L,
                    )
                }
                setAndBroadcast(next)
                armDeadline()
                s.players.find { it.id == pid }?.let {
                    _events.tryEmit(UiEvent.PlayerLeft(it.name))
                }
            }
        } else if (mode == NetMode.CLIENT) {
            if (suppressPeerLost) {
                suppressPeerLost = false
                return
            }
            // El host se perdi�: si solo hab�amos intentado unirnos, volvemos a
            // escanar en vez de dejar la fila en spinner para siempre.
            if (endpointId == hostEndpointId) {
                hostEndpointId = null
                if (_scanStatus.value is ScanStatus.Connecting) {
                    NearbyLink.startDiscovering(
                        appContext ?: return,
                        _localPlayer.value.name,
                    )
                    _scanStatus.value = ScanStatus.Searching
                    _events.tryEmit(UiEvent.Toast("No se pudo conectar con esa sala"))
                    return
                }
                _events.tryEmit(UiEvent.HostGone)
                resetAll()
                _events.tryEmit(UiEvent.GoToMenu)
            }
        }
    }

    private fun onBytes(endpointId: String, bytes: ByteArray) {
        when (val msg = MessageProtocol.parse(bytes)) {
            is MessageProtocol.NetMessage.Hello -> if (mode == NetMode.HOST) onHello(endpointId, msg)
            is MessageProtocol.NetMessage.Guess -> if (mode == NetMode.HOST) onRemoteGuess(endpointId, msg)
            is MessageProtocol.NetMessage.GuessWord -> if (mode == NetMode.HOST) onRemoteGuessWord(endpointId, msg)
            is MessageProtocol.NetMessage.Hint -> if (mode == NetMode.HOST) onRemoteHint(endpointId, msg)
            is MessageProtocol.NetMessage.Leave -> if (mode == NetMode.HOST) {
                val pid = endpointToPid.remove(endpointId)
                if (pid != null) removePlayer(pid, announce = true)
            }
            is MessageProtocol.NetMessage.State -> if (mode == NetMode.CLIENT) onState(msg)
            is MessageProtocol.NetMessage.Kicked -> if (mode == NetMode.CLIENT) {
                suppressPeerLost = true
                _events.tryEmit(UiEvent.KickedOut)
                resetAll()
                _events.tryEmit(UiEvent.GoToMenu)
            }
            is MessageProtocol.NetMessage.RoomFull -> if (mode == NetMode.CLIENT) {
                suppressPeerLost = true
                _events.tryEmit(UiEvent.RoomFullNotice)
            }
            is MessageProtocol.NetMessage.Unknown -> Unit
        }
    }

    private fun onHello(endpointId: String, msg: MessageProtocol.NetMessage.Hello) {
        val s = _public.value
        val known = s.players.find { it.id == msg.playerId }
        if (known != null) {
            endpointToPid[endpointId] = msg.playerId
            val players = s.players.map {
                if (it.id == msg.playerId) it.copy(connected = true, name = msg.name.take(24)) else it
            }
            setAndBroadcast(s.copy(players = players))
            _events.tryEmit(UiEvent.PlayerJoined(msg.name.take(24)))
            return
        }
        if (s.phase != GamePhase.LOBBY || s.players.size >= MAX_PLAYERS) {
            NearbyLink.send(MessageProtocol.roomFull(), listOf(endpointId))
            scope.launch {
                delay(400)
                NearbyLink.disconnectPeer(endpointId)
            }
            return
        }
        val player = Player(
            id = msg.playerId,
            name = msg.name.take(24).ifBlank { "Jugador" },
            colorIndex = s.players.size % MAX_PLAYERS,
        )
        endpointToPid[endpointId] = player.id
        setAndBroadcast(s.copy(players = s.players + player))
        _events.tryEmit(UiEvent.PlayerJoined(player.name))
    }

    private fun onRemoteGuess(endpointId: String, msg: MessageProtocol.NetMessage.Guess) {
        val mapped = endpointToPid[endpointId]
        if (mapped == null || mapped != msg.playerId) return
        applyAuthoritativeGuess(msg.letter, msg.playerId)
    }

    private fun onRemoteGuessWord(endpointId: String, msg: MessageProtocol.NetMessage.GuessWord) {
        val mapped = endpointToPid[endpointId]
        if (mapped == null || mapped != msg.playerId) return
        applyAuthoritativeFullWordGuess(msg.word, msg.playerId)
    }

    private fun onRemoteHint(endpointId: String, msg: MessageProtocol.NetMessage.Hint) {
        val mapped = endpointToPid[endpointId]
        if (mapped == null || mapped != msg.playerId) return
        val s = _public.value
        // El host tambi�n valida el turno: un cliente no debe poder saltarse la
        // comprobaci�n enviando el mensaje a mano.
        if (s.phase == GamePhase.PLAYING && !s.hintRevealed && s.hint.isNotBlank() &&
            s.turnPlayerId == msg.playerId
        ) {
            setAndBroadcast(s.copy(hintRevealed = true))
        }
    }

    private fun onState(msg: MessageProtocol.NetMessage.State) {
        val prev = _public.value.phase
        val next = msg.state
        _public.value = next
        armLocalClock(next)
        _localPlayer.value = _localPlayer.value.copy(
            score = next.players.find { it.id == _localPlayer.value.id }?.score ?: 0,
        )
        if (next.phase == GamePhase.PLAYING && prev != GamePhase.PLAYING) {
            _events.tryEmit(UiEvent.GoToGame)
        }
    }

    // ==================== lógica autoritativa ====================

    private fun applyAuthoritativeGuess(letter: Char, playerId: String) {
        val s = _public.value
        if (s.phase != GamePhase.PLAYING) return
        if (playerId != s.turnPlayerId) return
        if (playerId == s.creatorId) return
        val player = s.players.find { it.id == playerId }
        if (player == null || !player.connected) return

        val res = HangmanEngine.applyGuess(
            HangmanEngine.RoundProgress(secret, s.revealed, s.guessed, s.errors),
            letter,
        )
        if (res.alreadyGuessed) return

        var players = s.players
        if (res.correct) {
            val pts = POINTS_PER_LETTER * res.occurrences
            players = players.map {
                if (it.id == playerId) it.copy(score = it.score + pts) else it
            }
        }

        val now = System.currentTimeMillis()
        val next = when {
            res.won -> {
                players = players.map {
                    if (it.id == playerId) it.copy(score = it.score + WIN_BONUS) else it
                }
                s.copy(
                    revealed = res.progress.revealed,
                    guessed = res.progress.guessed,
                    errors = res.progress.errors,
                    players = players,
                    phase = GamePhase.ROUND_OVER,
                    pattern = secret,
                    secretWord = secret,
                    turnDeadline = 0L,
                    lastLetter = letter,
                    lastPlayerId = playerId,
                    lastCorrect = true,
                    winnerId = playerId,
                )
            }
            res.lost -> s.copy(
                revealed = res.progress.revealed,
                guessed = res.progress.guessed,
                errors = res.progress.errors,
                players = players,
                phase = GamePhase.ROUND_OVER,
                pattern = secret,
                secretWord = secret,
                turnDeadline = 0L,
                lastLetter = letter,
                lastPlayerId = playerId,
                lastCorrect = false,
            )
            else -> {
                val ids = players.filter { it.connected }.map { it.id }
                val nextId = HangmanEngine.nextTurnId(ids, s.creatorId, playerId)
                    ?: playerId
                s.copy(
                    revealed = res.progress.revealed,
                    guessed = res.progress.guessed,
                    errors = res.progress.errors,
                    players = players,
                    pattern = patternFor(secret, res.progress.revealed),
                    turnPlayerId = nextId,
                    turnDeadline = now + TURN_SECONDS * 1000L,
            turnDurationMs = TURN_SECONDS * 1000L,
                    lastLetter = letter,
                    lastPlayerId = playerId,
                    lastCorrect = res.correct,
                )
            }
        }
        setAndBroadcast(next)
        armDeadline()
    }

    private fun applyAuthoritativeFullWordGuess(guessedWord: String, playerId: String) {
        val s = _public.value
        if (s.phase != GamePhase.PLAYING) return
        if (playerId != s.turnPlayerId) return
        if (playerId == s.creatorId) return
        val player = s.players.find { it.id == playerId }
        if (player == null || !player.connected) return

        val correct = (guessedWord == secret)
        var players = s.players

        val next = if (correct) {
            val doubleBonus = WIN_BONUS * 2
            players = players.map {
                if (it.id == playerId) it.copy(score = it.score + doubleBonus) else it
            }
            s.copy(
                revealed = secret.toSet(),
                guessed = s.guessed + secret.toSet(),
                players = players,
                phase = GamePhase.ROUND_OVER,
                pattern = secret,
                secretWord = secret,
                turnDeadline = 0L,
                winnerId = playerId,
                lastCorrect = true,
                lastPlayerId = playerId,
            )
        } else {
            // Todo o nada: fallo en palabra completa = derrota inmediata (maxErrors alcanzado)
            s.copy(
                errors = s.maxErrors,
                players = players,
                phase = GamePhase.ROUND_OVER,
                pattern = secret,
                secretWord = secret,
                turnDeadline = 0L,
                lastCorrect = false,
                lastPlayerId = playerId,
            )
        }
        setAndBroadcast(next)
        armDeadline()
    }

    private fun onDeadline() {
        val s = _public.value
        if (!authoritative() || s.phase != GamePhase.PLAYING) return
        val ids = s.players.filter { it.connected }.map { it.id }
        val guessers = ids.filter { it != s.creatorId }
        val now = System.currentTimeMillis()
        val next = if (guessers.size <= 1) {
            val errors = s.errors + 1
            if (errors >= s.maxErrors) {
                s.copy(
                    errors = errors,
                    phase = GamePhase.ROUND_OVER,
                    pattern = secret,
                    secretWord = secret,
                    turnDeadline = 0L,
                    lastLetter = null,
                    lastPlayerId = null,
                    lastCorrect = false,
                )
            } else {
                s.copy(
                    errors = errors,
                    turnDeadline = now + TURN_SECONDS * 1000L,
            turnDurationMs = TURN_SECONDS * 1000L,
                    lastLetter = null,
                    lastPlayerId = null,
                    lastCorrect = false,
                )
            }
        } else {
            val nextId = HangmanEngine.nextTurnId(ids, s.creatorId, s.turnPlayerId)
                ?: s.turnPlayerId
            s.copy(
                turnPlayerId = nextId,
                turnDeadline = now + TURN_SECONDS * 1000L,
            turnDurationMs = TURN_SECONDS * 1000L,
                lastLetter = null,
                lastPlayerId = null,
                lastCorrect = null,
            )
        }
        setAndBroadcast(next)
        armDeadline()
    }

    private fun armDeadline() {
        deadlineJob?.cancel()
        if (!authoritative()) return
        val deadline = _public.value.turnDeadline
        if (_public.value.phase != GamePhase.PLAYING || deadline <= 0L) return
        val expected = deadline
        deadlineJob = scope.launch {
            val wait = expected - System.currentTimeMillis()
            if (wait > 0) delay(wait)
            if (_public.value.turnDeadline == expected) onDeadline()
        }
    }

    private fun removePlayer(playerId: String, announce: Boolean) {
        val s = _public.value
        val player = s.players.find { it.id == playerId } ?: return
        val players = s.players.filter { it.id != playerId }
        var next = s.copy(players = players)
        if (s.turnPlayerId == playerId && s.phase == GamePhase.PLAYING) {
            val ids = players.filter { it.connected }.map { it.id }
            next = next.copy(
                turnPlayerId = HangmanEngine.nextTurnId(ids, s.creatorId, playerId)
                    ?: ids.firstOrNull().orEmpty(),
                turnDeadline = System.currentTimeMillis() + TURN_SECONDS * 1000L,
                turnDurationMs = TURN_SECONDS * 1000L,
            )
        }
        setAndBroadcast(next)
        armDeadline()
        if (announce) _events.tryEmit(UiEvent.PlayerLeft(player.name))
    }

    private fun setAndBroadcast(s: PublicState) {
        val prevPhase = _public.value.phase
        _public.value = s
        armLocalClock(s)

        if (s.phase == GamePhase.ROUND_OVER && prevPhase == GamePhase.PLAYING) {
            recordLocalGameOutcome(s)
        }

        if (mode == NetMode.HOST) {
            NearbyLink.send(MessageProtocol.state(s), NearbyLink.connectedPeers)
        }
    }

    private fun recordLocalGameOutcome(state: PublicState) {
        val me = _localPlayer.value
        val mePlayer = state.players.find { it.id == me.id }
        val won = state.winnerId == me.id
        val scoreEarned = mePlayer?.score ?: 0
        val errorsCount = state.errors
        val secretWord = secret.ifEmpty { state.secretWord.ifEmpty { state.pattern } }

        val newTrophies = UserPreferences.recordMatch(
            won = won,
            scoreEarned = scoreEarned,
            errorsCount = errorsCount,
            secretWord = secretWord,
            mode = modeLabel(),
        )

        newTrophies.forEach { trophyTitle ->
            _events.tryEmit(UiEvent.Toast("?? �Logro desbloqueado: $trophyTitle!"))
        }
    }

    /** Etiqueta legible del modo para el historial: nunca el enum crudo. */
    private fun modeLabel(): String = when (mode) {
        NetMode.OFFLINE -> "Juego local"
        NetMode.HOST -> "Sala (anfitri�n)"
        NetMode.CLIENT -> "Sala (invitado)"
    }

    // ==================== utilidades ====================

    private var appContext: Context? = null

    fun attachAppContext(context: Context) {
        appContext = context.applicationContext
        UserPreferences.init(context)
        val savedName = UserPreferences.getPlayerName()
        if (savedName.isNotBlank() && (_localPlayer.value.name == "Jugador" || _localPlayer.value.name.isBlank())) {
            _localPlayer.value = _localPlayer.value.copy(name = savedName)
        }
    }

    private fun resetAll() {
        deadlineJob?.cancel()
        deadlineJob = null
        NearbyLink.stopAll()
        endpointToPid.clear()
        hostEndpointId = null
        suppressPeerLost = false
        secret = ""
        turnEndsAtElapsed = 0L
        turnTotalMs = TURN_SECONDS * 1000L
        // Sin esto, al volver al men� el estado seguir�a diciendo HOST/CLIENT y
        // la pantalla se quedar�a en el lobby en vez de volver al men�.
        mode = NetMode.OFFLINE
        _scanStatus.value = ScanStatus.Idle
        _foundHosts.value = emptyList()
        _public.value = PublicState()
    }
}
