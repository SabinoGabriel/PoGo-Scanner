package br.local.pogoscan

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** Screens where the app failed, rebuilt line by line. The place in the appraisal is invented. */
class ReadingTest {
    companion object {
        private fun lines(name: String) = File("src/main/assets/$name").readLines().asSequence()
        private val dex = Dex(lines("pokemon.tsv"), lines("moves.tsv"), lines("levels.tsv"), lines("types.tsv"))
    }
    /** When the whole screen is captured, the status bar takes 97 of the 2340 lines and pushes the game down. */
    private var wholeScreen = false
    private fun l(text: String, y: Double, x: Double = .5) =
        Appraisal.Line(text, (if (wholeScreen) (y * 2243 + 97) / 2340 else y).toFloat(), x.toFloat())
    private fun bothLayouts(check: () -> Unit) = listOf(false, true).forEach { wholeScreen = it; check() }
    /** An appraisal; null leaves the line out, as when the recognizer misses it. */
    private fun screen(cp: String?, name: String?, hp: String?, bars: List<Int?>, told: String? = null, candy: String? = null,
                       type: Appraisal.Line? = null, vararg more: Appraisal.Line) = Appraisal.parse(listOfNotNull(
        cp?.let { l(it, .032) }, name?.let { l(it, .399) }, hp?.let { l(it, .449) }, type,
        l("DOCES GG DE", .655, .84), candy?.let { l(it, .6705, .83) },
        told?.let { l("O Pokémon $it foi pego em", .931, .39) }, told?.let { l("27/12/2026 perto de Lugar Nenhum, Brasil.", .957, .48) }) + more, bars)
    private fun check(id: String, cp: Int, hp: Int, level: Double, raw: Raw): Identified = dex.identify(raw).also {
        assertEquals(it.problem, id, it.species?.id)
        assertEquals(listOf<Any?>(cp, hp), listOf<Any?>(it.raw.cp, it.raw.hp))
        assertTrue(level in it.levels)
    }

