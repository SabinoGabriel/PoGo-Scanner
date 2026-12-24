package br.local.pogoscan

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.*

fun Context.dp(value: Int) = (value * resources.displayMetrics.density).toInt()
fun Context.block(color: String, radius: Int) = GradientDrawable().apply {
    setColor(Color.parseColor(color))
    cornerRadius = dp(radius).toFloat()
}
fun Context.label(str: String, size: Int, color: String, bold: Boolean = false) = TextView(this).apply {
    text = str
    textSize = size.toFloat()
    setTextColor(Color.parseColor(color))
    if (bold) setTypeface(Typeface.DEFAULT_BOLD)
    setLineSpacing(dp(3).toFloat(), 1f)
}
fun Context.toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

/** Column inside the visible area, with the title of the screen. */
fun Activity.column(title: String): LinearLayout {
    val column = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(Color.parseColor("#F0F6F2"))
        setPadding(dp(18), dp(14), dp(18), dp(8))
        setOnApplyWindowInsetsListener { v, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
            v.setPadding(dp(18), bars.top + dp(14), dp(18), bars.bottom + dp(8))
            insets
        }
    }
    column.addView(label(title, 24, "#103D38", true).apply { setPadding(0, 0, 0, dp(10)) })
    return column
}
fun ViewGroup.button(str: String, click: () -> Unit) = Button(context).apply {
    text = str
    isAllCaps = false
    textSize = 16f
    setTextColor(Color.WHITE)
    background = context.block("#116959", 16)
    setOnClickListener { click() }
    this@button.addView(this, LinearLayout.LayoutParams(-1, context.dp(52)).apply { bottomMargin = context.dp(10) })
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
        shown = options.filter { q in Dex.normalize(it.label) || q in Dex.normalize(it.english) || q == "${it.dex}" }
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
