package dev.eren.ajanda.ekran.sahne.kulis.afis

import dev.eren.ajanda.ekran.sahne.kulis.KulisEsleyici
import dev.eren.ajanda.ekran.sahne.kulis.KulisHali
import dev.eren.ajanda.ekran.sahne.kulis.KulisSayfalari
import dev.eren.ajanda.ekran.sahne.kulis.KulisUstBaglami
import dev.eren.ajanda.ekran.sahne.kulis.KulisYuvaBaglami
import dev.eren.ajanda.ekran.sahne.kulis.MotorKulisKaynagi
import dev.eren.ajanda.ekran.sahne.kulis.PlanSatiriModeli
import dev.eren.ajanda.gozlem.Hafta
import dev.eren.ajanda.gozlem.HaftaAdi
import dev.eren.ajanda.gozlem.IsDurumu
import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekSenaryo
import dev.eren.ajanda.gozlem.Rekor
import dev.eren.ajanda.gozlem.RekorTuru
import java.time.LocalDate

/**
 * Afişin örnek verisi: saat Perşembe 12 Mart 2026 21:30 (OrnekGozlem), hafta 9–15 Mart; salı günü bir adım rekoru.
 * Haftanın adı ve alt satırı elle yazılmaz: motorun ad kuralından ([Hafta.ad], §10.8) alınır ve afişe eşleyicinin
 * yoluyla ([KulisEsleyici.afis]) girer. Örnek haftanın kendi adı "Mart'ın 2. Haftası"dır ([motordan]); görüntülerin
 * çoğu belgenin örneğini ("Ertelenenlerin Dönüşü": önceki haftalardan üç ertelenmiş iş bu hafta bitti) gösterir.
 */
object AfisOrnekleri {
    val bugun: LocalDate = OrnekGozlem.VARSAYILAN_SIMDI.toLocalDate()
    val sali: LocalDate = bugun.minusDays(2)

    private fun yukle(s: OrnekSenaryo): KulisSayfalari =
        (KulisEsleyici.yukle(MotorKulisKaynagi(OrnekGozlem.motor(s), toplasin = false)) as KulisHali.Hazir).sayfalar

    private val dolu: KulisSayfalari by lazy { yukle(OrnekSenaryo.DOLU) }
    private val ogreniyor: KulisSayfalari by lazy { yukle(OrnekSenaryo.OGRENIYOR) }

    /** Motorun verdiği gibi (ad dahil). */
    fun motordan(): KulisSayfalari = dolu

    /** Motorun §10.8 adları: "Ertelenenlerin Dönüşü" (üç ertelenmiş iş bitti) ve "İlk Perde" (önceki hafta yok). */
    val ERTELENENLER: HaftaAdi by lazy { Hafta.ad(dolu.hafta.sayilar, emptyList(), dolu.hafta.baslangic, ertelenenDonen = 3) }
    val ILK_PERDE: HaftaAdi by lazy { Hafta.ad(Hafta.sayilar(emptyList()), emptyList(), ogreniyor.hafta.baslangic) }

    fun salininRekoru() = Rekor(RekorTuru.EN_COK_ADIM, 14_210, sali, "14.210 adım", 40, yeni = true)

    /** Dolu hafta: motorun [ad]'ı (ve onunla gelen alt satır), salı adım rekoru. */
    fun sayfalar(
        ad: HaftaAdi = ERTELENENLER,
        ustte: Boolean = false,
        rekorlu: Boolean = true,
        temel: KulisSayfalari = dolu,
    ): KulisSayfalari {
        val a = KulisEsleyici.afis(temel.hafta.copy(ad = ad), temel.simdi)!!.copy(ustte = ustte)
        val rekorlar = temel.rekorlar.filter { it.tarih.isBefore(a.baslangic) } + if (rekorlu) listOf(salininRekoru()) else emptyList()
        return temel.copy(afis = a, rekorlar = rekorlar)
    }

    /**
     * Az verili hafta: haftanın yalnız pazartesisinde veri var (tek uygulama, tek biten iş), seri ve rekor yok:
     * "İlk Perde" (§5.10 ilk hafta, §10.8).
     */
    fun azVeri(): KulisSayfalari {
        val t = sayfalar(ad = ILK_PERDE, rekorlu = false, temel = ogreniyor)
        val pzt = t.afis!!.baslangic
        val gunler = t.hafta.gunler.map { g ->
            if (g.tarih == pzt) g.copy(enCokUygulamalar = g.enCokUygulamalar.filter { it.tur.sayilir }.take(1)) else g.copy(enCokUygulamalar = emptyList())
        }
        val hafta = t.hafta.copy(
            gunler = gunler,
            sayilar = t.hafta.sayilar.copy(veriliGun = 1, bitenIs = 1),
            enHareketliGun = null,
            enVerimliGun = null,
        )
        val bir = PlanSatiriModeli("az-1", "Kargo teslimi", 600, 640, true, 40, IsDurumu.TAMAM, 0)
        return t.copy(
            hafta = hafta,
            seriler = emptyList(),
            gunler = t.gunler.map { g -> g.copy(plan = if (g.tarih == pzt) listOf(bir) else emptyList()) },
        )
    }

    /** Afişsiz (hiç veri yok). */
    fun afissiz(): KulisSayfalari = dolu.copy(afis = null)

    fun baglam(s: KulisSayfalari = sayfalar(), katmanAc: (String) -> Unit = {}): KulisYuvaBaglami = KulisYuvaBaglami(
        gun = s.bugun,
        sayfalar = s,
        girisOynasin = false,
        girisSaati = { Long.MAX_VALUE / 4 },
        atlama = null,
        anaAtla = {},
        kaynaklaraGit = {},
        katmanAc = katmanAc,
    )

    fun ust(s: KulisSayfalari = sayfalar(), acik: String? = AFIS_KATMANI, kapat: () -> Unit = {}): KulisUstBaglami =
        KulisUstBaglami(s.bugun, s, acik, kapat)
}
