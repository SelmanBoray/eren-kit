/**
 * Geri almada ajanda sürümü koruması (docs/AJANDA.md "Geri alma kısıtı", "Sürüm uyumu" kural 8).
 *
 * Eski ajanda sürümünün servisi depodaki kaydı şemasız okur (depo.ts `ajandaKaydiSatiri`), ama kabloya
 * çıkan her kaydı ve değişiklik sonrası her kaydı kendi katı şemasıyla doğrular. Depoda o şemaya uymayan
 * (ör. v3 alanlı) kayıt varsa: (1) tam telafi bütün kayıtlar için `ic_hata` ile kesilir, telefonun
 * ajanda eşitlemesi yeniden bağlanma döngüsüne girer; (2) o kayda telefondan gelen işlem uygulanır, son
 * doğrulamada `tutarsiz_kayit` olur ve bu ret kalıcıdır (`ajanda_islemleri`, yalnız `ic_hata` geçicidir),
 * ileri sürüme dönülünce de aynı `islem_id` önbellekteki reddi alır; (3) düzenleme yine de kaybolmaz,
 * telefonun ret listesine ve düzeltme formuna düşer (`ajandaKuyrukKarari`). Depodaki satırlar bozulmaz.
 * Bu modül geri alınacak sürümün `AJANDA_SURUMU`'nu ve depoda o sürümün çözemeyeceği kayıt olup
 * olmadığını bulur, kurulum da buna göre uyarır.
 *
 * - Eski sürümün ajanda sürümü: `surumler/<sha>/protocol/src/sinirlar.ts` METİN olarak okunur (kod
 *   çalıştırılmaz, `sohbetSurumu` ile aynı düzen). Sabit 3f02bfc'den beri bu dosyadadır. Dosya yoksa ya
 *   da sabit tanınmayan biçimdeyse denetim yapılmaz ve bu açıkça söylenir; sabitin hiç geçmediği dosya
 *   ajanda öncesi sürümdür, uyarı yoktur.
 * - Eski sürümün kayıt şeması: kaynak ağacının protokolündeki `AJANDA_GOVDE_SEMALARI[eski].Kaydi`.
 *   Servisin eski bağlantılara indirdiği şema budur; kaynak protokol eski sürümleri birebir taşır.
 *   v1 tabloda yoktur: v2 şeması ve `zaman.gun_bolumu` yokluğu (v2'nin v1'e eklediği tek kayıt alanı).
 * - Bildirim yolu (`kaynak.yol:"bildirim"`, AJANDA.md "Bildirim yolu") ajanda sürümünü artırmadı: kaynak
 *   protokolün eski sürüm şemaları bu kökü bilir, eski servisin kodu bilmez. Bu yüzden ayrıca denetlenir:
 *   v3'ten eski sürüm bilmez; v3 ve sonrası için `surumler/<sha>/protocol/src/ajanda.ts`'in `KAYNAK_YOLLARI`
 *   dizisi METİN olarak okunur (`bildirimYoluOku`). Bilmeyen sürüme dönüşte kaynağı ya da bir geçmiş satırının
 *   yazarı `bildirim` olan her kayıt (silinmiş dahil) çözülemez sayılır; aynı ajanda sürümüne dönüş de buna dahildir.
 *   Kullanıcı bu kökeni kayıttan kaldıramaz, uyarı bunu ayrıca söyler.
 * - Depo: `eren.db` salt okunur açılır (`readOnly`, `busy_timeout`); göç çalışmaz, yazılmaz. WAL
 *   kipinde servis açıkken de kapalıyken de okunabilir, okuyucu yazıcıyı beklemez. Servis kapalıyken
 *   açılış boş `-wal` ve `-shm` bırakır (SQLite'ın WAL okuyucusu bunlarsız okuyamaz); zararsızdır: servis
 *   sonra açınca kullanır, kapanınca siler. `immutable=1` bunları yaratmaz ama WAL'ı hiç okumaz, çalışan
 *   servisin henüz aktarılmamış satırlarını kaçırır; kurulum denetimi servis başladıktan sonra yaptığı
 *   için kullanılmaz. Silinmiş kayıtlar da sayılır: tam telafide onlar da gider.
 */
