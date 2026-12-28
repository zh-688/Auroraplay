"""ujson 兼容垫片（纯 Python）。

Python 3.13 没有 ujson 的 Android wheel，依赖已移除；旧爬虫源里
``import ujson`` 仍可工作，内部走标准库 json。接口覆盖常用子集：
loads / dumps / load / dump，容忍 ujson 特有关键字参数。
"""
import json as _json

__all__ = ["loads", "dumps", "load", "dump", "JSONDecodeError"]

JSONDecodeError = _json.JSONDecodeError


def loads(s, *args, **kwargs):
    if isinstance(s, (bytes, bytearray)):
        s = bytes(s).decode("utf-8", "replace")
    return _json.loads(s)


def dumps(obj, *args, **kwargs):
    kwargs.pop("ensure_ascii", None)
    kwargs.pop("escape_forward_slashes", None)
    kwargs.pop("encode_html_chars", None)
    kwargs.pop("sort_keys", None)
    return _json.dumps(obj, ensure_ascii=False, separators=(",", ":"))


def load(fp, *args, **kwargs):
    return _json.load(fp)


def dump(obj, fp, *args, **kwargs):
    fp.write(dumps(obj, *args, **kwargs))
