package dev.eren.ajanda.gozlem

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `/gozlem` istemcisi süreç içi sahte servise karşı (gerçek sözleşme, gerçek P-256 imzaları): kimlik, parçalı
 * çekme, kopunca sürme, teslim onayı, günlük kimliği değişimi, ayar ve sil kuyruğu, retler, saat farkı, durumlar.
 * Her testten sonra servisin aldığı bütün yukarı çerçeveler yukarı şemadan geçmiş ve hiçbiri kayıt verisi
 * taşımamış olmalı ([gizlilik]).
 */
@Suppress("UNCHECKED_CAST")
class PcKanalUctanUcaTest {
    private val kimlik = SahteKimlik()
    private val servis = SahteGozlemServisi(kimlik.anahtar.public).also { kimlik.pcAcik = it.pcAcikDer }
    private val depo = BellekGozlemDeposu()
    private var simdi = servis.saatMs

    private fun istemci(azami: Int? = null, yanitMs: Long = 2_000) =
        PcKanalIstemcisi(depo, kimlik, servis.acici, { simdi }, PcKanalAyarlari(yanitSuresiMs = yanitMs, azami = azami))

    private val T0 = 1_790_000_000_000L
    private fun dilim(i: Int, baslik: String? = null) =
        PcDilimi(T0 + i * 60_000L, T0 + (i + 1) * 60_000L, "code.exe", "Visual Studio Code", "uretkenlik", baslik = baslik)

    private fun yaz(n: Int, bas: Int = 0) = repeat(n) { servis.yaz(dilim(bas + it)) }
    private fun hepsi(ist: PcKanalIstemcisi) = ist.defter.kayitlar(0, Long.MAX_VALUE / 4)
    private fun turler() = servis.gelenler.map { (KanalJson.oku(it) as Map<String, Any?>)["type"] }
    private fun isteler() = servis.gelenler.map { KanalJson.oku(it) as Map<String, Any?> }.filter { it["type"] == "iste" }

    @After
    fun gizlilik() {
        assertEquals("şemaya uymayan yukarı çerçeve", emptyList<String>(), servis.gecersizler)
        for (m in servis.gelenler) {
            assertTrue(m, GozlemYukariDenetci.denetle(m) is Cozum.Tamam)
            for (veri in listOf("code.exe", "Visual Studio Code", "uretkenlik", "Gizli Video", "izlendi", "$T0")) assertFalse(m, veri in m)
        }
    }

    @Test
    fun ilkCekmeKimlikParcalarVeTeslim() {
        servis.pcAcik = true
        yaz(1100)
        servis.yaz(PcHali(T0, T0 + 1100 * 60_000L, PcHalTuru.IZLENDI))
        val ist = istemci()
        assertEquals(CekmeSonucu.Tamam(yeniKayit = 1101, parca = 4, bitti = true), ist.cek())
        assertEquals(listOf("ws://100.64.0.7:8787/gozlem"), servis.adresler)
        assertEquals(listOf("hello", "auth_response", "iste", "iste", "iste", "iste"), turler())
        assertEquals(listOf(0L, 500L, 1000L, 1101L), isteler().map { it["sonra_sira"] })
        assertEquals(setOf("0f1e2d3c4b5a6978"), isteler().map { it["gunluk_id"] }.toSet())
        assertEquals(1101, hepsi(ist).size)
        // Son, boş parçayı getiren iste her şeyi onayladı.
        assertEquals(servis.sonSira, servis.teslim)
        assertEquals(listOf(1000), servis.kapanislar)
        val d = ist.durum()
        assertEquals(PcKanalOzeti.CALISIYOR, d.ozet)
        assertEquals(T0 + 1100 * 60_000L, d.sonVeriMs)
        assertEquals(simdi, d.sonBasariMs)

        // İkinci çekme: tek iste, yeni kayıt yok.
        servis.gelenler.clear()
        assertEquals(CekmeSonucu.Tamam(0, 1, true), ist.cek())
        assertEquals(listOf("hello", "auth_response", "iste"), turler())
        assertEquals(1101L, isteler().single()["sonra_sira"])
    }

