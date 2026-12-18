# Runner: loads a user-added py spider file and calls its interface,
# returning TVBox-shaped JSON strings for the Java side.
# Source prints are suppressed (some sources print tokens).
import contextlib
import hashlib
import importlib.util
import io
import json
import os
import sys

_cache = {}  # key -> (mtime, spider instance)
_net_log = []  # last upstream request outcomes, for empty-list diag


def _patch_requests():
    """Record last request status/error (sources swallow exceptions and
    return empty lists with no log), retry connection errors once, and
    floor the connect timeout (some sources use 5s, too tight on
    mobile networks)."""
    try:
        import requests
    except Exception:
        return
    if getattr(requests.Session, "_gaogao_patched", False):
        return
    orig = requests.Session.request

    def request(self, method, url, **kw):
        t = kw.get("timeout")
        if isinstance(t, (int, float)):
            kw["timeout"] = max(float(t), 15.0)
        elif isinstance(t, tuple) and t:
            kw["timeout"] = (max(float(t[0]), 10.0),) + tuple(t[1:])
        elif t is None:
            kw["timeout"] = (10, 25)
        last = None
        for attempt in range(2):
            try:
                r = orig(self, method, url, **kw)
                _net_log.append("%s %s -> %s" % (method, _host(url), r.status_code))
                del _net_log[:-4]
                return r
            except Exception as e:
                last = e
                _net_log.append("%s %s -> %s" % (method, _host(url), type(e).__name__))
                del _net_log[:-4]
        raise last

    requests.Session.request = request
    requests.Session._gaogao_patched = True


def _host(url):
    try:
        from urllib.parse import urlparse
        return urlparse(str(url)).netloc or str(url)[:40]
    except Exception:
        return str(url)[:40]


def _load(key, path, ext):
    mtime = os.path.getmtime(path)
    hit = _cache.get(key)
    if hit and hit[0] == mtime:
        return hit[1]
    mod_name = "gaogao_src_" + hashlib.md5(
        (key + path).encode("utf-8")).hexdigest()[:12]
    spec = importlib.util.spec_from_file_location(mod_name, path)
    mod = importlib.util.module_from_spec(spec)
    sys.modules[mod_name] = mod
    with contextlib.redirect_stdout(io.StringIO()):
        spec.loader.exec_module(mod)
        spider = mod.Spider()
        try:
            spider.init(ext or "")
        except TypeError:
            spider.init()
    _cache[key] = (mtime, spider)
    return spider


def _norm(result):
    if result is None:
        return {}
    if isinstance(result, str):
        try:
            return json.loads(result)
        except Exception:
            return {}
    return result


def _diag(action, captured):
    """Short, token-free summary of what the source printed, for the
    empty-list diagnostic line. Long token-like runs are masked."""
    import re
    lines = [ln.strip() for ln in (captured or "").splitlines() if ln.strip()]
    tail = ""
    for ln in reversed(lines):
        if any(k in ln for k in ("失败", "错误", "异常", "error", "Error",
                                 "Exception", "HTTP")):
            tail = ln
            break
    if not tail and lines:
        tail = lines[-1]
    tail = re.sub(r"[A-Za-z0-9._\-+/=]{24,}", "<…>", tail)[:160]
    net = "；最近请求：" + "，".join(_net_log[-2:]) if _net_log else ""
    return action + " 返回 0 条" + ("；源日志：" + tail if tail else "") + net


def call(key, path, ext, action, args_json):
    """Returns a JSON string. Raises on source errors (Java shows it)."""
    args = json.loads(args_json or "{}")
    _patch_requests()
    del _net_log[:]
    spider = _load(key, path, ext)
    buf = io.StringIO()
    with contextlib.redirect_stdout(buf):
        if action == "home":
            result = spider.homeContent(True)
            try:
                videos = spider.homeVideoContent()
                if isinstance(videos, dict) and videos.get("list"):
                    result = dict(result or {})
                    result["list"] = videos["list"]
            except Exception:
                pass
        elif action == "category":
            result = spider.categoryContent(
                str(args.get("tid", "")), int(args.get("pg", 1)),
                True, args.get("extend") or {})
        elif action == "detail":
            result = spider.detailContent([str(args.get("id", ""))])
        elif action == "search":
            result = spider.searchContent(
                str(args.get("key", "")), False, int(args.get("pg", 1)))
        elif action == "player":
            result = spider.playerContent(
                str(args.get("flag", "")), str(args.get("id", "")), [])
        else:
            raise ValueError("unknown action " + action)
    result = _norm(result)
    if isinstance(result, dict) and not result.get("list"):
        result["_diag"] = _diag(action, buf.getvalue())
    return json.dumps(result, ensure_ascii=False, default=str)


def release():
    _cache.clear()
    import gc
    gc.collect()
    return "released"


def ping():
    import Crypto
    import requests
    import bs4
    import lxml.etree
    import pyquery
    out = "python-ok requests=" + requests.__version__ \
        + " crypto=" + Crypto.__version__ + " bs4=" + bs4.__version__ \
        + " lxml=" + lxml.etree.__version__
    try:
        import cryptography
        out += " cryptography=" + cryptography.__version__
    except Exception as e:
        out += " cryptography=MISSING(" + str(e) + ")"
    return out
