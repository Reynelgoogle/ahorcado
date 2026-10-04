package com.aistudio.ahorcado.data

import android.content.Context
import android.content.SharedPreferences
import com.aistudio.ahorcado.domain.model.AchievementsList
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

data class GameStats(
    val gamesPlayed: Int = 0,
    val wins: Int = 0,
    val losses: Int = 0,
    val totalScore: Int = 0,
    val currentStreak: Int = 0,
    val maxStreak: Int = 0,
)

data class MatchRecord(
    val id: String,
    val timestamp: Long,
    val mode: String,
    val secretWord: String,
    val won: Boolean,
    val scoreEarned: Int,
    val errorsCount: Int,
)

object UserPreferences {

    private const val PREF_NAME = "ahorcado_user_prefs"
    private const val KEY_NAME = "player_name"
    private const val KEY_GAMES_PLAYED = "games_played"
    private const val KEY_WINS = "wins"
    private const val KEY_LOSSES = "losses"
    private const val KEY_TOTAL_SCORE = "total_score"
    private const val KEY_CURRENT_STREAK = "current_streak"
    private const val KEY_MAX_STREAK = "max_streak"
    private const val KEY_UNLOCKED_ACHIEVEMENTS = "unlocked_achievements"
    private const val KEY_MATCH_HISTORY = "match_history_json"

    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs == null) {
            prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        }
    }

    fun savePlayerName(name: String) {
        prefs?.edit()?.putString(KEY_NAME, name.trim())?.apply()
    }

    fun getPlayerName(): String {
        return prefs?.getString(KEY_NAME, "") ?: ""
    }

    fun getGameStats(): GameStats {
        val p = prefs ?: return GameStats()
        return GameStats(
            gamesPlayed = p.getInt(KEY_GAMES_PLAYED, 0),
            wins = p.getInt(KEY_WINS, 0),
            losses = p.getInt(KEY_LOSSES, 0),
            totalScore = p.getInt(KEY_TOTAL_SCORE, 0),
            currentStreak = p.getInt(KEY_CURRENT_STREAK, 0),
            maxStreak = p.getInt(KEY_MAX_STREAK, 0),
        )
    }

    fun getUnlockedAchievementIds(): Set<String> {
        return prefs?.getStringSet(KEY_UNLOCKED_ACHIEVEMENTS, emptySet()) ?: emptySet()
    }

    /**
     * Registra el resultado de una partida, actualiza estadísticas y retorna
     * la lista de nombres de trofeos que se acaban de desbloquear en esta partida.
     */
    fun recordMatch(
        won: Boolean,
        scoreEarned: Int,
        errorsCount: Int,
        secretWord: String,
        mode: String,
    ): List<String> {
        val p = prefs ?: return emptyList()

        val gamesPlayed = p.getInt(KEY_GAMES_PLAYED, 0) + 1
        var wins = p.getInt(KEY_WINS, 0)
        var losses = p.getInt(KEY_LOSSES, 0)
        val totalScore = (p.getInt(KEY_TOTAL_SCORE, 0) + scoreEarned).coerceAtLeast(0)
        var currentStreak = p.getInt(KEY_CURRENT_STREAK, 0)
        var maxStreak = p.getInt(KEY_MAX_STREAK, 0)

        if (won) {
            wins++
            currentStreak++
            if (currentStreak > maxStreak) {
                maxStreak = currentStreak
            }
        } else {
            losses++
            currentStreak = 0
        }

        p.edit()
            .putInt(KEY_GAMES_PLAYED, gamesPlayed)
            .putInt(KEY_WINS, wins)
            .putInt(KEY_LOSSES, losses)
            .putInt(KEY_TOTAL_SCORE, totalScore)
            .putInt(KEY_CURRENT_STREAK, currentStreak)
            .putInt(KEY_MAX_STREAK, maxStreak)
            .apply()

        // Guardar la partida en el historial (máximo 20 partidas)
        saveMatchToHistory(
            MatchRecord(
                id = UUID.randomUUID().toString(),
                timestamp = System.currentTimeMillis(),
                mode = mode,
                secretWord = secretWord,
                won = won,
                scoreEarned = scoreEarned,
                errorsCount = errorsCount,
            )
        )

        // Evaluar logros
        return evaluateAchievements(
            gamesPlayed = gamesPlayed,
            wins = wins,
            won = won,
            currentStreak = currentStreak,
            totalScore = totalScore,
            errorsCount = errorsCount,
        )
    }

    private fun evaluateAchievements(
        gamesPlayed: Int,
        wins: Int,
        won: Boolean,
        currentStreak: Int,
        totalScore: Int,
        errorsCount: Int,
    ): List<String> {
        val p = prefs ?: return emptyList()
        val currentUnlocked = p.getStringSet(KEY_UNLOCKED_ACHIEVEMENTS, emptySet())?.toMutableSet() ?: mutableSetOf()
        val newlyUnlocked = mutableListOf<String>()

        fun tryUnlock(id: String) {
            if (id !in currentUnlocked) {
                currentUnlocked.add(id)
                AchievementsList.findById(id)?.let {
                    newlyUnlocked.add(it.title)
                }
            }
        }

        if (gamesPlayed >= 1) tryUnlock("first_game")
        if (wins >= 1) tryUnlock("first_win")
        if (won && errorsCount == 0) tryUnlock("perfect_win")
        if (currentStreak >= 3) tryUnlock("streak_3")
        if (totalScore >= 500) tryUnlock("score_500")
        if (wins >= 10) tryUnlock("wins_10")

        if (newlyUnlocked.isNotEmpty()) {
            p.edit().putStringSet(KEY_UNLOCKED_ACHIEVEMENTS, currentUnlocked).apply()
        }

        return newlyUnlocked
    }

    private fun saveMatchToHistory(record: MatchRecord) {
        val p = prefs ?: return
        val currentHistory = getMatchHistory().toMutableList()
        currentHistory.add(0, record)
        val trimmed = currentHistory.take(20)

        val array = JSONArray()
        trimmed.forEach { r ->
            val obj = JSONObject().apply {
                put("id", r.id)
                put("timestamp", r.timestamp)
                put("mode", r.mode)
                put("secretWord", r.secretWord)
                put("won", r.won)
                put("scoreEarned", r.scoreEarned)
                put("errorsCount", r.errorsCount)
            }
            array.put(obj)
        }

        p.edit().putString(KEY_MATCH_HISTORY, array.toString()).apply()
    }

    fun getMatchHistory(): List<MatchRecord> {
        val p = prefs ?: return emptyList()
        val jsonStr = p.getString(KEY_MATCH_HISTORY, null) ?: return emptyList()
        val list = mutableListOf<MatchRecord>()

        try {
            val array = JSONArray(jsonStr)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(
                    MatchRecord(
                        id = obj.optString("id", ""),
                        timestamp = obj.optLong("timestamp", 0L),
                        mode = obj.optString("mode", "OFFLINE"),
                        secretWord = obj.optString("secretWord", ""),
                        won = obj.optBoolean("won", false),
                        scoreEarned = obj.optInt("scoreEarned", 0),
                        errorsCount = obj.optInt("errorsCount", 0),
                    )
                )
            }
        } catch (_: Exception) {
        }

        return list
    }
}
