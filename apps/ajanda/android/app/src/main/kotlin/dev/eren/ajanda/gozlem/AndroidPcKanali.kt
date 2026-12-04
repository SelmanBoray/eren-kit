package dev.eren.ajanda.gozlem

import android.content.Context
import android.net.ConnectivityManager
import android.util.Log
import dev.eren.ajanda.CekirdekErisimi
import dev.eren.ajanda.cekirdek.EslesmeDurumu
import dev.eren.ajanda.kimlik.AndroidKeystoreAnahtari
import dev.eren.ajanda.kimlik.PcAnahtari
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
import java.security.SecureRandom
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import javax.net.SocketFactory

/**
 * `/gozlem` istemcisinin Android kabuğu (mantık [PcKanalIstemcisi]'nde ve sınanır).
 *
 * Ekranın (K5) giriş noktaları:
 * - [durum]: PC kaynağı satırının durumu ([PcKanalDurumu]); dosya okur, ana iş parçacığından çağırma.
 * - [defter]: PC kayıtlarını okumak ([PcDefteri.kayitlar]).
 * - [ayarIste], [sil]: "PC kullanımı" anahtarı, "başlıkları sakla", "PC verisini sil" (kuyruğa girer, hemen
 *   çekme denenir).
 * - [dinleyiciEkle]: her çekmenin sonucu (yeni veri gelince yeniden çizmek için).
 *
 * Ne zaman çekilir (tasarım §5.3): Kulis açılınca son deneme [PcKanalIstemcisi.BAYAT_MS]'den eskiyse
 * ([gerekirseCek]; motorun `kulis()`'i tetikler, çizimi beklemez), saatlik işte ([GozlemIsi]) ağ varsa ve kaynak
 * açıksa ya da kuyrukta istek varsa. Çekmeler kendi iş parçacığındadır: gözlemin toplama iş parçacığını ve Kulis'in
 * çizimini hiç bekletmez.
 */
object PcKanali {
    private const val ETIKET = "AjandaPcKanali"

    @Volatile
    private var ornek: PcKanalIstemcisi? = null

    /** Son çekme denemesinin tekdüze anı (süreç içi; Kulis her açılışta dosyaya bakmasın). */
    @Volatile
    private var sonTetikNs: Long? = null

    private val dinleyiciler = CopyOnWriteArrayList<(CekmeSonucu) -> Unit>()

