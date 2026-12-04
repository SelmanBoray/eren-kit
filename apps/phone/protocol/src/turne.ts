import { z } from "zod";
import { iyiBicimliMi, sha256Hex, utf8Bayt } from "./kanonik.ts";

/**
 * Turne (aşama 1): telefonun hesaplanmış sayfalarını (Kulis, Ezber) bağlı ekranlı cihaza (iPad) uçtan uca şifreli
 * yollaması; PC yalnız kör vestiyerdir (`vestiyer.ts`). Normatif sözleşme `docs/VESTIYER.md`; vektörler
 * `vektorler/turne-*.json`. Tasarım ve gerekçe `apps/ajanda/tasarim/TURNE.md` §4, §9.
 *
 * Bu dosya saftır: şemalar, imza metinleri, `info`, açık metin çerçevesi ve sınırlar. Kripto (ECDSA, ECDH, HPKE,
 * HMAC) burada yoktur; her platform kendi kitaplığıyla yapar. Başvuru gerçeklemesi yalnız vektör üretmek ve sınamak
 * içindir (`test/turne/`), sözleşme ona dayanmaz.
 */

/** Kart, QR, zarf ve içerik çerçevesinin sürümü. Önekler sürümü taşır: başka sürümün imzası ve anahtarı burada geçmez. */
export const TURNE_SURUMU = 1 as const;

/** Etki alanı önekleri. Her imzalı ya da özetlenen metin farklı bir önekle başlar; hiçbir alan `\n` içeremez. */
export const TURNE_ONEKLERI = {
  KART: "eren-turne-kart-v1",
  ZARF_INFO: "eren-turne-zarf-v1",
  ZARF_IMZA: "eren-turne-zarf-imza-v1",
  TANISMA: "eren-turne-tanisma-v1",
  SAS: "eren-turne-sas-v1",
  YUVA: "eren-turne-yuva-v1",
} as const;

/** HPKE takımı (RFC 9180): temel kip, DHKEM(P-256, HKDF-SHA256), HKDF-SHA256, AES-256-GCM. */
export const TURNE_HPKE = {
  MOD: 0x00,
  KEM: 0x0010,
  KDF: 0x0001,
  AEAD: 0x0002,
  /** `enc`: sıkıştırılmamış SEC1 noktası. */
  ENC_BAYT: 65,
  ETIKET_BAYT: 16,
} as const;

/** Bayt sınırları UTF-8 (ya da çözülmüş ikili), karakter sınırları UTF-16 birimi, adet sınırları öğe sayısıdır. */
export const TURNE_SINIRLARI = {
  /** Açık metin çerçevesi bu boyun katına sıfırla tamamlanır. */
  BLOK: 1024,
  /** Açık metin çerçevesinin en çok boyu (256 KiB); içerik JSON'u en çok bundan 4 eksik. */
  ACIK_METIN_AZAMI: 256 * 1024,
  /** `sifreli`'nin çözülmüş boyu: en az bir blok + etiket, en çok azami + etiket. */
  SIFRELI_EN_AZ: 1024 + 16,
  SIFRELI_AZAMI: 256 * 1024 + 16,
  /** Zarf JSON'unun en çok uzunluğu (UTF-16 birimi; en büyük `sifreli` 349 548 karakterdir). */
  ZARF_METIN_AZAMI: 350 * 1024,
  /** QR içeriğinin en çok baytı. */
  QR_BAYT: 1200,
  ETIKET: 40,
  /** DER ECDSA P-256 imzası en çok 72 bayt (base64 96 karakter). */
  IMZA_DER_AZAMI: 72,
  IMZA_DER_EN_AZ: 8,
  SEMA_ADET: 16,
  SIL_YUVA_ADET: 64,
  DIZIN_ADET: 64,
  /** Bir cihazın en çok bağlı cihazı (arayüz sınırı; kabloda denetlenmez). */
  BAGLI_CIHAZ: 8,
  /**
   * Bir JSON metninde iç içe kap (nesne ya da dizi) sayısının üst sınırı; en dıştaki kap 1'dir. Şemaların gerektirdiği
   * en çok 6'dır (görünüm gövdesi içerikte; `/vestiyer` `kutu` çerçevesi 4); kalan pay yeni görünüm şemaları içindir.
   */
  JSON_DERINLIK: 32,
} as const;

