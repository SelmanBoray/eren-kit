package dev.eren.ajanda.ekran.sahne.veri

import dev.eren.ajanda.cekirdek.AjandaZamani
import dev.eren.ajanda.cekirdek.DuzenlemeTemeli
import dev.eren.ajanda.cekirdek.GunBolumu
import dev.eren.ajanda.cekirdek.HaftaGunu
import dev.eren.ajanda.cekirdek.Hatirlatma
import dev.eren.ajanda.cekirdek.KayitGovdesi
import dev.eren.ajanda.cekirdek.KayitTuru
import dev.eren.ajanda.cekirdek.Tekrar
import dev.eren.ajanda.cekirdek.TekrarSikligi
import dev.eren.ajanda.ekran.EkranMetinleri
import dev.eren.ajanda.ekran.FormAlani
import dev.eren.ajanda.ekran.FormDurumu
import dev.eren.ajanda.ekran.FormKaydi
import dev.eren.ajanda.ekran.FormSorunu
import dev.eren.ajanda.ekran.KayitFormu
import dev.eren.ajanda.ekran.sahne.cizim.CizimOnerisi
import java.time.LocalDate
import java.time.LocalTime

/**
 * v3 yazma kapısı. Çekirdeğin Kotlin yüzünde v3 alanı yazan yol yok (`ekle`/`duzenle` yalnız `KayitGovdesi` alır);
 * form v3 alanlarını (simge, yer, bağlantılar, fotoğraflar) yalnız durumunda tutar.
 *
 * Karar: bayrak kapalıyken v3 bölümleri **gizlenir**. Kaydedilmeyecek bir fotoğrafı ya da bağlantıyı almak kullanıcıyı
 * yanıltır (kaydettim sanır, sonra kaybolur), sahipsiz ek dosyası bırakır ve en sık kullanılan formu uzatır. Kaydın
 * zaten taşıdığı v3 değerleri (asistanın koyduğu simge, yer) okunur ve gösterilir (çizim, sahne); v2'nin `duzenle`'si
 * onlara dokunmaz. Bayrak açıkken bölümler görünür, ama yazma yolu bağlanana kadar başlıklarında "henüz kaydedilmiyor"
 * yazar ([V3_YOLU_BAGLI]); kaydetmede çekirdeğe yine yalnız v2 gövdesi gider ([cekirdegeGiden]).
 */
object FormKapisi {
    /** v3 alanları formda görünür mü. Çekirdekte yazma yolu bağlanınca açılır. */
    const val V3_YAZMA_ACIK = false

    /** Çekirdekte v3 yazan yol var mı (yok: `CekirdekYuzu.ekle/duzenle` v2 gövdesi alır). */
    const val V3_YOLU_BAGLI = false

    /** Kaydetmede çekirdeğe giden tek şey: v2 gövdesi. v3 alanları burada bilerek yok. */
    fun cekirdegeGiden(h: FormHali): KayitGovdesi = h.govde()
}

/** Formun üç zaman türü (SAHNE.md §3.8): saatli, gün içinde (saatsiz gün), tarihsiz. */
enum class ZamanTuru { SAATLI, GUN_ICINDE, TARIHSIZ }

/** Tekrar seçenekleri: hazır kalıplar; kayıttan gelen başka biçim [OZEL] olarak korunur. */
enum class TekrarSecimi(val ad: String) {
    YOK("Tekrar yok"),
    HER_GUN("Her gün"),
    HAFTA_ICI("Hafta içi"),
    HER_HAFTA("Her hafta"),
    HER_AY("Her ay"),
    HER_YIL("Her yıl"),
    OZEL("Özel"),
    ;

    fun tekrar(): Tekrar? = when (this) {
        YOK, OZEL -> null
        HER_GUN -> Tekrar(TekrarSikligi.GUNLUK, 1, null, null, null)
        HAFTA_ICI -> Tekrar(TekrarSikligi.HAFTALIK, 1, HAFTA_ICI_GUNLERI, null, null)
        HER_HAFTA -> Tekrar(TekrarSikligi.HAFTALIK, 1, null, null, null)
        HER_AY -> Tekrar(TekrarSikligi.AYLIK, 1, null, null, null)
        HER_YIL -> Tekrar(TekrarSikligi.YILLIK, 1, null, null, null)
    }

