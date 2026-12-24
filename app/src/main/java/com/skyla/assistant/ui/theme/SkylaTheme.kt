package com.skyla.assistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.skyla.assistant.R

class Palette(val id: String, val label: String, val electric: Color, val dim: Color, val ice: Color, val copper: Color, val copperHi: Color, val bg: Color, val bgDeep: Color, val panel: Color, val panelHi: Color, val turn: Float)

object Palettes {
    val all = listOf(
        Palette("arc", "Arc blue", Color(0xFF3FA9FF), Color(0xFF1F5F9E), Color(0xFFA6E3FF), Color(0xFFC8553A), Color(0xFFE47B52), Color(0xFF03070F), Color(0xFF010309), Color(0xFF0A1626), Color(0xFF11233A), 0f),
        Palette("emerald", "Sabz", Color(0xFF22C58B), Color(0xFF0F6B4C), Color(0xFFA7F3D0), Color(0xFFD9A441), Color(0xFFF0C36A), Color(0xFF020C08), Color(0xFF010604), Color(0xFF082018), Color(0xFF103226), -50f),
        Palette("violet", "Jamni", Color(0xFFA78BFA), Color(0xFF5B45A8), Color(0xFFDDD6FE), Color(0xFFE879A6), Color(0xFFF5A3C4), Color(0xFF08050F), Color(0xFF040209), Color(0xFF171026), Color(0xFF241A3A), 48f),
        Palette("rose", "Gulabi", Color(0xFFFB7AA8), Color(0xFF9D3A60), Color(0xFFFFD3E2), Color(0xFFF2A65A), Color(0xFFF9C48B), Color(0xFF0F0408), Color(0xFF080204), Color(0xFF26101A), Color(0xFF3A1A28), 125f),
        Palette("gold", "Sunehri", Color(0xFFF2B33D), Color(0xFF8F6518), Color(0xFFFFE7B0), Color(0xFF4FB3BF), Color(0xFF7CD0DA), Color(0xFF0D0902), Color(0xFF060401), Color(0xFF221A0A), Color(0xFF352812), -165f)
    )
    var now by mutableStateOf(all[0])
        private set

    fun choose(id: String) {
        now = all.firstOrNull { it.id == id } ?: all[0]
    }
}

object Sky {
    private val p get() = Palettes.now
    val Bg get() = p.bg
    val BgDeep get() = p.bgDeep
    val Panel get() = p.panel
    val PanelHi get() = p.panelHi
    val Electric get() = p.electric
    val ElectricDim get() = p.dim
    val Ice get() = p.ice
    val Copper get() = p.copper
    val CopperHi get() = p.copperHi
    val Gold = Color(0xFFD9A441)
    val Steel = Color(0xFF9AA8B8)
    val Violet get() = Electric
    val VioletDim get() = ElectricDim
    val Cyan get() = Ice
    val Pink get() = Copper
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