/** Zaman kuralları (ms). */
export const TURNE_ZAMAN = {
  /** Zarf `olusma_ms`'i alıcının saatine göre en çok bu kadar ileride olabilir. */
  ILERI_MS: 24 * 60 * 60 * 1000,
  /** Zarf `olusma_ms`'i en çok bu kadar eski olabilir (vestiyerin saklama süresiyle aynı). */
  GERI_MS: 30 * 24 * 60 * 60 * 1000,
  /** Tanışmanın ömrü (QR `son` = oluşturma + bu). */
  TANISMA_MS: 10 * 60 * 1000,
  /**
   * `son`'dan sonraki pay. Katılan QR'ı `şimdi ≤ son + pay` iken kabul eder (saat farkı); tanıtan da bekleyen tanışmayı
   * kendi saatiyle `şimdi ≤ son + pay` iken canlı sayar (QR'ı son anda okuyan katılanın `tanisma`'sı düşmesin).
   */
  QR_PAYI_MS: 5 * 60 * 1000,
  /** QR `son`'u şimdi + bu'dan ilerideyse saatler uyuşmuyor. */
  QR_ILERI_MS: 15 * 60 * 1000,
} as const;

/** İmza açığı SPKI DER'inin sabit öneki (26 bayt): ecPublicKey + prime256v1, BIT STRING başlığı. Ardından 65 baytlık nokta. */
export const P256_SPKI_ONEKI_HEX = "3059301306072a8648ce3d020106082a8648ce3d030107034200";
export const P256_SPKI_BAYT = 91;

// ---------------------------------------------------------------------------------------------
// İkili kodlama (saf). Base64 standart alfabe, dolgulu ve kanonik: çözülüp yeniden kodlanınca aynı metin.
// ---------------------------------------------------------------------------------------------

const B64_ALFABE = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
const B64_DEGER = new Map<string, number>([...B64_ALFABE].map((c, i) => [c, i]));

export function base64Yaz(bayt: Uint8Array): string {
  let s = "";
  for (let i = 0; i < bayt.length; i += 3) {
    const a = bayt[i]!;
    const b = i + 1 < bayt.length ? bayt[i + 1]! : 0;
    const c = i + 2 < bayt.length ? bayt[i + 2]! : 0;
    const n = (a << 16) | (b << 8) | c;
    s += B64_ALFABE[(n >> 18) & 63]! + B64_ALFABE[(n >> 12) & 63]!;
    s += i + 1 < bayt.length ? B64_ALFABE[(n >> 6) & 63]! : "=";
    s += i + 2 < bayt.length ? B64_ALFABE[n & 63]! : "=";
  }
  return s;
}

/** Katı base64 çözücü: standart alfabe, dolgu zorunlu, boşluk yok, kanonik. Uymazsa `undefined`. */
export function base64Coz(metin: string): Uint8Array | undefined {
  if (metin.length % 4 !== 0 || !/^[A-Za-z0-9+/]*={0,2}$/.test(metin)) return undefined;
  const dolgu = metin.endsWith("==") ? 2 : metin.endsWith("=") ? 1 : 0;
  const bayt = new Uint8Array((metin.length / 4) * 3 - dolgu);
  let k = 0;
  for (let i = 0; i < metin.length; i += 4) {
    let n = 0;
    for (let j = 0; j < 4; j++) {
      const c = metin[i + j]!;
      n = (n << 6) | (c === "=" ? 0 : B64_DEGER.get(c)!);
    }
    for (const kay of [16, 8, 0]) if (k < bayt.length) bayt[k++] = (n >> kay) & 0xff;
  }
  return base64Yaz(bayt) === metin ? bayt : undefined;
}

export function hexYaz(bayt: Uint8Array): string {
  let s = "";
  for (const b of bayt) s += b.toString(16).padStart(2, "0");
  return s;
}

/** Küçük harfli, çift uzunluklu onaltılık. Uymazsa `undefined`. */
export function hexCoz(metin: string): Uint8Array | undefined {
  if (metin.length % 2 !== 0 || !/^[0-9a-f]*$/.test(metin)) return undefined;
  const bayt = new Uint8Array(metin.length / 2);
  for (let i = 0; i < bayt.length; i++) bayt[i] = Number.parseInt(metin.slice(2 * i, 2 * i + 2), 16);
  return bayt;
}

// ---------------------------------------------------------------------------------------------
// JSON metni (saf): RFC 8259 dilbilgisi + Turne kuralları (`docs/VESTIYER.md` §1). Ayrıştırıcıdan bağımsız, ham metin
// üstünde: platform ayrıştırıcıları `1.0`'ı, yinelenen anahtarı ve eşsiz vekili farklı ele alır.
// ---------------------------------------------------------------------------------------------

/** Metni geçersiz kılan ilk kural: dilbilgisi, sayı yazımı, eşsiz vekil, derinlik, yinelenen anahtar. */
export type TurneJsonHatasi = "json" | "sayi" | "vekil" | "derinlik" | "yinelenen_anahtar";

class JsonRet {
  readonly neden: TurneJsonHatasi;
  constructor(neden: TurneJsonHatasi) {
    this.neden = neden;
  }
}

