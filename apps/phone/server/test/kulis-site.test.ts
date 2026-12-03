// Z10: tarayıcı geçmişinden site ve arama kuralları (saf) ve okuma döngüsü (sahte portla). Bütün adresler,
// başlıklar ve sorgular uydurmadır.
import assert from "node:assert/strict";
import { describe, it } from "node:test";
import { GOZLEM_ALAN_DESENI } from "@eren/protocol";
import {
  adresCoz,
  alanAdi,
  aramaSayilir,
  bosAtlananlar,
  SITE_ALAN_DESENI,
  siteDurumuCoz,
  siteDurumuYaz,
  siteKayitlari,
  siteleriOku,
  sorguTemizle,
  yeniSiteDurumu,
  ziyaretSayilir,
} from "../src/kulis-site.ts";
import { KULIS_SABITLERI } from "../src/kulis-tipler.ts";
import type { GecmisOkumasi, GecmisPortu, GecmisProfili, GecmisSatiri, TarayiciAilesi } from "../src/kulis-tipler.ts";

const T0 = Date.parse("2031-03-04T10:00:00.000Z");
const DK = 60_000;
/** Chromium: bağlantı, zincirin başı ve sonu (tek duraklı gezinme). */
const CR_BAGLANTI = 0x30000000;
const CR_YAZILAN = 0x30000001;
const CR_ALT_CERCEVE = 0x30000003;
const CR_YENILEME = 0x30000008;
/** Yönlendirmenin ara durağı: zincirin başı, sonu değil. */
const CR_ARA_DURAK = 0x10000000;
/** Sunucu yönlendirmesiyle varılan son durak (üst bit: işaretli 32 bit sayı olarak eksi gelir). */
const CR_YONLENDIRME_SONU = (0x80000000 | 0x20000000) | 0;

let sonId = 0;
const satir = (url: string, an_ms: number, ust: Partial<GecmisSatiri> = {}): GecmisSatiri => ({
  id: ++sonId,
  an_ms,
  url,
  gecis: CR_BAGLANTI,
  disaridan: false,
  ...ust,
});

const kayitlar = (satirlar: readonly GecmisSatiri[], aile: TarayiciAilesi = "chromium", g: { enErkenMs?: number; simdiMs?: number; aramalar?: Map<string, number> } = {}) => {
  const atlanan = bosAtlananlar();
  const k = siteKayitlari(satirlar, aile, { enErkenMs: g.enErkenMs ?? T0 - 60 * DK, simdiMs: g.simdiMs ?? T0 + 60 * DK, aramalar: g.aramalar ?? new Map(), atlanan });
  return { k, atlanan };
};

