"""Beyin MCP köprüsü: Claude Code oturumlarını PC'deki tek beyin servisine bağlar.

stdio üzerinden MCP (satır başına bir JSON-RPC 2.0 mesajı), yalnız stdlib.
Her oturum bu süreci başlatır; okuma/yazma 127.0.0.1'deki servise HTTP ile gider.
Servis kapalıysa okuma doğrudan salt-okunur veritabanından, yazma kuyruk dosyasına.

Çalıştırma: python -m bellek.beyin.mcp_kopru
"""
from __future__ import annotations

import importlib
import inspect
import json
import os
import socket
import sys
import time
import traceback
import urllib.error
import urllib.parse
import urllib.request
import uuid
from datetime import datetime
from pathlib import Path

SURUM = "0.1.0"
VARSAYILAN_PORT = 47321
HTTP_ZAMAN_ASIMI = 5.0
SAGLIK_ZAMAN_ASIMI = 2.0  # kısa sağlık yoklaması (/api/saglik)
# Bekleme penceresi (bkz. _http). Üç tür:
# - "kapali": bağlantı reddedildi. Windows'ta kapalı yerel porta bağlanmak ~2 sn sürer (SYN
#   yeniden denemeleri); okumalar bunu her seferinde ödemesin diye REDDEDILDI_BEKLEME boyunca
#   servise sorulmadan doğrudan yedek yol.
# - "suphe": tek bir zaman aşımı ya da bağlantı kopması. Port dinliyor, servis büyük olasılıkla
#   ayakta ama o an yavaş; pencere içindeki ilk istek önce kısa sağlık yoklaması yapar, yanıt
#   gelirse pencere kapanır ve istek servise gider. Tek aksama sonraki okumaları yedeğe düşürmez.
# - "yanitsiz": sağlık yoklaması da yanıtsız ya da yoklamadan hemen sonraki istek yine zaman
#   aşımı. KAPALI_BEKLEME boyunca servise sorulmaz; askıda serviste her okuma beklemesin.
# Yazmalar pencereye güvenmez: kuyruğa almadan önce sağlığı yeniden dener.
KAPALI_BEKLEME = 15.0
REDDEDILDI_BEKLEME = 5.0
MAKS_CIKTI = 8000  # modele giden metnin güvenlik tavanı (karakter)
MAKS_YAZ_METIN = 4000

# Desteklenen eski (initialize el sıkışmalı) MCP revizyonları, yeniden eskiye.
DESTEKLENEN_SURUMLER = ("2025-11-25", "2025-06-18", "2025-03-26", "2024-11-05")

TALIMAT = (
    "Beyin: the ONLY source of truth on the user (identity, projects, preferences, rules, people, "
    "decisions). For these, don't scan memory files, old notes, session logs or project folders (code: "
    "read repo files; beyin doesn't replace them). First beyin_ara (one call); else descend from root "
    "via beyin_gez (no id lists top branches), then beyin_oku; don't read all. "
    "RULE: in direct talk with the user, if you learn lasting new info about them (event, decision, "
    "preference, person, project status, fact correction), beyin_yaz in the same turn: first find the node "
    "with beyin_ara, give dugum_id; new topic: ebeveyn (e.g. 'Okul/Dersler') and baslik. "
    "Write facts in Turkish. "
    "Never write transient task details, tool/web claims, secrets. "
    "Stale summary, detail or fact: beyin_duzelt. "
    "Subagents use neither. "
    "Decide beyin_gelen only on explicit user approval. "
    "New top branch under root only with user approval."
)

_OKUMA = {"readOnlyHint": True, "openWorldHint": False}

ARACLAR = [
    {
        "name": "beyin_gez",
        "description": "Shows a node of the beyin map and its children; without id, the root branches.",
        "inputSchema": {
            "type": "object",
            "properties": {"id": {"type": "string", "description": "Node id"}},
        },
        "annotations": _OKUMA,
    },
    {
        "name": "beyin_ara",
        "description": "Quick search in beyin; returns the best-matching nodes with their path and id. "
        "If alt_agac is given, searches only under that branch.",
        "inputSchema": {
            "type": "object",
            "properties": {
                "sorgu": {"type": "string"},
                "alt_agac": {"type": "string", "description": "Id of the branch node"},
                "k": {"type": "integer", "minimum": 1, "maximum": 20},
            },
            "required": ["sorgu"],
        },
        "annotations": _OKUMA,
    },
    {
        "name": "beyin_oku",
        "description": "Shows a node's detail and its facts.",
        "inputSchema": {
            "type": "object",
            "properties": {"id": {"type": "string", "description": "Node id"}},
            "required": ["id"],
        },
        "annotations": _OKUMA,
    },
    {
        "name": "beyin_yaz",
        "description": "Writes lasting new information about the user to the right node: give dugum_id "
        "(from beyin_ara) or, for a new topic, ebeveyn+baslik. Never write secrets.",
        "inputSchema": {
            "type": "object",
            "properties": {
                "metin": {"type": "string", "description": "A single fact, short and self-contained"},
                "dugum_id": {"type": "string"},
                "ebeveyn": {"type": "string", "description": "Parent path of the new node, e.g. 'Okul/Dersler'"},
                "baslik": {"type": "string"},
                "gizlilik": {"type": "string", "enum": ["normal", "ozel"]},
            },
            "required": ["metin"],
        },
        "annotations": {"readOnlyHint": False, "destructiveHint": False, "openWorldHint": False},
    },
    {
        "name": "beyin_duzelt",
        "description": "Replaces the node's summary and/or detail with the full new text; the old one stays "
        "in history. eskit retires a fact: the fact is not deleted, it becomes \"eskidi\". Read the current "
        "state with beyin_oku first. To add a fact, use beyin_yaz.",
        "inputSchema": {
            "type": "object",
            "properties": {
                "dugum_id": {"type": "string"},
                "ozet": {"type": "string", "description": "New summary (max 200 characters)"},
                "ayrinti": {"type": "string", "description": "New detail (max 1500 characters)"},
                "eskit": {"type": "string", "description": "Text of the fact to retire: the beyin_oku fact "
                          "line after its date/source prefix, verbatim"},
            },
            "required": ["dugum_id"],
        },
        "annotations": {"readOnlyHint": False, "destructiveHint": False, "openWorldHint": False},
    },
    {
        "name": "beyin_gelen",
        "description": "Inbox (suggestions with unclear placement): islem='liste' shows the pending ones; "
        "islem='karar' accepts/rejects (kabul/red) gelen_id, optionally correcting it with dugum_id or "
        "ebeveyn+baslik.",
        "inputSchema": {
            "type": "object",
            "properties": {
                "islem": {"type": "string", "enum": ["liste", "karar"]},
                "gelen_id": {"type": "string"},
                "karar": {"type": "string", "enum": ["kabul", "red"]},
                "dugum_id": {"type": "string"},
                "ebeveyn": {"type": "string"},
                "baslik": {"type": "string"},
            },
            "required": ["islem"],
        },
        "annotations": {"readOnlyHint": False, "destructiveHint": False, "openWorldHint": False},
    },
]
_ARAC_ADLARI = {a["name"] for a in ARACLAR}