/**
 * Ham JSON metnini Turne kurallarıyla denetler; geçerse `undefined`. Kurallar: tek değer, RFC 8259 dilbilgisi
 * (boşluk yalnız ` \t\n\r`); her sayı `-?(0|[1-9][0-9]*)` (kesir ve üs yok, `-0` yok) ve mutlak değeri ≤ 2^53−1;
 * çözülmüş her metin (anahtar dahil) iyi biçimli UTF-16 (eşsiz vekil yok, `\ud800` kaçışı dahil); en çok
 * `JSON_DERINLIK` iç içe kap; bir nesnede çözülmüş adı aynı iki üye yok. Bilinmeyen alanlar dahil her yere uygulanır.
 */
export function turneJsonDenetle(m: string): TurneJsonHatasi | undefined {
  let i = 0;
  const n = m.length;
  const ret = (neden: TurneJsonHatasi): never => {
    throw new JsonRet(neden);
  };
  const bosluk = (): void => {
    while (i < n) {
      const c = m.charCodeAt(i);
      if (c !== 0x20 && c !== 0x09 && c !== 0x0a && c !== 0x0d) return;
      i++;
    }
  };
  const KACIS: Record<string, string> = { '"': '"', "\\": "\\", "/": "/", b: "\b", f: "\f", n: "\n", r: "\r", t: "\t" };
  const metin = (): string => {
    i++; // açılış tırnağı
    let s = "";
    for (;;) {
      if (i >= n) ret("json");
      const c = m.charCodeAt(i);
      if (c === 0x22) {
        i++;
        break;
      }
      if (c < 0x20) ret("json");
      if (c !== 0x5c) {
        s += m[i];
        i++;
        continue;
      }
      const e = m[i + 1];
      if (e === "u") {
        const h = m.slice(i + 2, i + 6);
        if (!/^[0-9a-fA-F]{4}$/.test(h)) ret("json");
        s += String.fromCharCode(Number.parseInt(h, 16));
        i += 6;
      } else if (e !== undefined && KACIS[e] !== undefined) {
        s += KACIS[e];
        i += 2;
      } else {
        ret("json");
      }
    }
    if (!iyiBicimliMi(s)) ret("vekil");
    return s;
  };
  const rakamMi = (c: string | undefined): boolean => c !== undefined && c >= "0" && c <= "9";
  const sayi = (): void => {
    const bas = i;
    if (m[i] === "-") i++;
    if (m[i] === "0") i++;
    else if (rakamMi(m[i]) && m[i] !== "0") while (rakamMi(m[i])) i++;
    else ret("json");
    if (m[i] === "." || m[i] === "e" || m[i] === "E") ret("sayi");
    const t = m.slice(bas, i);
    const mutlak = t.startsWith("-") ? t.slice(1) : t;
    if (t === "-0" || mutlak.length > 16 || Number(mutlak) > Number.MAX_SAFE_INTEGER) ret("sayi");
  };
  const deger = (derinlik: number): void => {
    bosluk();
    const c = m[i];
    if (c === "{" || c === "[") {
      if (derinlik + 1 > TURNE_SINIRLARI.JSON_DERINLIK) ret("derinlik");
      const nesne = c === "{";
      const kapanis = nesne ? "}" : "]";
      const adlar = new Set<string>();
      i++;
      bosluk();
      if (m[i] === kapanis) {
        i++;
        return;
      }
      for (;;) {
        if (nesne) {
          bosluk();
          if (m[i] !== '"') ret("json");
          const ad = metin();
          if (adlar.has(ad)) ret("yinelenen_anahtar");
          adlar.add(ad);
          bosluk();
          if (m[i] !== ":") ret("json");
          i++;
        }
        deger(derinlik + 1);
        bosluk();
        if (m[i] === ",") {
          i++;
          continue;
        }
        if (m[i] === kapanis) {
          i++;
          return;
        }
        ret("json");
      }
    }
    if (c === '"') {
      metin();
      return;
    }
    if (c === "-" || rakamMi(c)) return sayi();
    for (const k of ["true", "false", "null"]) {
      if (m.startsWith(k, i)) {
        i += k.length;
        return;
      }
    }
    ret("json");
  };
  try {
    deger(0);
    bosluk();
    if (i !== n) ret("json");
    return undefined;
  } catch (e) {
    if (e instanceof JsonRet) return e.neden;
    throw e;
  }
}

/** `turneJsonDenetle`'den geçen metni çözer; geçmezse `undefined` (değer `null` olabilir: ayrı tutulur). */
export function turneJsonCoz(m: string): { ok: true; deger: unknown } | { ok: false; neden: TurneJsonHatasi } {
  const neden = turneJsonDenetle(m);
  return neden === undefined ? { ok: true, deger: JSON.parse(m) as unknown } : { ok: false, neden };
}

