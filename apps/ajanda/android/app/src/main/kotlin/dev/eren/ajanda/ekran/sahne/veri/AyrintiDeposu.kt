package dev.eren.ajanda.ekran.sahne.veri

import androidx.compose.runtime.Stable
import dev.eren.ajanda.cekirdek.BaglantiAsamasi
import dev.eren.ajanda.cekirdek.BaglantiDurumu
import dev.eren.ajanda.cekirdek.CalismaKipi
import dev.eren.ajanda.cekirdek.Degisim
import dev.eren.ajanda.cekirdek.GecmisSayfasi
import dev.eren.ajanda.cekirdek.KayitDurumu
import dev.eren.ajanda.cekirdek.KayitGorunumu
import dev.eren.ajanda.cekirdek.RetGirdisi
import dev.eren.ajanda.ekran.CekirdekYuzu
import dev.eren.ajanda.ekran.EkranMetinleri
import dev.eren.ajanda.ekran.GeriAlma
import dev.eren.ajanda.ekran.IslemSonucu
import dev.eren.ajanda.ekran.KayitFormu
import dev.eren.ajanda.ekran.Liste
import dev.eren.ajanda.gozlem.GeriAlmaDurumu
import dev.eren.ajanda.gozlem.OtomatikMetni
import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * Bir kaydın (tekrarda bir örneğinin) ayrıntısının çekirdek konuşması. YALNIZ tek arka iş parçacığında.
 *
 * Okur: kaydın kendisi (`kayit`), ret listesinde ona ait girdiler, bağlantı (gönderim okunuşu ve geçmişin
 * istenebilirliği) ve istendiyse değişiklik geçmişi. Gözlemci bildiriminde yalnız etkileneni yeniden okur.
 */
internal class AyrintiDenetleyici(
    private val c: CekirdekYuzu,
    private val saat: () -> ZonedDateTime,
    val kayitId: String,
    /** Açılan örnek (`yyyy-MM-dd`); `null`: tekrarsız kayıt ya da seri (G2). */
    val ornekTarihi: String?,
    private val onizleme: AyrintiOzeti?,
) {
    private var gorunum: KayitGorunumu? = null
    private var okundu = false
    private var hata: String? = null
    private var retler: List<RetGirdisi> = emptyList()
    private var adresVar = false
    private var baglanti: BaglantiDurumu? = null
    private var kip: CalismaKipi? = null
    private var gecmisIstendi = false
    private var gecmisKullanilamaz: String? = null
    private var gecmisSayfasi: GecmisSayfasi? = null

    fun hepsiniOku() {
        baglantiOku()
        kayitOku()
        retOku()
        if (gecmisIstendi) gecmisOku()
    }

    fun degisti(d: Degisim) {
        if (d.tumu || d.baglanti || d.eslesme || d.retListesi) baglantiOku()
        if (d.tumu || kayitId in d.kayitlar) kayitOku()
        if (d.tumu || d.retListesi) retOku()
        if (gecmisIstendi && (d.tumu || kayitId in d.gecmis || kayitId in d.kayitlar)) gecmisOku()
    }

    private fun kayitOku() {
        try {
            gorunum = c.kayit(kayitId)
            hata = null
        } catch (e: Exception) {
            hata = KayitFormu.hataMesaji(e).mesaj
        }
        okundu = true
    }

    private fun retOku() {
        try {
            retler = c.retListesi().filter { it.kayitId == kayitId }
        } catch (_: Exception) {
            // Ret kartı eski hâliyle kalır.
        }
    }

    private fun baglantiOku() {
        try {
            adresVar = c.baglantiAdresi() != null
            baglanti = c.baglantiDurumu()
            kip = c.kip()
        } catch (_: Exception) {
            // Gönderim okunuşu eski hâliyle kalır.
        }
    }

    private fun gecmisOku() {
        gecmisSayfasi = try {
            c.gecmis(kayitId)
        } catch (_: Exception) {
            gecmisSayfasi
        }
    }

    /** Geçmiş PC'de durur: yerel kipte ya da PC'ye canlı bağlıyken istenebilir (eski ayrıntıyla aynı kural). */
    private fun gecmisIstenebilir(): Boolean = kip == CalismaKipi.YEREL || baglanti?.asama == BaglantiAsamasi.CANLI

    /** Geçmişi (ya da [onceRev]'den eskisini) ister; bağlı değilse nedeni modelde söylenir. */
    fun gecmisIste(onceRev: Long?) {
        gecmisIstendi = true
        baglantiOku()
        if (!gecmisIstenebilir()) {
            gecmisKullanilamaz = AyrintiKurucu.GECMIS_UYARISI
            return
        }
        gecmisKullanilamaz = null
        try {
            c.gecmisIste(kayitId, onceRev)
        } catch (e: Exception) {
            gecmisKullanilamaz = KayitFormu.hataMesaji(e).mesaj
        }
        gecmisOku()
    }

    fun model(): AyrintiModeli {
        val simdi = saat()
        return AyrintiKurucu.kur(
            kayitId = kayitId,
            ornekTarihi = ornekTarihi,
            g = gorunum,
            okundu = okundu,
            okumaHatasi = hata,
            onizleme = onizleme,
            simdi = simdi,
            gonderim = Liste.Gonderim.hesapla(adresVar, baglanti?.asama),
            retler = retler,
            gecmis = AyrintiKurucu.gecmis(gecmisSayfasi, gecmisIstendi, gecmisKullanilamaz, simdi),
        )
    }
}

