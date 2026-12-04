package dev.eren.ajanda.gozlem

import android.app.Application
import android.app.Notification
import android.app.Person
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.ZoneId

/**
 * [MesajOkuyucu]'nun davranışı (EZBER.md §4.1): kod, şifre, OTP sözcüğü geçen ileti tanıyıcıya da parmak izine de
 * verilmez; büyük harfle ve Türkçe İ ile yazılmış olsa bile. Parmak izi 48 saat diskte durur ve tuz aynı dizindedir:
 * kısa bir kodun izi denenerek bulunabilirdi. İletiler uydurmadır.
 */
@RunWith(SahneKosucusu::class)
@Config(sdk = [35], application = Application::class)
class MesajOkuyucuDavranisTest {
    private val u: Context = ApplicationProvider.getApplicationContext()
    private val depo = BellekGozlemDeposu()
    private val d = MesajPlanDefteri(depo).also { it.ac(true) }
    private val simdi = System.currentTimeMillis()

    @After
    fun kapat() = d.ac(false)

    private fun bildirim(vararg metinler: String): Notification {
        val ben = Person.Builder().setName("Ben").setKey("ben").build()
        val karsi = Person.Builder().setName("Kurgu Banka").setKey("k1").build()
        val stil = Notification.MessagingStyle(ben)
        metinler.forEachIndexed { i, m -> stil.addMessage(Notification.MessagingStyle.Message(m, simdi - (metinler.size - i) * 60_000L, karsi)) }
        return Notification.Builder(u, "kanal").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Kurgu Banka")
            .setCategory(Notification.CATEGORY_MESSAGE).setStyle(stil).build()
    }

    private fun islenen(metin: String): Int {
        val b = d.baglam(simdi, ZoneId.systemDefault())
        MesajOkuyucu.oku(bildirim(metin), "com.ornek.sms", simdi, null, null, b)
        return b.gorulen.size
    }

    @Test
    fun kodIletisiHicIslenmez() {
        assertEquals("düz ileti işlenir (sınama bir şey görüyor)", 1, islenen("yarın 15:00'te görüşürüz"))
        for (m in listOf(
            "ŞİFRENİZ 482913, yarın 15:00'e kadar geçerlidir",
            "Tek kullanımlık ŞİFRE: 482913",
            "DOĞRULAMA KODUNUZ 482913",
            "Sifre 482913 yarın 10:00",
            "OTP 482913",
            "PAROLA 482913",
        )) assertEquals(m, 0, islenen(m))
    }

    @Test
    fun kodIletisiTanimaDaGirmez() {
        val b = d.baglam(simdi, ZoneId.systemDefault())
        val o = MesajOkuyucu.oku(bildirim("ŞİFRENİZ 482913, tamam yarın 15:00'te görüşürüz"), "com.ornek.sms", simdi, null, null, b)
        assertTrue(o!!.adaylar.isEmpty())
    }
}