    @Test
    fun kopanCekmeKaldigiImlectenSurerVeOnayYalnizYazilaniKapsar() {
        yaz(350)
        servis.kopmaParcadan = 2
        val ist = istemci(azami = 100)
        assertEquals(CekmeSonucu.Basarisiz(PcKanalHatasi.ULASILAMADI), ist.cek())
        assertEquals(200, hepsi(ist).size)
        // İkinci parçanın imleci henüz iste olarak gitmedi: PC yalnız ilk parçayı teslim edilmiş sayar.
        assertEquals(100L, servis.teslim)
        assertEquals(PcKanalOzeti.ULASILAMADI, ist.durum().ozet)
        assertEquals(dilim(199).bitMs, ist.durum().sonVeriMs)

        servis.kopmaParcadan = null
        servis.gelenler.clear()
        val yeni = istemci(azami = 100) // süreç yeniden başladı: imleç depodan
        // Sürüm 2 bağlantısının ilk iste'si teslim noktasını (100) aşıyor: PC oradan okur, onaylamaz (GOZLEM.md
        // "Sürümler"): yarım kalan parça bir kez daha gelir (fazladan bir parça), kimlikle tekilleşir.
        assertEquals(CekmeSonucu.Tamam(150, 4, true), yeni.cek())
        assertEquals(200L, isteler().first()["sonra_sira"])
        assertEquals(350, hepsi(yeni).size)
        assertEquals(350L, servis.teslim)
        // PC teslim edilenleri siler: telefon hiçbirini kaybetmez.
        servis.teslimEdilenleriSil()
        yeni.cek()
        assertEquals(350, hepsi(yeni).size)
        assertEquals(PcKanalOzeti.KAPALI, yeni.durum().ozet)
    }

    @Test
    fun gunlukKimligiDegisinceHicbirKayitKaybolmazVeCiftlenmez() {
        yaz(100)
        val ist = istemci()
        ist.cek()
        // PC ilk 60'ı sildi (teslimden 7 gün sonra), 20 yeni yazdı, sonra durum dosyası kayboldu.
        servis.kayitlar.removeAll { it.first <= 60 }
        yaz(20, bas = 100)
        servis.kimlikDegistir("a1b2c3d4e5f60718")
        servis.gelenler.clear()
        assertEquals(CekmeSonucu.Tamam(20, 2, true), ist.cek())
        val ilk = isteler().first()
        assertEquals("a1b2c3d4e5f60718", ilk["gunluk_id"])
        assertEquals(0L, ilk["sonra_sira"])
        val k = hepsi(ist)
        assertEquals(120, k.size)
        assertEquals(k.size, k.map { it.anahtar() }.toSet().size)
        assertEquals((0 until 120).map { dilim(it) }, k)

        // Kimlik çekmenin ortasında değişirse (welcome'dan sonra) parçanın kimliği alınır.
        servis.isteOncesi = { n -> if (n == 1) servis.kimlikDegistir("00112233445566ff") }
        assertEquals(CekmeSonucu.Tamam(0, 2, true), ist.cek())
        assertEquals("00112233445566ff", PcKanalKaydi.oku(depo).gunlukId)
        assertEquals(servis.sonSira, PcKanalKaydi.oku(depo).imlec)
        assertEquals(120, hepsi(ist).size)
    }

