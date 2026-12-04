package dev.eren.ajanda.ekran.sahne.kulis.kaynak

import androidx.compose.runtime.Immutable
import dev.eren.ajanda.ekran.sahne.kulis.KaynakHali
import dev.eren.ajanda.ekran.sahne.kulis.KulisKaynaklari
import dev.eren.ajanda.ekran.sahne.kulis.KulisMetin
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.TurkceMetin
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Bir kaynak satırının sağındaki (ya da altındaki) denetim (§5.11 "Sağda" sütunu). */
enum class Denetim {
    /** Ajanda: `kucuk` "her zaman açık"; değiştirilemez. */
    HER_ZAMAN,

    /** İzin var: açma/kapama anahtarı. */
    ANAHTAR,

    /** Telefon kullanımı izni yok: "Ayarlardan izin ver" (kullanım erişimi sayfası; çalışma anı penceresi yok). */
    AYARLARDAN_IZIN_VER,

    /** Adım izni hiç sorulmadı ya da yeniden sorulabilir: "İzin ver" (sistem penceresi). */
    IZIN_VER,

    /** Adım izni reddedildi (pencere artık çıkmıyor ya da çıkması beklenmiyor): "Ayarları aç". */
    AYARLARI_AC,

    /** Bu telefonda kaynak yok: denetim yok, yalnız açıklama. */
    YOK,

    /** Bilgisayar kaynağı, telefon Eren servisiyle eşleşmemiş: "Eren servisiyle eşleş". */
    ESLES,
}

/**
 * Bir kaynak satırının bütün hâli (saf; çizim [KaynakKarti]'nda).
 * @property acik anahtarın konumu ve kaynağın şimdi toplanıp toplanmadığı.
 * @property durum açıklamanın altındaki `kucuk` satır (ne zamandan beri, kapalı, reddedildi, cihazda yok); yoksa `null`.
 * @property geriAlinabilir izin verilmiş ve sistemde geri alınabilir: "İzni Ayarlar'dan geri al" bağlantısı.
 * @property murekkepli gravür tam mürekkep (kaynak toplanıyor); değilse solgun (§5.11'in sessiz dili, yazıyla da söylenir).
 */
@Immutable
data class KaynakSatiri(
    val kaynak: Kaynak,
    val ad: String,
    val aciklama: String,
    val denetim: Denetim,
    val acik: Boolean,
    val durum: String?,
    val geriAlinabilir: Boolean,
    val murekkepli: Boolean,
    /** İzin yolunun adımları (çalan medya: bildirim erişimi ve gerekirse kısıtlı ayar); yoksa boş. */
    val adimlar: List<String> = emptyList(),
    /** İkinci (bağlantı görünümlü) düğmenin yazısı: "Uygulama bilgisini aç"; yoksa `null`. */
    val ikinciDugme: String? = null,
    /** Satırın altındaki ikinci anahtar (çalan medya: adları sakla); yalnız kaynak toplanıyorken. */
    val altAnahtar: AltAnahtar? = null,
    /** Son bir günde hangi uygulamadan ne geldiğinin dökümü (çalan medya); yoksa `null`. */
    val teshis: String? = null,
) {
    /** TalkBack'in satır okuması (§12): ad, açıklama, durum; ajandada "her zaman açık". Anahtar durumu ayrıca söylenir. */
    val erisim: String
        get() = listOfNotNull(
            "$ad.",
            aciklama,
            durum,
            if (denetim == Denetim.HER_ZAMAN) TurkceMetin.buyukBasla(KulisMetin.HER_ZAMAN_ACIK) + "." else null,
        ).joinToString(" ")
}

/** Kaynak satırının ikinci anahtarı. [aciklama] anahtarın altındaki `kucuk` satır. */
@Immutable
data class AltAnahtar(val ad: String, val acik: Boolean, val aciklama: String)

/** Kaynaklar bölümünün saf hesabı: modelden satırlar, dönüşte neyin değiştiği. */
object KaynakHesap {
    /** §5.11 sırası; çalan medya telefon kaynaklarının sonunda (KULIS-KAYNAKLAR.md §7.7). */
    val SIRA = listOf(Kaynak.AJANDA, Kaynak.EKRAN, Kaynak.ADIM, Kaynak.SARJ, Kaynak.MEDYA, Kaynak.BILDIRIM)

