package com.skyla.assistant.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skyla.assistant.actions.ContactFinder
import com.skyla.assistant.brain.NameBook
import com.skyla.assistant.core.SkylaState
import com.skyla.assistant.service.SkylaService
import com.skyla.assistant.ui.theme.Sky
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun NameTrainer() {
    val ctx = LocalContext.current
    var query by remember { mutableStateOf("") }
    var names by remember { mutableStateOf<List<String>>(emptyList()) }
    var refresh by remember { mutableIntStateOf(0) }
    val status by SkylaState.status.collectAsState()
    LaunchedEffect(Unit) { names = withContext(Dispatchers.IO) { ContactFinder.names(ctx) } }
    val known = remember(refresh, status.reply) { NameBook.known }

    Text("Pick someone and say \"call\" and their name three times. I also learn whenever you say yes after I ask \"Call them?\"", fontFamily = Sky.Rajdhani, fontSize = 14.sp, color = Sky.TextDim)
    Spacer(Modifier.height(6.dp))
    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Find a contact") }, colors = skyFieldColors())
    if (names.isEmpty()) Text("I need contacts permission to list names.", fontFamily = Sky.Rajdhani, fontSize = 14.sp, color = Sky.TextDim)
    val shown = if (query.isBlank()) emptyList() else names.filter { it.contains(query.trim(), true) }.take(6)
    for (n in shown) NameRow(n, "Teach") {
        query = ""
        SkylaService.send(ctx, SkylaService.ACTION_TEACH, n)
    }
    if (status.reply.isNotBlank() && query.isBlank()) Text(status.reply, Modifier.padding(top = 8.dp), fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Sky.Cyan)
    if (known.isNotEmpty()) {
        Column(Modifier.padding(top = 10.dp)) {
            Text("Learned", fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Sky.Text)
            for (n in known.keys.sorted().take(40)) NameRow(n.substringAfter(":"), "Forget") {
                NameBook.forget(n)
                refresh++
            }
        }
    }
}

@Composable
private fun NameRow(name: String, action: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClickLabel = action) { onClick() }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f), fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Sky.Text)
        Text(action.uppercase(), fontFamily = Sky.Orbitron, fontSize = 10.sp, color = Sky.Cyan)
    }
}
