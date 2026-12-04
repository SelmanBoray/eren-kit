package dev.eren.ajanda.ekran.sahne.kulis

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.semantics.Role
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.Stable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.eren.ajanda.ekran.sahne.kagit.YuvarlakDugme
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaEsleyici
import dev.eren.ajanda.ekran.sahne.kulis.kadro.KadroVurgusu
import dev.eren.ajanda.ekran.sahne.kulis.kadro.LocalKadroVurgusu
import dev.eren.ajanda.ekran.sahne.tema.kagit
import dev.eren.ajanda.ekran.sahne.tema.kulisRenk
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.Simgeler
import dev.eren.ajanda.gozlem.Kaynak
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.roundToInt

/** İskeletin ölçüleri (KULIS.md §5.1). */
internal object KulisOlcu {
    /** Kapak yüksekliği (durum çubuğu payı üstüne eklenir). */
    val KAPAK = 300.dp

    /** Kâğıdın (yırtık kenarıyla) kapağın içinde başladığı yer: kâğıt kapağa 60 dp biner. */
    val KAGIT_BASI = 240.dp

    /** Yırtık kenarın yüksekliği. */
    val YIRTIK = 48.dp

    /** Kâğıdın yan boşluğu (defter kenar payı; Sahne'nin 16'sı değil). */
    val KENAR = 20.dp
    val BOLUM_ARASI = 40.dp
    val UST_CUBUK = 56.dp

    /** Kâğıdın düz kısmının (yırtığın dişleri bittikten sonra) yaklaşık başı, kâğıt başından. */
    val KAGIT_DUZ = 22.dp

    /** Hikâyenin en çok genişliği: 34 em (`hikaye` 17 sp). */
    val HIKAYE_EN = (17 * 34).sp
}

/** Sayfanın içindeki yuvaların yerleri (kaydırma hedefleri: halka §8.4, kaynaklar §5.1). */
@Stable
internal class SayfaIzleyici(val kaydirma: ScrollState) {
    var icerik: LayoutCoordinates? = null
    var gorunurPx: Int = 0
    val yerler = HashMap<String, Pair<Float, Float>>()

    fun Modifier.yer(ad: String): Modifier = onGloballyPositioned { c ->
        val k = icerik
        if (k != null && k.isAttached && c.isAttached) yerler[ad] = k.localPositionOf(c, Offset.Zero).y to c.size.height.toFloat()
    }

    /** Yerin ortası görünür alanın ortasına gelecek kaydırma; yer yoksa `null`. */
    fun ortala(ad: String): Int? = yerler[ad]?.let { (y, h) -> (y + h / 2f - gorunurPx / 2f).roundToInt().coerceIn(0, kaydirma.maxValue) }

    /** Yerin başı üst çubuğun altına gelecek kaydırma; yer yoksa en alt. */
    fun basa(ad: String, ustPx: Int): Int = yerler[ad]?.let { (y, _) -> (y.roundToInt() - ustPx).coerceIn(0, kaydirma.maxValue) } ?: kaydirma.maxValue

    companion object {
        const val HALKA = "halka"
        const val KAYNAKLAR = "kaynaklar"
    }
}

/**
 * Kapak + yırtık kenarlı kâğıt + kaydırma (§5.1). Kapak görseli paralaksla ([kaydirma] × 0,5) ve girişte 1,08'den
 * 1'e (§8.2, 180. ms, `yumusak` 900) iner. Kâğıt en az ekranın kalanını doldurur.
 */
