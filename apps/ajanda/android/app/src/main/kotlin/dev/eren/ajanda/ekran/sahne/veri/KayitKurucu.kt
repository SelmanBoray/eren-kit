package dev.eren.ajanda.ekran.sahne.veri

import dev.eren.ajanda.cekirdek.KayitDurumu
import dev.eren.ajanda.cekirdek.KayitGorunumu
import dev.eren.ajanda.cekirdek.KayitTuru
import dev.eren.ajanda.cekirdek.OrnekDurumu
import dev.eren.ajanda.ekran.CekirdekYuzu
import dev.eren.ajanda.ekran.EkranMetinleri
import dev.eren.ajanda.ekran.GeriAlma
import dev.eren.ajanda.ekran.IslemSonucu
import dev.eren.ajanda.ekran.KayitFormu
import dev.eren.ajanda.ekran.Liste

/**
 * Bugün, Takvim ve Tarihsizler'in ortak kayıt kurucusu ve durum işlemi (saf; arka iş parçacığında çağrılır).
 * Ekranlar aynı kaydı aynı renk, çizim ve okunuşla çizsin diye tek yerde.
 */
internal object KayitKurucu {

    /**
     * Çekirdek görünümünden ekran kaydı. [zaman] ekranın zaman metni (günü kendisi seçer).
     *
     * v3 alanları yalnız okunur (sözleşme v3; yazan yol yok): çizim kaydın `simge`'sinden ([Gorunus.cizim]),
     * bölgeli kayıtta zaman satırına yalnız "@ ⟨ad⟩" (YOL-HARITASI 4.3; konum hiç gösterilmez), ek varsa ve
     * değişiklik eski servis yüzünden ertelendiyse ([KayitGorunumu.ertelenen]) satırın sonunda küçük işaret
     * ([Gorunus.altSatir]).
     */
    fun kur(
        g: KayitGorunumu,
        anahtar: String,
        zaman: String?,
        hal: LevhaHali,
        gecti: Boolean,
        ornekTarihi: String?,
        gonderim: Liste.Gonderim,
        durumMetni: String?,
        iptal: Boolean = false,
        /** Verilirse "bildirimden" notu hesaplanır ([KokenNotu.kartta]); `null`: not yok (ayrıntı kapağı). */
        simdiMs: Long? = null,
    ): BugunKaydi {
        val k = g.kayit
        val v3 = k.v3
        val bekleyen = gonderim.okunus.takeIf { g.bekleyen }
        val cizim = Gorunus.cizim(simge = v3.simge, baslik = k.baslik)
        val zamanSatiri = bolgeli(zaman, v3.bolge)
        val ekSayisi = v3.ekler.size
        val ham = BugunKaydi(
            anahtar = anahtar,
            kayitId = k.kayitId,
            baslik = k.baslik,
            zaman = Gorunus.altSatir(zamanSatiri, ekSayisi, g.ertelenen),
            renk = Gorunus.renkAnahtardan(cizim),
            cizim = cizim,
            hal = hal,
            gecti = gecti,
            tamamlanabilir = k.tur != KayitTuru.NOT && !k.silindi,
            ornekTarihi = ornekTarihi,
            bekleyen = bekleyen,
            tekrar = k.tekrar != null,
            // Bildirimden doğan kayıt asistanın değil: okunuşu "bildirimden eklendi" der.
            asistan = Liste.otomatikMi(k.kaynak) && !KokenNotu.bildirimden(k.kaynak),
            iptal = iptal,
            ekSayisi = ekSayisi,
            ertelenen = g.ertelenen,
            bildirimden = simdiMs != null && hal == LevhaHali.ACIK && KokenNotu.kartta(k, simdiMs),
        )
        val aciklama = buildString {
            append(k.baslik)
            zamanSatiri?.let { append(", ").append(it) }
            if (k.tur != KayitTuru.GOREV) append(", ").append(Gorunus.kucuk(EkranMetinleri.tur(k.tur)))
            durumMetni?.let { append(", ").append(it) }
            append(Gorunus.isaretOkunusu(ham))
        }
        return ham.copy(aciklama = aciklama)
    }

    /** Zaman satırı ve bölge etiketi: "13:00–21:00 @ İş yeri"; zamansızda yalnız "@ İş yeri". */
    fun bolgeli(zaman: String?, bolge: String?): String? = when {
        bolge.isNullOrBlank() -> zaman
        zaman == null -> "@ $bolge"
        else -> "$zaman @ $bolge"
    }

    fun durumMetni(d: KayitDurumu): String? = when (d) {
        KayitDurumu.TAMAM -> "tamamlandı"
        KayitDurumu.IPTAL -> "iptal edildi"
        KayitDurumu.ACIK -> null
    }