    /** (23aec49 a) İmleç PC'nin son sırasını aşarsa PC onaysız baştan verir; `son_sira` geri gelir ve öyle saklanır. */
    @Test
    fun imlecGeriGelirseVerildigiGibiSaklanirTekillesir() {
        yaz(30)
        val ist = istemci()
        ist.cek()
        assertEquals(30L, PcKanalKaydi.oku(depo).imlec)
        // PC'nin sayacı geriye gitti (aynı günlük kimliği): elinde yalnız ilk 10 kayıt var.
        servis.kayitlar.removeAll { it.first > 10 }
        servis.sonSira = 10
        servis.teslim = 0
        servis.gelenler.clear()
        assertEquals(CekmeSonucu.Tamam(0, 2, true), ist.cek())
        assertEquals(listOf(30L, 10L), isteler().map { it["sonra_sira"] })
        assertEquals(10L, PcKanalKaydi.oku(depo).imlec)
        assertEquals(30, hepsi(ist).size)
        // İlk iste (30) onaylamadı; ikincisi (10) onayladı.
        assertEquals(10L, servis.teslim)
    }

    /** (23aec49 c) Atlanan kayıt imleci ilerletir; boş ama devamlı parçada sürülür, boş ve bitmiş parçada durulur. */
    @Test
    fun atlananKayitVeBosDevamliParca() {
        yaz(12)
        servis.atlanan += (1L..5L) + 10L
        val ist = istemci(azami = 5)
        assertEquals(CekmeSonucu.Tamam(6, 4, true), ist.cek())
        assertEquals(listOf(0L, 5L, 10L, 12L), isteler().map { it["sonra_sira"] })
        assertEquals(listOf(5, 6, 7, 8, 10, 11).map { dilim(it) }, hepsi(ist))
        assertEquals(12L, PcKanalKaydi.oku(depo).imlec)
        assertEquals(12L, servis.teslim)
    }

    @Test
    fun ayarVeSilKuyruguBaglantiGelinceIstedenOnceGider() {
        yaz(10)
        istemci().cek()
        assertEquals(10, hepsi(istemci()).size)
        servis.erisilemez = true
        val ist = istemci()
        ist.ayarIste(acik = true)
        ist.ayarIste(acik = false, basliklar = false)
        ist.ayarIste(acik = true) // art arda açıp kapama son hâle iner; başlık isteği korunur
        ist.sil()
        assertTrue("telefondaki kopya hemen silinir", hepsi(ist).isEmpty())
        assertEquals(CekmeSonucu.Basarisiz(PcKanalHatasi.ULASILAMADI), ist.cek())

        // Kuyruk kalıcı: yeni süreçte de bekliyor.
        val sonra = istemci()
        assertEquals(PcAyari(true, false), sonra.durum().bekleyenAyar)
        assertEquals(SilKapsami.PC, sonra.durum().bekleyenSil)
        assertEquals(true, sonra.durum().pcAcik)
        assertTrue(sonra.saatlikGerekli())

        servis.erisilemez = false
        servis.gelenler.clear()
        assertTrue(sonra.cek() is CekmeSonucu.Tamam)
        assertEquals(listOf("hello", "auth_response", "ayar", "sil", "iste"), turler())
        assertTrue(servis.pcAcik)
        assertFalse(servis.basliklar)
        assertTrue(servis.kayitlar.isEmpty())
        assertTrue(hepsi(sonra).isEmpty())
        val d = sonra.durum()
        assertNull(d.bekleyenAyar)
        assertNull(d.bekleyenSil)
        assertEquals(true, d.pcAcik)
        assertEquals(false, d.pcBasliklar)

        // PC dakikada 10 ayar kabul eder: hemen ardından gelen ayar bu bağlantıda yollanmaz, kuyrukta bekler.
        sonra.ayarIste(acik = false)
        servis.gelenler.clear()
        sonra.cek()
        assertFalse("ayar" in turler())
        assertTrue(sonra.ayarBekleMs() > 0)
        assertEquals(PcAyari(false, null), sonra.durum().bekleyenAyar)
    }

