package br.local.pogoscan

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Saved Pokemon, only on this phone. The aliases table of older versions stays in the file, unused. */
class Store private constructor(context: Context) : SQLiteOpenHelper(context, "colecao.db", null, Schema.VERSION) {
    override fun onCreate(db: SQLiteDatabase) = Schema.create.forEach(db::execSQL)
    // Android runs this inside a transaction: a failure leaves the old database untouched.
    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) = Schema.upgrade(old, { sql, args -> db.execSQL(sql, args) }) {
        db.rawQuery("SELECT id, time, cp, hp, a, d, s FROM scans ORDER BY id", null).use { c ->
            generateSequence { if (c.moveToNext()) Schema.Row(c.getLong(0), c.getLong(1), c.getInt(2), c.getInt(3),
                Ivs(c.getInt(4), c.getInt(5), c.getInt(6))) else null }.toList()
        }
    }

    private fun values(s: Scan) = ContentValues().apply {
        put("time", s.time); put("name", s.nameRead); put("species", s.species); put("cp", s.cp); put("hp", s.hp)
        put("a", s.ivs.atk); put("d", s.ivs.def); put("s", s.ivs.sta); put("level", s.level); put("shadow", if (s.shadow) 1 else 0)
        put("fast", s.moves?.fast ?: ""); put("charged", s.moves?.charged?.joinToString(",") ?: "")
        put("uid", s.uid)
        put("created_at", s.createdAt)
        put("caught", s.caught.orEmpty())
    }
    private fun read(c: Cursor) = Scan(c.getLong(0), c.getLong(1), c.getString(2), c.getString(3), c.getInt(4), c.getInt(5),
        Ivs(c.getInt(6), c.getInt(7), c.getInt(8)), c.getDouble(9), c.getInt(10) == 1, movesOf(c.getString(11), c.getString(12)), c.getString(13),
        c.getLong(14), c.getString(15).ifBlank { null })

    fun all(): List<Scan> = readableDatabase.rawQuery("SELECT * FROM scans ORDER BY time DESC, id DESC", null)
        .use { c -> generateSequence { if (c.moveToNext()) read(c) else null }.toList() }
    fun count(): Int = readableDatabase.rawQuery("SELECT COUNT(*) FROM scans", null).use { it.moveToFirst(); it.getInt(0) }

    fun candidates(s: Scan) = readableDatabase.rawQuery("SELECT * FROM scans WHERE cp=? AND hp=? ORDER BY id DESC",
        arrayOf("${s.cp}", "${s.hp}")).use { c -> generateSequence { if (c.moveToNext()) read(c) else null }.toList() }

    /** Saves the scan, or returns the one already saved. [another] saves it even if the numbers repeat. */
    fun save(s: Scan, another: Boolean = false): Pair<Scan, Boolean> {
        require(s.species.isNotBlank())
        val same = if (another) null else candidates(s).filter { it.matches(s) }
            .maxByOrNull { (if (s.caught != null && s.caught == it.caught) 4 else 0) +
                (if (it.species == s.species) 2 else 0) + (if (it.shadow == s.shadow) 1 else 0) }
        if (same == null) return insert(s) to true
        val current = same.refreshed(s).copy(species = s.species, level = s.level)
        update(current)
        return current to false
    }
    private fun insert(scan: Scan): Scan {
        val s = if (scan.uid.isEmpty()) scan.copy(uid = Schema.newUid()) else scan
        return s.copy(id = writableDatabase.insertOrThrow("scans", null, values(s)))
    }
    fun update(s: Scan) { writableDatabase.update("scans", values(s), "id=?", arrayOf("${s.id}")) }
    /** Replaces the old record by the newer reading of the same Pokemon. */
    fun merge(old: Scan, read: Scan): Scan {
        require(old.id != read.id && (old.caught == null || read.caught == null || old.caught == read.caught))
        val db = writableDatabase
        db.beginTransaction()
        try {
            val merged = old.updatedWith(read)
            update(merged)
            delete(read.id)
            db.setTransactionSuccessful()
            return merged
        } finally { db.endTransaction() }
    }
    fun delete(id: Long) { writableDatabase.delete("scans", "id=?", arrayOf("$id")) }

    fun import(scans: List<Scan>): Int {
        val db = writableDatabase
        db.beginTransaction()
        try {
            // A Pokemon already on the phone keeps the phone's version, which may be newer than the backup.
            val known = all().map { it.uid }.toMutableSet()
            return scans.count { s -> known.add(s.uid).also { if (it) insert(s) } }.also { db.setTransactionSuccessful() }
        } finally { db.endTransaction() }
    }

    companion object {
        fun movesOf(fast: String, charged: String) =
            if (fast.isEmpty()) null else Moves(fast, charged.split(",").filter { it.isNotEmpty() })

        private var instance: Store? = null
        @Synchronized fun get(context: Context) = instance ?: Store(context.applicationContext).also { instance = it }
    }
}

/** CSV used both to look at the collection on a computer and as a backup. */
object Csv {
    private const val HEADER = "data_ms;nome_lido;id_especie;especie;pc;ps;ataque;defesa;ps_iv;iv_percentual;nivel;sombroso;destaque;golpe_agil;golpes_carregados;pokemon_id;cadastro_ms;pego_em"

    fun quote(text: String): String {
        // A leading symbol would be run as a formula by spreadsheet programs.
        val safe = if (text.isNotEmpty() && text[0] in "=+-@") "'$text" else text
        return if (safe.any { it in ";\"\n\r" }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }

    fun write(scans: List<Scan>, dex: Dex, highlights: (Scan) -> List<String>) = scans.joinToString("\r\n", "\uFEFF$HEADER\r\n", "\r\n") { s ->
        listOf("${s.time}", quote(s.nameRead), s.species, quote(dex.byId[s.species]?.label ?: ""), "${s.cp}", "${s.hp}", "${s.ivs.atk}",
            "${s.ivs.def}", "${s.ivs.sta}", "${s.ivs.percent}", "${s.level}", if (s.shadow) "sim" else "nao",
            quote(highlights(s).joinToString(" | ")),
            s.moves?.fast ?: "", s.moves?.charged?.joinToString(",") ?: "", s.uid, s.createdAt, s.caught.orEmpty()).joinToString(";")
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
        // Columns are found by name, so files of every earlier version still work.
        val column = lines[0].split(";").withIndex().associate { it.value to it.index }
        val scans = lines.drop(1).mapNotNull { line ->
            val c = split(line)
            fun optional(name: String) = column[name]?.let { c.getOrNull(it) } ?: ""
            try {
                val iv = Ivs(c[6].toInt(), c[7].toInt(), c[8].toInt())
                require(listOf(iv.atk, iv.def, iv.sta).all { it in 0..15 } && (c[2].isEmpty() || c[2] in dex.byId))
                val time = c[0].toLong()
                val uid = optional("pokemon_id").ifBlank { Schema.legacyUid(time, c[4].toInt(), c[5].toInt(), iv) }
                val known = Store.movesOf(optional("golpe_agil"), optional("golpes_carregados"))
                    ?.takeIf { m -> dex.byId[c[2]]?.allows(m) == true }
                Scan(0, time, c[1].removePrefix("'"), c[2], c[4].toInt(), c[5].toInt(), iv, c[10].toDouble(), c[11] == "sim",
                    known, uid, optional("cadastro_ms").ifBlank { c[0] }.toLong(),
                    optional("pego_em").takeIf { it.isNotBlank() }?.let { java.time.LocalDate.parse(it).toString() })
            } catch (e: RuntimeException) { null }
        }
        return scans to lines.size - 1 - scans.size
    }
}
