/**
 * Turne T2: vestiyer deposu, PC'nin kör posta kutusu (`docs/VESTIYER.md` §10, §13; TURNE.md §4.2, §4.5).
 * `<veri kökü>\vestiyer\` altında, `eren.db`'nin dışında:
 *
 *   vestiyer\eslesme.json                    device_id ↔ bag_id eşlemesi (ikisi de tekil)
 *   vestiyer\k<bag_id>\kutu.json             kutu_id (16 hex, rastgele) ve son sıra
 *   vestiyer\k<bag_id>\z<16 hane sıra>.json  teslim edilmemiş tek zarf: sıra, yuva, gönderen, konma anı, zarf
 *
 * Zarf opaktır: depo onu açmaz, açacak anahtarı ve aracı yoktur; yalnız gönderen, alıcı, `zarf_id`, yuva, boy ve
 * zamanı bilir. Belleğe yalnız bu üst bilgi alınır (zarf başına sabit boy; alıcı başına en çok 2 000), zarfın kendisi
 * yalnız `al` sırasında diskten okunur. Sınırlar: alıcı başına 2 000 zarf ve 32 MiB, bunun içinde gönderen başına
 * 1 000 zarf ve 16 MiB; 30 günü geçen zarf silinir. Disk toplamı eşleşmiş cihaz sayısıyla sınırlıdır: eşlemesi
 * olmayan alıcıya zarf konmaz (`alici_bilinmiyor`).
 *
 * Bozuk veri hiçbir şeyi tıkamaz: okunamayan ya da kurala uymayan zarf dosyası atlanır, silinir ve sayılır (imleç
 * onu da geçer); okunamayan `kutu.json` yeni `kutu_id` ile yeniden kurulur (istemci imleci sıfırlar, hiçbir zarf
 * kaybolmaz); bozuk `eslesme.json` boş sayılır, sahipsiz kalan kutular yalnız 30 günle boşalır. Sayaç diske zarftan
 * önce yazılır: çökme yalnız sıra boşluğu bırakır, sıra hiç geri gitmez. Okunamayan (kilitli) dosya bütün depoyu
 * durdurmaz: yüklemede okunamayan zarf dosyası silinmez, bu oturumda görünmez ve sırası yeniden verilmez; yüklenemeyen
 * kutu belleğe alınmaz, ona yazılmaz (iş atar), ilk erişimde ve bakımda yeniden yüklenir; silinemeyen artık atlanır.
 *
 * Bağ yenileyen cihazın (aynı `device_id`, yeni `bag_id`) eski kutusu ve eski bağla öteki kutulara bıraktığı teslim
 * edilmemiş zarflar silinir: gönderen alt kotası cihaz başına kalır, bağ başına değil.
 *
 * Bütün işler tek iş sırasındadır. Diske yalnız `VestiyerDiski` portundan dokunur. Günlüğe yalnız olay adı, cihaz
 * kimliği, sayı ve bayt; hata için yalnız türü yazılır. Bu modülü yalnız `ana.ts` içe aktarır
 * (`vestiyer-bagimlilik.test.ts`).
 */
import { BAG_ID_DESENI, semaylaDenetle, sha256Hex, TURNE_SINIRLARI, TurneZarf, utf8Bayt, VESTIYER_GONDEREN_SINIRLARI, VESTIYER_SINIRLARI } from "@eren/protocol";
import type { TurneZarf as TurneZarfTipi } from "@eren/protocol";
import type {
  Gunluk,
  IptalEt,
  RastgelePortu,
  SaatPortu,
  VestiyerDeposu,
  VestiyerDiski,
  VestiyerKoySonucu,
  VestiyerKota,
  VestiyerKutuHali,
  VestiyerKutuOgesi,
  VestiyerKutuOkumasi,
  ZamanlayiciPortu,
} from "./sozlesme.ts";

