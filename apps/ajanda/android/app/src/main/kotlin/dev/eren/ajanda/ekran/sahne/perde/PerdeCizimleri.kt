package dev.eren.ajanda.ekran.sahne.perde

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import dev.eren.ajanda.ekran.sahne.tema.LevhaRengi
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/**
 * Perdenin renkleri: hepsi levha takımlarından türer (yeni renk yok). Fon gecenin takımı, kadife domatesin, sırma
 * (altın saçak) domatesin figür rengi, ışık hardalın açık ayrıntısı, ay gecenin figürü. Sahne akşamdır: açık temada da
 * koyu durur; koyu temada levha zeminleri gibi bir ton değişir.
 */
@Immutable
data class PerdeRenkleri(
    val gece: Color,
    val salon: Color,
    val zemin: Color,
    val tahta: Color,
    val isik: Color,
    val ay: Color,
    val kadife: Color,
    val kadifeKoyu: Color,
    val kadifeAcik: Color,
    val sirma: Color,
    val yazi: Color,
    val soluk: Color,
    val gul: Color,
    val gulKoyu: Color,
    val sap: Color,
)

@Composable
@ReadOnlyComposable
fun perdeRenkleri(): PerdeRenkleri {
    val gece = Sahne.levha(LevhaRengi.GECE)
    val domates = Sahne.levha(LevhaRengi.DOMATES)
    val hardal = Sahne.levha(LevhaRengi.HARDAL)
    val pembe = Sahne.levha(LevhaRengi.PEMBE)
    val cam = Sahne.levha(LevhaRengi.CAM)
    return PerdeRenkleri(
        gece = gece.zemin,
        salon = gece.koyuAyrinti,
        zemin = lerp(hardal.koyuAyrinti, gece.zemin, 0.30f),
        tahta = lerp(hardal.koyuAyrinti, hardal.zemin, 0.22f),
        isik = hardal.acikAyrinti,
        ay = gece.figur,
        kadife = domates.zemin,
        kadifeKoyu = domates.koyuAyrinti,
        kadifeAcik = lerp(domates.zemin, domates.figur, 0.24f),
        sirma = domates.figur,
        yazi = gece.yazi,
        soluk = gece.acikAyrinti,
        gul = pembe.zemin,
        gulKoyu = domates.zemin,
        sap = cam.zemin,
    )
}

// -------------------------------------------------------------------------------------------------
// Fon: gece, yıldızlar, ay, ışık konisi
// -------------------------------------------------------------------------------------------------

internal fun DrawScope.fon(r: PerdeRenkleri, ust: Float, zeminUst: Float, ay: Float) {
    drawRect(Brush.verticalGradient(0f to lerp(r.gece, r.salon, 0.35f), 1f to r.gece, startY = 0f, endY = zeminUst))
    val kenar = SahneOlcusu.KENAR * density
    // Yıldızlar: belirlenimli yerler.
    for (i in 0 until 18) {
        val x = kenar + (size.width - 2 * kenar) * karisik(i, 3)
        val y = ust + 6f * density + (zeminUst - ust - 46f * density).coerceAtLeast(1f) * karisik(i, 5)
        val rr = (0.7f + 0.9f * karisik(i, 7)) * density
        drawCircle(r.yazi, rr, Offset(x, y), alpha = 0.25f + 0.5f * karisik(i, 9))
    }
    // Hilal: ay saat ilerledikçe yükselir.
    val ayR = 13f * density
    val ayX = size.width * 0.76f
    val alcak = zeminUst - ayR - 16f * density
    val yuksek = ust + ayR + 14f * density
    val ayY = alcak + (yuksek - alcak) * ay.coerceIn(0f, 1f)
    drawCircle(
        Brush.radialGradient(0f to r.ay.copy(alpha = 0.16f), 1f to Color.Transparent, center = Offset(ayX, ayY), radius = ayR * 3.2f),
        radius = ayR * 3.2f, center = Offset(ayX, ayY),
    )
    val disi = Path().apply { addOval(Rect(Offset(ayX, ayY), ayR)) }
    val oyuk = Path().apply { addOval(Rect(Offset(ayX + ayR * 0.42f, ayY - ayR * 0.26f), ayR * 0.86f)) }
    drawPath(Path.combine(PathOperation.Difference, disi, oyuk), r.ay)
    // Işık konisi: saçağın ortasından zemine.
    val orta = size.width / 2f
    val koni = Path().apply {
        moveTo(orta - 16f * density, ust)
        lineTo(orta + 16f * density, ust)
        lineTo(orta + size.width * 0.40f, zeminUst + (size.height - zeminUst) * 0.75f)
        lineTo(orta - size.width * 0.40f, zeminUst + (size.height - zeminUst) * 0.75f)
        close()
    }
    drawPath(koni, Brush.verticalGradient(0f to r.isik.copy(alpha = 0.13f), 0.7f to r.isik.copy(alpha = 0.05f), 1f to Color.Transparent, startY = ust, endY = size.height))
}

