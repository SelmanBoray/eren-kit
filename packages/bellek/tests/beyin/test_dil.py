"""Sonuç metninin dili: model (MCP köprüsü) İngilizce, kullanıcı (CLI, arayüz) Türkçe.

`sorgu.gez/ara/oku` ve `yaz.yaz/duzelt/gelen_karar` `dil` anahtar sözcüğü alır (varsayılan
"tr"). Servis `dil=en`i GET sorgusunda ve POST gövdesinde kabul eder; köprü hep `dil=en`
gönderir, yedek (salt-okunur) yolu da `dil="en"` ile çağırır.

Altın dosyalar: `dil_ornek_tr.json` değişiklikten ÖNCEKİ kodla üretildi (Türkçe çıktı bayt
bayt aynı kalmalı); `dil_ornek_en.json` İngilizce çıktıyı sabitler. Kimlikler yer tutucuyla
değiştirilir (ULID her koşuda farklıdır).
"""

from __future__ import annotations

import json
import re
import sqlite3
import threading
import urllib.parse
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

import pytest

from bellek.beyin import db, sorgu, yaz

VERI = Path(__file__).parent
ALTIN_TR = VERI / "dil_ornek_tr.json"
ALTIN_EN = VERI / "dil_ornek_en.json"
_ULID = re.compile(r"\b[0-9A-HJKMNP-TV-Z]{26}\b")


# --------------------------------------------------------------------- örnek veri


def ornek_db(yol: str) -> dict[str, str]:
    """Sabit tarihli küçük bir graf; her metin dalını (özel, sır, ek, ilgili, eskimiş) kapsar."""
    con = db.baglan(yol)
    with con:
        kok = db.kok_id(con)
        muzik = db.dugum_ekle(con, "Müzik", ozet="müzik zevkleri", ebeveyn=kok, tarih="2026-01-05")
        spor = db.dugum_ekle(con, "Spor", ozet="spor", ebeveyn=kok)
        zey = db.dugum_ekle(con, "Zeybekoloji", ozet="zeybek dansı üzerine",
                            ayrinti="Ege halk dansı.\nHaftada iki ders; salı ve perşembe akşamları.",
                            tur="proje", tarih="2026-10-01", ebeveyn=muzik)
        kid = db.kaynak_ekle(con, "oturum", "oturum-ornek-123", istemci="claude-code")
        db.olgu_ekle(con, zey, "Kullanıcı zeybekoloji dersini sever", kaynak_id=kid,
                     gecerli_bas="2026-11-01")
        db.olgu_ekle(con, zey, "Zeybek kursu salı günleri", gecerli_bas="2026-11-02")
        db.kenar_ekle(con, spor, zey, tur="alt")  # ek (birincil olmayan) ebeveyn
        halay = db.dugum_ekle(con, "Halay", ozet="halk oyunu", durum="bitti", ebeveyn=muzik)
        db.kenar_ekle(con, zey, halay, tur="ilgili")
        con.execute("INSERT INTO ek (id, dugum, ad, mime, ozet) VALUES (?, ?, ?, ?, ?)",
                    (db.yeni_id(), zey, "program.pdf", "application/pdf", "ders programı"))
        notlar = db.dugum_ekle(con, "Notlar", ozet="uzun notlar", ayrinti=_uzun_ayrinti(),
                               ebeveyn=spor)
        ozel = db.dugum_ekle(con, "Sağlık", ozet="özel özet", gizlilik="ozel", ebeveyn=kok)
        db.dugum_ekle(con, "Doktor", ozet="aile hekimi", ebeveyn=ozel)
        sir = db.dugum_ekle(con, "Şifreler", ozet="gizli özet", ayrinti="gizli ayrıntı",
                            gizlilik="sir_icerir", ebeveyn=kok)
    con.close()
    return {"kok": kok, "muzik": muzik, "spor": spor, "zey": zey, "halay": halay,
            "ozel": ozel, "sir": sir, "notlar": notlar}


