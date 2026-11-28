package dev.eren.ajanda.ekran.sahne.gezinme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable

/**
 * Sahne'nin hedefleri. Üç sekme kökü ve üstlerine açılan üç katman.
 * Hedef kendini tek satırlık bir anahtara yazar ([anahtar]); geri yığını bu anahtarlarla saklanır
 * (döndürme, tema değişimi ve süreç ölümünden sonra aynı yere dönülür).
 */
sealed interface Hedef {
    val anahtar: String

    /** Alt çubuktaki sekmeler; sıraları çubuktaki sıradır. */
    enum class Sekme(override val anahtar: String, val ad: String) : Hedef {
        BUGUN("bugun", "Bugün"),
        TAKVIM("takvim", "Takvim"),
        TARIHSIZ("tarihsiz", "Tarihsizler"),
    }

    /**
     * Kayıt ayrıntısı. Levhadan büyüyerek açılır (paylaşılan öğe anahtarı: [levhaAnahtari]).
     *
     * [ornek]: dokunulan satırın örnek günü (tekrarlı ya da gece yarısını aşan işte aynı kimlik aynı gün iki örnek verebilir;
     * ayrıntı ve eylemleri o örneği hedefler). Anahtar: örneksiz eski biçim (`ayrinti:<id>`), örnekli `ayrinti@2026-03-12:<id>`.
     */
    data class Ayrinti(val kayitId: String, val ornek: java.time.LocalDate? = null) : Hedef {
        override val anahtar get() = if (ornek == null) "ayrinti:$kayitId" else "ayrinti@$ornek:$kayitId"
    }

    /**
     * Yeni kayıt ([kayitId] `null`) ya da düzenleme.
     *
     * - [tarih]: yeni kayıt o güne açılır (Takvim'de seçili gün, güne uzun basma); `null` ise bugün. Düzenlemede
     *   yok sayılır (kaydın kendi zamanı geçer).
     * - [retIslemId]: PC'nin reddettiği değişikliği "düzelt ve yeniden ekle" (eski `KayitEkrani.retDuzelt`).
     * - [acilis]: yeni kayıt formunun açılış numarası ([yeniAcilis]). Her yeni form ayrı bir katmandır: kapanış hareketi
     *   sürerken (yaklaşık 400 ms) artıya yeniden basılınca aynı anahtarlı, çıkmakta olan form (eski içeriğiyle)
     *   geri gelmesin, ikinci bir kayıt doğmasın. Düzenleme ve ret düzeltmede yok.
     *
     * Anahtar: ek bilgi yoksa eski biçim (`duzenle:<id>`), varsa tür kısmına eklenir (`duzenle@2026-03-12:`,
     * `duzenle#<no>:`, `duzenle#<no>@2026-03-12:`, `duzenle!ret:<islemId>`). Kimlik değer kısmında kalır: içinde `:`
     * ya da `@` olabilir.
     */
    data class Duzenle(
        val kayitId: String?,
        val tarih: java.time.LocalDate? = null,
        val retIslemId: String? = null,
        val acilis: String? = null,
    ) : Hedef {
        override val anahtar: String
            get() {
                val no = acilis?.takeIf { kayitId == null && retIslemId == null }?.let { "#$it" }.orEmpty()
                return when {
                    retIslemId != null -> "duzenle!ret:$retIslemId"
                    tarih != null && kayitId == null -> "duzenle$no@$tarih:"
                    kayitId == null && no.isNotEmpty() -> "duzenle$no:"
                    else -> "duzenle:${kayitId.orEmpty()}"
                }
            }

        /** Açılış numarası olmadan aynı hedef (testler ve karşılaştırma: "hangi tür form"). */
        val numarasiz: Duzenle get() = if (acilis == null) this else copy(acilis = null)

        companion object {
            /** Takvim'deki artı ve güne uzun basma: o güne yeni kayıt (numarasız; açarken [yeniAcilis]). */
            fun yeni(tarih: java.time.LocalDate? = null) = Duzenle(null, tarih)

            /** Artının ve güne uzun basmanın açtığı yeni kayıt: her çağrıda yeni bir açılış numarasıyla ([acilis]). */
            fun yeniAcilis(tarih: java.time.LocalDate? = null) =
                Duzenle(null, tarih, acilis = java.util.UUID.randomUUID().toString().replace("-", "").take(12))

            /** Gönderilemeyen değişikliği düzeltme. */
            fun retDuzelt(islemId: String) = Duzenle(null, retIslemId = islemId)
        }
    }

