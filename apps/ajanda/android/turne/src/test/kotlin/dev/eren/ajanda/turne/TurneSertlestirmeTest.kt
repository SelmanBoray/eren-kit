package dev.eren.ajanda.turne

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.security.SecureRandom

/**
 * Bağımsız inceleme sırasında bulunan kusurların gerileme sınamaları. Her biri düzeltmeden önce düşüyordu.
 */
class TurneSertlestirmeTest {
    @get:Rule
    val klasor = TemporaryFolder()

    private val simdi = 1_796_288_400_000L
    private val telefon = TurneVektor.kimlik("telefon")
    private val ipad = TurneVektor.kimlik("ipad")

    // -----------------------------------------------------------------------------------------
    // JSON: okunan her değer yeniden yazılabilmeli (eşsiz vekil kaçışı okunup sonra yazarken patlamasın).
    // -----------------------------------------------------------------------------------------

    @Test
    fun essizVekilKacisiReddedilir() {
        assertNull(TurneJson.oku("{\"a\":\"\\ud800\"}"))
        assertNull(TurneJson.oku("\"\\udc00\\ud800\""))
        assertNull(TurneJson.oku("\"\\ud800x\""))
        assertNull(TurneJson.oku("\"a\uD800\""))
        assertEquals(JMetin("\uD83D\uDE00"), TurneJson.oku("\"\\ud83d\\ude00\""))
        // Hoşgörülü içerikte bilinmeyen alan: kalıcı yazılırken (TurneJson.yaz) istisna atmasın diye baştan geçersiz.
        val j = "{\"v\":1,\"tur\":\"yeni_tur\",\"sira\":5,\"x\":\"\\ud800\"}"
        assertNull(Icerik.coz(Kodlama.utf8(j)))
    }

    // -----------------------------------------------------------------------------------------
    // Etiket gösterimi: "tek satıra indirilir" ve görünmez biçim karakterleri atılır.
    // -----------------------------------------------------------------------------------------

    @Test
    fun gosterimSatirAyiriciVeBicimKarakterleriniAtar() {
        // U+2028/U+2029 satır kırar; U+FFF9-FFFB, U+00AD, U+180E ve etiket karakterleri (U+E0001, vekil çifti) görünmez.
        assertEquals("abcdefg", gosterimIcin("a\u2028b\u2029c\uFFF9d\u00ADe\u180Ef\uDB40\uDC01g"))
        // Olağan metin ve emoji bozulmaz.
        assertEquals("Çalışma iPad'i \uD83D\uDE00", gosterimIcin("Çalışma iPad'i \uD83D\uDE00"))
    }

    // -----------------------------------------------------------------------------------------
    // Sayaç (§2): aynı dosyaya bakan iki depo örneği aynı `sira`'yı iki kez vermez, dosyadaki sayaç geri gitmez.
    // -----------------------------------------------------------------------------------------

    private fun depo(kasa: AnahtarKasasi) = KimlikDeposu(KimlikDeposu.dosyasi(klasor.root), kasa, SecureRandom(), { simdi })

    @Test
    fun ikiDepoOrnegiSayaciYinelemez() {
        val kasa = BellekKasasi(sarili = false)
        val d1 = depo(kasa)
        d1.ac(null)
        val d2 = depo(kasa)
        d2.ac(null)
        val verilen = mutableListOf<Long>()
        repeat(3) { verilen += d1.sonrakiSira() }
        verilen += d2.sonrakiSira()
        verilen += d1.sonrakiSira()
        assertEquals("her sira bir kez, artarak", listOf(1L, 2L, 3L, 4L, 5L), verilen)
        assertEquals(6L, depo(kasa).also { it.ac(null) }.sonrakiSira())
    }

    @Test
    fun sifirlanmisKimliginEskiNesnesiYeniSayaciKullanmaz() {
        val kasa = BellekKasasi(sarili = false)
        val d1 = depo(kasa)
        val eski = d1.ac(null)
        val d2 = depo(kasa)
        d2.ac(null)
        d2.sifirla(null)
        // d1'in bildiği kimlik artık yok: onun adına sayı verilmez (yeni kimliğin sayacı da ilerlemez).
        assertTrue(runCatching { d1.sonrakiSira() }.isFailure)
        assertEquals(1L, d2.sonrakiSira())
        assertTrue(eski.bagId != depo(kasa).ac(null).bagId)
    }

