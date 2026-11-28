//! Eski (v2) servise bağlıyken v3 alanlı değişikliklerin ertelenmesi uçtan uca (`motor/kanal.rs`
//! "Erteleme"): köprünün açık yüzeyi + sahte kabuklar + sürüm kümeli sahte PC (`ortak`).
//!
//! - v2 bağlantıda v3 alanlı ekleme ve güncelleme: v2 kısmı yerinde gider, v3 kalanı kuyrukta ertelenir
//!   (ret listesine gitmez), kayıt v3 alanlarıyla görünür; servis v3'e geçince ertelenenler sırayla gider.
//! - Sıra ve çakışma: v2 kısmı sonra gelen işlemin ardına geçmez; aynı v3 alanına sonradan dokunan
//!   değişiklik kazanır; araya giren v2 işlemleri ertelenenleri bekletmez.
//! - Ertelenen satırın denemesi artmaz, kopmada sayılmaz; tam telafi onu atmaz.
//! - Kuyruk boşalması: `kuyrukta` bütünüyle ertelenmişleri saymaz (Kotlin beklemeleri biter); onlar
//!   `ertelenen_islem`'dir (gönderilmemiş: koparma onları sayar).
//! - Sıra: ertelenmiş satırın arkasındaki `sil` öne geçmez; daha önce v3'te yollanmış karma satır bölünmez.
//! - Bağlantı açıkken servis v3'e yükselirse düşüşten bir saat sonra v3'e geçilir (yoldaki işlemi ve geçmiş
//!   isteğini bekleyerek; saat geri gittiyse hemen); kapatan durum çağrısı kapanmış hali döner.
//! - Serbest bırakma: servis hiç güncellenmezse kullanıcı ertelenenleri atar (`ertelenenleri_at`): v3
//!   değişiklikleri ret listesine işaretli geçer, v2 kısımları ve sırası tutulan silme gider. Atılanın ne olduğu
//!   ret listesinde görünür (`v3_degisikligi`; daha önce yollanmışsa `ulasmis_olabilir`), `ertelenen_geri_al` onu
//!   (servis v3'te eşitlenince) yeniden uygular; atıldıktan sonra değişen alanı ezmez, listeleri birleştirir. Yoldaki satıra dokunulmaz; yarıda kalan atma geri alınır; atmadan sonraki ilerleme hatası
//!   çağrıyı düşürmez. Yanıtsız geçmiş isteği yukarı denemeyi süresiz bekletmez.
//! - Uzun kuyruk: baştaki ertelenmiş önek her gönderimde yeniden yürünmez.
//! - Koparma: ertelenen değerler yerel gerçekte kalır.
//! - Yerel kip: erteleme yok.
//! - Köprü: `baglanti_yetenekleri` ve kayıt başına `ertelenen`.
//! - Bölünen `ekle`'nin v2 kısmı reddedilince ret girdisi v3 kalanını da kapsar (R3); yerelde silinen v3 farklı
//!   kaydın `sil`'i v2 serviste beklemez (R5).

mod ortak;

