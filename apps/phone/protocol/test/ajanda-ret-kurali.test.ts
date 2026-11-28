import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { test } from "node:test";
import {
  AJANDA_CERCEVE_SEMALARI,
  AJANDA_LISTE_KURALLARI,
  AJANDA_RET_NEDENLERI,
  type AjandaAsagi,
  ajandaAsagiCoz,
  ajandaAsagiSurume,
  AjandaIslemSonucu,
  AjandaRetKurali,
  type AjandaSurumNo,
  YETENEK_DESENI,
} from "../src/index.ts";

/**
 * `islem_sonucu.kural` (v3): kalıcı reddin kuralı adıyla telefona gider. Açık küme, biçim katı, yalnız
 * `ok:false` ile; v2'ye uyarlamada çıkar ve kalan baytlar aynıdır. Vektörler `ajanda-ret-kurali.json`
 * (Rust dilim 4). Servisin uçtan uca yolu `server/test/ajanda-surum-v3.test.ts` "kalıcı reddin kuralı"nda.
 */

const belge = JSON.parse(readFileSync(new URL("../vektorler/ajanda-ret-kurali.json", import.meta.url), "utf8")) as {
  surum: number;
  desen: string;
  kurallar: string[];
  asagi: { ad: string; baglanti: AjandaSurumNo; ham: string; gecerli: boolean; kod?: string }[];
  uyarlama: { ad: string; v3: string; v2: string }[];
};

test("vektör sabitleri koddakiyle aynı", () => {
  assert.equal(belge.surum, 3);
  assert.equal(belge.desen, YETENEK_DESENI.source);
  assert.deepEqual(belge.kurallar, [...AJANDA_LISTE_KURALLARI]);
  for (const k of AJANDA_LISTE_KURALLARI) assert.equal(AjandaRetKurali.safeParse(k).success, true, k);
});

for (const v of belge.asagi) {
  test(`çözüm: ${v.ad}`, () => {
    const s = ajandaAsagiCoz(v.ham, v.baglanti);
    if (v.gecerli) {
      assert.equal(s.ok, true);
      assert.equal(s.ok && s.mesaj.type, "islem_sonucu");
    } else {
      assert.equal(!s.ok && s.kod, v.kod);
    }
  });
}

test("şema: ok:true ile kural reddedilir; ok:false ile her ret nedeninde kabul", () => {
  const taban = { v: 3, type: "islem_sonucu", islem_id: "i1", kayit_id: "k1" } as const;
  assert.equal(AjandaIslemSonucu.safeParse({ ...taban, ok: true, kural: "ek_siniri" }).success, false);
  assert.equal(AjandaIslemSonucu.safeParse({ ...taban, ok: true, rev: 3, kural: "ek_siniri" }).success, false);
  assert.equal(AjandaIslemSonucu.safeParse({ ...taban, ok: true, rev: 3 }).success, true);
  for (const code of AJANDA_RET_NEDENLERI) {
    assert.equal(AjandaIslemSonucu.safeParse({ ...taban, ok: false, code, kural: "ek_siniri" }).success, true, code);
  }
  // `code` olmadan kural tek başına ret değildir.
  assert.equal(AjandaIslemSonucu.safeParse({ ...taban, ok: false, kural: "ek_siniri" }).success, false);
  // v2 şemasında alan yok (katı).
  const v2 = AJANDA_CERCEVE_SEMALARI[2].IslemSonucu;
  assert.equal(v2.safeParse({ ...taban, v: 2, ok: false, code: "tutarsiz_kayit", kural: "ek_siniri" }).success, false);
  assert.equal(v2.safeParse({ ...taban, v: 2, ok: false, code: "tutarsiz_kayit" }).success, true);
});

for (const u of belge.uyarlama) {
  test(`uyarlama: ${u.ad}`, () => {
    const m = JSON.parse(u.v3) as AjandaAsagi;
    const once = JSON.stringify(m);
    const kimlik = ajandaAsagiSurume(m, 3);
    assert.equal(kimlik.ok && JSON.stringify(kimlik.mesaj), u.v3, "v3'te kimlik");
    const s = ajandaAsagiSurume(m, 2);
    assert.equal(JSON.stringify(m), once, "girdi değişmez");
    assert.equal(s.ok && JSON.stringify(s.mesaj), u.v2, "v2 baytları");
    assert.equal(ajandaAsagiCoz(u.v2, 2).ok, true, "v2 şeması");
  });
}

test("uyarlama: korunan_alanlar süzülürken de kural çıkar (alan yalnız ok:false ile, korunan ok ile; ikisi bir arada olabilir)", () => {
  const m: AjandaAsagi = {
    v: 3,
    type: "islem_sonucu",
    islem_id: "i1",
    ok: false,
    kayit_id: "k1",
    korunan_alanlar: ["baslik", "ekler"],
    code: "tutarsiz_kayit",
    kural: "ek_siniri",
  };
  const s = ajandaAsagiSurume(m, 2);
  assert.equal(
    s.ok && JSON.stringify(s.mesaj),
    '{"v":2,"type":"islem_sonucu","islem_id":"i1","ok":false,"kayit_id":"k1","korunan_alanlar":["baslik"],"code":"tutarsiz_kayit"}',
  );
});
