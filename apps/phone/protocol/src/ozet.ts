import { z } from "zod";
import type { CihazKapsami } from "./ajanda.ts";
import { cozumle, type CozumSonucu } from "./cozumle.ts";
import { GOZLEM_ALAN_DESENI } from "./gozlem.ts";
import { HATA_KODLARI } from "./hatalar.ts";
import { utf8Bayt } from "./kanonik.ts";
import { Imza, type ImzaRolu, Nonce, OpakId, ZamanMs } from "./temel.ts";

/**
 * Özet: `/ozet` kanalı (Ezber Z11). "Eren de okusun" anahtarı açıkken eşleşmiş ajanda cihazı (telefon) önceki
 * günün türetilmiş özetini PC'ye bu yoldan yollar ve PC'deki asistanın yazdığı notları buradan çeker. Akış, rıza,
 * silme ve sınırlar `docs/OZET.md`'de; tasarım `apps/ajanda/tasarim/EZBER.md` §5.
 *
 * Telefondan PC'ye veri taşıyan TEK kanal budur ve yalnız rızayla: `/gozlem` yine veri taşıyamaz. Özet şeması
 * kapalıdır (`test/ozet.test.ts` yapısından sabitler): bilinmeyen alan hatadır; her metin alanı tek satırlık kısa
 * bir ad, kod, gün ya da alan adıdır (ileti metni, arama sorgusu, pencere başlığı için alan yok); her sayı tam
 * sayıdır (koordinat sığmaz); saatler günün dakikasıdır ve 15 (yerlerde 30) dakikanın katıdır (ince zaman serisi
 * sığmaz); her dizi sınırlıdır; gövde en çok `OZET_GOVDE_BAYT`.
 */

/** `/ozet` kanal sürümü. Öteki kanallardan bağımsızdır; alan, çerçeve, kapalı liste öğesi ya da sınır değişikliği artıştır. */
export const OZET_SURUMU = 1 as const;

/** İmza öneki. Sürümden türemez; öteki kanalların öneklerinden farklıdır (bir kanalın imzası öbüründe geçmez). */
export const OZET_IMZA_ONEKI = "eren-ozet-auth-v1";

/** Bu kanalı açabilen cihaz kapsamları: yalnız ajanda cihazı. */
export const OZET_KAPSAMLARI = ["ajanda"] as const satisfies readonly CihazKapsami[];

export function ozetKapsamdaMi(kapsam: CihazKapsami): boolean {
  return (OZET_KAPSAMLARI as readonly string[]).includes(kapsam);
}

/**
 * Karakter sınırları UTF-16 birimi, bayt sınırları UTF-8, adet sınırları öğe sayısıdır.
 */
export const OZET_SINIRLARI = {
  /** `ozet.govde`'nin JSON hâlinin en çok baytı (EZBER.md §5.2). */
  GOVDE_BAYT: 16 * 1024,
  /** Ad alanlarının (uygulama, kanal, proje, yer, konuşma takma adı) en çok uzunluğu. */
  AD: 48,
  /** Ezber anahtarının en çok uzunluğu. */
  ANAHTAR: 160,
  /** Not metninin en çok uzunluğu (EZBER.md §5.5). */
  NOT_METNI: 600,
  /** Öneri başlığının en çok uzunluğu. */
  ONERI_BASLIGI: 80,
  /** Bir `notlar` yanıtındaki en çok not; `notlar_iste.azami`'nin üst sınırı. */
  NOTLAR_ADET: 50,
  /** Bir `notlar` yanıtındaki notların JSON hâlinin en çok baytı (zarf hariç). */
  NOTLAR_BAYT: 128 * 1024,
  /** Özet gününün PC gününe göre en çok kaç gün geride olabileceği; PC'deki saklama süresi de budur. */
  GUN_GERI: 30,
  /** Özet gününün PC gününe göre en çok kaç gün ileride olabileceği (saat dilimi payı). */
  GUN_ILERI: 1,
} as const;

/** Çerçeve sınırları (UTF-16 birimi; servis taşıma katmanında aynı sayıyı baytta uygular). */
export const OZET_AZAMI_CERCEVE = {
  YUKARI: 20 * 1024,
  ASAGI: 160 * 1024,
} as const;

