package com.skyla.assistant.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skyla.assistant.brain.Madad
import com.skyla.assistant.brain.Medicines
import com.skyla.assistant.brain.PowerCuts
import com.skyla.assistant.core.Mode
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.core.SkylaState
import com.skyla.assistant.service.SkylaService
import com.skyla.assistant.ui.theme.Sky
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val EasyBg = Color(0xFF0B1220)
private val EasyCard = Color(0xFF1B2740)

@Composable
private fun rememberFace(p: Madad.Person): ImageBitmap? {
    val ctx = LocalContext.current
    return produceState<ImageBitmap?>(null, p) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(p.number))
                val photo = ctx.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.PHOTO_URI), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
                photo?.let { ctx.contentResolver.openInputStream(Uri.parse(it))?.use { s -> android.graphics.BitmapFactory.decodeStream(s) }?.asImageBitmap() }
            }.getOrNull()
        }
    }.value
}

private fun dial(ctx: Context, p: Madad.Person) {
    val call = Intent(Intent.ACTION_CALL, Uri.parse("tel:" + Uri.encode(p.number)))
    if (runCatching { ctx.startActivity(call) }.isFailure) runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(p.number)))) }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun EasyScreen(onLeave: () -> Unit) {
    val ctx = LocalContext.current
    val status by SkylaState.status.collectAsState()
    var chosen by remember { mutableStateOf<Madad.Person?>(null) }
    val now = remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now.longValue = System.currentTimeMillis()
            kotlinx.coroutines.delay(5000)
        }
    }
    val due = remember(now.longValue / 5000) { Medicines.due(Calendar.getInstance()) }
    val people = Madad.people
    Box(Modifier.fillMaxSize().background(EasyBg)) {
        Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.fillMaxWidth().combinedClickable(onClick = {}, onLongClick = onLeave, onLongClickLabel = "Leave this mode"), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(SimpleDateFormat("h:mm a", Locale.US).format(Date(now.longValue)), fontWeight = FontWeight.Bold, fontSize = 52.sp, color = Color.White)
                Text(SimpleDateFormat("EEEE, d MMMM", Locale.US).format(Date(now.longValue)), fontSize = 22.sp, color = Color(0xFFCBD5E1))
            }
            if (due.isNotEmpty()) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color(0xFF7C4A03)).clickable { SkylaService.send(ctx, SkylaService.ACTION_TEXT, "dawai le li") }.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Dawai: " + due.joinToString(", ") { it.med.name }, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Color.White)
                    Text(PowerCuts.clock(due.first().minute), fontSize = 20.sp, color = Color.White)
                }
                Text("LE LI ✓", fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Color.White)
            }
            if (people.isEmpty()) EasyTile("Apne logon ko add karein", EasyCard, Modifier.fillMaxWidth()) { ctx.startActivity(Intent(ctx, SettingsActivity::class.java)) }
            for (row in people.chunked(2)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                for (p in row) Column(Modifier.weight(1f).clip(RoundedCornerShape(28.dp)).background(EasyCard).clickable(onClickLabel = "Call ${p.name}") { chosen = p }.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Face(p, 104)
                    Text(p.name, Modifier.padding(top = 8.dp), fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (row.size == 1) Box(Modifier.weight(1f))
            }
            EasyTile(
                when (status.mode) {
                    Mode.LISTENING -> status.heard.ifBlank { "Sun rahi hoon…" }
                    Mode.THINKING -> "Ek second…"
                    Mode.SPEAKING -> status.reply
                    else -> "Skyla se baat karein"
                }, Color(0xFF1D4ED8), Modifier.fillMaxWidth()
            ) { SkylaService.send(ctx, SkylaService.ACTION_LISTEN) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                EasyTile("Message sunao", EasyCard, Modifier.weight(1f)) { SkylaService.send(ctx, SkylaService.ACTION_TEXT, "read my whatsapp") }
                EasyTile("Torch", EasyCard, Modifier.weight(1f)) { SkylaService.send(ctx, SkylaService.ACTION_TEXT, "toggle flashlight") }
            }
            EasyTile("MADAD", Color(0xFFB91C1C), Modifier.fillMaxWidth()) { ctx.startActivity(Intent(ctx, MadadActivity::class.java)) }
            Text("Normal screen ke liye waqt ko dabaye rakhein.", Modifier.fillMaxWidth(), fontSize = 16.sp, color = Color(0xFF94A3B8), textAlign = TextAlign.Center)
        }
        chosen?.let { p ->
            Column(Modifier.fillMaxSize().background(Color(0xF20B1220)).clickable { chosen = null }.systemBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically)) {
                Face(p, 190)
                Text(p.name, fontWeight = FontWeight.Bold, fontSize = 38.sp, color = Color.White)
                EasyTile("CALL", Color(0xFF15803D), Modifier.fillMaxWidth()) {
                    chosen = null
                    dial(ctx, p)
                }
                EasyTile("Wapas", EasyCard, Modifier.fillMaxWidth()) { chosen = null }
            }
        }
    }
}

@Composable
private fun Face(p: Madad.Person, size: Int) {
    val face = rememberFace(p)
    Box(Modifier.size(size.dp).clip(CircleShape).background(Color(0xFF334155)), contentAlignment = Alignment.Center) {
        if (face != null) Image(face, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(p.name.take(1).uppercase(), fontWeight = FontWeight.Bold, fontSize = (size / 2).sp, color = Color.White)
    }
}

@Composable
private fun EasyTile(text: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.heightIn(min = 92.dp).clip(RoundedCornerShape(26.dp)).background(color).clickable { onClick() }.padding(14.dp), contentAlignment = Alignment.Center) {
        Text(text, fontWeight = FontWeight.Bold, fontSize = 25.sp, lineHeight = 31.sp, color = Color.White, textAlign = TextAlign.Center, maxLines = 4, overflow = TextOverflow.Ellipsis)
    }
}
