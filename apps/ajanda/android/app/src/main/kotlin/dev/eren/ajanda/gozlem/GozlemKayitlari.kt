package dev.eren.ajanda.gozlem

import java.time.LocalDate
import java.time.LocalTime

/**
 * Ham işaretlerin depo satırına çevrilmesi ve geri okunması, ayarlar ve imleçler (saf; [GozlemDeposu] üstünde).
 *
 * Tablolar:
 * - `gozlem-ayarlar`: kaynak başına açık/kapalı, son açılış ve son silinme anı (veri silinse de ayar kalır);
 *   motorun kendi ayarları (`buda.bekle`).
 * - `<kaynak>-imlec`: `ilk` (kapsamın başı), `son` (son toplamanın anı), `kapsam` (gözlenen dönemlerin en yenileri,
 *   `bas:bit,bas:bit`; yoksa eski biçim: tek dönem `ilk`–`son`).
 * - `<kaynak>-donemler`: gözlenen dönemlerin eskileri (arşiv; satır başına bir dönem: `bas` -> `bit`). Yalnız dönem
 *   sayısı [SICAK_DONEM]'i aşınca oluşur.
 * - `ekran-uygulamalar`: paket -> ad ve tür.
 * - `ajanda-iz`: işlerin son görülen hali (erteleme ve bitişi fark etmek için); altıncı sütun bitmiş görülme anı
 *   (yoksa eski biçim: beş sütun).
 * - `sarj-son`: son bilinen şarj hali.
 * - `medya-uygulamalar`: medya çalan paket -> ad ve tür (`ekran-uygulamalar` telefon kullanımı kaynağınındır ve onunla
 *   silinir; medya kaynağı kendi tablosunu tutar).
 */
class GozlemKayitlari(val depo: GozlemDeposu) {

    // ---- ayarlar -------------------------------------------------------------------------------------------------

    /**
     * Varsayılan açık: kullanıcı istemedikçe kapanmaz; izin yoksa zaten toplanmaz. Ayar dosyası bozuksa (yarım
     * yazım) hiçbir kaynak açık sayılmaz: kullanıcının kapattığı kaynak kendiliğinden toplanmaya başlamasın;
     * kullanıcı kaynağı yeniden açınca dosya onarılır.
     */
    fun acikMi(k: Kaynak): Boolean = depo.tabloSaglamMi(AYARLAR) && acikDegeri(k, depo.tablo(AYARLAR)[k.anahtar])

    /** Ayar değerinin anlamı: "0" kapalı, "1" açık; değer yoksa kaynağın varsayılanı ([Kaynak.varsayilanAcik]). */
    private fun acikDegeri(k: Kaynak, deger: String?): Boolean = if (k.varsayilanAcik) deger != "0" else deger == "1"

    /**
     * Ayarların yazılacak kopyası. Dosya bozuksa bütün kaynaklar açıkça "kapalı" yazılır: yoksa üstüne yazılan dosya
     * sağlam görünür ve anahtarı olmayan (kapalılığı kaybolmuş) kaynak açık sayılırdı.
     */
    private fun ayarlarYazmaIcin(): LinkedHashMap<String, String> {
        val m = LinkedHashMap(depo.tablo(AYARLAR))
        if (!depo.tabloSaglamMi(AYARLAR)) {
            for (o in Kaynak.entries) m[o.anahtar] = "0"
            // Ad saklamayı kullanıcı kapatmış olabilir: bilinmiyorken kapalı sayılır (kullanıcı yeniden açar).
            m[MEDYA_ADLAR] = "0"
        }
        return m
    }

    fun acikYaz(k: Kaynak, acik: Boolean, simdiMs: Long) {
        val m = ayarlarYazmaIcin()
        val onceki = acikDegeri(k, m[k.anahtar])
        m[k.anahtar] = if (acik) "1" else "0"
        if (acik && !onceki) m["${k.anahtar}.acildi"] = simdiMs.toString()
        depo.tabloYaz(AYARLAR, m)
    }

    /** Motorun kendi ayarı (kaynak anahtarı olmayan ad; ör. budama beklemesi). */
    fun ayar(ad: String): String? = depo.tablo(AYARLAR)[ad]

