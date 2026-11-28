package dev.eren.ajanda.gozlem

import java.time.LocalDate
import java.time.LocalTime

/**
 * Ham işaretlerin depo satırına çevrilmesi ve geri okunması, ayarlar ve imleçler (saf; [GozlemDeposu] üstünde).
 *
 * Tablolar:
 * - `gozlem-ayarlar`: kaynak başına açık/kapalı, son açılış ve son silinme anı (veri silinse de ayar kalır).
 * - `<kaynak>-imlec`: `ilk` (kapsamın başı), `son` (son toplamanın anı).
 * - `ekran-uygulamalar`: paket -> ad ve tür.
 * - `ajanda-iz`: işlerin son görülen hali (erteleme ve bitişi fark etmek için).
 * - `sarj-son`: son bilinen şarj hali.
 */
class GozlemKayitlari(val depo: GozlemDeposu) {

    // ---- ayarlar -------------------------------------------------------------------------------------------------

    /** Varsayılan açık: kullanıcı istemedikçe kapanmaz; izin yoksa zaten toplanmaz. */
    fun acikMi(k: Kaynak): Boolean = depo.tablo(AYARLAR)[k.anahtar] != "0"

    fun acikYaz(k: Kaynak, acik: Boolean, simdiMs: Long) {
        val m = LinkedHashMap(depo.tablo(AYARLAR))
        val onceki = m[k.anahtar] != "0"
        m[k.anahtar] = if (acik) "1" else "0"
        if (acik && !onceki) m["${k.anahtar}.acildi"] = simdiMs.toString()
        depo.tabloYaz(AYARLAR, m)
    }

    /**
     * Bu andan eski veri geri doldurulmaz: kaynak kapalıyken ya da silinmeden önceki dönem (UsageStats birkaç günü
     * geriye verir; kullanıcı kapattığı ya da sildiği dönemi geri istemedi). `null`: sınır yok.
     */
    fun geriDoldurmaSiniri(k: Kaynak): Long? {
        val m = depo.tablo(AYARLAR)
        return listOfNotNull(m["${k.anahtar}.acildi"]?.toLongOrNull(), m["${k.anahtar}.silindi"]?.toLongOrNull()).maxOrNull()
    }

    fun silindiYaz(k: Kaynak, simdiMs: Long) {
        val m = LinkedHashMap(depo.tablo(AYARLAR))
        m["${k.anahtar}.silindi"] = simdiMs.toString()
        depo.tabloYaz(AYARLAR, m)
    }

    // ---- imleçler ------------------------------------------------------------------------------------------------

    fun imlec(k: Kaynak): Imlec {
        val m = depo.tablo("${k.anahtar}-imlec")
        return Imlec(m["ilk"]?.toLongOrNull(), m["son"]?.toLongOrNull())
    }

    fun imlecYaz(k: Kaynak, imlec: Imlec) {
        val m = LinkedHashMap<String, String>()
        imlec.ilkMs?.let { m["ilk"] = it.toString() }
        imlec.sonMs?.let { m["son"] = it.toString() }
        depo.tabloYaz("${k.anahtar}-imlec", m)
    }

    /** Kaynağın kapsadığı dönem: [ilkMs] (verinin bilinen başı) ile [sonMs] (son toplama) arası. */
    data class Imlec(val ilkMs: Long?, val sonMs: Long?)

    // ---- ekran ---------------------------------------------------------------------------------------------------

    fun ekranYaz(olaylar: List<EkranOlayi>): Int = depo.ekle(Defter.EKRAN, olaylar.map {
        HamSatir(it.anMs, if (it.paket == null) it.tur.kod else "${it.tur.kod}\t${it.paket}")
    })

    fun ekran(basMs: Long, bitMs: Long): List<EkranOlayi> = depo.oku(Defter.EKRAN, basMs, bitMs).mapNotNull { s ->
        val p = s.govde.split('\t')
        val tur = EkranOlayTuru.koddan(p[0]) ?: return@mapNotNull null
        EkranOlayi(s.anMs, tur, p.getOrNull(1)?.takeIf { it.isNotEmpty() })
    }

    fun uygulamalar(): Map<String, UygulamaBilgisi> = depo.tablo(UYGULAMALAR).mapNotNull { (paket, deger) ->
        val p = deger.split('\t')
        if (p.size < 2) null else paket to UygulamaBilgisi(paket, TsvKacis.coz(p[0]), UygulamaTuru.koddan(p[1]))
    }.toMap()

    fun uygulamaYaz(bilgiler: Collection<UygulamaBilgisi>) {
        if (bilgiler.isEmpty()) return
        val m = LinkedHashMap(depo.tablo(UYGULAMALAR))
        for (b in bilgiler) m[b.paket] = "${TsvKacis.kac(b.ad)}\t${b.tur.kod}"
        depo.tabloYaz(UYGULAMALAR, m)
    }