    data object Ayarlar : Hedef {
        override val anahtar = "ayarlar"
    }

    /**
     * Kulis (KULIS.md §4): günün gerçeği; sekme değil katman. [gun] `null`: bugün. Anahtar `kulis` / `kulis@2026-11-24`.
     */
    data class Kulis(val gun: java.time.LocalDate? = null) : Hedef {
        override val anahtar get() = if (gun == null) "kulis" else "kulis@$gun"
    }

    companion object {
        fun coz(a: String): Hedef? {
            Sekme.entries.firstOrNull { it.anahtar == a }?.let { return it }
            if (a == Ayarlar.anahtar) return Ayarlar
            if (a == "kulis") return Kulis()
            if (a.startsWith("kulis@")) return runCatching { java.time.LocalDate.parse(a.removePrefix("kulis@")) }.getOrNull()?.let { Kulis(it) }
            val (tur, deger) = a.split(':', limit = 2).let { if (it.size == 2) it[0] to it[1] else return null }
            return when (tur) {
                "ayrinti" -> if (deger.isEmpty()) null else Ayrinti(deger)
                "duzenle" -> Duzenle(deger.ifEmpty { null })
                "duzenle!ret" -> if (deger.isEmpty()) null else Duzenle(null, retIslemId = deger)
                else -> if (tur.startsWith("ayrinti@") && deger.isNotEmpty()) {
                    runCatching { java.time.LocalDate.parse(tur.removePrefix("ayrinti@")) }.getOrNull()?.let { Ayrinti(deger, it) }
                } else if (tur.startsWith("duzenle@") && deger.isEmpty()) {
                    runCatching { java.time.LocalDate.parse(tur.removePrefix("duzenle@")) }.getOrNull()?.let { Duzenle(null, it) }
                } else if (tur.startsWith("duzenle#") && deger.isEmpty()) {
                    // Yeni kayıt formu, açılış numarasıyla (ve varsa günüyle): `duzenle#<no>:`, `duzenle#<no>@<tarih>:`.
                    val govde = tur.removePrefix("duzenle#")
                    val no = govde.substringBefore('@')
                    val gun = if ('@' in govde) runCatching { java.time.LocalDate.parse(govde.substringAfter('@')) }.getOrNull() else null
                    when {
                        no.isEmpty() || !no.all { it.isLetterOrDigit() } -> null
                        '@' in govde && gun == null -> null
                        else -> Duzenle(null, gun, acilis = no)
                    }
                } else {
                    null
                }
            }
        }
    }
}

/** Levhayı ayrıntıya bağlayan paylaşılan öğe anahtarı: levha ve ayrıntının kapağı aynı anahtarı kullanır. */
fun levhaAnahtari(kayitId: String) = "levha:$kayitId"

/**
 * Geri yığını. Kökte her zaman tam bir sekme durur; sekme değiştirmek yığını o sekmeye indirir
 * (sekmeler arası geri yolculuk yok, Android'in alt gezinme kuralı). Bugün dışındaki bir sekmede geri,
 * önce Bugün'e döner; Bugün'de geri etkinliği kapatır.
 *
 * Bilinçli olarak küçük ve kitaplıksız: hedefler durumdan ibaret, geçişi [SahneGezinme] çizer.
 */
@Stable
class Gezgin internal constructor(baslangic: List<Hedef>) {
    private val yigin = mutableStateListOf<Hedef>().apply { addAll(baslangic) }