@Composable
internal fun KagitSayfa(
    tarih: LocalDate,
    izleyici: SayfaIzleyici,
    saat: () -> Float,
    modifier: Modifier = Modifier,
    icerik: @Composable ColumnScope.() -> Unit,
) {
    val ust = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val alt = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val kaydirma = izleyici.kaydirma
    BoxWithConstraints(modifier.fillMaxSize().clipToBounds()) {
        val yukseklik = maxHeight
        izleyici.gorunurPx = constraints.maxHeight
        Box(
            Modifier
                .fillMaxWidth()
                .height(ust + KulisOlcu.KAPAK)
                .graphicsLayer {
                    translationY = -kaydirma.value * 0.5f
                    val p = SahneHareket.YUMUSAK.transform(((saat() - 180f) / 900f).coerceIn(0f, 1f))
                    val s = 1.08f - 0.08f * p
                    scaleX = s
                    scaleY = s
                },
        ) { KapakGorseli(tarih) }
        Column(
            Modifier
                .fillMaxSize()
                .testTag(kagitEtiketi(tarih))
                .verticalScroll(kaydirma)
                .onGloballyPositioned { izleyici.icerik = it },
        ) {
            Spacer(Modifier.height(ust + KulisOlcu.KAGIT_BASI))
            YirtikKenar(Modifier.fillMaxWidth().height(KulisOlcu.YIRTIK))
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = (yukseklik - ust - KulisOlcu.KAGIT_BASI - KulisOlcu.YIRTIK).coerceAtLeast(0.dp))
                    .kagitDokusu()
                    .padding(horizontal = KulisOlcu.KENAR)
                    .padding(top = 2.dp, bottom = alt + 48.dp),
                content = icerik,
            )
        }
    }
}

/** Günün kaydırılan kâğıdının test etiketi. */
fun kagitEtiketi(tarih: LocalDate): String = "kulis_kagit_$tarih"

/**
 * Kâğıt üst çubuğa değdi mi (§5.1: zemin kâğıda, yazı mürekkebe döner). Kaydırma değeri bileşimde okunmaz (iskelet her
 * pikselde yeniden bileşirdi): yalnız eşik aşılınca haber verir.
 */
@Composable
internal fun kagittaMi(kaydirma: ScrollState): Boolean {
    val esik = with(LocalDensity.current) { (KulisOlcu.KAGIT_BASI + KulisOlcu.KAGIT_DUZ - KulisOlcu.UST_CUBUK).toPx() }
    val kagitta by remember(kaydirma, esik) { derivedStateOf { kaydirma.value >= esik } }
    return kagitta
}

/** Günlerin kaydırması etkinlik yeniden kurulunca da (döndürme, tema, yazı ölçeği) kalır: gün ve piksel çiftleri. */
private val IzleyiciSaklayici = Saver<HashMap<LocalDate, SayfaIzleyici>, LongArray>(
    save = { m ->
        val d = LongArray(m.size * 2)
        var i = 0
        for ((gun, iz) in m) {
            d[i++] = gun.toEpochDay()
            d[i++] = iz.kaydirma.value.toLong()
        }
        d
    },
    restore = { d ->
        HashMap<LocalDate, SayfaIzleyici>().apply {
            for (i in 0 until d.size - 1 step 2) put(LocalDate.ofEpochDay(d[i]), SayfaIzleyici(ScrollState(d[i + 1].toInt())))
        }
    },
)

/** Girişi oynamayan sayfanın saati: hep sonda. */
private val GIRIS_BITMIS: () -> Float = { GIRIS_SONU_MS.toFloat() }

/** Tek sayfalık Kulis (yükleniyor, hata): pager yok, üst çubuk var. */
@Composable
internal fun TekSayfa(
    tarih: LocalDate,
    bugun: LocalDate,
    onKapat: () -> Unit,
    saat: () -> Float,
    onKagitta: (Boolean) -> Unit,
    icerik: @Composable ColumnScope.() -> Unit,
) {
    val kaydirma = rememberScrollState()
    val izleyici = remember(kaydirma) { SayfaIzleyici(kaydirma) }
    val kagitta = kagittaMi(kaydirma)
    LaunchedEffect(kagitta) { onKagitta(kagitta) }
    Box(Modifier.fillMaxSize()) {
        KagitSayfa(tarih, izleyici, saat) {
            TarihSatiri(tarih)
            Spacer(Modifier.height(12.dp))
            icerik()
        }
        val ad = KulisMetin.ustGunAdi(tarih, bugun)
        UstCubuk(ad, ad, kagitta, onKapat, onKaynaklar = null)
    }
}

/**
 * Verisi gelmiş Kulis: günler arası yatay pager (en sağda bugün; §5.1), sayfa başına kâğıt, üstte yüzen çubuk.
 * Gün değişince yeni sayfanın kâğıdı ±1,2°'den oturur ve telefon bir kez tıklar (§8.8; azaltılmışta dönme yok).
 */
