package br.local.pogoscan

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.text.InputType
import android.widget.*
import java.util.Locale

private const val ink = "#10231F"
private const val green = "#0E5A4C"
private val br = Locale("pt", "BR")
private fun Int.pretty() = String.format(br, "%,d", this)
private fun String?.displayDate() = this?.split("-")?.reversed()?.joinToString("/").orEmpty()

private fun Activity.panel() = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(16), dp(12), dp(16), dp(12))
    setBackgroundColor(pocketColor("#F1F5F3"))
}

private fun LinearLayout.info(value: String, big: Boolean = false) =
    context.label(value, if (big) 18 else 15, if (big) green else ink, big).also {
        it.setPadding(context.dp(12), context.dp(10), context.dp(12), context.dp(10))
        it.background = context.block(if (big) "#E3EFEA" else "#FFFFFF", 16)
        addView(it, LinearLayout.LayoutParams(-1,-2).apply { bottomMargin = context.dp(8) })
    }

private fun Activity.sheet(title: String, body: LinearLayout) = AlertDialog.Builder(this)
    .setTitle(title).setView(ScrollView(this).apply { addView(body) }).setNegativeButton("Voltar", null).create()

fun Activity.recordPanel(app: App, scan: Scan, highlights: List<String>, actions: List<Pair<String, () -> Unit>>) {
    val body = panel()
    val dialog = sheet(app.report.title(scan), body)
    with(scan) {
        body.info("IV ${ivs.percent}%   ·   PC $cp   ·   PS $hp\nNível ${Report.num(level)}" +
            if (shadow) "   ·   Sombroso" else "", true)
        body.info("Ataque ${ivs.atk}   ·   Defesa ${ivs.def}   ·   PS ${ivs.sta}\n" +
            "Captura  ${caught.displayDate().ifEmpty { "sem data" }}\nGolpes  ${app.report.moves(moves)}")
    }
    if (highlights.isNotEmpty()) body.info(highlights.joinToString("\n"), true)
    if (scan.species in app.dex.byId) {
        body.button("PvP por fase") { leaguePanel(app, scan) }
        body.button("Fortalecer e evoluir") { powerPanel(app, scan) }
    }
    for ((title, action) in actions) body.button(title) { dialog.dismiss(); action() }.apply {
        if (title.startsWith("Excluir")) {
            background = block("#FCEFD2", 12)
            setTextColor(pocketColor("#5F4410"))
        }
    }
    dialog.show()
}

private fun Activity.leaguePanel(app: App, scan: Scan) {
    val planner = Planner(app.calc, scan)
    val body = panel()
    val dialog = sheet("PvP por fase", body)
    body.info("Grande e Ultra · nota mínima ${app.calc.minScore}\nA porcentagem compara seus IVs às 4.096 combinações.")
    background({ planner.meta() }) { choices ->
        if (isFinishing || isDestroyed || !dialog.isShowing) return@background
        if (choices.isEmpty()) body.info("Sem destaque no PvP", true)
        for ((stage, league, rank) in choices) {
            val sp = stage.species
            val approx = if (sp.borrowedScore(league, scan.shadow)) " (estimada)" else ""
            body.info("${sp.label} · ${league.title}\n${rank.betterThan}%   ·   ${rank.position}º de 4.096", true)
            body.info("Nota ${Report.num(sp.score(league, scan.shadow))}$approx\nPC ${rank.cp}   ·   Nível ${Report.num(rank.level)}")
            body.button("Calcular custo") { powerPanel(app, scan, sp.id, rank.level) }
        }
        val other = planner.stages.filter { stage -> choices.none { it.stage == stage } }
        if (other.isNotEmpty()) body.info("Fora do meta ou acima do limite de PC\n" + other.joinToString { it.species.label })
    }
    dialog.show()
}

