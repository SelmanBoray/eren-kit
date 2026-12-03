package dev.eren.ajanda.gozlem

import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.roundToInt

// =================================================================================================================
// Hafta
// =================================================================================================================

/**
 * Bir haftanın sayıları. Ortalamalar yalnız bitmiş ve o kaynağın verisi olan günlerden; toplamlar (biten iş,
 * erteleme) bugünü de katar. Medyanlar (ilk el alma, son kullanım) gece yarısından dakika.
 */
data class HaftaSayilari(
    /** En az bir kaynaktan verisi olan gün sayısı. */
    val veriliGun: Int,
    val ekranDk: Int?,
    val adim: Int?,
    val uykuDk: Int?,
    val odakDk: Int?,
    val elAlma: Int?,
    val bitenIs: Int?,
    val planliIs: Int?,
    /** Saatli biten işlerin zamanında bitenlere oranı (0..1). */
    val zamanindaOrani: Double?,
    val erteleme: Int?,
    val ilkElAlmaDk: Int?,
    val sonKullanimDk: Int?,
    /** Saatli işlerden planlanan saatin ±15 dk içinde bitenlerin oranı (0..1); saatli iş yoksa `null`. */
    val planTutmaOrani: Double? = null,
    /** Saatli planlı iş sayısı (plan tutma oranının paydası). */
    val saatliIs: Int? = null,
    /** Biten tarihsiz işler. */
    val tarihsizBiten: Int? = null,
    /** PC başında ortalama dakika (bitmiş ve PC'den bilinen günler; `GunOzeti.pc`); PC çalışmıyorsa `null`. */
    val pcDk: Int? = null,
)

/** Haftaya kendiliğinden verilen ad ve kısa gerekçesi. [anahtar] arayüzün simge/renk seçimi içindir (değişmez). */
data class HaftaAdi(val anahtar: String, val ad: String, val neden: String)

/** Pazartesi-Pazar haftası. [gunler] yedi gündür; gelecek günlerin [GunOzeti.bos]'u doğrudur. */
data class HaftaGorunumu(
    val baslangic: LocalDate,
    val bitis: LocalDate,
    val gunler: List<GunOzeti>,
    val sayilar: HaftaSayilari,
    val onceki: HaftaSayilari?,
    val ad: HaftaAdi,
    /** En çok iş biten gün (eşitlikte erken olan); iş yoksa `null`. */
    val enVerimliGun: LocalDate?,
    /** En çok adım atılan gün. */
    val enHareketliGun: LocalDate?,
)

object Hafta {
    fun baslangic(gun: LocalDate): LocalDate = gun.with(DayOfWeek.MONDAY)

    fun sayilar(gunler: List<GunOzeti>): HaftaSayilari {
        val biten = gunler.filter { it.tamamlandi }
        fun ort(f: (GunOzeti) -> Int?): Int? = biten.mapNotNull(f).takeIf { it.isNotEmpty() }?.average()?.roundToInt()
        fun top(f: (GunOzeti) -> Int?): Int? = gunler.mapNotNull(f).takeIf { it.isNotEmpty() }?.sum()
        val zamaninda = gunler.mapNotNull { it.zamanindaBiten }.sum()
        val saatli = zamaninda + gunler.mapNotNull { it.gecBiten }.sum()
        val saatliIs = top { it.saatliIs }
        val vaktinde = gunler.mapNotNull { it.vaktindeBiten }.sum()
        return HaftaSayilari(
            planTutmaOrani = saatliIs?.takeIf { it > 0 }?.let { vaktinde.toDouble() / it },
            saatliIs = saatliIs,
            tarihsizBiten = top { it.tarihsizBiten },
            veriliGun = gunler.count { !it.bos },
            ekranDk = ort { it.ekranDk },
            adim = ort { it.adim },
            uykuDk = ort { it.uykuDk },
            odakDk = ort { it.odakDk },
            elAlma = ort { it.elAlma },
            bitenIs = top { it.bitenIs },
            planliIs = top { it.planliIs },
            zamanindaOrani = if (saatli > 0) zamaninda.toDouble() / saatli else null,
            erteleme = top { it.erteleme },
            ilkElAlmaDk = medyan(biten.mapNotNull { it.ilkElAlmaDk }),
            sonKullanimDk = medyan(biten.mapNotNull { it.sonKullanimDk }),
            pcDk = ort { it.pc?.dk },
        )
    }

