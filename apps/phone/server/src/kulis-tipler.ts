/**
 * Kulis PC gözlemi (KULIS-KAYNAKLAR.md §4.3, §5.1, §5.2): ortak tipler ve sabitler. Çalışma anı kodu yalnız
 * sabitlerdir. `sozlesme.ts` ortak dosyadır; Kulis'in tipleri bilerek burada durur: gözlem modülünü asistan
 * araçları ve konuşma içe aktarmaz (§3.4 b; `test/kulis-bagimlilik.test.ts` sabitler).
 */
import type { GozlemYuzu, Gunluk, IptalEt, SaatPortu } from "./sozlesme.ts";

/** Veri kökünün altındaki klasör; ajanda deposundan (`eren.db`) ayrıdır. */
export const KULIS_KLASORU = "kulis";
export const KULIS_AYAR_DOSYASI = "ayar.json";
export const KULIS_DURUM_DOSYASI = "durum.json";
export const KULIS_GUNLUK_DIZINI = "gunluk";
/** Tarayıcı geçmişi imleçleri (Z10). */
export const KULIS_SITELER_DOSYASI = "siteler.json";
/** Geçmiş dosyasının okunurken durduğu kopya klasörü; okumadan hemen sonra ve açılışta boşaltılır. */
export const KULIS_KOPYA_DIZINI = "kopya";
/**
 * Kanalın kabul ettiği günlük kimliği biçimi (`@eren/protocol` `GOZLEM_GUNLUK_KIMLIGI_DESENI` ile aynı; Kulis
 * modülleri protokolü içe aktarmaz, `test/gozlem-kanal.test.ts` eşitliği sabitler). Gerçek `rastgeleKimlik` hep
 * bunu üretir; elle bozulmuş kimlik kanalda yenilenir.
 */
export const KULIS_GUNLUK_KIMLIGI = /^[0-9a-f]{16}$/;

export const KULIS_SABITLERI = {
  /** Yoklama aralığı (§4.3). */
  ARALIK_MS: 5_000,
  /** Girdi bu kadar yoksa dilim son girdi anında biter (§4.3). */
  BOSTA_ESIK_MS: 3 * 60_000,
  /** Video, müzik ve oyunda boşta kesmesi yoktur; dilim en geç bu kadar girdisiz süreyle biter (§4.3). */
  MEDYA_SINIR_MS: 6 * 3_600_000,
  /** Açık dilim ve hâl en çok bu aralıkla kesilip yazılır (§5.2). */
  KESME_MS: 15 * 60_000,
  /** İki örnek arası bundan uzunsa aralık boşluktur; olay günlüğünden sınıflanır (§5.1). */
  NABIZ_KOPMA_MS: 90_000,
  /** Kilit bilgisi okunamıyorsa: öndeki pencere bu kadar yoksa kilitli sayılır (§5.1). */
  PENCERESIZ_KILIT_MS: 10_000,
  /** Teslim alınan kayıt bu kadar sonra silinir (§5.2). */
  TESLIM_SONRASI_MS: 7 * 86_400_000,
  /** Teslim alınmayan kayıt en çok bu kadar bekler (§5.2). */
  AZAMI_BEKLEME_MS: 60 * 86_400_000,
  /** Saklanan medya başlığının en çok uzunluğu. */
  AZAMI_BASLIK: 200,
  /** Tarayıcı geçmişi bu aralıkla okunur (Z10; EZBER.md §3.4). */
  SITE_ARALIK_MS: 15 * 60_000,
  /** Bir okumada profil başına en çok ziyaret satırı; fazlası sonraki okumaya kalır. */
  SITE_AZAMI_SATIR: 5_000,
  /** Aynı alanın ziyaretleri aralarında bundan uzun boşluk yoksa tek kayıttır; aynı arama bu süre içinde bir kez sayılır. */
  SITE_BIRLESME_MS: 30 * 60_000,
  /** Anından bu kadar ileride görünen ziyaret (bozuk saat ya da satır) atılır. */
  SITE_GELECEK_PAYI_MS: 24 * 3_600_000,
} as const;

