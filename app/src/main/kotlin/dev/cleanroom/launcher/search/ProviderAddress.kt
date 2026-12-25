package dev.cleanroom.launcher.search

/** Task 011 C2: an address read from another app's provider is opened only when it is a content address of that provider. */
object ProviderAddress {
    fun isContentOf(address: String, authority: String): Boolean {
        if (!address.startsWith("content://")) return false
        val a = address.substring("content://".length).takeWhile { it != '/' && it != '?' && it != '#' && it != '\\' }
        return a.substringAfterLast('@') == authority // "10@authority": the same provider in another profile
    }
}
