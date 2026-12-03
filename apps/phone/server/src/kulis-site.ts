/**
 * Kulis PC siteleri ve aramaları (Z10; EZBER.md §3.4, KULIS-KAYNAKLAR.md §4.3): tarayıcı geçmişinin ham ziyaret
 * satırlarından saklanacak kayıtları çıkaran saf kurallar ve okuma döngüsü (yalnız portlarla).
 *
 * Kaynakta küçültme [K]: ham satırın tam adresi yalnız bellekte işlenir. Diske giden yalnız şunlardır:
 * - `pc_ziyaret`: kayıt edilebilir alan adı (`ornek.com`; alt alan, yol, sorgu dizgesi, kapı, kullanıcı bilgisi
 *   ve parça atılır), ilk ve son ziyaret anı, ziyaret sayısı;
 * - `pc_arama`: bu dosyadaki kapalı listede tanınan arama motorunun kodu ve arama kutusuna yazılan metin.
 * Sayfa başlığı hiç okunmaz. Başka cihazdan eşitlenmiş ya da içe aktarılmış ziyaret (bu PC'de yapılmadı),
 * çerçeve içi yükleme, yönlendirmenin ara durağı ve yenileme sayılmaz. Gizli pencere ve misafir profili geçmişe
 * yazılmaz, bu yolla dışarıda kalır.
 */
import { KULIS_SABITLERI } from "./kulis-tipler.ts";
import type {
  GecmisPortu,
  GecmisProfili,
  GecmisSatiri,
  PcAramaKaydi,
  PcZiyaretKaydi,
  SiteDurumu,
  SiteImleci,
  TarayiciAilesi,
} from "./kulis-tipler.ts";

