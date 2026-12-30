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

/** A failed frame starts one retry window, not a new deadline on every tick. */
class IvRetry {
    private var start: Long? = null
    fun reset() { start = null }
    fun waiting(now: Long, complete: Boolean): Boolean {
        if (complete) { reset(); return false }
        val since = start ?: now.also { start = it }
        return now - since < 2000
    }
}

object Appraisal {
    /** A line of text and where its centre is, from 0 to 1. */
    data class Line(val text:String,val y:Float,val x:Float=.5f)
    // Places below hold for the game alone and for the whole screen, where the status bar pushes everything down.
    data class Track(val x:Int,val end:Int,val y:Int,val value:Int?)

    private val CP = Regex("""\b[PCR][CPG]\s*(\d{2,4})\b""",RegexOption.IGNORE_CASE)
    // The recognizer may see the slash as a straight letter and the last S as a 5.
    private val HP = Regex("""(?<!\d)(\d{1,3})\s*[/|Il!\\]\s*(\d{1,3})\s*([PH][S5P$])?(?![\d.,/])""",RegexOption.IGNORE_CASE)
    private val WORD = Regex("""\p{L}{2}""")
    private val COUNTER = Regex("""[\d\s/|Il.]+[PH]\S{0,2}""") // an HP line read badly
    private val TOLD = Regex("""pokemon(.{2,30}?)foipego""")
    private val CAUGHT = Regex("""(\d{2})/(\d{2})/(\d{4})""")
    /** Names of the types as the game writes them. */
    private val TYPES = mapOf("normal" to "normal","fogo" to "fire","agua" to "water","planta" to "grass","eletrico" to "electric",
        "gelo" to "ice","lutador" to "fighting","venenoso" to "poison","terrestre" to "ground","voador" to "flying",
        "psiquico" to "psychic","inseto" to "bug","pedra" to "rock","fantasma" to "ghost","dragao" to "dragon",
        "sombrio" to "dark","aco" to "steel","fada" to "fairy")

    /** Maximum HP. A line without "PS" only counts where the game shows it. */
    private fun health(line:Line):Int? {
        val m = HP.find(line.text) ?: return null
        if (m.groupValues[3].isEmpty() && line.y !in .40f.. .50f) return null
        val most = m.groupValues[2].toInt()
        return most.takeIf { it >= 10 && m.groupValues[1].toInt() <= it }
    }

    /**
     * The game sometimes draws its numbers without "PC", "/" and "PS": "449" on top and "82  82" under the name.
     * Then only the place says what they are, and the fit with the species and the IVs confirms it.
     */
    private fun bareCp(lines:List<Line>) = lines.filter { it.y in .02f.. .09f && it.x in .4f.. .6f }
        .map { it.text.trim() }.singleOrNull { t -> t.length in 2..4 && t.all(Char::isDigit) }
    private fun bareHp(lines:List<Line>):Line? {
        val row = lines.filter { it.y in .44f.. .485f && it.x in .4f.. .6f }.sortedBy { it.x }
        val text = row.joinToString(" ") { it.text.trim() }
        val pair = Regex("""(\d{2,3})\s+(\d{2,3})""").matchEntire(text)?.destructured?.let { (a,b) -> a to b }
            ?: text.takeIf { t -> t.length in listOf(4,6) && t.all(Char::isDigit) }?.let { it.take(it.length/2) to it.drop(it.length/2) }?.takeIf { it.first == it.second }
            ?: return null
        return Line("${pair.first}/${pair.second}",row[0].y).takeIf { health(it) != null }
    }

