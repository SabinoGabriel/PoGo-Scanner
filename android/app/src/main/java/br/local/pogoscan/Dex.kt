package br.local.pogoscan

import java.text.Normalizer
import kotlin.math.*

/** Moves a shadow or purified Pokemon of any species may have. */
val ANY_CHARGED = listOf("FRUSTRATION", "RETURN")

data class Evolution(val id: String, val candy: Int)

class Species(
    val id: String, val dex: Int, val name: String, val english: String, val form: String,
    val atk: Int, val def: Int, val sta: Int, val types: List<String>, val flags: String,
    val evolutions: List<Evolution>, val fast: List<String>, val charged: List<String>, val elite: Set<String>,
    val buddy: Int, val thirdMove: Int, val scores: List<Double>, val sets: List<List<String>>,
    val released: Boolean, val family: String, private val shadowScores: List<Double>
) {
    val label = if (form.isEmpty()) name else "$name ($form)"
    /** PvPoke score, 0 when the species is not ranked in the league. */
    fun score(league: League, shadow: Boolean = false) =
        (if (shadow) shadowScores[league.ordinal] else 0.0).takeIf { it > 0 } ?: scores[league.ordinal]
    /** True when the shadow version is not ranked and the score shown is the one of the normal version. */
    fun borrowedScore(league: League, shadow: Boolean) = shadow && shadowScores[league.ordinal] <= 0 && scores[league.ordinal] > 0
    val allCharged get() = charged + ANY_CHARGED
    fun allows(m: Moves) = m.fast in fast && m.charged.all { it in allCharged }
    val mega get() = 'G' in flags
    /** Never suggested for transfer. */
    val protection get() = when {
        'L' in flags -> "lendário"
        'M' in flags -> "mítico"
        'U' in flags -> "Ultracriatura"
        else -> null
    }
}

class Move(
    val id: String, val name: String, val type: String,
    val power: Double, val energy: Int, val gain: Int, val turns: Int,
    val raidPower: Double, val raidMs: Int, val raidEnergy: Int
) {
    val isFast get() = gain > 0
}

class LevelRow(val level: Double, val cpm: Double, val dust: Int, val candy: Int, val xl: Int)

data class Ivs(val atk: Int, val def: Int, val sta: Int) {
    val total get() = atk + def + sta
    val percent get() = (total * 100.0 / 45).roundToInt()
    override fun toString() = "$atk/$def/$sta"
}

/**
 * What else the screen says about the Pokemon. [told] is the species in "O Pokémon X foi pego em", [caught] the date,
 * [candies] the texts under the candies, and [allTypes] is false when a second type may be hidden.
 */
data class Clues(val told: String? = null, val caught: String? = null, val candies: List<String> = emptyList(),
                 val types: Set<String> = emptySet(), val allTypes: Boolean = false)

/** What was read from the screen. Null means the field could not be read. */
data class Raw(val name: String?, val cp: Int?, val hp: Int?, val ivs: Ivs?, val clues: Clues = Clues()) {
    val complete get() = cp != null && hp != null && ivs != null
    /** The missing numbers, as shown to the user. */
    val missing get() = listOfNotNull("PC".takeIf { cp == null }, "PS".takeIf { hp == null }, "IV".takeIf { ivs == null })
}

/**
 * [species] is set only when identified; [options] asks the user to choose. [raw] has the numbers that could be
 * calculated, named in [filled]. [likely] is the species when only the numbers are in doubt, and [fixes] are
 * readings close to this one that would be possible: they always need the user's confirmation.
 */
class Identified(val species: Species?, val levels: List<Double>, val options: List<Species>, val problem: String?,
                 val raw: Raw, val filled: String? = null, val likely: Species? = null, val fixes: List<Raw> = emptyList())

fun Identified.asScan(time: Long, shadow: Boolean): Scan? {
    val chosen = species ?: return null
    return Scan(0, time, raw.name ?: chosen.name, chosen.id, raw.cp ?: return null, raw.hp ?: return null,
        raw.ivs ?: return null, levels.firstOrNull() ?: return null, shadow, caught = raw.clues.caught)
}

