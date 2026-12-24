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
        get() = prefs.getString("modelo", null) ?: "{nome}{iv^}"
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

    var pvpTemplate: String
        get() = prefs.getString("modelo_pvp", null) ?: PvpNames.DEFAULT
        set(v) = prefs.edit().putString("modelo_pvp", v).apply()
    /** PvP names are offered from this percentage of combinations beaten. */
    var nameMinimum: Int
        get() = prefs.getInt("nome_pvp_melhor_que", 90)
        set(v) = prefs.edit().putInt("nome_pvp_melhor_que", v.coerceIn(0, 100)).apply()
    var circledLeague: Boolean
        get() = prefs.getBoolean("apelido_liga_circulo", true)
        set(value) = prefs.edit().putBoolean("apelido_liga_circulo", value).apply()

    fun nameChoices(s: Species, ivs: Ivs, level: Double, shadow: Boolean) =
        PvpNames.all(calc, s, ivs, level, shadow, nameMinimum, circledLeague, template, pvpTemplate)

    fun copy(text: String) = context.getSystemService(ClipboardManager::class.java)
        .setPrimaryClip(ClipData.newPlainText("IV de bolso", text))

    companion object {
        private var instance: App? = null
        @Synchronized fun get(context: Context) = instance ?: App(context.applicationContext).also { instance = it }
    }
}
