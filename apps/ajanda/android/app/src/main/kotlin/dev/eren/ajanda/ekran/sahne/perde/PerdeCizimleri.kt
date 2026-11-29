package dev.eren.ajanda.ekran.sahne.perde

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.eren.ajanda.ekran.sahne.tema.KulisRenkleri
import dev.eren.ajanda.ekran.sahne.tema.LevhaRengi
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Perdenin renkleri: hepsi levha takımlarından ve Kulis'in gravür mürekkebinden türer (yeni renk yok). Salon gecenin
 * takımı, kadife domatesin (fotoğrafın ışığı bu renge çekilir, [kadifeSuzgeci]), sırma (altın saçak) domatesin figür
 * rengi, ışık hardalın açık ayrıntısı, fon perdesinin zemini gravürün mürekkebi. Sahne akşamdır: açık temada da koyu
 * durur; koyu temada levha zeminleri gibi bir ton değişir.
 */
@Immutable
data class PerdeRenkleri(
    val gece: Color,
    val salon: Color,
    val zemin: Color,
    val tahta: Color,
    val isik: Color,
    /** Fon perdesinin gravür gelmeden önceki (ve altındaki) rengi. */
    val fonZemini: Color,
    /** Kadifenin ışık alan yeri (fotoğrafın en aydınlık değeri bu renge çekilir). */
    val kadife: Color,
    val kadifeKoyu: Color,
    /** Kadifenin ışık almayan yeri ve kumaşın üstüne düşen gölgeler. */
    val kadifeGolge: Color,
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
        fonZemini = KulisRenkleri.GravurKoyu,
        kadife = domates.zemin,
        kadifeKoyu = domates.koyuAyrinti,
        kadifeGolge = lerp(domates.koyuAyrinti, Color.Black, 0.8f),
        sirma = domates.figur,
        yazi = gece.yazi,
        soluk = gece.acikAyrinti,
        gul = pembe.zemin,
        gulKoyu = domates.zemin,
        sap = cam.zemin,
    )
}

// -------------------------------------------------------------------------------------------------
// Fon perdesi: haftanın gravürü
// -------------------------------------------------------------------------------------------------

/**
 * Sahnenin arkasına asılı fon perdesi: haftanın gravürü, mürekkep ve kâğıt arasında ikili tonda ([PerdeMalzemesi.fon]),
 * üstünde karartma (KULIS.md §14.3). Karartma düz değil: sahne ışığının düştüğü orta alt daha açık, saçağın altı ve
 * yan perdelerin dibi gölgede (eski ışık konisinin işini görür; levhalar önünde öne çıkar). [ust]: saçağın altı.
 */
internal fun DrawScope.fon(r: PerdeRenkleri, m: PerdeMalzemesi, ust: Float, zeminUst: Float) {
    val alan = Size(size.width, zeminUst)
    drawRect(r.fonZemini, size = alan)
    // Gravür saçağın dalgalarının ardından başlar; görünen pencere saçağın altı ile zemin arasıdır.
    val tepe = (ust - 20f * density).coerceAtLeast(0f)
    val g = m.fon
    val alfa = m.fonAlfa
    if (g != null && alfa > 0f && zeminUst > tepe) {
        val en = size.width
        val boy = zeminUst - tepe
        val olcek = max(en / g.width, boy / g.height)
        val kw = (en / olcek).roundToInt().coerceIn(1, g.width)
        val kh = (boy / olcek).roundToInt().coerceIn(1, g.height)
        drawImage(
            g,
            srcOffset = IntOffset(((g.width - kw) * m.fonOdagi.x).roundToInt(), ((g.height - kh) * m.fonOdagi.y).roundToInt()),
            srcSize = IntSize(kw, kh),
            dstOffset = IntOffset(0, tepe.toInt()),
            dstSize = IntSize(ceil(en).toInt(), ceil(boy).toInt() + 1),
            alpha = alfa,
            colorFilter = m.fonSuzgeci,
            filterQuality = FilterQuality.Medium,
        )
    }
    // Karartma: ışık orta altta toplanır.
    drawRect(
        Brush.radialGradient(
            0f to Color.Black.copy(alpha = PerdeDokusu.KARARTMA_ORTA), 1f to Color.Black.copy(alpha = PerdeDokusu.KARARTMA_KENAR),
            center = Offset(size.width / 2f, zeminUst), radius = size.width * 0.8f,
        ),
        size = alan,
    )
    // Saçağın ve yan perdelerin fona düşen gölgesi.
    val golgeUst = ust - 14f * density
    val golgeAlt = golgeUst + 44f * density
    drawRect(
        Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.6f), 1f to Color.Transparent, startY = golgeUst, endY = golgeAlt),
        size = Size(size.width, golgeAlt.coerceAtMost(zeminUst)),
    )
    val yanGolge = SahneOlcusu.KENAR * density * 2.3f
    drawRect(Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.5f), 1f to Color.Transparent, startX = 0f, endX = yanGolge), size = Size(yanGolge, zeminUst))
    drawRect(
        Brush.horizontalGradient(0f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.5f), startX = size.width - yanGolge, endX = size.width),
        topLeft = Offset(size.width - yanGolge, 0f), size = Size(yanGolge, zeminUst),
    )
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

