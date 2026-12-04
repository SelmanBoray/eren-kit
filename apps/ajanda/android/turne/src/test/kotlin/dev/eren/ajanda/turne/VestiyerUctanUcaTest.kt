package dev.eren.ajanda.turne

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.net.ServerSocket
import java.security.KeyPairGenerator
import java.security.ProviderException
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec

/** Telefonun PC eşleşmesi (test): cihaz anahtarı test anında üretilir. */
class SahteEslesme(var servis: SahteVestiyer, val deviceId: String = "telefon-01") : VestiyerPcBaglantisi {
    private val cift = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    var eslesti = true
    var portYerine: Int? = null
    var spkiYerine: ByteArray? = null

    fun kaydet(s: SahteVestiyer) = s.cihazKaydet(deviceId, cift.public)

    init {
        kaydet(servis)
    }

    override fun eslesme() =
        if (!eslesti) null else VestiyerEslesmesi(deviceId, "127.0.0.1", portYerine ?: servis.port, spkiYerine ?: servis.pcSpki)

    override fun imzala(veri: ByteArray): ByteArray = Signature.getInstance("SHA256withECDSA").run {
        initSign(cift.private)
        update(veri)
        sign()
    }
}

/** Kutu anahtarı istenince düşen kasa (Keystore meşgul, cihaz ilk kilit açılışından önce). */
internal class ArizaliKasa(private val ic: BellekKasasi) : AnahtarKasasi by ic {
    @Volatile
    var ariza = false

    override fun kutuUret(ad: String): Pair<KutuAnahtari, KutuKaydi> = ic.kutuUret(ad).let { (k, kayit) -> Sarili(k) to kayit }
    override fun kutuAc(ad: String, kayit: KutuKaydi): KutuAnahtari? = ic.kutuAc(ad, kayit)?.let { Sarili(it) }

    private inner class Sarili(private val k: KutuAnahtari) : KutuAnahtari {
        override fun kutuAcik() = k.kutuAcik()
        override fun anlas(nokta: ByteArray): ByteArray {
            if (ariza) throw ProviderException("test: anahtar deposu yanıt vermiyor")
            return k.anlas(nokta)
        }
    }
}

/**
 * Sahte tablet: modülün kendi ilkelleriyle (QR okuma, kanıt, zarf kapatma, zarf açma, alıcı durum makinesi).
 * Vestiyere soketsiz bağlanır ([SahteVestiyer.koyDogrudan], [SahteVestiyer.kutuyuBosalt]).
 */
internal class SahteTablet(klasor: File, var servis: SahteVestiyer, private val saat: () -> Long) {
    private val depo = KimlikDeposu(File(klasor, "kimlik.json"), BellekKasasi(false), SecureRandom(), saat)
    val kimlik = depo.ac("Tablet")
    val bagId: String get() = kimlik.bagId
    val durum = AliciDurumu()
    var telefon: Kart? = null
    var kod: GuvenlikKodu? = null
    val alinanlar = mutableListOf<Icerik>()
    val hatalar = mutableListOf<AcmaHatasi>()
    private val islenmis = HashSet<String>()
    var sonZarf: String? = null
    var sonYuva: String? = null

    init {
        servis.tabletKaydet(bagId)
    }

    fun qrOku(qr: String, pcIzi: String) {
        val r = Tanisma.qrOku(qr, saat(), bagId, pcIzi) as QrSonucu.Gecerli
        telefon = r.tanitan
        durum.bekliyorYaz(r.tanitan.bagId, r.tid)
        val kanit = kanitHesapla(r.sir, r.tid, r.tanitan.bagId, bagId)
        yolla(
            "tanisma", "tid" to JMetin(r.tid), "kart" to kimlik.kart.json(), "kanit" to JMetin(Kodlama.base64Yaz(kanit)),
            "semalar" to JDizi(listOf(JMetin("kulis-genel-1"))),
        )
    }

    fun yolla(tur: String, vararg alanlar: Pair<String, JDeger>) {
        val t = telefon!!
        val ic = JNesne(linkedMapOf("v" to JSayi("1"), "tur" to JMetin(tur), "sira" to TurneJson.sayi(depo.sonrakiSira())))
        alanlar.forEach { ic.alanlar[it.first] = it.second }
        val zarfId = Kodlama.hexYaz(ByteArray(16).also(SecureRandom()::nextBytes))
        val metin = ZarfKapatici.kapat(bagId, kimlik.imza, t, Kodlama.utf8(TurneJson.yaz(ic)), zarfId, saat(), GeciciAnahtarKaynagi.YAZILIM.uret())
        val yuva = yuvaKimligi(kimlik.yuvaTuzu, t.bagId, icerikYuvaAdi(tur, null, zarfId))
        sonZarf = metin
        sonYuva = yuva
        servis.koyDogrudan(bagId, yuva, metin)
    }

