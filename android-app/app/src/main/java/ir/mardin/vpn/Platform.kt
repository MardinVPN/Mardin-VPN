package ir.mardin.vpn

import android.content.Context
import android.net.ConnectivityManager
import android.net.DnsResolver
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.provider.Settings
import android.system.ErrnoException
import android.system.OsConstants
import android.util.Log
import io.nekohasekai.libbox.BridgeOptions
import io.nekohasekai.libbox.BridgeSession
import io.nekohasekai.libbox.ConnectionOwner
import io.nekohasekai.libbox.ExchangeContext
import io.nekohasekai.libbox.InterfaceUpdateListener
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.libbox.LocalDNSTransport
import io.nekohasekai.libbox.NeighborUpdateListener
import io.nekohasekai.libbox.NetworkInterfaceIterator
import io.nekohasekai.libbox.Notification
import io.nekohasekai.libbox.PlatformInterface
import io.nekohasekai.libbox.PlatformUser
import io.nekohasekai.libbox.ShellSession
import io.nekohasekai.libbox.StringIterator
import io.nekohasekai.libbox.TunOptions
import io.nekohasekai.libbox.WIFIState
import java.net.Inet6Address
import java.net.InetSocketAddress
import java.net.InterfaceAddress
import java.net.NetworkInterface
import java.net.UnknownHostException
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference
import io.nekohasekai.libbox.NetworkInterface as LibboxNetworkInterface

internal class StringArray(private val values: List<String>) : StringIterator {
    private var index = 0
    override fun hasNext(): Boolean = index < values.size
    override fun next(): String = values[index++]
    override fun len(): Int = values.size
}

/** Tracks the underlying (non-VPN) default network for libbox. */
internal object DefaultNetworkMonitor {
    @Volatile var defaultNetwork: Network? = null
        private set
    private val listeners = CopyOnWriteArraySet<InterfaceUpdateListener>()
    private var connectivity: ConnectivityManager? = null
    private var registered = false
    private val handler: Handler by lazy {
        Handler(HandlerThread("mardin-network").apply { start() }.looper)
    }
    private val request: NetworkRequest by lazy {
        NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED)
            .build()
    }

    fun start(context: Context) {
        val manager = context.applicationContext.getSystemService(ConnectivityManager::class.java)
        connectivity = manager
        if (!registered) {
            try {
                when {
                    Build.VERSION.SDK_INT >= 31 ->
                        manager.registerBestMatchingNetworkCallback(request, callback, handler)
                    Build.VERSION.SDK_INT >= 28 -> manager.requestNetwork(request, callback, handler)
                    else -> manager.registerDefaultNetworkCallback(callback, handler)
                }
                registered = true
            } catch (e: RuntimeException) {
                Log.w("Mardin", "network callback", e)
            }
        }
        if (defaultNetwork == null) defaultNetwork = manager.activeNetwork
    }

    fun stop() {
        if (registered) {
            runCatching { connectivity?.unregisterNetworkCallback(callback) }
            registered = false
        }
        defaultNetwork = null
    }

    fun addListener(listener: InterfaceUpdateListener) {
        listeners += listener
        checkUpdate(defaultNetwork, listOf(listener))
    }

    fun removeListener(listener: InterfaceUpdateListener) {
        listeners -= listener
    }

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            defaultNetwork = network
            MardinVpnService.instance?.let {
                runCatching { it.setUnderlyingNetworks(arrayOf(network)) }
            }
            checkUpdate(network)
        }
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            if (network == defaultNetwork) checkUpdate(network)
        }
        override fun onLinkPropertiesChanged(network: Network, lp: android.net.LinkProperties) {
            if (network == defaultNetwork) checkUpdate(network)
        }
        override fun onLost(network: Network) {
            if (network == defaultNetwork) {
                defaultNetwork = null
                checkUpdate(null)
            }
        }
    }

    private fun checkUpdate(
        network: Network?,
        targets: Collection<InterfaceUpdateListener> = listeners,
    ) {
        if (targets.isEmpty()) return
        val manager = connectivity ?: return
        if (network == null) {
            targets.forEach { runCatching { it.updateDefaultInterface("", -1, false, false) } }
            return
        }
        repeat(10) {
            val name = manager.getLinkProperties(network)?.interfaceName
            if (name != null) {
                val index = runCatching { NetworkInterface.getByName(name)?.index }.getOrNull()
                if (index != null) {
                    val caps = manager.getNetworkCapabilities(network)
                    val expensive = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == false
                    targets.forEach {
                        runCatching { it.updateDefaultInterface(name, index, expensive, false) }
                    }
                    return
                }
            }
            Thread.sleep(100)
        }
    }
}

/** Local DNS transport: resolve via the underlying network, bypassing the tunnel. */
internal object LocalResolver : LocalDNSTransport {
    private val executor = Executors.newCachedThreadPool { r ->
        Thread(r, "mardin-dns").apply { isDaemon = true }
    }

