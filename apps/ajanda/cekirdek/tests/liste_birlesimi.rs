//! L1 dilim 4 (Rust): servisin liste birleşimine uyum uçtan uca (köprü + sahte kabuklar + sahte PC, `ortak`).
//!
//! - Kuyruğa giren `guncelle`'nin `temel_revizyon`'u kullanıcının düzenlediği sunucu revizyonudur (iyimser
//!   değil): kuyrukta art arda iki işlemin temeli aynıdır (servis ikincinin tabanına birincisini kendisi işler).
//! - Atılan değişikliğin geri alınması birleşmiş listeyi kaydın sunucu revizyonuyla yollar; önizleme servisin
//!   kuralıyla (`kural::liste`) hesaplanır, servis aynı kuralla yeniden birleştirdiğinde sonuç değişmez.
//! - Kapı: servis `liste_birlesimi`'ni sunmuyorsa bağlı kipte liste değişikliği kapalıdır (ertelenmez); tekil
//!   alan ve yerel kip etkilenmez. İstemci `hello`'da yeteneği ister.
//! - `islem_sonucu.kural` ret listesine geçer (bilinmeyen ad da olduğu gibi); `korunan_alanlar`'daki liste alanı
//!   kayıt görünümünde "çıkarma uygulanmadı" işaretidir, kayıt yeniden değişince kalkar.

mod ortak;

use ajanda_cekirdek::depo::Depo;
use ajanda_cekirdek::hata::CekirdekHatasi;
use ajanda_cekirdek::kopru::tipler::{CalismaKipi, DuzenlemeTemeli, KayitGorunumu};
use ajanda_cekirdek::kural::liste::ajanda_liste_birlesimi;
use ajanda_cekirdek::model::{
    AjandaDegisiklik, AjandaEki, AjandaIslem, AjandaKaydi, Alan, GirdiYolu, KayitGovdesi, KuyrukRetNedeni, V3Degisikligi,
};
use ortak::*;

fn depo(h: &Hat) -> Depo {
    Depo::ac(&h.yol).unwrap()
}

fn gorunum(h: &Hat, id: &str) -> KayitGorunumu {
    h.c.kayit(id.into()).unwrap().expect("kayıt")
}

fn kayit(h: &Hat, id: &str) -> AjandaKaydi {
    gorunum(h, id).kayit
}

/// Kuyruğa doğrudan satır (liste değişikliğini bugün Kotlin formu üretemez).
fn kuyruga_yaz(h: &Hat, islem_id: &str, islem: &AjandaIslem) {
    rusqlite::Connection::open(&h.yol)
        .unwrap()
        .execute(
            "INSERT INTO kuyruk (islem_id, kayit_id, islem_json, olusturma_ms) VALUES (?1, ?2, ?3, ?4)",
            rusqlite::params![islem_id, islem.kayit_id(), islem.json().to_string(), SIMDI],
        )
        .unwrap();
}

/// Kuyruktaki işlemlerin JSON'u, sırayla.
fn kuyruk_json(h: &Hat) -> Vec<serde_json::Value> {
    depo(h).kuyruk().unwrap().iter().map(|s| serde_json::from_str(&s.islem_json).unwrap()).collect()
}

fn ek(i: u32) -> AjandaEki {
    AjandaEki {
        ek_id: format!("ek_{i:02}"),
        mime: "image/jpeg".into(),
        bayt: 1_000,
        genislik: None,
        yukseklik: None,
        ozet: format!("{i:064x}"),
        kapak: false,
        olusturma_ms: SIMDI,
    }
}

fn ekler(l: Vec<AjandaEki>) -> V3Degisikligi {
    V3Degisikligi { ekler: Alan::Deger(l), ..Default::default() }
}

fn yalniz_v3(kayit_id: &str, temel_revizyon: i64, v3: V3Degisikligi) -> AjandaIslem {
    AjandaIslem::Guncelle { kayit_id: kayit_id.into(), temel_revizyon, degisiklik: AjandaDegisiklik { v3, ..Default::default() } }
}

/// v3'te eşleşip bir kayıt ekler; döner: kaydın kimliği.
fn kurulum(h: &mut Hat) -> String {
    h.eslestir();
    let a = h.c.ekle(govde("A", None), GirdiYolu::Elle).unwrap();
    h.pompala();
    assert!(h.pc.d.kayitlar.contains_key(&a));
    a
}