class Dex(pokemon: Sequence<String>, moveRows: Sequence<String>, levelRows: Sequence<String>, typeRows: Sequence<String>) {
    fun compatibleForms(s: Species, raw: Raw) = all.filter {
        it.dex == s.dex && !it.mega && raw.complete && fit(it, raw.cp!!, raw.hp!!, raw.ivs!!).isNotEmpty()
    }
    val levels = levelRows.rows().map { LevelRow(it[0].toDouble(), it[1].toDouble(), it[2].toInt(), it[3].toInt(), it[4].toInt()) }
    val moves = moveRows.rows().map {
        Move(it[0], it[1], it[2], it[3].toDouble(), it[4].toInt(), it[5].toInt(), it[6].toInt(),
            it[7].toDouble(), it[8].toInt(), it[9].toInt())
    }.associateBy { it.id }
    val all = pokemon.rows().map { c ->
        fun list(i: Int) = c[i].split(",").filter { it.isNotEmpty() }
        Species(c[0], c[1].toInt(), c[2], c[3], c[4], c[5].toInt(), c[6].toInt(), c[7].toInt(),
            listOf(c[8], c[9]).filter { it != "none" }, c[10],
            list(11).map { Evolution(it.substringBefore(":"), it.substringAfter(":").toInt()) },
            list(12), list(13), list(14).toSet(), c[15].toInt(), c[16].toInt(),
            c.subList(17, 20).map { it.toDouble() }, listOf(list(20), list(21), list(22)), c[23] == "1", c[24], c.subList(25, 28).map { it.toDouble() })
    }
    val byId = all.associateBy { it.id }
    val typeNames: List<String>
    private val chart: Map<String, Map<String, Double>>
    private val names: List<Pair<String, Species>> = all.filter { !it.mega }
        .flatMap { s -> setOf(normalize(s.name), normalize(s.english)).map { it to s } }

    /** Each species with the names of its whole evolution line, ready to compare. */
    private val lineNames by lazy { all.filter { !it.mega }.map { s -> s to line(s).map { normalize(it.name) } } }

    init {
        val table = typeRows.rows()
        typeNames = table[0].drop(1)
        chart = table.drop(1).associate { r -> r[0] to typeNames.zip(r.drop(1).map { it.toDouble() }).toMap() }
    }

    fun effectiveness(attack: String, defender: List<String>) =
        defender.fold(1.0) { m, t -> m * (chart[attack]?.get(t) ?: 1.0) }

    fun cp(s: Species, iv: Ivs, cpm: Double) =
        max(10, ((s.atk + iv.atk) * sqrt((s.def + iv.def).toDouble()) * sqrt((s.sta + iv.sta).toDouble()) * cpm * cpm / 10 + 1e-9).toInt())
    fun hp(s: Species, iv: Ivs, cpm: Double) = max(10, ((s.sta + iv.sta) * cpm + 1e-9).toInt())
    fun row(level: Double) = levels[((level - 1) * 2).roundToInt().coerceIn(0, levels.lastIndex)]

    /** Every level at which this species has exactly this CP and HP. */
    fun fit(s: Species, cp: Int, hp: Int, iv: Ivs) =
        levels.filter { cp(s, iv, it.cpm) == cp && hp(s, iv, it.cpm) == hp }.map { it.level }

    /** Species whose name is closest to the text read; several forms share one name. */
    fun find(text: String): List<Species> {
        // The pencil icon next to the name is sometimes read as a short extra word.
        val words = text.trim().split(Regex("\\s+"))
        val queries = listOf(text, words.dropLast(1).takeIf { words.last().length <= 2 }?.joinToString(" ") ?: "")
            .map(::normalize).filter { it.length >= 2 }
        for (q in queries) {
            val allowed = min(2, q.length / 5)
            val scored = names.map { (n, s) -> distance(q, n, allowed) to s }
            val best = scored.minOfOrNull { it.first } ?: continue
            if (best <= allowed) return scored.filter { it.first == best }.map { it.second }.distinct()
        }
        return emptyList()
    }

    /** Every reading possible for this species, filling in one missing number. */
    fun solve(s: Species, raw: Raw): List<Raw> {
        val iv = raw.ivs ?: return emptyList()
        if (raw.cp == null && raw.hp == null) return emptyList()
        return levels.map { cp(s, iv, it.cpm) to hp(s, iv, it.cpm) }.distinct()
            .filter { (c, h) -> (raw.cp ?: c) == c && (raw.hp ?: h) == h }.map { (c, h) -> raw.copy(cp = c, hp = h) }
    }

