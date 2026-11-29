package dev.eren.ajanda.ekran.sahne.kulis.rekor

import androidx.compose.runtime.Immutable
import dev.eren.ajanda.gozlem.Rekor
import dev.eren.ajanda.gozlem.RekorTuru
import dev.eren.ajanda.gozlem.Seri
import dev.eren.ajanda.gozlem.SeriTuru
import dev.eren.ajanda.gozlem.TurkceMetin
import java.time.LocalDate
import java.time.LocalTime

/** Damganın üst yayındaki söz (§5.9): "REKOR" ya da "SERİ"; büyük harfe damga çizilirken çevrilir. */
enum class DamgaTuru(val soz: String) {
    REKOR("rekor"),
    SERI("seri"),
}

/** Damganın ortasındaki değerin bir parçası: sayı büyük, birim ("sa", "dk", "gün") küçük yazılır. */
@Immutable
data class DegerParcasi(val metin: String, val birim: Boolean = false)

/**
 * Damga şeridinin bir damgası (§5.9). Bir damga dört yazı taşır: üst yayda [tur], ortada [deger] ve altında [ad],
 * alt yayda [alt] (rekorda tarih, seride "sürüyor" / "bugün de"). Açıklama yazılmaz, TalkBack'te [okuma]'dır (§12).
 *
 * @property anahtar damganın kimliği; rekorda tür, tarih ve değer (aynı rekor kırılınca yeni anahtar). "İlk görüş"
 *   ([taze]) bununla bir kez işlenir ([DamgaDefteri]).
 * @property taze bugünün sayfasında, bugün kırılan (ya da bugün belli olan) rekor: ilk görüşte damgalanır (§8.6;
 *   [RekorHesap.tazeMi]).
 * @property gununRekoru geçmiş bir günün sayfasında, o gün kırılıp hâlâ duran rekor (şeridin başına alınır).
 * @property egim derece; anahtardan sabit tohumla −11…−5 (belgedeki −8°'nin çevresinde, her açılışta aynı).
 * @property kayma dp; anahtardan sabit tohumla −3…+3 (elle basılmış damgalar aynı hizada durmaz).
 */
@Immutable
data class DamgaModeli(
    val anahtar: String,
    val tur: DamgaTuru,
    val deger: List<DegerParcasi>,
    val ad: String,
    val alt: String,
    val okuma: String,
    val taze: Boolean = false,
    val gununRekoru: Boolean = false,
    val egim: Float = -8f,
    val kayma: Float = 0f,
)

/**
 * Rekorlar ve seriler bölümünün saf hesabı (KULIS.md §5.9, §8.6, §12): hangi damgalar, hangi sırayla, hangi yazıyla.
 *
 * Motorun verdiği: altı rekor türü ([RekorTuru]) ve beş seri ([SeriTuru]; her tür her zaman gelir, sıfır olsa da).
 * Belgenin listesinden "en erken kapanan gün" ve "Perde serisi" motorda yok; motorun fazladan türleri (telefonsuz ara,
 * uyku, ilk dokunuş; adım, bitirme, odak ve ekran serileri) gösterilir.
 *
 * Şerit: (1) bugünün sayfasında taze rekorlar, (2) geçmiş günde o gün kırılanlar, (3) süren seriler (uzundan kısaya),
 * (4) öteki rekorlar (yeniden eskiye), (5) bitmiş serilerin en uzunları (rekor olarak, uzundan kısaya).
 */
object RekorHesap {
    /** Bu kadar günden kısa seri gösterilmez: bir günlük "seri" seri değildir. */
    const val SERI_EN_AZ = 2

    /** Bitmiş bir serinin en uzunu bu kadar günse rekor damgası olur. */
    const val SERI_REKORU_EN_AZ = 3

