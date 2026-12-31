#coding=utf-8
"""New-style (FongMi) spider host tools: self.net / self.local /
self.js / self.dialog, ported for Auroraplay.

Semantics mirror the host 紫映 already ships (runtime/net.py +
catvod NetOptions): options dict with method/headers/params/data/
body/postType/timeout(ms)/redirect/cookie/buffer
(0=text 1=byte list 2=base64 3=bytes), cached/cachedText with
{ttl(ms), stale, persist}, batch/map, connect() WebSocket events
{type: open/message/closed/failure, content, binary}.

Transport is requests (app.py already falls back to the app OkHttp
client on HTTPS 403/429/etc.), so cookies/UA are per-Net session
state, not the app-wide OkHttp jar. Cache and local storage are
isolated per siteKey; persist/local live under the py cache dir.
"""
import base64
import hashlib
import json
import os
import threading
import time
from concurrent.futures import ThreadPoolExecutor
from urllib.parse import urlencode, urlparse

import requests

_DEFAULT_UA = ("Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 "
               "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")


def _safe_name(site_key):
    digest = hashlib.sha256(str(site_key or "").encode("utf-8")).hexdigest()[:16]
    return digest


class _Cache:
    """TTL cache shared by every Net of one site (session() included)."""

    def __init__(self, site_key, base_dir):
        self._site = site_key or ""
        self._dir = os.path.join(base_dir, "host-cache", _safe_name(site_key)) if base_dir else None
        self._lock = threading.Lock()
        self._mem = {}
        self._refreshing = set()

    def _path(self, key):
        name = hashlib.sha256(key.encode("utf-8")).hexdigest()
        return os.path.join(self._dir, name + ".json") if self._dir else None

    def _read_disk(self, key):
        path = self._path(key)
        if not path or not os.path.isfile(path):
            return None
        try:
            with open(path, "r", encoding="utf-8") as f:
                entry = json.load(f)
            return entry["expires"], entry["value"]
        except Exception:
            return None

    def _write_disk(self, key, expires, value):
        path = self._path(key)
        if not path:
            return
        try:
            os.makedirs(self._dir, exist_ok=True)
            tmp = path + ".tmp"
            with open(tmp, "w", encoding="utf-8") as f:
                json.dump({"expires": expires, "value": value}, f, ensure_ascii=False)
            os.replace(tmp, path)
        except Exception:
            pass

    def get(self, key, options, loader, raw_text):
        ttl = options.get("ttl")
        if isinstance(ttl, bool) or not isinstance(ttl, int) or ttl < 0:
            raise TypeError("cached requires integer ttl milliseconds")
        stale = options.get("stale", True)
        persist = bool(options.get("persist", False))
        if ttl == 0:
            return self._load(loader, raw_text)
        now = time.time()
        with self._lock:
            entry = self._mem.get(key)
            if entry is None and persist:
                entry = self._read_disk(key)
                if entry is not None:
                    self._mem[key] = entry
        if entry is not None:
            expires, stored = entry
            if expires > now:
                return self._unwrap(stored, raw_text)
            if stale:
                self._refresh_async(key, ttl, persist, loader, raw_text)
                return self._unwrap(stored, raw_text)
        value = self._load(loader, raw_text)
        self._store(key, ttl, persist, value, raw_text)
        return value

    def _load(self, loader, raw_text):
        return loader()

    @staticmethod
    def _wrap(value, raw_text):
        # cachedText keeps str raw (master playlists must not become
        # JSON-encoded text); cached() JSON-round-trips like upstream.
        if raw_text and isinstance(value, str):
            return value
        return json.dumps(value, ensure_ascii=False)

    @staticmethod
    def _unwrap(stored, raw_text):
        if raw_text and isinstance(stored, str):
            try:
                parsed = json.loads(stored)
            except ValueError:
                return stored
            # A wrapped non-str (dict/list/number) comes back parsed;
            # a raw playlist string is not valid JSON and stays raw.
            return parsed if not isinstance(parsed, str) else stored
        return json.loads(stored) if isinstance(stored, str) else stored

    def _store(self, key, ttl, persist, value, raw_text):
        stored = self._wrap(value, raw_text)
        expires = time.time() + ttl / 1000.0
        with self._lock:
            self._mem[key] = (expires, stored)
        if persist:
            self._write_disk(key, expires, stored)

    def _refresh_async(self, key, ttl, persist, loader, raw_text):
        with self._lock:
            if key in self._refreshing:
                return
            self._refreshing.add(key)

        def run():
            try:
                value = loader()
                self._store(key, ttl, persist, value, raw_text)
            except Exception:
                pass
            finally:
                with self._lock:
                    self._refreshing.discard(key)

        threading.Thread(target=run, daemon=True).start()

    def peek(self, key):
        with self._lock:
            entry = self._mem.get(key)
            if entry is None:
                entry = self._read_disk(key)
        if entry is None:
            return None
        stored = entry[1]
        try:
            return json.loads(stored)
        except (TypeError, ValueError):
            return stored

    def refresh(self, key, options, loader):
        ttl = options.get("ttl")
        if isinstance(ttl, bool) or not isinstance(ttl, int) or ttl < 0:
            raise TypeError("refresh requires integer ttl milliseconds")
        now = time.time()
        with self._lock:
            entry = self._mem.get(key)
        if entry is not None and entry[0] > now:
            return
        self._refresh_async(key, ttl, bool(options.get("persist", False)), loader, True)

    def clear(self, key=None):
        with self._lock:
            if key is None:
                self._mem.clear()
            else:
                self._mem.pop(key, None)
        if self._dir and os.path.isdir(self._dir):
            try:
                if key is None:
                    for name in os.listdir(self._dir):
                        os.remove(os.path.join(self._dir, name))
                else:
                    path = self._path(key)
                    if path and os.path.isfile(path):
                        os.remove(path)
            except Exception:
                pass