/** Sahne zemini: tahtalar, ön kenar ve ortadaki ışık havuzu. */
internal fun DrawScope.zemin(r: PerdeRenkleri, zeminUst: Float) {
    val derinlik = size.height - zeminUst
    drawRect(
        Brush.verticalGradient(0f to lerp(r.zemin, r.salon, 0.45f), 1f to r.zemin, startY = zeminUst, endY = size.height),
        topLeft = Offset(0f, zeminUst), size = Size(size.width, derinlik),
    )
    // Tahta çizgileri öne doğru açılır (bakış derinliği).
    for (f in floatArrayOf(0.10f, 0.24f, 0.42f, 0.66f)) {
        val y = zeminUst + derinlik * f
        drawLine(r.tahta, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f * density, alpha = 0.55f)
    }
    drawLine(r.salon, Offset(0f, zeminUst), Offset(size.width, zeminUst), strokeWidth = 1.5f * density, alpha = 0.8f)
    // Işık havuzu.
    val merkez = Offset(size.width / 2f, zeminUst + derinlik * 0.62f)
    val yaricap = size.width * 0.44f
    scale(1f, (derinlik * 0.62f / yaricap).coerceIn(0.1f, 1f), pivot = merkez) {
        drawCircle(
            Brush.radialGradient(
                0f to r.isik.copy(alpha = 0.30f), 0.55f to r.isik.copy(alpha = 0.12f), 1f to Color.Transparent,
                center = merkez, radius = yaricap,
            ),
            radius = yaricap, center = merkez,
        )
    }
    // Ön kenar (sırma çizgi).
    drawLine(r.sirma, Offset(0f, size.height - 1f * density), Offset(size.width, size.height - 1f * density), strokeWidth = 2f * density, alpha = 0.45f)
}

/** Oyuncunun zemindeki gölgesi. */
internal fun DrawScope.golge(r: PerdeRenkleri, x: Float, alt: Float, g: Float, alfa: Float) {
    if (alfa <= 0.01f) return
    drawOval(r.salon, topLeft = Offset(x + g * 0.06f, alt - 4f * density), size = Size(g * 0.88f, 9f * density), alpha = 0.55f * alfa)
}

// -------------------------------------------------------------------------------------------------
// Kadife: inen perde, saçak, yan perdeler
// -------------------------------------------------------------------------------------------------

/** Kıvrımlı kadife yüzey: her kıvrım koyu → kadife → açık → kadife → koyu. */
private fun DrawScope.kivrimlar(r: PerdeRenkleri, sol: Float, ust: Float, sag: Float, alt: Float, kivrim: Float) {
    val n = ceil((sag - sol) / kivrim).toInt().coerceAtLeast(1)
    val w = (sag - sol) / n
    for (i in 0 until n) {
        val x = sol + i * w
        drawRect(
            Brush.horizontalGradient(
                0f to r.kadifeKoyu, 0.22f to r.kadife, 0.5f to r.kadifeAcik, 0.78f to r.kadife, 1f to r.kadifeKoyu,
                startX = x, endX = x + w,
            ),
            topLeft = Offset(x, ust), size = Size(w + 0.5f, alt - ust),
        )
    }
}

/** İnen perde: ekranı örten kadife, altında sırma saçak ve püsküller. */
internal fun DrawScope.inenPerde(r: PerdeRenkleri) {
    val sacakBoyu = 7f * density
    val alt = size.height - sacakBoyu
    kivrimlar(r, 0f, 0f, size.width, alt, 38f * density)
    // Kıvrımlar dipte hafif dalgalanır: koyu bir gölge bandı.
    drawRect(
        Brush.verticalGradient(0f to Color.Transparent, 1f to r.kadifeKoyu.copy(alpha = 0.55f), startY = alt - 40f * density, endY = alt),
        topLeft = Offset(0f, alt - 40f * density), size = Size(size.width, 40f * density),
    )
    drawRect(r.sirma, topLeft = Offset(0f, alt), size = Size(size.width, 3f * density))
    var x = 3f * density
    while (x < size.width) {
        drawLine(r.sirma, Offset(x, alt + 3f * density), Offset(x, size.height), strokeWidth = 1.6f * density, cap = StrokeCap.Round, alpha = 0.9f)
        x += 5f * density
    }
}

