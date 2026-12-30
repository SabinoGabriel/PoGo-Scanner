package br.local.pogoscan

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class CollectionReviewTest {
    private val calc = Calc(dex)
    private val advisor = Advisor(calc)
    private fun sample(id: Long, iv: Ivs = Ivs(4, 3, 3)): Scan {
        val sp = dex.byId.getValue("rattata")
        val cpm = dex.row(20.0).cpm
        return Scan(id, id, "", sp.id, dex.cp(sp, iv, cpm), dex.hp(sp, iv, cpm), iv, 20.0, false, uid = "x$id")
    }

    @Test fun duplicateGroupsRequireSameNumbersAndCompatibleDate() {
        val a = sample(1).copy(caught = "2026-01-01")
        val b = a.copy(id = 2, caught = "2026-01-02")
        assertTrue(duplicateIds(listOf(a,b)).isEmpty())
        assertEquals(setOf(1L,2L,3L), duplicateIds(listOf(a,b,sample(3),sample(4).copy(shadow = true),sample(5).copy(trashedAt = 100))))
        assertEquals(10000, duplicateIds((1L..10000L).map { sample(it) }).size)
    }

    @Test fun safeSuggestionsExcludeImportantRecords() {
        val list = listOf(sample(1,Ivs(15,15,15)),sample(2).copy(shadow = true),sample(3).copy(pinned = true),
            sample(4,Ivs(0,0,0)),sample(5).copy(trashedAt = 5),sample(6).copy(species = ""))
        val out = advisor.adviseAll(list)
        for (id in 1L..4L) assertEquals(Verdict.KEEP, out.getValue(id).verdict)
        assertFalse(5L in out)
        assertEquals(Verdict.REVIEW,out.getValue(6L).verdict)
        assertTrue(advisor.searches(list, emptyList()).isEmpty())
        assertEquals(1L, CollectionReview.defenders(calc.dex, list).first().id)
        assertFalse(CollectionReview.defenders(calc.dex,list).any { it.shadow || it.trashedAt > 0 })
    }

    @Test fun manualProtectionSurvivesRefreshMergeAndCsv() {
        val one = sample(1).copy(pinned = true)
        assertTrue(one.refreshed(sample(2)).pinned)
        assertTrue(sample(2).updatedWith(one).pinned)
        val text = Csv.write(listOf(one),dex) { emptyList() }
        assertEquals(one.copy(id = 0), Csv.read(text,dex).first.single())
    }

    companion object {
        private val dex = Catalog.bundled { File("src/main/assets/$it").readText() }.dex
    }
}
