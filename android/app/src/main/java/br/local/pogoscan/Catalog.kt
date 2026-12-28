package br.local.pogoscan

import java.security.MessageDigest

private const val REPO = "SabinoGabriel/PoGo-Scanner"
const val RAW = "https://raw.githubusercontent.com/$REPO"

data class Release(val code: Long, val name: String, private val commit: String) {
    val url get() = "https://github.com/$REPO/raw/$commit/android/IV-de-bolso.apk"
    override fun toString() = "$code $name $commit"

    companion object {
        fun newer(text: String, installed: Long): Release? {
            val line = text.trim()
            require(Regex("""[1-9]\d{0,8} \d{1,4}\.\d{1,4}\.\d{1,4} [a-f0-9]{40}""").matches(line))
            val (code, name, commit) = line.split(" ")
            return Release(code.toLong(), name, commit).takeIf { it.code > installed }
        }
    }
}

/** Fixed order, UTF-8 TSV tables separated by form feed. No paths from the network. */
class Catalog private constructor(val time: Long, val hash: String, val dex: Dex, private val body: ByteArray) {
    fun persist() = "1 $time $hash\n".toByteArray() + body

    companion object {
        val files = listOf("pokemon.tsv", "moves.tsv", "levels.tsv", "types.tsv")
        const val LIMIT = 2_000_000
        fun hash(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

        fun bundled(read: (String) -> String): Catalog {
            val bytes = files.joinToString("\u000c") { read(it).replace("\r\n", "\n") }.toByteArray()
            return decode(0, hash(bytes), bytes)
        }

        fun restore(bytes: ByteArray): Catalog {
            val end = bytes.indexOf(10)
            require(end in 1..128)
            return fetch(String(bytes, 0, end, Charsets.UTF_8), "") { bytes.copyOfRange(end + 1, bytes.size) }!!
        }

        fun fetch(index: String, current: String, since: Long = 0, download: () -> ByteArray): Catalog? {
            val line = index.trim()
            require(Regex("""1 [1-9]\d{9} [a-f0-9]{64}""").matches(line))
            val (_, timestamp, digest) = line.split(" ")
            val time = timestamp.toLong()
            require(time >= since)
            if (digest == current) return null
            val bytes = download()
            require(bytes.size <= LIMIT && hash(bytes) == digest)
            return decode(time, digest, bytes)
        }

        private fun decode(time: Long, digest: String, bytes: ByteArray): Catalog {
            val parts = bytes.decodeToString(throwOnInvalidSequence = true).split('\u000c', limit = 5)
            require(parts.size == 4)
            fun rows(i: Int, columns: Int, min: Int, max: Int): List<String> {
                val lines = parts[i].trimEnd('\n').lines()
                require(lines.size in min..max && lines.all { row ->
                    row.length <= 4096 && row.count { it == '\t' } == columns - 1
                })
                return lines
            }
            val pokemon = rows(0, 28, 1000, 6000)
            val moves = rows(1, 10, 300, 3000)
            val levels = rows(2, 5, 101, 101)
            val types = rows(3, 19, 19, 19)
            val dex = Dex(pokemon.asSequence(), moves.asSequence(), levels.asSequence(), types.asSequence())
            require(dex.byId.size == pokemon.size && dex.moves.size == moves.size)
            require(dex.typeNames.toSet().size == 18 && types.drop(1).map { it.substringBefore('\t') }.toSet() == dex.typeNames.toSet())
            require(types.drop(1).all { it.split('\t').drop(1).all { value -> value.toDouble() in 0.01..5.0 } })
            dex.levels.forEachIndexed { i, l ->
                require(l.level == 1 + i / 2.0 && l.cpm in 0.01..1.0 && l.dust >= 0 && l.candy >= 0 && l.xl >= 0)
                if (i > 0) require(l.cpm > dex.levels[i - 1].cpm)
            }
            require(dex.moves.values.all { it.id.isNotBlank() && it.type in dex.typeNames &&
                it.power.isFinite() && it.raidPower.isFinite() })
            require(dex.all.all { s ->
                s.id.isNotBlank() && s.name.isNotBlank() && s.dex > 0 && s.atk > 0 && s.def > 0 && s.sta > 0 &&
                    s.types.isNotEmpty() && s.types.all { it in dex.typeNames } &&
                    s.evolutions.all { it.id in dex.byId && it.id != s.id } &&
                    (s.fast + s.charged).all { it in dex.moves } &&
                    League.values().all { s.score(it) in 0.0..100.0 && s.score(it, true) in 0.0..100.0 }
            })
            require(League.values().all { league -> dex.all.count { it.score(league) > 0 } >= 100 })
            require(dex.moves.values.count { it.raidPower > 0 && it.raidMs > 0 } >= 200)
            return Catalog(time, digest, dex, bytes)
        }
    }
}