    fun oku() {
        val t = telefon!!
        for (m in servis.kutuyuBosalt(bagId)) {
            val b = kimlik.acmaBaglami(mapOf(t.bagId to t), emptyList(), { g, z -> "$g/$z" in islenmis }, saat())
            when (val r = ZarfAcici.ac(m, b)) {
                is AcmaSonucu.Acildi -> {
                    islenmis += "${r.gonderen}/${r.zarfId}"
                    durum.uygula(r.gonderen, r.icerik)
                    alinanlar += r.icerik
                    (r.icerik as? Icerik.TanismaTamam)?.let { kod = GuvenlikKoduGirdileri.katilan(it).kod(bagId, t.bagId) }
                }
                is AcmaSonucu.Hata -> hatalar += r.kod
                is AcmaSonucu.AnahtarArizasi -> fail("tablet anahtarı")
            }
        }
    }
}

/**
 * Uçtan uca: gerçek OkHttp istemcisi, gerçek soket, sahte vestiyer ([SahteVestiyer]) ve sahte tablet. Süreç ölümü,
 * adlandırılmış noktada atan kanca ve her şeyin diskten yeniden kurulmasıyla taklit edilir (aynı kasa: Keystore
 * süreçten bağımsızdır).
 */
class VestiyerUctanUcaTest {
    @get:Rule
    val klasor = TemporaryFolder()

    private var saat = 1_796_288_400_000L
    private val kasa = ArizaliKasa(BellekKasasi(false))
    private lateinit var servis: SahteVestiyer
    private lateinit var eslesme: SahteEslesme
    private val kapanacak = mutableListOf<AutoCloseable>()

    private class Cokme : RuntimeException()

    @Before
    fun kur() {
        servis = SahteVestiyer().also { kapanacak += it }
        eslesme = SahteEslesme(servis)
    }

    @After
    fun bitir() {
        kapanacak.forEach { runCatching { it.close() } }
    }

    private val dizin get() = File(klasor.root, "telefon/turne")

    private fun telefon(kanca: (String) -> Unit = {}, azamiIslenmis: Int = TurneBaglari.AZAMI_ISLENMIS) = TurneBaglari(
        KimlikDeposu(File(dizin, "kimlik.json"), kasa, SecureRandom()) { saat }, dizin, eslesme, OkHttpVestiyerSoketAcici(5_000),
        SecureRandom(), { saat }, "Telefon", kanca, azamiIslenmis,
    )

    private fun tablet(ad: String = "tablet") = SahteTablet(File(klasor.root, ad), servis) { saat }

    private fun cokme(nokta: String): (String) -> Unit {
        var oldu = false
        return { if (it == nokta && !oldu) { oldu = true; throw Cokme() } }
    }

    private fun coker(blok: () -> Unit) {
        try {
            blok()
            fail("çökmeliydi")
        } catch (_: Cokme) {
        }
    }

    private fun tamam(s: EsitlemeSonucu): EsitlemeSonucu.Tamam {
        assertTrue("$s", s is EsitlemeSonucu.Tamam)
        return s as EsitlemeSonucu.Tamam
    }

    private fun gorunum(y: String = "kulis/genel") = SayfaIcerigi.Gorunum(y, "kulis-genel-1", saat, null, TurneJson.nesne("a" to JMetin("b")))
    private fun kuyrukDosyalari(): List<String> = File(dizin, "kuyruk").listFiles()?.map { it.name }?.sorted() ?: emptyList()
    private fun kapaliPort(): Int = ServerSocket(0).use { it.localPort }
    private val pcIzi get() = Tanisma.pcParmakIzi(servis.pcSpki)

    /** QR → tanisma → tanisma_tamam (kodlar aynı) → onay → ilk dizin. */
    private fun bagla(t: TurneBaglari, tb: SahteTablet) {
        val qr = t.tanismaBaslat() as TanismaBaslatma.Qr
        tb.qrOku(qr.metin, pcIzi)
        tamam(t.esitle())
        val b = t.baglar().single { it.bagId == tb.bagId }
        assertEquals(BagDurumu.ONAY_BEKLIYOR, b.durum)
        assertEquals(0, t.sayfaKoy(gorunum()))
        tb.oku()
        assertEquals(b.guvenlikKodu, tb.kod)
        assertEquals(OnaySonucu.ONAYLANDI, t.onayla(tb.bagId))
        tamam(t.esitle())
        tb.oku()
        assertTrue(tb.alinanlar.any { it is Icerik.Dizin })
        assertEquals(GonderenDurumu.Durum.BAGLI, tb.durum.gonderenler[t.kendiKarti.bagId]!!.durum)
    }

    private fun siralarArtar(tb: SahteTablet) {
        val s = tb.alinanlar.map { it.sira }
        assertEquals(s.sorted().distinct(), s)
    }

