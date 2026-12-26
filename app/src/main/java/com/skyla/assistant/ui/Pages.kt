package com.skyla.assistant.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skyla.assistant.ui.components.HudBackground
import com.skyla.assistant.ui.theme.Sky

@Composable
fun SkyPage(title: String, onBack: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Sky.Bg)) {
        HudBackground(Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), fontFamily = Sky.Orbitron, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Sky.Cyan)
                if (onBack != null) Text("WAPAS", Modifier.clip(RoundedCornerShape(12.dp)).clickable { onBack() }.padding(10.dp), fontFamily = Sky.Orbitron, fontSize = 11.sp, color = Sky.Cyan)
            }
            content()
        }
    }
}

@Composable
fun Note(text: String, strong: Boolean = false) = Text(text, fontFamily = Sky.Rajdhani, fontWeight = if (strong) FontWeight.Bold else FontWeight.Medium, fontSize = if (strong) 18.sp else 16.sp, lineHeight = 22.sp, color = if (strong) Sky.Text else Sky.TextDim)

@Composable
fun BigButton(text: String, modifier: Modifier = Modifier, color: Color = Sky.PanelHi, sub: String = "", onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 72.dp).clip(RoundedCornerShape(22.dp)).background(color).border(1.dp, Sky.Cyan.copy(alpha = 0.25f), RoundedCornerShape(22.dp)).clickable { onClick() }.padding(horizontal = 14.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text, fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Color.White, textAlign = TextAlign.Center)
            if (sub.isNotBlank()) Text(sub, fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 17.sp, color = Color.White.copy(alpha = 0.75f), textAlign = TextAlign.Center)
        }
    }
}
