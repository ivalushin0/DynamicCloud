package app.dynamiccloud

import android.content.SharedPreferences
import app.dynamiccloud.core.EventType
import app.dynamiccloud.core.FlashlightLive
import app.dynamiccloud.core.Gesture
import app.dynamiccloud.core.GestureAction
import app.dynamiccloud.core.HotspotLive
import app.dynamiccloud.core.IslandHub
import app.dynamiccloud.core.PlayerBackground
import app.dynamiccloud.core.Settings
import app.dynamiccloud.core.SettingsStore
import app.dynamiccloud.core.defaultColor
import app.dynamiccloud.ui.island.parseAlarmDisplay
import app.dynamiccloud.util.compareVersions
import app.dynamiccloud.util.formatDuration
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

@OptIn(ExperimentalCoroutinesApi::class)
class CoreAuditTest {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    private fun stubPrefs(): SharedPreferences =
        Proxy.newProxyInstance(
            SharedPreferences::class.java.classLoader,
            arrayOf(SharedPreferences::class.java),
        ) { _, method, _ ->
            when (method.name) {
                "getString" -> null
                "getBoolean" -> false
                "getInt" -> 0
                "getLong" -> 0L
                "getFloat" -> 0f
                else -> null
            }
        } as SharedPreferences

    @Test
    fun formatDurationHandlesEdgeCases() {
        assertEquals("0:00", formatDuration(-5_000))
        assertEquals("0:00", formatDuration(0))
        assertEquals("0:05", formatDuration(5_000))
        assertEquals("1:23", formatDuration(83_000))
        assertEquals("1:01:01", formatDuration(3_661_000))
    }

    @Test
    fun settingsJsonBackwardCompatibility() {
        val deviceSaved = json.decodeFromString<Settings>("""{"eventTextSp":15,"playerBackground":"COVER_COLOR"}""")
        assertEquals(15, deviceSaved.eventTextSp)
        assertEquals(PlayerBackground.COVER_COLOR, deviceSaved.playerBackground)

        @Suppress("DEPRECATION")
        val legacyGesture = json.decodeFromString<Settings>("""{"gestures":{"TAP":"OPEN_LAST_NOTIFICATION"}}""")
        @Suppress("DEPRECATION")
        assertEquals(GestureAction.OPEN_LAST_NOTIFICATION, legacyGesture.gestures[Gesture.TAP])
    }

    @Test
    fun parseAlarmDisplayExtractsTimeAndDropsHelperText() {
        val (primary1, sub1) = parseAlarmDisplay("пт 08:50 • Чтобы выключить, нажмите", "Будильник")
        assertEquals("пт 08:50", primary1)
        assertNull(sub1)

        val (primary2, sub2) = parseAlarmDisplay("07:30 · Утренняя пробежка", "Будильник")
        assertEquals("07:30", primary2)
        assertEquals("Утренняя пробежка", sub2)

        val (primary3, sub3) = parseAlarmDisplay("", "Будильник")
        assertEquals("Будильник", primary3)
        assertNull(sub3)
    }

    @Test
    fun compareVersionsHandlesGitHubTagsAndSegments() {
        assertTrue(compareVersions("0.17", "0.16") > 0)
        assertEquals(0, compareVersions("v0.16", "0.16"))
        assertTrue(compareVersions("0.16.1", "0.16") > 0)
        assertTrue(compareVersions("1.0", "0.99") > 0)
        assertTrue(compareVersions("0.15", "0.16") < 0)
        assertTrue(compareVersions("v0.17-beta", "0.16") > 0)
    }

    @Test
    fun eventDefaultColorsAreOpaque() {
        for (type in EventType.entries) {
            val c = type.defaultColor
            assertEquals("Expected opaque color for $type", 0xFF, c ushr 24)
        }
    }

    @Test
    fun hubRemoveAndRemoveWhereCleanExpandedState() {
        val scope = TestScope(StandardTestDispatcher())
        val hub = IslandHub(scope, SettingsStore(stubPrefs()))
        val torch = FlashlightLive(true)
        val hotspot = HotspotLive(true)

        hub.put(torch)
        hub.put(hotspot)
        hub.expand(torch.key)
        assertTrue(hub.state.value.expanded)
        assertEquals(torch.key, hub.state.value.expandedKey)

        hub.remove(torch.key)
        assertFalse(hub.state.value.expanded)
        assertNull(hub.state.value.expandedKey)
        assertTrue(hotspot.key in hub.state.value.lives)

        hub.expand(hotspot.key)
        hub.removeWhere { it is HotspotLive }
        assertFalse(hub.state.value.expanded)
        assertNull(hub.state.value.expandedKey)
        assertTrue(hub.state.value.lives.isEmpty())
    }
}
