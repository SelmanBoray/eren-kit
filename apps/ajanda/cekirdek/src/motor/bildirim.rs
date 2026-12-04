//! Bildirim yolunun yazar tarafı (`docs/AJANDA.md` "Bildirim yolu"; saf kurallar `model::bildirim`).
//!
//! Bildirim eklemesi (`ekle`, `GirdiYolu::Bildirim`) emir değildir: doğan kayıt `elle_alanlar: []`, kaynak
//! `{yol: bildirim, tur_kokeni: sentetik, device_id, tekil_anahtar}` taşır (`iyimser::bildirim_dogumu`) ve taslak
//! doğmaz (tek istisna). Yerel kipte yazar telefondur: servisin denetimleri burada aynen yapılır, `ekle`'nin
//! tek girişinde (`Motor::ekle_v3`) kuyruktan ya da yerel yazardan önce:
//! - dar kalıp (`ajanda_bildirim_ihlalleri`): ilk ihlal `GecersizGirdi { alan: yol, neden }`;
//! - eş kuralı: aynı tekil anahtarlı (kapsam `bildirim`) görünen bir kayıt, hangi halde olursa olsun (açık,
//!   bitmiş, iptal, taslak, silinmiş), eklemeyi engeller: `GecersizGirdi { alan: "bildirim_esi", .. }`
//!   (servisin `tutarsiz_kayit` + `kural: bildirim_esi`'si). Hiçbir şey yazılmaz, kuyruğa girmez.
//!
//! Bağlı kipte aynı denetim görünen kopyayla önden yapılır (gereksiz gidiş-dönüş ve iyimser kaydın görünüp
//! kaybolması olmasın); son karar servisindir. Kuyruktaki bildirim eklemesi `bildirim_yolu`'nu konuşmayan
//! bağlantıya yollanmaz (`kanal.rs` `kuyruk_ilerlet`): ret listesine `gecersiz_islem` + `kural: bildirim_yolu`
//! ile düşer, gövdesi orada durur (uygulama onu öneri fişine çevirir).

use super::Motor;
use crate::hata::CekirdekHatasi;
use crate::kural::tekil::{EsDurumu, TekilKarari, ajanda_bildirim_tekil_anahtari, ajanda_tekil_karari};
use crate::model::bildirim::AJANDA_BILDIRIM_ES_KURALI;
use crate::model::{
    BildirimKipi, KayitGovdesi, KaynakYolu, TurKokeni, V3Alanlari, YazarKimligi, ajanda_bildirim_ihlalleri,
    ajanda_bildirim_kipi,
};

/// Bildirim yazarı (`tekil_karar`'ın emir olmayan kolu).
const BILDIRIM_YAZARI: YazarKimligi = YazarKimligi { yol: KaynakYolu::Bildirim, tur_kokeni: TurKokeni::Sentetik };

impl Motor {
    /// `ajandaBildirimKipi`: yerel kipte `Ekle`; bağlı kipte bilinen son `welcome.yetenekler` (yeniden başlatmada
    /// korunur) `bildirim_yolu` içeriyorsa `Ekle`, değilse ya da hiç `welcome` alınmadıysa `Fis`.
    pub(crate) fn bildirim_kipi(&self) -> Result<BildirimKipi, CekirdekHatasi> {
        if self.yerel_mi()? {
            return Ok(ajanda_bildirim_kipi(true, None));
        }
        let yetenekler = super::kanal::servis_yetenekleri(&self.depo)?;
        Ok(ajanda_bildirim_kipi(false, yetenekler.as_deref()))
    }

    /// Gövdenin (temizlenmiş) bildirim eşi var mı: aynı tekil anahtarlı görünen kayıt, her halde.
    pub(crate) fn bildirim_esi_var(&self, govde: &KayitGovdesi) -> Result<bool, CekirdekHatasi> {
        let anahtar = ajanda_bildirim_tekil_anahtari(govde.tur, &govde.baslik, govde.zaman.as_ref());
        let esler: Vec<EsDurumu> = self
            .depo
            .gorunen_tekil_esler(&anahtar)?
            .iter()
            .map(|k| EsDurumu { silindi: k.silindi, durum: k.durum, taslak: k.taslak })
            .collect();
        Ok(ajanda_tekil_karari(&esler, BILDIRIM_YAZARI) != TekilKarari::Ekle)
    }

    /// Bildirim eklemesinin yazar denetimleri (dar kalıp, sonra eş kuralı). `govde` temizlenmiş olmalı.
    pub(crate) fn bildirim_eklemesini_denetle(&self, govde: &KayitGovdesi, v3: &V3Alanlari) -> Result<(), CekirdekHatasi> {
        if let Some((alan, neden)) = ajanda_bildirim_ihlalleri(govde, v3).into_iter().next() {
            return Err(CekirdekHatasi::GecersizGirdi { alan: alan.into(), neden: neden.into() });
        }
        if self.bildirim_esi_var(govde)? {
            return Err(CekirdekHatasi::GecersizGirdi {
                alan: AJANDA_BILDIRIM_ES_KURALI.into(),
                neden: "aynı plan bildirimden daha önce eklenmiş (açık, bitmiş, iptal ya da silinmiş)".into(),
            });
        }
        Ok(())
    }
}
