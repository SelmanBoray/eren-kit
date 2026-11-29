package dev.eren.ajanda.ekran.sahne.kulis.notlar

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.bilesen.TostDurumu
import dev.eren.ajanda.ekran.sahne.kulis.KulisBolumu
import dev.eren.ajanda.ekran.sahne.kulis.KulisKose
import dev.eren.ajanda.ekran.sahne.kulis.KulisMetin
import dev.eren.ajanda.ekran.sahne.kulis.KulisYuvaBaglami
import dev.eren.ajanda.ekran.sahne.kulis.OgreniyorKarti
import dev.eren.ajanda.ekran.sahne.kulis.YirtikKenar
import dev.eren.ajanda.ekran.sahne.kulis.kagitDokusu
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.kulisRenk
import dev.eren.ajanda.ekran.sahne.tema.notDusme
import dev.eren.ajanda.ekran.sahne.tema.sayac
import dev.eren.ajanda.gozlem.Icgoru
import dev.eren.ajanda.gozlem.IcgoruCubugu
import dev.eren.ajanda.gozlem.IcgoruDurumu
import dev.eren.ajanda.gozlem.IcgoruKarsilastirmasi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.max

/**
 * Suflörün notları yuvası (KULIS.md §5.8). Bağlama: `KulisYuvalari(suflorunNotlari = { SuflorunNotlariBolumu(it) })`.
 * Notlar bütün sayfalarda aynı motordan gelir ([dev.eren.ajanda.ekran.sahne.kulis.KulisSayfalari.icgoruler]); hangi
 * üçünün görüneceği sayfanın gününe göre döner (§10.3).
 */
@Composable
fun SuflorunNotlariBolumu(baglam: KulisYuvaBaglami) {
    SuflorunNotlari(baglam.sayfalar.icgoruler, baglam.gun.tarih)
}

/**
 * Bölümün kendisi: başlık ve en çok üç kâğıt not. Her not suflörün kulisten uzattığı yırtık kâğıttır: Kalam cümle,
 * iki çubuklu karşılaştırma, kurşun alt satır. Not ilk kez göründüğünde yukarıdan düşer (§8.6); sağa kaydırılınca
 * uçar ve yerinde "Bu tür notu artık göstermeyeceğim. Geri al" kalır.
 *
 * - Öğreniyorsa ([IcgoruDurumu.ogreniyor]) iskeletin öğreniyor kartı çizilir (iskelet bu durumda yuvayı zaten
 *   çağırmaz; yedek olarak).
 * - Gösterilecek not yoksa (hiç örüntü çıkmadı ya da hepsi gizlendi) hiçbir şey çizilmez: boş bölüm başlığı yok
 *   (§5.1, §10.3 "tutmayan not gösterilmez").
 */
@Composable
fun SuflorunNotlari(
    durum: IcgoruDurumu,
    tarih: LocalDate,
    modifier: Modifier = Modifier,
    gizli: GizliNotlar = rememberGizliNotlar(),
    hareket: SahneHareket = Sahne.hareket,
) {
    durum.ogreniyor?.let {
        OgreniyorKarti(it, modifier)
        return
    }
    val notlar = remember(durum.icgoruler, gizli.anahtarlar, tarih) { NotSecimi.sec(durum.icgoruler, gizli.anahtarlar, tarih) }
    var bekleyen by remember { mutableStateOf<GeriAlinacak?>(null) }
    var sayac by remember { mutableIntStateOf(0) }
    val erisim = LocalAccessibilityManager.current

    bekleyen?.let { b ->
        LaunchedEffect(b.no) {
            delay(TostDurumu.sure(eylemli = true, erisim = erisim))
            if (bekleyen?.no == b.no) bekleyen = null
        }
    }
    if (notlar.isEmpty() && bekleyen == null) return

    val ogeler = remember(notlar, bekleyen) { ogeleriDiz(notlar, bekleyen) }
    KulisBolumu(
        KulisMetin.SUFLORUN_NOTLARI,
        modifier.animateContentSize(hareket.yumusak(320)),
    ) {
        ogeler.forEachIndexed { i, oge ->
            if (i > 0) Spacer(Modifier.height(NOT_ARASI))
            key(oge.anahtar) {
                when (oge) {
                    is Oge.Not -> NotKagidi(
                        icgoru = oge.icgoru,
                        sira = oge.sira,
                        egimSirasi = durum.icgoruler.indexOf(oge.icgoru),
                        tarih = tarih,
                        hareket = hareket,
                        onGizle = {
                            gizli.gizle(oge.icgoru.anahtar)
                            bekleyen = GeriAlinacak(oge.icgoru.anahtar, oge.sira, ++sayac)
                        },
                    )
                    is Oge.Serit -> GeriAlSeridi(
                        hareket = hareket,
                        onGeriAl = {
                            gizli.geriAl(oge.bekleyen.anahtar)
                            bekleyen = null
                        },
                    )
                }
            }
        }
    }
}

