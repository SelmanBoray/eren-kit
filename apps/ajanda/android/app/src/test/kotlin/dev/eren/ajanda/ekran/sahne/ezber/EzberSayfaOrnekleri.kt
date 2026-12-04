package dev.eren.ajanda.ekran.sahne.ezber

import dev.eren.ajanda.ekran.sahne.kulis.KaynakHali
import dev.eren.ajanda.ekran.sahne.kulis.KulisKaynaklari
import dev.eren.ajanda.ezber.Dayanak
import dev.eren.ajanda.ezber.DayanakBirimi
import dev.eren.ajanda.ezber.EzberDurumu
import dev.eren.ajanda.ezber.EzberGunu
import dev.eren.ajanda.ezber.EzberIsi
import dev.eren.ajanda.ezber.EzberKurgusu
import dev.eren.ajanda.ezber.EzberMedya
import dev.eren.ajanda.ezber.EzberOgrenme
import dev.eren.ajanda.ezber.EzberUretici
import dev.eren.ajanda.ezber.EzberUreticileri
import dev.eren.ajanda.ezber.EzberUyku
import dev.eren.ajanda.ezber.MaddeTuru
import dev.eren.ajanda.ezber.PZT
import dev.eren.ajanda.ezber.Tutan
import dev.eren.ajanda.ezber.ezberGunleri
import dev.eren.ajanda.ezber.ezberGunu
import dev.eren.ajanda.ezber.pcGunu
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.UygulamaTuru
import kotlinx.coroutines.Dispatchers
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Ezber sayfasının sentetik verisi (gerçek ad yok). Bütün maddeler motorun kendi çıktısıdır: sayfanın görüntüleri
 * motorun cümlelerini gösterir, ekran tarafı cümle uydurmaz. Senaryo `EzberMotoruTest`'inkiyle aynı kurallar:
 * - ilk dokunuş hafta içi 07:30–07:40, hafta sonu 08:15; uyku hafta içi 23:30–07:00, hafta sonu 00:30–09:30;
 * - ilk dört Perşembe 19:00'da "Spor" biter, sonra bitmez;
 * - "Kanal A" ilk 40 gün Pazartesi, Çarşamba ve Cuma 30 dakika çalar;
 * - ekran süresi ilk 46 gün 240 dk civarı, sonra 120 dk civarı.
 */