/** Alan adının kabloda geçerli biçimi (`@eren/protocol` `GOZLEM_ALAN_DESENI` ile aynı; test eşitliği sabitler). */
export const SITE_ALAN_DESENI = /^(?=.{4,253}$)(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+(?:[a-z]{2,63}|xn--[a-z0-9-]{1,59})$/;

/** Yerel ağ ve ayrılmış adlar: site sayılmaz. */
const YEREL_SONEKLER = ["localhost", "local", "lan", "internal", "intranet", "home", "corp", "localdomain", "arpa", "test", "invalid", "example", "onion"];

/**
 * Kaydın ikinci düzeyde açıldığı ülke uzantıları ve o düzeyin genel adları (ör. `com.tr`, `co.uk`). Liste kısa
 * tutuldu [Ö]: bilinmeyen iki parçalı sonekte alan bir üst düzeye kayar (`ornek.xx.yy` yerine `xx.yy`): bu
 * bilgiyi azaltır, artırmaz. Barındırma platformlarının alt alanları (`kisi.github.io`) bilerek platforma iner.
 */
const IKINCI_DUZEY_ULKELER = new Set([
  "tr", "uk", "au", "nz", "za", "jp", "kr", "br", "ar", "mx", "co", "in", "pk", "il", "cn", "tw", "hk", "sg", "my", "id",
  "th", "vn", "ph", "eg", "sa", "ae", "ua", "ru", "by", "kz", "cy", "gr", "pl", "es", "pt", "fr", "it", "at", "be", "ve",
  "pe", "cl", "ec", "uy", "ng", "ke", "bd", "lk", "np", "qa", "kw", "om", "bh", "jo", "lb", "ma", "tn", "dz", "az", "ge",
]);
const IKINCI_DUZEY_ADLAR = new Set([
  "com", "net", "org", "gov", "edu", "ac", "co", "k12", "bel", "gen", "biz", "info", "tv", "web", "av", "dr", "pol",
  "tsk", "bbs", "name", "tel", "mil", "nom", "ltd", "plc", "sch", "nic", "or", "ne", "go", "gob", "gouv", "gv", "kep",
]);

/** Ana makine adından kayıt edilebilir alan; IP, tek etiket, yerel ad ya da biçime uymayan ad `null`. */
export function alanAdi(host: string): string | null {
  let h = host.toLowerCase();
  if (h.endsWith(".")) h = h.slice(0, -1);
  if (h === "" || h.startsWith("[") || h.includes(":")) return null;
  const etiketler = h.split(".");
  if (etiketler.length < 2) return null;
  const son = etiketler[etiketler.length - 1] as string;
  if (/^\d+$/.test(son)) return null; // IPv4 ve sayısal son etiket
  if (YEREL_SONEKLER.includes(son)) return null;
  const ikinci = etiketler[etiketler.length - 2] as string;
  const n = IKINCI_DUZEY_ULKELER.has(son) && IKINCI_DUZEY_ADLAR.has(ikinci) ? 3 : 2;
  if (etiketler.length < n) return null; // yalnız sonek (`com.tr`) site değildir
  const alan = etiketler.slice(-n).join(".");
  return SITE_ALAN_DESENI.test(alan) ? alan : null;
}

interface AramaMotoru {
  readonly kod: string;
  readonly host: RegExp;
  readonly yol: RegExp;
  readonly parametre: string;
}

/**
 * Tanınan arama motorları (kapalı liste [Ö]). Sorgu yalnız bunların arama sayfası adresinden, yalnız adı
 * verilen parametreden okunur; adresin geri kalanı (öteki parametreler, yol) atılır.
 */
export const ARAMA_MOTORLARI: readonly AramaMotoru[] = [
  { kod: "google", host: /^(?:www\.)?google\.(?:[a-z]{2,3}|com?\.[a-z]{2})$/, yol: /^\/search$/, parametre: "q" },
  { kod: "bing", host: /^(?:www\.|cn\.)?bing\.com$/, yol: /^\/search$/, parametre: "q" },
  { kod: "duckduckgo", host: /^(?:html\.|lite\.)?duckduckgo\.com$/, yol: /^\/(?:html\/?|lite\/?)?$/, parametre: "q" },
  { kod: "yandex", host: /^(?:www\.)?(?:yandex|ya)\.(?:com|com\.tr|ru|by|kz|uz)$/, yol: /^\/search\/?$/, parametre: "text" },
  { kod: "yahoo", host: /^(?:[a-z]{2}\.)?search\.yahoo\.com$/, yol: /^\/search\/?$/, parametre: "p" },
  { kod: "ecosia", host: /^(?:www\.)?ecosia\.org$/, yol: /^\/search$/, parametre: "q" },
  { kod: "brave", host: /^search\.brave\.com$/, yol: /^\/search$/, parametre: "q" },
  { kod: "startpage", host: /^(?:www\.)?startpage\.com$/, yol: /^\/(?:do|sp)\/search$/, parametre: "query" },
  { kod: "youtube", host: /^(?:www\.|m\.)?youtube\.com$/, yol: /^\/results$/, parametre: "search_query" },
];

/**
 * Sorgu metnini tek satıra indirir: Unicode NFC, denetim, biçim (yön işaretleri dahil) ve satır ayırıcı
 * karakterler boşluk olur, boşluklar sadeleşir, `METIN` sınırında (vekil çiftini bölmeden) kesilir.
 */
export function sorguTemizle(ham: string): string | null {
  const t = ham
    .normalize("NFC")
    .replace(/[\p{Cc}\p{Cf}\p{Zl}\p{Zp}]/gu, " ")
    .replace(/\s+/gu, " ")
    .trim();
  if (t === "") return null;
  let kes = t.slice(0, KULIS_SABITLERI.AZAMI_BASLIK);
  if (/[\uD800-\uDBFF]$/.test(kes)) kes = kes.slice(0, -1);
  return kes.trimEnd() || null;
}

export interface AdresCozumu {
  readonly alan: string;
  readonly arama: { readonly motor: string; readonly sorgu: string } | null;
}

/** Tam adresten saklanabilecek iki şey. `http(s)` dışı adres (dosya, uzantı, tarayıcı iç sayfası) `null`. */
export function adresCoz(url: string): AdresCozumu | null {
  let u: URL;
  try {
    u = new URL(url);
  } catch {
    return null;
  }
  if (u.protocol !== "http:" && u.protocol !== "https:") return null;
  const alan = alanAdi(u.hostname);
  if (alan === null) return null;
  const host = u.hostname.toLowerCase();
  for (const m of ARAMA_MOTORLARI) {
    if (!m.host.test(host) || !m.yol.test(u.pathname)) continue;
    const deger = u.searchParams.get(m.parametre);
    const sorgu = deger === null ? null : sorguTemizle(deger);
    return { alan, arama: sorgu === null ? null : { motor: m.kod, sorgu } };
  }
  return { alan, arama: null };
}

// Chromium `ui::PageTransition`: çekirdek tür alt 8 bit, nitelikler üstte.
const CR_CEKIRDEK = 0xff;
const CR_ALT_CERCEVE = new Set([3, 4]); // AUTO_SUBFRAME, MANUAL_SUBFRAME
const CR_YENILEME = 8; // RELOAD
const CR_ZINCIR_SONU = 0x20000000;

// Firefox `nsINavHistoryService.TRANSITION_*`.
const FF_SAYILAN = new Set([1, 2, 3, 5, 6]); // LINK, TYPED, BOOKMARK, REDIRECT_PERMANENT, REDIRECT_TEMPORARY
const FF_ARAMA = new Set([1, 2, 3, 5, 6, 9]); // + RELOAD (aynı arama yeniden sayılmaz, birleşir)

/** Ziyaret, sitenin bir açılışı mı (çerçeve içi değil, yönlendirmenin son durağı, yenileme değil). */
export function ziyaretSayilir(aile: TarayiciAilesi, gecis: number): boolean {
  if (aile === "firefox") return FF_SAYILAN.has(gecis);
  const t = gecis >>> 0;
  const cekirdek = t & CR_CEKIRDEK;
  return !CR_ALT_CERCEVE.has(cekirdek) && cekirdek !== CR_YENILEME && (t & CR_ZINCIR_SONU) !== 0;
}

/** Arama sayfası olarak okunabilir mi (çerçeve içi değil). Yönlendirmenin ara durağı da olabilir. */
export function aramaSayilir(aile: TarayiciAilesi, gecis: number): boolean {
  if (aile === "firefox") return FF_ARAMA.has(gecis);
  return !CR_ALT_CERCEVE.has((gecis >>> 0) & CR_CEKIRDEK);
}

/** Satırların neden atıldığı (yalnız sayı; servis günlüğüne gider). */
export interface SiteAtlananlar {
  disaridan: number;
  adres: number;
  zaman: number;
  gecis: number;
  tekrar_arama: number;
}

export const bosAtlananlar = (): SiteAtlananlar => ({ disaridan: 0, adres: 0, zaman: 0, gecis: 0, tekrar_arama: 0 });

/**
 * Bir profilin satırlarından kayıtlar. `aramalar`: son görülen aramalar (motor + sorgu → an), yalnız bellekte;
 * aynı arama `SITE_BIRLESME_MS` içinde bir kez sayılır (sayfalama, yenileme, geri dönme). Aynı alanın
 * aralarında `SITE_BIRLESME_MS`'ten uzun boşluk olmayan ziyaretleri tek `pc_ziyaret`'tir.
 */
export function siteKayitlari(
  satirlar: readonly GecmisSatiri[],
  aile: TarayiciAilesi,
  g: { readonly enErkenMs: number; readonly simdiMs: number; readonly aramalar: Map<string, number>; readonly atlanan: SiteAtlananlar },
): (PcZiyaretKaydi | PcAramaKaydi)[] {
  const B = KULIS_SABITLERI.SITE_BIRLESME_MS;
  const sirali = [...satirlar].sort((a, b) => a.an_ms - b.an_ms || a.id - b.id);
  const aramalar: PcAramaKaydi[] = [];
  const acik = new Map<string, { an_ms: number; son_ms: number; adet: number }>();
  const ziyaretler: PcZiyaretKaydi[] = [];
  const kapat = (alan: string, z: { an_ms: number; son_ms: number; adet: number }): void => {
    ziyaretler.push({ tip: "pc_ziyaret", an_ms: z.an_ms, son_ms: z.son_ms, alan, adet: z.adet });
  };
  let enGec = -Infinity;
  for (const s of sirali) {
    if (s.disaridan) {
      g.atlanan.disaridan += 1;
      continue;
    }
    if (!Number.isSafeInteger(s.an_ms) || s.an_ms < g.enErkenMs || s.an_ms > g.simdiMs + KULIS_SABITLERI.SITE_GELECEK_PAYI_MS) {
      g.atlanan.zaman += 1;
      continue;
    }
    enGec = Math.max(enGec, s.an_ms);
    const c = adresCoz(s.url);
    if (c === null) {
      g.atlanan.adres += 1;
      continue;
    }
    const ziyaret = ziyaretSayilir(aile, s.gecis);
    if (c.arama !== null && aramaSayilir(aile, s.gecis)) {
      const anahtar = `${c.arama.motor}\u0000${c.arama.sorgu}`;
      const onceki = g.aramalar.get(anahtar);
      if (onceki !== undefined && s.an_ms >= onceki && s.an_ms - onceki <= B) g.atlanan.tekrar_arama += 1;
      else aramalar.push({ tip: "pc_arama", an_ms: s.an_ms, motor: c.arama.motor, sorgu: c.arama.sorgu });
      g.aramalar.set(anahtar, Math.max(onceki ?? s.an_ms, s.an_ms));
    }
    if (!ziyaret) {
      if (c.arama === null) g.atlanan.gecis += 1;
      continue;
    }
    const z = acik.get(c.alan);
    if (z !== undefined && s.an_ms - z.son_ms <= B) {
      z.son_ms = s.an_ms;
      z.adet += 1;
    } else {
      if (z !== undefined) kapat(c.alan, z);
      acik.set(c.alan, { an_ms: s.an_ms, son_ms: s.an_ms, adet: 1 });
    }
  }
  for (const [alan, z] of acik) kapat(alan, z);
  // Bellekteki arama izi, okunan en geç ziyaretten birleşme süresi kadar geriye dek tutulur (ziyaret anlarına göre:
  // kesintiden sonra okunan eski geçmişte de doğru birleşir).
  for (const [k, an] of g.aramalar) if (an < enGec - B) g.aramalar.delete(k);
  return [...ziyaretler, ...aramalar].sort((a, b) => a.an_ms - b.an_ms);
}

// ---------------------------------------------------------------------------------------------
// İmleç dosyası (`siteler.json`)
// ---------------------------------------------------------------------------------------------

const sayiMi = (v: unknown): v is number => typeof v === "number" && Number.isSafeInteger(v);

export const yeniSiteDurumu = (simdiMs: number): SiteDurumu => ({ v: 1, baslangic_ms: simdiMs, profiller: {} });

/** `siteler.json` içeriği; yok ya da bozuksa `null` (yeni başlangıç: o andan sonrası okunur). */
export function siteDurumuCoz(icerik: string | null): SiteDurumu | null {
  if (icerik === null) return null;
  let j: unknown;
  try {
    j = JSON.parse(icerik);
  } catch {
    return null;
  }
  if (typeof j !== "object" || j === null) return null;
  const o = j as Record<string, unknown>;
  if (o["v"] !== 1 || !sayiMi(o["baslangic_ms"])) return null;
  const profiller: Record<string, SiteImleci> = {};
  if (typeof o["profiller"] === "object" && o["profiller"] !== null) {
    for (const [ad, p] of Object.entries(o["profiller"] as Record<string, unknown>)) {
      if (typeof p !== "object" || p === null) continue;
      const { id, an_ms, degisme_ms, boyut } = p as Record<string, unknown>;
      if (sayiMi(id) && id >= 0 && sayiMi(an_ms) && sayiMi(degisme_ms) && sayiMi(boyut)) profiller[ad] = { id, an_ms, degisme_ms, boyut };
    }
  }
  return { v: 1, baslangic_ms: o["baslangic_ms"], profiller };
}

export const siteDurumuYaz = (d: SiteDurumu): string => `${JSON.stringify(d)}\n`;

// ---------------------------------------------------------------------------------------------
// Okuma döngüsü
// ---------------------------------------------------------------------------------------------

/** Bir okumada profil başına en çok bu kadar parti (`SITE_AZAMI_SATIR`); kalanı sonraki okumaya. */
const AZAMI_PARTI = 4;

export interface SiteOkumaOzeti {
  profil: number;
  okunan_profil: number;
  degismeyen: number;
  okunamayan: number;
  satir: number;
  ziyaret: number;
  arama: number;
  /** Kimlikler baştan başladı (geçmiş silindi): imleç zamana göre sürdü. */
  bastan: number;
  atlanan: SiteAtlananlar;
  /** Okunamayan profillerin hata türleri (kapalı küme: kod ya da sınıf adı). */
  nedenler: string[];
}

/**
 * Bütün profilleri imleçlerinden okur. Yeni görülen profil anahtarın açıldığı andan (`baslangic_ms`) okunur;
 * geçmişe dönük toplama yoktur. Okunamayan profilin imleci yerinde kalır (sonraki okumada yeniden). Listede
 * görünmeyen profilin imleci de kalır (anahtar kapanınca imleç dosyasıyla birlikte silinir). Hiç atmaz: port
 * atmaz, kurallar saf.
 */
export async function siteleriOku(g: {
  readonly gecmis: GecmisPortu;
  readonly durum: SiteDurumu;
  readonly simdiMs: number;
  readonly aramalar: Map<string, number>;
}): Promise<{ kayitlar: (PcZiyaretKaydi | PcAramaKaydi)[]; durum: SiteDurumu; ozet: SiteOkumaOzeti }> {
  const ozet: SiteOkumaOzeti = {
    profil: 0,
    okunan_profil: 0,
    degismeyen: 0,
    okunamayan: 0,
    satir: 0,
    ziyaret: 0,
    arama: 0,
    bastan: 0,
    atlanan: bosAtlananlar(),
    nedenler: [],
  };
  let profiller: readonly GecmisProfili[];
  try {
    profiller = await g.gecmis.profiller();
  } catch {
    profiller = [];
  }
  ozet.profil = profiller.length;
  const yeni: Record<string, SiteImleci> = {};
  const kayitlar: (PcZiyaretKaydi | PcAramaKaydi)[] = [];
  for (const p of profiller) {
    const once = g.durum.profiller[p.anahtar];
    if (once !== undefined && once.degisme_ms === p.degisme_ms && once.boyut === p.boyut) {
      ozet.degismeyen += 1;
      yeni[p.anahtar] = once;
      continue;
    }
    let imlec: SiteImleci = once ?? { id: 0, an_ms: g.durum.baslangic_ms, degisme_ms: 0, boyut: 0 };
    let enErken = Math.max(g.durum.baslangic_ms, 0);
    let tamam = false;
    let okunamadi = false;
    for (let parti = 0; parti < AZAMI_PARTI; parti++) {
      let o = await g.gecmis.oku(p.anahtar, imlec.id, enErken, KULIS_SABITLERI.SITE_AZAMI_SATIR).catch(
        () => ({ durum: "okunamadi", neden: "bilinmiyor" }) as const,
      );
      if (o.durum === "tamam" && o.enBuyukId < imlec.id) {
        // Kimlikler baştan başladı (geçmiş temizlendi): imleç kimlikten zamana geçer, okunan son andan sonrası.
        ozet.bastan += 1;
        enErken = Math.max(enErken, imlec.an_ms + 1);
        imlec = { ...imlec, id: 0 };
        o = await g.gecmis.oku(p.anahtar, 0, enErken, KULIS_SABITLERI.SITE_AZAMI_SATIR).catch(
          () => ({ durum: "okunamadi", neden: "bilinmiyor" }) as const,
        );
      }
      if (o.durum === "yok") break;
      if (o.durum === "okunamadi") {
        okunamadi = true;
        ozet.okunamayan += 1;
        if (!ozet.nedenler.includes(o.neden)) ozet.nedenler.push(o.neden.slice(0, 40));
        break;
      }
      ozet.satir += o.satirlar.length;
      const k = siteKayitlari(o.satirlar, p.aile, { enErkenMs: enErken, simdiMs: g.simdiMs, aramalar: g.aramalar, atlanan: ozet.atlanan });
      kayitlar.push(...k);
      let id = imlec.id;
      let an = imlec.an_ms;
      for (const s of o.satirlar) {
        if (s.id > id) id = s.id;
        if (Number.isSafeInteger(s.an_ms) && s.an_ms > an && s.an_ms <= g.simdiMs + KULIS_SABITLERI.SITE_GELECEK_PAYI_MS) an = s.an_ms;
      }
      imlec = { ...imlec, id, an_ms: an };
      if (o.satirlar.length < KULIS_SABITLERI.SITE_AZAMI_SATIR) {
        tamam = true;
        break;
      }
    }
    if (okunamadi && once === undefined) continue; // hiç okunamamış profil imleç kazanmaz: sonraki okumada baştan (açılış anından)
    if (!okunamadi) ozet.okunan_profil += 1;
    // Değişme anı yalnız sonuna dek okunduysa yazılır: yarım kalan profil sonraki okumada sürer.
    yeni[p.anahtar] = tamam ? { ...imlec, degisme_ms: p.degisme_ms, boyut: p.boyut } : { ...imlec, degisme_ms: 0, boyut: 0 };
  }
  // Listede görünmeyen profilin imleci kalır: klasör bir an okunamadıysa (liste boş ya da hatalı) imleç düşseydi
  // profil yeniden görününce açılış anından baştan okunur, aynı ziyaretler ikinci kez yazılırdı. Silinip aynı adla
  // yeniden kurulan profil kimlik denetimiyle (`bastan`) zamana göre sürer.
  for (const [ad, im] of Object.entries(g.durum.profiller)) if (!(ad in yeni)) yeni[ad] = im;
  for (const k of kayitlar) {
    if (k.tip === "pc_ziyaret") ozet.ziyaret += 1;
    else ozet.arama += 1;
  }
  return { kayitlar: kayitlar.sort((a, b) => a.an_ms - b.an_ms), durum: { v: 1, baslangic_ms: g.durum.baslangic_ms, profiller: yeni }, ozet };
}
