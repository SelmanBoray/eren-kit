package dev.eren.ajanda.gozlem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.zip.Deflater
import kotlin.concurrent.thread

/**
 * İnceleme 2: PC'nin adresine PC olmayan bir şey yanıt verse de (özel ağ kapalıyken) telefonun belleği kimlik
 * doğrulanmadan önce de sonra da sınırlıdır. Gerçek OkHttp soketi elle yazılmış bir WebSocket sunucusuna karşı:
 * sınırdan büyük mesaj belleğe alınmadan kesilir, sınır mesaj başınadır, sıkıştırma istenmez ve dayatılırsa açılmaz
 * (OkHttp 4.12 `permessage-deflate` ister ve sınırsız açar). Ayrıca olay kuyruğu ve çok uzun sayı damgası.
 */
class PcKanalSinirTest {

    /** Gelen mesajların uzunluğunu ve kapanışı kaydeder (mesajın kendisini tutmaz). */
    private class Kaydedici : GozlemSoketDinleyicisi {
        val olaylar = LinkedBlockingQueue<Any>()
        override fun acildi() {
            olaylar += "acildi"
        }

        override fun mesaj(metin: String) {
            olaylar += metin.length
        }

        override fun kapandi(neden: SoketKapanisi) {
            olaylar += neden
        }

        /** Kapanışa dek gelen mesajların uzunlukları ve kapanış. */
        fun sonuna(): Pair<List<Int>, SoketKapanisi> {
            val mesajlar = ArrayList<Int>()
            while (true) {
                when (val o = olaylar.poll(20, TimeUnit.SECONDS) ?: throw AssertionError("kapanış gelmedi")) {
                    is Int -> mesajlar += o
                    is SoketKapanisi -> return mesajlar to o
                    else -> Unit
                }
            }
        }
    }

    private fun satirOku(g: InputStream): String {
        val b = ByteArrayOutputStream()
        while (true) {
            val c = g.read()
            if (c < 0 || c == '\n'.code) break
            if (c != '\r'.code) b.write(c)
        }
        return b.toString(Charsets.ISO_8859_1.name())
    }