    fun hal(durum: KayitDurumu, taslak: Boolean): LevhaHali = when {
        durum != KayitDurumu.ACIK -> LevhaHali.BITTI
        taslak -> LevhaHali.TASLAK
        else -> LevhaHali.ACIK
    }

    private fun kisalt(s: String) = if (s.length > 40) s.take(39) + "…" else s

    inline fun yap(blok: () -> IslemSonucu): IslemSonucu = try {
        blok()
    } catch (e: Exception) {
        IslemSonucu(KayitFormu.hataMesaji(e).mesaj, hata = true)
    }

    /** Örneği belli olmayan tekrarlı kayıt: durumu değiştirmek bütün seriyi kapatırdı. */
    const val SERI_UYARISI = "Tekrarlayan işin hangi günü olduğu belli değil; günü takvimden seç."

    /**
     * Tamamlar ([tamam]) ya da yeniden açar. Tost: "Bitti: ⟨başlık⟩" + Geri al; tekrarın bugün olmayan örneğinde
     * günü de söyler ("Bitti: Ders (13 Mar)"). Geri alma kaydın önceki durumuna döner (iptal edilmiş iş yeniden
     * açılıp geri alınınca iptal kalır). Örnekte yalnız o gün değişir.
     *
     * Tekrarlı kaydın örnek tarihi yoksa **hiçbir şey yapılmaz** (hata tostu): çekirdek örneksiz durum değişikliğini
     * kaydın kendisine uygular, seri kapanır ve gelecekteki bütün örnekler kaybolur. Ekranlar böyle kaydı zaten
     * tamamlanamaz kurar ([BugunKaydi.tamamlanabilir]); bu son savunma.
     */
    fun tamamla(c: CekirdekYuzu, k: BugunKaydi, tamam: Boolean, bugun: java.time.LocalDate? = null): IslemSonucu =
        if (k.tekrar && k.ornekTarihi == null) IslemSonucu(SERI_UYARISI, hata = true) else durumuDegistir(c, k, tamam, bugun)

