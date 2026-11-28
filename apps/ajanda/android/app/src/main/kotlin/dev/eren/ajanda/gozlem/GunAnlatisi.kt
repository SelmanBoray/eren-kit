package dev.eren.ajanda.gozlem

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Günün Türkçe hikâyesi (saf; cihazda, şablonla). Cümleler gün başına çeşitlenir: aynı gün hep aynı metni verir
 * (tohum tarihtir), komşu günler farklı kalıplar seçer. Bilinmeyen sayı cümleye girmez; az emin olunan tahmin
 * (düşük güvenli uyku, tahmini bitiş anı) öyle söylenir. Suçlayıcı dil yok: kalan iş "kaldı", "bekliyor" diye anılır.
 */
object GunAnlatisi {

    fun kur(o: GunOzeti, plan: PlanGercek?, halka: GunHalkasi): Anlati {
        val s = Secici(o.tarih.toEpochDay())
        if (o.bos) {
            return Anlati(
                s.sec("Bu gün için elimde veri yok.", "Bu günü göremedim."),
                listOf(
                    if (o.tamamlandi) "Gözlem kaynakları bu gün kapalıydı ya da henüz başlamamıştı; anlatacak bir şey bulamadım."
                    else "Gün ilerledikçe ve kaynaklar veri topladıkça olanları burada anlatacağım.",
                ),
            )
        }
        val paragraflar = listOfNotNull(sabah(o, halka, s), isler(o, plan, halka, s), telefon(o, halka, s), aksam(o, halka, s))
        return Anlati(baslik(o, plan, s), paragraflar.ifEmpty { listOf("Bu gün için anlatacak kadar veri birikmedi.") })
    }

    /** Gün başına sabit, cümle başına değişen seçim. */
    private class Secici(private val tohum: Long) {
        private var sira = 0
        fun sec(vararg secenekler: String): String {
            val i = Math.floorMod(tohum * 7919 + (sira++) * 104_729L, secenekler.size.toLong()).toInt()
            return secenekler[i]
        }
    }

    private fun yerel(ms: Long, dilim: ZoneId): ZonedDateTime = Instant.ofEpochMilli(ms).atZone(dilim)
    private fun saatte(z: ZonedDateTime) = TurkceMetin.saatte(z.toLocalTime())
    private fun saatten(z: ZonedDateTime) = TurkceMetin.saatten(z.toLocalTime())

    private fun baslik(o: GunOzeti, plan: PlanGercek?, s: Secici): String {
        val biten = o.bitenIs ?: 0
        return when {
            plan != null && plan.planli > 0 && plan.kalan == 0 && o.tamamlandi -> s.sec("Planın tamamı bitti.", "Plan eksiksiz kapandı.", "Söz verilen her şey yapıldı.")
            biten >= 5 -> s.sec("Dolu bir gün.", "Bereketli bir gün.", "İşlerin aktığı bir gün.")
            (o.adim ?: 0) >= 12_000 -> s.sec("Ayakta geçen bir gün.", "Bol adımlı bir gün.")
            (o.enUzunOdakDk ?: 0) >= 120 -> s.sec("Derin odaklı bir gün.", "Telefonun sustuğu bir gün.")
            (o.ekranDk ?: 0) >= 360 -> s.sec("Ekranla geçen bir gün.", "Telefonun başrolde olduğu bir gün.")
            !o.tamamlandi -> s.sec("Gün sürüyor.", "Gün henüz bitmedi.", "Günün ortasındayız.")
            else -> s.sec("Sakin bir gün.", "Olağan bir gün.", "Yavaş akan bir gün.")
        }
    }

    private fun sabah(o: GunOzeti, h: GunHalkasi, s: Secici): String? {
        val u = o.uyku
        val ilk = o.ilkElAlma
        val cumleler = ArrayList<String>()
        if (u != null && !u.suruyor) {
            val bas = yerel(u.basMs, h.dilim)
            val bit = yerel(u.bitMs, h.dilim)
            val sure = TurkceMetin.sure(u.sureDk)
            cumleler.add(
                s.sec(
                    "${if (bas.hour in 17..20) "Akşam" else "Gece"} ${saatte(bas)} telefonu bıraktın, sabah ${saatte(bit)} yeniden eline aldın; yaklaşık $sure uyku.",
                    "Tahminime göre $sure uyudun: ${TurkceMetin.aralik(bas.toLocalTime(), bit.toLocalTime())}.",
                    "${TurkceMetin.buyukBasla(saatten(bas))} ${TurkceMetin.saate(bit.toLocalTime())} kadar telefona dokunmadın; bu yaklaşık $sure uyku demek.",
                ),
            )
            if (u.guven == Guven.DUSUK) cumleler.add("Bu uyku tahmininden pek emin değilim.")
            else if (u.kesintiSayisi >= 2) cumleler.add("Gece ${u.kesintiSayisi} kez kısa süre telefona baktın.")
        } else if (u != null) {
            cumleler.add("Telefon ${saatten(yerel(u.basMs, h.dilim))} beri kenarda; belki hâlâ uyuyorsun.")
        } else if (ilk != null) {
            cumleler.add(s.sec("Telefonu sabah ilk kez ${saatte(ilk)} eline aldın.", "Günün ilk dokunuşu ${saatte(ilk)} geldi."))
        }
        return cumleler.takeIf { it.isNotEmpty() }?.joinToString(" ")
    }