/** `<veri kökü>` altındaki klasör adı. */
export const VESTIYER_KLASORU = "vestiyer";
/** Okuma hatası (dosya kilidi vb.) bu kadar art arda sürerse zarf atlanır: tek dosya kutuyu süresiz tıkamaz. */
export const VESTIYER_OKUMA_DENEMESI = 3;
/** Gerçek portun yarım yazım uzantısı. */
export const VESTIYER_YARIM_UZANTISI = ".yaziliyor";
const BAKIM_ARALIGI_MS = 60 * 60 * 1000;

const MODUL = "vestiyer";
const ESLESME = "eslesme.json";
const KUTU = "kutu.json";
const SILINECEK = "silinecek-";
const ALAN_DESENI = /^k([0-9a-f]{32})$/;
const ZARF_DOSYASI = /^z(\d{16})\.json$/;
const KUTU_ID_DESENI = /^[0-9a-f]{16}$/;

interface Oge {
  readonly sira: number;
  readonly yuva: string;
  readonly gonderen: string;
  readonly zarf_id: string;
  readonly konma_ms: number;
  readonly bayt: number;
  /** Zarf metninin özeti: aynı `zarf_id`'nin aynı baytlarla yeniden yollanması (giden kuyruk) tanınır. */
  readonly oz: string;
  okumaHatasi: number;
}

interface Kutu {
  readonly bag_id: string;
  kutu_id: string;
  son_sira: number;
  ogeler: Oge[];
}

const alanAdi = (bag_id: string): string => `k${bag_id}`;
const zarfDosyasi = (sira: number): string => `z${String(sira).padStart(16, "0")}.json`;
const guvenliSayi = (v: unknown): v is number => typeof v === "number" && Number.isSafeInteger(v) && v >= 0;
const hataTuru = (e: unknown): string => (e instanceof Error ? e.name : typeof e);

export interface VestiyerDeposuBagimliliklari {
  disk: VestiyerDiski;
  saat: SaatPortu;
  zamanlayici: Pick<ZamanlayiciPortu, "herAralik">;
  rastgele: Pick<RastgelePortu, "baytlar">;
  gunluk: Gunluk;
  /** Cihaz hâlâ ajanda kapsamında eşleşmiş mi (gerçeği `eren.db`'den). Atarsa eşleşmiş sayılır (silme yapılmaz). */
  eslesmisMi: (device_id: string) => boolean;
}

/** Diskteki zarf dosyası; kurala uymuyorsa `null`. */
const zarfKaydiCoz = (metin: string, sira: number, bag_id: string): { kayit: Omit<Oge, "okumaHatasi">; zarf: TurneZarfTipi } | null => {
  let x: unknown;
  try {
    x = JSON.parse(metin);
  } catch {
    return null;
  }
  if (typeof x !== "object" || x === null || Array.isArray(x)) return null;
  const d = x as Record<string, unknown>;
  if (d.surum !== 1 || d.sira !== sira || typeof d.yuva !== "string" || !BAG_ID_DESENI.test(d.yuva) || !guvenliSayi(d.konma_ms)) return null;
  const s = semaylaDenetle(TurneZarf, d.zarf);
  if (!s.ok || s.mesaj.alici !== bag_id || s.mesaj.gonderen !== d.gonderen) return null;
  const zm = JSON.stringify(s.mesaj);
  const b = utf8Bayt(zm);
  return {
    kayit: { sira, yuva: d.yuva, gonderen: s.mesaj.gonderen, zarf_id: s.mesaj.zarf_id, konma_ms: d.konma_ms, bayt: b.length, oz: sha256Hex(b) },
    zarf: s.mesaj,
  };
};

