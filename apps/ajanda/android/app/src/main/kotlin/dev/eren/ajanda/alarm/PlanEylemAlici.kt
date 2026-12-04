package dev.eren.ajanda.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.eren.ajanda.gozlem.OtomatikEkleme

/**
 * "Plana ekledim" bildiriminin eylemleri (EZBER.md §4.6 adım 4): "Geri al" / "Tümünü geri al", değiştirilmiş planın
 * sorusunda "Kaldır" ve "Vazgeç"; bildirimin kaydırılıp kapatılması (defter boşalır). `goAsync`, arka plan iş parçacığında; süreç soğuk başlayabilir (çekirdek burada açılır).
 * Dışa kapalıdır (yalnız uygulamanın kendi bekleyen niyetleri ulaşır).
 */
class PlanEylemAlici : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val eylem = intent.action ?: return
        if (eylem != GERI_AL && eylem != KALDIR && eylem != VAZGEC && eylem != KAPATILDI) return
        val idler = intent.getStringArrayExtra(KAYITLAR)?.toList().orEmpty()
        val uygulama = context.applicationContext
        val bekleyen = goAsync()
        AlarmIsParcacigi.calistir(
            bitir = { bekleyen.finish() },
            hata = { Log.w(AlarmAlici.ETIKET, "plan eylemi işlenemedi (${it.javaClass.simpleName})") },
        ) {
            if (eylem == KAPATILDI) {
                Bildirimler(uygulama).eklenenKapatildi(intent.getLongExtra(NESIL, -1L))
            } else if (eylem == VAZGEC) {
                Bildirimler(uygulama).soruyuKapat()
            } else if (idler.isNotEmpty()) {
                OtomatikEkleme.bildirimdenGeriAl(uygulama, idler, zorla = eylem == KALDIR)
            }
        }
    }

    companion object {
        const val GERI_AL = "dev.eren.ajanda.plan.GERI_AL"
        const val KALDIR = "dev.eren.ajanda.plan.KALDIR"
        const val VAZGEC = "dev.eren.ajanda.plan.VAZGEC"

        /** "Plana ekledim" bildirimi kaydırılıp kapatıldı (silme niyeti); defter boşalır. */
        const val KAPATILDI = "dev.eren.ajanda.plan.KAPATILDI"

        /** Niyet ekstrası: niyeti taşıyan gösterimin sırası (`Long`). */
        const val NESIL = "dev.eren.ajanda.plan.NESIL"

        /** Niyet ekstrası: kayıt kimlikleri (`String[]`). */
        const val KAYITLAR = "dev.eren.ajanda.plan.KAYITLAR"
    }
}
