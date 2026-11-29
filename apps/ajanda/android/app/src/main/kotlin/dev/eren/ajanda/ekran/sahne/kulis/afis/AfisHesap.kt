package dev.eren.ajanda.ekran.sahne.kulis.afis

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Rect
import dev.eren.ajanda.ekran.sahne.kulis.KulisSayfalari
import dev.eren.ajanda.gozlem.HaftaGorunumu
import dev.eren.ajanda.gozlem.IsDurumu
import dev.eren.ajanda.gozlem.Rekor
import dev.eren.ajanda.gozlem.RekorTuru
import dev.eren.ajanda.gozlem.Seri
import dev.eren.ajanda.gozlem.TurkceMetin
import dev.eren.ajanda.gozlem.UygulamaSuresi
import java.text.Collator
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * Afişin bir satırı: görünür hâli `ad + ayrac + deger` ("Market alışverişi, 4 kez", "Instagram 6 sa 20 dk",
 * "En çok adım: perşembe, 14.210"); TalkBack [okunus]'u okur (kısaltmasız). [rekor]: bu hafta kırılmış bir rekor
 * (kırmızı kalem, §5.9 ile aynı anlam).
 */
@Immutable
data class AfisSatiri(
    val ad: String,
    val deger: String? = null,
    val ayrac: String = " ",
    val okunus: String = if (deger == null) ad else "$ad$ayrac$deger",
    val rekor: Boolean = false,
)

/**
 * Tam ekran afişin ve kartının bütün içeriği (KULIS.md §5.10). Ad ve alt satır motorun hafta adından olduğu gibi
 * ([dev.eren.ajanda.ekran.sahne.kulis.AfisOzeti]; §10.8'in adları ve alt satırları motordadır, afiş kendi metnini
 * eklemez); gerisi haftanın verisinden [AfisHesap] ile.
 * @property gorselNo haftanın gravürü (`kulis_kapak_<no>`, §11).
 * @property gunSayisi haftada verisi olan gün; [isSayisi] haftada biten iş (bilinmiyorsa 0).
 * @property rekorHaftasi bu hafta en az bir kişisel rekor kırıldı: afişe "Rekor haftası" damgası vurulur.
 */
@Immutable
data class AfisIcerigi(
    val ad: String,
    val altSatir: String?,
    val baslangic: LocalDate,
    val bitis: LocalDate,
    val gorselNo: Int,
    val roller: List<AfisSatiri>,
    val kadro: List<AfisSatiri>,
    val olgular: List<AfisSatiri>,
    val gunSayisi: Int,
    val isSayisi: Int,
    val rekorHaftasi: Boolean,
) {
    /** "23–29 Kasım", ay aşarsa "30 Kasım – 6 Aralık". */
    val tarih: String get() = AfisHesap.tarihAraligi(baslangic, bitis)

    /** Kalam köşe notu: "7 gün, 31 iş". */
    val kenarNotu: String get() = AfisHesap.kenarNotu(gunSayisi, isSayisi)
}

/** Afişin saf hesapları: içerik seçimi ve metinler (KULIS.md §5.10, §10.9). */
object AfisHesap {
    const val EN_COK_ROL = 3
    const val EN_COK_OYUNCU = 4
    const val EN_COK_OLGU = 2

    /** Bir serinin afişe çıkması için en az süren gün. */
    const val SERI_ESIGI = 3

    private val TR = Locale.forLanguageTag("tr")
    private val SIRALAYICI: Collator = Collator.getInstance(TR)

