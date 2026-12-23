package app.frostlauncher.system

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MenuKeyTest {

    private val menuKey = MenuKey(holdMillis = 400)

    @Test
    fun shortPress_actsOnRelease() {
        assertThat(menuKey.onDown(repeatCount = 0, heldMillis = 0)).isFalse()

        assertThat(menuKey.onUp(heldMillis = 120)).isEqualTo(MenuKey.Release.Press)
    }

    @Test
    fun hold_actsOnce_whileStillHeld_andItsReleaseDoesNothing() {
        menuKey.onDown(repeatCount = 0, heldMillis = 0)

        assertThat(menuKey.onDown(repeatCount = 1, heldMillis = 400)).isTrue()
        assertThat(menuKey.onDown(repeatCount = 2, heldMillis = 450)).isFalse()
        assertThat(menuKey.onUp(heldMillis = 600)).isEqualTo(MenuKey.Release.None)
    }

    @Test
    fun repeatsBeforeTheHoldTime_areStillAPress() {
        menuKey.onDown(repeatCount = 0, heldMillis = 0)

        assertThat(menuKey.onDown(repeatCount = 1, heldMillis = 200)).isFalse()
        assertThat(menuKey.onUp(heldMillis = 250)).isEqualTo(MenuKey.Release.Press)
    }

    @Test
    fun remoteThatSendsNoRepeats_holdActsOnRelease() {
        menuKey.onDown(repeatCount = 0, heldMillis = 0)

        assertThat(menuKey.onUp(heldMillis = 700)).isEqualTo(MenuKey.Release.Hold)
    }

    @Test
    fun releaseWithoutItsPress_doesNothing() {
        assertThat(menuKey.onUp(heldMillis = 100)).isEqualTo(MenuKey.Release.None)
        assertThat(menuKey.onDown(repeatCount = 3, heldMillis = 900)).isFalse()
        assertThat(menuKey.onUp(heldMillis = 950)).isEqualTo(MenuKey.Release.None)
    }

    @Test
    fun pressAfterAHold_isAPress() {
        menuKey.onDown(repeatCount = 0, heldMillis = 0)
        menuKey.onDown(repeatCount = 1, heldMillis = 400)
        menuKey.onUp(heldMillis = 500)

        menuKey.onDown(repeatCount = 0, heldMillis = 0)
        assertThat(menuKey.onUp(heldMillis = 80)).isEqualTo(MenuKey.Release.Press)
    }
}
