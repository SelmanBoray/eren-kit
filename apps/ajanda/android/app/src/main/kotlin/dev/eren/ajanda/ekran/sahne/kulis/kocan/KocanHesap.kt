package dev.eren.ajanda.ekran.sahne.kulis.kocan

import dev.eren.ajanda.ekran.sahne.kulis.KaynakHali
import dev.eren.ajanda.ekran.sahne.kulis.KulisGunu
import dev.eren.ajanda.ekran.sahne.kulis.KulisSayfalari
import dev.eren.ajanda.gozlem.GunOzeti
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * Koçanların saf hesabı (KULIS.md §5.5): dört sayı, kurşun kalem farkı, arka yüzün son 7 günü. Arayüz yalnız
 * [kocanlar]'ın çıktısını çizer.
 *
 * Kurallar:
 * - Ekran farkı haftalık ortalamayla: koçanın gününden önceki 7 günün bitmiş ve ekran verisi olan günleri (en az
 *   [HAFTA_EN_AZ_GUN]); takvim haftası değil, çünkü geçmiş bir günün sayfası da "o güne kadarki haftaya" bakar.
 * - Açılış farkı uyanık saatlerdeki en uzun telefonsuz ara: ekran dilimleri arası boşluklar, sabahın ilk el
 *   almasından önceki ve bir uyku tahminiyle kesişenler hariç; [ARA_ESIGI_DK]'dan kısaysa dünle karşılaştırma.
 * - Adım farkı dünle. İş farkı kalan planlı iş.
 * - Süren günde (bugün, gün bitmemiş) yarım günü bütün günle kıyaslamamak için yalnız aşılınca "geçti" denir.
 */
object KocanHesap {
    /** Bu kadar kısa en uzun ara, fark satırına değmez (dk). */
    const val ARA_ESIGI_DK = 30

    /** Haftalık ortalama için gereken en az gün. */
    const val HAFTA_EN_AZ_GUN = 3

    /** Arka yüzün anlamlı olması için ortalamaya giren en az gün. */
    const val ARKA_EN_AZ_GUN = 2

    fun kocanlar(gun: KulisGunu, sayfalar: KulisSayfalari): List<KocanModeli> {
        val gunler = gunHaritasi(gun, sayfalar.gecmis)
        val k = gun.kocanlar
        val o = gun.gorunum.ozet
        val kullanim = sayfalar.kaynaklar.kullanim
        return KocanTuru.entries.map { tur ->
            val (deger, payda) = when (tur) {
                KocanTuru.EKRAN -> k.ekranDk to null
                KocanTuru.ACILIS -> k.acilis to null
                KocanTuru.ADIM -> k.adim to null
                KocanTuru.IS -> {
                    val planli = k.planli?.takeIf { it > 0 }
                    if (planli != null) (o.planliBiten ?: k.biten) to planli else k.biten to null
                }
            }
            val kaynak = when (tur) {
                KocanTuru.EKRAN, KocanTuru.ACILIS -> kullanim
                KocanTuru.ADIM -> sayfalar.kaynaklar.adim
                KocanTuru.IS -> KaynakHali.ACIK
            }
            val eksik = if (deger == null) kaynak.takeIf { it != KaynakHali.ACIK } else null
            val farkYaz = { sure: (Int) -> String -> if (deger == null) null else fark(tur, deger, payda, gun, gunler, sure) }
            KocanModeli(
                tur = tur,
                deger = deger,
                payda = payda,
                ad = KocanMetni.ad(tur),
                fark = farkYaz(KocanMetni::sureBolunmez),
                eksik = eksik,
                gecmis = if (deger == null) null else gecmis(tur, gun, gunler),
                okunus = KocanMetni.okunus(tur, deger, payda, farkYaz(KocanMetni::sureUzun), eksik),
            )
        }
    }

    private fun fark(
        tur: KocanTuru,
        deger: Int,
        payda: Int?,
        gun: KulisGunu,
        gunler: Map<LocalDate, GunOzeti>,
        sure: (Int) -> String,
    ): String? {
        val dun = gunler[gun.tarih.minusDays(1)]
        return when (tur) {
            KocanTuru.EKRAN -> haftalikOrtalama(gun.tarih, gunler) { it.ekranDk }
                ?.let { KocanMetni.ekranFarki(deger, it, gun.kapanmis, sure) }
            KocanTuru.ACILIS -> {
                val h = gun.gorunum.halka
                val ara = enUzunAraDk(
                    dilimler = h.ekranDilimleri.map { it.basMs to it.bitMs },
                    uykular = h.uykular.map { it.basMs to it.bitMs },
                    baslangicMs = gun.gorunum.ozet.ilkElAlma?.toInstant()?.toEpochMilli(),
                )
                when {
                    ara != null && ara >= ARA_ESIGI_DK -> KocanMetni.araFarki(ara, sure)
                    else -> dun?.takeIf { it.tamamlandi }?.elAlma?.let { KocanMetni.acilisDunFarki(deger, it, gun.kapanmis) }
                }
            }
            KocanTuru.ADIM -> dun?.takeIf { it.tamamlandi }?.adim?.let { KocanMetni.adimFarki(deger, it, gun.kapanmis) }
            KocanTuru.IS -> {
                if (payda == null) return null
                val kalan = gun.gorunum.ozet.kalanIs ?: (payda - deger)
                KocanMetni.isFarki(kalan, gun.kapanmis)
            }
        }
    }

