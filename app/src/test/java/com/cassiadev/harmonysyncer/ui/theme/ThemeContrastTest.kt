package com.cassiadev.harmonysyncer.ui.theme

import com.cassiadev.harmonysyncer.tests.ThemeContrastSuite
import org.junit.Test

class ThemeContrastTest {
    @Test fun `light colors match the design asset`() = ThemeContrastSuite.lightColorsMatchTheDesignAsset()
    @Test fun `component roles are derived from the brand palette`() =
        ThemeContrastSuite.componentRolesAreDerivedFromTheBrandPalette()

    @Test fun `text pairs meet WCAG AA contrast in both schemes`() =
        ThemeContrastSuite.textPairsMeetWcagAaContrastInBothSchemes()
}
