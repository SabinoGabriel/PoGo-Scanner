package br.local.pogoscan

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context

/** Data loaded once and shared by the screens and the capture service. */
class App private constructor(private val context: Context) {
    private fun lines(name: String) = context.assets.open(name).bufferedReader().readLines().asSequence()
    val dex = Dex(lines("pokemon.tsv"), lines("moves.tsv"), lines("levels.tsv"), lines("types.tsv"))
    val calc = Calc(dex)
    val store = Store.get(context)
    private val prefs = context.getSharedPreferences("opcoes", Context.MODE_PRIVATE)

    var auto: Boolean
        get() = prefs.getBoolean("auto", true)
        set(v) = prefs.edit().putBoolean("auto", v).apply()
    var template: String
        get() = prefs.getString("modelo", null) ?: "{nome}{iv}"
        set(v) = prefs.edit().putString("modelo", v).apply()
    var minPercent: Int
        get() = prefs.getInt("iv", 91)
        set(v) = prefs.edit().putInt("iv", v).apply()
    var maxRank: Int
        get() = prefs.getInt("pvp", 100)
        set(v) = prefs.edit().putInt("pvp", v).apply()

    var minScore: Int
        get() = prefs.getInt("nota", 80)
        set(v) { prefs.edit().putInt("nota", v).apply(); calc.minScore = v }
    init { calc.minScore = minScore }

    val advisor get() = Advisor(calc, minPercent, maxRank)
    val report get() = Report(calc, advisor)

    fun nickname(s: Species, ivs: Ivs, level: Double, shadow: Boolean, model: String = template) = Advisor.nickname(model, s, ivs,
        level, League.values().map { calc.peak(s, ivs, it, level, shadow)?.second?.position }, shadow)

    fun copy(text: String) = context.getSystemService(ClipboardManager::class.java)
        .setPrimaryClip(ClipData.newPlainText("IV de bolso", text))

    companion object {
        private var instance: App? = null
        @Synchronized fun get(context: Context) = instance ?: App(context.applicationContext).also { instance = it }
    }
}
