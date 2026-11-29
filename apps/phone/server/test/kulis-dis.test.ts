import assert from "node:assert/strict";
import { existsSync, mkdtempSync, readdirSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { after, describe, it } from "node:test";
import { kulisDiskiKur, YOKLAYICI_BETIGI } from "../src/kulis-dis.ts";
import { kulisGunluguKur } from "../src/kulis-gunluk.ts";

describe("kulis-dis: gerçek dosya portu", () => {
  const kok = mkdtempSync(join(tmpdir(), "kulis-dis-test-"));
  after(() => rmSync(kok, { recursive: true, force: true }));
  const disk = kulisDiskiKur(join(kok, "kulis"));

  it("olmayan dosya null, olmayan klasör boş listedir; okumak hiçbir şey oluşturmaz", async () => {
    assert.equal(await disk.oku("ayar.json"), null);
    assert.deepEqual(await disk.listele("gunluk"), []);
    await disk.sil("yok.json");
    assert.equal(existsSync(join(kok, "kulis")), false);
  });

  it("ekleme klasörü oluşturur ve sona yazar; atomik yazma geçici dosya bırakmaz", async () => {
    await disk.ekle("gunluk/2031-03-04.jsonl", "bir\n");
    await disk.ekle("gunluk/2031-03-04.jsonl", "iki\n");
    assert.equal(await disk.oku("gunluk/2031-03-04.jsonl"), "bir\niki\n");
    await disk.atomikYaz("durum.json", "ilk");
    await disk.atomikYaz("durum.json", "ikinci");
    assert.equal(await disk.oku("durum.json"), "ikinci");
    assert.deepEqual(readdirSync(join(kok, "kulis")).sort(), ["durum.json", "gunluk"]);
    assert.deepEqual(await disk.listele("gunluk"), ["2031-03-04.jsonl"]);
    await disk.sil("gunluk/2031-03-04.jsonl");
    assert.deepEqual(await disk.listele("gunluk"), []);
  });

  it("kökün dışına çıkan ad reddedilir", async () => {
    await assert.rejects(disk.oku("../disarida.json"));
    await assert.rejects(disk.atomikYaz("..\\..\\disarida.json", "x"));
    await assert.rejects(disk.ekle("C:\\baska\\yer.jsonl", "x"));
    await assert.rejects(disk.sil(""));
  });

  it("günlük gerçek diskle uçtan uca çalışır", async () => {
    const g = kulisGunluguKur({ disk, rastgeleKimlik: () => "0123456789abcdef" });
    await g.yukle();
    const t = Date.parse("2031-03-04T10:00:00.000Z");
    await g.ekle([{ tip: "pc_hal", bas_ms: t, bit_ms: t + 1000, hal: "izlendi" }], t);
    const g2 = kulisGunluguKur({ disk, rastgeleKimlik: () => "baska" });
    await g2.yukle();
    assert.equal(g2.durum().gunluk_id, "0123456789abcdef");
    assert.deepEqual(await g2.sonra(0, 10), [{ sira: 1, tip: "pc_hal", bas_ms: t, bit_ms: t + 1000, hal: "izlendi" }]);
  });

  it("kök klasör listelenir; öldürülen yazmadan kalan geçici dosyalar gerçek diskte de süpürülür", async () => {
    const g = kulisGunluguKur({ disk, rastgeleKimlik: () => "baska" });
    await g.yukle();
    writeFileSync(join(kok, "kulis", "durum.json.4242.7.tmp"), "GIZLI");
    writeFileSync(join(kok, "kulis", "gunluk", "2031-03-04.jsonl.4242.8.tmp"), "GIZLI");
    assert.deepEqual([...(await disk.listele(""))].sort(), ["durum.json", "durum.json.4242.7.tmp"]);
    assert.equal(await g.artikSupur(), 2);
    assert.deepEqual(readdirSync(join(kok, "kulis")).sort(), ["durum.json", "gunluk"]);
    assert.deepEqual(await disk.listele("gunluk"), ["2031-03-04.jsonl"]);
  });

  it("yoklayıcı betiği kaynak klasöründe durur", () => {
    assert.ok(existsSync(YOKLAYICI_BETIGI));
    assert.ok(YOKLAYICI_BETIGI.endsWith("kulis-yoklayici.ps1"));
  });
});
