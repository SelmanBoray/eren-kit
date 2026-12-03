"""Beyin okuma işlemleri: yol, gez, ara, oku.

Her genel fonksiyon (yol hariç) bir dict döndürür. `metin` alanı modele giden
düz metindir: her satırda düğüm id'si köşeli parantez içinde görünür ve metin
hiçbir koşulda `butce` karakterini aşmaz. Sığmayan satırlar sondan atılır ve
yerine "… (+N daha, beyin_ara ile daralt)" satırı konur (o da bütçe içinde).

Gizlilik (dict ve metin için aynı):
- sir_icerir: yalnız başlık ve "[gizli içerik]"; özet, ayrıntı, olgu, ek yok.
  Aramada da gövde eşleşmesiyle bulunmaz (bkz. `_sir_eslesir`).
- ozel: gez ve ara'da yalnız başlık ve "[özel]"; oku() tam döner.
- Tanınmayan gizlilik değeri sir_icerir sayılır (kapalı başarısızlık).
- Gizlilik okuma anında kalıtılır: etkin değer = düğüm ve birincil ata
  zincirinin en kısıtlayıcısı (normal < ozel < sir_icerir). Tüm kurallar
  etkin değere göre uygulanır.

Genel fonksiyonlar istisna fırlatmaz; hata durumunda {hata, metin} döner
(yol() boş liste döner).

Dil: gez/ara/oku `dil` anahtar sözcüğü alır (bkz. `dil.py`). Varsayılan "tr" (CLI ve
servisin dil verilmeyen istekleri); "en" MCP köprüsü içindir. Dil yalnız `metin` ve
`hata`yı değiştirir; dict'teki yapısal alanlar (işaretli özetler dahil) hep aynıdır.
"""

from __future__ import annotations

import functools
import inspect
import re
from datetime import datetime
from typing import Any

from . import db
from . import dil as _dil

__all__ = ["yol", "gez", "ara", "oku"]

OZEL_ISARET = "[özel]"
GIZLI_ISARET = "[gizli içerik]"

COCUK_OZET_SINIR = 100
ARA_OZET_SINIR = 100
BASLIK_SINIR = 120
YOL_PARCA_SINIR = 40
DUGUM_OZET_SINIR = 400
OLGU_METIN_SINIR = 300
EK_OZET_SINIR = 100
OLGU_SAYISI = 8
KAYNAK_REF_SINIR = 40
KAYNAKSIZ = "kaynaksız"
OZEL_ISARET_EN = "[private]"
GIZLI_ISARET_EN = "[secret]"
KAYNAKSIZ_EN = "unsourced"
_YOL_DERINLIK = 64

_KUYRUK = "… (+{n} daha, beyin_ara ile daralt)"
_KUYRUK_EN = "… (+{n} more, narrow with beyin_ara)"
_t = _dil.t

_NORMAL, _OZEL, _SIR = "normal", "ozel", "sir_icerir"

# Satır türleri (_derle için)
_BASLIK = "baslik"  # bölüm başlığı: sonda tek kalırsa atılır, sayılmaz
_OGE = "oge"  # sayılan içerik satırı
_NOT = "not"  # sayılmayan ama atılmayan not satırı


# --------------------------------------------------------------------------
# Küçük yardımcılar
# --------------------------------------------------------------------------

_BOSLUK = re.compile(r"\s+")
_ALFABE = "0123456789abcçdefgğhıijklmnoöprsştuüvwxyz"
_SIRA = {c: i for i, c in enumerate(_ALFABE)}
_FTS_ISLEC = {"and", "or", "not", "near"}


def _tek_satir(s: Any) -> str:
    if s is None:
        return ""
    return _BOSLUK.sub(" ", str(s)).strip()


def _kisalt(s: Any, sinir: int) -> str:
    s = _tek_satir(s)
    if len(s) <= sinir:
        return s
    return s[: max(sinir - 1, 0)].rstrip() + "…"


def _tr_kucuk(s: str) -> str:
    return s.replace("I", "ı").replace("İ", "i").lower()