@Composable
internal fun KulisSayfalariGorunumu(
    sayfalar: KulisSayfalari,
    baslangic: LocalDate?,
    yuvalar: KulisYuvalari,
    onKapat: () -> Unit,
    girisOynasin: Boolean,
    saat: () -> Float,
    onKagitta: (Boolean) -> Unit,
    izinIste: ((Kaynak) -> Unit)? = null,
) {
    // Kadro ile halkanın paylaştığı seçim: her Kulis açılışına kendi tutucusu (süreç boyu tek tutucu değil).
    val kadroVurgusu = remember { KadroVurgusu() }
    CompositionLocalProvider(LocalKadroVurgusu provides kadroVurgusu) {
        KulisSayfalariIcerigi(sayfalar, baslangic, yuvalar, onKapat, girisOynasin, saat, onKagitta, izinIste, kadroVurgusu)
    }
}

@Composable
private fun KulisSayfalariIcerigi(
    sayfalar: KulisSayfalari,
    baslangic: LocalDate?,
    yuvalar: KulisYuvalari,
    onKapat: () -> Unit,
    girisOynasin: Boolean,
    saat: () -> Float,
    onKagitta: (Boolean) -> Unit,
    izinIste: ((Kaynak) -> Unit)?,
    kadroVurgusu: KadroVurgusu,
) {
    val hareket = Sahne.hareket
    val ilk = remember(sayfalar) { sayfalar.sayfa(baslangic) }
    val pager = rememberPagerState(initialPage = ilk) { sayfalar.gunler.size }
    // Sayfaların kaydırması güne bağlıdır (sıraya değil): Kulis açıkken yeniden okununca (izin geldi, geçmiş silindi,
    // gece yarısı) gün sayısı değişir; açık günün kaydırması yerinde kalır.
    val izleyiciler = rememberSaveable(saver = IzleyiciSaklayici) { HashMap<LocalDate, SayfaIzleyici>() }
    fun izleyici(sayfa: Int): SayfaIzleyici {
        val tarih = sayfalar.gunler[sayfa.coerceIn(0, sayfalar.gunler.lastIndex)].tarih
        return izleyiciler.getOrPut(tarih) { SayfaIzleyici(ScrollState(0)) }
    }
    val kapsam = rememberCoroutineScope()
    val titresim = LocalHapticFeedback.current
    var atlama by remember { mutableStateOf<AnAtlama?>(null) }
    var atlamaSirasi by remember { mutableIntStateOf(0) }
    // Açık katman (afiş) etkinlik yeniden kurulunca da açık kalır.
    var acikKatman by rememberSaveable { mutableStateOf<String?>(null) }
    val oturma = remember { Animatable(0f) }
    // Oturan sayfa pager'dan başlar (açılış sayfasından değil): etkinlik yeniden kurulunca pager geçmiş güne döner ve
    // atlama o günün halkasına gitmelidir.
    var oturan by remember { mutableIntStateOf(pager.currentPage) }
    // Gün bir kez değişti: giriş hareketi (süpürme, sayma, yazılış) yalnız ilk girişte oynar (§8.8). İki gün uzaklaşıp
    // dönünce sayfa bileşimden atılmış ve yeniden kurulmuştur; giriş yine de baştan oynamaz.
    var girisBitti by rememberSaveable { mutableStateOf(false) }
    val ustPx = with(LocalDensity.current) { (WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + KulisOlcu.UST_CUBUK).roundToPx() }

    val gunler by rememberUpdatedState(sayfalar.gunler)
    LaunchedEffect(pager) {
        var onceki = pager.settledPage
        var oncekiGun = gunler.getOrNull(onceki)?.tarih
        snapshotFlow { pager.settledPage }.drop(1).collect { s ->
            if (s == onceki) return@collect
            val yon = if (s > onceki) 1f else -1f
            val gun = gunler.getOrNull(s)?.tarih
            val ayniGun = gun == oncekiGun
            onceki = s
            oncekiGun = gun
            oturan = s
            // Veri yenilenince sayfalar kayar (öne günler eklenir ya da silinir) ama açık gün aynıdır: gün değişmedi,
            // kâğıt oturmaz, telefon tıklamaz.
            if (ayniGun) return@collect
            girisBitti = true
            atlama = null
            titresim.performHapticFeedback(HapticFeedbackType.SegmentTick)
            if (hareket.uzamsal) {
                oturma.snapTo(1.2f * yon)
                oturma.animateTo(0f, hareket.kagit())
            }
        }
    }

    // Sayfa sayısı azaldıysa pager ilk ölçümde düzelir; o ana dek sıra sınırda tutulur.
    val sayfaNo = pager.currentPage.coerceIn(0, sayfalar.gunler.lastIndex)
    val suankiIz = izleyici(sayfaNo)
    val kagitta = kagittaMi(suankiIz.kaydirma)
    LaunchedEffect(kagitta) { onKagitta(kagitta) }

    fun halkayaAt(sayfa: Int, dk: Int) {
        kapsam.launch {
            val iz = izleyici(sayfa)
            iz.ortala(SayfaIzleyici.HALKA)?.let { hedef ->
                val goreli = (hedef - iz.kaydirma.value)
                // Halka zaten görünürse kaydırma yok (§8.4: "görünür değilse önce …").
                val gorunur = iz.yerler[SayfaIzleyici.HALKA]?.let { (y, h) -> y >= iz.kaydirma.value + ustPx && y + h <= iz.kaydirma.value + iz.gorunurPx } ?: true
                if (!gorunur && goreli != 0) {
                    if (hareket.uzamsal) iz.kaydirma.animateScrollTo(hedef, tween(420, easing = SahneHareket.YUMUSAK)) else iz.kaydirma.scrollTo(hedef)
                }
            }
            atlamaSirasi++
            atlama = AnAtlama(dk, atlamaSirasi)
        }
    }

    /** [izinIcin]: bölümlerin "İzin ver"i (üst çubuğun "Kaynaklar"ı değil). */
    fun kaynaklaraGit(sayfa: Int, izinIcin: Boolean = false) {
        val iz = izleyici(sayfa)
        // Kaynaklar bölümü yoksa (bağlanmamış) "İzin ver" doğrudan telefon kullanımı iznini ister: ölü düğme olmasın.
        if (izinIcin && yuvalar.kaynaklar == null && izinIste != null) {
            izinIste(Kaynak.EKRAN)
            return
        }
        kapsam.launch {
            val hedef = iz.basa(SayfaIzleyici.KAYNAKLAR, ustPx)
            if (hareket.uzamsal) iz.kaydirma.animateScrollTo(hedef, tween(520, easing = SahneHareket.YUMUSAK)) else iz.kaydirma.scrollTo(hedef)
        }
    }

    KatmanGeriIsleyicisi(acikKatman != null) { acikKatman = null }

    // Yuvaların bağlamı sayfa başına bir kez kurulur ve yalnız verisi değişince yenilenir (iskelet yeniden bileşse de
    // bölümler aynı bağlamı görür, atlanır). İskeletin işleri bu yüzden değişmeyen sarmalayıcılardan geçer.
    val halkayaAtSon by rememberUpdatedState<(Int, Int) -> Unit> { sayfa, dk -> halkayaAt(sayfa, dk) }
    val kaynaklaraGitSon by rememberUpdatedState<(Int) -> Unit> { sayfa -> kaynaklaraGit(sayfa, izinIcin = true) }
    val saatSon by rememberUpdatedState(saat)
    val katmanAc = remember { { anahtar: String -> acikKatman = anahtar } }
    val katmanKapat = remember { { acikKatman = null } }

    // Tam ekran katman (afiş) açıkken alttaki Kulis ekran okuyucudan gizlenir (§12): odak katmanda kalır, alttaki
    // sayfa okunmaz. Kapanış hareketi sürerken içerik çoktan geri gelmiştir (katman o sırada kendini gizler).
    val katmanAcik = acikKatman != null && yuvalar.ustKatman != null
    val gorunenGun = sayfalar.gunler[sayfaNo]
    // Komşu günlerin kapağı sayfaları kurulmadan önce arka planda çözülür (yeni hafta gününe ilk geçiş takılmasın).
    KapaklariIsit(remember(sayfalar.gunler, sayfaNo) { listOfNotNull(gorunenGun, sayfalar.gunler.getOrNull(sayfaNo - 1), sayfalar.gunler.getOrNull(sayfaNo + 1)).map { it.tarih } })
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().then(if (katmanAcik) Modifier.clearAndSetSemantics { } else Modifier)) {
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 1,
                key = { sayfalar.gunler.getOrNull(it)?.tarih?.toEpochDay() ?: it },
            ) { i ->
                val gun = sayfalar.gunler.getOrNull(i) ?: return@HorizontalPager
                // Giriş yalnız Kulis'in açıldığı sayfada ve gün hiç değişmemişken.
                val girisSayfasi = i == ilk && !girisBitti
                val giris = girisOynasin && girisSayfasi
                val atlamaBu = if (i == oturan) atlama else null
                val baglam = remember(gun, sayfalar, giris, girisSayfasi, atlamaBu, i) {
                    KulisYuvaBaglami(
                        gun = gun,
                        sayfalar = sayfalar,
                        girisOynasin = giris,
                        girisSaati = if (girisSayfasi) ({ saatSon().toLong() }) else ({ Long.MAX_VALUE }),
                        atlama = atlamaBu,
                        anaAtla = { dk -> halkayaAtSon(i, dk) },
                        kaynaklaraGit = { kaynaklaraGitSon(i) },
                        katmanAc = katmanAc,
                    )
                }
                KulisGunSayfasi(
                    gun = gun,
                    sayfalar = sayfalar,
                    izleyici = izleyici(i),
                    yuvalar = yuvalar,
                    baglam = baglam,
                    saat = if (girisSayfasi) saat else GIRIS_BITMIS,
                    modifier = Modifier.graphicsLayer {
                        rotationZ = if (i == oturan) oturma.value else 0f
                        transformOrigin = TransformOrigin.Center
                    },
                )
            }
            val ad = KulisMetin.ustGunAdi(gorunenGun.tarih, sayfalar.bugun.tarih)
            UstCubuk(
                gunAdi = ad,
                durum = KulisMetin.sayfaDurumu(ad, sayfaNo + 1, sayfalar.gunler.size),
                kagitta = kagitta,
                onKapat = onKapat,
                onKaynaklar = { kaynaklaraGit(sayfaNo) },
            )
            // Kadrodan seçilen uygulama halkada görünür; halka ekranda değilse üstte küçük bir pusula söyler (§5.7).
            KadroPusulasi(
                gun = gorunenGun,
                izleyici = suankiIz,
                ustPx = ustPx,
                vurgu = kadroVurgusu,
                onHalkaya = {
                    val iz = suankiIz
                    kapsam.launch {
                        val hedef = iz.ortala(SayfaIzleyici.HALKA) ?: return@launch
                        if (hareket.uzamsal) iz.kaydirma.animateScrollTo(hedef, tween(420, easing = SahneHareket.YUMUSAK)) else iz.kaydirma.scrollTo(hedef)
                    }
                },
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
        yuvalar.ustKatman?.let { ustKatman ->
            val ust = remember(gorunenGun, sayfalar, acikKatman) {
                KulisUstBaglami(gorunenGun, sayfalar, acikKatman, katmanKapat, kaynaklaraGit = { katmanKapat(); kaynaklaraGit(sayfaNo) })
            }
            ustKatman(ust)
        }
    }
}

