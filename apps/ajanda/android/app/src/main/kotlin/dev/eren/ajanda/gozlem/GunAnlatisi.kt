package dev.eren.ajanda.gozlem

import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlin.math.abs

/**
 * Başlık kurallarının (§10.2) "haftalık ortalaması": önceki yedi günün bitmiş, verili günlerinden. Bir alan için en
 * az üç gün yoksa `null` (o kural sınanmaz).
 */
data class AnlatiBaglami(val ilkElAlmaDk: Double?, val bitenIs: Double?, val adim: Double?) {
    companion object {
        val BOS = AnlatiBaglami(null, null, null)

        fun gunlerden(oncekiGunler: List<GunOzeti>): AnlatiBaglami {
            val l = oncekiGunler.filter { it.tamamlandi && !it.bos }
            fun ort(f: (GunOzeti) -> Int?): Double? = l.mapNotNull(f).takeIf { it.size >= 3 }?.average()
            return AnlatiBaglami(ort { it.ilkElAlmaDk }, ort { it.bitenIs }, ort { it.adim?.takeIf { a -> a > 0 } })
        }
    }
}

/**
 * Günün Türkçe hikâyesi (saf; cihazda, şablonla; KULIS.md §10.1, §10.2, §10.6).
 *
 * Ses: anlatıcı suflördür; ikinci tekil kişiye konuşur ("dokundun", "bıraktın"), kendinden söz etmez. Yargı yok
 * ("çok", "fazla", "boşa" kullanılmaz), sebep iddiası yok. Gün sürüyorsa "şimdilik" ve şimdiki zaman. Sayılar 1–9
 * yazıyla, süreler insan diliyle (§10.7); 00:00 "gece yarısı" yazılır.
 *
 * Hikâye tek paragraftır, dört yuvadan kurulur (açılış, işler, dönüm, kapanış) ve gün bittiyse sonuna gecenin uyku
 * tahmini eklenir. Her yuvada koşulu tutan ilk kalıp alınır; eşdeğer kalıplar arasında gün tarihinden türeyen tohumla
 * seçilir (aynı gün hep aynı metin). Bilinmeyen sayı cümleye girmez; iş adları “…” içinde yazılır.
 */
object GunAnlatisi {

    /** Dönüm yuvasına aday olmak için en kısa ekran bloğu, telefonsuz ara ve en küçük plan sapması (dk). */
    const val UZUN_BLOK_DK = 45
    const val SESSIZ_ARA_DK = 120
    const val SAPMA_DK = 30

    fun kur(o: GunOzeti, plan: PlanGercek?, halka: GunHalkasi, baglam: AnlatiBaglami? = null): Anlati {
        val s = Secici(o.tarih.toEpochDay())
        if (o.bos) {
            return Anlati(
                bosBaslik(o),
                listOf(
                    if (o.tamamlandi) "Bu gün için kaynaklar kapalıydı ya da gözlem henüz başlamamıştı."
                    else "Gün ilerledikçe olanlar bu deftere yazılacak.",
                ),
            )
        }
        val b = Bilgi(o, plan, halka)
        // Gün bittiyse kapanış (son ekran ve gecenin uykusu) ayrı paragraftır: oradaki saatler gece yarısını aşabilir
        // ve arayüzün hikâye çözücüsü saatleri paragraf başına yorumlar.
        val yuvalar = listOfNotNull(acilis(b, s), isler(b, s), donum(b))
        // PC cümlesi (KULIS-KAYNAKLAR.md §7.5) eskileri itmez: yalnız yer varsa ve dönüm PC'yi zaten anmadıysa.
        val pc = if (yuvalar.size < 3 && yuvalar.none { "; o sırada bilgisayar" in it }) pcCumlesi(b) else null
        val gun = (yuvalar + listOfNotNull(pc)).joinToString(" ")
        val gece = listOfNotNull(kapanis(b, s), uyku(b)).joinToString(" ")
        val paragraflar = (if (b.tamam) listOf(gun, gece) else listOf("$gun $gece".trim())).filter { it.isNotBlank() }
        return Anlati(
            baslik(b, baglam ?: AnlatiBaglami.BOS, s),
            paragraflar.ifEmpty { listOf(if (o.tamamlandi) "O güne ait yalnız birkaç iz var." else "Gün ilerledikçe olanlar bu deftere yazılacak.") },
        )
    }