def _tr_anahtar(s: Any) -> tuple:
    return tuple(_SIRA.get(c, 1000 + ord(c)) for c in _tr_kucuk(_tek_satir(s)))


def _yerel_gun(deger: Any) -> str:
    """Zaman damgasının yerel takvim günü (YYYY-AA-GG).

    Saat dilimli damga (db UTC "Z" yazar) sistemin yerel saat dilimine çevrilir;
    yalnız tarih, saat dilimsiz ya da çözülemeyen değer olduğu gibi ilk 10 karakter.
    """
    s = _tek_satir(deger)
    if not s:
        return ""
    try:
        an = datetime.fromisoformat(s[:-1] + "+00:00" if s.endswith(("Z", "z")) else s)
    except ValueError:
        return s[:10]
    if an.tzinfo is None:
        return s[:10]
    return an.astimezone().date().isoformat()


def _butce(butce: Any) -> int:
    try:
        return max(int(butce), 0)
    except (TypeError, ValueError):
        return 0


def _sinirla(metin: str, butce: int) -> str:
    if len(metin) <= butce:
        return metin
    if butce <= 0:
        return ""
    if butce == 1:
        return "…"
    return metin[: butce - 1].rstrip() + "…"


def _giz(deger: Any) -> str:
    """Gizlilik değerini normalleştirir; tanınmayan değer sır sayılır."""
    if deger is None or deger == "" or deger == _NORMAL:
        return _NORMAL
    if deger == _OZEL:
        return _OZEL
    return _SIR


_GIZ_SIRA = {_NORMAL: 0, _OZEL: 1, _SIR: 2}


def _en_kisitli(a: str, b: str) -> str:
    return a if _GIZ_SIRA[a] >= _GIZ_SIRA[b] else b


class _EtkinGizlilik:
    """Etkin gizlilik = düğüm ve birincil ata zincirinin en kısıtlayıcısı (O6).

    Çağrı başına bir örnek; ortak atalar önbellekten gelir, böylece ara'da
    her sonuç için zincir yalnız ilk görülen kısma kadar yürünür.

    Kapalı başarısızlık (DESIGN §16.2, arayuz._Etkin ile aynı kural): düğüm ya da
    birincil atalarından biri bulunamıyorsa, zincir döngüye giriyorsa ya da zincir
    (düğüm dahil) `_YOL_DERINLIK` düğümden uzunsa sonuç sir_icerir. Önbellek yalnız
    kesin bilinen sonucu tutar: derinlik sınırında kesilen yürüyüşün ara düğümleri
    önbelleğe yazılmaz; böylece sonuç çağrı sırasından bağımsızdır.
    """

    def __init__(self, con) -> None:
        self.con = con
        self.onbellek: dict[Any, str] = {}
        # Kesin derinlik (tepe = 0); sir_icerir sonuçlarda gerekmez, tutulmaz.
        self.derinlik: dict[Any, int] = {}

    def _yaz(self, id, giz: str, derinlik: int | None) -> None:
        self.onbellek[id] = giz
        if giz != _SIR and derinlik is not None:
            self.derinlik[id] = derinlik

    def cocuk(self, cocuk_id, ebeveyn_id, kendi: str) -> str:
        """Birincil ebeveyni `ebeveyn_id` olan çocuğun etkin gizliliği (gez için).

        Ebeveynin kesin sonucu biliniyorsa zincir yeniden yürünmez.
        """
        if cocuk_id in self.onbellek:
            return self.onbellek[cocuk_id]
        e_giz = self(ebeveyn_id)
        if e_giz == _SIR:
            self._yaz(cocuk_id, _SIR, None)
            return _SIR
        e_der = self.derinlik.get(ebeveyn_id)
        if e_der is None:
            return self(cocuk_id)
        if e_der + 2 > _YOL_DERINLIK:  # çocuğun zinciri e_der + 2 düğüm
            self._yaz(cocuk_id, _SIR, None)
            return _SIR
        g = _en_kisitli(_giz(kendi), e_giz)
        self._yaz(cocuk_id, g, e_der + 1)
        return g

    def __call__(self, id) -> str:
        if id in self.onbellek:
            return self.onbellek[id]
        zincir: list[tuple[Any, str]] = []  # baştan (id) tepeye
        gorulen: set = set()
        simdiki = id
        kirik = False  # kesin olarak kırık: bulunamayan düğüm ya da döngü
        while simdiki is not None and simdiki not in self.onbellek:
            if simdiki in gorulen:
                kirik = True
                break
            if len(zincir) >= _YOL_DERINLIK:
                # Zincir sınırdan uzun: yalnız başlangıç düğümü kesin (sır);
                # ara düğümlerin derinliği bilinmiyor, önbelleğe yazılmaz.
                self._yaz(id, _SIR, None)
                return _SIR
            gorulen.add(simdiki)
            r = self.con.execute(
                "SELECT d.gizlilik, (SELECT k.ebeveyn FROM kenar k WHERE k.cocuk = d.id "
                "AND k.tur = 'alt' ORDER BY k.birincil DESC, k.sira LIMIT 1) "
                "FROM dugum d WHERE d.id = ?",
                (simdiki,),
            ).fetchone()
            if r is None:
                kirik = True
                break
            zincir.append((simdiki, _giz(r[0])))
            simdiki = r[1]

        if kirik:
            # Yürünen her düğümün zinciri aynı kırık noktadan geçer: hepsi kesin sır.
            for d_id, _g in zincir:
                self._yaz(d_id, _SIR, None)
            self._yaz(id, _SIR, None)
            return _SIR

        if simdiki is None:
            taban, der = _NORMAL, -1  # tepeye ulaşıldı
        else:
            taban = self.onbellek[simdiki]
            der = self.derinlik.get(simdiki)
            if taban == _SIR or der is None:
                for d_id, _g in zincir:
                    self._yaz(d_id, _SIR, None)
                return _SIR
        for d_id, g in reversed(zincir):
            der += 1
            # Zincir (düğüm dahil) der + 1 düğüm; sınırı aşan düğüm ve altı sır.
            taban = _SIR if der + 1 > _YOL_DERINLIK else _en_kisitli(taban, g)
            self._yaz(d_id, taban, der)
        return self.onbellek[id]