/** `bag_id` (ve PC parmak izi): `hex(SHA-256(SPKI DER))`'in ilk 32 karakteri. */
export function bagIdHesapla(spki: Uint8Array): string {
  return sha256Hex(spki).slice(0, 32);
}
/** PC parmak izi: PC'nin eşleşmedeki SPKI DER'inden, `bag_id` ile aynı kural. */
export const pcParmakIzi = bagIdHesapla;

/**
 * Güvenlik kodunun girdisi. `n` tanıtanın `tanisma_tamam`'da yolladığı, katılanın kartı belli olduktan SONRA ürettiği
 * 16 rastgele bayttır (base64): kod iki kimlikten önceden hesaplanamaz, katılanın kimliği seçilerek tutturulamaz.
 */
export type GuvenlikKoduGirdisi = { tanitan: string; katilan: string; tid: string; n: string };

/** Güvenlik kodu metni: roller sabit sırada (önce tanıtan), `n` zarftaki base64 metniyle. */
export function guvenlikKoduMetni(g: GuvenlikKoduGirdisi): string {
  return [TURNE_ONEKLERI.SAS, g.tanitan, g.katilan, g.tid, g.n].join("\n");
}

/** Güvenlik kodu: SHA-256'nın ilk 4 baytı büyük sonlu işaretsiz, mod 10^8, 8 hane; gösterim "1234 5678". */
export function guvenlikKodu(g: GuvenlikKoduGirdisi): { kod: string; gosterim: string } {
  const ozet = sha256Hex(utf8Bayt(guvenlikKoduMetni(g)));
  const kod = (Number.parseInt(ozet.slice(0, 8), 16) % 100_000_000).toString().padStart(8, "0");
  return { kod, gosterim: `${kod.slice(0, 4)} ${kod.slice(4)}` };
}

// ---------------------------------------------------------------------------------------------
// Ortak alanlar
// ---------------------------------------------------------------------------------------------

export const TurneMs = z.number().int().min(0).max(Number.MAX_SAFE_INTEGER);
/** Gönderen sayacı: 1'den başlar, her içerikte artar. */
export const TurneSira = z.number().int().min(1).max(Number.MAX_SAFE_INTEGER);
export const BAG_ID_DESENI = /^[0-9a-f]{32}$/;
export const BagId = z.string().regex(BAG_ID_DESENI);
export const Hex16 = z.string().regex(/^[0-9a-f]{16}$/);
export const TurneKod = z.string().regex(/^[a-z_]{1,32}$/);
export const YUVA_ADI_DESENI = /^[a-z0-9/_-]{1,64}$/;
export const YuvaAdi = z.string().regex(YUVA_ADI_DESENI);
export const SemaAdi = z.string().regex(/^[a-z0-9-]{1,32}$/);
export const SemaListesi = z.array(SemaAdi).max(TURNE_SINIRLARI.SEMA_ADET);

/** Metin: en çok `n` UTF-16 birimi; denetim karakteri (U+0000-U+001F, U+007F-U+009F) ve eşsiz vekil yok. */
export function turneMetni(en: number, boy: number) {
  // Boy `.length` ile (UTF-16 birimi) denetlenir: zod 4'ün `.min`/`.max`'ı kod noktası sayar (ölçüldü: 21 emoji
  // `max(40)`'tan geçiyordu), Swift `String.count` grafem sayar; sözleşmenin birimi UTF-16'dır.
  return z
    .string()
    .refine((s) => s.length >= en && s.length <= boy, { message: "boy (UTF-16 birimi) sınır dışında" })
    .refine((s) => iyiBicimliMi(s) && !/[\u0000-\u001f\u007f-\u009f]/.test(s), { message: "denetim karakteri ya da eşsiz vekil" });
}

/** `YYYY-MM-DD`, takvimde var olan gün. */
export function tarihGecerliMi(s: string): boolean {
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(s);
  if (!m) return false;
  const y = Number(m[1]);
  const ay = Number(m[2]);
  const gun = Number(m[3]);
  const subat = y % 4 === 0 && (y % 100 !== 0 || y % 400 === 0) ? 29 : 28;
  const gunler = [31, subat, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31];
  return ay >= 1 && ay <= 12 && gun >= 1 && gun <= gunler[ay - 1]!;
}
export const TurneTarih = z.string().refine(tarihGecerliMi, { message: "tarih değil" });
export const TurneSaat = z.string().regex(/^(?:[01]\d|2[0-3]):[0-5]\d$/);

/** Kanonik base64, çözülmüş boyu `[en, boy]`, isteğe bağlı ek bayt denetimiyle. */
function ikili(en: number, boy: number, denetim?: (b: Uint8Array) => boolean) {
  return z
    .string()
    .max(4 * Math.ceil(boy / 3))
    .refine(
      (s) => {
        const b = base64Coz(s);
        return b !== undefined && b.length >= en && b.length <= boy && (denetim?.(b) ?? true);
      },
      { message: "kanonik base64 değil ya da boyu tutmuyor" },
    );
}

