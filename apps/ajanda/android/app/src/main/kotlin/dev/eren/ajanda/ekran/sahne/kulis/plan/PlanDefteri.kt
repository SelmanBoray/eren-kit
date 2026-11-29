package dev.eren.ajanda.ekran.sahne.kulis.plan

import androidx.compose.runtime.Immutable
import dev.eren.ajanda.ekran.sahne.kulis.KulisGunu
import dev.eren.ajanda.ekran.sahne.kulis.PlanSatiriModeli
import dev.eren.ajanda.gozlem.IsDurumu
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/**
 * Plan ve gerçek satırının sonucu (KULIS.md §5.6). Yargı değil, olgu: kalemin rengi ve notu buradan gelir.
 * - [ZAMANINDA] / [GEC] / [ERKEN]: bitti; fark [PlanHesap.SAPMA_DK]'nın içinde, geç ya da erken.
 * - [BITTI]: bitti ama farkı bilinmiyor (motorda olmamalı; yedek).
 * - [ACIK]: süren günde saati geçmiş, bitmemiş. [SIRADA]: süren günde saati henüz gelmemiş.
 * - [ACIK_KALDI]: kapanmış günde bitmemiş. [IPTAL]: iptal edildi.
 * - [TASINDI]: bu güne planlanmıştı, başka güne (ya da tarihsizlere) alındı.
 */
internal enum class PlanSonucu { ZAMANINDA, GEC, ERKEN, BITTI, ACIK, SIRADA, ACIK_KALDI, IPTAL, TASINDI }

/**
 * Defterin bir satırı. Dakikalar duvar saati, sayfanın gece yarısından.
 * @property bitisDk bitişin duvar saati dakikası; ertesi güne taşan bitişte ≥ 1440, önceki günde < 0.
 * @property farkDk bitiş eksi plan (eksi: erken); bitmemişte `null`.
 * @property tasindigiGunler işin bu güne hangi günlerden taşındığı (eskiden yeniye). Motor bunu henüz vermiyor;
 *   boşsa erteleme [ertelemeSayisi] ile söylenir.
 * @property yeniGun [PlanSonucu.TASINDI]'da işin alındığı gün; `null` tarihsizlere alındı.
 */
@Immutable
internal data class PlanKalemi(
    val kimlik: String,
    val baslik: String,
    val planDk: Int,
    val bitisDk: Int?,
    val bitisKesin: Boolean,
    val farkDk: Int?,
    val sonuc: PlanSonucu,
    val ertelemeSayisi: Int = 0,
    val tasindigiGunler: List<LocalDate> = emptyList(),
    val yeniGun: LocalDate? = null,
)

/**
 * Bir günün plan defteri. [kalemler] yalnız saatli işler, plan saatine göre. [saatsiz]: o günün saatsiz planlı
 * işleri (karşılaştırmaya girmez, yalnız dipnotta sayılır).
 * @property suruyor bugün ve gün kapanmadı: özet "şimdilik" der, bitmemiş iş [PlanSonucu.ACIK] ya da [PlanSonucu.SIRADA].
 */
@Immutable
internal data class PlanDefteri(
    val tarih: LocalDate,
    val bugunMu: Boolean,
    val suruyor: Boolean,
    val kalemler: List<PlanKalemi>,
    val saatsiz: Int,
)

/** Bu güne planlanmışken başka güne alınan saatli iş (motorun `PlanGercek.ertelemeler`'inden). */
@Immutable
internal data class Tasinan(val kimlik: String, val baslik: String, val planDk: Int, val yeniGun: LocalDate?)

/** Plan ve gerçeğin saf hesapları: sınıflama, mini çizelgenin ölçeği, kısaltma kuralı. Birim testli. */
internal object PlanHesap {
    /** Mini çizelgenin ölçeği: planın 60 dk öncesinden 120 dk sonrasına (§5.6). */
    const val OLCEK_ONCE_DK = 60
    const val OLCEK_SONRA_DK = 120

    /** Plan çentiğinin çizelgedeki yeri (0..1): 60 / 180. */
    const val PLAN_KONUMU = OLCEK_ONCE_DK.toFloat() / (OLCEK_ONCE_DK + OLCEK_SONRA_DK)

    /** Bu kadar ya da daha çok geç: çizgi kırmızı, not "+N dk"; bu kadar erken: not "N dk erken" (§5.6). */
    const val SAPMA_DK = 10

    /** Özet cümlesinin payı: "planlanan saatin 15 dakika içinde" (motorun `ZAMANINDA_PAYI_DK`'sı). */
    const val PAY_DK = 15

    /** Satır bu sayıyı aşarsa ilk [KISA_LISTE] gösterilir ve "Hepsini göster (n)" çıkar (§5.6). */
    const val KISALTMA_SINIRI = 6
    const val KISA_LISTE = 5

    /** Farkın çizelgedeki yatay yeri (0..1); ölçek dışında kenara yapışır. */
    fun konum(farkDk: Int): Float =
        ((farkDk + OLCEK_ONCE_DK).toFloat() / (OLCEK_ONCE_DK + OLCEK_SONRA_DK)).coerceIn(0f, 1f)

