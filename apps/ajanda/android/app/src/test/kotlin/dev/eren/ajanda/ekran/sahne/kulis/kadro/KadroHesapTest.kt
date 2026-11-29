package dev.eren.ajanda.ekran.sahne.kulis.kadro

import dev.eren.ajanda.ekran.sahne.kulis.KadroSatiri
import dev.eren.ajanda.ekran.sahne.kulis.KulisGrubu
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaEsleyici
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaGrubu
import dev.eren.ajanda.gozlem.UygulamaTuru
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class KadroHesapTest {
    private fun s(paket: String, dk: Int, oturum: Int = 1, ad: String = paket.substringAfterLast('.'), grup: KulisGrubu = KulisGrubu.DIGER) =
        KadroSatiri(paket, ad, grup, dk, oturum)

    @Test
    fun suresineGoreDizerVeBesteKirpar() {
        val k = KadroHesap.diz(listOf(s("a.x", 10), s("a.y", 90), s("a.z", 40), s("a.q", 5), s("a.w", 60), s("a.e", 30), s("a.r", 20)))
        assertEquals(listOf("a.y", "a.w", "a.z", "a.e", "a.r"), k.map { it.paket })
        assertEquals(KadroHesap.SINIR, k.size)
    }

    @Test
    fun esitSuredeOturumuCokOlanOnce() {
        val k = KadroHesap.diz(listOf(s("a.x", 30, oturum = 2), s("a.y", 30, oturum = 9)))
        assertEquals(listOf("a.y", "a.x"), k.map { it.paket })
    }

    @Test
    fun ayniPaketBirKezSureVeOturumToplanir() {
        val k = KadroHesap.diz(listOf(s("a.x", 30, oturum = 2), s("a.x", 15, oturum = 3), s("a.y", 40)))
        assertEquals(listOf("a.x", "a.y"), k.map { it.paket })
        assertEquals(45, k[0].dk)
        assertEquals(5, k[0].oturum)
    }

    @Test
    fun birDakikadanKisaVeBosAtilir() {
        assertTrue(KadroHesap.diz(emptyList()).isEmpty())
        assertEquals(listOf("a.y"), KadroHesap.diz(listOf(s("a.x", 0), s("a.y", 1))).map { it.paket })
    }

    @Test
    fun oranEnUzunaGore() {
        val k = KadroHesap.diz(listOf(s("a.x", 120), s("a.y", 30), s("a.z", 1)))
        assertEquals(1f, k[0].oran, 0f)
        assertEquals(0.25f, k[1].oran, 1e-6f)
        assertEquals(1f / 120f, k[2].oran, 1e-6f)
        assertEquals(0f, KadroHesap.oran(5, 0), 0f)
        assertEquals(1f, KadroHesap.oran(500, 100), 0f)
    }

    @Test
    fun tekUygulamaTamBoy() {
        val k = KadroHesap.diz(listOf(s("a.x", 7)))
        assertEquals(1, k.size)
        assertEquals(1f, k[0].oran, 0f)
    }

    /** Grup modelden olduğu gibi: kadro türü yeniden eşlemez, yalnız halkanın çizim grubuna adıyla çevirir. */
    @Test
    fun grupModelden() {
        for (g in KulisGrubu.entries) assertEquals(g.name, KadroHesap.grup(g).name)
        val k = KadroHesap.diz(listOf(s("a.tarayici", 10, grup = KulisGrubu.OKU), s("a.oyun", 5, grup = KulisGrubu.IZLE)))
        assertEquals(listOf(HalkaGrubu.OKU, HalkaGrubu.IZLE), k.map { it.grup })
    }

    /**
     * Motorun örnek günlerinde her kadro satırı halkadaki dilimleriyle aynı grupta ve oturum sayısı halkada çizilen
     * dilim sayısı kadar (30 sn ve üstü): satıra dokununca halkada yanan dilimler satırın rengini ve sayısını taşır.
     */
    @Test
    fun motorunKadrosuHalkaylaAyniGrupVeOturum() {
        val sayfalar = KadroOrnekleri.sayfalar
        var tarayici = 0
        for (gun in sayfalar.gunler) {
            val halka = HalkaEsleyici.esle(gun.gorunum)
            val oyuncular = KadroHesap.diz(gun.kadro)
            assertEquals(gun.kadro.map { it.paket }.toSet(), oyuncular.map { it.paket }.toSet())
            for (o in oyuncular) {
                val dilimler = halka.ekran.filter { it.paket == o.paket }
                assertTrue("${gun.tarih} ${o.ad}", dilimler.isNotEmpty())
                assertEquals("${gun.tarih} ${o.ad} grubu", setOf(o.grup), dilimler.map { it.grup }.toSet())
                assertEquals("${gun.tarih} ${o.ad} oturumu", dilimler.size, o.oturum)
                val tur = gun.gorunum.ozet.enCokUygulamalar.first { it.paket == o.paket }.tur
                if (tur == UygulamaTuru.TARAYICI) {
                    tarayici++
                    assertEquals(HalkaGrubu.OKU, o.grup)
                }
            }
        }
        assertTrue("örnek veride tarayıcı olmalı", tarayici > 0)
    }

    @Test
    fun adBilinmiyorsaPaketAdindanOkunur() {
        assertEquals("Instagram" to true, KadroHesap.gorunenAd("com.instagram.android", "com.instagram.android"))
        assertEquals("Akış" to false, KadroHesap.gorunenAd(" Akış ", "ornek.akis"))
        assertEquals("Telegram" to true, KadroHesap.gorunenAd("", "org.telegram.messenger"))
        assertEquals("İki satır" to false, KadroHesap.gorunenAd("İki\nsatır", "x.y"))
    }

    @Test
    fun paketAdindanMarka() {
        assertEquals("Instagram", KadroHesap.paketAdindan("com.instagram.android"))
        assertEquals("Youtube", KadroHesap.paketAdindan("com.google.android.youtube"))
        assertEquals("Maps", KadroHesap.paketAdindan("com.google.android.apps.maps"))
        assertEquals("Spotify", KadroHesap.paketAdindan("com.spotify.music"))
        assertEquals("Whatsapp", KadroHesap.paketAdindan("com.whatsapp"))
        assertEquals("Camera", KadroHesap.paketAdindan("com.sec.android.app.camera"))
        assertEquals("Ornek", KadroHesap.paketAdindan("ornek"))
        // Hiç anlamlı parça yoksa paket adı olduğu gibi.
        assertEquals("com.android", KadroHesap.paketAdindan("com.android"))
    }

    @Test
    fun girisCizelgesi() {
        // Özet (0) hemen, satırlar 60 ms kademeyle; çubuk satırdan 120 ms sonra, 700 ms'de dolar.
        assertEquals(0f, KadroHesap.satirIlerlemesi(0f, 0), 0f)
        assertEquals(1f, KadroHesap.satirIlerlemesi(360f, 0), 0f)
        assertEquals(0f, KadroHesap.satirIlerlemesi(60f, 1), 0f)
        assertTrue(KadroHesap.satirIlerlemesi(200f, 1) in 0.01f..0.99f)
        assertEquals(0f, KadroHesap.cubukIlerlemesi(180f, 1), 0f)
        assertEquals(1f, KadroHesap.cubukIlerlemesi(60f + 120f + 700f, 1), 0f)
        assertEquals(5 * 60 + 120 + 700, KadroHesap.girisSuresi(5))
        // Son satırın çubuğu girişin sonunda tam.
        assertEquals(1f, KadroHesap.cubukIlerlemesi(KadroHesap.girisSuresi(5).toFloat(), 5), 0f)
        assertTrue(KadroHesap.cubukIlerlemesi(5 * 60f + 120f + 350f, 5) in 0.5f..0.99f)
        // Giriş bittikten sonra her şey son hâlinde.
        assertEquals(1f, KadroHesap.satirIlerlemesi(100_000f, 5), 0f)
    }

    @Test
    fun vurguGunBasinaVeDegistirmeIleBirakilir() {
        val v = KadroVurgusu()
        val g1 = LocalDate.of(2026, 3, 12)
        val g2 = g1.minusDays(1)
        v.degistir(g1, "a.x")
        assertEquals("a.x", v.paket(g1))
        assertEquals(null, v.paket(g2))
        v.degistir(g1, "a.y")
        assertEquals("a.y", v.paket(g1))
        v.degistir(g1, "a.y")
        assertEquals(null, v.paket(g1))
        v.sec(g2, "a.z")
        v.birak(g2)
        assertEquals(null, v.paket(g2))
    }
}
