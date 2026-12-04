package dev.eren.ajanda.ezber.plan

import java.time.LocalTime

/**
 * Bildirilen olayın olağan saati (EZBER.md §4.3 "bildirim", kullanıcı kararı 2026-12-04). Parçasız yazılan saat
 * ("9da", "3'te") sabah da akşam da olabilir; birebirde bildirilen olay kendiliğinden eklenecekse iki okumadan biri
 * olayın kendisiyle açıkça olağan olmalı: işe 9'da gidilir, 21'de değil. Olağanlık bir başlangıç saati aralığıyla
 * söylenir; okuma ancak iki okumadan ([saat] ve 12 saat sonrası) **yalnız biri** aralığa düşerse vardır. Hiçbiri ya da
 * ikisi düşerse ya da olayın aralığı yoksa okuma yoktur: plan fiş olur ("9da görüşme var" iki seçenekli fiş).
 *
 * Aralıklar dar ve kapalıdır; kuşkuda fiş (yanlış eklenen plan güveni bozar). Gerekçeleri:
 * - iş, mesai 07-16: mesai sabah başlar; 17-18 ("5te iş", "6da iş") sabah vardiyası da olabilir, dışarıda.
 * - sınav 08-17: sınav gündüzdür; 7 ve 6 kuşkulu.
 * - ders, doktor, dişçi, randevu 09-17: 8 ve 7 akşam dersi ya da akşam randevusu da olabilir, dışarıda.
 * - toplantı, görüşme, sunum, prova, kurs, antrenman, etüt 13-17: yalnız öğleden sonra okuması (1-5) olağan; sabah
 *   9-11 ile akşam 21-23 ikisi de olur (çevrimiçi toplantı, akşam etüdü, akşam kursu), 6 da kuşkulu.
 * - vardiya, nöbet: aralık yok; gece vardiyası ve gece nöbeti olağan, her parçasız saat fiştir.
 * Gün parçası ("sabah 9", "akşam 7"), 24 saat yazımı ("09:00", "15:00") ve 12-23 saatleri zaten tektir; bu tabloya
 * bakılmaz.
 */
internal object OlaganSaat {
    private val ARALIKLAR: Map<Etkinlik, IntRange> = buildMap {
        for (e in listOf(Etkinlik.IS, Etkinlik.MESAI)) put(e, 7..16)
        put(Etkinlik.SINAV, 8..17)
        for (e in listOf(Etkinlik.DERS, Etkinlik.DOKTOR, Etkinlik.DISCI, Etkinlik.RANDEVU)) put(e, 9..17)
        for (e in listOf(Etkinlik.TOPLANTI, Etkinlik.GORUSME, Etkinlik.SUNUM, Etkinlik.PROVA, Etkinlik.KURS,
            Etkinlik.ANTRENMAN, Etkinlik.ETUT)) put(e, 13..17)
    }

    /** Olayın olağan başlangıç saatleri; yoksa `null` (her parçasız saat fiş). */
    fun aralik(olay: Etkinlik): IntRange? = ARALIKLAR[olay]

    /**
     * Parçasız saatin ([yalin], saat 1-11) [olay] için olağan okuması: [yalin] ya da 12 saat sonrası; ikisinden yalnız
     * biri olayın aralığındaysa o, değilse `null`. Aralık başlangıç saatleridir ve dakikayla birlikte kapalıdır: 07-16
     * 07:00 ile 16:00 arasıdır; 16:30 dışarıdadır (kuşkuda fiş).
     */
    fun oku(olay: Etkinlik, yalin: LocalTime): LocalTime? {
        if (yalin.hour !in 1..11) return null
        val a = aralik(olay) ?: return null
        val ilk = LocalTime.of(a.first, 0)
        val son = LocalTime.of(a.last, 0)
        val okumalar = listOf(yalin, yalin.plusHours(12)).filter { !it.isBefore(ilk) && !it.isAfter(son) }
        return okumalar.singleOrNull()
    }
}