    // -----------------------------------------------------------------------------------------
    // Onay kapısı: geri yükleme yolu uydurulmuş ya da başka karta ait bir kayıtla açılmaz.
    // -----------------------------------------------------------------------------------------

    private fun kimlik(tuz: Byte) = BagKimligi(telefon.kart, telefon.imza, telefon.kutu, ByteArray(32) { tuz }, { 1L }, yeniUretildi = false)

    /** Gerçek akış: QR → iPad'in `tanisma` zarfı → telefon açar ve kabul eder (onaysız katılan). */
    private fun onaysizKatilan(): OnaysizKatilan {
        val r = SecureRandom()
        val qr = Tanisma.qrUret(telefon.kart, "dd4643309fb6860270e48c8aaffdbe8c", simdi, r)
        val kanit = kanitHesapla(qr.bekleyen.sir(), qr.bekleyen.tid, telefon.bagId, ipad.bagId)
        val j = TurneJson.yaz(
            TurneJson.nesne(
                "v" to JSayi("1"), "tur" to JMetin("tanisma"), "sira" to JSayi("1"), "tid" to JMetin(qr.bekleyen.tid),
                "kart" to ipad.kart.json(), "kanit" to JMetin(Kodlama.base64Yaz(kanit)), "semalar" to JDizi(emptyList()),
            ),
        )
        val zarf = ZarfKapatici.kapat(ipad.bagId, ipad.imza, telefon.kart, Kodlama.utf8(j), "ab".repeat(16), simdi, GeciciAnahtarKaynagi.YAZILIM.uret())
        val b = AcmaBaglami(telefon.bagId, telefon.kutu, emptyMap(), listOf(qr.bekleyen), { _, _ -> false }, simdi)
        return Tanisma.kabulEt(ZarfAcici.ac(zarf, b) as AcmaSonucu.Acildi, telefon.bagId, simdi, r)!!
    }

    private fun yenidenOku(k: OnayKaydi, degistir: (JNesne) -> Unit = {}): OnayKaydi? {
        val n = TurneJson.oku(TurneJson.yaz(k.json())) as JNesne
        degistir(n)
        return OnayKaydi.coz(n)
    }

    @Test
    fun onayKaydiUydurulamaz() {
        val kimlik = kimlik(7)
        val alici = onaysizKatilan().onayla(kimlik, simdi + 1000)!!
        val kayit = yenidenOku(alici.kayit)!!
        assertNotNull("gerçek onay geri yüklenir", OnayliAlici.yukle(kimlik, ipad.kart, kayit))

        // Uydurulmuş kayıt: alanlar doğru, mühür yok ya da sıfır.
        assertNull(yenidenOku(kayit) { it.alanlar.remove("muhur") })
        val sifirMuhur = yenidenOku(kayit) { it.alanlar["muhur"] = JMetin(Kodlama.base64Yaz(ByteArray(32))) }!!
        assertNull("onaysız bir karta sayfa kapısı açılmamalı", OnayliAlici.yukle(kimlik, ipad.kart, sifirMuhur))
        // Elle düzenlenmiş kayıt (onay zamanı).
        val oynanmis = yenidenOku(kayit) { it.alanlar["onay_ms"] = TurneJson.sayi(simdi + 2000) }!!
        assertNull(OnayliAlici.yukle(kimlik, ipad.kart, oynanmis))
        // Aynı bag_id, başka kutu açığı (ör. onaylanmamış bir yeniden tanışmanın kartı): onay o karta geçmez.
        val baskaKutu = Kart.kur(ipad.imza, TurneP256.yeniCift().second, Platform.IOS, simdi, null)
        assertEquals(ipad.bagId, baskaKutu.bagId)
        assertNull(OnayliAlici.yukle(kimlik, baskaKutu, kayit))
        // Kimlik sıfırlandı (yeni tuz): eski onaylar geçmez.
        assertNull(OnayliAlici.yukle(kimlik(8), ipad.kart, kayit))
        // Onayı başka bir kimlik mühürleyemez.
        val yabanci = TurneVektor.kimlik("ipad-b")
        val yabanciKimlik = BagKimligi(yabanci.kart, yabanci.imza, yabanci.kutu, ByteArray(32), { 1L }, yeniUretildi = false)
        assertTrue(runCatching { onaysizKatilan().onayla(yabanciKimlik, simdi) }.isFailure)
    }

