package dev.eren.ajanda.ekran.sahne.bilesen

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.eren.ajanda.ekran.sahne.gezinme.paylasilanLevha
import dev.eren.ajanda.ekran.sahne.tema.DefterRenkleri
import dev.eren.ajanda.ekran.sahne.tema.LevhaRengi
import dev.eren.ajanda.ekran.sahne.tema.LevhaTakimi
import dev.eren.ajanda.ekran.sahne.tema.LocalSahneMetinStili
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.Simge
import dev.eren.ajanda.ekran.sahne.tema.rakamlariAyir
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * İş kartı (DEFTER.md §5; eski levha): 4 dp köşeli kâğıt kart. Baş satırı (saat ya da gün bölümü, Kalam notu), plaka
 * (gravürün ya da ara hâlde vektör çizimin oturduğu alan, çevresinde plaka izi), başlık ve alt satır kâğıdın üstünde.
 * Görselin üstüne yazı yazılmaz. Renk yalnız kalem işaretlerinde kalır (§2.3).
 *
 * Plaka yuvası ([PlakaYuvasi]) kartın tek değişken parçasıdır: kart plaka izini, koyu temadaki açık plaka kâğıdını,
 * 8 dp payı ve mürekkeple geçmenin cephesini kendisi çizer; yuva yalnız verilen alana görseli koyar ([PlakaDurumu]'na
 * göre). Kartlar gravür yuvası alır ([gravurYuvasiOnbellekli] → `cizim/GravurPlakasi`); vektör yuvası
 * ([cizimYuvasiOnbellekli]) yalnız G2b'ye dek özel yerlerde kalır.
 */

/**
 * Kartın mozaikteki biçimi (DEFTER.md §5.2; SAHNE.md §3.2): sıradaki iş [BUYUK], öteki açık işler [KARE] ikişer (tek
 * kalan [GENIS]), taslaklar [GENIS], takvim şeridinde [SERIT]. Oran yükseklik/genişliktir ve **en az** yüksekliktir.
 * Satır biçimi ayrı bileşendir ([KompaktSatir]).
 */
enum class LevhaBoyu(val oran: Float) {
    BUYUK(0.84f),
    KARE(1.2f),
    GENIS(0.52f),

    /** Takvimin seçili gün şeridindeki kart (1 : 1.08, genişlik ekranın %64'ü). */
    SERIT(1.08f),
}

/**
 * Mürekkeple geçmenin (taslak → onaylı, DEFTER.md §7.3) ara değerleri, her biri 0..1. Adlar eski "karakalemden
 * boyamaya" hareketinden kalır (sürücü `BugunHareketleri`), anlamları:
 * - [daire]: kâğıt: zemin `aydinger` → `kagitKart`, kesikli kurşun kenar ilk üçte birde söner, `cizgi` kenar ve gölge
 *   (0 → 2 dp) gelir, Kalam "asistan önerdi" notu kalkar.
 * - [yazi]: başlık `kursun` → `murekkep`.
 * - [cizim]: plakanın mürekkep cephesi (sol üstten sağ alta; hareket azaltılmışsa çapraz solma).
 */
@Immutable
data class Boyama(val daire: Float, val yazi: Float, val cizim: Float) {
    companion object {
        val KARAKALEM = Boyama(0f, 0f, 0f)
        val BOYALI = Boyama(1f, 1f, 1f)
    }
}

/**
 * Plaka yuvasına verilen durum (DEFTER.md §5.1, §5.3, §8.5).
 * - [boyama]: 0 kurşun kipi (taslak: siyah → `kursun`, beyaz → `aydinger`), 1 mürekkep. Kart, geçme sırasında yuvayı
 *   iki kez (0 ve 1) çizip cepheyle kırpar; yuva ara değeri ancak kendisi çağrılırsa görür (Ayrıntı kapağı).
 * - [soluk]: tamamlanmış, iptal ya da silinen iş (siyah → kurşun, karşıtlık ×0.5).
 * - [pul]: satır pulu (44 dp; gravür kırpılır, plaka izi yok, pay yuvanın işi).
 * - [murekkep], [kagit]: plakanın iki tonu (açıkta `murekkep` / `kagitKart`; koyuda açık kâğıt ×0.82: [plakaRenkleri]).
 *   `Unspecified` ise yuva temadan alır.
 * - [takim], [canli], [patlama], [imzaOynasin]: yalnız vektör takımı içindir (aşama 2'de ölür).
 */
