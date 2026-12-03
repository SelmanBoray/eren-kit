package dev.eren.ajanda.ekran.sahne.isik

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTopPositionInRootIsEqualTo
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.an
import dev.eren.ajanda.ekran.kayit
import dev.eren.ajanda.ekran.sahne.SahneKok
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.bugun.BugunCekirdegi
import dev.eren.ajanda.ekran.sahne.bugun.GUN
import dev.eren.ajanda.ekran.sahne.bugun.sahteDepo
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
 * Işığın sözleşmesi: ışık sahnesi zemine bir şey çizmez (gök rengi kalktı); ışık TalkBack ağacına süs düğümü eklemez,
 * şerit tek cümle okunur; "hareketi azalt"ta açılış ilk karede son hâlinde; dakika saati dışarıdan verilen
 * saati izler.
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class IsikSozlesmeTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val tr: ZoneId = ZoneId.of("Europe/Istanbul")
    private val altin = gunIsigi(ZonedDateTime.of(LocalDate.of(2026, 3, 12), LocalTime.of(18, 15), tr))

    private fun depo() = sahteDepo(
        BugunCekirdegi().apply {
            val b = GUN.toString()
            ekle(
                kayit("araba", "Arabayı yıkat", an(b, "14:45")),
                kayit("kahve", "Kahve molası", an(b, "15:30")),
                kayit("dis", "Diş kontrolü", an(b, "17:00")),
            )
        },
    ).also { it.acilisOynadi = true; it.basla() }

    /** Pencerenin yazılımla çizilmiş pikselleri (Robolectric'te captureToImage kare beklerken takılıyor). */
    private fun pikseller(): IntArray {
        var px = IntArray(0)
        kural.runOnUiThread {
            val v = kural.activity.window.decorView
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(b))
            px = IntArray(b.width * b.height)
            b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        }
        return px
    }

    private enum class Sarma { YOK, NOTR, ISIK, SERIT_NOTR, SERIT }

    /**
     * Gerçek ekran (SahneKok, sahte çekirdek): ışık sahnesi zemine hiçbir şey çizmez (DEFTER.md §6.2: gök rengi kalktı,
     * sayfa kâğıttır); nötr de gerçek ışık da sarınca pikseller aynı. Duyarlılık: aynı düzenekte ışığın bugün görünen
     * parçası (gün şeridi ve gök madalyonu) gerçek ışıkla pikselleri değiştirir, nötr ışıkla değiştirmez; yani
     * [pikseller] sabit değil ve "aynı" sonucu düzeneğin körlüğünden gelmiyor.
     */
    @Test
    fun isikSahnesiZemineCizmez() {
        val d = depo()
        var sarma by mutableStateOf(Sarma.YOK)
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Tam) {
                when (sarma) {
                    Sarma.YOK -> SahneKok(bugun = GUN, bugunDeposu = d)
                    Sarma.NOTR -> IsikSahnesi(Isik.Notr, Modifier.fillMaxSize()) { SahneKok(bugun = GUN, bugunDeposu = d) }
                    Sarma.ISIK -> Box(Modifier.fillMaxSize()) {
                        SahneKok(bugun = GUN, bugunDeposu = d)
                        IsikSahnesi(altin, Modifier.fillMaxSize()) {}
                    }
                    // Aynı bindirme, içinde ışığın görünen parçası: gün şeridi (nötrde hiçbir şey çizmez).
                    Sarma.SERIT_NOTR -> Box(Modifier.fillMaxSize()) {
                        SahneKok(bugun = GUN, bugunDeposu = d)
                        IsikSahnesi(Isik.Notr, Modifier.fillMaxSize()) { GunSeridi(Isik.Notr) }
                    }
                    Sarma.SERIT -> Box(Modifier.fillMaxSize()) {
                        SahneKok(bugun = GUN, bugunDeposu = d)
                        IsikSahnesi(altin, Modifier.fillMaxSize()) { GunSeridi(altin) }
                    }
                }
            }
        }
        kural.waitForIdle()
        val yok = pikseller()
        sarma = Sarma.NOTR
        kural.waitForIdle()
        assertArrayEquals("nötr ışık bir pikseli bile değiştirmemeli", yok, pikseller())
        sarma = Sarma.ISIK
        kural.waitForIdle()
        assertArrayEquals("gök zemine boyanmamalı", yok, pikseller())
        sarma = Sarma.SERIT_NOTR
        kural.waitForIdle()
        assertArrayEquals("nötr ışığın şeridi çizilmemeli", yok, pikseller())
        sarma = Sarma.SERIT
        kural.waitForIdle()
        assertFalse("gerçek ışığın şeridi ve madalyonu görünmeli (testin duyarlılığı)", yok.contentEquals(pikseller()))
    }

    /** Işık açılıp kapanınca (ya da dakika ilerleyince) içerik yeniden kurulmaz: durumu korunur. */
    @Test
    fun isikDegisinceIcerikKorunur() {
        var isik by mutableStateOf(Isik.Notr)
        var kurulus = 0
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Tam) {
                IsikSahnesi(isik, Modifier.fillMaxSize()) { remember { kurulus++ } }
            }
        }
        kural.waitForIdle()
        isik = altin
        kural.waitForIdle()
        isik = gunIsigi(ZonedDateTime.of(LocalDate.of(2026, 3, 12), LocalTime.of(18, 16), tr))
        kural.waitForIdle()
        isik = Isik.Notr
        kural.waitForIdle()
        assertEquals(1, kurulus)
    }

    /** Nötr şerit yer kaplamaz, okunmaz. */
    @Test
    fun notrSeritYokHukmunde() {
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Tam) {
                Column {
                    GunSeridi(Isik.Notr, noktalar = listOf(SeritNoktasi(LocalTime.NOON)))
                    Box(Modifier.size(10.dp).testTag("alt"))
                }
            }
        }
        kural.onNodeWithTag("alt").assertTopPositionInRootIsEqualTo(0.dp)
        kural.onAllNodes(hasContentDescription("Gün ışığı", substring = true)).assertCountEquals(0)
    }

    /** Işık TalkBack'in okuduklarını değiştirmez: aynı metinler, aynı açıklamalar, aynı sırada. */
    @Test
    fun isikTalkBackAgaciniDegistirmez() {
        val d = depo()
        var isikli by mutableStateOf(false)
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Tam) {
                if (isikli) {
                    IsikSahnesi(altin, Modifier.fillMaxSize()) { SahneKok(bugun = GUN, bugunDeposu = d) }
                } else {
                    SahneKok(bugun = GUN, bugunDeposu = d)
                }
            }
        }
        kural.waitForIdle()
        val once = okunanlar()
        assertTrue(once.size > 5)
        isikli = true
        kural.waitForIdle()
        assertEquals(once, okunanlar())
    }

    private fun okunanlar(): List<String> {
        val sonuc = mutableListOf<String>()
        fun gez(n: SemanticsNode) {
            n.config.getOrNull(SemanticsProperties.ContentDescription)?.let { sonuc += "cd:" + it.joinToString() }
            n.config.getOrNull(SemanticsProperties.Text)?.let { sonuc += "t:" + it.joinToString() }
            n.children.forEach(::gez)
        }
        gez(kural.onRoot().fetchSemanticsNode())
        return sonuc
    }

    /** Şerit TalkBack'te tek cümledir; içindeki yazı ayrıca okunmaz. */
    @Test
    fun seritTekCumleOkunur() {
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Tam) { GunSeridi(altin) }
        }
        assertTrue(altin.okunus.startsWith("Gün ışığı: Altın saat. Güneş "))
        kural.onNodeWithContentDescription(altin.okunus).assertExists()
        kural.onAllNodesWithText("Altın saat", substring = true).assertCountEquals(0)
    }

    /**
     * Hareket azaltılmışsa açılış yoktur: ilk karede şerit son hâlindedir ("şimdi" yerinde; açılışlı ile açılışsız
     * aynı). Tam harekette ilk kare farklıdır (açılış gerçekten oynuyor).
     */
    @Test
    fun azaltilmisHareketteIlkKareSonHal() {
        val azAcilisli = ilkKareAl(SahneHareket.Azaltilmis, true)
        val azAcilissiz = ilkKareAl(SahneHareket.Azaltilmis, false)
        assertArrayEquals(azAcilissiz, azAcilisli)
        val tamAcilisli = ilkKareAl(SahneHareket.Tam, true)
        assertFalse(tamAcilisli.contentEquals(azAcilissiz))
    }

    private var kurulum by mutableStateOf<Pair<SahneHareket, Boolean>?>(null)
    private var kuruldu = false

    private fun ilkKareAl(hareket: SahneHareket, acilis: Boolean): IntArray {
        kural.mainClock.autoAdvance = false
        if (!kuruldu) {
            kuruldu = true
            kural.setContent {
                val k = kurulum
                if (k != null) {
                    // Her kurulum yeni bir ağaç: açılış durumları baştan.
                    androidx.compose.runtime.key(k) {
                        SahneTema(koyu = false, hareket = k.first) {
                            IsikSahnesi(altin, Modifier.fillMaxWidth().height(160.dp)) {
                                GunSeridi(altin, Modifier.fillMaxWidth(), acilis = k.second)
                            }
                        }
                    }
                }
            }
        }
        kural.runOnUiThread { kurulum = hareket to acilis }
        Snapshot.sendApplyNotifications()
        repeat(3) { kural.mainClock.advanceTimeByFrame() }
        return pikseller()
    }

    /** Dakika saati: verilen saati okur, dakikaya kırpar; dakika dönünce ilerler. */
    @Test
    fun dakikaSaatiVerilenSaatiIzler() {
        kural.mainClock.autoAdvance = false
        var simdi = ZonedDateTime.of(2026, 3, 12, 14, 20, 30, 0, tr)
        var okunan: ZonedDateTime? = null
        kural.setContent { okunan = rememberDakikaAni { simdi } }
        kural.mainClock.advanceTimeByFrame()
        assertEquals(ZonedDateTime.of(2026, 3, 12, 14, 20, 0, 0, tr), okunan)
        simdi = ZonedDateTime.of(2026, 3, 12, 14, 21, 0, 0, tr)
        kural.mainClock.advanceTimeBy(31_000)
        kural.mainClock.advanceTimeByFrame()
        assertEquals(ZonedDateTime.of(2026, 3, 12, 14, 21, 0, 0, tr), okunan)
    }
}
