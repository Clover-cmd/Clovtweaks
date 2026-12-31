package io.github.clovercmd.clovtweak

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.os.StatFs
import android.provider.Settings
import android.view.WindowManager
import androidx.annotation.Keep
import com.flyfishxu.kadb.Kadb
import com.flyfishxu.kadb.cert.KadbCert
import com.flyfishxu.kadb.cert.OkioFilePrivateKeyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okio.Path.Companion.toOkioPath
import rikka.shizuku.Shizuku
import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.Socket
import java.net.URL
import kotlin.coroutines.resume
import kotlin.math.max

data class ShellResult(val exit: Int, val output: String) { val ok get() = exit == 0 }

@Keep
class ShellUserService : IShell.Stub {
    @Keep constructor() : super()
    @Keep constructor(@Suppress("UNUSED_PARAMETER") c: Context) : super()
    override fun execute(command: String): String = try {
        val p = Runtime.getRuntime().exec(arrayOf("sh", "-c", command))
        val out = p.inputStream.bufferedReader().readText()
        val err = p.errorStream.bufferedReader().readText()
        "${p.waitFor()}\n${(out + err).trim()}"
    } catch (e: Exception) { "-1\n${e.message}" }
    override fun destroy() { System.exit(0) }
}

enum class AccessState(val id: String, val en: String) {
    NONE("Belum ada akses shell", "No shell access"),
    SHIZUKU("Shizuku aktif", "Shizuku active"),
    ADB("Wireless ADB terhubung", "Wireless ADB connected"),
    NOT_GRANTED("Shizuku jalan, izin belum diberikan", "Shizuku running, permission not granted"),
    NOT_RUNNING("Shizuku belum berjalan", "Shizuku not running"),
    NOT_INSTALLED("Shizuku belum terpasang", "Shizuku not installed"),
}

object Access {
    private val _state = MutableStateFlow(AccessState.NONE)
    val state: StateFlow<AccessState> = _state
    private var adb: Kadb? = null
    private var shell: IShell? = null
    private var registered = false

    fun init(ctx: Context) {
        if (!registered) {
            registered = true
            runCatching { Shizuku.addBinderReceivedListener { refresh(ctx) } }
            runCatching { Shizuku.addBinderDeadListener { refresh(ctx) } }
            runCatching { Shizuku.addRequestPermissionResultListener { _, _ -> refresh(ctx) } }
        }
        refresh(ctx)
    }

    fun refresh(ctx: Context) {
        if (adb != null) { _state.value = AccessState.ADB; return }
        val installed = runCatching { ctx.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0); true }.getOrDefault(false)
        _state.value = when {
            !installed -> AccessState.NOT_INSTALLED
            !runCatching { Shizuku.pingBinder() }.getOrDefault(false) -> AccessState.NOT_RUNNING
            runCatching { Shizuku.checkSelfPermission() }.getOrDefault(-1) != PackageManager.PERMISSION_GRANTED -> AccessState.NOT_GRANTED
            else -> AccessState.SHIZUKU
        }
    }

    fun requestShizuku() { runCatching { if (Shizuku.pingBinder()) Shizuku.requestPermission(1001) } }
    fun hasShell() = _state.value == AccessState.SHIZUKU || _state.value == AccessState.ADB

    private suspend fun bindShizuku(): IShell? {
        shell?.let { return it }
        return withTimeoutOrNull(8000) {
            suspendCancellableCoroutine { cont ->
                val args = Shizuku.UserServiceArgs(ComponentName(BuildConfig.APPLICATION_ID, ShellUserService::class.java.name))
                    .daemon(false).processNameSuffix("shell").debuggable(BuildConfig.DEBUG).version(1)
                val conn = object : ServiceConnection {
                    override fun onServiceConnected(n: ComponentName?, b: IBinder?) {
                        val s = IShell.Stub.asInterface(b); shell = s
                        if (cont.isActive) cont.resume(s)
                    }
                    override fun onServiceDisconnected(n: ComponentName?) { shell = null }
                }
                runCatching { Shizuku.bindUserService(args, conn) }.onFailure { if (cont.isActive) cont.resume(null) }
            }
        }
    }

    suspend fun exec(ctx: Context, command: String): ShellResult = withContext(Dispatchers.IO) {
        try {
            adb?.let { val r = it.shell(command); return@withContext ShellResult(r.exitCode, r.output.trim()) }
            if (_state.value != AccessState.SHIZUKU) return@withContext ShellResult(-1, "No shell access")
            val s = bindShizuku() ?: return@withContext ShellResult(-1, "Shizuku service bind failed")
            val raw = s.execute(command)
            val idx = raw.indexOf('\n')
            if (idx < 0) ShellResult(-1, raw) else ShellResult(raw.substring(0, idx).toIntOrNull() ?: -1, raw.substring(idx + 1).trim())
        } catch (e: Exception) { ShellResult(-1, e.message ?: e.javaClass.simpleName) }
    }

    private fun ensureCert(ctx: Context) {
        val key = File(ctx.filesDir, "adb_key")
        KadbCert.configure(store = OkioFilePrivateKeyStore(key.toOkioPath()))
        KadbCert.ensureReady()
    }

    suspend fun pairAdb(ctx: Context, host: String, port: Int, code: String): ShellResult = withContext(Dispatchers.IO) {
        runCatching { ensureCert(ctx); Kadb.pair(host.trim(), port, code.trim()); ShellResult(0, "Paired") }
            .getOrElse { ShellResult(-1, it.message ?: "Pairing failed") }
    }

    suspend fun connectAdb(ctx: Context, host: String, port: Int): ShellResult = withContext(Dispatchers.IO) {
        runCatching {
            ensureCert(ctx)
            val c = Kadb.create(host.trim(), port)
            val uid = c.shell("id -u").output.trim()
            adb = c; _state.value = AccessState.ADB
            ShellResult(0, "UID $uid")
        }.getOrElse { ShellResult(-1, it.message ?: "Connect failed") }
    }

    fun disconnectAdb(ctx: Context) { runCatching { adb?.close() }; adb = null; refresh(ctx) }
    fun wirelessDebuggingOn(ctx: Context) =
        runCatching { Settings.Global.getInt(ctx.contentResolver, "adb_wifi_enabled", 0) == 1 }.getOrDefault(false)
}

