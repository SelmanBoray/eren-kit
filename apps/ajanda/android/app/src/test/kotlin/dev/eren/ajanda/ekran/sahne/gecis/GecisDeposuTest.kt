package dev.eren.ajanda.ekran.sahne.gecis

import android.app.Application
import dev.eren.ajanda.cekirdek.Degisim
import dev.eren.ajanda.cekirdek.GecisNedeni
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.bugun.BugunCekirdegi
import dev.eren.ajanda.ekran.sahne.bugun.SIMDI
import dev.eren.ajanda.ekran.sahne.veri.BugunDeposu
import dev.eren.ajanda.kimlik.GecisMetinleri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Geçiş deposu (AYARLAR.md §6, koordinatörün kuralı): `sonGecis()` arkada okunur, gösterilmeli mi sorulur, işaret
 * ancak ekran gösterdikten sonra yazılır; `DEPO_DEGISTI` pencere (bildirim söylemiş olsa da); kapatılan ve
 * işaretlenen geri gelmez, çizilmemiş olan düşmez; `Degisim.tumu`'da yeniden okunur; hata sessizdir.
 */
@RunWith(SahneKosucusu::class)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class GecisDeposuTest {
    private val tumu = Degisim(emptyList(), true, false, false, false, emptyList())

    @Test
    fun onceGosterilmeliSorulurIsaretAncakGosterildiktenSonraYazilir() {
        val k = SahteGecisKaynagi(ozet(GecisNedeni.KOPARMA, 1_000, koparma(kayit = 2, islem = 3)))
        val depo = gecisDeposu(k)
        depo.basla()
        assertEquals(listOf("sonGecis", "gosterilmeli:1000"), k.cagrilar.toList())
        val h = depo.gecis.gecis.value
        assertNotNull(h)
        h!!
        assertFalse("koparma kart", h.pencere)
        assertFalse(h.isaretlendi)
        assertEquals(GecisMetinleri.gecis(k.gecis!!), h.metin)
        assertNull("ekran çizmeden işaret yok", k.uygulamada)

        depo.gecis.ekrandaGosterildi(h)
        assertEquals("gosterildi:1000", k.cagrilar.last())
        assertEquals(1_000L, k.uygulamada)
        assertTrue(depo.gecis.gecis.value!!.isaretlendi)

        // Yeniden açılış (döndürmede onStart): kart "Tamam"a dek durur, işaret yinelenmez.
        depo.basla()
        assertNotNull(depo.gecis.gecis.value)
        depo.gecis.ekrandaGosterildi(depo.gecis.gecis.value!!)
        assertEquals(1, k.gosterildiSayisi())

        depo.gecis.kapat(depo.gecis.gecis.value!!)
        assertNull(depo.gecis.gecis.value)
        depo.basla()
        assertNull("gösterilen geri gelmez", depo.gecis.gecis.value)
        assertEquals(1, k.gosterildiSayisi())
    }

    @Test
    fun depoDegistiPencereOlurBildirimSoylemisOlsaDa() {
        val g = ozet(GecisNedeni.DEPO_DEGISTI, 5_000, koparma(kayit = 1, islem = 1))
        val k = SahteGecisKaynagi(g).apply { bildirimde = 5_000 }
        val depo = gecisDeposu(k)
        depo.basla()
        val h = depo.gecis.gecis.value!!
        assertTrue(h.pencere)
        assertEquals("Başka bir Eren servisi", h.metin.baslik)
        // A→B→A uyarısı: önceki servisteki kopya durur, ona dönülürse kayıtlar oraya da gider.
        assertTrue(h.metin.govde.contains("Önceki Eren servisindeki kopya olduğu gibi duruyor"))
        assertFalse(h.metin.hepsi().contains("PC"))

        // Koparmayı bildirim söylediyse uygulama yinelemez (Kol B'nin kuralı).
        val k2 = SahteGecisKaynagi(ozet(GecisNedeni.KOPARMA, 6_000)).apply { bildirimde = 6_000 }
        val d2 = gecisDeposu(k2)
        d2.basla()
        assertNull(d2.gecis.gecis.value)
    }

    @Test
    fun cekirdekVeIsaretAnaIpliktenCagrilmaz() {
        val arka = Executors.newSingleThreadExecutor { r -> Thread(r, "gecis-arka") }
        try {
            val k = SahteGecisKaynagi(ozet(GecisNedeni.KOPARMA, 1_000))
            val c = BugunCekirdegi()
            // Kaynaksız kurulur, ekran gibi sonradan bağlanır (üretim yolu).
            val depo = BugunDeposu(yuz = { c }, saat = { SIMDI }, calistirici = arka, anaya = { it() })
            depo.gecis.kaynakBagla(k)
            depo.basla()
            bosalt(arka)
            val h = depo.gecis.gecis.value!!
            depo.gecis.ekrandaGosterildi(h)
            depo.gecis.kapat(h)
            depo.gecis.sonucGosterildi()
            depo.yenile()
            bosalt(arka)
            val ana = Thread.currentThread().name
            assertTrue(k.cagrilar.contains("sonGecis") && k.cagrilar.contains("gosterildi:1000"))
            assertTrue("hepsi arkada: ${k.iplikler}", k.iplikler.isNotEmpty() && k.iplikler.all { it == "gecis-arka" })
            assertFalse(k.iplikler.contains(ana))
        } finally {
            arka.shutdownNow()
        }
    }

    @Test
    fun tumuGelinceYenidenOkunurKayitDegisimindeOkunmaz() {
        val k = SahteGecisKaynagi(null)
        val c = BugunCekirdegi()
        val depo = gecisDeposu(k, c)
        depo.basla()
        assertNull(depo.gecis.gecis.value)
        val okuma = k.cagrilar.count { it == "sonGecis" }

        k.gecis = ozet(GecisNedeni.ESLESME_KALDIRILDI, 2_000)
        c.gozlemci!!.degisti(Degisim(listOf("x"), false, false, false, false, emptyList()))
        assertEquals("kayıt değişimi okumaz", okuma, k.cagrilar.count { it == "sonGecis" })
        assertNull(depo.gecis.gecis.value)

        c.gozlemci!!.degisti(tumu)
        assertEquals("Eşleşme kaldırıldı", depo.gecis.gecis.value!!.metin.baslik)
    }

    @Test
    fun cizilmemisDusmezKapatilanIsaretlenirVeGeriGelmez() {
        val k = SahteGecisKaynagi(ozet(GecisNedeni.KOPARMA, 1_000))
        val depo = gecisDeposu(k)
        depo.basla()
        depo.basla()
        val h = depo.gecis.gecis.value
        assertNotNull("ekran çizmeden yeniden okuma onu düşürmez", h)
        assertEquals(0, k.gosterildiSayisi())

        // Çizildiği anda kapatıldı (işaret arkada sırada değildi): kapatma işaretler.
        depo.gecis.kapat(h!!)
        assertEquals(1, k.gosterildiSayisi())
        // İşaret kalıcı olmasa da (tercih yazılamadı) bu süreçte yeniden yayınlanmaz.
        k.uygulamada = null
        depo.basla()
        assertNull(depo.gecis.gecis.value)
    }

    @Test
    fun yeniGecisEskisininYerineGecer() {
        val k = SahteGecisKaynagi(ozet(GecisNedeni.KOPARMA, 1_000))
        val depo = gecisDeposu(k)
        depo.basla()
        depo.gecis.ekrandaGosterildi(depo.gecis.gecis.value!!)
        k.gecis = ozet(GecisNedeni.DEPO_DEGISTI, 2_000)
        depo.basla()
        val h = depo.gecis.gecis.value!!
        assertEquals(2_000L, h.tsMs)
        assertTrue(h.pencere)
        assertFalse(h.isaretlendi)
    }

    @Test
    fun koparmaSonucuBaskaEkrandaGosterilinceKartCikmaz() {
        val k = SahteGecisKaynagi(ozet(GecisNedeni.KOPARMA, 3_000))
        val depo = gecisDeposu(k)
        depo.basla()
        assertNotNull(depo.gecis.gecis.value)
        depo.gecis.sonucGosterildi()
        assertNull("açık kart kalkar", depo.gecis.gecis.value)
        assertEquals(3_000L, k.uygulamada)
        depo.basla()
        assertNull(depo.gecis.gecis.value)

        // Bağlanmamış depo: yedek kaynak bağlanır, okuma yayınlamaz, yalnız işaretler.
        val k2 = SahteGecisKaynagi(ozet(GecisNedeni.KOPARMA, 4_000))
        val d2 = BugunDeposu(yuz = { BugunCekirdegi() }, saat = { SIMDI }, calistirici = Hemen, anaya = { it() })
        d2.gecis.sonucGosterildi(yedek = k2)
        assertEquals(listOf("sonGecis", "gosterildi:4000"), k2.cagrilar.toList())
        assertNull(d2.gecis.gecis.value)
        d2.basla()
        assertNull(d2.gecis.gecis.value)
    }

    @Test
    fun hataSessizdirGosterilenKalir() {
        val k = SahteGecisKaynagi(ozet(GecisNedeni.KOPARMA, 1_000)).apply { hata = IllegalStateException("çekirdek") }
        val depo = gecisDeposu(k)
        depo.basla()
        assertNull(depo.gecis.gecis.value)
        assertNull("tost yok", depo.tost.value)

        k.hata = null
        depo.basla()
        assertNotNull(depo.gecis.gecis.value)
        k.hata = IllegalStateException("çekirdek")
        depo.basla()
        assertNotNull("okuma hatası gösterimi düşürmez", depo.gecis.gecis.value)
        assertNull(depo.tost.value)
    }

    @Test
    fun surecOlumundeIsaretlenenGelmezIsaretlenmeyenGelir() {
        val k = SahteGecisKaynagi(ozet(GecisNedeni.KOPARMA, 1_000))
        gecisDeposu(k).basla()
        // İşaretlenmeden süreç öldü: yeni depo yeniden gösterir.
        val ikinci = gecisDeposu(k)
        ikinci.basla()
        val h = ikinci.gecis.gecis.value!!
        ikinci.gecis.ekrandaGosterildi(h)
        // İşaretlendikten sonra süreç öldü: gelmez.
        val ucuncu = gecisDeposu(k)
        ucuncu.basla()
        assertNull(ucuncu.gecis.gecis.value)
    }

    @Test
    fun kaynakBirKezBaglanir() {
        val k = SahteGecisKaynagi(null)
        val depo = BugunDeposu(yuz = { BugunCekirdegi() }, saat = { SIMDI }, calistirici = Hemen, anaya = { it() })
        assertFalse(depo.gecis.bagli)
        depo.gecis.kaynakBagla(k)
        assertTrue(depo.gecis.bagli)
        assertEquals(listOf("sonGecis"), k.cagrilar.toList())
        val baska = SahteGecisKaynagi(ozet(GecisNedeni.KOPARMA))
        depo.gecis.kaynakBagla(baska)
        assertTrue("ikinci bağlama yok sayılır (döndürme)", baska.cagrilar.isEmpty())
        assertEquals(1, k.cagrilar.size)
    }

    private fun bosalt(e: java.util.concurrent.ExecutorService) {
        e.submit {}.get(10, TimeUnit.SECONDS)
    }

    private fun dev.eren.ajanda.kimlik.GecisMetni.hepsi() = baslik + "\n" + govde
}
