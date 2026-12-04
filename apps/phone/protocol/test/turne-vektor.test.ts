/**
 * Turne vektörlerinin tutarlılığı: her vektör başvuru gerçeklemesiyle (ve imzalarda bağımsız olarak Node/OpenSSL ile)
 * açılır, doğrulanır ya da tam belirtilen hatayla düşer. Dosyalar üreticinin çıktısıyla bayt bayt aynıdır.
 */
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { describe, it } from "node:test";
import * as S from "../src/index.ts";
import { adim, durumYaz, kanitHesapla, kartGecerliMi, qrOku, zarfAc, type AliciDurumu, type ZarfBaglami } from "./turne/alici.ts";
import * as R from "./turne/referans.ts";
import { vektorleriUret } from "./turne/uret.ts";

type J = Record<string, unknown>;
const oku = (ad: string): J => JSON.parse(readFileSync(new URL(`../vektorler/${ad}`, import.meta.url), "utf8")) as J;
const liste = (x: unknown): J[] => x as J[];

describe("Turne vektör dosyaları", () => {
  it("üreticinin çıktısıyla bayt bayt aynı (yeniden üret: node test/turne/uret.ts)", () => {
    for (const [ad, icerik] of Object.entries(vektorleriUret())) {
      assert.equal(readFileSync(new URL(`../vektorler/${ad}`, import.meta.url), "utf8"), icerik, ad);
    }
  });
});

