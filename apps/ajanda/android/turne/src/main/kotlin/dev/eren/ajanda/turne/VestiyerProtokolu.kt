package dev.eren.ajanda.turne

/**
 * `/vestiyer` taşımasının çerçeveleri (VESTIYER.md §10, §11; şema `apps/phone/protocol/src/vestiyer.ts`, vektörler
 * `vestiyer-mesaj.json`). Her çerçeve [TurneJson]'un katı okuyucusundan geçer (§1'in JSON metni kuralları iki yönde
 * de: sayı yazımı, eşsiz vekil, derinlik, yinelenen anahtar); büyük sayılar hiçbir zaman BigInteger ya da Double'a
 * çevrilmez. Sıra (sözleşmedeki gibi): boy (`mesaj_cok_buyuk`), JSON metni (`gecersiz_mesaj`), `v` sayı ve 1 değil
 * (`protokol_uyumsuz`), katı şema (`gecersiz_mesaj`). Çözücüler atmaz.
 *
 * Aşağı çerçeve çözücüsü istemcinindir; yukarı çözücü ve aşağı kodlayıcı yalnız sahte servis ve vektör sınamaları
 * içindir (aynı dosyada, şema tek yerde dursun).
 */
internal object Vestiyer {
    const val YOL = "/vestiyer"
    const val ONEK_KIMLIK = "eren-vestiyer-auth-v1"
    const val ONEK_BAG = "eren-vestiyer-bag-v1"

    /** Çerçeve sınırları (UTF-16 birimi; taşıma katmanı aynı sayıyı baytta uygular). */
    const val AZAMI_YUKARI = 512 * 1024
    const val AZAMI_ASAGI = 2 * 1024 * 1024
    const val KUTU_ADET = 100
    const val KIMLIK_MS = 10_000L
    const val KOY_DAKIKA = 60
    const val PING_MS = 30_000L

    val KANAL_HATALARI = setOf(
        "protokol_uyumsuz", "gecersiz_mesaj", "mesaj_cok_buyuk", "zaman_asimi", "ic_hata", "yetkisiz",
        "imza_gecersiz", "ip_uyusmuyor", "cihaz_bilinmiyor", "kanal_desteklenmiyor", "kart_gecersiz",
    )
    val SONUC_KODLARI = setOf("alici_bilinmiyor", "kota_asildi", "zarf_gecersiz", "cok_sik")

    /** Kimlik metni (§10): `rol` `cihaz` ya da `pc`; PC eşleşme anahtarlarıyla imzalanır. */
    fun kimlikMetni(rol: String, deviceId: String, clientNonce: String, serverNonce: String): String {
        require(rol == "cihaz" || rol == "pc")
        return Kodlama.satirlar(ONEK_KIMLIK, rol, "kanal:vestiyer", "kapsam:ajanda", deviceId, clientNonce, serverNonce)
    }

    /** Bağ metni (§10): bağ imza anahtarıyla; bu bağlantıda `bag_id`'nin sahibi olunduğunu kanıtlar. */
    fun bagMetni(deviceId: String, bagId: String, clientNonce: String, serverNonce: String): String =
        Kodlama.satirlar(ONEK_BAG, deviceId, bagId, clientNonce, serverNonce)

    private val BASE64 = Regex("^[A-Za-z0-9+/]+={0,2}$")
    private val OPAK = Regex("^[A-Za-z0-9_-]{1,64}$")
    private val ISTEK = Regex("^[A-Za-z0-9_-]{1,32}$")

    fun nonceMi(s: String) = s.length in 24..88 && BASE64.matches(s)
    fun imzaMetniMi(s: String) = s.length in 1..256 && BASE64.matches(s)
    fun opakIdMi(s: String) = OPAK.matches(s)
    fun istekIdMi(s: String) = ISTEK.matches(s)
}

/** Çözüm: geçerli çerçeve ya da sözleşmenin kodu (`mesaj_cok_buyuk`, `gecersiz_mesaj`, `protokol_uyumsuz`). */
internal sealed class Cozum<out T> {
    class Gecerli<T>(val c: T) : Cozum<T>()
    class Gecersiz(val kod: String) : Cozum<Nothing>() {
        override fun toString() = "Gecersiz($kod)"
    }
}

