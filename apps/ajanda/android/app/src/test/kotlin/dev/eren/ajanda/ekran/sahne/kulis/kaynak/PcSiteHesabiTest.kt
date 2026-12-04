package dev.eren.ajanda.ekran.sahne.kulis.kaynak

import dev.eren.ajanda.gozlem.AramaMotoru
import dev.eren.ajanda.gozlem.PcAramasi
import dev.eren.ajanda.gozlem.PcDilimi
import dev.eren.ajanda.gozlem.PcKanalDurumu
import dev.eren.ajanda.gozlem.PcKanalOzeti
import dev.eren.ajanda.gozlem.PcZiyareti
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Bilgisayar sitelerinin gün hesabı, hâlleri ve ekran temizliği (saf). */
class PcSiteHesabiTest {
    private val GUN = 86_400_000L
    private val BAS = 1_790_035_200_000L
    private val SON = BAS + GUN

    private fun durum(ozet: PcKanalOzeti = PcKanalOzeti.CALISIYOR, acik: Boolean? = true, siteler: Boolean? = true, destekli: Boolean? = true) =
        PcKanalDurumu(ozet, true, null, null, null, null, null, false, acik, true, null, null, siteler, destekli)

    @Test
    fun gunSaatFarkiylaSuzulurSitelerSayilirAramalarSiralanir() {
        val fark = 120_000L // PC saati telefondan 2 dk ileride
        val k = listOf(
            PcZiyareti(BAS + fark + 10, BAS + fark + 10, "example.org", 2),
            PcZiyareti(BAS + fark + 5_000, BAS + fark + 9_000, "example.com", 3),
            PcZiyareti(BAS + fark + 50_000, BAS + fark + 90_000, "example.com", 4),
            PcZiyareti(BAS + fark - 1, BAS + fark, "dun.example", 1), // telefon saatiyle önceki gün
            PcZiyareti(SON + fark, SON + fark, "yarin.example", 1), // sonraki gün
            PcAramasi(BAS + fark + 70_000, "google", "ikinci"),
            PcAramasi(BAS + fark + 60_000, "yeni_motor", "birinci"),
            PcDilimi(BAS + fark, BAS + fark + 60_000, "code.exe", "Visual Studio Code", "uretkenlik"),
        )
        val g = PcSiteHesabi.gun(k, BAS, SON, fark, SiteDurumu.ACIK)!!
        assertEquals(listOf(SiteSatiri("example.com", 7), SiteSatiri("example.org", 2)), g.siteler)
        assertEquals(9L, g.ziyaret)
        assertEquals(listOf("birinci", "ikinci"), g.aramalar.map { it.sorgu })
        assertEquals(AramaMotoru.DIGER, g.aramalar[0].motor)
        assertEquals(BAS + 60_000, g.aramalar[0].anMs)
    }

    @Test
    fun bilinmeyenBilinmiyorKalir() {
        assertEquals(SiteDurumu.ACIK, PcSiteHesabi.durum(durum()))
        assertEquals(SiteDurumu.KAPALI, PcSiteHesabi.durum(durum(siteler = false)))
        assertEquals(SiteDurumu.BILINMIYOR, PcSiteHesabi.durum(durum(siteler = null)))
        assertEquals(SiteDurumu.DESTEKLENMIYOR, PcSiteHesabi.durum(durum(siteler = null, destekli = false)))
        assertEquals(SiteDurumu.KAYNAK_KAPALI, PcSiteHesabi.durum(durum(acik = false)))
        assertNull(PcSiteHesabi.durum(durum(acik = false, siteler = false)))
        assertNull(PcSiteHesabi.durum(durum(ozet = PcKanalOzeti.ESLESMEDI)))
        assertNull(PcSiteHesabi.durum(durum(ozet = PcKanalOzeti.SERVIS_ESKI)))
        // Bölüm yoksa ve veri yoksa hiç çizilmez; veri varsa hâli bilinmiyor diye çizilir.
        assertNull(PcSiteHesabi.gun(emptyList(), BAS, SON, 0, null))
        assertEquals(SiteDurumu.BILINMIYOR, PcSiteHesabi.gun(listOf(PcZiyareti(BAS, BAS, "example.com", 1)), BAS, SON, 0, null)!!.durum)
        // Açık ama boş gün "site yok" değil "kayıt gelmedi" der; kapalı gün "kapalı".
        val bos = PcSiteHesabi.gun(emptyList(), BAS, SON, 0, SiteDurumu.ACIK)!!
        assertTrue(bos.bos)
        assertFalse(PcSiteMetni.BOS.contains("açmadın"))
    }

    @Test
    fun sorguVeAlanEkrandaTemizlenir() {
        assertEquals("a b c d", PcSiteMetni.sorgu("a‮b⁦c‏d"))
        assertEquals("bir iki", PcSiteMetni.sorgu("bir\u0000  \t iki"))
        assertEquals("x 😀 y", PcSiteMetni.sorgu("x 😀 \uD800y".replace("\uD800", "")))
        assertEquals("a b", PcSiteMetni.sorgu("a\uD800b"))
        val uzun = PcSiteMetni.sorgu("ş".repeat(200))
        assertEquals(PcSiteMetni.AZAMI_SORGU, uzun.length)
        assertTrue(uzun.endsWith("…"))
        assertEquals("xn--rnek-zoa.com.tr", PcSiteMetni.alan("xn--rnek-zoa.com.tr"))
        assertEquals("example.com", PcSiteMetni.alan("example.com‮\u0000"))
    }

    /** Ekran metninde makine "bilgisayar", servis "Eren servisi"; "PC" geçmez, nitelendirme yok. */
    @Test
    fun metinPolitikasi() {
        val metinler = listOf(
            PcSiteMetni.BASLIK, PcSiteMetni.ACIKLAMA, PcSiteMetni.NOT, PcSiteMetni.KAPALI, PcSiteMetni.KAYNAK_KAPALI,
            PcSiteMetni.BILINMIYOR, PcSiteMetni.DESTEKLENMIYOR, PcSiteMetni.BOS, PcSiteMetni.BOS_BUGUN, PcSiteMetni.AC,
            PcSiteMetni.KAPAT, PcSiteMetni.GOSTER, PcSiteMetni.GIZLE, PcSiteMetni.ozet(3, 12), PcSiteMetni.aramaSayisi(4),
        ) + AramaMotoru.entries.map { it.ad }
        for (m in metinler) {
            assertFalse(m, Regex("\\bPC\\b").containsMatchIn(m))
            for (yasak in listOf("fazla", "çok", "boşa", "bağımlı", "verimsiz")) assertFalse(m, m.contains(yasak))
        }
    }
}
