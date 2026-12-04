package dev.eren.ajanda.ekran.sahne.ezber

import dev.eren.ajanda.ezber.MaddeGrubu
import dev.eren.ajanda.gozlem.TurkceMetin
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/**
 * Ezber sayfasının kendi sözleri (EZBER.md §8). Maddelerin cümleleri, kanıt satırları ve "Unut"un sayılı cümleleri
 * motordan gelir ([dev.eren.ajanda.ezber.EzberSesi]); burada yalnız sayfanın düğmeleri, başlıkları ve durum notları var.
 * Hiçbiri kullanıcıyı nitelemez ve motorun söylediğinden fazlasını iddia etmez (`EzberMetniTest` yasak sözleri tarar).
 */
object EzberMetni {
    const val BASLIK = "Ezber"

    /** Sayfa başının sözü (EZBER.md §6.1); "Eren de okusun" gelene dek ikinci yarısı yok. */
    const val SAYFA_CUMLESI = "Suflörün senin hakkında öğrendikleri. Hepsi bu telefonda."
    const val HESAPLANIYOR = "Şimdi yeniden hesaplanıyor."

    const val OGRENDIKLERIM = "Öğrendiklerim"
    const val AYARLAR = "Ezberin ayarları"
    const val KAYNAKLAR = "Kaynaklar"
    const val EZBERI_SIL = "Ezberi sil"
    const val KULISE_DON = "Kulis'e dön"
    const val SUFLER_GRAVURU = "Suflör kutusu gravürü"

    // Madde eylemleri (EZBER.md §2.5)
    const val DOGRU = "Doğru"
    const val DOGRUYU_KALDIR = "Doğru işaretini kaldır"
    const val YANLIS = "Yanlış"
    const val DUZELT = "Düzelt"
    const val UNUT = "Unut"

    /** Arama sözcüğü taşıyan maddede sözcük yalnız istenince açılır (Kulis'teki "Aramaları göster" gibi). */
    const val SOZCUGU_GOSTER = "Sözcüğü göster"
    const val SOZCUGU_GIZLE = "Sözcüğü gizle"
    const val GERI_AL = "Geri al"
    const val GERI_GETIR = "Geri getir"
    const val GIZLE = "Gizle"
    const val AYRINTIYI_AC = "Ayrıntıyı aç"
    const val AYRINTIYI_KAPAT = "Ayrıntıyı kapat"
    const val DOGRU_DEDIN = "doğru dedin"
    const val ADINI_SEN_VERDIN = "Adını sen verdin."
    const val DAHA_AZ = "Daha az göster"

    // Durumlar (EZBER.md §8.8)
    const val SUFLOR_EZBERLIYOR = "Suflör ezberliyor."
    const val KAYNAK_YOK = "Kaynak açarsan ezberlemeye başlarım."
    const val BOS = "Şimdilik yazacak bir madde çıkmadı. Suflör her gün yeniden hesaplar."
    const val OKUNAMADI = "Ezber okunamadı."
    const val HESAPLANAMADI = "Ezber hesaplanamadı."
    const val YENIDEN_DENE = "Yeniden dene"
    const val SILINDI = "Ezber silindi. Kulis'in gözlemleri yerinde; suflör sonraki hesapta yeniden ezberlemeye başlar."

    // Pencereler
    const val VAZGEC = "Vazgeç"
    const val SIL = "Sil"
    const val GERI_ALINMAZ = "Bu geri alınamaz."
    const val UNUT_BASLIK = "Bu madde unutulsun mu?"
    const val SIL_BASLIK = "Ezber silinsin mi?"
    const val SIL_METNI = "Doğru ve yanlış işaretlerin, verdiğin adlar ve buradaki bütün maddeler silinir."
    const val SIL_KALANLAR =
        "Kulis'in gözlemleri silinmez: maddeler sonraki hesapta işaretsiz yeniden çıkabilir. Unuttuğun maddeler ve gizlediğin bölümler öyle kalır."
    const val EZBER_SILINDI = "Ezber silindi."
    const val DUZELT_BASLIK = "Adını düzelt"
    const val AD_TELEFONDA = "Verdiğin ad bu telefonda kalır."
    const val AD_ALANI = "Ad"
    const val KAYDET = "Kaydet"
    const val ESKI_ADINA_DON = "Eski adına dön"
    const val AD_DEGISTI = "Ad değişti."