/**
 * `/ozet` karşılıklı sınamasında imzalanan metin (UTF-8, ECDSA P-256 + SHA-256, DER). Satırlar: önek, rol,
 * `kanal:ozet`, `kapsam:ajanda`, `device_id`, `client_nonce`, `server_nonce`; ayırıcı tek `\n`, sonda satır sonu yok.
 */
export function ozetKimlikImzaMetni(girdi: { rol: ImzaRolu; device_id: string; client_nonce: string; server_nonce: string }): string {
  return [OZET_IMZA_ONEKI, girdi.rol, "kanal:ozet", "kapsam:ajanda", girdi.device_id, girdi.client_nonce, girdi.server_nonce].join("\n");
}

const ozetMesaj = <T extends string, S extends z.ZodRawShape>(type: T, alanlar: S) =>
  z.strictObject({ v: z.literal(OZET_SURUMU), type: z.literal(type), ...alanlar });

// ---------------------------------------------------------------------------------------------
// Ortak alanlar
// ---------------------------------------------------------------------------------------------

/** Denetim, biçim ve satır/paragraf ayırıcı karakteri olmayan tek satır. */
const TEK_SATIR = /^[^\p{Cc}\p{Cf}\p{Zl}\p{Zp}]+$/u;

/**
 * Kısa ad: uygulamanın görünen adı, kanal ya da sanatçı, proje, adlı yer ("adsız yer 2"), konuşmanın takma adı
 * ("konuşma 4") ya da kullanıcının verdiği ad. Tek satır, en çok `AD`. Telefon adı buna göre kırpar.
 */
export const OzetAd = z.string().min(1).max(OZET_SINIRLARI.AD).regex(TEK_SATIR);
/** Küçük harfli kod (uygulama türü, etkinlik türü). */
export const OzetKod = z.string().regex(/^[a-z][a-z0-9_]{0,31}$/);

const GUN_DESENI = /^(\d{4})-(\d{2})-(\d{2})$/;
/** Takvim günü `YYYY-MM-DD` (telefonun yerel günü). */
export const OzetGun = z
  .string()
  .regex(GUN_DESENI)
  .refine((g) => {
    const e = GUN_DESENI.exec(g);
    if (e === null) return false;
    const [y, a, d] = [Number(e[1]), Number(e[2]), Number(e[3])];
    const t = new Date(Date.UTC(y, a - 1, d));
    return y >= 2000 && t.getUTCFullYear() === y && t.getUTCMonth() === a - 1 && t.getUTCDate() === d;
  }, "geçersiz gün");

/** Süre, dakika (bir günde en çok 1 440). */
export const OzetDk = z.number().int().min(0).max(1440);
/** Sayı (bildirim, ziyaret). */
export const OzetAdet = z.number().int().min(0).max(1_000_000);
/** Günün dakikası, 15'in katı (00:00 = 0, 24:00 = 1 440). */
export const OzetSaat15 = z.number().int().min(0).max(1440).multipleOf(15);
/** Günün dakikası, 30'un katı (yer blokları). */
export const OzetSaat30 = z.number().int().min(0).max(1440).multipleOf(30);
/** Uyku ucu: özet gününün 00:00'ına göre dakika, 15'in katı; önceki akşam eksidir (-720 = önceki gün 12:00). */
export const OzetUykuUcu = z.number().int().min(-720).max(1440).multipleOf(15);
/** Not sırası: cihazın notları içinde tekil ve artan. */
export const OzetSira = z.number().int().min(0).max(Number.MAX_SAFE_INTEGER);

/** Kapsamı ölçülen kaynaklar (telefonun `Kaynak` anahtarları ve PC kaynakları). Kapalı liste. */
export const OZET_KAPSAM_KAYNAKLARI = ["ekran", "adim", "sarj", "ajanda", "medya", "bildirim", "konum", "saglik", "pc", "steam", "psn"] as const;

