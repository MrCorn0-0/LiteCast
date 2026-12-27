package io.github.jqssun.airplay.service

/** Playback position heard from the TV, which can run ahead of the phone, and the phone's own. */
data class MusicPosition(val heardMs: Long, val senderMs: Long)

/**
 * Places the packed RTP times of [io.github.jqssun.airplay.renderer.AudioRenderer.musicRtp] in the track.
 * Null when they do not belong to it, for example right after a seek.
 */
internal fun musicPosition(rtp: Long, start: Long, durationMs: Long): MusicPosition? {
    if (rtp == -1L || start < 0 || durationMs <= 0) return null
    // 32-bit sample times wrap around
    fun at(time: Int) = (time - start.toInt()) * 1000L / 44_100
    val heard = at((rtp ushr 32).toInt())
    val sender = at(rtp.toInt())
    if (sender !in -5_000L..durationMs + 5_000L) return null
    return MusicPosition(heard.coerceIn(0, durationMs), sender.coerceIn(0, durationMs))
}
