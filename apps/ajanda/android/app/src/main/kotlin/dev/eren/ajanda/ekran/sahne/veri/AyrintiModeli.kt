package dev.eren.ajanda.ekran.sahne.veri

import androidx.compose.runtime.Immutable
import dev.eren.ajanda.cekirdek.AjandaBaglanti
import dev.eren.ajanda.cekirdek.AjandaKaydi
import dev.eren.ajanda.cekirdek.AjandaZamani
import dev.eren.ajanda.cekirdek.GecmisSayfasi
import dev.eren.ajanda.cekirdek.HaftaGunu
import dev.eren.ajanda.cekirdek.KayitDurumu
import dev.eren.ajanda.cekirdek.KayitGorunumu
import dev.eren.ajanda.cekirdek.KayitTuru
import dev.eren.ajanda.cekirdek.OrnekDurumu
import dev.eren.ajanda.cekirdek.RetGirdisi
import dev.eren.ajanda.cekirdek.Tekrar
import dev.eren.ajanda.cekirdek.TekrarSikligi
import dev.eren.ajanda.ekran.EkranMetinleri
import dev.eren.ajanda.ekran.Liste
import java.net.URI
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.Locale
import kotlin.math.ceil

/** Ayrıntıdan yapılabilen işler; hangilerinin görüneceğini model söyler ([AyrintiModeli.eylemler]). */
enum class AyrintiEylemi { TAMAMLA, YENIDEN_AC, ONAYLA, VAZGEC, DUZENLE, IPTAL, SIL, GERI_YUKLE }

enum class AyrintiDurumu {
    /** Çekirdekten okunuyor: levhadaki kayıt (önizleme) ya da yalnız kimlik. */
    OKUNUYOR,
    HAZIR,

    /** Kayıt yok (silinmiş ve temizlenmiş ya da kimlik bilinmiyor). */
    BULUNAMADI,
}

/** Kaydın bir fotoğraf eki ([dev.eren.ajanda.cekirdek.AjandaEki]); dosyanın kendisi `EkGorseli`'nde. */
@Immutable
data class AyrintiEki(
    val ekId: String,
    val sira: Int,
    val toplam: Int,
    /** Genişlik / yükseklik; ölçü yoksa `null`. */
    val oran: Float?,
    /** Kaydın kapak fotoğrafı (v3 `kapak`). */
    val kapak: Boolean,
) {
    /** TalkBack: "Fotoğraf 1 / 3" (SAHNE.md §10.3). */
    val aciklama: String get() = "Fotoğraf $sira / $toplam"
}

enum class BaglantiTuru(val ad: String) { HARITA("Harita"), BELGE("Belge"), SAYFA("Bağlantı") }

/** Başlıklı bağlantı (v3 `baglantilar`). [acilabilir]: güvenli şemalı (http, https, geo, mailto, tel). */
@Immutable
data class AyrintiBaglantisi(
    val url: String,
    val ad: String,
    val alan: String?,
    val tur: BaglantiTuru,
    val acilabilir: Boolean,
) {
    /** Kartın alt satırı: "Harita · maps.google.com". */
    val altSatir: String get() = listOfNotNull(tur.ad, alan?.takeIf { it != ad }).joinToString(" · ")
    val okunus: String get() = listOfNotNull(ad, tur.ad.lowercase(TR), alan?.takeIf { it != ad }).joinToString(", ")
}

/**
 * Kaydın kaynağı (eski ayrıntıdaki "kaynak kartı"; PC oturumu, asistan, elle) ve alıntısı. [koken]: mesaj bildiriminden
 * kendiliğinden eklendi (EZBER.md §4.6): bölüm "Köken" adını alır ve silinmemiş kayıtta "Geri al" sunar.
 */
@Immutable
data class AyrintiEkleyen(val metin: String, val alinti: String?, val eklendi: String, val otomatik: Boolean, val koken: Boolean = false)