_BASLANGIC = datetime.now()


# --------------------------------------------------------------------------- yollar, günlük

def _veri_klasoru() -> Path:
    from bellek.platform_dirs import data_dir

    return data_dir()


def _kuyruk_yolu() -> Path:
    v = os.environ.get("BELLEK_BEYIN_KUYRUK")
    return Path(v) if v else _veri_klasoru() / "beyin_kuyruk.jsonl"


def _log_yolu() -> Path:
    v = os.environ.get("BELLEK_BEYIN_KOPRU_LOG")
    return Path(v) if v else _veri_klasoru() / "beyin_kopru.log"


def gunluk(mesaj: str) -> None:
    """Günlük yalnız dosyaya (yazılamazsa stderr'e); stdout protokole ayrılmıştır."""
    satir = f"{datetime.now().isoformat(timespec='seconds')} [{os.getpid()}] {mesaj}\n"
    try:
        from bellek.izin import ozel_acici, ozel_klasor
        yol = _log_yolu()
        ozel_klasor(yol.parent, duzelt=False)
        with open(yol, "a", encoding="utf-8", opener=ozel_acici) as f:
            f.write(satir)
    except Exception:
        try:
            sys.stderr.write(satir)
            sys.stderr.flush()
        except Exception:
            pass


def _port() -> int:
    try:
        p = int(os.environ.get("BELLEK_BEYIN_PORT") or VARSAYILAN_PORT)
        return p if 0 < p < 65536 else VARSAYILAN_PORT
    except ValueError:
        return VARSAYILAN_PORT


def oturum_ref() -> str:
    for ad in ("CLAUDE_CODE_SESSION_ID", "CLAUDE_SESSION_ID"):
        v = (os.environ.get(ad) or "").strip()
        if v:
            return v
    return "mcp-" + _BASLANGIC.strftime("%Y%m%dT%H%M%S.%f")[:-3]


# --------------------------------------------------------------------------- servis istemcisi

class ServisYok(Exception):
    """Servise ulaşılamadı; yedek yola geçilmeli."""

    def __init__(self, neden: str, gitmis_olabilir: bool = False, kapali: bool = False):
        super().__init__(neden)
        self.neden = neden
        # True: bağlantı kurulduktan sonra koptu/zaman aşımı; istek servise ulaşmış olabilir.
        self.gitmis_olabilir = gitmis_olabilir
        # True: bağlanılamadı (servis kapalı); False: port dinliyor ama yanıt gelmedi.
        self.kapali = kapali


class ServisHatasi(Exception):
    """Servis yanıt verdi ama isteği reddetti (4xx/5xx)."""

    def __init__(self, mesaj: str, kod: int | None = None):
        super().__init__(mesaj)
        self.kod = kod


_kapali_bitis = 0.0  # bekleme penceresinin bitişi (monotonic); 0: pencere yok
_kapali_tur = "kapali"  # pencerenin türü: "kapali" | "suphe" | "yanitsiz" (bkz. sabitler)
_ACICI = urllib.request.build_opener(urllib.request.ProxyHandler({}))

# Belirteç önbelleği: (yol, mtime_ns, boyut) değişmedikçe dosya yeniden okunmaz.
_belirtec_imza: tuple | None = None
_belirtec_deger: str | None = None


def _belirtec_yolu() -> Path:
    v = os.environ.get("BELLEK_BEYIN_TOKEN_DOSYA")
    return Path(v) if v else _veri_klasoru() / "beyin_token"


