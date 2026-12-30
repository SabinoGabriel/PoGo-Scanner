package br.local.pogoscan

import java.util.UUID

/** Database structure and its upgrades, free of Android classes so the real SQL can be tested. */
object Schema {
    const val VERSION = 4
    class Row(val id: Long, val time: Long, val cp: Int, val hp: Int, val ivs: Ivs)

    val create = listOf(
        """CREATE TABLE scans(id INTEGER PRIMARY KEY, time INTEGER NOT NULL, name TEXT NOT NULL, species TEXT NOT NULL,
            cp INTEGER NOT NULL, hp INTEGER NOT NULL, a INTEGER NOT NULL, d INTEGER NOT NULL, s INTEGER NOT NULL,
            level REAL NOT NULL, shadow INTEGER NOT NULL, fast TEXT NOT NULL DEFAULT '', charged TEXT NOT NULL DEFAULT '',
            uid TEXT NOT NULL DEFAULT '', created_at INTEGER NOT NULL DEFAULT 0, caught TEXT NOT NULL DEFAULT '')""",
        "CREATE UNIQUE INDEX scans_uid ON scans(uid)",
        "CREATE TABLE aliases(name TEXT PRIMARY KEY, species TEXT NOT NULL)"
    )

    fun upgrade(old: Int, run: (String, Array<Any>) -> Unit, rows: () -> List<Row>) {
        if (old < 2) for (column in listOf("fast", "charged")) run("ALTER TABLE scans ADD COLUMN $column TEXT NOT NULL DEFAULT ''", emptyArray())
        if (old < 3) {
            run("ALTER TABLE scans ADD COLUMN uid TEXT NOT NULL DEFAULT ''", emptyArray())
            val used = HashSet<String>()
            for (r in rows()) {
                var uid = legacyUid(r.time, r.cp, r.hp, r.ivs)
                while (!used.add(uid)) uid = newUid()
                run("UPDATE scans SET uid=? WHERE id=?", arrayOf(uid, r.id))
            }
            run("CREATE UNIQUE INDEX scans_uid ON scans(uid)", emptyArray())
        }
        if (old < 4) {
            run("ALTER TABLE scans ADD COLUMN created_at INTEGER NOT NULL DEFAULT 0", emptyArray())
            run("ALTER TABLE scans ADD COLUMN caught TEXT NOT NULL DEFAULT ''", emptyArray())
            run("UPDATE scans SET created_at=time", emptyArray())
        }
    }

    fun newUid() = UUID.randomUUID().toString()

    /** Records and backups made before the identifier existed get the same one, so they still recognize each other. */
    fun legacyUid(time: Long, cp: Int, hp: Int, ivs: Ivs) = UUID.nameUUIDFromBytes("$time/$cp/$hp/$ivs".toByteArray()).toString()
}
