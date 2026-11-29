package dev.eren.ajanda.ekran.sahne.kulis.medya

import dev.eren.ajanda.ekran.sahne.kulis.KaynakHali
import dev.eren.ajanda.ekran.sahne.kulis.KulisEsleyici
import dev.eren.ajanda.ekran.sahne.kulis.KulisKaynaklari
import dev.eren.ajanda.ekran.sahne.kulis.MotorKulisKaynagi
import dev.eren.ajanda.ekran.sahne.kulis.KulisHali
import dev.eren.ajanda.ekran.sahne.kulis.RepertuvarSatiri
import dev.eren.ajanda.ekran.sahne.kulis.halka.DokumTuru
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaEsleyici
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaMedyasi
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaMetni
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaOrnekleri
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.Denetim
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.KaynakHesap
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.KaynakMetni
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.KaynakOrnekleri
import dev.eren.ajanda.ekran.sahne.kulis.repertuvar.RepertuvarMetni
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.MedyaUygulamaTeshisi
import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekMedya
import dev.eren.ajanda.gozlem.OrnekSenaryo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Çalan medyanın arayüzdeki saf hesabı (KULIS-KAYNAKLAR.md §4.1, §7.4, §7.5, §7.7): kaynak satırının hâlleri, Repertuvar'ın
 * dizilişi ve görünürlüğü, halkanın okuması ve dökümü, içerik adının Repertuvar dışına taşınmaması.
 */
class MedyaHesapTest {
    private val o = KaynakOrnekleri
    private val m = MedyaOrnekleri

    private fun satirlar(k: KulisKaynaklari, kisitli: Boolean = false) = KaynakHesap.satirlar(k, false, o.BUGUN, o.DILIM, kisitli)
    private fun medya(k: KulisKaynaklari, kisitli: Boolean = false) = satirlar(k, kisitli).single { it.kaynak == Kaynak.MEDYA }

    // ---- kaynak satırı ---------------------------------------------------------------------------------------------

    @Test
    fun medyaKaynagiOlmayanYapidaSatirYokVeEskiSatirlarAyni() {
        val eski = o.hepsiAcik()
        assertEquals(KaynakHali.CIHAZDA_YOK, eski.medya)
        assertEquals(listOf(Kaynak.AJANDA, Kaynak.EKRAN, Kaynak.ADIM, Kaynak.SARJ), satirlar(eski).map { it.kaynak })
        assertFalse(KaynakHesap.medyaVar(eski))
        assertEquals(KaynakMetni.SILINECEKLER, KaynakMetni.silinecekler(KaynakHesap.medyaVar(eski)))
        // Motorun örneği de (medya okuyucusu yok) aynı: satır çizilmez.
        val ornek = KulisKaynaklari.durumlardan(OrnekGozlem.motor(OrnekSenaryo.DOLU).kaynaklar())
        assertEquals(KaynakHali.CIHAZDA_YOK, ornek.medya)
        // Durumu hiç bildirilmemiş kaynak "izin yok" sayılmaz.
        assertEquals(KaynakHali.CIHAZDA_YOK, KulisKaynaklari.durumlardan(eski.ham).medya)
    }

    @Test
    fun izinYokkenIzninNeIcinOlduguVeYoluYazar() {
        val s = medya(m.izinYok())
        assertEquals(Denetim.AYARLARDAN_IZIN_VER, s.denetim)
        assertFalse(s.acik)
        assertTrue("açıklama bildirimlerin okunmadığını söyler", "Bildirimlerin okunmaz." in s.aciklama)
        assertEquals(KaynakMetni.MEDYA_IZIN_GEREKLI, s.durum)
        assertTrue("izin geniştir ve yalnız ne için kullanıldığı yazılıdır", "geniştir" in s.durum!! && "yalnız" in s.durum!!)
        assertEquals(listOf(KaynakMetni.MEDYA_ADIM_1), s.adimlar)
        assertNull(s.ikinciDugme)
        assertNull(s.altAnahtar)
        assertTrue(KaynakHesap.medyaVar(m.izinYok()))
        assertTrue("çalan medya" in KaynakMetni.silinecekler(true))

        // Mağaza dışından kurulumda (Android 13+) kısıtlı ayar adımı ve uygulama bilgisi düğmesi de var.
        val k = medya(m.izinYok(), kisitli = true)
        assertEquals(listOf(KaynakMetni.MEDYA_ADIM_1, KaynakMetni.MEDYA_ADIM_KISITLI), k.adimlar)
        assertEquals(KaynakMetni.UYGULAMA_BILGISINI_AC, k.ikinciDugme)
        assertTrue("Kısıtlı ayarlara izin ver" in k.adimlar[1])
    }

