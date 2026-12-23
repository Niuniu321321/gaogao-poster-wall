package com.niu.posterwall;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Online sources, phase 1 (pure Java, desktop-testable).
 *
 * Supported for real: TVBox config "sites" of type 0 (MacCMS XML API)
 * and type 1 (MacCMS JSON API). Those are plain HTTP collection APIs:
 * categories / list / search / detail / play urls.
 *
 * NOT supported locally: type 3 sites (jar spiders, CatPaw JS, py
 * crawlers). This app has no JS/Python/dex spider runtime, so those
 * only work through a user-run service (CatPawOpen / drpy-node style
 * HTTP service). Nothing is built in: every config / service address
 * is typed in by the user.
 */
public class Online {

    // ---------- tiny JSON parser (objects/arrays/strings/numbers) ----------
    public static Object parseJson(String s) {
        if (s == null) return null;
        int[] p = {0};
        Object v = readValue(s, p);
        return v;
    }
    static void skipWs(String s, int[] p) {
        while (p[0] < s.length()) {
            char c = s.charAt(p[0]);
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r') p[0]++;
            else if (c == '/' && p[0] + 1 < s.length() && s.charAt(p[0] + 1) == '/') {
                while (p[0] < s.length() && s.charAt(p[0]) != '\n') p[0]++;
            } else break;
        }
    }
    static Object readValue(String s, int[] p) {
        skipWs(s, p);
        if (p[0] >= s.length()) return null;
        char c = s.charAt(p[0]);
        if (c == '{') {
            p[0]++;
            Map<String, Object> m = new LinkedHashMap<>();
            skipWs(s, p);
            if (p[0] < s.length() && s.charAt(p[0]) == '}') { p[0]++; return m; }
            while (p[0] < s.length()) {
                skipWs(s, p);
                String k = readString(s, p);
                skipWs(s, p);
                if (p[0] < s.length() && s.charAt(p[0]) == ':') p[0]++;
                Object v = readValue(s, p);
                if (k != null) m.put(k, v);
                skipWs(s, p);
                if (p[0] < s.length() && s.charAt(p[0]) == ',') { p[0]++; continue; }
                if (p[0] < s.length() && s.charAt(p[0]) == '}') p[0]++;
                break;
            }
            return m;
        }
        if (c == '[') {
            p[0]++;
            List<Object> l = new ArrayList<>();
            skipWs(s, p);
            if (p[0] < s.length() && s.charAt(p[0]) == ']') { p[0]++; return l; }
            while (p[0] < s.length()) {
                l.add(readValue(s, p));
                skipWs(s, p);
                if (p[0] < s.length() && s.charAt(p[0]) == ',') { p[0]++; continue; }
                if (p[0] < s.length() && s.charAt(p[0]) == ']') p[0]++;
                break;
            }
            return l;
        }
        if (c == '"') return readString(s, p);
        int start = p[0];
        while (p[0] < s.length() && ",}] \t\n\r".indexOf(s.charAt(p[0])) < 0) p[0]++;
        String tok = s.substring(start, p[0]);
        if (tok.equals("true")) return Boolean.TRUE;
        if (tok.equals("false")) return Boolean.FALSE;
        if (tok.equals("null") || tok.isEmpty()) return null;
        try { return Double.parseDouble(tok); } catch (Exception e) { return tok; }
    }
    static String readString(String s, int[] p) {
        skipWs(s, p);
        if (p[0] >= s.length() || s.charAt(p[0]) != '"') return null;
        p[0]++;
        StringBuilder sb = new StringBuilder();
        while (p[0] < s.length()) {
            char c = s.charAt(p[0]++);
            if (c == '"') break;
            if (c == '\\' && p[0] < s.length()) {
                char e = s.charAt(p[0]++);
                switch (e) {
                    case 'n': sb.append('\n'); break;
                    case 't': sb.append('\t'); break;
                    case 'r': sb.append('\r'); break;
                    case 'b': sb.append('\b'); break;
                    case 'f': sb.append('\f'); break;
                    case 'u':
                        if (p[0] + 4 <= s.length()) {
                            try {
                                sb.append((char) Integer.parseInt(
                                        s.substring(p[0], p[0] + 4), 16));
                            } catch (Exception ignored) {}
                            p[0] += 4;
                        }
                        break;
                    default: sb.append(e);
                }
            } else sb.append(c);
        }
        return sb.toString();
    }
    @SuppressWarnings("unchecked")
    static Map<String, Object> asMap(Object o) {
        return o instanceof Map ? (Map<String, Object>) o : null;
    }
    @SuppressWarnings("unchecked")
    static List<Object> asList(Object o) {
        return o instanceof List ? (List<Object>) o : null;
    }
    static String str(Map<String, Object> m, String k) {
        if (m == null) return "";
        Object v = m.get(k);
        if (v == null) return "";
        if (v instanceof Double) {
            double d = (Double) v;
            return d == Math.floor(d) ? String.valueOf((long) d) : String.valueOf(d);
        }
        return String.valueOf(v).trim();
    }
    static int num(Map<String, Object> m, String k, int def) {
        String s = str(m, k);
        try { return (int) Double.parseDouble(s); } catch (Exception e) { return def; }
    }

