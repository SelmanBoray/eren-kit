package dev.eren.ajanda.ekran.sahne.kulis.plan

import dev.eren.ajanda.ekran.sahne.kulis.KulisMetin
import dev.eren.ajanda.gozlem.TurkceMetin
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/** Notun kalemi: kurşun (olgu), kırmızı (plandan sapma), mavi (erken; plan kalemi). Renk tek başına anlam taşımaz. */
internal enum class NotTonu { KURSUN, KIRMIZI, MAVI }

/** Çizelgenin sağındaki el notu (§5.6, `elNotuKucuk`). */
internal data class PlanNotu(val metin: String, val ton: NotTonu)

/**
 * Plan ve gerçeğin metinleri (KULIS.md §5.6, §10.1, §10.7, §12). Ses suflörün: ikinci tekil, yargısız ("geç" bir
 * olgudur), sebep iddiasız; 1–9 yazıyla. Sayı ile birim arasında bölünmez boşluk ([NBSP]): el notu dar sütunda
 * "+40 / dk" diye kırılmasın. Saf; birim testli.
 */
internal object PlanMetni {
    const val NBSP = ' '

    /** Satırın TalkBack eylemi (dokununca halka plan dakikasına döner, §7.1). §10.9 listesinde yok; bkz. rapor. */
    const val HALKADA_GOSTER = "Halkada göster"

    /** Mini çizelgelerin ölçek başlığı (§5.6: planın 60 dk öncesinden 120 dk sonrasına). */
    const val OLCEK_ONCE = "−1${NBSP}sa"
    const val OLCEK_PLAN = "plan"
    const val OLCEK_SONRA = "+2${NBSP}sa"

    private val GUN_YALIN = arrayOf("pazartesi", "salı", "çarşamba", "perşembe", "cuma", "cumartesi", "pazar")
    private val GUN_YONELME = arrayOf("pazartesiye", "salıya", "çarşambaya", "perşembeye", "cumaya", "cumartesiye", "pazara")
    private val GUN_AYRILMA = arrayOf("pazartesiden", "salıdan", "çarşambadan", "perşembeden", "cumadan", "cumartesiden", "pazardan")

    // Ay adının son hecesine göre: Ocak'a/Ocak'tan, Temmuz'a/Temmuz'dan, Eylül'e/Eylül'den.
    private val AY_YONELME = arrayOf("a", "a", "a", "a", "a", "a", "a", "a", "e", "e", "a", "a")
    private val AY_AYRILMA = arrayOf("tan", "tan", "tan", "dan", "tan", "dan", "dan", "tan", "den", "den", "dan", "tan")

    // ---- saatler ------------------------------------------------------------------------------------------------

    /** Duvar saati dakikası (0..1439) → "14:00"; gece yarısı "gece yarısı" (§10.7: 00:00 yazılmaz). */
    fun saat(dk: Int): String {
        val g = Math.floorMod(dk, 1440)
        return if (g == 0) "gece yarısı" else TurkceMetin.saat(LocalTime.of(g / 60, g % 60))
    }

    /** Bitişin saati; başka güne taşmışsa önüne gün: "ertesi gün 01:10", "önceki gün 23:50". */
    fun bitisSaati(dk: Int): String {
        val gun = Math.floorDiv(dk, 1440)
        val s = saat(dk)
        return when {
            gun == 0 -> s
            gun == 1 -> "ertesi gün $s"
            gun == -1 -> "önceki gün $s"
            gun > 1 -> "${KulisMetin.sayiYaziyla(gun)} gün sonra $s"
            else -> "${KulisMetin.sayiYaziyla(-gun)} gün önce $s"
        }
    }

    // ---- satır --------------------------------------------------------------------------------------------------

