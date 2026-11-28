package dev.eren.ajanda.ekran.sahne.kulis

import dev.eren.ajanda.gozlem.GunGorunumu
import dev.eren.ajanda.gozlem.GunOzeti
import dev.eren.ajanda.gozlem.HaftaGorunumu
import dev.eren.ajanda.gozlem.IzinDurumu
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.KulisOzeti
import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekSenaryo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZonedDateTime

/** Motordan arayüz modeline eşleme (§13), durumlar (§6), kenar notu (§10.4), afişin yeri (§5.10). */
class KulisEsleyiciTest {
    private fun kaynak(s: OrnekSenaryo, simdi: ZonedDateTime = OrnekGozlem.VARSAYILAN_SIMDI) =
        MotorKulisKaynagi(OrnekGozlem.motor(s, simdi), toplasin = false)

    private fun sayfalar(s: OrnekSenaryo, simdi: ZonedDateTime = OrnekGozlem.VARSAYILAN_SIMDI): KulisSayfalari {
        val h = KulisEsleyici.yukle(kaynak(s, simdi))
        assertTrue("$s: $h", h is KulisHali.Hazir)
        return (h as KulisHali.Hazir).sayfalar
    }

    @Test
    fun doluGunSonSayfaBugunVeEnCok14Gun() {
        val s = sayfalar(OrnekSenaryo.DOLU)
        val bugun = OrnekGozlem.VARSAYILAN_SIMDI.toLocalDate()
        assertEquals(bugun, s.bugun.tarih)
        assertTrue(s.bugun.bugunMu)
        assertTrue(s.gunler.size in 2..KulisEsleyici.GUN_SAYISI)
        assertEquals(s.gunler.map { it.tarih }.sorted(), s.gunler.map { it.tarih })
        assertTrue(s.gunler.all { !it.tarih.isBefore(bugun.minusDays(13)) })
        assertEquals(GunDurumu.DOLU, s.bugun.durum)
        assertEquals(OrnekGozlem.kulis(OrnekSenaryo.DOLU).bugun.anlati.baslik, s.bugun.baslik)
        assertTrue(s.bugun.hikaye.degerler.isNotEmpty())
        assertFalse("21:30: gün sürüyor notu yok", s.bugun.gunSuruyor)
        assertEquals(KaynakHali.ACIK, s.kaynaklar.kullanim)
        assertEquals(s.sayfa(null), s.gunler.lastIndex)
        assertEquals(s.sayfa(bugun.minusDays(1)), s.gunler.indexOfFirst { it.tarih == bugun.minusDays(1) }.let { if (it < 0) s.gunler.lastIndex else it })
    }

    @Test
    fun ondokuzdanOnceGunSuruyor() {
        val s = sayfalar(OrnekSenaryo.DOLU, OrnekGozlem.VARSAYILAN_SIMDI.withHour(15))
        assertTrue(s.bugun.gunSuruyor)
        assertFalse(s.gunler.first().gunSuruyor)
    }

    @Test
    fun izinYokHataDegilGunDurumu() {
        val s = sayfalar(OrnekSenaryo.IZIN_YOK)
        assertEquals(KaynakHali.IZIN_YOK, s.kaynaklar.kullanim)
        assertTrue(s.gunler.all { it.durum == GunDurumu.IZIN_YOK })
        assertNull(s.bugun.kocanlar.ekranDk)
    }

    @Test
    fun ogreniyorSayfalardaDurur() {
        val s = sayfalar(OrnekSenaryo.OGRENIYOR)
        val o = s.ogrenme
        assertNotNull(o)
        assertTrue(o!!.kalanGun > 0)
        assertNull(sayfalar(OrnekSenaryo.DOLU).ogrenme)
    }

    @Test
    fun bosGunAzVeriBasligiVeTekCumle() {
        val s = sayfalar(OrnekSenaryo.BOS_GUN)
        assertEquals(GunDurumu.AZ_VERI, s.bugun.durum)
        assertEquals("Kulise bugün pek bir şey düşmedi.", s.bugun.baslik)
        assertEquals(1, s.bugun.hikaye.paragraflar.size)
        assertNull(s.bugun.kenarNotu)
    }