/**
 * Özete girebilen Ezber madde türleri (EZBER.md §2.2). `ilgi.arama` YOK: arama sorguları özete girmez (§11 soru 4);
 * `yer.ad_onerisi` madde değil fiştir.
 */
export const OZET_EZBER_TURLERI = [
  "rutin.yer",
  "rutin.is",
  "yer.sure",
  "ilgi.medya",
  "ilgi.site",
  "ilgi.proje",
  "ilgi.oyun",
  "konusma",
  "ritim.uyanma",
  "ritim.yatma",
  "ritim.ilk_dokunus",
  "degisim",
] as const;

const turDeseni = OZET_EZBER_TURLERI.map((t) => t.replaceAll(".", "\\.")).join("|");
/**
 * Ezber anahtarı (EZBER.md §2.1): izinli bir türle başlar, ardından en çok 8 `:`'lı tek satırlık parça, ör.
 * `rutin.yer:Y3:sal:10:00-12:00`. Aramaya dayanan anahtar (bir parçası büyük/küçük harf fark etmeden `ilgi.arama`)
 * tutmaz; adın içinde "arama" harflerinin geçmesi (ör. "Karaman") aramaya dayanmak değildir.
 */
export const OzetEzberAnahtari = z
  .string()
  .max(OZET_SINIRLARI.ANAHTAR)
  .regex(new RegExp(`^(?:${turDeseni})(?::[^:\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}]{1,48}){0,8}$`, "u"))
  .refine((a) => !a.split(":").some((p) => p.trim().toLowerCase() === "ilgi.arama"), "arama anahtarı özete girmez");

/** Kayıt edilebilir alan adı (`/gozlem`'in `GOZLEM_ALAN_DESENI`'yle aynı): yol, sorgu, kapı, adres yok. */
export const OzetAlan = z.string().regex(GOZLEM_ALAN_DESENI);

// ---------------------------------------------------------------------------------------------
// Özet gövdesi (EZBER.md §5.2). Bölümler isteğe bağlıdır (telefonun özet ayarında kapatılan bölüm yoktur);
// `kapsam` ve `kisaltildi` her zaman vardır.
// ---------------------------------------------------------------------------------------------

const AdSure = z.strictObject({ ad: OzetAd, dk: OzetDk });
const AdAdet = z.strictObject({ ad: OzetAd, adet: OzetAdet });

export const OzetKapsam = z.strictObject({
  kaynak: z.enum(OZET_KAPSAM_KAYNAKLARI),
  /** Kaynağın o gün gözlenen oranı, yüzde, 10'un katı. */
  oran: z.number().int().min(0).max(100).multipleOf(10),
});

/** Telefon: toplam ekran süresi, en uzun 5 uygulama, ilk ve son dokunuş (15 dk). */
export const OzetTelefon = z.strictObject({
  ekran_dk: OzetDk,
  uygulamalar: z.array(AdSure).max(5),
  ilk_dokunus: OzetSaat15.nullable(),
  son_dokunus: OzetSaat15.nullable(),
});

/** Medya: en uzun 5 kanal ya da sanatçı ve süresi. Video ve parça adı yok (§11 soru 9). */
export const OzetMedya = z.strictObject({ kanallar: z.array(AdSure).max(5) });

/** PC: tür başına süre, proje başına süre, commit sayısı, en çok 10 alan adı. Arama sorgusu yok (§11 soru 4). */
export const OzetPc = z.strictObject({
  turler: z.array(z.strictObject({ tur: OzetKod, dk: OzetDk })).max(16),
  projeler: z.array(AdSure).max(10),
  commit: z.number().int().min(0).max(10_000),
  /** `dk`: başlık eşleşmesinden ölçülen süre; ölçülemediyse `null` (yalnız ziyaret sayısı). */
  alanlar: z.array(z.strictObject({ alan: OzetAlan, ziyaret: OzetAdet, dk: OzetDk.nullable() })).max(10),
});

const blokDogru = (b: { bas: number; bit: number }): boolean => b.bas < b.bit;
/** Adlı yer başına süre ve 30 dakikalık bloklar `[bas, bit)`. Koordinat yok. */
export const OzetYer = z.strictObject({
  ad: OzetAd,
  dk: OzetDk,
  bloklar: z.array(z.strictObject({ bas: OzetSaat30, bit: OzetSaat30 }).refine(blokDogru, "bas bit'ten önce olmalı")).max(48),
});

