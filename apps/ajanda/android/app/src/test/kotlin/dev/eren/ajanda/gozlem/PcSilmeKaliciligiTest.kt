package dev.eren.ajanda.gozlem

import dev.eren.ajanda.ekran.sahne.kulis.kaynak.PcSiteHesabi
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.SiteDurumu
import dev.eren.ajanda.ezber.AramaSozcukleri
import dev.eren.ajanda.ezber.EzberGozlem
import dev.eren.ajanda.ezber.MaddeTuru
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

/**
 * Telefonda silinen site ve arama, PC baştan yollasa da geri gelmez: her silme yolu ("Unut" ile sözcük, "Unut" ile
 * alan adı, "PC verisini sil", "Kulis geçmişini sil") günlük kimliği değişince ve PC aynı günlükte baştan yollayınca
 * sahte servise karşı uçtan uca. Silinmeyen kayıt kaybolmaz; Ezber'in okuduğu ile Kulis'in gösterdiği aynıdır.
 * Bütün veri uydurmadır.
 */
class PcSilmeKaliciligiTest {
    private val kimlik = SahteKimlik()
    private val servisA = SahteGozlemServisi(kimlik.anahtar.public).also { kimlik.pcAcik = it.pcAcikDer }
    private val servisB = SahteGozlemServisi(kimlik.anahtar.public).apply { gunlukId = "b0b0b0b0b0b0b0b0" }
    private var aktif = servisA
    private val depo = BellekGozlemDeposu()
    private var simdi = servisA.saatMs

    private fun istemci(d: GozlemDeposu = depo) =
        PcKanalIstemcisi(d, kimlik, { a, l -> aktif.acici.ac(a, l) }, { simdi }, PcKanalAyarlari(yanitSuresiMs = 2_000))

    private val T0 = 1_790_000_000_000L
    private fun an(i: Int) = T0 + i * 60_000L
    private fun dilim(i: Int) = PcDilimi(an(i), an(i + 1), "code.exe", "Visual Studio Code", "uretkenlik")
    private fun ziyaret(i: Int, alan: String) = PcZiyareti(an(i), an(i) + 30_000, alan, 2)
    private fun arama(i: Int, sorgu: String) = PcAramasi(an(i), "duckduckgo", sorgu)

    private val kekTarifi = arama(1, "kek tarifi")
    private val hava = arama(2, "hava durumu")
    private val siteCom = ziyaret(3, "example.com")
    private val siteOrg = ziyaret(4, "example.org")
    private val kekKalibi = arama(5, "Kek kalıbı")

    private fun pcDoldur(s: SahteGozlemServisi = servisA) {
        s.pcAcik = true
        s.siteler = true
        s.yaz(dilim(0))
        listOf(kekTarifi, hava, siteCom, siteOrg, kekKalibi).forEach { s.yaz(it) }
    }

    private fun defterdekiler(d: GozlemDeposu = depo) = PcDefteri(d).kayitlar(0, Long.MAX_VALUE / 4)
    private fun siteVeArama(d: GozlemDeposu = depo) = defterdekiler(d).filter { PcDefteri.siteVeyaAramaMi(it) }.toSet()

    enum class Yeniden { KIMLIK_DEGISTI, BASTAN }

    private fun yenidenYollat(y: Yeniden, s: SahteGozlemServisi = servisA) = when (y) {
        Yeniden.KIMLIK_DEGISTI -> s.kimlikDegistir("a1b2c3d4e5f60718")
        Yeniden.BASTAN -> s.bastanYolla()
    }

    @After
    fun gizlilik() {
        for (s in listOf(servisA, servisB)) {
            assertEquals(emptyList<String>(), s.gecersizler)
            for (m in s.gelenler) for (v in listOf("example", "kek", "Kek", "hava", "duckduckgo", "$T0")) assertFalse(m, v in m)
        }
    }

    // ---- "Unut": sözcük ve alan adı ----------------------------------------------------------------------------

    private fun unutSonrasi(tur: MaddeTuru, nesne: String, silinen: Set<UzakKayit>, y: Yeniden) {
        pcDoldur()
        val ist = istemci()
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        assertEquals(6, defterdekiler().size)
        assertEquals(silinen.size, EzberGozlem.pcNesnesi(depo, tur, nesne, sil = true))
        val kalan = setOf(kekTarifi, hava, siteCom, siteOrg, kekKalibi) - silinen
        assertEquals(kalan, siteVeArama())
        yenidenYollat(y)
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        assertEquals("silinen geri gelmez, silinmeyen kalır", kalan, siteVeArama())
        assertEquals(0, EzberGozlem.pcNesnesi(depo, tur, nesne, sil = false))
        ezberVeKulisAyni()
        // Bir kez daha baştan (iki yol art arda): yine aynı.
        yenidenYollat(if (y == Yeniden.BASTAN) Yeniden.KIMLIK_DEGISTI else Yeniden.BASTAN)
        assertTrue(istemci().cek() is CekmeSonucu.Tamam)
        assertEquals(kalan, siteVeArama())
    }

