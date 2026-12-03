/**
 * Kulis PC gözlemi: yoklayıcıyı yöneten modül (KULIS-KAYNAKLAR.md §4.3, §5.1, §5.2).
 *
 * - `kulis\ayar.json` yoksa ya da PC anahtarı kapalıysa hiçbir şey toplanmaz, yoklayıcı başlamaz, dosya
 *   oluşmaz (§4.3 [K]). Ayar dakikada bir yeniden okunur: anahtar servis yeniden başlamadan açılıp kapanır.
 * - Yoklayıcının her satırı bellekte çözülür, kurallardan geçer; diske yalnız türetilmiş kayıt gider. Ham
 *   başlık bu modülden dışarı çıkmaz: günlüğe, durum dosyasına ve servis günlüğüne yazılmaz.
 * - Yoklayıcı ölürse artan beklemeyle yeniden başlatılır; iki dakika susarsa öldürülüp yeniden başlatılır.
 * - Dakikada bir denetim noktası yazılır: servis öldürülse de (Windows kapanışı) kayıp en çok bir dakikadır.
 * - Hiçbir yol atmaz: bu modülün hatası servisi düşürmez, yalnız `kulis` olayı olarak günlüğe düşer.
 *   İstisna `gozlem` yüzü (K4, `/gozlem` kanalı): aynı iş sırasında koşar ama hatayı çağırana (kanala) verir.
 */
import { dilimMakinesiKur, VARSAYILAN_DILIM_AYARI } from "./kulis-dilim.ts";
import { boslukSinifla, GUC_AZAMI_BOSLUK_MS, GUC_GERIYE_BAKIS_MS, gucOlaylariCoz } from "./kulis-guc.ts";
import { durumCoz, kulisGunluguKur } from "./kulis-gunluk.ts";
import {
  KULIS_AYAR_DOSYASI,
  KULIS_DURUM_DOSYASI,
  KULIS_GUNLUK_DIZINI,
  KULIS_GUNLUK_KIMLIGI,
  KULIS_KOPYA_DIZINI,
  KULIS_SABITLERI,
  KULIS_SITELER_DOSYASI,
} from "./kulis-tipler.ts";
import { siteDurumuCoz, siteDurumuYaz, siteleriOku, yeniSiteDurumu } from "./kulis-site.ts";
import { ornekCoz } from "./kulis-tur.ts";
import type { DilimMakinesi } from "./kulis-dilim.ts";
import type {
  KulisAyari,
  KulisFabrikasi,
  KulisKayit,
  KulisKurallari,
  SiraliKayit,
  SiteDurumu,
  YoklayiciSureci,
  ZamanAraligi,
} from "./kulis-tipler.ts";
import type { GozlemYuzu, GunlukAlanlari, IptalEt } from "./sozlesme.ts";

const MODUL = "kulis";
const DAKIKA_MS = 60_000;
/** Temizlik bu kadar dakikada bir koşar. */
const TEMIZLIK_DAKIKA = 60;
/** Tarayıcı geçmişi bu kadar dakikada bir okunur (Z10). */
const SITE_DAKIKA = KULIS_SABITLERI.SITE_ARALIK_MS / DAKIKA_MS;
const YENIDEN_ILK_MS = 5_000;
const YENIDEN_AZAMI_MS = 5 * 60_000;
/** Bu kadar sorunsuz çalışan yoklayıcının yeniden başlatma sayacı sıfırlanır. */
const SAGLAM_MS = 60_000;
/** İşlenmeyi bekleyen en çok örnek (5 saniyede bir örnekle 40 dakikadan fazlası); aşan örnek atılır. */
const AZAMI_BEKLEYEN_ORNEK = 500;

const bos = (): void => undefined;

/** Kanala bildirilen kaynak anahtarları (bu dilimde yalnız PC kaynağı var). Sürüm 1 bağlantısı `siteler`'i görmez. */
const kaynakHalleri = (a: KulisAyari) => [
  { kaynak: "pc" as const, acik: a.pc.acik, basliklar: a.pc.basliklar, siteler: a.pc.siteler === true },
];

