package dev.eren.ajanda.ezber.plan

import java.time.Instant
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * §4.3 son madde: güncellenen bildirimle yeniden gelen iletiyi tanımak için parmak izi. Cihazda rastgele tuzla
 * HMAC-SHA256; metin değil, yalnız bu onaltılık özet saklanır (48 saat). Tuzu üretmek ve saklamak çağıranın işidir.
 */
object IletiParmakIzi {
    fun hesapla(tuz: ByteArray, konusmaKimligi: String, gonderen: GonderenTuru, an: Instant, metin: String): String {
        require(tuz.size >= 16) { "tuz en az 16 bayt olmalı" }
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(tuz, "HmacSHA256"))
        val girdi = listOf(konusmaKimligi, gonderen.name, an.toEpochMilli().toString(), metin).joinToString("\u0000")
        return mac.doFinal(girdi.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }
}
