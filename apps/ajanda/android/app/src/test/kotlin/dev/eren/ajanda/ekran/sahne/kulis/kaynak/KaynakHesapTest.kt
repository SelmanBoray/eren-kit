package dev.eren.ajanda.ekran.sahne.kulis.kaynak

import dev.eren.ajanda.ekran.sahne.kulis.KaynakHali
import dev.eren.ajanda.ekran.sahne.kulis.KulisMetin
import dev.eren.ajanda.gozlem.Kaynak
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Kaynaklar bölümünün saf hesabı ve metinleri (KULIS.md §5.11, §10.1). */
class KaynakHesapTest {
    private val o = KaynakOrnekleri

    private fun satirlar(k: dev.eren.ajanda.ekran.sahne.kulis.KulisKaynaklari, red: Boolean = false) =
        KaynakHesap.satirlar(k, red, o.BUGUN, o.DILIM).associateBy { it.kaynak }

    @Test
    fun siraBelgedekiGibi() {
        assertEquals(listOf(Kaynak.AJANDA, Kaynak.EKRAN, Kaynak.ADIM, Kaynak.SARJ), KaynakHesap.satirlar(o.hepsiAcik(), false, o.BUGUN, o.DILIM).map { it.kaynak })
    }

    @Test
    fun adlarVeAciklamalarBelgeden() {
        val s = satirlar(o.hepsiAcik())
        assertEquals("Ajanda kayıtları", s.getValue(Kaynak.AJANDA).ad)
        assertEquals("Telefon kullanımı", s.getValue(Kaynak.EKRAN).ad)
        assertEquals("Adımlar", s.getValue(Kaynak.ADIM).ad)
        assertEquals("Şarj", s.getValue(Kaynak.SARJ).ad)
        assertEquals("Telefonun adım sayacı. Konum kullanılmaz.", s.getValue(Kaynak.ADIM).aciklama)
    }

    @Test
    fun hepsiAcik() {
        val s = satirlar(o.hepsiAcik())
        assertEquals(Denetim.HER_ZAMAN, s.getValue(Kaynak.AJANDA).denetim)
        listOf(Kaynak.EKRAN, Kaynak.ADIM, Kaynak.SARJ).forEach {
            assertEquals(Denetim.ANAHTAR, s.getValue(it).denetim)
            assertTrue(s.getValue(it).acik)
            assertTrue(s.getValue(it).murekkepli)
        }
        assertEquals("Kayıtlar 31 Ocak'tan başlıyor.", s.getValue(Kaynak.EKRAN).durum)
        // İzinli kaynakların izni sistemden geri alınabilir; şarjın izni yok.
        assertTrue(s.getValue(Kaynak.EKRAN).geriAlinabilir)
        assertTrue(s.getValue(Kaynak.ADIM).geriAlinabilir)
        assertFalse(s.getValue(Kaynak.SARJ).geriAlinabilir)
        assertFalse(s.getValue(Kaynak.AJANDA).geriAlinabilir)
    }

    @Test
    fun hicbiriYok() {
        val s = satirlar(o.hicbiri())
        assertEquals(Denetim.AYARLARDAN_IZIN_VER, s.getValue(Kaynak.EKRAN).denetim)
        assertEquals(KaynakMetni.KULLANIM_YOLU, s.getValue(Kaynak.EKRAN).durum)
        assertEquals(Denetim.IZIN_VER, s.getValue(Kaynak.ADIM).denetim)
        assertNull(s.getValue(Kaynak.ADIM).durum)
        assertFalse(s.getValue(Kaynak.ADIM).murekkepli)
        // Açık ama henüz verisi yok: dürüstçe söyler.
        assertEquals(KaynakMetni.HENUZ_YOK, s.getValue(Kaynak.SARJ).durum)
        assertEquals("Kayıtlar bugünden başlıyor.", s.getValue(Kaynak.AJANDA).durum)
    }

