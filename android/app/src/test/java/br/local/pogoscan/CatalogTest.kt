package br.local.pogoscan

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class CatalogTest {
    private val data = Catalog.files.map { File("src/main/assets/$it").readText().replace("\r\n", "\n") }
    private val bytes = data.joinToString("\u000c").toByteArray()
    private val hash = Catalog.hash(bytes)
    private val index = "1 1800000000 $hash"

    @Test fun sameVersionSkipsPayload() {
        assertNull(Catalog.fetch(index, hash) { error("download desnecessário") })
    }

    @Test fun realCatalogLoadsAndRestores() {
        val fresh = Catalog.fetch(index, "") { bytes }!!
        assertEquals(1800000000L, fresh.time)
        assertTrue("snorlax" in fresh.dex.byId)
        assertEquals(hash, Catalog.restore(fresh.persist()).hash)
    }

    @Test fun changedRankingIsVisibleWithoutChangingTheOriginal() {
        val old = Catalog.bundled { File("src/main/assets/$it").readText() }
        val rows = data[0].lines().toMutableList()
        val fields = rows.first().split('\t').toMutableList()
        val score = if (fields[17] == "99.2") "90.2" else "99.2"
        fields[17] = score
        rows[0] = fields.joinToString("\t")
        val payload = (listOf(rows.joinToString("\n")) + data.drop(1)).joinToString("\u000c").toByteArray()
        val updated = Catalog.fetch("1 1800000000 ${Catalog.hash(payload)}", old.hash) { payload }!!
        assertEquals(score.toDouble(), updated.dex.all.first().score(League.GREAT), 0.0)
        assertNotEquals(updated.dex.all.first().score(League.GREAT), old.dex.all.first().score(League.GREAT))
    }

    @Test fun corruptDownloadRejected() {
        assertThrows(IllegalArgumentException::class.java) { Catalog.fetch(index, "") { bytes + 1 } }
    }

    @Test fun invalidFormatRejectedEvenWithMatchingHash() {
        for (broken in listOf(data.drop(1), data + "extra", data.map { it.replaceFirst("bulbasaur\t1", "bulbasaur\t0") },
                data.map { it.replaceFirst("ACID\t", "MISSING\t") })) {
            val b = broken.joinToString("\u000c").toByteArray()
            assertThrows(IllegalArgumentException::class.java) { Catalog.fetch("1 1800000000 ${Catalog.hash(b)}", "") { b } }
        }
    }

    @Test fun unknownSchemaAndRollbackRejected() {
        assertThrows(IllegalArgumentException::class.java) { Catalog.fetch("2 1800000000 $hash", "") { bytes } }
        assertThrows(IllegalArgumentException::class.java) { Catalog.fetch(index, "", 1800000001L) { bytes } }
    }

    @Test fun appUpdateOnlyForNewerBuild() {
        val line = "16 0.4.8 " + "a".repeat(40)
        assertNull(Release.newer(line, 16))
        assertNull(Release.newer(line, 17))
        assertEquals("0.4.8", Release.newer(line, 15)!!.name)
        assertThrows(IllegalArgumentException::class.java) { Release.newer("16 0.4.8 https://example.com", 15) }
    }
}