/// v2 serviste `i_v3` (yalnız liste değişikliği) ertelenir ve atılır; servis güncellenir, v3'te eşitlenilir.
fn atilip_v3e_gecilen(h: &mut Hat, v3: V3Degisikligi) -> String {
    let a = kurulum(h);
    h.kopar();
    h.pc.surum_kumesi(&[2]);
    kuyruga_yaz(h, "i_v3", &yalniz_v3(&a, 1, v3));
    h.sureci_oldur_ve_ac();
    h.baglan();
    h.baglan();
    assert!(h.canli_mi());
    assert_eq!(h.c.ertelenenleri_at(None).unwrap(), 1);
    h.kopar();
    h.pc.surum_kumesi(&[2, 3]);
    h.zaman.ilerlet(SAAT);
    h.baglan();
    assert!(h.canli_mi());
    assert_eq!(h.pc.acilislar.last(), Some(&("hello", 3)));
    a
}

/// Madde 3: kullanıcının art arda iki düzenlemesi (bağlantı yokken kuyrukta bekler) aynı sunucu revizyonunu
/// temel alır; iyimser uygulama görünen kaydın revizyonunu ilerletmez. Form temelli düzenleme de formun açıldığı
/// görünen revizyonu taşır. Servis ikincinin tabanına birincisini (aynı cihazın elle satırı) kendisi işler.
#[test]
fn kuyruktaki_ardisik_guncellemelerin_temeli_ayni_sunucu_revizyonu() {
    let mut h = Hat::yeni("liste-temel-revizyon");
    let a = kurulum(&mut h);
    // PC kaydı bir kez daha değiştirir: sunucu revizyonu doğum revizyonundan büyük olsun.
    let k = h.pc.disaridan_degistir(&a, |k| k.baslik = "A (PC)".into());
    h.pc_degisti(k);
    let r = h.pc.d.kayitlar[&a].revizyon;
    assert!(r > 1);
    assert_eq!(kayit(&h, &a).revizyon, r);
    h.kopar();

    h.c.duzenle(a.clone(), None, govde("A2", None)).unwrap();
    assert_eq!(kayit(&h, &a).revizyon, r, "iyimser uygulama revizyonu ilerletmez");
    let form = gorunum(&h, &a).kayit;
    let temel = DuzenlemeTemeli {
        revizyon: form.revizyon,
        govde: KayitGovdesi {
            tur: form.tur,
            baslik: form.baslik.clone(),
            aciklama: form.aciklama.clone(),
            zaman: form.zaman.clone(),
            hatirlatmalar: form.hatirlatmalar.clone(),
            tekrar: form.tekrar.clone(),
        },
    };
    h.c.duzenle(a.clone(), Some(temel), govde("A3", None)).unwrap();
    let kuyruk = kuyruk_json(&h);
    assert_eq!(kuyruk.len(), 2, "{kuyruk:?}");
    for i in &kuyruk {
        assert_eq!(i["islem"], "guncelle");
        assert_eq!(i["temel_revizyon"], r, "temel kullanıcının gördüğü sunucu revizyonu: {i}");
    }
    h.baglan();
    assert_eq!(h.pc.d.kayitlar[&a].baslik, "A3");
    assert!(depo(&h).kuyruk().unwrap().is_empty());
}

/// Madde 2: geri alma birleşmiş listeyi (önizlemenin kendisi) kaydın sunucu revizyonuyla yollar. Servis bunu aynı
/// kuralla tabana (o revizyondaki liste) göre birleştirince sonuç önizlemedir; arada PC'de eklenen öğe de korunur.
#[test]
fn geri_alma_birlesmis_listeyi_sunucu_revizyonuyla_yollar() {
    let mut h = Hat::yeni("liste-geri-alma-gonderimi");
    let a = atilip_v3e_gecilen(&mut h, ekler(vec![ek(1)]));
    let k = h.pc.disaridan_degistir(&a, |k| k.v3.ekler = vec![ek(2)]);
    h.pc_degisti(k);
    let r = h.pc.d.kayitlar[&a].revizyon;

    let on = h.c.ertelenen_geri_al_denetimli("i_v3".into(), false).unwrap();
    // Önizleme uygulandı mı (çakışma yok); PC yanıtlamasın ki gönderilen satır kuyrukta görünsün.
    assert!(on.uygulandi && on.cakisan.is_empty() && on.birlesen == ["ekler"], "{on:?}");
    h.pc.islem_yut = 1;
    let kuyruk = kuyruk_json(&h);
    assert_eq!(kuyruk.len(), 1, "{kuyruk:?}");
    assert_eq!(kuyruk[0]["temel_revizyon"], r, "taban kaydın şimdiki sunucu revizyonu");
    let giden: Vec<AjandaEki> = kuyruk[0]["degisiklik"]["ekler"].as_array().unwrap().iter().map(|e| AjandaEki::oku(e, "").unwrap()).collect();
    assert_eq!(giden, vec![ek(2), ek(1)], "önizlemenin listesi: PC'nin eklediği kaldı, atılan arkaya girdi");
    assert_eq!(kayit(&h, &a).v3.ekler, giden);
    // Servisin birleşimi: taban o revizyondaki liste ([2]); güncel değişmediyse sonuç gidenin kendisi, PC arada
    // 3'ü eklediyse o da kalır.
    let taban = [ek(2)];
    assert_eq!(ajanda_liste_birlesimi(Some(&taban), &giden, &taban).unwrap().liste, giden);
    assert_eq!(ajanda_liste_birlesimi(Some(&taban), &giden, &[ek(2), ek(3)]).unwrap().liste, vec![ek(2), ek(3), ek(1)]);
}

