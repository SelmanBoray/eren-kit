package dev.eren.ajanda.ezber

import dev.eren.ajanda.gozlem.BildirimGunu
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.TurkceMetin
import java.time.LocalDate

/**
 * Bir günde bir konuşmadan gelen bildirim sayısı. [kimlik] `k_…` (bildirim kaynağının anahtarlı özeti); [ad] konuşmanın
 * bilinen görünen adı, ömrü dolduysa ya da hiç gelmediyse `null`.
 */
data class EzberKonusma(val kimlik: String, val ad: String?, val sayi: Int)

/** Gözlem motorunun bildirim günlerinden Ezber günlerine (saf; `EzberGozlem.girdi`). */
object KonusmaGirdisi {
    /**
     * [gunler]'e bildirim kaynağının kapsamını ve konuşma sayılarını ekler. Bildirim günü yoksa [gunler] **aynen** döner
     * (kaynak kapalı ya da izinsizken Ezber'in girdisi bugünküyle bayt bayt aynıdır). Kulis'in gün hesabında olmayan
     * bildirim günü yalnız bildirim kapsamıyla eklenir.
     */
    fun ekle(gunler: List<EzberGunu>, bildirim: List<BildirimGunu>, adlar: Map<String, String>): List<EzberGunu> {
        if (bildirim.isEmpty()) return gunler
        val b = bildirim.associateBy { it.tarih }
        fun konusmalar(g: BildirimGunu): List<EzberKonusma> = g.sayilar.filter { it.konusma != null }
            .groupBy { it.konusma!! }
            .map { (k, l) -> EzberKonusma(k, adlar[k], l.sumOf { it.sayi }) }
            .sortedBy { it.kimlik }
        val sonuc = gunler.map { g ->
            val bg = b[g.tarih] ?: return@map g
            g.copy(kapsam = g.kapsam + (Kaynak.BILDIRIM to bg.kapsam), konusmalar = konusmalar(bg))
        }
        val var_ = gunler.map { it.tarih }.toHashSet()
        val ek = bildirim.filter { it.tarih !in var_ }.map { bg ->
            EzberGunu(bg.tarih, bg.tamamlandi, mapOf(Kaynak.BILDIRIM to bg.kapsam), konusmalar = konusmalar(bg))
        }
        return if (ek.isEmpty()) sonuc else (sonuc + ek).sortedBy { it.tarih }
    }
}

/**
 * `konusma` (EZBER.md §2.2): son yedi günde en çok bildirim gelen üç konuşma; betimleme. Yalnız sayı söyler: "bildirim
 * geldi" der, "konuştunuz" demez (bildirim sayısı konuşma miktarı değildir: sessize alınmış konuşma, uygulama içinde
 * okunan ileti ve kullanıcının yazdıkları sayılmaz; §2.6).
 *
 * Pencere: değerlendirme gününe dek biten son [PENCERE_GUN] gün (bugün bitmediği için sayılmaz). Kurallar:
 * - Pencerede bildirim kaynağının en az [EN_AZ_GOZLENEN_GUN] gözlenmiş günü olmalı (ortak 14 gün koşulu motorda).
 * - Sayı, kapsamı sıfırdan büyük günlerin toplamıdır: kısmi günde gelenler de gerçektir (alt sınır).
 * - Konuşmalar sayıya göre sıralanır (adı bilinmeyenler de sıraya girer, yer tutar); ilk [EN_COK_KONUSMA] içinden en az
 *   [EN_AZ_BILDIRIM] bildirimi olan ve adı bilinen konuşma madde olur.
 * - "En çok" yalnız veri bunu gösterebildiğinde söylenir: pencerenin yedi günü de biten ve tam gözlenmiş
 *   ([EzberHesabi.TAM_KAPSAM]) olmalı, konuşmanın sayısı öteki her konuşmanınkinden büyük olmalı (eşitlikte söylenmez).
 * - Pencere tam gözlenmediyse sayı "en az" diye söylenir: dinleyicinin bağlı olmadığı saatlerde gelen sayılmadı.
 *
 * Dayanak: penceredeki gözlenmiş günler ve o konuşmadan bildirim gelen gözlenmiş günler ("7 günün 5'inde").
 */
object KonusmaUretici : EzberUretici {
    const val PENCERE_GUN = 7
    const val EN_AZ_GOZLENEN_GUN = 5
    const val EN_AZ_BILDIRIM = 5
    const val EN_COK_KONUSMA = 3

    override val turler = setOf(MaddeTuru.KONUSMA)
    override val geriBakisGun = EzberHesabi.GERI_BAKIS_GUN

    /** Bugün bitmediği için pencere bir gün geriye taşar. */
    override val pencereGun = PENCERE_GUN + 1