/** Notların arası (kâğıtların gölgesi ve eğikliği birbirine binmesin). */
private val NOT_ARASI = 6.dp

/** Gizlenen ve geri alınabilir not: [sira] kâğıdın uçtuğu yer (şerit oraya konur), [no] her gizlemede yeni. */
@Immutable
internal data class GeriAlinacak(val anahtar: String, val sira: Int, val no: Int)

private sealed interface Oge {
    val anahtar: String

    data class Not(val icgoru: Icgoru, val sira: Int) : Oge {
        override val anahtar: String get() = "not:" + icgoru.anahtar
    }

    data class Serit(val bekleyen: GeriAlinacak) : Oge {
        override val anahtar: String get() = "serit:" + bekleyen.no
    }
}

private fun ogeleriDiz(notlar: List<Icgoru>, bekleyen: GeriAlinacak?): List<Oge> {
    val l: MutableList<Oge> = notlar.mapIndexed { i, n -> Oge.Not(n, i) }.toMutableList()
    if (bekleyen != null) l.add(bekleyen.sira.coerceIn(0, l.size), Oge.Serit(bekleyen))
    return l
}

/**
 * Bir kâğıt not. Üst kenarı yırtık (bant görseli K9 yok; iskeletin izin notuyla aynı dil), `kagitKart` + doku %50,
 * iç 16 dp, durağan eğiklik ±1.5° ([NotSecimi.egim]). Dönme ekseni üst orta: kâğıt bandından asılı gibi savrulur.
 */
