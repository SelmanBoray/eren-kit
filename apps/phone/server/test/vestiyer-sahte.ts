/**
 * Vestiyer sınamalarının ortak yardımcıları (Turne T2): bağ kimliği ve kart, imzalı zarf (gerçek HPKE ya da rastgele
 * şifreli metin), zarf açma (yalnız sahte alıcı istemci içindir; servis kodu bunu hiç görmez), bellekte disk ve
 * gerçek P-256 anahtar portu. HPKE başvuru kriptosundan (`protocol/test/turne/referans.ts`) gelir.
 */
import { createPublicKey, generateKeyPairSync, randomBytes, sign as imzaAt, timingSafeEqual, verify as imzaDogrula } from "node:crypto";
import type { KeyObject } from "node:crypto";
import { bagIdHesapla, cerceveCoz, cerceveKur, kartImzaMetni, sha256Hex, utf8Bayt, zarfImzaMetni, zarfInfo } from "@eren/protocol";
import type { TurneKart, TurneZarf } from "@eren/protocol";
import { hpkeAc, hpkeKapat } from "../../protocol/test/turne/referans.ts";
import type { AnahtarPortu, VestiyerDiski } from "../src/sozlesme.ts";

const b64 = (b: Uint8Array): string => Buffer.from(b).toString("base64");

export const imzala = (k: KeyObject, metin: string): string => imzaAt("sha256", Buffer.from(metin, "utf8"), k).toString("base64");

export const anahtarUret = () => {
  const { privateKey, publicKey } = generateKeyPairSync("ec", { namedCurve: "P-256" });
  return { private: privateKey, acik: publicKey.export({ type: "spki", format: "der" }).toString("base64") };
};
export type Anahtar = ReturnType<typeof anahtarUret>;

/** Ham 32 baytlık skaler ve 65 baytlık nokta (`0x04` ‖ X ‖ Y). */
const noktaCifti = (): { sk: Uint8Array; nokta: Uint8Array } => {
  const { privateKey } = generateKeyPairSync("ec", { namedCurve: "P-256" });
  const j = privateKey.export({ format: "jwk" });
  const x = Buffer.from(j.x as string, "base64url");
  const y = Buffer.from(j.y as string, "base64url");
  return { sk: new Uint8Array(Buffer.from(j.d as string, "base64url")), nokta: new Uint8Array(Buffer.concat([Buffer.from([4]), x, y])) };
};

/** Gerçek PC anahtar portu (`dis-dunya.ts`'in `dogrula`'sıyla aynı: OpenSSL, DER). */
export function gercekAnahtar(): AnahtarPortu {
  const k = anahtarUret();
  return {
    acikAnahtar: () => k.acik,
    imzala: (metin) => imzala(k.private, metin),
    dogrula: gercekDogrula,
    sabitZamanEsit: (a, b) => {
      const x = Buffer.from(a, "utf8");
      const y = Buffer.from(b, "utf8");
      return x.length === y.length && timingSafeEqual(x, y);
    },
  };
}

export const gercekDogrula = (a: string, metin: string, imza: string): boolean => {
  try {
    const anahtar = createPublicKey({ key: Buffer.from(a, "base64"), format: "der", type: "spki" });
    return imzaDogrula("sha256", Buffer.from(metin, "utf8"), { key: anahtar, dsaEncoding: "der" }, Buffer.from(imza, "base64"));
  } catch {
    return false;
  }
};

export interface Bag {
  readonly bag_id: string;
  readonly imza: KeyObject;
  readonly imza_acik: string;
  /** Kutu (HPKE alıcı) özel skaleri: yalnız sahte alıcı istemcide. */
  readonly kutuSk: Uint8Array;
  readonly kart: TurneKart;
}

export function bagUret(platform: "android" | "ios" = "ios", etiket?: string): Bag {
  const i = anahtarUret();
  const spki = Buffer.from(i.acik, "base64");
  const bag_id = bagIdHesapla(new Uint8Array(spki));
  const kutu = noktaCifti();
  const alan = { bag_id, platform, imza_acik: i.acik, kutu_acik: b64(kutu.nokta), olusma_ms: 1_795_000_000_000, ...(etiket !== undefined && { etiket }) };
  return { bag_id, imza: i.private, imza_acik: i.acik, kutuSk: kutu.sk, kart: { v: 1, ...alan, imza: imzala(i.private, kartImzaMetni(alan)) } };
}

export interface ZarfSecenek {
  /** Verilirse gerçek HPKE ile alıcının kutu açığına şifrelenir. */
  icerik?: Record<string, unknown>;
  /** Rastgele şifreli metin: blok sayısı (1-256, her biri 1 KiB). */
  blok?: number;
  zarf_id?: string;
  olusma_ms?: number;
  /** İmzalamadan önce şifreli metne dokun (kurcalanmış zarf). */
  imzasiz?: boolean;
}

