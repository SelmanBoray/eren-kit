package dev.eren.ajanda.gozlem

import dev.eren.ajanda.kimlik.P256
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.ReentrantLock

/*
 * `/gozlem` istemcisi (K4, telefon yarısı): PC'nin gözlem günlüğünü çeker ve PC defterine yazar. Saf Kotlin; ağ,
 * kimlik ve depo arayüzlerin arkasında (JVM testi süreç içi sahte servisle uçtan uca sınar: `PcKanalUctanUcaTest`).
 * Android kabuğu `AndroidPcKanali.kt`. El sıkışması Kotlin'dedir, Rust çekirdeğine girmez (tasarım §5.3).
 */

// =================================================================================================================
// Dış yüzler
// =================================================================================================================

/** Ham soketin yazma ucu. Hiçbiri bloklamaz, hiçbiri atmaz. */
interface GozlemSoketi {
    fun gonder(metin: String): Boolean
    fun kapat(kod: Int)
    fun iptal()
}

/** Soket olayları (herhangi bir iş parçacığından). */
interface GozlemSoketDinleyicisi {
    fun acildi()
    fun mesaj(metin: String)
    fun kapandi(neden: SoketKapanisi)
}

/** Bağlantı neden bitti. */
sealed interface SoketKapanisi {
    /** Karşı taraf kapanış çerçevesi yolladı. */
    data class Kapanis(val kod: Int) : SoketKapanisi

    /** Yükseltme HTTP 404 aldı: servis `/gozlem` yolunu bilmiyor (eski sürüm). */
    data object YolYok : SoketKapanisi

    /** Açılamadı, koptu ya da süre doldu. */
    data object Hata : SoketKapanisi
}

fun interface GozlemSoketAcici {
    /** Hemen döner; olaylar [dinleyici]'ye gelir. Adres bozuksa atabilir. */
    fun ac(adres: String, dinleyici: GozlemSoketDinleyicisi): GozlemSoketi
}

/**
 * Eşleşme: `/ajanda` için eşleşmiş cihazın kimliği ve adresi, PC'nin açık anahtarı (SPKI DER; eşleşmedeki
 * `server_public_key`). Anahtar `null`: eşleşme var ama anahtar henüz telefonun kabuğunda değil (`PcAnahtari`).
 */
class PcEslesmesi(val deviceId: String, val host: String, val port: Int, val pcAcikAnahtari: ByteArray?)

/** Cihaz kimliği: eşleşme, cihaz anahtarıyla imza, güvenli rastgele. */
interface PcKimligi {
    /** `null`: telefon PC ile eşleşmedi. */
    fun eslesme(): PcEslesmesi?

    /** ECDSA P-256 + SHA-256, DER; cihazın eşleşmedeki anahtarıyla. */
    fun imzala(veri: ByteArray): ByteArray

    fun rastgele(uzunluk: Int): ByteArray
}

/**
 * @property yanitSuresiMs bir yanıtı (açılış dahil) en çok bu kadar bekler.
 * @property toplamSureMs bir çekmenin üst sınırı: dolunca kalanı sonraki çekmeye kalır (imleç yazılmıştır).
 * @property azami `iste.azami`; `null`: servisin varsayılanı (500).
 */
data class PcKanalAyarlari(
    val yanitSuresiMs: Long = 20_000,
    val toplamSureMs: Long = 180_000,
    val azami: Int? = null,
)

// =================================================================================================================
// Sonuç ve durum
// =================================================================================================================

/** Bir çekmenin ya da son çekmenin hatası. */
enum class PcKanalHatasi {
    /** Telefon PC ile eşleşmedi. */
    ESLESMEDI,

    /** Eşleşme var ama PC'nin anahtarı henüz alınmadı (ilk `/ajanda` bağlantısı bekleniyor). */
    PC_ANAHTARI_YOK,

    /** PC bu cihazı tanımıyor ya da eşleşme kaldırıldı (`cihaz_bilinmiyor`): "PC ile eşleşmedi". */
    CIHAZ_BILINMIYOR,

    /**
     * Servis `/gozlem`'i bilmiyor (HTTP 404) ya da sürümü eski (`protokol_uyumsuz`, kapanış 1002): istemcinin
     * konuştuğu en eski sürümü (1) de kabul etmedi. Yalnız sürüm 2'yi reddeden servise 1 ile bağlanılır.
     */
    SERVIS_ESKI,

    /** PC bağlantının sürümünden başka `v` yolladı (daha yeni sürüm): telefon uygulaması güncellenmeli. */
    UYGULAMA_ESKI,

    /** Bağlanılamadı, koptu ya da yanıt gelmedi (Tailscale kapalı, PC kapalı). */
    ULASILAMADI,

    /** PC geçici hata verdi (`ic_hata`, `zaman_asimi`); imleç değişmez, sonra yeniden denenir. */
    SONRA_DENE,

    /** PC'nin imzası eşleşmedeki anahtarla tutmadı: bağlantı kesildi, veri alınmadı. */
    PC_IMZASI_TUTMADI,

    /** PC telefonun imzasını reddetti (`imza_gecersiz`): eşleşmeyi gözden geçir. */
    IMZA_REDDEDILDI,

    /** Bağlantının adresi eşleşmedekiyle tutmuyor (`ip_uyusmuyor`). */
    ADRES_DEGISTI,

