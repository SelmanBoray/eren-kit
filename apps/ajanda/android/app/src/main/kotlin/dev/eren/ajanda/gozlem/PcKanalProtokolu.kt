package dev.eren.ajanda.gozlem

import java.math.BigDecimal

/*
 * `/gozlem` kanalının tel biçimi (saf Kotlin; Android'e ve Rust çekirdeğine bağlı değil). Sözleşme
 * `apps/phone/docs/GOZLEM.md`, şemalar `apps/phone/protocol/src/gozlem.ts`, vektörler
 * `apps/phone/protocol/vektorler/gozlem-mesaj.json` (`PcKanalVektorTest` bu dosyayı onlarla sınar).
 *
 * Mahremiyet [K] (KULIS-KAYNAKLAR.md §3.4 a): telefonun yollayabildiği çerçeveler yalnız [YukariCerceve]'nin
 * alt türleridir; hiçbirinde serbest metin, dizi ya da iç içe nesne yoktur ve her metin alanı kurulurken sabit
 * desenle denetlenir. Gözlem verisini taşıyacak bir alan türde yoktur (`PcKanalMahremiyetTest` yapıdan sabitler).
 */

/**
 * Kanalın sürümü ve sınırları (`GOZLEM_SURUMU`, `GOZLEM_SINIRLARI`, `GOZLEM_AZAMI_CERCEVE`).
 *
 * Sürümler (GOZLEM.md "Sürümler"): istemci 1 ve 2'yi konuşur, en yenisi [SURUM]. Bağlantının sürümü `hello`'nun
 * `v`'sidir ve bağlantı boyunca sabittir; çözücü ve denetçi `baglanti` verilince yalnız o sürümü kabul eder.
 */
object GozlemKanali {
    /** En yeni sürüm: istemci önce bununla bağlanır (`PcKanalIstemcisi`; eski servise karşı 1'e düşer). */
    const val SURUM = 2L

    /** İlk sürüm (K4). Siteler ve aramalar (Z10) taşımaz. */
    const val ILK_SURUM = 1L

    /** Konuşulan sürümler (`GOZLEM_SURUMLERI`). */
    val SURUMLER: List<Long> = listOf(1L, 2L)
    const val YOL = "/gozlem"
    const val IMZA_ONEKI = "eren-gozlem-auth-v1"

    const val PARCA_ADET = 500
    const val METIN = 200
    const val KAYNAK_ADET = 8
    const val AZAMI_YUKARI = 4 * 1024
    const val AZAMI_ASAGI = 320 * 1024

    /** `Number.MAX_SAFE_INTEGER`. */
    const val AZAMI_SAYI = 9_007_199_254_740_991L

    internal val GUNLUK_ID = Regex("^[0-9a-f]{16}$")
    internal val OPAK_ID = Regex("^[A-Za-z0-9_-]{1,64}$")
    internal val BASE64 = Regex("^[A-Za-z0-9+/]+={0,2}$")
    internal val TUR = Regex("^[a-z_]{1,32}$")
    internal val COMMIT = Regex("^[0-9a-f]{7,64}$")

    /** `GOZLEM_ALAN_DESENI` (v2): kayıt edilebilir alan adı, küçük harf ASCII, uluslararası ad punycode. */
    internal val ALAN = Regex("^(?=.{4,253}$)(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+(?:[a-z]{2,63}|xn--[a-z0-9-]{1,59})$")

    /** `GozlemAramaMotoru` (v2). */
    internal val MOTOR = Regex("^[a-z0-9_]{1,32}$")

    /** Arama sorgusu (v2): tek satır, denetim karakteri yok (`\p{Cc}\p{Zl}\p{Zp}`). Biçim karakteri (yön işareti) geçer. */
    internal val SORGU = Regex("^[^\\p{Cc}\\p{Zl}\\p{Zp}]+$")

    /** Bir ziyaret kaydının en çok tekrar sayısı (`AZAMI_ZIYARET_ADEDI`). */
    const val AZAMI_ZIYARET_ADEDI = 100_000L

    /** İmza rolü: imza metninin ikinci satırı. */
    enum class Rol(val kod: String) { TELEFON("telefon"), PC("pc") }

    /** `gozlemKimlikImzaMetni`: yedi satır, tek `\n`, sonda satır sonu yok. İmzalanan, UTF-8 baytlarıdır. */
    fun imzaMetni(rol: Rol, deviceId: String, clientNonce: String, serverNonce: String): String =
        listOf(IMZA_ONEKI, rol.kod, "kanal:gozlem", "kapsam:ajanda", deviceId, clientNonce, serverNonce).joinToString("\n")

    /** Bağlantı adresi: eşleşmedeki Tailscale adresi ve portu (`/ajanda` ile aynı uç, başka yol). */
    fun adres(host: String, port: Int): String = "ws://$host:$port$YOL"
}

// =================================================================================================================
// Kayıtlar (yalnız aşağı yönde, `parca.kayitlar` içinde)
// =================================================================================================================

/** PC hâli (`pc_hal.hal`). */
enum class PcHalTuru(val kod: String) {
    IZLENDI("izlendi"), KILITLI("kilitli"), UYKU("uyku"), KAPALI("kapali");

    companion object {
        fun koddan(k: String): PcHalTuru? = entries.firstOrNull { it.kod == k }
    }
}

/** Hesap kaynağı (`sayac`, `oturum`, `kaynak_hali` kayıtlarında). */
enum class HesapKaynagi(val kod: String) {
    STEAM("steam"), PSN("psn");

    companion object {
        fun koddan(k: String): HesapKaynagi? = entries.firstOrNull { it.kod == k }
    }
}