    private fun medyan(l: List<Int>): Int? {
        if (l.isEmpty()) return null
        val s = l.sorted()
        return if (s.size % 2 == 1) s[s.size / 2] else ((s[s.size / 2 - 1] + s[s.size / 2]) / 2.0).roundToInt()
    }

    /**
     * Haftanın adı (KULIS.md §10.8): tablodaki ilk tutan kural. Kişisel taban son [TABAN_HAFTA] haftadan, en az üç
     * verili günü olan haftalarla; en az [GECMIS_EN_AZ] böyle hafta yoksa tabana dayanan kurallar (yürüyüş, sessiz
     * sabah, sakin sezon) sınanmaz. [HaftaAdi.neden] afişin alt satırıdır.
     * @param gecmis önceki haftaların sayıları, **yeniden eskiye**.
     * @param baslangic haftanın pazartesisi (varsayılan adın "{ay}'ın {n}. Haftası" için); yoksa "Haftanın Oyunu".
     * @param ertelenenDonen önceki haftalarda ertelenmiş olup bu hafta biten iş sayısı.
     */
    fun ad(s: HaftaSayilari, gecmis: List<HaftaSayilari>, baslangic: LocalDate? = null, ertelenenDonen: Int = 0): HaftaAdi {
        val taban = gecmis.take(TABAN_HAFTA).filter { it.veriliGun >= 3 }.takeIf { it.size >= GECMIS_EN_AZ }
        fun tabanOrt(f: (HaftaSayilari) -> Double?): Double? = taban?.mapNotNull(f)?.takeIf { it.size >= GECMIS_EN_AZ }?.average()
        val yeterli = s.veriliGun >= 3
        if (ertelenenDonen >= 3) {
            return HaftaAdi("ertelenenler", "Ertelenenlerin Dönüşü", "Bekleyenler sonunda sahneye çıktı.")
        }
        if (s.planTutmaOrani != null && (s.saatliIs ?: 0) >= 5 && s.planTutmaOrani >= 0.8) {
            return HaftaAdi("dakik", "Dakik Kumpanya", "Perde her gün vaktinde açıldı.")
        }
        val tabanAdim = tabanOrt { it.adim?.toDouble() }
        if (yeterli && s.adim != null && tabanAdim != null && tabanAdim > 0 && s.adim >= 1.3 * tabanAdim) {
            return HaftaAdi("yuruyus", "Yedi Günlük Yürüyüş", "Günde ortalama ${TurkceMetin.sayi(s.adim)} adım.")
        }
        val tabanIlk = tabanOrt { it.ilkElAlmaDk?.toDouble() }
        if (yeterli && s.ilkElAlmaDk != null && tabanIlk != null && s.ilkElAlmaDk >= tabanIlk + 45) {
            return HaftaAdi("sessiz_sabah", "Sessiz Sabahlar", "Telefona sabahları genelde ${saatMetni(yuvarla(s.ilkElAlmaDk))} civarı dokundun.")
        }
        if (s.sonKullanimDk != null && s.sonKullanimDk >= 24 * 60 + 30) {
            return HaftaAdi("gece", "Gece Kuşunun Haftası", "Işıklar genelde ${saatMetni(yuvarla(s.sonKullanimDk))} civarı söndü.")
        }
        if ((s.tarihsizBiten ?: 0) >= 4) {
            return HaftaAdi("temizlik", "Büyük Temizlik", "Tarihsizlerden ${TurkceMetin.yaziyla(s.tarihsizBiten!!)} iş bitti.")
        }
        val tabanBiten = tabanOrt { h -> h.bitenIs?.let { it.toDouble() / maxOf(1, h.veriliGun) } }
        if (yeterli && s.bitenIs != null && tabanBiten != null && tabanBiten > 0 && s.bitenIs.toDouble() / s.veriliGun <= 0.6 * tabanBiten) {
            return HaftaAdi("sakin", "Sakin Sezon", "Her sezon gürültülü olmaz.")
        }
        if (gecmis.none { it.veriliGun > 0 }) {
            return HaftaAdi("ilk_perde", "İlk Perde", "Kulis seni tanımaya başladı.")
        }
        return HaftaAdi("ay_haftasi", baslangic?.let { ayHaftasi(it) } ?: "Haftanın Oyunu", "Kulisin defterinden bir hafta.")
    }

