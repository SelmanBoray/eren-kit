package dev.eren.ajanda.ekran.sahne.kulis.plan

import dev.eren.ajanda.ekran.sahne.kulis.PlanSatiriModeli
import dev.eren.ajanda.gozlem.IsDurumu
import java.time.LocalDate
import java.time.LocalTime

/** Plan ve gerçek testlerinin uydurma günleri (iş adları uydurmadır). Sayfa günü 12 Mart 2026, perşembe. */
internal object PlanOrnekleri {
    val GUN: LocalDate = LocalDate.of(2026, 3, 12)

    /** "14:40" → gün dakikası. */
    fun d(s: String): Int = LocalTime.parse(s).let { it.hour * 60 + it.minute }

    fun bitti(kimlik: String, baslik: String, plan: String, bitis: String, kesin: Boolean = true, erteleme: Int = 0, gunKaydir: Int = 0): PlanSatiriModeli {
        val b = d(bitis) + gunKaydir * 1440
        return PlanSatiriModeli(kimlik, baslik, d(plan), b, kesin, b - d(plan), IsDurumu.TAMAM, erteleme)
    }

    fun acik(kimlik: String, baslik: String, plan: String?, erteleme: Int = 0) =
        PlanSatiriModeli(kimlik, baslik, plan?.let(::d), null, false, null, IsDurumu.ACIK, erteleme)

    fun iptal(kimlik: String, baslik: String, plan: String) =
        PlanSatiriModeli(kimlik, baslik, d(plan), null, false, null, IsDurumu.IPTAL, 0)

    /** Kapanmış dolu gün: zamanında, erken, ertelenip geç biten, açık kalan, tahmini biten; bir saatsiz, bir taşınan. */
    fun doluSatirlar(): List<PlanSatiriModeli> = listOf(
        bitti("1", "Su faturası", "09:00", "09:06"),
        bitti("2", "Market alışverişi", "11:00", "10:38"),
        bitti("3", "Kargo teslimi", "14:00", "14:40", erteleme = 1),
        acik("4", "Rapor taslağı", "16:30"),
        bitti("6", "Akşam yürüyüşü", "19:30", "19:42", kesin = false),
        bitti("7", "Vitamin", "08:00", "08:20").copy(planDk = null, farkDk = null),
    )

    val TASINAN = Tasinan("5", "Kitap iadesi", d("17:00"), GUN.plusDays(2))

    fun dolu(): PlanDefteri = PlanHesap.defter(GUN, bugunMu = false, suruyor = false, simdiDk = null, doluSatirlar(), tasinanlar = listOf(TASINAN))

    /** Aynı gün, bugün 14:32'de: Kargo açık (saati geçti), Rapor ve Akşam sırada. */
    fun suruyor(): PlanDefteri = PlanHesap.defter(
        GUN, bugunMu = true, suruyor = true, simdiDk = d("14:32"),
        listOf(
            bitti("1", "Su faturası", "09:00", "09:06"),
            bitti("2", "Market alışverişi", "11:00", "10:38"),
            acik("3", "Kargo teslimi", "14:00", erteleme = 2),
            acik("4", "Rapor taslağı", "16:30"),
            acik("6", "Akşam yürüyüşü", "19:30"),
        ),
    )

    /** Kenar durumları: uzun başlık, iptal, ölçek dışı geç ve erken, ertesi güne taşan bitiş, gece yarısı planı. */
    fun kenarlar(): PlanDefteri = PlanHesap.defter(
        GUN, bugunMu = false, suruyor = false, simdiDk = null,
        listOf(
            bitti("k1", "Sabah koşusu", "07:00", "05:40"),
            bitti("k2", "Diş randevusu", "10:00", "13:10"),
            bitti("k3", "Belediyeye yapı ruhsatı başvurusu için eksik belgelerin ve imzalı dilekçenin teslimi", "15:15", "15:15", erteleme = 3),
            iptal("k4", "Ekip toplantısı", "16:00"),
            bitti("k5", "Gece nöbeti devri", "23:30", "00:50", gunKaydir = 1),
        ),
        tasinanlar = listOf(Tasinan("k6", "Kütüphane", d("18:00"), null)),
    )

    /** Sekiz saatli iş: ilk beşi ve "Hepsini göster (8)". */
    fun cok(): PlanDefteri = PlanHesap.defter(
        GUN, bugunMu = false, suruyor = false, simdiDk = null,
        listOf(
            bitti("c1", "Su faturası", "08:30", "08:31"),
            bitti("c2", "Sabah toplantısı", "09:30", "09:52"),
            bitti("c3", "Market alışverişi", "11:00", "10:45"),
            bitti("c4", "Öğle yemeği", "12:30", "12:40"),
            bitti("c5", "Kargo teslimi", "14:00", "14:40"),
            acik("c6", "Rapor taslağı", "16:30"),
            bitti("c7", "Akşam yürüyüşü", "19:30", "19:35"),
            bitti("c8", "Kitap okuma", "22:00", "22:30"),
        ),
    )

    /** Saatli işi olmayan gün (iki saatsiz iş). */
    fun saatsiz(): PlanDefteri = PlanHesap.defter(
        GUN, bugunMu = false, suruyor = false, simdiDk = null,
        listOf(acik("s1", "Vitamin", null), acik("s2", "Bitki sulama", null)),
    )
}