describe("turne-kripto.json", () => {
  const k = oku("turne-kripto.json");

  it("test kimlikleri: açıklar özellerden, bag_id açıktan, kartlar geçerli", () => {
    for (const t of liste(k.test_kimlikleri)) {
      const imzaAcik = R.b64ten(t.imza_acik as string);
      assert.deepEqual(R.spki(R.acikNokta(R.b64ten(t.imza_ozel as string))), imzaAcik, String(t.ad));
      assert.equal(R.b64(R.acikNokta(R.b64ten(t.kutu_ozel as string))), t.kutu_acik);
      assert.equal(R.hex(R.sha256(imzaAcik)).slice(0, 32), t.bag_id);
      assert.equal(kartGecerliMi(t.kart), true, String(t.ad));
    }
    const pc = k.pc as J;
    assert.equal(R.hex(R.sha256(R.b64ten(pc.pc_spki as string))).slice(0, 32), pc.parmak_izi);
    for (const b of liste(k.bag_id)) assert.equal(S.bagIdHesapla(R.b64ten(b.imza_acik as string)), b.bag_id);
  });

  it("kartlar: geçerli olan geçerli, her bozulma kart_gecersiz", () => {
    const kartlar = liste(k.kartlar);
    assert.ok(kartlar.filter((x) => !x.gecerli).length >= 15);
    for (const x of kartlar) assert.equal(kartGecerliMi(x.kart), x.gecerli, String(x.ad));
  });

  it("HPKE: kapatma ara değerleri ve şifreli metni tekrar üretir, açma açık metni verir", () => {
    const hpke = liste(k.hpke);
    assert.ok(hpke.length >= 2);
    const alanlar = ["dh", "kem_context", "eae_prk", "shared_secret", "psk_id_hash", "info_hash", "key_schedule_context", "secret", "key", "base_nonce", "exporter_secret"];
    for (const v of hpke) {
      const h = (a: string) => R.hexten(v[a] as string);
      assert.deepEqual(R.acikNokta(h("skEm")), h("pkEm"));
      assert.deepEqual(R.acikNokta(h("skRm")), h("pkRm"));
      const kap = R.hpkeKapat({ pkR: h("pkRm"), skE: h("skEm"), info: h("info"), aad: h("aad"), pt: h("pt") });
      assert.equal(R.hex(kap.enc), v.enc);
      assert.equal(R.hex(kap.ct), v.ct);
      for (const a of alanlar) assert.equal((kap.ara as J)[a], v[a], `${String(v.ad)}: ${a}`);
      const ac = R.hpkeAc({ skR: h("skRm"), enc: h("enc"), info: h("info"), aad: h("aad"), ct: h("ct") });
      assert.equal(ac && R.hex(ac.pt), v.pt);
      // Bağımsız: anahtar ve nonce ile doğrudan AES-256-GCM
      assert.equal(R.hex(R.aesGcmAc(h("key"), h("base_nonce"), h("aad"), h("ct"))!), v.pt);
    }
    assert.ok(hpke.some((v) => String(v.enc).startsWith("0400")), "enc'in X'i 0x00 ile başlayan örnek");
    assert.ok(hpke.some((v) => String(v.dh).startsWith("00")), "dh'si 0x00 ile başlayan örnek");
    const HPKE_ALANLARI = ["skRm", "pkRm", "enc", "info", "aad", "ct"];
    for (const v of liste(k.hpke_acilmaz)) {
      const h = (a: string) => R.hexten(v[a] as string);
      assert.deepEqual(R.acikNokta(h("skRm")), h("pkRm"), `${String(v.ad)}: pkRm skRm'nin açığı`);
      // Kaynak olumlu örnek açılır ve bu örnek ondan yalnız `degisen` alanlarıyla ayrılır: açılmaması o değişikliktendir.
      const kaynak = hpke.find((x) => x.ad === v.kaynak);
      assert.ok(kaynak, String(v.ad));
      const degisen = v.degisen as string[];
      assert.ok(degisen.length > 0);
      for (const a of HPKE_ALANLARI) assert.equal(v[a] !== kaynak[a], degisen.includes(a), `${String(v.ad)}: ${a}`);
      assert.equal(R.hpkeAc({ skR: h("skRm"), enc: h("enc"), info: h("info"), aad: h("aad"), ct: h("ct") }), undefined, String(v.ad));
    }
  });

  it("açık metin çerçevesi", () => {
    for (const c of liste(k.cerceve)) {
      const p = R.hexten(c.p as string);
      const j = S.cerceveCoz(p);
      assert.equal(j !== undefined, c.gecerli, String(c.ad));
      if (c.gecerli) {
        assert.equal(R.hex(j!), c.j);
        assert.deepEqual(S.cerceveKur(j!), p);
      }
    }
  });

  it("kanıt, güvenlik kodu, yuva: metinler ve HMAC/SHA-256 bağımsız hesapla tutuyor", () => {
    for (const x of liste(k.kanit)) {
      assert.equal(x.ileti, S.kanitMetni(x.tid as string, x.tanitan_bag_id as string, x.katilan_bag_id as string));
      assert.equal(R.b64(R.hmac(R.b64ten(x.sir as string), R.bayt(x.ileti as string))), x.kanit);
    }
    for (const x of liste(k.guvenlik_kodu)) {
      assert.equal(x.ileti, S.guvenlikKoduMetni(x as unknown as S.GuvenlikKoduGirdisi));
      assert.equal(x.ileti, ["eren-turne-sas-v1", x.tanitan, x.katilan, x.tid, x.n].join("\n"), "metin elle");
      const ozet = R.sha256(R.bayt(x.ileti as string));
      assert.equal(R.hex(ozet), x.ozet);
      const kod = String(new DataView(ozet.buffer).getUint32(0) % 100_000_000).padStart(8, "0");
      assert.equal(kod, x.kod);
      assert.equal(x.gosterim, `${kod.slice(0, 4)} ${kod.slice(4)}`);
    }
    const sas = liste(k.guvenlik_kodu);
    assert.equal(new Set(sas.map((x) => x.kod)).size, sas.length, "roller, n ve çift kodu değiştirir");
    assert.ok(sas.every((x) => S.base64Coz(x.n as string)?.length === 16));
    for (const x of liste(k.yuva)) {
      assert.equal(x.ileti, S.yuvaMetni(x.alici as string, x.yuva_adi as string));
      assert.equal(R.hex(R.hmac(R.b64ten(x.tuz as string), R.bayt(x.ileti as string))).slice(0, 32), x.yuva);
    }
  });

  it("imza metinleri kurucularla aynı; imzalar Node ile doğrulanıyor", () => {
    const m = k.imza_metinleri as Record<string, J[]>;
    for (const x of m.kart!) assert.equal(S.kartImzaMetni(x.girdi as S.TurneKart), x.metin);
    for (const x of m.zarf_info!) {
      assert.equal(S.zarfInfo(x.girdi as never), x.metin);
      assert.equal(R.hex(R.bayt(x.metin as string)), x.info);
    }
    for (const x of m.zarf_imza!) {
      const g = x.girdi as J;
      assert.equal(S.zarfImzaMetni(g as never, g.sifreli_sha256 as string), x.metin);
    }
    for (const x of m.vestiyer_kimlik!) assert.equal(S.vestiyerKimlikImzaMetni(x.girdi as never), x.metin);
    for (const x of m.vestiyer_bag!) assert.equal(S.vestiyerBagImzaMetni(x.girdi as never), x.metin);
    const imzalar = liste(k.imzalar);
    assert.ok(imzalar.some((x) => x.gecerli && x.yuksek_s) && imzalar.some((x) => x.gecerli && !x.yuksek_s), "iki S hâli de var");
    for (const x of imzalar) {
      assert.equal(R.dogrula(R.b64ten(x.imza_acik as string), R.bayt(x.metin as string), R.b64ten(x.imza as string)), x.gecerli, String(x.ad));
      if (x.yuksek_s !== undefined) assert.equal(R.yuksekS(R.b64ten(x.imza as string)), x.yuksek_s);
    }
    // Kodlama tuzakları (ham r‖s, kanonik olmayan DER, r = s = 0, s ≥ n) var ve hepsi reddediliyor.
    const tuzaklar = imzalar.filter((x) => x.yuksek_s === undefined);
    assert.ok(tuzaklar.length >= 7 && tuzaklar.every((x) => x.gecerli === false));
    assert.ok(tuzaklar.some((x) => R.b64ten(x.imza as string).length === 64), "ham r‖s örneği");
  });

  it("noktalar ve base64", () => {
    for (const x of liste(k.noktalar)) assert.equal(R.noktaGecerliMi(R.b64ten(x.nokta as string)), x.gecerli, String(x.ad));
    for (const x of liste(k.base64)) {
      const b = S.base64Coz(x.metin as string);
      assert.equal(b !== undefined, x.gecerli, JSON.stringify(x.metin));
      if (b) assert.equal(R.hex(b), x.hex);
    }
  });
});

