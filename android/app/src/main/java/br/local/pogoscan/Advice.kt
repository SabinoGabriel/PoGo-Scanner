package br.local.pogoscan

/** One saved Pokemon. */
data class Scan(
    val id: Long, val time: Long, val nameRead: String, val species: String,
    val cp: Int, val hp: Int, val ivs: Ivs, val level: Double, val shadow: Boolean
)

enum class Verdict(val title: String) { KEEP("GUARDAR"), REVIEW("CONFERIR"), TRANSFER("CANDIDATO A TRANSFERIR") }
class Advice(val verdict: Verdict, val reason: String)

class Advisor(private val calc: Calc, private val minPercent: Int = 91, private val maxRank: Int = 100, private val minScore: Int = 80) {
    private val dex = calc.dex

    /** Best useful league placing of the Pokemon or of one of its evolutions. */
    fun bestPvp(s: Species, ivs: Ivs, level: Double): Triple<Species, League, PvpRank>? =
        listOf(League.GREAT, League.ULTRA).flatMap { league ->
            dex.line(s).filter { it.scores[league.ordinal] >= minScore }
                .mapNotNull { t -> calc.rank(t, ivs, league, level)?.let { Triple(t, league, it) } }
        }.minByOrNull { it.third.position }

    fun advise(s: Species?, ivs: Ivs?, level: Double, shadow: Boolean): Advice {
        if (s == null || ivs == null) return Advice(Verdict.REVIEW, "espécie ou leitura não confirmada")
        s.protection?.let { return Advice(Verdict.KEEP, "$it: protegido") }
        if (shadow) return Advice(Verdict.KEEP, "sombroso: decida você")
        if (ivs.percent >= minPercent) return Advice(Verdict.KEEP, "IV ${ivs.percent}%")
        val pvp = bestPvp(s, ivs, level)
        if (pvp != null && pvp.third.position <= maxRank)
            return Advice(Verdict.KEEP, "${pvp.second.title}: ${pvp.first.label} nº ${pvp.third.position}")
        return Advice(Verdict.TRANSFER, "IV ${ivs.percent}% e sem destaque em PvP")
    }

    /** Like [advise], but the best one of each species is always kept. */
    fun adviseAll(scans: List<Scan>): Map<Long, Advice> {
        val result = scans.associate { it.id to advise(dex.byId[it.species], it.ivs, it.level, it.shadow) }.toMutableMap()
        scans.groupBy { it.species }.forEach { (id, group) ->
            if (dex.byId[id] != null && group.none { result[it.id]!!.verdict == Verdict.KEEP }) {
                val best = group.maxWith(compareBy({ it.ivs.total }, { it.cp }))
                result[best.id] = Advice(Verdict.KEEP, "o melhor que você tem desta espécie")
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
        fun safe(batch: List<Scan>): Boolean {
            val d = batch.map(::dexOf).toSet(); val c = batch.map { it.cp }.toSet(); val h = batch.map { it.hp }.toSet()
            return others.none { dexOf(it) in d && it.cp in c && it.hp in h }
        }
        val batches = mutableListOf<MutableList<Scan>>()
        for (scan in transfer.filter { dexOf(it) != null }.sortedBy(::dexOf)) {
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

        const val NAME_LIMIT = 12

        /** Fills the template and shortens the species name so the result fits in the game's limit. */
        fun nickname(template: String, s: Species, ivs: Ivs, level: Double, great: Int?, ultra: Int?): String {
            val rest = template.replace("{iv}", "${ivs.percent}").replace("{a}", "${ivs.atk}").replace("{d}", "${ivs.def}")
                .replace("{p}", "${ivs.sta}").replace("{nv}", "${level.toInt()}")
                .replace("{gl}", great?.toString() ?: "").replace("{ul}", ultra?.toString() ?: "")
            val room = (NAME_LIMIT - rest.replace("{nome}", "").length).coerceAtLeast(0)
            return rest.replaceFirst("{nome}", s.name.take(room).trim()).replace("{nome}", "").take(NAME_LIMIT)
        }
    }
}
