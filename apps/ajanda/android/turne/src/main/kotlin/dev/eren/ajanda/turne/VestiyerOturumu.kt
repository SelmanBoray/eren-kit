package dev.eren.ajanda.turne

import java.security.KeyFactory
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Tek `/vestiyer` bağlantısı (§10). Sıra: kimlik (PC'nin imzası eşleşmedeki anahtarla doğrulanmadan hiçbir şey
 * yollanmaz) → öncelikli gidenler (`geri_al`, `ayrilma`, silmeler, `tanisma_tamam`) → kutuyu çek → kalan gidenler →
 * bu arada `haber` geldiyse yeniden çek. Bir yanıt okunmadan ikinci istek yollanmaz. Servisten gelen her çerçeve
 * [VestiyerAsagi.coz]'dan geçer; uymayan, beklenmeyen ya da sınır aşan her şey bağlantıyı keser ve imleç o an
 * yazılmış olandan ileri gitmez.
 */
internal class VestiyerOturumu(
    private val tb: TurneBaglari,
    private val kimlik: BagKimligi,
    private val es: VestiyerEslesmesi,
    private val pc: VestiyerPcBaglantisi,
    private val acici: VestiyerSoketAcici,
    private val rastgele: SecureRandom,
    private val bekleMs: Long = 20_000,
    private val oturumMs: Long = 5 * 60_000,
) {
    private object Acildi
    private object Ikili

    private class Bitti(val sonuc: EsitlemeSonucu) : Exception() {
        override fun fillInStackTrace(): Throwable = this
    }

    private val gelen = LinkedBlockingQueue<Any>()
    private val bekleyenSayisi = AtomicInteger()
    private var soket: VestiyerSoketi? = null
    private val bitis = System.nanoTime() + oturumMs * 1_000_000
    private var haberSon = -1L
    private var yollanan = 0
    private var alinan = 0

    fun calistir(): EsitlemeSonucu {
        try {
            val w = kimlikDogrula()
            var (kutuId, imlec) = tb.imlec()
            if (kutuId != w.kutuId) imlec = 0
            yolla(sadeceOnde = true)
            imlec = cek(w.kutuId, imlec)
            yolla(sadeceOnde = false)
            var tur = 0
            while (haberSon > imlec && tur++ < 3) {
                imlec = cek(w.kutuId, imlec)
                yolla(sadeceOnde = false)
            }
            soket?.kapat(1000)
            return EsitlemeSonucu.Tamam(yollanan, alinan, tb.gidecekler(false).size)
        } catch (b: Bitti) {
            return b.sonuc
        } finally {
            soket?.iptal()
        }
    }

    // ------------------------------------------------------------------------------------------------
    // Kimlik (§10, 10 s içinde)
    // ------------------------------------------------------------------------------------------------

    private fun kimlikDogrula(): VestiyerAsagi.Welcome {
        val host = if (':' in es.host) "[${es.host}]" else es.host
        soket = acici.ac("ws://$host:${es.port}${Vestiyer.YOL}", Dinleyici())
        val sinir = System.nanoTime() + Vestiyer.KIMLIK_MS * 1_000_000
        when (val ilk = al(sinir)) {
            Acildi -> Unit
            is VestiyerKapanis -> throw Bitti(kapanistan(ilk, oncesi = true))
            else -> ihlal("açılmadan çerçeve")
        }
        val cn = Kodlama.base64Yaz(ByteArray(32).also(rastgele::nextBytes))
        gonder(VestiyerYukari.Hello(es.deviceId, cn))
        val ac = cerceve(sinir) as? VestiyerAsagi.AuthChallenge ?: ihlal("auth_challenge bekleniyordu")
        if (!pcImzasiTutar(es.pcSpki(), Vestiyer.kimlikMetni("pc", es.deviceId, cn, ac.serverNonce), ac.serverSignature)) {
            soket?.kapat(1008)
            throw Bitti(EsitlemeSonucu.PcDogrulanamadi)
        }
        val imza = pc.imzala(Kodlama.utf8(Vestiyer.kimlikMetni("cihaz", es.deviceId, cn, ac.serverNonce)))
        val bagImza = kimlik.imza.imzala(Kodlama.utf8(Vestiyer.bagMetni(es.deviceId, kimlik.bagId, cn, ac.serverNonce)))
        gonder(VestiyerYukari.AuthResponse(Kodlama.base64Yaz(imza), kimlik.kart.json(), Kodlama.base64Yaz(bagImza)))
        return cerceve(sinir) as? VestiyerAsagi.Welcome ?: ihlal("welcome bekleniyordu")
    }

    private fun pcImzasiTutar(spki: ByteArray, metin: String, imzaB64: String): Boolean = try {
        val acik = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(spki))
        Signature.getInstance("SHA256withECDSA").run {
            initVerify(acik)
            update(Kodlama.utf8(metin))
            verify(Base64.getDecoder().decode(imzaB64))
        }
    } catch (_: Exception) {
        false
    }

    // ------------------------------------------------------------------------------------------------
    // Giden kuyruk
    // ------------------------------------------------------------------------------------------------

    private fun yolla(sadeceOnde: Boolean) {
        for (o in tb.gidecekler(sadeceOnde)) {
            if (!tb.halaKuyrukta(o)) continue
            when (o.tur) {
                KuyrukOgesi.Tur.GERI_AL -> {
                    val istek = "g-${o.no}"
                    gonder(VestiyerYukari.GeriAl(istek, alici = o.alici))
                    sonucBekle(istek)
                    tb.geriAlSonucu(o)
                }
                KuyrukOgesi.Tur.KOY -> {
                    val zarf = tb.zarfMetni(o)?.let { TurneJson.oku(it) as? JNesne }
                    if (zarf == null) {
                        tb.koySonucu(o, VestiyerAsagi.Sonuc("yerel", false, code = "zarf_gecersiz"))
                        continue
                    }
                    if (!tb.koyHakki()) return
                    val istek = "k-${o.no}"
                    gonder(VestiyerYukari.Koy(istek, o.yuva!!, zarf))
                    tb.kanca("koy-yollandi")
                    val s = sonucBekle(istek)
                    tb.kanca("sonuc-geldi")
                    tb.koySonucu(o, s)
                    if (s.ok) yollanan++
                    if (s.code == "cok_sik") return
                }
            }
        }
    }

    private fun sonucBekle(istek: String): VestiyerAsagi.Sonuc {
        val s = cerceve(sinir()) as? VestiyerAsagi.Sonuc ?: ihlal("sonuc bekleniyordu")
        if (s.istekId != istek) ihlal("başka isteğin sonucu")
        return s
    }

    // ------------------------------------------------------------------------------------------------
    // Gelen kutu (§10 imleç, §6.7, §8)
    // ------------------------------------------------------------------------------------------------

    /** Kutuyu boşaltır; son yazılan imleci döndürür. Anahtar arızasında imleç son işlenen zarfta durur. */
    private fun cek(kutuId: String, baslangic: Long): Long {
        var imlec = baslangic
        var tur = 0
        while (tur++ < AZAMI_AL) {
            gonder(VestiyerYukari.Al(kutuId, imlec))
            val k = cerceve(sinir()) as? VestiyerAsagi.Kutu ?: ihlal("kutu bekleniyordu")
            if (k.kutuId != kutuId) ihlal("başka kutu")
            var sonIslenen = imlec
            for (o in k.zarflar) {
                if (!isle(kutuId, o)) {
                    // §6.7: bu zarf tüketilmez; öncekiler işlenmiş ve yazılmış kalır, imleç son işlenende durur.
                    if (sonIslenen != imlec) tb.imleciYaz(kimlik, kutuId, sonIslenen)
                    soket?.kapat(1000)
                    throw Bitti(EsitlemeSonucu.AnahtarArizasi(kalici = sonArizaKalici))
                }
                sonIslenen = o.sira
            }
            imlec = k.sonSira
            tb.imleciYaz(kimlik, kutuId, imlec)
            tb.kanca("imlec-yazildi")
            if (k.zarflar.isEmpty() && !k.devami) break
        }
        return imlec
    }

    private var sonArizaKalici = false

    /** Zarfı açar ve işler; `false`: kendi anahtar işlemi düştü (zarf tüketilmedi). */
    private fun isle(kutuId: String, o: VestiyerAsagi.KutuOgesi): Boolean {
        val gonderen = (o.zarf["gonderen"] as? JMetin)?.deger
        val baglam = tb.acmaBaglami(kimlik)
        if (!tb.guveniliyor(gonderen) && baglam.bekleyenTanismalar.any { it.canliMi(baglam.simdiMs) } && !tb.tanimsizAcilabilir()) {
            tb.say(AcmaHatasi.GONDEREN_TANIMSIZ.kod)
            return true
        }
        when (val r = ZarfAcici.ac(TurneJson.yaz(o.zarf), baglam)) {
            is AcmaSonucu.Acildi -> {
                tb.gelenIsle(kimlik, r, kutuId, o.sira)
                alinan++
            }
            is AcmaSonucu.Hata -> tb.say(r.kod.kod)
            is AcmaSonucu.AnahtarArizasi -> {
                sonArizaKalici = r.kalici
                return false
            }
        }
        return true
    }

    // ------------------------------------------------------------------------------------------------
    // Çerçeveler
    // ------------------------------------------------------------------------------------------------

    private fun sinir(): Long = minOf(System.nanoTime() + bekleMs * 1_000_000, bitis)

    private fun gonder(c: VestiyerYukari) {
        val metin = c.yaz()
        check(metin.length <= Vestiyer.AZAMI_YUKARI) { "yukarı çerçeve sınırı" }
        if (soket?.gonder(metin) != true) {
            // Bağlantı zaten düşmüş olabilir: nedeni (sınır aşımı, servis hatası, kapanış) sıradaysa o söylenir.
            cerceve(System.nanoTime() + 1_000_000_000L)
            throw Bitti(EsitlemeSonucu.Ulasilamadi)
        }
    }

    private fun al(sinirNs: Long): Any {
        val kalan = sinirNs - System.nanoTime()
        val o = if (kalan > 0) gelen.poll(kalan, TimeUnit.NANOSECONDS) else null
        if (o == null) {
            soket?.iptal()
            throw Bitti(EsitlemeSonucu.Ulasilamadi)
        }
        if (o is String) bekleyenSayisi.decrementAndGet()
        return o
    }

    /** Sıradaki iş çerçevesi; araya giren `haber` kaydedilir. `error` ve kapanış oturumu bitirir. */
    private fun cerceve(sinirNs: Long): VestiyerAsagi {
        while (true) {
            when (val o = al(sinirNs)) {
                is String -> when (val c = VestiyerAsagi.coz(o)) {
                    is Cozum.Gecersiz -> {
                        soket?.kapat(if (c.kod == "mesaj_cok_buyuk") 1009 else if (c.kod == "protokol_uyumsuz") 1002 else 1008)
                        throw Bitti(if (c.kod == "protokol_uyumsuz") EsitlemeSonucu.ServisHatasi(c.kod) else EsitlemeSonucu.ProtokolIhlali(c.kod))
                    }
                    is Cozum.Gecerli -> when (val v = c.c) {
                        is VestiyerAsagi.Haber -> if (haberSon >= -1 && gelenKimlikSonrasi) haberSon = maxOf(haberSon, v.sonSira) else ihlal("kimlikten önce haber")
                        is VestiyerAsagi.Hata -> {
                            soket?.kapat(1000)
                            throw Bitti(EsitlemeSonucu.ServisHatasi(v.code))
                        }
                        is VestiyerAsagi.Welcome -> {
                            if (gelenKimlikSonrasi) ihlal("ikinci welcome")
                            gelenKimlikSonrasi = true
                            return v
                        }
                        else -> return v
                    }
                }
                Ikili -> {
                    soket?.kapat(1003)
                    ihlal("ikili çerçeve")
                }
                is VestiyerKapanis -> throw Bitti(kapanistan(o, oncesi = false))
                else -> ihlal("beklenmeyen olay")
            }
        }
    }

    private var gelenKimlikSonrasi = false

    private fun ihlal(neden: String): Nothing {
        soket?.kapat(1008)
        throw Bitti(EsitlemeSonucu.ProtokolIhlali(neden))
    }

    private fun kapanistan(k: VestiyerKapanis, oncesi: Boolean): EsitlemeSonucu = when (k) {
        VestiyerKapanis.YolYok -> EsitlemeSonucu.ServisEski
        VestiyerKapanis.Hata -> if (oncesi) EsitlemeSonucu.Ulasilamadi else EsitlemeSonucu.ProtokolIhlali("bağlantı koptu")
        is VestiyerKapanis.Kapanis -> EsitlemeSonucu.ProtokolIhlali("kapanış ${k.kod}")
    }

    private inner class Dinleyici : VestiyerSoketDinleyicisi {
        override fun acildi() {
            gelen.offer(Acildi)
        }

        /** Okunmamış mesaj sayısı sınırlı: servis yanıt beklemeden sel yollarsa bağlantı kesilir. */
        override fun mesaj(metin: String) {
            if (bekleyenSayisi.incrementAndGet() > AZAMI_BEKLEYEN) {
                soket?.iptal()
                gelen.offer(VestiyerKapanis.Hata)
                return
            }
            gelen.offer(metin)
        }

        override fun ikili() {
            gelen.offer(Ikili)
        }

        override fun kapandi(neden: VestiyerKapanis) {
            gelen.offer(neden)
        }
    }

    companion object {
        const val AZAMI_AL = 64
        const val AZAMI_BEKLEYEN = 16
    }
}
