package com.skyla.assistant.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skyla.assistant.brain.Party
import com.skyla.assistant.brain.UrduSay
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.ui.theme.Sky
import com.skyla.assistant.ui.theme.SkylaTheme
import com.skyla.assistant.voice.SkylaVoice
import com.skyla.assistant.voice.UrduVoice

class PartyActivity : ComponentActivity() {
    private val game = mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        UrduVoice.start(this)
        if (Party.quiz.isEmpty()) runCatching { Party.load(assets.open("party.txt").bufferedReader().readText()) }
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        game.value = intent?.getStringExtra("op").orEmpty()
        setContent { SkylaTheme { PartyScreen(game.value) { game.value = it } } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        game.value = intent.getStringExtra("op").orEmpty()
    }

    override fun onStop() {
        SkylaVoice.stop()
        super.onStop()
    }
}

private val Teal = Color(0xFF0F766E)
private val Berry = Color(0xFF9D174D)
private val Amber = Color(0xFF92400E)
private val Indigo = Color(0xFF3730A3)

private fun say(ctx: Context, roman: String) = SkylaVoice.speakUrdu(ctx, UrduSay.script(roman))

@Composable
fun PartyScreen(game: String, choose: (String) -> Unit) {
    var names by remember { mutableStateOf(Prefs.partyNames) }
    val players = names.split(",", "\n").map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(12)
    BackHandler(game.isNotEmpty()) { choose("") }
    when (game) {
        "truth" -> TruthGame(players.ifEmpty { listOf("Pehla khilari", "Doosra khilari") }) { choose("") }
        "quiz" -> QuizGame { choose("") }
        "bait" -> BaitGame { choose("") }
        "roast" -> RoastGame(players.ifEmpty { listOf("Dost") }) { choose("") }
        else -> SkyPage("PARTY MODE") {
            Note("Sab ke naam likhein, phir game chunein. Main bolti rahoongi, aap khelte rahein.", true)
            OutlinedTextField(names, {
                names = it.take(200)
                Prefs.partyNames = names
            }, Modifier.fillMaxWidth(), label = { Text("Naam, comma ke saath") }, maxLines = 3, colors = skyFieldColors())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BigButton("Sach ya Himmat", Modifier.weight(1f).heightIn(min = 132.dp), Teal, "Sawal ka jawab do, ya kaam karo") { choose("truth") }
                BigButton("Team Quiz", Modifier.weight(1f).heightIn(min = 132.dp), Indigo, "Do teamein, pehle jawab wala jeete") { choose("quiz") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BigButton("Bait Bazi", Modifier.weight(1f).heightIn(min = 132.dp), Berry, "Harf mera, sher aap ka") { choose("bait") }
                BigButton("Roast Battle", Modifier.weight(1f).heightIn(min = 132.dp), Amber, "Halki phulki be-izzati") { choose("roast") }
            }
        }
    }
}

@Composable
private fun Board(text: String, color: Color, size: Int = 28) {
    Box(Modifier.fillMaxWidth().heightIn(min = 210.dp).clip(RoundedCornerShape(28.dp)).background(color).border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(28.dp)).padding(24.dp), contentAlignment = Alignment.Center) {
        Text(text, fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = size.sp, lineHeight = (size * 1.24f).sp, color = Color.White, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Who(name: String, sub: String) = Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
    Text(sub, fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Sky.TextDim)
    Text(name, fontFamily = Sky.Orbitron, fontWeight = FontWeight.Black, fontSize = 32.sp, lineHeight = 38.sp, color = Sky.Text, textAlign = TextAlign.Center)
}

@Composable
private fun TruthGame(players: List<String>, back: () -> Unit) {
    val ctx = LocalContext.current
    val truths = remember { Party.Deck(Party.truths) }
    val dares = remember { Party.Deck(Party.dares) }
    var turn by remember { mutableIntStateOf(0) }
    var line by remember { mutableStateOf("") }
    var truth by remember { mutableStateOf(true) }
    val who = players[turn % players.size]
    LaunchedEffect(turn) { say(ctx, "$who, sach ya himmat?") }
    SkyPage("SACH YA HIMMAT", back) {
        Who(who, "Baari hai")
        if (line.isEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BigButton("SACH", Modifier.weight(1f).heightIn(min = 170.dp), Teal) {
                    truth = true
                    line = truths.next().orEmpty()
                    say(ctx, line)
                }
                BigButton("HIMMAT", Modifier.weight(1f).heightIn(min = 170.dp), Berry) {
                    truth = false
                    line = dares.next().orEmpty()
                    say(ctx, line)
                }
            }
        } else {
            Board(line, if (truth) Teal else Berry)
            BigButton("Ho gaya, agla", Modifier.fillMaxWidth(), Indigo) {
                line = ""
                turn++
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BigButton("Dobara sunao", Modifier.weight(1f)) { say(ctx, line) }
                BigButton("Badal do", Modifier.weight(1f)) {
                    line = (if (truth) truths else dares).next().orEmpty()
                    say(ctx, line)
                }
            }
        }
    }
}