    @Test
    fun qrdanOnayliBagaVeSayfaya() {
        val t = telefon()
        val tb = tablet()
        val olaylar = mutableListOf<TurneOlayi>()
        t.izle { olaylar += it }
        bagla(t, tb)
        assertTrue(olaylar.any { it is TurneOlayi.TanismaGeldi } && olaylar.any { it is TurneOlayi.Onaylandi })
        assertEquals(1, t.sayfaKoy(gorunum()))
        assertEquals(1, t.dizinKoy())
        tamam(t.esitle())
        tb.oku()
        assertEquals("kulis/genel", tb.alinanlar.filterIsInstance<Icerik.Gorunum>().single().yuvaAdi)
        assertEquals(listOf("kulis/genel"), tb.alinanlar.filterIsInstance<Icerik.Dizin>().last().yuvalar.map { it.first })
        assertNotNull(tb.durum.gonderenler[t.kendiKarti.bagId]!!.gorunumler["kulis/genel"])
        val b = t.baglar().single()
        assertEquals(BagDurumu.ONAYLI, b.durum)
        assertNotNull(b.sonTeslimMs)
        assertEquals(0, b.bekleyenZarf)
        assertTrue(tb.hatalar.isEmpty())
        siralarArtar(tb)

        tb.yolla("yetenek", "semalar" to JDizi(listOf(JMetin("kulis-genel-2"))))
        tb.yolla("tazele_iste")
        assertEquals(2, tamam(t.esitle()).alinan)
        assertEquals(listOf("kulis-genel-2"), t.baglar().single().semalar)
        assertTrue(t.baglar().single().tazeleIstendi)
        t.tazelemeYapildi(tb.bagId)
        assertFalse(t.baglar().single().tazeleIstendi)

        tb.yolla("ayrilma")
        tamam(t.esitle())
        assertTrue(t.baglar().isEmpty())
        assertTrue(olaylar.any { it is TurneOlayi.BagKalkti && it.tabletKaldirdi })
        assertEquals(0, t.sayfaKoy(gorunum()))
    }

    @Test
    fun herAdimdaSurecOlumu() {
        val tb = tablet()
        // QR gösterildi, süreç öldü: bekleyen tanışma diskte.
        val qr = telefon().tanismaBaslat() as TanismaBaslatma.Qr
        tb.qrOku(qr.metin, pcIzi)
        // tanisma işlendi ve yazıldı; imleç sonu ve tanisma_tamam'ın yollanması öncesi öldü.
        var t = telefon(cokme("gelen-yazildi"))
        coker { t.esitle() }
        t = telefon()
        tamam(t.esitle())
        tb.oku()
        assertEquals(1, tb.alinanlar.count { it is Icerik.TanismaTamam })
        assertEquals(BagDurumu.ONAY_BEKLIYOR, t.baglar().single().durum)
        assertEquals(tb.kod, t.baglar().single().guvenlikKodu)
        // Onaylandı, yollanmadan öldü.
        assertEquals(OnaySonucu.ONAYLANDI, t.onayla(tb.bagId))
        // koy yollandı ve öldü (çerçeve kablodan çıkmamış olabilir): sonra tek kopya gider.
        t = telefon(cokme("koy-yollandi"))
        coker { t.esitle() }
        // Vestiyer koydu, sonuc yazılmadan öldü: aynı baytlar yeniden yollanır, vestiyer aynı sırayla kabul eder.
        t = telefon(cokme("sonuc-geldi"))
        coker { t.esitle() }
        val ilkSira = servis.bekleyenler(tb.bagId).single().sira
        t = telefon()
        tamam(t.esitle())
        assertEquals(ilkSira, servis.bekleyenler(tb.bagId).single().sira)
        tb.oku()
        assertEquals(1, tb.alinanlar.count { it is Icerik.Dizin })
        // Zarf mühürlendi (sayaç ilerledi), kuyruğa yazılmadan öldü: hiçbir şey yarım kalmaz.
        t = telefon(cokme("muhurlendi"))
        coker { t.sayfaKoy(gorunum()) }
        t = telefon()
        assertEquals(emptyList<String>(), kuyrukDosyalari())
        assertEquals(1, t.sayfaKoy(gorunum()))
        // İmleç yazıldıktan sonra öldü.
        tb.yolla("tazele_iste")
        t = telefon(cokme("imlec-yazildi"))
        coker { t.esitle() }
        t = telefon()
        tamam(t.esitle())
        tb.oku()
        assertEquals(1, tb.alinanlar.filterIsInstance<Icerik.Gorunum>().size)
        assertTrue(t.baglar().single().tazeleIstendi)
        assertTrue(tb.hatalar.isEmpty())
        siralarArtar(tb)
        assertEquals(null, t.sayaclar()["yinelenen"]?.takeIf { it > 1 })
    }