    /** `null` değer anahtarı siler; değer aynıysa yazılmaz. */
    fun ayarYaz(ad: String, deger: String?) {
        if (depo.tablo(AYARLAR)[ad] == deger) return
        val m = ayarlarYazmaIcin()
        if (deger == null) m.remove(ad) else m[ad] = deger
        depo.tabloYaz(AYARLAR, m)
    }

    /**
     * Bu andan eski veri geri doldurulmaz: kaynak kapalıyken ya da silinmeden önceki dönem (UsageStats birkaç günü
     * geriye verir; kullanıcı kapattığı ya da sildiği dönemi geri istemedi). `null`: sınır yok.
     */
    fun geriDoldurmaSiniri(k: Kaynak): Long? {
        val m = depo.tablo(AYARLAR)
        return listOfNotNull(m["${k.anahtar}.acildi"]?.toLongOrNull(), m["${k.anahtar}.silindi"]?.toLongOrNull()).maxOrNull()
    }

    fun silindiYaz(k: Kaynak, simdiMs: Long) {
        val m = ayarlarYazmaIcin()
        m["${k.anahtar}.silindi"] = simdiMs.toString()
        depo.tabloYaz(AYARLAR, m)
    }

    /**
     * Video ve müzik adları saklansın mı (varsayılan evet). Kapalıyken `medya-ad` defterine hiçbir şey yazılmaz;
     * kapatmak önceden yazılmış adları silmez. Ayar dosyası bozuksa kapalı sayılır ([acikMi] ile aynı gerekçe).
     */
    fun medyaAdlariAcik(): Boolean = depo.tabloSaglamMi(AYARLAR) && depo.tablo(AYARLAR)[MEDYA_ADLAR] != "0"

    fun medyaAdlariYaz(acik: Boolean) = ayarYaz(MEDYA_ADLAR, if (acik) "1" else "0")

    // ---- imleçler ------------------------------------------------------------------------------------------------

    /**
     * Kaynağın imleci. Dönemler iki yerde durur ve burada birleşir: imleç tablosunda en yeni [SICAK_DONEM] dönem,
     * `<kaynak>-donemler` tablosunda daha eskileri (arşiv). Arşiv varken imleç tablosu kaybolmuşsa (eşitlenmeden yazılır)
     * dönemler arşivden okunur: eski günlerin kapsamı imleçle birlikte gitmez.
     */
    fun imlec(k: Kaynak): Imlec {
        val m = depo.tablo("${k.anahtar}-imlec")
        val sicak = m["kapsam"]?.split(',')?.mapNotNull { p ->
            val uc = p.split(':')
            val bas = uc.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
            val bit = uc.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
            if (bit >= bas) Aralik(bas, bit) else null
        }
        val arsiv = depo.tablo(arsivAdi(k)).mapNotNull { (b, s) ->
            val bas = b.toLongOrNull() ?: return@mapNotNull null
            val bit = s.toLongOrNull() ?: return@mapNotNull null
            if (bit >= bas) Aralik(bas, bit) else null
        }
        if (arsiv.isEmpty()) return Imlec(m["ilk"]?.toLongOrNull(), m["son"]?.toLongOrNull(), sicak)
        // Arşive yazılıp imleçten henüz düşmemiş dönem (iki yazım arasında süreç öldü) iki yerde de durur: bir kez sayılır.
        val hepsi = ArrayList<Aralik>()
        for (a in (arsiv + sicak.orEmpty()).sortedWith(compareBy({ it.basMs }, { it.bitMs }))) {
            val o = hepsi.lastOrNull()
            if (o != null && a.basMs <= o.bitMs) hepsi[hepsi.size - 1] = Aralik(o.basMs, maxOf(o.bitMs, a.bitMs)) else hepsi.add(a)
        }
        return Imlec(m["ilk"]?.toLongOrNull() ?: hepsi.first().basMs, m["son"]?.toLongOrNull() ?: hepsi.last().bitMs, hepsi)
    }

