package com.rog.gamegenie

import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.*
import android.provider.Settings
import android.view.Choreographer
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.delay

val Panel = Color(0xFF141414)
val Accents = listOf("Merah ROG" to Color(0xFFE5173F), "Biru" to Color(0xFF1E88FF), "Hijau" to Color(0xFF00C853), "Ungu" to Color(0xFF9C27B0))

class Store(c: Context) {
    private val p = c.getSharedPreferences("gg", 0)
    var accent: Int
        get() = p.getInt("accent", 0)
        set(v) { p.edit().putInt("accent", v).apply() }
    var favs: Set<String>
        get() = p.getStringSet("favs", emptySet())!!.toSet()
        set(v) { p.edit().putStringSet("favs", v).apply() }
    var profile: String
        get() = p.getString("prof", "Balanced")!!
        set(v) { p.edit().putString("prof", v).apply() }
    fun sens(k: String) = p.getInt("s_$k", 50)
    fun setSens(k: String, v: Int) = p.edit().putInt("s_$k", v).apply()
}

data class G(val label: String, val pkg: String, val game: Boolean)

fun loadApps(c: Context): List<G> {
    val pm = c.packageManager
    val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(i, 0).map {
        val ai = it.activityInfo.applicationInfo
        G(it.loadLabel(pm).toString(), ai.packageName, ai.category == ApplicationInfo.CATEGORY_GAME)
    }.distinctBy { it.pkg }.filter { it.pkg != c.packageName }.sortedBy { it.label.lowercase() }
}

fun launch(c: Context, pkg: String) { c.packageManager.getLaunchIntentForPackage(pkg)?.let { c.startActivity(it) } }
fun openSettings(c: Context, action: String) { runCatching { c.startActivity(Intent(action)) } }
fun battery(c: Context): Pair<Int, Float> {
    val i = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    return (i?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0) to (i?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
}
fun mem(c: Context): Pair<Long, Long> {
    val m = ActivityManager.MemoryInfo()
    c.getSystemService(ActivityManager::class.java).getMemoryInfo(m)
    return m.availMem to m.totalMem
}
fun gb(b: Long) = "%.1f GB".format(b / 1073741824.0)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App() }
    }
}

@Composable fun App() {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    var accentIdx by remember { mutableStateOf(store.accent) }
    var favs by remember { mutableStateOf(store.favs) }
    var tab by remember { mutableStateOf(0) }
    val apps = remember { loadApps(ctx) }
    val tabs = listOf("Beranda", "Performa", "Game", "Monitor", "Sentuh", "Alat", "Setelan")
    MaterialTheme(colorScheme = darkColorScheme(primary = Accents[accentIdx].second, onPrimary = Color.White, background = Color.Black, surface = Panel)) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1C0509), Color.Black)))) {
                Column(Modifier.padding(start = 16.dp, top = 14.dp)) {
                    Text("GAME GENIE", fontSize = 26.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp, color = MaterialTheme.colorScheme.primary)
                    Text("ROG 9 PRO", fontSize = 12.sp, letterSpacing = 6.sp, color = Color.Gray)
                }
                ScrollableTabRow(selectedTabIndex = tab, containerColor = Color.Transparent, contentColor = MaterialTheme.colorScheme.primary, edgePadding = 8.dp) {
                    tabs.forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t, fontSize = 13.sp) }) }
                }
                Crossfade(targetState = tab, label = "tab") { t ->
                    when (t) {
                        0 -> Dashboard(apps, favs)
                        1 -> Performance(store)
                        2 -> Library(apps, favs) { pkg -> favs = if (pkg in favs) favs - pkg else favs + pkg; store.favs = favs }
                        3 -> Monitor()
                        4 -> Touch(store)
                        5 -> Tools()
                        else -> SettingsScreen(accentIdx) { accentIdx = it; store.accent = it }
                    }
                }
            }
        }
    }
}

@Composable fun Page(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)

@Composable fun Box2(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Panel).border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(14.dp)).padding(14.dp), content = content)

