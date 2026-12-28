package br.local.pogoscan

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.*

class MainActivity : Activity() {
    private lateinit var permission: Button
    private lateinit var start: Button
    private lateinit var history: Button
    private lateinit var updatesButton: Button
    private val updateLabel: () -> Unit = {
        val release = app.updates.release
        updatesButton.text = when {
            release != null -> "Nova versão ${release.name} disponível"
            app.updates.busy -> "Verificando atualizações…"
            else -> "Catálogo e atualizações"
        }
    }
    private val app by lazy { App.get(this) }

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        val page = column("IV de bolso")
        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#F0F6F2"))
            addView(page)
        })
        fun text(s: String) = page.addView(label(s, 15, "#103D38").apply { setPadding(0, dp(4), 0, dp(14)) })
        fun open(type: Class<*>) = startActivity(Intent(this, type))

        val version = packageManager.getPackageInfo(packageName, 0).versionName
        text("Versão $version")
        updatesButton = page.button("Catálogo e atualizações") { open(UpdatesActivity::class.java) }

        permission = page.button("1   Permitir sobreposição") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        start = page.button("2   Iniciar captura") {
            if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 20)
            else askCapture()
        }
        page.button("Encerrar captura") { stopService(Intent(this, ScanService::class.java)) }
        page.addView(Switch(this).apply {
            text = "Ler e salvar sozinho, sem tocar"
            textSize = 16f
            setTextColor(Color.parseColor("#103D38"))
            isChecked = app.auto
            setOnCheckedChangeListener { _, on -> app.auto = on }
            setPadding(0, dp(8), 0, dp(8))
        })
        text("Com a avaliação aberta, passe os Pokémon e espere as barras pararem. Quem desliza é você: o app nunca toca no jogo. " +
            "Com a opção desligada, toque no botão IV para ler e em Salvar.")

        history = page.button("Minha coleção") { open(HistoryActivity::class.java) }
        page.button("Pokédex") { open(DexActivity::class.java) }
        page.button("Reides") { open(RaidActivity::class.java) }
        page.button("Atacantes por tipo") { open(TypeActivity::class.java) }
        page.button("Montar time PvP") { open(TeamActivity::class.java) }
        page.button("Nomes para copiar") { editNames(app) }
        page.button("Regras de destaque") { editRules() }
        text("A leitura funciona offline. A internet é usada para consultar atualizações no GitHub. A coleção fica neste celular e o app não guarda imagens. " +
            "Se o Android oferecer a opção, compartilhe apenas o jogo.")
    }

    override fun onStart() {
        super.onStart()
        app.updates.listen(updateLabel)
        if (app.updates.automatic) app.updates.schedule(true)
    }

    override fun onStop() {
        app.updates.remove(updateLabel)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        val ok = Settings.canDrawOverlays(this)
        permission.text = if (ok) "✓   Sobreposição permitida" else "1   Permitir sobreposição"
        start.isEnabled = ok
        start.alpha = if (ok) 1f else .45f
        history.text = "Minha coleção (${app.store.count()})"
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
        if (requestCode == 10 && resultCode == RESULT_OK && data != null)
            startForegroundService(Intent(this, ScanService::class.java).putExtra("consent", data))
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
        AlertDialog.Builder(this).setTitle("Regras de destaque").setView(box)
            .setPositiveButton("Salvar") { _, _ ->
                app.minPercent = iv.text.toString().toIntOrNull()?.coerceIn(0, 100) ?: app.minPercent
                app.maxRank = pvp.text.toString().toIntOrNull()?.coerceIn(0, 4096) ?: app.maxRank
                app.minScore = score.text.toString().toIntOrNull()?.coerceIn(0, 100) ?: app.minScore
            }.setNegativeButton("Cancelar", null).show()
    }
}
