import { type AjandaBaglanti, type AjandaBolgeKonumu, type AjandaEki, ajandaBolgeAnahtari } from "./ajanda-alan.ts";
import type { AjandaGecmisGirdisi } from "./ajanda.ts";
import { kanonikJson } from "./kanonik.ts";
import { AJANDA_SINIRLARI } from "./sinirlar.ts";

/**
 * Liste alanlarının (`ekler`, `baglantilar`) üç yönlü birleşimi. Telefonun `guncelle`'si bu alanlarda
 * "yerine geç" değil "tabana göre birleş" demektir: taban, kaydın `temel_revizyon`'daki listesidir (telefonun
 * düzenlediği hal), güncel servisteki listedir, gelen telefonun yolladığıdır. Kablo değişmez (v2 ve v3
 * şemaları aynı); yalnız servisin bu alanlara yazdığı değer değişir. Tekil alanlarda "son yazan kazanır"
 * sürer. Asistan araçlarının yolu buraya girmez: araç `ekler` yazamaz; `baglantilar`'ı güncellemede yalnız
 * `baglanti_ekle`/`baglanti_cikar` (ya da `null`: hepsini kaldır) ile güncel kayda uygular (`ajandaBaglantiDegisikligi`),
 * eklemede tam liste yeni kaydındır. Servis yeteneği `liste_birlesimi` (`AJANDA_LISTE_YETENEGI`) ilan eder.
 *
 * Saf işlevler, hepsi vektörlü (`vektorler/ajanda-liste-birlesimi.json`):
 * - `ajandaListeBirlesimi(taban, gelen, guncel, anahtar)`: kuralların kendisi (bölüm `birlesim`,
 *   `korunan_alanlar`; Rust aynı dosyayla sınar).
 * - `ajandaListeTabani(...)`: tabanın geçmişten geri kurulumu (bölüm `taban`; servisin işi, Rust bölümü
 *   devredilmiş sayar).
 * - `ajandaKonumKapisi`, `ajandaBolgeTabani`: `bolge` ile `bolge_konumu`'nun tek çift sayılması, aynı taban
 *   yolundan (bölüm `konum_kapisi`; servisin işi, Rust devredilmiş sayar; dosyanın sonu).
 */

/** Üç yönlü birleşen liste alanları ve öğe anahtarları. */
export const AJANDA_LISTE_ALANLARI = ["baglantilar", "ekler"] as const;
export type AjandaListeAlani = (typeof AJANDA_LISTE_ALANLARI)[number];
export const AJANDA_LISTE_ANAHTARLARI = { baglantilar: "url", ekler: "ek_id" } as const satisfies Record<AjandaListeAlani, string>;
export type AjandaListeAnahtari = (typeof AJANDA_LISTE_ANAHTARLARI)[AjandaListeAlani];

/** Servisin `guncelle`'de liste alanlarını tabana göre birleştirdiğini söyleyen yetenek (motordan bağımsız). */
export const AJANDA_LISTE_YETENEGI = "liste_birlesimi";

/**
 * Birleşimin bozabileceği kurallar (ret `tutarsiz_kayit`; ad günlüğe ve v3'te kabloya, `islem_sonucu.kural`
 * (`AjandaRetKurali`) olarak gider; v2'ye uyarlamada düşer).
 * Kapak çakışması kural bozması değildir: gelen kazanır, öteki kapaksız kalır (`kapaksiz_kalan`).
 */
export const AJANDA_LISTE_KURALLARI = ["ek_siniri", "baglanti_siniri"] as const;
export type AjandaListeKurali = (typeof AJANDA_LISTE_KURALLARI)[number];

/**
 * Taban kurulumunda okunacak en çok geçmiş satırı (`temel_revizyon`'dan sonraki, kaydın kendi satırları).
 * Aşılırsa taban kurulamamış sayılır (`gecmis_cok_uzun`), güvenli taraf "yalnız ekle"dir. Telefonun
 * beklettiği bir düzenlemeyle güncel hal arasında aynı kayda bu kadar değişiklik olağan değildir; satır
 * başına JSON çözümü en kötü ~110 KB'tır (v3 alanları dolu), sınır servisin işini ~14 MB çözümde keser.
 */