/** Hesap kaynağının hâli (`kaynak_hali.hal`). */
enum class HesapHalTuru(val kod: String) {
    CALISIYOR("calisiyor"), GIRIS_GEREKLI("giris_gerekli"), GIRIS_BITIYOR("giris_bitiyor"),
    ERISILEMIYOR("erisilemiyor"), KAPALI("kapali");

    companion object {
        fun koddan(k: String): HesapHalTuru? = entries.firstOrNull { it.kod == k }
    }
}

/**
 * PC'nin gözlem günlüğündeki bir kayıt, `sira`'sız (sıra kimliğe girmez; [SiraliKayit] taşır). Zaman damgaları PC
 * saatindedir ve düzeltilmeden saklanır. [anMs] defterdeki satırın anıdır (aralıklı kayıtta başlangıç).
 */
sealed interface UzakKayit {
    val tip: String
    val anMs: Long

    /** Kablodaki alanlar (`sira` hariç), yazılış sırasıyla; isteğe bağlı alan yoksa hiç yoktur. */
    fun alanlar(): Map<String, Any>

    /** `gozlemKaydiAnahtari`: `sira` dışındaki bütün alanlar, alan adları sıralı JSON. Tekilleştirme bununla. */
    fun anahtar(): String = KanalJson.yaz(alanlar().toSortedMap())
}

/**
 * Öndeki uygulamanın dilimi `[basMs, bitMs)`. [tur] motorun `UygulamaTuru` kodudur, ham saklanır (kimliğin
 * parçası); bilinmeyen kod [uygulamaTuru]'nde "diğer" okunur. [baslik] ve [sanatci] yalnız medya sitesi ve
 * oynatıcıda gelir; ömürleri kısadır (`PcDefteri`).
 */
data class PcDilimi(
    val basMs: Long,
    val bitMs: Long,
    val uyg: String,
    val ad: String,
    val tur: String,
    val site: String? = null,
    val proje: String? = null,
    val baslik: String? = null,
    val sanatci: String? = null,
) : UzakKayit {
    override val tip get() = "pc_dilim"
    override val anMs get() = basMs
    val uygulamaTuru: UygulamaTuru get() = UygulamaTuru.koddan(tur)

    /** Video ve müzik adı taşıyor mu (90 günlük ad defterine de yazılır). */
    val adli: Boolean get() = baslik != null || sanatci != null

    /** Adları atılmış hâli (400 günlük defterdeki kimlik). */
    fun adsiz(): PcDilimi = copy(baslik = null, sanatci = null)

    override fun alanlar(): Map<String, Any> = linkedMapOf<String, Any>(
        "tip" to tip, "bas_ms" to basMs, "bit_ms" to bitMs, "uyg" to uyg, "ad" to ad, "tur" to tur,
    ).apply {
        site?.let { put("site", it) }
        proje?.let { put("proje", it) }
        baslik?.let { put("baslik", it) }
        sanatci?.let { put("sanatci", it) }
    }
}

/** PC'nin hâli `[basMs, bitMs)`. Kayıt olmayan aralık bilinmiyordur (PC kapalıydı denmez). */
data class PcHali(val basMs: Long, val bitMs: Long, val hal: PcHalTuru) : UzakKayit {
    override val tip get() = "pc_hal"
    override val anMs get() = basMs
    override fun alanlar(): Map<String, Any> = linkedMapOf("tip" to tip, "bas_ms" to basMs, "bit_ms" to bitMs, "hal" to hal.kod)
}

/** Commit anı (K6). [ortak]: asistanla atıldı. */
data class PcCommit(override val anMs: Long, val proje: String, val commitAnahtari: String, val ortak: Boolean) : UzakKayit {
    override val tip get() = "commit"
    override fun alanlar(): Map<String, Any> =
        linkedMapOf("tip" to tip, "an_ms" to anMs, "proje" to proje, "anahtar" to commitAnahtari, "ortak" to ortak)
}

/** Hesap sayacı (K7): aralık `(oncekiAnMs, anMs]`. */
data class HesapSayaci(
    val kaynak: HesapKaynagi,
    val oyun: String,
    val ad: String,
    override val anMs: Long,
    val toplamDk: Long,
    val oncekiAnMs: Long,
    val sonOynamaMs: Long? = null,
) : UzakKayit {
    override val tip get() = "sayac"
    override fun alanlar(): Map<String, Any> = linkedMapOf<String, Any>(
        "tip" to tip, "kaynak" to kaynak.kod, "oyun" to oyun, "ad" to ad, "an_ms" to anMs, "toplam_dk" to toplamDk,
        "onceki_an_ms" to oncekiAnMs,
    ).apply { sonOynamaMs?.let { put("son_oynama_ms", it) } }
}

/** "Şu an oynuyor" oturumu (K10). [payMs]: uçların belirsizliği. */
data class HesapOturumu(
    val kaynak: HesapKaynagi,
    val oyun: String,
    val ad: String,
    val basMs: Long,
    val bitMs: Long,
    val payMs: Long,
) : UzakKayit {
    override val tip get() = "oturum"
    override val anMs get() = basMs
    override fun alanlar(): Map<String, Any> = linkedMapOf(
        "tip" to tip, "kaynak" to kaynak.kod, "oyun" to oyun, "ad" to ad, "bas_ms" to basMs, "bit_ms" to bitMs, "pay_ms" to payMs,
    )
}