    @Test
    fun unutSozcukKimlikDegisince() = unutSonrasi(MaddeTuru.ILGI_ARAMA, "kek", setOf(kekTarifi, kekKalibi), Yeniden.KIMLIK_DEGISTI)

    @Test
    fun unutSozcukBastanYollaninca() = unutSonrasi(MaddeTuru.ILGI_ARAMA, "kek", setOf(kekTarifi, kekKalibi), Yeniden.BASTAN)

    @Test
    fun unutAlanKimlikDegisince() = unutSonrasi(MaddeTuru.ILGI_SITE, "example.com", setOf(siteCom), Yeniden.KIMLIK_DEGISTI)

    @Test
    fun unutAlanBastanYollaninca() = unutSonrasi(MaddeTuru.ILGI_SITE, "example.com", setOf(siteCom), Yeniden.BASTAN)

    /** Ezber'in girdisi ve Kulis bölümü aynı defterden aynı şeyi okur (UTC günü; saat farkı yok). */
    private fun ezberVeKulisAyni() {
        val gun = Instant.ofEpochMilli(T0).atZone(ZoneOffset.UTC).toLocalDate()
        val (siteler, aramalar) = EzberGozlem.pcKayitlari(depo, gun, ZoneOffset.UTC)
        val bas = gun.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val kulis = PcSiteHesabi.gun(defterdekiler(), bas, bas + 86_400_000L, 0, SiteDurumu.ACIK)!!
        assertEquals(aramalar.map { it.sorgu }.sorted(), kulis.aramalar.map { it.sorgu }.sorted())
        val ezberSiteleri = siteler.groupBy { AramaSozcukleri.alan(it.alan) }.mapValues { (_, l) -> l.sumOf { it.adet } }
        assertEquals(ezberSiteleri, kulis.siteler.associate { it.alan to it.ziyaret })
    }

    // ---- bütün bilgisayar verisi ve bütün geçmiş: `sil` PC'ye hiç ulaşmadı ------------------------------------------

    /**
     * Telefon PC'ye ulaşamazken silindi; kullanıcı sonra başka bir PC'ye eşleşti (A'nın kuyruğu düştü, `sil` A'ya hiç
     * gitmedi), sonra A'ya döndü. A kayıtlarını baştan yollar: kimliği değişmiş ya da telefonun hâli sıfırlanmış.
     */
    private fun baskaPcSonrasi(y: Yeniden, sil: (PcKanalIstemcisi) -> Unit) {
        pcDoldur()
        val ist = istemci()
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        servisA.erisilemez = true
        sil(ist)
        assertEquals(emptySet<UzakKayit>(), siteVeArama())
        assertTrue(ist.cek() is CekmeSonucu.Basarisiz)
        // Başka PC.
        aktif = servisB
        kimlik.pcAcik = servisB.pcAcikDer
        servisB.pcAcik = true
        servisB.siteler = true
        val bYeni = arama(30, "bisiklet lastiği")
        servisB.yaz(bYeni)
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        assertEquals("başka PC'nin kayıtları ufka takılmaz", setOf<UzakKayit>(bYeni), siteVeArama())
        assertEquals(6, servisA.kayitlar.size)
        // A'ya dönüş.
        aktif = servisA
        kimlik.pcAcik = servisA.pcAcikDer
        servisA.erisilemez = false
        if (y == Yeniden.KIMLIK_DEGISTI) yenidenYollat(y)
        val aYeni = arama(40, "çay demleme")
        servisA.yaz(aYeni)
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        assertEquals("silinen geri gelmez, yenisi gelir", setOf<UzakKayit>(bYeni, aYeni), siteVeArama())
    }

    @Test
    fun pcVerisiKimlikDegisince() = baskaPcSonrasi(Yeniden.KIMLIK_DEGISTI) { it.sil(SilKapsami.PC) }

    @Test
    fun pcVerisiBastanYollaninca() = baskaPcSonrasi(Yeniden.BASTAN) { it.sil(SilKapsami.PC) }

    private fun gecmisiSil(ist: PcKanalIstemcisi) {
        val m = GozlemMotoru(depo, GozlemKaynaklari(SahteKullanim(), SahteAdim(), SahteSarj(), SahteAjanda()), SabitSaat(zaman("2026-03-12T21:00")))
        m.pcSilinince = { ist.sil(SilKapsami.PC) }
        Kaynak.entries.forEach { m.kaynagiSil(it) }
    }

    @Test
    fun butunGecmisKimlikDegisince() = baskaPcSonrasi(Yeniden.KIMLIK_DEGISTI, ::gecmisiSil)

    @Test
    fun butunGecmisBastanYollaninca() = baskaPcSonrasi(Yeniden.BASTAN, ::gecmisiSil)