export const AJANDA_LISTE_TABAN_SATIR = 128;

type Oge = AjandaEki | AjandaBaglanti;
type Anahtarli<A extends AjandaListeAnahtari> = A extends "ek_id" ? AjandaEki : AjandaBaglanti;

export type AjandaListeBirlesimSonucu<T> =
  | {
      ok: true;
      /** Birleşmiş liste; boşsa alan kalkar. */
      liste: T[];
      /** Yalnız taban yokken (`taban === null`): gelenin çıkardığı ama çıkarılmayan (korunan) öğelerin anahtarları, güncel sırada. */
      bastirilan: string[];
      /** Kapak çakışmasında kapağı düşen öğelerin anahtarları (gelen kazanır). */
      kapaksiz_kalan: string[];
    }
  | { ok: false; kural: AjandaListeKurali };

const anahtarOku = (o: Oge, a: AjandaListeAnahtari): string => (o as Record<string, unknown>)[a] as string;
const ayni = (x: unknown, y: unknown): boolean => kanonikJson(x) === kanonikJson(y);
const kapakli = (o: Oge): boolean => (o as { kapak?: true }).kapak === true;

/**
 * Liste alanının üç yönlü birleşimi. `taban`: kaydın `temel_revizyon`'daki listesi (alan yoksa `[]`), `null`:
 * taban kurulamadı. `gelen`: telefonun yolladığı liste (`null` kaldırma `[]`). `guncel`: servisteki liste
 * (yoksa `[]`). Öğeler anahtarla (`ek_id`, `url`) eşleşir. Kurallar (her anahtar için):
 * 1. Ekleme birleşir: tabanda olmayıp gelende ya da güncelde olan öğe sonuçta durur; hiçbir tarafın eklediği
 *    öğe düşmez (ikisi de eklediyse tek öğe).
 * 2. Çıkarma: tabanda olup bir tarafta olmayan öğeyi o taraf çıkarmıştır, sonuçta yoktur. Öğe ancak tabana göre
 *    onu çıkaran tarafça çıkar. Bir taraf çıkardı, öteki değiştirdiyse çıkarma kazanır (silinen ek geri gelmez).
 * 3. Değer: iki tarafta da duran öğede gelen tabandan farklıysa gelenin değeri, değilse güncelin (yalnız güncel
 *    değiştirdiyse onunki kalır). İkisi de farklı değiştirdiyse ya da ikisi de aynı anahtarı farklı değerle
 *    eklediyse gelen kazanır.
 * 4. Kapak: sonuçta birden çok `kapak` kalırsa (iki taraf farklı öğeye kapak koydu) gelenin değerinden gelen
 *    kapak kazanır, ötekiler kapaksız kalır (`kapaksiz_kalan`).
 * 5. Sıra: güncel sıra, sonra gelenin yeni öğeleri gelendeki sırayla. İstisna: güncel tabana eşitse (bu alanda
 *    eşzamanlı değişiklik yok) sonuç gelenin kendisidir, sırası dahil (yeniden sıralama kaybolmaz; küme ve
 *    değerler kurallarla zaten aynıdır).
 * 6. Taban yok (`null`, "yalnız ekle"): taban güncel sayılır ama çıkarma uygulanmaz; gelenin çıkardığı her öğe
 *    kalır ve `bastirilan`'a girer. Hiçbir şey bastırılmadıysa sonuç gelendir (5'teki istisna).
 * 7. Sınır: sonuç `EK_ADET`'i (`ek_siniri`) ya da `KAYIT_BAGLANTI_ADET`'i (`baglanti_siniri`) aşarsa ret.
 * Aynı tabandan iki eşzamanlı değişiklik hangi sırayla işlenirse işlensin aynı anahtar kümesini verir; değer
 * ve kapak çakışmasında sonra işlenen (gelen) kazanır.
 */
