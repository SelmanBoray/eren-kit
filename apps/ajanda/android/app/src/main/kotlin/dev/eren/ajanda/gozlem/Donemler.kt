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
        return HaftaSayilari(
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
        )
    }

    private fun medyan(l: List<Int>): Int? {
        if (l.isEmpty()) return null
        val s = l.sorted()
        return if (s.size % 2 == 1) s[s.size / 2] else ((s[s.size / 2 - 1] + s[s.size / 2]) / 2.0).roundToInt()
    }

    /**
     * Haftanın adı: haftanın en belirgin yanı. Geçmiş en az [GECMIS_EN_AZ] haftaysa kişinin kendi ortalamasına göre
     * (%20 üstü), değilse genel eşiklere göre seçilir. Üç günden az veri varsa "Tanışma haftası".
     * @param gecmis önceki haftaların sayıları (yeniden eskiye ya da tersi; sıra önemsiz).
     */
    fun ad(s: HaftaSayilari, gecmis: List<HaftaSayilari>): HaftaAdi {
        if (s.veriliGun < 3) return HaftaAdi("tanisma", "Tanışma haftası", "Bu hafta için henüz az veri var; seni tanımaya devam ediyorum.")
        val taban = gecmis.filter { it.veriliGun >= 3 }.takeIf { it.size >= GECMIS_EN_AZ }
        data class Aday(val skor: Double, val ad: HaftaAdi)
        val adaylar = ArrayList<Aday>()
        fun oran(deger: Int?, genel: Double, kisisel: (HaftaSayilari) -> Int?): Double? {
            deger ?: return null
            val t = taban?.mapNotNull(kisisel)?.takeIf { it.isNotEmpty() }?.average()
            val esik = if (t != null && t > 0) t * 1.2 else genel
            return deger / esik
        }
        oran(s.adim, 9000.0) { it.adim }?.let {
            adaylar.add(Aday(it, HaftaAdi("hareket", "Hareketli hafta", "Günde ortalama ${TurkceMetin.sayi(s.adim!!)} adım.")))
        }
        oran(s.odakDk, 150.0) { it.odakDk }?.let {
            adaylar.add(Aday(it, HaftaAdi("odak", "Odak haftası", "Günde ortalama ${TurkceMetin.sure(s.odakDk!!)} telefonsuz ara.")))
        }
        val gunlukBiten = s.bitenIs?.let { it.toDouble() / maxOf(1, s.veriliGun) }
        if (gunlukBiten != null) {
            val t = taban?.mapNotNull { h -> h.bitenIs?.let { it.toDouble() / maxOf(1, h.veriliGun) } }?.takeIf { it.isNotEmpty() }?.average()
            val esik = if (t != null && t > 0) t * 1.2 else 2.5
            adaylar.add(Aday(gunlukBiten / esik, HaftaAdi("bitirme", "Bitirme haftası", "Bu hafta ${TurkceMetin.sayi(s.bitenIs!!)} iş bitti.")))
        }
        if (s.zamanindaOrani != null && (s.planliIs ?: 0) >= 5) {
            adaylar.add(Aday(s.zamanindaOrani / 0.85, HaftaAdi("dakik", "Dakik hafta", "Saatli işlerin %${TurkceMetin.sayiyi((s.zamanindaOrani * 100).roundToInt().toLong())} zamanında bitti.")))
        }
        oran(s.uykuDk, 480.0) { it.uykuDk }?.let {
            adaylar.add(Aday(it, HaftaAdi("uyku", "Uykucu hafta", "Gecede ortalama ${TurkceMetin.sure(s.uykuDk!!)} uyku.")))
        }
        oran(s.ekranDk, 300.0) { it.ekranDk }?.let {
            adaylar.add(Aday(it, HaftaAdi("ekran", "Ekran haftası", "Günde ortalama ${TurkceMetin.sure(s.ekranDk!!)} ekran.")))
        }
        s.sonKullanimDk?.let { d ->
            val t = taban?.mapNotNull { it.sonKullanimDk }?.takeIf { it.isNotEmpty() }?.average()
            val esik = t?.plus(45) ?: (24 * 60 + 30.0)
            if (d >= esik) adaylar.add(Aday(1.2 + (d - esik) / 120.0, HaftaAdi("gece", "Gece kuşu haftası", "Telefonu genelde ${saatMetni(d)} sularında bıraktın.")))
        }
        s.ilkElAlmaDk?.let { d ->
            val t = taban?.mapNotNull { it.ilkElAlmaDk }?.takeIf { it.isNotEmpty() }?.average()
            val esik = t?.minus(45) ?: (6 * 60 + 30.0)
            if (d <= esik) adaylar.add(Aday(1.2 + (esik - d) / 120.0, HaftaAdi("erkenci", "Erkenci hafta", "Güne genelde ${saatMetni(d)} sularında başladın.")))
        }
        (s.erteleme ?: 0).let { e ->
            if (e >= 6) adaylar.add(Aday(e / 6.0 * 0.9, HaftaAdi("kaydirma", "Kaydırma haftası", "Bu hafta $e iş başka bir zamana kaydı.")))
        }
        if ((s.ekranDk ?: Int.MAX_VALUE) <= 120 && (s.bitenIs ?: 0) <= 3) {
            adaylar.add(Aday(1.15, HaftaAdi("sakin", "Sakin hafta", "Ekran da ajanda da sessizdi.")))
        }
        val en = adaylar.filter { it.skor >= 1.0 }.maxByOrNull { it.skor }
        return en?.ad ?: HaftaAdi("dengeli", "Dengeli hafta", "Hiçbir yanı öne çıkmadı; olağan bir hafta.")
    }

    const val GECMIS_EN_AZ = 3

    private fun saatMetni(dk: Int): String {
        val g = ((dk % 1440) + 1440) % 1440
        return TurkceMetin.saat(java.time.LocalTime.of(g / 60, g % 60))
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

    fun hesapla(gunler: List<GunOzeti>, bugun: LocalDate): List<Rekor> {
        val biten = gunler.filter { it.tamamlandi }
        val sonuc = ArrayList<Rekor>()
        fun rekor(tur: RekorTuru, en: Boolean, deger: (GunOzeti) -> Int?, metin: (Int) -> String) {
            val adaylar = biten.mapNotNull { g -> deger(g)?.let { g.tarih to it } }
            if (adaylar.size < EN_AZ_GUN) return
            val secilen = adaylar.sortedBy { it.first }.let { l -> if (en) l.maxBy { it.second } else l.minBy { it.second } }
            // maxBy/minBy ilk eşiti döndürür: eşitlikte erken tarih rekoru tutar.
            sonuc.add(
                Rekor(
                    tur, secilen.second, secilen.first, metin(secilen.second), adaylar.size,
                    yeni = adaylar.size >= YENI_ICIN_GUN && !secilen.first.isBefore(bugun.minusDays(6)),
                ),
            )
        }
        rekor(RekorTuru.EN_COK_ADIM, true, { it.adim?.takeIf { a -> a > 0 && (it.kapsam[Kaynak.ADIM] ?: 0.0) > 0.5 } }) { "${TurkceMetin.sayi(it)} adım" }
        rekor(RekorTuru.EN_UZUN_ODAK, true, { it.enUzunOdakDk?.takeIf { d -> d > 0 } }) { TurkceMetin.sure(it) }
        rekor(RekorTuru.EN_COK_BITEN, true, { it.bitenIs?.takeIf { b -> b > 0 } }) { "${TurkceMetin.sayi(it)} iş" }
        rekor(RekorTuru.EN_AZ_EKRAN, false, { it.ekranDk?.takeIf { _ -> (it.kapsam[Kaynak.EKRAN] ?: 0.0) >= 0.95 } }) { TurkceMetin.sure(it) }
        rekor(RekorTuru.EN_UZUN_UYKU, true, { it.uyku?.takeIf { u -> u.guven != Guven.DUSUK }?.sureDk }) { TurkceMetin.sure(it) }
        rekor(RekorTuru.EN_GEC_ILK_EL_ALMA, true, { it.ilkElAlmaDk?.takeIf { d -> d <= 12 * 60 } }) {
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
    PLAN("Plan serisi", "Günün planlı işlerinin hepsini bitir (planı olmayan gün seriyi bozmaz)"),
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
        SeriTuru.ADIM -> if ((g.adim ?: -1) >= ADIM_HEDEFI) Hal.SAGLADI else Hal.KACIRDI
        SeriTuru.IS -> if ((g.bitenIs ?: 0) >= 1) Hal.SAGLADI else Hal.KACIRDI
        SeriTuru.PLAN -> when {
            g.planliIs == null -> Hal.KACIRDI
            g.planliIs == 0 -> Hal.NOTR
            g.kalanIs == 0 -> Hal.SAGLADI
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
