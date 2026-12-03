"""Beyin sonuç metinlerinin görüntü dili.

Kullanıcının okuduğu metin (CLI `ara`/`gez`/`oku`, görsel arayüz, günlük) Türkçedir;
modelin okuduğu metin (MCP köprüsü) İngilizcedir: aynı metin Türkçede ~%25 daha çok token.

`sorgu.gez/ara/oku` ve `yaz.yaz/duzelt/gelen_karar` `dil` anahtar sözcüğünü alır
("tr" varsayılan, "en"; başka her değer "tr"). Dil yalnız görüntü metnini değiştirir
(`metin`, `mesaj`, `hata`); yapısal alanlar, veri (başlık, yol, özet, olgu, tarih) ve
enum değerleri olduğu gibi kalır. Seçim çağrı süresince bir ContextVar'da tutulur, iç
işlevlere parametre olarak taşınmaz; her iş parçacığının kendi bağlamı vardır.
"""

from __future__ import annotations

import functools
from contextvars import ContextVar
from typing import Any, Callable, TypeVar

TR = "tr"
EN = "en"

_secili: ContextVar[str] = ContextVar("beyin_dil", default=TR)

F = TypeVar("F", bound=Callable[..., Any])


def normalize(dil: Any) -> str:
    """Yalnız "en" (büyük/küçük harf ve boşluk duyarsız) İngilizcedir; geri kalan her şey "tr"."""
    return EN if isinstance(dil, str) and dil.strip().lower() == EN else TR


def secili() -> str:
    return _secili.get()


def t(tr: str, en: str) -> str:
    """Seçili dile göre metin: Türkçe ya da İngilizce karşılığı."""
    return en if _secili.get() == EN else tr


def dilli(f: F) -> F:
    """`dil` anahtar sözcüğünü alır, çağrı süresince seçili dili ayarlar (f'e geçirmez)."""

    @functools.wraps(f)
    def sar(*args: Any, dil: Any = TR, **kwargs: Any) -> Any:
        jeton = _secili.set(normalize(dil))
        try:
            return f(*args, **kwargs)
        finally:
            _secili.reset(jeton)

    return sar  # type: ignore[return-value]