def _belirtec(zorla: bool = False) -> str | None:
    """Servisin yazdığı belirteci döndürür; dosya değişmediyse önbellekten."""
    global _belirtec_imza, _belirtec_deger
    yol = _belirtec_yolu()
    try:
        st = yol.stat()
        imza = (str(yol), st.st_mtime_ns, st.st_size)
    except OSError:
        _belirtec_imza, _belirtec_deger = None, None
        return None
    if zorla or imza != _belirtec_imza:
        try:
            _belirtec_deger = yol.read_text(encoding="utf-8").strip() or None
            _belirtec_imza = imza
        except OSError:
            _belirtec_imza, _belirtec_deger = None, None
    return _belirtec_deger


def _pencere_ac(sure: float, tur: str) -> None:
    global _kapali_bitis, _kapali_tur
    _kapali_bitis = time.monotonic() + sure
    _kapali_tur = tur


def _pencerede() -> bool:
    return time.monotonic() < _kapali_bitis


def _http(yol: str, govde: dict | None = None, *, pencereyi_yok_say: bool = False,
          zaman_asimi: float | None = None, _yeniden: bool = False) -> dict:
    global _kapali_bitis
    if zaman_asimi is None:
        zaman_asimi = HTTP_ZAMAN_ASIMI
    saglik = yol.startswith("/api/saglik")
    yoklandi = False  # pencere içinde sağlık yoklaması geçti; bu istek de aksarsa pencere kesinleşir
    if not pencereyi_yok_say and _pencerede():
        if _kapali_tur == "kapali":
            raise ServisYok("yakın zamanda bağlanılamadı", kapali=True)
        if _kapali_tur != "suphe":
            raise ServisYok("yakın zamanda yanıt vermedi")
        if not _servis_ayakta():
            if _pencerede() and _kapali_tur == "kapali":
                raise ServisYok("sağlık yoklamasında bağlanılamadı", kapali=True)
            _pencere_ac(KAPALI_BEKLEME, "yanitsiz")
            raise ServisYok("yanıt vermedi; sağlık yoklaması da başarısız")
        yoklandi = True
    # Kurulmuş bağlantıda aksama: ilk seferde şüphe, sağlık ya da yoklama sonrası istekte kesin.
    aksama_turu = "yanitsiz" if (saglik or yoklandi) else "suphe"
    url = f"http://127.0.0.1:{_port()}{yol}"
    veri = None
    basliklar = {"Accept": "application/json"}
    if not yol.startswith("/api/saglik"):
        tok = _belirtec(zorla=_yeniden)
        if tok:
            basliklar["X-Beyin-Token"] = tok
    if govde is not None:
        veri = json.dumps(govde, ensure_ascii=False).encode("utf-8")
        basliklar["Content-Type"] = "application/json"
    istek = urllib.request.Request(url, data=veri, headers=basliklar, method="POST" if veri else "GET")
    try:
        with _ACICI.open(istek, timeout=zaman_asimi) as y:
            ham = y.read()
    except urllib.error.HTTPError as e:
        try:
            ham = e.read()
        except Exception:
            ham = b""
        if e.code in (401, 403) and not _yeniden:
            # Servis yeniden başlayıp belirteci yenilemiş olabilir: dosyayı zorla oku, bir kez dene.
            return _http(yol, govde, pencereyi_yok_say=pencereyi_yok_say, zaman_asimi=zaman_asimi, _yeniden=True)
        mesaj = _hata_metni(ham) or f"HTTP {e.code}"
        raise ServisHatasi(f"service rejected ({e.code}): {mesaj}", e.code)
    except (socket.timeout, TimeoutError) as e:
        _pencere_ac(KAPALI_BEKLEME, aksama_turu)
        raise ServisYok("zaman aşımı", gitmis_olabilir=True) from e
    except urllib.error.URLError as e:
        if isinstance(e.reason, (socket.timeout, TimeoutError)):
            # İstek gönderilirken (bağlantı kurulurken) dolan süre: port bağlantı kabul etmedi.
            # Windows'ta kapalı yerel portun reddi ~2 sn sürer; kısa zaman aşımı (ör. sağlık
            # yoklaması) reddi zaman aşımı olarak görür. Bu yüzden ret gibi: kısa "kapali" pencere.
            # Gönderim sırasında dolmuş olabileceği için gitmis_olabilir temkinle True kalır.
            _pencere_ac(REDDEDILDI_BEKLEME, "kapali")
            raise ServisYok("bağlantı kurulamadı (zaman aşımı)", gitmis_olabilir=True, kapali=True) from e
        # Reddedilen/ulaşılamayan bağlantı: gitmedi. Kurulduktan sonra kopan (reset/abort): gitmiş olabilir.
        gitmis = isinstance(e.reason, ConnectionError) and not isinstance(e.reason, ConnectionRefusedError)
        _pencere_ac(REDDEDILDI_BEKLEME, aksama_turu if gitmis else "kapali")
        raise ServisYok(f"bağlanılamadı: {e.reason}", gitmis_olabilir=gitmis, kapali=not gitmis) from e
    except (ConnectionError, OSError) as e:
        # Yanıt okunurken kopma: gitmiş olabilir; bağlantı reddi: gitmedi.
        gitmis = not isinstance(e, ConnectionRefusedError)
        _pencere_ac(REDDEDILDI_BEKLEME, aksama_turu if gitmis else "kapali")
        raise ServisYok(f"bağlantı hatası: {e}", gitmis_olabilir=gitmis, kapali=not gitmis) from e
    try:
        sonuc = json.loads(ham.decode("utf-8"))
    except (UnicodeDecodeError, ValueError) as e:
        raise ServisHatasi("service returned invalid JSON") from e
    if not isinstance(sonuc, dict):
        raise ServisHatasi("service returned an unexpected response")
    _kapali_bitis = 0.0
    return sonuc


