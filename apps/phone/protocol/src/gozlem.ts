import { z } from "zod";
import type { CihazKapsami } from "./ajanda.ts";
import { cozumle } from "./cozumle.ts";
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
 * bir sınırı değiştirmek artıştır (README "Sürümleme"). 1: ilk sürüm (K4).
 */
export const GOZLEM_SURUMU = 1 as const;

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

/** `/gozlem` mesaj kurucusu: `v` = `GOZLEM_SURUMU`, bilinmeyen alan hata. */
function gozlemMesaj<T extends string, S extends z.ZodRawShape>(type: T, alanlar: S) {
  return z.strictObject({ v: z.literal(GOZLEM_SURUMU), type: z.literal(type), ...alanlar });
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

/** Kaynağın PC'deki anahtarı. `basliklar` yalnız `pc`'de anlamlıdır ("başlıkları sakla"). */
export const GozlemKaynakHali = z.strictObject({
  kaynak: GozlemKaynagi,
  acik: z.boolean(),
  basliklar: z.boolean().optional(),
});
export type GozlemKaynakHali = z.infer<typeof GozlemKaynakHali>;

const Kaynaklar = z.array(GozlemKaynakHali).max(GOZLEM_SINIRLARI.KAYNAK_ADET);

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

export const GozlemKaydi = z.discriminatedUnion("tip", [
  GozlemPcDilimi,
  GozlemPcHali,
  GozlemCommit,
  GozlemSayac,
  GozlemOturum,
  GozlemKaynakHaliKaydi,
]);
export type GozlemKaydi = z.infer<typeof GozlemKaydi>;
export const GOZLEM_KAYIT_TIPLERI = ["pc_dilim", "pc_hal", "commit", "sayac", "oturum", "kaynak_hali"] as const;

/** Kaydın kaynağı: `pc_dilim`, `pc_hal`, `commit` PC'nin; öteki türler kendi `kaynak` alanınınki. */
export function gozlemKaydiKaynagi(k: GozlemKaydi): GozlemKaynagi {
  return k.tip === "pc_dilim" || k.tip === "pc_hal" || k.tip === "commit" ? "pc" : k.kaynak;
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
// Yukarı: telefon → PC. Serbest metin ve gözlem verisi taşıyan alan YOK [K].
// ---------------------------------------------------------------------------------------------

export const GozlemHello = gozlemMesaj("hello", { device_id: OpakId, client_nonce: Nonce });
/** `signature` = `gozlemKimlikImzaMetni({ rol: "telefon", ... })` imzası, cihazın eşleşmedeki anahtarıyla. */
export const GozlemAuthResponse = gozlemMesaj("auth_response", { signature: Imza });
/**
 * Çekme isteği ve teslim onayı. `gunluk_id` telefonun bildiği günlük kimliğiyse `sonra_sira`'ya kadar olan
 * kayıtlar teslim alınmış sayılır ve `sonra_sira`'dan sonrası gelir. Farklıysa, `null`'sa ya da `sonra_sira`
 * PC'nin verdiği son sırayı aşıyorsa onay yoktur, imleç 0 sayılır (baştan). `azami` verilmezse `PARCA_ADET`.
 */
export const GozlemIste = gozlemMesaj("iste", {
  gunluk_id: GozlemGunlukId.nullable(),
  sonra_sira: GozlemSira,
  azami: z.number().int().min(1).max(GOZLEM_SINIRLARI.PARCA_ADET).optional(),
});
/** Kaynak anahtarı. `basliklar` verilmezse PC'deki değer korunur. */
export const GozlemAyar = gozlemMesaj("ayar", {
  kaynak: GozlemYukariKaynagi,
  acik: z.boolean(),
  basliklar: z.boolean().optional(),
});
/** PC'deki kopyanın silinmesi: `kaynak` verilirse o kaynağın, verilmezse bütün kaynakların kayıtları. */
export const GozlemSil = gozlemMesaj("sil", { kaynak: GozlemYukariKaynagi.optional() });

/** Yukarı çerçevelerin tam listesi (şema testi bunları tek tek tarar). */
export const GOZLEM_YUKARI_SEMALARI = {
  hello: GozlemHello,
  auth_response: GozlemAuthResponse,
  iste: GozlemIste,
  ayar: GozlemAyar,
  sil: GozlemSil,
} as const;

export const GozlemYukari = z.discriminatedUnion("type", [GozlemHello, GozlemAuthResponse, GozlemIste, GozlemAyar, GozlemSil]);
export type GozlemYukari = z.infer<typeof GozlemYukari>;

// ---------------------------------------------------------------------------------------------
// Aşağı: PC → telefon
// ---------------------------------------------------------------------------------------------

/** `server_signature` = `gozlemKimlikImzaMetni({ rol: "pc", ... })` imzası, servisin anahtarıyla. */
export const GozlemAuthChallenge = gozlemMesaj("auth_challenge", { server_nonce: Nonce, server_signature: Imza });
/**
 * Kimlik tamam. `gunluk_id` `null`: PC'de günlük yok (kaynak hiç açılmadı ya da her şey silindi). `son_sira`
 * verilen son sıra (yoksa 0). `server_time_ms` PC saati: telefon saat farkını bundan hesaplar.
 */
export const GozlemWelcome = gozlemMesaj("welcome", {
  gunluk_id: GozlemGunlukId.nullable(),
  son_sira: GozlemSira,
  server_time_ms: ZamanMs,
  kaynaklar: Kaynaklar,
});
/**
 * `iste`'nin yanıtı. `kayitlar` sıra artan; her biri `son_sira`'dan küçük ya da eşit. `son_sira` telefonun yeni
 * imlecidir (kayıt yoksa isteğin geçerli imleci; baştan sayıldıysa 0, yollanan imleçten küçük olabilir). `devami`:
 * PC'de bundan sonra kayıt var. `gunluk_id` bu
 * kayıtların günlüğü; telefonunkinden farklıysa telefon "Günlük kimliği değişince" yolunu izler.
 */
export const GozlemParca = gozlemMesaj("parca", {
  gunluk_id: GozlemGunlukId.nullable(),
  kayitlar: z.array(GozlemKaydi).max(GOZLEM_SINIRLARI.PARCA_ADET),
  son_sira: GozlemSira,
  devami: z.boolean(),
}).superRefine((p, ctx) => {
  let onceki = -1;
  for (const [i, k] of p.kayitlar.entries()) {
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
export const GozlemTamam = gozlemMesaj("tamam", { islem: z.enum(["ayar", "sil"]), kaynaklar: Kaynaklar });
/** Ret; ardından bağlantı kapanır. */
export const GozlemError = gozlemMesaj("error", { code: GozlemKanalHatasi });

export const GozlemAsagi = z.discriminatedUnion("type", [
  GozlemAuthChallenge,
  GozlemWelcome,
  GozlemParca,
  GozlemTamam,
  GozlemError,
]);
export type GozlemAsagi = z.infer<typeof GozlemAsagi>;

/** `/gozlem` yukarı çerçeve çözücüsü: boyut, JSON, sürüm (yalnız `GOZLEM_SURUMU`), şema. Hiç atmaz. */
export const gozlemYukariCoz = (ham: string) => cozumle(GozlemYukari, ham, GOZLEM_AZAMI_CERCEVE.YUKARI, GOZLEM_SURUMU);
/** `/gozlem` aşağı çerçeve çözücüsü (telefon; servis yollamadan önce aynı şemayla denetler). */
export const gozlemAsagiCoz = (ham: string) => cozumle(GozlemAsagi, ham, GOZLEM_AZAMI_CERCEVE.ASAGI, GOZLEM_SURUMU);