/** Hesap kaynağının hâli. */
data class HesapKaynakHali(val kaynak: HesapKaynagi, override val anMs: Long, val hal: HesapHalTuru, val bitisMs: Long? = null) : UzakKayit {
    override val tip get() = "kaynak_hali"
    override fun alanlar(): Map<String, Any> = linkedMapOf<String, Any>("tip" to tip, "kaynak" to kaynak.kod, "an_ms" to anMs, "hal" to hal.kod)
        .apply { bitisMs?.let { put("bitis_ms", it) } }
}

/**
 * Bilgisayardaki tarayıcıda [alan]'a `[anMs, sonMs]` içinde [adet] ziyaret (v2, Z10; GOZLEM.md "Siteler ve
 * aramalar"). Aralık süre değildir: sitede geçen zaman söylenemez; gün sayımı ve ziyaret sayısı için. [alan] şemanın
 * desenindeki ASCII alan adıdır (uluslararası ad `xn--` biçiminde kalır; ekranda çözülmez: benzer harfli taklit ad
 * gerçeğinin kılığına giremez).
 */
data class PcZiyareti(override val anMs: Long, val sonMs: Long, val alan: String, val adet: Long) : UzakKayit {
    override val tip get() = "pc_ziyaret"
    override fun alanlar(): Map<String, Any> = linkedMapOf("tip" to tip, "an_ms" to anMs, "son_ms" to sonMs, "alan" to alan, "adet" to adet)
}

/** Arama motoru (`pc_arama.motor`); bilinmeyen kod "diğer" okunur. [ad] ekranda motorun kendi adıdır. */
enum class AramaMotoru(val kod: String, val ad: String) {
    GOOGLE("google", "Google"), BING("bing", "Bing"), DUCKDUCKGO("duckduckgo", "DuckDuckGo"), YANDEX("yandex", "Yandex"),
    YAHOO("yahoo", "Yahoo"), ECOSIA("ecosia", "Ecosia"), BRAVE("brave", "Brave"), STARTPAGE("startpage", "Startpage"),
    YOUTUBE("youtube", "YouTube"), DIGER("", "başka bir arama motoru");

    companion object {
        fun koddan(k: String): AramaMotoru = entries.firstOrNull { it.kod == k && it != DIGER } ?: DIGER
    }
}

/**
 * Bilgisayardaki tarayıcıda tanınan bir arama motorunda yapılan arama (v2, Z10). [sorgu] kullanıcının yazdığı
 * metindir: uygulamanın en hassas verisi. Telefonda yalnız 90 günlük defterde durur (`PcDefteri`), asistana giden
 * hiçbir şeye girmez; ekranda yalnız kullanıcı isteyince görünür ([PcAramasi] `toString`'i de onu yazmaz: günlüğe
 * ya da hata metnine kaza ile düşmesin).
 */
class PcAramasi(override val anMs: Long, val motor: String, val sorgu: String) : UzakKayit {
    override val tip get() = "pc_arama"
    val motorTuru: AramaMotoru get() = AramaMotoru.koddan(motor)
    override fun alanlar(): Map<String, Any> = linkedMapOf("tip" to tip, "an_ms" to anMs, "motor" to motor, "sorgu" to sorgu)
    override fun equals(other: Any?) = other is PcAramasi && other.anMs == anMs && other.motor == motor && other.sorgu == sorgu
    override fun hashCode() = (anMs.hashCode() * 31 + motor.hashCode()) * 31 + sorgu.hashCode()
    override fun toString() = "PcAramasi(anMs=$anMs, motor=$motor, sorgu=<${sorgu.length}>)"
}

/** Parçadaki kayıt ve PC günlüğündeki sırası. */
data class SiraliKayit(val sira: Long, val kayit: UzakKayit)

// =================================================================================================================
// Aşağı çerçeveler (PC → telefon)
// =================================================================================================================

/** `GOZLEM_KANAL_HATALARI`. */
enum class GozlemKanalHatasi(val kod: String) {
    PROTOKOL_UYUMSUZ("protokol_uyumsuz"),
    GECERSIZ_MESAJ("gecersiz_mesaj"),
    MESAJ_COK_BUYUK("mesaj_cok_buyuk"),
    ZAMAN_ASIMI("zaman_asimi"),
    IC_HATA("ic_hata"),
    YETKISIZ("yetkisiz"),
    IMZA_GECERSIZ("imza_gecersiz"),
    IP_UYUSMUYOR("ip_uyusmuyor"),
    CIHAZ_BILINMIYOR("cihaz_bilinmiyor"),
    KANAL_DESTEKLENMIYOR("kanal_desteklenmiyor"),
    ;

    companion object {
        fun koddan(k: String): GozlemKanalHatasi? = entries.firstOrNull { it.kod == k }
    }
}

/**
 * Kaynağın PC'deki anahtarı (`KaynakHali`). [kaynak]: `pc`, `steam` ya da `psn`. [siteler]: "siteler ve aramalar"
 * (yalnız v2 bağlantısında gelir; `null` bilinmiyor).
 */
data class UzakKaynakHali(val kaynak: String, val acik: Boolean, val basliklar: Boolean? = null, val siteler: Boolean? = null)

sealed interface AsagiCerceve {
    data class AuthChallenge(val serverNonce: String, val serverSignature: String) : AsagiCerceve
    data class Welcome(val gunlukId: String?, val sonSira: Long, val serverTimeMs: Long, val kaynaklar: List<UzakKaynakHali>) : AsagiCerceve
    data class Parca(val gunlukId: String?, val kayitlar: List<SiraliKayit>, val sonSira: Long, val devami: Boolean) : AsagiCerceve
    data class Tamam(val islem: String, val kaynaklar: List<UzakKaynakHali>) : AsagiCerceve
    data class Hata(val kod: GozlemKanalHatasi) : AsagiCerceve
}

