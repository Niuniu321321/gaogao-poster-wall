package com.niu.posterwall;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import javax.net.ssl.SSLSocketFactory;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure-Java logic (no Android deps) so it can be unit-tested on desktop JVM. */
public class Core {
    public static class Entry {
        public String href;       // decoded path or full URL as returned
        public boolean isDir;
        public long modified;
        public long size;
        public String name() {
            String h = href;
            while (h.endsWith("/")) h = h.substring(0, h.length() - 1);
            int i = h.lastIndexOf('/');
            return i >= 0 ? h.substring(i + 1) : h;
        }
    }

    public static class Item {
        public String title = "", year = "", plot = "", category = "未分类";
        public String videoUrl = "", posterUrl = "", fileName = "", nfoUrl = "";
        public String backdropUrl = "", logoUrl = ""; // fanart/backdrop + logo sidecars (v0.7.9)
        /** Anti-hotlink headers for an online poster (empty for local). */
        public Map<String, String> posterHeaders;
        public String posterReferer = ""; // site origin, anti-hotlink
        public String srcId = "", srcName = ""; // which WebDAV source it came from
        // .nfo extras; actors/genres are \u0001-joined lists
        public String actors = "", genres = "", rating = "", runtime = "";
        public String subtitleUrl = "", subtitleName = "";
        public boolean nfoChecked; // .nfo already read (even if it had no actor)
        public long modified;
        public long size;
        public long nfoSize;     // .nfo file size at last read (0 = unknown)
        public long nfoModified; // .nfo mtime at last read (0 = unknown)
        public boolean demo;
        public int demoSeed;
    }

    private static final Set<String> VIDEO_EXT = new HashSet<>(Arrays.asList(
            "mp4", "mkv", "avi", "mov", "m4v", "m4p", "mp4v", "ts", "m2ts", "mts",
            "m2v", "tp", "trp", "tod", "mod", "evo", "vob", "webm", "ogv", "ogm",
            "rm", "rmvb", "flv", "f4v", "3gp", "3g2", "wmv", "wm", "asf",
            "divx", "mpg", "mpeg", "iso", "img", "strm"));
    // Sidecar files that sit next to videos; excluded from the
    // "unrecognised extension" diagnostic so it surfaces real unknowns.
    private static final Set<String> SIDECAR_EXT = new HashSet<>(Arrays.asList(
            "jpg", "jpeg", "png", "webp", "gif", "bmp", "nfo", "srt", "ass",
            "ssa", "sub", "idx", "txt", "xml", "json", "sfv", "md5", "url"));
    public static boolean isSidecar(String name) { return SIDECAR_EXT.contains(ext(name)); }

    // Large-library scan guards (v0.4.4). Old caps (4000 dirs / 8000 items /
    // depth 5, all silent) were far too small for a 2000+ movie library
    // where every film has its own folder. These are runaway protection
    // only; hitting one is reported in progress + summary, never silent.
    public static final int MAX_SCAN_DIRS = 30000;
    public static final int MAX_SCAN_ITEMS = 30000;
    public static final int MAX_SCAN_DEPTH = 10;
    public static boolean scanDepthAllowed(int depth) { return depth <= MAX_SCAN_DEPTH; }