@Composable fun H(t: String) = Text(t, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)

@Composable fun Stat(label: String, value: String, p: Float? = null) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color.Gray); Text(value, fontWeight = FontWeight.Bold)
        }
        p?.let { LinearProgressIndicator(progress = { it.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) }
    }
}

@Composable fun GameRow(g: G, fav: Boolean, onFav: () -> Unit) {
    val c = LocalContext.current
    val icon = remember(g.pkg) { runCatching { c.packageManager.getApplicationIcon(g.pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull() }
    Box2 {
        Row(verticalAlignment = Alignment.CenterVertically) {
            icon?.let { Image(it, null, Modifier.size(44.dp).clip(RoundedCornerShape(10.dp))) }
            Spacer(Modifier.width(12.dp))
            Text(g.label, Modifier.weight(1f), maxLines = 1)
            TextButton(onClick = onFav) { Text(if (fav) "★" else "☆", fontSize = 20.sp) }
            Button(onClick = { launch(c, g.pkg) }) { Text("MULAI") }
        }
    }
}

@Composable fun Dashboard(apps: List<G>, favs: Set<String>) {
    val c = LocalContext.current
    val (av, tot) = mem(c)
    Page {
        Box2 {
            H("PERANGKAT")
            Text("${Build.MANUFACTURER} ${Build.MODEL}", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Stat("Android", Build.VERSION.RELEASE)
            Stat("RAM bebas", "${gb(av)} / ${gb(tot)}")
            Stat("Baterai", "${battery(c).first}%")
            if (!Build.MANUFACTURER.equals("asus", true)) Text("Perangkat ini bukan ASUS ROG; fitur tetap berjalan dengan API standar Android.", color = Color.Gray, fontSize = 12.sp)
        }
        H("GAME FAVORIT")
        val fl = apps.filter { it.pkg in favs }
        if (fl.isEmpty()) Text("Belum ada favorit. Tambahkan lewat tab Game (ketuk ☆).", color = Color.Gray)
        fl.forEach { GameRow(it, true) {} }
    }
}

@Composable fun Library(apps: List<G>, favs: Set<String>, onFav: (String) -> Unit) {
    var f by remember { mutableStateOf(0) }
    val list = when (f) { 0 -> apps.filter { it.game }; 1 -> apps.filter { it.pkg in favs }; else -> apps }
    Column {
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Game", "Favorit", "Semua").forEachIndexed { i, t -> FilterChip(selected = f == i, onClick = { f = i }, label = { Text(t) }) }
        }
        if (f == 0) Text("Daftar 'Game' mengikuti kategori yang diisi tiap aplikasi. Jika game tidak muncul, pilih 'Semua'.", Modifier.padding(horizontal = 16.dp), color = Color.Gray, fontSize = 12.sp)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(list, key = { it.pkg }) { g -> GameRow(g, g.pkg in favs) { onFav(g.pkg) } }
        }
    }
}

@Composable fun Performance(store: Store) {
    val c = LocalContext.current
    val act = c as ComponentActivity
    val nm = c.getSystemService(NotificationManager::class.java)
    val pm = c.getSystemService(PowerManager::class.java)
    var cur by remember { mutableStateOf(store.profile) }
    var msg by remember { mutableStateOf("") }
    fun apply(p: String) {
        cur = p; store.profile = p
        val focus = p != "Balanced"
        if (focus) act.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else act.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        msg = if (nm.isNotificationPolicyAccessGranted) {
            nm.setInterruptionFilter(if (focus) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)
            if (focus) "Profil $p aktif: layar tetap menyala & mode Jangan Ganggu (prioritas)." else "Profil Balanced: pengaturan kembali normal."
        } else "Profil $p: layar tetap menyala. Untuk Jangan Ganggu, beri akses di bawah."
        if (p == "Performance" && pm.isPowerSaveMode) msg += " Peringatan: Penghemat Baterai sedang aktif dan bisa membatasi performa."
    }
    Page {
        H("PROFIL")
        listOf("Gaming" to "Layar menyala + Jangan Ganggu", "Balanced" to "Pengaturan normal", "Performance" to "Seperti Gaming + cek Penghemat Baterai").forEach { (n, d) ->
            Box2 {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(n, fontWeight = FontWeight.Bold); Text(d, color = Color.Gray, fontSize = 12.sp) }
                    if (cur == n) Text("AKTIF", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    else OutlinedButton(onClick = { apply(n) }) { Text("Pilih") }
                }
            }
        }
        if (msg.isNotEmpty()) Text(msg, fontSize = 13.sp)
        H("PENGATURAN SISTEM")
        Button(onClick = { openSettings(c, Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS) }, Modifier.fillMaxWidth()) { Text("Beri akses Jangan Ganggu") }
        OutlinedButton(onClick = { openSettings(c, Settings.ACTION_BATTERY_SAVER_SETTINGS) }, Modifier.fillMaxWidth()) { Text("Penghemat Baterai") }
        OutlinedButton(onClick = { openSettings(c, Settings.ACTION_DISPLAY_SETTINGS) }, Modifier.fillMaxWidth()) { Text("Layar & refresh rate") }
        Text("Catatan: aplikasi ini TIDAK mengubah CPU/GPU/X Mode. Itu butuh akses sistem milik ASUS.", color = Color.Gray, fontSize = 12.sp)
    }
}

