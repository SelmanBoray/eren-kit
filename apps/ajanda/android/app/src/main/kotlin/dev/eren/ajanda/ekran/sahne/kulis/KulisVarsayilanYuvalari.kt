package dev.eren.ajanda.ekran.sahne.kulis

/**
 * Uygulamanın gerçekte kullandığı yuvalar: bölümleri iskelete takan tek yer. [KulisEkrani] ve [KulisSahnesi] bunu
 * varsayılan alır; testler kendi [KulisYuvalari]'nı verebilir.
 *
 * Yeni bölüm eklemek tek satırdır: o bölümün `null`'ını giriş noktasıyla değiştir (import gerekmesin diye tam adla),
 * ör. `kadro = { dev.eren.ajanda.ekran.sahne.kulis.kadro.KadroBolumu(it) },`. Her bölüm kendi satırında ve
 * aralarında yorum satırı var: paralel dallar birbirine değmeden birleşir.
 */
fun varsayilanKulisYuvalari(): KulisYuvalari = VARSAYILAN

private val VARSAYILAN = KulisYuvalari(
    // §5.4 Gün halkası
    halka = { GunHalkasiYuvasi(it) },
    // §5.5 Koçanlar
    kocanlar = { dev.eren.ajanda.ekran.sahne.kulis.kocan.KocanlarBolumu(it) },
    // §5.6 Plan ve gerçek
    planVeGercek = { dev.eren.ajanda.ekran.sahne.kulis.plan.PlanVeGercekBolumu(it) },
    // §5.7 Kadro
    kadro = { dev.eren.ajanda.ekran.sahne.kulis.kadro.KadroBolumu(it) },
    // Repertuvar (KULIS-KAYNAKLAR.md §7.4; Kadro'dan sonra)
    repertuvar = { dev.eren.ajanda.ekran.sahne.kulis.repertuvar.RepertuvarBolumu(it) },
    // §5.8 Suflörün notları
    suflorunNotlari = { dev.eren.ajanda.ekran.sahne.kulis.notlar.SuflorunNotlariBolumu(it) },
    // §5.9 Rekorlar ve seriler
    rekorlar = { dev.eren.ajanda.ekran.sahne.kulis.rekor.RekorlarBolumu(it) },
    // §5.10 Haftanın afişi (kart)
    afisKarti = { dev.eren.ajanda.ekran.sahne.kulis.afis.AfisKarti(it) },
    // §5.11 Kulisin kaynakları
    kaynaklar = { dev.eren.ajanda.ekran.sahne.kulis.kaynak.KaynaklarBolumu(it) },
    // Tam ekran katmanlar: afiş (§5.10; kart `katmanAc("afis")` der). Gün dökümü kendi penceresinde açılır.
    ustKatman = { dev.eren.ajanda.ekran.sahne.kulis.afis.AfisKatmani(it) },
)