/** Ret listesinde bu kayda ait girdi: PC'ye gönderilemeyen değişiklik. */
@Immutable
data class AyrintiReti(val islemId: String, val baslik: String, val neden: String, val zaman: String, val duzeltilebilir: Boolean)

/** Değişiklik geçmişi (PC'den istenir; eski ayrıntıdaki "Değişiklik geçmişini göster"). */
@Immutable
data class AyrintiGecmisi(
    val istendi: Boolean = false,
    val satirlar: List<String> = emptyList(),
    val yukleniyor: Boolean = false,
    val hata: String? = null,
    val devami: Boolean = false,
    /** "Daha eskiler" için son satırın revizyonu. */
    val sonRev: Long? = null,
    /** Geçmiş istenemiyor (PC'ye bağlı değil): neden. */
    val kullanilamaz: String? = null,
)

/**
 * Kayıt ayrıntısının modeli (SAHNE.md §3.7). Saf veri; arka iş parçacığında [AyrintiKurucu] kurar.
 *
 * - [kayit]: levhadaki kayıt (renk, çizim, hâl, örnek tarihi, tamamlanabilirlik). Eylemler bunu hedefler: tekrarda
 *   açılan örnek ([BugunKaydi.ornekTarihi]); örneksiz seride tamamlama ve iptal yoktur (G2).
 * - [zaman]: "Bugün, 13:00–21:00" (örnekte örneğin günü), [tekrar]: "Her gün".
 * - v3 alanları yalnız okunur: [fotograflar], [baglantilar], [bolge] (yalnız ad), [varis], [ertelenen].
 */
@Immutable
data class AyrintiModeli(
    val kayitId: String,
    /** İstenen örnek (`yyyy-MM-dd`; ekranın anahtarı). Hedeflenen örnek [kayit]'ın `ornekTarihi`'dir (tekrarsızda yok). */
    val ornekTarihi: String?,
    val durum: AyrintiDurumu,
    val kayit: BugunKaydi?,
    val baslik: String,
    val zaman: String?,
    val tekrar: String? = null,
    val tur: KayitTuru? = null,
    val silindi: Boolean = false,
    val not: String? = null,
    val fotograflar: List<AyrintiEki> = emptyList(),
    val baglantilar: List<AyrintiBaglantisi> = emptyList(),
    val hatirlatmalar: List<String> = emptyList(),
    /** Varış hatırlatmasının hap'ları: "Varınca", "Çıkınca". */
    val varis: List<String> = emptyList(),
    /** Varış penceresi: "09:00–18:00 arası". */
    val varisPenceresi: String? = null,
    val bolge: String? = null,
    val ekleyen: AyrintiEkleyen? = null,
    val retler: List<AyrintiReti> = emptyList(),
    val ertelenen: Boolean = false,
    /** Kuyruktaki değişikliğin okunuşu ("PC'ye gönderiliyor"). */
    val bekleyen: String? = null,
    val gecmis: AyrintiGecmisi = AyrintiGecmisi(),
    /** Seri ayrıntıdan kapatılamaz (G2): neden. */
    val seriUyarisi: String? = null,
    val eylemler: Set<AyrintiEylemi> = emptySet(),
    val okumaHatasi: String? = null,
) {
    val hal: LevhaHali? get() = kayit?.hal
    val taslak: Boolean get() = hal == LevhaHali.TASLAK
    val bitti: Boolean get() = hal == LevhaHali.BITTI
    val iptal: Boolean get() = kayit?.iptal == true
    val tekrarli: Boolean get() = kayit?.tekrar == true
    val kapakEki: AyrintiEki? get() = fotograflar.firstOrNull { it.kapak }

    /** Başlığın altındaki satır: zaman, tekrar ve taslakta "asistan önerdi" (§3.7). */
    val zamanSatiri: String?
        get() {
            val parcalar = listOfNotNull(zaman, tekrar?.let { if (zaman == null) it else it.lowercase(TR) })
            val s = parcalar.joinToString(" · ")
            return when {
                taslak && s.isEmpty() -> "Asistan önerdi"
                taslak -> "$s, asistan önerdi"
                else -> s.ifEmpty { null }
            }
        }

    /** Başlığın üstündeki durum hap'ı. */
    val durumYazisi: String?
        get() = when {
            silindi -> "Silindi"
            taslak -> "Asistan önerisi"
            iptal -> "İptal edildi"
            bitti -> "Tamamlandı"
            else -> null
        }

    companion object {
        /**
         * Çekirdek okunana dek: levhadaki kayıttan (ilk karede kapak levhanın renginde ve çiziminde büyüsün diye).
         * Levhanın zaman metni işaretler taşır ("13:00 @ İş yeri · 2 fotoğraf"); yalnız zamanı alınır.
         */
        fun onizlemeden(kayitId: String, ornekTarihi: String?, ozet: AyrintiOzeti?): AyrintiModeli {
            val k = ozet?.kayit?.takeIf { it.kayitId == kayitId }
                ?: return AyrintiModeli(kayitId, ornekTarihi, AyrintiDurumu.OKUNUYOR, null, "Kayıt okunuyor…", null)
            val zaman = k.zaman?.substringBefore(" · ")?.substringBefore(" @ ")?.takeIf { it.isNotBlank() }
            return AyrintiModeli(
                kayitId = kayitId,
                ornekTarihi = ornekTarihi,
                durum = AyrintiDurumu.OKUNUYOR,
                kayit = k.copy(ornekTarihi = ornekTarihi),
                baslik = k.baslik,
                zaman = listOfNotNull(ozet.yer, zaman).joinToString(", ").ifEmpty { null },
            )
        }

        fun bulunamadi(kayitId: String, ornekTarihi: String?) =
            AyrintiModeli(kayitId, ornekTarihi, AyrintiDurumu.BULUNAMADI, null, "Kayıt bulunamadı", "Silinmiş ya da henüz eşitlenmemiş olabilir.")
    }
}