    companion object {
        val HAFTA_ICI_GUNLERI = listOf(HaftaGunu.PZT, HaftaGunu.SAL, HaftaGunu.CAR, HaftaGunu.PER, HaftaGunu.CUM)

        /** Hazır seçenekler (sırayla; [OZEL] yalnız kayıt öyle geldiyse görünür). */
        val HAZIR = listOf(YOK, HER_GUN, HAFTA_ICI, HER_HAFTA, HER_AY, HER_YIL)

        fun nedir(t: Tekrar?): TekrarSecimi {
            if (t == null) return YOK
            return HAZIR.firstOrNull { it != YOK && it.tekrar() == t } ?: OZEL
        }

        /** Hazırlarla anlatılamayan tekrarın okunur adı: "Her 2 haftada Pzt, Çar · 10 kez". */
        fun ozelAdi(t: Tekrar): String {
            val birim = when (t.siklik) {
                TekrarSikligi.GUNLUK -> "gün"
                TekrarSikligi.HAFTALIK -> "hafta"
                TekrarSikligi.AYLIK -> "ay"
                TekrarSikligi.YILLIK -> "yıl"
            }
            val bas = if (t.aralik <= 1) "Her $birim" else "Her ${t.aralik} ${birim}da"
            val gunler = t.gunler?.joinToString(", ") { GUN_ADLARI.getValue(it) }?.let { " $it" } ?: ""
            val son = when {
                t.adet != null -> " · ${t.adet} kez"
                t.bitisTarihi != null -> " · ${t.bitisTarihi} tarihine dek"
                else -> ""
            }
            return bas + gunler + son
        }

        private val GUN_ADLARI = mapOf(
            HaftaGunu.PZT to "Pzt", HaftaGunu.SAL to "Sal", HaftaGunu.CAR to "Çar", HaftaGunu.PER to "Per",
            HaftaGunu.CUM to "Cum", HaftaGunu.CMT to "Cmt", HaftaGunu.PAZ to "Paz",
        )
    }
}

/** Kayda eklenmiş görsel (v3 `ekler` öğesinin form karşılığı; ikili veri ek hattında, burada yalnız üstveri). */
data class FormEki(
    val ekId: String,
    val mime: String = "image/jpeg",
    val bayt: Long,
    val genislik: Int? = null,
    val yukseklik: Int? = null,
    val ozet: String,
    val olusturmaMs: Long,
)

/** Başlıklı bağlantı (v3 `baglantilar` öğesi). */
data class FormBaglantisi(val url: String, val baslik: String? = null)

/**
 * Formun v3 alanları (sözleşme "Sürüm 3"). Kaydetmede çekirdeğe gitmez ([FormKapisi]); düzenlemede kaydın değerleriyle
 * dolar, form kapanana kadar (döndürme ve süreç ölümü dahil) durur.
 */
data class FormV3(
    /** Kullanıcının çizim takımından elle seçtiği simge; `null`: başlıktan öneri ya da kaydın kendi simgesi. */
    val elleCizim: String? = null,
    val bolge: String = "",
    val baglantilar: List<FormBaglantisi> = emptyList(),
    val ekler: List<FormEki> = emptyList(),
    /** Kapak olan ekin kimliği; `null`: kapak çizimdir. */
    val kapak: String? = null,
    /**
     * Fotoğraf ve bağlantı listelerine yapılan öğe eylemleri, yapıldıkları sırayla ([uygula]). Listeler servise tek
     * parça yazılırsa eşzamanlı düzenlemede sonra yazan öncekinin eklediğini düşürür; bu yüzden form bütün listeyi
     * değil, eylemleri tutar: v3 yazma yolu bağlanınca her biri ayrı bir çağrıya eşlenir. Bugün çekirdeğe gitmez.
     */
    val eylemler: List<V3Eylemi> = emptyList(),
) {
    val bosMu: Boolean get() = elleCizim == null && bolge.isBlank() && baglantilar.isEmpty() && ekler.isEmpty()

    /**
     * Öğe eylemini uygular ve [eylemler]'e yazar; etkisiz eylem (sınır dolu, yinelenen adres, olmayan öğe, zaten kapak)
     * hiçbir şey değiştirmez ve yazılmaz.
     */
    fun uygula(e: V3Eylemi): FormV3 {
        val yeni = when (e) {
            is V3Eylemi.FotografEkle -> ekEkle(e.ek)
            is V3Eylemi.FotografCikar -> ekCikar(e.ekId)
            is V3Eylemi.KapakYap ->
                if (e.ekId == kapak || (e.ekId != null && ekler.none { it.ekId == e.ekId })) this else copy(kapak = e.ekId)
            is V3Eylemi.BaglantiEkle -> baglantiEkle(e.baglanti)
            is V3Eylemi.BaglantiDuzenle -> baglantiDuzenle(e.url, e.yeni)
            is V3Eylemi.BaglantiCikar -> baglantiCikar(e.url)
        }
        return if (yeni == this) this else yeni.copy(eylemler = eylemler + e)
    }

    // Ham liste işlemleri (eylem yazmaz): formda [uygula] kullanılır.

    fun ekEkle(e: FormEki): FormV3 = if (ekler.size >= EK_ADET || ekler.any { it.ekId == e.ekId }) this else copy(ekler = ekler + e)

    fun ekCikar(ekId: String): FormV3 = copy(ekler = ekler.filter { it.ekId != ekId }, kapak = kapak.takeIf { it != ekId })

    /** Aynı eke yeniden dokunmak kapağı çizime döndürür (ham; formda [kapakEylemi] + [uygula]). */
    fun kapakYap(ekId: String?): FormV3 = copy(kapak = if (ekId == kapak) null else ekId?.takeIf { id -> ekler.any { it.ekId == id } })

    /** Bir fotoğrafa dokunuşun eylemi: kapak değilse onu kapak yapar, kapaksa kapağı çizime döndürür. */
    fun kapakEylemi(ekId: String): V3Eylemi.KapakYap = V3Eylemi.KapakYap(if (kapak == ekId) null else ekId)

    fun baglantiEkle(b: FormBaglantisi): FormV3 =
        if (baglantilar.size >= BAGLANTI_ADET || baglantilar.any { it.url == b.url }) this else copy(baglantilar = baglantilar + b)

    /** [url]'deki bağlantıyı yerinde [yeni] yapar; yeni adres başka bir öğede varsa etkisiz. */
    fun baglantiDuzenle(url: String, yeni: FormBaglantisi): FormV3 {
        val i = baglantilar.indexOfFirst { it.url == url }
        if (i < 0 || baglantilar.any { it.url == yeni.url && it.url != url }) return this
        return copy(baglantilar = baglantilar.toMutableList().also { it[i] = yeni })
    }

    fun baglantiCikar(url: String): FormV3 = copy(baglantilar = baglantilar.filter { it.url != url })

    companion object {
        /** `EK_ADET` (sözleşme v3). */
        const val EK_ADET = 8

        /** `KAYIT_BAGLANTI_ADET`. */
        const val BAGLANTI_ADET = 10

        /** `BOLGE`. */
        const val BOLGE_SINIRI = 60

        /** `BAGLANTI_BASLIK`. */
        const val BAGLANTI_BASLIK_SINIRI = 120
    }
}

