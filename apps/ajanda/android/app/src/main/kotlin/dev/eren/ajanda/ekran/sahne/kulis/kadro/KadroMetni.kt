package dev.eren.ajanda.ekran.sahne.kulis.kadro

import dev.eren.ajanda.ekran.sahne.kulis.KulisMetin
import dev.eren.ajanda.gozlem.TurkceMetin
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

/**
 * Kadronun metinleri (KULIS.md §5.7, §10.1, §10.7, §12). Ses suflörün: yargısız; gün sürüyorsa "şimdilik".
 * Satırdaki süre kesin biçimdedir ("1 sa 05 dk"); TalkBack açık söyler ("1 saat 5 dakika"). Saf; birim testli.
 */
object KadroMetni {
    /** Bilgisayar satırının cihaz etiketi (D6: ekranda "PC" yazılmaz). */
    const val BILGISAYAR = "bilgisayar"

    /** Özetin ikinci cümlesi (§7.3), bilgisayar kullanıldıysa: "Bilgisayarda ilk 10:02, son 19:40." */
    fun pcCumlesi(ilk: LocalTime?, son: LocalTime?): String? =
        if (ilk == null || son == null) null else "Bilgisayarda ilk ${TurkceMetin.saat(ilk)}, son ${TurkceMetin.saat(son)}."

    /** Satırın TalkBack okunuşu, cihazıyla: bilgisayar satırı "…, bilgisayarda." diye biter. */
    fun cihazliOkunus(o: KadroOyuncusu): String =
        if (o.cihaz == null) okunus(o) else "${okunus(o).removeSuffix(".")}, ${o.cihaz}da."
    /** Satırdaki süre (`deger`, `tnum`): "45 dk", "1 sa 05 dk", "2 sa 00 dk"; bir dakikadan azsa "1 dk'dan az". */
    fun sure(dk: Int): String {
        if (dk < 1) return "1 dk'dan az"
        val s = dk / 60
        val d = dk % 60
        return if (s == 0) "$d dk" else String.format(Locale.ROOT, "%d sa %02d dk", s, d)
    }

    /** Sürenin altındaki küçük satır: "9 oturum"; bilinmiyorsa (0) yazılmaz. */
    fun oturum(n: Int): String? = if (n > 0) "$n oturum" else null

    /**
     * Özet (§5.7): "Ekran 46 kez açıldı; ilk 09:12, son 23:05." Gün sürüyorsa "Ekran şimdilik 46 kez açıldı; ilk
     * 09:12." (son kullanım ancak gün kapanınca bilinir). 1–9 yazıyla ("üç kez"). Açılış bilinmiyorsa `null`.
     * [ilkDk] sabahın ilk dokunuşu, [sonDk] son ekran (gece yarısını aşabilir; > 1440), gece yarısından dakika.
     */
    fun ozet(acilis: Int?, ilkDk: Int?, sonDk: Int?, suruyor: Boolean): String? {
        if (acilis == null || acilis < 0) return null
        val zaman = if (suruyor) " şimdilik" else ""
        if (acilis == 0) return "Ekran$zaman hiç açılmadı."
        val bas = "Ekran$zaman ${KulisMetin.sayiYaziyla(acilis)} kez açıldı"
        // "ilk" ile saati bölünmez boşluk bağlar: dar ekranda ve büyük yazıda saat satır başına tek düşmesin.
        val anlar = listOfNotNull(ilkDk?.let { "ilk\u00A0${saat(it)}" }, sonDk?.let { "son\u00A0${saat(it)}" })
        return if (anlar.isEmpty()) "$bas." else "$bas; ${anlar.joinToString(", ")}."
    }

    /** İzin var ama bir dakikayı dolduran uygulama yok. */
    fun bos(suruyor: Boolean): String = if (suruyor) "Sahneye şimdilik kimse çıkmadı." else "O gün sahneye kimse çıkmadı."

    /** TalkBack (§12): "Akış, 1 saat 5 dakika, 9 oturum." */
    fun okunus(o: KadroOyuncusu): String =
        listOfNotNull(o.ad, TurkceMetin.sure(o.dk), oturum(o.oturum)).joinToString(", ") + "."

    /** Seçiliyken halkanın okuması (§5.7): "Akış: bugün 1 sa 05 dk, 9 oturum". */
    fun okuma(o: KadroOyuncusu, gunSozu: String): String =
        "${o.ad}: $gunSozu ${sure(o.dk)}" + (oturum(o.oturum)?.let { ", $it" } ?: "")

    /** Okumadaki gün: "bugün", "dün", sonra "o gün". */
    fun gunSozu(tarih: LocalDate, bugun: LocalDate): String = when (tarih) {
        bugun -> "bugün"
        bugun.minusDays(1) -> "dün"
        else -> "o gün"
    }

    /** Simge yokken baskı harfi: adın ilk harfi ya da rakamı, büyük (Türkçe; tahmin edilen Latin adda kök yerel). */
    fun basHarf(o: KadroOyuncusu): String {
        val c = o.ad.firstOrNull { it.isLetterOrDigit() } ?: return "·"
        return c.toString().uppercase(if (o.adBilinmiyor) Locale.ROOT else TR)
    }

    private val TR = Locale.forLanguageTag("tr")

    private fun saat(dk: Int): String {
        val g = ((dk % 1440) + 1440) % 1440
        return TurkceMetin.saat(LocalTime.of(g / 60, g % 60))
    }
}