    /**
     * İmleci yazar. İmleç tablosu her toplamada (çalan medyada her yoklamada) baştan yazılır; küçük kalsın diye yalnız
     * en yeni [SICAK_DONEM] dönemi taşır, eskileri arşiv tablosuna geçer. Arşiv yalnız içeriği değişince (yeni bir dönem
     * başladığında ya da en eskisinin ömrü dolduğunda) yazılır; önce arşiv, sonra imleç: arada süreç ölürse dönem
     * kaybolmaz.
     */
    fun imlecYaz(k: Kaynak, imlec: Imlec) {
        val donemler = imlec.donemler.orEmpty()
        val arsiv = LinkedHashMap<String, String>()
        for (d in donemler.dropLast(SICAK_DONEM)) arsiv[d.basMs.toString()] = d.bitMs.toString()
        if (depo.tablo(arsivAdi(k)) != arsiv) depo.tabloYaz(arsivAdi(k), arsiv)
        val m = LinkedHashMap<String, String>()
        imlec.ilkMs?.let { m["ilk"] = it.toString() }
        imlec.sonMs?.let { m["son"] = it.toString() }
        donemler.takeLast(SICAK_DONEM).takeIf { it.isNotEmpty() }?.let { l -> m["kapsam"] = l.joinToString(",") { "${it.basMs}:${it.bitMs}" } }
        depo.tabloYaz("${k.anahtar}-imlec", m)
    }

    private fun arsivAdi(k: Kaynak) = "${k.anahtar}-donemler"

    /**
     * Kaynağın imlecinin en son yazıldığı an ([Imlec.sonMs]); dönemler ayrıştırılmadan (saat denetimi her yazımdan önce
     * bütün kaynaklarınkine bakar). İmleç tablosu kaybolmuşsa arşivden ([imlec]).
     */
    fun sonAn(k: Kaynak): Long? = depo.tablo("${k.anahtar}-imlec")["son"]?.toLongOrNull() ?: imlec(k).sonMs

    /**
     * Kaynağın imleci: [ilkMs] verinin bilinen başı, [sonMs] son toplamanın anı, [donemler] kaynağın gerçekten
     * gözlendiği dönemler (eskiden yeniye; sonuncusu süren dönemdir ve sıfır uzunlukta olabilir). Kaynak kapatılıp
     * açıldığında, silindiğinde ya da sistemin sakladığından uzun süre okunamadığında yeni dönem başlar: aradaki
     * boşluk gözlenmemiştir ("ekran kapalıydı" değil, bilinmiyor).
     *
     * Eski biçim (dönem yazılmamış tablo: yalnız `ilk` ve `son`) tek dönem olarak okunur.
     */
    data class Imlec(val ilkMs: Long?, val sonMs: Long?, val donemler: List<Aralik>? = null) {
        private val ham: List<Aralik>
            get() = donemler ?: if (ilkMs != null) listOf(Aralik(ilkMs, maxOf(ilkMs, sonMs ?: ilkMs))) else emptyList()

        /** Gözlenen dönemler (boş olmayanlar), eskiden yeniye. */
        val kapsam: List<Aralik> get() = ham.filter { it.sureMs > 0 }

        /**
         * [ms] anındaki toplamadan sonraki imleç.
         * @param okunanBas bu toplamanın kapsadığı en eski an; `null`: süren dönem [ms]'e uzar. Verilmişse ve süren
         *   dönemin sonundan büyükse (arada gözlenmeyen boşluk var) yeni dönem oradan başlar.
         * @param ilkAday hiç dönem yokken ilk dönemin başı.
         * @param saklamaMs bundan eski biten dönemler atılır.
         * @param guvenilenMs dönemlerin yaşının ölçüldüğü saat. Saat ileri sıçramışsa [ms] değil, güvenilen saattir
         *   ([GozlemToplayici]): yanlışlıkla yıllar ileri alınmış saat eski dönemleri "ömrü doldu" diye atamaz.
         */
        fun ilerle(ms: Long, okunanBas: Long? = null, ilkAday: Long = ms, saklamaMs: Long = Long.MAX_VALUE, guvenilenMs: Long = ms): Imlec {
            // Saat geri alındıysa gelecekte kalan dönemler düşer, taşan kırpılır.
            val l = ArrayList(ham.filter { it.basMs <= ms }.map { Aralik(it.basMs, minOf(it.bitMs, ms)) }.sortedBy { it.basMs })
            val son = l.lastOrNull()
            when {
                son == null -> l.add(Aralik(minOf(ilkAday, ms), ms))
                okunanBas != null && okunanBas > son.bitMs -> l.add(Aralik(minOf(okunanBas, ms), ms))
                else -> l[l.size - 1] = Aralik(son.basMs, ms)
            }
            // Örtüşen dönemler birleşir; çok eski dönemler atılır (süren dönem kalır).
            val birlesik = ArrayList<Aralik>()
            for (a in l) {
                val o = birlesik.lastOrNull()
                if (o != null && a.basMs <= o.bitMs) birlesik[birlesik.size - 1] = Aralik(o.basMs, maxOf(o.bitMs, a.bitMs)) else birlesik.add(a)
            }
            val sinir = if (saklamaMs == Long.MAX_VALUE) Long.MIN_VALUE else minOf(ms, guvenilenMs) - saklamaMs
            val kalan = birlesik.filterIndexed { i, a -> i == birlesik.size - 1 || a.bitMs >= sinir }.takeLast(AZAMI_DONEM)
            return Imlec(kalan.first().basMs, ms, kalan)
        }

