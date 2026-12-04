package dev.eren.ajanda.gozlem

import android.content.Context
import dev.eren.ajanda.CekirdekErisimi
import dev.eren.ajanda.alarm.Bildirimler
import dev.eren.ajanda.alarm.EklemeIcerigi
import dev.eren.ajanda.alarm.PlanBildiricisi
import dev.eren.ajanda.cekirdek.AjandaKaydi
import dev.eren.ajanda.cekirdek.AjandaZamani
import dev.eren.ajanda.cekirdek.BildirimKipi
import dev.eren.ajanda.cekirdek.CalismaKipi
import dev.eren.ajanda.cekirdek.Cekirdek
import dev.eren.ajanda.cekirdek.CekirdekHatasi
import dev.eren.ajanda.cekirdek.GirdiYolu
import dev.eren.ajanda.cekirdek.Hatirlatma
import dev.eren.ajanda.cekirdek.KayitDurumu
import dev.eren.ajanda.cekirdek.KayitGovdesi
import dev.eren.ajanda.cekirdek.KayitTuru
import dev.eren.ajanda.cekirdek.KaynakYolu
import dev.eren.ajanda.cekirdek.RetGirdisi
import dev.eren.ajanda.ekran.CekirdekYuzu
import dev.eren.ajanda.ezber.plan.OtomatikUygunluk
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/*
 * Kendiliğinden ekleme (EZBER.md §4.4–§4.7; Z7). Kesin bir aday, otomatik kip açıkken ([OtomatikHal.ACIK]) ve çekirdek
 * `bildirim_kipi() == Ekle` derken fiş olmadan onaylı kayıt olur (`ekle(govde, GirdiYolu.BILDIRIM)`), telefon "Plana
 * ekledim" der. Her kuşkuda aday eskisi gibi fiştir: kaçırılan plan bir şey kaybettirmez, yanlış eklenen güven kaybettirir.
 *
 * Özellik yalnız kayıt **yaratır** (§4.5): hiçbir kaydı güncellemez, tamamlamaz, silmez. Tek silme, kullanıcının
 * dokunuşuyla bu özelliğin eklediği kaydın geri alınmasıdır ([KendiligindenEkleyici.geriAl]). Çekirdeğe açılan yüz
 * ([OtomatikCekirdek]) bunu yapıyla sabitler: düzenleme ya da durum değiştirme yöntemi yoktur.
 */

/** Kendiliğinden eklemenin çekirdekte kullandığı her şey (testte sahtesi). Düzenleme ve durum değiştirme yoktur. */
interface OtomatikCekirdek {
    fun bildirimKipi(): BildirimKipi
    fun yerelMi(): Boolean
    fun bildirimEsiVar(govde: KayitGovdesi): Boolean

    /** Tek yazma yolu: `ekle(govde, GirdiYolu.BILDIRIM)` (onaylı kayıt). Döner: kayıt kimliği. */
    fun bildirimdenEkle(govde: KayitGovdesi): String
    fun kayit(kayitId: String): AjandaKaydi?

    /** Yalnız kullanıcının "Geri al"ı çağırır ([KendiligindenEkleyici.geriAl]); kayıt mezar taşı olur. */
    fun geriAlmaSil(kayitId: String)
    fun retListesi(): List<RetGirdisi>
    fun retAt(islemId: String)
    fun govdeyiHazirla(govde: KayitGovdesi): KayitGovdesi
    fun varsayilanHatirlatmalar(): List<Hatirlatma>

    /** O günün ajandası (§4.5 tekilleştirmesi); okunamazsa `null` (o zaman eklenmez, fiş olur). */
    fun gun(tarih: LocalDate): List<AjandaIsi>?
}

