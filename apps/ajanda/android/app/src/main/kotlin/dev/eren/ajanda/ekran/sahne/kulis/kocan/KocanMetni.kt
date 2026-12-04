package dev.eren.ajanda.ekran.sahne.kulis.kocan

import dev.eren.ajanda.ekran.sahne.kulis.KaynakHali
import dev.eren.ajanda.ekran.sahne.kulis.KulisMetin
import dev.eren.ajanda.gozlem.TurkceMetin
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Koçanların metinleri (KULIS.md §5.5, §10.7, §12). Koçanda kesin biçim ("3 sa 12 dk", "45 dk"); TalkBack'te aynı
 * cümle sözcükle ("3 saat 12 dakika"). Fark cümleleri yargısızdır: "az", "fazla", "geçti"; ok ya da işaret yok.
 */
object KocanMetni {
    private val TR: Locale = Locale.forLanguageTag("tr")

    /** Büyük sayının bir parçası; [birim] doğruysa küçük yazılır ("sa", "dk"; §5.5). */
    data class Parca(val metin: String, val birim: Boolean)

    // ---- süre ------------------------------------------------------------------------------------------------------

    /** "3 sa 12 dk", "45 dk", "3 sa". */
    fun sureKisa(dk: Int): String = sureParcalari(dk).joinToString("") { it.metin }

    /** Satırda bölünmeyen kısa süre (fark yazısında "3 sa" bir satırda, "51 dk" ötekinde kalmasın). */
    fun sureBolunmez(dk: Int): String = sureKisa(dk).replace(' ', ' ')

    /** Ekran koçanının büyük sayısı: rakamlar büyük, "sa"/"dk" küçük. */
    fun sureParcalari(dk: Int): List<Parca> {
        val d = dk.coerceAtLeast(0)
        val s = d / 60
        val k = d % 60
        return when {
            s == 0 -> listOf(Parca("$k", false), Parca(" dk", true))
            k == 0 -> listOf(Parca("$s", false), Parca(" sa", true))
            else -> listOf(Parca("$s", false), Parca(" sa ", true), Parca("$k", false), Parca(" dk", true))
        }
    }

    /** TalkBack'te süre: "3 saat 12 dakika". */
    fun sureUzun(dk: Int): String = TurkceMetin.sure(dk.coerceAtLeast(0))

    // ---- büyük sayı ------------------------------------------------------------------------------------------------

    /** Koçanın büyük sayısı; [deger] `null` ise "—". İşte "5/7". */
    fun buyukSayi(tur: KocanTuru, deger: Int?, payda: Int?): List<Parca> = when {
        deger == null -> listOf(Parca("—", false))
        tur == KocanTuru.EKRAN || tur == KocanTuru.PC -> sureParcalari(deger)
        tur == KocanTuru.IS && payda != null -> listOf(Parca("${TurkceMetin.sayi(deger)}/${TurkceMetin.sayi(payda)}", false))
        else -> listOf(Parca(TurkceMetin.sayi(deger), false))
    }

    /**
     * Koçanın adı (§5.5, `kocanAd`). [yaklasik] (yalnız adımda): sayı kesin değil; işaret değil sözcükle söylenir
     * ("6.500 / adım, yaklaşık").
     */
    fun ad(tur: KocanTuru, yaklasik: Boolean = false): String = when (tur) {
        KocanTuru.EKRAN -> "ekran açık"
        KocanTuru.ACILIS -> "kez açıldı"
        KocanTuru.ADIM -> if (yaklasik) "adım, yaklaşık" else "adım"
        KocanTuru.IS -> "iş bitti"
        KocanTuru.PC -> "bilgisayar başında"
    }

    /**
     * Yaklaşık adım sayısının yazılışı: kesin görünmesin diye yuvarlanır (binin altında onluğa, üstünde yüzlüğe:
     * 6.483 → 6.500). Yüzün altı olduğu gibi kalır (yuvarlamak "0 adım" dedirtmesin).
     */
    fun yaklasikAdim(n: Int): Int = if (n < 100) n else yuvarla(n)

    /**
     * Yaklaşık adımın fark satırı: dünle kıyas yerine sayının neden kesin olmadığı. (İki okuma arası uzun kalmış ve
     * gün sınırını aşmış: aradaki adımların hangi günde atıldığı bilinmiyor.) Süren günde ([kapanmis] yanlış) aşılan
     * sınır yalnız dünle olandır; biten günde önceki ya da sonraki gün olabilir.
     */
    fun adimYaklasikNotu(kapanmis: Boolean): String =
        if (kapanmis) "bir kısmı komşu günün olabilir" else "bir kısmı dünün olabilir"

