package com.aistudio.ahorcado.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.ahorcado.data.GameStats
import com.aistudio.ahorcado.data.MatchRecord
import com.aistudio.ahorcado.data.UserPreferences
import com.aistudio.ahorcado.domain.model.AchievementsList
import com.aistudio.ahorcado.ui.theme.AhorcadoTheme
import com.aistudio.ahorcado.ui.theme.DoodleColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class StatsTab(val label: String) {
    STATS("Estadísticas"),
    TROPHIES("Logros"),
    HISTORY("Historial"),
}

@Composable
fun StatsDialog(onDismiss: () -> Unit) {
    // rememberSaveable + releer al abrir: antes se leía una sola vez y el
    // tab activo se perdía al rotar.
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val tab = StatsTab.entries.getOrElse(selectedTab) { StatsTab.STATS }

    BackHandler(onBack = onDismiss)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DoodleColors.NavyDeep,
        shape = RoundedCornerShape(24.dp),
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                DoodleTitle(text = "TUS LOGROS", fontSizeSp = 26f)
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    StatsTab.entries.forEachIndexed { index, entry ->
                        TabChip(
                            text = entry.label,
                            selected = selectedTab == index,
                            modifier = Modifier.weight(1f),
                            onSelect = { selectedTab = index },
                        )
                    }
                }
            }
        },
        text = {
            // Alto flexible con tope: un 300.dp fijo se recortaba con la fuente
            // grande y en pantallas cortas.
            BoxWithConstraints(modifier = Modifier.heightIn(min = 180.dp, max = 420.dp)) {
                val contentHeight = (maxHeight - 8.dp).coerceAtLeast(120.dp)
                Box(modifier = Modifier.height(contentHeight)) {
                    when (tab) {
                        StatsTab.STATS -> StatsTabContent(UserPreferences.getGameStats())
                        StatsTab.TROPHIES -> AchievementsTabContent(UserPreferences.getUnlockedAchievementIds())
                        StatsTab.HISTORY -> HistoryTabContent(UserPreferences.getMatchHistory())
                    }
                }
            }
        },
        confirmButton = {
            DoodleButton(
                text = "Cerrar",
                onClick = onDismiss,
                color = DoodleColors.Cream,
                modifier = Modifier.fillMaxWidth(),
            )
        },
    )
}

@Composable
private fun TabChip(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onSelect: () -> Unit,
) {
    DoodleChoiceChip(
        text = text,
        selected = selected,
        onClick = onSelect,
        modifier = modifier,
        contentDescription = "Pestaña $text",
    )
}

@Composable
private fun StatsTabContent(stats: GameStats) {
    val winRate = if (stats.gamesPlayed > 0) stats.wins * 100 / stats.gamesPlayed else 0

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCard("Partidas jugadas", stats.gamesPlayed.toString(), Modifier.weight(1f))
            StatCard("Victorias", stats.wins.toString(), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCard("% de aciertos", "$winRate%", Modifier.weight(1f))
            // losses se registraba en cada partida y no se mostraba nunca.
            StatCard("Derrotas", stats.losses.toString(), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCard("Racha actual", stats.currentStreak.toString(), Modifier.weight(1f))
            StatCard("Mejor racha", stats.maxStreak.toString(), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCard("Puntos acumulados", stats.totalScore.toString(), Modifier.weight(1f))
        }
        if (stats.gamesPlayed == 0) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Aún no has jugado ninguna partida.",
                color = DoodleColors.Cream.copy(alpha = 0.7f),
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(DoodleColors.Cream)
            .border(BorderStroke(2.5.dp, DoodleColors.Ink), shape)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = DoodleColors.Ink.copy(alpha = 0.75f),
            textAlign = TextAlign.Center,
        )
        Text(
            text = value,
            fontSize = 20.sp,
            fontWeight = FontWeight.Black,
            color = DoodleColors.Ink,
        )
    }
}

@Composable
private fun AchievementsTabContent(unlockedIds: Set<String>) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(AchievementsList.ALL, key = { it.id }) { ach ->
            val unlocked = unlockedIds.contains(ach.id)
            val shape = RoundedCornerShape(14.dp)
            val bg = if (unlocked) DoodleColors.Cream else DoodleColors.Cream.copy(alpha = 0.12f)
            val borderColor = if (unlocked) DoodleColors.Ink else DoodleColors.Cream.copy(alpha = 0.3f)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(bg)
                    .border(BorderStroke(2.dp, borderColor), shape)
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = if (unlocked) ach.icon else "🔒",
                    fontSize = 24.sp,
                    modifier = Modifier.clearAndSetSemantics { },
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = ach.title,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        color = if (unlocked) DoodleColors.Ink else DoodleColors.Cream,
                    )
                    Text(
                        text = ach.description,
                        fontSize = 11.sp,
                        color = if (unlocked) DoodleColors.Ink.copy(alpha = 0.85f) else DoodleColors.Cream.copy(alpha = 0.6f),
                    )
                }
                if (unlocked) {
                    // Antes era Leaf sobre Cream (2.15:1, prácticamente invisible).
                    Text(
                        text = "✓",
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp,
                        color = DoodleColors.Ink,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(DoodleColors.Gold)
                            .padding(2.dp)
                            .clearAndSetSemantics { },
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryTabContent(history: List<MatchRecord>) {
    if (history.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Aún no has jugado ninguna partida.",
                color = DoodleColors.Cream.copy(alpha = 0.7f),
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
            )
        }
    } else {
        val dateFormat = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(history, key = { it.id }) { record ->
                val shape = RoundedCornerShape(12.dp)
                // El verde de victoria es demasiado claro para texto blanco
                // (2.8:1). Usamos navy encima, que sí contrasta.
                val bg = if (record.won) DoodleColors.Leaf else DoodleColors.Brick
                val fg = if (record.won) DoodleColors.Ink else DoodleColors.Paper

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(bg)
                        .border(BorderStroke(2.dp, DoodleColors.Ink), shape)
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = record.secretWord,
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp,
                            color = fg,
                        )
                        Text(
                            // mode ya es una etiqueta legible ("Juego local",
                            // "Sala (anfitrión)"), no el enum crudo.
                            text = "${dateFormat.format(Date(record.timestamp))} · ${record.mode}",
                            fontSize = 10.sp,
                            color = fg.copy(alpha = 0.85f),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (record.won) "+${record.scoreEarned} pts" else "Derrota",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        color = fg,
                    )
                }
            }
        }
    }
}

// ---------------- Previews ----------------

@Preview(showBackground = true, widthDp = 360, heightDp = 700)
@Composable
private fun StatsDialogPreview() {
    AhorcadoTheme {
        Box(Modifier.background(DoodleColors.Navy)) {
            StatsDialog(onDismiss = {})
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 700)
@Composable
private fun StatsTabPreview() {
    AhorcadoTheme {
        Box(
            Modifier
                .background(DoodleColors.NavyDeep)
                .padding(12.dp)
                .widthIn(max = 520.dp),
        ) {
            StatsTabContent(
                GameStats(
                    gamesPlayed = 24,
                    wins = 15,
                    losses = 9,
                    totalScore = 1820,
                    currentStreak = 3,
                    maxStreak = 7,
                ),
            )
        }
    }
}