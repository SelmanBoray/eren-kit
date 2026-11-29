package dev.eren.ajanda.ekran.sahne.kulis.plan

import dev.eren.ajanda.ekran.sahne.kulis.plan.PlanOrnekleri.GUN
import dev.eren.ajanda.ekran.sahne.kulis.plan.PlanOrnekleri.acik
import dev.eren.ajanda.ekran.sahne.kulis.plan.PlanOrnekleri.bitti
import dev.eren.ajanda.ekran.sahne.kulis.plan.PlanOrnekleri.d
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/** Plan ve gerçeğin metinleri (KULIS.md §5.6, §10.1, §10.7, §12). Bölünmez boşluk okunurluk için düz boşluğa çevrilir. */
class PlanMetniTest {
    private fun String.duz() = replace(PlanMetni.NBSP, ' ')
    private fun kalem(s: dev.eren.ajanda.ekran.sahne.kulis.PlanSatiriModeli, suruyor: Boolean = false, simdi: String? = null) =
        PlanHesap.defter(GUN, suruyor, suruyor, simdi?.let(::d), listOf(s)).kalemler.single()

    private fun not(k: PlanKalemi) = PlanMetni.not(k).let { it.metin.duz() to it.ton }

    @Test
    fun notlarBelgedekiBicimde() {
        assertEquals("+40 dk" to NotTonu.KIRMIZI, not(kalem(bitti("1", "A", "14:00", "14:40"))))
        assertEquals("tam vaktinde" to NotTonu.KURSUN, not(kalem(bitti("1", "A", "14:00", "14:09"))))
        assertEquals("20 dk erken" to NotTonu.MAVI, not(kalem(bitti("1", "A", "14:00", "13:40"))))
        assertEquals("+120 dk" to NotTonu.KIRMIZI, not(kalem(bitti("1", "A", "10:00", "12:00"))))
        // Ölçek dışı: not taşır (yarım saate yuvarlı).
        assertEquals("3 sa sonra" to NotTonu.KIRMIZI, not(kalem(bitti("1", "A", "10:00", "13:10"))))
        assertEquals("2,5 sa sonra", PlanMetni.gecNotu(140, d("12:20")).duz())
        assertEquals("1,5 sa erken" to NotTonu.MAVI, not(kalem(bitti("1", "A", "07:00", "05:40"))))
        assertEquals("ertesi gün", PlanMetni.gecNotu(600, 1440 + 60))
        assertEquals("önceki gün", PlanMetni.erkenNotu(-300, -30))
        assertEquals("açık kaldı" to NotTonu.KURSUN, not(kalem(acik("1", "A", "16:30"))))
        assertEquals("açık" to NotTonu.KURSUN, not(kalem(acik("1", "A", "14:00"), suruyor = true, simdi = "14:32")))
        assertEquals("sırada" to NotTonu.KURSUN, not(kalem(acik("1", "A", "16:30"), suruyor = true, simdi = "14:32")))
        // Sayı ile birim bölünmez.
        assertEquals("+40 dk", PlanMetni.not(kalem(bitti("1", "A", "14:00", "14:40"))).metin)
    }

    @Test
    fun planSatiri() {
        val k = kalem(bitti("1", "Kargo", "14:00", "14:40"))
        assertEquals("plan 14:00, bitti 14:40", PlanMetni.planSatiri(k, GUN, false, tekSatir = true).duz())
        assertEquals("plan 14:00\nbitti 14:40", PlanMetni.planSatiri(k, GUN, false, tekSatir = false).duz())
        val tahmini = kalem(bitti("1", "Kargo", "14:00", "14:40", kesin = false))
        assertEquals("plan 14:00, bitti 14:40 sularında", PlanMetni.planSatiri(tahmini, GUN, false, true).duz())
        assertEquals("plan 16:30", PlanMetni.planSatiri(kalem(acik("1", "R", "16:30")), GUN, false, true).duz())
        val gece = kalem(bitti("1", "Nöbet", "23:30", "00:50", gunKaydir = 1))
        assertEquals("plan 23:30, bitti ertesi gün 00:50", PlanMetni.planSatiri(gece, GUN, false, true).duz())
        assertEquals("gece yarısı", PlanMetni.saat(0))
        val tasinan = PlanOrnekleri.dolu().kalemler.first { it.sonuc == PlanSonucu.TASINDI }
        assertEquals("plan 17:00, cumartesiye alındı", PlanMetni.planSatiri(tasinan, GUN, false, true).duz())
    }