def _isaret(giz: str) -> str:
    return OZEL_ISARET if giz == _OZEL else GIZLI_ISARET


def _isaret_metin(giz: str) -> str:
    """Metin satırındaki gizlilik işareti (dil seçimine göre); dict alanları `_isaret` kullanır."""
    return _t(_isaret(giz), OZEL_ISARET_EN if giz == _OZEL else GIZLI_ISARET_EN)


def _kuyruk(n: int) -> str:
    return _t(_KUYRUK, _KUYRUK_EN).format(n=n)


def _cocuk_sayisi(n: int) -> str:
    return _t(f"{n} alt", f"{n} child" if n == 1 else f"{n} children")


def _liste_ozeti(ozet: Any, giz: str, sinir: int) -> str | None:
    """gez/ara için özet: normal → kısaltılmış, ozel/sir → yalnız işaret."""
    if giz != _NORMAL:
        return _isaret(giz)
    s = _kisalt(ozet, sinir)
    return s or None


def _hata(mesaj: str, butce: int) -> dict:
    return {"hata": mesaj, "metin": _sinirla(_t("Hata: ", "Error: ") + mesaj, butce)}


def _guvenli(f):
    """Sözleşme: istisna fırlatma. Beklenmeyen hata → {hata, metin}.

    `dil` anahtar sözcüğünü alır (f'e geçirmez): metin çağrı süresince o dilde üretilir.
    """
    imza = inspect.signature(f)

    @functools.wraps(f)
    @_dil.dilli
    def sar(*args, **kwargs):
        try:
            return f(*args, **kwargs)
        except Exception as e:  # noqa: BLE001 — bilinçli: sözleşme gereği
            try:
                butce = imza.bind_partial(*args, **kwargs).arguments.get(
                    "butce", imza.parameters["butce"].default
                )
            except Exception:  # noqa: BLE001
                butce = imza.parameters["butce"].default
            return _hata(f"{type(e).__name__}: {e}", _butce(butce))

    return sar