    // -----------------------------------------------------------------------------------------
    // Gönderme kapısı: onay, sayfayı kapatan kimliğin onayı olmalı (bellekte kalmış eski OnayliAlici).
    // -----------------------------------------------------------------------------------------

    @Test
    fun sayfaYalnizOnaylayanKimlikle() {
        val alici = onaysizKatilan().onayla(kimlik(7), simdi + 1000)!!
        val yetenek = SayfaIcerigi.Yetenek(listOf("kulis-gun-1"))
        assertNotNull(kimlik(7).gonderici(SecureRandom(), { simdi }).sayfa(alici, yetenek))
        // Kimlik sıfırlandı (yeni tuz); bellekteki eski onaylı alıcı yeni kimlikle mühürlenmemiş: sayfa kapatılmaz.
        var sayac = 0L
        val sifirlanmis = BagKimligi(telefon.kart, telefon.imza, telefon.kutu, ByteArray(32) { 8 }, { ++sayac }, yeniUretildi = true)
        assertTrue(runCatching { sifirlanmis.gonderici(SecureRandom(), { simdi }).sayfa(alici, yetenek) }.isFailure)
        assertEquals("reddedilen sayfa sayacı ilerletmez", 0L, sayac)
        // Başka bir kimlik (yeni bag_id) de aynı alıcıya o onayla sayfa kapatamaz.
        val yabanci = TurneVektor.kimlik("ipad-b")
        val yabanciKimlik = BagKimligi(yabanci.kart, yabanci.imza, yabanci.kutu, ByteArray(32) { 7 }, { 1L }, yeniUretildi = false)
        assertTrue(runCatching { yabanciKimlik.gonderici(SecureRandom(), { simdi }).sayfa(alici, yetenek) }.isFailure)
    }

    // -----------------------------------------------------------------------------------------
    // Güvenlik kodu girdileri (§4): bağla saklanır, kod sonradan iki tarafta aynı yeniden hesaplanır.
    // -----------------------------------------------------------------------------------------

    @Test
    fun guvenlikKoduGirdilerdenYenidenHesaplanir() {
        val katilan = onaysizKatilan()
        val tanitanGirdi = GuvenlikKoduGirdileri.coz(TurneJson.oku(TurneJson.yaz(katilan.girdiler.json())))!!
        assertEquals(GuvenlikKoduGirdileri.Rol.TANITAN, tanitanGirdi.rol)
        assertEquals(katilan.kod, tanitanGirdi.kod(telefon.bagId, ipad.bagId))
        // Onaydan sonra da (kayıttan) aynı kod.
        val alici = katilan.onayla(kimlik(7), simdi + 1000)!!
        assertEquals(katilan.kod, alici.girdiler.kod(telefon.bagId, ipad.bagId))
        // Katılan (iPad) tarafı: uyguladığı tanisma_tamam'dan; rolü ters, kodu aynı.
        val tamam = kimlik(7).gonderici(SecureRandom(), { simdi }).tanismaTamam(katilan)
        val ib = AcmaBaglami(ipad.bagId, ipad.kutu, mapOf(telefon.bagId to telefon.kart), emptyList(), { _, _ -> false }, simdi)
        val tt = (ZarfAcici.ac(tamam.metin, ib) as AcmaSonucu.Acildi).icerik as Icerik.TanismaTamam
        val katilanGirdi = GuvenlikKoduGirdileri.coz(TurneJson.oku(TurneJson.yaz(GuvenlikKoduGirdileri.katilan(tt).json())))!!
        assertEquals(GuvenlikKoduGirdileri.Rol.KATILAN, katilanGirdi.rol)
        assertEquals(katilan.kod, katilanGirdi.kod(ipad.bagId, telefon.bagId))
        // Biçim dışı kayıt okunmaz.
        assertNull(GuvenlikKoduGirdileri.coz(TurneJson.oku("{\"rol\":\"pc\",\"tid\":\"0123456789abcdef\",\"n\":\"AAECAwQFBgcICQoLDA0ODw==\"}")))
        assertNull(GuvenlikKoduGirdileri.coz(TurneJson.oku("{\"rol\":\"tanitan\",\"tid\":\"0123456789abcdef\",\"n\":\"AAEC\"}")))
    }

