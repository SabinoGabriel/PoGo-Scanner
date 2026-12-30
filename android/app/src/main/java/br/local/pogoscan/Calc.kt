package br.local.pogoscan

import kotlin.math.*

enum class League(val title: String, val short: String, val cap: Int) {
    GREAT("Grande Liga", "GL", 1500), ULTRA("Ultraliga", "UL", 2500), MASTER("Liga Mestra", "LM", Int.MAX_VALUE)
}

/**
 * [percent] is the stat product relative to the best one. It is high for almost everybody (often above 95%),
 * so it must not be used to tell good IVs from bad ones: [betterThan] is the measure for that.
 */
class PvpRank(val position: Int, val level: Double, val cp: Int, val percent: Double) {
    /** Percentage of the other combinations that are worse. Truncated: only the 1st place shows 100. */
    val betterThan get() = (4096 - position) * 100 / 4095
}
class Cost(val dust: Int, val candy: Int, val xl: Int)
/** [moves] null means every move of the species is allowed; [scan] is the saved Pokemon, if any. */
class Attacker(val species: Species, val ivs: Ivs, val level: Double, val shadow: Boolean = false,
    val moves: Moves? = null, val scan: Scan? = null)
enum class RaidMode(val title: String) {
    CONFIRMED("Hoje, só com golpes confirmados"), CURRENT("Hoje, incluindo golpes estimados"), OPTIMIZED("Minha equipe com os melhores golpes"),
    POTENTIAL("Minha equipe evoluída no nível 40"), IDEAL("Ideal: todas as espécies")
}
class Boss(val species: Species, val tier: Tier)
class RaidResult(val attacker: Attacker, val fast: Move, val charged: Move, val dps: Double, val tdo: Double) {
    val rating get() = (dps.pow(3) * tdo).pow(0.25)
}

enum class Tier(val title: String, val hp: Int, val cpm: Double, val seconds: Int) {
    ONE("Nível 1", 600, .5974, 180), THREE("Nível 3", 3600, .73, 180), FIVE("Nível 5", 15000, .79, 300),
    MEGA("Mega", 9000, .79, 300), MEGA_LEGENDARY("Mega lendária", 22500, .79, 300)
}

enum class Weather(val title: String, vararg val types: String) {
    NONE("Sem bônus de clima"), SUNNY("Ensolarado", "grass", "fire", "ground"), RAIN("Chuva", "water", "electric", "bug"),
    PARTLY("Parcialmente nublado", "normal", "rock"), CLOUDY("Nublado", "fairy", "fighting", "poison"),
    WINDY("Ventando", "flying", "dragon", "psychic"), SNOW("Neve", "ice", "steel"), FOG("Neblina", "dark", "ghost")
}

