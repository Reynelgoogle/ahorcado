package com.aistudio.ahorcado.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.ahorcado.data.GameRepository
import com.aistudio.ahorcado.data.WordBank
import com.aistudio.ahorcado.domain.logic.HangmanEngine
import com.aistudio.ahorcado.domain.model.NetMode
import com.aistudio.ahorcado.ui.components.DoodleButton
import com.aistudio.ahorcado.ui.components.DoodleCard
import com.aistudio.ahorcado.ui.components.DoodleChoiceChip
import com.aistudio.ahorcado.ui.components.DoodleTextField
import com.aistudio.ahorcado.ui.components.DoodleTitle
import com.aistudio.ahorcado.ui.components.SectionLabel
import com.aistudio.ahorcado.ui.theme.AhorcadoTheme
import com.aistudio.ahorcado.ui.theme.DoodleColors

private const val MAX_HINT_LEN = 120

/**
 * El creador (anfitrión o jugador 1 en modo local) elige la palabra secreta.
 * Nadie más ve esta pantalla.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WordScreen() {
    BackHandler { GameRepository.leaveToMenu() }
    val mode by GameRepository.modeFlow.collectAsState()
    val me by GameRepository.localPlayer.collectAsState()
    val keyboard = LocalSoftwareKeyboardController.current

    // rememberSaveable: rotar ya no borra la palabra a medio escribir.
    var word by rememberSaveable { mutableStateOf("") }
    var hint by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("General") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    val letters = HangmanEngine.letterCount(word)

    fun submit() {
        keyboard?.hide()
        when (val r = GameRepository.pickWord(word, category, hint)) {
            is HangmanEngine.WordValidation.Ok -> Unit // el repo navega
            is HangmanEngine.WordValidation.Err -> error = r.reason
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DoodleColors.Navy)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        DoodleTitle(text = "PALABRA", fontSizeSp = 36f)
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (mode == NetMode.OFFLINE) {
                "¡Que nadie mire! Escribe la palabra secreta."
            } else {
                "${me.name}, elige la palabra.\nLos demás verán solo las casillas."
            },
            color = DoodleColors.Cream.copy(alpha = 0.85f),
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))

        DoodleCard(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth(),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                SectionLabel("Categoría")
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CategoryChip("General", "🎲", category == "General") { category = "General" }
                    WordBank.categories.forEach { c ->
                        CategoryChip(c.name, c.icon, category == c.name) { category = c.name }
                    }
                }
                Spacer(Modifier.height(20.dp))

                SectionLabel("Palabra secreta")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    DoodleTextField(
                        value = word,
                        onValueChange = {
                            word = sanitizeWord(it)
                            error = null
                        },
                        placeholder = "Ej. MARIPOSA",
                        label = "PALABRA",
                        maxLength = HangmanEngine.MAX_WORD_LEN,
                        isError = error != null,
                        imeAction = ImeAction.Next,
                        onImeAction = {},
                        modifier = Modifier.weight(1f),
                    )
                    // Alinea el botón 🎲 con el campo: el campo tiene una etiqueta encima.
                    Box(modifier = Modifier.padding(top = 21.dp)) {
                        DoodleButton(
                            text = "🎲",
                            onClick = {
                                val pick = WordBank.random()
                                word = pick.word
                                hint = pick.hint
                                category = pick.category
                                error = null
                            },
                            contentDescription = "Elegir una palabra al azar con su pista",
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Entre ${HangmanEngine.MIN_WORD_LEN} y ${HangmanEngine.MAX_WORD_LEN} letras. " +
                        "Se quitan las tildes y se admite un espacio entre palabras.",
                    color = DoodleColors.Cream.copy(alpha = 0.65f),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(16.dp))

                SectionLabel("Pista (opcional)")
                DoodleTextField(
                    value = hint,
                    onValueChange = { hint = it.take(MAX_HINT_LEN) },
                    placeholder = "Ej. Vuela de noche",
                    maxLength = MAX_HINT_LEN,
                    imeAction = ImeAction.Done,
                    onImeAction = { submit() },
                    modifier = Modifier.fillMaxWidth(),
                )

                error?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = it,
                        color = DoodleColors.Gold,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                    )
                }

                Spacer(Modifier.height(20.dp))
                DoodleButton(
                    text = "¡A jugar!",
                    onClick = { submit() },
                    enabled = letters >= HangmanEngine.MIN_WORD_LEN,
                    contentDescription = "Empezar la ronda con esta palabra",
                    modifier = Modifier.fillMaxWidth(),
                )
                if (letters in 1 until HangmanEngine.MIN_WORD_LEN) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Faltan ${HangmanEngine.MIN_WORD_LEN - letters} letras",
                        color = DoodleColors.Cream.copy(alpha = 0.7f),
                        fontSize = 13.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryChip(
    name: String,
    icon: String,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    DoodleChoiceChip(
        text = "$icon $name",
        selected = selected,
        onClick = onSelect,
        contentDescription = "Categoría $name",
    )
}

// ---------------- Previews ----------------

@Preview(showBackground = true, backgroundColor = 0xFF1B2A5E, widthDp = 360, heightDp = 800)
@Composable
private fun WordScreenPreview() {
    AhorcadoTheme {
        WordScreen()
    }
}