    /** Verisi varken izin geri alınmış: satır bunu ve toplanmışın durduğunu söyler; izin yeniden verilebilir. */
    @Test
    fun izinGeriAlinmisVeriDuruyor() {
        val k = o.kaynaklar(KaynakHali.IZIN_YOK, KaynakHali.ACIK, KaynakHali.ACIK, ilk = mapOf(Kaynak.EKRAN to 10L, Kaynak.AJANDA to 30L))
        val s = satirlar(k).getValue(Kaynak.EKRAN)
        assertEquals(Denetim.AYARLARDAN_IZIN_VER, s.denetim)
        assertEquals("İzin kapatılmış; yeni bir şey toplanmıyor. Toplanmış olan, sen silene dek durur.", s.durum)
        assertFalse(s.acik)
        // Hiç verisi olmayan (izin hiç verilmemiş) kaynakta yol tarifi kalır.
        assertEquals(KaynakMetni.KULLANIM_YOLU, satirlar(o.hicbiri()).getValue(Kaynak.EKRAN).durum)
    }

    @Test
    fun kapaliAnahtar() {
        val s = satirlar(o.karisik()).getValue(Kaynak.SARJ)
        assertEquals(Denetim.ANAHTAR, s.denetim)
        assertFalse(s.acik)
        assertFalse(s.murekkepli)
        assertEquals(KaynakMetni.KAPALI, s.durum)
    }

    @Test
    fun adimReddedildiAyarlaraYollar() {
        val s = satirlar(o.karisik(), red = true).getValue(Kaynak.ADIM)
        assertEquals(Denetim.AYARLARI_AC, s.denetim)
        assertEquals("İzin verilmedi. Ayarlardan açabilirsin.", s.durum)
        // Reddedilme yalnız izin yokken sayılır.
        assertEquals(Denetim.ANAHTAR, satirlar(o.hepsiAcik(), red = true).getValue(Kaynak.ADIM).denetim)
    }

    @Test
    fun cihazdaYok() {
        val s = satirlar(o.adimsiz()).getValue(Kaynak.ADIM)
        assertEquals(Denetim.YOK, s.denetim)
        assertEquals("Bu telefonda adım sayacı yok.", s.durum)
        assertFalse(s.geriAlinabilir)
        assertFalse(s.murekkepli)
    }

    @Test
    fun sarjIzinYokKapaliAnahtarOlur() {
        val k = o.kaynaklar(KaynakHali.ACIK, KaynakHali.ACIK, KaynakHali.IZIN_YOK)
        val s = satirlar(k).getValue(Kaynak.SARJ)
        assertEquals(Denetim.ANAHTAR, s.denetim)
        assertFalse(s.acik)
    }

    @Test
    fun ogrenmeDonemindeGunSayar() {
        val s = satirlar(o.ogreniyor())
        assertEquals("Kayıtlar üç gün öncesinden başlıyor.", s.getValue(Kaynak.EKRAN).durum)
        assertEquals("Kayıtlar dünden başlıyor.", s.getValue(Kaynak.ADIM).durum)
        assertEquals("Kayıtlar bugünden başlıyor.", s.getValue(Kaynak.SARJ).durum)
    }

