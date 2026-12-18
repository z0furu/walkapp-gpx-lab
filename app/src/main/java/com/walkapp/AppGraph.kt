package com.walkapp

import android.content.Context
import com.walkapp.auto.DailyRouteStore
import com.walkapp.geo.AltitudeSettingsStore
import com.walkapp.geo.FavoritesStore
import com.walkapp.geo.JumpHistoryStore
import com.walkapp.route.SavedRoutesStore
import com.walkapp.steps.DailyStepsStore
import com.walkapp.steps.SharedPrefsStorage
import com.walkapp.walk.WalkRepository
import java.time.LocalDate

object AppGraph {
    val walkRepository = WalkRepository()

    lateinit var dailySteps: DailyStepsStore
        private set

    lateinit var dailyRoute: DailyRouteStore
        private set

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
        if (::dailySteps.isInitialized) return
        val appContext = context.applicationContext ?: context
        fun prefs(name: String) = SharedPrefsStorage(appContext.getSharedPreferences(name, Context.MODE_PRIVATE))
        dailySteps = DailyStepsStore(prefs("steps"), today = { LocalDate.now() })
        dailyRoute = DailyRouteStore(prefs("auto_walk"))
        favorites = FavoritesStore(prefs("favorites"))
        jumpHistory = JumpHistoryStore(prefs("jump_history"))
        altitude = AltitudeSettingsStore(prefs("altitude"))
        savedRoutes = SavedRoutesStore(prefs("saved_routes"))
    }
}