    @Test
    fun yeniKurulumdaYalnizBugun() {
        val s = sayfalar(OrnekSenaryo.YENI)
        assertEquals(1, s.gunler.size)
    }

    @Test
    fun okumaAtarsaOkumaHatasi() {
        val bozuk = object : KulisKaynagi {
            override fun ozet(): KulisOzeti = error("disk")
            override fun gun(tarih: LocalDate): GunGorunumu = error("disk")
            override fun hafta(gun: LocalDate): HaftaGorunumu = error("disk")
            override fun gecmis(): List<GunOzeti> = error("disk")
        }
        assertEquals(KulisHali.Hata(HataTuru.OKUMA), KulisEsleyici.yukle(bozuk))
    }

    @Test
    fun izinSonradanKalkincaIzinHatasi() {
        val ic = kaynak(OrnekSenaryo.DOLU)
        val kalkan = object : KulisKaynagi by ic {
            override fun ozet(): KulisOzeti = ic.ozet().let { o ->
                o.copy(kaynaklar = o.kaynaklar.map { if (it.kaynak == Kaynak.EKRAN) it.copy(izin = IzinDurumu.YOK) else it })
            }
        }
        assertEquals(KulisHali.Hata(HataTuru.IZIN), KulisEsleyici.yukle(kalkan))
    }

    @Test
    fun afisPazarAksamiVePazartesiUstte() {
        val ozet = OrnekGozlem.kulis(OrnekSenaryo.DOLU)
        val h = ozet.hafta
        val pazar = ZonedDateTime.of(h.bitis, java.time.LocalTime.of(19, 30), OrnekGozlem.DILIM)
        assertTrue(KulisEsleyici.afis(h, pazar)!!.ustte)
        assertFalse(KulisEsleyici.afis(h, pazar.withHour(18))!!.ustte)
        assertTrue(KulisEsleyici.afis(h, pazar.plusDays(1).withHour(10))!!.ustte)
        assertFalse(KulisEsleyici.afis(h, OrnekGozlem.VARSAYILAN_SIMDI)!!.ustte)
        assertTrue(KulisEsleyici.afis(h, pazar)!!.gorselNo in 1..7)
        assertEquals(h.ad.ad, KulisEsleyici.afis(h, pazar)!!.ad)
    }

    @Test
    fun kadroVePlanEslenir() {
        val s = sayfalar(OrnekSenaryo.DOLU)
        val g = s.bugun
        val o = g.gorunum.ozet
        assertEquals(o.enCokUygulamalar.filter { it.tur.sayilir }.take(5).map { it.paket }, g.kadro.map { it.paket })
        assertTrue(g.kadro.all { it.oturum >= 1 })
        assertEquals(g.gorunum.plan?.satirlar?.size, g.plan?.size)
        g.plan?.zip(g.gorunum.plan!!.satirlar)?.forEach { (m, s) ->
            assertEquals(s.planSaati?.let { it.hour * 60 + it.minute }, m.planDk)
        }
        assertEquals(o.ekranDk, g.kocanlar.ekranDk)
        assertEquals(o.adim, g.kocanlar.adim)
    }

    @Test
    fun ilkCumle() {
        assertEquals("Bir. ", KulisEsleyici.ilkCumle("Bir. İki.")?.plus(" "))
        assertEquals("Gün boyu 8.432 adım attın.", KulisEsleyici.ilkCumle("Gün boyu 8.432 adım attın. Sonra."))
        assertNull(KulisEsleyici.ilkCumle(null))
    }

    /** Örnek verinin dökümü (gözle denetim için; test raporunun standart çıktısında). */
    @Test
    fun dokum() {
        for (sn in OrnekSenaryo.entries) {
            val h = KulisEsleyici.yukle(kaynak(sn))
            println("== $sn: ${h::class.simpleName}")
            val s = (h as? KulisHali.Hazir)?.sayfalar ?: continue
            println("gunler=${s.gunler.map { it.tarih }} ogrenme=${s.ogrenme} afis=${s.afis}")
            for (g in s.gunler.takeLast(3)) {
                println("-- ${g.tarih} ${g.durum} '${g.baslik}' kenar=${g.kenarNotu}")
                println(g.hikaye.metin)
                println("degerler=${g.hikaye.degerler}")
            }
        }
    }
}
