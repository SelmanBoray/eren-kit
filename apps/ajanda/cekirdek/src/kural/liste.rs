//! Liste alanlarının (`ekler`, `baglantilar`) üç yönlü birleşimi (`ajanda-liste.ts` `ajandaListeBirlesimi`,
//! birebir; vektör `ajanda-liste-birlesimi.json` `birlesim` ve `korunan_alanlar`). Servis telefonun
//! `guncelle`'sinde bu alanları yerine koymaz, `temel_revizyon`'daki listeye göre birleştirir (yetenek
//! `liste_birlesimi`). Telefon bunu, servisin yazacağını önceden göstermek için kullanır (atılan değişikliğin
//! geri alınması, `motor/kanal.rs` `geri_alma_plani`): önizleme ve servis aynı kuralla hesaplar.
//!
//! Tabanın geçmişten kurulumu (`ajandaListeTabani`) burada yoktur: istemci kaydın geçmişini tutmaz (geçmiş
//! yalnız arayüz için sayfa sayfa iner); tabanı servis kurar, telefon yalnız `temel_revizyon`'u yollar.
//!
//! Yerel kipte (servis yok, tek yazar) liste değişikliği yine "yerine geç"tir (`kural::birlesim`): eşzamanlı
//! başka yazar olmadığı için birleşecek bir şey yoktur.

use crate::model::sinirlar::ajanda::{EK_ADET, KAYIT_BAGLANTI_ADET};
use crate::model::{AjandaBaglanti, AjandaEki};

/// Servisin `guncelle`'de liste alanlarını tabana göre birleştirdiğini söyleyen yetenek (`AJANDA_LISTE_YETENEGI`).
pub const AJANDA_LISTE_YETENEGI: &str = "liste_birlesimi";

/// Birleşimin bozabileceği kurallar (`AJANDA_LISTE_KURALLARI`): servis `tutarsiz_kayit` ile reddeder, v3'te
/// `islem_sonucu.kural` adı taşır.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ListeKurali {
    EkSiniri,
    BaglantiSiniri,
}

impl ListeKurali {
    pub const HEPSI: [ListeKurali; 2] = [ListeKurali::EkSiniri, ListeKurali::BaglantiSiniri];

    pub fn ad(self) -> &'static str {
        match self {
            ListeKurali::EkSiniri => "ek_siniri",
            ListeKurali::BaglantiSiniri => "baglanti_siniri",
        }
    }
}

/// Birleşen liste öğesi: anahtarı (`ek_id`, `url`), kapağı ve listenin sınırı.
pub trait ListeOgesi: Clone + PartialEq {
    /// Öğenin listedeki kimliği.
    fn anahtar(&self) -> &str;
    /// Öğe kapak mı (yalnız ekler).
    fn kapakli(&self) -> bool {
        false
    }
    /// Kapağı kaldırılmış hali.
    fn kapaksiz(&self) -> Self {
        self.clone()
    }
    /// Listenin en çok öğesi ve aşılınca bozulan kural.
    const SINIR: usize;
    const KURAL: ListeKurali;
}

impl ListeOgesi for AjandaEki {
    fn anahtar(&self) -> &str {
        &self.ek_id
    }
    fn kapakli(&self) -> bool {
        self.kapak
    }
    fn kapaksiz(&self) -> Self {
        AjandaEki { kapak: false, ..self.clone() }
    }
    const SINIR: usize = EK_ADET;
    const KURAL: ListeKurali = ListeKurali::EkSiniri;
}

impl ListeOgesi for AjandaBaglanti {
    fn anahtar(&self) -> &str {
        &self.url
    }
    const SINIR: usize = KAYIT_BAGLANTI_ADET;
    const KURAL: ListeKurali = ListeKurali::BaglantiSiniri;
}

/// Birleşimin sonucu (`AjandaListeBirlesimSonucu` `ok:true`).
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct ListeBirlesimi<T> {
    /// Birleşmiş liste; boşsa alan kalkar.
    pub liste: Vec<T>,
    /// Yalnız taban yokken: gelenin çıkardığı ama çıkarılmayan (korunan) öğelerin anahtarları, güncel sırada.
    pub bastirilan: Vec<String>,
    /// Kapak çakışmasında kapağı düşen öğelerin anahtarları (gelen kazanır).
    pub kapaksiz_kalan: Vec<String>,
}

/// Listedeki ilk eşleşen öğe.
fn bul<'a, T: ListeOgesi>(l: &'a [T], k: &str) -> Option<&'a T> {
    l.iter().find(|x| x.anahtar() == k)
}

