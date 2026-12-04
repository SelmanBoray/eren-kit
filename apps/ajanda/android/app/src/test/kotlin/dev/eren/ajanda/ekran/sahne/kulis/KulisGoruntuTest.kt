package dev.eren.ajanda.ekran.sahne.kulis

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.kulis.halka.HALKA
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.LocalKaynakKapisi
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.PcOrnekleri
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.SahtePcKapisi
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.ekran.sahne.tema.kulisRenk
import dev.eren.ajanda.gozlem.Ogrenme
import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekSenaryo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * Kulis iskeletinin cihazsız görüntüleri (uydurma örnek veri, saat Perşembe 21:30): dolu (açık, koyu, aşağı
 * kaydırılmış, dün), izin yok, öğreniyor, boş gün (az veri), büyük yazı, yükleniyor, izin hatası, girişin ortası,
 * hareketi azalt; gün halkası yerinde (dolu açık/koyu, geçmiş gün, izin yok, boş gün, büyük yazı, azalt, ilk açılış ipucu); bir de malzeme takımı (kart, yırtık kenar, koçan, damga, izin notu).
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "*kulis.KulisGoruntuTest*"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class KulisGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val bugun: LocalDate = OrnekGozlem.VARSAYILAN_SIMDI.toLocalDate()

    private fun hal(s: OrnekSenaryo): KulisHali = KulisEsleyici.yukle(MotorKulisKaynagi(OrnekGozlem.motor(s), toplasin = false))

    private fun kur(
        hal: KulisHali,
        koyu: Boolean = false,
        hareket: SahneHareket = SahneHareket.Tam,
        giris: Boolean = false,
        gun: LocalDate? = null,
        sonra: Long = 1_000,
        yuvalar: KulisYuvalari = YER_TUTUCULAR,
        ipucu: Boolean = false,
    ) {
        kural.mainClock.autoAdvance = false
        kural.setContent {
            // Kaynaklar bölümünün kapısı sabit (eşleşmemiş bilgisayar): tam sayfa cihazın kanal dosyasına ve G/Ç
            // zamanlamasına bağlı kalmasın (gerçek kapı bilgisayar satırını saatten bağımsız bir anda getiriyordu).
            CompositionLocalProvider(LocalKaynakKapisi provides remember { SahtePcKapisi(PcOrnekleri.eslesmedi) }) {
                SahneTema(koyu = koyu, hareket = hareket) {
                    KulisSahnesi(hal, bugun, onKapat = {}, gun = gun, yuvalar = yuvalar, girisHareketi = giris, ipucu = ipucu)
                }
            }
        }
        ilerle(sonra)
    }

    private fun ilerle(ms: Long) {
        kural.mainClock.advanceTimeBy(ms)
        kural.mainClock.advanceTimeByFrame()
    }

    /** Günün kâğıdını [dp] kadar aşağı kaydırır. */
    private fun kaydir(tarih: LocalDate, dp: Float) {
        val px = dp * kural.density.density
        kural.onNodeWithTag(kagitEtiketi(tarih)).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, px) }
        ilerle(1_200)
    }

    /** Günün kâğıdını halka görünecek biçimde kaydırır. */
    private fun halkayaKaydir(tarih: LocalDate, ms: Long = 1_200) {
        // performScrollTo saati durmuş kuralda kaydırma animasyonunu bekleyip takılır; ScrollBy ile ortala.
        // boundsInRoot görünmeyeni kırpar; konum ve boy kırpılmamış.
        val halka = kural.onNode(hasTestTag(HALKA) and hasAnyAncestor(hasTestTag(kagitEtiketi(tarih)))).fetchSemanticsNode()
        val ekran = kural.onRoot().fetchSemanticsNode().size.height
        val fark = halka.positionInRoot.y + halka.size.height / 2f - ekran / 2f + 30 * kural.density.density
        kural.onNodeWithTag(kagitEtiketi(tarih)).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, fark) }
        ilerle(ms)
    }

    /** Günün kâğıdını, [metin]'i taşıyan düğüm ekran yüksekliğinin [oran]'ına gelecek biçimde kaydırır (bölümler uzadıkça yer değişir). */
    private fun yaziyaKaydir(tarih: LocalDate, metin: String, oran: Float = 0.36f) {
        val dugum = kural.onNode(hasText(metin) and hasAnyAncestor(hasTestTag(kagitEtiketi(tarih)))).fetchSemanticsNode()
        val ekran = kural.onRoot().fetchSemanticsNode().size.height
        val fark = dugum.positionInRoot.y - ekran * oran
        kural.onNodeWithTag(kagitEtiketi(tarih)).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, fark) }
        ilerle(1_200)
    }

    private fun kare(ad: String) =kural.onRoot().captureRoboImage("src/test/screenshots/kulis/kulis_$ad.png")

    @Test fun doluAcik() { kur(hal(OrnekSenaryo.DOLU)); kare("dolu_acik") }

    @Config(qualifiers = "+night")
    @Test fun doluKoyu() { kur(hal(OrnekSenaryo.DOLU), koyu = true); kare("dolu_koyu") }

    /** Gündüz (14:20; 19:00'dan önce): başlığın altında "gün sürüyor" notu, hikâye şimdiki zamanda. */
    @Test
    fun gunduz() {
        val ogleden = OrnekGozlem.VARSAYILAN_SIMDI.withHour(14).withMinute(20)
        kur(KulisEsleyici.yukle(MotorKulisKaynagi(OrnekGozlem.motor(OrnekSenaryo.DOLU, ogleden), toplasin = false)))
        kare("gunduz")
    }

    /** Kâğıt üst çubuğa değdi: çubuk kâğıt zeminli, yazı mürekkep; hikâyenin sonu ve kenar notu. */
    @Test
    fun doluAsagi() {
        kur(hal(OrnekSenaryo.DOLU))
        kaydir(bugun, 300f)
        kare("dolu_asagi")
    }

    @Config(qualifiers = "+night")
    @Test
    fun doluKoyuAsagi() {
        kur(hal(OrnekSenaryo.DOLU), koyu = true)
        kaydir(bugun, 300f)
        kare("dolu_koyu_asagi")
    }

    /** Dün (Çarşamba kapağı), kenar notlu bir gün. */
    @Test
    fun gecmisGun() {
        val d = bugun.minusDays(2)
        kur(hal(OrnekSenaryo.DOLU), gun = d)
        kare("gecmis_gun")
        kaydir(d, 340f)
        kare("gecmis_gun_asagi")
    }

    @Test
    fun izinYok() {
        kur(hal(OrnekSenaryo.IZIN_YOK))
        kare("izin_yok")
        kaydir(bugun, 320f)
        kare("izin_yok_asagi")
    }

    @Test
    fun ogreniyor() {
        kur(hal(OrnekSenaryo.OGRENIYOR))
        kare("ogreniyor")
        yaziyaKaydir(bugun, KulisMetin.SUFLOR_EZBERLIYOR)
        kare("ogreniyor_asagi")
    }

    @Test fun bosGun() { kur(hal(OrnekSenaryo.BOS_GUN)); kare("bos_gun") }

    /** İlk açılış: halkanın okuma alanında ipucu (§5.4, ilk üç oturum). */
    @Test
    fun yeniKurulum() {
        kur(hal(OrnekSenaryo.YENI), ipucu = true)
        kare("yeni_kurulum")
        halkayaKaydir(bugun)
        kare("yeni_kurulum_halka")
    }

    @Config(fontScale = 1.5f)
    @Test
    fun buyukYazi() {
        kur(hal(OrnekSenaryo.DOLU))
        kare("buyuk_yazi")
        kaydir(bugun, 400f)
        kare("buyuk_yazi_asagi")
    }

    @Config(fontScale = 1.5f)
    @Test
    fun buyukYaziOgreniyor() {
        kur(hal(OrnekSenaryo.OGRENIYOR))
        // Büyük yazıda gravür yazının üstündedir: başlık da görünsün diye yazı ekranın ortasının altına.
        yaziyaKaydir(bugun, KulisMetin.SUFLOR_EZBERLIYOR, oran = 0.56f)
        kare("buyuk_yazi_ogreniyor")
    }

    @Test fun yukleniyor() { kur(KulisHali.Yukleniyor, sonra = 400); kare("yukleniyor") }

    @Test fun hataIzin() { kur(KulisHali.Hata(HataTuru.IZIN)); kare("hata_izin") }

    @Config(qualifiers = "+night")
    @Test fun hataOkumaKoyu() { kur(KulisHali.Hata(HataTuru.OKUMA), koyu = true); kare("hata_okuma_koyu") }

    /** Girişin 560. ms'si: başlık belirmiş, hikâyenin ilk satırları açılıyor (mürekkep mavi). */
    @Test
    fun girisOrtasi() {
        kur(hal(OrnekSenaryo.DOLU), giris = true, sonra = 560)
        kare("giris_ortasi")
    }

    /** Hareketi azalt: ilk karede her şey son hâlinde (giriş istense de). */
    @Test
    fun azalt() {
        kur(hal(OrnekSenaryo.DOLU), hareket = SahneHareket.Azaltilmis, giris = true, sonra = 0)
        kare("azalt")
    }

    // ---- gün halkası yerinde (§5.4) --------------------------------------------------------------------------

    @Test fun halkaDolu() { kur(hal(OrnekSenaryo.DOLU)); halkayaKaydir(bugun); kare("halka_dolu") }

    @Config(qualifiers = "+night")
    @Test fun halkaDoluKoyu() { kur(hal(OrnekSenaryo.DOLU), koyu = true); halkayaKaydir(bugun); kare("halka_dolu_koyu") }

    /** Geçmiş gün: tutamak son veri noktasında, "şimdi" ucu yok. */
    @Test
    fun halkaGecmisGun() {
        val d = bugun.minusDays(2)
        kur(hal(OrnekSenaryo.DOLU), gun = d)
        halkayaKaydir(d)
        kare("halka_gecmis_gun")
    }

    /** İzin yok: ekran izi boş oluk, not halkanın alt yarısında (tek not). */
    @Test fun halkaIzinYok() { kur(hal(OrnekSenaryo.IZIN_YOK)); halkayaKaydir(bugun); kare("halka_izin_yok") }

    @Test fun halkaBosGun() { kur(hal(OrnekSenaryo.BOS_GUN)); halkayaKaydir(bugun); kare("halka_bos_gun") }

    @Config(fontScale = 1.5f)
    @Test fun halkaBuyukYazi() { kur(hal(OrnekSenaryo.DOLU)); halkayaKaydir(bugun); kare("halka_buyuk_yazi") }

    /** Hareketi azalt: giriş istense de halka ilk karede tam. */
    @Test
    fun halkaAzalt() {
        kur(hal(OrnekSenaryo.DOLU), hareket = SahneHareket.Azaltilmis, giris = true, sonra = 0)
        halkayaKaydir(bugun, ms = 300)
        kare("halka_azalt")
    }

    // ---- bütün sayfa (bölümlerin birlikte duruşu: aralıklar, ritim, başlıklar) ---------------------------------
    // Uzun bir ekranda tek kare (mdpi: 1 dp = 1 px); gerçek bölümler, henüz yazılmamışların yerinde yer tutucu.

    @Config(qualifiers = TAM_SAYFA)
    @Test fun tamSayfaDolu() { kur(hal(OrnekSenaryo.DOLU), sonra = 3_000); kare("tam_sayfa_dolu") }

    @Config(qualifiers = TAM_SAYFA_KOYU)
    @Test fun tamSayfaDoluKoyu() { kur(hal(OrnekSenaryo.DOLU), koyu = true, sonra = 3_000); kare("tam_sayfa_dolu_koyu") }

    @Config(qualifiers = TAM_SAYFA)
    @Test fun tamSayfaIzinYok() { kur(hal(OrnekSenaryo.IZIN_YOK), sonra = 3_000); kare("tam_sayfa_izin_yok") }

    @Config(qualifiers = TAM_SAYFA)
    @Test fun tamSayfaYeniKurulum() { kur(hal(OrnekSenaryo.YENI), sonra = 3_000); kare("tam_sayfa_yeni_kurulum") }

    /**
     * Kadrodan seçim (§5.7): halka ekranda değilken üstte pusula (mini halkada yalnız seçilenin dilimleri); pusulaya
     * dokununca sayfa halkaya kayar, halkada yalnız o uygulama tam renkte ve okuma onun özeti.
     */
    @Test
    fun kadroPusulasi() {
        val h = hal(OrnekSenaryo.DOLU)
        kur(h)
        val paket = dev.eren.ajanda.ekran.sahne.kulis.kadro.KadroHesap.diz((h as KulisHali.Hazir).sayfalar.bugun.kadro).first().paket
        val satir = kural.onNode(hasTestTag(dev.eren.ajanda.ekran.sahne.kulis.kadro.kadroSatiriEtiketi(paket)) and hasAnyAncestor(hasTestTag(kagitEtiketi(bugun))))
        val ekran = kural.onRoot().fetchSemanticsNode().size.height
        val fark = satir.fetchSemanticsNode().positionInRoot.y - ekran * 0.6f
        kural.onNodeWithTag(kagitEtiketi(bugun)).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, fark) }
        ilerle(1_200)
        satir.performClick()
        ilerle(1_200)
        kare("kadro_pusulasi")
        kural.onNodeWithTag(KADRO_PUSULASI).performClick()
        ilerle(2_000)
        kare("kadro_vurgulu_halka")
    }

    /** Malzeme takımı: kâğıt kart, yırtık kenar, koçan kenarı, damga, izin notu, öğreniyor kartı. */
    @Test
    fun malzeme() {
        kural.mainClock.autoAdvance = false
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Tam) { MalzemeTakimi() }
        }
        ilerle(500)
        kare("malzeme")
    }

    @Config(qualifiers = "+night")
    @Test
    fun malzemeKoyu() {
        kural.mainClock.autoAdvance = false
        kural.setContent {
            SahneTema(koyu = true, hareket = SahneHareket.Tam) { MalzemeTakimi() }
        }
        ilerle(500)
        kare("malzeme_koyu")
    }
}