def _derle(bas: list[str], ogeler: list[tuple[str, str]], butce: int) -> str:
    """Zorunlu `bas` satırları + sondan kesilebilir `ogeler` → bütçeli metin."""
    tum = "\n".join(bas + [s for s, _ in ogeler])
    if len(tum) <= butce:
        return tum
    toplam = sum(1 for _, t in ogeler if t == _OGE)

    en_iyi: list[str] | None = None
    onek_uzunluk = len("\n".join(bas))
    sayilan = 0
    for k in range(len(ogeler) + 1):
        if k > 0:
            s, t = ogeler[k - 1]
            onek_uzunluk += len(s) + (1 if (bas or k > 1) else 0)
            if t == _OGE:
                sayilan += 1
            if onek_uzunluk > butce:
                break
        govde = ogeler[:k]
        while govde and govde[-1][1] == _BASLIK:
            govde = govde[:-1]
        kalan = toplam - sayilan
        aday = bas + [s for s, _ in govde]
        if kalan:
            aday = aday + [_kuyruk(kalan)]
        if len("\n".join(aday)) <= butce:
            en_iyi = aday
    if en_iyi is not None:
        return "\n".join(en_iyi)

    # Zorunlu kısım bile sığmıyor: başı kes, mümkünse kuyruğu koru.
    bas_metin = "\n".join(bas)
    if toplam:
        kuyruk = _kuyruk(toplam)
        yer = butce - len(kuyruk) - 1
        if yer >= 20:
            return _sinirla(_sinirla(bas_metin, yer) + "\n" + kuyruk, butce)
    return _sinirla(bas_metin, butce)


# --------------------------------------------------------------------------
# Veri erişimi
# --------------------------------------------------------------------------

# Sütun sırası: 0 id, 1 anahtar, 2 baslik, 3 ozet, 4 ayrinti, 5 tur,
# 6 durum, 7 gizlilik, 8 tarih
_DUGUM_SQL = (
    "SELECT id, anahtar, baslik, ozet, ayrinti, tur, durum, gizlilik, tarih "
    "FROM dugum WHERE id = ?"
)


def _dugum(con, id) -> tuple | None:
    if id is None:
        return None
    r = con.execute(_DUGUM_SQL, (id,)).fetchone()
    return tuple(r) if r is not None else None


def _yol_idleri(con, id) -> list:
    zincir = [id]
    gorulen = {id}
    simdiki = id
    for _ in range(_YOL_DERINLIK):
        r = con.execute(
            "SELECT ebeveyn FROM kenar WHERE cocuk = ? AND tur = 'alt' "
            "ORDER BY birincil DESC, sira LIMIT 1",
            (simdiki,),
        ).fetchone()
        if r is None or r[0] in gorulen:
            break
        simdiki = r[0]
        gorulen.add(simdiki)
        zincir.append(simdiki)
    zincir.reverse()
    return zincir


def _yol_metni(basliklar: list[str]) -> str:
    return " › ".join(_kisalt(b, YOL_PARCA_SINIR) for b in basliklar)


def _durum_eki(durum: Any) -> str | None:
    d = _tek_satir(durum)
    return d if d and d != "aktif" else None


# --------------------------------------------------------------------------
# Sözleşme fonksiyonları
# --------------------------------------------------------------------------


def yol(con, id) -> list[str]:
    """Kökten birincil ebeveyn zinciriyle başlıklar (kök dahil).

    Olmayan id ya da hata → [] (dönüş tipi liste olduğu için).
    """
    try:
        if _dugum(con, id) is None:
            return []
        sonuc = []
        for d_id in _yol_idleri(con, id):
            r = con.execute("SELECT baslik FROM dugum WHERE id = ?", (d_id,)).fetchone()
            if r is not None:
                sonuc.append(_tek_satir(r[0]))
        return sonuc
    except Exception:  # noqa: BLE001 — sözleşme: istisna fırlatma
        return []


