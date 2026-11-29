package dev.eren.ajanda.ekran.sahne.kulis.afis

import dev.eren.ajanda.ekran.sahne.kulis.KulisEsleyici
import dev.eren.ajanda.ekran.sahne.kulis.KulisHali
import dev.eren.ajanda.ekran.sahne.kulis.KulisSayfalari
import dev.eren.ajanda.ekran.sahne.kulis.KulisUstBaglami
import dev.eren.ajanda.ekran.sahne.kulis.KulisYuvaBaglami
import dev.eren.ajanda.ekran.sahne.kulis.MotorKulisKaynagi
import dev.eren.ajanda.ekran.sahne.kulis.PlanSatiriModeli
import dev.eren.ajanda.gozlem.IsDurumu
import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekSenaryo
import dev.eren.ajanda.gozlem.Rekor
import dev.eren.ajanda.gozlem.RekorTuru
import java.time.LocalDate

/**
 * Afişin örnek verisi: saat Perşembe 12 Mart 2026 21:30 (OrnekGozlem), hafta 9–15 Mart. Ad, motorun adı yerine belgenin
 * örneği ("Ertelenenlerin Dönüşü"; motorun ad hatası başka bir işte düzeltiliyor); salı günü bir adım rekoru.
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

    fun salininRekoru() = Rekor(RekorTuru.EN_COK_ADIM, 14_210, sali, "14.210 adım", 40, yeni = true)

    /** Dolu hafta: belgenin örnek adı ve alt satırı, salı adım rekoru. */
    fun sayfalar(
        ad: String = "Ertelenenlerin Dönüşü",
        altSatir: String = "Bekleyenler sonunda sahneye çıktı.",
        ustte: Boolean = false,
        rekorlu: Boolean = true,
        temel: KulisSayfalari = dolu,
    ): KulisSayfalari {
        val a = temel.afis!!.copy(ad = ad, altSatir = altSatir, ustte = ustte)
        val rekorlar = temel.rekorlar.filter { it.tarih.isBefore(a.baslangic) } + if (rekorlu) listOf(salininRekoru()) else emptyList()
        return temel.copy(afis = a, rekorlar = rekorlar)
    }

    /**
     * Az verili hafta: haftanın yalnız pazartesisinde veri var (tek uygulama, tek biten iş), seri ve rekor yok:
     * "İlk Perde" (§5.10 ilk hafta, §10.8).
     */
    fun azVeri(): KulisSayfalari {
        val t = sayfalar(ad = "İlk Perde", altSatir = "Kulis seni tanımaya başladı.", rekorlu = false, temel = ogreniyor)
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
