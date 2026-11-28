package dev.eren.ajanda.gozlem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** İçgörüler: az veriyle iddia yok, belirgin örüntü bulunur, örüntüsüz veride hiçbir şey söylenmez. */
class IcgoruTest {
    private val ilk = LocalDate.of(2026, 2, 1)

    @Test
    fun azVeriyleOgreniyor() {
        val d = Icgoruler.hesapla((0..9).map { ozet(ilk.plusDays(it.toLong()), ilkElAlma = "07:00", bitenIs = 3) })
        val o = d.ogreniyor!!
        assertEquals(10, o.eldekiGun)
        assertEquals(4, o.kalanGun)
        assertTrue(d.icgoruler.isEmpty())
        assertEquals("Seni tanımaya çalışıyorum: 10 günlük veri var, ilk örüntüler için 4 gün daha gerekiyor.", d.metin)
        assertEquals(10, d.adaylar.first { it.anahtar == "ilk_el_alma__biten" }.eldekiGun)
        // Bitmemiş gün sayılmaz.
        val bugunlu = (0..13).map { ozet(ilk.plusDays(it.toLong()), tamamlandi = it < 13, bitenIs = 2) }
        assertEquals(13, Icgoruler.hesapla(bugunlu).ogreniyor!!.eldekiGun)
        assertEquals(0, Icgoruler.hesapla(emptyList()).ogreniyor!!.eldekiGun)
    }

    @Test
    fun belirginOruntuBulunur() {
        // Geç başlanan günlerde 5-6 iş, erken başlananlarda 1-2 iş (uydurma).
        val gunler = (0 until 30).map { i ->
            val gec = i % 2 == 0
            ozet(ilk.plusDays(i.toLong()), ilkElAlma = if (gec) "08:${10 + i % 20}" else "06:${30 + i % 20}", bitenIs = if (gec) 5 + i % 3 % 2 else 1 + i % 3 % 2)
        }
        val d = Icgoruler.hesapla(gunler)
        assertNull(d.ogreniyor)
        val i = d.icgoruler.first { it.anahtar == "ilk_el_alma__biten" }
        assertTrue(i.yuksekOrtalama > i.dusukOrtalama + 3)
        assertEquals(15, i.yuksekGrup)
        assertEquals(15, i.dusukGrup)
        assertEquals(IcgoruGucu.GUCLU, i.guc)
        assertTrue(i.metin, i.metin.startsWith("Telefonu sabah "))
        assertTrue(i.metin, i.metin.contains("sonra ilk kez eline aldığın günlerde ortalama 5,"))
        assertEquals("30 güne dayanıyor (15 geç, 15 erken başlayan gün).", i.dayanak)
        assertTrue(d.metin.startsWith("30 günlük veriden"))
        // Belirlenimci: aynı veri aynı sonucu verir.
        assertEquals(i, Icgoruler.hesapla(gunler).icgoruler.first { it.anahtar == "ilk_el_alma__biten" })
    }

    @Test
    fun oruntuYoksaSoylenmez() {
        val gunler = (0 until 30).map { i -> ozet(ilk.plusDays(i.toLong()), ilkElAlma = if (i % 2 == 0) "08:30" else "06:45", bitenIs = 2 + i % 3, ekranDk = 100 + (i * 37) % 90) }
        val d = Icgoruler.hesapla(gunler)
        assertNull(d.ogreniyor)
        assertTrue(d.icgoruler.none { it.anahtar == "ilk_el_alma__biten" })
        if (d.icgoruler.isEmpty()) assertEquals("30 günlük veriye baktım; şansla açıklanamayacak bir örüntü henüz yok. İzlemeye devam ediyorum.", d.metin)
    }

    @Test
    fun grupKucukseSinanmaz() {
        // Medyanın üstünde yalnız 3 gün: aday sınanmaz.
        val gunler = (0 until 20).map { i -> ozet(ilk.plusDays(i.toLong()), ilkElAlma = if (i < 3) "09:00" else "07:00", bitenIs = if (i < 3) 9 else 1) }
        assertTrue(Icgoruler.hesapla(gunler).icgoruler.none { it.anahtar == "ilk_el_alma__biten" })
    }

    @Test
    fun ertesiGunKaymasi() {
        // Gece geç bırakılan günün ertesinde az iş (kayma 1).
        val gunler = (0 until 30).map { i ->
            val o = ozet(ilk.plusDays(i.toLong()), bitenIs = if ((i - 1) % 2 == 0) 1 else 5)
            val son = if (i % 2 == 0) "01:30" else "23:00"
            val sonAn = if (i % 2 == 0) java.time.ZonedDateTime.of(o.tarih.plusDays(1), java.time.LocalTime.parse(son), IST)
            else java.time.ZonedDateTime.of(o.tarih, java.time.LocalTime.parse(son), IST)
            o.copy(sonKullanim = sonAn)
        }
        val i = Icgoruler.hesapla(gunler).icgoruler.firstOrNull { it.anahtar == "gece__ertesi_biten" }
        assertNotNull(i)
        assertTrue(i!!.yuksekOrtalama < i.dusukOrtalama)
        assertTrue(i.metin, i.metin.startsWith("Telefonu gece "))
    }

    @Test
    fun permutasyonSinamasiSinirlari() {
        val p = Icgoruler.permutasyonP(List(10) { 5.0 }, List(10) { 1.0 }, 1)
        assertTrue(p < 0.01)
        assertEquals(1.0, Icgoruler.permutasyonP(List(10) { 2.0 }, List(10) { 2.0 }, 1), 1e-9)
        assertEquals(2.5, Icgoruler.medyan(listOf(1.0, 2.0, 3.0, 4.0)), 1e-9)
    }
}
