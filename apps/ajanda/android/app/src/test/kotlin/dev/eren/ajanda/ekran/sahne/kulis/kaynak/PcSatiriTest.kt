package dev.eren.ajanda.ekran.sahne.kulis.kaynak

import dev.eren.ajanda.gozlem.PcAyari
import dev.eren.ajanda.gozlem.PcKanalDurumu
import dev.eren.ajanda.gozlem.PcKanalOzeti
import dev.eren.ajanda.gozlem.SilKapsami
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Bilgisayar satırının saf hesabı: §4.3 tablosunun her hâli, ikinci anahtar, kanaldan kopya ve silme dökümü. */
class PcSatiriTest {
    private val o = KaynakOrnekleri
    private val p = PcOrnekleri

    private fun satir(d: PcDurumu) = PcSatiri.satir(d, o.BUGUN, o.DILIM)

    @Test
    fun eslesmemisseEslesmeDugmesi() {
        val s = satir(p.eslesmedi)
        assertEquals(Denetim.ESLES, s.denetim)
        assertEquals(PcMetni.ESLESMEDI, s.durum)
        assertFalse(s.acik)
        assertNull(s.altAnahtar)
    }

    @Test
    fun eskiServisteAnahtarYok() {
        val s = satir(p.servisEski)
        assertEquals(Denetim.YOK, s.denetim)
        assertEquals(PcMetni.SERVIS_ESKI, s.durum)
    }

    @Test
    fun kapaliVeKapamaBekliyor() {
        assertEquals(PcMetni.KAPALI, satir(p.kapali).durum)
        assertEquals(Denetim.ANAHTAR, satir(p.kapali).denetim)
        assertEquals(PcMetni.KAPAMA_BEKLIYOR, satir(p.kapali.copy(ayarBekliyor = true)).durum)
    }

    @Test
    fun acikHallerinDurumu() {
        assertEquals(PcMetni.ACMA_BEKLIYOR, satir(p.acmaBekliyor).durum)
        assertEquals(PcMetni.HENUZ_VERI_YOK, satir(p.henuzYok).durum)
        assertEquals("Bilgisayara ulaşılamadı; son veri dün 18:40.", satir(p.ulasilamadi).durum)
        assertEquals("Bilgisayardan veri alınamadı; son veri 21:05.", satir(p.hata).durum)
        assertEquals("Bilgisayarda gözlem durmuş görünüyor; son kayıt dün 18:40, sonrası bilinmiyor.", satir(p.durmus).durum)
        assertEquals("Son veri 21:05.", satir(p.calisiyor).durum)
        assertTrue(satir(p.calisiyor).murekkepli)
        // Bozuk hâlde gravür solgun: toplanıyor gibi görünmesin.
        assertFalse(satir(p.ulasilamadi).murekkepli)
    }

    @Test
    fun saatVeSilmeEkleri() {
        assertEquals("Son veri 21:05. ${PcMetni.SAAT_UYUSMUYOR}", satir(p.saatUyusmuyor).durum)
        assertEquals("${PcMetni.KAPALI} ${PcMetni.SILME_BEKLIYOR}", satir(p.silmeBekliyor).durum)
    }

    @Test
    fun ikinciAnahtarYalnizAcikken() {
        assertNull(satir(p.kapali).altAnahtar)
        val a = satir(p.calisiyor).altAnahtar
        assertNotNull(a)
        a!!
        assertTrue(a.acik)
        assertEquals(PcMetni.BASLIKLAR_ACIK, a.aciklama)
        assertEquals(PcMetni.BASLIKLAR_KAPALI, satir(p.basliksiz).altAnahtar!!.aciklama)
    }

    @Test
    fun kanaldanKopya() {
        val k = PcKanalDurumu(
            ozet = PcKanalOzeti.CALISIYOR, eslesti = true, sonHata = null, sonDenemeMs = 0, sonBasariMs = 0,
            sonVeriMs = 1_000_000, saatFarkiMs = 120_000, saatUyusmuyor = false, pcAcik = true, pcBasliklar = true,
            bekleyenAyar = PcAyari(true, basliklar = false), bekleyenSil = SilKapsami.PC,
        )
        val d = PcDurumu.kanaldan(k)
        // PC saatindeki son veri telefon saatine çevrilir; bekleyen başlık seçimi bilinenin önüne geçer.
        assertEquals(1_000_000L - 120_000L, d.sonVeriMs)
        assertFalse(d.basliklar)
        assertTrue(d.silmeBekliyor)
        assertTrue(d.ayarBekliyor)
        assertTrue(d.acik)
    }

    @Test
    fun silmeDokumuBilgisayariSayar() {
        val s = KaynakMetni.silinecekler(medya = true, pc = true)
        assertTrue(s, s.contains("çalan medya kayıtları ve adları, bilgisayardan gelen kayıtlar, işlerin bitiş izi"))
        assertEquals(KaynakMetni.SILINECEKLER, KaynakMetni.silinecekler(medya = false))
    }
}
