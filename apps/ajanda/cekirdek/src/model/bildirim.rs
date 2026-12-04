//! Bildirim yolu (`ajanda-bildirim.ts`; `docs/AJANDA.md` "Bildirim yolu"): telefonun bir mesaj bildiriminde
//! tanıdığı kesin planı kendiliğinden ve onaylı eklediği köken (`KaynakYolu::Bildirim`). İnsan yolu değildir
//! (`kullanici_emri_mi` yanlış: alan izi bırakmaz, kullanıcının alanına dokunamaz, aynı tekil anahtarlı hiçbir
//! eşi yeniden doğuramaz); tek istisnası taslak doğmamasıdır. Bu modül saf kuralları ve sabitleri taşır;
//! yazar tarafı (yerel kip ve iyimser uygulama) `motor`'dadır. Vektör: `ajanda-bildirim.json`.

use super::alan::V3Alanlari;
use super::cerceve::AjandaAsagi;
use super::islem::KayitGovdesi;
use super::json::sabit_liste;
use super::kayit::{AjandaKaynagi, AjandaYazar, KayitTuru, KaynakYolu, TurKokeni};
use super::zaman::{AjandaZamani, Hatirlatma};

/// Yetenek adı (`AJANDA_BILDIRIM_YETENEGI`): `hello`'da istenir, `welcome.yetenekler` kesişimindeyse bağlı
/// kipte bildirim eklemesi servise gider.
pub const AJANDA_BILDIRIM_YETENEGI: &str = "bildirim_yolu";

/// Dar kalıbın sınırları (`AJANDA_BILDIRIM_SINIRLARI`; uzunluklar UTF-16 birimi).
pub mod sinirlar {
    pub const BASLIK: usize = 120;
    pub const ACIKLAMA: usize = 200;
    pub const IFADE: usize = 40;
    pub const HATIRLATMA_ADET: usize = 3;
}

/// Açıklamanın zorunlu öneki (`AJANDA_BILDIRIM_ACIKLAMA_ONEKI`).
pub const AJANDA_BILDIRIM_ACIKLAMA_ONEKI: &str = "Bildirimden eklendi · ";
/// Tekil anahtar kapsamı (`AJANDA_BILDIRIM_TEKIL_KAPSAMI`): bütün cihazların bildirim eklemeleri tek kapsam.
pub const AJANDA_BILDIRIM_TEKIL_KAPSAMI: &str = "bildirim";
/// Eşi olan eklemenin ret kuralı (`AJANDA_BILDIRIM_ES_KURALI`; `islem_sonucu.kural`).
pub const AJANDA_BILDIRIM_ES_KURALI: &str = "bildirim_esi";
/// Yeteneksiz bağlantıya uyarlamada `oturum_id` işareti (`AJANDA_BILDIRIM_ESKI_OTURUMU`).
pub const AJANDA_BILDIRIM_ESKI_OTURUMU: &str = "bildirim";

sabit_liste! {
    /// `ajandaBildirimKipi`'nin sonucu: kesin plan onaylı kayıt olarak eklenir (`Ekle`) ya da kullanıcıya öneri
    /// fişi olarak sunulur (`Fis`; kayıt doğmaz).
    BildirimKipi { Ekle = "ekle", Fis = "fis" }
}

/// `ajandaBildirimKipi`: yerel kipte hep `Ekle` (yazar telefondur). Bağlı kipte yalnız son `welcome.yetenekler`
/// `bildirim_yolu` içeriyorsa `Ekle`; yetenek yoksa (eski servis, v2) ya da hiç `welcome` alınmadıysa (`None`) `Fis`.
pub fn ajanda_bildirim_kipi(yerel: bool, yetenekler: Option<&[String]>) -> BildirimKipi {
    if yerel || yetenekler.is_some_and(|l| l.iter().any(|y| y == AJANDA_BILDIRIM_YETENEGI)) {
        BildirimKipi::Ekle
    } else {
        BildirimKipi::Fis
    }
}

fn utf16(s: &str) -> usize {
    s.encode_utf16().count()
}

