package dev.eren.ajanda.ekran.sahne.kulis

import androidx.compose.runtime.Immutable
import dev.eren.ajanda.gozlem.GunGorunumu
import dev.eren.ajanda.gozlem.TurkceMetin
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Günün hikâyesi, değerleri ayrılmış (KULIS.md §5.3): saat, aralık, süre, sayı ve iş adı ayrı parçadır; saati
 * bilinen değer dokunulabilir ve halkayı o dakikaya döndürür (§7.1, §8.4).
 */
@Immutable
data class Hikaye(val paragraflar: List<List<HikayeParcasi>>) {
    /** Düz metin (TalkBack ve testler). */
    val metin: String get() = paragraflar.joinToString("\n\n") { p -> p.joinToString("") { it.metin } }

    val degerler: List<HikayeParcasi.Deger> get() = paragraflar.flatten().filterIsInstance<HikayeParcasi.Deger>()

    companion object {
        val Bos = Hikaye(emptyList())
    }
}

sealed interface HikayeParcasi {
    val metin: String

    data class Duz(override val metin: String) : HikayeParcasi

    /**
     * Vurgulu değer (`hikayeVurgu`; dokunulabilirse altı çizili).
     * @property dakika halkada gidilecek an (gece yarısından dakika, duvar saati); `null`: dokunulmaz (süre, sayı).
     * @property plan planla ilgili (planlı iş): alt çizgi mavi kalem; değilse kurşun.
     */
    data class Deger(override val metin: String, val dakika: Int?, val plan: Boolean) : HikayeParcasi
}

/**
 * Motorun anlatısındaki ([dev.eren.ajanda.gozlem.GunAnlatisi]) düz cümlelerden değerleri ayıklar. Motor metni
 * yeniden yazılmaz; yalnız işaretlenir. Saf ve belirlenimci.
 */
object HikayeCozucu {
    private val DESEN = Regex(
        listOf(
            // “İş adı” (motor iş adlarını Türkçe tırnakla yazar)
            "“(?<is>[^”]+)”",
            // 08:30–10:15
            "(?<!\\d)(?<aralik>(?<a>[01]\\d|2[0-3]):(?<b>[0-5]\\d)–(?:[01]\\d|2[0-3]):[0-5]\\d)(?!\\d)",
            // 09:12
            "(?<!\\d)(?<saat>(?<s>[01]\\d|2[0-3]):(?<d>[0-5]\\d))(?![\\d:])",
            // 2 saat 15 dakika, 1 saat, 45 dakika
            "(?<!\\d)(?<sure>\\d+ saat(?: \\d+ dakika)?|\\d+ dakika)",
            // 8.432 adım, 3 kez, 5 iş (sözcüğün ekleriyle: adımla, işin)
            "(?<!\\d)(?<sayi>(?:\\d{1,3}(?:\\.\\d{3})+|\\d+) (?:adım|kez|iş)\\p{L}*)",
        ).joinToString("|"),
    )

    fun coz(paragraflar: List<String>, gorunum: GunGorunumu?): Hikaye {
        // Sabah paragrafı önceki gecenin uykusunu anlatır ("Gece 23:01'de telefonu bıraktın"): o saat dünkü güne
        // aittir; bu günün halkasında yeri yok. Gece yarısını aşan aralık ("22:21–06:27") halkada gün başından görünür.
        val oncekiGece = gorunum?.halka?.let { h ->
            h.uykular.map { h.yerel(it.basMs) }.filter { it.toLocalDate().isBefore(h.tarih) }
                .map { TurkceMetin.saat(it.toLocalTime()) }.toSet()
        }.orEmpty()
        return Hikaye(
            paragraflar.filter { it.isNotBlank() }.mapIndexed { i, p -> paragraf(p, gorunum, if (i == 0) oncekiGece else emptySet()) },
        )
    }

    /** [oncekiGece]: bu metinde geçince dünkü güne ait sayılan saatler ("HH:MM"). */
    fun paragraf(metin: String, gorunum: GunGorunumu?, oncekiGece: Set<String> = emptySet()): List<HikayeParcasi> {
        // "Telefonu gece yarısını geçe, 00:40'ta bıraktın": o saat ertesi güne aittir, bu günün halkasında yeri yok.
        val ertesiGunSaati = "gece yarısını geçe" in metin
        val parcalar = ArrayList<HikayeParcasi>()
        var i = 0
        fun duz(son: Int) {
            if (son > i) parcalar += HikayeParcasi.Duz(metin.substring(i, son))
        }
        for (m in DESEN.findAll(metin)) {
            val g = m.groups
            when {
                g["is"] != null -> {
                    val ad = g["is"]!!
                    duz(ad.range.first)
                    val (dk, plan) = isAni(ad.value, gorunum)
                    parcalar += HikayeParcasi.Deger(ad.value, dk, plan)
                    i = ad.range.last + 1
                }
                g["aralik"] != null -> {
                    duz(m.range.first)
                    val bas = g["a"]!!.value.toInt() * 60 + g["b"]!!.value.toInt()
                    val bit = m.value.substringAfter('–').let { it.take(2).toInt() * 60 + it.takeLast(2).toInt() }
                    // Gece yarısını aşan ya da dünkü gece başlayan aralık: halkada gün başında (00:00) görünür.
                    val dk = if (bit < bas || m.value.substringBefore('–') in oncekiGece) 0 else bas
                    parcalar += HikayeParcasi.Deger(m.value, dk, plan = false)
                    i = m.range.last + 1
                }
                g["saat"] != null -> {
                    duz(m.range.first)
                    val s = g["s"]!!.value.toInt()
                    val dk = if ((ertesiGunSaati && s < 12) || m.value in oncekiGece) null else s * 60 + g["d"]!!.value.toInt()
                    parcalar += HikayeParcasi.Deger(m.value, dk, plan = false)
                    i = m.range.last + 1
                }
                else -> {
                    duz(m.range.first)
                    parcalar += HikayeParcasi.Deger(m.value, dakika = null, plan = false)
                    i = m.range.last + 1
                }
            }
        }
        duz(metin.length)
        return parcalar
    }

    /** İşin halkadaki anı (bittiği an; bitmediyse planı) ve planlı olup olmadığı. */
    private fun isAni(baslik: String, gorunum: GunGorunumu?): Pair<Int?, Boolean> {
        gorunum ?: return null to false
        val h = gorunum.halka
        val biten = h.bitenIsler.firstOrNull { it.baslik == baslik }
        val planSatiri = gorunum.plan?.satirlar?.firstOrNull { it.baslik == baslik }
        val plan = (biten?.saatli == true && biten.planMs != null) || planSatiri?.planSaati != null
        val dk = biten?.anMs?.let { gunDakikasi(it, h.dilim, h.tarih) }
            ?: planSatiri?.planSaati?.let { it.hour * 60 + it.minute }
        return dk to plan
    }

    /** Anın [tarih] gününde gece yarısından dakikası (duvar saati); gün dışıysa `null`. */
    internal fun gunDakikasi(ms: Long, dilim: ZoneId, tarih: LocalDate): Int? {
        val z = Instant.ofEpochMilli(ms).atZone(dilim)
        return if (z.toLocalDate() == tarih) z.hour * 60 + z.minute else null
    }
}