/// Madde 6: servis `liste_birlesimi`'ni sunmuyorsa (kesişimde yok) bağlı kipte liste değişikliğinin geri alınması
/// açık nedenle reddedilir, kuyruğa girmez, ertelenmez, girdi kalır. Tekil alan değişikliği etkilenmez. Yerel kipte
/// kısıt yoktur. İstemci `hello`'da yeteneği ister; sunulunca `baglanti_yetenekleri`'nde görünür.
#[test]
fn liste_birlesimi_sunulmazsa_liste_degisikligi_kapali() {
    let mut h = Hat::yeni("liste-kapi");
    h.pc.sunulan_yetenekler = vec![];
    let a = atilip_v3e_gecilen(&mut h, ekler(vec![ek(1)]));
    assert_eq!(h.pc.hello_yetenekleri.last(), Some(&Some(vec!["liste_birlesimi".to_string()])), "istemci ister");
    assert!(h.c.baglanti_yetenekleri().unwrap().yetenekler.is_empty());
    for s in [
        h.c.ertelenen_geri_al("i_v3".into()).map(|_| ()),
        h.c.ertelenen_geri_al_denetimli("i_v3".into(), false).map(|_| ()),
    ] {
        match s {
            Err(CekirdekHatasi::GecersizDurum { mesaj }) => assert!(mesaj.contains("liste_birlesimi"), "{mesaj}"),
            s => panic!("{s:?}"),
        }
    }
    h.pompala();
    assert!(depo(&h).kuyruk().unwrap().is_empty(), "kuyruğa girmedi");
    assert_eq!(h.c.ret_listesi().unwrap().len(), 1, "girdi kaldı");
    assert!(h.pc.d.kayitlar[&a].v3.ekler.is_empty());

    // Yerel kipte kısıt yok.
    h.c.baglantiyi_kopar().unwrap();
    h.pompala();
    assert_eq!(h.c.kip().unwrap(), CalismaKipi::Yerel);
    assert!(h.c.ertelenen_geri_al("i_v3".into()).unwrap());
    assert_eq!(kayit(&h, &a).v3.ekler, vec![ek(1)]);

    // Tekil alan: kapı yok.
    let mut h = Hat::yeni("liste-kapi-tekil");
    h.pc.sunulan_yetenekler = vec![];
    let a = atilip_v3e_gecilen(&mut h, V3Degisikligi { simge: Alan::Deger("ev".into()), ..Default::default() });
    assert!(h.c.ertelenen_geri_al("i_v3".into()).unwrap());
    h.pompala();
    assert_eq!(h.pc.d.kayitlar[&a].v3.simge.as_deref(), Some("ev"));

    // Sunulunca açık.
    let mut h = Hat::yeni("liste-kapi-acik");
    let a = atilip_v3e_gecilen(&mut h, ekler(vec![ek(1)]));
    assert_eq!(h.c.baglanti_yetenekleri().unwrap().yetenekler, ["liste_birlesimi"]);
    assert!(h.c.ertelenen_geri_al("i_v3".into()).unwrap());
    h.pompala();
    assert_eq!(h.pc.d.kayitlar[&a].v3.ekler, vec![ek(1)]);
}

