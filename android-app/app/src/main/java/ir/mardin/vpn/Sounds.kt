package ir.mardin.vpn

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import kotlin.math.PI
import kotlin.math.sin

/**
 * Soft connection chimes synthesized in code with AudioTrack.
 *
 * File playback (MediaPlayer/SoundPool on res/raw WAVs) stayed silent on
 * the user's Xiaomi through 0.7.2 for reasons we could not pin down from
 * here (compressed raw entries, stream routing, ...). Synthesis removes
 * every dependency on APK packaging: no raw file, no decoder, just PCM
 * samples generated on a background thread and written to an AudioTrack
 * on the media stream at full volume.
 *
 * Connect: overlapping gentle sines 392 -> 523.25 -> 659.25 Hz.
 * Disconnect: the reverse. Sine-squared envelope per note, soft attack
 * and decay, peak ~0.88. The only gate is the user's "sound" toggle
 * (prefs file "mardin", key "sound", default ON — the same key Settings
 * writes); preview always plays so Settings can verify audibility.
 */
object Sounds {
    private const val TAG = "MardinSounds"
    private const val SAMPLE_RATE = 44100

    fun enabled(ctx: Context): Boolean =
        ctx.getSharedPreferences("mardin", Context.MODE_PRIVATE).getBoolean("sound", true)

    /** Kept for call-site compatibility; synthesis needs no preload. */
    fun preload(ctx: Context) { /* no-op */ }

    fun connected(ctx: Context) = play(ctx, isConnect = true)
    fun disconnected(ctx: Context) = play(ctx, isConnect = false)
    fun connecting(ctx: Context) { /* soft: no tick, only connect/disconnect chimes */ }

    /** Preview ignores the toggle so Settings can always verify audibility. */
    fun preview(ctx: Context) = play(ctx, isConnect = true, force = true)

    private fun play(ctx: Context, isConnect: Boolean, force: Boolean = false) {
        if (!force && !enabled(ctx)) {
            Log.i(TAG, "sound toggle off, skipping")
            return
        }
        Thread {
            runCatching { synthAndPlay(isConnect) }
                .onFailure { Log.w(TAG, "AudioTrack chime failed", it) }
        }.apply { isDaemon = true; name = "mardin-chime"; start() }
    }

    private fun synthAndPlay(isConnect: Boolean) {
        val notes = if (isConnect) {
            listOf(392.0 to 0.0, 523.25 to 0.18, 659.25 to 0.36)
        } else {
            listOf(659.25 to 0.0, 523.25 to 0.18, 392.0 to 0.36)
        }
        val noteDur = 0.55
        val totalSec = 0.36 + noteDur + 0.15
        val count = (SAMPLE_RATE * totalSec).toInt()
        val samples = ShortArray(count)
        for ((freq, startSec) in notes) {
            val start = (SAMPLE_RATE * startSec).toInt()
            val len = (SAMPLE_RATE * noteDur).toInt()
            for (i in 0 until len) {
                val idx = start + i
                if (idx >= count) break
                val t = i.toDouble() / SAMPLE_RATE
                val env = sin(PI * i / len).let { it * it } // sine-squared
                val v = 0.30 * env * (sin(2 * PI * freq * t) + 0.15 * sin(4 * PI * freq * t))
                val mixed = samples[idx] / 32767.0 + v
                samples[idx] = (mixed.coerceIn(-0.92, 0.92) * 32767).toInt().toShort()
            }
        }
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build())
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build())
            .setBufferSizeInBytes(maxOf(minBuf, samples.size * 2))
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        try {
            track.setVolume(1.0f)
            val written = track.write(samples, 0, samples.size)
            Log.i(TAG, "chime connect=$isConnect samples=${samples.size} written=$written state=${track.state}")
            track.play()
            // Wait for playback to finish before releasing.
            Thread.sleep((totalSec * 1000).toLong() + 250)
        } finally {
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }
}