    // ---- adım ----------------------------------------------------------------------------------------------------

    fun adimYaz(ornekler: List<AdimOrnegi>): Int = depo.ekle(Defter.ADIM, ornekler.map {
        HamSatir(it.anMs, "${it.sayac}\t${it.acilistanBeriMs}\t${it.acilisNo ?: "-"}")
    })

    fun adim(basMs: Long, bitMs: Long): List<AdimOrnegi> = depo.oku(Defter.ADIM, basMs, bitMs).mapNotNull { s ->
        val p = s.govde.split('\t')
        val sayac = p.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
        val beri = p.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
        AdimOrnegi(s.anMs, sayac, beri, p.getOrNull(2)?.toIntOrNull())
    }

    // ---- şarj ----------------------------------------------------------------------------------------------------

    fun sarjYaz(olaylar: List<SarjOlayi>): Int = depo.ekle(Defter.SARJ, olaylar.map {
        HamSatir(it.anMs, "${if (it.takili) 1 else 0}\t${it.yuzde ?: "-"}\t${if (it.kesin) "k" else "t"}")
    })

    fun sarj(basMs: Long, bitMs: Long): List<SarjOlayi> = depo.oku(Defter.SARJ, basMs, bitMs).mapNotNull { s ->
        val p = s.govde.split('\t')
        val takili = when (p.getOrNull(0)) {
            "1" -> true
            "0" -> false
            else -> return@mapNotNull null
        }
        SarjOlayi(s.anMs, takili, p.getOrNull(1)?.toIntOrNull(), p.getOrNull(2) != "t")
    }

    fun sonSarj(): Boolean? = when (depo.tablo(SARJ_SON)["takili"]) {
        "1" -> true
        "0" -> false
        else -> null
    }

    fun sonSarjYaz(takili: Boolean) = depo.tabloYaz(SARJ_SON, mapOf("takili" to if (takili) "1" else "0"))

    // ---- iş olayları ve ajanda izi -------------------------------------------------------------------------------

    fun isYaz(olaylar: List<IsOlayi>): Int = depo.ekle(Defter.IS, olaylar.map {
        HamSatir(
            it.anMs,
            "${it.tur.kod}\t${TsvKacis.kac(it.kimlik)}\t${it.planMs ?: "-"}\t${it.yeniPlanMs ?: "-"}\t${if (it.kesin) "k" else "t"}",
        )
    })

    fun isOlaylari(basMs: Long, bitMs: Long): List<IsOlayi> = depo.oku(Defter.IS, basMs, bitMs).mapNotNull { s ->
        val p = s.govde.split('\t')
        val tur = p.getOrNull(0)?.let(IsOlayTuru::koddan) ?: return@mapNotNull null
        val kimlik = p.getOrNull(1)?.let(TsvKacis::coz) ?: return@mapNotNull null
        IsOlayi(s.anMs, tur, kimlik, p.getOrNull(2)?.toLongOrNull(), p.getOrNull(3)?.toLongOrNull(), p.getOrNull(4) == "k")
    }

    /** İşin son görülen hali (iz). */
    data class IzSatiri(val durum: IsDurumu, val gun: LocalDate?, val saat: LocalTime?, val planMs: Long?, val guncellemeMs: Long)

    fun iz(): Map<String, IzSatiri> = depo.tablo(AJANDA_IZ).mapNotNull { (kimlik, d) ->
        val p = d.split('\t')
        val durum = p.getOrNull(0)?.let { a -> IsDurumu.entries.firstOrNull { it.name == a } } ?: return@mapNotNull null
        val gun = p.getOrNull(1)?.takeIf { it != "-" }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val saat = p.getOrNull(2)?.takeIf { it != "-" }?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
        kimlik to IzSatiri(durum, gun, saat, p.getOrNull(3)?.toLongOrNull(), p.getOrNull(4)?.toLongOrNull() ?: 0)
    }.toMap()

    fun izYaz(iz: Map<String, IzSatiri>) = depo.tabloYaz(AJANDA_IZ, iz.mapValues { (_, s) ->
        "${s.durum.name}\t${s.gun ?: "-"}\t${s.saat?.let(TurkceMetin::saat) ?: "-"}\t${s.planMs ?: "-"}\t${s.guncellemeMs}"
    })

    companion object {
        const val AYARLAR = "gozlem-ayarlar"
        const val UYGULAMALAR = "ekran-uygulamalar"
        const val AJANDA_IZ = "ajanda-iz"
        const val SARJ_SON = "sarj-son"
    }
}