/** Çözücünün ret kodu (`CozumHatasi`). */
enum class CozumHatasi(val kod: String) {
    MESAJ_COK_BUYUK("mesaj_cok_buyuk"), GECERSIZ_MESAJ("gecersiz_mesaj"), PROTOKOL_UYUMSUZ("protokol_uyumsuz"),
}

sealed interface Cozum<out T> {
    data class Tamam<T>(val deger: T) : Cozum<T>
    data class Hatali(val hata: CozumHatasi) : Cozum<Nothing>
}

/** Şemaya uymayan değer (çözücünün içinde kalır; dışarı [CozumHatasi.GECERSIZ_MESAJ] olarak çıkar). */
internal class SemaHatasi : RuntimeException() {
    override fun fillInStackTrace(): Throwable = this
}

/** Katı nesne okuyucusu: zod `strictObject` gibi bilinmeyen alan, eksik zorunlu alan ve yanlış tür hatadır. */
internal class Alanlar(private val m: Map<String, Any?>, izinli: Set<String>) {
    init {
        if (!izinli.containsAll(m.keys)) throw SemaHatasi()
    }

    fun var_(ad: String) = m.containsKey(ad)

    fun metin(ad: String, enCok: Int = Int.MAX_VALUE, enAz: Int = 0, desen: Regex? = null): String {
        val v = m[ad] as? String ?: throw SemaHatasi()
        if (v.length > enCok || v.length < enAz) throw SemaHatasi()
        if (desen != null && !desen.matches(v)) throw SemaHatasi()
        return v
    }

    fun metinYaDa(ad: String, enCok: Int = Int.MAX_VALUE, desen: Regex? = null): String? =
        if (var_(ad)) metin(ad, enCok, 0, desen) else null

    fun sayi(ad: String, enAz: Long = 0, enCok: Long = GozlemKanali.AZAMI_SAYI): Long {
        val v = m[ad] as? Long ?: throw SemaHatasi()
        if (v < enAz || v > enCok) throw SemaHatasi()
        return v
    }

    fun sayiYaDa(ad: String, enAz: Long = 0, enCok: Long = GozlemKanali.AZAMI_SAYI): Long? = if (var_(ad)) sayi(ad, enAz, enCok) else null

    fun mantik(ad: String): Boolean = m[ad] as? Boolean ?: throw SemaHatasi()

    fun mantikYaDa(ad: String): Boolean? = if (var_(ad)) mantik(ad) else null

    /** Değeri `null` olabilen (ama eksik olamayan) alan. */
    fun bosOlabilir(ad: String): Boolean {
        if (!var_(ad)) throw SemaHatasi()
        return m[ad] == null
    }

    fun liste(ad: String, enCok: Int): List<Any?> {
        val v = m[ad] as? List<*> ?: throw SemaHatasi()
        if (v.size > enCok) throw SemaHatasi()
        return v
    }
}

/** Aşağı çözücü ve kayıt çözücüsü (`gozlemAsagiCoz`, `GozlemKaydi`). Hiç atmaz. */
object GozlemCozucu {
    private val ZARF = setOf("v", "type")

    /**
     * Boyut, JSON, sürüm, şema. [baglanti] verilmişse çerçeve o sürüme sabitlenmiş bağlantıdadır: sayı olan `v`
     * başkaysa şemadan önce [CozumHatasi.PROTOKOL_UYUMSUZ]; verilmemişse ilk çerçeve gibi [GozlemKanali.SURUMLER]'den
     * biri olmalı. Şema çerçevenin kendi `v`'sininkidir (`v:1`'de `siteler` ve `pc_ziyaret` yoktur).
     */
    fun asagi(ham: String, baglanti: Long? = null): Cozum<AsagiCerceve> = zarf(ham, GozlemKanali.AZAMI_ASAGI, baglanti) { tur, m, v ->
        when (tur) {
            "auth_challenge" -> Alanlar(m, ZARF + setOf("server_nonce", "server_signature")).let {
                AsagiCerceve.AuthChallenge(nonce(it, "server_nonce"), imza(it, "server_signature"))
            }
            "welcome" -> Alanlar(m, ZARF + setOf("gunluk_id", "son_sira", "server_time_ms", "kaynaklar")).let {
                AsagiCerceve.Welcome(gunlukId(it), it.sayi("son_sira"), it.sayi("server_time_ms"), kaynaklar(it, v))
            }
            "parca" -> parca(Alanlar(m, ZARF + setOf("gunluk_id", "kayitlar", "son_sira", "devami")), v)
            "tamam" -> Alanlar(m, ZARF + setOf("islem", "kaynaklar")).let {
                val islem = it.metin("islem")
                if (islem != "ayar" && islem != "sil") throw SemaHatasi()
                AsagiCerceve.Tamam(islem, kaynaklar(it, v))
            }
            "error" -> Alanlar(m, ZARF + setOf("code")).let {
                AsagiCerceve.Hata(GozlemKanalHatasi.koddan(it.metin("code")) ?: throw SemaHatasi())
            }
            else -> throw SemaHatasi()
        }
    }

