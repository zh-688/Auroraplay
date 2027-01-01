#coding=utf-8
#!/usr/bin/python
import os
import requests
from importlib.machinery import SourceFileLoader  ### 导入这个模块
from urllib import parse
import json
import sys
import crypto_protocol_dh
sys.dont_write_bytecode = True

# Keep Python requests as the default and fall back to the app's configured
# Java HTTP client when an HTTPS endpoint rejects the embedded transport.
_session_request = requests.sessions.Session.request
try:
    from com.undcover.freedom.pyramid import PythonHttp as _PythonHttp
except Exception:
    _PythonHttp = None

class _JavaResponse:
    def __init__(self, payload):
        self.status_code = int(payload.get("status_code", 0))
        self.headers = payload.get("headers", {})
        self.text = payload.get("text", "")
        self.content = self.text.encode("utf-8")

    def json(self):
        return json.loads(self.text)

def _java_request(session, method, url, kwargs):
    params = kwargs.get("params")
    if params:
        query = parse.urlencode(params, doseq=True)
        url += ("&" if "?" in url else "?") + query
    headers = dict(session.headers)
    headers.update(kwargs.get("headers") or {})
    # Let OkHttp's transparent gzip interceptor decode the response.
    headers.pop("Accept-Encoding", None)
    cookies = getattr(session, "cookies", None)
    if cookies:
        cookie_header = "; ".join(str(key) + "=" + str(value) for key, value in cookies.items())
        if cookie_header:
            headers["Cookie"] = cookie_header
    body = kwargs.get("json")
    if body is not None:
        body = json.dumps(body, ensure_ascii=False)
        headers.setdefault("Content-Type", "application/json")
    elif kwargs.get("data") is not None:
        body = kwargs.get("data")
        if not isinstance(body, str):
            body = str(body)
    else:
        body = ""
    raw = _PythonHttp.request(
        method,
        url,
        json.dumps(headers, ensure_ascii=False),
        body,
        kwargs.get("allow_redirects", True),
    )
    payload = json.loads(str(raw))
    if "error" in payload:
        raise requests.RequestException(payload["error"])
    response = _JavaResponse(payload)
    set_cookie = response.headers.get("Set-Cookie") or response.headers.get("set-cookie")
    if set_cookie and cookies is not None:
        for item in str(set_cookie).split(","):
            pair = item.split(";", 1)[0].strip()
            if "=" in pair:
                key, value = pair.split("=", 1)
                cookies.set(key.strip(), value.strip())
    return response

_JAVA_FALLBACK_STATUS = (403, 429, 495, 496, 497, 525, 526, 527)

def _is_local_file_url(url):
    try:
        u = parse.urlparse(str(url))
    except Exception:
        return False
    return u.scheme == "http" and u.hostname in ("127.0.0.1", "localhost") and u.path.startswith("/file/")

if not getattr(_session_request, "_tvbox_java_http_fallback", False):
    def _tvbox_session_request(self, method, url, **kwargs):
        # 本机 /file/ 必须带进程令牌，令牌只由 Java OkHttp 拦截器加；
        # Python requests 直连会被 403 且响应体为空，下载到的 py 是空文件
        # （module has no attribute 'Spider'），故回环 /file/ 一律走 Java 层。
        if _PythonHttp is not None and not kwargs.get("stream") and _is_local_file_url(url):
            return _java_request(self, method, url, kwargs)
        if _PythonHttp is None or not str(url).lower().startswith("https://") or kwargs.get("stream"):
            return _session_request(self, method, url, **kwargs)
        try:
            response = _session_request(self, method, url, **kwargs)
            if response.status_code not in _JAVA_FALLBACK_STATUS:
                return response
        except requests.RequestException:
            response = None
        fallback = _java_request(self, method, url, kwargs)
        return fallback if response is None or fallback.status_code < response.status_code else response
    _tvbox_session_request._tvbox_java_http_fallback = True
    requests.sessions.Session.request = _tvbox_session_request

PLUGIN_DOWNLOAD_TIMEOUT = 20

def createFile(file_path):
    if os.path.exists(file_path) is False:
        os.makedirs(file_path)

