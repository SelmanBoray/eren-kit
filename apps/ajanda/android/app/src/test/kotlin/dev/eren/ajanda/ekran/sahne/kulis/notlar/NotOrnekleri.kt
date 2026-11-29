package dev.eren.ajanda.ekran.sahne.kulis.notlar

import dev.eren.ajanda.gozlem.GunOzeti
import dev.eren.ajanda.gozlem.Icgoru
import dev.eren.ajanda.gozlem.IcgoruDurumu
import dev.eren.ajanda.gozlem.IcgoruGucu
import dev.eren.ajanda.gozlem.IcgoruKarsilastirmasi
import dev.eren.ajanda.gozlem.Icgoruler
import dev.eren.ajanda.gozlem.Ogrenme
import dev.eren.ajanda.gozlem.SaatliFark
import dev.eren.ajanda.gozlem.ozet
import java.time.LocalDate

/**
 * Suflörün notları testlerinin örnek içgörüleri. Notlar elle yazılmaz: her tür için uydurma günler kurulur ve notu
 * motor ([Icgoruler.hesapla]) çıkarır; cümle, çubuklar ve sayılı söyleyiş motorun verdiğidir. Böylece testler ve
 * görüntüler motorla birlikte değişir (motorun on türü: [HEPSI]).
 */
object NotOrnekleri {
    private val ILK_GUN: LocalDate = LocalDate.of(2026, 2, 1)

    private fun gunler(n: Int, kur: (Int, LocalDate) -> GunOzeti): List<GunOzeti> = (0 until n).map { kur(it, ILK_GUN.plusDays(it.toLong())) }

    /** [gunler]'den motorun çıkardığı [anahtar] türündeki not; çıkmıyorsa örnek veri motorla uyuşmuyor demektir. */
    private fun motordan(anahtar: String, gunler: List<GunOzeti>): Icgoru {
        val d = Icgoruler.hesapla(gunler)
        return d.icgoruler.firstOrNull { it.anahtar == anahtar }
            ?: error("Motor '$anahtar' notunu çıkarmadı: ${d.metin} ${d.icgoruler.map { it.anahtar }}")
    }

    /** Geç açılan günlerde 5–6, erken açılanlarda 1–2 iş. */
    val ILK: Icgoru by lazy {
        motordan(
            "ilk_el_alma__biten",
            gunler(30) { i, t ->
                val gec = i % 2 == 0
                ozet(t, ilkElAlma = if (gec) "08:${10 + i % 20}" else "06:${30 + i % 20}", bitenIs = if (gec) 5 + i % 3 % 2 else 1 + i % 3 % 2)
            },
        )
    }

    /** Uzun uykulu günlerde 4–5, kısa uykulularda 2–3 iş. */
    val UYKU: Icgoru by lazy {
        motordan("uyku__biten", gunler(28) { i, t -> ozet(t, uykuDk = if (i % 2 == 0) 490 + i % 4 * 5 else 380 + i % 4 * 5, bitenIs = if (i % 2 == 0) 4 + i % 3 % 2 else 2 + i % 3 % 2) })
    }

    /** Telefonsuz araların uzun olduğu günlerde daha çok iş. */
    val ODAK: Icgoru by lazy {
        motordan("odak__biten", gunler(26) { i, t -> ozet(t, odakDk = if (i % 2 == 0) 210 + i % 5 * 6 else 75 + i % 5 * 6, bitenIs = if (i % 2 == 0) 5 + i % 3 % 2 else 2 + i % 3 % 2) })
    }

    /** Gece geç bırakılan günün ertesinde az iş: cümle erken geceyi anar, üstteki çubuk o. */
    val GECE: Icgoru by lazy {
        motordan(
            "gece__ertesi_biten",
            gunler(30) { i, t -> ozet(t, bitenIs = if ((i - 1) % 2 == 0) 1 + i % 3 % 2 else 4 + i % 3 % 2, sonKullanimDk = if (i % 2 == 0) 25 * 60 + 30 else 23 * 60) },
        )
    }

    /** Hareketli günlerin gecesinde uzun uyku (uyku ertesi sabahın özetinde). */
    val ADIM: Icgoru by lazy {
        motordan(
            "adim__uyku",
            gunler(30) { i, t -> ozet(t, adim = if (i % 2 == 0) 12_000 + i * 10 else 3_000 + i * 10, uykuDk = if ((i - 1) % 2 == 0) 480 + i % 4 * 5 else 375 + i % 4 * 5) },
        )
    }