use ajanda_cekirdek::depo::Depo;
use ajanda_cekirdek::hata::CekirdekHatasi;
use ajanda_cekirdek::kopru::kabuklar::ZamanKabugu;
use ajanda_cekirdek::kopru::tipler::{
    BaglantiAsamasi, BaglantiKipi, BaglantiYetenekleri, CalismaKipi, ErtelenenGeriAlma, KayitGorunumu, ListeSorgusu, Sekme,
    V3DegisiklikOzeti,
};
use ajanda_cekirdek::model::{
    AjandaBolgeKonumu, AjandaDegisiklik, AjandaEki, AjandaIslem, AjandaKaydi, AjandaRetNedeni, Alan, GirdiYolu, IslemTuru,
    KuyrukRetNedeni, V3Alanlari, V3Degisikligi,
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

fn yetenek(h: &Hat) -> BaglantiYetenekleri {
    h.c.baglanti_yetenekleri().unwrap()
}

/// Kuyruğa doğrudan satır (v3 alanlı işlemi bugün Kotlin formu üretemez; v3 arayüzü ya da eski kuyruk gibi).
/// `guncelle`'nin yer tutucu temeli (`guncelle` yardımcısının 1'i) kaydın o anki sunucu revizyonu olur: gerçek akışta
/// satır kullanıcının düzenlediği (görünen) sunucu revizyonuyla girer; atma (G1, `kanal.rs` `temeli_eskimis`) ve
/// sahte PC'nin liste birleşimi bu temele bakar.
fn kuyruga_yaz(h: &Hat, islem_id: &str, islem: &AjandaIslem) {
    let mut islem = islem.clone();
    if let AjandaIslem::Guncelle { kayit_id, temel_revizyon, .. } = &mut islem
        && *temel_revizyon == 1
        && let Some(r) = depo(h).sunucu_revizyonu(kayit_id.as_str()).unwrap()
    {
        *temel_revizyon = r;
    }
    rusqlite::Connection::open(&h.yol)
        .unwrap()
        .execute(
            "INSERT INTO kuyruk (islem_id, kayit_id, islem_json, olusturma_ms) VALUES (?1, ?2, ?3, ?4)",
            rusqlite::params![islem_id, islem.kayit_id(), islem.json().to_string(), SIMDI],
        )
        .unwrap();
}

fn guncelle(kayit_id: &str, degisiklik: AjandaDegisiklik) -> AjandaIslem {
    AjandaIslem::Guncelle { kayit_id: kayit_id.into(), temel_revizyon: 1, degisiklik }
}

fn simge(s: &str) -> V3Degisikligi {
    V3Degisikligi { simge: Alan::Deger(s.into()), ..Default::default() }
}

fn yalniz_v3(kayit_id: &str, v3: V3Degisikligi) -> AjandaIslem {
    guncelle(kayit_id, AjandaDegisiklik { v3, ..Default::default() })
}

/// v3 serviste eşleşir, bir kayıt ekler, kopar; servis v2'ye geri alınır. Döner: kaydın kimliği.
fn v2ye_inen_kurulum(h: &mut Hat) -> String {
    h.eslestir();
    let a = h.c.ekle(govde("A", None), GirdiYolu::Elle).unwrap();
    h.pompala();
    assert!(h.pc.d.kayitlar.contains_key(&a));
    h.kopar();
    h.pc.surum_kumesi(&[2]);
    a
}

/// Süreç yeniden açılır (doğrudan yazılan satırlar okunsun) ve v2'ye düşülerek bağlanılır.
fn v2de_baglan(h: &mut Hat) {
    h.sureci_oldur_ve_ac();
    h.baglan();
    h.baglan();
    assert!(h.canli_mi());
    assert_eq!(h.pc.acilislar.last(), Some(&("hello", 2)));
}

/// Servis güncellendi: bir saat sonra (ya da yeni süreçte) v3'te bağlanılır.
fn v3e_gec(h: &mut Hat) {
    h.kopar();
    h.pc.surum_kumesi(&[2, 3]);
    h.zaman.ilerlet(SAAT);
    h.baglan();
    assert!(h.canli_mi());
    assert_eq!(h.pc.acilislar.last(), Some(&("hello", 3)));
}

/// v2 serviste v3 alanlı güncelleme ve ekleme: v2 kısmı yerinde gider, v3 kalanı ertelenir (ret listesi
/// boş), kayıt v3 alanlarıyla görünür, kuyruk "boş" görünür (ertelenenler ayrı sayılır). Servis v3'e
/// geçince ertelenenler sırayla, bir kez gider; kayıt PC ile aynı olur.
#[test]
fn v2_serviste_v3_degisiklikleri_ertelenir_v3e_gecince_gider() {
    let mut h = Hat::yeni("erteleme-temel");
    let a = v2ye_inen_kurulum(&mut h);
    let bolge = V3Degisikligi { bolge: Alan::Deger("Ev".into()), ..Default::default() };
    kuyruga_yaz(&h, "i_karma", &guncelle(&a, AjandaDegisiklik { baslik: Some("A2".into()), v3: simge("ev"), ..Default::default() }));
    kuyruga_yaz(&h, "i_yalniz_v3", &yalniz_v3(&a, bolge));
    let ekle = AjandaIslem::Ekle {
        kayit_id: "k_yeni".into(),
        govde: govde("Yeni", Some(an("2026-11-25", "18:00"))),
        v3: V3Alanlari { simge: Some("is".into()), ..Default::default() },
        girdi_yolu: GirdiYolu::Elle,
    };
    kuyruga_yaz(&h, "i_ekle", &ekle);
    kuyruga_yaz(&h, "i_duz", &guncelle(&a, AjandaDegisiklik { aciklama: Alan::Deger("not".into()), ..Default::default() }));
    h.sureci_oldur_ve_ac();
    // Servis sürümü henüz v3 biliniyor: hiçbiri ertelenmiş değil.
    assert_eq!(h.c.baglanti_durumu().unwrap().kuyrukta, 4);
    assert_eq!(yetenek(&h).ertelenen, 0);

    v2de_baglan(&mut h);
    let uygulanan = h.pc.uygulanan.clone();
    assert_eq!(uygulanan[uygulanan.len() - 3..], ["i_karma", "i_ekle", "i_duz"], "v2 kısımları sırasıyla, aynı kimlikle");
    let pc_a = h.pc.d.kayitlar[&a].clone();
    assert_eq!((pc_a.baslik.as_str(), pc_a.aciklama.as_deref()), ("A2", Some("not")));
    assert!(pc_a.v3.bos_mu() && h.pc.d.kayitlar["k_yeni"].v3.bos_mu(), "v2 servise v3 alanı gitmedi");
    let d = h.c.baglanti_durumu().unwrap();
    assert_eq!((d.kuyrukta, d.ret_listesinde, d.son_hata), (0, 0, None), "ret yok; kuyruk boşalmış görünür");
    assert_eq!(
        yetenek(&h),
        BaglantiYetenekleri { kip: BaglantiKipi::Bagli, surum: Some(2), v3_alanlari: false, yetenekler: vec![], ertelenen: 3 }
    );

    // Kayıt v3 alanlarıyla görünür (iyimser); işaret: ertelenen, gönderilmeyi beklemiyor.
    let g = gorunum(&h, &a);
    assert_eq!((g.kayit.baslik.as_str(), g.kayit.v3.simge.as_deref(), g.kayit.v3.bolge.as_deref()), ("A2", Some("ev"), Some("Ev")));
    assert_eq!((g.bekleyen, g.ertelenen), (false, true));
    let y = gorunum(&h, "k_yeni");
    assert_eq!((y.kayit.v3.simge.as_deref(), y.bekleyen, y.ertelenen), (Some("is"), false, true));
    let liste = h.c.liste(ListeSorgusu { sekme: Sekme::Tarihli, kapalilar_dahil: false }).unwrap();
    assert!(liste.iter().any(|g| g.kayit.kayit_id == "k_yeni" && g.ertelenen && !g.bekleyen), "liste de işaretli");
    let gun = h.c.takvim_gunu("2026-11-25".into(), false).unwrap();
    assert!(gun.iter().any(|o| o.gorunum.kayit.kayit_id == "k_yeni" && o.gorunum.ertelenen), "takvim de işaretli");

    // Ertelenenler kuyrukta, özgün sırayla; hiç yollanmadı, denemesiz.
    let kuyruk = depo(&h).kuyruk().unwrap();
    assert_eq!(kuyruk.len(), 3, "{kuyruk:?}");
    assert!(kuyruk.iter().all(|s| s.deneme == 0 && !s.yollandi && s.bekledigi_rev.is_none()));
    assert_eq!(kuyruk.iter().map(|s| s.kayit_id.as_str()).collect::<Vec<_>>(), [a.as_str(), a.as_str(), "k_yeni"]);
    assert!(kuyruk[0].islem_json.contains("\"simge\":\"ev\"") && kuyruk[1].islem_id == "i_yalniz_v3");

    // Kopmalar ve yeniden bağlanmalar v2'de: ertelenenler gitmez, denemeleri artmaz.
    for _ in 0..3 {
        h.kopar();
        h.baglan();
        assert!(h.canli_mi());
    }
    assert!(depo(&h).kuyruk().unwrap().iter().all(|s| s.deneme == 0));
    assert_eq!(h.pc.uygulanan.len(), uygulanan.len());
    // Bağlantı yokken bilinen servis sürümü v2: v3 alanları gitmez, sayı durur.
    h.kopar();
    let y = yetenek(&h);
    assert_eq!((y.kip, y.surum, y.v3_alanlari, y.ertelenen), (BaglantiKipi::BagliDegil, None, false, 3));

    // Servis güncellendi: ilk v3 bağlantısı tam telafidir; ertelenenler sırayla gider.
    h.gozlemci.al();
    let once = h.pc.uygulanan.len();
    h.pc.surum_kumesi(&[2, 3]);
    h.zaman.ilerlet(SAAT);
    h.baglan();
    assert!(h.canli_mi());
    assert_eq!((h.pc.acilislar.last(), h.pc.son_welcome_tam), (Some(&("hello", 3)), Some(true)));
    let giden: Vec<String> = h.pc.uygulanan[once..].to_vec();
    assert_eq!(giden, kuyruk.iter().map(|s| s.islem_id.clone()).collect::<Vec<_>>(), "sırayla, birer kez");
    let pc_a = &h.pc.d.kayitlar[&a];
    assert_eq!((pc_a.baslik.as_str(), pc_a.v3.simge.as_deref(), pc_a.v3.bolge.as_deref()), ("A2", Some("ev"), Some("Ev")));
    assert_eq!(h.pc.d.kayitlar["k_yeni"].v3.simge.as_deref(), Some("is"));
    assert_eq!(&kayit(&h, &a), pc_a);
    assert_eq!(&kayit(&h, "k_yeni"), &h.pc.d.kayitlar["k_yeni"]);
    let g = gorunum(&h, &a);
    assert_eq!((g.bekleyen, g.ertelenen), (false, false));
    let d = h.c.baglanti_durumu().unwrap();
    assert_eq!((d.kuyrukta, d.ret_listesinde), (0, 0));
    assert_eq!(
        yetenek(&h),
        BaglantiYetenekleri {
            kip: BaglantiKipi::Bagli,
            surum: Some(3),
            v3_alanlari: true,
            yetenekler: vec!["liste_birlesimi".into()],
            ertelenen: 0
        }
    );
    let degisimler = h.gozlemci.al();
    assert!(degisimler.iter().any(|d| d.baglanti), "yetenekler değişti: Degisim.baglanti");
    assert!(degisimler.iter().any(|d| d.tumu || d.kayitlar.contains(&a)), "kayıt işareti değişti");
}

/// Sıra ve çakışma: kuyruk [yalnız v3 simge=ev, karma başlık+simge=is, yalnız v3 simge=okul, v2 açıklama].
/// v2'de karmanın v2 kısmı açıklamadan önce gider (ardına geçmez); bağlıyken araya giren v2 düzenlemesi
/// ertelenenleri beklemeden gider. v3'te ertelenenler sırayla gider: sonuncu (okul) kazanır, öncekiler onun
/// üstüne yazmaz. Görünen kopya baştan beri aynı sonucu gösterir.
#[test]
fn ertelenen_sonraki_ayni_alan_degisikliginin_ustune_yazmaz_v2_kismi_yerinde_gider() {
    let mut h = Hat::yeni("erteleme-sira");
    let a = v2ye_inen_kurulum(&mut h);
    kuyruga_yaz(&h, "i_r1", &yalniz_v3(&a, simge("ev")));
    kuyruga_yaz(&h, "i_r2", &guncelle(&a, AjandaDegisiklik { baslik: Some("B".into()), v3: simge("is"), ..Default::default() }));
    kuyruga_yaz(&h, "i_r3", &yalniz_v3(&a, simge("okul")));
    kuyruga_yaz(&h, "i_r4", &guncelle(&a, AjandaDegisiklik { aciklama: Alan::Deger("x".into()), ..Default::default() }));
    v2de_baglan(&mut h);
    let uygulanan: Vec<&str> = h.pc.uygulanan.iter().map(String::as_str).collect();
    assert_eq!(uygulanan[uygulanan.len() - 2..], ["i_r2", "i_r4"], "v2 kısmı sonraki işlemin ardına geçmedi");
    assert_eq!(kayit(&h, &a).v3.simge.as_deref(), Some("okul"), "iyimser hal sıranın sonucu");
    assert_eq!(yetenek(&h).ertelenen, 3);

    // Bağlıyken yeni v2 düzenlemesi: ertelenenlerin arkasında ama hemen gider.
    h.c.duzenle(a.clone(), None, govde("C", None)).unwrap();
    h.pompala();
    assert_eq!(h.pc.d.kayitlar[&a].baslik, "C");
    assert_eq!(h.c.baglanti_durumu().unwrap().kuyrukta, 0);
    // Form gövdesi açıklamasızdı (temelsiz düzenleme): açıklama kalktı; v3 alanına dokunmadı.
    let k = kayit(&h, &a);
    assert_eq!((k.baslik.as_str(), k.v3.simge.as_deref(), k.aciklama.as_deref()), ("C", Some("okul"), None));

    v3e_gec(&mut h);
    let son: Vec<&str> = h.pc.uygulanan.iter().rev().take(3).map(String::as_str).collect();
    assert!(son.contains(&"i_r1") && son.contains(&"i_r3"), "{son:?}");
    assert_eq!(h.pc.uygulanan.last().map(String::as_str), Some("i_r3"), "aynı alanın sonraki değişikliği en son gitti");
    let pc = &h.pc.d.kayitlar[&a];
    assert_eq!((pc.baslik.as_str(), pc.v3.simge.as_deref(), pc.aciklama.as_deref()), ("C", Some("okul"), None));
    assert_eq!(&kayit(&h, &a), pc);
    assert_eq!(h.c.baglanti_durumu().unwrap().ret_listesinde, 0);
}

/// v2'de aynı depoyla tam telafi (servis yedekten dönmüş gibi: iz tutmuyor): kuyruk taze kopya üstüne yeniden
/// uygulanır, ertelenen satır atılmaz, kayıt v3 alanlarıyla görünmeye devam eder; sonra v3'te gider. İz
/// yollanmışken tam telafi yedekten dönüş kanıtıdır (`yerel.rs` `DonusAnalizi`): telefonun bildiği ve PC'de
/// kanıtlanamayan yazım (başlık "A") yitirilmiş sayılır, ertelenenin önünde yeniden gider.
#[test]
fn v2_tam_telafisi_ertelenen_satiri_atmaz() {
    let mut h = Hat::yeni("erteleme-tam");
    let a = v2ye_inen_kurulum(&mut h);
    kuyruga_yaz(&h, "i_v3", &yalniz_v3(&a, simge("ev")));
    v2de_baglan(&mut h);
    assert_eq!(yetenek(&h).ertelenen, 1);
    // PC başka yoldan değişir, iz silinir: sonraki v2 bağlantısı tam telafidir.
    h.kopar();
    h.pc.disaridan_degistir(&a, |k| k.baslik = "PC'de".into());
    h.pc.d.gecmis_izi.clear();
    h.baglan();
    assert!(h.canli_mi());
    assert_eq!((h.pc.acilislar.last(), h.pc.son_welcome_tam), (Some(&("hello", 2)), Some(true)));
    let k = kayit(&h, &a);
    assert_eq!((k.baslik.as_str(), k.v3.simge.as_deref()), ("A", Some("ev")));
    assert_eq!(h.pc.d.kayitlar[&a].baslik, "A", "yitirilen değer yeniden gitti");
    assert_eq!(depo(&h).kuyruk().unwrap().iter().map(|s| s.islem_id.as_str()).collect::<Vec<_>>(), ["i_v3"]);
    assert_eq!(yetenek(&h).ertelenen, 1);

    v3e_gec(&mut h);
    assert_eq!(h.pc.uygulanan.last().map(String::as_str), Some("i_v3"));
    assert_eq!(h.pc.d.kayitlar[&a].v3.simge.as_deref(), Some("ev"));
    assert_eq!(&kayit(&h, &a), &h.pc.d.kayitlar[&a]);
}

/// Koparma (D2): ertelenen satırlar öteki bekleyenler gibi kuyrukla atılır, değerleri görünen kopyada
/// (yerel gerçek) kalır; koparmanın sayıları onları gönderilmeyen sayar. Yerel kipte erteleme yoktur.
#[test]
fn koparmada_ertelenen_degerler_yerel_gercekte_kalir() {
    let mut h = Hat::yeni("erteleme-kopar");
    let a = v2ye_inen_kurulum(&mut h);
    // Karma satır: v2 kısmı gider, bölünürken görünen kopya yeniden hesaplanır (doğrudan yazılan satır).
    kuyruga_yaz(&h, "i_karma", &guncelle(&a, AjandaDegisiklik { baslik: Some("A2".into()), v3: simge("ev"), ..Default::default() }));
    v2de_baglan(&mut h);
    assert_eq!((h.pc.d.kayitlar[&a].baslik.as_str(), kayit(&h, &a).v3.simge.as_deref()), ("A2", Some("ev")));
    // Koparma kararından önce: ertelenen kalan `kuyrukta`'da değil ama gönderilmemiş sayılır.
    let d = h.c.baglanti_durumu().unwrap();
    assert_eq!((d.kuyrukta, d.ertelenen_islem), (0, 1));
    let s = h.c.baglantiyi_kopar().unwrap();
    assert_eq!(s.gonderilmeyen_islem, d.kuyrukta + d.ertelenen_islem, "koparmanın sayısı kararın sayısıyla aynı");
    h.pompala();
    assert_eq!((s.onceki_kip, s.gonderilmeyen_islem, s.gonderilmeyen_kayit, s.yanitsiz_islem), (CalismaKipi::Bagli, 1, 1, 0));
    assert_eq!(h.c.kip().unwrap(), CalismaKipi::Yerel);
    let g = gorunum(&h, &a);
    assert_eq!((g.kayit.v3.simge.as_deref(), g.bekleyen, g.ertelenen), (Some("ev"), false, false));
    assert_eq!(
        yetenek(&h),
        BaglantiYetenekleri { kip: BaglantiKipi::Yerel, surum: None, v3_alanlari: true, yetenekler: vec![], ertelenen: 0 }
    );
    // Yerel düzenleme v3 alanını korur.
    h.c.duzenle(a.clone(), None, govde("Yerelde", None)).unwrap();
    let k = kayit(&h, &a);
    assert_eq!((k.baslik.as_str(), k.v3.simge.as_deref()), ("Yerelde", Some("ev")));
}

/// Koparmadan sonra v3 servisle yeniden bağlanma: yerel gerçekteki (ertelenmiş olan) v3 değeri PC'ye fark
/// olarak gitmeli.
#[test]
fn koparmadan_sonra_v3_baglanmada_ertelenen_deger_pcye_gider() {
    let mut h = Hat::yeni("erteleme-kopar-baglan");
    let a = v2ye_inen_kurulum(&mut h);
    kuyruga_yaz(&h, "i_karma", &guncelle(&a, AjandaDegisiklik { baslik: Some("A2".into()), v3: simge("ev"), ..Default::default() }));
    v2de_baglan(&mut h);
    h.c.baglantiyi_kopar().unwrap();
    h.pompala();
    h.pc.surum_kumesi(&[2, 3]);
    h.zaman.ilerlet(SAAT);
    h.eslestir();
    assert!(h.canli_mi());
    assert_eq!(h.c.kip().unwrap(), CalismaKipi::Bagli);
    assert_eq!(h.pc.d.kayitlar[&a].v3.simge.as_deref(), Some("ev"));
    assert_eq!(kayit(&h, &a).v3.simge.as_deref(), Some("ev"));
}

/// Yerel kip (servis yok): erteleme hiç devreye girmez; yetenekler yerel, kayıt işaretleri yanlış.
#[test]
fn yerel_kipte_erteleme_yok() {
    let h = Hat::yeni("erteleme-yerel");
    assert_eq!(h.c.kip().unwrap(), CalismaKipi::Yerel);
    assert_eq!(
        yetenek(&h),
        BaglantiYetenekleri { kip: BaglantiKipi::Yerel, surum: None, v3_alanlari: true, yetenekler: vec![], ertelenen: 0 }
    );
    let id = h.c.ekle(govde("Yerel", None), GirdiYolu::Elle).unwrap();
    let g = gorunum(&h, &id);
    assert_eq!((g.bekleyen, g.ertelenen), (false, false));
    let d = h.c.baglanti_durumu().unwrap();
    assert_eq!((d.kuyrukta, d.ret_listesinde), (0, 0));
}

/// Bugünkü canlı kurulum (v2 servis, v3 alanı olmayan kayıtlar): erteleme görünmez, kuyruk eskisi gibi
/// sayılır ve gider.
#[test]
fn v3_alani_olmayan_kuyruk_v2_serviste_eskisi_gibi() {
    let mut h = Hat::yeni("erteleme-yok");
    let a = v2ye_inen_kurulum(&mut h);
    v2de_baglan(&mut h);
    h.kopar();
    h.c.duzenle(a.clone(), None, govde("Çevrimdışı", None)).unwrap();
    assert_eq!(h.c.baglanti_durumu().unwrap().kuyrukta, 1);
    let g = gorunum(&h, &a);
    assert_eq!((g.bekleyen, g.ertelenen), (true, false));
    assert_eq!(yetenek(&h).ertelenen, 0);
    h.baglan();
    assert!(h.canli_mi());
    assert_eq!(h.pc.d.kayitlar[&a].baslik, "Çevrimdışı");
    assert_eq!(h.c.baglanti_durumu().unwrap().kuyrukta, 0);
    assert!(!gorunum(&h, &a).bekleyen);
}

/// İlk v3 bağlantının bir kezlik tam telafisi (`kanal.rs` `hello_yolla` "kopya eski": `hello` izsiz gider)
/// yedekten dönüş sayılmaz (`yerel.rs` `geri_donenleri_kuyruga_koy` `iz_kaybi`): PC'nin kopukken meşru
/// ilerlemesi telefonun eski bildiği değerle ezilmez.
#[test]
fn ilk_v3_tam_telafisi_yedekten_donus_sayilmaz_pc_ilerlemesi_kalir() {
    let mut h = Hat::yeni("erteleme-ilk-v3");
    let a = v2ye_inen_kurulum(&mut h);
    v2de_baglan(&mut h);
    assert_eq!(h.pc.d.kayitlar[&a].baslik, "A");
    h.kopar();
    h.pc.disaridan_degistir(&a, |k| k.baslik = "PC'de".into());
    let uygulanan = h.pc.uygulanan.len();
    v3e_gec(&mut h);
    assert_eq!(h.pc.son_welcome_tam, Some(true), "kopya v2 ile doluydu: bir kez tam telafi");
    assert_eq!(h.pc.uygulanan.len(), uygulanan, "telefon hiçbir işlem yollamadı");
    assert_eq!(h.pc.d.kayitlar[&a].baslik, "PC'de");
    assert_eq!(&kayit(&h, &a), &h.pc.d.kayitlar[&a]);
    assert_eq!(h.c.baglanti_durumu().unwrap().kuyrukta, 0);
}

/// R2: ertelenmiş satırın arkasındaki `sil` (köprünün `sil`'i) v2'de öne geçmez: geçseydi ertelenen değişiklik
/// v3'te silinmiş kayda gider, `kayit_silinmis` ile ret listesine düşer, kayıt geri yüklenince v3 değeri
/// yalnız ret listesinde kalırdı. Sil beklerken `kuyrukta` onu saymaz (Kotlin beklemeleri biter). v3'te ikisi
/// sırayla gider; geri yükleme v3 değerini geri getirir.
#[test]
fn ertelenmis_satirin_arkasindaki_sil_one_gecmez() {
    let mut h = Hat::yeni("erteleme-sil");
    let a = v2ye_inen_kurulum(&mut h);
    kuyruga_yaz(&h, "i_v3", &yalniz_v3(&a, simge("ev")));
    v2de_baglan(&mut h);
    let once = h.pc.uygulanan.len();
    h.c.sil(a.clone()).unwrap();
    h.pompala();
    assert_eq!(h.pc.uygulanan.len(), once, "sil ertelenenin önüne geçmedi");
    assert!(!h.pc.d.kayitlar[&a].silindi);
    assert!(kayit(&h, &a).silindi, "iyimser hal: silinmiş görünür");
    let d = h.c.baglanti_durumu().unwrap();
    assert_eq!((d.kuyrukta, d.ret_listesinde), (0, 0), "bekleyen sil kuyruk boşalmasını tıkamaz");
    assert_eq!(depo(&h).kuyruk().unwrap().len(), 2);

    v3e_gec(&mut h);
    assert_eq!(h.pc.uygulanan[once..].first().map(String::as_str), Some("i_v3"), "ertelenen önce gitti");
    assert_eq!(h.pc.uygulanan.len(), once + 2);
    assert_eq!(h.c.baglanti_durumu().unwrap().ret_listesinde, 0, "ret listesine düşen yok");
    let pc = &h.pc.d.kayitlar[&a];
    assert!(pc.silindi);
    assert_eq!(pc.v3.simge.as_deref(), Some("ev"));
    h.c.geri_yukle(a.clone()).unwrap();
    h.pompala();
    let pc = &h.pc.d.kayitlar[&a];
    assert_eq!((pc.silindi, pc.v3.simge.as_deref()), (false, Some("ev")), "geri yüklenen kayıt v3 değeriyle");
    assert_eq!(&kayit(&h, &a), pc);
}

/// R2: sırası tutulan kaydın arkasındaki bütün satırlar (geri yükleme, düzenleme) bekler; başka kaydın
/// işlemleri gider. v3'te kaydın satırları özgün sırayla gider.
#[test]
fn sirasi_tutulan_kaydin_arkasi_bekler_baska_kayit_gider() {
    let mut h = Hat::yeni("erteleme-sil-zincir");
    let a = v2ye_inen_kurulum(&mut h);
    kuyruga_yaz(&h, "i_v3", &yalniz_v3(&a, simge("ev")));
    v2de_baglan(&mut h);
    let once = h.pc.uygulanan.len();
    // Köprünün yolları: silme, geri yükleme, düzenleme; sonra başka bir kayıt.
    h.c.sil(a.clone()).unwrap();
    h.c.geri_yukle(a.clone()).unwrap();
    h.c.duzenle(a.clone(), None, govde("A3", None)).unwrap();
    let b = h.c.ekle(govde("B", None), GirdiYolu::Elle).unwrap();
    h.pompala();
    assert_eq!(h.pc.uygulanan.len(), once + 1, "başka kaydın işlemi gitti");
    assert!(h.pc.d.kayitlar.contains_key(&b));
    assert_eq!(h.pc.d.kayitlar[&a].baslik, "A", "tutulan kaydın düzenlemesi de bekler");
    let d = h.c.baglanti_durumu().unwrap();
    assert_eq!((d.kuyrukta, d.ertelenen_islem), (0, 4), "gönderilmemiş: v3 satırı ve sırası tutulan üç satır");
    assert_eq!(yetenek(&h).ertelenen, 1, "v3 değişikliği taşıyan yalnız biri (bulgu 4)");
    let g = gorunum(&h, &a);
    assert_eq!((g.kayit.baslik.as_str(), g.kayit.silindi, g.bekleyen, g.ertelenen), ("A3", false, false, true));
    let bekleyenler: Vec<String> = depo(&h).kuyruk().unwrap().into_iter().map(|s| s.islem_id).collect();
    assert_eq!((bekleyenler.len(), bekleyenler[0].as_str()), (4, "i_v3"));

    v3e_gec(&mut h);
    assert_eq!(h.pc.uygulanan[once + 1..], bekleyenler, "kaydın satırları özgün sırayla, birer kez");
    let pc = &h.pc.d.kayitlar[&a];
    assert_eq!((pc.baslik.as_str(), pc.silindi, pc.v3.simge.as_deref()), ("A3", false, Some("ev")));
    assert_eq!(&kayit(&h, &a), pc);
    assert_eq!(h.c.baglanti_durumu().unwrap().ret_listesinde, 0);
}

/// R4: v3'te bütün olarak yollanmış, sonucu gelmeden kopmuş karma satır (`deneme > 0`) servis v2'ye inince
/// bölünmez: bölünseydi v2 kısmı aynı kimlikle servisin önbelleğinden döner, v3 kalanı yeni kimlikle v3'te
/// ikinci kez uygulanır ve arada PC'de değişen alanı eski değerle ezerdi. Bütün satır bekler, v3'te aynı
/// kimlikle gider (servis önbelleğinden döner), PC'nin değeri kalır.
#[test]
fn v3te_yollanmis_karma_satir_v2de_bolunmez() {
    let mut h = Hat::yeni("erteleme-yollanmis-karma");
    h.eslestir();
    let a = h.c.ekle(govde("A", None), GirdiYolu::Elle).unwrap();
    h.pompala();
    h.kopar();
    let karma = guncelle(&a, AjandaDegisiklik { baslik: Some("A2".into()), v3: simge("ev"), ..Default::default() });
    kuyruga_yaz(&h, "i_karma", &karma);
    h.sureci_oldur_ve_ac();
    h.pc.yanitsiz_kopar = 1;
    h.baglan();
    assert_eq!(h.pc.uygulanan.last().map(String::as_str), Some("i_karma"), "v3'te bütün olarak uygulandı");
    assert_eq!(h.pc.d.kayitlar[&a].v3.simge.as_deref(), Some("ev"));
    assert_eq!(depo(&h).kuyruk().unwrap()[0].deneme, 1, "sonucu gelmedi: kopma");
    // Servis v2'ye iner; PC aynı v3 alanını değiştirir.
    h.pc.surum_kumesi(&[2]);
    h.pc.disaridan_degistir(&a, |k| k.v3.simge = Some("pc".into()));
    let uygulanan = h.pc.uygulanan.len();
    h.baglan();
    h.baglan();
    assert!(h.canli_mi());
    assert_eq!(h.pc.acilislar.last(), Some(&("hello", 2)));
    let kuyruk = depo(&h).kuyruk().unwrap();
    assert_eq!(kuyruk.iter().map(|s| s.islem_id.as_str()).collect::<Vec<_>>(), ["i_karma"], "bölünmedi");
    assert_eq!(h.c.baglanti_durumu().unwrap().kuyrukta, 0, "bekleyen bütün satır kuyruk boşalmasını tıkamaz");

    v3e_gec(&mut h);
    assert_eq!(h.pc.uygulanan.len(), uygulanan, "ikinci kez uygulanmadı (önbellekten döndü)");
    let pc = &h.pc.d.kayitlar[&a];
    assert_eq!((pc.baslik.as_str(), pc.v3.simge.as_deref()), ("A2", Some("pc")), "PC'nin sonraki değeri kalır");
    assert_eq!(&kayit(&h, &a), pc);
    assert!(depo(&h).kuyruk().unwrap().is_empty());
}

/// R3: servis bağlantı kopmadan (telefon v2'ye düştükten sonra) v3'e yükselir. Düşüşten bir saat sonra ilk
/// köprü çağrısında (boştaki bağlantıda durum okuma) çekirdek bağlantıyı kendisi kapatır; kabuğun yeniden
/// bağlanması v3'le açılır, ertelenen gider. Süre dolmadan bağlantıya dokunulmaz.
#[test]
fn baglanti_acikken_servis_yukselirse_bir_saatte_v3e_gecilir() {
    let mut h = Hat::yeni("erteleme-acik-yukselme");
    let a = v2ye_inen_kurulum(&mut h);
    kuyruga_yaz(&h, "i_v3", &yalniz_v3(&a, simge("ev")));
    v2de_baglan(&mut h);
    let acilis = h.pc.acilislar.len();
    h.pc.surum_kumesi(&[2, 3]);
    h.zaman.ilerlet(SAAT - DK);
    assert!(h.canli_mi());
    h.pompala();
    assert!(h.baglanti.is_some() && h.canli_mi(), "süre dolmadan açık bağlantı kalır");
    h.zaman.ilerlet(2 * DK);
    let d = h.c.baglanti_durumu().unwrap();
    assert_eq!((d.asama, d.yukari_deneme_ms), (BaglantiAsamasi::Kopuk, None), "kapatan çağrı kapanmış hali döner (bulgu 5)");
    h.pompala();
    assert!(h.baglanti.is_none(), "çekirdek alt sürümlü bağlantıyı kendisi kapattı");
    assert_eq!(h.pc.acilislar.len(), acilis);
    let d = h.c.baglanti_durumu().unwrap();
    assert_eq!((d.son_hata, d.surum_uyusmazligi), (None, None), "kasıtlı kapanış hata değil");
    h.baglan();
    assert!(h.canli_mi());
    assert_eq!(h.pc.acilislar[acilis..], [("hello", 3)], "tek açılış, en yeni sürümle");
    assert_eq!(h.pc.uygulanan.last().map(String::as_str), Some("i_v3"));
    assert_eq!(h.pc.d.kayitlar[&a].v3.simge.as_deref(), Some("ev"));
    assert_eq!(&kayit(&h, &a), &h.pc.d.kayitlar[&a]);
}

/// R3: yukarı deneme yolda işlem varken bekler (sonuç gelmeden kapatmak `Kopma` sayılırdı). Kabuğa deneme
/// anı `yukari_deneme_ms` ile görünür (boştaki bağlantıya yoklama kurmak için); v3 bağlantıda ve kopukken yok.
#[test]
fn yukari_denemesi_yoldaki_islemi_bekler_ani_durumda_gorunur() {
    let mut h = Hat::yeni("erteleme-yukari-yolda");
    let a = v2ye_inen_kurulum(&mut h);
    v2de_baglan(&mut h);
    let an = h.c.baglanti_durumu().unwrap().yukari_deneme_ms.expect("alt sürümde canlı: deneme anı var");
    assert!(an > h.zaman.simdi_ms() && an <= h.zaman.simdi_ms() + SAAT, "{an}");
    h.pc.islem_yut = 1;
    h.c.duzenle(a.clone(), None, govde("Yolda", None)).unwrap();
    h.pompala();
    h.zaman.ayarla(an);
    h.c.baglanti_durumu().unwrap();
    h.pompala();
    assert!(h.baglanti.is_some(), "yolda işlem varken kapatılmaz");
    assert_eq!(depo(&h).kuyruk().unwrap()[0].deneme, 0);
    h.kopar();
    assert_eq!(h.c.baglanti_durumu().unwrap().yukari_deneme_ms, None);
    h.pc.surum_kumesi(&[2, 3]);
    h.baglan();
    assert_eq!(h.pc.acilislar.last(), Some(&("hello", 3)));
    assert_eq!(h.c.baglanti_durumu().unwrap().yukari_deneme_ms, None);
    assert_eq!(h.pc.d.kayitlar[&a].baslik, "Yolda");
}

/// Bulgu (1): yukarı denemenin zamanı gelmişken açılan geçmiş isteği bağlantıyı kapattırmaz (kapatmak isteği
/// düşürür, kullanıcı hatasız boş geçmiş görürdü): yanıt gelir, sayfa hatasız dolar; bağlantı yanıttan sonra
/// kapanır ve sonraki bağlantı en yeni sürümle açılır.
#[test]
fn yukari_denemesi_yoldaki_gecmis_istegini_bekler() {
    let mut h = Hat::yeni("erteleme-yukari-gecmis");
    let a = v2ye_inen_kurulum(&mut h);
    v2de_baglan(&mut h);
    h.zaman.ilerlet(SAAT + DK);
    h.c.gecmis_iste(a.clone(), None).unwrap();
    let b = h.baglanti.as_ref().expect("bağlantı");
    assert!(b.tasima.kapatildi.lock().unwrap().is_none(), "yanıtsız geçmiş isteği varken kapatılmadı");
    assert!(b.tasima.giden.lock().unwrap().iter().any(|f| f.contains("\"gecmis_iste\"")));
    h.pompala();
    let sayfa = h.c.gecmis(a.clone()).unwrap().expect("sayfa");
    assert!(!sayfa.yukleniyor && sayfa.hata.is_none() && !sayfa.satirlar.is_empty(), "{sayfa:?}");
    assert!(h.baglanti.is_none(), "yanıttan sonra yukarı deneme kapattı");
    h.pc.surum_kumesi(&[2, 3]);
    h.baglan();
    assert!(h.canli_mi());
    assert_eq!(h.pc.acilislar.last(), Some(&("hello", 3)));
}

/// Eksik test: saat düşüş anının gerisine giderse açık alt sürümlü bağlantının yukarı denemesi hemen yapılır
/// (`acilis_surumu` gibi: düşüş eskimiş sayılır). Tetikleyen `baglanti_yetenekleri` de kapanmış hali döner.
#[test]
fn saat_geri_gidince_yukari_denemesi_hemen_yapilir() {
    let mut h = Hat::yeni("erteleme-saat-geri");
    v2ye_inen_kurulum(&mut h);
    v2de_baglan(&mut h);
    let an = h.c.baglanti_durumu().unwrap().yukari_deneme_ms.expect("alt sürümde canlı") - SAAT;
    h.zaman.ayarla(an - DK);
    let y = yetenek(&h);
    assert_eq!((y.kip, y.surum), (BaglantiKipi::BagliDegil, None), "kapatan çağrı kapanmış hali döner (bulgu 5)");
    h.pompala();
    assert!(h.baglanti.is_none(), "saat geri gitti: bağlantı kapandı");
    let d = h.c.baglanti_durumu().unwrap();
    assert_eq!((d.son_hata, d.surum_uyusmazligi), (None, None));
    let acilis = h.pc.acilislar.len();
    h.pc.surum_kumesi(&[2, 3]);
    h.baglan();
    assert!(h.canli_mi());
    assert_eq!(h.pc.acilislar[acilis..], [("hello", 3)], "eskimiş düşüş unutuldu, en yeni sürüm");
}

/// Bulgu (2): servis hiç güncellenmezse ertelenen v3 değişikliği ve arkasında sırası tutulan silme süresiz bekler.
/// `ertelenenleri_at` kullanıcının çıkış yoludur: v3 değişikliği ret listesine işaretli (`ertelenen_atildi`,
/// `teslim_edilemedi`) geçer, silme hemen gider; karma satırın v2 kısmı aynı kimlikle yerinde kalır, v3 kalanı
/// ayrı girdiyle ret listesine geçer. Atılanlar servis v3'e geçince de gitmez.
#[test]
fn ertelenenleri_atmak_kaydi_serbest_birakir_atilanlar_ret_listesinde() {
    let mut h = Hat::yeni("erteleme-at");
    let a = v2ye_inen_kurulum(&mut h);
    kuyruga_yaz(&h, "i_v3", &yalniz_v3(&a, simge("ev")));
    v2de_baglan(&mut h);
    h.c.sil(a.clone()).unwrap();
    let b = h.c.ekle(govde("B", None), GirdiYolu::Elle).unwrap();
    h.pompala();
    assert!(!h.pc.d.kayitlar[&a].silindi && h.pc.d.kayitlar.contains_key(&b), "silme bekliyor, öteki kayıt gitti");
    let d = h.c.baglanti_durumu().unwrap();
    assert_eq!((d.kuyrukta, d.ertelenen_islem), (0, 2));
    assert_eq!(yetenek(&h).ertelenen, 1);

    // Bağlıyken yalnız A: v3 değişikliği ret listesine, silme hemen gider.
    h.gozlemci.al();
    assert_eq!(h.c.ertelenenleri_at(Some(a.clone())).unwrap(), 1);
    let degisimler = h.gozlemci.al();
    assert!(degisimler.iter().any(|d| d.ret_listesi && d.baglanti && d.kayitlar.contains(&a)), "{degisimler:?}");
    h.pompala();
    assert!(h.pc.d.kayitlar[&a].silindi, "serbest kalan silme gitti");
    let ret = h.c.ret_listesi().unwrap();
    assert_eq!(ret.len(), 1);
    assert_eq!(
        (ret[0].islem_id.as_str(), ret[0].kayit_id.as_str(), ret[0].islem, ret[0].neden, ret[0].ertelenen_atildi),
        ("i_v3", a.as_str(), IslemTuru::Guncelle, KuyrukRetNedeni::TeslimEdilemedi, true)
    );
    assert_eq!(ret[0].govde.as_ref().map(|g| g.baslik.as_str()), Some("A"));
    let g = gorunum(&h, &a);
    assert_eq!((g.kayit.silindi, g.kayit.v3.simge.as_deref(), g.bekleyen, g.ertelenen), (true, None, false, false));
    assert_eq!(&g.kayit, &h.pc.d.kayitlar[&a]);
    let d = h.c.baglanti_durumu().unwrap();
    assert_eq!((d.kuyrukta, d.ertelenen_islem, d.ret_listesinde), (0, 0, 1));
    assert_eq!(yetenek(&h).ertelenen, 0);
    assert_eq!(h.c.ertelenenleri_at(Some(a.clone())).unwrap(), 0, "atılacak kalmadı");

    // Bağlantı yokken bütün kayıtlar: bölünmemiş karma satırın v3 kalanı atılır, v2 kısmı yerinde kalır.
    h.kopar();
    let karma = guncelle(&b, AjandaDegisiklik { baslik: Some("B2".into()), v3: simge("is"), ..Default::default() });
    kuyruga_yaz(&h, "i_karma", &karma);
    h.sureci_oldur_ve_ac();
    let y = yetenek(&h);
    assert_eq!((y.kip, y.ertelenen), (BaglantiKipi::BagliDegil, 1));
    assert_eq!(h.c.ertelenenleri_at(None).unwrap(), 1);
    let kuyruk = depo(&h).kuyruk().unwrap();
    assert_eq!(kuyruk.len(), 1);
    assert_eq!((kuyruk[0].islem_id.as_str(), kuyruk[0].islem_json.contains("simge")), ("i_karma", false), "v2 kısmı yerinde");
    let ret = h.c.ret_listesi().unwrap();
    assert_eq!(ret.len(), 2);
    let kalan = ret.iter().find(|r| r.kayit_id == b).expect("kalanın girdisi").clone();
    assert!(kalan.ertelenen_atildi && kalan.islem_id != "i_karma" && kalan.islem_id.starts_with("i_"), "{kalan:?}");
    assert_eq!(h.c.ertelenenleri_at(None).unwrap(), 0);
    assert!(h.c.ertelenenleri_at(Some("geçersiz kimlik".into())).is_err());
    let g = gorunum(&h, &b);
    assert_eq!((g.kayit.baslik.as_str(), g.kayit.v3.simge.as_deref(), g.bekleyen, g.ertelenen), ("B2", None, true, false));

    // v2'de bağlanınca v2 kısmı aynı kimlikle gider.
    h.baglan();
    h.baglan();
    assert!(h.canli_mi());
    assert_eq!(h.pc.acilislar.last(), Some(&("hello", 2)));
    assert_eq!(h.pc.uygulanan.last().map(String::as_str), Some("i_karma"));
    assert_eq!(&kayit(&h, &b), &h.pc.d.kayitlar[&b]);
    assert_eq!(h.pc.d.kayitlar[&b].baslik, "B2");
    let d = h.c.baglanti_durumu().unwrap();
    assert_eq!((d.kuyrukta, d.ertelenen_islem, d.ret_listesinde), (0, 0, 2));
    // Atılan girdi silinebilir; servis v3'e geçince atılanlar gitmez.
    h.c.ret_at("i_v3".into()).unwrap();
    assert_eq!(h.c.ret_listesi().unwrap().len(), 1);
    v3e_gec(&mut h);
    assert!(!h.pc.uygulanan.iter().any(|u| u == "i_v3" || *u == kalan.islem_id));
    assert!(h.pc.d.kayitlar[&a].v3.bos_mu() && h.pc.d.kayitlar[&b].v3.bos_mu());
}

/// Bulgu (3), O(N·k): kuyruğun başında k bütünüyle ertelenmiş satır (ayrı kayıtlarda), arkasında N v2 işlemi
/// (ayrı kayıtlara `ekle`). Her gönderim baştaki k satırı yeniden yürüyüp çözmez (atlama önbelleği): N işlem
/// sırayla, birer kez gider, ertelenenler yerinde kalır. Ölçek `AJANDA_OLCUM_ERTELENEN` / `AJANDA_OLCUM_GIDEN`
/// (varsayılan 200 / 200); süre `--nocapture` ile basılır, sınır yalnız kaba bir regresyon bekçisidir.
#[test]
fn ertelenenlerin_arkasindaki_uzun_kuyruk_her_gonderimde_bastan_yurunmez() {
    let olcu = |ad: &str, varsayilan: usize| std::env::var(ad).ok().and_then(|s| s.parse().ok()).unwrap_or(varsayilan);
    let (k, n) = (olcu("AJANDA_OLCUM_ERTELENEN", 200), olcu("AJANDA_OLCUM_GIDEN", 200));
    let mut h = Hat::yeni("erteleme-uzun");
    v2ye_inen_kurulum(&mut h);
    for i in 0..k {
        kuyruga_yaz(&h, &format!("i_e{i:05}"), &yalniz_v3(&format!("k_ertelenen{i:05}"), simge("ev")));
    }
    let eklenenler: Vec<String> = (0..n).map(|i| h.c.ekle(govde(&format!("G{i}"), None), GirdiYolu::Elle).unwrap()).collect();
    let t = std::time::Instant::now();
    v2de_baglan(&mut h);
    let sure = t.elapsed();
    eprintln!("ertelenen {k}, giden {n}: boşalma {sure:?}");
    assert!(eklenenler.iter().all(|id| h.pc.d.kayitlar.contains_key(id)), "v2 işlemleri gitti");
    assert!(!h.pc.uygulanan.iter().any(|u| u.starts_with("i_e")), "ertelenenler gitmedi");
    let d = h.c.baglanti_durumu().unwrap();
    assert_eq!((d.kuyrukta, d.ertelenen_islem, d.ret_listesinde), (0, k as i32, 0));
    assert_eq!(yetenek(&h).ertelenen, k as i32);
    assert!(sure < std::time::Duration::from_secs(60), "{sure:?}");
}

/// Gerçek üretici yol: bağlı kipte (v2 servis) v3 alanlı kaydın içe aktarılması kuyruğa v3 alanlı işlem
/// koyar (`kuyruga_islemler`); v2 kısmı gider, v3 kalanı ertelenir, servis v3'e geçince gider.
#[test]
fn ice_aktarilan_v3_alanli_kayit_v2_serviste_ertelenir() {
    let mut h = Hat::yeni("erteleme-ice-aktar");
    v2ye_inen_kurulum(&mut h);
    v2de_baglan(&mut h);
    let mut belge: serde_json::Value = serde_json::from_str(&h.c.disa_aktar().unwrap().belge).unwrap();
    let mut k = belge["kayitlar"][0].clone();
    k["kayit_id"] = serde_json::json!("k_iceden01");
    k["simge"] = serde_json::json!("market");
    belge["kayitlar"].as_array_mut().unwrap().push(k);
    let s = h.ice_aktar_onayla(&belge.to_string());
    assert!(s.uygulandi);
    h.pompala();
    assert!(h.pc.d.kayitlar.contains_key("k_iceden01"), "v2 kısmı gitti");
    assert!(h.pc.d.kayitlar["k_iceden01"].v3.bos_mu());
    assert_eq!(yetenek(&h).ertelenen, 1);
    assert_eq!(kayit(&h, "k_iceden01").v3.simge.as_deref(), Some("market"));
    v3e_gec(&mut h);
    assert_eq!(h.pc.d.kayitlar["k_iceden01"].v3.simge.as_deref(), Some("market"));
    assert_eq!(h.c.baglanti_durumu().unwrap().ret_listesinde, 0);
}

// -------------------------------------------------------------------------------------------------
// Atılan ertelenen değişikliğin görünürlüğü ve yeniden uygulanması (üçüncü tur A1, A4, A5, A6, A8)
// -------------------------------------------------------------------------------------------------

fn konum() -> AjandaBolgeKonumu {
    AjandaBolgeKonumu { enlem_e6: 41_015_000, boylam_e6: 28_979_000, yaricap_m: 150 }
}

/// Fotoğrafın üstverisi (telefon bugün ek dosyası üretmez: yalnız kayıttaki üstveri).
fn foto() -> AjandaEki {
    AjandaEki {
        ek_id: "ek_01".into(),
        mime: "image/jpeg".into(),
        bayt: 182_044,
        genislik: Some(1600),
        yukseklik: Some(1200),
        ozet: "a".repeat(64),
        kapak: true,
        olusturma_ms: SIMDI,
    }
}

/// Doğrudan SQL (test tetikleyicileri: depo hatasını belli bir adımda üretmek için).
fn sql(h: &Hat, s: &str) {
    rusqlite::Connection::open(&h.yol).unwrap().execute_batch(s).unwrap();
}

/// A1: kullanıcı kayda konum ve fotoğraf ekler, servis v2 kalır, "hepsini at"a basar. Ret listesinde neyin
/// atıldığı görünür (`v3_degisikligi`: konan alanlar ve kaldırılanlar). Eski serviste yeniden uygulanmaz (C1:
/// PC'nin v3 hali bilinmez); servis güncellenip v3'te eşitlenince `ertelenen_geri_al` onu yeniden uygular: girdi
/// listeden çıkar, yalnız değişecek alanlar yeni bir işlemle PC'ye gider.
#[test]
fn atilan_ertelenen_degisiklik_gorunur_ve_yeniden_uygulanir() {
    let mut h = Hat::yeni("erteleme-geri-al");
    let a = v2ye_inen_kurulum(&mut h);
    let v3 = V3Degisikligi {
        bolge: Alan::Deger("Ev".into()),
        bolge_konumu: Alan::Deger(konum()),
        varis: Alan::Kaldir,
        ekler: Alan::Deger(vec![foto()]),
        ..Default::default()
    };
    kuyruga_yaz(&h, "i_v3", &yalniz_v3(&a, v3));
    v2de_baglan(&mut h);
    assert_eq!(h.c.ertelenenleri_at(None).unwrap(), 1);
    assert!(kayit(&h, &a).v3.bos_mu(), "atılan değer görünmez");
    let ret = h.c.ret_listesi().unwrap();
    assert_eq!(ret.len(), 1);
    let beklenen = V3DegisiklikOzeti {
        konan: V3Alanlari { bolge: Some("Ev".into()), bolge_konumu: Some(konum()), ekler: vec![foto()], ..Default::default() },
        kaldirilan: vec!["varis".into()],
    };
    assert_eq!(
        (ret[0].islem_id.as_str(), ret[0].ertelenen_atildi, ret[0].ulasmis_olabilir, ret[0].v3_degisikligi.as_ref()),
        ("i_v3", true, false, Some(&beklenen)),
        "neyin atıldığı görünür"
    );

    // Eski serviste yeniden uygulanmaz (C1): telefon PC'nin v3 halini bilmez, değişiklik kuyrukta beklerken
    // PC'de sonradan değişen alanı görmeden ezebilirdi. Girdi kalır, hiçbir şey değişmez.
    assert!(matches!(h.c.ertelenen_geri_al("i_v3".into()), Err(CekirdekHatasi::GecersizDurum { .. })));
    assert!(matches!(h.c.ertelenen_geri_al_onayli("i_v3".into(), String::new()), Err(CekirdekHatasi::GecersizDurum { .. })));
    assert_eq!(h.c.ret_listesi().unwrap().len(), 1);
    assert!(depo(&h).kuyruk().unwrap().is_empty());
    assert!(kayit(&h, &a).v3.bos_mu());

    // Servis güncellenip v3'te eşitlenince: ret listesinden çıkar, yeni bir işlem olarak kuyruğa girer ve gider.
    v3e_gec(&mut h);
    let uygulanan = h.pc.uygulanan.len();
    h.gozlemci.al();
    let s = h.c.ertelenen_geri_al_denetimli("i_v3".into(), false).unwrap();
    let adlar = |l: &[&str]| l.iter().map(|s| s.to_string()).collect::<Vec<_>>();
    assert_eq!(
        s,
        ErtelenenGeriAlma {
            bulundu: true,
            uygulandi: true,
            degisen: adlar(&["bolge", "bolge_konumu", "ekler"]),
            cakisan: vec![],
            birlesen: vec![],
            ..Default::default()
        },
        "varış zaten yoktu: kaldırılması değişen sayılmaz"
    );
    let degisimler = h.gozlemci.al();
    assert!(degisimler.iter().any(|d| d.ret_listesi && d.baglanti && d.kayitlar.contains(&a)), "{degisimler:?}");
    h.pompala();
    assert!(h.c.ret_listesi().unwrap().is_empty());
    let yeni = &h.pc.uygulanan[uygulanan..];
    assert!(yeni.len() == 1 && yeni[0] != "i_v3" && yeni[0].starts_with("i_"), "yeni işlem: {yeni:?}");
    assert!(!h.c.ertelenen_geri_al("i_v3".into()).unwrap(), "listede yok: etkisiz");
    assert_eq!(h.c.ertelenen_geri_al_denetimli("i_v3".into(), false).unwrap(), ErtelenenGeriAlma::default());
    let pc = &h.pc.d.kayitlar[&a];
    assert_eq!((pc.v3.bolge.as_deref(), pc.v3.bolge_konumu, pc.v3.ekler.clone()), (Some("Ev"), Some(konum()), vec![foto()]));
    assert_eq!(&kayit(&h, &a), pc);
    let d = h.c.baglanti_durumu().unwrap();
    assert_eq!((d.kuyrukta, d.ertelenen_islem, d.ret_listesinde), (0, 0, 0));
    assert!(depo(&h).kuyruk().unwrap().is_empty());
}

/// A1: `ertelenen_geri_al`'ın sınırları: yalnız atılmış ertelenen değişikliğin girdisi (servisin reddettiği
/// işlem `GecersizGirdi`: onun yolu düzeltme formudur), silinmiş kayda uygulanmaz (`GecersizDurum`, girdi
/// kalır), geçersiz kimlik reddedilir. Koparmadan sonra (yerel kip) değişiklik doğrudan yerel gerçeğe uygulanır.
#[test]
fn ertelenen_geri_al_sinirlari_ve_yerel_kip() {
    let mut h = Hat::yeni("erteleme-geri-al-sinir");
    let a = v2ye_inen_kurulum(&mut h);
    kuyruga_yaz(&h, "i_v3", &yalniz_v3(&a, simge("ev")));
    v2de_baglan(&mut h);
    // Ertelenenin arkasındaki v2 düzenlemesi öne geçer; servis onu reddeder.
    h.pc.gecersiz.insert(a.clone());
    h.c.duzenle(a.clone(), None, govde("A2", None)).unwrap();
    h.pompala();
    h.pc.gecersiz.clear();
    let servis_reddi = h.c.ret_listesi().unwrap();
    assert_eq!(servis_reddi.len(), 1);
    assert!(!servis_reddi[0].ertelenen_atildi && servis_reddi[0].v3_degisikligi.is_none());
    let red = servis_reddi[0].islem_id.clone();
    assert!(matches!(h.c.ertelenen_geri_al(red.clone()), Err(CekirdekHatasi::GecersizGirdi { .. })));
    assert!(matches!(h.c.ertelenen_geri_al("geçersiz kimlik".into()), Err(CekirdekHatasi::GecersizGirdi { .. })));

    assert_eq!(h.c.ertelenenleri_at(None).unwrap(), 1);
    // Silinmiş kayda yeniden uygulanmaz; girdi kalır.
    h.c.sil(a.clone()).unwrap();
    h.pompala();
    assert!(h.pc.d.kayitlar[&a].silindi);
    assert!(matches!(h.c.ertelenen_geri_al("i_v3".into()), Err(CekirdekHatasi::GecersizDurum { .. })));
    assert_eq!(h.c.ret_listesi().unwrap().len(), 2);
    h.c.geri_yukle(a.clone()).unwrap();
    h.pompala();

    // Koparma ret listesine dokunmaz; yerel kipte değişiklik doğrudan uygulanır, kuyruk yoktur.
    h.c.baglantiyi_kopar().unwrap();
    h.pompala();
    assert_eq!(h.c.kip().unwrap(), CalismaKipi::Yerel);
    assert!(h.c.ertelenen_geri_al("i_v3".into()).unwrap());
    let g = gorunum(&h, &a);
    assert_eq!((g.kayit.silindi, g.kayit.v3.simge.as_deref(), g.bekleyen, g.ertelenen), (false, Some("ev"), false, false));
    assert!(depo(&h).kuyruk().unwrap().is_empty());
    let ret = h.c.ret_listesi().unwrap();
    assert_eq!(ret.iter().map(|r| r.islem_id.as_str()).collect::<Vec<_>>(), [red.as_str()], "yalnız servis reddi kaldı");
}

/// A4: v3'te bütün olarak yollanmış, sonucu gelmeden kopmuş karma satır servis v2'ye inince atılırsa ret
/// girdisi `ulasmis_olabilir` taşır: servis onu uygulamış olabilir, "gönderilmeden atıldı" denmez. v2 kısmı
/// aynı kimlikle gider ve servisin önbelleğinden döner (PC'de v3 değeri gerçekten duruyor). Yollanmamış
/// satırın girdisi işaretsizdir.
#[test]
fn yollanmis_karma_satir_atilinca_ulasmis_olabilir_isaretlenir() {
    let mut h = Hat::yeni("erteleme-at-yollanmis");
    h.eslestir();
    let a = h.c.ekle(govde("A", None), GirdiYolu::Elle).unwrap();
    h.pompala();
    h.kopar();
    kuyruga_yaz(&h, "i_karma", &guncelle(&a, AjandaDegisiklik { baslik: Some("A2".into()), v3: simge("ev"), ..Default::default() }));
    h.sureci_oldur_ve_ac();
    h.pc.yanitsiz_kopar = 1;
    h.baglan();
    assert_eq!(h.pc.d.kayitlar[&a].v3.simge.as_deref(), Some("ev"), "v3'te bütün olarak uygulandı");
    h.pc.surum_kumesi(&[2]);
    h.baglan();
    h.baglan();
    assert_eq!(h.pc.acilislar.last(), Some(&("hello", 2)));
    let uygulanan = h.pc.uygulanan.len();

    assert_eq!(h.c.ertelenenleri_at(Some(a.clone())).unwrap(), 1);
    h.pompala();
    assert_eq!(h.pc.uygulanan.len(), uygulanan, "v2 kısmı aynı kimlikle gitti, önbellekten döndü");
    assert!(depo(&h).kuyruk().unwrap().is_empty());
    let ret = h.c.ret_listesi().unwrap();
    assert_eq!(ret.len(), 1);
    let r = &ret[0];
    assert!(r.ertelenen_atildi && r.ulasmis_olabilir && r.islem_id != "i_karma", "{r:?}");
    assert_eq!(r.neden, KuyrukRetNedeni::TeslimEdilemedi);
    assert_eq!(r.v3_degisikligi.as_ref().and_then(|o| o.konan.simge.as_deref()), Some("ev"));
    assert_eq!(h.pc.d.kayitlar[&a].v3.simge.as_deref(), Some("ev"), "gerçekten ulaşmıştı");

    // Hiç yollanmamış satır.
    h.kopar();
    kuyruga_yaz(&h, "i_yeni", &yalniz_v3(&a, simge("is")));
    h.sureci_oldur_ve_ac();
    assert_eq!(h.c.ertelenenleri_at(None).unwrap(), 1);
    let ret = h.c.ret_listesi().unwrap();
    let yeni = ret.iter().find(|r| r.islem_id == "i_yeni").expect("girdi");
    assert!(yeni.ertelenen_atildi && !yeni.ulasmis_olabilir, "{yeni:?}");
}

/// A8: yolda (yollanmış, sonucu beklenen) satır varken atma: yoldaki satıra dokunulmaz (kimlik, işlem, yollanmış
/// hal aynı), yeni işlem yollanmaz; ertelenen v3 kalanı ret listesine geçer. Sonuç gelmeden kopulursa yoldaki
/// satır aynı kimlikle yeniden gider, ardından serbest kalan silme.
#[test]
fn yoldaki_satir_varken_atma_ona_dokunmaz() {
    let mut h = Hat::yeni("erteleme-at-yolda");
    let a = v2ye_inen_kurulum(&mut h);
    kuyruga_yaz(&h, "i_karma", &guncelle(&a, AjandaDegisiklik { baslik: Some("A2".into()), v3: simge("ev"), ..Default::default() }));
    h.pc.islem_yut = 1;
    v2de_baglan(&mut h);
    let kuyruk = depo(&h).kuyruk().unwrap();
    assert_eq!(kuyruk.len(), 2, "bölündü: v2 kısmı yolda, v3 kalanı arkasında");
    let yolda = kuyruk[0].clone();
    assert!(yolda.yollandi && yolda.islem_id == "i_karma" && !yolda.islem_json.contains("simge"), "{yolda:?}");
    h.c.sil(a.clone()).unwrap();
    h.pompala();

    assert_eq!(h.c.ertelenenleri_at(None).unwrap(), 1);
    let b = h.baglanti.as_ref().expect("bağlantı");
    assert!(b.tasima.giden.lock().unwrap().is_empty(), "yolda işlem varken yeni işlem yollanmadı");
    let kuyruk = depo(&h).kuyruk().unwrap();
    assert_eq!(kuyruk.len(), 2, "yoldaki satır ve serbest kalan silme");
    assert_eq!(kuyruk[0], yolda, "yoldaki satır olduğu gibi");
    let ret = h.c.ret_listesi().unwrap();
    assert_eq!(ret.len(), 1);
    assert!(ret[0].ertelenen_atildi && !ret[0].ulasmis_olabilir && ret[0].islem_id != "i_karma");

    h.kopar();
    let once = h.pc.uygulanan.len();
    h.baglan();
    assert_eq!(h.pc.acilislar.last(), Some(&("hello", 2)));
    assert_eq!(h.pc.uygulanan[once..].first().map(String::as_str), Some("i_karma"), "yoldaki önce, aynı kimlikle");
    assert_eq!(h.pc.uygulanan.len(), once + 2);
    let pc = &h.pc.d.kayitlar[&a];
    assert_eq!((pc.baslik.as_str(), pc.silindi, pc.v3.simge.as_deref()), ("A2", true, None));
    assert_eq!(&kayit(&h, &a), pc);
    assert!(depo(&h).kuyruk().unwrap().is_empty());
}

/// A8: atma tek SQLite işlemidir. Yarıda hata olursa (ikinci ret girdisi yazılamaz; ilk satır yerinde v2
/// kısmına yazılmıştı) hiçbir şey değişmez: ret listesi boş, kuyruk aynı, kayıt aynı haliyle görünür, sayılar
/// aynı. Hata kalkınca atma baştan ve bütün olarak yapılır.
#[test]
fn yarida_kalan_atma_geri_alinir() {
    let mut h = Hat::yeni("erteleme-at-geri-al");
    let a = v2ye_inen_kurulum(&mut h);
    v2de_baglan(&mut h);
    h.kopar();
    kuyruga_yaz(&h, "i_karma", &guncelle(&a, AjandaDegisiklik { baslik: Some("A2".into()), v3: simge("ev"), ..Default::default() }));
    kuyruga_yaz(&h, "i_v3", &yalniz_v3(&a, V3Degisikligi { bolge: Alan::Deger("Ev".into()), ..Default::default() }));
    h.sureci_oldur_ve_ac();
    assert_eq!(yetenek(&h).ertelenen, 2);
    let kuyruk = depo(&h).kuyruk().unwrap();
    let gorunen = gorunum(&h, &a);
    sql(
        &h,
        "CREATE TRIGGER ikinci_ret BEFORE INSERT ON ret_listesi WHEN (SELECT COUNT(*) FROM ret_listesi) >= 1
         BEGIN SELECT RAISE(ABORT, 'deneme hatası'); END;",
    );
    assert!(h.c.ertelenenleri_at(None).is_err());
    assert!(h.c.ret_listesi().unwrap().is_empty());
    assert_eq!(depo(&h).kuyruk().unwrap(), kuyruk, "yerinde yazılan karma satır dahil geri alındı");
    assert_eq!(gorunum(&h, &a), gorunen);
    assert_eq!(yetenek(&h).ertelenen, 2);

    sql(&h, "DROP TRIGGER ikinci_ret;");
    assert_eq!(h.c.ertelenenleri_at(None).unwrap(), 2);
    assert_eq!(h.c.ret_listesi().unwrap().len(), 2);
    let kuyruk = depo(&h).kuyruk().unwrap();
    assert_eq!(kuyruk.len(), 1);
    assert_eq!((kuyruk[0].islem_id.as_str(), kuyruk[0].islem_json.contains("simge")), ("i_karma", false));
}

/// A6: atma kalıcı olduktan sonra kuyruğun ilerlemesi (serbest kalan silmenin yollanması) hata verse de çağrı
/// başarılı döner: atma yapılmıştır; hata dönseydi kabuk yeniden dener, ikinci çağrı 0 bulurdu. Silme sonraki
/// bağlantıda gider.
#[test]
fn atma_sonrasi_ilerleme_hatasi_cagriyi_dusurmez() {
    let mut h = Hat::yeni("erteleme-at-ilerleme");
    let a = v2ye_inen_kurulum(&mut h);
    kuyruga_yaz(&h, "i_v3", &yalniz_v3(&a, simge("ev")));
    v2de_baglan(&mut h);
    h.c.sil(a.clone()).unwrap();
    h.pompala();
    sql(
        &h,
        "CREATE TRIGGER yollama_hatasi BEFORE UPDATE OF yollandi ON kuyruk WHEN NEW.yollandi = 1
         BEGIN SELECT RAISE(ABORT, 'deneme hatası'); END;",
    );
    assert_eq!(h.c.ertelenenleri_at(None).unwrap(), 1, "atma yapıldı: hata dönmez");
    assert_eq!(h.c.ret_listesi().unwrap().len(), 1);
    let kuyruk = depo(&h).kuyruk().unwrap();
    assert_eq!((kuyruk.len(), kuyruk[0].yollandi), (1, false), "silme yollanamadı");
    h.pompala();
    assert!(!h.pc.d.kayitlar[&a].silindi);

    sql(&h, "DROP TRIGGER yollama_hatasi;");
    h.kopar();
    h.baglan();
    assert!(h.pc.d.kayitlar[&a].silindi, "sonraki bağlantıda gitti");
    assert!(depo(&h).kuyruk().unwrap().is_empty());
}

/// A5: yanıtı hiç gelmeyen geçmiş isteği yukarı denemeyi süresiz bekletmez: yanıt bir dakika (`GECMIS_BEKLEME_MS`)
/// beklenir, sonra istek yanıtsız sayılır (sayfa `ic_hata` ile biter: hatasız boş geçmiş görünmez) ve bağlantı
/// kapanır; sonraki bağlantı en yeni sürümle açılır.
#[test]
fn yanitsiz_gecmis_istegi_yukari_denemesini_suresiz_bekletmez() {
    let mut h = Hat::yeni("erteleme-gecmis-yanitsiz");
    let a = v2ye_inen_kurulum(&mut h);
    v2de_baglan(&mut h);
    h.zaman.ilerlet(SAAT + DK);
    h.c.gecmis_iste(a.clone(), None).unwrap();
    // Yanıt hiç gelmez: istek PC'ye ulaşmadan düşer.
    let b = h.baglanti.as_ref().expect("bağlantı");
    let giden = std::mem::take(&mut *b.tasima.giden.lock().unwrap());
    assert!(giden.iter().any(|f| f.contains("\"gecmis_iste\"")));
    h.zaman.ilerlet(DK / 2);
    assert_eq!(h.c.baglanti_durumu().unwrap().asama, BaglantiAsamasi::Canli, "yanıt bekleniyor");
    assert!(h.c.gecmis(a.clone()).unwrap().expect("sayfa").yukleniyor);
    h.zaman.ilerlet(DK / 2 + 1);
    assert_eq!(h.c.baglanti_durumu().unwrap().asama, BaglantiAsamasi::Kopuk, "yanıtsız istek artık bekletmez");
    h.pompala();
    assert!(h.baglanti.is_none());
    let sayfa = h.c.gecmis(a.clone()).unwrap().expect("sayfa");
    assert_eq!((sayfa.yukleniyor, sayfa.hata), (false, Some(AjandaRetNedeni::IcHata)), "{sayfa:?}");
    h.pc.surum_kumesi(&[2, 3]);
    h.baglan();
    assert!(h.canli_mi());
    assert_eq!(h.pc.acilislar.last(), Some(&("hello", 3)));
}

/// V1 (Kol C ile kesişim): v2 serviste ertelenen simge değişikliği atılır, kullanıcı sonra başlığı değiştirir,
/// dışa aktarır, yeni telefona içe aktarır. Atılan değişiklik ret listesinde aynı haliyle gelir (neden, işaret,
/// v3 özeti, gövde; yedek biçim 3), "yeniden uygula" çalışır ve başlığı eskiye döndürmez; düzeltme formu bu
/// girdiye uygulanmaz (`ret_duzelt` `GecersizGirdi`).
#[test]
fn atilan_ertelenen_degisiklik_yedekten_gecer_ve_geri_alinir() {
    let mut h = Hat::yeni("erteleme-yedek");
    let a = v2ye_inen_kurulum(&mut h);
    kuyruga_yaz(&h, "i_v3", &yalniz_v3(&a, simge("ev")));
    v2de_baglan(&mut h);
    assert_eq!(h.c.ertelenenleri_at(None).unwrap(), 1);
    h.c.duzenle(a.clone(), None, govde("A (yeni başlık)", None)).unwrap();
    h.pompala();
    assert_eq!(h.pc.d.kayitlar[&a].baslik, "A (yeni başlık)");
    let once = h.c.ret_listesi().unwrap();
    assert!(once.len() == 1 && once[0].ertelenen_atildi && once[0].v3_degisikligi.is_some(), "{once:?}");
    let d = h.c.disa_aktar().unwrap();
    assert_eq!((d.ret_yedekte, d.ret_listesinde, d.bicim_surumu), (1, 0, 3));

    let b = Hat::yeni("erteleme-yedek-b");
    let p = b.c.ice_aktarma_onizlemesi(d.belge.clone()).unwrap();
    assert_eq!((p.yeni, p.ret_listesine_gelecek, p.ret_gecersiz, p.ret_sonra_degisen), (1, 1, 0, 0));
    assert!(b.c.ice_aktar(d.belge, Some(p.iz)).unwrap().uygulandi);
    assert_eq!(b.c.ret_listesi().unwrap(), once, "girdi bütünüyle geldi");
    assert!(matches!(b.c.ret_duzelt("i_v3".into(), govde("A (eski)", None)), Err(CekirdekHatasi::GecersizGirdi { .. })));
    assert!(b.c.ertelenen_geri_al("i_v3".into()).unwrap());
    let k = kayit(&b, &a);
    assert_eq!((k.baslik.as_str(), k.v3.simge.as_deref()), ("A (yeni başlık)", Some("ev")));
    assert!(b.c.ret_listesi().unwrap().is_empty());
}

/// Kol C ile R1 kesişimi: atılan girdinin atma izi (`islem_json`'daki `atma_tabani` ve `atma_sonrasi`, L7)
/// yedekten bütünüyle geçer ve yeni telefonda geri almada kullanılır. Kayıtta iki simge değişikliği ertelenip
/// aynı çağrıda atılır (`is`, sonra `ev`): ikincisinin tabanı `is`'tir, ikisinin atma sonrası hali simgesizdir.
/// Yeni telefonda kaydın simgesi yok (atılanlar PC'ye hiç gitmedi).
/// - Yerel kipteki telefonda önce ikincisi: şimdiki simge atma sonrasıyla aynı (atmadan beri değişmedi), sahte
///   çakışma yok, uygulanır (atma sonrası yitseydi taban `is` ile çakışırdı). Sonra birincisi atıldıktan sonra
///   değişmiş alana (`ev`) yazardı: çakışma, hiçbir şey yazılmaz.
/// - v3 servise eşleşmiş (bağlı, canlı) telefonda önce birincisi, sonra ikincisi: ikincinin tabanı (`is`) şimdiki
///   değerdir, çakışmasız uygulanır (taban yitseydi `is` atıldıktan sonra değişmiş sayılır, çakışırdı).
#[test]
fn ice_aktarilan_atilan_girdinin_tabani_geri_almada_kullanilir() {
    let mut h = Hat::yeni("erteleme-yedek-taban");
    let a = v2ye_inen_kurulum(&mut h);
    kuyruga_yaz(&h, "i_is", &yalniz_v3(&a, simge("is")));
    kuyruga_yaz(&h, "i_ev", &yalniz_v3(&a, simge("ev")));
    v2de_baglan(&mut h);
    assert_eq!(h.c.ertelenenleri_at(None).unwrap(), 2);
    let d = h.c.disa_aktar().unwrap();
    assert_eq!((d.ret_yedekte, d.ret_listesinde, d.bicim_surumu), (2, 0, 3));
    let ret_metni = |belge: &str, id: &str| -> String {
        let v: serde_json::Value = serde_json::from_str(belge).unwrap();
        let o = v["retler"].as_array().unwrap().iter().find(|o| o["islem_id"] == id).expect("ret öğesi").clone();
        o["islem_json"].as_str().expect("islem_json").to_string()
    };
    let ev_metni = ret_metni(&d.belge, "i_ev");
    let ev: serde_json::Value = serde_json::from_str(&ev_metni).unwrap();
    assert_eq!(ev["atma_tabani"]["simge"], "is", "{ev_metni}");
    assert!(ev["atma_sonrasi"].is_object() && ev["atma_sonrasi"].get("simge").is_none(), "{ev_metni}");

    // Yeni telefon (yerel kip): atma izi yerel gerçekte de kullanılır; çakışmada hiçbir şey yazılmaz.
    let c = Hat::yeni("erteleme-yedek-taban-c");
    assert_eq!(c.c.kip().unwrap(), CalismaKipi::Yerel);
    assert!(c.ice_aktar_onayla(&d.belge).uygulandi);
    assert!(c.c.ertelenen_geri_al("i_ev".into()).unwrap(), "atma sonrası yedekten geçti: sahte çakışma yok");
    assert_eq!(kayit(&c, &a).v3.simge.as_deref(), Some("ev"));
    cakisma_hatasi(c.c.ertelenen_geri_al("i_is".into()), "simge");
    assert_eq!(kayit(&c, &a).v3.simge.as_deref(), Some("ev"), "çakışmada hiçbir şey yazılmadı");
    let kalan: Vec<String> = c.c.ret_listesi().unwrap().into_iter().map(|r| r.islem_id).collect();
    assert_eq!(kalan, ["i_is"]);

    let mut b = Hat::yeni("erteleme-yedek-taban-b");
    b.eslestir();
    assert!(b.ice_aktar_onayla(&d.belge).uygulandi);
    b.pompala();
    assert!(b.canli_mi());
    // Aynı anda atılan girdilerin sırası yedekten sonra değişebilir (aynı `ts_ms`); içerik aynı.
    let sirali = |mut l: Vec<_>| {
        l.sort_by(|x: &ajanda_cekirdek::kopru::tipler::RetGirdisi, y| x.islem_id.cmp(&y.islem_id));
        l
    };
    assert_eq!(sirali(b.c.ret_listesi().unwrap()), sirali(h.c.ret_listesi().unwrap()), "girdiler bütünüyle geldi");
    let yeniden = b.c.disa_aktar().unwrap();
    assert_eq!(ret_metni(&yeniden.belge, "i_ev"), ev_metni, "taban bayt bayt taşındı");
    assert!(kayit(&b, &a).v3.simge.is_none());

    let s = b.c.ertelenen_geri_al_denetimli("i_is".into(), false).unwrap();
    assert_eq!((s.uygulandi, s.degisen.clone(), s.cakisan.is_empty()), (true, vec!["simge".to_string()], true), "{s:?}");
    b.pompala();
    assert_eq!(b.pc.d.kayitlar[&a].v3.simge.as_deref(), Some("is"));
    let s = b.c.ertelenen_geri_al_denetimli("i_ev".into(), false).unwrap();
    assert_eq!((s.uygulandi, s.degisen.clone(), s.cakisan.is_empty()), (true, vec!["simge".to_string()], true), "{s:?}");
    b.pompala();
    assert_eq!(b.pc.d.kayitlar[&a].v3.simge.as_deref(), Some("ev"));
    assert_eq!(&kayit(&b, &a), &b.pc.d.kayitlar[&a]);
    assert!(b.c.ret_listesi().unwrap().is_empty());
}

// -------------------------------------------------------------------------------------------------
// Yeniden uygulama ve atıldıktan sonraki değişiklikler (dördüncü tur C1, C2, C6)
// -------------------------------------------------------------------------------------------------

/// Asistanın PC'de eklediği ikinci fotoğraf (kapaksız: kayıtta en çok bir kapak).
fn foto_b() -> AjandaEki {
    AjandaEki { ek_id: "ek_02".into(), ozet: "b".repeat(64), kapak: false, ..foto() }
}

fn ekler(l: Vec<AjandaEki>) -> V3Degisikligi {
    V3Degisikligi { ekler: Alan::Deger(l), ..Default::default() }
}

/// Eski yüzeyin çakışma hatası: `GecersizDurum`, mesajı çakışan alanı adıyla söyler.
fn cakisma_hatasi(s: Result<bool, CekirdekHatasi>, alan: &str) {
    match s {
        Err(CekirdekHatasi::GecersizDurum { mesaj }) => assert!(mesaj.contains("atıldıktan sonra") && mesaj.contains(alan), "{mesaj}"),
        s => panic!("{s:?}"),
    }
}

/// v2 serviste `i_v3` (yalnız v3 değişikliği) ertelenir ve atılır; servis güncellenir, v3'te eşitlenilir.
fn atilip_v3e_gecilen(h: &mut Hat, v3: V3Degisikligi) -> String {
    let a = v2ye_inen_kurulum(h);
    kuyruga_yaz(h, "i_v3", &yalniz_v3(&a, v3));
    v2de_baglan(h);
    assert_eq!(h.c.ertelenenleri_at(None).unwrap(), 1);
    v3e_gec(h);
    a
}

/// C1, fotoğraf senaryosu: kullanıcı A fotoğrafını ekler, servis v2 olduğu için ertelenir, kullanıcı atar; servis
/// v3'e güncellenir, PC'de asistan B fotoğrafını ekler; kullanıcı "Yeniden uygula"ya basar. B düşmez: liste
/// birleşir (atıldıktan sonra eklenen öğe kalır, değişikliğin eklediği arkasına girer).
#[test]
fn geri_alma_atildiktan_sonra_pcde_eklenen_fotografi_dusurmez() {
    let mut h = Hat::yeni("erteleme-geri-al-foto");
    let a = atilip_v3e_gecilen(&mut h, ekler(vec![foto()]));
    let k = h.pc.disaridan_degistir(&a, |k| k.v3.ekler = vec![foto_b()]);
    h.pc_degisti(k);
    assert_eq!(kayit(&h, &a).v3.ekler, vec![foto_b()], "telefon PC'nin halini gördü");

    assert!(h.c.ertelenen_geri_al("i_v3".into()).unwrap());
    h.pompala();
    assert!(h.c.ret_listesi().unwrap().is_empty());
    let pc = &h.pc.d.kayitlar[&a];
    assert_eq!(pc.v3.ekler, vec![foto_b(), foto()], "B kaldı, A eklendi");
    assert_eq!(&kayit(&h, &a), pc);
}

/// C1: atıldıktan sonra kuyruğa giren ve hâlâ sonucu gelmemiş kullanıcı değişikliği de ezilmez: geri alma görünen
/// hale (kuyruk dahil) göre birleştirir. Değişiklik yolda kalır (PC yanıtlamaz), bağlantı kopar, sonra sırayla gider.
#[test]
fn geri_alma_bekleyen_kullanici_degisikligini_ezmez() {
    let mut h = Hat::yeni("erteleme-geri-al-bekleyen");
    let a = atilip_v3e_gecilen(&mut h, ekler(vec![foto()]));
    h.kopar();
    kuyruga_yaz(&h, "i_sonra", &yalniz_v3(&a, ekler(vec![foto_b()])));
    h.sureci_oldur_ve_ac();
    // PC'de başka bir alan değişir: telafi kaydı getirir, görünen hal kuyrukla yeniden hesaplanır.
    h.pc.disaridan_degistir(&a, |k| k.baslik = "A3".into());
    h.pc.islem_yut = 1;
    h.baglan();
    assert!(h.canli_mi());
    assert!(h.pc.d.kayitlar[&a].v3.ekler.is_empty(), "PC'ye ulaşmadı");
    let g = gorunum(&h, &a);
    assert_eq!((g.kayit.v3.ekler.clone(), g.bekleyen), (vec![foto_b()], true));

    assert!(h.c.ertelenen_geri_al("i_v3".into()).unwrap());
    assert_eq!(kayit(&h, &a).v3.ekler, vec![foto_b(), foto()]);
    h.kopar();
    h.baglan();
    assert!(h.canli_mi());
    let pc = &h.pc.d.kayitlar[&a];
    assert_eq!(pc.v3.ekler, vec![foto_b(), foto()], "bekleyen değişiklik ezilmedi");
    assert_eq!(&kayit(&h, &a), pc);
}

/// C1: atıldıktan sonra PC'de değişen tekil alan sessizce ezilmez: eski yüzey (`ertelenen_geri_al`) hiçbir şey
/// yapmadan `GecersizDurum` döner, girdi kalır, PC'deki değer durur.
#[test]
fn geri_alma_atildiktan_sonra_degisen_alani_sessizce_ezmez() {
    let mut h = Hat::yeni("erteleme-geri-al-simge");
    let a = atilip_v3e_gecilen(&mut h, simge("ev"));
    let k = h.pc.disaridan_degistir(&a, |k| k.v3.simge = Some("is".into()));
    h.pc_degisti(k);
    let uygulanan = h.pc.uygulanan.len();

    cakisma_hatasi(h.c.ertelenen_geri_al("i_v3".into()), "simge");
    h.pompala();
    assert_eq!(h.pc.uygulanan.len(), uygulanan, "hiçbir işlem gitmedi");
    assert_eq!(h.pc.d.kayitlar[&a].v3.simge.as_deref(), Some("is"));
    assert_eq!(kayit(&h, &a).v3.simge.as_deref(), Some("is"));
    assert!(depo(&h).kuyruk().unwrap().is_empty());
    assert_eq!(h.c.ret_listesi().unwrap().len(), 1, "girdi kaldı");
}

/// C1, `ulasmis_olabilir`: v3'te yollanıp PC'de uygulanmış, sonra atılmış karma satır. PC'de o alan sonradan
/// değiştiyse yeniden uygulama onu ezmez; değişmediyse değer zaten PC'dedir: hiçbir işlem gitmeden girdi çıkar.
#[test]
fn ulasmis_olabilir_girdisi_de_korunur() {
    let kur = |ad: &str| {
        let mut h = Hat::yeni(ad);
        h.eslestir();
        let a = h.c.ekle(govde("A", None), GirdiYolu::Elle).unwrap();
        h.pompala();
        h.kopar();
        kuyruga_yaz(&h, "i_karma", &guncelle(&a, AjandaDegisiklik { baslik: Some("A2".into()), v3: simge("ev"), ..Default::default() }));
        h.sureci_oldur_ve_ac();
        h.pc.yanitsiz_kopar = 1;
        h.baglan();
        assert_eq!(h.pc.d.kayitlar[&a].v3.simge.as_deref(), Some("ev"));
        h.pc.surum_kumesi(&[2]);
        h.baglan();
        h.baglan();
        assert_eq!(h.c.ertelenenleri_at(Some(a.clone())).unwrap(), 1);
        h.pompala();
        let ret = h.c.ret_listesi().unwrap();
        assert!(ret[0].ulasmis_olabilir);
        let id = ret[0].islem_id.clone();
        v3e_gec(&mut h);
        (h, a, id)
    };

    // PC'de değişti: ezilmez.
    let (mut h, a, id) = kur("erteleme-geri-al-ulasmis");
    let k = h.pc.disaridan_degistir(&a, |k| k.v3.simge = Some("is".into()));
    h.pc_degisti(k);
    cakisma_hatasi(h.c.ertelenen_geri_al(id.clone()), "simge");
    h.pompala();
    assert_eq!(h.pc.d.kayitlar[&a].v3.simge.as_deref(), Some("is"));
    assert_eq!(h.c.ret_listesi().unwrap().len(), 1);

    // Değişmedi: değer zaten PC'de; yeni işlem yollanmaz, girdi çıkar.
    let (mut h, a, id) = kur("erteleme-geri-al-ulasmis-ayni");
    let uygulanan = h.pc.uygulanan.len();
    assert!(h.c.ertelenen_geri_al(id).unwrap());
    h.pompala();
    assert_eq!(h.pc.uygulanan.len(), uygulanan, "işlem gitmedi");
    assert!(depo(&h).kuyruk().unwrap().is_empty());
    assert!(h.c.ret_listesi().unwrap().is_empty());
    assert_eq!(h.pc.d.kayitlar[&a].v3.simge.as_deref(), Some("ev"));
}

/// C1, yerel kip: koparmadan önce PC'de eklenen fotoğraf yerel gerçekte durur; yeniden uygulama onu düşürmez.
#[test]
fn yerel_kipte_geri_alma_fotografi_dusurmez() {
    let mut h = Hat::yeni("erteleme-geri-al-yerel-foto");
    let a = atilip_v3e_gecilen(&mut h, ekler(vec![foto()]));
    let k = h.pc.disaridan_degistir(&a, |k| k.v3.ekler = vec![foto_b()]);
    h.pc_degisti(k);
    h.c.baglantiyi_kopar().unwrap();
    h.pompala();
    assert_eq!(h.c.kip().unwrap(), CalismaKipi::Yerel);

    assert!(h.c.ertelenen_geri_al("i_v3".into()).unwrap());
    assert_eq!(kayit(&h, &a).v3.ekler, vec![foto_b(), foto()]);
    assert!(h.c.ret_listesi().unwrap().is_empty());
}

/// C1, açık bildirim: atıldıktan sonra PC'de değişen tekil alanı `ertelenen_geri_al_denetimli` adıyla söyler,
/// `zorla` yanlışken hiçbir şey yapmaz; kullanıcı yine de isterse (`zorla`) değişikliğin değeri yazılır.
#[test]
fn denetimli_geri_alma_cakismayi_bildirir_zorla_yazar() {
    let mut h = Hat::yeni("erteleme-geri-al-denetimli");
    let a = atilip_v3e_gecilen(&mut h, simge("ev"));
    let k = h.pc.disaridan_degistir(&a, |k| k.v3.simge = Some("is".into()));
    h.pc_degisti(k);
    h.gozlemci.al();

    let s = h.c.ertelenen_geri_al_denetimli("i_v3".into(), false).unwrap();
    assert_eq!(
        s,
        ErtelenenGeriAlma {
            bulundu: true,
            uygulandi: false,
            cakisan: vec!["simge".into()],
            onay: s.onay.clone(),
            ..Default::default()
        }
    );
    assert!(!s.onay.is_empty());
    assert!(h.gozlemci.al().is_empty(), "hiçbir şey değişmedi");
    assert_eq!(h.c.ret_listesi().unwrap().len(), 1);

    let s = h.c.ertelenen_geri_al_onayli("i_v3".into(), s.onay).unwrap();
    assert_eq!((s.uygulandi, s.degisen, s.cakisan), (true, vec!["simge".to_string()], vec!["simge".to_string()]));
    h.pompala();
    assert_eq!(h.pc.d.kayitlar[&a].v3.simge.as_deref(), Some("ev"), "kullanıcı bile bile yazdı");
    assert!(h.c.ret_listesi().unwrap().is_empty());
}

/// C1, atma anındaki taban: kullanıcı X fotoğrafını kaldırmıştı (ertelendi, atıldı). Atıldıktan sonra PC'de X
/// değişti ve B eklendi: kaldırma, değişmiş X'i sessizce silmez (çakışma); zorlanırsa X çıkar, B yine kalır.
/// Atıldıktan sonra değişmeyen öğenin kaldırılması çakışma değildir.
#[test]
fn listede_degisiklik_tabana_gore_birlesir() {
    let kur = |ad: &str| {
        let mut h = Hat::yeni(ad);
        h.eslestir();
        let a = h.c.ekle(govde("A", None), GirdiYolu::Elle).unwrap();
        h.pompala();
        let k = h.pc.disaridan_degistir(&a, |k| k.v3.ekler = vec![foto()]);
        h.pc_degisti(k);
        assert_eq!(kayit(&h, &a).v3.ekler, vec![foto()]);
        h.kopar();
        h.pc.surum_kumesi(&[2]);
        kuyruga_yaz(&h, "i_v3", &yalniz_v3(&a, V3Degisikligi { ekler: Alan::Kaldir, ..Default::default() }));
        v2de_baglan(&mut h);
        assert_eq!(h.c.ertelenenleri_at(None).unwrap(), 1);
        v3e_gec(&mut h);
        (h, a)
    };
    let x_degisti = AjandaEki { genislik: Some(800), yukseklik: Some(600), ..foto() };

    let (mut h, a) = kur("erteleme-geri-al-taban");
    let k = h.pc.disaridan_degistir(&a, |k| k.v3.ekler = vec![x_degisti.clone(), foto_b()]);
    h.pc_degisti(k);
    let s = h.c.ertelenen_geri_al_denetimli("i_v3".into(), false).unwrap();
    assert_eq!((s.uygulandi, s.cakisan.clone(), s.birlesen.clone()), (false, vec!["ekler".to_string()], vec!["ekler".to_string()]));
    assert!(matches!(h.c.ertelenen_geri_al("i_v3".into()), Err(CekirdekHatasi::GecersizDurum { .. })));
    let s = h.c.ertelenen_geri_al_onayli("i_v3".into(), s.onay).unwrap();
    assert!(s.uygulandi && s.degisen == ["ekler"], "{s:?}");
    h.pompala();
    assert_eq!(h.pc.d.kayitlar[&a].v3.ekler, vec![foto_b()], "X çıktı, B kaldı");

    // X değişmeden B eklendiyse kaldırma çakışmasız uygulanır.
    let (mut h, a) = kur("erteleme-geri-al-taban-degismeyen");
    let k = h.pc.disaridan_degistir(&a, |k| k.v3.ekler = vec![foto(), foto_b()]);
    h.pc_degisti(k);
    let s = h.c.ertelenen_geri_al_denetimli("i_v3".into(), false).unwrap();
    assert_eq!((s.uygulandi, s.cakisan.is_empty(), s.birlesen.clone()), (true, true, vec!["ekler".to_string()]));
    h.pompala();
    assert_eq!(h.pc.d.kayitlar[&a].v3.ekler, vec![foto_b()]);
    assert_eq!(&kayit(&h, &a), &h.pc.d.kayitlar[&a]);
}

/// C6: ret satırının işlemi başka bir kaydınsa (bozuk ya da elle değişmiş satır) yeniden uygulanmaz: hiçbir kayda
/// yazılmaz, girdi kalır.
#[test]
fn geri_alma_islemin_kaydini_satirla_dogrular() {
    let mut h = Hat::yeni("erteleme-geri-al-kimlik");
    h.eslestir();
    let a = h.c.ekle(govde("A", None), GirdiYolu::Elle).unwrap();
    let b = h.c.ekle(govde("B", None), GirdiYolu::Elle).unwrap();
    h.pompala();
    let islem = yalniz_v3(&b, simge("ev")).json().to_string();
    rusqlite::Connection::open(&h.yol)
        .unwrap()
        .execute(
            "INSERT INTO ret_listesi (islem_id, kayit_id, islem_json, neden, ts_ms) VALUES ('i_tutarsiz', ?1, ?2, 'ertelenen_atildi', ?3)",
            rusqlite::params![a, islem, SIMDI],
        )
        .unwrap();
    match h.c.ertelenen_geri_al("i_tutarsiz".into()) {
        Err(CekirdekHatasi::GecersizDurum { mesaj }) => assert!(mesaj.contains("tutarsız"), "{mesaj}"),
        s => panic!("{s:?}"),
    }
    h.pompala();
    assert!(depo(&h).kuyruk().unwrap().is_empty());
    assert!(kayit(&h, &a).v3.bos_mu() && kayit(&h, &b).v3.bos_mu());
    assert!(h.pc.d.kayitlar[&a].v3.bos_mu() && h.pc.d.kayitlar[&b].v3.bos_mu());
    assert_eq!(h.c.ret_listesi().unwrap().len(), 1);
}

/// C2, bağlı kip: yeniden uygulama tek SQLite işlemidir. Kuyruğa yazım yarıda hata verirse hiçbir şey değişmez
/// (girdi listede, kuyruk boş, kayıt aynı); hata kalkınca bütün olarak yapılır.
#[test]
fn bagli_kipte_yarida_kalan_geri_alma_geri_alinir() {
    let mut h = Hat::yeni("erteleme-geri-al-yarida");
    let a = atilip_v3e_gecilen(&mut h, simge("ev"));
    let gorunen = gorunum(&h, &a);
    sql(&h, "CREATE TRIGGER kuyruk_hatasi BEFORE INSERT ON kuyruk BEGIN SELECT RAISE(ABORT, 'deneme hatası'); END;");
    assert!(h.c.ertelenen_geri_al("i_v3".into()).is_err());
    h.pompala();
    assert_eq!(h.c.ret_listesi().unwrap().len(), 1, "girdi silinmedi");
    assert!(depo(&h).kuyruk().unwrap().is_empty());
    assert_eq!(gorunum(&h, &a), gorunen);
    assert!(h.pc.d.kayitlar[&a].v3.simge.is_none());

    sql(&h, "DROP TRIGGER kuyruk_hatasi;");
    assert!(h.c.ertelenen_geri_al("i_v3".into()).unwrap());
    h.pompala();
    assert!(h.c.ret_listesi().unwrap().is_empty());
    assert!(depo(&h).kuyruk().unwrap().is_empty());
    assert_eq!(h.pc.d.kayitlar[&a].v3.simge.as_deref(), Some("ev"));
}

/// C1: bağlantı yokken (telefonun bildiği hal eskimiş olabilir, değişiklik bağlanana dek beklerken PC'de değişen
/// alanı ezebilirdi) yeniden uygulama yapılmaz; girdi kalır. Bağlanınca yapılır.
#[test]
fn bagli_kipte_baglanti_yokken_geri_alinmaz() {
    let mut h = Hat::yeni("erteleme-geri-al-kopuk");
    let a = atilip_v3e_gecilen(&mut h, simge("ev"));
    h.kopar();
    match h.c.ertelenen_geri_al("i_v3".into()) {
        Err(CekirdekHatasi::GecersizDurum { mesaj }) => assert!(mesaj.contains("canlı değil"), "{mesaj}"),
        s => panic!("{s:?}"),
    }
    assert!(depo(&h).kuyruk().unwrap().is_empty());
    assert_eq!(h.c.ret_listesi().unwrap().len(), 1);
    h.baglan();
    assert!(h.c.ertelenen_geri_al("i_v3".into()).unwrap());
    h.pompala();
    assert_eq!(h.pc.d.kayitlar[&a].v3.simge.as_deref(), Some("ev"));
}

/// C2, yerel kip: yerel yazar kendi işlemini açtığı için yazım ve girdinin silinmesi iki adımdır. Silme hata
/// verirse değişiklik yazılmış, girdi kalmıştır; yeniden denemek güvenlidir: aynı değer yeniden yazılmaz (yerel
/// geçmişe ikinci satır girmez), yalnız girdi çıkar.
#[test]
fn yerel_kipte_yarida_kalan_geri_alma_yeniden_denenebilir() {
    let mut h = Hat::yeni("erteleme-geri-al-yerel-yarida");
    let a = atilip_v3e_gecilen(&mut h, simge("ev"));
    h.c.baglantiyi_kopar().unwrap();
    h.pompala();
    let gecmis_sayisi = || -> i64 {
        rusqlite::Connection::open(&h.yol)
            .unwrap()
            .query_row("SELECT COUNT(*) FROM yerel_gecmis WHERE kayit_id = ?1", [&a], |r| r.get(0))
            .unwrap()
    };
    let once = gecmis_sayisi();
    sql(&h, "CREATE TRIGGER ret_silme_hatasi BEFORE DELETE ON ret_listesi BEGIN SELECT RAISE(ABORT, 'deneme hatası'); END;");
    assert!(h.c.ertelenen_geri_al("i_v3".into()).is_err());
    assert_eq!(kayit(&h, &a).v3.simge.as_deref(), Some("ev"), "yazım kalıcı");
    assert_eq!(h.c.ret_listesi().unwrap().len(), 1, "girdi kaldı");
    assert_eq!(gecmis_sayisi(), once + 1);

    sql(&h, "DROP TRIGGER ret_silme_hatasi;");
    let s = h.c.ertelenen_geri_al_denetimli("i_v3".into(), false).unwrap();
    assert_eq!((s.uygulandi, s.degisen.is_empty(), s.cakisan.is_empty()), (true, true, true), "{s:?}");
    assert!(h.c.ret_listesi().unwrap().is_empty());
    assert_eq!(gecmis_sayisi(), once + 1, "yeniden yazılmadı");
    assert_eq!(kayit(&h, &a).v3.simge.as_deref(), Some("ev"));
}

/// C5: v3 bağlantıda (yukarı deneme yokken) yanıtı kaybolan geçmiş isteği sayfayı süresiz "yükleniyor"da
/// bırakmaz: bir dakika sonra ilk köprü çağrısında `ic_hata` ile biter; bağlantı açık kalır. Kabuk o anı
/// `gecmis_bekleme_ms`'ten bilir.
#[test]
fn v3_baglantida_kaybolan_gecmis_yaniti_yukleniyorda_kalmaz() {
    let mut h = Hat::yeni("erteleme-gecmis-v3-kayip");
    h.eslestir();
    let a = h.c.ekle(govde("A", None), GirdiYolu::Elle).unwrap();
    h.pompala();
    let an = h.zaman.simdi_ms();
    h.c.gecmis_iste(a.clone(), None).unwrap();
    let b = h.baglanti.as_ref().expect("bağlantı");
    let giden = std::mem::take(&mut *b.tasima.giden.lock().unwrap());
    assert!(giden.iter().any(|f| f.contains("\"gecmis_iste\"")));
    assert_eq!(h.c.baglanti_durumu().unwrap().gecmis_bekleme_ms, Some(an + DK));
    h.zaman.ilerlet(DK - 1);
    assert!(h.c.gecmis(a.clone()).unwrap().expect("sayfa").yukleniyor, "henüz bekleniyor");

    h.zaman.ilerlet(1);
    h.gozlemci.al();
    let d = h.c.baglanti_durumu().unwrap();
    assert_eq!((d.asama, d.gecmis_bekleme_ms), (BaglantiAsamasi::Canli, None), "v3'te bağlantı kapanmaz");
    assert!(h.gozlemci.al().iter().any(|d| d.gecmis.contains(&a)), "ekran haber alır");
    let sayfa = h.c.gecmis(a.clone()).unwrap().expect("sayfa");
    assert_eq!((sayfa.yukleniyor, sayfa.hata), (false, Some(AjandaRetNedeni::IcHata)));
    // Yeniden istenebilir; yanıt gelir.
    h.c.gecmis_iste(a.clone(), None).unwrap();
    h.pompala();
    let sayfa = h.c.gecmis(a.clone()).unwrap().expect("sayfa");
    assert_eq!((sayfa.yukleniyor, sayfa.hata), (false, None));
    assert!(!sayfa.satirlar.is_empty());
}

/// C5: saat geri gidince bekleyen geçmiş isteği hemen yanıtsız sayılmaz (yukarı deneme onu düşürüp bağlantıyı
/// kapatmaz); bekleme şimdiki saatten yeniden sayılır ve dolunca istek düşer.
#[test]
fn saat_geri_gidince_gecmis_istegi_hemen_dusmez() {
    let mut h = Hat::yeni("erteleme-gecmis-saat-geri");
    let a = v2ye_inen_kurulum(&mut h);
    v2de_baglan(&mut h);
    h.zaman.ilerlet(SAAT + DK);
    h.c.gecmis_iste(a.clone(), None).unwrap();
    let b = h.baglanti.as_ref().expect("bağlantı");
    b.tasima.giden.lock().unwrap().clear();
    h.zaman.ilerlet(-2 * SAAT);
    let geri = h.zaman.simdi_ms();
    let d = h.c.baglanti_durumu().unwrap();
    assert_eq!(d.asama, BaglantiAsamasi::Canli, "istek beklenir: bağlantı kapanmadı");
    assert_eq!(d.gecmis_bekleme_ms, Some(geri + DK), "bekleme şimdiki saatten");
    assert!(h.c.gecmis(a.clone()).unwrap().expect("sayfa").yukleniyor);

    h.zaman.ilerlet(DK);
    assert_eq!(h.c.baglanti_durumu().unwrap().asama, BaglantiAsamasi::Kopuk, "istek düştü, yukarı deneme yapıldı");
    let sayfa = h.c.gecmis(a.clone()).unwrap().expect("sayfa");
    assert_eq!((sayfa.yukleniyor, sayfa.hata), (false, Some(AjandaRetNedeni::IcHata)));
}

// -------------------------------------------------------------------------------------------------
// Yeniden uygulamada onay, engel ve atma izi (beşinci tur L2-L8)
// -------------------------------------------------------------------------------------------------

fn adlar(l: &[&str]) -> Vec<String> {
    l.iter().map(|s| s.to_string()).collect()
}

fn onayla(h: &Hat, islem_id: &str, onay: &str) -> ErtelenenGeriAlma {
    h.c.ertelenen_geri_al_onayli(islem_id.into(), onay.into()).unwrap()
}

fn on_izle(h: &Hat, islem_id: &str) -> ErtelenenGeriAlma {
    h.c.ertelenen_geri_al_denetimli(islem_id.into(), false).unwrap()
}

/// Kapaksız, birbirinden ayrı ek (`i` kimlikte ve özette).
fn ek(i: u32) -> AjandaEki {
    AjandaEki { ek_id: format!("ek_{i:02}"), ozet: format!("{i:064x}"), kapak: false, ..foto() }
}

/// L2: kullanıcı `cakisan=[simge]`'yi görüp onaylar; arada PC'de `bolge` da değişir. Onay yalnız onaylanan
/// çakışmayı (o andaki değeriyle) kapsar: büyümüş çakışma uygulanmaz (`onay_eskidi`, yeni anahtar), PC'deki
/// değerler durur. Yeni onayla uygulanır. Onaylanan alan yeniden değişirse de onay geçmez. Onaysız zorlama
/// (`ertelenen_geri_al_denetimli(.., true)`) yoktur; bozuk anahtar reddedilir.
#[test]
fn onay_sonrasi_buyuyen_cakisma_uygulanmaz() {
    let kur = |ad: &str| {
        let mut h = Hat::yeni(ad);
        let v3 = V3Degisikligi { simge: Alan::Deger("ev".into()), bolge: Alan::Deger("Ev".into()), ..Default::default() };
        let a = atilip_v3e_gecilen(&mut h, v3);
        let k = h.pc.disaridan_degistir(&a, |k| k.v3.simge = Some("is".into()));
        h.pc_degisti(k);
        let s = on_izle(&h, "i_v3");
        assert_eq!((s.uygulandi, s.cakisan.clone(), s.onay_eskidi), (false, adlar(&["simge"]), false), "{s:?}");
        assert!(!s.onay.is_empty());
        (h, a, s.onay)
    };

    // Çakışma büyüdü: bolge da değişti.
    let (mut h, a, onay) = kur("geri-al-onay-buyudu");
    assert!(matches!(
        h.c.ertelenen_geri_al_denetimli("i_v3".into(), true),
        Err(CekirdekHatasi::GecersizGirdi { alan, .. }) if alan == "zorla"
    ));
    assert!(matches!(
        h.c.ertelenen_geri_al_onayli("i_v3".into(), "bozuk".into()),
        Err(CekirdekHatasi::GecersizGirdi { alan, .. }) if alan == "onay"
    ));
    let k = h.pc.disaridan_degistir(&a, |k| k.v3.bolge = Some("İş".into()));
    h.pc_degisti(k);
    let uygulanan = h.pc.uygulanan.len();
    let s = onayla(&h, "i_v3", &onay);
    assert_eq!((s.uygulandi, s.onay_eskidi, s.cakisan.clone()), (false, true, adlar(&["simge", "bolge"])), "{s:?}");
    assert!(!s.onay.is_empty() && s.onay != onay);
    h.pompala();
    assert_eq!(h.pc.uygulanan.len(), uygulanan, "hiçbir işlem gitmedi");
    let pc = &h.pc.d.kayitlar[&a];
    assert_eq!((pc.v3.simge.as_deref(), pc.v3.bolge.as_deref()), (Some("is"), Some("İş")));
    assert_eq!(h.c.ret_listesi().unwrap().len(), 1, "girdi kaldı");
    // Yeni onayla uygulanır.
    let s = onayla(&h, "i_v3", &s.onay);
    assert_eq!((s.uygulandi, s.degisen.clone(), s.onay.as_str()), (true, adlar(&["simge", "bolge"]), ""), "{s:?}");
    h.pompala();
    let pc = &h.pc.d.kayitlar[&a];
    assert_eq!((pc.v3.simge.as_deref(), pc.v3.bolge.as_deref()), (Some("ev"), Some("Ev")));
    assert!(h.c.ret_listesi().unwrap().is_empty());

    // Onaylanan alan yeniden değişti: küme aynı ama değer başka.
    let (mut h, a, onay) = kur("geri-al-onay-deger");
    let k = h.pc.disaridan_degistir(&a, |k| k.v3.simge = Some("okul".into()));
    h.pc_degisti(k);
    let s = onayla(&h, "i_v3", &onay);
    assert_eq!((s.uygulandi, s.onay_eskidi, s.cakisan.clone()), (false, true, adlar(&["simge"])), "{s:?}");
    h.pompala();
    assert_eq!(h.pc.d.kayitlar[&a].v3.simge.as_deref(), Some("okul"));

    // Çakışma değişmedi: onay geçer.
    let (mut h, a, onay) = kur("geri-al-onay-ayni");
    let s = onayla(&h, "i_v3", &onay);
    assert_eq!((s.uygulandi, s.onay_eskidi, s.degisen.clone()), (true, false, adlar(&["simge", "bolge"])), "{s:?}");
    h.pompala();
    assert_eq!(h.pc.d.kayitlar[&a].v3.simge.as_deref(), Some("ev"));
}

/// L2: çakışma onaydan sonra küçüldüyse (iki alandan biri atma anındaki değerine döndü) onay geçer: kalan çakışma
/// onaylanmıştı.
#[test]
fn onay_sonrasi_kuculen_cakisma_uygulanir() {
    let mut h = Hat::yeni("geri-al-onay-kuculdu");
    let v3 = V3Degisikligi { simge: Alan::Deger("ev".into()), bolge: Alan::Deger("Ev".into()), ..Default::default() };
    let a = atilip_v3e_gecilen(&mut h, v3);
    let k = h.pc.disaridan_degistir(&a, |k| {
        k.v3.simge = Some("is".into());
        k.v3.bolge = Some("İş".into());
    });
    h.pc_degisti(k);
    let s = on_izle(&h, "i_v3");
    assert_eq!(s.cakisan, adlar(&["simge", "bolge"]));
    let k = h.pc.disaridan_degistir(&a, |k| k.v3.bolge = None);
    h.pc_degisti(k);
    let s = onayla(&h, "i_v3", &s.onay);
    assert_eq!((s.uygulandi, s.onay_eskidi, s.cakisan.clone()), (true, false, adlar(&["simge"])), "{s:?}");
    h.pompala();
    let pc = &h.pc.d.kayitlar[&a];
    assert_eq!((pc.v3.simge.as_deref(), pc.v3.bolge.as_deref()), (Some("ev"), Some("Ev")));
}

/// L3: birleşen hal geçersizse (ek sınırı) neden sonuçta adıyla bildirilir (`engeller`), hiçbir şey değişmez,
/// onay verilmez. İki tarafın farklı kapağı engel değildir: servisin kuralıyla değişikliğin kapağı kazanır, PC'nin
/// kapağı düşer; bu, atıldıktan sonra konmuş kapağı ezdiği için çakışmadır (onaysız yazılmaz). Kayıttaki liste
/// düzeltilince yeniden uygulanır.
#[test]
fn birlesen_gecersizse_neden_adiyla_bildirilir() {
    // Taban [], atılan [A (kapak)], şimdiki [B (kapak)].
    let mut h = Hat::yeni("geri-al-kapak");
    let a = atilip_v3e_gecilen(&mut h, ekler(vec![foto()]));
    let b_kapak = AjandaEki { kapak: true, ..foto_b() };
    let k = h.pc.disaridan_degistir(&a, |k| k.v3.ekler = vec![b_kapak.clone()]);
    h.pc_degisti(k);
    let s = on_izle(&h, "i_v3");
    assert_eq!(
        (s.bulundu, s.uygulandi, s.engeller.clone(), s.cakisan.clone(), s.birlesen.clone()),
        (true, false, vec![], adlar(&["ekler"]), adlar(&["ekler"])),
        "{s:?}"
    );
    assert!(!s.onay.is_empty());
    cakisma_hatasi(h.c.ertelenen_geri_al("i_v3".into()), "ekler");
    h.pompala();
    assert_eq!(h.pc.d.kayitlar[&a].v3.ekler, vec![b_kapak]);
    assert_eq!(h.c.ret_listesi().unwrap().len(), 1, "girdi kaldı");
    // Onaylanırsa değişikliğin kapağı kalır, B kapaksız durur.
    let s = onayla(&h, "i_v3", &s.onay);
    assert!(s.uygulandi, "{s:?}");
    h.pompala();
    assert_eq!(h.pc.d.kayitlar[&a].v3.ekler, vec![foto_b(), foto()]);

    // 5 ek atıldı, şimdikinde başka 4 ek var: 9 > `EK_ADET`.
    let mut h = Hat::yeni("geri-al-ek-siniri");
    let a = atilip_v3e_gecilen(&mut h, ekler((1..=5).map(ek).collect()));
    let k = h.pc.disaridan_degistir(&a, |k| k.v3.ekler = (11..=14).map(ek).collect());
    h.pc_degisti(k);
    let s = on_izle(&h, "i_v3");
    assert_eq!((s.uygulandi, s.engeller.clone()), (false, adlar(&["ek_siniri"])), "{s:?}");
    assert_eq!(h.c.ertelenen_geri_al_onayli("i_v3".into(), String::new()).unwrap().engeller, adlar(&["ek_siniri"]));
    assert_eq!(h.c.ret_listesi().unwrap().len(), 1);
    // Çözüm: PC'de bir ek çıkarılır (8 olur).
    let k = h.pc.disaridan_degistir(&a, |k| k.v3.ekler = (11..=13).map(ek).collect());
    h.pc_degisti(k);
    let s = on_izle(&h, "i_v3");
    assert!(s.uygulandi && s.engeller.is_empty(), "{s:?}");
    h.pompala();
    assert_eq!(h.pc.d.kayitlar[&a].v3.ekler.len(), 8);
}

/// L4: bölge konumu bölgeye bağlıdır. Taban {bolge: "Ev", konum yok}, atılan {konum: Ev'in konumu}; atıldıktan
/// sonra PC'de bölge "İş" olur: Ev'in konumu İş'e sessizce yazılmaz (`bolge_konumu` çakışır). Bölge
/// değişmediyse çakışma yoktur.
#[test]
fn bolge_degistiyse_konum_cakisir() {
    let kur = |ad: &str| {
        let mut h = Hat::yeni(ad);
        h.eslestir();
        let a = h.c.ekle(govde("A", None), GirdiYolu::Elle).unwrap();
        h.pompala();
        let k = h.pc.disaridan_degistir(&a, |k| k.v3.bolge = Some("Ev".into()));
        h.pc_degisti(k);
        h.kopar();
        h.pc.surum_kumesi(&[2]);
        kuyruga_yaz(&h, "i_v3", &yalniz_v3(&a, V3Degisikligi { bolge_konumu: Alan::Deger(konum()), ..Default::default() }));
        v2de_baglan(&mut h);
        assert_eq!(h.c.ertelenenleri_at(None).unwrap(), 1);
        v3e_gec(&mut h);
        (h, a)
    };
    let (mut h, a) = kur("geri-al-bolge");
    let k = h.pc.disaridan_degistir(&a, |k| k.v3.bolge = Some("İş".into()));
    h.pc_degisti(k);
    let s = on_izle(&h, "i_v3");
    assert_eq!((s.uygulandi, s.cakisan.clone()), (false, adlar(&["bolge_konumu"])), "{s:?}");
    h.pompala();
    assert_eq!(h.pc.d.kayitlar[&a].v3.bolge_konumu, None);
    // Onaylanırsa yazılır.
    let s = onayla(&h, "i_v3", &s.onay);
    assert!(s.uygulandi, "{s:?}");

    let (h, _) = kur("geri-al-bolge-ayni");
    let s = on_izle(&h, "i_v3");
    assert_eq!((s.uygulandi, s.cakisan.clone(), s.degisen.clone()), (true, vec![], adlar(&["bolge_konumu"])), "{s:?}");
}

/// L5: `ulasmis_olabilir` girdisinde taban gönderimden önceki haldir: servis değişikliği uygulamış, PC sonradan
/// değeri tabana geri çekmiş olabilir. Değişecek her alan çakışma sayılır (sessizce yeniden uygulanmaz).
#[test]
fn ulasmis_olabilir_girdisinde_tabana_donen_alan_cakisir() {
    let mut h = Hat::yeni("geri-al-ulasmis-geri-cekildi");
    h.eslestir();
    let a = h.c.ekle(govde("A", None), GirdiYolu::Elle).unwrap();
    h.pompala();
    h.kopar();
    kuyruga_yaz(&h, "i_karma", &guncelle(&a, AjandaDegisiklik { baslik: Some("A2".into()), v3: simge("ev"), ..Default::default() }));
    h.sureci_oldur_ve_ac();
    h.pc.yanitsiz_kopar = 1;
    h.baglan();
    assert_eq!(h.pc.d.kayitlar[&a].v3.simge.as_deref(), Some("ev"));
    h.pc.surum_kumesi(&[2]);
    h.baglan();
    h.baglan();
    assert_eq!(h.c.ertelenenleri_at(Some(a.clone())).unwrap(), 1);
    h.pompala();
    let ret = h.c.ret_listesi().unwrap();
    assert!(ret[0].ulasmis_olabilir);
    let id = ret[0].islem_id.clone();
    v3e_gec(&mut h);
    // PC'de simge kaldırıldı (tabana döndü).
    let k = h.pc.disaridan_degistir(&a, |k| k.v3.simge = None);
    h.pc_degisti(k);
    let s = on_izle(&h, &id);
    assert_eq!((s.uygulandi, s.cakisan.clone()), (false, adlar(&["simge"])), "{s:?}");
    cakisma_hatasi(h.c.ertelenen_geri_al(id), "simge");
    h.pompala();
    assert_eq!(h.pc.d.kayitlar[&a].v3.simge, None);
}

/// L6: tabanı olmayan (bu sürümden önce atılmış) girdide yalnız öğe çıkaran değişiklik sessizce yutulmaz: atılan
/// [Y] (X'i çıkarıyor), şimdiki [X, Y]. X sonradan eklenmiş de olabilir: çakışmadır, girdi kalır, onayın
/// çıkaracağı öğe adıyla söylenir (`cikan_ekler`); onaylanırsa değişikliğin listesi yazılır.
#[test]
fn tabansiz_girdide_cikarma_yutulmaz() {
    let mut h = Hat::yeni("geri-al-tabansiz-cikarma");
    h.eslestir();
    let a = h.c.ekle(govde("A", None), GirdiYolu::Elle).unwrap();
    h.pompala();
    let k = h.pc.disaridan_degistir(&a, |k| k.v3.ekler = vec![foto(), foto_b()]);
    h.pc_degisti(k);
    let islem = yalniz_v3(&a, ekler(vec![foto_b()])).json().to_string();
    rusqlite::Connection::open(&h.yol)
        .unwrap()
        .execute(
            "INSERT INTO ret_listesi (islem_id, kayit_id, islem_json, neden, ts_ms) VALUES ('i_eski', ?1, ?2, 'ertelenen_atildi', ?3)",
            rusqlite::params![a, islem, SIMDI],
        )
        .unwrap();
    let s = on_izle(&h, "i_eski");
    assert_eq!(
        (s.uygulandi, s.cakisan.clone(), s.cikan_ekler.clone()),
        (false, adlar(&["ekler"]), adlar(&["ek_01"])),
        "{s:?}"
    );
    assert_eq!(h.c.ret_listesi().unwrap().len(), 1, "girdi kaldı");
    let s = onayla(&h, "i_eski", &s.onay);
    assert_eq!((s.uygulandi, s.degisen.clone(), s.cikan_ekler.clone()), (true, adlar(&["ekler"]), adlar(&["ek_01"])), "{s:?}");
    h.pompala();
    assert_eq!(h.pc.d.kayitlar[&a].v3.ekler, vec![foto_b()]);
}

/// L7: aynı kayda birden çok atılmış satır: A1 simge="ev", A2 simge="is". A2 önce geri alınırsa A1'in de atılmış
/// olması sahte çakışma doğurmaz (atma anından beri alan değişmedi). Sırayla (A1, A2) geri almak da çakışmasızdır.
#[test]
fn ayni_kayda_atilan_satirlar_sahte_cakisma_dogurmaz() {
    let kur = |ad: &str| {
        let mut h = Hat::yeni(ad);
        let a = v2ye_inen_kurulum(&mut h);
        kuyruga_yaz(&h, "i_a1", &yalniz_v3(&a, simge("ev")));
        kuyruga_yaz(&h, "i_a2", &yalniz_v3(&a, simge("is")));
        v2de_baglan(&mut h);
        assert_eq!(h.c.ertelenenleri_at(None).unwrap(), 2);
        v3e_gec(&mut h);
        (h, a)
    };
    let (mut h, a) = kur("geri-al-iki-satir");
    let s = on_izle(&h, "i_a2");
    assert_eq!((s.uygulandi, s.cakisan.clone()), (true, vec![]), "{s:?}");
    h.pompala();
    assert_eq!(h.pc.d.kayitlar[&a].v3.simge.as_deref(), Some("is"));
    // A1'i şimdi uygulamak yeni değeri (A2) ezerdi: gerçek çakışma.
    assert_eq!(on_izle(&h, "i_a1").cakisan, adlar(&["simge"]));

    let (mut h, a) = kur("geri-al-iki-satir-sirayla");
    assert!(on_izle(&h, "i_a1").uygulandi);
    let s = on_izle(&h, "i_a2");
    assert_eq!((s.uygulandi, s.cakisan.clone()), (true, vec![]), "{s:?}");
    h.pompala();
    assert_eq!(h.pc.d.kayitlar[&a].v3.simge.as_deref(), Some("is"));
}

/// L8: atılan değişiklik öğe çıkarıyorsa hangisinin çıktığı söylenir: uygulanınca çıkanlar, çakışmada onayın
/// çıkaracakları.
#[test]
fn cikan_ogeler_adiyla_soylenir() {
    let kur = |ad: &str| {
        let mut h = Hat::yeni(ad);
        h.eslestir();
        let a = h.c.ekle(govde("A", None), GirdiYolu::Elle).unwrap();
        h.pompala();
        let k = h.pc.disaridan_degistir(&a, |k| k.v3.ekler = vec![foto()]);
        h.pc_degisti(k);
        h.kopar();
        h.pc.surum_kumesi(&[2]);
        kuyruga_yaz(&h, "i_v3", &yalniz_v3(&a, V3Degisikligi { ekler: Alan::Kaldir, ..Default::default() }));
        v2de_baglan(&mut h);
        assert_eq!(h.c.ertelenenleri_at(None).unwrap(), 1);
        v3e_gec(&mut h);
        (h, a)
    };
    // X değişmeden B eklendi: X çıkar.
    let (mut h, a) = kur("geri-al-cikan");
    let k = h.pc.disaridan_degistir(&a, |k| k.v3.ekler = vec![foto(), foto_b()]);
    h.pc_degisti(k);
    let s = on_izle(&h, "i_v3");
    assert_eq!((s.uygulandi, s.cikan_ekler.clone(), s.cikan_baglantilar.clone()), (true, adlar(&["ek_01"]), vec![]), "{s:?}");

    // X değişti: çakışma; onay X'i çıkaracak.
    let (mut h, a) = kur("geri-al-cikan-cakisma");
    let x_degisti = AjandaEki { genislik: Some(800), yukseklik: Some(600), ..foto() };
    let k = h.pc.disaridan_degistir(&a, |k| k.v3.ekler = vec![x_degisti, foto_b()]);
    h.pc_degisti(k);
    let s = on_izle(&h, "i_v3");
    assert_eq!((s.uygulandi, s.cakisan.clone(), s.cikan_ekler.clone()), (false, adlar(&["ekler"]), adlar(&["ek_01"])), "{s:?}");
    let s = onayla(&h, "i_v3", &s.onay);
    assert_eq!((s.uygulandi, s.cikan_ekler.clone()), (true, adlar(&["ek_01"])), "{s:?}");
}

/// R3: v2 serviste bölünen `ekle`'nin v2 kısmı reddedilirse v3 kalanı servisin hiç doğurmadığı kayda bağlı
/// beklemez: ret girdisi `ekle`'nin tamamıdır (kullanıcının v3 değişikliği ret listesinde görünür), kalan kuyruktan
/// çıkar. Düzeltme v3 alanlarıyla tek bir yeni kayıt doğurur; v3'te `kayit_bulunamadi` ya da kopya kayıt olmaz.
#[test]
fn bolunen_eklenin_reddi_v3_kalanini_da_kapsar() {
    let mut h = Hat::yeni("erteleme-ekle-reddi");
    v2ye_inen_kurulum(&mut h);
    let ekle = AjandaIslem::Ekle {
        kayit_id: "k_yeni".into(),
        govde: govde("Yeni", None),
        v3: V3Alanlari { simge: Some("is".into()), ..Default::default() },
        girdi_yolu: GirdiYolu::Elle,
    };
    kuyruga_yaz(&h, "i_ekle", &ekle);
    h.pc.ekle_reddi = Some(AjandaRetNedeni::KayitSiniri);
    v2de_baglan(&mut h);
    h.pc.ekle_reddi = None;
    assert!(!h.pc.d.kayitlar.contains_key("k_yeni"));
    assert!(depo(&h).kuyruk().unwrap().is_empty(), "v3 kalanı var olmayan kayda bağlı beklemiyor");
    assert_eq!(yetenek(&h).ertelenen, 0);
    let ret = h.c.ret_listesi().unwrap();
    assert_eq!(ret.len(), 1, "{ret:?}");
    assert_eq!(
        (ret[0].islem_id.as_str(), ret[0].kayit_id.as_str(), ret[0].islem, ret[0].neden),
        ("i_ekle", "k_yeni", IslemTuru::Ekle, KuyrukRetNedeni::KayitSiniri)
    );
    let ozet = ret[0].v3_degisikligi.as_ref().expect("v3 değişikliği görünür");
    assert_eq!(ozet.konan.simge.as_deref(), Some("is"));
    assert!(h.c.kayit("k_yeni".into()).unwrap().is_none(), "reddedilen kayıt görünmez");

    let yeni = h.c.ret_duzelt("i_ekle".into(), govde("Yeni", None)).unwrap();
    h.pompala();
    assert_ne!(yeni, "k_yeni");
    assert_eq!(kayit(&h, &yeni).v3.simge.as_deref(), Some("is"), "düzeltme v3 alanlarını korudu");
    assert!(h.c.ret_listesi().unwrap().is_empty());
    v3e_gec(&mut h);
    let yeniler: Vec<&AjandaKaydi> = h.pc.d.kayitlar.values().filter(|k| k.baslik == "Yeni").collect();
    assert_eq!(yeniler.len(), 1, "tek kayıt: {yeniler:?}");
    assert_eq!((yeniler[0].kayit_id.as_str(), yeniler[0].v3.simge.as_deref()), (yeni.as_str(), Some("is")));
    assert_eq!(&kayit(&h, &yeni), yeniler[0]);
    let d = h.c.baglanti_durumu().unwrap();
    assert_eq!((d.kuyrukta, d.ertelenen_islem, d.ret_listesinde), (0, 0, 0), "kayit_bulunamadi yok");
}

/// R5: yerel kipte silinen ve v3 farkı olan kayıt v2 servise dökülünce `sil` ertelenmiş bir v3 güncellemesinin
/// arkasında süresiz beklemez: silinecek kaydın v3 farkı dökülmez, `sil` bu serviste hemen gider.
#[test]
fn yerelde_silinen_v3_farkli_kayit_v2_serviste_hemen_silinir() {
    let mut h = Hat::yeni("erteleme-yerel-sil");
    let a = v2ye_inen_kurulum(&mut h);
    kuyruga_yaz(&h, "i_karma", &guncelle(&a, AjandaDegisiklik { baslik: Some("A2".into()), v3: simge("ev"), ..Default::default() }));
    v2de_baglan(&mut h);
    h.c.baglantiyi_kopar().unwrap();
    h.pompala();
    assert_eq!(h.c.kip().unwrap(), CalismaKipi::Yerel);
    assert_eq!(kayit(&h, &a).v3.simge.as_deref(), Some("ev"), "v3 değeri yerel gerçekte, PC'de yok");
    assert!(h.pc.d.kayitlar[&a].v3.bos_mu());
    h.c.sil(a.clone()).unwrap();

    // Aynı servise (hâlâ v2) yeniden eşleşir: yerel kayıtlar dökülür.
    h.eslestir();
    if !h.canli_mi() {
        h.baglan();
    }
    assert!(h.canli_mi());
    assert_eq!(h.c.kip().unwrap(), CalismaKipi::Bagli);
    assert_eq!(yetenek(&h).surum, Some(2));
    assert!(h.pc.d.kayitlar[&a].silindi, "sil v2 serviste gitti");
    let d = h.c.baglanti_durumu().unwrap();
    assert_eq!((d.kuyrukta, d.ertelenen_islem, d.ret_listesinde), (0, 0, 0), "bekleyen yok");
    assert!(depo(&h).kuyruk().unwrap().is_empty());
    assert!(kayit(&h, &a).silindi);
}
