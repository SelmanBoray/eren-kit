package dev.eren.ajanda.ekran.sahne.spot

import androidx.compose.runtime.Immutable
import dev.eren.ajanda.cekirdek.AjandaKaydi
import dev.eren.ajanda.cekirdek.AjandaZamani
import dev.eren.ajanda.cekirdek.KayitDurumu
import dev.eren.ajanda.cekirdek.KayitGovdesi
import dev.eren.ajanda.cekirdek.KayitTuru
import dev.eren.ajanda.cekirdek.TakvimOgesi
import dev.eren.ajanda.ekran.sahne.tema.LevhaRengi
import dev.eren.ajanda.ekran.sahne.veri.Gorunus
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Spot: Tarihsizler yığınından tek bir işi sahnenin ışığı altına çıkaran öneri. Kullanıcı "Bugüne al" derse iş bugüne
 * alınır (yalnız v2 zamanı yazılır), "Başkası" derse ışık başka bir işe döner. Geçme hakkı sınırlıdır ([PAS_HAKKI]):
 * amaç seçim yorgunluğunu almaktır, yığında sonsuz gezinmek değil. Hak bitince ışık suçlamadan dinlenir.
 *
 * Bu dosya saf veridir (Android'siz sınanır): aday, seçici, uygunluk kuralı, boş an hesabı ve metinler.
 */

/** Bir turdaki geçme hakkı. Dört öneri: ilki ve üç "Başkası". */
const val PAS_HAKKI = 3

/**
 * Işığın altına çıkabilecek bir iş. [gorulen] kullanıcının gördüğü v2 gövdesidir: kabulde kaydın şimdiki gövdesiyle
 * karşılaştırılır; farklıysa yazılmaz (kullanıcı görmediği bir hâle "evet" demiş olmasın).
 */
@Immutable
data class SpotAdayi(
    val kayitId: String,
    val baslik: String,
    /** Belirsiz zamanın sözü (tırnaklı) ya da açıklamanın ilk satırı; yoksa `null`. */
    val alt: String?,
    val cizim: String,
    val renk: LevhaRengi,
    /** Yığına girdiği günden bu yana geçen gün (cihaz diliminde; en az 0). */
    val bekledigiGun: Int,
    val gorulen: KayitGovdesi,
) {
    companion object {
        /** Kayıttan aday (uygunluğa bakmaz: [SpotKurali.uygunMu]). */
        fun kayittan(k: AjandaKaydi, bugun: LocalDate, dilim: ZoneId): SpotAdayi {
            val cizim = Gorunus.cizim(k.v3.simge, k.baslik)
            val eklendigi = Instant.ofEpochMilli(k.olusturmaMs).atZone(dilim).toLocalDate()
            return SpotAdayi(
                kayitId = k.kayitId,
                baslik = k.baslik,
                alt = (k.zaman as? AjandaZamani.Belirsiz)?.let { "“${it.ifade}”" } ?: ilkSatir(k.aciklama),
                cizim = cizim,
                renk = Gorunus.renkAnahtardan(cizim),
                bekledigiGun = ChronoUnit.DAYS.between(eklendigi, bugun).toInt().coerceAtLeast(0),
                gorulen = SpotKurali.govde(k),
            )
        }

        private fun ilkSatir(s: String?): String? =
            s?.lineSequence()?.firstOrNull { it.isNotBlank() }?.trim()?.let { if (it.length > 80) it.take(79) + "…" else it }
    }
}

/**
 * Hangi iş ışığa çıkar. Dışarıdan verilebilir (testte belirlenimci seçici; üretimde [AgirlikliSecici]).
 * [adaylar] boş değildir ve geçilenler zaten çıkarılmıştır.
 */
fun interface SpotSecici {
    fun sec(adaylar: List<SpotAdayi>): SpotAdayi
}

/**
 * Ağırlıklı rastgele seçim: uzun bekleyen işin şansı büyür (`1 + √gün`), ama yeni iş de çıkabilir. Yığının dibi
 * böylece yavaş yavaş erir; her seferinde en eskiyi göstermek tekdüze ve suçlayıcı olurdu. [rastgele] tohumla
 * verilirse sıra tekrarlanır.
 */
class AgirlikliSecici(private val rastgele: Random) : SpotSecici {
    override fun sec(adaylar: List<SpotAdayi>): SpotAdayi {
        require(adaylar.isNotEmpty())
        val agirliklar = adaylar.map(::agirlik)
        var r = rastgele.nextDouble() * agirliklar.sum()
        for (i in adaylar.indices) {
            r -= agirliklar[i]
            if (r < 0) return adaylar[i]
        }
        return adaylar.last()
    }

    companion object {
        fun agirlik(a: SpotAdayi): Double = 1.0 + sqrt(a.bekledigiGun.coerceAtLeast(0).toDouble())
    }
}

/** Kaydın ışığa uygunluğu ve seçimden sonra ne olduğu (saf). */
object SpotKurali {
    /** Açık, onaylı (taslak değil), tamamlanabilir (not değil), tekrarsız ve tarihsiz (zaman yok ya da belirsiz) iş. */
    fun uygunMu(k: AjandaKaydi): Boolean =
        !k.silindi && k.durum == KayitDurumu.ACIK && !k.taslak && k.tur != KayitTuru.NOT && k.tekrar == null && tarihsiz(k.zaman)

    fun tarihsiz(z: AjandaZamani?): Boolean = z == null || z is AjandaZamani.Belirsiz

    /** Kaydın v2 gövdesi (kullanıcının gördüğü içerik). */
    fun govde(k: AjandaKaydi) = KayitGovdesi(k.tur, k.baslik, k.aciklama, k.zaman, k.hatirlatmalar, k.tekrar)

    /** Seçilmiş işin şimdiki hâli. */
    enum class Durum { UYGUN, DEGISTI, GITTI, BITTI, TARIHLENDI, UYGUN_DEGIL }

    /** [k]: kaydın şimdiki hâli (`null`: yok); [gorulen]: ışıkta gösterilen gövde. */
    fun durum(k: AjandaKaydi?, gorulen: KayitGovdesi): Durum = when {
        k == null || k.silindi -> Durum.GITTI
        k.durum != KayitDurumu.ACIK -> Durum.BITTI
        !tarihsiz(k.zaman) -> Durum.TARIHLENDI
        !uygunMu(k) -> Durum.UYGUN_DEGIL
        govde(k) != gorulen -> Durum.DEGISTI
        else -> Durum.UYGUN
    }
}

/** Bugünkü boş an: sıradaki saatli işe kalan süre. */
sealed interface BosAn {
    /** [dakika]: sıradaki saatli işe kalan; `null` ise bugün başka saatli iş yok. */
    data class Var(val dakika: Int?) : BosAn

    /** Bir iş sürüyor ya da sıradaki çok yakın ([BosAnHesabi.ESIK_DK]): ışık kendiliğinden yanmaz. */
    data object Dolu : BosAn
}

/** Takvim gününün öğelerinden boş an (saf). Yalnız bugün başlayan, açık, saatli öğeler sayılır. */
object BosAnHesabi {
    /** Bundan kısa boşlukta ışık kendiliğinden yanmaz (çağrılınca yine yanar). */
    const val ESIK_DK = 20

    fun hesapla(ogeler: List<TakvimOgesi>, bugun: LocalDate, simdi: LocalTime): BosAn {
        val gun = bugun.toString()
        var siradaki: LocalTime? = null
        for (o in ogeler) {
            if (o.durum != KayitDurumu.ACIK || o.ilkGun != gun) continue
            val bas = o.saat?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: continue
            // Bitiş yalnız aynı günde biliniyorsa; gün aşan saatli öğe başladıysa gün boyu sürer.
            val bitis = when {
                o.sonGun != gun -> LocalTime.MAX
                else -> o.bitisSaati?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: bas
            }
            if (!bas.isAfter(simdi) && simdi.isBefore(bitis)) return BosAn.Dolu
            if (bas.isAfter(simdi) && (siradaki == null || bas.isBefore(siradaki))) siradaki = bas
        }
        val s = siradaki ?: return BosAn.Var(null)
        val dk = ChronoUnit.MINUTES.between(simdi, s).toInt()
        return if (dk < ESIK_DK) BosAn.Dolu else BosAn.Var(dk)
    }
}

/** Spot'un ekranda neyi gösterdiği. */
sealed interface SpotModeli {
    /**
     * Kart kullanıcının elinde: bir kabulün sonucu ya da ardından gelen (geri almanın onayı, oradan sürdürülen tur).
     * Bugün böyle bir kartı kendiliğinden yanma koşulu (gündüz, yoğun olmayan gün) yokken de gösterir: kullanıcı
     * bastığı düğmenin sonucunu görür. Işık kapanana ya da gün değişene dek sürer; değeri [SpotDeposu] verir.
     */
    val sabit: Boolean

    /** Hiçbir şey çizilmez. */
    data class Gizli(val neden: Neden) : SpotModeli {
        override val sabit: Boolean get() = false
    }

    enum class Neden { UYANMADI, BOS_YIGIN, DOLU_AN, KAPATILDI }

    /** Işık bir işin üstünde. [tur]: bu turdaki kaçıncı öneri (0'dan). */
    @Immutable
    data class Isikta(
        val aday: SpotAdayi,
        val tur: Int,
        val kalanPas: Int,
        val pasHakki: Int,
        /** Geçince ışığın dönebileceği başka iş var. */
        val baskasiVar: Boolean,
        val bosAn: BosAn?,
        /** Kısa bilgi: "önceki iş bu arada bitmiş" gibi; [notHata] ise yazma hatası. */
        val not: String? = null,
        val notHata: Boolean = false,
        /** Kabul yazılıyor: düğmeler kilitli. */
        val isleniyor: Boolean = false,
        override val sabit: Boolean = false,
    ) : SpotModeli {
        /** Bu son öneri mi (geçmek ışığı dinlendirir). */
        val sonOneri: Boolean get() = kalanPas <= 0 || !baskasiVar
        val soru: String get() = SpotMetinleri.soru(tur, sonOneri)
        val gecmeMetni: String get() = if (sonOneri) SpotMetinleri.SIMDI_DEGIL else SpotMetinleri.BASKASI
    }

    /** İş bugüne alındı. [kalanYigin]: yığında kalan uygun iş. */
    @Immutable
    data class Alindi(
        val aday: SpotAdayi,
        val kalanYigin: Int,
        val geriAlinabilir: Boolean = true,
        val not: String? = null,
        val isleniyor: Boolean = false,
    ) : SpotModeli {
        override val sabit: Boolean get() = true
        val metin: String get() = SpotMetinleri.alindi(aday.baslik, kalanYigin)
    }

    /** Işık dinleniyor (hak bitti ya da başka iş yok). */
    data class Dinleniyor(val metin: String, override val sabit: Boolean = false) : SpotModeli
}

/** Kullanıcıya görünen metinler (tek yer; ton: oyunbaz, suçlamasız). */
object SpotMetinleri {
    /** Kartın el yazısı etiketi (KULIS.md §14, 4. dokunuş): küçük harf, olduğu gibi yazılır ve okunur. */
    const val ETIKET = "spot sende"
    const val BUGUNE_AL = "Bugüne al"
    const val BASKASI = "Başkası"
    const val SIMDI_DEGIL = "Şimdi değil"
    const val GERI_AL = "Geri al"
    const val BUGUNDE_GOR = "Bugün’de gör"
    const val BIR_TUR_DAHA = "Bir tur daha"
    const val KAPAT = "Spotu kapat"
    const val ALINDI_BASLIK = "Sahne senin."
    const val DINLENIYOR_BASLIK = "Işık dinleniyor."
    const val CAGIR = "Spot ışığı"

    const val HAK_BITTI = "Bugün hiçbiri sahnelik değilmiş; olur. Yığın bir yere kaçmıyor."
    const val BASKA_YOK = "Şimdilik bu kadar. Yığın bir yere kaçmıyor."
    const val DEGISTI = "Bu iş bu arada değişti; yeni hâline bir bak."
    const val GERI_ALINDI = "Geri alındı; iş yığına döndü."
    const val GERI_ALINAMADI = "Kayıt bu arada değişti; geri alınmadı."

    /** Öneri sırasına göre soru. İlki hep aynı; son öneri kendini belli eder. */
    fun soru(tur: Int, son: Boolean): String = when {
        tur == 0 -> "Şimdi şunu yapsan?"
        son -> "Son ışık: bu olsun mu?"
        tur == 1 -> "Peki, buna ne dersin?"
        else -> "Ya bu?"
    }

    /** Işığın kendiliğinden döndüğü durumda neden (seçilen iş bu arada değişti). */
    fun dondu(d: SpotKurali.Durum): String = when (d) {
        SpotKurali.Durum.GITTI -> "Önceki iş bu arada silinmiş."
        SpotKurali.Durum.BITTI -> "Önceki iş bu arada bitmiş."
        SpotKurali.Durum.TARIHLENDI -> "Önceki işe bu arada bir tarih verilmiş."
        else -> "Önceki iş artık yığında değil."
    }

    fun bekleme(gun: Int): String = when {
        gun <= 0 -> "Bugün eklendi"
        gun == 1 -> "Dünden beri sırada"
        gun < 14 -> "$gun gündür sırasını bekliyor"
        gun < 60 -> "${gun / 7} haftadır sırasını bekliyor"
        gun < 730 -> "${gun / 30} aydır sırasını bekliyor"
        else -> "${gun / 365} yıldır sırasını bekliyor"
    }

    fun bosAn(b: BosAn?): String? = when (b) {
        null, BosAn.Dolu -> null
        is BosAn.Var -> b.dakika?.let { "Boş bir anın var: sıradaki işine ${sure(it)} var." } ?: "Bugün başka saatli işin yok."
    }

    /** "50 dakika", "2 saat", "1 saat 20 dakika" (5 dakikaya yuvarlanır). */
    fun sure(dk: Int): String {
        if (dk < 60) return "$dk dakika"
        val y = ((dk + 2) / 5) * 5
        val s = y / 60
        val d = y % 60
        return if (d == 0) "$s saat" else "$s saat $d dakika"
    }

    fun alindi(baslik: String, kalanYigin: Int): String {
        val b = if (baslik.length > 48) baslik.take(47).trimEnd() + "…" else baslik
        return "“$b” bugüne alındı." + if (kalanYigin == 0) " Yığın bomboş; alkışlar senin." else ""
    }

    /** TalkBack: geçme düğmesinin durumu. */
    fun hak(kalan: Int): String = if (kalan <= 0) "geçme hakkı kalmadı" else "$kalan geçme hakkı kaldı"
}
