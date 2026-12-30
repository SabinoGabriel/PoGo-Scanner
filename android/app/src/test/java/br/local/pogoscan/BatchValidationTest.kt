package br.local.pogoscan

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class BatchValidationTest {
    private val calc = Calc(dex)
    private val advisor = Advisor(calc)
    private val report = Report(calc, advisor)

    @Test fun allIvCombinationsRespectTheLeagueCapAndTies() {
        for ((id, league) in listOf("charizard" to League.ULTRA, "walrein" to League.GREAT,
                "oranguru" to League.GREAT)) {
            val species = dex.byId.getValue(id)
            val products = (0..4095).map { n ->
                val iv = Ivs(n shr 8, n shr 4 and 15, n and 15)
                val row = dex.levels.last { it.level <= 50 && dex.cp(species, iv, it.cpm) <= league.cap }
                val value = (species.atk + iv.atk) * row.cpm * (species.def + iv.def) * row.cpm * dex.hp(species, iv, row.cpm)
                val rank = calc.rank(species, iv, league)!!
                assertEquals(row.level, rank.level, 0.0)
                assertEquals(dex.cp(species, iv, row.cpm), rank.cp)
                assertTrue(rank.cp <= league.cap)
                value to rank.position
            }.sortedByDescending { it.first }
            var ahead = 0
            for ((value, rank) in products) {
                while (products[ahead].first > value + 1e-6) ahead++
                assertEquals(ahead + 1, rank)
            }
        }
    }

    @Test fun tenThousandRecordsKeepIdsAndValidNames() {
        val entries = listOf("charmander", "walrein", "oranguru", "eevee", "voltorb", "darumaka_galarian",
            "machop", "vulpix_alolan", "dragonite", "swampert").map { dex.byId.getValue(it) }
        val scans = List(10_000) { i ->
            val species = entries[i % entries.size]
            val iv = Ivs(i shr 8 and 15, i shr 4 and 15, i and 15)
            val row = dex.levels[i % 80]
            Scan(i+1L, i+100L, species.name + "; \"A\"", species.id, dex.cp(species,iv,row.cpm),
                dex.hp(species,iv,row.cpm), iv, row.level, i % 3 == 0, uid = "test-$i", caught = "2024-10-04")
        }
        val start = System.nanoTime()
        val (restored, skipped) = Csv.read(Csv.write(scans, dex) { emptyList() }, dex)
        assertEquals(0, skipped)
        assertEquals(scans.map { it.copy(id = 0) }, restored)
        assertEquals(10_000, restored.map { it.uid }.toSet().size)
        val result = CollectionReview.analyze(calc, advisor, scans)
        assertEquals(scans.size, result.size)
        val candidates = scans.filter { result[it.id]?.verdict == Verdict.TRANSFER }
        assertTrue(candidates.isNotEmpty())
        assertFalse(candidates.any { it.shadow || it.pinned || it.ivs.total == 0 || it.ivs.percent >= 91 })
        assertTrue(compareFamilies(scans,dex).none { (id, family) ->
            family.position == 1 && result[id]?.verdict == Verdict.TRANSFER
        })
        val team = calc.team(scans, League.GREAT)
        assertEquals(3, team.map { it.first.id }.distinct().size)
        assertEquals(3, team.map { it.second.dex }.distinct().size)
        for (s in scans.take(256)) {
            val choices = PvpNames.all(calc, dex.byId.getValue(s.species), s.ivs, s.level, s.shadow,
                90, true, "{nome}{adp}", "{adp}{liga}{pvp}{nome}")
            assertTrue(choices.isNotEmpty() && choices.all { it.nickname.length in 1..12 })
        }
        val buffer = StringBuilder()
        report.writePvpCsv(scans, buffer)
        val ids = buffer.lineSequence().drop(1).filter { it.isNotBlank() }.map { it.substringBefore(';') }.toSet()
        assertEquals(scans.map { it.uid }.toSet(), ids)
        assertTrue(report.raidCsv(scans).lineSequence().drop(1).any { it.startsWith("test-") })
        println("10k registros, backup, revisão, times e relatórios em ${(System.nanoTime()-start)/1_000_000} ms")
    }

    @Test fun indexedGrowthLookupExcludesTrashOtherIvsAndHigherPc() {
        java.sql.DriverManager.getConnection("jdbc:sqlite::memory:").use { db ->
            db.createStatement().use { st ->
                Schema.create.forEach { st.execute(it) }
                for (id in 1..6) {
                    val cp = if (id == 2) 300 else 100
                    val atk = if (id == 3) 4 else 3
                    val trash = if (id == 4) 200 else 0
                    val level = if (id == 5) 40 else 10
                    st.execute("INSERT INTO scans(id,time,name,species,cp,hp,a,d,s,level,shadow,uid,trashed_at) " +
                        "VALUES($id,$id,'','charmander',$cp,50,$atk,6,9,$level,0,'uid$id',$trash)")
                }
            }
            db.prepareStatement(Schema.GROWTH).use { query ->
                listOf(3,6,9,300,15).forEachIndexed { i, v -> query.setString(i+1, v.toString()) }
                query.executeQuery().use { rows ->
                    assertEquals(listOf(6,1), generateSequence { if (rows.next()) rows.getInt("id") else null }.toList())
                }
            }
        }
    }

    @Test fun streamingExportKeepsColumnsAndIndividualRows() {
        val sp = dex.byId.getValue("charmander")
        val s = Scan(1,1,"Fogo",sp.id,368,68,Ivs(0,13,15),15.0,false,uid="A")
        val rows = buildString { report.writePvpCsv(listOf(s), this) }
        assertTrue(rows.startsWith("\uFEFFpokemon_id;"))
        assertTrue(rows.endsWith("\r\n"))
        assertTrue(rows.lineSequence().any { ";Charizard;Ultraliga;1;" in it })
        assertTrue(rows.trimEnd().lines().all { it.count { c -> c == ';' } == 16 })
        assertEquals(report.pvpCsv(listOf(s)),rows)
    }

    companion object {
        private val dex = Catalog.bundled { File("src/main/assets/$it").readText() }.dex
    }
}