export function ajandaListeBirlesimi<A extends AjandaListeAnahtari>(
  taban: readonly Anahtarli<A>[] | null,
  gelen: readonly Anahtarli<A>[],
  guncel: readonly Anahtarli<A>[],
  anahtar: A,
): AjandaListeBirlesimSonucu<Anahtarli<A>> {
  type T = Anahtarli<A>;
  const yalnizEkle = taban === null;
  const t = taban ?? guncel;
  const anahtarlar = (l: readonly T[]) => new Map(l.map((o) => [anahtarOku(o, anahtar), o] as const));
  const T_ = anahtarlar(t);
  const G = anahtarlar(gelen);
  const C = anahtarlar(guncel);
  const sinir = anahtar === "ek_id" ? AJANDA_SINIRLARI.EK_ADET : AJANDA_SINIRLARI.KAYIT_BAGLANTI_ADET;
  const kural: AjandaListeKurali = anahtar === "ek_id" ? "ek_siniri" : "baglanti_siniri";

  const bastirilan: string[] = [];
  // Kaynak: sonuçtaki her öğenin değeri hangi taraftan (kapak kuralı için).
  const sonuc: { k: string; o: T; gelenden: boolean }[] = [];
  for (const [k, c] of C) {
    const tt = T_.get(k);
    const g = G.get(k);
    if (tt !== undefined && g === undefined) {
      // Gelen tabana göre çıkardı.
      if (!yalnizEkle) continue;
      bastirilan.push(k);
      sonuc.push({ k, o: c, gelenden: false });
      continue;
    }
    if (g === undefined) {
      sonuc.push({ k, o: c, gelenden: false }); // yalnız güncel ekledi
      continue;
    }
    // İki tarafta da var: gelen tabandan farklıysa (ya da tabanda yoksa ve farklıysa) gelen kazanır.
    const gelenDegistirdi = tt === undefined ? !ayni(g, c) : !ayni(g, tt);
    sonuc.push(gelenDegistirdi ? { k, o: g, gelenden: true } : { k, o: c, gelenden: false });
  }
  for (const [k, g] of G) {
    if (C.has(k)) continue;
    // Güncelde yok: tabanda varsa güncel çıkarmıştır (çıkarma kazanır), yoksa gelen ekledi.
    if (T_.has(k)) continue;
    sonuc.push({ k, o: g, gelenden: true });
  }

  let liste: T[];
  const kapaksiz_kalan: string[] = [];
  if (bastirilan.length === 0 && ayni(t, guncel)) {
    liste = gelen.map((o) => o);
  } else {
    const kapaklar = sonuc.filter((s) => kapakli(s.o));
    if (kapaklar.length > 1) {
      // Gelen geçerli listedir (en çok bir kapak); güncel de: çakışan kapaklardan biri gelenden gelir.
      const kazanan = kapaklar.find((s) => s.gelenden) ?? kapaklar[kapaklar.length - 1]!;
      for (const s of kapaklar) {
        if (s === kazanan) continue;
        const { kapak: _k, ...geri } = s.o as AjandaEki;
        s.o = geri as T;
        kapaksiz_kalan.push(s.k);
      }
    }
    liste = sonuc.map((s) => s.o);
  }
  if (liste.length > sinir) return { ok: false, kural };
  return { ok: true, liste, bastirilan, kapaksiz_kalan };
}

// Taban kurulumu

/**
 * Taban kurulamadı: güvenli taraf "yalnız ekle" (`ajandaListeBirlesimi(null, ...)`).
 * - `temel_ileride`: `temel_revizyon` kaydın güncel revizyonundan büyük.
 * - `temel_dogumdan_once`: `temel_revizyon` kaydın doğumundan (`ekle` satırı) eski.
 * - `temel_kaydin_degil`: o revizyonda bu kaydın satırı yok (başka kayda ait ya da hiç yazılmamış).
 * - `gecmis_cok_uzun`: temelden sonra `AJANDA_LISTE_TABAN_SATIR`'dan çok satır.
 * - `gecmis_tutarsiz`: satırların `sonraki` parçası geri yürünen değerle uyuşmuyor, ya da liste alanı bir
 *   parçada var ötekinde yok (bozuk ya da eksik geçmiş).
 */
