package dev.eren.ajanda.kimlik

import android.content.Context
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * PC'nin açık anahtarının (eşleşmedeki `server_public_key`, SPKI DER) kabuktaki kopyası: `/gozlem` istemcisi
 * (`gozlem/PcKanalIstemcisi.kt`) PC'nin imzasını bununla doğrular.
 *
 * Neden kopya: anahtar çekirdeğin eşleşme kaydındadır ve çekirdek onu dışarı vermez; `/gozlem` el sıkışması
 * tasarım gereği çekirdeğe girmez (KULIS-KAYNAKLAR.md §5.3). Çekirdek PC imzasını yalnız eşleşmedeki (QR'dan gelen,
 * güven çapası olan) anahtarla doğrular ([KeystoreKimlik.dogrula]); doğrulama **tuttuğunda** o anahtar buraya yazılır.
 * Böylece önceden eşleşmiş telefon da ilk `/ajanda` bağlantısında anahtarı edinir, yeni eşleştirme gerekmez. Eşleşme
 * başka bir PC'ye geçince ilk başarılı doğrulama kopyayı yeniler; eşleşme kaldırılınca (cihaz anahtarı silinince)
 * kopya da silinir. Açık anahtardır, gizli değildir; yine de `noBackupFilesDir`'dedir (yedeğe ve aktarıma girmez).
 *
 * Hiçbir yöntemi atmaz: çekirdeğin motor kilidi altında çağrılır, kimlik kabuğunun davranışını değiştiremez.
 */
class PcAnahtari internal constructor(private val dosyaKaynagi: () -> File) {
    private val kilit = Any()

    @Volatile
    private var onbellek: ByteArray? = null

    @Volatile
    private var okundu = false

    private val dosya: File by lazy(dosyaKaynagi)

    /** Saklanan anahtar; yoksa ya da bozuksa `null`. */
    fun oku(): ByteArray? {
        if (okundu) return onbellek?.copyOf()
        synchronized(kilit) {
            if (!okundu) {
                onbellek = try {
                    dosya.takeIf { it.isFile }?.readBytes()?.takeIf { P256.acikAnahtarMi(it) }
                } catch (_: Exception) {
                    null
                }
                okundu = true
            }
            return onbellek?.copyOf()
        }
    }

    /** PC'nin imzası bu anahtarla tuttu: farklıysa yazılır. */
    fun dogrulandi(der: ByteArray) {
        if (!P256.acikAnahtarMi(der)) return
        try {
            synchronized(kilit) {
                if (oku()?.contentEquals(der) == true) return
                dosya.parentFile?.mkdirs()
                val gecici = File(dosya.parentFile, dosya.name + ".yeni")
                gecici.writeBytes(der)
                try {
                    Files.move(gecici.toPath(), dosya.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
                } catch (_: AtomicMoveNotSupportedException) {
                    Files.move(gecici.toPath(), dosya.toPath(), StandardCopyOption.REPLACE_EXISTING)
                }
                onbellek = der.copyOf()
                okundu = true
            }
        } catch (_: Exception) {
            // yazılamadı: sonraki doğrulamada yeniden denenir
        }
    }

    fun sil() {
        try {
            synchronized(kilit) {
                onbellek = null
                okundu = true
                dosya.delete()
            }
        } catch (_: Exception) {
        }
    }

    companion object {
        const val DOSYA = "pc-anahtari.der"

        @Volatile
        private var ornek: PcAnahtari? = null

        /** Süreç başına tek kopya (kimlik kabuğu ve `/gozlem` istemcisi aynı önbelleği görür). */
        fun al(context: Context): PcAnahtari {
            val u = context.applicationContext ?: context
            return ornek ?: synchronized(this) {
                ornek ?: PcAnahtari { File(u.noBackupFilesDir, DOSYA) }.also { ornek = it }
            }
        }

        /** Yalnız test: verilen dosyada. */
        internal fun dosyada(f: File) = PcAnahtari { f }
    }
}
