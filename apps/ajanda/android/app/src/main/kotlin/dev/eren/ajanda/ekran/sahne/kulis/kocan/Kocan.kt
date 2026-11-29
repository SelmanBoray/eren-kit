package dev.eren.ajanda.ekran.sahne.kulis.kocan

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.eren.ajanda.ekran.sahne.kulis.KulisMetin
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.kulisRenk
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Ön yüze dokununca kâğıdın hafifçe kalkıp oturduğu açı (derece): "bunun bir arkası var" ipucu. */
private const val GOZ_ATMA = 16f

/** Arka yüz bu kadar sonra kendiliğinden döner (§8.5). */
internal const val GERI_DONME_MS = 4_000L

/** TalkBack özel eylemleri (§12). */
internal const val SON_YEDI_GUNU_GOSTER = "Son yedi günü göster"
internal const val ON_YUZU_GOSTER = "Ön yüzü göster"

internal fun kocanEtiketi(tur: KocanTuru) = "kulis_kocan_" + tur.name.lowercase()

/**
 * Koçanda o an yazan sayı (sayarken ara değer). TalkBack bunu okumaz (okunuş son değerdir); testler girişteki
 * saymayı bununla görür.
 */
internal val GosterilenDeger = SemanticsPropertyKey<Int>("KocanGosterilen")

/**
 * Tek koçan (§5.5, §7.1, §8.5, §12). Ön yüz: büyük sayı, ad, kurşun kalem farkı; alta yaslı. Uzun basınca (ya da
 * TalkBack özel eylemiyle) kâğıt döner (`rotationY` 0 → 180°, `oturma`, kamera 12 × yoğunluk) ve arka yüzde son
 * 7 günün çubukları büyür; tekrar uzun basınca ya da 4 sn sonra geri döner. Hareketi azaltta dönme yok: arka yüz
 * 150 ms solmayla gelir. Kısa dokunuş: kaynağı kapalı koçanda Kulisin kaynakları; arka yüzü olan koçanda kâğıt
 * 16° kalkıp oturur (dönebildiğinin ipucu; azaltta yok). Uzun basma `LongPress` titreşimi verir.
 *
 * @param ilerleme giriş sayacının ilerlemesi (0..1; §8.2); büyük sayı `deger × ilerleme`, fark son %15'te belirir.
 * @param egim kâğıdın el ile yapıştırılmış eğikliği (derece, sabit).
 */
@Composable
internal fun Kocan(
    model: KocanModeli,
    ilerleme: () -> Float,
    egim: Float,
    enAzYukseklik: Dp,
    kaynaklaraGit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hareket = Sahne.hareket
    val dokunsal = LocalHapticFeedback.current
    val kapsam = rememberCoroutineScope()
    val gecmis = model.gecmis
    var cevrik by remember { mutableStateOf(false) }
    var sira by remember { mutableIntStateOf(0) }
    val donus = remember { Animatable(0f) }
    val solma = remember { Animatable(0f) }
    val buyume = remember { Animatable(0f) }

    fun cevir(hedef: Boolean) {
        if (gecmis == null) return
        cevrik = hedef
        sira++
        kapsam.launch {
            if (hareket.uzamsal) donus.animateTo(if (hedef) 180f else 0f, hareket.oturma()) else solma.animateTo(if (hedef) 1f else 0f, hareket.solma(150))
            if (!hedef) buyume.snapTo(0f)
        }
        if (hedef) {
            kapsam.launch {
                if (hareket.uzamsal) {
                    delay(140)
                    buyume.animateTo(1f, hareket.yumusak(420))
                } else {
                    buyume.snapTo(1f)
                }
            }
        }
    }

    fun gozAt() {
        if (!hareket.uzamsal || cevrik || gecmis == null) return
        kapsam.launch {
            donus.animateTo(GOZ_ATMA, tween(110, easing = SahneHareket.YUMUSAK))
            donus.animateTo(0f, hareket.oturma())
        }
    }

    LaunchedEffect(sira) {
        if (cevrik) {
            delay(GERI_DONME_MS)
            cevir(false)
        }
    }

    Box(
        modifier
            .heightIn(min = enAzYukseklik)
            .clearAndSetSemantics {
                testTag = kocanEtiketi(model.tur)
                model.deger?.let { this[GosterilenDeger] = sayacDegeri(it, ilerleme()) }
                contentDescription = if (cevrik && gecmis != null) gecmis.okunus else model.okunus
                if (model.kaynagaGider) {
                    onClick(label = KulisMetin.KULISIN_KAYNAKLARI) { kaynaklaraGit(); true }
                }
                if (gecmis != null) {
                    customActions = listOf(
                        CustomAccessibilityAction(if (cevrik) ON_YUZU_GOSTER else SON_YEDI_GUNU_GOSTER) { cevir(!cevrik); true },
                    )
                }
            },
        propagateMinConstraints = true,
    ) {
        Box(
            Modifier
                .graphicsLayer { rotationZ = egim }
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = LocalIndication.current,
                    hapticFeedbackEnabled = false,
                    onLongClick = if (gecmis != null) ({
                        dokunsal.performHapticFeedback(HapticFeedbackType.LongPress)
                        cevir(!cevrik)
                    }) else null,
                    onClick = { if (model.kaynagaGider) kaynaklaraGit() else gozAt() },
                ),
            propagateMinConstraints = true,
        ) {
            OnYuz(
                model,
                ilerleme,
                Modifier.fillMaxWidth().graphicsLayer {
                    val d = donus.value
                    rotationY = d
                    cameraDistance = KAMERA
                    alpha = if (d > 90f) 0f else 1f - solma.value
                },
            )
            if (gecmis != null) {
                ArkaYuz(
                    gecmis,
                    { buyume.value },
                    Modifier.matchParentSize().graphicsLayer {
                        val d = donus.value
                        rotationY = d - 180f
                        cameraDistance = KAMERA
                        alpha = if (d > 90f) 1f else solma.value
                    },
                )
            }
        }
    }
}