@_guvenli
def gez(con, id=None, butce=1500) -> dict:
    """Bir düğümü ve doğrudan alt dallarını başlık + kısa özetle listeler."""
    butce = _butce(butce)
    if id is None:
        # Okuma yolu: kök yoksa oluşturmaz (kok_id yazar ve yazma kilidini açık bırakır).
        id = db.kok_bul(con)
        if id is None:
            return _hata(_t("kök düğüm bulunamadı", "root node not found"), butce)
    r = _dugum(con, id)
    if r is None:
        return _hata(_t(f"düğüm yok: {id}", f"node not found: {id}"), butce)

    etkin = _EtkinGizlilik(con)
    giz = etkin(r[0])
    yol_l = yol(con, r[0])
    dugum = {
        "id": r[0],
        "baslik": r[2],
        "ozet": (r[3] if giz == _NORMAL else _isaret(giz)),
        "yol": yol_l,
    }

    satirlar = con.execute(
        "SELECT d.id, d.baslik, d.ozet, d.gizlilik, d.durum, k.birincil, k.sira, "
        "(SELECT COUNT(*) FROM kenar k2 WHERE k2.ebeveyn = d.id AND k2.tur = 'alt') "
        "FROM kenar k JOIN dugum d ON d.id = k.cocuk "
        "WHERE k.ebeveyn = ? AND k.tur = 'alt' AND k.cocuk != k.ebeveyn",
        (r[0],),
    ).fetchall()
    tekil: dict[Any, tuple] = {}
    for s in satirlar:
        s = tuple(s)
        onceki = tekil.get(s[0])
        if onceki is None or (s[5] and not onceki[5]):
            tekil[s[0]] = s
    sirali = sorted(
        tekil.values(),
        key=lambda s: (s[6] is None, s[6] if s[6] is not None else 0, _tr_anahtar(s[1])),
    )

    cocuklar = []
    ogeler: list[tuple[str, str]] = []
    for s in sirali:
        ek = not s[5]
        if ek:
            c_giz = etkin(s[0])  # kendi birincil zinciri bu düğüm değil
        else:
            c_giz = etkin.cocuk(s[0], r[0], s[3])
        c = {
            "id": s[0],
            "baslik": s[1],
            "ozet": _liste_ozeti(s[2], c_giz, COCUK_OZET_SINIR),
            "cocuk_sayisi": int(s[7] or 0),
            "gizlilik": c_giz,
            "ek": ek,
        }
        cocuklar.append(c)
        satir = f"- [{s[0]}] {_kisalt(s[1], BASLIK_SINIR)}"
        if c_giz != _NORMAL:
            satir += " " + _isaret_metin(c_giz)
        elif c["ozet"]:
            satir += " — " + c["ozet"]
        ekler = []
        if c["cocuk_sayisi"]:
            ekler.append(_cocuk_sayisi(c["cocuk_sayisi"]))
        d_ek = _durum_eki(s[4])
        if d_ek:
            ekler.append(d_ek)
        if ekler:
            satir += " (" + ", ".join(ekler) + ")"
        if ek:
            satir += _t(" (ek)", " (secondary)")
        ogeler.append((satir, _OGE))

    bas = [f"# [{r[0]}] {_yol_metni(yol_l) or _kisalt(r[2], BASLIK_SINIR)}"]
    if giz == _NORMAL:
        oz = _kisalt(r[3], DUGUM_OZET_SINIR)
        if oz:
            bas.append(oz)
    elif giz == _OZEL:
        bas.append(_t(f"{OZEL_ISARET} özet için beyin_oku", f"{OZEL_ISARET_EN} summary via beyin_oku"))
    else:
        bas.append(_isaret_metin(_SIR))
    if cocuklar:
        bas.append(_t(f"Alt dallar ({len(cocuklar)}):", f"Children ({len(cocuklar)}):"))
    else:
        bas.append(_t("Alt dal yok.", "No children."))

    return {"dugum": dugum, "cocuklar": cocuklar, "metin": _derle(bas, ogeler, butce)}


