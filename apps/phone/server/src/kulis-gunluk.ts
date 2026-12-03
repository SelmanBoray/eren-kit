/**
 * Kulis gözlem günlüğü (KULIS-KAYNAKLAR.md §5.2): `<veri kökü>\kulis\gunluk\<gün>.jsonl` (yalnız eklenen
 * kayıtlar, satır başına JSON, tek artan sıra numarası) ve `durum.json` (sıra sayacı, günlük kimliği, teslim
 * geçmişi, PC yoklayıcısının denetim noktası). Ajanda deposuna (`eren.db`) girmez.
 *
 * Ömür [K]: telefonun teslim aldığı kayıt teslimden 7 gün sonra silinir (kayıt düzeyinde: gün dosyasının
 * süresi dolan satırları atılır). Teslim alınmayan kayıt en çok 60 gün bekler, sonra gün dosyasıyla düşer.
 *
 * Dayanıklılık: `durum.json` bir dizindir, verinin kendisi gün dosyalarındadır. Durum dosyası kaybolur ya da
 * bozulursa (elektrik kesintisi) gün dosyaları silinmez; sayaç ve dizin onlardan yeniden kurulur. Kurtarılamayan
 * tek şey günlük kimliği ve teslim geçmişidir: yeni kimlik verilir, telefon PC defterini baştan çeker (§5.3).
 *
 * Diske yalnız `satirKur`'un tek tek adını saydığı alanlar yazılır: kayda sonradan eklenen bir alan (ör. ham
 * başlık) buradan geçemez.
 */
import { KULIS_DURUM_DOSYASI, KULIS_GUNLUK_DIZINI, KULIS_SABITLERI } from "./kulis-tipler.ts";
import type { GunlukKaydi, KulisDiski, KulisKayit, KulisTur, PcHal, SiraliKayit } from "./kulis-tipler.ts";

/** Kaydın en son anı (aralıkta bitiş, ziyarette son ziyaret, aramada an). */
const kayitAni = (k: GunlukKaydi): number => (k.tip === "pc_ziyaret" ? k.son_ms : k.tip === "pc_arama" ? k.an_ms : k.bit_ms);
/** Yazılabilir kayıt: aralık boş değil, ziyaret aralığı ters değil. */
const gecerliMi = (k: GunlukKaydi): boolean =>
  k.tip === "pc_ziyaret" ? k.son_ms >= k.an_ms && k.adet >= 1 : k.tip === "pc_arama" ? k.sorgu !== "" : k.bit_ms > k.bas_ms;

export interface TeslimNoktasi {
  /** Bu sıraya kadar olan kayıtlar teslim alındı. */
  readonly sira: number;
  readonly an_ms: number;
}

export interface PcDurumu {
  /** Yoklayıcı şu an çalışıyor mu (servisin son yazdığı). */
  readonly calisiyor: boolean;
  /** Son örnek anı; kullanıcı kaynağı kapattıysa `null` (o aralık sınıflanmaz). */
  readonly son_ornek_ms: number | null;
  /** Çökmeye karşı denetim noktası: açık dilim ve hâl, son doğrulanan ana dek. Türetilmiş alanlardır. */
  readonly acik: readonly KulisKayit[];
}

export interface KulisDurumu {
  readonly v: 1;
  readonly gunluk_id: string;
  /** Verilen son sıra numarası. */
  readonly sira: number;
  readonly son_kayit_ms: number | null;
  /** Artan sırada; en eskisi 7 günlük silmenin dayanağıdır. */
  readonly teslim: readonly TeslimNoktasi[];
  /** Gün dosyası (`YYYY-MM-DD`, UTC) → içindeki sıra aralığı. */
  readonly dosyalar: Readonly<Record<string, { readonly ilk: number; readonly son: number }>>;
  readonly pc: PcDurumu;
}

/**
 * `yeni`: diskte kayıt yoktu, günlük baştan başladı. `okundu`: durum dosyası sağlamdı.
 * `yeniden_kuruldu`: durum dosyası yok ya da bozuktu; sayaç ve dizin gün dosyalarından kuruldu (yeni `gunluk_id`).
 */
