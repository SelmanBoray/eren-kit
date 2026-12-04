package dev.eren.ajanda.gozlem

import android.content.Context
import dev.eren.ajanda.ezber.plan.BekleyenTeklif
import dev.eren.ajanda.ezber.plan.Etkinlik
import dev.eren.ajanda.ezber.plan.Gerekce
import dev.eren.ajanda.ezber.plan.GonderenTuru
import dev.eren.ajanda.ezber.plan.GunBolumu
import dev.eren.ajanda.ezber.plan.OtomatikUygunluk
import dev.eren.ajanda.ezber.plan.PlanBulgusu
import dev.eren.ajanda.ezber.plan.PlanSinifi
import dev.eren.ajanda.ezber.plan.PlanTakipcisi
import dev.eren.ajanda.ezber.plan.PlanTaniyici
import dev.eren.ajanda.ezber.plan.Sozluk
import dev.eren.ajanda.ezber.plan.YerTuru
import java.security.SecureRandom
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/*
 * "Mesajlardaki planlar"ın saklanan yarısı (EZBER.md §3.3, §4.3–§4.5, §4.8, §8.3). [MesajOkuyucu]'nun girdisini
 * (bildirim) hiç görmez: yalnız onun metinsiz çıktısını ([PlanOkumasi]) yazar.
 *
 * Saklananlar (`noBackupFilesDir/gozlem/tablolar`; yedeğe, aktarıma, eşitlemeye girmez). Adı `bildirim-` ile başlayan
 * tablolar bildirim kaynağıyla birlikte silinir ("Kulis geçmişini sil" dahil); anahtar kapanınca hepsi silinir:
 * - `bildirim-plan-tuz`: parmak izi ve konuşma kimliği için rastgele tuz.
 * - `bildirim-plan-izler`: işlenmiş iletilerin parmak izi (HMAC; metin değil), [IZ_SAKLAMA_MS].
 * - `bildirim-plan-adaylar`: yanıt bekleyen teklifler, yapılandırılmış (an, etkinlik sözcüğü, zaman ifadesi), 24 saat.
 * - `bildirim-plan-fisler`: bekleyen fişler (konuşmanın adı, şablon başlık, zaman ifadesi, seçenekler); zamanı geçince.
 * - `bildirim-plan-kararlar`: "Ekle" ve "Değil" denen fişlerin anahtarı (konuşma kimliği ve an), [KARAR_SAKLAMA_MS].
 * - `bildirim-plan-olcum`: ölçüm kapısının sayacı (EZBER.md §4.4): karar verilen kesin aday, değiştirilmeden eklenen
 *   ve değiştirilmeden eklenenlerin konuşma kimlikleri (en çok [OtomatikKapi.EN_AZ_KONUSMA] tane; kapının çeşitlilik
 *   koşulu için).
 * - `bildirim-plan-otomatik`: otomatik kipin türetilmiş hâli (kapının açıldığı ve kendini durdurduğu an, bekleyen tek
 *   duyuru); [OtomatikDefteri].
 * - `bildirim-plan-eklenenler`: kendiliğinden eklenen planlar (kayıt kimliği, konuşma kimliği ve adı, paket, an,
 *   etkinlik, şablon başlık, iletinin anı, ekleme ve geri alma anı); [OtomatikDefteri]. İleti metni ve zaman ifadesi yok.
 * Kalıcı ayar (`mesaj-plan-ayar`): anahtar, dışlanan uygulamalar ve kullanıcının otomatik ekleme seçimi; geçmiş silinince
 * kalır, ayardır.
 */

/** [MesajOkuyucu]'nun bellekteki bağlamı: tuz, konuşma takipçisi, görülen parmak izleri (iz -> işlenme anı). */
class PlanBaglami(
    val tuz: ByteArray,
    val takipci: PlanTakipcisi,
    val gorulen: MutableMap<String, Long>,
    val dislanan: Set<String>,
)

/** Bir bildirimin okunmasından çıkan: metin taşımaz. */
data class PlanOkumasi(val adaylar: List<PlanAdayi>)

/** Tanıyıcının bir bulgusu ve bildirimin paketi (uygulama). [bulgu] metin taşımaz (yalnız zaman ifadesi, §4.8). */
data class PlanAdayi(val paket: String, val bulgu: PlanBulgusu)