/** Motorun `UygulamaTuru` kodları (`GozlemTipleri.kt`); bilinmeyen kod telefonda "diğer" okunur. */
export type KulisTur =
  | "sosyal"
  | "video"
  | "mesaj"
  | "okuma"
  | "oyun"
  | "muzik"
  | "uretkenlik"
  | "fotograf"
  | "tarayici"
  | "sistem"
  | "diger";

/**
 * Yoklayıcının bir örneği (`kulis-yoklayici.ps1` satırı). `baslik` HAM pencere başlığıdır ve `yol` kullanıcı
 * klasörünü içerebilir: ikisi de yalnız bellekte yaşar, diske ve servis günlüğüne yazılmaz (§4.3 [K]).
 */
export interface KulisOrnek {
  readonly pencere: boolean;
  readonly exe: string;
  readonly yol: string;
  readonly ad: string;
  readonly baslik: string;
  readonly bostaMs: number | null;
  /** Oturum kilidi: `null` okunamadı. */
  readonly kilit: boolean | null;
  /** Öndeki pencere evrensel uygulama çerçevesi. */
  readonly cerceve: boolean;
  /** Çerçevenin gerçek süreci çözüldü. */
  readonly cozuldu: boolean;
}

/** Başlıktan ve süreçten çıkarılıp saklanan her şey (§4.3 "Kaynakta küçültme"). */
export interface DilimKimligi {
  readonly uyg: string;
  readonly ad: string;
  readonly tur: KulisTur;
  readonly site?: string;
  readonly proje?: string;
  readonly baslik?: string;
  readonly sanatci?: string;
}

export interface KulisKurallari {
  /** "Başlıkları sakla": kapalıysa `baslik` ve `sanatci` hiç üretilmez. */
  readonly basliklar: boolean;
  /** Proje adları (§4.4); boşsa `proje` üretilmez. Kaynağı K6'da bağlanır. */
  readonly projeler: readonly string[];
}

export type PcHal = "izlendi" | "kilitli" | "uyku" | "kapali";

export interface PcDilimKaydi extends DilimKimligi {
  readonly tip: "pc_dilim";
  readonly bas_ms: number;
  readonly bit_ms: number;
}

export interface PcHalKaydi {
  readonly tip: "pc_hal";
  readonly bas_ms: number;
  readonly bit_ms: number;
  readonly hal: PcHal;
}

/**
 * Tarayıcı geçmişinden bir sitenin ziyaretleri (Z10): `[an_ms, son_ms]` içinde `adet` ziyaret. Yalnız kayıt
 * edilebilir alan adı; sayfa adresi, sorgu dizgesi ve başlık yoktur (`kulis-site.ts`).
 */
export interface PcZiyaretKaydi {
  readonly tip: "pc_ziyaret";
  readonly an_ms: number;
  readonly son_ms: number;
  readonly alan: string;
  readonly adet: number;
}

/** Tanınan bir arama motorunda yapılan arama (Z10). `sorgu` yalnız gözlem günlüğünde yaşar. */
export interface PcAramaKaydi {
  readonly tip: "pc_arama";
  readonly an_ms: number;
  readonly motor: string;
  readonly sorgu: string;
}

/** Yoklayıcının aralık kayıtları (dilim ve hâl): denetim noktası yalnız bunları taşır. */
export type KulisKayit = PcDilimKaydi | PcHalKaydi;
/** Günlüğün bütün kayıt türleri. Tel biçimi `/gozlem`'indir (`@eren/protocol` `GozlemKaydi`); alan adları aynıdır. */
export type GunlukKaydi = KulisKayit | PcZiyaretKaydi | PcAramaKaydi;
export type SiraliKayit = GunlukKaydi & { readonly sira: number };

export interface ZamanAraligi {
  readonly bas: number;
  readonly bit: number;
}

// ---------------------------------------------------------------------------------------------
// Portlar: gerçekleri `kulis-dis.ts`, sahteleri testlerde.
// ---------------------------------------------------------------------------------------------

