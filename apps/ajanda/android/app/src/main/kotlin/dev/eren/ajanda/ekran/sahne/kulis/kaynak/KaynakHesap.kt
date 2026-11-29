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

/** Kaynaklar bölümünün saf hesabı: modelden satırlar, dönüşte neyin değiştiği. */
object KaynakHesap {
    /** §5.11 sırası. */
    val SIRA = listOf(Kaynak.AJANDA, Kaynak.EKRAN, Kaynak.ADIM, Kaynak.SARJ)

    fun hali(k: KulisKaynaklari, kaynak: Kaynak): KaynakHali = when (kaynak) {
        Kaynak.AJANDA -> KaynakHali.ACIK
        Kaynak.EKRAN -> k.kullanim
        Kaynak.ADIM -> k.adim
        Kaynak.SARJ -> k.sarj
    }

    /** Kaynağın depodaki ilk verisinin günü (yerel gün); veri yoksa `null`. */
    fun ilkGun(k: KulisKaynaklari, kaynak: Kaynak, dilim: ZoneId): LocalDate? =
        k.ham.firstOrNull { it.kaynak == kaynak }?.ilkVeriMs?.let { Instant.ofEpochMilli(it).atZone(dilim).toLocalDate() }

    fun satirlar(k: KulisKaynaklari, adimReddedildi: Boolean, bugun: LocalDate, dilim: ZoneId): List<KaynakSatiri> =
        SIRA.map { satir(k, it, adimReddedildi, bugun, dilim) }

    fun satir(k: KulisKaynaklari, kaynak: Kaynak, adimReddedildi: Boolean, bugun: LocalDate, dilim: ZoneId): KaynakSatiri {
        val hal = hali(k, kaynak)
        val beri = ilkGun(k, kaynak, dilim)?.let { KaynakMetni.nedenBeri(it, bugun) }
        val izinli = kaynak == Kaynak.EKRAN || kaynak == Kaynak.ADIM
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
        Kaynak.AJANDA -> k
    }
}