/** Ölçüm kapısının sayacı (EZBER.md §4.4): [karar] karar verilen kesin aday, [degismeden] değiştirilmeden eklenen. */
data class PlanOlcumu(val karar: Int, val degismeden: Int)

/**
 * Ezber sayfasındaki bir plan fişi (EZBER.md §8.3).
 * @property kesin tanıyıcı kesin saydı. Ölçüm kapısına ve kendiliğinden eklemeye yalnız [otomatikUygun] olan girer;
 *   otomatik kip açıkken öyle bir aday fiş olmadan eklenir (`KendiligindenEkleyici`), fiş olarak yalnız geri düşünce gelir.
 * @property secenekler saatli fişte bir ya da iki an (iki: saat belirsiz, kullanıcı seçer); günlü fişte boş.
 * @property cakisanSaat aynı gün aynı konuşmanın adını taşıyan, saati farklı kayıt (okurken hesaplanır).
 * @property uygulama uygulamanın görünen adı (okurken; bilinmiyorsa `null`).
 * @property gerekceler tanıyıcının gerekçe kodları (fişin türünü ayırır: [Gerekce.BILDIRIM] bildirilen olay,
 *   [Gerekce.GRUP] grup); metin taşımaz. Bu alan eklenmeden önce saklanan satırlar boş küme okunur.
 */
data class PlanFisi(
    val id: String,
    val kesin: Boolean,
    val konusmaKimligi: String,
    val konusmaAdi: String,
    val paket: String,
    val grup: Boolean,
    val secenekler: List<LocalDateTime>,
    val gun: LocalDate?,
    val gunBolumu: GunBolumu?,
    val dilim: ZoneId,
    val etkinlik: Etkinlik?,
    val baslik: String,
    val ifade: String,
    val iletiAniMs: Long,
    val sonMs: Long,
    val cakisanSaat: LocalTime? = null,
    val uygulama: String? = null,
    val gerekceler: Set<Gerekce> = emptySet(),
) {
    val gunFisi: Boolean get() = secenekler.isEmpty()

    /** Karşı tarafın bildirdiği olay ("yarın 9da iş var"): ortak plan değil, hiçbir yoldan kesinleşmez. */
    val bildirim: Boolean get() = Gerekce.BILDIRIM in gerekceler

    /** Kendiliğinden eklemeye uygun (tek kural: [OtomatikUygunluk]); ölçüm kapısı yalnız bunları sayar. */
    val otomatikUygun: Boolean get() = OtomatikUygunluk.uygun(kesin, grup, gerekceler, secenekler.size)
}

/** Bekleyen fişleri, kararları ve sayacı yazan saf katman ([GozlemDeposu] tabloları). Bütün yazımlar [KILIT]'te. */
class MesajPlanDefteri(private val depo: GozlemDeposu) {
    companion object {
        const val AYAR = "mesaj-plan-ayar"
        const val TUZ = "bildirim-plan-tuz"
        const val IZLER = "bildirim-plan-izler"
        const val ADAYLAR = "bildirim-plan-adaylar"
        const val FISLER = "bildirim-plan-fisler"
        const val KARARLAR = "bildirim-plan-kararlar"
        const val OLCUM = "bildirim-plan-olcum"
        const val OTOMATIK = "bildirim-plan-otomatik"
        const val EKLENENLER = "bildirim-plan-eklenenler"
        val VERI_TABLOLARI = listOf(TUZ, IZLER, ADAYLAR, FISLER, KARARLAR, OLCUM, OTOMATIK, EKLENENLER)

        /**
         * [KARARLAR]'daki karar kodları: `e` "Ekle", `d` "Değil" (ve kendiliğinden eklenenin geri alınması: geri alınan
         * yeniden doğmaz), `o` kendiliğinden eklendi, `s` eşi var, sessizce düştü (yeniden önerilmez).
         */
        const val KARAR_OTOMATIK = "o"
        const val KARAR_SESSIZ = "s"

        const val IZ_SAKLAMA_MS = 48 * 3_600_000L
        const val KARAR_SAKLAMA_MS = 90 * 86_400_000L

        /** §4.5: aynı gün bu kadar yakın, adı ya da etkinliği taşıyan kayıt varsa fiş gösterilmez. */
        const val YAKIN_DK = 90L

        /** Bir grubun bekleyen bildirim fişi en çok (kalabalık grup sayfayı doldurmasın; sayfa en çok 3 fiş gösterir). */
        const val GRUP_BILDIRIM_EN_COK = 2

        val KILIT = Any()

        private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
        private fun bayt(h: String) = ByteArray(h.length / 2) { h.substring(2 * it, 2 * it + 2).toInt(16).toByte() }
    }