    private val repairedPc = Regex("""(?i)^P[CO0]\s*([0-9Il]{2,4})$""")
    fun parse(lines:List<Line>, bars:List<Int?>):Raw {
        val hp = lines.firstOrNull { health(it) != null } ?: bareHp(lines)
        // The name does not depend on the HP: without it, look where the game shows the name.
        val place = hp?.let { it.y-.129f..it.y-.008f } ?: .36f.. .445f
        val name = lines.filter { it.y in place && WORD.containsMatchIn(it.text) && it.text.length in 2..24 && HP.find(it.text) == null &&
            !COUNTER.matches(it.text) && flat(it.text) !in setOf("pokemonsortudo", "luckypokemon") }
            .maxByOrNull { it.y }?.text?.replace(Regex("""\s*[/\\|✎]$"""),"")?.trim()
        val iv = bars.filterNotNull().takeIf { bars.size == 3 && it.size == 3 }?.let { Ivs(it[0],it[1],it[2]) }
        // A repaired PC needs both other measurements. Dex.solve checks the full tuple before saving.
        val cp = lines.filter { it.y < .32 }.firstNotNullOfOrNull { CP.find(it.text)?.groupValues?.get(1) }
            ?: bareCp(lines) ?: if (hp != null && iv != null) lines.filter { it.y < .09f }.firstNotNullOfOrNull {
                repairedPc.matchEntire(it.text.trim())?.groupValues?.get(1)?.replace(Regex("[Il]", RegexOption.IGNORE_CASE), "1")
            } else null

        // "O Pokémon Snorlax foi pego em 27/12/2026 perto de ...": the place is never kept.
        val bottom = lines.filter { it.y > .8f }.sortedBy { it.y }.map { flat(it.text) }
        val told = TOLD.find(bottom.joinToString(""))?.groupValues?.get(1)
        val caught = bottom.firstNotNullOfOrNull { t -> CAUGHT.find(t)?.takeIf { told != null || "perto" in t || "pegoem" in t } }
            ?.let { "${it.groupValues[3]}-${it.groupValues[2]}-${it.groupValues[1]}" }
            ?.takeIf { runCatching { java.time.LocalDate.parse(it) }.isSuccess }

        val typeLines = lines.filter { it.y in .535f.. .59f && it.x in .3f.. .7f }
        val parts = typeLines.flatMap { it.text.split("/") }.map { Dex.normalize(it) }.filter { it.isNotEmpty() }
        val types = parts.mapNotNull { TYPES[it] }.toSet()
        // A single type is only certain when it is centred: otherwise the second one may be hidden.
        val all = types.isNotEmpty() && types.size == parts.size &&
            (types.size == 2 || typeLines.singleOrNull()?.let { abs(it.x-.5f) < .02f && "/" !in it.text } == true)
        val candies = lines.filter { it.y in .655f.. .71f }.sortedByDescending { it.x }.map { it.text.trim() }.filter { WORD.containsMatchIn(it) }
        return Raw(name,cp?.toIntOrNull(),hp?.let(::health),iv,Clues(told,caught,candies,types,all))
    }

    /** Lower case, without spaces or accents, but keeping the dates. */
    private fun flat(text:String) = text.split("/").joinToString("/") { Dex.normalize(it) }

    /** What was read, for finding out why a reading failed. The place where the Pokemon was caught is left out. */
    fun transcript(lines:List<Line>) = lines.sortedBy { it.y }.mapNotNull { line ->
        val t = flat(line.text)
        val shown = when {
            line.y <= .8f -> line.text
            CAUGHT.containsMatchIn(t) -> CAUGHT.find(t)!!.value+" •••"
            "pokemon" in t && "perto" !in t -> line.text
            else -> null
        }
        shown?.let { "%.3f  %s".format(java.util.Locale.ROOT,line.y,it) }
    }.joinToString("\n")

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
        if (matches.size <= 1) return matches.singleOrNull()?.map { it.value }.orEmpty()

        // A background stripe can look like a fourth bar. Only break a tie if one
        // whole triple has the two white dividers of the appraisal on several lines.
        fun segmented(row: Track): Boolean {
            val width = row.end - row.x + 1
            fun divider(y: Int, third: Int): Boolean {
                val center = row.x + width * third / 3
                return (center-3..center+3).any { x ->
                    val c = pixels[y*540+x]
                    // Adjacent orange pixels can tint a white divider after scaling.
                    (c shr 16 and 255) >= 240 && (c shr 8 and 255) >= 240 && (c and 255) >= 210
                }
            }
            return tracks.count { t ->
                t.y in row.y-2..row.y+6 && abs(t.x-row.x)<4 && abs(t.end-row.end)<4 &&
                    t.value == row.value && divider(t.y, 1) && divider(t.y, 2)
            } >= 3
        }
        val confirmed = rows.filter(::segmented).toSet()
        return matches.singleOrNull { triple -> triple.all { it in confirmed } }?.map { it.value }.orEmpty()
    }
}
