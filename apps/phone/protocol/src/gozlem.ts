import { z } from "zod";
import type { CihazKapsami } from "./ajanda.ts";
import { type CozumSonucu, surumluCozumle } from "./cozumle.ts";
import { HataKodu } from "./hatalar.ts";
import { Imza, type ImzaRolu, Nonce, OpakId, ZamanMs } from "./temel.ts";

/**
 * Gözlem: `/gozlem` kanalı (Kulis K4). Eşleşmiş ajanda cihazı (telefon) PC'nin gözlem günlüğünü (Kulis PC
 * kaynağının kayıtları) bu yoldan çeker. Akış, imleç ve teslim kuralları `docs/GOZLEM.md`'de; tasarım
 * `apps/ajanda/tasarim/KULIS-KAYNAKLAR.md` §5.3.
 *
 * Mahremiyet [K]: yukarı (telefon → PC) çerçevelerin hiçbiri serbest metin ya da gözlem verisi taşıyamaz.
 * Yukarı şemalardaki her metin alanı sabit biçimli bir kimliktir (cihaz kimliği, nonce, imza, günlük
 * kimliği); dizi, iç içe nesne ve serbest metin yoktur; bilinmeyen alan hatadır (`test/gozlem.test.ts`).
 */

/**
 * `/gozlem` kanal sürümü. Öteki kanallardan bağımsızdır. Çerçeve, alan ya da kapalı liste öğesi eklemek ya da
 * bir sınırı değiştirmek artıştır (README "Sürümleme"). 1: ilk sürüm (K4). 2: PC siteleri ve aramaları (Z10):
 * `pc_ziyaret` ve `pc_arama` kayıtları, kaynak hâlinde ve `ayar`'da `siteler`.
 */
export const GOZLEM_SURUMU = 2 as const;
/**
 * Servisin kabul ettiği sürümler. Bağlantının sürümü ilk çerçevesinin (`hello`) `v`'sidir ve bağlantı boyunca
 * sabittir (`/ajanda`'daki kural). 1 konuşan eski istemci 1'in çerçevelerini alır: 2'nin kayıt türleri ona hiç
 * yollanmaz (imleç onları geçer), `siteler` alanı ona hiç yazılmaz.
 */
export const GOZLEM_SURUMLERI = [1, 2] as const;
export type GozlemSurumNo = (typeof GOZLEM_SURUMLERI)[number];

/** `v` bu tarafın sürüm kümesinde mi. */
export function gozlemSurumuMu(v: unknown): v is GozlemSurumNo {
  return (GOZLEM_SURUMLERI as readonly unknown[]).includes(v);
}

/**
 * Gözlem imza metninin öneki. Kanal sürümünden türemez: kimlik metninin biçimi değişmedikçe sabit kalır.
 * `eren-auth-v1` ve `eren-ajanda-auth-v1`'den farklıdır: gözlem imzası öteki kanallarda, onlarınki burada
 * geçmez.
 */
export const GOZLEM_IMZA_ONEKI = "eren-gozlem-auth-v1";

/** Karakter sınırları UTF-16 birimi, bayt sınırları UTF-8, adet sınırları öğe sayısıdır. */
export const GOZLEM_SINIRLARI = {
  /** Bir `parca`'daki en çok kayıt; `iste.azami`'nin de üst sınırı. */
  PARCA_ADET: 500,
  /** Bir `parca`'nın kayıtlarının JSON hâlinin en çok baytı (zarf hariç). */
  PARCA_BAYT: 256 * 1024,
  /** Kayıttaki ad ve başlık alanlarının en çok uzunluğu. */
  METIN: 200,
  /** `welcome.kaynaklar` ve `tamam.kaynaklar` en çok öğe. */
  KAYNAK_ADET: 8,
} as const;

/**
 * Çerçeve sınırları (UTF-16 birimi; servis taşıma katmanında aynı sayıyı baytta uygular). Yukarı çerçeveler
 * küçüktür; aşağıdaki sınır en büyük `parca`'yı (`PARCA_BAYT` + zarf) kapsar.
 */
export const GOZLEM_AZAMI_CERCEVE = {
  YUKARI: 4 * 1024,
  ASAGI: 320 * 1024,
} as const;

