/**
 * Başvuru kriptosunun dış kaynaklara sabitlenmesi: CFRG HPKE vektörü (mode_base, DHKEM(P-256, HKDF-SHA256),
 * HKDF-SHA256, AES-256-GCM; `vektorler/kaynak/`) ve RFC 6979 A.2.5 (P-256, SHA-256, "sample"). Turne vektörleri bu
 * gerçeklemeyle üretilir; bu test geçmeden onlara güvenilmez.
 */
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { describe, it } from "node:test";
import {
  acikNokta,
  anahtarTakvimi,
  anahtarTuret,
  bayt,
  dogrula,
  hex,
  hexten,
  hpkeAc,
  hpkeKapat,
  imzala,
  imzaYansit,
  noktaGecerliMi,
  spki,
  yuksekS,
} from "./turne/referans.ts";

type Cfrg = {
  kaynak_sha256: string;
  vektor: Record<string, string | number> & { encryptions: { aad: string; ct: string; nonce: string; pt: string }[] };
};
const cfrg = JSON.parse(readFileSync(new URL("../vektorler/kaynak/cfrg-hpke-p256-sha256-aes256gcm.json", import.meta.url), "utf8")) as Cfrg;
const v = cfrg.vektor;
const h = (k: string): Uint8Array => hexten(String(v[k]));

describe("HPKE başvurusu, CFRG vektörü", () => {
  it("takım doğru kayıt", () => {
    assert.deepEqual([v.mode, v.kem_id, v.kdf_id, v.aead_id], [0, 16, 1, 2]);
    assert.match(cfrg.kaynak_sha256, /^[0-9a-f]{64}$/);
  });

  it("DeriveKeyPair ikmE ve ikmR'den skEm, skRm, pkEm, pkRm'yi verir", () => {
    const e = anahtarTuret(h("ikmE"));
    const r = anahtarTuret(h("ikmR"));
    assert.equal(hex(e.ozel), v.skEm);
    assert.equal(hex(e.acik), v.pkEm);
    assert.equal(hex(r.ozel), v.skRm);
    assert.equal(hex(r.acik), v.pkRm);
  });

  it("Encap ve KeySchedule ara değerleri, ilk şifreleme (seq 0)", () => {
    const sifre = v.encryptions[0]!;
    const k = hpkeKapat({ pkR: h("pkRm"), skE: h("skEm"), info: h("info"), aad: hexten(sifre.aad), pt: hexten(sifre.pt) });
    assert.equal(hex(k.enc), v.enc);
    assert.equal(k.ara.shared_secret, v.shared_secret);
    assert.equal(k.ara.key_schedule_context, v.key_schedule_context);
    assert.equal(k.ara.secret, v.secret);
    assert.equal(k.ara.key, v.key);
    assert.equal(k.ara.base_nonce, v.base_nonce);
    assert.equal(k.ara.exporter_secret, v.exporter_secret);
    assert.equal(hex(k.ct), sifre.ct);
    const t = anahtarTakvimi(hexten(k.ara.shared_secret), h("info"));
    assert.equal(hex(t.key), v.key);
  });

  it("Decap ve Open: üç şifrelemenin hepsi açılır, bir bit bozulunca açılmaz", () => {
    for (const [seq, sifre] of v.encryptions.entries()) {
      const a = hpkeAc({ skR: h("skRm"), enc: h("enc"), info: h("info"), aad: hexten(sifre.aad), ct: hexten(sifre.ct), seq });
      assert.ok(a, `seq ${seq}`);
      assert.equal(hex(a.pt), sifre.pt);
      const bozuk = hexten(sifre.ct);
      bozuk[0] = bozuk[0]! ^ 1;
      assert.equal(hpkeAc({ skR: h("skRm"), enc: h("enc"), info: h("info"), aad: hexten(sifre.aad), ct: bozuk, seq }), undefined);
    }
  });

  it("eğri dışındaki enc açılmaz", () => {
    const enc = h("enc");
    enc[64] = enc[64]! ^ 1;
    assert.equal(noktaGecerliMi(enc), false);
    const s = v.encryptions[0]!;
    assert.equal(hpkeAc({ skR: h("skRm"), enc, info: h("info"), aad: hexten(s.aad), ct: hexten(s.ct) }), undefined);
  });
});

describe("ECDSA başvurusu, RFC 6979 A.2.5", () => {
  const x = hexten("c9afa9d845ba75166b5c215767b1d6934e50c3db36e89b127b8a622b120f6721");
  it("açık anahtar, k, r, s", () => {
    const u = acikNokta(x);
    assert.equal(hex(u.slice(1, 33)), "60fed4ba255a9d31c961eb74c6356d68c049b8923b61fa6ce669622e60f29fb6");
    assert.equal(hex(u.slice(33)), "7903fe1008b8bc99a41ae9e95628bc64f2f1b20c2d7e9f5177a3c294d4462299");
    const i = imzala(x, bayt("sample"));
    assert.equal(i.k.toString(16), "a6e3c57dd01abe90086538398355dd4c3b17aa873382b0f24d6129493d8aad60");
    assert.equal(i.r.toString(16), "efd48b2aacb6a8fd1140dd9cd45e81d69d2c877b56aaf991c34d0ea84eaf3716");
    assert.equal(i.s.toString(16), "f7cb1c942d657c41d436c7a1b6e29f65f3e900dbb9aff4064dc4ab2f843acda8");
  });
  it("Node (OpenSSL) iki S hâlini de doğrular, başka iletiyi reddeder", () => {
    const anahtar = spki(acikNokta(x));
    const i = imzala(x, bayt("sample"));
    assert.equal(yuksekS(i.imza), true);
    assert.equal(dogrula(anahtar, bayt("sample"), i.imza), true);
    assert.equal(dogrula(anahtar, bayt("sample"), imzaYansit(i.imza)), true);
    assert.equal(dogrula(anahtar, bayt("test"), i.imza), false);
  });
});
