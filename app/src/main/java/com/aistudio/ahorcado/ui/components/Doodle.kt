package com.aistudio.ahorcado.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.ahorcado.domain.logic.HangmanEngine
import com.aistudio.ahorcado.domain.model.Player
import com.aistudio.ahorcado.ui.theme.AhorcadoTheme
import com.aistudio.ahorcado.ui.theme.DoodleColors

/** Altura mínima respetable para cualquier control táctil. */
val MinTouchTarget: Dp = 48.dp

/**
 * Botón estilo doodle con sombra dura y hundido al presionar.
 *
 * Sin animación de entrada: `offset` no participa en la medición, así que un
 * deslizamiento inicial de -70dp hacía que los botones de `AlertDialog` se
 * solaparan y se recortaran durante la apertura.
 */
@Composable
fun DoodleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = DoodleColors.Wood,
    textColor: Color = DoodleColors.Ink,
    enabled: Boolean = true,
    contentDescription: String? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val offsetX = if (isPressed) 2.dp else 0.dp
    val offsetY = if (isPressed) 2.dp else 0.dp
    val shadowOffsetX = if (isPressed) 2.dp else 4.dp
    val shadowOffsetY = if (isPressed) 2.dp else 5.dp

    val shape = RoundedCornerShape(16.dp)

    Box(
        modifier = modifier.padding(bottom = 5.dp, end = 4.dp),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = shadowOffsetX, y = shadowOffsetY)
                .clip(shape)
                .background(if (enabled) DoodleColors.Ink else DoodleColors.Ink.copy(alpha = 0.25f)),
        )
        Box(
            modifier = Modifier
                .offset(x = offsetX, y = offsetY)
                .clip(shape)
                .background(if (enabled) color else color.copy(alpha = 0.45f))
                .border(BorderStroke(3.dp, DoodleColors.Ink), shape)
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                )
                // heightIn en vez de padding fijo: con fuente grande el texto
                // ya no se recorta dentro del botón.
                .heightIn(min = MinTouchTarget)
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .then(
                    if (contentDescription != null) {
                        Modifier.semantics { this.contentDescription = contentDescription }
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Black,
                fontSize = 16.sp,
                color = if (enabled) textColor else textColor.copy(alpha = 0.55f),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Campo de texto estilo doodle: fondo crema, borde grueso de tinta.
 *
 * Añade soporte de teclado, estado de error y contador opcional, porque
 * truncar en silencio a los N caracteres era el feedback que le quedaba al
 * usuario cuando escribía una palabra larga.
 */
@Composable
fun DoodleTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    label: String? = null,
    contentDescription: String? = null,
    imeAction: ImeAction = ImeAction.Done,
    keyboardType: KeyboardType = KeyboardType.Text,
    onImeAction: (() -> Unit)? = null,
    isError: Boolean = false,
    maxLength: Int? = null,
) {
    val shape = RoundedCornerShape(14.dp)
    val atLimit = maxLength != null && value.length >= maxLength

    Column(modifier = modifier) {
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                color = DoodleColors.Cream.copy(alpha = 0.9f),
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp,
                modifier = Modifier.padding(bottom = 4.dp, start = 4.dp),
            )
        }
        Box(modifier = Modifier.padding(bottom = 4.dp, end = 3.dp)) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .offset(x = 3.dp, y = 4.dp)
                    .clip(shape)
                    .background(DoodleColors.Ink.copy(alpha = 0.35f)),
            )
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = {
                    Text(
                        placeholder,
                        color = DoodleColors.Ink.copy(alpha = 0.5f),
                        fontWeight = FontWeight.Medium,
                    )
                },
                singleLine = singleLine,
                isError = isError,
                shape = shape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = DoodleColors.Cream,
                    unfocusedContainerColor = DoodleColors.Cream,
                    errorContainerColor = DoodleColors.Cream,
                    focusedTextColor = DoodleColors.Ink,
                    unfocusedTextColor = DoodleColors.Ink,
                    errorTextColor = DoodleColors.Ink,
                    cursorColor = DoodleColors.Ink,
                    focusedBorderColor = if (isError) DoodleColors.Brick else DoodleColors.Ink,
                    unfocusedBorderColor = if (isError) DoodleColors.Brick else DoodleColors.Ink,
                    errorBorderColor = DoodleColors.Brick,
                ),
                textStyle = TextStyle(
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                ),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    keyboardType = keyboardType,
                    imeAction = imeAction,
                ),
                keyboardActions = KeyboardActions(
                    onDone = { onImeAction?.invoke() },
                    onGo = { onImeAction?.invoke() },
                    onSearch = { onImeAction?.invoke() },
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = MinTouchTarget)
                    .then(
                        if (contentDescription != null) {
                            Modifier.semantics { this.contentDescription = contentDescription }
                        } else {
                            Modifier
                        },
                    ),
            )
        }
        if (maxLength != null) {
            Text(
                text = if (atLimit) {
                    "Límite alcanzado: $maxLength caracteres"
                } else {
                    "${value.length}/$maxLength"
                },
                color = if (atLimit) DoodleColors.Gold else DoodleColors.Cream.copy(alpha = 0.65f),
                fontWeight = if (atLimit) FontWeight.Bold else FontWeight.Normal,
                fontSize = 12.sp,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth().padding(end = 6.dp),
            )
        }
    }
}

