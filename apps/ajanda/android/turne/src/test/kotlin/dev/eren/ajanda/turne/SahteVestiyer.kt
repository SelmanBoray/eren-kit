package dev.eren.ajanda.turne

import java.io.DataInputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.ArrayDeque
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * Sahte vestiyer: gerçek bir TCP soketinde (yalnız geri döngü) en küçük WebSocket sunucusu (RFC 6455) ve sözleşmenin
 * kör posta kutusu (§10): kimlik (PC imzası, cihaz imzası, kart, bağ imzası), `koy` denetim sırası (sıklık, zarf,
 * alıcı, eşsizlik, kota), `al` imleci, `geri_al`, `haber`, bağ kimliği yenilenince eski kutunun silinmesi. Gerçek
 * servisin (`apps/phone/server/src/gateway-vestiyer.ts`) davranışının test kopyasıdır; çerçeveler sınanan kodun
 * çözücüsünden ([VestiyerYukari.coz]) geçer ve kodlayıcısıyla ([VestiyerAsagi]) yazılır.
 *
 * Tablet bu sınıfa soketsiz, doğrudan zarf bırakır ([koyDogrudan]) ve kutusunu okur ([kutuyuBosalt]).
 * Düşmanca davranış [mudahale] ile: gelen her iş çerçevesi için (tür, çerçeve) verilir; ham metin listesi dönerse
 * olağan yanıt yerine onlar yollanır.
 */
class SahteVestiyer(private val eskiServis: Boolean = false) : AutoCloseable {
    private val sunucu = ServerSocket(0, 16, InetAddress.getLoopbackAddress())
    val port: Int get() = sunucu.localPort
    private val rastgele = SecureRandom()
    private val pc: KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    val pcSpki: ByteArray get() = pc.public.encoded

    /** Doğru olmayan bir anahtarla imzalar (PC taklidi). */
    @Volatile
    var imzaBoz = false

    @Volatile
    var mudahale: ((String, JNesne) -> List<String>?)? = null

    /** `welcome` ve ilk `haber`'den hemen sonra yollanacak ham çerçeveler. */
    @Volatile
    var welcomeSonrasi: List<String> = emptyList()

    var azamiZarf = 2000
    var koyDakika = 60

    /** Servisin saati (sıklık penceresi ve `konma_ms`); test ilerletebilir. */
    @Volatile
    var saat = 1_796_288_400_000L

    private val kilit = Any()
    private val cihazlar = HashMap<String, PublicKey>()
    private val cihazBagi = HashMap<String, String>()
    private val tabletler = HashSet<String>()
    private val kutular = HashMap<String, Kutu>()
    private val koyZamanlari = HashMap<String, ArrayDeque<Long>>()
    private val baglantilar = CopyOnWriteArrayList<Baglanti>()
    val koySayisi = AtomicInteger()
    val authYanitSayisi = AtomicInteger()
    val baglantiSayisi = AtomicInteger()

    /** Bağlantının kartı (`koy`'da zarf imzası bununla denetlenir). */
    private val kartlar = HashMap<String, Kart>()

    class Kayit(val sira: Long, val yuva: String, val gonderen: String, val zarfId: String, val zarf: JNesne, val konmaMs: Long)

    class Kutu(val kutuId: String) {
        var sayac = 0L
        val zarflar = mutableListOf<Kayit>()
    }

    init {
        thread(isDaemon = true, name = "sahte-vestiyer") {
            while (!sunucu.isClosed) {
                val s = try {
                    sunucu.accept()
                } catch (_: Exception) {
                    break
                }
                baglantiSayisi.incrementAndGet()
                thread(isDaemon = true, name = "sahte-vestiyer-baglanti") { Baglanti(s).hizmet() }
            }
        }
    }

    fun cihazKaydet(deviceId: String, acik: PublicKey) = synchronized(kilit) { cihazlar[deviceId] = acik }

    /** Tablet bu PC'de `/vestiyer` kimliğini tamamlamış sayılır (eşlemesi var). */
    fun tabletKaydet(bagId: String) = synchronized(kilit) { tabletler += bagId }
    fun tabletSil(bagId: String) = synchronized(kilit) { tabletler -= bagId; kutular.remove(bagId) }

    private fun bilinen(bag: String) = bag in tabletler || bag in cihazBagi.values

    private fun kutu(bag: String) = kutular.getOrPut(bag) { Kutu(Kodlama.hexYaz(ByteArray(8).also(rastgele::nextBytes))) }

