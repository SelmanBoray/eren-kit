package dev.eren.ajanda.ekran.sahne.ayrinti

import android.graphics.Bitmap
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.SemanticsMatcher
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import dev.eren.ajanda.ek.DosyaEkDeposu
import dev.eren.ajanda.ek.EkDeposu
import dev.eren.ajanda.ek.EkGorselDurumAnahtari
import dev.eren.ajanda.ek.EkGorselCozucu
import dev.eren.ajanda.ek.EkGorselOnbellegi
import java.io.ByteArrayOutputStream
import android.app.Application
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.IntSize
import com.github.takahirom.roborazzi.captureRoboImage
import dev.eren.ajanda.cekirdek.AjandaBaglanti
import dev.eren.ajanda.cekirdek.AjandaEki
import dev.eren.ajanda.cekirdek.AjandaVaris
import dev.eren.ajanda.cekirdek.AjandaVarisPenceresi
import dev.eren.ajanda.cekirdek.GunBolumu
import dev.eren.ajanda.cekirdek.Hatirlatma
import dev.eren.ajanda.cekirdek.IslemTuru
import dev.eren.ajanda.cekirdek.KayitDurumu
import dev.eren.ajanda.cekirdek.KayitGovdesi
import dev.eren.ajanda.cekirdek.KayitTuru
import dev.eren.ajanda.cekirdek.KaynakYolu
import dev.eren.ajanda.cekirdek.KuyrukRetNedeni
import dev.eren.ajanda.cekirdek.RetGirdisi
import dev.eren.ajanda.cekirdek.TurKokeni
import dev.eren.ajanda.cekirdek.V3Alanlari
import dev.eren.ajanda.ekran.an
import dev.eren.ajanda.ekran.gun
import dev.eren.ajanda.ekran.kayit
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.bugun.GUN
import dev.eren.ajanda.ekran.sahne.bugun.SIMDI
import dev.eren.ajanda.ekran.sahne.bugun.gunSonra
import dev.eren.ajanda.ekran.sahne.ekranlar.AYRINTI_LISTESI
import dev.eren.ajanda.ekran.sahne.ekranlar.AyrintiBayraklari
import dev.eren.ajanda.ekran.sahne.ekranlar.AyrintiEkrani
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Ayrıntı ekranının cihazsız ekran görüntüleri. Yedi kayıt (fotoğraflı, fotoğrafsız, bağlantılı ve bölgeli, taslak,
 * tamamlanmış, ertelenen işaretli ve "at" düğmesi açık, uzun metin) × açık, koyu, büyük yazı (2.0) ve 320 dp
 * (320 × 568, yazı 1.3); açık hâlin sayfa sonu (`_asagi`); kapak fotoğraflı (seçici açık) ve sekmeli (yoğun) kayıt.
 * Sahte çekirdek, sabit an: 12 Mart 2026 14:20. Görseller gerçek ek görseliyle (fotoğraf hattı) çizilir: ekler bu
 * cihazda yok ("bu cihazda değil" görünür); yalnız kapak fotoğraflı kayıtta dosyalar ek deposuna konur (kapak
 * fotoğrafı ve şerit gerçek görsellerle). Görüntü, görseller arka planda çözülüp oturunca alınır.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.ayrinti.AyrintiGoruntuTest"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class AyrintiGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    enum class Kayit { FOTOGRAFLI, FOTOGRAFSIZ, BAGLANTILI_BOLGELI, TASLAK, TAMAMLANMIS, ERTELENEN, UZUN_METIN, KAPAK_FOTOGRAFLI, YOGUN }

    private val eklenme = SIMDI.toInstant().toEpochMilli() - 2 * 3_600_000

    private fun ek(id: String, kapak: Boolean = false) = AjandaEki(id, "image/jpeg", 1000, 1600, 1200, "o_$id", kapak, eklenme)

    private fun AyrintiCekirdegi.kur(k: Kayit): String {
        val bugun = GUN.toString()
        return when (k) {
            Kayit.FOTOGRAFLI, Kayit.KAPAK_FOTOGRAFLI -> {
                ekle(
                    kayit("araba", "Arabayı yıkat", an(bugun, "16:00", sure = 60), aciklama = "Kışlık lastikleri de kontrol ettir. Bagajdaki kutuları önce boşalt.", olusturma = eklenme).copy(
                        hatirlatmalar = listOf(Hatirlatma.Once(30)),
                        v3 = V3Alanlari(simge = "araba", ekler = listOf(ek("e1"), ek("e2", kapak = k == Kayit.KAPAK_FOTOGRAFLI), ek("e3"))),
                    ),
                )
                "araba"
            }
            Kayit.FOTOGRAFSIZ -> {
                ekle(
                    kayit("kahve", "Kahve molası", an(bugun, "15:30", sure = 30), aciklama = "Köşedeki yeni yerde; yanına kitabı al.", olusturma = eklenme).copy(
                        hatirlatmalar = listOf(Hatirlatma.Once(10)),
                        v3 = V3Alanlari(simge = "kahve"),
                    ),
                )
                "kahve"
            }
            Kayit.BAGLANTILI_BOLGELI -> {
                ekle(
                    kayit(
                        "vardiya", "İş yerinde vardiya", an(bugun, "13:00", sure = 480), tur = KayitTuru.RANDEVU,
                        aciklama = "Girişte çizelgeyi imzalamadan soyunma odasına geçme; geçen hafta unutuldu.", olusturma = eklenme,
                    ).copy(
                        hatirlatmalar = listOf(Hatirlatma.Once(60)),
                        v3 = V3Alanlari(
                            simge = "is",
                            bolge = "İş yeri",
                            varis = AjandaVaris(AjandaVarisPenceresi("12:00", "14:00"), cikista = true),
                            baglantilar = listOf(
                                AjandaBaglanti("https://maps.google.com/?q=personel+girisi", "Personel girişi"),
                                AjandaBaglanti("https://ornek.com/vardiya-cizelgesi.pdf", "Vardiya çizelgesi"),
                                AjandaBaglanti("https://intranet.ornek.com/duyurular", "Duyurular"),
                            ),
                        ),
                    ),
                )
                "vardiya"
            }
            Kayit.TASLAK -> {
                ekle(
                    kayit(
                        "eczane", "Eczaneden ilaç al", gun(bugun, bolum = GunBolumu.OGLEDEN_SONRA), taslak = true,
                        yol = KaynakYolu.SOHBET_ARACI, kokeni = TurKokeni.SENTETIK,
                        alinti = "akşam eczaneye uğrayıp tansiyon ilacını almayı unutma", olusturma = eklenme,
                    ).copy(v3 = V3Alanlari(simge = "ilac")),
                )
                "eczane"
            }
            Kayit.TAMAMLANMIS -> {
                ekle(
                    kayit(
                        "dis", "Diş kontrolü", an(bugun, "10:00", sure = 30), tur = KayitTuru.RANDEVU, durum = KayitDurumu.TAMAM,
                        aciklama = "Dolgu kontrolü; altı ay sonra yeniden.", olusturma = eklenme,
                    ).copy(hatirlatmalar = listOf(Hatirlatma.Once(60))),
                )
                "dis"
            }
            Kayit.ERTELENEN -> {
                ekle(
                    kayit("kargo", "Kargo teslimi", gun(bugun, bolum = GunBolumu.OGLEDEN_SONRA), olusturma = eklenme)
                        .copy(v3 = V3Alanlari(simge = "kargo", ekler = listOf(ek("e1")))),
                )
                sahte.ertelenenler += "kargo"
                sahte.ret += RetGirdisi(
                    "i1", "kargo", IslemTuru.GUNCELLE, KuyrukRetNedeni.SAAT_DILIMI_BILINMIYOR,
                    KayitGovdesi(KayitTuru.GOREV, "Kargo teslimi", null, null, emptyList(), null), eklenme + 3_600_000,
                )
                "kargo"
            }
            Kayit.UZUN_METIN -> {
                ekle(
                    kayit(
                        "pasta", "Annemin doğum günü için pasta, mum ve hediye paketini akşamdan hazırla",
                        gun(gunSonra(1), bolum = GunBolumu.AKSAM), olusturma = eklenme,
                        aciklama = "Pastayı köşedeki fırından al; çikolatalı olsun ama fındıksız, geçen sefer fındıklı geldi ve kimse " +
                            "yemedi. Mumları unutma: altmış yazan rakam mumu çekmecede, yoksa kırtasiyeden al.\n\n" +
                            "Hediye paketini akşamdan hazırla; kurdele mavi olsun. Kartı kardeşlerim de imzalasın, sabah erkenden " +
                            "uğrayacaklarını söylediler. Masayı salona kur, sandalyeleri balkondan getir.",
                    ).copy(
                        hatirlatmalar = listOf(Hatirlatma.Once(1440), Hatirlatma.Once(60), Hatirlatma.Mutlak(gunSonra(1), "09:00", "Europe/Istanbul")),
                        v3 = V3Alanlari(
                            simge = "dogum_gunu",
                            baglantilar = listOf(AjandaBaglanti("https://ornek.com/tarif", "Çikolatalı, fındıksız doğum günü pastası tarifi ve süsleme önerileri")),
                        ),
                    ),
                )
                "pasta"
            }
            Kayit.YOGUN -> {
                ekle(
                    kayit(
                        "tasinma", "Taşınma günü", gun(gunSonra(2)), olusturma = eklenme,
                        aciklama = "Koliler, anahtar teslimi, sayaçlar. ".repeat(30),
                    ).copy(
                        hatirlatmalar = listOf(Hatirlatma.Once(1440), Hatirlatma.Once(120), Hatirlatma.Once(30)),
                        v3 = V3Alanlari(
                            simge = "ev",
                            ekler = listOf(ek("e1"), ek("e2"), ek("e3"), ek("e4")),
                            baglantilar = listOf(
                                AjandaBaglanti("https://maps.google.com/?q=yeni+ev", "Yeni ev"),
                                AjandaBaglanti("https://ornek.com/sozlesme.pdf", "Kira sözleşmesi"),
                                AjandaBaglanti("https://nakliye.ornek.com", "Nakliye firması"),
                                AjandaBaglanti("https://ornek.com/sayac.pdf", "Sayaç devri"),
                                AjandaBaglanti("https://internet.ornek.com/nakil", "İnternet nakli"),
                                AjandaBaglanti("https://ornek.com/liste", "Koli listesi"),
                            ),
                        ),
                    ),
                )
                "tasinma"
            }
        }
    }

    /** Ek görselleri arka planda (IO) çözülür: yüklenen kalmayınca (ve kapak fotoğrafı istenmişse o gelince) çizilir. */
    private fun gorselleriBekle(kapak: Boolean) {
        kural.waitUntil(10_000) {
            val yukleniyor = kural.onAllNodes(SemanticsMatcher.expectValue(EkGorselDurumAnahtari, "yukleniyor"), useUnmergedTree = true)
                .fetchSemanticsNodes().size
            val kapakHazir = !kapak || kural.onAllNodes(
                SemanticsMatcher.expectValue(EkGorselDurumAnahtari, "hazir").and(hasContentDescription("Kapak fotoğrafı")),
                useUnmergedTree = true,
            ).fetchSemanticsNodes().isNotEmpty()
            yukleniyor == 0 && kapakHazir
        }
        kural.waitForIdle()
    }

    /** Kişisel olmayan, elle çizilmiş "fotoğraflar" (gökyüzü, güneş, tepe; renkleri [no]'ya göre) ek deposuna konur. */
    private fun fotograflariKoy(vararg idler: String) {
        val depo = EkDeposu.al(kural.activity)
        idler.forEachIndexed { no, id ->
            val w = 1600
            val h = 1200
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val gok = listOf(0xFF7FB7E6.toInt(), 0xFFE9A46B.toInt(), 0xFF9FD3C7.toInt())[no % 3]
            p.shader = LinearGradient(0f, 0f, 0f, h * 0.7f, gok, 0xFFF6D7A7.toInt(), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
            p.shader = null
            p.color = 0xFFFFC83D.toInt()
            c.drawCircle(w * (0.3f + 0.2f * no), h * 0.36f, h * 0.11f, p)
            p.color = 0xFF2F6B4F.toInt()
            c.drawPath(Path().apply { moveTo(0f, h * 0.72f); quadTo(w * 0.30f, h * 0.48f, w * 0.62f, h * 0.74f); lineTo(w.toFloat(), h.toFloat()); lineTo(0f, h.toFloat()); close() }, p)
            val veri = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray()
            depo.yerlestir(id, veri, DosyaEkDeposu.sha256(veri))
        }
    }

    /**
     * Kapak fotoğrafı (e2) iki yerde, iki boyda çözülür: kapakta büyük, şeritteki ikinci karede küçük. Önbellek ek başına
     * tektir ve büyüğü tutar; şeritteki kare, kapağın çözmesi önce biterse onun büyük görselini, sonra biterse kendi
     * küçüğünü çizer (iki arka plan çözmesinin yarışı: sağ kenardaki karede birkaç piksellik kararsız fark). Görüntü
     * belirlenimci olsun diye ekler tam boylarıyla önceden önbelleğe konur: her kutu aynı görselden çizilir.
     */
    private fun onbellegeTamBoyKoy(depo: EkDeposu, vararg idler: String) {
        for (id in idler) {
            val dosya = depo.dosya(id)!!
            EkGorselOnbellegi.koy(id, EkGorselCozucu.coz(dosya.path, IntSize(1600, 1200), kirp = true)!!)
        }
    }

    private fun ciz(k: Kayit, ad: String, asagi: Boolean = false) {
        EkGorselOnbellegi.temizle()
        val ekler = EkDeposu.al(kural.activity)
        listOf("e1", "e2", "e3", "e4").forEach(ekler::sil)
        if (k == Kayit.KAPAK_FOTOGRAFLI) {
            fotograflariKoy("e1", "e2", "e3")
            onbellegeTamBoyKoy(ekler, "e1", "e2", "e3")
        }
        val c = AyrintiCekirdegi()
        val id = c.kur(k)
        val (depo, _) = ayrintiDeposu(c)
        val bayraklar = when (k) {
            Kayit.ERTELENEN -> AyrintiBayraklari(ertelenenAt = true)
            Kayit.KAPAK_FOTOGRAFLI -> AyrintiBayraklari(kapakDegistir = true)
            else -> AyrintiBayraklari()
        }
        kural.setContent {
            SahneTema(hareket = SahneHareket.Tam) {
                AyrintiEkrani(id, null, onKapat = {}, depo = depo, bayraklar = bayraklar, onRetDuzelt = {})
            }
        }
        kural.waitForIdle()
        gorselleriBekle(kapak = k == Kayit.KAPAK_FOTOGRAFLI)
        kural.onRoot().captureRoboImage("src/test/screenshots/sahne/ayrinti_$ad.png")
        if (asagi) {
            val liste = kural.onNode(hasTestTag(AYRINTI_LISTESI))
            val son = liste.fetchSemanticsNode().config[SemanticsProperties.CollectionInfo].rowCount - 1
            liste.performScrollToIndex(son)
            kural.waitForIdle()
            gorselleriBekle(kapak = false)
            kural.onRoot().captureRoboImage("src/test/screenshots/sahne/ayrinti_${ad}_asagi.png")
        }
    }

    // Açık (ve sayfa sonu)
    @Test fun fotografliAcik() = ciz(Kayit.FOTOGRAFLI, "fotografli_acik", asagi = true)
    @Test fun fotografsizAcik() = ciz(Kayit.FOTOGRAFSIZ, "fotografsiz_acik", asagi = true)
    @Test fun baglantiliBolgeliAcik() = ciz(Kayit.BAGLANTILI_BOLGELI, "baglantili_bolgeli_acik", asagi = true)
    @Test fun taslakAcik() = ciz(Kayit.TASLAK, "taslak_acik", asagi = true)
    @Test fun tamamlanmisAcik() = ciz(Kayit.TAMAMLANMIS, "tamamlanmis_acik", asagi = true)
    @Test fun ertelenenAcik() = ciz(Kayit.ERTELENEN, "ertelenen_acik", asagi = true)
    @Test fun uzunMetinAcik() = ciz(Kayit.UZUN_METIN, "uzun_metin_acik", asagi = true)
    @Test fun kapakFotografliAcik() = ciz(Kayit.KAPAK_FOTOGRAFLI, "kapak_fotografli_acik")
    @Test fun sekmeliAcik() = ciz(Kayit.YOGUN, "sekmeli_acik", asagi = true)

    // Koyu
    @Config(qualifiers = "+night") @Test fun fotografliKoyu() = ciz(Kayit.FOTOGRAFLI, "fotografli_koyu")
    @Config(qualifiers = "+night") @Test fun fotografsizKoyu() = ciz(Kayit.FOTOGRAFSIZ, "fotografsiz_koyu")
    @Config(qualifiers = "+night") @Test fun baglantiliBolgeliKoyu() = ciz(Kayit.BAGLANTILI_BOLGELI, "baglantili_bolgeli_koyu", asagi = true)
    @Config(qualifiers = "+night") @Test fun taslakKoyu() = ciz(Kayit.TASLAK, "taslak_koyu")
    @Config(qualifiers = "+night") @Test fun tamamlanmisKoyu() = ciz(Kayit.TAMAMLANMIS, "tamamlanmis_koyu")
    @Config(qualifiers = "+night") @Test fun ertelenenKoyu() = ciz(Kayit.ERTELENEN, "ertelenen_koyu", asagi = true)
    @Config(qualifiers = "+night") @Test fun uzunMetinKoyu() = ciz(Kayit.UZUN_METIN, "uzun_metin_koyu")
    @Config(qualifiers = "+night") @Test fun sekmeliKoyu() = ciz(Kayit.YOGUN, "sekmeli_koyu")

    // Büyük yazı (2.0)
    @Config(fontScale = 2f) @Test fun fotografliBuyukYazi() = ciz(Kayit.FOTOGRAFLI, "fotografli_buyuk_yazi", asagi = true)
    @Config(fontScale = 2f) @Test fun fotografsizBuyukYazi() = ciz(Kayit.FOTOGRAFSIZ, "fotografsiz_buyuk_yazi")
    @Config(fontScale = 2f) @Test fun baglantiliBolgeliBuyukYazi() = ciz(Kayit.BAGLANTILI_BOLGELI, "baglantili_bolgeli_buyuk_yazi", asagi = true)
    @Config(fontScale = 2f) @Test fun taslakBuyukYazi() = ciz(Kayit.TASLAK, "taslak_buyuk_yazi")
    @Config(fontScale = 2f) @Test fun tamamlanmisBuyukYazi() = ciz(Kayit.TAMAMLANMIS, "tamamlanmis_buyuk_yazi")
    @Config(fontScale = 2f) @Test fun ertelenenBuyukYazi() = ciz(Kayit.ERTELENEN, "ertelenen_buyuk_yazi", asagi = true)
    @Config(fontScale = 2f) @Test fun uzunMetinBuyukYazi() = ciz(Kayit.UZUN_METIN, "uzun_metin_buyuk_yazi")
    @Config(fontScale = 2f) @Test fun sekmeliBuyukYazi() = ciz(Kayit.YOGUN, "sekmeli_buyuk_yazi")

    // 320 dp (yazı 1.3)
    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun fotografliDar() = ciz(Kayit.FOTOGRAFLI, "fotografli_320")
    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun fotografsizDar() = ciz(Kayit.FOTOGRAFSIZ, "fotografsiz_320")
    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun baglantiliBolgeliDar() = ciz(Kayit.BAGLANTILI_BOLGELI, "baglantili_bolgeli_320", asagi = true)
    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun taslakDar() = ciz(Kayit.TASLAK, "taslak_320")
    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun tamamlanmisDar() = ciz(Kayit.TAMAMLANMIS, "tamamlanmis_320")
    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun ertelenenDar() = ciz(Kayit.ERTELENEN, "ertelenen_320", asagi = true)
    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun uzunMetinDar() = ciz(Kayit.UZUN_METIN, "uzun_metin_320")
    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun sekmeliDar() = ciz(Kayit.YOGUN, "sekmeli_320")

    companion object {
        const val KUCUK = "w320dp-h568dp-port-xhdpi"
    }
}