class _Socket:
    def __init__(self, native):
        self._native = native

    def send(self, data):
        if isinstance(data, str):
            return self._native.send(data)
        if isinstance(data, (bytes, bytearray)):
            return self._native.sendBytes(bytes(data))
        raise TypeError("send requires text or bytes")

    def close(self):
        self._native.close()

    def cancel(self):
        self._native.cancel()

    def __enter__(self):
        return self

    def __exit__(self, exc_type, exc_value, traceback):
        self.close()


class _Stream:
    def __init__(self, response):
        self._response = response
        self.code = response.status_code
        self.headers = dict(response.headers)
        self.contentType = response.headers.get("Content-Type", "")
        self._chunks = response.iter_content(65536)
        self._buf = b""

    def read(self, size=65536):
        if isinstance(size, bool) or not isinstance(size, int) or not 1 <= size <= 1048576:
            raise ValueError("Chunk size must be 1..1048576 bytes")
        while len(self._buf) < size:
            try:
                chunk = next(self._chunks)
            except StopIteration:
                break
            if chunk:
                self._buf += chunk
        if not self._buf:
            return None
        result, self._buf = self._buf[:size], self._buf[size:]
        return result

    def close(self):
        self._response.close()

    def __enter__(self):
        return self

    def __exit__(self, exc_type, exc_value, traceback):
        self.close()


class _JavaStream:
    def __init__(self, native):
        self._native = native
        metadata = json.loads(str(native.metadata()))
        self.code = metadata["code"]
        self.headers = metadata["headers"]
        self.contentType = metadata.get("contentType", "")

    def read(self, size=65536):
        if isinstance(size, bool) or not isinstance(size, int) or not 1 <= size <= 1048576:
            raise ValueError("Chunk size must be 1..1048576 bytes")
        chunk = self._native.readChunk(size)
        return None if chunk is None else bytes(chunk)

    def close(self):
        self._native.close()

    def __enter__(self):
        return self

    def __exit__(self, exc_type, exc_value, traceback):
        self.close()


def _capture_search_scope():
    """当前线程若在搜索作用域里，取出作用域 key；不在/无 Java 宿主返回空串。"""
    try:
        from com.github.catvod.crawler import Spider
        return str(Spider.currentSearchScope() or "")
    except Exception:
        return ""


def _run_in_search_scope(scope, fn):
    """在子线程里恢复搜索作用域再跑 fn：SEARCH_SCOPE 是 ThreadLocal，
    batch/map 的线程池子线程默认不继承，里面的请求就没登记到取消表，
    暂停/超时掐不断。跑完恢复子线程原标记，不污染池线程复用。"""
    if not scope:
        return fn()
    try:
        from com.github.catvod.crawler import Spider
    except Exception:
        return fn()
    previous = Spider.beginSearchScope(scope)
    try:
        return fn()
    finally:
        Spider.endSearchScope(previous)


def _java_net(site_key):
    try:
        from com.undcover.freedom.pyramid import PythonNet
        return PythonNet(site_key or "")
    except Exception:
        return None