    /** Çetelenin ekran okuyucu karşılığı: motorun kanıt satırı ("6 haftanın 5'inde · 3 Kasım'dan beri"). */
    fun cetele(dayanak: String): String = "Çetele: $dayanak"

    fun tumu(n: Int): String = "Tümü (${TurkceMetin.sayi(n)})"
    fun eskiler(n: Int): String = "Eskiler (${TurkceMetin.sayi(n)})"
    fun gizle(grup: MaddeGrubu): String = "“${grup.ad}” bölümünü gizle"
    fun grupGizlendi(grup: MaddeGrubu): String = "“${grup.ad}” bölümünü artık göstermeyeceğim."
    fun gizliBolumler(n: Int): String = "${TurkceMetin.sayi(n)} bölüm gizli."

    /** Öğreniyor kartının ikinci cümlesi. Söz vermez: 14 günden sonra motor eşiklere bakmaya başlar, madde çıkmayabilir. */
    fun ogreniyor(kalanGun: Int): String =
        "${TurkceMetin.sayi(kalanGun)} gün daha izledikten sonra ilk maddeleri aramaya başlayacak."

    /** "Son hesap: bugün 08:12", "dün 21:00", "3 Aralık 08:12". */
    fun sonHesap(hesap: ZonedDateTime, simdi: ZonedDateTime): String = "Son hesap: ${gunSozu(hesap.toLocalDate(), simdi.toLocalDate())} ${TurkceMetin.saatSoz(hesap.toLocalTime().withSecond(0).withNano(0))}"

    private fun gunSozu(t: LocalDate, bugun: LocalDate): String = when (ChronoUnit.DAYS.between(t, bugun)) {
        0L -> "bugün"
        1L -> "dün"
        else -> if (t.year == bugun.year) TurkceMetin.tarih(t) else "${TurkceMetin.tarih(t)} ${t.year}"
    }

    /**
     * Kulis kartının alt satırı (EZBER.md §8.1): "{n} öneri bekliyor · {m} yeni madde" (ekranda fişin adı "öneri").
     * "Yeni madde": son bakıştan sonra eşiği ilk geçmiş taze madde ([EzberKartOzeti.yeni]); ikisi de yoksa son bakışın günü.
     */
    fun kartSatiri(o: EzberKartOzeti, bugun: LocalDate): String = when {
        o.fis > 0 && o.yeni > 0 -> "${TurkceMetin.sayi(o.fis)} öneri bekliyor · ${TurkceMetin.sayi(o.yeni)} yeni madde"
        o.fis > 0 -> "${TurkceMetin.sayi(o.fis)} öneri bekliyor"
        o.yeni > 0 -> "${TurkceMetin.sayi(o.yeni)} yeni madde"
        o.sonBakis != null -> "Son bakış ${gunSozu(o.sonBakis, bugun)}"
        o.toplam > 0 -> "${TurkceMetin.sayi(o.toplam)} madde"
        o.ogrenilenGun != null -> "Öğreniyor · ${TurkceMetin.sayi(o.ogrenilenGun)} gün gözlendi"
        else -> "Henüz madde yok"
    }

    /** Sayfadaki bütün sabit sözler (yasak söz testi için). */
    val SABITLER: List<String> = listOf(
        BASLIK, SAYFA_CUMLESI, HESAPLANIYOR, OGRENDIKLERIM, AYARLAR, KAYNAKLAR, EZBERI_SIL, KULISE_DON, SUFLER_GRAVURU,
        DOGRU, DOGRUYU_KALDIR, YANLIS, DUZELT, UNUT, GERI_AL, GERI_GETIR, GIZLE, AYRINTIYI_AC, AYRINTIYI_KAPAT, DOGRU_DEDIN,
        ADINI_SEN_VERDIN, DAHA_AZ, SUFLOR_EZBERLIYOR, KAYNAK_YOK, BOS, OKUNAMADI, HESAPLANAMADI, YENIDEN_DENE, SILINDI,
        VAZGEC, SIL, GERI_ALINMAZ, UNUT_BASLIK, SIL_BASLIK, SIL_METNI, SIL_KALANLAR, EZBER_SILINDI, DUZELT_BASLIK,
        AD_TELEFONDA, AD_ALANI, KAYDET, ESKI_ADINA_DON, AD_DEGISTI,
    )
}
