package dev.eren.ajanda.ekran.sahne.ekranlar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import dev.eren.ajanda.ekran.sahne.bilesen.kagitGolgesi
import dev.eren.ajanda.ekran.sahne.tema.LocalSahneMetinStili
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ek.DosyaEkDeposu
import dev.eren.ajanda.ek.EkDeposu
import dev.eren.ajanda.ek.EkGorseli
import dev.eren.ajanda.ek.LocalEkDeposu
import dev.eren.ajanda.ekran.sahne.bilesen.HapDugme
import dev.eren.ajanda.ekran.sahne.bilesen.KagitKart
import dev.eren.ajanda.ekran.sahne.bilesen.KagitKose
import dev.eren.ajanda.ekran.sahne.bilesen.KartBasligi
import dev.eren.ajanda.ekran.sahne.bilesen.PlakaDurumu
import dev.eren.ajanda.ekran.sahne.bilesen.SahnePenceresi
import dev.eren.ajanda.ekran.sahne.bilesen.TostAlani
import dev.eren.ajanda.ekran.sahne.bilesen.TostDurumu
import dev.eren.ajanda.ekran.sahne.bilesen.TostKanaliniBagla
import dev.eren.ajanda.ekran.sahne.bilesen.YirtikKenar
import dev.eren.ajanda.ekran.sahne.bilesen.YuvarlakDugme
import dev.eren.ajanda.ekran.sahne.bilesen.ElTiki
import dev.eren.ajanda.ekran.sahne.bilesen.elAltCizgisiYolu
import dev.eren.ajanda.ekran.sahne.bilesen.kagitDokusu
import dev.eren.ajanda.ekran.sahne.bilesen.plakaRenkleri
import dev.eren.ajanda.ekran.sahne.cizim.GravurPlakasi
import dev.eren.ajanda.ekran.sahne.gezinme.LocalHedefKapsami
import dev.eren.ajanda.ekran.sahne.gezinme.paylasilanLevha
import dev.eren.ajanda.ekran.sahne.tema.LevhaRengi
import dev.eren.ajanda.ekran.sahne.tema.LevhaTakimi
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.Simgeler
import dev.eren.ajanda.ekran.sahne.veri.AyrintiDeposu
import dev.eren.ajanda.ekran.sahne.veri.AyrintiDuzeni
import dev.eren.ajanda.ekran.sahne.veri.AyrintiDurumu
import dev.eren.ajanda.ekran.sahne.veri.AyrintiEylemi
import dev.eren.ajanda.ekran.sahne.veri.AyrintiModeli
import dev.eren.ajanda.ekran.sahne.veri.AyrintiOzeti
import dev.eren.ajanda.ekran.sahne.veri.BugunKaydi
import dev.eren.ajanda.ekran.sahne.veri.Gorunus
import dev.eren.ajanda.ekran.sahne.veri.LevhaHali
import dev.eren.ajanda.ekran.sahne.veri.paylasimKimligi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Ayrıntıdaki, form bağlanana dek kapalı duran yollar. Hepsi çekirdeğe v3 alanı yazar ya da koordinatörün henüz
 * bağlanmasını istemediği bir çağrıdır; ekran yalnız tasarımı taşır.
 *
 * - [kapakDegistir]: kapak seçici "Çizim / Fotoğraf" (§5.8). Seçim [AyrintiEkrani]'nin `onKapakSec`'ine gider.
 * - [fotografEkle]: şeridin sonundaki "Fotoğraf ekle" kutusu (§5.9).
 * - [ertelenenAt]: "Bekleyen değişikliği at" (`Cekirdek.ertelenenleriAt(kayitId)`).
 */
@Immutable
data class AyrintiBayraklari(
    val kapakDegistir: Boolean = false,
    val fotografEkle: Boolean = false,
    val ertelenenAt: Boolean = false,
)

/**
 * Kayıt ayrıntısı (SAHNE.md §3.7, §5.6–5.10, §5.14, §8.5): kaydın kapağı (çizimi ya da kapak fotoğrafı), başlık,
 * zaman, durum, ayrıntı metni, fotoğraflar, başlıklı bağlantılar, hatırlatmalar, bölge, kaynak, gönderilemeyen
 * değişiklik, ertelenen işaret ve değişiklik geçmişi; altta Bitti / Bitti, geri al, taslakta Onayla / Vazgeç.
 *
 * - [kayitId] + [ornek]: açılan kayıt ve (tekrarda) örneğin günü. Bütün eylemler bu örneği hedefler; [ornek]
 *   `null` ise tekrarsız kayıt ya da seridir ve seri buradan kapatılamaz (G2).
 * - [depo]: Bugün deposunun ayrıntı kardeşi; `null`: vitrin (yer tutucu örnekler, eylemsiz).
 * - [onizleme]: dokunulan levhanın kaydı; çekirdek okunana dek kapak onunla (aynı renk ve çizim) büyür.
 * - [onDuzenle]: form (`Hedef.Duzenle(id)`). [onRetDuzelt]: ret girdisini düzeltme formu (`Hedef.Duzenle.retDuzelt`).
 * - [bayraklar] ve arkasındaki geri çağrılar: bkz. [AyrintiBayraklari].
 *
 * Silme, iptal ve vazgeçme ayrıntıyı kapatır; tostla geri alınır. "Bitti"de başlığın üstü çizilir ve 520 ms sonra
 * ayrıntı kendiliğinden kapanır (§5.10). Aşağı çekerek (110 dp ya da 600 dp/s) ve geri hareketiyle kapanır (§5.7).
 */