export const AJANDA_LISTE_TABANI_YOK_NEDENLERI = [
  "temel_ileride",
  "temel_dogumdan_once",
  "temel_kaydin_degil",
  "gecmis_cok_uzun",
  "gecmis_tutarsiz",
] as const;
export type AjandaListeTabaniYokNedeni = (typeof AJANDA_LISTE_TABANI_YOK_NEDENLERI)[number];

export type AjandaListeTabanSatiri = Pick<AjandaGecmisGirdisi, "rev" | "islem" | "yazar" | "onceki" | "sonraki">;

export type AjandaListeTabani = { baglantilar: AjandaBaglanti[]; ekler: AjandaEki[] };

export type AjandaListeTabaniSonucu = { ok: true; taban: AjandaListeTabani } | { ok: false; neden: AjandaListeTabaniYokNedeni };

const liste = (v: unknown): Oge[] => (Array.isArray(v) ? (v as Oge[]) : []);

/**
 * `temel_revizyon`'daki listeler, geçmişten geri kurulur. Girdi:
 * - `temel`: işlemin `temel_revizyon`'u;
 * - `guncel`: kaydın güncel revizyonu ve listeleri (alan yoksa yok);
 * - `satirlar`: kaydın geçmiş satırları, `rev` kesin azalan, en yeniden `temel`'e kadar (dahil; çağıran
 *   temelden eski bir satıra ya da geçmişin başına varınca durur, en çok `AJANDA_LISTE_TABAN_SATIR + 1`
 *   tanesi temelden yenidir). Temelden eski satır verilirse yok sayılır.
 * - `kendi`: işlemi yollayan cihaz (`device_id`). Bu cihazın temelden sonra yazılmış kendi `elle` satırları
 *   (telefonun aynı kayda art arda yolladığı, henüz onayı görmeden kuyruktaki işlemler) tabana işlenir:
 *   telefonun yolladığı liste onları zaten içerir, taban da içermelidir; yoksa birincinin eklediği ikincide
 *   çıkarılamaz, başka tarafın çıkardığı da ikinciyle geri gelir. Ölçüt yalnız şudur: `yazar.yol === "elle"`
 *   ve `yazar.device_id === kendi`, `rev > temel`, ve satır bu kaydın (`satirlar` yalnız bu kaydın geçmişidir;
 *   kapsam çağıranın, servis `kayit_id` ile okur). Asistan aracının (`sohbet_araci`, `pc_araci`), `arka_plan`'ın,
 *   `sesli_not`'un, öteki cihazların ve `device_id`'siz satırlar, aynı `device_id`'yi taşısalar bile işlenmez.
 *   Yan etki (bilinçli): birinci servis tarafında uygulanmış ama telefonda ret listesine düşmüşse de satırı
 *   kendi satırıdır; telefon iyimser değişikliği geri alıp ikinciyi onsuz yollarsa ikinci onu geri alır
 *   (eklediğini çıkarır, çıkardığını geri getirir). Öteki yazarların değişikliği bundan etkilenmez.
 * Yöntem: güncel değerden başlanır, `rev > temel` satırları azalan sırayla geri alınır: satırın `sonraki`
 * parçasında liste alanı varsa geri yürünen değere eşit olmalıdır (`null` = alan yok = `[]`), sonra değer
 * `onceki`'deki olur. Parçada alan yoksa o satır listeyi değiştirmemiştir (`fark` yalnız değişen alanı yazar;
 * v2 çağının satırları, `durum`, `sil`, `geri_yukle` böyledir), değer aynen geçer. Alan yalnız bir parçada
 * varsa geçmiş tutarsızdır. Geçmiş hiç budanmadığı için (değişmez) yürüme her zaman temele varır.
 * Kendi satırları sonra artan sırayla işlenir: satırın `onceki`→`sonraki` farkında eklenen öğe tabana eklenir
 * (varsa değeri yenilenir), çıkarılan çıkarılır, değeri değişen yenilenir; sıra satırın `sonraki` sırasıdır,
 * satırın görmediği taban öğeleri sonda (`kendiFarkiniIsle`). Böylece telefonun birinci işlemle yaptığı yeniden
 * sıralama tabana geçer; ikinci işlemde güncel tabana eşit kalır ve sonuç gelenin sırasıdır (birleşim kural 5).
 */