data class Metrics(
    val cpuPercent: Int = 0, val ramUsedGb: Double = 0.0, val ramTotalGb: Double = 0.0,
    val battery: Int = 0, val tempC: Double = 0.0, val charging: Boolean = false,
    val storageFreeGb: Double = 0.0, val storageTotalGb: Double = 0.0,
    val refreshHz: Float = 0f, val model: String = Build.MODEL ?: "Android",
)

object Device {
    private var lastCpu: LongArray? = null
    fun metrics(ctx: Context): Metrics {
        val am = ctx.getSystemService(ActivityManager::class.java)
        val mi = ActivityManager.MemoryInfo(); am?.getMemoryInfo(mi)
        val bat = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = bat?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0
        val scale = bat?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val temp = (bat?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10.0
        val status = bat?.getIntExtra(BatteryManager.EXTRA_STATUS, 0) ?: 0
        val stat = StatFs(Environment.getDataDirectory().path)
        val wm = ctx.getSystemService(WindowManager::class.java)
        val hz = if (Build.VERSION.SDK_INT >= 30) wm?.currentWindowMetrics?.let { 0f } ?: 0f else 0f
        val displayHz = runCatching {
            @Suppress("DEPRECATION") wm?.defaultDisplay?.refreshRate ?: 0f
        }.getOrDefault(0f)
        return Metrics(
            cpuPercent = cpuPercent(),
            ramUsedGb = (mi.totalMem - mi.availMem) / 1e9, ramTotalGb = mi.totalMem / 1e9,
            battery = if (scale > 0) level * 100 / scale else 0, tempC = temp,
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL,
            storageFreeGb = stat.availableBytes / 1e9, storageTotalGb = stat.totalBytes / 1e9,
            refreshHz = max(hz, displayHz),
        )
    }
    private fun cpuPercent(): Int = try {
        val parts = File("/proc/stat").readLines().first().split(Regex("\\s+")).drop(1).map { it.toLong() }
        val idle = parts[3] + parts.getOrElse(4) { 0 }
        val total = parts.sum()
        val prev = lastCpu; lastCpu = longArrayOf(idle, total)
        if (prev == null) 0 else {
            val dt = total - prev[1]; val di = idle - prev[0]
            if (dt <= 0) 0 else ((dt - di) * 100 / dt).toInt().coerceIn(0, 100)
        }
    } catch (e: Exception) { 0 }
}

data class Tweak(
    val id: String, val titleId: String, val titleEn: String, val descId: String, val descEn: String,
    val applyCmd: String, val verifyCmd: String, val expect: String,
    val originalCmds: List<String>, val restoreTemplate: String,
)

object Tweaks {
    val all = listOf(
        Tweak("anim", "Animasi lebih cepat", "Faster animations", "Skala animasi 0.5x, terasa lebih responsif.", "0.5x animation scales for a snappier feel.",
            "settings put global window_animation_scale 0.5; settings put global transition_animation_scale 0.5; settings put global animator_duration_scale 0.5",
            "settings get global window_animation_scale", "0.5",
            listOf("settings get global window_animation_scale", "settings get global transition_animation_scale", "settings get global animator_duration_scale"),
            "settings put global window_animation_scale %1\$s; settings put global transition_animation_scale %2\$s; settings put global animator_duration_scale %3\$s"),
        Tweak("blur", "Matikan blur jendela", "Disable window blur", "Mengurangi beban GPU dari efek blur.", "Reduces GPU load from blur effects.",
            "settings put global disable_window_blurs 1", "settings get global disable_window_blurs", "1",
            listOf("settings get global disable_window_blurs"), "settings put global disable_window_blurs %1\$s"),
        Tweak("refresh", "Refresh rate maksimal", "Max refresh rate", "Meminta panel memakai Hz tertinggi (120).", "Requests the panel's highest Hz (120).",
            "settings put system peak_refresh_rate 120; settings put system min_refresh_rate 120",
            "settings get system peak_refresh_rate", "120",
            listOf("settings get system peak_refresh_rate", "settings get system min_refresh_rate"),
            "settings put system peak_refresh_rate %1\$s; settings put system min_refresh_rate %2\$s"),
        Tweak("dnd", "Mode Jangan Ganggu", "Do Not Disturb", "Zen mode prioritas saat bermain.", "Priority zen mode while gaming.",
            "settings put global zen_mode 1", "settings get global zen_mode", "1",
            listOf("settings get global zen_mode"), "settings put global zen_mode %1\$s"),
        Tweak("dns", "DNS privat cepat", "Fast private DNS", "Private DNS Cloudflare 1.1.1.1.", "Cloudflare 1.1.1.1 private DNS.",
            "settings put global private_dns_mode hostname; settings put global private_dns_specifier one.one.one.one",
            "settings get global private_dns_specifier", "one.one.one.one",
            listOf("settings get global private_dns_mode", "settings get global private_dns_specifier"),
            "settings put global private_dns_mode %1\$s; settings put global private_dns_specifier %2\$s"),
        Tweak("touch", "Sentuhan responsif", "Responsive touch", "Long-press lebih singkat (250ms).", "Shorter long-press timeout (250ms).",
            "settings put secure long_press_timeout 250", "settings get secure long_press_timeout", "250",
            listOf("settings get secure long_press_timeout"), "settings put secure long_press_timeout %1\$s"),
    )

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("clovtweak", Context.MODE_PRIVATE)
    fun isOn(ctx: Context, id: String) = prefs(ctx).getBoolean("on_$id", false)
    fun history(ctx: Context): List<String> =
        (prefs(ctx).getString("history", "") ?: "").lines().filter { it.isNotBlank() }
    private fun log(ctx: Context, msg: String) {
        val old = prefs(ctx).getString("history", "") ?: ""
        prefs(ctx).edit().putString("history", (msg + "\n" + old).lines().take(60).joinToString("\n")).apply()
    }

