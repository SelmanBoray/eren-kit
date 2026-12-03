package dev.eren.ajanda.ekran.sahne

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import dev.eren.ajanda.alarm.HatirlatmaSorunu
import dev.eren.ajanda.alarm.IzinKarari
import dev.eren.ajanda.ekran.DurumGostergesi
import dev.eren.ajanda.ekran.HatirlatmaUyarilari
import dev.eren.ajanda.ekran.RetListesi
import dev.eren.ajanda.ekran.sahne.bilesen.kagitDokusu
import dev.eren.ajanda.ekran.sahne.ekranlar.AyarlarYerTutucu
import dev.eren.ajanda.ekran.sahne.ekranlar.BugunDurumPenceresi
import dev.eren.ajanda.ekran.sahne.ekranlar.BugunEylemleri
import dev.eren.ajanda.ekran.sahne.ekranlar.IzinPenceresi
import dev.eren.ajanda.ekran.sahne.perde.Gunler
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.ekran.sahne.veri.DurumOzeti
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Kâğıda dönen katmanlar (DEFTER.md §6.14, §6.15): izin anının notu, durum penceresi (bağlantı, hatırlatmayı engelleyen
 * sorun, gönderilemeyenler) ve Ayarlar yer tutucusu; açık, koyu, büyük yazı (2.0) ve küçük ekran (320 × 568 dp, yazı
 * 1.3). Pencereler ekranın tamamıyla çekilir.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.KatmanGoruntuTest"
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class KatmanGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val izin = IzinKarari.AyaraYonlendir(
        HatirlatmaSorunu.BILDIRIM_IZNI_YOK,
        "Bildirim izni kapalı",
        "Bildirim iznini daha önce vermediniz; Android bunu bir daha sormuyor. Hatırlatmaların görünmesi için ayarlardan izin verin.",
        "Ayarı aç",
    )

    private val durum = DurumOzeti(
        DurumGostergesi.Gosterge(
            "Çevrimdışı · 2 bekliyor", "Eren servisine ulaşılamıyor; 2 değişiklik bu telefonda bekliyor.",
            DurumGostergesi.Ton.CEVRIMDISI, DurumGostergesi.Eylem.YOK,
        ),
        eslesmeVar = true,
        retler = listOf(
            RetListesi.RetSatiri("r1", "Kitap iadesi", "Ekleme", "Kayıt eksik: başlık çok uzun.", "dün 21:40", duzeltilebilir = true, aciklama = ""),
            RetListesi.RetSatiri("r2", "Ekip toplantısı", "Değişiklik", "Kayıt Eren servisinde silinmiş.", "bugün 09:12", duzeltilebilir = false, aciklama = ""),
        ),
        hatirlatma = listOf(
            HatirlatmaUyarilari.Uyari(
                HatirlatmaSorunu.BILDIRIM_IZNI_YOK, "Bildirim izni yok", "Hatırlatmalar görünmez.", "İzin ver",
                HatirlatmaUyarilari.Cozum.IZIN_ISTE, engel = true,
            ),
            HatirlatmaUyarilari.Uyari(
                HatirlatmaSorunu.PIL_OPTIMIZASYONU, "Pil iyileştirmesi açık", "Hatırlatmalar birkaç dakika gecikebilir.", "Ayarı aç",
                HatirlatmaUyarilari.Cozum.AYARI_AC, engel = false,
            ),
        ),
        hatirlatmaSeridi = null,
        hatirlatmaSeritMetni = null,
    )

    private fun izinAni(ad: String) {
        kural.setContent { SahneTema(hareket = SahneHareket.Azaltilmis) { IzinPenceresi(izin, onAyar = {}, onVazgec = {}) } }
        kural.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/sahne/katman_izin_$ad.png")
    }

    private fun durumPenceresi(ad: String) {
        val model = Gunler.DOLU.copy(durum = durum)
        kural.setContent {
            SahneTema(hareket = SahneHareket.Azaltilmis) {
                BugunDurumPenceresi(model, depo = null, eylemler = BugunEylemleri(), onKapat = {})
            }
        }
        kural.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/sahne/katman_durum_$ad.png")
    }

    private fun ayarlar(ad: String) {
        kural.setContent {
            SahneTema(hareket = SahneHareket.Azaltilmis) { Box(Modifier.fillMaxSize()) { AyarlarYerTutucu(onKapat = {}) } }
        }
        kural.waitForIdle()
        kural.onRoot().captureRoboImage("src/test/screenshots/sahne/katman_ayarlar_$ad.png")
    }

    @Test fun izinAcik() = izinAni("acik")
    @Test fun durumAcik() = durumPenceresi("acik")
    @Test fun ayarlarAcik() = ayarlar("acik")

    @Config(qualifiers = "+night") @Test fun izinKoyu() = izinAni("koyu")
    @Config(qualifiers = "+night") @Test fun durumKoyu() = durumPenceresi("koyu")
    @Config(qualifiers = "+night") @Test fun ayarlarKoyu() = ayarlar("koyu")

    @Config(fontScale = 2f) @Test fun izinBuyukYazi() = izinAni("buyuk_yazi")
    @Config(fontScale = 2f) @Test fun durumBuyukYazi() = durumPenceresi("buyuk_yazi")
    @Config(fontScale = 2f) @Test fun ayarlarBuyukYazi() = ayarlar("buyuk_yazi")

    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun izinKucukEkran() = izinAni("kucuk_ekran")
    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun durumKucukEkran() = durumPenceresi("kucuk_ekran")
    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun ayarlarKucukEkran() = ayarlar("kucuk_ekran")

    private companion object {
        const val KUCUK = "w320dp-h568dp-port-xhdpi"
    }
}
