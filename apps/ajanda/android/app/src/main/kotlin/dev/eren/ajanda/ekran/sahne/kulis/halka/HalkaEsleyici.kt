package dev.eren.ajanda.ekran.sahne.kulis.halka

import dev.eren.ajanda.gozlem.Aralik
import dev.eren.ajanda.gozlem.GunGorunumu
import dev.eren.ajanda.gozlem.IsDurumu
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.MedyaHesabi
import dev.eren.ajanda.gozlem.UygulamaTuru

/**
 * Motorun gün çıktısını ([GunGorunumu]) halkanın girdisine ([HalkaGunu]) çevirir (saf).
 *
 * - Zaman: anlar günün başından beri dakikaya çevrilir (`(ms - halka.basMs) / 60 000`); yaz saati günü doğru çıkar.
 * - Ekran: 30 sn'den kısa oturum atılır [K]; tür üç gruba ve "Diğer"e iner ([grup]).
 * - Kapsam: ekranın gözlendiği dönemlerin **hepsi** ([dev.eren.ajanda.gozlem.GunHalkasi.kapsamlar]; motorun
 *   `gozlendi`'siyle aynı kaynak). Tek `kapsam` kesintili günde yalnız en uzun parçadır: onunla kısa parça "kayıt yok"
 *   okunuyordu. Dönem listesi verilmemiş halkada (elle kurulan görünüm) motorun `gozlendi`'si gibi tek `kapsam`'a
 *   düşülür.
 * - İşler: biten işler ([dev.eren.ajanda.gozlem.GunHalkasi.bitenIsler]) ve plan çizelgesinin henüz bitmemiş saatli
 *   işleri (halkada mavi çentik). Saatsiz işin planı halkaya girmez.
 * - Uyku kırpılmaz (önceki geceden gelen uyku eksi dakikayla başlar; çizim kırpar, döküm gerçek saatini yazar).
 * - Medya: motorun oturumları olduğu gibi (30 sn kuralını motor uygular); yalnız uygulama adı taşınır, içerik adı değil.
 *   Kaynağın gözlenmediği aralıklar ayrıca taşınır ([medyaBosluklari]): orası sessiz değil, bilinmiyordur.
 * - Bugün (gün bitmemiş): `simdiDk` dolu.
 */
object HalkaEsleyici {
    /**
     * Motorun ayrıntılı türünden halka grubuna (KULIS.md §3.3). Android kategorisi karşılıkları: `SOCIAL` → Sosyal ve
     * mesaj; `VIDEO`, `AUDIO`, `GAME`, `IMAGE` → İzle ve dinle; `PRODUCTIVITY`, `NEWS`, `MAPS` → Oku ve üret.
     * Belgede karşılığı olmayanlar: telefon görüşmesi iletişim olduğu için Sosyal ve mesaj; tarayıcı okumaya en yakın
     * olduğu için Oku ve üret; alışveriş, ana ekran, sistem ve bilinmeyen Diğer.
     */
    fun grup(tur: UygulamaTuru?): HalkaGrubu = when (tur) {
        UygulamaTuru.SOSYAL, UygulamaTuru.MESAJ, UygulamaTuru.ARAMA -> HalkaGrubu.SOSYAL
        UygulamaTuru.VIDEO, UygulamaTuru.MUZIK, UygulamaTuru.OYUN, UygulamaTuru.FOTOGRAF -> HalkaGrubu.IZLE
        UygulamaTuru.OKUMA, UygulamaTuru.URETKENLIK, UygulamaTuru.HARITA, UygulamaTuru.TARAYICI -> HalkaGrubu.OKU
        UygulamaTuru.ALISVERIS, UygulamaTuru.ANA_EKRAN, UygulamaTuru.SISTEM, UygulamaTuru.DIGER, null -> HalkaGrubu.DIGER
    }

