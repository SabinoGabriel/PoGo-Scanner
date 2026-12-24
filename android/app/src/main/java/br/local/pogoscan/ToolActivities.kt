package br.local.pogoscan

import android.app.Activity
import android.os.Bundle
import android.widget.*

private fun Activity.result(page: LinearLayout): TextView {
    val text = label("", 15, "#103D38").apply { setTextIsSelectable(true) }
    page.addView(ScrollView(this).apply { addView(text) }, LinearLayout.LayoutParams(-1, 0, 1f))
    return text
}

class DexActivity : Activity() {
    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        val app = App.get(this)
        val page = column("Pokédex")
        setContentView(page)
        lateinit var text: TextView
        lateinit var pick: Button
        fun show(s: Species) { pick.text = s.label; text.text = app.report.species(s) }
        pick = page.button("Escolher Pokémon") { chooseSpecies("Pokémon", app.dex.all, ::show) }
        text = result(page)
        chooseSpecies("Pokémon", app.dex.all, ::show)
    }
}

class RaidActivity : Activity() {
    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        val app = App.get(this)
        val page = column("Reides")
        setContentView(page)
        var boss: Species? = null
        lateinit var pick: Button
        pick = page.button("Escolher chefe") { chooseSpecies("Chefe", app.dex.all) { boss = it; pick.text = "Chefe: ${it.label}" } }
        val tier = page.spinner(Tier.values().map { it.title }).apply { setSelection(Tier.FIVE.ordinal) }
        val weather = page.spinner(Weather.values().map { it.title })
        val friends = page.spinner(listOf("Sem amizade", "Bom amigo", "Grande amigo", "Ultra-amigo", "Melhor amigo"))
        val modes = page.spinner(RaidMode.values().map { it.title })
        var team = emptyList<Scan>()
        lateinit var text: TextView
        page.button("Calcular") {
            val target = boss ?: return@button toast("Escolha o chefe.")
            val b = Boss(target, Tier.values()[tier.selectedItemPosition])
            val w = Weather.values()[weather.selectedItemPosition]
            val f = listOf(1.0, 1.03, 1.05, 1.07, 1.1)[friends.selectedItemPosition]
            val mode = RaidMode.values()[modes.selectedItemPosition]
            text.text = "Calculando..."
            background({
                val best = app.calc.shown(app.calc.counters(app.calc.attackers(app.store.all(), mode), b, w, f), mode)
                best to app.report.raid(best, b, w, f, mode)
            }) { (best, report) -> team = best.take(6).mapNotNull { it.attacker.scan }; text.text = report }
        }
        page.button("Copiar busca dos 6 primeiros") { copySearch(app, team) }
        text = result(page)
    }
}

private fun Activity.copySearch(app: App, team: List<Scan>) {
    if (team.isEmpty()) return toast("Calcule primeiro uma equipe da sua coleção.")
    app.copy(Advisor.teamSearch(team, app.dex))
    toast("Copiado. Cole na busca do jogo e confira: pode aparecer algum a mais.")
}

class TypeActivity : Activity() {
    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        val app = App.get(this)
        val page = column("Atacantes por tipo")
        setContentView(page)
        val types = page.spinner(app.dex.typeNames.map { Report.TYPES[it] ?: it })
        val modes = page.spinner(RaidMode.values().map { it.title })
        var team = emptyList<Scan>()
        lateinit var text: TextView
        page.button("Calcular") {
            val type = app.dex.typeNames[types.selectedItemPosition]
            val mode = RaidMode.values()[modes.selectedItemPosition]
            text.text = "Calculando..."
            background({ app.calc.shown(app.calc.byType(app.calc.attackers(app.store.all(), mode), type), mode) }) { best ->
                team = best.take(6).mapNotNull { it.attacker.scan }
                text.text = app.report.byType(best, mode)
            }
        }
        page.button("Copiar busca dos 6 primeiros") { copySearch(app, team) }
        text = result(page)
    }
}

class TeamActivity : Activity() {
    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        val app = App.get(this)
        val page = column("Montar time PvP")
        setContentView(page)
        val leagues = page.spinner(League.values().map { it.title })
        val evolve = Switch(this).apply { text = "Considerar evoluções"; textSize = 16f; isChecked = true }
        page.addView(evolve)
        var trio = emptyList<Scan>()
        lateinit var text: TextView
        page.button("Montar com a minha coleção") {
            val league = League.values()[leagues.selectedItemPosition]
            val all = evolve.isChecked
            text.text = "Calculando..."
            background({ app.calc.team(app.store.all(), league, all) }) { team ->
                trio = team.map { it.first }
                text.text = if (team.isEmpty()) "Faltam Pokémon na coleção que sirvam para esta liga."
                else team.joinToString("\n\n") { (e, s) ->
                    val r = app.calc.rank(s, e.ivs, league, e.level)!!
                    val c = app.calc.cost(e.level, r.level, e.shadow)
                    val from = if (s.id != e.species) "evoluir ${app.dex.byId[e.species]?.label}, " else ""
                    val wanted = s.sets[league.ordinal]
                    "${s.label} · nota ${app.report.score(s, league, e.shadow)}\n$from" + "hoje PC ${e.cp}, IV ${e.ivs} (${r.position}º)\n" +
                        "meta: PC ${r.cp} no nível ${Report.num(r.level)}, ${c.dust} poeira, ${c.candy} doces, ${c.xl} GG\n" +
                        "golpes recomendados: " + wanted.joinToString(", ") { (app.dex.moves[it]?.name ?: it) + if (it in s.elite) "*" else "" } +
                        "\ngolpes atuais: ${app.report.moves(e.moves)}"
                } + "\n\n* golpe de MT de elite ou evento. Escolha pela pontuação do PvPoke e por poucas fraquezas em comum. Não simula batalhas."
            }
        }
        page.button("Copiar busca do time") { copySearch(app, trio) }
        text = result(page)
    }
}
