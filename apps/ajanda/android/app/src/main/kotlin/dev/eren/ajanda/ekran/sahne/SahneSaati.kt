package dev.eren.ajanda.ekran.sahne

import dev.eren.ajanda.cekirdek.Degisim
import dev.eren.ajanda.cekirdek.Gozlemci
import dev.eren.ajanda.ekran.sahne.perde.AKSAM_SAATI
import dev.eren.ajanda.ekran.sahne.perde.perdeVakti
import java.time.LocalTime

/**
 * Sahnenin günü: ışık, Spot ve Perde aynı saati paylaşır (uygulamada tek kaynak `SahneEtkinligi.Veri.saat`; testte
 * sabit an) ve günün ayrı vakitlerine düşer, aynı anda yarışmazlar:
 *
 * - **Işık** ([dev.eren.ajanda.ekran.sahne.isik]) her an yanar: Bugün'ün göğü, başın altındaki gün şeridi, levhaların
 *   gölgesi. Sahnenin kendisidir, öne çıkmaz.
 * - **Spot** ([dev.eren.ajanda.ekran.sahne.spot]) gündüz, [SPOT_SABAHI]'ndan akşama dek: Bugün'de yalnız boş anda
 *   (sıradaki saatli işe 20 dakikadan çok var) ve yoğun olmayan günde kendiliğinden yanar; yeri günün mozaiğinin
 *   altıdır (günün işlerinin önüne geçmez). Tarihsizler'de her saat çağrılabilir.
 * - **Perde** ([dev.eren.ajanda.ekran.sahne.perde]) akşam ([AKSAM_SAATI]–gece yarısı): davet, ışığın gün şeridinin
 *   gece yarısı ucunun altındadır (günün bittiği yer); perde bütün sahnenin üstünde açılır. Akşam Spot Bugün'de
 *   yanmaz: günü kapatırken yeni iş önerilmez.
 *
 * Gece yarısından sabaha ne Spot ne Perde: ışık gecedir, sahne dinlenir.
 */
object SahneSaati {
    /** Spot'un Bugün'de kendiliğinden yanabildiği ilk saat. */
    const val SPOT_SABAHI = 7

    /** Spot vakti mi: [SPOT_SABAHI] ile [AKSAM_SAATI] arası (perde vakti değil). */
    fun spotVakti(saat: LocalTime): Boolean = saat.hour >= SPOT_SABAHI && !perdeVakti(saat)
}

/**
 * Tek çekirdek gözlemcisinden iki dinleyiciye: önce bu (Bugün deposu), sonra [ek] (Spot). Çekirdeğin etki kilidi
 * altında çağrılır; ikisi de yalnız iş atar. Birinin hatası ötekini durdurmaz.
 */
internal fun Gozlemci.ileBirlikte(ek: (Degisim) -> Unit): Gozlemci {
    val ilk = this
    return object : Gozlemci {
        override fun degisti(degisim: Degisim) {
            try {
                ilk.degisti(degisim)
            } finally {
                ek(degisim)
            }
        }
    }
}
