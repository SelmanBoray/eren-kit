package dev.eren.ajanda.gozlem

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Siteler ve aramalar (v2, Z10) sahte servise karşı uçtan uca: sürüm pazarlığı ve eski servise düşme, yeni kayıt
 * tiplerinin saklanması, tekilleştirilmesi, yükseltmede baştan çekmeden gelmesi, silinmesi (telefonda hemen,
 * PC'de ilk bağlantıda), `siteler` anahtarının okunup istenmesi, düşmanca girdiler. Her testten sonra yukarı
 * çerçevelerin hiçbiri alan adı ya da sorgu taşımamış olmalı.
 */
@Suppress("UNCHECKED_CAST")
class PcKanalSiteTest {
    private val kimlik = SahteKimlik()
    private val servis = SahteGozlemServisi(kimlik.anahtar.public).also { kimlik.pcAcik = it.pcAcikDer }
    private val depo = BellekGozlemDeposu()
    private val simdi = servis.saatMs

    private fun istemci() = PcKanalIstemcisi(depo, kimlik, servis.acici, { simdi }, PcKanalAyarlari(yanitSuresiMs = 2_000))

    private val T0 = 1_790_000_000_000L
    private val SORGU = "kek tarifi kolay"
    private fun dilim(i: Int) = PcDilimi(T0 + i * 60_000L, T0 + (i + 1) * 60_000L, "code.exe", "Visual Studio Code", "uretkenlik")
    private fun ziyaret(i: Int, alan: String = "example.com") = PcZiyareti(T0 + i * 60_000L, T0 + i * 60_000L + 30_000, alan, 3)
    private fun arama(i: Int, sorgu: String = SORGU) = PcAramasi(T0 + i * 60_000L, "duckduckgo", sorgu)

    private fun hepsi(ist: PcKanalIstemcisi) = ist.defter.kayitlar(0, Long.MAX_VALUE / 4)
    private fun gelen() = servis.gelenler.map { KanalJson.oku(it) as Map<String, Any?> }

    @After
    fun gizlilik() {
        assertEquals("şemaya uymayan yukarı çerçeve", emptyList<String>(), servis.gecersizler)
        for (m in servis.gelenler) {
            for (veri in listOf("example", "kek", "tarifi", "duckduckgo", "pc_ziyaret", "pc_arama", "$T0")) assertFalse(m, veri in m)
        }
    }

    @Test
    fun surum2IleSitelerVeAramalarGelirVeTekillesir() {
        servis.pcAcik = true
        servis.siteler = true
        servis.yaz(dilim(0))
        servis.yaz(ziyaret(1))
        servis.yaz(arama(2))
        val ist = istemci()
        assertEquals(CekmeSonucu.Tamam(3, 2, true), ist.cek())
        assertTrue(gelen().all { it["v"] == 2L })
        assertEquals(listOf(dilim(0), ziyaret(1), arama(2)), hepsi(ist))
        val d = ist.durum()
        assertEquals(true, d.pcSiteler)
        assertEquals(true, d.sitelerDestekli)
        // PC okuma ile imleç yazımı arasında çöktü: aynı kayıtlar yeni sırayla bir daha gelir; kimlik aynı, tek durur.
        servis.yaz(ziyaret(1))
        servis.yaz(arama(2))
        assertEquals(CekmeSonucu.Tamam(0, 2, true), ist.cek())
        assertEquals(3, hepsi(ist).size)
        // Ziyaret PC'nin "son verisi"ni ve "durmuş" hesabını değiştirmez (yalnız öndeki uygulama ve hâl).
        assertEquals(dilim(0).bitMs, ist.durum().sonVeriMs)
    }

    @Test
    fun eskiServiseSurum1IleDuserSitelerBilinmez() {
        servis.surumler = setOf(1L)
        servis.pcAcik = true
        servis.yaz(dilim(0))
        val ist = istemci()
        assertEquals(CekmeSonucu.Tamam(1, 2, true), ist.cek())
        val hellolar = gelen().filter { it["type"] == "hello" }.map { it["v"] }
        assertEquals("önce 2, ret, sonra 1", listOf(2L, 1L), hellolar)
        assertTrue(gelen().drop(1).all { it["v"] == 1L })
        assertEquals(listOf(dilim(0)), hepsi(ist))
        val d = ist.durum()
        assertEquals(PcKanalOzeti.CALISIYOR, d.ozet)
        assertNull("eski servis siteleri bildirmez: bilinmiyor", d.pcSiteler)
        assertEquals(false, d.sitelerDestekli)

        // Siteleri açma isteği sürüm 1'de gidemez: kaynak anahtarı gider, siteler kısmı düşer, kuyruk boşalır.
        ist.ayarIste(acik = true, siteler = true)
        servis.gelenler.clear()
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        val ayar = gelen().single { it["type"] == "ayar" }
        assertEquals(1L, ayar["v"])
        assertFalse(ayar.containsKey("siteler"))
        assertNull(ist.durum().bekleyenAyar)
        assertFalse(servis.siteler)
    }

    @Test
    fun ikiSurumuDeReddedenServisEski() {
        servis.helloHatasi = GozlemKanalHatasi.PROTOKOL_UYUMSUZ
        val ist = istemci()
        assertEquals(CekmeSonucu.Basarisiz(PcKanalHatasi.SERVIS_ESKI), ist.cek())
        assertEquals(listOf(2L, 1L), gelen().filter { it["type"] == "hello" }.map { it["v"] })
        assertEquals(PcKanalOzeti.SERVIS_ESKI, ist.durum().ozet)
        // Yalnız daha yeni sürüm konuşan servis kendi sürümüyle reddeder: uygulama eski, sürüm düşürülmez.
        servis.helloHatasi = null
        servis.surumler = setOf(3L)
        servis.gelenler.clear()
        assertEquals(CekmeSonucu.Basarisiz(PcKanalHatasi.UYGULAMA_ESKI), ist.cek())
        assertEquals(listOf(2L), gelen().filter { it["type"] == "hello" }.map { it["v"] })
        // Kimlikten sonraki 1002 sürüm düşürmez: tek bağlantı.
        servis.surumler = setOf(1L, 2L)
        servis.kapanisKodu1002 = true
        servis.gelenler.clear()
        assertEquals(CekmeSonucu.Basarisiz(PcKanalHatasi.SERVIS_ESKI), ist.cek())
        assertEquals(listOf(2L), gelen().filter { it["type"] == "hello" }.map { it["v"] })
    }

    @Test
    fun eskiYoldakiKayitlarYukseltmedeBastanCekmedenGelir() {
        servis.pcAcik = true
        servis.surumler = setOf(1L)
        servis.yaz(dilim(0))
        servis.yaz(ziyaret(1))
        servis.yaz(arama(2))
        servis.yaz(dilim(3))
        val ist = istemci()
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        assertEquals(listOf(dilim(0), dilim(3)), hepsi(ist))
        // Taşınamayan kayıt teslim alınmış sayılmaz.
        assertEquals(1L, servis.teslim)
        servis.teslimEdilenleriSil()

        servis.surumler = setOf(1L, 2L)
        servis.gelenler.clear()
        val r = ist.cek() as CekmeSonucu.Tamam
        assertEquals(2, r.yeniKayit)
        assertEquals(listOf(dilim(0), ziyaret(1), arama(2), dilim(3)), hepsi(ist))
        // İlk iste teslim noktasından okudu; dilim 3 yeniden geldi ama kimlikle tekilleşti.
        assertEquals(servis.sonSira, servis.teslim)
        assertEquals(true, ist.durum().sitelerDestekli)
    }

    @Test
    fun sitelerAnahtariIstenirVeOkunur() {
        servis.pcAcik = true
        val ist = istemci()
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        assertEquals(false, ist.durum().pcSiteler)
        ist.ayarIste(acik = true, siteler = true)
        assertEquals("bekleyen istek etkin değerdir", true, ist.durum().pcSiteler)
        servis.gelenler.clear()
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        val ayar = gelen().single { it["type"] == "ayar" }
        assertEquals(mapOf("v" to 2L, "type" to "ayar", "kaynak" to "pc", "acik" to true, "basliklar" to null, "siteler" to true).filterValues { it != null }, ayar)
        assertTrue(servis.siteler)
        assertEquals(true, ist.durum().pcSiteler)
        assertNull(ist.durum().bekleyenAyar)
        // Başlıklar isteği bekleyen siteler isteğini silmez; PC'deki değişiklik welcome ile okunur.
        ist.ayarIste(acik = true, siteler = false)
        ist.ayarIste(acik = true, basliklar = false)
        assertEquals(PcAyari(true, false, false), ist.durum().bekleyenAyar)
        // Tablo kalıcı: yeniden okunan hâl aynı.
        assertEquals(PcAyari(true, false, false), PcKanalKaydi.oku(depo).ayar)
    }

    @Test
    fun silmeSiteVeAramalariHerIkiTaraftaSiler() {
        servis.pcAcik = true
        servis.siteler = true
        servis.yaz(dilim(0))
        servis.yaz(ziyaret(1))
        servis.yaz(arama(2))
        val ist = istemci()
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        assertEquals(3, hepsi(ist).size)
        // PC'de teslim edilmiş kayıtlar henüz duruyor (7 gün); kimlik değişince baştan gelecekler.
        ist.sil(SilKapsami.PC)
        assertEquals(emptyList<UzakKayit>(), hepsi(ist))
        assertFalse(ist.defter.adVar())
        servis.kimlikDegistir("a1b2c3d4e5f60718")
        servis.gelenler.clear()
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        assertEquals(listOf("hello", "auth_response", "sil", "iste"), gelen().map { it["type"] })
        assertEquals("silinen geri gelmez", emptyList<UzakKayit>(), hepsi(ist))
        assertTrue(servis.kayitlar.isEmpty())
    }

    @Test
    fun aramalar90GundeGiderSitelerKalir() {
        servis.siteler = true
        servis.yaz(ziyaret(1))
        servis.yaz(arama(2))
        val ist = istemci()
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        assertTrue(ist.defter.adVar())
        assertTrue(ist.saatlikGerekli())
        ist.defter.adlariBuda(T0 + 10 * 86_400_000L)
        assertEquals(listOf(ziyaret(1)), hepsi(ist))
        assertFalse(ist.defter.adVar())
    }

    /** Düşmanca kayıt bütün parçayı geçersiz kılar: hiçbir şey yazılmaz, imleç ilerlemez. */
    @Test
    fun dusmancaGirdilerParcayiReddeder() {
        val ist = istemci()
        val kotuler = listOf(
            """{"tip":"pc_ziyaret","sira":1,"an_ms":1,"son_ms":2,"alan":"exa‮mple.com","adet":1}""",
            """{"tip":"pc_ziyaret","sira":1,"an_ms":1,"son_ms":2,"alan":"${"a".repeat(250)}.com","adet":1}""",
            """{"tip":"pc_ziyaret","sira":1,"an_ms":1,"son_ms":2,"alan":"example.com","adet":100001}""",
            """{"tip":"pc_ziyaret","sira":1,"an_ms":1,"son_ms":2,"alan":"example.com","adet":1${"0".repeat(5000)}}""",
            """{"tip":"pc_ziyaret","sira":1,"an_ms":1,"son_ms":2,"alan":"xn--80ak6aa92e.com\u0000","adet":1}""",
            """{"tip":"pc_arama","sira":1,"an_ms":1,"motor":"google","sorgu":"bir iki"}""",
            """{"tip":"pc_arama","sira":1,"an_ms":1,"motor":"google","sorgu":"${"ş".repeat(201)}"}""",
            """{"tip":"pc_arama","sira":1,"an_ms":1,"motor":"go ogle","sorgu":"x"}""",
            """{"tip":"pc_arama","sira":1,"an_ms":1,"motor":"google","sorgu":"x","adres":"https://example.com/?q=x"}""",
        )
        for (k in kotuler) {
            servis.hamIsteYaniti = """{"v":2,"type":"parca","gunluk_id":"0f1e2d3c4b5a6978","kayitlar":[$k],"son_sira":1,"devami":false}"""
            assertEquals(k, CekmeSonucu.Basarisiz(PcKanalHatasi.PROTOKOL_HATASI), ist.cek())
            assertEquals(emptyList<UzakKayit>(), hepsi(ist))
            assertEquals(0L, PcKanalKaydi.oku(depo).imlec)
        }
        // Sürüm 1 bağlantısında yeni tipler şemaya uymaz. Yukarıdaki bağlantılar sürüm 2'de kimlik buldu: bu PC'ye
        // karşı artık sürüm 1'e düşülmez (PcKanalSurumSertlikTest); sürüm 1 bağlantısını kurmak için o bilgi silinir.
        depo.tabloYaz(PcKanalKaydi.TABLO, PcKanalKaydi.oku(depo).copy(servisSurumu = null).tablo())
        servis.hamIsteYaniti = null
        servis.surumler = setOf(1L)
        servis.hamIsteYaniti = """{"v":1,"type":"parca","gunluk_id":"0f1e2d3c4b5a6978","kayitlar":[{"tip":"pc_arama","sira":1,"an_ms":1,"motor":"google","sorgu":"x"}],"son_sira":1,"devami":false}"""
        assertEquals(CekmeSonucu.Basarisiz(PcKanalHatasi.PROTOKOL_HATASI), ist.cek())
        assertEquals(emptyList<UzakKayit>(), hepsi(ist))
    }

    /** Yön işareti taşıyan sorgu şemaya uyar (PC atar ama telefon güvenmez): saklanır, ekranda temizlenir. */
    @Test
    fun yonIsaretliSorguSaklanirAmaHamGosterilmez() {
        val kotu = "a‮b⁦c‏d"
        servis.yaz(arama(1, kotu))
        val ist = istemci()
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        assertEquals(kotu, (hepsi(ist).single() as PcAramasi).sorgu)
    }
}
