/**
 * Turne T2: vestiyerin imza denetimleri (`docs/VESTIYER.md` §1, §2, §3, §6.5, §10). Yalnız DOĞRULAR: bağ kartı,
 * bağ metni imzası ve zarf imzası. Kesin DER (X.690: kısa boylar, en kısa tam sayılar, artık bayt yok, 8-72 bayt),
 * 1 ≤ r, s ≤ n−1 (yüksek S kabul), P-256 noktası eğri üstünde (elle, OpenSSL'in davranışına dayanmadan).
 *
 * Saftır: biçim denetimleri burada, ECDSA doğrulamasının kendisi `AnahtarPortu.dogrula`'dadır (gerçeği
 * `dis-dunya.ts`; porta yalnız kesin DER ve eğri üstünde nokta ulaşır). Kripto kitaplığı içe aktarılmaz: şifre çözme,
 * anahtar anlaşması (ECDH), HKDF ya da AEAD yoktur (`vestiyer-bagimlilik.test.ts`). Vestiyer zarfı açamaz: alıcının
 * kutu anahtarı PC'de hiç yoktur; bu modül de açma aracı taşımaz.
 */
import { base64Coz, hexCoz, kartImzaMetni, P256_SPKI_ONEKI_HEX, sha256Hex, zarfImzaMetni } from "@eren/protocol";
import type { TurneKart, TurneZarf } from "@eren/protocol";

/** `AnahtarPortu.dogrula`: SPKI DER (base64), UTF-8 metin, DER imza (base64). */
export type ImzaDogrulayici = (acikAnahtar: string, metin: string, imza: string) => boolean;

const P = 0xffffffff00000001000000000000000000000000ffffffffffffffffffffffffn;
const B = 0x5ac635d8aa3a93e7b3ebbd55769886bc651d06b0cc53b0f63bce3c3e27d2604bn;
const N = 0xffffffff00000000ffffffffffffffffbce6faada7179e84f3b9cac2fc632551n;
const SPKI_ONEKI = hexCoz(P256_SPKI_ONEKI_HEX) as Uint8Array;

const sayi = (b: Uint8Array): bigint => (b.length === 0 ? 0n : BigInt(`0x${Buffer.from(b).toString("hex")}`));
const bayt32 = (n: bigint): Buffer => Buffer.from(n.toString(16).padStart(64, "0"), "hex");
const mod = (a: bigint): bigint => ((a % P) + P) % P;

/** 65 baytlık sıkıştırılmamış nokta (`0x04` ‖ X ‖ Y) P-256 eğrisinin üstünde mi. */
export const noktaEgrideMi = (n: Uint8Array): boolean => {
  if (n.length !== 65 || n[0] !== 0x04) return false;
  const x = sayi(n.subarray(1, 33));
  const y = sayi(n.subarray(33, 65));
  if (x >= P || y >= P) return false;
  return mod(y * y - (x * x * x - 3n * x + B)) === 0n;
};

/** Kesin DER `SEQUENCE { INTEGER r, INTEGER s }` (1 ≤ r, s ≤ n−1) → 64 baytlık r ‖ s; kurala uymuyorsa `null`. */
export const derCoz = (b: Uint8Array): Buffer | null => {
  if (b.length < 8 || b.length > 72 || b[0] !== 0x30 || b[1] !== b.length - 2) return null;
  let i = 2;
  const tamsayi = (): bigint | null => {
    if (b[i] !== 0x02) return null;
    const boy = b[i + 1];
    if (boy === undefined || boy < 1 || boy > 33 || i + 2 + boy > b.length) return null;
    const v = b.subarray(i + 2, i + 2 + boy);
    if ((v[0] as number) & 0x80) return null; // eksi sayı
    if (boy > 1 && v[0] === 0x00 && !((v[1] as number) & 0x80)) return null; // en kısa değil
    i += 2 + boy;
    const n = sayi(v);
    return n >= 1n && n < N ? n : null;
  };
  const r = tamsayi();
  if (r === null) return null;
  const s = tamsayi();
  if (s === null || i !== b.length) return null;
  return Buffer.concat([bayt32(r), bayt32(s)]);
};

/** İmza açığı: tam 91 bayt, sabit önek, eğri üstünde nokta. Değilse `null`. */
const imzaAcigi = (spkiB64: string): Uint8Array | null => {
  const b = base64Coz(spkiB64);
  if (b === undefined || b.length !== 91 || !SPKI_ONEKI.every((x, i) => b[i] === x) || !noktaEgrideMi(b.subarray(26))) return null;
  return b;
};

/** ECDSA P-256 + SHA-256; `metin`in UTF-8'i. Biçim denetimi burada, doğrulama portta. Hiç atmaz. */
export const imzaGecerliMi = (dogrula: ImzaDogrulayici, spkiB64: string, metin: string, imzaB64: string): boolean => {
  try {
    const der = base64Coz(imzaB64);
    if (imzaAcigi(spkiB64) === null || der === undefined || derCoz(der) === null) return false;
    return dogrula(spkiB64, metin, imzaB64);
  } catch {
    return false;
  }
};

/**
 * Kart (§3): şeması çağıranca denetlenmiş (`TurneKart`); burada iki nokta eğri üstünde ve imza kart metniyle
 * `imza_acik` altında tutuyor. `bag_id`'nin imza açığından türemesi şemanın içindedir.
 */
export const kartGecerliMi = (dogrula: ImzaDogrulayici, kart: TurneKart): boolean => {
  const kutu = base64Coz(kart.kutu_acik);
  if (kutu === undefined || !noktaEgrideMi(kutu)) return false;
  return imzaGecerliMi(dogrula, kart.imza_acik, kartImzaMetni(kart), kart.imza);
};

/** Zarf imzası (§6.5): üst bilgi, `enc` ve şifreli metnin özeti gönderenin bağ imza anahtarıyla. Açmaz. */
export const zarfImzasiGecerliMi = (dogrula: ImzaDogrulayici, zarf: TurneZarf, imzaAcik: string): boolean => {
  const sifreli = base64Coz(zarf.sifreli);
  if (sifreli === undefined) return false;
  return imzaGecerliMi(dogrula, imzaAcik, zarfImzaMetni(zarf, sha256Hex(sifreli)), zarf.imza);
};
