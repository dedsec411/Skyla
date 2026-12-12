package com.skyla.assistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.skyla.assistant.R

object Sky {
    val Bg = Color(0xFF03070F)
    val BgDeep = Color(0xFF010309)
    val Panel = Color(0xFF0A1626)
    val PanelHi = Color(0xFF11233A)
    val Electric = Color(0xFF3FA9FF)
    val ElectricDim = Color(0xFF1F5F9E)
    val Ice = Color(0xFFA6E3FF)
    val Copper = Color(0xFFC8553A)
    val CopperHi = Color(0xFFE47B52)
    val Gold = Color(0xFFD9A441)
    val Steel = Color(0xFF9AA8B8)
    val Violet = Electric
    val VioletDim = ElectricDim
    val Cyan = Ice
    val Pink = Copper
    val Text = Color(0xFFE6F3FF)
    val TextDim = Color(0xFF8FA6BF)
    val Good = Color(0xFF4ADE80)
    val Warn = Color(0xFFFBBF24)

    val Orbitron = FontFamily(
        Font(R.font.orbitron_regular, FontWeight.Normal),
        Font(R.font.orbitron_bold, FontWeight.Bold),
        Font(R.font.orbitron_black, FontWeight.Black)
    )
    val Rajdhani = FontFamily(
        Font(R.font.rajdhani_medium, FontWeight.Medium),
        Font(R.font.rajdhani_semibold, FontWeight.SemiBold),
        Font(R.font.rajdhani_bold, FontWeight.Bold)
    )
}

@Composable
fun SkylaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Sky.Violet,
            secondary = Sky.Cyan,
            tertiary = Sky.Pink,
            background = Sky.Bg,
            surface = Sky.Panel,
            onPrimary = Color.White,
            onBackground = Sky.Text,
            onSurface = Sky.Text
        ),
        content = content
    )
}