/** `<veri kökü>\kulis` altına kapalı dar dosya portu. Adlar kök içi görelidir (`durum.json`, `gunluk/<gün>.jsonl`). */
export interface KulisDiski {
  /** UTF-8. Dosya yoksa `null`. */
  oku(ad: string): Promise<string | null>;
  /**
   * Geçici dosya (`<ad>.<pid>.<n>.tmp`) diske boşaltılır, sonra yeniden adlandırılır: elektrik kesilse de hedef
   * ya eski ya yeni içeriktir. Yeniden adlandıramadan öldürülen süreçten geçici dosya kalabilir (günlük süpürür).
   */
  atomikYaz(ad: string, icerik: string): Promise<void>;
  /** Sona ekler ve diske boşaltır; dosya ve klasör yoksa oluşturur. */
  ekle(ad: string, icerik: string): Promise<void>;
  /** Klasördeki dosya adları; klasör yoksa boş. `""` kökün kendisidir. */
  listele(dizin: string): Promise<readonly string[]>;
  /** Dosya yoksa sessizce döner. */
  sil(ad: string): Promise<void>;
}

export interface YoklayiciSureci {
  durdur(): void;
}

export interface YoklayiciPortu {
  /** Yoklayıcıyı başlatır. `satir` her örnek için, `cikis` süreç bitince bir kez çağrılır. Başlatılamazsa atar. */
  baslat(g: { aralikMs: number; satir: (satir: string) => void; cikis: () => void }): YoklayiciSureci;
}

export interface OlayGunluguPortu {
  /** Sistem olay günlüğünün güç ve açılış olayları (XML); okunamazsa `null`. Hiç atmaz. */
  gucOlaylari(aralik: ZamanAraligi): Promise<string | null>;
}

/** Tarayıcı ailesi: geçmiş dosyasının şeması buna göre okunur. */
export type TarayiciAilesi = "chromium" | "firefox";

/**
 * Bir tarayıcı profilinin geçmişi. `anahtar` profilin kalıcı adıdır (`chrome/Default`, `firefox/<klasör>`):
 * imleç dosyasında bununla tutulur; kullanıcı yolu taşımaz.
 */
export interface GecmisProfili {
  readonly anahtar: string;
  readonly aile: TarayiciAilesi;
  /** Geçmiş dosyasının son değişme anı ve boyutu: değişmediyse kopyalanmaz. */
  readonly degisme_ms: number;
  readonly boyut: number;
}

/**
 * Geçmişin bir ziyaret satırı, ham hâliyle. `url` TAM adrestir: yalnız bellekte yaşar, `kulis-site.ts`
 * kurallarından geçmeden hiçbir yere yazılmaz. Sayfa başlığı hiç okunmaz.
 */
export interface GecmisSatiri {
  /** Ziyaretin tablodaki kimliği (artan). */
  readonly id: number;
  readonly an_ms: number;
  readonly url: string;
  /** Chromium `visits.transition` (32 bit) ya da Firefox `moz_historyvisits.visit_type`. */
  readonly gecis: number;
  /** Başka cihazdan eşitlenmiş ya da içe aktarılmış ziyaret (bu PC'de yapılmadı). */
  readonly disaridan: boolean;
}

export type GecmisOkumasi =
  | { readonly durum: "tamam"; readonly satirlar: readonly GecmisSatiri[]; readonly enBuyukId: number }
  /** Dosya kopyalanamadı ya da açılamadı (kilit, izin, bozuk); imleç ilerlemez, sonraki okumada yeniden denenir. */
  | { readonly durum: "okunamadi"; readonly neden: string }
  /** Profil ya da dosya artık yok. */
  | { readonly durum: "yok" };

/**
 * Tarayıcı geçmişi portu (Z10). Gerçeği `kulis-dis.ts`: profil dosyasını yalnız okur ve kopyalar; tarayıcının
 * dosyasına yazmaz, onu kilitlemez. Hiç atmaz.
 */
