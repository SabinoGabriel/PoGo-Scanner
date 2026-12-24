package br.local.pogoscan

import java.text.Normalizer

data class NameChoice(val nickname: String, val description: String) {
    val preview get() = "$nickname\n$description"
}

/** Names for a league: the species is the evolution these IVs are good for, not the current one. */
object PvpNames {
    const val DEFAULT = "{nome}{iv^}{liga}{pvp}"

    fun marker(league: League, circled: Boolean) = when (league) {
        League.GREAT -> if (circled) "Ⓖ" else "G"
        League.ULTRA -> if (circled) "Ⓤ" else "U"
        League.MASTER -> if (circled) "Ⓜ" else "M"
    }

    /** Worst position that still reaches the minimum, to explain what the percentage means. */
    fun lastPosition(minimum: Int) = 4096 - Math.ceil(minimum * 40.95 - 1e-9).toInt()

    private class Target(val species: Species, val league: League, val rank: PvpRank)

    private val CODES = listOf("{liga}", "{pvp}", "{pvp^}", "{pos}")
    fun usesLeague(template: String) = Advisor.tidy(template).let { t -> CODES.any { it in t } }

    // Species that are good in the league come first.
    private fun List<Target>.ordered(calc: Calc, shadow: Boolean) =
        sortedWith(compareByDescending<Target> { it.species.score(it.league, shadow) >= calc.minScore }.thenBy { it.rank.position })

    private fun name(calc: Calc, target: Target, iv: Ivs, level: Double, shadow: Boolean, circled: Boolean, template: String, note: String = ""): NameChoice {
        val t = target.species
        val rank = target.rank
        val model = Advisor.tidy(template).replace("{liga}", marker(target.league, circled)).replace("{pvp}", "${rank.betterThan}")
            .replace("{pvp^}", Advisor.raised(rank.betterThan)).replace("{pos}", "${rank.position}")
        val name = Advisor.nickname(model, t, iv, rank.level, League.values().map { calc.rank(t, iv, it, level)?.position }, shadow)
        val score = t.score(target.league, shadow)
        return NameChoice(name, "${t.label} · ${target.league.title} · ${rank.position}º de 4096" +
            (if (score > 0) " · nota ${score.toInt()}" else "") + note)
    }

    /** One name for each evolution and league that reach the minimum. */
    fun choices(calc: Calc, base: Species, iv: Ivs, level: Double, shadow: Boolean, minimum: Int, circled: Boolean = true,
                template: String = DEFAULT): List<NameChoice> =
        calc.dex.line(base).filter { it == base || (it.released && !it.mega) }
            .flatMap { t -> League.values().mapNotNull { l -> calc.rank(t, iv, l, level)?.let { Target(t, l, it) } } }
            .filter { it.rank.position <= lastPosition(minimum) }.ordered(calc, shadow)
            .map { name(calc, it, iv, level, shadow, circled, template) }

    /** The final evolution for each league, even with ordinary IVs. The best league comes first. */
    private fun finals(calc: Calc, base: Species, iv: Ivs, level: Double, shadow: Boolean) =
        League.values().mapNotNull { l -> calc.peak(base, iv, l, level, shadow)?.let { Target(it.first, l, it.second) } }.ordered(calc, shadow)

    /** The normal name. With league codes in its template, it is about the evolution for the best league. */
    fun normal(calc: Calc, base: Species, iv: Ivs, level: Double, shadow: Boolean, circled: Boolean, template: String): NameChoice {
        if (usesLeague(template)) finals(calc, base, iv, level, shadow).firstOrNull()
            ?.let { return name(calc, it, iv, level, shadow, circled, template) }
        val ranks = League.values().map { calc.peak(base, iv, it, level, shadow)?.second?.position }
        return NameChoice(Advisor.nickname(template, base, iv, level, ranks, shadow), "Normal · ${base.label} · IV ${iv.percent}%")
    }

    /** Everything offered when copying: when no league reaches the minimum, the final evolutions are still offered, with a warning. */
    fun all(calc: Calc, base: Species, iv: Ivs, level: Double, shadow: Boolean, minimum: Int, circled: Boolean,
            normal: String, pvp: String): List<NameChoice> {
        val good = choices(calc, base, iv, level, shadow, minimum, circled, pvp).ifEmpty {
            finals(calc, base, iv, level, shadow).map { name(calc, it, iv, level, shadow, circled, pvp, " · abaixo do mínimo") }
        }
        return (listOf(normal(calc, base, iv, level, shadow, circled, normal)) + good).distinctBy { it.nickname }
    }

    /**
     * Beginnings of species names that a nickname made by this app may contain, best guess first.
     * The league and region letters may be glued to the name: "CharizU100", "NineAU98".
     */
    fun prefixes(name: String): List<String> {
        // Turns raised and circled characters into plain ones, as the text recognition usually does.
        val plain = Normalizer.normalize(name, Normalizer.Form.NFKC)
        if (plain.none { it.isDigit() }) return emptyList()
        val start = Dex.normalize(plain.takeWhile { !it.isDigit() })
        return (0..2).map { start.dropLast(it) }.filter { it.length >= 3 || it == start && it.length >= 2 }
    }
}
