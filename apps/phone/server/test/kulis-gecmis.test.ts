// Z10: gerçek tarayıcı geçmişi portu (`kulis-dis.ts` `gecmisKur`), uydurma profil klasörleri ve SQLite
// dosyalarıyla: birden çok tarayıcı ve profil, eski şema, Firefox'un diske boşaltılmamış WAL'ı, bozuk dosya,
// misafir profili. Profil dosyasına yazılmadığı ve sayfa başlığının okunmadığı burada sabitlenir.
import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { mkdirSync, mkdtempSync, readdirSync, readFileSync, rmSync, statSync, symlinkSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { DatabaseSync } from "node:sqlite";
import { after, describe, it } from "node:test";
import { gecmisKur } from "../src/kulis-dis.ts";
import type { GecmisSatiri } from "../src/kulis-tipler.ts";

const T0 = Date.parse("2031-03-04T10:00:00.000Z");
const DK = 60_000;
const BASLIK = "GIZLI-SAYFA-BASLIGI";
const crZaman = (ms: number): bigint => (BigInt(ms) + 11_644_473_600_000n) * 1000n;

const kok = mkdtempSync(join(tmpdir(), "kulis-gecmis-"));
const L = join(kok, "Local");
const R = join(kok, "Roaming");
const kopyaKoku = join(kok, "veri", "kulis", "kopya");
const acikBaglantilar: DatabaseSync[] = [];
after(() => {
  for (const d of acikBaglantilar) d.close();
  rmSync(kok, { recursive: true, force: true });
});

interface CrZiyaret {
  url: string;
  an_ms: number;
  gecis?: number;
  /** visit_source.source; 0 = eşitlendi. */
  kaynak?: number;
  guid?: string;
}

/** Chromium `History`. `eski`: `visit_source` tablosu ve `originator_cache_guid` sütunu yok. */
function chromium(klasor: string, ziyaretler: readonly CrZiyaret[], eski = false): string {
  mkdirSync(klasor, { recursive: true });
  const yol = join(klasor, "History");
  const db = new DatabaseSync(yol);
  db.exec(`CREATE TABLE urls(id INTEGER PRIMARY KEY, url LONGVARCHAR, title LONGVARCHAR, visit_count INTEGER, typed_count INTEGER, last_visit_time INTEGER, hidden INTEGER);
    CREATE TABLE visits(id INTEGER PRIMARY KEY, url INTEGER NOT NULL, visit_time INTEGER NOT NULL, from_visit INTEGER, transition INTEGER DEFAULT 0 NOT NULL,
      visit_duration INTEGER DEFAULT 0 NOT NULL${eski ? "" : ", originator_cache_guid TEXT"});
    CREATE INDEX visits_time_index ON visits (visit_time);
    ${eski ? "" : "CREATE TABLE visit_source(id INTEGER PRIMARY KEY, source INTEGER NOT NULL);"}
    PRAGMA journal_mode = TRUNCATE;`);
  for (const [i, z] of ziyaretler.entries()) {
    db.prepare("INSERT INTO urls(id, url, title) VALUES (?, ?, ?)").run(i + 1, z.url, `${BASLIK} ${i}`);
    if (eski) db.prepare("INSERT INTO visits(id, url, visit_time, transition) VALUES (?, ?, ?, ?)").run(i + 1, i + 1, crZaman(z.an_ms), z.gecis ?? 0x30000000);
    else db.prepare("INSERT INTO visits(id, url, visit_time, transition, originator_cache_guid) VALUES (?, ?, ?, ?, ?)").run(i + 1, i + 1, crZaman(z.an_ms), z.gecis ?? 0x30000000, z.guid ?? "");
    if (!eski && z.kaynak !== undefined) db.prepare("INSERT INTO visit_source(id, source) VALUES (?, ?)").run(i + 1, z.kaynak);
  }
  db.close();
  return yol;
}

const ozet = (yol: string) => ({ hash: createHash("sha256").update(readFileSync(yol)).digest("hex"), mtime: statSync(yol).mtimeMs });

// --- Uydurma makine ---------------------------------------------------------------------------
const CR = join(L, "Google", "Chrome", "User Data");
const crVarsayilan = chromium(join(CR, "Default"), [
  { url: "https://www.ornek.com/yol?jeton=GIZLI", an_ms: T0 + DK },
  { url: "https://www.google.com/search?q=kedi", an_ms: T0 + 2 * DK, gecis: (0x80000000 | 0x20000000 | 0x5) | 0 },
  { url: "https://telefonda.com/", an_ms: T0 + 3 * DK, kaynak: 0 },
  { url: "https://baska-cihaz.com/", an_ms: T0 + 4 * DK, guid: "guid-1" },
  { url: "https://eski.com/", an_ms: T0 - 10 * DK },
]);
chromium(join(CR, "Profile 3"), [{ url: "https://ikinci.org/", an_ms: T0 + DK }]);
chromium(join(CR, "Guest Profile"), [{ url: "https://misafir.com/", an_ms: T0 + DK }]);
chromium(join(CR, "System Profile"), [{ url: "https://sistem.com/", an_ms: T0 + DK }]);
mkdirSync(join(CR, "Crashpad"), { recursive: true }); // profil olmayan klasör
chromium(join(L, "Microsoft", "Edge", "User Data", "Default"), [{ url: "https://edge-eski.net/", an_ms: T0 + DK }], true);
chromium(join(R, "Opera Software", "Opera Stable"), [{ url: "https://opera-kok.com/", an_ms: T0 + DK }]);
// Bozuk dosya ve tanınmayan şema.
mkdirSync(join(L, "BraveSoftware", "Brave-Browser", "User Data", "Default"), { recursive: true });
writeFileSync(join(L, "BraveSoftware", "Brave-Browser", "User Data", "Default", "History"), "bu bir sqlite dosyasi degil".repeat(100));
{
  mkdirSync(join(L, "Vivaldi", "User Data", "Default"), { recursive: true });
  const db = new DatabaseSync(join(L, "Vivaldi", "User Data", "Default", "History"));
  db.exec("CREATE TABLE baska(x)");
  db.close();
}
// Firefox: WAL kipinde, açık bağlantının diske boşaltmadığı yazmalarla (tarayıcı açıkken).
const FF = join(R, "Mozilla", "Firefox", "Profiles", "abcd1234.default-release");
mkdirSync(FF, { recursive: true });
const ffDb = new DatabaseSync(join(FF, "places.sqlite"));
acikBaglantilar.push(ffDb);
ffDb.exec(`PRAGMA journal_mode = WAL; PRAGMA wal_autocheckpoint = 0;
  CREATE TABLE moz_places(id INTEGER PRIMARY KEY, url LONGVARCHAR, title LONGVARCHAR, rev_host LONGVARCHAR);
  CREATE TABLE moz_historyvisits(id INTEGER PRIMARY KEY, from_visit INTEGER, place_id INTEGER, visit_date INTEGER, visit_type INTEGER, session INTEGER, source INTEGER DEFAULT 0 NOT NULL);`);
/** Firefox ziyareti; `kaynak` `moz_historyvisits.source` (0 kendiliğinden, 1 sponsorlu, 4 eşitlendi). */
const ffEkle = (id: number, url: string, an: number, tur: number, kaynak = 0): void => {
  ffDb.prepare("INSERT INTO moz_places(id, url, title) VALUES (?, ?, ?)").run(id, url, BASLIK);
  ffDb.prepare("INSERT INTO moz_historyvisits(id, place_id, visit_date, visit_type, source) VALUES (?, ?, ?, ?, ?)").run(id, id, BigInt(an) * 1000n, tur, kaynak);
};
ffEkle(1, "https://duckduckgo.com/?q=firefox+aramasi", T0 + DK, 2);
ffEkle(2, "https://sponsorlu.com/", T0 + 2 * DK, 1, 1);
ffEkle(3, "https://gomulu.com/", T0 + 3 * DK, 4);
ffEkle(4, "https://eslenmis.com/", T0 + 4 * DK, 1, 4);

const ortam = { LOCALAPPDATA: L, APPDATA: R };

describe("kulis gerçek geçmiş portu (sahte profillerle)", () => {
  const gecmis = gecmisKur({ ortam, kopyaKoku });

  it("profiller: bilinen tarayıcılar, profil klasörleri ve Opera'nın kök düzeni; misafir ve sistem profili yok", async () => {
    const p = await gecmis.profiller();
    assert.deepEqual(p.map((x) => x.anahtar).sort(), [
      "brave/Default",
      "chrome/Default",
      "chrome/Profile 3",
      "edge/Default",
      "firefox/abcd1234.default-release",
      "opera/(kok)",
      "vivaldi/Default",
    ]);
    assert.ok(p.every((x) => x.boyut > 0 && x.degisme_ms > 0));
    assert.equal(p.find((x) => x.anahtar.startsWith("firefox"))?.aile, "firefox");
    // Anahtar kullanıcı yolu taşımaz.
    assert.ok(p.every((x) => !x.anahtar.includes(kok) && !x.anahtar.includes("\\")));
  });

  it("Chromium: an, geçiş (işaretli 32 bit), eşitlenen ziyaret; sayfa başlığı okunmaz; profil dosyası değişmez", async () => {
    const once = ozet(crVarsayilan);
    const listeOnce = readdirSync(join(CR, "Default")).sort();
    await gecmis.profiller();
    const o = await gecmis.oku("chrome/Default", 0, T0, 100);
    assert.equal(o.durum, "tamam");
    if (o.durum !== "tamam") return;
    assert.deepEqual(
      o.satirlar.map((s: GecmisSatiri) => [s.id, s.an_ms - T0, s.disaridan]),
      [[1, DK, false], [2, 2 * DK, false], [3, 3 * DK, true], [4, 4 * DK, true]],
    );
    assert.equal(o.satirlar[1]?.gecis, (0x80000000 | 0x20000000 | 0x5) | 0);
    assert.equal(o.enBuyukId, 5);
    assert.equal(JSON.stringify(o).includes(BASLIK), false);
    assert.deepEqual(ozet(crVarsayilan), once);
    assert.deepEqual(readdirSync(join(CR, "Default")).sort(), listeOnce);
    assert.deepEqual(readdirSync(kopyaKoku), []);
  });

  it("imleç ve sınır: sonraId, enErkenMs ve azami uygulanır", async () => {
    await gecmis.profiller();
    const o = await gecmis.oku("chrome/Default", 1, T0, 2);
    assert.deepEqual(o.durum === "tamam" && o.satirlar.map((s) => s.id), [2, 3]);
    const hepsi = await gecmis.oku("chrome/Default", 0, 0, 100);
    assert.deepEqual(hepsi.durum === "tamam" && hepsi.satirlar.map((s) => s.id), [1, 2, 3, 4, 5]);
  });

  it("eski Chromium şeması (eşitleme sütunları yok) ve Opera kök düzeni okunur", async () => {
    await gecmis.profiller();
    const e = await gecmis.oku("edge/Default", 0, T0, 100);
    assert.deepEqual(e.durum === "tamam" && e.satirlar.map((s) => [s.url, s.disaridan]), [["https://edge-eski.net/", false]]);
    const op = await gecmis.oku("opera/(kok)", 0, T0, 100);
    assert.deepEqual(op.durum === "tamam" && op.satirlar.length, 1);
  });

  it("Firefox: tarayıcı açıkken (diske boşaltılmamış WAL) okunur; eşitlenen (4) ve sponsorlu (1) ziyaret işaretlenir; dosyalar değişmez", async () => {
    const listeOnce = readdirSync(FF).sort();
    const once = ozet(join(FF, "places.sqlite"));
    await gecmis.profiller();
    const o = await gecmis.oku("firefox/abcd1234.default-release", 0, T0, 100);
    assert.equal(o.durum, "tamam");
    if (o.durum !== "tamam") return;
    assert.deepEqual(o.satirlar.map((s) => [s.id, s.an_ms - T0, s.gecis, s.disaridan]), [
      [1, DK, 2, false],
      [2, 2 * DK, 1, true],
      [3, 3 * DK, 4, false],
      [4, 4 * DK, 1, true],
    ]);
    assert.equal(JSON.stringify(o).includes(BASLIK), false);
    assert.deepEqual(readdirSync(FF).sort(), listeOnce);
    assert.deepEqual(ozet(join(FF, "places.sqlite")), once);
    assert.deepEqual(readdirSync(kopyaKoku), []);
  });

  it("bozuk dosya ve tanınmayan şema: okunamadı, neden yalnız kod ya da sınıf (yol yok); kopya kalmaz", async () => {
    await gecmis.profiller();
    const b = await gecmis.oku("brave/Default", 0, 0, 100);
    assert.equal(b.durum, "okunamadi");
    if (b.durum === "okunamadi") {
      assert.ok(b.neden.length > 0 && b.neden.length <= 40);
      assert.equal(/[\\/:]/.test(b.neden), false, b.neden);
    }
    const v = await gecmis.oku("vivaldi/Default", 0, 0, 100);
    assert.deepEqual(v, { durum: "okunamadi", neden: "sema" });
    assert.deepEqual(readdirSync(kopyaKoku), []);
  });

  it("bilinmeyen anahtar, kaybolan dosya ve tarayıcısız makine", async () => {
    await gecmis.profiller();
    assert.deepEqual(await gecmis.oku("chrome/Yok", 0, 0, 10), { durum: "yok" });
    assert.deepEqual(await gecmis.oku("../../etc", 0, 0, 10), { durum: "yok" });
    const gecici = join(CR, "Profile 9");
    chromium(gecici, [{ url: "https://x.com/", an_ms: T0 }]);
    await gecmis.profiller();
    rmSync(gecici, { recursive: true, force: true });
    assert.deepEqual(await gecmis.oku("chrome/Profile 9", 0, 0, 10), { durum: "yok" });
    assert.deepEqual(await gecmisKur({ ortam: {}, kopyaKoku }).profiller(), []);
    assert.deepEqual(await gecmisKur({ ortam: { LOCALAPPDATA: join(kok, "yok"), APPDATA: "" }, kopyaKoku }).profiller(), []);
  });

  it("bağlantı olan geçmiş dosyası profil sayılmaz (başka dosyayı kopyalatamaz)", async (t) => {
    const klasor = join(CR, "Profile 7");
    mkdirSync(klasor, { recursive: true });
    try {
      symlinkSync(crVarsayilan, join(klasor, "History"), "file");
    } catch {
      rmSync(klasor, { recursive: true, force: true });
      t.skip("bu makinede sembolik bağlantı kurulamıyor");
      return;
    }
    try {
      const p = await gecmis.profiller();
      assert.equal(p.some((x) => x.anahtar === "chrome/Profile 7"), false);
      assert.deepEqual(await gecmis.oku("chrome/Profile 7", 0, 0, 10), { durum: "yok" });
    } finally {
      rmSync(klasor, { recursive: true, force: true });
    }
  });

  it("sınırdan büyük geçmiş dosyası kopyalanmaz: okunamadı (boyut), kopya kalmaz", async () => {
    const kucuk = gecmisKur({ ortam, kopyaKoku, azamiBayt: 1024 });
    await kucuk.profiller();
    assert.deepEqual(await kucuk.oku("chrome/Default", 0, 0, 10), { durum: "okunamadi", neden: "boyut" });
    assert.deepEqual(readdirSync(kopyaKoku), []);
  });

  it("görünüm (view) olan 'visits' tablo sayılmaz: okunamadı (şema)", async () => {
    const L2 = join(kok, "L2");
    const klasor = join(L2, "Chromium", "User Data", "Default");
    mkdirSync(klasor, { recursive: true });
    const db = new DatabaseSync(join(klasor, "History"));
    db.exec(`CREATE TABLE urls(id INTEGER PRIMARY KEY, url TEXT);
      CREATE TABLE v0(id INTEGER PRIMARY KEY, url INTEGER, visit_time INTEGER, transition INTEGER);
      CREATE VIEW visits AS SELECT * FROM v0;`);
    db.close();
    const g2 = gecmisKur({ ortam: { LOCALAPPDATA: L2 }, kopyaKoku });
    await g2.profiller();
    assert.deepEqual(await g2.oku("chromium/Default", 0, 0, 10), { durum: "okunamadi", neden: "sema" });
  });

  it("Firefox: yalnız WAL'a yazılan yeni ziyaret de profili 'değişti' gösterir (okuma ertelenmez)", async () => {
    const anahtar = "firefox/abcd1234.default-release";
    const once = (await gecmis.profiller()).find((x) => x.anahtar === anahtar);
    ffEkle(5, "https://yeni-ziyaret.com/", T0 + 5 * DK, 1);
    const sonra = (await gecmis.profiller()).find((x) => x.anahtar === anahtar);
    assert.ok(once !== undefined && sonra !== undefined);
    assert.notDeepEqual([sonra.degisme_ms, sonra.boyut], [once.degisme_ms, once.boyut]);
  });
});
