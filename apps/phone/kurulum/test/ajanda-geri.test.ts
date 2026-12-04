/**
 * ajanda-geri.ts testleri: geri almada ajanda sürümü koruması (AJANDA.md "Geri alma kısıtı").
 * Her test os.tmpdir() altında sahte sürüm dizini ve geçici eren.db kurar; canlı veri köküne dokunmaz.
 */
import { test } from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { DatabaseSync } from "node:sqlite";
import { ajandaGeriAlmaUyarisi, ajandaSurumuOku, bildirimYoluOku, depoyuDenetle, eskiSurumunSorunlari } from "../ajanda-geri.ts";
import { AJANDA_GOVDE_SEMALARI } from "../../protocol/src/ajanda.ts";

const kokler: string[] = [];
const gecici = (onek: string): string => {
  const d = fs.realpathSync(fs.mkdtempSync(path.join(os.tmpdir(), `eren-ajgeri-${onek}-`)));
  kokler.push(d);
  return d;
};
const temizle = (): void => {
  while (kokler.length > 0) fs.rmSync(kokler.pop() as string, { recursive: true, force: true });
};

/** v2 ve v3 şemasına uyan kayıt (protokol vektörü). */
const v2Kaydi = (): Record<string, unknown> => ({
  kayit_id: "k_dis01",
  revizyon: 12,
  tur: "randevu",
  baslik: "Dişçi",
  zaman: { kesinlik: "an", tarih: "2026-11-26", saat: "15:00", saat_dilimi: "Europe/Istanbul", ifade: "yarın 3'te" },
  hatirlatmalar: [{ tur: "once", dk: 60 }],
  ornekler: [],
  durum: "acik",
  taslak: false,
  silindi: false,
  elle_alanlar: [],
  kaynak: { yol: "elle", tur_kokeni: "insan", device_id: "d_telefon01" },
  olusturma_ms: 1795000000000,
  guncelleme_ms: 1795000000000,
});
const v3Kaydi = (kayit_id: string): Record<string, unknown> => ({ ...v2Kaydi(), kayit_id, bolge: "market", simge: "alisveris" });

/** Bildirim yolundan önceki (3f02bfc..eab23ab^) ve sonraki `KAYNAK_YOLLARI` satırı, kaynaktaki biçimiyle. */
const ESKI_YOLLAR = 'export const KAYNAK_YOLLARI = ["sohbet_araci", "pc_araci", "arka_plan", "sesli_not", "elle"] as const;\n';
const YENI_YOLLAR = 'export const KAYNAK_YOLLARI = ["sohbet_araci", "pc_araci", "arka_plan", "sesli_not", "elle", "bildirim"] as const;\n';

/** Sahte sürüm dizini; `bildirim` verilirse `protocol/src/ajanda.ts` de yazılır (`null`: dosya yok). */
const surumDizini = (ajandaSurumu: number | null, bildirim: boolean | null = ajandaSurumu === 3 ? true : null): string => {
  const d = gecici("surum");
  fs.mkdirSync(path.join(d, "protocol", "src"), { recursive: true });
  const govde = ajandaSurumu === null ? "export const SOHBET_SURUMU = 4 as const;\n" : `export const AJANDA_SURUMU = ${ajandaSurumu} as const;\n`;
  fs.writeFileSync(path.join(d, "protocol", "src", "sinirlar.ts"), `/** sahte */\n${govde}`);
  if (bildirim !== null) fs.writeFileSync(path.join(d, "protocol", "src", "ajanda.ts"), `/** sahte */\n${bildirim ? YENI_YOLLAR : ESKI_YOLLAR}`);
  return d;
};

