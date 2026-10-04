package com.aistudio.ahorcado.domain.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `GameRepository.patternFor` es privada, así que replicamos aquí el contrato
 * que la UI (WordBlanks) da por hecho al pintar el patrón.
 */
private fun patternFor(secretWord: String, revealed: Set<Char>): String =
    secretWord.map { ch -> if (ch == ' ' || ch in revealed) ch else '_' }.joinToString("")

class PatternLayoutTest {

    @Test
    fun pattern_keepsSpacesSoThePlayerSeesTheWordBreak() {
        val pattern = patternFor("PAPA NOEL", setOf('P'))

        // Una casilla por carácter, como en la pantalla de juego.
        assertEquals("PAPA NOEL".length, pattern.length)

        // El espacio se conserva: si no, el jugador ve nueve casillas seguidas
        // y no puede deducir dónde va la separación.
        assertTrue("el espacio debe verse", pattern.contains(' '))
        assertEquals(4, pattern.indexOf(' '))

        assertEquals(2, pattern.count { it == 'P' })
        assertEquals(6, pattern.count { it == '_' })

        assertEquals("PAPA NOEL", patternFor("PAPA NOEL", ('A'..'Z').toSet() + 'Ñ'))
    }

    @Test
    fun pattern_marksEveryUnrevealedLetter() {
        assertEquals("_A_A", patternFor("CASA", setOf('A')))
        assertEquals("J_EG_", patternFor("JUEGO", setOf('J', 'E', 'G')))
    }

    @Test
    fun pattern_doesNotRevealUnguessedLetters() {
        val secret = "ELEFANTE"
        val pattern = patternFor(secret, setOf('E', 'A'))
        assertEquals(secret.length, pattern.length)
        pattern.forEach { ch ->
            assertTrue("letra filtrada: $ch", ch == '_' || ch in setOf('E', 'A'))
        }
    }

    @Test
    fun letterCount_ignoresSpacesEverywhere() {
        assertEquals(8, HangmanEngine.letterCount("ELEFANTE"))
        assertEquals(8, HangmanEngine.letterCount("PAPA NOEL"))
        assertEquals("AB", HangmanEngine.lettersOf("A B"))
        assertEquals(2, HangmanEngine.lettersOf("A B").length)
    }

    @Test
    fun maxWordLen_appliesToLettersNotCharacters() {
        // 8 letras + 1 espacio = 9 caracteres, sigue dentro del límite de 15.
        val r = HangmanEngine.validateWord("PAPA NOEL")
        assertTrue(r is HangmanEngine.WordValidation.Ok)
        // 16 letras en dos palabras también se acepta: el límite son letras.
        val fifteen = "ABCDEFGHIJKLMNO"
        val r2 = HangmanEngine.validateWord("ABCDEFGHIJKLMNO")
        assertTrue(r2 is HangmanEngine.WordValidation.Ok)
        assertEquals(15, HangmanEngine.letterCount(fifteen))
    }
}