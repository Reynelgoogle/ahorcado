package com.aistudio.ahorcado

import com.aistudio.ahorcado.domain.model.AchievementsList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class UserPreferencesTest {

    @Test
    fun testAchievementsListContainsRequiredAchievements() {
        val all = AchievementsList.ALL
        assertEquals(6, all.size)

        val firstGame = AchievementsList.findById("first_game")
        assertNotNull(firstGame)
        assertEquals("Primer Paso", firstGame?.title)

        val perfectWin = AchievementsList.findById("perfect_win")
        assertNotNull(perfectWin)
        assertEquals("Cerebro de Acero", perfectWin?.title)
    }
}