export function ajandaListeTabani(g: {
  temel: number;
  guncel: { revizyon: number; baglantilar?: AjandaBaglanti[] | undefined; ekler?: AjandaEki[] | undefined };
  satirlar: readonly AjandaListeTabanSatiri[];
  kendi?: string | undefined;
}): AjandaListeTabaniSonucu {
  const { guncel } = g;
  const yol = temeldenSonrakiSatirlar(g);
  if (!yol.ok) return yol;
  const { sonraki } = yol;
  const taban: Record<AjandaListeAlani, Oge[]> = { baglantilar: liste(guncel.baglantilar), ekler: liste(guncel.ekler) };
  for (const s of sonraki) {
    const o = s.onceki as Record<string, unknown>;
    const y = s.sonraki as Record<string, unknown>;
    for (const alan of AJANDA_LISTE_ALANLARI) {
      const oVar = o[alan] !== undefined;
      const yVar = y[alan] !== undefined;
      if (oVar !== yVar) return { ok: false, neden: "gecmis_tutarsiz" };
      if (!yVar) continue;
      if (!ayni(liste(y[alan]), taban[alan])) return { ok: false, neden: "gecmis_tutarsiz" };
      taban[alan] = liste(o[alan]);
    }
  }
  if (g.kendi !== undefined) {
    for (const s of [...sonraki].reverse()) {
      if (s.yazar.yol !== "elle" || s.yazar.device_id !== g.kendi) continue;
      for (const alan of AJANDA_LISTE_ALANLARI) {
        const y = (s.sonraki as Record<string, unknown>)[alan];
        if (y === undefined) continue;
        taban[alan] = kendiFarkiniIsle(taban[alan], liste((s.onceki as Record<string, unknown>)[alan]), liste(y), AJANDA_LISTE_ANAHTARLARI[alan]);
      }
    }
  }
  return { ok: true, taban: { baglantilar: taban.baglantilar as AjandaBaglanti[], ekler: taban.ekler as AjandaEki[] } };
}

/**
 * Taban kurulumunun ortak ilk adımı (`ajandaListeTabani`, `ajandaBolgeTabani`): satırları temelden süzer, sırayı,
 * uzunluğu, temel satırını ve en yeni satırın güncel revizyon olduğunu denetler; temelden yeni satırları (azalan)
 * verir.
 */
function temeldenSonrakiSatirlar(g: {
  temel: number;
  guncel: { revizyon: number };
  satirlar: readonly AjandaListeTabanSatiri[];
}): { ok: true; sonraki: AjandaListeTabanSatiri[] } | { ok: false; neden: AjandaListeTabaniYokNedeni } {
  const { temel, guncel } = g;
  if (temel > guncel.revizyon) return { ok: false, neden: "temel_ileride" };
  const satirlar = g.satirlar.filter((s) => s.rev >= temel);
  for (let i = 1; i < satirlar.length; i++) if (!(satirlar[i - 1]!.rev > satirlar[i]!.rev)) return { ok: false, neden: "gecmis_tutarsiz" };
  const sonraki = satirlar.filter((s) => s.rev > temel);
  if (sonraki.length > AJANDA_LISTE_TABAN_SATIR) return { ok: false, neden: "gecmis_cok_uzun" };
  const temelSatiri = satirlar[satirlar.length - 1];
  if (temelSatiri === undefined || temelSatiri.rev !== temel) {
    const enEski = sonraki[sonraki.length - 1];
    return { ok: false, neden: enEski !== undefined && enEski.islem === "ekle" ? "temel_dogumdan_once" : "temel_kaydin_degil" };
  }
  if (satirlar[0]!.rev !== guncel.revizyon) return { ok: false, neden: "gecmis_tutarsiz" };
  return { ok: true, sonraki };
}

