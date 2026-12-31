package ir.mardin.vpn

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Per-app split tunneling preferences (shared "mardin" prefs). */
object SplitTunnel {
    const val MODE_ALL = "all"
    const val MODE_ONLY = "only"
    const val MODE_EXCEPT = "except"

    fun mode(context: Context): String =
        context.getSharedPreferences("mardin", Context.MODE_PRIVATE)
            .getString("split_mode", MODE_ALL) ?: MODE_ALL

    fun apps(context: Context): Set<String> =
        (context.getSharedPreferences("mardin", Context.MODE_PRIVATE)
            .getString("split_apps", "") ?: "")
            .split(",").filter { it.isNotBlank() }.toSet()

    fun save(context: Context, mode: String, apps: Set<String>) {
        context.getSharedPreferences("mardin", Context.MODE_PRIVATE).edit()
            .putString("split_mode", mode)
            .putString("split_apps", apps.joinToString(","))
            .apply()
    }
}

/** Quick Settings tile: connect/disconnect Mardin without opening the app. */
class MardinTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onTileAdded() {
        super.onTileAdded()
        updateTile()
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val status = VpnState.flow.value.status
        tile.label = "Mardin"
        tile.icon = Icon.createWithResource(this, R.drawable.ic_tile_m)
        tile.state = when (status) {
            VpnStatus.CONNECTED, VpnStatus.CONNECTING -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when (status) {
                VpnStatus.CONNECTED -> "✓ " + flagEmoji(VpnState.flow.value.countryCode)
                VpnStatus.CONNECTING -> "…"
                else -> ""
            }
        }
        tile.updateTile()
    }

    override fun onClick() {
        super.onClick()
        val status = VpnState.flow.value.status
        if (status == VpnStatus.CONNECTED || status == VpnStatus.CONNECTING) {
            startService(
                Intent(this, MardinVpnService::class.java)
                    .setAction(MardinVpnService.ACTION_DISCONNECT)
            )
            qsTile?.let {
                it.label = "Mardin"
                it.icon = Icon.createWithResource(this, R.drawable.ic_tile_m)
                it.state = Tile.STATE_INACTIVE; it.updateTile()
            }
            return
        }
        if (VpnService.prepare(this) != null) {
            // VPN permission not granted yet: open the app to ask for it.
            val open = Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("auto_connect", true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pending = android.app.PendingIntent.getActivity(
                    this, 0, open,
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT or
                        android.app.PendingIntent.FLAG_IMMUTABLE,
                )
                startActivityAndCollapse(pending)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(open)
            }
            return
        }
        val country = getSharedPreferences("mardin", MODE_PRIVATE)
            .getString("country", "") ?: ""
        val intent = Intent(this, MardinVpnService::class.java)
            .setAction(MardinVpnService.ACTION_CONNECT)
            .putExtra(MardinVpnService.EXTRA_COUNTRY, country)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent)
        else startService(intent)
        qsTile?.let {
            it.label = "Mardin"
            it.icon = Icon.createWithResource(this, R.drawable.ic_tile_m)
            it.state = Tile.STATE_ACTIVE; it.updateTile()
        }
    }
}