const SPKI_ONEKI = hexCoz(P256_SPKI_ONEKI_HEX)!;
/** İmza açığı: tam 91 baytlık P-256 SPKI DER (sabit önek + `0x04` ile başlayan nokta). */
export const ImzaAcik = ikili(P256_SPKI_BAYT, P256_SPKI_BAYT, (b) => SPKI_ONEKI.every((x, i) => b[i] === x) && b[26] === 0x04);
/** Kutu açığı (ve `enc`): 65 bayt, `0x04` ile başlar. Eğri üstünde olması kripto denetimidir. */
export const P256Nokta = ikili(65, 65, (b) => b[0] === 0x04);
/** ECDSA P-256 + SHA-256 imzası, DER (`0x30` ile başlar), 8-72 bayt. */
export const TurneImza = ikili(TURNE_SINIRLARI.IMZA_DER_EN_AZ, TURNE_SINIRLARI.IMZA_DER_AZAMI, (b) => b[0] === 0x30);

// ---------------------------------------------------------------------------------------------
// Kart
// ---------------------------------------------------------------------------------------------

export const TURNE_PLATFORMLARI = ["android", "ios", "pc"] as const;

/**
 * Bağ kartı (katı). `bag_id` imza açığından türer (şema denetler). Anahtarların eğri üstünde olması ve imza
 * kripto denetimidir; herhangi biri tutmazsa kart geçersizdir (`kart_gecersiz`).
 */
export const TurneKart = z
  .strictObject({
    v: z.literal(TURNE_SURUMU),
    bag_id: BagId,
    platform: z.enum(TURNE_PLATFORMLARI),
    imza_acik: ImzaAcik,
    kutu_acik: P256Nokta,
    olusma_ms: TurneMs,
    etiket: turneMetni(1, TURNE_SINIRLARI.ETIKET).optional(),
    imza: TurneImza,
  })
  .refine((k) => bagIdHesapla(base64Coz(k.imza_acik)!) === k.bag_id, { message: "bag_id imza açığından türemiyor", path: ["bag_id"] });
export type TurneKart = z.infer<typeof TurneKart>;

/** Kartın imzalanan metni (UTF-8'i imzalanır). `etiket` yoksa son satır boştur. */
export function kartImzaMetni(k: Omit<TurneKart, "imza" | "v">): string {
  return [TURNE_ONEKLERI.KART, k.bag_id, k.platform, k.imza_acik, k.kutu_acik, String(k.olusma_ms), k.etiket ?? ""].join("\n");
}

// ---------------------------------------------------------------------------------------------
// Tanışma (QR) ve kanıt
// ---------------------------------------------------------------------------------------------

export const TURNE_QR_TURU = "eren-turne";

export const TurneQr = z.strictObject({
  t: z.literal(TURNE_QR_TURU),
  v: z.literal(TURNE_SURUMU),
  tid: Hex16,
  sir: ikili(16, 16),
  son: TurneMs,
  pc: BagId,
  kart: TurneKart,
});
export type TurneQr = z.infer<typeof TurneQr>;

/** Katılanın QR'ı okurken döndürebileceği hatalar, denetim sırasıyla. */
export const TURNE_QR_HATALARI = [
  "qr_tanimsiz",
  "qr_surum",
  "qr_suresi_doldu",
  "qr_saat_uyusmuyor",
  "qr_baska_pc",
  "kart_gecersiz",
  "kendi_karti",
] as const;
export type TurneQrHatasi = (typeof TURNE_QR_HATALARI)[number];

export type TurneQrKartsiz = Omit<TurneQr, "kart"> & { kart: unknown };

/**
 * QR'ın yapı denetimi (saf kısım, adım 1-2): boy, JSON, `t`, `v`, kart dışındaki alanların katı şeması. Kart burada
 * denetlenmez: sıra saat → PC → kart → kendi kartıdır (`docs/VESTIYER.md` "Tanışma"); kartın şeması `TurneKart`.
 */