    /** Human failure bucket for a PROPFIND HTTP status. */
    public static String failReasonHttp(int code) {
        if (code == 401) return "HTTP 401 未授权";
        if (code == 403) return "HTTP 403 被拒绝";
        if (code == 404) return "HTTP 404 找不到";
        if (code == 429) return "HTTP 429 限流";
        if (code >= 500) return "HTTP " + code + " 服务端错误";
        return "HTTP " + code;
    }
    /** Human failure bucket for a transport exception. */
    public static String failReasonException(Exception ex) {
        String m = ex == null ? "" : String.valueOf(ex.getMessage());
        String c = ex == null ? "" : ex.getClass().getSimpleName();
        if (c.contains("SocketTimeout") || m.contains("timed out") || m.contains("超时"))
            return "超时";
        if (c.contains("UnknownHost")) return "域名解析失败";
        if (c.contains("Connect")) return "连接失败";
        if (c.contains("SSL")) return "SSL 失败";
        if (m.startsWith("HTTP ")) return m;
        return "其他错误";
    }
    /** True when sub-folder failures look systemic, not a few bad dirs. */
    public static boolean systemicFailure(int dirsOk, int dirsFailed, int videos) {
        if (dirsFailed <= 0) return false;
        if (videos == 0) return true;
        return dirsFailed >= 5 && dirsFailed > dirsOk;
    }
    /** "ext×n、ext×n" top counts, for diagnostics (extensions only). */
    public static String topCounts(Map<String, Integer> counts, int limit, boolean dotExt) {
        List<Map.Entry<String, Integer>> list = new ArrayList<>(counts.entrySet());
        list.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(limit, list.size()); i++) {
            if (i > 0) sb.append("、");
            String k = list.get(i).getKey();
            if (dotExt && !k.startsWith("(")) sb.append('.');
            sb.append(k).append('×').append(list.get(i).getValue());
        }
        return sb.toString();
    }

    public static String ext(String name) {
        int i = name.lastIndexOf('.');
        return i > 0 ? name.substring(i + 1).toLowerCase(Locale.ROOT) : "";
    }
    public static boolean isVideo(String name) { return VIDEO_EXT.contains(ext(name)); }
    /** Disc images: catalogued like videos, but the native player can't play them. */
    public static boolean isIso(String name) {
        String e = ext(name);
        return e.equals("iso") || e.equals("img");
    }
    public static String baseName(String name) {
        int i = name.lastIndexOf('.');
        return i > 0 ? name.substring(0, i) : name;
    }

    /** Tolerant PROPFIND multistatus parser (regex based, namespace agnostic). */
    public static List<Entry> parsePropfind(String xml) {
        List<Entry> out = new ArrayList<>();
        if (xml == null) return out;
        Matcher rm = Pattern.compile("(?is)<(?:[^:>/]+:)?response\\b[^>]*>(.*?)</(?:[^:>/]+:)?response\\s*>").matcher(xml);
        while (rm.find()) {
            String block = rm.group(1);
            Matcher hm = Pattern.compile("(?is)<(?:[^:>/]+:)?href\\b[^>]*>(.*?)</(?:[^:>/]+:)?href\\s*>").matcher(block);
            if (!hm.find()) continue;
            Entry e = new Entry();
            e.href = decodePath(unescapeXml(hm.group(1).trim()));
            Matcher cm = Pattern.compile("(?is)<(?:[^:>/]+:)?getcontenttype\\b[^>]*>(.*?)</(?:[^:>/]+:)?getcontenttype\\s*>").matcher(block);
            String ctype = cm.find() ? cm.group(1).trim().toLowerCase(Locale.ROOT) : "";
            e.isDir = Pattern.compile("(?is)<(?:[^:>/]+:)?collection\\b").matcher(block).find()
                    || e.href.endsWith("/")
                    || ctype.contains("directory") || ctype.contains("httpd/unix-directory");
            Matcher lm = Pattern.compile("(?is)<(?:[^:>/]+:)?getlastmodified\\b[^>]*>(.*?)</(?:[^:>/]+:)?getlastmodified\\s*>").matcher(block);
            if (lm.find()) e.modified = parseHttpDate(lm.group(1).trim());
            Matcher sm = Pattern.compile("(?is)<(?:[^:>/]+:)?getcontentlength\\b[^>]*>(\\d+)").matcher(block);
            if (sm.find()) { try { e.size = Long.parseLong(sm.group(1)); } catch (Exception ignored) {} }
            out.add(e);
        }
        return out;
    }

    public static long parseHttpDate(String s) {
        String[] fmts = {"EEE, dd MMM yyyy HH:mm:ss zzz", "yyyy-MM-dd'T'HH:mm:ss'Z'", "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'"};
        for (String f : fmts) {
            try {
                SimpleDateFormat df = new SimpleDateFormat(f, Locale.US);
                df.setTimeZone(java.util.TimeZone.getTimeZone("GMT"));
                return df.parse(s).getTime();
            } catch (Exception ignored) {}
        }
        return 0;
    }

    public static String unescapeXml(String s) {
        if (s == null) return "";
        // Numeric entities first (&#123; / &#x1F600;), &amp; last to avoid double-unescape.
        Matcher nm = Pattern.compile("&#(x[0-9a-fA-F]+|\\d+);").matcher(s);
        StringBuffer sb = new StringBuffer();
        while (nm.find()) {
            String g = nm.group(1);
            int cp;
            try { cp = g.startsWith("x") ? Integer.parseInt(g.substring(1), 16)
                    : Integer.parseInt(g); } catch (Exception e) { cp = -1; }
            String rep = (cp > 0 && cp <= 0x10FFFF)
                    ? new String(Character.toChars(cp)) : nm.group(0);
            nm.appendReplacement(sb, Matcher.quoteReplacement(rep));
        }
        nm.appendTail(sb);
        return sb.toString().replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&apos;", "'")
                .replace("&nbsp;", " ").replace("&amp;", "&");
    }

    /** Pick poster file name from sibling names, by priority. Returns null if none. */
    public static String pickPoster(String videoName, List<String> siblingNames) {
        String base = baseName(videoName);
        String[] cand = {base + "-poster.jpg", "poster.jpg", "folder.jpg", "cover.jpg",
                base + ".jpg", base + "-poster.png", "poster.png", base + ".png",
                base + "-poster.jpeg", "poster.jpeg", "folder.png", "folder.jpeg",
                "cover.png", "cover.jpeg", base + ".jpeg", "thumb.jpg",
                base + "-thumb.jpg", "thumbnail.jpg", "movie.jpg", "poster.webp",
                base + "-poster.webp"};
        for (String c : cand)
            for (String n : siblingNames)
                if (n.equalsIgnoreCase(c)) return n;
        return null;
    }

    /** Backdrop/fanart sidecar for the detail hero (v0.7.9, learned from
     *  Cinaura/Yonto local-artwork handling; own naming list). */
    public static String pickBackdrop(String videoName, List<String> siblingNames) {
        String base = baseName(videoName);
        String[] cand = {"backdrop.jpg", "fanart.jpg", base + "-backdrop.jpg",
                base + "-fanart.jpg", "backdrop.png", "fanart.png",
                base + "-backdrop.png", base + "-fanart.png",
                "backdrop.jpeg", "fanart.jpeg", "background.jpg", "art.jpg"};
        for (String c : cand)
            for (String n : siblingNames)
                if (n.equalsIgnoreCase(c)) return n;
        return null;
    }
    /** Clear-logo sidecar shown over the detail hero (v0.7.9). */
    public static String pickLogo(String videoName, List<String> siblingNames) {
        String base = baseName(videoName);
        String[] cand = {"logo.png", base + "-logo.png", "clearlogo.png",
                base + "-clearlogo.png", "logo.jpg", "clearlogo.jpg"};
        for (String c : cand)
            for (String n : siblingNames)
                if (n.equalsIgnoreCase(c)) return n;
        return null;
    }
    /** Local-artwork priority (v0.7.9): localFirst picks the local file,
     *  otherwise the online art wins; either way fall back to whichever
     *  exists (local library has no online scrape, so it stays local). */
    public static String artworkChoice(boolean localFirst, String localUrl,
                                       String onlineUrl) {
        String first = localFirst ? localUrl : onlineUrl;
        String second = localFirst ? onlineUrl : localUrl;
        if (first != null && !first.isEmpty()) return first;
        return second == null ? "" : second;
    }
    /** Detail hero art: backdrop/fanart first when local artwork is
     *  prioritised, poster first otherwise; empty when neither exists. */
    public static String heroArtUrl(boolean localFirst, String backdropUrl,
                                    String posterUrl) {
        return artworkChoice(localFirst, backdropUrl, posterUrl);
    }

    public static String pickNfo(List<String> siblingNames) {
        return pickNfo(siblingNames, "");
    }
    /** Prefer <video>.nfo, then movie.nfo, then any .nfo in the folder. */
    public static String pickNfo(List<String> siblingNames, String videoName) {
        String[] cand = {baseName(videoName) + ".nfo", "movie.nfo"};
        for (String c : cand)
            for (String n : siblingNames)
                if (n.equalsIgnoreCase(c)) return n;
        for (String n : siblingNames) if (ext(n).equals("nfo")) return n;
        return null;
    }

    // ---------- Scan speed (v0.4.3) ----------
    // Returns {dirConcurrency, nfoConcurrency, requestStaggerMs}.
    // Old scan was fully serial with a fixed sleep before EVERY request
    // (300ms 稳妥 / 150ms 正常) plus a .nfo GET per video on every scan,
    // so wall time ~= (dirs + videos) x (sleep + RTT). Now: limited
    // concurrency, request starts staggered through one gate (shared by
    // PROPFIND and .nfo GETs so the total start rate stays bounded),
    // and unchanged items skip the .nfo GET entirely (canReuseNfo).
    // 稳妥 stays serial with a wide stagger (anti-115-ban first);
    // 正常 is 3-way with an 80ms stagger (~12 starts/s max, and 429/403
    // backs off + widens the stagger for the rest of the scan).
    // Returns {dirStartConcurrency, dirMaxConcurrency, nfoConcurrency, staggerMs}.
    // 正常 starts at 3 directory workers and adapts up to 10 while requests
    // succeed slowly (CD2/115 per-directory RTT can be seconds, so 3-way
    // was only ~35 dirs/min on a 2000-film library); 429/403 cuts it back.
    // 稳妥 stays serial. .nfo reads are deferred until traversal finishes
    // either way, so they never compete with directory listing.
    public static int[] scanParams(int speed) {
        return speed == 1 ? new int[]{3, 10, 3, 50} : new int[]{1, 1, 1, 300};
    }

    // ---- Watch records (v0.4.9 visible delete entry) ----
    // Only playback progress keys; favourites/index/cache untouched.
    public static boolean isWatchRecordKey(String key) {
        return key != null && (key.startsWith("pos_") || key.startsWith("time_")
                || key.startsWith("dur_") || key.startsWith("watched_"));
    }
    /** Distinct films/episodes with any watch record, by key suffix. */
    public static int watchRecordCount(java.util.Collection<String> keys) {
        java.util.Set<String> ids = new HashSet<>();
        if (keys != null) for (String k : keys)
            if (isWatchRecordKey(k)) ids.add(k.substring(k.indexOf('_') + 1));
        return ids.size();
    }

    // ---- .nfo backfill pacing (v0.4.9) ----
    // 2142 deferred .nfo reads at scan speed froze the phone after the
    // summary: unbounded queue, no pause, foreground contention. Pure
    // pacing decisions live here so they are unit-tested.
    public static final int NFO_BATCH_SIZE = 50;
    public static final long NFO_BATCH_MS = 5000;
    /** Flush a metadata batch by size or age; force at queue end. */
    public static boolean nfoBatchDue(int pending, long elapsedMs, boolean force) {
        return pending > 0 && (force || pending >= NFO_BATCH_SIZE
                || elapsedMs >= NFO_BATCH_MS);
    }
    /** Returns {concurrency, staggerMs, paused?1:0}. Playback and a user
     *  pause stop new requests; foreground browsing crawls at 1-way with
     *  wide stagger; background normal mode runs 2-way. Steady is 1-way. */
    public static int[] nfoRate(boolean foreground, boolean playing,
                                boolean userPaused, boolean steady) {
        if (playing || userPaused) return new int[]{0, 500, 1};
        if (steady) return new int[]{1, 300, 0};
        return foreground ? new int[]{1, 300, 0} : new int[]{2, 120, 0};
    }
    /** One directory that failed to list, kept for targeted retry. */
    public static class FailedDir {
        public String srcId = "", rel = "", reason = "";
        public int depth;
        public FailedDir() {}
        public FailedDir(String srcId, String rel, int depth, String reason) {
            this.srcId = srcId; this.rel = rel; this.depth = depth;
            this.reason = reason == null ? "" : reason;
        }
        public String key() { return srcId + "\u0001" + rel; }
    }
    /** Merge fresh failures into the kept list: same source+rel replaces,
     *  order preserved, capped so a systemic outage can't grow it forever. */
    public static List<FailedDir> mergeFailedDirs(List<FailedDir> existing,
                                                  List<FailedDir> fresh) {
        Map<String, FailedDir> byKey = new java.util.LinkedHashMap<>();
        if (existing != null) for (FailedDir d : existing)
            if (d != null && !d.rel.isEmpty()) byKey.put(d.key(), d);
        if (fresh != null) for (FailedDir d : fresh)
            if (d != null && !d.rel.isEmpty()) byKey.put(d.key(), d);
        List<FailedDir> out = new ArrayList<>(byKey.values());
        if (out.size() > 500) out = new ArrayList<>(out.subList(out.size() - 500, out.size()));
        return out;
    }
    /** Drop kept failures for sources that just completed a full scan,
     *  then merge that scan's fresh failures (retry replaces its own). */
    public static List<FailedDir> replaceFailedDirs(List<FailedDir> existing,
            java.util.Set<String> scannedSrcIds, List<FailedDir> fresh) {
        List<FailedDir> kept = new ArrayList<>();
        if (existing != null) for (FailedDir d : existing)
            if (d != null && (scannedSrcIds == null
                    || !scannedSrcIds.contains(d.srcId))) kept.add(d);
        return mergeFailedDirs(kept, fresh);
    }

    /** Pure adaptive-concurrency state machine (unit-tested). */
    public static class AdaptiveConcurrency {
        public int limit;
        private final int max;
        private int streak;
        public AdaptiveConcurrency(int start, int max) {
            this.limit = Math.max(1, start);
            this.max = Math.max(this.limit, max);
        }
        /** A directory listed OK. Ramp up only when latency is high
         *  (throughput-bound); fast servers stay at low concurrency. */
        public int onSuccess(long latencyMs) {
            if (limit >= max) return limit;
            if (latencyMs >= 800) {
                if (++streak >= 8) { streak = 0; limit++; }
            } else streak = 0;
            return limit;
        }
        /** 429/403: halve immediately, floor 2 (or 1 in steady mode). */
        public int onRateLimited() {
            streak = 0;
            limit = Math.max(max == 1 ? 1 : 2, limit / 2);
            return limit;
        }
    }

    // ---------- Scan checkpoint / resume (v0.4.7) ----------
    // A checkpoint is the whole scan job, not just one directory queue:
    // source order + config fingerprints, the current source's pending /
    // visited directories, and an opaque payload (found items, summary
    // lines, stats) owned by MainActivity. Updating the app, a process
    // kill, or a black-screen exit therefore resumes from the pending
    // queue instead of rescanning a 2000-film library from zero.
    public static class ScanDir {
        public String rel = "";
        public int depth;
        public ScanDir() {}
        public ScanDir(String rel, int depth) {
            this.rel = rel == null ? "" : rel;
            this.depth = depth;
        }
    }
    public static class ScanCheckpoint {
        public int version = 1;
        public long startedAt, updatedAt;
        public String onlyId = "";
        public int speed = 1;
        public int sourceIndex;
        public String sourceId = "", sourceName = "", fingerprint = "";
        public String mode = "pending"; // pending | infinity | bfs
        public int scannedDirs, foundItems;
        public List<String> sourceIds = new ArrayList<>();
        public Map<String, String> sourceFingerprints = new HashMap<>();
        public List<ScanDir> pendingDirs = new ArrayList<>();
        public List<ScanDir> visitedDirs = new ArrayList<>();
        public String payload = "";
    }
    /** Config identity for resume invalidation. Address (normalized),
     *  account and enabled state count; the display name does not.
     *  The password only enters as part of the SHA-256 digest. */
    public static String sourceFingerprint(String id, String url, String user,
                                           String pass, boolean enabled) {
        String raw = (id == null ? "" : id) + "\u0000"
                + normalizeRoot(url == null ? "" : url) + "\u0000"
                + (user == null ? "" : user.trim()) + "\u0000"
                + (pass == null ? "" : pass) + "\u0000" + (enabled ? "1" : "0");
        try {
            java.security.MessageDigest md =
                    java.security.MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b & 0xFF));
            return sb.toString();
        } catch (Exception e) { return ""; }
    }
    private static String ckB64(String s) {
        return java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString((s == null ? "" : s).getBytes(StandardCharsets.UTF_8));
    }
    private static String ckUnb64(String s) {
        if (s == null || s.isEmpty()) return "";
        return new String(java.util.Base64.getUrlDecoder().decode(s),
                StandardCharsets.UTF_8);
    }
    private static List<ScanDir> normalizeScanDirs(List<ScanDir> in) {
        List<ScanDir> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (in != null) for (ScanDir d : in) {
            if (d == null) continue;
            String rel = d.rel == null ? "" : d.rel;
            if (!seen.add(rel)) continue;
            int depth = Math.max(0, Math.min(MAX_SCAN_DEPTH, d.depth));
            out.add(new ScanDir(rel, depth));
        }
        return out;
    }
    /** Dedupe queues and guarantee visited is a superset of pending, so a
     *  resumed BFS never rediscovers a queued/done directory as new work. */
    public static ScanCheckpoint normalizeCheckpoint(ScanCheckpoint cp) {
        if (cp == null) return null;
        cp.pendingDirs = normalizeScanDirs(cp.pendingDirs);
        cp.visitedDirs = normalizeScanDirs(cp.visitedDirs);
        Set<String> visited = new HashSet<>();
        for (ScanDir d : cp.visitedDirs) visited.add(d.rel);
        for (ScanDir d : cp.pendingDirs)
            if (visited.add(d.rel)) cp.visitedDirs.add(new ScanDir(d.rel, d.depth));
        if (cp.mode == null || cp.mode.isEmpty()) cp.mode = "pending";
        if (cp.onlyId == null) cp.onlyId = "";
        if (cp.sourceId == null) cp.sourceId = "";
        if (cp.sourceName == null) cp.sourceName = "";
        if (cp.fingerprint == null) cp.fingerprint = "";
        if (cp.payload == null) cp.payload = "";
        if (cp.sourceIds == null) cp.sourceIds = new ArrayList<>();
        if (cp.sourceFingerprints == null) cp.sourceFingerprints = new HashMap<>();
        cp.scannedDirs = Math.max(0, cp.scannedDirs);
        cp.foundItems = Math.max(0, cp.foundItems);
        return cp;
    }
    public static String encodeCheckpoint(ScanCheckpoint in) {
        ScanCheckpoint cp = normalizeCheckpoint(in);
        StringBuilder sb = new StringBuilder();
        sb.append("PWCK1\n");
        sb.append("version=").append(cp.version).append('\n');
        sb.append("startedAt=").append(cp.startedAt).append('\n');
        sb.append("updatedAt=").append(cp.updatedAt).append('\n');
        sb.append("onlyId=").append(ckB64(cp.onlyId)).append('\n');
        sb.append("speed=").append(cp.speed).append('\n');
        sb.append("sourceIndex=").append(cp.sourceIndex).append('\n');
        sb.append("sourceId=").append(ckB64(cp.sourceId)).append('\n');
        sb.append("sourceName=").append(ckB64(cp.sourceName)).append('\n');
        sb.append("fingerprint=").append(cp.fingerprint).append('\n');
        sb.append("mode=").append(ckB64(cp.mode)).append('\n');
        sb.append("scannedDirs=").append(cp.scannedDirs).append('\n');
        sb.append("foundItems=").append(cp.foundItems).append('\n');
        sb.append("sourceIds.count=").append(cp.sourceIds.size()).append('\n');
        for (int i = 0; i < cp.sourceIds.size(); i++)
            sb.append("sourceIds.").append(i).append('=')
                    .append(ckB64(cp.sourceIds.get(i))).append('\n');
        List<String> fpIds = new ArrayList<>(cp.sourceFingerprints.keySet());
        java.util.Collections.sort(fpIds);
        sb.append("fingerprints.count=").append(fpIds.size()).append('\n');
        for (int i = 0; i < fpIds.size(); i++) {
            sb.append("fingerprints.").append(i).append(".id=")
                    .append(ckB64(fpIds.get(i))).append('\n');
            sb.append("fingerprints.").append(i).append(".value=")
                    .append(cp.sourceFingerprints.get(fpIds.get(i))).append('\n');
        }
        sb.append("pending.count=").append(cp.pendingDirs.size()).append('\n');
        for (int i = 0; i < cp.pendingDirs.size(); i++) {
            ScanDir d = cp.pendingDirs.get(i);
            sb.append("pending.").append(i).append(".rel=")
                    .append(ckB64(d.rel)).append('\n');
            sb.append("pending.").append(i).append(".depth=")
                    .append(d.depth).append('\n');
        }
        sb.append("visited.count=").append(cp.visitedDirs.size()).append('\n');
        for (int i = 0; i < cp.visitedDirs.size(); i++) {
            ScanDir d = cp.visitedDirs.get(i);
            sb.append("visited.").append(i).append(".rel=")
                    .append(ckB64(d.rel)).append('\n');
            sb.append("visited.").append(i).append(".depth=")
                    .append(d.depth).append('\n');
        }
        sb.append("payload=").append(ckB64(cp.payload)).append('\n');
        return sb.toString();
    }
    public static ScanCheckpoint decodeCheckpoint(String text) {
        if (text == null) throw new IllegalArgumentException("empty checkpoint");
        String[] lines = text.split("\n");
        if (lines.length == 0 || !lines[0].trim().equals("PWCK1"))
            throw new IllegalArgumentException("bad checkpoint header");
        Map<String, String> kv = new HashMap<>();
        for (int i = 1; i < lines.length; i++) {
            int eq = lines[i].indexOf('=');
            if (eq > 0) kv.put(lines[i].substring(0, eq), lines[i].substring(eq + 1));
        }
        ScanCheckpoint cp = new ScanCheckpoint();
        cp.version = ckInt(kv, "version", 0);
        if (cp.version != 1)
            throw new IllegalArgumentException("unsupported checkpoint version");
        cp.startedAt = ckLong(kv, "startedAt", 0);
        cp.updatedAt = ckLong(kv, "updatedAt", 0);
        cp.onlyId = ckUnb64(kv.get("onlyId"));
        cp.speed = ckInt(kv, "speed", 1) == 1 ? 1 : 0;
        cp.sourceIndex = ckInt(kv, "sourceIndex", -1);
        cp.sourceId = ckUnb64(kv.get("sourceId"));
        cp.sourceName = ckUnb64(kv.get("sourceName"));
        cp.fingerprint = kv.getOrDefault("fingerprint", "");
        cp.mode = ckUnb64(kv.get("mode"));
        cp.scannedDirs = ckInt(kv, "scannedDirs", 0);
        cp.foundItems = ckInt(kv, "foundItems", 0);
        int nSrc = ckCount(kv, "sourceIds.count");
        for (int i = 0; i < nSrc; i++)
            cp.sourceIds.add(ckUnb64(kv.get("sourceIds." + i)));
        int nFp = ckCount(kv, "fingerprints.count");
        for (int i = 0; i < nFp; i++) {
            String id = ckUnb64(kv.get("fingerprints." + i + ".id"));
            if (!id.isEmpty())
                cp.sourceFingerprints.put(id,
                        kv.getOrDefault("fingerprints." + i + ".value", ""));
        }
        int nPending = ckCount(kv, "pending.count");
        for (int i = 0; i < nPending; i++)
            cp.pendingDirs.add(new ScanDir(
                    ckUnb64(kv.get("pending." + i + ".rel")),
                    ckInt(kv, "pending." + i + ".depth", 0)));
        int nVisited = ckCount(kv, "visited.count");
        for (int i = 0; i < nVisited; i++)
            cp.visitedDirs.add(new ScanDir(
                    ckUnb64(kv.get("visited." + i + ".rel")),
                    ckInt(kv, "visited." + i + ".depth", 0)));
        cp.payload = ckUnb64(kv.get("payload"));
        return normalizeCheckpoint(cp);
    }
    private static int ckInt(Map<String, String> kv, String key, int def) {
        try { return Integer.parseInt(kv.getOrDefault(key, "")); }
        catch (Exception e) { return def; }
    }
    private static long ckLong(Map<String, String> kv, String key, long def) {
        try { return Long.parseLong(kv.getOrDefault(key, "")); }
        catch (Exception e) { return def; }
    }
    private static int ckCount(Map<String, String> kv, String key) {
        int n = ckInt(kv, key, -1);
        if (n < 0 || n > 100000)
            throw new IllegalArgumentException("bad checkpoint count " + key);
        return n;
    }
    /** Empty string = resumable; otherwise a human reason it is stale. */
    public static String checkpointInvalidReason(ScanCheckpoint cp,
                                                 List<String> currentSourceIds,
                                                 Map<String, String> currentFingerprints) {
        if (cp == null) return "断点不存在";
        normalizeCheckpoint(cp);
        if (cp.sourceIds.isEmpty() || cp.sourceIndex < 0
                || cp.sourceIndex >= cp.sourceIds.size())
            return "断点里的片源位置不对，已失效";
        if (currentSourceIds == null || !currentSourceIds.equals(cp.sourceIds))
            return "片源列表已变化（新增/删除/顺序变了），上次断点已失效";
        if (!cp.sourceIds.get(cp.sourceIndex).equals(cp.sourceId))
            return "断点里的当前片源对不上，已失效";
        if (currentFingerprints == null)
            return "片源配置已变化，上次断点已失效";
        for (String id : cp.sourceIds) {
            String before = cp.sourceFingerprints.get(id);
            String now = currentFingerprints.get(id);
            if (before == null || now == null || !before.equals(now))
                return "片源地址/账号/启用状态已变化，上次断点已失效";
        }
        if (!cp.mode.equals("pending") && !cp.mode.equals("infinity")
                && !cp.mode.equals("bfs"))
            return "断点扫描方式不对，已失效";
        if (cp.pendingDirs.isEmpty())
            return "断点待扫队列为空，已失效";
        return "";
    }

    /** Decide whether a Depth:infinity listing can be trusted as complete.
     *  Servers that ignore infinity answer Depth:1 only: sub-directories
     *  present but nothing below them. Also distrust truncated bodies,
     *  missing multistatus close, and hrefs that don't map under root. */
    public static boolean infinityUsable(int code, boolean completeBody,
                                         boolean sawMultistatusClose, int entries,
                                         int directDirs, int deeperEntries,
                                         int unmapped) {
        if (code < 200 || code >= 300) return false;
        if (!completeBody || !sawMultistatusClose) return false;
        if (entries == 0) return false;
        if (unmapped > 0 && unmapped >= entries / 2) return false;
        if (directDirs > 0 && deeperEntries == 0) return false; // Depth:1 in disguise
        return true;
    }

    /** True when the old item's .nfo-derived data can be reused as-is:
     *  same video (size must match when known; a size change means a
     *  different file), .nfo already read once, and the .nfo file itself
     *  unchanged (size/mtime match when the server reports them; if the
     *  server reports neither, fall back to video-size identity only).
     *  Any doubt -> re-read, never silently keep stale metadata. */
    public static boolean canReuseNfo(long oldSize, long oldModified,
                                      long newSize, long newModified,
                                      long oldNfoSize, long oldNfoModified,
                                      long newNfoSize, long newNfoModified,
                                      boolean oldNfoChecked, boolean sameNfoUrl) {
        if (!oldNfoChecked || !sameNfoUrl) return false;
        if (oldSize > 0 && newSize > 0 && oldSize != newSize) return false;
        if (oldSize <= 0 && newSize <= 0) return false; // no identity at all
        if (oldModified > 0 && newModified > 0 && oldModified != newModified
                && oldSize != newSize) return false;
        if (oldNfoSize > 0 && newNfoSize > 0 && oldNfoSize != newNfoSize) return false;
        if (oldNfoModified > 0 && newNfoModified > 0
                && oldNfoModified != newNfoModified) return false;
        return true;
    }

    // ---------- Playback skip / grid columns / PIN (v0.4.4) ----------
    /** Detail poster height for a full-width, uncropped poster. Normal
     *  portrait/landscape ratios are exact; only absurd ratios are clamped
     *  so a malformed image cannot create a multi-screen layout. */
    public static int detailPosterHeight(int width, int bitmapW, int bitmapH) {
        if (width <= 0) return 0;
        if (bitmapW <= 0 || bitmapH <= 0) return width * 3 / 2;
        long h = Math.round((double) width * bitmapH / bitmapW);
        long min = Math.max(1, Math.round(width * 0.35));
        long max = Math.round(width * 2.0);
        if (h < min) h = min;
        if (h > max) h = max;
        return (int) h;
    }
    public static int clampCols(int cols) {
        return cols < 2 ? 2 : cols > 4 ? 4 : cols;
    }
    // TV poster wall columns by screen width (dp): big wall, readable
    // titles from the sofa. Phone keeps the user's 2/3/4 choice.
    public static int tvCols(int widthDp) {
        if (widthDp >= 1280) return 6;
        if (widthDp >= 960) return 5;
        return 4;
    }
    /** Window start for a focused index: keep the current window while
     *  focus stays at least two rows from either edge, otherwise shift
     *  (row-aligned) so focus lands with buffer rows around it. */
    public static int gridWindowForFocus(int total, int cols, int window,
                                         int focusIdx, int curStart) {
        if (total <= window || cols <= 0) return 0;
        int maxStart = ((total - window) / cols) * cols;
        int cur = clampGridWindowStart(total, cols, window, curStart);
        int focus = Math.max(0, Math.min(total - 1, focusIdx));
        int edge = cols * 2;
        if (focus >= cur + edge && focus < cur + window - edge) return cur;
        int want = ((focus - window / 2) / cols) * cols;
        if (focus < cur + edge) want = ((focus - edge) / cols) * cols;
        if (want < 0) want = 0;
        return Math.min(maxStart, want);
    }
    // ---------- Poster-wall window (v0.4.8 large-library anti-freeze) ----------
    // The home GridView sits inside the page ScrollView (header, resume
    // card and horizontal rows scroll with it), so sizing it to every row
    // bound all 1422 cards at once and froze the phone. Instead only a
    // window of cards is bound; top/bottom spacers keep the scroll height.
    public static final int GRID_WINDOW = 60;
    /** First bound index for a scroll position, row-aligned and clamped
     *  so the window never runs past the end. Keeps a few rows of buffer
     *  above the first visible row so fast scrolling stays covered. */
    public static int gridWindowStart(int total, int cols, int window,
                                      int scrollY, int gridTop, int rowPitch) {
        if (total <= window || cols <= 0) return 0;
        int maxStart = ((total - window) / cols) * cols;
        if (rowPitch <= 0 || scrollY <= gridTop) return 0;
        int firstRow = (scrollY - gridTop) / rowPitch;
        int startRow = Math.max(0, firstRow - 4);
        return Math.min(maxStart, startRow * cols);
    }
    public static int gridWindowEnd(int total, int start, int window) {
        return Math.min(total, Math.max(start, start + window));
    }
    /** Clamp an existing window start after the list shrinks/grows. */
    public static int clampGridWindowStart(int total, int cols, int window, int start) {
        if (total <= window || cols <= 0 || start <= 0) return 0;
        int maxStart = ((total - window) / cols) * cols;
        return Math.min(maxStart, (start / cols) * cols);
    }
    // ---------- Player orientation state machine (v0.4.13) ----------
    // Target orientation is tracked separately from the ACTUAL screen
    // orientation: a request can be delayed or ignored by the system,
    // and toggling blindly off the internal flag then sends the user
    // the wrong way ("竖屏想返回横屏失效"). Manual choice always wins
    // over video-aspect auto; physical rotation only follows after the
    // grip has first matched the current screen (armed), so tapping
    // 竖屏 while still holding the phone landscape does not bounce
    // straight back, but turning the phone portrait and then back to
    // landscape returns to landscape.
    public static class OrientMachine {
        public boolean portrait = false;      // target: true=portrait
        public boolean manualAny = false;     // any manual tap: auto off
        public boolean manualScreen = false;  // screen toggle tapped
        boolean armed = false;                // grip matched screen once
        long lastChangeAt = 0;
        long oppositeSince = 0;
        boolean oppositePortrait = false;
        long retriedFor = -1;
        public void reset(long now) {
            portrait = false; manualAny = false; manualScreen = false;
            armed = false; oppositeSince = 0; retriedFor = -1;
            lastChangeAt = now;
        }
        private void changed(long now) {
            armed = false; oppositeSince = 0; lastChangeAt = now;
        }
        /** Button label: the orientation a tap moves towards. */
        public String label() { return portrait ? "横屏" : "竖屏"; }
        /** Video-aspect auto. Returns true if target changed. */
        public boolean auto(boolean videoPortrait, long now) {
            if (manualAny || videoPortrait == portrait) return false;
            portrait = videoPortrait; changed(now); return true;
        }
        /** Picture-rotation driven screen follow (not a screen tap). */
        public boolean rotateTo(boolean wantPortrait, long now) {
            manualAny = true;
            if (wantPortrait == portrait) return false;
            portrait = wantPortrait; changed(now); return true;
        }
        public void markManualAny() { manualAny = true; }
        /** Screen toggle tap. actualPortrait = real screen right now. */
        public boolean toggle(boolean actualPortrait, long now) {
            manualAny = true; manualScreen = true;
            if (actualPortrait != portrait && now - lastChangeAt > 1500) {
                // Desync: an earlier request never landed. The user is
                // looking at actualPortrait and tapping to leave it, so
                // target the opposite of the real screen instead of
                // blindly flipping the stale internal flag.
                portrait = !actualPortrait;
            } else {
                // Normal toggle, including cancelling a request that
                // is still in flight (<1.5s, screen not yet turned).
                portrait = !portrait;
            }
            changed(now);
            return portrait;
        }
        /** One forced re-request if the screen never turned. */
        public boolean retryDue(boolean actualPortrait, long now) {
            if (actualPortrait == portrait) return false;
            if (now - lastChangeAt < 800) return false;
            if (retriedFor == lastChangeAt) return false;
            retriedFor = lastChangeAt;
            return true;
        }
        /**
         * Physical grip sample. physicalPortrait null = diagonal /
         * unknown. Returns the new target if the screen should follow
         * the grip, else null. Requires: grip matched the screen at
         * least once since the last change (armed), 1s grace after a
         * change, and 700ms sustained opposite grip. One follow per
         * flip: following disarms until the grip matches again.
         */
        public Boolean onPhysical(Boolean physicalPortrait,
                                  boolean actualPortrait, long now) {
            if (physicalPortrait == null) { oppositeSince = 0; return null; }
            if (physicalPortrait == actualPortrait) {
                armed = true; oppositeSince = 0; return null;
            }
            if (!armed) return null;
            if (now - lastChangeAt < 1000) { oppositeSince = 0; return null; }
            if (oppositeSince == 0 || oppositePortrait != physicalPortrait) {
                oppositeSince = now; oppositePortrait = physicalPortrait;
                return null;
            }
            if (now - oppositeSince >= 700) {
                portrait = physicalPortrait;
                manualAny = true; manualScreen = true;
                changed(now);
                return portrait;
            }
            return null;
        }
    }
    // ---------- Player control-layer visibility (v0.4.14) ----------
    // The layer auto-hides ONLY while actually playing. Paused,
    // buffering, loading, seeking or a side panel open = resident:
    // no deadline at all, so the 横屏/返回 buttons can never vanish
    // from under the user ("就刚开播出现，然后就不出现了" -- the
    // layer hid 3.5s after start and taps on the portrait black
    // bars never reached the gesture listener, which lived only on
    // the letterboxed TextureView). A tap while hidden shows the
    // layer IMMEDIATELY (not after the double-tap window); a tap
    // while visible+playing hides after that window so double-tap
    // seek/fill still works without flicker; a tap while resident
    // keeps it up.
    public static class ControlsMachine {
        public static final int TAP_SHOW_NOW = 0;
        public static final int TAP_HIDE_LATER = 1;
        public static final int TAP_STAY = 2;
        public static final long AUTO_HIDE_MS = 3500;
        public boolean visible = true;
        public long hideAt = 0; // 0 = resident, never auto-hide
        public void reset() { visible = true; hideAt = 0; }
        public void show(long now, boolean canAutoHide) {
            visible = true;
            hideAt = canAutoHide ? now + AUTO_HIDE_MS : 0;
        }
        /** Explicit hide; refused (stays resident) if not playing. */
        public boolean hide(boolean canAutoHide) {
            if (!canAutoHide) { hideAt = 0; return false; }
            visible = false; hideAt = 0; return true;
        }
        public int tap(boolean canAutoHide) {
            if (!visible) return TAP_SHOW_NOW;
            return canAutoHide ? TAP_HIDE_LATER : TAP_STAY;
        }
        /**
         * Advance timers. Returns true if the layer just auto-hid.
         * Not-playing clears any deadline (resident); playing with
         * no deadline arms one from now (buffering ended / resumed),
         * so the layer still gets its full visible window.
         */
        public boolean tick(long now, boolean canAutoHide) {
            if (!visible) return false;
            if (!canAutoHide) { hideAt = 0; return false; }
            if (hideAt == 0) { hideAt = now + AUTO_HIDE_MS; return false; }
            if (now >= hideAt) { visible = false; hideAt = 0; return true; }
            return false;
        }
        /** Ms until auto-hide, or -1 when resident/hidden. */
        public long hideDelayMs(long now) {
            return visible && hideAt > 0 ? Math.max(0, hideAt - now) : -1;
        }
    }
    /** OrientationEventListener angle -> grip portrait/landscape/null. */
    public static Boolean physicalPortrait(int angle) {
        if (angle < 0 || angle >= 360) return null;
        if (angle <= 30 || angle >= 330 || (angle >= 150 && angle <= 210))
            return Boolean.TRUE;
        if ((angle >= 60 && angle <= 120) || (angle >= 240 && angle <= 300))
            return Boolean.FALSE;
        return null; // diagonal dead zone
    }
    /** Where playback should start: skip intro only from before it. */
    public static long introSkipTarget(boolean enabled, int introSec,
                                       long resumeMs, long durationMs) {
        long introMs = Math.max(0, introSec) * 1000L;
        if (!enabled || introMs <= 0) return resumeMs;
        if (resumeMs >= introMs) return resumeMs; // already past intro
        if (durationMs > 0 && durationMs <= introMs + 5000) return resumeMs;
        return introMs;
    }
    /** True when playback reaches the outro window (once per item). */
    public static boolean shouldSkipOutro(boolean enabled, int outroSec,
                                          long posMs, long durationMs,
                                          boolean alreadyTriggered) {
        long outroMs = Math.max(0, outroSec) * 1000L;
        if (!enabled || outroMs <= 0 || alreadyTriggered) return false;
        if (durationMs <= outroMs + 10000) return false;
        return posMs >= durationMs - outroMs;
    }
    /** Relock on return: any backgrounding counts, unless the
     *  biometric prompt itself caused the pause. */
    public static boolean shouldRelock(long backgroundAt, boolean bioPromptActive) {
        return backgroundAt > 0 && !bioPromptActive;
    }
    /** Background masking follows the privacy lock: only when the
     *  lock is on and the user has not switched masking off. */
    public static boolean shouldHideBackground(boolean pinOn, boolean hideBgPref) {
        return pinOn && hideBgPref;
    }
    public static boolean validPin(String pin) {
        return pin != null && pin.matches("\\d{4,6}");
    }
    /** Salted SHA-256 of a PIN, hex. Plain PIN is never stored. */
    public static String pinHash(String pin, String saltHex) {
        try {
            java.security.MessageDigest md =
                    java.security.MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest((saltHex + ":" + pin)
                    .getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b & 0xFF));
            return sb.toString();
        } catch (Exception e) { return ""; }
    }
    public static boolean verifyPin(String pin, String saltHex, String hashHex) {
        if (pin == null || saltHex == null || hashHex == null
                || hashHex.isEmpty()) return false;
        String h = pinHash(pin, saltHex);
        if (h.length() != hashHex.length()) return false;
        int diff = 0;
        for (int i = 0; i < h.length(); i++) diff |= h.charAt(i) ^ hashHex.charAt(i);
        return diff == 0;
    }

    public static final String LIST_SEP = "\u0001";
    public static List<String> splitList(String joined) {
        List<String> out = new ArrayList<>();
        if (joined == null || joined.isEmpty()) return out;
        for (String x : joined.split(LIST_SEP)) if (!x.trim().isEmpty()) out.add(x.trim());
        return out;
    }
    public static boolean listContains(String joined, String v) {
        for (String x : splitList(joined)) if (x.equalsIgnoreCase(v)) return true;
        return false;
    }
    private static String joinUnique(List<String> vals, int max) {
        List<String> out = new ArrayList<>();
        for (String v : vals) {
            String t = v == null ? "" : v.trim();
            if (!t.isEmpty() && !out.contains(t)) out.add(t);
            if (out.size() >= max) break;
        }
        return String.join(LIST_SEP, out);
    }
    private static List<String> tags(String xml, String name) {
        List<String> out = new ArrayList<>();
        Matcher m = Pattern.compile("(?is)<" + name + "\\b[^>]*>(.*?)</" + name + "\\s*>").matcher(xml);
        while (m.find()) {
            String v = plain(m.group(1)).replaceAll("[ \\t]+", " ").trim();
            if (!v.isEmpty()) out.add(v);
        }
        return out;
    }
    /** Actors: <actor><name>X</name>..</actor> blocks, or plain <actor>X</actor>. */
    static List<String> parseActors(String nfo) {
        List<String> out = new ArrayList<>();
        Matcher m = Pattern.compile("(?is)<actor\\b[^>]*>(.*?)</actor\\s*>").matcher(nfo);
        while (m.find()) {
            String block = m.group(1);
            String name = tag(block, "name");
            if (name.isEmpty() && !block.contains("<")) name = plain(block).trim();
            if (!name.isEmpty()) out.add(name);
        }
        return out;
    }

    /** Same-folder subtitle for a video: <base>.srt, <base>.*.srt, then .ass alike. */
    public static String pickSubtitle(String videoName, List<String> siblingNames) {
        String base = baseName(videoName);
        for (String ext : new String[]{"srt", "ass"}) {
            for (String n : siblingNames)
                if (n.equalsIgnoreCase(base + "." + ext)) return n;
            String best = null;
            for (String n : siblingNames) {
                if (!ext(n).equals(ext)) continue;
                String nb = baseName(n);
                if (nb.length() > base.length()
                        && nb.substring(0, base.length()).equalsIgnoreCase(base)
                        && nb.charAt(base.length()) == '.') {
                    // prefer zh/chs/chi variants
                    String low = n.toLowerCase(Locale.ROOT);
                    if (low.contains("zh") || low.contains("chs") || low.contains("chi")
                            || low.contains("cn")) return n;
                    if (best == null) best = n;
                }
            }
            if (best != null) return best;
        }
        return null;
    }

    /** Fill title/year/plot/actors/genres/rating/runtime from nfo text. */
    public static void applyNfo(Item it, String nfo) {
        if (nfo == null) return;
        it.nfoChecked = true;
        String t = tag(nfo, "title"); if (!t.isEmpty()) it.title = t;
        String y = tag(nfo, "year"); if (!y.isEmpty()) it.year = y;
        String actors = joinUnique(parseActors(nfo), 12);
        if (!actors.isEmpty()) it.actors = actors;
        String genres = joinUnique(tags(nfo, "genre"), 6);
        if (!genres.isEmpty()) it.genres = genres;
        // rating: <ratings><rating><value>8.5</value>.. or plain <rating>8.5</rating>
        String rating = "";
        Matcher rm = Pattern.compile("(?is)<rating\\b[^>]*>(.*?)</rating\\s*>").matcher(nfo);
        if (rm.find()) {
            String inner = rm.group(1);
            String v = tag(inner, "value");
            rating = !v.isEmpty() ? v : plain(inner).trim();
        }
        if (rating.isEmpty()) rating = tag(nfo, "userrating");
        Matcher num = Pattern.compile("[0-9]+(?:\\.[0-9]+)?").matcher(rating);
        if (num.find()) {
            try {
                double d = Double.parseDouble(num.group());
                if (d > 0 && d <= 10) it.rating = String.format(Locale.US, "%.1f", d);
            } catch (Exception ignored) {}
        }
        String rt = tag(nfo, "runtime");
        if (rt.isEmpty()) {
            String dur = tag(nfo, "duration");
            Matcher dm = Pattern.compile("[0-9]+").matcher(dur);
            if (dm.find()) {
                long v = Long.parseLong(dm.group());
                rt = v > 600 ? String.valueOf(v / 60) : String.valueOf(v); // seconds vs minutes
            }
        }
        Matcher rtm = Pattern.compile("[0-9]+").matcher(rt);
        if (rtm.find()) it.runtime = rtm.group();
        String p = "";
        for (String name : new String[]{"plot", "outline", "tagline", "synopsis",
                "description", "story", "intro", "summary"}) {
            p = tag(nfo, name);
            if (!p.isEmpty()) break;
        }
        if (p.isEmpty()) p = loosePlot(nfo);
        if (!p.isEmpty()) it.plot = p;
    }
    /** No known plot tag: plain-text nfo -> whole text; XML -> longest text segment. */
    static String loosePlot(String nfo) {
        String s = nfo.trim();
        if (s.isEmpty()) return "";
        if (!s.contains("<")) return s.length() > 2000 ? s.substring(0, 2000) : s;
        String text = s.replaceAll("(?is)<!\\[CDATA\\[(.*?)\\]\\]>", "\n$1\n")
                .replaceAll("(?is)<br\\s*/?>", "\n")
                .replaceAll("(?is)<[^>]+>", "\n");
        String best = "";
        for (String seg : unescapeXml(text).split("\n")) {
            seg = seg.replaceAll("[ \\t]+", " ").trim();
            if (seg.length() > best.length()) best = seg;
        }
        if (best.length() <= 30) return "";
        return best.length() > 2000 ? best.substring(0, 2000) : best;
    }
    /**
     * All .nfo URLs among PROPFIND entries of the video's folder, best first
     * (<video>.nfo, movie.nfo, then the rest). hrefs may be paths or full URLs.
     */
    public static List<String> nfoUrlsInDir(List<Entry> entries, String dirUrl, String videoName) {
        List<String> urls = new ArrayList<>();
        List<String> names = new ArrayList<>();
        String origin = "";
        Matcher om = Pattern.compile("^(https?://[^/]+)").matcher(dirUrl == null ? "" : dirUrl);
        if (om.find()) origin = om.group(1);
        for (Entry e : entries) {
            if (e.isDir || !ext(e.name()).equals("nfo")) continue;
            String u;
            if (e.href.startsWith("http://") || e.href.startsWith("https://")) u = encodeUrl(e.href);
            else if (e.href.startsWith("/")) u = origin + encodeUrl(e.href);
            else u = (dirUrl.endsWith("/") ? dirUrl : dirUrl + "/") + encodeSegment(e.name());
            if (!urls.contains(u)) { urls.add(u); names.add(e.name()); }
        }
        List<String> out = new ArrayList<>();
        String[] pref = {baseName(videoName == null ? "" : videoName) + ".nfo", "movie.nfo"};
        for (String c : pref)
            for (int i = 0; i < names.size(); i++)
                if (names.get(i).equalsIgnoreCase(c) && !out.contains(urls.get(i))) out.add(urls.get(i));
        for (String u : urls) if (!out.contains(u)) out.add(u);
        return out;
    }
    private static String tag(String xml, String name) {
        // Handles attributes (<plot lang="zh">) and self-closing/empty tags.
        Matcher m = Pattern.compile("(?is)<" + name + "\\b[^>]*>(.*?)</" + name + "\\s*>").matcher(xml);
        if (!m.find()) return "";
        String v = m.group(1);
        // Segment-wise: plain parts strip inner markup BEFORE unescaping (so an
        // escaped &lt;简介&gt; stays literal text); CDATA parts are literal
        // (no regex replacement, $ and \ stay intact), only <br> -> newline.
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (true) {
            int a = v.indexOf("<![CDATA[", i);
            if (a < 0) { sb.append(plain(v.substring(i))); break; }
            int b = v.indexOf("]]>", a + 9);
            if (b < 0) { sb.append(plain(v.substring(i))); break; }
            sb.append(plain(v.substring(i, a)));
            sb.append(v.substring(a + 9, b).replaceAll("(?is)<br\\s*/?>", "\n"));
            i = b + 3;
        }
        return sb.toString().replaceAll("[ \\t]+", " ")
                .replaceAll("\n{3,}", "\n\n").trim();
    }

    private static String plain(String s) {
        return unescapeXml(s.replaceAll("(?is)<br\\s*/?>", "\n")
                .replaceAll("(?is)<[^>]+>", ""));
    }

    /**
     * .nfo URLs to try for an item, in order: the one recorded at scan time,
     * <video>.nfo beside the video, then movie.nfo. All percent-encoded.
     */
    public static List<String> nfoCandidates(Item it) {
        List<String> out = new ArrayList<>();
        if (it.nfoUrl != null && !it.nfoUrl.isEmpty()) out.add(it.nfoUrl);
        String v = it.videoUrl == null ? "" : it.videoUrl;
        int slash = v.lastIndexOf('/');
        if (slash > 0) {
            String dir = v.substring(0, slash + 1);
            String fn = it.fileName == null || it.fileName.isEmpty()
                    ? decodePath(v.substring(slash + 1)) : it.fileName;
            String[] names = {baseName(fn) + ".nfo", "movie.nfo"};
            for (String n : names) {
                String u = dir + encodeSegment(n);
                if (!out.contains(u)) out.add(u);
            }
        }
        return out;
    }

    // ---------- External subtitles (own parser: WebDAV auth + ass support) ----------
    public static class Cue { public long startMs, endMs; public String text = ""; }
    public static List<Cue> parseSubtitles(String text, String fileName) {
        if (text == null) return new ArrayList<>();
        return ext(fileName == null ? "" : fileName).equals("ass")
                ? parseAss(text) : parseSrt(text);
    }
    static long srtTime(String s) {
        Matcher m = Pattern.compile("(\\d+):(\\d+):(\\d+)[,.](\\d+)").matcher(s.trim());
        if (!m.find()) return -1;
        return ((Long.parseLong(m.group(1)) * 60 + Long.parseLong(m.group(2))) * 60
                + Long.parseLong(m.group(3))) * 1000
                + Long.parseLong((m.group(4) + "000").substring(0, 3));
    }
    public static List<Cue> parseSrt(String text) {
        List<Cue> out = new ArrayList<>();
        String[] blocks = text.replace("\r\n", "\n").replace('\r', '\n').split("\n\\s*\n");
        for (String b : blocks) {
            String[] lines = b.trim().split("\n");
            int ti = -1;
            for (int i = 0; i < lines.length; i++)
                if (lines[i].contains("-->")) { ti = i; break; }
            if (ti < 0) continue;
            String[] parts = lines[ti].split("-->");
            if (parts.length < 2) continue;
            Cue c = new Cue();
            c.startMs = srtTime(parts[0]); c.endMs = srtTime(parts[1]);
            StringBuilder sb = new StringBuilder();
            for (int i = ti + 1; i < lines.length; i++) {
                String ln = lines[i].replaceAll("<[^>]+>", "").trim();
                if (!ln.isEmpty()) { if (sb.length() > 0) sb.append('\n'); sb.append(ln); }
            }
            c.text = sb.toString();
            if (c.startMs >= 0 && c.endMs > c.startMs && !c.text.isEmpty()) out.add(c);
        }
        out.sort((a, b) -> Long.compare(a.startMs, b.startMs));
        return out;
    }
    static long assTime(String s) {
        Matcher m = Pattern.compile("(\\d+):(\\d+):(\\d+)\\.(\\d+)").matcher(s.trim());
        if (!m.find()) return -1;
        return ((Long.parseLong(m.group(1)) * 60 + Long.parseLong(m.group(2))) * 60
                + Long.parseLong(m.group(3))) * 1000
                + Long.parseLong((m.group(4) + "000").substring(0, 3));
    }
    public static List<Cue> parseAss(String text) {
        List<Cue> out = new ArrayList<>();
        for (String line : text.replace("\r\n", "\n").split("\n")) {
            if (!line.startsWith("Dialogue:")) continue;
            String[] f = line.substring(9).split(",", 10);
            if (f.length < 10) continue;
            Cue c = new Cue();
            c.startMs = assTime(f[1]); c.endMs = assTime(f[2]);
            c.text = f[9].replaceAll("\\{[^}]*\\}", "")
                    .replace("\\N", "\n").replace("\\n", "\n").trim();
            if (c.startMs >= 0 && c.endMs > c.startMs && !c.text.isEmpty()) out.add(c);
        }
        out.sort((a, b) -> Long.compare(a.startMs, b.startMs));
        return out;
    }
    public static String cueTextAt(List<Cue> cues, long posMs) {
        if (cues == null || cues.isEmpty()) return "";
        int lo = 0, hi = cues.size() - 1, found = -1;
        while (lo <= hi) {
            int mid = (lo + hi) / 2;
            if (cues.get(mid).startMs <= posMs) { found = mid; lo = mid + 1; }
            else hi = mid - 1;
        }
        if (found < 0) return "";
        Cue c = cues.get(found);
        return posMs <= c.endMs ? c.text : "";
    }

    /** Horizontal swipe seek: a full-screen-width swipe = +/-120 seconds. */
    public static long swipeSeekMs(float dxPx, float widthPx, long durationMs) {
        if (widthPx <= 0) return 0;
        long delta = Math.round(dxPx / widthPx * 120_000.0);
        if (durationMs > 0) delta = Math.max(-durationMs, Math.min(durationMs, delta));
        return delta;
    }
    public static long clampSeek(long curMs, long deltaMs, long durationMs) {
        long t = curMs + deltaMs;
        if (t < 0) t = 0;
        if (durationMs > 0 && t > durationMs) t = durationMs;
        return t;
    }


    // ---------- Playback speed ----------
    public static final float[] SPEEDS = {0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f};
    public static String speedLabel(int idx) {
        float v = SPEEDS[((idx % SPEEDS.length) + SPEEDS.length) % SPEEDS.length];
        return (v == Math.round(v) ? String.valueOf(Math.round(v)) : String.valueOf(v)) + "×";
    }

    // ---------- Human-readable error hints ----------
    public static String errorHint(int code) {
        switch (code) {
            case 401: return "账号或密码不对（401）：检查片源用户名和 CD2 里给这个 DAV 用户设的密码，别填 115 密码";
            case 403: return "没权限（403）：CD2 里这个 DAV 用户的根路径/只读设置看一下，或换个有权限的文件夹";
            case 404: return "路径不存在（404）：地址可能拼了子文件夹又叠了一层，片源地址一般只填到 /dav 为止，或用「浏览目录」选";
            case 429: case 503: return "服务器限流了（" + code + "）：等一会儿再试，别连续点扫描";
            case 408: case 504: return "服务器响应超时（" + code + "）：CD2 可能没开或网络不通，稍后再试";
            default: return "服务器返回 HTTP " + code + "，请检查片源地址和 CD2 是否在运行";
        }
    }
    /** Map a network exception message to plain words; null if unrecognised. */
    public static String netHint(String msg) {
        if (msg == null) return null;
        String m = msg.toLowerCase(Locale.ROOT);
        if (m.contains("failed to connect") || m.contains("connection refused")
                || m.contains("unable to resolve") || m.contains("unknownhost")
                || m.contains("no route") || m.contains("network is unreachable"))
            return "连不上：确认 CD2 在运行、手机和 CD2 在同一网络（本机 CD2 用 127.0.0.1），地址和端口没填错";
        if (m.contains("timeout") || m.contains("timed out"))
            return "连接超时：CD2 可能没开，或不在同一网络，稍后再试";
        if (m.contains("401")) return errorHint(401);
        if (m.contains("403")) return errorHint(403);
        if (m.contains("404")) return errorHint(404);
        if (m.contains("429")) return errorHint(429);
        if (m.contains("503")) return errorHint(503);
        return null;
    }


    /** Entry connectivity summary (v0.7.16): pure, desktop-tested.
     *  Returns {state, text}; state 0=no source, 1=all ok, 2=some/all bad. */
    public static String[] connSummary(int total, int okCount, String firstBad) {
        if (total <= 0) return new String[]{"0", "\u25cb \u8fd8\u6ca1\u6709\u53ef\u7528\u7247\u6e90\uff0c\u53bb\u300c\u7247\u6e90\u300d\u9875\u6dfb\u52a0\u540e\u518d\u6d4b"};
        if (okCount >= total) return new String[]{"1",
                "\u25cf \u7247\u6e90\u8fde\u901a\uff08" + okCount + "/" + total + "\uff09"};
        String bad = firstBad == null || firstBad.isEmpty() ? "" : "\uff1a" + firstBad;
        return new String[]{"2", "\u25cf \u7247\u6e90\u4e0d\u901a\uff08" + okCount + "/" + total + "\uff09" + bad
                + " \u00b7 \u786e\u8ba4 CD2 \u5df2\u5f00\uff08\u672c\u673a 127.0.0.1\uff0c\u5c40\u57df\u7f51\u540c WiFi\uff09\uff0c\u70b9\u8fd9\u91cc\u91cd\u8bd5"};
    }

    // ---------- Quality badges / versions / library health (v0.7.17,
    // learned from VisionMPV: 4K/HDR/Dolby corner badges, multi-version
    // choice that is remembered, 需要处理 list + library health) ----------
    /** Quality badges from a file name, best first, at most 3:
     *  4K, 杜比视界, HDR10+/HDR10/HDR. Token based so "DVDRip" or a
     *  title containing "hdr" letters never false-positives. */
    public static List<String> qualityBadges(String fileName) {
        List<String> out = new ArrayList<>();
        if (fileName == null || fileName.isEmpty()) return out;
        String up = fileName.toUpperCase(Locale.ROOT);
        // Normalise separators to spaces for token checks.
        String norm = " " + up.replaceAll("[._\\-\\[\\](){}【】\\s]+", " ") + " ";
        boolean is4k = norm.contains(" 2160P ") || norm.contains(" 4K ")
                || norm.contains(" UHD ") || norm.contains(" 2160 ");
        boolean dolbyVision = up.contains("杜比视界")
                || norm.contains(" DOLBY VISION ") || norm.contains(" DOLBYVISION ")
                || norm.contains(" DOVI ") || norm.contains(" DV ");
        String hdr = null;
        if (norm.contains(" HDR10+ ") || norm.contains(" HDR10PLUS ")) hdr = "HDR10+";
        else if (norm.contains(" HDR10 ")) hdr = "HDR10";
        else if (norm.contains(" HDR ")) hdr = "HDR";
        else if (norm.contains(" HLG ")) hdr = "HLG";
        if (is4k) out.add("4K");
        if (dolbyVision) out.add("杜比视界");
        if (hdr != null && !dolbyVision) out.add(hdr);
        else if (hdr != null && hdr.equals("HDR10+")) out.add(hdr);
        return out;
    }
    /** "4K · 杜比视界" or "" — for detail / version rows. */
    public static String qualityLabel(String fileName) {
        List<String> b = qualityBadges(fileName);
        StringBuilder sb = new StringBuilder();
        for (String s : b) { if (sb.length() > 0) sb.append(" · "); sb.append(s); }
        return sb.toString();
    }
    /** Higher = better version: playable (non-ISO) first, then 4K,
     *  Dolby Vision, HDR, then larger file. Pure; size breaks ties. */
    public static long versionScore(String fileName, long size) {
        long score = 0;
        if (!isIso(fileName == null ? "" : fileName)) score += 1L << 50;
        List<String> b = qualityBadges(fileName);
        if (b.contains("4K")) score += 1L << 46;
        if (b.contains("杜比视界")) score += 1L << 44;
        if (b.contains("HDR10+")) score += 1L << 42;
        else if (b.contains("HDR10") || b.contains("HDR")) score += 1L << 41;
        score += Math.min(Math.max(size, 0), (1L << 40) - 1);
        return score;
    }
    /** Index of the version to play: the remembered one when still in
     *  the list, else the best-scoring. -1 for an empty list. */
    public static int pickVersionIndex(List<String> urls, List<String> fileNames,
                                       List<Long> sizes, String rememberedUrl) {
        if (urls == null || urls.isEmpty()) return -1;
        if (rememberedUrl != null && !rememberedUrl.isEmpty()) {
            int i = urls.indexOf(rememberedUrl);
            if (i >= 0) return i;
        }
        int best = 0; long bestScore = Long.MIN_VALUE;
        for (int i = 0; i < urls.size(); i++) {
            String fn = fileNames != null && i < fileNames.size() ? fileNames.get(i) : "";
            long sz = sizes != null && i < sizes.size() && sizes.get(i) != null
                    ? sizes.get(i) : 0;
            long s = versionScore(fn, sz);
            if (s > bestScore) { bestScore = s; best = i; }
        }
        return best;
    }
    /** Library-health buckets for one item: bit0 无海报, bit1 无简介
     *  (only once its .nfo was actually read — still-pending backfill
     *  is not a problem), bit2 ISO/IMG 原盘. */
    public static int healthFlags(Item it) {
        if (it == null || it.demo) return 0;
        int f = 0;
        if (it.posterUrl == null || it.posterUrl.isEmpty()) f |= 1;
        if (it.nfoChecked && (it.plot == null || it.plot.trim().isEmpty())) f |= 2;
        if (isIso(it.fileName)) f |= 4;
        return f;
    }
    /** {total, 无海报, 无简介, ISO} over a list (demo items skipped). */
    public static int[] healthCounts(List<Item> list) {
        int[] c = new int[4];
        if (list == null) return c;
        for (Item it : list) {
            if (it == null || it.demo) continue;
            c[0]++;
            int f = healthFlags(it);
            if ((f & 1) != 0) c[1]++;
            if ((f & 2) != 0) c[2]++;
            if ((f & 4) != 0) c[3]++;
        }
        return c;
    }

    // ---------- Series / duplicate grouping (display only) ----------
    /** Episode marker in a name: S01E02, EP02, E02 (delimited), 第2集/话/期,
     *  第1季第2集, or anime-style " - 02". Returns {season, episode} or null.
     *  Deliberately conservative: a bare number is never an episode. */
    // Precompiled grouping patterns: compiling these per item (dozens of
    // times each) dominated home-screen time on a 2000-film library.
    private static final Pattern P_EP_S = Pattern.compile("(?i)\\bS(\\d{1,2})[ ._-]?E(\\d{1,3})\\b");
    private static final Pattern P_EP_SEASON = Pattern.compile("第\\s*(\\d{1,2})\\s*季[^第]{0,12}第\\s*(\\d{1,3})\\s*[集话期]");
    private static final Pattern P_EP_CN = Pattern.compile("第\\s*(\\d{1,3})\\s*[集话期]");
    private static final Pattern P_EP_EP = Pattern.compile("(?i)(?:^|[\\s._\\-\\[(【])EP\\.?\\s*(\\d{1,3})(?=$|[\\s._\\-\\])】])");
    private static final Pattern P_EP_E = Pattern.compile("(?i)(?:^|[\\s._\\-\\[(【])E(\\d{1,3})(?=$|[\\s._\\-\\])】])");
    private static final Pattern P_EP_DASH = Pattern.compile("\\s-\\s(\\d{2,3})(?:\\s|$)");
    private static final Pattern P_NORM_YEAR = Pattern.compile("(?i)\\b(19|20)\\d{2}\\b");
    private static final Pattern P_NORM_QUALITY = Pattern.compile("(?i)\\b(2160p|1080p|720p|480p|4k|uhd|hdr|web[- ]?dl|bluray|blu-ray|bdrip|hdtv|x26[45]|h\\.?26[45]|hevc|aac|dts|atmos)\\b");
    private static final Pattern P_NORM_PUNCT = Pattern.compile("[\\s._\\-·:：,，!！?？'\"“”‘’()（）\\[\\]【】]+");
    private static final Pattern P_QUALITY_TAIL = Pattern.compile("(?i)[ ._-]+(2160p|1080p|720p|4k|uhd|web[- ]?dl|bluray|hdtv).*$");
    private static final Pattern P_STRIP_S = Pattern.compile("(?i)\\bS\\d{1,2}[ ._-]?E\\d{1,3}\\b.*$");
    private static final Pattern P_STRIP_SEASON = Pattern.compile("第\\s*\\d{1,2}\\s*季[^第]{0,12}第\\s*\\d{1,3}\\s*[集话期].*$");
    private static final Pattern P_STRIP_CN = Pattern.compile("第\\s*\\d{1,3}\\s*[集话期].*$");
    private static final Pattern P_STRIP_EP = Pattern.compile("(?i)(?:^|[\\s._\\-\\[(【])EP\\.?\\s*\\d{1,3}.*$");
    private static final Pattern P_STRIP_E = Pattern.compile("(?i)(?:^|[\\s._\\-\\[(【])E\\d{1,3}(?=$|[\\s._\\-\\])】]).*$");
    private static final Pattern P_STRIP_DASH = Pattern.compile("\\s-\\s\\d{2,3}(?:\\s.*)?$");
    private static final Pattern P_STRIP_TRAIL = Pattern.compile("[\\s._\\-]+$");
    private static final Pattern P_INF_BARE = Pattern.compile("^0*(\\d{1,3})$");
    private static final Pattern P_INF_QUALITY = Pattern.compile("(?i)[ ._-]+(2160p|1080p|720p|480p|4k|uhd|hdr|web[- ]?dl|bluray|blu-ray|bdrip|hdtv|x26[45]|h\\.?26[45]|hevc|aac|dts|atmos).*$");
    private static final Pattern P_INF_TAIL = Pattern.compile("[\\s._\\-\\[(【]0*(\\d{1,3})[\\s._\\-\\])】]*$");
    private static final Pattern P_BASE_SEASON = Pattern.compile("(?i)season\\s*\\d*|第\\s*\\d+\\s*季");
    private static final Pattern P_BASE_NONUM = Pattern.compile("\\d{1,3}$");
    public static int[] parseEpisode(String name) {
        if (name == null) return null;
        String n = baseName(name);
        Matcher m = P_EP_S.matcher(n);
        if (m.find()) return new int[]{Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))};
        m = P_EP_SEASON.matcher(n);
        if (m.find()) return new int[]{Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))};
        m = P_EP_CN.matcher(n);
        if (m.find()) return new int[]{1, Integer.parseInt(m.group(1))};
        m = P_EP_EP.matcher(n);
        if (m.find()) return new int[]{1, Integer.parseInt(m.group(1))};
        m = P_EP_E.matcher(n);
        if (m.find()) return new int[]{1, Integer.parseInt(m.group(1))};
        m = P_EP_DASH.matcher(n);
        if (m.find()) return new int[]{1, Integer.parseInt(m.group(1))};
        return null;
    }
    public static int[] episodeOf(Item it) {
        int[] e = parseEpisode(it.fileName);
        if (e == null) e = parseEpisode(it.title);
        return e;
    }
    /** Normalised title for grouping: lower, no spaces/punct/year/quality tags. */
    public static String normTitle(String t) {
        if (t == null) return "";
        String n = t.toLowerCase(Locale.ROOT);
        n = P_NORM_YEAR.matcher(n).replaceAll(" ");
        n = P_NORM_QUALITY.matcher(n).replaceAll(" ");
        n = P_NORM_PUNCT.matcher(n).replaceAll("");
        return n.trim();
    }
    /** Show name for an episode item: nfo title minus episode marker, else
     *  file name minus episode marker / quality tail. */
    public static String seriesBase(Item it) {
        String t = it.title == null ? "" : it.title.trim();
        String stripped = stripEpisode(t);
        if (normTitle(stripped).length() >= 2) return stripped;
        String f = stripEpisode(baseName(it.fileName == null ? "" : it.fileName));
        // Cut quality tail after episode marker remnants.
        f = P_QUALITY_TAIL.matcher(f).replaceAll("");
        return f.trim();
    }
    static String stripEpisode(String n) {
        if (n == null) return "";
        String s = n;
        s = P_STRIP_S.matcher(s).replaceAll("");
        s = P_STRIP_SEASON.matcher(s).replaceAll("");
        s = P_STRIP_CN.matcher(s).replaceAll("");
        s = P_STRIP_EP.matcher(s).replaceAll("");
        s = P_STRIP_E.matcher(s).replaceAll("");
        s = P_STRIP_DASH.matcher(s).replaceAll("");
        return P_STRIP_TRAIL.matcher(s).replaceAll("").trim();
    }
    /** Series key, or "" if not an episode. Same source only: episodes from
     *  different sources stay separate rather than merging wrongly. */
    public static String seriesKey(Item it) {
        if (episodeOf(it) == null) return "";
        String base = normTitle(seriesBase(it));
        if (base.length() < 2) return "";
        String src = it.srcId == null || it.srcId.isEmpty() ? it.srcName : it.srcId;
        return "series|" + src + "|" + base + "|" + (it.year == null ? "" : it.year.trim());
    }
    /** Duplicate-movie key: same normalised title + year (non-episodes). */
    public static String dupKey(Item it) {
        if (episodeOf(it) != null) return "";
        String base = normTitle(it.title);
        if (base.length() < 2) base = normTitle(stripEpisode(baseName(it.fileName == null ? "" : it.fileName)));
        if (base.length() < 2) return "";
        return "dup|" + base + "|" + (it.year == null ? "" : it.year.trim());
    }
    /** Display group key: series first, then duplicate, else unique per URL. */
    public static String groupKey(Item it) {
        String k = seriesKey(it);
        if (!k.isEmpty()) return k;
        k = dupKey(it);
        if (!k.isEmpty()) return k;
        return "one|" + it.videoUrl;
    }
    /** Episode number guessed from a bare-number name ("01.mkv", "Show 02.mkv").
     *  Only meaningful inside a known series group; never used alone. */
    public static int[] inferredEpisode(Item it) {
        int[] e = episodeOf(it);
        if (e != null) return e;
        String f = baseName(it.fileName == null ? "" : it.fileName);
        Matcher m = P_INF_BARE.matcher(f.trim());
        if (m.find()) return new int[]{1, Integer.parseInt(m.group(1))};
        String g = P_INF_QUALITY.matcher(f).replaceAll("");
        m = P_INF_TAIL.matcher(g.trim());
        if (m.find()) {
            int n = Integer.parseInt(m.group(1));
            if (n > 0 && n < 500) return new int[]{1, n};
        }
        return null;
    }
    public static int[] episodeOfAny(Item it) { return inferredEpisode(it); }
    static String srcKey(Item it) {
        return it.srcId == null || it.srcId.isEmpty()
                ? (it.srcName == null ? "" : it.srcName) : it.srcId;
    }
    static String folderUrl(Item it) {
        String u = it.videoUrl == null ? "" : it.videoUrl;
        int i = u.lastIndexOf('/');
        return i > 0 ? u.substring(0, i) : u;
    }
    static void addBase(Set<String> out, String raw) {
        if (raw == null) return;
        String r = P_BASE_SEASON.matcher(raw).replaceAll(" ");
        String n = normTitle(stripEpisode(r));
        if (n.length() >= 2) out.add(n);
        String noNum = P_BASE_NONUM.matcher(n).replaceAll("");
        if (noNum.length() >= 2 && !noNum.equals(n)) out.add(noNum);
    }
    /** Names an item could be known by: nfo title, file name, series base,
     *  and a show-named category/folder. Used to reunite a series whose
     *  files were only partly recognised as episodes. */
    static Set<String> candidateBases(Item it) {
        Set<String> out = new HashSet<>();
        addBase(out, it.title);
        addBase(out, baseName(it.fileName == null ? "" : it.fileName));
        addBase(out, seriesBase(it));
        String title = normTitle(it.title);
        String cat = normTitle(it.category);
        if (cat.length() >= 2 && title.length() >= 2
                && (cat.contains(title) || title.contains(cat))) out.add(cat);
        String folder = folderUrl(it);
        int i = folder.lastIndexOf('/');
        if (i >= 0) {
            String fn = normTitle(decodePath(folder.substring(i + 1)));
            if (fn.length() >= 2 && title.length() >= 2
                    && (fn.contains(title) || title.contains(fn))) out.add(fn);
        }
        return out;
    }
    static boolean yearCompat(Item a, Item b) {
        String ya = a.year == null ? "" : a.year.trim();
        String yb = b.year == null ? "" : b.year.trim();
        return ya.isEmpty() || yb.isEmpty() || ya.equals(yb);
    }
    static int findRoot(int[] parent, int i) {
        while (parent[i] != i) { parent[i] = parent[parent[i]]; i = parent[i]; }
        return i;
    }
    static void union(int[] parent, int a, int b) {
        int ra = findRoot(parent, a), rb = findRoot(parent, b);
        if (ra != rb) parent[rb] = ra;
    }
    /** Context-aware display grouping for a whole library. Per-item keys
     *  split one show into two cards when only some files carry a recognised
     *  episode marker (recognised -> series group, the rest -> duplicate
     *  group, both badged separately). Here those parts are reunited: any
     *  item sharing the show name (title / file name / show folder) with an
     *  episode item from the same source (year compatible, or same
     *  folder/category when years disagree) joins the series group, so a
     *  show yields exactly one card and same-episode files become lines. */
    public static Map<Item, String> resolveGroupKeys(List<Item> list) {
        Map<Item, String> out = new IdentityHashMap<>();
        int n = list.size();
        int[] parent = new int[n];
        for (int i = 0; i < n; i++) parent[i] = i;
        Map<String, Integer> byKey = new HashMap<>();
        for (int i = 0; i < n; i++) {
            String k = groupKey(list.get(i));
            if (k.startsWith("one|")) continue;
            Integer prev = byKey.put(k, i);
            if (prev != null) union(parent, prev, i);
        }
        // Precompute per-item facts ONCE. The bucket pair loop below used
        // to re-run episode regexes / folder parsing for every pair: a
        // 3000-item shared-base bucket meant ~4.5M regex runs (measured
        // 140s on desktop) and a frozen home screen on the phone.
        boolean[] hasEp = new boolean[n], hasRealEp = new boolean[n];
        String[] srcKeys = new String[n], folders = new String[n],
                normCats = new String[n];
        for (int i = 0; i < n; i++) {
            Item it = list.get(i);
            hasEp[i] = inferredEpisode(it) != null;
            hasRealEp[i] = episodeOf(it) != null;
            srcKeys[i] = srcKey(it);
            folders[i] = folderUrl(it);
            normCats[i] = normTitle(it.category);
        }
        List<Set<String>> bases = new ArrayList<>();
        for (Item it : list) bases.add(candidateBases(it));
        Map<String, List<Integer>> byBase = new HashMap<>();
        for (int i = 0; i < n; i++)
            for (String b : bases.get(i)) {
                List<Integer> bucket = byBase.get(b);
                if (bucket == null) { bucket = new ArrayList<>(); byBase.put(b, bucket); }
                bucket.add(i);
            }
        for (Map.Entry<String, List<Integer>> en : byBase.entrySet()) {
            String base = en.getKey();
            List<Integer> bucket = en.getValue();
            for (int x = 0; x < bucket.size(); x++) for (int y = x + 1; y < bucket.size(); y++) {
                int xi = bucket.get(x), yi = bucket.get(y);
                Item a = list.get(xi), b = list.get(yi);
                if (!hasEp[xi] && !hasEp[yi]) continue; // plain duplicates already keyed
                boolean sameSrc = srcKeys[xi].equals(srcKeys[yi]);
                boolean sameFolder = !folders[xi].isEmpty()
                        && folders[xi].equals(folders[yi]);
                boolean sameCat = a.category != null && a.category.equals(b.category);
                String cat = normCats[xi];
                boolean catSpecific = sameCat && cat.length() >= 2
                        && (cat.contains(base) || base.contains(cat));
                if (sameSrc) {
                    if (yearCompat(a, b) || sameFolder || catSpecific)
                        union(parent, bucket.get(x), bucket.get(y));
                } else if (yearCompat(a, b)
                        && a.year != null && !a.year.trim().isEmpty()
                        && b.year != null && !b.year.trim().isEmpty()) {
                    union(parent, bucket.get(x), bucket.get(y)); // cross-source lines
                }
            }
        }
        // Same folder + same poster/nfo: episode files whose names share
        // nothing (e.g. Chinese vs English titles) still belong together.
        Map<String, Integer> byAsset = new HashMap<>();
        for (int i = 0; i < n; i++) {
            Item it = list.get(i);
            if (!hasEp[i]) continue;
            for (String asset : new String[]{it.posterUrl, it.nfoUrl}) {
                if (asset == null || asset.isEmpty()) continue;
                String k = folders[i] + "|" + asset;
                Integer prev = byAsset.put(k, i);
                if (prev != null) union(parent, prev, i);
            }
        }
        Map<Integer, List<Integer>> comps = new HashMap<>();
        for (int i = 0; i < n; i++) {
            int r = findRoot(parent, i);
            List<Integer> c = comps.get(r);
            if (c == null) { c = new ArrayList<>(); comps.put(r, c); }
            c.add(i);
        }
        for (List<Integer> comp : comps.values()) {
            String key = null;
            Item epItem = null;
            for (int i : comp) if (hasRealEp[i]) { epItem = list.get(i); break; }
            if (epItem == null)
                for (int i : comp) if (hasEp[i]) { epItem = list.get(i); break; }
            if (epItem != null && comp.size() > 1) {
                String base = normTitle(seriesBase(epItem));
                if (base.length() < 2) base = normTitle(epItem.title);
                String year = epItem.year == null ? "" : epItem.year.trim();
                if (year.isEmpty())
                    for (int i : comp) {
                        String yy = list.get(i).year == null ? "" : list.get(i).year.trim();
                        if (!yy.isEmpty()) { year = yy; break; }
                    }
                key = "series|" + srcKey(epItem) + "|" + base + "|" + year;
            } else if (comp.size() > 1) {
                key = dupKey(list.get(comp.get(0)));
                if (key.isEmpty()) key = groupKey(list.get(comp.get(0)));
            } else key = groupKey(list.get(comp.get(0)));
            for (int i : comp) out.put(list.get(i), key);
        }
        return out;
    }
    /** Short category for chips/cards: drop bracketed release-group noise.
     *  "[雅典娜小组@Athena][4K UHD BD蓝光原盘 DiY特效字幕电影合集][1-45部]…" -> "雅典娜合集". */
    public static String shortCategory(String cat) {
        if (cat == null) return "未分类";
        String c = cat.trim();
        if (c.isEmpty()) return "未分类";
        if (c.length() <= 10 && !c.contains("[") && !c.contains("【")) return c;
        String outside = c.replaceAll("\\[[^\\]]*\\]|【[^】]*】|\\([^)]*\\)|（[^）]*）", " ")
                .replaceAll("\\s+", " ").trim();
        if (outside.length() >= 2)
            return outside.length() > 12 ? outside.substring(0, 12) : outside;
        // All-bracket name: first bracket minus 小组@handle, plus 合集 if present.
        Matcher m = Pattern.compile("\\[([^\\]]+)\\]|【([^】]+)】").matcher(c);
        String first = "";
        boolean collection = c.contains("合集");
        if (m.find()) first = m.group(1) != null ? m.group(1) : m.group(2);
        first = first.replaceAll("(?i)小组\\s*@.*$", "").replaceAll("@.*$", "")
                .replaceAll("(?i)\\b(4k|uhd|bd|diy)\\b", " ").replaceAll("\\s+", " ").trim();
        if (first.length() > 8) first = first.substring(0, 8);
        if (first.isEmpty()) first = "合集";
        if (collection && !first.contains("合集")) first = first + "合集";
        return first;
    }

    /** Category = folder two levels up from video (root/category/film/video), else parent. */
    public static String categoryOf(List<String> relSegments) {
        // relSegments: path segments relative to scan root, last = file name
        if (relSegments.size() >= 3) return relSegments.get(relSegments.size() - 3);
        if (relSegments.size() == 2) return relSegments.get(0);
        return "未分类";
    }

    /** Percent-encode one path segment. Keeps RFC3986 pchar characters,
     *  preserves already-valid %XX escapes (no double-encoding of a root
     *  the user pasted encoded), encodes Chinese/space/#/?/bare % etc. */
    public static String encodeSegment(String s) {
        StringBuilder sb = new StringBuilder();
        byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
        for (int i = 0; i < bytes.length; i++) {
            int b = bytes[i] & 0xFF;
            char c = (char) b;
            boolean keep = (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')
                    || (c >= '0' && c <= '9')
                    || "-._~!$&'()*+,;=:@".indexOf(c) >= 0;
            if (keep) { sb.append(c); continue; }
            if (c == '%' && i + 2 < bytes.length
                    && isHex((char) (bytes[i + 1] & 0xFF))
                    && isHex((char) (bytes[i + 2] & 0xFF))) {
                sb.append('%')
                  .append((char) (bytes[i + 1] & 0xFF))
                  .append((char) (bytes[i + 2] & 0xFF));
                i += 2;
                continue;
            }
            sb.append('%');
            sb.append(Character.toUpperCase(Character.forDigit(b >> 4, 16)));
            sb.append(Character.toUpperCase(Character.forDigit(b & 0xF, 16)));
        }
        return sb.toString();
    }
    private static boolean isHex(char c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
    }
    /** Normalise a user-typed source root: trim, drop fragment, strip
     *  trailing slashes (but keep scheme:// intact). */
    public static String normalizeRoot(String base) {
        String b = base == null ? "" : base.trim();
        int hash = b.indexOf('#');
        if (hash > 0) b = b.substring(0, hash);
        int scheme = b.indexOf("://");
        int minLen = scheme >= 0 ? scheme + 3 : 0;
        while (b.length() > minLen && b.endsWith("/"))
            b = b.substring(0, b.length() - 1);
        return b;
    }
    private static String pathOf(String urlOrPath) {
        String s = urlOrPath == null ? "" : urlOrPath.trim();
        int scheme = s.indexOf("://");
        if (scheme >= 0) {
            int slash = s.indexOf('/', scheme + 3);
            s = slash >= 0 ? s.substring(slash) : "/";
        }
        int q = s.indexOf('?');
        if (q >= 0) s = s.substring(0, q);
        int h = s.indexOf('#');
        if (h >= 0) s = s.substring(0, h);
        return s;
    }
    /** Relative path of an href under the requested directory, decoded.
     *  "" = the directory itself, null = href not under it. Handles
     *  encoded hrefs (Chinese, %23, %25…) against a decoded request URL. */
    public static String childRel(String href, String requestUrl) {
        String hp = trimSlash(decodePath(pathOf(href)));
        String rp = trimSlash(decodePath(pathOf(requestUrl)));
        if (hp.equals(rp)) return "";
        if (rp.equals("/") || rp.isEmpty())
            return hp.startsWith("/") ? hp.substring(1) : hp;
        if (hp.startsWith(rp + "/")) return hp.substring(rp.length() + 1);
        return null;
    }
    /** Encode each path segment of a decoded URL/path, keeping scheme+host intact. */
    public static String encodeUrl(String url) {
        String prefix = "", rest = url;
        Matcher m = Pattern.compile("^(https?://[^/]+)(/.*)?$").matcher(url);
        if (m.matches()) { prefix = m.group(1); rest = m.group(2) == null ? "" : m.group(2); }
        StringBuilder sb = new StringBuilder(prefix);
        String[] segs = rest.split("/", -1);
        for (int i = 0; i < segs.length; i++) {
            if (i > 0) sb.append('/');
            sb.append(encodeSegment(segs[i]));
        }
        return sb.toString();
    }
    public static String decodePath(String s) {
        try { return URLDecoder.decode(s.replace("+", "%2B"), "UTF-8"); }
        catch (Exception e) { return s; }
    }
    /** Join base (no trailing slash needed) with a decoded relative path. */
    public static String joinUrl(String base, String relDecoded) {
        String b = normalizeRoot(base);
        String r = relDecoded.startsWith("/") ? relDecoded : "/" + relDecoded;
        return encodeUrl(b + r);
    }

    /** True if a PROPFIND href refers to the requested directory itself. */
    public static boolean isSelfHref(String href, String requestUrl) {
        String rel = childRel(href, requestUrl);
        return rel != null && rel.isEmpty();
    }
    private static String trimSlash(String s) {
        while (s.length() > 1 && s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return s;
    }

    // ---------- PROPFIND over raw socket ----------
    // Android HttpURLConnection rejects the PROPFIND method, so write HTTP by hand.
    // url must already be percent-encoded (see encodeUrl). auth = full Authorization value or null.
    public static class HttpResult {
        public int code; public String body = ""; String location;
        // Streaming (Depth:infinity) results:
        public List<Entry> entries;          // parsed entries, body not retained
        public boolean completeBody;         // body fully read per framing
        public boolean sawMultistatusClose;  // </multistatus> seen
        public boolean truncated;            // hit a size/entry cap
    }

    /** Opens a connected socket; injectable so desktop tests can run the same code over pipes. */
    public interface SocketOpener { Socket open(String host, int port, boolean tls) throws Exception; }
    private static SocketOpener realSockets(final int timeoutMs) {
        return new SocketOpener() {
            public Socket open(String host, int port, boolean tls) throws Exception {
                Socket s = tls ? SSLSocketFactory.getDefault().createSocket() : new Socket();
                s.connect(new InetSocketAddress(host, port), timeoutMs);
                s.setSoTimeout(timeoutMs);
                return s;
            }
        };
    }
    private static final SocketOpener REAL_SOCKETS = realSockets(20000);

    public static HttpResult propfind(String url, String auth) throws Exception {
        return propfind(url, auth, REAL_SOCKETS);
    }
    /** Short-timeout PROPFIND for the per-source connection test. */
    public static HttpResult propfind(String url, String auth, int timeoutMs) throws Exception {
        return propfind(url, auth, realSockets(timeoutMs));
    }
    public static HttpResult propfind(String url, String auth, SocketOpener opener) throws Exception {
        return propfindDepth(url, auth, "1", opener, false);
    }
    /** Depth:infinity recursive listing, entries parsed as a stream so a
     *  2000-film library never materialises one giant XML string.
     *  Caller must validate with infinityUsable() and fall back to BFS. */
    public static HttpResult propfindInfinity(String url, String auth, int timeoutMs)
            throws Exception {
        return propfindDepth(url, auth, "infinity", realSockets(timeoutMs), true);
    }
    public static HttpResult propfindDepth(String url, String auth, String depth,
                                           SocketOpener opener, boolean stream)
            throws Exception {
        String cur = url, curAuth = auth;
        for (int hop = 0; hop <= 5; hop++) {
            HttpResult r = propfindOnce(cur, curAuth, opener, depth, stream);
            if ((r.code == 301 || r.code == 302 || r.code == 307 || r.code == 308)
                    && r.location != null && !r.location.isEmpty()) {
                URL next = new URL(new URL(cur), r.location);
                if (!next.getHost().equalsIgnoreCase(new URL(cur).getHost())) curAuth = null;
                cur = encodeUrl(next.toString());
                continue;
            }
            return r;
        }
        throw new Exception("重定向次数过多");
    }

    private static HttpResult propfindOnce(String url, String auth, SocketOpener opener,
                                           String depth, boolean stream) throws Exception {
        URL u = new URL(url);
        boolean tls = "https".equalsIgnoreCase(u.getProtocol());
        int port = u.getPort() >= 0 ? u.getPort() : (tls ? 443 : 80);
        String path = u.getPath().isEmpty() ? "/" : u.getPath();
        if (u.getQuery() != null) path += "?" + u.getQuery();
        byte[] reqBody = ("<?xml version=\"1.0\"?><propfind xmlns=\"DAV:\"><prop>"
                + "<resourcetype/><getlastmodified/><getcontentlength/><getcontenttype/>"
                + "</prop></propfind>")
                .getBytes(StandardCharsets.UTF_8);
        String hostHdr = u.getHost().contains(":") ? "[" + u.getHost() + "]" : u.getHost();
        if (u.getPort() >= 0) hostHdr += ":" + port;
        StringBuilder sb = new StringBuilder();
        sb.append("PROPFIND ").append(path).append(" HTTP/1.1\r\n");
        sb.append("Host: ").append(hostHdr).append("\r\n");
        if (auth != null && !auth.isEmpty()) sb.append("Authorization: ").append(auth).append("\r\n");
        sb.append("Depth: ").append(depth)
          .append("\r\nContent-Type: application/xml; charset=utf-8\r\n");
        sb.append("Content-Length: ").append(reqBody.length).append("\r\n");
        sb.append("Accept-Encoding: identity\r\nConnection: close\r\n\r\n");

        Socket sock = opener.open(u.getHost(), port, tls);
        try {
            OutputStream os = sock.getOutputStream();
            byte[] head = sb.toString().getBytes(StandardCharsets.UTF_8);
            byte[] req = new byte[head.length + reqBody.length];
            System.arraycopy(head, 0, req, 0, head.length);
            System.arraycopy(reqBody, 0, req, head.length, reqBody.length);
            os.write(req);
            os.flush();
            BufferedInputStream in = new BufferedInputStream(sock.getInputStream());
            String status = readLine(in);
            if (status == null) throw new Exception("服务器没有响应");
            HttpResult r = new HttpResult();
            String[] parts = status.split(" ");
            try { r.code = parts.length > 1 ? Integer.parseInt(parts[1]) : 0; }
            catch (NumberFormatException e) { throw new Exception("服务器响应异常：" + status); }
            Map<String, String> hdr = new HashMap<>();
            String line;
            while ((line = readLine(in)) != null && !line.isEmpty()) {
                int i = line.indexOf(':');
                if (i > 0) hdr.put(line.substring(0, i).trim().toLowerCase(Locale.ROOT),
                        line.substring(i + 1).trim());
            }
            r.location = hdr.get("location");
            InputStream bodyIn = bodyStream(in, hdr, r);
            if (stream && r.code >= 200 && r.code < 300) {
                parsePropfindStream(bodyIn, r);
            } else {
                byte[] body = readN(bodyIn, Long.MAX_VALUE);
                if (body.length >= MAX_BODY) r.truncated = true;
                r.body = new String(body, StandardCharsets.UTF_8);
                r.sawMultistatusClose = Pattern.compile(
                        "(?is)</(?:[^:>/]+:)?multistatus\\s*>").matcher(r.body).find();
            }
            return r;
        } finally {
            try { sock.close(); } catch (Exception ignored) {}
        }
    }

    private static final int MAX_BODY = 8_000_000;
    private static final int MAX_STREAM_ENTRIES = 200_000;

    /** Body stream honouring chunked / content-length framing; sets
     *  r.completeBody=false if the peer closes early. */
    private static InputStream bodyStream(final BufferedInputStream in,
                                          Map<String, String> hdr,
                                          final HttpResult r) {
        String te = hdr.get("transfer-encoding");
        r.completeBody = true;
        if (te != null && te.toLowerCase(Locale.ROOT).contains("chunked")) {
            return new InputStream() {
                long chunkLeft = -1; boolean done = false;
                public int read() throws java.io.IOException {
                    byte[] one = new byte[1];
                    int n = read(one, 0, 1);
                    return n < 0 ? -1 : one[0] & 0xFF;
                }
                public int read(byte[] b, int off, int len) throws java.io.IOException {
                    if (done) return -1;
                    if (chunkLeft == 0) { readLineIo(in); chunkLeft = -1; } // CRLF
                    if (chunkLeft < 0) {
                        String line = readLineIo(in);
                        if (line == null) { r.completeBody = false; done = true; return -1; }
                        int semi = line.indexOf(';');
                        try {
                            chunkLeft = Long.parseLong(
                                    (semi >= 0 ? line.substring(0, semi) : line).trim(), 16);
                        } catch (NumberFormatException e) {
                            r.completeBody = false; done = true; return -1;
                        }
                        if (chunkLeft == 0) {
                            String t;
                            while ((t = readLineIo(in)) != null && !t.isEmpty()) { }
                            done = true; return -1;
                        }
                    }
                    int n = in.read(b, off, (int) Math.min(len, chunkLeft));
                    if (n < 0) { r.completeBody = false; done = true; return -1; }
                    chunkLeft -= n;
                    return n;
                }
            };
        }
        if (hdr.containsKey("content-length")) {
            final long total;
            long parsed;
            try { parsed = Long.parseLong(hdr.get("content-length")); }
            catch (NumberFormatException e) { parsed = -1; }
            total = parsed;
            if (total < 0) r.completeBody = false;
            return new InputStream() {
                long left = Math.max(0, total);
                public int read() throws java.io.IOException {
                    byte[] one = new byte[1];
                    int n = read(one, 0, 1);
                    return n < 0 ? -1 : one[0] & 0xFF;
                }
                public int read(byte[] b, int off, int len) throws java.io.IOException {
                    if (left <= 0) return -1;
                    int n = in.read(b, off, (int) Math.min(len, left));
                    if (n < 0) { r.completeBody = false; left = 0; return -1; }
                    left -= n;
                    return n;
                }
            };
        }
        return in; // close-delimited
    }
    private static String readLineIo(InputStream in) throws java.io.IOException {
        try { return readLine(in); }
        catch (Exception e) {
            if (e instanceof java.io.IOException) throw (java.io.IOException) e;
            throw new java.io.IOException(e);
        }
    }
    /** Incremental multistatus parser: extract each <response> block as it
     *  completes, so memory stays flat on huge recursive listings. */
    public static void parsePropfindStream(InputStream bodyIn, HttpResult r) throws Exception {
        r.entries = new ArrayList<>();
        java.io.Reader reader = new java.io.InputStreamReader(bodyIn, StandardCharsets.UTF_8);
        char[] chunk = new char[8192];
        StringBuilder buf = new StringBuilder();
        Pattern closePat = Pattern.compile("(?is)</(?:[^:>/]+:)?response\\s*>");
        Pattern msClose = Pattern.compile("(?is)</(?:[^:>/]+:)?multistatus\\s*>");
        int n;
        while ((n = reader.read(chunk)) >= 0) {
            buf.append(chunk, 0, n);
            Matcher m = closePat.matcher(buf);
            int consumed = 0;
            while (m.find()) {
                String block = buf.substring(consumed, m.end());
                if (msClose.matcher(block).find()) r.sawMultistatusClose = true;
                List<Entry> one = parsePropfind(block);
                if (!one.isEmpty()) {
                    if (r.entries.size() >= MAX_STREAM_ENTRIES) r.truncated = true;
                    else r.entries.addAll(one);
                }
                consumed = m.end();
            }
            if (consumed > 0) buf.delete(0, consumed);
            if (buf.length() > 2_000_000) { // one response block runaway
                r.truncated = true; r.completeBody = false; break;
            }
        }
        String tail = buf.toString();
        if (msClose.matcher(tail).find()) r.sawMultistatusClose = true;
        if (Pattern.compile("(?is)<(?:[^:>/]+:)?response\\b").matcher(tail).find())
            r.completeBody = false; // dangling half response = truncated
    }
    private static String readLine(InputStream in) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) >= 0) {
            if (c == '\n') break;
            if (c != '\r') b.write(c);
            if (b.size() > 65536) break;
        }
        if (c < 0 && b.size() == 0) return null;
        return b.toString("UTF-8");
    }
    private static byte[] readN(InputStream in, long n) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        long left = n;
        while (left > 0) {
            int r = in.read(buf, 0, (int) Math.min(buf.length, left));
            if (r < 0) break;
            left -= r;
            if (b.size() < MAX_BODY) b.write(buf, 0, Math.min(r, MAX_BODY - b.size()));
        }
        return b.toByteArray();
    }
    private static byte[] readChunked(InputStream in) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        while (true) {
            String line = readLine(in);
            if (line == null) break;
            int semi = line.indexOf(';');
            long size = Long.parseLong((semi >= 0 ? line.substring(0, semi) : line).trim(), 16);
            if (size == 0) {
                String t;
                while ((t = readLine(in)) != null && !t.isEmpty()) { /* trailers */ }
                break;
            }
            byte[] chunk = readN(in, size);
            if (b.size() < MAX_BODY) b.write(chunk, 0, Math.min(chunk.length, MAX_BODY - b.size()));
            readLine(in); // trailing CRLF
        }
        return b.toByteArray();
    }

    // ---------- In-app update: GitHub Release check (v0.4.15) ----------
    // Pure logic so version compare + Release JSON parsing are desktop-tested.
    public static class ReleaseInfo {
        public String tag = "", name = "", notes = "", htmlUrl = "";
        public String apkUrl = "", apkName = "";
        public long apkSize = 0;
    }
    // "v0.4.15" / "0.4.15" / "0.4" -> numeric parts; suffixes ignored.
    static int[] versionParts(String v) {
        if (v == null) return new int[0];
        String t = v.trim();
        if (t.startsWith("v") || t.startsWith("V")) t = t.substring(1);
        String[] seg = t.split("\\.");
        int[] out = new int[seg.length];
        for (int i = 0; i < seg.length; i++) {
            StringBuilder d = new StringBuilder();
            for (int j = 0; j < seg[i].length(); j++) {
                char c = seg[i].charAt(j);
                if (c >= '0' && c <= '9') d.append(c); else break;
            }
            try { out[i] = d.length() == 0 ? 0 : Integer.parseInt(d.toString()); }
            catch (Exception e) { out[i] = 0; }
        }
        return out;
    }
    public static int compareVersions(String a, String b) {
        int[] x = versionParts(a), y = versionParts(b);
        int n = Math.max(x.length, y.length);
        for (int i = 0; i < n; i++) {
            int xi = i < x.length ? x[i] : 0, yi = i < y.length ? y[i] : 0;
            if (xi != yi) return xi < yi ? -1 : 1;
        }
        return 0;
    }
    public static boolean isNewerVersion(String current, String tag) {
        return tag != null && !tag.trim().isEmpty()
                && compareVersions(tag, current) > 0;
    }
    public static String updateHttpErrorText(int code) {
        if (code == 403 || code == 429)
            return "GitHub 限流了（" + code + "），等一会儿再检查更新。";
        if (code == 404) return "还没有发布版（404），稍后再试。";
        return "检查更新失败：GitHub 返回 " + code + "，稍后再试。";
    }
    // Update download mirrors (v0.7.10): GitHub direct is slow on some
    // networks, so race public acceleration prefixes and fall back in
    // order. Mirrors are untrusted transport only; the APK is verified
    // (size/PK/signature) before install. Each entry: {lineName, url}.
    public static java.util.List<String[]> mirrorCandidates(String apkUrl) {
        java.util.List<String[]> out = new java.util.ArrayList<>();
        if (apkUrl == null || apkUrl.trim().isEmpty()) return out;
        String u = apkUrl.trim();
        out.add(new String[]{"GitHub直连", u});
        if (u.contains("github.com/") || u.contains("githubusercontent.com/")) {
            String[][] mirrors = {
                {"加速线路1", "https://ghfast.top/"},
                {"加速线路2", "https://gh-proxy.com/"},
                {"加速线路3", "https://gh.llkk.cc/"},
                {"加速线路4", "https://mirror.ghproxy.com/"},
            };
            for (String[] m : mirrors) out.add(new String[]{m[0], m[1] + u});
        }
        return out;
    }
    // PackageInstaller session result mapping (v0.7.25): status codes
    // mirror android.content.pm.PackageInstaller.STATUS_* values so
    // this stays desktop-testable without the Android runtime.
    // action: 0 = show system confirm, 1 = success, 2 = failure.
    public static int installStatusAction(int status) {
        if (status == -1) return 0; // STATUS_PENDING_USER_ACTION
        if (status == 0) return 1;  // STATUS_SUCCESS
        return 2;
    }
    public static String installStatusText(int status, String msg) {
        switch (status) {
            case -1: return "等你在系统弹窗里确认安装…";
            case 0: return "安装成功，覆盖完成，设置和已扫库都保留。";
            case 1: return "安装失败：系统拒绝（" + safeMsg(msg) + "）。已下载的包还在，点重试安装。";
            case 2: return "安装被取消。已下载的包还在，点重试安装。";
            case 3: return "安装失败：签名不一致（" + safeMsg(msg) + "）。";
            case 4: return "安装失败：包已损坏或不兼容（" + safeMsg(msg) + "）。重新下载再试。";
            case 5: return "安装失败：与已有应用冲突（" + safeMsg(msg) + "）。";
            case 6: return "安装失败：存储空间不够，清理后再点重试安装。";
            case 7: return "安装失败：系统不兼容（" + safeMsg(msg) + "）。";
            default: return "安装失败（状态 " + status + "：" + safeMsg(msg) + "）。已下载的包还在，点重试安装。";
        }
    }
    // v0.7.30: session-only install; never mask the real stage error
    // behind an ACTION_VIEW fallback (OnePlus has no VIEW handler).
    public static String installErrorText(String stage, String cls, String msg) {
        return "系统安装失败（阶段：" + safeMsg(stage) + "；"
                + safeMsg(cls) + "：" + safeMsg(msg)
                + "）。已下载的包还在，点重试安装。";
    }
    static String safeMsg(String m) {
        return m == null || m.trim().isEmpty() ? "无详情" : m.trim();
    }
    // Reuse an already-downloaded update package instead of fetching
    // it again: exact size when known, plausible APK size otherwise.
    public static boolean reuseDownloadedApk(long fileLen, long expected) {
        if (fileLen <= 0) return false;
        if (expected > 0) return fileLen == expected;
        return fileLen > 1_000_000;
    }
    // Minimal JSON string-field reader (GitHub Release payload only):
    // finds "key" : "..." at/after `from`, returns unescaped value or null.
    static String jsonStringField(String json, String key, int from) {
        if (json == null) return null;
        String pat = "\"" + key + "\"";
        int i = json.indexOf(pat, Math.max(0, from));
        if (i < 0) return null;
        i = json.indexOf(':', i + pat.length());
        if (i < 0) return null;
        i++;
        while (i < json.length() && Character.isWhitespace(json.charAt(i))) i++;
        if (i >= json.length() || json.charAt(i) != '"') return null;
        StringBuilder b = new StringBuilder();
        for (i++; i < json.length(); i++) {
            char c = json.charAt(i);
            if (c == '"') return b.toString();
            if (c == '\\' && i + 1 < json.length()) {
                char e = json.charAt(++i);
                switch (e) {
                    case 'n': b.append('\n'); break;
                    case 't': b.append('\t'); break;
                    case 'r': b.append('\r'); break;
                    case 'b': b.append('\b'); break;
                    case 'f': b.append('\f'); break;
                    case 'u':
                        if (i + 4 < json.length()) {
                            try {
                                b.append((char) Integer.parseInt(
                                        json.substring(i + 1, i + 5), 16));
                                i += 4;
                            } catch (Exception ex) { b.append('u'); }
                        } else b.append('u');
                        break;
                    default: b.append(e); break; // \" \\ \/
                }
            } else b.append(c);
        }
        return null; // unterminated
    }
    static long jsonLongField(String json, String key, int from) {
        if (json == null) return 0;
        String pat = "\"" + key + "\"";
        int i = json.indexOf(pat, Math.max(0, from));
        if (i < 0) return 0;
        i = json.indexOf(':', i + pat.length());
        if (i < 0) return 0;
        i++;
        while (i < json.length() && Character.isWhitespace(json.charAt(i))) i++;
        long v = 0; boolean any = false;
        while (i < json.length()) {
            char c = json.charAt(i);
            if (c < '0' || c > '9') break;
            v = v * 10 + (c - '0'); any = true; i++;
        }
        return any ? v : 0;
    }
    // Parse GET /repos/{owner}/{repo}/releases/latest. Picks the first
    // .apk asset. Returns null when there is no usable tag.
    public static ReleaseInfo parseReleaseJson(String json) {
        if (json == null || json.isEmpty()) return null;
        ReleaseInfo r = new ReleaseInfo();
        String tag = jsonStringField(json, "tag_name", 0);
        if (tag == null || tag.trim().isEmpty()) return null;
        r.tag = tag.trim();
        String name = jsonStringField(json, "name", 0);
        r.name = name == null ? "" : name;
        String html = jsonStringField(json, "html_url", 0);
        r.htmlUrl = html == null ? "" : html;
        String body = jsonStringField(json, "body", 0);
        r.notes = body == null ? "" : body.trim();
        int a = json.indexOf("\"assets\"");
        if (a >= 0) {
            int lb = json.indexOf('[', a);
            int rb = lb < 0 ? -1 : json.indexOf(']', lb);
            // Asset objects contain nested uploader objects; scan every
            // "name" inside the assets span and pair it with the following
            // browser_download_url/size in the same object region.
            int scan = lb < 0 ? -1 : lb;
            while (scan >= 0 && (rb < 0 || scan < rb)) {
                String an = jsonStringField(json, "name", scan);
                if (an == null) break;
                int nameAt = json.indexOf("\"name\"", scan);
                if (nameAt < 0 || (rb >= 0 && nameAt > rb)) break;
                if (an.toLowerCase(Locale.US).endsWith(".apk")) {
                    String url = jsonStringField(json, "browser_download_url", nameAt);
                    if (url != null && !url.isEmpty()
                            && (rb < 0 || json.indexOf("\"browser_download_url\"", nameAt) < rb + 4096)) {
                        r.apkName = an;
                        r.apkUrl = url;
                        r.apkSize = jsonLongField(json, "size", nameAt);
                        break;
                    }
                }
                scan = nameAt + 6;
            }
        }
        return r;
    }

    // ---- Detail page (v0.7.0): progress percent + episode ranges ----
    /** 0..100, or -1 when duration unknown / no progress. */
    public static int progressPercent(long posMs, long durMs) {
        if (posMs <= 0 || durMs <= 0) return -1;
        long pct = posMs * 100 / durMs;
        if (pct < 1) pct = 1;
        if (pct > 100) pct = 100;
        return (int) pct;
    }
    /**
     * Detail play pill text: just the action. Episode name / percent
     * used to be appended and ellipsised mid-word on the phone
     * (「继续播放 详情...」); progress is the pill's fill instead.
     */
    public static String playButtonLabel(boolean continuing,
                                         boolean hasResource) {
        return playButtonLabel(continuing, hasResource, true);
    }
    /** No resource yet: while the aggregate search runs the pill says
     *  so; once it finished empty the pill must not stay stuck on
     *  「正在查找资源…」 — it becomes the retry action itself. */
    public static String playButtonLabel(boolean continuing,
                                         boolean hasResource,
                                         boolean searching) {
        if (!hasResource)
            return searching ? "正在搜全部源…" : "全部源都没搜到";
        return continuing ? "▶ 继续播放" : "▶ 立即播放";
    }
    /** Play pill while aggregate search runs: progress, not a hang. */
    public static String aggSearchLabel(int done, int total) {
        return total > 0 ? "正在搜全部源… 已搜 " + done + "/" + total
                : "正在搜全部源…";
    }
    /** Episode range capsules: [startInclusive, endExclusive) chunks. */
    public static java.util.List<int[]> episodeRanges(int count, int per) {
        java.util.List<int[]> out = new java.util.ArrayList<>();
        if (count <= 0 || per <= 0) return out;
        for (int i = 0; i < count; i += per)
            out.add(new int[]{i, Math.min(count, i + per)});
        return out;
    }
    public static String rangeLabel(int[] r) {
        return (r[0] + 1) + "-" + r[1];
    }
    /** Which range chunk an episode index falls in (clamped). */
    public static int rangeIndexFor(int epIndex, int count, int per) {
        if (count <= 0 || per <= 0) return 0;
        int idx = Math.max(0, Math.min(epIndex, count - 1)) / per;
        return Math.min(idx, (count - 1) / per);
    }
    /** Outline radius must never exceed half the view height (R_PILL=999dp
     *  as an outline radius is invalid on some HWUI paths). */
    public static float clampOutlineRadius(float wantPx, int heightPx) {
        if (heightPx <= 0) return 0f;
        return Math.max(0f, Math.min(wantPx, heightPx / 2f));
    }
    /** First lines of a crash dump for the next-launch dialog. */
    public static String crashSummary(String text) {
        if (text == null || text.isEmpty()) return "";
        String[] lines = text.split("\n");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines.length && i < 14; i++) {
            if (sb.length() > 0) sb.append("\n");
            sb.append(lines[i].length() > 160 ? lines[i].substring(0, 160) : lines[i]);
        }
        if (lines.length > 14) sb.append("\n\u2026\uff08\u5168\u6587\u70b9\u590d\u5236\uff09");
        return sb.toString();
    }
    /** Last breadcrumb line of a play log (where playback died). */
    public static String lastCrumb(String text) {
        if (text == null) return "";
        String last = "";
        for (String ln : text.split("\n")) if (!ln.trim().isEmpty()) last = ln.trim();
        return last.length() > 160 ? last.substring(0, 160) : last;
    }
    /** Score is displayable only when present and non-zero; never invent. */
    public static boolean hasScore(String score) {
        if (score == null) return false;
        String t = score.trim();
        return !t.isEmpty() && !t.equals("0") && !t.equals("0.0")
                && !t.equals("0.00");
    }

    /** Local rating value from nfo (0 when absent/unparseable). */
    public static double ratingValue(String rating) {
        if (rating == null) return 0;
        try {
            double d = Double.parseDouble(rating.trim());
            return d > 0 && d <= 10 ? d : 0;
        } catch (Exception e) { return 0; }
    }
    /** 榜单 score: rating first, newer year breaks ties gently. */
    public static double rankScore(String rating, String year) {
        double r = ratingValue(rating);
        if (r <= 0) return 0;
        int y = 0;
        try { y = Integer.parseInt(year == null ? "" : year.trim()); }
        catch (Exception ignored) {}
        return r + Math.max(0, Math.min(30, y - 1995)) * 0.005;
    }

    // ---- Playback black-screen / volume (v0.7.24) ----
    /** Volume to apply on player entry: never start muted by default.
     *  Current non-zero wins; else last saved non-zero; else half. */
    public static int restoredVolume(int cur, int saved, int max) {
        if (max <= 0) return 0;
        if (cur > 0) return Math.min(cur, max);
        if (saved > 0) return Math.min(saved, max);
        return Math.max(1, max / 2);
    }
    /** 0 wait, 1 recover surface, 2 downgrade/switch line.
     *  Black screen = prepared+playing, position advancing, no first
     *  frame rendered. Buffering/paused never counts as black. */
    public static int blackScreenVerdict(boolean firstFrame, boolean playing,
            boolean buffering, long elapsedMs, long posDeltaMs,
            boolean recovered) {
        if (firstFrame || !playing) return 0;
        if (posDeltaMs < 2000) return 0;
        // Buffering flag can stick (BUFFERING_END never fires) while
        // audio/position run on: that is still a black screen.
        if (buffering && elapsedMs < 12000) return 0;
        if (elapsedMs >= 12000) return 2;
        if (elapsedMs >= 6000 && !recovered) return 1;
        if (elapsedMs >= 6000 && recovered && elapsedMs >= 10000) return 2;
        return 0;
    }
    /** Human codec label from mime/profile/color-transfer. */
    /** Player clock like the reference: 00:09 / 02:20, hours only
     *  when needed (1:02:03). Pure. */
    public static String clockLabel(long ms) {
        long s = Math.max(0, ms) / 1000;
        if (s >= 3600)
            return String.format(java.util.Locale.US, "%d:%02d:%02d",
                    s / 3600, (s % 3600) / 60, s % 60);
        return String.format(java.util.Locale.US, "%02d:%02d", s / 60, s % 60);
    }
    /** Resolution badge for the player corner (720 / 1080 / 4K). */
    public static String resolutionBadge(int w, int h) {
        int m = Math.max(w, h), n = Math.min(w, h);
        if (n >= 2000 || m >= 3600) return "4K";
        if (n >= 1400) return "1440";
        if (n >= 1000) return "1080";
        if (n >= 700) return "720";
        if (n >= 460) return "480";
        return n > 0 ? String.valueOf(n) : "";
    }
    public static String codecLabel(String mime, int profile,
            int colorTransfer) {
        String m = mime == null ? "" : mime.toLowerCase(java.util.Locale.ROOT);
        String base;
        if (m.contains("dolby") || m.contains("dvhe") || m.contains("dvh1"))
            base = "杜比视界";
        else if (m.contains("hevc") || m.contains("h265")) base = "HEVC";
        else if (m.contains("avc") || m.contains("h264")) base = "H.264";
        else if (m.contains("av01") || m.contains("av1")) base = "AV1";
        else if (m.contains("vp9")) base = "VP9";
        else if (m.contains("aac") || m.contains("mp4a")) base = "AAC";
        else if (m.contains("eac3") || m.contains("ec-3")) base = "E-AC-3";
        else if (m.contains("ac3")) base = "AC-3";
        else if (m.contains("dts")) base = "DTS";
        else base = m.isEmpty() ? "未知编码" : m;
        // HEVC Main10 profile=2; colorTransfer 6=ST2084(PQ) 7=HLG
        if (base.equals("HEVC") && profile == 2) base += " 10bit";
        if (colorTransfer == 6) base += " HDR(PQ)";
        else if (colorTransfer == 7) base += " HLG";
        return base;
    }
    /** Track preference score (higher better): avoid DV/4K when a
     *  plainer track exists; AAC beats AC3/DTS for audio. */
    public static int trackScore(String mime, int w, int h) {
        String m = mime == null ? "" : mime.toLowerCase(java.util.Locale.ROOT);
        int s = 0;
        if (m.contains("avc") || m.contains("h264")) s += 40;
        else if (m.contains("hevc") || m.contains("h265")) s += 30;
        else if (m.contains("vp9")) s += 20;
        else if (m.contains("av01")) s += 10;
        if (m.contains("dolby") || m.contains("dvhe")) s -= 50;
        if (m.contains("aac") || m.contains("mp4a")) s += 40;
        else if (m.contains("mp3") || m.contains("mpeg")) s += 25;
        else if (m.contains("eac3") || m.contains("ac3")) s += 10;
        else if (m.contains("dts")) s -= 10;
        if (h > 0 && h <= 1080) s += 15;
        else if (h > 2160) s -= 20;
        else if (h > 1080) s -= 5;
        return s;
    }
    public static String diagLine(String vCodec, int vw, int vh,
            String decoder, String aCodec, int surfW, int surfH,
            boolean firstFrame) {
        StringBuilder sb = new StringBuilder("诊断 ");
        sb.append(vCodec == null || vCodec.isEmpty() ? "视频?" : vCodec);
        if (vw > 0 && vh > 0) sb.append(' ').append(vw).append('x').append(vh);
        if (decoder != null && !decoder.isEmpty())
            sb.append(" · 解码 ").append(decoder);
        if (aCodec != null && !aCodec.isEmpty())
            sb.append(" · 音 ").append(aCodec);
        sb.append(" · Surface ").append(surfW).append('x').append(surfH);
        sb.append(firstFrame ? " · 已出首帧" : " · 未出首帧");
        return sb.toString();
    }
}
