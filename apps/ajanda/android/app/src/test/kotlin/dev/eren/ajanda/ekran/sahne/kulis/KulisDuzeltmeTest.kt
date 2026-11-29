package dev.eren.ajanda.ekran.sahne.kulis

import android.app.Application
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.kulis.halka.HALKA
import dev.eren.ajanda.ekran.sahne.kulis.halka.HALKA_IZIN_NOTU
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaDokunusu
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaOlcu
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaTitresimi
import dev.eren.ajanda.ekran.sahne.kulis.halka.LocalHalkaTitresimi
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.GECMISI_SIL_ETIKETI
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.KAYNAKLAR_ETIKETI
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.KaynakKapisi
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.LocalKaynakKapisi
import dev.eren.ajanda.ekran.sahne.kulis.notlar.GizliNotlar
import dev.eren.ajanda.ekran.sahne.kulis.notlar.LocalGizliNotlar
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotSecimi
import dev.eren.ajanda.ekran.sahne.kulis.notlar.notEtiketi
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.gozlem.GunGorunumu
import dev.eren.ajanda.gozlem.IzinDurumu
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.KulisOzeti
import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekSenaryo
import kotlinx.coroutines.asCoroutineDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.math.cos
import kotlin.math.sin

/**
 * Gözden geçirmenin bulgularının sınamaları (gerçek yuvalar, örnek motor; her biri düzeltmeden önce kırmızıydı):
 * izin geri alınınca Kulis'in izinsiz hâli ve kaynaklar bölümü erişilir kalır; notun üstünden sağa kaydırma düne
 * geçirir, notu gizlemez; halka bandında başlayan dikey kaydırma sayfayı kaydırır; dikey kaydırma bölümleri yeniden
 * bileştirmez; açılış toplamayı beklemez; etkinlik yeniden kurulunca gün, kaydırma ve açık katman kalır, atlama
 * doğru sayfaya gider; iki gün geriye gidip dönünce giriş yeniden oynamaz; veri girişin ortasında gelince giriş
 * baştan başlamaz.
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class KulisDuzeltmeTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val bugun: LocalDate = OrnekGozlem.VARSAYILAN_SIMDI.toLocalDate()
    private val dun: LocalDate = bugun.minusDays(1)
    private fun kaynak(s: OrnekSenaryo = OrnekSenaryo.DOLU) = MotorKulisKaynagi(OrnekGozlem.motor(s), toplasin = false)
    private val baslik = OrnekGozlem.kulis(OrnekSenaryo.DOLU).bugun.anlati.baslik
    private val titresim = mutableListOf<HalkaDokunusu>()
    private val gizli = GizliNotlar.bellekte()

    private class SahteKapi : KaynakKapisi {
        var yenile: (() -> Unit)? = null
        override suspend fun oku() = null
        override fun izinReddedildi(kaynak: Kaynak) = false
        override suspend fun izinIste(kaynak: Kaynak) = false
        override fun ayarlariAc(kaynak: Kaynak) = false
        override suspend fun acKapat(kaynak: Kaynak, acik: Boolean) {}
        override suspend fun gecmisiSil() {}
        override fun kulisiYenile() {}
    }

    /** Çağrıları sayan kaynak; [toplarken] toplamanın içinde koşar (bekletmek için). */
    private class SayanKaynak(
        private val ic: KulisKaynagi,
        private val degistir: (KulisOzeti, Int) -> KulisOzeti = { o, _ -> o },
        private val toplarken: () -> Unit = {},
    ) : KulisKaynagi {
        val olaylar = java.util.Collections.synchronizedList(mutableListOf<String>())
        val ozetSayisi = AtomicInteger()
        override fun topla() {
            olaylar += "topla"
            toplarken()
            olaylar += "toplandi"
        }
        override fun ozet(): KulisOzeti = degistir(ic.ozet(), ozetSayisi.incrementAndGet()).also { olaylar += "ozet" }
        override fun gun(tarih: LocalDate): GunGorunumu = ic.gun(tarih)
        override fun hafta(gun: LocalDate) = ic.hafta(gun)
        override fun gecmis() = ic.gecmis()
    }

    private val kapi = SahteKapi()

    private fun kur(
        kaynak: KulisKaynagi = kaynak(),
        yuvalar: KulisYuvalari = varsayilanKulisYuvalari(),
        giris: Boolean = false,
        arkaPlan: CoroutineContext = EmptyCoroutineContext,
    ) {
        kural.setContent { Icerik(kaynak, yuvalar, giris, arkaPlan) }
        kural.waitForIdle()
    }

    @androidx.compose.runtime.Composable
    private fun Icerik(kaynak: KulisKaynagi, yuvalar: KulisYuvalari, giris: Boolean, arkaPlan: CoroutineContext) {
        CompositionLocalProvider(
            LocalKaynakKapisi provides kapi,
            LocalGizliNotlar provides gizli,
            LocalHalkaTitresimi provides HalkaTitresimi { titresim += it },
        ) {
            SahneTema(koyu = false, hareket = SahneHareket.Tam) {
                KulisEkrani(kaynak, bugun, onKapat = {}, yuvalar = yuvalar, girisHareketi = giris, ipucu = false, arkaPlan = arkaPlan)
            }
        }
    }

    private fun gunde(t: LocalDate) = hasAnyAncestor(hasTestTag(kagitEtiketi(t)))
    private val bugunde get() = gunde(bugun)
    private fun kaydirma(t: LocalDate = bugun): Float =
        kural.onNodeWithTag(kagitEtiketi(t)).fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
    private fun kaydir(t: LocalDate, px: Float) {
        kural.onNodeWithTag(kagitEtiketi(t)).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, px) }
        kural.waitForIdle()
    }
    private fun gunSayisi() = (KulisEsleyici.yukle(kaynak()) as KulisHali.Hazir).sayfalar.gunler.size
    private fun duneGec() {
        kural.onRoot().performTouchInput { swipe(Offset(width * 0.15f, height * 0.2f), Offset(width * 0.95f, height * 0.2f), durationMillis = 200) }
        kural.waitForIdle()
    }

    // ---- 1: izin geri alınınca çıkmaz yok ------------------------------------------------------------------------

    /** Telefon kullanımı verisi varken izin kapatılmış: hata sayfası değil, izinsiz Kulis; kaynaklar ve silme erişilir. */
    @Test
    fun izinGeriAlinincaKaynaklarVeSilmeErisilir() {
        val ic = kaynak()
        fun izinsiz(l: List<dev.eren.ajanda.gozlem.KaynakDurumu>) = l.map { if (it.kaynak == Kaynak.EKRAN) it.copy(izin = IzinDurumu.YOK) else it }
        val kalkan = object : KulisKaynagi by ic {
            override fun ozet(): KulisOzeti = ic.ozet().let { o ->
                o.copy(kaynaklar = izinsiz(o.kaynaklar), bugun = o.bugun.copy(kaynaklar = izinsiz(o.bugun.kaynaklar)))
            }
            override fun gun(tarih: LocalDate): GunGorunumu = ic.gun(tarih).let { it.copy(kaynaklar = izinsiz(it.kaynaklar)) }
        }
        kur(kalkan)
        assertTrue("hata sayfası gelmemeli", kural.onAllNodes(hasText(KulisMetin.HATA_BASLIGI)).fetchSemanticsNodes().isEmpty())
        kural.onNode(hasTestTag(HALKA_IZIN_NOTU) and bugunde, useUnmergedTree = true).assertExists()
        kural.onNode(hasTestTag(KAYNAKLAR_ETIKETI) and bugunde).assertExists()
        kural.onNode(hasTestTag(GECMISI_SIL_ETIKETI) and bugunde).performScrollTo().assertIsDisplayed()
        // Satır iznin kapatıldığını ve toplanmış olanın durduğunu söyler.
        kural.onNode(hasText("İzin kapatılmış", substring = true) and bugunde).assertExists()
        // Üst çubuğun "Kaynaklar"ı da çalışır.
        kural.onNodeWithContentDescription(KulisMetin.KAYNAKLAR).assertExists()
    }

    // ---- 2: notun üstünden sağa kaydırma -------------------------------------------------------------------------

    /** Bugünden düne geçmenin tek hareketi parmağı sağa çekmek: hareket notun üstünde başlasa da gün değişir, not gizlenmez. */
    @Test
    fun notUstundenSagaKaydirmaDuneGecerNotuGizlemez() {
        kur()
        val n = gunSayisi()
        val s = (KulisEsleyici.yukle(kaynak()) as KulisHali.Hazir).sayfalar
        val ilkNot = NotSecimi.sec(s.icgoruler.icgoruler, emptySet(), bugun).first()
        val not = kural.onNode(hasTestTag(notEtiketi(ilkNot.anahtar)) and bugunde)
        // Not ekranın ortasına gelsin (üst çubuğun altında kalmasın).
        val y = not.fetchSemanticsNode().positionInRoot.y
        kaydir(bugun, y - kural.onRoot().fetchSemanticsNode().size.height * 0.4f)
        not.assertIsDisplayed()
        not.performTouchInput { swipeRight(startX = left + 10f, endX = right, durationMillis = 200) }
        kural.waitForIdle()
        kural.mainClock.advanceTimeBy(1_000)
        kural.waitForIdle()
        assertTrue("not gizlenmemeli: ${gizli.anahtarlar}", gizli.anahtarlar.isEmpty())
        kural.onNodeWithContentDescription("Dün, $n günden ${n - 1}.").assertExists()
    }

    // ---- 3: halka bandında dikey kaydırma ------------------------------------------------------------------------

    private val halka: SemanticsNodeInteraction get() = kural.onNode(hasTestTag(HALKA) and bugunde)
    private fun okuma(): String = halka.fetchSemanticsNode().config[SemanticsProperties.StateDescription]

    private fun TouchInjectionScope.nokta(dk: Double, r: Float = 114f): Offset {
        val b = width / HalkaOlcu.TUVAL
        val a = Math.toRadians(dk / 1440 * 360.0)
        return Offset(centerX + r * b * sin(a).toFloat(), centerY - r * b * cos(a).toFloat())
    }

    private fun halkayiOrtala() {
        val h = halka.fetchSemanticsNode()
        val ekran = kural.onRoot().fetchSemanticsNode().size.height
        kaydir(bugun, h.positionInRoot.y + h.size.height / 2f - ekran / 2f)
    }

    /** Halkanın sağ yanında (06:00 yöresi, bandın içi) başlayan hızlı dikey kaydırma sayfanındır: halka oynamaz, titremez. */
    @Test
    fun halkaBandindaDikeyKaydirmaSayfayiKaydirir() {
        kur()
        halkayiOrtala()
        val once = kaydirma()
        val okumaOnce = okuma()
        titresim.clear()
        halka.performTouchInput {
            val bas = nokta(6 * 60.0)
            down(bas)
            for (i in 1..10) moveTo(bas - Offset(0f, i * 24f), delayMillis = 8)
            up()
        }
        kural.waitForIdle()
        assertTrue("sayfa kaymalı: $once -> ${kaydirma()}", kaydirma() > once + 100f)
        assertFalse("halka titrememeli: $titresim", HalkaDokunusu.BASLA in titresim)
        assertEquals(okumaOnce, okuma())
    }

    /** Bantta parmağı tutup (kısa bekleyiş) sonra dikey çekmek halkanındır: sayfa kaymaz, tutamak yürür. */
    @Test
    fun halkaBandindaTutupCekmekHalkanin() {
        kur()
        halkayiOrtala()
        val once = kaydirma()
        titresim.clear()
        halka.performTouchInput {
            val bas = nokta(6 * 60.0)
            down(bas)
            moveTo(bas, delayMillis = 260)
            for (i in 1..10) moveTo(bas + Offset(0f, i * 12f), delayMillis = 16)
            up()
        }
        kural.waitForIdle()
        assertEquals(once, kaydirma())
        assertTrue(HalkaDokunusu.BASLA in titresim)
        assertTrue("okuma: ${okuma()}", okuma().startsWith("06:") || okuma().startsWith("07:"))
    }

    // ---- 4: dikey kaydırma bölümleri yeniden bileştirmez -----------------------------------------------------------

    /**
     * Dikey kaydırma iskeleti her pikselde yeniden bileştirmez: bölüm gövdeleri hiç (bağlamları değişmez), üst katman
     * yuvası (iskeletin kendisiyle birlikte) yalnız kâğıt üst çubuğa değdiğinde. Düzeltmeden önce üst katman yuvası
     * her kaydırma adımında yeniden bileşiyordu (bölümleri ise sayfalayıcının ezberlenen sayfa bloğu zaten koruyordu).
     */
    @Test
    fun dikeyKaydirmaBolumleriYenidenBilestirmez() {
        val sayac = AtomicInteger()
        val ustSayac = AtomicInteger()
        kur(
            yuvalar = KulisYuvalari(
                halka = {
                    SideEffect { sayac.incrementAndGet() }
                    Box(Modifier.fillMaxWidth().height(348.dp))
                },
                kocanlar = {
                    SideEffect { sayac.incrementAndGet() }
                    Box(Modifier.fillMaxWidth().height(900.dp))
                },
                ustKatman = { SideEffect { ustSayac.incrementAndGet() } },
            ),
        )
        val once = sayac.get()
        val ustOnce = ustSayac.get()
        assertTrue(once > 0)
        // Küçük adımlar (üst çubuk eşiği aşılmadan), sonra eşiği aşan büyük kaydırma.
        repeat(12) { kaydir(bugun, 9f) }
        assertEquals("küçük kaydırmada bölümler yeniden bileşmemeli", once, sayac.get())
        assertEquals("küçük kaydırmada iskelet (üst katman yuvası) yeniden bileşmemeli", ustOnce, ustSayac.get())
        kaydir(bugun, 1_400f)
        kaydir(bugun, 300f)
        assertTrue(kaydirma() > 1_000f)
        assertEquals("kâğıt üst çubuğa değince de bölümler yeniden bileşmemeli", once, sayac.get())
    }

    // ---- 5: açılış toplamayı beklemez ------------------------------------------------------------------------------

    @Test
    fun acilisToplamayiBeklemez() {
        val kapali = CountDownLatch(1)
        val k = SayanKaynak(kaynak(), toplarken = { kapali.await(20, TimeUnit.SECONDS) })
        val yurutucu = Executors.newSingleThreadExecutor()
        try {
            kur(k, arkaPlan = yurutucu.asCoroutineDispatcher())
            // Toplama sürerken (adım sensörü susmuş gibi) eldeki veri görünür.
            kural.waitUntil(8_000) { kural.onAllNodes(hasText(baslik) and bugunde).fetchSemanticsNodes().isNotEmpty() }
            assertFalse("toplama bitmeden görünmeli: ${k.olaylar}", "toplandi" in k.olaylar)
            val ilkOkuma = k.ozetSayisi.get()
            kapali.countDown()
            // Toplama bitince sayfa sessizce yeniden okunur.
            kural.waitUntil(8_000) { k.ozetSayisi.get() > ilkOkuma }
            kural.waitForIdle()
            kural.onNode(hasText(baslik) and bugunde).assertExists()
            assertTrue(kural.onAllNodes(hasText(KulisMetin.DEFTER_ACILIYOR)).fetchSemanticsNodes().isEmpty())
        } finally {
            kapali.countDown()
            yurutucu.shutdown()
        }
    }

    // ---- 6: etkinlik yeniden kurulunca -----------------------------------------------------------------------------

    /**
     * Döndürme, tema ya da yazı ölçeği etkinliği yeniden kurar: açık gün, o günün kaydırması ve açık katman kalır;
     * yeniden kurulumdan sonra geçmiş günde plan satırına (ya da hikâyedeki saate) dokunmak o günün halkasına gider.
     */
    @Test
    fun yenidenKurulumdaGunKaydirmaKatmanKalirAtlamaDogruSayfaya() {
        val atlamalar = mutableListOf<Pair<LocalDate, Int>>()
        var acikKatman: String? = null
        val yuvalar = KulisYuvalari(
            halka = { b ->
                Box(Modifier.fillMaxWidth().height(348.dp))
                LaunchedEffect(b.atlama) { b.atlama?.let { atlamalar += b.gun.tarih to it.dakika } }
            },
            kocanlar = { Box(Modifier.fillMaxWidth().height(900.dp)) },
            planVeGercek = { b ->
                androidx.compose.foundation.layout.Column {
                    Box(Modifier.fillMaxWidth().height(60.dp).testTag("satir").clickable { b.anaAtla(600) })
                    Box(Modifier.fillMaxWidth().height(60.dp).testTag("katman").clickable { b.katmanAc("deneme") })
                }
            },
            ustKatman = { u -> SideEffect { acikKatman = u.acikKatman } },
        )
        val k = kaynak()
        val sinayici = StateRestorationTester(kural)
        sinayici.setContent { Icerik(k, yuvalar, giris = false, arkaPlan = EmptyCoroutineContext) }
        kural.waitForIdle()
        val n = gunSayisi()
        duneGec()
        kural.onNodeWithContentDescription("Dün, $n günden ${n - 1}.").assertExists()
        kaydir(dun, 700f)
        val once = kaydirma(dun)
        assertTrue(once > 0f)

        sinayici.emulateSavedInstanceStateRestore()
        kural.waitForIdle()
        kural.onNodeWithContentDescription("Dün, $n günden ${n - 1}.").assertExists()
        assertEquals("kaydırma yerinde kalmalı", once, kaydirma(dun))

        kural.onNode(hasTestTag("satir") and gunde(dun)).performScrollTo().performClick()
        kural.waitForIdle()
        assertEquals("atlama dünün halkasına gitmeli", listOf(dun to 600), atlamalar)

        kural.onNode(hasTestTag("katman") and gunde(dun)).performScrollTo().performClick()
        kural.waitForIdle()
        assertEquals("deneme", acikKatman)
        sinayici.emulateSavedInstanceStateRestore()
        kural.waitForIdle()
        assertEquals("açık katman kalmalı", "deneme", acikKatman)
    }

    // ---- 7: giriş hareketi bugüne dönüşte yeniden oynamaz ---------------------------------------------------------

    @Test
    fun ikiGunGeriGidipDonunceGirisYenidenOynamaz() {
        val girisler = mutableListOf<Triple<LocalDate, Boolean, Long>>()
        val yuvalar = KulisYuvalari(
            halka = { b ->
                DisposableEffect(Unit) {
                    girisler += Triple(b.gun.tarih, b.girisOynasin, b.girisSaati())
                    onDispose { }
                }
                Box(Modifier.fillMaxWidth().height(348.dp))
            },
        )
        kur(yuvalar = yuvalar, giris = true)
        assertTrue(girisler.first { it.first == bugun }.second)
        val n = gunSayisi()
        repeat(2) { duneGec() }
        kural.onNodeWithContentDescription("$n günden ${n - 2}.", substring = true).assertExists()
        girisler.clear()
        repeat(2) {
            kural.onRoot().performTouchInput { swipe(Offset(width * 0.85f, height * 0.2f), Offset(width * 0.05f, height * 0.2f), durationMillis = 200) }
            kural.waitForIdle()
        }
        kural.onNodeWithContentDescription("Bugün, $n günden $n.").assertExists()
        val donus = girisler.last { it.first == bugun }
        assertFalse("bugüne dönüşte giriş yeniden oynamamalı", donus.second)
        assertTrue("giriş saati sonda olmalı: ${donus.third}", donus.third >= GIRIS_SONU_MS)
    }

    // ---- 13: veri giriş hareketinin ortasında gelir ---------------------------------------------------------------

    /** Giriş oynarken Kulis yeniden okunur (toplama bitti): sayfa yeniden kurulmaz, giriş saati kaldığı yerden sürer. */
    @Test
    fun veriGirisinOrtasindaGelinceGirisBastanBaslamaz() {
        val kurulus = AtomicInteger()
        val saatler = mutableListOf<Long>()
        var girisOynuyor = false
        var bolumKapisi: KaynakKapisi? = null
        // Art arda okumalar başka veri getirir (seriler bir var bir yok): sayfalar her okumada gerçekten değişir.
        val k = SayanKaynak(kaynak(), degistir = { o, kacinci -> if (kacinci % 2 == 0) o.copy(seriler = emptyList()) else o })
        val yuvalar = varsayilanKulisYuvalari().let { v ->
            v.copy(
                halka = { b ->
                    if (b.gun.bugunMu) {
                        DisposableEffect(Unit) {
                            kurulus.incrementAndGet()
                            onDispose { }
                        }
                        SideEffect {
                            girisOynuyor = b.girisOynasin
                            saatler += b.girisSaati()
                        }
                    }
                    v.halka!!(b)
                },
                kaynaklar = { b ->
                    bolumKapisi = LocalKaynakKapisi.current
                    v.kaynaklar!!(b)
                },
            )
        }
        kural.mainClock.autoAdvance = false
        kural.setContent { Icerik(k, yuvalar, giris = true, arkaPlan = EmptyCoroutineContext) }
        kural.mainClock.advanceTimeBy(600)
        assertEquals(1, kurulus.get())
        assertTrue(girisOynuyor)
        val okuma = k.ozetSayisi.get()
        kural.runOnUiThread { bolumKapisi!!.kulisiYenile() }
        kural.mainClock.advanceTimeBy(600)
        kural.mainClock.advanceTimeByFrame()
        assertTrue("yeniden okunmalı", k.ozetSayisi.get() > okuma)
        assertEquals("bugünün sayfası yeniden kurulmamalı", 1, kurulus.get())
        assertTrue("giriş sürmeli", girisOynuyor)
        var sonSaat = 0L
        kural.runOnIdle { sonSaat = saatler.last() }
        assertTrue("giriş saati sürmeli (baştan başlamadan, sona atlamadan): $sonSaat", sonSaat in 900..2_000)
        kural.mainClock.advanceTimeBy(3_000)
        kural.onNode(hasTestTag(HALKA) and bugunde).assertExists()
    }
}
