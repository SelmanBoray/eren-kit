package dev.eren.ajanda.gozlem

import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.File

/**
 * Derlenmiş bir sınıf dosyasının bayt kodu testlerine yeten çözümü: sabit havuzu (üye başvuruları, dizeler, sınıf
 * adları, `invokedynamic`), üst sınıf, yöntemler (erişim bayrakları ve `Code` baytları). `MesajOkuyucuTest` kullanır.
 */
internal class SinifDosyasi(bayt: ByteArray) {
    data class Uye(val sahip: String, val ad: String, val tanim: String) {
        override fun toString() = "$sahip.$ad$tanim"
    }

    class Yontem(val erisim: Int, val ad: String, val tanim: String, val kod: ByteArray?) {
        val ozel: Boolean get() = erisim and 0x0002 != 0
    }

    val ad: String
    val ust: String?
    val yontemler: List<Yontem>
    val uyeler: Set<Uye>
    val dizeler: Set<String>
    val utf8: Set<String>
    val dinamik: Set<Pair<String, String>>
    private val havuzUye = HashMap<Int, Uye>()

    init {
        val g = DataInputStream(ByteArrayInputStream(bayt))
        check(g.readInt() == 0xCAFEBABE.toInt()) { "sınıf dosyası değil" }
        g.readUnsignedShort()
        g.readUnsignedShort()
        val n = g.readUnsignedShort()
        val utf = HashMap<Int, String>()
        val sinif = HashMap<Int, Int>()
        val dize = ArrayList<Int>()
        val ref = HashMap<Int, Pair<Int, Int>>()
        val indy = ArrayList<Int>()
        val adTanim = HashMap<Int, Pair<Int, Int>>()
        var i = 1
        while (i < n) {
            when (val e = g.readUnsignedByte()) {
                1 -> utf[i] = g.readUTF()
                3, 4 -> g.readInt()
                5, 6 -> {
                    g.readLong()
                    i++
                }
                7 -> sinif[i] = g.readUnsignedShort()
                8 -> dize += g.readUnsignedShort()
                9, 10, 11 -> ref[i] = g.readUnsignedShort() to g.readUnsignedShort()
                12 -> adTanim[i] = g.readUnsignedShort() to g.readUnsignedShort()
                15 -> {
                    g.readUnsignedByte()
                    g.readUnsignedShort()
                }
                16, 19, 20 -> g.readUnsignedShort()
                17, 18 -> {
                    g.readUnsignedShort()
                    indy += g.readUnsignedShort()
                }
                else -> error("bilinmeyen sabit etiketi $e")
            }
            i++
        }
        g.readUnsignedShort()
        ad = utf.getValue(sinif.getValue(g.readUnsignedShort()))
        ust = g.readUnsignedShort().takeIf { it != 0 }?.let { utf.getValue(sinif.getValue(it)) }
        repeat(g.readUnsignedShort()) { g.readUnsignedShort() }
        repeat(g.readUnsignedShort()) {
            g.readUnsignedShort(); g.readUnsignedShort(); g.readUnsignedShort()
            repeat(g.readUnsignedShort()) {
                g.readUnsignedShort()
                g.skipBytes(g.readInt())
            }
        }
        val y = ArrayList<Yontem>()
        repeat(g.readUnsignedShort()) {
            val erisim = g.readUnsignedShort()
            val yad = utf.getValue(g.readUnsignedShort())
            val tanim = utf.getValue(g.readUnsignedShort())
            var kod: ByteArray? = null
            repeat(g.readUnsignedShort()) {
                val aad = utf.getValue(g.readUnsignedShort())
                val uzunluk = g.readInt()
                val icerik = ByteArray(uzunluk).also { g.readFully(it) }
                if (aad == "Code") {
                    val d = DataInputStream(ByteArrayInputStream(icerik))
                    d.readUnsignedShort()
                    d.readUnsignedShort()
                    kod = ByteArray(d.readInt()).also { d.readFully(it) }
                }
            }
            y += Yontem(erisim, yad, tanim, kod)
        }
        yontemler = y
        for ((k, v) in ref) {
            val (a, t) = adTanim.getValue(v.second)
            havuzUye[k] = Uye(utf.getValue(sinif.getValue(v.first)), utf.getValue(a), utf.getValue(t))
        }
        uyeler = havuzUye.values.toSet()
        dizeler = dize.map { utf.getValue(it) }.toSet()
        utf8 = utf.values.toSet()
        dinamik = indy.map { adTanim.getValue(it).let { (a, t) -> utf.getValue(a) to utf.getValue(t) } }.toSet()
    }

    /** Sabit havuzunun [indis]'indeki üye başvurusu. */
    fun uye(indis: Int): Uye? = havuzUye[indis]

    companion object {
        /** [c] ve iç sınıflarının derlenmiş hâli (ad -> bayt kodu). */
        fun derlenmisler(c: Class<*>): Map<String, ByteArray> {
            val on = c.name.replace('.', '/')
            val yukleyici = checkNotNull(c.classLoader)
            val adres = checkNotNull(yukleyici.getResource("$on.class")) { "$on.class bulunamadı" }
            fun bizim(yol: String) = yol == "$on.class" || (yol.startsWith("$on$") && yol.endsWith(".class"))
            val yollar: List<String> = if (adres.protocol == "jar") {
                (adres.openConnection() as java.net.JarURLConnection).jarFile.entries().asSequence().map { it.name }.filter(::bizim).toList()
            } else {
                File(adres.toURI()).parentFile!!.listFiles()!!.map { on.substringBeforeLast('/') + "/" + it.name }.filter(::bizim)
            }
            return yollar.associate { it.substringAfterLast('/') to yukleyici.getResourceAsStream(it)!!.use { a -> a.readBytes() } }
        }

        /** Uygulamanın (`dev/eren/ajanda/`) bütün derlenmiş sınıfları. */
        fun uygulama(ornek: Class<*>): List<SinifDosyasi> {
            val adres = checkNotNull(ornek.classLoader.getResource(ornek.name.replace('.', '/') + ".class"))
            val on = "dev/eren/ajanda/"
            val baytlar: List<ByteArray> = if (adres.protocol == "jar") {
                val jar = (adres.openConnection() as java.net.JarURLConnection).jarFile
                jar.entries().asSequence().filter { it.name.startsWith(on) && it.name.endsWith(".class") }
                    .map { e -> jar.getInputStream(e).use { it.readBytes() } }.toList()
            } else {
                var kok = File(adres.toURI()).parentFile
                repeat(ornek.name.count { it == '.' } - 3) { kok = kok.parentFile }
                kok.walkTopDown().filter { it.isFile && it.name.endsWith(".class") }.map { it.readBytes() }.toList()
            }
            return baytlar.map(::SinifDosyasi)
        }
    }
}