@Composable
fun AyrintiEkrani(
    kayitId: String,
    ornek: LocalDate?,
    onKapat: () -> Unit,
    depo: AyrintiDeposu?,
    modifier: Modifier = Modifier,
    onizleme: AyrintiOzeti? = null,
    onDuzenle: (String) -> Unit = {},
    onRetDuzelt: ((String) -> Unit)? = null,
    bayraklar: AyrintiBayraklari = AyrintiBayraklari(),
    onKapakSec: (ekId: String?) -> Unit = {},
    onFotografEkle: () -> Unit = {},
    onErtelenenAt: () -> Unit = {},
) {
    val ornekMetni = ornek?.toString()
    val onizlemeSon by rememberUpdatedState(onizleme)
    if (depo != null) {
        DisposableEffect(depo, kayitId, ornekMetni) {
            val no = depo.ac(kayitId, ornek, onizlemeSon)
            depo.goruldu()
            // Yalnız bu açılış hâlâ sonuncusuysa gizler: bu ayrıntı çıkarken açılan başka bir ayrıntı görünür kalır.
            onDispose { depo.kapandi(no) }
        }
    }
    val ilk = remember(kayitId, ornekMetni) {
        if (depo == null && onizleme == null) vitrinModeli(kayitId, ornekMetni) else AyrintiModeli.onizlemeden(kayitId, ornekMetni, onizleme)
    }
    val akan = depo?.model?.collectAsState()?.value
    val model = akan?.takeIf { it.kayitId == kayitId && it.ornekTarihi == ornekMetni } ?: ilk

    val tost = remember { TostDurumu() }
    if (depo != null) TostKanaliniBagla(depo.tostKanali, tost)
    val hareket = Sahne.hareket
    val kapsam = rememberCoroutineScope()
    // "Bitti"ye basıldı: başlığın üstü el çizimiyle çizilir (köpük patlamasının yerine; DEFTER.md §7.1).
    var bitiyor by remember(kayitId, ornekMetni) { mutableStateOf(false) }
    val kapatSon by rememberUpdatedState(onKapat)
    // Kapanan işlem bir kez (kapanış hareketi sürerken ikinci dokunuş ikinci kez değiştirmez); kalan işlem bitene dek kilit.
    var kapaniyor by remember(kayitId, ornekMetni) { mutableStateOf(false) }
    var mesgul by remember(kayitId, ornekMetni) { mutableStateOf(false) }
    // Ekran bir kez kapanır: kapanış sürerken ikinci "Kapat", aşağı çekme ya da "Bitti"nin gecikmeli kapanışı
    // ikinci kez kapatmaz (çağıran gezinme alttakini de kapatırdı).
    var kapandi by remember(kayitId, ornekMetni) { mutableStateOf(false) }
    val kapat: () -> Unit = {
        if (!kapandi) {
            kapandi = true
            kapatSon()
        }
    }
    // Gezinmede: çıkmaya başlayınca "Bitti"nin bekleyen kapanışı iptal; çıkmakta olan ayrıntı yeniden açılırsa
    // (aynı katman geri döner, durumu korunur) yeniden kapatılabilir ve eylemleri açılır.
    val hedefKapsami = LocalHedefKapsami.current
    val gorunur = hedefKapsami == null || hedefKapsami.transition.targetState == EnterExitState.Visible
    val bittiKapanisi = remember(kayitId, ornekMetni) { arrayOfNulls<Job>(1) }
    LaunchedEffect(gorunur) {
        if (gorunur) {
            kapandi = false
            kapaniyor = false
        } else {
            bittiKapanisi[0]?.cancel()
        }
    }

    fun kapanarak(is_: (BugunKaydi) -> Unit) {
        val k = model.kayit ?: return
        if (kapaniyor) return
        kapaniyor = true
        is_(k)
        kapat()
    }

    val onEylem: (AyrintiEylemi) -> Unit = eylem@{ e ->
        if (e == AyrintiEylemi.DUZENLE) {
            onDuzenle(kayitId)
            return@eylem
        }
        val d = depo ?: return@eylem
        val k = model.kayit ?: return@eylem
        if (kapaniyor || mesgul || model.durum != AyrintiDurumu.HAZIR) return@eylem
        when (e) {
            AyrintiEylemi.TAMAMLA -> {
                kapaniyor = true
                d.tamamla(k, true)
                if (hareket.azalt) {
                    kapat()
                } else {
                    bitiyor = true
                    bittiKapanisi[0] = kapsam.launch {
                        delay(520)
                        kapat()
                    }
                }
            }
            AyrintiEylemi.YENIDEN_AC -> {
                mesgul = true
                d.tamamla(k, false) { mesgul = false }
            }
            AyrintiEylemi.ONAYLA -> {
                mesgul = true
                d.onayla(k.kayitId) { mesgul = false }
            }
            AyrintiEylemi.GERI_YUKLE -> {
                mesgul = true
                d.geriYukle(k.kayitId, k.baslik) { mesgul = false }
            }
            AyrintiEylemi.VAZGEC -> kapanarak { d.vazgec(it.kayitId) }
            AyrintiEylemi.IPTAL -> kapanarak { d.iptal(it) }
            AyrintiEylemi.SIL -> kapanarak { d.sil(it) }
            AyrintiEylemi.DUZENLE -> Unit
        }
    }
    AyrintiSahnesi(
        model = model,
        onKapat = kapat,
        onEylem = onEylem,
        modifier = modifier,
        bitiyor = bitiyor,
        kilitli = kapaniyor || mesgul,
        bayraklar = bayraklar,
        onGecmis = { depo?.gecmisIste(it) },
        onRetAt = { depo?.retAt(it) },
        onRetDuzelt = onRetDuzelt,
        onKapakSec = onKapakSec,
        onFotografEkle = onFotografEkle,
        onErtelenenAt = onErtelenenAt,
        tost = tost,
    )
}

/** Kapağın (ve sistem çubuklarının) rengi: kaydın levha rengi; kayıt yoksa (okunuyor, bulunamadı) kum. */
internal fun ayrintiKapakRengi(model: AyrintiModeli): LevhaRengi = model.kayit?.renk ?: LevhaRengi.KUM

/** Depo yokken (vitrin, iskelet testleri) yer tutucu örnekten eylemsiz model. */
private fun vitrinModeli(kayitId: String, ornek: String?): AyrintiModeli {
    val o = Ornekler.bul(kayitId) ?: return AyrintiModeli.bulunamadi(kayitId, ornek)
    val hal = when {
        o.taslak -> LevhaHali.TASLAK
        o.bitti -> LevhaHali.BITTI
        else -> LevhaHali.ACIK
    }
    val k = BugunKaydi(
        anahtar = o.id, kayitId = o.id, baslik = o.baslik, zaman = o.zaman, renk = o.renk,
        cizim = Gorunus.cizim(null, o.baslik), hal = hal,
    )
    return AyrintiModeli(
        kayitId = kayitId, ornekTarihi = ornek, durum = AyrintiDurumu.HAZIR, kayit = k, baslik = o.baslik,
        zaman = listOfNotNull(if (o.tarihsiz) "Tarihsiz" else "Bugün", o.zaman).joinToString(", "),
    )
}