/**
 * Fotoğraf ve bağlantı listelerinin öğe eylemleri (v3). Liste yerine eylem: eşzamanlı düzenlemede öteki tarafın eklediği
 * öğe düşmesin. v3 yazma yolu bağlanınca her biri ayrı bir çekirdek çağrısına eşlenir (bugün kapı kapalı).
 */
sealed interface V3Eylemi {
    data class FotografEkle(val ek: FormEki) : V3Eylemi
    data class FotografCikar(val ekId: String) : V3Eylemi

    /** [ekId] `null`: kapak çizime döner. */
    data class KapakYap(val ekId: String?) : V3Eylemi
    data class BaglantiEkle(val baglanti: FormBaglantisi) : V3Eylemi

    /** [url]'deki bağlantı [yeni] olur (adres ya da başlık). */
    data class BaglantiDuzenle(val url: String, val yeni: FormBaglantisi) : V3Eylemi
    data class BaglantiCikar(val url: String) : V3Eylemi
}

/** Formun açıldığı kaydın ve ret girdisinin gösterilecek hâli (form alanı değil; döndürmede de durur). */
data class FormMeta(
    val taslak: Boolean = false,
    val silindi: Boolean = false,
    /** Kaydın sözleşmedeki `simge`'si (asistan koymuş olabilir); çizim önce buna bakar. */
    val kayitSimgesi: String? = null,
    /** "Düzelt ve yeniden ekle": PC'nin reddettiği işlem ve nedeni. */
    val retIslem: String? = null,
    val retNedeni: String? = null,
    /** Kayıt tamamlanmış ya da iptal edilmiş (hatırlatma kurulmaz). */
    val kapali: Boolean = false,
) {
    /** Hatırlatma notunun hâli (eski formdaki `etkinlik()`). */
    val etkinlik: KayitFormu.Companion.Etkinlik
        get() = when {
            silindi || kapali -> KayitFormu.Companion.Etkinlik.KAPALI
            taslak -> KayitFormu.Companion.Etkinlik.TASLAK
            else -> KayitFormu.Companion.Etkinlik.ETKIN
        }
}

/**
 * Sahne formunun bütün durumu (saf, değişmez). Mantığın gövdesi eski formdan: [KayitFormu] (alanlar, zaman kuralları,
 * hatırlatma, doğrulama) aynen kullanılır; burada yalnız eski formda olmayanlar sarılır:
 *
 * - **Aralık** ([sureDk]): saatli kayıtta bitiş saati. Eski form süreyi yalnız korurdu (`AjandaZamani.An.sureDk`);
 *   burada bitiş seçilir, süre başlangıçla birlikte kayar, gece yarısını aşan bitiş ertesi güne düşer.
 * - **Çizim önerisi** ([oneri]): başlık yazılırken (ekran 150 ms bekler, [oneriyiGuncelle]); elle seçim ([FormV3.elleCizim])
 *   ve kaydın kendi simgesi öneriyi ezer.
 * - **v3 alanları** ([v3]): yalnız durumda; çekirdeğe gitmez ([FormKapisi]).
 */
