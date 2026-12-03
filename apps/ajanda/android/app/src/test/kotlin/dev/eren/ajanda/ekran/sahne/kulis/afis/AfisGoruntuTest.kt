package dev.eren.ajanda.ekran.sahne.kulis.afis

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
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
import dev.eren.ajanda.ekran.sahne.kulis.KulisSayfalari
import dev.eren.ajanda.ekran.sahne.kulis.varsayilanKulisYuvalari
import dev.eren.ajanda.ekran.sahne.kulis.kagitDokusu
import dev.eren.ajanda.ekran.sahne.kulis.kagitEtiketi
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.LocalKaynakKapisi
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.PcOrnekleri
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.SahtePcKapisi
import dev.eren.ajanda.ekran.sahne.kulis.rekor.DamgaTitresimi
import dev.eren.ajanda.ekran.sahne.kulis.rekor.LocalDamgaTitresimi
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Haftanın afişinin görüntüleri (KULIS.md §5.10, §8.7, §9, §12): kart (açık, koyu, büyük yazı, dar ekran), tam ekran
 * afiş (dolu açık/koyu, az veri, motorun adı, büyük yazı başı ve sonu, dar ekran), açılışın iki anı (uçuş ortası,
 * satır kademesi), hareketi azalt (ilk kare) ve iskelet içinde kartın iki yeri (başın altı, en alt).
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.kulis.afis.AfisGoruntuTest"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class AfisGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    /** Önce bekleyen durum yazımları (dokunma, erişilebilirlik eylemi) yeniden çizime ulaşsın, sonra saat. */
    private fun ilerle(ms: Long) {
        kural.waitForIdle()
        kural.mainClock.advanceTimeBy(ms)
        kural.mainClock.advanceTimeByFrame()
        kural.waitForIdle()
    }

    private fun kare(ad: String) = kural.onRoot().captureRoboImage("src/test/screenshots/kulis/afis/$ad.png")

    private fun kur(koyu: Boolean = false, hareket: SahneHareket = SahneHareket.Tam, icerik: @Composable () -> Unit) {
        kural.mainClock.autoAdvance = false
        kural.setContent {
            SahneTema(koyu = koyu, hareket = hareket) {
                // Kaynaklar bölümünün kapısı sabit (eşleşmemiş bilgisayar): cihazın kanal dosyasına ve G/Ç zamanlamasına bağlı kalmasın.
                CompositionLocalProvider(LocalDamgaTitresimi provides DamgaTitresimi { }, LocalKaynakKapisi provides remember { SahtePcKapisi(PcOrnekleri.eslesmedi) }) { icerik() }
            }
        }
    }

    /** Kâğıt üstünde kart ve onun açtığı katman (iskeletsiz): kart üstte, afiş ondan büyür. */
    @Composable
    private fun Sahnecik(s: KulisSayfalari) {
        var acik by remember { mutableStateOf<String?>(null) }
        Box(Modifier.fillMaxSize().kagitDokusu()) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 24.dp)) { AfisKarti(AfisOrnekleri.baglam(s) { acik = it }) }
            AfisKatmani(AfisOrnekleri.ust(s, acik) { acik = null })
        }
    }

    private fun kart(s: KulisSayfalari = AfisOrnekleri.sayfalar(), koyu: Boolean = false) {
        kur(koyu) { Sahnecik(s) }
        ilerle(1_500)
    }

    /** Kartı açar ve [ms] sonra kaydeder. */
    private fun afis(
        s: KulisSayfalari = AfisOrnekleri.sayfalar(),
        koyu: Boolean = false,
        hareket: SahneHareket = SahneHareket.Tam,
        ms: Long = 2_500,
    ) {
        kur(koyu, hareket) { Sahnecik(s) }
        ilerle(1_500)
        kural.onNodeWithTag(AFIS_KARTI_ETIKETI).performSemanticsAction(SemanticsActions.OnClick)
        ilerle(ms)
    }

    @Test fun kartAcik() { kart(); kare("afis_kart_acik") }

    @Config(qualifiers = "+night")
    @Test fun kartKoyu() { kart(koyu = true); kare("afis_kart_koyu") }

    @Config(fontScale = 1.5f)
    @Test fun kartBuyukYazi() { kart(); kare("afis_kart_buyuk_yazi") }

    @Config(qualifiers = "w320dp-h640dp-port-xhdpi")
    @Test fun kartDar() { kart(); kare("afis_kart_dar") }

    @Test fun doluAcik() { afis(); kare("afis_dolu_acik") }

    @Config(qualifiers = "+night")
    @Test fun doluKoyu() { afis(koyu = true); kare("afis_dolu_koyu") }

    @Test fun azVeri() { afis(AfisOrnekleri.azVeri()); kare("afis_az_veri") }

    /** Motorun örnek haftaya verdiği ad ve alt satır ("Mart'ın 2. Haftası"), olduğu gibi. */
    @Test fun motorunAdi() { afis(AfisOrnekleri.sayfalar().copy(afis = AfisOrnekleri.motordan().afis)); kare("afis_motor_adi") }

    @Config(fontScale = 1.5f)
    @Test
    fun buyukYazi() {
        afis()
        kare("afis_buyuk_yazi")
        kural.onNodeWithTag(AFIS_KAYDIRMA_ETIKETI).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100_000f) }
        ilerle(500)
        kare("afis_buyuk_yazi_sonu")
    }

    @Config(qualifiers = "w320dp-h640dp-port-xhdpi")
    @Test fun dar() { afis(); kare("afis_dar") }

    /** Açılışın iki anı: uçuşun ortası (kart → afiş) ve satırların yukarıdan aşağı gelişi. */
    @Test
    fun acilisAnlari() {
        afis(ms = 90)
        kare("afis_ucus_ortasi")
        ilerle(300)
        kare("afis_kademe_ortasi")
    }

    /** Hareketi azalt: tıklamadan bir kare sonra afiş perdesiyle yerinde ve tam. */
    @Test fun azalt() { afis(hareket = SahneHareket.Azaltilmis, ms = 16); kare("afis_azalt") }

    /** İskeletin içinde: pazar akşamı kart başın hemen altında. */
    @Test
    fun iskeletteUstte() {
        iskelet(AfisOrnekleri.sayfalar(ustte = true))
        val px = 470f * kural.density.density
        kural.onNodeWithTag(kagitEtiketi(AfisOrnekleri.bugun)).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, px) }
        ilerle(1_000)
        kare("afis_iskelet_ustte")
    }

    /**
     * İskeletin içinde: hafta içi kart sayfanın sonunda, bölümlerin altında ve kaynakların hemen üstünde (iskelet
     * artık bütün bölümleri bağlıyor; sayfanın en sonuna kaydırmak kartı ekranın dışında bırakıyordu).
     */
    @Test
    fun iskeletteAltta() {
        iskelet(AfisOrnekleri.sayfalar(ustte = false))
        // Sayfalayıcı komşu günü de dizer; bugünün sayfasındaki kart.
        val kagit = kural.onNodeWithTag(kagitEtiketi(AfisOrnekleri.bugun))
        val kart = kural.onNode(hasTestTag(AFIS_KARTI_ETIKETI) and hasAnyAncestor(hasTestTag(kagitEtiketi(AfisOrnekleri.bugun))))
        // Kartın altı ekranın altından 150 dp yukarıda dursun: altındaki bölümün başlığı da görünsün. (Saat elle
        // ilerlediği için `performScrollTo` kullanılmaz: kaydırma canlandırması kare bekler.)
        val k = kart.fetchSemanticsNode()
        val kartAlti = k.positionInRoot.y + k.size.height
        val px = kartAlti - kagit.fetchSemanticsNode().boundsInRoot.bottom + 150f * kural.density.density
        kagit.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, px) }
        ilerle(1_000)
        kart.assertIsDisplayed()
        kare("afis_iskelet_altta")
    }

    private fun iskelet(s: KulisSayfalari) {
        kur {
            KulisSahnesi(
                KulisHali.Hazir(s),
                AfisOrnekleri.bugun,
                onKapat = {},
                // Halka bağlı (kartın onun üstünde ya da altında durduğu görünsün), afiş yuvaları bu bölümün.
                yuvalar = varsayilanKulisYuvalari().copy(afisKarti = { AfisKarti(it) }, ustKatman = { AfisKatmani(it) }),
                girisHareketi = false,
            )
        }
        ilerle(1_500)
    }
}
