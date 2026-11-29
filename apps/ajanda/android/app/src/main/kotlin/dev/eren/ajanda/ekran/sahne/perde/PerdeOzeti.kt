package dev.eren.ajanda.ekran.sahne.perde

import androidx.compose.runtime.Immutable
import dev.eren.ajanda.ekran.sahne.tema.LevhaRengi
import dev.eren.ajanda.ekran.sahne.veri.BugunKaydi
import dev.eren.ajanda.ekran.sahne.veri.BugunModeli
import dev.eren.ajanda.ekran.sahne.veri.LevhaHali
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.IsoFields

/**
 * Perde (gün kapanışı) için Bugün modelinden okunan salt görüntüleme özeti. Saf: saat dışarıdan gelir, hiçbir kayıt
 * değişmez. Kayıt başlıkları kullanıcı verisidir; olduğu gibi taşınır, yorumlanmaz.
 *
 * Ne sayılır:
 * - [oyuncular]: bugün tamamlanan işler (iptal edilenler sahneye çıkmaz; iptal bir başarı da başarısızlık da değil).
 * - [emanetler]: bugünün hâlâ açık, tamamlanabilir işleri ("yarına emanet"). Notlar iş değildir, sayılmaz. Önceki
 *   günlerden kalanlar da sayılmaz: kapanış bugünü kapatır, eski borcu hatırlatmaz (Bugün ekranı onları zaten gösterir).
 * - [yarin]: yarının açık işleri (yaklaşanlardaki yarın grubu), "yarının afişi".
 * - [fonNo]: sahnenin arkasına asılan fon perdesi, o haftanın gravürü ([haftaninGravuru]).
 */
@Immutable
data class PerdeOzeti(
    val tur: PerdeTuru,
    val tarih: String,
    val baslik: String,
    val alt: String,
    val oyuncular: List<Oyuncu>,
    val emanetler: List<Oyuncu>,
    val yarin: List<Oyuncu>,
    /** Perde inince söylenen söz; saate göre ("İyi akşamlar.", "İyi geceler."). */
    val kapanis: String,
    val kapanisAlt: String,
    /** Sahnenin fon perdesi: haftanın gri gravürü (`kulis_kapak_<no>`; KULIS.md §11, §14.3). */
    val fonNo: Int,
) {
    val dizilis: Dizilis get() = Dizilis.kur(oyuncular.size)

    /** Sahneye çıkanlar: önce ön sıra, sonra arka sıra ([Dizilis]). Gerisi "+N" rozetidir. */
    val sahnedekiler: List<Oyuncu> get() = oyuncular.take(dizilis.on + dizilis.arka)

    /** Alkış (dokununca selam ve çiçek) yalnız sahnede biri varsa. */
    val alkislanir: Boolean get() = oyuncular.isNotEmpty()

    /** Programdaki kadro satırları: [KADRO_SINIRI]'nı aşarsa ilk SINIR − 1 satır ve "ve N iş daha". */
    val kadro: List<Oyuncu> get() = if (oyuncular.size > KADRO_SINIRI) oyuncular.take(KADRO_SINIRI - 1) else oyuncular
    val kadroFazlasi: Int get() = oyuncular.size - kadro.size

    /** "Market alışverişi, Kargo teslimi ve 2 iş daha" (emanet yoksa `null`). */
    val emanetMetni: String? get() = emanetler.takeIf { it.isNotEmpty() }?.let { adListesi(it.map(Oyuncu::baslik)) }

    /** "Kitap iadesi · 11:00 ve 2 iş daha" (yarın boşsa `null`). */
    val yarinMetni: String? get() = yarin.firstOrNull()?.let { ilk ->
        val bas = listOfNotNull(ilk.baslik, ilk.zaman).joinToString(" · ")
        if (yarin.size > 1) "$bas ve ${yarin.size - 1} iş daha" else bas
    }

    /** Sahnenin TalkBack okunuşu (sahne çizimi süs değil, anlam taşır). */
    val sahneOkunusu: String get() = if (oyuncular.isEmpty()) {
        "Sahne boş; ortada tek bir lamba yanıyor."
    } else {
        "Sahnede bugün biten işler selam veriyor: ${adListesi(oyuncular.map(Oyuncu::baslik), sinir = oyuncular.size)}."
    }

    /** Bütün özetin tek cümlelik okunuşu (bildirim ya da paylaşılmayan iç kullanım için; hiçbir yere gönderilmez). */
    val okunus: String get() = buildString {
        append(baslik).append(' ').append(alt)
        if (oyuncular.isNotEmpty()) append(" Bitenler: ").append(adListesi(oyuncular.map(Oyuncu::baslik), sinir = oyuncular.size)).append('.')
        emanetMetni?.let { append(" Yarına emanet: ").append(it).append('.') }
        yarinMetni?.let { append(" Yarının afişi: ").append(it).append('.') }
    }

    companion object {
        const val KADRO_SINIRI = 6
        const val AD_SINIRI = 3

        /** Bugün modelinden ve şimdiki saatten özet (saf, belirlenimli). */
        fun kur(model: BugunModeli, saat: LocalTime): PerdeOzeti {
            val oyuncular = model.bitenler.filter { it.hal == LevhaHali.BITTI && !it.iptal }.map { it.oyuncu() }
            val emanetler = model.acikler.filter { it.hal == LevhaHali.ACIK && it.tamamlanabilir }.map { it.oyuncu() }
            val yarinAnahtari = model.bugun.plusDays(1).toString()
            val yarin = model.yaklasanlar.firstOrNull { it.anahtar == yarinAnahtari }?.kayitlar.orEmpty()
                .filter { it.hal == LevhaHali.ACIK }.map { it.oyuncu() }
            val b = oyuncular.size
            val e = emanetler.size
            val tur = when {
                b > 0 && e == 0 -> PerdeTuru.HEPSI_BITTI
                b > 0 -> PerdeTuru.DOLU
                e > 0 -> PerdeTuru.SAKIN
                else -> PerdeTuru.BOS
            }
            val (baslik, alt) = when (tur) {
                PerdeTuru.HEPSI_BITTI -> "Bugün $b iş bitti." to "Yarına bir şey kalmadı. Alkış senin."
                PerdeTuru.DOLU -> "Bugün $b iş bitti." to "$e iş yarına emanet; acelesi yok."
                PerdeTuru.SAKIN -> "Bugün sahne sakindi." to "Bazı günler böyle geçer. Yarın yeni bir perde açılır."
                PerdeTuru.BOS -> "Bugün sahne boştu." to "Dinlenmek de oyunun parçası."
            }
            return PerdeOzeti(
                tur = tur,
                tarih = model.tarih,
                baslik = baslik,
                alt = alt,
                oyuncular = oyuncular,
                emanetler = emanetler,
                yarin = yarin,
                kapanis = kapanisSozu(saat),
                kapanisAlt = KAPANIS_ALT,
                fonNo = haftaninGravuru(model.bugun),
            )
        }

        /** "A", "A ve B", "A, B ve C", "A, B, C ve 4 iş daha". */
        fun adListesi(adlar: List<String>, sinir: Int = AD_SINIRI): String {
            val gosterilen = if (adlar.size > sinir) adlar.take(sinir) else adlar
            val fazla = adlar.size - gosterilen.size
            val parcalar = if (fazla > 0) gosterilen + "$fazla iş daha" else gosterilen
            return when (parcalar.size) {
                0 -> ""
                1 -> parcalar[0]
                else -> parcalar.dropLast(1).joinToString(", ") + " ve " + parcalar.last()
            }
        }

        /** Perde inince söylenen söz: akşamdan önce kapatılan gün de güzel bir sözle kapanır. */
        fun kapanisSozu(saat: LocalTime): String = when (saat.hour) {
            in 5..16 -> "Günün kalanı senin."
            in 17..20 -> "İyi akşamlar."
            else -> "İyi geceler."
        }

        const val KAPANIS_ALT = "Lamba yanık; sahne yarına hazır."

        /**
         * Haftanın gravürü: Kulis'in haftalık afişiyle aynı kural (ISO hafta numarası mod 7 + 1; KULIS.md §11). Perde'nin
         * fonu mürekkebe çekilip karartıldığı için yalnız gri gravürler ([GRI_GRAVURLER]) asılır; afişin renkli olduğu
         * haftada (G1, G5, G6) komşu gri gravür. Hafta boyunca aynı fon, pazartesi yenisi.
         */
        fun haftaninGravuru(gun: LocalDate): Int = when (val afis = gun.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) % 7 + 1) {
            1 -> 2
            5 -> 4
            6 -> 7
            else -> afis
        }

        /** Gri (tek kanallı) gravürler: G2 *On Stage III*, G3 *On Stage I*, G4 *In the Opera Box*, G7 *Taking a Bow*. */
        val GRI_GRAVURLER = listOf(2, 3, 4, 7)
    }
}