data class FormHali(
    val form: KayitFormu,
    /** Düzenlemede formun açıldığı hâl: yalnız kullanıcının ondan değiştirdiği alanlar gider (eski formla aynı). */
    val temel: DuzenlemeTemeli? = null,
    val dilimTanindi: Boolean = true,
    /** Saatli kayıtta süre (dk); `null`: bitiş yok. */
    val sureDk: Int? = null,
    /** Başlıktan son öneri (çizim anahtarı). */
    val oneri: String = CizimOnerisi.GENEL,
    val v3: FormV3 = FormV3(),
    val meta: FormMeta = FormMeta(),
    /**
     * Zaman türünü hâlâ form mu seçiyor (SAHNE.md §3.8). Yalnız yeni kayıtta ([yeni]) ve kullanıcı zamana dokunana dek
     * açıktır: gün bugünse (ya da geçmişse) "gün içinde", ileri bir günse saatli ve [ILERI_GUN_SAATI] önerisiyle
     * ([tarihVer]). Tür seçicisine, saate, bitişe ya da gün bölümüne ilk dokunuşta kapanır; ondan sonra gün değişse de tür
     * ve saat kullanıcınındır. Saate dokunmak onu değiştirmek demek değildir: önerilen saati görüp olduğu gibi bırakmak
     * da sayılır ([saatiSahiplen]). Düzenlemede ve ret düzeltmede hiç açılmaz: var olan kayıtta hiçbir şey kendiliğinden değişmez.
     */
    val zamanOtomatik: Boolean = false,
) {
    // -------------------------------------------------------------------------------------------
    // Okuma
    // -------------------------------------------------------------------------------------------

    /**
     * Formdaki saat formun önerisi mi (kullanıcı ne saate ne türe dokundu). Ekran bunu söyler ([FormMetinleri.saatOnerisi],
     * [FormMetinleri.ekle]); klavyenin "Bitti"si böyle bir saati kaydetmez, yalnız saati üstünde yazan düğme kaydeder.
     */
    val saatOneri: Boolean get() = zamanOtomatik && form.saat != null

    /** Sahnede çizilen anahtar: elle seçim, sonra kaydın simgesi, sonra başlıktan öneri. */
    val cizim: String
        get() = v3.elleCizim ?: meta.kayitSimgesi?.takeIf { it.isNotBlank() }?.let { Gorunus.cizim(it, form.baslik) } ?: oneri

    /** Şimdiki zaman türü; dokunulmamış özgün dönem ya da belirsiz zamanda `null` (hiçbiri seçili değil). */
    val zamanTuru: ZamanTuru?
        get() {
            val z = form.zaman
            if (!form.zamanDegisti && (z is AjandaZamani.Donem || z is AjandaZamani.Belirsiz)) return null
            return when {
                form.tarih == null -> ZamanTuru.TARIHSIZ
                form.saat == null -> ZamanTuru.GUN_ICINDE
                else -> ZamanTuru.SAATLI
            }
        }

    /** Bitiş saati (aralık). Süre bir günü aşıyorsa `null`: bitiş saatle anlatılmaz, süre olduğu gibi korunur. */
    val bitis: LocalTime?
        get() {
            val s = form.saat ?: return null
            val d = sureDk ?: return null
            return if (d in 1 until GUN_DK) s.plusMinutes(d.toLong()) else null
        }

    /** Bitiş ertesi güne mi düşüyor ("23:00–01:00"). */
    val bitisErtesiGun: Boolean
        get() {
            val s = form.saat ?: return false
            val b = bitis ?: return false
            return !b.isAfter(s)
        }

    val tekrarSecimi: TekrarSecimi get() = TekrarSecimi.nedir(form.tekrar)

    /** Hatırlatma kurulacak bir kayıt mı (izin anı için; SAHNE.md'de izin kaydedince istenir). */
    val hatirlatmaVar: Boolean
        get() = form.hatirlatmalar.isNotEmpty() && !form.hatirlatmaBekler && form.zaman != null

    /** Çekirdeğe gidecek v2 gövdesi: [KayitFormu.govde] + süre. */
    fun govde(): KayitGovdesi {
        val g = form.govde()
        val z = g.zaman
        return if (z is AjandaZamani.An && z.sureDk != sureDk) g.copy(zaman = z.copy(sureDk = sureDk)) else g
    }

    // -------------------------------------------------------------------------------------------
    // Değiştirme
    // -------------------------------------------------------------------------------------------

    fun baslikVer(s: String) = copy(form = form.copy(baslik = s))

    /** Başlıktan öneriyi yeniler (ekran yazma durunca çağırır). Değişmediyse aynı nesne döner. */
    fun oneriyiGuncelle(): FormHali {
        val yeni = CizimOnerisi.oner(form.baslik) ?: CizimOnerisi.GENEL
        return if (yeni == oneri) this else copy(oneri = yeni)
    }

    fun aciklamaVer(s: String) = copy(form = form.copy(aciklama = s))

    fun turVer(t: KayitTuru) = copy(form = form.copy(tur = t))

    /**
     * Zaman türünü değiştirir (kullanıcının tür seçicisine dokunuşu: tür artık onundur, [zamanOtomatik] kapanır; seçili
     * türe yeniden dokunmak da öneriyi onaylar). Saatliye geçişte gün yoksa [bugun]; saat yoksa gün bugünse
     * [varsayilanSaat] (şimdiden türeyen öneri), başka bir günse [ILERI_GUN_SAATI] (bugünün saati o günü anlatmaz). Gün
     * içine geçişte saat ve süre kalkar; tarihsize geçişte gün, saat, süre ve bölüm kalkar (tekrar varsa doğrulama "gün
     * seçilmeli" der).
     */
    fun zamanTuruVer(t: ZamanTuru, bugun: LocalDate, varsayilanSaat: LocalTime): FormHali {
        val h = if (zamanOtomatik) copy(zamanOtomatik = false) else this
        if (t == zamanTuru) return h
        return when (t) {
            ZamanTuru.TARIHSIZ -> h.copy(form = form.tarihVer(null), sureDk = null)
            ZamanTuru.GUN_ICINDE -> {
                val f = if (form.tarih == null) form.tarihVer(bugun) else form
                h.copy(form = f.saatVer(null), sureDk = null)
            }
            ZamanTuru.SAATLI -> {
                val f = if (form.tarih == null) form.tarihVer(bugun) else form
                h.copy(form = if (f.saat == null) f.saatVer(if (f.tarih == bugun) varsayilanSaat else ILERI_GUN_SAATI) else f)
            }
        }
    }

    /**
     * Gün seçimi. Zamana kullanıcı dokunmadıysa ([zamanOtomatik]) tür güne uyar: ileri gün saatli olur ve
     * [ILERI_GUN_SAATI] önerilir, bugün (ya da geçmiş bir gün) saatsiz "gün içinde" olur; yani öneri bugüne dönünce
     * kalkar. Dokunduysa tür ve saat değişmez (tarihsizse gün içine geçer).
     */
    fun tarihVer(t: LocalDate, bugun: LocalDate): FormHali {
        val f = form.tarihVer(t)
        return when {
            !zamanOtomatik -> copy(form = f)
            t.isAfter(bugun) -> copy(form = if (f.saat == null) f.saatVer(ILERI_GUN_SAATI) else f)
            else -> copy(form = f.saatVer(null), sureDk = null)
        }
    }

    /** Saat seçimi (mezura): saat artık kullanıcınındır. */
    fun saatVer(s: LocalTime) = copy(form = form.saatVer(s), zamanOtomatik = false)

    /**
     * Kullanıcı mezuraya dokundu ama saati değiştirmedi (ibrenin altındaki çentiğe dokundu, önerilen saati yazma alanında
     * olduğu gibi onayladı): önerilen saat artık onundur, [saatOneri] kapanır. Kaydın kendisine dokunmaz (saat, süre,
     * `zamanDegisti` aynı kalır); öneri yoksa (düzenleme, saatsiz form, zaten sahiplenilmiş) aynı nesne döner.
     */
    fun saatiSahiplen(): FormHali = if (saatOneri) copy(zamanOtomatik = false) else this

    /** Bitiş (aralık); [b] `null` bitişi kaldırır. Başlangıçla aynı saat süre vermez (bitiş kalkar). */
    fun bitisVer(b: LocalTime?): FormHali {
        val s = form.saat ?: return this
        if (b == null) return copy(sureDk = null, form = form.copy(zamanDegisti = true), zamanOtomatik = false)
        var d = java.time.Duration.between(s, b).toMinutes().toInt()
        if (d <= 0) d += GUN_DK
        return copy(sureDk = d.takeIf { it in 1 until GUN_DK }, form = form.copy(zamanDegisti = true), zamanOtomatik = false)
    }

    fun bolumVer(b: GunBolumu) = copy(form = form.bolumVer(b), zamanOtomatik = false)

    fun hatirlatmaDegistir(h: Hatirlatma) = copy(form = form.hatirlatmaDegistir(h))

    /** [OZEL] seçilemez (yalnız gelen biçimi korur). */
    fun tekrarVer(t: TekrarSecimi): FormHali = if (t == TekrarSecimi.OZEL) this else copy(form = form.copy(tekrar = t.tekrar()))

    fun dilimVer(d: String) = copy(dilimTanindi = true, form = form.copy(dilim = d, zamanDegisti = form.zamanDegisti || form.tarih != null))

    /** Elle çizim seçimi; `null` öneriye döner. */
    fun cizimSec(anahtar: String?) = copy(v3 = v3.copy(elleCizim = anahtar))

    fun v3Degistir(f: (FormV3) -> FormV3) = copy(v3 = f(v3))

    /** Fotoğraf ya da bağlantı eylemi ([FormV3.uygula]). */
    fun v3Eylem(e: V3Eylemi) = copy(v3 = v3.uygula(e))

    companion object {
        const val GUN_DK = 1440

        /**
         * Saatliye geçişte önerilen başlangıç (SAHNE.md §8.4, Cetvel): şimdiden 20 dk sonrası, 15'e yukarı yuvarlanmış,
         * en çok 23:45.
         */
        fun varsayilanSaat(simdi: LocalTime): LocalTime {
            val dk = simdi.hour * 60 + simdi.minute + 20
            val yuvarlak = ((dk + 14) / 15) * 15
            return if (yuvarlak > 23 * 60 + 45) LocalTime.of(23, 45) else LocalTime.of(yuvarlak / 60, yuvarlak % 60)
        }

        /**
         * İleri bir güne önerilen başlangıç: günün başı. Bugünün saatinden türetilmez (formun ne zaman açıldığı o günü
         * anlatmaz), hep aynıdır (öğrenilir) ve saatsiz günün gün hatırlatmasıyla aynı saattir.
         */
        val ILERI_GUN_SAATI: LocalTime = LocalTime.of(9, 0)

        /**
         * Yeni kayıt: [tarih] günü (Takvim'deki seçili gün ya da bugün); varsayılan hatırlatmalar çekirdekten. Tür güne
         * göre açılır ([zamanOtomatik], [tarihVer]): [bugun]de saatsiz "gün içinde" (hızlı yol başlık + "Ekle"dir; yanlış
         * bir saat kurulmasın), ileri bir günde saatli ve [ILERI_GUN_SAATI] önerisiyle (ileri güne konan iş çoğunlukla
         * saatlidir; öneri görünür kalır, [saatOneri]).
         */
        fun yeni(tarih: LocalDate, bugun: LocalDate, dilim: String, varsayilan: List<Hatirlatma>, dilimTanindi: Boolean): FormHali =
            FormHali(KayitFormu.yeni(KayitTuru.GOREV, tarih, dilim, varsayilan), dilimTanindi = dilimTanindi, zamanOtomatik = true)
                .tarihVer(tarih, bugun)

        /** Var olan kayıttan (düzenleme): temel formun açıldığı hâl, simge ve v3 alanları kayıttan. */
        fun kayittan(k: dev.eren.ajanda.cekirdek.AjandaKaydi, cihazDilimi: String): FormHali {
            val f = KayitFormu.kayittan(k, cihazDilimi)
            val v3 = k.v3
            return FormHali(
                form = f,
                temel = DuzenlemeTemeli(k.revizyon, f.govde()),
                sureDk = (k.zaman as? AjandaZamani.An)?.sureDk,
                oneri = CizimOnerisi.oner(k.baslik) ?: CizimOnerisi.GENEL,
                v3 = FormV3(
                    bolge = v3.bolge.orEmpty(),
                    baglantilar = v3.baglantilar.map { FormBaglantisi(it.url, it.baslik) },
                    ekler = v3.ekler.map { FormEki(it.ekId, it.mime, it.bayt, it.genislik, it.yukseklik, it.ozet, it.olusturmaMs) },
                    kapak = v3.ekler.firstOrNull { it.kapak }?.ekId,
                ),
                meta = FormMeta(
                    taslak = k.taslak,
                    silindi = k.silindi,
                    kayitSimgesi = v3.simge,
                    kapali = k.durum != dev.eren.ajanda.cekirdek.KayitDurumu.ACIK,
                ),
            )
        }

        /** Ret girdisinin gövdesinden ("düzelt ve yeniden ekle"). */
        fun retten(g: KayitGovdesi, cihazDilimi: String, dilimTanindi: Boolean, islem: String, neden: String): FormHali =
            FormHali(
                form = KayitFormu.govdeden(g, cihazDilimi),
                dilimTanindi = dilimTanindi,
                sureDk = (g.zaman as? AjandaZamani.An)?.sureDk,
                oneri = CizimOnerisi.oner(g.baslik) ?: CizimOnerisi.GENEL,
                meta = FormMeta(retIslem = islem, retNedeni = neden),
            )
    }
}