class Calc(val dex: Dex, var minScore: Int = 80) {
    /** Sorted stat products, 32 KB each: only the most recent stay in memory. */
    private val products = object : LinkedHashMap<String, DoubleArray>(256, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, DoubleArray>?) = size > 400
    }

    /** Highest level (up to 50) that stays under the league cap, or null. */
    private fun topRow(s: Species, iv: Ivs, cap: Int): LevelRow? {
        var low = 0
        var high = 98 // level 50
        if (dex.cp(s, iv, dex.levels[0].cpm) > cap) return null
        while (low < high) {
            val mid = (low + high + 1) / 2
            if (dex.cp(s, iv, dex.levels[mid].cpm) <= cap) low = mid else high = mid - 1
        }
        return dex.levels[low]
    }

    private fun product(s: Species, iv: Ivs, row: LevelRow) =
        (s.atk + iv.atk) * row.cpm * (s.def + iv.def) * row.cpm * dex.hp(s, iv, row.cpm)

    /** Position of these IVs among all 4096 combinations; 1 is the best. */
    fun rank(s: Species, iv: Ivs, league: League, currentLevel: Double = 1.0): PvpRank? {
        val row = topRow(s, iv, league.cap) ?: return null
        if (currentLevel > row.level && league != League.MASTER) return null // already above the cap
        val sorted = synchronized(products) {
            products.getOrPut("${s.id}/${league.cap}") {
                DoubleArray(4096) { n ->
                    val other = Ivs(n shr 8, n shr 4 and 15, n and 15)
                    topRow(s, other, league.cap)?.let { product(s, other, it) } ?: 0.0
                }.also { it.sort() }
            }
        }
        val mine = product(s, iv, row)
        // Upper bound: tied combinations share their position, including floating-point noise.
        var low = 0
        var high = sorted.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (sorted[mid] <= mine + 1e-6) low = mid + 1 else high = mid
        }
        return PvpRank(1 + sorted.size - low, row.level, dex.cp(s, iv, row.cpm), mine * 100 / sorted.last())
    }

    /**
     * Rank once fully evolved. With several final evolutions, the one where these IVs place best
     * among those that are good in the league ([minScore] or more), or among all if none is.
     */
    fun peak(s: Species, iv: Ivs, league: League, currentLevel: Double = 1.0, shadow: Boolean = false): Pair<Species, PvpRank>? {
        val ranked = dex.finals(s).mapNotNull { t -> rank(t, iv, league, currentLevel)?.let { t to it } }
        return ranked.filter { it.first.score(league, shadow) >= minScore }.ifEmpty { ranked }.minByOrNull { it.second.position }
    }

    /** The final evolution where these IVs place best, whatever its strength in the league. */
    fun bestIvPeak(s: Species, iv: Ivs, league: League, currentLevel: Double = 1.0) =
        dex.finals(s).mapNotNull { t -> rank(t, iv, league, currentLevel)?.let { t to it } }.minByOrNull { it.second.position }

    fun cost(from: Double, to: Double, shadow: Boolean = false): Cost {
        val rows = dex.levels.filter { it.level >= from && it.level < to }
        val rate = if (shadow) 1.2 else 1.0
        fun sum(value: (LevelRow) -> Int) = rows.sumOf { ceil(value(it) * rate - 1e-9).toInt() }
        return Cost(sum { it.dust }, sum { it.candy }, sum { it.xl })
    }

    // Raids. An estimate: it assumes continuous attacks, without dodging.
    private fun damage(power: Double, atk: Double, def: Double, bonus: Double) = floor(.5 * power * atk / def * bonus) + 1

    private fun bonus(move: Move, attacker: Species, defender: Species, weather: Weather) =
        (if (move.type in attacker.types) 1.2 else 1.0) * dex.effectiveness(move.type, defender.types) *
            (if (move.type in weather.types) 1.2 else 1.0)

    private fun moveset(s: Species, only: Moves? = null): Pair<List<Move>, List<Move>> {
        fun usable(ids: List<String>) = ids.mapNotNull { dex.moves[it] }.filter { it.raidMs > 0 && it.raidEnergy > 0 }
        return usable(only?.let { listOf(it.fast) } ?: s.fast) to usable(only?.charged ?: s.charged)
    }

    private fun weave(fast: Move, fastDamage: Double, charged: Move, chargedDamage: Double, pause: Int = 0): Double {
        val n = charged.raidEnergy.toDouble() / fast.raidEnergy
        return (n * fastDamage + chargedDamage) * 1000 / (n * (fast.raidMs + pause) + charged.raidMs + pause)
    }

    fun raid(a: Attacker, boss: Boss, weather: Weather = Weather.NONE, friendship: Double = 1.0, type: String? = null): RaidResult? {
        val cpm = dex.row(a.level).cpm
        val atk = (a.species.atk + a.ivs.atk) * cpm * if (a.shadow) 1.2 else 1.0
        val def = (a.species.def + a.ivs.def) * cpm * if (a.shadow) 1 / 1.2 else 1.0
        val bossAtk = (boss.species.atk + 15) * boss.tier.cpm
        val bossDef = (boss.species.def + 15) * boss.tier.cpm
        val (bossFast, bossCharged) = moveset(boss.species)
        val incoming = bossFast.flatMap { f -> bossCharged.map { c ->
            weave(f, damage(f.raidPower, bossAtk, def, bonus(f, boss.species, a.species, weather)),
                c, damage(c.raidPower, bossAtk, def, bonus(c, boss.species, a.species, weather)), 2000)
        } }.average().takeIf { !it.isNaN() } ?: (900 / def)
        val seconds = dex.hp(a.species, a.ivs, cpm) / incoming
        val (fast, all) = moveset(a.species, a.moves)
        val charged = all.filter { type == null || it.type == type }
        return fast.flatMap { f -> charged.map { c ->
            val dps = weave(f, damage(f.raidPower, atk, bossDef, bonus(f, a.species, boss.species, weather) * friendship),
                c, damage(c.raidPower, atk, bossDef, bonus(c, a.species, boss.species, weather) * friendship))
            RaidResult(a, f, c, dps, dps * seconds)
        } }.maxByOrNull { it.rating }
    }

    /** Damage one trainer does before the time runs out, entering again after the whole team faints. */
    fun damageInTime(team: List<RaidResult>, tier: Tier): Double {
        val total = team.sumOf { it.tdo }
        val alive = team.sumOf { it.tdo / it.dps }
        return if (alive >= tier.seconds) total * tier.seconds / alive else total * tier.seconds / (alive + 15)
    }

    fun attackers(scans: List<Scan>, mode: RaidMode): List<Attacker> {
        if (mode == RaidMode.IDEAL) return dex.all.filter { it.released && !it.mega }.map { Attacker(it, Ivs(15, 15, 15), 40.0) }
        return scans.flatMap { e ->
            val s = dex.byId[e.species] ?: return@flatMap emptyList()
            when (mode) {
                RaidMode.CONFIRMED -> if (e.moves == null) emptyList() else listOf(Attacker(s, e.ivs, e.level, e.shadow, e.moves, e))
                RaidMode.CURRENT -> listOf(Attacker(s, e.ivs, e.level, e.shadow, e.moves, e))
                RaidMode.OPTIMIZED -> listOf(Attacker(s, e.ivs, e.level, e.shadow, null, e))
                else -> dex.finals(s).map { Attacker(it, e.ivs, maxOf(40.0, e.level), e.shadow, null, e) }
            }
        }
    }

    /** Best attackers against a boss, each saved Pokemon at most once. */
    fun counters(attackers: List<Attacker>, boss: Boss, weather: Weather = Weather.NONE, friendship: Double = 1.0) =
        ranked(attackers.mapNotNull { raid(it, boss, weather, friendship) })

    /** Best attackers of one type, against a generic boss that neither resists nor is weak to it. */
    fun byType(attackers: List<Attacker>, type: String) = ranked(attackers.mapNotNull { raid(it, generic, type = type) })

    /** What is shown: estimates never push down, nor mix with, Pokemon whose moves are known. */
    fun shown(results: List<RaidResult>, mode: RaidMode): List<RaidResult> {
        if (mode != RaidMode.CURRENT) return results.take(20)
        val (known, guessed) = results.partition { it.attacker.moves != null }
        return known.take(20) + guessed.take(10)
    }

    private fun ranked(results: List<RaidResult>) = results.sortedByDescending { it.rating }
        .distinctBy { it.attacker.scan?.id ?: it.attacker.species.id }

    val generic = Boss(Species("alvo", 0, "Alvo", "Alvo", "", 200, 180, 200, emptyList(), "-", emptyList(), emptyList(), emptyList(),
        emptySet(), 0, 0, listOf(0.0, 0.0, 0.0), listOf(emptyList(), emptyList(), emptyList()), false, "alvo", listOf(0.0, 0.0, 0.0)), Tier.FIVE)

    /** Levels, from the current one to 50, at which the fast move starts doing more damage. */
    fun breakpoints(r: RaidResult, boss: Boss, weather: Weather, friendship: Double): List<Pair<Double, Int>> {
        val s = r.attacker.species
        val bossDef = (boss.species.def + 15) * boss.tier.cpm
        val hits = dex.levels.filter { it.level >= r.attacker.level && it.level <= 50 }.map { row ->
            val atk = (s.atk + r.attacker.ivs.atk) * row.cpm * if (r.attacker.shadow) 1.2 else 1.0
            row.level to damage(r.fast.raidPower, atk, bossDef, bonus(r.fast, s, boss.species, weather) * friendship).toInt()
        }
        return hits.filterIndexed { i, h -> i == 0 || h.second != hits[i - 1].second }
    }

    /** Best trio for a league: high scores and few weaknesses in common. */
    fun team(entries: List<Scan>, league: League, evolve: Boolean = true): List<Pair<Scan, Species>> {
        val pool = entries.flatMap { e ->
            val base = dex.byId[e.species] ?: return@flatMap emptyList()
            (if (evolve) dex.line(base) else listOf(base)).mapNotNull { species ->
                val score = species.score(league, e.shadow)
                if (score <= 0) return@mapNotNull null
                val result = rank(species, e.ivs, league, e.level) ?: return@mapNotNull null
                Triple(e, species, score + result.percent / 10)
            }
        }.sortedByDescending { it.third }
            // Two of each species: the best one may be needed in another role, such as two Eevees that evolve differently.
            .groupBy { it.second.id }.values.take(30).flatMap { it.take(2) }
        val weak = pool.map { p -> dex.typeNames.map { t -> dex.effectiveness(t, p.second.types) > 1.01 } }
        var best = emptyList<Triple<Scan, Species, Double>>()
        var top = Double.NEGATIVE_INFINITY
        for (a in pool.indices) for (b in a + 1 until pool.size) for (c in b + 1 until pool.size) {
            val trio = listOf(pool[a], pool[b], pool[c])
            if (trio.distinctBy { it.first.id }.size < 3 || trio.distinctBy { it.second.dex }.size < 3) continue
            val shared = dex.typeNames.indices.sumOf { t -> max(0, listOf(a, b, c).count { weak[it][t] } - 1) }
            val value = trio.sumOf { it.third } - shared * 6
            if (value > top) { top = value; best = trio }
        }
        return best.map { it.first to it.second }
    }
}