    @Test
    fun yerelSilmeSurenCekmeyiKeserSilinenGeriGelmez() {
        yaz(30)
        val ist = istemci(azami = 10)
        servis.isteOncesi = { n -> if (n == 2) ist.sil() }
        assertEquals(CekmeSonucu.Kesildi, ist.cek())
        assertTrue(hepsi(ist).isEmpty())
        assertEquals(10L, PcKanalKaydi.oku(depo).imlec)
        servis.isteOncesi = null
        // Kimlik değişse de baştan çekme silineni getirmez: sil iste'den önce gider.
        servis.kimlikDegistir("a1b2c3d4e5f60718")
        servis.gelenler.clear()
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        assertEquals(listOf("hello", "auth_response", "sil", "iste"), turler())
        assertTrue(hepsi(ist).isEmpty())
    }

    @Test
    fun servisRetleriVeTelefonunYaptigi() {
        val beklenen = mapOf(
            GozlemKanalHatasi.PROTOKOL_UYUMSUZ to (PcKanalHatasi.SERVIS_ESKI to PcKanalOzeti.SERVIS_ESKI),
            GozlemKanalHatasi.GECERSIZ_MESAJ to (PcKanalHatasi.ISTEMCI_HATASI to PcKanalOzeti.HATA),
            GozlemKanalHatasi.MESAJ_COK_BUYUK to (PcKanalHatasi.ISTEMCI_HATASI to PcKanalOzeti.HATA),
            GozlemKanalHatasi.ZAMAN_ASIMI to (PcKanalHatasi.SONRA_DENE to PcKanalOzeti.ULASILAMADI),
            GozlemKanalHatasi.IC_HATA to (PcKanalHatasi.SONRA_DENE to PcKanalOzeti.ULASILAMADI),
            GozlemKanalHatasi.YETKISIZ to (PcKanalHatasi.ISTEMCI_HATASI to PcKanalOzeti.HATA),
            GozlemKanalHatasi.IMZA_GECERSIZ to (PcKanalHatasi.IMZA_REDDEDILDI to PcKanalOzeti.HATA),
            GozlemKanalHatasi.IP_UYUSMUYOR to (PcKanalHatasi.ADRES_DEGISTI to PcKanalOzeti.HATA),
            GozlemKanalHatasi.CIHAZ_BILINMIYOR to (PcKanalHatasi.CIHAZ_BILINMIYOR to PcKanalOzeti.ESLESMEDI),
            GozlemKanalHatasi.KANAL_DESTEKLENMIYOR to (PcKanalHatasi.ISTEMCI_HATASI to PcKanalOzeti.HATA),
        )
        assertEquals(GozlemKanalHatasi.entries.toSet(), beklenen.keys)
        val ist = istemci()
        for ((kod, b) in beklenen) {
            servis.helloHatasi = kod
            servis.gelenler.clear()
            assertEquals(kod.name, CekmeSonucu.Basarisiz(b.first), ist.cek())
            // `protokol_uyumsuz` kimlikten önce: istemci bir alt sürümle bir kez daha dener (GOZLEM.md "Sürümler").
            val hellolar = if (kod == GozlemKanalHatasi.PROTOKOL_UYUMSUZ) listOf("hello", "hello") else listOf("hello")
            assertEquals(kod.name, hellolar, turler())
            assertEquals(kod.name, b.second, ist.durum().ozet)
            assertEquals(kod.name, b.first, ist.durum().sonHata)
        }
        // Gerçek telefon imzası PC'de tutmazsa: cihazın anahtarı eşleşmedekinden başka.
        servis.helloHatasi = null
        val baska = SahteKimlik()
        val ist2 = PcKanalIstemcisi(depo, object : PcKimligi by baska {
            override fun eslesme() = kimlik.eslesme()
        }, servis.acici, { simdi })
        assertEquals(CekmeSonucu.Basarisiz(PcKanalHatasi.IMZA_REDDEDILDI), ist2.cek())

        // Kimlikten sonraki geçici hata imleci değiştirmez.
        yaz(30)
        val ist3 = istemci(azami = 10)
        servis.isteOncesi = { n -> servis.isteHatasi = if (n == 3) GozlemKanalHatasi.IC_HATA else null }
        assertEquals(CekmeSonucu.Basarisiz(PcKanalHatasi.SONRA_DENE), ist3.cek())
        assertEquals(20L, PcKanalKaydi.oku(depo).imlec)
        assertEquals(20, hepsi(ist3).size)
    }