    @Test
    fun izinKapatilincaNeZamandanBeriGorunmediginiSoyler() {
        val s = medya(m.izinKapatilmis())
        assertEquals(Denetim.AYARLARDAN_IZIN_VER, s.denetim)
        assertEquals("Bildirim erişimi kapandı; dün 22:15'ten beri çalanlar görünmüyor. Toplanmış olan, sen silene dek durur.", s.durum)
    }

    @Test
    fun toplaniyorkenAnahtarAdSaklamaVeDokum() {
        val s = medya(m.acik())
        assertEquals(Denetim.ANAHTAR, s.denetim)
        assertTrue(s.acik && s.murekkepli && s.geriAlinabilir)
        assertEquals("Kayıtlar dokuz gün öncesinden başlıyor.", s.durum)
        assertEquals(KaynakMetni.ADLARI_SAKLA, s.altAnahtar!!.ad)
        assertTrue(s.altAnahtar!!.acik)
        assertEquals(KaynakMetni.ADLAR_ACIK, s.altAnahtar!!.aciklama)
        assertEquals("Son bir günde: Müzik 5 oturum, Kısa Video 2 oturum (kanalı gelmiyor), Tarayıcı 1 oturum (adı gelmiyor).", s.teshis)

        // Ad saklama kapalı: anahtar kapalı, ne saklandığı yazılı; dökümde ad ayrımı yok (bilinmiyor).
        val kapali = medya(m.acik(adlar = false))
        assertFalse(kapali.altAnahtar!!.acik)
        assertEquals(KaynakMetni.ADLAR_KAPALI, kapali.altAnahtar!!.aciklama)
        assertEquals("Son bir günde: Müzik 5 oturum, Kısa Video 2 oturum, Tarayıcı 1 oturum.", kapali.teshis)

        // Anahtar hemen yer değiştirsin diye model kopyası.
        val cevrilmis = KaynakHesap.adlariDegistir(m.acik(), false)
        assertFalse(medya(cevrilmis).altAnahtar!!.acik)

        assertEquals(KaynakMetni.MEDYA_HENUZ_YOK, medya(m.yeniAcik()).durum)
        assertNull(medya(m.yeniAcik()).teshis)
    }

    @Test
    fun dinleyiciBagliDegilkenKapsamBoslugunuSoyler() {
        val s = medya(m.kopuk())
        assertEquals("Dinleyici 18:40'tan beri bağlı değil; o aradan sonrası bilinmiyor.", s.durum)
        // Dün kopmuşsa gün de yazılır.
        assertEquals(
            "Dinleyici dün 18:40'tan beri bağlı değil; o aradan sonrası bilinmiyor.",
            KaynakMetni.dinleyiciKopuk(m.bugun(18, 40) - 86_400_000L, o.BUGUN, o.DILIM),
        )
        assertEquals(
            "Dinleyici 9 Mart 07:05'ten beri bağlı değil; o aradan sonrası bilinmiyor.",
            KaynakMetni.dinleyiciKopuk(m.bugun(7, 5) - 3 * 86_400_000L, o.BUGUN, o.DILIM),
        )
        // Hiç bağlanmadıysa.
        val hic = m.kaynaklar(KaynakHali.ACIK, dev.eren.ajanda.gozlem.MedyaDurumu(bagli = false, sonGorulmeMs = null, adlarSaklaniyor = true))
        assertEquals(KaynakMetni.DINLEYICI_BEKLENIYOR, medya(hic).durum)
    }

    @Test
    fun kapaliKaynakGenelSatirdirHalDegisimiIzlenir() {
        val s = medya(m.kapali())
        assertEquals(Denetim.ANAHTAR, s.denetim)
        assertFalse(s.acik)
        assertEquals(KaynakMetni.KAPALI, s.durum)
        assertNull("kapalıyken ikinci anahtar yok", s.altAnahtar)
        assertEquals(setOf(Kaynak.MEDYA), KaynakHesap.degisenler(m.izinYok(), m.acik()))
        assertEquals(setOf(Kaynak.MEDYA), KaynakHesap.izniGelenler(m.izinYok(), m.acik()))
        assertEquals(KaynakHali.KAPALI, KaynakHesap.degistir(m.acik(), Kaynak.MEDYA, KaynakHali.KAPALI).medya)
    }

    @Test
    fun dokumCokUygulamadaKisalir() {
        val cok = (1..6).map { MedyaUygulamaTeshisi("Uygulama $it", 7 - it, 7 - it, 7 - it, 0) }
        assertEquals(
            "Son bir günde: Uygulama 1 6 oturum, Uygulama 2 5 oturum, Uygulama 3 4 oturum, Uygulama 4 3 oturum ve 2 uygulama daha.",
            KaynakMetni.medyaTeshisi(cok, true),
        )
        assertEquals(
            "Son bir günde: Müzik 4 oturum (3 tanesinin adı geldi).",
            KaynakMetni.medyaTeshisi(listOf(MedyaUygulamaTeshisi("Müzik", 4, 3, 3, 3)), true),
        )
        assertNull(KaynakMetni.medyaTeshisi(emptyList(), true))
    }