describe("turne-zarf.json", () => {
  const z = oku("turne-zarf.json");
  const baglamlar = z.baglamlar as Record<string, ZarfBaglami>;
  const ornekler = liste(z.ornekler);

  it("her örnek tam belirtilen sonucu verir", () => {
    for (const o of ornekler) {
      const b = {
        ...baglamlar[o.baglam as string]!,
        ...(o.bekleyen_tanismalar ? { bekleyen_tanismalar: o.bekleyen_tanismalar } : {}),
        ...(o.guvenilenler ? { guvenilenler: o.guvenilenler } : {}),
      } as ZarfBaglami;
      const s = zarfAc(o.ham as string, b, (o.gorulen ?? []) as never);
      if (o.sonuc === "acildi") {
        assert.equal(s.ok, true, `${String(o.ad)}: ${s.ok ? "" : s.kod}`);
        assert.deepEqual(s.ok && s.icerik, o.icerik, String(o.ad));
      } else {
        assert.deepEqual(s, { ok: false, kod: o.kod }, String(o.ad));
      }
    }
  });

  it("her hata kodunun en az bir örneği, her içerik türünün açılan bir zarfı var", () => {
    const kodlar = new Set(ornekler.filter((o) => o.sonuc === "hata").map((o) => o.kod));
    for (const kod of S.TURNE_ACMA_HATALARI) assert.ok(kodlar.has(kod), kod);
    const turler = new Set(ornekler.filter((o) => o.sonuc === "acildi").map((o) => (o.icerik as J).tur));
    for (const tur of Object.keys(S.TURNE_ICERIK_SEMALARI)) assert.ok(turler.has(tur), tur);
    assert.equal(new Set(ornekler.map((o) => o.ad)).size, ornekler.length);
  });

  it("zarf imzaları bağımsız olarak (Node) gönderenin kartıyla doğrulanır", () => {
    const kimlikler = liste(oku("turne-kripto.json").test_kimlikleri);
    for (const o of ornekler.filter((x) => x.sonuc === "acildi")) {
      const zarf = JSON.parse(o.ham as string) as S.TurneZarf;
      const gonderen = kimlikler.find((t) => t.bag_id === zarf.gonderen)!;
      const metin = S.zarfImzaMetni(zarf, R.hex(R.sha256(R.b64ten(zarf.sifreli))));
      assert.equal(R.dogrula(R.b64ten(gonderen.imza_acik as string), R.bayt(metin), R.b64ten(zarf.imza)), true, String(o.ad));
    }
  });

  it("tanışma kanıtı bağlamın sırrından", () => {
    const t = ornekler.find((o) => o.ad === "tanisma (tanınmayan katılan → tanıtan, bekleyen tanışma)")!;
    const ic = t.icerik as J;
    const bek = baglamlar.telefon!.bekleyen_tanismalar[0]!;
    assert.equal(ic.kanit, kanitHesapla(bek.sir, bek.tid, baglamlar.telefon!.kendi.bag_id, (ic.kart as J).bag_id as string));
  });
});