    /** Değer yokken adın yerine okunan ad (TalkBack). */
    private fun okunanAd(tur: KocanTuru): String = when (tur) {
        KocanTuru.EKRAN -> "Ekran açık"
        KocanTuru.ACILIS -> "Telefonun açılışı"
        KocanTuru.ADIM -> "Adım"
        KocanTuru.IS -> "Biten iş"
        KocanTuru.PC -> "Bilgisayar başında"
    }

    /** Değer yokken adın altındaki küçük satır; yalnız "izin yok" belgede (§5.5), ötekiler aynı seste. */
    fun eksikMetni(h: KaynakHali): String? = when (h) {
        KaynakHali.IZIN_YOK -> KulisMetin.IZIN_YOK
        KaynakHali.KAPALI -> "kapalı"
        KaynakHali.CIHAZDA_YOK -> "bu telefonda yok"
        KaynakHali.ACIK -> null
    }

    // ---- fark (§5.5) -----------------------------------------------------------------------------------------------

    /**
     * Ekran: biten günde haftalık ortalamayla karşılaştırma; süren günde gün henüz bitmediği için yalnız aşılınca
     * "geçti", aşılmadıysa ortalamanın kendisi (yarım günü bütün günle kıyaslamak hep "az" derdi).
     */
    fun ekranFarki(dk: Int, ortalama: Int, kapanmis: Boolean, sure: (Int) -> String): String {
        val f = dk - ortalama
        return when {
            !kapanmis && f > ORTALAMA_PAYI_DK -> "haftalık ortalamayı ${sure(f)} geçti"
            !kapanmis -> "haftalık ortalama ${sure(ortalama)}"
            abs(f) <= ORTALAMA_PAYI_DK -> "haftalık ortalama kadar"
            f < 0 -> "haftalık ortalamadan ${sure(-f)} az"
            else -> "haftalık ortalamadan ${sure(f)} fazla"
        }
    }

    /** Bilgisayar: günün en uzun uygulaması, "en çok Editör: 2 sa 40 dk" (yargısız; KULIS-KAYNAKLAR.md §7.2). */
    fun pcFarki(ad: String, dk: Int, sure: (Int) -> String): String = "en çok $ad: ${sure(dk)}"

    /** Açılış: "en uzun ara 2 sa 40 dk". */
    fun araFarki(araDk: Int, sure: (Int) -> String): String = "en uzun ara ${sure(araDk)}"

    /** Açılış, ara kısaysa: dünle karşılaştırma (süren günde dünün sayısı). */
    fun acilisDunFarki(bugun: Int, dun: Int, kapanmis: Boolean): String {
        val f = bugun - dun
        return when {
            !kapanmis && f > 0 -> "dünü ${TurkceMetin.sayi(f)} geçti"
            !kapanmis -> "dün ${TurkceMetin.sayi(dun)} kez"
            f == 0 -> "dünle aynı"
            f < 0 -> "dünden ${TurkceMetin.sayi(-f)} az"
            else -> "dünden ${TurkceMetin.sayi(f)} fazla"
        }
    }

    /** Adım: dünle karşılaştırma; fark yuvarlanır ("1.200"), süren günde yalnız aşılınca "geçti". */
    fun adimFarki(bugun: Int, dun: Int, kapanmis: Boolean): String {
        val f = bugun - dun
        val y = yuvarla(abs(f))
        return when {
            !kapanmis && f > ADIM_PAYI -> "dünü ${TurkceMetin.sayi(y)} geçti"
            !kapanmis -> "dün ${TurkceMetin.sayi(dun)}"
            abs(f) <= ADIM_PAYI -> "dün kadar"
            f < 0 -> "dünden ${TurkceMetin.sayi(y)} az"
            else -> "dünden ${TurkceMetin.sayi(y)} fazla"
        }
    }

    /**
     * İş: kalan planlı iş; biten günde "yarına kaldı", süren günde "sırada". Hepsi bittiyse satır yok: "4/4" zaten
     * söylüyor ("hepsi bitti" aynı şeyi ikinci kez yazıyordu).
     */
    fun isFarki(kalan: Int, kapanmis: Boolean): String? = when {
        kalan <= 0 -> null
        kapanmis -> "${rakamIyelik(kalan)} yarına kaldı"
        else -> "${rakamIyelik(kalan)} sırada"
    }

    // ---- arka yüz --------------------------------------------------------------------------------------------------