    // -----------------------------------------------------------------------------------------
    // Katılan onay anında `son`'u yeniden denetler (§5); tanıtanın bekleyen tanışması son + 5 dk canlı.
    // -----------------------------------------------------------------------------------------

    @Test
    fun qrOnayAnindaYenidenDenetlenir() {
        val pc = "dd4643309fb6860270e48c8aaffdbe8c"
        val qr = Tanisma.qrUret(telefon.kart, pc, simdi, SecureRandom())
        val g = Tanisma.qrOku(qr.metin, simdi, ipad.bagId, pc) as QrSonucu.Gecerli
        val sinir = qr.bekleyen.son + Turne.QR_PAYI_MS
        assertNull("sınır dahil", g.onayAnindaDenetle(sinir))
        assertEquals(QrHatasi.QR_SURESI_DOLDU, g.onayAnindaDenetle(sinir + 1))
        assertTrue(qr.bekleyen.canliMi(sinir))
        assertTrue(!qr.bekleyen.canliMi(sinir + 1))
    }

    @Test
    fun suresiDolanTanismaninSirriSilinir() {
        val qr = Tanisma.qrUret(telefon.kart, "dd4643309fb6860270e48c8aaffdbe8c", simdi, SecureRandom())
        val b = AcmaBaglami(telefon.bagId, telefon.kutu, emptyMap(), listOf(qr.bekleyen), { _, _ -> false }, qr.bekleyen.son + Turne.QR_PAYI_MS + 1)
        assertTrue(qr.bekleyen.sir().any { it != 0.toByte() })
        // Herhangi bir zarf (burada bozuk olmayan ama tanınmayan gönderenden): adım 8'de açılmadan düşer, sır silinir.
        val z = ZarfKapatici.kapat(ipad.bagId, ipad.imza, telefon.kart, Kodlama.utf8("{\"v\":1,\"tur\":\"ayrilma\",\"sira\":1}"), "cd".repeat(16), simdi, GeciciAnahtarKaynagi.YAZILIM.uret())
        assertEquals(AcmaHatasi.GONDEREN_TANIMSIZ, (ZarfAcici.ac(z, b) as AcmaSonucu.Hata).kod)
        assertTrue(qr.bekleyen.sir().all { it == 0.toByte() })
    }

    // -----------------------------------------------------------------------------------------
    // Alıcının kendi anahtar işlemi düşerse (§6.7): zarf hatası değil, ayrı sonuç; eğri denetimi önce.
    // -----------------------------------------------------------------------------------------

    private class ArizaliKutu(private val ic: KutuAnahtari, private val hata: () -> Throwable) : KutuAnahtari {
        var cagri = 0
        override fun kutuAcik() = ic.kutuAcik()
        override fun anlas(nokta: ByteArray): ByteArray {
            cagri++
            throw hata()
        }
    }

    private fun telefondanIpadeZarf(): String = ZarfKapatici.kapat(
        telefon.bagId, telefon.imza, ipad.kart, Kodlama.utf8("{\"v\":1,\"tur\":\"tazele_iste\",\"sira\":3}"), "ef".repeat(16), simdi,
        GeciciAnahtarKaynagi.YAZILIM.uret(),
    )

    private fun ipadBaglami(kutu: KutuAnahtari) =
        AcmaBaglami(ipad.bagId, kutu, mapOf(telefon.bagId to telefon.kart), emptyList(), { _, _ -> false }, simdi)

