package dev.eren.ajanda.ekran.sahne.kulis.rekor

import dev.eren.ajanda.ekran.sahne.kulis.KulisEsleyici
import dev.eren.ajanda.ekran.sahne.kulis.KulisHali
import dev.eren.ajanda.ekran.sahne.kulis.KulisSayfalari
import dev.eren.ajanda.ekran.sahne.kulis.KulisYuvaBaglami
import dev.eren.ajanda.ekran.sahne.kulis.MotorKulisKaynagi
import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekSenaryo
import dev.eren.ajanda.gozlem.Rekor
import dev.eren.ajanda.gozlem.RekorTuru
import dev.eren.ajanda.gozlem.Seri
import dev.eren.ajanda.gozlem.SeriTuru
import java.time.LocalDate

/**
 * Rekor bölümünün örnek verisi: saat Perşembe 12 Mart 2026 21:30 (OrnekGozlem). Bugün kırılan adım rekoru taze
 * (motor süren günü de sayar); dünün telefonsuz ara rekoru yeni ama taze değil (dün kırıldı, dün belliydi).
 */
object RekorOrnekleri {
    val bugun: LocalDate = OrnekGozlem.VARSAYILAN_SIMDI.toLocalDate()
    val dun: LocalDate = bugun.minusDays(1)

    val bugununAdimi = Rekor(RekorTuru.EN_COK_ADIM, 14_210, bugun, "14.210 adım", 30, yeni = true)
    val dununArasi = Rekor(RekorTuru.EN_UZUN_ODAK, 160, dun, "", 30, yeni = true)

    fun rekorlar(): List<Rekor> = listOf(
        bugununAdimi,
        Rekor(RekorTuru.EN_UZUN_UYKU, 522, bugun.minusDays(17), "", 28, yeni = false),
        Rekor(RekorTuru.EN_COK_BITEN, 9, bugun.minusDays(9), "", 30, yeni = false),
        Rekor(RekorTuru.EN_GEC_ILK_EL_ALMA, 9 * 60 + 40, bugun.minusDays(23), "", 30, yeni = false),
        Rekor(RekorTuru.EN_AZ_EKRAN, 72, bugun.minusDays(12), "", 26, yeni = false),
        dununArasi,
    )

    fun seriler(): List<Seri> = listOf(
        Seri(SeriTuru.ADIM, 0, 4, false, bugun.minusDays(40)),
        Seri(SeriTuru.IS, 14, 14, true, bugun),
        Seri(SeriTuru.PLAN, 6, 11, false, bugun.minusDays(30)),
        Seri(SeriTuru.ODAK, 1, 2, true, bugun),
        Seri(SeriTuru.EKRAN, 0, 0, false, null),
    )

    /** Motorun gerçekte verdiği gibi: her tür gelir ama hiçbiri gösterilecek kadar uzun değil. */
    fun kisaSeriler(): List<Seri> = SeriTuru.entries.map { Seri(it, 1, 2, false, bugun.minusDays(3)) }

    private val ham: KulisSayfalari by lazy {
        (KulisEsleyici.yukle(MotorKulisKaynagi(OrnekGozlem.motor(OrnekSenaryo.DOLU), toplasin = false)) as KulisHali.Hazir).sayfalar
    }

    /** Örnek sayfalar, rekor ve seriler verilenlerle; her günün kırılan rekorları ([KulisGunu.rekorlar]) da. */
    fun sayfalar(rekorlar: List<Rekor> = rekorlar(), seriler: List<Seri> = seriler()): KulisSayfalari =
        ham.copy(
            rekorlar = rekorlar,
            seriler = seriler,
            gunler = ham.gunler.map { g -> g.copy(rekorlar = rekorlar.filter { it.tarih == g.tarih }) },
        )

    fun baglam(
        rekorlar: List<Rekor> = rekorlar(),
        seriler: List<Seri> = seriler(),
        gun: LocalDate = bugun,
    ): KulisYuvaBaglami {
        val s = sayfalar(rekorlar, seriler)
        return KulisYuvaBaglami(
            gun = s.gunler[s.sayfa(gun)],
            sayfalar = s,
            girisOynasin = false,
            girisSaati = { Long.MAX_VALUE / 4 },
            atlama = null,
            anaAtla = {},
            kaynaklaraGit = {},
            katmanAc = {},
        )
    }
}
