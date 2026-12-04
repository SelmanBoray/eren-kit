package dev.eren.ajanda.turne

import dev.eren.ajanda.turne.TurneVektor.b64
import dev.eren.ajanda.turne.TurneVektor.jdeger
import dev.eren.ajanda.turne.TurneVektor.liste
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier
import java.security.SecureRandom

/**
 * `turne-zarf.json`: her örnek kendi bağlamıyla açılır; hata kodu tam olarak tutmalı. Ayrıca §6.7'nin sırası:
 * kutu anahtarının hangi örnekte kullanıldığı ve birden çok kusurlu zarflarda ilk adımın kazanması.
 */
@Suppress("UNCHECKED_CAST")
class TurneZarfVektorTest {
    private val v = TurneVektor.dosya("turne-zarf.json")
    private val baglamlar = v["baglamlar"] as Map<String, Map<String, Any?>>

    private class Kurulum(val baglam: AcmaBaglami, val kutu: TurneVektor.SayanKutu, val guvenilen: Boolean, val encEgride: Boolean)

    private fun kur(o: Map<String, Any?>, simdiKaydir: Long = 0, gorulenEk: List<Pair<String, String>> = emptyList()): Kurulum {
        val b = baglamlar[o["baglam"] as String]!!
        val kendi = b["kendi"] as Map<String, Any?>
        val ozel = b64(kendi["kutu_ozel"])
        val kutu = TurneVektor.SayanKutu(JcaKutuAnahtari(TurneP256.ozelAnahtar(ozel), kutuAcik(ozel)))
        // Örnekteki `guvenilenler` ve `bekleyen_tanismalar` bağlamınkinin yerine geçer; kartlar doğrulanmadan kullanılır
        // (çarpışma taklidi örneği bilerek geçersiz kart taşır, §12).
        val guvenilenler = ((o["guvenilenler"] ?: b["guvenilenler"]) as List<Map<String, Any?>>).map(::dogrulanmamisKart).associateBy { it.bagId }
        val bekleyen = ((o["bekleyen_tanismalar"] ?: b["bekleyen_tanismalar"]) as List<Map<String, Any?>>)
            .map { BekleyenTanisma(it["tid"] as String, b64(it["sir"]), it["son"] as Long) }
        val gorulen = ((o["gorulen"] as List<Map<String, Any?>>?) ?: emptyList()).map { it["gonderen"] as String to it["zarf_id"] as String } + gorulenEk
        val ham = TurneJson.oku(o["ham"] as String) as? JNesne
        val gonderen = (ham?.get("gonderen") as? JMetin)?.deger
        val baglam = AcmaBaglami(kendi["bag_id"] as String, kutu, guvenilenler, bekleyen, { g, z -> (g to z) in gorulen }, (b["simdi_ms"] as Long) + simdiKaydir)
        val enc = (ham?.get("enc") as? JMetin)?.deger?.let { Kodlama.base64Coz(it) }
        return Kurulum(baglam, kutu, gonderen != null && gonderen in guvenilenler, enc != null && TurneP256.noktaGecerliMi(enc))
    }

    /** Bağlamdaki kart, şema ve kripto denetimi olmadan (alanlar olduğu gibi). */
    private fun dogrulanmamisKart(m: Map<String, Any?>): Kart {
        val ham = KartHam(
            m["bag_id"] as String, Platform.koddan(m["platform"] as String)!!, m["imza_acik"] as String, m["kutu_acik"] as String,
            m["olusma_ms"] as Long, m["etiket"] as String?, m["imza"] as String,
        )
        return Kart(ham, b64(m["imza_acik"]), b64(m["kutu_acik"]))
    }

    /** §5: tanıtanın saatiyle şimdi ≤ son + 5 dk (sınır dahil) canlı; sınanan koddan bağımsız hesaplanır. */
    private fun canliVarMi(b: AcmaBaglami) = b.bekleyenTanismalar.any { b.simdiMs <= it.son + 5 * 60 * 1000L }