/** Bu kanalı açabilen cihaz kapsamları: yalnız ajanda cihazı (sohbet uygulaması açamaz). */
export const GOZLEM_KAPSAMLARI = ["ajanda"] as const satisfies readonly CihazKapsami[];

/** `hello` anında taze okunan cihaz kaydının kapsamı `/gozlem`'i açabiliyor mu. Değilse `kanal_desteklenmiyor`. */
export function gozlemKapsamdaMi(kapsam: CihazKapsami): boolean {
  return (GOZLEM_KAPSAMLARI as readonly string[]).includes(kapsam);
}

/**
 * `/gozlem` karşılıklı sınamasında imzalanan metin (UTF-8 baytları, ECDSA P-256 + SHA-256, DER). Satırlar:
 * önek, rol (`telefon` ya da `pc`), `kanal:gozlem`, `kapsam:ajanda`, `device_id`, `client_nonce`,
 * `server_nonce`; ayırıcı tek `\n`, sonda satır sonu yok. Alanlar satır sonu içeremez (şema).
 */
export function gozlemKimlikImzaMetni(girdi: {
  rol: ImzaRolu;
  device_id: string;
  client_nonce: string;
  server_nonce: string;
}): string {
  return [
    GOZLEM_IMZA_ONEKI,
    girdi.rol,
    "kanal:gozlem",
    "kapsam:ajanda",
    girdi.device_id,
    girdi.client_nonce,
    girdi.server_nonce,
  ].join("\n");
}

/** `/gozlem` mesaj kurucusu: `v` = verilen sürüm, bilinmeyen alan hata. */
function gozlemMesaj<V extends GozlemSurumNo, T extends string, S extends z.ZodRawShape>(v: V, type: T, alanlar: S) {
  return z.strictObject({ v: z.literal(v), type: z.literal(type), ...alanlar });
}

// ---------------------------------------------------------------------------------------------
// Ortak alanlar
// ---------------------------------------------------------------------------------------------

/**
 * Günlük kimliği: PC'nin gözlem günlüğünün kimliği, 16 küçük onaltılık. Değişirse telefonun imleci geçersizdir
 * (`docs/GOZLEM.md` "Günlük kimliği değişince").
 */
export const GOZLEM_GUNLUK_KIMLIGI_DESENI = /^[0-9a-f]{16}$/;
export const GozlemGunlukId = z.string().regex(GOZLEM_GUNLUK_KIMLIGI_DESENI);

/** Kaydın sıra numarası: günlük içinde tekil ve artan; boşluklu olabilir (yoğun değildir). */
export const GozlemSira = z.number().int().min(0).max(Number.MAX_SAFE_INTEGER);

const Metin = z.string().max(GOZLEM_SINIRLARI.METIN);

/** Kaynaklar. Yukarı çerçeveler (`ayar`, `sil`) bu sürümde yalnız `pc`'yi tanır. */
export const GOZLEM_KAYNAKLARI = ["pc", "steam", "psn"] as const;
export const GozlemKaynagi = z.enum(GOZLEM_KAYNAKLARI);
export type GozlemKaynagi = z.infer<typeof GozlemKaynagi>;
export const GOZLEM_YUKARI_KAYNAKLARI = ["pc"] as const;
export const GozlemYukariKaynagi = z.enum(GOZLEM_YUKARI_KAYNAKLARI);
export type GozlemYukariKaynagi = z.infer<typeof GozlemYukariKaynagi>;
/** Hesap kaynakları (sayaç, oturum, kaynak hâli kayıtlarında). */
export const GozlemHesapKaynagi = z.enum(["steam", "psn"]);

/** Sürüm 1'in kaynak hâli (`siteler` yok). */
const GozlemKaynakHaliV1 = z.strictObject({
  kaynak: GozlemKaynagi,
  acik: z.boolean(),
  basliklar: z.boolean().optional(),
});
/**
 * Kaynağın PC'deki anahtarı. `basliklar` ve `siteler` yalnız `pc`'de anlamlıdır: "başlıkları sakla" ve "siteler
 * ve aramalar" (Z10, sürüm 2). `siteler` PC'de varsayılan kapalıdır ve yalnız `acik` iken iş görür.
 */
