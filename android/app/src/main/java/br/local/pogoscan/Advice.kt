package br.local.pogoscan

data class Moves(val fast: String, val charged: List<String>)

/** One saved Pokemon. */
data class Scan(
    val id: Long, val time: Long, val nameRead: String, val species: String,
    val cp: Int, val hp: Int, val ivs: Ivs, val level: Double, val shadow: Boolean,
    val moves: Moves? = null,
    /** Identifies this Pokemon forever: through power ups, evolutions, exports and backups. */
    val uid: String = "",
    val createdAt: Long = time,
    val caught: String? = null,
    val pinned: Boolean = false,
    val trashedAt: Long = 0
) {
    fun compatibleDate(read: Scan) = caught == null || read.caught == null || caught == read.caught
    private fun sameNumbers(read: Scan) = cp == read.cp && hp == read.hp && ivs == read.ivs && compatibleDate(read)

    fun formConflict(read: Scan, dex: Dex): Boolean {
        val current = dex.byId[species] ?: return false
        return sameNumbers(read) && species != read.species && current.dex == dex.byId[read.species]?.dex
    }

    fun refreshed(read: Scan) = copy(time = read.time, nameRead = read.nameRead, caught = caught ?: read.caught)

    /** Whether [read] may be this same Pokemon seen again. Known and different species never are. */
    fun matches(read: Scan) = sameNumbers(read) &&
        if (species.isNotEmpty() && read.species.isNotEmpty()) species == read.species else nameRead == read.nameRead

    /** Whether [read] looks like this Pokemon after powering up or evolving: IVs never change. */
    fun grewInto(read: Scan, dex: Dex): Boolean {
        val before = dex.byId[species] ?: return false
        return id != read.id && compatibleDate(read) && ivs == read.ivs && read.cp > cp && read.level >= level && dex.line(before).any { it.id == read.species }
    }

    /** Changes the species; moves the new one cannot have are dropped. */
    fun withSpecies(s: Species, newLevel: Double) = copy(species = s.id, level = newLevel, moves = moves?.takeIf { s.allows(it) })

    /** This record with the numbers of the newer reading. Evolving changes the moves. */
    fun updatedWith(read: Scan) = refreshed(read).copy(species = read.species, cp = read.cp, hp = read.hp,
        level = read.level, shadow = shadow || read.shadow, pinned = pinned || read.pinned,
        moves = read.moves ?: moves.takeIf { species == read.species })
}

enum class Verdict(val title: String) { KEEP("GUARDAR"), REVIEW("CONFERIR"), TRANSFER("CANDIDATO A TRANSFERIR") }
class Advice(val verdict: Verdict, val reason: String)

class Advisor(private val calc: Calc, private val minPercent: Int = 91, private val maxRank: Int = 100) {
    private val dex = calc.dex

    /** Best useful league placing of the Pokemon or of one of its evolutions. */
    fun bestPvp(s: Species, ivs: Ivs, level: Double, shadow: Boolean = false): Triple<Species, League, PvpRank>? =
        listOf(League.GREAT, League.ULTRA).flatMap { league ->
            dex.line(s).filter { it.score(league, shadow) >= calc.minScore }
                .mapNotNull { t -> calc.rank(t, ivs, league, level)?.let { Triple(t, league, it) } }
        }.minByOrNull { it.third.position }

    /** What stands out in this Pokemon, or an empty list. */
    fun highlights(s: Species?, ivs: Ivs, level: Double, shadow: Boolean = false): List<String> {
        val out = mutableListOf<String>()
        if (ivs.percent >= minPercent) out += "IV ${ivs.percent}%"
        if (ivs.total == 0) out += "IV 0/0/0"
        if (s != null) bestPvp(s, ivs, level, shadow)?.takeIf { it.third.position <= maxRank }
            ?.let { out += "${it.first.label} nº ${it.third.position} na ${it.second.title}" }
        return out
    }

    // A manual review is still required for characteristics the game does not expose here.
    fun advise(s: Species?, ivs: Ivs?, level: Double, shadow: Boolean): Advice {
        if (s == null || ivs == null) return Advice(Verdict.REVIEW, "espécie ou leitura não confirmada")
        s.protection?.let { return Advice(Verdict.KEEP, "$it: protegido") }
        if (shadow) return Advice(Verdict.KEEP, "sombroso: decida você")
        if (ivs.total == 0) return Advice(Verdict.KEEP, "IV 0/0/0")
        if (ivs.percent >= minPercent) return Advice(Verdict.KEEP, "IV ${ivs.percent}%")
        val pvp = bestPvp(s, ivs, level)
        if (pvp != null && pvp.third.position <= maxRank)
            return Advice(Verdict.KEEP, "${pvp.second.title}: ${pvp.first.label} nº ${pvp.third.position}")
        return Advice(Verdict.TRANSFER, "IV ${ivs.percent}% e sem destaque em PvP")
    }

