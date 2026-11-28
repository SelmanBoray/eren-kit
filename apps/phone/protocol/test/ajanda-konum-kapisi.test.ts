/**
 * `bolge` ile `bolge_konumu`'nun tek çift sayılması (telefonun `guncelle`'si, servis kuralı): saf konum kapısı
 * (`ajandaKonumKapisi`) ve bölge tabanının geçmişten kurulumu (`ajandaBolgeTabani`), vektör
 * `ajanda-liste-birlesimi.json` `konum_kapisi`. Servis yolu `server/test/ajanda-konum-kapisi.test.ts`'tedir.
 */
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { describe, it } from "node:test";
import {
  AJANDA_KONUM_KAPISI_NEDENLERI,
  AJANDA_LISTE_TABANI_YOK_NEDENLERI,
  AjandaBolge,
  AjandaBolgeKonumu,
  type AjandaKonumKapisiSonucu,
  type AjandaListeTabanSatiri,
  AjandaParca,
  ajandaBolgeTabani,
  ajandaKonumKapisi,
  ajandaListeTabani,
} from "../src/index.ts";

type Konum = { enlem_e6: number; boylam_e6: number; yaricap_m: number };
type KapiVektoru = {
  ad: string;
  degisiklik: { bolge?: string | null; bolge_konumu?: Konum | null };
  guncel: { bolge?: string; bolge_konumu?: Konum };
  taban: { bolge?: string } | null;
  beklenen: AjandaKonumKapisiSonucu;
};
type TabanVektoru = {
  ad: string;
  temel: number;
  guncel: { revizyon: number; bolge?: string };
  satirlar: AjandaListeTabanSatiri[];
  kendi?: string;
  beklenen: { taban: { bolge?: string } } | { neden: string };
};

const belge = JSON.parse(readFileSync(new URL("../vektorler/ajanda-liste-birlesimi.json", import.meta.url), "utf8")) as {
  taban_yok_nedenleri: string[];
  konum_kapisi: { nedenler: string[]; durumlar: KapiVektoru[]; taban: TabanVektoru[] };
};
const k = belge.konum_kapisi;

describe("konum kapısı (vektör)", () => {
  it("nedenler sabitle aynı; taban nedenleri liste tabanınınkiyle aynı küme", () => {
    assert.deepEqual(k.nedenler, [...AJANDA_KONUM_KAPISI_NEDENLERI]);
    assert.deepEqual(belge.taban_yok_nedenleri, [...AJANDA_LISTE_TABANI_YOK_NEDENLERI]);
  });

  for (const v of k.durumlar) {
    it(`kapı: ${v.ad}`, () => {
      for (const b of [v.degisiklik.bolge, v.guncel.bolge, v.taban?.bolge]) if (typeof b === "string") AjandaBolge.parse(b);
      for (const c of [v.degisiklik.bolge_konumu, v.guncel.bolge_konumu]) if (c !== undefined && c !== null) AjandaBolgeKonumu.parse(c);
      assert.deepEqual(ajandaKonumKapisi({ degisiklik: v.degisiklik, guncel: v.guncel, taban: v.taban }), v.beklenen);
    });
  }

  for (const v of k.taban) {
    it(`bölge tabanı: ${v.ad}`, () => {
      for (const s of v.satirlar) {
        AjandaParca.parse(s.onceki);
        AjandaParca.parse(s.sonraki);
      }
      const s = ajandaBolgeTabani({ temel: v.temel, guncel: v.guncel, satirlar: v.satirlar, kendi: v.kendi });
      assert.deepEqual(s, "neden" in v.beklenen ? { ok: false, neden: v.beklenen.neden } : { ok: true, taban: v.beklenen.taban });
    });
  }
});

describe("konum kapısı: liste tabanıyla aynı yol", () => {
  it("ortak denetimler (temel, sıra, uzunluk) iki tabanda aynı nedeni verir; bölgeye dokunmayan satır liste tabanını bozmaz", () => {
    for (const v of k.taban) {
      const b = ajandaBolgeTabani({ temel: v.temel, guncel: v.guncel, satirlar: v.satirlar, kendi: v.kendi });
      const l = ajandaListeTabani({ temel: v.temel, guncel: v.guncel, satirlar: v.satirlar, kendi: v.kendi });
      if (!b.ok && b.neden !== "gecmis_tutarsiz") assert.deepEqual(l, b, v.ad);
      // Vektör satırları liste alanı yazmaz: liste tabanı (kurulabildiyse) boştur.
      if (l.ok) assert.deepEqual(l.taban, { baglantilar: [], ekler: [] }, v.ad);
    }
  });

  it("yalnız bölge değiştiren değişiklik kapıya girmez (konumu düşüren mevcut kural `ajandaDegisikligiUygula`'dadır)", () => {
    // Bulgunun ters sırası (telefon önce K2, sonra PC Bakkal): PC'nin bölgesi konumu düşürür, çift yine bozulmaz.
    assert.deepEqual(ajandaKonumKapisi({ degisiklik: { bolge: "Bakkal" }, guncel: { bolge: "Market" }, taban: null }), { uygula: true });
  });
});
