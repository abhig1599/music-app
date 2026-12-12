package com.abhi.musicapp.party

import org.json.JSONObject
import kotlin.math.abs

/**
 * Group play ("party"): one phone hosts, others join over the same Wi-Fi or the host's hotspot. Each phone plays the
 * song through its own output (Bluetooth buds, speaker, wired), kept on the same moment of the song by syncing clocks.
 * This file is the pure part (protocol and maths), tested on its own.
 */

/** What the host is playing, stamped with the host's clock ([hostClockMs], SystemClock.elapsedRealtime on the host). */
data class PartySnapshot(
    val trackId: Long,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val positionMs: Long,
    val playing: Boolean,
    val speed: Float,
    val hostClockMs: Long,
    /** The song after this one in the host's queue, so guests can load it before the host gets there (-1: none). */
    val nextTrackId: Long = -1,
    /** Goes up on every change a guest must act on at once (song, play/pause, seek); guests wait for it to change. */
    val version: Long = 0,
) {
    fun toJson(): String = JSONObject().put("id", trackId).put("t", title).put("a", artist).put("d", durationMs)
        .put("p", positionMs).put("on", playing).put("s", speed.toDouble()).put("c", hostClockMs)
        .put("nx", nextTrackId).put("v", version).toString()

    companion object {
        fun fromJson(s: String): PartySnapshot? = runCatching {
            val o = JSONObject(s)
            PartySnapshot(o.getLong("id"), o.optString("t"), o.optString("a"), o.optLong("d"), o.getLong("p"),
                o.getBoolean("on"), o.optDouble("s", 1.0).toFloat(), o.getLong("c"), o.optLong("nx", -1), o.optLong("v", 0))
        }.getOrNull()
    }
}

/** One clock ping: local send time, the host's clock in the reply, local receive time (all ms). */
data class ClockSample(val sentMs: Long, val hostMs: Long, val receivedMs: Long) {
    val roundTripMs get() = receivedMs - sentMs
    /** host clock minus local clock, assuming the reply took half the round trip. */
    val offsetMs get() = hostMs - (sentMs + receivedMs) / 2
}

/** Sync corrections a guest applies to its player. */
sealed interface SyncAction {
    data object None : SyncAction
    /** Small drift: play slightly faster or slower until caught up (pitch is kept). */
    data class Nudge(val speed: Float) : SyncAction
    /** Large gap (just joined, host seeked or skipped): jump straight to the position. */
    data class Jump(val positionMs: Long) : SyncAction
}

object PartySync {
    /** Under this much error the phones are treated as together (sounds like one system). */
    const val IN_SYNC_MS = 10L
    /** Over this, jump instead of nudging: on a local network a jump lands in well under this. */
    const val JUMP_MS = 150L
    /** Gaps above this get the stronger nudge. */
    const val WIDE_MS = 60L
    /** Nudge limits: under 3% is not heard; 5% for a moment is not noticed on music and closes 100 ms in ~2 s. */
    const val MAX_NUDGE = 0.05f
    const val SMALL_NUDGE = 0.03f
    /** The most a jump is aimed ahead to cover the player's own start-up time. */
    const val MAX_LEAD_MS = 600L

    /** Host-minus-local clock offset from the fastest pings (the least delayed replies say the most). */
    fun clockOffset(samples: List<ClockSample>): Long? {
        val good = samples.filter { it.roundTripMs >= 0 }.sortedBy { it.roundTripMs }
        if (good.isEmpty()) return null
        val best = good.take(3)
        return best.map { it.offsetMs }.sorted()[best.size / 2]
    }

    /**
     * Where this guest's song should be at local time [localNowMs]. [delayMs] is the guest's own sync slider:
     * positive plays this phone later (for when it is heard early), negative earlier (a slow Bluetooth speaker).
     */
    fun targetPositionMs(s: PartySnapshot, localNowMs: Long, offsetMs: Long, delayMs: Long = 0): Long {
        val hostNow = localNowMs + offsetMs
        val moved = if (s.playing) ((hostNow - s.hostClockMs) * s.speed).toLong() else 0L
        val p = s.positionMs + moved - delayMs
        return p.coerceIn(0L, if (s.durationMs > 0) s.durationMs else Long.MAX_VALUE)
    }

    /** What to do when the guest's player is at [actualMs] and should be at [targetMs] (host speed [baseSpeed]). */
    fun correction(actualMs: Long, targetMs: Long, baseSpeed: Float = 1f): SyncAction {
        val err = actualMs - targetMs // positive: this phone is ahead
        return when {
            abs(err) >= JUMP_MS -> SyncAction.Jump(targetMs)
            abs(err) <= IN_SYNC_MS -> SyncAction.Nudge(baseSpeed)
            else -> {
                // Catch up over about one and a half seconds; stronger for wider gaps, never past MAX_NUDGE.
                val limit = if (abs(err) >= WIDE_MS) MAX_NUDGE else SMALL_NUDGE
                val k = (-err / 1500f).coerceIn(-limit, limit)
                SyncAction.Nudge(baseSpeed * (1f + k))
            }
        }
    }

    /**
     * Learns how far behind a jump lands (the player needs a moment to buffer and start) so the next jump aims ahead by
     * that much. [errAfterJumpMs] is actual minus target right after a jump settled (negative: landed behind).
     */
    fun nextLead(leadMs: Long, errAfterJumpMs: Long): Long = (leadMs - (errAfterJumpMs * 0.7f).toLong()).coerceIn(0L, MAX_LEAD_MS)
}
