package dev.eren.ajanda.gozlem

import dev.eren.ajanda.ag.TestWsSunucusu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

/**
 * Gerçek OkHttp soketi ([OkHttpGozlemSoketAcici]) geri döngü adresinde: tam bir çekme (sahte servisin mantığı
 * gerçek WebSocket üstünde), eski servisin HTTP 404'ü ve kapalı port.
 */
class PcKanalGercekSoketTest {
    @Test
    fun gercekSoketteTamCekme() {
        val kimlik = SahteKimlik()
        val servis = SahteGozlemServisi(kimlik.anahtar.public).also { kimlik.pcAcik = it.pcAcikDer }
        repeat(7) { servis.yaz(PcDilimi(1_790_000_000_000L + it * 60_000L, 1_790_000_060_000L + it * 60_000L, "code.exe", "Visual Studio Code", "uretkenlik")) }
        TestWsSunucusu().use { sunucu ->
            kimlik.host = "127.0.0.1"
            kimlik.port = sunucu.port
            val pompa = thread(isDaemon = true) {
                if (!sunucu.baglantiyiBekle()) return@thread
                val oturum = servis.Oturum()
                while (true) {
                    val m = sunucu.gelen(3_000) ?: break
                    for (y in oturum.isle(m)) when (y) {
                        is SahteGozlemServisi.Yanit.Metin -> sunucu.gonder(y.m)
                        is SahteGozlemServisi.Yanit.Kapat -> sunucu.kapat(y.kod)
                        else -> Unit
                    }
                }
            }
            val depo = BellekGozlemDeposu()
            val ist = PcKanalIstemcisi(depo, kimlik, OkHttpGozlemSoketAcici(5_000), { servis.saatMs }, PcKanalAyarlari(yanitSuresiMs = 5_000, azami = 3))
            assertEquals(CekmeSonucu.Tamam(7, 4, true), ist.cek())
            assertEquals(7, ist.defter.kayitlar(0, Long.MAX_VALUE / 4).size)
            assertEquals(1000, sunucu.kapanisKodlari.poll(5, java.util.concurrent.TimeUnit.SECONDS))
            assertTrue(servis.gecersizler.isEmpty())
            pompa.join(5_000)
        }
    }

    @Test
    fun eskiServis404VeKapaliPort() {
        val kimlik = SahteKimlik().also { it.pcAcik = SahteGozlemServisi(it.anahtar.public).pcAcikDer; it.host = "127.0.0.1" }
        ServerSocket(0, 4, InetAddress.getLoopbackAddress()).use { ss ->
            thread(isDaemon = true) {
                runCatching {
                    ss.accept().use { s ->
                        val r = s.getInputStream().bufferedReader()
                        while (r.readLine().orEmpty().isNotEmpty()) Unit
                        s.getOutputStream().write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                        s.getOutputStream().flush()
                    }
                }
            }
            kimlik.port = ss.localPort
            val ist = PcKanalIstemcisi(BellekGozlemDeposu(), kimlik, OkHttpGozlemSoketAcici(5_000), { 0L }, PcKanalAyarlari(yanitSuresiMs = 5_000))
            assertEquals(CekmeSonucu.Basarisiz(PcKanalHatasi.SERVIS_ESKI), ist.cek())
            assertEquals(PcKanalOzeti.SERVIS_ESKI, ist.durum().ozet)
        }
        val kapali = ServerSocket(0, 1, InetAddress.getLoopbackAddress()).let { val p = it.localPort; it.close(); p }
        kimlik.port = kapali
        val ist = PcKanalIstemcisi(BellekGozlemDeposu(), kimlik, OkHttpGozlemSoketAcici(2_000), { 0L }, PcKanalAyarlari(yanitSuresiMs = 3_000))
        assertEquals(CekmeSonucu.Basarisiz(PcKanalHatasi.ULASILAMADI), ist.cek())
    }
}