// ---------------------------------------------------------------------------------------------
// Durumsuz ekran
// ---------------------------------------------------------------------------------------------

/** Ayrıntının kaydırılan listesi (testler kaydırır). */
const val AYRINTI_LISTESI = "ayrinti-listesi"

private const val GIRIS_SON_MS = 1500f
private val YAY_EGRISI = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

/**
 * Açılış kademesinin tek zaman çizgisi (ms): içerik blokları sırayla 40 dp aşağıdan ve saydamdan gelir (560 ms `YAY`,
 * gecikme `140 + i × 60`; §5.6). Kaydırılıp sonradan çizilen blok yerinde belirir. Bir kez oynar (döndürmede
 * yeniden değil); hareket azaltılmışsa hiç.
 */
@Composable
private fun rememberGirisSaati(anahtar: String): Animatable<Float, AnimationVector1D> {
    val azalt = Sahne.hareket.azalt
    var oynadi by rememberSaveable(anahtar) { mutableStateOf(false) }
    val a = remember(anahtar) { Animatable(if (oynadi || azalt) GIRIS_SON_MS else 0f) }
    LaunchedEffect(anahtar) {
        oynadi = true
        if (a.value < GIRIS_SON_MS) a.animateTo(GIRIS_SON_MS, tween(GIRIS_SON_MS.toInt(), easing = LinearEasing))
    }
    return a
}

private fun Modifier.girisBlogu(
    saat: Animatable<Float, AnimationVector1D>,
    i: Int,
    gecikme: Int = 140 + minOf(i, 12) * 60,
    sure: Int = 560,
    kaymaDp: Float = 16f,
): Modifier = graphicsLayer {
    val t = ((saat.value - gecikme) / sure).coerceIn(0f, 1f)
    if (t < 1f) {
        val e = YAY_EGRISI.transform(t)
        alpha = e.coerceIn(0f, 1f)
        translationY = (1f - e) * kaymaDp.dp.toPx()
    }
}

/**
 * Aşağı çekerek kapatma (§5.7): sayfa en üstteyken aşağı sürükleme (listenin tüketemediği) sayfayı parmakla indirir;
 * yukarı sürükleme önce onu geri alır. Bırakınca 110 dp ya da 600 dp/s'yi geçtiyse kapanır, değilse yayla döner.
 * Sürükleme her zaman parmağı izler; hareket azaltılmışsa geri dönüş anlıktır.
 */
@Stable
private class CekmeDurumu(private val kapsam: CoroutineScope) {
    var d by mutableFloatStateOf(0f)
        private set
    var esik = 0f
    var hizEsigi = 0f
    var azalt = false
    var yay: AnimationSpec<Float> = spring()
    var kapat: () -> Unit = {}
    private var kapandi = false
    private var donus: Job? = null

    val baglanti = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (source == NestedScrollSource.UserInput && available.y < 0f && d > 0f) {
                val yeni = (d + available.y).coerceAtLeast(0f)
                val tuketilen = yeni - d
                d = yeni
                return Offset(0f, tuketilen)
            }
            return Offset.Zero
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (source == NestedScrollSource.UserInput && available.y > 0f && !kapandi) {
                donus?.cancel()
                d += available.y
                return Offset(0f, available.y)
            }
            return Offset.Zero
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (d <= 0f) return Velocity.Zero
            birak(available.y)
            return available
        }
    }

    fun birak(hiz: Float) {
        if (kapandi) return
        if (d > esik || hiz > hizEsigi) {
            kapandi = true
            kapat()
            return
        }
        val bas = d
        donus = kapsam.launch {
            if (azalt) d = 0f else animate(bas, 0f, animationSpec = yay) { v, _ -> d = v }
        }
    }
}

/** Ayrıntının bir bloğu: anahtar (liste öğesi) ve çizimi. */
private class Blok(val anahtar: String, val icerik: @Composable (Modifier) -> Unit)

private enum class Sekme(val ad: String) { AYRINTI("Ayrıntı"), FOTOGRAFLAR("Fotoğraflar"), BAGLANTILAR("Bağlantılar"), HATIRLATMALAR("Hatırlatmalar") }

