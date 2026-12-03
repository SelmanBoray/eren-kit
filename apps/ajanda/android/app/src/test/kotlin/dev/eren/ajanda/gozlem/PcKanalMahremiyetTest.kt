package dev.eren.ajanda.gozlem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.lang.reflect.Modifier

/**
 * Yayın koşulu (a) (KULIS-KAYNAKLAR.md §3.4): telefondaki `/gozlem` istemcisi gözlem verisi taşıyan çerçeve
 * üretemez. Şemanın yapısından sabitlenir:
 * 1. Yollanabilen tek tür [YukariCerceve]'dir; alt türleri aşağıdaki `when` ile sayılır (yeni alt tür eklenirse bu
 *    test derlenmez, gözden geçirilmeden geçemez).
 * 2. Her alt türün alanları yalnız metin, sayı ve mantıktır (dizi, liste, harita, nesne yok); metin alanları adıyla
 *    sabit listededir ve her biri sabit biçimli bir kimliktir: serbest metin kurucuda reddedilir.
 * 3. Üreticinin her çıktısı yukarı şemadan (servisin katı şemasının Kotlin hâli) geçer ve iç içe değer taşımaz.
 */
class PcKanalMahremiyetTest {

    private fun sinif(c: YukariCerceve): Class<*> = when (c) {
        is YukariCerceve.Hello -> YukariCerceve.Hello::class.java
        is YukariCerceve.AuthResponse -> YukariCerceve.AuthResponse::class.java
        is YukariCerceve.Iste -> YukariCerceve.Iste::class.java
        is YukariCerceve.Ayar -> YukariCerceve.Ayar::class.java
        is YukariCerceve.Sil -> YukariCerceve.Sil::class.java
    }

    private val ornekler = listOf(
        YukariCerceve.Hello("aj-1", "WllYV1ZVVFNSUVBPTk1MS0pJSEdGRURDQkEwMTIzNA=="),
        YukariCerceve.AuthResponse("MEUCIQDabc123+/defGHIjklMNOpqrSTUvwxYZ0123=="),
        YukariCerceve.Iste("0f1e2d3c4b5a6978", 41, 100),
        YukariCerceve.Ayar(true, false),
        YukariCerceve.Sil(true),
    )

    /** Metin taşıyabilen alanların tam listesi: hepsi sabit biçimli kimlik. */
    private val metinAlanlari = mapOf(
        YukariCerceve.Hello::class.java to setOf("deviceId", "clientNonce"),
        YukariCerceve.AuthResponse::class.java to setOf("signature"),
        YukariCerceve.Iste::class.java to setOf("gunlukId"),
        YukariCerceve.Ayar::class.java to emptySet(),
        YukariCerceve.Sil::class.java to emptySet(),
    )

    private val ilkelTurler: Set<Class<*>> = setOf(
        java.lang.Long.TYPE, java.lang.Long::class.java, Integer.TYPE, Integer::class.java,
        java.lang.Boolean.TYPE, java.lang.Boolean::class.java,
    )

    @Test
    fun yukariTurlerYalnizKimlikSayiVeMantikTasir() {
        assertEquals(metinAlanlari.keys, ornekler.map { sinif(it) }.toSet())
        for ((sinif, metinler) in metinAlanlari) {
            val alanlar = sinif.declaredFields.filter { !Modifier.isStatic(it.modifiers) && !it.isSynthetic }
            for (f in alanlar) {
                when {
                    f.type == String::class.java -> assertTrue("${sinif.simpleName}.${f.name} metin taşıyamaz", f.name in metinler)
                    f.type in ilkelTurler -> Unit
                    else -> fail("${sinif.simpleName}.${f.name}: izinsiz tür ${f.type.name}")
                }
            }
            assertEquals(sinif.simpleName, metinler, alanlar.filter { it.type == String::class.java }.map { it.name }.toSet())
        }
        // Üst türde de veri taşıyacak alan yok.
        assertTrue(YukariCerceve::class.java.declaredFields.none { !Modifier.isStatic(it.modifiers) })
    }

    /** Gözlem verisine benzeyen her metin her metin alanında reddedilir. */
    @Test
    fun metinAlanlariSerbestMetniReddeder() {
        val nonce = "WllYV1ZVVFNSUVBPTk1MS0pJSEdGRURDQkEwMTIzNA=="
        val veriler = listOf(
            "Visual Studio Code", "code.exe", "YouTube - Bir video", "{baslik}", "aj 1",
            "a\nb", "", "x".repeat(300), "ğüşiöç", "{\"tip\":\"pc_dilim\"}", "kısa",
        )
        for (s in veriler) {
            reddedilir("device_id <$s>") { YukariCerceve.Hello(s, nonce) }
            reddedilir("client_nonce <$s>") { YukariCerceve.Hello("aj-1", s) }
            reddedilir("signature <$s>") { YukariCerceve.AuthResponse(s) }
            reddedilir("gunluk_id <$s>") { YukariCerceve.Iste(s, 0) }
        }
        // Günlük kimliği kapalı biçimdir: büyük harf ya da başka uzunluk da geçmez.
        // (Cihaz kimliği, nonce ve imza sabit biçimli ama opaktır: istemci onları yalnız eşleşmeden, güvenli
        // rastgeleden ve cihaz anahtarının imzasından doldurur; `PcKanalIstemcisi.oturum`.)
        for (s in listOf("0F1E2D3C4B5A6978", "0f1e2d3c4b5a697", "0f1e2d3c4b5a69780", "telefonda-youtube")) reddedilir("gunluk_id <$s>") { YukariCerceve.Iste(s, 0) }
        reddedilir("sonra_sira negatif") { YukariCerceve.Iste(null, -1) }
        reddedilir("azami 501") { YukariCerceve.Iste(null, 0, 501) }
    }

    @Test
    fun ureticiCiktisiYukariSemadanGecerVeDuzdur() {
        val uretilen = ArrayList<YukariCerceve>(ornekler)
        for (a in listOf(true, false)) for (b in listOf(true, false, null)) uretilen += YukariCerceve.Ayar(a, b)
        uretilen += YukariCerceve.Sil(false)
        for (s in listOf(0L, 1L, 499L, GozlemKanali.AZAMI_SAYI)) for (az in listOf(null, 1, 500)) {
            uretilen += YukariCerceve.Iste(null, s, az)
            uretilen += YukariCerceve.Iste("a1b2c3d4e5f60718", s, az)
        }
        uretilen += YukariCerceve.Hello("A".repeat(64), "A".repeat(88))
        uretilen += YukariCerceve.AuthResponse("A".repeat(256))
        for (c in uretilen) {
            val ham = c.yaz()
            assertEquals(ham, Cozum.Tamam(c.tur), GozlemYukariDenetci.denetle(ham))
            @Suppress("UNCHECKED_CAST")
            val m = KanalJson.oku(ham) as Map<String, Any?>
            assertTrue(ham, m.values.none { it is Map<*, *> || it is List<*> })
            assertTrue(ham, ham.length <= GozlemKanali.AZAMI_YUKARI)
        }
    }

    private fun reddedilir(ne: String, blok: () -> Unit) {
        try {
            blok()
            fail("$ne kabul edildi")
        } catch (_: IllegalArgumentException) {
        }
    }
}
