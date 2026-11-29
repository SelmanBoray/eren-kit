package dev.eren.ajanda.ekran.sahne.kulis.afis

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.eren.ajanda.ekran.sahne.kulis.KulisGorselleri
import dev.eren.ajanda.ekran.sahne.kulis.KulisKose
import dev.eren.ajanda.ekran.sahne.kulis.gravurSuzgeci
import dev.eren.ajanda.ekran.sahne.kulis.kagitDokusu
import dev.eren.ajanda.ekran.sahne.tema.KulisRenkleri
import dev.eren.ajanda.ekran.sahne.tema.LocalSahneRenkleri
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.SahneRenkleri
import dev.eren.ajanda.ekran.sahne.tema.kulisRenk
import kotlin.math.max
import kotlin.math.roundToInt

/** Afişin genişliği bu pencerede: kart ve katman aynı afişi aynı genişlikte dizer (küçük resim afişin kendisidir). */
@Composable
internal fun afisGenisligi(): Dp {
    val c = LocalConfiguration.current
    return AfisOlcu.genislik(c.screenWidthDp.toFloat(), c.screenHeightDp.toFloat()).dp
}

/**
 * Haftanın afişi, kâğıdın kendisi (KULIS.md §5.10): poster geleneğinde ortalı. Yukarıdan aşağı: "Kulis Tiyatrosu
 * sunar", haftanın adı (en çok 2 satır; en uzun sözcük satıra sığana dek küçülür), motorun alt satırı, haftanın
 * gravürü (1 dp mürekkep çerçeve), üç bölüm (Başrollerde, Kadroda, Bu hafta; etiket satırın başında, öğeler arasında
 * orta nokta, satır sonunda nokta kalmaz), altta tarih ve Kalam köşe notu (−4°). Bu hafta rekor kırıldıysa gravürün
 * köşesine "Rekor haftası" damgası.
 *
 * Kâğıt her temada açıktır (§3.1: afiş açık kâğıt olarak kalır); koyu temada bütün afiş ×0.82 kararır (çalışma lambası
 * altındaki baskı). Oran 2:3; gravür kalan yere göre genişliğin 0.40–0.56'sı arasında esner; büyük yazıda afiş uzar.
 *
 * [zaman]: açılıştan beri geçen ms (§8.7 satır kademesi, el yazısı, damga; [AfisOlcu]); verilmezse her şey son
 * hâlinde. [resimOrneklemesi]: küçük resimde gravür küçültülerek çözülür (bellek).
 */
