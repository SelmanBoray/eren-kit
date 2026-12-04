/**
 * Vestiyerin imza denetimleri (Turne T2; `docs/VESTIYER.md` §1-§3, §6.5) `turne-kripto.json` vektörlerine karşı:
 * kartlar (her alan tek tek bozuk), imzalar (yüksek ve düşük S geçerli; ham r‖s, kanonik olmayan DER, uzun boy, fazla
 * bayt, r = s = 0, s ≥ n geçersiz), noktalar (eğri dışı, alan dışı) ve `turne-zarf.json`'un imzalı zarfları.
 * Doğrulama portu gerçek OpenSSL'dir (`dis-dunya.ts`'inkiyle aynı); biçim denetimi `vestiyer-imza.ts`'tedir.
 */
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { describe, it } from "node:test";
import { fileURLToPath } from "node:url";
import { base64Coz, TurneKart, turneZarfYapisiCoz } from "@eren/protocol";
import { derCoz, imzaGecerliMi, kartGecerliMi, noktaEgrideMi, zarfImzasiGecerliMi } from "../src/vestiyer-imza.ts";
import { gercekDogrula } from "./vestiyer-sahte.ts";

type Msg = Record<string, any>; // eslint-disable-line @typescript-eslint/no-explicit-any
const oku = (ad: string): Msg =>
  JSON.parse(readFileSync(join(dirname(fileURLToPath(import.meta.url)), "..", "..", "protocol", "vektorler", ad), "utf8")) as Msg;
const KRIPTO = oku("turne-kripto.json");
const ZARF = oku("turne-zarf.json");

describe("vestiyer imza denetimi: turne-kripto.json", () => {
  it("kartlar: şema + eğri + imza, vektörün sonucuyla aynı", () => {
    for (const v of KRIPTO.kartlar as Msg[]) {
      const s = TurneKart.safeParse(v.kart);
      const gecerli = s.success && kartGecerliMi(gercekDogrula, s.data);
      assert.equal(gecerli, v.gecerli, v.ad);
    }
  });

  it("imzalar: kesin DER, 1 ≤ r, s ≤ n−1, iki S hâli geçerli", () => {
    for (const v of KRIPTO.imzalar as Msg[]) assert.equal(imzaGecerliMi(gercekDogrula, v.imza_acik, v.metin, v.imza), v.gecerli, v.ad);
  });

  it("noktalar: eğri üstünde, alan içinde", () => {
    for (const v of KRIPTO.noktalar as Msg[]) assert.equal(noktaEgrideMi(base64Coz(v.nokta) ?? new Uint8Array()), v.gecerli, v.ad);
  });

  it("DER çözücü elle kurulmuş tuzakları reddeder", () => {
    const tamsayi = (b: number[]) => [0x02, b.length, ...b];
    const der = (r: number[], s: number[]) => {
      const g = [...tamsayi(r), ...tamsayi(s)];
      return new Uint8Array([0x30, g.length, ...g]);
    };
    assert.notEqual(derCoz(der([1], [1])), null);
    assert.equal(derCoz(der([0], [1])), null, "r = 0");
    assert.equal(derCoz(der([0x00, 0x01], [1])), null, "en kısa değil");
    assert.equal(derCoz(der([0x80], [1])), null, "eksi");
    assert.equal(derCoz(new Uint8Array([...der([1], [1]), 0])), null, "fazla bayt");
  });
});

describe("vestiyer imza denetimi: turne-zarf.json imzalı zarfları", () => {
  it("geçerli imzalı zarf geçer; imzası bozuk ya da kanonik olmayan zarf geçmez", () => {
    const kartlar = new Map<string, string>();
    for (const b of Object.values(ZARF.baglamlar as Record<string, Msg>)) {
      for (const k of (b.guvenilenler ?? []) as Msg[]) kartlar.set(k.bag_id, k.imza_acik);
    }
    let sinanan = 0;
    for (const o of ZARF.ornekler as Msg[]) {
      const y = turneZarfYapisiCoz(o.ham);
      if (!y.ok) continue;
      const acik = kartlar.get(y.zarf.gonderen);
      if (acik === undefined) continue;
      const imzaHatasi = o.sonuc === "hata" && o.kod === "imza_gecersiz";
      const gecer = zarfImzasiGecerliMi(gercekDogrula, y.zarf, acik);
      if (o.sonuc === "acildi") assert.equal(gecer, true, o.ad);
      if (imzaHatasi) assert.equal(gecer, false, o.ad);
      if (o.sonuc === "acildi" || imzaHatasi) sinanan += 1;
    }
    assert.ok(sinanan >= 3, `sınanan zarf: ${sinanan}`);
  });
});
