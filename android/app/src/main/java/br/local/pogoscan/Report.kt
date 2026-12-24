package br.local.pogoscan

import java.util.Locale

/** Texts shown to the user. */
class Report(private val calc: Calc, private val advisor: Advisor) {
    private val dex = calc.dex

    companion object {
        val TYPES = mapOf("normal" to "Normal", "fire" to "Fogo", "water" to "Água", "grass" to "Planta", "electric" to "Elétrico",
            "ice" to "Gelo", "fighting" to "Lutador", "poison" to "Venenoso", "ground" to "Terrestre", "flying" to "Voador",
            "psychic" to "Psíquico", "bug" to "Inseto", "rock" to "Pedra", "ghost" to "Fantasma", "dragon" to "Dragão",
            "dark" to "Sombrio", "steel" to "Aço", "fairy" to "Fada")
        fun num(x: Double) = if (x == x.toInt().toDouble()) "${x.toInt()}" else String.format(Locale("pt", "BR"), "%.1f", x)
    }

    private fun move(id: String) = dex.moves[id]?.name ?: id

    fun card(raw: Raw, found: Identified, shadow: Boolean): String {
        val title = (found.species?.label ?: raw.name ?: "Nome não lido") + if (shadow) " · sombroso" else ""
        val out = StringBuilder(title)
        out.append("\nPC ${raw.cp ?: "—"}   PS ${raw.hp ?: "—"}   IV ${raw.ivs ?: "—"}")
        raw.ivs?.let { out.append("  (${it.percent}%)") }
        val s = found.species ?: return out.append("\n${found.problem}").toString()
        val level = found.levels.first()
        out.append("\nNível ${found.levels.joinToString(" ou ") { num(it) }}")
        for (league in listOf(League.GREAT, League.ULTRA)) calc.rank(s, raw.ivs!!, league, level)
            ?.let { out.append("   ${league.short} nº ${it.position}") }
        advisor.bestPvp(s, raw.ivs!!, level)?.takeIf { it.first != s && it.third.position <= 100 }
            ?.let { out.append("\nEvoluindo: ${it.first.label} ${it.second.short} nº ${it.third.position}") }
        val advice = advisor.advise(s, raw.ivs, level, shadow)
        return out.append("\n${advice.verdict.title}: ${advice.reason}").toString()
    }

    fun detail(e: Scan, advice: Advice?): String {
        val s = dex.byId[e.species] ?: return "Espécie não definida. Texto lido: ${e.nameRead}"
        val out = StringBuilder("PC ${e.cp} · PS ${e.hp} · IV ${e.ivs} (${e.ivs.percent}%) · nível ${num(e.level)}\n")
        advice?.let { out.append("${it.verdict.title}: ${it.reason}\n") }
        out.append("\nPVP\n")
        for (t in dex.line(s)) for (league in League.values()) {
            val r = calc.rank(t, e.ivs, league, e.level)
            val score = t.scores[league.ordinal]
            if (r != null) {
                val c = calc.cost(e.level, r.level, e.shadow)
                out.append("${t.label} · ${league.title}: nº ${r.position} (${num(r.percent)}%), PC ${r.cp} no nível ${num(r.level)}")
                if (score > 0) out.append(", espécie ${num(score)}/100")
                out.append("\n   custo: ${c.dust} poeira, ${c.candy} doces, ${c.xl} doces GG\n")
            }
        }
        val steps = listOf(20.0, 25.0, 30.0, 35.0, 40.0, 45.0, 50.0).filter { it > e.level }
        if (steps.isNotEmpty()) out.append("\nFORTALECER\n")
        for (l in steps) {
            val c = calc.cost(e.level, l, e.shadow)
            out.append("Nível ${num(l)}: PC ${dex.cp(s, e.ivs, dex.row(l).cpm)}, ${c.dust} poeira, ${c.candy} doces, ${c.xl} GG\n")
        }
        if (s.evolutions.isNotEmpty()) out.append("\nEVOLUIR AGORA\n")
        for (ev in s.evolutions) dex.byId[ev.id]?.let { t ->
            val cpm = dex.row(e.level).cpm
            val candy = if (ev.candy > 0) "${ev.candy} doces" else "doces: sem dado"
            out.append("${t.label}: PC ${dex.cp(t, e.ivs, cpm)}, PS ${dex.hp(t, e.ivs, cpm)} ($candy)\n")
        }
        if (e.shadow) {
            val pure = Ivs(minOf(15, e.ivs.atk + 2), minOf(15, e.ivs.def + 2), minOf(15, e.ivs.sta + 2))
            val level = maxOf(25.0, e.level)
            out.append("\nPURIFICAR\nIV $pure (${pure.percent}%), nível ${num(level)}, PC ${dex.cp(s, pure, dex.row(level).cpm)}\n")
        }
        return out.toString().trim()
    }