@Immutable
data class PlakaDurumu(
    val takim: LevhaTakimi,
    val boyama: Float,
    val canli: Boolean,
    val patlama: Float = 0f,
    val imzaOynasin: Boolean = true,
    val soluk: Boolean = false,
    val pul: Boolean = false,
    val murekkep: Color = Color.Unspecified,
    val kagit: Color = Color.Unspecified,
)

/** Plakanın içeriği: verilen alanı doldurur. Dekoratiftir; TalkBack okumaz. */
typealias PlakaYuvasi = @Composable BoxScope.(PlakaDurumu) -> Unit

/** Eski ad (ekranlar ve Ayrıntı kapağı); G2b'de kalkar. */
typealias LevhaCizimi = PlakaDurumu

/** Eski ad; G2b'de kalkar. */
typealias LevhaCizimYuvasi = PlakaYuvasi

/** Plakanın mürekkebi ve kâğıdı: açıkta kartın kendisi, koyuda karta yapıştırılmış açık baskı (×0.82). */
@Immutable
data class PlakaRenkleri(val murekkep: Color, val kagit: Color, val acikBaski: Boolean)

@Composable
@ReadOnlyComposable
fun plakaRenkleri(): PlakaRenkleri {
    val d = Sahne.defter
    if (!d.koyu) return PlakaRenkleri(d.murekkep, d.kagitKart, acikBaski = false)
    val p = d.gravurParlakligi
    fun Color.carp() = Color(red * p, green * p, blue * p, alpha)
    return PlakaRenkleri(DefterRenkleri.GravurKoyu.carp(), DefterRenkleri.GravurAcik.carp(), acikBaski = true)
}

/** Vektör takımına verilecek herhangi bir takım (sekizi de aynı kâğıt takımıdır, DEFTER.md §3.1). */
@Composable
@ReadOnlyComposable
internal fun kagitTakimi(): LevhaTakimi = Sahne.levha(LevhaRengi.KUM)