private val TR: Locale = Locale.forLanguageTag("tr-TR")

/**
 * Ayrıntı modelinin kurucusu (saf; arka iş parçacığında). Okuma ve eylem kuralları tek yerde, test edilebilir.
 */
internal object AyrintiKurucu {

    /** Ret girdisi, eski servis yüzünden ertelenip kullanıcının attığı değişiklikse (`RetGirdisi.ertelenenAtildi`). */
    const val ERTELENEN_ATILDI = "Eren servisi eski olduğu için gönderilmeden atıldı."

    const val GECMIS_UYARISI = "Değişiklik geçmişi Eren servisinde durur; Eren servisine bağlıyken görüntülenebilir."

    /**
     * Seri (örneksiz tekrar) ayrıntıdan kapatılamaz (G2): çekirdek örneksiz durum değişikliğini serinin kendisine
     * uygular, gelecekteki bütün örnekler kapanırdı.
     */
    const val SERI_UYARISI = "Tekrarlayan iş: bitirmek için günü Bugün'den ya da takvimden aç."

    fun kur(
        kayitId: String,
        ornekTarihi: String?,
        g: KayitGorunumu?,
        okundu: Boolean,
        okumaHatasi: String?,
        onizleme: AyrintiOzeti?,
        simdi: ZonedDateTime,
        gonderim: Liste.Gonderim,
        retler: List<RetGirdisi>,
        gecmis: AyrintiGecmisi,
    ): AyrintiModeli {
        if (g == null) {
            return when {
                okumaHatasi != null -> AyrintiModeli.onizlemeden(kayitId, ornekTarihi, onizleme).copy(okumaHatasi = okumaHatasi)
                okundu -> AyrintiModeli.bulunamadi(kayitId, ornekTarihi)
                else -> AyrintiModeli.onizlemeden(kayitId, ornekTarihi, onizleme)
            }
        }
        val k = g.kayit
        val v3 = k.v3
        val bugun = simdi.toLocalDate()
        // Örnek yalnız tekrarlı kayıtta anlamlı; tekrarsız kayıtta verilen tarih yok sayılır.
        val ornek = ornekTarihi?.takeIf { k.tekrar != null }
        val durum = ornekDurumu(k, ornek)
        val hal = KayitKurucu.hal(durum, k.taslak)
        val zaman = zamanMetni(k, ornek, simdi)
        val levha = KayitKurucu.kur(
            g, anahtar = ornek?.let { "${k.kayitId}@$it" } ?: k.kayitId, zaman = zaman, hal = hal, gecti = false,
            ornekTarihi = ornek, gonderim = gonderim, durumMetni = KayitKurucu.durumMetni(durum),
            iptal = durum == KayitDurumu.IPTAL,
        ).let { lk ->
            // Levhadaki renk (komşu kuralıyla kaymış olabilir) çizim aynıysa korunur: kapak levhadan aynı renkte büyür.
            val renk = onizleme?.kayit?.takeIf { it.kayitId == k.kayitId && it.cizim == lk.cizim }?.renk ?: lk.renk
            val seri = lk.tekrar && ornek == null
            lk.copy(renk = renk, zaman = zaman, tamamlanabilir = lk.tamamlanabilir && !seri)
        }
        val seri = k.tekrar != null && ornek == null
        val ekler = v3.ekler.filter { it.mime.startsWith("image/") }
        return AyrintiModeli(
            kayitId = k.kayitId,
            // İstenen örnek (ekranın anahtarı); kaydın hedeflediği örnek levha kaydında (tekrarsızda yok sayılır).
            ornekTarihi = ornekTarihi,
            durum = AyrintiDurumu.HAZIR,
            kayit = levha,
            baslik = k.baslik,
            zaman = zaman,
            tekrar = k.tekrar?.let { tekrarMetni(it, bugun) },
            tur = k.tur,
            silindi = k.silindi,
            not = k.aciklama?.trim()?.takeIf { it.isNotEmpty() },
            fotograflar = ekler.mapIndexed { i, e ->
                val en = e.genislik
                val boy = e.yukseklik
                AyrintiEki(e.ekId, i + 1, ekler.size, if (en != null && boy != null && en > 0 && boy > 0) en.toFloat() / boy else null, e.kapak)
            },
            baglantilar = v3.baglantilar.map(::baglanti),
            hatirlatmalar = k.hatirlatmalar.map { EkranMetinleri.hatirlatma(it, bugun) },
            varis = v3.varis?.let { v -> listOfNotNull("Varınca", "Çıkınca".takeIf { v.cikista }) }.orEmpty(),
            varisPenceresi = v3.varis?.pencere?.let { "${it.bas}–${it.bit} arası" },
            bolge = v3.bolge?.trim()?.takeIf { it.isNotEmpty() },
            ekleyen = AyrintiEkleyen(
                metin = if (KokenNotu.bildirimden(k.kaynak)) KokenNotu.METIN else Liste.kaynakMetni(k.kaynak),
                alinti = k.kaynak.alinti?.trim()?.takeIf { it.isNotEmpty() },
                eklendi = "Eklendi: " + EkranMetinleri.goreliAn(k.olusturmaMs, simdi.toInstant().toEpochMilli(), simdi.zone),
                otomatik = Liste.otomatikMi(k.kaynak),
                koken = KokenNotu.bildirimden(k.kaynak),
            ),
            retler = retler.filter { it.kayitId == k.kayitId }.map { r ->
                AyrintiReti(
                    islemId = r.islemId,
                    baslik = "${EkranMetinleri.islem(r.islem)} Eren servisine gönderilemedi",
                    neden = if (r.ertelenenAtildi) ERTELENEN_ATILDI else EkranMetinleri.retNedeni(r.neden),
                    zaman = EkranMetinleri.goreliAn(r.tsMs, simdi.toInstant().toEpochMilli(), simdi.zone),
                    duzeltilebilir = r.govde != null && !r.ertelenenAtildi,
                )
            },
            ertelenen = g.ertelenen,
            bekleyen = gonderim.okunus.takeIf { g.bekleyen },
            gecmis = gecmis,
            seriUyarisi = SERI_UYARISI.takeIf { seri && !k.silindi && !k.taslak && k.tur != KayitTuru.NOT },
            eylemler = eylemler(k, hal, levha.tamamlanabilir),
        )
    }