    private fun bosBaslik(o: GunOzeti) = if (o.tamamlandi) "Kulise o gün pek bir şey düşmedi." else "Kulise bugün pek bir şey düşmedi."

    /** Gün başına sabit, cümle başına değişen seçim. */
    private class Secici(private val tohum: Long) {
        private var sira = 0
        fun sec(vararg secenekler: String): String {
            val i = Math.floorMod(tohum * 7919 + (sira++) * 104_729L, secenekler.size.toLong()).toInt()
            return secenekler[i]
        }
    }

    /** Yuvaların ortak hesabı. */
    private class Bilgi(val o: GunOzeti, val plan: PlanGercek?, val h: GunHalkasi) {
        fun yerel(ms: Long): ZonedDateTime = Instant.ofEpochMilli(ms).atZone(h.dilim)
        fun saat(ms: Long): LocalTime = yerel(ms).toLocalTime()
        fun an(t: LocalTime): Long = h.saattenAn(t)

        val planIdleri: Set<String> = plan?.satirlar?.map { it.kimlik }?.toSet().orEmpty()
        val disaridan: Int = h.bitenIsler.count { it.kimlik !in planIdleri }
        val bitti: Int = (plan?.biten ?: 0) + disaridan
        val toplam: Int = (plan?.planli ?: 0) + disaridan
        val tasinan: List<Erteleme> = plan?.ertelemeler.orEmpty()
        val saatliler: List<PlanSatiri> = plan?.satirlar.orEmpty().filter { it.planSaati != null && it.durum != IsDurumu.IPTAL }

        /** Gün sürüyorsa şimdiki an, bittiyse gün sonu. */
        val ufukMs: Long = minOf(h.simdiMs, h.bitMs)
        val tamam: Boolean = o.tamamlandi

        fun ekranDk(bas: Long, bit: Long): Int = (h.ekranDilimleri.sumOf { d -> Aralik(d.basMs, d.bitMs).kesisim(Aralik(bas, bit))?.sureMs ?: 0L } / 60_000).toInt()
    }

    // ---- başlık (§10.2) ----------------------------------------------------------------------------------------------

    private fun baslik(b: Bilgi, bg: AnlatiBaglami, s: Secici): String {
        val o = b.o
        val biten = b.bitti
        val planTuttu = b.saatliler.size >= 3 && b.saatliler.all { GunHesabi.vaktinde(it) }
        val ogle = b.an(LocalTime.NOON)
        val sabahBiten = b.h.bitenIsler.count { it.anMs != null && it.anMs < ogle }
        val aksam = b.an(LocalTime.of(18, 0))
        val ogledenSonra = b.h.bitenIsler.count { it.anMs != null && it.anMs >= ogle && it.anMs < aksam }
        val ogleSonuGecti = b.tamam || b.ufukMs >= b.an(LocalTime.of(18, 0))
        val ekranBilinir = o.ekranDk != null && (o.kapsam[Kaynak.EKRAN] ?: 0.0) >= 0.9
        val ogleBas = b.an(LocalTime.of(11, 0))
        val ogleBit = b.an(LocalTime.of(16, 0))
        val ilkDk = o.ilkElAlmaDk
        return when {
            planTuttu -> if (b.tamam) "Plan tuttu." else "Plan şimdilik tutuyor."
            b.tamam && ilkDk != null && bg.ilkElAlmaDk != null && bg.bitenIs != null &&
                ilkDk >= bg.ilkElAlmaDk + 60 && biten >= 1 && biten >= bg.bitenIs -> "Gün geç açıldı, güçlü kapandı."
            ogleSonuGecti && ogledenSonra >= 3 && ogledenSonra >= 2 * sabahBiten -> "Sakin bir sabah, kalabalık bir öğleden sonra."
            o.adim != null && bg.adim != null && o.adim >= 5000 && o.adim >= 1.5 * bg.adim -> "Yürüyerek geçen bir gün."
            ekranBilinir && b.ufukMs >= ogleBit && (o.elAlma ?: 0) >= 3 && b.ekranDk(ogleBas, ogleBit) <= 15 -> "Ekransız bir öğle."
            b.tasinan.size >= 2 && biten <= 1 -> if (b.tamam) "Erteleme günüydü; olur böyle." else "Bugün erteleme günü; olur böyle."
            b.toplam >= 3 && biten == b.toplam && b.tasinan.isEmpty() -> if (b.tamam) "Yarına bir şey kalmadı." else "Yarına şimdilik bir şey kalmadı."
            biten == 0 && b.toplam == 0 && b.tasinan.isEmpty() && (o.elAlma ?: 0) == 0 && (o.adim ?: 0) < 500 &&
                (o.pc?.dk ?: 0) < UZUN_BLOK_DK -> bosBaslik(o)
            b.tamam -> "${TurkceMetin.gunAdi(o.tarih)} böyle geçti."
            // "Gün şimdilik … gidiyor" kapanış yuvasında; başlık onu tekrarlamaz.
            else -> "${TurkceMetin.gunAdi(o.tarih)} henüz sürüyor."
        }
    }