/** Üstteki saçak (pelmet): dalgalı alt kenar, sırma şerit, birleşim yerlerinde püskül. [ust]: durum çubuğu payı. */
internal fun DrawScope.sacak(r: PerdeRenkleri, ust: Float, boy: Float) {
    val govde = ust + boy * 0.58f
    val dalgaG = 46f * density
    val n = ceil(size.width / dalgaG).toInt().coerceAtLeast(1)
    val w = size.width / n
    val yol = Path().apply {
        moveTo(0f, 0f)
        lineTo(size.width, 0f)
        lineTo(size.width, govde)
        for (i in n - 1 downTo 0) {
            val x1 = i * w
            quadraticTo(x1 + w / 2f, ust + boy * 1.12f, x1, govde)
        }
        close()
    }
    drawPath(yol, Brush.verticalGradient(0f to r.kadifeKoyu, 0.5f to r.kadife, 1f to r.kadifeKoyu, startY = 0f, endY = ust + boy))
    // Kıvrım ışıkları.
    for (i in 0 until n) {
        val x = i * w + w / 2f
        drawLine(r.kadifeAcik, Offset(x, 0f), Offset(x, ust + boy * 0.8f), strokeWidth = w * 0.18f, alpha = 0.35f)
    }
    val kenar = Path().apply {
        moveTo(size.width, govde)
        for (i in n - 1 downTo 0) {
            val x1 = i * w
            quadraticTo(x1 + w / 2f, ust + boy * 1.12f, x1, govde)
        }
    }
    drawPath(kenar, r.sirma, style = Stroke(width = 2.2f * density))
    drawLine(r.sirma, Offset(0f, ust + boy * 0.30f), Offset(size.width, ust + boy * 0.30f), strokeWidth = 1.4f * density, alpha = 0.7f)
    for (i in 0..n) drawCircle(r.sirma, 2.6f * density, Offset(i * w, govde + 2.5f * density))
}

/**
 * Yan perdeler: yukarıda geniş, [bagY]'de sırma kuşakla toplanmış, altta dar sarkan. Program yazısı aşağıda dar
 * kısmın içinde kalır.
 */
internal fun DrawScope.yanPerdeler(r: PerdeRenkleri, bagY: Float) {
    yanPerde(r, bagY)
    scale(-1f, 1f, pivot = Offset(size.width / 2f, size.height / 2f)) { yanPerde(r, bagY) }
}

private fun DrawScope.yanPerde(r: PerdeRenkleri, bagY: Float) {
    val genis = SahneOlcusu.KENAR * density * 1.35f
    val dar = SahneOlcusu.KENAR * density * 0.62f
    val sarkan = 12f * density
    val yol = Path().apply {
        moveTo(0f, 0f)
        lineTo(genis, 0f)
        cubicTo(genis * 0.98f, bagY * 0.45f, dar * 1.25f, bagY * 0.8f, dar, bagY)
        cubicTo(dar * 0.85f, bagY + 30f * density, sarkan, bagY + 60f * density, sarkan, size.height)
        lineTo(0f, size.height)
        close()
    }
    drawPath(
        yol,
        Brush.horizontalGradient(
            0f to r.kadifeKoyu, 0.35f to r.kadife, 0.62f to r.kadifeAcik, 1f to r.kadifeKoyu,
            startX = 0f, endX = genis,
        ),
    )
    // İki kıvrım çizgisi.
    for (k in floatArrayOf(0.33f, 0.66f)) {
        val c = Path().apply {
            moveTo(genis * k, 0f)
            cubicTo(genis * k, bagY * 0.5f, dar * k * 1.2f, bagY * 0.85f, dar * k, bagY)
            lineTo(sarkan * k, size.height)
        }
        drawPath(c, r.kadifeKoyu, style = Stroke(width = 1.2f * density), alpha = 0.55f)
    }
    // Kuşak ve püskül.
    drawRoundRect(r.sirma, topLeft = Offset(-2f * density, bagY - 4f * density), size = Size(dar + 6f * density, 8f * density), cornerRadius = CornerRadius(4f * density))
    drawLine(r.sirma, Offset(dar + 2f * density, bagY + 3f * density), Offset(dar + 3f * density, bagY + 16f * density), strokeWidth = 2f * density, cap = StrokeCap.Round)
    drawCircle(r.sirma, 3.2f * density, Offset(dar + 3f * density, bagY + 18f * density))
}

/**
 * Perde inince önündeki sahne kenarı: [ust]'ten aşağısı tahta zemin, üst kenarda perdenin sırma eteği (perde zemine
 * değer gibi). Lamba bu zeminde durur.
 */
