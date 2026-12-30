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
    fun moves(m: Moves?) = m?.let { "${move(it.fast)} + ${it.charged.joinToString(" / ") { c -> move(c) }}" } ?: "não lidos"
    fun score(s: Species, league: League, shadow: Boolean) = "${num(s.score(league, shadow))}/100" +
        if (s.borrowedScore(league, shadow)) " (estimada: nota da versão normal)" else ""
    /** Old and new numbers side by side, for the user to confirm it is the same Pokemon. */
    fun growth(old: Scan, new: Scan): String {
        fun line(what: String, a: String, b: String) = "$what: " + if (a == b) "$a (igual)" else "$a → $b"
        val date = java.text.SimpleDateFormat("dd/MM HH:mm", Locale("pt", "BR"))
        val kept = old.updatedWith(new).moves
        return listOf("É o mesmo Pokémon?", line("Espécie", title(old), title(new)), line("PC", "${old.cp}", "${new.cp}"),
            line("PS", "${old.hp}", "${new.hp}"), line("Nível", num(old.level), num(new.level)), line("IV", "${old.ivs}", "${new.ivs}"),
            line("Nome na tela", old.nameRead, new.nameRead),
            "Golpes: ${moves(old.moves)}" + if (old.moves != null && kept == null) " (serão apagados: evoluir muda os golpes)" else "",
            "Lido em: ${date.format(java.util.Date(old.time))}").joinToString("\n")
    }
    fun title(e: Scan) = (dex.byId[e.species]?.label ?: "? ${e.nameRead}") + if (e.shadow) " · sombroso" else ""

    /** [compact] keeps the card small enough to stay above the texts that are read. */
    fun card(raw: Raw, found: Identified, shadow: Boolean, compact: Boolean): String {
        val title = (found.species?.label ?: found.likely?.label ?: raw.name ?: "Nome não lido") + if (shadow) " · sombroso" else ""
        val out = StringBuilder(title)
        fun number(what: String, value: Int?) = "$what ${value ?: "—"}" + if (found.filled == what) " (calculado)" else ""
        out.append("\n${number("PC", raw.cp)}  ${number("PS", raw.hp)}  IV ${raw.ivs ?: "—"}")
        raw.ivs?.let { out.append(" (${it.percent}%)") }
        val s = found.species ?: return out.append("\n${found.problem?.replaceFirstChar { it.uppercase() }}").toString()
        val level = found.levels.first()
        out.append("\nNível ${found.levels.joinToString(" ou ") { num(it) }}")
        val finals = dex.finals(s)
        out.append("\n" + if (finals.size > 1) "Evoluído: " else if (finals.single() != s) "${finals.single().label}: " else "PvP: ")
        out.append(League.values().joinToString(" · ") { league ->
            val top = calc.peak(s, raw.ivs!!, league, level, shadow)
            if (top == null) "${league.short} acima de ${league.cap}"
            else "${league.short} ${top.second.position}º" + if (finals.size > 1) " (${top.first.name})" else ""
        })
        if (compact) return out.toString()
        for (h in advisor.highlights(s, raw.ivs!!, level, shadow)) out.append("\n★ $h")
        if (finals.size > 1) out.append("\nMelhor só pelo IV: " + listOf(League.GREAT, League.ULTRA).mapNotNull { l ->
            calc.bestIvPeak(s, raw.ivs, l, level)?.let { "${l.short} ${it.second.position}º (${it.first.name})" } }.joinToString(" · "))
        // Long families, such as Eevee's, are only listed in the full analysis.
        if (dex.line(s).size <= 4) for (t in dex.line(s)) for (league in listOf(League.GREAT, League.ULTRA))
            calc.rank(t, raw.ivs, league, level)?.let {
                out.append("\n${t.label} ${league.short} ${it.position}º: nv ${num(it.level)}, PC ${it.cp}")
            }
        return out.toString()
    }

    fun detail(e: Scan): String {
        val s = dex.byId[e.species] ?: return "Espécie não definida. Texto lido: ${e.nameRead}"
        val out = StringBuilder("PC ${e.cp} · PS ${e.hp} · IV ${e.ivs} (${e.ivs.percent}%) · nível ${num(e.level)}\nGolpes: ${moves(e.moves)}\n")
        val date = java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR"))
        out.append("Captura: ${e.caught?.split('-')?.reversed()?.joinToString("/") ?: "sem data"}\n")
        out.append("Cadastro: ${date.format(java.util.Date(e.createdAt))}\nÚltima leitura: ${date.format(java.util.Date(e.time))}\n")
        for (h in advisor.highlights(s, e.ivs, e.level, e.shadow)) out.append("★ $h\n")
        out.append("\nPVP\n")
        for (t in dex.line(s)) for (league in League.values()) {
            val r = calc.rank(t, e.ivs, league, e.level)
            val score = t.score(league, e.shadow)
            if (r != null) {
                val c = calc.cost(e.level, r.level, e.shadow)
                out.append("${t.label} · ${league.title}: nº ${r.position} (melhor que ${r.betterThan}%), PC ${r.cp} no nível ${num(r.level)}")
                if (score > 0) out.append(", espécie ${score(t, league, e.shadow)}")
                out.append("\n   custo: ${c.dust} poeira, ${c.candy} doces, ${c.xl} doces GG\n")
            }
        }
        val steps = listOf(20.0, 25.0, 30.0, 35.0, 40.0, 45.0, 50.0).filter { it > e.level }
        if (steps.isNotEmpty()) out.append("\nFORTALECER\n")
        for (l in steps) {
            val c = calc.cost(e.level, l, e.shadow)
            out.append("Nível ${num(l)}: PC ${dex.cp(s, e.ivs, dex.row(l).cpm)}, ${c.dust} poeira, ${c.candy} doces, ${c.xl} GG\n")
        }
        val guide = EvolutionGuide.describe(dex, s, e.ivs, e.shadow, e.level)
        if (guide.isNotEmpty()) out.append("\nCOMO EVOLUIR\n$guide\n")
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
        val guide = EvolutionGuide.describe(dex, s)
        if (guide.isNotEmpty()) out.append("\nCOMO EVOLUIR\n$guide\n")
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

    private fun attacker(i: Int, r: RaidResult, mode: RaidMode): String {
        val a = r.attacker
        val out = StringBuilder("${i + 1}. ${a.species.label}${if (a.shadow) " sombroso" else ""} · nv ${num(a.level)} · IV ${a.ivs}\n")
        out.append("   ${r.fast.name} + ${r.charged.name}\n   DPS ${num(r.dps)} · dano total ${r.tdo.toInt()}\n")
        val e = a.scan ?: return out.toString()
        if (mode == RaidMode.CURRENT && e.moves == null) out.append("   ⚠ estimado: supõe os melhores golpes\n")
        if (mode == RaidMode.OPTIMIZED && e.moves != null) {
            val change = listOf(r.fast, r.charged).filter { it.id != e.moves.fast && it.id !in e.moves.charged }
            if (change.isEmpty()) out.append("   ✓ já tem os golpes\n")
            for (m in change) out.append("   falta ${m.name}: ${if (m.id in a.species.elite) "MT de elite ou evento" else "MT comum"}\n")
        }
        if (mode == RaidMode.POTENTIAL) {
            val c = calc.cost(e.level, a.level, e.shadow)
            out.append("   hoje: ${title(e)} PC ${e.cp}\n   custo: ${c.dust} poeira, ${c.candy} doces, ${c.xl} GG, sem contar a evolução\n")
        }
        return out.toString()
    }

    private fun list(results: List<RaidResult>, mode: RaidMode, extra: (RaidResult) -> String = { "" }): String {
        val out = StringBuilder()
        results.forEachIndexed { i, r ->
            val real = r.attacker.moves != null
            if (mode == RaidMode.CURRENT && (i == 0 || real != (results[i - 1].attacker.moves != null)))
                out.append(if (real) "✅ GOLPES CONFIRMADOS\n" else "${if (i > 0) "\n" else ""}⚠ ESTIMADOS, golpes não lidos\n")
            out.append(attacker(i, r, mode)).append(extra(r))
        }
        return out.toString()
    }
    private fun empty(mode: RaidMode) = if (mode == RaidMode.CONFIRMED)
        "Nenhum Pokémon com golpes confirmados serve aqui. Use Ler golpes no cartão ou escolha a opção com golpes estimados."
        else "Nenhum atacante com dados suficientes."

    fun raid(results: List<RaidResult>, boss: Boss, weather: Weather, friendship: Double, mode: RaidMode): String {
        if (results.isEmpty()) return empty(mode)
        val team = results.take(6)
        val share = calc.damageInTime(team, boss.tier) / boss.tier.hp
        val out = StringBuilder((if (team.size < 6) "⚠ Equipe incompleta: ${team.size} de 6.\n" else "") +
            "Sozinha, esta equipe tira ${(share * 100).toInt()}% da vida do chefe no tempo. Cerca de ${kotlin.math.ceil(1 / share).toInt()} treinador(es) iguais. Estimativa, sem contar esquivas.\n")
        val guessed = if (mode == RaidMode.CURRENT) team.count { it.attacker.moves == null } else 0
        if (guessed > 0) out.append("⚠ $guessed dos ${team.size} primeiros estão com golpes estimados.\n")
        out.append("\n").append(list(results, mode) { r ->
            val steps = calc.breakpoints(r, boss, weather, friendship).drop(1)
            if (steps.isEmpty()) "" else "   ganha dano: " + steps.take(3).joinToString(", ") { "nv ${num(it.first)} (${it.second})" } + "\n"
        })
        return out.toString().trim()
    }

    fun byType(results: List<RaidResult>, mode: RaidMode) = if (results.isEmpty()) empty(mode) else
        list(results, mode).trim() + "\n\nComparação contra um alvo neutro. Contra um chefe, use Reides."

    /** Pokemon of the same family side by side, best IVs first. */
    fun compare(scan: Scan, all: List<Scan>): String {
        val family = dex.byId[scan.species]?.family ?: return "Defina a espécie primeiro."
        return all.filter { dex.byId[it.species]?.family == family }.sortedByDescending { it.ivs.total }.joinToString("\n\n") { e ->
            val s = dex.byId.getValue(e.species)
            val places = League.values().joinToString(" · ") { l ->
                calc.peak(s, e.ivs, l, e.level, e.shadow)?.let { "${l.short} ${it.second.position}º" } ?: "${l.short} —" }
            "${if (e.id == scan.id) "▶ " else ""}${title(e)}\nPC ${e.cp} · nv ${num(e.level)} · IV ${e.ivs} (${e.ivs.percent}%)\nEvoluído: $places\nGolpes: ${moves(e.moves)}"
        }
    }

    private fun csv(header: String, rows: List<List<Any>>) =
        rows.joinToString("\r\n", "\uFEFF$header\r\n", "\r\n") { r -> r.joinToString(";") { if (it is Double) num(it) else Csv.quote("$it") } }

    fun pvpCsv(all: List<Scan>) = buildString { writePvpCsv(all, this) }

    /** Group by base species so the 4096-product tables stay hot even on large collections. */
    fun writePvpCsv(all: List<Scan>, out: Appendable) {
        out.append("\uFEFFpokemon_id;pokemon;pc_atual;iv;nivel_atual;forma_final;liga;posicao_iv;percentual;nota_especie;nota_estimada;nivel_ideal;pc_ideal;poeira;doces;doces_gg;melhor_que_percentual\r\n")
        for ((id, group) in all.groupBy { it.species }) {
            val stages = dex.line(dex.byId[id] ?: continue)
            for (e in group) for (t in stages) for (l in League.values()) {
                val r = calc.rank(t, e.ivs, l, e.level) ?: continue
                val c = calc.cost(e.level, r.level, e.shadow)
                val row = listOf(e.uid, title(e), e.cp, e.ivs, e.level, t.label, l.title, r.position, r.percent,
                    t.score(l, e.shadow), if (t.borrowedScore(l, e.shadow)) "sim" else "nao", r.level,
                    r.cp, c.dust, c.candy, c.xl, r.betterThan)
                row.joinTo(out, separator = ";", postfix = "\r\n") { if (it is Double) num(it) else Csv.quote(it.toString()) }
            }
        }
    }

    /** [limit] per type; the position counts confirmed and estimated moves together. */
    fun raidCsv(all: List<Scan>, limit: Int = 20): String {
        val attackers = calc.attackers(all, RaidMode.CURRENT)
        return csv("pokemon_id;tipo;posicao;pokemon;pc;iv;nivel;agil;carregado;golpes_confirmados;dps;dano_total", dex.typeNames.flatMap { t ->
            calc.byType(attackers, t).take(limit).mapIndexed { i, r ->
                val e = r.attacker.scan!!
                listOf(e.uid, TYPES[t] ?: t, i + 1, title(e), e.cp, "${e.ivs}", e.level, r.fast.name, r.charged.name, if (e.moves != null) "sim" else "nao", r.dps, r.tdo.toInt())
            }
        })
    }
}
