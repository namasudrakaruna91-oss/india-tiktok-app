package com.example

import com.example.ui.util.KeepScreenOnRegistry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeepScreenOnTest {

    @Test
    fun `single video turns screen awake on when playing and off when paused`() {
        val registry = KeepScreenOnRegistry()
        val window = Any()
        val player = Any()

        assertFalse(registry.isKeepOn(window))
        assertTrue(registry.update(window, player, true))
        assertTrue(registry.isKeepOn(window))

        assertFalse(registry.update(window, player, false))
        assertFalse(registry.isKeepOn(window))
    }

    @Test
    fun `inactive pager video does not clear active video keep screen on flag`() {
        val registry = KeepScreenOnRegistry()
        val window = Any()
        val activePlayer = Any()
        val preloadedPlayer = Any()

        assertTrue(registry.update(window, activePlayer, true))
        // Offscreen/preloaded page reports false — must keep screen ON for active player
        assertTrue(registry.update(window, preloadedPlayer, false))
        assertTrue(registry.isKeepOn(window))

        // User leaves or pauses active player — now flag clears
        assertFalse(registry.update(window, activePlayer, false))
        assertFalse(registry.isKeepOn(window))
    }

    @Test
    fun `multiple windows track keep screen on independently`() {
        val registry = KeepScreenOnRegistry()
        val activityWindow = Any()
        val dialogWindow = Any()
        val feedPlayer = Any()
        val cameraPlayer = Any()

        assertTrue(registry.update(activityWindow, feedPlayer, true))
        assertTrue(registry.update(dialogWindow, cameraPlayer, true))
        assertFalse(registry.update(dialogWindow, cameraPlayer, false))
        assertTrue(registry.isKeepOn(activityWindow))
        assertFalse(registry.isKeepOn(dialogWindow))
    }
}