    /**
     * Elle WebSocket sunucusu: yükseltmeyi yanıtlar ([uzanti] varsa `Sec-WebSocket-Extensions` başlığıyla), [yolla] ile
     * ham çerçeveler yazar, istemci kapatana dek bekler. [test] istemciyi portla koşar. Döner: istemcinin istek başlıkları.
     */
    private fun sunucu(uzanti: String?, yolla: (OutputStream) -> Unit, test: (Int) -> Unit): List<String> {
        val basliklar = LinkedBlockingQueue<List<String>>()
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { ss ->
            thread(isDaemon = true) {
                runCatching {
                    ss.accept().use { s ->
                        val g = s.getInputStream()
                        val satirlar = ArrayList<String>()
                        while (true) satirOku(g).takeIf { it.isNotEmpty() }?.let { satirlar += it } ?: break
                        basliklar += satirlar
                        val anahtar = satirlar.first { it.startsWith("Sec-WebSocket-Key:", ignoreCase = true) }.substringAfter(':').trim()
                        val kabul = Base64.getEncoder().encodeToString(
                            MessageDigest.getInstance("SHA-1").digest((anahtar + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray()),
                        )
                        val o = s.getOutputStream()
                        val ek = uzanti?.let { "Sec-WebSocket-Extensions: $it\r\n" } ?: ""
                        o.write("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: $kabul\r\n$ek\r\n".toByteArray())
                        o.flush()
                        try {
                            yolla(o)
                            baslik(o, 0x88, 2)
                            o.write(byteArrayOf(0x03, 0xE8.toByte()))
                            o.flush()
                            s.soTimeout = 10_000
                            while (g.read() >= 0) Unit
                        } catch (_: IOException) {
                        }
                    }
                }
            }
            test(ss.localPort)
        }
        return basliklar.poll(5, TimeUnit.SECONDS) ?: emptyList()
    }

    /** Sunucu çerçevesinin başlığı (maskesiz). */
    private fun baslik(o: OutputStream, ilk: Int, uzunluk: Long) {
        o.write(ilk)
        when {
            uzunluk < 126 -> o.write(uzunluk.toInt())
            uzunluk < 65_536 -> {
                o.write(126)
                o.write((uzunluk shr 8).toInt() and 0xff)
                o.write(uzunluk.toInt() and 0xff)
            }
            else -> {
                o.write(127)
                for (i in 7 downTo 0) o.write((uzunluk shr (8 * i)).toInt() and 0xff)
            }
        }
    }

    private fun metinCercevesi(o: OutputStream, boyut: Int) {
        baslik(o, 0x81, boyut.toLong())
        val parca = ByteArray(64 * 1024) { 'a'.code.toByte() }
        var kalan = boyut
        while (kalan > 0) {
            val n = minOf(kalan, parca.size)
            o.write(parca, 0, n)
            kalan -= n
        }
    }

    private fun kos(port: Int): Pair<List<Int>, SoketKapanisi> {
        val k = Kaydedici()
        val soket = OkHttpGozlemSoketAcici(5_000).ac("ws://127.0.0.1:$port/gozlem", k)
        try {
            return k.sonuna()
        } finally {
            soket.iptal()
        }
    }

    @Test
    fun sinirdanBuyukMesajBellegeAlinmadanKesilir() {
        sunucu(null, { metinCercevesi(it, 4 shl 20) }) { port ->
            val (mesajlar, kapanis) = kos(port)
            assertEquals("4 MiB'lık mesaj dinleyiciye ulaşmamalı", emptyList<Int>(), mesajlar)
            assertEquals(SoketKapanisi.Hata, kapanis)
        }
    }

    @Test
    fun sinirMesajBasinadirArdArdaBuyukMesajlarGelir() {
        val boyut = 700 * 1024
        sunucu(null, { o -> repeat(3) { metinCercevesi(o, boyut) } }) { port ->
            val (mesajlar, kapanis) = kos(port)
            assertEquals(listOf(boyut, boyut, boyut), mesajlar)
            assertEquals(SoketKapanisi.Kapanis(1000), kapanis)
        }
    }

    @Test
    fun sikistirmaIstenmezDayatilirsaAcilmaz() {
        // 16 MiB, sıkışınca ~16 KiB: açılırsa sınırın 16 katı belleğe girerdi.
        val d = Deflater(Deflater.BEST_COMPRESSION, true).apply { setInput(ByteArray(16 shl 20) { 'a'.code.toByte() }) }
        val cikti = ByteArrayOutputStream()
        val tampon = ByteArray(64 * 1024)
        while (true) {
            val n = d.deflate(tampon, 0, tampon.size, Deflater.SYNC_FLUSH)
            cikti.write(tampon, 0, n)
            if (n < tampon.size) break
        }
        d.end()
        val sikisik = cikti.toByteArray().let { it.copyOf(it.size - 4) } // sondaki 00 00 ff ff yollanmaz (RFC 7692)
        val istek = sunucu("permessage-deflate", { o ->
            baslik(o, 0xC1, sikisik.size.toLong())
            o.write(sikisik)
        }) { port ->
            val (mesajlar, kapanis) = kos(port)
            assertEquals("sıkıştırılmış çerçeve açılmamalı", emptyList<Int>(), mesajlar)
            assertEquals(SoketKapanisi.Hata, kapanis)
        }
        assertTrue(istek.isNotEmpty())
        assertFalse("sıkıştırma istenmemeli: $istek", istek.any { it.contains("deflate", ignoreCase = true) })
    }

    /** Yanıt seli (yanıt istenenden çok çerçeve): kuyruk birkaç çerçevede taşar, soket kesilir, kalanı tutulmaz. */
    @Test
    fun yanitSelindeKuyrukSinirli() {
        val kimlik = SahteKimlik().also { it.pcAcik = SahteGozlemServisi(it.anahtar.public).pcAcikDer }
        var gelen = 0
        var iptalAnindaGelen = -1
        val acici = GozlemSoketAcici { _, d ->
            d.acildi()
            object : GozlemSoketi {
                override fun gonder(metin: String): Boolean {
                    repeat(1_000) {
                        gelen++
                        d.mesaj("x".repeat(1_000))
                    }
                    return true
                }

                override fun kapat(kod: Int) = Unit
                override fun iptal() {
                    if (iptalAnindaGelen < 0) iptalAnindaGelen = gelen
                }
            }
        }
        val ist = PcKanalIstemcisi(BellekGozlemDeposu(), kimlik, acici, { 0L }, PcKanalAyarlari(yanitSuresiMs = 2_000))
        assertEquals(CekmeSonucu.Basarisiz(PcKanalHatasi.PROTOKOL_HATASI), ist.cek())
        assertTrue("sel sırasında soket kesilmeli (kesildiği an: $iptalAnindaGelen)", iptalAnindaGelen in 1..8)
    }

    /** Çok uzun sayı damgası (`1` ve 300 000 sıfır) kimlikten önce çözücüyü dakikalarca meşgul etmemeli. */
    @Test(timeout = 5_000)
    fun cokUzunSayiDamgasiCabukReddedilir() {
        val ham = """{"v":1,"type":"auth_challenge","server_nonce":1""" + "0".repeat(300_000) + "}"
        assertTrue(ham.length < GozlemKanali.AZAMI_ASAGI)
        assertTrue(GozlemCozucu.asagi(ham) is Cozum.Hatali)
        val ust = """{"v":1,"type":"welcome","son_sira":1""" + "0".repeat(300_000) + "e-300000}"
        assertTrue(GozlemCozucu.asagi(ust) is Cozum.Hatali)
    }
}
