package dev.cleanroom.launcher.search

/**
 * Hand-maintained top-level settings pages (spec 07 §3.1a): names and keywords are our own, each opens through a public
 * settings action. Only pages whose action resolves on the device are listed (checked in [SettingsSearch]).
 */
object CuratedPages {
    private fun p(name: String, keywords: String, action: String, dev: Boolean = false) =
        SettingsEntry(name, keywords, null, null, null, true, OpenSpec(action, null), dev)

    val all: List<SettingsEntry> = listOf(
        p("Settings", "settings preferences options system device", "android.settings.SETTINGS"),
        p("Wi-Fi", "wifi wlan wireless internet network router hotspot connection", "android.settings.WIFI_SETTINGS"),
        p("Network & internet", "network internet connections connectivity online", "android.settings.WIRELESS_SETTINGS"),
        p("Internet", "internet network connection wifi mobile data", "android.settings.NETWORK_PROVIDER_SETTINGS"),
        p("Mobile network", "cellular mobile data sim carrier roaming 4g 5g lte apn", "android.settings.DATA_ROAMING_SETTINGS"),
        p("Data usage", "data usage traffic mobile data cellular saver megabytes gigabytes", "android.settings.DATA_USAGE_SETTINGS"),
        p("Hotspot & tethering", "hotspot tether tethering share internet portable wifi usb bluetooth", "android.settings.TETHER_SETTINGS"),
        p("Airplane mode", "airplane aeroplane flight mode radio offline wireless", "android.settings.AIRPLANE_MODE_SETTINGS"),
        p("VPN", "vpn virtual private network proxy tunnel", "android.settings.VPN_SETTINGS"),
        p("Bluetooth", "bluetooth pairing headphones earbuds wireless devices speaker", "android.settings.BLUETOOTH_SETTINGS"),
        p("NFC", "nfc near field contactless tap pay payment", "android.settings.NFC_SETTINGS"),
        p("Screen casting", "cast casting mirror screen share chromecast display", "android.settings.CAST_SETTINGS"),
        p("Display", "display screen brightness font size resolution rotation timeout", "android.settings.DISPLAY_SETTINGS"),
        p("Dark theme", "dark mode night theme black appearance", "android.settings.DARK_THEME_SETTINGS"),
        p("Night light", "night light blue light filter warm eye comfort reading", "android.settings.NIGHT_DISPLAY_SETTINGS"),
        p("Screen saver", "screensaver screen saver daydream dream idle clock", "android.settings.DREAM_SETTINGS"),
        p("Sound & vibration", "sound volume ringtone vibration vibrate haptic alarm media ringer audio", "android.settings.SOUND_SETTINGS"),
        p("Do not disturb", "do not disturb dnd silent quiet zen priority mute", "android.settings.ZEN_MODE_SETTINGS"),
        p("Notifications", "notifications alerts badges lock screen notification", "android.settings.NOTIFICATION_SETTINGS"),
        p("App notifications", "app notifications per app notifications manage notification channels", "android.settings.ALL_APPS_NOTIFICATION_SETTINGS"),
        p("Notification access", "notification access listener read notifications allow", "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"),
        p("Apps", "apps applications installed app list manage uninstall force stop", "android.settings.MANAGE_ALL_APPLICATIONS_SETTINGS"),
        p("Default apps", "default apps browser sms dialer assistant launcher", "android.settings.MANAGE_DEFAULT_APPS_SETTINGS"),
        p("Home app", "home app launcher home screen default launcher", "android.settings.HOME_SETTINGS"),
        p("Usage access", "usage access app usage statistics screen time", "android.settings.USAGE_ACCESS_SETTINGS"),
        p("Display over other apps", "display over other apps draw over overlay appear on top", "android.settings.action.MANAGE_OVERLAY_PERMISSION"),
        p("Modify system settings", "modify system settings write settings", "android.settings.action.MANAGE_WRITE_SETTINGS"),
        p("Install unknown apps", "install unknown apps unknown sources sideload apk", "android.settings.MANAGE_UNKNOWN_APP_SOURCES"),
        p("All files access", "all files access manage files storage permission external", "android.settings.MANAGE_ALL_FILES_ACCESS_PERMISSION"),
        p("Battery optimisation", "battery optimisation battery optimization doze unrestricted background restrict", "android.settings.IGNORE_BATTERY_OPTIMIZATION_SETTINGS"),
        p("Battery", "battery power usage charge charging percentage drain", "android.intent.action.POWER_USAGE_SUMMARY"),
        p("Battery saver", "battery saver power saving low power mode", "android.settings.BATTERY_SAVER_SETTINGS"),
        p("Storage", "storage space memory disk internal free up sd card", "android.settings.INTERNAL_STORAGE_SETTINGS"),
        p("Location", "location gps position maps geolocation locate", "android.settings.LOCATION_SOURCE_SETTINGS"),
        p("Security", "security lock screen password pin pattern fingerprint face unlock biometrics", "android.settings.SECURITY_SETTINGS"),
        p("Privacy", "privacy permissions camera microphone ads data", "android.settings.PRIVACY_SETTINGS"),
        p("Permission manager", "permission manager permissions app permissions allow deny", "android.intent.action.MANAGE_PERMISSIONS"),
        p("Passwords & accounts", "passwords accounts sync google email login autofill", "android.settings.SYNC_SETTINGS"),
        p("Accessibility", "accessibility talkback magnification contrast screen reader color inversion", "android.settings.ACCESSIBILITY_SETTINGS"),
        p("Captions", "captions subtitles closed captioning caption", "android.settings.CAPTIONING_SETTINGS"),
        p("Languages", "language languages locale region translate", "android.settings.LOCALE_SETTINGS"),
        p("Keyboard", "keyboard input method typing virtual keyboard spelling dictionary", "android.settings.INPUT_METHOD_SETTINGS"),
        p("Date & time", "date time clock timezone time zone 24 hour automatic", "android.settings.DATE_SETTINGS"),
        p("Text-to-speech", "text to speech tts speech voice reading narration", "com.android.settings.TTS_SETTINGS"),
        p("Printing", "printing print printer pdf", "android.settings.ACTION_PRINT_SETTINGS"),
        p("Users", "users multiple users guest profile accounts add user", "android.settings.USER_SETTINGS"),
        p("System update", "system update software update upgrade android version security patch", "android.settings.SYSTEM_UPDATE_SETTINGS"),
        p("Developer options", "developer options developer debug debugging usb adb", "android.settings.APPLICATION_DEVELOPMENT_SETTINGS", true),
        p("About phone", "about phone about device model android version build number imei serial", "android.settings.DEVICE_INFO_SETTINGS"),
    )
}