/** Kaydın kaynağı PC mi (`pc_dilim`, `pc_hal`, Z10'un `pc_ziyaret` ve `pc_arama`'sı; §5.3). */
const pcKaydiMi = (k: SiraliKayit): boolean =>
  k.tip === "pc_dilim" || k.tip === "pc_hal" || k.tip === "pc_ziyaret" || k.tip === "pc_arama";

export const KULIS_KAPALI: KulisAyari = { pc: { acik: false, basliklar: true } };

/**
 * `ayar.json` içeriği; yoksa ya da bozuksa her şey kapalı. `basliklar` verilmezse açıktır (§9 soru 5).
 * `siteler` (Z10) yalnız açıkça `true` yazılmışsa açıktır; kapalıyken alan hiç taşınmaz.
 */
export function kulisAyariCoz(icerik: string | null): KulisAyari {
  if (icerik === null) return KULIS_KAPALI;
  try {
    const j: unknown = JSON.parse(icerik);
    if (typeof j !== "object" || j === null) return KULIS_KAPALI;
    const pc = (j as Record<string, unknown>)["pc"];
    if (typeof pc !== "object" || pc === null) return KULIS_KAPALI;
    const p = pc as Record<string, unknown>;
    return { pc: { acik: p["acik"] === true, basliklar: p["basliklar"] !== false, ...(p["siteler"] === true && { siteler: true }) } };
  } catch {
    return KULIS_KAPALI;
  }
}

export const kulisAyariYaz = (a: KulisAyari): string =>
  `${JSON.stringify({ pc: { acik: a.pc.acik, basliklar: a.pc.basliklar, ...(a.pc.siteler === true && { siteler: true }) } }, null, 2)}\n`;

/** Denetim noktasındaki kayıtları, günlüğe zaten yazılmış kısımla çakışmayacak biçimde kırpar. */
export function denetimNoktasiniKirp(
  acik: readonly KulisKayit[],
  bitisler: { readonly dilim: number; readonly hal: number },
): KulisKayit[] {
  const liste: KulisKayit[] = [];
  for (const k of acik) {
    const bas = Math.max(k.bas_ms, k.tip === "pc_dilim" ? bitisler.dilim : bitisler.hal);
    if (k.bit_ms > bas) liste.push({ ...k, bas_ms: bas });
  }
  return liste;
}