    /**
     * Koçanın gününden önceki 7 günün ([tarih] hariç) bitmiş ve verili günlerinin ortalaması; [HAFTA_EN_AZ_GUN]'den
     * az gün varsa `null`.
     */
    fun haftalikOrtalama(tarih: LocalDate, gunler: Map<LocalDate, GunOzeti>, f: (GunOzeti) -> Int?): Int? {
        val l = (1L..7L).mapNotNull { gunler[tarih.minusDays(it)]?.takeIf { g -> g.tamamlandi }?.let(f) }
        return if (l.size < HAFTA_EN_AZ_GUN) null else l.average().roundToInt()
    }

    /**
     * Arka yüz: koçanın gününe biten 7 günün değerleri ve bu çubuklardan bitmiş olanların ortalaması. Süren gün
     * ortalamaya girmez; o zaman "6 günlük ortalama" yazar. (Pencereyi bir gün geri kaydırıp yine 7 gün saymak, kesikli
     * çizgiyi görünen çubukların hiçbirinin ortalaması olmayan bir yere koyuyordu.)
     */
    fun gecmis(tur: KocanTuru, gun: KulisGunu, gunler: Map<LocalDate, GunOzeti>): KocanGecmisi? {
        val f = degerOkuyucu(tur)
        val degerler = (6L downTo 0L).map { gunler[gun.tarih.minusDays(it)]?.let(f) }
        val l = (0L..6L).mapNotNull { gunler[gun.tarih.minusDays(it)]?.takeIf { g -> g.tamamlandi }?.let(f) }
        if (l.size < ARKA_EN_AZ_GUN) return null
        val ort = l.average().roundToInt()
        return KocanGecmisi(
            degerler = degerler,
            ortalama = ort,
            gunSayisi = l.size,
            ortalamaSatiri = KocanMetni.ortalamaSatiri(l.size),
            ortalamaDegeri = KocanMetni.ortalamaDegeri(tur, ort),
            okunus = KocanMetni.arkaOkunus(tur, ort, l.size),
        )
    }

    /** Çubuklarda ve ortalamada sayılan değer: ekran dakikası, el alma, adım, biten iş (planlı ya da değil). */
    fun degerOkuyucu(tur: KocanTuru): (GunOzeti) -> Int? = when (tur) {
        KocanTuru.EKRAN -> { g -> g.ekranDk }
        KocanTuru.ACILIS -> { g -> g.elAlma }
        KocanTuru.ADIM -> { g -> g.adim }
        KocanTuru.IS -> { g -> g.bitenIs }
    }

    /**
     * Uyanık saatlerdeki en uzun telefonsuz ara (dk). Dilimler sıralanıp birleştirilir; ardışık iki dilim arasındaki
     * boşluk, [baslangicMs]'ten (sabahın ilk el alması) önce başlıyorsa ya da bir uykuyla kesişiyorsa sayılmaz.
     * Hiç ara yoksa `null`.
     */
    fun enUzunAraDk(dilimler: List<Pair<Long, Long>>, uykular: List<Pair<Long, Long>>, baslangicMs: Long?): Int? {
        if (dilimler.size < 2) return null
        val birlesik = ArrayList<LongArray>()
        for ((b, s) in dilimler.sortedBy { it.first }) {
            val son = birlesik.lastOrNull()
            if (son != null && b <= son[1]) son[1] = maxOf(son[1], s) else birlesik += longArrayOf(b, s)
        }
        var enUzun: Long? = null
        for (i in 1 until birlesik.size) {
            val bas = birlesik[i - 1][1]
            val bit = birlesik[i][0]
            if (baslangicMs != null && bas < baslangicMs) continue
            if (uykular.any { (ub, us) -> ub < bit && us > bas }) continue
            val ms = bit - bas
            if (enUzun == null || ms > enUzun) enUzun = ms
        }
        return enUzun?.let { (it / 60_000).toInt() }
    }

    /** Geçmiş günler tarihe göre; koçanın günü kendi görünümünden (en taze sayılar). */
    private fun gunHaritasi(gun: KulisGunu, gecmis: List<GunOzeti>): Map<LocalDate, GunOzeti> =
        gecmis.associateBy { it.tarih } + (gun.tarih to gun.gorunum.ozet)
}
