package dev.cleanroom.launcher.media

/** What a player's state means for [SwipedAway]. */
enum class Sound { PLAYING,
    /** Buffering, connecting, skipping, winding: what counts is the state before it. */
    BUSY,
    /** Paused, stopped, in error, or without a session. */
    STILL }

/**
 * Task 026 D3: the players whose media controls stay away, by session ([K]), until they start anew: from paused or stopped to
 * playing, or with a new session that plays. Pure bookkeeping: states and times come from outside.
 */
class SwipedAway<K> {
    /** [playing]: the last state that counts. [kept]: it went on playing after the swipe, so a pause under [BRIEF_MS] isn't one. */
    private class Away(val owner: String, var playing: Boolean, var kept: Boolean) {
        /** How long it has been still, without the busy time after it; [since]: when the running part began, or null. */
        var still = 0L
        var since: Long? = null
    }

    private val away = LinkedHashMap<K, Away>()
    /** The apps whose controls were swiped away and haven't played anew: a new session of theirs shows only once it plays. */
    private val owners = LinkedHashSet<String>()

    val keys: Set<K> get() = away.keys.toSet()
    fun has(key: K) = key in away

    /** The controls of [key] were swiped away. [active]: it plays or is busy; [asked]: it was told to pause. [paused]: the other sessions that don't play now. */
    fun swipe(key: K, owner: String, active: Boolean, asked: Boolean, paused: Map<K, String>) {
        put(key, Away(owner, playing = active, kept = active && !asked))
        owners.remove(owner); owners.add(owner)
        for ((k, o) in paused) if (k != key && k !in away) put(k, Away(o, playing = false, kept = false))
        while (owners.size > MOST) owners.remove(owners.first())
    }

    private fun put(key: K, a: Away) {
        away.remove(key); away[key] = a
        while (away.size > MOST) away.remove(away.keys.first())
    }

    /** It was told to pause and hasn't in the time it had: it counts as going on. */
    fun wentOn(key: K) { away[key]?.let { if (it.playing) it.kept = true } }

    fun isPlaying(key: K) = away[key]?.playing == true

    /** A session seen for the first time. */
    fun seen(key: K, owner: String, sound: Sound) {
        if (key in away || owner !in owners) return
        if (sound == Sound.PLAYING) owners.remove(owner) else put(key, Away(owner, playing = false, kept = false))
    }

    /** The state of [key] now. [found]: read when Home came back, so nobody saw when it began. True when its controls come back. */
    fun state(key: K, sound: Sound, now: Long, found: Boolean = false): Boolean {
        val a = away[key] ?: return false
        when (sound) {
            Sound.STILL -> {
                if (a.playing) { a.playing = false; a.still = if (found) BRIEF_MS else 0L; a.since = now }
                else if (a.since == null) a.since = now
            }
            Sound.BUSY -> a.rest(now)
            Sound.PLAYING -> if (!a.playing) {
                a.rest(now)
                if (!a.kept || a.still >= BRIEF_MS) { away.remove(key); owners.remove(a.owner); return true }
                a.playing = true
            }
        }
        return false
    }

    private fun Away.rest(now: Long) { since?.let { still += now - it }; since = null }

    fun clear() { away.clear(); owners.clear() }

    companion object {
        /** Some players report a pause this short between two tracks. */
        const val BRIEF_MS = 1000L
        private const val MOST = 40
    }
}