/** Ortak çözüm sırası; `sema` alanları denetler (katı), uymazsa `null`. */
private inline fun <T> cerceveCoz(ham: String, sinir: Int, sema: (String, JNesne, Alanlar) -> T?): Cozum<T> {
    if (ham.length > sinir) return Cozum.Gecersiz("mesaj_cok_buyuk")
    val n = TurneJson.oku(ham) as? JNesne ?: return Cozum.Gecersiz("gecersiz_mesaj")
    val v = n["v"]
    if (v is JSayi && v.yazim != "1") return Cozum.Gecersiz("protokol_uyumsuz")
    val a = Alanlar(n)
    if (!a.surumBir()) return Cozum.Gecersiz("gecersiz_mesaj")
    val tur = a.metin("type") ?: return Cozum.Gecersiz("gecersiz_mesaj")
    val c = sema(tur, n, a) ?: return Cozum.Gecersiz("gecersiz_mesaj")
    return Cozum.Gecerli(c)
}

private fun Alanlar.kati(vararg ad: String) = yalniz(setOf("v", "type", *ad))
private fun Alanlar.mantik(ad: String): Boolean? = (n[ad] as? JMantik)?.deger
private fun Alanlar.istegeBagliTam(ad: String): Pair<Boolean, Long?> =
    if (!var_(ad)) true to null else tam(ad).let { (it != null) to it }

private fun cerceve(type: String, vararg alanlar: Pair<String, JDeger>): JNesne =
    JNesne(linkedMapOf<String, JDeger>("v" to JSayi("1"), "type" to JMetin(type)).also { m -> alanlar.forEach { m[it.first] = it.second } })

/** Yukarı çerçeveler (cihaz → PC). */
internal sealed class VestiyerYukari {
    abstract val type: String
    abstract fun json(): JNesne
    fun yaz(): String = TurneJson.yaz(json())

    class Hello(val deviceId: String, val clientNonce: String) : VestiyerYukari() {
        override val type = "hello"
        override fun json() = cerceve(type, "device_id" to JMetin(deviceId), "client_nonce" to JMetin(clientNonce))
    }

    class AuthResponse(val signature: String, val kart: JNesne, val bagImza: String) : VestiyerYukari() {
        override val type = "auth_response"
        override fun json() = cerceve(type, "signature" to JMetin(signature), "kart" to kart, "bag_imza" to JMetin(bagImza))
    }

    class Koy(val istekId: String, val yuva: String, val zarf: JNesne) : VestiyerYukari() {
        override val type = "koy"
        override fun json() = cerceve(type, "istek_id" to JMetin(istekId), "yuva" to JMetin(yuva), "zarf" to zarf)
    }

    class Al(val kutuId: String?, val sonraSira: Long, val azami: Int? = null) : VestiyerYukari() {
        override val type = "al"
        override fun json() = cerceve(type, "kutu_id" to (kutuId?.let(::JMetin) ?: JBos), "sonra_sira" to TurneJson.sayi(sonraSira))
            .also { n -> azami?.let { n.alanlar["azami"] = TurneJson.sayi(it.toLong()) } }
    }

    class GeriAl(val istekId: String, val alici: String? = null, val yuva: String? = null) : VestiyerYukari() {
        override val type = "geri_al"
        override fun json() = cerceve(type, "istek_id" to JMetin(istekId)).also { n ->
            alici?.let { n.alanlar["alici"] = JMetin(it) }
            yuva?.let { n.alanlar["yuva"] = JMetin(it) }
        }
    }

    override fun toString() = "VestiyerYukari($type)"