    @Test
    fun ertelemeNotu() {
        assertNull(PlanMetni.ertelemeNotu(kalem(bitti("1", "A", "14:00", "14:40")), GUN, false))
        // Günü olmayan taşınma (iş tarihsizlerden geldi): yalnız sayı.
        assertEquals("Bir kez ertelendi", PlanMetni.ertelemeNotu(kalem(bitti("1", "A", "14:00", "14:40", erteleme = 1)), GUN, false))
        assertEquals("Üç kez ertelendi", PlanMetni.ertelemeNotu(kalem(bitti("1", "A", "14:00", "14:40", erteleme = 3)), GUN, false))
        // Motorun verdiği günlerle belgedeki biçim. Sayfa 12 Mart perşembe.
        val k = kalem(bitti("1", "A", "14:00", "14:40", erteleme = 2))
        fun gunlerle(vararg g: LocalDate) = PlanMetni.ertelemeNotu(k.copy(tasindigiGunler = g.toList()), GUN, false)
        assertEquals("Pazartesiden taşındı", gunlerle(LocalDate.of(2026, 3, 9)))
        assertEquals("Pazartesi ve salıdan taşındı", gunlerle(LocalDate.of(2026, 3, 10), LocalDate.of(2026, 3, 9)))
        assertEquals("Önceki günden taşındı", gunlerle(LocalDate.of(2026, 3, 11)))
        assertEquals("Dünden taşındı", PlanMetni.ertelemeNotu(k.copy(tasindigiGunler = listOf(LocalDate.of(2026, 3, 11))), GUN, true))
        assertEquals(
            "Dört kez taşındı: 2 Mart, pazartesi ve iki gün daha",
            gunlerle(LocalDate.of(2026, 3, 2), LocalDate.of(2026, 3, 9), LocalDate.of(2026, 3, 10), LocalDate.of(2026, 3, 11)),
        )
        // Kez sayısı motorun taşınma sayısıdır: aynı günden iki kez taşınan iş üç günde beş kez taşınmış olabilir.
        assertEquals(
            "Beş kez taşındı: 2 Mart, pazartesi ve bir gün daha",
            PlanMetni.ertelemeNotu(k.copy(ertelemeSayisi = 5, tasindigiGunler = listOf(LocalDate.of(2026, 3, 2), LocalDate.of(2026, 3, 9), LocalDate.of(2026, 3, 10))), GUN, false),
        )
        // Modelden gelen satır: taşındığı günler defterden geçip nota varır.
        assertEquals(
            "Pazartesi ve salıdan taşındı",
            PlanMetni.ertelemeNotu(kalem(bitti("1", "A", "14:00", "14:40", tasindi = listOf(PlanOrnekleri.PAZARTESI, PlanOrnekleri.SALI))), GUN, false),
        )
        assertEquals("1 Temmuz'dan", PlanMetni.kaynakGun(LocalDate.of(2026, 7, 1), GUN, false, ayrilma = true))
        assertEquals("5 Ocak'tan", PlanMetni.kaynakGun(LocalDate.of(2026, 1, 5), GUN, false, ayrilma = true))
        assertEquals("1 Eylül'den", PlanMetni.kaynakGun(LocalDate.of(2025, 9, 1), GUN, false, ayrilma = true))
    }

