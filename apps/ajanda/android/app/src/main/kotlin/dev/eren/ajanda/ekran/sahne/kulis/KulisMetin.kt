package dev.eren.ajanda.ekran.sahne.kulis

import dev.eren.ajanda.gozlem.RekorTuru
import dev.eren.ajanda.gozlem.TurkceMetin
import java.time.LocalDate
import java.time.LocalTime

/**
 * Kulis'in arayüz metinleri (KULIS.md §10.9 tam liste, §5.2, §6) ve motorda olmayan Türkçe yardımcılar (§10.7:
 * yazıyla sayı, iyelik, insan diliyle süre). Saat, ek, sayı biçimi ve anlatı motordadır ([TurkceMetin],
 * [dev.eren.ajanda.gozlem.GunAnlatisi]); burada yeniden yazılmaz. Saf; birim testli.
 *
 * Ses (§10.1): suflör; ikinci tekil kişi, yargısız, sebep iddiasız. Hata metinleri özür dilemez.
 */
object KulisMetin {
    // ---- §10.9 arayüz metinleri ----------------------------------------------------------------------------------
    const val KULIS = "Kulis"
    const val KAPAT = "Kapat"
    const val KAYNAKLAR = "Kaynaklar"
    const val BUGUN = "Bugün"
    const val DUN = "Dün"
    const val GUN_DOKUMUNU_OKU = "Gün dökümünü oku"
    const val GUN_DOKUMU = "Gün dökümü"
    const val PLAN_VE_GERCEK = "Plan ve gerçek"
    const val KADRO = "Kadro"

    /** Kadro vurgusunun pusulası (halka ekranda değilken). */
    const val HALKAYA_GIT = "Halkada görmek için dokun"
    fun halkadaYalniz(uygulama: String): String = "Halkada yalnız $uygulama"
    const val SUFLORUN_NOTLARI = "Suflörün notları"
    const val REKORLAR_VE_SERILER = "Rekorlar ve seriler"
    const val HAFTANIN_AFISI = "Haftanın afişi"
    const val BU_HAFTANIN_OYUNU = "Bu haftanın oyunu"
    const val KULIS_TIYATROSU_SUNAR = "Kulis Tiyatrosu sunar"
    const val BASROLLERDE = "Başrollerde"
    const val KADRODA = "Kadroda"
    const val BU_HAFTA = "Bu hafta"
    const val KULISIN_KAYNAKLARI = "Kulisin kaynakları"
    const val AJANDA_KAYITLARI = "Ajanda kayıtları"
    const val TELEFON_KULLANIMI = "Telefon kullanımı"
    const val ADIMLAR = "Adımlar"
    const val SARJ = "Şarj"
    const val CALAN_MEDYA = "Çalan medya"
    const val REPERTUVAR = "Repertuvar"
    const val HER_ZAMAN_ACIK = "her zaman açık"
    const val AYARLARDAN_IZIN_VER = "Ayarlardan izin ver"
    const val IZIN_VER = "İzin ver"
    const val AYARLARI_AC = "Ayarları aç"
    const val YENIDEN_DENE = "Yeniden dene"
    const val KULIS_GECMISINI_SIL = "Kulis geçmişini sil"
    const val SIL = "Sil"
    const val VAZGEC = "Vazgeç"
    const val KULISE_GEC = "Kulise geç"
    const val BIRAK_KULISE_GEC = "Bırak, kulise geç"
    const val HALKA_IPUCU = "Halkada parmağını gezdir; gün geri sarılsın."
    const val DEFTER_ACILIYOR = "Defter açılıyor…"
    const val SUFLOR_EZBERLIYOR = "Suflör ezberliyor."
    const val IZIN_YOK = "izin yok"
    const val NOT_GIZLENDI = "Bu tür notu artık göstermeyeceğim."
    const val GERI_AL = "Geri al"

    fun hepsiniGoster(n: Int) = "Hepsini göster ($n)"

    // ---- Baş (§5.2) ve durumlar (§6) -----------------------------------------------------------------------------
    const val GUN_SURUYOR = "Gün sürüyor; defter akşama kadar yazılmaya devam ediyor."