    @Test
    fun servisUlasilamazSonraGelir() {
        val t = telefon()
        val tb = tablet()
        bagla(t, tb)
        t.sayfaKoy(gorunum())
        eslesme.portYerine = kapaliPort()
        assertEquals(EsitlemeSonucu.Ulasilamadi, t.esitle())
        assertTrue(t.sonrakiDenemeMs() in 800L..1200L)
        assertEquals(EsitlemeSonucu.Ulasilamadi, t.esitle())
        assertTrue(t.sonrakiDenemeMs() in 1600L..2400L)
        val t2 = telefon()
        assertEquals(1, t2.baglar().single().bekleyenZarf)
        eslesme.portYerine = null
        tamam(t2.esitle())
        tb.oku()
        assertEquals(1, tb.alinanlar.filterIsInstance<Icerik.Gorunum>().size)
        eslesme.eslesti = false
        assertEquals(EsitlemeSonucu.EslesmeYok, t2.esitle())
        assertEquals(TanismaBaslatma.EslesmeYok, t2.tanismaBaslat())
    }

    @Test
    fun eslesmeDegisimiKuyruguKorur() {
        val t = telefon()
        val tb = tablet()
        bagla(t, tb)
        t.sayfaKoy(gorunum())
        val b = SahteVestiyer().also { kapanacak += it }
        b.tabletKaydet(tb.bagId)
        eslesme.kaydet(b)
        // Yeni PC'nin adresi, eski PC'nin anahtarı: PC doğrulanamaz, hiçbir şey yollanmaz.
        eslesme.servis = b
        eslesme.spkiYerine = servis.pcSpki
        assertEquals(EsitlemeSonucu.PcDogrulanamadi, t.esitle())
        assertEquals(0, b.authYanitSayisi.get())
        assertEquals(1, t.baglar().single().bekleyenZarf)
        eslesme.spkiYerine = null
        tamam(t.esitle())
        assertEquals(1, b.bekleyenler(tb.bagId).size)
        tb.servis = b
        tb.oku()
        assertEquals(1, tb.alinanlar.filterIsInstance<Icerik.Gorunum>().size)
        // Yeni kutu: imleç baştan.
        tb.yolla("tazele_iste")
        tamam(t.esitle())
        assertTrue(t.baglar().single().tazeleIstendi)
    }

    @Test
    fun cevrimdisiBagKaldirma() {
        val t = telefon()
        val tb = tablet()
        bagla(t, tb)
        t.sayfaKoy(gorunum("kulis/genel"))
        t.sayfaKoy(gorunum("ezber/sayfa"))
        tamam(t.esitle())
        assertEquals(2, servis.bekleyenler(tb.bagId).size)
        t.sayfaKoy(gorunum("kulis/hafta/2026-11-30"))
        eslesme.portYerine = kapaliPort()
        val girdi = t.baglar().single().guvenlikKodu
        assertTrue(t.bagiKaldir(tb.bagId))
        assertTrue(t.baglar().isEmpty())
        assertEquals(1, kuyrukDosyalari().size)
        val indeks = File(dizin, "baglar.json").readText()
        assertFalse("onay kaydı ve girdiler silinmeli", indeks.contains("\"girdiler\"") || indeks.contains("\"onay\""))
        assertNotNull(girdi)
        // Bir hafta ulaşılamaz: niyet durur, depo büyümez.
        saat += 7 * TurneBaglari.GUN_MS
        assertEquals(EsitlemeSonucu.Ulasilamadi, t.esitle())
        val ilk = kuyrukDosyalari()
        assertEquals(1, ilk.size)
        // Süreç ölür; 30 güne varınca ayrılma yeniden kapatılır (alıcı eskisini zaman_disi ile atardı).
        val t2 = telefon()
        saat += 23 * TurneBaglari.GUN_MS
        assertEquals(EsitlemeSonucu.Ulasilamadi, t2.esitle())
        assertEquals(1, kuyrukDosyalari().size)
        assertNotEquals(ilk, kuyrukDosyalari())
        eslesme.portYerine = null
        tamam(t2.esitle())
        assertEquals(emptyList<String>(), kuyrukDosyalari())
        tb.oku()
        assertTrue(tb.alinanlar.none { it is Icerik.Gorunum })
        assertTrue(tb.alinanlar.last() is Icerik.Ayrilma)
        assertNull(tb.durum.gonderenler[t2.kendiKarti.bagId])
        assertTrue(tb.hatalar.isEmpty())
    }