    suspend fun set(ctx: Context, t: Tweak, on: Boolean): ShellResult {
        val p = prefs(ctx)
        if (on) {
            if (!p.contains("orig_${t.id}")) {
                val orig = t.originalCmds.map { c ->
                    val v = Access.exec(ctx, c).output.trim()
                    if (v.isBlank() || v == "null") defaultFor(t.id) else v
                }
                p.edit().putString("orig_${t.id}", orig.joinToString("|")).apply()
            }
            val r = Access.exec(ctx, t.applyCmd)
            if (!r.ok) { log(ctx, "${t.id}: apply failed ${r.output}"); return r }
            val v = Access.exec(ctx, t.verifyCmd)
            val verified = v.output.contains(t.expect)
            p.edit().putBoolean("on_${t.id}", verified).apply()
            log(ctx, "${t.id}: ON verified=$verified (${v.output})")
            return ShellResult(if (verified) 0 else -2, v.output)
        } else {
            val orig = (p.getString("orig_${t.id}", null) ?: t.originalCmds.map { defaultFor(t.id) }.joinToString("|")).split("|")
            val cmd = try { String.format(t.restoreTemplate, *orig.toTypedArray()) } catch (e: Exception) { t.restoreTemplate }
            val r = Access.exec(ctx, cmd)
            if (r.ok) p.edit().putBoolean("on_${t.id}", false).apply()
            log(ctx, "${t.id}: OFF restored=${r.ok}")
            return r
        }
    }