/** İnen perde: ekranı örten kadife (fotoğraf, ortadan aynalı), altında sırma saçak ve püsküller. */
internal fun DrawScope.inenPerde(r: PerdeRenkleri, m: PerdeMalzemesi) {
    val sacakBoyu = 7f * density
    val alt = size.height - sacakBoyu
    // Çift sayıda yarım: perde ortadan bakışımlı; telefonda bir sol bir sağ yarı, geniş ekranda daha çok.
    val cift = (size.width / (2f * PerdeDokusu.YARI_GENISLIK * density)).roundToInt().coerceAtLeast(1)
    val yari = size.width / (2 * cift)
    kadifeDose(m, 0f, 0f, size.width, alt, yari, PerdeDokusu.KADIFE_UST, 1f)
    // Perde yayla inip yere değince bir kez seker; o an üst kenarı saçağın altına kadar iner. Kumaş yukarıda da sürer
    // (fotoğrafın karanlık üst bölümü), yoksa sekerken tepeden sahne görünürdü.
    val uzanti = size.height * PerdeDokusu.UZANTI
    kadifeDose(m, 0f, -uzanti, size.width, uzanti, yari, PerdeDokusu.UZANTI_UST, PerdeDokusu.KADIFE_UST)
    // Etek zemine yakın yerde kendi gölgesine girer.
    drawRect(
        Brush.verticalGradient(0f to Color.Transparent, 1f to r.kadifeGolge.copy(alpha = 0.6f), startY = alt - 40f * density, endY = alt),
        topLeft = Offset(0f, alt - 40f * density), size = Size(size.width, 40f * density),
    )
    drawRect(r.sirma, topLeft = Offset(0f, alt), size = Size(size.width, 3f * density))
    var x = 3f * density
    while (x < size.width) {
        drawLine(r.sirma, Offset(x, alt + 3f * density), Offset(x, size.height), strokeWidth = 1.6f * density, cap = StrokeCap.Round, alpha = 0.9f)
        x += 5f * density
    }
}

/**
 * Üstteki saçak (pelmet): dalgalı alt kenar, sırma şerit, birleşim yerlerinde püskül. Kumaşı kadife fotoğrafının
 * aydınlık bandı (asıl perdeden sık kıvrımlı); üstü ve dalga birleşimleri gölgeli. [ust]: durum çubuğu payı.
 */