    // ---- Repertuvar -------------------------------------------------------------------------------------------------

    private fun sayfalar(medya: OrnekMedya, senaryo: OrnekSenaryo = OrnekSenaryo.DOLU) =
        (KulisEsleyici.yukle(MotorKulisKaynagi(OrnekGozlem.motor(senaryo, medya = medya), toplasin = false)) as KulisHali.Hazir).sayfalar

    @Test
    fun repertuvarSureyeGoreDizilirYinelenenTekSatirAdsizUygulamaAdiyla() {
        val r = sayfalar(OrnekMedya.DOLU).bugun.repertuvar
        assertEquals(
            listOf("Şehir Sesleri, 12. Bölüm" to 50, "Eski Radyoları Onarmak, 4. Bölüm" to 45, null to 25, "Gece Treni" to 12, "Uzak Liman" to 5, "Yağmur Sonrası" to 4),
            r.filter { it.baslik?.startsWith("Fırında") != true }.map { it.baslik to it.dk },
        )
        assertEquals("süreye göre üçüncü: 42 dk", 2, r.indexOfFirst { it.baslik?.startsWith("Fırında") == true })
        val tren = r.first { it.baslik == "Gece Treni" }
        assertEquals(RepertuvarSatiri("Gece Treni", "Kıyı Orkestrası", "Müzik", dk = 12, kez = 3, ilkDk = 8 * 60 + 12), tren)
        assertEquals("Kıyı Orkestrası · Müzik · 3 kez", RepertuvarMetni.altSatir(tren))
        assertEquals("Gece Treni, Kıyı Orkestrası, Müzik, 12 dakika, 3 kez", RepertuvarMetni.erisim(tren))
        val adsiz = r.first { it.baslik == null }
        assertEquals("Tarayıcı", RepertuvarMetni.ad(adsiz))
        assertEquals(RepertuvarMetni.ADSIZ, RepertuvarMetni.altSatir(adsiz))
        assertEquals("Hepsini göster (7)", RepertuvarMetni.hepsiniGoster(r.size))
    }

    @Test
    fun repertuvarYalnizKaynakCalisirkenVeAdlarSaklanirkenGorunur() {
        // Kaynak yok, izin yok: bölüm de yok.
        assertTrue(sayfalar(OrnekMedya.YOK).gunler.all { it.repertuvar.isEmpty() })
        assertTrue(sayfalar(OrnekMedya.IZIN_YOK).gunler.all { it.repertuvar.isEmpty() })
        // Dinleyici kopuk olsa da toplanmış olan görünür (18:40'tan sonrası yok).
        val kopuk = sayfalar(OrnekMedya.KOPUK).bugun.repertuvar
        assertTrue(kopuk.isNotEmpty() && kopuk.none { it.baslik?.startsWith("Eski Radyoları") == true })
        // Ad saklama kapatılınca bölüm çizilmez (adlar silinmedi; yalnız gösterilmez).
        val motor = OrnekGozlem.motor(OrnekSenaryo.DOLU, medya = OrnekMedya.DOLU)
        motor.medyaAdlariniSakla(false)
        val kapali = (KulisEsleyici.oku(MotorKulisKaynagi(motor, toplasin = false)) as KulisHali.Hazir).sayfalar
        assertFalse(KulisEsleyici.repertuvarGorunur(kapali.kaynaklar))
        assertTrue(kapali.gunler.all { it.repertuvar.isEmpty() })
        motor.medyaAdlariniSakla(true)
        val acik = (KulisEsleyici.oku(MotorKulisKaynagi(motor, toplasin = false)) as KulisHali.Hazir).sayfalar
        assertTrue(acik.bugun.repertuvar.isNotEmpty())
    }