/** Servisin tablosunun (depo.ts ek göç 6) okunan sütunlarıyla geçici depo; WAL kipinde, servis gibi. */
const depoKur = (kayitlar: readonly Record<string, unknown>[], acikKalsin = false): { yol: string; db: DatabaseSync | null } => {
  const yol = path.join(gecici("vt"), "eren.db");
  const db = new DatabaseSync(yol);
  db.exec("PRAGMA journal_mode = WAL");
  db.exec(`CREATE TABLE ajanda_kayitlari (kayit_id TEXT PRIMARY KEY, revizyon INTEGER NOT NULL, olusturma_rev INTEGER NOT NULL,
    tekil_anahtar TEXT, tur TEXT NOT NULL, durum TEXT NOT NULL, silindi INTEGER NOT NULL, veri TEXT NOT NULL) STRICT`);
  const ekle = db.prepare("INSERT INTO ajanda_kayitlari VALUES (?, ?, ?, NULL, ?, ?, ?, ?)");
  kayitlar.forEach((k, i) => ekle.run(String(k.kayit_id), i + 1, i + 1, String(k.tur), String(k.durum), k.silindi === true ? 1 : 0, JSON.stringify(k)));
  if (!acikKalsin) {
    db.close();
    return { yol, db: null };
  }
  return { yol, db };
};

test("örnek kayıtlar: v2 kaydı iki şemaya uyar, v3 kaydı yalnız v3'e", () => {
  assert.equal(AJANDA_GOVDE_SEMALARI[2].Kaydi.safeParse(v2Kaydi()).success, true);
  assert.equal(AJANDA_GOVDE_SEMALARI[3].Kaydi.safeParse(v3Kaydi("k_v3")).success, true);
  assert.equal(AJANDA_GOVDE_SEMALARI[2].Kaydi.safeParse(v3Kaydi("k_v3")).success, false);
});

test("ajandaSurumuOku: sinirlar.ts metninden; sabitsiz dosya ajanda öncesi; dosya yoksa ya da biçim tanınmazsa okunamadı", () => {
  try {
    assert.deepEqual(ajandaSurumuOku(surumDizini(2)), { tur: "surum", surum: 2 });
    assert.deepEqual(ajandaSurumuOku(surumDizini(null)), { tur: "ajandasiz" });
    assert.deepEqual(ajandaSurumuOku(gecici("bos")), { tur: "okunamadi", sebep: "protocol/src/sinirlar.ts yok" });
    const bicim = surumDizini(null);
    fs.writeFileSync(path.join(bicim, "protocol", "src", "sinirlar.ts"), "export const AJANDA_SURUMU: number = 2;\n");
    assert.equal(ajandaSurumuOku(bicim).tur, "okunamadi");
  } finally {
    temizle();
  }
});

test("eskiSurumunSorunlari: v2'de v3 alanlarını, v1'de gun_bolumu'nu adlandırır; güncel sürümde boş", () => {
  assert.deepEqual(eskiSurumunSorunlari(v2Kaydi(), 2), []);
  assert.deepEqual(eskiSurumunSorunlari(v3Kaydi("k"), 2), ["bolge", "simge"]);
  assert.deepEqual(eskiSurumunSorunlari(v3Kaydi("k"), 3), []);
  const bolumlu = { ...v2Kaydi(), zaman: { kesinlik: "gun", tarih: "2026-11-26", gun_bolumu: "sabah", saat_dilimi: "Europe/Istanbul" } };
  assert.equal(AJANDA_GOVDE_SEMALARI[2].Kaydi.safeParse(bolumlu).success, true, "örnek v2'de geçerli olmalı");
  assert.deepEqual(eskiSurumunSorunlari(bolumlu, 2), []);
  assert.deepEqual(eskiSurumunSorunlari(bolumlu, 1), ["zaman.gun_bolumu"]);
});