    /** Hangi eylemler görünür. Silinende yalnız geri yükleme; taslakta onay/vazgeç/düzenle; seride tamamlama yok (G2). */
    fun eylemler(k: AjandaKaydi, hal: LevhaHali, tamamlanabilir: Boolean): Set<AyrintiEylemi> = when {
        k.silindi -> setOf(AyrintiEylemi.GERI_YUKLE)
        k.taslak -> setOf(AyrintiEylemi.ONAYLA, AyrintiEylemi.VAZGEC, AyrintiEylemi.DUZENLE)
        else -> buildSet {
            add(AyrintiEylemi.DUZENLE)
            add(AyrintiEylemi.SIL)
            if (tamamlanabilir) {
                if (hal == LevhaHali.ACIK) {
                    add(AyrintiEylemi.TAMAMLA)
                    add(AyrintiEylemi.IPTAL)
                } else {
                    add(AyrintiEylemi.YENIDEN_AC)
                }
            }
        }
    }

    /** Kaydın (tekrarda [ornek] örneğinin) durumu: kapalı seri bütün örnekleriyle kapalı. */
    fun ornekDurumu(k: AjandaKaydi, ornek: String?): KayitDurumu = when {
        k.durum != KayitDurumu.ACIK || ornek == null -> k.durum
        else -> when (k.ornekler.firstOrNull { it.tarih == ornek }?.durum) {
            OrnekDurumu.TAMAM -> KayitDurumu.TAMAM
            OrnekDurumu.IPTAL -> KayitDurumu.IPTAL
            null -> KayitDurumu.ACIK
        }
    }

