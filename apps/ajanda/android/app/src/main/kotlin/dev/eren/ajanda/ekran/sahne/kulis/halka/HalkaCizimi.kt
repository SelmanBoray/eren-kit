package dev.eren.ajanda.ekran.sahne.kulis.halka

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Halkanın çizime hazır hâli (günden bir kez hesaplanır). Açılar derece, 0° tepe, saat yönü.
 */
@Immutable
internal class HalkaSahnesi(val gun: HalkaGunu) {
    private val L = gun.uzunlukDk

    /** Komşu yaylar arasındaki 2 dp kâğıt boşluğunun açısı (ekran izinin orta yarıçapında). */
    private val boslukDerece = Math.toDegrees((HalkaOlcu.BOSLUK / HalkaOlcu.EKRAN_R).toDouble()).toFloat()

    val yaylar: List<CizimYayi> = if (gun.ekranIzni) HalkaHesap.cizimAcilari(HalkaHesap.sadelestir(gun.ekran), L, boslukDerece) else emptyList()
    val uykular: List<Pair<Float, Float>> = gun.uykular.mapNotNull { HalkaHesap.kirpikAci(it.basDk, it.bitDk, L) }
    val sarjlar: List<Pair<Float, Float>> = gun.sarj.mapNotNull { HalkaHesap.kirpikAci(it.basDk, it.bitDk, L) }
    val medya: List<Pair<Float, Float>> = gun.medya.mapNotNull { HalkaHesap.kirpikAci(it.basDk, it.bitDk, L) }
    val medyaBosluklari: List<Pair<Float, Float>> = gun.medyaBosluklari.mapNotNull { HalkaHesap.kirpikAci(it.basDk, it.bitDk, L) }
    val planlar: List<Float> = gun.isler.mapNotNull { i -> i.planDk?.takeIf { it in 0.0..L.toDouble() }?.let { HalkaHesap.aci(it, L) } }
    val sapmalar: List<Pair<Float, Float>> = gun.isler.mapNotNull { i ->
        val p = i.planDk ?: return@mapNotNull null
        val b = i.bitisDk ?: return@mapNotNull null
        if (abs(b - p) < HalkaHesap.SAPMA_ESIGI_DK) null else HalkaHesap.kirpikAci(minOf(p, b), maxOf(p, b), L)
    }
    val noktalar: List<Float> = gun.isler.mapNotNull { i -> i.bitisDk?.takeIf { it in 0.0..L.toDouble() }?.let { HalkaHesap.aci(it, L) } }.sorted()
    val adimlar: List<Pair<Float, Float>> = run {
        val oranlar = HalkaHesap.adimOranlari(gun.adimlar)
        gun.adimlar.mapIndexedNotNull { i, a ->
            if (a.adim <= 0) null else HalkaHesap.aci((a.basDk + a.bitDk) / 2.0, L) to oranlar[i]
        }
    }
    /** Bilgisayar izi (§7.1): bilinen aralıkların oluğu ve öndeki uygulamaların yayları; bilinmeyen yer çizilmez. */
    val pcVar: Boolean = gun.pc != null
    val pcBilinen: List<Pair<Float, Float>> = gun.pc?.bilinen.orEmpty().mapNotNull { HalkaHesap.kirpikAci(it.basDk, it.bitDk, L) }
    val pcYaylar: List<CizimYayi> = gun.pc?.let {
        val bosluk = Math.toDegrees((HalkaOlcu.BOSLUK / HalkaOlcu.PC_R).toDouble()).toFloat()
        HalkaHesap.cizimAcilari(HalkaHesap.sadelestir(it.dilimler), L, bosluk)
    }.orEmpty()
    val gravurR: Float = HalkaOlcu.gravur(pcVar)
    val etiketler: List<Pair<String, Float>> = HalkaMetni.etiketDakikalari(gun).map { (ad, dk) -> ad to HalkaHesap.aci(dk.toDouble(), L) }