test("depoyuDenetle: v3 kayıt (silinmiş dahil) sayılır; depo ya da tablo yoksa uyumlu; salt okur", () => {
  try {
    const { yol } = depoKur([v2Kaydi(), v3Kaydi("k_a"), { ...v3Kaydi("k_b"), silindi: true }]);
    const once = fs.readFileSync(yol);
    const d = depoyuDenetle(yol, 2);
    assert.deepEqual(d, { tur: "uyumsuz", toplam: 3, adet: 2, silinmis: 1, bildirimli: 0, alanlar: ["bolge", "simge"] });
    assert.deepEqual(depoyuDenetle(yol, 3), { tur: "uyumlu", toplam: 0 }, "güncel sürüm depo açmadan uyumlu");
    assert.deepEqual(fs.readFileSync(yol), once, "depo değişmemeli");

    assert.deepEqual(depoyuDenetle(depoKur([v2Kaydi()]).yol, 2), { tur: "uyumlu", toplam: 1 });
    assert.deepEqual(depoyuDenetle(path.join(gecici("yok"), "eren.db"), 2), { tur: "uyumlu", toplam: 0 });

    const tablosuz = path.join(gecici("tablosuz"), "eren.db");
    new DatabaseSync(tablosuz).close();
    assert.deepEqual(depoyuDenetle(tablosuz, 2), { tur: "uyumlu", toplam: 0 });

    const bozuk = path.join(gecici("bozuk"), "eren.db");
    fs.writeFileSync(bozuk, "veritabanı değil".repeat(100));
    assert.equal(depoyuDenetle(bozuk, 2).tur, "okunamadi");
  } finally {
    temizle();
  }
});

test("depoyuDenetle: servis depoyu açık tutarken (WAL, yazılmamış satır) de okur", () => {
  try {
    const { yol, db } = depoKur([v2Kaydi()], true);
    assert.ok(db !== null);
    try {
      db.prepare("INSERT INTO ajanda_kayitlari VALUES ('k_yeni', 99, 99, NULL, 'gorev', 'acik', 0, ?)").run(JSON.stringify(v3Kaydi("k_yeni")));
      const d = depoyuDenetle(yol, 2);
      assert.equal(d.tur, "uyumsuz");
      assert.equal(d.tur === "uyumsuz" ? d.adet : -1, 1);
      // okuyucu yazıcıyı kilitlemez
      db.prepare("UPDATE ajanda_kayitlari SET revizyon = 100 WHERE kayit_id = 'k_yeni'").run();
    } finally {
      db.close();
    }
  } finally {
    temizle();
  }
});