    /** "Kasım'ın 4. Haftası": haftanın perşembesinin ayı ve o ayın kaçıncı haftası olduğu (ISO kuralı). */
    fun ayHaftasi(baslangic: LocalDate): String {
        val persembe = baslangic(baslangic).plusDays(3)
        return "${TurkceMetin.tamlayan(TurkceMetin.ayAdi(persembe))} ${(persembe.dayOfMonth - 1) / 7 + 1}. Haftası"
    }

    /** Kişisel taban için en az bu kadar önceki hafta (son [TABAN_HAFTA] içinden). */
    const val GECMIS_EN_AZ = 2

    /** §10.8 "4 haftalık ortalama". */
    const val TABAN_HAFTA = 4

    private fun yuvarla(dk: Int): Int = ((dk + 7) / 15) * 15

    private fun saatMetni(dk: Int): String {
        val g = ((dk % 1440) + 1440) % 1440
        return TurkceMetin.saatSoz(java.time.LocalTime.of(g / 60, g % 60))
    }
}

// =================================================================================================================
// Rekorlar
// =================================================================================================================

enum class RekorTuru(val ad: String) {
    EN_COK_ADIM("En çok adım"),
    EN_UZUN_ODAK("En uzun telefonsuz ara"),
    EN_COK_BITEN("En çok biten iş"),
    EN_AZ_EKRAN("En az ekran süresi"),
    EN_UZUN_UYKU("En uzun uyku"),
    EN_GEC_ILK_EL_ALMA("Telefonu sabah en geç eline alış"),
}

/**
 * Kişisel rekor. [deger] türün biriminde (adım, dakika, iş; ilk el almada gece yarısından dakika). [yeni]: son yedi
 * günde kırıldı (en az [Rekorlar.YENI_ICIN_GUN] günlük geçmişte; ilk günlerde her şey rekor olmasın diye).
 */
data class Rekor(val tur: RekorTuru, val deger: Int, val tarih: LocalDate, val metin: String, val gunSayisi: Int, val yeni: Boolean)

object Rekorlar {
    /** Bir türde rekor sayılması için o türden verili en az gün. */
    const val EN_AZ_GUN = 7
    const val YENI_ICIN_GUN = 14