@Composable
internal fun AfisKagidi(
    icerik: AfisIcerigi,
    genislik: Dp,
    modifier: Modifier = Modifier,
    zaman: () -> Float = { Float.MAX_VALUE },
    resimOrneklemesi: Int = 1,
) {
    val koyu = Sahne.kulisRenk.koyu
    val yogunluk = LocalDensity.current
    val kayma = with(yogunluk) { 10.dp.toPx() }
    CompositionLocalProvider(LocalSahneRenkleri provides SahneRenkleri.Acik) {
        val r = Sahne.kulisRenk
        val y = Sahne.kulisYazi
        val ortali = TextAlign.Center
        Layout(
            contents = listOf(
                {
                    Metin(AfisMetni.SUNAR, Modifier.kademe(zaman, 0, kayma), stil = y.afisUst.copy(textAlign = ortali), renk = r.murekkep)
                },
                {
                    SigdiranBaslik(
                        icerik.ad,
                        y.afisBaslik.copy(textAlign = ortali),
                        r.murekkep,
                        Modifier.fillMaxWidth(),
                        enKucuk = 24,
                        tekSatirEnKucuk = 34,
                        satirSiniri = 2,
                    )
                },
                {
                    icerik.altSatir?.let {
                        Metin(
                            it,
                            Modifier.kademe(zaman, 1, kayma),
                            stil = y.afisUst.copy(fontSize = 15.sp, textAlign = ortali, lineBreak = LineBreak.Heading),
                            renk = r.murekkep,
                            satirSiniri = 3,
                        )
                    }
                },
                { AfisGravuru(icerik.gorselNo, resimOrneklemesi) },
                {
                    if (icerik.roller.isNotEmpty() || icerik.kadro.isNotEmpty() || icerik.olgular.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (icerik.roller.isNotEmpty()) AkisBolumu(AfisMetni.BASROLLERDE, icerik.roller, Modifier.kademe(zaman, 2, kayma))
                            if (icerik.kadro.isNotEmpty()) AkisBolumu(AfisMetni.KADRODA, icerik.kadro, Modifier.kademe(zaman, 3, kayma))
                            if (icerik.olgular.isNotEmpty()) AkisBolumu(AfisMetni.BU_HAFTA, icerik.olgular, Modifier.kademe(zaman, 4, kayma))
                        }
                    }
                },
                { AfisAyagi(icerik, zaman, Modifier.kademe(zaman, 5, kayma)) },
                {
                    if (icerik.rekorHaftasi) {
                        Box(
                            Modifier.graphicsLayer {
                                val k = AfisOlcu.damga(zaman())
                                alpha = k
                                val s = 1.6f - 0.6f * k
                                scaleX = s
                                scaleY = s
                            },
                        ) {
                            AfisDamgasi(
                                // Büyük yazıda damga da büyür (rekor damgaları gibi en çok 1.4 kat).
                                boyut = genislik * 0.27f * yogunluk.fontScale.coerceIn(1f, 1.4f),
                                renk = rekorRengi(r.kirmiziKalem).copy(alpha = 0.92f),
                            )
                        }
                    }
                },
            ),
            modifier = modifier
                .width(genislik)
                .clip(KulisKose)
                .kagitDokusu(zemin = r.kagitKart, doku = 0.6f)
                .drawWithContent {
                    drawContent()
                    if (koyu) drawRect(Color.Black, alpha = 1f - KulisRenkleri.Koyu.gravurParlakligi)
                },
        ) { parcalar, c ->
            val ust = parcalar[0]
            val baslik = parcalar[1]
            val alt = parcalar[2]
            val gravur = parcalar[3]
            val govde = parcalar[4]
            val ayak = parcalar[5]
            val damga = parcalar[6]
            val w = c.maxWidth
            fun b(dp: Int) = (dp * density).roundToInt()
            val ic = (w - 2 * b(KENAR)).coerceAtLeast(0)
            val serbest = Constraints(maxWidth = ic)
            val pUst = ust.first().measure(serbest)
            val pBaslik = baslik.first().measure(serbest)
            val pAlt = alt.firstOrNull()?.measure(serbest)
            val pGovde = govde.firstOrNull()?.measure(serbest)
            val pAyak = ayak.first().measure(Constraints(minWidth = ic, maxWidth = ic))
            val pDamga = damga.firstOrNull()?.measure(Constraints())

            val ustBlok = b(UST) + pUst.height + b(8) + pBaslik.height + (pAlt?.let { b(4) + it.height } ?: 0) + b(12)
            val altBlok = b(12) + (pGovde?.let { it.height + b(10) } ?: 0) + pAyak.height + b(ALT)
            val h0 = (w * AfisOlcu.ORAN).roundToInt()
            val g = AfisOlcu.gravurYuksekligi(w.toFloat(), (h0 - ustBlok - altBlok).toFloat()).roundToInt()
            val h = max(h0, ustBlok + g + altBlok)
            val pGravur = gravur.first().measure(Constraints.fixed(ic, g))

            layout(w, h) {
                fun Placeable.ortada(yy: Int) = place((w - width) / 2, yy)
                var yy = b(UST)
                pUst.ortada(yy)
                yy += pUst.height + b(8)
                pBaslik.ortada(yy)
                yy += pBaslik.height
                pAlt?.let {
                    yy += b(4)
                    it.ortada(yy)
                    yy += it.height
                }
                yy += b(12)
                val gravurY = yy
                pGravur.place(b(KENAR), gravurY)
                val ayakY = h - b(ALT) - pAyak.height
                pAyak.place(b(KENAR), ayakY)
                pGovde?.let {
                    // Bölümler gravürle ayak arasında ortalanır: az veride boşluk iki yana dağılır.
                    val ust0 = gravurY + g + b(12)
                    val alt0 = ayakY - b(10)
                    it.ortada(ust0 + ((alt0 - ust0 - it.height) / 2).coerceAtLeast(0))
                }
                pDamga?.let {
                    // Gravürün sağ alt köşesine biner, çoğu resmin üstünde; alttaki satıra değmesin.
                    it.place(b(KENAR) + ic - (it.width * 0.84f).roundToInt(), gravurY + g - (it.height * 0.76f).roundToInt())
                }
            }
        }
    }
}