    // ---------- TVBox config ----------
    public static class Site {
        public String key = "", name = "", api = "", ext = "", jar = "";
        public int type = -1;
        public boolean searchable = true;
        /** type3 py spiders run in the embedded Python runtime (v0.6.0);
         *  type3 JS spiders (CatVod-style / drpy rules) run in the
         *  embedded QuickJS runtime (v0.7.18); jar spiders (csp_*)
         *  run in the embedded dex runtime (v0.7.19). */
        /** api path without query, lower-cased, for extension checks. */
        String apiPath() {
            String a = api == null ? "" : api.trim().toLowerCase(Locale.US);
            int q = a.indexOf('?');
            return q > 0 ? a.substring(0, q) : a;
        }
        public boolean isPy() {
            if (type != 3 || !api.startsWith("http")) return false;
            String a = apiPath();
            return a.endsWith(".py") || a.contains(".py/");
        }
        public boolean isJs() {
            if (type != 3 || !api.startsWith("http")) return false;
            String a = apiPath();
            return a.endsWith(".js") || a.contains(".js/");
        }
        public boolean isJar() {
            return type == 3 && !isPy() && !isJs() && JarCore.looksLikeJarApi(api);
        }
        public boolean isLocalSpider() { return isPy() || isJs() || isJar(); }
        public String spiderKind() { return isJs() ? "JS" : isJar() ? "jar" : "py"; }
        /** Runtime plugin gating (v0.7.21): a disabled runtime
         *  locks its source kind instead of running it. */
        public boolean runtimeOff() {
            return isLocalSpider() && !Plugin.runtimeEnabled(
                    Plugin.runtimeIdForKind(spiderKind()));
        }
        public boolean supported() {
            if (runtimeOff()) return false;
            return ((type == 0 || type == 1 || type == 4) && api.startsWith("http"))
                    || isLocalSpider() || type == 3;
        }
        public String kindLabel() {
            if (type == 4) return "服务源·可进";
            if (type == 1) return "JSON源";
            if (type == 0) return "XML源";
            if (runtimeOff()) return spiderKind() + "源·运行时已停用（设置→插件管理可开）";
            if (isPy()) return "py源·本地运行";
            if (isJs()) return "猫源JS·本地运行";
            if (isJar()) return "jar蜘蛛·本地运行";
            if (type == 3) return "type3源·本地运行";
            return "type" + type + "·不支持";
        }
    }

    /**
     * CatPawOpen interface (index.js / index.js.md5): a server bundle
     * (exports.start), not a TVBox config and not a drpy rule. The
     * embedded QuickJS drpy subset cannot run it; recognise it at
     * add time instead of failing silently (2026-12-23 interfaces).
     */
    public static boolean isCatPawInterface(String url) {
        if (url == null) return false;
        String u = url.trim().toLowerCase(Locale.US);
        int q = u.indexOf('?');
        if (q > 0) u = u.substring(0, q);
        while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        return u.endsWith(".js.md5") || u.endsWith("/index.js")
                || u.equals("index.js");
    }
    public static final String CATPAW_MSG =
            "这是猫源接口（CatPawOpen 的 index.js），需要 CatPaw 服务，"
            + "GAOGAO 本地暂时跑不了；记录已保留，以后能跑了再用";

    /** What a config fetch actually returned, for a human error. */
    public static String configBodyKind(String body) {
        if (body == null || body.trim().isEmpty()) return "empty";
        String t = body.trim();
        if (body.contains("PNG") && body.contains("IEND")) return "png";
        if (t.startsWith("<") || t.toLowerCase(Locale.US).contains("<html"))
            return "html";
        if (body.contains("exports.start") || body.contains("exports["))
            return "catpaw-js";
        return "";
    }
    public static String configErrorText(String name, String body) {
        String kind = configBodyKind(body);
        if (kind.equals("png"))
            return "「" + name + "」拉回来的是 PNG 伪装内容，里面没挖到配置"
                    + "（这类接口常按 UA 分流），未设为当前；可换它的 .json 备用接口";
        if (kind.equals("html"))
            return "「" + name + "」拉回来的是网页（官网/跳转页），不是配置，"
                    + "未设为当前；换它的 .json 备用接口试";
        if (kind.equals("catpaw-js")) return "「" + name + "」" + CATPAW_MSG;
        if (kind.equals("empty"))
            return "「" + name + "」返回为空，未设为当前";
        return "「" + name + "」没解析出源：配置可能不是明文 JSON"
                + "（加密/压缩暂不支持），未设为当前";
    }

    /**
     * Config JSON may hide behind a PNG disguise (JSON appended after
     * the image, 嗷呜-style) — dig the object out instead of failing.
     */
    public static String extractConfigJson(String body) {
        if (body == null) return "";
        String t = body.trim();
        if (t.startsWith("{")) return body;
        int from = 0;
        int iend = body.indexOf("IEND");
        if (iend >= 0) from = iend;
        int brace = body.indexOf('{', from);
        if (brace < 0) brace = body.indexOf('{');
        return brace >= 0 ? body.substring(brace) : body;
    }

    public static List<Site> parseTvBoxConfig(String jsonIn) {
        String json = extractConfigJson(jsonIn);
        List<Site> out = new ArrayList<>();
        Map<String, Object> root = asMap(parseJson(json));
        if (root == null) return out;
        List<Object> sites = asList(root.get("sites"));
        if (sites == null) return out;
        String rootSpider = str(root, "spider");
        for (Object o : sites) {
            Map<String, Object> m = asMap(o);
            if (m == null) continue;
            Site s = new Site();
            s.key = str(m, "key");
            s.name = str(m, "name");
            if (s.name.isEmpty()) s.name = s.key;
            s.type = num(m, "type", -1);
            s.api = str(m, "api");
            s.ext = JarCore.extToString(m.get("ext"));
            s.jar = str(m, "jar");
            if (s.jar.isEmpty()) s.jar = rootSpider;
            s.searchable = num(m, "searchable", 1) != 0;
            if (!s.name.isEmpty()) out.add(s);
        }
        return out;
    }

    // ---------- MacCMS collection API ----------
    public static class Cat { public String id = "", name = ""; }
    public static class Vod {
        public String id = "", name = "", pic = "", remarks = "", year = "";
        public String typeName = "", actor = "", director = "", content = "", score = "";
        public String playFrom = "", playUrl = "";
    }
    public static class Episode { public String name = "", url = ""; }
    public static class Line {
        public String name = "";
        public List<Episode> episodes = new ArrayList<>();
    }

