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
        val mine = Switch(this).apply { text = "Só os da minha coleção"; textSize = 16f; isChecked = app.store.count() > 0 }
        page.addView(mine)
        lateinit var text: TextView
        page.button("Calcular") {
            val target = boss ?: return@button toast("Escolha o chefe.")
            val b = Boss(target, Tier.values()[tier.selectedItemPosition])
            val w = Weather.values()[weather.selectedItemPosition]
            val f = listOf(1.0, 1.03, 1.05, 1.07, 1.1)[friends.selectedItemPosition]
            val own = mine.isChecked
            text.text = "Calculando..."
            background({
                val attackers = if (own) app.store.all().mapNotNull { e -> app.dex.byId[e.species]?.let { Attacker(it, e.ivs, e.level, e.shadow) } }
                else app.dex.all.filter { it.released && !it.mega }.map { Attacker(it, Ivs(15, 15, 15), 40.0) }
                val best = attackers.mapNotNull { app.calc.raid(it, b, w, f) }.sortedByDescending { it.rating }.take(if (own) 12 else 20)
                app.report.raid(best, b, w, f)
            }) { text.text = it + if (own) "\n\nO app não lê os golpes: considera os melhores que cada um pode ter." else "\n\nTodos no nível 40 com IV perfeito." }
        }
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
        lateinit var text: TextView
        page.button("Montar com a minha coleção") {
            val league = League.values()[leagues.selectedItemPosition]
            text.text = "Calculando..."
            background({ app.calc.team(app.store.all(), league) }) { team ->
                text.text = if (team.isEmpty()) "Faltam Pokémon na coleção que sirvam para esta liga."
                else team.joinToString("\n\n") { (e, s) ->
                    val r = app.calc.rank(s, e.ivs, league, e.level)!!
                    val c = app.calc.cost(e.level, r.level, e.shadow)
                    val from = if (s.id != e.species) "evoluir ${app.dex.byId[e.species]?.label}, " else ""
                    "${s.label}\n$from" + "hoje PC ${e.cp}, IV ${e.ivs} (nº ${r.position})\nmeta: PC ${r.cp} no nível ${Report.num(r.level)}, " +
                        "${c.dust} poeira, ${c.candy} doces, ${c.xl} GG\ngolpes: " +
                        s.sets[league.ordinal].joinToString(", ") { app.dex.moves[it]?.name ?: it }
                } + "\n\nEscolha pela pontuação do PvPoke e por poucas fraquezas em comum. Não simula batalhas."
            }
        }
        text = result(page)
    }
}