    /**
     * Başlığın zaman satırı: "Bugün, 13:00–21:00", "Yarın, akşam", "Cuma, 20 Mart, tüm gün", "12 Mar – 15 Mar",
     * belirsizde kullanıcının sözü, zamansızda "Tarihsiz". Tekrarda gün açılan örneğin günüdür ([ornek]); örneksiz
     * seride gün yazılmaz ("22:00–02:00", tekrar metni yanında).
     */
    fun zamanMetni(k: AjandaKaydi, ornek: String?, simdi: ZonedDateTime): String? {
        val z = k.zaman ?: return "Tarihsiz"
        if (z is AjandaZamani.Belirsiz) return "“${z.ifade}”"
        val bugun = simdi.toLocalDate()
        val kn = Liste.konum(z, simdi.zone) ?: return null
        if (z is AjandaZamani.Donem) {
            return "${EkranMetinleri.kisaTarih(kn.ilkGun, bugun)} – ${EkranMetinleri.kisaTarih(kn.sonGun, bugun)}"
        }
        val gun = ornek?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: kn.ilkGun
        val saat = kn.saat
        val parca = when {
            saat != null -> {
                val bas = EkranMetinleri.saat(saat)
                val sure = (z as? AjandaZamani.An)?.sureDk
                if (sure != null && sure > 0) "$bas–${EkranMetinleri.saat(saat.plusMinutes(sure.toLong()))}" else bas
            }
            kn.gunBolumu != null -> EkranMetinleri.gunBolumu(kn.gunBolumu)
            else -> "tüm gün"
        }
        val kendi = kn.kendiSaati?.let { " ($it)" } ?: ""
        // Seride (örneksiz tekrar) gün yazılmaz: çapa günü "ne zaman"ı söylemez, tekrar metni söyler.
        val etiket = if (k.tekrar != null && ornek == null) null else gunEtiketi(gun, bugun)
        return listOfNotNull(etiket, parca + kendi).joinToString(", ").replaceFirstChar { it.titlecase(TR) }
    }