/**
 * Kadro vurgusunun pusulası: kadrodan bir uygulama seçiliyken halka ekranın dışındaysa üst çubuğun altında eğik bir
 * kâğıt etiket belirir: mini halkada yalnız o uygulamanın dilimleri renkli, yanında "Halkada yalnız {uygulama}".
 * Dokununca sayfa halkaya kayar (halkada seçim tam renkte görünür). Halka göründükçe ya da seçim kalkınca etiket
 * yukarı çekilir. Sayfa kendiliğinden kaymaz (belge kaydırmayı istemiyor); kullanıcı ne olduğunu yerinde görür.
 */
@Composable
private fun KadroPusulasi(
    gun: KulisGunu,
    izleyici: SayfaIzleyici,
    ustPx: Int,
    vurgu: KadroVurgusu,
    onHalkaya: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hareket = Sahne.hareket
    val r = Sahne.kulisRenk
    val y = Sahne.kulisYazi
    val satir = vurgu.paket(gun.tarih)?.let { p -> gun.kadro.firstOrNull { it.paket == p } }
    val halkaDisarida by remember(izleyici, ustPx) {
        derivedStateOf {
            val k = izleyici.kaydirma.value
            val (yer, boy) = izleyici.yerler[SayfaIzleyici.HALKA] ?: return@derivedStateOf false
            yer + boy * 0.6f < k + ustPx || yer + boy * 0.4f > k + izleyici.gorunurPx
        }
    }
    var son by remember { mutableStateOf(satir) }
    if (satir != null) son = satir
    val halka = remember(gun.gorunum) { HalkaEsleyici.esle(gun.gorunum) }
    val ust = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    AnimatedVisibility(
        visible = satir != null && halkaDisarida,
        modifier = modifier.padding(top = ust + KulisOlcu.UST_CUBUK + 4.dp),
        enter = fadeIn(hareket.solma(200)) + if (hareket.uzamsal) slideInVertically(hareket.kagit()) { -it } else fadeIn(hareket.solma()),
        exit = fadeOut(hareket.solma(160)) + if (hareket.uzamsal) slideOutVertically(hareket.oturma()) { -it } else fadeOut(hareket.solma()),
    ) {
        val s = son ?: return@AnimatedVisibility
        val metin = KulisMetin.halkadaYalniz(s.ad)
        KagitKart(
            Modifier
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClickLabel = KulisMetin.HALKAYA_GIT, onClick = onHalkaya)
                .semantics(mergeDescendants = true) {}
                .testTag(KADRO_PUSULASI),
            egim = -1.2f,
        ) {
            Row(Modifier.padding(start = 8.dp, end = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                MiniHalka(halka, Modifier.size(34.dp), vurguluPaket = s.paket, kalinlik = 5.dp)
                Spacer(Modifier.width(10.dp))
                Column {
                    Metin(metin, stil = y.elNotuKucuk, renk = r.murekkep, satirSiniri = 1, enKucukOran = 0.8f)
                    Metin(KulisMetin.HALKAYA_GIT, stil = y.kucuk, renk = r.kursun, satirSiniri = 1)
                }
            }
        }
    }
}