    /** PC şemaya uymayan çerçeve yolladı. */
    PROTOKOL_HATASI,

    /**
     * PC telefonun çerçevesini reddetti (`gecersiz_mesaj`, `yetkisiz`, `kanal_desteklenmiyor`...) ya da telefonda
     * beklenmeyen yerel hata oldu (disk yazılamadı, Keystore imzalayamadı, `device_id` şemaya uymadı): istemci hatası.
     */
    ISTEMCI_HATASI,
}

sealed interface CekmeSonucu {
    /** [bitti] yanlışsa süre sınırı doldu; kalan sonraki çekmede gelir. */
    data class Tamam(val yeniKayit: Int, val parca: Int, val bitti: Boolean) : CekmeSonucu
    data class Basarisiz(val hata: PcKanalHatasi) : CekmeSonucu

    /** Başka bir çekme sürüyordu. */
    data object Suruyor : CekmeSonucu

    /** Yerel silme araya girdi: o parça yazılmadı, imleç ilerlemedi. */
    data object Kesildi : CekmeSonucu
}

/** Kulis'in PC kaynağı satırının tek sözcüklük hâli (KULIS-KAYNAKLAR.md §4.3 "Ne zaman bozulur"). */
enum class PcKanalOzeti {
    /** "PC ile eşleşmedi." (telefonda eşleşme yok ya da PC cihazı tanımıyor). */
    ESLESMEDI,

    /** "PC'deki servis bu kaynağı henüz tanımıyor." */
    SERVIS_ESKI,

    /** "PC'ye ulaşılamadı; son veri {an}." ([PcKanalDurumu.sonVeriMs]). */
    ULASILAMADI,

    /** Öteki hatalar ([PcKanalDurumu.sonHata] ayrıntıyı verir). */
    HATA,

    /** Henüz hiç başarılı çekme olmadı. */
    HENUZ_YOK,

    /** PC kaynağı kapalı (PC'nin bildirdiği ya da bekleyen istek). */
    KAPALI,

    /** "PC'de gözlem durmuş görünüyor; {an}'dan sonrası bilinmiyor." */
    DURMUS,

    CALISIYOR,
}

/**
 * Ekranın (K5) PC kaynağı için bilmesi gereken her şey. Zamanlar: [sonDenemeMs], [sonBasariMs] telefon saati;
 * [sonVeriMs] PC saati (telefon saatine çevirmek için [etkinSaatFarkiMs] çıkarılır).
 *
 * @property saatUyusmuyor son ölçülen fark 5 dakikadan büyük: "PC'nin saati telefonla uyuşmuyor"; iki cihazı
 *   karşılaştıran hesaplar o günleri saymaz.
 * @property pcAcik PC kaynağının etkin anahtarı: bekleyen istek varsa o, yoksa PC'nin son bildirdiği; hiç
 *   bilinmiyorsa `null`.
 */
data class PcKanalDurumu(
    val ozet: PcKanalOzeti,
    val eslesti: Boolean,
    val sonHata: PcKanalHatasi?,
    val sonDenemeMs: Long?,
    val sonBasariMs: Long?,
    val sonVeriMs: Long?,
    val saatFarkiMs: Long?,
    val saatUyusmuyor: Boolean,
    val pcAcik: Boolean?,
    val pcBasliklar: Boolean?,
    val bekleyenAyar: PcAyari?,
    val bekleyenSil: SilKapsami?,
    /** "Siteler ve aramalar" anahtarı: bekleyen istek, yoksa PC'nin son bildirdiği; `null` bilinmiyor. */
    val pcSiteler: Boolean? = null,
    /** Servis siteleri tanıyor mu (son başarılı bağlantı sürüm 2 mi); `null` henüz bağlanılmadı. */
    val sitelerDestekli: Boolean? = null,
) {
    /** Saat farkı, 30 saniyenin altı yok sayılarak (GOZLEM.md "Saat farkı"). */
    val etkinSaatFarkiMs: Long get() = saatFarkiMs?.takeIf { Math.abs(it) >= PcKanalIstemcisi.SAAT_YOK_SAY_MS } ?: 0L
}

// =================================================================================================================
// İstemci
// =================================================================================================================

/**
 * Bir çekme ([cek]) GOZLEM.md "İstemci akışı"nı izler: bağlan, kimlik (PC'nin imzası doğrulanır), `welcome`
 * (saat farkı ve PC'nin anahtarı saklanır), bekleyen `ayar` ve `sil` (ikisi de `iste`'den önce; önce `ayar`: kapat
 * ve sil art arda istendiyse PC önce durur, sonra siler), sonra `iste` -> `parca` döngüsü. Her parçanın kayıtları
 * ve yeni imleç (kayıtlar önce, ikisi de diske indirilerek) yazılmadan sonraki `iste` yollanmaz; kopan çekme
 * kaldığı imleçten sürer, kimlikle tekilleştirme yinelenen kaydı yutar.
 *
 * İş parçacığı: [cek] bloklar (ağ); arka iş parçacığından çağrılır, aynı anda tek çekme koşar. [ayarIste],
 * [sil] ve [durum] dosya okur ve kısa sürer; çekmeyi beklemez.
 */
