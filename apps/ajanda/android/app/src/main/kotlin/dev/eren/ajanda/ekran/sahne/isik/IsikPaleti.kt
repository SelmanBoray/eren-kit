package dev.eren.ajanda.ekran.sahne.isik

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.tema.LevhaTakimi
import dev.eren.ajanda.ekran.sahne.tema.SahneRenkleri

/** Bir levhanın ışıktan düşen gölgesi (ya da koyu temada zemine vuran renkli yansıması). */
@Immutable
data class IsikGolgesi(val dx: Dp, val dy: Dp, val yaricap: Dp, val yayilma: Dp, val renk: Color, val alfa: Float)

/**
 * Işığın renkleri. Gök, uygulamanın kendi levha renklerinden boyanır: gece `gece`, şafak `pembe`, gündüz `gok`,
 * altın saat `hardal`, gün batımı `domates`e kayar. Böylece gün, kayıtların renk ailesinden biri gibi görünür.
 *
 * Renkler yüksekliğe göre anahtar kareler arasında Oklab'da karışır (Compose `lerp`); sabah ve akşamın
 * kareleri ayrıdır (sabah serin pembe, akşam sıcak turuncu). Zemine düşen yıkama ve parıltının saydamlığı
 * kontrastla sınırlanır: zeminin en boyalı yerinde bile ikincil yazı ≥ 4.6:1, ana yazı ≥ 7.5:1 kalır.
 */
internal object IsikPaleti {
    private class Kare(val h: Double, val renk: Color)
    private class Deger(val h: Double, val v: Float)

    private val GECE = Color(0xFF1E2A3A)
    private val GOK = Color(0xFFBFE3EC)

    private val SABAH_GOGU = listOf(
        Kare(-12.0, GECE),
        Kare(-6.0, Color(0xFF3B3F7E)),
        Kare(-2.5, Color(0xFFF4A9BC)),
        Kare(1.5, Color(0xFFFFB27A)),
        Kare(8.0, Color(0xFFFFDDA0)),
        Kare(20.0, GOK),
        Kare(45.0, Color(0xFF8FCDE3)),
    )
    private val AKSAM_GOGU = listOf(
        Kare(-12.0, GECE),
        Kare(-6.0, Color(0xFF55468C)),
        Kare(-2.5, Color(0xFFD9573F)),
        Kare(1.5, Color(0xFFF2913A)),
        Kare(7.0, Color(0xFFF2B632)),
        Kare(14.0, Color(0xFFF5DDA0)),
        Kare(22.0, GOK),
        Kare(45.0, Color(0xFF8FCDE3)),
    )

    /** "Şimdi"nin güneşi: gündüz uygulamanın vurgu sarısı, alçaldıkça turuncu, ufukta mercan. */
    private val GUNES = listOf(
        Kare(-6.0, Color(0xFFFF7E6B)),
        Kare(0.0, Color(0xFFFF8F4A)),
        Kare(6.0, Color(0xFFFFAA33)),
        Kare(15.0, Color(0xFFFFC83D)),
    )
    val AY = Color(0xFFF1F4FA)
    val AY_ZEMINI = GECE

    /** Gök rengi (opak): şeridin örnekleri ve zemin yıkamasının tonu. */
    fun gok(h: Double, sabah: Boolean): Color = kareler(if (sabah) SABAH_GOGU else AKSAM_GOGU, h)

    fun gunes(h: Double): Color = kareler(GUNES, h)

    /** Zemindeki parıltının rengi: güneşin ya da ayın ışığı. */
    fun parilti(isik: Isik): Color = when (isik.kurs) {
        Isik.Kurs.AY -> Color(0xFFC9D6E8)
        Isik.Kurs.YARIM -> if (isik.sabah) Color(0xFFF4A9BC) else Color(0xFFFF8F6B)
        Isik.Kurs.GUNES -> lerp(Color(0xFFFFA24A), Color(0xFFFFE7A6), ((isik.yukseklik - 2.0) / 18.0).toFloat().coerceIn(0f, 1f))
    }

    // İstenen saydamlıklar; kontrast bekçisi gerekirse kısar.
    private val YIKAMA_ACIK = listOf(Deger(-12.0, 0.14f), Deger(-6.0, 0.16f), Deger(0.0, 0.22f), Deger(8.0, 0.20f), Deger(20.0, 0.12f))
    private val YIKAMA_KOYU = listOf(Deger(-12.0, 0.42f), Deger(-6.0, 0.30f), Deger(0.0, 0.20f), Deger(8.0, 0.15f), Deger(20.0, 0.08f))
    private val PARILTI_ACIK = listOf(Deger(-12.0, 0.10f), Deger(-6.0, 0.14f), Deger(0.0, 0.26f), Deger(8.0, 0.24f), Deger(20.0, 0.14f))
    private val PARILTI_KOYU = listOf(Deger(-12.0, 0.10f), Deger(-6.0, 0.10f), Deger(0.0, 0.16f), Deger(8.0, 0.14f), Deger(20.0, 0.06f))

    /**
     * Zeminin tepesine düşen gök yıkaması (saydamlığı içinde). Açık temada gecenin koyu lacivert göğü
     * kontrast için o kadar seyreltilmek zorunda kalır ki griye döner; orada ton daha parlak bir çivit
     * mavisine kayar (aynı kontrastta daha çok renk taşır).
     */
    fun yikama(isik: Isik, renkler: SahneRenkleri): Color {
        if (isik.notr) return Color.Transparent
        val gece = ((-isik.yukseklik) / 10.0).toFloat().coerceIn(0f, 1f)
        val ton = gok(isik.yukseklik, isik.sabah).let { if (renkler.koyu) it else lerp(it, CIVIT, gece) }
        val istenen = degerler(if (renkler.koyu) YIKAMA_KOYU else YIKAMA_ACIK, isik.yukseklik)
        return ton.copy(alpha = kontrastlaSinirla(ton, istenen, renkler.zemin, renkler))
    }