/** Kadro vurgusunun pusulasının test etiketi. */
const val KADRO_PUSULASI = "kulis_kadro_pusulasi"

/** Bir günün kâğıdı: baş, hikâye ve bölüm yuvaları (§5.1 sırası). */
@Composable
private fun KulisGunSayfasi(
    gun: KulisGunu,
    sayfalar: KulisSayfalari,
    izleyici: SayfaIzleyici,
    yuvalar: KulisYuvalari,
    baglam: KulisYuvaBaglami,
    saat: () -> Float,
    modifier: Modifier = Modifier,
) {
    val izinYok = gun.durum == GunDurumu.IZIN_YOK
    val anaAtla by rememberUpdatedState(baglam.anaAtla)
    KagitSayfa(gun.tarih, izleyici, saat, modifier) {
        Bas(gun, saat)
        if (gun.hikaye.paragraflar.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            HikayeMetni(
                gun.hikaye,
                onDeger = { anaAtla(it) },
                modifier = Modifier.widthIn(max = with(LocalDensity.current) { KulisOlcu.HIKAYE_EN.toDp() }),
                girisSaati = saat,
            )
        }
        gun.kenarNotu?.let {
            Spacer(Modifier.height(8.dp))
            KenarNotuYazisi(it)
        }
        val afis = sayfalar.afis
        if (afis?.ustte == true) yuvalar.afisKarti?.let { y -> BolumYeri(KulisYuvaAdi.AFIS) { y(baglam) } }
        with(izleyici) {
            BolumYeri(KulisYuvaAdi.HALKA, Modifier.yer(SayfaIzleyici.HALKA)) {
                // İzin yokken not halkanın alt yarısına biner (§6): halka bunu kendisi yapar (izin gelince notu
                // düşürebilsin diye, §8.3). Halka yuvası yoksa yerinde yalnız not.
                val halka = yuvalar.halka
                if (halka != null) halka(baglam) else if (izinYok) IzinNotu(onIzinVer = baglam.kaynaklaraGit)
            }
        }
        yuvalar.kocanlar?.let { y -> BolumYeri(KulisYuvaAdi.KOCANLAR) { y(baglam) } }
        yuvalar.planVeGercek?.let { y -> BolumYeri(KulisYuvaAdi.PLAN_VE_GERCEK) { y(baglam) } }
        yuvalar.kadro?.let { y ->
            BolumYeri(KulisYuvaAdi.KADRO) {
                if (izinYok) {
                    KulisBolumu(KulisMetin.KADRO) { IzinNotu(onIzinVer = baglam.kaynaklaraGit, metin = KulisMetin.KADRO_IZIN_NOTU) }
                } else {
                    y(baglam)
                }
            }
        }
        // Repertuvar: çalan medya yokken hiçbir şey çizmez (yer de kaplamaz).
        yuvalar.repertuvar?.let { y -> BolumYeri(KulisYuvaAdi.REPERTUVAR) { y(baglam) } }
        // Bilgisayarda siteler ve aramalar: kendi yuvası, Repertuvar'ın altında (o yuvayı paylaşmaz).
        yuvalar.pcSiteleri?.let { y -> BolumYeri(KulisYuvaAdi.PC_SITELERI) { y(baglam) } }
        val ogrenme = sayfalar.ogrenme
        if (ogrenme != null) {
            BolumYeri(KulisYuvaAdi.OGRENIYOR) { OgreniyorKarti(ogrenme) }
        } else {
            yuvalar.suflorunNotlari?.let { y -> BolumYeri(KulisYuvaAdi.SUFLORUN_NOTLARI) { y(baglam) } }
        }
        yuvalar.ezber?.let { y -> BolumYeri(KulisYuvaAdi.EZBER) { y(baglam) } }
        yuvalar.rekorlar?.let { y -> BolumYeri(KulisYuvaAdi.REKORLAR) { y(baglam) } }
        if (afis != null && !afis.ustte) yuvalar.afisKarti?.let { y -> BolumYeri(KulisYuvaAdi.AFIS) { y(baglam) } }
        yuvalar.kaynaklar?.let { y -> with(izleyici) { BolumYeri(KulisYuvaAdi.KAYNAKLAR, Modifier.yer(SayfaIzleyici.KAYNAKLAR)) { y(baglam) } } }
    }
}

