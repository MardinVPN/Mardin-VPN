package ir.mardin.vpn

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import java.net.HttpURLConnection
import java.net.URL

const val APP_VERSION = "0.7.7"

data class UpdateInfo(val version: String, val url: String, val notes: String, val sha256: String = "")

/**
 * Update check against your own update.txt (placeholder in public code).
 * The app only reads the version and opens the download link for the
 * user; it never downloads or installs an APK by itself:
 *   version=0.7.2
 *   url=https://.../Mardin-0.7.2.apk
 *   sha256=<hex digest of that file>
 *   notes=...
 * Honest limit: sha256 in the same update.txt only detects a swapped
 * download file, not a compromised update host. There is no separate
 * release-signing key check yet; Android itself refuses an update APK
 * signed with a different certificate than the installed app.
 */
object UpdateCheck {
    private const val UPDATE_URL =
        "https://example.com/update.txt"
    private const val UPDATE_URL_MIRROR =
        "https://example.com/update.txt"

    /** Returns update info if a newer version exists, null if up to date,
     *  and throws / returns via [checkResult] distinction is unnecessary:
     *  callers use [fetchLatest] when they need to report failures. */
    fun fetchLatest(): UpdateInfo? {
        for (candidate in listOf(UPDATE_URL, UPDATE_URL_MIRROR)) {
            val text = runCatching { fetch(candidate) }.getOrNull() ?: continue
            parse(text)?.let { return it }
        }
        return null
    }

    fun parse(text: String): UpdateInfo? {
        var version = ""; var url = ""; var notes = ""; var sha256 = ""
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val key = line.substringBefore('=', "").trim().lowercase()
            val value = line.substringAfter('=', "").trim()
            when (key) {
                "version" -> version = value
                "url" -> url = value
                "notes" -> notes = value
                "sha256" -> sha256 = value.lowercase()
            }
        }
        // HTTPS only: the update link is opened, never auto-installed,
        // and a plain-HTTP link could be swapped by a network attacker.
        if (version.isBlank() || !url.startsWith("https://")) return null
        if (sha256.isNotEmpty() && !sha256.matches(Regex("[0-9a-f]{64}"))) return null
        return UpdateInfo(version, url, notes, sha256)
    }

    fun isNewer(remote: String, current: String = APP_VERSION): Boolean {
        fun parts(v: String) = v.trim().removePrefix("v").split('.')
            .map { it.takeWhile { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        val r = parts(remote); val c = parts(current)
        for (i in 0 until maxOf(r.size, c.size)) {
            val rv = r.getOrElse(i) { 0 }; val cv = c.getOrElse(i) { 0 }
            if (rv != cv) return rv > cv
        }
        return false
    }

    private fun fetch(url: String): String {
        val conn = URL("$url?t=${System.currentTimeMillis()}").openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        conn.useCaches = false
        conn.setRequestProperty("User-Agent", "Mardin/$APP_VERSION")
        conn.setRequestProperty("Cache-Control", "no-cache, no-store")
        conn.instanceFollowRedirects = false
        if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
        val out = java.io.ByteArrayOutputStream()
        conn.inputStream.use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val n = input.read(buf); if (n < 0) break
                out.write(buf, 0, n)
                if (out.size() > 65_536) error("update file too large")
            }
        }
        val bytes = out.toByteArray()
        return bytes.toString(Charsets.UTF_8)
    }

    /** Verify a downloaded update file against update.txt's sha256. */
    fun verifySha256(file: java.io.File, expected: String): Boolean {
        if (!expected.matches(Regex("[0-9a-f]{64}"))) return false
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val n = input.read(buf); if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        return java.security.MessageDigest.isEqual(
            actual.toByteArray(), expected.toByteArray())
    }

    /** Post a notification about the new version (once per version). */
    fun notifyIfNew(context: Context, info: UpdateInfo, title: String, body: String) {
        val prefs = context.getSharedPreferences("mardin", Context.MODE_PRIVATE)
        if (prefs.getString("update_notified", "") == info.version) return
        prefs.edit().putString("update_notified", info.version).apply()
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // LOW + fresh id: shade only, no heads-up popup over the screen.
            runCatching { manager.deleteNotificationChannel("updates") }
            val ch = NotificationChannel("updates-low", "Mardin updates",
                NotificationManager.IMPORTANCE_LOW)
            ch.setShowBadge(false); ch.enableVibration(false); ch.setSound(null, null)
            manager.createNotificationChannel(ch)
        }
        val open = PendingIntent.getActivity(
            context, 7001,
            Intent(Intent.ACTION_VIEW, Uri.parse(info.url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, "updates-low")
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        runCatching { manager.notify(7001, notification) }
    }
}