    /** Kulis verisinden afiş; haftanın afişi yoksa (hiç veri yok, §5.10) `null`. */
    fun icerik(s: KulisSayfalari): AfisIcerigi? {
        val a = s.afis ?: return null
        val bas = a.baslangic
        val bit = a.bitis
        fun icinde(t: LocalDate) = !t.isBefore(bas) && !t.isAfter(bit)
        val bitenler = s.gunler.filter { icinde(it.tarih) }
            .flatMap { g -> g.plan.orEmpty().filter { it.durum == IsDurumu.TAMAM }.map { it.baslik } }
        val haftaninRekorlari = s.rekorlar.filter { icinde(it.tarih) }
        return AfisIcerigi(
            ad = a.ad,
            altSatir = a.altSatir.trim().ifEmpty { null },
            baslangic = bas,
            bitis = bit,
            gorselNo = a.gorselNo,
            roller = roller(bitenler),
            kadro = kadro(s.hafta.gunler.filter { icinde(it.tarih) }.flatMap { it.enCokUygulamalar }),
            olgular = olgular(haftaninRekorlari, s.seriler, s.hafta),
            gunSayisi = s.hafta.sayilar.veriliGun,
            isSayisi = s.hafta.sayilar.bitenIs ?: 0,
            rekorHaftasi = haftaninRekorlari.isNotEmpty(),
        )
    }

    /**
     * Başrollerde: haftanın en çok biten işleri (aynı başlık büyük/küçük harf ve boşluk farkı gözetmeden birleşir).
     * Çok bitenden aza, eşitlikte alfabetik; en çok [EN_COK_ROL]. Bir kezden fazlaysa "4 kez".
     */
    fun roller(bitenBasliklar: List<String>): List<AfisSatiri> {
        data class Rol(val ad: String, val sayi: Int)
        return bitenBasliklar
            .map { it.trim().replace(Regex("\\s+"), " ") }
            .filter { it.isNotEmpty() }
            .groupBy { it.lowercase(TR) }
            .map { (_, l) -> Rol(l.last(), l.size) }
            .sortedWith(compareByDescending<Rol> { it.sayi }.thenComparator { x, y -> SIRALAYICI.compare(x.ad, y.ad) })
            .take(EN_COK_ROL)
            .map { r -> if (r.sayi >= 2) AfisSatiri(r.ad, "${r.sayi} kez", ", ") else AfisSatiri(r.ad) }
    }

    /**
     * Kadroda: haftanın en uzun açık kalan uygulamaları (günlük en çoklar toplanır; ana ekran ve sistem sayılmaz,
     * Kadro bölümüyle aynı), en çok [EN_COK_OYUNCU].
     */
    fun kadro(gunlukler: List<UygulamaSuresi>): List<AfisSatiri> {
        data class Oyuncu(val ad: String, val dk: Int)
        return gunlukler
            .filter { it.tur.sayilir && it.dakika > 0 }
            .groupBy { it.paket }
            .map { (_, l) -> Oyuncu(l.last().ad, l.sumOf { it.dakika }) }
            .sortedWith(compareByDescending<Oyuncu> { it.dk }.thenComparator { x, y -> SIRALAYICI.compare(x.ad, y.ad) })
            .take(EN_COK_OYUNCU)
            .map { o -> AfisSatiri(o.ad, TurkceMetin.kisaSure(o.dk), " ", okunus = "${o.ad}, ${TurkceMetin.sure(o.dk)}") }
    }

