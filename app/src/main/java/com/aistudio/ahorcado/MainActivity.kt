package com.aistudio.ahorcado

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.aistudio.ahorcado.data.GameRepository
import com.aistudio.ahorcado.data.UserPreferences
import com.aistudio.ahorcado.ui.theme.AhorcadoTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        UserPreferences.init(applicationContext)
        GameRepository.attachAppContext(this)

        // La app es siempre oscura (navy), así que forzamos barras del sistema
        // con iconos claros. Con el modo `auto` de enableEdgeToEdge los iconos
        // salían oscuros sobre el navy y la barra de navegación 3 botones
        // llevaba un scrim blanco que rompía el tema.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        setContent {
            AhorcadoTheme {
                GameApp()
            }
        }
    }
}