/** Sağlık: uyku başlangıcı ve bitişi (15 dk), adım toplamı. */
export const OzetSaglik = z.strictObject({
  uyku_bas: OzetUykuUcu.nullable(),
  uyku_bit: OzetUykuUcu.nullable(),
  adim: z.number().int().min(0).max(200_000).nullable(),
});

/** Bildirimler: uygulama başına sayı; en çok bildirim gelen 5 konuşma (takma ad ya da kullanıcının verdiği ad). */
export const OzetBildirimler = z.strictObject({
  uygulamalar: z.array(AdAdet).max(20),
  konusmalar: z.array(AdAdet).max(5),
});

export const OZET_PLAN_DURUMLARI = ["eklendi", "bekliyor", "onaylandi", "reddedildi", "geri_alindi"] as const;
/** Bildirimden doğan plan (EZBER.md §4.9): ne zaman, hangi tür, nasıl girdi, ne oldu. İleti metni yok. */
export const OzetPlan = z.strictObject({
  tarih: OzetGun,
  dk: OzetSaat15.nullable(),
  tur: OzetKod,
  yol: z.enum(["kendiliginden", "fis"]),
  durum: z.enum(OZET_PLAN_DURUMLARI),
  konusma: OzetAd.nullable(),
});

/** Ezber: o günün taze maddelerinin türü ve anahtarı; kullanıcının `yanlis` dediği anahtarlar. Madde cümlesi yok. */
export const OzetEzber = z.strictObject({
  taze: z.array(z.strictObject({ tur: z.enum(OZET_EZBER_TURLERI), anahtar: OzetEzberAnahtari })).max(30),
  yanlis: z.array(OzetEzberAnahtari).max(50),
});

export const OzetGovdesi = z.strictObject({
  kapsam: z.array(OzetKapsam).max(OZET_KAPSAM_KAYNAKLARI.length),
  telefon: OzetTelefon.optional(),
  medya: OzetMedya.optional(),
  pc: OzetPc.optional(),
  yerler: z.array(OzetYer).max(20).optional(),
  saglik: OzetSaglik.optional(),
  bildirimler: OzetBildirimler.optional(),
  planlar: z.array(OzetPlan).max(20).optional(),
  ezber: OzetEzber.optional(),
  /** Gövde `GOVDE_BAYT`'a sığmadığı için telefon alttaki listeleri kısalttı. */
  kisaltildi: z.boolean(),
});
export type OzetGovdesi = z.infer<typeof OzetGovdesi>;

/** Gövdenin bayt boyu (servis ve telefon aynı ölçüyü kullanır): `JSON.stringify` çıktısının UTF-8 uzunluğu. */
export const ozetGovdeBayti = (govde: unknown): number => utf8Bayt(JSON.stringify(govde)).length;

// ---------------------------------------------------------------------------------------------
// Notlar (PC → telefon)
// ---------------------------------------------------------------------------------------------

/** Not metni: eylemsiz düz metin; satır sonu (`\n`) dışında denetim ve biçim karakteri yok. */
export const OzetNotMetni = z
  .string()
  .min(1)
  .max(OZET_SINIRLARI.NOT_METNI)
  .regex(/^(?:[^\p{Cc}\p{Cf}\p{Zl}\p{Zp}]|\n)+$/u);

export const OzetOneri = z.strictObject({
  baslik: z.string().min(1).max(OZET_SINIRLARI.ONERI_BASLIGI).regex(TEK_SATIR),
  tarih: OzetGun.nullable(),
  /** Günün dakikası; saat yoksa `null`. */
  dk: z.number().int().min(0).max(1439).nullable(),
});

const notTuruTutarli = (n: { tur: string; oneri?: unknown }): boolean => (n.tur === "oneri") === (n.oneri !== undefined);
const NOT_TURU_HATASI = { message: "oneri yalnız ve her zaman tur 'oneri' ise", path: ["oneri"] };