    private fun defaultFor(id: String) = when (id) {
        "anim" -> "1.0"; "blur" -> "0"; "refresh" -> "60"; "dnd" -> "0"
        "dns" -> "opportunistic"; "touch" -> "400"; else -> "0"
    }

    suspend fun rollbackAll(ctx: Context): Int {
        var n = 0
        for (t in all) if (isOn(ctx, t.id)) { if (set(ctx, t, false).ok) n++ }
        log(ctx, "rollbackAll: $n tweaks restored")
        return n
    }

    suspend fun gameMode(ctx: Context, pkg: String, performance: Boolean): ShellResult {
        val mode = if (performance) "performance" else "standard"
        val r = Access.exec(ctx, "cmd game mode $mode $pkg")
        log(ctx, "gameMode $pkg=$mode ok=${r.ok} ${r.output}")
        return r
    }
}

data class GameProfile(val name: String, val pkg: String, var mode: String = "performance")
object Profiles {
    val defaults = listOf(
        GameProfile("Mobile Legends", "com.mobile.legends"),
        GameProfile("PUBG Mobile", "com.tencent.ig"),
        GameProfile("Call of Duty Mobile", "com.activision.callofduty.shooter"),
        GameProfile("Free Fire", "com.dts.freefireth"),
        GameProfile("Genshin Impact", "com.miHoYo.GenshinImpact"),
    )
    fun load(ctx: Context): MutableList<GameProfile> {
        val raw = ctx.getSharedPreferences("clovtweak", Context.MODE_PRIVATE).getString("profiles", null)
            ?: return defaults.toMutableList()
        return raw.lines().filter { it.contains("|") }.map {
            val a = it.split("|"); GameProfile(a[0], a[1], a.getOrElse(2) { "performance" })
        }.toMutableList()
    }
    fun save(ctx: Context, list: List<GameProfile>) {
        ctx.getSharedPreferences("clovtweak", Context.MODE_PRIVATE).edit()
            .putString("profiles", list.joinToString("\n") { "${it.name}|${it.pkg}|${it.mode}" }).apply()
    }
}

data class NetResult(val pingMs: Double, val jitterMs: Double, val downMbps: Double, val upMbps: Double, val dnsMs: Double, val note: String)
object NetTest {
    suspend fun run(): NetResult = withContext(Dispatchers.IO) {
        val pings = mutableListOf<Double>()
        repeat(5) {
            val t0 = System.nanoTime()
            runCatching { Socket().use { it.connect(java.net.InetSocketAddress("1.1.1.1", 443), 3000) } }
                .onSuccess { pings += (System.nanoTime() - t0) / 1e6 }
        }
        val ping = if (pings.isEmpty()) -1.0 else pings.average()
        val jitter = if (pings.size < 2) 0.0 else pings.zipWithNext { a, b -> kotlin.math.abs(a - b) }.average()
        val dnsT0 = System.nanoTime()
        runCatching { InetAddress.getByName("one.one.one.one") }
        val dns = (System.nanoTime() - dnsT0) / 1e6
        var down = 0.0; var up = 0.0; var note = "Cloudflare speed endpoints"
        runCatching {
            val bytes = 1_000_000
            val t0 = System.nanoTime()
            val conn = URL("https://speed.cloudflare.com/__down?bytes=$bytes").openConnection() as HttpURLConnection
            conn.connectTimeout = 8000; conn.readTimeout = 15000
            var read = 0L; conn.inputStream.use { s -> val buf = ByteArray(16384); while (true) { val n = s.read(buf); if (n < 0) break; read += n } }
            down = read * 8.0 / ((System.nanoTime() - t0) / 1e9) / 1e6
        }.onFailure { note = "Download test failed: ${it.message}" }
        runCatching {
            val payload = ByteArray(300_000)
            val t0 = System.nanoTime()
            val conn = URL("https://speed.cloudflare.com/__up").openConnection() as HttpURLConnection
            conn.requestMethod = "POST"; conn.doOutput = true; conn.connectTimeout = 8000; conn.readTimeout = 15000
            conn.outputStream.use { it.write(payload) }
            conn.responseCode
            up = payload.size * 8.0 / ((System.nanoTime() - t0) / 1e9) / 1e6
        }.onFailure { note += " Upload failed: ${it.message}" }
        NetResult(ping, jitter, down, up, dns, note)
    }
    fun online(ctx: Context): Boolean {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
