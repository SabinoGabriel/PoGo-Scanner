package br.local.pogoscan

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.*

fun Context.dp(value: Int) = (value * resources.displayMetrics.density).toInt()
fun Context.block(color: String, radius: Int) = GradientDrawable().apply {
    setColor(pocketColor(color))
    cornerRadius = dp(radius).toFloat()
}
fun Context.label(str: String, size: Int, color: String, bold: Boolean = false) = TextView(this).apply {
    text = str
    textSize = size.toFloat()
    setTextColor(pocketColor(color))
    if (bold) setTypeface(Typeface.DEFAULT_BOLD)
    setLineSpacing(dp(3).toFloat(), 1f)
}
fun Context.toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

fun EditText.onChange(run: () -> Unit) = addTextChangedListener(object : android.text.TextWatcher {
    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
    override fun afterTextChanged(s: android.text.Editable?) = run()
})

/** Both kinds of name, the PvP minimum and the league letters, with a live preview. */
fun Activity.editNames(app: App, onClose: () -> Unit = {}) {
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), 0, dp(20), 0) }
    fun title(s: String) = box.addView(label(s, 16, "#103D38", true).apply { setPadding(0, dp(14), 0, 0) })
    fun note(s: String) = box.addView(label(s, 13, "#103D38"))
    fun preview() = label("", 16, "#0E5A4C", true).also {
        it.background = block("#E3EFEA", 12)
        it.setPadding(dp(12),dp(10),dp(12),dp(10))
        it.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        box.addView(it, LinearLayout.LayoutParams(-1,-2))
    }
    fun field(models: List<Pair<String, String>>, value: String): EditText {
        val field = EditText(this).apply { setText(value); isSingleLine = true }
        var picker: Spinner? = null
        picker = box.spinner(listOf("Escolher um modelo pronto") + models.map { it.first }) {
            val i = picker?.selectedItemPosition ?: 0
            if (i > 0) field.setText(models[i - 1].second)
        }
        box.addView(field)
        val blocks = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        val toggle = box.button("Montar por blocos") {}
        toggle.setOnClickListener {
            val open = blocks.visibility != View.VISIBLE
            blocks.visibility = if (open) View.VISIBLE else View.GONE
            toggle.text = if (open) "Recolher blocos" else "Montar por blocos"
        }
        box.addView(blocks)
        val buttons = mutableMapOf<String, Button>()
        for (pair in NameBlocks.labels.entries.chunked(2)) {
            val row = LinearLayout(this)
            blocks.addView(row)
            for ((code, _) in pair) {
                val chip = Button(this).apply {
                    isAllCaps = false
                    textSize = 14f
                    minHeight = dp(44)
                    setOnClickListener {
                        field.setText(NameBlocks.toggle(field.text.toString(), code))
                        field.setSelection(field.length())
                    }
                }
                buttons[code] = chip
                row.addView(chip, LinearLayout.LayoutParams(0,-2,1f).apply { setMargins(dp(2),dp(2),dp(2),dp(2)) })
            }
        }
        fun updateBlocks() {
            val template = Advisor.tidy(field.text.toString())
            for ((code, chip) in buttons) {
                val active = "{$code}" in template
                val caption = NameBlocks.labels.getValue(code)
                chip.text = (if (active) "− " else "+ ") + caption
                chip.contentDescription = (if (active) "Remover " else "Adicionar ") + caption
                chip.background = block(if (active) "#0E5A4C" else "#E3EFEA",12)
                chip.setTextColor(pocketColor(if (active) "#FFFFFF" else "#0E5A4C"))
                chip.isSelected = active
            }
        }
        field.onChange(::updateBlocks)
        updateBlocks()
        return field
    }

    title("Nome normal")
    note("Toque nos blocos na ordem desejada. Toque de novo para remover. Você também pode editar o texto e os separadores.")
    val normal = field(listOf("Nome e IV pequeno" to "{nome}{iv^}", "Nome e IV" to "{nome}{iv}", "Forma e IV pequeno" to "{nome}{forma}{iv^}",
        "Ataque, defesa e PS" to "{nome}{adp}", "Sombroso, forma e IV" to "{nome}{s}{forma}{iv^}"), app.template)
    val normalPreview = preview()
    normal.contentDescription = "Modelo de nome normal"

    title("Nome de PvP")
    note("Usa o nome da evolução em que o IV é bom.")
    val pvp = field(listOf("Nome, IV pequeno, liga e PvP" to PvpNames.DEFAULT, "Ataque, defesa, PS, liga, PvP e nome" to "{adp}{liga}{pvp}{nome}",
        "Nome, liga e PvP" to "{nome}{liga}{pvp}",
        "Nome, liga e PvP pequeno" to "{nome}{liga}{pvp^}", "Nome, liga e posição" to "{nome}{liga}{pos}"), app.pvpTemplate)
    pvp.contentDescription = "Modelo de nome de PvP"
    val circled = Switch(this).apply { text = "Liga em círculo: Ⓖ Ⓤ Ⓜ"; minHeight = dp(48); textSize = 15f; isChecked = app.circledLeague }
    box.addView(circled)
    val pvpPreview = preview()

    title("Mínimo de PvP")
    note("A espécie também precisa atingir a nota mínima de Regras de destaque. Se nenhuma opção passar nos dois filtros, o app copia o nome normal.")
    val limit = label("", 14, "#103D38").also { box.addView(it) }
    val slider = SeekBar(this).apply { max = 100; progress = app.nameMinimum; contentDescription = "Mínimo de PvP" }
    box.addView(slider, LinearLayout.LayoutParams(-1, dp(44)))
    note("Códigos: {nome} · {iv} ou {iv^} · {adp} · {nv} nível · {forma} · {s} sombroso.\nPvP: {liga} · {pvp} ou {pvp^} melhor que X% · " +
        "{pos} posição. No nome normal, estes usam a evolução e a liga em que o IV é melhor.\n\nComece com {nome}, para o app reconhecer o Pokémon depois. Teste os símbolos em um Pokémon antes de usar em todos.")

    fun refresh() {
        val sample = app.dex.byId.getValue("charmander")
        val iv = Ivs(0, 13, 15)
        val name = PvpNames.normal(app.calc, sample, iv, 10.0, false, circled.isChecked, normal.text.toString(), slider.progress).nickname
        normalPreview.text = "Charmander 0/13/15: $name  (${name.length}/${Advisor.NAME_LIMIT})"
        val best = PvpNames.choices(app.calc, sample, iv, 10.0, false, slider.progress, circled.isChecked, pvp.text.toString())
            .firstOrNull { "Charizard · ${League.ULTRA.title}" in it.description }?.nickname
        pvpPreview.text = if (best == null) "Charizard na Ultraliga fica fora dos filtros atuais."
            else "Mesmo Charmander na Ultraliga: $best  (${best.length}/${Advisor.NAME_LIMIT})"
        limit.text = minimumText(slider.progress)
    }
    normal.onChange(::refresh)
    pvp.onChange(::refresh)
    circled.setOnCheckedChangeListener { _, _ -> refresh() }
    slider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) = refresh()
        override fun onStartTrackingTouch(bar: SeekBar) = Unit
        override fun onStopTrackingTouch(bar: SeekBar) = Unit
    })
    refresh()
    AlertDialog.Builder(this).setTitle("Nomes para copiar").setView(ScrollView(this).apply { addView(box) })
        .setPositiveButton("Salvar") { _, _ ->
            app.template = normal.text.toString().trim().ifEmpty { "{nome}{iv^}" }
            app.pvpTemplate = pvp.text.toString().trim().ifEmpty { PvpNames.DEFAULT }
            app.circledLeague = circled.isChecked
            app.nameMinimum = slider.progress
            onClose()
        }.setNegativeButton("Cancelar", null).show()
}
fun minimumText(minimum: Int) = "Melhor que $minimum% das combinações (até a ${PvpNames.lastPosition(minimum)}ª posição de 4096)"