class PcKanalIstemcisi(
    private val depo: GozlemDeposu,
    private val kimlik: PcKimligi,
    private val soketAcici: GozlemSoketAcici,
    /** Telefonun duvar saati (ms). */
    private val saat: () -> Long,
    private val ayarlar: PcKanalAyarlari = PcKanalAyarlari(),
) {
    val defter = PcDefteri(depo)
    private val cekmeKilidi = ReentrantLock()
    private val hal = Any()

    private fun oku() = PcKanalKaydi.oku(depo)

    private inline fun degistir(f: (PcKanalKaydi) -> PcKanalKaydi): PcKanalKaydi = synchronized(hal) {
        val once = oku()
        f(once).also { if (it != once) depo.tabloYaz(PcKanalKaydi.TABLO, it.tablo()) }
    }

    // ---- kullanıcı istekleri (kuyruk) --------------------------------------------------------------------------

    /**
     * PC kaynağını aç/kapat, başlıkları sakla/saklama, siteleri ve aramaları oku/okuma. Kalıcı kuyruğa girer; ilk
     * bağlantıda `ayar` olarak gider. `null` alan bekleyen istekteki değeri korur (o da yoksa PC'deki değer kalır).
     * [siteler] yalnız sürüm 2 bağlantısında gider; servis sürüm 1 konuşuyorsa düşer ([PcKanalDurumu.sitelerDestekli]).
     */
    fun ayarIste(acik: Boolean, basliklar: Boolean? = null, siteler: Boolean? = null) {
        degistir { h -> h.copy(ayar = PcAyari(acik, basliklar ?: h.ayar?.basliklar, siteler ?: h.ayar?.siteler), ayarNo = h.ayarNo + 1) }
    }

    /**
     * "PC verisini sil": telefondaki kopyayı hemen siler, PC'deki kopyanın silinmesini kalıcı kuyruğa koyar (ilk
     * bağlantıda `iste`'den önce gider; böylece baştan çekme silineni geri getirmez). Süren çekme bundan sonra
     * hiçbir parça yazmaz.
     *
     * Sıra: önce kuyruk (diske inerek), sonra telefondaki kopya. Arada süreç ölürse PC'deki silme kaybolmaz; yarım
     * kalan yerel silmeyi sonraki çekme tamamlar ([cekIc]: kuyrukta silme varken telefona PC kaydı yazılmaz, defterde
     * kalan her şey silinmesi istenmiş veridir).
     *
     * `sil` PC'ye hiç ulaşmasa da (kuyruk başka PC'ye eşleşince düşer, PC kayıtlarını yedekten geri yükler) silinen
     * site ve aramalar geri gelmez: teslim ufku ([PcKanalKaydi.siteUfkuMs], [PcUfukArsivi]) silmeden bağımsızdır ve
     * silinmez. Tek alan adını ya da sözcüğü silen "Unut" (`EzberGozlem.pcNesnesi`) da aynı ufka dayanır.
     */
    fun sil(kapsam: SilKapsami = SilKapsami.PC) {
        synchronized(hal) {
            degistir { h ->
                val birlesik = if (h.sil == SilKapsami.HEPSI || kapsam == SilKapsami.HEPSI) SilKapsami.HEPSI else SilKapsami.PC
                h.copy(sil = birlesik, silNo = h.silNo + 1, nesil = h.nesil + 1, sonVeriMs = null, durmusAdayVeriMs = null, durmusAdayPcMs = null)
            }
            defter.sil(kapsam)
        }
    }

    // ---- durum ---------------------------------------------------------------------------------------------------

    /** Ekranın durumu. Eşleşmeyi kimlikten okur (çekirdeğe sorabilir): ana iş parçacığından çağırma. */
    fun durum(): PcKanalDurumu {
        val h = oku()
        val eslesti = eslestiMi()
        val acik = h.ayar?.acik ?: h.pcAcik
        val ozet = when {
            !eslesti || h.sonHata == PcKanalHatasi.CIHAZ_BILINMIYOR -> PcKanalOzeti.ESLESMEDI
            h.sonHata == PcKanalHatasi.SERVIS_ESKI -> PcKanalOzeti.SERVIS_ESKI
            h.sonHata == PcKanalHatasi.ULASILAMADI || h.sonHata == PcKanalHatasi.SONRA_DENE -> PcKanalOzeti.ULASILAMADI
            h.sonHata == PcKanalHatasi.PC_ANAHTARI_YOK && h.sonBasariMs == null -> PcKanalOzeti.HENUZ_YOK
            h.sonHata != null -> PcKanalOzeti.HATA
            h.sonBasariMs == null -> PcKanalOzeti.HENUZ_YOK
            acik == false -> PcKanalOzeti.KAPALI
            durmus(h) -> PcKanalOzeti.DURMUS
            else -> PcKanalOzeti.CALISIYOR
        }
        return PcKanalDurumu(
            ozet = ozet,
            eslesti = eslesti,
            sonHata = h.sonHata,
            sonDenemeMs = h.sonDenemeMs,
            sonBasariMs = h.sonBasariMs,
            sonVeriMs = h.sonVeriMs,
            saatFarkiMs = h.saatFarkiMs,
            saatUyusmuyor = h.saatFarkiMs?.let { Math.abs(it) > SAAT_UYUSMUYOR_MS } ?: false,
            pcAcik = acik,
            pcBasliklar = h.ayar?.basliklar ?: h.pcBasliklar,
            bekleyenAyar = h.ayar,
            bekleyenSil = h.sil,
            pcSiteler = h.ayar?.siteler ?: h.pcSiteler,
            sitelerDestekli = h.servisSurumu?.let { it >= 2 },
        )
    }

    @Volatile
    private var sonAyarNs: Long? = null

    /** Bekleyen `ayar` var ama son `ayar`'dan beri [AYAR_ARALIK_MS] geçmedi: kalan bekleme (ms); yoksa 0. */
    fun ayarBekleMs(): Long {
        val son = sonAyarNs ?: return 0
        return (AYAR_ARALIK_MS - (System.nanoTime() - son) / 1_000_000).coerceAtLeast(0)
    }

    /** Kuyrukta yollanmamış `ayar` var mı. */
    fun ayarBekliyor(): Boolean = oku().ayar != null

    /** Son deneme anı (telefon saati); yoksa `null`. Kulis açılışında bayatlığa bakmak için. */
    fun sonDenemeMs(): Long? = oku().sonDenemeMs

    /**
     * Saatlik işte çekmeye değer mi: telefon eşleşmiş ve PC kaynağı (bildiğimiz kadarıyla ya da bekleyen istekle)
     * açık, ya da kuyrukta istek var. PC'ye hiç bağlanmamış, kaynağı kapalı ya da eşleşmesi kaldırılmış telefon
     * saatlik işte uyandırılmaz; Kulis açılınca yine bakılır. Eşleşmeyi kimlikten okur: ana iş parçacığından çağırma.
     */
    fun cekmeGerekli(): Boolean = oku().let { h -> h.ayar != null || h.sil != null || h.pcAcik == true } && eslestiMi()

    /**
     * Saatlik iş PC için kurulu kalmalı mı: çekme gerekli, ya da telefonda PC'den gelmiş video ve müzik adı var
     * (90 günlük budamaları toplama işindedir; iş kalkarsa adlar sözden uzun yaşardı). Kuyruk eşleşme kalkınca da
     * saklanır: aynı PC'ye yeniden eşleşince gider (uygulama açılışı işi yeniden kurar).
     */
    fun saatlikGerekli(): Boolean = cekmeGerekli() || defter.adVar()

    private fun eslestiMi(): Boolean = try {
        kimlik.eslesme() != null
    } catch (_: Exception) {
        false
    }

    private fun durmus(h: PcKanalKaydi): Boolean {
        val aday = h.durmusAdayPcMs ?: return false
        val pc = h.sonPcSaatiMs ?: return false
        return pc - aday >= DURMUS_TEYIT_MS
    }

    // ---- çekme ---------------------------------------------------------------------------------------------------

    fun cek(): CekmeSonucu {
        if (!cekmeKilidi.tryLock()) return CekmeSonucu.Suruyor
        try {
            val sonuc = try {
                cekIc()
            } catch (e: Exception) {
                // Soket açılmadan önceki beklenmeyen hata (disk okunamadı ya da yazılamadı).
                if (e is InterruptedException) Thread.currentThread().interrupt()
                CekmeSonucu.Basarisiz(PcKanalHatasi.ISTEMCI_HATASI)
            }
            // Eşleşmemiş telefonda hiçbir şey yazılmaz (yalnız telefon kaynaklı Kulis eskisi gibi kalır; durum
            // eşleşmeyi her seferinde kimlikten okur).
            if (sonuc is CekmeSonucu.Basarisiz && sonuc.hata != PcKanalHatasi.ESLESMEDI) {
                try {
                    degistir { it.copy(sonDenemeMs = saat(), sonHata = sonuc.hata) }
                } catch (_: Exception) {
                    // disk yazılamıyor: sonuç yine döner
                }
            }
            return sonuc
        } finally {
            cekmeKilidi.unlock()
        }
    }

    private class KanalHatasi(val hata: PcKanalHatasi) : Exception() {
        override fun fillInStackTrace(): Throwable = this
    }

    private class Kesildi : Exception() {
        override fun fillInStackTrace(): Throwable = this
    }

    /** Servis bağlantının sürümünü kimlikten önce reddetti (`protokol_uyumsuz` ya da kapanış 1002). */
    private class SurumReddi : Exception() {
        override fun fillInStackTrace(): Throwable = this
    }

    private fun cekIc(): CekmeSonucu {
        // Kuyrukta silme varken telefona PC kaydı yazılmaz (`sil` her bağlantıda `iste`'den önce gider): defterde bir
        // şey kaldıysa yerel silme yarıda kalmıştır (kuyruk yazıldı, süreç öldü). PC'ye ulaşılmasa da tamamlanır.
        synchronized(hal) { oku().sil?.let { defter.sil(it) } }
        val es = try {
            kimlik.eslesme()
        } catch (_: Exception) {
            null
        } ?: return CekmeSonucu.Basarisiz(PcKanalHatasi.ESLESMEDI)
        val pcAnahtari = es.pcAcikAnahtari ?: return CekmeSonucu.Basarisiz(PcKanalHatasi.PC_ANAHTARI_YOK)
        degistir { h ->
            h.eslesmeyeGore(es.deviceId, parmakIzi(pcAnahtari)).also { y ->
                // Başka PC: eskisinin teslim ufku arşive (hâl sıfırlanınca kaybolmasın), yenisininki arşivden.
                if (y.nesil != h.nesil && h.pcAnahtari != null) h.ufukSatiri()?.let { PcUfukArsivi.sakla(depo, h.pcAnahtari, it) }
            }.let { y -> if (y.nesil != h.nesil) y.ufukSatirindan(y.pcAnahtari?.let { PcUfukArsivi.al(depo, it) }) else y }
        }
        val bitis = System.nanoTime() + ayarlar.toplamSureMs * 1_000_000
        // Sürüm pazarlığı (GOZLEM.md "Sürümler"): önce en yeni sürüm; servis onu kimlikten önce reddederse (eski
        // servis) bir alt sürümle yeni bağlantı. Kimlikten sonraki hiçbir hata sürüm düşürmez. Ret kimliksizdir (yoldaki
        // biri de yollayabilir): bu PC'yle (aynı açık anahtar) kimlikli bir bağlantıda konuşulmuş sürümün altına hiç
        // inilmez; o zaman ret "servis eski" olarak kalır, kuyruk bekler, imleç ve kayıtlar yerinde durur.
        val enAz = oku().servisSurumu ?: GozlemKanali.ILK_SURUM
        val surumler = GozlemKanali.SURUMLER.filter { it >= enAz }.sortedDescending()
        for ((i, surum) in surumler.withIndex()) {
            val sonDeneme = i == surumler.lastIndex
            val b = Baglanti(bitis, surum)
            try {
                b.ac(GozlemKanali.adres(es.host, es.port))
                return oturum(b, es, pcAnahtari, bitis, sonDeneme).also { b.kapat(1000) }
            } catch (_: SurumReddi) {
                b.iptal()
                continue
            } catch (e: Throwable) {
                return baglantiHatasi(b, e)
            }
        }
        return CekmeSonucu.Basarisiz(PcKanalHatasi.SERVIS_ESKI)
    }

    private fun baglantiHatasi(b: Baglanti, hata: Throwable): CekmeSonucu {
        try {
            throw hata
        } catch (e: KanalHatasi) {
            if (e.hata == PcKanalHatasi.ULASILAMADI) b.iptal() else b.kapat(if (e.hata == PcKanalHatasi.PROTOKOL_HATASI) 1008 else 1000)
            return CekmeSonucu.Basarisiz(e.hata)
        } catch (_: Kesildi) {
            b.kapat(1000)
            return CekmeSonucu.Kesildi
        } catch (e: Exception) {
            // Beklenmeyen hata (disk dolu, Keystore imzada düştü, şemaya uymayan device_id): soket açık bırakılmaz,
            // son hata yazılır ([cek]).
            b.kapat(1011)
            if (e is InterruptedException) Thread.currentThread().interrupt()
            return CekmeSonucu.Basarisiz(PcKanalHatasi.ISTEMCI_HATASI)
        } catch (t: Throwable) {
            b.iptal()
            throw t
        }
    }

    /**
     * Kanal hâlinin bu eşleşmeye göre hâli. "Hangi PC" sorusunu PC'nin açık anahtarı yanıtlar, `device_id` değil:
     * aynı PC'ye yeniden eşleşmek yeni `device_id` verir, ama PC'nin günlüğü, imleç onayı ve `sil` cihaz başına
     * değil PC başınadır (GOZLEM.md "Birden çok ajanda cihazı"). Öyleyse:
     * - Aynı PC: hâl olduğu gibi kalır; bekleyen `sil` ve `ayar` o PC'ye gider (eşleşmeyi kaldırıp yeniden kurmak
     *   silinen verinin geri gelmesine ya da kapatma isteğinin kaybolmasına yol açmaz), imleç geçerlidir.
     * - Başka PC: eski PC'nin kuyruğu ona gitmez (onun verisini silmek ya da kaynağını kapatmak yanlış olurdu) ve
     *   düşer; imleç ve PC'nin bildirdikleri sıfırlanır; telefondaki defter kalır (eski PC'den gelmiş kayıtlar
     *   kullanıcının geçmişidir; "PC verisini sil" onları da siler). Eski PC'nin teslim ufku [PcUfukArsivi]'ne
     *   geçer, yeni PC'ninki (daha önce eşleşilmişse) oradan gelir.
     * - Anahtarı yazılmamış eski hâl (bu sürümden önce): `device_id`'ye bakılır (eski davranış; başka PC'ye yanlışlıkla
     *   silme yollamamak için temkinli taraf).
     */
    private fun PcKanalKaydi.eslesmeyeGore(deviceId: String, parmak: String): PcKanalKaydi {
        val ayniPc = if (pcAnahtari != null) pcAnahtari == parmak else cihaz == null || cihaz == deviceId
        return if (ayniPc) copy(cihaz = deviceId, pcAnahtari = parmak)
        else PcKanalKaydi(cihaz = deviceId, pcAnahtari = parmak, nesil = nesil + 1, saatFarkiMs = saatFarkiMs)
    }

    private fun oturum(b: Baglanti, es: PcEslesmesi, pcAnahtari: ByteArray, bitis: Long, sonDeneme: Boolean): CekmeSonucu {
        // ---- kimlik
        val clientNonce = b64(kimlik.rastgele(32))
        b.gonder(YukariCerceve.Hello(es.deviceId, clientNonce))
        val ch = try {
            b.al<AsagiCerceve.AuthChallenge>()
        } catch (e: KanalHatasi) {
            if (!sonDeneme && e.hata == PcKanalHatasi.SERVIS_ESKI) throw SurumReddi()
            throw e
        }
        val pcMetni = GozlemKanali.imzaMetni(GozlemKanali.Rol.PC, es.deviceId, clientNonce, ch.serverNonce)
        val pcImzasi = try {
            Base64.getDecoder().decode(ch.serverSignature)
        } catch (_: IllegalArgumentException) {
            null
        }
        if (pcImzasi == null || !P256.dogrula(pcAnahtari, pcMetni.toByteArray(Charsets.UTF_8), pcImzasi)) {
            throw KanalHatasi(PcKanalHatasi.PC_IMZASI_TUTMADI)
        }
        val metin = GozlemKanali.imzaMetni(GozlemKanali.Rol.TELEFON, es.deviceId, clientNonce, ch.serverNonce)
        b.gonder(YukariCerceve.AuthResponse(b64(kimlik.imzala(metin.toByteArray(Charsets.UTF_8)))))
        val w = b.al<AsagiCerceve.Welcome>()
        val telefonAn = saat()
        val basNesil = degistir { h ->
            h.copy(saatFarkiMs = w.serverTimeMs - telefonAn, sonPcSaatiMs = w.serverTimeMs, servisSurumu = b.surum).pcHali(w.kaynaklar)
        }.nesil

        // ---- kuyruk: önce ayar, sonra sil; ikisi de iste'den önce
        oku().let { h ->
            val ayar = h.ayar ?: return@let
            // PC dakikada en çok 10 `ayar` kabul eder (bütün bağlantılarda): art arda açıp kapama kuyrukta son
            // hâle iner ve en çok [AYAR_ARALIK_MS]'de bir yollanır; beklerse sonraki çekmede gider.
            if (ayarBekleMs() > 0) return@let
            sonAyarNs = System.nanoTime()
            // Sürüm 1 bağlantısı `siteler` taşıyamaz: o kısım düşer (servis tanımıyor; ekran bunu söyler).
            b.gonder(YukariCerceve.Ayar(ayar.acik, ayar.basliklar, ayar.siteler.takeIf { b.surum >= 2 }))
            val t = b.tamam("ayar")
            degistir { g -> g.pcHali(t.kaynaklar).let { if (it.ayarNo == h.ayarNo) it.copy(ayar = null) else it } }
        }
        oku().let { h ->
            val sil = h.sil ?: return@let
            b.gonder(YukariCerceve.Sil(yalnizPc = sil == SilKapsami.PC))
            val t = b.tamam("sil")
            degistir { g -> g.pcHali(t.kaynaklar).let { if (it.silNo == h.silNo) it.copy(sil = null) else it } }
        }

        // ---- çekme döngüsü
        var gunluk = oku().gunlukId
        var imlec = oku().imlec
        if (w.gunlukId != gunluk) {
            gunluk = w.gunlukId
            imlec = 0
            imleciYaz(basNesil, gunluk, imlec, emptyList(), bitti = false)
        }
        var yeni = 0
        var parca = 0
        while (true) {
            if (System.nanoTime() >= bitis) return basarili(w, yeni, parca, bitti = false)
            b.gonder(YukariCerceve.Iste(gunluk, imlec, ayarlar.azami))
            val p = b.al<AsagiCerceve.Parca>()
            parca++
            val ayniGunluk = p.gunlukId == gunluk
            // Kayıtsız ama "devamı var" parça imleci değiştirmeli; aynı imleci yankılıyorsa servis takılmıştır.
            // İmleç geri de gelebilir (imleç PC'nin son sırasını aşınca PC baştan verir, onaysız): verildiği gibi
            // saklanır, yinelenen kayıtları kimlikle tekilleştirme yutar.
            if (ayniGunluk && p.kayitlar.isEmpty() && p.devami && p.sonSira == imlec) throw KanalHatasi(PcKanalHatasi.PROTOKOL_HATASI)
            gunluk = p.gunlukId
            yeni += imleciYaz(basNesil, gunluk, p.sonSira, p.kayitlar, bitti = p.kayitlar.isEmpty() && !p.devami)
            imlec = p.sonSira
            if (p.kayitlar.isEmpty() && !p.devami) return basarili(w, yeni, parca, bitti = true)
        }
    }

    /**
     * Parçanın kayıtlarını, sonra imleci ve teslim ufkunu yazar (ikisi de diske inerek). Araya yerel silme girdiyse
     * yazmaz. Daha önce teslim alınmış olabilecek ve ufuktan yeni olmayan site ve arama kaydı yazılmaz
     * ([PcKanalKaydi.atilirMi]: silinen geri gelmez); o da teslim alınmış sayılır.
     */
    private fun imleciYaz(basNesil: Long, gunluk: String?, imlec: Long, kayitlar: List<SiraliKayit>, bitti: Boolean): Int = synchronized(hal) {
        val h0 = oku()
        if (h0.nesil != basNesil) throw Kesildi()
        // Saklama sınırının dışındaki site ve arama kaydı bilerek atılır ama teslim alınmış sayılır (PcDefteri.saklanirMi).
        val simdi = saat()
        val yazilan = kayitlar.filter { !h0.atilirMi(gunluk, it) && PcDefteri.saklanirMi(it.kayit, simdi) }.map { it.kayit }
        val yeni = defter.yaz(yazilan)
        val son = kayitlar.map { it.kayit }.filter { PcDefteri.pcKaydiMi(it) }.maxOfOrNull { PcDefteri.bitis(it) }
        degistir { h ->
            h.copy(gunlukId = gunluk, imlec = imlec, sonVeriMs = maxOf(h.sonVeriMs ?: Long.MIN_VALUE, son ?: Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE })
                .ufukla(gunluk, imlec, yazilan, bitti)
        }
        yeni
    }

    private fun basarili(w: AsagiCerceve.Welcome, yeni: Int, parca: Int, bitti: Boolean): CekmeSonucu {
        val simdi = saat()
        degistir { h ->
            // "Durmuş": PC kaynağı açık ama en yeni kaydı PC saatiyle 30 dakikadan eski, ve bu en az 20 dakika arayla
            // iki bağlantıda aynı. PC açık dilimi ve hâli en çok 15 dakikada bir yazar; tek gözlem (PC az önce
            // uyandı, kaynak az önce açıldı) yetmez: bilinmeyen bilinmiyor kalır.
            val bayat = h.pcAcik == true && h.sonVeriMs != null && w.serverTimeMs - h.sonVeriMs > DURMUS_ESIGI_MS
            val aday = when {
                !bayat -> null to null
                h.durmusAdayVeriMs == h.sonVeriMs && h.durmusAdayPcMs != null -> h.durmusAdayVeriMs to h.durmusAdayPcMs
                else -> h.sonVeriMs to w.serverTimeMs
            }
            h.copy(sonDenemeMs = simdi, sonBasariMs = simdi, sonHata = null, durmusAdayVeriMs = aday.first, durmusAdayPcMs = aday.second)
        }
        return CekmeSonucu.Tamam(yeni, parca, bitti)
    }

    private fun PcKanalKaydi.pcHali(kaynaklar: List<UzakKaynakHali>): PcKanalKaydi {
        val pc = kaynaklar.firstOrNull { it.kaynak == "pc" } ?: return this
        return copy(pcAcik = pc.acik, pcBasliklar = pc.basliklar ?: pcBasliklar, pcSiteler = pc.siteler ?: pcSiteler)
    }

    // ---- bağlantı ------------------------------------------------------------------------------------------------

    /**
     * Olayları sıraya koyan tek bağlantı; [al] yanıtı süre sınırıyla bekler. Bellek sınırlı: tek mesaj soketin
     * sınırında ([OkHttpGozlemSoketAcici.AZAMI_MESAJ_BAYT]), okunmamış mesaj sayısı [AZAMI_BEKLEYEN_MESAJ]'da.
     */
    private inner class Baglanti(private val bitis: Long, val surum: Long) : GozlemSoketDinleyicisi {
        private val olaylar = LinkedBlockingQueue<Any>()
        private val bekleyenMesaj = AtomicInteger()

        @Volatile
        private var tasti = false

        @Volatile
        private var soket: GozlemSoketi? = null

        override fun acildi() {
            olaylar += ACILDI
        }

        override fun mesaj(metin: String) {
            if (tasti) return
            // PC her isteğe tek yanıt verir: okunmadan birikenler birkaçı aşıyorsa karşıdaki PC değil ya da bozuk
            // (kimlikten önce de olabilir). Kalanı belleğe alınmaz, soket kesilir.
            if (bekleyenMesaj.incrementAndGet() > AZAMI_BEKLEYEN_MESAJ) {
                tasti = true
                olaylar += TASTI
                soket?.iptal()
                return
            }
            olaylar += metin
        }

        override fun kapandi(neden: SoketKapanisi) {
            olaylar += neden
        }

        fun ac(adres: String) {
            soket = try {
                soketAcici.ac(adres, this)
            } catch (_: Exception) {
                throw KanalHatasi(PcKanalHatasi.ULASILAMADI)
            }
            when (val o = sonraki()) {
                ACILDI -> Unit
                is SoketKapanisi -> throw KanalHatasi(kapanistan(o))
                else -> throw KanalHatasi(PcKanalHatasi.PROTOKOL_HATASI)
            }
        }

        /** Yalnız [YukariCerceve]: başka bir şey yollamanın yolu yoktur. Yollamadan önce yukarı şemadan geçer. */
        fun gonder(c: YukariCerceve) {
            val metin = try {
                c.yaz(surum)
            } catch (_: IllegalArgumentException) {
                throw KanalHatasi(PcKanalHatasi.ISTEMCI_HATASI)
            }
            if (GozlemYukariDenetci.denetle(metin, surum) !is Cozum.Tamam) throw KanalHatasi(PcKanalHatasi.ISTEMCI_HATASI)
            if (soket?.gonder(metin) != true) throw KanalHatasi(PcKanalHatasi.ULASILAMADI)
        }

        inline fun <reified T : AsagiCerceve> al(): T {
            val c = cerceve()
            return c as? T ?: throw KanalHatasi(PcKanalHatasi.PROTOKOL_HATASI)
        }

        fun tamam(islem: String): AsagiCerceve.Tamam =
            al<AsagiCerceve.Tamam>().also { if (it.islem != islem) throw KanalHatasi(PcKanalHatasi.PROTOKOL_HATASI) }

        fun cerceve(): AsagiCerceve {
            while (true) {
                when (val o = sonraki()) {
                    is String -> return when (val c = GozlemCozucu.asagi(o, surum)) {
                        is Cozum.Hatali -> {
                            // Başka sürümün `error`'u (yalnız 1'i bilen servis `hello{v:2}`'yi kendi sürümüyle
                            // reddedebilir): kodu yine okunur. Başka her çerçeve bağlantının sürümünde olmalı.
                            val baska = if (c.hata == CozumHatasi.PROTOKOL_UYUMSUZ) (GozlemCozucu.asagi(o) as? Cozum.Tamam)?.deger as? AsagiCerceve.Hata else null
                            if (baska != null) throw KanalHatasi(hatadan(baska.kod))
                            throw KanalHatasi(if (c.hata == CozumHatasi.PROTOKOL_UYUMSUZ) PcKanalHatasi.UYGULAMA_ESKI else PcKanalHatasi.PROTOKOL_HATASI)
                        }
                        is Cozum.Tamam -> (c.deger as? AsagiCerceve.Hata)?.let { throw KanalHatasi(hatadan(it.kod)) } ?: c.deger
                    }
                    is SoketKapanisi -> throw KanalHatasi(kapanistan(o))
                    else -> Unit
                }
            }
        }

        private fun sonraki(): Any {
            if (tasti) throw KanalHatasi(PcKanalHatasi.PROTOKOL_HATASI)
            val kalan = minOf(ayarlar.yanitSuresiMs * 1_000_000, bitis + ayarlar.yanitSuresiMs * 1_000_000 - System.nanoTime())
            val o = olaylar.poll(kalan.coerceAtLeast(0), TimeUnit.NANOSECONDS) ?: throw KanalHatasi(PcKanalHatasi.ULASILAMADI)
            if (o === TASTI) throw KanalHatasi(PcKanalHatasi.PROTOKOL_HATASI)
            if (o is String) bekleyenMesaj.decrementAndGet()
            return o
        }

        fun kapat(kod: Int) {
            soket?.kapat(kod)
        }

        fun iptal() {
            soket?.iptal()
        }
    }

    companion object {
        private val ACILDI = Any()
        private val TASTI = Any()

        /** Okunmamış en çok bu kadar mesaj tutulur (PC her isteğe tek yanıt verir; fazlası sel sayılır). */
        const val AZAMI_BEKLEYEN_MESAJ = 4

        /** PC'nin kimliği: açık anahtarının (SPKI DER) SHA-256'sı, onaltılık ([PcKanalKaydi.pcAnahtari]). */
        internal fun parmakIzi(der: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(der).joinToString("") { "%02x".format(it) }

        /** GOZLEM.md "Saat farkı": 30 saniyenin altı yok sayılır, 5 dakikanın üstü "saat uyuşmuyor". */
        const val SAAT_YOK_SAY_MS = 30_000L
        const val SAAT_UYUSMUYOR_MS = 5 * 60_000L

        /** Kulis açılınca son deneme bundan eskiyse yeniden çekilir (tasarım §5.3). */
        const val BAYAT_MS = 2 * 60_000L

        /** PC açık dilimi ve hâli en çok 15 dakikada bir yazar; iki katı veri gelmezse "durmuş" adayı. */
        const val DURMUS_ESIGI_MS = 30 * 60_000L
        const val DURMUS_TEYIT_MS = 20 * 60_000L

        /** İki `ayar` çerçevesi arası en az (PC'nin sınırı dakikada 10). */
        const val AYAR_ARALIK_MS = 10_000L

        private fun b64(b: ByteArray): String = Base64.getEncoder().encodeToString(b)

        private fun kapanistan(k: SoketKapanisi): PcKanalHatasi = when (k) {
            SoketKapanisi.YolYok -> PcKanalHatasi.SERVIS_ESKI
            is SoketKapanisi.Kapanis -> if (k.kod == 1002) PcKanalHatasi.SERVIS_ESKI else PcKanalHatasi.ULASILAMADI
            SoketKapanisi.Hata -> PcKanalHatasi.ULASILAMADI
        }

        /** GOZLEM.md "Hatalar" tablosunun "Telefon ne yapar" sütunu. */
        fun hatadan(k: GozlemKanalHatasi): PcKanalHatasi = when (k) {
            GozlemKanalHatasi.PROTOKOL_UYUMSUZ -> PcKanalHatasi.SERVIS_ESKI
            GozlemKanalHatasi.ZAMAN_ASIMI, GozlemKanalHatasi.IC_HATA -> PcKanalHatasi.SONRA_DENE
            GozlemKanalHatasi.IMZA_GECERSIZ -> PcKanalHatasi.IMZA_REDDEDILDI
            GozlemKanalHatasi.IP_UYUSMUYOR -> PcKanalHatasi.ADRES_DEGISTI
            GozlemKanalHatasi.CIHAZ_BILINMIYOR -> PcKanalHatasi.CIHAZ_BILINMIYOR
            GozlemKanalHatasi.GECERSIZ_MESAJ, GozlemKanalHatasi.MESAJ_COK_BUYUK, GozlemKanalHatasi.YETKISIZ,
            GozlemKanalHatasi.KANAL_DESTEKLENMIYOR,
            -> PcKanalHatasi.ISTEMCI_HATASI
        }
    }
}
