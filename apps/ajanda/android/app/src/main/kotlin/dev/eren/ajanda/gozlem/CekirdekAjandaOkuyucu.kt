package dev.eren.ajanda.gozlem

import dev.eren.ajanda.cekirdek.AjandaKaydi
import dev.eren.ajanda.cekirdek.AjandaZamani
import dev.eren.ajanda.cekirdek.Degisim
import dev.eren.ajanda.cekirdek.Gozlemci
import dev.eren.ajanda.cekirdek.KayitDurumu
import dev.eren.ajanda.cekirdek.KayitTuru
import dev.eren.ajanda.cekirdek.Sekme
import dev.eren.ajanda.cekirdek.TakvimOgesi
import dev.eren.ajanda.ekran.CekirdekYuzu
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.Executor

/**
 * Ajanda kaynağı: çekirdek köprüsünden salt okuma ([CekirdekYuzu.takvimGunu], [CekirdekYuzu.liste]). Çekirdeğe
 * yazmaz; gözlem verisi çekirdeğe hiç girmez. Okuma hatası `null` döner (motor o toplamayı atlar).
 *
 * Köprüde tamamlanma anı yok: bitiş anı motorun kendi izinden ([GozlemToplayici]) ya da kaydın `guncellemeMs`'inden
 * gelir. Tekrarın örneği ([ogeden]) **serinin** `guncellemeMs`'ini taşır (örneğin kendi değişim anı köprüde yok):
 * o an örneğin bitiş anı sayılamaz; motor bunu bilir ([GunHesabi.bitenIsler]).
 */
class CekirdekAjandaOkuyucu(
    private val yuz: () -> CekirdekYuzu,
    private val dilim: () -> ZoneId,
) : AjandaOkuyucu {
    override fun gun(tarih: LocalDate): List<AjandaIsi>? = try {
        yuz().takvimGunu(tarih.toString(), true).mapNotNull(::ogeden)
    } catch (e: Exception) {
        null
    }

    override fun tumu(): List<AjandaIsi>? = try {
        val c = yuz()
        val z = dilim()
        (c.liste(Sekme.TARIHLI, true) + c.liste(Sekme.TARIHSIZ, true))
            .map { it.kayit }
            .distinctBy { it.kayitId }
            .filter { !it.silindi }
            .map { kayittan(it, z) }
    } catch (e: Exception) {
        null
    }

    companion object {
        fun tur(t: KayitTuru): IsTuru = when (t) {
            KayitTuru.GOREV -> IsTuru.GOREV
            KayitTuru.RANDEVU -> IsTuru.RANDEVU
            KayitTuru.NOT -> IsTuru.NOT
        }

        fun durum(d: KayitDurumu): IsDurumu = when (d) {
            KayitDurumu.ACIK -> IsDurumu.ACIK
            KayitDurumu.TAMAM -> IsDurumu.TAMAM
            KayitDurumu.IPTAL -> IsDurumu.IPTAL
        }

        /** Takvim öğesi (günler ve saat çekirdekte cihaz dilimine çevrilmiştir). Silinmiş kayıt `null`. */
        fun ogeden(o: TakvimOgesi): AjandaIsi? {
            val k = o.gorunum.kayit
            if (k.silindi) return null
            return AjandaIsi(
                kayitId = k.kayitId,
                ornekTarihi = o.ornekTarihi,
                baslik = k.baslik,
                tur = tur(k.tur),
                durum = durum(o.durum),
                gun = runCatching { LocalDate.parse(o.ilkGun) }.getOrNull(),
                saat = o.saat?.let { runCatching { LocalTime.parse(it) }.getOrNull() },
                taslak = k.taslak,
                guncellemeMs = k.guncellemeMs,
            )
        }

        /** Kaydın kendisi: saatli zaman cihaz dilimine çevrilir; tekrar eden seri [AjandaIsi.tekrarli] işaretlenir. */
        fun kayittan(k: AjandaKaydi, dilim: ZoneId): AjandaIsi {
            var gun: LocalDate? = null
            var saat: LocalTime? = null
            when (val z = k.zaman) {
                is AjandaZamani.An -> runCatching {
                    val yerel = ZonedDateTime.of(LocalDate.parse(z.tarih), LocalTime.parse(z.saat), ZoneId.of(z.saatDilimi))
                        .withZoneSameInstant(dilim)
                    gun = yerel.toLocalDate()
                    saat = yerel.toLocalTime()
                }
                is AjandaZamani.Gun -> gun = runCatching { LocalDate.parse(z.tarih) }.getOrNull()
                is AjandaZamani.Donem -> gun = runCatching { LocalDate.parse(z.baslangic) }.getOrNull()
                is AjandaZamani.Belirsiz, null -> {}
            }
            return AjandaIsi(
                kayitId = k.kayitId,
                ornekTarihi = null,
                baslik = k.baslik,
                tur = tur(k.tur),
                durum = durum(k.durum),
                gun = gun,
                saat = saat,
                taslak = k.taslak,
                guncellemeMs = k.guncellemeMs,
                tekrarli = k.tekrar != null,
            )
        }

        /**
         * Çekirdek gözlemcisi: kayıt değişince ajanda izi [yurutucu]'da yenilenir (çekirdek gözlemciyi kendi kilidi
         * altında çağırır; burada yalnız iş atılır). Bitiş anı böylece kesinleşir. Yalnız kayıt değişimine bakar.
         */
        fun gozlemci(yurutucu: Executor, motor: () -> GozlemMotoru): Gozlemci = object : Gozlemci {
            override fun degisti(degisim: Degisim) {
                if (degisim.kayitlar.isEmpty() && !degisim.tumu) return
                try {
                    yurutucu.execute { runCatching { motor().ajandaDegisti() } }
                } catch (e: Exception) {
                    // Yürütücü kapandıysa sonraki periyodik toplama yakalar.
                }
            }
        }
    }
}