        companion object {
            /**
             * Saklanan en çok dönem. Olağan sınır süredir (`saklamaMs`: ham satırlar kadar); bu sayı yalnız güvenlik
             * tavanıdır. Çalan medyada dinleyicinin her bağlanışı bir dönemdir (süreç ölümü, yeniden başlatma, güncelleme):
             * tavan, 400 gün boyunca günde ortalama elli bağlantıyı taşır. Dar tutulursa eski günlerin kapsamı atılır
             * ve o günlerin dinlemesi, satırları depoda dursa da, ekrandan düşer.
             */
            const val AZAMI_DONEM = 20_000
        }
    }

    // ---- ekran ---------------------------------------------------------------------------------------------------

    fun ekranYaz(olaylar: List<EkranOlayi>): Int = depo.ekle(Defter.EKRAN, olaylar.map {
        HamSatir(it.anMs, if (it.paket == null) it.tur.kod else "${it.tur.kod}\t${it.paket}")
    })

    fun ekran(basMs: Long, bitMs: Long): List<EkranOlayi> = depo.oku(Defter.EKRAN, basMs, bitMs).mapNotNull { s ->
        val p = s.govde.split('\t')
        val tur = EkranOlayTuru.koddan(p[0]) ?: return@mapNotNull null
        EkranOlayi(s.anMs, tur, p.getOrNull(1)?.takeIf { it.isNotEmpty() })
    }

    fun uygulamalar(): Map<String, UygulamaBilgisi> = uygulamaTablosu(UYGULAMALAR)

    fun uygulamaYaz(bilgiler: Collection<UygulamaBilgisi>) = uygulamaTablosuYaz(UYGULAMALAR, bilgiler)

    private fun uygulamaTablosu(tablo: String): Map<String, UygulamaBilgisi> = depo.tablo(tablo).mapNotNull { (paket, deger) ->
        val p = deger.split('\t')
        if (p.size < 2) null else paket to UygulamaBilgisi(paket, TsvKacis.coz(p[0]), UygulamaTuru.koddan(p[1]))
    }.toMap()

    private fun uygulamaTablosuYaz(tablo: String, bilgiler: Collection<UygulamaBilgisi>) {
        if (bilgiler.isEmpty()) return
        val m = LinkedHashMap(depo.tablo(tablo))
        for (b in bilgiler) m[b.paket] = "${TsvKacis.kac(b.ad)}\t${b.tur.kod}"
        depo.tabloYaz(tablo, m)
    }

    // ---- medya ---------------------------------------------------------------------------------------------------

    /**
     * Olayları yazar: "başladı" ve "bitti" `medya` defterine (ad taşımaz); başlık, sanatçı ve içerik uzunluğu
     * [adlar] doğruysa `medya-ad` defterine, yanlışsa **hiçbir yere**. Döner: yeni yazılan satır sayısı.
     */
    fun medyaYaz(olaylar: List<MedyaOlayi>, adlar: Boolean): Int {
        val satirlar = olaylar.mapNotNull { o ->
            when (o.tur) {
                MedyaOlayTuru.BASLADI -> o.paket?.let { HamSatir(o.anMs, "${o.tur.kod}\t${TsvKacis.kac(o.oturum)}\t${TsvKacis.kac(it)}") }
                MedyaOlayTuru.BITTI -> HamSatir(o.anMs, "${o.tur.kod}\t${TsvKacis.kac(o.oturum)}")
                MedyaOlayTuru.AD -> null
            }
        }
        var n = depo.ekle(Defter.MEDYA, satirlar)
        if (adlar) {
            val adSatirlari = olaylar.filter { it.tur != MedyaOlayTuru.BITTI && (it.baslik != null || it.sanatci != null || it.icerikSureMs != null) }.map { o ->
                HamSatir(o.anMs, "${TsvKacis.kac(o.oturum)}\t${TsvKacis.kac(o.baslik.orEmpty())}\t${TsvKacis.kac(o.sanatci.orEmpty())}\t${o.icerikSureMs ?: "-"}")
            }
            n += depo.ekle(Defter.MEDYA_AD, adSatirlari)
        }
        return n
    }

