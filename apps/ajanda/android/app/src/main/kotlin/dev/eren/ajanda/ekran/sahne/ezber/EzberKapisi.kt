package dev.eren.ajanda.ekran.sahne.ezber

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import dev.eren.ajanda.ezber.Ezber
import dev.eren.ajanda.ezber.EzberDurumu
import dev.eren.ajanda.ezber.EzberMotoru
import dev.eren.ajanda.ezber.MaddeHali
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlin.coroutines.CoroutineContext

/**
 * Ezber sayfasının ve Kulis kartının motora açılan tek kapısı. Motoru ([EzberMotoru]) iki iş parçacığı bağlamıyla
 * birlikte taşır: [okumaBaglami] ([EzberMotoru.durum] ve eylemler: dosya okur, hızlı) ve [hesapBaglami]
 * ([EzberMotoru.gerekirseHesapla]: ağır; uygulamada yalnız `Ezber.yurutucu`, **asla** `Gozlem.yurutucu` ya da ana
 * iş parçacığı). Testte ikisi de `Dispatchers.Unconfined` olabilir.
 *
 * Kapı süreç boyu tektir (uygulamada `SahneEtkinligi`'nin verisi): kart ile sayfa aynı [kartOzeti]'ni görür; sayfa her
 * okuyuşta onu tazeler, kart kapanıp açılınca yeniden çizilir.
 *
 * Sayfanın kendi saklası tek bir sayıdır: son bakışın anı ([SAYFA_TABLOSU], motorun deposunda, yani
 * `noBackupFilesDir/ezber`'de: yedeğe girmez). Anahtar ya da ad saklanmaz.
 */
@Stable
class EzberKapisi(
    val motor: EzberMotoru,
    val okumaBaglami: CoroutineContext,
    val hesapBaglami: CoroutineContext,
    val saat: () -> ZonedDateTime = { ZonedDateTime.now() },
    /** Plan fişleri (EZBER.md §8.3, Z5); `null`: fiş bölümü yok (testler, önizleme). */
    val fisler: PlanFisKapisi? = null,
    /** Kendiliğinden ekleme (EZBER.md §8.4, Z7): "Son eklenenler" ve anahtar; `null`: ikisi de yok. */
    val otomatik: OtomatikKapisi? = null,
) {
    private val kilit = Any()
    private var okumaNo = 0L

    /** Kartın son bildiği özet; hiç okunmadıysa `null` (kart o sırada yalnız başlığını çizer). */
    var kartOzeti by mutableStateOf<EzberKartOzeti?>(null)
        private set

    /**
     * Motorun son hesabını (hesaplamadan) sıra numarasıyla okur: aynı anda biten iki okumadan sonra başlayanın sırası
     * büyüktür, sayfa eskisini yenisinin üstüne yazmaz. Okuma bağlamında çağır.
     */
    fun oku(): Okunan {
        // Bekleyen fiş sayısı (kartın "{n} öneri bekliyor"u): çekirdeğe ve dosyaya gider, kilidin dışında; okunamazsa 0.
        val fis = fisler?.let { runCatching { it.fisler().size }.getOrNull() } ?: 0
        return synchronized(kilit) {
            val d = motor.durum()
            val o = Okunan(d, ++okumaNo)
            kartOzeti = EzberKartOzeti.kur(d, sonBakis(), fis)
            o
        }
    }

    /** Son bakış günü (yerel); hiç bakılmadıysa `null`. */
    fun sonBakis(): LocalDate? = synchronized(kilit) {
        motor.depo.tablo(SAYFA_TABLOSU)[BAKIS]?.toLongOrNull()?.let { Instant.ofEpochMilli(it).atZone(saat().zone).toLocalDate() }
    }

    /** Sayfa açıldı ve çizildi: kartın "yeni" sayısı bundan sonra eşiği geçenleri sayar. */
    fun bakildi() = synchronized(kilit) {
        motor.depo.tabloYaz(SAYFA_TABLOSU, mapOf(BAKIS to saat().toInstant().toEpochMilli().toString()))
    }

    /** "Ezberi sil": motorun silmesi ve sayfanın kendi saklası (son bakış). */
    fun ezberiSil() = synchronized(kilit) {
        motor.ezberiSil()
        motor.depo.tabloYaz(SAYFA_TABLOSU, emptyMap())
    }

    data class Okunan(val durum: EzberDurumu, val no: Long)

    companion object {
        /** Sayfanın tablosu (motorun deposunda; motorun tablolarından ayrı). */
        const val SAYFA_TABLOSU = "ezber-sayfa"
        private const val BAKIS = "bakis"

        /** Uygulamanın kapısı: süreç başına tek motor ([Ezber.motor]), okuma `Dispatchers.IO`, hesap `Ezber.yurutucu`. */
        fun android(context: Context): EzberKapisi =
            EzberKapisi(
                Ezber.motor(context), Dispatchers.IO, Ezber.yurutucu.asCoroutineDispatcher(),
                fisler = AndroidPlanFisKapisi(context), otomatik = AndroidOtomatikKapisi(context),
            )
    }
}

/**
 * Kulis kartının gördüğü (EZBER.md §8.1).
 * @property yeni son bakıştan sonra eşiği ilk geçmiş taze madde sayısı ([dev.eren.ajanda.ezber.Madde.ilkGun] son
 *   bakış gününden sonra); hiç bakılmadıysa bütün taze maddeler. Son bakışla aynı gün doğan madde sayılmaz (o gün
 *   görülmüş olabilir): sayı eksik kalabilir, fazla olmaz.
 * @property ogrenilenGun öğreniyorsa eldeki gözlenen gün.
 * @property fis Ezber sayfasında bekleyen plan fişi (Z5); fiş kapısı yoksa ya da okunamadıysa 0.
 */
@Immutable
data class EzberKartOzeti(
    val yeni: Int,
    val toplam: Int,
    val sonBakis: LocalDate?,
    val ogrenilenGun: Int?,
    val hesaplandi: Boolean,
    val fis: Int = 0,
) {
    companion object {
        fun kur(d: EzberDurumu, sonBakis: LocalDate?, fis: Int = 0): EzberKartOzeti = EzberKartOzeti(
            yeni = d.maddeler.count { it.hal == MaddeHali.TAZE && (sonBakis == null || it.ilkGun.isAfter(sonBakis)) },
            toplam = d.maddeler.size,
            sonBakis = sonBakis,
            ogrenilenGun = d.ogreniyor?.eldekiGun,
            hesaplandi = d.hesapMs != null,
            fis = fis,
        )
    }
}

/**
 * Ezber'in kapısı; `null` iken (bağlanmamış uygulama, önizleme, Kulis'in eski testleri) Kulis kartı da Ezber katmanı
 * da hiçbir şey çizmez. Uygulamada `SahneEtkinligi` verir.
 */
val LocalEzberKapisi = staticCompositionLocalOf<EzberKapisi?> { null }