    @Test
    fun anahtarArizasiZarfHatasiDegil() {
        val zarf = telefondanIpadeZarf()
        assertTrue(ZarfAcici.ac(zarf, ipadBaglami(ipad.kutu)) is AcmaSonucu.Acildi)
        // Geçici Keystore hatası: ayrı sonuç, kalıcı değil; atmaz.
        val gecici = ArizaliKutu(ipad.kutu) { java.security.InvalidKeyException("keystore meşgul") }
        val r1 = ZarfAcici.ac(zarf, ipadBaglami(gecici))
        assertTrue("$r1", r1 is AcmaSonucu.AnahtarArizasi && !r1.kalici)
        assertEquals(1, gecici.cagri)
        val saglayici = ArizaliKutu(ipad.kutu) { java.security.ProviderException("keystore") }
        assertTrue(ZarfAcici.ac(zarf, ipadBaglami(saglayici)) is AcmaSonucu.AnahtarArizasi)
        // Anahtar yok (sarma anahtarı silinmiş): kalıcı, kimlik yeniden üretilmeli.
        val sarici = object : Sarici {
            override fun sar(acik: ByteArray) = acik
            override fun ac(sarili: ByteArray): ByteArray = throw KutuAnahtariKayip("sarma anahtarı yok")
        }
        val kayip = SarilmisKutuAnahtari(ByteArray(32), ipad.kutu.kutuAcik(), sarici)
        val r2 = ZarfAcici.ac(zarf, ipadBaglami(kayip))
        assertTrue("$r2", r2 is AcmaSonucu.AnahtarArizasi && r2.kalici)
        // Neden zincirinde de tanınır.
        assertTrue(kutuArizasiKaliciMi(java.security.GeneralSecurityException("dış", KutuAnahtariKayip("iç"))))
        assertTrue(!kutuArizasiKaliciMi(java.security.InvalidKeyException("geçici")))
    }

    @Test
    fun egriDisiEncAnahtarArizasiSayilmaz() {
        // Bozuk nokta göndericinin kusurudur: anahtar işlemine hiç ulaşmaz, `cozulemedi` (anahtar arızalı olsa da).
        val v = TurneVektor.dosya("turne-zarf.json")
        @Suppress("UNCHECKED_CAST")
        val o = (v["ornekler"] as List<Map<String, Any?>>).single { it["ad"] == "enc eğri dışında (imza yeniden)" }
        @Suppress("UNCHECKED_CAST")
        val b = (v["baglamlar"] as Map<String, Map<String, Any?>>)[o["baglam"] as String]!!
        @Suppress("UNCHECKED_CAST")
        val kendi = b["kendi"] as Map<String, Any?>
        val sahip = listOf(ipad, telefon).single { it.bagId == kendi["bag_id"] }
        @Suppress("UNCHECKED_CAST")
        val guvenilenler = (b["guvenilenler"] as List<Any?>).map { Kart.coz(TurneVektor.jdeger(it))!! }.associateBy { it.bagId }
        val ariza = ArizaliKutu(sahip.kutu) { java.security.InvalidKeyException("olmamalı") }
        val bg = AcmaBaglami(sahip.bagId, ariza, guvenilenler, emptyList(), { _, _ -> false }, b["simdi_ms"] as Long)
        assertEquals(AcmaHatasi.COZULEMEDI, (ZarfAcici.ac(o["ham"] as String, bg) as AcmaSonucu.Hata).kod)
        assertEquals(0, ariza.cagri)
    }

    /** Modül dışının tek geri yükleme yolu: depodaki metin (JDeger) -> biçim + mühür denetimi. */
    @Test
    fun onayKaydiMetindenGeriYuklenir() {
        val kimlik = kimlik(7)
        val alici = onaysizKatilan().onayla(kimlik, simdi + 1000)!!
        val metin = TurneJson.yaz(alici.kayit.json())
        assertNotNull(OnayliAlici.yukle(kimlik, ipad.kart, TurneJson.oku(metin)))
        assertNull(OnayliAlici.yukle(kimlik, ipad.kart, null))
        assertNull(OnayliAlici.yukle(kimlik, ipad.kart, TurneJson.oku("{}")))
        val n = TurneJson.oku(metin) as JNesne
        n.alanlar["muhur"] = JMetin(Kodlama.base64Yaz(ByteArray(32)))
        assertNull("biçimi doğru, mührü uydurma kayıt geçmez", OnayliAlici.yukle(kimlik, ipad.kart, n))
        assertNull(OnayliAlici.yukle(kimlik(8), ipad.kart, TurneJson.oku(metin)))
    }
}