export function turneQrYapisiCoz(ham: string): { ok: true; qr: TurneQrKartsiz } | { ok: false; kod: "qr_tanimsiz" | "qr_surum" } {
  if (ham.length > TURNE_SINIRLARI.QR_BAYT || !iyiBicimliMi(ham) || utf8Bayt(ham).length > TURNE_SINIRLARI.QR_BAYT) {
    return { ok: false, kod: "qr_tanimsiz" };
  }
  const j = turneJsonCoz(ham);
  if (!j.ok) return { ok: false, kod: "qr_tanimsiz" };
  const deger = j.deger;
  if (typeof deger !== "object" || deger === null || Array.isArray(deger)) return { ok: false, kod: "qr_tanimsiz" };
  const d = deger as Record<string, unknown>;
  if (d.t !== TURNE_QR_TURU) return { ok: false, kod: "qr_tanimsiz" };
  if (typeof d.v === "number" && d.v !== TURNE_SURUMU) return { ok: false, kod: "qr_surum" };
  const { kart, ...kartsiz } = d;
  if (!("kart" in d)) return { ok: false, kod: "qr_tanimsiz" };
  const s = TurneQr.omit({ kart: true }).safeParse(kartsiz);
  return s.success ? { ok: true, qr: { ...s.data, kart } } : { ok: false, kod: "qr_tanimsiz" };
}

/** Tanışma kanıtının HMAC iletisi (anahtar: QR'daki `sir`'ın 16 baytı). */
export function kanitMetni(tid: string, tanitanBagId: string, katilanBagId: string): string {
  return [TURNE_ONEKLERI.TANISMA, tid, tanitanBagId, katilanBagId].join("\n");
}

/** Yuva kimliğinin HMAC iletisi (anahtar: gönderenin 32 baytlık gizli yuva tuzu). */
export function yuvaMetni(alici: string, yuvaAdi: string): string {
  return [TURNE_ONEKLERI.YUVA, alici, yuvaAdi].join("\n");
}

// ---------------------------------------------------------------------------------------------
// Zarf
// ---------------------------------------------------------------------------------------------

const sifreliBoyuDogru = (b: Uint8Array): boolean =>
  b.length >= TURNE_SINIRLARI.SIFRELI_EN_AZ &&
  b.length <= TURNE_SINIRLARI.SIFRELI_AZAMI &&
  (b.length - TURNE_HPKE.ETIKET_BAYT) % TURNE_SINIRLARI.BLOK === 0;

/** Zarf (katı). `gonderen` ≠ `alici`. */
export const TurneZarf = z
  .strictObject({
    v: z.literal(TURNE_SURUMU),
    gonderen: BagId,
    alici: BagId,
    zarf_id: BagId,
    olusma_ms: TurneMs,
    enc: P256Nokta,
    sifreli: ikili(TURNE_SINIRLARI.SIFRELI_EN_AZ, TURNE_SINIRLARI.SIFRELI_AZAMI, sifreliBoyuDogru),
    imza: TurneImza,
  })
  .refine((z0) => z0.gonderen !== z0.alici, { message: "gonderen alici olamaz", path: ["alici"] });
export type TurneZarf = z.infer<typeof TurneZarf>;

type ZarfBasligi = Pick<TurneZarf, "gonderen" | "alici" | "zarf_id" | "olusma_ms">;

/** HPKE `info` metni (UTF-8'i kullanılır). `aad` her zaman boş bayt dizisidir. */
export function zarfInfo(z0: ZarfBasligi): string {
  return [TURNE_ONEKLERI.ZARF_INFO, z0.gonderen, z0.alici, z0.zarf_id, String(z0.olusma_ms)].join("\n");
}

/** Zarf imzasının metni. `sifreliOzetHex` = `hex(SHA-256(sifreli'nin çözülmüş baytları))`. */
export function zarfImzaMetni(z0: ZarfBasligi & { enc: string }, sifreliOzetHex: string): string {
  return [TURNE_ONEKLERI.ZARF_IMZA, z0.gonderen, z0.alici, z0.zarf_id, String(z0.olusma_ms), z0.enc, sifreliOzetHex].join("\n");
}

/** Alıcının zarf açarken döndürebileceği hatalar (denetim sırası `docs/VESTIYER.md` "Zarfı açma"). */
export const TURNE_ACMA_HATALARI = [
  "surum_desteklenmiyor",
  "yapi_bozuk",
  "alici_degil",
  "zaman_disi",
  "imza_gecersiz",
  "yinelenen",
  "cozulemedi",
  "cerceve_bozuk",
  "icerik_gecersiz",
  "gonderen_tanimsiz",
  "kart_gecersiz",
  "tanisma_gecersiz",
] as const;
export type TurneAcmaHatasi = (typeof TURNE_ACMA_HATALARI)[number];

