package dev.eren.ajanda.ekran.sahne.kulis.kocan

import dev.eren.ajanda.ekran.sahne.kulis.KaynakHali
import dev.eren.ajanda.ekran.sahne.kulis.KulisGunu
import dev.eren.ajanda.ekran.sahne.kulis.KulisSayfalari
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaPcEsleyici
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
 * - Açılış farkı uyanık saatlerdeki en uzun telefonsuz ara: motorun hesabı
 *   ([dev.eren.ajanda.gozlem.GunOzeti.enUzunOdakDk]; 06:00 sonrası, uyku dışı), rekor damgasındaki "telefonsuz ara"
 *   ile aynı sayı. [ARA_ESIGI_DK]'dan kısaysa dünle karşılaştırma.
 * - Adım farkı dünle. Adım yaklaşıksa ([Kocanlar.adimYaklasik]: motorun belirsiz payı günün adımının onda birini
 *   aşıyor) sayı yuvarlanır, ad "adım, yaklaşık" olur ve fark satırı kıyas yerine nedenini söyler; dünün sayısı
 *   yaklaşıksa bugün onunla kıyaslanmaz. Arka yüzün çubukları ve ortalaması motorun sayılarıyla kalır (gün sınırındaki
 *   belirsiz adım komşu iki günün toplamında yine vardır). İş koçanı "biten planlı / planlı" ([Kocanlar.planliBiten]), farkı kalan planlı iş
 *   ([Kocanlar.kalan]); ikisi de modelden.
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
        val kullanim = sayfalar.kaynaklar.kullanim
        // Bilgisayar koçanı yalnız halkada bilgisayar izi olan günde (kaynak çalışıyor ve gün gözlemin başından sonra).
        val pcVar = HalkaPcEsleyici.esle(gun.gorunum) != null
        return KocanTuru.entries.filter { it != KocanTuru.PC || pcVar }.map { tur ->
            val (deger, payda) = when (tur) {
                KocanTuru.EKRAN -> k.ekranDk to null
                KocanTuru.ACILIS -> k.acilis to null
                KocanTuru.ADIM -> (if (k.adimYaklasik) k.adim?.let(KocanMetni::yaklasikAdim) else k.adim) to null
                KocanTuru.IS -> {
                    val planli = k.planli?.takeIf { it > 0 }
                    if (planli != null) (k.planliBiten ?: k.biten) to planli else k.biten to null
                }
                // `null`: günün hiçbir anı bilgisayardan bilinmiyor ("—"; sıfır değil).
                KocanTuru.PC -> gun.gorunum.ozet.pc?.dk to null
            }
            val kaynak = when (tur) {
                KocanTuru.EKRAN, KocanTuru.ACILIS -> kullanim
                KocanTuru.ADIM -> sayfalar.kaynaklar.adim
                KocanTuru.IS, KocanTuru.PC -> KaynakHali.ACIK
            }
            val eksik = if (deger == null) kaynak.takeIf { it != KaynakHali.ACIK } else null
            val yaklasik = tur == KocanTuru.ADIM && k.adimYaklasik && deger != null
            val farkYaz = { sure: (Int) -> String -> if (deger == null) null else fark(tur, deger, payda, gun, gunler, sure, yaklasik) }
            KocanModeli(
                tur = tur,
                deger = deger,
                payda = payda,
                ad = KocanMetni.ad(tur, yaklasik),
                fark = farkYaz(KocanMetni::sureBolunmez),
                eksik = eksik,
                gecmis = if (deger == null) null else gecmis(tur, gun, gunler),
                okunus = KocanMetni.okunus(tur, deger, payda, farkYaz(KocanMetni::sureUzun), eksik, yaklasik),
                yaklasik = yaklasik,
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
        yaklasik: Boolean,
    ): String? {
        val dun = gunler[gun.tarih.minusDays(1)]
        return when (tur) {
            KocanTuru.EKRAN -> haftalikOrtalama(gun.tarih, gunler) { it.ekranDk }
                ?.let { KocanMetni.ekranFarki(deger, it, gun.kapanmis, sure) }
            KocanTuru.ACILIS -> {
                // Modelin koçan sayılarında yok; motorun günlük özetinden (yeniden hesaplanmaz).
                val ara = gun.gorunum.ozet.enUzunOdakDk
                when {
                    ara != null && ara >= ARA_ESIGI_DK -> KocanMetni.araFarki(ara, sure)
                    else -> dun?.takeIf { it.tamamlandi }?.elAlma?.let { KocanMetni.acilisDunFarki(deger, it, gun.kapanmis) }
                }
            }
            // Yaklaşık sayı dünle kıyaslanmaz (fark belirsizlikten küçük olabilir); dünün sayısı yaklaşıksa da.
            KocanTuru.ADIM -> when {
                yaklasik -> KocanMetni.adimYaklasikNotu(gun.kapanmis)
                else -> dun?.takeIf { it.tamamlandi }?.adimGuvenilir?.let { KocanMetni.adimFarki(deger, it, gun.kapanmis) }
            }
            // Günün en uzun uygulaması (proje ve commit K6'da).
            KocanTuru.PC -> gun.gorunum.ozet.pc?.enCok?.firstOrNull()?.takeIf { it.dakika >= 1 }?.let { KocanMetni.pcFarki(it.ad, it.dakika, sure) }
            KocanTuru.IS -> {
                if (payda == null) return null
                val kalan = gun.kocanlar.kalan ?: (payda - deger)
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
        KocanTuru.PC -> { g -> g.pc?.dk }
    }

    /** Geçmiş günler tarihe göre; koçanın günü kendi görünümünden (en taze sayılar). */
    private fun gunHaritasi(gun: KulisGunu, gecmis: List<GunOzeti>): Map<LocalDate, GunOzeti> =
        gecmis.associateBy { it.tarih } + (gun.tarih to gun.gorunum.ozet)
}