    /**
     * Rekorlar bitmiş günlerden kurulur (en az [EN_AZ_GUN] verili gün). Süren gün yalnız değeri artık geri
     * düşemeyecek türlerde sayılır ve önceki rekoru aşarsa (eşitlik eski günde kalır) rekor o gün kırılmış olur
     * (§5.9 "bugün kırılan rekor"): adım, biten iş ve en uzun telefonsuz ara gün boyunca yalnız artar; bu sabahın
     * uykusu (sürmüyorsa) ve sabahın ilk dokunuşu kesinleşmiştir. En az ekran günü gün bitmeden bilinmez.
     */
    // Rekor yalnız gözlenenden kurulur: kaynağın kapalı kaldığı dönem gün kapsamına girmez (en az ekran, en uzun
    // telefonsuz ara), "en çok biten iş" motorun bitişini gördüğü işleri, "en çok adım" günü belli olan adımları sayar.
    fun hesapla(gunler: List<GunOzeti>, bugun: LocalDate): List<Rekor> {
        val biten = gunler.filter { it.tamamlandi }
        val suren = gunler.firstOrNull { !it.tamamlandi && it.tarih == bugun && !it.bos }
        val sonuc = ArrayList<Rekor>()
        fun rekor(tur: RekorTuru, en: Boolean, bugunSayilir: Boolean, deger: (GunOzeti) -> Int?, metin: (Int) -> String) {
            val adaylar = biten.mapNotNull { g -> deger(g)?.let { g.tarih to it } }
            if (adaylar.size < EN_AZ_GUN) return
            var secilen = adaylar.sortedBy { it.first }.let { l -> if (en) l.maxBy { it.second } else l.minBy { it.second } }
            // maxBy/minBy ilk eşiti döndürür: eşitlikte erken tarih rekoru tutar.
            var gunSayisi = adaylar.size
            if (bugunSayilir && suren != null) deger(suren)?.let { d ->
                gunSayisi++
                if (if (en) d > secilen.second else d < secilen.second) secilen = suren.tarih to d
            }
            sonuc.add(
                Rekor(
                    tur, secilen.second, secilen.first, metin(secilen.second), gunSayisi,
                    yeni = adaylar.size >= YENI_ICIN_GUN && !secilen.first.isBefore(bugun.minusDays(6)),
                ),
            )
        }
        // Adım: gün sınırını aşan uzun okuma aralığından gelen payı büyük olan gün rekor adayı değildir (o adımlar
        // komşu güne ait olabilir).
        rekor(RekorTuru.EN_COK_ADIM, true, true, { it.adimGuvenilir?.takeIf { a -> a > 0 && (it.kapsam[Kaynak.ADIM] ?: 0.0) > 0.5 } }) { "${TurkceMetin.sayi(it)} adım" }
        rekor(RekorTuru.EN_UZUN_ODAK, true, true, { it.enUzunOdakDk?.takeIf { d -> d > 0 } }) { TurkceMetin.sure(it) }
        // Biten iş: yalnız motorun bitişini gördüğü işler (kaydın halinden kestirilen eski bitişler rekor kırmaz).
        rekor(RekorTuru.EN_COK_BITEN, true, true, { (it.gozlenenBiten ?: it.bitenIs)?.takeIf { b -> b > 0 } }) { "${TurkceMetin.sayi(it)} iş" }
        rekor(RekorTuru.EN_AZ_EKRAN, false, false, { it.ekranDk?.takeIf { _ -> (it.kapsam[Kaynak.EKRAN] ?: 0.0) >= 0.95 } }) { TurkceMetin.sure(it) }
        rekor(RekorTuru.EN_UZUN_UYKU, true, true, { it.uyku?.takeIf { u -> u.guven != Guven.DUSUK && !u.suruyor }?.sureDk }) { TurkceMetin.sure(it) }
        rekor(RekorTuru.EN_GEC_ILK_EL_ALMA, true, true, { it.ilkElAlmaDk?.takeIf { d -> d <= 12 * 60 } }) {
            TurkceMetin.saat(java.time.LocalTime.of(it / 60, it % 60))
        }
        return sonuc
    }
}

// =================================================================================================================
// Seriler
// =================================================================================================================

enum class SeriTuru(val ad: String, val kural: String) {
    ADIM("Adım serisi", "Günde en az 8.000 adım"),
    IS("Bitirme serisi", "Her gün en az bir iş bitir"),
    PLAN("Plan serisi", "Günün saatli işlerinin hepsi planlanan saatin 15 dakika içinde bitsin (saatli işi olmayan gün seriyi bozmaz)"),
    ODAK("Odak serisi", "Günde en az bir saat telefonsuz ara"),
    EKRAN("Ölçülü ekran serisi", "Günde en çok 3 saat ekran"),
}