/**
 * Doğrulama: eski formun kuralları ([KayitFormu.onDenetim]) aynen; son söz çekirdeğindir (`govdeyiHazirla`, sorunu
 * [KayitFormu.hataMesaji] çevirir). Sorunun gösterileceği yer [FormAlani]'dır.
 */
object FormDenetimi {
    fun denetle(h: FormHali): List<FormSorunu> = KayitFormu.onDenetim(h.form)

    /** Başlık sayacı (sınıra 40 kala görünür; eski formdaki gibi kırpılmış uzunluk, UTF-16). */
    fun sayac(h: FormHali): String? {
        val n = h.form.baslik.trim().length
        return if (n > KayitFormu.BASLIK_SINIRI - 40) "$n / ${KayitFormu.BASLIK_SINIRI}" else null
    }

    /** Sorunu taşıyan alanın düzeltilince silinmesi (eski formdaki `formuDegistir(sorunAlani)`). */
    fun temizle(sorunlar: List<FormSorunu>, vararg alan: FormAlani): List<FormSorunu> = sorunlar.filter { it.alan !in alan }
}

/**
 * [FormHali] <-> düz anahtar/değer (saf; Android'siz sınanır). Eski formun kaydı ([FormKaydi]) olduğu gibi kullanılır,
 * üstüne aralık, öneri, v3 alanları ve meta `s.` önekiyle eklenir. Çözülemeyen kayıt `null` döner (ekran baştan yükler).
 */