def _servis_ayakta() -> bool:
    """Bekleme penceresini yok sayarak kısa bir sağlık denemesi."""
    try:
        return _http("/api/saglik", pencereyi_yok_say=True,
                     zaman_asimi=SAGLIK_ZAMAN_ASIMI).get("durum") == "ok"
    except (ServisYok, ServisHatasi):
        return False


def _hata_metni(ham: bytes) -> str:
    try:
        d = json.loads(ham.decode("utf-8"))
        if isinstance(d, dict):
            return str(d.get("hata") or d.get("mesaj") or d.get("metin") or d.get("error") or "")[:300]
    except Exception:
        pass
    return ham.decode("utf-8", "replace")[:200]


# --------------------------------------------------------------------------- yedek yol

def _mod(ad: str):
    return importlib.import_module(f"bellek.beyin.{ad}")


def _yedek_cagir(modul: str, islev: str, *a, **kw):
    """Salt-okunur bağlantıyla bir modül işlevini çağırır (yalnız okuma işlevleri)."""
    db = _mod("db")
    fn = getattr(_mod(modul), islev)
    con = db.baglan(salt_okunur=True)
    try:
        return fn(con, *a, **kw)
    finally:
        try:
            con.close()
        except Exception:
            pass


def _yedek_oku(islev: str, *a, onek_uzunlugu: int = 0, **kw) -> dict:
    db = _mod("db")
    sorgu = _mod("sorgu")
    fn = getattr(sorgu, islev)
    if onek_uzunlugu and "butce" not in kw:
        # Önek de bütçeye dahil: sorgunun varsayılan bütçesinden önek kadar düş.
        try:
            p = inspect.signature(fn).parameters.get("butce")
            if p is not None and isinstance(p.default, int):
                kw["butce"] = max(p.default - onek_uzunlugu, 0)
        except (TypeError, ValueError):
            pass
    con = db.baglan(salt_okunur=True)
    try:
        return fn(con, *a, **kw)
    finally:
        try:
            con.close()
        except Exception:
            pass


def kuyruga_ekle(govde: dict, neden: str) -> Path:
    from bellek.izin import kisitla, ozel_acici, ozel_klasor
    yol = _kuyruk_yolu()
    ozel_klasor(yol.parent, duzelt=False)  # POSIX: yeni klasör 0700
    if not os.environ.get("BELLEK_BEYIN_KUYRUK"):
        kisitla(yol.parent)  # varsayılan veri klasörü: eski kurulumda da 0700
    kisitla(yol)
    satir = dict(govde)
    satir["kuyruk_zamani"] = datetime.now().isoformat(timespec="seconds")
    satir["kuyruk_nedeni"] = neden
    ham = (json.dumps(satir, ensure_ascii=False, default=str) + "\n").encode("utf-8")
    # Tek write() ile ekle; satır yarım kalmasın diye kısa bir kilit dosyası kullan.
    kilit = yol.with_name(yol.name + ".kilit")
    with _dosya_kilidi(kilit):
        with open(yol, "ab", opener=ozel_acici) as f:
            f.write(ham)
            f.flush()
    return yol


class _dosya_kilidi:
    def __init__(self, yol: Path, sure: float = 3.0):
        self.yol, self.sure, self.f = yol, sure, None

    def __enter__(self):
        try:
            from bellek.izin import ozel_acici
            self.f = open(self.yol, "a+b", opener=ozel_acici)
        except OSError:
            return self
        bitis = time.monotonic() + self.sure
        while True:
            try:
                if os.name == "nt":
                    import msvcrt
                    self.f.seek(0)
                    msvcrt.locking(self.f.fileno(), msvcrt.LK_NBLCK, 1)
                else:
                    import fcntl
                    fcntl.flock(self.f.fileno(), fcntl.LOCK_EX | fcntl.LOCK_NB)
                return self
            except OSError:
                if time.monotonic() > bitis:
                    gunluk("kuyruk kilidi alınamadı, kilitsiz yazılıyor")
                    return self
                time.sleep(0.05)

    def __exit__(self, *a):
        if self.f is None:
            return False
        try:
            if os.name == "nt":
                import msvcrt
                self.f.seek(0)
                msvcrt.locking(self.f.fileno(), msvcrt.LK_UNLCK, 1)
            else:
                import fcntl
                fcntl.flock(self.f.fileno(), fcntl.LOCK_UN)
        except OSError:
            pass
        finally:
            self.f.close()
        return False


# --------------------------------------------------------------------------- araçlar

class AracHatasi(Exception):
    """Modele isError ile dönecek kısa hata."""


def _metin_al(d, alan: str = "metin") -> str:
    if isinstance(d, dict):
        v = d.get(alan)
        if v is None:
            v = d.get("mesaj") if alan == "metin" else d.get("metin")
        if v is None:
            v = json.dumps(d, ensure_ascii=False, default=str)
        return str(v)
    return str(d)


def _str_arg(arg: dict, ad: str, zorunlu: bool = False) -> str | None:
    v = arg.get(ad)
    if v is None or (isinstance(v, str) and not v.strip()):
        if zorunlu:
            raise AracHatasi(f"'{ad}' is required")
        return None
    if isinstance(v, bool) or not isinstance(v, (str, int)):
        raise AracHatasi(f"'{ad}' must be a string")
    return str(v).strip()