/**
 * Baş (§5.2): tarih satırı, 6 dp altında günün başlık cümlesi (en çok 3 satır), bugünse ve 19:00'dan önceyse "Gün
 * sürüyor" notu (başlık günün sürdüğünü zaten söylüyorsa yalnız defter cümlesi, [KulisMetin.gunSuruyorNotu]). Girişte başlık 260. ms'de belirir ve 8 dp yükselir (`yumusak` 360).
 */
@Composable
private fun Bas(gun: KulisGunu, saat: () -> Float) {
    val r = Sahne.kulisRenk
    val y = Sahne.kulisYazi
    val sekiz = with(LocalDensity.current) { 8.dp.toPx() }
    TarihSatiri(gun.tarih)
    Spacer(Modifier.height(6.dp))
    Metin(
        gun.baslik,
        Modifier
            .fillMaxWidth()
            .semantics { heading() }
            .graphicsLayer {
                val p = SahneHareket.YUMUSAK.transform(((saat() - 260f) / 360f).coerceIn(0f, 1f))
                alpha = p
                translationY = sekiz * (1f - p)
            },
        stil = y.kulisGun,
        renk = r.murekkep,
        satirSiniri = 3,
    )
    if (gun.gunSuruyor) {
        Spacer(Modifier.height(8.dp))
        Metin(KulisMetin.gunSuruyorNotu(gun.baslik), stil = y.govde, renk = r.kursun)
    }
}