describe("kulis-site: alan adı (kaynakta küçültme)", () => {
  it("kayıt edilebilir alan: alt alan atılır, iki parçalı ülke soneki tanınır", () => {
    assert.equal(alanAdi("www.ornek.com"), "ornek.com");
    assert.equal(alanAdi("posta.hesap.ornek.com"), "ornek.com");
    assert.equal(alanAdi("haber.ornek.com.tr"), "ornek.com.tr");
    assert.equal(alanAdi("okul.k12.tr"), "okul.k12.tr");
    assert.equal(alanAdi("ornek.co.uk"), "ornek.co.uk");
    assert.equal(alanAdi("ORNEK.COM."), "ornek.com");
    assert.equal(alanAdi("kisi.github.io"), "github.io"); // platformun alt alanı platforma iner
    assert.equal(alanAdi("xn--rnek-zoa.com"), "xn--rnek-zoa.com");
  });

  it("IP, tek etiket, yerel ad ve yalnız sonek site değildir", () => {
    for (const h of ["203.0.113.5", "[2001:db8::1]", "localhost", "yazici", "nas.local", "router.lan", "a.home.arpa", "com.tr", "x.onion", ""]) {
      assert.equal(alanAdi(h), null, h);
    }
  });

  it("servisin alan deseni kablonunkiyle aynıdır", () => {
    assert.equal(SITE_ALAN_DESENI.source, GOZLEM_ALAN_DESENI.source);
    assert.equal(SITE_ALAN_DESENI.flags, GOZLEM_ALAN_DESENI.flags);
  });

  it("adresten yalnız alan ve tanınan motorun arama terimi çıkar; yol, öteki parametreler, kullanıcı ve parça atılır", () => {
    const c = adresCoz("https://kul:sifre@www.google.com.tr:8443/search?q=kedi+mamas%C4%B1&oq=gizli-parametre&client=x#parca");
    assert.deepEqual(c, { alan: "google.com.tr", arama: { motor: "google", sorgu: "kedi maması" } });
    const metin = JSON.stringify(c);
    for (const yasak of ["kul", "sifre", "8443", "oq", "gizli-parametre", "client", "parca", "/search"]) assert.equal(metin.includes(yasak), false, yasak);
    assert.deepEqual(adresCoz("https://www.ornek.com/gizli/yol/sayfa?token=GIZLI#bolum"), { alan: "ornek.com", arama: null });
  });

  it("motor tablosu: her motor kendi yolu ve parametresiyle; başka yol arama değildir", () => {
    const vakalar: [string, string | null, string | null][] = [
      ["https://www.bing.com/search?q=uzay+teleskobu", "bing", "uzay teleskobu"],
      ["https://duckduckgo.com/?q=ekmek+tarifi&ia=web", "duckduckgo", "ekmek tarifi"],
      ["https://html.duckduckgo.com/html/?q=deneme", "duckduckgo", "deneme"],
      ["https://yandex.com.tr/search/?text=hava+durumu", "yandex", "hava durumu"],
      ["https://search.yahoo.com/search?p=ornek", "yahoo", "ornek"],
      ["https://www.ecosia.org/search?q=agac", "ecosia", "agac"],
      ["https://search.brave.com/search?q=gizlilik", "brave", "gizlilik"],
      ["https://www.startpage.com/sp/search?query=sorgu", "startpage", "sorgu"],
      ["https://www.youtube.com/results?search_query=gitar+dersi", "youtube", "gitar dersi"],
      ["https://www.google.com/maps/search/kafe", null, null],
      ["https://www.google.com/search?tbm=isch", null, null],
      ["https://www.youtube.com/watch?v=abc&search_query=x", null, null],
      ["https://ornek.com/search?q=baska-site", null, null],
      ["https://www.google.com/search?q=%20%20", null, null],
    ];
    for (const [url, motor, sorgu] of vakalar) {
      const c = adresCoz(url);
      assert.deepEqual(c?.arama ?? null, motor === null ? null : { motor, sorgu }, url);
    }
  });

  it("http(s) dışı adres ve bozuk adres atılır", () => {
    for (const u of ["file:///C:/belge.pdf", "chrome://settings", "edge://newtab", "about:blank", "chrome-extension://abc/x.html", "data:text/html,x", "javascript:void(0)", "bozuk adres", ""]) {
      assert.equal(adresCoz(u), null, u);
    }
  });

  it("sorgu tek satıra iner, yön ve denetim karakterleri atılır, sınırda kesilir, vekil çifti bölünmez", () => {
    assert.equal(sorguTemizle("  bir\niki\u0007\u202Eüç\u2028  "), "bir iki üç");
    assert.equal(sorguTemizle("\u0000\u200F "), null);
    assert.equal(sorguTemizle("a".repeat(500))?.length, KULIS_SABITLERI.AZAMI_BASLIK);
    const emoji = `${"a".repeat(KULIS_SABITLERI.AZAMI_BASLIK - 1)}😀`;
    const t = sorguTemizle(emoji) as string;
    assert.equal(t, "a".repeat(KULIS_SABITLERI.AZAMI_BASLIK - 1));
    assert.equal(sorguTemizle("e\u0301"), "\u00e9"); // NFC
  });
});