    fun acikMi(): Boolean = depo.tablo(AYAR)["acik"] == "1"

    fun dislanan(): Set<String> = depo.tablo(AYAR)["disla"]?.split(',')?.filter { it.isNotBlank() }?.toSet().orEmpty()

    /** Kalıcı anahtarı kapıya yansıtır (süreç açılınca, dinleyici bağlanınca). */
    fun yukle() = synchronized(KILIT) { MesajKapisi.ayarla(acikMi()) }

    /** Anahtar. Kapanınca saklanan her şey (tuz, izler, adaylar, fişler, kararlar, sayaç) silinir. */
    fun ac(acik: Boolean) = synchronized(KILIT) {
        if (!acik) MesajKapisi.ayarla(false)
        depo.tabloYaz(AYAR, depo.tablo(AYAR) + ("acik" to if (acik) "1" else "0"))
        if (!acik) sil()
        MesajKapisi.ayarla(acik)
    }

    /** Veri tabloları (ayar kalır). */
    fun sil() = synchronized(KILIT) { for (t in VERI_TABLOLARI) depo.tabloYaz(t, emptyMap()) }

    /**
     * Dışlanan uygulamalar (kalıcı ayar): [disla] doğruysa [paket]'in bildirimleri okunmaz ve o uygulamadan bekleyen
     * fişler hemen kalkar; yanlışsa yeniden okunur. Bellekteki bağlam çağıranca bırakılmalı ([MesajPlanlari.disla]).
     */
    fun disla(paket: String, disla: Boolean) = synchronized(KILIT) {
        val yeni = if (disla) dislanan() + paket else dislanan() - paket
        depo.tabloYaz(AYAR, depo.tablo(AYAR) + ("disla" to yeni.sorted().joinToString(",")))
        if (disla) {
            val t = depo.tablo(FISLER)
            val kalan = t.filterValues { v -> fisCoz(v)?.paket != paket }
            if (kalan.size != t.size) depo.tabloYaz(FISLER, kalan)
        }
    }

    /**
     * Bellekteki bağlam (tuz yoksa üretilir; süresi dolan izler ve teklifler atılır). Anahtar kapalıyken (kapandıktan
     * sonra kuyrukta kalan bir bildirim dahil) diske hiçbir şey yazılmaz: boş, yalnız bellekte bir bağlam döner;
     * [kaydet] de kapalıyken yazmaz.
     */
    fun baglam(simdiMs: Long, dilim: ZoneId): PlanBaglami = synchronized(KILIT) {
        if (!acikMi()) {
            return PlanBaglami(ByteArray(32).also { SecureRandom().nextBytes(it) }, PlanTakipcisi(PlanTaniyici(dilim)), LinkedHashMap(), dislanan())
        }
        val tuz = depo.tablo(TUZ)["t"]?.takeIf { it.length == 64 }?.let(::bayt)
            ?: ByteArray(32).also { SecureRandom().nextBytes(it); depo.tabloYaz(TUZ, mapOf("t" to hex(it))) }
        val izler = depo.tablo(IZLER).mapNotNull { (k, v) -> v.toLongOrNull()?.takeIf { simdiMs - it < IZ_SAKLAMA_MS }?.let { k to it } }.toMap()
        val teklifler = depo.tablo(ADAYLAR).mapNotNull { (_, v) -> teklifCoz(v) }
        PlanBaglami(tuz, PlanTakipcisi(PlanTaniyici(dilim), baslangic = teklifler), LinkedHashMap(izler), dislanan())
    }

