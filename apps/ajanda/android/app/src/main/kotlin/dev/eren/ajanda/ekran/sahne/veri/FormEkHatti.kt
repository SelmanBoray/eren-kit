package dev.eren.ajanda.ekran.sahne.veri

import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Formun fotoğraf hattı: seçilen görseli kayda eklenebilir hâle getirir (küçültür, özetini çıkarır, saklar) ve atılanı
 * siler. Gerçeği `dev.eren.ajanda.ek` paketindeki `EkDeposu`'dur (`hazirla(uri): EkBilgisi`, `sil(ekId)`); o paket bu
 * dilim yazılırken depoda yoktu, form bu yüzün arkasında [GeciciEkHatti] ile çalışır. Bağlarken yalnız bu arayüzü
 * `EkDeposu`'na uyarlayan bir sınıf yazılır.
 *
 * Bütün yöntemler eşzamanlıdır ve dosyaya dokunur: ana iş parçacığından çağrılmaz ([FormDeposu] arka iş parçacığında).
 */
interface FormEkHatti {
    /** [uri]: sistem fotoğraf seçicisinin verdiği içerik adresi (`content://`). */
    fun hazirla(uri: String): FormEki

    fun sil(ekId: String)
}

/**
 * Geçici ek hattı (gerçek `EkDeposu` gelene dek): dosya üretmez, görseli açmaz; adresten kararlı bir kimlik ve sahte
 * üstveri verir. v3 bayrağı kapalıyken ([FormKapisi.V3_YAZMA_ACIK]) formda fotoğraf bölümü görünmediği için üretimde
 * çağrılmaz; bayrak açık görüntülerde ve testlerde kullanılır.
 */
class GeciciEkHatti(private val zaman: () -> Long = System::currentTimeMillis) : FormEkHatti {
    private val sayac = AtomicLong()
    val silinenler: MutableSet<String> = ConcurrentHashMap.newKeySet()

    override fun hazirla(uri: String): FormEki {
        val ozet = MessageDigest.getInstance("SHA-256").digest(uri.toByteArray()).joinToString("") { "%02x".format(it) }
        return FormEki(
            ekId = "ek_${sayac.incrementAndGet()}_${ozet.take(8)}",
            bayt = 1L + (ozet.take(4).toLong(16) % 400_000L),
            genislik = 1600,
            yukseklik = 1200,
            ozet = ozet,
            olusturmaMs = zaman(),
        )
    }

    override fun sil(ekId: String) {
        silinenler += ekId
    }
}

/**
 * Bağlantı adresinin denetimi (sözleşme v3 `baglantilar.url`, `ajandaUrlAlanAdi`'nin kuralları; çekirdekte Kotlin'e açık
 * bir denetçi yok). Yalnız yazdırılabilir ASCII, boşluk ve `"<>\^`{|}` yok; küçük harf `https://` ya da `http://`;
 * yetkide `@` yok; ana bilgisayar `.` ile ayrılmış 1..63 karakterlik etiketler (harf ya da rakamla başlayıp biten) ya da
 * köşeli ayraçlı IPv6; port 1..65535, baştaki sıfırsız. Kullanıcı "ornek.com" yazarsa `https://` eklenir ([duzelt]).
 */
object BaglantiDenetimi {
    const val URL_SINIRI = 2000

    private val YASAK = setOf('"', '<', '>', '\\', '^', '`', '{', '|', '}')
    private val ETIKET = Regex("^[A-Za-z0-9]([A-Za-z0-9_-]{0,61}[A-Za-z0-9])?$")

    /** Kullanıcının yazdığını adrese çevirir: kenar boşlukları atılır, şemasızsa `https://` eklenir, şema küçültülür. */
    fun duzelt(ham: String): String {
        val s = ham.trim()
        val i = s.indexOf("://")
        if (i < 0) return "https://$s"
        return s.substring(0, i).lowercase() + s.substring(i)
    }

    /** Adres geçerliyse küçük harf alan adı (gösterilecek ad), değilse `null`. */
    fun alanAdi(url: String): String? {
        if (url.isEmpty() || url.length > URL_SINIRI) return null
        if (url.any { it.code !in 0x21..0x7E || it in YASAK }) return null
        val govde = when {
            url.startsWith("https://") -> url.removePrefix("https://")
            url.startsWith("http://") -> url.removePrefix("http://")
            else -> return null
        }
        val yetki = govde.substringBefore('/').substringBefore('?').substringBefore('#')
        if (yetki.isEmpty() || '@' in yetki) return null
        val (ana, port) = if (yetki.startsWith("[")) {
            val kapa = yetki.indexOf(']')
            if (kapa < 0) return null
            val ip = yetki.substring(1, kapa)
            if (ip.isEmpty() || ip.any { !(it.isLetterOrDigit() || it == ':' || it == '.') }) return null
            val kalan = yetki.substring(kapa + 1)
            if (kalan.isNotEmpty() && !kalan.startsWith(":")) return null
            "[$ip]" to kalan.removePrefix(":").ifEmpty { null }
        } else {
            val p = yetki.indexOf(':')
            if (p < 0) yetki to null else yetki.substring(0, p) to yetki.substring(p + 1)
        }
        if (port != null) {
            if (port.isEmpty() || port.length > 5 || port.any { !it.isDigit() } || port.startsWith("0")) return null
            if (port.toInt() !in 1..65535) return null
        }
        if (!ana.startsWith("[")) {
            if (ana.length > 253) return null
            if (ana.split('.').any { !ETIKET.matches(it) }) return null
        }
        return ana.lowercase()
    }

    fun gecerliMi(url: String): Boolean = alanAdi(url) != null
}

/** Gerçek fotoğraf hattına ([dev.eren.ajanda.ek.EkDeposu]) uyarlayıcı: üretimde bu verilir (`EkDeposu.al(context)`). */
class EkDeposuHatti(private val depo: dev.eren.ajanda.ek.EkDeposu) : FormEkHatti {
    override fun hazirla(uri: String): FormEki {
        val e = depo.hazirla(android.net.Uri.parse(uri))
        return FormEki(e.ekId, e.mime, e.bayt, e.genislik, e.yukseklik, e.ozet, e.olusturmaMs)
    }

    override fun sil(ekId: String) = depo.sil(ekId)
}