/** Durumsuz ayrıntı: modeli çizer, eylemleri bildirir (önizleme ve görüntü testleri doğrudan kullanır). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AyrintiSahnesi(
    model: AyrintiModeli,
    onKapat: () -> Unit,
    onEylem: (AyrintiEylemi) -> Unit,
    modifier: Modifier = Modifier,
    bitiyor: Boolean = false,
    kilitli: Boolean = false,
    bayraklar: AyrintiBayraklari = AyrintiBayraklari(),
    onGecmis: (Long?) -> Unit = {},
    onRetAt: (String) -> Unit = {},
    onRetDuzelt: ((String) -> Unit)? = null,
    onKapakSec: (String?) -> Unit = {},
    onFotografEkle: () -> Unit = {},
    onErtelenenAt: () -> Unit = {},
    tost: TostDurumu = remember { TostDurumu() },
) {
    val hareket = Sahne.hareket
    val renk = Sahne.renk
    val takim = Sahne.levha(ayrintiKapakRengi(model))
    val anahtar = "${model.kayitId}@${model.ornekTarihi.orEmpty()}"
    val gosterim = remember(anahtar) { FotografGosterimi() }
    val giris = rememberGirisSaati(anahtar)
    val kapsam = rememberCoroutineScope()
    val yogunluk = LocalDensity.current
    val kapatSon by rememberUpdatedState(onKapat)
    val cekme = remember { CekmeDurumu(kapsam) }
    cekme.esik = with(yogunluk) { 110.dp.toPx() }
    cekme.hizEsigi = with(yogunluk) { 600.dp.toPx() }
    cekme.azalt = hareket.azalt
    cekme.yay = hareket.yay()
    cekme.kapat = { kapatSon() }
    val uri = LocalUriHandler.current
    var silSor by remember { mutableStateOf(false) }
    var retAtSor by remember { mutableStateOf<String?>(null) }
    var ertelenenSor by remember { mutableStateOf(false) }
    val e = model.eylemler

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .semantics {
                paneTitle = "Kayıt ayrıntısı"
                isTraversalGroup = true
            },
    ) {
        // Kapak ekranın %40'ı, en az 240 dp (DEFTER.md §6.5); büyük yazıda (≥ 1.5) küçülür, başlık ilk ekrana sığsın [Ö].
        val kapakBoyu = if (yogunluk.fontScale >= 1.5f) maxOf(200.dp, maxHeight * 0.34f) else maxOf(240.dp, maxHeight * 0.40f)
        val genislik = maxWidth
        val yon = LocalLayoutDirection.current
        val pay = sayfaPayi(ust = 0.dp, alt = 0.dp)
        val bas = pay.calculateStartPadding(yon)
        val son = pay.calculateEndPadding(yon)
        val yan = Modifier.padding(start = bas, end = son)
        val sekmeli = AyrintiDuzeni.sekmeli(model, (genislik - bas - son).value, maxHeight.value, yogunluk.fontScale)
        val altVar = AyrintiEylemi.TAMAMLA in e || AyrintiEylemi.YENIDEN_AC in e || AyrintiEylemi.ONAYLA in e || AyrintiEylemi.GERI_YUKLE in e
        val altPay = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom).asPaddingValues().calculateBottomPadding()

        val onBaglanti: (dev.eren.ajanda.ekran.sahne.veri.AyrintiBaglantisi) -> Unit = { b ->
            try {
                uri.openUri(b.url)
            } catch (_: Exception) {
                tost.goster("Bağlantı açılamadı.")
            }
        }
        val onIptal = if (AyrintiEylemi.IPTAL in e) ({ onEylem(AyrintiEylemi.IPTAL) }) else null
        val onSil = if (AyrintiEylemi.SIL in e) ({ if (model.tekrarli) silSor = true else onEylem(AyrintiEylemi.SIL) }) else null

        // "Ayrıntı" içeriği (tek sayfada ve sekmeli düzende ortak bloklar).
        val ayrintiBloklari: List<Blok> = buildList {
            if (model.ertelenen) add(Blok("ertelenen") { m -> ErtelenenKarti(bayraklar.ertelenenAt, { ertelenenSor = true }, m) })
            for (r in model.retler) add(Blok("ret-${r.islemId}") { m -> RetKarti(r, onRetDuzelt, { retAtSor = it }, m) })
            model.bolge?.let { b -> add(Blok("bolge") { m -> BolgeKarti(b, model.varis, model.varisPenceresi, m) }) }
            model.not?.let { n -> add(Blok("not") { m -> NotBolumu(n, m) }) }
        }
        val sonBloklar: List<Blok> = buildList {
            if (model.durum == AyrintiDurumu.HAZIR) {
                model.ekleyen?.let { k -> add(Blok("ekleyen") { m -> EkleyenBolumu(k, model.bekleyen, m) }) }
                if (!model.taslak && !model.silindi) add(Blok("gecmis") { m -> GecmisBolumu(model.gecmis, onGecmis, m) })
                if (onIptal != null || onSil != null) add(Blok("ikincil") { m -> IkincilEylemler(model, onIptal, onSil, m) })
            }
        }
        val fotoBolumu = model.fotograflar.isNotEmpty() || bayraklar.fotografEkle
        val hatirlatmaVar = model.hatirlatmalar.isNotEmpty() || model.varis.isNotEmpty()
        val sekmeler = Sekme.entries
        val sayfa = rememberPagerState { sekmeler.size }

        // Çekilirken açılan arka: perde, sayfanın kenarı seçilsin.
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    val d = cekme.d
                    if (d > 0f) drawRect(renk.perde, alpha = (d / 320.dp.toPx()).coerceIn(0f, 1f) * 0.6f)
                },
        )
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val d = cekme.d
                    if (d > 0f) {
                        val c = maxOf(0.8f, 1f - d / 1600.dp.toPx())
                        transformOrigin = TransformOrigin(0.5f, 0f)
                        translationY = d
                        scaleX = c
                        scaleY = c
                        shape = RoundedCornerShape(minOf(40.dp.toPx(), d / 3f))
                        clip = true
                    }
                }
                .kagitDokusu(),
        ) {
            LazyColumn(
                Modifier
                    .fillMaxSize()
                    .testTag(AYRINTI_LISTESI)
                    .nestedScroll(cekme.baglanti),
                state = rememberLazyListState(),
                contentPadding = PaddingValues(bottom = (if (altVar) 110.dp else 40.dp) + altPay),
            ) {
                item(key = "kapak") {
                    Kapak(
                        model, takim, kapakBoyu, bas, son, bayraklar,
                        onKapat = onKapat,
                        onDuzenle = if (AyrintiEylemi.DUZENLE in e) ({ onEylem(AyrintiEylemi.DUZENLE) }) else null,
                        onKapakSec = onKapakSec,
                    )
                }
                item(key = "baslik") { BaslikBlogu(model, bitiyor, yan.padding(top = 14.dp).girisBlogu(giris, 0)) }
                if (!sekmeli) {
                    val bloklar = buildList<Blok> {
                        addAll(ayrintiBloklari)
                        if (fotoBolumu) {
                            add(
                                Blok("fotograflar") { m ->
                                    Column(m) {
                                        BolumBasligi("Fotoğraflar", yan)
                                        FotografSeridi(model.fotograflar, gosterim, bas, son, if (bayraklar.fotografEkle) onFotografEkle else null)
                                    }
                                },
                            )
                        }
                        if (model.baglantilar.isNotEmpty()) {
                            add(
                                Blok("baglantilar") { m ->
                                    Column(m.then(yan)) {
                                        BolumBasligi("Bağlantılar")
                                        BaglantiIzgarasi(model.baglantilar, onBaglanti)
                                    }
                                },
                            )
                        }
                        if (hatirlatmaVar) {
                            add(
                                Blok("hatirlatmalar") { m ->
                                    Column(m.then(yan)) {
                                        BolumBasligi("Hatırlatmalar")
                                        HatirlatmaHaplari(model.hatirlatmalar, model.varis)
                                    }
                                },
                            )
                        }
                        addAll(sonBloklar)
                    }
                    itemsIndexed(bloklar, key = { _, b -> b.anahtar }) { i, b ->
                        // Fotoğraf şeridi kenardan kenara (kendi payı); ötekiler sayfa payıyla.
                        val m = if (b.anahtar == "fotograflar" || b.anahtar == "baglantilar" || b.anahtar == "hatirlatmalar") Modifier else yan
                        b.icerik(m.padding(top = 24.dp).girisBlogu(giris, i + 1))
                    }
                } else {
                    stickyHeader(key = "sekmeler") {
                        SekmeCubugu(
                            adlar = sekmeler.map { s ->
                                val n = when (s) {
                                    Sekme.AYRINTI -> 0
                                    Sekme.FOTOGRAFLAR -> model.fotograflar.size
                                    Sekme.BAGLANTILAR -> model.baglantilar.size
                                    Sekme.HATIRLATMALAR -> model.hatirlatmalar.size + model.varis.size
                                }
                                if (n > 0) "${s.ad} $n" else s.ad
                            },
                            secili = sayfa.currentPage,
                            onSec = { i -> kapsam.launch { if (hareket.azalt) sayfa.scrollToPage(i) else sayfa.animateScrollToPage(i, animationSpec = hareket.yay()) } },
                            bas = bas, son = son,
                            modifier = Modifier.padding(top = 14.dp).girisBlogu(giris, 1),
                        )
                    }
                    item(key = "sayfa") {
                        HorizontalPager(sayfa, Modifier.fillMaxWidth().girisBlogu(giris, 2), verticalAlignment = Alignment.Top) { s ->
                            Column(yan.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                                when (sekmeler[s]) {
                                    Sekme.AYRINTI -> {
                                        if (ayrintiBloklari.isEmpty() && sonBloklar.isEmpty()) BosSayfa("Ayrıntı yok.")
                                        for (b in ayrintiBloklari + sonBloklar) b.icerik(Modifier)
                                    }
                                    Sekme.FOTOGRAFLAR ->
                                        if (model.fotograflar.isEmpty()) BosSayfa("Fotoğraf yok.") else FotografIzgarasi(model.fotograflar, gosterim)
                                    Sekme.BAGLANTILAR ->
                                        if (model.baglantilar.isEmpty()) BosSayfa("Bağlantı yok.") else BaglantiIzgarasi(model.baglantilar, onBaglanti)
                                    Sekme.HATIRLATMALAR ->
                                        if (!hatirlatmaVar) BosSayfa("Hatırlatma yok.") else HatirlatmaHaplari(model.hatirlatmalar, model.varis)
                                }
                            }
                        }
                    }
                }
            }
            if (altVar) {
                AltCubuk(model, onEylem, kilitli, bas, son, Modifier.align(Alignment.BottomCenter).girisBlogu(giris, 0, gecikme = 360, sure = 420, kaymaDp = 30f))
            }
            TostAlani(
                tost,
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = altPay + if (altVar) 104.dp else 24.dp, start = 16.dp, end = 16.dp),
            )
        }
        FotografGosterici(gosterim, model.fotograflar)
    }

    if (silSor) {
        Onay(
            baslik = "Seri silinsin mi?",
            metin = "“${model.baslik}” bütün tekrarlarıyla silinir. Tostla geri alabilirsin.",
            evet = "Seriyi sil",
            onEvet = { silSor = false; onEylem(AyrintiEylemi.SIL) },
            onHayir = { silSor = false },
        )
    }
    retAtSor?.let { id ->
        Onay(
            baslik = "Değişiklik atılsın mı?",
            metin = "Eren servisine gönderilemeyen bu değişiklik telefondan da silinir; geri alınamaz.",
            evet = "At",
            onEvet = { retAtSor = null; onRetAt(id) },
            onHayir = { retAtSor = null },
        )
    }
    if (ertelenenSor) {
        Onay(
            baslik = "Bekleyen değişiklik atılsın mı?",
            metin = "Servisin henüz tanımadığı son değişiklik atılır; kayıt Eren servisindeki hâline döner. Geri alınamaz.",
            evet = "At",
            onEvet = { ertelenenSor = false; onErtelenenAt() },
            onHayir = { ertelenenSor = false },
        )
    }
}

@Composable
private fun Onay(baslik: String, metin: String, evet: String, onEvet: () -> Unit, onHayir: () -> Unit) {
    SahnePenceresi(
        baslik = baslik,
        onKapat = onHayir,
        dugmeler = {
            HapDugme("Vazgeç", onClick = onHayir, dolu = false)
            HapDugme(evet, onClick = onEvet)
        },
    ) {
        Metin(metin, stil = Sahne.yazi.govde)
    }
}

/**
 * Başlık bloğu: durum notu, başlık (TalkBack ilk okur), zaman satırı, seri uyarısı (G2), okuma hatası.
 *
 * Başlık `murekkep`; taslakta, tamamlanmışta ve silinmişte `kursun` (DEFTER.md §5.3, §6.5). Tamamlanmış ve iptal edilmiş
 * kaydın başlığının üstü el çizimiyle çizilir; "Bitti"ye basınca çizgi soldan sağa satır satır çizilir (köpük
 * patlamasının yerine, §7.1). Taslak onaylanınca kurşundan mürekkebe geçer (§7.3).
 */