    fun species(s: Species): String {
        val perfect = Ivs(15, 15, 15)
        val out = StringBuilder("Nº ${s.dex} · ${s.types.joinToString("/") { TYPES[it] ?: it }}\n")
        s.protection?.let { out.append("Protegido: $it\n") }
        out.append("Ataque ${s.atk} · Defesa ${s.def} · PS ${s.sta}\n")
        out.append("PC máximo: ${dex.cp(s, perfect, dex.row(40.0).cpm)} (nv 40), ${dex.cp(s, perfect, dex.row(50.0).cpm)} (nv 50)\n")
        out.append("Companheiro: ${s.buddy} km · 2º golpe: ${s.thirdMove} poeira\n")
        fun kinds(test: (Double) -> Boolean) = dex.typeNames.map { it to dex.effectiveness(it, s.types) }.filter { test(it.second) }
            .sortedByDescending { it.second }.joinToString(", ") { "${TYPES[it.first]} ×${String.format(Locale("pt", "BR"), "%.2f", it.second)}" }
        out.append("\nFRACO CONTRA\n${kinds { it > 1.01 }.ifEmpty { "nada" }}\n\nRESISTE A\n${kinds { it < .99 }.ifEmpty { "nada" }}\n")
        if (s.evolutions.isNotEmpty()) out.append("\nEVOLUI PARA\n" + s.evolutions.mapNotNull { e -> dex.byId[e.id]?.let {
            "${it.label}" + if (e.candy > 0) " (${e.candy} doces)" else "" } }.joinToString("\n") + "\n")
        out.append("\nGOLPES ÁGEIS (PvP, por turno)\n")
        s.fast.mapNotNull { dex.moves[it] }.forEach { m ->
            out.append("${m.name} · ${TYPES[m.type]}: ${num(m.power / m.turns)} dano, ${num(m.gain.toDouble() / m.turns)} energia${star(s, m)}\n")
        }
        out.append("\nGOLPES CARREGADOS (PvP)\n")
        s.charged.mapNotNull { dex.moves[it] }.forEach { m ->
            out.append("${m.name} · ${TYPES[m.type]}: ${num(m.power)} dano, ${m.energy} energia${star(s, m)}\n")
        }
        if (s.elite.isNotEmpty()) out.append("* golpe especial (MT de elite ou evento)\n")
        val leagues = League.values().filter { s.scores[it.ordinal] > 0 }
        if (leagues.isNotEmpty()) out.append("\nPVPOKE\n" + leagues.joinToString("\n") {
            "${it.title}: ${num(s.scores[it.ordinal])}/100 · ${s.sets[it.ordinal].joinToString(", ") { m -> move(m) }}" })
        return out.toString().trim()
    }

    private fun star(s: Species, m: Move) = if (m.id in s.elite) " *" else ""

    fun raid(results: List<RaidResult>, boss: Boss, weather: Weather, friendship: Double): String {
        if (results.isEmpty()) return "Nenhum atacante com dados suficientes."
        val out = StringBuilder()
        val team = results.take(6)
        val dps = team.sumOf { it.dps } / team.size
        val players = kotlin.math.ceil(boss.tier.hp / (dps * boss.tier.seconds * .85)).toInt()
        out.append("Com os 6 primeiros: cerca de $players treinador(es). Estimativa, sem contar esquivas.\n\n")
        results.forEachIndexed { i, r ->
            val a = r.attacker
            out.append("${i + 1}. ${a.species.label}${if (a.shadow) " sombroso" else ""} · nv ${num(a.level)} · IV ${a.ivs}\n")
            out.append("   ${r.fast.name} + ${r.charged.name}\n   DPS ${num(r.dps)} · dano total ${r.tdo.toInt()}\n")
            val steps = calc.breakpoints(r, boss, weather, friendship).drop(1)
            if (steps.isNotEmpty()) out.append("   ganha dano: " + steps.take(3).joinToString(", ") { "nv ${num(it.first)} (${it.second})" } + "\n")
        }
        return out.toString().trim()
    }
}