export const GozlemKaynakHali = z.strictObject({
  kaynak: GozlemKaynagi,
  acik: z.boolean(),
  basliklar: z.boolean().optional(),
  siteler: z.boolean().optional(),
});
export type GozlemKaynakHali = z.infer<typeof GozlemKaynakHali>;

// ---------------------------------------------------------------------------------------------
// Kayıt türleri (KULIS-KAYNAKLAR.md §5.3 tablosu). Yalnız aşağı yönde, `parca.kayitlar` içinde.
// ---------------------------------------------------------------------------------------------

/** Motorun `UygulamaTuru` kodu. Açık küme: telefon bilinmeyen kodu "diğer" okur. */
export const GozlemUygulamaTuru = z.string().regex(/^[a-z_]{1,32}$/);
export const PC_HALLERI = ["izlendi", "kilitli", "uyku", "kapali"] as const;
export const KAYNAK_HALLERI = ["calisiyor", "giris_gerekli", "giris_bitiyor", "erisilemiyor", "kapali"] as const;

const aralikDogru = (k: { bas_ms: number; bit_ms: number }): boolean => k.bas_ms < k.bit_ms;
const ARALIK_HATASI = { message: "bas_ms bit_ms'ten önce olmalı", path: ["bit_ms"] };

/** PC'de öndeki uygulamanın bir dilimi `[bas_ms, bit_ms)`. Açık dilim en çok 15 dakikada bir kesilip yazılır. */
export const GozlemPcDilimi = z
  .strictObject({
    tip: z.literal("pc_dilim"),
    sira: GozlemSira,
    bas_ms: ZamanMs,
    bit_ms: ZamanMs,
    uyg: Metin,
    ad: Metin,
    tur: GozlemUygulamaTuru,
    site: Metin.optional(),
    proje: Metin.optional(),
    baslik: Metin.optional(),
    sanatci: Metin.optional(),
  })
  .refine(aralikDogru, ARALIK_HATASI);

/** PC'nin hâli `[bas_ms, bit_ms)`: PC kapsamı bundan kurulur. */
export const GozlemPcHali = z
  .strictObject({
    tip: z.literal("pc_hal"),
    sira: GozlemSira,
    bas_ms: ZamanMs,
    bit_ms: ZamanMs,
    hal: z.enum(PC_HALLERI),
  })
  .refine(aralikDogru, ARALIK_HATASI);

/** Commit anı (K6). `ortak`: asistanla atıldı. */
export const GozlemCommit = z.strictObject({
  tip: z.literal("commit"),
  sira: GozlemSira,
  an_ms: ZamanMs,
  proje: Metin,
  anahtar: z.string().regex(/^[0-9a-f]{7,64}$/),
  ortak: z.boolean(),
});

/** Hesap sayacı (K7, K9): yalnız sayaç değişince; aralık `(onceki_an_ms, an_ms]`. */
export const GozlemSayac = z
  .strictObject({
    tip: z.literal("sayac"),
    sira: GozlemSira,
    kaynak: GozlemHesapKaynagi,
    oyun: Metin,
    ad: Metin,
    an_ms: ZamanMs,
    toplam_dk: z.number().int().min(0),
    onceki_an_ms: ZamanMs,
    son_oynama_ms: ZamanMs.optional(),
  })
  .refine((k) => k.onceki_an_ms < k.an_ms, { message: "onceki_an_ms an_ms'ten önce olmalı", path: ["an_ms"] });

/** "Şu an oynuyor" oturumu (K10). `pay_ms`: uçların belirsizliği. */
export const GozlemOturum = z
  .strictObject({
    tip: z.literal("oturum"),
    sira: GozlemSira,
    kaynak: GozlemHesapKaynagi,
    oyun: Metin,
    ad: Metin,
    bas_ms: ZamanMs,
    bit_ms: ZamanMs,
    pay_ms: z.number().int().min(0),
  })
  .refine(aralikDogru, ARALIK_HATASI);