    fun esle(g: GunGorunumu): HalkaGunu {
        val h = g.halka
        fun dk(ms: Long): Double = (ms - h.basMs) / 60_000.0
        val ekranKaynagi = g.kaynaklar.firstOrNull { it.kaynak == Kaynak.EKRAN }
        val ekranIzni = ekranKaynagi?.calisiyor ?: h.kapsam.containsKey(Kaynak.EKRAN)
        val ekran = h.ekranDilimleri
            .filter { it.sureMs >= 30_000L }
            .sortedBy { it.basMs }
            .map { HalkaDilimi(dk(it.basMs), dk(it.bitMs), grup(it.tur), it.paket, it.uygulamaAdi) }
        val biten = h.bitenIsler.map { b ->
            HalkaIsi(
                kimlik = b.kimlik,
                baslik = b.baslik,
                bitisDk = b.anMs?.let { dk(it) },
                planDk = if (b.saatli) b.planMs?.let { dk(it) } else null,
                kesin = b.kesin,
                bitti = true,
            )
        }
        val bitenKimlik = biten.map { it.kimlik }.toSet()
        val acikPlanlar = g.plan?.satirlar.orEmpty()
            .filter { it.durum == IsDurumu.ACIK && it.planSaati != null && it.kimlik !in bitenKimlik }
            .map { p -> HalkaIsi(p.kimlik, p.baslik, bitisDk = null, planDk = dk(h.saattenAn(p.planSaati!!)), bitti = false) }
        val bugun = !g.ozet.tamamlandi && h.simdiMs >= h.basMs
        val uzunluk = h.uzunlukMs / 60_000.0
        return HalkaGunu(
            tarih = h.tarih,
            dilim = h.dilim,
            simdiDk = if (bugun) dk(h.simdiMs).coerceIn(0.0, uzunluk) else null,
            ekranIzni = ekranIzni,
            ekranKapsamlar = (h.kapsamlar[Kaynak.EKRAN] ?: listOfNotNull(h.kapsam[Kaynak.EKRAN]))
                .sortedBy { it.basMs }
                .map { HalkaAraligi(dk(it.basMs), dk(it.bitMs)) },
            ekran = ekran,
            uykular = h.uykular.map { HalkaAraligi(dk(it.basMs), dk(it.bitMs)) },
            sarj = h.sarjDilimleri.map { HalkaAraligi(dk(it.basMs), dk(it.bitMs)) },
            isler = (biten + acikPlanlar).sortedBy { it.bitisDk ?: it.planDk ?: Double.MAX_VALUE },
            adimlar = h.adimDilimleri.map { HalkaAdimi(dk(it.basMs), dk(it.bitMs), it.adim) },
            medya = h.medya.sortedBy { it.basMs }.map { HalkaMedyasi(dk(it.basMs), dk(it.bitMs), it.kaynakAdi) },
            medyaBosluklari = medyaBosluklari(g).map { HalkaAraligi(dk(it.basMs), dk(it.bitMs)) },
            pc = HalkaPcEsleyici.esle(g),
        )
    }

    /**
     * Çalan medyanın o gün bilinmediği aralıklar (motorun `gozlenmeyenler`'i): kaynağın yaşadığı dönemin içindeki
     * kopukluklar, yani kaynak çalışıyorken dinleyicinin bağlı olmadığı ya da kaynağın bir süre kapalı kaldığı kısımlar.
     * En kısa oturumdan kısa boşluk sayılmaz (gösterilecek bir oturumu saklayamaz).
     *
     * Kaynağın ilk gözleminden (ve "Kulis geçmişini sil"den) **önceki** zaman boşluk değildir: kaynak bugün açıldıysa
     * önceki günlerin sayfaları kaynak eklenmeden önceki hâliyle görünür (halkada, lejantta, okumada, dökümde ve
     * Repertuvar'da medyanın izi olmaz). Kaynak çalışmıyorsa (bu yapıda yok, kapalı, izinsiz) da boştur.
     */
    fun medyaBosluklari(g: GunGorunumu): List<Aralik> {
        val kaynak = g.kaynaklar.firstOrNull { it.kaynak == Kaynak.MEDYA }
        val calisiyor = kaynak?.calisiyor ?: g.halka.kapsam.containsKey(Kaynak.MEDYA)
        return if (calisiyor) g.halka.gozlenmeyenler(Kaynak.MEDYA, MedyaHesabi.EN_KISA_MS) else emptyList()
    }
}
