package dev.eren.ajanda.ezber.plan

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Tek iletinin çözümü: bulunan zaman seçenekleri, işaretler ve tek ileti kararı. Metni taşımaz;
 * [ifade] yalnız iletideki zaman ifadesidir (en çok 40 karakter).
 */
class IletiCozumu internal constructor(
    /** Referanstan sonra ve ufuk içinde kalan gün x saat seçenekleri, sıralı. */
    val secenekler: List<LocalDateTime>,
    /** Saat söylenmediyse ufuk içindeki gün(ler). */
    val gunler: List<LocalDate>,
    /** İletide söylenen saat(ler) (gün parçası uygulanmış). */
    val saatler: List<LocalTime>,
    val gunBolumu: GunBolumu?,
    /** Bir gün ifadesi (göreli, hafta günü ya da tarih) bulundu. */
    val gunSoylendi: Boolean,
    /** Bir saat ifadesi bulundu (geçersiz ya da geçmiş olsa bile). */
    val saatSoylendi: Boolean,
    /** Kesinliği engelleyen zaman belirsizlikleri. */
    val zamanEngelleri: Set<Gerekce>,
    internal val bayraklar: Set<ZamanBayragi>,
    internal val isaretler: Set<Isaret>,
    val etkinlik: Etkinlik?,
    val yerTuru: YerTuru?,
    val ifade: String,
    /** Cümle biçimi bir olay bildirimi ("yarın 9da iş var"): olay; değilse `null` ([BaglilikOkuyucu.bildirilen]). */
    val bildirilen: Etkinlik? = null,
    /** Zaman ifadeleri dışındaki her sözcük grup bildiriminin kapalı listesinde ([BaglilikOkuyucu.grupSade]). */
    internal val grupSade: Boolean = false,
    /**
     * Söylenen saat parçasız yazıldıysa ("9da", "3'te": gün parçası yok, 24 saat yazımı değil, saat 1-11) o saat ham
     * hâliyle; başka biçimde ya da birden çok saat varsa `null`. Bildirilen olayın olağan okuması buna bakar ([OlaganSaat]).
     */
    internal val yalinSaat: LocalTime? = null,
) {
    internal val onay get() = Isaret.ONAY_GUCLU in isaretler || Isaret.ONAY_ZAYIF in isaretler
    internal val ret get() = Isaret.RET in isaretler

    /** İletinin konusu plan olamaz: gizli içerik, şaka, aktarma, geçmiş, çelişkili zaman. */
    internal val engelli
        get() = Isaret.GIZLI in isaretler || Isaret.SAKA in isaretler || Isaret.AKTARMA in isaretler ||
            Isaret.GECMIS in isaretler || ZamanBayragi.GECMIS in bayraklar || ZamanBayragi.CELISKI in bayraklar

    /** Ortak bir eyleme işaret: öneri, davet, zaman sorusu, buluşma fiili, etkinlik ya da buluşma onayı. */
    internal val ortak
        get() = Isaret.ONERI in isaretler || Isaret.DAVET_SORUSU in isaretler || Isaret.ZAMAN_SORUSU in isaretler ||
            Isaret.BULUSMA in isaretler || Isaret.ONAY_GUCLU in isaretler || etkinlik != null

    /** Teklif: soru ya da öneri; ya da fiilsiz etkinlik ("yarın 3te kahve"). */
    internal val teklif
        get() = Isaret.SORU in isaretler || Isaret.ONERI in isaretler ||
            (etkinlik != null && !onay && Isaret.BASKA_EYLEM !in isaretler)

    /** Teklif yalnız müsaitlik soruyor; etkinlik ya da öneri yok. */
    internal val yalnizMusaitlik
        get() = Isaret.MUSAITLIK in isaretler && etkinlik == null && Isaret.ONERI !in isaretler

    val tekSecenek: LocalDateTime? get() = if (zamanEngelleri.isEmpty()) secenekler.singleOrNull() else null
}

/** Tek ileti kararı (bağlamsız). */
internal class TekKarar(
    val sinif: PlanSinifi?,
    val gerekceler: Set<Gerekce>,
    val teklifMi: Boolean,
    /** Kararın seçtiği tek an (bildirilen olayın olağan okuması); `null`: iletinin seçenekleri olduğu gibi. */
    val an: LocalDateTime? = null,
)

/**
 * Modelsiz Türkçe plan tanıyıcı (§4.2). Saf ve durumsuz; konuşma bağlamı [PlanTakipcisi]'ndedir.
 * Referans an her zaman iletinin kendi anıdır; [saatDilimi] Türkiye için Europe/Istanbul (yaz saati yok).
 */