/** Column inside the visible area, with the title of the screen. */
fun Activity.column(title: String): LinearLayout {
    val column = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(pocketColor("#F1F5F3"))
        setPadding(dp(16), dp(12), dp(16), dp(6))
    }
    val top = LinearLayout(this).apply { gravity = android.view.Gravity.CENTER_VERTICAL }
    top.addView(label(title, 24, "#10231F", true).apply { isAccessibilityHeading = true },
        LinearLayout.LayoutParams(0,-2,1f))
    if (this is MainActivity) top.addView(ImageButton(this).apply {
        contentDescription = "Ajustes"
        setImageResource(R.drawable.nav_settings)
        setColorFilter(pocketColor("#0E5A4C"))
        background = block("#E3EFEA",14)
        setOnClickListener { open(SettingsActivity::class.java) }
    }, LinearLayout.LayoutParams(dp(46), dp(46)))
    column.addView(top, LinearLayout.LayoutParams(-1,-2).apply { bottomMargin = dp(12) })
    return column
}
fun ViewGroup.button(str: String, click: () -> Unit) = Button(context).apply {
    text = str
    isAllCaps = false
    textSize = 16f
    setTextColor(context.pocketColor("#FFFFFF"))
    background = context.block("#0E5A4C", 12)
    minHeight = context.dp(48)
    setOnClickListener { click() }
    this@button.addView(this, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = context.dp(8) })
}
fun ViewGroup.spinner(options: List<String>, changed: () -> Unit = {}) = Spinner(context).apply {
    adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, options)
    onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
        override fun onItemSelected(p: AdapterView<*>?, v: View?, i: Int, id: Long) = changed()
        override fun onNothingSelected(p: AdapterView<*>?) = Unit
    }
    this@spinner.addView(this, LinearLayout.LayoutParams(-1, context.dp(48)))
}
fun Activity.message(title: String, text: String) {
    AlertDialog.Builder(this).setTitle(title).setMessage(text).setPositiveButton("Fechar", null).show()
        .findViewById<TextView>(android.R.id.message)?.setTextIsSelectable(true)
}
/** Runs slow work away from the screen and returns the result to it. */
fun <T> Activity.background(work: () -> T, done: (T) -> Unit) {
    Thread {
        val result = runCatching(work)
        runOnUiThread { if (!isDestroyed) result.fold(done) { toast("Erro: ${it.message}") } }
    }.start()
}
/** Search box that lists the matching species. */
fun Activity.chooseSpecies(title: String, options: List<Species>, chosen: (Species) -> Unit) {
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), 0, dp(18), 0) }
    val field = EditText(this).apply { hint = "Buscar"; isSingleLine = true }
    val list = ListView(this)
    box.addView(field)
    box.addView(list, LinearLayout.LayoutParams(-1, dp(340)))
    val dialog = AlertDialog.Builder(this).setTitle(title).setView(box).setNegativeButton("Cancelar", null).show()
    var shown = options
    fun refresh() {
        val q = Dex.normalize(field.text.toString())
        shown = options.filter { dexMatches(it, q) }
        list.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, shown.map { it.label })
    }
    field.addTextChangedListener(object : android.text.TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
        override fun afterTextChanged(s: android.text.Editable?) = refresh()
    })
    list.setOnItemClickListener { _, _, i, _ -> dialog.dismiss(); chosen(shown[i]) }
    refresh()
}
