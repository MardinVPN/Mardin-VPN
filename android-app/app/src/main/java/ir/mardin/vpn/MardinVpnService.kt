package ir.mardin.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.ServiceInfo
import android.net.TrafficStats
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.Process
import android.util.Log
import io.nekohasekai.libbox.CommandServer
import io.nekohasekai.libbox.CommandServerHandler
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.libbox.OverrideOptions
import io.nekohasekai.libbox.RoutePrefix
import io.nekohasekai.libbox.RoutePrefixIterator
import io.nekohasekai.libbox.SetupOptions
import io.nekohasekai.libbox.StringIterator
import io.nekohasekai.libbox.SystemProxyStatus
import io.nekohasekai.libbox.TunOptions
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

enum class VpnStatus { DISCONNECTED, CONNECTING, CONNECTED, ERROR }

data class VpnUiState(
    val status: VpnStatus = VpnStatus.DISCONNECTED,
    val countryCode: String = "",
    val pingMs: Long? = null,
    val errorKey: String? = null, // "noServers" | "fetch" | "generic"
)

object VpnState {
    val flow = MutableStateFlow(VpnUiState())
}

class MardinVpnService : VpnService(), CommandServerHandler {

    private var commandServer: CommandServer? = null
    private var tunFd: ParcelFileDescriptor? = null
    @Volatile private var running = false
    private var statsThread: Thread? = null
    private var sessionStartRx = 0L
    private var sessionStartTx = 0L
    private var sessionStartTime = 0L