/** Üretimdeki yüz: süreç başına çekirdek. */
class CekirdekOtomatik(private val c: Cekirdek, private val dilim: () -> ZoneId) : OtomatikCekirdek {
    private val okuyucu = CekirdekAjandaOkuyucu({ CekirdekYuzu.Gercek(c) }, dilim)
    override fun bildirimKipi() = c.bildirimKipi()
    override fun yerelMi() = c.kip() == CalismaKipi.YEREL
    override fun bildirimEsiVar(govde: KayitGovdesi) = c.bildirimEsiVar(govde)
    override fun bildirimdenEkle(govde: KayitGovdesi) = c.ekle(govde, GirdiYolu.BILDIRIM)
    override fun kayit(kayitId: String) = c.kayit(kayitId)?.kayit
    override fun geriAlmaSil(kayitId: String) = c.sil(kayitId)
    override fun retListesi() = c.retListesi()
    override fun retAt(islemId: String) = c.retAt(islemId)
    override fun govdeyiHazirla(govde: KayitGovdesi) = dev.eren.ajanda.cekirdek.govdeyiHazirla(govde)
    override fun varsayilanHatirlatmalar() = dev.eren.ajanda.cekirdek.varsayilanHatirlatmalar()
    override fun gun(tarih: LocalDate) = okuyucu.gun(tarih)
}

/** Geri almanın sonucu. */
enum class GeriAlmaDurumu {
    /** Kayıt silindi (mezar taşı), ölçüme "geri alındı" düştü. */
    GERI_ALINDI,

    /** Kullanıcı kaydı değiştirmiş: hiçbir şey yapılmadı, önce sorulmalı ([OtomatikMetni.DEGISTIRMISTIN]). */
    DEGISTIRILMIS,

    /** Kayıt zaten yok ya da silinmiş, ya da daha önce geri alındı. */
    ZATEN_YOK,

    /** Kayıt bu özelliğin eklediği bir kayıt değil: dokunulmadı. */
    BIZIM_DEGIL,
}

data class GeriAlmaSonucu(val durum: GeriAlmaDurumu, val kendiniDurdurdu: Boolean = false, val baslik: String? = null)

/**
 * Motor (saf; Android'e bağlı değil). Bütün yöntemler eşzamanlıdır, ana iş parçacığından çağrılmaz.
 * @param cekirdek yalnız gerekince istenir (kip açık değilken çekirdeğe hiç dokunulmaz).
 * @param uygulamaAdi paketin görünen adı (açıklama satırı için; bilinmiyorsa `null`).
 */