    /**
     * Başlığın altındaki "gün sürüyor" notu (§5.2). Motorun başlığı günün sürdüğünü zaten söylüyorsa ("Perşembe henüz
     * sürüyor.", "Plan şimdilik tutuyor.") not onu yinelemez, yalnız defteri söyler.
     */
    fun gunSuruyorNotu(baslik: String): String =
        if (baslik.endsWith("henüz sürüyor.") || "şimdilik" in baslik) "Defter akşama kadar yazılmaya devam ediyor." else GUN_SURUYOR

    /** Motorun "plan tuttu" başlıkları (§10.2; gün sürerken "şimdilik"): kenar notu aynı şeyi yinelemez. */
    val PLAN_TUTTU_BASLIKLARI = setOf("Plan tuttu.", "Plan şimdilik tutuyor.")

    /** "Gün sürüyor" notunun gösterildiği son saat (hariç): 19:00. */
    val GUN_SURUYOR_SONU: LocalTime = LocalTime.of(19, 0)

    fun azVeriBasligi(bugunMu: Boolean) =
        if (bugunMu) "Kulise bugün pek bir şey düşmedi." else "Kulise o gün pek bir şey düşmedi."

    const val HATA_BASLIGI = "Kulis defteri okunamadı."
    const val HATA_IZIN = "Telefon kullanım verisine ulaşılamadı. İzin kapatılmış olabilir."
    const val HATA_OKUMA = "Kayıtlar okunurken bir sorun çıktı."
    const val IZIN_NOTU = "Telefon kullanımına izin verirsen bu halka dolar."

    /** Kadronun yerindeki not (halkanınkiyle aynı söz kadronun altında yanlış yeri gösteriyordu). */
    const val KADRO_IZIN_NOTU = "Telefon kullanımına izin verirsen günün kadrosu burada kurulur."
    const val SUFLER_GRAVURU = "Gravür: suflör kutusundan sahneye bakan suflör."

    /** "Dört gün daha izlerse ilk notlarını yazacak." */
    fun ogreniyor(kalanGun: Int): String =
        TurkceMetin.buyukBasla("${sayiYaziyla(kalanGun.coerceAtLeast(1))} gün daha izlerse ilk notlarını yazacak.")

    /** Çetelenin TalkBack karşılığı. */
    fun cetele(gecenGun: Int): String = "Suflör ${sayiYaziyla(gecenGun)} gündür izliyor."

    /**
     * §5.11; motor ham işaretleri yalnız `noBackupFilesDir` altına yazar, ağa başvurmaz (doğrulandı). Kulis'in olağan
     * tercih dosyaları (rekor damgaları, gizlenen not türleri, açılış sayacı) da yedeğin ve cihazdan cihaza aktarımın
     * dışındadır (`res/xml/kulis_veri_kurallari.xml`, `KulisGizlilikTest`).
     */
    const val GIZLILIK = "Bunların hiçbiri telefondan çıkmaz; eşitlemeye ve asistana gitmez."
    const val SIL_ONAYI = "Kulisin topladığı geçmiş silinsin mi? Ajanda kayıtların yerinde kalır."

    // ---- Gün adları ------------------------------------------------------------------------------------------------
    private val KISA_GUNLER = arrayOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz")

    /** Üst çubuğun ortası: "Bugün", "Dün", sonra "Pzt, 23 Kasım" (§5.1). */
    fun ustGunAdi(tarih: LocalDate, bugun: LocalDate): String = when (tarih) {
        bugun -> BUGUN
        bugun.minusDays(1) -> DUN
        else -> "${KISA_GUNLER[tarih.dayOfWeek.value - 1]}, ${TurkceMetin.tarih(tarih)}"
    }

    /** Baş bölümünün tarih satırı: "Salı, 24 Kasım" (§5.2). */
    fun tarihSatiri(tarih: LocalDate): String = "${TurkceMetin.gunAdi(tarih)}, ${TurkceMetin.tarih(tarih)}"

    /** Gün adının TalkBack durumu: "Bugün, 14 günden 14." (§12). */
    fun sayfaDurumu(ad: String, sira: Int, toplam: Int): String = "$ad, ${toplam} günden ${sira}."