def _yer_tutucu(metin: str, ad: dict[str, str], sayac: dict[str, str]) -> str:
    def degis(m):
        v = m.group(0)
        if v in ad:
            return f"<{ad[v]}>"
        if v not in sayac:
            sayac[v] = f"<id{len(sayac) + 1}>"
        return sayac[v]

    return _ULID.sub(degis, metin)


def _uzun_ayrinti() -> str:
    return " ".join(f"satır{i} ayrıntı metni" for i in range(50))


def ornekler(yol: str, dil: str | None = None) -> dict[str, str]:
    """Her okuma/yazma dalının görünen metni (metin / mesaj). dil=None: dil verilmez."""
    ids = ornek_db(yol)
    ad = {v: k for k, v in ids.items()}
    sayac: dict[str, str] = {}
    kw = {} if dil is None else {"dil": dil}
    out: dict[str, str] = {}

    def koy(anahtar, sonuc):
        alan = "metin" if "metin" in sonuc and "sonuc" not in sonuc else "mesaj"
        out[anahtar] = _yer_tutucu(str(sonuc[alan]), ad, sayac)

    con = db.baglan(yol, salt_okunur=True)
    try:
        koy("gez_kok", sorgu.gez(con, **kw))
        koy("gez_muzik", sorgu.gez(con, ids["muzik"], **kw))
        koy("gez_spor", sorgu.gez(con, ids["spor"], **kw))
        koy("gez_ozel", sorgu.gez(con, ids["ozel"], **kw))
        koy("gez_sir", sorgu.gez(con, ids["sir"], **kw))
        koy("gez_yok", sorgu.gez(con, "YOKBOYLE", **kw))
        koy("gez_dar_butce", sorgu.gez(con, butce=90, **kw))
        koy("ara", sorgu.ara(con, "zeybek", **kw))
        koy("ara_alt_agac", sorgu.ara(con, "zeybek", alt_agac=ids["muzik"], **kw))
        koy("ara_ozel", sorgu.ara(con, "doktor", **kw))
        koy("ara_sir_baslik", sorgu.ara(con, "şifreler", **kw))
        koy("ara_sonuc_yok", sorgu.ara(con, "kayakçılık", **kw))
        koy("ara_bos", sorgu.ara(con, "  ", **kw))
        koy("ara_alt_agac_yok", sorgu.ara(con, "zeybek", alt_agac="YOKBOYLE", **kw))
        koy("ara_dar_butce", sorgu.ara(con, "halk", k=5, butce=60, **kw))
        koy("oku", sorgu.oku(con, ids["zey"], **kw))
        koy("oku_dar_butce", sorgu.oku(con, ids["zey"], butce=330, **kw))
        koy("oku_ayrinti_kesik", sorgu.oku(con, ids["notlar"], butce=400, **kw))
        koy("oku_muzik", sorgu.oku(con, ids["muzik"], **kw))
        koy("oku_ozel", sorgu.oku(con, ids["ozel"], **kw))
        koy("oku_sir", sorgu.oku(con, ids["sir"], **kw))
        koy("oku_yok", sorgu.oku(con, "YOKBOYLE", **kw))
        koy("oku_istisna", sorgu.oku(None, "x", **kw))
    finally:
        con.close()

    con = db.baglan(yol)
    try:
        y = lambda **a: yaz.yaz(con, **a, **kw)  # noqa: E731
        koy("yaz_eklendi", y(metin="Kullanıcı kaşık oyununu sever", dugum_id=ids["zey"]))
        koy("yaz_zaten_var", y(metin="Kullanıcı kaşık oyununu sever", dugum_id=ids["zey"]))
        koy("yaz_yeni_dugum", y(metin="Bağlama çalıyor", ebeveyn="Müzik", baslik="Bağlama"))
        koy("yaz_yeni_ozel", y(metin="Yıllık kontrol mart ayında", ebeveyn="Sağlık", baslik="Kontrol"))
        koy("yaz_kok_gelen", y(metin="Kullanıcı satranç oynar", ebeveyn=ids["kok"], baslik="Oyunlar"))
        koy("yaz_dugum_yok", y(metin="Kullanıcı zeybek sever", dugum_id="YOKBOYLE"))
        koy("yaz_dugum_id_gecersiz", y(metin="Bir bilgi", dugum_id=["x"]))
        koy("yaz_ebeveyn_yok", y(metin="Bir bilgi", ebeveyn="Olmayan dal", baslik="Yeni"))
        koy("yaz_ebeveyn_verilmedi", y(metin="Bir bilgi daha", baslik="Yeni"))
        koy("yaz_aday_yok", y(metin="qqqq wwww"))
        koy("yaz_bos", y(metin="  "))
        koy("yaz_uzun", y(metin="a" * 301))
        koy("yaz_kontrol", y(metin="bozuk\x01metin"))
        koy("yaz_sir", y(metin="DB_PASSWORD=supersecret1", dugum_id=ids["zey"]))
        koy("yaz_baslik_tur", y(metin="Bir bilgi", baslik=5))
        koy("yaz_baslik_uzun", y(metin="Bir bilgi", ebeveyn="Müzik", baslik="b" * 121))
        koy("yaz_giz_sir", y(metin="Bir bilgi", gizlilik="sir_icerir"))
        koy("yaz_giz_gecersiz", y(metin="Bir bilgi", gizlilik="acik"))
        koy("yaz_sir_dugum", y(metin="Bir bilgi", dugum_id=ids["sir"]))
        koy("yaz_sir_ebeveyn", y(metin="Bir bilgi", ebeveyn="Şifreler", baslik="Alt"))
        koy("yaz_istisna", yaz.yaz(None, metin="Bir bilgi", dugum_id="X", **kw))
        koy("duzelt_istisna", yaz.duzelt(None, "X", ozet="x", **kw))

        d = lambda *a, **b: yaz.duzelt(con, *a, **b, **kw)  # noqa: E731
        koy("duzelt_guncellendi", d(ids["zey"], ozet="zeybek ve ege dansları"))
        koy("duzelt_degismedi", d(ids["zey"], ozet="zeybek ve ege dansları"))
        koy("duzelt_eskit", d(ids["zey"], eskit="Zeybek kursu salı günleri"))
        koy("duzelt_eskimis", d(ids["zey"], eskit="Zeybek kursu salı günleri"))
        koy("duzelt_ozet_eskit", d(ids["zey"], ayrinti="", eskit="Kullanıcı kaşık oyununu sever"))
        koy("duzelt_olgu_yok", d(ids["zey"], eskit="böyle bir olgu yok"))
        koy("duzelt_id_yok", d(None, ozet="x"))
        koy("duzelt_id_gecersiz", d(["x"], ozet="x"))
        koy("duzelt_alan_yok", d(ids["zey"]))
        koy("duzelt_ozet_tur", d(ids["zey"], ozet=5))
        koy("duzelt_eskit_tur", d(ids["zey"], eskit=5))
        koy("duzelt_kontrol", d(ids["zey"], ayrinti="a\x01b"))
        koy("duzelt_ozet_bos", d(ids["zey"], ozet="  "))
        koy("duzelt_eskit_bos", d(ids["zey"], eskit="  "))
        koy("duzelt_ozet_uzun", d(ids["zey"], ozet="o" * 201))
        koy("duzelt_ayrinti_uzun", d(ids["zey"], ayrinti="a" * 1501))
        koy("duzelt_sir", d(ids["zey"], ozet="token: ghp_abcdefghijklmnopqrstuvwxyz0123456789"))
        koy("duzelt_eskit_sir", d(ids["zey"], eskit="DB_PASSWORD=supersecret1"))
        koy("duzelt_dugum_yok", d("YOKBOYLE", ozet="x"))
        koy("duzelt_sir_dugum", d(ids["sir"], ozet="x"))
        with con:
            db.olgu_ekle(con, ids["halay"], "Aynı olgu")
            db.olgu_ekle(con, ids["halay"], "Aynı  olgu")
        koy("duzelt_belirsiz", d(ids["halay"], eskit="Aynı olgu"))

        gelen = [g["id"] for g in yaz.gelen_listele(con)]
        g = lambda *a, **b: yaz.gelen_karar(con, *a, **b, **kw)  # noqa: E731
        koy("gelen_red", g(gelen[0], "red"))
        koy("gelen_zaten", g(gelen[0], "kabul"))
        koy("gelen_yok", g("YOKBOYLE", "red"))
        koy("gelen_id_gecersiz", g(None, "red"))
        koy("gelen_karar_gecersiz", g(gelen[1], "belki"))
        koy("gelen_duzeltme_tur", g(gelen[1], "kabul", duzeltme=["x"]))
        koy("gelen_hedef_yok", g(gelen[1], "kabul", duzeltme={"dugum_id": "YOKBOYLE"}))
        koy("gelen_kabul", g(gelen[1], "kabul", duzeltme={"dugum_id": ids["spor"]}))
        koy("gelen_kabul_dugum", g(gelen[2], "kabul", duzeltme={"ebeveyn": "Spor", "baslik": "Koşu"}))
    finally:
        con.close()
    return out