    /** `medya` defterinin olayları ("başladı", "bitti"); adlar [medyaAdlari]'nda. */
    fun medya(basMs: Long, bitMs: Long): List<MedyaOlayi> = depo.oku(Defter.MEDYA, basMs, bitMs).mapNotNull { s ->
        val p = s.govde.split('\t')
        val tur = p.getOrNull(0)?.let(MedyaOlayTuru::koddan) ?: return@mapNotNull null
        val oturum = p.getOrNull(1)?.let(TsvKacis::coz)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        val paket = p.getOrNull(2)?.let(TsvKacis::coz)?.takeIf { it.isNotEmpty() }
        if (tur == MedyaOlayTuru.BASLADI && paket == null) null else MedyaOlayi(s.anMs, tur, oturum, paket)
    }

    fun medyaAdlari(basMs: Long, bitMs: Long): List<MedyaAdi> = depo.oku(Defter.MEDYA_AD, basMs, bitMs).mapNotNull { s ->
        val p = s.govde.split('\t')
        val oturum = p.getOrNull(0)?.let(TsvKacis::coz)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        MedyaAdi(
            s.anMs,
            oturum,
            p.getOrNull(1)?.let(TsvKacis::coz)?.takeIf { it.isNotEmpty() },
            p.getOrNull(2)?.let(TsvKacis::coz)?.takeIf { it.isNotEmpty() },
            p.getOrNull(3)?.toLongOrNull(),
        )
    }

    fun medyaUygulamalari(): Map<String, UygulamaBilgisi> = uygulamaTablosu(MEDYA_UYGULAMALAR)

    fun medyaUygulamaYaz(bilgiler: Collection<UygulamaBilgisi>) = uygulamaTablosuYaz(MEDYA_UYGULAMALAR, bilgiler)

    // ---- adım ----------------------------------------------------------------------------------------------------

    fun adimYaz(ornekler: List<AdimOrnegi>): Int = depo.ekle(Defter.ADIM, ornekler.map {
        HamSatir(it.anMs, "${it.sayac}\t${it.acilistanBeriMs}\t${it.acilisNo ?: "-"}")
    })

    fun adim(basMs: Long, bitMs: Long): List<AdimOrnegi> = depo.oku(Defter.ADIM, basMs, bitMs).mapNotNull { s ->
        val p = s.govde.split('\t')
        val sayac = p.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
        val beri = p.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
        AdimOrnegi(s.anMs, sayac, beri, p.getOrNull(2)?.toIntOrNull())
    }

    // ---- şarj ----------------------------------------------------------------------------------------------------

    fun sarjYaz(olaylar: List<SarjOlayi>): Int = depo.ekle(Defter.SARJ, olaylar.map {
        HamSatir(it.anMs, "${if (it.takili) 1 else 0}\t${it.yuzde ?: "-"}\t${if (it.kesin) "k" else "t"}")
    })

    fun sarj(basMs: Long, bitMs: Long): List<SarjOlayi> = depo.oku(Defter.SARJ, basMs, bitMs).mapNotNull { s ->
        val p = s.govde.split('\t')
        val takili = when (p.getOrNull(0)) {
            "1" -> true
            "0" -> false
            else -> return@mapNotNull null
        }
        SarjOlayi(s.anMs, takili, p.getOrNull(1)?.toIntOrNull(), p.getOrNull(2) != "t")
    }

    fun sonSarj(): Boolean? = when (depo.tablo(SARJ_SON)["takili"]) {
        "1" -> true
        "0" -> false
        else -> null
    }

    fun sonSarjYaz(takili: Boolean) = depo.tabloYaz(SARJ_SON, mapOf("takili" to if (takili) "1" else "0"))

    // ---- iş olayları ve ajanda izi -------------------------------------------------------------------------------