    /** Işık kaynağı tarafındaki parıltı; yıkamanın üstüne biner, sınırı da ikisinin toplamına göre. */
    fun parilti(isik: Isik, renkler: SahneRenkleri): Color {
        if (isik.notr) return Color.Transparent
        val ton = parilti(isik)
        val taban = yikama(isik, renkler).compositeOver(renkler.zemin)
        val istenen = degerler(if (renkler.koyu) PARILTI_KOYU else PARILTI_ACIK, isik.yukseklik)
        return ton.copy(alpha = kontrastlaSinirla(ton, istenen, taban, renkler))
    }

    /** Gece gökte yıldız: yalnız koyu temada (açık zeminde toz gibi duruyor). Gündüz hiç. */
    fun yildiz(isik: Isik, renkler: SahneRenkleri): Color {
        if (isik.notr || isik.kurs != Isik.Kurs.AY || !renkler.koyu) return Color.Transparent
        val koyuluk = ((Isik.ALACA_SINIRI - isik.yukseklik) / 6.0).toFloat().coerceIn(0f, 1f)
        return AY.copy(alpha = 0.55f * koyuluk)
    }

    private val CIVIT = Color(0xFF5468D4)

    /**
     * Levhanın gölgesi. Güneşin karşısına düşer: sabah sağa, akşam sola; güneş alçaldıkça uzar ve yumuşar.
     * Renk levhanın kendi koyu ayrıntısıdır (kobalt levhanın gölgesi lacivert); altın saatte mora çalar.
     * Açık temada gece gölge yoktur (levhalar bugünkü gibi düz). Koyu temada gölge görünmez; onun yerine levha
     * zemine kendi renginde hafif bir ışık yansıtır, gece de (oda lambası).
     */
    fun golge(isik: Isik, takim: LevhaTakimi, koyu: Boolean): IsikGolgesi? {
        if (isik.notr) return null
        val h = isik.yukseklik
        // 0: güneş tepede, 1: ufukta.
        val alcak = (1.0 - (h / 40.0)).toFloat().coerceIn(0f, 1f)
        // Gün ışığının gücü: −6°'de 0, ufukta 1.
        val gun = ((h - Isik.ALACA_SINIRI) / (0.0 - Isik.ALACA_SINIRI)).toFloat().coerceIn(0f, 1f)
        val boy = 3f + 9f * alcak
        val dx = (-isik.yon * boy * 0.55f).coerceIn(-6f, 6f)
        val dy = 3f + boy * 0.5f
        return if (!koyu) {
            if (gun <= 0f) return null
            val altin = (1f - ((h - 2.0) / (Isik.ALTIN_SINIRI + 6.0 - 2.0)).toFloat()).coerceIn(0f, 1f)
            val renk = lerp(takim.koyuAyrinti, Color(0xFF3A2466), 0.35f * altin)
            IsikGolgesi(dx.dp, dy.dp, (10f + 8f * alcak).dp, (-2).dp, renk, (0.20f + 0.10f * altin) * gun)
        } else {
            val alfa = if (gun > 0f) 0.16f + 0.10f * gun * alcak else 0.14f
            val yatay = if (gun > 0f) dx else 0f
            IsikGolgesi(yatay.dp, (dy + 2f).dp, 20.dp, (-4).dp, takim.zemin, alfa)
        }
    }

    // ---------------------------------------------------------------------------------------------

    /**
     * Kontrast bekçisi: [ton]'u [taban]'ın üstüne en çok [istenen] saydamlıkla koyar; ikincil yazı (soluk) ve ana
     * yazı (mürekkep) o zeminde eşiklerin altına düşecekse saydamlığı kısar (ikiye bölmeyle).
     */
    fun kontrastlaSinirla(ton: Color, istenen: Float, taban: Color, renkler: SahneRenkleri): Float {
        fun uygun(a: Float): Boolean {
            val z = ton.copy(alpha = a).compositeOver(taban)
            return kontrast(renkler.soluk, z) >= SOLUK_ESIGI && kontrast(renkler.murekkep, z) >= MUREKKEP_ESIGI
        }
        if (uygun(istenen)) return istenen
        var alt = 0f
        var ust = istenen
        repeat(16) {
            val orta = (alt + ust) / 2f
            if (uygun(orta)) alt = orta else ust = orta
        }
        return alt
    }

    fun kontrast(a: Color, b: Color): Double {
        val la = a.luminance() + 0.05
        val lb = b.luminance() + 0.05
        return maxOf(la, lb) / minOf(la, lb)
    }

    const val SOLUK_ESIGI = 4.6
    const val MUREKKEP_ESIGI = 7.5

    private fun kareler(k: List<Kare>, h: Double): Color {
        if (h <= k.first().h) return k.first().renk
        if (h >= k.last().h) return k.last().renk
        val i = k.indexOfLast { it.h <= h }
        val a = k[i]
        val b = k[i + 1]
        return lerp(a.renk, b.renk, ((h - a.h) / (b.h - a.h)).toFloat())
    }

    private fun degerler(k: List<Deger>, h: Double): Float {
        if (h <= k.first().h) return k.first().v
        if (h >= k.last().h) return k.last().v
        val i = k.indexOfLast { it.h <= h }
        val a = k[i]
        val b = k[i + 1]
        return a.v + (b.v - a.v) * ((h - a.h) / (b.h - a.h)).toFloat()
    }
}
