package dev.eren.ajanda.ekran.sahne.kulis.plan

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.tema.KulisRenkleri
import kotlin.math.max
import kotlin.math.min

/** Mini çizelgenin ölçüsü (§5.6): 150 × 24 dp; çentik 2 × 16, bitiş dairesi 9, çizgi 2 dp. */
internal object CizelgeOlcu {
    val GENISLIK = 150.dp
    val YUKSEKLIK = 24.dp
    val CENTIK_KALINLIK = 2.dp
    val CENTIK_BOY = 16.dp
    val DAIRE = 9.dp
    val CIZGI = 2.dp
}

/**
 * Çizimin o anki ilerlemesi (0..1; nokta yayla 1'i biraz aşabilir). Okumalar çizim sırasında yapılır: kare kare
 * yalnız yeniden çizilir, yeniden ölçülmez.
 * @property centik plan çentiğinin boyu (ilk 120 ms; kalemin kâğıda değmesi).
 * @property cizgi plandan bitişe uzanan çizginin ne kadarının çizildiği.
 * @property nokta bitiş dairesinin ölçeği.
 * @property vurgu satıra dokununca çentiğin kısa bir an uzaması (1 → 0).
 */
internal class CizelgeIlerlemesi(
    val centik: () -> Float,
    val cizgi: () -> Float,
    val nokta: () -> Float,
    val vurgu: () -> Float,
) {
    companion object {
        val Tam = CizelgeIlerlemesi({ 1f }, { 1f }, { 1f }, { 0f })
    }
}

/**
 * Plan ile gerçeğin mini çizelgesi (§5.6): yatay ölçek planın −60 dk'sından +120 dk'sına. Mavi kalemle plan çentiği,
 * mürekkeple bitiş dairesi, aradaki çizgi ≥ 10 dk geçse kırmızı kalem, değilse kurşun. Ölçek dışındaki bitiş kenarda
 * yarım daire. Tahmini bitiş (motor kaydın son değişiminden kestirdi) içi boş halka. Başka güne alınan işte plandan
 * sağ kenara kesik kırmızı çizgi ve ok ucu. Kalem çizgisi el gibi çok hafif titrer (kayıt kimliğinden sabit tohum;
 * her açılışta aynı). Dekoratiftir: anlamı satırın metni ve TalkBack metni taşır (§12).
 */
@Composable
internal fun PlanCizelgesi(
    kalem: PlanKalemi,
    renk: KulisRenkleri,
    modifier: Modifier = Modifier,
    ilerleme: CizelgeIlerlemesi = CizelgeIlerlemesi.Tam,
) {
    val tohum = kalem.kimlik.hashCode()
    Canvas(modifier.size(CizelgeOlcu.GENISLIK, CizelgeOlcu.YUKSEKLIK)) {
        val w = size.width
        val cy = size.height / 2f
        val xp = w * PlanHesap.PLAN_KONUMU
        clipRect {
            // Ölçeğin tabanı: kâğıda bastırılmış silik çizgi (yalnız yön verir; veri değildir).
            drawLine(renk.oluk, Offset(0f, cy), Offset(w, cy), strokeWidth = 1.dp.toPx())

            val cizgi = ilerleme.cizgi().coerceIn(0f, 1f)
            val fark = kalem.farkDk
            when {
                fark != null -> {
                    val xe = w * PlanHesap.konum(fark)
                    val kalemRengi = if (kalem.sonuc == PlanSonucu.GEC) renk.kirmiziKalem else renk.kursun
                    if (cizgi > 0f && xe != xp) {
                        val uc = xp + (xe - xp) * cizgi
                        clipRect(left = min(xp, uc), right = max(xp, uc)) {
                            drawPath(titrekCizgi(xp, xe, cy, tohum), kalemRengi, style = Stroke(CizelgeOlcu.CIZGI.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                    }
                    bitisDairesi(xe, cy, ilerleme.nokta(), kalem.bitisKesin, renk)
                }
                kalem.sonuc == PlanSonucu.TASINDI -> {
                    val son = w - 1.5.dp.toPx()
                    if (cizgi > 0f) {
                        val uc = xp + (son - xp) * cizgi
                        val kesik = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
                        drawLine(renk.kirmiziKalem, Offset(xp, cy), Offset(uc, cy), strokeWidth = 1.5.dp.toPx(), pathEffect = kesik)
                        val a = ilerleme.nokta().coerceIn(0f, 1f)
                        if (a > 0f) {
                            val o = 4.dp.toPx()
                            val k = renk.kirmiziKalem.copy(alpha = a)
                            drawLine(k, Offset(son - o, cy - o), Offset(son, cy), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
                            drawLine(k, Offset(son - o, cy + o), Offset(son, cy), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
                        }
                    }
                }
            }
            planCentigi(xp, cy, ilerleme.centik(), ilerleme.vurgu(), tohum, if (kalem.sonuc == PlanSonucu.IPTAL) renk.kursun else renk.maviKalem)
        }
    }
}

/** Mavi kalemle dikey çentik; kalem eli gibi ±3° eğik (sabit tohum). [vurgu] dokununca boyu %35 uzar. */
private fun DrawScope.planCentigi(x: Float, cy: Float, boy: Float, vurgu: Float, tohum: Int, renk: Color) {
    if (boy <= 0f) return
    val yari = CizelgeOlcu.CENTIK_BOY.toPx() / 2f * boy * (1f + 0.35f * vurgu)
    rotate(degrees = 3f * gurultu(tohum, 97), pivot = Offset(x, cy)) {
        drawLine(renk, Offset(x, cy - yari), Offset(x, cy + yari), strokeWidth = CizelgeOlcu.CENTIK_KALINLIK.toPx(), cap = StrokeCap.Round)
    }
}

/** Bitiş dairesi; kesin değilse içi kâğıt, kenarı mürekkep (tahmini). Kenarda yarısı kırpılır (ölçek dışı). */
private fun DrawScope.bitisDairesi(x: Float, cy: Float, olcek: Float, kesin: Boolean, renk: KulisRenkleri) {
    if (olcek <= 0f) return
    val r = CizelgeOlcu.DAIRE.toPx() / 2f * olcek
    if (kesin) {
        drawCircle(renk.murekkep, r, Offset(x, cy))
    } else {
        drawCircle(renk.kagit, r, Offset(x, cy))
        val k = 1.5.dp.toPx()
        drawCircle(renk.murekkep, r - k / 2f, Offset(x, cy), style = Stroke(k))
    }
}

/** Plandan bitişe kalem çizgisi: her ~6 dp'de bir ±0.45 dp sapan, uçları tam eksende yol. */
private fun DrawScope.titrekCizgi(x0: Float, x1: Float, cy: Float, tohum: Int): Path {
    val p = Path()
    val adim = 6.dp.toPx()
    val genlik = 0.45.dp.toPx()
    val n = max(1, ((x1 - x0) / adim).toInt().let { if (it < 0) -it else it })
    p.moveTo(x0, cy)
    for (i in 1 until n) {
        val x = x0 + (x1 - x0) * i / n
        p.lineTo(x, cy + genlik * gurultu(tohum, i))
    }
    p.lineTo(x1, cy)
    return p
}

/** Sabit tohumlu gürültü (−1..1): aynı kayıt her çizimde aynı titremeyi alır. */
internal fun gurultu(tohum: Int, i: Int): Float {
    var x = tohum * 0x27d4eb2d + i * 0x165667b1
    x = x xor (x ushr 15)
    x *= 0x2c1b3c6d
    x = x xor (x ushr 12)
    return ((x and 0xFFFF) / 65535f) * 2f - 1f
}