@Composable
private fun BaslikBlogu(m: AyrintiModeli, bitiyor: Boolean, modifier: Modifier) {
    val d = Sahne.defter
    val hareket = Sahne.hareket
    Column(modifier) {
        m.durumYazisi?.let { DurumHapi(it, m.taslak, tamam = m.bitti && !m.iptal, modifier = Modifier.padding(bottom = 10.dp)) }
        // 36 sp başlık yazı ölçeğiyle en çok 1.5 kat büyür (Android 14'ün doğrusal olmayan ölçeği gibi) [Ö]:
        // 2.0'da tam büyüse kısa bir başlık bile ekranın yarısını alırdı.
        val olcek = LocalDensity.current.fontScale
        val baslikStili = Sahne.yazi.ayrintiBasligi.let { st ->
            if (olcek > 1.5f) st.copy(fontSize = st.fontSize * (1.5f / olcek)) else st
        }
        val cizili = bitiyor || m.bitti
        val cizgi by animateFloatAsState(
            if (cizili) 1f else 0f,
            if (hareket.azalt) snap() else tween(USTU_CIZGI_MS, easing = SahneHareket.YUMUSAK),
            label = "ustuCizgi",
        )
        val renk by animateColorAsState(
            if (cizili || m.silindi || m.taslak) d.kursun else d.murekkep,
            hareket.murekkepleGecme(),
            label = "baslik",
        )
        KartBasligi(
            m.baslik, baslikStili, renk, cizgi, d.murekkep, tohum = m.kayitId,
            satirSiniri = Int.MAX_VALUE,
            modifier = Modifier.semantics {
                heading()
                traversalIndex = -1f
            },
        )
        m.zamanSatiri?.let { ZamanSatiri(it, Modifier.padding(top = 8.dp)) }
        m.seriUyarisi?.let { Metin(it, stil = Sahne.yazi.etiket, renk = d.kursun, modifier = Modifier.padding(top = 12.dp)) }
        m.okumaHatasi?.let { Metin(it, stil = Sahne.yazi.etiket, renk = d.kursun, modifier = Modifier.padding(top = 12.dp)) }
    }
}