@Composable
private fun NotKagidi(
    icgoru: Icgoru,
    sira: Int,
    egimSirasi: Int,
    tarih: LocalDate,
    hareket: SahneHareket,
    onGizle: () -> Unit,
) {
    val r = Sahne.kulisRenk
    val y = Sahne.kulisYazi
    val yogunluk = LocalDensity.current
    val kapsam = rememberCoroutineScope()
    val gizle by rememberUpdatedState(onGizle)

    val son = remember(icgoru.anahtar, tarih, egimSirasi) { NotSecimi.egim(icgoru.anahtar, tarih, egimSirasi) }
    val bas = remember(son) { NotSecimi.dusmeBasi(son) }
    val karsilastirma = remember(icgoru) { NotMetni.karsilastirma(icgoru) }

    // 0: havada (görünmez, 24 dp yukarıda), 1: yerinde. Hareket azaltılmışsa baştan yerinde.
    val dusme = remember { Animatable(if (hareket.uzamsal) 0f else 1f) }
    val cubuk = remember { Animatable(if (hareket.uzamsal) 0f else 1f) }
    val kayma = remember { Animatable(0f) }
    val kalkis = remember { Animatable(1f) }
    var gorundu by remember { mutableStateOf(false) }
    var ucuyor by remember { mutableStateOf(false) }
    var genislik by remember { mutableStateOf(0f) }

    LaunchedEffect(gorundu) {
        if (!gorundu || dusme.value >= 1f) return@LaunchedEffect
        delay(sira * KADEME_MS)
        launch { dusme.animateTo(1f, hareket.notDusme()) }
        delay(CUBUK_GECIKMESI_MS)
        cubuk.animateTo(1f, hareket.sayac())
    }

    fun uc(hiz: Float) {
        if (ucuyor) return
        ucuyor = true
        kapsam.launch {
            if (hareket.uzamsal) {
                launch { kalkis.animateTo(0f, tween(UCUS_MS, delayMillis = UCUS_MS / 4)) }
                val sure = if (hiz > 0f) (UCUS_MS * 0.75f).toInt() else UCUS_MS
                kayma.animateTo(max(genislik, 1f) * 1.3f, tween(sure, easing = FastOutLinearInEasing))
            } else {
                kalkis.animateTo(0f, hareket.solma())
            }
            gizle()
        }
    }

    val yirmiDort = with(yogunluk) { 24.dp.toPx() }
    val gorunurEsik = with(yogunluk) { 48.dp.toPx() }
    val hizEsigi = with(yogunluk) { 900.dp.toPx() }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .onSizeChanged { genislik = it.width.toFloat() }
            .onGloballyPositioned { k ->
                if (!gorundu) {
                    val b = k.boundsInWindow()
                    if (b.height > 0f && b.height >= minOf(gorunurEsik, k.size.height * 0.25f)) gorundu = true
                }
            }
            .graphicsLayer {
                val p = dusme.value
                val oran = NotSecimi.kaydirmaOrani(kayma.value, genislik)
                transformOrigin = TransformOrigin(0.5f, 0f)
                translationX = kayma.value
                translationY = -yirmiDort * (1f - p)
                rotationZ = bas + (son - bas) * p + UCUS_DONMESI * oran
                alpha = (p / 0.35f).coerceIn(0f, 1f) * kalkis.value * (1f - 0.45f * oran)
            }
            .pointerInput(icgoru.anahtar) {
                awaitEachGesture {
                    val ilk = awaitFirstDown(requireUnconsumed = false)
                    if (ucuyor) return@awaitEachGesture
                    var asim = 0f
                    // Yalnız sağa kaydırma notundur; sola ve dikey hareket sayfaya (pager, kaydırma) kalır.
                    val tetik = awaitHorizontalTouchSlopOrCancellation(ilk.id) { d, a ->
                        if (a > 0f) {
                            d.consume()
                            asim = a
                        }
                    } ?: return@awaitEachGesture
                    val izci = VelocityTracker()
                    izci.addPosition(tetik.uptimeMillis, tetik.position)
                    var x = (kayma.value + asim).coerceAtLeast(0f)
                    kapsam.launch { kayma.snapTo(x) }
                    val bitti = horizontalDrag(tetik.id) { d ->
                        x = (x + d.positionChange().x).coerceAtLeast(0f)
                        izci.addPosition(d.uptimeMillis, d.position)
                        d.consume()
                        val hedef = x
                        kapsam.launch { kayma.snapTo(hedef) }
                    }
                    val hiz = if (bitti) izci.calculateVelocity().x else 0f
                    if (bitti && NotSecimi.ucsunMu(x, genislik, hiz, hizEsigi)) {
                        uc(hiz)
                    } else {
                        kapsam.launch { kayma.animateTo(0f, hareket.yayHizli()) }
                    }
                }
            }
            .clearAndSetSemantics {
                testTag = notEtiketi(icgoru.anahtar)
                contentDescription = NotMetni.okunus(icgoru)
                customActions = listOf(
                    CustomAccessibilityAction(NotMetni.GIZLE_EYLEMI) {
                        uc(0f)
                        true
                    },
                )
            },
    ) {
        // Yırtık kenarın gölgesi: aynı kenar görseli gölge renginde, 1 dp yukarıda; açık temada kâğıt zeminden ayrılsın.
        // Komşu notlar aynı yırtığı taşımasın: her ikinci not kenarı aynalanmış.
        Box(Modifier.fillMaxWidth().height(YIRTIK_BOY).graphicsLayer { scaleX = if (egimSirasi % 2 == 1) -1f else 1f }) {
            YirtikKenar(Modifier.fillMaxWidth().height(YIRTIK_BOY).offset(y = (-1).dp), zemin = r.golge.copy(alpha = r.golge.alpha * 0.6f), doku = 0f)
            YirtikKenar(Modifier.fillMaxWidth().height(YIRTIK_BOY), zemin = r.kagitKart, doku = 0.5f)
        }
        Column(
            Modifier
                .fillMaxWidth()
                .shadow(3.dp, ALT_KOSE, ambientColor = r.golge, spotColor = r.golge)
                .kagitDokusu(zemin = r.kagitKart, doku = 0.5f)
                .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 16.dp),
        ) {
            Metin(icgoru.metin, stil = y.elNotu, renk = r.murekkep)
            if (karsilastirma != null) {
                Spacer(Modifier.height(14.dp))
                Cubuklar(karsilastirma) { cubuk.value }
            }
            Spacer(Modifier.height(12.dp))
            Metin(NotMetni.alt(icgoru.gunSayisi), stil = y.kucuk, renk = r.kursun)
        }
    }
}

private val ALT_KOSE = RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp)
private val YIRTIK_BOY = 22.dp

/** Notlar arası düşüş kademesi (§8.6). */
private const val KADEME_MS = 120L

/** Çubukların, kâğıt düşmeye başladıktan sonra çizilmeye başlaması (kâğıt otururken mürekkep akar). */
private const val CUBUK_GECIKMESI_MS = 240L

/** Kaydırılan kâğıdın uçuşu. */
private const val UCUS_MS = 300
private const val UCUS_DONMESI = 12f