    @Test
    fun kimlikSifirlamaDoluKuyrukla() {
        val t = telefon()
        val tb = tablet()
        bagla(t, tb)
        val eski = t.kendiKarti.bagId
        t.sayfaKoy(gorunum())
        assertEquals(1, kuyrukDosyalari().size)
        t.kimligiSifirla()
        assertNotEquals(eski, t.kendiKarti.bagId)
        assertTrue(t.baglar().isEmpty())
        assertEquals(emptyList<String>(), kuyrukDosyalari())
        val koy = servis.koySayisi.get()
        tamam(t.esitle())
        assertEquals(koy, servis.koySayisi.get())
        val t2 = telefon()
        assertEquals(t.kendiKarti.bagId, t2.kendiKarti.bagId)
        assertTrue(t2.baglar().isEmpty())
        assertFalse(File(dizin, "baglar.json").readText().contains(eski))
        // Yeni kimlikle yeniden bağlanılabilir.
        bagla(t2, tablet("tablet2"))
    }

    @Test
    fun kendiAnahtarIslemiDuserse() {
        val t = telefon()
        val tb = tablet()
        bagla(t, tb)
        val telefonBag = t.kendiKarti.bagId
        servis.hamKoy(telefonBag, "0".repeat(32), TurneJson.nesne("v" to JSayi("1")))
        tb.yolla("tazele_iste")
        val bozukSira = servis.bekleyenler(telefonBag).first().sira
        kasa.ariza = true
        val s = t.esitle()
        assertTrue("$s", s is EsitlemeSonucu.AnahtarArizasi && !s.kalici)
        assertEquals(bozukSira, t.imlec().second)
        assertFalse(t.baglar().single().tazeleIstendi)
        assertEquals(1, t.sayaclar()["yapi_bozuk"])
        kasa.ariza = false
        tamam(t.esitle())
        assertTrue(t.baglar().single().tazeleIstendi)
        assertEquals(1, t.sayaclar()["yapi_bozuk"])
    }

    @Test
    fun dusmancaServis() {
        val t = telefon()
        val tb = tablet()
        bagla(t, tb)
        val imlec = t.imlec()
        fun ihlal(beklenen: String? = null) {
            val s = t.esitle()
            assertTrue("$s", s is EsitlemeSonucu.ProtokolIhlali)
            if (beklenen != null) assertEquals(beklenen, (s as EsitlemeSonucu.ProtokolIhlali).neden)
            assertEquals(imlec, t.imlec())
        }
        // Boy: soket sınırını aşan çerçeve (belleğe girmeden düşer) ve metin sınırını az aşan çerçeve.
        servis.welcomeSonrasi = listOf("{\"v\":1,\"type\":\"haber\",\"son_sira\":1,\"x\":\"" + "a".repeat(3 shl 20) + "\"}")
        ihlal("bağlantı koptu")
        servis.welcomeSonrasi = listOf("{\"v\":1,\"type\":\"haber\",\"son_sira\":1,\"x\":\"" + "a".repeat(Vestiyer.AZAMI_ASAGI) + "\"}")
        ihlal("mesaj_cok_buyuk")
        // Bozuk JSON, yinelenen anahtar, üs yazımı.
        for (m in listOf("{", "{\"v\":1,\"type\":\"haber\",\"type\":\"haber\",\"son_sira\":1}", "{\"v\":1,\"type\":\"haber\",\"son_sira\":1e3}")) {
            servis.welcomeSonrasi = listOf(m)
            ihlal("gecersiz_mesaj")
        }
        servis.welcomeSonrasi = listOf(VestiyerAsagi.Welcome("0011223344556677", 0, 0, 1, 0, 1).yaz())
        ihlal("ikinci welcome")
        servis.welcomeSonrasi = emptyList()
        // Yanlış kutu, sıra son_sira'yı aşıyor, ikili çerçeve, başka isteğin sonucu.
        servis.mudahale = { tur, _ -> if (tur == "al") listOf(VestiyerAsagi.Kutu("ffffffffffffffff", emptyList(), 0, false).yaz()) else null }
        ihlal("başka kutu")
        servis.mudahale = { tur, _ ->
            if (tur == "al") listOf("{\"v\":1,\"type\":\"kutu\",\"kutu_id\":\"0011223344556677\",\"zarflar\":[{\"sira\":9,\"yuva\":\"${"0".repeat(32)}\",\"konma_ms\":0,\"zarf\":{}}],\"son_sira\":3,\"devami\":false}") else null
        }
        ihlal("gecersiz_mesaj")
        servis.mudahale = { tur, _ -> if (tur == "al") { servis.ikiliYolla(t.kendiKarti.bagId); emptyList() } else null }
        ihlal("ikili çerçeve")
        t.sayfaKoy(gorunum())
        servis.mudahale = { tur, _ -> if (tur == "koy") listOf(VestiyerAsagi.Sonuc("baska", true, 1).yaz()) else null }
        ihlal("başka isteğin sonucu")
        assertEquals(1, t.baglar().single().bekleyenZarf)
        servis.mudahale = { tur, _ -> if (tur == "al") listOf(VestiyerAsagi.Hata("ic_hata").yaz()) else null }
        val h = t.esitle()
        assertEquals("ic_hata", (h as EsitlemeSonucu.ServisHatasi).kod)
        servis.mudahale = null
        // PC taklidi: imza eşleşmedeki anahtarla tutmaz; auth_response yollanmaz.
        servis.imzaBoz = true
        val auth = servis.authYanitSayisi.get()
        assertEquals(EsitlemeSonucu.PcDogrulanamadi, t.esitle())
        assertEquals(auth, servis.authYanitSayisi.get())
        servis.imzaBoz = false
        tamam(t.esitle())
        tb.oku()
        // Yeniden oynatma: işlenmiş zarf ve tüketilmiş tanışma yeniden konur.
        tb.yolla("tazele_iste")
        tamam(t.esitle())
        t.tazelemeYapildi(tb.bagId)
        servis.hamKoy(t.kendiKarti.bagId, tb.sonYuva!!, TurneJson.oku(tb.sonZarf!!) as JNesne)
        tamam(t.esitle())
        assertEquals(1, t.sayaclar()["yinelenen"])
        assertFalse(t.baglar().single().tazeleIstendi)
    }

