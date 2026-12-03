/**
 * Turne başvuru kriptosu: YALNIZ vektör üretmek ve sınamak için. Üretim kodu değildir, uygulamalara girmez;
 * sözleşme (`docs/VESTIYER.md`) buna dayanmaz. RFC 9180 (HPKE, temel kip, DHKEM(P-256, HKDF-SHA256), HKDF-SHA256,
 * AES-256-GCM) ve RFC 6979 (belirlenimci ECDSA) adım adım, ara değerleriyle. Node'un `crypto`'su yalnız ilkel
 * işlemler için kullanılır: ECDH (P-256), HMAC-SHA256, SHA-256, AES-256-GCM ve ECDSA doğrulama.
 * Doğruluğu cfrg HPKE vektörleri ve RFC 6979 A.2.5 ile sabitlenir (`test/turne-hpke.test.ts`).
 */
import { createCipheriv, createDecipheriv, createECDH, createHash, createHmac, createPublicKey, verify } from "node:crypto";
import { P256_SPKI_ONEKI_HEX } from "../../src/index.ts";

export const bayt = (s: string): Uint8Array => new Uint8Array(Buffer.from(s, "utf8"));
export const hex = (b: Uint8Array): string => Buffer.from(b).toString("hex");
export const hexten = (s: string): Uint8Array => new Uint8Array(Buffer.from(s, "hex"));
export const b64 = (b: Uint8Array): string => Buffer.from(b).toString("base64");
export const b64ten = (s: string): Uint8Array => new Uint8Array(Buffer.from(s, "base64"));
export const birlestir = (...p: Uint8Array[]): Uint8Array => new Uint8Array(Buffer.concat(p));
export const sha256 = (b: Uint8Array): Uint8Array => new Uint8Array(createHash("sha256").update(b).digest());
export const hmac = (anahtar: Uint8Array, ileti: Uint8Array): Uint8Array =>
  new Uint8Array(createHmac("sha256", anahtar).update(ileti).digest());

function i2osp(n: number, boy: number): Uint8Array {
  const b = new Uint8Array(boy);
  for (let i = boy - 1; i >= 0; i--) {
    b[i] = n & 0xff;
    n = Math.floor(n / 256);
  }
  return b;
}
const bigint = (b: Uint8Array): bigint => (b.length === 0 ? 0n : BigInt(`0x${hex(b)}`));
const bigBayt = (n: bigint, boy = 32): Uint8Array => hexten(n.toString(16).padStart(boy * 2, "0"));

// ---------------------------------------------------------------------------------------------
// P-256
// ---------------------------------------------------------------------------------------------

export const P = 0xffffffff00000001000000000000000000000000ffffffffffffffffffffffffn;
export const N = 0xffffffff00000000ffffffffffffffffbce6faada7179e84f3b9cac2fc632551n;
const B = 0x5ac635d8aa3a93e7b3ebbd55769886bc651d06b0cc53b0f63bce3c3e27d2604bn;
const mod = (a: bigint, m: bigint): bigint => ((a % m) + m) % m;
function usAl(t: bigint, u: bigint, m: bigint): bigint {
  let s = 1n;
  t = mod(t, m);
  while (u > 0n) {
    if (u & 1n) s = (s * t) % m;
    t = (t * t) % m;
    u >>= 1n;
  }
  return s;
}

/** 65 baytlık sıkıştırılmamış nokta eğri üstünde mi (sonsuz nokta bu biçimde yazılamaz). */
export function noktaGecerliMi(n: Uint8Array): boolean {
  if (n.length !== 65 || n[0] !== 0x04) return false;
  const x = bigint(n.slice(1, 33));
  const y = bigint(n.slice(33));
  if (x >= P || y >= P) return false;
  return mod(y * y - (x * x * x - 3n * x + B), P) === 0n;
}

/** Özel skalerden (32 bayt) açık nokta (65 bayt). */
export function acikNokta(ozel: Uint8Array): Uint8Array {
  const e = createECDH("prime256v1");
  e.setPrivateKey(ozel);
  return new Uint8Array(e.getPublicKey());
}

