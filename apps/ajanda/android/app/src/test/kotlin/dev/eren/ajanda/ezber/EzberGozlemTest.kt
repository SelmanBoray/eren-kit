package dev.eren.ajanda.ezber

import dev.eren.ajanda.gozlem.BellekGozlemDeposu
import dev.eren.ajanda.gozlem.Defter
import dev.eren.ajanda.gozlem.DosyaGozlemDeposu
import dev.eren.ajanda.gozlem.GozlemDeposu
import dev.eren.ajanda.gozlem.HamSatir
import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekMedya
import dev.eren.ajanda.gozlem.OrnekSenaryo
import dev.eren.ajanda.gozlem.TsvKacis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate

/** Gözlem motorundan girdi, "Unut"un gözlemdeki ham verisi ve deponun satır ayıklaması. */
class EzberGozlemTest {
    @get:Rule
    val klasor = TemporaryFolder()

    private fun ayiklamaDene(d: GozlemDeposu) {
        d.ekle(Defter.MEDYA_AD, listOf(HamSatir(1_000, "a\tx"), HamSatir(2_000, "b\ty"), HamSatir(90_000_000, "a\tz")))
        val surum = d.surum
        val yerel = d.yerelSurum
        val uzak = d.uzakSurum
        assertEquals(0, d.ayikla(Defter.MEDYA_AD) { false })
        assertEquals(surum, d.surum)
        assertEquals(2, d.ayikla(Defter.MEDYA_AD) { it.govde.startsWith("a\t") })
        assertTrue(d.surum > surum)
        // Telefon defteri: yerel sürüm ilerler (motor önbelleği bununla bayatlar), uzak sürüm yerinde.
        assertTrue(d.yerelSurum > yerel)
        assertEquals(uzak, d.uzakSurum)
        // Uzak defter: yerel sürüm yerinde, uzak değişim silinen satırların anlarını kapsar.
        d.ekle(Defter.PC, listOf(HamSatir(5_000, "p"), HamSatir(7_000, "q"), HamSatir(9_000, "r")))
        val yerel2 = d.yerelSurum
        val uzak2 = d.uzakSurum
        assertEquals(2, d.ayikla(Defter.PC) { it.govde != "r" })
        assertEquals(yerel2, d.yerelSurum)
        val degisim = d.uzakDegisimler(uzak2)!!.single()
        assertTrue(degisim.basMs <= 5_000 && degisim.bitMs > 7_000)
        assertEquals(listOf(HamSatir(2_000, "b\ty")), d.oku(Defter.MEDYA_AD, 0, Long.MAX_VALUE))
        // Silinen satır yeniden yazılabilir (yinelenme denetimi onu unutmuştur).
        assertEquals(1, d.ekle(Defter.MEDYA_AD, listOf(HamSatir(1_000, "a\tx"))))
        assertEquals(1, d.ayikla(Defter.MEDYA_AD) { it.anMs == 2_000L })
        assertEquals(1_000L, d.ilkAn(Defter.MEDYA_AD))
    }

    @Test
    fun depoSatirAyiklar() {
        ayiklamaDene(BellekGozlemDeposu())
        ayiklamaDene(DosyaGozlemDeposu(File(klasor.root, "gozlem")))
    }

    @Test
    fun medyaAdiUnutulur() {
        val motor = OrnekGozlem.motor(OrnekSenaryo.DOLU, medya = OrnekMedya.DOLU)
        val adlar = motor.depo.oku(Defter.MEDYA_AD, 0, Long.MAX_VALUE)
        val olaylar = motor.depo.oku(Defter.MEDYA, 0, Long.MAX_VALUE).size
        fun sutun(s: HamSatir, i: Int) = s.govde.split('\t').getOrNull(i)?.let(TsvKacis::coz).orEmpty()
        val sanatci = adlar.map { sutun(it, 2) }.first { it.isNotEmpty() }
        val oturumlar = adlar.filter { sutun(it, 2) == sanatci }.map { sutun(it, 0) }.toSet()
        val beklenen = adlar.count { sutun(it, 0) in oturumlar }
        assertTrue(beklenen > 0 && beklenen < adlar.size)

        val ham = EzberGozlem.HamVeri { motor }
        assertEquals(0, ham.nesneVerisi(MaddeTuru.RITIM_UYANMA, sanatci, sil = true))
        assertEquals(beklenen, ham.nesneVerisi(MaddeTuru.ILGI_MEDYA, sanatci.uppercase(), sil = false))
        assertEquals(adlar.size, motor.depo.oku(Defter.MEDYA_AD, 0, Long.MAX_VALUE).size)
        assertEquals(beklenen, ham.nesneVerisi(MaddeTuru.ILGI_MEDYA, " $sanatci ", sil = true))
        val kalan = motor.depo.oku(Defter.MEDYA_AD, 0, Long.MAX_VALUE)
        assertEquals(adlar.size - beklenen, kalan.size)
        assertTrue(kalan.none { sutun(it, 0) in oturumlar })
        // Ne zaman çaldığı (ad taşımayan olaylar) kalır; Kulis'in gün hesabı adsız oturumla sürer.
        assertEquals(olaylar, motor.depo.oku(Defter.MEDYA, 0, Long.MAX_VALUE).size)
        assertTrue(motor.gecmis().isNotEmpty())
        assertEquals(0, ham.nesneVerisi(MaddeTuru.ILGI_MEDYA, sanatci, sil = true))
    }

    @Test
    fun ornekGozlemdenGirdi() {
        for (senaryo in OrnekSenaryo.entries) {
            val motor = OrnekGozlem.motor(senaryo, medya = OrnekMedya.DOLU)
            val g = EzberGozlem.girdi(motor)
            assertEquals(LocalDate.of(2026, 3, 12), g.bugun)
            assertTrue(g.gunler.isNotEmpty())
            assertEquals(g.gunler.sortedBy { it.tarih }, g.gunler)
            assertTrue(g.gunler.last().let { it.tarih == g.bugun && !it.tamamlandi })
            // Gözlenmeyen kaynağın ölçümü yazılmaz.
            for (gun in g.gunler) {
                if (!gun.gozlendi(dev.eren.ajanda.gozlem.Kaynak.EKRAN) && (gun.kapsam[dev.eren.ajanda.gozlem.Kaynak.EKRAN] ?: 0.0) < EzberHesabi.GOZLENEN_ORAN) {
                    assertNull(gun.olcumler["ekran"])
                }
            }
            val k = EzberMotoru(BellekGozlemDeposu(), { g }, { g.kaynakBasi }, { OrnekGozlem.VARSAYILAN_SIMDI }, EzberGozlem.HamVeri { motor })
            val d = k.hesapla()
            for (m in d.maddeler + d.eskiler) {
                for (t in listOf(m.cumle, m.altSatir)) assertNull("$senaryo: $t", EzberSesi.yasakliSozVar(t))
                assertTrue(m.cumle.isNotEmpty())
            }
            if (senaryo == OrnekSenaryo.DOLU) {
                assertTrue(g.gunler.any { it.ilkDokunusDk != null && it.olcumler.containsKey("ekran") })
                assertTrue(d.maddeler.isNotEmpty())
            }
        }
    }
}