    @Test
    fun hedefGun() {
        assertEquals("yarına", PlanMetni.hedefGun(GUN.plusDays(1), GUN, bugunMu = true))
        assertEquals("ertesi güne", PlanMetni.hedefGun(GUN.plusDays(1), GUN, bugunMu = false))
        assertEquals("cumartesiye", PlanMetni.hedefGun(GUN.plusDays(2), GUN, false))
        assertEquals("pazartesiye", PlanMetni.hedefGun(GUN.plusDays(4), GUN, false))
        assertEquals("20 Mart'a", PlanMetni.hedefGun(LocalDate.of(2026, 3, 20), GUN, false))
        assertEquals("3 Eylül'e", PlanMetni.hedefGun(LocalDate.of(2026, 9, 3), GUN, false))
        assertEquals("tarihsizlere", PlanMetni.hedefGun(null, GUN, false))
    }

    @Test
    fun talkBackBelgedekiOrnek() {
        val k = kalem(bitti("1", "Kargo teslimi", "14:00", "14:40", tasindi = listOf(LocalDate.of(2026, 3, 9))))
        assertEquals("Kargo teslimi. Plan 14:00, bitti 14:40, 40 dakika geç. Pazartesiden taşındı.", PlanMetni.erisim(k, GUN, false))
        assertEquals(
            "Kargo teslimi. Plan 14:00, bitti 14:40, 40 dakika geç. Bir kez ertelendi.",
            PlanMetni.erisim(k.copy(tasindigiGunler = emptyList()), GUN, false),
        )
        assertEquals("A. Plan 14:00, bitti 13:40, 20 dakika erken.", PlanMetni.erisim(kalem(bitti("1", "A", "14:00", "13:40")), GUN, false))
        assertEquals("A. Plan 14:00, bitti 14:05 sularında, tam vaktinde.", PlanMetni.erisim(kalem(bitti("1", "A", "14:00", "14:05", kesin = false)), GUN, false))
        assertEquals("A. Plan 10:00, bitti 13:10, 3 saat 10 dakika geç.", PlanMetni.erisim(kalem(bitti("1", "A", "10:00", "13:10")), GUN, false))
        assertEquals("A. Plan 16:30, açık kaldı.", PlanMetni.erisim(kalem(acik("1", "A", "16:30")), GUN, false))
        assertEquals("A. Plan 16:30, saati henüz gelmedi.", PlanMetni.erisim(kalem(acik("1", "A", "16:30"), true, "14:32"), GUN, true))
        assertEquals("A. Plan 14:00, henüz bitmedi.", PlanMetni.erisim(kalem(acik("1", "A", "14:00"), true, "14:32"), GUN, true))
        val tasinan = PlanOrnekleri.dolu().kalemler.first { it.sonuc == PlanSonucu.TASINDI }
        assertEquals("Kitap iadesi. Plan 17:00, cumartesiye alındı.", PlanMetni.erisim(tasinan, GUN, false))
    }

    @Test
    fun ozetDoluGun() {
        assertEquals(
            "Saatli beş işin ikisi planlanan saatin 15 dakika içinde bitti. Biri geç, biri erken bitti; biri açık kaldı. " +
                "Bir iş başka güne alındı.",
            PlanMetni.ozet(PlanOrnekleri.dolu()),
        )
    }

    @Test
    fun ozetSurenGun() {
        assertEquals(
            "Şimdilik saatli beş işin biri planlanan saatin 15 dakika içinde bitti. Biri erken bitti; biri açık ve ikisi sırada.",
            PlanMetni.ozet(PlanOrnekleri.suruyor()),
        )
    }

    @Test
    fun ozetKenarlarVeCok() {
        assertEquals(
            "Saatli dört işin biri planlanan saatin 15 dakika içinde bitti. İkisi geç, biri erken bitti. " +
                "Bir iş tarihsizlere alındı, bir iş de iptal edildi.",
            PlanMetni.ozet(PlanOrnekleri.kenarlar()),
        )
        assertEquals(
            "Saatli sekiz işin dördü planlanan saatin 15 dakika içinde bitti. Üçü geç bitti; biri açık kaldı.",
            PlanMetni.ozet(PlanOrnekleri.cok()),
        )
    }