/** Kapanışın dört hâli: hepsi bitti, bir kısmı bitti, hiçbiri bitmedi (ama iş vardı), boş gün. */
enum class PerdeTuru { HEPSI_BITTI, DOLU, SAKIN, BOS }

/** Sahneye çıkan (ya da emanet edilen) kayıt: Bugün levhasıyla aynı çizim ve renk. */
@Immutable
data class Oyuncu(val anahtar: String, val baslik: String, val zaman: String?, val cizim: String?, val renk: LevhaRengi)

private fun BugunKaydi.oyuncu() = Oyuncu(anahtar, baslik, zaman, cizim, renk)

/**
 * Selamdaki dizilis: dört kişiye kadar tek sıra; daha kalabalıkta arkada daha küçük ikinci sıra (ön sıra arka
 * sıradan bir fazla ya da eşit, arka sıradakiler ön sıranın aralarında durur). Sahnede en çok [EN_COK] kişi;
 * gerisi arka sıranın ucunda "+N" rozeti.
 */
@Immutable
data class Dizilis(val on: Int, val arka: Int, val fazla: Int) {
    companion object {
        const val TEK_SIRA = 4
        const val EN_COK = 7

        fun kur(n: Int): Dizilis = when {
            n <= 0 -> Dizilis(0, 0, 0)
            n <= TEK_SIRA -> Dizilis(n, 0, 0)
            n <= EN_COK -> ((n + 1) / 2).let { Dizilis(it, n - it, 0) }
            else -> Dizilis(TEK_SIRA, EN_COK - TEK_SIRA, n - EN_COK)
        }
    }
}

/** Perde açılabilir mi: akşam [AKSAM_SAATI]'nden sonra ve günün verisi okunmuşsa. Ekrana bağlayan bunu sorar. */
fun perdeAcilabilir(model: BugunModeli, saat: LocalTime): Boolean =
    model.yuklendi && !model.gunOkunamadi && perdeVakti(saat)

/** Akşam mı ([AKSAM_SAATI] – 23:59). Gece yarısından sonra gün değişmiştir; kapanacak gün yeni gündür, perde önerilmez. */
fun perdeVakti(saat: LocalTime): Boolean = saat.hour >= AKSAM_SAATI

const val AKSAM_SAATI = 19
