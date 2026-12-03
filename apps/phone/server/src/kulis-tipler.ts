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

/** §5.3 kayıt türlerinden bu dilimin ürettikleri. Tel biçimi K4'ün işidir; alan adları tablodakilerdir. */
export type KulisKayit = PcDilimKaydi | PcHalKaydi;
export type SiraliKayit = KulisKayit & { readonly sira: number };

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
  /** Servis günlüğü: yalnız sayı ve kapalı liste değeri yazılır; uygulama adı ve başlık yazılmaz. */
  gunluk: Gunluk;
}

/** `kulis\ayar.json`: kullanıcının isteği. Dosya yoksa her şey kapalıdır (§4.3: anahtar açılana dek toplanmaz). */
export interface KulisAyari {
  readonly pc: { readonly acik: boolean; readonly basliklar: boolean };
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