    @Test
    fun pcImzasiTutmazsaYanitYollanmazVeriAlinmaz() {
        yaz(5)
        servis.bozukPcImzasi = true
        assertEquals(CekmeSonucu.Basarisiz(PcKanalHatasi.PC_IMZASI_TUTMADI), istemci().cek())
        assertEquals(listOf("hello"), turler())
        servis.bozukPcImzasi = false
        kimlik.pcAcik = SahteGozlemServisi(kimlik.anahtar.public).pcAcikDer // başka bir PC'nin anahtarı
        assertEquals(CekmeSonucu.Basarisiz(PcKanalHatasi.PC_IMZASI_TUTMADI), istemci().cek())
        assertTrue(hepsi(istemci()).isEmpty())
        assertEquals(PcKanalOzeti.HATA, istemci().durum().ozet)
    }

    @Test
    fun eskiServisYeniServisVeBozukCerceve() {
        servis.yolYok = true
        assertEquals(CekmeSonucu.Basarisiz(PcKanalHatasi.SERVIS_ESKI), istemci().cek())
        assertEquals(PcKanalOzeti.SERVIS_ESKI, istemci().durum().ozet)
        servis.yolYok = false
        servis.kapanisKodu1002 = true
        assertEquals(CekmeSonucu.Basarisiz(PcKanalHatasi.SERVIS_ESKI), istemci().cek())
        servis.kapanisKodu1002 = false
        servis.hamIsteYaniti = """{"v":3,"type":"welcome","gunluk_id":"0f1e2d3c4b5a6978","son_sira":0,"server_time_ms":1,"kaynaklar":[]}"""
        assertEquals(CekmeSonucu.Basarisiz(PcKanalHatasi.UYGULAMA_ESKI), istemci().cek())
        servis.hamIsteYaniti = """{"v":2,"type":"parca","gunluk_id":"0f1e2d3c4b5a6978","kayitlar":[{"tip":"ekran","sira":41}],"son_sira":41,"devami":false}"""
        assertEquals(CekmeSonucu.Basarisiz(PcKanalHatasi.PROTOKOL_HATASI), istemci().cek())
        assertEquals(1008, servis.kapanislar.last())
        // Aynı imleci yankılayan "devamı var" parçası sonsuz döngü değil, hata.
        servis.hamIsteYaniti = """{"v":2,"type":"parca","gunluk_id":"0f1e2d3c4b5a6978","kayitlar":[],"son_sira":0,"devami":true}"""
        assertEquals(CekmeSonucu.Basarisiz(PcKanalHatasi.PROTOKOL_HATASI), istemci().cek())
        // Bağlantının sürümünden başka `v` (sürüm 2 bağlantısında `v:1` parça): sürüm uyuşmazlığı.
        servis.hamIsteYaniti = """{"v":1,"type":"parca","gunluk_id":"0f1e2d3c4b5a6978","kayitlar":[],"son_sira":0,"devami":false}"""
        assertEquals(CekmeSonucu.Basarisiz(PcKanalHatasi.UYGULAMA_ESKI), istemci().cek())
        servis.hamIsteYaniti = """{"v":2,"type":"parca","gunluk_id":"0f1e2d3c4b5a6978","kayitlar":[],"son_sira":0,"devami":true}"""
        assertEquals(CekmeSonucu.Basarisiz(PcKanalHatasi.PROTOKOL_HATASI), istemci().cek())
        servis.hamIsteYaniti = null
        servis.susIste = true
        assertEquals(CekmeSonucu.Basarisiz(PcKanalHatasi.ULASILAMADI), istemci(yanitMs = 200).cek())
    }

