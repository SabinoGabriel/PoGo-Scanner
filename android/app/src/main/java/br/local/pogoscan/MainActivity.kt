package br.local.pogoscan

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.view.View
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.*

class MainActivity : PocketActivity() {
    private val app by lazy { App.get(this) }
    private lateinit var permission: Button
    private lateinit var start: Button
    private lateinit var stop: Button
    private lateinit var history: TextView
    private lateinit var missing: TextView
    private lateinit var recent: TextView
    private lateinit var state: TextView
    private lateinit var auto: Switch
    private lateinit var updatesButton: TextView
    private val updateLabel: () -> Unit = {
        val release = app.updates.release
        updatesButton.text = when {
            release != null -> "Nova versão ${release.name} disponível"
            app.updates.busy -> "Verificando atualizações…"
            else -> "Catálogo e atualizações"
        }
    }

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        val page = column("IV de Bolso")
        with(page.group(fill = "#E3EFEA")) {
            state = caption("Scanner", true)
            caption("Abra a avaliação no jogo e espere as barras pararem. Deslize para passar ao próximo Pokémon.")
            permission = button("Permitir sobreposição") {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }
            start = button("Iniciar captura") {
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED)
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 20)
                else askCapture()
            }
            stop = button("Encerrar captura") {
                stopService(Intent(this@MainActivity, ScanService::class.java))
                renderCapture(false)
            }
            auto = toggle("Salvar sozinho", app.auto) { app.auto = it }
        }
        with(page.group("COLEÇÃO")) {
            history = link("Minha coleção") { open(HistoryActivity::class.java) }
            missing = link("Falta escolher a espécie") { collection("missing") }
            link("Lixeira sugerida", "Revise os candidatos antes de decidir") { collection("review") }
            recent = caption("")
        }
        with(page.group("ATALHOS")) {
            link("Montar times", "PvP, reides e atacantes por tipo") { open(BattleActivity::class.java) }
            link("Nomes para copiar") { editNames(app) }
            link("Ajustes", "Tema, arco e regras de destaque") { open(SettingsActivity::class.java) }
            updatesButton = link("Catálogo e atualizações") { open(UpdatesActivity::class.java) }
        }
        page.caption("Versão ${packageManager.getPackageInfo(packageName, 0).versionName} · A leitura funciona offline. " +
            "Compartilhe apenas o jogo. O app não toca na tela nem guarda imagens.")
        showPage(page, Tab.HOME, scroll = true)
        handleShortcut(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShortcut(intent)
    }

    private fun handleShortcut(source: Intent) {
        if (source.getBooleanExtra("edit_names", false)) {
            source.removeExtra("edit_names")
            editNames(app)
        }
    }

    override fun onStart() {
        super.onStart()
        app.captureListener = ::renderCapture
        app.updates.listen(updateLabel)
        if (app.updates.automatic) app.updates.schedule(true)
    }

    override fun onStop() {
        app.captureListener = null
        app.updates.remove(updateLabel)
        super.onStop()
    }

    private fun renderCapture(running: Boolean) {
        val permitted = Settings.canDrawOverlays(this)
        state.text = when {
            running -> "Captura em andamento"
            permitted -> "Pronto para ler"
            else -> "Prepare o scanner"
        }
        stop.visibility = if (running) View.VISIBLE else View.GONE
        permission.visibility = if (permitted || running) View.GONE else View.VISIBLE
        start.visibility = if (permitted && !running) View.VISIBLE else View.GONE
        auto.isChecked = app.auto
    }

    override fun onResume() {
        super.onResume()
        renderCapture(app.capturing)
        background({ app.store.all() }) { rows ->
            history.text = "Minha coleção · ${rows.size}"
            val count = rows.count { it.species.isBlank() }
            missing.text = "Falta escolher a espécie · $count"
            ((missing.parent as? View)?.parent as? View)?.visibility = if (count > 0) View.VISIBLE else View.GONE
            recent.text = if (rows.isEmpty()) "Seus primeiros registros aparecerão aqui."
                else "Últimas leituras\n" + rows.take(3).joinToString("\n") { "${app.report.title(it)} · PC ${it.cp} · ${it.ivs.percent}%" }
        }
    }

    private fun askCapture() =
        startActivityForResult(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent(), 10)

    // The capture works without the notification, so go on whatever the answer is.
    override fun onRequestPermissionsResult(code: Int, names: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, names, results)
        if (code == 20) askCapture()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 10 && resultCode == RESULT_OK && data != null) {
            startForegroundService(Intent(this, ScanService::class.java).putExtra("consent", data))
        }
    }

}

