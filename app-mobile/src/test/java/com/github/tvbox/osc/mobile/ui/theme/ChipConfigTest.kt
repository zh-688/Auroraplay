package com.github.tvbox.osc.mobile.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class ChipConfigTest {
    @Test fun chipDefaultsAreRoomierThan28x32() {
        val d = ThemeConfig()
        assertEquals(32, d.chipHeightDp)
        assertEquals(6, d.chipRowGapDp)
        assertEquals(6, d.homeCategorySpacingDp)
        assertEquals(6, d.filterItemSpacingDp)
    }

    @Test fun chipFieldsRoundTripThroughThemeCodec() {
        val config = ThemeConfig(chipHeightDp = 36, chipRowGapDp = 10)
        val decoded = requireNotNull(ThemeCodec.decode(ThemeCodec.encode(config)))
        assertEquals(36, decoded.chipHeightDp)
        assertEquals(10, decoded.chipRowGapDp)
    }

    @Test fun oldThemeCodeWithoutChipFieldsFallsBackToDefaults() {
        val decoded = requireNotNull(ThemeCodec.decode("""{"v":2,"accent":"#2F45FF"}"""))
        assertEquals(32, decoded.chipHeightDp)
        assertEquals(6, decoded.chipRowGapDp)
    }

    @Test fun chipValuesAreClampedToRanges() {
        val decoded = requireNotNull(
            ThemeCodec.decode("""{"v":2,"accent":"#2F45FF","chipHeightDp":99,"chipRowGapDp":-3}"""),
        )
        assertEquals(ThemeConfig.CHIP_HEIGHT_RANGE.last, decoded.chipHeightDp)
        assertEquals(ThemeConfig.CHIP_ROW_GAP_RANGE.first, decoded.chipRowGapDp)
    }

    @Test fun oldDefaultColumnSpacing4MovesTo6CustomValuesKept() {
        val migrated = migrateChipSpacingDefault4To6(
            ThemeConfig(homeCategorySpacingDp = 4, filterItemSpacingDp = 12),
        )
        assertEquals(6, migrated.homeCategorySpacingDp)
        assertEquals(12, migrated.filterItemSpacingDp)
    }
}
