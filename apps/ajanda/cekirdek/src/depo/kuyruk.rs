//! SAHİBİ: R4. Kalıcı işlem kuyruğu (`kuyruk`) ve kullanıcının ret listesi (`ret_listesi`).
//!
//! Kuyruk satırının üç hali:
//! - bekliyor (`yollandi` 0, `bekledigi_rev` boş): sırası gelince yollanır;
//! - yollandı (`yollandi` 1): bu bağlantıda yollandı, sonucu bekleniyor; bağlantı sonucu getirmeden
//!   biterse (kopma ya da süreç ölümü) `Kopma` sayılır (`kural::kuyruk`);
//! - onaylandı (`bekledigi_rev` dolu): servis kabul etti, `kayit` çerçevesi bekleniyor; yollanmaz,
//!   yalnız iyimser hali görünür tutar.
//!
//! Sıra `sira`'dır (AUTOINCREMENT). Satırın işlemi `AjandaIslem::json()` metnidir.

use std::collections::BTreeSet;

use super::{Depo, anahtar};
use crate::hata::CekirdekHatasi;
use rusqlite::{OptionalExtension, Row, params};

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct KuyrukSatiri {
    pub sira: i64,
    pub islem_id: String,
    pub kayit_id: String,
    pub islem_json: String,
    /// Sonuçsuz deneme sayısı (geçici ret ya da sonucu gelmeden kopma).
    pub deneme: u32,
    pub yollandi: bool,
    pub olusturma_ms: i64,
    pub bekledigi_rev: Option<i64>,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct RetSatiri {
    pub islem_id: String,
    pub kayit_id: String,
    pub islem_json: String,
    /// `KuyrukRetNedeni`'nin adı.
    pub neden: String,
    pub ts_ms: i64,
    /// Düzeltme formunun gövdesi (`KayitGovdesi` JSON'u), biliniyorsa.
    pub govde_json: Option<String>,
    /// İşlemin kuyruktaki sırası (aynı anda reddedilenler bu sırayla görünür).
    pub sira: i64,
}

const KUYRUK_SUTUNLARI: &str = "sira, islem_id, kayit_id, islem_json, deneme, yollandi, olusturma_ms, bekledigi_rev";

fn kuyruk_satiri(r: &Row<'_>) -> rusqlite::Result<KuyrukSatiri> {
    Ok(KuyrukSatiri {
        sira: r.get(0)?,
        islem_id: r.get(1)?,
        kayit_id: r.get(2)?,
        islem_json: r.get(3)?,
        // Bozuk (negatif ya da taşan) deneme sayısı sınırın üstü sayılır: kural ilk olayda ret listesine yollar.
        deneme: u32::try_from(r.get::<_, i64>(4)?).unwrap_or(u32::MAX),
        yollandi: r.get(5)?,
        olusturma_ms: r.get(6)?,
        bekledigi_rev: r.get(7)?,
    })
}

impl Depo {
    fn kuyruk_sorgusu(&self, kosul: &str, p: impl rusqlite::Params) -> Result<Vec<KuyrukSatiri>, CekirdekHatasi> {
        let sql = format!("SELECT {KUYRUK_SUTUNLARI} FROM kuyruk WHERE {kosul} ORDER BY sira");
        let mut sorgu = self.baglanti.prepare(&sql)?;
        let satirlar = sorgu.query_map(p, kuyruk_satiri)?;
        Ok(satirlar.collect::<rusqlite::Result<_>>()?)
    }

    pub fn kuyruga_ekle(&self, islem_id: &str, kayit_id: &str, islem_json: &str, olusturma_ms: i64) -> Result<(), CekirdekHatasi> {
        self.baglanti.execute(
            "INSERT INTO kuyruk (islem_id, kayit_id, islem_json, olusturma_ms) VALUES (?1, ?2, ?3, ?4)",
            params![islem_id, kayit_id, islem_json, olusturma_ms],
        )?;
        Ok(())
    }

    /// Sırası gelen (onaylanmamış en eski) satır.
    pub fn kuyruk_basi(&self) -> Result<Option<KuyrukSatiri>, CekirdekHatasi> {
        Ok(self
            .baglanti
            .query_row(
                &format!("SELECT {KUYRUK_SUTUNLARI} FROM kuyruk WHERE bekledigi_rev IS NULL ORDER BY sira LIMIT 1"),
                [],
                kuyruk_satiri,
            )
            .optional()?)
    }

    /// `sira`'dan sonraki ilk onaylanmamış satır (`kuyruk_basi`'nın devamı: `motor/kanal.rs` ertelenmiş
    /// satırları bütün kuyruğu okumadan atlar).
    pub fn kuyruk_sonraki(&self, sira: i64) -> Result<Option<KuyrukSatiri>, CekirdekHatasi> {
        Ok(self
            .baglanti
            .query_row(
                &format!("SELECT {KUYRUK_SUTUNLARI} FROM kuyruk WHERE bekledigi_rev IS NULL AND sira > ?1 ORDER BY sira LIMIT 1"),
                [sira],
                kuyruk_satiri,
            )
            .optional()?)
    }

    /// Onaylanmamış satırlarından birinin metninde `parcalar`'dan biri geçen kayıtların bütün satırları, sırayla
    /// (`motor/kanal.rs` erteleme sayımının SQL'deki ön süzgeci: erteleme yalnız v3 alan adı geçen kayıtlarda
    /// olabilir; öteki satırlar okunmaz). `parcalar` boşsa boş.
    pub fn kuyruk_parcali_kayitlar(&self, parcalar: &[&str]) -> Result<Vec<KuyrukSatiri>, CekirdekHatasi> {
        if parcalar.is_empty() {
            return Ok(Vec::new());
        }
        let kosul = (1..=parcalar.len()).map(|i| format!("instr(islem_json, ?{i}) > 0")).collect::<Vec<_>>().join(" OR ");
        self.kuyruk_sorgusu(
            &format!("kayit_id IN (SELECT kayit_id FROM kuyruk WHERE bekledigi_rev IS NULL AND ({kosul}))"),
            rusqlite::params_from_iter(parcalar),
        )
    }

    /// `sira`'ya dek (dahil) onaylanmamış satırların izi: (adet, deneme toplamı, işlem metinlerinin bayt
    /// toplamı). `motor/kanal.rs` atlama önbelleği bununla öneki okumadan doğrular (satır silinmiş, eklenmiş
    /// ya da yerinde değişmişse iz değişir).
    pub fn kuyruk_onek_izi(&self, sira: i64) -> Result<(i64, i64, i64), CekirdekHatasi> {
        Ok(self.baglanti.query_row(
            "SELECT COUNT(*), COALESCE(SUM(deneme), 0), COALESCE(SUM(length(CAST(islem_json AS BLOB))), 0)
             FROM kuyruk WHERE bekledigi_rev IS NULL AND sira <= ?1",
            [sira],
            |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?)),
        )?)
    }

    /// Satırın işlemini yerinde yazar (sıra, kimlik, deneme, an aynı): ertelenen v3 kalanı atılan karma satır
    /// v2 kısmına döner (`motor/kanal.rs` `ertelenenleri_at`).
    pub fn kuyruk_islemini_yaz(&self, sira: i64, islem_json: &str) -> Result<(), CekirdekHatasi> {
        self.baglanti.execute("UPDATE kuyruk SET islem_json = ?2 WHERE sira = ?1", params![sira, islem_json])?;
        Ok(())
    }

    /// Yollanmış, sonucu beklenen satırlar (en çok bir tane olmalı; süreç ölümünden kalan da dahil).
    pub fn kuyruk_yollananlar(&self) -> Result<Vec<KuyrukSatiri>, CekirdekHatasi> {
        self.kuyruk_sorgusu("yollandi != 0", [])
    }

    /// Kaydın bütün satırları, sırayla (iyimser yeniden uygulama).
    pub fn kuyruk_kaydin(&self, kayit_id: &str) -> Result<Vec<KuyrukSatiri>, CekirdekHatasi> {
        self.kuyruk_sorgusu("kayit_id = ?1", [kayit_id])
    }

    /// Kuyruktaki bütün satırların `islem_id`'leri (`motor/liste_temeli.rs` budaması).
    pub fn kuyruk_islem_idleri(&self) -> Result<Vec<String>, CekirdekHatasi> {
        let mut sorgu = self.baglanti.prepare("SELECT islem_id FROM kuyruk")?;
        let satirlar = sorgu.query_map([], |r| r.get(0))?;
        Ok(satirlar.collect::<rusqlite::Result<_>>()?)
    }

    /// Kuyrukta satırı olan kayıtlar.
    pub fn kuyruktaki_kayitlar(&self) -> Result<Vec<String>, CekirdekHatasi> {
        let mut sorgu = self.baglanti.prepare("SELECT DISTINCT kayit_id FROM kuyruk ORDER BY kayit_id")?;
        let satirlar = sorgu.query_map([], |r| r.get(0))?;
        Ok(satirlar.collect::<rusqlite::Result<_>>()?)
    }

    /// Bütün satırlar (testler ve tanı).
    pub fn kuyruk(&self) -> Result<Vec<KuyrukSatiri>, CekirdekHatasi> {
        self.kuyruk_sorgusu("1", [])
    }

    pub fn kuyruk_yollandi_yaz(&self, sira: i64, yollandi: bool) -> Result<(), CekirdekHatasi> {
        self.baglanti.execute("UPDATE kuyruk SET yollandi = ?2 WHERE sira = ?1", params![sira, yollandi])?;
        Ok(())
    }

    /// Sonuçsuz deneme: sayı yazılır, satır yeniden "bekliyor" olur.
    pub fn kuyruk_deneme_yaz(&self, sira: i64, deneme: u32) -> Result<(), CekirdekHatasi> {
        self.baglanti.execute("UPDATE kuyruk SET deneme = ?2, yollandi = 0 WHERE sira = ?1", params![sira, deneme])?;
        Ok(())
    }

    /// Servis kabul etti ama `rev`'in `kayit`'i gelmedi: satır onaylandı haline geçer.
    pub fn kuyruk_onaylandi_yaz(&self, sira: i64, rev: i64) -> Result<(), CekirdekHatasi> {
        self.baglanti.execute("UPDATE kuyruk SET bekledigi_rev = ?2, yollandi = 0 WHERE sira = ?1", params![sira, rev])?;
        Ok(())
    }

    pub fn kuyruk_sil(&self, sira: i64) -> Result<(), CekirdekHatasi> {
        self.baglanti.execute("DELETE FROM kuyruk WHERE sira = ?1", [sira])?;
        Ok(())
    }

    /// Kaydın, sunucu kopyası `rev`'e ulaştığı için artık gereksiz onaylanmış satırları. Döner: silinen var mı.
    pub fn kaydin_onaylananlarini_sil(&self, kayit_id: &str, rev: i64) -> Result<bool, CekirdekHatasi> {
        let n = self.baglanti.execute(
            "DELETE FROM kuyruk WHERE kayit_id = ?1 AND bekledigi_rev IS NOT NULL AND bekledigi_rev <= ?2",
            params![kayit_id, rev],
        )?;
        Ok(n > 0)
    }

    /// Kaydın bütün satırlarını siler (aynı depo tam telafisinde satırlar yeniden dizilir: `motor/yerel.rs`).
    pub fn kaydin_kuyrugunu_sil(&self, kayit_id: &str) -> Result<(), CekirdekHatasi> {
        self.baglanti.execute("DELETE FROM kuyruk WHERE kayit_id = ?1", [kayit_id])?;
        Ok(())
    }

    /// Satırı aynı `islem_id`, deneme ve anla kuyruğun sonuna yeniden koyar (yeni `sira`, bekliyor hali).
    pub fn kuyruga_yeniden_ekle(&self, s: &KuyrukSatiri) -> Result<(), CekirdekHatasi> {
        self.baglanti.execute(
            "INSERT INTO kuyruk (islem_id, kayit_id, islem_json, deneme, olusturma_ms) VALUES (?1, ?2, ?3, ?4, ?5)",
            params![s.islem_id, s.kayit_id, s.islem_json, s.deneme, s.olusturma_ms],
        )?;
        Ok(())
    }

    /// Telafi bitti: bütün onaylanmış satırlar gereksizdir (sunucu kopyası onları kapsar). Döner: kayıtları.
    pub fn butun_onaylananlari_sil(&self) -> Result<Vec<String>, CekirdekHatasi> {
        let mut sorgu =
            self.baglanti.prepare("DELETE FROM kuyruk WHERE bekledigi_rev IS NOT NULL RETURNING kayit_id")?;
        let mut kayitlar: Vec<String> = sorgu.query_map([], |r| r.get(0))?.collect::<rusqlite::Result<_>>()?;
        kayitlar.sort();
        kayitlar.dedup();
        Ok(kayitlar)
    }

    /// Sonucu gelmemiş (onaylanmamış) satır sayısı.
    pub fn kuyruk_sayisi(&self) -> Result<i64, CekirdekHatasi> {
        Ok(self.baglanti.query_row("SELECT COUNT(*) FROM kuyruk WHERE bekledigi_rev IS NULL", [], |s| s.get(0))?)
    }

    pub fn ret_ekle(&self, r: &RetSatiri) -> Result<(), CekirdekHatasi> {
        self.baglanti.execute(
            "INSERT INTO ret_listesi (islem_id, kayit_id, islem_json, neden, ts_ms, govde_json, sira) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7)
             ON CONFLICT (islem_id) DO NOTHING",
            params![r.islem_id, r.kayit_id, r.islem_json, r.neden, r.ts_ms, r.govde_json, r.sira],
        )?;
        Ok(())
    }

    /// Ret listesi, eskiden yeniye.
    pub fn ret_listesi(&self) -> Result<Vec<RetSatiri>, CekirdekHatasi> {
        let mut sorgu = self.baglanti.prepare(
            "SELECT islem_id, kayit_id, islem_json, neden, ts_ms, govde_json, sira FROM ret_listesi ORDER BY ts_ms, sira, islem_id",
        )?;
        let satirlar = sorgu.query_map([], |r| {
            Ok(RetSatiri {
                islem_id: r.get(0)?,
                kayit_id: r.get(1)?,
                islem_json: r.get(2)?,
                neden: r.get(3)?,
                ts_ms: r.get(4)?,
                govde_json: r.get(5)?,
                sira: r.get(6)?,
            })
        })?;
        Ok(satirlar.collect::<rusqlite::Result<_>>()?)
    }

    /// Ret listesinin tek girdisi (`motor/kanal.rs` `ertelenen_geri_al`).
    pub fn ret_girdisi(&self, islem_id: &str) -> Result<Option<RetSatiri>, CekirdekHatasi> {
        Ok(self
            .baglanti
            .query_row(
                "SELECT islem_id, kayit_id, islem_json, neden, ts_ms, govde_json, sira FROM ret_listesi WHERE islem_id = ?1",
                [islem_id],
                |r| {
                    Ok(RetSatiri {
                        islem_id: r.get(0)?,
                        kayit_id: r.get(1)?,
                        islem_json: r.get(2)?,
                        neden: r.get(3)?,
                        ts_ms: r.get(4)?,
                        govde_json: r.get(5)?,
                        sira: r.get(6)?,
                    })
                },
            )
            .optional()?)
    }

    /// Döner: silindi mi. Girdinin "kayıt sonra değişti" işareti de silinir.
    pub fn ret_sil(&self, islem_id: &str) -> Result<bool, CekirdekHatasi> {
        let silindi = self.baglanti.execute("DELETE FROM ret_listesi WHERE islem_id = ?1", [islem_id])? > 0;
        let mut isaretler = self.ret_sonra_degisenler()?;
        if isaretler.remove(islem_id) {
            self.ret_isaretlerini_yaz(&isaretler)?;
        }
        Ok(silindi)
    }

    /// İçe aktarmada kaydı yedekten sonra değişmiş bulunan ret girdileri (`motor/aktarma.rs`
    /// `kayit_sonra_degisti_mi`; köprüde `RetGirdisi.kayit_sonra_degisti`). Göç açmamak için ayrı sütun yerine
    /// `meta`'da (`anahtar::RET_SONRA_DEGISEN`): `islem_id`'lerin sıralı JSON dizisi; `islem_json` olduğu gibi
    /// kalır (girdinin işlemi ve nedeni başka okuyucularındır). Okunamayan değer boş sayılır.
    pub fn ret_sonra_degisenler(&self) -> Result<BTreeSet<String>, CekirdekHatasi> {
        Ok(self
            .meta_oku(anahtar::RET_SONRA_DEGISEN)?
            .and_then(|m| serde_json::from_str::<BTreeSet<String>>(&m).ok())
            .unwrap_or_default())
    }

    /// Girdileri işaretler (`ret_sonra_degisenler`); listede olmayan kimlik yazılmaz.
    pub fn ret_sonra_degisti_isaretle(&self, idler: &[String]) -> Result<(), CekirdekHatasi> {
        if idler.is_empty() {
            return Ok(());
        }
        let listede: BTreeSet<String> = self.ret_islem_idleri()?.into_iter().collect();
        let mut isaretler = self.ret_sonra_degisenler()?;
        isaretler.retain(|i| listede.contains(i));
        isaretler.extend(idler.iter().filter(|i| listede.contains(*i)).cloned());
        self.ret_isaretlerini_yaz(&isaretler)
    }

    fn ret_isaretlerini_yaz(&self, isaretler: &BTreeSet<String>) -> Result<(), CekirdekHatasi> {
        let deger = (!isaretler.is_empty()).then(|| serde_json::to_string(isaretler).unwrap_or_default());
        self.meta_yaz(anahtar::RET_SONRA_DEGISEN, deger.as_deref())?;
        Ok(())
    }

    /// Ret listesindeki işlem kimlikleri (içe aktarma girdileri yinelemesin diye).
    pub fn ret_islem_idleri(&self) -> Result<Vec<String>, CekirdekHatasi> {
        let mut sorgu = self.baglanti.prepare("SELECT islem_id FROM ret_listesi")?;
        let satirlar = sorgu.query_map([], |r| r.get(0))?;
        Ok(satirlar.collect::<rusqlite::Result<_>>()?)
    }

    pub fn ret_sayisi(&self) -> Result<i64, CekirdekHatasi> {
        Ok(self.baglanti.query_row("SELECT COUNT(*) FROM ret_listesi", [], |s| s.get(0))?)
    }

    /// Yalnız testler: satırın işlemini bozar (bozuk kuyruk satırı senaryosu).
    #[cfg(test)]
    pub fn kuyruk_islemini_boz(&self, sira: i64, islem_json: &str) -> Result<(), CekirdekHatasi> {
        self.baglanti.execute("UPDATE kuyruk SET islem_json = ?2 WHERE sira = ?1", params![sira, islem_json])?;
        Ok(())
    }
}