private fun Activity.powerPanel(app: App, scan: Scan, id: String = scan.species, initial: Double = scan.level) {
    if (scan.level !in 1.0..50.0) return toast("Confira o nível deste Pokémon antes de simular.")
    val planner = Planner(app.calc, scan)
    val body = panel()
    body.info("${app.report.title(scan)} · PC ${scan.cp} · nível ${Report.num(scan.level)}\nSimulação sem alterar sua coleção.")
    lateinit var picker: Spinner
    val steps = SeekBar(this).apply {
        max = ((50 - scan.level) * 2).toInt()
        progress = ((initial - scan.level) * 2).toInt()
        contentDescription = "Nível de destino"
    }
    val levelLabel = label("",18, green, true)
    val result = label("",16, ink)
    val stage = { planner.stages[picker.selectedItemPosition.coerceAtLeast(0)] }
    fun draw() {
        val target = stage()
        val level = scan.level + steps.progress / 2.0
        val p = planner.project(target, level)
        levelLabel.text = "Nível ${Report.num(level)}   ·   ${p.steps} melhorias"
        result.text = buildString {
            append("PC ${p.cp}   ·   PS ${p.hp}\n\nPoeira estelar   ${p.power.dust.pretty()}\n")
            append("Doces   ${p.candy?.pretty() ?: "a confirmar"}\nDoces GG   ${p.power.xl}\n")
            append("\nFortalecer   ${p.power.candy} doces\nEvoluir   ${target.candy?.toString() ?: "a confirmar"} doces")
            if (target.tradeSaving > 0 && p.candy != null)
                append("\nCom a troca elegível, o total cai para ${p.candy - target.tradeSaving} doces.")
            if (target.species.id != scan.species) append("\n\nConfira as condições especiais em Como evoluir.")
        }
    }
    picker = body.spinner(planner.stages.map { it.species.label }) { draw() }
    picker.setSelection(planner.stages.indexOfFirst { it.species.id == id }.coerceAtLeast(0))
    body.addView(levelLabel)
    steps.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(bar: SeekBar, value: Int, user: Boolean) = draw()
        override fun onStartTrackingTouch(bar: SeekBar) = Unit
        override fun onStopTrackingTouch(bar: SeekBar) = Unit
    })
    body.addView(steps, LinearLayout.LayoutParams(-1,dp(48)))
    fun controls(items: List<Pair<String, () -> Unit>>) {
        val row = LinearLayout(this)
        body.addView(row)
        items.forEach { (text, action) ->
            row.button(text, action).apply {
                textSize = 14f
                layoutParams = LinearLayout.LayoutParams(0, dp(50), 1f).apply { setMargins(dp(2),0,dp(2),dp(6)) }
            }
        }
    }
    fun cap(pc: Int) {
        val level = planner.limit(stage(), pc) ?: return toast("Essa fase já ultrapassa $pc PC no nível atual.")
        steps.progress = ((level - scan.level) * 2).toInt()
    }
    controls(listOf("− 0,5" to { steps.progress = steps.progress - 1 }, "+ 0,5" to { steps.progress = steps.progress + 1 }))
    controls(listOf("1.500" to { cap(1500) }, "2.500" to { cap(2500) }, "Nível 50" to { steps.progress = steps.max }))
    body.info("Os atalhos de PC usam o maior nível que ainda cabe na liga.")
    result.setPadding(dp(14),dp(14),dp(14),dp(14))
    result.background = block("#FFFFFF",16)
    body.addView(result)
    draw()
    sheet("Fortalecer e evoluir", body).show()
}

fun Activity.correctPanel(app: App, scan: Scan, save: (Scan) -> Unit) {
    val body = panel()
    var target = app.dex.byId[scan.species]
    val select = body.button(target?.label ?: "Escolher espécie") {}
    val forms = body.button("Trocar forma") {}
    fun input(parent: LinearLayout, name: String, value: String, numeric: Boolean = true): EditText {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        parent.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        col.addView(label(name,14,ink,true))
        return EditText(this).apply {
            if (numeric) inputType = InputType.TYPE_CLASS_NUMBER
            isSingleLine = true
            contentDescription = name
            setText(value)
            col.addView(this)
        }
    }
    fun row() = LinearLayout(this).also { body.addView(it) }
    val numbers = row()
    val pc = input(numbers,"PC",scan.cp.toString())
    val ps = input(numbers,"PS",scan.hp.toString())
    val bars = row()
    val a = input(bars,"Ataque",scan.ivs.atk.toString())
    val d = input(bars,"Defesa",scan.ivs.def.toString())
    val h = input(bars,"PS (IV)",scan.ivs.sta.toString())
    val date = input(row(),"Captura (DD/MM/AAAA)",scan.caught.displayDate(),false)
    val shadow = CheckBox(this).apply { text = "Sombroso"; isChecked = scan.shadow; minHeight = dp(48) }
    body.addView(shadow)
    val note = body.info("")
    val dialog = sheet("Corrigir dados", body)
    val confirm = body.button("Salvar correção") {}
    fun EditText.number() = text.toString().toIntOrNull() ?: throw IllegalArgumentException("Preencha PC, PS e os três IVs.")
    fun validate(): Scan? {
        forms.isEnabled = target != null && app.dex.all.count { !it.mega && it.dex == target?.dex } > 1
        return try {
            val sp = target ?: throw IllegalArgumentException("Escolha a espécie.")
            val fixed = scan.corrected(app.dex, sp, pc.number(), ps.number(), Ivs(a.number(),d.number(),h.number()),
                date.text.toString(), shadow.isChecked)
            note.text = "Os números combinam com ${sp.label} no nível ${Report.num(fixed.level)}."
            confirm.isEnabled = true
            fixed
        } catch (e: IllegalArgumentException) {
            note.text = e.message
            confirm.isEnabled = false
            null
        }
    }
    fun choose(sp: Species) { target = sp; select.text = sp.label; validate() }
    select.setOnClickListener { chooseSpecies("Espécie", app.dex.all.filterNot { it.mega }, ::choose) }
    forms.setOnClickListener { chooseSpecies("Forma", app.dex.all.filter { !it.mega && it.dex == target?.dex }, ::choose) }
    listOf(pc,ps,a,d,h,date).forEach { it.onChange { validate() } }
    confirm.setOnClickListener {
        val fixed = validate() ?: return@setOnClickListener
        fun apply() { save(fixed); dialog.dismiss() }
        if (scan.moves != null && fixed.moves == null) AlertDialog.Builder(this)
            .setMessage("A correção vai remover os golpes incompatíveis. Continuar?")
            .setPositiveButton("Corrigir") { _, _ -> apply() }.setNegativeButton("Cancelar", null).show()
        else apply()
    }
    validate()
    dialog.show()
}