import { existsSync, readFileSync } from "node:fs";
import { join } from "node:path";
import type { DatabaseSync as DatabaseSyncTipi } from "node:sqlite";
import { AJANDA_GOVDE_SEMALARI } from "../protocol/src/ajanda.ts";
import { AJANDA_SURUMLERI, AJANDA_SURUMU } from "../protocol/src/sinirlar.ts";

export type AjandaSurumuOkumasi =
  | { readonly tur: "surum"; readonly surum: number }
  /** `sinirlar.ts` var, `AJANDA_SURUMU` hiç geçmiyor: ajanda öncesi sürüm. */
  | { readonly tur: "ajandasiz" }
  /** Dosya yok ya da okunamadı, ya da sabit tanınmayan biçimde: denetim yapılamaz. */
  | { readonly tur: "okunamadi"; readonly sebep: string };

/** Sürüm dizinindeki `AJANDA_SURUMU`; fırlatmaz. */
export const ajandaSurumuOku = (surumDizini: string): AjandaSurumuOkumasi => {
  let metin: string;
  try {
    metin = readFileSync(join(surumDizini, "protocol", "src", "sinirlar.ts"), "utf8");
  } catch (e) {
    const kod = (e as NodeJS.ErrnoException | null)?.code;
    return { tur: "okunamadi", sebep: kod === "ENOENT" ? "protocol/src/sinirlar.ts yok" : `protocol/src/sinirlar.ts okunamadı (${kod ?? "?"})` };
  }
  const m = /^export const AJANDA_SURUMU\s*=\s*(\d+)/m.exec(metin);
  if (m?.[1] !== undefined) return { tur: "surum", surum: Number(m[1]) };
  if (!/\bAJANDA_SURUMU\b/.test(metin)) return { tur: "ajandasiz" };
  return { tur: "okunamadi", sebep: "sinirlar.ts'te AJANDA_SURUMU tanınmayan biçimde" };
};

/** Bildirim yolu (`bildirim` kökeni, AJANDA.md "Bildirim yolu") ajanda sürümü artırmadan geldi: ayrı okunur. */
export type BildirimYoluOkumasi =
  | { readonly tur: "biliyor" }
  | { readonly tur: "bilmiyor" }
  /** `protocol/src/ajanda.ts` yok, okunamadı ya da `KAYNAK_YOLLARI` tanınmayan biçimde: denetim yapılamaz. */
  | { readonly tur: "okunamadi"; readonly sebep: string };

/**
 * Sürüm dizinindeki servis `bildirim` kökenini biliyor mu: `protocol/src/ajanda.ts`'in `KAYNAK_YOLLARI`
 * dizisi METİN olarak okunur (kod çalıştırılmaz; dizi 3f02bfc'den beri bu biçimde). Bildirim yolu ajanda
 * sürümünü artırmadı (yetenekle açılır), bu yüzden `AJANDA_SURUMU` aynı (3) olan eski servis de onu bilmez:
 * katı `AjandaKaynagi`'sı `kaynak.yol:"bildirim"`'i ve geçmiş yazarını reddeder. Fırlatmaz.
 */