/** Bütün sayfanın sığdığı uzun ekran (mdpi: görüntü küçük kalsın). */
private const val TAM_SAYFA = "w360dp-h4400dp-port-mdpi"
private const val TAM_SAYFA_KOYU = "w360dp-h4400dp-port-night-mdpi"

@androidx.compose.runtime.Composable
private fun MalzemeTakimi() {
    val r = Sahne.kulisRenk
    Column(Modifier.fillMaxSize().kagitDokusu().padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.size(154.dp, 104.dp)) {
                KocanKenari(Modifier.width(14.dp).fillMaxHeight())
                KagitKart(Modifier.fillMaxSize()) {
                    Column(Modifier.padding(12.dp).align(Alignment.BottomStart)) {
                        Metin("6.480", stil = Sahne.kulisYazi.kocanSayi, renk = r.murekkep)
                        Metin("adım", stil = Sahne.kulisYazi.kocanAd, renk = r.kursun)
                    }
                }
            }
            Damga("rekor", deger = "14.210", alt = "en çok adım")
        }
        Box(Modifier.fillMaxWidth().height(90.dp).background(r.murekkep)) {
            YirtikKenar(Modifier.fillMaxWidth().height(48.dp).align(Alignment.BottomCenter))
        }
        IzinNotu(onIzinVer = {})
        OgreniyorKarti(Ogrenme(eldekiGun = 7, gerekenGun = 14))
    }
}