/** Hesap kaynağının hâli (K7, K9). */
export const GozlemKaynakHaliKaydi = z.strictObject({
  tip: z.literal("kaynak_hali"),
  sira: GozlemSira,
  kaynak: GozlemHesapKaynagi,
  an_ms: ZamanMs,
  hal: z.enum(KAYNAK_HALLERI),
  bitis_ms: ZamanMs.optional(),
});

/**
 * Alan adı (Z10): kayıt edilebilir alan (ör. `ornek.com`, `ornek.com.tr`), küçük harf ASCII; uluslararası ad
 * punycode'dur (`xn--`). En az iki etiket; son etiket harf ya da `xn--` (IP adresi ve tek etiketli ad tutmaz).
 * Yol, sorgu dizgesi, kapı ve alt alan bu biçime giremez.
 */
export const GOZLEM_ALAN_DESENI = /^(?=.{4,253}$)(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+(?:[a-z]{2,63}|xn--[a-z0-9-]{1,59})$/;
export const GozlemAlan = z.string().regex(GOZLEM_ALAN_DESENI);

/** Arama motorunun kodu. Açık küme: telefon bilinmeyen kodu "diğer" okur. PC'nin tanıdıkları `docs/GOZLEM.md`'de. */
export const GozlemAramaMotoru = z.string().regex(/^[a-z0-9_]{1,32}$/);

/** Arama sorgusu: tek satır, boş değil, denetim karakteri yok. */
const Sorgu = z
  .string()
  .min(1)
  .max(GOZLEM_SINIRLARI.METIN)
  .regex(/^[^\p{Cc}\p{Zl}\p{Zp}]+$/u);

/** Bir ziyaretin en çok tekrar sayısı (kayıt başına). */
const AZAMI_ZIYARET_ADEDI = 100_000;

/**
 * PC'deki tarayıcı geçmişinden bir sitenin ziyaretleri (Z10, sürüm 2): `alan`'a `[an_ms, son_ms]` içinde `adet`
 * ziyaret (ilk ve son ziyaretin anı; tek ziyarette ikisi eşit). Aralık süre değildir: aradaki zamanın o sitede
 * geçtiği söylenemez. Sayfa adresi ve başlığı yoktur.
 */
export const GozlemPcZiyaret = z
  .strictObject({
    tip: z.literal("pc_ziyaret"),
    sira: GozlemSira,
    an_ms: ZamanMs,
    son_ms: ZamanMs,
    alan: GozlemAlan,
    adet: z.number().int().min(1).max(AZAMI_ZIYARET_ADEDI),
  })
  .refine((k) => k.an_ms <= k.son_ms, { message: "an_ms son_ms'ten sonra olamaz", path: ["son_ms"] });

/** PC'deki tarayıcıda tanınan bir arama motorunda yapılan arama (Z10, sürüm 2). */
export const GozlemPcArama = z.strictObject({
  tip: z.literal("pc_arama"),
  sira: GozlemSira,
  an_ms: ZamanMs,
  motor: GozlemAramaMotoru,
  sorgu: Sorgu,
});

const KAYITLAR_V1 = [GozlemPcDilimi, GozlemPcHali, GozlemCommit, GozlemSayac, GozlemOturum, GozlemKaynakHaliKaydi] as const;
/** Sürüm 1'in kayıt birleşimi. */
const GozlemKaydiV1 = z.discriminatedUnion("tip", [...KAYITLAR_V1]);
export const GozlemKaydi = z.discriminatedUnion("tip", [...KAYITLAR_V1, GozlemPcZiyaret, GozlemPcArama]);
export type GozlemKaydi = z.infer<typeof GozlemKaydi>;
export const GOZLEM_KAYIT_TIPLERI = ["pc_dilim", "pc_hal", "commit", "sayac", "oturum", "kaynak_hali", "pc_ziyaret", "pc_arama"] as const;
/** Sürüm başına kayıt tipleri: eski sürümle konuşan bağlantıya yalnız onun tipleri gider. */
export const GOZLEM_SURUM_KAYIT_TIPLERI: Readonly<Record<GozlemSurumNo, readonly GozlemKaydi["tip"][]>> = {
  1: ["pc_dilim", "pc_hal", "commit", "sayac", "oturum", "kaynak_hali"],
  2: GOZLEM_KAYIT_TIPLERI,
};

/** Kaydın kaynağı: `pc_dilim`, `pc_hal`, `commit`, `pc_ziyaret`, `pc_arama` PC'nin; öteki türler kendi `kaynak` alanınınki. */
export function gozlemKaydiKaynagi(k: GozlemKaydi): GozlemKaynagi {
  return k.tip === "pc_dilim" || k.tip === "pc_hal" || k.tip === "commit" || k.tip === "pc_ziyaret" || k.tip === "pc_arama"
    ? "pc"
    : k.kaynak;
}

/**
 * Kaydın kimliği (telefonun tekilleştirme anahtarı): `sira` dışındaki bütün alanlar. PC kaydı yazıldıktan
 * sonra değişmez; aynı kimlikli iki kayıt aynı kayıttır. Günlük kimliği değişince sıra numaraları yeniden
 * verilebilir, kimlik değişmez (`docs/GOZLEM.md` "Günlük kimliği değişince"). Anahtar sıralı alan adlarıyla
 * kurulan JSON'dur; telefon aynı kuralı kendi deposunda tekil dizinle uygulayabilir. Anahtar kabloya çıkmaz:
 * telefonunki yalnız kendi içinde belirlenimci ve birebir olmalıdır, bununla bayt bayt aynı olması gerekmez.
 */
export function gozlemKaydiAnahtari(k: GozlemKaydi): string {
  const { sira: _sira, ...govde } = k;
  const alanlar = Object.keys(govde).sort();
  return JSON.stringify(Object.fromEntries(alanlar.map((a) => [a, (govde as Record<string, unknown>)[a]])));
}

// ---------------------------------------------------------------------------------------------
// Hata
// ---------------------------------------------------------------------------------------------

/** `/gozlem` `error` kümesi: `HATA_KODLARI`'nın altkümesi, yeni kod yok. Eşleştirme kodları yok (yeni eşleştirme gerekmez). */
export const GOZLEM_KANAL_HATALARI = [
  "protokol_uyumsuz",
  "gecersiz_mesaj",
  "mesaj_cok_buyuk",
  "zaman_asimi",
  "ic_hata",
  "yetkisiz",
  "imza_gecersiz",
  "ip_uyusmuyor",
  "cihaz_bilinmiyor",
  "kanal_desteklenmiyor",
] as const;
export const GozlemKanalHatasi = HataKodu.extract(GOZLEM_KANAL_HATALARI);
export type GozlemKanalHatasi = z.infer<typeof GozlemKanalHatasi>;

// ---------------------------------------------------------------------------------------------
// Çerçeveler, sürüm başına. Yukarı (telefon → PC): serbest metin ve gözlem verisi taşıyan alan YOK [K].
// ---------------------------------------------------------------------------------------------

/**
 * Bir sürümün bütün çerçeveleri. Sürümler yalnız şunlarda ayrılır: kaynak hâli (`siteler`), `ayar`'ın ekleri ve
 * `parca`'nın kayıt birleşimi. Öteki çerçeveler her sürümde aynı alanlardır, `v` sürümündür.
 */
function gozlemCerceveleri<V extends GozlemSurumNo, H extends z.ZodType, K extends z.ZodType<{ sira: number }>, A extends z.ZodRawShape>(
  v: V,
  kaynakHali: H,
  kayit: K,
  ayarEki: A,
) {
  const Kaynaklar = z.array(kaynakHali).max(GOZLEM_SINIRLARI.KAYNAK_ADET);

  const Hello = gozlemMesaj(v, "hello", { device_id: OpakId, client_nonce: Nonce });
  /** `signature` = `gozlemKimlikImzaMetni({ rol: "telefon", ... })` imzası, cihazın eşleşmedeki anahtarıyla. */
  const AuthResponse = gozlemMesaj(v, "auth_response", { signature: Imza });
  /**
   * Çekme isteği ve teslim onayı. `gunluk_id` telefonun bildiği günlük kimliğiyse `sonra_sira`'ya kadar olan
   * kayıtlar teslim alınmış sayılır ve `sonra_sira`'dan sonrası gelir. Farklıysa, `null`'sa ya da `sonra_sira`
   * PC'nin verdiği son sırayı aşıyorsa onay yoktur, imleç 0 sayılır (baştan). `azami` verilmezse `PARCA_ADET`.
   */
  const Iste = gozlemMesaj(v, "iste", {
    gunluk_id: GozlemGunlukId.nullable(),
    sonra_sira: GozlemSira,
    azami: z.number().int().min(1).max(GOZLEM_SINIRLARI.PARCA_ADET).optional(),
  });
  /** Kaynak anahtarı. `basliklar` (ve sürüm 2'de `siteler`) verilmezse PC'deki değer korunur. */
  const Ayar = gozlemMesaj(v, "ayar", {
    kaynak: GozlemYukariKaynagi,
    acik: z.boolean(),
    basliklar: z.boolean().optional(),
    ...ayarEki,
  });
  /** PC'deki kopyanın silinmesi: `kaynak` verilirse o kaynağın, verilmezse bütün kaynakların kayıtları. */
  const Sil = gozlemMesaj(v, "sil", { kaynak: GozlemYukariKaynagi.optional() });

  /** `server_signature` = `gozlemKimlikImzaMetni({ rol: "pc", ... })` imzası, servisin anahtarıyla. */
  const AuthChallenge = gozlemMesaj(v, "auth_challenge", { server_nonce: Nonce, server_signature: Imza });
  /**
   * Kimlik tamam. `gunluk_id` `null`: PC'de günlük yok (kaynak hiç açılmadı ya da her şey silindi). `son_sira`
   * verilen son sıra (yoksa 0). `server_time_ms` PC saati: telefon saat farkını bundan hesaplar.
   */
  const Welcome = gozlemMesaj(v, "welcome", {
    gunluk_id: GozlemGunlukId.nullable(),
    son_sira: GozlemSira,
    server_time_ms: ZamanMs,
    kaynaklar: Kaynaklar,
  });
  /**
   * `iste`'nin yanıtı. `kayitlar` sıra artan; her biri `son_sira`'dan küçük ya da eşit. `son_sira` telefonun yeni
   * imlecidir (kayıt yoksa isteğin geçerli imleci; baştan sayıldıysa 0, yollanan imleçten küçük olabilir). `devami`:
   * PC'de bundan sonra kayıt var. `gunluk_id` bu kayıtların günlüğü; telefonunkinden farklıysa telefon "Günlük
   * kimliği değişince" yolunu izler.
   */
  const Parca = gozlemMesaj(v, "parca", {
    gunluk_id: GozlemGunlukId.nullable(),
    kayitlar: z.array(kayit).max(GOZLEM_SINIRLARI.PARCA_ADET),
    son_sira: GozlemSira,
    devami: z.boolean(),
  }).superRefine((p, ctx) => {
    let onceki = -1;
    for (const [i, k] of (p.kayitlar as readonly { sira: number }[]).entries()) {
      if (k.sira <= onceki || k.sira > p.son_sira) {
        ctx.addIssue({ code: "custom", message: "sıra artan ve son_sira'yı aşmayan olmalı", path: ["kayitlar", i, "sira"] });
        return;
      }
      onceki = k.sira;
    }
    if (p.gunluk_id === null && (p.kayitlar.length > 0 || p.devami)) {
      ctx.addIssue({ code: "custom", message: "günlüksüz parça boş olmalı", path: ["gunluk_id"] });
    }
  });
  /** `ayar` ya da `sil` uygulandı; `kaynaklar` güncel anahtarlar. */
  const Tamam = gozlemMesaj(v, "tamam", { islem: z.enum(["ayar", "sil"]), kaynaklar: Kaynaklar });
  /** Ret; ardından bağlantı kapanır. */
  const Error = gozlemMesaj(v, "error", { code: GozlemKanalHatasi });

  return {
    Hello,
    AuthResponse,
    Iste,
    Ayar,
    Sil,
    AuthChallenge,
    Welcome,
    Parca,
    Tamam,
    Error,
    Kayit: kayit,
    KaynakHali: kaynakHali,
    /** Yukarı çerçevelerin tam listesi (şema testi bunları tek tek tarar). */
    yukariSemalari: { hello: Hello, auth_response: AuthResponse, iste: Iste, ayar: Ayar, sil: Sil },
    Yukari: z.discriminatedUnion("type", [Hello, AuthResponse, Iste, Ayar, Sil]),
    Asagi: z.discriminatedUnion("type", [AuthChallenge, Welcome, Parca, Tamam, Error]),
  };
}

/**
 * Sürüm tablosu (`GOZLEM_SURUMLERI` ile birebir). Yeni sürüm buraya bir satır ekler; eski sürümün satırı
 * değişmez (eski istemci onunla konuşur).
 */
export const GOZLEM_CERCEVE_SEMALARI = {
  1: gozlemCerceveleri(1, GozlemKaynakHaliV1, GozlemKaydiV1, {}),
  2: gozlemCerceveleri(2, GozlemKaynakHali, GozlemKaydi, { siteler: z.boolean().optional() }),
} as const;

/** En yeni sürüm (`GOZLEM_SURUMU`): adlar ve açıklamalar bunundur; Kotlin istemcisi bunu konuşur. */
const YENI = GOZLEM_CERCEVE_SEMALARI[GOZLEM_SURUMU];

export const GozlemHello = YENI.Hello;
export const GozlemAuthResponse = YENI.AuthResponse;
export const GozlemIste = YENI.Iste;
export const GozlemAyar = YENI.Ayar;
export const GozlemSil = YENI.Sil;
export const GOZLEM_YUKARI_SEMALARI = YENI.yukariSemalari;
export const GozlemYukari = YENI.Yukari;
export type GozlemYukari = z.infer<typeof GozlemYukari>;

export const GozlemAuthChallenge = YENI.AuthChallenge;
export const GozlemWelcome = YENI.Welcome;
export const GozlemParca = YENI.Parca;
export const GozlemTamam = YENI.Tamam;
export const GozlemError = YENI.Error;
export const GozlemAsagi = YENI.Asagi;
export type GozlemAsagi = z.infer<typeof GozlemAsagi>;

/** Herhangi bir desteklenen sürümün çerçevesi (çözücü sonucu; sürümü `v`'sidir). */
export type GozlemSurumluYukari = z.infer<(typeof GOZLEM_CERCEVE_SEMALARI)[GozlemSurumNo]["Yukari"]>;
export type GozlemSurumluAsagi = z.infer<(typeof GOZLEM_CERCEVE_SEMALARI)[GozlemSurumNo]["Asagi"]>;

const kabulKumesi = (baglanti: GozlemSurumNo | undefined): readonly number[] =>
  baglanti === undefined ? GOZLEM_SURUMLERI : [baglanti];

/**
 * `/gozlem` yukarı çerçeve çözücüsü: boyut, JSON, sürüm, şema. Hiç atmaz. `baglanti`: bağlantının sabitlenmiş
 * sürümü; verilirse yalnız o sürüm kabul edilir (başka sayı `v` `protokol_uyumsuz`), verilmezse (ilk çerçeve)
 * `GOZLEM_SURUMLERI`'nden herhangi biri. Çerçeve her halde yalnız kendi sürümünün şemasıyla denetlenir.
 */
export const gozlemYukariCoz = (ham: string, baglanti?: GozlemSurumNo): CozumSonucu<GozlemSurumluYukari> =>
  surumluCozumle<GozlemSurumluYukari>(ham, GOZLEM_AZAMI_CERCEVE.YUKARI, kabulKumesi(baglanti), (v) =>
    GOZLEM_CERCEVE_SEMALARI[v as GozlemSurumNo].Yukari as z.ZodType<GozlemSurumluYukari>,
  );
/** `/gozlem` aşağı çerçeve çözücüsü (telefon; servis yollamadan önce bağlantının sürümünün şemasıyla denetler). */
export const gozlemAsagiCoz = (ham: string, baglanti?: GozlemSurumNo): CozumSonucu<GozlemSurumluAsagi> =>
  surumluCozumle<GozlemSurumluAsagi>(ham, GOZLEM_AZAMI_CERCEVE.ASAGI, kabulKumesi(baglanti), (v) =>
    GOZLEM_CERCEVE_SEMALARI[v as GozlemSurumNo].Asagi as z.ZodType<GozlemSurumluAsagi>,
  );