def _altin(yol: Path) -> dict[str, str]:
    return json.loads(yol.read_text(encoding="utf-8"))


def _sabitle(metin: str, ids: dict[str, str]) -> str:
    return _yer_tutucu(metin, {v: k for k, v in ids.items()}, {})


# ------------------------------------------------------------- sorgu / yaz doğrudan


def test_turkce_cikti_bayt_bayt_ayni(tmp_path):
    """Dil verilmeden ve dil="tr" ile çıktı, değişiklikten önceki Türkçe çıktının aynısı."""
    altin = _altin(ALTIN_TR)
    assert ornekler(str(tmp_path / "a.db")) == altin
    assert ornekler(str(tmp_path / "b.db"), "tr") == altin
    assert ornekler(str(tmp_path / "c.db"), "de") == altin  # tanınmayan dil Türkçe


def test_ingilizce_cikti_sabit(tmp_path):
    assert ornekler(str(tmp_path / "a.db"), "en") == _altin(ALTIN_EN)


def test_ingilizce_ciktida_turkce_sabit_metin_yok():
    tr, en = _altin(ALTIN_TR), _altin(ALTIN_EN)
    assert tr.keys() == en.keys()
    kaliplar = ("Hata:", "Reddedildi", "sonuç", "daralt", "Alt dal", "Olgular", "Ebeveyn",
                "İlgili", "## Ekler", "## Ayrıntı", "Özet:", "Eklendi", "Güncellendi",
                "Değişmedi", "Zaten var", "Yeni düğüm", "Gelen", "gelen #", "kaynaksız",
                "[özel]", "[gizli", "düğüm", "Düğüm", "yol:", "tür:", "durum:", "tarih:",
                " alt)", "(ek)", "(birincil)", "olgu)", "karakter", "sınır", "geçersiz", "kesildi")
    for ad, metin in en.items():
        for k in kaliplar:
            assert k not in metin, (ad, k, metin)
    # Veri (başlık, yol, özet, olgu, tarih, enum) çevrilmez.
    for veri in ("Kullanıcı › Müzik › Zeybekoloji", "zeybek dansı üzerine", "Zeybek kursu salı günleri",
                 "2026-11-01 · oturum ·", "status: aktif", "(bitti)", "program.pdf (application/pdf)"):
        assert any(veri in m for m in en.values()), veri
    # Kısa: İngilizce sabit metin toplamda Türkçeden uzun değil.
    assert sum(map(len, en.values())) <= sum(map(len, tr.values()))


