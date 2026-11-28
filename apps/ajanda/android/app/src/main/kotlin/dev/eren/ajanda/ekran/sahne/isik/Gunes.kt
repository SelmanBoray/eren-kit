package dev.eren.ajanda.ekran.sahne.isik

import androidx.compose.runtime.Immutable
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Gözlem yeri (derece; kuzey ve doğu artı). Uygulama konum izni istemez: varsayılan [TURKIYE_ORTASI], ülkenin
 * içinde gün doğumunu ve batımını yaklaşık yarım saat içinde tutturur. Işık için bu yeter; saat tam değil, his.
 */
@Immutable
data class Konum(val enlem: Double, val boylam: Double) {
    companion object {
        val TURKIYE_ORTASI = Konum(enlem = 39.0, boylam = 35.0)
    }
}

/**
 * Bir takvim gününün güneşi. [dogus] / [batis] `null`: o gün güneş ufkun üstüne çıkmıyor ya da altına inmiyor
 * (kutup günleri; Türkiye'de olmaz ama hesap kırılmasın). [tepe] güneşin en yüksek olduğu an.
 */
@Immutable
data class GunesGunu(
    val tarih: LocalDate,
    val dogus: LocalTime?,
    val batis: LocalTime?,
    val tepe: LocalTime,
    val tepeYuksekligi: Double,
)

/**
 * Güneşin ufka göre yüksekliği. Kısaltılmış gök mekaniği (Astronomical Almanac'ın düşük duyarlıklı formülleri):
 * yükseklikte ~0.01°, gün doğumunda bir dakika mertebesinde doğru. Saf hesap; sistem saatine bakmaz.
 */
object Gunes {
    /** Gün doğumu ve batımının yükseklik eşiği: kırılma ve güneş diskinin yarıçapı (−50′). */
    const val UFUK = -0.833

    /** [an]'da güneşin ufka göre yüksekliği (derece; eksi: ufkun altında). */
    fun yukseklik(an: Instant, konum: Konum): Double {
        val n = an.toEpochMilli() / 86_400_000.0 + 2440587.5 - 2451545.0
        val ortalamaBoylam = derece360(280.460 + 0.9856474 * n)
        val g = Math.toRadians(derece360(357.528 + 0.9856003 * n))
        val ekliptik = Math.toRadians(ortalamaBoylam + 1.915 * sin(g) + 0.020 * sin(2 * g))
        val egiklik = Math.toRadians(23.439 - 0.0000004 * n)
        val sagAcilim = Math.toDegrees(atan2(cos(egiklik) * sin(ekliptik), cos(ekliptik)))
        val dikAcilim = asin(sin(egiklik) * sin(ekliptik))
        val yildizZamani = derece360(280.46061837 + 360.98564736629 * n)
        val saatAcisi = Math.toRadians(derece180(yildizZamani + konum.boylam - sagAcilim))
        val enlem = Math.toRadians(konum.enlem)
        return Math.toDegrees(asin(sin(enlem) * sin(dikAcilim) + cos(enlem) * cos(dikAcilim) * cos(saatAcisi)))
    }

    /**
     * [tarih] gününün güneşi, [dilim] saatiyle. Gün beşer dakikalık adımlarla taranır, ufuk geçişleri doğrusal
     * aradeğerle bulunur (bu adımda hata saniyeler mertebesinde); tepe bir dakikaya inceltilir.
     */
    fun gun(tarih: LocalDate, dilim: ZoneId, konum: Konum): GunesGunu {
        val bas = tarih.atStartOfDay(dilim)
        val toplamDk = Duration.between(bas, tarih.plusDays(1).atStartOfDay(dilim)).toMinutes()
        fun h(dk: Double): Double = yukseklik(bas.toInstant().plusMillis((dk * 60_000).toLong()), konum)

        var dogusDk: Double? = null
        var batisDk: Double? = null
        var tepeDk = 0.0
        var tepeH = h(0.0)
        var oncekiDk = 0.0
        var onceki = tepeH
        while (oncekiDk < toplamDk) {
            val dk = minOf(oncekiDk + ADIM_DK, toplamDk.toDouble())
            val y = h(dk)
            if (onceki < UFUK && y >= UFUK && dogusDk == null) dogusDk = oncekiDk + (dk - oncekiDk) * (UFUK - onceki) / (y - onceki)
            if (onceki >= UFUK && y < UFUK) batisDk = oncekiDk + (dk - oncekiDk) * (onceki - UFUK) / (onceki - y)
            if (y > tepeH) { tepeH = y; tepeDk = dk }
            oncekiDk = dk
            onceki = y
        }
        // Tepe: kaba adımın iki yanında dakika dakika.
        var dk = maxOf(0.0, tepeDk - ADIM_DK)
        while (dk <= minOf(toplamDk.toDouble(), tepeDk + ADIM_DK)) {
            val y = h(dk)
            if (y > tepeH) { tepeH = y; tepeDk = dk }
            dk += 1.0
        }
        fun saat(dakika: Double): LocalTime = bas.plusSeconds((dakika * 60).toLong()).toLocalTime()
        return GunesGunu(
            tarih = tarih,
            dogus = dogusDk?.let(::saat),
            batis = batisDk?.let(::saat),
            tepe = saat(tepeDk),
            tepeYuksekligi = tepeH,
        )
    }

    /** [an] gününün başından bu yana geçen pay (0 gece yarısı, 1 ertesi gece yarısı; 23/25 saatlik günde de). */
    fun gunKesri(an: ZonedDateTime): Float {
        val bas = an.toLocalDate().atStartOfDay(an.zone)
        val toplam = Duration.between(bas, an.toLocalDate().plusDays(1).atStartOfDay(an.zone)).seconds.toDouble()
        return (Duration.between(bas, an).seconds / toplam).toFloat().coerceIn(0f, 1f)
    }

    private const val ADIM_DK = 5.0

    private fun derece360(d: Double): Double = ((d % 360.0) + 360.0) % 360.0
    private fun derece180(d: Double): Double = derece360(d + 180.0) - 180.0
}