export type YuklemeSonucu = "yeni" | "okundu" | "yeniden_kuruldu";

export interface KulisGunlugu {
  /**
   * Durumu okur, dosyalarla uzlaştırır, geçici dosya artıklarını süpürür. Okunur kaydı olan gün dosyasını silmez.
   * Silinemeyen artık ya da boş gün dosyası (başka süreç tutuyor) yüklemeyi durdurmaz.
   */
  yukle(): Promise<YuklemeSonucu>;
  /**
   * Yeniden adlandıramadan öldürülen yazmadan kalan geçici dosyaları siler (gün dosyasının ya da durumun
   * kopyasını taşırlar; ömür kuralları onları göremez). Hiçbir dosya oluşturmaz; silinen sayısını döner.
   * Silinemeyen dosya (başka süreç tutuyor) atlanır, sonraki süpürmede yeniden denenir.
   */
  artikSupur(): Promise<number>;
  /**
   * Hata verirse kayıtlar yeniden GÖNDERİLMEZ (baytlar diske inmiş olabilir; yeniden yazmak çift sayardı).
   * Verilen sıra numaraları yakılır: sonraki ekleme yeni sıralarla, yeni bir satırdan başlar.
   */
  ekle(kayitlar: readonly GunlukKaydi[], simdiMs: number): Promise<void>;
  pcDurumuYaz(pc: PcDurumu): Promise<void>;
  /** Kanalın teslim onayı (§5.3 değişmez 4): `sira`'ya kadar olanlar teslim alındı. */
  teslimAl(sira: number, simdiMs: number): Promise<void>;
  /** `sira`'dan sonraki kayıtlar, sıra artan, en çok `azami` (kanal için). */
  sonra(sira: number, azami: number): Promise<SiraliKayit[]>;
  /**
   * Kanalın silme isteği (§5.3 `sil`): `suzgec`'in tuttuğu kayıtlar gün dosyalarından silinir (dosya boşalırsa
   * dosya da). Sıra sayacı, günlük kimliği ve teslim geçmişi kalır: telefonun imleci geçerli kalır. Silinen
   * kayıt sayısını döner.
   */
  sil(suzgec: (k: SiraliKayit) => boolean): Promise<number>;
  /** Günlük kimliğini yeniler; teslim geçmişi boşalır (telefon baştan çeker, kayıtlar silinmez). */
  kimlikYenile(kimlik: string): Promise<void>;
  /** Ömür kurallarını uygular; silinen kayıt sayısını döner. */
  temizle(simdiMs: number): Promise<number>;
  durum(): KulisDurumu;
  /** Günlükteki son `pc_dilim` ve son izleme hâli kaydının bitişleri (denetim noktası çakışmasın diye). */
  sonBitisler(): { readonly dilim: number; readonly hal: number };
}

const GUN_DESENI = /^(\d{4}-\d{2}-\d{2})\.jsonl$/;
/** `atomikYaz`'ın geçici dosyası: `<hedef>.<pid>.<n>.tmp`. */
const ARTIK_DESENI = /\.\d+\.\d+\.tmp$/;

const utcGun = (ms: number): string => new Date(ms).toISOString().slice(0, 10);
const gunBasiMs = (gun: string): number => Date.parse(`${gun}T00:00:00.000Z`);
const dosyaAdi = (gun: string): string => `${KULIS_GUNLUK_DIZINI}/${gun}.jsonl`;

const HALLER: ReadonlySet<string> = new Set<PcHal>(["izlendi", "kilitli", "uyku", "kapali"]);

