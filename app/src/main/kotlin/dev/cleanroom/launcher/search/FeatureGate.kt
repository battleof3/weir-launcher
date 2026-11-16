package dev.cleanroom.launcher.search

/**
 * Hardware gates for settings entries (spec 07 §3.4: pages the device lacks, such as NFC on a phone without NFC,
 * never appear). Applies to the curated page and to every individual NFC entry, wherever it lives.
 */
object FeatureGate {
    const val NFC = "android.hardware.nfc"

    private val nfcWord = Regex("(^|[^a-z])nfc([^a-z]|$)")

    /** The system feature [e] needs, or null when it needs none. */
    fun requiredFeature(e: SettingsEntry): String? {
        val action = e.open.action.orEmpty().lowercase()
        val text = (e.title + " " + e.keywords.orEmpty() + " " + e.key.orEmpty()).lowercase()
        return if (action.contains("nfc") || nfcWord.containsMatchIn(text.replace('_', ' '))) NFC else null
    }
}
