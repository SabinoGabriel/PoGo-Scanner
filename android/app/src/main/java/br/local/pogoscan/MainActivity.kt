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
        page.button("Modelo de nome") { editTemplate() }
        page.button("Regras de destaque") { editRules() }
        text("Privacidade: o app não tem acesso à internet e não guarda imagens. Só os dados lidos ficam salvos, neste celular. " +
            "Se o Android oferecer a opção, compartilhe apenas o jogo.")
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

    private fun editTemplate() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), 0, dp(20), 0) }
        val models = listOf("Escolher um modelo pronto" to "", "Nome e IV" to "{nome}{iv}", "Nome e IV pequeno" to "{nome}{iv^}",
            "Forma e IV pequeno" to "{nome}{forma}{iv^}", "Ataque, defesa e PS" to "{nome}{adp}", "Grande Liga" to "{nome}GL{gl}",
            "Sombroso, forma e IV" to "{nome}{s}{forma}{iv}")
        val field = EditText(this).apply { setText(app.template); isSingleLine = true }
        val preview = label("", 18, "#103D38", true)
        fun refresh() {
            val model = field.text.toString()
            preview.text = listOf("ninetales_alolan" to false, "nidoqueen" to true).joinToString("\n") { (id, shadow) ->
                val name = app.nickname(app.dex.byId.getValue(id), Ivs(1, 14, 13), 15.0, shadow, model)
                "$name   (${name.length}/${Advisor.NAME_LIMIT})"
            }
        }
        var picker: Spinner? = null
        picker = box.spinner(models.map { it.first }) { models[picker?.selectedItemPosition ?: 0].second.let { if (it.isNotEmpty()) field.setText(it) } }
        box.addView(field)
        box.addView(label("Prévia: Ninetales de Alola e Nidoqueen sombroso", 13, "#103D38"))
        box.addView(preview)
        box.addView(label("{nome} espécie · {iv} ou {iv^} percentual · {adp} ou {a} {d} {p} ataque, defesa e PS · {nv} nível · {forma} região · " +
            "{s} sombroso · {gl} {ul} {lm} posição nas ligas, já evoluído.\n\nComece com {nome} para o app reconhecer o Pokémon depois. " +
            "Teste os símbolos em um Pokémon antes de usar em todos.", 13, "#103D38"))
        field.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun afterTextChanged(s: android.text.Editable?) = refresh()
        })
        refresh()
        AlertDialog.Builder(this).setTitle("Modelo de nome").setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("Salvar") { _, _ -> app.template = field.text.toString().trim().ifEmpty { "{nome}{iv}" } }
            .setNegativeButton("Cancelar", null).show()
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
