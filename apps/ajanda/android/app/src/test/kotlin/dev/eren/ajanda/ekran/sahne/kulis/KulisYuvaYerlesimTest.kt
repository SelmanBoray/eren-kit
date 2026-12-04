package dev.eren.ajanda.ekran.sahne.kulis

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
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
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.kulis.PcGunOrnekleri.Tur
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.AramaSatiri
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.KaynakKapisi
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.LocalKaynakKapisi
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.PC_ARAMALARI_GOSTER_ETIKETI
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.PC_SITELERI_ETIKETI
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.PcOrnekleri
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.PcSiteGunu
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.PcSiteMetni
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.SahtePcKapisi
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.SiteDurumu
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.SiteSatiri
import dev.eren.ajanda.ekran.sahne.kulis.repertuvar.REPERTUVAR_ETIKETI
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.gozlem.AramaMotoru
import dev.eren.ajanda.gozlem.OrnekMedya
import org.junit.Assert.assertEquals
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
 * Kulis yüzünün yuvaları birbirinin üstüne binmez. Her şey dolu bütün sayfa (halka, koçanlar, kadro, Repertuvar,
 * bilgisayar kullanımı, bilgisayarda siteler, kaynaklar) her site hâlinde (yok, boş, dolu, kapalı, kaynak kapalı,
 * bilinmiyor, desteklenmiyor, aramalar açık), Repertuvar dolu ve boşken, 360 dp'de ve 320 dp'de büyük yazıda
 * çizilir; yuvaların sınırları ve ayrı bölümlerin metinleri kesişmez. Görüntüler: kullanıcının telefonundaki hâlde
 * bütün yüz, ve Repertuvar ile siteler bölümü birlikte (açık, koyu, 320 dp, büyük yazı, aramalar açık).
 *
 * Uydurma veri, ayrılmış alan adları; saat Perşembe 21:30.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "*kulis.KulisYuvaYerlesimTest*"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = KulisYuvaYerlesimTest.TAM)
class KulisYuvaYerlesimTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose
    private val bugun: LocalDate = PcGunOrnekleri.bugun
    private val bugunde get() = hasAnyAncestor(hasTestTag(kagitEtiketi(bugun)))

    /** Bilgisayar kaynağı çalışan, bu günün siteleri [site] olan kapı. */
    private class SiteliKapi(private val site: PcSiteGunu?) : KaynakKapisi by SahtePcKapisi(PcOrnekleri.calisiyor) {
        override suspend fun pcSiteGunu(tarih: LocalDate): PcSiteGunu? = site
    }

    private class Secim(val hal: KulisHali, val kapi: KaynakKapisi)

    // Bölüm saati sistemin diliminde yazar: görüntü her makinede aynı olsun diye an da o dilimde kurulur.
    private fun an(saat: Int, dk: Int) = ZonedDateTime.of(bugun, LocalTime.of(saat, dk), ZoneId.systemDefault()).toInstant().toEpochMilli()

    private val dolu = PcSiteGunu(
        SiteDurumu.ACIK,
        listOf(
            SiteSatiri("example.com", 42), SiteSatiri("example.org", 17), SiteSatiri("haber.example", 9),
            SiteSatiri("xn--rnek-zoa.com.tr", 4), SiteSatiri("example.net", 2),
        ),
        listOf(
            AramaSatiri(an(9, 12), AramaMotoru.DUCKDUCKGO, "kek tarifi kolay"),
            AramaSatiri(an(14, 5), AramaMotoru.GOOGLE, "yağmur yarın saat kaçta"),
            AramaSatiri(an(20, 40), AramaMotoru.YOUTUBE, "gitar akort"),
        ),
    )

    private fun bos(d: SiteDurumu) = PcSiteGunu(d, emptyList(), emptyList())

    /** Bütün site hâlleri (`null`: bölüm yok). */
    private val siteHalleri: List<Pair<String, PcSiteGunu?>> = listOf(
        "yok" to null,
        "bos" to bos(SiteDurumu.ACIK),
        "dolu" to dolu,
        "kapali" to bos(SiteDurumu.KAPALI),
        "kaynak_kapali" to bos(SiteDurumu.KAYNAK_KAPALI),
        "bilinmiyor" to bos(SiteDurumu.BILINMIYOR),
        "desteklenmiyor" to bos(SiteDurumu.DESTEKLENMIYOR),
    )

    private fun yakala(ad: String) = kural.onRoot().captureRoboImage("src/test/screenshots/kulis/yuva/$ad.png")

    private fun ilerle(ms: Long = 3_000) {
        kural.mainClock.advanceTimeBy(ms)
        kural.mainClock.advanceTimeByFrame()
    }

    private fun kur(ilk: Secim, koyu: Boolean = false, yuvalar: KulisYuvalari = varsayilanKulisYuvalari()): (Secim) -> Unit {
        var secim by mutableStateOf(ilk)
        kural.mainClock.autoAdvance = false
        kural.setContent {
            val s = secim
            key(s) {
                CompositionLocalProvider(LocalKaynakKapisi provides s.kapi) {
                    SahneTema(koyu = koyu, hareket = SahneHareket.Tam) {
                        KulisSahnesi(s.hal, bugun, onKapat = {}, yuvalar = yuvalar, girisHareketi = false, ipucu = false)
                    }
                }
            }
        }
        oturt()
        return { secim = it; oturt() }
    }

    /** Saat elle ilerlerken bölümün veri okuması (ana iş parçacığında bir eşyordam) da bitsin: birkaç kare ve boşta. */
    private fun oturt() = repeat(3) {
        ilerle(1_000)
        kural.waitForIdle()
    }

    private fun hal(medya: OrnekMedya) = PcGunOrnekleri.hal(Tur.DOLU, medya)

    // ---- yapı: sınırlar ----------------------------------------------------------------------------------------------

    private fun etiket(n: SemanticsNode): String? = n.config.getOrElseNullable(SemanticsProperties.TestTag) { null }

    private fun metin(n: SemanticsNode): String = n.config.getOrElseNullable(SemanticsProperties.Text) { null }?.joinToString(" ")?.take(40).orEmpty()

    private fun atalar(n: SemanticsNode): Sequence<SemanticsNode> = generateSequence(n.parent) { it.parent }

    private fun ata(ata: SemanticsNode, cocuk: SemanticsNode): Boolean = atalar(cocuk).any { it.id == ata.id }

    private fun kesisir(a: Rect, b: Rect): Boolean = a.intersect(b).let { it.width > 1f && it.height > 1f }

    private fun bugununDugumleri(m: SemanticsMatcher) =
        kural.onAllNodes(m and bugunde, useUnmergedTree = true).fetchSemanticsNodes().filter { it.boundsInRoot.width > 0f && it.boundsInRoot.height > 0f }

    private val yuvaMi = SemanticsMatcher("kulis yuvası") { etiket(it)?.startsWith(kulisYuvaEtiketi("")) == true }

    /**
     * Sayfanın yerleşim kusurları: (1) iki yuvanın sınırı kesişir; (2) Repertuvar ile siteler bölümü kesişir; (3) ayrı
     * yuvalardaki iki metin kesişir (bölüm kendi yuvasının dışına çizerse). Bir yuvanın kendi içindeki bindirmeler
     * (halkanın ortası, koçanın ölçü kopyası, afişin küçük resmi, kaynaklardaki çizilmeyen düğümler) sayılmaz; bir yuvaya
     * konan iki kökün üst üste binmemesini [ikiKokluYuvaAltAltaDizilir] sabitler.
     */
    private fun kusurlar(): List<String> {
        val sonuc = mutableListOf<String>()
        val yuvalar = bugununDugumleri(yuvaMi)
        for (i in yuvalar.indices) for (j in i + 1 until yuvalar.size) {
            val a = yuvalar[i]
            val b = yuvalar[j]
            if (!ata(a, b) && !ata(b, a) && kesisir(a.boundsInRoot, b.boundsInRoot)) sonuc += "yuva ${etiket(a)} ${a.boundsInRoot} × ${etiket(b)} ${b.boundsInRoot}"
        }
        val rep = bugununDugumleri(hasTestTag(REPERTUVAR_ETIKETI)).singleOrNull()
        val site = bugununDugumleri(hasTestTag(PC_SITELERI_ETIKETI)).singleOrNull()
        if (rep != null && site != null && kesisir(rep.boundsInRoot, site.boundsInRoot)) sonuc += "Repertuvar ${rep.boundsInRoot} × siteler ${site.boundsInRoot}"
        val metinler = bugununDugumleri(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text))
        fun yuvasi(n: SemanticsNode) = atalar(n).firstOrNull { etiket(it)?.startsWith(kulisYuvaEtiketi("")) == true }?.id
        for (i in metinler.indices) for (j in i + 1 until metinler.size) {
            val a = metinler[i]
            val b = metinler[j]
            if (ata(a, b) || ata(b, a) || !kesisir(a.boundsInRoot, b.boundsInRoot)) continue
            if (yuvasi(a) != yuvasi(b)) sonuc += "metin '${metin(a)}' ${a.boundsInRoot} × '${metin(b)}' ${b.boundsInRoot}"
        }
        return sonuc
    }

    private fun kusursuz(durum: String) {
        val k = kusurlar()
        assertTrue("$durum:\n" + k.joinToString("\n"), k.isEmpty())
    }

    /** "Aramaları göster"e (ya da "gizle"ye) dokunur ve sorgunun ekranda olup olmadığını doğrular. */
    private fun aramalar(acik: Boolean) {
        kural.mainClock.autoAdvance = true
        kural.onNode(hasTestTag(PC_ARAMALARI_GOSTER_ETIKETI) and bugunde, useUnmergedTree = true).performClick()
        kural.waitForIdle()
        kural.mainClock.autoAdvance = false
        val sorgu = bugununDugumleri(hasText("kek tarifi kolay")).size
        val bag = bugununDugumleri(hasAnyAncestor(hasTestTag(PC_ARAMALARI_GOSTER_ETIKETI)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).joinToString { metin(it) }
        assertEquals("aramalar ${if (acik) "açık" else "kapalı"} olmalı (bağlantı: $bag)", if (acik) 1 else 0, sorgu)
    }

    /** Her site hâli × Repertuvar dolu ve boş; dolu sitelerde aramalar açıkken de. */
    private fun butunHallerKusursuz() {
        val haller = listOf(OrnekMedya.DOLU, OrnekMedya.YOK).associateWith { hal(it) }
        val degistir = kur(Secim(haller.getValue(OrnekMedya.DOLU), SiteliKapi(null)))
        for ((medya, h) in haller) for ((ad, site) in siteHalleri) {
            degistir(Secim(h, SiteliKapi(site)))
            val durum = "Repertuvar ${medya.name}, siteler $ad"
            if (site != null) bugununDugumleri(hasTestTag(PC_SITELERI_ETIKETI)).single()
            if (medya == OrnekMedya.DOLU) bugununDugumleri(hasTestTag(REPERTUVAR_ETIKETI)).single()
            kusursuz(durum)
            if (site === dolu) {
                assertEquals(durum, 1, bugununDugumleri(hasText(PcSiteMetni.ozet(5, 74))).size)
                aramalar(acik = true)
                kusursuz("$durum, aramalar açık")
                aramalar(acik = false)
            }
        }
    }

    @Test
    fun butunHallerdeYuvalarCakismaz() = butunHallerKusursuz()

    @Config(qualifiers = TAM_DAR, fontScale = 1.5f)
    @Test
    fun darVeBuyukYazidaYuvalarCakismaz() = butunHallerKusursuz()

    /**
     * İskeletin sözü: bir yuva birden çok kök çizse de parçalar alt alta dizilir, aralarında 40 dp (eskiden ikisi de
     * yuvanın tepesine konuyordu: Repertuvar ile siteler bölümü üst üste biniyordu).
     */
    @Test
    fun ikiKokluYuvaAltAltaDizilir() {
        val yuvalar = KulisYuvalari(
            repertuvar = {
                Box(Modifier.fillMaxWidth().height(120.dp).testTag("ilk"))
                Box(Modifier.fillMaxWidth().height(0.dp).testTag("bos"))
                Box(Modifier.fillMaxWidth().height(60.dp).testTag("ikinci"))
            },
            pcSiteleri = { Box(Modifier.fillMaxWidth().height(30.dp).testTag("komsu")) },
        )
        kur(Secim(hal(OrnekMedya.YOK), SiteliKapi(null)), yuvalar = yuvalar)
        fun s(t: String) = kural.onNode(hasTestTag(t) and bugunde, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val bosluk = with(kural.density) { KulisOlcu.BOLUM_ARASI.toPx() }
        assertEquals(s("ilk").bottom + bosluk, s("ikinci").top, 1f)
        assertEquals(s("ikinci").bottom + bosluk, s("komsu").top, 1f)
        kusursuz("iki köklü yuva")
    }

    // ---- görüntüler -------------------------------------------------------------------------------------------------

    /** Kullanıcının telefonundaki hâl, bütün yüz: Repertuvar ve bilgisayar kullanımı dolu, servis siteleri tanımıyor. */
    @Test
    fun yuzTelefonHali() {
        kur(Secim(hal(OrnekMedya.DOLU), SiteliKapi(bos(SiteDurumu.DESTEKLENMIYOR))))
        yakala("yuz_desteklenmiyor_acik")
        kusursuz("telefon hâli")
    }

    /** Günün kâğıdını, [etiketli] düğüm ekranın [oran]'ına gelecek biçimde kaydırır. */
    private fun kaydir(etiketli: String, oran: Float = 0.07f) {
        val d = kural.onNode(hasTestTag(etiketli) and bugunde, useUnmergedTree = true).fetchSemanticsNode()
        val ekran = kural.onRoot().fetchSemanticsNode().size.height
        kural.onNodeWithTag(kagitEtiketi(bugun)).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, d.positionInRoot.y - ekran * oran) }
        ilerle(1_200)
    }

    /** Repertuvar ve siteler bölümü birlikte, ardından gelen bölümle (ekran Repertuvar'dan başlar). */
    private fun yuvalar(site: PcSiteGunu, koyu: Boolean = false, medya: OrnekMedya = OrnekMedya.DOLU, aramalar: Boolean = false) {
        kur(Secim(hal(medya), SiteliKapi(site)), koyu = koyu)
        kaydir(if (medya == OrnekMedya.DOLU) REPERTUVAR_ETIKETI else PC_SITELERI_ETIKETI)
        if (aramalar) aramalar(acik = true)
        kusursuz("görüntü")
    }

    @Config(qualifiers = TELEFON)
    @Test
    fun yuvalarDesteklenmiyorAcik() { yuvalar(bos(SiteDurumu.DESTEKLENMIYOR)); yakala("yuvalar_desteklenmiyor_acik") }

    @Config(qualifiers = TELEFON_KOYU)
    @Test
    fun yuvalarDesteklenmiyorKoyu() { yuvalar(bos(SiteDurumu.DESTEKLENMIYOR), koyu = true); yakala("yuvalar_desteklenmiyor_koyu") }

    @Config(qualifiers = DAR)
    @Test
    fun yuvalarKapaliDar() { yuvalar(bos(SiteDurumu.KAPALI)); yakala("yuvalar_kapali_dar_320") }

    @Config(qualifiers = TELEFON, fontScale = 1.5f)
    @Test
    fun yuvalarBilinmiyorBuyukYazi() { yuvalar(bos(SiteDurumu.BILINMIYOR)); yakala("yuvalar_bilinmiyor_buyuk_yazi") }

    @Config(qualifiers = TELEFON)
    @Test
    fun yuvalarDoluAramalarAcik() { yuvalar(dolu, aramalar = true); yakala("yuvalar_dolu_aramalar_acik") }

    @Config(qualifiers = DAR_KOYU, fontScale = 1.5f)
    @Test
    fun yuvalarDoluDarBuyukKoyu() { yuvalar(dolu, koyu = true); yakala("yuvalar_dolu_dar_buyuk_koyu") }

    @Config(qualifiers = TELEFON)
    @Test
    fun yuvalarBosRepertuvarsiz() { yuvalar(bos(SiteDurumu.ACIK), medya = OrnekMedya.YOK); yakala("yuvalar_bos_repertuvarsiz") }

    companion object {
        const val TAM = "w360dp-h7000dp-port-mdpi"
        const val TAM_DAR = "w320dp-h12000dp-port-mdpi"
        const val TELEFON = "w390dp-h1400dp-port-mdpi"
        const val TELEFON_KOYU = "w390dp-h1400dp-port-night-mdpi"
        const val DAR = "w320dp-h1400dp-port-mdpi"
        const val DAR_KOYU = "w320dp-h1400dp-port-night-mdpi"
    }
}