    /** Bağlamın kutu açığı: vektör kimliklerinden (özel anahtardan açık nokta türetmeden). */
    private fun kutuAcik(ozel: ByteArray): ByteArray =
        liste(TurneVektor.dosya("turne-kripto.json"), "test_kimlikleri").first { b64(it["kutu_ozel"]).contentEquals(ozel) }.let { b64(it["kutu_acik"]) }

    /** Kutu anahtarı (adım 9) yalnız 1-8 geçince kullanılır. Hata koduna göre kullanılmış olması gerekip gerekmediği. */
    private fun kutuKullanilmaliMi(kod: AcmaHatasi?, k: Kurulum): Boolean = when (kod) {
        null, AcmaHatasi.CERCEVE_BOZUK, AcmaHatasi.ICERIK_GECERSIZ, AcmaHatasi.KART_GECERSIZ, AcmaHatasi.TANISMA_GECERSIZ -> true
        AcmaHatasi.COZULEMEDI -> k.encEgride // eğri dışı enc özel anahtara hiç ulaşmaz
        AcmaHatasi.IMZA_GECERSIZ -> !k.guvenilen // 15. adım (tanisma, güvenilmeyen gönderen) şifre çözmeden sonradır
        AcmaHatasi.GONDEREN_TANIMSIZ -> canliVarMi(k.baglam) // 8. adım (canlı tanışma yok) açmadan, 12. adım açtıktan sonra
        else -> false
    }

    @Test
    fun ornekler() {
        val l = liste(v, "ornekler")
        val kodlar = mutableSetOf<String>()
        var gecen = 0
        for (o in l) {
            val ad = o["ad"] as String
            val k = kur(o)
            val r = ZarfAcici.ac(o["ham"] as String, k.baglam)
            val sonuc = o["sonuc"]
            if (sonuc == "acildi") {
                assertTrue("$ad: açılmalı ($r)", r is AcmaSonucu.Acildi)
                val a = r as AcmaSonucu.Acildi
                assertEquals(ad, o["icerik"], TurneVektor.duz(a.icerik.ham))
                assertEquals(ad, a.icerik is Icerik.Tanisma, a.tanisma != null)
            } else {
                assertEquals(ad, "hata", sonuc)
                assertEquals(ad, o["kod"], (r as? AcmaSonucu.Hata)?.kod?.kod)
                kodlar += o["kod"] as String
            }
            val hataKodu = (r as? AcmaSonucu.Hata)?.kod
            assertEquals("$ad: kutu anahtarı kullanımı (sıra)", kutuKullanilmaliMi(hataKodu, k), k.kutu.cagri > 0)
            gecen++
        }
        assertEquals(100, l.size)
        assertEquals(100, gecen)
        assertEquals("her hata kodu için örnek", AcmaHatasi.entries.map { it.kod }.toSet(), kodlar)
    }

    private fun ornek(ad: String) = liste(v, "ornekler").first { it["ad"] == ad }

    private fun hata(o: Map<String, Any?>, k: Kurulum) = (ZarfAcici.ac(o["ham"] as String, k.baglam) as? AcmaSonucu.Hata)?.kod

    private fun zarfId(o: Map<String, Any?>) = ((TurneJson.oku(o["ham"] as String) as JNesne)["zarf_id"] as JMetin).deger
    private fun gonderen(o: Map<String, Any?>) = ((TurneJson.oku(o["ham"] as String) as JNesne)["gonderen"] as JMetin).deger