object EzberSayfaOrnekleri {
    fun senaryo(n: Int = 60): List<EzberGunu> = ezberGunleri(n) { t, i ->
        val sonu = t.dayOfWeek == DayOfWeek.SATURDAY || t.dayOfWeek == DayOfWeek.SUNDAY
        ezberGunu(
            t,
            ilkDokunus = if (sonu) 495 else 450 + (i % 3) * 5,
            uyku = if (sonu) EzberUyku(30, 570, saglik = true) else EzberUyku(-30, 420, saglik = true),
            isler = if (t.dayOfWeek == DayOfWeek.THURSDAY && i < 28) listOf(EzberIsi("Spor", 19 * 60)) else emptyList(),
            medya = if (i < 40 && t.dayOfWeek in setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)) {
                listOf(EzberMedya("Kanal A", 30, UygulamaTuru.VIDEO))
            } else emptyList(),
            olcumler = mapOf("ekran" to (if (i < 46) 240.0 else 120.0) + i % 5),
        )
    }

    const val SPOR = "rutin.is:spor:4:aksam"
    const val KANAL = "ilgi.medya:kanal a"
    const val YATMA = "ritim.yatma"
    const val KONUSMA = "konusma:k1"

    /**
     * Motor senaryoyu gün gün hesaplar (saatlik işin günlük hesabı gibi), [sonGun]. güne dek (0'dan). [konusma]:
     * düzeltilebilir türün yolunu sınamak için sahte bir konuşma üreticisi (Z3 gelene dek motorda yok).
     */
    fun kurgu(sonGun: Int = 59, gun: Int = 60, konusma: Boolean = false): EzberKurgusu {
        val k = EzberKurgusu(senaryo(gun), ureticiler = if (konusma) EzberUreticileri.VARSAYILAN + SahteKonusma else EzberUreticileri.VARSAYILAN)
        for (i in 0..sonGun) {
            k.gun(PZT.plusDays(i.toLong()))
            k.motor.gunlukHesap()
        }
        return k
    }

    /** Testin kapısı: okuma ve hesap çağıranın iş parçacığında (eşzamanlı). */
    fun kapi(k: EzberKurgusu): EzberKapisi = EzberKapisi(k.motor, Dispatchers.Unconfined, Dispatchers.Unconfined, saat = { k.simdi })

    /** Dolu sayfa: 60. gün, "Spor" soluyor, "Yatma" doğru işaretli. */
    fun dolu(): Pair<EzberKurgusu, EzberDurumu> {
        val k = kurgu()
        k.motor.dogru(YATMA)
        return k to k.motor.durum()
    }

    /** Öğreniyor: 9 gün gözlendi, madde yok. */
    fun ogreniyor(): Pair<EzberKurgusu, EzberDurumu> {
        val k = kurgu(sonGun = 9)
        return k to k.motor.durum()
    }

    /** Hesaplandı, kaynak 14 günü geçti, eşiği geçen yok (hiç sinyal yok). */
    fun bos(): Pair<EzberKurgusu, EzberDurumu> {
        val k = EzberKurgusu(ezberGunleri(30) { t, _ -> ezberGunu(t) })
        k.gun(PZT.plusDays(29))
        k.motor.hesapla()
        return k to k.motor.durum()
    }

    /** 96. gün: "Spor" sekiz haftadır geçmiyor, Eskiler'de. */
    fun eskili(): Pair<EzberKurgusu, EzberDurumu> {
        val k = kurgu(sonGun = 95, gun = 100)
        return k to k.motor.durum()
    }

    /**
     * Bilgisayarlı sayfa (EZBER.md §2.2 `ilgi.site`, `ilgi.arama`): [senaryo]'ya siteler ve aramalar eklenir
     * (`pcGunu`: hafta içi `example.com`; aramalarda "kek" her gün, "bisiklet" üç günde bir, [SOZCUK] iki günde bir).
     * Arama maddesinin sözcüğü sayfada örtülüdür.
     */
    fun bilgisayarli(): Pair<EzberKurgusu, EzberDurumu> {
        val k = EzberKurgusu(senaryo().mapIndexed { i, g -> pcGunu(g.tarih, i, sozcuk = SOZCUK).let { p -> g.copy(siteler = p.siteler, aramalar = p.aramalar) } })
        k.gun(PZT.plusDays(59))
        k.motor.hesapla()
        return k to k.motor.durum()
    }

    const val SOZCUK = "tarif"

    val HIC_HESAPLANMADI = EzberDurumu(null, emptyList(), emptyList(), emptySet(), null)

    fun ogrenme(gun: Int) = EzberOgrenme(gun, 14)

    val KAYNAKSIZ = KulisKaynaklari(KaynakHali.IZIN_YOK, KaynakHali.CIHAZDA_YOK, KaynakHali.ACIK, emptyList(), KaynakHali.KAPALI)
    val KAYNAKLI = KulisKaynaklari(KaynakHali.ACIK, KaynakHali.ACIK, KaynakHali.ACIK, emptyList(), KaynakHali.ACIK)

    /** Düzeltilebilir türün yolu (EzberMotoruTest'teki gibi; sonraki dilimlerin üreticisi yerine). */
    object SahteKonusma : EzberUretici {
        override val turler = setOf(MaddeTuru.KONUSMA)
        override val geriBakisGun = 0
        override val pencereGun = 7
        override fun uret(gunler: List<EzberGunu>, asOf: LocalDate, ilkGun: (String) -> LocalDate?) = listOf(
            Tutan(KONUSMA, MaddeTuru.KONUSMA, Kaynak.EKRAN, Dayanak(7, 7, DayanakBirimi.GUN, asOf.minusDays(6), asOf), mapOf("ad" to "Konuşma 1", "n" to "12"), nesneAdi = "Konuşma 1"),
        )
        override fun cumle(t: Tutan, gecmis: Boolean) = "Bu hafta en çok bildirim “${t.degerler["ad"]}” konuşmasından geldi: ${t.degerler["n"]}."
    }
}
