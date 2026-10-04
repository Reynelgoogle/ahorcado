package com.aistudio.ahorcado.domain.model

data class Achievement(
    val id: String,
    val title: String,
    val description: String,
    val icon: String,
)

object AchievementsList {
    val ALL = listOf(
        Achievement(
            id = "first_game",
            title = "Primer Paso",
            description = "Completa tu primera partida de Ahorcado.",
            icon = "🎲",
        ),
        Achievement(
            id = "first_win",
            title = "Adivino",
            description = "Gana tu primera partida.",
            icon = "🎯",
        ),
        Achievement(
            id = "perfect_win",
            title = "Cerebro de Acero",
            description = "Gana una partida sin cometer ningún error.",
            icon = "🧠",
        ),
        Achievement(
            id = "streak_3",
            title = "En Racha",
            description = "Consigue 3 victorias consecutivas.",
            icon = "🔥",
        ),
        Achievement(
            id = "score_500",
            title = "Puntos de Oro",
            description = "Acumula 500 puntos totales.",
            icon = "🌟",
        ),
        Achievement(
            id = "wins_10",
            title = "Maestro del Ahorcado",
            description = "Consigue 10 victorias en total.",
            icon = "👑",
        ),
    )

    fun findById(id: String): Achievement? = ALL.find { it.id == id }
}
