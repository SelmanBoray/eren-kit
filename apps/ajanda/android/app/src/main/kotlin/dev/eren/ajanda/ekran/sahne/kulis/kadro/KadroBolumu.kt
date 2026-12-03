package dev.eren.ajanda.ekran.sahne.kulis.kadro

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.kulis.KulisBolumBasligi
import dev.eren.ajanda.ekran.sahne.kulis.KulisKose
import dev.eren.ajanda.ekran.sahne.kulis.KulisMetin
import dev.eren.ajanda.ekran.sahne.kulis.KulisYuvaBaglami
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaGrubu
import dev.eren.ajanda.ekran.sahne.kulis.halka.digerFircasi
import dev.eren.ajanda.ekran.sahne.kulis.halka.halkaRenkleri
import dev.eren.ajanda.ekran.sahne.kulis.kagitDokusu
import dev.eren.ajanda.ekran.sahne.tema.KulisRenkleri
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.kulisRenk
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Bölümün test etiketi. */
const val KADRO_BOLUMU = "kulisKadro"

/** Bir kadro satırının test etiketi. */
fun kadroSatiriEtiketi(paket: String) = "kulisKadro:$paket"

/** Satırın en az yüksekliği (§5.7). */
private val SATIR_BOYU = 52.dp
private val CUBUK_BOYU = 6.dp
private val CUBUK_UCU = 3.dp

/** Seçim kartının satırın iki yanından taşması (kâğıt şerit satırın altına serilir). */
private val KART_TASMASI = 8.dp

/** Giriş bitti: zaman çizelgesinin her öğesi son hâlinde. */
private const val BITTI = 100_000f

/**
 * Kadro (KULIS.md §5.7): günün en uzun beş uygulaması, basılı bir oyun programındaki oyuncu listesi gibi. Her satır:
 * gerçek simge, ad, altında grup renginde ince bir mürekkep çizgisi (boyu en uzun oyuncuya göre), sağda sabit genişlikte
 * bir değer sütunu ("1 sa 05 dk" ve altında "9 oturum"). Satırlar arası 1 dp `oluk` çizgi.
 *
 * - **Dokunma** (§7.1): satır seçilir, seçimi [LocalKadroVurgusu] halkaya taşır ([kadroSecimi]); öteki çubuklar
 *   %25'e iner (`solma` 240). Seçili satırın altına kâğıt kart serilir; seçim satırdan satıra geçerken kart `oturma`
 *   yayıyla kayar. Aynı satıra ya da bölümün boş yerine dokununca bırakılır.
 * - **Giriş** (§8.2 "görünür olunca"): yalnız Kulis'in açıldığı sayfada ve giriş oynarken; bölüm görünür olunca özet
 *   ve satırlar 60 ms kademeyle belirir (saydamlık, 8 dp yükselme, `yumusak` 360), çubuklar 120 ms sonra 0'dan boyuna
 *   uzar (`sayac` 700). Gün değiştirince, ikinci açılışta ve "hareketi azalt"ta her şey son hâlinde (§8.8, §9).
 * - **Boş kadro** (izin var, bir dakikayı dolduran uygulama yok): özet ve tek `govde` satırı.
 * - İzin yokken iskelet bu yuvayı çağırmaz, yerine izin notunu koyar.
 */
@Composable
fun KadroBolumu(baglam: KulisYuvaBaglami) = KadroBolumu(baglam, rememberKadroGirisi(baglam))

/**
 * Kadronun giriş saati (ms, girişin başından; [BITTI] son hâli). [oynasin] yanlışsa baştan bitmiştir. [gorundu]
 * bölüm ilk kez görünür olunca doğrulanır.
 */
@Stable
internal class KadroGirisi(val oynasin: Boolean) {
    val saat = Animatable(if (oynasin) 0f else BITTI)
    var gorundu by mutableStateOf(false)
    val bitti: Boolean get() = saat.value >= BITTI
}

