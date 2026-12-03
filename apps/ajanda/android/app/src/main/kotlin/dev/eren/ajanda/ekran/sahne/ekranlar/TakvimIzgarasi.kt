package dev.eren.ajanda.ekran.sahne.ekranlar

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.eren.ajanda.ekran.Takvim
import dev.eren.ajanda.ekran.sahne.bilesen.elAltCizgisi
import dev.eren.ajanda.ekran.sahne.bilesen.elElipsi
import dev.eren.ajanda.ekran.sahne.bilesen.elTikiYolu
import dev.eren.ajanda.ekran.sahne.bilesen.elUstuCizgisi
import dev.eren.ajanda.ekran.sahne.bilesen.rememberKalemIzi
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.veri.AyIzgarasi
import dev.eren.ajanda.ekran.sahne.veri.DonemSeridi
import dev.eren.ajanda.ekran.sahne.veri.GunHucresi
import dev.eren.ajanda.ekran.sahne.veri.TakvimNoktasi
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Ay yaprağı (DEFTER.md §6.3; düzen SAHNE.md §3.6): 7 sütun, hücre en/boy en az 1 : 1.08; numara ve altında en çok üç
 * kalem işareti; haftanın altında dönem çizgileri (en çok iki sıra; sığmayan "+" olur). Haftalar arasında 1 px `cizgi`
 * yatay çizgi (basılı ay yaprağı), dikey çizgi yok.
 *
 * - **Bugün**: numara 800, altında el çizimi alt çizgi (`murekkep`).
 * - **Seçili gün**: numara 700, çevresinde el çizimi elips (`maviKalem`, 2 dp). Seçim değişince eski günün elipsi solar,
 *   yenisi `kalemIzi` (220 ms) ile çizilir; hareket azaltılmışsa anında. Bugün seçiliyse ikisi birlikte. Renk olmadan
 *   da ayrılır: alt çizgi ↔ elips, iki ayrı kalınlık (§10.4).
 *
 * TalkBack: her hücre ayrı odaktır, seçilebilir ("seçili" durumu); okunuşu tarih, kayıt, taslak ve çok günlü sayısı
 * ([GunHucresi.okunus]). İşaretler ve dönem çizgileri dekoratiftir: anlamları hücrenin okunuşunda.
 */
@Composable
internal fun AyIzgarasiCiz(
    iz: AyIzgarasi,
    secili: LocalDate?,
    bugun: LocalDate,
    onSec: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    onUzunBas: ((LocalDate) -> Unit)? = null,
) {
    val cizgi = Sahne.defter.cizgi
    val hatSayisi = (iz.haftalar - 1).coerceAtLeast(0)
    Layout(
        modifier = modifier,
        content = {
            iz.hucreler.forEach { h ->
                key(h.tarih) { GunHucresiCiz(h, h.tarih == secili, h.tarih == bugun, onSec, onUzunBas) }
            }
            iz.seritler.forEach { s -> key(s.anahtar) { DonemSeridiCiz(s) } }
            repeat(hatSayisi) { Spacer(Modifier.clearAndSetSemantics {}.background(cizgi)) }
        },
    ) { olculer, c ->
        val w = c.maxWidth
        fun x(sutun: Int) = (sutun * w / 7f).roundToInt()
        val hucreEnAz = (w / 7f * 1.08f).roundToInt()
        val n = iz.hucreler.size
        val m = iz.seritler.size
        val hucreler = ArrayList<Placeable>(n)
        for (i in 0 until n) {
            val s = i % 7
            val cw = x(s + 1) - x(s)
            hucreler += olculer[i].measure(Constraints(minWidth = cw, maxWidth = cw, minHeight = hucreEnAz))
        }
        val hc = hucreler.maxOfOrNull { it.height } ?: hucreEnAz
        val ic = 3.dp.roundToPx()
        val seritOlculeri = iz.seritler.mapIndexed { j, s ->
            val gen = (x(s.sonSutun + 1) - x(s.basSutun) - (if (s.basliyor) ic else 0) - (if (s.bitiyor) ic else 0)).coerceAtLeast(0)
            olculer[n + j].measure(Constraints.fixedWidth(gen))
        }
        val seritH = max(16.dp.roundToPx(), seritOlculeri.maxOfOrNull { it.height } ?: 0)
        val seritAdim = seritH + 3.dp.roundToPx()
        val ara = 4.dp.roundToPx()
        // Şerit alanı haftaya göre: şeritsiz hafta sıkı kalır, şeritli hafta kendi sıra sayısı kadar uzar.
        val haftaSira = IntArray(iz.haftalar)
        for (s in iz.seritler) if (s.hafta in haftaSira.indices) haftaSira[s.hafta] = max(haftaSira[s.hafta], s.sira + 1)
        val satirY = IntArray(iz.haftalar + 1)
        for (h in 0 until iz.haftalar) {
            val alan = if (haftaSira[h] > 0) haftaSira[h] * seritAdim + 2.dp.roundToPx() else 0
            satirY[h + 1] = satirY[h] + hc + alan + ara
        }
        val yukseklik = (satirY[iz.haftalar] - ara).coerceAtLeast(0)
        val kalinlik = 1.dp.roundToPx().coerceAtLeast(1)
        val hatlar = (0 until hatSayisi).map { olculer[n + m + it].measure(Constraints.fixed(w, kalinlik)) }
        layout(w, yukseklik) {
            // Hafta çizgisi iki haftanın tam ortasında (önceki haftanın şerit alanı dahil).
            hatlar.forEachIndexed { i, p -> p.place(0, satirY[i + 1] - (ara + kalinlik) / 2) }
            hucreler.forEachIndexed { i, p -> p.place(x(i % 7), satirY[i / 7]) }
            iz.seritler.forEachIndexed { j, s ->
                seritOlculeri[j].place(
                    x(s.basSutun) + if (s.basliyor) ic else 0,
                    satirY[s.hafta] + hc + s.sira * seritAdim,
                )
            }
        }
    }
}