export const kulisKur: KulisFabrikasi = (b) => {
  const gunlugu = kulisGunluguKur({ disk: b.disk, rastgeleKimlik: b.rastgeleKimlik });
  let ayar: KulisAyari = KULIS_KAPALI;
  /** Kapalıyken durum dosyasındaki PC izi bir kez denetlenir; her açılış bayrağı indirir. */
  let kapaliDenetlendi = false;
  /** PC kaynağı açıkken doludur. */
  let makine: DilimMakinesi | null = null;
  let surec: YoklayiciSureci | null = null;
  let yenidenIptal: IptalEt | null = null;
  let dakikaIptal: IptalEt | null = null;
  let yenidenSayisi = 0;
  let baslatmaMs = 0;
  let sonSatirMs = 0;
  let sessizDakika = 0;
  let bozukSatir = 0;
  let dakika = 0;
  let bekleyenOrnek = 0;
  let dusmeBildirildi = false;
  let kapandi = false;
  let kuyruk: Promise<void> = Promise.resolve();
  /** "Siteler ve aramalar" (Z10) açık ve PC kaynağı çalışırken doludur: profil imleçleri. */
  let siteDurumu: SiteDurumu | null = null;
  /** Kapalıyken imleç dosyası ve kopya artığı bir kez denetlenir; her açılış bayrağı indirir. */
  let sitelerDenetlendi = false;
  /** Son aramalar (motor + sorgu → an): aynı arama yarım saatte bir kez. Yalnız bellekte. */
  const aramalar = new Map<string, number>();

  const hataAlanlari = (e: unknown): GunlukAlanlari => {
    // Hata iletisi yol ve dosya adı taşıyabilir: yalnız kapalı küme değeri (hata kodu ya da sınıf adı).
    const h = e as { code?: unknown; name?: unknown } | null;
    const tur = typeof h?.code === "string" ? h.code : typeof h?.name === "string" ? h.name : "bilinmiyor";
    return { hata_turu: tur.slice(0, 40) };
  };

  /** Bütün işler tek sırada koşar; hata sırayı koparmaz. */
  const sirala = (olay: string, f: () => Promise<void>): Promise<void> => {
    kuyruk = kuyruk.then(f).catch((e: unknown) => {
      try {
        b.gunluk.hata(MODUL, olay, hataAlanlari(e));
      } catch {
        // günlük de bozuksa sessiz
      }
    });
    return kuyruk;
  };

  const kurallar = (): KulisKurallari => ({ basliklar: ayar.pc.basliklar, projeler: [] });

  /**
   * Günlüğü diskten yeniden okur. Yalnız yoklayıcı çalışmıyorken çağrılır: kapalıyken bellekteki dizine
   * güvenilmez (kullanıcı günlüğü elle silmiş olabilir).
   */
  const gunluguYukle = async (): Promise<void> => {
    const sonuc = await gunlugu.yukle();
    if (sonuc === "yeniden_kuruldu") {
      const d = gunlugu.durum();
      b.gunluk.uyari(MODUL, "gunluk_yeniden_kuruldu", { gun_dosyasi: Object.keys(d.dosyalar).length, sira: d.sira });
    }
  };

  /**
   * Anahtar kapalıyken durum dosyasında PC izi kalmaz. Servis çökmüşken (ya da kapalıyken) anahtar kapatıldıysa
   * eski denetim noktası (uygulama adı, medya başlığı) orada durur: açıkken toplandığı için günlüğe geçer (ömür
   * kurallarına girer), durum boşaltılır; son nabız da silinir (kapalı kalınan aralık sonradan sınıflanmaz).
   */
  const kapaliArtigiKapat = async (simdiMs: number): Promise<void> => {
    if (kapaliDenetlendi) return;
    const diskteki = durumCoz(await b.disk.oku(KULIS_DURUM_DOSYASI));
    if (diskteki !== null && (diskteki.pc.calisiyor || diskteki.pc.son_ornek_ms !== null || diskteki.pc.acik.length > 0)) {
      await gunluguYukle();
      const kurtarilan = denetimNoktasiniKirp(gunlugu.durum().pc.acik, gunlugu.sonBitisler());
      if (kurtarilan.length > 0) await gunlugu.ekle(kurtarilan, simdiMs);
      await gunlugu.pcDurumuYaz({ calisiyor: false, son_ornek_ms: null, acik: [] });
      b.gunluk.bilgi(MODUL, "pc_artigi_kapandi", { kurtarilan: kurtarilan.length });
    }
    kapaliDenetlendi = true;
  };

  const boslukIsle = async (bosluk: ZamanAraligi, simdiMs: number): Promise<void> => {
    const sureSn = Math.round((bosluk.bit - bosluk.bas) / 1000);
    if (bosluk.bit - bosluk.bas > GUC_AZAMI_BOSLUK_MS) {
      b.gunluk.bilgi(MODUL, "bosluk", { sure_sn: sureSn, siniflandi: false, neden: "cok_uzun" });
      return;
    }
    const xml = await b.olayGunlugu.gucOlaylari({ bas: bosluk.bas - GUC_GERIYE_BAKIS_MS, bit: bosluk.bit + DAKIKA_MS });
    if (xml === null) {
      b.gunluk.uyari(MODUL, "bosluk", { sure_sn: sureSn, siniflandi: false, neden: "olay_gunlugu_okunamadi" });
      return;
    }
    const kayitlar = boslukSinifla(bosluk, gucOlaylariCoz(xml));
    let uyku = 0;
    let kapali = 0;
    for (const k of kayitlar) {
      if (k.hal === "uyku") uyku += k.bit_ms - k.bas_ms;
      else kapali += k.bit_ms - k.bas_ms;
    }
    await gunlugu.ekle(kayitlar, simdiMs);
    b.gunluk.bilgi(MODUL, "bosluk", {
      sure_sn: sureSn,
      siniflandi: kayitlar.length > 0,
      uyku_sn: Math.round(uyku / 1000),
      kapali_sn: Math.round(kapali / 1000),
    });
  };

  const satirGeldi = (satir: string, kaynak: YoklayiciSureci | null): void => {
    // Disk takılırsa bekleyen örnekler (her biri ham başlık taşır) servisin belleğinde birikmesin.
    if (bekleyenOrnek >= AZAMI_BEKLEYEN_ORNEK) {
      if (!dusmeBildirildi) b.gunluk.uyari(MODUL, "ornek_dustu", { bekleyen: bekleyenOrnek });
      dusmeBildirildi = true;
      return;
    }
    bekleyenOrnek += 1;
    const t = b.saat.simdiMs();
    void sirala("ornek_hatasi", async () => {
      bekleyenOrnek -= 1;
      if (bekleyenOrnek === 0) dusmeBildirildi = false;
      // Durdurulmuş yoklayıcının borudaki son satırları sayılmaz.
      if (makine === null || kaynak !== surec) return;
      const o = ornekCoz(satir);
      if (o === null) {
        bozukSatir += 1;
        return;
      }
      sonSatirMs = t;
      if (yenidenSayisi > 0 && t - baslatmaMs > SAGLAM_MS) yenidenSayisi = 0;
      const sonuc = makine.ornek(t, o, kurallar());
      if (sonuc.kayitlar.length > 0) await gunlugu.ekle(sonuc.kayitlar, t);
      if (sonuc.bosluk !== null) await boslukIsle(sonuc.bosluk, t);
    });
  };

  const yenidenPlanla = (): void => {
    if (kapandi || makine === null || yenidenIptal !== null) return;
    const bekle = Math.min(YENIDEN_ILK_MS * 2 ** Math.min(yenidenSayisi, 10), YENIDEN_AZAMI_MS);
    yenidenSayisi += 1;
    yenidenIptal = b.zamanlayici.sonra(bekle, () => {
      yenidenIptal = null;
      void sirala("yoklayici_baslatma_hatasi", async () => yoklayiciBaslat());
    });
  };

  const yoklayiciBaslat = (): void => {
    if (kapandi || makine === null || surec !== null) return;
    baslatmaMs = b.saat.simdiMs();
    sessizDakika = 0;
    // Geri çağrılar hangi sürece ait olduklarını bilir: eski sürecin geç gelen çıkışı yenisini etkilemez.
    const tutucu: { s: YoklayiciSureci | null } = { s: null };
    try {
      tutucu.s = b.yoklayici.baslat({
        aralikMs: KULIS_SABITLERI.ARALIK_MS,
        satir: (satir) => satirGeldi(satir, tutucu.s),
        cikis: () => {
          if (tutucu.s === null || surec !== tutucu.s) return;
          surec = null;
          if (kapandi || makine === null) return;
          b.gunluk.uyari(MODUL, "yoklayici_cikti", { yeniden: yenidenSayisi, bozuk_satir: bozukSatir });
          yenidenPlanla();
        },
      });
      surec = tutucu.s;
      b.gunluk.bilgi(MODUL, "yoklayici_basladi", { yeniden: yenidenSayisi });
    } catch (e) {
      b.gunluk.hata(MODUL, "yoklayici_baslatilamadi", hataAlanlari(e));
      yenidenPlanla();
    }
  };

  const pcBaslat = async (simdiMs: number): Promise<void> => {
    kapaliDenetlendi = false;
    await gunluguYukle();
    const pc = gunlugu.durum().pc;
    // Önceki çalışma kapanamadan bittiyse (çökme, Windows kapanışı) denetim noktası günlüğe geçer.
    const kurtarilan = denetimNoktasiniKirp(pc.acik, gunlugu.sonBitisler());
    if (kurtarilan.length > 0) await gunlugu.ekle(kurtarilan, simdiMs);
    makine = dilimMakinesiKur(VARSAYILAN_DILIM_AYARI, pc.son_ornek_ms);
    await gunlugu.pcDurumuYaz({ calisiyor: true, son_ornek_ms: pc.son_ornek_ms, acik: [] });
    b.gunluk.bilgi(MODUL, "pc_acildi", { kurtarilan: kurtarilan.length, basliklar: ayar.pc.basliklar });
    yoklayiciBaslat();
  };

  /** @param devreDisi kullanıcı kaynağı kapattı: o andan sonrası için hiçbir şey kaydedilmez, boşluk sınıflanmaz. */
  const pcDurdur = async (simdiMs: number, devreDisi: boolean): Promise<void> => {
    const m = makine;
    if (m === null) return;
    makine = null;
    yenidenIptal?.();
    yenidenIptal = null;
    const s = surec;
    surec = null;
    try {
      s?.durdur();
    } catch {
      // süreç zaten gitmiş olabilir
    }
    const sonOrnek = m.sonOrnekMs();
    await gunlugu.ekle(m.kapat(), simdiMs);
    await gunlugu.pcDurumuYaz({ calisiyor: false, son_ornek_ms: devreDisi ? null : sonOrnek, acik: [] });
    b.gunluk.bilgi(MODUL, "pc_kapandi", { devre_disi: devreDisi });
  };

  // ------------------------------------------------------------------------------------------
  // Siteler ve aramalar (Z10)
  // ------------------------------------------------------------------------------------------

  /** Geçmiş kopyası artıkları (çökmeden kalan): okumadan önce ve kapanınca silinir. Silinemeyen atlanır. */
  const kopyaSupur = async (): Promise<number> => {
    let n = 0;
    for (const ad of await b.disk.listele(KULIS_KOPYA_DIZINI)) {
      try {
        await b.disk.sil(`${KULIS_KOPYA_DIZINI}/${ad}`);
        n += 1;
      } catch {
        // sonraki süpürmede
      }
    }
    return n;
  };

  /**
   * Anahtarı uygular. Açılınca imleç dosyası o anla kurulur: geçmişe dönük hiçbir ziyaret okunmaz. Kapanınca
   * imleç dosyası ve kopya artıkları silinir, bellekteki arama izi boşalır; yeniden açılış yeni bir başlangıçtır.
   * Kapalıyken hiçbir profil okunmaz ve hiçbir dosya oluşmaz.
   */
  const sitelerUygula = async (simdiMs: number): Promise<void> => {
    const istenen = !kapandi && makine !== null && ayar.pc.siteler === true && b.gecmis !== undefined;
    if (istenen) {
      sitelerDenetlendi = false;
      if (siteDurumu !== null) return;
      // Önceki süreç okurken çöktüyse kopyası (tam geçmiş) ilk okumayı beklemeden gider.
      const artik = await kopyaSupur();
      if (artik > 0) b.gunluk.bilgi(MODUL, "artik_supuruldu", { adet: artik });
      const diskteki = siteDurumuCoz(await b.disk.oku(KULIS_SITELER_DOSYASI));
      siteDurumu = diskteki ?? yeniSiteDurumu(simdiMs);
      if (diskteki === null) await b.disk.atomikYaz(KULIS_SITELER_DOSYASI, siteDurumuYaz(siteDurumu));
      b.gunluk.bilgi(MODUL, "siteler_acildi", { surdu: diskteki !== null, profil: Object.keys(siteDurumu.profiller).length });
      return;
    }
    if (sitelerDenetlendi) return;
    const vardi = siteDurumu !== null || (await b.disk.oku(KULIS_SITELER_DOSYASI)) !== null;
    siteDurumu = null;
    aramalar.clear();
    // Servis kapanırken (ya da PC kaynağı yalnız duraklarken) imleç kalır: anahtar hâlâ açıktır.
    if (!kapandi && !(ayar.pc.acik && ayar.pc.siteler === true)) {
      if (vardi) await b.disk.sil(KULIS_SITELER_DOSYASI);
      const artik = await kopyaSupur();
      if (vardi) b.gunluk.bilgi(MODUL, "siteler_kapandi", { kopya_artigi: artik });
      sitelerDenetlendi = true;
    }
  };

  /** Bütün profilleri imleçlerinden okur, kayıtları günlüğe ekler, imleci sonra yazar (çökmede çift kayıt olur, kayıp olmaz). */
  const siteleriIsle = async (simdiMs: number): Promise<void> => {
    const d = siteDurumu;
    if (d === null || b.gecmis === undefined) return;
    const artik = await kopyaSupur();
    const s = await siteleriOku({ gecmis: b.gecmis, durum: d, simdiMs, aramalar });
    if (s.kayitlar.length > 0) await gunlugu.ekle(s.kayitlar, simdiMs);
    if (siteDurumu !== d) return; // okurken kapandı
    if (siteDurumuYaz(s.durum) !== siteDurumuYaz(d)) await b.disk.atomikYaz(KULIS_SITELER_DOSYASI, siteDurumuYaz(s.durum));
    siteDurumu = s.durum;
    const o = s.ozet;
    if (o.satir > 0 || o.okunamayan > 0 || o.bastan > 0 || artik > 0) {
      const alanlar: GunlukAlanlari = {
        profil: o.profil,
        okunan: o.okunan_profil,
        degismeyen: o.degismeyen,
        okunamayan: o.okunamayan,
        satir: o.satir,
        ziyaret: o.ziyaret,
        arama: o.arama,
        bastan: o.bastan,
        disaridan: o.atlanan.disaridan,
        adres_disi: o.atlanan.adres,
        zaman_disi: o.atlanan.zaman,
        gecis_disi: o.atlanan.gecis,
        tekrar_arama: o.atlanan.tekrar_arama,
        kopya_artigi: artik,
        ...(o.nedenler.length > 0 && { hata_turu: o.nedenler.join(",").slice(0, 80) }),
      };
      if (o.okunamayan > 0) b.gunluk.uyari(MODUL, "siteler_okundu", alanlar);
      else b.gunluk.bilgi(MODUL, "siteler_okundu", alanlar);
    }
  };

  const uygula = async (yeni: KulisAyari): Promise<void> => {
    ayar = yeni;
    if (kapandi) return;
    const simdiMs = b.saat.simdiMs();
    if (yeni.pc.acik && makine === null) await pcBaslat(simdiMs);
    else if (!yeni.pc.acik && makine !== null) await pcDurdur(simdiMs, true);
    else if (!yeni.pc.acik) await kapaliArtigiKapat(simdiMs);
    await sitelerUygula(simdiMs);
  };

  const dakikalik = async (): Promise<void> => {
    if (kapandi) return;
    dakika += 1;
    await uygula(kulisAyariCoz(await b.disk.oku(KULIS_AYAR_DOSYASI)));
    const simdiMs = b.saat.simdiMs();
    if (makine !== null) {
      await gunlugu.pcDurumuYaz({ calisiyor: true, son_ornek_ms: makine.sonOrnekMs(), acik: makine.acikKayitlar() });
      // Yoklayıcı yaşıyor ama susuyorsa (takıldı): iki dakika üst üste satır gelmediyse yeniden başlatılır.
      if (surec !== null) {
        sessizDakika = simdiMs - Math.max(sonSatirMs, baslatmaMs) > DAKIKA_MS ? sessizDakika + 1 : 0;
        if (sessizDakika >= 2) {
          b.gunluk.uyari(MODUL, "yoklayici_sustu", { yeniden: yenidenSayisi });
          const s = surec;
          surec = null;
          try {
            s.durdur();
          } catch {
            // süreç zaten gitmiş olabilir
          }
          yenidenPlanla();
        }
      } else if (yenidenIptal === null) {
        // Açılış yarıda kaldıysa (ör. durum yazılamadı) yoklayıcı burada başlar.
        yoklayiciBaslat();
      }
      if (siteDurumu !== null && dakika % SITE_DAKIKA === 0) await siteleriIsle(simdiMs);
    }
    // Ömür kuralları kaynak kapalıyken de işler; diskte günlükten hiçbir şey yoksa dosya oluşturulmaz.
    if (dakika % TEMIZLIK_DAKIKA === 1) {
      const artik = (await gunlugu.artikSupur()) + (await kopyaSupur());
      if (artik > 0) b.gunluk.bilgi(MODUL, "artik_supuruldu", { adet: artik });
      if (makine === null) {
        // Durum dosyası kaybolmuş olsa da gün dosyaları ömür kuralına girer (yükleme dizini onlardan kurar).
        const izYok =
          (await b.disk.oku(KULIS_DURUM_DOSYASI)) === null && (await b.disk.listele(KULIS_GUNLUK_DIZINI)).length === 0;
        if (izYok) return;
        await gunluguYukle();
      }
      const silinen = await gunlugu.temizle(simdiMs);
      if (silinen > 0) b.gunluk.bilgi(MODUL, "temizlendi", { silinen });
    }
  };

  // ------------------------------------------------------------------------------------------
  // `/gozlem` kanalının yüzü (K4)
  // ------------------------------------------------------------------------------------------

  /** Yoklayıcıyla aynı sırada koşar; `sirala`'dan farkı sonucu ve hatayı çağırana vermesi. */
  const kanalda = <T>(f: () => Promise<T>): Promise<T> => {
    const p = kuyruk.then(f);
    kuyruk = p.then(bos, bos);
    return p;
  };

  const ayarOku = async (): Promise<KulisAyari> => kulisAyariCoz(await b.disk.oku(KULIS_AYAR_DOSYASI));

  /**
   * Kanal için günlüğü hazırlar. Yoklayıcı çalışıyorsa bellekteki günlük günceldir. Çalışmıyorsa diskten
   * yeniden okunur (kullanıcı elle silmiş olabilir); diskte günlükten iz yoksa `false` ve hiçbir dosya oluşmaz.
   * Elle bozulmuş günlük kimliği (kanalın biçimine uymayan) yenilenir: telefon baştan çeker, kayıt silinmez.
   */
  const kanalGunlugu = async (): Promise<boolean> => {
    if (makine === null) {
      const izYok =
        (await b.disk.oku(KULIS_DURUM_DOSYASI)) === null && (await b.disk.listele(KULIS_GUNLUK_DIZINI)).length === 0;
      if (izYok) return false;
      await gunluguYukle();
    }
    if (!KULIS_GUNLUK_KIMLIGI.test(gunlugu.durum().gunluk_id)) {
      await gunlugu.kimlikYenile(b.rastgeleKimlik());
      b.gunluk.uyari(MODUL, "gunluk_kimligi_yenilendi", { neden: "bicim" });
    }
    return true;
  };

  /** `(sonra, kadar]` içinde tipi `tipler`'de olmayan ilk kaydın sırası; yoksa `null`. Parti parti okur. */
  const tasinamayanIlk = async (sonra: number, kadar: number, tipler: ReadonlySet<string>): Promise<number | null> => {
    let s = sonra;
    while (s < kadar) {
      const liste = await gunlugu.sonra(s, 500);
      if (liste.length === 0) return null;
      for (const k of liste) {
        if (k.sira > kadar) return null;
        if (!tipler.has(k.tip)) return k.sira;
      }
      s = (liste[liste.length - 1] as SiraliKayit).sira;
    }
    return null;
  };

  const gozlem: GozlemYuzu = {
    ozet: () =>
      kanalda(async () => {
        const kaynaklar = kaynakHalleri(await ayarOku());
        if (!(await kanalGunlugu())) return { gunluk_id: null, son_sira: 0, kaynaklar };
        const d = gunlugu.durum();
        return { gunluk_id: d.gunluk_id, son_sira: d.sira, kaynaklar };
      }),
    oku: ({ gunluk_id, sonra_sira, azami, tipler, ilk }) =>
      kanalda(async () => {
        if (!(await kanalGunlugu())) return { gunluk_id: null, sonra_sira: 0, kayitlar: [], devami: false };
        const { gunluk_id: id, sira, teslim } = gunlugu.durum();
        // Kimlik tutmuyorsa imleç başka bir günlüğündür: onay yok, baştan (§5.3 değişmez 2). İmleç PC'nin verdiği
        // son sırayı aşıyorsa da (telefon hatası, geri yüklenmiş yedek ya da durum dosyası) bu günlüğün değildir:
        // onay sayılsaydı sonradan yazılacak, telefonun hiç almadığı kayıtları onaylardı. Telefon kimlikle
        // tekilleştirir: baştan çekmek güvenlidir.
        let sonra = gunluk_id === id && sonra_sira <= sira ? sonra_sira : 0;
        if (sonra > 0) {
          const teslimli = teslim[teslim.length - 1]?.sira ?? 0;
          if (tipler !== undefined) {
            // Eski sürüm: imleci taşıyamadığı kayıtları geçmiştir; onları teslim almış sayılmaz (7 gün kuralı
            // onlara işlemez, en çok 60 gün beklerler). Onay taşınamayan ilk kaydın önünde durur.
            const engel = await tasinamayanIlk(teslimli, sonra, new Set(tipler));
            await gunlugu.teslimAl(engel === null ? sonra : engel - 1, b.saat.simdiMs());
          } else if (ilk === true && sonra > teslimli) {
            // Bütün tipleri taşıyan bağlantının ilk isteği ve imleç son teslimi aşıyor: eski sürümün geçtiği (ya
            // da bağlantı kesilince yarım kalan) kayıtlar teslim noktasından yeniden okunur. Onay yok; aynı
            // bağlantının sonraki isteği olağan onaydır (telefon yazmadan istemez), döngü olmaz.
            b.gunluk.bilgi(MODUL, "kanal_imleci_geri_alindi", { sonra_sira: sonra, teslim: teslimli });
            sonra = teslimli;
          } else await gunlugu.teslimAl(sonra, b.saat.simdiMs());
        } else if (gunluk_id === id && sonra_sira > sira) b.gunluk.uyari(MODUL, "kanal_imleci_sayaci_asti", { sira });
        const liste = await gunlugu.sonra(sonra, azami + 1);
        return { gunluk_id: id, sonra_sira: sonra, kayitlar: liste.slice(0, azami), devami: liste.length > azami };
      }),
    ayarla: ({ acik, basliklar, siteler }) =>
      kanalda(async () => {
        const simdiki = await ayarOku();
        const sitelerAcik = siteler ?? simdiki.pc.siteler === true;
        const yeni: KulisAyari = { pc: { acik, basliklar: basliklar ?? simdiki.pc.basliklar, ...(sitelerAcik && { siteler: true }) } };
        await b.disk.atomikYaz(KULIS_AYAR_DOSYASI, kulisAyariYaz(yeni));
        await uygula(yeni);
        b.gunluk.bilgi(MODUL, "kanal_ayar", { acik: yeni.pc.acik, basliklar: yeni.pc.basliklar, siteler: sitelerAcik });
        return kaynakHalleri(yeni);
      }),
    sil: (kaynak) =>
      kanalda(async () => {
        const kaynaklar = kaynakHalleri(await ayarOku());
        if (!(await kanalGunlugu())) return kaynaklar;
        // Açık dilim silme anından öncesini taşır: atılır, yoklayıcı yeni bir makineyle sürer.
        if (makine !== null) makine = dilimMakinesiKur(VARSAYILAN_DILIM_AYARI, null);
        const silinen = await gunlugu.sil((k) => kaynak === undefined || pcKaydiMi(k));
        await gunlugu.pcDurumuYaz({ calisiyor: makine !== null, son_ornek_ms: null, acik: [] });
        b.gunluk.bilgi(MODUL, "kanal_sil", { silinen });
        return kaynaklar;
      }),
  };

  return {
    gozlem,
    baslat() {
      if (dakikaIptal === null && !kapandi) {
        dakikaIptal = b.zamanlayici.herAralik(DAKIKA_MS, () => {
          void sirala("dakikalik_hatasi", dakikalik);
        });
      }
      return sirala("baslatma_hatasi", async () => uygula(kulisAyariCoz(await b.disk.oku(KULIS_AYAR_DOSYASI))));
    },
    ayarla(yeni) {
      return sirala("ayar_hatasi", async () => {
        await b.disk.atomikYaz(KULIS_AYAR_DOSYASI, kulisAyariYaz(yeni));
        await uygula(yeni);
      });
    },
    kapat() {
      if (kapandi) return kuyruk;
      dakikaIptal?.();
      dakikaIptal = null;
      const son = sirala("kapanis_hatasi", async () => pcDurdur(b.saat.simdiMs(), false));
      kapandi = true;
      return son;
    },
  };
};