class KendiligindenEkleyici(
    private val defter: MesajPlanDefteri,
    private val oto: OtomatikDefteri,
    cekirdek: () -> OtomatikCekirdek,
    private val bildirici: PlanBildiricisi?,
    private val uygulamaAdi: (String) -> String? = { null },
) {
    private val yuz by lazy(cekirdek)

    companion object {
        /** Çekirdeğin `bildirim_esi` reddi (`GecersizGirdi.alan`) ve ret listesindeki kural adları. */
        const val ES_KURALI = "bildirim_esi"
        const val YOL_KURALI = "bildirim_yolu"
        const val ACIKLAMA_ONEKI = "Bildirimden eklendi · "
        const val ACIKLAMA_EN_UZUN = 200
        const val IFADE_EN_UZUN = 40
    }

    private enum class Karar { EKLENDI, FIS, DUSTU }

    /**
     * Bir okumanın sonucu ([MesajPlanDefteri.kaydet]'in yerine). Kip açık değilse ya da uygun aday yoksa birebir eski yol
     * (fiş). Uygun her aday için [dene]; eklenemeyen fiş olur. Döner: eklenen kayıtların kimlikleri.
     */
    fun isle(b: PlanBaglami, o: PlanOkumasi?, simdiMs: Long): List<String> {
        val adaylar = o?.adaylar.orEmpty()
        val uygunlar = if (adaylar.isNotEmpty() && defter.acikMi() && oto.hal() == OtomatikHal.ACIK) {
            adaylar.filter { OtomatikUygunluk.uygun(it.bulgu) }
        } else {
            emptyList()
        }
        if (uygunlar.isEmpty()) {
            defter.kaydet(b, o, simdiMs)
            retleriDene(simdiMs)
            return emptyList()
        }
        val digerleri = adaylar.filter { it !in uygunlar }
        defter.kaydet(b, PlanOkumasi(digerleri), simdiMs)
        val fis = ArrayList<PlanAdayi>()
        val eklenen = ArrayList<String>()
        for (a in uygunlar) {
            val (k, id) = dene(a, simdiMs)
            when (k) {
                Karar.EKLENDI -> eklenen += id!!
                Karar.FIS -> fis += a
                Karar.DUSTU -> Unit
            }
        }
        if (fis.isNotEmpty()) defter.kaydet(b, PlanOkumasi(fis), simdiMs)
        retleriDene(simdiMs)
        return eklenen
    }

    /** Uygun bir adayı eklemeyi dener. Her kuşku ([Karar.FIS]) fiş, eşi olan ya da daha önce karar verilen düşer. */
    private fun dene(a: PlanAdayi, simdiMs: Long): Pair<Karar, String?> {
        val f = defter.fis(a) ?: return Karar.FIS to null
        if (f.sonMs <= simdiMs) return Karar.FIS to null
        // Daha önce karar verilen (Ekle, Değil, geri alındı, eklendi, eşi vardı) yeniden doğmaz (§4.5).
        if (defter.kararVar(f.id) || oto.anahtarVar(f.id)) return Karar.DUSTU to null
        val c = runCatching { yuz }.getOrNull() ?: return Karar.FIS to null
        if (runCatching { c.bildirimKipi() }.getOrNull() != BildirimKipi.EKLE) return Karar.FIS to null
        val isler = runCatching { c.gun(f.secenekler.single().toLocalDate()) }.getOrNull() ?: return Karar.FIS to null
        val e = defter.elendi(f, isler)
        // Yakında ilgili açık kayıt, aynı anda kapanmış eş ya da saati farklı aynı adlı kayıt: eklenmez, fiş kuralına kalır.
        if (e == null || e.cakisanSaat != null) return Karar.FIS to null
        val uygulama = runCatching { uygulamaAdi(f.paket) }.getOrNull()
        val govde = runCatching { c.govdeyiHazirla(govde(f, uygulama, c.varsayilanHatirlatmalar())) }.getOrNull() ?: return Karar.FIS to null
        val esi = runCatching { c.bildirimEsiVar(govde) }.getOrNull() ?: return Karar.FIS to null
        if (esi) {
            defter.sessizDus(f.id, simdiMs)
            return Karar.DUSTU to null
        }
        val id = try {
            c.bildirimdenEkle(govde)
        } catch (h: CekirdekHatasi.GecersizGirdi) {
            if (h.alan == ES_KURALI) {
                defter.sessizDus(f.id, simdiMs)
                return Karar.DUSTU to null
            }
            return Karar.FIS to null
        } catch (h: Exception) {
            return Karar.FIS to null
        }
        val p = EklenenPlan(
            kayitId = id, id = f.id, konusmaKimligi = f.konusmaKimligi, konusmaAdi = f.konusmaAdi, paket = f.paket,
            an = f.secenekler.single(), dilim = f.dilim, etkinlik = f.etkinlik, baslik = f.baslik, iletiAniMs = f.iletiAniMs,
            eklenmeMs = simdiMs,
        )
        oto.eklendi(p)
        defter.otomatikEklendi(f, simdiMs)
        runCatching {
            bildirici?.planEklendi(id, EklemeIcerigi.satir(p.an, p.baslik, Instant.ofEpochMilli(simdiMs).atZone(p.dilim).toLocalDate()))
        }
        return Karar.EKLENDI to id
    }

    /**
     * Kaydın gövdesi (EZBER.md §4.6 adım 1): randevu, şablon başlık, `An{tarih, saat, saat_dilimi, ifade}` (ifade en çok
     * 40 karakter), olağan varsayılan hatırlatmalar, açıklama "Bildirimden eklendi · {uygulama} · {konuşma} · {ileti saati}".
     */
    fun govde(f: PlanFisi, uygulama: String?, hatirlatmalar: List<Hatirlatma>): KayitGovdesi {
        val an = f.secenekler.single()
        val ifade = f.ifade.take(IFADE_EN_UZUN).takeIf { it.isNotBlank() }
        val zaman = AjandaZamani.An(an.toLocalDate().toString(), TurkceMetin.saat(an.toLocalTime()), null, f.dilim.id, ifade)
        return KayitGovdesi(KayitTuru.RANDEVU, f.baslik, aciklama(f, uygulama), zaman, hatirlatmalar, null)
    }

    private fun aciklama(f: PlanFisi, uygulama: String?): String {
        val saat = TurkceMetin.saat(Instant.ofEpochMilli(f.iletiAniMs).atZone(f.dilim).toLocalTime())
        val parcalar = listOfNotNull(uygulama?.takeIf { it.isNotBlank() }, f.konusmaAdi, saat).map { it.replace(Regex("[\\t\\n\\r]+"), " ").trim() }
        return (ACIKLAMA_ONEKI + parcalar.joinToString(" · ")).take(ACIKLAMA_EN_UZUN)
    }

    private fun retleriDene(simdiMs: Long) {
        if (!oto.bekleyenVar()) return
        runCatching { retleriFiseCevir(simdiMs) }
    }

    /**
     * Ret listesindeki bu özelliğe ait eklemeler (EZBER.md §4.7): `bildirim_yolu` (eski servis) öneri fişine döner, plan
     * kaybolmaz; `bildirim_esi` (servis eş saydı) sessizce düşer. İkisinde de ret girdisi atılır, plan eklenenlerden ve
     * "Plana ekledim" bildiriminden çıkar. Bu özelliğe ait olmayan girdiye dokunulmaz. Döner: işlenen girdi sayısı.
     */
    fun retleriFiseCevir(simdiMs: Long): Int {
        val bizim = oto.eklenenler(simdiMs).filter { !it.geriAlindi }.associateBy { it.kayitId }
        if (bizim.isEmpty()) return 0
        val c = yuz
        if (c.yerelMi()) return 0
        val islenen = ArrayList<String>()
        for (r in c.retListesi()) {
            val p = bizim[r.kayitId] ?: continue
            when (r.kural) {
                YOL_KURALI -> defter.fiseDondur(p.fis((r.govde?.zaman as? AjandaZamani.An)?.ifade.orEmpty()), simdiMs)
                ES_KURALI -> Unit
                else -> continue
            }
            c.retAt(r.islemId)
            oto.kaldir(p.kayitId)
            islenen += p.kayitId
        }
        if (islenen.isNotEmpty()) runCatching { bildirici?.planSatirlariniKaldir(islenen, null) }
        return islenen.size
    }

    /**
     * Kullanıcının "Geri al"ı (bildirimden, Köken satırından ya da "Son eklenenler"den). Yalnız bu özelliğin eklediği
     * kayıt (eklenenler defterinde ya da kökeni `bildirim`) silinir. Kullanıcı kaydı değiştirmişse (elle alan ya da durum)
     * ve [zorla] yanlışsa hiçbir şey yapılmaz, [GeriAlmaDurumu.DEGISTIRILMIS] döner. Silinince ölçüme "geri alındı" düşer,
     * plan yeniden doğmaz; son 14 günün üçüncüsüyse kip kendini durdurur ([GeriAlmaSonucu.kendiniDurdurdu]).
     */
    fun geriAl(kayitId: String, zorla: Boolean, simdiMs: Long): GeriAlmaSonucu {
        val p = oto.eklenen(kayitId)
        val k = yuz.kayit(kayitId)
        val baslik = k?.baslik ?: p?.baslik
        if (k == null || k.silindi || p?.geriAlindi == true) return GeriAlmaSonucu(GeriAlmaDurumu.ZATEN_YOK, baslik = baslik)
        val kaynak = k.kaynak
        val bizim = p != null || kaynak.yol == KaynakYolu.BILDIRIM ||
            (kaynak.yol == KaynakYolu.ARKA_PLAN && kaynak.oturumId == "bildirim")
        if (!bizim) return GeriAlmaSonucu(GeriAlmaDurumu.BIZIM_DEGIL, baslik = baslik)
        if (!zorla && degistirilmis(k)) return GeriAlmaSonucu(GeriAlmaDurumu.DEGISTIRILMIS, baslik = baslik)
        yuz.geriAlmaSil(kayitId)
        if (p != null) defter.geriAlindi(p.id, simdiMs)
        val durdu = oto.geriAlindi(kayitId, simdiMs)
        return GeriAlmaSonucu(GeriAlmaDurumu.GERI_ALINDI, kendiniDurdurdu = durdu, baslik = baslik)
    }

    /** Kullanıcı kayda dokunmuş mu: bildirim kaydı `elle_alanlar` boş doğar; düzenleme alan izi bırakır, durum da değişir. */
    fun degistirilmis(k: AjandaKaydi): Boolean = k.elleAlanlar.isNotEmpty() || k.durum != KayitDurumu.ACIK
}