def _sir_eslesir(sorgu: str, baslik: Any) -> bool:
    """Sır düğümü yalnız sorgunun tüm terimleri başlıkta geçiyorsa listelenir.

    Aksi halde arama, gizli gövdenin içeriğini doğrulayan bir kâhine dönüşür
    (ör. "şifre 1234" araması sır düğümünü bulursa gövdede 1234 olduğu sızar).
    """
    # FTS ile aynı katlama (db.normalize): "sifre kasasi" ile "Şifre kasası" aynı
    # düğümü aynı biçimde bulur. Yalnız başlığa bakılır; gövde hiç okunmaz.
    terimler = [t for t in db.normalize(sorgu).split() if t not in _FTS_ISLEC]
    if not terimler:
        return False
    b = db.normalize(_tek_satir(baslik))
    return all(t in b for t in terimler)


@_guvenli
def ara(con, sorgu, alt_agac=None, k=5, butce=1200) -> dict:
    """Tam metin arama; sonuçları başlık + kısa özet + yol ile listeler."""
    butce = _butce(butce)
    sorgu = _tek_satir(sorgu)
    if not sorgu:
        return _hata(_t("boş sorgu", "empty query"), butce)
    try:
        k = max(int(k), 1)
    except (TypeError, ValueError):
        k = 5
    alt_r = None
    if alt_agac is not None:
        alt_r = _dugum(con, alt_agac)
        if alt_r is None:
            return _hata(_t(f"alt ağaç düğümü yok: {alt_agac}",
                            f"subtree node not found: {alt_agac}"), butce)

    ham = db.fts_ara(con, sorgu, k=k * 3, alt_agac=alt_agac) or []
    ham = sorted(ham, key=lambda x: -(x[1] if x[1] is not None else float("-inf")))

    etkin = _EtkinGizlilik(con)
    sonuclar = []
    gorulen = set()
    for d_id, _skor in ham:
        if len(sonuclar) >= k:
            break
        if d_id in gorulen:
            continue
        gorulen.add(d_id)
        r = _dugum(con, d_id)
        if r is None:
            continue
        giz = etkin(r[0])
        if giz == _SIR and not _sir_eslesir(sorgu, r[2]):
            continue
        sonuclar.append(
            {
                "id": r[0],
                "baslik": r[2],
                "yol": yol(con, r[0]),
                "ozet": _liste_ozeti(r[3], giz, ARA_OZET_SINIR),
                "_giz": giz,
            }
        )

    ogeler: list[tuple[str, str]] = []
    for s in sonuclar:
        giz = s.pop("_giz")
        satir = f"- [{s['id']}] {_kisalt(s['baslik'], BASLIK_SINIR)}"
        if giz != _NORMAL:
            satir += " " + _isaret_metin(giz)
        elif s["ozet"]:
            satir += " — " + s["ozet"]
        ust = s["yol"][1:-1]
        if ust:
            satir += f" ({_yol_metni(ust)})"
        ogeler.append((satir, _OGE))

    q = _kisalt(sorgu, 80)
    kapsam = ""
    if alt_r is not None:
        kapsam = _t(" · alt ağaç", " · subtree") + f" [{alt_r[0]}] {_kisalt(alt_r[2], YOL_PARCA_SINIR)}"
    n = len(sonuclar)
    if sonuclar:
        bas = [_t(f'Arama "{q}"{kapsam}: {n} sonuç',
                  f'Search "{q}"{kapsam}: {n} result' + ("" if n == 1 else "s"))]
    else:
        bas = [_t(f'Arama "{q}"{kapsam}: sonuç yok.', f'Search "{q}"{kapsam}: no results.')]
    return {"sonuclar": sonuclar, "metin": _derle(bas, ogeler, butce)}


