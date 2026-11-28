package dev.eren.ajanda.ekran.sahne.isik

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.eren.ajanda.cekirdek.GunBolumu
import dev.eren.ajanda.ekran.an
import dev.eren.ajanda.ekran.gun
import dev.eren.ajanda.ekran.kayit
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.bilesen.Levha
import dev.eren.ajanda.ekran.sahne.bilesen.LevhaBoyu
import dev.eren.ajanda.ekran.sahne.bilesen.TamamlaDugmesi
import dev.eren.ajanda.ekran.sahne.bilesen.cizimYuvasiOnbellekli
import dev.eren.ajanda.ekran.sahne.bugun.BugunCekirdegi
import dev.eren.ajanda.ekran.sahne.bugun.GUN
import dev.eren.ajanda.ekran.sahne.bugun.sahteDepo
import dev.eren.ajanda.ekran.sahne.ekranlar.BugunEkrani
import dev.eren.ajanda.ekran.sahne.tema.LevhaRengi
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Işığın görüntüleri: günün altı anı (şafak, sabah, öğle, altın saat, alacakaranlık, gece) açık temada, üçü
 * koyu temada; mevsim farkı için Haziran'da 20:00; gerçek Bugün ekranının arkasında gök (iki an).
 *
 * "Vitrin", ışığın bağlandığı Bugün'ün önizlemesidir: başın altında [GunSeridi], levhalarda [isikGolgesi],
 * hepsi [IsikSahnesi] içinde. Levhalar ve yazılar Sahne'nin kendi bileşenleridir.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.isik.*"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class IsikGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val tr: ZoneId = ZoneId.of("Europe/Istanbul")
    private val mart = LocalDate.of(2026, 3, 12)

    private val noktalar = listOf(
        SeritNoktasi(LocalTime.of(9, 30), LevhaRengi.KUM),
        SeritNoktasi(LocalTime.of(14, 45), LevhaRengi.KOBALT),
        SeritNoktasi(LocalTime.of(15, 30), LevhaRengi.HARDAL),
        SeritNoktasi(LocalTime.of(17, 0), LevhaRengi.PEMBE),
    )

    private class Bas(val tarih: String, val cumle: String, val alt: String)

    private fun vitrin(saat: String, ad: String, bas: Bas, tarih: LocalDate = mart) {
        val isik = gunIsigi(ZonedDateTime.of(tarih, LocalTime.parse(saat), tr))
        kural.setContent {
            SahneTema(hareket = SahneHareket.Tam) {
                Box(Modifier.fillMaxSize().background(Sahne.renk.zemin)) {
                    IsikSahnesi(isik, Modifier.fillMaxSize()) { Vitrin(isik, bas) }
                }
            }
        }
        kural.waitForIdle()
        kural.onRoot().captureRoboImage("src/test/screenshots/sahne/isik/$ad.png")
    }

    @Composable
    private fun Vitrin(isik: Isik, bas: Bas) {
        // Kaydırılabilir sütun: yükseklik sınırsız, levhalar Bugün'deki gibi kendi oranında (büyük yazıda uzar).
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 20.dp)) {
            Column(Modifier.padding(start = 2.dp, end = 2.dp, top = 4.dp, bottom = 8.dp)) {
                Metin(bas.tarih, stil = Sahne.yazi.etiket, renk = Sahne.renk.soluk)
                Metin(bas.cumle, stil = Sahne.yazi.gunBasligi, modifier = Modifier.padding(top = 6.dp))
                Metin(bas.alt, stil = Sahne.yazi.govde, renk = Sahne.renk.soluk, modifier = Modifier.padding(top = 10.dp))
                GunSeridi(isik, Modifier.padding(top = 18.dp), noktalar = noktalar)
            }
            Levha(
                "Arabayı yıkat", "14:45", LevhaRengi.KOBALT, LevhaBoyu.BUYUK, onAc = {},
                cizim = cizimYuvasiOnbellekli("araba"),
                modifier = Modifier.padding(top = 10.dp).fillMaxWidth().isikGolgesi(LevhaRengi.KOBALT),
                kose = { Daire("Arabayı yıkat", LevhaRengi.KOBALT) },
            )
            // Bugün'ün mozaiği 1.5 ve üstü yazıda tek sütuna geçer; vitrin o ölçekte yan yana kare çizmez.
            if (LocalDensity.current.fontScale < 1.5f) Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Levha(
                    "Kargo teslimi", "Öğleden sonra", LevhaRengi.DOMATES, LevhaBoyu.KARE, onAc = {},
                    cizim = cizimYuvasiOnbellekli("kargo"),
                    modifier = Modifier.weight(1f).isikGolgesi(LevhaRengi.DOMATES),
                    kose = { Daire("Kargo teslimi", LevhaRengi.DOMATES, 42) },
                )
                Levha(
                    "Market alışverişi", "Akşam", LevhaRengi.HARDAL, LevhaBoyu.KARE, onAc = {},
                    cizim = cizimYuvasiOnbellekli("market"),
                    modifier = Modifier.weight(1f).isikGolgesi(LevhaRengi.HARDAL),
                    kose = { Daire("Market alışverişi", LevhaRengi.HARDAL, 42) },
                )
            }
        }
    }

    @Composable
    private fun Daire(baslik: String, renk: LevhaRengi, boyut: Int = 46) =
        TamamlaDugmesi(false, baslik, onDegis = {}, oyukRengi = Sahne.levha(renk).zemin, boyut = boyut.dp)

    private val toplanti = Bas("Perşembe, 12 Mart", "Sırada ekip toplantısı var.", "2 saat sonra, 09:30")
    private val araba = Bas("Perşembe, 12 Mart", "Sırada arabayı yıkat var.", "2 saat sonra, 14:45")
    private val market = Bas("Perşembe, 12 Mart", "Sırada market alışverişi var.", "Bugün, akşam")
    private val bitti = Bas("Perşembe, 12 Mart", "Bugünlük bu kadar.", "4 iş bitti.")

    @Test fun safakAcik() = vitrin("06:40", "isik_safak_acik", toplanti)
    @Test fun sabahAcik() = vitrin("08:30", "isik_sabah_acik", toplanti)
    @Test fun ogleAcik() = vitrin("13:00", "isik_ogle_acik", araba)
    @Test fun altinSaatAcik() = vitrin("18:15", "isik_altin_saat_acik", market)
    @Test fun alacakaranlikAcik() = vitrin("19:00", "isik_alacakaranlik_acik", market)
    @Test fun geceAcik() = vitrin("22:30", "isik_gece_acik", bitti)

    /** Aynı akşam saati, başka mevsim: Mart'ta 20:00 gece, Haziran'da altın saat. */
    @Test fun haziranAksamAcik() = vitrin("20:00", "isik_haziran_2000_acik", Bas("Pazar, 21 Haziran", "Sırada market alışverişi var.", "Bugün, akşam"), LocalDate.of(2026, 6, 21))
    @Test fun martAksamAcik() = vitrin("20:00", "isik_mart_2000_acik", market)

    @Config(qualifiers = "+night") @Test fun sabahKoyu() = vitrin("08:30", "isik_sabah_koyu", toplanti)
    @Config(qualifiers = "+night") @Test fun altinSaatKoyu() = vitrin("18:15", "isik_altin_saat_koyu", market)
    @Config(qualifiers = "+night") @Test fun geceKoyu() = vitrin("22:30", "isik_gece_koyu", bitti)

    @Config(fontScale = 2f) @Test fun altinSaatBuyukYazi() = vitrin("18:15", "isik_altin_saat_buyuk_yazi", market)
    @Config(qualifiers = "w320dp-h568dp-port-xhdpi", fontScale = 1.3f) @Test
    fun safakKucukEkran() = vitrin("06:40", "isik_safak_kucuk_ekran", toplanti)

    // ---------------------------------------------------------------------------------------------
    // Gerçek Bugün ekranı, arkasında gök (yalnız IsikSahnesi; şerit ve gölgeler bağlanınca gelir)
    // ---------------------------------------------------------------------------------------------

    private fun gercek(saat: String, ad: String) {
        val simdi = ZonedDateTime.of(mart, LocalTime.parse(saat), tr)
        val c = BugunCekirdegi().apply {
            val b = GUN.toString()
            ekle(
                kayit("araba", "Arabayı yıkat", an(b, "14:45")),
                kayit("toplanti", "Ekip toplantısı", an(b, "09:30")),
                kayit("kahve", "Kahve molası", an(b, "15:30")),
                kayit("dis", "Diş kontrolü", an(b, "17:00")),
                kayit("market", "Market alışverişi", gun(b, bolum = GunBolumu.AKSAM)),
                kayit("kargo", "Kargo teslimi", gun(b, bolum = GunBolumu.OGLEDEN_SONRA)),
            )
        }
        val depo = sahteDepo(c) { simdi }.also { it.acilisOynadi = true; it.basla() }
        val isik = gunIsigi(simdi)
        kural.setContent {
            SahneTema(hareket = SahneHareket.Tam) {
                Box(Modifier.fillMaxSize().background(Sahne.renk.zemin)) {
                    IsikSahnesi(isik, Modifier.fillMaxSize()) {
                        BugunEkrani(depo, GUN, onKayit = {}, onAyarlar = {})
                    }
                }
            }
        }
        kural.waitForIdle()
        kural.onRoot().captureRoboImage("src/test/screenshots/sahne/isik/$ad.png")
    }

    @Test fun bugunAltinSaatAcik() = gercek("18:15", "isik_bugun_altin_saat_acik")
    @Config(qualifiers = "+night") @Test fun bugunGeceKoyu() = gercek("22:30", "isik_bugun_gece_koyu")
}