    /**
     * Ortak zarf: [sinir] (UTF-16 birimi), JSON, sayı olan `v` kabul edilenlerden değilse (bağlantınınki ya da
     * [GozlemKanali.SURUMLER]) [CozumHatasi.PROTOKOL_UYUMSUZ], tam sayı `v` yoksa geçersiz; sonra bilinen `type` ile
     * [govde] (`v` ile). Yukarı denetçi ([GozlemYukariDenetci]) de bunu kullanır.
     */
    internal fun <T> zarf(ham: String, sinir: Int, baglanti: Long?, govde: (String, Map<String, Any?>, Long) -> T): Cozum<T> {
        if (ham.length > sinir) return Cozum.Hatali(CozumHatasi.MESAJ_COK_BUYUK)
        val deger = try {
            KanalJson.oku(ham)
        } catch (_: IllegalArgumentException) {
            return Cozum.Hatali(CozumHatasi.GECERSIZ_MESAJ)
        }
        val m = (deger as? Map<*, *>)?.let { d -> d.entries.associate { (k, v) -> k as String to v } }
            ?: return Cozum.Hatali(CozumHatasi.GECERSIZ_MESAJ)
        val kabul = baglanti?.let { listOf(it) } ?: GozlemKanali.SURUMLER
        val v = m["v"]
        if (v is Number && !(v is Long && v in kabul)) return Cozum.Hatali(CozumHatasi.PROTOKOL_UYUMSUZ)
        if (v !is Long) return Cozum.Hatali(CozumHatasi.GECERSIZ_MESAJ)
        val tur = m["type"] as? String ?: return Cozum.Hatali(CozumHatasi.GECERSIZ_MESAJ)
        return try {
            Cozum.Tamam(govde(tur, m, v))
        } catch (_: SemaHatasi) {
            Cozum.Hatali(CozumHatasi.GECERSIZ_MESAJ)
        }
    }

    private fun nonce(a: Alanlar, ad: String) = a.metin(ad, 88, 24, GozlemKanali.BASE64)
    private fun imza(a: Alanlar, ad: String) = a.metin(ad, 256, 1, GozlemKanali.BASE64)
    private fun gunlukId(a: Alanlar): String? = if (a.bosOlabilir("gunluk_id")) null else a.metin("gunluk_id", desen = GozlemKanali.GUNLUK_ID)

    private fun kaynaklar(a: Alanlar, v: Long): List<UzakKaynakHali> = a.liste("kaynaklar", GozlemKanali.KAYNAK_ADET).map { o ->
        val k = Alanlar(nesne(o), if (v >= 2) setOf("kaynak", "acik", "basliklar", "siteler") else setOf("kaynak", "acik", "basliklar"))
        val kaynak = k.metin("kaynak")
        if (kaynak != "pc" && kaynak != "steam" && kaynak != "psn") throw SemaHatasi()
        UzakKaynakHali(kaynak, k.mantik("acik"), k.mantikYaDa("basliklar"), k.mantikYaDa("siteler"))
    }

    private fun parca(a: Alanlar, v: Long): AsagiCerceve.Parca {
        val gunluk = gunlukId(a)
        val kayitlar = a.liste("kayitlar", GozlemKanali.PARCA_ADET).map { kayit(nesne(it), siraVar = true, surum = v) }
        val sonSira = a.sayi("son_sira")
        val devami = a.mantik("devami")
        var onceki = -1L
        for (k in kayitlar) {
            if (k.sira <= onceki || k.sira > sonSira) throw SemaHatasi()
            onceki = k.sira
        }
        if (gunluk == null && (kayitlar.isNotEmpty() || devami)) throw SemaHatasi()
        return AsagiCerceve.Parca(gunluk, kayitlar, sonSira, devami)
    }

    @Suppress("UNCHECKED_CAST")
    private fun nesne(o: Any?): Map<String, Any?> = o as? Map<String, Any?> ?: throw SemaHatasi()

    /**
     * Bir kayıt (`GozlemKaydi`). [siraVar] yanlışsa `sira` alanı beklenmez (defterdeki kimlik JSON'u) ve sıra -1'dir.
     * [surum]: kaydın geldiği bağlantının sürümü; `pc_ziyaret` ve `pc_arama` yalnız 2 ve üstünde (defterdeki kimlik
     * en yeni sürümle okunur).
     */
    internal fun kayit(m: Map<String, Any?>, siraVar: Boolean, surum: Long = GozlemKanali.SURUM): SiraliKayit {
        val tip = m["tip"] as? String ?: throw SemaHatasi()
        val ortak = if (siraVar) setOf("tip", "sira") else setOf("tip")
        val M = GozlemKanali.METIN
        fun a(vararg alanlar: String) = Alanlar(m, ortak + alanlar)
        val (alan, kayit) = when (tip) {
            "pc_dilim" -> a("bas_ms", "bit_ms", "uyg", "ad", "tur", "site", "proje", "baslik", "sanatci").let {
                it to PcDilimi(
                    it.sayi("bas_ms"), it.sayi("bit_ms"), it.metin("uyg", M), it.metin("ad", M),
                    it.metin("tur", desen = GozlemKanali.TUR), it.metinYaDa("site", M), it.metinYaDa("proje", M),
                    it.metinYaDa("baslik", M), it.metinYaDa("sanatci", M),
                ).also { d -> if (d.basMs >= d.bitMs) throw SemaHatasi() }
            }
            "pc_hal" -> a("bas_ms", "bit_ms", "hal").let {
                it to PcHali(it.sayi("bas_ms"), it.sayi("bit_ms"), PcHalTuru.koddan(it.metin("hal")) ?: throw SemaHatasi())
                    .also { h -> if (h.basMs >= h.bitMs) throw SemaHatasi() }
            }
            "commit" -> a("an_ms", "proje", "anahtar", "ortak").let {
                it to PcCommit(it.sayi("an_ms"), it.metin("proje", M), it.metin("anahtar", desen = GozlemKanali.COMMIT), it.mantik("ortak"))
            }
            "sayac" -> a("kaynak", "oyun", "ad", "an_ms", "toplam_dk", "onceki_an_ms", "son_oynama_ms").let {
                it to HesapSayaci(
                    hesap(it), it.metin("oyun", M), it.metin("ad", M), it.sayi("an_ms"), it.sayi("toplam_dk"),
                    it.sayi("onceki_an_ms"), it.sayiYaDa("son_oynama_ms"),
                ).also { s -> if (s.oncekiAnMs >= s.anMs) throw SemaHatasi() }
            }
            "oturum" -> a("kaynak", "oyun", "ad", "bas_ms", "bit_ms", "pay_ms").let {
                it to HesapOturumu(hesap(it), it.metin("oyun", M), it.metin("ad", M), it.sayi("bas_ms"), it.sayi("bit_ms"), it.sayi("pay_ms"))
                    .also { o -> if (o.basMs >= o.bitMs) throw SemaHatasi() }
            }
            "kaynak_hali" -> a("kaynak", "an_ms", "hal", "bitis_ms").let {
                it to HesapKaynakHali(hesap(it), it.sayi("an_ms"), HesapHalTuru.koddan(it.metin("hal")) ?: throw SemaHatasi(), it.sayiYaDa("bitis_ms"))
            }
            "pc_ziyaret" -> if (surum < 2) throw SemaHatasi() else a("an_ms", "son_ms", "alan", "adet").let {
                it to PcZiyareti(it.sayi("an_ms"), it.sayi("son_ms"), it.metin("alan", desen = GozlemKanali.ALAN), it.sayi("adet", 1, GozlemKanali.AZAMI_ZIYARET_ADEDI))
                    .also { z -> if (z.anMs > z.sonMs) throw SemaHatasi() }
            }
            "pc_arama" -> if (surum < 2) throw SemaHatasi() else a("an_ms", "motor", "sorgu").let {
                it to PcAramasi(it.sayi("an_ms"), it.metin("motor", desen = GozlemKanali.MOTOR), it.metin("sorgu", M, 1, GozlemKanali.SORGU))
            }
            else -> throw SemaHatasi()
        }
        return SiraliKayit(if (siraVar) alan.sayi("sira") else -1, kayit)
    }