private const val KENAR = 20
private const val UST = 18
private const val ALT = 14

/** Satırın açılışı (§8.7): saydamlık 0 → 1, 10 dp aşağıdan yerine. */
private fun Modifier.kademe(zaman: () -> Float, i: Int, kayma: Float): Modifier = graphicsLayer {
    val k = AfisOlcu.satir(zaman(), i)
    alpha = k
    translationY = (1f - k) * kayma
}

/**
 * Sözcüğü bölmeden sığan başlık (afişte haftanın adı, kartta da): boy [AfisOlcu.baslikBoyu] ile seçilir (tek satıra
 * [tekSatirEnKucuk]'e dek küçülerek sığıyorsa tek satır; değilse en uzun sözcük satıra, ad [satirSiniri] satıra sığana
 * dek). TalkBack başlığı.
 */
@Composable
internal fun SigdiranBaslik(
    ad: String,
    stil: TextStyle,
    renk: Color,
    modifier: Modifier = Modifier,
    enKucuk: Int,
    tekSatirEnKucuk: Int? = null,
    satirSiniri: Int,
) {
    val olcer = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        val enGenis = constraints.maxWidth
        val boy: TextUnit = remember(ad, stil, enGenis, olcer) {
            val sozcukler = ad.split(' ').filter { it.isNotBlank() }
            fun st(s: Int) = stil.copy(fontSize = s.sp)
            AfisOlcu.baslikBoyu(
                enBuyuk = stil.fontSize.value.roundToInt(),
                enKucuk = enKucuk,
                tekSatirEnKucuk = tekSatirEnKucuk,
                satirSiniri = satirSiniri,
                genislik = enGenis,
                tekSatirGenisligi = { s -> olcer.measure(ad, st(s), softWrap = false, maxLines = 1).size.width },
                enUzunSozcuk = { s -> sozcukler.maxOfOrNull { olcer.measure(it, st(s), softWrap = false, maxLines = 1).size.width } ?: 0 },
                satirSayisi = { s -> olcer.measure(ad, st(s), constraints = Constraints(maxWidth = enGenis)).lineCount },
            ).sp
        }
        Metin(
            ad,
            Modifier.fillMaxWidth().semantics { heading() },
            stil = stil.copy(fontSize = boy),
            renk = renk,
            satirSiniri = satirSiniri + 1,
        )
    }
}

/**
 * Haftanın gravürü (§11 G1–G7, kapak görselinin odağına göre kırpılmış; dekoratif). Gri gravürler ikili tona çevrilir,
 * renkliler olduğu gibi (afiş kâğıdı her temada açık; koyu temanın kararması afişin tamamına uygulanır).
 */