private const val USTU_CIZGI_MS = 240

/** Zaman satırı (§6.5): saat (ya da saat aralığı) `maviKalem`, gerisi `kursun`. Metin değişmez. */
@Composable
private fun ZamanSatiri(metin: String, modifier: Modifier) {
    val d = Sahne.defter
    val stil = LocalSahneMetinStili.current.merge(Sahne.yazi.zaman).copy(color = d.kursun)
    val yazi = remember(metin, d.maviKalem) {
        buildAnnotatedString {
            append(metin)
            SAAT_DESENI.findAll(metin).forEach { addStyle(SpanStyle(color = d.maviKalem), it.range.first, it.range.last + 1) }
        }
    }
    BasicText(yazi, modifier, style = stil)
}

/** "15:30", "15:30–16:00", "09:00 - 10:00". */
private val SAAT_DESENI = Regex("""\d{1,2}:\d{2}(\s?[–-]\s?\d{1,2}:\d{2})?""")

/**
 * Kapak (DEFTER.md §6.5; Kulis kapağının diliyle): ekranın %40'ı (en az 240 dp), `kagitKart` + doku. Fotoğrafsız kayıtta
 * ortada gravür plakası (genişliğin %72'si, 1 px `kursun` %35 plaka izi; taslakta kurşun kipi, tamamlanmışta soluk);
 * fotoğraflı kayıtta fotoğraf kapağı kenardan kenara kaplar, sol altta 64 dp gravür pulu (−6°). Alt kenarda yırtık
 * kâğıt kapaktan sayfaya geçer. Kart ile paylaşılan öğedir: karttan büyür, ona küçülerek döner (§7.1). Kapat sol üstte,
 * Düzenle sağ üstte (fotoğraf üstünde resim üstü kipte); kapak seçici (bayrak) sağ altta. Fotoğrafın üstüne yazı
 * yazılmaz (§5.1).
 */
@Composable
private fun Kapak(
    model: AyrintiModeli,
    takim: LevhaTakimi,
    boy: Dp,
    bas: Dp,
    son: Dp,
    bayraklar: AyrintiBayraklari,
    onKapat: () -> Unit,
    onDuzenle: (() -> Unit)?,
    onKapakSec: (String?) -> Unit,
) {
    val hareket = Sahne.hareket
    val d = Sahne.defter
    val kapakEki = model.kapakEki?.ekId
    var secilen by remember(model.kayitId, kapakEki) { mutableStateOf(kapakEki) }
    // Taslakta kurşun kipi; onaylanınca mürekkeple geçilir (§7.3).
    val boyama by animateFloatAsState(if (model.taslak) 0f else 1f, hareket.murekkepleGecme(), label = "boyama")
    val durum = PlakaDurumu(takim, boyama, canli = false, soluk = model.bitti || model.silindi)
    val anahtar = model.kayit?.cizim
    // Kapak fotoğrafı bu cihazda yoksa (başka cihazdan eklendi, henüz gelmedi) kapak gravürde kalır; dosya gelince
    // fotoğraf belirir. Dosyaya arka planda bakılır.
    val dosyaVar = kapakDosyasiVar(secilen)
    val foto = secilen?.takeIf { dosyaVar }
    Box(
        Modifier
            .fillMaxWidth()
            .height(boy)
            // Kartla aynı kimlik (`kimlik@örnek`): tekrarın iki örneği aynı ekrandaysa kapak dokunulandan büyür.
            .paylasilanLevha(paylasimKimligi(model.kayitId, model.ornekTarihi), RectangleShape)
            .clipToBounds()
            .kagitDokusu(d.kagitKart, doku = 0.5f),
    ) {
        AnimatedContent(
            targetState = foto,
            // Fotoğraf ↔ gravür 240 ms çapraz solma (§7.1, §5.8).
            transitionSpec = { fadeIn(hareket.solma(KAPAK_GECISI_MS)) togetherWith fadeOut(hareket.solma(KAPAK_GECISI_MS)) },
            label = "kapak",
            modifier = Modifier.fillMaxSize(),
        ) { f ->
            if (f == null) {
                KapakPlakasi(
                    anahtar, durum,
                    Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(top = 62.dp, bottom = YIRTIK_BOYU + 8.dp),
                )
            } else {
                Box(Modifier.fillMaxSize()) {
                    EkGorseli(f, "Kapak fotoğrafı", Modifier.fillMaxSize(), kirp = true)
                    KapakKarartmasi()
                    GravurPulu(
                        anahtar, durum.copy(pul = true),
                        Modifier.align(Alignment.BottomStart).padding(start = bas, bottom = YIRTIK_BOYU + 4.dp),
                    )
                }
            }
        }
        YirtikKenar(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(YIRTIK_BOYU))
        val resimUstunde = foto != null
        YuvarlakDugme(
            Simgeler.Asagi, aciklama = "Kapat", onClick = onKapat, resimUstunde = resimUstunde,
            modifier = Modifier.align(Alignment.TopStart).windowInsetsPadding(WindowInsets.statusBars).padding(start = bas, top = 12.dp),
        )
        if (onDuzenle != null) {
            YuvarlakDugme(
                AyrintiSimgeleri.Kalem, aciklama = "Düzenle", onClick = onDuzenle, resimUstunde = resimUstunde,
                modifier = Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.statusBars).padding(end = son, top = 12.dp),
            )
        }
        if (bayraklar.kapakDegistir && model.fotograflar.isNotEmpty()) {
            KapakSecici(
                foto = secilen != null,
                onSec = { fotoMu ->
                    val id = if (fotoMu) (kapakEki ?: model.fotograflar.first().ekId) else null
                    secilen = id
                    onKapakSec(id)
                },
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = son, bottom = YIRTIK_BOYU + 6.dp),
            )
        }
    }
}