    @Test
    fun kotaSiklikVeBilinmeyenAlici() {
        val t = telefon()
        val tb = tablet()
        bagla(t, tb)
        servis.azamiZarf = 1
        t.sayfaKoy(gorunum("kulis/genel"))
        t.sayfaKoy(gorunum("ezber/sayfa"))
        assertEquals(1, tamam(t.esitle()).yollanan)
        assertEquals(1, t.baglar().single().bekleyenZarf)
        val koy = servis.koySayisi.get()
        tamam(t.esitle())
        assertEquals("kota_asildi'dan sonra bir saat beklenir", koy, servis.koySayisi.get())
        saat += 61 * 60_000L
        tb.oku()
        tamam(t.esitle())
        assertEquals(0, t.baglar().single().bekleyenZarf)

        servis.azamiZarf = 2000
        servis.koyDakika = 2
        servis.saat += 120_000
        for (y in listOf("kulis/gun/2026-12-01", "kulis/gun/2026-12-02", "kulis/gun/2026-12-03")) t.sayfaKoy(gorunum(y))
        assertEquals(2, tamam(t.esitle()).yollanan)
        assertEquals(1, t.baglar().single().bekleyenZarf)
        val koy2 = servis.koySayisi.get()
        tamam(t.esitle())
        assertEquals("cok_sik'tan sonra bir dakika beklenir", koy2, servis.koySayisi.get())
        saat += 61_000
        servis.saat += 61_000
        assertEquals(1, tamam(t.esitle()).yollanan)

        // Alıcı bu PC'de eşlemesiz: günde bir denenir, 7 günde düşer.
        servis.tabletSil(tb.bagId)
        t.sayfaKoy(gorunum())
        tamam(t.esitle())
        assertEquals(1, t.baglar().single().bekleyenZarf)
        repeat(8) {
            saat += TurneBaglari.GUN_MS + 60_000
            servis.saat += 61_000
            t.esitle()
        }
        assertEquals(0, t.baglar().single().bekleyenZarf)
        assertEquals(1, t.sayaclar()["dusen_alici_bilinmiyor"])
    }

    @Test
    fun eskiServisVeOnaySuresi() {
        val eski = SahteVestiyer(eskiServis = true).also { kapanacak += it }
        eslesme.kaydet(eski)
        val t = telefon()
        eslesme.servis = eski
        assertEquals(EsitlemeSonucu.ServisEski, t.esitle())
        assertEquals(30L * 60_000, t.sonrakiDenemeMs())
        eslesme.servis = servis
        // Onay 15 dakikada verilmezse bağ kalkar ve ayrilma gider.
        val tb = tablet()
        val qr = t.tanismaBaslat() as TanismaBaslatma.Qr
        tb.qrOku(qr.metin, pcIzi)
        tamam(t.esitle())
        saat += Turne.ONAY_BEKLEME_MS + 1
        assertEquals(OnaySonucu.SURE_DOLDU, t.onayla(tb.bagId))
        assertTrue(t.baglar().isEmpty())
        tamam(t.esitle())
        tb.oku()
        assertTrue(tb.alinanlar.last() is Icerik.Ayrilma)
        // İptal edilen QR'ın tanışması kabul edilmez.
        val tb2 = tablet("tablet2")
        val qr2 = t.tanismaBaslat() as TanismaBaslatma.Qr
        t.tanismayiIptal(qr2.tid)
        tb2.qrOku(qr2.metin, pcIzi)
        tamam(t.esitle())
        assertTrue(t.baglar().isEmpty())
        assertEquals(1, t.sayaclar()["gonderen_tanimsiz"])
    }