/**
 * Ayrıntının işlemleri (saf; arka iş parçacığında). Tamamlama ve yeniden açma [KayitKurucu.tamamla]'dadır; burada
 * iptal, silme ve geri yükleme. Hepsi açılan örneği hedefler; örneksiz seride iptal yapılmaz (G2).
 */
internal object AyrintiIslemleri {
    private fun kisa(s: String) = s.trim().let { if (it.length > 40) it.take(39) + "…" else it }

    private fun gunEki(k: BugunKaydi, bugun: LocalDate): String =
        k.ornekTarihi?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?.takeIf { it != bugun }
            ?.let { " (${EkranMetinleri.kisaTarih(it, bugun)})" } ?: ""

    fun iptal(c: CekirdekYuzu, k: BugunKaydi, bugun: LocalDate): IslemSonucu {
        if (k.tekrar && k.ornekTarihi == null) return IslemSonucu(KayitKurucu.SERI_UYARISI, hata = true)
        return KayitKurucu.yap {
            val onceki = KayitKurucu.cekirdektekiDurum(c, k.kayitId, k.ornekTarihi) ?: when {
                k.hal != LevhaHali.BITTI -> KayitDurumu.ACIK
                k.iptal -> KayitDurumu.IPTAL
                else -> KayitDurumu.TAMAM
            }
            c.durumDegistir(k.kayitId, KayitDurumu.IPTAL, k.ornekTarihi)
            IslemSonucu(
                "İptal edildi: ${kisa(k.baslik)}${gunEki(k, bugun)}",
                GeriAlma.Durum(k.kayitId, onceki, k.ornekTarihi).takeIf { onceki != KayitDurumu.IPTAL },
            )
        }
    }

    /** Siler (tekrarda bütün seri; ekran önce sorar). Geri alma geri yükler. */
    fun sil(c: CekirdekYuzu, k: BugunKaydi): IslemSonucu = KayitKurucu.yap {
        c.sil(k.kayitId)
        IslemSonucu("“${kisa(k.baslik)}” silindi", GeriAlma.GeriYukle(k.kayitId))
    }

    fun geriYukle(c: CekirdekYuzu, kayitId: String, baslik: String): IslemSonucu = KayitKurucu.yap {
        c.geriYukle(kayitId)
        IslemSonucu("“${kisa(baslik)}” geri yüklendi", GeriAlma.Sil(kayitId))
    }

    fun retAt(c: CekirdekYuzu, islemId: String): IslemSonucu = KayitKurucu.yap {
        c.retAt(islemId)
        IslemSonucu("Gönderilemeyen değişiklik atıldı")
    }
}

/**
 * Kayıt ayrıntısının durum tutucusu ([KardesDepo]): Bugün deposu kurar ve yaşatır; gözlemci bildirimi ve yaşam
 * döngüsü (öne geliş, dakika) ondan gelir. Aynı anda bir ayrıntı vardır: [ac] onu seçer ve okur.
 *
 * Model `(kayitId, ornekTarihi)` taşır; ekran yalnız açtığı kayda ve örneğe ait modeli çizer (başka ayrıntının
 * bayat modeli bir an bile görünmez). Bütün eylemler açılan örneği hedefler (gece yarısını aşan tekrarda aynı gün
 * iki örnek olabilir; kimlikle "ilk satırı" seçmek yanlış günü kapatırdı).
 */