    private fun durum(b: Bilgi): String = when {
        b.bitti >= 3 -> "dolu"
        b.bitti == 0 && (b.o.elAlma ?: 0) <= 10 -> "sakin"
        else -> "dengeli"
    }

    // ---- 1. açılış ---------------------------------------------------------------------------------------------------

    private fun acilis(b: Bilgi, s: Secici): String? {
        val o = b.o
        val u = o.uyku
        val ilk = o.ilkElAlma
        if (u != null && u.suruyor) return "Telefon ${TurkceMetin.andan(b.saat(u.basMs))} beri kenarda; belki hâlâ uyuyorsun."
        if (ilk != null) {
            val ilkMs = ilk.toInstant().toEpochMilli()
            val ilkUygulama = b.h.ekranDilimleri.firstOrNull {
                it.paket != null && it.tur?.sayilir == true && it.basMs >= ilkMs && it.basMs - ilkMs <= 30 * 60_000L
            }?.uygulamaAdi
            val t = TurkceMetin.anda(ilk.toLocalTime())
            return if (ilkUygulama != null) s.sec("Telefona ilk $t dokundun.", "Gün $t başladı; ilk açılan $ilkUygulama oldu.")
            else "Telefona ilk $t dokundun."
        }
        if (o.ekranDk == null && b.plan != null) {
            // İzinsiz: günün ilk ajanda olayı (kesin bitiş ya da erteleme anı).
            val anlar = b.h.bitenIsler.filter { it.kesin && it.anMs != null }.map { it.anMs!! } +
                b.tasinan.map { it.anMs }.filter { it in b.h.basMs until b.h.bitMs }
            anlar.minOrNull()?.let { return "Ajandaya ilk ${TurkceMetin.anda(b.saat(it))} uğradın." }
        }
        return null
    }

    // ---- 2. işler ----------------------------------------------------------------------------------------------------

    private fun isler(b: Bilgi, s: Secici): String? {
        val plan = b.plan ?: return null
        val tasinanSoz = tasinanHedefi(b)
        // Ek yan cümle: taşınan işler, yoksa (en az iki iş bittiyse) günün ilk biten işi (adı dokunulabilir değerdir).
        val ilkBiten = b.h.bitenIsler.filter { it.kesin && it.anMs != null }.minByOrNull { it.anMs!! }
        val ek = when {
            b.bitti > 0 && b.tasinan.isNotEmpty() -> "; ${TurkceMetin.yaziyla(b.tasinan.size)} iş de $tasinanSoz kaydı"
            // İzinsiz günde açılış zaten ilk ajanda anını söyler.
            b.bitti >= 2 && ilkBiten != null && b.o.ekranDk != null -> "; ilki “${ilkBiten.baslik}”, ${TurkceMetin.anda(b.saat(ilkBiten.anMs!!))}"
            else -> ""
        }
        val cumle = when {
            b.toplam == 0 && b.tasinan.isEmpty() -> return if (b.tamam) "Ajandada o gün için iş yoktu." else "Ajandada bugün için iş yok."
            b.bitti == 0 && b.tasinan.isNotEmpty() -> return "${buyuk(TurkceMetin.yaziyla(b.tasinan.size))} iş $tasinanSoz kaydı; acelesi yok."
            b.bitti == 0 -> return if (b.tamam) "${buyuk(TurkceMetin.yaziyla(plan.planli))} iş açık kaldı; acelesi yok."
            else "${buyuk(TurkceMetin.yaziyla(plan.planli))} iş seni bekliyor."
            b.saatliler.size >= 2 && plan.kalan == 0 && b.saatliler.all { GunHesabi.vaktinde(it) } -> "Planlı işlerin hepsi vaktinde bitti"
            b.bitti == b.toplam -> if (b.toplam == 1) "Günün tek işi kapandı" else "${buyuk(TurkceMetin.yaziyla(b.toplam))} işin hepsi kapandı"
            else -> {
                val kapandi = "${buyuk(TurkceMetin.yaziyla(b.toplam))} işin ${TurkceMetin.yaziylaIyelik(b.bitti)} kapandı"
                val bolum = gunBolumu(b)
                if (bolum != null) s.sec(kapandi, "$bolum ${TurkceMetin.yaziyla(b.bitti)} iş bitti") else kapandi
            }
        }
        return "$cumle$ek."
    }