/**
 * İş kartı (DEFTER.md §5).
 * - [altSatir]: SAHNE.md'nin zaman/yer satırı ("13:00 @ İş yeri · 2 fotoğraf"). Baştaki saat ya da gün bölümü baş
 *   satırına çıkar (saat `maviKalem`, öteki `kursun`), kalanı alt satırdır; metin değişmez, yalnız yeri. Taslakta
 *   ("Asistan önerdi, …") bölünmez.
 * - [taslak]: asistanın önerisi: aydınger, kesikli kurşun kenar, gölgesiz, kurşun başlık ve plaka, Kalam "asistan
 *   önerdi". Onayda [boyama] 0 → 1 sürülür (mürekkeple geçme, §7.3). [kose] taslakta onay düğmeleridir ve kartın altına
 *   akışla yerleşir (yazıyla ya da plakayla çakışmaz).
 * - [bitti]: başlık kurşun + el çizimi üstü çizgi, plaka soluk; [bitisSaati] verilirse Kalam ile baş satırında.
 * - [iptal]: kart %60 opak, plaka soluk, başlık üstü çizili, Kalam "iptal".
 * - [isaret]: "Geçti" (gecikmiş): saatin sağında kırmızı kalemle, el çizimi elips içinde.
 * - [eskiZaman]: ertelenmiş işin eski saati/tarihi (kurşun, üstü çizili); yeni saat yanında mavi; Kalam "ertelendi".
 * - [fotograf]: kullanıcının kapak fotoğrafı plakanın yerine yapıştırılmış baskı olur (§5.6); gravür görünmez.
 * - [yikama]: tamamlama hareketinde başlığın üstü çizgisinin ilerlemesi (0..1, §7.1); [patlama] vektör köpüğü.
 * - [kilitli]: hareket sürerken dokunmaya kapalı. [kayitId] verilirse ayrıntı kapağıyla paylaşılan öğe olur.
 * - [kose]: açık işte tamamlama dairesi (büyük ve geniş sağ-alt, kare ve şerit sağ-üst); ayrı dokunma hedefidir.
 * - [cizim]: plaka yuvası (`null`: boş plaka).
 *
 * TalkBack kartı tek düğüm okur: [aciklama] (yoksa başlık ve zaman) ve durum ("asistan önerisi, onay bekliyor",
 * "tamamlandı", "iptal edildi", "saati geçti", "ertelendi"); [erisim] özel eylemleri ekler. Dokunma ayrıntıyı açar.
 * Büyük yazıda kart uzar (plaka üstte sabit kalır, yazı altına akar); başlık en çok üç satır.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IsKarti(
    baslik: String,
    altSatir: String?,
    boy: LevhaBoyu,
    onAc: () -> Unit,
    cizim: PlakaYuvasi?,
    modifier: Modifier = Modifier,
    kayitId: String? = null,
    taslak: Boolean = false,
    bitti: Boolean = false,
    iptal: Boolean = false,
    isaret: String? = null,
    eskiZaman: String? = null,
    bitisSaati: String? = null,
    fotograf: Painter? = null,
    boyama: Boyama = if (taslak) Boyama.KARAKALEM else Boyama.BOYALI,
    yikama: Float = 0f,
    patlama: Float = 0f,
    kilitli: Boolean = false,
    canli: Boolean = false,
    imzaOynasin: Boolean = true,
    aciklama: String? = null,
    erisim: (SemanticsPropertyReceiver.() -> Unit)? = null,
    kose: (@Composable () -> Unit)? = null,
) {
    val d = Sahne.defter
    val olcu = Sahne.olcu
    val tohum: Any = kayitId ?: baslik
    val kagit = if (taslak) boyama.daire.coerceIn(0f, 1f) else 1f
    val yaziGecisi = if (taslak) boyama.yazi.coerceIn(0f, 1f) else 1f
    val cephe = if (taslak) boyama.cizim.coerceIn(0f, 1f) else 1f
    val soluk = bitti || iptal
    // Kalam notu baş satırında yalnız geniş baş satırlı biçimlerde ve normal yazıda; kare ve şeritte (sağ üstte daire) ve
    // yazı ölçeği ≥ 1.3'te alt satırın altına iner (DEFTER.md §10.2), kesilmesin.
    val notBasta = LocalDensity.current.fontScale < 1.3f && (boy == LevhaBoyu.BUYUK || boy == LevhaBoyu.GENIS)

    val (basZaman, alt) = if (taslak) null to altSatir else zamaniAyir(altSatir)
    val saatli = basZaman?.firstOrNull()?.isDigit() == true
    val not: String? = when {
        taslak && kagit < 1f -> "asistan önerdi"
        iptal -> "iptal"
        bitti && bitisSaati != null -> bitisSaati
        eskiZaman != null -> "ertelendi"
        else -> null
    }
    val notRengi = if (bitti && bitisSaati != null && !taslak) d.murekkep.copy(alpha = BITIS_SAATI_ALFA) else d.kursun
    val durum = when {
        taslak && kagit < 1f -> "asistan önerisi, onay bekliyor"
        iptal -> "iptal edildi"
        bitti -> "tamamlandı"
        isaret != null -> "saati geçti"
        eskiZaman != null -> "ertelendi"
        else -> null
    }
    val okunus = aciklama ?: listOfNotNull(baslik, altSatir, isaret?.lowercase()).joinToString(", ")
    val baslikRengi = if (soluk) d.kursun else lerp(d.kursun, d.murekkep, yaziGecisi)
    val ustuCizgi = when {
        soluk -> 1f
        yikama > 0f -> yikama.coerceIn(0f, 1f)
        else -> 0f
    }
    val golge = (if (boy == LevhaBoyu.BUYUK) olcu.golge2 else olcu.golge1) * kagit
    val kesikAlfa = if (taslak) (1f - kagit * 3f).coerceIn(0f, 1f) else 0f
    val daireVar = kose != null && !taslak

    val notCiz: @Composable (Modifier) -> Unit = { m ->
        if (not != null) {
            val egim = remember(tohum) { sabitEgim(tohum, -4f, -2f) }
            Metin(
                not,
                stil = Sahne.kulisYazi.elNotuKucuk,
                renk = notRengi,
                satirSiniri = 1,
                modifier = m.graphicsLayer {
                    rotationZ = egim
                    if (taslak) {
                        // Mürekkeple geçmede not ters `notDusme` ile kalkar.
                        alpha = 1f - kagit
                        translationY = -6.dp.toPx() * kagit
                    }
                },
            )
        }
    }

    KagitKart(
        modifier = modifier
            .then(if (kayitId != null) Modifier.paylasilanLevha(kayitId, KagitKose) else Modifier)
            .then(if (iptal) Modifier.graphicsLayer { alpha = IPTAL_SAYDAMLIGI } else Modifier)
            .clickable(enabled = !kilitli, onClickLabel = "Aç", onClick = onAc)
            .semantics(mergeDescendants = true) {
                contentDescription = okunus
                if (durum != null) stateDescription = durum
                erisim?.invoke(this)
            },
        egim = if (boy == LevhaBoyu.BUYUK) remember(tohum) { sabitEgim(tohum, -BUYUK_EGIM, BUYUK_EGIM) } else 0f,
        zemin = lerp(d.aydinger, d.kagitKart, kagit),
        doku = 0.5f,
        kayma = remember(tohum) { kagitKaymasi(tohum) },
        golge = golge,
        kenar = if (kagit > 0f) kartKenari().let { it.copy(alpha = it.alpha * kagit) } else null,
    ) {
        if (kesikAlfa > 0f) Box(Modifier.matchParentSize().kesikCerceve(d.kursun.copy(alpha = kesikAlfa), olcu.levhaYaricapi.value))
        KartDuzeni(
            boy = boy,
            daireVar = daireVar,
            bas = {
                // Dar kartta (kare, 320 dp, büyük yazı) "Geçti" ve not alt satıra kayar; kesilmez.
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    if (eskiZaman != null) {
                        Metin(eskiZaman, stil = saatStili(), renk = d.kursun, satirSiniri = 1, modifier = Modifier.elUstuCizgisi(d.kursun, tohum = eskiZaman))
                    }
                    if (basZaman != null) {
                        Metin(basZaman, stil = saatStili(), renk = if (saatli) d.maviKalem else d.kursun, satirSiniri = 2)
                    }
                    if (isaret != null) GectiIsareti(isaret)
                    if (notBasta && not != null) Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { notCiz(Modifier) }
                }
            },
            plaka = {
                Plaka(
                    cizim = cizim,
                    cephe = cephe,
                    soluk = soluk,
                    canli = canli,
                    patlama = patlama,
                    imzaOynasin = imzaOynasin,
                    fotograf = fotograf,
                    tohum = tohum,
                )
            },
            yazi = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    KartBasligi(baslik, boy.baslikStili(), baslikRengi, ustuCizgi, d.murekkep, tohum)
                    if (alt != null) Metin(alt, stil = Sahne.yazi.levhaAlt, renk = d.kursun, satirSiniri = 2)
                    if (!notBasta) notCiz(Modifier.padding(top = 2.dp))
                }
            },
            alt = {
                if (taslak && kose != null) kose()
            },
        )
        if (daireVar) {
            Box(
                Modifier
                    .align(if (boy == LevhaBoyu.KARE || boy == LevhaBoyu.SERIT) Alignment.TopEnd else Alignment.BottomEnd)
                    // 42 dp daire, 48 dp dokunma: görünür pay 10 dp; 46 dp daire: 12 dp.
                    .padding(if (boy == LevhaBoyu.KARE || boy == LevhaBoyu.SERIT) 7.dp else 11.dp),
            ) { kose!!() }
        }
    }
}

/** Kartın 1 px kenarı. Koyu temada `cizgi` kart ile sayfayı ayırmaya yetmiyor (gölge siyah zeminde görünmez): kurşun %38. */
@Composable
@ReadOnlyComposable
internal fun kartKenari(): Color {
    val d = Sahne.defter
    return if (d.koyu) d.kursun.copy(alpha = KOYU_KENAR_ALFA) else d.cizgi
}