/** Tarjeta contenedora estilo doodle con fondo azul marino profundo, borde y sombra. */
@Composable
fun DoodleCard(
    modifier: Modifier = Modifier,
    backgroundColor: Color = DoodleColors.NavyDeep,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Box(modifier = modifier.padding(bottom = 4.dp, end = 4.dp)) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = 4.dp, y = 4.dp)
                .clip(shape)
                .background(DoodleColors.Ink.copy(alpha = 0.4f)),
        )
        Box(
            modifier = Modifier
                .clip(shape)
                .background(backgroundColor)
                .border(BorderStroke(3.dp, DoodleColors.Ink), shape)
                .padding(16.dp),
        ) {
            content()
        }
    }
}

/**
 * Ficha de letra. Los estados se distinguen por color *y* por opacidad del
 * texto legible: antes la letra fallada usaba tinta al 30% sobre crema al 40%,
 * que es prácticamente invisible.
 */
@Composable
fun LetterTile(
    letter: Char?,
    state: HangmanEngine.KeyState,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    tileSize: Dp = 44.dp,
    dimmed: Boolean = false,
) {
    val (bg, fg, label) = when (state) {
        HangmanEngine.KeyState.UNUSED -> Triple(DoodleColors.Cream, DoodleColors.Ink, "sin usar")
        HangmanEngine.KeyState.CORRECT -> Triple(DoodleColors.Leaf, DoodleColors.Paper, "acertada")
        HangmanEngine.KeyState.WRONG -> Triple(DoodleColors.CreamDark, DoodleColors.Ink, "fallada")
    }
    val shape = RoundedCornerShape(10.dp)
    val clickableMod =
        if (onClick != null && state == HangmanEngine.KeyState.UNUSED) {
            Modifier.clickable(onClick = onClick)
        } else {
            Modifier
        }
    val borderWidth = if (state == HangmanEngine.KeyState.CORRECT) 3.dp else 2.2.dp
    val borderColor = if (state == HangmanEngine.KeyState.CORRECT) DoodleColors.Ink else DoodleColors.Ink.copy(alpha = 0.85f)

    Box(
        modifier = modifier
            .size(tileSize)
            .clip(shape)
            .background(if (dimmed) bg.copy(alpha = 0.35f) else bg)
            .border(BorderStroke(borderWidth, borderColor), shape)
            .then(clickableMod)
            .semantics { contentDescription = "Letra $letter, $label" },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = letter?.toString() ?: "",
            fontWeight = FontWeight.Black,
            fontSize = (tileSize.value * 0.46f).sp,
            color = if (dimmed) fg.copy(alpha = 0.45f) else fg,
        )
    }
}

