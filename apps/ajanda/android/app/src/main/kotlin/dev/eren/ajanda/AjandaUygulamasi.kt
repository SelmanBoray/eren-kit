package dev.eren.ajanda

import android.app.Application
import android.util.Log
import dev.eren.ajanda.ag.BaglantiYoneticisi
import dev.eren.ajanda.gozlem.Gozlem

/**
 * Uygulama nesnesi: ön plan bağlantısının kuralını kurar (`ag/GorunurlukSayaci.kt`): herhangi bir ekran görünürken
 * bağlantı açık, hiçbiri görünmezken kapalı. Alıcılar ve işler için de açılır; kayıt yalnız bir geri çağrıdır,
 * çekirdeği ya da ağı açmaz.
 *
 * Kulis'in gözlem motoru da burada kurulur ([Gozlem.kur]): saatlik örnekleme işi (varsa dokunulmaz) ve süreç boyunca
 * şarj alıcısı. Kurulum dosya ya da çekirdek açmaz; motorun kendisi ilk okumada (Kulis açılınca) doğar. Kurulamazsa
 * uygulama yine açılır (Kulis açılınca toplar).
 */
class AjandaUygulamasi : Application() {
    override fun onCreate() {
        super.onCreate()
        BaglantiYoneticisi.izle(this)
        try {
            Gozlem.kur(this)
        } catch (e: Exception) {
            Log.w("AjandaGozlem", "gözlem kurulamadı (${e.javaClass.simpleName})")
        }
    }
}