    @Test
    fun ozetYalinDurumlar() {
        fun ozet(suruyor: Boolean, simdi: String?, vararg s: dev.eren.ajanda.ekran.sahne.kulis.PlanSatiriModeli) =
            PlanMetni.ozet(PlanHesap.defter(GUN, suruyor, suruyor, simdi?.let(::d), s.toList()))
        assertEquals(
            "Saatli üç işin hepsi planlanan saatin 15 dakika içinde bitti.",
            ozet(false, null, bitti("1", "A", "09:00", "09:00"), bitti("2", "B", "10:00", "10:15"), bitti("3", "C", "11:00", "10:50")),
        )
        assertEquals("Tek saatli iş planlanan saatin 15 dakika içinde bitti.", ozet(false, null, bitti("1", "A", "09:00", "09:10")))
        assertEquals("Tek saatli iş planlanan saatten 40 dakika sonra bitti.", ozet(false, null, bitti("1", "A", "09:00", "09:40")))
        assertEquals("Tek saatli iş planlanan saatten 1 saat önce bitti.", ozet(false, null, bitti("1", "A", "09:00", "08:00")))
        assertEquals("Saatli iki işin hiçbiri bitmedi.", ozet(false, null, acik("1", "A", "09:00"), acik("2", "B", "10:00")))
        assertEquals("Tek saatli iş bitmedi.", ozet(false, null, acik("1", "A", "09:00")))
        assertEquals("Saatli üç işin sırası henüz gelmedi.", ozet(true, "08:00", acik("1", "A", "09:00"), acik("2", "B", "10:00"), acik("3", "C", "11:00")))
        assertEquals(
            "Şimdilik saatli iki işten biten yok. Biri açık ve biri sırada.",
            ozet(true, "09:30", acik("1", "A", "09:00"), acik("2", "B", "10:00")),
        )
        assertEquals(
            "Saatli iki işin hiçbiri planlanan saatin 15 dakika içinde bitmedi. Hepsi geç bitti.",
            ozet(false, null, bitti("1", "A", "09:00", "09:40"), bitti("2", "B", "10:00", "11:00")),
        )
        assertEquals(
            "Saatli 12 işin hepsi planlanan saatin 15 dakika içinde bitti.",
            ozet(false, null, *Array(12) { bitti("$it", "İş $it", "%02d:00".format(it + 8), "%02d:05".format(it + 8)) }),
        )
    }

    /** Bitti ama bitiş saati bilinmiyor (motorun görmediği tekrar örneği): modelde bitiş de fark da yok. */
    private fun saatiBilinmeyen(kimlik: String, plan: String) =
        bitti(kimlik, "İş $kimlik", plan, plan).copy(bitisDk = null, bitisKesin = false, farkDk = null)