    /** "Bugün" / "Yarın" / "Dün", değilse "Cuma, 20 Mart". */
    fun gunEtiketi(t: LocalDate, bugun: LocalDate): String =
        EkranMetinleri.goreliGun(t, bugun)?.replaceFirstChar { it.titlecase(TR) } ?: EkranMetinleri.uzunTarih(t, bugun)

    private val KISA_GUN = mapOf(
        HaftaGunu.PZT to "Pzt", HaftaGunu.SAL to "Sal", HaftaGunu.CAR to "Çar", HaftaGunu.PER to "Per",
        HaftaGunu.CUM to "Cum", HaftaGunu.CMT to "Cmt", HaftaGunu.PAZ to "Paz",
    )

    /** "Her gün", "2 haftada bir (Pzt, Per)", "Her ay · 10 kez", "Her yıl · bitiş 31 Ara". */
    fun tekrarMetni(t: Tekrar, bugun: LocalDate): String {
        val n = t.aralik.coerceAtLeast(1)
        val temel = when (t.siklik) {
            TekrarSikligi.GUNLUK -> if (n == 1) "Her gün" else "$n günde bir"
            TekrarSikligi.HAFTALIK -> if (n == 1) "Her hafta" else "$n haftada bir"
            TekrarSikligi.AYLIK -> if (n == 1) "Her ay" else "$n ayda bir"
            TekrarSikligi.YILLIK -> if (n == 1) "Her yıl" else "$n yılda bir"
        }
        val gunler = t.gunler?.takeIf { it.isNotEmpty() }?.joinToString(", ") { KISA_GUN.getValue(it) }?.let { " ($it)" } ?: ""
        val bitis = t.bitisTarihi?.let { b ->
            runCatching { LocalDate.parse(b) }.getOrNull()?.let { " · bitiş ${EkranMetinleri.kisaTarih(it, bugun)}" }
        } ?: ""
        val adet = t.adet?.let { " · $it kez" } ?: ""
        return temel + gunler + bitis + adet
    }

    private val HARITA_ALANLARI = listOf(
        "maps.google.com", "maps.app.goo.gl", "maps.apple.com", "openstreetmap.org", "waze.com", "here.com", "harita.yandex.com.tr",
    )
    private val BELGE_ALANLARI = listOf("docs.google.com", "drive.google.com", "dropbox.com", "onedrive.live.com", "1drv.ms")
    private val ACILABILIR = setOf("http", "https", "geo", "mailto", "tel")

    private fun alanda(alan: String, liste: List<String>) = liste.any { alan == it || alan.endsWith(".$it") }

    /** Bağlantının adı, alanı ve türü. Ad yoksa alan adı; şeması bilinmeyen bağlantı açılmaz (yalnız gösterilir). */
    fun baglanti(b: AjandaBaglanti): AyrintiBaglantisi {
        val url = b.url.trim()
        val uri = runCatching { URI(url) }.getOrNull()
        val sema = uri?.scheme?.lowercase(Locale.ROOT)
        val alan = uri?.host?.lowercase(Locale.ROOT)?.removePrefix("www.")
        val yol = uri?.path?.lowercase(Locale.ROOT).orEmpty()
        val googleHarita = alan != null && (alan.startsWith("google.") || alan.contains(".google.")) && yol.startsWith("/maps")
        val yandexHarita = alan != null && alan.startsWith("yandex.") && (yol.startsWith("/harita") || yol.startsWith("/maps"))
        val tur = when {
            sema == "geo" -> BaglantiTuru.HARITA
            alan != null && (alanda(alan, HARITA_ALANLARI) || googleHarita || yandexHarita) -> BaglantiTuru.HARITA
            yol.endsWith(".pdf") || (alan != null && alanda(alan, BELGE_ALANLARI)) -> BaglantiTuru.BELGE
            else -> BaglantiTuru.SAYFA
        }
        val ad = b.baslik?.trim()?.takeIf { it.isNotEmpty() } ?: alan ?: url
        return AyrintiBaglantisi(url, ad, alan, tur, sema in ACILABILIR)
    }

