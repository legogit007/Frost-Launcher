package app.frostlauncher.core.designsystem

import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.isUnspecified
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class GlassTypographyTest {

    @Test
    fun titles_areSetTighter() {
        listOf(GlassTypography.title1, GlassTypography.title2, GlassTypography.title3).forEach {
            assertThat(it.letterSpacing.isEm).isTrue()
            assertThat(it.letterSpacing.value).isLessThan(0f)
        }
    }

    @Test
    fun textToRead_keepsTheFontsOwnSpacing() {
        val textStyles =
            listOf(GlassTypography.body, GlassTypography.bodyRegular, GlassTypography.caption2)
        textStyles.forEach {
            assertThat(it.letterSpacing.isUnspecified || it.letterSpacing == 0.em).isTrue()
        }
    }

    @Test
    fun bodyText_isAtLeastFourteenSp_forReadingAcrossARoom() {
        listOf(GlassTypography.body, GlassTypography.bodyRegular).forEach {
            assertThat(it.fontSize.value).isAtLeast(14f)
        }
    }
}
