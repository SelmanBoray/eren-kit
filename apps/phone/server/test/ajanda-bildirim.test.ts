/**
 * Bildirim yolu servis yolundan (`docs/AJANDA.md` "Bildirim yolu"): `protocol/vektorler/ajanda-bildirim.json`
 * `ekle` vektörlerinin her biri gerçek ajanda modülüne (bellek içi depo) işlem olarak verilir; geçerli olan
 * onaylı ve `bildirim` kökenli doğar, geçersiz olan kalıcı `gecersiz_islem` alır ve hiçbir şey yazılmaz.
 * Gateway'in yetenek kapısı ve aşağı uyarlaması `birlesim-ajanda.test.ts` "bildirim yolu"ndadır.
 */
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import { afterEach, describe, it } from "node:test";
import { AJANDA_SURUMU, type AjandaIslem, AjandaIslemSonucu, type AjandaKaydi } from "@eren/protocol";
import { AJANDA_SUNULAN_YETENEKLER, ajandaKur } from "../src/ajanda.ts";
import { depoAc } from "../src/depo.ts";
import type { CihazYonetimliDepo } from "../src/depo.ts";
import type { Veriyolu } from "../src/sozlesme.ts";
import { sahteGunluk, sahteRastgele, sahteTakvim, sahteZaman } from "./sahte.ts";

const VEKTOR = join(dirname(fileURLToPath(import.meta.url)), "..", "..", "protocol", "vektorler", "ajanda-bildirim.json");
const v = JSON.parse(readFileSync(VEKTOR, "utf8")) as {
  yetenek: string;
  sabitler: { es_kurali: string };
  ekle: { ad: string; islem: AjandaIslem & { girdi_yolu: string }; gecerli: boolean }[];
};

// 2026-11-25 14:30 Europe/Istanbul.
const T0 = 1_795_606_200_000;
const CIHAZ = "cihaz_bildirim01";
const acik: CihazYonetimliDepo[] = [];
afterEach(() => {
  for (const d of acik.splice(0)) d.kapat();
});

const kur = () => {
  const zaman = sahteZaman(T0);
  const gunluk = sahteGunluk();
  const veriyolu: Veriyolu = { yayinla: () => {}, dinle: () => () => {} };
  const depo = depoAc({ yol: ":memory:", saat: zaman.saat, veriyolu, gunluk });
  acik.push(depo);
  const ajanda = ajandaKur({ depo, takvim: sahteTakvim("Europe/Istanbul"), saat: zaman.saat, rastgele: sahteRastgele(), gunluk, turBaglami: () => null });
  ajanda.baslat();
  const islem = (islem_id: string, i: AjandaIslem) => {
    const s = ajanda.islemUygula(CIHAZ, islem_id, i);
    AjandaIslemSonucu.parse({ v: AJANDA_SURUMU, type: "islem_sonucu", islem_id, ...s });
    return s;
  };
  return { depo, ajanda, islem, gunluk };
};

describe("ajanda modülü: bildirim yolu vektörleri", () => {
  it("servis yeteneği sunar", () => {
    assert.ok(AJANDA_SUNULAN_YETENEKLER.includes(v.yetenek));
  });

  it("her ekle vektörü: geçerli olan onaylı bildirim kaydı, geçersiz olan gecersiz_islem ve iz yok", () => {
    for (const o of v.ekle) {
      const { depo, islem } = kur();
      const s = islem("i_1", o.islem);
      const k = depo.ajandaKaydiGetir(o.islem.kayit_id);
      if (!o.gecerli) {
        assert.deepEqual([s.ok, s.code], [false, "gecersiz_islem"], o.ad);
        assert.equal(k, null, o.ad);
        continue;
      }
      assert.equal(s.ok, true, `${o.ad}: ${JSON.stringify(s)}`);
      assert.ok(k !== null, o.ad);
      if (o.islem.girdi_yolu === "bildirim") {
        assert.equal(k.taslak, false, o.ad);
        assert.deepEqual(k.elle_alanlar, [], o.ad);
        assert.equal(k.kaynak.yol, "bildirim", o.ad);
        assert.equal(k.kaynak.tur_kokeni, "sentetik", o.ad);
        assert.equal(k.kaynak.device_id, CIHAZ, o.ad);
        for (const yasak of ["sohbet_id", "oturum_id", "kaynak_msg_id", "alinti"] as const) assert.equal(k.kaynak[yasak], undefined, o.ad);
        const g = depo.ajandaGecmisi({ kayit_id: k.kayit_id, adet: 10 });
        assert.deepEqual(g.map((x) => x.yazar), [{ yol: "bildirim", tur_kokeni: "sentetik", device_id: CIHAZ }], o.ad);
      } else {
        // Aynı gövde insan yolundan: bugünkü elle ekleme (alan izi, insan kökeni).
        assert.equal(k.kaynak.yol, o.islem.girdi_yolu, o.ad);
        assert.ok(k.elle_alanlar.length > 0, o.ad);
      }
    }
  });

  it("eş: aynı tekil anahtarlı açık, silinmiş ya da bitmiş eş varken eklenmez; elle eş engellemez; tekrar aynı sonuç", () => {
    const { depo, islem } = kur();
    const temel = v.ekle.find((o) => o.gecerli && o.islem.girdi_yolu === "bildirim")!.islem;
    const ekle = (kayit_id: string, ek: Partial<AjandaIslem> = {}) => ({ ...temel, kayit_id, ...ek }) as AjandaIslem;
    // Aynı başlık ve zamanlı elle kayıt bildirim eşi değildir (tekil anahtarı yok; telefonun §4.5 denetimi ayrıdır).
    assert.equal(islem("e_0", ekle("k_elle", { girdi_yolu: "elle" } as Partial<AjandaIslem>)).ok, true);
    const s1 = islem("e_1", ekle("k_1"));
    assert.equal(s1.ok, true);
    const tk = depo.ajandaKaydiGetir("k_1")!.kaynak.tekil_anahtar;
    assert.deepEqual(islem("e_1", ekle("k_1")), s1, "tekrar");
    const es = (id: string, islem_id: string) => {
      const s = islem(islem_id, ekle(id));
      assert.deepEqual([s.ok, s.code, s.kural], [false, "tutarsiz_kayit", v.sabitler.es_kurali], id);
      assert.equal(depo.ajandaKaydiGetir(id), null, id);
    };
    es("k_2", "e_2");
    assert.equal(islem("e_3", { islem: "durum", kayit_id: "k_1", durum: "iptal" }).ok, true);
    es("k_3", "e_4");
    assert.equal(islem("e_5", { islem: "sil", kayit_id: "k_1" }).ok, true);
    es("k_4", "e_6");
    // Başka zaman: başka plan.
    const z = (temel as { zaman: Extract<AjandaKaydi["zaman"], { kesinlik: "an" }> }).zaman;
    assert.equal(islem("e_7", ekle("k_5", { zaman: { ...z, saat: "21:00" } } as Partial<AjandaIslem>)).ok, true);
    assert.notEqual(depo.ajandaKaydiGetir("k_5")!.kaynak.tekil_anahtar, tk);
  });
});