/** §8.5: `cameraDistance = 12 × density` (Compose bu değeri yoğunlukla kendisi çarpar). */
private const val KAMERA = 12f

@Composable
private fun OnYuz(model: KocanModeli, ilerleme: () -> Float, modifier: Modifier) {
    val r = Sahne.kulisRenk
    val y = Sahne.kulisYazi
    KocanKagidi(kenarSagda = false, modifier) {
        Column(Modifier.align(Alignment.BottomStart).padding(start = KENAR + 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)) {
            BuyukSayi(model, ilerleme)
            Spacer(Modifier.height(3.dp))
            Metin(model.ad, stil = y.kocanAd, renk = r.kursun)
            model.eksik?.let { KocanMetni.eksikMetni(it) }?.let { e ->
                Metin(
                    e,
                    stil = y.kucuk.copy(textDecoration = if (model.kaynagaGider) TextDecoration.Underline else null),
                    renk = r.murekkep,
                )
            }
            model.fark?.let { f ->
                Spacer(Modifier.height(6.dp))
                Metin(f, Modifier.graphicsLayer { alpha = farkSaydamligi(ilerleme()) }, stil = y.elNotuKucuk, renk = r.kursun)
            }
        }
    }
}

/** Fark, sayaç son %15'indeyken kalemle yazılır gibi belirir. */
internal fun farkSaydamligi(p: Float): Float = if (p >= 1f) 1f else ((p - 0.85f) / 0.15f).coerceIn(0f, 1f)

private val BIRIM = SpanStyle(fontSize = 0.5.em, fontWeight = FontWeight(600), letterSpacing = 0.sp)

private fun parcalardan(p: List<KocanMetni.Parca>): AnnotatedString = buildAnnotatedString {
    p.forEach { if (it.birim) withStyle(BIRIM) { append(it.metin) } else append(it.metin) }
}

/** Sayarken gösterilen değer. */
internal fun sayacDegeri(deger: Int, p: Float): Int = (deger * p.coerceIn(0f, 1f)).roundToInt()

/**
 * Büyük sayı (`kocanSayi`, "sa"/"dk" 15 sp 600). Sığmazsa son değerin genişliğine göre bütün olarak küçülür (en çok
 * %70'e); ölçek son değerden alındığı için sayarken boy zıplamaz.
 */
@Composable
private fun BuyukSayi(model: KocanModeli, ilerleme: () -> Float) {
    val r = Sahne.kulisRenk
    val stil = Sahne.kulisYazi.kocanSayi.copy(color = if (model.deger == null) r.kursun else r.murekkep)
    val son = remember(model) { parcalardan(KocanMetni.buyukSayi(model.tur, model.deger, model.payda)) }
    Layout(
        content = {
            BasicText(son, style = stil, maxLines = 1, softWrap = false)
            val p = ilerleme()
            val simdi = if (p >= 1f || model.deger == null) son
            else parcalardan(KocanMetni.buyukSayi(model.tur, sayacDegeri(model.deger, p), model.payda))
            BasicText(simdi, style = stil, maxLines = 1, softWrap = false)
        },
        measurePolicy = SigdiranSayi,
    )
}

