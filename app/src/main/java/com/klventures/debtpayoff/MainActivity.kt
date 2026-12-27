package com.klventures.debtpayoff

import android.os.Bundle
import com.google.android.gms.ads.MobileAds
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        MobileAds.initialize(this) {}
        val state = AppState(getSharedPreferences("kl_debt_payoff", MODE_PRIVATE))
        setContent { KLTheme { App(state) } }
    }

    override fun onStart() {
        super.onStart()
        UpdateCheck.run(this)
    }
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF0F766E),
    onPrimary = Color.White,
    secondary = Color(0xFF475569),
    tertiary = Color(0xFFB45309),
)
private val DarkColors = darkColorScheme(
    primary = Color(0xFF5EEAD4),
    onPrimary = Color(0xFF042F2E),
    secondary = Color(0xFFCBD5E1),
    tertiary = Color(0xFFFBBF24),
)

@Composable
fun KLTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors, content = content)
}

@Composable
fun App(state: AppState) {
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = state.debts.firstOrNull { it.id == selectedId }
    if (selected == null) {
        HomeScreen(state, onOpen = { selectedId = it })
    } else {
        BackHandler { selectedId = null }
        DetailScreen(state, selected, onBack = { selectedId = null })
    }
}