/** Kaydın diske giden biçimi. Alanlar tek tek sayılır; listede olmayan alan yazılmaz. */
export function satirKur(sira: number, k: GunlukKaydi): string {
  if (k.tip === "pc_hal") {
    return JSON.stringify({ sira, tip: k.tip, bas_ms: k.bas_ms, bit_ms: k.bit_ms, hal: k.hal });
  }
  // Z10: yalnız alan adı ve sayılar; adres ve başlık alanı yoktur.
  if (k.tip === "pc_ziyaret") {
    return JSON.stringify({ sira, tip: k.tip, an_ms: k.an_ms, son_ms: k.son_ms, alan: k.alan, adet: k.adet });
  }
  if (k.tip === "pc_arama") {
    return JSON.stringify({ sira, tip: k.tip, an_ms: k.an_ms, motor: k.motor, sorgu: k.sorgu });
  }
  return JSON.stringify({
    sira,
    tip: k.tip,
    bas_ms: k.bas_ms,
    bit_ms: k.bit_ms,
    uyg: k.uyg,
    ad: k.ad,
    tur: k.tur,
    site: k.site,
    proje: k.proje,
    baslik: k.baslik,
    sanatci: k.sanatci,
  });
}

const sayiMi = (v: unknown): v is number => typeof v === "number" && Number.isFinite(v);
const metinMi = (v: unknown): v is string => typeof v === "string";
/** Sıra kanalın imlecidir (`GozlemSira`): tam sayı, 0..2^53-1. Kesirli sıra parça zarfını hiç geçemezdi. */
const siraMi = (v: unknown): v is number => Number.isSafeInteger(v) && (v as number) >= 0;

/** Günlük satırını çözer; biçim tutmuyorsa (sıra tam sayı değilse de) `null`. */
export function satirCoz(satir: string): SiraliKayit | null {
  let j: unknown;
  try {
    j = JSON.parse(satir);
  } catch {
    return null;
  }
  if (typeof j !== "object" || j === null) return null;
  const o = j as Record<string, unknown>;
  const { sira, bas_ms, bit_ms } = o;
  if (!siraMi(sira)) return null;
  if (o["tip"] === "pc_ziyaret") {
    const { an_ms, son_ms, alan, adet } = o;
    if (!sayiMi(an_ms) || !sayiMi(son_ms) || son_ms < an_ms || !metinMi(alan) || !siraMi(adet) || adet < 1) return null;
    return { sira, tip: "pc_ziyaret", an_ms, son_ms, alan, adet };
  }
  if (o["tip"] === "pc_arama") {
    const { an_ms, motor, sorgu } = o;
    if (!sayiMi(an_ms) || !metinMi(motor) || !metinMi(sorgu)) return null;
    return { sira, tip: "pc_arama", an_ms, motor, sorgu };
  }
  if (!sayiMi(bas_ms) || !sayiMi(bit_ms)) return null;
  if (o["tip"] === "pc_hal") {
    const hal = o["hal"];
    if (!metinMi(hal) || !HALLER.has(hal)) return null;
    return { sira, tip: "pc_hal", bas_ms, bit_ms, hal: hal as PcHal };
  }
  if (o["tip"] === "pc_dilim") {
    const { uyg, ad, tur, site, proje, baslik, sanatci } = o;
    if (!metinMi(uyg) || !metinMi(ad) || !metinMi(tur)) return null;
    return {
      sira,
      tip: "pc_dilim",
      bas_ms,
      bit_ms,
      uyg,
      ad,
      tur: tur as KulisTur,
      ...(metinMi(site) ? { site } : {}),
      ...(metinMi(proje) ? { proje } : {}),
      ...(metinMi(baslik) ? { baslik } : {}),
      ...(metinMi(sanatci) ? { sanatci } : {}),
    };
  }
  return null;
}

const satirlariCoz = (icerik: string): SiraliKayit[] => {
  const liste: SiraliKayit[] = [];
  for (const ham of icerik.split("\n")) {
    // Elektrik kesintisinden kalan NUL dizisi, ardından eklenen sağlam kaydı yutmasın.
    const satir = ham.replace(/^\0+/, "");
    if (satir.trim() === "") continue;
    const k = satirCoz(satir);
    if (k !== null) liste.push(k);
  }
  return liste;
};

const BOS_PC: PcDurumu = { calisiyor: false, son_ornek_ms: null, acik: [] };

