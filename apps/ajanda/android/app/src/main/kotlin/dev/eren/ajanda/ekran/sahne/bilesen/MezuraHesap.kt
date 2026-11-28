package dev.eren.ajanda.ekran.sahne.bilesen

import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sign

/**
 * Mezura saat seçicinin Compose'dan bağımsız hesabı (SAHNE.md §8.4; ürün kararı: aralık 00:00–23:45, adım
 * 5 dakika). Konum "günün dakikası" cinsinden kesirli bir sayıdır: şerit parmakla sürülürken adımlar
 * arasında durabilir, bırakınca en yakın adıma oturur. Saat dilimi ve yaz saati bu bileşenin işi değildir;
 * yalnız duvar saati seçilir.
 */
internal object MezuraHesap {
    const val ADIM_DK = 5
    const val EN_AZ_DK = 0
    const val EN_COK_DK = 23 * 60 + 45

    /** Günün son dakikası (23:59): şeritte yok, yalnız dışarıdan gelen değerin okunması için. */
    const val GUN_SON_DK = 23 * 60 + 59

    /** Şeritteki adım sayısı (00:00 ve 23:45 dahil): 286. */
    const val ADIM_SAYISI = (EN_COK_DK - EN_AZ_DK) / ADIM_DK + 1

    /**
     * Fırlatmanın sürtünmesi (1/s): bırakılan hız bu sayıya bölünerek kayma payı bulunur. Compose'un
     * `exponentialDecay` varsayılanı (4.2) ile aynı; hız birimden bağımsız işlediği için dakika cinsinden de geçerli.
     */
    const val SURTUNME = 4.2f

    /** Sınır dışına çekilince parmağın ne kadarının izlendiği (lastik direnci) ve en çok ne kadar taşılabildiği. */
    const val LASTIK_ORANI = 0.35f
    const val LASTIK_EN_COK_DK = 25f

    /** "Saat yok" durumunda ilk açılışta görünen bölüm (kullanıcı kararı): 07:00–23:00. */
    const val BOS_BOLUM_BAS = 7 * 60
    const val BOS_BOLUM_SON = 23 * 60

    fun dakika(t: LocalTime): Int = t.hour * 60 + t.minute

    fun saat(dk: Int): LocalTime {
        val d = dk.coerceIn(EN_AZ_DK, EN_COK_DK)
        return LocalTime.of(d / 60, d % 60)
    }

    /** Kesirli konumu en yakın adıma oturtur (yarıda yukarı) ve aralığa sınırlar. */
    fun oturt(dk: Float): Int =
        (floor(dk / ADIM_DK + 0.5f).toInt() * ADIM_DK).coerceIn(EN_AZ_DK, EN_COK_DK)

    /** Bir saati en yakın 5 dakikaya yuvarlar; 23:45'ten sonrası 23:45'te kalır (gece yarısına taşmaz). */
    fun yuvarla(t: LocalTime): LocalTime = saat(oturt(dakika(t) + t.second / 60f))

    /**
     * Şeridin üst ucundan (23:45) sonraki bir değer ([deger], dakika; ör. Eren servisinden gelen 23:59) şeritte çentik
     * olarak yoktur: şeridin her oturuşu onu 23:45'e, yani geriye alırdı ("5 dk ileri" bile). Kullanıcının hareketinin
     * varacağı yer ([varis], sınırlanmamış dakika) değerin yarım adım gerisinden ilerideyse değer korunur: ileri yön
     * kilitli (ileride çentik yok), ibrenin üstüne dokunma ve ileri sürükleme değeri değiştirmez. Geri yöndeki hareket
     * şeride döner (23:45 ve öncesi).
     */
    fun ucDisiKorunur(deger: Int?, varis: Float): Boolean =
        deger != null && deger > EN_COK_DK && varis > deger - ADIM_DK / 2f

    /** Adım adım ilerleme (klavye, TalkBack): [fark] dakika, sonuç aralıkta kalır. */
    fun adimla(dk: Int, fark: Int): Int = oturt((dk + fark).toFloat())

    /**
     * Okuma ve TalkBack metni. Günün içinde sınırlanır (00:00–23:59), şeridin ucuna (23:45) değil: uç dışındaki
     * korunan değer ([ucDisiKorunur], ör. 23:59) olduğu gibi okunur; 23:45'e sınırlamak onu yanlış gösterirdi.
     */
    fun bicim(dk: Int): String {
        val d = dk.coerceIn(EN_AZ_DK, GUN_SON_DK)
        return "%02d:%02d".format(d / 60, d % 60)
    }

    /**
     * Fırlatınca şeridin duracağı adım: üstel yavaşlamanın varacağı yer (konum + hız / sürtünme), en yakın
     * adıma oturtulmuş ve aralığa sınırlanmış. [hizDkSn] dakika/saniye; pozitif = saat ileri.
     */
    fun firlatmaHedefi(konum: Float, hizDkSn: Float): Int = oturt(konum + hizDkSn / SURTUNME)