    static String enc(String s) {
        try { return URLEncoder.encode(s == null ? "" : s, "UTF-8"); }
        catch (UnsupportedEncodingException e) { return s == null ? "" : s; }
    }
    /** Percent-encode non-ASCII in the path (drpy api urls carry Chinese
     *  source names, e.g. http://127.0.0.1:5757/api/瓜子). */
    public static String encodeApiPath(String api) {
        if (api == null) return "";
        int q = api.indexOf('?');
        String head = q >= 0 ? api.substring(0, q) : api;
        String tail = q >= 0 ? api.substring(q) : "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < head.length(); i++) {
            char c = head.charAt(i);
            if (c < 128) sb.append(c);
            else {
                try {
                    for (byte b : String.valueOf(c).getBytes("UTF-8"))
                        sb.append(String.format("%%%02X", b & 0xff));
                } catch (Exception e) { sb.append(c); }
            }
        }
        return sb + tail;
    }
    static String joinQuery(String api, String query) {
        api = encodeApiPath(api);
        if (api.contains("?")) return api + (api.endsWith("?") || api.endsWith("&") ? "" : "&") + query;
        return api + "?" + query;
    }
    /** Service root -> drpy-node config url; full config url stays as-is. */
    public static String serviceConfigUrl(String base) {
        if (base == null) return "";
        String b = base.trim();
        while (b.endsWith("/")) b = b.substring(0, b.length() - 1);
        if (b.contains("/config/") || b.endsWith("/config")) return b;
        return b + "/config/1";
    }
    /** Category + first page list: ac=list (JSON) / ac=list (XML). */
    public static String listUrl(Site s, String typeId, int page) {
        // type 4 home: bare api returns class + list.
        if (s.type == 4 && (typeId == null || typeId.isEmpty()) && page <= 1)
            return encodeApiPath(s.api);
        String q = "ac=" + (s.type == 1 ? "videolist" : "list")
                + (typeId == null || typeId.isEmpty() ? "" : "&t=" + enc(typeId))
                + "&pg=" + Math.max(1, page);
        return joinQuery(s.api, q);
    }
    public static String searchUrl(Site s, String keyword, int page) {
        return joinQuery(s.api, "ac=" + (s.type == 1 ? "videolist" : "list")
                + "&wd=" + enc(keyword) + "&pg=" + Math.max(1, page));
    }
    public static String detailUrl(Site s, String vodId) {
        return joinQuery(s.api, "ac=" + (s.type == 0 ? "detail" : s.type == 1 ? "videolist" : "list")
                + "&ids=" + enc(vodId));
    }
    /** type 4 play: ?flag=<line>&play=<episode id or url> */
    public static String playUrl(Site s, String flag, String playId) {
        return joinQuery(s.api, "flag=" + enc(flag) + "&play=" + enc(playId));
    }
    /** Merge headers case-insensitively; later maps win. Source
     *  headers like "user-agent" must replace our default
     *  "User-Agent", not sit beside it (proxy would send both,
     *  order undefined, CDN may see the wrong one). */
    public static Map<String, String> mergeHeaders(
            Map<String, String> base, Map<String, String> over) {
        Map<String, String> out = new LinkedHashMap<>();
        for (Map<String, String> m : new Map[]{base, over}) {
            if (m == null) continue;
            for (Map.Entry<String, String> e : m.entrySet()) {
                if (e.getKey() == null || e.getValue() == null) continue;
                String key = e.getKey().trim();
                // Hop-by-hop / authority headers from the source page
                // must not ride to the CDN: a stale Host (or Range /
                // Accept-Encoding) makes CDNs answer 400. Referer /
                // User-Agent / Cookie all pass through.
                String lk = key.toLowerCase(Locale.US);
                if (lk.equals("host") || lk.equals("content-length")
                        || lk.equals("connection") || lk.equals("range")
                        || lk.equals("accept-encoding")
                        || lk.equals("transfer-encoding")) continue;
                String dup = null;
                for (String k : out.keySet())
                    if (k.equalsIgnoreCase(key)) { dup = k; break; }
                if (dup != null) out.remove(dup);
                out.put(key, e.getValue());
            }
        }
        return out;
    }
    public static class PlayResult {
        public String url = "";
        public int parse = 0;
        public Map<String, String> header = new LinkedHashMap<>();
    }
    /** header/headers in any shape spiders return: map, JSON string,
     *  or "Name: value" lines. */
    static Map<String, String> headerMap(Object h) {
        Map<String, String> raw = new LinkedHashMap<>();
        Map<String, Object> hm = asMap(h);
        if (hm == null && h instanceof String
                && ((String) h).trim().startsWith("{"))
            hm = asMap(parseJson(((String) h).trim()));
        if (hm != null) {
            for (Map.Entry<String, Object> e : hm.entrySet())
                if (e.getValue() != null)
                    raw.put(e.getKey(), String.valueOf(e.getValue()));
        } else if (h instanceof String) {
            for (String part : ((String) h).split("[\r\n]+")) {
                int i = part.indexOf(':');
                if (i > 0) raw.put(part.substring(0, i).trim(),
                        part.substring(i + 1).trim());
            }
        }
        return mergeHeaders(null, raw);
    }
    public static PlayResult parsePlayResult(String json) {
        PlayResult r = new PlayResult();
        Map<String, Object> root = asMap(parseJson(json));
        if (root == null) return r;
        Map<String, Object> data = asMap(root.get("data"));
        r.url = str(root, "url");
        if (r.url.isEmpty() && data != null) r.url = str(data, "url");
        r.parse = num(root, "parse", num(root, "jx", 0));
        Object h = root.get("header");
        if (h == null) h = root.get("headers");
        if (h == null && data != null) {
            h = data.get("header");
            if (h == null) h = data.get("headers");
        }
        r.header = headerMap(h);
        // CatVod "url@{headers}" suffix on the play url itself.
        PlayResult split = splitUrlHeaders(r.url);
        if (!split.header.isEmpty()) {
            r.url = split.url;
            r.header = mergeHeaders(split.header, r.header);
        }
        return r;
    }
    /** Split "https://cdn/a.m3u8@{\"Referer\":\"...\"}" into url+headers. */
    public static PlayResult splitUrlHeaders(String url) {
        PlayResult r = new PlayResult();
        r.url = url == null ? "" : url.trim();
        int at = r.url.indexOf("@{");
        if (at > 0) {
            Map<String, String> hm = headerMap(r.url.substring(at + 1));
            if (!hm.isEmpty()) {
                r.header = hm;
                r.url = r.url.substring(0, at).trim();
            }
        }
        return r;
    }
    /** parse=1 (or jx=1): url is a page / aggregate address that must
     *  go through the config's parses, even if it looks direct. */
    public static boolean needsParse(PlayResult r) {
        return r != null && r.parse != 0;
    }

    public static class Page {
        public List<Cat> cats = new ArrayList<>();
        public List<Vod> vods = new ArrayList<>();
        public int page = 1, pageCount = 1, total = 0;
        /** Empty-list diagnostic from the py runner (no tokens). */
        public String diag = "";
    }

    static Vod vodFromJson(Map<String, Object> m) {
        Vod v = new Vod();
        v.id = str(m, "vod_id");
        v.name = str(m, "vod_name");
        v.pic = str(m, "vod_pic");
        v.remarks = str(m, "vod_remarks");
        v.year = str(m, "vod_year");
        v.typeName = str(m, "type_name");
        v.actor = str(m, "vod_actor");
        v.director = str(m, "vod_director");
        v.score = str(m, "vod_score");
        v.content = stripHtml(str(m, "vod_content"));
        if (v.content.isEmpty()) v.content = stripHtml(str(m, "vod_blurb"));
        v.playFrom = str(m, "vod_play_from");
        v.playUrl = str(m, "vod_play_url");
        return v;
    }
    public static String stripHtml(String s) {
        if (s == null) return "";
        return Core.unescapeXml(s.replaceAll("(?is)<br\\s*/?>", "\n")
                .replaceAll("(?is)<[^>]+>", "")).trim();
    }

    public static Page parseMacJson(String json) {
        Page pg = new Page();
        Map<String, Object> root = asMap(parseJson(json));
        if (root == null) return pg;
        pg.page = num(root, "page", 1);
        pg.pageCount = num(root, "pagecount", 1);
        pg.total = num(root, "total", 0);
        pg.diag = str(root, "_diag");
        List<Object> cls = asList(root.get("class"));
        if (cls != null) for (Object o : cls) {
            Map<String, Object> m = asMap(o);
            if (m == null) continue;
            Cat c = new Cat();
            c.id = str(m, "type_id");
            c.name = str(m, "type_name");
            if (!c.id.isEmpty() && !c.name.isEmpty()) pg.cats.add(c);
        }
        List<Object> list = asList(root.get("list"));
        if (list != null) for (Object o : list) {
            Map<String, Object> m = asMap(o);
            if (m == null) continue;
            Vod v = vodFromJson(m);
            if (!v.name.isEmpty()) pg.vods.add(v);
        }
        return pg;
    }

    static String xmlTag(String xml, String tag) {
        Matcher m = Pattern.compile("(?is)<" + tag + "(?:\\s[^>]*)?>(.*?)</" + tag + ">")
                .matcher(xml);
        if (!m.find()) return "";
        String v = m.group(1).trim();
        if (v.startsWith("<![CDATA[") && v.endsWith("]]>"))
            v = v.substring(9, v.length() - 3);
        return Core.unescapeXml(v).trim();
    }
    static String xmlAttr(String tagText, String attr) {
        Matcher m = Pattern.compile(attr + "\\s*=\\s*\"([^\"]*)\"").matcher(tagText);
        return m.find() ? Core.unescapeXml(m.group(1)) : "";
    }
    /** MacCMS XML: <rss><list page pagecount><video>...<dl><dd flag=..>eps</dd></dl> */
    public static Page parseMacXml(String xml) {
        Page pg = new Page();
        if (xml == null) return pg;
        Matcher lm = Pattern.compile("(?is)<list\\s([^>]*)>").matcher(xml);
        if (lm.find()) {
            try { pg.page = Integer.parseInt(xmlAttr(lm.group(1), "page")); } catch (Exception ignored) {}
            try { pg.pageCount = Integer.parseInt(xmlAttr(lm.group(1), "pagecount")); } catch (Exception ignored) {}
            try { pg.total = Integer.parseInt(xmlAttr(lm.group(1), "recordcount")); } catch (Exception ignored) {}
        }
        Matcher cm = Pattern.compile("(?is)<ty\\s+id=\"([^\"]*)\"[^>]*>(.*?)</ty>").matcher(xml);
        while (cm.find()) {
            Cat c = new Cat();
            c.id = Core.unescapeXml(cm.group(1));
            c.name = stripHtml(cm.group(2));
            if (!c.id.isEmpty() && !c.name.isEmpty()) pg.cats.add(c);
        }
        Matcher vm = Pattern.compile("(?is)<video>(.*?)</video>").matcher(xml);
        while (vm.find()) {
            String x = vm.group(1);
            Vod v = new Vod();
            v.id = xmlTag(x, "id");
            v.name = xmlTag(x, "name");
            v.pic = xmlTag(x, "pic");
            v.remarks = xmlTag(x, "note");
            v.year = xmlTag(x, "year");
            v.typeName = xmlTag(x, "type");
            v.actor = xmlTag(x, "actor");
            v.director = xmlTag(x, "director");
            v.score = xmlTag(x, "score");
            v.content = stripHtml(xmlTag(x, "des"));
            StringBuilder from = new StringBuilder(), urls = new StringBuilder();
            Matcher dm = Pattern.compile("(?is)<dd\\s+flag=\"([^\"]*)\"[^>]*>(.*?)</dd>").matcher(x);
            while (dm.find()) {
                if (from.length() > 0) { from.append("$$$"); urls.append("$$$"); }
                from.append(Core.unescapeXml(dm.group(1)));
                String body = dm.group(2).trim();
                if (body.startsWith("<![CDATA[") && body.endsWith("]]>"))
                    body = body.substring(9, body.length() - 3);
                urls.append(Core.unescapeXml(body).trim());
            }
            v.playFrom = from.toString();
            v.playUrl = urls.toString();
            if (!v.name.isEmpty()) pg.vods.add(v);
        }
        return pg;
    }

    /**
     * vod_play_from / vod_play_url: lines split by $$$, episodes by #,
     * each episode "name$url" (name optional).
     */
    /**
     * A chart aggregator dressed as a source (line named 豆瓣/TMDB,
     * or an episode literally named 详情) carries no playable
     * address — only a detail/trailer page. 真机 2026-12-23:
     * 《八仙！》only line was 豆瓣/详情，played 12s of nothing.
     * Such entries never reach the detail page or continue row.
     */
    public static boolean isFakeEpisode(String lineName, String epName) {
        String l = lineName == null ? "" : lineName.trim();
        String e = epName == null ? "" : epName.trim();
        return l.equals("豆瓣") || l.equalsIgnoreCase("TMDB")
                || e.equals("详情");
    }

    public static List<Line> parsePlayLines(String playFrom, String playUrl) {
        List<Line> out = new ArrayList<>();
        if (playUrl == null || playUrl.trim().isEmpty()) return out;
        String[] froms = (playFrom == null ? "" : playFrom).split("\\$\\$\\$", -1);
        String[] groups = playUrl.split("\\$\\$\\$", -1);
        for (int i = 0; i < groups.length; i++) {
            Line line = new Line();
            line.name = i < froms.length && !froms[i].trim().isEmpty()
                    ? froms[i].trim() : "线路" + (i + 1);
            for (String ep : groups[i].split("#")) {
                ep = ep.trim();
                if (ep.isEmpty()) continue;
                Episode e = new Episode();
                int d = ep.indexOf('$');
                if (d >= 0) {
                    e.name = ep.substring(0, d).trim();
                    e.url = ep.substring(d + 1).trim();
                } else {
                    e.url = ep;
                }
                if (e.name.isEmpty()) e.name = "第" + (line.episodes.size() + 1) + "集";
                if (isFakeEpisode(line.name, e.name)) continue;
                if (!e.url.isEmpty()) line.episodes.add(e); // type4 episode ids may not be urls
            }
            if (!line.episodes.isEmpty()) out.add(line);
        }
        return out;
    }

    /** Name for a single .py source when user leaves it blank: file base name. */
    public static String pyNameFromUrl(String url) {
        if (url == null) return "py源";
        String u = url.trim();
        int q = u.indexOf('?');
        if (q > 0) u = u.substring(0, q);
        while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        int slash = u.lastIndexOf('/');
        String file = slash >= 0 ? u.substring(slash + 1) : u;
        try { file = java.net.URLDecoder.decode(file, "UTF-8"); } catch (Exception ignored) {}
        String low = file.toLowerCase(Locale.US);
        if (low.endsWith(".py") || low.endsWith(".js"))
            file = file.substring(0, file.length() - 3);
        return file.isEmpty() ? "py源" : file;
    }
    /** Single user-added py sources, stored as JSON [{"name":..,"url":..}]. */
    public static List<Site> parseSinglePy(String json) {
        List<Site> out = new ArrayList<>();
        List<Object> arr = asList(parseJson(json == null ? "[]" : json));
        if (arr == null) return out;
        for (Object o : arr) {
            Map<String, Object> m = asMap(o);
            if (m == null) continue;
            String url = str(m, "url");
            if (!url.startsWith("http")) continue;
            Site s = new Site();
            s.type = 3;
            s.api = url;
            s.name = str(m, "name");
            if (s.name.isEmpty()) s.name = pyNameFromUrl(url);
            s.key = "single_" + Integer.toHexString(url.hashCode());
            out.add(s);
        }
        return out;
    }

    // ---------- TVBox parses (user config supplied, none built in) ----------
    public static class Parse {
        public String name = "", url = "";
        public int type = -1; // 0 = web page to sniff, 1 = JSON API, 3 = aggregate (skip)
        public List<String> flags = new ArrayList<>();
        public Map<String, String> header = new LinkedHashMap<>();
    }
    public static List<Parse> parseParses(String jsonIn) {
        List<Parse> out = new ArrayList<>();
        Map<String, Object> root = asMap(parseJson(extractConfigJson(jsonIn)));
        if (root == null) return out;
        List<Object> arr = asList(root.get("parses"));
        if (arr == null) return out;
        for (Object o : arr) {
            Map<String, Object> m = asMap(o);
            if (m == null) continue;
            Parse p = new Parse();
            p.name = str(m, "name");
            p.url = str(m, "url");
            Object t = m.get("type");
            p.type = t instanceof Number ? ((Number) t).intValue()
                    : num(m, "type", -1);
            Map<String, Object> ext = asMap(m.get("ext"));
            if (ext != null) {
                List<Object> fl = asList(ext.get("flag"));
                if (fl != null) for (Object f : fl)
                    if (f != null) p.flags.add(String.valueOf(f));
                Map<String, Object> hm = asMap(ext.get("header"));
                if (hm != null) {
                    Map<String, String> raw = new LinkedHashMap<>();
                    for (Map.Entry<String, Object> e : hm.entrySet())
                        if (e.getValue() != null)
                            raw.put(e.getKey(), String.valueOf(e.getValue()));
                    p.header = mergeHeaders(null, raw);
                }
            }
            if ((p.type == 0 || p.type == 1) && p.url.startsWith("http"))
                out.add(p);
        }
        return out;
    }
    /** Parses usable for a line flag: flag-matching first, then
     *  flagless ones. Non-matching flag-restricted parses skipped. */
    public static List<Parse> parseCandidates(List<Parse> parses, String flag) {
        List<Parse> match = new ArrayList<>(), any = new ArrayList<>();
        if (parses == null) return match;
        String f = flag == null ? "" : flag.toLowerCase(Locale.US);
        for (Parse p : parses) {
            if (p.flags.isEmpty()) { any.add(p); continue; }
            for (String pf : p.flags) {
                String k = pf.toLowerCase(Locale.US);
                if (!k.isEmpty() && (f.contains(k) || k.contains(f))) {
                    match.add(p); break;
                }
            }
        }
        match.addAll(any);
        return match;
    }
    public static String parseRequestUrl(Parse p, String playUrl) {
        String u = p.url;
        if (u.endsWith("=") || u.contains("url=")) return u + enc(playUrl);
        return joinQuery(u, "url=" + enc(playUrl));
    }
    /** JSON parse-API response -> direct url + headers (or empty url). */
    public static PlayResult parseParseResponse(String json) {
        PlayResult r = new PlayResult();
        if (json == null) return r;
        String t = json.trim();
        if (t.startsWith("http") && !t.contains(" ") && !t.contains("\n")) {
            r.url = t; return r;
        }
        Map<String, Object> root = asMap(parseJson(t));
        if (root == null) return r;
        r.url = firstUrl(root);
        Map<String, Object> data = asMap(root.get("data"));
        if (r.url.isEmpty() && data != null) r.url = firstUrl(data);
        Object h = root.get("header");
        if (h == null) h = root.get("headers");
        if (h == null && data != null) {
            h = data.get("header");
            if (h == null) h = data.get("headers");
        }
        r.header = headerMap(h);
        PlayResult split = splitUrlHeaders(r.url);
        if (!split.header.isEmpty()) {
            r.url = split.url;
            r.header = mergeHeaders(split.header, r.header);
        }
        return r;
    }
    private static String firstUrl(Map<String, Object> m) {
        for (String k : new String[]{"url", "playUrl", "play_url", "video", "link"}) {
            String v = str(m, k);
            if (v.startsWith("http")) return v;
        }
        return "";
    }
    // ---------- vod_pic resolution ----------
    public static class Pic {
        public String url = "";
        public Map<String, String> header = new LinkedHashMap<>();
    }
    /** scheme://host[:port]/ of an absolute url, else "". */
    public static String origin(String url) {
        if (url == null) return "";
        int i = url.indexOf("://");
        if (i < 0) return "";
        int j = url.indexOf('/', i + 3);
        return (j < 0 ? url : url.substring(0, j)) + "/";
    }
    /**
     * Normalise a vod_pic value into a fetchable absolute url + headers.
     * Sources variously return: absolute urls, protocol-relative //host/x,
     * root-relative /x, plain relative x.jpg (against the site api), and
     * CatVod-style "url@{\"Referer\":\"...\"}" with anti-hotlink headers.
     * Spaces are percent-encoded (HttpURLConnection rejects raw spaces).
     */
    public static Pic resolvePic(String pic, String siteApi) {
        Pic p = new Pic();
        if (pic == null) return p;
        String u = pic.trim().replace("\\", "/");
        int at = u.indexOf("@{");
        if (at > 0) {
            Map<String, Object> hm = asMap(parseJson(u.substring(at + 1)));
            if (hm != null) {
                Map<String, String> raw = new LinkedHashMap<>();
                for (Map.Entry<String, Object> e : hm.entrySet())
                    if (e.getValue() != null)
                        raw.put(e.getKey(), String.valueOf(e.getValue()));
                p.header = mergeHeaders(null, raw);
            }
            u = u.substring(0, at).trim();
        }
        if (u.startsWith("//")) {
            String scheme = "https";
            if (siteApi != null && siteApi.startsWith("http://")) scheme = "http";
            u = scheme + ":" + u;
        } else if (!u.startsWith("http://") && !u.startsWith("https://")) {
            String base = origin(siteApi);
            if (!base.isEmpty() && !u.isEmpty())
                u = u.startsWith("/") ? base + u.substring(1) : base + u;
            else u = "";
        }
        p.url = u.replace(" ", "%20");
        return p;
    }
    public static boolean isDirectPlayable(String url) {
        if (url == null) return false;
        String u = url.toLowerCase(Locale.US);
        int q = u.indexOf('?');
        if (q > 0) u = u.substring(0, q);
        return u.endsWith(".m3u8") || u.endsWith(".mp4") || u.endsWith(".mkv")
                || u.endsWith(".ts") || u.endsWith(".flv") || u.contains(".m3u8");
    }

    // ---------- saved TVBox configs (v0.7.20 multi-config) ----------
    public static class ConfigEntry {
        public String name = "", url = "";
        public ConfigEntry() {}
        public ConfigEntry(String n, String u) { name = n; url = u; }
    }
    static String jsonEsc(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (c == '"') b.append("\\\"");
            else if (c == '\\') b.append("\\\\");
            else if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
            else b.append(c);
        }
        return b.toString();
    }
    /** Default display name from a config url: host + file stem. */
    public static String configNameFromUrl(String url) {
        if (url == null) return "配置";
        String u = url.trim();
        String host = origin(u).replace("https://", "").replace("http://", "");
        if (host.endsWith("/")) host = host.substring(0, host.length() - 1);
        String path = u;
        int q = path.indexOf('?'); if (q > 0) path = path.substring(0, q);
        int sl = path.lastIndexOf('/');
        String file = sl >= 0 ? path.substring(sl + 1) : "";
        if (file.endsWith(".json")) file = file.substring(0, file.length() - 5);
        if (!host.isEmpty() && !file.isEmpty()) return host + "/" + file;
        return host.isEmpty() ? "配置" : host;
    }
    /** Parse saved configs; legacy single url migrates in as first entry. */
    public static List<ConfigEntry> parseConfigs(String json, String legacyUrl) {
        List<ConfigEntry> out = new ArrayList<>();
        Object v = parseJson(json == null ? "" : json);
        if (v instanceof List) {
            for (Object o : (List<?>) v) {
                Map<String, Object> m = asMap(o);
                if (m == null) continue;
                String url = str(m, "url").trim();
                if (url.isEmpty()) continue;
                String name = str(m, "name").trim();
                boolean dup = false;
                for (ConfigEntry e : out) if (e.url.equals(url)) dup = true;
                if (!dup) out.add(new ConfigEntry(
                        name.isEmpty() ? configNameFromUrl(url) : name, url));
            }
        }
        if (out.isEmpty() && legacyUrl != null && legacyUrl.trim().startsWith("http"))
            out.add(new ConfigEntry(configNameFromUrl(legacyUrl.trim()),
                    legacyUrl.trim()));
        return out;
    }
    public static String serializeConfigs(List<ConfigEntry> list) {
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) b.append(',');
            b.append("{\"name\":\"").append(jsonEsc(list.get(i).name))
             .append("\",\"url\":\"").append(jsonEsc(list.get(i).url)).append("\"}");
        }
        return b.append(']').toString();
    }
    /** Add or update (same url renames); returns index, -1 if url invalid. */
    public static int upsertConfig(List<ConfigEntry> list, String name, String url) {
        if (url == null || !url.trim().startsWith("http")) return -1;
        url = url.trim();
        String n = name == null ? "" : name.trim();
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).url.equals(url)) {
                if (!n.isEmpty()) list.get(i).name = n;
                return i;
            }
        }
        list.add(new ConfigEntry(n.isEmpty() ? configNameFromUrl(url) : n, url));
        return list.size() - 1;
    }
    /** Current entry: saved current url if still present, else first. */
    public static ConfigEntry currentConfig(List<ConfigEntry> list, String curUrl) {
        if (list == null || list.isEmpty()) return null;
        if (curUrl != null)
            for (ConfigEntry e : list) if (e.url.equals(curUrl.trim())) return e;
        return list.get(0);
    }

    // ---------- Aggregate ranking / dedupe (v0.7.32) ----------
    /** Title compare key: punctuation/space/case removed. */
    public static String normTitle(String t) {
        if (t == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (Character.isLetterOrDigit(c))
                sb.append(Character.toLowerCase(c));
        }
        return sb.toString();
    }
    /** 0 exact+year, 1 exact, 2 contains(+year first), 3 other. */
    public static int matchRank(String keyword, String year, Vod v) {
        if (v == null) return 3;
        String k = normTitle(keyword), n = normTitle(v.name);
        boolean yearOk = year == null || year.isEmpty()
                || v.year == null || v.year.isEmpty()
                || v.year.contains(year) || year.contains(v.year);
        if (!k.isEmpty() && k.equals(n)) return yearOk ? 0 : 1;
        if (!k.isEmpty() && (n.contains(k) || k.contains(n)))
            return yearOk ? 2 : 3;
        return 4;
    }
    /** One source contributes only its single best match. */
    public static Vod bestVod(String keyword, String year,
                              List<Vod> vods) {
        Vod best = null; int bestRank = Integer.MAX_VALUE;
        if (vods != null) for (Vod v : vods) {
            int r = matchRank(keyword, year, v);
            if (r < bestRank) { bestRank = r; best = v; }
        }
        return best;
    }
    public static class AggHit {
        public Site site; public Vod vod; public int rank; public long ms;
        public AggHit(Site s, Vod v, int r, long m) {
            site = s; vod = v; rank = r; ms = m;
        }
    }
    public static void sortAggHits(List<AggHit> hits) {
        java.util.Collections.sort(hits, (a, b) -> {
            if (a.rank != b.rank) return Integer.compare(a.rank, b.rank);
            return Long.compare(a.ms, b.ms);
        });
    }

    // ---------- Source health (v0.7.32) ----------
    public static final int HEALTH_UNTESTED = 0, HEALTH_OK = 1,
            HEALTH_DEAD = 2;
    public static class Health {
        public int state = HEALTH_UNTESTED;
        public long ms, at;
        public int fails;
        public String reason = "";
    }
    public static String healthEncode(Health h) {
        if (h == null) return "";
        return h.state + "|" + h.ms + "|" + h.fails + "|" + h.at + "|"
                + (h.reason == null ? "" : h.reason.replace('|', '/')
                        .replace('\n', ' ').replace('\t', ' '));
    }
    public static Health healthDecode(String s) {
        Health h = new Health();
        if (s == null || s.isEmpty()) return h;
        String[] p = s.split("\\|", -1);
        try {
            if (p.length > 0) h.state = Integer.parseInt(p[0]);
            if (p.length > 1) h.ms = Long.parseLong(p[1]);
            if (p.length > 2) h.fails = Integer.parseInt(p[2]);
            if (p.length > 3) h.at = Long.parseLong(p[3]);
            if (p.length > 4) h.reason = p[4];
        } catch (Exception ignored) {}
        return h;
    }
    /** Whole health map as key\tencoded lines for SharedPreferences. */
    public static String healthMapEncode(Map<String, Health> map) {
        StringBuilder sb = new StringBuilder();
        if (map != null) for (Map.Entry<String, Health> e : map.entrySet())
            sb.append(e.getKey()).append('\t')
                    .append(healthEncode(e.getValue())).append('\n');
        return sb.toString();
    }
    public static Map<String, Health> healthMapDecode(String raw) {
        Map<String, Health> out = new java.util.HashMap<>();
        if (raw == null) return out;
        for (String ln : raw.split("\n")) {
            int t = ln.indexOf('\t');
            if (t > 0) out.put(ln.substring(0, t),
                    healthDecode(ln.substring(t + 1)));
        }
        return out;
    }
    /** Aggregate order: known-good fastest first, untested next,
     *  known-dead skipped entirely (revivable via 测源). */
    public static List<Site> aggOrder(List<Site> sites,
            Map<String, Health> health, java.util.function.Function<Site, String> keyOf) {
        List<Site> ok = new ArrayList<>(), untested = new ArrayList<>();
        if (sites != null) for (Site s : sites) {
            Health h = health == null ? null : health.get(keyOf.apply(s));
            if (h != null && h.state == HEALTH_DEAD) continue;
            if (h != null && h.state == HEALTH_OK) ok.add(s);
            else untested.add(s);
        }
        java.util.Collections.sort(ok, (a, b) -> Long.compare(
                health.get(keyOf.apply(a)).ms,
                health.get(keyOf.apply(b)).ms));
        ok.addAll(untested);
        return ok;
    }
    public static int[] healthCounts(List<Site> sites,
            Map<String, Health> health, java.util.function.Function<Site, String> keyOf) {
        int ok = 0, dead = 0, untested = 0;
        if (sites != null) for (Site s : sites) {
            Health h = health == null ? null : health.get(keyOf.apply(s));
            if (h != null && h.state == HEALTH_OK) ok++;
            else if (h != null && h.state == HEALTH_DEAD) dead++;
            else untested++;
        }
        return new int[]{ok, dead, untested};
    }
    public static String healthSummary(int total, int ok, int dead) {
        return "共 " + total + " 个，通 " + ok + "，失效 " + dead;
    }
    /** Human reason for a failed probe/search. */
    public static String healthReason(String msg) {
        String m = msg == null ? "" : msg;
        String low = m.toLowerCase(Locale.US);
        if (low.contains("timeout") || low.contains("timed out"))
            return "超时";
        if (m.contains("HTTP 403")) return "被拦（403）";
        if (m.contains("HTTP 404")) return "地址没了（404）";
        if (m.contains("HTTP 5")) return "服务器出错（" + m.trim() + "）";
        if (m.contains("HTTP")) return m.trim();
        if (low.contains("unknownhost") || low.contains("unable to resolve"))
            return "域名解析不了";
        if (low.contains("connect") || low.contains("refused"))
            return "连不上";
        if (low.contains("ssl") || low.contains("certificate"))
            return "证书问题";
        return m.length() > 40 ? m.substring(0, 40) : m;
    }

    // ---------- Redirect-following fetch (v0.7.32) ----------
    /** HttpURLConnection won't follow http->https (嗷呜 /tv 302s to a
     *  PNG-disguised config on another host) and chokes on Chinese
     *  domains, so config/source fetches follow redirects manually:
     *  up to 5 hops, relative Location, IDNA hosts, loop detection. */
    public static class Resp {
        public int code;
        public String location = "";
        public byte[] bytes = new byte[0];
        public String body() {
            return new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
        }
    }
    public interface Fetcher { Resp fetch(String url) throws Exception; }
    public static boolean isRedirect(int code) {
        return code == 301 || code == 302 || code == 303
                || code == 307 || code == 308;
    }
    /** Percent-encode non-ASCII and IDNA-encode the host. */
    public static String idnaUrl(String url) {
        if (url == null) return "";
        String u = url.trim();
        int schemeEnd = u.indexOf("://");
        if (schemeEnd < 0) return encodeNonAscii(u);
        String scheme = u.substring(0, schemeEnd);
        String rest = u.substring(schemeEnd + 3);
        int slash = rest.indexOf('/');
        String authority = slash >= 0 ? rest.substring(0, slash) : rest;
        String tail = slash >= 0 ? rest.substring(slash) : "";
        String host = authority, port = "";
        int colon = authority.lastIndexOf(':');
        if (colon > 0 && authority.substring(colon + 1)
                .matches("[0-9]+")) {
            host = authority.substring(0, colon);
            port = authority.substring(colon);
        }
        try { host = java.net.IDN.toASCII(host); }
        catch (Exception ignored) {}
        return scheme + "://" + host + port + encodeNonAscii(tail);
    }
    static String encodeNonAscii(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < 128 && c != ' ') sb.append(c);
            else {
                for (byte b : String.valueOf(c).getBytes(
                        java.nio.charset.StandardCharsets.UTF_8))
                    sb.append(String.format("%%%02X", b & 0xff));
            }
        }
        return sb.toString();
    }
    /** Resolve a Location header against the current URL. */
    public static String resolveRedirect(String current, String location) {
        if (location == null) return "";
        String loc = location.trim();
        if (loc.isEmpty()) return "";
        try {
            java.net.URL next = new java.net.URL(
                    new java.net.URL(idnaUrl(current)), loc);
            return idnaUrl(next.toString());
        } catch (Exception e) {
            return idnaUrl(loc);
        }
    }
    public static Resp fetchFollowing(Fetcher f, String url, int maxHops)
            throws Exception {
        String cur = idnaUrl(url);
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int hop = 0; ; hop++) {
            if (!seen.add(cur))
                throw new Exception("重定向环：" + cur);
            Resp r = f.fetch(cur);
            if (isRedirect(r.code) && r.location != null
                    && !r.location.trim().isEmpty()) {
                if (hop >= maxHops)
                    throw new Exception("重定向次数过多（超过 "
                            + maxHops + " 跳）");
                cur = resolveRedirect(cur, r.location);
                continue;
            }
            if (r.code < 200 || r.code >= 300)
                throw new Exception("HTTP " + r.code);
            return r;
        }
    }
}