def redirectResponse(tUrl):
  rsp = requests.get(tUrl, allow_redirects=False, verify=False, timeout=PLUGIN_DOWNLOAD_TIMEOUT)
  if 'Location' in rsp.headers:
    return redirectResponse(rsp.headers['Location'])
  else:
    return rsp

def _copy_local_file(name, url):
    # 本机 /file/ 源文件就在共享存储里（Shiguang/sources 等），直读复制，
    # 不经回环 HTTP：令牌/代理/VPN 任一环节出问题都会让 py 下载成空文件。
    # 空缓存副本会被这里原子覆盖，用户无需清数据或重新导入。
    if not _is_local_file_url(url):
        return False
    rel = parse.unquote(parse.urlparse(str(url)).path[len('/file/'):])
    if not rel or rel.startswith('/') or '..' in rel.split('/'):
        return False
    for root in ('/storage/emulated/0/', '/sdcard/'):
        src = root + rel
        try:
            if os.path.isfile(src) and os.path.getsize(src) > 0:
                tmp = name + '.tmp'
                with open(src, 'rb') as fsrc, open(tmp, 'wb') as fdst:
                    while True:
                        chunk = fsrc.read(65536)
                        if not chunk:
                            break
                        fdst.write(chunk)
                if os.path.getsize(tmp) > 0:
                    os.replace(tmp, name)
                    print(url + ' (direct local copy)')
                    return True
                os.remove(tmp)
        except Exception:
            pass
    return False

def downloadFile(name,url):
    try:
        if _copy_local_file(name, url):
            return
        rsp = redirectResponse(url)
        # 非 200/空响应绝不落盘：写空文件会让 loadFromDisk 报
        # module has no attribute 'Spider'，且覆盖掉之前能用的缓存副本
        if rsp.status_code != 200 or not rsp.content:
            print(name + ' download failed status=' + str(rsp.status_code))
            print(url)
            # 旧空缓存一并清掉，下次加载重新下载，不卡在无 Spider 的空文件上
            try:
                if os.path.isfile(name) and os.path.getsize(name) == 0:
                    os.remove(name)
            except Exception:
                pass
            return
        with open(name,'wb') as f:
            f.write(rsp.content)
        print(url)
    except:
        print(name + ' =======================================> error')
        print(url)

def downloadPlugin(basePath,url):
    createFile(basePath)
    name = url.split('/')[-1].split('.')[0]
    pyName = ''
    if url.startswith('file://'):
        pyName = url.replace('file://','')
    else:
        pyName = basePath + name+'.py'
        downloadFile(pyName,url)
    sPath = gParam['SpiderPath']
    sPath[name] = pyName
    sParam = gParam['SpiderParam']
    paramList = parse.parse_qs(parse.urlparse(url).query).get('extend')
    if paramList == None:
        paramList = ['']
    sParam[name] = paramList[0]
    return pyName

def registerPluginAlias(alias,fileName):
    if alias == None or alias == '':
        return
    name = fileName.split('/')[-1].split('.')[0]
    sPath = gParam['SpiderPath']
    sPath[alias] = fileName
    sParam = gParam['SpiderParam']
    sParam[alias] = sParam[name] if name in sParam.keys() else ''

def loadFromDisk(fileName):
    name = fileName.split('/')[-1].split('.')[0]
    spList = gParam['SpiderList']
    # 插件文件被替换后要重新 import：不清 sys.modules 会一直拿到老代码
    sys.modules.pop(name, None)
    sp = SourceFileLoader(name, fileName).load_module().Spider()
    spList[name] = sp
    return spList[name]

def str2json(content):
    return json.loads(content)

def getDependenceList(ru):
    get_dependence = getattr(ru, 'getDependence', None)
    if callable(get_dependence):
        result = get_dependence()
        return result if result is not None else []
    return []

def setExtendInfo(ru, extend):
    setter = getattr(ru, 'setExtendInfo', None)
    if callable(setter):
        setter(extend)
    else:
        setattr(ru, 'extend', extend)

gParam = {
    "SpiderList":{},
    "SpiderPath":{},
    "SpiderParam":{}
}

def getDependence(ru):
    return getDependenceList(ru)

