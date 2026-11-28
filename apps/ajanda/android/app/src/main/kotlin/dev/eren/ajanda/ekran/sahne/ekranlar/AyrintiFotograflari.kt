package dev.eren.ajanda.ekran.sahne.ekranlar

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import dev.eren.ajanda.ekran.sahne.bilesen.YuvarlakDugme
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.Simge
import dev.eren.ajanda.ekran.sahne.tema.Simgeler
import dev.eren.ajanda.ekran.sahne.veri.AyrintiEki
import kotlin.math.roundToInt

/** Eki bu cihazda olmayan fotoğrafın yazısı (yer tutucuda; fotoğraf hattının bileşeni kendi yazısını taşır). */
const val EK_YOK_METNI = "Bu cihazda değil"

/**
 * GEÇİCİ yer tutucu: fotoğraf hattının `dev.eren.ajanda.ek.EkGorseli` bileşeni bu dilimde yazılıyor ve henüz yok.
 * İmzası onunla aynı; bağlanınca bu işlevin gövdesi `EkGorseli(ekId, contentDescription, modifier, kirp)` olur (ya
 * da çağrılar doğrudan ona çevrilir). Şimdilik her ek "bu cihazda değil" görünür: dosyayı okuyan yol yok.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
internal fun AyrintiEkGorseli(ekId: String, contentDescription: String?, modifier: Modifier = Modifier, kirp: Boolean = true) {
    Box(
        modifier
            .background(Sahne.renk.yuz)
            .semantics { if (contentDescription != null) this.contentDescription = "$contentDescription, ${EK_YOK_METNI.lowercase(TURKCE)}" },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Simge(AyrintiSimgeleri.Fotograf, aciklama = null, modifier = Modifier.size(28.dp), renk = Sahne.renk.soluk)
            Metin(EK_YOK_METNI, stil = Sahne.yazi.kucuk.copy(fontWeight = FontWeight.Medium), renk = Sahne.renk.soluk)
        }
    }
}

/**
 * Fotoğraf büyütmenin durumu (SAHNE.md §5.14): hangi fotoğraf açık ve küçük karelerin ekrandaki yerleri (büyütme
 * kareden başlar, kapanış kareye döner).
 */
@Stable
internal class FotografGosterimi {
    var acik: Int? by mutableStateOf(null)
        private set
    val kareler = mutableStateMapOf<Int, Rect>()

    fun ac(i: Int) {
        acik = i
    }

    fun kapat() {
        acik = null
    }
}

private val FOTO_SEKLI = RoundedCornerShape(20.dp)

/** Şeritteki ya da ızgaradaki fotoğraf karesi: 4:3, köşe 20, dokununca büyür. */
@Composable
internal fun FotografKaresi(e: AyrintiEki, i: Int, g: FotografGosterimi, modifier: Modifier = Modifier) {
    Box(
        modifier
            .aspectRatio(4f / 3f)
            .onGloballyPositioned { g.kareler[i] = Rect(it.positionInRoot(), it.size.toSize()) }
            .clip(FOTO_SEKLI)
            .clickable(role = Role.Button, onClickLabel = "Büyüt") { g.ac(i) }
            .semantics { contentDescription = e.aciklama },
    ) {
        AyrintiEkGorseli(e.ekId, contentDescription = null, modifier = Modifier.fillMaxSize(), kirp = true)
    }
}

/** Kareler sırayla −1.2° ve +1.4° eğik (§3.7). */
internal fun egiklik(i: Int): Float = if (i % 2 == 0) -1.2f else 1.4f

/**
 * Fotoğraf şeridi (§3.7): yatay, ortaya oturan; her kare genişliğin %72'si. [ekle] verilirse sonda kesikli
 * "Fotoğraf ekle" kutusu (%44; v3 yazması, bayrak arkasında).
 */
@Composable
internal fun FotografSeridi(fotograflar: List<AyrintiEki>, g: FotografGosterimi, bas: Dp, son: Dp, ekle: (() -> Unit)?) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val en = maxWidth * 0.72f
        val durum = rememberLazyListState()
        LazyRow(
            state = durum,
            flingBehavior = rememberSnapFlingBehavior(durum, SnapPosition.Center),
            contentPadding = PaddingValues(start = bas, end = son, top = 6.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(fotograflar, key = { _, e -> e.ekId }) { i, e ->
                FotografKaresi(e, i, g, Modifier.width(en).graphicsLayer { rotationZ = egiklik(i) })
            }
            if (ekle != null) {
                item(key = "ekle") { FotografEkleKutusu(ekle, Modifier.width(maxWidth * 0.44f).aspectRatio(0.44f / 0.72f * 4f / 3f)) }
            }
        }
    }
}

/** Kesikli "Fotoğraf ekle" kutusu. */
@Composable
internal fun FotografEkleKutusu(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val cizgi = Sahne.renk.soluk
    Box(
        modifier
            .clip(FOTO_SEKLI)
            .drawBehind {
                val k = 2.dp.toPx()
                drawRoundRect(
                    cizgi, topLeft = Offset(k / 2, k / 2), size = Size(size.width - k, size.height - k),
                    cornerRadius = CornerRadius(20.dp.toPx()),
                    style = Stroke(k, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))),
                )
            }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Simge(AyrintiSimgeleri.Fotograf, aciklama = null, modifier = Modifier.size(30.dp))
            Metin("Fotoğraf ekle", stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight.SemiBold))
        }
    }
}

