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

/** What was read from the screen. Null means the field could not be read. */
data class Raw(val name: String?, val cp: Int?, val hp: Int?, val ivs: Ivs?) {
    val complete get() = name != null && cp != null && hp != null && ivs != null
}

/** [species] is set only when identified; [options] asks the user to choose. */
class Identified(val species: Species?, val levels: List<Double>, val options: List<Species>, val problem: String?)

class Dex(pokemon: Sequence<String>, moveRows: Sequence<String>, levelRows: Sequence<String>, typeRows: Sequence<String>) {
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

    fun identify(raw: Raw, aliases: Map<String, String> = emptyMap()): Identified {
        val name = raw.name ?: return Identified(null, emptyList(), emptyList(), "nome não lido")
        fun fits(list: List<Species>) = if (!raw.complete) emptyList() else
            list.map { it to fit(it, raw.cp!!, raw.hp!!, raw.ivs!!) }.filter { it.second.isNotEmpty() }
        fun pick(found: List<Pair<Species, List<Double>>>) = found.singleOrNull()
            ?.let { Identified(it.first, it.second, emptyList(), null) }
            ?: Identified(null, emptyList(), found.map { it.first }, "escolha qual é")

        byId[aliases[normalize(name)]]?.let { s -> fits(listOf(s)).firstOrNull()?.let { return pick(listOf(it)) } }

        // Names made by this app: they start with the species or with one of its evolutions ("Chariz62U100" on a Charmander).
        fun family(prefix: String) = fits(lineNames.filter { (_, names) -> names.any { it.startsWith(prefix) } }.map { it.first })
        if (raw.complete) for (prefix in PvpNames.prefixes(name)) {
            val found = family(prefix)
            if (found.isNotEmpty()) return pick(found)
        }
        val named = find(name)
        if (named.isNotEmpty()) {
            val found = fits(named)
            if (found.isNotEmpty()) return pick(found)
            val why = if (raw.complete) "PC, PS e IV não combinam: confira a leitura" else "leitura incompleta"
            return Identified(null, emptyList(), named, why)
        }
        if (!raw.complete) return Identified(null, emptyList(), emptyList(), "leitura incompleta")
        // Symbols in the name may be read as extra letters: offer the guesses, but never decide alone.
        val prefix = normalize(name.takeWhile { !it.isDigit() })
        for (n in prefix.length downTo 4) {
            val near = family(prefix.take(n))
            if (near.isNotEmpty()) return Identified(null, emptyList(), near.map { it.first }.take(8), "confirme a espécie")
        }
        val any = fits(all.filter { !it.mega && it.released })
        return Identified(null, emptyList(), any.map { it.first }.take(8), "apelido: escolha a espécie")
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
