//! Bildirim yolu (`docs/AJANDA.md` "Bildirim yolu", `motor/bildirim.rs`): köprünün açık yüzeyi + sahte kabuklar.
//! Yerel kipte yazar telefondur: kayıt onaylı (taslaksız) ve alan izsiz doğar, kaynağı `bildirim`/`sentetik`'tir,
//! dar kalıp ve eş kuralı servisteki gibi uygulanır. Bağlı kipte yeteneği konuşmayan servise bildirim eklemesi
//! yollanmaz.

mod ortak;

use ajanda_cekirdek::CekirdekHatasi;
use ajanda_cekirdek::model::{
    AjandaAlani, BildirimKipi, GirdiYolu, Hatirlatma, KayitDurumu, KayitGovdesi, KayitTuru, KaynakYolu, KuyrukRetNedeni,
    Tekrar, TekrarSikligi, TurKokeni,
};
use ortak::*;

fn plan(baslik: &str, saat: &str) -> KayitGovdesi {
    let mut g = govde(baslik, Some(an("2026-11-26", saat)));
    g.aciklama = Some("Bildirimden eklendi · Mesajlar · Deniz · 14:05".into());
    g.hatirlatmalar = vec![Hatirlatma::Once { dk: 0 }, Hatirlatma::Once { dk: 60 }];
    g
}

fn alan_hatasi(r: Result<String, CekirdekHatasi>) -> String {
    match r {
        Err(CekirdekHatasi::GecersizGirdi { alan, .. }) => alan,
        r => panic!("GecersizGirdi beklenirdi: {r:?}"),
    }
}

fn kayit_sayisi(h: &Hat) -> usize {
    ajanda_cekirdek::depo::Depo::ac(&h.yol).unwrap().gorunen_sayisi().unwrap() as usize
}

#[test]
fn yerel_kipte_onayli_alan_izsiz_dogar_hatirlatmalari_kurulur() {
    let h = Hat::yeni("bildirim-dogum");
    assert_eq!(h.c.bildirim_kipi().unwrap(), BildirimKipi::Ekle, "yerel kipte yazar telefondur");
    let id = h.c.ekle(plan("Deniz ile yemek", "20:00"), GirdiYolu::Bildirim).unwrap();
    let g = h.c.kayit(id.clone()).unwrap().unwrap();
    let k = g.kayit;
    assert!(!g.bekleyen && !k.taslak, "taslak doğmaz (tek istisna)");
    assert!(k.elle_alanlar.is_empty(), "emir değildir: alan izi yok");
    assert_eq!((k.kaynak.yol, k.kaynak.tur_kokeni), (KaynakYolu::Bildirim, TurKokeni::Sentetik));
    assert!(k.kaynak.device_id.is_some() && k.kaynak.tekil_anahtar.as_deref().is_some_and(|a| a.starts_with("t1:")));
    assert!(k.kaynak.sohbet_id.is_none() && k.kaynak.oturum_id.is_none() && k.kaynak.alinti.is_none());
    assert_eq!(k.hatirlatmalar.len(), 2);
    assert_eq!(h.alarm.kurulular().len(), 2, "iki önce hatırlatması kurulur: {:?}", h.alarm.kurulular());
    assert!(h.alarm.kurulular().iter().all(|(k, _)| k == &id));
}

#[test]
fn dar_kalip_disi_govde_yazilmaz() {
    let h = Hat::yeni("bildirim-kalip");
    let durum = |f: &dyn Fn(&mut KayitGovdesi)| {
        let mut g = plan("Deniz ile yemek", "20:00");
        f(&mut g);
        alan_hatasi(h.c.ekle(g, GirdiYolu::Bildirim))
    };
    assert_eq!(durum(&|g| g.tur = KayitTuru::Gorev), "tur");
    assert_eq!(durum(&|g| g.baslik = "a".repeat(121)), "baslik");
    assert_eq!(durum(&|g| g.zaman = None), "zaman");
    assert_eq!(durum(&|g| g.hatirlatmalar = vec![Hatirlatma::Once { dk: 0 }; 4]), "hatirlatmalar");
    assert_eq!(durum(&|g| g.aciklama = Some("Yarın beni ara".into())), "aciklama");
    assert_eq!(
        durum(&|g| g.tekrar = Some(Tekrar { siklik: TekrarSikligi::Haftalik, aralik: 1, gunler: None, bitis_tarihi: None, adet: None })),
        "tekrar"
    );
    assert_eq!(kayit_sayisi(&h), 0, "hiçbir şey yazılmadı");
    assert!(h.alarm.kurulular().is_empty());
    // Aynı gövde elle yolundan dar kalıba girmez.
    let mut g = plan("Deniz ile yemek", "20:00");
    g.tur = KayitTuru::Gorev;
    h.c.ekle(g, GirdiYolu::Elle).unwrap();
}

