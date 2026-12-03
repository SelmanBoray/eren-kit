package dev.eren.ajanda.gozlem

import android.content.Context
import android.net.ConnectivityManager
import android.util.Log
import dev.eren.ajanda.CekirdekErisimi
import dev.eren.ajanda.cekirdek.EslesmeDurumu
import dev.eren.ajanda.kimlik.AndroidKeystoreAnahtari
import dev.eren.ajanda.kimlik.PcAnahtari
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.net.Proxy
import java.security.SecureRandom
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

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

    /** Saatlik iş: kaynak açıksa ya da kuyrukta istek varsa ve ağ varsa çeker; değilse hemen [bitince]. */
    internal fun saatlikCek(context: Context, bitince: () -> Unit) {
        val u = context.applicationContext
        yurutucu.execute {
            try {
                val ist = istemci(u)
                if (ist.saatlikGerekli() && agVar(u)) calistir(ist)
            } catch (e: Exception) {
                Log.w(ETIKET, "saatlik çekme düştü (${e.javaClass.simpleName})")
            } finally {
                bitince()
            }
        }
    }

    /** Saatlik işin PC için kurulu kalması gerekiyor mu (dosya okur). */
    internal fun saatlikGerekli(context: Context): Boolean = try {
        istemci(context).saatlikGerekli()
    } catch (e: Exception) {
        false
    }

    /** "PC kullanımı" anahtarı ve "başlıkları sakla": kuyruğa koyar ve hemen çekmeyi dener. Dosya yazar. */
    fun ayarIste(context: Context, acik: Boolean, basliklar: Boolean? = null) {
        istemci(context).ayarIste(acik, basliklar)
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
 */
class OkHttpGozlemSoketAcici(private val sureMs: Long = 15_000) : GozlemSoketAcici {
    private val istemci: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(sureMs, TimeUnit.MILLISECONDS)
            .readTimeout(sureMs, TimeUnit.MILLISECONDS)
            .writeTimeout(sureMs, TimeUnit.MILLISECONDS)
            .proxy(Proxy.NO_PROXY)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .build()
    }

    override fun ac(adres: String, dinleyici: GozlemSoketDinleyicisi): GozlemSoketi {
        require(adres.startsWith("ws://")) { "yalnız ws:// adresi" }
        val ws = istemci.newWebSocket(Request.Builder().url(adres).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) = dinleyici.acildi()
            override fun onMessage(webSocket: WebSocket, text: String) = dinleyici.mesaj(text)

            /** İkili çerçeve sözleşmede yok: şemaya uymayan çerçeve gibi. */
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) = dinleyici.mesaj("")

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
}