    /**
     * Adın altındaki kurşun satır: "plan 14:00, bitti 14:40". [tekSatir] yanlışsa iki parça alt alta (yan yana
     * yerleşimin dar sütunu): "plan 14:00" / "bitti 14:40". Tahmini bitiş "sularında" der (motor kaydın son
     * değişiminden kestirdi).
     */
    fun planSatiri(k: PlanKalemi, sayfa: LocalDate, bugunMu: Boolean, tekSatir: Boolean): String {
        val plan = "plan$NBSP${saat(k.planDk).bolunmez()}"
        val ikinci = when (k.sonuc) {
            PlanSonucu.ZAMANINDA, PlanSonucu.GEC, PlanSonucu.ERKEN, PlanSonucu.BITTI -> k.bitisDk?.let { b ->
                "bitti$NBSP${bitisSaati(b)}" + if (k.bitisKesin) "" else " sularında"
            } ?: "bitti"
            PlanSonucu.TASINDI -> "${hedefGun(k.yeniGun, sayfa, bugunMu)} alındı"
            else -> null
        } ?: return plan
        return if (tekSatir) "$plan, $ikinci" else "$plan\n$ikinci"
    }

    /** Bitti ama bitiş saati bilinmeyen satırın notu (satır "plan 14:00, bitti" der; not nedenini söyler). */
    const val SAATI_BILINMIYOR = "saati bilinmiyor"

    /**
     * Çizelgenin sağındaki not (§5.6): "+40 dk" kırmızı, "tam vaktinde" kurşun, "20 dk erken" mavi, "açık" kurşun;
     * bitiş saati bilinmeyende "saati bilinmiyor" kurşun.
     */
    fun not(k: PlanKalemi): PlanNotu = when (k.sonuc) {
        PlanSonucu.ZAMANINDA -> PlanNotu("tam vaktinde", NotTonu.KURSUN)
        PlanSonucu.GEC -> PlanNotu(gecNotu(k.farkDk ?: 0, k.bitisDk), NotTonu.KIRMIZI)
        PlanSonucu.ERKEN -> PlanNotu(erkenNotu(k.farkDk ?: 0, k.bitisDk), NotTonu.MAVI)
        PlanSonucu.BITTI -> PlanNotu(SAATI_BILINMIYOR, NotTonu.KURSUN)
        PlanSonucu.ACIK -> PlanNotu("açık", NotTonu.KURSUN)
        PlanSonucu.ACIK_KALDI -> PlanNotu("açık kaldı", NotTonu.KURSUN)
        PlanSonucu.SIRADA -> PlanNotu("sırada", NotTonu.KURSUN)
        PlanSonucu.IPTAL -> PlanNotu("iptal", NotTonu.KURSUN)
        PlanSonucu.TASINDI -> PlanNotu("ertelendi", NotTonu.KIRMIZI)
    }

    /** "+40 dk" (ölçek içinde, ≤ 120); dışında "3 sa sonra" (yarım saate yuvarlı), takvimde ertesi gün "ertesi gün". */
    fun gecNotu(farkDk: Int, bitisDk: Int?): String {
        if (farkDk <= PlanHesap.OLCEK_SONRA_DK) return "+$farkDk${NBSP}dk"
        val gun = bitisDk?.let { Math.floorDiv(it, 1440) } ?: 0
        return when {
            gun == 1 -> "ertesi gün"
            gun > 1 -> "$gun${NBSP}gün sonra"
            else -> "${yarimSaat(farkDk)}${NBSP}sa sonra"
        }
    }

    /** "20 dk erken" (ölçek içinde, ≥ −60); dışında "2 sa erken", önceki günde "önceki gün". */
    fun erkenNotu(farkDk: Int, bitisDk: Int?): String {
        val d = -farkDk
        if (d <= PlanHesap.OLCEK_ONCE_DK) return "$d${NBSP}dk erken"
        val gun = bitisDk?.let { Math.floorDiv(it, 1440) } ?: 0
        return when {
            gun == -1 -> "önceki gün"
            gun < -1 -> "${-gun}${NBSP}gün önce"
            else -> "${yarimSaat(d)}${NBSP}sa erken"
        }
    }

    private fun yarimSaat(dk: Int): String = TurkceMetin.ondalik((dk / 30.0).roundToInt() / 2.0)

