package dev.eren.ajanda.ekran.sahne

import org.junit.runners.model.FrameworkMethod
import org.robolectric.RobolectricTestRunner
import org.robolectric.internal.bytecode.InstrumentationConfiguration

/**
 * Bu modülün Robolectric koşucusu: UniFFI bağlamaları (`dev.eren.ajanda.cekirdek`, üretilen kod) kum havuzunun sınıf
 * yükleyicisine alınmaz; test JVM'indeki tek kopyadan (uygulama sınıf yükleyicisi) gelir.
 *
 * Neden: Rust çekirdeği geri çağrı tablolarını (KimlikKabugu, ZamanKabugu, AlarmKabugu, Gozlemci ...) **süreç başına
 * tek** tutar ve son kaydeden kazanır (`uniffi_core` `UniffiForeignPointerCell::set`). Robolectric bağlamaları kendi
 * sınıf yükleyicisine yeniden yüklerse (ör. etkinliği gerçekten kurup çekirdeği açan bir test) bağlamaların ikinci
 * kopyası ilk çağrıda tabloları kendi geri çağrılarıyla değiştirir; tutamak tabloları (handle map) ise kopya başına
 * ayrıdır. O andan sonra aynı JVM'de öteki kopyadan açılan çekirdek, geri çağrıyı yanlış kopyanın tutamak
 * tablosuna sorar: `ekle` gibi çağrılar `CekirdekHatasi.KabukCagrisi("beklenmeyen kabuk hatası: not enough bytes
 * remaining in buffer (0 < 4)")` ile düşer (sonuç sırası test sırasına bağlıdır). Tek kopya bunu kökten önler.
 *
 * Bağlamalar yalnız JNA (`com.sun.`), `java.` ve `kotlin.` kullanır; bunları Robolectric zaten paylaşır.
 * Robolectric kullanan her test bu koşucuyla koşar (`@RunWith(SahneKosucusu::class)`).
 */
class SahneKosucusu(sinif: Class<*>) : RobolectricTestRunner(sinif) {
    override fun createClassLoaderConfig(method: FrameworkMethod): InstrumentationConfiguration =
        InstrumentationConfiguration.Builder(super.createClassLoaderConfig(method))
            .doNotAcquirePackage(BAGLAMA_PAKETI)
            .build()

    companion object {
        /** UniFFI'nin ürettiği Kotlin bağlamalarının paketi (`cekirdek/uniffi.toml`). */
        const val BAGLAMA_PAKETI = "dev.eren.ajanda.cekirdek."
    }
}
