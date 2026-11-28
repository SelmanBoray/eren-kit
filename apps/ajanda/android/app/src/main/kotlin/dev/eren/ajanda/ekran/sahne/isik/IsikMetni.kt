package dev.eren.ajanda.ekran.sahne.isik

import java.time.LocalTime
import java.util.Locale

/**
 * Işığın sözleri. Saat sesli okunduğu gibi çekimlenir: "07:02'de" (iki), "18:40'ta" (kırk), "19:00'da"
 * (on dokuz), "05:45'te" (beş). Ek, okunan son sözcüğün son ünlüsüne ve son sesine göre seçilir.
 */
internal object IsikMetni {
    fun saat(t: LocalTime): String = String.format(Locale.ROOT, "%02d:%02d", t.hour, t.minute)

    /** "SS:DD" ve bulunma eki: "16:52'de", "18:40'ta". */
    fun saatte(t: LocalTime): String = saat(t) + "'" + bulunmaEki(t)

    /** Saatin okunuşundaki son sözcüğe göre "de/da/te/ta". */
    fun bulunmaEki(t: LocalTime): String {
        val son = when {
            t.minute == 0 -> if (t.hour == 0) "sıfır" else sayininSonu(t.hour)
            else -> sayininSonu(t.minute)
        }
        return SONEK.getValue(son)
    }

    /** Bir–elli dokuz arası sayının okunuşundaki son sözcük. */
    private fun sayininSonu(n: Int): String = if (n % 10 != 0) BIRLER[n % 10] else ONLAR[n / 10]

    private val BIRLER = listOf("", "bir", "iki", "üç", "dört", "beş", "altı", "yedi", "sekiz", "dokuz")
    private val ONLAR = listOf("", "on", "yirmi", "otuz", "kırk", "elli")

    /** Son ünlü kalın (a, ı, o, u) ise "a", ince ise "e"; son ses sert ünsüzse (ç, f, h, k, p, s, ş, t) "t". */
    private val SONEK: Map<String, String> = (BIRLER.drop(1) + ONLAR.drop(1) + "sıfır").associateWith { s ->
        val unlu = s.last { it in "aeıioöuü" }
        val kalin = unlu in "aıou"
        val sert = s.last() in "çfhkpsşt"
        (if (sert) "t" else "d") + (if (kalin) "a" else "e")
    }

    /**
     * Günün anının cümlesi; ekranda ad ([GununAni.ad]) ile birlikte, TalkBack'te tek cümle okunur.
     * [dogus] o anı izleyen ilk gün doğumu (gece yarısından sonra bugünkü, akşam yarınki).
     */
    fun ayrinti(ani: GununAni, dogus: LocalTime?, batis: LocalTime?): String = when (ani) {
        GununAni.GECE -> dogus?.let { "Güneş ${saatte(it)} doğacak." } ?: "Güneş bugün doğmuyor."
        GununAni.SAFAK -> dogus?.let { "Güneş ${saatte(it)} doğuyor." } ?: "Gün ağarıyor."
        GununAni.SABAH, GununAni.OGLEDEN_SONRA -> batis?.let { "Güneş ${saatte(it)} batacak." } ?: "Güneş bugün batmıyor."
        GununAni.OGLE -> "Güneş en tepede."
        GununAni.ALTIN_SAAT -> batis?.let { "Güneş ${saatte(it)} batıyor." } ?: "Işık alçaldı."
        GununAni.ALACAKARANLIK -> batis?.let { "Güneş ${saatte(it)} battı." } ?: "Hava kararıyor."
    }

    fun okunus(ani: GununAni, ayrinti: String): String = "Gün ışığı: ${ani.ad}. $ayrinti"
}