    /** Çekmelerin tek iş parçacığı. */
    val yurutucu: ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, "ajanda-pc-kanali").apply { isDaemon = true } }

    fun istemci(context: Context): PcKanalIstemcisi =
        ornek ?: synchronized(this) {
            ornek ?: run {
                val u = context.applicationContext
                // Depo motorunkiyle aynı nesne: sürüm sayacı ve kilitler ortak.
                PcKanalIstemcisi(Gozlem.motor(u).depo, AndroidPcKimligi(u), OkHttpGozlemSoketAcici(), { System.currentTimeMillis() })
            }.also { ornek = it }
        }

    fun defter(context: Context): PcDefteri = istemci(context).defter

    fun durum(context: Context): PcKanalDurumu = istemci(context).durum()

    fun dinleyiciEkle(d: (CekmeSonucu) -> Unit) {
        dinleyiciler += d
    }

    fun dinleyiciCikar(d: (CekmeSonucu) -> Unit) {
        dinleyiciler -= d
    }

    /** Kulis açıldı: son deneme bayatsa arka planda çeker. Hemen döner, dosya da okumaz. */
    fun gerekirseCek(context: Context) {
        val simdi = System.nanoTime()
        val son = sonTetikNs
        if (son != null && simdi - son < PcKanalIstemcisi.BAYAT_MS * 1_000_000) return
        sonTetikNs = simdi
        val u = context.applicationContext
        yurutucu.execute {
            val ist = istemci(u)
            val sonDeneme = ist.sonDenemeMs()
            if (sonDeneme != null && System.currentTimeMillis() - sonDeneme in 0 until PcKanalIstemcisi.BAYAT_MS) return@execute
            calistir(ist)
        }
    }

    /** Hemen çeker (kuyruğa iş eklendi ya da saatlik iş). [bitince] çekme iş parçacığında çağrılır. */
    fun simdiCek(context: Context, bitince: (CekmeSonucu) -> Unit = {}) {
        val u = context.applicationContext
        sonTetikNs = System.nanoTime()
        yurutucu.execute { bitince(calistir(istemci(u))) }
    }

    /** Saatlik iş: eşleşme varsa, kaynak açıksa ya da kuyrukta istek varsa ve ağ varsa çeker; değilse hemen [bitince]. */
    internal fun saatlikCek(context: Context, bitince: () -> Unit) {
        val u = context.applicationContext
        yurutucu.execute {
            try {
                val ist = istemci(u)
                if (ist.cekmeGerekli() && agVar(u)) calistir(ist)
            } catch (e: Exception) {
                Log.w(ETIKET, "saatlik çekme düştü (${e.javaClass.simpleName})")
            } finally {
                bitince()
            }
        }
    }

    /** Saatlik işin PC için kurulu kalması gerekiyor mu (dosya okur; [PcKanalIstemcisi.saatlikGerekli]). */
    internal fun saatlikGerekli(context: Context): Boolean = try {
        istemci(context).saatlikGerekli()
    } catch (e: Exception) {
        false
    }

    /** "PC kullanımı" anahtarı ve "başlıkları sakla": kuyruğa koyar ve hemen çekmeyi dener. Dosya yazar. */
    fun ayarIste(context: Context, acik: Boolean, basliklar: Boolean? = null, siteler: Boolean? = null) {
        istemci(context).ayarIste(acik, basliklar, siteler)
        isiAyarla(context)
        kuyruguYolla(context)
    }

    /** "PC verisini sil": telefondaki kopya hemen, PC'deki ilk bağlantıda silinir. Dosya yazar. */
    fun sil(context: Context, kapsam: SilKapsami = SilKapsami.PC) {
        istemci(context).sil(kapsam)
        isiAyarla(context)
        kuyruguYolla(context)
    }

    private val kuyrukSirada = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * Kuyruktaki isteği yollamak için çekme. Art arda istekler tek çekmeye iner (sırada bekleyen varsa yenisi
     * eklenmez; o çekme kuyruğun son hâlini okur). `ayar` aralık sınırına takıldıysa ([PcKanalIstemcisi.ayarBekleMs])
     * bekleyip bir kez daha dener: PC'nin dakikada 10 `ayar` sınırı aşılmaz, son hâl yine de gider.
     */
    private fun kuyruguYolla(context: Context) {
        val u = context.applicationContext
        sonTetikNs = System.nanoTime()
        if (!kuyrukSirada.compareAndSet(false, true)) return
        yurutucu.execute {
            kuyrukSirada.set(false)
            val ist = istemci(u)
            val s = calistir(ist)
            val bekle = ist.ayarBekleMs()
            if (s is CekmeSonucu.Tamam && bekle > 0 && ist.ayarBekliyor()) {
                try {
                    Thread.sleep(bekle)
                    if (ist.ayarBekliyor()) calistir(ist)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                }
            }
        }
    }

    private fun isiAyarla(context: Context) {
        try {
            Gozlem.isiAyarla(context, Gozlem.motor(context))
        } catch (e: Exception) {
            Log.w(ETIKET, "periyodik iş ayarlanamadı (${e.javaClass.simpleName})")
        }
    }

    private fun calistir(ist: PcKanalIstemcisi): CekmeSonucu {
        val s = try {
            ist.cek()
        } catch (e: Exception) {
            Log.w(ETIKET, "çekme düştü (${e.javaClass.simpleName})")
            CekmeSonucu.Basarisiz(PcKanalHatasi.ISTEMCI_HATASI)
        }
        // Günlüğe yalnız sayı ve kod (kayıt içeriği, adres ve kimlik yazılmaz).
        when (s) {
            is CekmeSonucu.Tamam -> Log.i(ETIKET, "çekildi: ${s.yeniKayit} yeni, ${s.parca} parça")
            is CekmeSonucu.Basarisiz -> Log.i(ETIKET, "çekilemedi: ${s.hata}")
            else -> Unit
        }
        for (d in dinleyiciler) {
            try {
                d(s)
            } catch (e: Exception) {
                Log.w(ETIKET, "dinleyici düştü (${e.javaClass.simpleName})")
            }
        }
        return s
    }

    private fun agVar(context: Context): Boolean = try {
        context.getSystemService(ConnectivityManager::class.java)?.activeNetwork != null
    } catch (e: Exception) {
        true
    }
}

/**
 * Eşleşme çekirdekten (`eslesmeDurumu`: yalnız `Eslesti`; QR bekliyor ya da son QR reddedildiyse PC kaynağı o
 * arada "eşleşmedi" sayılır), PC'nin anahtarı kabuğun kopyasından ([PcAnahtari]), imza cihazın Keystore
 * anahtarıyla (`/ajanda`'nınkiyle aynı anahtar).
 */
internal class AndroidPcKimligi(private val context: Context) : PcKimligi {
    private val rastgele = SecureRandom()

    override fun eslesme(): PcEslesmesi? {
        val e = CekirdekErisimi.al(context).eslesmeDurumu() as? EslesmeDurumu.Eslesti ?: return null
        return PcEslesmesi(e.deviceId, e.host, e.port, PcAnahtari.al(context).oku())
    }

    override fun imzala(veri: ByteArray): ByteArray = AndroidKeystoreAnahtari.imzala(veri)

    override fun rastgele(uzunluk: Int): ByteArray = ByteArray(uzunluk).also { rastgele.nextBytes(it) }
}