/**
 * Bir satırın `onceki`→`sonraki` öğe farkını tabana işler (`ajandaListeTabani`, `kendi`). Küme ve değer: satırın
 * çıkardığı öğe çıkar, eklediği eklenir (tabanda varsa değeri yenilenir), değerini değiştirdiği yenilenir; satırın
 * `onceki`'sinde olup tabanda olmayan öğe (temelden sonra başka yazarın eklediği) tabana girmez. Sıra: satırın
 * `sonraki` sırası (telefonun o andaki sırası; ikinci işlem onun üzerine kurulur, yeniden sıralama kaybolmaz),
 * ardından tabanda olup satırın hiç görmediği öğeler (ne `onceki`'de ne `sonraki`'de) taban sırasıyla.
 */
function kendiFarkiniIsle(taban: Oge[], once: Oge[], sonra: Oge[], a: AjandaListeAnahtari): Oge[] {
  const O = new Map(once.map((x) => [anahtarOku(x, a), x] as const));
  const B = new Map(taban.map((x) => [anahtarOku(x, a), x] as const));
  const sonuc: Oge[] = [];
  for (const y of sonra) {
    const k = anahtarOku(y, a);
    const x = B.get(k);
    if (x === undefined) {
      if (!O.has(k)) sonuc.push(y); // bu satır ekledi
      continue;
    }
    sonuc.push(!O.has(k) || !ayni(O.get(k), y) ? y : x);
  }
  const S = new Set(sonra.map((y) => anahtarOku(y, a)));
  for (const [k, x] of B) if (!S.has(k) && !O.has(k)) sonuc.push(x);
  return sonuc;
}

// Bölge ve konum çifti (telefonun `guncelle`'si)

/**
 * `bolge` ile `bolge_konumu` tek çifttir: konum, dayandığı bölgenin koordinatıdır. Tekil alanlarda "son yazan
 * kazanır" iki alanı ayrı ayrı uygularsa yarışta çift bozulur (telefon Market'in konumunu K2 yapar, PC aynı arada
 * bölgeyi Bakkal yapar: sonuç Bakkal + Market'in koordinatı). Bu yüzden telefonun `guncelle`'si `bolge_konumu`
 * verip `bolge` vermiyorsa konum, ancak kaydın güncel bölgesi değişikliğin dayandığı bölgeyle (`temel_revizyon`'daki
 * bölge, `ajandaBolgeTabani`) aynı yerse uygulanır. Uygulanmazsa servis değişikliğin geri kalanını uygular,
 * `bolge_konumu`'yu `korunan_alanlar`'a koyar (işlem sonucu ve geçmiş satırı), güncel konum kalır.
 *
 * Nedenler (günlük ve test içindir, kabloda alanı yok):
 * - `bolge_degisti`: güncel bölge tabandakinden başka bir yer (`ajandaBolgeAnahtari` farklı ya da biri yok).
 * - `taban_yok`: taban kurulamadı (`AJANDA_LISTE_TABANI_YOK_NEDENLERI`); güvenli taraf konumu uygulamamaktır.
 */
export const AJANDA_KONUM_KAPISI_NEDENLERI = ["bolge_degisti", "taban_yok"] as const;
export type AjandaKonumKapisiNedeni = (typeof AJANDA_KONUM_KAPISI_NEDENLERI)[number];

export type AjandaKonumKapisiSonucu = { uygula: true } | { uygula: false; neden: AjandaKonumKapisiNedeni };

/** İki bölge adı aynı yer mi: ikisi de yok, ya da ikisi de var ve eşleşme anahtarları (`ajandaBolgeAnahtari`) eşit. */
function ayniYer(a: string | undefined, b: string | undefined): boolean {
  if (a === undefined || b === undefined) return a === b;
  return ajandaBolgeAnahtari(a) === ajandaBolgeAnahtari(b);
}