    /** §7.4 [K]: içerik adı hikâyeye, başlığa, kenar notuna, afişe, rekora, okumaya ve döküme taşınmaz. */
    @Test
    fun icerikAdlariRepertuvarDisinaTasinmaz() {
        val s = sayfalar(OrnekMedya.DOLU)
        val adlar = listOf("Gece Treni", "Uzak Liman", "Yağmur Sonrası", "Şehir Sesleri", "Ekşi Maya", "Eski Radyoları", "Kıyı Orkestrası", "Mutfak Defteri", "Lehim ve Lamba", "Kayıt Odası")
        val metinler = buildList {
            for (g in s.gunler) {
                add(g.baslik)
                addAll(g.hikaye.paragraflar.map { it.toString() })
                g.kenarNotu?.let { add(it.metin) }
                addAll(g.gorunum.anlati.paragraflar)
                val halka = HalkaEsleyici.esle(g.gorunum)
                addAll(HalkaMetni.dokum(halka).flatMap { listOf(it.metin, it.erisim) })
                for (dk in 0 until 1440 step 3) HalkaMetni.okuma(halka, dk).let { add(it.satir); add(it.ek.orEmpty()); add(it.erisim) }
                add(HalkaMetni.ozet(halka))
            }
            s.afis?.let { add(it.ad); add(it.altSatir) }
            add(s.hafta.ad.ad)
            add(s.hafta.ad.neden)
            add(s.icgoruler.toString())
            add(s.rekorlar.toString())
            add(s.seriler.toString())
        }
        for (ad in adlar) assertTrue("'$ad' Repertuvar dışında geçiyor", metinler.none { ad in it })
        // Sınama boş değil: adlar Repertuvar'da var.
        assertTrue(s.bugun.repertuvar.any { it.baslik == "Gece Treni" })
    }

    // ---- halka ------------------------------------------------------------------------------------------------------

    @Test
    fun halkaOkumasiCalaniEkSatirdaUygulamaAdiylaSoyler() {
        val d = HalkaOrnekleri::d
        val gun = HalkaOrnekleri.dolu().copy(
            medya = listOf(HalkaMedyasi(d("12:40"), d("13:22"), "Kısa Video"), HalkaMedyasi(d("16:00"), d("16:50"), "Müzik")),
        )
        // Ekran açıkken: ekran satırı aynı, çalan ek satırda (13:00–13:40 şarjda da).
        val acik = HalkaMetni.okuma(gun, d("13:05").toInt())
        assertEquals("Ekran açık: Kısa Video", acik.satir)
        assertEquals("Şarjdaydı · Kısa Video çalıyordu", acik.ek)
        assertEquals("13:05, ekran açık: Kısa Video, izle ve dinle, şarjdaydı, Kısa Video çalıyordu", acik.erisim)
        // Ekran kapalıyken çalan (dinleme): ekran satırı "kapalı" der, ek satır çalanı.
        val kapali = HalkaMetni.okuma(gun, d("16:20").toInt())
        assertTrue(kapali.satir.startsWith("Ekran kapalı"))
        assertEquals("Müzik çalıyordu", kapali.ek)
        // Çalmayan anda ek yok; medyasız günde okuma eskisiyle aynı.
        assertNull(HalkaMetni.okuma(gun, d("10:30").toInt()).ek)
        val eski = HalkaOrnekleri.dolu()
        for (dk in 0 until 1440 step 7) if (gun.medya.none { dk + 0.5 >= it.basDk && dk + 0.5 < it.bitDk }) {
            assertEquals(HalkaMetni.okuma(eski, dk), HalkaMetni.okuma(gun, dk))
        }
        // Bugünde, şimdi çalıyorsa şimdiki zaman.
        val bugun = HalkaOrnekleri.bugun("14:32").copy(medya = listOf(HalkaMedyasi(d("14:00"), d("14:32"), "Müzik")))
        assertEquals("Müzik çalıyor", HalkaMetni.okuma(bugun, bugun.ustDk).ek)
    }

    @Test
    fun gunDokumuCalaniUygulamaVeSureyleYazar() {
        val d = HalkaOrnekleri::d
        val gun = HalkaOrnekleri.dolu().copy(medya = listOf(HalkaMedyasi(d("16:00"), d("16:50"), "Müzik")))
        val satir = HalkaMetni.dokum(gun).single { it.tur == DokumTuru.MEDYA }
        assertEquals("16:00–16:50", satir.saat)
        assertEquals("Çalan medya: Müzik, 50${HalkaMetni.BOLUNMEZ}dk", satir.metin)
        assertEquals(16 * 60, satir.dk)
        assertTrue(HalkaMetni.dokum(HalkaOrnekleri.dolu()).none { it.tur == DokumTuru.MEDYA })
    }

    @Test
    fun eslemeMedyayiUygulamaAdiylaTasir() {
        val g = OrnekGozlem.motor(OrnekSenaryo.DOLU, medya = OrnekMedya.DOLU).gun()
        val h = HalkaEsleyici.esle(g)
        assertEquals(g.halka.medya.size, h.medya.size)
        assertTrue(h.medya.isNotEmpty())
        assertEquals(setOf("Müzik", "Kısa Video", "Tarayıcı"), h.medya.map { it.uygulama }.toSet())
        assertTrue(HalkaEsleyici.esle(OrnekGozlem.motor(OrnekSenaryo.DOLU).gun()).medya.isEmpty())
    }
}