/** Zarfın yapı denetimi (adım 1-3): boy, JSON metni (`turneJsonDenetle`), sürüm, katı şema. */
export function turneZarfYapisiCoz(ham: string): { ok: true; zarf: TurneZarf } | { ok: false; kod: "surum_desteklenmiyor" | "yapi_bozuk" } {
  if (ham.length > TURNE_SINIRLARI.ZARF_METIN_AZAMI) return { ok: false, kod: "yapi_bozuk" };
  const j = turneJsonCoz(ham);
  if (!j.ok) return { ok: false, kod: "yapi_bozuk" };
  const deger = j.deger;
  if (typeof deger !== "object" || deger === null || Array.isArray(deger)) return { ok: false, kod: "yapi_bozuk" };
  const v = (deger as { v?: unknown }).v;
  if (typeof v === "number" && v !== TURNE_SURUMU) return { ok: false, kod: "surum_desteklenmiyor" };
  const s = TurneZarf.safeParse(deger);
  return s.success ? { ok: true, zarf: s.data } : { ok: false, kod: "yapi_bozuk" };
}

// ---------------------------------------------------------------------------------------------
// Açık metin çerçevesi: uint32_be(len(J)) ‖ J ‖ 0x00 × k, toplam en küçük 1 024 katı, en çok 256 KiB.
// ---------------------------------------------------------------------------------------------

export function cerceveBoyu(jBoyu: number): number {
  return Math.ceil((4 + jBoyu) / TURNE_SINIRLARI.BLOK) * TURNE_SINIRLARI.BLOK;
}

/** `J`'yi çerçeveler; sığmazsa `undefined` (gönderen içeriği küçültmelidir). */
export function cerceveKur(j: Uint8Array): Uint8Array | undefined {
  const boy = cerceveBoyu(j.length);
  if (boy > TURNE_SINIRLARI.ACIK_METIN_AZAMI) return undefined;
  const p = new Uint8Array(boy);
  p[0] = (j.length >>> 24) & 0xff;
  p[1] = (j.length >>> 16) & 0xff;
  p[2] = (j.length >>> 8) & 0xff;
  p[3] = j.length & 0xff;
  p.set(j, 4);
  return p;
}

/** Çerçeveyi çözer: boy bir blok katı ve sınırda, `4 + len` sığıyor, dolgu en küçük ve hepsi sıfır. */
export function cerceveCoz(p: Uint8Array): Uint8Array | undefined {
  if (p.length < TURNE_SINIRLARI.BLOK || p.length > TURNE_SINIRLARI.ACIK_METIN_AZAMI || p.length % TURNE_SINIRLARI.BLOK !== 0) {
    return undefined;
  }
  const len = ((p[0]! << 24) >>> 0) + (p[1]! << 16) + (p[2]! << 8) + p[3]!;
  if (4 + len > p.length || cerceveBoyu(len) !== p.length) return undefined;
  for (let i = 4 + len; i < p.length; i++) if (p[i] !== 0) return undefined;
  return p.slice(4, 4 + len);
}

// ---------------------------------------------------------------------------------------------
// İçerikler (hoşgörülü: bilinen alanlar türüne ve sınırına uyar, bilinmeyen alan yok sayılır)
// ---------------------------------------------------------------------------------------------

const taban = { v: z.literal(TURNE_SURUMU), tur: TurneKod, sira: TurneSira };

export const TanismaIcerigi = z.object({
  ...taban,
  tur: z.literal("tanisma"),
  tid: Hex16,
  kart: TurneKart,
  kanit: ikili(32, 32),
  semalar: SemaListesi,
});
/** `n`: güvenlik kodunun tanıtan payı (16 rastgele bayt, her tanışmada yeni). */
export const TanismaTamamIcerigi = z.object({ ...taban, tur: z.literal("tanisma_tamam"), tid: Hex16, n: ikili(16, 16) });
export const YetenekIcerigi = z.object({ ...taban, tur: z.literal("yetenek"), semalar: SemaListesi });
export const GorunumIcerigi = z.object({
  ...taban,
  tur: z.literal("gorunum"),
  yuva_adi: YuvaAdi,
  sema: SemaAdi,
  uretim_ms: TurneMs,
  veri_son_ms: TurneMs.nullable(),
  govde: z.record(z.string(), z.unknown()),
});
export const GorunumSilIcerigi = z
  .object({
    ...taban,
    tur: z.literal("gorunum_sil"),
    yuvalar: z.array(YuvaAdi).min(1).max(TURNE_SINIRLARI.SIL_YUVA_ADET).optional(),
    hepsi: z.literal(true).optional(),
  })
  .refine((i) => (i.yuvalar === undefined) !== (i.hepsi === undefined), { message: "yuvalar ya da hepsi, yalnız biri" });
/**
 * Gönderenin bu alıcı için şu an geçerli bütün yuvaları ve her birinin güncel sürümü (o yuvaya yollanan son
 * `gorunum`'un `sira`'sı, dizinin kendi sırasından küçük). Listede olmayan, bundan eski görünümler silinir; listede
 * olup elde tutulan sürümü eski olan görünüm gösterilmez (seçici düşürülen silmeye ve güncellemeye karşı).
 */
