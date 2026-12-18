# Minimal base.spider shim, written from the public spider interface
# (homeContent / categoryContent / detailContent / searchContent /
# playerContent + fetch/post/html helpers). User-added py sources
# subclass Spider and override the business methods; this base only
# provides HTTP helpers and empty lifecycle defaults.
import hashlib
import json as _json

import requests
from bs4 import BeautifulSoup


class _Html:
    """Tiny wrapper so sources can do self.html(text).xpath/css-ish
    lookups without lxml. css() returns element texts (or attr)."""

    def __init__(self, text):
        self.soup = BeautifulSoup(text or "", "html.parser")

    def css(self, selector, attr=None):
        out = []
        for el in self.soup.select(selector):
            out.append(el.get(attr) if attr else el.get_text(strip=True))
        return out

    def xpath(self, expr):
        # No lxml in phase 1; xpath sources will fail loudly here
        # instead of silently returning wrong data.
        raise NotImplementedError("xpath 暂不支持（未打包 lxml）")


class Spider:
    def __init__(self):
        self.name = ""
        self.header = {
            "User-Agent": "Mozilla/5.0 (Linux; Android 13) "
                          "AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36"
        }
        self.config = {}
        self.extend = ""
        self._session = requests.Session()

    # ---- lifecycle / business defaults (sources override) ----
    def getName(self):
        return self.name

    def init(self, extend=""):
        self.extend = extend or ""

    def destroy(self):
        pass

    def homeContent(self, filter):
        return {"class": [], "filters": {}}

    def homeVideoContent(self):
        return {"list": []}

    def categoryContent(self, tid, pg, filter, extend):
        return {"list": [], "page": int(pg), "pagecount": 1, "total": 0}

    def detailContent(self, ids):
        return {"list": []}

    def searchContent(self, key, quick, pg=1):
        return {"list": [], "page": int(pg), "pagecount": 1, "total": 0}

    def playerContent(self, flag, id, vipFlags):
        return {"parse": 0, "playUrl": "", "url": ""}

    def localProxy(self, params):
        return None

    def isVideoFormat(self, url):
        return any((url or "").lower().split("?")[0].endswith(e)
                   for e in (".m3u8", ".mp4", ".mkv", ".ts", ".flv"))

    def manualVideoCheck(self):
        return False

    def action(self, action):
        return ""

    def getDependence(self):
        return []

    # ---- HTTP helpers ----
    # Many sources override __init__ without super().__init__(), so
    # _session/header may never be set; create them lazily instead of
    # assuming the base constructor ran.
    def _get_session(self):
        s = self.__dict__.get("_session")
        if s is None:
            s = requests.Session()
            self.__dict__["_session"] = s
        return s

    def _base_headers(self):
        h = self.__dict__.get("header")
        return dict(h) if isinstance(h, dict) else {
            "User-Agent": "Mozilla/5.0 (Linux; Android 13) "
                          "AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36"
        }

    def fetch(self, url, headers=None, cookies=None, timeout=15, **kw):
        h = self._base_headers()
        if headers:
            h.update(headers)
        return self._get_session().get(url, headers=h, cookies=cookies,
                                       timeout=timeout, **kw)

    def post(self, url, headers=None, data=None, json=None,
             cookies=None, timeout=15, **kw):
        h = self._base_headers()
        if headers:
            h.update(headers)
        return self._get_session().post(url, headers=h, data=data, json=json,
                                        cookies=cookies, timeout=timeout, **kw)

    def html(self, text):
        return _Html(text)

    # ---- misc helpers some sources expect on the base ----
    def md5(self, text):
        return hashlib.md5(str(text).encode("utf-8")).hexdigest()

    def log(self, *args):
        pass  # runner suppresses source prints; keep logs out of logcat
