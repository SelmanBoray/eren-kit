package dev.eren.ajanda.ekran.sahne.kulis

/**
 * Açık Kulis'in tazelenmesi (saf; [KulisEkrani] arka planda çağırır).
 *
 * - [bugunu]: dakikada bir yalnız bugünün sayfası: yeni işaretler toplanır, bugünün görünümü okunur ve sayfası yeniden
 *   kurulur; geçmiş günler, rekorlar, içgörüler olduğu gibi kalır (ucuz). Gün değiştiyse (gece yarısı) bütün Kulis
 *   okunur. Okuma atarsa eldeki kalır.
 * - [sessiz]: öne dönüşte bütün Kulis'in yeniden okunması; geçici okuma hatası eldeki sayfaları silmez, izin hatası
 *   (izin geri alındı) ise görünür.
 */
internal object KulisTazeleme {
    fun bugunu(h: KulisHali.Hazir, kaynak: KulisKaynagi): KulisHali = try {
        val s = h.sayfalar
        kaynak.topla()
        val g = kaynak.gun(s.bugun.tarih)
        val simdi = KulisEsleyici.simdi(g)
        if (simdi.toLocalDate() != s.bugun.tarih) {
            sessiz(h, KulisEsleyici.yukle(kaynak))
        } else {
            val yeni = KulisEsleyici.gun(g, simdi, s.kaynaklar, s.rekorlar, s.hafta)
            KulisHali.Hazir(s.copy(simdi = simdi, gunler = s.gunler.dropLast(1) + yeni))
        }
    } catch (e: Exception) {
        h
    }

    fun sessiz(eski: KulisHali, yeni: KulisHali): KulisHali =
        if (eski is KulisHali.Hazir && yeni is KulisHali.Hata && yeni.tur == HataTuru.OKUMA) eski else yeni

    /** Sessiz okuma isteklerinin birleştiği pencere: öne dönüş ve kaynaklar bölümünün haberi neredeyse aynı anda gelir. */
    const val BIRLESTIRME_MS = 400L

    /** Bir sonraki dakika sınırına kalan ms (sınırdan 50 ms sonra; halkanın "şimdi"siyle aynı sınır). */
    fun dakikaSinirinaKalan(simdiMs: Long): Long = 60_000L - Math.floorMod(simdiMs, 60_000L) + 50L
}