/// Liste alanının üç yönlü birleşimi (`ajandaListeBirlesimi`). `taban`: kaydın `temel_revizyon`'daki listesi
/// (alan yoksa boş), `None`: taban kurulamadı ("yalnız ekle"). `gelen`: telefonun yolladığı liste (kaldırma
/// boş liste). `guncel`: servisteki liste (yoksa boş). Öğeler anahtarla eşleşir. Kurallar (her anahtar için):
/// 1. Ekleme birleşir: tabanda olmayıp gelende ya da güncelde olan öğe sonuçta durur (ikisi de eklediyse tek).
/// 2. Çıkarma: öğe ancak tabana göre onu çıkaran tarafça çıkar. Bir taraf çıkardı, öteki değiştirdiyse çıkarma
///    kazanır.
/// 3. Değer: iki tarafta da duran öğede gelen tabandan farklıysa gelenin değeri, değilse güncelin. İkisi de
///    farklı değiştirdiyse ya da aynı anahtarı farklı değerle eklediyse gelen kazanır.
/// 4. Kapak: sonuçta birden çok kapak kalırsa gelenin değerinden gelen kazanır, ötekiler `kapaksiz_kalan`.
/// 5. Sıra: güncel sıra, sonra gelenin yenileri gelendeki sırayla. Güncel tabana eşitse sonuç gelenin kendisi.
/// 6. Taban yok: taban güncel sayılır ama çıkarma uygulanmaz; gelenin çıkardığı her öğe kalır, `bastirilan`'a
///    girer. Hiçbir şey bastırılmadıysa sonuç gelendir (5'teki istisna).
/// 7. Sınır: sonuç `T::SINIR`'ı aşarsa `Err(T::KURAL)`.
pub fn ajanda_liste_birlesimi<T: ListeOgesi>(taban: Option<&[T]>, gelen: &[T], guncel: &[T]) -> Result<ListeBirlesimi<T>, ListeKurali> {
    let yalniz_ekle = taban.is_none();
    let t = taban.unwrap_or(guncel);
    let mut bastirilan = Vec::new();
    // (öğe, değeri gelenden mi): kapak kuralı için.
    let mut sonuc: Vec<(T, bool)> = Vec::new();
    for (i, c) in guncel.iter().enumerate() {
        let k = c.anahtar();
        // Yinelenen anahtar (geçerli listede olmaz) ilk yerinde sayılır.
        if guncel[..i].iter().any(|x| x.anahtar() == k) {
            continue;
        }
        let tt = bul(t, k);
        match (tt, bul(gelen, k)) {
            // Gelen tabana göre çıkardı.
            (Some(_), None) => {
                if yalniz_ekle {
                    bastirilan.push(k.to_string());
                    sonuc.push((c.clone(), false));
                }
            }
            // Yalnız güncel ekledi.
            (None, None) => sonuc.push((c.clone(), false)),
            (tt, Some(g)) => {
                let gelen_degistirdi = match tt {
                    None => g != c,
                    Some(tt) => g != tt,
                };
                sonuc.push(if gelen_degistirdi { (g.clone(), true) } else { (c.clone(), false) });
            }
        }
    }
    for (i, g) in gelen.iter().enumerate() {
        let k = g.anahtar();
        if gelen[..i].iter().any(|x| x.anahtar() == k) || bul(guncel, k).is_some() {
            continue;
        }
        // Güncelde yok: tabanda varsa güncel çıkarmıştır (çıkarma kazanır), yoksa gelen ekledi.
        if bul(t, k).is_some() {
            continue;
        }
        sonuc.push((g.clone(), true));
    }
    let mut kapaksiz_kalan = Vec::new();
    let liste: Vec<T> = if bastirilan.is_empty() && t == guncel {
        gelen.to_vec()
    } else {
        let kapaklar: Vec<usize> = (0..sonuc.len()).filter(|&i| sonuc[i].0.kapakli()).collect();
        if kapaklar.len() > 1 {
            // Gelen geçerli listedir (en çok bir kapak); güncel de: çakışan kapaklardan biri gelenden gelir.
            let kazanan = kapaklar.iter().copied().find(|&i| sonuc[i].1).unwrap_or(kapaklar[kapaklar.len() - 1]);
            for &i in &kapaklar {
                if i != kazanan {
                    sonuc[i].0 = sonuc[i].0.kapaksiz();
                    kapaksiz_kalan.push(sonuc[i].0.anahtar().to_string());
                }
            }
        }
        sonuc.into_iter().map(|(o, _)| o).collect()
    };
    if liste.len() > T::SINIR {
        return Err(T::KURAL);
    }
    Ok(ListeBirlesimi { liste, bastirilan, kapaksiz_kalan })
}

#[cfg(test)]
mod testler {
    use super::*;

    fn b(url: &str, baslik: Option<&str>) -> AjandaBaglanti {
        AjandaBaglanti { url: format!("https://ornek.example/{url}"), baslik: baslik.map(Into::into) }
    }

    /// Aynı tabandan iki eşzamanlı değişiklik hangi sırayla işlenirse işlensin aynı anahtar kümesini verir.
    #[test]
    fn eszamanli_iki_degisiklik_sirasindan_bagimsiz_kume() {
        let taban = vec![b("x", None), b("y", None)];
        let a = vec![b("x", None), b("a", None)]; // y çıkarır, a ekler
        let c = vec![b("y", None), b("x", None), b("c", None)]; // sıralar, c ekler
        let ac = ajanda_liste_birlesimi(Some(&taban), &c, &ajanda_liste_birlesimi(Some(&taban), &a, &taban).unwrap().liste).unwrap();
        let ca = ajanda_liste_birlesimi(Some(&taban), &a, &ajanda_liste_birlesimi(Some(&taban), &c, &taban).unwrap().liste).unwrap();
        let kume = |l: &[AjandaBaglanti]| {
            let mut k: Vec<String> = l.iter().map(|x| x.url.clone()).collect();
            k.sort();
            k
        };
        assert_eq!(kume(&ac.liste), kume(&ca.liste));
        assert_eq!(kume(&ac.liste), ["https://ornek.example/a", "https://ornek.example/c", "https://ornek.example/x"]);
    }

    #[test]
    fn sinir_ve_kural_adlari() {
        let l: Vec<AjandaBaglanti> = (0..=KAYIT_BAGLANTI_ADET).map(|i| b(&format!("u{i}"), None)).collect();
        assert_eq!(ajanda_liste_birlesimi(Some(&[]), &l, &[]), Err(ListeKurali::BaglantiSiniri));
        assert_eq!(ListeKurali::HEPSI.map(ListeKurali::ad), ["ek_siniri", "baglanti_siniri"]);
    }
}