/** Distribución del teclado en 7 columnas: 4 filas de 27 letras. */
val KeyboardRows: List<String> = listOf(
    "ABCDEFG",
    "HIJKLMN",
    "OPQRSTU",
    "VWXYZÑ",
)

/**
 * Casillas de la palabra: muestra el patrón enmascarado ("C_S_").
 *
 * El tamaño de la casilla se deriva del ancho disponible y solo baja del máximo
 * legible si no cabe de otra forma. Antes tenía un `coerceIn(18.dp, 40.dp)`
 * cuyo mínimo forcesado hacía que una palabra de 15 letras en una pantalla
 * estrecha se saliera del todo, porque la `Row` interna por palabra no puede
 * partirse. Ahora las letras van sueltas en un FlowRow, que sí envuelve.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WordBlanks(
    pattern: String,
    modifier: Modifier = Modifier,
) {
    if (pattern.isEmpty()) return

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        val available = maxWidth
        val words = remember(pattern) { pattern.split(" ").filter { it.isNotEmpty() } }
        val longest = remember(words) { words.maxOfOrNull { it.length }?.coerceAtLeast(1) ?: 1 }

        val letterGap = if (longest >= 12) 2.dp else if (longest >= 8) 3.dp else 5.dp
        val wordGap = 12.dp

        val tileSize = remember(available, words, letterGap, wordGap) {
            fun widthAt(t: Dp): Dp {
                val n = words.sumOf { it.length }
                val w = words.size
                // FlowRow aplica letterGap entre TODOS los items, separadores
                // de palabra incluidos. Hay n letras + (w-1) separadores, luego
                // n + w - 2 huecos, más el ancho de los separadores.
                val gaps = (n + w - 2).coerceAtLeast(0)
                return t * n + letterGap * gaps + wordGap * (w - 1)
            }
            // Bajamos del máximo legible hasta que quepa en una línea. El suelo
            // es 20.dp: por debajo la letra deja de leerse, y como las letras
            // van sueltas en el FlowRow es mejor que salten de línea a que
            // encoger más. Antes el mínimo era 18.dp fijo y se desbordaba.
            var t = 40.dp
            while (t > 20.dp && widthAt(t) > available) t -= 1.dp
            t
        }

        val fontSize = (tileSize.value * 0.5f).sp
        val borderWidth = if (tileSize < 30.dp) 1.8.dp else 2.5.dp
        val cornerRadius = (tileSize.value * 0.25f).dp

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(letterGap, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(letterGap),
        ) {
            words.forEachIndexed { wordIndex, word ->
                if (wordIndex > 0) Spacer(Modifier.size(wordGap))
                word.forEach { ch ->
                    val visible = ch != '_'
                    val shape = RoundedCornerShape(cornerRadius)
                    Box(
                        modifier = Modifier
                            .size(tileSize)
                            .clip(shape)
                            .background(if (visible) DoodleColors.Leaf else DoodleColors.Cream)
                            .border(BorderStroke(borderWidth, DoodleColors.Ink), shape)
                            .clearAndSetSemantics {
                                contentDescription = if (visible) "Letra $ch" else "Letra oculta"
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (visible) ch.toString() else "–",
                            fontWeight = FontWeight.Black,
                            fontSize = fontSize,
                            color = if (visible) DoodleColors.Paper else DoodleColors.Ink.copy(alpha = 0.4f),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Chip de jugador. El fondo no se atenúa con alpha para los que no tienen el
 * turno: eso dejaba el nombre a 2.5:1 de contraste, ilegible. Ahora el color
 * claro siempre es la tinta sobre un fondo opaco, y el turno se marca con
 * borde dorado + fondo sólido.
 */