/** "Geçti": kırmızı kalem, Ysabeau 600 14 sp, çevresinde el çizimi elips (DEFTER.md §5.3). Elips için yanlarda pay bırakır. */
@Composable
fun GectiIsareti(yazi: String, modifier: Modifier = Modifier) {
    val k = Sahne.defter.kirmiziKalem
    Metin(
        yazi,
        stil = saatStili().copy(fontSize = 14.sp),
        renk = k,
        satirSiniri = 1,
        modifier = modifier
            .padding(horizontal = 4.dp, vertical = 3.dp)
            .elElipsi(k, tohum = yazi, pay = ELIPS_PAYI),
    )
}

/** Baş satırındaki saat: Ysabeau Office 600 15 sp, eşit genişlikli rakam. */
@Composable
@ReadOnlyComposable
internal fun saatStili(): TextStyle =
    Sahne.yazi.etiket.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")

@Composable
@ReadOnlyComposable
private fun LevhaBoyu.baslikStili(): TextStyle = when (this) {
    LevhaBoyu.BUYUK -> Sahne.yazi.levhaBuyuk
    LevhaBoyu.KARE, LevhaBoyu.SERIT -> Sahne.yazi.levhaKare
    LevhaBoyu.GENIS -> Sahne.yazi.levhaGenis
}

/**
 * Zaman satırını ayırır: ilk parça (" · " ya da " @ " öncesi) baş satırına, kalanı alt satıra. "13:00 @ İş yeri ·
 * 2 fotoğraf" → ("13:00", "İş yeri · 2 fotoğraf"). Metin değişmez, yalnız yeri.
 */
