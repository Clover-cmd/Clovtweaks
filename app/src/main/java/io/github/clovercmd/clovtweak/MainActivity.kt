package io.github.clovercmd.clovtweak

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class ClovApp : Application() { override fun onCreate() { super.onCreate(); Access.init(this) } }

private val Bg = Color(0xFF070304)
private val Card = Color(0xE61A0709)
private val Crimson = Color(0xFFFF2638)
private val Ember = Color(0xFFFF7A45)
private val Muted = Color(0xFFC9A7AA)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Access.init(this)
        setContent { ClovTheme { App() } }
    }
    override fun onResume() { super.onResume(); Access.refresh(this) }
}

@Composable
fun ClovTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(primary = Crimson, onPrimary = Color.White, secondary = Ember, background = Bg, surface = Color(0xFF1A0709), surfaceVariant = Color(0xFF2A0B10), onBackground = Color.White, onSurface = Color.White, error = Color(0xFFFF5263)),
        content = content,
    )
}

@Composable
fun Glass(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(22.dp)).background(Card)
            .border(1.dp, Color(0x66FF2638), RoundedCornerShape(22.dp)).padding(16.dp),
        content = content,
    )
}

@Composable
fun App() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("clovtweak", Context.MODE_PRIVATE) }
    var lang by remember { mutableStateOf(prefs.getString("lang", "id") ?: "id") }
    val en = lang == "en"
    fun s(id: String, e: String) = if (en) e else id
    var tab by remember { mutableIntStateOf(0) }
    val access by Access.state.collectAsState()
    val scope = rememberCoroutineScope()
    var metrics by remember { mutableStateOf(Device.metrics(ctx)) }
    var message by remember { mutableStateOf("") }
    var guard by remember { mutableStateOf(prefs.getBoolean("thermal_guard", true)) }
    var warnedAt by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Unit) {
        while (true) {
            metrics = Device.metrics(ctx)
            if (guard && metrics.tempC >= 43.0 && System.currentTimeMillis() - warnedAt > 300_000) {
                warnedAt = System.currentTimeMillis()
                message = s("Suhu ${metrics.tempC}°C. Istirahatkan HP / turunkan grafis game.", "Temp ${metrics.tempC}°C. Cool the phone / lower game graphics.")
            }
            delay(1500)
        }
    }

    val tabs = listOf(
        s("Beranda", "Home") to Icons.Filled.Home,
        "Tweak" to Icons.Filled.Tune,
        s("Game", "Games") to Icons.Filled.SportsEsports,
        s("Alat", "Tools") to Icons.Filled.Build,
        s("Akses", "Access") to Icons.Filled.Lock,
    )

    Scaffold(
        containerColor = Bg,
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF120406)) {
                tabs.forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(selected = tab == i, onClick = { tab = i },
                        icon = { Icon(icon, label) }, label = { Text(label, fontSize = 11.sp) })
                }
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad).background(Brush.verticalGradient(listOf(Color(0xFF2A0509), Bg)))) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("ClovTweak", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Text(s("Tweak gaming nyata, bisa dibalikkan.", "Real gaming tweaks, fully reversible."), color = Muted)
                        }
                        TextButton(onClick = {
                            lang = if (en) "id" else "en"
                            prefs.edit().putString("lang", lang).apply()
                        }) { Text(if (en) "ID" else "EN", color = Crimson, fontWeight = FontWeight.Bold) }
                    }
                    Spacer(Modifier.height(8.dp))
                    Glass(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (Access.hasShell()) Icons.Filled.CheckCircle else Icons.Filled.Warning, null, tint = if (Access.hasShell()) Crimson else Color(0xFFFFC857))
                            Spacer(Modifier.width(8.dp))
                            Text(if (en) access.en else access.id, fontWeight = FontWeight.SemiBold)
                        }
                        if (!Access.hasShell()) Text(
                            s("Tweak butuh Shizuku atau Wireless ADB. Dashboard & tes jaringan tetap jalan tanpa akses.",
                              "Tweaks need Shizuku or Wireless ADB. Dashboard & network test work without access."),
                            color = Muted, fontSize = 13.sp)
                    }
                    if (message.isNotBlank()) { Spacer(Modifier.height(8.dp)); Text(message, color = Ember) }
                }

                when (tab) {
                    0 -> {
                        item {
                            Glass(Modifier.fillMaxWidth()) {
                                Text(metrics.model, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                Text("Android ${Build.VERSION.RELEASE} • ${"%.0f".format(metrics.refreshHz)} Hz", color = Muted)
                                Spacer(Modifier.height(12.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Metric("CPU", "${metrics.cpuPercent}%")
                                    Metric("RAM", "%.1f/%.1f GB".format(metrics.ramUsedGb, metrics.ramTotalGb))
                                    Metric(s("Suhu", "Temp"), "%.0f°C".format(metrics.tempC))
                                }
                                Spacer(Modifier.height(12.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Metric(s("Baterai", "Battery"), "${metrics.battery}%${if (metrics.charging) " ⚡" else ""}")
                                    Metric("Storage", "%.0f/%.0f GB".format(metrics.storageFreeGb, metrics.storageTotalGb))
                                    Metric("Refresh", "%.0f Hz".format(metrics.refreshHz))
                                }
                                Spacer(Modifier.height(12.dp))
                                LinearProgressIndicator(
                                    progress = { (metrics.ramUsedGb / metrics.ramTotalGb.coerceAtLeast(0.1)).toFloat().coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth(), color = Crimson, trackColor = Color(0xFF3A1116))
                                Text(s("Pemakaian RAM", "RAM usage"), color = Muted, fontSize = 12.sp)
                            }
                        }
                        item {
                            Glass(Modifier.fillMaxWidth()) {
                                Text(s("Penjaga suhu & baterai", "Battery & thermal guard"), fontWeight = FontWeight.Bold)
                                Text(s("Peringatan saat suhu ≥43°C. Baterai sekarang ${metrics.battery}%.",
                                       "Warns at ≥43°C. Battery now ${metrics.battery}%."), color = Muted, fontSize = 13.sp)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(s("Aktif", "Enabled"), Modifier.weight(1f))
                                    Switch(checked = guard, onCheckedChange = {
                                        guard = it; prefs.edit().putBoolean("thermal_guard", it).apply()
                                    })
                                }
                            }
                        }
                    }
                    1 -> {
                        items(Tweaks.all) { t ->
                            var on by remember(t.id) { mutableStateOf(Tweaks.isOn(ctx, t.id)) }
                            var busy by remember(t.id) { mutableStateOf(false) }
                            Glass(Modifier.fillMaxWidth()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(if (en) t.titleEn else t.titleId, fontWeight = FontWeight.SemiBold)
                                        Text(if (en) t.descEn else t.descId, color = Muted, fontSize = 13.sp)
                                    }
                                    Switch(checked = on, enabled = !busy, onCheckedChange = { want ->
                                        busy = true
                                        scope.launch {
                                            val r = Tweaks.set(ctx, t, want)
                                            on = Tweaks.isOn(ctx, t.id); busy = false
                                            message = if (r.ok) s("${t.titleId}: ${if (want) "aktif & terverifikasi" else "dikembalikan"}",
                                                                  "${t.titleEn}: ${if (want) "on & verified" else "restored"}")
                                                else s("Gagal: ${r.output}. Cek tab Akses.", "Failed: ${r.output}. Check Access tab.")
                                        }
                                    })
                                }
                            }
                        }
                        item {
                            Button(onClick = {
                                scope.launch { val n = Tweaks.rollbackAll(ctx); message = s("$n tweak dikembalikan ke nilai awal.", "$n tweaks restored to original values.") }
                            }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8F1020))) {
                                Text(s("Rollback semua tweak", "Rollback all tweaks"), color = Color.White)
                            }
                            Spacer(Modifier.height(8.dp))
                            Glass(Modifier.fillMaxWidth()) {
                                Text(s("Riwayat", "History"), fontWeight = FontWeight.Bold)
                                val h = Tweaks.history(ctx)
                                if (h.isEmpty()) Text(s("Belum ada perubahan.", "No changes yet."), color = Muted)
                                h.take(12).forEach { Text(it, color = Muted, fontSize = 12.sp) }
                            }
                        }
                    }
                    2 -> {
                        item { GamesSection(en) { message = it } }
                    }
                    3 -> {
                        item { ToolsSection(en, metrics) { message = it } }
                    }
                    else -> {
                        item { AccessSection(en) { message = it } }
                        item {
                            Glass(Modifier.fillMaxWidth()) {
                                Text(s("Tentang", "About"), fontWeight = FontWeight.Bold)
                                Text("ClovTweak v1.0.0 • GPL-3.0", color = Muted)
                                Text(s("Dibuat oleh Fikri • TikTok @gtfelaina • GitHub Clover-cmd",
                                       "Made by Fikri • TikTok @gtfelaina • GitHub Clover-cmd"), color = Muted)
                                Text(s("Tidak berafiliasi dengan Moha Lab. Semua tweak reversibel dan diverifikasi dari nilai sistem.",
                                       "Not affiliated with Moha Lab. All tweaks are reversible and verified against system values."), color = Muted, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Metric(label: String, value: String) {
    Column { Text(value, fontWeight = FontWeight.Bold, fontSize = 17.sp); Text(label, color = Muted, fontSize = 12.sp) }
}

@Composable
fun GamesSection(en: Boolean, onMessage: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var profiles by remember { mutableStateOf(Profiles.load(ctx)) }
    var newName by remember { mutableStateOf("") }
    var newPkg by remember { mutableStateOf("") }
    fun s(id: String, e: String) = if (en) e else id
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        profiles.forEach { p ->
            Glass(Modifier.fillMaxWidth()) {
                Text(p.name, fontWeight = FontWeight.SemiBold)
                Text(p.pkg, color = Muted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("performance", "battery", "standard").forEach { mode ->
                        FilterChip(selected = p.mode == mode, onClick = {
                            p.mode = mode; Profiles.save(ctx, profiles); profiles = profiles.toMutableList()
                        }, label = { Text(mode, fontSize = 12.sp) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        scope.launch {
                            val r = Tweaks.gameMode(ctx, p.pkg, p.mode == "performance")
                            onMessage(if (r.ok) s("Game Mode ${p.name}: ${p.mode}", "Game Mode ${p.name}: ${p.mode}")
                                      else s("Game Mode gagal (butuh shell/Android 12+): ${r.output}", "Game Mode failed (needs shell/Android 12+): ${r.output}"))
                        }
                    }) { Text(s("Terapkan", "Apply")) }
                    OutlinedButton(onClick = {
                        val intent = ctx.packageManager.getLaunchIntentForPackage(p.pkg)
                        if (intent != null) ctx.startActivity(intent)
                        else onMessage(s("${p.name} belum terpasang.", "${p.name} is not installed."))
                    }) { Text(s("Main", "Play")) }
                }
            }
        }
        Glass(Modifier.fillMaxWidth()) {
            Text(s("Tambah game", "Add game"), fontWeight = FontWeight.Bold)
            OutlinedTextField(newName, { newName = it }, label = { Text(s("Nama game", "Game name")) }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(newPkg, { newPkg = it }, label = { Text("Package (com.example.game)") }, modifier = Modifier.fillMaxWidth())
            Button(onClick = {
                if (newName.isNotBlank() && newPkg.contains(".")) {
                    profiles = (profiles + GameProfile(newName.trim(), newPkg.trim())).toMutableList()
                    Profiles.save(ctx, profiles); newName = ""; newPkg = ""
                }
            }, modifier = Modifier.fillMaxWidth()) { Text(s("Tambah profil", "Add profile")) }
        }
    }
}

@Composable
fun ToolsSection(en: Boolean, metrics: Metrics, onMessage: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var net by remember { mutableStateOf<NetResult?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun s(id: String, e: String) = if (en) e else id

    val issues = mutableListOf<Pair<String, String?>>()
    if (metrics.tempC >= 42) issues += s("HP panas ${metrics.tempC}°C — turunkan grafis / istirahatkan.", "Phone hot ${metrics.tempC}°C — lower graphics / cool down.") to null
    if (metrics.ramTotalGb > 0 && metrics.ramUsedGb / metrics.ramTotalGb > 0.85)
        issues += s("RAM hampir penuh — tutup aplikasi latar.", "RAM nearly full — close background apps.") to null
    if (metrics.storageFreeGb < 2) issues += s("Storage sisa <2 GB — bersihkan file.", "Storage under 2 GB free — clean up files.") to null
    if (metrics.battery < 20 && !metrics.charging) issues += s("Baterai <20% — performa bisa diturunkan sistem.", "Battery <20% — system may throttle.") to null
    if (!Access.hasShell()) issues += s("Belum ada akses shell — tweak belum bisa diterapkan.", "No shell access — tweaks cannot apply yet.") to null
    if (!Tweaks.isOn(ctx, "anim")) issues += s("Animasi masih standar — aktifkan tweak animasi.", "Animations still stock — enable the animation tweak.") to "anim"
    if (!Tweaks.isOn(ctx, "blur")) issues += s("Blur jendela masih aktif — matikan untuk hemat GPU.", "Window blur still on — disable to save GPU.") to "blur"

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Glass(Modifier.fillMaxWidth()) {
            Text(s("Performance Check", "Performance Check"), fontWeight = FontWeight.Bold, fontSize = 18.sp)
            if (issues.isEmpty()) Text(s("Tidak ada penyebab lag terdeteksi. Gas main.", "No lag causes detected. Good to play."), color = Crimson)
            issues.forEach { (text, tweakId) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text, Modifier.weight(1f), color = Muted, fontSize = 13.sp)
                    if (tweakId != null) TextButton(onClick = {
                        scope.launch {
                            val t = Tweaks.all.first { it.id == tweakId }
                            val r = Tweaks.set(ctx, t, true)
                            onMessage(if (r.ok) s("Diperbaiki: ${t.titleId}", "Fixed: ${t.titleEn}") else s("Gagal: ${r.output}", "Failed: ${r.output}"))
                        }
                    }) { Text(s("Perbaiki", "Fix")) }
                }
            }
        }
        Glass(Modifier.fillMaxWidth()) {
            Text(s("Tes jaringan gaming", "Gaming network test"), fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(if (NetTest.online(ctx)) s("Online", "Online") else s("Offline", "Offline"), color = Muted)
            net?.let { n ->
                Text("Ping ${"%.0f".format(n.pingMs)} ms • Jitter ${"%.0f".format(n.jitterMs)} ms")
                Text("Download ${"%.1f".format(n.downMbps)} Mbps • Upload ${"%.1f".format(n.upMbps)} Mbps")
                Text("DNS ${"%.0f".format(n.dnsMs)} ms • ${n.note}", color = Muted, fontSize = 12.sp)
            }
            Button(onClick = { busy = true; scope.launch { net = NetTest.run(); busy = false } },
                enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(if (busy) s("Menguji…", "Testing…") else s("Mulai tes", "Start test"))
            }
        }
        Glass(Modifier.fillMaxWidth()) {
            Text(s("Overlay gaming", "Gaming overlay"), fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(s("Panel FPS/RAM/suhu + DND, screenshot, rekam layar (rekam/screenshot butuh shell).",
                   "FPS/RAM/temp panel + DND, screenshot, screen record (record/screenshot need shell)."), color = Muted, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    if (Settings.canDrawOverlays(ctx)) {
                        ctx.startForegroundService(Intent(ctx, OverlayService::class.java))
                        onMessage(s("Overlay aktif.", "Overlay started."))
                    } else {
                        ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")))
                        onMessage(s("Izinkan tampil di atas aplikasi lain dulu.", "Allow draw-over-apps first."))
                    }
                }) { Text(s("Nyalakan", "Start")) }
                OutlinedButton(onClick = { ctx.stopService(Intent(ctx, OverlayService::class.java)) }) {
                    Text(s("Matikan", "Stop"))
                }
            }
        }
    }
}

@Composable
fun AccessSection(en: Boolean, onMessage: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val access by Access.state.collectAsState()
    var host by remember { mutableStateOf("127.0.0.1") }
    var pairPort by remember { mutableStateOf("") }
    var connectPort by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    fun s(id: String, e: String) = if (en) e else id
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Glass(Modifier.fillMaxWidth()) {
            Text("Shizuku", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(if (en) access.en else access.id, color = Muted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { Access.requestShizuku() }) { Text(s("Minta izin", "Request permission")) }
                OutlinedButton(onClick = {
                    val i = ctx.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
                    if (i != null) ctx.startActivity(i) else onMessage(s("Shizuku belum terpasang.", "Shizuku not installed."))
                }) { Text(s("Buka Shizuku", "Open Shizuku")) }
            }
        }
        Glass(Modifier.fillMaxWidth()) {
            Text("Wireless ADB", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(s("Wireless Debugging: ${if (Access.wirelessDebuggingOn(ctx)) "ON" else "OFF"}. Aktifkan di Opsi Pengembang, buka Pairing, salin port & kode 6 digit.",
                   "Wireless Debugging: ${if (Access.wirelessDebuggingOn(ctx)) "ON" else "OFF"}. Enable in Developer Options, open Pairing, copy port & 6-digit code."),
                color = Muted, fontSize = 13.sp)
            OutlinedTextField(host, { host = it }, label = { Text("Host/IP") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(pairPort, { pairPort = it.filter { c -> c.isDigit() } }, label = { Text(s("Port pairing", "Pairing port")) }, modifier = Modifier.weight(1f))
                OutlinedTextField(code, { code = it.filter { c -> c.isDigit() }.take(6) }, label = { Text(s("Kode 6 digit", "6-digit code")) }, modifier = Modifier.weight(1f))
            }
            Button(onClick = {
                scope.launch {
                    val r = Access.pairAdb(ctx, host, pairPort.toIntOrNull() ?: 0, code)
                    onMessage(if (r.ok) s("Pairing berhasil. Sekarang sambungkan port koneksi.", "Paired. Now connect with the connect port.")
                              else s("Pairing gagal: ${r.output}", "Pairing failed: ${r.output}"))
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("Pairing") }
            OutlinedTextField(connectPort, { connectPort = it.filter { c -> c.isDigit() } },
                label = { Text(s("Port koneksi (layar Wireless Debugging)", "Connect port (Wireless Debugging screen)")) }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    scope.launch {
                        val r = Access.connectAdb(ctx, host, connectPort.toIntOrNull() ?: 0)
                        onMessage(if (r.ok) "Wireless ADB: ${r.output}" else s("Gagal: ${r.output}", "Failed: ${r.output}"))
                    }
                }) { Text(s("Sambungkan", "Connect")) }
                OutlinedButton(onClick = { Access.disconnectAdb(ctx) }) { Text(s("Putuskan", "Disconnect")) }
                OutlinedButton(onClick = {
                    runCatching { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }
                }) { Text(s("Opsi Pengembang", "Dev Options")) }
            }
        }
    }
}
