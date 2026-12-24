package br.local.pogoscan

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Saved Pokemon and remembered nicknames, only on this phone. */
class Store private constructor(context: Context) : SQLiteOpenHelper(context, "colecao.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE scans(id INTEGER PRIMARY KEY, time INTEGER NOT NULL, name TEXT NOT NULL, species TEXT NOT NULL,
            cp INTEGER NOT NULL, hp INTEGER NOT NULL, a INTEGER NOT NULL, d INTEGER NOT NULL, s INTEGER NOT NULL,
            level REAL NOT NULL, shadow INTEGER NOT NULL)""")
        db.execSQL("CREATE TABLE aliases(name TEXT PRIMARY KEY, species TEXT NOT NULL)")
    }
    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) = Unit

    private fun values(s: Scan) = ContentValues().apply {
        put("time", s.time); put("name", s.nameRead); put("species", s.species); put("cp", s.cp); put("hp", s.hp)
        put("a", s.ivs.atk); put("d", s.ivs.def); put("s", s.ivs.sta); put("level", s.level); put("shadow", if (s.shadow) 1 else 0)
    }
    private fun read(c: Cursor) = Scan(c.getLong(0), c.getLong(1), c.getString(2), c.getString(3), c.getInt(4), c.getInt(5),
        Ivs(c.getInt(6), c.getInt(7), c.getInt(8)), c.getDouble(9), c.getInt(10) == 1)

    fun all(): List<Scan> = readableDatabase.rawQuery("SELECT * FROM scans ORDER BY time DESC, id DESC", null)
        .use { c -> generateSequence { if (c.moveToNext()) read(c) else null }.toList() }
    fun count(): Int = readableDatabase.rawQuery("SELECT COUNT(*) FROM scans", null).use { it.moveToFirst(); it.getInt(0) }

    /** Saves the scan, or returns the existing one with the same numbers. The flag tells if it is new. */
    fun save(s: Scan): Pair<Scan, Boolean> {
        // Same species, or the same name on screen when the species was still unknown.
        val same = readableDatabase.rawQuery(
            "SELECT * FROM scans WHERE cp=? AND hp=? AND a=? AND d=? AND s=? AND ((species<>'' AND species=?) OR name=?)",
            arrayOf("${s.cp}", "${s.hp}", "${s.ivs.atk}", "${s.ivs.def}", "${s.ivs.sta}", s.species, s.nameRead)
        ).use { if (it.moveToFirst()) read(it) else null }
        if (same != null) {
            if (same.species.isNotEmpty() || s.species.isEmpty()) return same to false
            val fixed = same.copy(species = s.species, level = s.level)
            update(fixed)
            return fixed to false
        }
        return s.copy(id = writableDatabase.insertOrThrow("scans", null, values(s))) to true
    }
    fun update(s: Scan) { writableDatabase.update("scans", values(s), "id=?", arrayOf("${s.id}")) }
    fun delete(id: Long) { writableDatabase.delete("scans", "id=?", arrayOf("$id")) }

    fun aliases(): Map<String, String> = readableDatabase.rawQuery("SELECT name, species FROM aliases", null)
        .use { c -> generateSequence { if (c.moveToNext()) c.getString(0) to c.getString(1) else null }.toMap() }
    fun remember(name: String, species: String) {
        writableDatabase.insertWithOnConflict("aliases", null, ContentValues().apply {
            put("name", Dex.normalize(name)); put("species", species)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun import(scans: List<Scan>): Int {
        val db = writableDatabase
        db.beginTransaction()
        try {
            return scans.count { save(it).second }.also { db.setTransactionSuccessful() }
        } finally { db.endTransaction() }
    }

    companion object {
        private var instance: Store? = null
        @Synchronized fun get(context: Context) = instance ?: Store(context.applicationContext).also { instance = it }
    }
}

/** CSV used both to look at the collection on a computer and as a backup. */
object Csv {
    private const val HEADER = "data_ms;nome_lido;id_especie;especie;pc;ps;ataque;defesa;ps_iv;iv_percentual;nivel;sombroso;sugestao;motivo"

    private fun quote(text: String): String {
        // A leading symbol would be run as a formula by spreadsheet programs.
        val safe = if (text.isNotEmpty() && text[0] in "=+-@") "'$text" else text
        return if (safe.any { it in ";\"\n\r" }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }

    fun write(scans: List<Scan>, dex: Dex, advice: Map<Long, Advice>) = scans.joinToString("\r\n", "\uFEFF$HEADER\r\n", "\r\n") { s ->
        listOf("${s.time}", quote(s.nameRead), s.species, quote(dex.byId[s.species]?.label ?: ""), "${s.cp}", "${s.hp}", "${s.ivs.atk}",
            "${s.ivs.def}", "${s.ivs.sta}", "${s.ivs.percent}", "${s.level}", if (s.shadow) "sim" else "nao",
            quote(advice[s.id]?.verdict?.title ?: ""), quote(advice[s.id]?.reason ?: "")).joinToString(";")
    }

    private fun split(line: String): List<String> {
        val out = mutableListOf(StringBuilder())
        var quoted = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                quoted && c == '"' && line.getOrNull(i + 1) == '"' -> { out.last().append('"'); i++ }
                c == '"' -> quoted = !quoted
                c == ';' && !quoted -> out.add(StringBuilder())
                else -> out.last().append(c)
            }
            i++
        }
        return out.map { it.toString() }
    }

    /** Valid rows and how many were skipped. */
    fun read(text: String, dex: Dex): Pair<List<Scan>, Int> {
        val lines = text.removePrefix("\uFEFF").lines().filter { it.isNotBlank() }
        require(lines.firstOrNull()?.startsWith("data_ms;nome_lido;id_especie") == true) { "Este arquivo não foi exportado por este app." }
        val scans = lines.drop(1).mapNotNull { line ->
            val c = split(line)
            try {
                val iv = Ivs(c[6].toInt(), c[7].toInt(), c[8].toInt())
                require(listOf(iv.atk, iv.def, iv.sta).all { it in 0..15 } && (c[2].isEmpty() || c[2] in dex.byId))
                Scan(0, c[0].toLong(), c[1].removePrefix("'"), c[2], c[4].toInt(), c[5].toInt(), iv, c[10].toDouble(), c[11] == "sim")
            } catch (e: RuntimeException) { null }
        }
        return scans to lines.size - 1 - scans.size
    }
}
