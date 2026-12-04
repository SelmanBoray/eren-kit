package dev.eren.ajanda.alarm

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.eren.ajanda.cekirdek.AjandaAlani
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ezber.plan.GonderenTuru
import dev.eren.ajanda.ezber.plan.Ileti
import dev.eren.ajanda.ezber.plan.Konusma
import dev.eren.ajanda.gozlem.GeriAlmaDurumu
import dev.eren.ajanda.gozlem.Gozlem
import dev.eren.ajanda.gozlem.KendiligindenEkleyici
import dev.eren.ajanda.gozlem.MesajPlanDefteri
import dev.eren.ajanda.gozlem.MesajPlanlari
import dev.eren.ajanda.gozlem.OtomatikDefteri
import dev.eren.ajanda.gozlem.OtomatikEkleme
import dev.eren.ajanda.gozlem.PlanAdayi
import dev.eren.ajanda.gozlem.PlanOkumasi
import dev.eren.ajanda.gozlem.SahteOtomatikCekirdek
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.ZoneId

/**
 * "Plana ekledim" bildirimi gerçek bildirim yöneticisinde (EZBER.md §4.6): kanal, başlık, satır, "Geri al" ve "Aç",
 * birden çok eklemenin tek bildirimde toplanması; bildirimden geri alma (değiştirilmiş planda önce soru, "Kaldır").
 * Konuşmalar uydurmadır.
 */
@RunWith(SahneKosucusu::class)
@Config(sdk = [35], application = Application::class)
class PlanBildirimiTest {
    private val u: Context = ApplicationProvider.getApplicationContext()
    private val nm get() = u.getSystemService(NotificationManager::class.java)
    private val ilkCekirdek = OtomatikEkleme.cekirdekKur

    private fun motoruBirak() {
        Gozlem.yurutucu.submit {}.get()
        Gozlem::class.java.getDeclaredField("ornek").apply { isAccessible = true }.set(null, null)
        MesajPlanlari.bellegiBirak()
    }

    @Before
    fun kur() = motoruBirak()

    @After
    fun kapat() {
        runCatching { MesajPlanDefteri(Gozlem.motor(u).depo).ac(false) }
        OtomatikEkleme.cekirdekKur = ilkCekirdek
        motoruBirak()
    }

    private fun ekranda(no: Int): Notification? =
        nm.activeNotifications.firstOrNull { it.tag == Bildirimler.ETIKET_EKLENEN && it.id == no }?.notification

    private fun eylemler(n: Notification) = n.actions.orEmpty().map { it.title.toString() }

    private fun idler(n: Notification, i: Int): List<String> {
        val niyet = shadowOf(n.actions[i].actionIntent).savedIntent
        return niyet.getStringArrayExtra(PlanEylemAlici.KAYITLAR)!!.toList()
    }

