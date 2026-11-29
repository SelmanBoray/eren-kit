package dev.eren.ajanda.ekran.sahne.veri

import androidx.compose.runtime.Stable
import dev.eren.ajanda.cekirdek.AjandaZamani
import dev.eren.ajanda.cekirdek.CekirdekHatasi
import dev.eren.ajanda.cekirdek.HatirlatmaOnizlemesi
import dev.eren.ajanda.cekirdek.KayitGovdesi
import dev.eren.ajanda.cekirdek.KayitTuru
import dev.eren.ajanda.ekran.CekirdekYuzu
import dev.eren.ajanda.ekran.EkranMetinleri
import dev.eren.ajanda.ekran.FormAlani
import dev.eren.ajanda.ekran.FormSorunu
import dev.eren.ajanda.ekran.GeriAlma
import dev.eren.ajanda.ekran.KayitFormu
import dev.eren.ajanda.ekran.RetListesi
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException

/** Formun ne için açıldığı (gezinme hedefinden: `Hedef.Duzenle`). */
data class FormIstegi(val kayitId: String? = null, val tarih: LocalDate? = null, val retIslemId: String? = null) {
    val kip: Kip get() = when {
        retIslemId != null -> Kip.RET
        kayitId != null -> Kip.DUZENLE
        else -> Kip.YENI
    }

    enum class Kip { YENI, DUZENLE, RET }
}

/** Yükleme sonucu. */
sealed interface FormYuklemesi {
    data class Hazir(val hali: FormHali) : FormYuklemesi

    /** Kayıt ya da ret girdisi yok; [mesaj] ekranda, form açılmaz. */
    data class Bulunamadi(val mesaj: String) : FormYuklemesi
}

/** Kaydetme sonucu. */
sealed interface FormSonucu {
    /**
     * Kaydedildi. [kayitId]: yazılan kayıt; [tarih] kaydın günü (tarihsizde `null`): çağıran oraya döner ve yeni levhayı
     * gösterir. [hatirlatmaVar]: bildirim izni o an istenebilir (SAHNE.md; izin anı).
     */
    data class Kaydedildi(
        val kayitId: String,
        val kip: FormIstegi.Kip,
        val tarih: LocalDate?,
        val hatirlatmaVar: Boolean,
        val mesaj: String,
    ) : FormSonucu

    /** Çekirdek ya da yazma sorunu: alanının altında gösterilir. [dilimTanindi] yanlışsa dilim seçimi açılır. */
    data class Sorunlu(val sorun: FormSorunu, val dilimTanindi: Boolean = true) : FormSonucu
}

/**
 * Formun çekirdek işleri. Bütün çekirdek çağrıları [calistirici]'da (üretimde Sahne'nin tek arka iş parçacığı; Bugün
 * deposuyla aynı sıra), sonuçlar [anaya] ile ana iş parçacığında. Ana iş parçacığı çekirdeğe girmez.
 *
 * - **Yükleme** eski formun yolları: yeni (çekirdeğin varsayılan hatırlatmaları, dilimin çekirdekte geçerliliği),
 *   düzenleme (kayıt + düzenleme temeli), ret düzeltme (ret girdisinin gövdesi).
 * - **Kaydetme**: `govdeyiHazirla` (son doğrulama ve temizlik çekirdekte) sonra `ekle` / `duzenle(temel)` /
 *   `RetListesi.duzelt`. Çekirdeğe yalnız v2 gövdesi gider ([FormKapisi.cekirdegeGiden]).
 * - **Tost** uygulamanın tek kanalına ([tost]); yeni kayıtta "Geri al" kaydı siler, ama yalnız kayıt eklendiği gibi
 *   duruyorsa (revizyonu değişmediyse; Bugün'deki G3 deseni): bu arada düzenlendiyse "Kayıt bu arada değişti; geri
 *   alınmadı." Silen: [denetimliGeriAl] (üretimde Bugün deposu, beklentiyle; liste hemen yenilensin), yoksa önce
 *   denetleyip [geriAl], o da yoksa kendi iş parçacığında [KayitKurucu.geriAl].
 * - **Fotoğraf** hazırlama ve ek silme [ekCalistirici]'da (üretimde ayrı bir G/Ç iş parçacığı: büyük görseller
 *   çekirdeğin sırasını bekletmesin).
 */