    // --------------------------------------------------------------------------------------------
    // Bağımsız inceleme: regresyon sınamaları
    // --------------------------------------------------------------------------------------------

    private fun indeksiDuzenle(degistir: (JNesne) -> Unit) {
        val f = File(dizin, "baglar.json")
        val n = TurneJson.oku(f.readText()) as JNesne
        degistir(n)
        f.writeText(TurneJson.yaz(n))
    }

    private fun tekBag(n: JNesne) = (n["baglar"] as JDizi).ogeler.single() as JNesne

    private fun onayBekleyen(t: TurneBaglari, tb: SahteTablet): TanismaBaslatma.Qr {
        val qr = t.tanismaBaslat() as TanismaBaslatma.Qr
        tb.qrOku(qr.metin, pcIzi)
        tamam(t.esitle())
        assertEquals(BagDurumu.ONAY_BEKLIYOR, t.baglar().single().durum)
        return qr
    }

    /** Onaylı ama ele geçmiş tablet: sınırsız işlenmiş kaydı indeksi şişirir (zarf başına tam yazma, 8 MiB'ta silinme). */
    @Test
    fun islenmisKaydiGondereniBasinaSinirli() {
        val t = telefon(azamiIslenmis = 8)
        val tb = tablet()
        bagla(t, tb)
        repeat(20) { tb.yolla("gorunum_sil", "hepsi" to JMantik(true)) }
        assertEquals(20, tamam(t.esitle()).alinan)
        val isl = (TurneJson.oku(File(dizin, "baglar.json").readText()) as JNesne)["islenmis"] as JNesne
        assertTrue("${(isl[tb.bagId] as JNesne).alanlar.size}", (isl[tb.bagId] as JNesne).alanlar.size <= 8)
        // En yenisi hâlâ yinelenen sayılır.
        servis.hamKoy(t.kendiKarti.bagId, tb.sonYuva!!, TurneJson.oku(tb.sonZarf!!) as JNesne)
        tamam(t.esitle())
        assertEquals(1, t.sayaclar()["yinelenen"])
    }

    /** 29. günde `ayrilma` yeniden kapatılırken süreç ölürse eski zarf dosyası indeksten önce silinmiş olmamalı. */
    @Test
    fun ayrilmaYenidenKapatilirkenCokmeNiyetiKaybetmez() {
        val t = telefon()
        val tb = tablet()
        bagla(t, tb)
        eslesme.portYerine = kapaliPort()
        assertTrue(t.bagiKaldir(tb.bagId))
        saat += 30 * TurneBaglari.GUN_MS
        val t2 = telefon(cokme("muhurlendi"))
        coker { t2.esitle() }
        val t3 = telefon()
        assertEquals(1, kuyrukDosyalari().size)
        eslesme.portYerine = null
        tamam(t3.esitle())
        tb.oku()
        assertTrue(tb.alinanlar.last() is Icerik.Ayrilma)
        assertNull(tb.durum.gonderenler[t3.kendiKarti.bagId])
    }

    /** Düzenlenmiş `baglar.json`: onay bekleyen bağ "onaylı" görünmez (gönderme kapısı zaten tutuyordu). */
    @Test
    fun elleDuzenlenmisDepoOnaySaymaz() {
        val t = telefon()
        val tb = tablet()
        onayBekleyen(t, tb)
        indeksiDuzenle { tekBag(it).alanlar["durum"] = JMetin("onayli") }
        val t2 = telefon()
        assertTrue(t2.baglar().none { it.durum == BagDurumu.ONAYLI })
        assertEquals(0, t2.sayfaKoy(gorunum()))
    }

    /** Onaylı bağın gösterilen güvenlik kodu mühürlü onay kaydından gelir, düzenlenebilir girdilerden değil. */
    @Test
    fun onayliBaginGuvenlikKoduDosyadanDegismez() {
        val t = telefon()
        val tb = tablet()
        bagla(t, tb)
        val kod = t.baglar().single().guvenlikKodu.kod
        indeksiDuzenle { (tekBag(it)["girdiler"] as JNesne).alanlar["n"] = JMetin(Kodlama.base64Yaz(ByteArray(16))) }
        val t2 = telefon()
        assertEquals(BagDurumu.ONAYLI, t2.baglar().single().durum)
        assertEquals(kod, t2.baglar().single().guvenlikKodu.kod)
    }