describe("kulis-site: hangi ziyaret sayılır", () => {
  it("Chromium: çerçeve içi, yenileme ve yönlendirmenin ara durağı sayılmaz; işaretli 32 bit doğru okunur", () => {
    assert.equal(ziyaretSayilir("chromium", CR_BAGLANTI), true);
    assert.equal(ziyaretSayilir("chromium", CR_YAZILAN), true);
    assert.equal(ziyaretSayilir("chromium", CR_YONLENDIRME_SONU), true);
    assert.ok(CR_YONLENDIRME_SONU < 0);
    assert.equal(ziyaretSayilir("chromium", CR_ALT_CERCEVE), false);
    assert.equal(ziyaretSayilir("chromium", CR_YENILEME), false);
    assert.equal(ziyaretSayilir("chromium", CR_ARA_DURAK), false);
    assert.equal(aramaSayilir("chromium", CR_ARA_DURAK), true);
    assert.equal(aramaSayilir("chromium", CR_ALT_CERCEVE), false);
  });

  it("Firefox: gömülü, indirme ve çerçeve bağlantısı sayılmaz", () => {
    for (const t of [1, 2, 3, 5, 6]) assert.equal(ziyaretSayilir("firefox", t), true, String(t));
    for (const t of [4, 7, 8, 9, 0, 99]) assert.equal(ziyaretSayilir("firefox", t), false, String(t));
  });
});

describe("kulis-site: kayıtlar", () => {
  it("aynı alanın yarım saat içindeki ziyaretleri tek kayıttır; uzun boşluk yeni kayıt açar", () => {
    const { k } = kayitlar([
      satir("https://ornek.com/a", T0),
      satir("https://www.ornek.com/b", T0 + 10 * DK),
      satir("https://baska.org/", T0 + 11 * DK),
      satir("https://ornek.com/c", T0 + 45 * DK),
    ]);
    assert.deepEqual(k, [
      { tip: "pc_ziyaret", an_ms: T0, son_ms: T0 + 10 * DK, alan: "ornek.com", adet: 2 },
      { tip: "pc_ziyaret", an_ms: T0 + 11 * DK, son_ms: T0 + 11 * DK, alan: "baska.org", adet: 1 },
      { tip: "pc_ziyaret", an_ms: T0 + 45 * DK, son_ms: T0 + 45 * DK, alan: "ornek.com", adet: 1 },
    ]);
  });

  it("arama hem arama hem motorun alanına ziyarettir; aynı arama yarım saatte bir kez (sayfalama, yenileme, öteki profil)", () => {
    const aramalar = new Map<string, number>();
    const { k, atlanan } = kayitlar(
      [
        satir("https://www.google.com/search?q=kedi", T0),
        satir("https://www.google.com/search?q=kedi&start=10", T0 + DK),
        satir("https://www.google.com/search?q=kedi", T0 + 2 * DK, { gecis: CR_YENILEME }),
        satir("https://www.google.com/search?q=kopek", T0 + 3 * DK),
      ],
      "chromium",
      { aramalar },
    );
    assert.deepEqual(
      k.filter((x) => x.tip === "pc_arama").map((x) => [x.an_ms - T0, x.tip === "pc_arama" && x.sorgu]),
      [[0, "kedi"], [3 * DK, "kopek"]],
    );
    assert.equal(atlanan.tekrar_arama, 2);
    assert.deepEqual(k.find((x) => x.tip === "pc_ziyaret"), { tip: "pc_ziyaret", an_ms: T0, son_ms: T0 + 3 * DK, alan: "google.com", adet: 3 });
    // Öteki profilde ya da sonraki okumada aynı arama: bellekteki iz tutar.
    const ikinci = kayitlar([satir("https://www.bing.com/search?q=kedi", T0 + 4 * DK), satir("https://www.google.com/search?q=kedi", T0 + 5 * DK)], "chromium", { aramalar });
    assert.deepEqual(ikinci.k.filter((x) => x.tip === "pc_arama").map((x) => x.tip === "pc_arama" && x.motor), ["bing"]);
  });

  it("başka cihazdan eşitlenen ziyaret (telefondaki tarayıcı) PC'ye yazılmaz", () => {
    const { k, atlanan } = kayitlar([satir("https://ornek.com/", T0, { disaridan: true }), satir("https://www.google.com/search?q=telefonda", T0, { disaridan: true })]);
    assert.deepEqual(k, []);
    assert.equal(atlanan.disaridan, 2);
  });

  it("saat: açılıştan önceki ve çok ileriye düşen ziyaret atılır; sıra kimlikle değil anla kurulur (saat geri alındı)", () => {
    const { k, atlanan } = kayitlar(
      [
        satir("https://once.com/", T0 - 2 * 60 * DK),
        satir("https://gelecek.com/", T0 + 60 * DK + KULIS_SABITLERI.SITE_GELECEK_PAYI_MS + 1),
        satir("https://ornek.com/2", T0 + 5 * DK),
        satir("https://ornek.com/1", T0 + 1 * DK), // kimliği büyük ama anı küçük
        satir("https://kesirli.com/", T0 + 0.5),
      ],
      "chromium",
      { enErkenMs: T0 - 60 * DK },
    );
    assert.deepEqual(k, [{ tip: "pc_ziyaret", an_ms: T0 + DK, son_ms: T0 + 5 * DK, alan: "ornek.com", adet: 2 }]);
    assert.equal(atlanan.zaman, 3);
  });

  it("bozuk satır (adres değil, iç sayfa, IP) kayıt üretmez ve döngüyü bozmaz", () => {
    const { k, atlanan } = kayitlar([
      satir("::::", T0),
      satir("chrome://history", T0),
      satir("http://192.0.2.1/yonetim", T0),
      satir("https://ornek.com/", T0, { gecis: CR_ALT_CERCEVE }),
      satir("https://ornek.com/", T0 + DK),
    ]);
    assert.equal(k.length, 1);
    assert.deepEqual(atlanan, { disaridan: 0, adres: 3, zaman: 0, gecis: 1, tekrar_arama: 0 });
  });

  it("kayıtlarda adres, yol, sorgu dizgesi ve başlık yoktur: yalnız tanımlı alanlar", () => {
    const { k } = kayitlar([
      satir("https://www.ornek.com/gizli-yol?oturum=GIZLI-JETON", T0),
      satir("https://www.google.com/search?q=aranan+sey&sxsrf=GIZLI-IZ", T0 + DK),
    ]);
    for (const x of k) {
      assert.deepEqual(Object.keys(x).sort(), x.tip === "pc_ziyaret" ? ["adet", "alan", "an_ms", "son_ms", "tip"] : ["an_ms", "motor", "sorgu", "tip"]);
    }
    const metin = JSON.stringify(k);
    for (const yasak of ["gizli-yol", "oturum", "GIZLI", "sxsrf", "https", "www."]) assert.equal(metin.includes(yasak), false, yasak);
  });
});

