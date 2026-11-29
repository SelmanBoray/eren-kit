package dev.eren.ajanda.ekran.sahne.form

import android.app.Application
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureRoboImage
import dev.eren.ajanda.cekirdek.Hatirlatma
import dev.eren.ajanda.cekirdek.KayitTuru
import dev.eren.ajanda.ekran.an
import dev.eren.ajanda.ekran.kayit
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.bugun.GUN
import dev.eren.ajanda.ekran.sahne.ekranlar.FormEkrani
import dev.eren.ajanda.ekran.sahne.ekranlar.GeciciEkGorseli
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.ekran.sahne.veri.FormBaglantisi
import dev.eren.ajanda.ekran.sahne.veri.FormEki
import dev.eren.ajanda.ekran.sahne.veri.FormHali
import dev.eren.ajanda.ekran.sahne.veri.FormIstegi
import dev.eren.ajanda.ekran.sahne.veri.TekrarSecimi
import dev.eren.ajanda.ekran.sahne.veri.ZamanTuru
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalTime

/**
 * Yeni kayıt ve düzenleme formunun cihazsız ekran görüntüleri: boş, başlık yazılmış (çizim gelmiş), saatli, aralıklı,
 * tekrarlı, hata, düzenleme, ileri günle açılmış (mezura önerilen saatle açık), v3 bayrağı açık (fotoğraflı, bağlantılı)
 * × açık, koyu, büyük yazı (2.0) ve 320 dp (yazı 1.3).
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.form.FormGoruntuTest"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class FormGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val dilim = "Europe/Istanbul"
    private fun bos() = FormHali.yeni(GUN, GUN, dilim, listOf(Hatirlatma.Once(60)), true)

    private enum class Sahne { BOS, BASLIK, SAATLI, ARALIK, TEKRAR, HATA, DUZENLEME, ILERI_GUN, V3_FOTO, V3_BAGLANTI }

    private fun ciz(s: Sahne, ek: String) {
        val c = FormCekirdegi()
        c.sahte.kayitlar["k1"] = kayit("k1", "Diş kontrolü", an(GUN.plusDays(1).toString(), "17:00", sure = 45), tur = KayitTuru.RANDEVU, aciklama = "Kartı unutma")
            .copy(hatirlatmalar = listOf(Hatirlatma.Once(60), Hatirlatma.Once(1440)), revizyon = 3)
        val depo = sahteFormDeposu(c)
        val ilk: FormHali? = when (s) {
            Sahne.BOS, Sahne.HATA -> bos()
            Sahne.BASLIK -> bos().baslikVer("Arabayı yıkat").oneriyiGuncelle()
            Sahne.SAATLI -> bos().baslikVer("Kahve, Elif ile").oneriyiGuncelle().zamanTuruVer(ZamanTuru.SAATLI, GUN, LocalTime.of(15, 30))
            Sahne.ARALIK -> bos().baslikVer("Spor salonu").oneriyiGuncelle().zamanTuruVer(ZamanTuru.SAATLI, GUN, LocalTime.of(18, 0))
                .tarihVer(GUN.plusDays(2), GUN).bitisVer(LocalTime.of(19, 30))
            Sahne.TEKRAR -> bos().baslikVer("Çiçekleri sula").oneriyiGuncelle().tekrarVer(TekrarSecimi.HAFTA_ICI)
            Sahne.DUZENLEME -> null
            // Yarınla açılan yeni kayıt (Takvim'den): saatli, önerilen saat ve notu, düğmede saat.
            Sahne.ILERI_GUN -> FormHali.yeni(GUN.plusDays(1), GUN, dilim, listOf(Hatirlatma.Once(60)), true).baslikVer("Dişçi").oneriyiGuncelle()
            Sahne.V3_FOTO, Sahne.V3_BAGLANTI -> bos().baslikVer("Kamp hazırlığı").oneriyiGuncelle().v3Degistir {
                it.copy(bolge = "Belgrad Ormanı")
                    .ekEkle(FormEki("e_dag", bayt = 1, ozet = "a".repeat(64), olusturmaMs = 1))
                    .ekEkle(FormEki("e_gol", bayt = 1, ozet = "b".repeat(64), olusturmaMs = 2))
                    .ekEkle(FormEki("e_cadir", bayt = 1, ozet = "c".repeat(64), olusturmaMs = 3))
                    .kapakYap("e_dag")
                    .baglantiEkle(FormBaglantisi("https://www.ormanizin.gov.tr/kamp", "Kamp izni"))
                    .baglantiEkle(FormBaglantisi("https://hava.example/belgrad"))
            }
        }
        val istek = when (s) {
            Sahne.DUZENLEME -> FormIstegi(kayitId = "k1")
            Sahne.ILERI_GUN -> FormIstegi(tarih = GUN.plusDays(1))
            else -> FormIstegi()
        }
        kural.setContent {
            SahneTema(hareket = SahneHareket.Tam) {
                FormEkrani(
                    istek, depo, GUN, onKapat = {},
                    v3Acik = s == Sahne.V3_FOTO || s == Sahne.V3_BAGLANTI,
                    ekGorseli = { id, a, m -> GeciciEkGorseli(id, a, m) },
                    fotografSecici = { _, _ -> {} },
                    simdi = { LocalTime.of(14, 20) },
                    cihazDilimi = dilim,
                    ilkHali = ilk,
                )
            }
        }
        kural.waitForIdle()
        when (s) {
            Sahne.HATA -> kural.onNodeWithText("Ekle").performClick()
            Sahne.TEKRAR -> kural.onNodeWithContentDescription("Tekrar: Hafta içi").performScrollTo().performClick()
            Sahne.V3_FOTO -> kural.onNodeWithContentDescription("Fotoğraflar: 3 fotoğraf").performScrollTo().performClick()
            Sahne.V3_BAGLANTI -> kural.onNodeWithContentDescription("Bağlantılar: 2 bağlantı").performScrollTo().performClick()
            else -> Unit
        }
        kural.waitForIdle()
        // Açılan panel görünür yere: ekran görüntüsü panelin kendisini göstersin.
        when (s) {
            Sahne.TEKRAR -> kural.onNode(hasContentDescription("Tekrar: Her yıl")).performScrollTo()
            Sahne.V3_FOTO -> kural.onNodeWithText("kapak için fotoğrafa dokun", substring = true).performScrollTo()
            Sahne.V3_BAGLANTI -> kural.onNode(hasSetTextAction().and(hasContentDescription("Bağlantı başlığı"))).performScrollTo()
            Sahne.ARALIK -> kural.onNodeWithText("Bitişi kaldır").performScrollTo()
            Sahne.ILERI_GUN -> kural.onNodeWithText("Bitiş ekle").performScrollTo()
            else -> Unit
        }
        kural.waitForIdle()
        kural.onRoot().captureRoboImage("src/test/screenshots/sahne/form_${s.name.lowercase()}_$ek.png")
    }

    // Her yapılandırmada bir sınıf yöntemi, sahneler sırayla (Robolectric yapılandırması yöntem başına).
    @Test fun bosAcik() = ciz(Sahne.BOS, "acik")
    @Test fun baslikAcik() = ciz(Sahne.BASLIK, "acik")
    @Test fun saatliAcik() = ciz(Sahne.SAATLI, "acik")
    @Test fun aralikAcik() = ciz(Sahne.ARALIK, "acik")
    @Test fun tekrarAcik() = ciz(Sahne.TEKRAR, "acik")
    @Test fun hataAcik() = ciz(Sahne.HATA, "acik")
    @Test fun duzenlemeAcik() = ciz(Sahne.DUZENLEME, "acik")
    @Test fun ileriGunAcik() = ciz(Sahne.ILERI_GUN, "acik")
    @Test fun v3FotoAcik() = ciz(Sahne.V3_FOTO, "acik")
    @Test fun v3BaglantiAcik() = ciz(Sahne.V3_BAGLANTI, "acik")

    @Config(qualifiers = "+night") @Test fun bosKoyu() = ciz(Sahne.BOS, "koyu")
    @Config(qualifiers = "+night") @Test fun baslikKoyu() = ciz(Sahne.BASLIK, "koyu")
    @Config(qualifiers = "+night") @Test fun saatliKoyu() = ciz(Sahne.SAATLI, "koyu")
    @Config(qualifiers = "+night") @Test fun aralikKoyu() = ciz(Sahne.ARALIK, "koyu")
    @Config(qualifiers = "+night") @Test fun tekrarKoyu() = ciz(Sahne.TEKRAR, "koyu")
    @Config(qualifiers = "+night") @Test fun hataKoyu() = ciz(Sahne.HATA, "koyu")
    @Config(qualifiers = "+night") @Test fun duzenlemeKoyu() = ciz(Sahne.DUZENLEME, "koyu")
    @Config(qualifiers = "+night") @Test fun ileriGunKoyu() = ciz(Sahne.ILERI_GUN, "koyu")
    @Config(qualifiers = "+night") @Test fun v3FotoKoyu() = ciz(Sahne.V3_FOTO, "koyu")
    @Config(qualifiers = "+night") @Test fun v3BaglantiKoyu() = ciz(Sahne.V3_BAGLANTI, "koyu")

    @Config(fontScale = 2f) @Test fun bosBuyukYazi() = ciz(Sahne.BOS, "buyuk_yazi")
    @Config(fontScale = 2f) @Test fun baslikBuyukYazi() = ciz(Sahne.BASLIK, "buyuk_yazi")
    @Config(fontScale = 2f) @Test fun saatliBuyukYazi() = ciz(Sahne.SAATLI, "buyuk_yazi")
    @Config(fontScale = 2f) @Test fun aralikBuyukYazi() = ciz(Sahne.ARALIK, "buyuk_yazi")
    @Config(fontScale = 2f) @Test fun tekrarBuyukYazi() = ciz(Sahne.TEKRAR, "buyuk_yazi")
    @Config(fontScale = 2f) @Test fun hataBuyukYazi() = ciz(Sahne.HATA, "buyuk_yazi")
    @Config(fontScale = 2f) @Test fun duzenlemeBuyukYazi() = ciz(Sahne.DUZENLEME, "buyuk_yazi")
    @Config(fontScale = 2f) @Test fun ileriGunBuyukYazi() = ciz(Sahne.ILERI_GUN, "buyuk_yazi")
    @Config(fontScale = 2f) @Test fun v3FotoBuyukYazi() = ciz(Sahne.V3_FOTO, "buyuk_yazi")
    @Config(fontScale = 2f) @Test fun v3BaglantiBuyukYazi() = ciz(Sahne.V3_BAGLANTI, "buyuk_yazi")

    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun bosKucuk() = ciz(Sahne.BOS, "320dp")
    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun baslikKucuk() = ciz(Sahne.BASLIK, "320dp")
    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun saatliKucuk() = ciz(Sahne.SAATLI, "320dp")
    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun aralikKucuk() = ciz(Sahne.ARALIK, "320dp")
    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun tekrarKucuk() = ciz(Sahne.TEKRAR, "320dp")
    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun hataKucuk() = ciz(Sahne.HATA, "320dp")
    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun duzenlemeKucuk() = ciz(Sahne.DUZENLEME, "320dp")
    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun ileriGunKucuk() = ciz(Sahne.ILERI_GUN, "320dp")
    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun v3FotoKucuk() = ciz(Sahne.V3_FOTO, "320dp")
    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun v3BaglantiKucuk() = ciz(Sahne.V3_BAGLANTI, "320dp")

    companion object {
        const val KUCUK = "w320dp-h568dp-port-xhdpi"
    }
}