    /** Readings with one mistake less that this species could have: another CP or HP, or one bar off by one. */
    fun fixes(s: Species, raw: Raw): List<Raw> {
        if (!raw.complete) return emptyList()
        val iv = raw.ivs!!
        fun digits(a: Int?, b: Int?) = "$a".let { x -> "$b".let { y -> if (x.length == y.length) x.indices.count { x[it] != y[it] } else 9 } }
        val bars = listOf(-1, 1).flatMap { d -> listOf(iv.copy(atk = iv.atk + d), iv.copy(def = iv.def + d), iv.copy(sta = iv.sta + d)) }
            .filter { listOf(it.atk, it.def, it.sta).all { v -> v in 0..15 } }.filter { fit(s, raw.cp!!, raw.hp!!, it).isNotEmpty() }
        return (solve(s, raw.copy(cp = null)).filter { digits(it.cp, raw.cp) == 1 } +
            solve(s, raw.copy(hp = null)).filter { digits(it.hp, raw.hp) == 1 } + bars.map { raw.copy(ivs = it) }).distinct().take(3)
    }

    /** The species written exactly, up to one letter misread. Nicknames with numbers or abbreviations never pass. */
    private fun exact(text: String?, strict: Boolean = false): List<Species> {
        val q = normalize(text ?: return emptyList())
        if (q.length < 2 || q.any { it.isDigit() } && names.none { it.first == q }) return emptyList()
        val allowed = if (!strict && q.length >= 6) 1 else 0
        val scored = names.map { (n, s) -> distance(q, n, allowed) to s }
        val best = scored.minOf { it.first }
        return if (best <= allowed) scored.filter { it.first == best }.map { it.second }.distinct() else emptyList()
    }

    /** Forms with the same numbers are told apart by the types on the screen, when they are visible. */
    private fun byType(list: List<Species>, clues: Clues): List<Species> {
        if (list.size < 2 || clues.types.isEmpty()) return list
        val able = list.filter { it.types.containsAll(clues.types) }
        val same = able.filter { it.types.toSet() == clues.types }
        return (if (clues.allTypes && same.isNotEmpty()) same else able).ifEmpty { list }
    }

    /**
     * The game's own words come first. The appraisal always says the species, even of a Pokemon with a nickname, so it
     * decides alone. Then comes the family of the candies, which may be half hidden behind the leader: only a whole
     * name counts ("TINKAY", from TINKATINK, is not Inkay). The name on top decides when both could not be read.
     */
    fun identify(raw: Raw): Identified {
        if (raw.ivs == null) return Identified(null, emptyList(), emptyList(), "faltou ler o IV", raw)
        val name = raw.name ?: ""
        val told = exact(raw.clues.told)
        val family = raw.clues.candies.firstNotNullOfOrNull { exact(it, strict = true).firstOrNull()?.family }
        fun related(s: Species) = family == null || s.family == family

        /** The only species and numbers possible, or null. */
        fun pick(list: List<Species>, sure: Boolean = false): Identified? {
            val able = byType(list.filter { !it.mega && (sure || related(it)) }.map { it to solve(it, raw) }.filter { it.second.isNotEmpty() }.map { it.first }, raw.clues)
            val s = able.singleOrNull() ?: return if (able.size > 1 && raw.complete) Identified(null, emptyList(), able, "escolha qual é", raw) else null
            val found = solve(s, raw)
            val full = found.singleOrNull() ?: return Identified(null, emptyList(), emptyList(), "faltou ler o ${raw.missing.first()}" +
                if (found.size <= 4) ": pode ser ${found.mapNotNull { if (raw.cp == null) it.cp else it.hp }.joinToString(" ou ")}" else "", raw, likely = s)
            return Identified(s, fit(s, full.cp!!, full.hp!!, full.ivs!!), emptyList(), null, full, raw.missing.firstOrNull())
        }
        /** The species is known, but not with these numbers. */
        fun mismatch(list: List<Species>): Identified {
            val near = byType(list, raw.clues)
            val only = near.singleOrNull()
            if (!raw.complete) return Identified(null, emptyList(), if (only == null) near else emptyList(),
                "faltou ler o ${raw.missing.joinToString(" e o ")}", raw, likely = only)
            return Identified(null, emptyList(), emptyList(), "PC, PS e IV não fecham: leia de novo", raw,
                likely = only, fixes = only?.let { fixes(it, raw) }.orEmpty())
        }

        if (told.isNotEmpty()) return pick(told, sure = true) ?: mismatch(told)
        val named = find(name)
        if (family != null) {
            val members = all.filter { it.family == family && it.released && !it.mega }
            if (raw.complete) pick(members)?.let { return it }
            // One number is missing: the name on top must also say which member of the family it is.
            val sure = exact(name).filter { it in members }
            if (sure.isNotEmpty()) return pick(sure) ?: mismatch(sure)
            if (raw.complete) return Identified(null, emptyList(), emptyList(), "PC, PS e IV não fecham: leia de novo", raw)
            return Identified(null, emptyList(), emptyList(), "faltou ler o ${raw.missing.joinToString(" e o ")}", raw, likely = members.singleOrNull())
        }
        if (!raw.complete) {
            val sure = exact(name)
            return if (sure.isNotEmpty()) pick(sure) ?: mismatch(sure)
                else Identified(null, emptyList(), emptyList(), "faltou ler o ${raw.missing.joinToString(" e o ")}", raw)
        }

        // Names made by this app: they start with the species or with one of its evolutions ("Chariz62U100" on a Charmander).
        fun line(prefix: String) = lineNames.filter { (_, names) -> names.any { it.startsWith(prefix) } }.map { it.first }
        for (prefix in PvpNames.prefixes(name)) pick(line(prefix))?.let { return it }
        if (named.isNotEmpty()) return pick(named) ?: mismatch(named)
        // Symbols in the name may be read as extra letters: offer the guesses, but never decide alone.
        fun fits(list: List<Species>) = list.filter { fit(it, raw.cp!!, raw.hp!!, raw.ivs).isNotEmpty() }
        val prefix = normalize(name.takeWhile { !it.isDigit() })
        for (n in prefix.length downTo 4) {
            val near = fits(line(prefix.take(n)))
            if (near.isNotEmpty()) return Identified(null, emptyList(), near.take(8), "confirme a espécie", raw)
        }
        return Identified(null, emptyList(), byType(fits(all.filter { !it.mega && it.released }), raw.clues).take(8), "escolha a espécie", raw)
    }

