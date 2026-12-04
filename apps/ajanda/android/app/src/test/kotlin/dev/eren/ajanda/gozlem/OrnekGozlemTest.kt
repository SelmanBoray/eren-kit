package dev.eren.ajanda.gozlem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Örnek veri: her senaryo kurulur ve arayüzün göstereceği durumu verir. */
class OrnekGozlemTest {
    @Test
    fun doluSenaryo() {
        val k = OrnekGozlem.kulis(OrnekSenaryo.DOLU)
        val b = k.bugun
        assertTrue(b.halka.ekranDilimleri.isNotEmpty())
        assertTrue(b.halka.elAlmalar.isNotEmpty())
        assertTrue((b.ozet.adim ?: 0) > 0)
        assertNotNull(b.ozet.uyku)
        assertNotNull(b.plan)
        assertTrue(b.anlati.paragraflar.isNotEmpty())
        assertFalse(b.anlati.metin.contains("null"))
        assertEquals(7, k.hafta.gunler.size)
        assertTrue(k.rekorlar.isNotEmpty())
        assertNull(k.icgoruler.ogreniyor)
        assertTrue(k.icgoruler.metin, k.icgoruler.icgoruler.isNotEmpty())
        // Çalan medya varsayılan örnekte yoktur (OrnekMedya.YOK): öteki dört kaynak çalışır.
        assertTrue(k.kaynaklar.filter { it.kaynak != Kaynak.MEDYA && it.kaynak != Kaynak.BILDIRIM }.all { it.calisiyor })
        // Bildirim sayıları örnekte yoktur (okuyucusuz yapı): satırı çizilmez.
        assertEquals(IzinDurumu.CIHAZDA_YOK, k.kaynaklar.first { it.kaynak == Kaynak.BILDIRIM }.izin)
        assertEquals(IzinDurumu.CIHAZDA_YOK, k.kaynaklar.first { it.kaynak == Kaynak.MEDYA }.izin)
        // Halkanın her dakikası cevaplanır.
        for (dk in 0 until 24 * 60 step 7) {
            val c = b.halka.neYapiyordu(b.halka.dakikadanAn(dk))
            assertTrue(c.baslik.isNotBlank())
        }
    }

    @Test
    fun izinYok() {
        val k = OrnekGozlem.kulis(OrnekSenaryo.IZIN_YOK)
        assertNull(k.bugun.ozet.ekranDk)
        assertNull(k.bugun.ozet.adim)
        assertNotNull(k.bugun.plan)
        val durum = k.kaynaklar.associateBy { it.kaynak }
        assertEquals(IzinDurumu.YOK, durum.getValue(Kaynak.EKRAN).izin)
        assertEquals(IzinDurumu.YOK, durum.getValue(Kaynak.ADIM).izin)
        assertTrue(durum.getValue(Kaynak.AJANDA).calisiyor)
    }

    @Test
    fun ogreniyor() {
        val k = OrnekGozlem.kulis(OrnekSenaryo.OGRENIYOR)
        val o = k.icgoruler.ogreniyor!!
        assertEquals(5, o.eldekiGun)
        assertEquals(9, o.kalanGun)
        assertEquals("Suflör ezberliyor: beş günlük veri var, ilk notlar için dokuz gün daha gerekiyor.", k.icgoruler.metin)
    }

    @Test
    fun bosVeSakinGun() {
        val bos = OrnekGozlem.kulis(OrnekSenaryo.BOS_GUN)
        assertTrue(bos.bugun.ozet.bos)
        assertNull(bos.bugun.plan)
        assertFalse(bos.hafta.gunler.first().bos)
        val sakin = OrnekGozlem.kulis(OrnekSenaryo.SAKIN_GUN)
        assertEquals(0, sakin.bugun.plan!!.planli)
        assertFalse(sakin.bugun.ozet.bos)
    }

    @Test
    fun yeniKurulum() {
        val m = OrnekGozlem.motor(OrnekSenaryo.YENI)
        val k = m.kulis()
        assertTrue(m.gecmis().isEmpty())
        assertEquals(0, k.icgoruler.ogreniyor!!.eldekiGun)
        assertEquals(2, k.bugun.plan!!.planli)
        assertTrue(k.seriler.all { it.guncel == 0 })
        // Örnek motorda toplama da çalışır ve zararsızdır.
        m.topla()
        assertEquals(2, m.gun().plan!!.planli)
    }
}
