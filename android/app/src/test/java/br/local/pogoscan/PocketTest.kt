package br.local.pogoscan

import org.junit.Assert.*
import org.junit.Test

class PocketTest {
    @Test fun nightModeIsExplicitOrFollowsDevice() {
        assertTrue(Appearance.DARK.isDark(false))
        assertFalse(Appearance.LIGHT.isDark(true))
        assertTrue(Appearance.SYSTEM.isDark(true))
        assertFalse(Appearance.SYSTEM.isDark(false))
        assertEquals(Appearance.SYSTEM, Appearance.from("obsolete"))
    }

    @Test fun arcLevelIsValidatedBeforePersisting() {
        assertEquals(50, arcLevel("50"))
        assertEquals(10, arcLevel(" 10 "))
        for (bad in listOf("", "9", "51", "20.5", "xyz")) assertNull(arcLevel(bad))
    }

    @Test fun dexSearchHandlesAccentNumberAndForm() {
        val dex = Catalog.bundled { java.io.File("src/main/assets/$it").readText() }.dex
        assertTrue(dexMatches(dex.byId.getValue("flabebe"), "flabebe"))
        assertTrue(dexMatches(dex.byId.getValue("darumaka_galarian"), "galar"))
        assertTrue(dexMatches(dex.byId.getValue("charizard"), "6"))
        assertFalse(dexMatches(dex.byId.getValue("charizard"), "66"))
    }
}