describe("turne-qr.json", () => {
  const q = oku("turne-qr.json");
  it("her QR örneği belirtilen sonucu verir; QR'lar 1 200 baytı aşmaz (aşan örnek dışında)", () => {
    for (const o of liste(q.ornekler)) {
      const s = qrOku(o.ham as string, q.baglam as never);
      if (o.gecerli) {
        assert.deepEqual(s, { gecerli: true, tanitan_bag_id: o.tanitan_bag_id, tid: o.tid }, String(o.ad));
        assert.equal("guvenlik_kodu" in o, false, "kod QR'dan hesaplanmaz");
        assert.ok(Buffer.byteLength(o.ham as string) <= S.TURNE_SINIRLARI.QR_BAYT);
      } else {
        assert.deepEqual(s, { gecerli: false, kod: o.kod }, String(o.ad));
      }
    }
    const kodlar = new Set(liste(q.ornekler).map((o) => o.kod));
    for (const kod of S.TURNE_QR_HATALARI) assert.ok(kodlar.has(kod), kod);
  });
});

describe("turne-gorunum.json", () => {
  const g = oku("turne-gorunum.json");
  it("alıcının bölüm kararı ve üreticinin katı şeması belirtildiği gibi", () => {
    const ornekler = liste(g.ornekler);
    for (const o of ornekler) {
      assert.deepEqual(S.gorunumDenetle(o.sema as string, o.govde as J), o.beklenen, String(o.ad));
      const bilinen = (S.TURNE_GORUNUM_SEMALARI as readonly string[]).includes(o.sema as string);
      const kati = bilinen && S.gorunumKatiSemasi(o.sema as S.TurneGorunumSemasi).safeParse(o.govde).success;
      assert.equal(kati, o.kati_gecerli, String(o.ad));
    }
    for (const sema of S.TURNE_GORUNUM_SEMALARI) assert.ok(ornekler.some((o) => o.sema === sema && o.tam_ornek), sema);
  });
});

describe("turne-alici.json", () => {
  const a = oku("turne-alici.json");
  it("her senaryo: adım sonuçları ve son durum", () => {
    for (const s of liste(a.senaryolar)) {
      const durum = JSON.parse(JSON.stringify(s.baslangic)) as AliciDurumu;
      for (const [i, x] of liste(s.adimlar).entries()) {
        const ic = x.icerik as J;
        assert.ok(S.turneIcerikCoz(R.bayt(JSON.stringify(ic))).ok, `${String(s.ad)} adım ${i}: içerik şeması`);
        assert.equal(adim(durum, x.gonderen as string, ic), x.sonuc, `${String(s.ad)} adım ${i}`);
      }
      assert.deepEqual(durumYaz(durum), s.son_durum, String(s.ad));
    }
  });
});

