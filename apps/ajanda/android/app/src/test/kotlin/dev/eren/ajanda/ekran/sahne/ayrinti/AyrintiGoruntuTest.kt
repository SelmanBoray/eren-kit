package dev.eren.ajanda.ekran.sahne.ayrinti

import android.app.Application
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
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
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Ayrıntı ekranının cihazsız ekran görüntüleri. Yedi kayıt (fotoğraflı, fotoğrafsız, bağlantılı ve bölgeli, taslak,
 * tamamlanmış, ertelenen işaretli ve "at" düğmesi açık, uzun metin) × açık, koyu, büyük yazı (2.0) ve 320 dp
 * (320 × 568, yazı 1.3); açık hâlin sayfa sonu (`_asagi`); kapak fotoğraflı (seçici açık) ve sekmeli (yoğun) kayıt.
 * Sahte çekirdek, sabit an: 12 Mart 2026 14:20. Ekler bu cihazda yok ("bu cihazda değil" görünür).
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.ayrinti.AyrintiGoruntuTest"
 */
@RunWith(RobolectricTestRunner::class)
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

    private fun ciz(k: Kayit, ad: String, asagi: Boolean = false) {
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
        kural.onRoot().captureRoboImage("src/test/screenshots/sahne/ayrinti_$ad.png")
        if (asagi) {
            val liste = kural.onNode(hasTestTag(AYRINTI_LISTESI))
            val son = liste.fetchSemanticsNode().config[SemanticsProperties.CollectionInfo].rowCount - 1
            liste.performScrollToIndex(son)
            kural.waitForIdle()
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

    // 320 dp (yazı 1.3)
    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun fotografliDar() = ciz(Kayit.FOTOGRAFLI, "fotografli_320")
    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun fotografsizDar() = ciz(Kayit.FOTOGRAFSIZ, "fotografsiz_320")
    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun baglantiliBolgeliDar() = ciz(Kayit.BAGLANTILI_BOLGELI, "baglantili_bolgeli_320", asagi = true)
    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun taslakDar() = ciz(Kayit.TASLAK, "taslak_320")
    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun tamamlanmisDar() = ciz(Kayit.TAMAMLANMIS, "tamamlanmis_320")
    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun ertelenenDar() = ciz(Kayit.ERTELENEN, "ertelenen_320", asagi = true)
    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun uzunMetinDar() = ciz(Kayit.UZUN_METIN, "uzun_metin_320")

    companion object {
        const val KUCUK = "w320dp-h568dp-port-xhdpi"
    }
}