    companion object {
        /** Sahte servis ve vektörler için yukarı çözücü (sözleşmedeki servis denetimleriyle aynı sıra). */
        fun coz(ham: String): Cozum<VestiyerYukari> = cerceveCoz(ham, Vestiyer.AZAMI_YUKARI) { tur, n, a ->
            when (tur) {
                "hello" -> if (!a.kati("device_id", "client_nonce")) null else {
                    val d = a.metin("device_id")?.takeIf(Vestiyer::opakIdMi)
                    val c = a.metin("client_nonce")?.takeIf(Vestiyer::nonceMi)
                    if (d == null || c == null) null else Hello(d, c)
                }
                "auth_response" -> if (!a.kati("signature", "kart", "bag_imza")) null else {
                    val s = a.metin("signature")?.takeIf(Vestiyer::imzaMetniMi)
                    val k = (n["kart"] as? JNesne)?.takeIf { KartHam.coz(it) != null }
                    val b = a.metin("bag_imza")?.takeIf { a.ikili("bag_imza", Turne.IMZA_DER_EN_AZ, Turne.IMZA_DER_AZAMI)?.get(0) == 0x30.toByte() }
                    if (s == null || k == null || b == null) null else AuthResponse(s, k, b)
                }
                "koy" -> if (!a.kati("istek_id", "yuva", "zarf")) null else {
                    val i = a.metin("istek_id")?.takeIf(Vestiyer::istekIdMi)
                    val y = a.bagId("yuva")
                    val z = (n["zarf"] as? JNesne)?.takeIf { ZarfHam.coz(TurneJson.yaz(it)).first != null }
                    if (i == null || y == null || z == null) null else Koy(i, y, z)
                }
                "al" -> if (!a.kati("kutu_id", "sonra_sira", "azami") || !a.var_("kutu_id")) null else {
                    val k = n["kutu_id"]
                    val kutu = if (k == JBos) null else a.hex16("kutu_id")
                    val s = a.tam("sonra_sira")
                    val (azOk, az) = a.istegeBagliTam("azami")
                    if ((k != JBos && kutu == null) || s == null || !azOk || (az != null && az !in 1..Vestiyer.KUTU_ADET.toLong())) null
                    else Al(kutu, s, az?.toInt())
                }
                "geri_al" -> if (!a.kati("istek_id", "alici", "yuva")) null else {
                    val i = a.metin("istek_id")?.takeIf(Vestiyer::istekIdMi)
                    val al = if (a.var_("alici")) a.bagId("alici") ?: return@cerceveCoz null else null
                    val yu = if (a.var_("yuva")) a.bagId("yuva") ?: return@cerceveCoz null else null
                    if (i == null) null else GeriAl(i, al, yu)
                }
                else -> null
            }
        }
    }
}

/** Aşağı çerçeveler (PC → cihaz). */
internal sealed class VestiyerAsagi {
    abstract val type: String
    abstract fun json(): JNesne
    fun yaz(): String = TurneJson.yaz(json())

    class AuthChallenge(val serverNonce: String, val serverSignature: String) : VestiyerAsagi() {
        override val type = "auth_challenge"
        override fun json() = cerceve(type, "server_nonce" to JMetin(serverNonce), "server_signature" to JMetin(serverSignature))
    }

    class Welcome(val kutuId: String, val sonSira: Long, val serverTimeMs: Long, val azamiBayt: Long, val kullanilanBayt: Long, val azamiZarf: Long) : VestiyerAsagi() {
        override val type = "welcome"
        override fun json() = cerceve(
            type, "kutu_id" to JMetin(kutuId), "son_sira" to TurneJson.sayi(sonSira), "server_time_ms" to TurneJson.sayi(serverTimeMs),
            "kota" to TurneJson.nesne(
                "azami_bayt" to TurneJson.sayi(azamiBayt), "kullanilan_bayt" to TurneJson.sayi(kullanilanBayt),
                "azami_zarf" to TurneJson.sayi(azamiZarf),
            ),
        )
    }

    class Sonuc(val istekId: String, val ok: Boolean, val sira: Long? = null, val silinen: Long? = null, val code: String? = null) : VestiyerAsagi() {
        override val type = "sonuc"
        override fun json() = cerceve(type, "istek_id" to JMetin(istekId), "ok" to JMantik(ok)).also { n ->
            sira?.let { n.alanlar["sira"] = TurneJson.sayi(it) }
            silinen?.let { n.alanlar["silinen"] = TurneJson.sayi(it) }
            code?.let { n.alanlar["code"] = JMetin(it) }
        }
    }

    class KutuOgesi(val sira: Long, val yuva: String, val konmaMs: Long, val zarf: JNesne) {
        fun json() = TurneJson.nesne(
            "sira" to TurneJson.sayi(sira), "yuva" to JMetin(yuva), "konma_ms" to TurneJson.sayi(konmaMs), "zarf" to zarf,
        )
    }

    class Kutu(val kutuId: String, val zarflar: List<KutuOgesi>, val sonSira: Long, val devami: Boolean) : VestiyerAsagi() {
        override val type = "kutu"
        override fun json() = cerceve(
            type, "kutu_id" to JMetin(kutuId), "zarflar" to JDizi(zarflar.map { it.json() }),
            "son_sira" to TurneJson.sayi(sonSira), "devami" to JMantik(devami),
        )
    }

