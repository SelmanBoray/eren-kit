package dev.eren.ajanda.ekran.sahne.kulis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * "Bunların hiçbiri telefondan çıkmaz" (KULIS.md §5.11) koşulsuz doğru olsun: Kulis'in olağan tercih dosyaları
 * (`shared_prefs`: rekor damgaları, gizlenen not türleri, açılış sayacı, izin "soruldu" işareti) bulut yedeğinin ve
 * cihazdan cihaza aktarımın dışındadır. Ham işaretler zaten `noBackupFilesDir` altında (motor). Kulis'e yeni bir
 * tercih dosyası eklenirse bu sınama kurala da eklenmesini ister.
 */
class KulisGizlilikTest {
    private val android = "http://schemas.android.com/apk/res/android"
    private val kok: File = listOf(File("src/main"), File("app/src/main")).first { File(it, "AndroidManifest.xml").exists() }

    private fun belge(f: File): Element =
        DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(f).documentElement

    /** Kulis kaynaklarındaki tercih dosyası adları (`const val DOSYA = "…"`). */
    private fun kulisTercihDosyalari(): Set<String> {
        val dizin = File(kok, "kotlin/dev/eren/ajanda/ekran/sahne/kulis")
        val desen = Regex("const val DOSYA\\s*=\\s*\"([^\"]+)\"")
        return dizin.walkTopDown().filter { it.extension == "kt" }
            .flatMap { desen.findAll(it.readText()).map { m -> m.groupValues[1] } }
            .toSet()
    }

    private fun haricler(kural: Element, bolum: String): Set<String> {
        val b = kural.getElementsByTagName(bolum)
        assertEquals("$bolum bölümü", 1, b.length)
        val l = (b.item(0) as Element).getElementsByTagName("exclude")
        return (0 until l.length).map { l.item(it) as Element }
            .filter { it.getAttribute("domain") == "sharedpref" }
            .map { it.getAttribute("path") }
            .toSet()
    }

    @Test
    fun kulisTercihleriYedeginVeAktariminDisinda() {
        val dosyalar = kulisTercihDosyalari()
        assertEquals(setOf("kulis_notlar", "kulis_damgalar", "ajanda_kulis", "kulis_kaynak"), dosyalar)

        val uygulama = belge(File(kok, "AndroidManifest.xml")).getElementsByTagName("application").item(0) as Element
        val kuralAdi = uygulama.getAttributeNS(android, "dataExtractionRules")
        assertTrue("manifestte dataExtractionRules yok", kuralAdi.startsWith("@xml/"))
        // Bulut yedeği zaten kapalı; kural onu açmaz.
        assertEquals("false", uygulama.getAttributeNS(android, "allowBackup"))

        val kural = belge(File(kok, "res/xml/" + kuralAdi.removePrefix("@xml/") + ".xml"))
        val beklenen = dosyalar.map { "$it.xml" }.toSet()
        for (bolum in listOf("cloud-backup", "device-transfer")) {
            val h = haricler(kural, bolum)
            assertTrue("$bolum dışında bırakılmayan: ${beklenen - h}", h.containsAll(beklenen))
            // Kural yalnız dışarıda bırakır: ajandanın öteki verisinin aktarımı eskisi gibi (include yok).
            assertEquals(0, (kural.getElementsByTagName(bolum).item(0) as Element).getElementsByTagName("include").length)
        }
    }

    /**
     * "Plana ekledim" bildiriminin defteri (EZBER.md §4.6; tarih, saat, konuşmanın adıyla başlık) özelliğin öteki
     * depoları gibi (noBackupFilesDir) yedeğe ve cihazdan cihaza aktarıma girmez.
     */
    @Test
    fun eklenenBildirimiDefteriYedeginVeAktariminDisinda() {
        val uygulama = belge(File(kok, "AndroidManifest.xml")).getElementsByTagName("application").item(0) as Element
        val kural = belge(File(kok, "res/xml/" + uygulama.getAttributeNS(android, "dataExtractionRules").removePrefix("@xml/") + ".xml"))
        val dosya = dev.eren.ajanda.alarm.Bildirimler.EKLENEN_DOSYA + ".xml"
        for (bolum in listOf("cloud-backup", "device-transfer")) {
            assertTrue("$bolum dışında bırakılmalı: $dosya", dosya in haricler(kural, bolum))
        }
    }
}