    fun hali(k: KulisKaynaklari, kaynak: Kaynak): KaynakHali = when (kaynak) {
        Kaynak.AJANDA -> KaynakHali.ACIK
        Kaynak.EKRAN -> k.kullanim
        Kaynak.ADIM -> k.adim
        Kaynak.SARJ -> k.sarj
        Kaynak.MEDYA -> k.medya
        Kaynak.BILDIRIM -> bildirimHali(k)
        // Bilgisayar satırı bu listede değil: hâli kanalın durumundan ([PcDurumu], [PcSatiri]) ayrı okunur.
        Kaynak.PC -> KaynakHali.CIHAZDA_YOK
    }

    /** Kaynağın depodaki ilk verisinin günü (yerel gün); veri yoksa `null`. */
    fun ilkGun(k: KulisKaynaklari, kaynak: Kaynak, dilim: ZoneId): LocalDate? =
        k.ham.firstOrNull { it.kaynak == kaynak }?.ilkVeriMs?.let { Instant.ofEpochMilli(it).atZone(dilim).toLocalDate() }

    /** Bu yapıda çalan medya kaynağı var mı (yoksa satırı çizilmez, silme dökümü onu saymaz). */
    fun medyaVar(k: KulisKaynaklari): Boolean = k.medya != KaynakHali.CIHAZDA_YOK

    /**
     * Bildirim sayıları kaynağının hâli, motorun durumundan ([KulisKaynaklari.ham]); durumu hiç bildirilmemişse (bu yapıda
     * yok, eski örnekler) [KaynakHali.CIHAZDA_YOK]: satırı çizilmez.
     */
    fun bildirimHali(k: KulisKaynaklari): KaynakHali =
        k.ham.firstOrNull { it.kaynak == Kaynak.BILDIRIM }?.let { KaynakHali.durumdan(it) } ?: KaynakHali.CIHAZDA_YOK

    /** Bu yapıda bildirim sayıları kaynağı var mı (yoksa satırı çizilmez, silme dökümü onu saymaz). */
    fun bildirimVar(k: KulisKaynaklari): Boolean = bildirimHali(k) != KaynakHali.CIHAZDA_YOK

    /**
     * Satırlar, [SIRA] ile. Çalan medya bu yapıda yoksa satırı hiç çizilmez (öteki kaynakların "bu telefonda yok"
     * satırı durur: adım sayacı olmayan telefon bunu bilmeli).
     */
    fun satirlar(k: KulisKaynaklari, adimReddedildi: Boolean, bugun: LocalDate, dilim: ZoneId, kisitliAyar: Boolean = false): List<KaynakSatiri> =
        SIRA.filter { (it != Kaynak.MEDYA || medyaVar(k)) && (it != Kaynak.BILDIRIM || bildirimVar(k)) }.map { satir(k, it, adimReddedildi, bugun, dilim, kisitliAyar) }

    fun satir(k: KulisKaynaklari, kaynak: Kaynak, adimReddedildi: Boolean, bugun: LocalDate, dilim: ZoneId, kisitliAyar: Boolean = false): KaynakSatiri {
        val hal = hali(k, kaynak)
        val beri = ilkGun(k, kaynak, dilim)?.let { KaynakMetni.nedenBeri(it, bugun) }
        val izinli = kaynak == Kaynak.EKRAN || kaynak == Kaynak.ADIM || kaynak == Kaynak.MEDYA
        if (kaynak == Kaynak.MEDYA) medyaSatiri(k, hal, beri, bugun, dilim, kisitliAyar)?.let { return it }
        if (kaynak == Kaynak.BILDIRIM) return bildirimSatiri(k, hal, beri, bugun, dilim, kisitliAyar)
        fun s(denetim: Denetim, acik: Boolean, durum: String?, geriAl: Boolean = false) = KaynakSatiri(
            kaynak = kaynak,
            ad = KaynakMetni.ad(kaynak),
            aciklama = KaynakMetni.aciklama(kaynak),
            denetim = denetim,
            acik = acik,
            durum = durum,
            geriAlinabilir = geriAl,
            murekkepli = acik,
        )
        if (kaynak == Kaynak.AJANDA) return s(Denetim.HER_ZAMAN, true, beri)
        return when (hal) {
            KaynakHali.ACIK -> s(Denetim.ANAHTAR, true, beri ?: KaynakMetni.HENUZ_YOK, geriAl = izinli)
            KaynakHali.KAPALI -> s(Denetim.ANAHTAR, false, KaynakMetni.KAPALI, geriAl = izinli)
            KaynakHali.CIHAZDA_YOK -> s(Denetim.YOK, false, KaynakMetni.cihazdaYok(kaynak))
            KaynakHali.IZIN_YOK -> when (kaynak) {
                // Verisi varken izin yok: izin sistemden geri alınmış. Satır bunu söyler; izin yeniden verilebilir,
                // toplanmış olan bölümün altından silinebilir.
                Kaynak.EKRAN -> s(Denetim.AYARLARDAN_IZIN_VER, false, if (beri != null) KaynakMetni.IZIN_KAPATILDI else KaynakMetni.KULLANIM_YOLU)
                Kaynak.ADIM ->
                    if (adimReddedildi) s(Denetim.AYARLARI_AC, false, KaynakMetni.REDDEDILDI)
                    else s(Denetim.IZIN_VER, false, null)
                // Şarj izin istemez; "izin yok" yalnız motor bu kaynağı hiç bildirmediyse olur: kapalı anahtar.
                else -> s(Denetim.ANAHTAR, false, KaynakMetni.KAPALI)
            }
        }
    }