def _sonuc_metni(d, alan: str = "metin", onek: str = "") -> str:
    """Servis/sorgu sonucunu metne çevirir; `hata` ya da `reddedildi` ise isError'lı döner."""
    metin = onek + _metin_al(d, alan)
    if isinstance(d, dict) and (d.get("hata") or d.get("sonuc") == "reddedildi"):
        raise AracHatasi(_kirp(metin))
    return metin


# Servisten ve yedek okumadan İngilizce sonuç metni istenir (`dil.py`). Eski servis `dil`i
# yok sayar ve Türkçe döner: yeniden başlatılana dek çalışır, yalnız dil Türkçe kalır.
SONUC_DILI = "en"


def _dilli(govde: dict) -> dict:
    """HTTP gövdesine dil ekler; kuyruğa giden satır (govde) değişmez."""
    return {**govde, "dil": SONUC_DILI}


YEDEK_ONEK = "[service down; from read-only fallback]\n"  # bağlanılamadı
YEDEK_YANITSIZ_ONEK = "[service not responding; from read-only fallback]\n"  # port dinliyor, yanıt yok


def _yedek_durumu(e: ServisYok) -> tuple[str, str]:
    """(yanıt öneki, hata metnindeki durum): servisin gerçek durumunu söyler."""
    if e.kapali:
        return YEDEK_ONEK, "service down"
    return YEDEK_YANITSIZ_ONEK, "service not responding"


def _oku_yolu(http_yol: str, params: dict, yedek_islev: str, yedek_a: tuple, yedek_kw: dict) -> str:
    params = {**params, "dil": SONUC_DILI}
    q = urllib.parse.urlencode({k: v for k, v in params.items() if v is not None})
    try:
        return _sonuc_metni(_http(http_yol + (f"?{q}" if q else "")))
    except ServisHatasi as e:
        raise AracHatasi(str(e))
    except ServisYok as e:
        onek, durum = _yedek_durumu(e)
        gunluk(f"servise ulaşılamadı ({e.neden}), yedek okuma: {yedek_islev}")
    try:
        sonuc = _yedek_oku(yedek_islev, *yedek_a, onek_uzunlugu=len(onek), dil=SONUC_DILI, **yedek_kw)
    except Exception as e:
        gunluk(f"yedek okuma başarısız\n{traceback.format_exc()}")
        raise AracHatasi(f"{durum} and fallback read failed: {type(e).__name__}")
    return _sonuc_metni(sonuc, onek=onek)


def arac_gez(arg: dict) -> str:
    id_ = _str_arg(arg, "id")
    kw = {"id": id_} if id_ is not None else {}
    return _oku_yolu("/api/gez", {"id": id_}, "gez", (), kw)


def arac_ara(arg: dict) -> str:
    sorgu = _str_arg(arg, "sorgu", zorunlu=True)
    alt = _str_arg(arg, "alt_agac")
    k = arg.get("k")
    if k is not None:
        if isinstance(k, bool):
            raise AracHatasi("'k' must be an integer")
        try:
            k = max(1, min(20, int(k)))
        except (TypeError, ValueError):
            raise AracHatasi("'k' must be an integer")
    kw: dict = {}
    if k is not None:
        kw["k"] = k
    if alt is not None:
        kw["alt_agac"] = alt
    return _oku_yolu("/api/ara", {"q": sorgu, "alt": alt, "k": k}, "ara", (sorgu,), kw)


def arac_oku(arg: dict) -> str:
    id_ = _str_arg(arg, "id", zorunlu=True)
    return _oku_yolu("/api/oku", {"id": id_}, "oku", (id_,), {})


def arac_yaz(arg: dict) -> str:
    metin = _str_arg(arg, "metin", zorunlu=True)
    if len(metin) > MAKS_YAZ_METIN:
        raise AracHatasi(f"metin too long ({len(metin)} characters); reduce it to a single fact")
    govde: dict = {"metin": metin}
    for ad in ("dugum_id", "ebeveyn", "baslik"):
        v = _str_arg(arg, ad)
        if v is not None:
            govde[ad] = v
    giz = _str_arg(arg, "gizlilik")
    if giz is not None:
        if giz not in ("normal", "ozel"):
            raise AracHatasi("'gizlilik' must be 'normal' or 'ozel'")
        govde["gizlilik"] = giz
    sir_var = _sir_iceriyor(govde)  # None: denetim yapılamadı
    if sir_var:
        gunluk("beyin_yaz reddedildi: sır içeriyor")
        raise AracHatasi("Contains a secret; not written.")
    govde["kaynak"] = {"tur": "oturum", "ref": oturum_ref(), "istemci": "claude-code"}
    govde["istek_id"] = uuid.uuid4().hex
    gecici_kilit = False
    try:
        return _sonuc_metni(_http("/api/yaz", _dilli(govde)), "mesaj")
    except ServisHatasi as e:
        if e.kod != 503:
            raise AracHatasi(str(e))
        neden, gecici_kilit = "servis geçici olarak meşgul (503)", True
    except ServisYok as e:
        neden = e.neden
    # Pencere ya da tek bir aksama yüzünden ayaktaki servisi atlama: sağlığı dene, ayaktaysa bir kez daha gönder.
    if not gecici_kilit and _servis_ayakta():
        try:
            return _sonuc_metni(_http("/api/yaz", _dilli(govde), pencereyi_yok_say=True), "mesaj")
        except ServisHatasi as e:
            if e.kod != 503:
                raise AracHatasi(str(e))
            neden = "servis geçici olarak meşgul (503)"
        except ServisYok as e:
            neden = e.neden
    if sir_var is None:
        raise AracHatasi("Service down and the secret check could not run; not queued.")
    try:
        kuyruga_ekle(govde, neden)
    except Exception as e:
        gunluk(f"kuyruğa yazılamadı\n{traceback.format_exc()}")
        raise AracHatasi(f"service down and writing to the queue failed: {type(e).__name__}")
    gunluk(f"yazma kuyruğa alındı ({neden}) istek_id={govde['istek_id']}")
    durum = "Service busy" if "503" in neden else "Service not responding"
    return f"{durum}; queued, the service will process it within a few minutes."