    class Haber(val sonSira: Long) : VestiyerAsagi() {
        override val type = "haber"
        override fun json() = cerceve(type, "son_sira" to TurneJson.sayi(sonSira))
    }

    class Hata(val code: String) : VestiyerAsagi() {
        override val type = "error"
        override fun json() = cerceve(type, "code" to JMetin(code))
    }

    override fun toString() = "VestiyerAsagi($type)"

    companion object {
        /** İstemcinin aşağı çerçeve çözücüsü. Hiç atmaz. */
        fun coz(ham: String): Cozum<VestiyerAsagi> = cerceveCoz(ham, Vestiyer.AZAMI_ASAGI) { tur, n, a ->
            when (tur) {
                "auth_challenge" -> if (!a.kati("server_nonce", "server_signature")) null else {
                    val s = a.metin("server_nonce")?.takeIf(Vestiyer::nonceMi)
                    val i = a.metin("server_signature")?.takeIf(Vestiyer::imzaMetniMi)
                    if (s == null || i == null) null else AuthChallenge(s, i)
                }
                "welcome" -> if (!a.kati("kutu_id", "son_sira", "server_time_ms", "kota")) null else {
                    val k = n["kota"] as? JNesne
                    val ka = k?.let(::Alanlar)?.takeIf { it.yalniz(setOf("azami_bayt", "kullanilan_bayt", "azami_zarf")) }
                    val kutu = a.hex16("kutu_id")
                    val son = a.tam("son_sira")
                    val zaman = a.tam("server_time_ms")
                    val ab = ka?.tam("azami_bayt")
                    val kb = ka?.tam("kullanilan_bayt")
                    val az = ka?.tam("azami_zarf")
                    if (kutu == null || son == null || zaman == null || ab == null || kb == null || az == null) null
                    else Welcome(kutu, son, zaman, ab, kb, az)
                }
                "sonuc" -> if (!a.kati("istek_id", "ok", "sira", "silinen", "code")) null else {
                    val i = a.metin("istek_id")?.takeIf(Vestiyer::istekIdMi)
                    val ok = a.mantik("ok")
                    val (sOk, s) = a.istegeBagliTam("sira")
                    val (silOk, sil) = a.istegeBagliTam("silinen")
                    val kod = if (a.var_("code")) a.metin("code")?.takeIf { it in Vestiyer.SONUC_KODLARI } ?: return@cerceveCoz null else null
                    if (i == null || ok == null || !sOk || !silOk || ok != (kod == null)) null else Sonuc(i, ok, s, sil, kod)
                }
                "kutu" -> if (!a.kati("kutu_id", "zarflar", "son_sira", "devami")) null else {
                    val kutu = a.hex16("kutu_id")
                    val son = a.tam("son_sira")
                    val devami = a.mantik("devami")
                    val l = (n["zarflar"] as? JDizi)?.ogeler
                    if (kutu == null || son == null || devami == null || l == null || l.size > Vestiyer.KUTU_ADET) null else {
                        var onceki = 0L
                        val ogeler = ArrayList<KutuOgesi>(l.size)
                        for (o in l) {
                            val oa = Alanlar(o as? JNesne ?: return@cerceveCoz null)
                            if (!oa.yalniz(setOf("sira", "yuva", "konma_ms", "zarf"))) return@cerceveCoz null
                            val s = oa.sira() ?: return@cerceveCoz null
                            if (s <= onceki || s > son) return@cerceveCoz null
                            onceki = s
                            ogeler += KutuOgesi(
                                s, oa.bagId("yuva") ?: return@cerceveCoz null, oa.tam("konma_ms") ?: return@cerceveCoz null,
                                oa.n["zarf"] as? JNesne ?: return@cerceveCoz null,
                            )
                        }
                        Kutu(kutu, ogeler, son, devami)
                    }
                }
                "haber" -> if (!a.kati("son_sira")) null else a.tam("son_sira")?.let(::Haber)
                "error" -> if (!a.kati("code")) null else a.metin("code")?.takeIf { it in Vestiyer.KANAL_HATALARI }?.let(::Hata)
                else -> null
            }
        }
    }
}
