package br.local.pogoscan

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class PlanningTest {
    private val calc = Calc(dex)
    private val scan = Scan(42, 200, "Fogo", "charmander", 368, 68, Ivs(0,13,15), 15.0, false,
        uid = "permanente", createdAt = 100, caught = "2026-07-12")

    @Test fun charizardUltraIncludesBothEvolutions() {
        val p = Planner(calc, scan)
        val target = p.stages.single { it.species.id == "charizard" }
        val level = p.limit(target, 2500)!!
        assertEquals(35.0, level, 0.0)
        val result = p.project(target, level)
        assertEquals(2500, result.cp)
        assertEquals(158400, result.power.dust)
        assertEquals(125, target.candy)
        assertEquals(275, result.candy)
        assertEquals(40, result.steps)
        assertEquals(0, result.power.xl)
        assertTrue(p.meta().any { it.stage == target && it.league == League.ULTRA && it.rank.position == 1 })
        assertFalse(p.meta().any { it.stage.species.id == "charmeleon" })
    }

    @Test fun noFreeLevelsOrImpossibleTargets() {
        val p = Planner(calc, scan)
        val start = p.stages.first()
        assertEquals(0, p.project(start, 15.0).candy)
        assertNull(p.limit(start, 10))
        for (bad in listOf(14.5, 15.25, 50.5)) assertThrows(IllegalArgumentException::class.java) { p.project(start, bad) }
        assertTrue(p.project(start, 50.0).power.xl > 0)
        assertTrue(Planner(calc, scan.copy(shadow = true)).project(start, 20.0).power.dust > p.project(start, 20.0).power.dust)
    }

    @Test fun correctInPlaceWithStrictValidation() {
        val sp = dex.byId.getValue("oranguru")
        fun edit(cp:Int, iv:Ivs, date:String) = scan.corrected(dex, sp, cp, 138, iv, date, true)
        val fixed = edit(1461, Ivs(2,11,9), "12/07/2026")
        assertEquals(23.0, fixed.level, 0.0)
        assertEquals(scan.uid, fixed.uid)
        assertEquals(scan.id, fixed.id)
        assertEquals(scan.createdAt, fixed.createdAt)
        assertEquals(scan.caught, fixed.caught)
        assertTrue(fixed.shadow)
        assertThrows(IllegalArgumentException::class.java) { edit(1462, Ivs(2,11,9), "") }
        assertThrows(IllegalArgumentException::class.java) { edit(1461, Ivs(2,11,9), "31/02/2026") }
        assertThrows(IllegalArgumentException::class.java) { edit(1461, Ivs(2,16,9), "") }
    }

    @Test fun tradesAndRestrictedBranches() {
        fun machamp(shadow: Boolean) = Planner(calc, scan.copy(species = "machop", shadow = shadow))
            .stages.single { it.species.id == "machamp" }
        assertEquals(125, machamp(false).candy)
        assertEquals(100, machamp(false).tradeSaving)
        assertEquals(0, machamp(true).tradeSaving)
        val baby = Planner(calc, scan.copy(species = "tyrogue"))
        assertEquals(listOf("tyrogue", "hitmontop"), baby.stages.map { it.species.id })
    }

    @Test fun blocksPreserveCustomSeparatorsAndOrder() {
        val model = "{Nome} · {adp}{iv^}"
        assertEquals("{Nome} · {iv^}", NameBlocks.toggle(model, "adp"))
        assertEquals(model + "{s}", NameBlocks.toggle(model, "s"))
        assertEquals("", NameBlocks.toggle("{ IV^ }", "iv^"))
    }

    companion object {
        private val dex = Catalog.bundled { File("src/main/assets/$it").readText() }.dex
    }
}