@_guvenli
def oku(con, id, butce=2500) -> dict:
    """Bir düğümün tamamı: ayrıntı, aktif olgular, ebeveynler, ilgililer, ekler."""
    butce = _butce(butce)
    r = _dugum(con, id)
    if r is None:
        return _hata(_t(f"düğüm yok: {id}", f"node not found: {id}"), butce)
    giz = _EtkinGizlilik(con)(r[0])
    sir = giz == _SIR
    yol_l = yol(con, r[0])

    dugum = {
        "id": r[0],
        "baslik": r[2],
        "ozet": GIZLI_ISARET if sir else r[3],
        "ayrinti": None if sir else r[4],
        "tur": r[5],
        "durum": r[6],
        "tarih": r[8],
        "yol": yol_l,
    }

    olgular: list[dict] = []
    olgu_toplam = 0
    if not sir:
        olgu_toplam = con.execute(
            "SELECT COUNT(*) FROM olgu WHERE dugum = ? AND durum = 'aktif'", (r[0],)
        ).fetchone()[0]
        # O4: kaynak her olguyla birlikte gösterilir; zehirli bir olgu
        # "kullanıcı hakkında doğru bilgi" gibi değil, nereden geldiğiyle sunulur.
        for o in con.execute(
            "SELECT o.id, o.metin, o.gecerli_bas, o.olusturma, ka.tur, ka.ref "
            "FROM olgu o LEFT JOIN kaynak ka ON ka.id = o.kaynak_id "
            "WHERE o.dugum = ? AND o.durum = 'aktif' "
            "ORDER BY COALESCE(o.gecerli_bas, o.olusturma) DESC, o.olusturma DESC, o.id DESC "
            "LIMIT ?",
            (r[0], OLGU_SAYISI),
        ).fetchall():
            # Ref çoğu zaman yol/oturum kimliği: ayırt edici kısım sonda.
            ref = _tek_satir(o[5])
            if len(ref) > KAYNAK_REF_SINIR:
                ref = "…" + ref[-(KAYNAK_REF_SINIR - 1):]
            ref = ref or None
            olgular.append(
                {
                    "id": o[0],
                    "metin": o[1],
                    "tarih": o[2] or o[3],
                    "kaynak_tur": o[4] or KAYNAKSIZ,
                    "kaynak_ref": ref,
                }
            )

    ebeveynler = [
        {"id": e[0], "baslik": e[1], "birincil": bool(e[2])}
        for e in con.execute(
            "SELECT d.id, d.baslik, k.birincil FROM kenar k "
            "JOIN dugum d ON d.id = k.ebeveyn "
            "WHERE k.cocuk = ? AND k.tur = 'alt' ORDER BY k.birincil DESC, k.sira",
            (r[0],),
        ).fetchall()
    ]

    ilgililer: list[dict] = []
    ilg_gorulen = {r[0]}
    for i in con.execute(
        "SELECT d.id, d.baslik, k.sira FROM kenar k JOIN dugum d ON d.id = k.cocuk "
        "WHERE k.ebeveyn = ? AND k.tur = 'ilgili' "
        "UNION ALL "
        "SELECT d.id, d.baslik, k.sira FROM kenar k JOIN dugum d ON d.id = k.ebeveyn "
        "WHERE k.cocuk = ? AND k.tur = 'ilgili'",
        (r[0], r[0]),
    ).fetchall():
        if i[0] in ilg_gorulen:
            continue
        ilg_gorulen.add(i[0])
        ilgililer.append({"id": i[0], "baslik": i[1]})

    ekler: list[dict] = []
    if not sir:
        ekler = [
            {"ad": e[0], "mime": e[1], "ozet": e[2]}
            for e in con.execute(
                "SELECT ad, mime, ozet FROM ek WHERE dugum = ? ORDER BY id", (r[0],)
            ).fetchall()
        ]

    alt_sayisi = con.execute(
        "SELECT COUNT(*) FROM kenar WHERE ebeveyn = ? AND tur = 'alt'", (r[0],)
    ).fetchone()[0]

    # --- metin ---
    bas = [f"# [{r[0]}] {_kisalt(r[2], BASLIK_SINIR)}"]
    meta = []
    if len(yol_l) > 1:
        meta.append(_t("yol: ", "path: ") + _yol_metni(yol_l[:-1]))
    for ad, deger in ((_t("tür", "type"), r[5]), (_t("durum", "status"), r[6]),
                      (_t("tarih", "date"), r[8])):
        if _tek_satir(deger):
            meta.append(f"{ad}: {_kisalt(deger, 40)}")
    if alt_sayisi:
        meta.append(_cocuk_sayisi(alt_sayisi))
    if giz == _OZEL:
        meta.append(_isaret_metin(_OZEL))
    if meta:
        bas.append(" · ".join(meta))
    if sir:
        bas.append(_t(f"{GIZLI_ISARET} ayrıntı, olgu ve ekler gösterilmez.",
                      f"{GIZLI_ISARET_EN} details, facts and files hidden."))
    else:
        oz = _kisalt(r[3], DUGUM_OZET_SINIR)
        if oz:
            bas.append(_t("Özet: ", "Summary: ") + oz)

    geri: list[tuple[str, str]] = []
    if olgular:
        baslik = _t(f"## Olgular ({len(olgular)}/{olgu_toplam} aktif)",
                    f"## Facts ({len(olgular)}/{olgu_toplam} active)")
        geri.append((baslik, _BASLIK))
        for o in olgular:
            parca = []
            t = _yerel_gun(o["tarih"])
            if t:
                parca.append(t)
            kt = o["kaynak_tur"]
            parca.append(_t(kt, KAYNAKSIZ_EN) if kt == KAYNAKSIZ else kt)
            parca.append(_kisalt(o["metin"], OLGU_METIN_SINIR))
            geri.append(("- " + " · ".join(parca), _OGE))
    if ebeveynler:
        geri.append((_t("## Ebeveynler", "## Parents"), _BASLIK))
        for e in ebeveynler:
            b = _t(" (birincil)", " (primary)") if e["birincil"] else ""
            geri.append((f"- [{e['id']}] {_kisalt(e['baslik'], BASLIK_SINIR)}{b}", _OGE))
    if ilgililer:
        geri.append((_t("## İlgili", "## Related"), _BASLIK))
        for i in ilgililer:
            geri.append((f"- [{i['id']}] {_kisalt(i['baslik'], BASLIK_SINIR)}", _OGE))
    if ekler:
        geri.append((_t("## Ekler", "## Files"), _BASLIK))
        for e in ekler:
            s = f"- {_kisalt(e['ad'], 80)}"
            if _tek_satir(e["mime"]):
                s += f" ({_kisalt(e['mime'], 40)})"
            oz = _kisalt(e["ozet"], EK_OZET_SINIR)
            if oz:
                s += " — " + oz
            geri.append((s, _OGE))

    ayr: list[tuple[str, str]] = []
    if not sir and r[4] and str(r[4]).strip():
        satirlar = [s.rstrip() for s in str(r[4]).splitlines() if s.strip()]
        metin_ayr = "\n".join(satirlar)
        bas_uz = len("\n".join(bas))
        geri_uz = sum(len(s) + 1 for s, _ in geri)
        baslik_ayr = _t("## Ayrıntı", "## Details")
        kesildi = _t("… (ayrıntının +{n} karakteri kesildi)", "… (+{n} chars of details cut)")
        toplam_uz = bas_uz + 1 + len(baslik_ayr) + 1 + len(metin_ayr) + geri_uz
        if toplam_uz > butce:
            oda = butce - bas_uz - len(baslik_ayr) - 2
            tavan = max(oda - geri_uz, int(oda * 0.6))
            if len(metin_ayr) > tavan:
                isaret_tahmin = len(kesildi.format(n=len(metin_ayr)))
                kes = max(tavan - isaret_tahmin - 1, 0)
                parca = metin_ayr[:kes]
                bosluk = max(parca.rfind(" "), parca.rfind("\n"))
                if bosluk >= int(kes * 0.8):
                    parca = parca[:bosluk]
                parca = parca.rstrip()
                kalan = len(metin_ayr) - len(parca)
                satirlar = (parca.split("\n") if parca else []) + [
                    kesildi.format(n=kalan)
                ]
                ayr = [(baslik_ayr, _BASLIK)] + [(s, _OGE) for s in satirlar[:-1]]
                ayr.append((satirlar[-1], _NOT))
        if not ayr:
            ayr = [(baslik_ayr, _BASLIK)] + [(s, _OGE) for s in satirlar]

    return {
        "dugum": dugum,
        "olgular": olgular,
        "ebeveynler": ebeveynler,
        "ilgililer": ilgililer,
        "ekler": ekler,
        "metin": _derle(bas, ayr + geri, butce),
    }