    @Test
    fun ikiKusurdaIlkAdimKazanir() {
        // İmza bozuk ve zarf_id görülmüş: 6 (imza) 7'den (yinelenen) önce; yinelenen bilgisi imzasız zarfa sızmaz.
        val bozukImza = ornek("imzadan sonra olusma_ms değişmiş")
        val k1 = kur(bozukImza, gorulenEk = listOf(gonderen(bozukImza) to zarfId(bozukImza)))
        assertEquals(AcmaHatasi.IMZA_GECERSIZ, hata(bozukImza, k1))
        // İmza geçerli, şifreli metin bozuk ve zarf_id görülmüş: 7 (yinelenen) 9'dan (çözme) önce; kutu hiç kullanılmaz.
        val bozukEtiket = ornek("GCM etiketi bozuk (imza yeniden)")
        val k2 = kur(bozukEtiket, gorulenEk = listOf(gonderen(bozukEtiket) to zarfId(bozukEtiket)))
        assertEquals(AcmaHatasi.YINELENEN, hata(bozukEtiket, k2))
        assertEquals(0, k2.kutu.cagri)
        // Yabancı imza ve zaman dışı: 5 önce.
        val yabanci = ornek("yabancı anahtarla imzalı")
        assertEquals(AcmaHatasi.ZAMAN_DISI, hata(yabanci, kur(yabanci, simdiKaydir = Turne.GERI_MS + 1)))
        // Başka alıcı ve zaman dışı: 4 önce.
        val baska = ornek("başka alıcının zarfı")
        assertEquals(AcmaHatasi.ALICI_DEGIL, hata(baska, kur(baska, simdiKaydir = Turne.GERI_MS + 1)))
        // Görülmüş zarf_id başka gönderenden: yinelenen değil (gönderen başına).
        val gorunum = ornek("gorunum (kulis-gun-1, boş gün)")
        assertTrue(ZarfAcici.ac(gorunum["ham"] as String, kur(gorunum, gorulenEk = listOf("0".repeat(32) to zarfId(gorunum))).baglam) is AcmaSonucu.Acildi)
        assertEquals(AcmaHatasi.YINELENEN, hata(gorunum, kur(gorunum, gorulenEk = listOf(gonderen(gorunum) to zarfId(gorunum)))))
    }

    @Test
    fun boySiniriAyristirmadanOnce() {
        val k = kur(ornek("gorunum (kulis-gun-1, boş gün)"))
        assertEquals(AcmaHatasi.YAPI_BOZUK, (ZarfAcici.ac("[".repeat(Turne.ZARF_METIN_AZAMI + 1), k.baglam) as AcmaSonucu.Hata).kod)
        assertEquals(AcmaHatasi.YAPI_BOZUK, (ZarfAcici.ac("[".repeat(10_000), k.baglam) as AcmaSonucu.Hata).kod)
        // §1: kesir ve üs yazımı JSON metni kuralıdır (adım 1), sürüm denetiminden (adım 2) önce.
        assertEquals(AcmaHatasi.YAPI_BOZUK, (ZarfAcici.ac("{\"v\":1e400}", k.baglam) as AcmaSonucu.Hata).kod)
        assertEquals(AcmaHatasi.SURUM_DESTEKLENMIYOR, (ZarfAcici.ac("{\"v\":2}", k.baglam) as AcmaSonucu.Hata).kod)
        assertEquals(AcmaHatasi.YAPI_BOZUK, (ZarfAcici.ac("{\"v\":\"1\"}", k.baglam) as AcmaSonucu.Hata).kod)
        assertEquals(0, k.kutu.cagri)
    }

    // -----------------------------------------------------------------------------------------
    // Gönderen: telefonun kapattığı zarflar, vektör kimlikleriyle; tanışma akışı uçtan uca ve onay kapısı.
    // -----------------------------------------------------------------------------------------

    private val telefon = TurneVektor.kimlik("telefon")
    private val ipad = TurneVektor.kimlik("ipad")
    private val simdi = 1_796_288_400_000L
    private val rastgele = SecureRandom()

    private fun ipadBaglami(gorulen: Set<String> = emptySet()) =
        AcmaBaglami(ipad.bagId, ipad.kutu, mapOf(telefon.bagId to telefon.kart), emptyList(), { _, z -> z in gorulen }, simdi)

