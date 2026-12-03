package dev.eren.ajanda.ezber

import dev.eren.ajanda.gozlem.GozlemMotoru
import dev.eren.ajanda.gozlem.Guven
import dev.eren.ajanda.gozlem.GunHesabi
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.UygulamaTuru
import dev.eren.ajanda.gozlem.duvarDakikasi
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Gözlem motorundan Ezber'in girdisi (saf çeviri; EZBER.md §3.6). Kulis'in gün hesabını yeniden yapmaz: motorun
 * önbellekli gün sonuçlarını ([GozlemMotoru.gunSonuclari]) okur ve yalnız Ezber'in baktığını alır.
 */
object EzberGozlem {
    /** Gözlem motorunun son [EzberHesabi.GIRDI_GUN] günü. */
    fun girdi(motor: GozlemMotoru): EzberGirdisi {
        val sonuclar = motor.gunSonuclari(EzberHesabi.GIRDI_GUN)
        val dilim = sonuclar.lastOrNull()?.halka?.dilim ?: ZonedDateTime.now().zone
        val gunler = KonusmaGirdisi.ekle(sonuclar.map(::gun), motor.bildirimGunleri(EzberHesabi.GIRDI_GUN), motor.bildirimKonusmaAdlari())
        return EzberGirdisi(motor.bugun(), gunler, kaynakBasi(motor, dilim))
    }

    /** Kaynak başına elde tutulan en eski verinin günü ([dilim]'de); verisi olmayan kaynak yok. */
    fun kaynakBasi(motor: GozlemMotoru, dilim: ZoneId = ZonedDateTime.now().zone): Map<Kaynak, LocalDate> {
        return motor.kaynaklar().mapNotNull { d -> d.ilkVeriMs?.let { d.kaynak to Instant.ofEpochMilli(it).atZone(dilim).toLocalDate() } }.toMap()
    }

    /** Bir günün Ezber'e düşen kısmı. Bilinmeyen değer yazılmaz; gözlenmeyen kaynağın ölçümü yoktur. */
    fun gun(s: GunHesabi.Sonuc): EzberGunu {
        val o = s.ozet
        val h = s.halka
        fun yerel(ms: Long) = Instant.ofEpochMilli(ms).atZone(h.dilim)
        fun tam(k: Kaynak) = (o.kapsam[k] ?: 0.0) >= EzberHesabi.GOZLENEN_ORAN
        val uyku = o.uyku?.takeIf { it.guven != Guven.DUSUK && !it.suruyor }?.let {
            EzberUyku(duvarDakikasi(yerel(it.basMs), o.tarih), duvarDakikasi(yerel(it.bitMs), o.tarih))
        }
        val isler = h.bitenIsler.mapNotNull { b ->
            val an = b.anMs ?: return@mapNotNull null
            if (!b.kesin || !b.gozlendi) null else EzberIsi(b.baslik, duvarDakikasi(yerel(an), o.tarih))
        }
        val medya = h.medya.filter { !it.sanatci.isNullOrBlank() }.groupBy { it.sanatci!!.trim() }.map { (ad, l) ->
            val tur = l.groupBy { it.tur }.maxByOrNull { e -> e.value.sumOf { it.sureMs } }?.key ?: UygulamaTuru.DIGER
            EzberMedya(ad, (l.sumOf { it.sureMs } / 60_000).toInt(), tur)
        }
        // Adı bilinmeyen oturumların süresi (ad saklama kapalıyken, yalnız başlıklı içerikte ve "Unut"la adı silinen
        // kanalda): "en çok" bunu aşmadan söylenmez. Medya o gün hiç gözlenmediyse bilinmiyor.
        val adsiz = if ((o.kapsam[Kaynak.MEDYA] ?: 0.0) > 0.0) (h.medya.filter { it.sanatci.isNullOrBlank() }.sumOf { it.sureMs } / 60_000).toInt() else null
        val olcum = HashMap<String, Double>()
        if (tam(Kaynak.EKRAN)) {
            o.ekranDk?.let { olcum["ekran"] = it.toDouble() }
            o.elAlma?.let { olcum["el_alma"] = it.toDouble() }
            if (o.ekranDk != null) for (t in UygulamaTuru.entries.filter { it.sayilir }) olcum["tur.${t.kod}"] = (o.turDk(t) ?: 0).toDouble()
            uyku?.let { olcum["uyku"] = (it.uyanmaDk - it.yatmaDk).toDouble() }
        }
        if (tam(Kaynak.ADIM)) o.adimGuvenilir?.let { olcum["adim"] = it.toDouble() }
        if (tam(Kaynak.MEDYA)) o.medyaDk?.let { olcum["medya"] = it.toDouble() }
        return EzberGunu(
            tarih = o.tarih,
            tamamlandi = o.tamamlandi,
            kapsam = o.kapsam,
            ilkDokunusDk = o.ilkElAlmaDk,
            uyku = uyku,
            bitenIsler = isler,
            medya = medya,
            olcumler = olcum,
            medyaAdsizDk = adsiz,
        )
    }

    /**
     * "Unut"un gözlemdeki ham verisi: `ilgi.medya`'da o kanalın ya da sanatçının oturumlarının ad satırları; `konusma`'da
     * o konuşmanın bildirim satırları, günlük sayıları ve adı.
     */
    class HamVeri(private val motor: () -> GozlemMotoru) : EzberHamVerisi {
        override fun nesneVerisi(tur: MaddeTuru, nesne: String?, sil: Boolean): Int {
            if (tur == MaddeTuru.KONUSMA && !nesne.isNullOrBlank()) return motor().bildirimKonusmasiniSil(nesne, yalnizSay = !sil)
            if (tur != MaddeTuru.ILGI_MEDYA || nesne.isNullOrBlank()) return 0
            val hedef = EzberSesi.normal(nesne)
            return motor().medyaAdlariniSil(yalnizSay = !sil) { a -> a.sanatci?.let(EzberSesi::normal) == hedef }
        }

        /** Medyada adın bütün ad satırları silinir: aynı kanıt kalmaz, unutma özeti gerekmez. */
        override fun kanitiSiler(tur: MaddeTuru): Boolean = tur == MaddeTuru.ILGI_MEDYA || tur == MaddeTuru.KONUSMA
    }
}
