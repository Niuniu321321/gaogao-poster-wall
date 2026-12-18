package com.niu.posterwall;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Localhost playback proxy for online sources.
 *
 * Android MediaPlayer only sends setDataSource() headers on the first
 * request; HLS segment/key requests go out bare, and CDNs that check
 * User-Agent/Referer answer 403 (py sources commonly return such
 * headers). This proxy fetches playlist + segments itself with the
 * source's headers and rewrites playlist URLs back through itself,
 * so every upstream request carries the headers.
 */
public class PlayProxy {
    private static ServerSocket server;
    private static int port = -1;
    private static volatile Map<String, String> headers = new LinkedHashMap<>();
    static volatile int lastStatus = 0;
    static volatile String lastHost = "";
    private static final ExecutorService POOL = Executors.newCachedThreadPool();
    // Small segment cache: MediaPlayer re-requests segments on seek /
    // buffering retry; serving from memory avoids re-hitting a slow CDN.
    private static final java.util.LinkedHashMap<String, byte[]> SEG_CACHE =
            new java.util.LinkedHashMap<>(16, 0.75f, true);
    private static long segCacheBytes = 0;
    private static final long SEG_CACHE_MAX = 64L * 1024 * 1024;

    /** Wrap an online play URL; returns proxy URL (or original on failure). */
    public static synchronized String wrap(String url, Map<String, String> hdrs) {
        try {
            headers = hdrs == null ? new LinkedHashMap<>() : new LinkedHashMap<>(hdrs);
            lastStatus = 0; lastHost = hostOf(url);
            ensureServer();
            return "http://127.0.0.1:" + port + "/p?u="
                    + URLEncoder.encode(url, "UTF-8");
        } catch (Exception e) {
            return url;
        }
    }

    static String hostOf(String url) {
        try { return new URL(url).getHost(); } catch (Exception e) { return ""; }
    }

    private static void ensureServer() throws Exception {
        if (server != null && !server.isClosed()) return;
        server = new ServerSocket(0, 50, java.net.InetAddress.getByName("127.0.0.1"));
        port = server.getLocalPort();
        Thread t = new Thread(() -> {
            while (server != null && !server.isClosed()) {
                try {
                    Socket s = server.accept();
                    POOL.execute(() -> handle(s));
                } catch (Exception ignored) { break; }
            }
        }, "play-proxy");
        t.setDaemon(true);
        t.start();
    }

    private static void handle(Socket s) {
        try {
            s.setSoTimeout(30000);
            BufferedReader in = new BufferedReader(new InputStreamReader(
                    s.getInputStream(), StandardCharsets.ISO_8859_1));
            String line = in.readLine();
            if (line == null) { s.close(); return; }
            String[] parts = line.split(" ");
            String path = parts.length > 1 ? parts[1] : "";
            String range = null;
            String h;
            while ((h = in.readLine()) != null && !h.isEmpty()) {
                if (h.toLowerCase().startsWith("range:"))
                    range = h.substring(6).trim();
            }
            String target = null;
            int qi = path.indexOf("u=");
            if (qi >= 0) target = URLDecoder.decode(path.substring(qi + 2), "UTF-8");
            OutputStream out = s.getOutputStream();
            if (target == null || !(target.startsWith("http://") || target.startsWith("https://"))) {
                writeHead(out, 400, "text/plain", -1, null);
                s.close(); return;
            }
            fetch(target, range, out);
            out.flush();
            s.close();
        } catch (Exception ignored) {
            try { s.close(); } catch (Exception ignored2) {}
        }
    }