/**
 * Android kabuğu ve ekranların (Ezber "Son eklenenler", anahtar, Köken satırı, kaynak satırı) kullandığı arayüz.
 * Bütün yöntemler eşzamanlıdır (dosya ve çekirdek): ana iş parçacığından çağrılmaz. Arayüz açık olmasa da çalışır:
 * [isle] dinleyicinin iş parçacığında, [bildirimdenGeriAl] bildirim eyleminin alıcısında koşar.
 */
object OtomatikEkleme {
    /** Testte sahte çekirdek ve bildirici takılır. */
    @Volatile
    internal var cekirdekKur: (Context) -> OtomatikCekirdek = { CekirdekOtomatik(CekirdekErisimi.al(it)) { ZoneId.systemDefault() } }

    @Volatile
    internal var bildiriciKur: (Context) -> PlanBildiricisi = { Bildirimler(it) }

    private fun depo(c: Context) = Gozlem.motor(c).depo

    private fun motor(c: Context): KendiligindenEkleyici {
        val u = c.applicationContext
        val pm = u.packageManager
        return KendiligindenEkleyici(
            MesajPlanDefteri(depo(u)), OtomatikDefteri(depo(u)), { cekirdekKur(u) }, bildiriciKur(u),
        ) { paket -> runCatching { pm.getApplicationLabel(pm.getApplicationInfo(paket, 0)).let { StringBuilder(it).toString() } }.getOrNull() }
    }