test("ajandaGeriAlmaUyarisi: v3 kayıt varken v2'ye dönüş uyarır; yokken, aynı sürümde ve ajanda öncesinde susar", () => {
  try {
    const v3li = depoKur([v2Kaydi(), v3Kaydi("k_a")]).yol;
    const u = ajandaGeriAlmaUyarisi("abc1234", surumDizini(2), v3li);
    assert.ok(u !== null);
    assert.match(u, /abc1234, ajanda v2/);
    assert.match(u, /2 ajanda kaydından 1'ini çözemez/);
    assert.match(u, /alanlar: bolge, simge/);
    assert.match(u, /ic_hata/);
    assert.match(u, /ajanda v3 servisine dönülene kadar/);
    // eski servisteki gerçek davranış: kalıcı ret, ileri sürümde de aynı ret, düzenleme ret listesinde
    assert.match(u, /tutarsiz_kayit ile kalıcı reddedilir/);
    assert.match(u, /aynı islem_id bu reddi alır/);
    assert.match(u, /kaybolmaz: telefonun ret listesine ve düzeltme formuna düşer/);
    assert.doesNotMatch(u, /kayıp yok|veri bozulmaz/);

    assert.equal(ajandaGeriAlmaUyarisi("abc1234", surumDizini(2), depoKur([v2Kaydi()]).yol), null);
    assert.equal(ajandaGeriAlmaUyarisi("abc1234", surumDizini(3), v3li), null);
    assert.equal(ajandaGeriAlmaUyarisi("abc1234", surumDizini(null), v3li), null);

    const bozuk = path.join(gecici("bozuk"), "eren.db");
    fs.writeFileSync(bozuk, "veritabanı değil".repeat(100));
    assert.match(ajandaGeriAlmaUyarisi("abc1234", surumDizini(2), bozuk) ?? "", /denetlenemedi/);
  } finally {
    temizle();
  }
});

test("ajandaGeriAlmaUyarisi: ajanda sürümü okunamazsa (dosya yok, biçim değişmiş) denetimin yapılmadığını söyler", () => {
  try {
    const v2li = depoKur([v2Kaydi()]).yol;
    const yok = ajandaGeriAlmaUyarisi("abc1234", gecici("sinirsiz"), v2li);
    assert.ok(yok !== null);
    assert.match(yok, /^Uyarı: geri alınan sürümün \(abc1234\) ajanda sürümü okunamadı \(protocol\/src\/sinirlar\.ts yok\), ajanda denetimi yapılmadı/);
    const bicim = surumDizini(null);
    fs.writeFileSync(path.join(bicim, "protocol", "src", "sinirlar.ts"), "export const AJANDA_SURUMU = SURUM;\n");
    assert.match(ajandaGeriAlmaUyarisi("abc1234", bicim, v2li) ?? "", /ajanda sürümü okunamadı \(.*tanınmayan biçimde\), ajanda denetimi yapılmadı/);
  } finally {
    temizle();
  }
});

test("depoyuDenetle: servis kapalıyken salt okunur açılış boş -wal/-shm bırakır; servis sonra açınca zararsız (kullanır, kapanınca siler)", () => {
  try {
    const { yol } = depoKur([v2Kaydi(), v3Kaydi("k_a")]);
    const dizin = path.dirname(yol);
    const dosyalar = (): string[] => fs.readdirSync(dizin).sort();
    assert.deepEqual(dosyalar(), ["eren.db"], "servis temiz kapandı");
    const once = fs.readFileSync(yol);
    assert.equal(depoyuDenetle(yol, 2).tur, "uyumsuz");
    assert.deepEqual(dosyalar(), ["eren.db", "eren.db-shm", "eren.db-wal"]);
    assert.equal(fs.statSync(`${yol}-wal`).size, 0, "WAL boş: hiçbir şey yazılmadı");
    assert.deepEqual(fs.readFileSync(yol), once, "ana dosya değişmedi");
    // servis sonra açar, yazar, kapanır: artıkları kullanır ve siler
    const servis = new DatabaseSync(yol);
    servis.exec("PRAGMA journal_mode = WAL");
    servis.prepare("INSERT INTO ajanda_kayitlari VALUES ('k_s', 9, 9, NULL, 'gorev', 'acik', 0, ?)").run(JSON.stringify(v2Kaydi()));
    servis.close();
    assert.deepEqual(dosyalar(), ["eren.db"]);
    const d = depoyuDenetle(yol, 2);
    assert.equal(d.tur === "uyumsuz" ? d.toplam : -1, 3);
  } finally {
    temizle();
  }
});

// --- Bildirim yolu (AJANDA.md "Bildirim yolu"): ajanda sürümü artmadan gelen köken -------------------

const BILDIRIM_KAYNAGI = { yol: "bildirim", tur_kokeni: "sentetik", device_id: "d_telefon01" };
const bildirimKaydi = (kayit_id: string, yama: Record<string, unknown> = {}): Record<string, unknown> => ({
  ...v2Kaydi(),
  kayit_id,
  baslik: "Ayşe ile yemek",
  aciklama: "Bildirimden eklendi · WhatsApp · Ayşe · 13:52",
  kaynak: BILDIRIM_KAYNAGI,
  ...yama,
});

/** Servisin geçmiş tablosu (depo.ts) ve satırları: `[kayit_id, yazar.yol]`; `null` yol geçersiz JSON satırıdır. */
const gecmisKur = (yol: string, satirlar: readonly (readonly [string, string | null])[]): void => {
  const db = new DatabaseSync(yol);
  db.exec("CREATE TABLE ajanda_gecmisi (rev INTEGER PRIMARY KEY AUTOINCREMENT, kayit_id TEXT NOT NULL, ts_ms INTEGER NOT NULL, veri TEXT NOT NULL) STRICT");
  const ekle = db.prepare("INSERT INTO ajanda_gecmisi (kayit_id, ts_ms, veri) VALUES (?, 1, ?)");
  for (const [id, y] of satirlar) {
    const yazar = y === "bildirim" ? BILDIRIM_KAYNAGI : { yol: y, tur_kokeni: "insan", device_id: "d_telefon01" };
    ekle.run(id, y === null ? "{bozuk" : JSON.stringify({ ts_ms: 1, islem: "ekle", yazar, onceki: {}, sonraki: {} }));
  }
  db.close();
};

test("bildirimYoluOku: KAYNAK_YOLLARI metninden; kaynak ağacının kendisi bilir; dosya yoksa ya da biçim tanınmazsa okunamadı", () => {
  try {
    assert.deepEqual(bildirimYoluOku(path.join(import.meta.dirname, "..", "..")), { tur: "biliyor" }, "gerçek kaynak biçimi");
    assert.deepEqual(bildirimYoluOku(surumDizini(3, true)), { tur: "biliyor" });
    assert.deepEqual(bildirimYoluOku(surumDizini(3, false)), { tur: "bilmiyor" });
    assert.deepEqual(bildirimYoluOku(surumDizini(3, null)), { tur: "okunamadi", sebep: "protocol/src/ajanda.ts yok" });
    const bicim = surumDizini(3, null);
    fs.writeFileSync(path.join(bicim, "protocol", "src", "ajanda.ts"), "export const KAYNAK_YOLLARI = YOLLAR;\n");
    assert.equal(bildirimYoluOku(bicim).tur, "okunamadi");
  } finally {
    temizle();
  }
});

test("eskiSurumunSorunlari: bildirim kökeni kaynak protokolün eski şemalarından geçer, bilmeyen sürümde kaynak.yol sorunudur", () => {
  const k = bildirimKaydi("k_b");
  assert.equal(AJANDA_GOVDE_SEMALARI[3].Kaydi.safeParse(k).success, true, "örnek güncel şemada geçerli olmalı");
  assert.equal(AJANDA_GOVDE_SEMALARI[2].Kaydi.safeParse(k).success, true, "kaynağın v2 şeması kökü bilir: şema denetimi yetmez");
  assert.deepEqual(eskiSurumunSorunlari(k, 3), []);
  assert.deepEqual(eskiSurumunSorunlari(k, 3, false), ["kaynak.yol"]);
  assert.deepEqual(eskiSurumunSorunlari(k, 2, false), ["kaynak.yol"]);
  assert.deepEqual(eskiSurumunSorunlari({ ...k, bolge: "market" }, 2, false), ["bolge", "kaynak.yol"]);
  assert.deepEqual(eskiSurumunSorunlari(v2Kaydi(), 3, false), []);
});

test("depoyuDenetle: bildirim yolunu bilmeyen sürümde kaynağı ya da geçmiş yazarı bildirim olan kayıt (silinmiş dahil) sayılır", () => {
  try {
    const { yol } = depoKur([v2Kaydi(), bildirimKaydi("k_b1"), bildirimKaydi("k_b2", { silindi: true }), { ...v2Kaydi(), kayit_id: "k_g" }]);
    gecmisKur(yol, [["k_b1", "bildirim"], ["k_g", "bildirim"], ["k_g", "elle"], ["k_dis01", "elle"], ["k_dis01", null], ["k_yok", "bildirim"]]);
    const once = fs.readFileSync(yol);
    assert.deepEqual(depoyuDenetle(yol, 3, false), {
      tur: "uyumsuz",
      toplam: 4,
      adet: 3,
      silinmis: 1,
      bildirimli: 3,
      alanlar: ["gecmis.yazar.yol", "kaynak.yol"],
    });
    assert.deepEqual(depoyuDenetle(yol, 3), { tur: "uyumlu", toplam: 0 }, "bilen güncel sürüm depo açmadan uyumlu");
    assert.deepEqual(depoyuDenetle(yol, 2), { tur: "uyumlu", toplam: 4 }, "yalnız şema denetimi bildirimi görmez");
    assert.deepEqual(fs.readFileSync(yol), once, "depo değişmemeli");
    // Geçmiş tablosu yoksa yalnız kayıtlar.
    assert.deepEqual(depoyuDenetle(depoKur([bildirimKaydi("k_b")]).yol, 3, false), {
      tur: "uyumsuz",
      toplam: 1,
      adet: 1,
      silinmis: 0,
      bildirimli: 1,
      alanlar: ["kaynak.yol"],
    });
    assert.deepEqual(depoyuDenetle(depoKur([v2Kaydi()]).yol, 3, false), { tur: "uyumlu", toplam: 1 });
  } finally {
    temizle();
  }
});

test("ajandaGeriAlmaUyarisi: bildirim kaydı varken bildirim yolunu bilmeyen sürüme (aynı ajanda sürümü ya da v2) dönüş uyarır", () => {
  try {
    const { yol } = depoKur([v2Kaydi(), bildirimKaydi("k_b1"), bildirimKaydi("k_b2", { silindi: true })]);
    gecmisKur(yol, [["k_b1", "bildirim"]]);
    const u = ajandaGeriAlmaUyarisi("eab0000", surumDizini(3, false), yol);
    assert.ok(u !== null, "aynı ajanda sürümünde de uyarmalı");
    assert.match(u, /eab0000, ajanda v3\) depodaki 3 ajanda kaydından 2'ini çözemez, 1'i silinmiş, 2'i bildirim kökenli/);
    assert.match(u, /alanlar: gecmis\.yazar\.yol, kaynak\.yol/);
    assert.match(u, /ic_hata/);
    assert.match(u, /bildirim yolunu bilen ajanda v3 servisine dönülene kadar/);
    assert.match(u, /tutarsiz_kayit ile kalıcı reddedilir/);
    assert.match(u, /bildirim kökeni kayıttan kaldırılamaz/);
    assert.match(u, /fiş kipine düşürür\.$/);

    const v2 = ajandaGeriAlmaUyarisi("abc1234", surumDizini(2), depoKur([v2Kaydi(), bildirimKaydi("k_b")]).yol);
    assert.ok(v2 !== null, "v2 bildirim yolunu bilmez");
    assert.match(v2, /ajanda v2\) depodaki 2 ajanda kaydından 1'ini çözemez, 1'i bildirim kökenli \(alanlar: kaynak\.yol\)/);

    assert.equal(ajandaGeriAlmaUyarisi("eab0000", surumDizini(3, true), yol), null, "bilen sürüm");
    assert.equal(ajandaGeriAlmaUyarisi("eab0000", surumDizini(3, false), depoKur([v2Kaydi()]).yol), null, "bildirim kaydı yok");

    const bilinmez = ajandaGeriAlmaUyarisi("eab0000", surumDizini(3, null), yol);
    assert.match(bilinmez ?? "", /^Uyarı: geri alınan sürümün \(eab0000, ajanda v3\) bildirim yolunu bilip bilmediği okunamadı \(protocol\/src\/ajanda\.ts yok\), ajanda denetimi yapılmadı/);

    // Bildirim kaydı olmadan v2'ye dönüşte metin eskisi gibi: bildirim anılmaz.
    const v3li = ajandaGeriAlmaUyarisi("abc1234", surumDizini(2), depoKur([v2Kaydi(), v3Kaydi("k_a")]).yol) ?? "";
    assert.match(v3li, /\(alanlar: bolge, simge\): eski servis ajanda tam telafisini ic_hata ile keser, telefonun ajanda eşitlemesi ajanda v3 servisine/);
    assert.doesNotMatch(v3li, /bildirim/);
  } finally {
    temizle();
  }
});