/** Gün başına bir giriş: Kulis'in açıldığı sayfada ve hareket azaltılmamışsa oynar (§8.2, §8.8, §9). */
@Composable
internal fun rememberKadroGirisi(baglam: KulisYuvaBaglami): KadroGirisi {
    val uzamsal = Sahne.hareket.uzamsal
    return remember(baglam.gun.tarih) { KadroGirisi(baglam.girisOynasin && uzamsal) }
}

@Composable
internal fun KadroBolumu(baglam: KulisYuvaBaglami, giris: KadroGirisi) {
    val gun = baglam.gun
    val tarih = gun.tarih
    val r = Sahne.kulisRenk
    val y = Sahne.kulisYazi
    val vurgu = LocalKadroVurgusu.current

    val oyuncular = remember(gun.kadro) { KadroHesap.diz(gun.kadro) }
    val suruyor = !gun.kapanmis
    val ozet = remember(gun.kocanlar.acilis, gun.ilkDokunusDk, gun.sonEkranDk, suruyor, gun.gorunum.ozet.pc) {
        val pc = gun.gorunum.ozet.pc
        val pcCumlesi = KadroMetni.pcCumlesi(pc?.ilk?.toLocalTime(), pc?.son?.toLocalTime())
        listOfNotNull(KadroMetni.ozet(gun.kocanlar.acilis, gun.ilkDokunusDk, gun.sonEkranDk, suruyor), pcCumlesi)
            .joinToString(" ").ifEmpty { null }
    }
    val secili = vurgu.paket(tarih)?.takeIf { p -> oyuncular.any { it.paket == p } }
    // Sayfa atılınca (gün uzaklaşınca, Kulis kapanınca) seçim de gider: halka eski seçimi taşımasın.
    DisposableEffect(vurgu, tarih) { onDispose { vurgu.birak(tarih) } }

    val girisSaati by rememberUpdatedState(baglam.girisSaati)
    val satirSayisi by rememberUpdatedState(oyuncular.size)
    LaunchedEffect(giris, giris.gorundu) {
        if (giris.gorundu && !giris.bitti) {
            // Kulis açılırken bölüm zaten görünürse kâğıt yerine oturmadan oynamasın.
            while (girisSaati() < KadroHesap.KAGIT_OTURDU_MS) withFrameMillis { }
            val son = KadroHesap.girisSuresi(satirSayisi)
            giris.saat.animateTo(son.toFloat(), tween(son, easing = LinearEasing))
            giris.saat.snapTo(BITTI)
        }
    }
    val t: () -> Float = { giris.saat.value }

    Column(
        Modifier
            .fillMaxWidth()
            .testTag(KADRO_BOLUMU)
            .then(
                if (giris.oynasin) Modifier.onVisibilityChanged(minFractionVisible = 0.2f) { if (it) giris.gorundu = true }
                else Modifier,
            )
            // Satırların tüketmediği dokunma (başlık, özet, boşluk) seçimi bırakır.
            .pointerInput(vurgu, tarih) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    if (waitForUpOrCancellation() != null) vurgu.birak(tarih)
                }
            },
    ) {
        KulisBolumBasligi(KulisMetin.KADRO)
        ozet?.let {
            Metin(it, Modifier.fillMaxWidth().belirme(t, 0), stil = y.govde, renk = r.kursun)
            Spacer(Modifier.height(12.dp))
        }
        if (oyuncular.isEmpty()) {
            Metin(KadroMetni.bos(suruyor), Modifier.fillMaxWidth().belirme(t, 1), stil = y.govde, renk = r.kursun)
        } else {
            KadroListesi(oyuncular, secili, t, onSec = { vurgu.degistir(tarih, it) })
        }
    }
}

/** Zaman çizelgesindeki [sira]'da belirme: saydamlık 0 → 1, 8 dp aşağıdan (yalnız çizim; yeniden oluşturma yok). */
private fun Modifier.belirme(t: () -> Float, sira: Int): Modifier = graphicsLayer {
    val p = KadroHesap.satirIlerlemesi(t(), sira)
    alpha = p
    translationY = (1f - p) * 8.dp.toPx()
}