    @Test
    fun saatiBilinmeyenBitisSaatliSayisindanDuser() {
        fun ozet(vararg s: dev.eren.ajanda.ekran.sahne.kulis.PlanSatiriModeli) =
            PlanMetni.ozet(PlanHesap.defter(GUN, false, false, null, s.toList()))
        // Dört satırın biri ne tuttu ne kaçtı: "saatli üç iş", dört değil.
        assertEquals(
            "Saatli üç işin ikisi planlanan saatin 15 dakika içinde bitti. Biri geç bitti.",
            ozet(bitti("1", "A", "09:00", "09:05"), bitti("2", "B", "10:00", "10:10"), bitti("3", "C", "11:00", "11:40"), saatiBilinmeyen("4", "12:00")),
        )
        // "Hepsi" saati bilinenlerin hepsidir; bilinmeyen onu bozmaz.
        assertEquals(
            "Saatli iki işin hepsi planlanan saatin 15 dakika içinde bitti.",
            ozet(bitti("1", "A", "09:00", "09:05"), bitti("2", "B", "10:00", "10:10"), saatiBilinmeyen("4", "12:00")),
        )
        assertEquals("Tek saatli iş planlanan saatin 15 dakika içinde bitti.", ozet(bitti("1", "A", "09:00", "09:05"), saatiBilinmeyen("4", "12:00")))
        assertEquals("Tek saatli iş bitmedi.", ozet(acik("1", "A", "09:00"), saatiBilinmeyen("4", "12:00")))
        // Karşılaştırılacak iş kalmadıysa özet bunu söyler; "saatli N iş" demez.
        assertEquals("Bir iş bitti; bitiş saati bilinmiyor.", ozet(saatiBilinmeyen("4", "12:00")))
        assertEquals("İki iş bitti; bitiş saatleri bilinmiyor.", ozet(saatiBilinmeyen("4", "12:00"), saatiBilinmeyen("5", "13:00")))
    }

    @Test
    fun saatiBilinmeyenBitisDipnottaVeSatirda() {
        fun defter(vararg s: dev.eren.ajanda.ekran.sahne.kulis.PlanSatiriModeli) = PlanHesap.defter(GUN, false, false, null, s.toList())
        val karisik = defter(bitti("1", "A", "09:00", "09:05"), saatiBilinmeyen("4", "12:00"), acik("s", "Saatsiz", null))
        assertEquals(listOf("A"), karisik.karsilastirilan.map { it.baslik })
        assertEquals(1, karisik.saatiBilinmeyen)
        // Sayıdan düşen iş sessizce kaybolmaz: dipnot söyler.
        assertEquals("Saatsiz bir iş ve bitiş saati bilinmeyen bir iş bu karşılaştırmaya girmedi.", PlanMetni.dipnot(karisik))
        assertEquals(
            "Bitiş saati bilinmeyen iki iş bu karşılaştırmaya girmedi.",
            PlanMetni.dipnot(defter(bitti("1", "A", "09:00", "09:05"), saatiBilinmeyen("4", "12:00"), saatiBilinmeyen("5", "13:00"))),
        )
        // Karşılaştırılacak iş kalmadıysa özet söylemiştir; dipnot yinelemez.
        assertNull(PlanMetni.dipnot(defter(saatiBilinmeyen("4", "12:00"))))
        assertNull(PlanMetni.dipnot(defter(bitti("1", "A", "09:00", "09:05"))))
        // Satır: saat yazılmaz, not nedenini söyler; TalkBack de.
        val k = karisik.kalemler.single { it.sonuc == PlanSonucu.BITTI }
        assertEquals("plan 12:00, bitti", PlanMetni.planSatiri(k, GUN, false, tekSatir = true).duz())
        assertEquals("saati bilinmiyor" to NotTonu.KURSUN, not(k))
        assertEquals("İş 4. Plan 12:00, bitti, saati bilinmiyor.", PlanMetni.erisim(k, GUN, false))
    }

    @Test
    fun bosVeSaatsiz() {
        assertEquals("Bugün saatli iş yok; plan ile gerçek karşılaştırılacak bir şey yok.", PlanMetni.bosSatir(true))
        assertEquals("O gün saatli iş yoktu; plan ile gerçek karşılaştırılacak bir şey kalmadı.", PlanMetni.bosSatir(false))
        assertEquals("Saatsiz iki iş bu karşılaştırmaya girmedi.", PlanMetni.dipnot(PlanOrnekleri.saatsiz()))
        assertEquals("Saatsiz bir iş bu karşılaştırmaya girmedi.", PlanMetni.dipnot(PlanOrnekleri.dolu()))
        assertEquals(0, PlanOrnekleri.saatsiz().kalemler.size)
        assertEquals(2, PlanOrnekleri.saatsiz().saatsiz)
    }
}
