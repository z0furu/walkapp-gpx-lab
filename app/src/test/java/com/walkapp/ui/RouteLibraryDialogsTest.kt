package com.walkapp.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.walkapp.geo.LatLng
import com.walkapp.route.Route
import com.walkapp.route.SavedRoute
import com.walkapp.route.SavedRoutesStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * 「存成路線」與「我的路線」對話框的畫面測試（Robolectric，在 JVM 上跑）。
 * 用 NATIVE 繪圖模式，原因見 ControlPanelTest。
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RouteLibraryDialogsTest {

    @get:Rule
    val compose = createComposeRule()

    private val a = LatLng(25.0330, 121.5654)
    private val b = LatLng(25.0340, 121.5654)
    private val c = LatLng(25.0350, 121.5660)

    private fun saved(id: Long, name: String) =
        SavedRoute(id, name, listOf(a, c), Route(listOf(a, b, c)), savedAtMillis = 0L)

    // ── 存成路線 ──

    @Test
    fun saveDialog_savesTypedName() {
        var savedName: String? = null
        compose.setContent {
            SaveRouteDialog(meters = 1234.0, onSave = { savedName = it }, onDismiss = {})
        }

        compose.onNode(hasSetTextAction()).performTextInput("河堤")
        compose.onNodeWithText("儲存").performClick()

        assertEquals("河堤", savedName)
    }

    @Test
    fun saveDialog_emptyName_isPassedThrough() {
        var savedName: String? = null
        compose.setContent {
            SaveRouteDialog(meters = 1234.0, onSave = { savedName = it }, onDismiss = {})
        }

        compose.onNodeWithText("儲存").performClick()

        // 留空時由 SavedRoutesStore 改用預設名稱（SavedRoutesStoreTest 另外測）。
        assertEquals("", savedName)
    }

    @Test
    fun saveDialog_longPastedName_isCutToLimit() {
        var savedName: String? = null
        compose.setContent {
            SaveRouteDialog(meters = 1234.0, onSave = { savedName = it }, onDismiss = {})
        }

        compose.onNode(hasSetTextAction()).performTextInput("路".repeat(SavedRoutesStore.MAX_NAME + 10))
        compose.onNodeWithText("儲存").performClick()

        assertEquals("路".repeat(SavedRoutesStore.MAX_NAME), savedName)
    }

    @Test
    fun saveDialog_cancel_dismissesWithoutSaving() {
        var savedName: String? = null
        var dismissed = false
        compose.setContent {
            SaveRouteDialog(meters = 1234.0, onSave = { savedName = it }, onDismiss = { dismissed = true })
        }

        compose.onNodeWithText("取消").performClick()

        assertTrue(dismissed)
        assertNull(savedName)
    }

    // ── 我的路線 ──

    @Test
    fun routesDialog_empty_showsHint() {
        compose.setContent {
            SavedRoutesDialog(routes = emptyList(), onLoad = {}, onDelete = {}, onDismiss = {})
        }

        compose.onNodeWithText(
            "還沒有儲存的路線。規劃路線或使用「匯入 GPX」後，按「存成路線」即可加入清單。"
        ).assertIsDisplayed()
    }

    @Test
    fun routesDialog_listsRoutes_andLoadsTappedOne() {
        val first = saved(2, "河堤")
        val second = saved(1, "公園")
        var loaded: SavedRoute? = null
        compose.setContent {
            SavedRoutesDialog(routes = listOf(first, second), onLoad = { loaded = it }, onDelete = {}, onDismiss = {})
        }

        compose.onNodeWithText("河堤").assertExists()
        compose.onNodeWithText("公園").assertExists()
        compose.onAllNodesWithText(RouteLibraryText.subtitle(first.route.totalLength, 2)).onFirst().assertExists()

        compose.onNodeWithText("公園").performClick()

        assertEquals(second, loaded)
    }

    @Test
    fun routesDialog_delete_asksFirst_thenDeletes() {
        val target = saved(1, "河堤")
        var deleted: SavedRoute? = null
        compose.setContent {
            SavedRoutesDialog(routes = listOf(target), onLoad = {}, onDelete = { deleted = it }, onDismiss = {})
        }

        compose.onNodeWithText("刪除").performClick()

        compose.onNodeWithText(RouteLibraryText.confirmDelete("河堤")).assertExists()
        assertNull(deleted)

        compose.onNodeWithTag(RouteLibraryTags.CONFIRM_DELETE).performClick()

        assertEquals(target, deleted)
        compose.onNodeWithText(RouteLibraryText.confirmDelete("河堤")).assertDoesNotExist()
    }

    @Test
    fun routesDialog_delete_cancelKeepsRoute() {
        var deleted: SavedRoute? = null
        compose.setContent {
            SavedRoutesDialog(routes = listOf(saved(1, "河堤")), onLoad = {}, onDelete = { deleted = it }, onDismiss = {})
        }

        compose.onNodeWithText("刪除").performClick()
        compose.onNodeWithText("取消").performClick()

        assertNull(deleted)
        compose.onNodeWithText(RouteLibraryText.confirmDelete("河堤")).assertDoesNotExist()
    }

    @Test
    fun routesDialog_close_dismisses() {
        var dismissed = false
        compose.setContent {
            SavedRoutesDialog(routes = emptyList(), onLoad = {}, onDelete = {}, onDismiss = { dismissed = true })
        }

        compose.onNodeWithText("關閉").performClick()

        assertTrue(dismissed)
    }
}