describe("kulis-site: imleç dosyası", () => {
  it("gidiş-dönüş; bozuk, eski sürüm ve geçersiz profil atılır", () => {
    const d = { v: 1 as const, baslangic_ms: T0, profiller: { "chrome/Default": { id: 5, an_ms: T0, degisme_ms: 9, boyut: 10 } } };
    assert.deepEqual(siteDurumuCoz(siteDurumuYaz(d)), d);
    for (const bozuk of [null, "", "{", "[]", '{"v":2,"baslangic_ms":1}', '{"v":1}', '{"v":1,"baslangic_ms":1.5}']) assert.equal(siteDurumuCoz(bozuk), null, String(bozuk));
    assert.deepEqual(siteDurumuCoz('{"v":1,"baslangic_ms":1,"profiller":{"a":{"id":-1,"an_ms":1,"degisme_ms":1,"boyut":1},"b":"x"}}'), { v: 1, baslangic_ms: 1, profiller: {} });
  });
});

// ---------------------------------------------------------------------------------------------
// Okuma döngüsü: sahte geçmiş portu (birden çok tarayıcı ve profil, kilitli, kaybolan, temizlenen)
// ---------------------------------------------------------------------------------------------

interface SahteProfil {
  aile: TarayiciAilesi;
  satirlar: GecmisSatiri[];
  degisme_ms: number;
  /** Verilirse okuma bu nedenle başarısız (kilit, izin, bozuk dosya). */
  kilit?: string;
}

function sahteGecmis(profiller: Record<string, SahteProfil>) {
  const okumalar: { anahtar: string; sonraId: number; enErkenMs: number }[] = [];
  const port: GecmisPortu & { okumalar: typeof okumalar; profilCagrisi: number } = {
    okumalar,
    profilCagrisi: 0,
    profiller: async () => {
      port.profilCagrisi += 1;
      return Object.entries(profiller).map(([anahtar, p]): GecmisProfili => ({ anahtar, aile: p.aile, degisme_ms: p.degisme_ms, boyut: p.satirlar.length }));
    },
    oku: async (anahtar, sonraId, enErkenMs, azami): Promise<GecmisOkumasi> => {
      okumalar.push({ anahtar, sonraId, enErkenMs });
      const p = profiller[anahtar];
      if (p === undefined) return { durum: "yok" };
      if (p.kilit !== undefined) return { durum: "okunamadi", neden: p.kilit };
      const uygun = p.satirlar.filter((s) => s.id > sonraId && s.an_ms >= enErkenMs).sort((a, b) => a.id - b.id);
      return { durum: "tamam", satirlar: uygun.slice(0, azami), enBuyukId: Math.max(0, ...p.satirlar.map((s) => s.id)) };
    },
  };
  return port;
}