    fun anahtar(kimlik: String) = "${MaddeTuru.KONUSMA.kod}:$kimlik"

    override fun uret(gunler: List<EzberGunu>, asOf: LocalDate, ilkGun: (String) -> LocalDate?): List<Tutan> {
        val gunu = gunler.associateBy { it.tarih }
        val son = if (gunu[asOf]?.tamamlandi == false) asOf.minusDays(1) else asOf
        val bas = son.minusDays(PENCERE_GUN - 1L)
        val pencere = (0 until PENCERE_GUN).map { bas.plusDays(it.toLong()) }
        val bakilan = pencere.mapNotNull { gunu[it] }.filter { it.tamamlandi && (it.kapsam[Kaynak.BILDIRIM] ?: 0.0) > 0.0 }
        val gozlenen = bakilan.filter { it.gozlendi(Kaynak.BILDIRIM) }
        if (gozlenen.size < EN_AZ_GOZLENEN_GUN) return emptyList()
        val tam = pencere.all { t -> gunu[t]?.let { it.tamamlandi && (it.kapsam[Kaynak.BILDIRIM] ?: 0.0) >= EzberHesabi.TAM_KAPSAM } == true }

        // Unutulan konuşmanın ilk gününden önceki kanıt kullanılmaz (EzberUretici sözleşmesi).
        fun gecerli(kimlik: String, t: LocalDate): Boolean = ilkGun(anahtar(kimlik))?.let { !t.isBefore(it) } ?: true
        val sayilar = HashMap<String, Int>()
        val adlar = HashMap<String, String>()
        for (g in bakilan) for (k in g.konusmalar) {
            if (!gecerli(k.kimlik, g.tarih)) continue
            sayilar[k.kimlik] = (sayilar[k.kimlik] ?: 0) + k.sayi
            k.ad?.let { adlar[k.kimlik] = it }
        }
        val sira = sayilar.entries.sortedWith(compareBy({ -it.value }, { it.key }))
        val sonuc = ArrayList<Tutan>()
        for ((i, e) in sira.take(EN_COK_KONUSMA).withIndex()) {
            val (kimlik, n) = e
            if (n < EN_AZ_BILDIRIM) continue
            val ad = adlar[kimlik]?.let(EzberSesi::ad)?.takeIf { it.isNotEmpty() } ?: continue
            val ikinci = sira.getOrNull(1)?.value ?: 0
            val enCok = tam && i == 0 && n > ikinci
            val tutanGunler = gozlenen.map { g -> gecerli(kimlik, g.tarih) && g.konusmalar.any { it.kimlik == kimlik && it.sayi > 0 } }
            sonuc += Tutan(
                anahtar = anahtar(kimlik),
                tur = MaddeTuru.KONUSMA,
                kaynak = Kaynak.BILDIRIM,
                dayanak = Dayanak(gozlenen.size, tutanGunler.count { it }, DayanakBirimi.GUN, bakilan.first().tarih, son),
                degerler = mapOf("ad" to ad, "n" to n.toString(), "enCok" to if (enCok) "1" else "0", "tam" to if (tam) "1" else "0"),
                cetele = tutanGunler,
                nesneAdi = ad,
            )
        }
        return sonuc
    }

    override fun cumle(t: Tutan, gecmis: Boolean): String = cumle(t, gecmis, t.dayanak.sonGun)

    /**
     * "Son yedi günde en çok bildirim “{ad}” konuşmasından geldi: 42." · "Son yedi günde “{ad}” konuşmasından 12
     * bildirim geldi." · pencere tam gözlenmediyse "… en az 12 bildirim geldi." Soluyan maddede pencere tarihle söylenir
     * ("3 Ekim–9 Ekim arasında …"). Ad ek almaz (ekin ünlü uyumu adın okunuşuna bağlıdır): "konuşmasından" sabittir.
     */
    override fun cumle(t: Tutan, gecmis: Boolean, bugun: LocalDate): String {
        val ad = "“${t.degerler["ad"].orEmpty()}”"
        val n = TurkceMetin.sayi(t.degerler["n"]?.toIntOrNull() ?: 0)
        val donem = if (gecmis) "${EzberSesi.tarihAraligi(t.dayanak.sonGun.minusDays(PENCERE_GUN - 1L), t.dayanak.sonGun, bugun)} arasında" else "Son yedi günde"
        return when {
            t.degerler["enCok"] == "1" -> "$donem en çok bildirim $ad konuşmasından geldi: $n."
            t.degerler["tam"] == "1" -> "$donem $ad konuşmasından $n bildirim geldi."
            else -> "$donem $ad konuşmasından en az $n bildirim geldi."
        }
    }
}
