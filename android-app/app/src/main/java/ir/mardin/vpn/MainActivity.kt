package ir.mardin.vpn

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.TrafficStats
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private val Lime = Color(0xFFB7E332)
private val LimeDeep = Color(0xFF84CC16)
private val Cyan = Color(0xFF22D3EE)
private val Green = Color(0xFF22C55E)

private data class Palette(
    val dark: Boolean, val bgTop: Color, val bgBottom: Color,
    val text: Color, val muted: Color, val card: Color, val border: Color,
    val accent: Color, val onAccent: Color, val dot: Color,
)

private fun palette(dark: Boolean) = if (dark) Palette(
    // Deeper, heavier navy/black with strong contrast and solid cards.
    true, Color(0xFF01040C), Color(0xFF051633), Color.White, Color(0xFFA8CCF5),
    Color(0xE60A1C3D), Color(0x5922D3EE), Cyan, Color(0xFF02181F), Color(0xFF38BDF8),
) else Palette(
    false, Color(0xFFFFFFFF), Color(0xFFF2F7E4), Color(0xFF111827), Color(0xFF6B7280),
    Color(0xFFFFFFFF), Color(0x1F000000), LimeDeep, Color.White, Color(0xFF9CA3AF),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val crashFile = java.io.File(filesDir, "last_crash.txt")
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try { crashFile.writeText(android.util.Log.getStackTraceString(error)) } catch (_: Throwable) {}
            previous?.uncaughtException(thread, error)
        }
        super.onCreate(savedInstanceState)
        Sounds.preload(this)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        setContent { MardinApp() }
    }

    @Composable
    fun MardinApp() {
        val prefs = remember { getSharedPreferences("mardin", MODE_PRIVATE) }
        var lang by remember { mutableStateOf(when (prefs.getString("lang", null)) {
            "fa" -> Lang.FA; "en" -> Lang.EN; "ru" -> Lang.RU
            else -> when (Locale.getDefault().language) { "fa" -> Lang.FA; "ru" -> Lang.RU; else -> Lang.EN }
        }) }
        val s = stringsFor(lang)
        var themePref by remember { mutableStateOf(prefs.getString("theme", "system") ?: "system") }
        val dark = when (themePref) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
        val pal = palette(dark)
        var tab by remember { mutableStateOf(0) }
        var country by remember { mutableStateOf(prefs.getString("country", "") ?: "") }
        var favorites by remember { mutableStateOf(
            (prefs.getString("favorites", "") ?: "").split(",").filter { it.isNotBlank() }.toSet()) }
        var bundle by remember { mutableStateOf(ConfigSource.loadCached(this@MainActivity)) }
        val groups = bundle.countries.filter { it.code.isNotBlank() }
        val effectiveCountry = when {
            groups.any { it.code == country } -> country
            groups.isNotEmpty() -> groups.first().code
            else -> ""
        }
        var refreshing by remember { mutableStateOf(false) }
        var configUpdate by remember { mutableStateOf(false) }
        var appUpdate by remember { mutableStateOf<UpdateInfo?>(null) }
        var showRefreshDialog by remember { mutableStateOf(false) }
        var refreshMsg by remember { mutableStateOf<String?>(null) }
        var pings by remember { mutableStateOf<Map<String, Long?>>(emptyMap()) }
        var pinging by remember { mutableStateOf(false) }
        var speedResult by remember { mutableStateOf<String?>(null) }
        var premiumDialog by remember { mutableStateOf(false) }
        var showChannelPromo by remember { mutableStateOf(false) }
        var splitMode by remember { mutableStateOf(SplitTunnel.mode(this@MainActivity)) }
        var splitApps by remember { mutableStateOf(SplitTunnel.apps(this@MainActivity)) }
        var speedTesting by remember { mutableStateOf(false) }
        var gaming by remember { mutableStateOf(prefs.getBoolean("gaming", false)) }
        var sound by remember { mutableStateOf(prefs.getBoolean("sound", true)) }
        var downHist by remember { mutableStateOf<List<Long>>(emptyList()) }
        var upHist by remember { mutableStateOf<List<Long>>(emptyList()) }
        val scope = rememberCoroutineScope()

        fun refreshCountries(showFeedback: Boolean = false) {
            if (refreshing) return
            refreshing = true
            if (showFeedback) refreshMsg = null
            scope.launch {
                val fresh = withContext(Dispatchers.IO) { ConfigSource.load(this@MainActivity) }
                if (fresh.owner.isNotEmpty()) bundle = fresh
                if (ConfigSource.lastFetchOk) configUpdate = false
                refreshing = false
                if (showFeedback) {
                    refreshMsg = if (ConfigSource.lastFetchOk) s.updated else s.updateFailed
                    delay(2500); refreshMsg = null
                }
            }
        }
        suspend fun computePings(): Map<String, Long?> {
            if (groups.isEmpty()) return emptyMap()
            pinging = true
            val results = withContext(Dispatchers.IO) {
                groups.map { g -> async {
                    val srv = g.servers.firstOrNull()
                    g.code to if (srv == null) null else tcpPingMs(srv.host, srv.port)
                } }.awaitAll()
            }
            pings = results.toMap(); pinging = false
            return pings
        }
        fun pingAll() { if (!pinging) scope.launch { computePings() } }
        fun bestGamingCountry(map: Map<String, Long?>): String? {
            val premiumCodes = groups.filter { it.premium }.map { it.code }.toSet()
            return map.entries.filter { it.value != null && it.key !in premiumCodes }
                .minByOrNull { it.value!! }?.key
        }
        fun selectCountry(code: String) {
            country = code; prefs.edit().putString("country", code).apply()
        }
        fun toggleFavorite(code: String) {
            favorites = if (code in favorites) favorites - code else favorites + code
            prefs.edit().putString("favorites", favorites.joinToString(",")).apply()
        }

        val vpn by VpnState.flow.collectAsState()
        val connected = vpn.status == VpnStatus.CONNECTED
        val connecting = vpn.status == VpnStatus.CONNECTING
        LaunchedEffect(Unit) {
            if (bundle.countries.isEmpty()) refreshCountries()
            else scope.launch {
                val avail = withContext(Dispatchers.IO) {
                    ConfigSource.configUpdateAvailable(this@MainActivity) }
                if (avail == true) configUpdate = true
            }
        }
        LaunchedEffect(groups.map { it.code }) { if (groups.isNotEmpty()) pingAll() }

        var downSpeed by remember { mutableStateOf(0L) }
        var upSpeed by remember { mutableStateOf(0L) }
        var downUsed by remember { mutableStateOf(0L) }
        var upUsed by remember { mutableStateOf(0L) }
        var elapsedSec by remember { mutableStateOf(0L) }
        LaunchedEffect(vpn.status) {
            if (!connected) { downSpeed = 0; upSpeed = 0; downUsed = 0; upUsed = 0; elapsedSec = 0; return@LaunchedEffect }
            val uid = Process.myUid()
            fun rx() = TrafficStats.getUidRxBytes(uid).coerceAtLeast(0)
            fun tx() = TrafficStats.getUidTxBytes(uid).coerceAtLeast(0)
            var lastRx = rx(); var lastTx = tx()
            val startRx = lastRx; val startTx = lastTx
            val startTime = System.currentTimeMillis()
            while (true) {
                delay(1000)
                val nowRx = rx(); val nowTx = tx()
                downSpeed = (nowRx - lastRx).coerceAtLeast(0)
                upSpeed = (nowTx - lastTx).coerceAtLeast(0)
                downUsed = (nowRx - startRx).coerceAtLeast(0)
                upUsed = (nowTx - startTx).coerceAtLeast(0)
                elapsedSec = (System.currentTimeMillis() - startTime) / 1000
                lastRx = nowRx; lastTx = nowTx
            }
        }

        var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
        var updateMsg by remember { mutableStateOf<String?>(null) }
        var checkingUpdate by remember { mutableStateOf(false) }
        fun checkUpdate(manual: Boolean) {
            if (checkingUpdate) return
            checkingUpdate = true
            scope.launch {
                val latest = withContext(Dispatchers.IO) { UpdateCheck.fetchLatest() }
                checkingUpdate = false
                when {
                    latest == null -> if (manual) updateMsg = s.updateCheckFailed
                    UpdateCheck.isNewer(latest.version) -> {
                        appUpdate = latest
                        if (manual) updateInfo = latest
                        UpdateCheck.notifyIfNew(this@MainActivity, latest,
                            s.updateTitle, "${s.updateBody} · ${latest.version}")
                    }
                    manual -> updateMsg = s.upToDate
                }
            }
        }
        LaunchedEffect(Unit) { checkUpdate(false) }
        LaunchedEffect(Unit) {
            while (true) {
                delay(1000)
                downHist = (downHist + downSpeed).takeLast(60)
                upHist = (upHist + upSpeed).takeLast(60)
            }
        }
        fun startVpn(code: String = effectiveCountry) {
            val intent = Intent(this@MainActivity, MardinVpnService::class.java)
                .setAction(MardinVpnService.ACTION_CONNECT)
                .putExtra(MardinVpnService.EXTRA_COUNTRY, code)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent)
            else startService(intent)
        }
        var pendingCode by remember { mutableStateOf("") }
        val vpnPermission = rememberLauncherForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { if (it.resultCode == Activity.RESULT_OK) startVpn(pendingCode.ifBlank { effectiveCountry }) }
        fun connect(code: String = effectiveCountry) {
            if (groups.firstOrNull { it.code == code }?.premium == true) {
                premiumDialog = true; return
            }
            pendingCode = code
            val prepare = VpnService.prepare(this@MainActivity)
            if (prepare != null) vpnPermission.launch(prepare) else startVpn(code)
        }
        fun disconnect() = startService(
            Intent(this@MainActivity, MardinVpnService::class.java)
                .setAction(MardinVpnService.ACTION_DISCONNECT))
        fun maybeShowChannelPromo() {
            // At most twice a day, at least 6h apart; after tapping Join,
            // stay quiet for 7 days.
            val now = System.currentTimeMillis()
            val lastShown = prefs.getLong("channel_promo_last_shown", 0L)
            val lastJoin = prefs.getLong("channel_promo_last_join", 0L)
            if (now - lastJoin < 7L * 24 * 60 * 60 * 1000) return
            if (now - lastShown < 6L * 60 * 60 * 1000) return
            val zone = java.time.ZoneId.systemDefault()
            val today = java.time.LocalDate.now(zone).toEpochDay()
            val storedDay = prefs.getLong("channel_promo_day", -1L)
            val countToday = when {
                storedDay == today ->
                    prefs.getInt("channel_promo_count_today", 0)
                // Migration from the once-a-day scheme: a show recorded
                // earlier today (before the counter existed) counts as 1.
                storedDay == -1L && lastShown > 0L &&
                    java.time.Instant.ofEpochMilli(lastShown).atZone(zone)
                        .toLocalDate().toEpochDay() == today -> 1
                else -> 0
            }
            if (countToday >= 2) return
            prefs.edit()
                .putLong("channel_promo_last_shown", now)
                .putLong("channel_promo_day", today)
                .putInt("channel_promo_count_today", countToday + 1)
                .apply()
            scope.launch { delay(650); showChannelPromo = true }
        }
        fun toggleConnect() {
            if (connected || connecting) {
                val wasConnected = connected
                disconnect()
                // Only a manual disconnect from a live connection (power button
                // here) prompts; auto/error/QS-tile disconnects never reach this.
                if (wasConnected) maybeShowChannelPromo()
            }
            else if (gaming) scope.launch {
                val best = bestGamingCountry(computePings())
                if (best != null) { selectCountry(best); connect(best) } else connect()
            } else connect()
        }
        fun setGaming(on: Boolean) {
            gaming = on; prefs.edit().putBoolean("gaming", on).apply()
            if (on) scope.launch {
                val best = bestGamingCountry(computePings())
                if (best != null) selectCountry(best)
            }
        }
        LaunchedEffect(Unit) {
            if (intent?.getBooleanExtra("auto_connect", false) == true) connect()
        }

        val direction = if (lang == Lang.FA) LayoutDirection.Rtl else LayoutDirection.Ltr
        val scheme = if (dark) darkColorScheme(primary = Cyan, background = pal.bgTop, surface = Color(0xFF050F24))
            else lightColorScheme(primary = LimeDeep, background = pal.bgTop, surface = Color.White)
        MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalLayoutDirection provides direction) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(pal.bgTop, pal.bgBottom)))) {
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    // Top bar
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MIcon(MIconKind.SHIELD, pal.accent, 27.dp); Spacer(Modifier.width(8.dp))
                            Text("Mardin", color = pal.text, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RefreshBtn(pal, refreshing, configUpdate, appUpdate != null) {
                                if (configUpdate || appUpdate != null) showRefreshDialog = true
                                else {
                                    refreshCountries(true); checkUpdate(false)
                                    scope.launch {
                                        val avail = withContext(Dispatchers.IO) {
                                            ConfigSource.configUpdateAvailable(this@MainActivity) }
                                        if (avail == true) configUpdate = true
                                    }
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            TopIconBtn(pal, if (dark) MIconKind.SUN else MIconKind.MOON, false) {
                                themePref = if (dark) "light" else "dark"
                                prefs.edit().putString("theme", themePref).apply()
                            }
                        }
                    }
                    if (refreshMsg != null) Text(refreshMsg!!, color = pal.accent, fontSize = 14.sp,
                        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth())
                    Box(Modifier.weight(1f)) {
                        when (tab) {
                            0 -> HomeTab(pal, s, lang, vpn, connected, connecting, elapsedSec,
                                upSpeed, downSpeed, downUsed + upUsed, groups, effectiveCountry,
                                pings[effectiveCountry] ?: vpn.pingMs, refreshing,
                                downHist, upHist, gaming,
                                onToggle = { toggleConnect() }, onServers = { tab = 1 },
                                onGaming = { setGaming(!gaming) })
                            1 -> ServersTab(pal, s, lang, groups, effectiveCountry, favorites, pings,
                                pinging, connected, speedTesting, speedResult, refreshing,
                                onSelect = {
                                    if (groups.firstOrNull { g -> g.code == it }?.premium == true)
                                        premiumDialog = true else selectCountry(it)
                                },
                                onConnect = { selectCountry(it); tab = 0; connect(it) },
                                onFavorite = { toggleFavorite(it) },
                                onPingAll = { pingAll() },
                                onFastest = {
                                    val premiumCodes = groups.filter { it.premium }.map { it.code }.toSet()
                                    val best = pings.entries
                                        .filter { it.value != null && it.key !in premiumCodes }
                                        .minByOrNull { it.value!! }?.key
                                    if (best != null) selectCountry(best)
                                    else { refreshMsg = s.noPing; scope.launch { delay(2500); refreshMsg = null } }
                                },
                                onSpeedTest = {
                                    if (!connected) { speedResult = s.speedHint }
                                    else if (!speedTesting) {
                                        speedTesting = true; speedResult = s.testing
                                        scope.launch {
                                            val mbps = withContext(Dispatchers.IO) { speedTestMbps() }
                                            speedResult = if (mbps != null) "%.1f Mbps".format(Locale.US, mbps)
                                                else s.errGeneric
                                            speedTesting = false
                                        }
                                    }
                                })
                            else -> SettingsTab(pal, s, lang, themePref, splitMode, splitApps, gaming, sound,
                                checkingUpdate, updateMsg,
                                onCheckUpdate = { checkUpdate(true) },
                                onGaming = { setGaming(it) },
                                onSound = { sound = it; prefs.edit().putBoolean("sound", it).apply()
                                    if (it) Sounds.preview(this@MainActivity) },
                                onLang = { lang = it; prefs.edit().putString("lang", it.code).apply() },
                                onTheme = { themePref = it; prefs.edit().putString("theme", it).apply() },
                                onSplit = { mode, apps ->
                                    splitMode = mode; splitApps = apps
                                    SplitTunnel.save(this@MainActivity, mode, apps)
                                })
                        }
                    }
                    NavigationBar(containerColor = pal.card, modifier = Modifier.navigationBarsPadding()) {
                        val items = listOf(MIconKind.HOME to s.home, MIconKind.SERVERS to s.servers, MIconKind.SETTINGS to s.settings)
                        items.forEachIndexed { i, (icon, label) ->
                            NavigationBarItem(selected = tab == i, onClick = { tab = i },
                                icon = {
                                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp))
                                        .background(if (tab == i)
                                            Brush.linearGradient(listOf(pal.accent, pal.accent.copy(alpha = 0.55f)))
                                            else Brush.linearGradient(listOf(pal.card, pal.card)))
                                        .border(1.5.dp, if (tab == i) pal.accent else pal.border,
                                            RoundedCornerShape(14.dp)),
                                        contentAlignment = Alignment.Center) {
                                        MIcon(icon, if (tab == i) pal.onAccent else pal.text, 23.dp)
                                    }
                                },
                                label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold) })
                        }
                    }
                }
                if (showRefreshDialog) {
                    AlertDialog(
                        onDismissRequest = { showRefreshDialog = false },
                        title = { Text(s.refreshTitle) },
                        text = {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(12.dp).clip(CircleShape)
                                        .background(Cyan))
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(s.configUpdate, fontWeight = FontWeight.ExtraBold)
                                        Text(if (configUpdate) s.configUpdateHint else s.noUpdates,
                                            fontSize = 12.sp)
                                    }
                                }
                                Spacer(Modifier.height(14.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(12.dp).clip(CircleShape)
                                        .background(Color(0xFFF97316)))
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(s.appUpdate + (appUpdate?.let { " · ${it.version}" } ?: ""),
                                            fontWeight = FontWeight.ExtraBold)
                                        Text(if (appUpdate != null) s.appUpdateHint else s.noUpdates,
                                            fontSize = 12.sp)
                                    }
                                }
                                if (configUpdate) {
                                    Spacer(Modifier.height(16.dp))
                                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                        .background(Cyan.copy(alpha = 0.16f))
                                        .clickable {
                                            showRefreshDialog = false
                                            refreshCountries(true)
                                        }.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        MIcon(MIconKind.REFRESH, Cyan, 20.dp)
                                        Spacer(Modifier.width(10.dp))
                                        Text(s.refreshNow, fontWeight = FontWeight.ExtraBold)
                                    }
                                }
                                if (appUpdate != null) {
                                    Spacer(Modifier.height(10.dp))
                                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFFF97316).copy(alpha = 0.16f))
                                        .clickable {
                                            val url = appUpdate!!.url
                                            showRefreshDialog = false
                                            openTelegramOrUrl(this@MainActivity, url)
                                        }.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        MIcon(MIconKind.UPDATE, Color(0xFFF97316), 20.dp)
                                        Spacer(Modifier.width(10.dp))
                                        Text(s.updateNow, fontWeight = FontWeight.ExtraBold)
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { showRefreshDialog = false }) { Text(s.ok) }
                        },
                    )
                }
                if (updateInfo != null) {
                    val info = updateInfo!!
                    AlertDialog(
                        onDismissRequest = { updateInfo = null },
                        title = { Text(s.updateTitle) },
                        text = { Text("${s.updateBody}\n${s.version} ${info.version}" +
                            if (info.notes.isNotBlank()) "\n${info.notes}" else "") },
                        confirmButton = {
                            TextButton(onClick = {
                                updateInfo = null
                                openTelegramOrUrl(this@MainActivity, info.url)
                            }) { Text(s.updateNow, fontWeight = FontWeight.ExtraBold) }
                        },
                        dismissButton = {
                            TextButton(onClick = { updateInfo = null }) { Text(s.later) }
                        },
                    )
                }
                if (premiumDialog) {
                    AlertDialog(
                        onDismissRequest = { premiumDialog = false },
                        title = { Text(s.premiumTitle) },
                        text = { Text(s.premiumBody) },
                        confirmButton = {
                            TextButton(onClick = { premiumDialog = false }) { Text(s.ok) }
                        },
                    )
                }
                if (showChannelPromo) {
                    ChannelPromoDialog(pal, s,
                        onLater = { showChannelPromo = false },
                        onJoin = {
                            showChannelPromo = false
                            prefs.edit().putLong("channel_promo_last_join",
                                System.currentTimeMillis()).apply()
                            scope.launch {
                                val url = withContext(Dispatchers.IO) {
                                    ConfigSource.loadAboutUrl(this@MainActivity) }
                                openTelegramOrUrl(this@MainActivity, url)
                            }
                        })
                }
            }
        }
        }
    }
}