    /** Tabletin bıraktığı zarf (soketsiz; telefon bu PC'de henüz kimlik doğrulamamış olsa da konur). */
    fun koyDogrudan(gonderen: String, yuva: String, metin: String) {
        val z = TurneJson.oku(metin) as JNesne
        val alici = (z["alici"] as JMetin).deger
        synchronized(kilit) { koyIc(gonderen, alici, yuva, z, aliciDenetle = false) }
        haberYolla(alici)
    }

    /** Zarfı ham nesneyle olduğu gibi koyar (yeniden oynatma, bozuk zarf). */
    fun hamKoy(alici: String, yuva: String, z: JNesne) {
        synchronized(kilit) { kutu(alici).let { k -> k.zarflar += Kayit(++k.sayac, yuva, "0".repeat(32), "0".repeat(32), z, saat) } }
        haberYolla(alici)
    }

    /** Tabletin kutusundaki zarfların metni; okunanlar teslim edilmiş sayılır. */
    fun kutuyuBosalt(bag: String): List<String> = synchronized(kilit) {
        val k = kutular[bag] ?: return emptyList()
        k.zarflar.map { TurneJson.yaz(it.zarf) }.also { k.zarflar.clear() }
    }

    fun bekleyenler(bag: String): List<Kayit> = synchronized(kilit) { kutular[bag]?.zarflar?.toList() ?: emptyList() }

    /** Döner: `sonuc` kodu ya da `null` (kondu) ve sıra. */
    private fun koyIc(gonderen: String, alici: String, yuva: String, z: JNesne, aliciDenetle: Boolean = true): Pair<String?, Long> {
        if (aliciDenetle && !bilinen(alici)) return "alici_bilinmiyor" to 0
        val k = kutu(alici)
        val zarfId = (z["zarf_id"] as JMetin).deger
        k.zarflar.firstOrNull { it.gonderen == gonderen && it.zarfId == zarfId }?.let {
            return if (it.zarf == z && it.yuva == yuva) null to it.sira else "zarf_gecersiz" to 0
        }
        val yerine = k.zarflar.firstOrNull { it.gonderen == gonderen && it.yuva == yuva }
        if (k.zarflar.size - (if (yerine != null) 1 else 0) + 1 > azamiZarf) return "kota_asildi" to 0
        yerine?.let { k.zarflar.remove(it) }
        val r = Kayit(++k.sayac, yuva, gonderen, zarfId, z, saat)
        k.zarflar += r
        return null to r.sira
    }

    private fun haberYolla(alici: String) {
        val son = synchronized(kilit) { kutular[alici]?.sayac ?: 0 }
        for (b in baglantilar) if (b.bag == alici) b.yaz(VestiyerAsagi.Haber(son).yaz())
    }

    override fun close() {
        sunucu.close()
        baglantilar.forEach { it.kes() }
    }

