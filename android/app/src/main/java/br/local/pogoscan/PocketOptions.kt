package br.local.pogoscan

enum class Appearance(val title: String) {
    SYSTEM("Usar tema do aparelho"), LIGHT("Claro"), DARK("Escuro");

    fun isDark(night: Boolean) = this == DARK || this == SYSTEM && night

    companion object {
        fun from(value: String?) = values().firstOrNull { it.name == value } ?: SYSTEM
    }
}

fun arcLevel(text: String) = text.trim().toIntOrNull()?.takeIf { it in 10..50 }

fun dexMatches(sp: Species, query: String) = query in Dex.normalize(sp.label) ||
    query in Dex.normalize(sp.english) || query == sp.dex.toString()