object FormHaliKaydi {
    fun yaz(h: FormHali): Map<String, String> {
        val m = LinkedHashMap(FormKaydi.yaz(FormDurumu(h.form, h.temel, h.dilimTanindi)))
        h.sureDk?.let { m["s.sure"] = it.toString() }
        m["s.oneri"] = h.oneri
        val v = h.v3
        v.elleCizim?.let { m["s.cizim"] = it }
        if (v.bolge.isNotEmpty()) m["s.bolge"] = v.bolge
        v.kapak?.let { m["s.kapak"] = it }
        m["s.bag.n"] = v.baglantilar.size.toString()
        v.baglantilar.forEachIndexed { i, b ->
            m["s.bag.$i.url"] = b.url
            b.baslik?.let { m["s.bag.$i.baslik"] = it }
        }
        m["s.ek.n"] = v.ekler.size.toString()
        v.ekler.forEachIndexed { i, e -> ekYaz(m, "s.ek.$i", e) }
        m["s.ey.n"] = v.eylemler.size.toString()
        v.eylemler.forEachIndexed { i, e ->
            val p = "s.ey.$i"
            when (e) {
                is V3Eylemi.FotografEkle -> { m["$p.t"] = "fe"; ekYaz(m, p, e.ek) }
                is V3Eylemi.FotografCikar -> { m["$p.t"] = "fc"; m["$p.id"] = e.ekId }
                is V3Eylemi.KapakYap -> { m["$p.t"] = "ky"; e.ekId?.let { m["$p.id"] = it } }
                is V3Eylemi.BaglantiEkle -> { m["$p.t"] = "be"; baglantiYaz(m, p, e.baglanti) }
                is V3Eylemi.BaglantiDuzenle -> { m["$p.t"] = "bd"; m["$p.eski"] = e.url; baglantiYaz(m, p, e.yeni) }
                is V3Eylemi.BaglantiCikar -> { m["$p.t"] = "bc"; m["$p.eski"] = e.url }
            }
        }
        val t = h.meta
        if (t.taslak) m["s.m.taslak"] = "1"
        if (t.silindi) m["s.m.silindi"] = "1"
        t.kayitSimgesi?.let { m["s.m.simge"] = it }
        t.retIslem?.let { m["s.m.retIslem"] = it }
        t.retNedeni?.let { m["s.m.retNeden"] = it }
        if (t.kapali) m["s.m.kapali"] = "1"
        if (h.zamanOtomatik) m["s.zo"] = "1"
        return m
    }

