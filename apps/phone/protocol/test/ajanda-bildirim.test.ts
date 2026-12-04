/**
 * Bildirim yolu (`ajanda-bildirim.ts`, `docs/AJANDA.md` "Bildirim yolu"): `vektorler/ajanda-bildirim.json`'ın
 * her bölümü protokolün uygulamasına karşı. Servis yolu `server/test/ajanda-bildirim.test.ts`'te; Rust aynı
 * dosyayı okur.
 */
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { test } from "node:test";
import {
  AJANDA_BILDIRIM_ACIKLAMA_ONEKI,
  AJANDA_BILDIRIM_ES_KURALI,
  AJANDA_BILDIRIM_ESKI_OTURUMU,
  AJANDA_BILDIRIM_SINIRLARI,
  AJANDA_BILDIRIM_TEKIL_KAPSAMI,
  AJANDA_BILDIRIM_YETENEGI,
  AJANDA_GOVDE_SEMALARI,
  AjandaAsagi,
  ajandaAsagiSurume,
  ajandaAracKaydi,
  ajandaAsagiYetenege,
  ajandaBildirimIhlalleri,
  ajandaBildirimKipi,
  type AjandaBildirimBaglami,
  AjandaDegisiklik,
  ajandaDegisikligiUygula,
  ajandaKaydiSatiri,
  AjandaKaydi,
  AjandaKaynagi,
  ajandaTekilKarari,
  ajandaYetenekKesisimi,
  ajandaYukariCoz,
  CIHAZ_YOLLARI,
  INSAN_YOLLARI,
  KAYNAK_YOLLARI,
  kullaniciEmriMi,
  otomasyonMu,
  YETENEK_DESENI,
} from "../src/index.ts";

type Gecerlilik = { ad: string; gecerli: boolean; yol?: string };
const v = JSON.parse(readFileSync(new URL("../vektorler/ajanda-bildirim.json", import.meta.url), "utf8")) as {
  surum: number;
  yetenek: string;
  sabitler: { aciklama_oneki: string; tekil_kapsami: string; es_kurali: string; eski_oturum: string; girdi_yollari: string[] };
  sinirlar: Record<string, number>;
  kaynak: (Gecerlilik & { kaynak: unknown })[];
  ekle: (Gecerlilik & { islem: unknown })[];
  ekle_v2: (Gecerlilik & { islem: unknown })[];
  kip: { ad: string; baglam: AjandaBildirimBaglami; kip_sonucu: string }[];
  yetenek_kesisimi: { ad: string; istenen: string[]; sunulan: string[]; kesisim: string[] }[];
  asagi_uyarlama: { ad: string; yetenekler: string[]; surum: 2 | 3; girdi: unknown; cikti: unknown }[];
  kullanici_emri: { ad: string; yazar: { yol: string; tur_kokeni: string }; emir: boolean; otomasyon: boolean }[];
  tekil_karar: { ad: string; esler: { durum: string; taslak: boolean; silindi: boolean }[]; yazar: unknown; karar: string; sira?: number }[];
  birlestirme: { ad: string; kayit: unknown; degisiklik: unknown; yazar: unknown; beklenen: { uygulanan: string[]; korunan: string[]; elle_alanlar: string[] } }[];
};

/** Zod sonucunun yolları (`a.b`): geçersiz vektörün `yol`'u bunlardan biri olmalı. */
const yollar = (r: { success: boolean; error?: { issues: { path: PropertyKey[] }[] } }): string[] =>
  r.success ? [] : r.error!.issues.map((i) => i.path.map(String).join("."));

test("sabitler ve sınırlar vektörle birebir", () => {
  assert.equal(v.surum, 3);
  assert.equal(v.yetenek, AJANDA_BILDIRIM_YETENEGI);
  assert.match(AJANDA_BILDIRIM_YETENEGI, YETENEK_DESENI);
  assert.equal(v.sabitler.aciklama_oneki, AJANDA_BILDIRIM_ACIKLAMA_ONEKI);
  assert.equal(v.sabitler.tekil_kapsami, AJANDA_BILDIRIM_TEKIL_KAPSAMI);
  assert.equal(v.sabitler.es_kurali, AJANDA_BILDIRIM_ES_KURALI);
  assert.match(AJANDA_BILDIRIM_ES_KURALI, YETENEK_DESENI, "kural adı biçimi");
  assert.equal(v.sabitler.eski_oturum, AJANDA_BILDIRIM_ESKI_OTURUMU);
  assert.deepEqual([...CIHAZ_YOLLARI], v.sabitler.girdi_yollari);
  assert.deepEqual({ ...AJANDA_BILDIRIM_SINIRLARI }, v.sinirlar);
  // `bildirim` kaynak yoludur, insan yolu değildir; mevcut yolların sırası değişmedi (yeni yol sonda).
  assert.deepEqual([...KAYNAK_YOLLARI], ["sohbet_araci", "pc_araci", "arka_plan", "sesli_not", "elle", "bildirim"]);
  assert.deepEqual([...INSAN_YOLLARI], ["elle", "sesli_not"]);
});

test("kaynak kuralları", () => {
  for (const o of v.kaynak) {
    const r = AjandaKaynagi.safeParse(o.kaynak);
    assert.equal(r.success, o.gecerli, o.ad);
    if (!o.gecerli) assert.ok(yollar(r).includes(o.yol!), `${o.ad}: ${yollar(r).join(",")}`);
  }
});

