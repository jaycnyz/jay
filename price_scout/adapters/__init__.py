from __future__ import annotations

from .base import BaseAdapter, CollectorError
from .jd import JDAdapter
from .pdd import PDDAdapter
from .taobao import TaobaoAdapter

ADAPTER_CLASSES: dict[str, type[BaseAdapter]] = {
    "jd": JDAdapter,
    "taobao": TaobaoAdapter,
    "pdd": PDDAdapter,
}


def create_adapter(code: str, **kwargs) -> BaseAdapter:
    if code not in ADAPTER_CLASSES:
        raise ValueError(f"不支持的平台：{code}")
    return ADAPTER_CLASSES[code](**kwargs)


__all__ = ["BaseAdapter", "CollectorError", "ADAPTER_CLASSES", "create_adapter", "JDAdapter", "TaobaoAdapter", "PDDAdapter"]