    @Test fun missingCpIsCalculated() = bothLayouts {
        val f = check("snorlax", 673, 125, 8.0, screen(null, "Snorlax /", "125 / 125 PS", listOf(6, 9, 5), "Snorlax", "SNORLAX"))
        assertEquals("PC", f.filled)
        check("timburr", 277, 69, 8.0, screen(null, "Timburr", "69/69PS", listOf(15, 8, 3), "Timburr"))
        check("tympole", 253, 67, 13.0, screen("Que tal mostrar esse Pokémon com", "Tympole", "67/67PS", listOf(0, 11, 3), "Tympole"))
    }
    @Test fun missingHpIsCalculatedAndTheNameSurvives() = bothLayouts {
        check("vanillite", 824, 92, 30.0, screen("PC824", "Vanillite", null, listOf(14, 2, 13), "Vanillite", "VANILLITE"))
        val f = check("tympole", 253, 67, 13.0, screen("PC253", "Tympole", null, listOf(0, 11, 3)))
        assertEquals("PS", f.filled)
        assertEquals("Tympole", f.raw.name)
    }
    @Test fun severalPossibleCpsAreNeverGuessed() {
        val f = dex.identify(screen(null, "Vanillite", "92/92PS", listOf(14, 2, 13), "Vanillite", "VANILLITE"))
        assertNull(f.species)
        assertEquals("vanillite", f.likely?.id)
        assertFalse(f.raw.complete)
        assertEquals("faltou ler o PC: pode ser 824 ou 831 ou 838", f.problem)
    }
    @Test fun bothNumbersMissing() {
        val f = dex.identify(screen(null, "Snorlax", null, listOf(6, 9, 5), "Snorlax"))
        assertNull(f.species)
        assertEquals("faltou ler o PC e o PS", f.problem)
    }
    @Test fun hpLineVariants() {
        fun hp(text: String, y: Double = .449) = Appraisal.parse(listOf(l(text, y)), listOf(0, 11, 3)).hp
        for (t in listOf("67 / 67 PS", "67/67PS", "67 / 67 P5", "67 I 67 PS", "67 | 67 PS", "67/67", "12 / 67 PS")) assertEquals(t, 67, hp(t))
        for (t in listOf("677 67 PS", "67 PS", "93/67 PS", "27/12/2026", "IV 4/15/13 (71%)")) assertNull(t, hp(t))
        assertNull(hp("10/12", .19)) // another counter, without PS
    }
    @Test fun gameWithoutItsLabels() = bothLayouts {
        fun eevee(cp: String, vararg hp: Appraisal.Line) = Appraisal.parse(listOf(l(cp, .032), l("Eevee", .3997), l("O Pokémon Eevee foi pego em", .9044, .37),
            l("25/12/2026 perto de Lugar Nenhum, Brasil.", .931, .48), l("Esse aí é pequeno mesmo!", .957, .33)) + hp, listOf(13, 15, 14))
        val level = dex.fit(dex.byId.getValue("eevee"), 449, 82, Ivs(13, 15, 14)).first()
        for (r in listOf(eevee("449", l("82", .4494, .458), l("82", .4494, .508)), eevee("449", l("82 82", .4494)), eevee("449", l("8282", .4494)),
            eevee("449"), eevee("PC449", l("82 82", .4494)))) assertNull(check("eevee", 449, 82, level, r).raw.missing.firstOrNull())
        // Other loose numbers are not CP or HP.
        fun read(vararg t: Appraisal.Line) = Appraisal.parse(t.toList(), listOf(1, 1, 1))
        assertNull(read(l("1824", .032, .1)).cp)
        assertNull(read(l("82", .449)).hp)
        assertNull(read(l("82 71", .449)).hp)
        assertNull(read(l("3 25", .63)).hp)
    }
    /** Exactly what the phone read; the candies half hidden behind the leader looked like Inkay. */
    @Test fun tinkatinkIsNotInkay() {
        fun p(y: Double, x: Double, text: String) = Appraisal.Line(text, y.toFloat(), x.toFloat())
        val screen = listOf(p(.072, .47, "PC482"), p(.422, .5, "Tinkatink"), p(.472, .5, "90/90 PSs"), p(.543, .8, "0.48m"), p(.545, .22, "13,72kg"),
            p(.569, .22, "MAIS PESADO"), p(.569, .83, "SALTO"), p(.570, .48, "FADA /"), p(.644, .83, "40"), p(.668, .85, "DCES GG DE"), p(.669, .31, "LAR"),
            p(.669, .48, "DO"), p(.683, .83, "TINKATINK"), p(.683, .49, "TINKAY"), p(.731, .17, "Ataque"), p(.773, .17, "Defesa"),
            p(.909, .4, "O Pokémon Tinkatink foi pego em"), p(.934, .48, "27/12/2026 perto de Lugar Nenhum, Brasil."))
        val iv = listOf(15, 11, 14)
        val level = dex.fit(dex.byId.getValue("tinkatink"), 482, 90, Ivs(15, 11, 14)).first()
        check("tinkatink", 482, 90, level, Appraisal.parse(screen, iv))
        check("tinkatink", 482, 90, level, Appraisal.parse(screen.filter { "Pok" !in it.text }, iv)) // candies only
        check("tinkatink", 482, 90, level, Appraisal.parse(screen.filter { "Pok" !in it.text && it.text != "TINKATINK" }, iv)) // name only
    }
    /** Real nickname: the sentence says Darumaka. */
    @Test fun nicknamedDarumaka() = bothLayouts {
        check("darumaka_galarian", 358, 76, 10.0, screen("PC358", "Darmani40G98", "76 / 76 PS", listOf(0, 9, 9), "Darumaka", "DARUMAKA", l("GELO", .5504, .515)))
    }
    @Test fun goomyFromThePhone() = bothLayouts {
        for ((cp, hp, iv) in listOf(Triple(559, 92, listOf(2, 2, 13)), Triple(411, 71, listOf(15, 15, 10)))) {
            val level = dex.fit(dex.byId.getValue("goomy"), cp, hp, Ivs(iv[0], iv[1], iv[2])).first()
            check("goomy", cp, hp, level, screen("PC$cp", "Goomy", null, iv, "Goomy", "GOOMY"))
            check("goomy", cp, hp, level, screen("PC$cp", null, "$hp / $hp PS", iv, "Goomy"))
        }
    }
    @Test fun symbolsAreNotNames() = bothLayouts {
        fun name(vararg t: Appraisal.Line) = Appraisal.parse(t.toList() + l("95/95PS", .449), listOf(12, 4, 15)).name
        assertEquals("Sewaddle", name(l("Sewaddle", .399), l("O+", .428, .88)))
        assertEquals("Snorlax", name(l("Snorlax /", .399)))
        assertEquals("Ho-Oh", name(l("Ho-Oh", .399)))
        assertEquals("Nidoran♀", name(l("Nidoran♀", .399)))
        assertNull(name(l("O+", .428)))
        check("sewaddle", 651, 95, 25.0, screen(null, null, "95/95PS", listOf(12, 4, 15), "Sewaddle", null, null, l("O+", .428, .88)))
    }
    @Test fun appraisalSentence() = bothLayouts {
        fun clues(vararg t: Appraisal.Line) = Appraisal.parse(t.toList(), listOf(1, 1, 1)).clues
        for (c in listOf(clues(l("O Pokémon Mr. Mime foi pego em", .93), l("27/12/2026 perto de Lugar", .957)),
            clues(l("OPokemonMr.Mimefoipegoem", .93), l("27/12/2026pertodeLugar", .957)))) {
            assertEquals("mrmime", c.told)
            assertEquals("2026-12-27", c.caught)
        }
        assertEquals("2026-12-27", clues(l("27/12/2026 perto de Lugar", .93)).caught)
        assertNull(clues(l("Sem dúvida, ele é muito grande!", .957)).told)
    }
    @Test fun theGameDecidesNotTheNickname() = bothLayouts {
        check("snorlax", 673, 125, 8.0, screen("PC673", "SnorU95", "125/125PS", listOf(6, 9, 5), "Snorlax", "SNORLAX"))
        check("snorlax", 673, 125, 8.0, screen("PC673", "Pikachu", "125/125PS", listOf(6, 9, 5), "Snorlax", "SNORLAX"))
        check("snorlax", 673, 125, 8.0, screen("PC673", "76❁81D", "125/125PS", listOf(6, 9, 5), "Snorlax"))
        // Without the sentence, the candies and the numbers still find it.
        check("snorlax", 673, 125, 8.0, screen("PC673", "SnorU95", "125/125PS", listOf(6, 9, 5), null, "SNORLAX"))
        // Without any of the game's words, one missing number is never calculated from a nickname.
        assertNull(dex.identify(screen(null, "SnorU95", "125/125PS", listOf(6, 9, 5))).species)
    }
    @Test fun numbersThatDoNotFitAreNeverAccepted() {
        val f = dex.identify(screen("PC678", "Snorlax", "125/125PS", listOf(6, 9, 5), "Snorlax", "SNORLAX"))
        assertNull(f.species)
        assertTrue(f.options.isEmpty())
        assertEquals("snorlax", f.likely?.id)
        assertTrue(f.fixes.size in 1..3 && f.fixes.any { it.cp == 673 })
        for (fix in f.fixes) assertTrue(dex.fit(f.likely!!, fix.cp!!, fix.hp!!, fix.ivs!!).isNotEmpty())
    }
    @Test fun regionalFormsUseTheType() = bothLayouts {
        fun daru(type: Appraisal.Line?) = screen("PC1087", "Darumaka", "130/130PS", listOf(4, 13, 9), "Darumaka", "DARUMAKA", type)
        check("darumaka_galarian", 1087, 130, 29.0, daru(l("GELO", .5504)))
        check("darumaka", 1087, 130, 29.0, daru(l("FOGO", .5504)))
        assertEquals(setOf("Unova", "Galar"), dex.identify(daru(null)).options.map { it.form }.toSet())
        // Half hidden behind the leader: Rattata from Alola also has Normal.
        val r = dex.row(20.0).cpm.let { c -> val s = dex.byId.getValue("rattata_alolan"); val iv = Ivs(5, 6, 7); Raw("Rattata", dex.cp(s, iv, c), dex.hp(s, iv, c), iv) }
        assertNull(dex.identify(r.copy(clues = Clues("rattata", types = setOf("normal")))).species)
        assertEquals("rattata", dex.identify(r.copy(clues = Clues("rattata", types = setOf("normal"), allTypes = true))).species?.id)
        assertEquals("rattata_alolan", dex.identify(r.copy(clues = Clues("rattata", types = setOf("dark")))).species?.id)
    }
    @Test fun everySpeciesIsFoundInTheSentence() {
        val missed = dex.all.filter { it.released && !it.mega }.filter { s ->
            val iv = Ivs(3, 11, 8); val c = dex.row(20.0).cpm
            val f = dex.identify(Raw("Apelido", dex.cp(s, iv, c), dex.hp(s, iv, c), iv, Clues(Dex.normalize(s.name))))
            f.species?.id != s.id && f.options.none { it.id == s.id }
        }
        assertTrue(missed.joinToString { it.label }, missed.isEmpty())
    }
    @Test fun thePlaceNeverLeavesTheReading() {
        val all = listOf(l("PC673", .032), l("OPokemonSnorlaxfoipegoem", .93), l("27/12/2026 perto de Lugar Nenhum,", .957), l("Brasil.", .98))
        val text = Appraisal.transcript(all)
        assertTrue(text, "PC673" in text && "27/12/2026" in text)
        for (word in listOf("Lugar", "Nenhum", "Brasil")) assertFalse(word, word in text)
        assertFalse("Lugar" in Appraisal.parse(all, listOf(6, 9, 5)).toString())
    }
}
