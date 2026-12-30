package br.local.pogoscan

import java.util.UUID

/** Database structure and its upgrades, free of Android classes so the real SQL can be tested. */
object Schema {
    const val VERSION = 5
    const val GROWTH = "SELECT * FROM scans WHERE trashed_at=0 AND a=? AND d=? AND s=? AND cp<? AND level<=? ORDER BY time DESC, id DESC"
    class Row(val id: Long, val time: Long, val cp: Int, val hp: Int, val ivs: Ivs)

    // Snapshots keep only the existing structured fields. A heartbeat (time only)
    // must not generate a history item on every repeated scan.
    private val history = listOf(
        "CREATE TABLE scan_history AS SELECT *, 0 AS changed_at FROM scans WHERE 0",
        "CREATE INDEX scan_history_uid ON scan_history(uid)",
        "CREATE INDEX scans_numbers ON scans(trashed_at, cp, hp)",
        "CREATE INDEX scans_growth ON scans(a,d,s,trashed_at,cp)",
        """CREATE TRIGGER save_previous BEFORE UPDATE ON scans
        WHEN OLD.name<>NEW.name OR OLD.species<>NEW.species OR OLD.cp<>NEW.cp OR OLD.hp<>NEW.hp
          OR OLD.a<>NEW.a OR OLD.d<>NEW.d OR OLD.s<>NEW.s OR OLD.level<>NEW.level
          OR OLD.shadow<>NEW.shadow OR OLD.fast<>NEW.fast OR OLD.charged<>NEW.charged
          OR OLD.caught<>NEW.caught OR OLD.pinned<>NEW.pinned OR OLD.trashed_at<>NEW.trashed_at
        BEGIN
          INSERT INTO scan_history SELECT scans.*, CAST(strftime('%s','now') AS INTEGER)*1000 FROM scans WHERE id=OLD.id;
        END"""
    )

    val create = listOf(
        """CREATE TABLE scans(id INTEGER PRIMARY KEY, time INTEGER NOT NULL, name TEXT NOT NULL, species TEXT NOT NULL,
            cp INTEGER NOT NULL, hp INTEGER NOT NULL, a INTEGER NOT NULL, d INTEGER NOT NULL, s INTEGER NOT NULL,
            level REAL NOT NULL, shadow INTEGER NOT NULL, fast TEXT NOT NULL DEFAULT '', charged TEXT NOT NULL DEFAULT '',
            uid TEXT NOT NULL DEFAULT '', created_at INTEGER NOT NULL DEFAULT 0, caught TEXT NOT NULL DEFAULT '',
            pinned INTEGER NOT NULL DEFAULT 0, trashed_at INTEGER NOT NULL DEFAULT 0)""",
        "CREATE UNIQUE INDEX scans_uid ON scans(uid)",
        "CREATE TABLE aliases(name TEXT PRIMARY KEY, species TEXT NOT NULL)"
    ) + history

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
        if (old < 5) {
            run("ALTER TABLE scans ADD COLUMN pinned INTEGER NOT NULL DEFAULT 0", emptyArray())
            run("ALTER TABLE scans ADD COLUMN trashed_at INTEGER NOT NULL DEFAULT 0", emptyArray())
            history.forEach { run(it, emptyArray()) }
        }
    }

    fun newUid() = UUID.randomUUID().toString()

    /** Records and backups made before the identifier existed get the same one, so they still recognize each other. */
    fun legacyUid(time: Long, cp: Int, hp: Int, ivs: Ivs) = UUID.nameUUIDFromBytes("$time/$cp/$hp/$ivs".toByteArray()).toString()
}
