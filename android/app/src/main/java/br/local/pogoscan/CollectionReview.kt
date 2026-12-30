package br.local.pogoscan

private data class Identity(val species: String, val cp: Int, val hp: Int, val ivs: Ivs, val shadow: Boolean)

/** These are clues for review, never an instruction to merge or remove records. */
fun duplicateIds(scans: List<Scan>): Set<Long> = buildSet {
    val groups = scans.filter { it.trashedAt == 0L && it.species.isNotBlank() }
        .groupBy { Identity(it.species, it.cp, it.hp, it.ivs, it.shadow) }
    for (group in groups.values) {
        if (group.size < 2) continue
        val counts = group.groupingBy { it.caught }.eachCount()
        for (s in group) if (null in counts || counts.getValue(s.caught) > 1) add(s.id)
    }
}

data class FamilyResult(val count: Int, val position: Int, val best: Scan) {
    val summary get() = "${position}º IV da família · $count exemplares"
}

fun compareFamilies(scans: List<Scan>, dex: Dex): Map<Long, FamilyResult> = buildMap {
    val groups = scans.filter { it.trashedAt == 0L && it.species in dex.byId }
        .groupBy { dex.byId.getValue(it.species).family }
    for (group in groups.values) {
        val sorted = group.sortedWith(compareByDescending<Scan> { it.ivs.total }.thenByDescending { it.cp }.thenBy { it.id })
        sorted.forEachIndexed { i, s -> put(s.id, FamilyResult(group.size, i + 1, sorted.first())) }
    }
}

/** Costlier rankings are only computed when the user opens the suggestion list. */
object CollectionReview {
    fun defenders(dex: Dex, scans: List<Scan>) = scans.filter {
        it.trashedAt == 0L && !it.shadow && dex.byId[it.species]?.let { sp -> sp.protection == null && !sp.mega } == true
    }.sortedByDescending { (dex.byId.getValue(it.species).def + it.ivs.def) * dex.row(it.level).cpm * it.hp }.take(6)

    fun analyze(calc: Calc, advisor: Advisor, scans: List<Scan>): Map<Long, Advice> {
        val dex = calc.dex
        val active = scans.filter { it.trashedAt == 0L }
        val result = advisor.adviseAll(active).toMutableMap()
        fun keep(s: Scan, reason: String) {
            if (result[s.id]?.verdict == Verdict.TRANSFER) result[s.id] = Advice(Verdict.KEEP, reason)
        }
        val duplicates = duplicateIds(active)
        val valid = active.filter { s ->
            val sp = dex.byId[s.species] ?: return@filter false
            if (s.level !in dex.fit(sp, s.cp, s.hp, s.ivs)) {
                if (result[s.id]?.verdict == Verdict.TRANSFER) result[s.id] = Advice(Verdict.REVIEW, "confira os atributos")
                return@filter false
            }
            if (s.caught != null && s.caught < "2019-01-01") keep(s, "captura anterior a 2019")
            if (s.id in duplicates && result[s.id]?.verdict == Verdict.TRANSFER)
                result[s.id] = Advice(Verdict.REVIEW, "possível duplicata")
            true
        }
        val family = compareFamilies(valid, dex)
        for (s in valid) if (family[s.id]?.position == 1) keep(s, "maior IV da família")
        defenders(dex, valid).forEach { keep(it, "entre os seis defensores por resistência estimada") }
        for (mode in listOf(RaidMode.CURRENT, RaidMode.POTENTIAL)) {
            val attackers = calc.attackers(valid, mode)
            for (type in dex.typeNames) {
                val label = Report.TYPES[type] ?: type
                calc.byType(attackers, type).take(6).forEach { r ->
                    r.attacker.scan?.let { keep(it, "entre os seis atacantes de $label · ${mode.title}") }
                }
            }
        }
        data class Ranked(val scan: Scan, val species: Species, val rank: PvpRank, val score: Double)
        for (league in listOf(League.GREAT, League.ULTRA, League.MASTER)) {
            val pool = valid.flatMap { s ->
                dex.line(dex.byId.getValue(s.species)).mapNotNull { sp ->
                    val score = sp.score(league, s.shadow)
                    if (score < calc.minScore || sp.mega || !sp.released) return@mapNotNull null
                    calc.rank(sp, s.ivs, league, s.level)?.let { Ranked(s,sp,it,score) }
                }
            }
            pool.groupBy { it.species.id }.values.forEach { group ->
                group.sortedBy { it.rank.position }.take(3).forEach {
                    keep(it.scan, "entre os três melhores IVs de ${it.species.label} · ${league.title}")
                }
            }
            pool.sortedByDescending { it.score + it.rank.percent / 10 }.distinctBy { it.scan.id }.take(10).forEach {
                keep(it.scan, "entre os dez destaques da ${league.title}")
            }
        }
        val best = valid.groupBy { it.species }.mapValues { (_, group) ->
            group.maxWith(compareBy<Scan> { it.ivs.total }.thenBy { it.cp })
        }
        for (s in valid) if (result[s.id]?.verdict == Verdict.TRANSFER) {
            val better = best.getValue(s.species)
            result[s.id] = if (better.ivs.total > s.ivs.total)
                Advice(Verdict.TRANSFER, "IV ${s.ivs.percent}% · sem destaque. Há outro com IV ${better.ivs.percent}% e PC ${better.cp}.")
            else Advice(Verdict.REVIEW, "empate no maior IV da espécie")
        }
        return result
    }
}