export const bildirimYoluOku = (surumDizini: string): BildirimYoluOkumasi => {
  let metin: string;
  try {
    metin = readFileSync(join(surumDizini, "protocol", "src", "ajanda.ts"), "utf8");
  } catch (e) {
    const kod = (e as NodeJS.ErrnoException | null)?.code;
    return { tur: "okunamadi", sebep: kod === "ENOENT" ? "protocol/src/ajanda.ts yok" : `protocol/src/ajanda.ts okunamadı (${kod ?? "?"})` };
  }
  const m = /^export const KAYNAK_YOLLARI\s*=\s*\[([^\]]*)\]/m.exec(metin);
  if (m?.[1] === undefined) return { tur: "okunamadi", sebep: "ajanda.ts'te KAYNAK_YOLLARI tanınmayan biçimde" };
  return /(["'])bildirim\1/.test(m[1]) ? { tur: "biliyor" } : { tur: "bilmiyor" };
};

/** Bildirim yolunu bilmeyen sürümün çözemediği alan yolları (`eskiSurumunSorunlari`, `depoyuDenetle`). */
export const BILDIRIM_KAYNAK_ALANI = "kaynak.yol";
export const BILDIRIM_GECMIS_ALANI = "gecmis.yazar.yol";

/**
 * Kaydı `surum` ajanda sürümünün kayıt şeması çözebilir mi. Çözemezse sorunlu alan yollarını döner
 * (ör. `bolge`, `zaman.gun_bolumu`, `kaynak.yol`), çözebilirse boş liste. Şema denetimi yalnız kaynak
 * protokolün en yeni sürümünden eski sürüm içindir (`surum` güncel ya da ileriyse şema sorunu yok sayılır).
 * `bildirimYolu` yanlışsa (sürüm bildirim yolundan eski) `kaynak.yol:"bildirim"` de sorundur; kaynak
 * protokolün eski sürüm şemaları bu kökü bilir, bu yüzden ayrıca denetlenir.
 */
export const eskiSurumunSorunlari = (kayit: unknown, surum: number, bildirimYolu = true): string[] => {
  const sorunlar = new Set<string>();
  if (!bildirimYolu && (kayit as { kaynak?: { yol?: unknown } } | null)?.kaynak?.yol === "bildirim") sorunlar.add(BILDIRIM_KAYNAK_ALANI);
  if (surum >= AJANDA_SURUMU) return [...sorunlar];
  const enEski = AJANDA_SURUMLERI[0];
  const semaSurumu = (surum < enEski ? enEski : surum) as keyof typeof AJANDA_GOVDE_SEMALARI;
  const r = AJANDA_GOVDE_SEMALARI[semaSurumu].Kaydi.safeParse(kayit);
  if (!r.success) {
    for (const i of r.error.issues) {
      const yol = i.path.map(String);
      if (i.code === "unrecognized_keys") for (const k of i.keys) sorunlar.add([...yol, k].join("."));
      else sorunlar.add(yol.length > 0 ? yol.join(".") : "kayıt");
    }
  }
  if (surum < 2) {
    const zaman = (kayit as { zaman?: unknown } | null)?.zaman;
    if (typeof zaman === "object" && zaman !== null && "gun_bolumu" in zaman) sorunlar.add("zaman.gun_bolumu");
  }
  return [...sorunlar].sort();
};

/**
 * `bildirimli`: uyumsuz kayıtlardan bildirim kökeni (kaydın kaynağı ya da bir geçmiş satırının yazarı)
 * yüzünden çözülemeyenler. Bu kökeni kullanıcı kayıttan kaldıramaz (kaynak doğarken yazılır, değişmez).
 */
export type DepoDenetimi =
  | { readonly tur: "uyumlu"; readonly toplam: number }
  | {
      readonly tur: "uyumsuz";
      readonly toplam: number;
      readonly adet: number;
      readonly silinmis: number;
      readonly bildirimli: number;
      readonly alanlar: readonly string[];
    }
  | { readonly tur: "okunamadi"; readonly sebep: string };

const sqliteAc = (yol: string): DatabaseSyncTipi => {
  // Tembel yükleme: kur.ts'i içe aktaran (eren.ts) her komut deneysel modülü yüklemesin.
  const { DatabaseSync } = process.getBuiltinModule("node:sqlite") as typeof import("node:sqlite");
  return new DatabaseSync(yol, { readOnly: true });
};

const tabloVar = (db: DatabaseSyncTipi, ad: string): boolean =>
  db.prepare("SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?").get(ad) !== undefined;

/**
 * Depodaki ajanda kayıtlarını `surum`'ün şemasıyla denetler; salt okur, fırlatmaz. Depo ya da tablo yoksa uyumlu.
 * `bildirimYolu` yanlışsa (geri alınan sürüm bildirim yolunu bilmiyor) ayrıca: kaynağı `bildirim` olan kayıt
 * (`kaynak.yol`) ve geçmişinde yazarı `bildirim` olan satır bulunan kayıt (`gecmis.yazar.yol`; eski servis
 * geçmiş sayfasını yollamadan önce kendi şemasıyla doğrular) çözülemez sayılır. Geçmişte yalnız depoda
 * satırı olan (silinmiş dahil) kayıt sayılır; geçerli JSON olmayan geçmiş satırı bu denetimin dışındadır.
 */
export const depoyuDenetle = (vtYolu: string, surum: number, bildirimYolu = true): DepoDenetimi => {
  if ((surum >= AJANDA_SURUMU && bildirimYolu) || !existsSync(vtYolu)) return { tur: "uyumlu", toplam: 0 };
  let db: DatabaseSyncTipi | null = null;
  try {
    db = sqliteAc(vtYolu);
    db.exec("PRAGMA busy_timeout = 5000");
    if (!tabloVar(db, "ajanda_kayitlari")) return { tur: "uyumlu", toplam: 0 };
    const alanlar = new Set<string>();
    /** Uyumsuz kayıt kimliği → silinmiş mi, bildirim yüzünden mi. */
    const uyumsuz = new Map<string, { silindi: boolean; bildirim: boolean }>();
    let toplam = 0;
    for (const satir of db.prepare("SELECT kayit_id, silindi, veri FROM ajanda_kayitlari").iterate()) {
      toplam += 1;
      let kayit: unknown;
      try {
        kayit = JSON.parse(String(satir.veri));
      } catch {
        kayit = null; // çözülemeyen satırı eski servis de çözemez
      }
      const s = kayit === null ? ["kayıt"] : eskiSurumunSorunlari(kayit, surum, bildirimYolu);
      if (s.length === 0) continue;
      uyumsuz.set(String(satir.kayit_id), { silindi: Number(satir.silindi) !== 0, bildirim: s.includes(BILDIRIM_KAYNAK_ALANI) });
      for (const a of s) alanlar.add(a);
    }
    if (!bildirimYolu && tabloVar(db, "ajanda_gecmisi")) {
      const sorgu =
        "SELECT g.kayit_id AS kayit_id, k.silindi AS silindi FROM (SELECT DISTINCT kayit_id FROM ajanda_gecmisi " +
        "WHERE json_valid(veri) AND json_extract(veri, '$.yazar.yol') = 'bildirim') g " +
        "JOIN ajanda_kayitlari k ON k.kayit_id = g.kayit_id";
      for (const satir of db.prepare(sorgu).iterate()) {
        const id = String(satir.kayit_id);
        alanlar.add(BILDIRIM_GECMIS_ALANI);
        const o = uyumsuz.get(id);
        if (o !== undefined) o.bildirim = true;
        else uyumsuz.set(id, { silindi: Number(satir.silindi) !== 0, bildirim: true });
      }
    }
    if (uyumsuz.size === 0) return { tur: "uyumlu", toplam };
    let silinmis = 0;
    let bildirimli = 0;
    for (const o of uyumsuz.values()) {
      if (o.silindi) silinmis += 1;
      if (o.bildirim) bildirimli += 1;
    }
    return { tur: "uyumsuz", toplam, adet: uyumsuz.size, silinmis, bildirimli, alanlar: [...alanlar].sort() };
  } catch (e) {
    return { tur: "okunamadi", sebep: (e instanceof Error ? e.message : String(e)).split(/\r?\n/)[0] ?? "" };
  } finally {
    try {
      db?.close();
    } catch {
      // kapanış hatası sonucu değiştirmez
    }
  }
};

/**
 * Eski servisin, kendi şemasına uymayan kayıtla davranışı (modül başı): uyarının ortak gövdesi. `ileri`,
 * kayıtları yeniden çözen servisin adıdır (bildirim kökenli kayıt varsa bildirim yolunu bilen servis).
 */
const etki = (ileri: string): string =>
  `eski servis ajanda tam telafisini ic_hata ile keser, telefonun ajanda eşitlemesi ${ileri} servisine ` +
  `dönülene kadar yeniden bağlanma döngüsünde kalır; bu kayıtlara telefondan gelen düzenleme eski serviste tutarsiz_kayit ile ` +
  `kalıcı reddedilir (${ileri} servisinde de aynı islem_id bu reddi alır), ama kaybolmaz: telefonun ret listesine ve ` +
  `düzeltme formuna düşer; depodaki kayıtlar bozulmaz (AJANDA.md "Geri alma kısıtı")`;
const GUNCEL = `ajanda v${AJANDA_SURUMU}`;
const BILDIRIMLI = `bildirim yolunu bilen ajanda v${AJANDA_SURUMU}`;
/** Bildirim kökenli kayıt varken eke girer: v3 alanından farklı olarak kullanıcı bu kökeni kaldıramaz. */
const BILDIRIM_NOTU =
  "; bildirim kökeni kayıttan kaldırılamaz (kaynak doğarken yazılır; silinmiş kayıt da tam telafiye girer), " +
  "telefon bu serviste kendiliğinden eklemeyi fiş kipine düşürür";
/** Bildirim yolunun geldiği ajanda sürümü: daha eski sürüm onu bilemez, dosyası okunmaz. */
const BILDIRIM_YOLU_SURUMU = 3;

/**
 * Geri alınan sürüm (`geriAlinanDizini`) depodaki ajanda kayıtlarını çözemiyorsa ya da bu
 * denetlenemediyse (ajanda sürümü ya da bildirim yolu bilgisi okunamadıysa da) tek satır uyarı metni;
 * sorun yoksa null. Bildirim yolu ajanda sürümünü artırmadığı için aynı ajanda sürümüne geri alma da
 * denetlenir (`bildirimYoluOku`). Geri almayı engellemez (gerekçe kur.ts `etkinlestir`).
 */
export const ajandaGeriAlmaUyarisi = (geriAlinan: string, geriAlinanDizini: string, vtYolu: string): string | null => {
  const o = ajandaSurumuOku(geriAlinanDizini);
  if (o.tur === "ajandasiz") return null;
  if (o.tur === "okunamadi") {
    return `Uyarı: geri alınan sürümün (${geriAlinan}) ajanda sürümü okunamadı (${o.sebep}), ajanda denetimi yapılmadı; ` +
      `o sürüm depodaki ajanda kayıtlarını çözemiyorsa ${etki(BILDIRIMLI)}.`;
  }
  const eski = o.surum;
  const b: BildirimYoluOkumasi = eski < BILDIRIM_YOLU_SURUMU ? { tur: "bilmiyor" } : bildirimYoluOku(geriAlinanDizini);
  if (b.tur === "okunamadi") {
    return `Uyarı: geri alınan sürümün (${geriAlinan}, ajanda v${eski}) bildirim yolunu bilip bilmediği okunamadı (${b.sebep}), ` +
      `ajanda denetimi yapılmadı; o sürüm depodaki bildirim kökenli ya da başka ajanda kayıtlarını çözemiyorsa ${etki(BILDIRIMLI)}.`;
  }
  const bildirimYolu = b.tur === "biliyor";
  if (eski >= AJANDA_SURUMU && bildirimYolu) return null;
  const d = depoyuDenetle(vtYolu, eski, bildirimYolu);
  if (d.tur === "uyumlu") return null;
  if (d.tur === "okunamadi") {
    const neye = bildirimYolu ? `v${eski} şemasına uymayan` : `v${eski} şemasına uymayan ya da bildirim kökenli`;
    return `Uyarı: geri alınan sürüm (${geriAlinan}, ajanda v${eski}) için depodaki ajanda kayıtları denetlenemedi (${d.sebep}); ` +
      `${neye} kayıt varsa ${etki(bildirimYolu ? GUNCEL : BILDIRIMLI)}.`;
  }
  const sil = d.silinmis > 0 ? `, ${d.silinmis}'i silinmiş` : "";
  const bil = d.bildirimli > 0 ? `, ${d.bildirimli}'i bildirim kökenli` : "";
  return `Uyarı: geri alınan sürüm (${geriAlinan}, ajanda v${eski}) depodaki ${d.toplam} ajanda kaydından ${d.adet}'ini çözemez` +
    `${sil}${bil} (alanlar: ${d.alanlar.join(", ")}): ${etki(d.bildirimli > 0 ? BILDIRIMLI : GUNCEL)}${d.bildirimli > 0 ? BILDIRIM_NOTU : ""}.`;
};