    /**
     * Bu hafta: 1–2 rekor ya da olgu. Sıra: bu hafta kırılan rekorlar (tarihe göre), süren seriler (en az
     * [SERI_ESIGI] gün, uzundan kısaya), haftanın en çok adımı, en verimli günü (aynı türden rekor varsa olgu
     * tekrarlanmaz).
     */
    fun olgular(haftaninRekorlari: List<Rekor>, seriler: List<Seri>, hafta: HaftaGorunumu): List<AfisSatiri> {
        val l = ArrayList<AfisSatiri>()
        for (r in haftaninRekorlari.sortedBy { it.tarih }) {
            l += AfisSatiri(
                r.tur.ad, "${gunKucuk(r.tarih)}, ${rekorDegeri(r.tur, r.deger)}", ": ",
                okunus = "Rekor. ${r.tur.ad}: ${gunKucuk(r.tarih)}, ${rekorOkunusu(r.tur, r.deger)}",
                rekor = true,
            )
        }
        for (s in seriler.filter { it.guncel >= SERI_ESIGI }.sortedByDescending { it.guncel }) {
            l += AfisSatiri(s.tur.ad, "${s.guncel} gün", ": ", okunus = "${s.tur.ad}: ${s.guncel} gündür sürüyor")
        }
        val turler = haftaninRekorlari.map { it.tur }.toSet()
        val ozet = hafta.gunler.associateBy { it.tarih }
        hafta.enHareketliGun?.let { g ->
            // Motorun güvenmediği sayı (bir kısmı komşu günün olabilir; rekora da girmez) "en çok adım" diye yazılmaz.
            val adim = ozet[g]?.adimGuvenilir ?: 0
            if (adim > 0 && RekorTuru.EN_COK_ADIM !in turler) {
                l += AfisSatiri("En çok adım", "${gunKucuk(g)}, ${TurkceMetin.sayi(adim)}", ": ",
                    okunus = "En çok adım: ${gunKucuk(g)}, ${TurkceMetin.sayi(adim)} adım")
            }
        }
        hafta.enVerimliGun?.let { g ->
            val biten = ozet[g]?.bitenIs ?: 0
            if (biten > 0 && RekorTuru.EN_COK_BITEN !in turler) {
                l += AfisSatiri("En verimli gün", "${gunKucuk(g)}, $biten iş", ": ")
            }
        }
        return l.take(EN_COK_OLGU)
    }

    /** "perşembe" (Türkçe küçük harf). */
    fun gunKucuk(t: LocalDate): String = TurkceMetin.gunAdi(t).lowercase(TR)

    /** Rekorun afişteki değeri: birim türün adındaysa yalnız sayı ("En çok adım: perşembe, 14.210"). */
    fun rekorDegeri(tur: RekorTuru, deger: Int): String = when (tur) {
        RekorTuru.EN_COK_ADIM -> TurkceMetin.sayi(deger)
        RekorTuru.EN_COK_BITEN -> "${TurkceMetin.sayi(deger)} iş"
        RekorTuru.EN_UZUN_ODAK, RekorTuru.EN_AZ_EKRAN, RekorTuru.EN_UZUN_UYKU -> TurkceMetin.kisaSure(deger)
        RekorTuru.EN_GEC_ILK_EL_ALMA -> TurkceMetin.saat(LocalTime.of((deger / 60) % 24, deger % 60))
    }

    private fun rekorOkunusu(tur: RekorTuru, deger: Int): String = when (tur) {
        RekorTuru.EN_COK_ADIM -> "${TurkceMetin.sayi(deger)} adım"
        RekorTuru.EN_UZUN_ODAK, RekorTuru.EN_AZ_EKRAN, RekorTuru.EN_UZUN_UYKU -> TurkceMetin.sure(deger)
        else -> rekorDegeri(tur, deger)
    }

    fun tarihAraligi(bas: LocalDate, bit: LocalDate): String =
        if (bas.month == bit.month && bas.year == bit.year) "${bas.dayOfMonth}–${TurkceMetin.tarih(bit)}"
        else "${TurkceMetin.tarih(bas)} – ${TurkceMetin.tarih(bit)}"

    /** TalkBack: "23 ile 29 Kasım arası" (tire okunmaz, ek gerekmez). */
    fun tarihOkunusu(bas: LocalDate, bit: LocalDate): String =
        if (bas.month == bit.month && bas.year == bit.year) "${bas.dayOfMonth} ile ${TurkceMetin.tarih(bit)} arası"
        else "${TurkceMetin.tarih(bas)} ile ${TurkceMetin.tarih(bit)} arası"

    fun kenarNotu(gun: Int, isSayisi: Int): String = if (isSayisi > 0) "$gun gün, $isSayisi iş" else "$gun gün"

