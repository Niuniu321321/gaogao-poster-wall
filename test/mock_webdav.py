#!/usr/bin/env python3
"""Tiny mock WebDAV: serves a fake library tree for PROPFIND parsing tests."""
import sys
from http.server import BaseHTTPRequestHandler, HTTPServer
from urllib.parse import quote, unquote

TREE = {
    "/dav": ["电影"],
    "/dav/电影": ["示例片"],
    "/dav/电影/示例片": ["movie.mp4", "poster.jpg", "movie.nfo"],
}

def multistatus(path):
    rows = []
    def resp(href, is_dir):
        rt = "<D:resourcetype><D:collection/></D:resourcetype>" if is_dir else "<D:resourcetype/>"
        return (f"<D:response><D:href>{quote(href)}</D:href><D:propstat><D:prop>{rt}"
                f"<D:getlastmodified>Wed, 17 Dec 2026 01:00:00 GMT</D:getlastmodified>"
                f"</D:prop></D:propstat></D:response>")
    rows.append(resp(path + "/", True))
    for name in TREE.get(path, []):
        child = path + "/" + name
        rows.append(resp(child + ("/" if child in TREE else ""), child in TREE))
    return ('<?xml version="1.0"?><D:multistatus xmlns:D="DAV:">'
            + "".join(rows) + "</D:multistatus>").encode()

class H(BaseHTTPRequestHandler):
    def log_message(self, *a): pass
    def do_PROPFIND(self):
        import base64
        expect = "Basic " + base64.b64encode(b"davuser:testpass").decode()
        if self.headers.get("Authorization") != expect:
            self.send_response(401); self.send_header("Content-Length", "0")
            self.end_headers(); return
        path = unquote(self.path).rstrip("/") or "/dav"
        if path == "/dav/redir":
            self.send_response(301); self.send_header("Location", "/dav/")
            self.send_header("Content-Length", "0"); self.end_headers(); return
        if path not in TREE:
            self.send_response(404); self.send_header("Content-Length", "0")
            self.end_headers(); return
        body = multistatus(path)
        self.send_response(207)
        self.send_header("Content-Type", "application/xml; charset=utf-8")
        if path == "/dav/电影/示例片":  # chunked variant
            self.send_header("Transfer-Encoding", "chunked")
            self.end_headers()
            for i in range(0, len(body), 64):
                chunk = body[i:i + 64]
                self.wfile.write(b"%x\r\n%s\r\n" % (len(chunk), chunk))
            self.wfile.write(b"0\r\n\r\n")
        else:
            self.send_header("Content-Length", str(len(body)))
            self.end_headers(); self.wfile.write(body)
    def do_GET(self):
        self.send_response(200); self.end_headers(); self.wfile.write(b"dummy")

if __name__ == "__main__":
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 18080
    HTTPServer(("127.0.0.1", port), H).serve_forever()