    fun oku(m: Map<String, String>): FormHali? {
        val d = FormKaydi.oku(m) ?: return null
        return try {
            val baglantilar = (0 until (m["s.bag.n"]?.toInt() ?: 0)).map { i -> FormBaglantisi(m.getValue("s.bag.$i.url"), m["s.bag.$i.baslik"]) }
            val ekler = (0 until (m["s.ek.n"]?.toInt() ?: 0)).map { i -> ekOku(m, "s.ek.$i") }
            val eylemler = (0 until (m["s.ey.n"]?.toInt() ?: 0)).map { i ->
                val p = "s.ey.$i"
                when (val t = m.getValue("$p.t")) {
                    "fe" -> V3Eylemi.FotografEkle(ekOku(m, p))
                    "fc" -> V3Eylemi.FotografCikar(m.getValue("$p.id"))
                    "ky" -> V3Eylemi.KapakYap(m["$p.id"])
                    "be" -> V3Eylemi.BaglantiEkle(baglantiOku(m, p))
                    "bd" -> V3Eylemi.BaglantiDuzenle(m.getValue("$p.eski"), baglantiOku(m, p))
                    "bc" -> V3Eylemi.BaglantiCikar(m.getValue("$p.eski"))
                    else -> throw IllegalArgumentException("eylem: $t")
                }
            }
            FormHali(
                form = d.form,
                temel = d.temel,
                dilimTanindi = d.dilimTanindi,
                sureDk = m["s.sure"]?.toInt(),
                oneri = m["s.oneri"] ?: CizimOnerisi.GENEL,
                v3 = FormV3(m["s.cizim"], m["s.bolge"] ?: "", baglantilar, ekler, m["s.kapak"], eylemler),
                meta = FormMeta(m["s.m.taslak"] == "1", m["s.m.silindi"] == "1", m["s.m.simge"], m["s.m.retIslem"], m["s.m.retNeden"], m["s.m.kapali"] == "1"),
                zamanOtomatik = m["s.zo"] == "1",
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun ekYaz(m: MutableMap<String, String>, p: String, e: FormEki) {
        m["$p.id"] = e.ekId
        m["$p.mime"] = e.mime
        m["$p.bayt"] = e.bayt.toString()
        e.genislik?.let { m["$p.g"] = it.toString() }
        e.yukseklik?.let { m["$p.y"] = it.toString() }
        m["$p.ozet"] = e.ozet
        m["$p.ms"] = e.olusturmaMs.toString()
    }

    private fun ekOku(m: Map<String, String>, p: String) = FormEki(
        ekId = m.getValue("$p.id"),
        mime = m.getValue("$p.mime"),
        bayt = m.getValue("$p.bayt").toLong(),
        genislik = m["$p.g"]?.toInt(),
        yukseklik = m["$p.y"]?.toInt(),
        ozet = m.getValue("$p.ozet"),
        olusturmaMs = m.getValue("$p.ms").toLong(),
    )

    private fun baglantiYaz(m: MutableMap<String, String>, p: String, b: FormBaglantisi) {
        m["$p.url"] = b.url
        b.baslik?.let { m["$p.baslik"] = it }
    }

    private fun baglantiOku(m: Map<String, String>, p: String) = FormBaglantisi(m.getValue("$p.url"), m["$p.baslik"])

    /** `rememberSaveable` için düz liste (anahtar, değer, anahtar, değer ...): Bundle'a girer. */
    fun duz(h: FormHali): ArrayList<String> = ArrayList<String>().apply { yaz(h).forEach { (k, v) -> add(k); add(v) } }

    fun duzden(l: List<String>): FormHali? {
        if (l.size % 2 != 0) return null
        return oku((l.indices step 2).associate { l[it] to l[it + 1] })
    }
}

/** Form metinleri (saf). */
object FormMetinleri {
    /** "13:00–14:30", ertesi güne düşen bitişte "23:00–01:00 (ertesi gün)". */
    fun aralik(h: FormHali): String? {
        val s = h.form.saat ?: return null
        val b = h.bitis
        val d = h.sureDk
        return when {
            b != null -> "${EkranMetinleri.saat(s)}–${EkranMetinleri.saat(b)}" + if (h.bitisErtesiGun) " (ertesi gün)" else ""
            d != null -> "${EkranMetinleri.saat(s)}, ${EkranMetinleri.sure(d)}"
            else -> EkranMetinleri.saat(s)
        }
    }

    /** Özgün dönem ya da belirsiz zamanın okunuşu (değiştirilene dek korunur). */
    fun ozgunZaman(h: FormHali, bugun: LocalDate): String? {
        if (h.zamanTuru != null) return null
        return when (val z = h.form.zaman) {
            is AjandaZamani.Donem -> runCatching {
                "${EkranMetinleri.kisaTarih(LocalDate.parse(z.baslangic), bugun)} – ${EkranMetinleri.kisaTarih(LocalDate.parse(z.bitis), bugun)}"
            }.getOrDefault("${z.baslangic} – ${z.bitis}")
            is AjandaZamani.Belirsiz -> "“${z.ifade}”"
            else -> null
        }
    }

    /** Kullanıcının söylediği zaman (dokunulmadıysa): "Söylenen: “yarın akşam”". */
    fun soylenen(h: FormHali): String? {
        if (h.form.zamanDegisti) return null
        return when (val z = h.form.zaman) {
            is AjandaZamani.An -> z.ifade
            is AjandaZamani.Gun -> z.ifade
            else -> null
        }?.let { "Söylenen: “$it”" }
    }

    fun tekrar(h: FormHali): String {
        val s = h.tekrarSecimi
        return if (s == TekrarSecimi.OZEL) TekrarSecimi.ozelAdi(h.form.tekrar!!) else s.ad
    }

    /**
     * Önerilen saatin notu (mezuranın altında; [FormHali.saatOneri] değilse `null`): saatin öneri olduğunu ve iki çıkışı
     * söyler. [vurgulu]: klavyenin "Bitti"si saati kaydetmeyip buraya getirdiğinde nedenini de söyler.
     */
    fun saatOnerisi(h: FormHali, vurgulu: Boolean = false): String? {
        if (!h.saatOneri) return null
        val nasil = "Kaydırarak değiştir; saati yoksa “Gün içinde”yi seç."
        return if (vurgulu) "Kaydetmeden önce saate bak: ${EkranMetinleri.saat(h.form.saat!!)} yalnızca öneri. $nasil" else "Önerilen saat. $nasil"
    }

    /** Yeni kayıt düğmesi: önerilen saat dokunulmadan duruyorsa düğme o saati söyler ("Ekle · 09:00"). */
    fun ekle(h: FormHali): String = if (h.saatOneri) "Ekle · ${EkranMetinleri.saat(h.form.saat!!)}" else "Ekle"

    fun kisa(s: String) = s.trim().let { if (it.length > 40) it.take(39) + "…" else it }
}