    /**
     * Adın altındaki kırmızı erteleme notu (§5.6), motorun verdiği günlerle ([PlanKalemi.tasindigiGunler]):
     * "Pazartesiden taşındı", "Pazartesi ve çarşambadan taşındı", fazlası "Dört kez taşındı: pazartesi, çarşamba ve
     * iki gün daha" (kez: motorun taşınma sayısı; iş aynı günden iki kez taşınmış olabilir). Gün yoksa (iş
     * tarihsizlerden geldi) yalnız sayı: "Bir kez ertelendi." Ertelenmemişse `null`.
     */
    fun ertelemeNotu(k: PlanKalemi, sayfa: LocalDate, bugunMu: Boolean): String? {
        val gunler = k.tasindigiGunler.sorted()
        if (gunler.isNotEmpty()) {
            val metin = when (gunler.size) {
                1 -> "${kaynakGun(gunler[0], sayfa, bugunMu, ayrilma = true)} taşındı"
                2 -> "${kaynakGun(gunler[0], sayfa, bugunMu, false)} ve ${kaynakGun(gunler[1], sayfa, bugunMu, true)} taşındı"
                else -> "${KulisMetin.sayiYaziyla(maxOf(k.ertelemeSayisi, gunler.size))} kez taşındı: ${kaynakGun(gunler[0], sayfa, bugunMu, false)}, " +
                    "${kaynakGun(gunler[1], sayfa, bugunMu, false)} ve ${KulisMetin.sayiYaziyla(gunler.size - 2)} gün daha"
            }
            return TurkceMetin.buyukBasla(metin)
        }
        if (k.ertelemeSayisi <= 0) return null
        return TurkceMetin.buyukBasla("${KulisMetin.sayiYaziyla(k.ertelemeSayisi)} kez ertelendi")
    }

    /** İşin alındığı gün, yönelme ekiyle: "yarına", "perşembeye", "3 Aralık'a", "tarihsizlere". */
    fun hedefGun(gun: LocalDate?, sayfa: LocalDate, bugunMu: Boolean): String {
        if (gun == null) return "tarihsizlere"
        val fark = ChronoUnit.DAYS.between(sayfa, gun)
        return when {
            fark == 1L -> if (bugunMu) "yarına" else "ertesi güne"
            fark == -1L -> if (bugunMu) "düne" else "önceki güne"
            fark in 2L..6L -> GUN_YONELME[gun.dayOfWeek.value - 1]
            else -> "${TurkceMetin.tarih(gun)}'${AY_YONELME[gun.monthValue - 1]}"
        }
    }

    /** İşin geldiği gün; [ayrilma] doğruysa ayrılma ekiyle ("dünden", "pazartesiden", "12 Mart'tan"). */
    fun kaynakGun(gun: LocalDate, sayfa: LocalDate, bugunMu: Boolean, ayrilma: Boolean): String {
        val geri = ChronoUnit.DAYS.between(gun, sayfa)
        return when {
            geri == 1L -> when {
                bugunMu -> if (ayrilma) "dünden" else "dün"
                else -> if (ayrilma) "önceki günden" else "önceki gün"
            }
            geri in 2L..6L -> (if (ayrilma) GUN_AYRILMA else GUN_YALIN)[gun.dayOfWeek.value - 1]
            else -> TurkceMetin.tarih(gun) + if (ayrilma) "'${AY_AYRILMA[gun.monthValue - 1]}" else ""
        }
    }

    // ---- TalkBack (§12) -----------------------------------------------------------------------------------------

    /** "Kargo teslimi. Plan 14:00, bitti 14:40, 40 dakika geç. Pazartesiden taşındı." */
    fun erisim(k: PlanKalemi, sayfa: LocalDate, bugunMu: Boolean): String {
        val plan = "Plan ${saat(k.planDk)}"
        val bitti = k.bitisDk?.let { "bitti ${bitisSaati(it)}" + if (k.bitisKesin) "" else " sularında" } ?: "bitti"
        val fark = abs(k.farkDk ?: 0)
        val durum = when (k.sonuc) {
            PlanSonucu.ZAMANINDA -> "$plan, $bitti, tam vaktinde."
            PlanSonucu.GEC -> "$plan, $bitti, ${TurkceMetin.sure(fark)} geç."
            PlanSonucu.ERKEN -> "$plan, $bitti, ${TurkceMetin.sure(fark)} erken."
            PlanSonucu.BITTI -> "$plan, $bitti, $SAATI_BILINMIYOR."
            PlanSonucu.ACIK -> "$plan, henüz bitmedi."
            PlanSonucu.ACIK_KALDI -> "$plan, açık kaldı."
            PlanSonucu.SIRADA -> "$plan, saati henüz gelmedi."
            PlanSonucu.IPTAL -> "$plan, iptal edildi."
            PlanSonucu.TASINDI -> "$plan, ${hedefGun(k.yeniGun, sayfa, bugunMu)} alındı."
        }
        val erteleme = ertelemeNotu(k, sayfa, bugunMu)?.let { " $it." }.orEmpty()
        return "${k.baslik}. $durum$erteleme"
    }