/** ECDH: x koordinatı, 32 bayt. Nokta geçersizse atar. */
export function dh(ozel: Uint8Array, acik: Uint8Array): Uint8Array {
  if (!noktaGecerliMi(acik)) throw new Error("geçersiz nokta");
  const e = createECDH("prime256v1");
  e.setPrivateKey(ozel);
  return new Uint8Array(e.computeSecret(acik));
}

export const spki = (nokta: Uint8Array): Uint8Array => birlestir(hexten(P256_SPKI_ONEKI_HEX), nokta);

// ---------------------------------------------------------------------------------------------
// ECDSA P-256 + SHA-256: RFC 6979 belirlenimci imza (vektörler tekrar üretilebilsin), Node ile doğrulama
// ---------------------------------------------------------------------------------------------

function derTamsayi(n: bigint): Uint8Array {
  let b: Uint8Array = hexten(n.toString(16).padStart(n.toString(16).length + (n.toString(16).length % 2), "0"));
  while (b.length > 1 && b[0] === 0 && (b[1]! & 0x80) === 0) b = b.slice(1);
  if (b[0]! & 0x80) b = birlestir(new Uint8Array([0]), b);
  return birlestir(new Uint8Array([0x02, b.length]), b);
}
export function derImza(r: bigint, s: bigint): Uint8Array {
  const g = birlestir(derTamsayi(r), derTamsayi(s));
  return birlestir(new Uint8Array([0x30, g.length]), g);
}
export function derAc(imza: Uint8Array): { r: bigint; s: bigint } {
  const rBoy = imza[3]!;
  const r = bigint(imza.slice(4, 4 + rBoy));
  const s = bigint(imza.slice(6 + rBoy, 6 + rBoy + imza[5 + rBoy]!));
  return { r, s };
}

/** RFC 6979 §3.2 (q = N, HMAC-SHA256); `k` de döner (A.2.5 sınaması için). */
export function imzala(ozel: Uint8Array, ileti: Uint8Array): { imza: Uint8Array; r: bigint; s: bigint; k: bigint } {
  const d = bigint(ozel);
  const h1 = sha256(ileti);
  const z = bigint(h1);
  const h1o = bigBayt(mod(z, N));
  const x = bigBayt(d);
  let V: Uint8Array = new Uint8Array(32).fill(1);
  let K: Uint8Array = new Uint8Array(32).fill(0);
  K = hmac(K, birlestir(V, new Uint8Array([0]), x, h1o));
  V = hmac(K, V);
  K = hmac(K, birlestir(V, new Uint8Array([1]), x, h1o));
  V = hmac(K, V);
  for (;;) {
    V = hmac(K, V);
    const k = bigint(V);
    if (k >= 1n && k < N) {
      const r = mod(bigint(acikNokta(bigBayt(k)).slice(1, 33)), N);
      const s = mod(usAl(k, N - 2n, N) * (z + r * d), N);
      if (r !== 0n && s !== 0n) return { imza: derImza(r, s), r, s, k };
    }
    K = hmac(K, birlestir(V, new Uint8Array([0])));
    V = hmac(K, V);
  }
}

/** Aynı imzanın öbür S'li hâli (s ↔ N − s); ikisi de geçerlidir. */
export const imzaYansit = (imza: Uint8Array): Uint8Array => {
  const { r, s } = derAc(imza);
  return derImza(r, N - s);
};
export const yuksekS = (imza: Uint8Array): boolean => derAc(imza).s > N / 2n;

/** Bağımsız doğrulama: Node (OpenSSL). Anahtar SPKI DER, imza DER. */
export function dogrula(spkiDer: Uint8Array, ileti: Uint8Array, imza: Uint8Array): boolean {
  try {
    const anahtar = createPublicKey({ key: Buffer.from(spkiDer), format: "der", type: "spki" });
    return verify("sha256", ileti, { key: anahtar, dsaEncoding: "der" }, imza);
  } catch {
    return false;
  }
}

