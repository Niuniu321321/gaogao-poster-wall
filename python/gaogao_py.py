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


def call(key, path, ext, action, args_json):
    """Returns a JSON string. Raises on source errors (Java shows it)."""
    args = json.loads(args_json or "{}")
    spider = _load(key, path, ext)
    with contextlib.redirect_stdout(io.StringIO()):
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
    return json.dumps(_norm(result), ensure_ascii=False, default=str)


def ping():
    import Crypto
    import requests
    import bs4
    return "python-ok requests=" + requests.__version__ \
        + " crypto=" + Crypto.__version__ + " bs4=" + bs4.__version__