/**
 * Seri. [guncel]: dünden geriye kesintisiz gün sayısı, bugün kural şimdiden sağlandıysa bugün de dahil
 * ([bugunSaglandi]). Verisi olmayan gün seriyi bozar (bilinmeyeni başarı saymayız); [SeriTuru.PLAN]'da planı olmayan
 * gün nötrdür.
 */
data class Seri(val tur: SeriTuru, val guncel: Int, val enUzun: Int, val bugunSaglandi: Boolean, val enUzunBitis: LocalDate?)

object Seriler {
    const val ADIM_HEDEFI = 8000
    const val ODAK_HEDEFI_DK = 60
    const val EKRAN_SINIRI_DK = 180

    private enum class Hal { SAGLADI, KACIRDI, NOTR }

    private fun hal(t: SeriTuru, g: GunOzeti): Hal = when (t) {
        // Komşu güne ait olabilecek adımlar ([GunOzeti.adimBelirsiz]) hedefe sayılmaz: bilinmeyeni başarı saymayız.
        SeriTuru.ADIM -> if ((g.adim ?: -1) - (g.adimBelirsiz ?: 0) >= ADIM_HEDEFI) Hal.SAGLADI else Hal.KACIRDI
        // Yalnız motorun bitişini gördüğü işler: izlemeye başlamadan önceki günlerin kestirilen bitişleri seri kurmaz.
        SeriTuru.IS -> if ((g.gozlenenBiten ?: g.bitenIs ?: 0) >= 1) Hal.SAGLADI else Hal.KACIRDI
        // §5.9 plan tutma serisi: saatli işlerin hepsi ±15 dk içinde.
        SeriTuru.PLAN -> when {
            g.saatliIs == null -> Hal.KACIRDI
            g.saatliIs == 0 -> Hal.NOTR
            g.vaktindeBiten == g.saatliIs -> Hal.SAGLADI
            else -> Hal.KACIRDI
        }
        SeriTuru.ODAK -> if ((g.enUzunOdakDk ?: -1) >= ODAK_HEDEFI_DK) Hal.SAGLADI else Hal.KACIRDI
        SeriTuru.EKRAN -> {
            val e = g.ekranDk
            if (e != null && (g.kapsam[Kaynak.EKRAN] ?: 0.0) >= 0.9 && e <= EKRAN_SINIRI_DK) Hal.SAGLADI else Hal.KACIRDI
        }
    }

    /**
     * @param gunler geçmiş günlerin özetleri (sıra önemsiz; eksik gün kaçırılmış sayılır), bugün dahil olabilir.
     */
    fun hesapla(gunler: List<GunOzeti>, bugun: LocalDate): List<Seri> {
        val tarihle = gunler.associateBy { it.tarih }
        val ilk = gunler.minOfOrNull { it.tarih } ?: return SeriTuru.entries.map { Seri(it, 0, 0, false, null) }
        return SeriTuru.entries.map { t ->
            var guncel = 0
            var enUzun = 0
            var enUzunBitis: LocalDate? = null
            var g = ilk
            while (g.isBefore(bugun)) {
                when (tarihle[g]?.let { hal(t, it) } ?: Hal.KACIRDI) {
                    Hal.SAGLADI -> {
                        guncel++
                        if (guncel > enUzun) {
                            enUzun = guncel
                            enUzunBitis = g
                        }
                    }
                    Hal.KACIRDI -> guncel = 0
                    Hal.NOTR -> {}
                }
                g = g.plusDays(1)
            }
            // Ekran sınırı gün bitmeden sağlanmış sayılmaz (akşam aşılabilir).
            val bugunOzet = tarihle[bugun]
            val bugunSaglandi = bugunOzet != null && t != SeriTuru.EKRAN && hal(t, bugunOzet) == Hal.SAGLADI
            if (bugunSaglandi) {
                guncel++
                if (guncel > enUzun) {
                    enUzun = guncel
                    enUzunBitis = bugun
                }
            }
            Seri(t, guncel, enUzun, bugunSaglandi, enUzunBitis)
        }
    }
}