describe("vestiyer-mesaj.json", () => {
  const v = oku("vestiyer-mesaj.json");
  const dene = (yon: J[], coz: (ham: string) => { ok: boolean; mesaj?: { type: string }; kod?: string }) => {
    assert.ok(yon.length > 0);
    for (const o of yon) {
      const s = coz(o.ham as string);
      if (o.gecerli) assert.equal(s.ok && s.mesaj?.type, o.tur, String(o.ad));
      else assert.equal(!s.ok && s.kod, o.kod, String(o.ad));
    }
  };
  it("yukarı ve aşağı çerçeveler", () => {
    assert.equal(v.surum, S.VESTIYER_SURUMU);
    dene(liste(v.yukari), S.vestiyerYukariCoz);
    dene(liste(v.asagi), S.vestiyerAsagiCoz);
  });
  it("imza metinleri ve örnek imzalar", () => {
    const i = v.imza as { metinler: Record<string, J[]>; ornekler: J[] };
    for (const x of i.metinler.kimlik!) assert.equal(S.vestiyerKimlikImzaMetni(x.girdi as never), x.metin);
    for (const x of i.metinler.bag!) assert.equal(S.vestiyerBagImzaMetni(x.girdi as never), x.metin);
    for (const x of i.ornekler) {
      assert.equal(R.dogrula(R.b64ten(x.acik_anahtar as string), R.bayt(x.metin as string), R.b64ten(x.imza as string)), true, String(x.ad));
    }
  });
});

describe("Turne JSON metni kuralları (turneJsonDenetle)", () => {
  const D = S.TURNE_SINIRLARI.JSON_DERINLIK;
  const ornekler: [string, S.TurneJsonHatasi | undefined][] = [
    ['{"a":0,"b":-1,"c":9007199254740991,"d":-9007199254740991}', undefined],
    [' \t\r\n{ "a" : [ 1 , 2 ] }\n', undefined],
    ['{"a":"\\ud83d\\ude00\\u00e7\\n\\/"}', undefined],
    ['{"a":1.0}', "sayi"],
    ['{"a":1e0}', "sayi"],
    ['{"a":1E+0}', "sayi"],
    ['{"a":-0}', "sayi"],
    ['{"a":9007199254740992}', "sayi"],
    ['{"a":-9007199254740992}', "sayi"],
    ['{"a":00000000000000001}', "json"],
    ['{"a":01}', "json"],
    ['{"a":"\\ud800"}', "vekil"],
    ['{"\\udfff":1}', "vekil"],
    ['{"a":"\\ud800x"}', "vekil"],
    ['{"a":"\ud800"}', "vekil"],
    ['{"a":1,"a":2}', "yinelenen_anahtar"],
    ['{"a":1,"\\u0061":1}', "yinelenen_anahtar"],
    ['{"a":{"a":1},"b":{"a":1}}', undefined],
    [`${"[".repeat(D)}${"]".repeat(D)}`, undefined],
    [`${"[".repeat(D + 1)}${"]".repeat(D + 1)}`, "derinlik"],
    ["﻿{}", "json"],
    ['{"a":1} {}', "json"],
    ['{"a":"\u0001"}', "json"],
    ['{"a":"\\x41"}', "json"],
    ["{'a':1}", "json"],
  ];
  it("her örnek belirtilen sonucu verir; geçenler JSON.parse ile de çözülür", () => {
    for (const [m, beklenen] of ornekler) {
      assert.equal(S.turneJsonDenetle(m), beklenen, JSON.stringify(m));
      if (beklenen === undefined) JSON.parse(m);
    }
  });
});