def test_dict_alanlari_dilden_bagimsiz(tmp_path):
    yol = str(tmp_path / "beyin.db")
    ids = ornek_db(yol)
    con = db.baglan(yol, salt_okunur=True)
    try:
        for fn, a in ((sorgu.gez, (ids["ozel"],)), (sorgu.ara, ("zeybek",)), (sorgu.oku, (ids["sir"],)),
                      (sorgu.oku, (ids["zey"],))):
            tr, en = fn(con, *a), fn(con, *a, dil="en")
            assert tr.keys() == en.keys()
            assert {k: v for k, v in tr.items() if k != "metin"} == {
                k: v for k, v in en.items() if k != "metin"}
    finally:
        con.close()


def test_cli_turkce_kalir(tmp_path, monkeypatch, capsys):
    from bellek.beyin.__main__ import main

    yol = str(tmp_path / "beyin.db")
    ids = ornek_db(yol)
    monkeypatch.setenv("BELLEK_BEYIN_DB", yol)
    altin = _altin(ALTIN_TR)
    for argv, anahtar in ((["ara", "zeybek"], "ara"), (["gez", ids["muzik"]], "gez_muzik"),
                          (["gez"], "gez_kok"), (["oku", ids["zey"]], "oku")):
        assert main(argv) == 0
        assert _sabitle(capsys.readouterr().out.rstrip("\n"), ids) == altin[anahtar], argv