    /**
     * Çalan medyanın kendine özgü hâlleri (toplanıyor ya da izin yok); öteki hâllerde `null` (genel satır).
     * - Toplanıyor: durum dinleyicinin bağlantısını söyler (bağlı değilse kapsam boşluğu, §4.1), altında "adları sakla"
     *   anahtarı ve son bir günün dökümü.
     * - İzin yok: iznin ne için kullanıldığı ve verme yolunun adımları; veri varken izin kapatılmışsa o söylenir.
     */
    private fun medyaSatiri(k: KulisKaynaklari, hal: KaynakHali, beri: String?, bugun: LocalDate, dilim: ZoneId, kisitliAyar: Boolean): KaynakSatiri? {
        val ham = k.ham.firstOrNull { it.kaynak == Kaynak.MEDYA }
        val m = ham?.medya
        fun s(denetim: Denetim, acik: Boolean, durum: String?) = KaynakSatiri(
            kaynak = Kaynak.MEDYA,
            ad = KaynakMetni.ad(Kaynak.MEDYA),
            aciklama = KaynakMetni.aciklama(Kaynak.MEDYA),
            denetim = denetim,
            acik = acik,
            durum = durum,
            geriAlinabilir = acik,
            murekkepli = acik,
        )
        return when (hal) {
            KaynakHali.ACIK -> {
                val durum = when {
                    m == null -> beri ?: KaynakMetni.HENUZ_YOK
                    !m.bagli -> m.sonGorulmeMs?.let { KaynakMetni.dinleyiciKopuk(it, bugun, dilim) } ?: KaynakMetni.DINLEYICI_BEKLENIYOR
                    else -> beri ?: KaynakMetni.MEDYA_HENUZ_YOK
                }
                val adlar = m?.adlarSaklaniyor ?: true
                s(Denetim.ANAHTAR, true, durum).copy(
                    altAnahtar = AltAnahtar(KaynakMetni.ADLARI_SAKLA, adlar, if (adlar) KaynakMetni.ADLAR_ACIK else KaynakMetni.ADLAR_KAPALI),
                    teshis = m?.let { KaynakMetni.medyaTeshisi(it.uygulamalar, it.adlarSaklaniyor) },
                )
            }
            KaynakHali.IZIN_YOK -> {
                val durum = if (beri != null) KaynakMetni.bildirimErisimiKapandi(ham?.sonToplamaMs, bugun, dilim) else KaynakMetni.MEDYA_IZIN_GEREKLI
                s(Denetim.AYARLARDAN_IZIN_VER, false, durum).copy(
                    adimlar = listOfNotNull(KaynakMetni.MEDYA_ADIM_1, if (kisitliAyar) KaynakMetni.MEDYA_ADIM_KISITLI else null),
                    ikinciDugme = if (kisitliAyar) KaynakMetni.UYGULAMA_BILGISINI_AC else null,
                )
            }
            else -> null
        }
    }

