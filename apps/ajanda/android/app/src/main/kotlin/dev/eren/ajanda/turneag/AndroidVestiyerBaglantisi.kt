package dev.eren.ajanda.turneag

import android.content.Context
import dev.eren.ajanda.CekirdekErisimi
import dev.eren.ajanda.cekirdek.EslesmeDurumu
import dev.eren.ajanda.kimlik.AndroidKeystoreAnahtari
import dev.eren.ajanda.kimlik.PcAnahtari
import dev.eren.ajanda.turne.TurneBaglari
import dev.eren.ajanda.turne.VestiyerEslesmesi
import dev.eren.ajanda.turne.VestiyerPcBaglantisi

/**
 * `/vestiyer` için ajanda eşleşmesi: `/gozlem`'in `AndroidPcKimligi`'nin aynısı. Eşleşme çekirdekten (yalnız
 * `Eslesti`), PC'nin anahtarı kabuğun kopyasından ([PcAnahtari]; henüz yoksa eşleşme yok sayılır: PC'nin imzası
 * doğrulanamadan hiçbir şey yollanmaz), imza cihazın Keystore anahtarıyla.
 *
 * Henüz hiçbir yere bağlı değildir (ekranlar gelene dek özellik karanlık; uygulama açılışında iş başlatılmaz).
 * Sonraki dilim: `TurneBaglari` tek örnek olarak [baglar] ile alınır, `esitle()` arka plan işinden çağrılır.
 */
class AndroidVestiyerBaglantisi(context: Context) : VestiyerPcBaglantisi {
    private val u = context.applicationContext ?: context

    override fun eslesme(): VestiyerEslesmesi? {
        val e = CekirdekErisimi.al(u).eslesmeDurumu() as? EslesmeDurumu.Eslesti ?: return null
        val spki = PcAnahtari.al(u).oku() ?: return null
        return VestiyerEslesmesi(e.deviceId, e.host, e.port, spki)
    }

    override fun imzala(veri: ByteArray): ByteArray = AndroidKeystoreAnahtari.imzala(veri)

    companion object {
        @Volatile
        private var ornek: TurneBaglari? = null

        /** Süreç başına tek [TurneBaglari] (depo kilidi ve oturum kilidi örnek başınadır). Keystore'a dokunur: ana iş parçacığında çağrılmaz. */
        fun baglar(context: Context, etiket: String?): TurneBaglari = ornek ?: synchronized(this) {
            ornek ?: TurneBaglari.ac(context, AndroidVestiyerBaglantisi(context), etiket).also { ornek = it }
        }
    }
}