/**
 * İki çubuklu karşılaştırma (§5.8): her satır en az 20 dp; etiket (`kucuk`, 120 dp) + çubuk (8 dp; üstteki
 * `murekkep`, alttaki `kursun` %60) + değer (`deger`). İki satırın çubuk alanı eşit genişliktedir (değer sütunu
 * uzun değerin genişliğinde), boyları aynı ölçekle karşılaştırılabilir. Yazı ölçeği ≥ 1.3'te etiket çubuğun üstüne
 * çıkar. Çubuklar veri çizimidir (kodla); [ilerleme] 0 → 1 boyunca soldan uzarlar.
 */
@Composable
private fun Cubuklar(k: IcgoruKarsilastirmasi, ilerleme: () -> Float) {
    val r = Sahne.kulisRenk
    val y = Sahne.kulisYazi
    val yogunluk = LocalDensity.current
    val buyuk = yogunluk.fontScale >= 1.3f
    val olcer = rememberTextMeasurer()
    val degerEn = remember(k, yogunluk.fontScale, olcer) {
        val px = max(olcer.measure(k.ust.yazi, y.deger).size.width, olcer.measure(k.alt.yazi, y.deger).size.width)
        with(yogunluk) { px.toDp() } + 2.dp
    }
    Column {
        CubukSatir(k.ust, NotMetni.oran(k, k.ust), r.murekkep, degerEn, buyuk, ilerleme)
        Spacer(Modifier.height(if (buyuk) 8.dp else 4.dp))
        CubukSatir(k.alt, NotMetni.oran(k, k.alt), r.kursun.copy(alpha = 0.6f), degerEn, buyuk, ilerleme)
    }
}

@Composable
private fun CubukSatir(s: IcgoruCubugu, oran: Float, renk: Color, degerEn: Dp, buyuk: Boolean, ilerleme: () -> Float) {
    val r = Sahne.kulisRenk
    val y = Sahne.kulisYazi
    val cubukVeDeger = @Composable {
        Row(Modifier.fillMaxWidth().heightIn(min = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!buyuk) {
                Metin(s.etiket, Modifier.width(ETIKET_EN).padding(end = 8.dp), stil = y.kucuk, renk = r.kursun)
            }
            Canvas(Modifier.weight(1f).height(8.dp)) {
                val enAz = if (oran > 0f) 3.dp.toPx() else 0f
                val w = max(size.width * oran, enAz) * ilerleme().coerceIn(0f, 1.2f)
                if (w > 0f) drawRoundRect(renk, size = Size(w.coerceAtMost(size.width), size.height), cornerRadius = CornerRadius(1.5.dp.toPx()))
            }
            Metin(
                s.yazi,
                Modifier.padding(start = 10.dp).width(degerEn),
                stil = y.deger.copy(textAlign = TextAlign.End),
                renk = r.murekkep,
                satirSiniri = 1,
            )
        }
    }
    if (buyuk) {
        Column(Modifier.fillMaxWidth()) {
            Metin(s.etiket, stil = y.kucuk, renk = r.kursun)
            cubukVeDeger()
        }
    } else {
        cubukVeDeger()
    }
}

private val ETIKET_EN = 120.dp

/**
 * Uçan kâğıdın yerinde kalan kurşun kalem satırı (§5.8, §10.9): Kalam "Bu tür notu artık göstermeyeceğim." ve
 * "Geri al" (48 dp dokunma alanı). Tost süresince (eylemli 4,2 sn; TalkBack açıksa sistemin önerdiği) durur.
 * TalkBack kibar canlı bölge olarak okur.
 */
@Composable
private fun GeriAlSeridi(hareket: SahneHareket, onGeriAl: () -> Unit) {
    val r = Sahne.kulisRenk
    val y = Sahne.kulisYazi
    val gorunur = remember { Animatable(0f) }
    LaunchedEffect(Unit) { gorunur.animateTo(1f, hareket.solma()) }
    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = gorunur.value
                rotationZ = -1f
            }
            .semantics {
                liveRegion = LiveRegionMode.Polite
                testTag = GERI_AL_SERIDI
            }
            .padding(start = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Metin(NotMetni.GIZLENDI, Modifier.weight(1f), stil = y.elNotuKucuk, renk = r.kursun)
        Box(
            Modifier
                .heightIn(min = 48.dp)
                .widthIn(min = 48.dp)
                .clip(KulisKose)
                .clickable(role = Role.Button, onClick = onGeriAl)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Metin(NotMetni.GERI_AL, stil = y.dugme.copy(textDecoration = TextDecoration.Underline), renk = r.murekkep, satirSiniri = 1)
        }
    }
}

/** Notun test etiketi (anahtarla). */
fun notEtiketi(anahtar: String): String = "kulis_not_$anahtar"

const val GERI_AL_SERIDI = "kulis_not_geri_al"
