package dev.eren.ajanda.ekran.sahne.kulis

/**
 * Uygulamanın gerçekte kullandığı yuvalar: bölümleri iskelete takan tek yer. [KulisEkrani] ve [KulisSahnesi] bunu
 * varsayılan alır; testler kendi [KulisYuvalari]'nı verebilir.
 *
 * Yeni bölüm eklemek tek satırdır: o bölümün `null`'ını giriş noktasıyla değiştir (import gerekmesin diye tam adla),
 * ör. `kocanlar = { dev.eren.ajanda.ekran.sahne.kulis.kocan.KocanlarBolumu(it) },`. Her bölüm kendi satırında ve
 * aralarında yorum satırı var: paralel dallar birbirine değmeden birleşir.
 */
fun varsayilanKulisYuvalari(): KulisYuvalari = VARSAYILAN

private val VARSAYILAN = KulisYuvalari(
    // §5.4 Gün halkası
    halka = { GunHalkasiYuvasi(it) },
    // §5.5 Koçanlar: kulis.kocan.KocanlarBolumu
    kocanlar = null,
    // §5.6 Plan ve gerçek: kulis.plan.PlanVeGercekBolumu
    planVeGercek = null,
    // §5.7 Kadro: kulis.kadro.KadroBolumu
    kadro = null,
    // §5.8 Suflörün notları: kulis.notlar.SuflorunNotlariBolumu
    suflorunNotlari = null,
    // §5.9 Rekorlar ve seriler: kulis.rekor.RekorlarBolumu
    rekorlar = null,
    // §5.10 Haftanın afişi (kart)
    afisKarti = null,
    // §5.11 Kulisin kaynakları
    kaynaklar = null,
    // Tam ekran katmanlar (afiş)
    ustKatman = null,
)