/// Madde 4: servisin kalıcı reddinin kuralı (v3 `islem_sonucu.kural`) ret listesine geçer; bilinmeyen ad da olduğu
/// gibi gelir (arayüz bilinmeyende genel metne düşer). Kuralsız rette `None`.
#[test]
fn servisin_ret_kurali_ret_listesinde() {
    for (ad, kural) in [("liste-kural-ek", Some("ek_siniri")), ("liste-kural-bilinmeyen", Some("gelecekte_bir_kural2")), ("liste-kuralsiz", None)] {
        let mut h = Hat::yeni(ad);
        let a = kurulum(&mut h);
        let r = h.pc.d.kayitlar[&a].revizyon;
        h.kopar();
        match kural {
            Some(k) => h.pc.liste_reddi = Some(k.into()),
            None => {
                h.pc.gecersiz.insert(a.clone());
            }
        }
        kuyruga_yaz(&h, "i_liste", &yalniz_v3(&a, r, ekler(vec![ek(1)])));
        h.sureci_oldur_ve_ac();
        h.baglan();
        let ret = h.c.ret_listesi().unwrap();
        assert_eq!(ret.len(), 1, "{ret:?}");
        assert_eq!(ret[0].kural.as_deref(), kural, "{ad}");
        let neden = if kural.is_some() { KuyrukRetNedeni::TutarsizKayit } else { KuyrukRetNedeni::GecersizIslem };
        assert_eq!(ret[0].neden, neden);
        assert!(ret[0].v3_degisikligi.is_some(), "işlem metni kuralla da okunur");
        assert!(kayit(&h, &a).v3.ekler.is_empty(), "iyimser hal geri alındı");
    }
}

/// Madde 5: servis liste tabanını kuramayıp "yalnız ekle" yaptıysa (`korunan_alanlar`'da liste alanı) kayıt
/// görünümü "çıkarma uygulanmadı" der; kalıcıdır (süreç ölse de), kayıt yeniden değişince kalkar. Listesi
/// korunmayan sonraki başarılı sonuç işareti siler.
#[test]
fn cikarma_uygulanmadi_isareti() {
    let mut h = Hat::yeni("liste-korunan");
    let a = kurulum(&mut h);
    let r = h.pc.d.kayitlar[&a].revizyon;
    h.kopar();
    h.pc.liste_korunani = true;
    kuyruga_yaz(&h, "i_liste", &yalniz_v3(&a, r, ekler(vec![ek(1)])));
    h.sureci_oldur_ve_ac();
    h.gozlemci.al();
    h.baglan();
    assert_eq!(gorunum(&h, &a).cikarma_uygulanmadi, ["ekler"]);
    assert!(h.gozlemci.al().iter().any(|d| d.tumu || d.kayitlar.contains(&a)), "kayıt değişti");
    h.sureci_oldur_ve_ac();
    assert_eq!(gorunum(&h, &a).cikarma_uygulanmadi, ["ekler"], "kalıcı");
    assert!(h.c.liste(ajanda_cekirdek::kopru::tipler::ListeSorgusu {
        sekme: ajanda_cekirdek::kopru::tipler::Sekme::Tarihsiz,
        kapalilar_dahil: true
    })
    .unwrap()
    .iter()
    .any(|g| g.kayit.kayit_id == a && g.cikarma_uygulanmadi == ["ekler"]));
    // Kayıt PC'de yeniden değişti: işaret kalkar.
    h.baglan();
    let k = h.pc.disaridan_degistir(&a, |k| k.baslik = "A (PC)".into());
    h.pc_degisti(k);
    assert!(gorunum(&h, &a).cikarma_uygulanmadi.is_empty());

    // Listesi korunmayan sonraki sonuç işareti siler.
    let mut h = Hat::yeni("liste-korunan-silinir");
    let a = kurulum(&mut h);
    h.kopar();
    h.pc.liste_korunani = true;
    kuyruga_yaz(&h, "i_liste", &yalniz_v3(&a, h.pc.d.kayitlar[&a].revizyon, ekler(vec![ek(1)])));
    h.sureci_oldur_ve_ac();
    h.baglan();
    assert_eq!(gorunum(&h, &a).cikarma_uygulanmadi, ["ekler"]);
    h.pc.liste_korunani = false;
    h.c.duzenle(a.clone(), None, govde("A2", None)).unwrap();
    h.pompala();
    assert!(gorunum(&h, &a).cikarma_uygulanmadi.is_empty());

    // Tam telafi (başka depo) işaretleri siler: revizyonları artık güvenilmez.
    let mut h = Hat::yeni("liste-korunan-tam");
    let a = kurulum(&mut h);
    h.kopar();
    h.pc.liste_korunani = true;
    kuyruga_yaz(&h, "i_liste", &yalniz_v3(&a, h.pc.d.kayitlar[&a].revizyon, ekler(vec![ek(1)])));
    h.sureci_oldur_ve_ac();
    h.baglan();
    assert_eq!(gorunum(&h, &a).cikarma_uygulanmadi, ["ekler"]);
    h.kopar();
    h.pc.d.depo_id = "d_liste_yeni".into();
    h.baglan();
    assert_eq!(h.pc.son_welcome_tam, Some(true));
    assert!(gorunum(&h, &a).cikarma_uygulanmadi.is_empty());
}