    // ---- özet ve durumlar ---------------------------------------------------------------------------------------

    /** Saatli iş yoksa bölümün tek satırı (§5.6). */
    fun bosSatir(bugunMu: Boolean): String =
        if (bugunMu) "Bugün saatli iş yok; plan ile gerçek karşılaştırılacak bir şey yok."
        else "O gün saatli iş yoktu; plan ile gerçek karşılaştırılacak bir şey kalmadı."

    /**
     * Çizelgenin altındaki dipnot: karşılaştırmaya girmeyen işler. "Saatsiz iki iş bu karşılaştırmaya girmedi.",
     * "Bitiş saati bilinmeyen bir iş bu karşılaştırmaya girmedi." ya da ikisi birden. Karşılaştırılan iş yoksa bitiş
     * saati bilinmeyenleri özet zaten söylemiştir ([ozet]); burada yinelenmez. Yoksa `null`.
     */
    fun dipnot(d: PlanDefteri): String? {
        val bilinmeyen = if (d.karsilastirilan.isEmpty()) 0 else d.saatiBilinmeyen
        val parcalar = listOfNotNull(
            if (d.saatsiz > 0) "saatsiz ${KulisMetin.sayiYaziyla(d.saatsiz)} iş" else null,
            if (bilinmeyen > 0) "bitiş saati bilinmeyen ${KulisMetin.sayiYaziyla(bilinmeyen)} iş" else null,
        )
        if (parcalar.isEmpty()) return null
        return TurkceMetin.buyukBasla(parcalar.joinToString(" ve ")) + " bu karşılaştırmaya girmedi."
    }

