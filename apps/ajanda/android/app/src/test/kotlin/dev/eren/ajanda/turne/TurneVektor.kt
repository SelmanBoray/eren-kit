package dev.eren.ajanda.turne

import dev.eren.ajanda.kimlik.Json
import dev.eren.ajanda.kimlik.Vektorler

/**
 * `apps/phone/protocol/vektorler/turne-*.json` (tek kaynak, kopya yok). Vektör dosyaları testin küçük JSON
 * okuyucusuyla okunur; sınanan kodun kendi okuyucusu ([TurneJson]) yalnız `ham` metinlerde ve yeniden yazılmış
 * nesnelerde çalışır. Bütün özel anahtarlar vektörlerdeki SINAMA anahtarlarıdır.
 */
@Suppress("UNCHECKED_CAST")
internal object TurneVektor {
    private val onbellek = HashMap<String, Map<String, Any?>>()

    fun dosya(ad: String): Map<String, Any?> =
        onbellek.getOrPut(ad) { Json.oku(Vektorler.dosya(ad).readText(Charsets.UTF_8)) as Map<String, Any?> }

    fun liste(d: Map<String, Any?>, ad: String) = d[ad] as List<Map<String, Any?>>

    fun b64(s: Any?): ByteArray = requireNotNull(Kodlama.base64Coz(s as String)) { "vektör base64'ü kanonik değil" }
    fun hex(s: Any?): ByteArray = Kodlama.hexCoz(s as String)!!

    /** Test okuyucusunun nesnesini sınanan koda verilecek JDeger'e çevirir (yeniden yazıp okuyarak). */
    fun jdeger(d: Any?): JDeger = TurneJson.oku(Json.yaz(d))!!

    /** JDeger'i karşılaştırma için test okuyucusunun biçimine çevirir. */
    fun duz(d: JDeger): Any? = Json.oku(TurneJson.yaz(d))

    /** Vektör kimliği (`test_kimlikleri`): sınama anahtarlarıyla yazılım anahtarları. */
    class Kimlik(val v: Map<String, Any?>) {
        val ad = v["ad"] as String
        val bagId = v["bag_id"] as String
        val imza = JcaImzaAnahtari(TurneP256.ozelAnahtar(b64(v["imza_ozel"])), b64(v["imza_acik"]))
        val kutu = JcaKutuAnahtari(TurneP256.ozelAnahtar(b64(v["kutu_ozel"])), b64(v["kutu_acik"]))
        val kart: Kart = Kart.coz(jdeger(v["kart"]))!!
    }

    fun kimlik(ad: String): Kimlik =
        Kimlik(liste(dosya("turne-kripto.json"), "test_kimlikleri").first { it["ad"] == ad })

    /** Anlaşma çağrılarını sayan kutu: açma sırası sınamaları için (özel anahtar ne zaman kullanıldı). */
    class SayanKutu(private val ic: KutuAnahtari) : KutuAnahtari {
        var cagri = 0
        override fun kutuAcik() = ic.kutuAcik()
        override fun anlas(nokta: ByteArray): ByteArray {
            cagri++
            return ic.anlas(nokta)
        }
    }

    fun geciciVektorden(skE: ByteArray, pkE: ByteArray) = GeciciAnahtar(TurneP256.ozelAnahtar(skE), pkE)
}
