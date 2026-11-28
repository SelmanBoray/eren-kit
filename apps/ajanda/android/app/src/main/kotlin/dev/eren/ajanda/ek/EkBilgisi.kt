package dev.eren.ajanda.ek

/**
 * Bir ekin (fotoğrafın) üstverisi: sözleşme v3'teki `ekler` öğesinin Kotlin karşılığı
 * (`apps/phone/protocol/src/ajanda-alan.ts` `AjandaEki`, Rust `cekirdek/src/model/alan.rs`).
 *
 * - [ekId]: `^[A-Za-z0-9_-]{1,64}$`, telefon üretir, önek `e_` ([EkSinirlari.EK_ONEKI]).
 * - [mime]: bugün yalnız `image/jpeg` üretilir; sözleşme `image/webp`'yi de kabul eder.
 * - [bayt] ve [ozet]: küçültülmüş, saklanan son dosyanın boyu ve sha256'sı (küçük harf hex). Değişmez:
 *   görsel değişirse yeni bir [ekId] alınır.
 * - [genislik] ve [yukseklik]: ikisi birlikte; döndürme uygulanmış, gösterilen boyut.
 * - [kapak]: kayda yazarken yalnız `true` yazılır, kayıtta en çok bir tane. [EkDeposu.hazirla] her zaman
 *   `false` döndürür; kapağı form seçer.
 */
data class EkBilgisi(
    val ekId: String,
    val mime: String,
    val bayt: Long,
    val genislik: Int?,
    val yukseklik: Int?,
    val ozet: String,
    val kapak: Boolean,
    val olusturmaMs: Long,
)

/** Sözleşmenin sınırları (`AJANDA_SINIRLARI`, Rust `sinirlar::ajanda`) ve telefonun küçültme hedefi. */
object EkSinirlari {
    /** Bir kayıttaki en çok ek sayısı (`EK_ADET`). */
    const val EK_ADET = 8

    /** Bir ek dosyasının en büyük boyu (`EK_BAYT`, 4 MiB). */
    const val EK_BAYT = 4 * 1024 * 1024

    /** `genislik`/`yukseklik` üst sınırı (`EK_KENAR`). */
    const val EK_KENAR = 65_535

    /** Küçültmede en uzun kenar (px). */
    const val HEDEF_KENAR = 2048

    /** Küçültmede yumuşak boy hedefi: dosya başına yaklaşık 0,5–1 MB. */
    const val HEDEF_BAYT = 1024 * 1024

    const val EK_ONEKI = "e_"
    const val MIME_JPEG = "image/jpeg"

    private val EK_ID_DESENI = Regex("^[A-Za-z0-9_-]{1,64}$")

    /** `ek_id` sözleşmedeki biçimde mi (`OpakId`). Dosya adı olarak kullanılmadan önce de denetlenir. */
    fun ekIdGecerli(ekId: String): Boolean = EK_ID_DESENI.matches(ekId)
}

/**
 * [EkDeposu.hazirla] ve [DosyaEkDeposu.yerlestir]'in hataları. Hepsi [Exception]; arayüz kullanıcıya
 * [kullaniciMetni]'ni gösterebilir (kısa, Türkçe). Başka bir istisna sızmaz: beklenmeyenler [Okunamadi]
 * ya da [Yazilamadi] içine sarılır.
 */
sealed class EkHatasi(mesaj: String, neden: Throwable? = null) : Exception(mesaj, neden) {
    abstract val kullaniciMetni: String

    /** Kaynak açılamadı ya da okunamadı (izin bitti, dosya silindi, sağlayıcı hata verdi). */
    class Okunamadi(neden: Throwable? = null) : EkHatasi("kaynak okunamadı", neden) {
        override val kullaniciMetni get() = "Fotoğraf okunamadı."
    }

    /** Kaynak bir görsel değil, bozuk ya da bu cihaz biçimi çözemiyor (ör. API 26-27'de HEIC). */
    class Desteklenmiyor(ayrinti: String) : EkHatasi("görsel çözülemedi: $ayrinti") {
        override val kullaniciMetni get() = "Bu dosya açılamadı."
    }

    /** Kaynak, okunabilir sınırdan büyük ya da kalite ve boyut düşürülerek de [EkSinirlari.EK_BAYT]'a sığmadı. */
    class CokBuyuk(ayrinti: String) : EkHatasi("çok büyük: $ayrinti") {
        override val kullaniciMetni get() = "Fotoğraf çok büyük."
    }

    /** Çözme ya da küçültme sırasında bellek yetmedi. */
    class BellekYetmedi(neden: Throwable) : EkHatasi("bellek yetmedi", neden) {
        override val kullaniciMetni get() = "Fotoğraf işlenemedi, bellek yetmedi."
    }

    /** Özel depoya yazılamadı (disk dolu ya da başka bir giriş/çıkış hatası). */
    class Yazilamadi(neden: Throwable? = null) : EkHatasi("depoya yazılamadı", neden) {
        override val kullaniciMetni get() = "Fotoğraf kaydedilemedi. Depolama dolu olabilir."
    }

    /** [DosyaEkDeposu.yerlestir]: gelen baytlar beklenen özet, boy ya da `ek_id` biçimiyle tutmuyor. */
    class Gecersiz(ayrinti: String) : EkHatasi("geçersiz ek: $ayrinti") {
        override val kullaniciMetni get() = "Fotoğraf bozuk geldi."
    }
}