internal fun zamaniAyir(zaman: String?): Pair<String?, String?> {
    if (zaman.isNullOrBlank()) return null to null
    val i = listOf(zaman.indexOf(" · "), zaman.indexOf(" @ ")).filter { it >= 0 }.minOrNull()
        ?: return zaman to null
    val bas = zaman.substring(0, i).trim()
    val kalan = zaman.substring(i + 3).trim()
    return (bas.ifEmpty { null }) to (kalan.ifEmpty { null })
}

/**
 * Kartın iç düzeni (DEFTER.md §5.2): plaka yüzdeleri en az yükseklikten (genişlik × oran) hesaplanır ve üstte sabit
 * kalır; yazı alta yaslanır, büyük yazıda kart aşağı uzar (çakışma olmaz). Baş satırı plakanın üstüne sığmazsa plaka
 * aşağı iner. [alt] (taslağın onay düğmeleri) en alttadır. Yazı ölçeği ≥ 1.5'te büyük kartın plakası %15 küçülür.
 */
@Composable
private fun KartDuzeni(
    boy: LevhaBoyu,
    daireVar: Boolean,
    bas: @Composable () -> Unit,
    plaka: @Composable () -> Unit,
    yazi: @Composable () -> Unit,
    alt: @Composable () -> Unit,
) {
    val olcek = LocalDensity.current.fontScale
    Layout(contents = listOf(bas, plaka, yazi, alt)) { (basM, plakaM, yaziM, altM), c ->
        val w = c.maxWidth
        val hMin = max((w * boy.oran).roundToInt(), c.minHeight)
        val (ust, sag, altY, sol) = boy.plakaYuzdeleri()
        fun dp(v: Float) = v.dp.roundToPx()
        val genis = boy == LevhaBoyu.GENIS
        val padBas = dp(if (genis || boy == LevhaBoyu.BUYUK) 18f else 14f)
        val padUst = dp(if (boy == LevhaBoyu.KARE || boy == LevhaBoyu.SERIT) 12f else 14f)
        val padAlt = dp(if (boy == LevhaBoyu.KARE || boy == LevhaBoyu.SERIT) 14f else 16f)
        val altP = altM.firstOrNull()?.measure(Constraints(maxWidth = (w - padBas - dp(10f)).coerceAtLeast(0)))
        val altH = altP?.height ?: 0

        if (genis) {
            // Sol yarı: baş satırı, başlık, alt satır (üste yaslı); sağ yarı: plaka.
            val solEn = (w * 0.5f).roundToInt() - padBas
            val basP = basM.olc(solEn)
            val yaziP = yaziM.olc(solEn)
            val basAra = if (basP.boy > 0) dp(6f) else 0
            val sutunAlt = padUst + basP.boy + basAra + yaziP.boy
            val altBas = if (altP != null) max(sutunAlt + dp(10f), hMin - dp(14f) - altH) else 0
            val h = if (altP != null) max(hMin, altBas + altH + dp(14f)) else max(hMin, sutunAlt + dp(if (daireVar) 62f else 16f))
            val px = (w * sol).roundToInt()
            val py = (hMin * ust).roundToInt()
            var pAlt = (hMin * (1f - altY)).roundToInt()
            // Sağ-alttaki daire plakanın köşesine binmesin; taslakta düğmeler plakayla aynı hizaya düşerse plaka kısalır.
            if (daireVar) pAlt = min(pAlt, h - dp(12f + 46f + 6f))
            if (altP != null && padBas + altP.width > px) pAlt = min(pAlt, altBas - dp(8f))
            val pw = (w * (1f - sag - sol)).roundToInt()
            val ph = (pAlt - py).coerceAtLeast(dp(44f))
            val plakaP = plakaM.firstOrNull()?.measure(Constraints.fixed(pw, ph))
            layout(w, h) {
                basP?.place(padBas, padUst)
                yaziP?.place(padBas, padUst + basP.boy + basAra)
                plakaP?.place(px, py)
                altP?.place(padBas, altBas)
            }
        } else {
            val buyuk = boy == LevhaBoyu.BUYUK
            val basSon = if (daireVar && !buyuk) dp(56f) else padBas
            val basP = basM.olc((w - padBas - basSon).coerceAtLeast(0))
            val yaziSon = if (buyuk && daireVar) dp(68f) else padBas
            val yaziP = yaziM.olc((w - padBas - yaziSon).coerceAtLeast(0))
            val kucult = if (buyuk && olcek >= 1.5f) 0.85f else 1f
            var pw = (w * (1f - sag - sol) * kucult).roundToInt()
            var ph = (hMin * (1f - ust - altY) * kucult).roundToInt()
            val enAz = dp(44f)
            if (ph < enAz) { pw = (pw * enAz / max(ph, 1)).coerceAtMost(w); ph = enAz }
            var py = (hMin * ust).roundToInt()
            if (basP.boy > 0) py = max(py, padUst + basP.boy + dp(6f))
            // Sağ-üstteki daire (10 dp pay + 42 dp) plakanın köşesine binmesin.
            if (daireVar && !buyuk) py = max(py, dp(56f))
            val px = (w - pw) / 2
            val plakaP = plakaM.firstOrNull()?.measure(Constraints.fixed(pw, ph))
            val altBlok = if (altP != null) altH + dp(10f) else 0
            val yaziBas = max(hMin - padAlt - altBlok - yaziP.boy, py + ph + dp(10f))
            val h = yaziBas + yaziP.boy + altBlok + padAlt
            layout(w, h) {
                basP?.place(padBas, padUst)
                plakaP?.place(px, py)
                yaziP?.place(padBas, yaziBas)
                altP?.place(padBas, yaziBas + yaziP.boy + dp(10f))
            }
        }
    }
}