    fun damgalar(
        tarih: LocalDate,
        bugunMu: Boolean,
        gununRekorlari: List<Rekor>,
        rekorlar: List<Rekor>,
        seriler: List<Seri>,
    ): List<DamgaModeli> {
        val hepsi = (gununRekorlari + rekorlar).distinctBy { anahtar(it) }
        val taze = if (bugunMu) hepsi.filter { tazeMi(it, tarih) } else emptyList()
        val gunun = if (bugunMu) emptyList() else hepsi.filter { it.tarih == tarih }
        val oteki = (hepsi - taze.toSet() - gunun.toSet()).sortedWith(compareByDescending<Rekor> { it.tarih }.thenBy { it.tur.ordinal })
        val suren = seriler.filter { it.guncel >= SERI_EN_AZ }.sortedWith(compareByDescending<Seri> { it.guncel }.thenBy { it.tur.ordinal })
        val bitmis = seriler
            .filter { it.enUzun >= SERI_REKORU_EN_AZ && it.enUzun > it.guncel && it.enUzunBitis != null }
            .sortedWith(compareByDescending<Seri> { it.enUzun }.thenBy { it.tur.ordinal })
        return taze.map { rekorDamgasi(it, taze = true) } +
            gunun.map { rekorDamgasi(it, gununRekoru = true) } +
            suren.map { seriDamgasi(it) } +
            oteki.map { rekorDamgasi(it) } +
            bitmis.map { seriRekoru(it) }
    }

    /**
     * Gün bitmeden bilinemeyen rekor türleri: en az ekran (gün içinde ekran yalnız artar; motor süren günü bu türde
     * saymaz, [dev.eren.ajanda.gozlem.Rekorlar.hesapla]). Bunların rekoru kırıldığı günün ertesinde belli olur.
     */
    val GUN_BITINCE_BELLI: Set<RekorTuru> = setOf(RekorTuru.EN_AZ_EKRAN)

    /**
     * Bugün kırılan rekor (§5.9): yeni ([Rekor.yeni]: yeterince geçmiş var) ve bugünün tarihli. Motor süren günü de
     * sayar; bugün kırılan rekor aynı gün gelir ve bugünün sayfasında damgalanır (bir kez: [DamgaDefteri]).
     *
     * Tek ayrık [GUN_BITINCE_BELLI]: o türlerin rekoru ancak gün kapanınca bilinir ve ilk kez ertesi gün görülür; bu
     * yüzden yalnız onlarda dünün rekoru da bugün damgalanır.
     */
    fun tazeMi(r: Rekor, bugun: LocalDate): Boolean =
        r.yeni && (r.tarih == bugun || (r.tur in GUN_BITINCE_BELLI && r.tarih == bugun.minusDays(1)))

    fun anahtar(r: Rekor): String = "rekor|${r.tur.name}|${r.tarih}|${r.deger}"

    fun rekorDamgasi(r: Rekor, taze: Boolean = false, gununRekoru: Boolean = false): DamgaModeli {
        val a = anahtar(r)
        val (deger, sesli) = rekorDegeri(r)
        val ad = rekorAdi(r.tur)
        val okuma = (if (taze) "Yeni rekor: " else "Rekor: ") + "$ad, $sesli, ${TurkceMetin.tarih(r.tarih)}."
        return DamgaModeli(a, DamgaTuru.REKOR, deger, damgaAdi(r.tur), TurkceMetin.tarih(r.tarih), okuma, taze, gununRekoru, egim(a), kayma(a))
    }

    fun seriDamgasi(s: Seri): DamgaModeli {
        val a = "seri|${s.tur.name}"
        val ad = seriAdi(s.tur)
        val alt = if (s.bugunSaglandi) "bugün de" else "sürüyor"
        val enUzun = when {
            s.guncel >= s.enUzun -> " En uzun serin bu."
            else -> " En uzunu ${s.enUzun} gün."
        }
        val okuma = "Seri: $ad, ${s.guncel} gün, ${if (s.bugunSaglandi) "bugün de sürdü" else "sürüyor"}.$enUzun"
        return DamgaModeli(a, DamgaTuru.SERI, gun(s.guncel), ad, alt, okuma, egim = egim(a), kayma = kayma(a))
    }

    /** Bitmiş serinin en uzunu: rekor damgası, alt yayda serinin son günü. */
    fun seriRekoru(s: Seri): DamgaModeli {
        val bitis = requireNotNull(s.enUzunBitis)
        val a = "serirekor|${s.tur.name}|$bitis|${s.enUzun}"
        val ad = s.tur.ad.lowercase(TR)
        val okuma = "Rekor: en uzun $ad, ${s.enUzun} gün, son günü ${TurkceMetin.tarih(bitis)}."
        return DamgaModeli(a, DamgaTuru.REKOR, gun(s.enUzun), ad, TurkceMetin.tarih(bitis), okuma, egim = egim(a), kayma = kayma(a))
    }

