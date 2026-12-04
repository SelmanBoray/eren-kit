package dev.eren.ajanda.ezber

import dev.eren.ajanda.gozlem.Defter
import dev.eren.ajanda.gozlem.GozlemCozucu
import dev.eren.ajanda.gozlem.GozlemDeposu
import dev.eren.ajanda.gozlem.GozlemMotoru
import dev.eren.ajanda.gozlem.Guven
import dev.eren.ajanda.gozlem.GunHesabi
import dev.eren.ajanda.gozlem.HamSatir
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.PcAramasi
import dev.eren.ajanda.gozlem.PcKanalKaydi
import dev.eren.ajanda.gozlem.PcSaati
import dev.eren.ajanda.gozlem.PcZiyareti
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
        val bugun = motor.bugun()
        val konusma = KonusmaGirdisi.ekle(sonuclar.map(::gun), motor.bildirimGunleri(EzberHesabi.GIRDI_GUN), motor.bildirimKonusmaAdlari())
        // Bilgisayarın siteleri ve aramaları: yalnız PC kaynağı hesaba girerken (anahtar kapalıyken hiçbir gün bilinmez).
        val pcKapsam = sonuclar.associate { it.ozet.tarih to (it.ozet.kapsam[Kaynak.PC] ?: 0.0) }
        val gunler = if (!motor.pcCalisiyor()) {
            konusma
        } else {
            val (siteler, aramalar) = pcKayitlari(motor.depo, bugun.minusDays(EzberHesabi.GIRDI_GUN), dilim)
            val acik = PcKanalKaydi.oku(motor.depo).pcSiteler == true
            PcIlgiGirdisi.ekle(konusma, siteler, aramalar, pcKapsam, acik, bugun, EzberHesabi.hassasBasi(bugun))
        }
        return EzberGirdisi(bugun, gunler, kaynakBasi(motor, dilim))
    }

    /**
     * Kaynak başına elde tutulan en eski verinin günü ([dilim]'de); verisi olmayan kaynak yok. [Kaynak.PC]: telefondaki
     * en eski bilgisayar kaydının günü (bilgisayar verisi silinince yok olur ve PC'ye dayanan madde gösterilmez).
     */
    fun kaynakBasi(motor: GozlemMotoru, dilim: ZoneId = ZonedDateTime.now().zone): Map<Kaynak, LocalDate> {
        val m = motor.kaynaklar().mapNotNull { d -> d.ilkVeriMs?.let { d.kaynak to Instant.ofEpochMilli(it).atZone(dilim).toLocalDate() } }.toMap()
        val pc = motor.depo.ilkAn(Defter.PC) ?: return m
        val saat = PcSaati.hamdan(PcKanalKaydi.oku(motor.depo).saatFarkiMs)
        return m + (Kaynak.PC to Instant.ofEpochMilli(saat.telefona(pc)).atZone(dilim).toLocalDate())
    }

    /**
     * PC defterinin site ve arama kayıtları, telefon saatinin gününde, [bas]'tan bu yana. Yalnız bu iki kayıt tipi
     * çözülür (dilimler, haller okunmaz); sorgu bu fonksiyondan yalnız [PcIlgiGirdisi]'ne gider ve orada sözcüğe döner.
     */
    internal fun pcKayitlari(depo: GozlemDeposu, bas: LocalDate, dilim: ZoneId): Pair<List<PcSiteKaydi>, List<PcAramaKaydi>> {
        val saat = PcSaati.hamdan(PcKanalKaydi.oku(depo).saatFarkiMs)
        val basMs = saat.pcye(bas.atStartOfDay(dilim).toInstant().toEpochMilli())
        fun gun(pcMs: Long) = Instant.ofEpochMilli(saat.telefona(pcMs)).atZone(dilim).toLocalDate()
        val siteler = depo.oku(Defter.PC, basMs, Long.MAX_VALUE / 4).mapNotNull { s ->
            if (ZIYARET !in s.govde) return@mapNotNull null
            (GozlemCozucu.anahtardan(s.govde) as? PcZiyareti)?.let { PcSiteKaydi(gun(it.anMs), it.alan, it.adet) }
        }
        val aramalar = depo.oku(Defter.PC_AD, basMs, Long.MAX_VALUE / 4).mapNotNull { s ->
            if (ARAMA !in s.govde) return@mapNotNull null
            (GozlemCozucu.anahtardan(s.govde) as? PcAramasi)?.let { PcAramaKaydi(gun(it.anMs), it.sorgu) }
        }
        return siteler to aramalar
    }

    private const val ZIYARET = "pc_ziyaret"
    private const val ARAMA = "pc_arama"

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
            // Ezber'de PC kapsamı "siteler ve aramalar okunuyordu" demektir; bilgisayar kullanımının kapsamı değil
            // ([PcIlgiGirdisi] ekler). Yalnız kullanımı gözlenen gün PC birikimini ilerletmez.
            kapsam = o.kapsam - Kaynak.PC,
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
     * o konuşmanın bildirim satırları, günlük sayıları ve adı; `ilgi.site`'de o alan adının ziyaret kayıtları;
     * `ilgi.arama`'da o sözcüğü taşıyan bütün aramalar (telefondaki kopya; bilgisayardaki tampon kendi süresiyle düşer).
     */
    class HamVeri(private val motor: () -> GozlemMotoru) : EzberHamVerisi {
        override fun nesneVerisi(tur: MaddeTuru, nesne: String?, sil: Boolean): Int {
            if (tur == MaddeTuru.KONUSMA && !nesne.isNullOrBlank()) return motor().bildirimKonusmasiniSil(nesne, yalnizSay = !sil)
            if ((tur == MaddeTuru.ILGI_SITE || tur == MaddeTuru.ILGI_ARAMA) && !nesne.isNullOrBlank()) return pcNesnesi(motor().depo, tur, nesne, sil)
            if (tur != MaddeTuru.ILGI_MEDYA || nesne.isNullOrBlank()) return 0
            val hedef = EzberSesi.normal(nesne)
            return motor().medyaAdlariniSil(yalnizSay = !sil) { a -> a.sanatci?.let(EzberSesi::normal) == hedef }
        }

        /** Medyada adın bütün ad satırları silinir: aynı kanıt kalmaz, unutma özeti gerekmez. */
        override fun kanitiSiler(tur: MaddeTuru): Boolean =
            tur == MaddeTuru.ILGI_MEDYA || tur == MaddeTuru.KONUSMA || tur == MaddeTuru.ILGI_SITE || tur == MaddeTuru.ILGI_ARAMA
    }

    /** Alan adının ziyaret satırlarını ya da sözcüğü taşıyan arama satırlarını sayar ya da ([sil]) siler. */
    internal fun pcNesnesi(depo: GozlemDeposu, tur: MaddeTuru, nesne: String, sil: Boolean): Int {
        val (defter, eslesir) = if (tur == MaddeTuru.ILGI_SITE) {
            Defter.PC to { s: HamSatir -> ZIYARET in s.govde && (GozlemCozucu.anahtardan(s.govde) as? PcZiyareti)?.let { AramaSozcukleri.alan(it.alan) == nesne } == true }
        } else {
            Defter.PC_AD to { s: HamSatir -> ARAMA in s.govde && (GozlemCozucu.anahtardan(s.govde) as? PcAramasi)?.let { nesne in AramaSozcukleri.sozcukler(it.sorgu) } == true }
        }
        if (sil) return depo.ayikla(defter, eslesir)
        val ilk = depo.ilkAn(defter) ?: return 0
        return depo.oku(defter, ilk, Long.MAX_VALUE).count(eslesir)
    }
}