/** "Salı, 24 Kasım" (`etiket` 500, kurşun). */
@Composable
internal fun TarihSatiri(tarih: LocalDate) {
    Metin(
        KulisMetin.tarihSatiri(tarih),
        stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight(500)),
        renk = Sahne.kulisRenk.kursun,
    )
}

/** Sayfadaki bölüm yuvalarının adları ([kulisYuvaEtiketi]; testler yuvaların sınırlarını bununla bulur). */
object KulisYuvaAdi {
    const val AFIS = "afis"
    const val HALKA = "halka"
    const val KOCANLAR = "kocanlar"
    const val PLAN_VE_GERCEK = "plan"
    const val KADRO = "kadro"
    const val REPERTUVAR = "repertuvar"
    const val PC_SITELERI = "pc_siteleri"
    const val OGRENIYOR = "ogreniyor"
    const val SUFLORUN_NOTLARI = "notlar"
    const val EZBER = "ezber"
    const val REKORLAR = "rekorlar"
    const val KAYNAKLAR = "kaynaklar"
}

/** Bir bölüm yuvasının test etiketi. */
fun kulisYuvaEtiketi(ad: String): String = "kulis_yuva_$ad"

/**
 * Bölümün yeri: bölüm bir şey çizdiyse önüne 40 dp koyar (§5.1); çizmediyse yer kaplamaz (boş bölüm başlığı yok).
 * Yuva birden çok kök çizerse (ör. iki bölüm art arda) üst üste değil alt alta dizilir, aralarında yine 40 dp: hiçbir
 * yuvanın içi başka bir parçanın üstüne binmez.
 */