    /** Kartın TalkBack metni (tek düğüm, düğme). */
    fun kartOkunusu(i: AfisIcerigi): String =
        "${AfisMetni.HAFTANIN_AFISI}. ${AfisMetni.BU_HAFTANIN_OYUNU}: ${i.ad}. ${tarihOkunusu(i.baslangic, i.bitis)}."

    /** Bir bölümün TalkBack metni: "Kadroda: Instagram, 6 saat 20 dakika; YouTube, 3 saat." */
    fun bolumOkunusu(etiket: String, satirlar: List<AfisSatiri>): String =
        "$etiket: ${satirlar.joinToString("; ") { it.okunus }}."

    /** Afişin ayağının TalkBack metni. */
    fun ayakOkunusu(i: AfisIcerigi): String = "${TurkceMetin.buyukBasla(tarihOkunusu(i.baslangic, i.bitis))}. ${i.kenarNotu}."
}

/**
 * Afişin ölçü ve hareket hesapları (saf). Birimler dp ve ms; dönüşüm px.
 */
object AfisOlcu {
    /** Afiş 2:3 (§5.10); içerik sığmazsa uzar (büyük yazı, dar ekran). */
    const val ORAN = 1.5f

    /** Gravürün yüksekliği afiş genişliğinin bu oranları arasında esner: üst sınır belgenin 0.56'sı. */
    const val GRAVUR_EN_AZ = 0.40f
    const val GRAVUR_EN_COK = 0.56f

    const val KENAR_DP = 16f
    const val EN_GENIS_DP = 440f

    /**
     * Afişin genişliği (dp): ekran − 32 dp; yatay ekranda ve geniş ekranda 2:3 afiş kapat düğmesinin altına sığsın
     * diye yükseklikten de sınırlanır (en az 220 dp).
     */
    fun genislik(ekranGenislik: Float, ekranYukseklik: Float): Float {
        val yandan = ekranGenislik - 2 * KENAR_DP
        val yukseklikten = ((ekranYukseklik - 112f) / ORAN).coerceAtLeast(220f)
        return min(min(yandan, EN_GENIS_DP), yukseklikten).coerceAtLeast(160f)
    }

    /** Gravürün yüksekliği: 2:3 afişte kalan yer, [GRAVUR_EN_AZ]…[GRAVUR_EN_COK] × genişlik aralığında. */
    fun gravurYuksekligi(genislik: Float, kalan: Float): Float =
        kalan.coerceIn(genislik * GRAVUR_EN_AZ, genislik * GRAVUR_EN_COK)

    /**
     * Sözcüğü bölmeden sığan başlık boyu (sp, 1 sp adım). [tekSatirEnKucuk] verilmişse önce tek satır denenir: ad o
     * boya dek küçülerek tek satıra sığıyorsa tek satır (afiş geleneği: kısa ad büyük ve tek satır). Değilse en büyük
     * boy: en uzun sözcük satıra sığar ve ad en çok [satirSiniri] satır. Hiçbiri tutmazsa [enKucuk].
     * Genişlik ölçüleri px; ölçen işlevler boy (sp) alır.
     */
    fun baslikBoyu(
        enBuyuk: Int,
        enKucuk: Int,
        tekSatirEnKucuk: Int?,
        satirSiniri: Int,
        genislik: Int,
        tekSatirGenisligi: (Int) -> Int,
        enUzunSozcuk: (Int) -> Int,
        satirSayisi: (Int) -> Int,
    ): Int {
        if (tekSatirEnKucuk != null) {
            for (s in enBuyuk downTo tekSatirEnKucuk) if (tekSatirGenisligi(s) <= genislik) return s
        }
        for (s in enBuyuk downTo enKucuk) {
            if (enUzunSozcuk(s) <= genislik && satirSayisi(s) <= satirSiniri) return s
        }
        return enKucuk
    }

    /** Kartın küçük resmi (afiş) duvara iğnelenmiş gibi hafif eğik durur; uçuş bu açıdan başlar. */
    const val KUCUK_EGIM = -2f