    private fun durumuDegistir(c: CekirdekYuzu, k: BugunKaydi, tamam: Boolean, bugun: java.time.LocalDate?): IslemSonucu = yap {
        val yeni = if (tamam) KayitDurumu.TAMAM else KayitDurumu.ACIK
        // Önceki durum çekirdekten (G3): ekranın kopyası bayat olabilir (bu arada PC iptal etti); okunamazsa kopyadan.
        val onceki = cekirdektekiDurum(c, k.kayitId, k.ornekTarihi) ?: when {
            k.hal != LevhaHali.BITTI -> KayitDurumu.ACIK
            k.iptal -> KayitDurumu.IPTAL
            else -> KayitDurumu.TAMAM
        }
        c.durumDegistir(k.kayitId, yeni, k.ornekTarihi)
        val gun = k.ornekTarihi?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }
            ?.takeIf { bugun == null || it != bugun }
            ?.let { " (${EkranMetinleri.kisaTarih(it, bugun ?: it)})" } ?: ""
        val b = kisalt(k.baslik) + gun
        IslemSonucu(
            if (tamam) "Bitti: $b" else "Yeniden açıldı: $b",
            GeriAlma.Durum(k.kayitId, onceki, k.ornekTarihi).takeIf { onceki != yeni },
        )
    }

    fun onayla(c: CekirdekYuzu, id: String): IslemSonucu = yap {
        c.onayla(id)
        IslemSonucu("Onaylandı")
    }

    /**
     * Gruplu öneri levhasındaki "Hepsini onayla": her öneri ayrı onaylanır, biri onaylanamasa da ötekiler denenir.
     * Sonuç ne kadarının olduğunu söyler: hepsi ("3 öneri onaylandı"), bir kısmı ("2 öneri onaylandı, 1 öneri
     * onaylanamadı: ⟨neden⟩"; hata tostu, çünkü iş eksik kaldı) ya da hiçbiri (yalnız neden).
     */
    fun hepsiniOnayla(c: CekirdekYuzu, idler: List<String>): IslemSonucu {
        var olan = 0
        var ilkHata: Exception? = null
        for (id in idler) {
            try {
                c.onayla(id)
                olan++
            } catch (e: Exception) {
                if (ilkHata == null) ilkHata = e
            }
        }
        val hata = ilkHata ?: return IslemSonucu(if (idler.size == 1) "Onaylandı" else "${idler.size} öneri onaylandı")
        val neden = KayitFormu.hataMesaji(hata).mesaj
        if (olan == 0) return IslemSonucu(neden, hata = true)
        return IslemSonucu("$olan öneri onaylandı, ${idler.size - olan} öneri onaylanamadı: $neden", hata = true)
    }

    fun vazgec(c: CekirdekYuzu, id: String): IslemSonucu = yap {
        c.sil(id)
        IslemSonucu("Öneriden vazgeçildi", GeriAlma.GeriYukle(id))
    }

    /**
     * Kaydın (tekrarda o örneğin) çekirdekteki şimdiki durumu; okunamaz ya da kayıt yoksa `null`. Örneğin satırı
     * yoksa serinin durumu geçer (kapalı seri bütün örnekleriyle kapalı).
     */
    fun cekirdektekiDurum(c: CekirdekYuzu, id: String, ornekTarihi: String?): KayitDurumu? = try {
        c.kayit(id)?.kayit?.let { k ->
            if (ornekTarihi == null || k.durum != KayitDurumu.ACIK) {
                k.durum
            } else {
                when (k.ornekler.firstOrNull { it.tarih == ornekTarihi }?.durum) {
                    OrnekDurumu.TAMAM -> KayitDurumu.TAMAM
                    OrnekDurumu.IPTAL -> KayitDurumu.IPTAL
                    null -> KayitDurumu.ACIK
                }
            }
        }
    } catch (_: Exception) {
        null
    }

    const val DEGISTI_UYARISI = "Kayıt bu arada değişti; geri alınmadı."

    /**
     * Geri alır. [beklenen] (işlemin bıraktığı hâl) verilmişse önce çekirdekteki şimdiki hâl denetlenir: bu arada
     * başka yerden (PC, düzenleme) değiştiyse geri alma uygulanmaz (G3: bayat geri alma başkasının değişikliğini ezmez).
     * Durum işleminde durum, yeni kaydın silinmesinde ([GeriAlma.Sil], [GeriAlmaBeklentisi.revizyon]) revizyon bakılır.
     */
    fun geriAl(c: CekirdekYuzu, g: GeriAlma, beklenen: GeriAlmaBeklentisi? = null): IslemSonucu = yap {
        if (beklenen != null && !beklentiTutuyor(c, g, beklenen)) return@yap IslemSonucu(DEGISTI_UYARISI, hata = true)
        when (g) {
            is GeriAlma.Durum -> c.durumDegistir(g.kayitId, g.durum, g.ornekTarihi)
            is GeriAlma.GeriYukle -> c.geriYukle(g.kayitId)
            is GeriAlma.Sil -> c.sil(g.kayitId)
        }
        IslemSonucu("Geri alındı")
    }

    /**
     * [beklenen] hâlâ tutuyor mu (geri alma uygulanabilir mi). Durum işleminde: kaydın (örneğin) şimdiki durumu beklenen
     * durum ya da okunamıyor. Yeni kaydın silinmesinde: kayıt hâlâ var, silinmemiş ve revizyonu eklendiği gibi
     * (okunamıyorsa uygulanır; kayıt yoksa tutmaz: bu arada silindi). Beklenti başka kayda aitse ya da bu türde
     * anlamsızsa tutar.
     */
    fun beklentiTutuyor(c: CekirdekYuzu, g: GeriAlma, beklenen: GeriAlmaBeklentisi): Boolean {
        if (beklenen.kayitId != kimlik(g)) return true
        return when (g) {
            is GeriAlma.Durum -> {
                val simdi = cekirdektekiDurum(c, g.kayitId, g.ornekTarihi)
                simdi == null || simdi == beklenen.durum
            }
            is GeriAlma.Sil -> {
                val rev = beklenen.revizyon ?: return true
                val k = try {
                    c.kayit(g.kayitId)?.kayit
                } catch (_: Exception) {
                    return true
                }
                k != null && !k.silindi && k.revizyon == rev && k.durum == beklenen.durum
            }
            is GeriAlma.GeriYukle -> true
        }
    }

    /** Durum işleminin çekirdekte bıraktığı hâl: geri alma ancak kayıt hâlâ böyleyse uygulanır. */
    fun beklenti(k: BugunKaydi, tamam: Boolean, s: IslemSonucu): GeriAlmaBeklentisi? =
        if (s.geriAlma is GeriAlma.Durum) GeriAlmaBeklentisi(k.kayitId, k.ornekTarihi, if (tamam) KayitDurumu.TAMAM else KayitDurumu.ACIK) else null

    fun kimlik(g: GeriAlma): String = when (g) {
        is GeriAlma.Durum -> g.kayitId
        is GeriAlma.GeriYukle -> g.kayitId
        is GeriAlma.Sil -> g.kayitId
    }
}

/**
 * Geri almanın ön koşulu: kayıt ([ornekTarihi]'nde) hâlâ [durum]'da olmalı. [revizyon] verilmişse (yeni kaydın "Geri
 * al"ı: silme) kayıt eklendiği gibi, bu revizyonda durmalı; düzenlendiyse silinmez.
 */
data class GeriAlmaBeklentisi(val kayitId: String, val ornekTarihi: String?, val durum: KayitDurumu, val revizyon: Long? = null)
