import { z } from "zod";
import { cozumle, type CozumSonucu } from "./cozumle.ts";
import { HATA_KODLARI } from "./hatalar.ts";
import { Imza, Nonce, OpakId } from "./temel.ts";
import { BagId, Hex16, TurneKart, TurneImza, TurneMs, TurneZarf, turneJsonDenetle } from "./turne.ts";

/**
 * `/vestiyer` kanalı (Turne aşama 1): PC'nin kör posta kutusu. Bağlı cihazlar birbirine şifreli zarf (`turne.ts`)
 * bırakır ve kendi kutularını çeker. PC zarfı açamaz; yalnız gönderen, alıcı, opak yuva, boy ve zamanı görür.
 * Sözleşme `docs/VESTIYER.md` "Vestiyer taşıması"; vektörler `vektorler/vestiyer-mesaj.json`. Servis tarafı T2'dir.
 */

/** `/vestiyer` kanal sürümü; öteki kanallardan bağımsız artar. */
export const VESTIYER_SURUMU = 1 as const;

/** Kimlik imza metninin öneki (PC eşleşme anahtarlarıyla; `eren-gozlem-auth-v1` ve öbürlerinden farklı). */
export const VESTIYER_IMZA_ONEKI = "eren-vestiyer-auth-v1";
/** Bağ metninin öneki (cihazın bağ imza anahtarıyla). */
export const VESTIYER_BAG_ONEKI = "eren-vestiyer-bag-v1";

export const VESTIYER_SINIRLARI = {
  /** Bir `kutu` yanıtında en çok zarf; `al.azami`'nin üst sınırı. */
  KUTU_ADET: 100,
  /** Bir `kutu` yanıtındaki zarfların JSON hâllerinin toplam en çok baytı (servis uyar). */
  KUTU_BAYT: 768 * 1024,
  /** Alıcı başına teslim edilmemiş en çok zarf ve bayt. */
  BEKLEYEN_ZARF: 2000,
  BEKLEYEN_BAYT: 32 * 1024 * 1024,
  /** Teslim edilmemiş zarfın en uzun saklanma süresi. */
  SAKLAMA_MS: 30 * 24 * 60 * 60 * 1000,
  /**
   * Cihaz başına (bağlantı değil: yeniden bağlanmak sayacı sıfırlamaz) kayan bir dakikada en çok `koy`. Başka bir
   * nedenle reddedilen `koy` da sayılır; `cok_sik` ile reddedilen sayılmaz.
   */
  KOY_DAKIKA: 60,
  /** `haber` en sık bu aralıkla. */
  HABER_ARALIGI_MS: 2000,
  /** Servisin bağlantı başına kabul ettiği en çok bekleyen (yanıtı yollanmamış) çerçeve; fazlası `gecersiz_mesaj` ile kapatır. */
  BEKLEYEN_CERCEVE: 4,
  /** Servisin gönderim tamponunda istemcinin okumadığı en çok bayt (iki aşağı çerçeve); aşılınca `gecersiz_mesaj` ile kapatır. */
  OKUNMAMIS_BAYT: 4 * 1024 * 1024,
  /** Kimlik bu süre içinde bitmeli. */
  KIMLIK_MS: 10_000,
} as const;

/** Çerçeve sınırları (UTF-16 birimi; taşıma katmanı aynı sayıyı baytta uygular). */
export const VESTIYER_AZAMI_CERCEVE = {
  YUKARI: 512 * 1024,
  ASAGI: 2 * 1024 * 1024,
} as const;

export type VestiyerRolu = "cihaz" | "pc";

/** Karşılıklı sınamanın metni (PC eşleşme anahtarlarıyla imzalanır). */
export function vestiyerKimlikImzaMetni(g: { rol: VestiyerRolu; device_id: string; client_nonce: string; server_nonce: string }): string {
  return [VESTIYER_IMZA_ONEKI, g.rol, "kanal:vestiyer", "kapsam:ajanda", g.device_id, g.client_nonce, g.server_nonce].join("\n");
}

/** Bağ metni: cihazın bu bağlantıda `bag_id`'nin sahibi olduğunu bağ imza anahtarıyla kanıtlar. */
export function vestiyerBagImzaMetni(g: { device_id: string; bag_id: string; client_nonce: string; server_nonce: string }): string {
  return [VESTIYER_BAG_ONEKI, g.device_id, g.bag_id, g.client_nonce, g.server_nonce].join("\n");
}

/** `error` kümesi: `HATA_KODLARI` altkümesi ve kanala özgü `kart_gecersiz`. Ardından bağlantı kapanır. */
export const VESTIYER_KANAL_HATALARI = [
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
  "kart_gecersiz",
] as const satisfies readonly ((typeof HATA_KODLARI)[number] | "kart_gecersiz")[];
export const VestiyerKanalHatasi = z.enum(VESTIYER_KANAL_HATALARI);

/** `sonuc.code` (bağlantı kapanmaz). */
export const VESTIYER_SONUC_KODLARI = ["alici_bilinmiyor", "kota_asildi", "zarf_gecersiz", "cok_sik"] as const;
export const VestiyerSonucKodu = z.enum(VESTIYER_SONUC_KODLARI);

const m = <T extends string, S extends z.ZodRawShape>(type: T, alanlar: S) =>
  z.strictObject({ v: z.literal(VESTIYER_SURUMU), type: z.literal(type), ...alanlar });

export const VestiyerSira = z.number().int().min(0).max(Number.MAX_SAFE_INTEGER);
export const IstekId = z.string().regex(/^[A-Za-z0-9_-]{1,32}$/);

