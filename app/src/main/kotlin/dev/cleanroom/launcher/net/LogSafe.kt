package dev.cleanroom.launcher.net

/** Task 011 C3: what may go into a log line of an address or a failure. */
object LogSafe {
    /** The host (and port) of [url]: no user, path, query or fragment. "?" when there is none. */
    fun host(url: String): String = try {
        val a = java.net.URI(url).rawAuthority?.substringAfterLast('@')
        if (a.isNullOrEmpty()) "?" else a
    } catch (e: Exception) { "?" }

    /** A failure by its class alone: a message can carry an address, a path or a name. */
    fun failure(e: Throwable): String = e.javaClass.simpleName
}