    /**
     * Okumanın sonucunu yazar: izler, bekleyen teklifler, yeni fişler. Daha önce karar verilen ya da zaten bekleyen
     * fiş yeniden doğmaz; aynı plan kesinleşirse bekleyen fiş kesin olur. İptal işareti o konuşmanın bekleyen
     * fişini kaldırır. Döner: yeni fiş sayısı.
     */
    fun kaydet(b: PlanBaglami, o: PlanOkumasi?, simdiMs: Long): Int = synchronized(KILIT) {
        if (!acikMi()) return 0
        depo.tabloYaz(IZLER, b.gorulen.filterValues { simdiMs - it < IZ_SAKLAMA_MS }.mapValues { it.value.toString() })
        depo.tabloYaz(ADAYLAR, b.takipci.bekleyenTeklifler(Instant.ofEpochMilli(simdiMs)).associate { it.konusmaKimligi to teklifKodla(it) })
        if (o == null || o.adaylar.isEmpty()) return 0
        val kararlar = depo.tablo(KARARLAR)
        val fisler = LinkedHashMap(depo.tablo(FISLER))
        var yeni = 0
        for (a in o.adaylar) {
            val bl = a.bulgu
            when (bl.sinif) {
                PlanSinifi.KESIN, PlanSinifi.FIS, PlanSinifi.GUN_FISI -> {
                    val f = fis(a) ?: continue
                    if (f.id in kararlar || f.sonMs <= simdiMs) continue
                    val eski = fisler[f.id]?.let(::fisCoz)
                    if (eski != null && (eski.kesin || !f.kesin)) continue
                    if (f.grup && f.bildirim && !grupBildirimi(fisler, f, simdiMs)) continue
                    fisler[f.id] = fisKodla(f)
                    if (eski == null) yeni++
                }
                PlanSinifi.IPTAL_ISARETI -> {
                    val kim = bl.konusma.kimlik
                    fisler.entries.removeAll { (_, v) -> fisCoz(v)?.let { it.konusmaKimligi == kim && (bl.secenekler.isEmpty() || it.secenekler.any { s -> s in bl.secenekler }) } == true }
                }
                PlanSinifi.KAYMA_ISARETI -> Unit
            }
        }
        depo.tabloYaz(FISLER, fisler)
        yeni
    }

    /**
     * Grupta bildirilen olayın korkulukları (birebirde yoktur). Aynı grubun aynı gün aynı olayı için tek fiş: başka
     * bir üye aynı saati yinelerse yeni fiş doğmaz (yeni ileti daha belirliyse, iki seçenekten birini söylüyorsa, onun
     * yerine geçer); saat farklıysa düzeltme sayılır, sonra yazılan kalır. Grup başına en çok [GRUP_BILDIRIM_EN_COK]
     * bekleyen bildirim fişi: fazlasında en yakın planlar kalır. Döner: [f] yazılsın mı; yerine geçtiklerini
     * [fisler]'den siler.
     */
    private fun grupBildirimi(fisler: MutableMap<String, String>, f: PlanFisi, simdiMs: Long): Boolean {
        fun ayniGrup() = fisler.entries.mapNotNull { (k, v) ->
            fisCoz(v)?.takeIf { it.konusmaKimligi == f.konusmaKimligi && it.bildirim && it.sonMs > simdiMs }?.let { k to it }
        }
        for ((k, e) in ayniGrup().filter { it.second.etkinlik == f.etkinlik && it.second.gun == f.gun }) {
            val ortak = e.secenekler.any { it in f.secenekler }
            val dahaBelirli = ortak && f.secenekler.size < e.secenekler.size && e.secenekler.containsAll(f.secenekler)
            if (ortak && !dahaBelirli) return false
            if (!ortak && f.iletiAniMs < e.iletiAniMs) return false
            fisler.remove(k)
        }
        val kalan = ayniGrup()
        if (kalan.size >= GRUP_BILDIRIM_EN_COK) {
            val enGec = kalan.maxBy { it.second.secenekler.min() }
            if (f.secenekler.min() >= enGec.second.secenekler.min()) return false
            fisler.remove(enGec.first)
        }
        return true
    }