    /** Okumanın sonucu (yalnız [MesajPlanlari.isle] çağırır). */
    fun isle(c: Context, b: PlanBaglami, o: PlanOkumasi?) {
        motor(c).isle(b, o, System.currentTimeMillis())
    }

    /**
     * Durum ve ölçüm satırının girdisi. Önce ret listesindeki eski servis retleri fişe döner; kip açıksa çekirdeğe
     * servisin güncel olup olmadığı sorulur ([OtomatikDurumu.servisGuncelDegil]).
     */
    fun durum(c: Context): OtomatikDurumu {
        val simdi = System.currentTimeMillis()
        val o = OtomatikDefteri(depo(c))
        val m = motor(c)
        if (o.bekleyenVar()) runCatching { m.retleriFiseCevir(simdi) }
        val eski = if (o.hal() == OtomatikHal.ACIK && MesajPlanDefteri(depo(c)).acikMi()) {
            runCatching { cekirdekKur(c.applicationContext).let { !it.yerelMi() && it.bildirimKipi() != BildirimKipi.EKLE } }.getOrDefault(false)
        } else {
            false
        }
        return o.durum(simdi, eski)
    }

    /** "Son eklenenler": kendiliğinden eklenen planlar, en yeni önce (geri alınanlar [EklenenPlan.geriAlindi]). */
    fun eklenenler(c: Context): List<EklenenPlan> = OtomatikDefteri(depo(c)).eklenenler(System.currentTimeMillis())