/** `durum.json` içeriğini doğrular; tutmuyorsa `null` (günlük, gün dosyalarından yeniden kurulur). */
export function durumCoz(icerik: string | null): KulisDurumu | null {
  if (icerik === null) return null;
  let j: unknown;
  try {
    j = JSON.parse(icerik);
  } catch {
    return null;
  }
  if (typeof j !== "object" || j === null) return null;
  const o = j as Record<string, unknown>;
  if (o["v"] !== 1 || !metinMi(o["gunluk_id"]) || o["gunluk_id"] === "" || !sayiMi(o["sira"]) || o["sira"] < 0 || o["sira"] > Number.MAX_SAFE_INTEGER) return null;
  const teslim: TeslimNoktasi[] = [];
  if (Array.isArray(o["teslim"])) {
    for (const t of o["teslim"] as unknown[]) {
      if (typeof t !== "object" || t === null) continue;
      const { sira, an_ms } = t as Record<string, unknown>;
      if (sayiMi(sira) && sayiMi(an_ms)) teslim.push({ sira, an_ms });
    }
  }
  teslim.sort((x, y) => x.sira - y.sira);
  const dosyalar: Record<string, { ilk: number; son: number }> = {};
  if (typeof o["dosyalar"] === "object" && o["dosyalar"] !== null) {
    for (const [gun, v] of Object.entries(o["dosyalar"] as Record<string, unknown>)) {
      if (!/^\d{4}-\d{2}-\d{2}$/.test(gun) || typeof v !== "object" || v === null) continue;
      const { ilk, son } = v as Record<string, unknown>;
      if (sayiMi(ilk) && sayiMi(son) && son >= ilk) dosyalar[gun] = { ilk, son };
    }
  }
  let pc: PcDurumu = BOS_PC;
  if (typeof o["pc"] === "object" && o["pc"] !== null) {
    const p = o["pc"] as Record<string, unknown>;
    const acik: KulisKayit[] = [];
    if (Array.isArray(p["acik"])) {
      for (const a of p["acik"] as unknown[]) {
        // Denetim noktası da günlük satırıyla aynı süzgeçten geçer.
        const k = satirCoz(JSON.stringify({ ...(typeof a === "object" && a !== null ? a : {}), sira: 0 }));
        if (k !== null && (k.tip === "pc_dilim" || k.tip === "pc_hal") && k.bit_ms > k.bas_ms) {
          const { sira: _sira, ...kayit } = k;
          acik.push(kayit as KulisKayit);
        }
      }
    }
    pc = { calisiyor: p["calisiyor"] === true, son_ornek_ms: sayiMi(p["son_ornek_ms"]) ? p["son_ornek_ms"] : null, acik };
  }
  return {
    v: 1,
    gunluk_id: o["gunluk_id"],
    sira: Math.floor(o["sira"]),
    son_kayit_ms: sayiMi(o["son_kayit_ms"]) ? o["son_kayit_ms"] : null,
    teslim,
    dosyalar,
    pc,
  };
}

/** Diskte duran ve henüz teslim alınmamış kayıt sayısı. */
export function bekleyenSayisi(d: KulisDurumu): number {
  const teslimSira = d.teslim[d.teslim.length - 1]?.sira ?? 0;
  let n = 0;
  for (const { ilk, son } of Object.values(d.dosyalar)) n += Math.max(0, son - Math.max(ilk - 1, teslimSira));
  return n;
}

