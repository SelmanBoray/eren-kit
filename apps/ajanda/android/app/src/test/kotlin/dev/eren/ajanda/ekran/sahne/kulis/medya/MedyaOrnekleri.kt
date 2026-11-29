package dev.eren.ajanda.ekran.sahne.kulis.medya

import dev.eren.ajanda.ekran.sahne.kulis.KaynakHali
import dev.eren.ajanda.ekran.sahne.kulis.KulisKaynaklari
import dev.eren.ajanda.ekran.sahne.kulis.RepertuvarSatiri
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.KaynakKapisi
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.KaynakOrnekleri
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.SahteKaynakKapisi
import dev.eren.ajanda.gozlem.IzinDurumu
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.KaynakDurumu
import dev.eren.ajanda.gozlem.MedyaDurumu
import dev.eren.ajanda.gozlem.MedyaUygulamaTeshisi

/** Çalan medya testlerinin uydurma örnekleri (uygulama ve içerik adları uydurmadır). */
internal object MedyaOrnekleri {
    private val o = KaynakOrnekleri

    /** Bugün [saat]:[dakika]'nın anı. */
    fun bugun(saat: Int, dakika: Int): Long = o.SIMDI.withHour(saat).withMinute(dakika).toInstant().toEpochMilli()

    val TESHIS = listOf(
        MedyaUygulamaTeshisi("Müzik", oturum = 5, baslikli = 5, sanatcili = 5, sureli = 5),
        MedyaUygulamaTeshisi("Kısa Video", oturum = 2, baslikli = 2, sanatcili = 0, sureli = 2),
        MedyaUygulamaTeshisi("Tarayıcı", oturum = 1, baslikli = 0, sanatcili = 0, sureli = 0),
    )

    /** Telefon kaynakları açık; çalan medya [hal] hâlinde ve motorun [medya] durumuyla. */
    fun kaynaklar(
        hal: KaynakHali,
        medya: MedyaDurumu? = null,
        ilkGunOnce: Long? = null,
        sonToplamaMs: Long? = null,
        taban: KulisKaynaklari = o.hepsiAcik(),
    ): KulisKaynaklari = taban.copy(
        medya = hal,
        ham = taban.ham + KaynakDurumu(
            kaynak = Kaynak.MEDYA,
            acik = hal != KaynakHali.KAPALI,
            izin = when (hal) {
                KaynakHali.IZIN_YOK -> IzinDurumu.YOK
                KaynakHali.CIHAZDA_YOK -> IzinDurumu.CIHAZDA_YOK
                else -> IzinDurumu.VAR
            },
            ilkVeriMs = ilkGunOnce?.let { o.once(it) },
            sonToplamaMs = sonToplamaMs,
            medya = medya,
        ),
    )

    /** İzin hiç verilmemiş (yeni kurulum). */
    fun izinYok() = kaynaklar(KaynakHali.IZIN_YOK)

    /** Verisi varken bildirim erişimi kapatılmış (son yoklama dün 22:15). */
    fun izinKapatilmis() = kaynaklar(KaynakHali.IZIN_YOK, ilkGunOnce = 9, sonToplamaMs = bugun(22, 15) - 86_400_000L)

    /** Toplanıyor, dinleyici bağlı, son günde üç uygulamadan oturum var. */
    fun acik(adlar: Boolean = true) = kaynaklar(
        KaynakHali.ACIK,
        MedyaDurumu(bagli = true, sonGorulmeMs = o.SIMDI.toInstant().toEpochMilli(), adlarSaklaniyor = adlar, uygulamalar = TESHIS),
        ilkGunOnce = 9,
    )

    /** İzin var ama dinleyici bugün 18:40'tan beri bağlı değil. */
    fun kopuk() = kaynaklar(
        KaynakHali.ACIK,
        MedyaDurumu(bagli = false, sonGorulmeMs = bugun(18, 40), adlarSaklaniyor = true, uygulamalar = TESHIS.take(1)),
        ilkGunOnce = 9,
    )

    /** İzin yeni verildi: dinleyici bağlı, henüz bir şey çalmadı. */
    fun yeniAcik() = kaynaklar(KaynakHali.ACIK, MedyaDurumu(bagli = true, sonGorulmeMs = o.SIMDI.toInstant().toEpochMilli(), adlarSaklaniyor = true))

    /** Kullanıcı kaynağı kapatmış. */
    fun kapali() = kaynaklar(KaynakHali.KAPALI, ilkGunOnce = 9)

    /** Bir günün repertuvarı: uzun başlık, yinelenen parça, adsız satır; yedi satır (beşi görünür). */
    val REPERTUVAR = listOf(
        RepertuvarSatiri("Şehir Sesleri, 12. Bölüm", "Kayıt Odası", "Müzik", dk = 50, kez = 1, ilkDk = 17 * 60),
        RepertuvarSatiri("Eski Radyoları Onarmak, 4. Bölüm", "Lehim ve Lamba", "Kısa Video", dk = 45, kez = 1, ilkDk = 19 * 60 + 40),
        RepertuvarSatiri("Fırında Ekşi Maya Ekmek: Baştan Sona Bütün Adımlar ve Sık Yapılan Hatalar", "Mutfak Defteri", "Kısa Video", dk = 42, kez = 1, ilkDk = 12 * 60 + 20),
        RepertuvarSatiri(null, null, "Tarayıcı", dk = 25, kez = 1, ilkDk = 16 * 60 + 10),
        RepertuvarSatiri("Gece Treni", "Kıyı Orkestrası", "Müzik", dk = 12, kez = 3, ilkDk = 8 * 60 + 12),
        RepertuvarSatiri("Uzak Liman", "Deniz Feneri Üçlüsü", "Müzik", dk = 5, kez = 1, ilkDk = 8 * 60 + 16),
        RepertuvarSatiri("Yağmur Sonrası", null, "Müzik", dk = 4, kez = 1, ilkDk = 18 * 60 + 34),
    )
}

/** Sahte kapının çalan medyayı da sayan hâli. */
internal class MedyaKapisi(
    val ic: SahteKaynakKapisi = SahteKaynakKapisi(),
    private val kisitli: Boolean = false,
    private val bilgiAcilir: Boolean = true,
) : KaynakKapisi by ic {
    val adSaklama = mutableListOf<Boolean>()
    var bilgiAcma = 0

    override suspend fun medyaAdlariniSakla(sakla: Boolean) {
        adSaklama += sakla
    }

    override fun kisitliAyarOlabilir() = kisitli

    override fun uygulamaBilgisiniAc(): Boolean {
        bilgiAcma++
        return bilgiAcilir
    }
}