    fun isYaz(olaylar: List<IsOlayi>): Int = depo.ekle(Defter.IS, olaylar.map {
        HamSatir(
            it.anMs,
            "${it.tur.kod}\t${TsvKacis.kac(it.kimlik)}\t${it.planMs ?: "-"}\t${it.yeniPlanMs ?: "-"}\t${if (it.kesin) "k" else "t"}",
        )
    })

    fun isOlaylari(basMs: Long, bitMs: Long): List<IsOlayi> = depo.oku(Defter.IS, basMs, bitMs).mapNotNull { s ->
        val p = s.govde.split('\t')
        val tur = p.getOrNull(0)?.let(IsOlayTuru::koddan) ?: return@mapNotNull null
        val kimlik = p.getOrNull(1)?.let(TsvKacis::coz) ?: return@mapNotNull null
        IsOlayi(s.anMs, tur, kimlik, p.getOrNull(2)?.toLongOrNull(), p.getOrNull(3)?.toLongOrNull(), p.getOrNull(4) == "k")
    }

    /**
     * İşin son görülen hali (iz).
     * @property guncellemeMs kaydın son görülen güncelleme anı.
     * @property bitmisMs yalnız bitmiş işte: işin **bitmiş olarak ilk görüldüğü** andaki güncelleme anı. İş bitmiş
     *   kaldıkça değişmez: sonradan düzenlenen (başlığı değişen, eşitlemeyle yeniden gelen) eski bitmiş kayıt "bugün
     *   bitti" sayılmaz. Bitişi günlükte olmayan işin tahmini bitiş anı budur.
     */
    data class IzSatiri(
        val durum: IsDurumu,
        val gun: LocalDate?,
        val saat: LocalTime?,
        val planMs: Long?,
        val guncellemeMs: Long,
        val bitmisMs: Long? = null,
    )

    /** Eski biçim (beş sütun, [IzSatiri.bitmisMs] yok) okunur: bitmiş işte güncelleme anı bitmiş görülme anıdır. */
    fun iz(): Map<String, IzSatiri> = depo.tablo(AJANDA_IZ).mapNotNull { (kimlik, d) ->
        val p = d.split('\t')
        val durum = p.getOrNull(0)?.let { a -> IsDurumu.entries.firstOrNull { it.name == a } } ?: return@mapNotNull null
        val gun = p.getOrNull(1)?.takeIf { it != "-" }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val saat = p.getOrNull(2)?.takeIf { it != "-" }?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
        val guncelleme = p.getOrNull(4)?.toLongOrNull() ?: 0
        val bitmis = if (durum == IsDurumu.TAMAM) p.getOrNull(5)?.toLongOrNull() ?: guncelleme else null
        kimlik to IzSatiri(durum, gun, saat, p.getOrNull(3)?.toLongOrNull(), guncelleme, bitmis)
    }.toMap()

    fun izYaz(iz: Map<String, IzSatiri>) = depo.tabloYaz(AJANDA_IZ, iz.mapValues { (_, s) ->
        "${s.durum.name}\t${s.gun ?: "-"}\t${s.saat?.let(TurkceMetin::saat) ?: "-"}\t${s.planMs ?: "-"}\t${s.guncellemeMs}\t${s.bitmisMs ?: "-"}"
    })

    /** Bitmiş görülen işler: kimlik -> bitmiş olarak ilk görüldüğü andaki güncelleme anı ([IzSatiri.bitmisMs]). */
    fun bitmisGorulenler(): Map<String, Long> {
        val m = HashMap<String, Long>()
        for ((kimlik, s) in iz()) if (s.durum == IsDurumu.TAMAM) s.bitmisMs?.takeIf { it > 0 }?.let { m[kimlik] = it }
        return m
    }

    companion object {
        const val AYARLAR = "gozlem-ayarlar"
        const val UYGULAMALAR = "ekran-uygulamalar"
        const val AJANDA_IZ = "ajanda-iz"
        const val SARJ_SON = "sarj-son"
        const val MEDYA_UYGULAMALAR = "medya-uygulamalar"

        /** İmleç tablosunda duran en yeni dönem sayısı; daha eskileri `<kaynak>-donemler` arşivindedir ([imlecYaz]). */
        const val SICAK_DONEM = 16

        /** `gozlem-ayarlar`'daki ad saklama anahtarı ("0": kapalı). */
        const val MEDYA_ADLAR = "medya.adlar"
    }
}