    /** "Öğleye kadar" / "Akşama kadar" (bütün bitişler o saatten önceyse), gün sürüyorsa "Şu ana dek". */
    private fun gunBolumu(b: Bilgi): String? {
        if (!b.tamam) return "Şu ana dek"
        val anlar = b.h.bitenIsler.mapNotNull { it.anMs }
        if (anlar.size != b.h.bitenIsler.size || anlar.isEmpty()) return null
        val son = anlar.max()
        return when {
            son < b.an(LocalTime.NOON) -> "Öğleye kadar"
            son < b.an(LocalTime.of(18, 0)) -> "Akşama kadar"
            else -> null
        }
    }

    /** Taşınan işlerin gittiği yer: "yarına" (bugünse) / "ertesi güne", "tarihsizlere", "başka bir güne". */
    private fun tasinanHedefi(b: Bilgi): String {
        val gunler = b.tasinan.map { e -> e.yeniPlanMs?.let { b.yerel(it).toLocalDate() } }
        val ertesi = b.o.tarih.plusDays(1)
        return when {
            gunler.all { it == ertesi } -> if (b.tamam) "ertesi güne" else "yarına"
            gunler.all { it == null } -> "tarihsizlere"
            else -> "başka bir güne"
        }
    }

    // ---- 3. dönüm (günün en belirgin olayı) ---------------------------------------------------------------------------

    private fun donum(b: Bilgi): String? {
        data class Aday(val puan: Double, val metin: String)
        val adaylar = ArrayList<Aday>()
        enUzunBlok(b)?.let { (bas, bit, grup) ->
            val dk = ((bit - bas) / 60_000).toInt()
            val ar = arasi(b.saat(bas), b.saat(bit))
            adaylar += Aday(dk / 60.0, if (grup != null) "$ar ekran uzun açık kaldı, çoğu $grup." else "$ar ekran uzun açık kaldı.")
        }
        b.h.odakBloklari.filter { it.tur == OdakTuru.HAREKETLI && (it.adim ?: 0) >= 1500 }.maxByOrNull { it.adim ?: 0 }?.let { y ->
            val bolum = bolumAdi(b.saat(y.basMs))
            val adim = "${TurkceMetin.sayi(y.adim!!)} adım"
            adaylar += Aday(
                y.adim / 2500.0,
                if (bolum == "Akşamüstü" || bolum == "Akşam") "$bolum yürüyüşü ${adim}la günü toparladı." else "$bolum yürüyüşüne $adim sığdı.",
            )
        }
        b.h.odakBloklari.filter { it.tur == OdakTuru.SESSIZ && it.sureDk >= SESSIZ_ARA_DK }.maxByOrNull { it.sureDk }?.let { a ->
            adaylar += Aday(a.sureDk / 150.0, pcKenarda(b, a) ?: "${arasi(b.saat(a.basMs), b.saat(a.bitMs))} telefon hiç açılmadı.")
        }
        b.plan?.satirlar.orEmpty().filter { it.bitisKesin && it.farkDk != null && abs(it.farkDk) >= SAPMA_DK }.maxByOrNull { abs(it.farkDk!!) }?.let { p ->
            val f = p.farkDk!!
            adaylar += Aday(abs(f) / 45.0, "“${p.baslik}” planından ${TurkceMetin.insanSuresi(abs(f))} ${if (f > 0) "sonra" else "önce"} bitti.")
        }
        // Eşit puanda sıra: ekran bloğu, yürüyüş, sessiz ara, plan sapması (maxBy ilk eşiti döndürür).
        adaylar.filter { it.puan >= 1.0 }.maxByOrNull { it.puan }?.let { return it.metin }
        // Belirgin olay yoksa ve gün yalnız adımla görünüyorsa adım söylenir.
        val a = b.o.adim
        if (a != null && a > 0 && b.o.ekranDk == null && (b.o.kapsam[Kaynak.ADIM] ?: 0.0) >= 0.3) return "Gün boyu ${TurkceMetin.sayi(a)} adım attın."
        return null
    }

