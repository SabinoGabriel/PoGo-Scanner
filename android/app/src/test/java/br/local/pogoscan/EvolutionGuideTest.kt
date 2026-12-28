package br.local.pogoscan

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class EvolutionGuideTest {
    private val dex = catalog.dex
    private fun guide(id: String, iv: Ivs? = null, shadow: Boolean = false) =
        EvolutionGuide.describe(dex, dex.byId.getValue(id), iv, shadow)

    @Test fun tradeUsesRealCostAndNeverOffersShadowTrade() {
        assertTrue("100 doces" in guide("kadabra"))
        assertTrue("200 doces" in guide("gurdurr"))
        assertTrue("0 doces" in guide("pumpkaboo_large"))
        assertTrue("mudam" in guide("graveler_alolan"))
        assertFalse("ou 0 doces" in guide("machoke", shadow = true))
        assertTrue("não podem ser trocados" in guide("machoke", shadow = true))
    }

    @Test fun tyrogueLimitsPossibleOutcomesAndExplainsTies() {
        val one = guide("tyrogue", Ivs(2, 15, 12))
        assertTrue("Hitmonchan" in one && "Hitmonlee" !in one && "Hitmontop" !in one)
        val tied = guide("tyrogue", Ivs(15, 2, 15))
        assertTrue("Hitmonlee" in tied && "Hitmontop" in tied && "Hitmonchan" !in tied && "empate" in tied)
        assertEquals(3, EvolutionGuide.paths(dex.byId.getValue("tyrogue"), Ivs(0, 0, 0)).size)
    }

    @Test fun conditionsAreSpecificToEachFormAndTarget() {
        assertTrue("7 km" in guide("sneasel_hisuian") && "Sinnoh" !in guide("sneasel_hisuian"))
        assertTrue("Sinnoh" in guide("sneasel") && "7 km" !in guide("sneasel"))
        assertTrue("Psíquico" in guide("slowpoke_galarian") && "Veneno" in guide("slowpoke_galarian"))
        assertFalse("Psíquico" in guide("slowpoke"))
        assertTrue("10 reides" in guide("yamask_galarian") && "10 reides" !in guide("yamask"))
        assertTrue("fêmea" in guide("snorunt") && "macho" in guide("kirlia"))
        assertEquals(2, EvolutionGuide.paths(dex.byId.getValue("lechonk"), null).size)
    }

    @Test fun allEightEeveeOptionsAndSpecialCases() {
        val eevee = guide("eevee")
        for (word in listOf("10 km", "70 corações", "Glacial", "Musgoso", "noite", "dia", "aleatório")) assertTrue(word, word in eevee)
        assertTrue("chuva" in guide("sliggoo"))
        assertTrue("lua cheia" in guide("ursaring"))
        assertTrue("Meteorito" in guide("rayquaza"))
        assertTrue("200 células" in guide("zygarde"))
        assertTrue("50 células" in guide("zygarde_10"))
        assertTrue("cabeça para baixo" in guide("inkay"))
        assertTrue("aleatório" in guide("wurmple"))
    }

    companion object {
        private val catalog = Catalog.bundled { File("src/main/assets/$it").readText() }
    }
}