// ---------------------------------------------------------------------------------------------
// HKDF ve RFC 9180 etiketli işlevler
// ---------------------------------------------------------------------------------------------

export const hkdfCikar = (tuz: Uint8Array, ikm: Uint8Array): Uint8Array => hmac(tuz, ikm);
export function hkdfGenislet(prk: Uint8Array, bilgi: Uint8Array, boy: number): Uint8Array {
  const parcalar: Uint8Array[] = [];
  let t: Uint8Array = new Uint8Array(0);
  for (let i = 1; parcalar.reduce((a, p) => a + p.length, 0) < boy; i++) {
    t = hmac(prk, birlestir(t, bilgi, new Uint8Array([i])));
    parcalar.push(t);
  }
  return birlestir(...parcalar).slice(0, boy);
}

export const KEM_SUITE_ID = birlestir(bayt("KEM"), i2osp(0x0010, 2));
export const HPKE_SUITE_ID = birlestir(bayt("HPKE"), i2osp(0x0010, 2), i2osp(0x0001, 2), i2osp(0x0002, 2));
const HPKE_V1 = bayt("HPKE-v1");
const bos = new Uint8Array(0);

export const etiketliCikar = (suite: Uint8Array, tuz: Uint8Array, etiket: string, ikm: Uint8Array): Uint8Array =>
  hkdfCikar(tuz, birlestir(HPKE_V1, suite, bayt(etiket), ikm));
export const etiketliGenislet = (suite: Uint8Array, prk: Uint8Array, etiket: string, bilgi: Uint8Array, boy: number): Uint8Array =>
  hkdfGenislet(prk, birlestir(i2osp(boy, 2), HPKE_V1, suite, bayt(etiket), bilgi), boy);

/** RFC 9180 §7.1.3 DeriveKeyPair (P-256, bitmask 0xff). */
export function anahtarTuret(ikm: Uint8Array): { ozel: Uint8Array; acik: Uint8Array } {
  const dkpPrk = etiketliCikar(KEM_SUITE_ID, bos, "dkp_prk", ikm);
  for (let sayac = 0; sayac < 256; sayac++) {
    const aday = etiketliGenislet(KEM_SUITE_ID, dkpPrk, "candidate", new Uint8Array([sayac]), 32);
    aday[0] = aday[0]! & 0xff;
    const sk = bigint(aday);
    if (sk !== 0n && sk < N) return { ozel: aday, acik: acikNokta(aday) };
  }
  throw new Error("DeriveKeyPairError");
}

/** Vektörlerdeki bütün anahtarlar buradan türer: gerçek değildir, yalnız sınama içindir. */
export const testAnahtari = (etiket: string) => anahtarTuret(bayt(`eren-turne-test-anahtari-v1/${etiket}`));

export type HpkeAra = {
  dh: string;
  kem_context: string;
  eae_prk: string;
  shared_secret: string;
  psk_id_hash: string;
  info_hash: string;
  key_schedule_context: string;
  secret: string;
  key: string;
  base_nonce: string;
  exporter_secret: string;
};

function kemSirri(dhDegeri: Uint8Array, enc: Uint8Array, pkR: Uint8Array) {
  const kemContext = birlestir(enc, pkR);
  const eaePrk = etiketliCikar(KEM_SUITE_ID, bos, "eae_prk", dhDegeri);
  const sharedSecret = etiketliGenislet(KEM_SUITE_ID, eaePrk, "shared_secret", kemContext, 32);
  return { kemContext, eaePrk, sharedSecret };
}

