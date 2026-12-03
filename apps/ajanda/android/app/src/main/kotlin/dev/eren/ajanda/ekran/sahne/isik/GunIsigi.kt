package dev.eren.ajanda.ekran.sahne.isik

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlin.math.abs

/** Günün anı: ekranda ve TalkBack'te adıyla geçer. */
enum class GununAni(val ad: String) {
    GECE("Gece"),
    SAFAK("Şafak"),
    SABAH("Sabah"),
    OGLE("Öğle"),
    OGLEDEN_SONRA("Öğleden sonra"),
    ALTIN_SAAT("Altın saat"),
    ALACAKARANLIK("Alacakaranlık"),
}

/**
 * Sahnenin ışığı: bir anın güneşi ve ondan türeyen her şey. Saf veridir, [gunIsigi] kurar; ekranda
 * [IsikSahnesi] (zemindeki gök ve parıltı), [GunSeridi] (günün renk şeridi, "şimdi" bir güneş) ve
 * `Modifier.isikGolgesi` (levhaların güneşin karşısına düşen renkli gölgesi) bunu çizer.
 *
 * [Notr]: ışık kapalı. Bütün çizenler nötrde hiçbir şey çizmez, yer kaplamaz; ekran bugünkü hâlindedir.
 */
@Immutable
class Isik internal constructor(
    /** Işığın anı; `null` yalnız [Notr]'da. */
    val an: ZonedDateTime?,
    val ani: GununAni,
    /** Güneşin ufka göre yüksekliği, derece. */
    val yukseklik: Double,
    /** Güneş tepe noktasından önce mi (sabah tarafı; gece yarısından sonrası da sabah sayılır). */
    val sabah: Boolean,
    /** Güneşin yatay yönü: −1 doğuda (doğuş), 0 tepede, +1 batıda (batış). Ekranda doğu soldadır. */
    val yon: Float,
    val gunes: GunesGunu?,
    /** Gece yarısından bu yana günün geçen payı (0..1): şeritte "şimdi"nin yeri. */
    val gunKesri: Float,
    /** Günün gök renkleri, gece yarısından gece yarısına eşit aralıklı [SERIT_ORNEGI] + 1 örnek. */
    val seritRenkleri: List<Color>,
    /** Ekranda adın yanındaki cümle: "Güneş 16:52'de batıyor." */
    val ayrinti: String,
) {
    val notr: Boolean get() = an == null

    /** TalkBack'in okuduğu tek cümle. */
    val okunus: String get() = if (notr) "" else IsikMetni.okunus(ani, ayrinti)

    /** Şeritteki "şimdi" işaretinin biçimi. */
    val kurs: Kurs
        get() = when {
            yukseklik >= Gunes.UFUK -> Kurs.GUNES
            yukseklik >= ALACA_SINIRI -> Kurs.YARIM
            else -> Kurs.AY
        }

    enum class Kurs { GUNES, YARIM, AY }

    /** Gök ve gölgenin kaynağının yatay yeri (0 sol, 1 sağ): güneş doğuda soldan, batıda sağdan vurur. */
    val kaynakX: Float get() = if (kurs == Kurs.AY) 0.5f else 0.5f + 0.42f * yon

    companion object {
        /** Işık kapalı: hiçbir şey çizilmez. */
        val Notr = Isik(
            an = null, ani = GununAni.OGLE, yukseklik = 90.0, sabah = false, yon = 0f, gunes = null,
            gunKesri = 0.5f, seritRenkleri = emptyList(), ayrinti = "",
        )

        /** Sivil alacakaranlığın sınırı (−6°): bunun altı gece. */
        const val ALACA_SINIRI = -6.0

        /** Güneş bu yükseklikten alçaktaysa ışık altın, gölge uzun. */
        const val ALTIN_SINIRI = 8.0

        /** Öğle: tepe anının iki yanında bu kadar dakika (güneş yeterince yüksekse). */
        const val OGLE_YARI_DK = 75L

        const val SERIT_ORNEGI = 48
    }
}

/**
 * [an]'ın ışığı. Giriş noktasıdır: saati parametre olarak alır, sistem saatine bakmaz; aynı girdi hep aynı ışığı
 * verir. [konum] gün doğumunu ve batımını belirler (mevsimle değişir: Aralık'ta altın saat 16'da, Haziran'da 20'de).
 */
fun gunIsigi(an: ZonedDateTime, konum: Konum = Konum.TURKIYE_ORTASI): Isik {
    val gun = Gunes.gun(an.toLocalDate(), an.zone, konum)
    val h = Gunes.yukseklik(an.toInstant(), konum)
    val t = an.toLocalTime()
    val sabah = t < gun.tepe
    val tepeyeDk = abs(java.time.Duration.between(t, gun.tepe).toMinutes())
    val ani = when {
        h < Isik.ALACA_SINIRI -> GununAni.GECE
        h < Gunes.UFUK -> if (sabah) GununAni.SAFAK else GununAni.ALACAKARANLIK
        tepeyeDk <= Isik.OGLE_YARI_DK && h >= Isik.ALTIN_SINIRI -> GununAni.OGLE
        sabah -> GununAni.SABAH
        h < Isik.ALTIN_SINIRI -> GununAni.ALTIN_SAAT
        else -> GununAni.OGLEDEN_SONRA
    }
    // Gecenin akşam yarısında sıradaki doğuş yarındır.
    val dogus = if (ani == GununAni.GECE && !sabah) {
        Gunes.gun(an.toLocalDate().plusDays(1), an.zone, konum).dogus
    } else {
        gun.dogus
    }
    val bas = an.toLocalDate().atStartOfDay(an.zone)
    val gunSn = java.time.Duration.between(bas, an.toLocalDate().plusDays(1).atStartOfDay(an.zone)).seconds
    val serit = (0..Isik.SERIT_ORNEGI).map { i ->
        val z = bas.plusSeconds(gunSn * i / Isik.SERIT_ORNEGI)
        IsikPaleti.gok(Gunes.yukseklik(z.toInstant(), konum), z.toLocalTime() < gun.tepe)
    }
    return Isik(
        an = an,
        ani = ani,
        yukseklik = h,
        sabah = sabah,
        yon = yon(t, gun),
        gunes = gun,
        gunKesri = Gunes.gunKesri(an),
        seritRenkleri = serit,
        ayrinti = IsikMetni.ayrinti(ani, dogus, gun.batis),
    )
}

/** Güneşin yatay yönü: doğuştan tepeye −1 → 0, tepeden batışa 0 → +1; gece kenarda kalır. */
private fun yon(t: LocalTime, gun: GunesGunu): Float {
    val dogus = gun.dogus ?: return 0f
    val batis = gun.batis ?: return 0f
    fun dk(x: LocalTime) = x.toSecondOfDay() / 60f
    val tepe = dk(gun.tepe)
    val simdi = dk(t)
    return if (simdi < tepe) {
        -((tepe - simdi) / (tepe - dk(dogus)).coerceAtLeast(1f)).coerceIn(0f, 1f)
    } else {
        ((simdi - tepe) / (dk(batis) - tepe).coerceAtLeast(1f)).coerceIn(0f, 1f)
    }
}