    override fun raw(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    override fun exchange(ctx: ExchangeContext, message: ByteArray) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) error("raw DNS unsupported")
        val network = DefaultNetworkMonitor.defaultNetwork ?: error("missing default interface")
        val waiter = Waiter()
        val signal = CancellationSignal()
        ctx.onCancel {
            signal.cancel()
            waiter.fail(java.util.concurrent.CancellationException("dns cancelled"))
        }
        DnsResolver.getInstance().rawQuery(
            network, message, DnsResolver.FLAG_NO_RETRY, executor, signal,
            object : DnsResolver.Callback<ByteArray> {
                override fun onAnswer(answer: ByteArray, rcode: Int) {
                    if (rcode == 0) ctx.rawSuccess(answer) else ctx.errorCode(rcode)
                    waiter.done()
                }
                override fun onError(error: DnsResolver.DnsException) {
                    val cause = error.cause
                    if (cause is ErrnoException) {
                        ctx.errnoCode(cause.errno); waiter.done()
                    } else waiter.fail(error)
                }
            },
        )
        waiter.await()
    }

    override fun lookup(ctx: ExchangeContext, network: String, domain: String) {
        val defaultNetwork = DefaultNetworkMonitor.defaultNetwork ?: error("missing default interface")
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val answer = try {
                defaultNetwork.getAllByName(domain)
            } catch (_: UnknownHostException) {
                ctx.errorCode(3); return
            }
            ctx.success(answer.mapNotNull { it.hostAddress }.joinToString("\n"))
            return
        }
        val waiter = Waiter()
        val signal = CancellationSignal()
        ctx.onCancel {
            signal.cancel()
            waiter.fail(java.util.concurrent.CancellationException("dns cancelled"))
        }
        val callback = object : DnsResolver.Callback<List<java.net.InetAddress>> {
            override fun onAnswer(answer: List<java.net.InetAddress>, rcode: Int) {
                if (rcode == 0) {
                    ctx.success(answer.mapNotNull { it.hostAddress }.joinToString("\n"))
                } else ctx.errorCode(rcode)
                waiter.done()
            }
            override fun onError(error: DnsResolver.DnsException) {
                val cause = error.cause
                if (cause is ErrnoException) {
                    ctx.errnoCode(cause.errno); waiter.done()
                } else waiter.fail(error)
            }
        }
        val type = when {
            network.endsWith("4") -> DnsResolver.TYPE_A
            network.endsWith("6") -> DnsResolver.TYPE_AAAA
            else -> null
        }
        val resolver = DnsResolver.getInstance()
        if (type != null) {
            resolver.query(defaultNetwork, domain, type, DnsResolver.FLAG_NO_RETRY, executor, signal, callback)
        } else {
            resolver.query(defaultNetwork, domain, DnsResolver.FLAG_NO_RETRY, executor, signal, callback)
        }
        waiter.await()
    }

    private class Waiter {
        private val latch = CountDownLatch(1)
        private val failure = AtomicReference<Throwable?>(null)
        fun done() = latch.countDown()
        fun fail(error: Throwable) { failure.compareAndSet(null, error); latch.countDown() }
        fun await() { latch.await(); failure.get()?.let { throw it } }
    }
}