export function kulisGunluguKur(b: { disk: KulisDiski; rastgeleKimlik: () => string }): KulisGunlugu {
  const { disk } = b;
  let d: KulisDurumu = { v: 1, gunluk_id: "", sira: 0, son_kayit_ms: null, teslim: [], dosyalar: {}, pc: BOS_PC };
  let bitisler = { dilim: 0, hal: 0 };
  let kuyruk: Promise<unknown> = Promise.resolve();
  /** Eklemesi hata vermiş gün dosyaları: sonu yarım satır olabilir, sonraki ekleme yeni satırdan başlar. */
  const yarim = new Set<string>();

  /** Bütün işlemler tek sırada: ekleme ile temizliğin yeniden yazması çakışmaz. */
  const sirala = <T>(f: () => Promise<T>): Promise<T> => {
    const p = kuyruk.then(f, f);
    kuyruk = p.catch(() => undefined);
    return p;
  };

  const durumYaz = (): Promise<void> => disk.atomikYaz(KULIS_DURUM_DOSYASI, `${JSON.stringify(d)}\n`);

  const gunDosyalari = async (): Promise<string[]> => {
    const gunler: string[] = [];
    for (const ad of await disk.listele(KULIS_GUNLUK_DIZINI)) {
      const e = GUN_DESENI.exec(ad);
      if (e !== null) gunler.push(e[1] as string);
    }
    return gunler.sort();
  };

  const bitisleriIsle = (kayitlar: readonly GunlukKaydi[]): void => {
    for (const k of kayitlar) {
      if (k.tip === "pc_dilim") bitisler.dilim = Math.max(bitisler.dilim, k.bit_ms);
      else if (k.tip === "pc_hal" && (k.hal === "izlendi" || k.hal === "kilitli")) bitisler.hal = Math.max(bitisler.hal, k.bit_ms);
    }
  };

  const artikSupur = async (): Promise<number> => {
    let silinen = 0;
    // Dosyayı başka süreç tutuyorsa (virüs taraması) atlanır: süpürme her yüklemede ve saatte bir yeniden koşar.
    const sil = async (ad: string): Promise<void> => {
      try {
        await disk.sil(ad);
        silinen += 1;
      } catch {
        // sonraki süpürmede
      }
    };
    // Kökte yalnız durumun kopyaları: `ayar.json`'u başka süreç de (`eren kulis pc`) yazar, onun süren yazması
    // bozulmasın; ayar kopyası kişisel veri de taşımaz. Durumu ve gün dosyalarını yalnız bu süreç yazar ve bütün
    // yazmalar bu sıradadır: burada görülen geçici dosya ölü bir yazmadan kalmıştır.
    for (const ad of await disk.listele("")) {
      if (ad.startsWith(`${KULIS_DURUM_DOSYASI}.`) && ARTIK_DESENI.test(ad)) await sil(ad);
    }
    for (const ad of await disk.listele(KULIS_GUNLUK_DIZINI)) {
      if (ARTIK_DESENI.test(ad)) await sil(`${KULIS_GUNLUK_DIZINI}/${ad}`);
    }
    return silinen;
  };

  const yukle = async (): Promise<YuklemeSonucu> => {
    // Süpürme yüklemenin ön koşulu değildir: başarısız olursa günlük yine yüklenir.
    await artikSupur().catch(() => 0);
    const okunan = durumCoz(await disk.oku(KULIS_DURUM_DOSYASI));
    const gunler = await gunDosyalari();
    bitisler = { dilim: 0, hal: 0 };
    const dosyalar: Record<string, { ilk: number; son: number }> = {};
    let sira = okunan?.sira ?? 0;
    let sonBitis = 0;
    for (const [i, gun] of gunler.entries()) {
      const sonIki = i >= gunler.length - 2;
      const bilinen = okunan?.dosyalar[gun];
      // Dizinde olmayan ve son iki dosya okunur: çökme, eklemeden sonra ama durum yazılmadan önce olmuş olabilir.
      // Durum yoksa ya da bozuksa hepsi okunur: dizin dosyalardan kurulur, veri silinmez.
      if (bilinen !== undefined && !sonIki) {
        dosyalar[gun] = bilinen;
        continue;
      }
      const icerik = (await disk.oku(dosyaAdi(gun))) ?? "";
      const kayitlar = satirlariCoz(icerik);
      if (kayitlar.length === 0) {
        // Silinemezse (başka süreç tutuyor) dizine girmeden durur; sonraki yükleme yeniden dener.
        await disk.sil(dosyaAdi(gun)).catch(() => undefined);
        continue;
      }
      // Yarım kalmış son satır kapatılır: sonraki ekleme onunla aynı satıra düşüp okunmaz olmasın.
      if (!icerik.endsWith("\n")) await disk.ekle(dosyaAdi(gun), "\n");
      let ilk = Infinity;
      let son = 0;
      for (const k of kayitlar) {
        ilk = Math.min(ilk, k.sira);
        son = Math.max(son, k.sira);
        sonBitis = Math.max(sonBitis, kayitAni(k));
      }
      dosyalar[gun] = { ilk, son };
      sira = Math.max(sira, son);
      if (sonIki) bitisleriIsle(kayitlar);
    }
    if (okunan !== null) {
      d = { ...okunan, sira, dosyalar };
      return "okundu";
    }
    // Kimlik ve teslim geçmişi kurtarılamaz: yeni kimlikle telefon baştan çeker, hiçbir kayıt atlanmaz. Eski
    // kimliği sürdürmek güvenli olmazdı: silinmiş kayıtların sıraları yeniden verilebilir, telefon yenileri atlardı.
    const kurtarildi = Object.keys(dosyalar).length > 0;
    d = {
      v: 1,
      gunluk_id: b.rastgeleKimlik(),
      sira,
      son_kayit_ms: kurtarildi ? sonBitis : null,
      teslim: [],
      dosyalar,
      pc: BOS_PC,
    };
    await durumYaz();
    return kurtarildi ? "yeniden_kuruldu" : "yeni";
  };

  const ekle = async (kayitlar: readonly GunlukKaydi[], simdiMs: number): Promise<void> => {
    const gecerli = kayitlar.filter(gecerliMi);
    if (gecerli.length === 0) return;
    const gun = utcGun(simdiMs);
    let sira = d.sira;
    const ilk = sira + 1;
    let metin = "";
    for (const k of gecerli) metin += `${satirKur(++sira, k)}\n`;
    const onceki = d.dosyalar[gun];
    const dosyalar = { ...d.dosyalar, [gun]: { ilk: onceki?.ilk ?? ilk, son: sira } };
    try {
      await disk.ekle(dosyaAdi(gun), (yarim.has(gun) ? "\n" : "") + metin);
    } catch (e) {
      // Hata, baytlar dosyaya indikten sonra da gelebilir (diske boşaltma, kapatma) ya da yazma yarıda kalmış
      // olabilir; hangisi olduğu bilinemez. Kayıtlar inmiş sayılır: sıraları bir daha verilmez (boşluk zararsız,
      // çift sıra telefonun artımlı çekişini bozar), dizin onları kapsar (`sonra` atlamasın) ve bu dosyaya
      // sonraki ekleme yeni satırdan başlar (yarım satıra yapışmasın; boş satır okurken atlanır).
      yarim.add(gun);
      d = { ...d, sira, dosyalar };
      throw e;
    }
    yarim.delete(gun);
    d = { ...d, sira, son_kayit_ms: simdiMs, dosyalar };
    bitisleriIsle(gecerli);
    await durumYaz();
  };

  const temizle = async (simdiMs: number): Promise<number> => {
    // Teslimden 7 gün geçmiş en yüksek sıra: oraya kadar olan her kayıt silinir.
    let esik = 0;
    for (const t of d.teslim) if (t.an_ms <= simdiMs - KULIS_SABITLERI.TESLIM_SONRASI_MS) esik = Math.max(esik, t.sira);
    const dosyalar = { ...d.dosyalar };
    let silinen = 0;
    for (const gun of Object.keys(dosyalar).sort()) {
      const { ilk, son } = dosyalar[gun] as { ilk: number; son: number };
      const suresiDoldu = gunBasiMs(gun) + KULIS_SABITLERI.AZAMI_BEKLEME_MS <= simdiMs;
      if (suresiDoldu || son <= esik) {
        await disk.sil(dosyaAdi(gun));
        delete dosyalar[gun];
        silinen += son - ilk + 1;
      } else if (ilk <= esik) {
        const kalan = satirlariCoz((await disk.oku(dosyaAdi(gun))) ?? "").filter((k) => k.sira > esik);
        if (kalan.length === 0) {
          await disk.sil(dosyaAdi(gun));
          delete dosyalar[gun];
        } else {
          await disk.atomikYaz(dosyaAdi(gun), kalan.map((k) => `${satirKur(k.sira, k)}\n`).join(""));
          dosyalar[gun] = { ilk: esik + 1, son };
        }
        silinen += esik - ilk + 1;
      }
    }
    // Eşiği veren teslim noktası kalır (bir sonraki temizlik aynı eşiği yeniden bulsun), eskileri atılır.
    const teslim = d.teslim.filter((t) => t.sira >= esik);
    if (silinen > 0 || teslim.length !== d.teslim.length) {
      d = { ...d, dosyalar, teslim };
      await durumYaz();
    }
    return silinen;
  };

  return {
    yukle: () => sirala(yukle),
    artikSupur: () => sirala(artikSupur),
    ekle: (kayitlar, simdiMs) => sirala(() => ekle(kayitlar, simdiMs)),
    pcDurumuYaz: (pc) =>
      sirala(async () => {
        d = { ...d, pc };
        await durumYaz();
      }),
    teslimAl: (sira, simdiMs) =>
      sirala(async () => {
        const s = Math.min(Math.floor(sira), d.sira);
        const son = d.teslim[d.teslim.length - 1];
        if (!(s > (son?.sira ?? 0))) return;
        d = { ...d, teslim: [...d.teslim, { sira: s, an_ms: simdiMs }] };
        await durumYaz();
      }),
    sonra: (sira, azami) =>
      sirala(async () => {
        const liste: SiraliKayit[] = [];
        // Dosyalar ilk sıralarına göre okunur (saat geri alınınca gün adı sırası sıra numarası sırası değildir).
        // Elde `azami` kayıt varken ilk sırası onların en büyüğünden büyük olan dosya hiçbirinin yerini alamaz.
        const gunler = Object.entries(d.dosyalar)
          .filter(([, a]) => a.son > sira)
          .sort(([, x], [, y]) => x.ilk - y.ilk);
        for (const [gun, a] of gunler) {
          if (liste.length >= azami) {
            liste.sort((x, y) => x.sira - y.sira);
            if (a.ilk > (liste[azami - 1] as SiraliKayit).sira) break;
          }
          for (const k of satirlariCoz((await disk.oku(dosyaAdi(gun))) ?? "")) {
            if (k.sira > sira) liste.push(k);
          }
        }
        return liste.sort((x, y) => x.sira - y.sira).slice(0, Math.max(0, azami));
      }),
    sil: (suzgec) =>
      sirala(async () => {
        const dosyalar = { ...d.dosyalar };
        let silinen = 0;
        for (const gun of Object.keys(dosyalar).sort()) {
          const tum = satirlariCoz((await disk.oku(dosyaAdi(gun))) ?? "");
          const kalan = tum.filter((k) => !suzgec(k));
          if (kalan.length === tum.length) continue;
          silinen += tum.length - kalan.length;
          if (kalan.length === 0) {
            await disk.sil(dosyaAdi(gun));
            delete dosyalar[gun];
          } else {
            await disk.atomikYaz(dosyaAdi(gun), kalan.map((k) => `${satirKur(k.sira, k)}\n`).join(""));
            const onceki = dosyalar[gun] as { ilk: number; son: number };
            dosyalar[gun] = { ilk: Math.min(...kalan.map((k) => k.sira)), son: onceki.son };
          }
          // Dosya yeniden yazıldı ya da silindi: sonu artık yarım satır değil.
          yarim.delete(gun);
        }
        if (silinen > 0) {
          d = { ...d, dosyalar };
          await durumYaz();
        }
        return silinen;
      }),
    kimlikYenile: (kimlik) =>
      sirala(async () => {
        d = { ...d, gunluk_id: kimlik, teslim: [] };
        await durumYaz();
      }),
    temizle: (simdiMs) => sirala(() => temizle(simdiMs)),
    durum: () => d,
    sonBitisler: () => bitisler,
  };
}