#[test]
fn es_her_halde_eklemeyi_engeller_tekrar_ayni_sonucu_alir() {
    let h = Hat::yeni("bildirim-es");
    type Hal<'a> = (&'a str, &'a dyn Fn(&str));
    let halleri: [Hal; 4] = [
        ("açık", &|_| {}),
        ("bitmiş", &|id| h.c.durum_degistir(id.into(), KayitDurumu::Tamam, None).unwrap()),
        ("iptal", &|id| h.c.durum_degistir(id.into(), KayitDurumu::Iptal, None).unwrap()),
        ("silinmiş (geri alınmış)", &|id| h.c.sil(id.into()).unwrap()),
    ];
    for (i, (hal, yap)) in halleri.iter().enumerate() {
        let saat = format!("1{i}:00");
        let id = h.c.ekle(plan("Deniz ile yemek", &saat), GirdiYolu::Bildirim).unwrap();
        yap(&id);
        assert!(h.c.bildirim_esi_var(plan("Deniz ile yemek", &saat)).unwrap(), "{hal}");
        let once = kayit_sayisi(&h);
        assert_eq!(alan_hatasi(h.c.ekle(plan("Deniz ile yemek", &saat), GirdiYolu::Bildirim)), "bildirim_esi", "{hal}");
        // Tekrar (aynı plan yeniden tanındı): aynı sonuç, yine hiçbir şey yazılmaz.
        assert_eq!(alan_hatasi(h.c.ekle(plan("Deniz ile yemek", &saat), GirdiYolu::Bildirim)), "bildirim_esi", "{hal}");
        assert_eq!(kayit_sayisi(&h), once, "{hal}");
    }
    // Başka zaman başka plandır; elle eklenmiş kaydın tekil anahtarı yoktur, bildirimi engellemez.
    assert!(!h.c.bildirim_esi_var(plan("Deniz ile yemek", "21:30")).unwrap());
    h.c.ekle(plan("Kahve", "09:00"), GirdiYolu::Elle).unwrap();
    h.c.ekle(plan("Kahve", "09:00"), GirdiYolu::Bildirim).unwrap();
}

#[test]
fn kullanicinin_duzeltmesi_alan_izi_olur_koken_ve_es_kurali_kalir() {
    let h = Hat::yeni("bildirim-elle");
    let id = h.c.ekle(plan("Deniz ile yemek", "20:00"), GirdiYolu::Bildirim).unwrap();
    let mut g = plan("Deniz ile akşam yemeği", "20:00");
    g.hatirlatmalar = vec![Hatirlatma::Once { dk: 30 }];
    h.c.duzenle(id.clone(), None, g).unwrap();
    let k = h.c.kayit(id.clone()).unwrap().unwrap().kayit;
    assert_eq!(k.elle_alanlar, vec![AjandaAlani::Baslik, AjandaAlani::Hatirlatmalar], "düzeltme alan izi olur");
    assert_eq!((k.kaynak.yol, k.kaynak.tur_kokeni), (KaynakYolu::Bildirim, TurKokeni::Sentetik), "köken değişmez");
    assert_eq!(k.baslik, "Deniz ile akşam yemeği");
    // Doğuran plan yeniden tanınırsa eş kuralı (kaynağın anahtarı) onu yine engeller; kullanıcının alanı korunur.
    assert_eq!(alan_hatasi(h.c.ekle(plan("Deniz ile yemek", "20:00"), GirdiYolu::Bildirim)), "bildirim_esi");
    assert_eq!(h.c.kayit(id).unwrap().unwrap().kayit.baslik, "Deniz ile akşam yemeği");
}

#[test]
fn bagli_kipte_yeteneksiz_servise_bildirim_eklemesi_yollanmaz() {
    let mut h = Hat::yeni("bildirim-bagli");
    h.eslestir();
    h.baglan();
    h.pompala();
    // Sahte servis bugünkü gibi yalnız `liste_birlesimi` sunar: kip fiştir.
    assert_eq!(h.pc.hello_yetenekleri.last().cloned().flatten(), Some(vec!["bildirim_yolu".into(), "liste_birlesimi".into()]));
    assert_eq!(h.c.bildirim_kipi().unwrap(), BildirimKipi::Fis);
    // Yine de eklenirse (eski kuyruk, bozuk çağrı) yollanmaz: gövdesiyle ret listesine `kural: bildirim_yolu`.
    let id = h.c.ekle(plan("Deniz ile yemek", "20:00"), GirdiYolu::Bildirim).unwrap();
    h.pompala();
    assert_eq!(h.c.baglanti_durumu().unwrap().kuyrukta, 0, "kuyrukta kalmadı, servise de gitmedi");
    let ret = h.c.ret_listesi().unwrap();
    assert_eq!(ret.len(), 1);
    assert_eq!((ret[0].kayit_id.as_str(), ret[0].neden), (id.as_str(), KuyrukRetNedeni::GecersizIslem));
    assert!(format!("{:?}", ret[0]).contains("bildirim_yolu"), "{:?}", ret[0]);
    assert_eq!(ret[0].govde.as_ref().map(|g| g.baslik.as_str()), Some("Deniz ile yemek"));
    assert!(h.c.kayit(id).unwrap().is_none(), "iyimser kayıt geri alındı");

    // Yeteneği sunan servis: kip ekle, kayıt servise bildirim kökeniyle gider.
    h.kopar();
    h.pc.sunulan_yetenekler = vec!["bildirim_yolu".into(), "liste_birlesimi".into()];
    h.baglan();
    h.pompala();
    assert_eq!(h.c.bildirim_kipi().unwrap(), BildirimKipi::Ekle);
    let id = h.c.ekle(plan("Deniz ile kahve", "10:00"), GirdiYolu::Bildirim).unwrap();
    h.pompala();
    let k = h.c.kayit(id).unwrap().expect("kayıt").kayit;
    assert_eq!((k.kaynak.yol, k.taslak), (KaynakYolu::Bildirim, false));
}
