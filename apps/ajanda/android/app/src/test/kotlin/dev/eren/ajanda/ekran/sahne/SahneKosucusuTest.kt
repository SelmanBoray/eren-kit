package dev.eren.ajanda.ekran.sahne

import android.app.Application
import dev.eren.ajanda.cekirdek.Cekirdek
import dev.eren.ajanda.cekirdek.KayitTuru
import dev.eren.ajanda.cekirdek.varsayilanHatirlatmalar
import dev.eren.ajanda.ekran.CekirdekYuzu
import dev.eren.ajanda.ekran.KayitFormu
import dev.eren.ajanda.ekran.TestAlarm
import dev.eren.ajanda.ekran.TestKimlik
import dev.eren.ajanda.kabuk.JavaZaman
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.internal.bytecode.SandboxClassLoader
import java.time.LocalDate
import java.time.ZoneId

/**
 * [SahneKosucusu]: Robolectric kum havuzunda UniFFI bağlamaları JVM'deki tek kopyadan gelir (kum havuzu kendi
 * kopyasını yüklerse Rust'taki süreç başına tek geri çağrı tablosu o kopyaya geçer ve aynı JVM'deki öteki gerçek
 * çekirdek testleri "beklenmeyen kabuk hatası" ile düşer). Kum havuzunda gerçek çekirdek açılıp kabuk geri çağrısı
 * gerektiren bir yazma yapılır; sonra bağlamaların tek kopya olduğu doğrulanır.
 */
@RunWith(SahneKosucusu::class)
@Config(sdk = [35], application = Application::class)
class SahneKosucusuTest {
    @get:Rule
    val gecici = TemporaryFolder()

    @Test
    fun baglamalarKumHavuzunaAlinmaz() {
        // Sınamanın anlamı: bu sınıf gerçekten kum havuzunda.
        assertTrue(javaClass.classLoader is SandboxClassLoader)
        assertFalse(Cekirdek::class.java.classLoader is SandboxClassLoader)
        assertFalse(KayitTuru::class.java.classLoader is SandboxClassLoader)

        Cekirdek.ac(gecici.newFile("kosucu.sqlite3").absolutePath, TestKimlik(), JavaZaman, TestAlarm()).use { c ->
            val yuz = CekirdekYuzu.Gercek(c)
            val f = KayitFormu.yeni(KayitTuru.GOREV, LocalDate.now(), ZoneId.systemDefault().id, varsayilanHatirlatmalar())
                .copy(baslik = "Kum havuzunda görev")
            // `ekle` kimlik kabuğunu (rastgele) geri çağırır.
            val id = c.ekle(yuz.govdeyiHazirla(f.govde()), dev.eren.ajanda.cekirdek.GirdiYolu.ELLE)
            assertEquals("Kum havuzunda görev", c.kayit(id)?.kayit?.baslik)
        }
    }
}
