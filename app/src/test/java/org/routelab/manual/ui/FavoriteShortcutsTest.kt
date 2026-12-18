package org.routelab.manual.ui

import org.routelab.manual.geo.Favorite
import org.routelab.manual.geo.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoriteShortcutsTest {

    private fun fav(
        id: Long,
        name: String,
        lat: Double = 25.0 + id * 0.01,
        lon: Double = 121.5,
    ) = Favorite(
        id = id,
        name = name,
        point = LatLng(lat, lon),
        createdAtMillis = id * 1000L,
    )

    @Test
    fun idFor_usesPrefix() {
        assertEquals(
            "fav-7-1700000000000",
            FavoriteShortcuts.idFor(Favorite(7, "家", LatLng(25.0, 121.5), 1700000000000L)),
        )
    }

    @Test
    fun specs_emptyWhenNoFavorites() {
        assertTrue(FavoriteShortcuts.specs(emptyList(), 4).isEmpty())
    }

    @Test
    fun specs_keepsStoreOrderAndCapsAtMax() {
        val list = (6L downTo 1L).map { id -> fav(id, "地點$id") }
        val specs = FavoriteShortcuts.specs(list, 5)
        assertEquals(list.take(4).map(FavoriteShortcuts::idFor), specs.map { it.id })
    }

    @Test
    fun specs_respectsSmallerSystemMax() {
        val list6 = (6L downTo 1L).map { id -> fav(id, "地點$id") }
        assertEquals(3, FavoriteShortcuts.specs(list6, 3).size)
        assertTrue(FavoriteShortcuts.specs(list6, 0).isEmpty())
        assertTrue(FavoriteShortcuts.specs(list6, -1).isEmpty())
    }

    @Test
    fun specs_copiesPointAndName() {
        val f = fav(1, "台北101", lat = 25.03396, lon = 121.56447)
        val spec = FavoriteShortcuts.specs(listOf(f), 4).single()
        assertEquals(f.point, spec.point)
        assertEquals("台北101", spec.name)
    }

    @Test
    fun specs_labelsWithinLimitsUnchanged() {
        val shortName = fav(1, "家")
        val shortSpec = FavoriteShortcuts.specs(listOf(shortName), 4).single()
        assertEquals("家", shortSpec.shortLabel)
        assertEquals("家", shortSpec.longLabel)

        val exact10 = fav(2, "一二三四五六七八九十")
        val exactSpec = FavoriteShortcuts.specs(listOf(exact10), 4).single()
        assertEquals("一二三四五六七八九十", exactSpec.shortLabel)
        assertEquals("一二三四五六七八九十", exactSpec.longLabel)
    }

    @Test
    fun specs_truncatesLongLabels() {
        val over10 = fav(1, "一二三四五六七八九十十一")
        val spec1 = FavoriteShortcuts.specs(listOf(over10), 4).single()
        assertEquals("一二三四五六七八九…", spec1.shortLabel)
        assertEquals("一二三四五六七八九十十一", spec1.longLabel)

        val name30 = "a".repeat(30)
        val over25 = fav(2, name30)
        val spec2 = FavoriteShortcuts.specs(listOf(over25), 4).single()
        assertEquals("a".repeat(24) + "…", spec2.longLabel)
    }

    @Test
    fun specs_truncationKeepsEmojiIntact() {
        val emoji11 = fav(1, "🏠".repeat(11))
        val spec = FavoriteShortcuts.specs(listOf(emoji11), 4).single()
        assertEquals("🏠".repeat(9) + "…", spec.shortLabel)
    }

    @Test
    fun specs_blankNameFallsBackToCoords() {
        val blank = fav(1, "  ", lat = 25.033, lon = 121.5654)
        val spec = FavoriteShortcuts.specs(listOf(blank), 4).single()
        assertEquals("25.03300, 121.56540", spec.longLabel)
        assertEquals("25.03300,…", spec.shortLabel)
        assertEquals("25.03300, 121.56540", spec.name)
    }

    @Test
    fun specs_trimsName() {
        val trimmed = fav(1, "  家 ")
        val spec = FavoriteShortcuts.specs(listOf(trimmed), 4).single()
        assertEquals("家", spec.name)
        assertEquals("家", spec.shortLabel)
    }

    @Test
    fun toDisable_returnsPinnedFavoritesNotInCurrent() {
        val kept = fav(2, "家")
        val removed = fav(1, "舊")
        val disabled = FavoriteShortcuts.toDisable(
            listOf(FavoriteShortcuts.idFor(removed), FavoriteShortcuts.idFor(kept), "other"),
            listOf(kept),
        )
        assertEquals(listOf(FavoriteShortcuts.idFor(removed)), disabled)
    }

    @Test
    fun toDisable_emptyWhenAllCurrent() {
        val kept = fav(2, "家")
        val disabled = FavoriteShortcuts.toDisable(listOf(FavoriteShortcuts.idFor(kept)), listOf(kept))
        assertTrue(disabled.isEmpty())
    }

    @Test
    fun toDisable_keepsPinnedFavoriteOutsideTopFour() {
        val favorites = (6L downTo 1L).map { id -> fav(id, "地點$id") }
        val oldest = favorites.last()
        val removed = fav(9, "已刪")
        val disabled = FavoriteShortcuts.toDisable(
            listOf(FavoriteShortcuts.idFor(oldest), FavoriteShortcuts.idFor(removed)),
            favorites,
        )
        assertEquals(listOf(FavoriteShortcuts.idFor(removed)), disabled)
    }

    @Test
    fun toDisable_disablesReusedIdWithDifferentCreationTime() {
        val reused = Favorite(id = 5, name = "新收藏", point = LatLng(25.0, 121.5), createdAtMillis = 2000L)
        val disabled = FavoriteShortcuts.toDisable(listOf("fav-5-1000"), listOf(reused))
        assertEquals(listOf("fav-5-1000"), disabled)
    }

    @Test
    fun parse_wrongActionReturnsNull() {
        assertNull(FavoriteShortcuts.parse("android.intent.action.MAIN", 25.0, 121.0, "家"))
        assertNull(FavoriteShortcuts.parse(null, 25.0, 121.0, "家"))
    }

    @Test
    fun parse_missingOrInvalidCoordsReturnsNull() {
        val action = FavoriteShortcuts.ACTION
        assertNull(FavoriteShortcuts.parse(action, null, 121.0, "家"))
        assertNull(FavoriteShortcuts.parse(action, 25.0, null, "家"))
        assertNull(FavoriteShortcuts.parse(action, Double.NaN, 121.0, "家"))
        assertNull(FavoriteShortcuts.parse(action, 25.0, Double.NaN, "家"))
        assertNull(FavoriteShortcuts.parse(action, Double.POSITIVE_INFINITY, 121.0, "家"))
        assertNull(FavoriteShortcuts.parse(action, 25.0, Double.POSITIVE_INFINITY, "家"))
        assertNull(FavoriteShortcuts.parse(action, 90.0001, 121.0, "家"))
        assertNull(FavoriteShortcuts.parse(action, -90.0001, 121.0, "家"))
        assertNull(FavoriteShortcuts.parse(action, 25.0, 180.0001, "家"))
        assertNull(FavoriteShortcuts.parse(action, 25.0, -180.0001, "家"))
    }

    @Test
    fun parse_boundaryCoordsAccepted() {
        assertNotNull(FavoriteShortcuts.parse(FavoriteShortcuts.ACTION, 90.0, 180.0, "北極"))
        assertNotNull(FavoriteShortcuts.parse(FavoriteShortcuts.ACTION, -90.0, -180.0, "南極"))
    }

    @Test
    fun parse_validReturnsJump() {
        assertEquals(
            ShortcutJump(LatLng(25.033, 121.5654), "家"),
            FavoriteShortcuts.parse(FavoriteShortcuts.ACTION, 25.033, 121.5654, "家"),
        )
    }

    @Test
    fun parse_blankOrNullNameUsesCoords() {
        val fromNull = FavoriteShortcuts.parse(FavoriteShortcuts.ACTION, 25.033, 121.5654, null)
        assertEquals("25.03300, 121.56540", fromNull?.name)

        val fromBlank = FavoriteShortcuts.parse(FavoriteShortcuts.ACTION, 25.033, 121.5654, "  ")
        assertEquals("25.03300, 121.56540", fromBlank?.name)
    }
}