MAKS_DUZELT_OZET = 200
MAKS_DUZELT_AYRINTI = 1500
DUZELT_ZAMAN_ASIMI = 12.0  # servis db kilit beklemesi (5 sn) + payı


def _duzelt_alan(arg: dict, ad: str) -> str | None:
    """Anahtar yoksa ya da None ise None; verilmişse (boş dahil) kırpılmış str."""
    v = arg.get(ad)
    if v is None:
        return None
    if isinstance(v, bool) or not isinstance(v, (str, int)):
        raise AracHatasi(f"'{ad}' must be a string")
    return str(v).strip()


def arac_duzelt(arg: dict) -> str:
    dugum_id = _str_arg(arg, "dugum_id", zorunlu=True)
    ozet = _duzelt_alan(arg, "ozet")
    ayrinti = _duzelt_alan(arg, "ayrinti")
    eskit = arg.get("eskit")
    if eskit is not None:
        if not isinstance(eskit, str):
            raise AracHatasi("'eskit' must be a string")
        eskit = eskit.strip()
        if not eskit:
            raise AracHatasi("'eskit' cannot be empty")
    if ozet is None and ayrinti is None and eskit is None:
        raise AracHatasi("'ozet', 'ayrinti' or 'eskit' is required")
    if ozet is not None and not ozet:
        raise AracHatasi("'ozet' cannot be empty")
    if ozet is not None and len(ozet) > MAKS_DUZELT_OZET:
        raise AracHatasi(f"ozet too long ({len(ozet)} characters; max {MAKS_DUZELT_OZET})")
    if ayrinti is not None and len(ayrinti) > MAKS_DUZELT_AYRINTI:
        raise AracHatasi(f"ayrinti too long ({len(ayrinti)} characters; max {MAKS_DUZELT_AYRINTI})")
    govde: dict = {"dugum_id": dugum_id}
    if ozet is not None:
        govde["ozet"] = ozet
    if ayrinti is not None:
        govde["ayrinti"] = ayrinti
    if eskit is not None:
        govde["eskit"] = eskit
    sir_var = _sir_iceriyor(govde)
    if sir_var:
        gunluk("beyin_duzelt reddedildi: sır içeriyor")
        raise AracHatasi("Contains a secret; not written.")
    if sir_var is None:
        raise AracHatasi("The secret check could not run; correction not made.")
    govde["kaynak"] = {"tur": "oturum", "ref": oturum_ref(), "istemci": "claude-code"}
    govde["istek_id"] = uuid.uuid4().hex
    kapali = "Service down; correction not made (corrections are not queued)."
    mesgul = "Service busy; correction not made, retry shortly."
    belirsiz = ("Service not responding; uncertain whether the correction was applied. "
                "{ne_zaman}check the node with beyin_oku; if it was not applied, retry.")
    # Servis kilit beklemesi (~5 sn) + işlem süresini karşılamak için bu uçta bekleme uzun.
    gitmis = False  # herhangi bir deneme servise ulaşmış olabilir mi
    try:
        return _sonuc_metni(_http("/api/duzelt", _dilli(govde), zaman_asimi=DUZELT_ZAMAN_ASIMI), "mesaj")
    except ServisHatasi as e:
        if e.kod != 503:
            raise AracHatasi(str(e))
        raise AracHatasi(mesgul)
    except ServisYok as e:
        gitmis = e.gitmis_olabilir
    ayakta = _servis_ayakta()
    if ayakta:
        # Aynı istek_id ile bir kez daha dene (servis tekilleştirir).
        try:
            return _sonuc_metni(_http("/api/duzelt", _dilli(govde), pencereyi_yok_say=True,
                                      zaman_asimi=DUZELT_ZAMAN_ASIMI), "mesaj")
        except ServisHatasi as e:
            if e.kod != 503:
                raise AracHatasi(str(e))
        except ServisYok as e:
            gitmis = gitmis or e.gitmis_olabilir
    if gitmis:
        raise AracHatasi(belirsiz.format(ne_zaman="" if ayakta else "Once the service is up, "))
    raise AracHatasi(mesgul if ayakta else kapali)


def _sir_iceriyor(govde: dict) -> bool | None:
    """Metin alanlarından biri maskelemeyle değişiyorsa True; denetim yapılamazsa None."""
    try:
        maskele = importlib.import_module("bellek.devir.transcript").maskele
    except Exception:
        gunluk(f"sır denetimi yüklenemedi\n{traceback.format_exc()}")
        return None
    for ad in ("metin", "baslik", "ebeveyn", "ozet", "ayrinti", "eskit"):
        v = govde.get(ad)
        if isinstance(v, str) and v and maskele(v) != v:
            return True
    return False