// Yukarı (cihaz → PC)
export const VestiyerHello = m("hello", { device_id: OpakId, client_nonce: Nonce });
/** `signature`: kimlik metni (`rol = cihaz`), PC eşleşme anahtarıyla. `bag_imza`: bağ metni, bağ imza anahtarıyla. */
export const VestiyerAuthResponse = m("auth_response", { signature: Imza, kart: TurneKart, bag_imza: TurneImza });
/** Zarf bırak. Alıcı `zarf.alici`'dir; `zarf.gonderen` bağlantının `bag_id`'si olmalı (değilse `zarf_gecersiz`). */
export const VestiyerKoy = m("koy", { istek_id: IstekId, yuva: BagId, zarf: TurneZarf });
/** Kutuyu çek ve `sonra_sira`'ya kadarını onayla (`kutu_id` tutuyorsa). */
export const VestiyerAl = m("al", {
  kutu_id: Hex16.nullable(),
  sonra_sira: VestiyerSira,
  azami: z.number().int().min(1).max(VESTIYER_SINIRLARI.KUTU_ADET).optional(),
});
/** Bu bağlantının `bag_id`'siyle bırakılmış, teslim edilmemiş zarfları sil (alıcı ve yuvayla daraltılır). */
export const VestiyerGeriAl = m("geri_al", { istek_id: IstekId, alici: BagId.optional(), yuva: BagId.optional() });

// Aşağı (PC → cihaz)
export const VestiyerAuthChallenge = m("auth_challenge", { server_nonce: Nonce, server_signature: Imza });
export const VestiyerKota = z.strictObject({ azami_bayt: VestiyerSira, kullanilan_bayt: VestiyerSira, azami_zarf: VestiyerSira });
export const VestiyerWelcome = m("welcome", { kutu_id: Hex16, son_sira: VestiyerSira, server_time_ms: TurneMs, kota: VestiyerKota });
export const VestiyerSonuc = m("sonuc", {
  istek_id: IstekId,
  ok: z.boolean(),
  sira: VestiyerSira.optional(),
  silinen: VestiyerSira.optional(),
  code: VestiyerSonucKodu.optional(),
}).refine((s) => s.ok === (s.code === undefined), { message: "ok iken code yok, değilken var", path: ["code"] });
/**
 * Kutudaki zarf. `zarf` burada yalnız bir JSON nesnesidir: alıcı her birini zarf kurallarıyla kendisi denetler; bozuk
 * bir zarf kutunun tamamını geçersiz kılmaz ve imleci tıkamaz.
 */
export const VestiyerKutuOgesi = z.strictObject({
  sira: z.number().int().min(1).max(Number.MAX_SAFE_INTEGER),
  yuva: BagId,
  konma_ms: TurneMs,
  zarf: z.record(z.string(), z.unknown()),
});
export const VestiyerKutu = m("kutu", {
  kutu_id: Hex16,
  zarflar: z.array(VestiyerKutuOgesi).max(VESTIYER_SINIRLARI.KUTU_ADET),
  son_sira: VestiyerSira,
  devami: z.boolean(),
}).superRefine((k, ctx) => {
  let onceki = 0;
  for (const [i, o] of k.zarflar.entries()) {
    if (o.sira <= onceki || o.sira > k.son_sira) {
      ctx.addIssue({ code: "custom", message: "sıra kesin artan ve son_sira'yı aşmayan olmalı", path: ["zarflar", i, "sira"] });
      return;
    }
    onceki = o.sira;
  }
});
export const VestiyerHaber = m("haber", { son_sira: VestiyerSira });
export const VestiyerError = m("error", { code: VestiyerKanalHatasi });

export const VESTIYER_YUKARI_SEMALARI = {
  hello: VestiyerHello,
  auth_response: VestiyerAuthResponse,
  koy: VestiyerKoy,
  al: VestiyerAl,
  geri_al: VestiyerGeriAl,
} as const;
export const VestiyerYukari = z.discriminatedUnion("type", [VestiyerHello, VestiyerAuthResponse, VestiyerKoy, VestiyerAl, VestiyerGeriAl]);
export type VestiyerYukari = z.infer<typeof VestiyerYukari>;
export const VestiyerAsagi = z.discriminatedUnion("type", [
  VestiyerAuthChallenge,
  VestiyerWelcome,
  VestiyerSonuc,
  VestiyerKutu,
  VestiyerHaber,
  VestiyerError,
]);
export type VestiyerAsagi = z.infer<typeof VestiyerAsagi>;

/**
 * Boyut (`mesaj_cok_buyuk`), Turne JSON metni kuralları (`turneJsonDenetle`: sayı yazımı, eşsiz vekil, derinlik,
 * yinelenen anahtar; `gecersiz_mesaj`), sonra `cozumle`'nin sürüm ve şema denetimi. Hiç atmaz.
 */
function vestiyerCozumle<S extends z.ZodType>(sema: S, ham: string, sinir: number): CozumSonucu<z.infer<S>> {
  if (ham.length <= sinir && turneJsonDenetle(ham) !== undefined) return { ok: false, kod: "gecersiz_mesaj", yollar: [] };
  return cozumle(sema, ham, sinir, VESTIYER_SURUMU);
}

/** Yukarı çerçeve çözücüsü: boyut, JSON metni, sürüm (`protokol_uyumsuz`), şema (`gecersiz_mesaj`). Hiç atmaz. */
export const vestiyerYukariCoz = (ham: string): CozumSonucu<VestiyerYukari> =>
  vestiyerCozumle(VestiyerYukari, ham, VESTIYER_AZAMI_CERCEVE.YUKARI);
/** Aşağı çerçeve çözücüsü (istemci). */
export const vestiyerAsagiCoz = (ham: string): CozumSonucu<VestiyerAsagi> =>
  vestiyerCozumle(VestiyerAsagi, ham, VESTIYER_AZAMI_CERCEVE.ASAGI);