/**
 * Gün hücresi: numara (bugün 800 ve el çizimi alt çizgi; seçili 700 ve mavi elips; ay dışı `kursun` %50) ve kalem
 * işaretleri. Dokunmak seçer; [onUzunBas] verilmişse uzun basmak o güne yeni kayıt açar (TalkBack'te uzun basma eylemi
 * "Bu güne yeni kayıt").
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GunHucresiCiz(h: GunHucresi, secili: Boolean, bugunMu: Boolean, onSec: (LocalDate) -> Unit, onUzunBas: ((LocalDate) -> Unit)?) {
    val d = Sahne.defter
    val elips = rememberKalemIzi(secili)
    Box(
        Modifier
            .then(
                if (onUzunBas == null) {
                    Modifier.selectable(selected = secili, onClick = { onSec(h.tarih) })
                } else {
                    Modifier
                        .combinedClickable(
                            onLongClickLabel = YENI_KAYIT_EYLEMI,
                            onLongClick = { onUzunBas(h.tarih) },
                            onClick = { onSec(h.tarih) },
                        )
                        .semantics { selected = secili }
                },
            )
            .semantics { contentDescription = h.okunus },
        contentAlignment = Alignment.Center,
    ) {
        // Üst pay: büyük yazıda numara hücreyi doldurunca elips hafta çizgisine taşmasın.
        Column(Modifier.padding(top = ELIPS_PAYI), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Metin(
                h.tarih.dayOfMonth.toString(),
                stil = Sahne.yazi.gunNo.copy(
                    textAlign = TextAlign.Center,
                    fontWeight = when {
                        bugunMu -> FontWeight.ExtraBold
                        secili -> FontWeight.Bold
                        !h.ayda -> FontWeight.Normal
                        else -> FontWeight.Medium
                    },
                ),
                renk = if (h.ayda) d.murekkep else d.kursun.copy(alpha = 0.5f),
                satirSiniri = 1,
                modifier = Modifier
                    .clearAndSetSemantics {}
                    .widthIn(min = NUMARA_ENI)
                    .elElipsi(d.maviKalem, iz = elips, tohum = h.tarih, pay = ELIPS_PAYI)
                    .then(
                        if (bugunMu) {
                            Modifier.elAltCizgisi(d.murekkep, tohum = h.tarih, asagi = 2.dp, elipsIcinde = if (secili) ELIPS_PAYI else null)
                        } else {
                            Modifier
                        },
                    ),
            )
            Spacer(Modifier.height(9.dp))
            KalemIsaretleri(h.noktalar, h.fazla)
        }
    }
}

/** Numaranın en az eni: tek haneli günün elipsi de iki haneliyle aynı boyda dursun. */
private val NUMARA_ENI = 22.dp

/** Seçili gün elipsinin numaradan uzaklığı (dar hücrede komşuya değmesin; 320 dp'de hücre 41 dp). */
private val ELIPS_PAYI = 6.dp

/**
 * Gün işaretleri (DEFTER.md §6.3, §10.4): en çok üç, 3 dp ara; sıra açıklar, taslaklar, bitenler. Açık iş `maviKalem`
 * dolu 6 dp nokta; biten iş `murekkep` 8 dp el çizimi tik; taslak `kursun` 1.5 dp kesikli 7 dp halka. Üçten fazla iş
 * varsa üçüncünün yerine "+" (`kursun`). Üç ayrı biçim: renk olmadan da okunur.
 */