internal fun DrawScope.onZemin(r: PerdeRenkleri, ust: Float) {
    drawRect(
        Brush.verticalGradient(0f to r.zemin, 1f to r.salon, startY = ust, endY = size.height),
        topLeft = Offset(0f, ust), size = Size(size.width, size.height - ust),
    )
    drawLine(r.tahta, Offset(0f, ust + (size.height - ust) * 0.35f), Offset(size.width, ust + (size.height - ust) * 0.35f), strokeWidth = 1f * density, alpha = 0.5f)
    val etek = 9f * density
    drawRect(r.sirma, topLeft = Offset(0f, ust - etek), size = Size(size.width, 3f * density))
    var x = 3f * density
    while (x < size.width) {
        drawLine(r.sirma, Offset(x, ust - etek + 3f * density), Offset(x, ust), strokeWidth = 1.6f * density, cap = StrokeCap.Round, alpha = 0.9f)
        x += 5f * density
    }
}

// -------------------------------------------------------------------------------------------------
// Hayalet lamba ve çiçek
// -------------------------------------------------------------------------------------------------

/**
 * Hayalet lamba (tiyatro geleneği: boş sahnede gece boyunca yanık bırakılan tek ampul). [taban]: ayağın zemine
 * değdiği nokta; [olcek] dp başına; [parilti] 0..1 halenin gücü.
 */
internal fun DrawScope.hayaletLamba(r: PerdeRenkleri, taban: Offset, olcek: Float, parilti: Float) {
    val s = olcek * density
    val ampul = Offset(taban.x, taban.y - 74f * s)
    // Hale ve zemindeki ışık.
    drawCircle(
        Brush.radialGradient(0f to r.isik.copy(alpha = 0.55f * parilti), 0.4f to r.isik.copy(alpha = 0.18f * parilti), 1f to Color.Transparent, center = ampul, radius = 90f * s),
        radius = 90f * s, center = ampul,
    )
    scale(1f, 0.22f, pivot = taban) {
        drawCircle(
            Brush.radialGradient(0f to r.isik.copy(alpha = 0.35f * parilti), 1f to Color.Transparent, center = taban, radius = 60f * s),
            radius = 60f * s, center = taban,
        )
    }
    val govde = r.soluk
    // Üç ayak ve direk.
    val bag = Offset(taban.x, taban.y - 16f * s)
    for (dx in floatArrayOf(-14f, 14f, 3f)) {
        drawLine(govde, bag, Offset(taban.x + dx * s, taban.y + if (dx == 3f) 3f * s else 0f), strokeWidth = 2f * s, cap = StrokeCap.Round)
    }
    drawLine(govde, bag, Offset(taban.x, ampul.y + 8f * s), strokeWidth = 2.4f * s, cap = StrokeCap.Round)
    // Ampul ve kafes.
    drawCircle(r.isik, 6.5f * s, ampul)
    drawCircle(Color.White, 3f * s, ampul, alpha = 0.9f)
    drawRoundRect(
        govde, topLeft = Offset(ampul.x - 9f * s, ampul.y - 11f * s), size = Size(18f * s, 20f * s),
        cornerRadius = CornerRadius(8f * s), style = Stroke(width = 1.3f * s), alpha = 0.85f,
    )
    drawLine(govde, Offset(ampul.x, ampul.y - 11f * s), Offset(ampul.x, ampul.y + 9f * s), strokeWidth = 1.1f * s, alpha = 0.6f)
}

/** Sahneye atılan gül: beş yaprak, koyu göbek, sap ve yaprak. */
internal fun DrawScope.gul(r: PerdeRenkleri, merkez: Offset, olcek: Float, aci: Float, pembe: Boolean) {
    val s = olcek * density
    translate(merkez.x, merkez.y) {
        rotate(aci, pivot = Offset.Zero) {
            drawLine(r.sap, Offset.Zero, Offset(0f, 13f * s), strokeWidth = 1.8f * s, cap = StrokeCap.Round)
            drawOval(r.sap, topLeft = Offset(0.5f * s, 6f * s), size = Size(5f * s, 2.6f * s))
            val yaprak = if (pembe) r.gul else r.gulKoyu
            for (k in 0 until 5) {
                val a = Math.toRadians((k * 72.0) - 90.0)
                drawCircle(yaprak, 2.9f * s, Offset((cos(a) * 2.5f * s).toFloat(), (sin(a) * 2.5f * s).toFloat()))
            }
            drawCircle(if (pembe) r.gulKoyu else r.kadifeKoyu, 2.1f * s, Offset.Zero)
        }
    }
}
