package dev.eren.ajanda.ekran.sahne.kulis.halka

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne

/** Lejantın ikinci satırındaki işaretler (§5.4). "şarj" belgede yoktu; gri ince çizginin anlamı yazısız kalmasın diye eklendi. */
enum class LejantIsareti(val ad: String) {
    BITEN_IS("biten iş"),
    PLAN("plan"),
    GECIKME("gecikme"),
    UYKU("tahmini uyku"),
    SARJ("şarj"),
    ADIM("adım"),

    /** Dinleme çizgisi; yalnız günde çalan medya varsa lejanta girer (KULIS-KAYNAKLAR.md §7.1). */
    MEDYA("çalan medya"),

    /** Çalan medyanın bilinmediği aralık (seyrek noktalar); yalnız günde böyle bir aralık varsa lejanta girer. */
    MEDYA_YOK("medya bilinmiyor"),
}

/**
 * Halkanın lejantı (§5.4): ilk satırda dört grup (10 dp daire + ad), ikinci satırda işaretler. Öğeler metindir;
 * renk tek başına anlam taşımaz. Dar ekranda satırlar kendiliğinden alta kayar. TalkBack'te tek düğüm.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HalkaLejanti(
    modifier: Modifier = Modifier,
    renk: HalkaRenkleri = halkaRenkleri(),
    medya: Boolean = false,
    medyaBoslugu: Boolean = false,
    pc: Boolean = false,
) {
    val stil = Sahne.kulisYazi.kucuk
    Column(
        modifier
            .testTag(HALKA_LEJANT)
            .semantics(mergeDescendants = true) { contentDescription = "Lejant" },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            HalkaGrubu.entries.forEach { g ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Canvas(Modifier.size(10.dp)) {
                        if (g == HalkaGrubu.DIGER) {
                            drawCircle(digerFircasi(renk, 3.dp.toPx()))
                        } else {
                            drawCircle(renk.grup(g))
                        }
                    }
                    Metin(g.ad, stil = stil, renk = renk.murekkep)
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            LejantIsareti.entries.filter { (medya || it != LejantIsareti.MEDYA) && (medyaBoslugu || it != LejantIsareti.MEDYA_YOK) }.forEach { i ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Canvas(Modifier.size(width = 14.dp, height = 12.dp)) { isaretCiz(i, renk) }
                    Metin(i.ad, stil = stil, renk = renk.kursun)
                }
            }
        }
        // Üçüncü satır (KULIS-KAYNAKLAR.md §7.1), yalnız bilgisayar izi varsa: iç içe izlerin sırası, metinle.
        if (pc) Metin(HalkaMetni.LEJANT_CIHAZLAR, stil = stil, renk = renk.kursun)
    }
}

private fun DrawScope.isaretCiz(i: LejantIsareti, renk: HalkaRenkleri) {
    val c = Offset(size.width / 2f, size.height / 2f)
    when (i) {
        LejantIsareti.BITEN_IS -> drawCircle(renk.murekkep, radius = 4.5.dp.toPx(), center = c)
        LejantIsareti.PLAN -> drawLine(renk.maviKalem, Offset(c.x, 0f), Offset(c.x, size.height), 2.dp.toPx())
        LejantIsareti.GECIKME -> drawLine(renk.kirmiziKalem, Offset(0f, c.y), Offset(size.width, c.y), 2.dp.toPx())
        LejantIsareti.UYKU -> drawRect(renk.uyku, Offset(0f, c.y - 3.dp.toPx()), Size(size.width, 6.dp.toPx()))
        LejantIsareti.SARJ -> drawLine(renk.kursun, Offset(0f, c.y), Offset(size.width, c.y), 2.dp.toPx())
        LejantIsareti.MEDYA -> drawLine(
            renk.murekkep.copy(alpha = 0.5f), Offset(0f, c.y), Offset(size.width, c.y), 2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(HalkaOlcu.MEDYA_CIZGI.dp.toPx(), HalkaOlcu.MEDYA_ARA.dp.toPx())),
        )
        LejantIsareti.MEDYA_YOK -> drawLine(
            renk.kursun.copy(alpha = 0.7f), Offset(1.dp.toPx(), c.y), Offset(size.width, c.y), 2.dp.toPx(), cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.01f, HalkaOlcu.MEDYA_NOKTA_ADIM.dp.toPx())),
        )
        LejantIsareti.ADIM -> drawLine(
            renk.murekkep.copy(alpha = 0.7f), Offset(c.x, 2.dp.toPx()), Offset(c.x, size.height - 2.dp.toPx()),
            3.dp.toPx(), cap = StrokeCap.Round,
        )
    }
}

const val HALKA_LEJANT = "halka_lejant"
