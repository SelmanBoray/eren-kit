package dev.eren.ajanda.ekran.sahne.kulis.kaynak

import dev.eren.ajanda.ekran.sahne.kulis.KaynakHali
import dev.eren.ajanda.ekran.sahne.kulis.KulisKaynaklari
import dev.eren.ajanda.gozlem.IzinDurumu
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.KaynakDurumu
import java.time.ZoneId
import java.time.ZonedDateTime

/** Kaynak testlerinin örnekleri: saat Perşembe 12 Mart 2026 21:30 (İstanbul); kaynaklar elle kurulur. */
internal object KaynakOrnekleri {
    val DILIM: ZoneId = ZoneId.of("Europe/Istanbul")
    val SIMDI: ZonedDateTime = ZonedDateTime.of(2026, 3, 12, 21, 30, 0, 0, DILIM)
    val BUGUN = SIMDI.toLocalDate()

    /** [gunOnce] gün önceki öğlenin anı (ilk veri). */
    fun once(gunOnce: Long): Long = SIMDI.minusDays(gunOnce).withHour(12).toInstant().toEpochMilli()

    fun durum(k: Kaynak, hal: KaynakHali, ilkGunOnce: Long? = null) = KaynakDurumu(
        kaynak = k,
        acik = hal != KaynakHali.KAPALI,
        izin = when (hal) {
            KaynakHali.IZIN_YOK -> IzinDurumu.YOK
            KaynakHali.CIHAZDA_YOK -> IzinDurumu.CIHAZDA_YOK
            else -> IzinDurumu.VAR
        },
        ilkVeriMs = ilkGunOnce?.let { once(it) },
        sonToplamaMs = null,
    )

    fun kaynaklar(
        kullanim: KaynakHali,
        adim: KaynakHali,
        sarj: KaynakHali,
        ilk: Map<Kaynak, Long> = emptyMap(),
    ) = KulisKaynaklari(
        kullanim = kullanim,
        adim = adim,
        sarj = sarj,
        ham = listOf(
            durum(Kaynak.EKRAN, kullanim, ilk[Kaynak.EKRAN]),
            durum(Kaynak.ADIM, adim, ilk[Kaynak.ADIM]),
            durum(Kaynak.SARJ, sarj, ilk[Kaynak.SARJ]),
            durum(Kaynak.AJANDA, KaynakHali.ACIK, ilk[Kaynak.AJANDA]),
        ),
    )

    /** Hepsi açık, aylardır toplanıyor. */
    fun hepsiAcik() = kaynaklar(
        KaynakHali.ACIK, KaynakHali.ACIK, KaynakHali.ACIK,
        ilk = mapOf(Kaynak.EKRAN to 40L, Kaynak.ADIM to 40L, Kaynak.SARJ to 38L, Kaynak.AJANDA to 120L),
    )

    /** Yeni kurulum: hiçbir izin yok, şarj açık ama henüz bir şey yok. */
    fun hicbiri() = kaynaklar(KaynakHali.IZIN_YOK, KaynakHali.IZIN_YOK, KaynakHali.ACIK, ilk = mapOf(Kaynak.AJANDA to 0L))

    /** Kullanım açık, adım izni yok, şarj kapatılmış. */
    fun karisik() = kaynaklar(
        KaynakHali.ACIK, KaynakHali.IZIN_YOK, KaynakHali.KAPALI,
        ilk = mapOf(Kaynak.EKRAN to 20L, Kaynak.SARJ to 20L, Kaynak.AJANDA to 60L),
    )

    /** Bu telefonda adım sayacı yok. */
    fun adimsiz() = kaynaklar(
        KaynakHali.ACIK, KaynakHali.CIHAZDA_YOK, KaynakHali.ACIK,
        ilk = mapOf(Kaynak.EKRAN to 9L, Kaynak.SARJ to 9L, Kaynak.AJANDA to 9L),
    )

    /** Öğrenme dönemi: izinler iki-üç gün önce verildi. */
    fun ogreniyor() = kaynaklar(
        KaynakHali.ACIK, KaynakHali.ACIK, KaynakHali.ACIK,
        ilk = mapOf(Kaynak.EKRAN to 3L, Kaynak.ADIM to 1L, Kaynak.SARJ to 0L, Kaynak.AJANDA to 3L),
    )
}

/** Sahte kapı: her çağrıyı sayar, okumayı ve izin sonucunu testin söylediği gibi döner. */
internal class SahteKaynakKapisi(
    var okunacak: KulisKaynaklari? = null,
    var reddedildi: Boolean = false,
    var izinSonucu: Boolean = true,
    var ayarAcilir: Boolean = true,
    var silmeHatasi: Boolean = false,
) : KaynakKapisi {
    var okuma = 0
    val izinIstekleri = mutableListOf<Kaynak>()
    val ayarlar = mutableListOf<Kaynak>()
    val anahtarlar = mutableListOf<Pair<Kaynak, Boolean>>()
    var silme = 0
    var yenileme = 0

    override suspend fun oku(): KulisKaynaklari? {
        okuma++
        return okunacak
    }

    override fun izinReddedildi(kaynak: Kaynak) = reddedildi

    override suspend fun izinIste(kaynak: Kaynak): Boolean {
        izinIstekleri += kaynak
        return izinSonucu
    }

    override fun ayarlariAc(kaynak: Kaynak): Boolean {
        ayarlar += kaynak
        return ayarAcilir
    }

    override suspend fun acKapat(kaynak: Kaynak, acik: Boolean) {
        anahtarlar += kaynak to acik
        okunacak = okunacak?.let { KaynakHesap.degistir(it, kaynak, if (acik) KaynakHali.ACIK else KaynakHali.KAPALI) }
    }

    override suspend fun gecmisiSil() {
        silme++
        if (silmeHatasi) error("disk dolu")
    }

    override fun kulisiYenile() {
        yenileme++
    }
}