    /** Like [advise], but the best one of each species is always kept. */
    fun adviseAll(scans: List<Scan>): Map<Long, Advice> {
        val active = scans.filter { it.trashedAt == 0L }
        val result = active.associate {
            val sp = dex.byId[it.species]
            val moves = it.moves
            it.id to when {
                it.pinned -> Advice(Verdict.KEEP, "proteção manual")
                sp != null && moves != null && (moves.fast in sp.elite || moves.charged.any { m -> m in sp.elite }) ->
                    Advice(Verdict.KEEP, "golpe especial já aprendido")
                else -> advise(sp, it.ivs, it.level, it.shadow)
            }
        }.toMutableMap()
        active.groupBy { it.species }.forEach { (id, group) ->
            if (dex.byId[id] != null) {
                val best = group.maxWith(compareBy({ it.ivs.total }, { it.cp }))
                if (result.getValue(best.id).verdict == Verdict.TRANSFER)
                    result[best.id] = Advice(Verdict.KEEP, "maior IV desta espécie")
            }
        }
        return result
    }

    class Search(val text: String, val count: Int)

    /**
     * Search strings for the game. A string combines lists ("38,45&pc800,pc912&ps90,ps95"), so it
     * could also match a crossed combination: batches are small and never match a saved keeper.
     */
    fun searches(transfer: List<Scan>, others: List<Scan>): List<Search> {
        fun dexOf(s: Scan) = dex.byId[s.species]?.dex
        val (eligible, excluded) = transfer.partition { s ->
            val sp = dex.byId[s.species]
            sp != null && !s.pinned && s.trashedAt == 0L && !s.shadow && sp.protection == null &&
                s.ivs.total > 0 && s.ivs.percent < minPercent &&
                s.moves?.let { it.fast in sp.elite || it.charged.any { m -> m in sp.elite } } != true
        }
        val keepers = (others + excluded).groupBy { dexOf(it) }
        fun safe(batch: List<Scan>): Boolean {
            val d = batch.map(::dexOf).toSet(); val c = batch.map { it.cp }.toSet(); val h = batch.map { it.hp }.toSet()
            return (d + setOf<Int?>(null)).none { id -> keepers[id].orEmpty().any { it.cp in c && it.hp in h } }
        }
        val batches = mutableListOf<MutableList<Scan>>()
        for (scan in eligible.sortedBy(::dexOf)) {
            val last = batches.lastOrNull()
            if (last != null && last.size < 10 && safe(last + scan)) last.add(scan)
            else if (safe(listOf(scan))) batches.add(mutableListOf(scan))
        }
        return batches.map { b ->
            Search(b.map(::dexOf).distinct().joinToString(",") + "&" + b.map { "pc${it.cp}" }.distinct().joinToString(",") +
                "&" + b.map { "ps${it.hp}" }.distinct().joinToString(",") + PROTECTED, b.size)
        }
    }

    companion object {
        /** Words from the game's own Brazilian Portuguese text. */
        val PROTECTED = listOf("brilhante", "sortudo", "sombroso", "purificado", "lendário", "mítico", "ultracriatura",
            "traje", "favorito", "fundo", "dinamax", "gigamax").joinToString("") { "&!$it" }

        /** Search that brings a whole team at once. It may also show a crossed combination. */
        fun teamSearch(team: List<Scan>, dex: Dex) = team.mapNotNull { dex.byId[it.species]?.dex }.distinct().joinToString(",") + "&" +
            team.map { "pc${it.cp}" }.distinct().joinToString(",") + "&" + team.map { "ps${it.hp}" }.distinct().joinToString(",")

        const val NAME_LIMIT = 12

        private const val CIRCLED = "⓪①②③④⑤⑥⑦⑧⑨⑩⑪⑫⑬⑭⑮"
        private const val RAISED = "⁰¹²³⁴⁵⁶⁷⁸⁹"
        fun raised(value: Int) = value.toString().map { RAISED[it - '0'] }.joinToString("")
        private val REGION = mapOf("Alola" to "Ⓐ", "Galar" to "Ⓖ", "Hisui" to "Ⓗ", "Paldea" to "Ⓟ")

        private val CODE = Regex("\\{[^{}]*\\}")
        /** Accepts codes typed with capitals or spaces, such as "{Nome}". */
        fun tidy(template: String) = CODE.replace(template) { it.value.lowercase().replace(" ", "") }

        /** Fills the template and shortens the species name so the result fits in the game's limit. */
        fun nickname(template: String, s: Species, ivs: Ivs, level: Double, ranks: List<Int?>, shadow: Boolean): String {
            // "Alola" is also the home region of Alolan species; only real variants get the letter.
            val region = if (s.id.endsWith("_alolan") || s.form != "Alola") REGION[s.form].takeIf { "_" in s.id } else null
            val rest = tidy(template).replace("{iv}", "${ivs.percent}")
                .replace("{iv^}", raised(ivs.percent))
                .replace("{adp}", listOf(ivs.atk, ivs.def, ivs.sta).map { CIRCLED[it] }.joinToString(""))
                .replace("{a}", "${ivs.atk}").replace("{d}", "${ivs.def}").replace("{p}", "${ivs.sta}")
                .replace("{nv}", "${level.toInt()}").replace("{forma}", region ?: "").replace("{s}", if (shadow) "★" else "")
                .replace("{gl}", ranks[0]?.toString() ?: "").replace("{ul}", ranks[1]?.toString() ?: "").replace("{lm}", ranks[2]?.toString() ?: "")
                // A code that does not exist must not end up in the name nor take its room.
                .let { filled -> CODE.replace(filled) { if (it.value == "{nome}") it.value else "" } }
            val room = (NAME_LIMIT - rest.replace("{nome}", "").length).coerceAtLeast(0)
            return rest.replaceFirst("{nome}", s.name.take(room).trim()).replace("{nome}", "").take(NAME_LIMIT)
        }
    }
}