private val YIRTIK_BOYU = 22.dp
private const val KAPAK_GECISI_MS = 240

/** Koyu temada fotoğraf ×0.85 parlaklıkla (`kapakParlakligi`, §5.6): üstüne o oranda gece perdesi. */
@Composable
internal fun KapakKarartmasi(modifier: Modifier = Modifier) {
    val p = Sahne.defter.kapakParlakligi
    if (p < 1f) Spacer(modifier.fillMaxSize().drawBehind { drawRect(Color.Black, alpha = 1f - p) })
}

/**
 * Kapak plakası: genişliğin %72'si, kapağın boyu; 1 px `kursun` %35 plaka izi, içinde 8 dp payla gravür. Açık temada
 * plakanın içi kapakla aynı kâğıttır; koyu temada açık baskı kâğıdı (×0.82, [plakaRenkleri]).
 */
@Composable
private fun KapakPlakasi(anahtar: String?, durum: PlakaDurumu, modifier: Modifier) {
    val d = Sahne.defter
    val pr = plakaRenkleri()
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxWidth(0.72f)
                .fillMaxHeight()
                .then(if (pr.acikBaski) Modifier.background(pr.kagit) else Modifier)
                .border(1.dp, d.kursun.copy(alpha = 0.35f))
                .padding(8.dp),
        ) {
            GravurPlakasi(anahtar, if (pr.acikBaski) durum.copy(murekkep = pr.murekkep) else durum)
        }
    }
}

/**
 * Fotoğraflı kapakta gravür pulu (§6.5): 64 dp kâğıt kart, −6°, `golge1`; gravürün nesnesi pula kırpılır. Kapak
 * fotoğrafa dönünce köşeye düşer (§7.1 "notDusme": hafif büyükten ve yukarıdan oturur); hareket azaltılmışsa yerinde.
 */
@Composable
private fun GravurPulu(anahtar: String?, durum: PlakaDurumu, modifier: Modifier) {
    val hareket = Sahne.hareket
    val a = remember { Animatable(if (hareket.uzamsal) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (a.value < 1f) {
            delay(160)
            a.animateTo(1f, hareket.yay())
        }
    }
    val pr = plakaRenkleri()
    KagitKart(
        modifier
            .size(64.dp)
            .graphicsLayer {
                val v = a.value
                alpha = v.coerceIn(0f, 1f)
                val s = 1.14f - 0.14f * v
                scaleX = s
                scaleY = s
                translationY = (1f - v) * -10.dp.toPx()
            },
        egim = -6f,
        zemin = if (pr.acikBaski) pr.kagit else Sahne.defter.kagitKart,
    ) {
        Box(Modifier.fillMaxSize().padding(6.dp)) {
            GravurPlakasi(anahtar, if (pr.acikBaski) durum.copy(murekkep = pr.murekkep) else durum)
        }
    }
}

/**
 * [ekId]'nin dosyası bu cihazda var mı. Arka planda bakılır ve ek deposu değiştikçe (eşitleme, geri yükleme)
 * yeniden bakılır; bilinene dek `false` (kapak gravürle açılır, karttan büyüyen de gravürdür).
 */
@Composable
private fun kapakDosyasiVar(ekId: String?): Boolean {
    if (ekId == null) return false
    val context = LocalContext.current
    val ekDeposu = LocalEkDeposu.current ?: remember(context) { EkDeposu.al(context) }
    val var_ by produceState(false, ekId, ekDeposu) {
        DosyaEkDeposu.surum.collectLatest { value = withContext(Dispatchers.IO) { ekDeposu.dosya(ekId) != null } }
    }
    return var_
}

/**
 * Kapak seçici "Çizim / Fotoğraf" (bayrak arkasında; seçim v3 yazmasıdır; §6.5): 4 dp köşeli `kagitKart` şerit, seçili
 * olan `murekkep` dolu, `kagit` yazı.
 */
@Composable
private fun KapakSecici(foto: Boolean, onSec: (Boolean) -> Unit, modifier: Modifier) {
    val d = Sahne.defter
    Row(
        modifier
            .kagitGolgesi(2.dp)
            .clip(KagitKose)
            .kagitDokusu(d.kagitKart, doku = 0.5f)
            .border(1.dp, d.cizgi, KagitKose)
            .padding(3.dp),
    ) {
        for ((ad, fotoMu) in listOf("Çizim" to false, "Fotoğraf" to true)) {
            val sec = foto == fotoMu
            val zemin by animateColorAsState(if (sec) d.murekkep else Color.Transparent, Sahne.hareket.solma(), label = "secici")
            Box(
                Modifier
                    .heightIn(min = 40.dp)
                    .clip(KagitKose)
                    .background(zemin)
                    .selectable(sec, role = Role.RadioButton) { if (!sec) onSec(fotoMu) }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Metin(ad, stil = Sahne.yazi.etiket.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), renk = if (sec) d.kagit else d.murekkep)
            }
        }
    }
}