test("v3 ekle: dar kalıp şemada; çerçeve olarak da aynı sonuç", () => {
  for (const o of v.ekle) {
    const r = AJANDA_GOVDE_SEMALARI[3].Islem.safeParse(o.islem);
    assert.equal(r.success, o.gecerli, `${o.ad}: ${yollar(r).join(",")}`);
    if (!o.gecerli && o.yol !== undefined) assert.equal(yollar(r)[0], o.yol, `${o.ad}: ${yollar(r).join(",")}`);
    const cerceve = ajandaYukariCoz(JSON.stringify({ v: 3, type: "islem", islem_id: "i_01", islem: o.islem }), 3);
    assert.equal(cerceve.ok, o.gecerli, `${o.ad}: çerçeve`);
  }
});

test("ihlal listesi: geçerli bildirim gövdesi boş liste, ilk ihlal vektörün yolu", () => {
  for (const o of v.ekle) {
    const i = o.islem as { girdi_yolu?: string };
    if (i.girdi_yolu !== "bildirim" || !AJANDA_GOVDE_SEMALARI[3].Islem.safeParse({ ...i, girdi_yolu: "elle" }).success) continue;
    const l = ajandaBildirimIhlalleri(i as Parameters<typeof ajandaBildirimIhlalleri>[0]);
    assert.equal(l[0]?.yol, o.gecerli ? undefined : o.yol, o.ad);
  }
});

test("v2 ekle: bildirim yolu yok", () => {
  for (const o of v.ekle_v2) {
    const r = AJANDA_GOVDE_SEMALARI[2].Islem.safeParse(o.islem);
    assert.equal(r.success, o.gecerli, o.ad);
    if (!o.gecerli) assert.ok(yollar(r).includes(o.yol!), o.ad);
  }
});

test("geri düşüş: kip ve yetenek kesişimi", () => {
  for (const o of v.kip) assert.equal(ajandaBildirimKipi(o.baglam), o.kip_sonucu, o.ad);
  for (const o of v.yetenek_kesisimi) assert.deepEqual(ajandaYetenekKesisimi(o.istenen, o.sunulan), o.kesisim, o.ad);
});

test("aşağı uyarlama: yeteneksiz bağlantı bildirim kökenini görmez", () => {
  for (const o of v.asagi_uyarlama) {
    const m = AjandaAsagi.parse(o.girdi);
    const once = JSON.stringify(m);
    const u = ajandaAsagiSurume(ajandaAsagiYetenege(m, o.yetenekler), o.surum);
    assert.ok(u.ok, `${o.ad}: ${u.ok ? "" : u.yollar.join(",")}`);
    assert.deepEqual(u.mesaj, o.cikti, o.ad);
    assert.equal(JSON.stringify(m), once, `${o.ad}: girdi değişmez`);
    if (!o.yetenekler.includes(AJANDA_BILDIRIM_YETENEGI)) assert.ok(!JSON.stringify(u.mesaj).includes('"yol":"bildirim"'), o.ad);
  }
});

test("kullanıcı emri, tekil karar ve alan koruması", () => {
  for (const o of v.kullanici_emri) {
    const y = o.yazar as Parameters<typeof kullaniciEmriMi>[0];
    assert.equal(kullaniciEmriMi(y), o.emir, o.ad);
    assert.equal(otomasyonMu(y.yol), o.otomasyon, o.ad);
  }
  for (const o of v.tekil_karar) {
    const k = ajandaTekilKarari(o.esler as Parameters<typeof ajandaTekilKarari>[0], o.yazar as Parameters<typeof ajandaTekilKarari>[1]);
    assert.deepEqual(k, o.sira === undefined ? { karar: o.karar } : { karar: o.karar, sira: o.sira }, o.ad);
  }
  for (const o of v.birlestirme) {
    const r = ajandaDegisikligiUygula(
      AjandaKaydi.parse(o.kayit),
      AjandaDegisiklik.parse(o.degisiklik),
      o.yazar as Parameters<typeof ajandaDegisikligiUygula>[2],
    );
    assert.deepEqual(r.uygulanan, o.beklenen.uygulanan, o.ad);
    assert.deepEqual(r.korunan, o.beklenen.korunan, o.ad);
    assert.deepEqual(r.kayit.elle_alanlar, o.beklenen.elle_alanlar, o.ad);
  }
});

test("asistanın gördüğü satır kökeni dürüst söyler: kaynak=bildirim, alan izi yok, metin kaçışlı", () => {
  const o = v.asagi_uyarlama.find((x) => x.yetenekler.includes(AJANDA_BILDIRIM_YETENEGI))!;
  const k = AjandaKaydi.parse((o.girdi as { kayit: unknown }).kayit);
  const satir = ajandaKaydiSatiri(ajandaAracKaydi(k));
  assert.match(satir, / kaynak=bildirim$/);
  assert.ok(!satir.includes(" elle="), satir);
  assert.ok(!satir.includes(" taslak"), satir);
  assert.ok(satir.includes(`aciklama="${AJANDA_BILDIRIM_ACIKLAMA_ONEKI}`), satir);
});