@Composable
private fun KalemIsaretleri(noktalar: List<TakvimNoktasi>, fazla: Boolean) {
    val d = Sahne.defter
    // Sıra biçimden: açık, taslak, biten (modelin sırası kaydın sırasıdır); "+" varsa sonuncunun yerini alır.
    val gorunen = noktalar
        .sortedBy { ISARET_SIRASI.indexOf(it.tur) }
        .take(if (fazla) Takvim.ENCOK_NOKTA - 1 else Takvim.ENCOK_NOKTA)
    Spacer(
        Modifier
            .size(width = ISARET * 3 + ISARET_ARASI * 2, height = ISARET)
            .clearAndSetSemantics {}
            .drawWithCache {
                val adet = gorunen.size + if (fazla) 1 else 0
                val boy = ISARET.toPx()
                val adim = boy + ISARET_ARASI.toPx()
                val cy = size.height / 2f
                val bas = size.width / 2f - (adet - 1) * adim / 2f
                val tikler = gorunen.mapIndexed { i, n ->
                    if (n.tur != Takvim.Nokta.KAPALI) null else elTikiYolu(boy, i, 0.25.dp.toPx(), sol = bas + i * adim - boy / 2f, ust = cy - boy / 2f)
                }
                val tikKalemi = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val halka = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 1.6.dp.toPx())))
                onDrawBehind {
                    gorunen.forEachIndexed { i, n ->
                        val c = Offset(bas + i * adim, cy)
                        when (n.tur) {
                            Takvim.Nokta.ACIK -> drawCircle(d.maviKalem, radius = 3.dp.toPx(), center = c)
                            Takvim.Nokta.TASLAK -> drawCircle(d.kursun, radius = 3.5.dp.toPx() - 0.75.dp.toPx(), center = c, style = halka)
                            Takvim.Nokta.KAPALI -> drawPath(tikler[i]!!, d.murekkep, style = tikKalemi)
                        }
                    }
                    if (fazla) {
                        val cx = bas + gorunen.size * adim
                        val k = 3.dp.toPx()
                        val s = 1.5.dp.toPx()
                        drawLine(d.kursun, Offset(cx - k, cy), Offset(cx + k, cy), strokeWidth = s, cap = StrokeCap.Round)
                        drawLine(d.kursun, Offset(cx, cy - k), Offset(cx, cy + k), strokeWidth = s, cap = StrokeCap.Round)
                    }
                }
            },
    )
}

private val ISARET_SIRASI = listOf(Takvim.Nokta.ACIK, Takvim.Nokta.TASLAK, Takvim.Nokta.KAPALI)
private val ISARET = 8.dp
private val ISARET_ARASI = 3.dp

/**
 * Dönem kaydının bir haftadaki parçası (DEFTER.md §6.3): günlerin altından geçen 3 dp kalem çizgisi ve üstünde adı.
 * Açık `maviKalem` %60 (plan); tamamlanan `murekkep` %40, adı el çizimi üstü çizili; taslak `kursun` kesikli (henüz
 * kesin değil). Gerçek uçlarda yuvarlak uç, haftadan taşan uçta düz kesik.
 */
@Composable
private fun DonemSeridiCiz(s: DonemSeridi) {
    val d = Sahne.defter
    val cizgiRengi = when {
        s.taslak -> d.kursun
        s.kapali -> d.murekkep.copy(alpha = 0.4f)
        else -> d.maviKalem.copy(alpha = 0.6f)
    }
    Column(Modifier.clearAndSetSemantics {}) {
        Box(Modifier.padding(start = if (s.basliyor) 2.dp else 0.dp)) {
            Metin(
                s.baslik,
                stil = Sahne.yazi.kucuk.copy(fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold),
                renk = if (s.taslak || s.kapali) d.kursun else d.murekkep,
                satirSiniri = 1,
                modifier = if (s.kapali) Modifier.elUstuCizgisi(d.murekkep, tohum = s.anahtar) else Modifier,
            )
        }
        Spacer(
            Modifier
                .padding(top = 2.dp)
                .fillMaxWidth()
                .height(DONEM_KALINLIGI)
                .drawBehind {
                    val r = CornerRadius(size.height / 2f)
                    val y = size.height / 2f
                    if (s.taslak) {
                        drawLine(
                            cizgiRengi, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())),
                        )
                    } else {
                        // Tek parça: yarı saydam çizgide uç ile gövde üst üste binip koyulaşmasın.
                        val bas = if (s.basliyor) r else CornerRadius.Zero
                        val son = if (s.bitiyor) r else CornerRadius.Zero
                        val yol = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, bas, son, son, bas)) }
                        drawPath(yol, cizgiRengi)
                    }
                },
        )
    }
}

private val DONEM_KALINLIGI = 3.dp

/** Gün hücresinin uzun basma eyleminin adı (TalkBack okur). */
internal const val YENI_KAYIT_EYLEMI = "Bu güne yeni kayıt"