    override fun onCreate() {
        super.onCreate()
        instance = this
        Sounds.preload(this)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISCONNECT -> {
                disconnect()
                return START_NOT_STICKY
            }
            else -> {
                val country = intent?.getStringExtra(EXTRA_COUNTRY) ?: ""
                startForegroundCompat(buildNotification("Mardin", "…"))
                if (!running) {
                    running = true
                    Thread { connect(country) }.start()
                }
                return START_STICKY
            }
        }
    }

    private fun connect(country: String) {
        VpnState.flow.value = VpnUiState(VpnStatus.CONNECTING, countryCode = country)
        Sounds.connecting(this)
        try {
            val bundle = ConfigSource.load(this)
            val candidates = (when {
                country.isBlank() || country == ConfigSource.AI_COUNTRY ->
                    bundle.owner.flatMap { it.servers }
                else -> bundle.owner.firstOrNull { it.code == country }?.servers.orEmpty()
            }).filter { !it.premium }
            if (candidates.isEmpty()) {
                fail("noServers"); return
            }
            // Quick TCP ping for display + ordering (UDP protocols like Hysteria2 may not answer).
            val pinged = pingAll(candidates)
            val sorted = candidates.sortedBy { pinged[it.raw] ?: Long.MAX_VALUE }
            val bestPing = pinged.values.minOrNull()
            val displayCountry = country.takeIf { it.isNotBlank() && it != ConfigSource.AI_COUNTRY } ?: run {
                sorted.firstOrNull { pinged[it.raw] != null }?.countryCode
                    ?: sorted.firstOrNull()?.countryCode ?: ""
            }
            val config = SingBoxConfig.build(sorted) ?: run { fail("noServers"); return }

            ensureLibboxSetup()
            DefaultNetworkMonitor.start(this)
            val server = commandServer ?: Libbox.newCommandServer(this, PlatformInterfaceImpl(this, this))
                .also { commandServer = it }
            server.startOrReloadService(config, OverrideOptions())

            sessionStartRx = TrafficStats.getUidRxBytes(Process.myUid()).coerceAtLeast(0)
            sessionStartTx = TrafficStats.getUidTxBytes(Process.myUid()).coerceAtLeast(0)
            sessionStartTime = System.currentTimeMillis()
            VpnState.flow.value = VpnUiState(VpnStatus.CONNECTED, displayCountry, bestPing)
            Sounds.connected(this)
            refreshTile()
            updateNotification("Mardin ✓", flagEmoji(displayCountry))
            startStatsLoop(displayCountry)
        } catch (e: Throwable) {
            Log.e(TAG, "connect failed", e)
            fail("generic")
        }
    }

    private fun fail(errorKey: String) {
        running = false
        VpnState.flow.value = VpnUiState(VpnStatus.ERROR, errorKey = errorKey)
        runCatching { commandServer?.closeService() }
        closeTun()
        DefaultNetworkMonitor.stop()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun disconnect() {
        val wasActive = VpnState.flow.value.status == VpnStatus.CONNECTED ||
            VpnState.flow.value.status == VpnStatus.CONNECTING
        running = false
        if (wasActive) Sounds.disconnected(this)
        statsThread?.interrupt()
        Thread {
            runCatching { commandServer?.closeService() }
            closeTun()
            DefaultNetworkMonitor.stop()
        }.start()
        VpnState.flow.value = VpnUiState(VpnStatus.DISCONNECTED)
        refreshTile()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onRevoke() {
        disconnect()
        super.onRevoke()
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    // ---- libbox platform: TUN ----

    internal fun openTun(options: TunOptions): Int {
        if (prepare(this) != null) error("missing VPN permission")
        val builder = Builder().setSession("Mardin").setMtu(options.mtu)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) builder.setMetered(false)
        DefaultNetworkMonitor.defaultNetwork?.let {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                builder.setUnderlyingNetworks(arrayOf(it))
            }
        }
        val inet4 = options.inet4Address.toPrefixes()
        val inet6 = options.inet6Address.toPrefixes()
        for (address in inet4 + inet6) builder.addAddress(address.address(), address.prefix())
        if (options.autoRoute) {
            if (options.dnsMode?.value != Libbox.DNSModeDisabled) {
                runCatching { options.dnsServerAddress.toList() }.getOrDefault(emptyList())
                    .forEach { runCatching { builder.addDnsServer(it) } }
            }
            val routes = options.inet4RouteRange.toPrefixes() + options.inet6RouteRange.toPrefixes()
            if (routes.isEmpty()) {
                if (inet4.isNotEmpty()) builder.addRoute("0.0.0.0", 0)
                if (inet6.isNotEmpty()) builder.addRoute("::", 0)
            } else {
                for (route in routes) builder.addRoute(route.address(), route.prefix())
            }
            // Per-app split tunneling (Settings > Apps).
            // e.g. Telegram via VPN, banking app direct.
            val splitMode = SplitTunnel.mode(this)
            val splitApps = SplitTunnel.apps(this)
            when {
                splitMode == SplitTunnel.MODE_ONLY && splitApps.isNotEmpty() -> {
                    // Only selected apps enter the tunnel; everything else
                    // (including Mardin itself) stays direct automatically.
                    // addAllowed/addDisallowed cannot be mixed.
                    splitApps.forEach { runCatching { builder.addAllowedApplication(it) } }
                }
                splitMode == SplitTunnel.MODE_EXCEPT -> {
                    runCatching { builder.addDisallowedApplication(packageName) }
                    splitApps.forEach { runCatching { builder.addDisallowedApplication(it) } }
                    options.excludePackage.toList().forEach {
                        runCatching { builder.addDisallowedApplication(it) }
                    }
                }
                else -> {
                    // Our own traffic (core sockets, config fetch) stays out.
                    runCatching { builder.addDisallowedApplication(packageName) }
                    options.excludePackage.toList().forEach {
                        runCatching { builder.addDisallowedApplication(it) }
                    }
                }
            }
        }
        val pfd = builder.establish() ?: error("VPN not prepared or revoked")
        val previous = tunFd
        tunFd = pfd
        runCatching { previous?.close() }
        return pfd.fd
    }

    private fun closeTun() {
        val fd = tunFd
        tunFd = null
        runCatching { fd?.close() }
    }

    private fun RoutePrefixIterator?.toPrefixes(): List<RoutePrefix> {
        if (this == null) return emptyList()
        val result = mutableListOf<RoutePrefix>()
        while (hasNext()) result.add(next())
        return result
    }

    private fun StringIterator?.toList(): List<String> {
        if (this == null) return emptyList()
        val result = mutableListOf<String>()
        while (hasNext()) result.add(next())
        return result
    }

    // ---- CommandServerHandler ----

    override fun serviceStop() { disconnect() }
    override fun serviceReload() {}
    override fun getSystemProxyStatus(): SystemProxyStatus =
        SystemProxyStatus().apply { available = false; enabled = false }
    override fun setSystemProxyEnabled(isEnabled: Boolean) {}
    override fun triggerNativeCrash() {}
    override fun writeDebugMessage(message: String?) { Log.d("sing-box", message ?: "") }
    override fun connectSSHAgent(): Int = -1

    // ---- helpers ----

    private fun ensureLibboxSetup() {
        if (libboxReady) return
        synchronized(libboxLock) {
            if (libboxReady) return
            val base = File(filesDir, "sing-box").apply { mkdirs() }
            val working = File(base, "working").apply { mkdirs() }
            val temp = File(cacheDir, "sing-box").apply { mkdirs() }
            runCatching { Libbox.setLocale(Locale.getDefault().toLanguageTag()) }
            Libbox.setup(SetupOptions().apply {
                basePath = base.path
                workingPath = working.path
                tempPath = temp.path
                fixAndroidStack = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ||
                    (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0)
                logMaxLines = 3000
                debug = false
                crashReportSource = "Mardin"
                appVersion = "2"
                appMarketingVersion = "0.5.0"
                oomKillerEnabled = false
                oomKillerDisabled = true
            })
            libboxReady = true
            Log.i(TAG, "libbox ${Libbox.version()} ready")
        }
    }

    private fun pingAll(candidates: List<ServerEntry>): Map<String, Long> {
        val pool = Executors.newFixedThreadPool(minOf(8, candidates.size.coerceAtLeast(1)))
        val futures = candidates.map { server ->
            server.raw to pool.submit<Long?> {
                runCatching {
                    val start = System.currentTimeMillis()
                    Socket().use { it.connect(InetSocketAddress(server.host, server.port), 2500) }
                    System.currentTimeMillis() - start
                }.getOrNull()
            }
        }
        val result = mutableMapOf<String, Long>()
        for ((raw, future) in futures) {
            runCatching { future.get(3, TimeUnit.SECONDS) }.getOrNull()?.let { result[raw] = it }
        }
        pool.shutdownNow()
        return result
    }

    private fun uidBytes(): Long {
        val uid = Process.myUid()
        val rx = TrafficStats.getUidRxBytes(uid)
        val tx = TrafficStats.getUidTxBytes(uid)
        return (if (rx < 0) 0 else rx) + (if (tx < 0) 0 else tx)
    }

    private fun startStatsLoop(country: String) {
        statsThread?.interrupt()
        statsThread = Thread {
            val uid = Process.myUid()
            var lastRx = TrafficStats.getUidRxBytes(uid).coerceAtLeast(0)
            var lastTx = TrafficStats.getUidTxBytes(uid).coerceAtLeast(0)
            var tick = 0
            while (running && !Thread.currentThread().isInterrupted) {
                try { Thread.sleep(1000) } catch (_: InterruptedException) { break }
                // Throttle shade updates to every 3s: re-posting every second
                // can keep a heads-up banner pinned over the screen on some
                // OEM skins (Xiaomi). Speeds shown are per-second of last tick.
                if (++tick % 3 != 0) {
                    lastRx = TrafficStats.getUidRxBytes(uid).coerceAtLeast(0)
                    lastTx = TrafficStats.getUidTxBytes(uid).coerceAtLeast(0)
                    continue
                }
                val nowRx = TrafficStats.getUidRxBytes(uid).coerceAtLeast(0)
                val nowTx = TrafficStats.getUidTxBytes(uid).coerceAtLeast(0)
                val down = (nowRx - lastRx).coerceAtLeast(0)
                val up = (nowTx - lastTx).coerceAtLeast(0)
                val used = (nowRx - sessionStartRx).coerceAtLeast(0) +
                    (nowTx - sessionStartTx).coerceAtLeast(0)
                val elapsed = (System.currentTimeMillis() - sessionStartTime) / 1000
                lastRx = nowRx; lastTx = nowTx
                val lang = when (getSharedPreferences("mardin", MODE_PRIVATE)
                    .getString("lang", "fa")) {
                    "en" -> Lang.EN; "ru" -> Lang.RU; else -> Lang.FA
                }
                updateNotification(
                    "Mardin ✓ ${flagEmoji(country)} ${countryName(country, lang)}",
                    "↓ ${fmtBytes(down)}/s  ↑ ${fmtBytes(up)}/s  •  " +
                        "%02d:%02d:%02d".format(Locale.US, elapsed / 3600,
                            (elapsed % 3600) / 60, elapsed % 60) +
                        "  •  ${fmtBytes(used)}",
                )
            }
        }.apply { isDaemon = true; start() }
    }

    private fun fmtBytes(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "%.1f KB".format(Locale.US, bytes / 1024.0)
        bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(Locale.US, bytes / 1048576.0)
        else -> "%.2f GB".format(Locale.US, bytes / 1073741824.0)
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        // Old channel id may exist on the phone with raised importance
        // (channel importance is immutable once created) causing heads-up
        // banners. Drop it and use a fresh LOW channel: visible in the
        // shade at the top, never a popup over the screen.
        runCatching { manager.deleteNotificationChannel("mardin-vpn") }
        val channel = NotificationChannel(
            CHANNEL, "Mardin VPN", NotificationManager.IMPORTANCE_LOW)
        channel.setShowBadge(false)
        channel.enableVibration(false)
        channel.setSound(null, null)
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(title: String, text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, MardinVpnService::class.java).setAction(ACTION_DISCONNECT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setShowWhen(false)
            .addAction(Notification.Action.Builder(null, disconnectLabel(), stopIntent).build())
            .build()
    }

    private fun disconnectLabel(): String {
        val lang = when (getSharedPreferences("mardin", MODE_PRIVATE)
            .getString("lang", "fa")) {
            "en" -> Lang.EN; "ru" -> Lang.RU; else -> Lang.FA
        }
        return  stringsFor(lang).disconnect
    }

    private fun refreshTile() {
        runCatching {
            android.service.quicksettings.TileService.requestListeningState(
                this, android.content.ComponentName(this, MardinTileService::class.java))
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)
        } else {
            startForeground(1, notification)
        }
    }

    private fun updateNotification(title: String, text: String) {
        if (!running) return
        runCatching {
            getSystemService(NotificationManager::class.java).notify(1, buildNotification(title, text))
        }
    }

    companion object {
        private const val TAG = "Mardin"
        private const val CHANNEL = "mardin-vpn-low"
        const val ACTION_CONNECT = "ir.mardin.vpn.CONNECT"
        const val ACTION_DISCONNECT = "ir.mardin.vpn.DISCONNECT"
        const val EXTRA_COUNTRY = "country"
        @Volatile var instance: MardinVpnService? = null
        @Volatile private var libboxReady = false
        private val libboxLock = Any()
    }
}
