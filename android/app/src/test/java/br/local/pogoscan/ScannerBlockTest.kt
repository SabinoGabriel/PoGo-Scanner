package br.local.pogoscan

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class ScannerBlockTest {
    private val dex = catalog.dex
    private val kanto = dex.byId.getValue("voltorb")
    private val iv = Ivs(1, 4, 10)
    private val original = Scan(7, 1000, "Voltorb", "voltorb_hisuian", 189, 48, iv, 8.0, false,
        Moves("CHARGE_BEAM", listOf("SWIFT")), "fixed")
    private val incoming = Scan(0, 2000, "Voltorb", "voltorb", 189, 48, iv, 8.0, false)

    @Test fun ambiguousReadCannotBeSaved() {
        val r = Raw("Voltorb", 189, 48, iv)
        assertNull(dex.identify(r).asScan(42, false))
        assertEquals(setOf(kanto.id, original.species), dex.compatibleForms(kanto, r).map { it.id }.toSet())
        val identified = dex.identify(r.copy(clues = Clues(types = setOf("electric"), allTypes = true, caught = "2026-12-27")))
        val read = identified.asScan(42, false)!!
        assertEquals("voltorb", read.species)
        assertEquals(8.0, read.level, 0.0)
        assertEquals("2026-12-27", read.caught)
        assertEquals(42L, read.createdAt)
    }

    @Test fun formConflictPreservesIdentityAndCompatibleMoves() {
        assertTrue(original.formConflict(incoming, dex))
        assertFalse(original.formConflict(incoming.copy(species = "vulpix"), dex))
        assertFalse(original.formConflict(incoming.copy(cp = 190), dex))
        val fixed = original.withSpecies(kanto, 8.0).refreshed(incoming)
        assertEquals("fixed", fixed.uid)
        assertEquals(7L, fixed.id)
        assertEquals(1000L, fixed.createdAt)
        assertNull(fixed.moves)
        val common = Moves("TACKLE", listOf("THUNDERBOLT"))
        assertEquals(common, original.copy(moves = common).withSpecies(kanto, 8.0).moves)
    }

    @Test fun datesSurviveGrowthAndBlockWrongMerges() {
        val read = incoming.copy(caught = "2025-01-01")
        val old = incoming.copy(id = 1, time = 100, createdAt = 10, uid = "id")
        val known = old.refreshed(read)
        assertEquals(read.caught, known.refreshed(incoming).caught)
        val other = read.copy(caught = "2026-01-01")
        assertFalse(known.matches(other))
        assertFalse(original.copy(caught = read.caught).formConflict(other, dex))
        val evolved = incoming.copy(id = 2, species = "electrode", cp = 370)
        assertTrue(known.grewInto(evolved, dex))
        assertFalse(known.grewInto(evolved.copy(caught = other.caught), dex))
        val merged = known.updatedWith(evolved)
        assertEquals(10L, merged.createdAt)
        assertEquals("id", merged.uid)
        assertEquals(read.caught, merged.caught)
    }

    @Test fun csvSupportsNewDatesAndOldHeaders() {
        val scan = original.copy(createdAt = 123, caught = "2024-02-29")
        val csv = Csv.write(listOf(scan), dex) { emptyList() }
        assertTrue(csv.lineSequence().first().endsWith("cadastro_ms;pego_em"))
        assertEquals(scan.copy(id = 0), Csv.read(csv, dex).first.single())
        val old = csv.trimEnd().lines().joinToString("\n") { it.substringBeforeLast(';').substringBeforeLast(';') }
        val restored = Csv.read(old, dex).first.single()
        assertEquals(scan.time, restored.createdAt)
        assertNull(restored.caught)
        assertEquals(scan.uid, restored.uid)
        for (value in listOf("2024-02-31", "29/02/2023", "inválida")) {
            val (rows, ignored) = Csv.read(csv.replace("2024-02-29", value), dex)
            assertEquals(0, ignored)
            assertEquals(scan.copy(id = 0, caught = null), rows.single())
        }
        assertEquals(scan.copy(id = 0), Csv.read(csv.replace("2024-02-29", "29/02/2024"), dex).first.single())
    }

    @Test fun onlyQualifiedStagesAndOneTapFallback() {
        fun choices(id: String, iv: Ivs, level: Double, score: Int) =
            PvpNames.all(Calc(dex, score), dex.byId.getValue(id), iv, level, false, 90, true, "{nome}{iv^}", "{adp}{liga}{pvp}{nome}")
        val names = choices("charmander", Ivs(0, 13, 15), 15.0, 80)
        assertEquals(listOf("Charmander⁶²", "⓪⑬⑮Ⓤ100Chari", "⓪⑬⑮Ⓖ99Chariz"), names.map { it.nickname })
        assertEquals(1, choices("charmander", Ivs(0, 13, 15), 15.0, 99).size)
        assertEquals("Litten⁵¹", choices("litten", Ivs(12, 7, 4), 16.0, 80).single().nickname)
    }

    @Test fun pcRepairRequiresPositionAndOtherNumbers() {
        fun parse(pc: String, y: Float, hp: String = "138/138 PS") = Appraisal.parse(listOf(
            Appraisal.Line(pc, y), Appraisal.Line("Oranguru", .38f), Appraisal.Line("POKÉMON SORTUDO", .42f),
            Appraisal.Line(hp, .46f)), listOf(2, 11, 9))
        for (label in listOf("POl461", "P0I461", "PCl461")) {
            val raw = parse(label, .055f)
            assertEquals("Oranguru", raw.name)
            assertEquals(1461, raw.cp)
            assertEquals(23.0, dex.identify(raw).levels.single(), 0.0)
            assertNull(parse(label, .11f).cp)
            assertNull(parse(label, .055f, "").cp)
        }
        assertNull(dex.identify(parse("POl462", .055f)).asScan(1, false))
    }

    @Test fun ivRetryHasDeadlineAndResets() {
        val wait = IvRetry()
        assertTrue(wait.waiting(100, false))
        assertTrue(wait.waiting(2099, false))
        assertFalse(wait.waiting(2100, false))
        assertFalse(wait.waiting(2300, false))
        assertFalse(wait.waiting(2500, true))
        assertTrue(wait.waiting(3000, false))
    }

    companion object {
        private val catalog = Catalog.bundled { File("src/main/assets/$it").readText() }
    }
}