    /**
     * Bildirim sayılarının satırı (EZBER.md §3.2, §8.7). Varsayılan kapalıdır: izin verilince anahtar kapalı gelir ve
     * sayım kullanıcı açınca başlar.
     * - Toplanıyor: durum dinleyicinin bağlantısını söyler (bağlı değilse o aradan sonrası bilinmiyor), altında son bir
     *   günün sayımı ve adların ömrü.
     * - İzin yok: iznin ne için kullanıldığı ve verme yolu; veri varken izin kapatılmışsa ne zamandan beri sayılmadığı.
     * - Kapalı: veri yoksa anahtarın ne başlatacağı; varsa öteki kaynaklarla aynı söz.
     */
    private fun bildirimSatiri(k: KulisKaynaklari, hal: KaynakHali, beri: String?, bugun: LocalDate, dilim: ZoneId, kisitliAyar: Boolean): KaynakSatiri {
        val ham = k.ham.firstOrNull { it.kaynak == Kaynak.BILDIRIM }
        val b = ham?.bildirim
        fun s(denetim: Denetim, acik: Boolean, durum: String?) = KaynakSatiri(
            kaynak = Kaynak.BILDIRIM,
            ad = KaynakMetni.ad(Kaynak.BILDIRIM),
            aciklama = KaynakMetni.aciklama(Kaynak.BILDIRIM),
            denetim = denetim,
            acik = acik,
            durum = durum,
            geriAlinabilir = hal == KaynakHali.ACIK || hal == KaynakHali.KAPALI,
            murekkepli = acik,
        )
        return when (hal) {
            KaynakHali.ACIK -> {
                val durum = when {
                    b == null -> beri ?: KaynakMetni.HENUZ_YOK
                    !b.bagli -> b.sonGorulmeMs?.let { KaynakMetni.bildirimDinleyicisiKopuk(it, bugun, dilim) } ?: KaynakMetni.BILDIRIM_DINLEYICI_BEKLENIYOR
                    else -> beri ?: KaynakMetni.BILDIRIM_HENUZ_YOK
                }
                val teshis = listOfNotNull(b?.let { KaynakMetni.bildirimTeshisi(it.sonGunSayisi, it.sonGunKonusma) }, KaynakMetni.BILDIRIM_ADLAR)
                s(Denetim.ANAHTAR, true, durum).copy(teshis = teshis.joinToString(" "))
            }
            KaynakHali.KAPALI -> s(Denetim.ANAHTAR, false, if (beri != null) KaynakMetni.KAPALI else KaynakMetni.BILDIRIM_ILK_KAPALI)
            KaynakHali.IZIN_YOK -> s(
                Denetim.AYARLARDAN_IZIN_VER,
                false,
                if (beri != null) KaynakMetni.bildirimSayimiKapandi(ham?.sonToplamaMs, bugun, dilim) else KaynakMetni.BILDIRIM_IZIN_GEREKLI,
            ).copy(
                adimlar = listOfNotNull(KaynakMetni.BILDIRIM_ADIM_1, if (kisitliAyar) KaynakMetni.MEDYA_ADIM_KISITLI else null),
                ikinciDugme = if (kisitliAyar) KaynakMetni.UYGULAMA_BILGISINI_AC else null,
            )
            KaynakHali.CIHAZDA_YOK -> s(Denetim.YOK, false, KaynakMetni.cihazdaYok(Kaynak.BILDIRIM))
        }
    }

    /** İki okuma arasında hâli değişen kaynaklar (dönüşte Kulis'i yenilemek için). */
    fun degisenler(eski: KulisKaynaklari, yeni: KulisKaynaklari): Set<Kaynak> =
        SIRA.filter { hali(eski, it) != hali(yeni, it) }.toSet()

    /** İzni yeni verilen kaynaklar: önce izin yoktu, şimdi toplanıyor ("açıldı" el notu; anahtarla açmak sayılmaz). */
    fun izniGelenler(eski: KulisKaynaklari, yeni: KulisKaynaklari): Set<Kaynak> =
        SIRA.filter { hali(eski, it) == KaynakHali.IZIN_YOK && hali(yeni, it) == KaynakHali.ACIK }.toSet()

    /** Bir kaynağın hâli değişmiş kopya (anahtar hemen yer değiştirsin; gerçeği sonraki okuma söyler). */
    fun degistir(k: KulisKaynaklari, kaynak: Kaynak, hal: KaynakHali): KulisKaynaklari = when (kaynak) {
        Kaynak.EKRAN -> k.copy(kullanim = hal)
        Kaynak.ADIM -> k.copy(adim = hal)
        Kaynak.SARJ -> k.copy(sarj = hal)
        Kaynak.MEDYA -> k.copy(medya = hal)
        // Bildirimin hâli motorun durumundan okunur: anahtar yalnız açıklığı değiştirir.
        Kaynak.BILDIRIM -> if (hal == KaynakHali.ACIK || hal == KaynakHali.KAPALI) {
            k.copy(ham = k.ham.map { d -> if (d.kaynak == Kaynak.BILDIRIM) d.copy(acik = hal == KaynakHali.ACIK) else d })
        } else {
            k
        }
        Kaynak.AJANDA -> k
        Kaynak.PC -> k
    }

    /** "Adları sakla" anahtarı hemen yer değiştirsin diye: medya durumunun ad saklaması değişmiş kopya. */
    fun adlariDegistir(k: KulisKaynaklari, sakla: Boolean): KulisKaynaklari = k.copy(
        ham = k.ham.map { d -> if (d.kaynak == Kaynak.MEDYA && d.medya != null) d.copy(medya = d.medya.copy(adlarSaklaniyor = sakla)) else d },
    )
}