/**
 * Konum kapısı (saf; vektör `ajanda-liste-birlesimi.json` `konum_kapisi.durumlar`). Kurallar sırayla:
 * 1. Değişiklik `bolge_konumu` vermiyorsa ya da `bolge`'yi de veriyorsa (`null` dahil) kapı açıktır: çift birlikte
 *    gelmiştir, son yazan kazanır; bölge başka yere değişince konumun düşmesi `ajandaDegisikligiUygula`'dadır.
 * 2. Verilen konum güncel konumla aynıysa (`null` ve kayıtta konum yok dahil) açıktır: değişiklik yoktur.
 * 3. Taban yoksa (`taban === null`) kapalıdır: `taban_yok`.
 * 4. Güncel bölge tabandaki bölgeyle aynı yerse (`ayniYer`; yalnız yazılışı değişen ad aynı yerdir) açıktır,
 *    değilse kapalıdır: `bolge_degisti`. Kaldırma (`bolge_konumu: null`) da konum ifadesidir, aynı kurala girer.
 */
export function ajandaKonumKapisi(g: {
  degisiklik: { bolge?: string | null | undefined; bolge_konumu?: AjandaBolgeKonumu | null | undefined };
  guncel: { bolge?: string | undefined; bolge_konumu?: AjandaBolgeKonumu | undefined };
  taban: { bolge?: string | undefined } | null;
}): AjandaKonumKapisiSonucu {
  const { degisiklik: d, guncel, taban } = g;
  if (d.bolge_konumu === undefined || d.bolge !== undefined) return { uygula: true };
  if (ayni(d.bolge_konumu, guncel.bolge_konumu ?? null)) return { uygula: true };
  if (taban === null) return { uygula: false, neden: "taban_yok" };
  return ayniYer(taban.bolge, guncel.bolge) ? { uygula: true } : { uygula: false, neden: "bolge_degisti" };
}

export type AjandaBolgeTabaniSonucu = { ok: true; taban: { bolge?: string } } | { ok: false; neden: AjandaListeTabaniYokNedeni };

/**
 * `temel_revizyon`'daki bölge, liste tabanıyla aynı geçmişten ve aynı yöntemle (`ajandaListeTabani`; girdi,
 * denetimler ve `kendi` ölçütü aynıdır; vektör `konum_kapisi.taban`). Güncel bölgeden başlanır, `rev > temel`
 * satırları azalan sırayla geri alınır: `sonraki`'de `bolge` varsa geri yürünen değere eşit olmalıdır (`null` =
 * bölge yok), değer `onceki`'deki olur; alan yalnız bir parçada varsa `gecmis_tutarsiz`. Sonra işlemi yollayan
 * cihazın temelden sonraki kendi `elle` satırları artan sırayla işlenir: `bolge` yazan satırın `sonraki` değeri
 * tabana geçer (telefonun kuyrukta bekleyen işlemi o bölgeyi görmüştür).
 */
export function ajandaBolgeTabani(g: {
  temel: number;
  guncel: { revizyon: number; bolge?: string | undefined };
  satirlar: readonly AjandaListeTabanSatiri[];
  kendi?: string | undefined;
}): AjandaBolgeTabaniSonucu {
  const yol = temeldenSonrakiSatirlar(g);
  if (!yol.ok) return yol;
  const { sonraki } = yol;
  const oku = (p: unknown): string | null | undefined => (p as Record<string, unknown>).bolge as string | null | undefined;
  let bolge: string | null = g.guncel.bolge ?? null;
  for (const s of sonraki) {
    const o = oku(s.onceki);
    const y = oku(s.sonraki);
    if ((o !== undefined) !== (y !== undefined)) return { ok: false, neden: "gecmis_tutarsiz" };
    if (y === undefined) continue;
    if (y !== bolge) return { ok: false, neden: "gecmis_tutarsiz" };
    bolge = o ?? null;
  }
  if (g.kendi !== undefined) {
    for (const s of [...sonraki].reverse()) {
      if (s.yazar.yol !== "elle" || s.yazar.device_id !== g.kendi) continue;
      const y = oku(s.sonraki);
      if (y !== undefined) bolge = y;
    }
  }
  return { ok: true, taban: bolge === null ? {} : { bolge } };
}