private fun List<Measurable>.olc(en: Int): Placeable? =
    firstOrNull()?.measure(Constraints(maxWidth = en.coerceAtLeast(0)))

private val Placeable?.boy: Int get() = this?.height ?: 0

/** Plaka (üst, sağ, alt, sol; kartın en az yüksekliğinin ve eninin oranı). DEFTER.md §5.2. */
private fun LevhaBoyu.plakaYuzdeleri(): List<Float> = when (this) {
    LevhaBoyu.BUYUK -> listOf(0.15f, 0.08f, 0.34f, 0.08f)
    LevhaBoyu.KARE, LevhaBoyu.SERIT -> listOf(0.24f, 0.10f, 0.40f, 0.10f)
    LevhaBoyu.GENIS -> listOf(0.12f, 0.04f, 0.12f, 0.54f)
}

/**
 * Plaka: plaka izi (1 px `kursun` %35), koyuda açık baskı kâğıdı, 8 dp pay, yuva. Mürekkeple geçmede yuva iki kez
 * çizilir: altta kurşun kipi, üstte mürekkep, üstteki sol üstten sağ alta ilerleyen cepheyle kırpılır (§7.3). Hareket
 * azaltılmışsa cephe yok, çapraz solma. Fotoğraf varsa plakanın yerine yapıştırılmış baskı (§5.6).
 */
@Composable
private fun Plaka(
    cizim: PlakaYuvasi?,
    cephe: Float,
    soluk: Boolean,
    canli: Boolean,
    patlama: Float,
    imzaOynasin: Boolean,
    fotograf: Painter?,
    tohum: Any,
) {
    val d = Sahne.defter
    if (fotograf != null) {
        FotografBaskisi(fotograf, tohum, Modifier.fillMaxSize())
        return
    }
    val izRengi = d.kursun.copy(alpha = PLAKA_IZI_ALFA)
    Box(
        Modifier
            .fillMaxSize()
            .clearAndSetSemantics {}
            .drawBehind {
                val k = 1.dp.toPx()
                drawRect(izRengi, topLeft = Offset(k / 2f, k / 2f), size = Size(size.width - k, size.height - k), style = Stroke(k))
            },
    ) {
        if (cizim != null) {
            PlakaKatmanlari(cizim, cephe, soluk, pul = false, canli = canli, patlama = patlama, imzaOynasin = imzaOynasin, pay = PLAKA_PAYI)
        }
    }
}

/** Kurşun ve mürekkep katmanları (plaka ve pul ortak). Koyu temada mürekkep katmanı açık baskı kâğıdını da taşır. */
@Composable
internal fun BoxScope.PlakaKatmanlari(
    cizim: PlakaYuvasi,
    cephe: Float,
    soluk: Boolean,
    pul: Boolean,
    canli: Boolean = false,
    patlama: Float = 0f,
    imzaOynasin: Boolean = false,
    pay: androidx.compose.ui.unit.Dp = 0.dp,
    kagitCiz: Boolean = true,
) {
    val renk = plakaRenkleri()
    val takim = kagitTakimi()
    val azalt = Sahne.hareket.azalt
    val k = cephe.coerceIn(0f, 1f)
    if (k > 0f) {
        Box(
            Modifier
                .matchParentSize()
                .then(if (k < 1f && !azalt) Modifier.cephe(k) else Modifier)
                .then(if (k < 1f && azalt) Modifier.graphicsLayer { alpha = k } else Modifier)
                .then(if (renk.acikBaski && kagitCiz) Modifier.background(renk.kagit) else Modifier)
                .padding(pay),
        ) {
            cizim(PlakaDurumu(takim, 1f, canli && k >= 1f, patlama, imzaOynasin, soluk, pul, renk.murekkep, renk.kagit))
        }
    }
    if (k < 1f) {
        Box(
            Modifier
                .matchParentSize()
                .zIndex(-1f)
                .then(if (azalt && k > 0f) Modifier.graphicsLayer { alpha = 1f - k } else Modifier)
                .padding(pay),
        ) {
            cizim(PlakaDurumu(takim, 0f, false, 0f, false, soluk, pul, Sahne.defter.kursun, Sahne.defter.aydinger))
        }
    }
}