    val ust: Hedef get() = yigin.last()
    val sekme: Hedef.Sekme get() = yigin.first() as Hedef.Sekme
    val derinlik: Int get() = yigin.size

    /** Son hareket geriye miydi (geçiş yönü için). */
    var geriyeGitti: Boolean = false
        private set

    fun ac(h: Hedef) {
        require(h !is Hedef.Sekme) { "Sekmeye sekmeSec ile geçilir" }
        geriyeGitti = false
        if (ust != h) yigin.add(h)
    }

    fun sekmeSec(s: Hedef.Sekme) {
        if (yigin.size == 1 && sekme == s) return
        geriyeGitti = s.ordinal < sekme.ordinal
        yigin.clear()
        yigin.add(s)
    }

    /**
     * Katmanın kendi kapatması ("Kapat", "Vazgeç", "Bitti"nin gecikmeli kapanışı, aşağı çekme, kaydedince kapanma):
     * yalnız [h] hâlâ üstteyse geri gider. Kapanış hareketi sürerken gelen ikinci kapatma (çift dokunuş, gecikmeli
     * kapanıştan önce geri tuşu) alttakini de kapatmasın: [h] artık üstte değilse hiçbir şey olmaz, `false`.
     */
    fun kapat(h: Hedef): Boolean = if (h !is Hedef.Sekme && yigin.size > 1 && ust == h) geri() else false

    /** Geri. Yapacak bir şey kalmadıysa `false` (etkinlik kapanır). */
    fun geri(): Boolean {
        geriyeGitti = true
        return when {
            yigin.size > 1 -> { yigin.removeAt(yigin.lastIndex); true }
            sekme != Hedef.Sekme.BUGUN -> { yigin[0] = Hedef.Sekme.BUGUN; true }
            else -> false
        }
    }

    fun geriGidilebilir(): Boolean = yigin.size > 1 || sekme != Hedef.Sekme.BUGUN

    /** Üstteki katmanın altındaki hedef (kökteyse `null`). */
    fun alttaki(): Hedef? = if (yigin.size > 1) yigin[yigin.lastIndex - 1] else null

    /** [once]'den [sonra]'ya geçiş geri yönde mi: [once] yığından çıktıysa ya da [sonra] onun altındaysa. */
    fun geriMi(once: Hedef, sonra: Hedef): Boolean {
        val i = yigin.indexOf(once)
        return i == -1 || yigin.indexOf(sonra) in 0 until i
    }

    internal fun anahtarlar(): List<String> = yigin.map { it.anahtar }

    private val acilmisKatmanlar = mutableSetOf<String>()

    /** Son çağrıdan beri kapanan katmanların anahtarları (saklanan durumları silinsin diye). Sekmeler hiç dönmez. */
    internal fun kapananlar(): List<String> {
        val simdi = yigin.filter { it !is Hedef.Sekme }.map { it.anahtar }.toSet()
        acilmisKatmanlar += simdi
        val kapanan = acilmisKatmanlar - simdi
        acilmisKatmanlar -= kapanan
        return kapanan.toList()
    }

    companion object {
        fun saklayici(): Saver<Gezgin, List<String>> = Saver(
            save = { it.anahtarlar() },
            restore = { a -> Gezgin(gecerliYigin(a.mapNotNull(Hedef::coz))) },
        )

        /** Kökü sekme olmayan ya da boş yığını onarır. */
        internal fun gecerliYigin(h: List<Hedef>): List<Hedef> {
            val ilk = h.firstOrNull() as? Hedef.Sekme
            val ustler = (if (ilk != null) h.drop(1) else h).filter { it !is Hedef.Sekme }
            return listOf(ilk ?: Hedef.Sekme.BUGUN) + ustler
        }
    }
}

@Composable
fun rememberGezgin(vararg baslangic: Hedef = arrayOf(Hedef.Sekme.BUGUN)): Gezgin =
    rememberSaveable(saver = Gezgin.saklayici()) { Gezgin(Gezgin.gecerliYigin(baslangic.toList())) }