/**
 * Yapışık sekmeler (SAHNE.md §8.5; DEFTER.md §6.5): Ysabeau 600 `kursun`, seçili `murekkep`; seçilinin altında el
 * çizimi alt çizgi sekmeden sekmeye kâğıt yayıyla kayar (hareket azaltılmışsa yerine atlar). 48 dp dokunma.
 */
@Composable
private fun SekmeCubugu(adlar: List<String>, secili: Int, onSec: (Int) -> Unit, bas: Dp, son: Dp, modifier: Modifier) {
    val d = Sahne.defter
    val hareket = Sahne.hareket
    val konumlar = remember(adlar.size) { mutableStateListOf<Pair<Float, Float>>().apply { repeat(adlar.size) { add(0f to 0f) } } }
    val sol = remember { Animatable(-1f) }
    val sag = remember { Animatable(-1f) }
    val hedef = konumlar.getOrNull(secili)
    LaunchedEffect(secili, hedef) {
        val h = hedef ?: return@LaunchedEffect
        if (h.second <= h.first) return@LaunchedEffect
        if (sol.value < 0f || hareket.azalt) {
            sol.snapTo(h.first)
            sag.snapTo(h.second)
        } else {
            launch { sol.animateTo(h.first, hareket.yay()) }
            sag.animateTo(h.second, hareket.yay())
        }
    }
    Row(
        modifier
            .fillMaxWidth()
            .kagitDokusu()
            .horizontalScroll(rememberScrollState())
            .padding(start = bas, end = son, top = 2.dp, bottom = 2.dp)
            .drawWithContent {
                drawContent()
                val a = sol.value
                val b = sag.value
                if (b > a && a >= 0f) {
                    val yol = elAltCizgisiYolu(a, b, size.height - 9.dp.toPx(), 1.dp.toPx(), "sekme", 0.3.dp.toPx())
                    drawPath(yol, d.murekkep, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                }
            },
        horizontalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        adlar.forEachIndexed { i, ad ->
            val sec = i == secili
            val yazi by animateColorAsState(if (sec) d.murekkep else d.kursun, Sahne.hareket.solma(), label = "sekmeYazi")
            Box(
                Modifier
                    .heightIn(min = Sahne.olcu.dokunma)
                    .onPlaced { c ->
                        val x = c.positionInParent().x
                        konumlar[i] = x to x + c.size.width
                    }
                    .selectable(sec, role = Role.Tab) { onSec(i) },
                contentAlignment = Alignment.Center,
            ) {
                Metin(ad, stil = Sahne.yazi.etiket.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), renk = yazi)
            }
        }
    }
}

/**
 * Alt düğme (§6.5): ekrana yapışık, 56 dp, 4 dp köşe, tam genişlik; arkasında `kagit`'e geçen degrade. Açıkta "Bitti"
 * (birincil), tamamlanmışta "Bitti, geri al" (iptalde "Yeniden aç"; ikincil), taslakta "Onayla" / "Vazgeç" çifti
 * **[Ö]**, silinmişte "Geri yükle".
 */
@Composable
private fun AltCubuk(m: AyrintiModeli, onEylem: (AyrintiEylemi) -> Unit, kilitli: Boolean, bas: Dp, son: Dp, modifier: Modifier) {
    val zemin = Sahne.defter.kagit
    val e = m.eylemler
    Box(
        modifier
            .fillMaxWidth()
            .drawBehind { drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.34f to zemin, 1f to zemin)) }
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
            .padding(start = bas, end = son, top = 26.dp, bottom = 14.dp),
    ) {
        when {
            AyrintiEylemi.ONAYLA in e -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BuyukDugme("Onayla", dolu = true, kilitli = kilitli, modifier = Modifier.weight(1f)) { onEylem(AyrintiEylemi.ONAYLA) }
                BuyukDugme("Vazgeç", dolu = false, kilitli = kilitli, modifier = Modifier.weight(1f)) { onEylem(AyrintiEylemi.VAZGEC) }
            }
            AyrintiEylemi.TAMAMLA in e -> BuyukDugme("Bitti", dolu = true, kilitli = kilitli) { onEylem(AyrintiEylemi.TAMAMLA) }
            AyrintiEylemi.YENIDEN_AC in e ->
                BuyukDugme(if (m.iptal) "Yeniden aç" else "Bitti, geri al", dolu = false, kilitli = kilitli) { onEylem(AyrintiEylemi.YENIDEN_AC) }
            AyrintiEylemi.GERI_YUKLE in e -> BuyukDugme("Geri yükle", dolu = true, kilitli = kilitli) { onEylem(AyrintiEylemi.GERI_YUKLE) }
        }
    }
}

/**
 * Büyük düğme: birincil `murekkep` dolu, `kagit` yazı; ikincil 1.5 dp `murekkep` çerçeve, zeminsiz (DEFTER.md §4.2).
 * Dokununca kâğıt gibi %97'ye iner ve oturur.
 */
@Composable
private fun BuyukDugme(yazi: String, dolu: Boolean, kilitli: Boolean, modifier: Modifier = Modifier.fillMaxWidth(), onClick: () -> Unit) {
    val d = Sahne.defter
    val hareket = Sahne.hareket
    val kapsam = rememberCoroutineScope()
    val olcek = remember { Animatable(1f) }
    Box(
        modifier
            .heightIn(min = 56.dp)
            .graphicsLayer {
                scaleX = olcek.value
                scaleY = olcek.value
            }
            .clip(KagitKose)
            .then(if (dolu) Modifier.background(d.murekkep) else Modifier.border(1.5.dp, d.murekkep, KagitKose))
            .clickable(enabled = !kilitli, role = Role.Button) {
                if (hareket.uzamsal) {
                    kapsam.launch {
                        olcek.snapTo(0.97f)
                        olcek.animateTo(1f, hareket.basma())
                    }
                }
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Metin(yazi, stil = Sahne.yazi.dugmeBuyuk, renk = if (dolu) d.kagit else d.murekkep)
    }
}