    fun rekorAdi(t: RekorTuru): String = when (t) {
        RekorTuru.EN_COK_ADIM -> "en çok adım"
        RekorTuru.EN_UZUN_ODAK -> "en uzun telefonsuz ara"
        RekorTuru.EN_COK_BITEN -> "en çok biten iş"
        RekorTuru.EN_AZ_EKRAN -> "en az ekran"
        RekorTuru.EN_UZUN_UYKU -> "en uzun uyku"
        RekorTuru.EN_GEC_ILK_EL_ALMA -> "en geç ilk dokunuş"
    }

    /**
     * Damganın ortasındaki kısa ad (tek satıra sığsın, ~15 harf): üst yaydaki "REKOR" en'yi zaten söyler; uzun adı
     * TalkBack okur ([rekorAdi]).
     */
    fun damgaAdi(t: RekorTuru): String = when (t) {
        RekorTuru.EN_COK_ADIM -> "en çok adım"
        RekorTuru.EN_UZUN_ODAK -> "telefonsuz ara"
        RekorTuru.EN_COK_BITEN -> "en çok iş"
        RekorTuru.EN_AZ_EKRAN -> "en az ekran"
        RekorTuru.EN_UZUN_UYKU -> "en uzun uyku"
        RekorTuru.EN_GEC_ILK_EL_ALMA -> "ilk dokunuş"
    }

    /** Seri damgasının ortasındaki kısa ad: serinin kuralı, insan sözüyle (TalkBack de bunu okur). */
    fun seriAdi(t: SeriTuru): String = when (t) {
        SeriTuru.ADIM -> "8.000 adım"
        SeriTuru.IS -> "her gün bir iş"
        SeriTuru.PLAN -> "plan tuttu"
        SeriTuru.ODAK -> "telefonsuz saat"
        SeriTuru.EKRAN -> "ölçülü ekran"
    }

    /** Damgadaki değer ve TalkBack'teki okunuşu. */
    fun rekorDegeri(r: Rekor): Pair<List<DegerParcasi>, String> = when (r.tur) {
        RekorTuru.EN_COK_ADIM, RekorTuru.EN_COK_BITEN -> listOf(DegerParcasi(TurkceMetin.sayi(r.deger))) to TurkceMetin.sayi(r.deger)
        RekorTuru.EN_UZUN_ODAK, RekorTuru.EN_AZ_EKRAN, RekorTuru.EN_UZUN_UYKU -> sure(r.deger) to TurkceMetin.sure(r.deger)
        RekorTuru.EN_GEC_ILK_EL_ALMA -> {
            val s = TurkceMetin.saat(LocalTime.of((r.deger / 60) % 24, r.deger % 60))
            listOf(DegerParcasi(s)) to s
        }
    }

    /** "2 sa 40 dk": sayılar büyük, birimler küçük. */
    fun sure(dk: Int): List<DegerParcasi> {
        val s = dk / 60
        val d = dk % 60
        return when {
            s == 0 -> listOf(DegerParcasi("$d"), DegerParcasi(" dk", birim = true))
            d == 0 -> listOf(DegerParcasi("$s"), DegerParcasi(" sa", birim = true))
            else -> listOf(DegerParcasi("$s"), DegerParcasi(" sa ", birim = true), DegerParcasi("$d"), DegerParcasi(" dk", birim = true))
        }
    }

    fun gun(n: Int): List<DegerParcasi> = listOf(DegerParcasi(TurkceMetin.sayi(n)), DegerParcasi(" gün", birim = true))

    /** −11…−5 derece, anahtardan sabit. */
    fun egim(anahtar: String): Float = -8f + (Math.floorMod(anahtar.hashCode() ushr 3, 7) - 3)

    /** −3…+3 dp, anahtardan sabit. */
    fun kayma(anahtar: String): Float = (Math.floorMod(anahtar.hashCode() ushr 9, 7) - 3).toFloat()

    private val TR = java.util.Locale.forLanguageTag("tr")
}