    /** Yürünen günlerde akşam ekranı kısa: cümle hep yürünen günü anar, üstteki çubuk küçük olan. */
    val AKSAM: Icgoru by lazy {
        motordan(
            "adim__aksam_ekran",
            gunler(30) { i, t -> ozet(t, adim = if (i % 2 == 0) 12_000 + i * 10 else 3_000 + i * 10, aksamEkranDk = if (i % 2 == 0) 60 + i % 4 else 120 + i % 4) },
        )
    }

    /** Hafta sonu 5 saat, hafta içi 3 saat ekran. */
    val HAFTA_SONU: Icgoru by lazy {
        motordan("hafta_sonu__ekran", gunler(42) { i, t -> ozet(t, ekranDk = if (t.dayOfWeek.value >= 6) 300 + i % 3 else 180 + i % 3) })
    }

    /** Günde iki bitiş: biri hep öğleden sonra üç saatlik bir aralıkta. Betimleme: çubuk yok. */
    val VERIMLI: Icgoru by lazy {
        motordan("verimli_saat", gunler(20) { i, t -> ozet(t, bitenIs = 2, bitisDakikalari = listOf(14 * 60 + (i * 37) % 170, 8 * 60 + (i * 53) % 600)) })
    }

    /** Sabahki saatli işler vaktinde, öğleden sonrakiler yarım saat geç. Betimleme: çubuk yok. */
    val SAPMA: Icgoru by lazy {
        motordan(
            "plan_sapmasi",
            gunler(20) { i, t -> ozet(t, saatliFarklar = listOf(SaatliFark(9 * 60, (i % 5) - 2), SaatliFark(15 * 60, 30 + (i % 7) * 2))) },
        )
    }

    /** Telefon her gece 23:10–23:30 arasında bırakılıyor. Betimleme: çubuk yok. */
    val KAPANIS: Icgoru by lazy {
        motordan("kapanis_saati", gunler(20) { i, t -> ozet(t, sonKullanimDk = 23 * 60 + 10 + (i % 5) * 5) })
    }

    /** Motorun bütün not türleri, adaylarının sırasıyla. */
    val HEPSI: List<Icgoru> by lazy { listOf(ILK, UYKU, ODAK, GECE, ADIM, AKSAM, HAFTA_SONU, VERIMLI, SAPMA, KAPANIS) }

    /** Elle kurulan not (motorun vermeyeceği kenar durumlar için): çubuksuz ve söyleyişsiz olabilir. */
    fun elle(
        anahtar: String,
        metin: String,
        gun: Int = 18,
        karsilastirma: IcgoruKarsilastirmasi? = null,
        ayrinti: String? = null,
    ) = Icgoru(
        anahtar = anahtar,
        baslik = anahtar,
        metin = metin,
        dayanak = "$gun güne dayanıyor.",
        gunSayisi = gun,
        yuksekGrup = gun / 2,
        dusukGrup = gun - gun / 2,
        yuksekOrtalama = 1.0,
        dusukOrtalama = 0.0,
        p = 0.01,
        etki = 0.9,
        guc = IcgoruGucu.BELIRGIN,
        karsilastirma = karsilastirma,
        ayrinti = ayrinti,
    )

    /** Bölümün tanımadığı bir tür ve çok uzun bir cümle (çubuksuz): yerleşim sınaması. */
    val UZUN = elle(
        "bilinmeyen__uzun",
        "Öğleden sonra takvimine en az iki toplantı düşen ve akşam yürüyüşe çıktığın günlerde, ertesi sabah telefonu " +
            "ilk kez eline aldığın saat ortalama kırk dakika gecikiyor; bu, son üç haftanın neredeyse her perşembesinde " +
            "aynı biçimde tekrarlandı ve suflörün defterinde artık ayrı bir sayfası var.",
        gun = 23,
    )

    fun durum(vararg notlar: Icgoru) = IcgoruDurumu(null, notlar.toList(), emptyList(), "")

    val OGRENIYOR = IcgoruDurumu(Ogrenme(9, 14), emptyList(), emptyList(), "")
}