export const vestiyerDeposuKur = (b: VestiyerDeposuBagimliliklari): VestiyerDeposu => {
  const { disk, saat, zamanlayici, rastgele, gunluk } = b;
  let sira: Promise<unknown> = Promise.resolve();
  let periyot: IptalEt | null = null;
  let yuklendi = false;
  let yoklamaBekliyor = false;
  /** bag_id → device_id ve tersi; ikisi de tekil. */
  let eslemeler = new Map<string, string>();
  let cihazdan = new Map<string, string>();
  let kutular = new Map<string, Kutu>();
  /** Dizini diskte olan ama yüklenemeyen kutular (okuma hatası): yeniden yüklenene dek hiçbir iş onlara yazmaz. */
  let yuklenemeyen = new Set<string>();

  const sirada = <T>(f: () => Promise<T>): Promise<T> => {
    const p = sira.then(f);
    sira = p.catch(() => undefined);
    return p;
  };

  const eslesmisMi = (device_id: string): boolean => {
    try {
      return b.eslesmisMi(device_id);
    } catch (e) {
      gunluk.hata(MODUL, "vestiyer_eslesme_okunamadi", { hata_turu: hataTuru(e) });
      return true;
    }
  };

  const sessizSil = async (yol: readonly string[]): Promise<boolean> => {
    try {
      await disk.dosyaSil(yol);
      return true;
    } catch (e) {
      gunluk.hata(MODUL, "vestiyer_silme_hatasi", { hata_turu: hataTuru(e) });
      return false;
    }
  };

  const eslesmeYaz = (): Promise<void> =>
    disk.atomikYaz(
      [ESLESME],
      `${JSON.stringify({ surum: 1, eslesmeler: [...eslemeler].map(([bag_id, device_id]) => ({ device_id, bag_id })) })}\n`,
    );

  const kutuYaz = (k: Kutu, son_sira: number): Promise<void> =>
    disk.atomikYaz([alanAdi(k.bag_id), KUTU], `${JSON.stringify({ surum: 1, bag_id: k.bag_id, kutu_id: k.kutu_id, son_sira })}\n`);

  const yeniKutuId = (): string => Buffer.from(rastgele.baytlar(8)).toString("hex");

  const kota = (k: Kutu): VestiyerKota => ({
    azami_bayt: VESTIYER_SINIRLARI.BEKLEYEN_BAYT,
    kullanilan_bayt: k.ogeler.reduce((t, o) => t + o.bayt, 0),
    azami_zarf: VESTIYER_SINIRLARI.BEKLEYEN_ZARF,
  });

  // ------------------------------------------------------------------------------------------
  // Yükleme
  // ------------------------------------------------------------------------------------------

  const eslesmeOku = async (): Promise<Map<string, string>> => {
    const m = new Map<string, string>();
    const metin = await disk.oku([ESLESME]);
    if (metin === null) return m;
    let x: unknown;
    try {
      x = JSON.parse(metin);
    } catch {
      x = null;
    }
    const liste = (x as { surum?: unknown; eslesmeler?: unknown } | null)?.eslesmeler;
    if ((x as { surum?: unknown } | null)?.surum !== 1 || !Array.isArray(liste)) {
      gunluk.hata(MODUL, "vestiyer_eslesme_bozuk", {});
      return m;
    }
    const cihazlar = new Set<string>();
    let atlanan = 0;
    for (const e of liste as unknown[]) {
      const d = e as { device_id?: unknown; bag_id?: unknown } | null;
      const id = d?.device_id;
      const bag = d?.bag_id;
      if (typeof id !== "string" || id.length === 0 || id.length > 256 || typeof bag !== "string" || !BAG_ID_DESENI.test(bag) || m.has(bag) || cihazlar.has(id)) {
        atlanan += 1;
        continue;
      }
      m.set(bag, id);
      cihazlar.add(id);
    }
    if (atlanan > 0) gunluk.uyari(MODUL, "vestiyer_eslesme_atlandi", { adet: atlanan });
    return m;
  };

  const kutuYukle = async (bag_id: string): Promise<{ kutu: Kutu; atlanan: number }> => {
    const alan = alanAdi(bag_id);
    let atlanan = 0;
    /** Okunamayan (kilitli) zarf dosyalarının en büyük sırası: dosya yerinde kalır, sırası yeniden verilmez. */
    let okunamayan = 0;
    const ogeler: Oge[] = [];
    for (const ad of await disk.listele([alan])) {
      if (ad.endsWith(VESTIYER_YARIM_UZANTISI)) {
        await sessizSil([alan, ad]);
        continue;
      }
      const e = ZARF_DOSYASI.exec(ad);
      if (e === null) continue;
      const s = Number(e[1]);
      let c: ReturnType<typeof zarfKaydiCoz> = null;
      if (Number.isSafeInteger(s) && s >= 1) {
        let metin: string | null;
        try {
          metin = await disk.oku([alan, ad]);
        } catch (err) {
          // Silinmez (geçici kilit olabilir): bu oturumda görünmez, sonraki yüklemede yeniden denenir.
          gunluk.hata(MODUL, "vestiyer_okuma_hatasi", { hata_turu: hataTuru(err), deneme: 0 });
          okunamayan = Math.max(okunamayan, s);
          continue;
        }
        c = metin === null ? null : zarfKaydiCoz(metin, s, bag_id);
      }
      if (c === null) {
        atlanan += 1;
        await sessizSil([alan, ad]);
        continue;
      }
      ogeler.push({ ...c.kayit, okumaHatasi: 0 });
    }
    ogeler.sort((x, y) => x.sira - y.sira);
    // Yarım kalan `koy` (yenisi yazıldı, eskisi silinemeden çökme): aynı (gönderen, yuva) ve aynı (gönderen, zarf_id)
    // için en yenisi kalır.
    const tut: Oge[] = [];
    const yuvalar = new Set<string>();
    const idler = new Set<string>();
    for (const o of [...ogeler].reverse()) {
      const ky = `${o.gonderen}/${o.yuva}`;
      const ki = `${o.gonderen}/${o.zarf_id}`;
      if (yuvalar.has(ky) || idler.has(ki)) {
        await sessizSil([alan, zarfDosyasi(o.sira)]);
        continue;
      }
      yuvalar.add(ky);
      idler.add(ki);
      tut.unshift(o);
    }
    const enBuyuk = Math.max(tut.at(-1)?.sira ?? 0, okunamayan);
    let durum: { kutu_id: string; son_sira: number } | null = null;
    const km = await disk.oku([alan, KUTU]);
    if (km !== null) {
      try {
        const d = JSON.parse(km) as Record<string, unknown>;
        if (d.surum === 1 && d.bag_id === bag_id && typeof d.kutu_id === "string" && KUTU_ID_DESENI.test(d.kutu_id) && guvenliSayi(d.son_sira)) {
          durum = { kutu_id: d.kutu_id, son_sira: d.son_sira };
        }
      } catch {
        durum = null;
      }
    }
    const kutu: Kutu = { bag_id, kutu_id: durum?.kutu_id ?? "", son_sira: durum?.son_sira ?? 0, ogeler: tut };
    // Sayaç okunamıyor ya da zarflardan geride: sıra geri gidemez, kutu yeni kimlikle kurulur (istemci baştan alır).
    if (durum === null || durum.son_sira < enBuyuk) {
      kutu.kutu_id = yeniKutuId();
      kutu.son_sira = enBuyuk;
      await kutuYaz(kutu, kutu.son_sira);
      gunluk.uyari(MODUL, "vestiyer_kutu_yeniden_kuruldu", { zarf: tut.length });
    }
    return { kutu, atlanan };
  };

  const yukle = async (): Promise<void> => {
    const e = await eslesmeOku();
    const yeniKutular = new Map<string, Kutu>();
    let atlanan = 0;
    const yeniYuklenemeyen = new Set<string>();
    for (const ad of await disk.listele([])) {
      if (ad.startsWith(SILINECEK)) {
        // Silinemeyen artık (kilitli dosya) yüklemeyi durdurmaz; sonraki yüklemede yeniden denenir.
        await disk.dizinSil([ad]).catch((err: unknown) => gunluk.hata(MODUL, "vestiyer_silme_hatasi", { hata_turu: hataTuru(err) }));
        continue;
      }
      if (ad.endsWith(VESTIYER_YARIM_UZANTISI)) {
        await sessizSil([ad]);
        continue;
      }
      const m = ALAN_DESENI.exec(ad);
      if (m === null) continue;
      const bag_id = m[1] as string;
      try {
        const y = await kutuYukle(bag_id);
        yeniKutular.set(y.kutu.bag_id, y.kutu);
        atlanan += y.atlanan;
      } catch (err) {
        // Yalnız bu kutu bekler: belleğe alınmaz, dosyalarına yazılmaz; ilk erişimde ve bakımda yeniden yüklenir.
        yeniYuklenemeyen.add(bag_id);
        gunluk.hata(MODUL, "vestiyer_kutu_yuklenemedi", { hata_turu: hataTuru(err) });
      }
    }
    eslemeler = e;
    cihazdan = new Map([...e].map(([bag, id]) => [id, bag]));
    kutular = yeniKutular;
    yuklenemeyen = yeniYuklenemeyen;
    yuklendi = true;
    if (atlanan > 0) gunluk.hata(MODUL, "vestiyer_zarf_atlandi", { adet: atlanan });
    gunluk.bilgi(MODUL, "vestiyer_yuklendi", {
      esleme: eslemeler.size,
      kutu: kutular.size,
      zarf: [...kutular.values()].reduce((t, k) => t + k.ogeler.length, 0),
    });
  };

  const hazir = async (): Promise<void> => {
    if (!yuklendi) await yukle();
  };

  // ------------------------------------------------------------------------------------------
  // Kutu işleri (hepsi sırada)
  // ------------------------------------------------------------------------------------------

  const kutuKur = async (bag_id: string): Promise<Kutu> => {
    const var_ = kutular.get(bag_id);
    if (var_ !== undefined) return var_;
    if (yuklenemeyen.has(bag_id)) {
      // Yeni kutu kurulmaz (eski zarfların ve sayacın üzerine yazılırdı): yeniden yüklenir, olmazsa atar.
      const y = await kutuYukle(bag_id);
      yuklenemeyen.delete(bag_id);
      kutular.set(bag_id, y.kutu);
      if (y.atlanan > 0) gunluk.hata(MODUL, "vestiyer_zarf_atlandi", { adet: y.atlanan });
      return y.kutu;
    }
    const k: Kutu = { bag_id, kutu_id: yeniKutuId(), son_sira: 0, ogeler: [] };
    await kutuYaz(k, 0);
    kutular.set(bag_id, k);
    return k;
  };

  /** Kutunun dizinini (zarflarıyla) siler: önce `silinecek-` adına (görünmez olur), sonra içindekilerle. */
  const kutuSil = async (bag_id: string): Promise<number> => {
    const k = kutular.get(bag_id);
    kutular.delete(bag_id);
    yuklenemeyen.delete(bag_id);
    const alan = alanAdi(bag_id);
    const hedef = `${SILINECEK}${alan}`;
    if ((await disk.listele([])).includes(alan)) {
      await disk.dizinSil([hedef]);
      await disk.tasi([alan], [hedef]);
      await disk.dizinSil([hedef]);
    }
    return k?.ogeler.length ?? 0;
  };

  /** Ögeleri dizinden ve diskten siler; silinemeyen dosya sonraki yüklemede yeniden görünebilir (ack ya da süre siler). */
  const ogeleriSil = async (k: Kutu, silinecek: readonly Oge[]): Promise<void> => {
    if (silinecek.length === 0) return;
    const kume = new Set(silinecek);
    k.ogeler = k.ogeler.filter((o) => !kume.has(o));
    for (const o of silinecek) await sessizSil([alanAdi(k.bag_id), zarfDosyasi(o.sira)]);
  };

  const suresiDolanlariSil = async (k: Kutu): Promise<number> => {
    const sinir = saat.simdiMs() - VESTIYER_SINIRLARI.SAKLAMA_MS;
    const eski = k.ogeler.filter((o) => o.konma_ms <= sinir);
    await ogeleriSil(k, eski);
    return eski.length;
  };

  /** Eşleşmesi kalkmış cihazların eşlemesi ve kutusu. */
  const kalkanlariSil = async (): Promise<void> => {
    const kalkan = [...eslemeler].filter(([, id]) => !eslesmisMi(id));
    if (kalkan.length === 0) return;
    for (const [bag] of kalkan) {
      const id = eslemeler.get(bag);
      eslemeler.delete(bag);
      if (id !== undefined) cihazdan.delete(id);
    }
    // Önce eşleme: çökme olursa kutu sahipsiz kalır (koy yok), süreyle boşalır.
    await eslesmeYaz();
    for (const [bag, id] of kalkan) {
      const n = await kutuSil(bag);
      gunluk.bilgi(MODUL, "vestiyer_kutu_silindi", { device_id: id, zarf: n, neden: "eslesme_yok" });
    }
  };

  const baglan = (device_id: string, bag_id: string): Promise<VestiyerKutuHali> =>
    sirada(async () => {
      await hazir();
      const eskiBag = cihazdan.get(device_id);
      const eskiCihaz = eslemeler.get(bag_id);
      let silinecekBag: string | null = null;
      if (eskiBag !== bag_id || eskiCihaz !== device_id) {
        if (eskiBag !== undefined && eskiBag !== bag_id) {
          // Cihaz bağ kimliğini sıfırladı: eski kimliğin kutusunu okuyabilecek kimse kalmadı.
          eslemeler.delete(eskiBag);
          silinecekBag = eskiBag;
        }
        if (eskiCihaz !== undefined && eskiCihaz !== device_id) cihazdan.delete(eskiCihaz);
        eslemeler.set(bag_id, device_id);
        cihazdan.set(device_id, bag_id);
        await eslesmeYaz();
        gunluk.bilgi(MODUL, "vestiyer_esleme", { device_id, tasindi: eskiCihaz !== undefined, kimlik_yenilendi: silinecekBag !== null });
      }
      if (silinecekBag !== null) {
        // Eski kimlik bırakıldı: kutusu ve öteki kutulara bıraktığı teslim edilmemiş zarflar silinir. Yoksa cihaz bağ
        // yenileyerek gönderen alt kotasını her yeni bağla yeniden kullanır ve bir alıcının kutusunu tek başına doldurur.
        const eski = silinecekBag;
        let n = 0;
        try {
          n = await kutuSil(eski);
        } catch (e) {
          // Silinemeyen dizin bağlantıyı düşürmez: eşleme yazıldı, kutu sahipsiz kaldı (bakım ya da 30 gün siler).
          gunluk.hata(MODUL, "vestiyer_silme_hatasi", { hata_turu: hataTuru(e) });
        }
        let birakilan = 0;
        for (const k of kutular.values()) {
          const sil = k.ogeler.filter((o) => o.gonderen === eski);
          await ogeleriSil(k, sil);
          birakilan += sil.length;
        }
        gunluk.bilgi(MODUL, "vestiyer_kutu_silindi", { device_id, zarf: n, birakilan, neden: "kimlik_yenilendi" });
      }
      const k = await kutuKur(bag_id);
      await suresiDolanlariSil(k);
      return { kutu_id: k.kutu_id, son_sira: k.son_sira, kota: kota(k) };
    });

  const koy = (gonderen: string, yuva: string, zarf: TurneZarfTipi): Promise<VestiyerKoySonucu> =>
    sirada(async (): Promise<VestiyerKoySonucu> => {
      await hazir();
      const s = semaylaDenetle(TurneZarf, zarf);
      if (!s.ok || s.mesaj.gonderen !== gonderen || !BAG_ID_DESENI.test(yuva)) return { ok: false, code: "zarf_gecersiz" };
      const alici = s.mesaj.alici;
      const aliciCihaz = eslemeler.get(alici);
      if (aliciCihaz === undefined || !eslesmisMi(aliciCihaz)) return { ok: false, code: "alici_bilinmiyor" };
      const metin = JSON.stringify(s.mesaj);
      const bayt = utf8Bayt(metin);
      if (bayt.length > TURNE_SINIRLARI.ZARF_METIN_AZAMI) return { ok: false, code: "zarf_gecersiz" };
      const oz = sha256Hex(bayt);
      const k = await kutuKur(alici);
      await suresiDolanlariSil(k);
      const ayni = k.ogeler.find((o) => o.gonderen === gonderen && o.zarf_id === s.mesaj.zarf_id);
      if (ayni !== undefined) {
        // Giden kuyruğun yeniden yollaması aynı zarfın aynı baytlarıdır; bir zarf_id başka içerikle yeniden kapatılmaz.
        if (ayni.oz === oz && ayni.yuva === yuva) return { ok: true, sira: ayni.sira, alici, yeni: false };
        return { ok: false, code: "zarf_gecersiz" };
      }
      const yerine = k.ogeler.filter((o) => o.gonderen === gonderen && o.yuva === yuva);
      const kalan = k.ogeler.filter((o) => !yerine.includes(o));
      const gonderenin = kalan.filter((o) => o.gonderen === gonderen);
      const toplam = (l: readonly Oge[]): number => l.reduce((t, o) => t + o.bayt, 0);
      if (
        kalan.length + 1 > VESTIYER_SINIRLARI.BEKLEYEN_ZARF ||
        toplam(kalan) + bayt.length > VESTIYER_SINIRLARI.BEKLEYEN_BAYT ||
        gonderenin.length + 1 > VESTIYER_GONDEREN_SINIRLARI.ZARF ||
        toplam(gonderenin) + bayt.length > VESTIYER_GONDEREN_SINIRLARI.BAYT
      ) {
        return { ok: false, code: "kota_asildi" };
      }
      const yeniSira = k.son_sira + 1;
      if (!Number.isSafeInteger(yeniSira)) throw new RangeError("vestiyer_sira_tasti");
      // Sayaç önce: çökme sırayı geri götüremez, yalnız boşluk bırakır.
      await kutuYaz(k, yeniSira);
      k.son_sira = yeniSira;
      const konma_ms = saat.simdiMs();
      await disk.atomikYaz(
        [alanAdi(alici), zarfDosyasi(yeniSira)],
        `${JSON.stringify({ surum: 1, sira: yeniSira, yuva, gonderen, konma_ms, zarf: s.mesaj })}\n`,
      );
      k.ogeler.push({ sira: yeniSira, yuva, gonderen, zarf_id: s.mesaj.zarf_id, konma_ms, bayt: bayt.length, oz, okumaHatasi: 0 });
      await ogeleriSil(k, yerine);
      return { ok: true, sira: yeniSira, alici, yeni: true };
    });

  const al = (bag_id: string, kutu_id: string | null, sonra_sira: number, azami: number): Promise<VestiyerKutuOkumasi> =>
    sirada(async () => {
      await hazir();
      if (eslemeler.get(bag_id) === undefined) throw new Error("vestiyer_esleme_yok");
      const k = await kutuKur(bag_id);
      await suresiDolanlariSil(k);
      // İmleç ileride ya da kutu başka: hiçbir şey onaylanmaz, baştan verilir (sessiz kayıp yok).
      const onay = kutu_id === k.kutu_id && sonra_sira <= k.son_sira;
      const imlec = onay ? sonra_sira : 0;
      if (onay) await ogeleriSil(k, k.ogeler.filter((o) => o.sira <= imlec));
      const ust = Math.max(1, Math.min(azami, VESTIYER_SINIRLARI.KUTU_ADET));
      const zarflar: VestiyerKutuOgesi[] = [];
      const atlanacak: Oge[] = [];
      let bayt = 0;
      let son = imlec;
      let devami = false;
      for (const o of k.ogeler) {
        if (o.sira <= imlec) continue;
        if (zarflar.length >= ust) {
          devami = true;
          break;
        }
        let metin: string | null;
        try {
          metin = await disk.oku([alanAdi(bag_id), zarfDosyasi(o.sira)]);
        } catch (e) {
          o.okumaHatasi += 1;
          gunluk.hata(MODUL, "vestiyer_okuma_hatasi", { hata_turu: hataTuru(e), deneme: o.okumaHatasi });
          if (o.okumaHatasi < VESTIYER_OKUMA_DENEMESI) throw e;
          metin = null;
        }
        const c = metin === null ? null : zarfKaydiCoz(metin, o.sira, bag_id);
        if (c === null || c.kayit.oz !== o.oz) {
          atlanacak.push(o);
          son = o.sira;
          continue;
        }
        o.okumaHatasi = 0;
        if (zarflar.length > 0 && bayt + o.bayt > VESTIYER_SINIRLARI.KUTU_BAYT) {
          devami = true;
          break;
        }
        zarflar.push({ sira: o.sira, yuva: o.yuva, konma_ms: o.konma_ms, zarf: c.zarf });
        bayt += o.bayt;
        son = o.sira;
      }
      if (atlanacak.length > 0) {
        gunluk.hata(MODUL, "vestiyer_zarf_atlandi", { adet: atlanacak.length });
        await ogeleriSil(k, atlanacak);
      }
      return { kutu_id: k.kutu_id, zarflar, son_sira: devami ? son : k.son_sira, devami };
    });

  const geriAl = (gonderen: string, alici?: string, yuva?: string): Promise<number> =>
    sirada(async () => {
      await hazir();
      let n = 0;
      const hedef = alici === undefined ? [...kutular.values()] : [kutular.get(alici)].filter((k): k is Kutu => k !== undefined);
      for (const k of hedef) {
        const sil = k.ogeler.filter((o) => o.gonderen === gonderen && (yuva === undefined || o.yuva === yuva));
        await ogeleriSil(k, sil);
        n += sil.length;
      }
      return n;
    });

  const eslesmeYokla = (): void => {
    if (!yuklendi || yoklamaBekliyor) return;
    const kalkan = [...eslemeler.values()].some((id) => !eslesmisMi(id));
    if (!kalkan) return;
    yoklamaBekliyor = true;
    void sirada(async () => {
      yoklamaBekliyor = false;
      await kalkanlariSil();
    }).catch((e: unknown) => {
      yoklamaBekliyor = false;
      gunluk.hata(MODUL, "vestiyer_yoklama_hatasi", { hata_turu: hataTuru(e) });
    });
  };

  const bakim = (): Promise<void> =>
    sirada(async () => {
      try {
        await hazir();
        await kalkanlariSil();
        for (const bag of [...yuklenemeyen]) {
          try {
            await kutuKur(bag);
          } catch (e) {
            gunluk.hata(MODUL, "vestiyer_kutu_yuklenemedi", { hata_turu: hataTuru(e) });
          }
        }
        let budanan = 0;
        for (const k of [...kutular.values()]) {
          budanan += await suresiDolanlariSil(k);
          // Sahipsiz ve boş kutu tutulmaz (sahipsiz dolu kutu süreyle boşalır).
          if (!eslemeler.has(k.bag_id) && k.ogeler.length === 0) await kutuSil(k.bag_id);
        }
        if (budanan > 0) gunluk.bilgi(MODUL, "vestiyer_budandi", { adet: budanan });
      } catch (e) {
        gunluk.hata(MODUL, "vestiyer_bakim_hatasi", { hata_turu: hataTuru(e) });
      }
    });

  return {
    baglan,
    eslemeGecerliMi: (device_id, bag_id) => eslemeler.get(bag_id) === device_id,
    sonSira: (bag_id) => kutular.get(bag_id)?.son_sira ?? null,
    koy,
    al,
    geriAl,
    eslesmeYokla,
    bakim,
    baslat: async () => {
      if (periyot !== null) return;
      periyot = zamanlayici.herAralik(BAKIM_ARALIGI_MS, () => void bakim());
      await bakim();
    },
    kapat: async () => {
      periyot?.();
      periyot = null;
      await sira;
    },
  };
};
