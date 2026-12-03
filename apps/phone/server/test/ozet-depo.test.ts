/**
 * Özet deposu (Ezber Z11; `ozet-depo.ts`, `docs/OZET.md` "PC'de saklama"): gerçek disk portu (`ozetDiskiKur`)
 * geçici kökte. Rıza, yazım, yerine yazma, notlar, silme (dosyalar gerçekten gider), çökme sonrası bakım, saklama,
 * eşleşmesi kalkan cihaz ve cihazlar arası ayrım.
 */
import assert from "node:assert/strict";
import { existsSync, mkdirSync, mkdtempSync, readdirSync, readFileSync, rmSync, symlinkSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { after, describe, it } from "node:test";
import type { OzetGovdesi } from "@eren/protocol";
import { ozetDiskiKur } from "../src/dis-dunya.ts";
import { OZET_NOT_SINIRI, ozetAlanAdi, ozetDeposuKur } from "../src/ozet-depo.ts";
import type { OzetDiski } from "../src/sozlesme.ts";
import { sahteGunluk } from "./sahte.ts";

const GUN_MS = 86_400_000;
const T0 = Date.parse("2026-12-03T09:00:00Z");
const govde = (ad = "Ev"): OzetGovdesi => ({
  kapsam: [{ kaynak: "konum", oran: 90 }],
  yerler: [{ ad, dk: 600, bloklar: [{ bas: 0, bit: 480 }] }],
  kisaltildi: false,
});
const not = (metin = "Bu hafta üç plan cumartesiye düştü.") => ({ tur: "not" as const, metin, dayanak_gunler: ["2026-12-02"] });

/** Ağaçtaki bütün dosyalar, köke göre (`/` ayırıcılı), sıralı. */
const agac = (kok: string): string[] => {
  if (!existsSync(kok)) return [];
  return (readdirSync(kok, { recursive: true, withFileTypes: true }) as import("node:fs").Dirent[])
    .filter((d) => d.isFile())
    .map((d) => join(d.parentPath, d.name).slice(kok.length + 1).replaceAll("\\", "/"))
    .sort();
};

const kur = (kok: string, o: { disk?: OzetDiski; eslesmis?: Set<string> } = {}) => {
  let simdi = T0;
  const gunluk = sahteGunluk();
  const eslesmis = o.eslesmis ?? new Set(["aj-1", "aj-2"]);
  const depo = ozetDeposuKur({
    disk: o.disk ?? ozetDiskiKur(kok),
    saat: { simdiMs: () => simdi },
    zamanlayici: { herAralik: () => () => undefined },
    gunluk,
    eslesmisMi: (id) => eslesmis.has(id),
    saglayici: "Anthropic",
  });
  return { depo, gunluk, eslesmis, ileri: (ms: number) => void (simdi += ms) };
};

describe("özet deposu", () => {
  const tmp = mkdtempSync(join(tmpdir(), "eren-ozet-depo-"));
  let n = 0;
  const yeniKok = (): string => join(tmp, `k${++n}`, "ozet");
  after(() => rmSync(tmp, { recursive: true, force: true }));

  it("rıza yokken özet yazılmaz ve diske hiçbir şey dokunmaz; kapatmak da alan kurmaz", async () => {
    const kok = yeniKok();
    const { depo } = kur(kok);
    assert.equal((await depo.hal("aj-1")).acik, false);
    assert.equal(await depo.ozetYaz("aj-1", "2026-12-02", govde()), "kapali");
    assert.equal((await depo.ayarla("aj-1", false)).acik, false);
    assert.equal(await depo.notEkle("aj-1", not()), null);
    assert.deepEqual((await depo.sil("aj-1")).acik, false);
    assert.equal(existsSync(kok), false);
  });

  it("rıza açılınca yazar; aynı gün yerine yazılır; kapatınca yeni özet yazılmaz, eskisi silinene dek kalır", async () => {
    const kok = yeniKok();
    const { depo } = kur(kok);
    const alan = ozetAlanAdi("aj-1");
    assert.equal((await depo.ayarla("aj-1", true)).acik, true);
    assert.equal(await depo.ozetYaz("aj-1", "2026-12-02", govde("Ev")), "yazildi");
    assert.equal(await depo.ozetYaz("aj-1", "2026-12-02", govde("Okul")), "yazildi");
    assert.deepEqual(agac(kok), [`${alan}/durum.json`, `${alan}/gelen/2026-12-02.json`]);
    assert.equal((await depo.ozetOku("aj-1", "2026-12-02"))?.yerler?.[0]?.ad, "Okul");
    assert.equal((await depo.hal("aj-1")).son_ozet_gunu, "2026-12-02");
    await depo.ayarla("aj-1", false);
    assert.equal(await depo.ozetYaz("aj-1", "2026-12-01", govde()), "kapali");
    assert.deepEqual(agac(kok), [`${alan}/durum.json`, `${alan}/gelen/2026-12-02.json`]);
    // Kapalıyken okuma yolu da kapalı (Z12 okuyucusu kapalı rızayla özet göremez).
    assert.equal(await depo.ozetOku("aj-1", "2026-12-02"), null);
    // Dosya adına cihaz kimliği girmez.
    assert.equal(agac(kok).some((y) => y.includes("aj-1")), false);
  });

  it("gün penceresi: 30 günden eski ve 1 günden ileri gün reddedilir", async () => {
    const { depo } = kur(yeniKok());
    await depo.ayarla("aj-1", true);
    assert.equal(await depo.ozetYaz("aj-1", "2026-11-03", govde()), "yazildi");
    assert.equal(await depo.ozetYaz("aj-1", "2026-11-02", govde()), "gun_disi");
    assert.equal(await depo.ozetYaz("aj-1", "2026-12-04", govde()), "yazildi");
    assert.equal(await depo.ozetYaz("aj-1", "2026-12-05", govde()), "gun_disi");
  });

  it("cihazlar ayrıdır: rıza, özet ve notlar cihaz başına", async () => {
    const { depo } = kur(yeniKok());
    await depo.ayarla("aj-1", true);
    await depo.notEkle("aj-1", not());
    assert.equal(await depo.ozetYaz("aj-2", "2026-12-02", govde()), "kapali");
    assert.deepEqual((await depo.notlar("aj-2", 0, 50)).kayitlar, []);
    assert.equal((await depo.notlar("aj-1", 0, 50)).kayitlar.length, 1);
    await depo.sil("aj-2");
    assert.equal((await depo.notlar("aj-1", 0, 50)).kayitlar.length, 1);
  });

  it("notlar: sıra artar, sayfa ve imleç, aşan imleç baştan, en çok 2 000 not", async () => {
    const { depo } = kur(yeniKok());
    await depo.ayarla("aj-1", true);
    for (let i = 0; i < 5; i++) assert.equal((await depo.notEkle("aj-1", not(`not ${i}`)))?.sira, i + 1);
    const s1 = await depo.notlar("aj-1", 0, 2);
    assert.deepEqual([s1.kayitlar.map((k) => k.sira), s1.son_sira, s1.devami], [[1, 2], 2, true]);
    const s2 = await depo.notlar("aj-1", 2, 50);
    assert.deepEqual([s2.kayitlar.map((k) => k.sira), s2.son_sira, s2.devami], [[3, 4, 5], 5, false]);
    const bos = await depo.notlar("aj-1", 5, 50);
    assert.deepEqual([bos.kayitlar.length, bos.son_sira, bos.devami], [0, 5, false]);
    const bastan = await depo.notlar("aj-1", 99, 50);
    assert.deepEqual([bastan.kayitlar[0]?.sira, bastan.son_sira], [1, 5]);
    await assert.rejects(depo.notEkle("aj-1", { tur: "not", metin: "a\u0007", dayanak_gunler: [] }), TypeError);
  });

  it("not sınırı: en eskisi düşer, sıra sürer", async () => {
    const kok = yeniKok();
    const { depo } = kur(kok);
    await depo.ayarla("aj-1", true);
    // Sınıra yakın bir dosyayı doğrudan kur (2 000 ekleme yavaş olurdu), sonra iki not ekle.
    const alan = ozetAlanAdi("aj-1");
    const satirlar = Array.from({ length: OZET_NOT_SINIRI }, (_, i) => JSON.stringify({ sira: i + 1, an_ms: T0, ...not() })).join("\n");
    writeFileSync(join(kok, alan, "notlar.jsonl"), `${satirlar}\n`);
    assert.equal((await depo.notEkle("aj-1", not()))?.sira, OZET_NOT_SINIRI + 1);
    const hepsi = (readFileSync(join(kok, alan, "notlar.jsonl"), "utf8").trim().split("\n")).map((s) => JSON.parse(s).sira as number);
    assert.equal(hepsi.length, OZET_NOT_SINIRI);
    assert.deepEqual([hepsi[0], hepsi.at(-1)], [2, OZET_NOT_SINIRI + 1]);
  });

  it("sil: özetler ve notlar dosya olarak gider, anahtar kalır; tekrarı zararsız", async () => {
    const kok = yeniKok();
    const { depo } = kur(kok);
    const alan = ozetAlanAdi("aj-1");
    await depo.ayarla("aj-1", true);
    await depo.ozetYaz("aj-1", "2026-12-01", govde());
    await depo.ozetYaz("aj-1", "2026-12-02", govde());
    await depo.notEkle("aj-1", not());
    const h = await depo.sil("aj-1");
    assert.deepEqual([h.acik, h.son_ozet_gunu, h.son_not_sira], [true, null, 1]);
    assert.deepEqual(agac(kok), [`${alan}/durum.json`]);
    assert.equal(existsSync(join(kok, alan, "gelen")), false);
    await depo.sil("aj-1");
    assert.deepEqual(agac(kok), [`${alan}/durum.json`]);
    // Sıra sürer: silmeden sonraki not telefonun imlecini geri almaz.
    assert.equal((await depo.notEkle("aj-1", not()))?.sira, 2);
  });

  it("çökme: silme yarıda kalırsa rıza kapalı sayılır ve bakım bitirir; yarım yazım artığı silinir", async () => {
    const kok = yeniKok();
    const gercek = ozetDiskiKur(kok);
    let patlat = false;
    const disk: OzetDiski = {
      ...gercek,
      dosyaSil: async (y) => {
        if (patlat) throw new Error("cokme");
        return gercek.dosyaSil(y);
      },
    };
    const { depo } = kur(kok, { disk });
    const alan = ozetAlanAdi("aj-1");
    await depo.ayarla("aj-1", true);
    await depo.ozetYaz("aj-1", "2026-12-02", govde());
    await depo.notEkle("aj-1", not());
    patlat = true;
    await assert.rejects(depo.sil("aj-1"));
    patlat = false;
    // `gelen\` gitti, notlar kaldı; işaret yazılı: yeni özet kabul edilmez.
    assert.equal(JSON.parse(readFileSync(join(kok, alan, "durum.json"), "utf8")).sil_bekliyor, true);
    assert.equal(await depo.ozetYaz("aj-1", "2026-12-02", govde()), "kapali");
    // Yarım yazım artığı (çökmeden kalan `.yaziliyor`).
    mkdirSync(join(kok, alan, "gelen"), { recursive: true });
    writeFileSync(join(kok, alan, "gelen", "2026-12-01.json.yaziliyor"), "{}");
    writeFileSync(join(kok, alan, "notlar.jsonl.yaziliyor"), "{}");
    await depo.bakim();
    assert.deepEqual(agac(kok), [`${alan}/durum.json`]);
    assert.equal(JSON.parse(readFileSync(join(kok, alan, "durum.json"), "utf8")).sil_bekliyor, false);
    assert.equal(await depo.ozetYaz("aj-1", "2026-12-02", govde()), "yazildi");
  });

  it("bakım: saklama süresi dolan özet silinir", async () => {
    const kok = yeniKok();
    const { depo, ileri } = kur(kok);
    const alan = ozetAlanAdi("aj-1");
    await depo.ayarla("aj-1", true);
    await depo.ozetYaz("aj-1", "2026-12-01", govde());
    await depo.ozetYaz("aj-1", "2026-12-03", govde());
    ileri(30 * GUN_MS);
    await depo.bakim();
    assert.deepEqual(agac(kok), [`${alan}/durum.json`, `${alan}/gelen/2026-12-03.json`]);
  });

  it("eşleşmesi kalkan cihazın bütün alanı bakımda silinir; yarım kalan `silinecek-` de", async () => {
    const kok = yeniKok();
    const { depo, eslesmis } = kur(kok);
    await depo.ayarla("aj-1", true);
    await depo.ozetYaz("aj-1", "2026-12-02", govde());
    await depo.ayarla("aj-2", true);
    mkdirSync(join(kok, "silinecek-c0"), { recursive: true });
    writeFileSync(join(kok, "silinecek-c0", "x.json"), "{}");
    eslesmis.delete("aj-1");
    await depo.bakim();
    assert.deepEqual(readdirSync(kok), [ozetAlanAdi("aj-2")]);
    // Yeniden eşleşen cihaz (yeni kimlik bile olsa) rızasız başlar.
    eslesmis.add("aj-1");
    assert.equal((await depo.hal("aj-1")).acik, false);
  });

  it("cihazSil alanı bütünüyle siler", async () => {
    const kok = yeniKok();
    const { depo } = kur(kok);
    await depo.ayarla("aj-1", true);
    await depo.notEkle("aj-1", not());
    await depo.cihazSil("aj-1");
    await depo.cihazSil("aj-1");
    assert.deepEqual(readdirSync(kok), []);
  });

  it("okunamayan ya da başka cihazın durumu rıza sayılmaz; bakım o alanı siler", async () => {
    const kok = yeniKok();
    const { depo } = kur(kok);
    await depo.ayarla("aj-1", true);
    await depo.ayarla("aj-2", true);
    await depo.ozetYaz("aj-2", "2026-12-02", govde());
    const a1 = ozetAlanAdi("aj-1");
    const a2 = ozetAlanAdi("aj-2");
    writeFileSync(join(kok, a1, "durum.json"), "{bozuk");
    assert.equal(await depo.ozetYaz("aj-1", "2026-12-02", govde()), "kapali");
    // aj-2'nin açık rızası aj-1'in alanına kopyalansa da geçmez.
    writeFileSync(join(kok, a1, "durum.json"), readFileSync(join(kok, a2, "durum.json")));
    assert.equal(await depo.ozetYaz("aj-1", "2026-12-02", govde()), "kapali");
    await depo.bakim();
    assert.deepEqual(readdirSync(kok), [a2]);
  });

  it("silme bağı izlemez: `gelen` bağ (junction) olsa da hedefindeki dosyalar kalır", async () => {
    const kok = yeniKok();
    const { depo } = kur(kok);
    await depo.ayarla("aj-1", true);
    const dis = join(tmp, `dis${n}`);
    mkdirSync(dis, { recursive: true });
    writeFileSync(join(dis, "2026-12-02.json"), "{}");
    symlinkSync(dis, join(kok, ozetAlanAdi("aj-1"), "gelen"), "junction");
    await depo.sil("aj-1");
    assert.equal(existsSync(join(dis, "2026-12-02.json")), true);
    assert.equal(existsSync(join(kok, ozetAlanAdi("aj-1"), "gelen")), false);
  });

  it("yarım kalan silmede notlar da verilmez (işaret dururken)", async () => {
    const kok = yeniKok();
    const gercek = ozetDiskiKur(kok);
    let patlat = false;
    const disk: OzetDiski = {
      ...gercek,
      dosyaSil: async (y) => {
        if (patlat) throw new Error("cokme");
        return gercek.dosyaSil(y);
      },
    };
    const { depo } = kur(kok, { disk });
    await depo.ayarla("aj-1", true);
    await depo.notEkle("aj-1", not());
    patlat = true;
    await assert.rejects(depo.sil("aj-1"));
    patlat = false;
    // Kullanıcı silmeyi istedi; dosya henüz duruyor ama telefona geri verilmez.
    const o = await depo.notlar("aj-1", 0, 50);
    assert.deepEqual([o.kayitlar.length, o.devami], [0, false]);
  });

  it("yazım bağ izlemez: alan ya da kök bağ (junction) ise yazılmaz, okunmaz", async () => {
    const kok = yeniKok();
    mkdirSync(kok, { recursive: true });
    const dis = join(tmp, `disyaz${n}`);
    mkdirSync(dis, { recursive: true });
    symlinkSync(dis, join(kok, ozetAlanAdi("aj-1")), "junction");
    const { depo } = kur(kok);
    await assert.rejects(depo.ayarla("aj-1", true));
    assert.deepEqual(readdirSync(dis), []);
    writeFileSync(join(dis, "durum.json"), "{}");
    await assert.rejects(ozetDiskiKur(kok).oku([ozetAlanAdi("aj-1"), "durum.json"]));
    // Kökün kendisi bağ.
    const kok2 = yeniKok();
    mkdirSync(join(kok2, ".."), { recursive: true });
    const dis2 = join(tmp, `disyaz2-${n}`);
    mkdirSync(dis2, { recursive: true });
    symlinkSync(dis2, kok2, "junction");
    await assert.rejects(ozetDiskiKur(kok2).atomikYaz(["c1", "durum.json"], "{}"));
    assert.deepEqual(readdirSync(dis2), []);
  });

  it("gerçek disk portu Windows'un geçici kilidinde (EPERM/EBUSY) yeniden dener; kalıcı hatada artık bırakmaz", async () => {
    const kok = yeniKok();
    const { rename, unlink } = await import("node:fs/promises");
    const kilit = (kod: string): Error => Object.assign(new Error(kod), { code: kod });
    let tasimaHatasi = 2;
    let tasimaCagrisi = 0;
    let silmeHatasi = 1;
    const disk = ozetDiskiKur(kok, {
      rename: async (a, b) => {
        tasimaCagrisi += 1;
        if (tasimaHatasi-- > 0) throw kilit("EPERM");
        return rename(a, b);
      },
      unlink: async (y) => {
        if (silmeHatasi-- > 0) throw kilit("EBUSY");
        return unlink(y);
      },
      bekle: async () => undefined,
    });
    await disk.atomikYaz(["c1", "durum.json"], "{}\n");
    assert.equal(tasimaCagrisi, 3);
    assert.equal(readFileSync(join(kok, "c1", "durum.json"), "utf8"), "{}\n");
    await disk.dosyaSil(["c1", "durum.json"]);
    assert.equal(existsSync(join(kok, "c1", "durum.json")), false);
    // Kalıcı kilit: hata yukarı çıkar, `.yaziliyor` artığı kalmaz.
    const kalici = ozetDiskiKur(kok, { rename: async () => { throw kilit("EPERM"); }, bekle: async () => undefined });
    await assert.rejects(kalici.atomikYaz(["c1", "durum.json"], "{}\n"), /EPERM/);
    assert.deepEqual(readdirSync(join(kok, "c1")), []);
  });

  it("gerçek disk portu dizin geçişini ve boş yolu reddeder", async () => {
    const disk = ozetDiskiKur(yeniKok());
    await assert.rejects(disk.oku(["..", "eren.db"]));
    await assert.rejects(disk.atomikYaz(["c1", "..x"], "{}"));
    await assert.rejects(disk.dizinSil([]));
    await assert.rejects(disk.oku(["C:", "x"]));
    assert.deepEqual(await disk.listele([]), []);
  });

  it("günlüğe özet içeriği girmez", async () => {
    const { depo, gunluk } = kur(yeniKok());
    await depo.ayarla("aj-1", true);
    await depo.ozetYaz("aj-1", "2026-12-02", govde("GIZLIYER42"));
    await depo.notEkle("aj-1", not("GIZLINOT42"));
    await depo.sil("aj-1");
    const metin = JSON.stringify(gunluk.girdiler);
    assert.equal(metin.includes("GIZLIYER42"), false);
    assert.equal(metin.includes("GIZLINOT42"), false);
  });
});