def bindHost(ru, siteKey, baseDir):
    # Inject new-style host tools (self.net/local/js/dialog) before
    # init() runs; old-style spiders just gain unused attributes.
    from runtime.host import bind
    bind(ru, siteKey or '', baseDir or None)
    return ru

def getName(ru):
    result = ru.getName()
    return result

def init(ru,extend):
    spoList = []
    spList = gParam['SpiderList']
    sPath = gParam['SpiderPath']
    sParam = gParam['SpiderParam']
    for key in getDependenceList(ru):
        sp = None
        if key in spList.keys():
            sp = spList[key]
        elif key in sPath.keys():
            sp = loadFromDisk(sPath[key])
        if sp != None:
            setExtendInfo(sp, sParam[key])
            for attr in ('net', 'local', 'js', 'dialog', 'siteKey'):
                if hasattr(ru, attr):
                    setattr(sp, attr, getattr(ru, attr))
            spoList.append(sp)
    setExtendInfo(ru, extend)
    ru.init(spoList if len(spoList) > 0 else extend)

def homeContent(ru,filter):
    result = ru.homeContent(filter)
    formatJo = json.dumps(result,ensure_ascii=False)
    return formatJo

def homeVideoContent(ru):
    result = ru.homeVideoContent()
    formatJo = json.dumps(result,ensure_ascii=False)
    return formatJo

def categoryContent(ru,tid, pg, filter, extend):
    result = ru.categoryContent(tid, pg, filter, str2json(extend))
    formatJo = json.dumps(result,ensure_ascii=False)
    return formatJo

def detailContent(ru,array):
    result = ru.detailContent(str2json(array))
    formatJo = json.dumps(result,ensure_ascii=False)
    return formatJo

def callExtension(ru, method, args):
    payload = json.loads(args)
    target = getattr(ru, method)
    if method in ('commentContent', 'comment'):
        result = target(payload.get('ids', []), str(payload.get('pg', 1)))
    else:
        result = target(payload)
    return result if isinstance(result, str) else json.dumps(result, ensure_ascii=False)

def playerContent(ru,flag,id,vipFlags):
    result = ru.playerContent(flag,id,str2json(vipFlags))
    formatJo = json.dumps(result,ensure_ascii=False)
    return formatJo

def liveContent(ru,url):
    result = ru.liveContent(url)
    return result

def searchContent(ru,key,quick,pg="1"):
    try:
        result = ru.searchContent(key,quick,pg)
    except TypeError:
        # 老源只写了 (key, quick) 两参：退回两参调用，翻页拿不到但不报错
        result = ru.searchContent(key,quick)
    formatJo = json.dumps(result,ensure_ascii=False)
    return formatJo

def localProxy(ru,param):
    # New-style spiders implement proxy(params); old ones localProxy.
    # base.Spider.proxy() already falls back to localProxy, and a
    # spider overriding only localProxy keeps working either way.
    params = str2json(param)
    method = getattr(ru, 'proxy', None)
    if callable(method):
        return method(params)
    return ru.localProxy(params)

def destroy(ru):
    try:
        dialog = getattr(ru, 'dialog', None)
        if dialog is not None and hasattr(dialog, 'close'):
            dialog.close()
    finally:
        ru.destroy()

def run():
    pass

if __name__ == '__main__':
    run()

def subtitleCall(fileName, method, requestJson, configJson):
    # 内置在线字幕源（紫映六源同协议）：Spider.init(config)/search(request)/resolve(request)
    # 每次调用独立加载模块，不进 SpiderList，避免与站源同名冲突；下载落盘路径由源自己决定
    # （源文件同目录），调用方把源文件放在可写目录。
    name = 'subtitle_' + os.path.splitext(os.path.basename(fileName))[0]
    sys.modules.pop(name, None)
    spider = SourceFileLoader(name, fileName).load_module().Spider()
    try:
        spider.init(json.loads(configJson) if configJson else {})
        result = getattr(spider, method)(json.loads(requestJson) if requestJson else {})
        return json.dumps(result, ensure_ascii=False)
    finally:
        try:
            spider.destroy()
        except Exception:
            pass