/** RFC 9180 §5.1 KeySchedule, mode_base (psk ve psk_id boş). */
export function anahtarTakvimi(sharedSecret: Uint8Array, info: Uint8Array) {
  const pskIdHash = etiketliCikar(HPKE_SUITE_ID, bos, "psk_id_hash", bos);
  const infoHash = etiketliCikar(HPKE_SUITE_ID, bos, "info_hash", info);
  const ksc = birlestir(new Uint8Array([0x00]), pskIdHash, infoHash);
  const secret = etiketliCikar(HPKE_SUITE_ID, sharedSecret, "secret", bos);
  return {
    pskIdHash,
    infoHash,
    ksc,
    secret,
    key: etiketliGenislet(HPKE_SUITE_ID, secret, "key", ksc, 32),
    baseNonce: etiketliGenislet(HPKE_SUITE_ID, secret, "base_nonce", ksc, 12),
    exporterSecret: etiketliGenislet(HPKE_SUITE_ID, secret, "exp", ksc, 32),
  };
}

export function nonceHesapla(baseNonce: Uint8Array, seq: number): Uint8Array {
  const s = i2osp(seq, 12);
  return baseNonce.map((b, i) => b ^ s[i]!);
}

export function aesGcmKapat(key: Uint8Array, nonce: Uint8Array, aad: Uint8Array, pt: Uint8Array): Uint8Array {
  const c = createCipheriv("aes-256-gcm", key, nonce);
  c.setAAD(aad);
  return birlestir(c.update(pt), c.final(), c.getAuthTag());
}
export function aesGcmAc(key: Uint8Array, nonce: Uint8Array, aad: Uint8Array, ct: Uint8Array): Uint8Array | undefined {
  if (ct.length < 16) return undefined;
  try {
    const d = createDecipheriv("aes-256-gcm", key, nonce);
    d.setAAD(aad);
    d.setAuthTag(ct.slice(ct.length - 16));
    return birlestir(d.update(ct.slice(0, ct.length - 16)), d.final());
  } catch {
    return undefined;
  }
}

function araDegerler(dhDegeri: Uint8Array, k: ReturnType<typeof kemSirri>, t: ReturnType<typeof anahtarTakvimi>): HpkeAra {
  return {
    dh: hex(dhDegeri),
    kem_context: hex(k.kemContext),
    eae_prk: hex(k.eaePrk),
    shared_secret: hex(k.sharedSecret),
    psk_id_hash: hex(t.pskIdHash),
    info_hash: hex(t.infoHash),
    key_schedule_context: hex(t.ksc),
    secret: hex(t.secret),
    key: hex(t.key),
    base_nonce: hex(t.baseNonce),
    exporter_secret: hex(t.exporterSecret),
  };
}

/** Tek atımlık SealBase; geçici özel anahtar dışarıdan verilir (vektör tekrar üretilebilsin). */
export function hpkeKapat(g: { pkR: Uint8Array; skE: Uint8Array; info: Uint8Array; aad: Uint8Array; pt: Uint8Array }) {
  const enc = acikNokta(g.skE);
  const dhDegeri = dh(g.skE, g.pkR);
  const k = kemSirri(dhDegeri, enc, g.pkR);
  const t = anahtarTakvimi(k.sharedSecret, g.info);
  const ct = aesGcmKapat(t.key, nonceHesapla(t.baseNonce, 0), g.aad, g.pt);
  return { enc, ct, ara: araDegerler(dhDegeri, k, t) };
}

/** Tek atımlık OpenBase. Açılamazsa (nokta, etiket) `undefined`. */
export function hpkeAc(g: { skR: Uint8Array; enc: Uint8Array; info: Uint8Array; aad: Uint8Array; ct: Uint8Array; seq?: number }) {
  let dhDegeri: Uint8Array;
  try {
    dhDegeri = dh(g.skR, g.enc);
  } catch {
    return undefined;
  }
  const k = kemSirri(dhDegeri, g.enc, acikNokta(g.skR));
  const t = anahtarTakvimi(k.sharedSecret, g.info);
  const pt = aesGcmAc(t.key, nonceHesapla(t.baseNonce, g.seq ?? 0), g.aad, g.ct);
  return pt === undefined ? undefined : { pt, ara: araDegerler(dhDegeri, k, t) };
}