@Composable
private fun BolumYeri(ad: String, modifier: Modifier = Modifier, icerik: @Composable () -> Unit) {
    Layout(icerik, modifier.testTag(kulisYuvaEtiketi(ad))) { olculer, k ->
        val bosluk = KulisOlcu.BOLUM_ARASI.roundToPx()
        val parcalar = olculer.map { it.measure(k.copy(minHeight = 0)) }
        val w = maxOf(k.minWidth, parcalar.maxOfOrNull { it.width } ?: 0)
        // Yüksekliği sıfır olan parça boşluk almaz (yer kaplamaz) ama yine yerleştirilir.
        val h = parcalar.sumOf { if (it.height > 0) it.height + bosluk else 0 }
        layout(w, h) {
            var y = 0
            for (p in parcalar) {
                if (p.height > 0) y += bosluk
                p.place(0, y)
                y += p.height
            }
        }
    }
}

/**
 * Üst çubuk (§5.1): solda "Kapat" (aşağı ok), ortada gün adı, sağda "Kaynaklar". Kapak üstündeyken saydam, yazı beyaz
 * ve gölgeli; kâğıt değince zemin kâğıt, yazı mürekkep (`solma` 240). TalkBack'te ilk sırada; gün adı pager durumunu
 * okur ("Bugün, 14 günden 14.").
 */
@Composable
internal fun UstCubuk(
    gunAdi: String,
    durum: String,
    kagitta: Boolean,
    onKapat: () -> Unit,
    onKaynaklar: (() -> Unit)?,
) {
    val r = Sahne.kulisRenk
    val hareket = Sahne.hareket
    val zemin by animateFloatAsState(if (kagitta) 1f else 0f, hareket.solma(240), label = "cubukZemin")
    val yazi by animateColorAsState(if (kagitta) r.murekkep else Color.White, hareket.solma(240), label = "cubukYazi")
    val golge by animateFloatAsState(if (kagitta) 0f else 1f, hareket.solma(240), label = "cubukGolge")
    val dugmeZemini by animateColorAsState(if (kagitta) Color.Black.copy(alpha = 0f) else Color.Black.copy(alpha = 0.28f), hareket.solma(240), label = "dugmeZemini")
    val yogunluk = LocalDensity.current
    Box(
        Modifier
            .fillMaxWidth()
            .semantics {
                isTraversalGroup = true
                traversalIndex = -1f
            },
    ) {
        // Zemin kâğıdın kendisi: koyu temada doku kâğıdı biraz açar, düz renk alttaki kâğıtla eşleşmez.
        Box(Modifier.matchParentSize().graphicsLayer { alpha = zemin }.kagitDokusu())
        Row(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .height(KulisOlcu.UST_CUBUK)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            YuvarlakDugme(Simgeler.Asagi, aciklama = KulisMetin.KAPAT, onClick = onKapat, zemin = dugmeZemini, renk = yazi, boyut = 40.dp)
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Metin(
                    gunAdi,
                    Modifier.semantics { contentDescription = durum },
                    stil = Sahne.yazi.etiket.copy(
                        fontWeight = FontWeight(600),
                        textAlign = TextAlign.Center,
                        shadow = Shadow(Color.Black.copy(alpha = 0.4f * golge), Offset(0f, with(yogunluk) { 1.dp.toPx() }), with(yogunluk) { 3.dp.toPx() }),
                    ),
                    renk = yazi,
                    satirSiniri = 1,
                )
            }
            if (onKaynaklar != null) {
                YuvarlakDugme(Simgeler.Gun, aciklama = KulisMetin.KAYNAKLAR, onClick = onKaynaklar, zemin = dugmeZemini, renk = yazi, boyut = 40.dp)
            } else {
                Spacer(Modifier.widthIn(min = 48.dp))
            }
        }
    }
}