@Composable
private fun AfisGravuru(no: Int, orneklem: Int) {
    val id = KulisGorselleri.kapak(no)
    val baglam = LocalContext.current
    val resim: ImageBitmap = remember(id, orneklem) {
        val s = BitmapFactory.Options().apply { inSampleSize = orneklem.coerceAtLeast(1) }
        BitmapFactory.decodeResource(baglam.resources, id, s).asImageBitmap()
    }
    val odak = KulisGorselleri.kapakOdagi(no)
    val suzgec = remember(no) { if (KulisGorselleri.kapakRenkliMi(no)) null else gravurSuzgeci(1f) }
    Image(
        bitmap = resim,
        contentDescription = null,
        modifier = Modifier.border(1.dp, KulisRenkleri.GravurKoyu),
        contentScale = ContentScale.Crop,
        alignment = BiasAlignment(odak.x * 2f - 1f, odak.y * 2f - 1f),
        colorFilter = suzgec,
    )
}

/** Bir bölüm: etiket (Besley italik) satırın başında, ardından öğeler; TalkBack bölümü tek düğüm okur. */
@Composable
private fun AkisBolumu(etiket: String, satirlar: List<AfisSatiri>, modifier: Modifier) {
    val r = Sahne.kulisRenk
    val y = Sahne.kulisYazi
    val okunus = AfisHesap.bolumOkunusu(etiket, satirlar)
    val ogeStili = y.afisRol.copy(textAlign = TextAlign.Center)
    OrtaliAkis(
        modifier = modifier.clearAndSetSemantics { contentDescription = okunus },
        etiket = { Metin(etiket, stil = y.afisUst, renk = r.murekkep) },
        ogeler = satirlar.map { s -> { BasicText(ogeMetni(s), style = ogeStili.copy(color = if (s.rekor) rekorRengi(r.kirmiziKalem) else r.murekkep)) } },
        nokta = { BasicText("·", style = y.afisRol.copy(color = r.murekkep, fontWeight = FontWeight(700))) },
    )
}

/**
 * Afişteki rekor satırının kırmızısı: kırmızı kalemin %12 koyusu. Koyu temada bütün afiş ×0.82 kararınca kalemin
 * kendisi kâğıda karşı 4.3:1'e düşüyordu; bu tonla açıkta 5.9:1, koyuda 5.0:1 (WCAG, 15 sp metin).
 */
internal fun rekorRengi(kirmizi: Color): Color = Color(kirmizi.red * 0.88f, kirmizi.green * 0.88f, kirmizi.blue * 0.88f, kirmizi.alpha)

/** Ad kalın, değer hafif; değerin içi bölünmez ("6 sa 20 dk" tek parça). */
private fun ogeMetni(s: AfisSatiri): AnnotatedString = buildAnnotatedString {
    append(s.ad)
    if (s.deger != null) {
        append(s.ayrac.replace(' ', BOLUNMEZ))
        withStyle(SpanStyle(fontWeight = FontWeight(440))) { append(s.deger.replace(' ', BOLUNMEZ)) }
    }
}

private const val BOLUNMEZ = ' '

/**
 * Ortalı akış: [etiket] ve [ogeler] satırlara sığdığı kadar dizilir, her satır ortalanır, taban çizgileri hizalanır.
 * Aynı satırdaki iki öğe arasına orta nokta konur; satır başında ya da sonunda nokta kalmaz.
 */