    @Test
    fun eklenenlerTekBildirimdeToplanirGeriAlVeAcVar() {
        val b = Bildirimler(u)
        assertTrue(b.planEklendi("k1", "Cuma 15:00 · Kurgu ile kahve"))
        val n1 = ekranda(Bildirimler.EKLENEN_ID)!!
        assertEquals(Bildirimler.KANAL_EKLENEN, n1.channelId)
        assertEquals("Eklenen planlar", nm.getNotificationChannel(Bildirimler.KANAL_EKLENEN).name)
        assertEquals("Plana ekledim", n1.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertEquals("Cuma 15:00 · Kurgu ile kahve", n1.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals(listOf("Geri al", "Aç"), eylemler(n1))
        val niyet = shadowOf(n1.actions[0].actionIntent).savedIntent
        assertEquals(PlanEylemAlici.GERI_AL, niyet.action)
        assertEquals(PlanEylemAlici::class.java.name, niyet.component!!.className)
        assertEquals(listOf("k1"), idler(n1, 0))
        assertEquals(Notification.VISIBILITY_PRIVATE, n1.visibility)
        assertTrue("kilit ekranında ad yok", "Kurgu" !in n1.publicVersion!!.extras.getCharSequence(Notification.EXTRA_TEXT).toString())

        b.planEklendi("k2", "Cumartesi 20:00 · Kurgu ile yemek")
        assertEquals(1, nm.activeNotifications.count { it.tag == Bildirimler.ETIKET_EKLENEN })
        val n2 = ekranda(Bildirimler.EKLENEN_ID)!!
        assertEquals(2, n2.number)
        assertEquals(listOf("Tümünü geri al", "Aç"), eylemler(n2))
        assertEquals(listOf("k1", "k2"), idler(n2, 0))

        b.planSatirlariniKaldir(listOf("k1"), null)
        assertEquals(listOf("k2"), idler(ekranda(Bildirimler.EKLENEN_ID)!!, 0))
        b.planSatirlariniKaldir(listOf("k2"), null)
        assertNull(ekranda(Bildirimler.EKLENEN_ID))
    }

    /**
     * Bildirimin kendi defteri ([Bildirimler.EKLENEN_DOSYA]: tarih, saat, konuşmanın adıyla başlık) özelliğin öteki
     * tablolarıyla birlikte silinir: "Mesajlardaki planlar"ı kapatmak ve bildirim kaynağının silinmesi ("Kulis geçmişini
     * sil" dahil). Ekrandaki "Plana ekledim" bildirimi de kalkar.
     */
    @Test
    fun defterKapatinVeGecmisSilinceSilinir() {
        val tercih = u.getSharedPreferences(Bildirimler.EKLENEN_DOSYA, Context.MODE_PRIVATE)
        fun defterdeAdVar() = tercih.all.values.any { "Kurgu" in it.toString() }

        MesajPlanlari.ac(u, true)
        Bildirimler(u).planEklendi("k1", "Cuma 15:00 · Kurgu ile kahve")
        assertTrue(defterdeAdVar())
        MesajPlanlari.ac(u, false)
        assertFalse("kapatınca defter silinir", defterdeAdVar())
        assertNull("kapatınca bildirim kalkar", ekranda(Bildirimler.EKLENEN_ID))

        MesajPlanlari.ac(u, true)
        Bildirimler(u).planEklendi("k2", "Cumartesi 20:00 · Kurgu ile yemek")
        assertTrue(defterdeAdVar())
        Gozlem.motor(u).kaynagiSil(dev.eren.ajanda.gozlem.Kaynak.BILDIRIM)
        assertFalse("geçmiş silinince defter silinir", defterdeAdVar())
        assertNull("geçmiş silinince bildirim kalkar", ekranda(Bildirimler.EKLENEN_ID))

        // Sonraki ekleme yalnız kendi satırını gösterir (silinen satır dönmez).
        Bildirimler(u).planEklendi("k3", "Pazar 10:00 · Kurgu ile kahvaltı")
        assertEquals(listOf("k3"), idler(ekranda(Bildirimler.EKLENEN_ID)!!, 0))
    }

    /**
     * `notify` eşzamansızdır: art arda iki eklemede sistemin etkin listesi ilkini henüz göstermeyebilir. Satırlar
     * uygulamanın defterinden kurulur; ilk satır ve kimliği düşmez. (Robolectric'te `notify` eşzamanlı: gecikme, etkin
     * listeden silmeyle taklit edilir.)
     */
    @Test
    fun artArdaEklemedeIlkSatirDusmez() {
        var t = 1_000_000L
        val b = Bildirimler(u) { t }
        b.planEklendi("k1", "Cuma 15:00 · Kurgu ile kahve")
        nm.cancelAll() // ilk gönderim sisteme henüz ulaşmadı
        t += 40
        b.planEklendi("k2", "Cumartesi 20:00 · Kurgu ile yemek")
        assertEquals(listOf("k1", "k2"), idler(ekranda(Bildirimler.EKLENEN_ID)!!, 0))
    }

    /** Geri alma ile yeni ekleme yarışı: sistem geri almadan önceki görünüşü gösterse de geri alınan satır dönmez. */
    @Test
    fun geriAlinanSatirYenidenDonmez() {
        var t = 1_000_000L
        val b = Bildirimler(u) { t }
        b.planEklendi("k1", "Cuma 15:00 · Kurgu ile kahve")
        b.planEklendi("k2", "Cumartesi 20:00 · Kurgu ile yemek")
        val eski = ekranda(Bildirimler.EKLENEN_ID)!!
        b.planSatirlariniKaldir(listOf("k1"), null)
        nm.notify(Bildirimler.ETIKET_EKLENEN, Bildirimler.EKLENEN_ID, eski) // geri almanın gönderimi henüz ulaşmadı
        t += 40
        b.planEklendi("k3", "Pazar 10:00 · Kurgu ile kahvaltı")
        assertEquals(listOf("k2", "k3"), idler(ekranda(Bildirimler.EKLENEN_ID)!!, 0))
    }

    /** Eski bir görünüşün "Geri al"ı yalnız o görünüşün planlarını taşır (sonradan eklenen planı geri almaz). */
    @Test
    fun eskiGorunusunGeriAliSonrakiPlaniTasimaz() {
        val b = Bildirimler(u)
        b.planEklendi("k1", "Cuma 15:00 · Kurgu ile kahve")
        val n1 = ekranda(Bildirimler.EKLENEN_ID)!!
        b.planEklendi("k2", "Cumartesi 20:00 · Kurgu ile yemek")
        val n2 = ekranda(Bildirimler.EKLENEN_ID)!!
        assertEquals(listOf("k1"), idler(n1, 0))
        assertEquals(listOf("k1", "k2"), idler(n2, 0))
        assertTrue(n1.actions[0].actionIntent != n2.actions[0].actionIntent)
    }

    /**
     * Kullanıcının kapattığı bildirimin satırları sonraki eklemede dönmez: kaydırma silme niyetiyle, dokunup açma
     * (otomatik kapanır, niyet yok) gönderimden [Bildirimler.YOLDA_MS] sonra ekranda olmamasıyla anlaşılır. Kapatılmış
     * bildirim geri almayla yeniden açılmaz.
     */
    @Test
    fun kapatilanBildirimSatirlariDonmez() {
        var t = 1_000_000L
        val b = Bildirimler(u) { t }
        b.planEklendi("k1", "Cuma 15:00 · Kurgu ile kahve")
        val sil = shadowOf(ekranda(Bildirimler.EKLENEN_ID)!!.deleteIntent).savedIntent
        assertEquals(PlanEylemAlici.KAPATILDI, sil.action)
        nm.cancelAll()
        b.eklenenKapatildi(sil.getLongExtra(PlanEylemAlici.NESIL, -1L))
        t += 40
        b.planEklendi("k2", "Cumartesi 20:00 · Kurgu ile yemek")
        assertEquals(listOf("k2"), idler(ekranda(Bildirimler.EKLENEN_ID)!!, 0))

        nm.cancelAll() // dokunup açtı
        t += Bildirimler.YOLDA_MS + 1
        b.planEklendi("k3", "Pazar 10:00 · Kurgu ile kahvaltı")
        assertEquals(listOf("k3"), idler(ekranda(Bildirimler.EKLENEN_ID)!!, 0))
        t += 40
        b.planEklendi("k4", "Pazar 19:00 · Kurgu ile sinema")
        nm.cancelAll()
        t += Bildirimler.YOLDA_MS + 1
        b.planSatirlariniKaldir(listOf("k3"), null)
        assertNull("kapatılmış bildirim geri almayla açılmaz", ekranda(Bildirimler.EKLENEN_ID))
    }

    @Test
    fun bildirimdenGeriAlmaDegistirilmisteOnceSorarKaldirSonraSiler() {
        val c = SahteOtomatikCekirdek()
        OtomatikEkleme.cekirdekKur = { c }
        val depo = Gozlem.motor(u).depo
        val d = MesajPlanDefteri(depo).also { it.ac(true) }
        val oto = OtomatikDefteri(depo).also { it.sec(true, System.currentTimeMillis()) }
        val motor = KendiligindenEkleyici(d, oto, { c }, Bildirimler(u))
        val simdi = System.currentTimeMillis()
        fun oku(metin: String, kim: String): String {
            val b = d.baglam(simdi, ZoneId.systemDefault())
            val l = b.takipci.isle(Konusma("k_$kim", "Kurgu $kim", false), Ileti(metin, Instant.ofEpochMilli(simdi), GonderenTuru.KARSI))
            return motor.isle(b, PlanOkumasi(l.map { PlanAdayi("com.ornek.mesaj", it) }), simdi).single()
        }
        val id1 = oku("tamam yarın 15:00'te kahve, görüşürüz", "1")
        val id2 = oku("tamam yarın 19:00'da yemek, görüşürüz", "2")
        assertEquals(listOf(id1, id2), idler(ekranda(Bildirimler.EKLENEN_ID)!!, 0))
        c.kayitlar[id2] = c.kayitlar.getValue(id2).copy(elleAlanlar = listOf(AjandaAlani.ZAMAN))

        // "Tümünü geri al": değiştirilmemiş olan silinir, değiştirilmiş olan için soru çıkar.
        val s = OtomatikEkleme.bildirimdenGeriAl(u, listOf(id1, id2), zorla = false)
        assertEquals(GeriAlmaDurumu.GERI_ALINDI, s.getValue(id1).durum)
        assertEquals(GeriAlmaDurumu.DEGISTIRILMIS, s.getValue(id2).durum)
        assertEquals(listOf("sil:$id1"), c.yazanlar())
        assertNull(ekranda(Bildirimler.EKLENEN_ID))
        val soru = ekranda(Bildirimler.SORU_ID)!!
        assertTrue(soru.extras.getCharSequence(Notification.EXTRA_TEXT).toString().endsWith("Bu planı değiştirmiştin. Yine de kaldırayım mı?"))
        assertEquals(listOf("Kaldır", "Vazgeç"), eylemler(soru))
        assertEquals(PlanEylemAlici.KALDIR, shadowOf(soru.actions[0].actionIntent).savedIntent.action)
        assertEquals(listOf(id2), idler(soru, 0))
        assertEquals("Geri aldım", ekranda(Bildirimler.BILGI_ID)!!.extras.getCharSequence(Notification.EXTRA_TITLE).toString())

        // "Kaldır": kullanıcı onayladı.
        OtomatikEkleme.bildirimdenGeriAl(u, listOf(id2), zorla = true)
        assertEquals(listOf("sil:$id1", "sil:$id2"), c.yazanlar())
        assertNull(ekranda(Bildirimler.SORU_ID))
        assertTrue(OtomatikEkleme.eklenenler(u).let { l -> l.size == 2 && l.all { it.geriAlindi } })
        assertNotNull(OtomatikEkleme.koken(u, id2))
        assertEquals(2, OtomatikEkleme.durum(u).son30GunGeriAlinan)
    }
}
