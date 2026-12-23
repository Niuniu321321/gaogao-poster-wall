package com.niu.posterwall;

import java.util.List;
import java.util.Map;

/**
 * Pure logic for TVBox jar spiders (v0.7.19), desktop-testable:
 * spider-jar url parsing ("url;md5;xxxx"), csp_ api -> class name,
 * and ext re-serialisation (configs give ext as string, object or
 * array; spiders want a string).
 */
public class JarCore {

    /** "https://x/spider.jar;md5;8e80..." -> [url, md5]; plain url -> [url, ""]. */
    public static String[] parseSpiderUrl(String raw) {
        String s = raw == null ? "" : raw.trim();
        String md5 = "";
        int i = s.indexOf(";md5;");
        if (i > 0) {
            md5 = s.substring(i + 5).trim();
            s = s.substring(0, i).trim();
        } else {
            int j = s.indexOf(';');
            if (j > 0) s = s.substring(0, j).trim();
        }
        return new String[]{s, md5};
    }

    /** csp_Gulu -> com.github.catvod.spider.Gulu; full class name stays. */
    public static String className(String api) {
        String a = api == null ? "" : api.trim();
        if (a.startsWith("csp_")) return "com.github.catvod.spider." + a.substring(4);
        return a;
    }

    public static boolean looksLikeJarApi(String api) {
        if (api == null) return false;
        String a = api.trim();
        if (a.startsWith("http")) return false;
        return a.startsWith("csp_") || a.matches("[A-Za-z_$][\\w$]*(\\.[A-Za-z_$][\\w$]*)+");
    }

    /** Re-serialise a parsed JSON value back to compact JSON text. */
    public static String toJson(Object v) {
        StringBuilder sb = new StringBuilder();
        writeJson(v, sb);
        return sb.toString();
    }

    static void writeJson(Object v, StringBuilder sb) {
        if (v == null) { sb.append("null"); return; }
        if (v instanceof String) { writeString((String) v, sb); return; }
        if (v instanceof Boolean) { sb.append(v); return; }
        if (v instanceof Number) {
            double d = ((Number) v).doubleValue();
            if (d == Math.floor(d) && !Double.isInfinite(d))
                sb.append(String.valueOf((long) d));
            else sb.append(String.valueOf(d));
            return;
        }
        if (v instanceof Map) {
            sb.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> e : ((Map<?, ?>) v).entrySet()) {
                if (!first) sb.append(',');
                first = false;
                writeString(String.valueOf(e.getKey()), sb);
                sb.append(':');
                writeJson(e.getValue(), sb);
            }
            sb.append('}');
            return;
        }
        if (v instanceof List) {
            sb.append('[');
            boolean first = true;
            for (Object o : (List<?>) v) {
                if (!first) sb.append(',');
                first = false;
                writeJson(o, sb);
            }
            sb.append(']');
            return;
        }
        writeString(String.valueOf(v), sb);
    }

    static void writeString(String s, StringBuilder sb) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
            }
        }
        sb.append('"');
    }

    /** ext value from config -> string spiders expect ("" when absent). */
    public static String extToString(Object ext) {
        if (ext == null) return "";
        if (ext instanceof String) return (String) ext;
        return toJson(ext);
    }

    /** Merge homeVideoContent list into homeContent when home has none. */
    public static String mergeHome(String home, String homeVod) {
        if (home == null || home.trim().isEmpty()) return homeVod == null ? "{}" : homeVod;
        if (homeVod == null || homeVod.trim().isEmpty()) return home;
        Map<String, Object> h = Online.asMap(Online.parseJson(home));
        Map<String, Object> v = Online.asMap(Online.parseJson(homeVod));
        if (h == null || v == null) return home;
        Object hl = h.get("list");
        Object vl = v.get("list");
        boolean hEmpty = !(hl instanceof List) || ((List<?>) hl).isEmpty();
        if (hEmpty && vl instanceof List && !((List<?>) vl).isEmpty())
            h.put("list", vl);
        return toJson(h);
    }
}
