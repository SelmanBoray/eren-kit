package dev.eren.ajanda.ezber

import dev.eren.ajanda.gozlem.Kaynak
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Maddelerin hesabı ve yaşam döngüsü (saf, belirlenimci; EZBER.md §2.2–§2.4).
 *
 * Maddeler kalıcı değildir: her hesapta ham günlerden yeniden çıkar. Yaşam döngüsü de kalıcı duruma dayanmaz: her
 * üretici, bugünden geriye [EzberUretici.geriBakisGun] günün **her biri** "o gün bugün olsaydı" diye değerlendirilir
 * (pencere o güne biter). Bir anahtarın eşiği en son geçtiği gün [Hesaplanan.sonGecisGun], ilk geçtiği gün
 * [Hesaplanan.ilkGun]'dür; hal bugünle son geçiş arasındaki farktan çıkar:
 * - [MaddeHali.TAZE]: son geçiş son [TAZE_GUN] gün içinde (belge "son 7 günün hesabında" diyordu; 7–20 gün arası belgede
 *   hiçbir hale düşmüyordu, burada taze sayılır).
 * - [MaddeHali.SOLUYOR]: [TAZE_GUN]–[SOLUYOR_GUN] gün önce.
 * - [MaddeHali.ESKI]: daha önce; [GERI_BAKIS_GUN]'den eskisi hiç bulunmaz (listeden düşer).
 *
 * Ortak koşul: maddenin kaynağı değerlendirme gününe dek en az [EN_AZ_GUN] gün gözlenmiş olmalı ([GOZLENEN_ORAN]).
 * Unutulan anahtarın ilk günü ([ilkGun]) öncesine dayanan sonuç, üretici ne derse desin atılır.
 */
object EzberHesabi {
    /** "Gözlenmiş gün": kaynağın kapsamı günün en az bu oranı (EZBER.md §2.2). */
    const val GOZLENEN_ORAN = 0.8

    /** Ortak koşul (`KULIS.md` §17'deki içgörü eşiği). */
    const val EN_AZ_GUN = 14

    const val TAZE_GUN = 21
    const val SOLUYOR_GUN = 56

    /** "Eskiler"de kalma süresi: sekiz haftadan sonra bu kadar gün. */
    const val ESKI_GUN = 180

    /** En eski değerlendirme günü: bugünden bu kadar geri. */
    const val GERI_BAKIS_GUN = SOLUYOR_GUN + ESKI_GUN

    /** Girdinin uzanması gereken gün (en uzun pencereyle). */
    const val GIRDI_GUN = GERI_BAKIS_GUN + 8 * 7L

    data class Hesaplanan(val tutan: Tutan, val hal: MaddeHali, val ilkGun: LocalDate, val sonGecisGun: LocalDate) {
        val anahtar: String get() = tutan.anahtar
    }

    data class Sonuc(val maddeler: List<Hesaplanan>, val ogreniyor: EzberOgrenme?)

    fun hal(bugun: LocalDate, sonGecis: LocalDate): MaddeHali {
        val gecen = ChronoUnit.DAYS.between(sonGecis, bugun)
        return when {
            gecen < TAZE_GUN -> MaddeHali.TAZE
            gecen < SOLUYOR_GUN -> MaddeHali.SOLUYOR
            else -> MaddeHali.ESKI
        }
    }

    fun hesapla(
        girdi: EzberGirdisi,
        ureticiler: List<EzberUretici>,
        gizli: Set<MaddeTuru> = emptySet(),
        ilkGun: (String) -> LocalDate? = { null },
    ): Sonuc {
        val gunler = girdi.gunler.filter { !it.tarih.isAfter(girdi.bugun) }.sortedBy { it.tarih }
        val eldeki = Kaynak.entries.maxOfOrNull { k -> gunler.count { it.gozlendi(k) } } ?: 0
        val ogreniyor = if (eldeki < EN_AZ_GUN) EzberOgrenme(eldeki, EN_AZ_GUN) else null
        if (gunler.isEmpty()) return Sonuc(emptyList(), ogreniyor)

        // Kaynak başına, i. güne dek (dahil) gözlenen gün sayısı.
        val birikim = Kaynak.entries.associateWith { k ->
            var n = 0
            IntArray(gunler.size) { i -> if (gunler[i].gozlendi(k)) ++n else n }
        }
        val ilk = gunler.first().tarih

        class Kayit(val tutan: Tutan, val son: LocalDate, var ilk: LocalDate)
        val kayitlar = LinkedHashMap<String, Kayit>()
        for (u in ureticiler) {
            if (gizli.containsAll(u.turler)) continue
            var idx = gunler.lastIndex
            for (geri in 0..u.geriBakisGun) {
                val asOf = girdi.bugun.minusDays(geri.toLong())
                if (asOf.isBefore(ilk)) break
                while (idx >= 0 && gunler[idx].tarih.isAfter(asOf)) idx--
                if (idx < 0) break
                val onek = gunler.subList(0, idx + 1)
                for (t in u.uret(onek, asOf, ilkGun)) {
                    if (t.tur in gizli || t.tur !in u.turler) continue
                    if ((birikim[t.kaynak]?.get(idx) ?: 0) < EN_AZ_GUN) continue
                    val ig = ilkGun(t.anahtar)
                    if (ig != null && t.dayanak.basGun.isBefore(ig)) continue
                    val k = kayitlar[t.anahtar]
                    if (k == null) kayitlar[t.anahtar] = Kayit(t, asOf, asOf) else k.ilk = asOf
                }
            }
        }
        val maddeler = kayitlar.values.map { Hesaplanan(it.tutan, hal(girdi.bugun, it.son), it.ilk, it.son) }
            .sortedWith(compareBy({ it.hal.ordinal }, { it.tutan.tur.grup.ordinal }, { it.tutan.tur.ordinal }, { it.anahtar }))
        return Sonuc(maddeler, ogreniyor)
    }
}