    /** `sil` PC'ye ulaştı ama PC kayıtlarını yedekten geri yükledi (kimlik değişti): silinen yine gelmez. */
    @Test
    fun pcYedektenGeriYukleyinceDeGelmez() {
        pcDoldur()
        val ist = istemci()
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        val yedek = servisA.kayitlar.map { it.second }
        ist.sil(SilKapsami.PC)
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        assertTrue(servisA.kayitlar.isEmpty())
        yedek.forEach { servisA.yaz(it) }
        servisA.kimlikDegistir("a1b2c3d4e5f60718")
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        assertEquals(emptySet<UzakKayit>(), siteVeArama())
    }

    // ---- bedel ve sınırlar ---------------------------------------------------------------------------------------

    /** Kesin yeni kayıt hiç süzülmez: PC saati geri gitse de (ufuktan eski an) aynı günlükte sıra onu yeni bilir. */
    @Test
    fun yeniKayitPcSaatiGeriGitseDeGelir() {
        pcDoldur()
        val ist = istemci()
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        EzberGozlem.pcNesnesi(depo, MaddeTuru.ILGI_ARAMA, "kek", sil = true)
        val geriden = arama(0, "kek ve hava")
        servisA.yaz(geriden)
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        assertTrue("telefonun hiç görmediği kayıt", geriden in siteVeArama())
        // Ufuktan yeni kayıt baştan yollamada da gelir.
        val sonra = arama(50, "kek tarifi")
        servisA.yaz(sonra)
        servisA.kimlikDegistir("a1b2c3d4e5f60718")
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        assertEquals(setOf(hava, siteCom, siteOrg, geriden, sonra), siteVeArama())
    }

    /** Telefonun saati silmeden sonra ileri ya da geri atlasa da ufuk (PC saatiyle) yerinde durur. */
    @Test
    fun telefonSaatiAtlasaDaGelmez() {
        for (atlama in listOf(30L * 86_400_000L, -86_400_000L)) {
            depo.tabloYaz(PcKanalKaydi.TABLO, emptyMap())
            servisA.kayitlar.clear()
            servisA.gunlukId = "0f1e2d3c4b5a6978"
            simdi = servisA.saatMs
            pcDoldur()
            PcDefteri(depo).sil(SilKapsami.PC)
            val ist = istemci()
            assertTrue(ist.cek() is CekmeSonucu.Tamam)
            EzberGozlem.pcNesnesi(depo, MaddeTuru.ILGI_SITE, "example.com", sil = true)
            simdi += atlama
            servisA.kimlikDegistir("a1b2c3d4e5f60718")
            assertTrue(ist.cek() is CekmeSonucu.Tamam)
            assertFalse("atlama $atlama", siteCom in siteVeArama())
            assertTrue("atlama $atlama", siteOrg in siteVeArama())
        }
    }

    /**
     * Süreç parçanın kayıtlarını yazdıktan sonra, imleç ve ufuk yazılmadan öldü: yeniden çekme kaydı çiftlemez,
     * ufuk tamamlanır; sonraki silme baştan yollamada geri gelmez.
     */
    @Test
    fun kayitlarlaImlecArasindaCokunce() {
        pcDoldur()
        val coken = object : GozlemDeposu by depo {
            var coksun = true
            override fun tabloYaz(ad: String, icerik: Map<String, String>) {
                if (coksun && ad == PcKanalKaydi.TABLO && icerik.containsKey("gunluk_id") && PcDefteri(depo).adVar()) {
                    coksun = false
                    throw IllegalStateException("süreç öldü")
                }
                depo.tabloYaz(ad, icerik)
            }
        }
        assertTrue(istemci(coken).cek() is CekmeSonucu.Basarisiz)
        assertEquals("kayıtlar yazıldı, imleç yazılmadı", 6, defterdekiler().size)
        assertEquals(null, PcKanalKaydi.oku(depo).siteUfkuMs)
        val ist = istemci()
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        assertEquals(6, defterdekiler().size)
        assertEquals(kekKalibi.anMs, PcKanalKaydi.oku(depo).siteUfkuMs)
        EzberGozlem.pcNesnesi(depo, MaddeTuru.ILGI_ARAMA, "kek", sil = true)
        servisA.bastanYolla()
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        assertEquals(setOf(hava, siteCom, siteOrg), siteVeArama())
    }

    /** Ufuk kanal tablosunda yalnız an, günlük kimliği ve sıradır: hiçbir alan adı ya da sorgu parçası yok. */
    @Test
    fun ufukIcerikTasimaz() {
        pcDoldur()
        val ist = istemci()
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        EzberGozlem.pcNesnesi(depo, MaddeTuru.ILGI_ARAMA, "kek", sil = true)
        aktif = servisB
        kimlik.pcAcik = servisB.pcAcikDer
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        for (ad in listOf(PcKanalKaydi.TABLO, PcUfukArsivi.TABLO)) {
            val metin = depo.tablo(ad).toString()
            for (v in listOf("example", "kek", "Kek", "hava", "duckduckgo")) assertFalse(metin, v in metin)
        }
        assertEquals(1, depo.tablo(PcUfukArsivi.TABLO).size)
    }
}