    private inner class Baglanti(private val s: Socket) {
        @Volatile
        var bag: String? = null
        private val yaziKilidi = Any()
        private var cikis: OutputStream = s.getOutputStream()

        fun kes() = runCatching { s.close() }

        fun hizmet() {
            try {
                val giris = DataInputStream(s.getInputStream())
                if (!elSikis(giris)) return
                baglantilar += this
                var deviceId: String? = null
                var cn: String? = null
                var sn: String? = null
                while (true) {
                    val metin = cerceveOku(giris) ?: return
                    val c = when (val r = VestiyerYukari.coz(metin)) {
                        is Cozum.Gecersiz -> return hata(r.kod)
                        is Cozum.Gecerli -> r.c
                    }
                    if (bag != null) {
                        val m = mudahale?.invoke(c.type, c.json())
                        if (m != null) {
                            m.forEach(::yaz)
                            continue
                        }
                    }
                    when {
                        c is VestiyerYukari.Hello && deviceId == null -> {
                            deviceId = c.deviceId
                            cn = c.clientNonce
                            val yeniSn = Kodlama.base64Yaz(ByteArray(32).also(rastgele::nextBytes))
                            sn = yeniSn
                            val anahtar = if (imzaBoz) KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair().private else pc.private
                            val imza = Signature.getInstance("SHA256withECDSA").run {
                                initSign(anahtar)
                                update(Kodlama.utf8(Vestiyer.kimlikMetni("pc", c.deviceId, c.clientNonce, yeniSn)))
                                sign()
                            }
                            yaz(VestiyerAsagi.AuthChallenge(yeniSn, Kodlama.base64Yaz(imza)).yaz())
                        }
                        c is VestiyerYukari.AuthResponse && deviceId != null && bag == null -> {
                            authYanitSayisi.incrementAndGet()
                            val d: String = deviceId
                            val acik = synchronized(kilit) { cihazlar[d] } ?: return hata("cihaz_bilinmiyor")
                            val tutar = runCatching {
                                Signature.getInstance("SHA256withECDSA").run {
                                    initVerify(acik)
                                    update(Kodlama.utf8(Vestiyer.kimlikMetni("cihaz", d, cn!!, sn!!)))
                                    verify(Base64.getDecoder().decode(c.signature))
                                }
                            }.getOrDefault(false)
                            if (!tutar) return hata("imza_gecersiz")
                            val kart = Kart.coz(c.kart) ?: return hata("kart_gecersiz")
                            val bi = Kodlama.base64Coz(c.bagImza) ?: return hata("kart_gecersiz")
                            if (!Ecdsa.dogrula(kart.imzaAcik(), Kodlama.utf8(Vestiyer.bagMetni(d, kart.bagId, cn!!, sn!!)), bi)) return hata("kart_gecersiz")
                            val w = synchronized(kilit) {
                                val eski = cihazBagi.put(d, kart.bagId)
                                if (eski != null && eski != kart.bagId) {
                                    // Bağ kimliği yenilendi: eski kutu ve eski kimliğin bıraktığı teslim edilmemiş zarflar silinir.
                                    kutular.remove(eski)
                                    for (k in kutular.values) k.zarflar.removeAll { it.gonderen == eski }
                                    baglantilar.filter { it.bag == eski }.forEach { it.kes() }
                                }
                                val k = kutu(kart.bagId)
                                VestiyerAsagi.Welcome(k.kutuId, k.sayac, saat, 32L shl 20, 0, 2000)
                            }
                            bag = kart.bagId
                            yaz(w.yaz())
                            yaz(VestiyerAsagi.Haber(w.sonSira).yaz())
                            welcomeSonrasi.forEach(::yaz)
                        }
                        bag == null -> return hata("yetkisiz")
                        c is VestiyerYukari.Koy -> {
                            koySayisi.incrementAndGet()
                            val (kod, sira) = synchronized(kilit) {
                                val l = koyZamanlari.getOrPut(deviceId!!) { ArrayDeque() }
                                while (l.isNotEmpty() && saat - l.first >= 60_000) l.removeFirst()
                                if (l.size >= koyDakika) return@synchronized "cok_sik" to 0L
                                l.addLast(saat)
                                val h = ZarfHam.coz(TurneJson.yaz(c.zarf)).first
                                val kart = kartlar[bag!!]
                                if (h == null || h.gonderen != bag || kart == null || !Ecdsa.dogrula(kart.imzaAcik(), h.imzaMetni(), h.imza)) {
                                    "zarf_gecersiz" to 0L
                                } else {
                                    koyIc(bag!!, h.alici, c.yuva, c.zarf)
                                }
                            }
                            yaz(VestiyerAsagi.Sonuc(c.istekId, kod == null, if (kod == null) sira else null, code = kod).yaz())
                            if (kod == null) haberYolla((c.zarf["alici"] as JMetin).deger)
                        }
                        c is VestiyerYukari.Al -> {
                            val k = synchronized(kilit) {
                                val k = kutu(bag!!)
                                val tutuyor = c.kutuId == k.kutuId && c.sonraSira <= k.sayac
                                if (tutuyor) k.zarflar.removeAll { it.sira <= c.sonraSira }
                                val l = k.zarflar.filter { !tutuyor || it.sira > c.sonraSira }
                                val azami = c.azami ?: Vestiyer.KUTU_ADET
                                VestiyerAsagi.Kutu(
                                    k.kutuId, l.take(azami).map { VestiyerAsagi.KutuOgesi(it.sira, it.yuva, it.konmaMs, it.zarf) },
                                    k.sayac, l.size > azami,
                                )
                            }
                            yaz(k.yaz())
                        }
                        c is VestiyerYukari.GeriAl -> {
                            val n = synchronized(kilit) {
                                var n = 0L
                                for ((alici, k) in kutular) {
                                    if (c.alici != null && alici != c.alici) continue
                                    n += k.zarflar.count { it.gonderen == bag && (c.yuva == null || it.yuva == c.yuva) }
                                    k.zarflar.removeAll { it.gonderen == bag && (c.yuva == null || it.yuva == c.yuva) }
                                }
                                n
                            }
                            yaz(VestiyerAsagi.Sonuc(c.istekId, true, silinen = n).yaz())
                        }
                        else -> return hata("gecersiz_mesaj")
                    }
                    if (c is VestiyerYukari.AuthResponse) synchronized(kilit) { kartlar[bag!!] = Kart.coz(c.kart)!! }
                }
            } catch (_: Exception) {
            } finally {
                baglantilar -= this
                runCatching { s.close() }
            }
        }

        private fun hata(kod: String) {
            runCatching {
                yaz(VestiyerAsagi.Hata(kod).yaz())
                kapanisYaz(1008)
            }
        }

        private fun elSikis(giris: DataInputStream): Boolean {
            val satirlar = mutableListOf<String>()
            val sb = StringBuilder()
            while (true) {
                val c = giris.readUnsignedByte()
                if (c == '\n'.code) {
                    val satir = sb.toString().trimEnd('\r')
                    sb.setLength(0)
                    if (satir.isEmpty()) break
                    satirlar += satir
                } else {
                    sb.append(c.toChar())
                }
            }
            val yol = satirlar.first().split(' ').getOrNull(1)
            if (eskiServis || yol != Vestiyer.YOL) {
                cikis.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
                cikis.flush()
                return false
            }
            val anahtar = satirlar.first { it.startsWith("Sec-WebSocket-Key:", ignoreCase = true) }.substringAfter(':').trim()
            val kabul = Base64.getEncoder().encodeToString(
                MessageDigest.getInstance("SHA-1").digest((anahtar + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray()),
            )
            cikis.write(
                ("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: $kabul\r\n\r\n")
                    .toByteArray(Charsets.US_ASCII),
            )
            cikis.flush()
            return true
        }

        /** Sıradaki metin çerçevesi; kapanışta `null`. Ping'e pong verir. */
        private fun cerceveOku(giris: DataInputStream): String? {
            while (true) {
                val b0 = giris.readUnsignedByte()
                val b1 = giris.readUnsignedByte()
                var boy = (b1 and 0x7F).toLong()
                if (boy == 126L) boy = giris.readUnsignedShort().toLong()
                if (boy == 127L) boy = giris.readLong()
                require(boy <= 4L * 1024 * 1024)
                val maske = ByteArray(4)
                if (b1 and 0x80 != 0) giris.readFully(maske)
                val yuk = ByteArray(boy.toInt())
                giris.readFully(yuk)
                if (b1 and 0x80 != 0) for (i in yuk.indices) yuk[i] = (yuk[i].toInt() xor maske[i % 4].toInt()).toByte()
                when (b0 and 0x0F) {
                    0x1 -> return String(yuk, Charsets.UTF_8)
                    0x8 -> {
                        runCatching { kapanisYaz(1000) }
                        return null
                    }
                    0x9 -> cerceveYaz(0xA, yuk)
                }
            }
        }

        fun yaz(metin: String) = runCatching { cerceveYaz(0x1, metin.toByteArray(Charsets.UTF_8)) }

        fun ikiliYaz() = runCatching { cerceveYaz(0x2, byteArrayOf(1, 2, 3)) }

        private fun kapanisYaz(kod: Int) = cerceveYaz(0x8, byteArrayOf((kod shr 8).toByte(), kod.toByte()))

        private fun cerceveYaz(kod: Int, yuk: ByteArray) {
            synchronized(yaziKilidi) {
                cikis.write(0x80 or kod)
                when {
                    yuk.size < 126 -> cikis.write(yuk.size)
                    yuk.size <= 0xFFFF -> {
                        cikis.write(126)
                        cikis.write(yuk.size shr 8)
                        cikis.write(yuk.size and 0xFF)
                    }
                    else -> {
                        cikis.write(127)
                        val n = yuk.size.toLong()
                        for (i in 7 downTo 0) cikis.write(((n shr (8 * i)) and 0xFF).toInt())
                    }
                }
                cikis.write(yuk)
                cikis.flush()
            }
        }
    }

    /** Bağlı bir bağlantıya ham ikili çerçeve yollar (düşmanca servis). */
    fun ikiliYolla(bag: String) = baglantilar.filter { it.bag == bag }.forEach { it.ikiliYaz() }
}
