package br.local.pogoscan

import org.junit.Assert.*
import org.junit.Test

class AppraisalTest {
    private fun sample(ivs:List<Int>,color:Int=0xffa442):IntArray {
        val pixels=IntArray(540*1170) { 0xffffff }
        ivs.forEachIndexed { i, value ->
            for (y in 780+i*52..788+i*52) for (x in 0 until 180) {
                val pos=y*540+45+x+x/60*3
                pixels[pos]=if (x < value*12) color else 0xdedede
            }
        }
        return pixels
    }
    @Test fun fullRange() {
        for (i in 0..15) {
            val ivs=listOf(i,15-i,0)
            assertEquals(ivs,Appraisal.bars(sample(ivs),1170))
        }
    }
    @Test fun fourthStripeBelowStatsDoesNotHideTheThreeBars() {
        val ivs = listOf(2, 11, 9)
        val pixels = sample(ivs)
        // An unrelated orange/grey edge aligns with the panel but has different gaps.
        for (y in 931..935) for (x in 0..185) {
            if (x !in 65..68 && x != 137 && x != 174)
                pixels[y*540+45+x] = if (x < 136) 0xffa442 else 0xdedede
        }
        assertEquals(ivs, Appraisal.bars(pixels, 1170))
        // Resampling next to orange pixels can tint the separators.
        for (y in 832..840) for (x in listOf(105,106,107,168,169,170))
            pixels[y*540+x] = 0xfff5dc
        assertEquals(ivs, Appraisal.bars(pixels, 1170))
    }

    @Test fun twoPlausibleTriplesStayAmbiguous() {
        assertTrue(Appraisal.bars(sample(listOf(2,11,9,11)),1170).isEmpty())
        val pixels = sample(listOf(2,11,9,11))
        for (y in 780..945) for (x in 45..230) {
            if (pixels[y*540+x] == 0xffffff && (y-780)%52 <= 8) pixels[y*540+x] = 0xdedede
        }
        assertTrue(Appraisal.bars(pixels,1170).isEmpty())
    }

    @Test fun rejectPartial() {
        assertTrue(Appraisal.bars(sample(listOf(1,2)),1170).isEmpty())
        assertTrue(Appraisal.bars(sample(listOf(15,15,15),0x0022ee),1170).isEmpty())
        assertTrue(Appraisal.bars(IntArray(540*1170),1170).isEmpty())
    }
    @Test fun portuguese() {
        val lines=listOf(Appraisal.Line("PC 1234",.09f), Appraisal.Line("Fofinho",.37f), Appraisal.Line("98/120 PS",.42f))
        assertEquals(Raw("Fofinho",1234,120,Ivs(15,15,15)),Appraisal.parse(lines,listOf(15,15,15)))
    }
    @Test fun uncertain() {
        assertNull(Appraisal.parse(emptyList(), listOf(15,null,15)).ivs)
    }
    @Test fun signatureNoticesBars() {
        val pixels=sample(listOf(1,2,3))
        val a=Appraisal.signature(pixels,1170,listOf(1,2,3))
        assertTrue(Appraisal.similar(a,Appraisal.signature(pixels,1170,listOf(1,2,3))))
        assertFalse(Appraisal.similar(a,Appraisal.signature(pixels,1170,listOf(1,2,4))))
        assertFalse(Appraisal.similar(a,null))
    }
}