    fun ortalamaSatiri(gun: Int): String = "${TurkceMetin.sayi(gun)} günlük ortalama"

    fun ortalamaDegeri(tur: KocanTuru, ort: Int): String = when (tur) {
        KocanTuru.EKRAN -> sureKisa(ort)
        KocanTuru.ACILIS -> "${TurkceMetin.sayi(ort)} kez"
        KocanTuru.ADIM -> "${TurkceMetin.sayi(ort)} adım"
        KocanTuru.IS -> "${TurkceMetin.sayi(ort)} iş"
        KocanTuru.PC -> sureKisa(ort)
    }

    private fun ortalamaOkunusu(tur: KocanTuru, ort: Int): String = when (tur) {
        KocanTuru.EKRAN, KocanTuru.PC -> sureUzun(ort)
        KocanTuru.ACILIS -> "${TurkceMetin.sayi(ort)} açılış"
        else -> ortalamaDegeri(tur, ort)
    }

    /** "Son yedi gün. 7 günlük ortalama 3 saat 52 dakika." */
    fun arkaOkunus(tur: KocanTuru, ort: Int, gun: Int): String =
        "Son yedi gün. ${ortalamaSatiri(gun).buyukBasla()} ${ortalamaOkunusu(tur, ort)}."

    // ---- TalkBack (§12) --------------------------------------------------------------------------------------------

    /**
     * Ön yüzün okunuşu: "Ekran açık, 3 saat 12 dakika. Haftalık ortalamadan 40 dakika az." [farkOkunus] süreleri
     * sözcükle yazılmış fark. [yaklasik] adımda: "Yaklaşık 6.500 adım."
     */
    fun okunus(tur: KocanTuru, deger: Int?, payda: Int?, farkOkunus: String?, eksik: KaynakHali?, yaklasik: Boolean = false): String {
        val ana = when {
            deger == null -> okunanAd(tur) + ": " + (eksik?.let { eksikMetni(it) } ?: "bilinmiyor") + "."
            tur == KocanTuru.EKRAN -> "Ekran açık, ${sureUzun(deger)}."
            tur == KocanTuru.PC -> "Bilgisayar başında, ${sureUzun(deger)}."
            tur == KocanTuru.ACILIS -> "Telefon ${TurkceMetin.sayi(deger)} kez açıldı."
            tur == KocanTuru.ADIM && yaklasik -> "Yaklaşık ${TurkceMetin.sayi(deger)} adım."
            tur == KocanTuru.ADIM -> "${TurkceMetin.sayi(deger)} adım."
            payda != null && deger == 0 -> "${KulisMetin.sayiYaziyla(payda)} planlı iş; biten yok.".buyukBasla()
            payda != null -> "${KulisMetin.sayiYaziyla(payda)} işin ${KulisMetin.iyelikli(deger)} bitti.".buyukBasla()
            else -> "${TurkceMetin.sayi(deger)} iş bitti."
        }
        return if (farkOkunus == null) ana else "$ana ${farkOkunus.buyukBasla()}."
    }

    // ---- yardımcılar -----------------------------------------------------------------------------------------------

    /** Rakamla iyelik (§10.7): "2'si", "3'ü", "6'sı", "10'u", "40'ı". */
    fun rakamIyelik(n: Int): String {
        val sozcuk = TurkceMetin.sonSozcuk(n.toLong())
        val sonUnlu = sozcuk.lastOrNull { it in "aıoueiöü" } ?: 'e'
        val unlu = when (sonUnlu) {
            'a', 'ı' -> 'ı'
            'o', 'u' -> 'u'
            'e', 'i' -> 'i'
            else -> 'ü'
        }
        val kaynastirma = if (sozcuk.last() in "aıoueiöü") "s" else ""
        return "${TurkceMetin.sayi(n)}'$kaynastirma$unlu"
    }

    /** Adım farkı insan gibi: 1000'in altında onluğa, üstünde yüzlüğe. */
    fun yuvarla(n: Int): Int = if (n < 1000) ((n / 10.0).roundToInt() * 10) else ((n / 100.0).roundToInt() * 100)

    private fun String.buyukBasla(): String = replaceFirstChar { if (it.isLowerCase()) it.titlecase(TR) else it.toString() }

    /** Haftalık ortalamaya bu kadar yakın ekran süresi "kadar" sayılır (dk). */
    const val ORTALAMA_PAYI_DK = 5

    /** Dünle arası bu kadar adım "dün kadar" sayılır. */
    const val ADIM_PAYI = 50
}
