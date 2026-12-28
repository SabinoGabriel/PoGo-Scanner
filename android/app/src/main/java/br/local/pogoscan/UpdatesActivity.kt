package br.local.pogoscan

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.*
import java.text.DateFormat
import java.util.Date

class UpdatesActivity : Activity() {
    private val updates by lazy { App.get(this).updates }
    private lateinit var titleLine: TextView
    private lateinit var detail: TextView
    private lateinit var status: TextView
    private lateinit var check: Button
    private lateinit var download: Button
    private lateinit var backup: TextView
    private lateinit var auto: Switch
    private val render: () -> Unit = { showState() }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val page = column("Catálogo e atualizações")
        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#F0F6F2"))
            addView(page)
        })
        fun card(title: String) = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = block("#FFFFFF", 18)
            setPadding(dp(16), dp(16), dp(16), dp(8))
            page.addView(this, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) })
            addView(label(title, 14, "#116959", true))
        }
        fun LinearLayout.note(str: String, bold: Boolean = false) =
            label(str, if (bold) 19 else 15, "#103D38", bold).also {
                it.setPadding(0, dp(6), 0, dp(10))
                addView(it)
            }
        with(card("DADOS DO POKÉMON GO")) {
            titleLine = note("", true)
            detail = note("")
            status = note("")
            check = button("Verificar atualizações") { updates.check(true) }
            auto = Switch(this@UpdatesActivity).apply {
                text = "Verificar diariamente"
                textSize = 16f
                minHeight = dp(52)
                setTextColor(Color.parseColor("#103D38"))
                isChecked = updates.automatic
                setOnCheckedChangeListener { _, enabled ->
                    updates.schedule(enabled)
                    if (enabled && Build.VERSION.SDK_INT >= 33 &&
                        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 30)
                }
            }
            addView(auto)
            note("Os dados mudam sem reinstalar o app. A verificação usa o GitHub e pode consumir dados móveis. O Android define o horário.")
        }
        with(card("APLICATIVO")) {
            note("IV de Bolso ${updates.installed.versionName}", true)
            backup = note("Antes de atualizar, exporte a coleção. Instale por cima da versão atual. Se o Android recusar, mantenha o app instalado.")
            download = button("") {
                updates.release?.let {
                    try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it.url))) }
                    catch (_: android.content.ActivityNotFoundException) { toast("Abra o GitHub em um navegador para baixar o APK.") }
                }
            }
        }
        page.note("Fontes do catálogo • PvPoke, PoGoAPI e PokeMiners. Sua coleção e suas capturas não são enviadas.")
    }

    private fun showState() {
        val catalog = updates.catalog
        val format = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        titleLine.text = if (catalog.time == 0L) "Catálogo incluído no app" else "Atualizado em " + format.format(Date(catalog.time * 1000))
        val last = if (updates.checked == 0L) "Sem verificação concluída" else "Última verificação em " + format.format(Date(updates.checked))
        detail.text = "${catalog.dex.all.size} espécies e formas  •  ${catalog.dex.moves.size} golpes\n$last"
        status.text = if (updates.busy) "Consultando o GitHub…" else updates.status ?: "Você pode usar o catálogo offline."
        check.isEnabled = !updates.busy
        check.alpha = if (updates.busy) .55f else 1f
        val release = updates.release
        download.visibility = if (release == null) View.GONE else View.VISIBLE
        backup.visibility = download.visibility
        download.text = "Baixar versão ${release?.name.orEmpty()}"
    }

    override fun onStart() { super.onStart(); updates.listen(render) }
    override fun onStop() { updates.remove(render); super.onStop() }
}
