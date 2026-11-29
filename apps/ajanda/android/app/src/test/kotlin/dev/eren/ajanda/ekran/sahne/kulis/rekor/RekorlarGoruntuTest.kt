package dev.eren.ajanda.ekran.sahne.kulis.rekor

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.kulis.KulisHali
import dev.eren.ajanda.ekran.sahne.kulis.KulisSahnesi
import dev.eren.ajanda.ekran.sahne.kulis.KulisYuvaBaglami
import dev.eren.ajanda.ekran.sahne.kulis.KulisYuvalari
import dev.eren.ajanda.ekran.sahne.kulis.kagitDokusu
import dev.eren.ajanda.ekran.sahne.kulis.kagitEtiketi
import dev.eren.ajanda.ekran.sahne.kulis.rekor.RekorOrnekleri.bugun
import dev.eren.ajanda.ekran.sahne.kulis.rekor.RekorOrnekleri.dun
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.ekran.sahne.tema.kulisRenk
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Rekorlar ve seriler bölümünün görüntüleri (KULIS.md §5.9): dolu (açık, koyu), damganın inişi (ortası ve sonu), yalnız
 * rekor, yalnız seri, geçmiş gün, büyük yazı (1.5), hareketi azalt, şeridin sonu, damga kataloğu (iki tema) ve iskelet
 * içinde (gerçek sayfada, aşağı kaydırılmış). Zemin Kulis kâğıdı, yan boşluk 20 dp; ekran 360 dp.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.kulis.rekor.RekorlarGoruntuTest"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class RekorlarGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private fun ciz(
        baglam: KulisYuvaBaglami = RekorOrnekleri.baglam(),
        koyu: Boolean = false,
        hareket: SahneHareket = SahneHareket.Tam,
        sonra: Long = 1_500,
    ) {
        kural.mainClock.autoAdvance = false
        kural.setContent {
            SahneTema(koyu = koyu, hareket = hareket) {
                CompositionLocalProvider(LocalDamgaDefteri provides BellekDamgaDefteri()) {
                    Box(Modifier.fillMaxSize().kagitDokusu()) {
                        Column(Modifier.padding(horizontal = 20.dp, vertical = 24.dp)) { RekorlarBolumu(baglam) }
                    }
                }
            }
        }
        ilerle(sonra)
    }

    private fun ilerle(ms: Long) {
        kural.mainClock.advanceTimeBy(ms)
        kural.mainClock.advanceTimeByFrame()
        kural.waitForIdle()
    }

    private fun kare(ad: String) = kural.onRoot().captureRoboImage("src/test/screenshots/kulis/rekor/$ad.png")

    @Test fun doluAcik() { ciz(); kare("rekor_dolu_acik") }

    @Config(qualifiers = "+night")
    @Test fun doluKoyu() { ciz(koyu = true); kare("rekor_dolu_koyu") }

    /** Damga inerken (ilk görüşten 240 + 80 ms sonra: 1.6'dan küçülüyor, yarı saydam) ve oturunca. */
    @Test
    fun damgaInisi() {
        ciz(sonra = ILK_GORUS_MS + 80)
        kare("rekor_damga_inisi")
        ilerle(800)
        kare("rekor_damga_vuruldu")
    }

    @Test fun yalnizRekor() { ciz(RekorOrnekleri.baglam(seriler = RekorOrnekleri.kisaSeriler())); kare("rekor_yalniz_rekor") }

    @Test fun yalnizSeri() { ciz(RekorOrnekleri.baglam(rekorlar = emptyList())); kare("rekor_yalniz_seri") }

    @Test fun gecmisGun() { ciz(RekorOrnekleri.baglam(gun = dun)); kare("rekor_gecmis_gun") }

    @Config(fontScale = 1.5f)
    @Test fun buyukYazi() { ciz(); kare("rekor_buyuk_yazi") }

    /** Hareketi azalt: ilk karede damga yerinde. */
    @Test fun azalt() { ciz(hareket = SahneHareket.Azaltilmis, sonra = 0); kare("rekor_azalt") }

    /** Şeridin sonu: kart kâğıdın kenarına dek taşar, son damgadan sonra kenar boşluğu kalır. */
    @Test
    fun seritSonu() {
        ciz()
        kural.onNodeWithTag(SERIT_ETIKETI).performSemanticsAction(SemanticsActions.ScrollBy) { it(100_000f, 0f) }
        ilerle(500)
        kare("rekor_serit_sonu")
    }

    @Test fun katalog() { katalogCiz(koyu = false); kare("rekor_katalog") }

    @Config(qualifiers = "+night")
    @Test fun katalogKoyu() { katalogCiz(koyu = true); kare("rekor_katalog_koyu") }

    /** İskeletin içinde: yalnız bu yuva bağlı, sayfa en alta kaydırılmış (bölüm kâğıdın sonunda). */
    @Test
    fun iskeletIcinde() {
        kural.mainClock.autoAdvance = false
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Tam) {
                CompositionLocalProvider(LocalDamgaDefteri provides BellekDamgaDefteri()) {
                    KulisSahnesi(
                        KulisHali.Hazir(RekorOrnekleri.sayfalar()),
                        bugun,
                        onKapat = {},
                        yuvalar = KulisYuvalari(rekorlar = { RekorlarBolumu(it) }),
                        girisHareketi = false,
                    )
                }
            }
        }
        ilerle(1_000)
        val px = 100_000f * kural.density.density
        kural.onNodeWithTag(kagitEtiketi(bugun)).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, px) }
        ilerle(1_500)
        kare("rekor_iskelet_icinde")
    }

    @OptIn(ExperimentalLayoutApi::class)
    private fun katalogCiz(koyu: Boolean) {
        val damgalar = RekorHesap.damgalar(bugun, true, emptyList(), RekorOrnekleri.rekorlar(), RekorOrnekleri.seriler())
        kural.mainClock.autoAdvance = false
        kural.setContent {
            SahneTema(koyu = koyu, hareket = SahneHareket.Tam) {
                Box(Modifier.fillMaxSize().kagitDokusu()) {
                    FlowRow(
                        Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        for (d in damgalar) KatalogDamgasi(d)
                    }
                }
            }
        }
        ilerle(300)
    }
}

@Composable
private fun KatalogDamgasi(d: DamgaModeli) {
    KayitDamgasi(d, DAMGA, damgaRengi(d.tur, Sahne.kulisRenk))
}
