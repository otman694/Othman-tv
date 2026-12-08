package com.othman.tv

import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

val Red = Color(0xFFE50914)
val Card = Color(0xFF151515)

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); Repo.init(this)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        setContent { App() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App() {
    val ctx = LocalContext.current
    var data by remember { mutableStateOf(emptyList<Channel>() to emptyList<Match>()) }
    var version by remember { mutableStateOf(0) }
    LaunchedEffect(version) { data = withContext(Dispatchers.IO) { Repo.load(ctx) } }
    var tab by remember { mutableStateOf(0) }
    var q by remember { mutableStateOf("") }
    var fav by remember { mutableStateOf(Repo.favs()) }
    var play by remember { mutableStateOf<Pair<String, String>?>(null) }
    var addDlg by remember { mutableStateOf(false) }
    val toggle = { id: String -> fav = if (id in fav) fav - id else fav + id; Repo.saveFavs(fav) }
    val (channels, matches) = data
    val ms = matches.filter { q.isBlank() || "${it.home} ${it.away} ${it.league}".contains(q, true) }
    val chs = channels.filter { q.isBlank() || it.name.contains(q, true) }
    val watch = { t: String, u: String -> play = t to u }

    MaterialTheme(darkColorScheme(primary = Red, background = Color.Black, surface = Card, onSurface = Color.White)) {
        Surface(Modifier.fillMaxSize(), color = Color.Black) {
            if (play != null) { PlayerScreen(play!!.first, play!!.second) { play = null }; return@Surface }
            Scaffold(containerColor = Color.Black, bottomBar = {
                NavigationBar(containerColor = Color(0xFF0B0B0B)) {
                    listOf("الرئيسية" to Icons.Filled.Home, "المباريات" to Icons.Filled.SportsSoccer, "القنوات" to Icons.Filled.LiveTv,
                        "المفضلة" to Icons.Filled.Star, "الإعدادات" to Icons.Filled.Settings).forEachIndexed { i, (l, ic) ->
                        NavigationBarItem(tab == i, { tab = i }, { Icon(ic, l) }, label = { Text(l, fontSize = 10.sp) },
                            colors = NavigationBarItemDefaults.colors(selectedIconColor = Color.White, indicatorColor = Red,
                                selectedTextColor = Red, unselectedIconColor = Color.Gray, unselectedTextColor = Color.Gray))
                    }
                }
            }) { p ->
                Column(Modifier.padding(p).padding(horizontal = 12.dp)) {
                    Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("OTHMAN", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black)
                        Spacer(Modifier.width(6.dp))
                        Text("TV", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black,
                            modifier = Modifier.background(Red, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp))
                        Spacer(Modifier.weight(1f))
                        Text("عثمان TV", color = Color.Gray, fontSize = 13.sp)
                    }
                    if (tab in 0..2) OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true,
                        placeholder = { Text("ابحث عن مباراة أو قناة") }, leadingIcon = { Icon(Icons.Filled.Search, null) },
                        shape = RoundedCornerShape(14.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 10.dp)) {
                        when (tab) {
                            0 -> {
                                val day = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
                                fun sec(t: String, l: List<Match>) {
                                    if (l.isEmpty()) return
                                    item { Text(t, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                                    items(l) { MatchCard(it, it.id in fav, toggle, watch) }
                                }
                                sec("🔴 مباشر الآن LIVE", ms.filter { it.status == 0 })
                                sec("مباريات اليوم", ms.filter { Calendar.getInstance().apply { timeInMillis = it.start }.get(Calendar.DAY_OF_YEAR) == day })
                                sec("المباريات القادمة", ms.filter { it.status == 1 })
                                sec("النتائج السابقة", ms.filter { it.status == 2 }.reversed())
                            }
                            1 -> items(ms) { MatchCard(it, it.id in fav, toggle, watch) }
                            2 -> {
                                item { Button({ addDlg = true }, colors = ButtonDefaults.buttonColors(containerColor = Red)) { Icon(Icons.Filled.Add, null); Text(" إضافة قناة") } }
                                items(chs) { ChannelRow(it, it.id in fav, toggle, watch) }
                            }
                            3 -> {
                                items(ms.filter { it.id in fav }) { MatchCard(it, true, toggle, watch) }
                                items(channels.filter { it.id in fav }) { ChannelRow(it, true, toggle, watch) }
                            }
                            else -> item { SettingsScreen { version++ } }
                        }
                    }
                }
            }
            if (addDlg) AddChannel({ addDlg = false }) { n, u -> Repo.addChannel(n, u); version++; addDlg = false }
        }
    }
}

@Composable
fun Badge(c: Color, t: String) = Text(t, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
    modifier = Modifier.background(c, RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 2.dp))

@Composable
fun TeamLogo(name: String, logoUrl: String) {
    if (logoUrl.isNotBlank()) {
        AsyncImage(
            model = logoUrl,
            contentDescription = name,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(50.dp)
                .clip(CircleShape)
                .background(Color(0xFF222222))
                .padding(6.dp)
        )
    } else {
        Box(Modifier.size(50.dp).clip(CircleShape).background(Color(0xFF2A2A2A)), Alignment.Center) {
            Text(name.take(2), color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun MatchCard(m: Match, fav: Boolean, toggle: (String) -> Unit, watch: (String, String) -> Unit) {
    val c = LocalContext.current
    Column(Modifier.fillMaxWidth().background(Card, RoundedCornerShape(16.dp)).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(m.league, color = Color.Gray, fontSize = 12.sp, modifier = Modifier.weight(1f))
            when (m.status) { 0 -> Badge(Red, "LIVE"); 1 -> Badge(Color(0xFF333333), "قادمة"); else -> Badge(Color(0xFF333333), "انتهت") }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                TeamLogo(m.home, m.homeLogo)
                Spacer(Modifier.height(6.dp))
                Text(m.home, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            }
            Column(Modifier.weight(0.9f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (m.status == 1 || m.hs == null) SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(m.start)) else "${m.hs} - ${m.aw}",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center
                )
                if (m.channel.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "📺 ${m.channel}",
                        color = Color(0xFFB0BEC5),
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                TeamLogo(m.away, m.awayLogo)
                Spacer(Modifier.height(6.dp))