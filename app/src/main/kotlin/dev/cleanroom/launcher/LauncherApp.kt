package dev.cleanroom.launcher

import android.app.Application
import android.os.Build
import androidx.annotation.RequiresApi
import dev.cleanroom.launcher.data.AppRepository
import dev.cleanroom.launcher.data.Db
import dev.cleanroom.launcher.data.FavouritesStore
import dev.cleanroom.launcher.data.IconLoader
import dev.cleanroom.launcher.data.SettingsStore
import dev.cleanroom.launcher.data.UsageStore
import dev.cleanroom.launcher.search.SearchEngine
import dev.cleanroom.launcher.text.LabelNormalizer
import dev.cleanroom.launcher.text.Transliterator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

/** Process-wide singletons. Everything that touches disk or the package manager runs on [io]. */
class LauncherApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val io = Executors.newSingleThreadExecutor { Thread(it, "launcher-io") }.asCoroutineDispatcher()

    lateinit var settings: SettingsStore
    lateinit var favourites: FavouritesStore
    lateinit var usage: UsageStore
    lateinit var repo: AppRepository
    lateinit var icons: IconLoader
    lateinit var normalizer: LabelNormalizer
    lateinit var search: SearchEngine
    lateinit var notifications: dev.cleanroom.launcher.notif.NotificationStore

    override fun onCreate() {
        super.onCreate()
        val db = Db(this)
        settings = SettingsStore(this, scope, io)
        favourites = FavouritesStore(db, scope, io)
        usage = UsageStore(db, scope, io)
        normalizer = LabelNormalizer(if (Build.VERSION.SDK_INT >= 29) icuTransliterator() else null)
        search = SearchEngine(normalizer)
        repo = AppRepository(this, scope, io, normalizer, favourites)
        icons = IconLoader(repo, scope, (resources.displayMetrics.density * 48).toInt())
        repo.onPackageTouched = { icons.evict(it) }
        notifications = dev.cleanroom.launcher.notif.NotificationStore(this)
        scope.launch { settings.state.filterNotNull().collect { notifications.setEnabled(it.notificationsOn) } }
        favourites.load()
        usage.load(System.currentTimeMillis())
        repo.start()
    }

    /** ICU "Any-Latin", created lazily on first use (which happens on the IO thread while labels load). */
    @RequiresApi(29)
    private fun icuTransliterator(): Transliterator? {
        val icu: android.icu.text.Transliterator? by lazy {
            try { android.icu.text.Transliterator.getInstance("Any-Latin") } catch (e: Exception) { null }
        }
        // ICU transliterators are not thread safe; labels (IO thread) and queries (main thread) share this one.
        return Transliterator { s ->
            val t = icu ?: throw IllegalStateException("transliteration unavailable")
            synchronized(t) { t.transliterate(s) }
        }
    }
}
