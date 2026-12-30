package br.local.pogoscan

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

data class Stage(val species: Species, val candy: Int?, val tradeSaving: Int)
data class Projection(val cp: Int, val hp: Int, val power: Cost, val candy: Int?, val steps: Int)
data class LeagueOption(val stage: Stage, val league: League, val rank: PvpRank)

class Planner(private val calc: Calc, private val scan: Scan) {
    private val dex = calc.dex
    val stages = buildList<Stage> {
        fun visit(stage: Stage) {
            if (any { it.species.id == stage.species.id }) return
            add(stage)
            for (edge in EvolutionGuide.paths(stage.species, scan.ivs)) {
                val next = dex.byId[edge.id] ?: continue
                if (!next.released || next.mega) continue
                val cost = stage.candy?.takeIf { edge.candy > 0 }?.plus(edge.candy)
                val saving = if (!scan.shadow && EvolutionGuide.trade(stage.species)) edge.candy else 0
                visit(Stage(next, cost, stage.tradeSaving + saving))
            }
        }
        visit(Stage(dex.byId.getValue(scan.species), 0, 0))
    }

    fun limit(stage: Stage, cap: Int) = dex.levels.lastOrNull {
        it.level in scan.level..50.0 && dex.cp(stage.species, scan.ivs, it.cpm) <= cap
    }?.level

    fun project(stage: Stage, level: Double): Projection {
        require(stage in stages && level in scan.level..50.0 && level * 2 % 1.0 == 0.0)
        val cpm = dex.row(level).cpm
        val power = calc.cost(scan.level, level, scan.shadow)
        return Projection(dex.cp(stage.species, scan.ivs, cpm), dex.hp(stage.species, scan.ivs, cpm),
            power, stage.candy?.plus(power.candy), ((level - scan.level) * 2).toInt())
    }

    fun meta() = stages.flatMap { stage ->
        listOf(League.GREAT, League.ULTRA).mapNotNull { league ->
            if (stage.species.score(league, scan.shadow) < calc.minScore) return@mapNotNull null
            calc.rank(stage.species, scan.ivs, league, scan.level)?.let { LeagueOption(stage, league, it) }
        }
    }.sortedBy { it.rank.position }
}

private val dateFormat = DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT)

fun Scan.corrected(dex: Dex, target: Species, pc: Int, ps: Int, iv: Ivs, date: String, isShadow: Boolean): Scan {
    require(listOf(iv.atk, iv.def, iv.sta).all { it in 0..15 }) { "Cada IV deve estar entre 0 e 15." }
    val capture = date.trim().takeIf { it.isNotEmpty() }?.let {
        runCatching { LocalDate.parse(it, dateFormat).toString() }.getOrNull()
            ?: throw IllegalArgumentException("Use uma data válida em DD/MM/AAAA ou deixe em branco.")
    }
    val levels = dex.fit(target, pc, ps, iv)
    require(levels.isNotEmpty()) { "PC, PS e IV não combinam com ${target.label}." }
    val chosen = level.takeIf { it in levels } ?: levels.first()
    return withSpecies(target, chosen).copy(cp = pc, hp = ps, ivs = iv, caught = capture, shadow = isShadow)
}

object NameBlocks {
    val labels = linkedMapOf("nome" to "Nome", "adp" to "⓪⑬⑮", "iv" to "IV 62", "iv^" to "IV ⁶²",
        "liga" to "Liga", "pvp" to "PvP %", "pvp^" to "PvP ⁹⁹", "pos" to "Posição", "nv" to "Nível",
        "forma" to "Forma", "s" to "★ Sombroso")
    fun toggle(model: String, code: String): String {
        require(code in labels)
        val token = "{$code}"
        if (token !in Advisor.tidy(model)) return model + token
        return Regex("[{][^{}]*[}]").replace(model) { if (Advisor.tidy(it.value) == token) "" else it.value }
    }
}
