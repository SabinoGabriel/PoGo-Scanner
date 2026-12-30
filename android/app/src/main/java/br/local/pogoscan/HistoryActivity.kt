package br.local.pogoscan

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.*

class HistoryActivity : PocketActivity() {
    private enum class ViewMode(val label: String) {
        ALL("Todos"), STARS("Destaques"), SHADOW("Sombrosos"), MISSING("Sem espécie"), MOVES("Sem golpes"),
        DUPLICATE("Possíveis duplicatas"), PIN("Protegidos"), BEST("Maior IV por família"),
        PERFECT("IV 100%"), HIGH("IV 90% ou mais"), ZERO("IV 0%"), NO_DATE("Sem captura"),
        GREAT("Grande · top 100"), ULTRA("Ultra · top 100"), EVOLVE("Pode evoluir"),
        REVIEW("Sugestões"), SAFE("Reservados"), TRASH("Lixeira local")
    }
    private val mode get() = ViewMode.values().getOrElse(filter.selectedItemPosition) { ViewMode.ALL }
    private var trash = emptyList<Scan>()
    private var families = emptyMap<Long, FamilyResult>()
    private var duplicates = emptySet<Long>()
    private var leagueIds = emptyMap<League,Set<Long>>()
    private var recommendations: Map<Long, Advice>? = null
    private var reviewing = false
    private var loading = true
    private var generation = 0
    private val selected = linkedSetOf<Long>()
    private lateinit var batch: Button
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
        showPage(page, Tab.COLLECTION)
        val tools = LinearLayout(this).also { page.addView(it) }
        fun tool(name: String, action: () -> Unit) = tools.button(name, action).apply {
            textSize = 14f
            layoutParams = LinearLayout.LayoutParams(0,dp(50),1f).apply { marginEnd = dp(4) }
        }
        tool("Exportar / importar") { menu() }
        batch = tool("Selecionar") { selectionMenu() }
        tool("Lixeira") { trashMenu() }
        search = EditText(this).apply { hint = "Buscar por nome, apelido ou PC"; isSingleLine = true }
        page.addView(search)
        val controls = LinearLayout(this).also { page.addView(it) }
        filter = controls.spinner(ViewMode.values().map { it.label }) { selected.clear(); refresh() }
        order = controls.spinner(listOf("Mais recentes", "Maior IV", "Maior PC", "Nome", "Menor IV", "Nível", "Captura", "Cadastro", "Família")) { refresh() }
        for (item in listOf(filter,order)) item.layoutParams = LinearLayout.LayoutParams(0,dp(48),1f)
        status = label("", 14, "#103D38").also { page.addView(it) }
        list = ListView(this).also { page.addView(it, LinearLayout.LayoutParams(-1, 0, 1f)) }
        list.setOnItemClickListener { _, _, i, _ -> if (selected.isEmpty()) open(shown[i]) else toggle(shown[i]) }
        list.setOnItemLongClickListener { _, _, i, _ -> toggle(shown[i]); true }
        val entry = intent.getStringExtra("collectionView")
        filter.setSelection(when (entry) {
            "trash" -> ViewMode.TRASH
            "review" -> ViewMode.REVIEW
            "protected" -> ViewMode.PIN
            "duplicates" -> ViewMode.DUPLICATE
            "missing" -> ViewMode.MISSING
            else -> ViewMode.ALL
        }.ordinal)
        if (entry == "export" && saved == null) menu()
        search.setOnEditorActionListener { _, _, _ -> refresh(); false }
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun afterTextChanged(s: android.text.Editable?) { selected.clear(); refresh() }
        })
    }

    override fun onResume() { super.onResume(); load() }

    private fun load() {
        val token = ++generation
        loading = true
        reviewing = false
        recommendations = null
        selected.clear()
        status.text = "Carregando coleção…"
        list.isEnabled = false
        batch.isEnabled = false
        background({
            val all = app.store.all()
            val removed = app.store.trash()
            val advisor = app.advisor
            val calc = app.calc
            val dex = calc.dex
            val groups = compareFamilies(all, dex)
            val possible = duplicateIds(all)
            val notes = all.associate { s -> s.id to advisor.highlights(dex.byId[s.species],s.ivs,s.level,s.shadow) }
            val ranks = listOf(League.GREAT, League.ULTRA).associateWith { league ->
                all.filter { s -> dex.byId[s.species]?.let { base ->
                    dex.line(base).any { sp -> sp.score(league,s.shadow) >= calc.minScore &&
                        (calc.rank(sp,s.ivs,league,s.level)?.position ?: Int.MAX_VALUE) <= 100 }
                } == true }.mapTo(hashSetOf()) { it.id }
            }
            val applyData: () -> Unit = {
                scans = all; trash = removed; families = groups; duplicates = possible; stars = notes; leagueIds = ranks
            }
            applyData
        }) { applyData ->
            if (generation == token) { applyData(); loading = false; refresh() }
        }
    }

    private fun highlights(s: Scan) = app.advisor.highlights(app.dex.byId[s.species], s.ivs, s.level, s.shadow)
    private fun title(s: Scan) = app.report.title(s)

    private fun refresh() {
        if (loading) return
        val section = mode
        val review = section == ViewMode.REVIEW || section == ViewMode.SAFE
        if (review && recommendations == null) {
            status.text = "Comparando ligas, famílias e reides…"
            shown = emptyList()
            list.adapter = null
            batch.isEnabled = false
            if (reviewing) return
            reviewing = true
            val token = generation
            val snapshot = scans
            background({ runCatching { CollectionReview.analyze(app.calc,app.advisor,snapshot) } }) { result ->
                if (generation == token) {
                    reviewing = false
                    result.onSuccess { recommendations = it; refresh() }
                        .onFailure { toast("Não foi possível calcular sugestões."); filter.setSelection(0) }
                }
            }
            return
        }
        list.isEnabled = true
        val q = Dex.normalize(search.text.toString())
        val dex = app.dex
        fun wanted(s: Scan) = when (section) {
            ViewMode.STARS -> !stars[s.id].isNullOrEmpty()
            ViewMode.SHADOW -> s.shadow
            ViewMode.MISSING -> s.species.isEmpty()
            ViewMode.MOVES -> s.moves == null
            ViewMode.DUPLICATE -> s.id in duplicates
            ViewMode.PIN -> s.pinned
            ViewMode.BEST -> families[s.id]?.position == 1
            ViewMode.PERFECT -> s.ivs.total == 45
            ViewMode.HIGH -> s.ivs.percent >= 90
            ViewMode.ZERO -> s.ivs.total == 0
            ViewMode.NO_DATE -> s.caught == null
            ViewMode.GREAT -> s.id in leagueIds[League.GREAT].orEmpty()
            ViewMode.ULTRA -> s.id in leagueIds[League.ULTRA].orEmpty()
            ViewMode.EVOLVE -> dex.byId[s.species]?.evolutions?.isNotEmpty() == true
            ViewMode.REVIEW -> recommendations?.get(s.id)?.verdict == Verdict.TRANSFER
            ViewMode.SAFE -> recommendations?.get(s.id)?.verdict == Verdict.KEEP
            else -> true
        }
        val source = if (section == ViewMode.TRASH) trash else scans
        shown = source.filter { wanted(it) && (q.isEmpty() || q in Dex.normalize(title(it)) || q in Dex.normalize(it.nameRead) || q == it.cp.toString()) }
        shown = when (order.selectedItemPosition) {
            1 -> shown.sortedByDescending { it.ivs.total }
            2 -> shown.sortedByDescending { it.cp }
            3 -> shown.sortedBy(::title)
            4 -> shown.sortedBy { it.ivs.total }
            5 -> shown.sortedByDescending { it.level }
            6 -> shown.sortedByDescending { it.caught }
            7 -> shown.sortedByDescending { it.createdAt }
            8 -> shown.sortedWith(compareBy<Scan> { dex.byId[it.species]?.family }.thenByDescending { it.ivs.total })
            else -> shown
        }
        batch.isEnabled = shown.isNotEmpty()
        batch.text = if (selected.isEmpty()) "Selecionar" else "Ações (${selected.size})"
        status.text = "${shown.size} de ${source.size} · " + when(section) {
            ViewMode.TRASH -> "Toque para restaurar"
            ViewMode.REVIEW -> "Revise cada exemplar no jogo"
            ViewMode.DUPLICATE -> "Mesmo PC, PS e IV. Confira as datas."
            else -> "Segure para selecionar"
        }
        list.adapter = RecordAdapter(this, shown, stars, ::title, selected, if (review) recommendations else null)
    }

    private fun open(s: Scan) {
        if (s.trashedAt > 0) {
            AlertDialog.Builder(this).setTitle(title(s)).setMessage("PC ${s.cp} · PS ${s.hp} · IV ${s.ivs}\nNa lixeira desde ${whenText(s.trashedAt)}")
                .setPositiveButton("Restaurar") { _,_ -> change { app.store.restore(listOf(s.id)) } }
                .setNeutralButton("Histórico") { _,_ -> previous(s) }.setNegativeButton("Voltar",null).show()
            return
        }
        val actions = mutableListOf<Pair<String, () -> Unit>>()
        actions += (if (s.pinned) "Remover proteção" else "Proteger exemplar") to { change { app.store.pin(listOf(s.id), !s.pinned) } }
        actions += "Histórico de alterações" to { previous(s) }
        actions += "Corrigir dados" to { correctPanel(app, s) { fixed -> app.store.update(fixed); load() } }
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
        if (!s.pinned) actions += "Mover à lixeira local" to { move(listOf(s)) }
        val notes = buildList {
            addAll(stars[s.id].orEmpty())
            families[s.id]?.let { if (it.count > 1) add(it.summary + " · melhor ${title(it.best)} PC ${it.best.cp}") }
            if (s.id in duplicates) add("Possível duplicata. Confira a captura.")
            if (s.pinned) add("Proteção manual ativa")
            recommendations?.get(s.id)?.let { add("${it.verdict.title} · ${it.reason}") }
        }
        recordPanel(app, s, notes, actions)
    }

    private fun whenText(time: Long) = java.text.SimpleDateFormat("dd/MM/yyyy HH:mm",java.util.Locale("pt","BR")).format(java.util.Date(time))

    private fun previous(s: Scan) {
        background({ app.store.history(s.uid) }) { rows ->
            val text = rows.joinToString("\n\n") { (time, old) ->
                "Antes de ${whenText(time)}\n${title(old)} · PC ${old.cp} · PS ${old.hp} · nível ${Report.num(old.level)}" +
                "\nIV ${old.ivs} · ${app.report.moves(old.moves)}\nCaptura ${old.caught ?: "sem data"}" +
                (if (old.pinned) " · protegido" else "") + (if (old.trashedAt > 0) " · na lixeira" else "") +
                (if (old.nameRead.isNotBlank()) "\nNome lido · ${old.nameRead}" else "")
            }
            message("Histórico · ${title(s)}", text.ifEmpty { "Nenhuma alteração registrada desde a atualização." })
        }
    }

    private fun change(work: () -> Int) {
        background(work) { count -> toast("$count registros atualizados."); load() }
    }

    private fun move(rows: List<Scan>) {
        val ids = rows.filterNot { it.pinned }.map { it.id }
        if (ids.isEmpty()) return toast("Remova a proteção para mover estes exemplares.")
        AlertDialog.Builder(this).setTitle("Mover ${ids.size} para a lixeira local?")
            .setMessage("Você pode restaurar depois. Protegidos ficam na coleção. Nada muda no jogo.")
            .setPositiveButton("Mover") { _,_ -> change { app.store.moveToTrash(ids) } }
            .setNegativeButton("Cancelar",null).show()
    }

    private fun toggle(s: Scan) {
        if (!selected.add(s.id)) selected.remove(s.id)
        batch.text = if (selected.isEmpty()) "Selecionar" else "Ações (${selected.size})"
        (list.adapter as? RecordAdapter)?.notifyDataSetChanged()
    }

    private fun trashMenu() {
        val options = listOf(ViewMode.REVIEW,ViewMode.SAFE,ViewMode.DUPLICATE,ViewMode.PIN,ViewMode.TRASH)
        AlertDialog.Builder(this).setTitle("Revisar coleção")
            .setItems(arrayOf("Sugestões de transferência", "Reservados e motivos", "Possíveis duplicatas", "Protegidos por mim", "Lixeira local · ${trash.size}")) { _,i ->
                search.text.clear()
                filter.setSelection(options[i].ordinal)
            }.setNegativeButton("Voltar", null).show()
    }

    private fun selectionMenu() {
        val actions = mutableListOf<Pair<String, () -> Unit>>()
        val rows = shown.filter { it.id in selected }
        if (rows.size < shown.size) actions += "Selecionar os ${shown.size} visíveis" to { selected.addAll(shown.map { it.id }); refresh() }
        if (rows.isNotEmpty()) {
            actions += "Limpar seleção" to { selected.clear(); refresh() }
            val ids = rows.map { it.id }
            if (mode == ViewMode.TRASH) actions += "Restaurar selecionados" to { change { app.store.restore(ids) } }
            else {
                actions += "Proteger" to { change { app.store.pin(ids,true) } }
                if (rows.any { it.pinned }) actions += "Remover proteção" to { change { app.store.pin(ids,false) } }
                if (rows.size in 2..20) actions += "Comparar selecionados" to {
                    message("Comparar",rows.sortedByDescending { it.ivs.total }.joinToString("\n\n") {
                        "${title(it)} · PC ${it.cp} · PS ${it.hp}\nIV ${it.ivs} · ${it.ivs.percent}% · nível ${Report.num(it.level)}\n${it.caught ?: "Sem data"} · ${app.report.moves(it.moves)}"
                    })
                }
                if (mode == ViewMode.REVIEW) actions += "Copiar busca para revisar" to { copySuggestions(rows) }
                actions += "Mover à lixeira local" to { move(rows) }
            }
        }
        if (mode == ViewMode.REVIEW && rows.isEmpty()) actions += "Revisar buscas por lote" to { copySuggestions(shown) }
        AlertDialog.Builder(this).setTitle(if (rows.isEmpty()) "Segure um exemplar para selecionar" else "${rows.size} selecionados")
            .setItems(actions.map { it.first }.toTypedArray()) { _,i -> actions[i].second() }.setNegativeButton("Voltar",null).show()
    }

    private fun copySuggestions(rows: List<Scan>) {
        val requested = rows.map { it.id }.toSet()
        background({
            val current = app.store.all()
            require(current == scans) { "A coleção mudou. Reabra a lista antes de copiar." }
            app.advisor.searches(rows,current.filter { it.id !in requested } + app.store.trash())
        }) { batches ->
            if (batches.isEmpty()) return@background toast("A busca alcançaria outros exemplares. Revise individualmente.")
            val total = batches.sumOf { it.count }
            AlertDialog.Builder(this).setTitle("Revisar no jogo · $total de ${rows.size}")
                .setMessage("Confira os IVs e os golpes especiais. A busca pode encontrar combinações extras ou exemplares sem cadastro. O app não reconhece todos os trajes, favoritos e brilhantes. Lotes com risco de incluir outros registros foram omitidos.")
                .setPositiveButton("Ver lotes") { _,_ ->
                    AlertDialog.Builder(this).setTitle("Toque para copiar")
                        .setItems(batches.mapIndexed { i,b -> "Lote ${i+1} · ${b.count} exemplares" }.toTypedArray()) { _,i ->
                            app.copy(batches[i].text); toast("Busca copiada. Confira cada resultado.")
                        }.setNegativeButton("Voltar",null).show()
                }.setNegativeButton("Cancelar",null).show()
        }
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
            "Exportar 20 melhores por tipo", "Exportar todos os atacantes por tipo", "Importar coleção", "Exportar lixeira local", "Sugestões e busca")) { _, i ->
            when (i) {
                0 -> create("colecao.csv", 1)
                1 -> create("pvp.csv", 3)
                2 -> create("reides.csv", 4)
                3 -> create("reides-todos.csv", 5)
                4 -> startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 2)
                5 -> create("lixeira.csv", 6)
                6 -> trashMenu()
            }
        }.show()
    }

    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        super.onActivityResult(request, result, data)
        val uri: Uri = data?.data?.takeIf { result == RESULT_OK } ?: return
        if (request in listOf(1, 3, 4, 5, 6)) background({
            val all = if (request == 6) app.store.trash() else app.store.all()
            (contentResolver.openOutputStream(uri, "wt") ?: error("arquivo indisponível")).bufferedWriter().use { writer ->
                when (request) {
                    1,6 -> writer.write(Csv.write(all, app.dex, ::highlights))
                    3 -> app.report.writePvpCsv(all,writer)
                    4 -> writer.write(app.report.raidCsv(all))
                    else -> writer.write(app.report.raidCsv(all, Int.MAX_VALUE))
                }
            }
            all.size
        }) { toast("$it Pokémon exportados.") }
        if (request == 2) background({
            val text = (contentResolver.openInputStream(uri) ?: error("arquivo indisponível")).use { it.readBytes().toString(Charsets.UTF_8) }
            val (rows, bad) = Csv.read(text, app.dex)
            app.store.import(rows) to bad
        }) { (added, bad) -> toast("$added adicionados" + if (bad > 0) ", $bad linhas inválidas ignoradas." else "."); load() }
    }
}