    /**
     * Fırlatmanın ilk evresi için sürtünme: hedefe tam varan üstel yavaşlama (konum + hız / λ = hedef).
     * Hedef hız yönünde değilse ya da çok yakınsa null: o zaman doğrudan yayla oturulur.
     */
    fun firlatmaSurtunmesi(konum: Float, hizDkSn: Float, hedef: Int): Float? {
        val fark = hedef - konum
        if (abs(fark) < ADIM_DK || sign(fark) != sign(hizDkSn)) return null
        return hizDkSn / fark
    }

    /**
     * Sürüklemede bir olay: [farkDk] kadar ilerler; aralığın dışına taşan kısım lastik gibi dirençle izlenir
     * ve en çok [LASTIK_EN_COK_DK] dakika taşar.
     */
    fun surukle(konum: Float, farkDk: Float): Float {
        val ham = konum + farkDk
        val disarida = ham < EN_AZ_DK || ham > EN_COK_DK
        val yeni = if (disarida) konum + farkDk * LASTIK_ORANI else ham
        return yeni.coerceIn(EN_AZ_DK - LASTIK_EN_COK_DK, EN_COK_DK + LASTIK_EN_COK_DK)
    }

    /**
     * "Saat yok" durumunda şeridin durduğu yer (Cetvel'deki gibi): şimdiden 20 dakika sonrası, 5'e yukarı
     * yuvarlanmış; 07:00–23:00 bölümünün içinde tutulur ki ilk açılışta gündüz bölümü görünsün.
     */
    fun bosKonum(simdi: LocalTime): Int {
        val ileri = dakika(simdi) + 20
        val yukari = (ceil(ileri / ADIM_DK.toFloat()).toInt() * ADIM_DK)
        return yukari.coerceIn(BOS_BOLUM_BAS, BOS_BOLUM_SON)
    }

    /**
     * Elle yazılan saati çözer. Sayı klavyesinde iki nokta olmayabilir; bu yüzden ayırıcısız da kabul eder:
     * "9" → 09:00, "14" → 14:00, "930" → 09:30, "1430" → 14:30, "14:30", "14.30", "9 30". Sonuç en yakın
     * 5 dakikaya yuvarlanır (14:32 → 14:30; 23:50 ve sonrası 23:45). Geçersizse (25:00, 14:75, harf) null.
     */
    fun cozumle(metin: String): LocalTime? {
        val s = metin.trim()
        if (s.isEmpty()) return null
        val parcalar = s.split(':', '.', ',', ' ').filter { it.isNotEmpty() }
        if (parcalar.any { p -> p.any { !it.isDigit() } }) return null
        val (sa, dk) = when (parcalar.size) {
            1 -> {
                val r = parcalar[0]
                when (r.length) {
                    1, 2 -> r.toInt() to 0
                    3 -> r.substring(0, 1).toInt() to r.substring(1).toInt()
                    4 -> r.substring(0, 2).toInt() to r.substring(2).toInt()
                    else -> return null
                }
            }
            2 -> {
                if (parcalar[0].length > 2 || parcalar[1].length > 2) return null
                parcalar[0].toInt() to parcalar[1].toInt()
            }
            else -> return null
        }
        if (sa !in 0..23 || dk !in 0..59) return null
        return saat(oturt((sa * 60 + dk).toFloat()))
    }

    /** Yazma alanının kabul ettiği karakterler; en çok 5 karakter ("14:30"). */
    fun yaziSuz(metin: String): String = metin.filter { it.isDigit() || it == ':' || it == '.' }.take(5)

    /** Aralıkta hangi uç değişti. */
    enum class Uc { BASLANGIC, BITIS }

    /**
     * Aralığın sırasını korur: bitiş başlangıçtan sonra olmalı. Başlangıç bitişi geçerse bitiş bir saat
     * sonraya itilir (en çok 23:45); bitiş başlangıcın önüne çekilirse başlangıç bir saat önceye iner. Uygun
     * yer kalmazsa (ör. başlangıç 23:45) öteki uç boşaltılır. Gece yarısını geçen aralık bu bileşenin işi değil.
     */
    fun aralikDuzelt(bas: LocalTime?, bit: LocalTime?, degisen: Uc): Pair<LocalTime?, LocalTime?> {
        if (bas == null || bit == null || bit.isAfter(bas)) return bas to bit
        return when (degisen) {
            Uc.BASLANGIC -> {
                val yeni = minOf(dakika(bas) + 60, EN_COK_DK)
                bas to (if (yeni > dakika(bas)) saat(yeni) else null)
            }
            Uc.BITIS -> {
                val yeni = maxOf(dakika(bit) - 60, EN_AZ_DK)
                (if (yeni < dakika(bit)) saat(yeni) else null) to bit
            }
        }
    }
}