class PlanTaniyici(
    val saatDilimi: ZoneId = ZoneId.of("Europe/Istanbul"),
    /** Çözülen an referanstan en çok bu kadar gün ileride olabilir (§4.2 adım 3). */
    val ufukGun: Long = 60,
) {
    fun coz(metin: String, an: Instant): IletiCozumu {
        val m = Hazirlik.hazirla(metin)
        val ref = an.atZone(saatDilimi)
        val okuma = ZamanOkuyucu.oku(m, ref)
        val isaretler = BaglilikOkuyucu.oku(m)
        val bayrak = okuma.bayraklar.toMutableSet()
        val engel = mutableSetOf<Gerekce>()

        val saatKumeleri = okuma.saatler.mapNotNull { s ->
            val sec = ZamanOkuyucu.saatSecenekleri(s.saat, s.dakika, ZamanOkuyucu.bolumBul(s, okuma.bolumler), s.yirmiDort)
            if (sec == null) bayrak += ZamanBayragi.CELISKI
            sec
        }
        if (saatKumeleri.any { it.size > 1 }) engel += Gerekce.BELIRSIZ_SAAT
        if (saatKumeleri.map { it.toSet() }.distinct().size > 1) engel += Gerekce.COKLU_ZAMAN
        val saatler = saatKumeleri.flatten().distinct()

        val gunKumeleri = okuma.gunler.map { it.tarihler }
        if (okuma.gunler.any { it.belirsiz }) engel += Gerekce.BELIRSIZ_GUN
        if (gunKumeleri.map { it.toSet() }.distinct().size > 1) engel += Gerekce.COKLU_ZAMAN
        if (ZamanBayragi.GECE_YARISI in bayrak) engel += Gerekce.GECE_YARISI
        if (ZamanBayragi.ARALIK in bayrak) engel += Gerekce.ARALIK
        if (ZamanBayragi.NOKTA_BELIRSIZ in bayrak) engel += Gerekce.BELIRSIZ_SAAT
        if (ZamanBayragi.BELIRSIZ_GUN in bayrak) engel += Gerekce.BELIRSIZ_GUN
        if (ZamanBayragi.BULANIK_GUN in bayrak && okuma.gunler.isNotEmpty()) engel += Gerekce.BELIRSIZ_GUN

        val gunIfadesi = okuma.gunler.isNotEmpty() || bayrak.any {
            it == ZamanBayragi.BULANIK_GUN || it == ZamanBayragi.BELIRSIZ_GUN || it == ZamanBayragi.GECMIS ||
                it == ZamanBayragi.CELISKI
        }
        var gunler = gunKumeleri.flatten().distinct()
        if (!gunIfadesi && saatler.isNotEmpty()) {
            // Gün söylenmedi: bugün sayılır ama asla kesin olmaz.
            gunler = listOf(ref.toLocalDate())
            engel += Gerekce.GUN_SOYLENMEDI
        }

        val sinir = ref.plusDays(ufukGun)
        val secenekler = gunler.flatMap { g -> saatler.map { LocalDateTime.of(g, it) } }
            .filter { val z = it.atZone(saatDilimi); z.isAfter(ref) && !z.isAfter(sinir) }
            .distinct().sorted()
        val gecerliGunler = gunler
            .filter { !it.isBefore(ref.toLocalDate()) && !it.isAfter(sinir.toLocalDate()) }
            .distinct().sorted()

        val araliklar = okuma.gunler.map { it.aralik } + okuma.saatler.map { it.aralik }
        return IletiCozumu(
            secenekler = secenekler,
            gunler = gecerliGunler,
            saatler = saatler,
            gunBolumu = okuma.bolumler.map { it.bolum }.distinct().singleOrNull(),
            gunSoylendi = okuma.gunler.isNotEmpty(),
            saatSoylendi = okuma.saatler.isNotEmpty() || ZamanBayragi.CELISKI in bayrak,
            zamanEngelleri = engel,
            bayraklar = bayrak,
            isaretler = isaretler,
            etkinlik = Sozluk.etkinlik(m.duz),
            yerTuru = Sozluk.yerTuru(m.duz),
            ifade = ifadeKes(m.ham, araliklar),
            bildirilen = BaglilikOkuyucu.bildirilen(m),
            grupSade = BaglilikOkuyucu.grupSade(m, araliklar + okuma.bolumler.map { it.aralik }),
            yalinSaat = okuma.saatler.map { s ->
                val yalin = !s.yirmiDort && s.saat in 1..11 && ZamanOkuyucu.bolumBul(s, okuma.bolumler) == null
                if (yalin) LocalTime.of(s.saat, s.dakika) else null
            }.distinct().singleOrNull(),
        )
    }

    /**
     * Bildirilen olay (§4.2 "bildirim"): [karar] hiçbir şey bulmadığında bakılır. Karşı taraf kullanıcıya gün ve
     * saatli bir olay bildiriyor ("yarın 9da iş var", "salı 3'te doktor randevun var"). Teklif değildir: sonraki
     * "tamam" bir şey değiştirmez, bekleyen teklif doğmaz.
     *
     * Birebirde (kullanıcı kararı 2026-12-04) an tek ve açıksa sonuç [PlanSinifi.KESIN]'dir (onay yolu yok, gerekçe
     * yalnız [Gerekce.BILDIRIM]): kendiliğinden eklenir. Açık an: gün parçası, 24 saat yazımı ya da 12-23 saati; ya da
     * parçasız saatin ([IletiCozumu.yalinSaat]) olaya göre tek olağan okuması ([OlaganSaat]: "9da iş" 09:00). Okuma
     * yoksa ("9da görüşme", "6da vardiya") fiş kalır ([Gerekce.BELIRSIZ_SAAT]; 7-11'de iki seçenek). Olağan okuma
     * geçmişte kaldıysa ("bugün 9da iş var", öğleden sonra) hiçbir şey: olay geçti. Gece yarısı kuşkusu fiştir.
     *
     * Grupta ("yarın 10'da toplantı var") en çok fiştir, ayrıca [Gerekce.GRUP] taşır ve ileti sade olmalıdır
     * ([BaglilikOkuyucu.grupSade]): bir üyeye adıyla ya da tekil "sen"le söylenen, bir alt topluluğa ya da başkasına
     * ait olay fiş olmaz. Saat belirsizse (parçasız 7-11) iki seçenek kalır.
     *
     * Fiş yok: kullanıcının kendi iletisi ya da gönderen bilinmiyor; soru, ret, koşul, şaka, aktarma, geçmiş, gizli
     * içerik; gün ya da saat söylenmemiş; gün bulanık ("her pazartesi"), aralık ya da birden çok zaman.
     */
    internal fun bildirimKarari(c: IletiCozumu, grup: Boolean, gonderen: GonderenTuru): TekKarar? {
        val olay = c.bildirilen ?: return null
        val i = c.isaretler
        if (gonderen != GonderenTuru.KARSI) return null
        if (grup && !c.grupSade) return null
        if (c.engelli || c.ret || Isaret.SORU in i || Isaret.KOSUL in i) return null
        if (!c.gunSoylendi || !c.saatSoylendi || c.secenekler.isEmpty()) return null
        if (ZamanBayragi.BULANIK_GUN in c.bayraklar) return null
        if (c.zamanEngelleri.any { it != Gerekce.BELIRSIZ_SAAT && it != Gerekce.GECE_YARISI }) return null
        val gerekce = c.zamanEngelleri + Gerekce.BILDIRIM
        if (grup) return TekKarar(PlanSinifi.FIS, gerekce + Gerekce.GRUP, false)
        if (Gerekce.GECE_YARISI in c.zamanEngelleri || ZamanBayragi.NOKTA_BELIRSIZ in c.bayraklar) {
            return TekKarar(PlanSinifi.FIS, gerekce, false)
        }
        val yalin = c.yalinSaat
        if (yalin == null) {
            // Saat kendi başına açık (gün parçası, 24 saat yazımı, 12-23): tek seçenekse kesin.
            val tek = c.secenekler.singleOrNull()
            return if (tek != null && c.zamanEngelleri.isEmpty()) {
                TekKarar(PlanSinifi.KESIN, setOf(Gerekce.BILDIRIM), false, tek)
            } else {
                TekKarar(PlanSinifi.FIS, gerekce, false)
            }
        }
        val saat = OlaganSaat.oku(olay, yalin)
            ?: return TekKarar(PlanSinifi.FIS, gerekce + Gerekce.BELIRSIZ_SAAT, false)
        val gun = c.secenekler.firstOrNull()?.toLocalDate() ?: return null
        val okuma = LocalDateTime.of(gun, saat)
        return when {
            okuma in c.secenekler && c.secenekler.all { it.toLocalDate() == gun } ->
                TekKarar(PlanSinifi.KESIN, setOf(Gerekce.BILDIRIM), false, okuma)
            okuma < c.secenekler.min() -> null // olağan okuma geçti ("bugün 9da iş var", öğleden sonra)
            else -> TekKarar(PlanSinifi.FIS, gerekce + Gerekce.BELIRSIZ_SAAT, false)
        }
    }

    /**
     * Bağlamsız karar (§4.3 yol A ve fişler). Kesin: gün ve saat tek ve açık, buluşma onayı (ya da etkinlikli
     * kabul), teklif, ret, koşul ve başka eylem yok, grup değil.
     */
    internal fun karar(c: IletiCozumu, grup: Boolean): TekKarar {
        val i = c.isaretler
        if (c.engelli || c.ret) return TekKarar(null, emptySet(), false)
        val zamanli = c.secenekler.isNotEmpty()
        val gunlu = !c.saatSoylendi && c.gunler.isNotEmpty()
        val gerekce = c.zamanEngelleri.toMutableSet()

        if (c.teklif) {
            if (!ortakTeklif(c)) return TekKarar(null, emptySet(), false)
            gerekce += Gerekce.TEKLIF_ONAYSIZ
            if (Isaret.KOSUL in i) gerekce += Gerekce.KOSUL
            return when {
                zamanli -> TekKarar(PlanSinifi.FIS, gerekce, true)
                gunlu -> TekKarar(PlanSinifi.GUN_FISI, gerekce, true)
                else -> TekKarar(null, emptySet(), false)
            }
        }
        if (c.onay) {
            if (Isaret.BASKA_EYLEM in i) return TekKarar(null, emptySet(), false)
            val guclu = Isaret.ONAY_GUCLU in i
            if (zamanli) {
                if (Isaret.KOSUL in i) gerekce += Gerekce.KOSUL
                if (!guclu && c.etkinlik == null) gerekce += Gerekce.ZAYIF_ONAY
                if (grup) gerekce += Gerekce.GRUP
                val kesin = c.tekSecenek != null && gerekce.isEmpty()
                return TekKarar(if (kesin) PlanSinifi.KESIN else PlanSinifi.FIS, gerekce, false)
            }
            if (gunlu && (guclu || c.etkinlik != null)) return TekKarar(PlanSinifi.GUN_FISI, gerekce, false)
            return TekKarar(null, emptySet(), false)
        }
        if (Isaret.KOSUL in i && c.ortak && Isaret.BASKA_EYLEM !in i) {
            gerekce += Gerekce.KOSUL
            return when {
                zamanli -> TekKarar(PlanSinifi.FIS, gerekce, false)
                gunlu -> TekKarar(PlanSinifi.GUN_FISI, gerekce, false)
                else -> TekKarar(null, emptySet(), false)
            }
        }
        return TekKarar(null, emptySet(), false)
    }

    /**
     * İleti ortak bir buluşma öneriyor ya da soruyor mu ("yarın kahve içelim mi?"), zamanı olsun olmasın: [karar]'ın
     * teklif kolunun koşulu. "derse sen gidiyor musun" teklif değildir: karşı tarafın kendi eylemini soruyor.
     */
    internal fun ortakTeklif(c: IletiCozumu): Boolean {
        if (c.engelli || c.ret || !c.teklif || !c.ortak) return false
        val i = c.isaretler
        val davet = Isaret.ONERI in i || Isaret.DAVET_SORUSU in i || Isaret.ZAMAN_SORUSU in i
        return Isaret.BASKA_EYLEM !in i || davet
    }

    /**
     * Yalnız zaman aralıklarının kendisi, sırayla ve tek boşlukla (§4.8): aralıkların arasındaki sözcükler (yer, kişi,
     * başka söz) ifadeye girmez. Eskiden ilk ve son aralığın arası bütünüyle alınıyordu ("yarın Kızılay'da 3'te").
     */
    private fun ifadeKes(ham: String, araliklar: List<Aralik>): String {
        if (araliklar.isEmpty()) return ""
        val birlesik = ArrayList<IntArray>()
        for (a in araliklar.sortedBy { it.bas }) {
            val son = birlesik.lastOrNull()
            if (son != null && a.bas <= son[1]) son[1] = maxOf(son[1], a.son) else birlesik.add(intArrayOf(a.bas, a.son))
        }
        val ham2 = birlesik.joinToString(" ") { ham.substring(it[0], it[1]) }
        // Aralığın içinde boşluk sayılan her şey (satır ayırıcı, geniş boşluk, emoji, birleştirici) tek boşluk olur;
        // denetim ve biçim karakterleri atılır: ifade tek satır, görünür karakterlerle fişe ve kayda gider.
        val temiz = buildString(ham2.length) {
            for (c in ham2) when {
                Character.isSurrogate(c) || Character.isWhitespace(c) || Character.isSpaceChar(c) -> append(' ')
                Character.getType(c).let { t -> t == Character.CONTROL.toInt() || t == Character.FORMAT.toInt() } -> append(' ')
                else -> append(c)
            }
        }
        return temiz.replace(Regex(" +"), " ").trim().take(IFADE_SINIRI).trim()
    }

    companion object {
        const val IFADE_SINIRI = 40
    }
}
