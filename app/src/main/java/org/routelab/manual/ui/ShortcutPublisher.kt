package org.routelab.manual.ui

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import org.routelab.manual.R
import org.routelab.manual.geo.Favorite

object ShortcutPublisher {
    private const val TAG = "ShortcutPublisher"

    fun publish(context: Context, favorites: List<Favorite>) {
        try {
            val maxCount = ShortcutManagerCompat.getMaxShortcutCountPerActivity(context)
            val specs = FavoriteShortcuts.specs(favorites, maxCount)
            val icon = IconCompat.createWithResource(context, R.drawable.ic_shortcut_favorite)
            val shortcuts = specs.map { spec ->
                val intent = Intent(FavoriteShortcuts.ACTION)
                    .setClass(context, MainActivity::class.java)
                    .putExtra(FavoriteShortcuts.EXTRA_LAT, spec.point.lat)
                    .putExtra(FavoriteShortcuts.EXTRA_LON, spec.point.lon)
                    .putExtra(FavoriteShortcuts.EXTRA_NAME, spec.name)
                ShortcutInfoCompat.Builder(context, spec.id)
                    .setShortLabel(spec.shortLabel)
                    .setLongLabel(spec.longLabel)
                    .setIcon(icon)
                    .setIntent(intent)
                    .build()
            }
            ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts)

            val pinnedIds = ShortcutManagerCompat
                .getShortcuts(context, ShortcutManagerCompat.FLAG_MATCH_PINNED)
                .map { it.id }
            val toDisable = FavoriteShortcuts.toDisable(pinnedIds, favorites)
            if (toDisable.isNotEmpty()) {
                ShortcutManagerCompat.disableShortcuts(context, toDisable, "這個收藏已刪除")
            }
            val pinnedIdSet = pinnedIds.toSet()
            val toEnable = shortcuts.filter { it.id in pinnedIdSet }
            if (toEnable.isNotEmpty()) {
                ShortcutManagerCompat.enableShortcuts(context, toEnable)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to publish favorite shortcuts", e)
        }
    }
}