const notAlanlari = {
  tur: z.enum(["not", "oneri"]),
  metin: OzetNotMetni,
  /** Notun dayandığı özet günleri. */
  dayanak_gunler: z.array(OzetGun).max(31),
  oneri: OzetOneri.optional(),
};

/** Notu yazanın (Z12 okuma işi) verdiği alanlar; sıra ve anı depo verir. */
export const OzetNotGirdisi = z.strictObject(notAlanlari).refine(notTuruTutarli, NOT_TURU_HATASI);
export type OzetNotGirdisi = z.infer<typeof OzetNotGirdisi>;

export const OzetNotu = z
  .strictObject({ sira: OzetSira.min(1), an_ms: ZamanMs, ...notAlanlari })
  .refine(notTuruTutarli, NOT_TURU_HATASI);
export type OzetNotu = z.infer<typeof OzetNotu>;

// ---------------------------------------------------------------------------------------------
// Hata
// ---------------------------------------------------------------------------------------------

/**
 * `/ozet` `error` kümesi: `HATA_KODLARI`'nın altkümesi ve kanala özgü `kapali` (PC'de bu cihazın anahtarı kapalı;
 * özet yazılmadı). `kapali` yalnız bu kanala gider; genel listeye girmez (öteki kanallar onu hiç yollamaz).
 */
export const OZET_KANAL_HATALARI = [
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
  "kapali",
] as const satisfies readonly (((typeof HATA_KODLARI)[number]) | "kapali")[];
export const OzetKanalHatasi = z.enum(OZET_KANAL_HATALARI);
export type OzetKanalHatasi = z.infer<typeof OzetKanalHatasi>;

// ---------------------------------------------------------------------------------------------
// Çerçeveler
// ---------------------------------------------------------------------------------------------

export const OzetHello = ozetMesaj("hello", { device_id: OpakId, client_nonce: Nonce });
/** `signature` = `ozetKimlikImzaMetni({ rol: "telefon", ... })` imzası, cihazın eşleşmedeki anahtarıyla. */
export const OzetAuthResponse = ozetMesaj("auth_response", { signature: Imza });
/** "Eren de okusun" anahtarı: PC'de bu cihaz için saklanır. Rıza YALNIZ bu çerçeveyle açılır. */
export const OzetAyar = ozetMesaj("ayar", { acik: z.boolean() });
/** Bir günün özeti. Aynı gün yeniden gelirse öncekinin yerini alır. PC anahtarı kapalıysa `error{kapali}`. */
export const OzetOzet = ozetMesaj("ozet", { gun: OzetGun, govde: OzetGovdesi }).refine(
  (m) => ozetGovdeBayti(m.govde) <= OZET_SINIRLARI.GOVDE_BAYT,
  { message: "govde GOVDE_BAYT'ı aşıyor", path: ["govde"] },
);
/** `sonra_sira`'dan sonraki notlar. `azami` verilmezse `NOTLAR_ADET`. */
export const OzetNotlarIste = ozetMesaj("notlar_iste", {
  sonra_sira: OzetSira,
  azami: z.number().int().min(1).max(OZET_SINIRLARI.NOTLAR_ADET).optional(),
});
/** Bu cihazın PC'deki özetlerini ve notlarını siler; anahtarı değiştirmez. */
export const OzetSil = ozetMesaj("sil", {});
/**
 * Z12: okuma işi üç ardışık hatayla durduysa (`welcome.okuma` `durdu`) TEK bir deneme için yeniden açar (EZBER.md
 * §5.8 "Yeniden dene"; `docs/OZET.md` "Okuma işi"). O deneme de başarısızsa iş yeniden durur. Cihaz başına günde en
 * çok bir kez açar; okumayı hemen başlatmaz, işin bir sonraki yoklamasında (en çok 10 dk) koşullar yine denetlenir
 * (yeni özet, aylık sınır). Durmamış işte hiçbir şeyi değiştirmez (hata beklemesi atlatılamaz). Yanıt her durumda
 * `tamam{islem:"yeniden_dene"}`; işin hâli sonraki `welcome.okuma`'dadır. Telefon bunu yalnız `welcome.okuma`
 * `durdu` iken yollar: Z12'den eski servis `durdu` demez ve bu çerçeveyi `gecersiz_mesaj` ile reddeder.
 */