    /** Bugünde şimdinin açısı (izler buraya kadar); geçmiş günde 360. */
    val sinirAci: Float = gun.simdiDk?.let { HalkaHesap.aci(it, L) } ?: 360f

    fun aci(dk: Float): Float = HalkaHesap.aci(dk.toDouble(), L)

    /** Açının altındaki ekran yayı (sürüklerken vurgulanır). */
    fun yayIndeksi(aci: Float): Int = yaylar.indexOfFirst { aci >= it.bas && aci < it.bit }
}

/** Çizimin değişken girdileri (her karede). */
internal class HalkaCizimHali(
    val tutamakAci: Float,
    val tutamakGorunur: Float,
    val supurme: Float,
    val ekranSupurme: Float,
    val vurguPaket: String?,
    val aktifYay: Int,
    val etiketler: List<TextLayoutResult>?,
)

/** "Diğer" grubunun taraması: 45° ince kâğıt çizgileri (renk körlüğünde "Oku ve üret"ten ayrılsın diye). */
internal fun digerFircasi(renk: HalkaRenkleri, aralikPx: Float): Brush = Brush.linearGradient(
    0f to renk.diger, 0.62f to renk.diger, 0.62f to renk.kagit.copy(alpha = 0.85f), 1f to renk.kagit.copy(alpha = 0.85f),
    start = Offset.Zero, end = Offset(aralikPx, aralikPx), tileMode = TileMode.Repeated,
)

/**
 * Halkayı çizer (KULIS.md §5.4 geometri). [b] bir başvuru dp'sinin pikseli (tuval 348 başvuru dp'dir; küçük tuvalde
 * oranla küçülür). İzler [HalkaCizimHali.supurme] oranında 00:00'dan sınıra kadar açılır (§8.2).
 */