    internal fun fis(a: PlanAdayi): PlanFisi? {
        val b = a.bulgu
        val gun = b.gun ?: return null
        val gunFisi = b.sinif == PlanSinifi.GUN_FISI
        val son = b.sonGecerlilik ?: return null
        val id = if (gunFisi) "${b.konusma.kimlik}|g$gun" else b.tekilAnahtari ?: "${b.konusma.kimlik}|s${b.secenekler.joinToString(",")}"
        return PlanFisi(
            id = id, kesin = b.sinif == PlanSinifi.KESIN, konusmaKimligi = b.konusma.kimlik,
            konusmaAdi = Sozluk.gorunurAd(b.konusma.ad), paket = a.paket, grup = b.konusma.grup,
            secenekler = if (gunFisi) emptyList() else b.secenekler, gun = gun,
            gunBolumu = b.gunBolumu, dilim = b.saatDilimi, etkinlik = b.etkinlik, baslik = b.baslik, ifade = b.ifade,
            iletiAniMs = b.iletiAni.toEpochMilli(), sonMs = son.toEpochMilli(), gerekceler = b.gerekceler,
        )
    }

    /**
     * Bekleyen fişler, en yakın plan önce. Zamanı geçen fiş silinir. [ajanda] verilirse (§4.5): aynı gün ±90 dakika
     * içinde başlığı konuşmanın adını ya da etkinlik sözcüğünü taşıyan kayıt varsa fiş gösterilmez; aynı başlık ve
     * aynı an kapanmış kayıtta varsa da gösterilmez; aynı gün konuşmanın adını taşıyan, saati farklı kayıt varsa saati
     * [PlanFisi.cakisanSaat]'e yazılır. Ajanda okunamazsa (`null`) fiş olduğu gibi gösterilir.
     */
    fun fisler(simdiMs: Long, ajanda: ((LocalDate) -> List<AjandaIsi>?)? = null): List<PlanFisi> {
        val hepsi = synchronized(KILIT) {
            val t = depo.tablo(FISLER)
            val kalan = t.filterValues { v -> fisCoz(v)?.let { it.sonMs > simdiMs } == true }
            if (kalan.size != t.size) depo.tabloYaz(FISLER, kalan)
            kalan.values.mapNotNull(::fisCoz)
        }
        val gunler = HashMap<LocalDate, List<AjandaIsi>?>()
        return hepsi.mapNotNull { f ->
            val isler = if (ajanda == null) null else gunler.getOrPut(f.gun!!) { runCatching { ajanda(f.gun) }.getOrNull() }
            if (isler == null) f else elendi(f, isler)
        }.sortedWith(compareBy({ it.secenekler.minOrNull() ?: it.gun!!.atStartOfDay() }, { it.id }))
    }

    /**
     * §4.5 tekilleştirmesi (fiş gösterilirken ve kendiliğinden eklemeden önce aynı kural): `null` aynı gün yakın ve ilgili
     * açık kayıt ya da aynı başlık ve anda kapanmış kayıt var; [PlanFisi.cakisanSaat] dolu aynı adlı, saati farklı kayıt.
     */
    internal fun elendi(f: PlanFisi, isler: List<AjandaIsi>): PlanFisi? {
        val ad = kucuk(f.konusmaAdi)
        val soz = f.etkinlik?.ad?.let(::kucuk)
        val an = f.secenekler.singleOrNull()?.toLocalTime()
        var cakisan: LocalTime? = null
        for (i in isler) {
            val b = kucuk(i.baslik)
            val adli = ad in b
            val ilgili = adli || (soz != null && soz in b)
            if (i.durum != IsDurumu.ACIK) {
                if (kucuk(f.baslik) == b && i.saat == an) return null
                continue
            }
            if (f.gunFisi) {
                if (ilgili) return null
                continue
            }
            val s = i.saat ?: continue
            val yakin = f.secenekler.any { o -> kotlin.math.abs(java.time.Duration.between(o.toLocalTime(), s).toMinutes()) <= YAKIN_DK }
            if (ilgili && yakin) return null
            if (adli && cakisan == null) cakisan = s
        }
        return if (cakisan != null) f.copy(cakisanSaat = cakisan) else f
    }