    /** −1: ölçeğin solunda (60 dk'dan erken), 1: sağında (120 dk'dan geç), 0: içinde. */
    fun olcekDisi(farkDk: Int): Int = when {
        farkDk < -OLCEK_ONCE_DK -> -1
        farkDk > OLCEK_SONRA_DK -> 1
        else -> 0
    }

    /** Kapalıyken gösterilecek satır sayısı. */
    fun gosterilen(toplam: Int, acik: Boolean): Int = if (!acik && toplam > KISALTMA_SINIRI) KISA_LISTE else toplam

    /** Bitmiş işin farkına göre sonucu. */
    fun bitisSonucu(farkDk: Int): PlanSonucu = when {
        farkDk >= SAPMA_DK -> PlanSonucu.GEC
        farkDk <= -SAPMA_DK -> PlanSonucu.ERKEN
        else -> PlanSonucu.ZAMANINDA
    }

    /**
     * Arayüz modelinden defter. [bitisDuvar]: kimliğe göre bitişin duvar saati dakikası (yaz saati günlerinde modelin
     * geçen süreye göre [PlanSatiriModeli.bitisDk]'sından doğru); yoksa model kullanılır.
     */
    fun defter(
        tarih: LocalDate,
        bugunMu: Boolean,
        suruyor: Boolean,
        simdiDk: Int?,
        satirlar: List<PlanSatiriModeli>,
        bitisDuvar: Map<String, Int> = emptyMap(),
        tasinanlar: List<Tasinan> = emptyList(),
    ): PlanDefteri {
        val saatli = satirlar.mapNotNull { s ->
            val plan = s.planDk ?: return@mapNotNull null
            val bitis = if (s.durum == IsDurumu.TAMAM) bitisDuvar[s.kimlik] ?: s.bitisDk else null
            val fark = if (s.durum == IsDurumu.TAMAM) s.farkDk ?: bitis?.let { it - plan } else null
            val sonuc = when (s.durum) {
                IsDurumu.IPTAL -> PlanSonucu.IPTAL
                IsDurumu.TAMAM -> fark?.let(::bitisSonucu) ?: PlanSonucu.BITTI
                IsDurumu.ACIK -> when {
                    !suruyor -> PlanSonucu.ACIK_KALDI
                    simdiDk != null && simdiDk < plan -> PlanSonucu.SIRADA
                    else -> PlanSonucu.ACIK
                }
            }
            PlanKalemi(s.kimlik, s.baslik, plan, bitis, s.bitisKesin, fark, sonuc, s.ertelemeSayisi)
        }
        val gunun = saatli.map { it.kimlik }.toSet()
        val tasinan = tasinanlar.filter { it.kimlik !in gunun && it.yeniGun != tarih }.map { t ->
            PlanKalemi(t.kimlik, t.baslik, t.planDk, null, false, null, PlanSonucu.TASINDI, yeniGun = t.yeniGun)
        }
        return PlanDefteri(
            tarih = tarih,
            bugunMu = bugunMu,
            suruyor = suruyor,
            kalemler = (saatli + tasinan).sortedWith(compareBy({ it.planDk }, { it.baslik })),
            saatsiz = satirlar.count { it.planDk == null && it.durum != IsDurumu.IPTAL },
        )
    }

    /** Kulis gününden defter; ajanda kaynağı kapalıysa (`plan == null`) `null`: bölüm hiç çizilmez. */
    fun defter(gun: KulisGunu, simdi: ZonedDateTime): PlanDefteri? {
        val satirlar = gun.plan ?: return null
        val dilim = gun.gorunum.halka.dilim
        val suruyor = gun.bugunMu && !gun.kapanmis
        val simdiDk = if (suruyor) simdi.withZoneSameInstant(dilim).let { it.hour * 60 + it.minute } else null
        val ham = gun.gorunum.plan
        val bitisDuvar = ham?.satirlar.orEmpty().mapNotNull { s -> s.bitisMs?.let { s.kimlik to duvarDakikasi(it, gun.tarih, dilim) } }.toMap()
        val tasinanlar = ham?.ertelemeler.orEmpty().mapNotNull { e ->
            val eski = e.eskiPlanMs?.let { Instant.ofEpochMilli(it).atZone(dilim) } ?: return@mapNotNull null
            // Saatsiz işin planı gece yarısıdır (motorun `planAni`'si); saatli sayılmaz.
            if (eski.toLocalDate() != gun.tarih || eski.toLocalTime() == LocalTime.MIDNIGHT) return@mapNotNull null
            Tasinan(e.kimlik, e.baslik, eski.hour * 60 + eski.minute, e.yeniPlanMs?.let { Instant.ofEpochMilli(it).atZone(dilim).toLocalDate() })
        }
        return defter(gun.tarih, gun.bugunMu, suruyor, simdiDk, satirlar, bitisDuvar, tasinanlar)
    }

    /** Bir anın [tarih]'in gece yarısından duvar saati dakikası (başka günse ±1440 kaydırılmış). */
    fun duvarDakikasi(ms: Long, tarih: LocalDate, dilim: ZoneId): Int {
        val z = Instant.ofEpochMilli(ms).atZone(dilim)
        val gun = ChronoUnit.DAYS.between(tarih, z.toLocalDate()).toInt()
        return gun * 1440 + z.hour * 60 + z.minute
    }
}
