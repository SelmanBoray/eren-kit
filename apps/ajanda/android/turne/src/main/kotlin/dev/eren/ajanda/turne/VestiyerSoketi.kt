package dev.eren.ajanda.turne

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import javax.net.SocketFactory

/** Tek WebSocket bağlantısı (metin çerçeveleri). */
internal interface VestiyerSoketi {
    fun gonder(metin: String): Boolean
    fun kapat(kod: Int)
    fun iptal()
}

internal interface VestiyerSoketDinleyicisi {
    fun acildi()
    fun mesaj(metin: String)

    /** İkili çerçeve: sözleşmede yok (§10: 1003 ile kapatılır). */
    fun ikili()
    fun kapandi(neden: VestiyerKapanis)
}

internal sealed interface VestiyerKapanis {
    /** Karşı taraf kapanış çerçevesi yolladı. */
    class Kapanis(val kod: Int) : VestiyerKapanis

    /** Yükseltme HTTP 404 ile reddedildi: servis `/vestiyer`'i tanımıyor (eski servis). */
    object YolYok : VestiyerKapanis

    /** Bağlanılamadı, G/Ç hatası ya da gelen mesaj sınırı aşıldı. */
    object Hata : VestiyerKapanis
}

internal fun interface VestiyerSoketAcici {
    fun ac(adres: String, dinleyici: VestiyerSoketDinleyicisi): VestiyerSoketi
}

/**
 * OkHttp WebSocket'i (JVM'de de çalışır; uçtan uca testler gerçek soketle sınar). `/gozlem` istemcisinin
 * (`app/.../gozlem/AndroidPcKanali.kt`) incelemelerde düzeltilen kararlarının aynısı, baştan:
 * - Vekil yok, yönlendirme izlenmez, bağlantı yeniden denenmez. Ping 30 s (§10).
 * - `permessage-deflate` istenmez; karşı taraf dayatırsa uzantı başlığı OkHttp'ye gösterilmez, sıkıştırılmış çerçeve
 *   "beklenmeyen rsv1" ile bağlantıyı düşürür (OkHttp 4.12'nin açıcısı sınırsızdır: sıkıştırılmış çerçeve bombası).
 * - OkHttp'nin gelen mesaj sınırı yoktur, mesajı bütünüyle belleğe alıp verir. Soketin okuma ucu sayılır: son
 *   mesajdan beri [azamiMesajBayt]'tan çoğu okunursa bağlantı G/Ç hatasıyla düşer; mesaj belleğe hiç girmez.
 *   Sınır §10'un 2 MiB'ı artı çerçeve başlığı ve okuma tamponu payıdır.
 */
internal class OkHttpVestiyerSoketAcici(
    private val sureMs: Long = 15_000,
    private val azamiMesajBayt: Long = AZAMI_MESAJ_BAYT,
) : VestiyerSoketAcici {
    private val istemci: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(sureMs, TimeUnit.MILLISECONDS)
            .readTimeout(sureMs, TimeUnit.MILLISECONDS)
            .writeTimeout(sureMs, TimeUnit.MILLISECONDS)
            .pingInterval(Vestiyer.PING_MS, TimeUnit.MILLISECONDS)
            .proxy(Proxy.NO_PROXY)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .addInterceptor(SikistirmaYok)
            .build()
    }

    override fun ac(adres: String, dinleyici: VestiyerSoketDinleyicisi): VestiyerSoketi {
        require(adres.startsWith("ws://")) { "yalnız ws:// adresi" }
        val sayac = GelenSayaci(azamiMesajBayt)
        val baglanti = istemci.newBuilder().socketFactory(SayanSoketFabrikasi(sayac)).build()
        val ws = baglanti.newWebSocket(Request.Builder().url(adres).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                sayac.sifirla()
                dinleyici.acildi()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                sayac.sifirla()
                dinleyici.mesaj(text)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                sayac.sifirla()
                dinleyici.ikili()
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                dinleyici.kapandi(VestiyerKapanis.Kapanis(code))
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = dinleyici.kapandi(VestiyerKapanis.Kapanis(code))

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) =
                dinleyici.kapandi(if (response?.code == 404) VestiyerKapanis.YolYok else VestiyerKapanis.Hata)
        })
        return object : VestiyerSoketi {
            override fun gonder(metin: String) = ws.send(metin)
            override fun kapat(kod: Int) {
                ws.close(kod, null)
            }

            override fun iptal() = ws.cancel()
        }
    }

    companion object {
        const val AZAMI_MESAJ_BAYT: Long = Vestiyer.AZAMI_ASAGI + 64L * 1024
    }
}

private object SikistirmaYok : Interceptor {
    private const val UZANTI = "Sec-WebSocket-Extensions"

    override fun intercept(chain: Interceptor.Chain): Response {
        val yanit = chain.proceed(chain.request().newBuilder().removeHeader(UZANTI).build())
        return if (yanit.header(UZANTI) == null) yanit else yanit.newBuilder().removeHeader(UZANTI).build()
    }
}

private class GelenSayaci(private val sinir: Long) {
    private val okunan = AtomicLong()

    fun ekle(n: Long) {
        if (okunan.addAndGet(n) > sinir) throw IOException("gelen mesaj sınırı aşıldı")
    }

    fun sifirla() = okunan.set(0)
}

private class SayanGiris(ic: InputStream, private val sayac: GelenSayaci) : FilterInputStream(ic) {
    override fun read(): Int = super.read().also { if (it >= 0) sayac.ekle(1) }
    override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) sayac.ekle(it.toLong()) }
    override fun skip(n: Long): Long = super.skip(n).also { if (it > 0) sayac.ekle(it) }
}

private class SayanSoket(private val sayac: GelenSayaci) : Socket() {
    private var giris: InputStream? = null

    @Synchronized
    override fun getInputStream(): InputStream = giris ?: SayanGiris(super.getInputStream(), sayac).also { giris = it }
}

private class SayanSoketFabrikasi(private val sayac: GelenSayaci) : SocketFactory() {
    override fun createSocket(): Socket = SayanSoket(sayac)
    override fun createSocket(host: String?, port: Int): Socket = createSocket().apply { connect(InetSocketAddress(host, port)) }
    override fun createSocket(host: String?, port: Int, yerel: InetAddress?, yerelPort: Int): Socket = createSocket().apply {
        bind(InetSocketAddress(yerel, yerelPort))
        connect(InetSocketAddress(host, port))
    }

    override fun createSocket(host: InetAddress?, port: Int): Socket = createSocket().apply { connect(InetSocketAddress(host, port)) }
    override fun createSocket(adres: InetAddress?, port: Int, yerel: InetAddress?, yerelPort: Int): Socket = createSocket().apply {
        bind(InetSocketAddress(yerel, yerelPort))
        connect(InetSocketAddress(adres, port))
    }
}
