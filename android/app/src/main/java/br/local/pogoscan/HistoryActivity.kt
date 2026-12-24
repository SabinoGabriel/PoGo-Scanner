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
    private var advice = emptyMap<Long, Advice>()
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
        filter = page.spinner(listOf("Todos", "Guardar", "Candidatos a transferir", "Conferir")) { refresh() }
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
        background({ app.store.all().let { it to app.advisor.adviseAll(it) } }) { (s, a) -> scans = s; advice = a; refresh() }
    }

    private fun title(s: Scan) = (app.dex.byId[s.species]?.label ?: "? ${s.nameRead}") + if (s.shadow) " · sombroso" else ""

    private fun refresh() {
        val q = Dex.normalize(search.text.toString())
        val wanted = listOf(null, Verdict.KEEP, Verdict.TRANSFER, Verdict.REVIEW)[filter.selectedItemPosition]
        shown = scans.filter { (wanted == null || advice[it.id]?.verdict == wanted) && (q in Dex.normalize(title(it)) || q in Dex.normalize(it.nameRead)) }
        shown = when (order.selectedItemPosition) {
            1 -> shown.sortedByDescending { it.ivs.total }
            2 -> shown.sortedByDescending { it.cp }
            3 -> shown.sortedBy(::title)
            else -> shown
        }
        status.text = "${shown.size} de ${scans.size}"
        list.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, shown.map {
            "${title(it)}\nPC ${it.cp} · IV ${it.ivs} (${it.ivs.percent}%) · ${advice[it.id]?.verdict?.title ?: ""}"
        })
    }

    private fun open(s: Scan) {
        val actions = mutableListOf<Pair<String, () -> Unit>>()
        actions += "Ver análise completa" to { message(title(s), app.report.detail(s, advice[s.id])) }
        app.dex.byId[s.species]?.let { sp -> actions += "Copiar nome" to { app.nickname(sp, s.ivs, s.level).let { app.copy(it); toast("Copiado: $it") } } }
        actions += "Corrigir espécie" to {
            val fits = app.dex.all.filter { !it.mega && app.dex.fit(it, s.cp, s.hp, s.ivs).isNotEmpty() }
            if (fits.isEmpty()) toast("Nenhuma espécie combina com estes números. Exclua e leia de novo.")
            else chooseSpecies("Espécies que combinam", fits) { sp ->
                app.store.update(s.copy(species = sp.id, level = app.dex.fit(sp, s.cp, s.hp, s.ivs).first())); load()
            }
        }
        actions += (if (s.shadow) "Desmarcar sombroso" else "Marcar como sombroso") to { app.store.update(s.copy(shadow = !s.shadow)); load() }
        actions += "Excluir da coleção do app" to {
            AlertDialog.Builder(this).setMessage("Excluir ${title(s)} da lista? O Pokémon no jogo não muda.")
                .setPositiveButton("Excluir") { _, _ -> app.store.delete(s.id); load() }.setNegativeButton("Cancelar", null).show()
        }
        AlertDialog.Builder(this).setTitle(title(s)).setItems(actions.map { it.first }.toTypedArray()) { _, i -> actions[i].second() }.show()
    }

    private fun menu() {
        AlertDialog.Builder(this).setItems(arrayOf("Exportar CSV (também é o backup)", "Importar CSV", "Busca do jogo: candidatos a transferir")) { _, i ->
            when (i) {
                0 -> startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("text/csv").putExtra(Intent.EXTRA_TITLE, "iv-de-bolso.csv"), 1)
                1 -> startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 2)
                2 -> searches()
            }
        }.show()
    }

    private fun searches() {
        val (transfer, others) = scans.partition { advice[it.id]?.verdict == Verdict.TRANSFER }
        val found = app.advisor.searches(transfer, others)
        if (found.isEmpty()) return toast("Nenhum candidato a transferir.")
        AlertDialog.Builder(this).setTitle("Toque para copiar")
            .setItems(found.mapIndexed { i, s -> "Busca ${i + 1}: no máximo ${s.count} Pokémon" }.toTypedArray()) { _, i ->
                app.copy(found[i].text)
                message("Copiado", "Cole na busca do jogo. Devem aparecer no máximo ${found[i].count} Pokémon. Se aparecerem mais, não transfira.\n\n" +
                    "Confira um por um: o app não reconhece brilhantes, trajes nem golpes especiais, e a transferência não tem volta.\n\n${found[i].text}")
            }.show()
    }

    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        super.onActivityResult(request, result, data)
        val uri: Uri = data?.data?.takeIf { result == RESULT_OK } ?: return
        if (request == 1) background({
            val all = app.store.all()
            val text = Csv.write(all, app.dex, app.advisor.adviseAll(all))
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