describe("kulis-site: okuma döngüsü", () => {
  it("birden çok tarayıcı ve profil; yalnız açılıştan sonrası; değişmeyen profil yeniden okunmaz", async () => {
    sonId = 0;
    const chrome: SahteProfil = { aile: "chromium", degisme_ms: 1, satirlar: [satir("https://eski.com/", T0 - 5 * DK), satir("https://ornek.com/", T0 + DK)] };
    const firefox: SahteProfil = { aile: "firefox", degisme_ms: 1, satirlar: [{ ...satir("https://baska.org/", T0 + 2 * DK), gecis: 1 }] };
    const edge2: SahteProfil = { aile: "chromium", degisme_ms: 1, satirlar: [satir("https://www.bing.com/search?q=deneme", T0 + 3 * DK)] };
    const gecmis = sahteGecmis({ "chrome/Default": chrome, "firefox/abc.default": firefox, "edge/Profile 2": edge2 });
    const aramalar = new Map<string, number>();
    const s = await siteleriOku({ gecmis, durum: yeniSiteDurumu(T0), simdiMs: T0 + 15 * DK, aramalar });
    assert.deepEqual(
      s.kayitlar.map((k) => (k.tip === "pc_ziyaret" ? k.alan : `${k.motor}:${k.sorgu}`)),
      ["ornek.com", "baska.org", "bing.com", "bing:deneme"],
    );
    assert.equal(s.ozet.okunan_profil, 3);
    assert.ok(gecmis.okumalar.every((o) => o.enErkenMs === T0));
    const ikinci = await siteleriOku({ gecmis, durum: s.durum, simdiMs: T0 + 30 * DK, aramalar });
    assert.equal(ikinci.ozet.degismeyen, 3);
    assert.equal(gecmis.okumalar.length, 3);
    // Yeni ziyaret: yalnız o profil, yalnız imleçten sonrası.
    chrome.satirlar.push(satir("https://yeni.net/", T0 + 20 * DK));
    chrome.degisme_ms = 2;
    const ucuncu = await siteleriOku({ gecmis, durum: ikinci.durum, simdiMs: T0 + 45 * DK, aramalar });
    assert.deepEqual(ucuncu.kayitlar.map((k) => k.tip === "pc_ziyaret" && k.alan), ["yeni.net"]);
    assert.equal(gecmis.okumalar.at(-1)?.sonraId, 2);
  });

  it("kilitli ya da bozuk profil: imleç yerinde kalır, öteki profiller okunur, kilit kalkınca kayıp yok", async () => {
    sonId = 0;
    const a: SahteProfil = { aile: "chromium", degisme_ms: 1, satirlar: [satir("https://ornek.com/", T0 + DK)], kilit: "EBUSY" };
    const b: SahteProfil = { aile: "chromium", degisme_ms: 1, satirlar: [satir("https://baska.org/", T0 + DK)] };
    const gecmis = sahteGecmis({ "chrome/Default": a, "brave/Default": b });
    const s = await siteleriOku({ gecmis, durum: yeniSiteDurumu(T0), simdiMs: T0 + 15 * DK, aramalar: new Map() });
    assert.deepEqual(s.kayitlar.map((k) => k.tip === "pc_ziyaret" && k.alan), ["baska.org"]);
    assert.deepEqual([s.ozet.okunamayan, s.ozet.nedenler], [1, ["EBUSY"]]);
    assert.equal(s.durum.profiller["chrome/Default"], undefined);
    delete a.kilit;
    const t = await siteleriOku({ gecmis, durum: s.durum, simdiMs: T0 + 30 * DK, aramalar: new Map() });
    assert.deepEqual(t.kayitlar.map((k) => k.tip === "pc_ziyaret" && k.alan), ["ornek.com"]);
  });

  it("tarayıcı yok, profil kayboldu, port atıyor: kayıt yok, hata yok, görünmeyen profilin imleci kalır", async () => {
    sonId = 0;
    const bos = await siteleriOku({ gecmis: sahteGecmis({}), durum: yeniSiteDurumu(T0), simdiMs: T0, aramalar: new Map() });
    assert.deepEqual([bos.kayitlar, bos.ozet.profil], [[], 0]);
    const imlec = { id: 9, an_ms: T0, degisme_ms: 1, boyut: 1 };
    const durum = { ...yeniSiteDurumu(T0), profiller: { "vivaldi/Default": imlec } };
    const kayboldu = await siteleriOku({ gecmis: sahteGecmis({}), durum, simdiMs: T0, aramalar: new Map() });
    assert.deepEqual(kayboldu.durum.profiller, { "vivaldi/Default": imlec });
    const atan: GecmisPortu = {
      profiller: async () => [{ anahtar: "chrome/Default", aile: "chromium", degisme_ms: 1, boyut: 1 }],
      oku: async () => {
        throw new Error("C:\\gizli\\yol\\History");
      },
    };
    const a = await siteleriOku({ gecmis: atan, durum: yeniSiteDurumu(T0), simdiMs: T0, aramalar: new Map() });
    assert.deepEqual([a.ozet.okunamayan, a.ozet.nedenler], [1, ["bilinmiyor"]]);
    const profilAtan: GecmisPortu = { profiller: async () => Promise.reject(new Error("x")), oku: async () => ({ durum: "yok" }) };
    assert.equal((await siteleriOku({ gecmis: profilAtan, durum: yeniSiteDurumu(T0), simdiMs: T0, aramalar: new Map() })).ozet.profil, 0);
  });

  it("geçmiş temizlendi (kimlikler baştan): okunan son andan sonrası okunur, eskiler yeniden yazılmaz", async () => {
    sonId = 100;
    const p: SahteProfil = { aile: "chromium", degisme_ms: 1, satirlar: [satir("https://ornek.com/", T0 + DK)] };
    const gecmis = sahteGecmis({ "edge/Default": p });
    const s = await siteleriOku({ gecmis, durum: yeniSiteDurumu(T0), simdiMs: T0 + 15 * DK, aramalar: new Map() });
    assert.equal(s.durum.profiller["edge/Default"]?.id, 101);
    sonId = 0;
    p.satirlar = [satir("https://ornek.com/", T0 + DK), satir("https://yeni.net/", T0 + 20 * DK)];
    p.degisme_ms = 2;
    const t = await siteleriOku({ gecmis, durum: s.durum, simdiMs: T0 + 30 * DK, aramalar: new Map() });
    assert.equal(t.ozet.bastan, 1);
    assert.deepEqual(t.kayitlar.map((k) => k.tip === "pc_ziyaret" && k.alan), ["yeni.net"]);
    assert.equal(t.durum.profiller["edge/Default"]?.id, 2);
  });

  it("büyük birikim parti parti okunur; sığmayan sonraki okumaya kalır ve değişme anı yazılmaz", async () => {
    sonId = 0;
    const n = KULIS_SABITLERI.SITE_AZAMI_SATIR * 4 + 10;
    const p: SahteProfil = { aile: "chromium", degisme_ms: 7, satirlar: Array.from({ length: n }, (_, i) => satir(`https://s${i % 50}.com/`, T0 + i)) };
    const gecmis = sahteGecmis({ "chrome/Default": p });
    const s = await siteleriOku({ gecmis, durum: yeniSiteDurumu(T0), simdiMs: T0 + DK, aramalar: new Map() });
    assert.equal(s.ozet.satir, KULIS_SABITLERI.SITE_AZAMI_SATIR * 4);
    assert.equal(s.durum.profiller["chrome/Default"]?.degisme_ms, 0);
    const t = await siteleriOku({ gecmis, durum: s.durum, simdiMs: T0 + DK, aramalar: new Map() });
    assert.equal(t.ozet.satir, 10);
    assert.equal(t.durum.profiller["chrome/Default"]?.degisme_ms, 7);
  });
});