/**
 * OkHttp WebSocket'i [GozlemSoketi]'ne bağlar (Android'e bağlı değil; JVM testi gerçek soketle sınar). `ag/`'deki
 * `OkHttpSoketAcici` ile aynı güvenlik kararları (vekil yok, yönlendirme izlenmez, yeniden deneme yok); ondan farkı
 * yükseltmenin HTTP 404'le reddini ayırmasıdır (eski servis: "PC servisi güncel değil").
 *
 * Bellek sınırı (özel ağ kapalıyken eşleşmedeki adrese PC olmayan bir şey yanıt verebilir; kimlikten önce de):
 * - OkHttp'nin gelen mesaj sınırı yoktur, mesajı bütünüyle belleğe alıp öyle verir. Soketin okuma ucu sayılır:
 *   son mesajdan beri [azamiMesajBayt]'tan fazlası okunursa (tek mesaj, ya da mesaj vermeyen denetim çerçevesi seli)
 *   bağlantı G/Ç hatasıyla düşer ([SoketKapanisi.Hata]); mesaj belleğe bütünüyle hiç girmez.
 * - OkHttp 4.12 `permessage-deflate` ister ve sınırsız açar (`MessageInflater`; 16 KiB 16 MiB olur). İstenmez;
 *   karşı taraf yine de dayatırsa yanıttaki uzantı başlığı atılır, sıkıştırılmış çerçeve "beklenmeyen rsv1"
 *   olarak bağlantıyı düşürür.
 * - Okunmamış mesaj sayısı istemcide sınırlıdır ([PcKanalIstemcisi.AZAMI_BEKLEYEN_MESAJ]).
 */
class OkHttpGozlemSoketAcici(
    private val sureMs: Long = 15_000,
    private val azamiMesajBayt: Long = AZAMI_MESAJ_BAYT,
) : GozlemSoketAcici {
    private val istemci: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(sureMs, TimeUnit.MILLISECONDS)
            .readTimeout(sureMs, TimeUnit.MILLISECONDS)
            .writeTimeout(sureMs, TimeUnit.MILLISECONDS)
            .proxy(Proxy.NO_PROXY)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .addInterceptor(SikistirmaYok)
            .build()
    }

    override fun ac(adres: String, dinleyici: GozlemSoketDinleyicisi): GozlemSoketi {
        require(adres.startsWith("ws://")) { "yalnız ws:// adresi" }
        // Her bağlantının kendi sayacı ve soket fabrikası (bağlantı havuzu ve iş parçacıkları ortak kalır).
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

            /** İkili çerçeve sözleşmede yok: şemaya uymayan çerçeve gibi. */
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                sayac.sifirla()
                dinleyici.mesaj("")
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                dinleyici.kapandi(SoketKapanisi.Kapanis(code))
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = dinleyici.kapandi(SoketKapanisi.Kapanis(code))

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) =
                dinleyici.kapandi(if (response?.code == 404) SoketKapanisi.YolYok else SoketKapanisi.Hata)
        })
        return object : GozlemSoketi {
            override fun gonder(metin: String) = ws.send(metin)
            override fun kapat(kod: Int) {
                ws.close(kod, null)
            }

            override fun iptal() = ws.cancel()
        }
    }

    companion object {
        /**
         * Tek mesajın soketten okunan en çok baytı: en uzun aşağı çerçeve ([GozlemKanali.AZAMI_ASAGI] UTF-16 birimi)
         * UTF-8'de en çok 3 katıdır (960 KiB); üstüne çerçeve başlığı ve okuma tamponu payı.
         */
        const val AZAMI_MESAJ_BAYT = 1L shl 20
    }
}

/** `permessage-deflate` istenmez; karşı taraf dayatırsa OkHttp'ye gösterilmez (o zaman açmaz, bağlantıyı düşürür). */
private object SikistirmaYok : Interceptor {
    private const val UZANTI = "Sec-WebSocket-Extensions"

    override fun intercept(chain: Interceptor.Chain): Response {
        val yanit = chain.proceed(chain.request().newBuilder().removeHeader(UZANTI).build())
        return if (yanit.header(UZANTI) == null) yanit else yanit.newBuilder().removeHeader(UZANTI).build()
    }
}

/** Son mesajdan beri soketten okunan bayt; sınırı aşınca okuma G/Ç hatası verir. */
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

/** OkHttp bağlanmamış soket ister ([createSocket]); ötekiler tamlık için. */
private class SayanSoketFabrikasi(private val sayac: GelenSayaci) : SocketFactory() {
    override fun createSocket(): Socket = SayanSoket(sayac)

    override fun createSocket(host: String?, port: Int): Socket =
        createSocket().apply { connect(InetSocketAddress(host, port)) }

    override fun createSocket(host: String?, port: Int, yerel: InetAddress?, yerelPort: Int): Socket =
        createSocket().apply {
            bind(InetSocketAddress(yerel, yerelPort))
            connect(InetSocketAddress(host, port))
        }

    override fun createSocket(host: InetAddress?, port: Int): Socket =
        createSocket().apply { connect(InetSocketAddress(host, port)) }

    override fun createSocket(adres: InetAddress?, port: Int, yerel: InetAddress?, yerelPort: Int): Socket =
        createSocket().apply {
            bind(InetSocketAddress(yerel, yerelPort))
            connect(InetSocketAddress(adres, port))
        }
}