    // ---- §10.7 yardımcıları ----------------------------------------------------------------------------------------
    private val YAZIYLA = arrayOf("sıfır", "bir", "iki", "üç", "dört", "beş", "altı", "yedi", "sekiz", "dokuz")
    private val IYELIK = arrayOf("sıfırı", "biri", "ikisi", "üçü", "dördü", "beşi", "altısı", "yedisi", "sekizi", "dokuzu")

    /** 0–9 yazıyla ("iki"), 10 ve üstü rakamla, binlik noktalı ("12", "6.480") (§10.1). */
    fun sayiYaziyla(n: Int): String = if (n in 0..9) YAZIYLA[n] else TurkceMetin.sayi(n)

    /**
     * Sayının iyeliği ("yedi işin beşi"): 0–9 yazıyla ("beşi", "dördü"), 10 ve üstü rakamla, ek okunuşun son
     * sözcüğüne göre ("12'si", "10'u", "40'ı").
     */
    fun iyelikli(n: Int): String {
        if (n in 0..9) return IYELIK[n]
        val sozcuk = TurkceMetin.sonSozcuk(n.toLong())
        val sonUnlu = sozcuk.lastOrNull { it in "aıoueiöü" } ?: 'e'
        val unlu = when (sonUnlu) {
            'a', 'ı' -> 'ı'
            'o', 'u' -> 'u'
            'e', 'i' -> 'i'
            else -> 'ü'
        }
        val kaynastirma = if (sozcuk.last() in "aıoueiöü") "s" else ""
        return "${TurkceMetin.sayi(n)}'$kaynastirma$unlu"
    }

    /**
     * Süre insan diliyle (§10.7): < 60 dk "{dk} dakika"; 60–74 "bir saat kadar"; 75–104 "bir buçuk saate yakın";
     * sonra "{s} saat" (kalan < 15), "{s} buçuk saat" (kalan 15–44), "{s+1} saate yakın" (kalan ≥ 45).
     */
    fun insanSuresi(dk: Int): String {
        if (dk < 60) return "${dk.coerceAtLeast(1)} dakika"
        if (dk < 75) return "bir saat kadar"
        if (dk < 105) return "bir buçuk saate yakın"
        val s = dk / 60
        val kalan = dk % 60
        return when {
            kalan < 15 -> "${sayiYaziyla(s)} saat"
            kalan < 45 -> "${sayiYaziyla(s)} buçuk saat"
            else -> "${sayiYaziyla(s + 1)} saate yakın"
        }
    }

    // ---- §10.4 kenar notu ------------------------------------------------------------------------------------------
    /** "rekor! 14.210 adım" */
    fun rekorNotu(tur: RekorTuru, deger: Int): String = "rekor! " + when (tur) {
        RekorTuru.EN_COK_ADIM -> "${TurkceMetin.sayi(deger)} adım"
        RekorTuru.EN_COK_BITEN -> "${sayiYaziyla(deger)} iş"
        RekorTuru.EN_UZUN_ODAK -> "${TurkceMetin.kisaSure(deger)} telefonsuz"
        RekorTuru.EN_AZ_EKRAN -> "${TurkceMetin.kisaSure(deger)} ekran"
        RekorTuru.EN_UZUN_UYKU -> "${TurkceMetin.kisaSure(deger)} uyku"
        RekorTuru.EN_GEC_ILK_EL_ALMA -> "telefon ilk ${TurkceMetin.saatte(LocalTime.of((deger / 60) % 24, deger % 60))}"
    }

    const val PLAN_TUTTU_NOTU = "plan tuttu, hem de saatiyle"

    /** "13:10–16:40 arası telefon hiç açılmadı" (yargısız; §10.4 "iyi gelmiş olmalı" yasak). */
    fun ekransizNotu(bas: LocalTime, bit: LocalTime): String = "${TurkceMetin.aralik(bas, bit)} arası telefon hiç açılmadı"

    /** "11.420 adım, haftanın en çoğu" */
    fun yuruyusNotu(adim: Int): String = "${TurkceMetin.sayi(adim)} adım, haftanın en çoğu"
}