internal fun DrawScope.sacak(r: PerdeRenkleri, m: PerdeMalzemesi, ust: Float, boy: Float) {
    val govde = ust + boy * 0.58f
    val dalgaG = 46f * density
    val n = ceil(size.width / dalgaG).toInt().coerceAtLeast(1)
    val w = size.width / n
    val dip = ust + boy * 1.12f
    val yol = Path().apply {
        moveTo(0f, 0f)
        lineTo(size.width, 0f)
        lineTo(size.width, govde)
        for (i in n - 1 downTo 0) {
            val x1 = i * w
            quadraticTo(x1 + w / 2f, dip, x1, govde)
        }
        close()
    }
    // Saçağın altına düşen gölge (inik perdenin ve fonun üstünde saçağı kumaştan ayırır).
    translate(0f, 3f * density) { drawPath(yol, Color.Black, alpha = 0.28f) }
    clipPath(yol) {
        kadifeDose(m, 0f, 0f, size.width, dip, w * 2f, PerdeDokusu.SACAK_UST, PerdeDokusu.SACAK_ALT)
        // Üst kenar (ve durum çubuğunun ardı) gölgede; kumaş aşağı doğru ışığa çıkar.
        drawRect(
            Brush.verticalGradient(0f to r.kadifeGolge.copy(alpha = 0.78f), 1f to Color.Transparent, startY = 0f, endY = ust + boy * 0.62f),
            size = Size(size.width, ust + boy * 0.62f),
        )
        // Dalgaların toplandığı yerler.
        val bogum = w * 0.26f
        for (i in 0..n) {
            val x = i * w
            drawRect(
                Brush.horizontalGradient(0f to Color.Transparent, 0.5f to r.kadifeGolge.copy(alpha = 0.36f), 1f to Color.Transparent, startX = x - bogum, endX = x + bogum),
                topLeft = Offset(x - bogum, 0f), size = Size(bogum * 2f, dip),
            )
        }
    }
    val kenar = Path().apply {
        moveTo(size.width, govde)
        for (i in n - 1 downTo 0) {
            val x1 = i * w
            quadraticTo(x1 + w / 2f, dip, x1, govde)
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
internal fun DrawScope.yanPerdeler(r: PerdeRenkleri, m: PerdeMalzemesi, bagY: Float) {
    yanPerde(r, m, bagY)
    scale(-1f, 1f, pivot = Offset(size.width / 2f, size.height / 2f)) { yanPerde(r, m, bagY) }
}

private fun kubik(p0: Float, p1: Float, p2: Float, p3: Float, t: Float): Float {
    val u = 1f - t
    return u * u * u * p0 + 3f * u * u * t * p1 + 3f * u * t * t * p2 + t * t * t * p3
}

/** Kübik eğride ([k]: x0, y0 … x3, y3; y tekdüze artar) [y] yüksekliğindeki x. */
private fun kubikteX(k: FloatArray, y: Float): Float {
    var a = 0f
    var b = 1f
    repeat(14) {
        val t = (a + b) / 2f
        if (kubik(k[1], k[3], k[5], k[7], t) < y) a = t else b = t
    }
    return kubik(k[0], k[2], k[4], k[6], (a + b) / 2f)
}

private fun DrawScope.yanPerde(r: PerdeRenkleri, m: PerdeMalzemesi, bagY: Float) {
    val genis = SahneOlcusu.KENAR * density * 1.35f
    val dar = SahneOlcusu.KENAR * density * 0.62f
    val sarkan = 12f * density
    // İç kenar: kuşağa doğru toplanan, kuşağın altında sarkan iki eğri.
    val ustEgri = floatArrayOf(genis, 0f, genis * 0.98f, bagY * 0.45f, dar * 1.25f, bagY * 0.8f, dar, bagY)
    val altEgri = floatArrayOf(dar, bagY, dar * 0.85f, bagY + 30f * density, sarkan, bagY + 60f * density, sarkan, size.height)
    fun Path.icKenar() {
        cubicTo(ustEgri[2], ustEgri[3], ustEgri[4], ustEgri[5], ustEgri[6], ustEgri[7])
        cubicTo(altEgri[2], altEgri[3], altEgri[4], altEgri[5], altEgri[6], altEgri[7])
    }
    val kenar = Path().apply {
        moveTo(genis, 0f)
        icKenar()
    }
    val yol = Path().apply {
        moveTo(0f, 0f)
        lineTo(genis, 0f)
        icKenar()
        lineTo(0f, size.height)
        close()
    }
    // Perdenin arkasındakine (fon, zemin, inik perde) düşen gölgesi: kenar boyunca genişten dara üç kat.
    for ((yariKalinlik, alfa) in GOLGE_KATLARI) {
        drawPath(kenar, Color.Black, alpha = alfa, style = Stroke(width = yariKalinlik * 2f * density))
    }
    clipPath(yol) {
        // Kumaş yatay şeritler hâlinde, her şerit o yükseklikteki genişliğe sıkıştırılarak çizilir: fotoğrafın
        // kıvrımları kuşağa doğru toplanır (düz kırpılsaydı kıvrımlar kenarda kesilirdi).
        val k = m.kadife
        val kaynakEn = k.width / 2
        val kaynakUst = k.height * PerdeDokusu.YAN_UST
        val kaynakBoy = k.height - kaynakUst
        val serit = 6f * density
        fun en(y: Float) = if (y <= bagY) kubikteX(ustEgri, y) else kubikteX(altEgri, y.coerceAtMost(size.height))
        var y = 0f
        while (y < size.height) {
            val w = max(en(y), en(y + serit)) + 1f
            val sy = (kaynakUst + kaynakBoy * (y / size.height)).toInt().coerceIn(0, k.height - 1)
            val sh = ceil(kaynakBoy * serit / size.height).toInt().coerceIn(1, k.height - sy)
            drawImage(
                k, IntOffset(0, sy), IntSize(kaynakEn, sh), IntOffset(0, y.toInt()), IntSize(ceil(w).toInt(), ceil(serit).toInt() + 1),
                colorFilter = m.kadifeSuzgeci,
            )
            y += serit
        }
        drawRect(m.gren, size = Size(genis + 1f, size.height), alpha = PerdeDokusu.GREN, blendMode = BlendMode.Overlay)
        // Sahne ışığı kuşağın altına inmez: program yazısının yanında kumaş loşta kalır.
        val los = bagY + 24f * density
        drawRect(
            Brush.verticalGradient(0f to Color.Transparent, 1f to r.kadifeGolge.copy(alpha = 0.62f), startY = los, endY = los + 120f * density),
            topLeft = Offset(0f, los), size = Size(genis, (size.height - los).coerceAtLeast(0f)),
        )
    }
    // Kuşak ve püskül.
    drawRoundRect(r.sirma, topLeft = Offset(-2f * density, bagY - 4f * density), size = Size(dar + 6f * density, 8f * density), cornerRadius = CornerRadius(4f * density))
    drawLine(r.sirma, Offset(dar + 2f * density, bagY + 3f * density), Offset(dar + 3f * density, bagY + 16f * density), strokeWidth = 2f * density, cap = StrokeCap.Round)
    drawCircle(r.sirma, 3.2f * density, Offset(dar + 3f * density, bagY + 18f * density))
}

/** Yan perdenin arkasına düşen gölgesi: (yarı kalınlık dp, saydamlık) katları. */
private val GOLGE_KATLARI = listOf(11f to 0.10f, 6.5f to 0.13f, 3f to 0.17f)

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
