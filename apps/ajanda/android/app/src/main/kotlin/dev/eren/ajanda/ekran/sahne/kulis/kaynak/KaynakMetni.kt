package dev.eren.ajanda.ekran.sahne.kulis.kaynak

import dev.eren.ajanda.ekran.sahne.kulis.KulisMetin
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.TurkceMetin
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Kulisin kaynakları bölümünün metinleri (KULIS.md §5.11, §10.1 ses: ikinci tekil, yargısız, sebep iddiası yok).
 * Başlık, kaynak adları ve düğmeler [KulisMetin]'den (§10.9); buradakiler satırların açıklama ve durum cümleleri.
 */
object KaynakMetni {
    const val AJANDA_ACIKLAMASI = "Planlanan saat, biten an, ertelemeler."
    const val KULLANIM_ACIKLAMASI = "Hangi uygulamada ne kadar kaldığın, ekranın açılıp kapanması."
    const val ADIM_ACIKLAMASI = "Telefonun adım sayacı. Konum kullanılmaz."
    const val SARJ_ACIKLAMASI = "Telefonu ne zaman şarja taktığın; uyku tahminine yardım eder."

    /** Adım izni reddedildi (§5.11). */
    const val REDDEDILDI = "İzin verilmedi. Ayarlardan açabilirsin."

    /**
     * Kullanım erişimi sistem ayarıdır (çalışma anı penceresi yok); bazı telefonlarda sayfa bir uygulama listesi
     * olarak açılır. Kullanıcı orada ne yapacağını ve sonra nereye döneceğini bilsin.
     */
    const val KULLANIM_YOLU = "Açılan sayfada Ajanda'ya kullanım erişimi ver, sonra buraya dön."

    /** Onay penceresindeki silinecekler dökümü: kullanıcı neyin gideceğini görsün. */
    const val SILINECEKLER =
        "Silinecekler: telefon kullanımı, adım ve şarj kayıtları, işlerin bitiş izi, rekor damgaları ve gizlediğin not türleri."

    const val KAPALI = "Kapalı; yeni bir şey toplanmıyor. Toplanmış olan, sen silene dek durur."
    const val HENUZ_YOK = "Henüz bir şey toplanmadı."

    const val GERI_AL = "İzni Ayarlar'dan geri al"
    const val ACILDI = "açıldı"
    const val ACIK = "açık"
    const val KAPALI_DURUM = "kapalı"

    const val SIL_ONAYI_BASLIK = "Kulisin topladığı geçmiş silinsin mi?"
    const val GERI_ALINMAZ = "Silinen geçmiş geri gelmez."
    const val SILINDI = "Kulis geçmişi silindi. Açık kaynaklar bundan sonrasını yeniden toplar."
    const val SILINEMEDI = "Geçmiş silinemedi. Yeniden deneyebilirsin."
    const val AYAR_ACILAMADI = "Ayar ekranı açılamadı."

    fun ad(k: Kaynak): String = when (k) {
        Kaynak.AJANDA -> KulisMetin.AJANDA_KAYITLARI
        Kaynak.EKRAN -> KulisMetin.TELEFON_KULLANIMI
        Kaynak.ADIM -> KulisMetin.ADIMLAR
        Kaynak.SARJ -> KulisMetin.SARJ
    }

    fun aciklama(k: Kaynak): String = when (k) {
        Kaynak.AJANDA -> AJANDA_ACIKLAMASI
        Kaynak.EKRAN -> KULLANIM_ACIKLAMASI
        Kaynak.ADIM -> ADIM_ACIKLAMASI
        Kaynak.SARJ -> SARJ_ACIKLAMASI
    }

    fun cihazdaYok(k: Kaynak): String = when (k) {
        Kaynak.ADIM -> "Bu telefonda adım sayacı yok."
        Kaynak.EKRAN -> "Bu telefon kullanım verisini vermiyor."
        Kaynak.SARJ -> "Bu telefon şarj bilgisini vermiyor."
        Kaynak.AJANDA -> "Ajanda kayıtları şu an okunamıyor."
    }

    /**
     * Kaynağın ne zamandan beri toplandığı: "Bugün toplanmaya başladı.", "Dünden beri toplanıyor.", "Üç gündür
     * toplanıyor." (2–13 gün; 1–9 yazıyla, §10.1), "12 Kasım'dan beri toplanıyor." (14 gün ve üstü; başka yıldaysa
     * "3 Aralık 2025'ten"). Saat geri gittiyse (ilk veri gelecekte) bugün sayılır.
     */
    fun nedenBeri(ilk: LocalDate, bugun: LocalDate): String {
        val gun = ChronoUnit.DAYS.between(ilk, bugun).coerceAtLeast(0)
        return when {
            gun == 0L -> "Bugün toplanmaya başladı."
            gun == 1L -> "Dünden beri toplanıyor."
            gun < 14 -> TurkceMetin.buyukBasla("${KulisMetin.sayiYaziyla(gun.toInt())} gündür toplanıyor.")
            ilk.year == bugun.year -> "${TurkceMetin.tarih(ilk)}'${ayrilma(AYLAR[ilk.monthValue - 1])} beri toplanıyor."
            else -> "${TurkceMetin.tarih(ilk)} ${ilk.year}'${ayrilma(TurkceMetin.sonSozcuk(ilk.year.toLong()))} beri toplanıyor."
        }
    }

    private val AYLAR = arrayOf("Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran", "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık")

    /**
     * Ayrılma eki, sözcüğün okunuşuna göre: son ünlü kalınsa "-dan", inceyse "-den"; sert ünsüzle bitiyorsa d → t
     * ("Mart'tan", "Eylül'den", "Kasım'dan", "beş" → "'ten").
     */
    internal fun ayrilma(sozcuk: String): String {
        val s = sozcuk.lowercase(java.util.Locale.forLanguageTag("tr"))
        val unlu = s.lastOrNull { it in "aıoueiöü" } ?: 'e'
        val kalin = unlu in "aıou"
        val sert = s.lastOrNull()?.let { it in "fstkçşhp" } ?: false
        return (if (sert) "t" else "d") + (if (kalin) "an" else "en")
    }
}
