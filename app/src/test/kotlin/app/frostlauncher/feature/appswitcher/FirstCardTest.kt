package app.frostlauncher.feature.appswitcher

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class FirstCardTest {

    private val oldestFirst = listOf("com.example.a", "com.example.b", "com.example.c")

    private fun first(from: String?, startOnPrevious: Boolean, apps: List<String> = oldestFirst) =
        firstCard(apps, from, startOnPrevious)

    @Test
    fun byDefault_isWhereHomeWasPressed() {
        assertThat(first("com.example.c", startOnPrevious = false)).isEqualTo("com.example.c")
        assertThat(first(null, startOnPrevious = false)).isNull()
    }

    @Test
    fun startOnPrevious_isTheAppUsedBeforeTheOneLeft() {
        assertThat(first("com.example.c", startOnPrevious = true)).isEqualTo("com.example.b")
    }

    @Test
    fun startOnPrevious_fromTheHomeScreen_isTheNewestApp() {
        assertThat(first(null, startOnPrevious = true)).isEqualTo("com.example.c")
    }

    @Test
    fun startOnPrevious_withNoOtherApp_staysOnTheAppLeft() {
        assertThat(first("com.example.a", startOnPrevious = true, apps = listOf("com.example.a")))
            .isEqualTo("com.example.a")
    }

    @Test
    fun startOnPrevious_withNoApps_isTheHomeScreen() {
        assertThat(first(null, startOnPrevious = true, apps = emptyList())).isNull()
    }

    @Test
    fun startOnPrevious_whenTheAppLeftIsNotListed_isTheNewestApp() {
        assertThat(first("com.example.unlisted", startOnPrevious = true)).isEqualTo("com.example.c")
    }
}