@Stable
class AyrintiDeposu internal constructor(ortam: DepoOrtami) :
    KardesDepo<AyrintiModeli>(ortam, AyrintiModeli(kayitId = "", ornekTarihi = null, durum = AyrintiDurumu.OKUNUYOR, kayit = null, baslik = "", zaman = null)) {

    // Yalnız arka iş parçacığında.
    private var den: AyrintiDenetleyici? = null

    // Yalnız ana iş parçacığında: son açılışın numarası.
    private var acilisNo = 0

    /**
     * [kayitId]'nin ([ornek]'teki örneğinin) ayrıntısını açar ve okur. [onizleme]: levhadaki kayıt (renk ve çizim
     * levhayla aynı kalsın; çekirdek okunana dek ilk kare). Ana iş parçacığından. Döner: bu açılışın numarası; ekran
     * kapanınca [kapandi]'ya verir.
     */
    fun ac(kayitId: String, ornek: LocalDate?, onizleme: AyrintiOzeti? = null): Int {
        val o = ornek?.toString()
        arkada {
            den = AyrintiDenetleyici(c, ortam.saat, kayitId, o, onizleme).also { it.hepsiniOku() }
            yayinla()
        }
        return ++acilisNo
    }

    /**
     * [no]'lu açılışın ekranı gitti. Depo tektir: A'nın kapanış hareketi sürerken B açılırsa A ekrandan B'den sonra
     * çıkar; A'nın gidişi B'yi görünmez yapmasın (B gözlemciden yenilenmez, "Geçmişi göster" yükleniyor kalırdı).
     * Yalnız son açılış gizler. Ana iş parçacığından.
     */
    fun kapandi(no: Int) {
        if (no == acilisNo) gizlendi()
    }

    override fun hepsiniOku() {
        den?.hepsiniOku()
    }

    override fun degisiklik(d: Degisim) {
        den?.degisti(d)
    }

    override fun kur(): AyrintiModeli = den?.model() ?: model.value

    private fun etki(id: String) = Degisim(listOf(id), false, false, false, false, emptyList())

    private fun beklenti(k: BugunKaydi, durum: KayitDurumu): (IslemSonucu) -> GeriAlmaBeklentisi? = { s ->
        if (s.geriAlma is GeriAlma.Durum) GeriAlmaBeklentisi(k.kayitId, k.ornekTarihi, durum) else null
    }

    /** İptal eder (açılan örneği); tostla geri alınır. Örneksiz seride hata tostu (G2). */
    fun iptal(k: BugunKaydi, bitince: () -> Unit = {}) =
        islem(bitince, etki(k.kayitId), beklenti(k, KayitDurumu.IPTAL)) { AyrintiIslemleri.iptal(c, k, ortam.saat().toLocalDate()) }

    /** Siler; tostla geri yüklenir. */
    fun sil(k: BugunKaydi, bitince: () -> Unit = {}) = islem(bitince, etki(k.kayitId)) { AyrintiIslemleri.sil(c, k) }

    /** Silinmiş kaydı geri yükler; tostla yeniden silinir. */
    fun geriYukle(kayitId: String, baslik: String, bitince: () -> Unit = {}) =
        islem(bitince, etki(kayitId)) { AyrintiIslemleri.geriYukle(c, kayitId, baslik) }

    /** Ret listesindeki girdiyi atar (geri alınamaz; ekran önce sorar). */
    fun retAt(islemId: String, bitince: () -> Unit = {}) =
        islem(bitince, Degisim(emptyList(), false, true, false, false, emptyList())) { AyrintiIslemleri.retAt(c, islemId) }

    /** Köken satırı "Geri al" sunabilir mi (uygulamada evet; testte ve önizlemede kapı verilmezse hayır). */
    val kokenGeriAlinabilir: Boolean get() = ortam.kokenGeriAlma != null

    /**
     * Kendiliğinden eklenen planı geri alır (EZBER.md §4.6 adım 4; [KokenGeriAlma]). [zorla] yanlışken kullanıcı kaydı
     * değiştirmişse hiçbir şey yapılmaz, [sonuc] [GeriAlmaDurumu.DEGISTIRILMIS] alır (ekran sorar, onaylanınca [zorla] ile
     * yeniden çağırır). Geri alınınca tost "Geri aldım: …" (kip kendini durdurduysa onun cümlesi); geri yükleme tostu
     * yok: geri alınan plan "Silinenler"den döner. [sonuc] ana iş parçacığında (`null`: hata, tostu çıktı).
     */
    fun kokenGeriAl(kayitId: String, zorla: Boolean, sonuc: (GeriAlmaDurumu?) -> Unit = {}) {
        val g = ortam.kokenGeriAlma ?: return
        ortam.arkada(reddedilirse = { ortam.anaya { sonuc(null) } }) {
            val s = try {
                g.geriAl(kayitId, zorla)
            } catch (e: Exception) {
                ortam.tost.goster(KokenNotu.GERI_ALINAMADI, null, hata = true)
                ortam.anaya { sonuc(null) }
                return@arkada
            }
            when (s.durum) {
                GeriAlmaDurumu.GERI_ALINDI -> {
                    runCatching { degisiklik(etki(kayitId)) }
                    yayinla()
                    ortam.tost.goster(if (s.kendiniDurdurdu) OtomatikMetni.DURDU else KokenNotu.geriAlindi(s.baslik), null)
                }
                GeriAlmaDurumu.ZATEN_YOK, GeriAlmaDurumu.BIZIM_DEGIL -> ortam.tost.goster(KokenNotu.ZATEN_YOK, null)
                GeriAlmaDurumu.DEGISTIRILMIS -> Unit
            }
            ortam.anaya { sonuc(s.durum) }
        }
    }

    /** Değişiklik geçmişini ([onceRev]: daha eskisini) ister; yanıt gözlemciyle gelir. */
    fun gecmisIste(onceRev: Long? = null) = arkada {
        den?.gecmisIste(onceRev)
        yayinla()
    }
}