@Stable
class FormDeposu(
    private val yuz: () -> CekirdekYuzu,
    private val calistirici: Executor,
    private val anaya: (() -> Unit) -> Unit,
    private val tost: TostKanali? = null,
    private val geriAl: ((GeriAlma) -> Unit)? = null,
    val ekHatti: FormEkHatti = GeciciEkHatti(),
    private val saat: () -> ZonedDateTime = { ZonedDateTime.now() },
    private val cihazDilimi: () -> String = { ZoneId.systemDefault().id },
    private val ekCalistirici: Executor = calistirici,
    private val denetimliGeriAl: ((GeriAlma, GeriAlmaBeklentisi?) -> Unit)? = null,
) {
    private val c: CekirdekYuzu get() = yuz()

    /** [is_]'i arka iş parçacığında ([nerede]; varsayılan çekirdeğin sırası) çalıştırır; hata [hata]'ya (ana iş parçacığında). */
    private fun arkada(hata: (FormSorunu) -> Unit = {}, nerede: Executor = calistirici, is_: () -> Unit) {
        try {
            nerede.execute {
                try {
                    is_()
                } catch (e: Exception) {
                    val s = KayitFormu.hataMesaji(e)
                    anaya { hata(s) }
                } catch (_: LinkageError) {
                    anaya { hata(FormSorunu(FormAlani.GENEL, "Ajanda çekirdeği yüklenemedi.")) }
                }
            }
        } catch (_: RejectedExecutionException) {
            // Kapanıyor.
        }
    }

    /** Dilim biçimi çekirdeğin kuralından geçiyor mu (cihaz dilimi `GMT+03:00` gibi olabilir). Arka iş parçacığında. */
    private fun dilimGecerli(dilim: String): Boolean = try {
        c.govdeyiHazirla(KayitGovdesi(KayitTuru.GOREV, "x", null, AjandaZamani.Gun("2026-01-01", null, dilim, null), emptyList(), null))
        true
    } catch (e: CekirdekHatasi.GecersizGirdi) {
        !e.alan.endsWith("saat_dilimi")
    }

    /** Formu kurar. [sonuc] ana iş parçacığında; çekirdek hatası [FormYuklemesi.Bulunamadi] olur. */
    fun yukle(istek: FormIstegi, sonuc: (FormYuklemesi) -> Unit) = arkada({ sonuc(FormYuklemesi.Bulunamadi(it.mesaj)) }) {
        val dilim = cihazDilimi()
        val y: FormYuklemesi = when (istek.kip) {
            FormIstegi.Kip.YENI -> {
                // İleri günle açılan form saatli ve önerilen saatle gelir (FormHali.yeni); bugünle açılan saatsiz.
                val bugun = saat().toLocalDate()
                FormYuklemesi.Hazir(FormHali.yeni(istek.tarih ?: bugun, bugun, dilim, c.varsayilanHatirlatmalar(), dilimGecerli(dilim)))
            }
            FormIstegi.Kip.DUZENLE -> {
                val g = c.kayit(istek.kayitId!!)
                if (g == null) {
                    FormYuklemesi.Bulunamadi("Kayıt bulunamadı; silinmiş ya da henüz eşitlenmemiş olabilir.")
                } else {
                    FormYuklemesi.Hazir(FormHali.kayittan(g.kayit, dilim))
                }
            }
            FormIstegi.Kip.RET -> {
                val r = c.retListesi().firstOrNull { it.islemId == istek.retIslemId }
                val govde = r?.govde
                if (r == null || govde == null) {
                    FormYuklemesi.Bulunamadi("Bu değişiklik artık listede yok ya da içeriği okunamıyor.")
                } else if (r.ertelenenAtildi) {
                    // Atılmış ertelenen v3 değişikliği düzeltilmez (gövdesi yalnız başlık içindir; çekirdek de reddeder).
                    FormYuklemesi.Bulunamadi(ERTELENEN_DUZELTILEMEZ)
                } else {
                    FormYuklemesi.Hazir(
                        FormHali.retten(govde, dilim, dilimGecerli(dilim), EkranMetinleri.islem(r.islem), EkranMetinleri.retNedeni(r.neden)),
                    )
                }
            }
        }
        anaya { sonuc(y) }
    }

    /**
     * Düzenlenen kaydın meta bilgisini tazeler (döndürmeden ya da süreç ölümünden geri gelen form için: form korunur,
     * kayıt bu arada silinmiş ya da onaylanmış olabilir). Kayıt yoksa `null`.
     */
    fun metaOku(kayitId: String, sonuc: (FormMeta?) -> Unit) = arkada {
        val k = c.kayit(kayitId)?.kayit
        val m = k?.let {
            FormMeta(taslak = it.taslak, silindi = it.silindi, kayitSimgesi = it.v3.simge, kapali = it.durum != dev.eren.ajanda.cekirdek.KayitDurumu.ACIK)
        }
        anaya { sonuc(m) }
    }

    /** Hatırlatma notunun önizlemesi (çekirdeğin kuralı); hata `null`. */
    fun onizle(govde: KayitGovdesi, sonuc: (HatirlatmaOnizlemesi?) -> Unit) = arkada {
        val o = runCatching { c.hatirlatmaOnizlemesi(govde) }.getOrNull()
        anaya { sonuc(o) }
    }

    /**
     * Kaydeder. Ön denetim ekranındadır ([FormDenetimi]); burada çekirdeğin son sözü. [onayla]: taslakta kaydedip onaylar
     * (eski formun "Onayla"sı, tek dokunuş). [sonuc] ana iş parçacığında; başarıda tost da gösterilir.
     */
    fun kaydet(istek: FormIstegi, h: FormHali, onayla: Boolean = false, sonuc: (FormSonucu) -> Unit) =
        arkada({ sonuc(FormSonucu.Sorunlu(it)) }) {
            val govde = FormKapisi.cekirdegeGiden(h)
            val s: FormSonucu = try {
                val g = c.govdeyiHazirla(govde)
                val id = when (istek.kip) {
                    FormIstegi.Kip.YENI -> c.ekle(g)
                    // Yalnız kullanıcının formun açıldığı hâlden değiştirdiği alanlar gider (çekirdek hesaplar). Form
                    // açıkken PC'den inen değişiklik korunur. v3 alanlarına dokunulmaz (v2 gövdesi).
                    FormIstegi.Kip.DUZENLE -> istek.kayitId!!.also { c.duzenle(it, h.temel, g) }
                    FormIstegi.Kip.RET -> RetListesi.duzelt(c, istek.retIslemId!!, g)
                }
                if (onayla && istek.kip == FormIstegi.Kip.DUZENLE) c.onayla(id)
                val tarih = when (val z = g.zaman) {
                    is AjandaZamani.An -> runCatching { LocalDate.parse(z.tarih) }.getOrNull()
                    is AjandaZamani.Gun -> runCatching { LocalDate.parse(z.tarih) }.getOrNull()
                    is AjandaZamani.Donem -> runCatching { LocalDate.parse(z.baslangic) }.getOrNull()
                    else -> null
                }
                val mesaj = when {
                    onayla -> "Onaylandı; hatırlatmaları kuruldu"
                    istek.kip == FormIstegi.Kip.YENI && tarih == null -> "Tarihi olmayanlara eklendi"
                    istek.kip == FormIstegi.Kip.YENI -> "“${FormMetinleri.kisa(g.baslik)}” eklendi"
                    istek.kip == FormIstegi.Kip.DUZENLE -> "Kaydedildi"
                    else -> "Düzeltildi ve yeniden gönderilecek"
                }
                FormSonucu.Kaydedildi(id, istek.kip, tarih, h.hatirlatmaVar && (!h.meta.taslak || onayla), mesaj)
            } catch (e: Exception) {
                val sorun = KayitFormu.hataMesaji(e, h.form)
                FormSonucu.Sorunlu(sorun, dilimTanindi = sorun.alan != FormAlani.DILIM)
            }
            if (s is FormSonucu.Kaydedildi) {
                // Yeni kaydı geri almak onu silmektir (sözleşmede silinen geri yüklenebilir; tost bir kez). Yalnız kayıt
                // eklendiği gibi duruyorsa: eklenen hâlin revizyonu beklenti olur.
                val yeni = s.kip == FormIstegi.Kip.YENI
                val g = if (yeni) GeriAlma.Sil(s.kayitId) else null
                val beklenti = if (yeni) eklenenHal(s.kayitId) else null
                tost?.goster(s.mesaj, g) { geriAlma -> geriAlDenetle(geriAlma, beklenti) }
            }
            anaya { sonuc(s) }
        }

    // Ekrandan bağımsız teslim (ana iş parçacığında). Belirteç -> sonuç (`null`: kaydetme sürüyor); alıcılar ayrı.
    private val teslimler = LinkedHashMap<String, FormSonucu?>()
    private val alicilar = HashMap<String, (FormSonucu) -> Unit>()

    /**
     * [kaydet], sonucu ekranın o anki hâline teslim ederek: form [belirtec]'i (`rememberSaveable`) saklar ve sonucu
     * [sonucuDinle] ile alır. Döndürmede kaydetmeyi başlatan ekran gider; sonucu (bu depo VM'de yaşar) yeniden kurulan
     * form alır, eskisinin geri çağrıları (eski gezinme nesnesi, kapanmış etkinlik) çalışmaz. Alıcı yokken gelen sonuç
     * alıcı bağlanana dek bekler. Ana iş parçacığından çağrılır.
     */
    fun kaydetVeTeslimEt(belirtec: String, istek: FormIstegi, h: FormHali, onayla: Boolean = false) {
        teslimler[belirtec] = null
        // Hiç alınmayan (kaydetme sürerken kapatılan formun) sonuçlar birikmesin: en eskiler atılır.
        while (teslimler.size > TESLIM_SINIRI) teslimler.remove(teslimler.keys.first())
        kaydet(istek, h, onayla) { s ->
            val alici = alicilar.remove(belirtec)
            if (alici != null) {
                teslimler.remove(belirtec)
                alici(s)
            } else if (belirtec in teslimler) {
                teslimler[belirtec] = s
            }
        }
    }

    /**
     * [belirtec]'in sonucunu [alici]'ya bağlar (gelmişse hemen verir). Döner: bağlantıyı bırakan işlev; `null` ise belirteç
     * bu depoda bilinmiyor (süreç yeniden başladı ya da sonuç çoktan alındı): sonuç gelmeyecek. Ana iş parçacığında.
     */
    fun sonucuDinle(belirtec: String, alici: (FormSonucu) -> Unit): (() -> Unit)? {
        if (belirtec !in teslimler) return null
        val gelen = teslimler[belirtec]
        if (gelen != null) {
            teslimler.remove(belirtec)
            alici(gelen)
            return {}
        }
        alicilar[belirtec] = alici
        return { if (alicilar[belirtec] === alici) alicilar.remove(belirtec) }
    }

    /** Eklenen kaydın çekirdekteki hâli (geri almanın beklentisi); okunamazsa `null` (denetimsiz geri alma). Arka iş parçacığında. */
    private fun eklenenHal(kayitId: String): GeriAlmaBeklentisi? = try {
        c.kayit(kayitId)?.kayit?.let { GeriAlmaBeklentisi(kayitId, null, it.durum, it.revizyon) }
    } catch (_: Exception) {
        null
    }

    /** Tostun "Geri al"ı (ana iş parçacığında): beklenti tutmuyorsa (kayıt bu arada değişti) uygulanmaz. */
    private fun geriAlDenetle(g: GeriAlma, beklenti: GeriAlmaBeklentisi?) {
        val denetimli = denetimliGeriAl
        val bugune = geriAl
        when {
            denetimli != null -> denetimli(g, beklenti)
            bugune == null -> kendinGeriAl(g, beklenti)
            beklenti == null -> bugune(g)
            else -> arkada {
                if (KayitKurucu.beklentiTutuyor(c, g, beklenti)) {
                    anaya { bugune(g) }
                } else {
                    tost?.goster(KayitKurucu.DEGISTI_UYARISI, null, true)
                }
            }
        }
    }

    private fun kendinGeriAl(g: GeriAlma, beklenti: GeriAlmaBeklentisi?) = arkada {
        val s = KayitKurucu.geriAl(c, g, beklenti)
        s.mesaj?.let { tost?.goster(it, s.geriAlma, s.hata) }
    }

    /**
     * Seçilen görselleri ek hattından geçirir ([ekCalistirici]'da); [sonuc] ana iş parçacığında, hazırlanabilenlerle.
     * Hazırlanamayanın nedeni ek hattının kullanıcı metnidir (`EkHatasi.kullaniciMetni`: çok büyük, okunamadı, depo dolu).
     */
    fun fotograflariHazirla(uriler: List<String>, sonuc: (List<FormEki>, FormSorunu?) -> Unit) =
        arkada({ sonuc(emptyList(), it) }, nerede = ekCalistirici) {
            val hazir = ArrayList<FormEki>()
            var ilkNeden: String? = null
            var hatali = 0
            for (u in uriler) {
                try {
                    hazir += ekHatti.hazirla(u)
                } catch (e: Exception) {
                    hatali++
                    if (ilkNeden == null) ilkNeden = ekHataMetni(e)
                }
            }
            val sorun = ilkNeden?.let { FormSorunu(FormAlani.GENEL, if (hatali == 1) it else "$hatali fotoğraf eklenemedi. $it") }
            anaya { sonuc(hazir, sorun) }
        }

    /** Formdan çıkarılan ya da kaydedilmeden bırakılan ekler (hiç kayda yazılmadılarsa) silinir ([ekCalistirici]'da). */
    fun ekleriSil(ekIdler: Collection<String>) {
        if (ekIdler.isEmpty()) return
        arkada(nerede = ekCalistirici) { ekIdler.forEach { runCatching { ekHatti.sil(it) } } }
    }

    internal companion object {
        const val TESLIM_SINIRI = 16

        /** Ret formunun açılmadığı atılmış ertelenen değişiklik (`RetGirdisi.ertelenenAtildi`). */
        const val ERTELENEN_DUZELTILEMEZ =
            "Bu değişiklik Eren servisi eski olduğu için gönderilmeden atıldı; formla düzeltilemez. Ret kartından atabilirsin."

        /** Ek hattının hatası kullanıcıya: `EkHatasi` kendi metnini taşır, ötekiler genel. */
        fun ekHataMetni(e: Exception): String =
            (e as? dev.eren.ajanda.ek.EkHatasi)?.kullaniciMetni ?: "Bir fotoğraf açılamadı."
    }
}
