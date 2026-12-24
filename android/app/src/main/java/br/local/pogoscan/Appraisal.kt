package br.local.pogoscan

import kotlin.math.*

/**
 * Notices a swipe between two Pokemon with equal numbers: the bars disappear or fill up again,
 * something that never happens while the same Pokemon stays on the screen.
 */
class SwipeWatcher {
    private var full = 0
    var swiped = false
        private set
    fun see(bars: List<Int?>) {
        if (bars.size != 3) { if (full > 0) swiped = true }
        else if (null !in bars && bars.filterNotNull().sum() < full) swiped = true
    }
    /** A reading was accepted; start watching from it. */
    fun accept(ivs: Ivs?) { full = ivs?.total ?: 0; swiped = false }
}

object Appraisal {
    data class Line(val text:String,val y:Float)
    data class Track(val x:Int,val end:Int,val y:Int,val value:Int?)
    fun parse(lines:List<Line>, bars:List<Int?>):Raw {
        val cp = lines.filter { it.y < .32 }.firstNotNullOfOrNull {
            Regex("""(?:PC|CP)\s*(\d{2,4})\b""",RegexOption.IGNORE_CASE).find(it.text)?.groupValues?.get(1)
        }
        val hp = lines.firstOrNull { Regex("""\d+\s*/\s*\d+\s*(PS|HP)\b""", RegexOption.IGNORE_CASE).containsMatchIn(it.text) }
        val health = hp?.let { Regex("""/\s*(\d+)""").find(it.text)?.groupValues?.get(1) }
        val name = hp?.let { h -> lines.filter { h.y - it.y in .008f.. .129f && it.text.any(Char::isLetter) && it.text.length in 2..24 }
            .maxByOrNull { it.y }?.text }
        val iv = bars.filterNotNull().takeIf { bars.size == 3 && it.size == 3 }?.let { Ivs(it[0],it[1],it[2]) }
        return Raw(name,cp?.toIntOrNull(),health?.toIntOrNull(),iv)
    }

    /** Coarse picture of the name and HP area plus the bars, to notice a new Pokemon without OCR. */
    fun signature(pixels:IntArray, height:Int, bars:List<Int?>):BooleanArray {
        val cells = ArrayList<Boolean>()
        for (y in height*36/100 until height*50/100 step 4) for (x in 80 until 460 step 4) {
            val c = pixels[y*540+x]
            cells.add((c shr 16 and 255)+(c shr 8 and 255)+(c and 255) < 420)
        }
        for (v in bars) for (bit in 0..15) cells.add(bit < (v ?: 0))
        return cells.toBooleanArray()
    }

    fun similar(a:BooleanArray?, b:BooleanArray?):Boolean {
        if (a == null || b == null || a.size != b.size) return false
        val bars = 48
        for (i in a.size-bars until a.size) if (a[i] != b[i]) return false
        return a.indices.count { a[it] != b[it] } <= a.size/100
    }

    // Input scaled to 540 px wide. Detect three aligned, segmented tracks.
    fun bars(pixels:IntArray, height:Int):List<Int?> {
        val tracks = mutableListOf<Track>()
        for (y in height*45/100 until height*95/100) {
            var start = -1
            var end = 0
            var filled = 0
            var empty = 0
            var gaps = 0
            var reversed = 0
            for (x in 0..395) {
                val c = pixels[y*540+x]
                val r = c shr 16 and 255
                val g = c shr 8 and 255
                val b = c and 255
                val warm = r > 175 && r-g > 32 && r-b > 42 && g >= b-55
                val grey = r in 165..239 && abs(r-g)<14 && abs(r-b)<16
                if (warm || grey) {
                    if (start < 0) start = x else if (x-end > 1) gaps++
                    end = x
                    if (warm) {
                        filled++
                        if (empty > 3) reversed++
                    } else empty++
                } else if (start >= 0 && x-end > 6) {
                    val count = filled+empty
                    if (start in 8..155 && count in 115..290 && gaps <= 4 && reversed < 3 &&
                        (filled > 0 || gaps == 2)) {
                        val raw = filled*15.0/count
                        tracks.add(Track(start,end,y,raw.roundToInt().takeIf { abs(it-raw)<.34 }))
                    }
                    start = -1
                    filled = 0
                    empty = 0
                    gaps = 0
                    reversed = 0
                }
            }
        }
        val centers = tracks.filter { a -> tracks.count { abs(it.y-a.y)<=2 && abs(it.x-a.x)<4 &&
            abs(it.end-a.end)<4 && it.value==a.value } >= 4 }
        val rows = centers.fold(mutableListOf<Track>()) { list, t ->
            if (list.isEmpty() || t.y-list.last().y > 14) list.add(t)
            list
        }
        val matches = rows.windowed(3).filter { (a,b,c) ->
            b.y-a.y in 23..100 && abs(c.y-b.y-(b.y-a.y))<=6 &&
                listOf(b,c).all { abs(it.x-a.x)<6 && abs(it.end-a.end)<6 }
        }
        return matches.singleOrNull()?.map { it.value }.orEmpty()
    }
}