@Composable
private fun Score(a: Int, b: Int, active: Int = -1) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    for ((i, s) in listOf(a, b).withIndex()) Column(
        Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(if (active == i) Indigo else Sky.Panel).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Team ${i + 1}", fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Sky.Text)
        Text("$s", fontFamily = Sky.Orbitron, fontWeight = FontWeight.Black, fontSize = 40.sp, color = Sky.Cyan)
    }
}

@Composable
private fun QuizGame(back: () -> Unit) {
    val ctx = LocalContext.current
    val deck = remember { Party.Deck(Party.quiz) }
    var ask by remember { mutableStateOf(deck.next()) }
    var shown by remember { mutableStateOf(false) }
    var a by remember { mutableIntStateOf(0) }
    var b by remember { mutableIntStateOf(0) }
    LaunchedEffect(ask) { ask?.let { say(ctx, it.q) } }
    fun next(team: Int) {
        if (team == 0) a++ else if (team == 1) b++
        shown = false
        if (maxOf(a, b) >= 10) {
            say(ctx, "Team ${if (a > b) "aik" else "do"} jeet gayi! Mubarak ho!")
            a = 0
            b = 0
        }
        ask = deck.next()
    }
    SkyPage("TEAM QUIZ", back) {
        Score(a, b)
        Note("Jo team pehle das jawab de, wo jeete.")
        Board(ask?.q.orEmpty(), Indigo)
        if (!shown) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BigButton("Jawab dikhao", Modifier.weight(1f), Teal) {
                shown = true
                ask?.let { say(ctx, "Jawab hai, ${it.a}") }
            }
            BigButton("Dobara sunao", Modifier.weight(1f)) { ask?.let { say(ctx, it.q) } }
        } else {
            Board(ask?.a.orEmpty(), Teal, 34)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BigButton("Team 1 sahi", Modifier.weight(1f), Indigo) { next(0) }
                BigButton("Team 2 sahi", Modifier.weight(1f), Indigo) { next(1) }
            }
            BigButton("Kisi ne nahi", Modifier.fillMaxWidth()) { next(-1) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BaitGame(back: () -> Unit) {
    val ctx = LocalContext.current
    var letter by remember { mutableStateOf(Party.letters.random()) }
    var team by remember { mutableIntStateOf(0) }
    var a by remember { mutableIntStateOf(0) }
    var b by remember { mutableIntStateOf(0) }
    var left by remember { mutableIntStateOf(60) }
    var round by remember { mutableIntStateOf(0) }
    var picking by remember { mutableStateOf(false) }
    LaunchedEffect(round) {
        say(ctx, "Team ${if (team == 0) "aik" else "do"}, aap ka harf hai, ~${letter.sound}~")
        left = 60
        while (left > 0) {
            kotlinx.coroutines.delay(1000)
            if (!picking) left--
        }
        say(ctx, "Waqt khatam!")
        if (team == 0) b++ else a++
        kotlinx.coroutines.delay(2600)
        team = 1 - team
        letter = Party.letters.random()
        round++
    }
    SkyPage("BAIT BAZI", back) {
        Score(a, b, team)
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.size(240.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = 12.dp.toPx()
                    val s = Size(size.width - w, size.height - w)
                    drawArc(Sky.PanelHi, 0f, 360f, false, Offset(w / 2, w / 2), s, style = Stroke(w))
                    drawArc(if (left > 10) Sky.Electric else Color(0xFFEF4444), -90f, 360f * left / 60f, false, Offset(w / 2, w / 2), s, style = Stroke(w, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(letter.mark, fontSize = 92.sp, lineHeight = 116.sp, color = Color.White)
                    Text("${letter.name}  ·  $left", fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Sky.Cyan)
                }
            }
        }
        if (!picking) {
            BigButton("Sher suna diya", Modifier.fillMaxWidth(), Teal) { picking = true }
            BigButton("Doosra harf do", Modifier.fillMaxWidth()) {
                letter = Party.letters.random()
                say(ctx, "~${letter.sound}~")
            }
        } else {
            Note("Sher kis harf par khatam hua?", true)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (l in Party.letters) Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(Sky.PanelHi).clickable {
                    if (team == 0) a++ else b++
                    letter = l
                    team = 1 - team
                    picking = false
                    round++
                }, contentAlignment = Alignment.Center) { Text(l.mark, fontSize = 26.sp, color = Color.White) }
            }
        }
    }
}

@Composable
private fun RoastGame(players: List<String>, back: () -> Unit) {
    val ctx = LocalContext.current
    val deck = remember { Party.Deck(Party.roasts) }
    var who by remember { mutableStateOf(players.random()) }
    var line by remember { mutableStateOf(deck.next().orEmpty()) }
    val text = line.replace("{a}", who)
    LaunchedEffect(text) { say(ctx, text) }
    SkyPage("ROAST BATTLE", back) {
        Who(who, "Aaj ka nishana")
        Board(text, Amber)
        BigButton("Agla roast", Modifier.fillMaxWidth(), Amber) {
            who = players.filter { it != who }.ifEmpty { players }.random()
            line = deck.next().orEmpty()
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BigButton("Dobara", Modifier.weight(1f)) { say(ctx, text) }
            BigButton("Badla lo", Modifier.weight(1f), sub = "Isi par ek aur") { line = deck.next().orEmpty() }
        }
        Note("Sab mazaaq hai. Kisi ko bura lage to foran game badal lein.")
    }
}