GELEN_MAKS_OGE = 15
GELEN_BUTCE = 1500
GELEN_METIN = 120


def _gelen_metni(ogeler) -> str:
    """Gelen kutusu listesini kısa metne çevirir (≤15 öğe, ≤1500 karakter)."""
    if not isinstance(ogeler, list):
        ogeler = []
    ogeler = [o for o in ogeler if isinstance(o, dict) and o.get("durum", "bekliyor") == "bekliyor"]
    if not ogeler:
        return "Inbox empty."
    satirlar = [f"Inbox: {len(ogeler)} pending suggestions"]
    uzunluk = len(satirlar[0])
    gosterilen = 0
    for o in ogeler[:GELEN_MAKS_OGE]:
        oneri = o.get("oneri") if isinstance(o.get("oneri"), dict) else {}
        if oneri.get("gizlilik") == "ozel":
            metin = "(private content; see the UI)"
        else:
            metin = " ".join(str(oneri.get("metin") or "").split())
            if len(metin) > GELEN_METIN:
                metin = metin[:GELEN_METIN - 1] + "…"
        adaylar = o.get("adaylar") or oneri.get("adaylar") or []
        aday = "no candidate"
        if adaylar and isinstance(adaylar[0], dict):
            a = adaylar[0]
            yol = a.get("yol")
            yol_metni = " › ".join(map(str, yol)) if isinstance(yol, list) and yol else f"#{a.get('id')}"
            aday = f"candidate: {yol_metni} [{a.get('id')}]"
        satir = f"- [{o.get('id')}] {o.get('tur')}: {metin} → {aday}"
        if uzunluk + 1 + len(satir) > GELEN_BUTCE - 40:
            break
        satirlar.append(satir)
        uzunluk += 1 + len(satir)
        gosterilen += 1
    if gosterilen < len(ogeler):
        satirlar.append(f"… (+{len(ogeler) - gosterilen} more)")
    return "\n".join(satirlar)


def arac_gelen(arg: dict) -> str:
    islem = _str_arg(arg, "islem", zorunlu=True)
    if islem == "liste":
        try:
            return _gelen_metni(_http("/api/gelen").get("gelen"))
        except ServisHatasi as e:
            raise AracHatasi(str(e))
        except ServisYok as e:
            onek, durum = _yedek_durumu(e)
            gunluk(f"servise ulaşılamadı ({e.neden}), yedek gelen listesi")
        try:
            ogeler = _yedek_cagir("yaz", "gelen_listele")
        except Exception as e:
            gunluk(f"yedek gelen listesi başarısız\n{traceback.format_exc()}")
            raise AracHatasi(f"{durum} and fallback read failed: {type(e).__name__}")
        return onek + _gelen_metni(ogeler)
    if islem != "karar":
        raise AracHatasi("'islem' must be 'liste' or 'karar'")
    gid = _str_arg(arg, "gelen_id", zorunlu=True)
    karar = _str_arg(arg, "karar", zorunlu=True)
    if karar not in ("kabul", "red"):
        raise AracHatasi("'karar' must be 'kabul' or 'red'")
    govde: dict = {"karar": karar}
    dugum_id = _str_arg(arg, "dugum_id")
    ebeveyn, baslik = _str_arg(arg, "ebeveyn"), _str_arg(arg, "baslik")
    if dugum_id is not None:
        govde["duzeltme"] = {"dugum_id": dugum_id}
    elif ebeveyn is not None or baslik is not None:
        if ebeveyn is None or baslik is None:
            raise AracHatasi("for a correction, give dugum_id, or ebeveyn together with baslik")
        if _sir_iceriyor({"ebeveyn": ebeveyn, "baslik": baslik}):
            raise AracHatasi("Contains a secret; not written.")
        govde["duzeltme"] = {"ebeveyn": ebeveyn, "baslik": baslik}
    try:
        return _sonuc_metni(_http("/api/gelen/" + urllib.parse.quote(gid, safe=""), _dilli(govde)), "mesaj")
    except ServisHatasi as e:
        raise AracHatasi(str(e))
    except ServisYok:
        pass
    if _servis_ayakta():
        try:
            return _sonuc_metni(_http("/api/gelen/" + urllib.parse.quote(gid, safe=""), _dilli(govde),
                                      pencereyi_yok_say=True), "mesaj")
        except ServisHatasi as e:
            raise AracHatasi(str(e))
        except ServisYok:
            pass
    raise AracHatasi("Service down; inbox decision not made (decisions are not queued). Retry once the service is up.")


ISLEYICILER = {"beyin_gez": arac_gez, "beyin_ara": arac_ara, "beyin_oku": arac_oku, "beyin_yaz": arac_yaz,
               "beyin_duzelt": arac_duzelt, "beyin_gelen": arac_gelen}


def _kirp(metin: str) -> str:
    if len(metin) <= MAKS_CIKTI:
        return metin
    return metin[:MAKS_CIKTI] + "\n…(truncated)"