@Composable
private fun OrtaliAkis(
    etiket: @Composable () -> Unit,
    ogeler: List<@Composable () -> Unit>,
    nokta: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(
        contents = listOf(etiket, { ogeler.forEach { it() } }, { repeat(max(0, ogeler.size - 1)) { nokta() } }),
        modifier = modifier,
    ) { (et, og, no), c ->
        val ic = c.maxWidth
        val serbest = Constraints(maxWidth = ic)
        val ogeler2 = ArrayList<Placeable>()
        ogeler2 += et.first().measure(serbest)
        og.forEach { ogeler2 += it.measure(serbest) }
        val noktalar = no.map { it.measure(serbest) }
        val etiketAra = (8 * density).roundToInt()
        val ara = (5 * density).roundToInt()
        val noktaG = noktalar.firstOrNull()?.width ?: 0
        val satirArasi = (1 * density).roundToInt()

        fun ayrac(i: Int) = if (i == 1) etiketAra else ara * 2 + noktaG
        fun kir(sinir: Int): List<List<Int>> {
            val l = ArrayList<MutableList<Int>>()
            var gen = 0
            for (i in ogeler2.indices) {
                val p = ogeler2[i]
                val son = l.lastOrNull()
                if (son == null || gen + ayrac(i) + p.width > sinir) {
                    l += mutableListOf(i)
                    gen = p.width
                } else {
                    son += i
                    gen += ayrac(i) + p.width
                }
            }
            return l
        }
        // Dengeli satırlar: aynı satır sayısını veren en dar sınırla kır (son satırda tek öğe yetim kalmasın).
        var satirlar = kir(ic)
        if (satirlar.size > 1) {
            var alt = ogeler2.maxOf { it.width }
            var ust = ic
            while (alt < ust) {
                val orta = (alt + ust) / 2
                if (kir(orta).size <= satirlar.size) ust = orta else alt = orta + 1
            }
            satirlar = kir(alt)
        }
        fun taban(p: Placeable) = p[FirstBaseline].takeIf { it != AlignmentLineAbsent } ?: p.height
        data class Satir(val idler: List<Int>, val gen: Int, val taban: Int, val yuk: Int)
        val olculu = satirlar.map { l ->
            val g = l.first().let { ogeler2[it].width } + l.drop(1).sumOf { ayrac(it) + ogeler2[it].width }
            val t = l.maxOf { taban(ogeler2[it]) }
            val alt = l.maxOf { ogeler2[it].height - taban(ogeler2[it]) }
            Satir(l, g, t, t + alt)
        }
        val h = olculu.sumOf { it.yuk } + satirArasi * (olculu.size - 1).coerceAtLeast(0)
        layout(ic, h) {
            var yy = 0
            for (s in olculu) {
                var x = (ic - s.gen) / 2
                s.idler.forEachIndexed { j, i ->
                    if (j > 0) {
                        if (i == 1) {
                            x += etiketAra
                        } else {
                            // (i−1). ile i. öğe arasındaki nokta; satır başına düşen nokta hiç yerleştirilmez.
                            val n = noktalar[i - 2]
                            n.place(x + ara, yy + s.taban - taban(n))
                            x += ara * 2 + noktaG
                        }
                    }
                    val p = ogeler2[i]
                    p.place(x, yy + s.taban - taban(p))
                    x += p.width
                }
                yy += s.yuk + satirArasi
            }
        }
    }
}

private val AlignmentLineAbsent = androidx.compose.ui.layout.AlignmentLine.Unspecified

/**
 * Afişin ayağı: solda tarih (`kucuk`), sağda Kalam köşe notu (−4°; açılışta soldan sağa yazılır, §8.7'nin sonunda).
 * TalkBack tek düğüm: "23 ile 29 Kasım arası. 7 gün, 31 iş."
 */
@Composable
private fun AfisAyagi(icerik: AfisIcerigi, zaman: () -> Float, modifier: Modifier) {
    val r = Sahne.kulisRenk
    val y = Sahne.kulisYazi
    val okunus = AfisHesap.ayakOkunusu(icerik)
    Box(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = okunus }) {
        Metin(icerik.tarih, modifier.align(Alignment.CenterStart), stil = y.kucuk, renk = r.murekkep, satirSiniri = 1)
        Metin(
            icerik.kenarNotu,
            Modifier
                .align(Alignment.CenterEnd)
                .graphicsLayer { rotationZ = -4f }
                .drawWithContent {
                    val k = AfisOlcu.yazi(zaman())
                    if (k >= 1f) drawContent() else if (k > 0f) clipRect(right = size.width * k) { this@drawWithContent.drawContent() }
                },
            stil = y.elNotuKucuk,
            renk = r.murekkep,
            satirSiniri = 1,
        )
    }
}