@Immutable
private data class SatirYeri(val ust: Float, val boy: Float)

@Composable
private fun KadroListesi(oyuncular: List<KadroOyuncusu>, secili: String?, t: () -> Float, onSec: (String) -> Unit) {
    val r = Sahne.kulisRenk
    val hareket = Sahne.hareket
    val degerEn = degerSutunuGenisligi(oyuncular)
    val yerler = remember { mutableStateMapOf<String, SatirYeri>() }

    // Seçim kartı: kâğıt şerit seçili satırın altına serilir; satırdan satıra kayar.
    val kartUst = remember { Animatable(0f) }
    val kartBoy = remember { Animatable(0f) }
    val kartSaydam = remember { Animatable(0f) }
    val hedef = secili?.let { yerler[it] }
    LaunchedEffect(secili, hedef) {
        if (hedef == null) {
            kartSaydam.animateTo(0f, hareket.solma())
        } else if (kartSaydam.value < 0.05f || !hareket.uzamsal) {
            kartUst.snapTo(hedef.ust)
            kartBoy.snapTo(hedef.boy)
            kartSaydam.animateTo(1f, hareket.solma())
        } else {
            coroutineScope {
                launch { kartUst.animateTo(hedef.ust, hareket.oturma()) }
                launch { kartBoy.animateTo(hedef.boy, hareket.oturma()) }
                launch { kartSaydam.animateTo(1f, hareket.solma()) }
            }
        }
    }

    Box(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .layout { m, c ->
                    val tasma = KART_TASMASI.roundToPx()
                    val w = c.maxWidth + 2 * tasma
                    val p = m.measure(Constraints.fixed(w, kartBoy.value.roundToInt().coerceAtLeast(0)))
                    layout(c.maxWidth, 0) { p.place(-tasma, kartUst.value.roundToInt()) }
                }
                .graphicsLayer { alpha = kartSaydam.value }
                .clip(KulisKose)
                .kagitDokusu(zemin = r.kagitKart, doku = 0.5f),
        )
        Column(Modifier.fillMaxWidth()) {
            oyuncular.forEachIndexed { i, o ->
                if (i > 0) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .belirme(t, i + 1)
                            .background(r.oluk),
                    )
                }
                OyuncuSatiri(
                    o = o,
                    sira = i + 1,
                    secili = secili,
                    degerEn = degerEn,
                    t = t,
                    onSec = onSec,
                    modifier = Modifier.onPlaced { k ->
                        val yer = SatirYeri(k.positionInParent().y, k.size.height.toFloat())
                        if (yerler[o.paket] != yer) yerler[o.paket] = yer
                    },
                )
            }
        }
    }
}

/**
 * Bir oyuncunun satırı (en az 52 dp): simge 32 dp, 12 dp, ad (`satirAd`, tek satır "…") ve 4 dp altında 6 dp çubuk;
 * sağda [degerEn] genişliğinde değer sütunu. TalkBack tek düğüm: "{uygulama}, 1 saat 5 dakika, 9 oturum.", seçili
 * durum `selected` (§12).
 */