/** Mürekkep cephesi: sol üst köşeden sağ alta giden çapraz çizginin gerisini gösterir ([k] 0 → 1). */
private fun Modifier.cephe(k: Float): Modifier = drawWithContent {
    val w = size.width
    val h = size.height
    val s = k * 2f
    val yol = Path().apply {
        moveTo(0f, 0f)
        if (s <= 1f) {
            lineTo(s * w, 0f); lineTo(0f, s * h)
        } else {
            lineTo(w, 0f); lineTo(w, (s - 1f) * h); lineTo((s - 1f) * w, h); lineTo(0f, h)
        }
        close()
    }
    clipPath(yol) { this@drawWithContent.drawContent() }
}

/**
 * Kullanıcının fotoğrafı kartta (DEFTER.md §5.6): 5 dp `aydinger` kenarlı, `golge1`, kimlikten ±1.3° eğik, kırpılarak
 * doldurulur; renkli kalır, koyu temada ×0.85. Üstüne yazı yazılmaz.
 */
@Composable
fun FotografBaskisi(fotograf: Painter, tohum: Any, modifier: Modifier = Modifier) {
    val d = Sahne.defter
    val egim = remember(tohum) { sabitEgim(tohum, -FOTO_EGIM, FOTO_EGIM) }
    val suzgec = remember(d.kapakParlakligi) { parlaklikSuzgeci(d.kapakParlakligi) }
    Box(modifier.clearAndSetSemantics {}.padding(4.dp)) {
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { rotationZ = egim }
                .kagitGolgesi(Sahne.olcu.golge1, androidx.compose.ui.graphics.RectangleShape)
                .background(d.aydinger)
                .padding(5.dp),
        ) {
            Image(fotograf, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop, colorFilter = suzgec)
        }
    }
}

/**
 * Kart başlığı: Besley, en çok [satirSiniri] satır. [cizgi] > 0 ise her satırın üstünden el çizimi üstü çizgi
 * (1.5 dp, ±0.8 dp dalga) satır satır, soldan sağa [cizgi] oranında çizilir (§5.3 tamamlanmış, §7.1 tamamlama).
 */
@Composable
internal fun KartBasligi(
    metin: String,
    stil: TextStyle,
    renk: Color,
    cizgi: Float,
    cizgiRengi: Color,
    tohum: Any?,
    modifier: Modifier = Modifier,
    satirSiniri: Int = 3,
) {
    val son = LocalSahneMetinStili.current.merge(stil).copy(color = renk)
    val metinA = remember(metin, son.fontFamily) { rakamlariAyir(metin, son) }
    var yerlesim by remember { mutableStateOf<TextLayoutResult?>(null) }
    BasicText(
        metinA,
        modifier = modifier.then(
            if (cizgi > 0f) {
                Modifier.drawWithCache {
                    val y = yerlesim
                    val k = 1.5.dp.toPx()
                    val yollar = if (y == null) emptyList() else (0 until y.lineCount).mapNotNull { i ->
                        val x0 = y.getLineLeft(i)
                        val x1 = y.getLineRight(i)
                        if (x1 - x0 < 1f) return@mapNotNull null
                        // x-yüksekliğinin ortası: taban çizgisinden yazı boyunun ~%26'sı yukarı.
                        val yy = y.getLineBaseline(i) - son.fontSize.toPx() * 0.26f
                        val yol = elUstuCizgisiYolu(x0 - 1.dp.toPx(), x1 + 1.dp.toPx(), yy, 0.8.dp.toPx(), 36.dp.toPx(), "$tohum$i")
                        val olcer = PathMeasure().apply { setPath(yol, false) }
                        Triple(yol, olcer, olcer.length)
                    }
                    val toplam = yollar.sumOf { it.third.toDouble() }.toFloat()
                    val parca = Path()
                    onDrawWithContent {
                        drawContent()
                        var kalan = toplam * cizgi.coerceIn(0f, 1f)
                        for ((yol, olcer, uzunluk) in yollar) {
                            if (kalan <= 0f) break
                            val oran = min(1f, kalan / uzunluk)
                            izCiz(yol, olcer, parca, uzunluk, SabitIz(oran), cizgiRengi, k)
                            kalan -= uzunluk
                        }
                    }
                }
            } else {
                Modifier
            },
        ),
        style = son,
        maxLines = satirSiniri,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { yerlesim = it },
    )
}