private fun LinearLayout.toggle(name: String, initial: Boolean, changed: (Boolean) -> Unit) =
    Switch(context).apply {
        text = name
        textSize = 16f
        minHeight = context.dp(48)
        setTextColor(context.pocketColor("#10231F"))
        isChecked = initial
        setOnCheckedChangeListener { _, checked -> changed(checked) }
        this@toggle.addView(this, LinearLayout.LayoutParams(-1, -2))
    }

class SettingsActivity : PocketActivity() {
    private val app by lazy { App.get(this) }

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        val page = column("Ajustes")
        with(page.group("APARÊNCIA")) {
            link("Tema · ${app.appearance.title}") {
                val choices = Appearance.values()
                AlertDialog.Builder(this@SettingsActivity).setTitle("Tema")
                    .setSingleChoiceItems(choices.map { it.title }.toTypedArray(), app.appearance.ordinal) { dialog, i ->
                        dialog.dismiss()
                        app.appearance = choices[i]
                        recreate()
                    }.show()
            }
        }
        with(page.group("LEITURA")) {
            toggle("Salvar sozinho", app.auto) { app.auto = it }
            caption("No modo manual, toque em IV e depois em Salvar.")
            toggle("Mostrar arco de nível", app.arcVisible) { app.arcVisible = it }
            link("Nível máximo no arco · ${app.arcMax}") { arcDialog() }
            caption("O arco é uma referência visual. Ajuste o máximo do arco exibido no jogo, entre 10 e 50.")
            link("Permissão de sobreposição") {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }
        }
        with(page.group("NOMES E DESTAQUES")) {
            link("Nomes para copiar", "Monte seus modelos e ajuste o mínimo de PvP.") { editNames(app) }
            val rules = link("Regras de destaque") { editRules() }
            rules.text = "Regras de destaque · nota ${app.minScore}+"
        }
        with(page.group("DADOS")) {
            link("Exportar, importar e busca", "Crie um backup da coleção em CSV.") { collection("export") }
            link("Lixeira da coleção") { collection("trash") }
            link("Catálogo e atualizações") { open(UpdatesActivity::class.java) }
            caption("Os registros ficam no aparelho. A internet é usada apenas nas atualizações do GitHub.")
        }
        showPage(page, null, scroll = true)
    }

    private fun arcDialog() {
        val value = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(app.arcMax.toString())
            selectAll()
        }
        val dialog = AlertDialog.Builder(this).setTitle("Nível máximo no arco")
            .setView(value).setPositiveButton("Salvar", null).setNegativeButton("Cancelar", null).show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val max = arcLevel(value.text.toString())
            if (max == null) value.error = "Informe um número inteiro de 10 a 50."
            else {
                app.arcMax = max
                dialog.dismiss()
                recreate()
            }
        }
    }

    private fun editRules() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), 0, dp(20), 0) }
        fun number(title: String, value: Int): EditText {
            box.addView(label(title, 14, "#103D38"))
            return EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER; setText("$value") }.also { box.addView(it) }
        }
        val iv = number("Destacar com IV a partir de (%)", app.minPercent)
        val pvp = number("Destacar em PvP até a posição", app.maxRank)
        val score = number("Nota do PvPoke para uma espécie ser competitiva (0 a 100)", app.minScore)
        AlertDialog.Builder(this).setTitle("Regras de destaque").setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("Salvar") { _, _ ->
                app.minPercent = iv.text.toString().toIntOrNull()?.coerceIn(0, 100) ?: app.minPercent
                app.maxRank = pvp.text.toString().toIntOrNull()?.coerceIn(0, 4096) ?: app.maxRank
                app.minScore = score.text.toString().toIntOrNull()?.coerceIn(0, 100) ?: app.minScore
                recreate()
            }.setNegativeButton("Cancelar", null).show()
    }
}