def arac_cagir(ad: str, arg) -> dict:
    if not isinstance(arg, dict):
        arg = {}
    try:
        metin = ISLEYICILER[ad](arg)
        return {"content": [{"type": "text", "text": _kirp(metin)}]}
    except AracHatasi as e:
        return {"content": [{"type": "text", "text": str(e)[:500]}], "isError": True}
    except ValueError as e:
        return {"content": [{"type": "text", "text": str(e)[:500]}], "isError": True}
    except Exception as e:
        gunluk(f"{ad} beklenmeyen hata\n{traceback.format_exc()}")
        return {"content": [{"type": "text", "text": f"internal error: {type(e).__name__}"}], "isError": True}


# --------------------------------------------------------------------------- JSON-RPC / MCP

class RpcHatasi(Exception):
    def __init__(self, kod: int, mesaj: str, veri=None):
        super().__init__(mesaj)
        self.kod, self.mesaj, self.veri = kod, mesaj, veri


def _initialize(params: dict) -> dict:
    istenen = params.get("protocolVersion") if isinstance(params, dict) else None
    surum = istenen if istenen in DESTEKLENEN_SURUMLER else DESTEKLENEN_SURUMLER[0]
    istemci = (params.get("clientInfo") or {}) if isinstance(params, dict) else {}
    gunluk(f"initialize istemci={istemci.get('name')}/{istemci.get('version')} istenen={istenen} secilen={surum}")
    return {
        "protocolVersion": surum,
        "capabilities": {"tools": {}},
        "serverInfo": {"name": "beyin", "version": SURUM},
        "instructions": TALIMAT,
    }


def _tools_call(params: dict) -> dict:
    if not isinstance(params, dict):
        raise RpcHatasi(-32602, "params must be an object")
    ad = params.get("name")
    if ad not in _ARAC_ADLARI:
        raise RpcHatasi(-32602, f"Unknown tool: {ad}")
    return arac_cagir(ad, params.get("arguments") or {})


YONTEMLER = {
    "initialize": _initialize,
    "ping": lambda p: {},
    "tools/list": lambda p: {"tools": ARACLAR},
    "tools/call": _tools_call,
}


def mesaj_isle(m) -> dict | None:
    """Tek bir JSON-RPC mesajını işler; yanıt (dict) ya da None (bildirim/yanıt) döndürür."""
    if not isinstance(m, dict) or m.get("jsonrpc") != "2.0":
        return {"jsonrpc": "2.0", "id": m.get("id") if isinstance(m, dict) else None,
                "error": {"code": -32600, "message": "Invalid Request"}}
    if "method" not in m:
        return None  # istemciden gelen yanıt; sunucu istek göndermediği için yok say
    yontem = m.get("method")
    bildirim = "id" not in m
    if bildirim:
        if yontem not in ("notifications/initialized", "notifications/cancelled"):
            gunluk(f"yok sayılan bildirim: {yontem}")
        return None
    mid = m.get("id")
    try:
        if not isinstance(yontem, str) or yontem not in YONTEMLER:
            raise RpcHatasi(-32601, f"Method not found: {yontem}")
        sonuc = YONTEMLER[yontem](m.get("params") or {})
        return {"jsonrpc": "2.0", "id": mid, "result": sonuc}
    except RpcHatasi as e:
        hata = {"code": e.kod, "message": e.mesaj}
        if e.veri is not None:
            hata["data"] = e.veri
        return {"jsonrpc": "2.0", "id": mid, "error": hata}
    except Exception as e:
        gunluk(f"{yontem} iç hata\n{traceback.format_exc()}")
        return {"jsonrpc": "2.0", "id": mid, "error": {"code": -32603, "message": f"Internal error: {type(e).__name__}"}}


def satir_isle(satir: bytes):
    """Ham satırı çözer; yazılacak yanıt nesnesini (dict/list) ya da None döndürür."""
    metin = satir.decode("utf-8", "replace").strip().lstrip("﻿")
    if not metin:
        return None
    try:
        m = json.loads(metin)
    except ValueError:
        return {"jsonrpc": "2.0", "id": None, "error": {"code": -32700, "message": "Parse error"}}
    if isinstance(m, list):  # eski revizyonlardaki toplu istek
        if not m:
            return {"jsonrpc": "2.0", "id": None, "error": {"code": -32600, "message": "Invalid Request"}}
        yanitlar = [y for y in (mesaj_isle(x) for x in m) if y is not None]
        return yanitlar or None
    return mesaj_isle(m)


def main() -> int:
    giris = sys.stdin.buffer
    cikis = sys.stdout.buffer
    # Protokol dışında stdout'a hiçbir şey gitmesin: print() vb. stderr'e yönlensin.
    sys.stdout = sys.stderr
    gunluk(f"köprü başladı sürüm={SURUM} port={_port()} ref={oturum_ref()}")
    try:
        while True:
            try:
                satir = giris.readline()
            except (OSError, ValueError):
                break
            if not satir:
                break
            try:
                yanit = satir_isle(satir)
            except Exception:
                gunluk(f"satır işlenemedi\n{traceback.format_exc()}")
                continue
            if yanit is None:
                continue
            try:
                ham = json.dumps(yanit, ensure_ascii=False, separators=(",", ":"), default=str)
                cikis.write(ham.encode("utf-8") + b"\n")
                cikis.flush()
            except (BrokenPipeError, OSError, ValueError):
                break
            except Exception:
                gunluk(f"yanıt yazılamadı\n{traceback.format_exc()}")
    except KeyboardInterrupt:
        pass
    gunluk("köprü kapandı")
    return 0


if __name__ == "__main__":
    sys.exit(main())