/** Henüz yazılmamış bölümlerin yer tutucuları: iskeletteki yerleri ve aralıkları görünsün (yalnız testte). */
private fun yerTutucu(ad: String, yukseklik: Int): KulisYuvasi = {
    KulisBolumu(ad) {
        Box(Modifier.fillMaxWidth().height(yukseklik.dp)) {
            Metin("yuva", stil = Sahne.kulisYazi.kucuk, renk = Sahne.kulisRenk.kursun)
        }
    }
}

/**
 * Uygulamanın yuvaları ([varsayilanKulisYuvalari]: gerçek halka ve eklenmiş bölümler); henüz yazılmamış bölümlerin
 * yerinde yer tutucu. Bir bölüm eklenince kendiliğinden görüntüye girer (referanslar yeniden kaydedilir).
 */
private val YER_TUTUCULAR = varsayilanKulisYuvalari().let { v ->
    v.copy(
        kocanlar = v.kocanlar ?: yerTutucu("Koçanlar", 218),
        planVeGercek = v.planVeGercek ?: yerTutucu(KulisMetin.PLAN_VE_GERCEK, 160),
        kadro = v.kadro ?: yerTutucu(KulisMetin.KADRO, 200),
        suflorunNotlari = v.suflorunNotlari ?: yerTutucu(KulisMetin.SUFLORUN_NOTLARI, 160),
        rekorlar = v.rekorlar ?: yerTutucu(KulisMetin.REKORLAR_VE_SERILER, 112),
        afisKarti = v.afisKarti ?: yerTutucu(KulisMetin.HAFTANIN_AFISI, 168),
        kaynaklar = v.kaynaklar ?: yerTutucu(KulisMetin.KULISIN_KAYNAKLARI, 300),
    )
}