    @Test
    fun eslesmemisTelefonBaglanmazYazmaz() {
        kimlik.eslesti = false
        val ist = istemci()
        assertEquals(CekmeSonucu.Basarisiz(PcKanalHatasi.ESLESMEDI), ist.cek())
        assertEquals(0L, depo.surum)
        assertTrue(servis.adresler.isEmpty())
        assertEquals(PcKanalOzeti.ESLESMEDI, ist.durum().ozet)
        assertFalse(ist.saatlikGerekli())

        kimlik.eslesti = true
        kimlik.pcAcik = null
        assertEquals(CekmeSonucu.Basarisiz(PcKanalHatasi.PC_ANAHTARI_YOK), ist.cek())
        assertTrue(servis.adresler.isEmpty())
        assertEquals(PcKanalOzeti.HENUZ_YOK, ist.durum().ozet)
    }

    @Test
    fun saatFarki() {
        val ist = istemci()
        for ((fark, etkin, uyusmuyor) in listOf(Triple(20_000L, 0L, false), Triple(-120_000L, -120_000L, false), Triple(600_000L, 600_000L, true))) {
            servis.saatMs = simdi + fark
            ist.cek()
            val d = ist.durum()
            assertEquals(fark, d.saatFarkiMs)
            assertEquals(etkin, d.etkinSaatFarkiMs)
            assertEquals(uyusmuyor, d.saatUyusmuyor)
        }
    }

    /** "Durmuş" yalnız iki bağlantıda (20 dakika arayla) PC açıkken 30 dakikadır veri gelmediyse. */
    @Test
    fun durmusVeOtekiDurumlar() {
        val ist = istemci()
        assertEquals(PcKanalOzeti.HENUZ_YOK, ist.durum().ozet)
        servis.pcAcik = true
        yaz(1) // T0 .. T0+1dk
        servis.saatMs = T0 + 40 * 60_000L
        ist.cek()
        assertEquals("tek gözlem yetmez", PcKanalOzeti.CALISIYOR, ist.durum().ozet)
        servis.saatMs = T0 + 61 * 60_000L
        ist.cek()
        assertEquals(PcKanalOzeti.DURMUS, ist.durum().ozet)
        assertEquals(T0 + 60_000L, ist.durum().sonVeriMs)
        servis.yaz(PcHali(T0 + 50 * 60_000L, T0 + 60 * 60_000L, PcHalTuru.IZLENDI))
        servis.saatMs = T0 + 62 * 60_000L
        ist.cek()
        assertEquals(PcKanalOzeti.CALISIYOR, ist.durum().ozet)
        servis.pcAcik = false
        ist.cek()
        assertEquals(PcKanalOzeti.KAPALI, ist.durum().ozet)
        assertFalse(ist.saatlikGerekli())
        servis.erisilemez = true
        ist.cek()
        val d = ist.durum()
        assertEquals(PcKanalOzeti.ULASILAMADI, d.ozet)
        assertEquals(T0 + 60 * 60_000L, d.sonVeriMs)
    }

