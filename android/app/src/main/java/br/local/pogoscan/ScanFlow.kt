package br.local.pogoscan

import kotlin.math.*

/** A form is never learned globally: two compatible records require a decision. */
fun Identified.onlySavedOption(rows: List<Scan>): Scan? {
    if (species != null || options.size < 2 || !raw.complete) return null
    return rows.singleOrNull { c ->
        c.cp == raw.cp && c.hp == raw.hp && c.ivs == raw.ivs &&
            (c.caught == null || raw.clues.caught == null || raw.clues.caught == c.caught) &&
            options.any { it.id == c.species }
    }
}

fun Scan.dateConflicts(rows: List<Scan>): List<Scan> {
    if (caught == null) return emptyList()
    val known = rows.filter { it.species == species && it.cp == cp && it.hp == hp && it.ivs == ivs && it.caught != null }
    return if (known.any { it.caught == caught }) emptyList() else known
}

fun Dex.manualReading(original: Raw, target: Species, numbers: List<Int?>): Identified? {
    if (numbers.size != 5 || null in numbers || target.mega) return null
    val (pc, hp, a, d, h) = numbers.filterNotNull()
    if (pc !in 10..9999 || hp !in 10..999 || a !in 0..15 || d !in 0..15 || h !in 0..15) return null
    val iv = Ivs(a,d,h)
    val levels = fit(target,pc,hp,iv)
    if (levels.isEmpty()) return null
    return Identified(target, levels, emptyList(), null, original.copy(cp=pc,hp=hp,ivs=iv))
}

enum class ArcState(val label: String) {
    CONFIRMED("confirmado"), CALCULATED("calculado"), DIVERGENT("divergente")
}

object LevelArc {
    fun angle(dex: Dex, level: Double, limit: Int): Double {
        val first = dex.row(1.0).cpm
        return (180 * (dex.row(level).cpm - first) / (dex.row(limit.coerceIn(10,50).toDouble()).cpm-first)).coerceIn(0.0,180.0)
    }
    fun state(expected: Double, measured: Double?) = when {
        measured == null -> ArcState.CALCULATED
        abs(measured-expected) <= 2 -> ArcState.CONFIRMED
        else -> ArcState.DIVERGENT
    }
    fun point(width: Int, angle: Double, shift: Double = 0.0): Pair<Double,Double> {
        val radians = Math.toRadians(angle)
        val r = width * 439.0 / 1080 + shift
        return width * .5 - r * cos(radians) to width * .55 - r * sin(radians)
    }

    // Look for a small isolated white disc. A white arc alone, a bright background
    // and competing dots must never be reported as confirmation of the level.
    fun detect(pixels: IntArray, height: Int): Double? {
        if (height < 310 || pixels.size < height*540) return null
        fun white(angle: Double, offset: Double): Boolean {
            val (x,y) = point(540,angle,offset)
            val c = pixels[y.roundToInt()*540+x.roundToInt()]
            return (c shr 16 and 255) >= 236 && (c shr 8 and 255) >= 236 && (c and 255) >= 236
        }
        val candidates = (0..360).filter { step ->
            val a = step * .5
            white(a,0.0) && white(a,3.0) && white(a,-3.0) &&
                !white(a,8.0) && !white(a,-8.0) &&
                !white(a+3,3.0) && !white(a-3,3.0)
        }
        if (candidates.size < 2 || candidates.last()-candidates.first() > 7) return null
        return candidates.average() * .5
    }
}