    /** Kaynağa (kartın küçük resmi) [hedef]'in sığdığı ölçek. */
    fun sigdir(kaynak: Rect, hedef: Rect): Float = min(kaynak.width / hedef.width, kaynak.height / hedef.height)

    /** Paylaşılan sınır geçişinin bir anı: hedefin yerinde çizilen afişe uygulanır (merkezden ölçek). */
    @Immutable
    data class Donusum(val olcek: Float, val dx: Float, val dy: Float, val aci: Float)

    /** Uçuşta kâğıdın taşınırken hafifçe dönmesi (derece; yolun ortasında en çok). */
    const val UCUS_ACISI = -1.6f

    /**
     * Kart → afiş geçişi (§8.7): [p] 0'da afiş kartın küçük resmine sığmış, 1'de yerinde. Yaydan gelen aşma (p > 1)
     * olduğu gibi uygulanır.
     */
    fun ucus(kaynak: Rect, hedef: Rect, p: Float, basAci: Float = 0f): Donusum {
        val k0 = sigdir(kaynak, hedef)
        val olcek = k0 + (1f - k0) * p
        val dx = (kaynak.center.x - hedef.center.x) * (1f - p)
        val dy = (kaynak.center.y - hedef.center.y) * (1f - p)
        val aci = basAci * (1f - p) + UCUS_ACISI * sin(PI.toFloat() * p.coerceIn(0f, 1f))
        return Donusum(olcek, dx, dy, aci)
    }

    // ---- Afişin içinin açılışı (§8.7: yukarıdan aşağı satır kademesi 50 ms) ----------------------------------------
    /** Uçuş başladıktan sonra ilk satırın başlaması (oturma yayı bu anda yolun ~%75'inde). */
    const val KADEME_BASI_MS = 220f
    const val KADEME_MS = 50f
    const val SATIR_MS = 360f

    /** El yazısının (köşe notu) yazılışı ve damganın inişi (§8.6 `damgaIn` 140 ms). */
    const val YAZI_MS = 520f
    const val DAMGA_MS = 140f

    /** Satır sırası: üst yazı, alt satır, üç bölüm, tarih; sonra el yazısı ve damga. */
    const val SATIR_SAYISI = 6

    private val YUMUSAK = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
    private val DAMGA_EGRISI = CubicBezierEasing(0.4f, 0f, 1f, 1f)

    fun satirBasi(i: Int): Float = KADEME_BASI_MS + KADEME_MS * i

    /** [i]. satırın girişi (0..1, `yumusak`) [t] ms'de. */
    fun satir(t: Float, i: Int): Float = YUMUSAK.transform(((t - satirBasi(i)) / SATIR_MS).coerceIn(0f, 1f))

    val YAZI_BASI: Float = satirBasi(SATIR_SAYISI) + 80f

    /** Köşe notunun yazılmış kısmı (0..1, soldan sağa; kalem sabit hızda). */
    fun yazi(t: Float): Float = ((t - YAZI_BASI) / YAZI_MS).coerceIn(0f, 1f)

    val DAMGA_BASI: Float = YAZI_BASI + 300f

    /** Damganın inişi (0..1, hızlanan): ölçek 1.6 → 1, saydamlık 0 → 1; 1'de kâğıda değer. */
    fun damga(t: Float): Float = DAMGA_EGRISI.transform(((t - DAMGA_BASI) / DAMGA_MS).coerceIn(0f, 1f))

    /** Damganın kâğıda değdiği an (titreşim). */
    val DAMGA_TEMASI: Float = DAMGA_BASI + DAMGA_MS

    /** Açılışın tamamı: bundan sonra her şey son hâlinde. */
    val TOPLAM: Float = maxOf(YAZI_BASI + YAZI_MS, DAMGA_TEMASI) + 40f

    /** Aşağı çekme: bu kadar çekilip bırakılırsa ya da hızla atılırsa kapanır. */
    const val ATMA_ESIGI_DP = 120f
    const val ATMA_HIZI_DP = 1100f
}