internal class PlatformInterfaceImpl(
    context: Context,
    private val service: MardinVpnService,
) : PlatformInterface {
    private val context: Context = context.applicationContext
    private val connectivity: ConnectivityManager =
        this.context.getSystemService(ConnectivityManager::class.java)
    private val wifiManager: WifiManager? = this.context.getSystemService(WifiManager::class.java)

    override fun usePlatformAutoDetectInterfaceControl(): Boolean = true

    override fun autoDetectInterfaceControl(fd: Int) {
        if (!service.protect(fd)) Log.w("Mardin", "protect($fd) failed")
    }

    override fun openTun(options: TunOptions): Int = service.openTun(options)

    override fun findConnectionOwner(
        ipProtocol: Int, sourceAddress: String, sourcePort: Int,
        destinationAddress: String, destinationPort: Int,
    ): ConnectionOwner {
        val owner = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val uid = connectivity.getConnectionOwnerUid(
                ipProtocol,
                InetSocketAddress(sourceAddress, sourcePort),
                InetSocketAddress(destinationAddress, destinationPort),
            )
            if (uid == Process.INVALID_UID) error("connection owner not found")
            ConnectionOwner().also { it.userId = uid }
        } else {
            Libbox.findConnectionOwner(ipProtocol, sourceAddress, sourcePort, destinationAddress, destinationPort)
        }
        val packages = context.packageManager.getPackagesForUid(owner.userId)?.toList().orEmpty()
        owner.userName = packages.firstOrNull() ?: ""
        owner.setAndroidPackageNames(StringArray(packages))
        return owner
    }

    override fun startDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
        DefaultNetworkMonitor.addListener(listener)
    }

    override fun closeDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
        DefaultNetworkMonitor.removeListener(listener)
    }

    @Suppress("DEPRECATION")
    override fun getInterfaces(): NetworkInterfaceIterator {
        val javaInterfaces = runCatching { NetworkInterface.getNetworkInterfaces()?.toList() }
            .getOrNull().orEmpty()
        val result = mutableListOf<LibboxNetworkInterface>()
        for (network in connectivity.allNetworks) {
            val linkProperties = connectivity.getLinkProperties(network) ?: continue
            val capabilities = connectivity.getNetworkCapabilities(network) ?: continue
            val name = linkProperties.interfaceName ?: continue
            val javaInterface = javaInterfaces.find { it.name == name } ?: continue
            val boxInterface = LibboxNetworkInterface()
            boxInterface.name = name
            boxInterface.index = javaInterface.index
            runCatching { boxInterface.mtu = javaInterface.mtu }
            boxInterface.dnsServer = StringArray(linkProperties.dnsServers.mapNotNull { it.hostAddress })
            boxInterface.gateway = StringArray(
                linkProperties.routes.filter { it.destination.prefixLength == 0 }
                    .mapNotNull { it.gateway }.filterNot { it.isAnyLocalAddress }
                    .mapNotNull { it.hostAddress }
            )
            boxInterface.type = when {
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> Libbox.InterfaceTypeWIFI
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> Libbox.InterfaceTypeCellular
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> Libbox.InterfaceTypeEthernet
                else -> Libbox.InterfaceTypeOther
            }
            boxInterface.addresses = StringArray(javaInterface.interfaceAddresses.map { it.toPrefix() })
            var flags = 0
            if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                flags = OsConstants.IFF_UP or OsConstants.IFF_RUNNING
            }
            if (javaInterface.isLoopback) flags = flags or OsConstants.IFF_LOOPBACK
            if (javaInterface.isPointToPoint) flags = flags or OsConstants.IFF_POINTOPOINT
            if (javaInterface.supportsMulticast()) flags = flags or OsConstants.IFF_MULTICAST
            boxInterface.flags = flags
            boxInterface.metered = !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
            result.add(boxInterface)
        }
        val iterator = result.iterator()
        return object : NetworkInterfaceIterator {
            override fun hasNext(): Boolean = iterator.hasNext()
            override fun next(): LibboxNetworkInterface = iterator.next()
        }
    }

    override fun underNetworkExtension(): Boolean = false
    override fun includeAllNetworks(): Boolean = false
    override fun clearDNSCache() {}

    @Suppress("DEPRECATION")
    override fun readWIFIState(): WIFIState? {
        val info = runCatching { wifiManager?.connectionInfo }.getOrNull() ?: return null
        var ssid = info.ssid ?: return WIFIState("", "")
        if (ssid == WifiManager.UNKNOWN_SSID) return WIFIState("", "")
        if (ssid.length >= 2 && ssid.startsWith("\"") && ssid.endsWith("\"")) {
            ssid = ssid.substring(1, ssid.length - 1)
        }
        return WIFIState(ssid, info.bssid ?: "")
    }

    override fun localDNSTransport(): LocalDNSTransport = LocalResolver
    override fun sendNotification(notification: Notification) {}
    override fun cancelNotification(identifier: String, typeID: Int) {}
    override fun startNeighborMonitor(listener: NeighborUpdateListener?) {}
    override fun closeNeighborMonitor(listener: NeighborUpdateListener?) {}
    override fun registerMyInterface(name: String?) {}
    override fun usePlatformShell(): Boolean = false
    override fun checkPlatformShell() { error("platform shell unsupported") }
    override fun openShellSession(
        user: PlatformUser?, command: String?, environ: StringIterator?,
        term: String?, rows: Int, cols: Int,
    ): ShellSession = error("shell unsupported")
    override fun lookupUser(username: String?): PlatformUser = error("user lookup unsupported")
    override fun lookupSFTPServer(): String = error("sftp unsupported")
    override fun readSystemSSHHostKey(): String = error("ssh unsupported")
    override fun tailscaleHostname(): String =
        runCatching { Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME) }
            .getOrNull()?.takeIf { it.isNotBlank() } ?: "${Build.MANUFACTURER} ${Build.MODEL}"
    override fun usePlatformBridge(): Boolean = false
    override fun createBridge(options: BridgeOptions?): BridgeSession = error("bridge unsupported")

    private fun InterfaceAddress.toPrefix(): String =
        if (address is Inet6Address) {
            "${Inet6Address.getByAddress(address.address).hostAddress}/$networkPrefixLength"
        } else {
            "${address.hostAddress}/$networkPrefixLength"
        }
}
