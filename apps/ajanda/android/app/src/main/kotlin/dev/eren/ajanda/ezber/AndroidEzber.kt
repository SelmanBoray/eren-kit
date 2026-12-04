package dev.eren.ajanda.ezber

import android.content.Context
import android.os.Process
import android.util.Log
import dev.eren.ajanda.gozlem.DosyaGozlemDeposu
import dev.eren.ajanda.gozlem.Gozlem
import dev.eren.ajanda.gozlem.Kaynak
import java.io.File
import java.time.ZonedDateTime
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Ezber'in Android'e bağlı ince kabuğu (birim testi yok; mantık [EzberMotoru]'nda sınanır).
 *
 * Veri `noBackupFilesDir/ezber`'de durur (gözlemin `gozlem` dizininin yanında, ayrı depo: işaret yazmak Kulis'in gün
 * önbelleğini boşaltmasın): Android yedeğine, cihazdan cihaza aktarıma, dışa aktarmaya ve eşitlemeye girmez.
 *
 * Bağlama:
 * - Saatlik gözlem işi ([dev.eren.ajanda.gozlem.GozlemIsi]) toplamadan sonra [gunlukHesapArkada]'yı çağırır.
 * - Gözlem motoru bir kaynağın verisini silince ("Kulis geçmişini sil" dahil) [kaynakSilindi] (motor kurulurken
 *   `Gozlem.motor`'da bağlanır).
 * - Sayfa (Z2) `Ezber.motor(context)` ile motoru alır; [EzberMotoru.durum] ve eylemler herhangi bir arka iş
 *   parçacığında, **hesap** ([EzberMotoru.gerekirseHesapla]) yalnız [yurutucu]'da: `Gozlem.yurutucu`'da asla (Kulis'in
 *   çizimi o tek iş parçacığını bekler; soğuk süreçte hesap yüzlerce günü ham satırlardan kurar).
 */
object Ezber {
    private const val ETIKET = "AjandaEzber"
    const val DIZIN = "ezber"

    @Volatile
    private var ornek: EzberMotoru? = null

    /**
     * Ezber hesabının tek iş parçacığı (düşük öncelik): hesaplar sırayla, Kulis'in `Gozlem.yurutucu`'sundan ayrı.
     * Gözlem motorunun okuyan çağrıları iş parçacığı güvenlidir; iki iş parçacığı aynı soğuk günü aynı anda kurabilir
     * (iş tekrarlanır, sonuç aynı), birbirini beklemez.
     */
    val yurutucu: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            r.run()
        }, "ajanda-ezber").apply { isDaemon = true }
    }

    fun motor(context: Context, saat: () -> ZonedDateTime = { ZonedDateTime.now() }): EzberMotoru =
        ornek ?: synchronized(this) {
            ornek ?: kur(context.applicationContext, saat).also { ornek = it }
        }

    private fun kur(u: Context, saat: () -> ZonedDateTime): EzberMotoru = EzberMotoru(
        depo = DosyaGozlemDeposu(File(u.noBackupFilesDir, DIZIN)),
        girdi = { EzberGozlem.girdi(Gozlem.motor(u)) },
        kaynakBasi = { EzberGozlem.kaynakBasi(Gozlem.motor(u)) },
        saat = saat,
        hamVeri = EzberGozlem.HamVeri { Gozlem.motor(u) },
    )

    /** Günün ilk çalışmasında hesaplar (çağıranın iş parçacığında). Hatayı yutar (gözlemin toplaması etkilenmez). */
    fun gunlukHesap(context: Context) {
        try {
            motor(context).gunlukHesap()
        } catch (e: Exception) {
            Log.w(ETIKET, "Ezber hesaplanamadı (${e.javaClass.simpleName})")
        }
    }

    /** Saatlik işten: [gunlukHesap]'ı [yurutucu]'ya koyar, hemen döner; [bitince] hesap bitince (hata olsa da) çağrılır. */
    fun gunlukHesapArkada(context: Context, bitince: () -> Unit) {
        val u = context.applicationContext
        yurutucu.execute {
            try {
                gunlukHesap(u)
            } finally {
                bitince()
            }
        }
    }

    /** Gözlem motorundan: [k]'nin verisi silindi; Ezber'in deposundan o kaynağa dayananlar hemen silinir. Hatayı yutar. */
    fun kaynakSilindi(context: Context, k: Kaynak) {
        // Plan tabloları bildirim kaynağıyla silindi; bellekteki bağlam (bekleyen teklifler, izler, tuz) da bırakılır.
        // "Plana ekledim" bildiriminin defteri (tarih, saat, konuşmanın adı) ve ekrandaki bildirimi de tablolarla gider.
        if (k == Kaynak.BILDIRIM) {
            dev.eren.ajanda.gozlem.MesajPlanlari.bellegiBirak()
            try {
                dev.eren.ajanda.alarm.Bildirimler.eklenenleriSil(context)
            } catch (e: Exception) {
                Log.w(ETIKET, "Eklenen bildirimi defteri silinemedi (${e.javaClass.simpleName})")
            }
        }
        try {
            motor(context).kaynakSilindi(k)
        } catch (e: Exception) {
            Log.w(ETIKET, "Ezber'den kaynak silinemedi (${e.javaClass.simpleName})")
        }
    }
}