@Composable
fun PlayerChip(
    player: Player,
    isTurn: Boolean,
    isMe: Boolean,
    modifier: Modifier = Modifier,
) {
    val base = DoodleColors.PlayerColors[player.colorIndex % DoodleColors.PlayerColors.size]
    val shape = RoundedCornerShape(14.dp)
    // Turno: fondo opaco con texto tinta (7.7:1). Fuera de turno: el color de
    // jugador al 22% sobre navy, que solo aguanta texto crema (9.6:1). Antes se
    // usaba tinta sobre ese fondo atenuado y quedaba a 2.5:1, ilegible.
    val bg = if (isTurn) base else base.copy(alpha = 0.22f)
    val fg = if (isTurn) DoodleColors.Ink else DoodleColors.Cream

    Column(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .border(
                BorderStroke(if (isTurn) 3.5.dp else 2.dp, if (isTurn) DoodleColors.Gold else DoodleColors.Cream.copy(alpha = 0.45f)),
                shape,
            )
            .defaultMinSize(minHeight = MinTouchTarget)
            .padding(horizontal = 12.dp, vertical = 7.dp)
            .clearAndSetSemantics {
                contentDescription = buildString {
                    append(player.name)
                    if (isMe) append(" (tú)")
                    if (isTurn) append(", es su turno")
                    if (!player.connected) append(", desconectado")
                    append(", ${player.score} puntos")
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (isMe) {
                Text(text = "⭐", fontSize = 11.sp)
                Spacer(Modifier.size(3.dp))
            }
            Text(
                text = player.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp,
                color = fg,
            )
        }
        Text(
            text = "${player.score} pts",
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = fg.copy(alpha = 0.9f),
        )
        if (!player.connected) {
            Text(
                text = "sin conexión",
                fontSize = 10.sp,
                color = if (isTurn) DoodleColors.Brick else DoodleColors.Gold,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/**
 * Anillo de cuenta regresiva del turno. Pulsa en los últimos segundos y lleva
 * etiqueta de accesibilidad, porque un número suelto dentro de un círculo no
 * le dice nada a un lector de pantalla.
 */
@Composable
fun CountdownRing(
    remainingSec: Int,
    totalSec: Int,
    modifier: Modifier = Modifier,
) {
    val total = totalSec.coerceAtLeast(1)
    val frac = (remainingSec.coerceIn(0, total).toFloat() / total).coerceIn(0f, 1f)
    val urgent = remainingSec in 1..5

    val pulse = rememberInfiniteTransition(label = "countdown")
    val scale by pulse.animateFloat(
        initialValue = 1f,
        targetValue = if (urgent) 1.08f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(450),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )

    Box(
        modifier = modifier
            .size(52.dp)
            .alpha(if (urgent) scale else 1f)
            .clearAndSetSemantics {
                contentDescription = if (urgent) {
                    "Quedan $remainingSec segundos"
                } else {
                    "Tiempo restante: $remainingSec de $total segundos"
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            val stroke = 6.dp.toPx()
            drawArc(
                color = DoodleColors.Ink,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(stroke + 3.dp.toPx()),
            )
            drawArc(
                color = if (urgent) DoodleColors.Brick else DoodleColors.Wood,
                startAngle = -90f,
                sweepAngle = 360f * frac,
                useCenter = false,
                style = Stroke(stroke),
            )
        }
        Text(
            text = remainingSec.toString(),
            fontWeight = FontWeight.Black,
            fontSize = 18.sp,
            color = DoodleColors.Paper,
        )
    }
}

/** Puntos de errores: círculos estilo doodle con indicador y lectura accesible. */
@Composable
fun ErrorPips(errors: Int, maxErrors: Int, modifier: Modifier = Modifier) {
    val left = (maxErrors - errors).coerceAtLeast(0)
    Row(
        modifier = modifier.clearAndSetSemantics {
            contentDescription = "$errors de $maxErrors intentos fallidos, quedan $left"
        },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        repeat(maxErrors) { i ->
            val isError = i < errors
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(if (isError) DoodleColors.Brick else DoodleColors.Cream.copy(alpha = 0.3f))
                    .border(BorderStroke(1.8.dp, DoodleColors.Ink), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (isError) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(DoodleColors.Cream),
                    )
                }
            }
        }
    }
}

/** Título doodle grande con sombra dura, centrado dentro del ancho disponible. */
@Composable
fun DoodleTitle(text: String, modifier: Modifier = Modifier, fontSizeSp: Float = 44f) {
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            fontWeight = FontWeight.Black,
            fontSize = fontSizeSp.sp,
            color = DoodleColors.Ink,
            modifier = Modifier.offset(x = 3.dp, y = 4.dp),
            textAlign = TextAlign.Center,
        )
        Text(
            text = text,
            fontWeight = FontWeight.Black,
            fontSize = fontSizeSp.sp,
            color = DoodleColors.Cream,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Etiqueta de sección. Emite dos hermanos (texto + separador), por lo que solo
 * puede usarse dentro de un `Column`, nunca en un item de `LazyColumn`.
 */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = text.uppercase(),
            fontWeight = FontWeight.ExtraBold,
            fontSize = 13.sp,
            color = DoodleColors.Cream.copy(alpha = 0.85f),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
    }
}

/** Chip seleccionable redondeado, usado para categorías y pestañas. */
@Composable
fun DoodleChoiceChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (selected) DoodleColors.Wood else DoodleColors.Cream.copy(alpha = 0.18f))
            .border(
                BorderStroke(
                    2.5.dp,
                    if (selected) DoodleColors.Ink else DoodleColors.Cream.copy(alpha = 0.5f),
                ),
                shape,
            )
            .defaultMinSize(minHeight = MinTouchTarget)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .semantics {
                if (contentDescription != null) this.contentDescription = contentDescription
            }
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 14.sp,
            color = if (selected) DoodleColors.Ink else DoodleColors.Cream,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ---------------- Previews ----------------

private val previewPlayers = listOf(
    Player(id = "1", name = "Anfitrión", isHost = true, colorIndex = 0, score = 120),
    Player(id = "2", name = "María Jose", colorIndex = 1, score = 80, connected = false),
    Player(id = "3", name = "Rey", colorIndex = 2, score = 40, connected = true),
)

@Preview(showBackground = true, backgroundColor = 0xFF1B2A5E, widthDp = 360, heightDp = 640)
@Composable
private fun DoodleButtonPreview() {
    AhorcadoTheme {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DoodleButton("Crear sala", onClick = {}, modifier = Modifier.fillMaxWidth())
            DoodleButton("Unirse a sala", onClick = {}, color = DoodleColors.Cream, modifier = Modifier.fillMaxWidth())
            DoodleButton("Deshabilitado", onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth())
            DoodleButton("🎲", onClick = {}, contentDescription = "Palabra al azar")
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF1B2A5E, widthDp = 360, heightDp = 420)
@Composable
private fun WordBlanksLongPreview() {
    AhorcadoTheme {
        Column(Modifier.padding(16.dp)) {
            WordBlanks(pattern = "ELEFANTEANTIPODA")
            Spacer(Modifier.height(12.dp))
            WordBlanks(pattern = "PAPA NOEL")
            Spacer(Modifier.height(12.dp))
            WordBlanks(pattern = "C_S_ _O_")
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF1B2A5E, widthDp = 360, heightDp = 200)
@Composable
private fun PlayerChipPreview() {
    AhorcadoTheme {
        Column(Modifier.padding(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                previewPlayers.forEach { p ->
                    PlayerChip(player = p, isTurn = p.id == "1", isMe = p.id == "2")
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF1B2A5E, widthDp = 360, heightDp = 300)
@Composable
private fun KeyboardPreview() {
    AhorcadoTheme {
        val keys = HangmanEngine.keyStates(setOf('A', 'Q'), setOf('A'))
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            KeyboardRows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { ch ->
                        LetterTile(
                            letter = ch,
                            state = keys[ch] ?: HangmanEngine.KeyState.UNUSED,
                            onClick = null,
                            tileSize = 44.dp,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ErrorPips(errors = 3, maxErrors = 6)
                Spacer(Modifier.widthIn(min = 12.dp))
                CountdownRing(remainingSec = 4, totalSec = 20)
            }
        }
    }
}