# --------------------------------------------------------------------- servis


def _istek(port: int, yontem: str, yol: str, govde=None, token: str | None = None):
    veri = json.dumps(govde).encode("utf-8") if govde is not None else None
    basliklar = {"Content-Type": "application/json"}
    if token:
        basliklar["X-Beyin-Token"] = token
    r = urllib.request.Request(f"http://127.0.0.1:{port}{yol}", data=veri, headers=basliklar,
                               method=yontem)
    acici = urllib.request.build_opener(urllib.request.ProxyHandler({}))
    try:
        with acici.open(r, timeout=10) as y:
            return y.status, json.loads(y.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        return e.code, json.loads(e.read().decode("utf-8"))


@pytest.fixture()
def ortam(tmp_path, monkeypatch):
    """Süreç içi servis (gerçek kod) + aynı ortamı gören süreç içi köprü."""
    from bellek.beyin import mcp_kopru, servis

    yol = str(tmp_path / "beyin.db")
    ids = ornek_db(yol)
    monkeypatch.setenv("BELLEK_BEYIN_DB", yol)
    monkeypatch.setenv("BELLEK_BEYIN_KUYRUK", str(tmp_path / "kuyruk.jsonl"))
    monkeypatch.setenv("BELLEK_BEYIN_LOG", str(tmp_path / "servis.log"))
    monkeypatch.setenv("BELLEK_BEYIN_KOPRU_LOG", str(tmp_path / "kopru.log"))
    monkeypatch.setenv("BELLEK_BEYIN_TOKEN_DOSYA", str(tmp_path / "token"))
    monkeypatch.setenv("BELLEK_BEYIN_ARAYUZ_TOKEN_DOSYA", str(tmp_path / "arayuz_token"))
    monkeypatch.delenv("BELLEK_BEYIN_IZINLI_HOST", raising=False)
    monkeypatch.setattr(mcp_kopru, "_kapali_bitis", 0.0)
    monkeypatch.setattr(mcp_kopru, "_belirtec_imza", None)
    monkeypatch.setattr(mcp_kopru, "_belirtec_deger", None)
    s, _ = servis.sunucu_olustur("127.0.0.1", 0)
    is_ = threading.Thread(target=s.serve_forever, daemon=True)
    is_.start()
    port = s.server_address[1]
    monkeypatch.setenv("BELLEK_BEYIN_PORT", str(port))
    token = (tmp_path / "token").read_text(encoding="utf-8").strip()
    try:
        yield {"port": port, "ids": ids, "yol": yol, "token": token, "kopru": mcp_kopru,
               "servis": servis, "kuyruk": tmp_path / "kuyruk.jsonl"}
    finally:
        s.shutdown()
        s.kapat()
        is_.join(timeout=5)


def _api(o, yontem, yol, govde=None):
    return _istek(o["port"], yontem, yol, govde, o["token"])


def _dogrudan(o, fn, *a, **kw):
    con = db.baglan(o["yol"], salt_okunur=True)
    try:
        return fn(con, *a, **kw)
    finally:
        con.close()


def test_servis_dil_vermeyen_istemci_eski_yaniti_alir(ortam):
    """Eski köprü (dil göndermez) yeni serviste aynı yanıtı alır; dil=en yalnız metni değiştirir."""
    o, ids = ortam, ortam["ids"]
    q = urllib.parse.quote
    for yol, fn, a, kw in (
            (f"/api/gez?id={ids['muzik']}", sorgu.gez, (), {"id": ids["muzik"]}),
            ("/api/gez", sorgu.gez, (), {}),
            (f"/api/ara?q={q('zeybek')}&k=5", sorgu.ara, ("zeybek",), {"k": 5}),
            (f"/api/oku?id={ids['zey']}", sorgu.oku, (ids["zey"],), {}),
            ("/api/oku?id=YOKBOYLE", sorgu.oku, ("YOKBOYLE",), {})):
        kod, tr = _api(o, "GET", yol)
        assert kod == 200 and tr == json.loads(json.dumps(_dogrudan(o, fn, *a, **kw))), yol
        kod, en = _api(o, "GET", yol + ("&" if "?" in yol else "?") + "dil=en")
        assert kod == 200 and en["metin"] == _dogrudan(o, fn, *a, dil="en", **kw)["metin"]
        assert en.keys() == tr.keys() and en["metin"] != tr["metin"]
        assert {k: v for k, v in en.items() if k not in ("metin", "hata")} == {
            k: v for k, v in tr.items() if k not in ("metin", "hata")}
    altin_tr, altin_en = _altin(ALTIN_TR), _altin(ALTIN_EN)
    assert _sabitle(_api(o, "GET", f"/api/oku?id={ids['zey']}")[1]["metin"], ids) == altin_tr["oku"]
    assert _sabitle(_api(o, "GET", f"/api/oku?id={ids['zey']}&dil=en")[1]["metin"], ids) == altin_en["oku"]


def test_servis_yazma_dili_ve_alanlar(ortam):
    o, ids = ortam, ortam["ids"]
    kod, tr = _api(o, "POST", "/api/yaz", {"metin": "Kullanıcı kemençe sever", "dugum_id": ids["zey"]})
    kod2, en = _api(o, "POST", "/api/yaz", {"metin": "Kullanıcı ud sever", "dugum_id": ids["zey"],
                                            "dil": "en"})
    assert kod == kod2 == 200 and tr.keys() == en.keys()
    assert tr["mesaj"] == "Eklendi: Kullanıcı › Müzik › Zeybekoloji (olgu)"
    assert en["mesaj"] == "Added: Kullanıcı › Müzik › Zeybekoloji (fact)"
    kod, tr = _api(o, "POST", "/api/duzelt", {"dugum_id": ids["zey"], "ozet": "yeni özet"})
    kod2, en = _api(o, "POST", "/api/duzelt", {"dugum_id": ids["zey"], "ozet": "yeni özet",
                                               "dil": "en"})
    assert tr["mesaj"] == "Güncellendi: Kullanıcı › Müzik › Zeybekoloji (özet)"
    assert en["mesaj"] == "Unchanged: Kullanıcı › Müzik › Zeybekoloji; values same as current."


def test_servis_gelen_404_dilden_bagimsiz(ortam):
    o, ids = ortam, ortam["ids"]
    for dil, beklenen in ((None, "Reddedildi: gelen #YOKBOYLE yok."),
                          ("en", "Rejected: inbox item #YOKBOYLE not found.")):
        govde = {"karar": "red"} if dil is None else {"karar": "red", "dil": dil}
        kod, g = _api(o, "POST", "/api/gelen/YOKBOYLE", govde)
        assert kod == 404 and g["hata"] == beklenen and g["mesaj"] == beklenen
        assert "bulunamadi" not in g
        assert set(g) == {"hata", "sonuc", "dugum_id", "yol", "mesaj"}
    _api(o, "POST", "/api/yaz", {"metin": "qqqq wwww"})  # hedefsiz: gelen kutusuna
    gid = _api(o, "GET", "/api/gelen")[1]["gelen"][0]["id"]
    for dil in (None, "en"):
        ek = {} if dil is None else {"dil": dil}
        # Düzeltmedeki düğüm yok: 404 (eski davranış), iki dilde de.
        kod, g = _api(o, "POST", f"/api/gelen/{gid}", {"karar": "kabul", **ek,
                                                     "duzeltme": {"dugum_id": "YOKBOYLE"}})
        assert kod == 404 and "bulunamadi" not in g, g
        # Kullanıcı metninde " yok." geçmesi artık 404 yapmaz (metne bakılmıyor).
        kod, g = _api(o, "POST", f"/api/gelen/{gid}", {"karar": "kabul", **ek,
                                                     "duzeltme": {"ebeveyn": "Bu dal yok.",
                                                                  "baslik": "X"}})
        assert kod == 400, g
        kod, g = _api(o, "POST", f"/api/gelen/{gid}", {"karar": "belki", **ek})
        assert kod == 400
    kod, g = _api(o, "POST", f"/api/gelen/{gid}", {"karar": "red"})
    assert kod == 200 and g["mesaj"] == f"Gelen #{gid} reddedildi; beyne yazılmadı."


def test_servis_arayuz_gelen_karari_turkce(ortam):
    """Arayüz yolu (/api/ui/gelen/karar) dil almaz; mesaj Türkçe, bulunamadi alanı sızmaz."""
    from bellek.beyin import servis

    class _D:
        def yaz_cagir(self, fn, *a, **kw):
            con = db.baglan(ortam["yol"])
            try:
                return fn(con, *a, **kw)
            finally:
                con.close()

    con = db.baglan(ortam["yol"])
    try:
        yaz.yaz(con, "qqqq wwww")
        gid = yaz.gelen_listele(con)[0]["id"]
    finally:
        con.close()
    kod, g = servis._gelen_karar_uygula(_D(), gid, "kabul", {"dugum_id": "YOKBOYLE"}, ui=True)
    assert kod == 400 and "bulunamadi" not in g
    assert g["hata"].startswith("Reddedildi: Düğüm #YOKBOYLE yok. Hedef çözülemedi;")
    kod, g = servis._gelen_karar_uygula(_D(), "YOKBOYLE", "red", None, ui=True)
    assert (kod, g) == (404, {"hata": "gelen #YOKBOYLE yok."})


# --------------------------------------------------------------------- köprü


def _arac(o, ad, **arg):
    s = o["kopru"].arac_cagir(ad, arg)
    return s["content"][0]["text"], bool(s.get("isError"))


def test_kopru_sonuclari_ingilizce(ortam):
    o, ids = ortam, ortam["ids"]
    en = _altin(ALTIN_EN)
    for ad, arg, anahtar in (("beyin_ara", {"sorgu": "zeybek"}, "ara"),
                             ("beyin_gez", {}, "gez_kok"),
                             ("beyin_gez", {"id": ids["ozel"]}, "gez_ozel"),
                             ("beyin_oku", {"id": ids["zey"]}, "oku"),
                             ("beyin_oku", {"id": ids["sir"]}, "oku_sir")):
        metin, hata = _arac(o, ad, **arg)
        assert not hata and _sabitle(metin, ids) == en[anahtar], ad
    metin, hata = _arac(o, "beyin_oku", id="YOKBOYLE")
    assert hata and metin == "Error: node not found: YOKBOYLE"
    metin, hata = _arac(o, "beyin_yaz", metin="Kullanıcı ney üfler", dugum_id=ids["zey"])
    assert not hata and metin == "Added: Kullanıcı › Müzik › Zeybekoloji (fact)"
    metin, hata = _arac(o, "beyin_yaz", metin="Kullanıcı satranç oynar", ebeveyn="Olmayan dal",
                        baslik="Oyun")
    assert not hata and metin.startswith("Parent not found: Olmayan dal. Sent to inbox (#")
    metin, hata = _arac(o, "beyin_duzelt", dugum_id=ids["zey"], eskit="Zeybek kursu salı günleri")
    assert not hata and metin == "Updated: Kullanıcı › Müzik › Zeybekoloji (fact retired)"
    metin, hata = _arac(o, "beyin_duzelt", dugum_id=ids["zey"], eskit="olmayan olgu")
    assert hata and metin.startswith("Rejected: fact not found: node #")
    metin, hata = _arac(o, "beyin_gelen", islem="karar", gelen_id="YOKBOYLE", karar="red")
    assert hata and metin == ("service rejected (404): Rejected: inbox item #YOKBOYLE not found.")
    gid = _api(o, "GET", "/api/gelen")[1]["gelen"][0]["id"]
    metin, hata = _arac(o, "beyin_gelen", islem="karar", gelen_id=gid, karar="red")
    # (Başarılı "red" kararı da sonuc=reddedildi taşıdığı için köprüde isError olur: önceden de öyle.)
    assert metin == f"Inbox item #{gid} rejected; not written."


def test_kopru_yedek_yolu_ingilizce_ve_kuyruk_dilsiz(ortam, monkeypatch):
    """Servis kapalı: salt-okunur yedek de İngilizce; kuyruk satırına dil yazılmaz."""
    o, ids = ortam, ortam["ids"]
    en = _altin(ALTIN_EN)
    s = socket_bos_port()
    monkeypatch.setenv("BELLEK_BEYIN_PORT", str(s))
    onek = o["kopru"].YEDEK_ONEK
    metin, hata = _arac(o, "beyin_ara", sorgu="zeybek")
    assert not hata and metin.startswith(onek) and _sabitle(metin[len(onek):], ids) == en["ara"]
    metin, hata = _arac(o, "beyin_oku", id=ids["zey"])
    assert not hata and _sabitle(metin[len(onek):], ids) == en["oku"]
    metin, hata = _arac(o, "beyin_gez", id="YOKBOYLE")
    assert hata and metin == onek + "Error: node not found: YOKBOYLE"
    metin, hata = _arac(o, "beyin_yaz", metin="Kullanıcı tulum çalar", dugum_id=ids["zey"])
    assert not hata and "queued" in metin
    satir = json.loads(o["kuyruk"].read_text(encoding="utf-8").splitlines()[0])
    assert "dil" not in satir and satir["metin"] == "Kullanıcı tulum çalar"


def socket_bos_port() -> int:
    import socket

    s = socket.socket()
    s.bind(("127.0.0.1", 0))
    p = s.getsockname()[1]
    s.close()
    return p


def test_yeni_kopru_eski_servis_turkce_ile_calisir(ortam, monkeypatch):
    """Yeniden başlatılmamış (dil bilmeyen) servis: `dil` yok sayılır, köprü Türkçe sonucu
    hatasız iletir. Eski servis bilinmeyen sorgu parametresini ve gövde alanını yok sayar
    (GET yalnız adlı parametreleri, POST YAZ_ALANLARI/DUZELT_ALANLARI'nı okur); burada aynı
    davranış `_dil` dil görmezden gelecek biçimde değiştirilerek kurulur."""
    o, ids = ortam, ortam["ids"]
    gorulen: list = []

    def eski_dil(deger):
        gorulen.append(deger)
        return {}

    monkeypatch.setattr(o["servis"], "_dil", eski_dil)
    tr = _altin(ALTIN_TR)
    metin, hata = _arac(o, "beyin_ara", sorgu="zeybek")
    assert not hata and _sabitle(metin, ids) == tr["ara"]
    metin, hata = _arac(o, "beyin_oku", id=ids["zey"])
    assert not hata and _sabitle(metin, ids) == tr["oku"]
    metin, hata = _arac(o, "beyin_yaz", metin="Kullanıcı zurna dinler", dugum_id=ids["zey"])
    assert not hata and metin == "Eklendi: Kullanıcı › Müzik › Zeybekoloji (olgu)"
    metin, hata = _arac(o, "beyin_duzelt", dugum_id=ids["zey"], ozet="zeybek notları")
    assert not hata and metin == "Güncellendi: Kullanıcı › Müzik › Zeybekoloji (özet)"
    metin, hata = _arac(o, "beyin_gelen", islem="karar", gelen_id="YOKBOYLE", karar="red")
    assert hata and metin == "service rejected (404): Reddedildi: gelen #YOKBOYLE yok."
    # Köprü her istekte dil=en gönderdi (GET sorgusu ve POST gövdesi).
    assert gorulen and all(d in ("en", ["en"]) for d in gorulen), gorulen