class Net:
    """Java OkHttp transport when available (app pool/HTTP2/gzip/
    DNS/proxy/TLS + per-site cookies); requests fallback off-device."""

    def __init__(self, site_key="", base_dir=None, cache=None, session=None, native=None):
        self._site = site_key or ""
        self._base_dir = base_dir
        self._cache = cache if cache is not None else _Cache(site_key, base_dir)
        self._native = native if native is not None else _java_net(site_key)
        self._session = session
        if self._native is None and self._session is None:
            self._session = requests.Session()
            self._session.headers.setdefault("User-Agent", _DEFAULT_UA)

    def session(self):
        native = self._native.session() if self._native is not None else None
        return Net(self._site, self._base_dir, cache=self._cache, native=native)

    def getUserAgent(self):
        if self._native is not None:
            return str(self._native.getUserAgent())
        return self._session.headers.get("User-Agent", "")

    def sleep(self, ms):
        if isinstance(ms, bool) or not isinstance(ms, int) or ms < 0:
            raise TypeError("sleep requires integer milliseconds")
        time.sleep(ms / 1000.0)

    # ---- requests -------------------------------------------------
    def req(self, url, options=None):
        options = {} if options is None else options
        if not isinstance(options, dict):
            raise TypeError("req options must be a dict")
        if self._native is not None:
            metadata, content = self._native.reqParts(
                url, json.dumps(options, ensure_ascii=False))
            result = json.loads(str(metadata))
            content = bytes(content)
            buffer = options.get("buffer", 0)
            if buffer == 3:
                value = content
            elif buffer == 1:
                value = list(content)
            elif buffer == 2:
                value = base64.b64encode(content).decode("ascii")
            else:
                value = content.decode("utf-8", errors="replace")
            result["content"] = value
            return result
        try:
            response = self._request(url, options, stream=True)
            try:
                chunks = []
                total = 0
                for chunk in response.iter_content(65536):
                    if not chunk:
                        continue
                    total += len(chunk)
                    if total > 32 * 1024 * 1024:
                        raise ValueError("response body too large")
                    chunks.append(chunk)
                content = b"".join(chunks)
            finally:
                response.close()
        except Exception as error:
            return {"code": 0, "headers": {}, "content": "", "error": str(error)}
        buffer = options.get("buffer", 0)
        if buffer == 3:
            value = content
        elif buffer == 1:
            value = list(content)
        elif buffer == 2:
            value = base64.b64encode(content).decode("ascii")
        else:
            value = content.decode(response.encoding or "utf-8", errors="replace")
        return {"code": response.status_code,
                "headers": dict(response.headers),
                "content": value,
                "url": response.url}

    def json(self, url, options=None):
        result = self.req(url, options)
        if result.get("error"):
            raise ConnectionError(result["error"])
        content = result["content"]
        if isinstance(content, (bytes, bytearray)):
            content = bytes(content).decode("utf-8", errors="replace")
        return json.loads(content)

    def _request(self, url, options, stream):
        method = str(options.get("method") or "get").upper()
        headers = dict(options.get("headers") or {})
        params = options.get("params")
        timeout_ms = options.get("timeout", 10000)
        timeout = max(0.1, float(timeout_ms) / 1000.0) if timeout_ms else 10.0
        kwargs = {
            "headers": headers,
            "params": params,
            "timeout": timeout,
            "allow_redirects": options.get("redirect", 1) == 1,
            "stream": stream,
        }
        data = options.get("data")
        body = options.get("body")
        if data is not None:
            post_type = str(options.get("postType") or "json").lower()
            if post_type == "json":
                kwargs["json"] = data
            elif post_type == "form":
                kwargs["data"] = urlencode(
                    {str(k): "" if v is None else str(v) for k, v in dict(data).items()})
                headers.setdefault("Content-Type", "application/x-www-form-urlencoded")
            else:
                kwargs["data"] = data if isinstance(data, (str, bytes)) else str(data)
        elif body is not None:
            if not isinstance(body, (str, bytes)):
                raise TypeError("Body must be text")
            kwargs["data"] = body
        if options.get("cookie") is False:
            # Isolated jar: do not send or store session cookies.
            return requests.request(method, url, **kwargs)
        return self._session.request(method, url, **kwargs)

    def batch(self, requests_list, limit=4):
        if not isinstance(requests_list, list) or isinstance(limit, bool) \
                or not isinstance(limit, int) or limit < 1:
            raise ValueError("batch requires a request list and positive limit")
        for item in requests_list:
            if not isinstance(item, dict) or not isinstance(item.get("url"), str):
                raise ValueError("Invalid batch request")
        if not requests_list:
            return []
        scope = _capture_search_scope()
        with ThreadPoolExecutor(max_workers=min(limit, len(requests_list))) as pool:
            return list(pool.map(
                lambda item: _run_in_search_scope(
                    scope, lambda: self.req(item["url"], item.get("options"))),
                requests_list))

    def map(self, items, mapper, limit=4):
        if not isinstance(items, list) or not callable(mapper) \
                or type(limit) is not int or limit < 1:
            raise ValueError("map requires a list, callable mapper and positive limit")
        if not items:
            return []
        scope = _capture_search_scope()
        with ThreadPoolExecutor(max_workers=min(limit, len(items))) as pool:
            return list(pool.map(
                lambda pair: _run_in_search_scope(
                    scope, lambda: mapper(pair[1], pair[0])),
                enumerate(items)))

    # ---- cache ----------------------------------------------------
    def cached(self, key, options, loader):
        return self._cache.get(key, options, loader, raw_text=False)

    def cachedText(self, key, options, loader):
        return self._cache.get(key, options, loader, raw_text=True)

    def peek(self, key):
        return self._cache.peek(key)

    def refresh(self, key, options, loader):
        self._cache.refresh(key, options, loader)

    def clearCache(self, key=None):
        self._cache.clear(key)

    # ---- cookies / download / stream ------------------------------
    def getCookie(self, url):
        if self._native is not None:
            return str(self._native.getCookie(url))
        host = urlparse(url).hostname or ""
        pairs = ["%s=%s" % (c.name, c.value) for c in self._session.cookies
                 if not c.domain or host.endswith(c.domain.lstrip("."))]
        return "; ".join(pairs)

    def setCookie(self, url, cookie):
        if self._native is not None:
            return bool(self._native.setCookie(url, cookie))
        host = urlparse(url).hostname or ""
        for part in str(cookie).split(";"):
            part = part.strip()
            if "=" in part:
                name, _, value = part.partition("=")
                self._session.cookies.set(name.strip(), value.strip(), domain=host)
        return True

    def download(self, url, path, options=None):
        if self._native is not None:
            self._native.download(url, json.dumps(options or {}, ensure_ascii=False), str(path))
            return
        response = self._request(url, options or {}, stream=True)
        try:
            response.raise_for_status()
            parent = os.path.dirname(os.path.abspath(str(path)))
            os.makedirs(parent, exist_ok=True)
            with open(str(path), "wb") as f:
                for chunk in response.iter_content(65536):
                    if chunk:
                        f.write(chunk)
        finally:
            response.close()

    def openStream(self, url, options=None):
        if self._native is not None:
            return _JavaStream(self._native.openStream(
                url, json.dumps(options or {}, ensure_ascii=False)))
        return _Stream(self._request(url, options or {}, stream=True))

    def stream(self, source, options=None):
        if isinstance(source, str):
            body = self.openStream(source, options)
            return {"code": body.code, "headers": body.headers,
                    "contentType": body.contentType, "stream": body}
        raise TypeError("stream body iterables are not supported; pass a URL")

    # ---- websocket --------------------------------------------------
    def connect(self, url, options, callback):
        if not callable(callback):
            raise TypeError("connect requires a callable listener")
        options = {} if options is None else options
        from com.undcover.freedom.pyramid import PythonWs

        holder = {}

        def on_event(payload):
            event = json.loads(str(payload))
            if event.get("type") == "message" and event.get("binary"):
                event["content"] = base64.b64decode(event.get("content") or "")
            callback(holder.get("socket"), event)

        native = PythonWs.connect(
            url, json.dumps(options.get("headers") or {}, ensure_ascii=False), on_event)
        socket = _Socket(native)
        holder["socket"] = socket
        return socket

    def ws(self, url, options=None):
        raise NotImplementedError("net.ws one-shot is not supported; use net.connect")

    def close(self):
        if self._session is not None:
            self._session.close()

    def __enter__(self):
        return self

    def __exit__(self, exc_type, exc_value, traceback):
        self.close()