    private static void fetch(String target, String range, OutputStream out) throws Exception {
        boolean playlistUrl = isPlaylist(target, null);
        if (!playlistUrl && range == null) {
            byte[] hit;
            synchronized (SEG_CACHE) { hit = SEG_CACHE.get(target); }
            if (hit != null) {
                writeHead(out, 200, "video/mp2t", hit.length, null);
                out.write(hit);
                return;
            }
        }
        HttpURLConnection c = open(target, playlistUrl ? null : range);
        int code = c.getResponseCode();
        if ((code == 400 || code == 403) && range != null) {
            // Some CDNs 400 on Range for playlists/segments; retry plain.
            c.disconnect();
            c = open(target, null);
            code = c.getResponseCode();
            range = null;
        }
        lastStatus = code;
        lastHost = hostOf(target);
        String ctype = c.getContentType();
        boolean playlist = isPlaylist(target, ctype);
        if (code >= 400) {
            writeHead(out, code, "text/plain", 0, null);
            return;
        }
        InputStream in = c.getInputStream();
        if (playlist) {
            String text = readAll(in);
            String base = c.getURL().toString();
            String rewritten = rewritePlaylist(text, base, port);
            byte[] body = rewritten.getBytes(StandardCharsets.UTF_8);
            writeHead(out, 200, "application/vnd.apple.mpegurl", body.length, null);
            out.write(body);
            return;
        }
        String cr = c.getHeaderField("Content-Range");
        long len = c.getContentLengthLong();
        boolean cacheable = range == null && code == 200 && len > 0 && len <= 8_000_000;
        writeHead(out, code, ctype == null ? "application/octet-stream" : ctype,
                len, cr);
        byte[] buf = new byte[65536];
        int n;
        ByteArrayOutputStream copy = cacheable ? new ByteArrayOutputStream() : null;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
            if (copy != null) copy.write(buf, 0, n);
        }
        if (copy != null && copy.size() == len) {
            synchronized (SEG_CACHE) {
                byte[] old = SEG_CACHE.put(target, copy.toByteArray());
                segCacheBytes += copy.size() - (old == null ? 0 : old.length);
                while (segCacheBytes > SEG_CACHE_MAX && !SEG_CACHE.isEmpty()) {
                    Map.Entry<String, byte[]> eldest =
                            SEG_CACHE.entrySet().iterator().next();
                    segCacheBytes -= eldest.getValue().length;
                    SEG_CACHE.remove(eldest.getKey());
                }
            }
        }
    }

    private static HttpURLConnection open(String target, String range) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(target).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setInstanceFollowRedirects(true);
        for (Map.Entry<String, String> e : headers.entrySet())
            c.setRequestProperty(e.getKey(), e.getValue());
        if (range != null) c.setRequestProperty("Range", range);
        return c;
    }

    public static boolean isPlaylist(String url, String ctype) {
        if (ctype != null && ctype.toLowerCase().contains("mpegurl")) return true;
        String u = url.toLowerCase();
        int q = u.indexOf('?');
        if (q > 0) u = u.substring(0, q);
        return u.endsWith(".m3u8") || u.endsWith(".m3u");
    }

    private static final Pattern URI_ATTR = Pattern.compile("URI=\"([^\"]+)\"");

    /** Rewrite segment/key/map URLs in an HLS playlist through the proxy. */
    public static String rewritePlaylist(String text, String baseUrl, int proxyPort) {
        StringBuilder sb = new StringBuilder();
        for (String raw : text.split("\n", -1)) {
            String line = raw.trim();
            if (line.isEmpty()) { sb.append(raw).append('\n'); continue; }
            if (line.startsWith("#")) {
                Matcher m = URI_ATTR.matcher(line);
                StringBuffer buf = new StringBuffer();
                while (m.find()) {
                    String abs = absolutize(baseUrl, m.group(1));
                    m.appendReplacement(buf, Matcher.quoteReplacement(
                            "URI=\"" + proxyUrl(abs, proxyPort) + "\""));
                }
                m.appendTail(buf);
                sb.append(buf).append('\n');
            } else {
                sb.append(proxyUrl(absolutize(baseUrl, line), proxyPort)).append('\n');
            }
        }
        return sb.toString();
    }

    static String absolutize(String base, String ref) {
        try { return new URL(new URL(base), ref).toString(); }
        catch (Exception e) { return ref; }
    }

    static String proxyUrl(String url, int proxyPort) {
        try {
            return "http://127.0.0.1:" + proxyPort + "/p?u="
                    + URLEncoder.encode(url, "UTF-8");
        } catch (Exception e) { return url; }
    }

    private static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n, total = 0;
        while ((n = in.read(buf)) > 0) {
            total += n;
            if (total > 4_000_000) break;
            bos.write(buf, 0, n);
        }
        return bos.toString("UTF-8");
    }

    private static void writeHead(OutputStream out, int code, String ctype,
                                  long len, String contentRange) throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("HTTP/1.1 ").append(code).append(code == 206 ? " Partial Content" : " OK").append("\r\n");
        sb.append("Content-Type: ").append(ctype).append("\r\n");
        if (len >= 0) sb.append("Content-Length: ").append(len).append("\r\n");
        if (contentRange != null) sb.append("Content-Range: ").append(contentRange).append("\r\n");
        sb.append("Accept-Ranges: bytes\r\nConnection: close\r\n\r\n");
        out.write(sb.toString().getBytes(StandardCharsets.ISO_8859_1));
    }
}