    @Test
    fun nedenBeri() {
        val b = LocalDate.of(2026, 11, 29)
        assertEquals("Kayıtlar bugünden başlıyor.", KaynakMetni.nedenBeri(b, b))
        assertEquals("Kayıtlar bugünden başlıyor.", KaynakMetni.nedenBeri(b.plusDays(2), b))
        assertEquals("Kayıtlar dünden başlıyor.", KaynakMetni.nedenBeri(b.minusDays(1), b))
        assertEquals("Kayıtlar iki gün öncesinden başlıyor.", KaynakMetni.nedenBeri(b.minusDays(2), b))
        assertEquals("Kayıtlar dokuz gün öncesinden başlıyor.", KaynakMetni.nedenBeri(b.minusDays(9), b))
        assertEquals("Kayıtlar 13 gün öncesinden başlıyor.", KaynakMetni.nedenBeri(b.minusDays(13), b))
        assertEquals("Kayıtlar 12 Kasım'dan başlıyor.", KaynakMetni.nedenBeri(b.minusDays(17), b))
        assertEquals("Kayıtlar 3 Mart'tan başlıyor.", KaynakMetni.nedenBeri(LocalDate.of(2026, 3, 3), b))
        assertEquals("Kayıtlar 20 Eylül'den başlıyor.", KaynakMetni.nedenBeri(LocalDate.of(2026, 9, 20), b))
        assertEquals("Kayıtlar 3 Aralık 2025'ten başlıyor.", KaynakMetni.nedenBeri(LocalDate.of(2025, 12, 3), b))
        assertEquals("Kayıtlar 3 Ocak 2026'dan başlıyor.", KaynakMetni.nedenBeri(LocalDate.of(2026, 1, 3), LocalDate.of(2027, 1, 20)))
    }

    @Test
    fun ayrilmaEkiOkunusaGore() {
        val beklenen = mapOf(
            "Ocak" to "tan", "Şubat" to "tan", "Mart" to "tan", "Nisan" to "dan", "Mayıs" to "tan", "Haziran" to "dan",
            "Temmuz" to "dan", "Ağustos" to "tan", "Eylül" to "den", "Ekim" to "den", "Kasım" to "dan", "Aralık" to "tan",
            "beş" to "ten", "yirmi" to "den", "altı" to "dan", "üç" to "ten", "dokuz" to "dan",
        )
        beklenen.forEach { (s, ek) -> assertEquals(s, ek, KaynakMetni.ayrilma(s)) }
    }

    @Test
    fun degisenlerVeIzniGelenler() {
        val eski = o.hicbiri()
        val yeni = KaynakHesap.degistir(eski, Kaynak.EKRAN, KaynakHali.ACIK)
        assertEquals(setOf(Kaynak.EKRAN), KaynakHesap.degisenler(eski, yeni))
        assertEquals(setOf(Kaynak.EKRAN), KaynakHesap.izniGelenler(eski, yeni))
        // Anahtarla açmak "izin geldi" sayılmaz.
        val kapali = o.karisik()
        val acildi = KaynakHesap.degistir(kapali, Kaynak.SARJ, KaynakHali.ACIK)
        assertEquals(setOf(Kaynak.SARJ), KaynakHesap.degisenler(kapali, acildi))
        assertTrue(KaynakHesap.izniGelenler(kapali, acildi).isEmpty())
        assertTrue(KaynakHesap.degisenler(eski, eski).isEmpty())
        // Ajanda değiştirilemez.
        assertEquals(eski, KaynakHesap.degistir(eski, Kaynak.AJANDA, KaynakHali.KAPALI))
    }

    @Test
    fun erisimOkumasi() {
        val s = satirlar(o.hicbiri())
        assertEquals(
            "Ajanda kayıtları. Planlanan saat, biten an, ertelemeler. Kayıtlar bugünden başlıyor. Her zaman açık.",
            s.getValue(Kaynak.AJANDA).erisim,
        )
        assertEquals("Adımlar. Telefonun adım sayacı. Konum kullanılmaz.", s.getValue(Kaynak.ADIM).erisim)
    }

    @Test
    fun metinlerBelgeninListesinde() {
        // §10.9: düğme ve ad metinleri tek kaynaktan.
        assertEquals("Ayarlardan izin ver", KulisMetin.AYARLARDAN_IZIN_VER)
        assertEquals("Kulis geçmişini sil", KulisMetin.KULIS_GECMISINI_SIL)
        assertTrue(KulisMetin.SIL_ONAYI.startsWith(KaynakMetni.SIL_ONAYI_BASLIK))
    }
}