private class SabitIz(override val ilerleme: Float) : KalemIzi {
    override val saydamlik = 1f
}

/**
 * Yer tutucu çizim (takvim ve tarihsizlerin boş hâli): simge mürekkeple; [boyama] 0'da kurşun kesikli daire içinde
 * kurşun, 1'de mürekkep. Renkli leke yok (DEFTER.md §2.3).
 */
@Composable
fun LevhaFiguru(figur: ImageVector, @Suppress("UNUSED_PARAMETER") takim: LevhaTakimi, boyama: Float, modifier: Modifier = Modifier) {
    val d = Sahne.defter
    val b = boyama.coerceIn(0f, 1f)
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(Modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension * 0.46f
                if (b < 1f) {
                    drawCircle(
                        color = d.kursun.copy(alpha = 0.6f * (1f - b)), radius = r,
                        style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
                    )
                }
            }
            Simge(figur, aciklama = null, modifier = Modifier.fillMaxSize(0.82f), renk = lerp(d.kursun, d.murekkep, b))
        }
    }
}

/** Eski imza: [taslak] kurşun, değilse mürekkep. */
@Composable
fun LevhaFiguru(figur: ImageVector, takim: LevhaTakimi, taslak: Boolean, modifier: Modifier = Modifier) =
    LevhaFiguru(figur, takim, if (taslak) 0f else 1f, modifier)

/** Taslağın kenarı (DEFTER.md §5.3): 1.5 dp, 5 / 4 dp kesikli, içe çizili. [renk] çağırandan (kurşun). */
fun Modifier.kesikCerceve(renk: Color, yaricapDp: Float): Modifier = drawWithCache {
    val k = 1.5.dp.toPx()
    val kesik = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
    val yaricap = (yaricapDp.dp.toPx() - k / 2).coerceAtLeast(0f)
    onDrawBehind {
        drawRoundRect(
            color = renk,
            topLeft = Offset(k / 2, k / 2),
            size = Size(size.width - k, size.height - k),
            cornerRadius = CornerRadius(yaricap),
            style = Stroke(width = k, pathEffect = kesik),
        )
    }
}

/**
 * En/boy oranından kısa olmayan ama içerik gerektirirse uzayan yükseklik (`aspectRatio`'nun tersine büyük yazıda
 * içeriği kesmez; SAHNE.md §10.2). Genişliği üstünden alır.
 */
fun Modifier.enAzOran(oran: Float): Modifier = layout { m, c ->
    val w = c.maxWidth
    val enAz = (w * oran).roundToInt().coerceIn(c.minHeight, c.maxHeight)
    val p = m.measure(c.copy(minWidth = w, maxWidth = w, minHeight = enAz))
    layout(w, max(enAz, p.height)) { p.place(0, 0) }
}

/** Bitmiş kaydın solması: doygunluğu %30'a indirir (takvim ızgarasının kapalı günleri). */
fun Modifier.soldur(): Modifier = drawWithCache {
    val boya = Paint().apply { colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.3f) }) }
    onDrawWithContent {
        drawIntoCanvas { kanvas ->
            kanvas.saveLayer(size.toRect(), boya)
            drawContent()
            kanvas.restore()
        }
    }
}

/** Büyük kartın en büyük eğimi (derece; DEFTER.md §3.3). */
private const val BUYUK_EGIM = 0.6f

/** Fotoğraf baskısının en büyük eğimi (derece; §5.6). */
private const val FOTO_EGIM = 1.3f

/** İptal edilen kartın saydamlığı (§5.3). */
private const val IPTAL_SAYDAMLIGI = 0.6f

/** Plaka izi: `kursun` %35 (§5.1). */
private const val PLAKA_IZI_ALFA = 0.35f

/** Gravürün plaka içindeki payı (§5.1). */
private val PLAKA_PAYI = 8.dp

/** Koyu temada kart kenarı (bkz. [kartKenari]). */
private const val KOYU_KENAR_ALFA = 0.38f

/** "Geçti" elipsinin metin dışındaki payı: baş satırına sığsın diye 10 dp yerine 4 dp. */
private val ELIPS_PAYI = 4.dp

/** Kalam bitiş saatinin mürekkebi (§3.4: `murekkep` %84). */
internal const val BITIS_SAATI_ALFA = 0.84f