internal fun DrawScope.halkaCiz(s: HalkaSahnesi, h: HalkaCizimHali, renk: HalkaRenkleri, b: Float) {
    val c = Offset(size.width / 2f, size.height / 2f)
    val sinir = s.sinirAci
    val acikAci = h.supurme * sinir
    val ekranAcik = h.ekranSupurme * sinir

    fun nokta(aci: Float, r: Float): Offset {
        val rad = Math.toRadians(aci.toDouble())
        return Offset(c.x + r * sin(rad).toFloat(), c.y - r * cos(rad).toFloat())
    }

    fun yay(bas: Float, bit: Float, r: Float, k: Float, firca: Brush) {
        if (bit <= bas) return
        drawArc(
            brush = firca, startAngle = bas - 90f, sweepAngle = bit - bas, useCenter = false,
            topLeft = Offset(c.x - r, c.y - r), size = Size(2 * r, 2 * r), style = Stroke(width = k, cap = StrokeCap.Butt),
        )
    }

    fun yay(bas: Float, bit: Float, r: Float, k: Float, renk: Color) = yay(bas, bit, r, k, SolidColor(renk))

    fun kirp(bas: Float, bit: Float, ust: Float): Pair<Float, Float>? = if (bas >= ust) null else bas to minOf(bit, ust)

    // Uyku ve şarj izi.
    val uykuR = HalkaOlcu.UYKU_R * b
    s.uykular.forEach { (bas, bit) -> kirp(bas, bit, acikAci)?.let { yay(it.first, it.second, uykuR, HalkaOlcu.UYKU_K * b, renk.uyku) } }
    s.sarjlar.forEach { (bas, bit) -> kirp(bas, bit, acikAci)?.let { yay(it.first, it.second, uykuR, HalkaOlcu.SARJ_K * b, renk.kursun) } }

    // Dinleme çizgisi: çalan medya (ekran kapalıyken de); yarı saydam mürekkep, kesik kesik (hemen içindeki şarj
    // çizgisi de ince ve gridir: ikisi yalnız yarıçapla ayrılmasın).
    if (s.medya.isNotEmpty()) {
        val medyaRenk = renk.murekkep.copy(alpha = 0.5f)
        val r = HalkaOlcu.MEDYA_R * b
        val kalem = Stroke(
            width = HalkaOlcu.MEDYA_K * b,
            cap = StrokeCap.Butt,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(HalkaOlcu.MEDYA_CIZGI * b, HalkaOlcu.MEDYA_ARA * b)),
        )
        s.medya.forEach { (bas, bit) ->
            val (a0, a1) = kirp(bas, bit, acikAci) ?: return@forEach
            if (a1 > a0) drawArc(medyaRenk, a0 - 90f, a1 - a0, useCenter = false, topLeft = Offset(c.x - r, c.y - r), size = Size(2 * r, 2 * r), style = kalem)
        }
    }

    // Çalan medyanın bilinmediği aralıklar (dinleyici bağlı değildi): aynı yarıçapta seyrek kurşun noktalar. Hiçbir
    // şey çizilmeyen yer "gözlendi, bir şey çalmadı"dır; noktalı yer "bilinmiyor".
    if (s.medyaBosluklari.isNotEmpty()) {
        val r = HalkaOlcu.MEDYA_R * b
        val kalem = Stroke(
            width = HalkaOlcu.MEDYA_K * b,
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.01f, HalkaOlcu.MEDYA_NOKTA_ADIM * b)),
        )
        s.medyaBosluklari.forEach { (bas, bit) ->
            val (a0, a1) = kirp(bas, bit, acikAci) ?: return@forEach
            if (a1 > a0) drawArc(renk.kursun.copy(alpha = 0.7f), a0 - 90f, a1 - a0, useCenter = false, topLeft = Offset(c.x - r, c.y - r), size = Size(2 * r, 2 * r), style = kalem)
        }
    }

    // Bilgisayar izi: yalnız bilinen aralıkta oluk, üstüne dilimler. Bilinmeyen aralık kâğıt kalır ("kapalı" değil).
    if (s.pcVar) {
        val pcR = HalkaOlcu.PC_R * b
        val pcK = HalkaOlcu.PC_K * b
        s.pcBilinen.forEach { (bas, bit) -> kirp(bas, bit, acikAci)?.let { yay(it.first, it.second, pcR, pcK, renk.oluk) } }
        val pcDiger = digerFircasi(renk, 3f * b)
        s.pcYaylar.forEach { y ->
            val (bas, bit) = kirp(y.bas, y.bit, acikAci) ?: return@forEach
            val soluk = h.vurguPaket != null && h.vurguPaket !in y.paketler
            if (y.grup == HalkaGrubu.DIGER) {
                if (soluk) yay(bas, bit, pcR, pcK, renk.diger.copy(alpha = 0.22f)) else yay(bas, bit, pcR, pcK, pcDiger)
            } else {
                val r = renk.grup(y.grup)
                yay(bas, bit, pcR, pcK, if (soluk) r.copy(alpha = 0.22f) else r)
            }
        }
    }

    // Ekran izi: oluk, sonra dilimler.
    val ekranR = HalkaOlcu.EKRAN_R * b
    val ekranK = HalkaOlcu.EKRAN_K * b
    drawCircle(renk.oluk, radius = ekranR, center = c, style = Stroke(ekranK))
    val diger = digerFircasi(renk, 3f * b)
    s.yaylar.forEachIndexed { i, y ->
        val (bas, bit) = kirp(y.bas, y.bit, ekranAcik) ?: return@forEachIndexed
        val soluk = h.vurguPaket != null && h.vurguPaket !in y.paketler
        val k = if (i == h.aktifYay) ekranK + 2 * HalkaOlcu.VURGU_K * b else ekranK
        if (y.grup == HalkaGrubu.DIGER) {
            if (soluk) yay(bas, bit, ekranR, k, renk.diger.copy(alpha = 0.22f)) else yay(bas, bit, ekranR, k, diger)
        } else {
            val r = renk.grup(y.grup)
            yay(bas, bit, ekranR, k, if (soluk) r.copy(alpha = 0.22f) else r)
        }
    }

    // İş izi: sapma, plan çentikleri, biten iş noktaları.
    val isR = HalkaOlcu.IS_R * b
    s.sapmalar.forEach { (bas, bit) -> kirp(bas, bit, acikAci)?.let { yay(it.first, it.second, isR, HalkaOlcu.SAPMA_K * b, renk.kirmiziKalem) } }
    s.planlar.forEach { a ->
        if (h.supurme < 1f && a > acikAci) return@forEach
        drawLine(renk.maviKalem, nokta(a, HalkaOlcu.PLAN_IC * b), nokta(a, HalkaOlcu.PLAN_DIS * b), HalkaOlcu.PLAN_K * b)
    }
    val noktaR = HalkaOlcu.IS_NOKTA / 2f * b
    s.noktalar.forEach { a ->
        val olcek = ((acikAci - a) / 6f).coerceIn(0f, 1f)
        if (olcek <= 0f) return@forEach
        val p = nokta(a, isR)
        drawCircle(renk.kagit, radius = (noktaR + HalkaOlcu.IS_HALE * b) * olcek, center = p)
        drawCircle(renk.murekkep, radius = noktaR * olcek, center = p)
    }

    // Adım çubukları.
    val adimRenk = renk.murekkep.copy(alpha = 0.7f)
    s.adimlar.forEach { (a, oran) ->
        val buyume = ((acikAci - a) / 15f).coerceIn(0f, 1f)
        if (buyume <= 0f) return@forEach
        val boy = (oran * HalkaOlcu.ADIM_BOY * buyume).coerceAtLeast(0.01f) * b
        drawLine(
            adimRenk, nokta(a, HalkaOlcu.ADIM_IC * b), nokta(a, HalkaOlcu.ADIM_IC * b + boy),
            strokeWidth = HalkaOlcu.ADIM_K * b, cap = StrokeCap.Round,
        )
    }

    // Saat etiketleri: merkezleri 168 dp'de; tuvalden taşmasınlar diye yarıçap gerektiği kadar içeri çekilir.
    h.etiketler?.let { olculer ->
        val R = size.width / 2f
        s.etiketler.forEachIndexed { i, (_, a) ->
            val m = olculer.getOrNull(i) ?: return@forEachIndexed
            val yariEn = m.size.width / 2f
            val yariBoy = m.size.height / 2f
            val rad = Math.toRadians(a.toDouble())
            val sx = abs(sin(rad)).toFloat()
            val cy = abs(cos(rad)).toFloat()
            var r = HalkaOlcu.ETIKET_R * b
            if (sx > 0.01f) r = minOf(r, (R - yariEn) / sx)
            if (cy > 0.01f) r = minOf(r, (R - yariBoy) / cy)
            val p = nokta(a, r)
            drawText(m, color = renk.kursun, topLeft = Offset(p.x - yariEn, p.y - yariBoy))
        }
    }

    // Gravürün kâğıt kart çerçevesi.
    drawCircle(renk.kartZemini, radius = (s.gravurR - HalkaOlcu.CERCEVE / 2f) * b, center = c, style = Stroke(HalkaOlcu.CERCEVE * b))

    // Şimdi ucu / tutamak.
    val g = h.tutamakGorunur.coerceIn(0f, 1f)
    if (g > 0f) {
        val olcek = 0.6f + 0.4f * g
        val ic = nokta(h.tutamakAci, HalkaOlcu.SIMDI_IC * b)
        val dis = nokta(h.tutamakAci, HalkaOlcu.SIMDI_DIS * b)
        val m = renk.murekkep.copy(alpha = g)
        drawLine(renk.kagit.copy(alpha = g), ic, dis, (HalkaOlcu.SIMDI_K + 2f) * b * olcek, cap = StrokeCap.Round)
        drawLine(m, ic, dis, HalkaOlcu.SIMDI_K * b * olcek, cap = StrokeCap.Round)
        val tr = HalkaOlcu.TUTAMAK / 2f * b * olcek
        drawCircle(renk.kagit.copy(alpha = g), radius = tr + 2f * b, center = dis)
        drawCircle(m, radius = tr, center = dis)
    }
}
