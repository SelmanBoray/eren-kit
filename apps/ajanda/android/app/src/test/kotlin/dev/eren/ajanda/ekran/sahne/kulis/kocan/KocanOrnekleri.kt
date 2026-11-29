package dev.eren.ajanda.ekran.sahne.kulis.kocan

import dev.eren.ajanda.ekran.sahne.kulis.KulisEsleyici
import dev.eren.ajanda.ekran.sahne.kulis.KulisGunu
import dev.eren.ajanda.ekran.sahne.kulis.KulisHali
import dev.eren.ajanda.ekran.sahne.kulis.KulisSayfalari
import dev.eren.ajanda.ekran.sahne.kulis.KulisYuvaBaglami
import dev.eren.ajanda.ekran.sahne.kulis.MotorKulisKaynagi
import dev.eren.ajanda.gozlem.GunOzeti
import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekSenaryo
import java.time.LocalDate
import java.time.ZonedDateTime

/** Koçan testlerinin örnek verisi: motorun uydurma günleri (saat Perşembe 21:30) ve elle kurulan günlük özetler. */
internal object KocanOrnekleri {
    fun sayfalar(s: OrnekSenaryo = OrnekSenaryo.DOLU, simdi: ZonedDateTime = OrnekGozlem.VARSAYILAN_SIMDI): KulisSayfalari =
        (KulisEsleyici.yukle(MotorKulisKaynagi(OrnekGozlem.motor(s, simdi), toplasin = false)) as KulisHali.Hazir).sayfalar

    /** Bugün sabah 11:20: gün sürüyor. */
    fun sabah(s: OrnekSenaryo = OrnekSenaryo.DOLU): KulisSayfalari = sayfalar(s, OrnekGozlem.VARSAYILAN_SIMDI.withHour(11).withMinute(20))

    fun baglam(
        sayfalar: KulisSayfalari,
        gun: KulisGunu = sayfalar.bugun,
        giris: Boolean = false,
        girisSaati: () -> Long = { Long.MAX_VALUE },
        kaynaklaraGit: () -> Unit = {},
    ) = KulisYuvaBaglami(
        gun = gun,
        sayfalar = sayfalar,
        girisOynasin = giris,
        girisSaati = girisSaati,
        atlama = null,
        anaAtla = {},
        kaynaklaraGit = kaynaklaraGit,
        katmanAc = {},
    )

    /** Yalnız koçanların okuduğu alanları dolu bir günlük özet. */
    fun ozet(
        tarih: LocalDate,
        tamam: Boolean = true,
        ekran: Int? = null,
        elAlma: Int? = null,
        adim: Int? = null,
        biten: Int? = null,
    ) = GunOzeti(
        tarih = tarih, tamamlandi = tamam, kapsam = emptyMap(),
        ekranDk = ekran, elAlma = elAlma, kilitAcma = null, ilkElAlma = null, sonKullanim = null,
        enCokUygulamalar = emptyList(), turSureleri = emptyList(), odakDk = null, enUzunOdakDk = null, odakSayisi = null,
        uyku = null, adim = adim, sarjDk = null,
        planliIs = null, planliBiten = null, kalanIs = null, bitenIs = biten,
        zamanindaBiten = null, gecBiten = null, ortalamaFarkDk = null, erteleme = null,
    )
}