    // ---- PC (KULIS-KAYNAKLAR.md §7.5) -----------------------------------------------------------------------------

    /**
     * Telefonsuz ara PC'de geçtiyse (aranın en az yarısı PC dilimi; saatler uyuşuyorsa): "Telefon {süre} kenardaydı;
     * o sırada bilgisayarda {uygulama}." Uygulama aranın PC süresinin en az yarısını tutmuyorsa "o sırada bilgisayar
     * başındaydın". Ekranda olduğu gibi gösterilir: makine "bilgisayar"dır, "PC" yazılmaz (D6).
     */
    private fun pcKenarda(b: Bilgi, a: OdakBlogu): String? {
        val p = b.o.pc ?: return null
        if (p.saatUyusmuyor) return null
        val ara = Aralik(a.basMs, a.bitMs)
        if (PcHesabi.sureIcinde(b.h.pcDilimleri, ara) * 2 < ara.sureMs) return null
        val ad = PcHesabi.baskinAd(b.h.pcDilimleri, ara)
        val sure = TurkceMetin.insanSuresi(a.sureDk)
        return if (ad != null) "Telefon $sure kenardaydı; o sırada bilgisayarda $ad." else "Telefon $sure kenardaydı; o sırada bilgisayar başındaydın."
    }

    /**
     * Günün en uzun PC bloğu (en az [UZUN_BLOK_DK]): "Öğleden sonra iki buçuk saat bilgisayar başındaydın; çoğu {uygulama}."
     * Blok sürüyorsa: "14:05'ten beri bilgisayar başındasın; çoğu {uygulama}." Uygulama bloğun yarısını tutmuyorsa ek yok.
     */
    private fun pcCumlesi(b: Bilgi): String? {
        val blok = b.o.pc?.enUzunBlok ?: return null
        val dk = (blok.sureMs / 60_000).toInt()
        if (dk < UZUN_BLOK_DK) return null
        val ad = PcHesabi.baskinAd(b.h.pcDilimleri, blok)
        val suruyor = !b.tamam && blok.bitMs >= b.ufukMs - 5 * 60_000L
        val bas = if (suruyor) {
            "${TurkceMetin.andan(b.saat(blok.basMs))} beri bilgisayar başındasın"
        } else {
            val t = b.saat(blok.basMs)
            val bolum = if (t.hour < 4) "Gece" else bolumAdi(t).let { if (it == "Öğle") "Öğlen" else it }
            "$bolum ${TurkceMetin.insanSuresi(dk)} bilgisayar başındaydın"
        }
        return buyuk(if (ad != null) "$bas; çoğu $ad." else "$bas.")
    }

    /** "14:05–15:40 arası"; gece yarısında biten aralık "23:10'dan gece yarısına kadar" (00:00 yazılmaz). */
    private fun arasi(bas: LocalTime, bit: LocalTime): String = when {
        bit == LocalTime.MIDNIGHT -> "${TurkceMetin.andan(bas)} gece yarısına kadar"
        bas == LocalTime.MIDNIGHT -> "Gece yarısından ${TurkceMetin.saate(bit)} kadar"
        else -> "${TurkceMetin.aralik(bas, bit)} arası"
    }