/** Sekmeli ayrıntının "Fotoğraflar" sayfası: iki sütunlu, eğik kareler. */
@Composable
internal fun FotografIzgarasi(fotograflar: List<AyrintiEki>, g: FotografGosterimi, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        fotograflar.chunked(2).forEachIndexed { satir, ikili ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ikili.forEachIndexed { j, e ->
                    val i = satir * 2 + j
                    FotografKaresi(e, i, g, Modifier.weight(1f).graphicsLayer { rotationZ = egiklik(i + satir) })
                }
                if (ikili.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

private val GERI_EGRISI = CubicBezierEasing(0.4f, 0f, 0.6f, 1f)

/**
 * Fotoğraf büyütme (§5.14): koyu perde 260 ms; fotoğraf karesinden ortadaki 4:3 kutuya büyür (340 ms `YUM`);
 * dokununca 240 ms'de karesine döner. **[A]** Sıkıştırarak yakınlaştırma ve çift dokunuşla 2×; yakınken kaydırma
 * fotoğrafı gezdirir, değilken sonraki fotoğrafa geçer. Geri tuşu kapatır. Hareket azaltılmışsa anında.
 */
@Composable
internal fun FotografGosterici(g: FotografGosterimi, fotograflar: List<AyrintiEki>) {
    val hareket = Sahne.hareket
    val ilerleme = remember { Animatable(0f) }
    var cizilen by remember { mutableStateOf<Int?>(null) }
    val acik = g.acik?.takeIf { it in fotograflar.indices }
    LaunchedEffect(acik) {
        if (acik != null) {
            cizilen = acik
            ilerleme.animateTo(1f, if (hareket.azalt) snap() else tween(340, easing = dev.eren.ajanda.ekran.sahne.tema.SahneHareket.YUMUSAK))
        } else if (cizilen != null) {
            ilerleme.animateTo(0f, if (hareket.azalt) snap() else tween(240, easing = GERI_EGRISI))
            cizilen = null
        }
    }
    val ilk = cizilen ?: return
    BackHandler(enabled = acik != null) { g.kapat() }
    val yogunluk = LocalDensity.current
    var koken by remember { mutableStateOf(Offset.Zero) }
    val olcekler = remember { mutableStateMapOf<Int, Float>() }
    val sayfa = rememberPagerState(initialPage = ilk) { fotograflar.size }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { koken = it.positionInRoot() },
    ) {
        val kenar = with(yogunluk) { 16.dp.toPx() }
        val alanEn = constraints.maxWidth.toFloat()
        val alanBoy = constraints.maxHeight.toFloat()
        var en = alanEn - 2 * kenar
        var boy = en * 3f / 4f
        val sinir = alanBoy - with(yogunluk) { 180.dp.toPx() }
        if (boy > sinir) {
            boy = sinir.coerceAtLeast(100f)
            en = boy * 4f / 3f
        }
        val hedef = Rect(Offset((alanEn - en) / 2f, (alanBoy - boy) / 2f), Size(en, boy))
        // Perde: dokununca kapanır.
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = (ilerleme.value * (340f / 260f)).coerceIn(0f, 1f) }
                .background(Color(0xF0000000))
                .pointerInput(Unit) { detectTapGestures { g.kapat() } },
        )
        HorizontalPager(
            state = sayfa,
            userScrollEnabled = (olcekler[sayfa.currentPage] ?: 1f) <= 1.01f,
            modifier = Modifier
                .offset { IntOffset(hedef.left.roundToInt(), hedef.top.roundToInt()) }
                .size(with(yogunluk) { hedef.width.toDp() }, with(yogunluk) { hedef.height.toDp() })
                .graphicsLayer {
                    val p = ilerleme.value
                    val kare = g.kareler[sayfa.currentPage]?.translate(-koken.x, -koken.y)
                    val r = if (kare != null) lerp(kare, hedef, p) else hedef
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = r.left - hedef.left
                    translationY = r.top - hedef.top
                    scaleX = r.width / hedef.width
                    scaleY = r.height / hedef.height
                    alpha = if (kare != null) 1f else p
                },
        ) { i ->
            val e = fotograflar[i]
            var olcek by remember { mutableFloatStateOf(1f) }
            var kayma by remember { mutableStateOf(Offset.Zero) }
            val durum = rememberTransformableState { z, pan, _ ->
                olcek = (olcek * z).coerceIn(1f, 4f)
                kayma = if (olcek <= 1f) Offset.Zero else kayma + pan
                olcekler[i] = olcek
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { g.kapat() },
                            onDoubleTap = {
                                olcek = if (olcek > 1f) 1f else 2f
                                if (olcek == 1f) kayma = Offset.Zero
                                olcekler[i] = olcek
                            },
                        )
                    }
                    .transformable(durum, canPan = { olcek > 1f })
                    .graphicsLayer {
                        scaleX = olcek
                        scaleY = olcek
                        translationX = kayma.x
                        translationY = kayma.y
                    },
            ) {
                AyrintiEkGorseli(e.ekId, e.aciklama, Modifier.fillMaxSize(), kirp = false)
            }
        }
        val gorunur = Modifier.graphicsLayer { alpha = ilerleme.value }
        YuvarlakDugme(
            Simgeler.Kapat, aciklama = "Fotoğrafı kapat", onClick = { g.kapat() },
            modifier = gorunur.windowInsetsPadding(WindowInsets.statusBars).padding(start = 16.dp, top = 12.dp),
        )
        if (fotograflar.size > 1) {
            Box(
                gorunur
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(bottom = 28.dp)
                    .heightIn(min = 32.dp)
                    .clip(Sahne.olcu.hap)
                    .background(Color.White.copy(alpha = 0.16f))
                    .border(1.dp, Color.White.copy(alpha = 0.2f), Sahne.olcu.hap)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Metin("${sayfa.currentPage + 1} / ${fotograflar.size}", stil = Sahne.yazi.etiket, renk = Color.White)
            }
        }
    }
}