export interface GecmisPortu {
  /** Bu makinedeki profiller (gizli ve misafir profilleri hariç). Tarayıcı yoksa boş. */
  profiller(): Promise<readonly GecmisProfili[]>;
  /**
   * `sonraId`'den büyük kimlikli ve anı `enErkenMs`'ten önce olmayan ziyaretler, kimlik artan, en çok `azami`.
   * `enBuyukId` tablodaki en büyük kimliktir (imleçten küçükse geçmiş temizlenmiş, kimlikler baştan başlamıştır).
   */
  oku(anahtar: string, sonraId: number, enErkenMs: number, azami: number): Promise<GecmisOkumasi>;
}

export interface KulisZamanlayici {
  herAralik(ms: number, f: () => void): IptalEt;
  sonra(ms: number, f: () => void): IptalEt;
}

export interface KulisBagimliliklari {
  saat: SaatPortu;
  zamanlayici: KulisZamanlayici;
  disk: KulisDiski;
  yoklayici: YoklayiciPortu;
  olayGunlugu: OlayGunluguPortu;
  /** Günlük kimliği için 16 hex. */
  rastgeleKimlik: () => string;
  /** Tarayıcı geçmişi (Z10). Verilmezse "siteler ve aramalar" açık olsa da hiçbir profil okunmaz. */
  gecmis?: GecmisPortu;
  /** Servis günlüğü: yalnız sayı ve kapalı liste değeri yazılır; uygulama adı ve başlık yazılmaz. */
  gunluk: Gunluk;
}

/**
 * `kulis\ayar.json`: kullanıcının isteği. Dosya yoksa her şey kapalıdır (§4.3: anahtar açılana dek toplanmaz).
 * `siteler` (Z10, "siteler ve aramalar"): varsayılan kapalı; yalnız `acik` iken iş görür. Kapalıyken hiçbir
 * tarayıcı profili okunmaz.
 */
export interface KulisAyari {
  readonly pc: { readonly acik: boolean; readonly basliklar: boolean; readonly siteler?: boolean };
}

/** `/gozlem` `ayar` isteği; `siteler` sözleşmenin (`sozlesme.ts`) satır içi tipinde henüz yok, buradan okunur. */
export interface KulisAyarIstegi {
  readonly kaynak: "pc";
  readonly acik: boolean;
  readonly basliklar?: boolean | undefined;
  readonly siteler?: boolean | undefined;
}

/** `kulis\siteler.json`: profil başına okuma imleci (Z10). Kullanıcı yolu, adres ve sorgu taşımaz. */
export interface SiteImleci {
  /** Okunan son ziyaret kimliği. */
  readonly id: number;
  /** Okunan son ziyaretin anı: kimlikler baştan başlarsa (geçmiş silindi) bundan öncesi yeniden okunmaz. */
  readonly an_ms: number;
  readonly degisme_ms: number;
  readonly boyut: number;
}

export interface SiteDurumu {
  readonly v: 1;
  /** Anahtarın açıldığı an: bundan önceki ziyaret okunmaz (geçmiş geriye doğru toplanmaz). */
  readonly baslangic_ms: number;
  readonly profiller: Readonly<Record<string, SiteImleci>>;
}

export interface Kulis {
  /** Ayarı okur; PC anahtarı açıksa yoklayıcıyı başlatır. Hiç atmaz. */
  baslat(): Promise<void>;
  /** Ayarı yazar ve hemen uygular (K4'ün `ayar` çerçevesi ve `eren kulis pc` aynı dosyayı yazar). */
  ayarla(ayar: KulisAyari): Promise<void>;
  /** Açık dilimi yazar, yoklayıcıyı durdurur. Hiç atmaz. */
  kapat(): Promise<void>;
  /**
   * `/gozlem` kanalının yüzü (K4; `ana` gateway'e verir). Yöntemleri yoklayıcıyla aynı iş sırasında koşar ve
   * hata atabilir (kanal `ic_hata` döner). Kaynak kapalıyken ve diskte günlük yokken hiçbir dosya oluşturmaz.
   */
  readonly gozlem: GozlemYuzu;
}

export type KulisFabrikasi = (b: KulisBagimliliklari) => Kulis;