    /**
     * Fişe karar: [kabul] doğruysa "Ekle" (kayıt çağıranın işi), değilse "Değil". Fiş kalkar, anahtarı
     * [KARAR_SAKLAMA_MS] boyunca yeniden önerilmez; kendiliğinden eklemeye uygun fişse ([PlanFisi.otomatikUygun]) sayaç
     * ilerler ([degismeden]: önerilen değerlerle eklendi) ve ölçüm kapısı yeniden tartılır ([OtomatikDefteri.kapiyiTart]:
     * koşullar tutunca kip kendiliğinden açılır, bir kez duyurulur). Döner: kaldırılan fiş (yoksa `null`).
     */
    fun karar(id: String, kabul: Boolean, degismeden: Boolean, simdiMs: Long): PlanFisi? = synchronized(KILIT) {
        val t = depo.tablo(FISLER)
        val f = t[id]?.let(::fisCoz) ?: return null
        depo.tabloYaz(FISLER, t - id)
        kararYaz(id, if (kabul) "e" else "d", simdiMs)
        if (f.otomatikUygun) {
            val o = olcum()
            val ekle = kabul && degismeden
            olcumYaz(PlanOlcumu(o.karar + 1, o.degismeden + if (ekle) 1 else 0), if (ekle) f.konusmaKimligi else null)
            OtomatikDefteri(depo).kapiyiTart(simdiMs)
        }
        f
    }

    /** [id] için bir karar yazar (süresi dolanları atarak). */
    private fun kararYaz(id: String, kod: String, simdiMs: Long) {
        val k = depo.tablo(KARARLAR).filterValues { v -> v.substringAfter('\t').toLongOrNull()?.let { simdiMs - it < KARAR_SAKLAMA_MS } == true }
        depo.tabloYaz(KARARLAR, k + (id to "$kod\t$simdiMs"))
    }

    /** [id] için (süresi dolmamış) bir karar var mı: varsa o plan ne fiş olur ne kendiliğinden eklenir. */
    fun kararVar(id: String): Boolean = synchronized(KILIT) { id in depo.tablo(KARARLAR) }

    /**
     * Kendiliğinden eklendi: anahtarı kararlara girer (fiş olarak yeniden doğmaz) ve aynı konuşmanın bu anı taşıyan
     * bekleyen fişleri (teklif fişi, iki seçenekli fiş) kalkar. Anahtar kapalıysa hiçbir şey yazılmaz.
     */
    fun otomatikEklendi(f: PlanFisi, simdiMs: Long) = synchronized(KILIT) {
        if (!acikMi()) return
        kararYaz(f.id, KARAR_OTOMATIK, simdiMs)
        val t = depo.tablo(FISLER)
        val kalan = t.filter { (k, v) -> k != f.id && fisCoz(v)?.let { it.konusmaKimligi == f.konusmaKimligi && it.secenekler.any { s -> s in f.secenekler } } != true }
        if (kalan.size != t.size) depo.tabloYaz(FISLER, kalan)
    }

    /** Eşi var (`bildirim_esi`): sessizce düşer, iz bırakmaz, yeniden önerilmez. Bekleyen aynı fiş de kalkar. */
    fun sessizDus(id: String, simdiMs: Long) = synchronized(KILIT) {
        if (!acikMi()) return
        kararYaz(id, KARAR_SESSIZ, simdiMs)
        val t = depo.tablo(FISLER)
        if (id in t) depo.tabloYaz(FISLER, t - id)
    }

    /**
     * Kendiliğinden eklenen plan kayda dönüşemedi (eski servisin reddi, `bildirim_yolu`): kararı kalkar, fiş olarak
     * sunulur (kaybolmaz). Zamanı geçmişse ya da anahtar kapalıysa hiçbir şey olmaz. Döner: fiş yazıldı mı.
     */
    fun fiseDondur(f: PlanFisi, simdiMs: Long): Boolean = synchronized(KILIT) {
        if (!acikMi() || f.sonMs <= simdiMs) return false
        val k = depo.tablo(KARARLAR)
        if (k[f.id]?.startsWith(KARAR_OTOMATIK) == true) depo.tabloYaz(KARARLAR, k - f.id)
        else if (f.id in k) return false
        depo.tabloYaz(FISLER, depo.tablo(FISLER) + (f.id to fisKodla(f.copy(cakisanSaat = null, uygulama = null))))
        true
    }

    /** Kendiliğinden eklenenin geri alınması: anahtarı "Değil" olur; plan hiçbir yoldan yeniden doğmaz (§4.5). */
    fun geriAlindi(id: String, simdiMs: Long) = synchronized(KILIT) {
        if (!acikMi()) return
        kararYaz(id, "d", simdiMs)
    }