export const DizinOgesi = z.object({ yuva_adi: YuvaAdi, sira: TurneSira });
export const DizinIcerigi = z
  .object({ ...taban, tur: z.literal("dizin"), yuvalar: z.array(DizinOgesi).max(TURNE_SINIRLARI.DIZIN_ADET) })
  .refine((i) => new Set(i.yuvalar.map((y) => y.yuva_adi)).size === i.yuvalar.length, { message: "yuvalar tekil olmalı" })
  .refine((i) => i.yuvalar.every((y) => y.sira < i.sira), { message: "yuva sürümü dizinin sırasından küçük olmalı" });
export const TazeleIsteIcerigi = z.object({ ...taban, tur: z.literal("tazele_iste") });
export const AyrilmaIcerigi = z.object({ ...taban, tur: z.literal("ayrilma") });

/** Bilinen içerik türleri. Başka `tur` geçerlidir ama yok sayılır (aşama 2 türleri dahil). */
export const TURNE_ICERIK_SEMALARI = {
  tanisma: TanismaIcerigi,
  tanisma_tamam: TanismaTamamIcerigi,
  yetenek: YetenekIcerigi,
  gorunum: GorunumIcerigi,
  gorunum_sil: GorunumSilIcerigi,
  dizin: DizinIcerigi,
  tazele_iste: TazeleIsteIcerigi,
  ayrilma: AyrilmaIcerigi,
} as const;
export type TurneIcerikTuru = keyof typeof TURNE_ICERIK_SEMALARI;
export const IcerikTabani = z.object(taban);

/** Yuva adı kuralı (`yuva` kimliğinin girdisi): görünümde kendi alanı, tekil türlerde `tek/<zarf_id>`, ötekilerde `tur`. */
export function icerikYuvaAdi(icerik: { tur: string; yuva_adi?: string }, zarfId: string): string {
  if (icerik.tur === "gorunum" && icerik.yuva_adi !== undefined) return icerik.yuva_adi;
  if (icerik.tur === "tanisma" || icerik.tur === "gorunum_sil") return `tek/${zarfId}`;
  return icerik.tur;
}

/**
 * İçerik JSON'unun denetimi (açma adımı "icerik_gecersiz"): UTF-8, BOM yok, JSON metni (`turneJsonDenetle`), JSON nesnesi, `v`, `tur`, `sira`; bilinen
 * türse o türün alanları. Dönen `icerik` gelen nesnenin kendisidir (bilinmeyen alanlarla).
 */
export function turneIcerikCoz(j: Uint8Array): { ok: true; icerik: Record<string, unknown>; bilinen: boolean } | { ok: false } {
  let metin: string;
  try {
    metin = new TextDecoderSaf().coz(j);
  } catch {
    return { ok: false };
  }
  if (metin.startsWith("﻿")) return { ok: false };
  const jc = turneJsonCoz(metin);
  if (!jc.ok) return { ok: false };
  const deger = jc.deger;
  if (typeof deger !== "object" || deger === null || Array.isArray(deger)) return { ok: false };
  if (!IcerikTabani.safeParse(deger).success) return { ok: false };
  const tur = (deger as { tur: string }).tur;
  const sema = (TURNE_ICERIK_SEMALARI as Record<string, z.ZodType>)[tur];
  if (sema === undefined) return { ok: true, icerik: deger as Record<string, unknown>, bilinen: false };
  return sema.safeParse(deger).success ? { ok: true, icerik: deger as Record<string, unknown>, bilinen: true } : { ok: false };
}

/** Katı UTF-8 çözücü (ortam API'si kullanılmaz): fazla uzun kodlama, vekil ve 0x10FFFF üstü reddedilir. */
class TextDecoderSaf {
  coz(b: Uint8Array): string {
    let s = "";
    for (let i = 0; i < b.length; ) {
      const x = b[i]!;
      let kod: number;
      let n: number;
      if (x < 0x80) [kod, n] = [x, 0];
      else if (x >= 0xc2 && x <= 0xdf) [kod, n] = [x & 0x1f, 1];
      else if (x >= 0xe0 && x <= 0xef) [kod, n] = [x & 0x0f, 2];
      else if (x >= 0xf0 && x <= 0xf4) [kod, n] = [x & 0x07, 3];
      else throw new Error("utf8");
      for (let j = 1; j <= n; j++) {
        const y = b[i + j];
        if (y === undefined || (y & 0xc0) !== 0x80) throw new Error("utf8");
        kod = (kod << 6) | (y & 0x3f);
      }
      if ((n === 2 && kod < 0x800) || (n === 3 && (kod < 0x10000 || kod > 0x10ffff)) || (kod >= 0xd800 && kod <= 0xdfff)) {
        throw new Error("utf8");
      }
      s += String.fromCodePoint(kod);
      i += n + 1;
    }
    return s;
  }
}
