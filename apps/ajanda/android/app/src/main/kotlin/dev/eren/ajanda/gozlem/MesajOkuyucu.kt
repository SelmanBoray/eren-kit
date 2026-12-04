package dev.eren.ajanda.gozlem

import android.app.Notification
import android.app.Person
import android.os.Bundle
import dev.eren.ajanda.ezber.plan.GonderenTuru
import dev.eren.ajanda.ezber.plan.Ileti
import dev.eren.ajanda.ezber.plan.IletiParmakIzi
import dev.eren.ajanda.ezber.plan.Konusma
import java.time.Instant
import java.util.Locale

/*
 * "Mesajlardaki planlar" (EZBER.md §3.3, §4.1, §4.8): bildirim metnine erişen tek sınıf [MesajOkuyucu]'dur.
 *
 * Yapı ile güvence (`MesajOkuyucuTest`, `BildirimDinleyiciTest`):
 * - Metin taşıyan ad ve tiplerin (ek alanlar, `MessagingStyle` iletileri, `Person`, `android.text` gibi anahtarlar)
 *   geçtiği tek sınıf dosyası `MesajOkuyucu.class`'tır.
 * - [MesajOkuyucu.oku] sınıfın private olmayan tek yöntemidir ve bayt kodu parametre denetimlerinden sonra [MesajKapisi]
 *   ile başlar: kapı kapalıyken tek başka komut çalışmadan `null` döner. Kapının tek yazanı [MesajPlanDefteri]'dir
 *   (kalıcı anahtarı okuyup yazdıktan sonra); süreç açılırken kapı kapalıdır.
 * - Yöntemin her üye başvurusu izin listesindedir: metin yalnız tanıyıcıya ([dev.eren.ajanda.ezber.plan.PlanTakipcisi])
 *   ve parmak izine ([IletiParmakIzi]) gider; günlüğe, dosyaya, ağa giden bir yol yoktur.
 * - Çıktı ([PlanOkumasi], [PlanAdayi]) metin alanı taşımaz; yalnız tanıyıcının en çok 40 karakterlik zaman ifadesi,
 *   şablon başlık ve konuşmanın görünen adı.
 */

/**
 * "Mesajlardaki planlar" anahtarının süreç içindeki kopyası: [MesajOkuyucu]'nun kapısı. Süreç açılırken kapalıdır;
 * yalnız [MesajPlanDefteri] kalıcı anahtarı okuyunca ya da yazınca değişir.
 */
object MesajKapisi {
    @Volatile
    private var acik = false

    @JvmStatic
    fun acikMi(): Boolean = acik

    /** Yalnız [MesajPlanDefteri] çağırır (`MesajOkuyucuTest` sabitler). */
    @JvmStatic
    fun ayarla(a: Boolean) {
        acik = a
    }
}

/**
 * Mesajlaşma bildiriminden plan adayı çıkarır (EZBER.md §3.3). Metin yalnız bu yöntemin içinde, bellekte durur:
 * tanıyıcıdan ve parmak izinden sonra atılır. Kapı ([MesajKapisi]) kapalıysa hiçbir şey okunmaz.
 *
 * Mesajlaşma bildirimi (§4.1): `MessagingStyle` taşıyan, kategorisi `msg` olan ya da paketi mesajlaşma türünde olan
 * bildirim. Ötekilerin ek alanlarından yalnız şablon adı okunur, metin okunmaz. Dışlanan uygulamalar okunmaz.
 *
 * Konuşma: sistemin konuşma kısayolunun adı; yoksa birebirde bildirimin başlığı (karşıdakinin görünen adı), grupta
 * konuşmanın başlığı. Grubun adı bilinmiyorsa bildirim atlanır (başlıkta gönderenin adı olabilir). Telefon numarasına
 * benzeyen ad saklanmaz: bildirim atlanır. Grup olup olmadığı bilinmiyorsa grup sayılır (kesin plan çıkmaz).
 *
 * İleti: gönderen yoksa kullanıcının kendisidir; gönderenin anahtarı kullanıcınınkiyle aynıysa yine; öteki her
 * gönderen "karşı taraf"tır (adı okunmaz). `MessagingStyle` yoksa tek ileti, gönderen bilinmiyor. Kod, şifre, OTP
 * sözcüğü geçen ileti tanıyıcıya hiç verilmez. Daha önce görülen ileti (parmak izi) yeniden işlenmez.
 */
