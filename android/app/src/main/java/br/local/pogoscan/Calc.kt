package br.local.pogoscan

import kotlin.math.*

enum class League(val title: String, val short: String, val cap: Int) {
    GREAT("Grande Liga", "GL", 1500), ULTRA("Ultraliga", "UL", 2500), MASTER("Liga Mestra", "LM", Int.MAX_VALUE)
}

class PvpRank(val position: Int, val level: Double, val cp: Int, val percent: Double)
class Cost(val dust: Int, val candy: Int, val xl: Int)
class Attacker(val species: Species, val ivs: Ivs, val level: Double, val shadow: Boolean = false)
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

class Calc(val dex: Dex) {
    private val products = HashMap<String, DoubleArray>()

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
        return PvpRank(1 + sorted.count { it > mine + 1e-6 }, row.level, dex.cp(s, iv, row.cpm), mine * 100 / sorted.last())
    }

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

    private fun moveset(s: Species) = s.fast.mapNotNull { dex.moves[it] }.filter { it.raidMs > 0 && it.raidEnergy > 0 } to
        s.charged.mapNotNull { dex.moves[it] }.filter { it.raidMs > 0 && it.raidEnergy > 0 }

    private fun weave(fast: Move, fastDamage: Double, charged: Move, chargedDamage: Double, pause: Int = 0): Double {
        val n = charged.raidEnergy.toDouble() / fast.raidEnergy
        return (n * fastDamage + chargedDamage) * 1000 / (n * (fast.raidMs + pause) + charged.raidMs + pause)
    }

    fun raid(a: Attacker, boss: Boss, weather: Weather = Weather.NONE, friendship: Double = 1.0): RaidResult? {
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
        val (fast, charged) = moveset(a.species)
        return fast.flatMap { f -> charged.map { c ->
            val dps = weave(f, damage(f.raidPower, atk, bossDef, bonus(f, a.species, boss.species, weather) * friendship),
                c, damage(c.raidPower, atk, bossDef, bonus(c, a.species, boss.species, weather) * friendship))
            RaidResult(a, f, c, dps, dps * seconds)
        } }.maxByOrNull { it.rating }
    }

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
    fun team(entries: List<Scan>, league: League): List<Pair<Scan, Species>> {
        val pool = entries.flatMap { e ->
            val base = dex.byId[e.species] ?: return@flatMap emptyList()
            dex.line(base).filter { it.scores[league.ordinal] > 0 && rank(it, e.ivs, league, e.level) != null }
                .map { Triple(e, it, it.scores[league.ordinal] + rank(it, e.ivs, league, e.level)!!.percent / 10) }
        }.sortedByDescending { it.third }.distinctBy { it.second.id }.take(30)
        var best = emptyList<Triple<Scan, Species, Double>>()
        var top = Double.NEGATIVE_INFINITY
        for (a in pool.indices) for (b in a + 1 until pool.size) for (c in b + 1 until pool.size) {
            val trio = listOf(pool[a], pool[b], pool[c])
            if (trio.distinctBy { it.first.id }.size < 3 || trio.distinctBy { it.second.dex }.size < 3) continue
            val shared = dex.typeNames.sumOf { t -> max(0, trio.count { dex.effectiveness(t, it.second.types) > 1.01 } - 1) }
            val value = trio.sumOf { it.third } - shared * 6
            if (value > top) { top = value; best = trio }
        }
        return best.map { it.first to it.second }
    }
}