    private fun hesap(a: Alanlar) = HesapKaynagi.koddan(a.metin("kaynak")) ?: throw SemaHatasi()

    /** Defterdeki kimlik JSON'undan kayıt; bozuksa `null`. */
    fun anahtardan(anahtar: String): UzakKayit? = try {
        @Suppress("UNCHECKED_CAST")
        (KanalJson.oku(anahtar) as? Map<String, Any?>)?.let { kayit(it, siraVar = false).kayit }
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: SemaHatasi) {
        null
    }
}

// =================================================================================================================
// Yukarı çerçeveler (telefon → PC): kimlik, imleç, kaynak anahtarı, silme isteği. Başka hiçbir şey [K].
// =================================================================================================================

/**
 * Telefonun yollayabildiği tek çerçeve türü. Metin alanları yalnız sabit biçimli kimliklerdir ve kurucu desene
 * uymayanı reddeder ([IllegalArgumentException]); kalan alanlar sayı ve mantıktır. Kaynak alanı yalnız `pc`
 * olabildiği için alan değil sabittir.
 */
sealed class YukariCerceve {
    abstract val tur: String
    protected abstract fun govde(m: LinkedHashMap<String, Any?>)

    /** Bağlantının sürümüyle ([surum]; GOZLEM.md: telefonun her çerçevesi `hello`'nun `v`'sini taşır). */
    fun yaz(surum: Long = GozlemKanali.ILK_SURUM): String {
        require(surum in GozlemKanali.SURUMLER) { "sürüm" }
        require((this as? Ayar)?.siteler == null || surum >= 2) { "siteler yalnız sürüm 2'de" }
        return KanalJson.yaz(linkedMapOf<String, Any?>("v" to surum, "type" to tur).also { govde(it) })
    }

    class Hello(val deviceId: String, val clientNonce: String) : YukariCerceve() {
        init {
            require(GozlemKanali.OPAK_ID.matches(deviceId)) { "device_id biçimi" }
            require(clientNonce.length in 24..88 && GozlemKanali.BASE64.matches(clientNonce)) { "client_nonce biçimi" }
        }

        override val tur get() = "hello"
        override fun govde(m: LinkedHashMap<String, Any?>) {
            m["device_id"] = deviceId
            m["client_nonce"] = clientNonce
        }
    }

    class AuthResponse(val signature: String) : YukariCerceve() {
        init {
            require(signature.length in 1..256 && GozlemKanali.BASE64.matches(signature)) { "signature biçimi" }
        }

        override val tur get() = "auth_response"
        override fun govde(m: LinkedHashMap<String, Any?>) {
            m["signature"] = signature
        }
    }

    /** Çekme ve teslim onayı: [gunlukId] tutuyorsa [sonraSira]'ya kadar olanlar teslim alınmış sayılır. */
    class Iste(val gunlukId: String?, val sonraSira: Long, val azami: Int? = null) : YukariCerceve() {
        init {
            require(gunlukId == null || GozlemKanali.GUNLUK_ID.matches(gunlukId)) { "gunluk_id biçimi" }
            require(sonraSira in 0..GozlemKanali.AZAMI_SAYI) { "sonra_sira aralığı" }
            require(azami == null || azami in 1..GozlemKanali.PARCA_ADET) { "azami aralığı" }
        }

        override val tur get() = "iste"
        override fun govde(m: LinkedHashMap<String, Any?>) {
            m["gunluk_id"] = gunlukId
            m["sonra_sira"] = sonraSira
            azami?.let { m["azami"] = it.toLong() }
        }
    }

