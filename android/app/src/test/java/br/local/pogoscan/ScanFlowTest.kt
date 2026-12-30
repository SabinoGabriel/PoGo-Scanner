package br.local.pogoscan

import java.io.File
import kotlin.math.*
import org.junit.Assert.*
import org.junit.Test

class ScanFlowTest {
    private val dex = Catalog.bundled { File("src/main/assets/$it").readText() }.dex
    private val old = Scan(8, 10, "Pingo", "voltorb", 189, 48, Ivs(1,4,10), 8.0, false,
        uid = "preservar", caught = "2024-02-29")
    private val plain = Raw("Voltorb", old.cp, old.hp, old.ivs)

    @Test fun onlyOneExistingCompatibleRecordCanResolveAnAmbiguousForm() {
        val read = dex.identify(plain)
        assertEquals(old, read.onlySavedOption(listOf(old)))
        assertNull(read.onlySavedOption(emptyList()))
        assertNull(read.onlySavedOption(listOf(old, old.copy(id=9))))
        assertNull(read.onlySavedOption(listOf(old, old.copy(id=9,species="voltorb_hisuian"))))
        assertNull(read.onlySavedOption(listOf(old.copy(species="pikachu"))))
        assertNull(read.onlySavedOption(listOf(old.copy(ivs=Ivs(0,4,10)))))
        val dated = dex.identify(plain.copy(clues=Clues(caught="2026-01-01")))
        assertNull(dated.onlySavedOption(listOf(old)))
        assertEquals(old.id, dated.onlySavedOption(listOf(old.copy(caught=null)))?.id)
        val galar = Scan(10,20,"Darumaka","darumaka_galarian",1087,130,Ivs(4,13,9),29.0,true)
        val daru = dex.identify(Raw("Darumaka",1087,130,galar.ivs))
        assertEquals(galar, daru.onlySavedOption(listOf(galar)))
        assertNull(dex.identify(plain.copy(ivs=null)).onlySavedOption(listOf(old)))
    }

    @Test fun differentDateRequiresConfirmationUnlessAlreadySavedWithThatDate() {
        val other = old.copy(time=50, nameRead="Novo", caught="2025-03-02")
        assertEquals(listOf(old), other.dateConflicts(listOf(old)))
        assertEquals(old.caught, old.refreshed(other).caught)
        assertEquals(old.uid, old.refreshed(other).uid)
        assertTrue(other.dateConflicts(listOf(old,other)).isEmpty())
        assertTrue(other.copy(caught=null).dateConflicts(listOf(old)).isEmpty())
        assertTrue(other.copy(cp=201).dateConflicts(listOf(old)).isEmpty())
        assertTrue(other.copy(species="voltorb_hisuian").dateConflicts(listOf(old)).isEmpty())
        assertTrue(other.copy(ivs=Ivs(2,4,10)).dateConflicts(listOf(old)).isEmpty())
    }

    @Test fun manualNumbersStillRequireKnownSpeciesAndConsistentStats() {
        val s = dex.byId.getValue("oranguru")
        val r = Raw("Guru",1461,138,null, Clues(caught="2026-07-12"))
        assertNull(dex.manualReading(r,s,listOf(1461,138,2,null,9)))
        assertNull(dex.manualReading(r,s,listOf(1461,138,2,11,16)))
        assertNull(dex.manualReading(r,s,listOf(1461,138,2,11,8)))
        val checked = dex.manualReading(r,s,listOf(1461,138,2,11,9))!!
        assertEquals(23.0, checked.levels.single(), .0)
        assertEquals(r.clues.caught, checked.raw.clues.caught)
        assertEquals("Guru", checked.raw.name)
    }

    @Test fun arcIsInformationalAndUsesTrainerLimit() {
        assertEquals(106.2, LevelArc.angle(dex,16.0,50), .15)
        assertEquals(131.2, LevelArc.angle(dex,23.0,50), 1.0)
        assertEquals(180.0, LevelArc.angle(dex,40.0,40), .0001)
        assertEquals(ArcState.CALCULATED, LevelArc.state(131.2,null))
        assertEquals(ArcState.CONFIRMED, LevelArc.state(131.2,133.0))
        assertEquals(ArcState.DIVERGENT, LevelArc.state(131.2,123.0))
    }

    @Test fun onlyAnIsolatedWhitePointCanConfirmTheArc() {
        val pixels = IntArray(540 * 1121)
        assertNull(LevelArc.detect(pixels,1121))
        val point = LevelArc.point(540,131.2)
        for (y in 0..500) for (x in 0..539)
            if (hypot(x-point.first, y-point.second) < 5.0) pixels[y*540+x] = 0xffffff
        assertEquals(131.2,LevelArc.detect(pixels,1121)!!,1.0)
        pixels.fill(0xffffff)
        assertNull(LevelArc.detect(pixels,1121))
    }
}