/** Sığmayan sayının ölçeği: son değerin genişliği [en]'e göre, en çok %70'e. */
private fun sigdirmaOlcegi(sonGenislik: Int, en: Int): Float =
    if (en != Constraints.Infinity && sonGenislik > en) max(0.7f, en.toFloat() / sonGenislik) else 1f

/**
 * İlk çocuk son değer (yalnız ölçülür), ikincisi o an yazan değer (ölçeklenip yerleşir). İçsel boylar da aynı ölçekle
 * verilir: satırdaki koçanların eşit boyu (`IntrinsicSize.Min`) buna dayanır.
 */
private object SigdiranSayi : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val serbest = Constraints()
        val sonY = measurables[0].measure(serbest)
        val simdiY = measurables[1].measure(serbest)
        val olcek = sigdirmaOlcegi(sonY.width, constraints.maxWidth)
        val g = min((sonY.width * olcek).roundToInt(), constraints.maxWidth)
        val h = (simdiY.height * olcek).roundToInt()
        return layout(g, h) {
            simdiY.placeWithLayer(0, h - simdiY.height) {
                scaleX = olcek
                scaleY = olcek
                transformOrigin = TransformOrigin(0f, 1f)
            }
        }
    }

    private fun boy(m: List<IntrinsicMeasurable>, en: Int): Int {
        val olcek = sigdirmaOlcegi(m[0].maxIntrinsicWidth(Constraints.Infinity), en)
        return (m[1].minIntrinsicHeight(Constraints.Infinity) * olcek).roundToInt()
    }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) = boy(measurables, width)
    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) = boy(measurables, width)
    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int) =
        (measurables[0].maxIntrinsicWidth(height) * 0.7f).roundToInt()
    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int) =
        measurables[0].maxIntrinsicWidth(height)
}

/** Arka yüz (§5.5): son 7 günün çubukları, ortalama çizgisi ve "7 günlük ortalama". Yırtık kenar sağda. */
@Composable
private fun ArkaYuz(g: KocanGecmisi, buyume: () -> Float, modifier: Modifier) {
    val r = Sahne.kulisRenk
    val y = Sahne.kulisYazi
    KocanKagidi(kenarSagda = true, modifier) {
        Column(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = KENAR + 12.dp, top = 12.dp, bottom = 12.dp)) {
            Cubuklar(g, buyume, Modifier.fillMaxWidth().height(40.dp))
            Spacer(Modifier.height(8.dp))
            Metin(g.ortalamaSatiri, stil = y.kucuk, renk = r.kursun)
            Metin(g.ortalamaDegeri, stil = y.deger, renk = r.murekkep)
        }
    }
}

/**
 * Yedi çubuk, 6 dp (§5.5): koçanın günü `murekkep`, öncekiler `kursun` %50; veri olmayan gün tabanda kısa bir iz.
 * Kesikli çizgi ortalamadır (çubuklar büyüdükçe belirir).
 */
@Composable
private fun Cubuklar(g: KocanGecmisi, buyume: () -> Float, modifier: Modifier) {
    val r = Sahne.kulisRenk
    Canvas(modifier) {
        val b = buyume()
        val en = 6.dp.toPx()
        val ara = ((size.width - en * 7) / 6f).coerceIn(2.dp.toPx(), 9.dp.toPx())
        val enCok = max(g.degerler.maxOf { it ?: 0 }, g.ortalama).coerceAtLeast(1)
        val taban = size.height
        g.degerler.forEachIndexed { i, v ->
            val x = i * (en + ara)
            val renk = if (i == g.degerler.lastIndex) r.murekkep else r.kursun.copy(alpha = 0.5f)
            when {
                v == null -> drawRect(r.kursun.copy(alpha = 0.3f), Offset(x, taban - 1.dp.toPx()), Size(en, 1.dp.toPx()))
                else -> {
                    val h = max(if (v > 0) 2.dp.toPx() else 1.dp.toPx(), v.toFloat() / enCok * size.height * b)
                    drawRect(renk, Offset(x, taban - h), Size(en, h))
                }
            }
        }
        val oy = taban - g.ortalama.toFloat() / enCok * size.height
        val son = 6 * (en + ara) + en
        drawLine(
            r.kursun.copy(alpha = 0.85f * b),
            Offset(-2.dp.toPx(), oy),
            Offset(son + 2.dp.toPx(), oy),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.5.dp.toPx())),
        )
    }
}
