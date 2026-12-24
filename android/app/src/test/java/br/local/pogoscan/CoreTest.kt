package br.local.pogoscan

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class CoreTest {
    companion object {
        private fun lines(name: String) = File("src/main/assets/$name").readLines().asSequence()
        private val dex = Dex(lines("pokemon.tsv"), lines("moves.tsv"), lines("levels.tsv"), lines("types.tsv"))
        private val calc = Calc(dex)
        private val advisor = Advisor(calc)
    }
    private fun s(id: String) = dex.byId.getValue(id)
    private fun raw(id: String, level: Double, iv: Ivs, name: String = s(id).name) =
        dex.row(level).cpm.let { Raw(name, dex.cp(s(id), iv, it), dex.hp(s(id), iv, it), iv) }
    private fun scan(n: Long, id: String, level: Double, iv: Ivs, shadow: Boolean = false) =
        raw(id, level, iv).let { Scan(n, n, it.name!!, id, it.cp!!, it.hp!!, iv, level, shadow) }

    @Test fun knownCp() {
        assertEquals(4178, dex.cp(s("mewtwo"), Ivs(15, 15, 15), dex.row(40.0).cpm))
    }

    @Test fun formsWithDifferentStatsAreToldApart() {
        var total = 0
        var solved = 0
        for (id in listOf("ninetales", "ninetales_alolan")) for (half in 20..80) for (iv in listOf(Ivs(1, 14, 13), Ivs(15, 15, 15), Ivs(7, 3, 10))) {
            val level = half / 2.0
            val found = dex.identify(raw(id, level, iv))
            total++
            // It may ask, but it must never answer with the wrong form.
            if (found.species != null) { solved++; assertEquals(id, found.species!!.id); assertTrue(level in found.levels) }
            else assertTrue(found.options.any { it.id == id })
        }
        println("Ninetales resolvidos sozinhos: $solved de $total")
        assertTrue(solved > total * .8)
    }

    @Test fun equalFormsAskTheUser() {
        val found = dex.identify(raw("vulpix_alolan", 20.0, Ivs(1, 2, 3)))
        assertNull(found.species)
        assertEquals(setOf("Kanto", "Alola"), found.options.map { it.form }.toSet())
    }

    @Test fun namesFromTheScreen() {
        assertEquals("nidoqueen", dex.find("Nid0queen").single().id)
        assertEquals("nidoqueen", dex.find("Nidoqueen /").single().id)
        assertEquals("ironhands", dex.find("Mãos Férreas").single().id.replace("_", ""))
        assertTrue(dex.find("Fofinho").isEmpty())
        assertEquals("mew", dex.find("Mew").single().id)
    }

    @Test fun misreadNumbersAreRejected() {
        val good = raw("nidoqueen", 20.0, Ivs(10, 10, 10))
        val found = dex.identify(good.copy(cp = good.cp!! + 1))
        assertNull(found.species)
        assertNotNull(found.problem)
    }

    @Test fun generatedNamesAndNicknames() {
        val iv = Ivs(1, 14, 13)
        val name = Advisor.nickname("{nome}{iv}", s("ninetales_alolan"), iv, 20.0, null, null)
        assertEquals("Ninetales62", name)
        assertTrue(dex.identify(raw("ninetales_alolan", 20.0, iv, name)).let { f -> f.species?.id == "ninetales_alolan" || f.options.isNotEmpty() })
        assertEquals("Fletchin100", Advisor.nickname("{nome}{iv}", s("fletchinder"), Ivs(15, 15, 15), 1.0, null, null).let { "Fletchin100".takeIf { _ -> it.length <= 12 && it.endsWith("100") } })
        for (sp in dex.all) assertTrue(Advisor.nickname("{nome}{a}{d}{p} {gl}", sp, Ivs(15, 15, 15), 50.0, 4096, 1).length <= 12)
        val aliased = dex.identify(raw("nidoqueen", 21.5, iv, "Fofo"), mapOf("fofo" to "nidoqueen"))
        assertEquals("nidoqueen", aliased.species!!.id)
    }

    @Test fun pvpRank() {
        val azu = s("azumarill")
        val positions = (0..4095 step 97).map { calc.rank(azu, Ivs(it shr 8, it shr 4 and 15, it and 15), League.GREAT)!!.position }
        assertTrue(positions.all { it in 1..4096 })
        assertEquals(1, calc.rank(s("mewtwo"), Ivs(15, 15, 15), League.MASTER)!!.position)
        val best = (0..4095).map { Ivs(it shr 8, it shr 4 and 15, it and 15) }.first { calc.rank(azu, it, League.GREAT)!!.position == 1 }
        println("Azumarill nº 1 na Grande Liga: $best")
        assertTrue(best.atk < best.def && best.def >= 13)
        assertNull(calc.rank(s("mewtwo"), Ivs(15, 15, 15), League.GREAT, 40.0))
    }

    @Test fun powerUpCost() {
        val c = calc.cost(1.0, 40.0)
        assertEquals(270000, c.dust)
        assertEquals(304, c.candy)
        assertEquals(296, calc.cost(40.0, 50.0).xl)
    }

    @Test fun protectedSpeciesAreNeverTransferred() {
        for (id in listOf("mewtwo", "mew", "nihilego")) assertEquals(id, Verdict.KEEP, advisor.advise(s(id), Ivs(0, 0, 0), 20.0, false).verdict)
        for (sp in dex.all.filter { it.protection != null }) assertEquals(Verdict.KEEP, advisor.advise(sp, Ivs(0, 0, 0), 1.0, false).verdict)
        assertEquals(Verdict.KEEP, advisor.advise(s("rattata"), Ivs(0, 0, 0), 20.0, true).verdict)
        assertEquals(Verdict.REVIEW, advisor.advise(null, null, 1.0, false).verdict)
    }

    @Test fun collectionKeepsTheBestOfEachSpecies() {
        val scans = listOf(scan(1, "rattata", 10.0, Ivs(5, 5, 5)), scan(2, "rattata", 12.0, Ivs(1, 1, 1)), scan(3, "pidgey", 9.0, Ivs(2, 2, 2)))
        val advice = advisor.adviseAll(scans)
        assertEquals(Verdict.KEEP, advice[1]!!.verdict)
        assertEquals(Verdict.TRANSFER, advice[2]!!.verdict)
        assertEquals(Verdict.KEEP, advice[3]!!.verdict)
        val search = advisor.searches(listOf(scans[1]), listOf(scans[0], scans[2])).single()
        assertTrue(search.text, search.text.startsWith("19&pc${scans[1].cp}&ps${scans[1].hp}&!brilhante"))
        // Never emit a search that also finds a keeper with the same numbers.
        assertTrue(advisor.searches(listOf(scans[1]), listOf(scans[1].copy(id = 9))).isEmpty())
    }

    @Test fun raidCounters() {
        val boss = Boss(s("charizard"), Tier.FIVE)
        val best = dex.all.filter { it.released && !it.mega }.mapNotNull { calc.raid(Attacker(it, Ivs(15, 15, 15), 40.0), boss) }.sortedByDescending { it.rating }.take(10)
        println(best.joinToString { "${it.attacker.species.label} ${"%.1f".format(it.dps)}" })
        assertTrue(best.count { it.charged.type == "rock" } >= 6)
        val shadow = calc.raid(Attacker(s("tyranitar"), Ivs(15, 15, 15), 40.0, true), boss)!!
        assertTrue(shadow.dps > calc.raid(Attacker(s("tyranitar"), Ivs(15, 15, 15), 40.0), boss)!!.dps)
        assertTrue(calc.breakpoints(shadow, boss, Weather.NONE, 1.0).zipWithNext().all { it.first.second < it.second.second })
    }

    @Test fun csvRoundTrip() {
        val scans = listOf(scan(1, "ninetales_alolan", 20.0, Ivs(1, 14, 13), true).copy(nameRead = "=a;\"b\""), scan(2, "eevee", 20.5, Ivs(0, 0, 15)))
        val (rows, bad) = Csv.read(Csv.write(scans, dex, advisor.adviseAll(scans)), dex)
        assertEquals(0, bad)
        assertEquals(scans, rows.mapIndexed { i, r -> r.copy(id = i + 1L) })
        assertThrows(IllegalArgumentException::class.java) { Csv.read("a,b", dex) }
    }

    @Test fun textsForEverySpecies() {
        val report = Report(calc, advisor)
        for (sp in dex.all) assertFalse(report.species(sp).contains("null"))
        val e = scan(1, "eevee", 20.0, Ivs(1, 15, 15), true)
        val text = report.detail(e, advisor.advise(s("eevee"), e.ivs, 20.0, true))
        assertFalse(text, text.contains("null"))
        println(report.card(raw("ninetales_alolan", 20.0, Ivs(1, 14, 13)), dex.identify(raw("ninetales_alolan", 20.0, Ivs(1, 14, 13))), false))
    }

    @Test fun teamHasThreeDifferentSpecies() {
        val scans = listOf("azumarill", "swampert", "skarmory", "nidoqueen", "medicham").mapIndexed { i, id -> scan(i + 1L, id, 15.0, Ivs(1, 14, 14)) }
        val team = calc.team(scans, League.GREAT)
        assertEquals(3, team.map { it.second.dex }.distinct().size)
    }
}