    /** PC kaynağının anahtarı; [basliklar] ya da [siteler] (yalnız v2) `null` ise PC'deki değer kalır. */
    class Ayar(val acik: Boolean, val basliklar: Boolean? = null, val siteler: Boolean? = null) : YukariCerceve() {
        override val tur get() = "ayar"
        override fun govde(m: LinkedHashMap<String, Any?>) {
            m["kaynak"] = "pc"
            m["acik"] = acik
            basliklar?.let { m["basliklar"] = it }
            siteler?.let { m["siteler"] = it }
        }
    }

    /** PC'deki kopyayı siler: [yalnizPc] ise PC kaynağınınkini, değilse bütün kaynaklarınkini. */
    class Sil(val yalnizPc: Boolean) : YukariCerceve() {
        override val tur get() = "sil"
        override fun govde(m: LinkedHashMap<String, Any?>) {
            if (yalnizPc) m["kaynak"] = "pc"
        }
    }
}

/**
 * Yukarı şemanın (`GozlemYukari`, `gozlemYukariCoz`) Kotlin hâli: telefonun yolladığı her çerçeve yollanmadan önce
 * bundan geçer; testler hem vektörleri hem sahte servisin aldığı her çerçeveyi bununla sınar.
 */
object GozlemYukariDenetci {
    private val ZARF = setOf("v", "type")

    /** Döner: çerçevenin `type`'ı ya da ret kodu. [baglanti]: bağlantının sabit sürümü (`null`: ilk çerçeve). */
    fun denetle(ham: String, baglanti: Long? = null): Cozum<String> = GozlemCozucu.zarf(ham, GozlemKanali.AZAMI_YUKARI, baglanti) { tur, m, v ->
        when (tur) {
            "hello" -> Alanlar(m, ZARF + setOf("device_id", "client_nonce")).let {
                it.metin("device_id", desen = GozlemKanali.OPAK_ID)
                it.metin("client_nonce", 88, 24, GozlemKanali.BASE64)
            }
            "auth_response" -> Alanlar(m, ZARF + setOf("signature")).metin("signature", 256, 1, GozlemKanali.BASE64)
            "iste" -> Alanlar(m, ZARF + setOf("gunluk_id", "sonra_sira", "azami")).let {
                if (!it.bosOlabilir("gunluk_id")) it.metin("gunluk_id", desen = GozlemKanali.GUNLUK_ID)
                it.sayi("sonra_sira")
                it.sayiYaDa("azami", 1, GozlemKanali.PARCA_ADET.toLong())
            }
            "ayar" -> Alanlar(m, ZARF + setOf("kaynak", "acik", "basliklar") + (if (v >= 2) setOf("siteler") else emptySet())).let {
                if (it.metin("kaynak") != "pc") throw SemaHatasi()
                it.mantik("acik")
                it.mantikYaDa("basliklar")
                it.mantikYaDa("siteler")
            }
            "sil" -> Alanlar(m, ZARF + setOf("kaynak")).let {
                if (it.metinYaDa("kaynak").let { k -> k != null && k != "pc" }) throw SemaHatasi()
            }
            else -> throw SemaHatasi()
        }
        tur
    }
}

// =================================================================================================================
// JSON (bağımlılık eklememek için; `JSON.parse` ve `JSON.stringify` ile aynı kurallar)
// =================================================================================================================

/**
 * En küçük katı JSON. Okuma: nesne -> `LinkedHashMap` (yinelenen ad sonuncuyu alır, `JSON.parse` gibi), dizi ->
 * `List`, tam sayı değerli ve güvenli aralıktaki sayı -> `Long` (`1.0` da `1`'dir), öteki sayı -> `Double`.
 * Yazma `JSON.stringify` kaçışıyla: kayıt kimliği ([UzakKayit.anahtar]) servisinkiyle bayt bayt aynı olmalı.
 */
object KanalJson {
    private const val AZAMI_DERINLIK = 16

    /** Bozuk girdi [IllegalArgumentException]. */
    fun oku(metin: String): Any? {
        val o = Okuyucu(metin)
        o.bosluk()
        val d = o.deger(0)
        o.bosluk()
        require(o.i == metin.length) { "JSON sonunda fazlalık" }
        return d
    }

    fun yaz(d: Any?): String = StringBuilder().also { yaz(d, it) }.toString()

    private fun yaz(d: Any?, sb: StringBuilder) {
        when (d) {
            null -> sb.append("null")
            is String -> metinYaz(d, sb)
            is Boolean, is Long, is Int -> sb.append(d.toString())
            is Map<*, *> -> {
                sb.append('{')
                var ilk = true
                for ((k, v) in d) {
                    if (!ilk) sb.append(',')
                    ilk = false
                    metinYaz(k as String, sb)
                    sb.append(':')
                    yaz(v, sb)
                }
                sb.append('}')
            }
            is List<*> -> {
                sb.append('[')
                d.forEachIndexed { i, v ->
                    if (i > 0) sb.append(',')
                    yaz(v, sb)
                }
                sb.append(']')
            }
            else -> throw IllegalArgumentException("yazılamaz tür")
        }
    }