    /** Zarf açılırken QR iptal edilirse (açma bağlamı iptalden önce alınmış) tanışma kabul edilmez. */
    @Test
    fun acilirkenIptalEdilenTanismaKabulEdilmez() {
        val t = telefon()
        val tb = tablet()
        val qr = t.tanismaBaslat() as TanismaBaslatma.Qr
        tb.qrOku(qr.metin, pcIzi)
        val k = servis.bekleyenler(t.kendiKarti.bagId).single()
        val r = ZarfAcici.ac(TurneJson.yaz(k.zarf), t.acmaBaglami(t.kimlik)) as AcmaSonucu.Acildi
        t.tanismayiIptal(qr.tid)
        t.gelenIsle(t.kimlik, r, "0011223344556677", k.sira)
        assertTrue(t.baglar().isEmpty())
        assertFalse(File(dizin, "baglar.json").readText().contains(tb.bagId))
    }

    /** Saat bir gün geri giderse onay bekleyen bağ asılı kalmaz (onaylanamaz da): kalkar, `ayrilma` gider. */
    @Test
    fun saatGeriGidinceBekleyenOnayAsiliKalmaz() {
        val t = telefon()
        val tb = tablet()
        onayBekleyen(t, tb)
        saat -= TurneBaglari.GUN_MS
        tamam(t.esitle())
        assertTrue(t.baglar().isEmpty())
    }

    /** `alici_bilinmiyor`'dan sonra saat geri giderse zarf (ör. `ayrilma`) 7 gün dolmadan düşmez. */
    @Test
    fun saatGeriGidinceBilinmeyenAliciZarfiDusmez() {
        val t = telefon()
        val tb = tablet()
        bagla(t, tb)
        servis.tabletSil(tb.bagId)
        t.sayfaKoy(gorunum())
        tamam(t.esitle())
        assertEquals(1, t.baglar().single().bekleyenZarf)
        saat -= 2 * TurneBaglari.GUN_MS
        servis.saat += 61_000
        t.esitle()
        assertEquals(1, t.baglar().single().bekleyenZarf)
        assertNull(t.sayaclar()["dusen_alici_bilinmiyor"])
    }

    /** Disk dolu (zarf yazılamadı): yarım kalan işlem bellekte kalıp sonraki yazmayla diske geçmez (`ayrilma`sız kaldırma). */
    @Test
    fun yazilamayanIslemGeriAlinir() {
        var silah = false
        val t = telefon({ if (silah && it == "muhurlendi") { silah = false; throw IOException("test: disk dolu") } })
        val tb = tablet()
        bagla(t, tb)
        silah = true
        try {
            t.bagiKaldir(tb.bagId)
            fail("atmalıydı")
        } catch (_: IOException) {
        }
        assertEquals(BagDurumu.ONAYLI, t.baglar().single().durum)
        assertEquals(1, t.sayfaKoy(gorunum()))
        assertTrue(t.bagiKaldir(tb.bagId))
        tamam(t.esitle())
        tb.oku()
        assertTrue(tb.alinanlar.last() is Icerik.Ayrilma)
    }

    /** "Unut": silinen yuvanın henüz yollanmamış görünümü kuyrukta kalıp silmeden sonra tablete gitmez. */
    @Test
    fun silinenYuvaninBekleyenGorunumuGitmez() {
        val t = telefon()
        val tb = tablet()
        bagla(t, tb)
        eslesme.portYerine = kapaliPort()
        t.sayfaKoy(gorunum("ezber/sayfa"))
        t.sayfaKoy(gorunum("kulis/genel"))
        t.sayfaKoy(SayfaIcerigi.GorunumSil(listOf("ezber/sayfa")))
        assertEquals(2, t.baglar().single().bekleyenZarf)
        eslesme.portYerine = null
        tamam(t.esitle())
        tb.oku()
        assertEquals(listOf("kulis/genel"), tb.alinanlar.filterIsInstance<Icerik.Gorunum>().map { it.yuvaAdi })
        t.sayfaKoy(gorunum("ezber/sayfa"))
        t.sayfaKoy(SayfaIcerigi.GorunumSil(null))
        tamam(t.esitle())
        tb.oku()
        assertEquals(listOf("kulis/genel"), tb.alinanlar.filterIsInstance<Icerik.Gorunum>().map { it.yuvaAdi })
    }

    /** Aynı depoyu açmış iki örnek: eskisi kaldırılmış bağa sayfa kapatamaz ve bağı diskte diriltemez. */
    @Test
    fun ikiOrnekKaldirilanBagiDiriltemez() {
        val t1 = telefon()
        val tb = tablet()
        bagla(t1, tb)
        val t2 = telefon()
        assertTrue(t2.bagiKaldir(tb.bagId))
        val once = kuyrukDosyalari()
        try {
            t1.sayfaKoy(gorunum())
            fail("eski örnek yazmamalı")
        } catch (_: IOException) {
        }
        assertEquals(once, kuyrukDosyalari())
        assertEquals(EsitlemeSonucu.YerelHata, t1.esitle())
        assertTrue(telefon().baglar().isEmpty())
    }
}