    /** Geçmiş sayfası → satırlar ("az önce · Asistan (isteğinizle) · başlık değişti"). */
    fun gecmis(s: GecmisSayfasi?, istendi: Boolean, kullanilamaz: String?, simdi: ZonedDateTime): AyrintiGecmisi {
        if (!istendi) return AyrintiGecmisi()
        if (s == null) return AyrintiGecmisi(istendi = true, yukleniyor = kullanilamaz == null, kullanilamaz = kullanilamaz)
        val ms = simdi.toInstant().toEpochMilli()
        return AyrintiGecmisi(
            istendi = true,
            satirlar = s.satirlar.map { EkranMetinleri.gecmisSatiri(it, ms, simdi.zone) },
            yukleniyor = s.yukleniyor,
            hata = if (s.hata != null) "Geçmiş alınamadı." else null,
            devami = s.devami,
            sonRev = s.satirlar.lastOrNull()?.rev,
            kullanilamaz = kullanilamaz,
        )
    }
}

/**
 * Sekmeli ayrıntı kararı (SAHNE.md §8.5, Tabela'dan). Belgenin kuralı "fotoğraf, bağlantı ve hatırlatmadan en az
 * ikisi doluysa sekmeli" idi; bu kural sıradan kayıtları da (1 fotoğraf + 1 hatırlatma, bir ekrana sığar) sekmelere
 * bölüp içeriği bir dokunuş arkasına saklıyordu. **[Ö]** Ölçüye bağlandı: o koşul **ve** içeriğin tahmini boyu
 * görünür alanın [ESIK] katını geçiyorsa sekmeli. Fotoğraflar yatay şerit olduğundan sayıları boyu büyütmez; boyu
 * uzatan bağlantı satırları ve uzun nottur.
 */
object AyrintiDuzeni {
    const val ESIK = 2.0f

    /** İçeriğin (kapak ve başlık hariç) tahmini boyu, dp. [genislik] içerik genişliği, [yazi] yazı ölçeği. */
    fun icerikBoyu(m: AyrintiModeli, genislik: Float, yazi: Float): Float {
        val bolum = 24f + 30f * yazi
        var boy = 0f
        m.not?.let { n ->
            val satirBasina = (genislik / (8.6f * yazi)).coerceAtLeast(10f)
            val satir = n.lines().sumOf { s -> ceil((s.length.coerceAtLeast(1)) / satirBasina).toInt() }
            boy += bolum + satir * 25.5f * yazi
        }
        if (m.fotograflar.isNotEmpty()) boy += bolum + genislik * 0.72f * 0.75f + 14f
        if (m.baglantilar.isNotEmpty()) {
            val kart = (genislik - 10f) / 2f * 0.62f + 52f * yazi
            boy += bolum + ceil(m.baglantilar.size / 2f) * (kart + 10f)
        }
        val hap = m.hatirlatmalar.size + m.varis.size
        if (hap > 0) boy += bolum + ceil(hap / 2.5f) * 50f
        if (m.bolge != null) boy += 24f + 108f
        boy += m.retler.size * (24f + 130f * yazi) + if (m.ertelenen) 24f + 120f * yazi else 0f
        boy += bolum + 90f * yazi // ekleyen
        boy += bolum + 48f // geçmiş
        return boy
    }

    fun sekmeli(m: AyrintiModeli, genislik: Float, gorunurBoy: Float, yazi: Float): Boolean {
        val dolu = listOf(m.fotograflar.isNotEmpty(), m.baglantilar.isNotEmpty(), m.hatirlatmalar.isNotEmpty() || m.varis.isNotEmpty()).count { it }
        return dolu >= 2 && icerikBoyu(m, genislik, yazi) > ESIK * gorunurBoy
    }
}