    /**
     * İnceleme 1: aynı PC'ye yeniden eşleşmek (yeni `device_id`, PC'nin anahtarı aynı) bekleyen silmeyi ve kapatmayı
     * düşürmez, imleci sıfırlamaz. PC'nin günlüğü, imleç onayı ve `sil` cihaz başına değil PC başınadır (GOZLEM.md
     * "Birden çok ajanda cihazı"): kuyruk aynı PC'ye gitmelidir.
     */
    @Test
    fun ayniPcyeYenidenEslesinceKuyrukVeImlecKalir() {
        servis.pcAcik = true
        yaz(5)
        val ist = istemci()
        ist.cek()
        servis.erisilemez = true
        ist.ayarIste(acik = false)
        ist.sil()
        assertEquals(CekmeSonucu.Basarisiz(PcKanalHatasi.ULASILAMADI), ist.cek())
        // Eşleşme kaldırıldı, sonra aynı PC'ye yeniden eşleşildi.
        kimlik.eslesti = false
        assertEquals(CekmeSonucu.Basarisiz(PcKanalHatasi.ESLESMEDI), ist.cek())
        kimlik.eslesti = true
        kimlik.deviceId = "aj-2"
        servis.cihazId = "aj-2"
        servis.erisilemez = false
        servis.gelenler.clear()
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        assertEquals(listOf("hello", "auth_response", "ayar", "sil", "iste"), turler())
        assertEquals(5L, isteler().single()["sonra_sira"])
        assertFalse("kapatma PC'ye gitti", servis.pcAcik)
        assertTrue("PC'deki kopya silindi", servis.kayitlar.isEmpty())
        assertTrue("silinen geri gelmedi", hepsi(ist).isEmpty())
        assertNull(ist.durum().bekleyenSil)
        assertNull(ist.durum().bekleyenAyar)
    }

    /**
     * Gerçekten başka bir PC (başka anahtar): eski PC'nin kuyruğu ona gitmez (onun verisini silmek, onu kapatmak
     * yanlış olurdu), imleç baştan; eski PC'den gelmiş kayıtlar kullanıcının geçmişidir, telefonda kalır.
     */
    @Test
    fun baskaPcyeEslesinceKuyrukTasinmazDefterKalir() {
        yaz(5)
        val ist = istemci()
        ist.cek()
        ist.ayarIste(acik = true)
        servis.erisilemez = true
        ist.cek()
        val servis2 = SahteGozlemServisi(kimlik.anahtar.public, "aj-2").also { kimlik.pcAcik = it.pcAcikDer }
        servis2.yaz(dilim(100))
        kimlik.deviceId = "aj-2"
        val ist2 = PcKanalIstemcisi(depo, kimlik, servis2.acici, { simdi })
        assertTrue(ist2.cek() is CekmeSonucu.Tamam)
        assertFalse(servis2.gelenler.any { "\"ayar\"" in it })
        assertEquals(0L, (KanalJson.oku(servis2.gelenler.first { "\"iste\"" in it }) as Map<String, Any?>)["sonra_sira"])
        assertEquals(6, hepsi(ist2).size)
        assertNull(ist2.durum().bekleyenAyar)

        // Bekleyen silme de başka PC'ye gitmez: onun verisi silinmez.
        servis2.erisilemez = true
        ist2.sil()
        ist2.cek()
        val servis3 = SahteGozlemServisi(kimlik.anahtar.public, "aj-3").also { kimlik.pcAcik = it.pcAcikDer }
        servis3.yaz(dilim(200))
        kimlik.deviceId = "aj-3"
        val ist3 = PcKanalIstemcisi(depo, kimlik, servis3.acici, { simdi })
        assertTrue(ist3.cek() is CekmeSonucu.Tamam)
        assertFalse(servis3.gelenler.any { "\"sil\"" in it })
        assertEquals(1, servis3.kayitlar.size)
        assertEquals(listOf(dilim(200)), hepsi(ist3))
        assertNull(ist3.durum().bekleyenSil)
    }

    /** Diskte yazılamayan, yerel silmesi yarıda kalan depo (süreç ölümü ya da disk dolu yerine). */
    private class ArizaliDepo(private val ic: GozlemDeposu) : GozlemDeposu by ic {
        var ekleAtar = false
        var silAtar = false

        override fun ekle(defter: Defter, satirlar: List<HamSatir>): Int {
            if (ekleAtar) throw IllegalStateException("disk dolu")
            return ic.ekle(defter, satirlar)
        }

        override fun defteriSil(defter: Defter) {
            if (silAtar) throw IllegalStateException("süreç öldü")
            ic.defteriSil(defter)
        }
    }