# 纯 py 回退的同文件全局锁：多实例（每 spider 一份 Local）共用一把，
# 与 Java PythonLocal 同理——整表缓存+整表覆盖会互相抹键。
_LOCAL_LOCKS = {}
_LOCAL_LOCKS_GUARD = threading.Lock()


def _local_lock_for(path):
    key = os.path.abspath(path)
    with _LOCAL_LOCKS_GUARD:
        lock = _LOCAL_LOCKS.get(key)
        if lock is None:
            lock = threading.Lock()
            _LOCAL_LOCKS[key] = lock
        return lock


def _local_read(path):
    """读整表；不存在/损坏/非 dict 按空表（与旧行为一致）。"""
    try:
        if path and os.path.isfile(path):
            with open(path, "r", encoding="utf-8") as f:
                loaded = json.load(f)
            if isinstance(loaded, dict):
                return loaded
    except Exception:
        pass
    return {}


def _local_write(path, data):
    """唯一 tmp + os.replace 原子替换，读者不见半截文件。"""
    directory = os.path.dirname(path)
    os.makedirs(directory, exist_ok=True)
    tmp = "%s.tmp.%s.%s" % (path, os.getpid(), threading.get_ident())
    # 同线程串行复用同名 tmp 没问题（锁内）；加随机后缀防锁外写者相撞。
    tmp += ".%s" % os.urandom(4).hex()
    try:
        with open(tmp, "w", encoding="utf-8") as f:
            json.dump(data, f, ensure_ascii=False)
        os.replace(tmp, path)
    finally:
        try:
            if os.path.exists(tmp):
                os.remove(tmp)
        except Exception:
            pass