/** Friendly channel invite shown after a manual disconnect (rate-limited
 *  by the caller). Gradient shield avatar, fade/scale-in animation. */
@Composable
private fun ChannelPromoDialog(pal: Palette, s: Strings,
    onLater: () -> Unit, onJoin: () -> Unit) {
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val anim by animateFloatAsState(if (entered) 1f else 0f, tween(320), label = "promoIn")
    Dialog(onDismissRequest = onLater) {
        Column(
            Modifier.fillMaxWidth()
                .graphicsLayer {
                    alpha = anim
                    val scale = 0.88f + 0.12f * anim
                    scaleX = scale; scaleY = scale
                }
                .clip(RoundedCornerShape(28.dp))
                .background(Brush.verticalGradient(listOf(
                    if (pal.dark) Color(0xFF0A2A5E) else Color(0xFFE8F6FF), pal.card)))
                .border(1.5.dp, pal.accent.copy(alpha = 0.55f), RoundedCornerShape(28.dp))
                .padding(horizontal = 24.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            // Channel avatar: the app icon itself (launcher mipmap).
            val promoCtx = androidx.compose.ui.platform.LocalContext.current
            val appIcon = remember {
                runCatching {
                    val d = promoCtx.getDrawable(R.mipmap.ic_launcher) ?: return@runCatching null
                    val bmp = android.graphics.Bitmap.createBitmap(288, 288,
                        android.graphics.Bitmap.Config.ARGB_8888)
                    val canvas = android.graphics.Canvas(bmp)
                    d.setBounds(0, 0, 288, 288); d.draw(canvas)
                    bmp.asImageBitmap()
                }.getOrNull()
            }
            if (appIcon != null) {
                Image(appIcon, contentDescription = null,
                    modifier = Modifier.size(96.dp).clip(CircleShape)
                        .border(2.dp, Cyan.copy(alpha = 0.8f), CircleShape))
            } else {
                Box(Modifier.size(96.dp).clip(CircleShape)
                    .background(Brush.linearGradient(listOf(
                        Color(0xFF051633), Color(0xFF0284C7), Cyan))),
                    contentAlignment = Alignment.Center) {
                    MIcon(MIconKind.SHIELD, Color.White, 56.dp)
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(s.channelPromoTitle, color = pal.text, fontSize = 21.sp,
                fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(s.channelPromoBody, color = pal.muted, fontSize = 15.sp,
                textAlign = TextAlign.Center)
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f).clip(RoundedCornerShape(50))
                    .background(pal.card)
                    .border(1.5.dp, pal.border, RoundedCornerShape(50))
                    .clickable { onLater() }
                    .padding(vertical = 13.dp), contentAlignment = Alignment.Center) {
                    Text(s.later, color = pal.text, fontSize = 15.sp,
                        fontWeight = FontWeight.Bold)
                }
                Row(Modifier.weight(1.25f).clip(RoundedCornerShape(50))
                    .background(Brush.linearGradient(listOf(Cyan, Color(0xFF0284C7))))
                    .clickable { onJoin() }
                    .padding(vertical = 13.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically) {
                    MIcon(MIconKind.SEND, Color.White, 18.dp)
                    Spacer(Modifier.width(7.dp))
                    Text(s.channelJoin, color = Color.White, fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

/** Clean circular top-bar icon button; spins while refreshing. */
@Composable
private fun TopIconBtn(pal: Palette, kind: MIconKind, spinning: Boolean, onClick: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "spin")
    val spin by transition.animateFloat(0f, 360f,
        infiniteRepeatable(tween(800, easing = LinearEasing), RepeatMode.Restart), label = "angle")
    Box(Modifier.size(46.dp).clip(CircleShape).background(pal.card)
        .border(1.dp, pal.border, CircleShape).clickable { onClick() },
        contentAlignment = Alignment.Center) {
        MIcon(kind, pal.text, 23.dp, Modifier.rotate(if (spinning) spin else 0f))
    }
}

/** Refresh button with update badges: cyan dot = config update,
 *  orange dot with "1" = app update. Both can show side by side. */
@Composable
private fun RefreshBtn(pal: Palette, spinning: Boolean, configUpdate: Boolean,
    appUpdate: Boolean, onClick: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "refreshSpin")
    val spin by transition.animateFloat(0f, 360f,
        infiniteRepeatable(tween(800, easing = LinearEasing), RepeatMode.Restart), label = "angle")
    val badgePulse by transition.animateFloat(0.75f, 1f,
        infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Reverse), label = "badge")
    Box(Modifier.size(46.dp)) {
        Box(Modifier.size(46.dp).clip(CircleShape).background(pal.card)
            .border(1.dp, pal.border, CircleShape).clickable { onClick() },
            contentAlignment = Alignment.Center) {
            MIcon(MIconKind.REFRESH, pal.text, 23.dp, Modifier.rotate(if (spinning) spin else 0f))
        }
        if (configUpdate || appUpdate) {
            Row(Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-3).dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                if (configUpdate) Box(Modifier.size(13.dp).scale(badgePulse)
                    .clip(CircleShape).background(Cyan)
                    .border(2.dp, pal.bgTop, CircleShape))
                if (appUpdate) Box(Modifier.size(16.dp).scale(badgePulse)
                    .clip(CircleShape).background(Color(0xFFF97316))
                    .border(2.dp, pal.bgTop, CircleShape),
                    contentAlignment = Alignment.Center) {
                    Text("1", color = Color.White, fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun HomeTab(pal: Palette, s: Strings, lang: Lang, vpn: VpnUiState,
    connected: Boolean, connecting: Boolean, elapsedSec: Long,
    upSpeed: Long, downSpeed: Long, totalUsed: Long,
    groups: List<CountryGroup>, effectiveCountry: String, ping: Long?,
    refreshing: Boolean, downHist: List<Long>, upHist: List<Long>,
    gaming: Boolean, onToggle: () -> Unit, onServers: () -> Unit, onGaming: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
    // Everything fits one screen: particle area flexes with available height.
    val compact = maxHeight < 640.dp
    val particleSize = minOf(maxWidth, (maxHeight - if (compact) 300.dp else 336.dp)
        .coerceIn(210.dp, 348.dp))
    Column(Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val statusText = when (vpn.status) {
            VpnStatus.CONNECTED -> s.connected
            VpnStatus.CONNECTING -> s.connecting
            VpnStatus.ERROR -> when (vpn.errorKey) {
                "noServers" -> s.errNoServers; "fetch" -> s.errFetch; else -> s.errGeneric }
            VpnStatus.DISCONNECTED -> s.disconnected
        }
        val statusColor = when (vpn.status) {
            VpnStatus.CONNECTED -> Green; VpnStatus.CONNECTING -> Cyan
            VpnStatus.ERROR -> Color(0xFFF87171); VpnStatus.DISCONNECTED -> pal.muted }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(22.dp).clip(CircleShape).background(statusColor),
                contentAlignment = Alignment.Center) {
                if (connected) MIcon(MIconKind.CHECK, Color.White, 13.dp)
                else Box(Modifier.size(7.dp).clip(CircleShape).background(Color.White))
            }
            Spacer(Modifier.width(8.dp))
            Text(statusText, color = pal.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(if (compact) 6.dp else 12.dp))
        Text(formatDuration(elapsedSec), color = pal.text,
            fontSize = if (compact) 38.sp else 46.sp,
            fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(if (compact) 4.dp else 8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MIcon(MIconKind.ARROW_UP, pal.muted, 13.dp); Spacer(Modifier.width(4.dp))
                    Text(s.upload, color = pal.muted, fontSize = 12.sp)
                }
                Text("${formatBytes(upSpeed)}/s", color = pal.text, fontSize = 19.sp,
                    fontWeight = FontWeight.Bold)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MIcon(MIconKind.ARROW_DOWN, pal.muted, 13.dp); Spacer(Modifier.width(4.dp))
                    Text(s.download, color = pal.muted, fontSize = 12.sp)
                }
                Text("${formatBytes(downSpeed)}/s", color = pal.text, fontSize = 19.sp,
                    fontWeight = FontWeight.Bold)
            }
        }
    }
        ParticlePowerButton(pal, s, connected, connecting, particleSize, onToggle)
        val group = groups.firstOrNull { it.code == effectiveCountry }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(pal.card)
            .border(1.dp, pal.border, RoundedCornerShape(50)).clickable { onServers() }
            .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (effectiveCountry.isBlank()) MIcon(MIconKind.SERVERS, pal.muted, 28.dp)
            else Text(flagEmoji(effectiveCountry), fontSize = 30.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(when {
                        refreshing && groups.isEmpty() -> s.loadingCountries
                        effectiveCountry.isBlank() -> s.auto
                        else -> countryName(effectiveCountry, lang, group?.label ?: "")
                    }, color = pal.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    if (group?.premium == true) {
                        Spacer(Modifier.width(7.dp))
                        MIcon(MIconKind.CROWN, Color(0xFFF59E0B), 19.dp)
                    }
                }
                Text("${group?.servers?.size ?: 0} ${s.serverCount} · ${s.tapToChoose}",
                    color = pal.muted, fontSize = 11.sp)
            }
            if (ping != null) {
                MIcon(MIconKind.SIGNAL, Green, 17.dp); Spacer(Modifier.width(5.dp))
                Text("$ping ms", color = Green, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
            }
            Text(if (lang == Lang.FA) "‹" else "›", color = pal.muted, fontSize = 26.sp,
                fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.clip(RoundedCornerShape(50))
                .background(if (gaming) pal.accent.copy(alpha = 0.16f) else pal.card)
                .border(1.dp, if (gaming) pal.accent else pal.border, RoundedCornerShape(50))
                .clickable { onGaming() }.padding(horizontal = 13.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically) {
                MIcon(MIconKind.GAMEPAD, if (gaming) pal.accent else pal.muted, 17.dp)
                Spacer(Modifier.width(6.dp))
                Text(s.gaming, color = pal.text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(7.dp))
                Box(Modifier.size(8.dp).clip(CircleShape)
                    .background(if (gaming) Green else pal.muted.copy(alpha = 0.45f)))
            }
            Text("${s.total}: ${formatBytes(totalUsed)}" +
                if (ping != null) "  ·  ${s.ping} $ping ms" else "",
                color = pal.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(pal.card)
            .border(1.dp, pal.border, RoundedCornerShape(20.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MIcon(MIconKind.CHART, pal.muted, 15.dp); Spacer(Modifier.width(5.dp))
                    Text(s.liveSpeed, color = pal.muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Text("${formatBytes(downSpeed)}/s · ${formatBytes(upSpeed)}/s",
                    color = pal.text, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(4.dp))
            SpeedGraph(Modifier.fillMaxWidth().height(if (compact) 40.dp else 52.dp),
                downHist, upHist, Cyan, LimeDeep, pal.border)
        }
        Spacer(Modifier.height(6.dp))
    }
    }
}

/** Animated particle ring around the big power button (reference design):
 *  gray dots when disconnected, glowing brand color when connected. */
@Composable
private fun ParticlePowerButton(pal: Palette, s: Strings, connected: Boolean,
    connecting: Boolean, ringSize: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "ring")
    val angle by transition.animateFloat(0f, 360f,
        infiniteRepeatable(tween(if (connecting) 3500 else 26000, easing = LinearEasing),
            RepeatMode.Restart), label = "ringAngle")
    val pulse by transition.animateFloat(0f, 1f,
        infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Reverse),
        label = "ringPulse")
    val ripple by transition.animateFloat(0f, 1f,
        infiniteRepeatable(tween(if (connecting) 1200 else 2200, easing = LinearEasing),
            RepeatMode.Restart), label = "ripple")
    val breathe by transition.animateFloat(1f, if (connected || connecting) 1.045f else 1.015f,
        infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Reverse),
        label = "breathe")
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(if (pressed) 0.93f else 1f,
        tween(140), label = "pressScale")
    val ringColor by animateColorAsState(when {
        connected -> if (pal.dark) Cyan else Lime
        connecting -> Cyan
        else -> pal.muted
    }, tween(600), label = "ringColor")
    Box(Modifier.size(ringSize), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f; val cy = size.height / 2f
            val baseR = size.minDimension * 0.385f
            val rnd = kotlin.random.Random(7)
            // soft glow disc behind button when active
            if (connected || connecting) {
                drawCircle(ringColor.copy(alpha = 0.13f + 0.08f * pulse),
                    radius = baseR * (0.76f + 0.05f * pulse), center = center)
                // expanding ripple rings
                for (k in 0 until 2) {
                    val phase = (ripple + k * 0.5f) % 1f
                    drawCircle(ringColor.copy(alpha = (1f - phase) * 0.38f),
                        radius = baseR * (0.52f + phase * 0.62f), center = center,
                        style = Stroke(width = (2.6f - phase * 1.6f) * density))
                }
            }
            for (ring in 0 until 4) {
                val ringR = baseR * (0.86f + ring * 0.105f)
                val count = 90 + ring * 28
                val dir = if (ring % 2 == 0) 1f else -0.65f
                val rot = Math.toRadians((angle * dir + ring * 37).toDouble())
                for (i in 0 until count) {
                    val jitter = (rnd.nextFloat() - 0.5f) * 0.16f
                    val a = rot + i * 2 * Math.PI / count + jitter * 0.35
                    val wave = sin(a * 3 + Math.toRadians(angle.toDouble()) * 2) *
                        size.minDimension * 0.012f * (if (connected || connecting) 1f else 0.35f)
                    val r = ringR + jitter * size.minDimension * 0.045f + wave.toFloat()
                    val fade = 1f - ring * 0.20f
                    val alpha = (if (connected || connecting) 0.75f else 0.42f) * fade *
                        (0.45f + rnd.nextFloat() * 0.55f)
                    drawCircle(ringColor.copy(alpha = alpha.coerceIn(0f, 1f)),
                        radius = (1.1f + rnd.nextFloat() * 1.9f) * density * 0.62f,
                        center = Offset(cx + (r * cos(a)).toFloat(), cy + (r * sin(a)).toFloat()))
                }
            }
        }
        val btnTop by animateColorAsState(when {
            connected && !pal.dark -> Color(0xFFD9F45C)
            connected -> Color(0xFF38E1F8)
            connecting -> Color(0xFF155E9E)
            pal.dark -> Color(0xFF1E3A5F)
            else -> Color(0xFFF3F4F6)
        }, tween(650), label = "btnTop")
        val btnBottom by animateColorAsState(when {
            connected && !pal.dark -> Lime
            connected -> Color(0xFF0284C7)
            connecting -> Color(0xFF0A2A5E)
            pal.dark -> Color(0xFF0A2A5E)
            else -> Color(0xFFD1D5DB)
        }, tween(650), label = "btnBottom")
        val btnColors = listOf(btnTop, btnBottom)
        val iconColor = when {
            connected && !pal.dark -> Color(0xFF1A2E05)
            !connected && !connecting && !pal.dark -> Color(0xFF6B7280)
            else -> Color.White
        }
        Box(Modifier.size(ringSize * 0.48f).scale(breathe * pressScale).clip(CircleShape)
            .background(Brush.radialGradient(btnColors))
            .border(1.5.dp, ringColor.copy(alpha = 0.55f), CircleShape)
            .clickable(interactionSource = interaction, indication = null) { onClick() },
            contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(Modifier.size(ringSize * 0.17f)) {
                    val stroke = 6.5.dp.toPx()
                    drawArc(iconColor, -55f, 290f, false,
                        topLeft = Offset(stroke / 2, stroke / 2),
                        size = Size(size.width - stroke, size.height - stroke),
                        style = Stroke(width = stroke, cap = StrokeCap.Round))
                    drawLine(iconColor, Offset(size.width / 2, 2.dp.toPx()),
                        Offset(size.width / 2, size.height * 0.42f),
                        strokeWidth = stroke, cap = StrokeCap.Round)
                }
                Spacer(Modifier.height(5.dp))
                Text(if (connected || connecting) s.disconnect else s.connect,
                    color = iconColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ServersTab(pal: Palette, s: Strings, lang: Lang, groups: List<CountryGroup>,
    effectiveCountry: String, favorites: Set<String>, pings: Map<String, Long?>,
    pinging: Boolean, connected: Boolean, speedTesting: Boolean, speedResult: String?,
    refreshing: Boolean, onSelect: (String) -> Unit, onConnect: (String) -> Unit,
    onFavorite: (String) -> Unit, onPingAll: () -> Unit, onFastest: () -> Unit,
    onSpeedTest: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Text(s.servers, color = pal.text, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionChip(pal, MIconKind.SIGNAL, if (pinging) s.testing else s.pingAll, Modifier.weight(1f)) { onPingAll() }
            ActionChip(pal, MIconKind.BOLT, s.fastest, Modifier.weight(1f)) { onFastest() }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ActionChip(pal, MIconKind.GAUGE, if (speedTesting) s.testing else s.speedTest, Modifier.weight(1f)) { onSpeedTest() }
            if (speedResult != null) {
                Spacer(Modifier.width(10.dp))
                Text(speedResult, color = pal.accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(14.dp))
        if (groups.isEmpty()) {
            Text(if (refreshing) s.loadingCountries else s.noCountries, color = pal.muted, fontSize = 15.sp)
        }
        val favGroups = groups.filter { it.code in favorites }
        val otherGroups = groups.filter { it.code !in favorites }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (favGroups.isNotEmpty()) {
                item { Row(verticalAlignment = Alignment.CenterVertically) {
                    MIcon(MIconKind.STAR, Color(0xFFF59E0B), 16.dp); Spacer(Modifier.width(6.dp))
                    Text(s.favorites, color = pal.muted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                } }
                items(favGroups) { g -> ServerRow(pal, s, lang, g, g.code == effectiveCountry,
                    true, pings[g.code], connected, onSelect, onConnect, onFavorite) }
                item { Spacer(Modifier.height(4.dp)) }
            }
            items(otherGroups) { g -> ServerRow(pal, s, lang, g, g.code == effectiveCountry,
                false, pings[g.code], connected, onSelect, onConnect, onFavorite) }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun ActionChip(pal: Palette, icon: MIconKind, label: String, modifier: Modifier, onClick: () -> Unit) {
    Row(modifier.clip(RoundedCornerShape(50)).background(pal.card)
        .border(1.dp, pal.border, RoundedCornerShape(50)).clickable { onClick() }
        .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        MIcon(icon, pal.accent, 18.dp); Spacer(Modifier.width(7.dp))
        Text(label, color = pal.text, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ServerRow(pal: Palette, s: Strings, lang: Lang, group: CountryGroup,
    selected: Boolean, favorite: Boolean, ping: Long?, connected: Boolean,
    onSelect: (String) -> Unit, onConnect: (String) -> Unit, onFavorite: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
        .background(if (selected) pal.accent.copy(alpha = 0.16f) else pal.card)
        .border(if (selected) 1.5.dp else 1.dp,
            if (selected) pal.accent else pal.border, RoundedCornerShape(20.dp))
        .clickable { onSelect(group.code) }
        .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (group.code.isBlank()) MIcon(MIconKind.SERVERS, pal.muted, 30.dp)
        else Text(group.flag, fontSize = 32.sp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(countryName(group.code, lang, group.label),
                    color = pal.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                if (group.premium) {
                    Spacer(Modifier.width(7.dp))
                    MIcon(MIconKind.CROWN, Color(0xFFF59E0B), 18.dp)
                    Spacer(Modifier.width(4.dp))
                    Text(s.premium, color = Color(0xFFF59E0B), fontSize = 12.sp,
                        fontWeight = FontWeight.Bold)
                }
            }
            Text("${group.servers.size} ${s.serverCount}" + if (selected) " · ${s.selected}" else "",
                color = pal.muted, fontSize = 11.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            MIcon(MIconKind.SIGNAL, if (ping != null) Green else pal.muted, 16.dp)
            Spacer(Modifier.width(4.dp))
            Text(ping?.let { "$it ms" } ?: "— ms",
                color = if (ping != null) Green else pal.muted, fontSize = 13.sp,
                fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(2.dp))
        Box(Modifier.clip(CircleShape).clickable { onFavorite(group.code) }.padding(7.dp)) {
            MIcon(if (favorite) MIconKind.STAR else MIconKind.STAR_OUTLINE,
                if (favorite) Color(0xFFF59E0B) else pal.muted, 21.dp)
        }
        Box(Modifier.clip(RoundedCornerShape(50)).background(pal.accent)
            .clickable { onConnect(group.code) }
            .padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
            if (group.premium) MIcon(MIconKind.LOCK, pal.onAccent, 17.dp)
            else Text(s.connect, color = pal.onAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

private data class AppInfo(val name: String, val pkg: String,
    val icon: androidx.compose.ui.graphics.ImageBitmap?)

@Composable
private fun SettingsTab(pal: Palette, s: Strings, lang: Lang, themePref: String,
    splitMode: String, splitApps: Set<String>, gaming: Boolean, sound: Boolean,
    checkingUpdate: Boolean, updateMsg: String?, onCheckUpdate: () -> Unit,
    onGaming: (Boolean) -> Unit, onSound: (Boolean) -> Unit,
    onLang: (Lang) -> Unit, onTheme: (String) -> Unit,
    onSplit: (String, Set<String>) -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp).verticalScroll(rememberScrollState())) {
        Text(s.settings, color = pal.text, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(18.dp))
        Text(s.theme, color = pal.muted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Triple("light", MIconKind.SUN, s.themeLight),
                Triple("dark", MIconKind.MOON, s.themeDark),
                Triple("system", MIconKind.HALF, s.themeSystem)).forEach { (value, icon, label) ->
                val sel = themePref == value
                Box(Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                    .background(if (sel) pal.accent.copy(alpha = 0.2f) else pal.card)
                    .border(if (sel) 1.5.dp else 1.dp, if (sel) pal.accent else pal.border,
                        RoundedCornerShape(16.dp))
                    .clickable { onTheme(value) }.padding(vertical = 13.dp),
                    contentAlignment = Alignment.Center) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MIcon(icon, if (sel) pal.accent else pal.muted, 18.dp)
                        Spacer(Modifier.width(7.dp))
                        Text(label, color = pal.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        Text(s.language, color = pal.muted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Lang.FA to "فارسی", Lang.EN to "English", Lang.RU to "Русский").forEach { (value, label) ->
                val sel = lang == value
                Box(Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                    .background(if (sel) pal.accent.copy(alpha = 0.2f) else pal.card)
                    .border(if (sel) 1.5.dp else 1.dp, if (sel) pal.accent else pal.border,
                        RoundedCornerShape(16.dp))
                    .clickable { onLang(value) }.padding(vertical = 13.dp),
                    contentAlignment = Alignment.Center) {
                    Text(label, color = pal.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(Modifier.height(26.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(pal.card)
            .border(1.dp, pal.border, RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            MIcon(MIconKind.GAMEPAD, pal.accent, 26.dp); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(s.gaming, color = pal.text, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                Text(s.gamingHint, color = pal.muted, fontSize = 12.sp)
            }
            Switch(checked = gaming, onCheckedChange = onGaming)
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(pal.card)
            .border(1.dp, pal.border, RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            MIcon(MIconKind.VOLUME, pal.accent, 26.dp); Spacer(Modifier.width(12.dp))
            Text(s.sound, color = pal.text, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f))
            Switch(checked = sound, onCheckedChange = onSound)
        }
        Spacer(Modifier.height(26.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            MIcon(MIconKind.APPS, pal.accent, 22.dp); Spacer(Modifier.width(8.dp))
            Text(s.apps, color = pal.text, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
        }
        Spacer(Modifier.height(4.dp))
        Text(s.appsHint, color = pal.muted, fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(SplitTunnel.MODE_ALL to s.splitAll,
                SplitTunnel.MODE_ONLY to s.splitOnly,
                SplitTunnel.MODE_EXCEPT to s.splitExcept).forEach { (value, label) ->
                val sel = splitMode == value
                Box(Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                    .background(if (sel) pal.accent.copy(alpha = 0.2f) else pal.card)
                    .border(if (sel) 1.5.dp else 1.dp, if (sel) pal.accent else pal.border,
                        RoundedCornerShape(16.dp))
                    .clickable { onSplit(value, splitApps) }.padding(horizontal = 6.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center) {
                    Text(label, color = pal.text, fontSize = 12.sp,
                        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }
            }
        }
        if (splitMode != SplitTunnel.MODE_ALL) {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            var appList by remember { mutableStateOf<List<AppInfo>?>(null) }
            var query by remember { mutableStateOf("") }
            LaunchedEffect(Unit) {
                appList = withContext(Dispatchers.IO) { loadUserApps(ctx) }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(value = query, onValueChange = { query = it },
                placeholder = { Text(s.searchApps) }, singleLine = true,
                modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            Text(s.applyNote, color = pal.muted, fontSize = 11.sp)
            Spacer(Modifier.height(8.dp))
            val list = appList
            if (list == null) {
                Text(s.loadingApps, color = pal.muted, fontSize = 14.sp)
            } else {
                val shown = list.filter {
                    query.isBlank() || it.name.contains(query, true) ||
                        it.pkg.contains(query, true)
                }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                    .background(pal.card).border(1.dp, pal.border, RoundedCornerShape(20.dp))) {
                    shown.forEach { app ->
                        val checked = app.pkg in splitApps
                        Row(Modifier.fillMaxWidth()
                            .clickable {
                                onSplit(splitMode,
                                    if (checked) splitApps - app.pkg else splitApps + app.pkg)
                            }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            if (app.icon != null) Image(app.icon, contentDescription = null,
                                modifier = Modifier.size(38.dp))
                            else MIcon(MIconKind.PHONE, pal.muted, 34.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(app.name, color = pal.text, fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold)
                                Text(app.pkg, color = pal.muted, fontSize = 11.sp)
                            }
                            Checkbox(checked = checked, onCheckedChange = {
                                onSplit(splitMode,
                                    if (checked) splitApps - app.pkg else splitApps + app.pkg)
                            })
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(26.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(pal.card)
            .border(1.dp, pal.border, RoundedCornerShape(20.dp))
            .clickable { onCheckUpdate() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            MIcon(MIconKind.UPDATE, pal.accent, 26.dp); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(s.checkUpdate, color = pal.text, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                Text(updateMsg ?: "${s.version} $APP_VERSION", color = pal.muted, fontSize = 12.sp)
            }
            if (checkingUpdate) Text(s.checkingUpdate, color = pal.accent, fontSize = 12.sp,
                fontWeight = FontWeight.Bold)
            else Text(if (lang == Lang.FA) "‹" else "›", color = pal.muted, fontSize = 24.sp,
                fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(16.dp))
        val aboutCtx = androidx.compose.ui.platform.LocalContext.current
        var showAbout by remember { mutableStateOf(false) }
        var channelUrl by remember { mutableStateOf(ConfigSource.DEFAULT_CHANNEL_URL) }
        LaunchedEffect(Unit) {
            channelUrl = withContext(Dispatchers.IO) { ConfigSource.loadAboutUrl(aboutCtx) }
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(Brush.verticalGradient(listOf(pal.accent.copy(alpha = 0.22f), pal.card)))
            .border(2.dp, pal.accent, RoundedCornerShape(20.dp))
            .clickable { showAbout = true }.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            MIcon(MIconKind.SHIELD, pal.accent, 44.dp)
            Text("Mardin VPN", color = pal.text, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
            Text("${s.version} $APP_VERSION", color = pal.muted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text("${s.about}  ›", color = pal.accent, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
        }
        Spacer(Modifier.height(20.dp))
        if (showAbout) {
            AlertDialog(
                onDismissRequest = { showAbout = false },
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()) {
                        MIcon(MIconKind.SHIELD, pal.accent, 48.dp)
                        Text("Mardin VPN", fontWeight = FontWeight.ExtraBold, fontSize = 21.sp)
                        Text("${s.version} $APP_VERSION", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                },
                text = { Text(s.aboutBody, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
                confirmButton = {
                    TextButton(onClick = {
                        openTelegramOrUrl(aboutCtx, channelUrl)
                    }) { Row(verticalAlignment = Alignment.CenterVertically) {
                            MIcon(MIconKind.SEND, pal.accent, 18.dp); Spacer(Modifier.width(6.dp))
                            Text(s.telegramChannel, fontWeight = FontWeight.ExtraBold)
                        } }
                },
                dismissButton = {
                    TextButton(onClick = { showAbout = false }) { Text(s.ok) }
                },
            )
        }
    }
}

/**
 * Open a t.me link in the Telegram app directly (not Chrome):
 * t.me/<channel> -> tg://resolve?domain=<channel>,
 * t.me/+<invite> -> tg://join?invite=<invite>,
 * bare https://t.me/ placeholder -> just launch Telegram.
 * Falls back to the https URL when Telegram is not installed.
 * Non-Telegram URLs open normally.
 */
fun openTelegramOrUrl(context: android.content.Context, rawUrl: String) {
    // Allowlist only: https://t.me/<channel> (or telegram.me). Anything
    // else is ignored, so a remote file can never make the app open an
    // arbitrary site, file, or app scheme.
    val url = rawUrl.trim()
    val uri = runCatching { android.net.Uri.parse(url) }.getOrNull() ?: return
    val host = uri.host?.lowercase()?.removePrefix("www.")
    if (uri.scheme != "https" || (host != "t.me" && host != "telegram.me")) return
    fun tryStart(intent: Intent): Boolean = runCatching {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent); true
    }.getOrDefault(false)
    fun openHttps(): Boolean = tryStart(Intent(Intent.ACTION_VIEW, uri))
    val segment = uri.pathSegments.firstOrNull()?.trim().orEmpty()
    val safe = Regex("[A-Za-z0-9_+.-]{1,128}")
    val tgUri = when {
        segment.startsWith("+") && segment.drop(1).matches(safe) ->
            "tg://join?invite=" + android.net.Uri.encode(segment.drop(1))
        segment == "joinchat" && uri.pathSegments.size > 1 &&
            uri.pathSegments[1].matches(safe) ->
            "tg://join?invite=" + android.net.Uri.encode(uri.pathSegments[1])
        segment.removePrefix("@").matches(safe) && segment.isNotBlank() ->
            "tg://resolve?domain=" + android.net.Uri.encode(segment.removePrefix("@"))
        else -> null
    }
    if (tgUri == null) {
        val launch = context.packageManager
            .getLaunchIntentForPackage("org.telegram.messenger")
        if (launch != null && tryStart(launch)) return
        openHttps(); return
    }
    if (tryStart(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(tgUri))
            .setPackage("org.telegram.messenger"))) return
    if (tryStart(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(tgUri)))) return
    openHttps()
}

private fun tcpPingMs(host: String, port: Int): Long? = runCatching {
    val start = System.currentTimeMillis()
    java.net.Socket().use { it.connect(java.net.InetSocketAddress(host, port), 2500) }
    System.currentTimeMillis() - start
}.getOrNull()

/** Download ~5 MB and return Mbps, or null on failure. Runs through the VPN when connected. */
private fun speedTestMbps(): Double? = runCatching {
    val url = java.net.URL("https://speed.cloudflare.com/__down?bytes=5000000")
    val conn = url.openConnection() as java.net.HttpURLConnection
    conn.connectTimeout = 10000; conn.readTimeout = 20000
    conn.setRequestProperty("User-Agent", "Mardin/0.4")
    val start = System.currentTimeMillis()
    var total = 0L
    conn.inputStream.use { input ->
        val buf = ByteArray(65536)
        while (true) { val n = input.read(buf); if (n < 0) break; total += n }
    }
    val sec = (System.currentTimeMillis() - start) / 1000.0
    if (total < 100_000 || sec <= 0) null else total * 8.0 / sec / 1_000_000.0
}.getOrNull()

private fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "%.1f KB".format(Locale.US, bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(Locale.US, bytes / 1048576.0)
    else -> "%.2f GB".format(Locale.US, bytes / 1073741824.0)
}

private fun formatDuration(sec: Long): String {
    val h = sec / 3600; val m = (sec % 3600) / 60; val s = sec % 60
    return "%02d:%02d:%02d".format(Locale.US, h, m, s)
}

/** Installed user apps (with launcher icon), sorted by name. */
private fun loadUserApps(context: android.content.Context): List<AppInfo> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val resolved = runCatching { pm.queryIntentActivities(intent, 0) }
        .getOrDefault(emptyList())
    return resolved.mapNotNull { ri ->
        val pkg = ri.activityInfo.packageName
        if (pkg == context.packageName) return@mapNotNull null
        val name = ri.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
        val icon = runCatching {
            val d = ri.loadIcon(pm)
            val bmp = android.graphics.Bitmap.createBitmap(96, 96,
                android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            d.setBounds(0, 0, 96, 96); d.draw(canvas)
            bmp.asImageBitmap()
        }.getOrNull()
        AppInfo(name, pkg, icon)
    }.distinctBy { it.pkg }.sortedBy { it.name.lowercase() }
}

/** Live speed area chart: download cyan, upload lime, last ~60 samples. */
@Composable
fun SpeedGraph(modifier: Modifier, down: List<Long>, up: List<Long>,
               downColor: Color, upColor: Color, gridColor: Color) {
    Canvas(modifier) {
        val maxV = max(1024L, max(down.maxOrNull() ?: 0, up.maxOrNull() ?: 0)).toFloat()
        for (i in 1..3) {
            val y = size.height * i / 4f
            drawLine(gridColor.copy(alpha = 0.35f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        }
        fun series(values: List<Long>, color: Color) {
            if (values.size < 2) return
            val stepX = size.width / 59f
            val startX = size.width - stepX * (values.size - 1)
            fun pt(i: Int) = Offset(startX + stepX * i,
                size.height - (values[i] / maxV) * (size.height * 0.92f) - 2f)
            val line = Path().apply {
                moveTo(pt(0).x, pt(0).y)
                for (i in 1 until values.size) {
                    val p = pt(i); val prev = pt(i - 1)
                    quadraticBezierTo(prev.x, prev.y, (prev.x + p.x) / 2f, (prev.y + p.y) / 2f)
                }
                lineTo(pt(values.size - 1).x, pt(values.size - 1).y)
            }
            val area = Path().apply {
                addPath(line)
                lineTo(pt(values.size - 1).x, size.height)
                lineTo(pt(0).x, size.height); close()
            }
            drawPath(area, color.copy(alpha = 0.18f))
            drawPath(line, color, style = Stroke(width = 2.4f, cap = StrokeCap.Round))
            drawCircle(color, radius = 3.4f, center = pt(values.size - 1))
        }
        series(up, upColor)
        series(down, downColor)
    }
}