    /**
     * Bekleyen fişin saklanan hâli: anahtar açık, fiş tabloda ve zamanı geçmemişse; değilse `null`. "Ekle" bununla
     * başlar: ekranın elindeki eski kopya (silinmiş, kapatılmış, zaten eklenmiş fiş) kayıt doğuramaz.
     */
    fun bekleyen(id: String, simdiMs: Long): PlanFisi? = synchronized(KILIT) {
        if (!acikMi()) return null
        depo.tablo(FISLER)[id]?.let(::fisCoz)?.takeIf { it.sonMs > simdiMs }
    }

    /** "Değil"in geri alınması: fiş ve sayaç eski hâline döner. */
    fun degiliGeriAl(f: PlanFisi) = synchronized(KILIT) {
        if (!acikMi()) return
        val k = depo.tablo(KARARLAR)
        if (k[f.id]?.startsWith("d") != true) return
        depo.tabloYaz(KARARLAR, k - f.id)
        depo.tabloYaz(FISLER, depo.tablo(FISLER) + (f.id to fisKodla(f.copy(cakisanSaat = null, uygulama = null))))
        if (f.otomatikUygun) {
            val o = olcum()
            olcumYaz(PlanOlcumu(maxOf(0, o.karar - 1), o.degismeden), null)
        }
    }

    fun olcum(): PlanOlcumu {
        val t = depo.tablo(OLCUM)
        return PlanOlcumu(t["n"]?.toIntOrNull() ?: 0, t["k"]?.toIntOrNull() ?: 0)
    }

    /** Değiştirilmeden eklenen kesin adayların kaç ayrı konuşmadan geldiği (en çok [OtomatikKapi.EN_AZ_KONUSMA]). */
    fun olcumKonusmaSayisi(): Int = depo.tablo(OLCUM).keys.count { it.startsWith("s") }

    /**
     * Sayacı yazar; [konusma] verilirse ayrı konuşmalar kümesine girer. Küme kapının koşulu kadar ([OtomatikKapi.EN_AZ_KONUSMA])
     * kimlik tutar, fazlasını tutmaz (gereğinden çok iz saklanmaz).
     */
    private fun olcumYaz(o: PlanOlcumu, konusma: String?) {
        val eski = depo.tablo(OLCUM).filterKeys { it.startsWith("s") }
        val kume = eski.values.toMutableSet()
        if (konusma != null && kume.size < OtomatikKapi.EN_AZ_KONUSMA) kume += konusma
        depo.tabloYaz(OLCUM, mapOf("n" to o.karar.toString(), "k" to o.degismeden.toString()) + kume.sorted().mapIndexed { i, k -> "s$i" to k })
    }

    // ---- kodlama (TSV; dizeler TsvKacis ile) ---------------------------------------------------------------------

    private fun kucuk(s: String) = s.lowercase(java.util.Locale.forLanguageTag("tr"))

    private fun ya(s: String?) = s?.let(TsvKacis::kac) ?: "-"
    private fun yo(s: String?) = s?.takeIf { it != "-" }?.let(TsvKacis::coz)

    private fun fisKodla(f: PlanFisi) = listOf(
        f.id.let(TsvKacis::kac), if (f.kesin) "1" else "0", f.konusmaKimligi, ya(f.konusmaAdi), ya(f.paket), if (f.grup) "1" else "0",
        f.secenekler.joinToString(",").ifEmpty { "-" }, f.gun?.toString() ?: "-", f.gunBolumu?.name ?: "-", f.dilim.id,
        f.etkinlik?.name ?: "-", ya(f.baslik), ya(f.ifade), f.iletiAniMs.toString(), f.sonMs.toString(),
        f.gerekceler.joinToString(",") { it.name }.ifEmpty { "-" },
    ).joinToString("\t")