    /** Art arda ekran dilimlerinin (aralarında en çok iki dakika) en uzun bloğu, en az [UZUN_BLOK_DK]. */
    private fun enUzunBlok(b: Bilgi): Triple<Long, Long, String?>? {
        val d = b.h.ekranDilimleri.sortedBy { it.basMs }
        if (d.isEmpty()) return null
        var enIyi: List<EkranDilimi>? = null
        var simdiki = ArrayList<EkranDilimi>()
        fun kapat() {
            if (simdiki.isNotEmpty() && (enIyi == null || simdiki.last().bitMs - simdiki.first().basMs > enIyi!!.last().bitMs - enIyi!!.first().basMs)) enIyi = simdiki
        }
        for (x in d) {
            if (simdiki.isNotEmpty() && x.basMs - simdiki.last().bitMs > 2 * 60_000L) {
                kapat()
                simdiki = ArrayList()
            }
            simdiki.add(x)
        }
        kapat()
        val blok = enIyi ?: return null
        val bas = blok.first().basMs
        val bit = blok.last().bitMs
        if (bit - bas < UZUN_BLOK_DK * 60_000L) return null
        val gruplar = blok.filter { it.tur != null }.groupBy { grupAdi(it.tur!!) }.mapValues { (_, l) -> l.sumOf { it.sureMs } }
        val enCok = gruplar.filterKeys { it != null }.maxByOrNull { it.value }
        val grup = enCok?.takeIf { it.value * 2 >= blok.sumOf { x -> x.sureMs } }?.key
        return Triple(bas, bit, grup)
    }

    /** Kulis'in üç grubu (KULIS.md §3.3; arayüzdeki `KulisGrubu` ile aynı eşleme), küçük harfle; "Diğer" `null`. */
    internal fun grupAdi(t: UygulamaTuru): String? = when (t) {
        UygulamaTuru.SOSYAL, UygulamaTuru.MESAJ, UygulamaTuru.ARAMA -> "sosyal ve mesaj"
        UygulamaTuru.VIDEO, UygulamaTuru.MUZIK, UygulamaTuru.OYUN, UygulamaTuru.FOTOGRAF -> "izle ve dinle"
        UygulamaTuru.OKUMA, UygulamaTuru.URETKENLIK, UygulamaTuru.HARITA, UygulamaTuru.TARAYICI -> "oku ve üret"
        else -> null
    }

    private fun bolumAdi(t: LocalTime): String = when (t.hour) {
        in 4..10 -> "Sabah"
        in 11..13 -> "Öğle"
        in 14..16 -> "Öğleden sonra"
        in 17..19 -> "Akşamüstü"
        else -> "Akşam"
    }

    // ---- 4. kapanış ve uyku ------------------------------------------------------------------------------------------

    private fun kapanis(b: Bilgi, s: Secici): String? {
        if (!b.tamam) return if (b.o.ekranDk != null || b.plan != null) "Gün şimdilik ${durum(b)} gidiyor." else null
        val son = b.o.sonKullanim ?: return null
        val t = son.toLocalTime()
        return when {
            son.toLocalDate().isAfter(b.o.tarih) && t != LocalTime.MIDNIGHT -> "Işıklar gece yarısını geçe, ${TurkceMetin.saatte(t)} söndü."
            else -> s.sec("Işıklar ${TurkceMetin.anda(t)} söndü.", "Telefonu en son ${TurkceMetin.anda(t)} bıraktın.")
        }
    }

    /** Gün bittiyse o gecenin uyku tahmini (akşam başlayan; düşük güvenli tahmin söylenmez). */
    private fun uyku(b: Bilgi): String? {
        if (!b.tamam) return null
        val ogle = b.an(LocalTime.NOON)
        val u = b.h.uykular.firstOrNull { it.basMs >= ogle && !it.suruyor && it.guven != Guven.DUSUK } ?: return null
        val bas = b.saat(u.basMs)
        val bit = b.saat(u.bitMs)
        // 00:00 yazılmaz (§10.7).
        return if (bas == LocalTime.MIDNIGHT) "Uyku, tahminen gece yarısından ${TurkceMetin.saate(bit)} kadar."
        else "Uyku, tahminen ${TurkceMetin.aralik(bas, bit)}."
    }

    private fun buyuk(s: String) = TurkceMetin.buyukBasla(s)
}
