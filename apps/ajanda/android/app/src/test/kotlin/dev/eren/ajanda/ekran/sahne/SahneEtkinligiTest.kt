package dev.eren.ajanda.ekran.sahne

import android.app.Application
import android.os.Looper
import dev.eren.ajanda.alarm.HatirlatmaDurumu
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Sahne etkinliği açılışta bildirim izni **istemez** (Android 13+; izin yokken bile): izin anı hatırlatmalı kayıt
 * kaydedildiğinde gelir (eski arayüzle ortak izin planı). Etkinlik gerçekten kurulur, öne gelir ve döner; ekran
 * dönüşünden sonra da istenmez.
 */
@RunWith(SahneKosucusu::class)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class SahneEtkinligiTest {
    @Test
    fun acilistaBildirimIzniIstenmez() {
        val kurucu = Robolectric.buildActivity(SahneEtkinligi::class.java).setup()
        val e = kurucu.get()
        shadowOf(Looper.getMainLooper()).idle()
        // Sınamanın anlamı: izin gerçekten yok, eski açılış yolu burada isterdi.
        assertTrue(HatirlatmaDurumu.bildirimIzniIstenmeli(e))
        assertNull(shadowOf(e).lastRequestedPermission)

        // Arka plandan dönüş ve ekran dönüşü.
        kurucu.pause().stop().restart().start().resume()
        val donmus = kurucu.recreate().get()
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(shadowOf(donmus).lastRequestedPermission)
        kurucu.pause().stop().destroy()
    }
}