@Composable fun Monitor() {
    val c = LocalContext.current
    var fps by remember { mutableStateOf(0) }
    var tick by remember { mutableStateOf(0) }
    DisposableEffect(Unit) {
        var n = 0; var last = 0L
        val cb = object : Choreographer.FrameCallback {
            override fun doFrame(t: Long) {
                if (last == 0L) last = t
                n++
                if (t - last >= 1_000_000_000L) { fps = n; n = 0; last = t }
                Choreographer.getInstance().postFrameCallback(this)
            }
        }
        Choreographer.getInstance().postFrameCallback(cb)
        onDispose { Choreographer.getInstance().removeFrameCallback(cb) }
    }
    LaunchedEffect(Unit) { while (true) { delay(2000); tick++ } }
    val refresh = tick.let { runCatching { c.display?.refreshRate }.getOrNull() }
    val (av, tot) = mem(c)
    val st = StatFs(Environment.getDataDirectory().path)
    val total = st.totalBytes; val free = st.availableBytes
    val (lv, temp) = battery(c)
    val thermal = listOf("Normal", "Ringan", "Sedang", "Parah", "Kritis", "Darurat", "Shutdown")
    val ts = c.getSystemService(PowerManager::class.java).currentThermalStatus
    Page {
        Box2 {
            H("LAYAR")
            Stat("Frame rate (aplikasi ini)", "$fps FPS")
            Stat("Refresh rate layar", refresh?.let { "%.0f Hz".format(it) } ?: "-")
        }
        Box2 {
            H("SUHU & DAYA")
            Stat("Suhu baterai", "%.1f °C".format(temp), temp / 60f)
            Stat("Status termal sistem", thermal.getOrElse(ts) { "?" })
            Stat("Baterai", "$lv%", lv / 100f)
        }
        Box2 {
            H("MEMORI")
            Stat("RAM terpakai", "${gb(tot - av)} / ${gb(tot)}", (tot - av).toFloat() / tot)
            Stat("Penyimpanan terpakai", "${gb(total - free)} / ${gb(total)}", (total - free).toFloat() / total)
        }
        Text("FPS game lain tidak bisa dibaca oleh aplikasi biasa. Angka FPS di atas hanya untuk aplikasi ini. Suhu CPU/GPU juga tidak tersedia tanpa akses sistem.", color = Color.Gray, fontSize = 12.sp)
    }
}