    /**
     * Gerekçeler 16. sütundadır (sonradan eklendi): o sütunu taşımayan eski satır boş küme, tanınmayan kod
     * (sonraki bir sürümden) yok sayılır; satır yine okunur.
     */
    private fun fisCoz(v: String): PlanFisi? = runCatching {
        val p = v.split('\t')
        PlanFisi(
            id = TsvKacis.coz(p[0]), kesin = p[1] == "1", konusmaKimligi = p[2], konusmaAdi = yo(p[3])!!, paket = yo(p[4])!!,
            grup = p[5] == "1", secenekler = p[6].takeIf { it != "-" }?.split(',')?.map(LocalDateTime::parse).orEmpty(),
            gun = p[7].takeIf { it != "-" }?.let(LocalDate::parse), gunBolumu = p[8].takeIf { it != "-" }?.let(GunBolumu::valueOf),
            dilim = ZoneId.of(p[9]), etkinlik = p[10].takeIf { it != "-" }?.let(Etkinlik::valueOf), baslik = yo(p[11])!!,
            ifade = yo(p[12]).orEmpty(), iletiAniMs = p[13].toLong(), sonMs = p[14].toLong(),
            gerekceler = p.getOrNull(15)?.takeIf { it != "-" }?.split(',')
                ?.mapNotNull { k -> Gerekce.entries.firstOrNull { it.name == k } }?.toSet().orEmpty(),
        )
    }.getOrNull()

    private fun teklifKodla(b: BekleyenTeklif) = listOf(
        b.konusmaKimligi, b.secenekler.joinToString(",").ifEmpty { "-" }, b.etkinlik?.name ?: "-", b.yerTuru?.name ?: "-",
        ya(b.ifade), b.teklifEden.name, b.teklifAni.toEpochMilli().toString(), if (b.kesinlesemez) "1" else "0",
        b.engeller.joinToString(",") { it.name }.ifEmpty { "-" },
    ).joinToString("\t")

    private fun teklifCoz(v: String): BekleyenTeklif? = runCatching {
        val p = v.split('\t')
        BekleyenTeklif(
            konusmaKimligi = p[0], secenekler = p[1].takeIf { it != "-" }?.split(',')?.map(LocalDateTime::parse).orEmpty(),
            etkinlik = p[2].takeIf { it != "-" }?.let(Etkinlik::valueOf), yerTuru = p[3].takeIf { it != "-" }?.let(YerTuru::valueOf),
            ifade = yo(p[4]).orEmpty(), teklifEden = GonderenTuru.valueOf(p[5]), teklifAni = Instant.ofEpochMilli(p[6].toLong()),
            kesinlesemez = p[7] == "1", engeller = p[8].takeIf { it != "-" }?.split(',')?.map(Gerekce::valueOf)?.toSet().orEmpty(),
        )
    }.getOrNull()
}

/**
 * Android kabuğu: bellekteki bağlam süreç başına tektir ve yalnız gözlemin iş parçacığında (`Gozlem.yurutucu`)
 * kullanılır. Anahtar kapanınca ya da bildirim kaynağının verisi silinince bırakılır ([bellegiBirak]).
 */
object MesajPlanlari {
    @Volatile
    private var bellek: PlanBaglami? = null

    private fun defter(c: Context) = MesajPlanDefteri(Gozlem.motor(c).depo)

    @JvmStatic
    fun yukle(c: Context) = defter(c).yukle()

    @JvmStatic
    fun baglam(c: Context): PlanBaglami =
        bellek ?: defter(c).baglam(System.currentTimeMillis(), ZoneId.systemDefault()).also { bellek = it }

    /**
     * Okumanın sonucu: kendiliğinden eklemeye uygun ve kip açıksa kayıt ([OtomatikEkleme]), öteki her şey eskisi gibi
     * fiş ([MesajPlanDefteri.kaydet]). Arayüz açık olmasa da çalışır (dinleyicinin iş parçacığında).
     */
    @JvmStatic
    fun isle(c: Context, o: PlanOkumasi?) {
        val b = bellek ?: return
        OtomatikEkleme.isle(c, b, o)
    }

    fun ac(c: Context, acik: Boolean) {
        bellek = null
        defter(c).ac(acik)
    }

    /** Uygulamayı dışlar ya da geri alır; bağlam bir sonraki bildirimde yeni listeyle kurulur. */
    fun disla(c: Context, paket: String, disla: Boolean) {
        defter(c).disla(paket, disla)
        bellek = null
    }

    fun bellegiBirak() {
        bellek = null
    }
}