def _local_merge_set(data, key, value):
    data[key] = value
    return data


def _local_merge_delete(data, key):
    data.pop(key, None)
    return data


class Local:
    """Per-siteKey persistent key/value store (JSON file).

    Native PythonLocal preferred; pure-python fallback mirrors its
    concurrency contract: per-file global lock, re-read before every
    write and merge only the touched key, atomic unique-tmp replace.
    No in-memory authoritative copy, so instances never clobber each
    other's token/cookie keys and get() sees other instances' writes.
    """

    def __init__(self, site_key="", base_dir=None):
        self._lock = threading.Lock()
        self._path = None
        self._data = {}
        self._native = None
        if base_dir:
            try:
                from com.undcover.freedom.pyramid import PythonLocal
                self._native = PythonLocal(site_key or "", base_dir)
            except Exception:
                self._native = None
            directory = os.path.join(base_dir, "host-local")
            self._path = os.path.join(directory, _safe_name(site_key) + ".json")

    def get(self, key, default=None):
        if self._native is not None:
            value = self._native.get(key)
            return default if value is None else json.loads(str(value))
        if not self._path:
            with self._lock:
                return self._data.get(key, default)
        with _local_lock_for(self._path):
            return _local_read(self._path).get(key, default)

    def set(self, key, value):
        if self._native is not None:
            self._native.set(key, json.dumps(value, ensure_ascii=False))
            return
        if not self._path:
            with self._lock:
                self._data[key] = value
            return
        with _local_lock_for(self._path):
            _local_write(self._path,
                         _local_merge_set(_local_read(self._path), key, value))

    def delete(self, key):
        if self._native is not None:
            self._native.delete(key)
            return
        if not self._path:
            with self._lock:
                self._data.pop(key, None)
            return
        with _local_lock_for(self._path):
            _local_write(self._path,
                         _local_merge_delete(_local_read(self._path), key))


class Js:
    """self.js.eval via the app QuickJS bridge when present."""

    def eval(self, source, options=None):
        if not isinstance(source, str):
            raise TypeError("Script requires source text")
        try:
            from com.undcover.freedom.pyramid import PythonJs
        except Exception:
            raise RuntimeError("Script bridge is unavailable")
        result = PythonJs.eval(source, json.dumps(options or {}, ensure_ascii=False))
        return json.loads(str(result))


class Dialog:
    """self.dialog via Java AlertDialog bridge (title/message/
    fields/buttons, callback patch {message, values, close})."""

    def __init__(self):
        self._native = None
        self._closed = False

    def __call__(self, options, callback=None):
        if not isinstance(options, dict):
            raise TypeError("Dialog options must be a dict")
        if callback is not None and not callable(callback):
            raise TypeError("Dialog callback must be callable")
        if self._closed:
            raise RuntimeError("Dialog owner is closed")
        try:
            from com.undcover.freedom.pyramid import PythonDialog
        except Exception:
            raise RuntimeError("Dialog bridge is unavailable")
        if self._native is None:
            self._native = PythonDialog()

        def on_event(payload):
            update = callback(json.loads(str(payload)))
            if update is None:
                return None
            if not isinstance(update, dict):
                raise TypeError("Dialog action result must be a dict")
            return json.dumps(update, ensure_ascii=False)

        result = self._native.show(
            json.dumps(options, ensure_ascii=False),
            on_event if callback is not None else None)
        return None if result is None else json.loads(str(result))

    def close(self):
        self._closed = True
        if self._native is not None:
            self._native.close()


def bind(spider, site_key="", base_dir=None):
    spider.siteKey = site_key or getattr(spider, "siteKey", "") or ""
    spider.net = Net(spider.siteKey, base_dir)
    spider.local = Local(spider.siteKey, base_dir)
    spider.js = Js()
    spider.dialog = Dialog()
    return spider
