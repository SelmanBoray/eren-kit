package dev.eren.ajanda.ekran.sahne

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Proje kuralı: kullanıcıya görünen metinlerde "PC" geçmez; yerine "Eren servisi". Sahne paketinin bütün kaynak
 * dosyalarındaki dize sabitleri taranır (yorumlar ve KDoc tanımlayıcı sayılmaz, kurala girmez). Eski ekranların ortak
 * metinleri (`EkranMetinleri`, `Liste`, `DurumGostergesi`) Kol B'nin sırasıdır ve burada taranmaz.
 */
class SahneMetinleriTest {
    private val kok = File("src/main/kotlin/dev/eren/ajanda/ekran/sahne")
    private val dize = Regex("\"(?:[^\"\\\\]|\\\\.)*\"")
    private val pc = Regex("\\bPC\\b")

    @Test
    fun sahneMetinlerindePcGecmez() {
        assertTrue("kaynak dizini bulunamadı: ${kok.absolutePath}", kok.isDirectory)
        val dosyalar = kok.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue(dosyalar.size > 50)
        val bulunan = dosyalar.flatMap { f ->
            f.readLines().mapIndexedNotNull { i, satir ->
                val kod = satir.trim()
                if (kod.startsWith("//") || kod.startsWith("*") || kod.startsWith("/*")) return@mapIndexedNotNull null
                val pcli = dize.findAll(kod).map { it.value }.filter { pc.containsMatchIn(it) }.toList()
                if (pcli.isEmpty()) null else "${f.relativeTo(kok)}:${i + 1}: ${pcli.joinToString()}"
            }
        }
        assertTrue("Kullanıcı metninde \"PC\" var (\"Eren servisi\" olmalı):\n" + bulunan.joinToString("\n"), bulunan.isEmpty())
    }

    /** Tarayıcının kendisi: "PC" içeren dizeyi yakalar; tanımlayıcıyı ve sözcük içindekini yakalamaz. */
    @Test
    fun taramaDizeyiYakalarYorumuYakalamaz() {
        fun yakalar(satir: String) = dize.findAll(satir.trim()).any { pc.containsMatchIn(it.value) }
        assertTrue(yakalar("""Metin("PC'ye gönderilemedi")"""))
        assertTrue(yakalar("""val a = "x" + "PC bağlantısı""""))
        assertTrue(!yakalar("val pcBagli = true"))
        assertTrue(!yakalar("""Metin("Eren servisine gönderilemedi")"""))
        assertTrue(!yakalar("""Metin("UPC kodu")"""))
    }
}
