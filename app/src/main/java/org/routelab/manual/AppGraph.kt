package org.routelab.manual

import android.content.Context
import org.routelab.manual.geo.AltitudeSettingsStore
import org.routelab.manual.geo.FavoritesStore
import org.routelab.manual.geo.JumpHistoryStore
import org.routelab.manual.route.SavedRoutesStore
import org.routelab.manual.steps.SharedPrefsStorage
import org.routelab.manual.walk.WalkRepository

object AppGraph {
    val walkRepository = WalkRepository()

    lateinit var favorites: FavoritesStore
        private set

    lateinit var jumpHistory: JumpHistoryStore
        private set

    lateinit var altitude: AltitudeSettingsStore
        private set

    lateinit var savedRoutes: SavedRoutesStore
        private set

    @Synchronized
    fun init(context: Context) {
        if (::savedRoutes.isInitialized) return
        val appContext = context.applicationContext ?: context
        fun prefs(name: String) = SharedPrefsStorage(appContext.getSharedPreferences(name, Context.MODE_PRIVATE))
        favorites = FavoritesStore(prefs("favorites"))
        jumpHistory = JumpHistoryStore(prefs("jump_history"))
        altitude = AltitudeSettingsStore(prefs("altitude"))
        savedRoutes = SavedRoutesStore(prefs("saved_routes"))
    }
}