export function zarfKur(g: Bag, a: Bag, o: ZarfSecenek = {}): TurneZarf {
  const bas = { gonderen: g.bag_id, alici: a.bag_id, zarf_id: o.zarf_id ?? randomBytes(16).toString("hex"), olusma_ms: o.olusma_ms ?? Date.now() };
  let enc: Uint8Array;
  let sifreli: Uint8Array;
  if (o.icerik !== undefined) {
    const p = cerceveKur(utf8Bayt(JSON.stringify(o.icerik)));
    if (p === undefined) throw new Error("içerik sığmıyor");
    const r = hpkeKapat({ pkR: new Uint8Array(Buffer.from(a.kart.kutu_acik, "base64")), skE: noktaCifti().sk, info: utf8Bayt(zarfInfo(bas)), aad: new Uint8Array(0), pt: p });
    enc = r.enc;
    sifreli = r.ct;
  } else {
    enc = noktaCifti().nokta;
    sifreli = new Uint8Array(randomBytes((o.blok ?? 1) * 1024 + 16));
  }
  const encB64 = b64(enc);
  return { v: 1, ...bas, enc: encB64, sifreli: b64(sifreli), imza: imzala(g.imza, zarfImzaMetni({ ...bas, enc: encB64 }, sha256Hex(sifreli))) };
}

/** Sahte alıcı istemcinin açması (servis bunu yapamaz): HPKE + çerçeve + JSON. */
export function zarfAc(a: Bag, z: TurneZarf): unknown {
  const pt = hpkeAc({
    skR: a.kutuSk,
    enc: new Uint8Array(Buffer.from(z.enc, "base64")),
    info: utf8Bayt(zarfInfo(z)),
    aad: new Uint8Array(0),
    ct: new Uint8Array(Buffer.from(z.sifreli, "base64")),
  });
  if (pt === undefined) return undefined;
  const j = cerceveCoz(pt.pt);
  return j === undefined ? undefined : JSON.parse(Buffer.from(j).toString("utf8"));
}

/** Bellekte vestiyer diski; `okuHatasi`'ndaki yollar okunurken atar (dosya kilidi benzetimi). */
export function bellekDiski() {
  const dosyalar = new Map<string, string>();
  const okuHatasi = new Set<string>();
  const anahtar = (yol: readonly string[]): string => yol.join("/");
  const altMi = (k: string, on: string): boolean => on === "" || k.startsWith(`${on}/`);
  const disk: VestiyerDiski = {
    oku: async (yol) => {
      const k = anahtar(yol);
      if (okuHatasi.has(k)) throw Object.assign(new Error("EBUSY"), { name: "KilitHatasi" });
      return dosyalar.get(k) ?? null;
    },
    atomikYaz: async (yol, icerik) => void dosyalar.set(anahtar(yol), icerik),
    dosyaSil: async (yol) => void dosyalar.delete(anahtar(yol)),
    listele: async (yol) => {
      const on = anahtar(yol);
      const adlar = new Set<string>();
      for (const k of dosyalar.keys()) if (altMi(k, on)) adlar.add(k.slice(on === "" ? 0 : on.length + 1).split("/")[0] as string);
      return [...adlar].sort();
    },
    dizinSil: async (yol) => {
      const on = anahtar(yol);
      for (const k of [...dosyalar.keys()]) if (altMi(k, on)) dosyalar.delete(k);
    },
    tasi: async (eski, yeni) => {
      const on = anahtar(eski);
      for (const [k, v] of [...dosyalar]) {
        if (k !== on && !altMi(k, on)) continue;
        dosyalar.delete(k);
        dosyalar.set(anahtar(yeni) + k.slice(on.length), v);
      }
    },
  };
  return { disk, dosyalar, okuHatasi };
}

/** Depo sınamaları için imzasız ama şemaya uyan zarf (depo imzayı denetlemez; kanal denetler). */
export function hamZarf(gonderen: string, alici: string, o: { blok?: number; zarf_id?: string } = {}): TurneZarf {
  const der = Buffer.concat([Buffer.from([0x30, 0x44]), randomBytes(68)]);
  return {
    v: 1,
    gonderen,
    alici,
    zarf_id: o.zarf_id ?? randomBytes(16).toString("hex"),
    olusma_ms: 1_795_000_000_000,
    enc: b64(noktaCifti().nokta),
    sifreli: b64(new Uint8Array(randomBytes((o.blok ?? 1) * 1024 + 16))),
    imza: der.toString("base64"),
  };
}