    /** Ayrıntı'daki Köken satırı: kayıt bu özelliğin eklediği bir plansa onun bilgisi, değilse `null`. */
    fun koken(c: Context, kayitId: String): EklenenPlan? = OtomatikDefteri(depo(c)).eklenen(kayitId)

    /**
     * Ekrandan "Geri al" (Köken satırı, "Son eklenenler"). [GeriAlmaDurumu.DEGISTIRILMIS] dönerse ekran
     * [OtomatikMetni.DEGISTIRMISTIN]'i sorar ve onaylanınca [zorla] ile yeniden çağırır. Bildirimdeki satır da kalkar.
     */
    fun geriAl(c: Context, kayitId: String, zorla: Boolean): GeriAlmaSonucu {
        val s = motor(c).geriAl(kayitId, zorla, System.currentTimeMillis())
        if (s.durum != GeriAlmaDurumu.DEGISTIRILMIS) runCatching { bildiriciKur(c.applicationContext).planSatirlariniKaldir(listOf(kayitId), null) }
        return s
    }

    /**
     * Bildirimdeki "Geri al" / "Tümünü geri al" ([zorla] yanlış) ve sorudaki "Kaldır" ([zorla] doğru). Geri alınanlar
     * bildirimden kalkar, kısa bir "Geri aldım" kalır; kendini durdurduysa onun cümlesi kalır; değiştirilmiş olanlar için
     * ayrı bir soru bildirimi çıkar ("Kaldır" / "Vazgeç").
     */
    fun bildirimdenGeriAl(c: Context, kayitIdler: List<String>, zorla: Boolean): Map<String, GeriAlmaSonucu> {
        val m = motor(c)
        val b = bildiriciKur(c.applicationContext)
        val simdi = System.currentTimeMillis()
        val sonuclar = LinkedHashMap<String, GeriAlmaSonucu>()
        for (id in kayitIdler.distinct()) {
            try {
                sonuclar[id] = m.geriAl(id, zorla, simdi)
            } catch (e: Exception) {
                // çekirdek açılamadı ya da hata verdi: satır bildirimde kalır, kullanıcı yeniden dener
            }
        }
        val geriAlinan = sonuclar.values.filter { it.durum == GeriAlmaDurumu.GERI_ALINDI }
        val sorulacak = sonuclar.filterValues { it.durum == GeriAlmaDurumu.DEGISTIRILMIS }
        val bilgi = when {
            geriAlinan.any { it.kendiniDurdurdu } -> EklemeIcerigi.durdu(OtomatikMetni.DURDU)
            geriAlinan.isNotEmpty() -> EklemeIcerigi.geriAlindi(geriAlinan.mapNotNull { it.baslik })
            else -> null
        }
        if (zorla) b.soruyuKapat()
        b.planSatirlariniKaldir(sonuclar.keys.toList(), bilgi)
        if (sorulacak.isNotEmpty()) b.degistirilmisSor(sorulacak.keys.toList(), sorulacak.values.mapNotNull { it.baslik })
        return sonuclar
    }

    /**
     * Kullanıcının anahtarı: [acik] doğru kapıyı atlar ya da kendini durdurmuş kipi yeniden açar; yanlış kipi kapatır
     * (adaylar fiş olur). Kalıcı ayardır.
     */
    fun sec(c: Context, acik: Boolean) = OtomatikDefteri(depo(c)).sec(acik, System.currentTimeMillis())

    /** Bekleyen tek seferlik cümle ([OtomatikDurumu.duyuru]) gösterildi. */
    fun duyuruyuGor(c: Context) = OtomatikDefteri(depo(c)).duyuruGoruldu()
}