    /** The moves of this species found among the lines of text, or null if there is no complete set. */
    fun readMoves(s: Species, lines: List<String>): Moves? {
        // Long names may take two lines.
        val texts = (lines + lines.zipWithNext { a, b -> "$a $b" }).map { t -> normalize(t).filter { it.isLetter() } }.filter { it.length >= 3 }
        val own = (s.fast + s.allCharged).mapNotNull { moves[it] }.map { it to normalize(it.name).filter { c -> c.isLetter() } }
        // Each text counts for its closest move only; a tie is not a reading.
        val seen = texts.mapNotNull { t ->
            val scored = own.map { (m, name) -> m to min(2, name.length / 6).let { limit -> distance(t, name, limit).takeIf { it <= limit } ?: 99 } }
            val best = scored.minOf { it.second }
            scored.filter { it.second == best }.singleOrNull()?.first?.takeIf { best < 99 }
        }.distinct()
        val fast = seen.filter { it.isFast }
        val charged = seen.filter { !it.isFast }
        return if (fast.size == 1 && charged.size in 1..2) Moves(fast[0].id, charged.map { it.id }) else null
    }

    /** The species itself plus everything it can still evolve into. */
    fun line(s: Species): List<Species> =
        (listOf(s) + s.evolutions.mapNotNull { byId[it.id] }.flatMap { line(it) }).distinct()

    /** Last stages of the evolution line; the species itself when it does not evolve. */
    fun finals(s: Species): List<Species> {
        val ends = line(s).filter { t -> t.evolutions.none { it.id in byId } }
        return ends.filter { it.released }.ifEmpty { ends }
    }

    companion object {
        private fun Sequence<String>.rows() = filter { it.isNotBlank() }.map { it.split("\t") }.toList()

        fun normalize(text: String) = Normalizer.normalize(
            text.replace("♀", " female").replace("♂", " male"), Normalizer.Form.NFD
        ).lowercase().filter { it in 'a'..'z' || it in '0'..'9' }

        /** Edit distance, or limit + 1 when it is larger than the limit. */
        fun distance(a: String, b: String, limit: Int): Int {
            if (abs(a.length - b.length) > limit) return limit + 1
            var previous = IntArray(b.length + 1) { it }
            for (i in 1..a.length) {
                val current = IntArray(b.length + 1)
                current[0] = i
                for (j in 1..b.length) current[j] = minOf(previous[j] + 1, current[j - 1] + 1,
                    previous[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
                previous = current
            }
            return min(previous[b.length], limit + 1)
        }
    }
}