object MesajOkuyucu {
    private const val SABLON = "android.template"
    private const val MESAJ_STILI = "android.app.Notification\$MessagingStyle"
    private const val ILETILER = "android.messages"
    private const val GRUP = "android.isGroupConversation"
    private const val KONUSMA_BASLIGI = "android.conversationTitle"
    private const val KULLANICI = "android.messagingUser"
    private const val BASLIK = "android.title"
    private const val METIN = "android.text"
    private const val BUYUK_METIN = "android.bigText"
    private const val KATEGORI_MESAJ = "msg"

    // Locale.ROOT ile küçültülür: "İ" -> "i" + U+0307 (birleşik nokta), "I" -> "i"; ikisi de burada karşılanır.
    private val KOD = Regex("(^|[^\\p{L}])(kod|[şs][iı]̇?fre|parola|otp|do[ğg]rulama)")
    private val NUMARA = Regex("^[+0-9()\\-. ]{5,}$")

    @JvmStatic
    fun oku(n: Notification, paket: String, gonderimMs: Long, kisayol: String?, kisayolAdi: String?, baglam: PlanBaglami): PlanOkumasi? {
        if (!MesajKapisi.acikMi()) return null
        if (paket in baglam.dislanan) return null
        val e: Bundle = n.extras ?: return null
        val stil = MESAJ_STILI == e.getString(SABLON)
        if (!stil && KATEGORI_MESAJ != n.category && UygulamaTurleri.tur(paket, null) != UygulamaTuru.MESAJ) return null

        val grup = if (e.containsKey(GRUP)) e.getBoolean(GRUP) else true
        val ad = KonusmaKimligi.ad(kisayolAdi)
            ?: KonusmaKimligi.ad(if (grup) dize(e.getCharSequence(KONUSMA_BASLIGI)) else dize(e.getCharSequence(BASLIK)))
            ?: return null
        if (NUMARA.matches(ad)) return null
        val kimlik = KonusmaKimligi.kimlik(baglam.tuz, paket, kisayol ?: ("ad:" + ad))
        val konusma = Konusma(kimlik, ad, grup)

        val iletiler = ArrayList<Ileti>()
        val dizi = if (stil) e.getParcelableArray(ILETILER) else null
        if (dizi != null) {
            val ben = e.getParcelable<Person>(KULLANICI)?.key
            for (p in dizi) {
                val b = p as? Bundle ?: continue
                val metin = dize(b.getCharSequence("text")) ?: continue
                val an = b.getLong("time")
                val kisi = b.getParcelable<Person>("sender_person")
                val gonderen = when {
                    kisi == null && !b.containsKey("sender") -> GonderenTuru.BEN
                    ben != null && kisi != null && ben == kisi.key -> GonderenTuru.BEN
                    else -> GonderenTuru.KARSI
                }
                sirala(iletiler, Ileti(metin, Instant.ofEpochMilli(if (an > 0L) an else gonderimMs), gonderen))
            }
        } else {
            val metin = dize(e.getCharSequence(BUYUK_METIN)) ?: dize(e.getCharSequence(METIN)) ?: return null
            iletiler.add(Ileti(metin, Instant.ofEpochMilli(gonderimMs), GonderenTuru.BILINMIYOR))
        }

        val adaylar = ArrayList<PlanAdayi>()
        for (i in iletiler) {
            if (KOD.containsMatchIn(i.metin.lowercase(Locale.ROOT))) continue
            val iz = IletiParmakIzi.hesapla(baglam.tuz, kimlik, i.gonderen, i.an, i.metin)
            if (baglam.gorulen.containsKey(iz)) continue
            baglam.gorulen[iz] = gonderimMs
            for (b in baglam.takipci.isle(konusma, i)) adaylar.add(PlanAdayi(paket, b))
        }
        return PlanOkumasi(adaylar)
    }

    /** Zaman sırasına ekler (sıralama yardımcısı iç sınıf doğurmasın: okuyucunun tek sınıf dosyası kalsın). */
    private fun sirala(l: ArrayList<Ileti>, i: Ileti) {
        var j = l.size
        while (j > 0 && l[j - 1].an.isAfter(i.an)) j--
        l.add(j, i)
    }

    private fun dize(c: CharSequence?): String? = if (c == null) null else StringBuilder(c).toString()
}