@Composable
private fun OyuncuSatiri(
    o: KadroOyuncusu,
    sira: Int,
    secili: String?,
    degerEn: Dp,
    t: () -> Float,
    onSec: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val r = Sahne.kulisRenk
    val y = Sahne.kulisYazi
    val hareket = Sahne.hareket
    val seciliMi = o.paket == secili
    val soluk by animateFloatAsState(if (secili != null && !seciliMi) SOLUK else 1f, hareket.solma(), label = "kadroSoluk")
    // Bugün dakikada bir yeni süre gelir: çubuk yeni boyuna yavaşça uzar.
    val oran by animateFloatAsState(o.oran, hareket.yumusak(600), label = "kadroOran")
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = SATIR_BOYU)
            .belirme(t, sira)
            .selectable(selected = seciliMi, onClick = { onSec(o.paket) })
            .semantics { contentDescription = KadroMetni.cihazliOkunus(o) }
            .testTag(kadroSatiriEtiketi(o.paket)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UygulamaSimgesi(o.paket, KadroMetni.basHarf(o))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).clearAndSetSemantics { }) {
            Metin(o.ad, stil = y.satirAd, renk = if (o.adBilinmiyor) r.kursun else r.murekkep, satirSiniri = 1)
            o.cihaz?.let { Metin(it, stil = y.kucuk, renk = r.kursun, satirSiniri = 1) }
            Spacer(Modifier.height(4.dp))
            Cubuk(o.grup, { oran }, { KadroHesap.cubukIlerlemesi(t(), sira) }, { soluk })
        }
        Spacer(Modifier.width(12.dp))
        Column(
            Modifier.width(degerEn).clearAndSetSemantics { },
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.Center,
        ) {
            Metin(KadroMetni.sure(o.dk), stil = y.deger.copy(textAlign = TextAlign.End), renk = r.murekkep, satirSiniri = 1)
            KadroMetni.oturum(o.oturum)?.let {
                Metin(it, stil = y.kucuk.copy(textAlign = TextAlign.End), renk = r.kursun, satirSiniri = 1)
            }
        }
    }
}

/** Seçim varken öteki çubukların saydamlığı (halkada öteki dilimler %20; kadroda okunur kalsın diye %25). */
private const val SOLUK = 0.25f

/**
 * Grup renginde ince çubuk: 6 dp, uç 3 dp yuvarlak, boy = süre / en uzun × sütun genişliği; çok kısa süre en az bir
 * nokta (6 dp) olarak görünür. "Diğer" halkadaki gibi 45° taranır (renk körlüğünde "Oku ve üret"ten ayrılsın).
 */
@Composable
private fun Cubuk(grup: HalkaGrubu, oran: () -> Float, ilerleme: () -> Float, saydam: () -> Float) {
    val r = Sahne.kulisRenk
    val hr = halkaRenkleri()
    val tarama = with(LocalDensity.current) { 3.dp.toPx() }
    val firca: Brush = remember(grup, r, hr, tarama) {
        if (grup == HalkaGrubu.DIGER) digerFircasi(hr, tarama) else SolidColor(r.grupRengi(grup))
    }
    Canvas(Modifier.fillMaxWidth().height(CUBUK_BOYU)) {
        val p = ilerleme()
        if (p <= 0f) return@Canvas
        // Girişte kalem önce bir nokta koyar (solarak belirir), sonra çizgiyi boyuna çeker.
        val hedef = maxOf(size.height, oran() * size.width)
        val w = size.height + (hedef - size.height) * p
        val murekkep = (p * 4f).coerceAtMost(1f)
        drawRoundRect(firca, size = Size(w, size.height), cornerRadius = CornerRadius(CUBUK_UCU.toPx()), alpha = saydam() * murekkep)
    }
}

private fun KulisRenkleri.grupRengi(g: HalkaGrubu) = when (g) {
    HalkaGrubu.SOSYAL -> sosyal
    HalkaGrubu.IZLE -> izle
    HalkaGrubu.OKU -> oku
    HalkaGrubu.DIGER -> diger
}

/**
 * Değer sütununun genişliği: bütün satırların en geniş süresi ya da oturumu (bütün çubuklar aynı genişliğe göre
 * ölçeklensin, basılı programdaki sağa yaslı sütun gibi). Yazı ölçeği büyüdükçe genişler.
 */
@Composable
private fun degerSutunuGenisligi(oyuncular: List<KadroOyuncusu>): Dp {
    val y = Sahne.kulisYazi
    val olcer = rememberTextMeasurer()
    val yogunluk = LocalDensity.current
    return remember(oyuncular, y, yogunluk) {
        val px = oyuncular.maxOfOrNull { o ->
            val s = olcer.measure(KadroMetni.sure(o.dk), y.deger, density = yogunluk).size.width
            val n = KadroMetni.oturum(o.oturum)?.let { olcer.measure(it, y.kucuk, density = yogunluk).size.width } ?: 0
            maxOf(s, n)
        } ?: 0
        with(yogunluk) { px.toDp() + 1.dp }
    }
}
