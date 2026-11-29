package dev.eren.ajanda.gozlem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Depo sözleşmesi: iki uygulama da aynı davranır. */
abstract class DepoSozlesmesi {
    abstract fun yeni(): GozlemDeposu

    private val gece = an("2026-03-12T02:30") // UTC'de önceki gün (23:30)

    @Test
    fun ayniSatirIkinciKezYazilmaz() {
        val d = yeni()
        assertEquals(2, d.ekle(Defter.EKRAN, listOf(HamSatir(1000, "ea"), HamSatir(2000, "ek"))))
        assertEquals(1, d.ekle(Defter.EKRAN, listOf(HamSatir(2000, "ek"), HamSatir(3000, "ea"))))
        assertEquals(listOf(1000L, 2000L, 3000L), d.oku(Defter.EKRAN, 0, 10_000).map { it.anMs })
    }

    @Test
    fun aralikVeSiraUtcGunSinirindaDogru() {
        val d = yeni()
        d.ekle(Defter.ADIM, listOf(HamSatir(gece + 3_600_000, "b"), HamSatir(gece, "a"), HamSatir(gece - 86_400_000, "eski")))
        assertEquals(listOf("a", "b"), d.oku(Defter.ADIM, gece, gece + 7_200_000).map { it.govde })
        assertEquals(listOf("eski"), d.oku(Defter.ADIM, 0, gece).map { it.govde })
        assertEquals(gece - 86_400_000, d.ilkAn(Defter.ADIM))
        assertNull(d.ilkAn(Defter.SARJ))
        assertTrue(d.oku(Defter.ADIM, gece, gece).isEmpty())
    }

    @Test
    fun tabloKacisiVeBosTablo() {
        val d = yeni()
        d.tabloYaz("ekran-uygulamalar", mapOf("a\tb" to "satır\nsonu \\ ters"))
        assertEquals(mapOf("a\tb" to "satır\nsonu \\ ters"), d.tablo("ekran-uygulamalar"))
        d.tabloYaz("ekran-uygulamalar", emptyMap())
        assertTrue(d.tablo("ekran-uygulamalar").isEmpty())
    }

    @Test
    fun kaynakSilinceYalnizOnunVerisiGider() {
        val d = yeni()
        d.ekle(Defter.EKRAN, listOf(HamSatir(1, "ea")))
        d.ekle(Defter.IS, listOf(HamSatir(1, "b\tx")))
        d.tabloYaz("ekran-imlec", mapOf("son" to "5"))
        d.tabloYaz("ekran-uygulamalar", mapOf("p" to "q"))
        d.tabloYaz("gozlem-ayarlar", mapOf("ekran" to "0"))
        d.tabloYaz("ajanda-iz", mapOf("k" to "v"))
        val once = d.surum
        d.sil(Kaynak.EKRAN)
        assertTrue(d.surum > once)
        assertTrue(d.oku(Defter.EKRAN, 0, 100).isEmpty())
        assertTrue(d.tablo("ekran-imlec").isEmpty())
        assertTrue(d.tablo("ekran-uygulamalar").isEmpty())
        assertEquals(1, d.oku(Defter.IS, 0, 100).size)
        assertEquals(mapOf("ekran" to "0"), d.tablo("gozlem-ayarlar"))
        assertEquals(mapOf("k" to "v"), d.tablo("ajanda-iz"))
    }

    @Test
    fun budamaEskiGunleriSiler() {
        val d = yeni()
        d.ekle(Defter.SARJ, listOf(HamSatir(gece - 3 * 86_400_000L, "1"), HamSatir(gece, "0")))
        d.buda(gece - 86_400_000L)
        assertEquals(listOf("0"), d.oku(Defter.SARJ, 0, Long.MAX_VALUE / 4).map { it.govde })
        assertEquals(gece, d.ilkAn(Defter.SARJ))
    }
}

class BellekDeposuTest : DepoSozlesmesi() {
    override fun yeni(): GozlemDeposu = BellekGozlemDeposu()
}

class DosyaDeposuTest : DepoSozlesmesi() {
    @get:Rule
    val klasor = TemporaryFolder()

    override fun yeni(): GozlemDeposu = DosyaGozlemDeposu(File(klasor.root, "gozlem"))

    @Test
    fun yarimSatirAtlanirSonrakiYazimYeniSatirdanBaslar() {
        val kok = File(klasor.root, "gozlem")
        val d = DosyaGozlemDeposu(kok)
        d.ekle(Defter.EKRAN, listOf(HamSatir(1000, "ea")))
        val f = File(kok, "ekran/1970-01-01.tsv")
        f.appendText("20", Charsets.UTF_8) // süreç yazarken öldü
        d.ekle(Defter.EKRAN, listOf(HamSatir(3000, "ek")))
        assertEquals(listOf(1000L, 3000L), d.oku(Defter.EKRAN, 0, 10_000).map { it.anMs })
        assertTrue(f.readText().endsWith("3000\tek\n"))
    }

    @Test
    fun yenidenAcilincaVeriDurur() {
        val kok = File(klasor.root, "gozlem")
        DosyaGozlemDeposu(kok).apply {
            ekle(Defter.ADIM, listOf(HamSatir(5, "1\t2\t-")))
            tabloYaz("adim-imlec", mapOf("ilk" to "5"))
        }
        val d = DosyaGozlemDeposu(kok)
        assertEquals(1, d.oku(Defter.ADIM, 0, 10).size)
        assertEquals("5", d.tablo("adim-imlec")["ilk"])
        assertEquals(0, d.ekle(Defter.ADIM, listOf(HamSatir(5, "1\t2\t-"))))
    }
}