    @Test
    fun tanismaAkisiVeOnayKapisi() {
        var sira = 0L
        val gonderici = TurneGonderici(GondericiKimligi(telefon.bagId, telefon.imza, ByteArray(32) { 7 }, { ++sira }), rastgele, { simdi })

        // 1. Telefon QR üretir; iPad okur.
        val pc = (TurneVektor.dosya("turne-kripto.json")["pc"] as Map<String, Any?>)["parmak_izi"] as String
        val qr = Tanisma.qrUret(telefon.kart, pc, simdi, rastgele)
        assertTrue(Kodlama.utf8(qr.metin).size <= Turne.QR_BAYT)
        val okunan = Tanisma.qrOku(qr.metin, simdi, ipad.bagId, pc) as QrSonucu.Gecerli
        assertEquals(qr.bekleyen.tid, okunan.tid)

        // 2. iPad `tanisma` yollar (katılan tarafı: modül içi kapatıcıyla).
        val kanit = kanitHesapla(okunan.sir, okunan.tid, telefon.bagId, ipad.bagId)
        val tanismaJ = TurneJson.yaz(
            TurneJson.nesne(
                "v" to JSayi("1"), "tur" to JMetin("tanisma"), "sira" to JSayi("1"), "tid" to JMetin(okunan.tid),
                "kart" to ipad.kart.json(), "kanit" to JMetin(Kodlama.base64Yaz(kanit)), "semalar" to JDizi(listOf(JMetin("kulis-gun-1"))),
            ),
        )
        val zarfId = Kodlama.hexYaz(ByteArray(16).also(rastgele::nextBytes))
        val tanismaZarfi = ZarfKapatici.kapat(ipad.bagId, ipad.imza, telefon.kart, Kodlama.utf8(tanismaJ), zarfId, simdi, GeciciAnahtarKaynagi.YAZILIM.uret())

        // 3. Telefon açar (iPad'i tanımıyor, bekleyen tanışma var) ve kabul eder.
        val tb = AcmaBaglami(telefon.bagId, telefon.kutu, emptyMap(), listOf(qr.bekleyen), { _, _ -> false }, simdi + 1000)
        val acilan = ZarfAcici.ac(tanismaZarfi, tb) as AcmaSonucu.Acildi
        assertEquals(ipad.bagId, acilan.tanisma!!.kart.bagId)
        val durum = AliciDurumu()
        assertEquals(AdimSonucu.UYGULANDI, durum.uygula(acilan.gonderen, acilan.icerik))
        val katilan = Tanisma.kabulEt(acilan, telefon.bagId, simdi + 1000, rastgele)!!

        // Aynı tid'le ikinci tanışma (tid tüketildi: çağıran bekleyenlerden siler) geçmez.
        val tb2 = AcmaBaglami(telefon.bagId, telefon.kutu, mapOf(ipad.bagId to katilan.kart), emptyList(), { _, _ -> false }, simdi + 2000)
        assertEquals(AcmaHatasi.YINELENEN.kod, ((ZarfAcici.ac(tanismaZarfi, AcmaBaglami(telefon.bagId, telefon.kutu, mapOf(ipad.bagId to katilan.kart), emptyList(), { _, z -> z == zarfId }, simdi)) as AcmaSonucu.Hata).kod.kod))
        assertEquals(AcmaHatasi.TANISMA_GECERSIZ, (ZarfAcici.ac(tanismaZarfi, tb2) as AcmaSonucu.Hata).kod)

        // 4. Onaysız katılana yalnız tanisma_tamam; iPad aynı kodu hesaplar.
        val tamam = gonderici.tanismaTamam(katilan)
        val ipadAcilan = ZarfAcici.ac(tamam.metin, ipadBaglami()) as AcmaSonucu.Acildi
        val tt = ipadAcilan.icerik as Icerik.TanismaTamam
        assertEquals(katilan.kod, GuvenlikKodu.hesapla(telefon.bagId, ipad.bagId, tt.tid, tt.n))
        assertEquals("tanisma_tamam", tamam.tur)
        assertEquals(yuvaKimligi(ByteArray(32) { 7 }, ipad.bagId, "tanisma_tamam"), tamam.yuva)

        // 5. Süre dolmuşsa onay yok; içinde onay var.
        val kimlik = BagKimligi(telefon.kart, telefon.imza, telefon.kutu, ByteArray(32) { 7 }, { ++sira }, yeniUretildi = false)
        assertNull(katilan.onayla(kimlik, simdi + 1000 + Turne.ONAY_BEKLEME_MS + 1))
        val alici = katilan.onayla(kimlik, simdi + 60_000)!!

        // 6. Sayfa yalnız onaylı alıcıya; iPad açar, sıra artar.
        val sayfa = gonderici.sayfa(alici, SayfaIcerigi.Gorunum("kulis/genel", "kulis-genel-1", simdi, null, TurneJson.nesne("a" to JMetin("ç‮b"))))
        val sa = ZarfAcici.ac(sayfa.metin, ipadBaglami()) as AcmaSonucu.Acildi
        val g = sa.icerik as Icerik.Gorunum
        assertEquals("kulis/genel", g.yuvaAdi)
        assertEquals(sayfa.sira, g.sira)
        assertEquals(yuvaKimligi(ByteArray(32) { 7 }, ipad.bagId, "kulis/genel"), sayfa.yuva)
        assertTrue(sayfa.sira > tamam.sira)
        val sil = gonderici.sayfa(alici, SayfaIcerigi.GorunumSil(null))
        assertEquals(yuvaKimligi(ByteArray(32) { 7 }, ipad.bagId, "tek/${sil.zarfId}"), sil.yuva)
        val dizin = gonderici.sayfa(alici, SayfaIcerigi.Dizin(listOf("kulis/genel" to sayfa.sira)))
        assertTrue((ZarfAcici.ac(dizin.metin, ipadBaglami()) as AcmaSonucu.Acildi).icerik is Icerik.Dizin)
        assertTrue((ZarfAcici.ac(gonderici.ayrilma(ipad.kart).metin, ipadBaglami()) as AcmaSonucu.Acildi).icerik is Icerik.Ayrilma)

        // Kayıttan geri yükleme yalnız aynı kartla.
        val kayit = OnayKaydi.coz(TurneJson.oku(TurneJson.yaz(alici.kayit.json())))!!
        assertNotNull(OnayliAlici.yukle(kimlik, ipad.kart, kayit))
        assertNull(OnayliAlici.yukle(kimlik, telefon.kart, kayit))
    }