    /** `JSON.stringify` (ES2019 iyi biçimli): kısa kaçışlar, öteki denetim karakterleri ve tek vekiller `\uxxxx`. */
    private fun metinYaz(s: String, sb: StringBuilder) {
        sb.append('"')
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c == '"' -> sb.append("\\\"")
                c == '\\' -> sb.append("\\\\")
                c == '\b' -> sb.append("\\b")
                c == '\u000C' -> sb.append("\\f")
                c == '\n' -> sb.append("\\n")
                c == '\r' -> sb.append("\\r")
                c == '\t' -> sb.append("\\t")
                c < ' ' -> sb.append("\\u").append(String.format("%04x", c.code))
                Character.isHighSurrogate(c) && i + 1 < s.length && Character.isLowSurrogate(s[i + 1]) -> {
                    sb.append(c).append(s[i + 1])
                    i++
                }
                Character.isSurrogate(c) -> sb.append("\\u").append(String.format("%04x", c.code))
                else -> sb.append(c)
            }
            i++
        }
        sb.append('"')
    }

    private class Okuyucu(val s: String) {
        var i = 0

        fun bosluk() {
            while (i < s.length && (s[i] == ' ' || s[i] == '\t' || s[i] == '\n' || s[i] == '\r')) i++
        }

        fun deger(derinlik: Int): Any? {
            require(derinlik <= AZAMI_DERINLIK) { "çok derin" }
            require(i < s.length) { "beklenmeyen son" }
            return when (val c = s[i]) {
                '{' -> nesne(derinlik)
                '[' -> dizi(derinlik)
                '"' -> metin()
                't' -> sabit("true", true)
                'f' -> sabit("false", false)
                'n' -> sabit("null", null)
                else -> if (c == '-' || c in '0'..'9') sayi() else throw IllegalArgumentException("beklenmeyen karakter")
            }
        }

        private fun sabit(ad: String, d: Any?): Any? {
            require(s.startsWith(ad, i)) { "beklenmeyen sabit" }
            i += ad.length
            return d
        }

        private fun nesne(derinlik: Int): Map<String, Any?> {
            val m = LinkedHashMap<String, Any?>()
            i++
            bosluk()
            if (i < s.length && s[i] == '}') return m.also { i++ }
            while (true) {
                bosluk()
                require(i < s.length && s[i] == '"') { "ad bekleniyordu" }
                val k = metin()
                bosluk()
                require(i < s.length && s[i] == ':') { "':' bekleniyordu" }
                i++
                bosluk()
                m[k] = deger(derinlik + 1)
                bosluk()
                require(i < s.length) { "beklenmeyen son" }
                when (s[i++]) {
                    ',' -> continue
                    '}' -> return m
                    else -> throw IllegalArgumentException("',' ya da '}' bekleniyordu")
                }
            }
        }

        private fun dizi(derinlik: Int): List<Any?> {
            val l = ArrayList<Any?>()
            i++
            bosluk()
            if (i < s.length && s[i] == ']') return l.also { i++ }
            while (true) {
                bosluk()
                l.add(deger(derinlik + 1))
                bosluk()
                require(i < s.length) { "beklenmeyen son" }
                when (s[i++]) {
                    ',' -> continue
                    ']' -> return l
                    else -> throw IllegalArgumentException("',' ya da ']' bekleniyordu")
                }
            }
        }

        private fun metin(): String {
            i++
            val sb = StringBuilder()
            while (true) {
                require(i < s.length) { "kapanmamış metin" }
                val c = s[i++]
                when {
                    c == '"' -> return sb.toString()
                    c == '\\' -> {
                        require(i < s.length) { "yarım kaçış" }
                        when (s[i++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                require(i + 4 <= s.length) { "yarım \\u" }
                                val h = s.substring(i, i + 4)
                                require(h.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) { "bozuk \\u" }
                                sb.append(h.toInt(16).toChar())
                                i += 4
                            }
                            else -> throw IllegalArgumentException("bilinmeyen kaçış")
                        }
                    }
                    c < ' ' -> throw IllegalArgumentException("metinde denetim karakteri")
                    else -> sb.append(c)
                }
            }
        }

        private fun sayi(): Any {
            val bas = i
            if (s[i] == '-') i++
            require(i < s.length) { "yarım sayı" }
            if (s[i] == '0') i++ else {
                require(s[i] in '1'..'9') { "bozuk sayı" }
                while (i < s.length && s[i] in '0'..'9') i++
            }
            if (i < s.length && s[i] == '.') {
                i++
                require(i < s.length && s[i] in '0'..'9') { "bozuk kesir" }
                while (i < s.length && s[i] in '0'..'9') i++
            }
            if (i < s.length && (s[i] == 'e' || s[i] == 'E')) {
                i++
                if (i < s.length && (s[i] == '+' || s[i] == '-')) i++
                require(i < s.length && s[i] in '0'..'9') { "bozuk üs" }
                while (i < s.length && s[i] in '0'..'9') i++
            }
            val t = s.substring(bas, i)
            // Sözleşmenin sayıları en çok 2^53-1'dir (16 hane); bundan çok uzun damga güvenli tam sayı olamaz ve
            // BigDecimal'e verilmez: binlerce haneli damgada çözme ve sondaki sıfırları atma saniyelerce sürer (bir
            // çerçeve kimlikten önce de gelir). Kesirli sayı olarak döner; şema tam sayı isteyen alanda reddeder.
            if (t.length > AZAMI_SAYI_DAMGASI) return t.toDouble()
            val bd = try {
                BigDecimal(t)
            } catch (_: NumberFormatException) {
                throw IllegalArgumentException("bozuk sayı")
            }
            val tam = bd.signum() == 0 || bd.stripTrailingZeros().scale() <= 0
            return if (tam && bd.abs() <= GUVENLI) bd.toLong() else bd.toDouble()
        }
    }

    private val GUVENLI = BigDecimal.valueOf(GozlemKanali.AZAMI_SAYI)

    /** BigDecimal'e verilen en uzun sayı damgası (karakter). */
    private const val AZAMI_SAYI_DAMGASI = 40
}