    /** İnceleme 3: beklenmeyen hata (disk, Keystore, uymayan `device_id`) soketi kapatır ve son hata olarak yazılır. */
    @Test
    fun beklenmeyenHatadaSoketKapanirSonHataYazilir() {
        yaz(5)
        val ariza = ArizaliDepo(depo)
        ariza.ekleAtar = true
        val ist = PcKanalIstemcisi(ariza, kimlik, servis.acici, { simdi })
        assertEquals(CekmeSonucu.Basarisiz(PcKanalHatasi.ISTEMCI_HATASI), ist.cek())
        assertEquals(listOf(1011), servis.kapanislar)
        assertEquals(PcKanalHatasi.ISTEMCI_HATASI, ist.durum().sonHata)

        val imzasiz = PcKanalIstemcisi(depo, object : PcKimligi by kimlik {
            override fun imzala(veri: ByteArray): ByteArray = throw IllegalStateException("keystore")
        }, servis.acici, { simdi })
        assertEquals(CekmeSonucu.Basarisiz(PcKanalHatasi.ISTEMCI_HATASI), imzasiz.cek())
        assertEquals(listOf(1011, 1011), servis.kapanislar)

        kimlik.deviceId = "şemaya uymayan kimlik"
        assertEquals(CekmeSonucu.Basarisiz(PcKanalHatasi.ISTEMCI_HATASI), istemci().cek())
        assertEquals(listOf(1011, 1011, 1011), servis.kapanislar)
        assertEquals(PcKanalOzeti.HATA, istemci().durum().ozet)
    }

    /** İnceleme 4: yerel kopya silinirken süreç ölse de PC'deki silme isteği kaybolmaz; yerel kopya sonra silinir. */
    @Test
    fun silmeYarimKalirsaPcIstegiKaybolmazYerelKopyaSonraSilinir() {
        yaz(5)
        istemci().cek()
        val ariza = ArizaliDepo(depo)
        val ist = PcKanalIstemcisi(ariza, kimlik, servis.acici, { simdi })
        ariza.silAtar = true
        assertThrows(IllegalStateException::class.java) { ist.sil() }
        assertEquals("PC'deki silme kuyrukta", SilKapsami.PC, PcKanalKaydi.oku(depo).sil)

        // Yeni süreç: PC'ye ulaşılamasa da yerel kopya ilk çekmede silinir.
        servis.erisilemez = true
        val sonra = istemci()
        sonra.cek()
        assertTrue(hepsi(sonra).isEmpty())
        servis.erisilemez = false
        servis.gelenler.clear()
        assertTrue(sonra.cek() is CekmeSonucu.Tamam)
        assertEquals(listOf("hello", "auth_response", "sil", "iste"), turler())
        assertTrue(servis.kayitlar.isEmpty())
        assertTrue(hepsi(sonra).isEmpty())
    }

    /**
     * İnceleme 5 ve 6: eşleşme kalkınca saatlik iş PC için kurulu kalmaz; ama telefonda PC'den gelmiş video ve müzik
     * adı varsa 90 günlük budama için kalır (budama toplama işindedir).
     */
    @Test
    fun eslesmeKalkincaSaatlikIsKalmazPcAdlariBudanacaksaKalir() {
        servis.pcAcik = true
        yaz(3)
        val ist = istemci()
        ist.cek()
        assertTrue(ist.cekmeGerekli())
        assertTrue(ist.saatlikGerekli())
        kimlik.eslesti = false
        assertFalse("eşleşmesiz telefon saatlik işte çekmez", ist.cekmeGerekli())
        assertFalse("iş PC için kurulu kalmaz", ist.saatlikGerekli())

        kimlik.eslesti = true
        servis.yaz(dilim(10, baslik = "Gizli Video"))
        ist.cek()
        kimlik.eslesti = false
        assertFalse(ist.cekmeGerekli())
        assertTrue("PC adları budanana dek iş kalır", ist.saatlikGerekli())
        depo.buda(Defter.PC_AD, Long.MAX_VALUE)
        assertFalse(ist.saatlikGerekli())
    }
}