    private fun isler(o: GunOzeti, plan: PlanGercek?, h: GunHalkasi, s: Secici): String? {
        plan ?: return null
        val c = ArrayList<String>()
        val planIdleri = plan.satirlar.map { it.kimlik }.toSet()
        val disaridan = h.bitenIsler.count { it.kimlik !in planIdleri }
        when {
            plan.planli == 0 && disaridan == 0 ->
                c.add(s.sec("Ajandada bu güne planlanmış iş yoktu.", "Bu gün için plan yoktu; serbest bir gün."))
            plan.planli == 0 -> {}
            plan.biten == plan.planli ->
                c.add(s.sec("Planlanan ${plan.planli} işin hepsi bitti.", "Planındaki ${plan.planli} işin tamamını bitirdin."))
            plan.biten > 0 ->
                c.add(s.sec("Planlanan ${plan.planli} işten ${plan.biten} tanesi bitti.", "${plan.planli} planlı işin ${plan.biten} tanesini bitirdin."))
            else ->
                c.add(if (o.tamamlandi) "Planlanan ${plan.planli} iş bu gün bitmedi." else "Planlanan ${plan.planli} iş seni bekliyor.")
        }
        val ilkBiten = h.bitenIsler.firstOrNull { it.anMs != null }
        if (ilkBiten != null && h.bitenIsler.size >= 2) {
            val z = yerel(ilkBiten.anMs!!, h.dilim)
            val yaklasik = if (ilkBiten.kesin) "" else "yaklaşık "
            c.add(s.sec("İlk biten “${ilkBiten.baslik}” oldu (${yaklasik}${TurkceMetin.saat(z.toLocalTime())}).", "Gün “${ilkBiten.baslik}” ile açıldı."))
        }
        if (disaridan > 0 && plan.planli > 0) c.add("Bunların dışında $disaridan iş daha bitti.")
        else if (disaridan > 0) c.add(if (disaridan == 1) "Yine de bir iş bitti: “${h.bitenIsler.first { it.kimlik !in planIdleri }.baslik}”." else "Yine de $disaridan iş bitti.")
        plan.ortalamaFarkDk?.let { f ->
            when {
                f > GunHesabi.ZAMANINDA_PAYI_DK -> c.add("Saatli işler plandan ortalama ${TurkceMetin.sure(f)} sonra bitti.")
                f < -5 -> c.add("Saatli işleri plandan ortalama ${TurkceMetin.sure(-f)} önce bitirdin.")
                else -> c.add(s.sec("Saatli işler vaktinde bitti.", "Saatli işlerde saat şaşmadı."))
            }
        }
        if (plan.kalan > 0 && plan.biten > 0) c.add(if (o.tamamlandi) "${plan.kalan} iş başka güne kaldı." else "${plan.kalan} iş daha bekliyor.")
        if (plan.ertelemeSayisi > 0) c.add(s.sec("${plan.ertelemeSayisi} kez bir iş ileri kaydırıldı.", "Gün içinde ${plan.ertelemeSayisi} erteleme oldu."))
        return c.takeIf { it.isNotEmpty() }?.joinToString(" ")
    }

    private fun telefon(o: GunOzeti, h: GunHalkasi, s: Secici): String? {
        val c = ArrayList<String>()
        val ekran = o.ekranDk
        val el = o.elAlma
        if (ekran != null && el != null) {
            if (el == 0) c.add("Telefonu hiç eline almadın.")
            else c.add(
                s.sec(
                    "Ekranda toplam ${TurkceMetin.sure(ekran)} geçirdin; telefonu $el kez eline aldın.",
                    "Telefonu $el kez eline aldın, toplam ${TurkceMetin.sure(ekran)} ekran.",
                    "${TurkceMetin.sure(ekran)} ekran, $el kez el alma.",
                ),
            )
            o.turSureleri.firstOrNull { it.tur.sayilir }?.takeIf { ekran > 0 && it.dakika * 3 >= ekran }?.let {
                c.add("En çok vakit alan: ${it.tur.ad.lowercase(java.util.Locale.forLanguageTag("tr"))} (${TurkceMetin.sure(it.dakika)}).")
            }
        }
        val enUzun = h.odakBloklari.maxByOrNull { it.sureDk }
        if (enUzun != null && enUzun.sureDk >= GunHesabi.ODAK_ESIGI_DK) {
            val ar = TurkceMetin.aralik(yerel(enUzun.basMs, h.dilim).toLocalTime(), yerel(enUzun.bitMs, h.dilim).toLocalTime())
            c.add(
                if (enUzun.tur == OdakTuru.HAREKETLI) "En uzun telefonsuz aranda hareketteydin: ${TurkceMetin.sure(enUzun.sureDk)} ($ar)."
                else s.sec("En uzun telefonsuz aran ${TurkceMetin.sure(enUzun.sureDk)} sürdü ($ar).", "$ar arası telefona hiç dokunmadın."),
            )
        }
        o.adim?.let { a ->
            if (a > 0 && (o.kapsam[Kaynak.ADIM] ?: 0.0) >= 0.3) c.add(
                if (a >= 10_000) s.sec("Bol hareketli: ${TurkceMetin.sayi(a)} adım.", "${TurkceMetin.sayi(a)} adımla ayakta bir gün.")
                else s.sec("Gün boyu ${TurkceMetin.sayi(a)} adım attın.", "Adım sayacı ${TurkceMetin.sayi(a)} dedi."),
            )
        }
        return c.takeIf { it.isNotEmpty() }?.joinToString(" ")
    }

    private fun aksam(o: GunOzeti, h: GunHalkasi, s: Secici): String? {
        if (!o.tamamlandi) return null
        val son = o.sonKullanim ?: return null
        val geceYarisiGecti = son.toLocalDate().isAfter(o.tarih)
        return if (geceYarisiGecti) "Telefonu gece yarısını geçe, ${saatte(son)} bıraktın."
        else s.sec("Telefonu en son ${saatte(son)} bıraktın.", "Gün ${saatte(son)} kapandı.")
    }
}