/// `ajandaBildirimIhlalleri`: bildirim eklemesinin dar kalıbını bozan alanlar (`(yol, neden)`), sabit sırada: tür,
/// başlık, zaman, hatırlatmalar, açıklama, yasak alanlar (`tekrar` ve bütün v3 alanları). Boş liste geçerlidir.
pub fn ajanda_bildirim_ihlalleri(g: &KayitGovdesi, v3: &V3Alanlari) -> Vec<(&'static str, &'static str)> {
    let mut l = Vec::new();
    if g.tur != KayitTuru::Randevu {
        l.push(("tur", "bildirim kaydı randevudur"));
    }
    if utf16(&g.baslik) > sinirlar::BASLIK {
        l.push(("baslik", "bildirim başlığı çok uzun"));
    }
    match &g.zaman {
        None => l.push(("zaman", "bildirim kaydı zamanlıdır")),
        Some(AjandaZamani::An { ifade, .. }) => {
            if ifade.as_deref().is_some_and(|i| utf16(i) > sinirlar::IFADE) {
                l.push(("zaman.ifade", "bildirim zaman ifadesi çok uzun"));
            }
        }
        Some(_) => l.push(("zaman", "bildirim kaydının zamanı an'dır")),
    }
    if g.hatirlatmalar.len() > sinirlar::HATIRLATMA_ADET {
        l.push(("hatirlatmalar", "bildirim hatırlatması çok"));
    } else if g.hatirlatmalar.iter().any(|h| !matches!(h, Hatirlatma::Once { .. })) {
        l.push(("hatirlatmalar", "bildirim hatırlatması yalnız önce"));
    }
    if let Some(a) = &g.aciklama
        && (!a.starts_with(AJANDA_BILDIRIM_ACIKLAMA_ONEKI)
            || a.contains(['\t', '\n', '\r'])
            || utf16(a) > sinirlar::ACIKLAMA)
    {
        l.push(("aciklama", "bildirim açıklaması şablon dışı"));
    }
    let yasak = [
        ("tekrar", g.tekrar.is_some()),
        ("simge", v3.simge.is_some()),
        ("bolge", v3.bolge.is_some()),
        ("bolge_konumu", v3.bolge_konumu.is_some()),
        ("varis", v3.varis.is_some()),
        ("baglantilar", !v3.baglantilar.is_empty()),
        ("ekler", !v3.ekler.is_empty()),
    ];
    l.extend(yasak.into_iter().filter(|(_, var)| *var).map(|(a, _)| (a, "bildirim yolunda yasak alan")));
    l
}

/// `ajandaAsagiYetenege`: bağlantı `bildirim_yolu`'nu konuşmadıysa `bildirim` kökeni eski bir köke çevrilir: kaydın
/// kaynağı `{yol: arka_plan, tur_kokeni: sentetik, oturum_id: "bildirim"[, tekil_anahtar]}`, geçmiş yazarı
/// `{yol: arka_plan, tur_kokeni: sentetik, oturum_id: "bildirim"}` (`device_id` düşer). Öteki hallerde kimlik.
/// Servis kuralıdır; uygulamada vektör eşliği ve sahte servis içindir.
pub fn ajanda_asagi_yetenege(m: &AjandaAsagi, yetenekler: &[String]) -> AjandaAsagi {
    if yetenekler.iter().any(|y| y == AJANDA_BILDIRIM_YETENEGI) {
        return m.clone();
    }
    let eski = || AjandaYazar {
        yol: KaynakYolu::ArkaPlan,
        tur_kokeni: TurKokeni::Sentetik,
        device_id: None,
        sohbet_id: None,
        oturum_id: Some(AJANDA_BILDIRIM_ESKI_OTURUMU.to_string()),
    };
    let mut m = m.clone();
    match &mut m {
        AjandaAsagi::Kayit { kayit } if kayit.kaynak.yol == KaynakYolu::Bildirim => {
            kayit.kaynak = AjandaKaynagi {
                yol: KaynakYolu::ArkaPlan,
                tur_kokeni: TurKokeni::Sentetik,
                sohbet_id: None,
                oturum_id: Some(AJANDA_BILDIRIM_ESKI_OTURUMU.to_string()),
                kaynak_msg_id: None,
                device_id: None,
                alinti: None,
                tekil_anahtar: kayit.kaynak.tekil_anahtar.take(),
            };
        }
        AjandaAsagi::Gecmis { girdiler, .. } => {
            for g in girdiler.iter_mut().filter(|g| g.yazar.yol == KaynakYolu::Bildirim) {
                g.yazar = eski();
            }
        }
        _ => {}
    }
    m
}

#[cfg(test)]
mod testler {
    use super::*;

    #[test]
    fn kip_yerelde_hep_ekle_bagli_kipte_yetenekle() {
        assert_eq!(ajanda_bildirim_kipi(true, None), BildirimKipi::Ekle);
        assert_eq!(ajanda_bildirim_kipi(false, None), BildirimKipi::Fis);
        assert_eq!(ajanda_bildirim_kipi(false, Some(&["liste_birlesimi".to_string()])), BildirimKipi::Fis);
        assert_eq!(ajanda_bildirim_kipi(false, Some(&[AJANDA_BILDIRIM_YETENEGI.to_string()])), BildirimKipi::Ekle);
    }
}
