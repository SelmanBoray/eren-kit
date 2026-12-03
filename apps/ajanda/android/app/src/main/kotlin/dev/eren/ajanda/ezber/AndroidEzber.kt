package dev.eren.ajanda.ezber

import android.content.Context
import android.util.Log
import dev.eren.ajanda.gozlem.DosyaGozlemDeposu
import dev.eren.ajanda.gozlem.Gozlem
import java.io.File
import java.time.ZonedDateTime

/**
 * Ezber'in Android'e bağlı ince kabuğu (birim testi yok; mantık [EzberMotoru]'nda sınanır).
 *
 * Veri `noBackupFilesDir/ezber`'de durur (gözlemin `gozlem` dizininin yanında, ayrı depo: işaret yazmak Kulis'in gün
 * önbelleğini boşaltmasın): Android yedeğine, cihazdan cihaza aktarıma, dışa aktarmaya ve eşitlemeye girmez.
 * Bağlama: saatlik gözlem işi ([dev.eren.ajanda.gozlem.GozlemIsi]) her çalışmada [gunlukHesap]'ı çağırır; sayfa
 * `Ezber.motor(context)` ile motoru alır (arka iş parçacığında).
 */
object Ezber {
    private const val ETIKET = "AjandaEzber"
    const val DIZIN = "ezber"

    @Volatile
    private var ornek: EzberMotoru? = null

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

    /** Saatlik işten: günün ilk çalışmasında hesaplar. Hatayı yutar (gözlemin toplaması etkilenmez). */
    fun gunlukHesap(context: Context) {
        try {
            motor(context).gunlukHesap()
        } catch (e: Exception) {
            Log.w(ETIKET, "Ezber hesaplanamadı (${e.javaClass.simpleName})")
        }
    }
}