    /**
     * Özet (§5.6, `hikaye`): "Saatli beş işin üçü planlanan saatin 15 dakika içinde bitti." Ardından kalanlar
     * ("İkisi geç bitti; biri açık kaldı.") ve başka güne alınanlar. Süren günde "şimdilik". En çok üç cümle.
     * "15 dakika içinde": farkın mutlak değeri [PlanHesap.PAY_DK]'yı aşmayan bitişler (40 dk erken biten "içinde" değil).
     *
     * "Saatli N iş" yalnız karşılaştırılabilenleri sayar ([PlanDefteri.karsilastirilan]): bitti ama bitiş saati
     * bilinmeyen iş ne "içinde" ne "geç"tir, sayıya girmez ([dipnot] söyler). Geriye karşılaştırılacak iş kalmadıysa
     * özet yalnız bunu söyler: "Bir iş bitti; bitiş saati bilinmiyor."
     */
    fun ozet(d: PlanDefteri): String {
        val gunun = d.karsilastirilan
        val n = gunun.size
        val farklar = gunun.mapNotNull { it.farkDk }
        val ic = farklar.count { abs(it) <= PlanHesap.PAY_DK }
        val gec = farklar.count { it > PlanHesap.PAY_DK }
        val erken = farklar.count { it < -PlanHesap.PAY_DK }
        val biten = farklar.size
        val acik = gunun.count { it.sonuc == PlanSonucu.ACIK }
        val kaldi = gunun.count { it.sonuc == PlanSonucu.ACIK_KALDI }
        val sirada = gunun.count { it.sonuc == PlanSonucu.SIRADA }
        val su = d.suruyor
        val cumleler = mutableListOf<String>()

        fun kac(c: Int) = if (c == n && n > 1) "hepsi" else KulisMetin.iyelikli(c)
        val saatli = if (su) "Şimdilik saatli" else "Saatli"
        val tek = if (su) "Şimdilik tek saatli iş" else "Tek saatli iş"
        val adet = KulisMetin.sayiYaziyla(n)
        val icinde = "planlanan saatin ${PlanHesap.PAY_DK} dakika içinde"

        if (n > 0) {
            cumleler += when {
                ic == n && n == 1 -> "$tek $icinde bitti."
                ic == n -> "$saatli $adet işin hepsi $icinde bitti."
                ic > 0 -> "$saatli $adet işin ${KulisMetin.iyelikli(ic)} $icinde bitti."
                biten > 0 && n == 1 -> {
                    // Tek iş, bitti ve "içinde" değil: fark sıfır olamaz.
                    val f = farklar.first()
                    if (f > 0) "$tek planlanan saatten ${TurkceMetin.sure(f)} sonra bitti."
                    else "$tek planlanan saatten ${TurkceMetin.sure(-f)} önce bitti."
                }
                biten > 0 -> "$saatli $adet işin hiçbiri $icinde bitmedi."
                su && sirada == n -> if (n == 1) "Tek saatli işin sırası henüz gelmedi." else "Saatli $adet işin sırası henüz gelmedi."
                su -> if (n == 1) "Tek saatli iş henüz bitmedi." else "Şimdilik saatli $adet işten biten yok."
                else -> if (n == 1) "Tek saatli iş bitmedi." else "Saatli $adet işin hiçbiri bitmedi."
            }
            // Kalanlar: tek işte ilk cümle her şeyi söyledi; hiç biten yoksa açık/sırada yalnız ikisi birden varsa.
            if (n > 1) {
                val gruplar = mutableListOf<String>()
                val bittiler = listOfNotNull(
                    if (gec > 0) "${kac(gec)} geç" else null,
                    if (erken > 0) "${kac(erken)} erken" else null,
                )
                if (bittiler.isNotEmpty()) gruplar += bittiler.joinToString(", ") + " bitti"
                val acikParca = listOfNotNull(
                    if (acik > 0) "${kac(acik)} açık" else null,
                    if (kaldi > 0) "${kac(kaldi)} açık kaldı" else null,
                    if (sirada > 0) "${kac(sirada)} sırada" else null,
                )
                if (acikParca.isNotEmpty() && (biten > 0 || acikParca.size > 1)) gruplar += TurkceMetin.liste(acikParca)
                if (gruplar.isNotEmpty()) cumleler += TurkceMetin.buyukBasla(gruplar.joinToString("; ")) + "."
            }
        } else if (d.saatiBilinmeyen > 0) {
            val m = d.saatiBilinmeyen
            cumleler += TurkceMetin.buyukBasla(KulisMetin.sayiYaziyla(m)) + if (m == 1) " iş bitti; bitiş saati bilinmiyor." else " iş bitti; bitiş saatleri bilinmiyor."
        }
        val tasinanlar = d.kalemler.filter { it.sonuc == PlanSonucu.TASINDI }
        val tasinan = tasinanlar.size
        val iptal = d.kalemler.count { it.sonuc == PlanSonucu.IPTAL }
        val nereye = when {
            tasinanlar.all { it.yeniGun != null } -> "başka güne alındı"
            tasinanlar.all { it.yeniGun == null } -> "tarihsizlere alındı"
            else -> "ertelendi"
        }
        val son = listOfNotNull(
            if (tasinan > 0) "${KulisMetin.sayiYaziyla(tasinan)} iş $nereye" else null,
            if (iptal > 0) (if (tasinan > 0) "${KulisMetin.sayiYaziyla(iptal)} iş de iptal edildi" else "${KulisMetin.sayiYaziyla(iptal)} iş iptal edildi") else null,
        )
        if (son.isNotEmpty()) cumleler += TurkceMetin.buyukBasla(son.joinToString(", ")) + "."
        return cumleler.joinToString(" ")
    }

    /** Saatin içindeki boşlukları ("gece yarısı", "ertesi gün 01:10") bölünmez yapar. */
    private fun String.bolunmez(): String = replace(' ', NBSP)
}
