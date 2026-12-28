package br.local.pogoscan

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.*

class HistoryActivity : Activity() {
    private val app by lazy { App.get(this) }
    private var scans = emptyList<Scan>()
    private var stars = emptyMap<Long, List<String>>()
    private var shown = emptyList<Scan>()
    private lateinit var search: EditText
    private lateinit var filter: Spinner
    private lateinit var order: Spinner
    private lateinit var status: TextView
    private lateinit var list: ListView

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        val page = column("Minha coleção")
        setContentView(page)
        page.button("Exportar, importar e busca") { menu() }
        search = EditText(this).apply { hint = "Buscar por nome"; isSingleLine = true }
        page.addView(search)
        filter = page.spinner(listOf("Todos", "Destaques", "Sombrosos", "Falta escolher a espécie", "Golpes não lidos")) { refresh() }
        order = page.spinner(listOf("Mais recentes", "Maior IV", "Maior PC", "Nome")) { refresh() }
        status = label("", 14, "#103D38").also { page.addView(it) }
        list = ListView(this).also { page.addView(it, LinearLayout.LayoutParams(-1, 0, 1f)) }
        list.setOnItemClickListener { _, _, i, _ -> open(shown[i]) }
        search.setOnEditorActionListener { _, _, _ -> refresh(); false }
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun afterTextChanged(s: android.text.Editable?) = refresh()
        })
    }

    override fun onResume() { super.onResume(); load() }

    private fun load() {
        status.text = "Calculando..."
        background({ app.store.all().let { it to it.associate { s -> s.id to highlights(s) } } }) { (s, h) -> scans = s; stars = h; refresh() }
    }

    private fun highlights(s: Scan) = app.advisor.highlights(app.dex.byId[s.species], s.ivs, s.level, s.shadow)
    private fun title(s: Scan) = app.report.title(s)

    private fun refresh() {
        val q = Dex.normalize(search.text.toString())
        fun wanted(s: Scan) = when (filter.selectedItemPosition) {
            1 -> !stars[s.id].isNullOrEmpty()
            2 -> s.shadow
            3 -> s.species.isEmpty()
            4 -> s.moves == null
            else -> true
        }
        shown = scans.filter { wanted(it) && (q in Dex.normalize(title(it)) || q in Dex.normalize(it.nameRead)) }
        shown = when (order.selectedItemPosition) {
            1 -> shown.sortedByDescending { it.ivs.total }
            2 -> shown.sortedByDescending { it.cp }
            3 -> shown.sortedBy(::title)
            else -> shown
        }
        status.text = "${shown.size} de ${scans.size}"
        list.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, shown.map {
            "${title(it)}\nPC ${it.cp} · IV ${it.ivs} (${it.ivs.percent}%)" + (stars[it.id]?.takeIf { h -> h.isNotEmpty() }?.joinToString(" · ", "\n★ ") ?: "")
        })
    }

    private fun open(s: Scan) {
        val actions = mutableListOf<Pair<String, () -> Unit>>()
        actions += "Ver análise completa" to { message(title(s), app.report.detail(s)) }
        app.dex.byId[s.species]?.let { species ->
            val guide = EvolutionGuide.describe(app.dex, species, s.ivs, s.shadow, s.level)
            if (guide.isNotEmpty()) actions += "Como evoluir" to { message("Como evoluir · ${species.label}", guide) }
        }
        fun chooseName(sp: Species) {
            val choices = app.nameChoices(sp, s.ivs, s.level, s.shadow)
            fun copy(choice: NameChoice) { app.copy(choice.nickname); toast("Copiado: ${choice.nickname}") }
            if (choices.size == 1) return copy(choices[0])
            AlertDialog.Builder(this).setTitle("Qual nome copiar?")
                .setItems(choices.map { it.preview }.toTypedArray()) { _, i -> copy(choices[i]) }
                .setNeutralButton("Configurar") { _, _ -> editNames(app) { chooseName(sp) } }
                .setNegativeButton("Cancelar", null).show()
        }
        app.dex.byId[s.species]?.let { sp -> actions += "Copiar nome" to { chooseName(sp) } }
        actions += "Comparar com a família" to { background({ app.report.compare(s, scans) }) { message("Comparação", it) } }
        app.dex.byId[s.species]?.let { sp -> actions += "Informar golpes" to { editMoves(s, sp) } }
        actions += "Corrigir espécie" to {
            val fits = app.dex.all.filter { !it.mega && app.dex.fit(it, s.cp, s.hp, s.ivs).isNotEmpty() }
            if (fits.isEmpty()) toast("Nenhuma espécie combina com estes números. Exclua e leia de novo.")
            else chooseSpecies("Espécies que combinam", fits) { sp ->
                val fixed = s.withSpecies(sp, app.dex.fit(sp, s.cp, s.hp, s.ivs).first())
                fun applyFix() { app.store.update(fixed); load() }
                if (s.moves != null && fixed.moves == null) {
                    AlertDialog.Builder(this).setTitle("Corrigir para ${sp.label}?")
                        .setMessage("Os golpes incompatíveis serão removidos.")
                        .setPositiveButton("Corrigir") { _, _ -> applyFix() }
                        .setNegativeButton("Cancelar", null).show()
                } else applyFix()
            }
        }
        actions += (if (s.shadow) "Desmarcar sombroso" else "Marcar como sombroso") to { app.store.update(s.copy(shadow = !s.shadow)); load() }
        actions += "Excluir da coleção do app" to {
            AlertDialog.Builder(this).setMessage("Excluir ${title(s)} da lista? O Pokémon no jogo não muda.")
                .setPositiveButton("Excluir") { _, _ -> app.store.delete(s.id); load() }.setNegativeButton("Cancelar", null).show()
        }
        AlertDialog.Builder(this).setTitle(title(s)).setItems(actions.map { it.first }.toTypedArray()) { _, i -> actions[i].second() }.show()
    }

    private fun editMoves(s: Scan, sp: Species) {
        fun names(ids: List<String>) = ids.map { app.dex.moves[it]?.name ?: it }.toTypedArray()
        val charged = sp.allCharged
        AlertDialog.Builder(this).setTitle("Golpe ágil").setItems(names(sp.fast)) { _, f ->
            val on = BooleanArray(charged.size) { charged[it] in (s.moves?.charged ?: emptyList()) }
            AlertDialog.Builder(this).setTitle("Golpes carregados (1 ou 2)")
                .setMultiChoiceItems(names(charged), on) { _, i, checked -> on[i] = checked }
                .setPositiveButton("Salvar") { _, _ ->
                    val chosen = charged.filterIndexed { i, _ -> on[i] }
                    if (chosen.size !in 1..2) toast("Escolha 1 ou 2 golpes carregados.")
                    else { app.store.update(s.copy(moves = Moves(sp.fast[f], chosen))); load() }
                }.setNegativeButton("Cancelar", null).show()
        }.show()
    }

    private fun create(name: String, request: Int) = startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT)
        .addCategory(Intent.CATEGORY_OPENABLE).setType("text/csv").putExtra(Intent.EXTRA_TITLE, name), request)

    private fun menu() {
        AlertDialog.Builder(this).setItems(arrayOf("Exportar coleção (também é o backup)", "Exportar PvP por liga",
            "Exportar 20 melhores por tipo", "Exportar todos os atacantes por tipo", "Importar coleção")) { _, i ->
            when (i) {
                0 -> create("colecao.csv", 1)
                1 -> create("pvp.csv", 3)
                2 -> create("reides.csv", 4)
                3 -> create("reides-todos.csv", 5)
                4 -> startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 2)
            }
        }.show()
    }

    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        super.onActivityResult(request, result, data)
        val uri: Uri = data?.data?.takeIf { result == RESULT_OK } ?: return
        if (request in listOf(1, 3, 4, 5)) background({
            val all = app.store.all()
            val text = when (request) {
                1 -> Csv.write(all, app.dex, ::highlights)
                3 -> app.report.pvpCsv(all)
                4 -> app.report.raidCsv(all)
                else -> app.report.raidCsv(all, Int.MAX_VALUE)
            }
            (contentResolver.openOutputStream(uri, "wt") ?: error("arquivo indisponível")).use { it.write(text.toByteArray()) }
            all.size
        }) { toast("$it Pokémon exportados.") }
        if (request == 2) background({
            val text = (contentResolver.openInputStream(uri) ?: error("arquivo indisponível")).use { it.readBytes().toString(Charsets.UTF_8) }
            val (rows, bad) = Csv.read(text, app.dex)
            app.store.import(rows) to bad
        }) { (added, bad) -> toast("$added adicionados" + if (bad > 0) ", $bad linhas inválidas ignoradas." else "."); load() }
    }
}