    @Test
    fun onayKapisiTiplerde() {
        // Sayfa kapatan yollar ham Kart almaz; Kart alan tek genel yol içeriksiz `ayrilma`dır.
        val kartAlanlar = TurneGonderici::class.java.methods
            .filter { m -> Modifier.isPublic(m.modifiers) && m.parameterTypes.any { it == Kart::class.java } }
            .map { it.name }
        assertEquals(listOf("ayrilma"), kartAlanlar)
        // Kurucuların `internal` olması derleyicinin denetimidir (bayt kodunda public görünür; yansıma sınamaz).
    }

    @Test
    fun geciciAnahtarBirKez() {
        val g = GeciciAnahtarKaynagi.YAZILIM.uret()
        Hpke.kapat(ipad.kutu.kutuAcik(), ByteArray(0), ByteArray(0), ByteArray(1), g)
        val r = runCatching { Hpke.kapat(ipad.kutu.kutuAcik(), ByteArray(0), ByteArray(0), ByteArray(1), g) }
        assertTrue(r.isFailure)
    }

    @Test
    fun yenidenYollamaAyniBaytlar() {
        var sira = 0L
        val gonderici = TurneGonderici(GondericiKimligi(telefon.bagId, telefon.imza, ByteArray(32), { ++sira }), rastgele, { simdi })
        // Modül içi kısa yol (onay akışı tanismaAkisiVeOnayKapisi'nde): kurucu `internal`; mühür gönderenin tuzuyla.
        val ozet = OnayKaydi.kartOzeti(ipad.kart)
        val muhur = onayMuhruHesapla(ByteArray(32), telefon.bagId, ipad.bagId, ozet, "0123456789abcdef", "AAECAwQFBgcICQoLDA0ODw==", simdi)
        val alici = OnayliAlici(ipad.kart, OnayKaydi(ipad.bagId, "0123456789abcdef", "AAECAwQFBgcICQoLDA0ODw==", simdi, ozet, muhur))
        val z = gonderici.sayfa(alici, SayfaIcerigi.Yetenek(listOf("a-1")))
        // Aynı zarf ikinci kez gelirse alıcı `yinelenen` der; yeniden yollama yeni zarf değil, aynı metindir.
        val ilk = ZarfAcici.ac(z.metin, ipadBaglami()) as AcmaSonucu.Acildi
        assertEquals(AcmaHatasi.YINELENEN, (ZarfAcici.ac(z.metin, ipadBaglami(setOf(ilk.zarfId))) as AcmaSonucu.Hata).kod)
    }
}