@Composable fun Touch(store: Store) {
    Page {
        Text("Preferensi ini hanya tersimpan di dalam aplikasi sebagai catatan profil kontrolmu. Tidak mengubah sensitivitas sentuh sistem atau game.", color = Color.Gray, fontSize = 12.sp)
        listOf("FPS / Shooter", "MOBA", "RPG", "Balap").forEach { m ->
            var v by remember(m) { mutableStateOf(store.sens(m).toFloat()) }
            Box2 {
                Text("$m: ${v.toInt()}%", fontWeight = FontWeight.Bold)
                Slider(value = v, onValueChange = { v = it }, valueRange = 0f..100f, onValueChangeFinished = { store.setSens(m, v.toInt()) })
            }
        }
    }
}

@Composable fun Tools() {
    val c = LocalContext.current
    var run by remember { mutableStateOf(false) }
    var ms by remember { mutableStateOf(0L) }
    var mins by remember { mutableStateOf(30) }
    var left by remember { mutableStateOf(0) }
    var on by remember { mutableStateOf(false) }
    LaunchedEffect(run) {
        if (run) { val s = SystemClock.elapsedRealtime() - ms; while (true) { ms = SystemClock.elapsedRealtime() - s; delay(50) } }
    }
    LaunchedEffect(on) {
        if (on) {
            while (left > 0) { delay(1000); left-- }
            on = false
            c.getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createOneShot(800, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }
    Page {
        Box2 {
            H("TIMER GAMING")
            Text("%02d:%02d".format(left / 60, left % 60), fontSize = 40.sp, fontWeight = FontWeight.Black)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { if (mins > 5) mins -= 5 }, enabled = !on) { Text("-5") }
                Text("$mins mnt")
                OutlinedButton(onClick = { mins += 5 }, enabled = !on) { Text("+5") }
                Button(onClick = { if (!on && left == 0) left = mins * 60; on = !on }) { Text(if (on) "JEDA" else "MULAI") }
                TextButton(onClick = { on = false; left = 0 }) { Text("Reset") }
            }
            Text("Timer berjalan saat aplikasi terbuka; getar saat selesai.", color = Color.Gray, fontSize = 12.sp)
        }
        Box2 {
            H("STOPWATCH")
            Text("%02d:%02d.%d".format(ms / 60000, ms / 1000 % 60, ms / 100 % 10), fontSize = 40.sp, fontWeight = FontWeight.Black)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { run = !run }) { Text(if (run) "STOP" else "MULAI") }
                TextButton(onClick = { run = false; ms = 0 }) { Text("Reset") }
            }
        }
        H("PINTASAN")
        OutlinedButton(onClick = { openSettings(c, Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS) }, Modifier.fillMaxWidth()) { Text("Akses Jangan Ganggu") }
        OutlinedButton(onClick = { c.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName)) }, Modifier.fillMaxWidth()) { Text("Notifikasi aplikasi ini") }
        OutlinedButton(onClick = { openSettings(c, Settings.ACTION_SOUND_SETTINGS) }, Modifier.fillMaxWidth()) { Text("Suara & getar") }
    }
}

@Composable fun SettingsScreen(idx: Int, onAccent: (Int) -> Unit) {
    Page {
        H("WARNA AKSEN")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Accents.forEachIndexed { i, (n, _) -> FilterChip(selected = idx == i, onClick = { onAccent(i) }, label = { Text(n) }) }
        }
        Box2 {
            H("TENTANG")
            Stat("Versi", "1.0")
            Stat("Bahasa", "Indonesia")
            Stat("Perangkat", "${Build.MANUFACTURER} ${Build.MODEL}")
        }
        Box2 {
            H("BUTUH IZIN / AKSES SISTEM")
            Text("• Jangan Ganggu: izin manual 'Akses Jangan Ganggu'.\n• Daftar game: memakai kategori aplikasi, tanpa izin khusus.\n• Tidak tersedia: ubah CPU/GPU, X Mode, AirTrigger, FPS game lain, overlay di dalam game. Semua itu hanya bisa dari ASUS.", fontSize = 13.sp, color = Color.Gray)
        }
    }
}