export const OzetYenidenDene = ozetMesaj("yeniden_dene", {});

export const OzetAuthChallenge = ozetMesaj("auth_challenge", { server_nonce: Nonce, server_signature: Imza });
export const OZET_OKUMA_DURUMLARI = ["hazir", "durdu", "ay_siniri"] as const;
/**
 * Kimlik tamam. `acik`: PC'deki anahtar (bu cihaz için). `saglayici`: asistanın model sağlayıcısının adı (rıza
 * metnine girer). `son_ozet_gunu`: PC'deki en yeni özetin günü. `son_not_sira`: verilen son not sırası (yoksa 0).
 * `ay_okuma`/`ay_siniri`: bu ay yapılan okuma ve aylık sınır. `okuma`: okuma işinin hâli.
 */
export const OzetWelcome = ozetMesaj("welcome", {
  acik: z.boolean(),
  saglayici: OzetAd,
  son_ozet_gunu: OzetGun.nullable(),
  son_not_sira: OzetSira,
  ay_okuma: z.number().int().min(0).max(10_000),
  ay_siniri: z.number().int().min(0).max(10_000),
  okuma: z.enum(OZET_OKUMA_DURUMLARI),
  server_time_ms: ZamanMs,
});
/** `ozet` kalıcı olarak yazıldı. */
export const OzetAlindi = ozetMesaj("alindi", { gun: OzetGun });
/**
 * `notlar_iste`'nin yanıtı. `kayitlar` sıra artan, her biri `son_sira`'yı aşmaz. `son_sira` telefonun yeni imleci.
 * `devami`: PC'de bundan sonra not var.
 */
export const OzetNotlar = ozetMesaj("notlar", {
  kayitlar: z.array(OzetNotu).max(OZET_SINIRLARI.NOTLAR_ADET),
  son_sira: OzetSira,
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
});
/** `ayar`, `sil` ya da `yeniden_dene` uygulandı; `acik` PC'deki güncel anahtar. */
export const OzetTamam = ozetMesaj("tamam", { islem: z.enum(["ayar", "sil", "yeniden_dene"]), acik: z.boolean() });
/** Ret; ardından bağlantı kapanır. */
export const OzetError = ozetMesaj("error", { code: OzetKanalHatasi });

/** Yukarı çerçevelerin tam listesi (şema testi bunları tek tek tarar). */
export const OZET_YUKARI_SEMALARI = {
  hello: OzetHello,
  auth_response: OzetAuthResponse,
  ayar: OzetAyar,
  ozet: OzetOzet,
  notlar_iste: OzetNotlarIste,
  sil: OzetSil,
  yeniden_dene: OzetYenidenDene,
} as const;
export const OzetYukari = z.discriminatedUnion("type", [OzetHello, OzetAuthResponse, OzetAyar, OzetOzet, OzetNotlarIste, OzetSil, OzetYenidenDene]);
export type OzetYukari = z.infer<typeof OzetYukari>;
export const OzetAsagi = z.discriminatedUnion("type", [OzetAuthChallenge, OzetWelcome, OzetAlindi, OzetNotlar, OzetTamam, OzetError]);
export type OzetAsagi = z.infer<typeof OzetAsagi>;

/** `/ozet` yukarı çerçeve çözücüsü: boyut, JSON, sürüm, şema. Hiç atmaz. */
export const ozetYukariCoz = (ham: string): CozumSonucu<OzetYukari> => cozumle(OzetYukari, ham, OZET_AZAMI_CERCEVE.YUKARI, OZET_SURUMU);
/** `/ozet` aşağı çerçeve çözücüsü (telefon; servis yollamadan önce aynı şemayla denetler). */
export const ozetAsagiCoz = (ham: string): CozumSonucu<OzetAsagi> => cozumle(OzetAsagi, ham, OZET_AZAMI_CERCEVE.ASAGI, OZET_SURUMU);
