package com.niu.posterwall;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Douban charts for the home capsules (v0.7.26, pure Java,
 * desktop-testable). 热播 / Top250 / 榜单 are Douban lists served by
 * the user's own anonymous douban-api Worker (213 account); only
 * 片库 is the local 115+CD2 library. Nothing here plays video: a
 * chart card either matches a local item or hands the title to the
 * user's own online sources for search.
 */
public class Douban {

    public static final String API_BASE =
            "https://douban-api.niuniuniu5201213.workers.dev";
    /** Douban image CDN 418s without a douban referer (verified). */
    public static final String POSTER_REFERER = "https://movie.douban.com/";

    // Home modes: 0 热播 1 片库 2 Top250 3 榜单.
    public static boolean isChartMode(int homeMode) {
        return homeMode == 0 || homeMode == 2 || homeMode == 3;
    }

    // v0.7.32: the 热播/Top250/榜单 capsule row left the home top;
    // the three charts now live in the 豆瓣 ▾ picker. Default 热播,
    // last choice persisted by the caller.
    public static final int[] CHART_MODES = {0, 2, 3};
    public static int normalizeChartMode(int mode) {
        return isChartMode(mode) ? mode : 0;
    }
    public static String chartModeName(int homeMode) {
        switch (homeMode) {
            case 2: return "Top250";
            case 3: return "榜单";
            default: return "热播";
        }
    }
    /** Home title follows source + chart: 豆瓣热播 / TMDB榜单 … */
    public static String chartTitle(int source, int homeMode) {
        String icon = homeMode == 2 ? "🏆 " : homeMode == 3 ? "📊 " : "🔥 ";
        return icon + (source == 1 ? "TMDB" : "豆瓣")
                + chartModeName(homeMode);
    }

    /** One /hot collection request that makes up a chart mode. */
    public static class Section {
        public final String collection, label;
        public final int count;
        Section(String c, String l, int n) { collection = c; label = l; count = n; }
    }

    public static List<Section> sectionsFor(int homeMode) {
        List<Section> out = new ArrayList<>();
        if (homeMode == 0) {           // 热播: 豆瓣热门电影 + 热门剧集
            out.add(new Section("movie_hot", "热门电影", 30));
            out.add(new Section("tv_hot", "热门剧集", 30));
        } else if (homeMode == 2) {    // Top250
            out.add(new Section("movie_top250", "豆瓣 Top250", 250));
        } else if (homeMode == 3) {    // 榜单: 口碑榜 + 热门
            out.add(new Section("movie_weekly_best", "一周口碑榜", 10));
            out.add(new Section("movie_hot", "热门电影", 30));
            out.add(new Section("tv_hot", "热门剧集", 30));
        }
        return out;
    }

    public static String hotUrl(Section s) {
        return API_BASE + "/hot?collection=" + s.collection
                + "&start=0&count=" + s.count;
    }

    public static class Entry {
        public String id = "", title = "", year = "", poster = "";
        public String type = "", subtitle = "", section = "";
        public double rating;
        public int rank; // 1-based within its section
    }

    /** Parse one /hot response. Empty list on any shape surprise. */
    public static List<Entry> parseHot(String json, String sectionLabel) {
        List<Entry> out = new ArrayList<>();
        Object v;
        try { v = Online.parseJson(json == null ? "" : json); }
        catch (Exception e) { return out; }
        if (!(v instanceof Map)) return out;
        Object items = ((Map<?, ?>) v).get("items");
        if (!(items instanceof List)) return out;
        int rank = 0;
        for (Object o : (List<?>) items) {
            if (!(o instanceof Map)) continue;
            Map<?, ?> m = (Map<?, ?>) o;
            Entry e = new Entry();
            e.id = str(m.get("id"));
            e.title = str(m.get("title")).trim();
            if (e.title.isEmpty()) continue;
            e.poster = str(m.get("poster")).trim();
            e.type = str(m.get("type")).trim();
            e.subtitle = str(m.get("cardSubtitle")).trim();
            e.year = yearOf(str(m.get("year")), e.subtitle);
            Object r = m.get("rating");
            if (r instanceof Map) e.rating = num(((Map<?, ?>) r).get("value"));
            else e.rating = num(r);
            e.section = sectionLabel == null ? "" : sectionLabel;
            e.rank = ++rank;
            out.add(e);
        }
        return out;
    }

    static String str(Object o) { return o == null ? "" : String.valueOf(o); }
    static double num(Object o) {
        if (o instanceof Number) return ((Number) o).doubleValue();
        try { return Double.parseDouble(str(o)); } catch (Exception e) { return 0; }
    }

    /** Year field is often empty (Top250); cardSubtitle starts "1994 / …". */
    public static String yearOf(String year, String subtitle) {
        String y = year == null ? "" : year.trim();
        if (y.matches("\\d{4}")) return y;
        if (subtitle != null) {
            String s = subtitle.trim();
            if (s.length() >= 4 && s.substring(0, 4).matches("\\d{4}"))
                return s.substring(0, 4);
        }
        return "";
    }

    /** Merge sections in order, first occurrence of an id wins. */
    public static List<Entry> merge(List<List<Entry>> sections) {
        Map<String, Entry> seen = new LinkedHashMap<>();
        List<Entry> out = new ArrayList<>();
        for (List<Entry> sec : sections) {
            if (sec == null) continue;
            for (Entry e : sec) {
                String key = e.id.isEmpty() ? "t:" + normTitle(e.title) : e.id;
                if (seen.containsKey(key)) continue;
                seen.put(key, e);
                out.add(e);
            }
        }
        return out;
    }

    /** Title normalisation for local matching: drop spaces/punct/case. */
    public static String normTitle(String t) {
        if (t == null) return "";
        StringBuilder sb = new StringBuilder();
        for (char c : t.toLowerCase(Locale.ROOT).toCharArray()) {
            if (Character.isLetterOrDigit(c)) sb.append(c);
        }
        return sb.toString();
    }

    /**
     * Best local match for a chart entry, or null. Exact normalised
     * title wins; a year mismatch vetoes it (remakes). Containment
     * only counts when one side is long enough to be unambiguous.
     */
    public static Core.Item matchLocal(Entry e, List<Core.Item> items) {
        if (e == null || items == null) return null;
        String want = normTitle(e.title);
        if (want.isEmpty()) return null;
        Core.Item contains = null;
        for (Core.Item it : items) {
            if (it == null || it.demo) continue;
            String have = normTitle(it.title);
            if (have.isEmpty()) continue;
            boolean yearOk = e.year.isEmpty() || it.year == null
                    || it.year.trim().isEmpty() || e.year.equals(it.year.trim());
            if (have.equals(want)) {
                if (yearOk) return it;
            } else if (contains == null && yearOk
                    && Math.min(have.length(), want.length()) >= 4
                    && (have.contains(want) || want.contains(have))) {
                contains = it;
            }
        }
        return contains;
    }

    /** /hot movie_hot items ship poster:"" upstream; /subject has it. */
    public static String subjectUrl(String id) {
        return API_BASE + "/subject?id=" + (id == null ? "" : id.trim());
    }
    public static String parseSubjectPoster(String json) {
        try {
            Object v = Online.parseJson(json == null ? "" : json);
            if (v instanceof Map)
                return str(((Map<?, ?>) v).get("poster")).trim();
        } catch (Exception ignored) {}
        return "";
    }

    /** Chart entry as a poster-wall item (not playable by itself). */
    public static Core.Item toItem(Entry e) {
        Core.Item it = new Core.Item();
        it.title = e.title;
        it.year = e.year;
        it.posterUrl = e.poster;
        it.posterReferer = POSTER_REFERER;
        it.srcId = "chart-douban";
        it.rating = e.rating > 0
                ? String.format(Locale.ROOT, "%.1f", e.rating) : "";
        it.category = e.section;
        it.srcName = "豆瓣";
        it.videoUrl = "douban://" + (e.id.isEmpty() ? normTitle(e.title) : e.id);
        it.plot = e.subtitle;
        return it;
    }

    /**
     * Search keyword for a chart title: trailing punctuation
     * (《八仙！》) makes most sources return nothing, so strip it;
     * the original title stays as fallback when stripping empties it.
     */
    public static String searchKeyword(String title) {
        String t = title == null ? "" : title.trim();
        String orig = t;
        while (!t.isEmpty()) {
            char c = t.charAt(t.length() - 1);
            if ("！!？?。…·:：;；,，、~～-—_《》<>「」『』【】[]()（）\"'".indexOf(c) < 0
                    && !Character.isWhitespace(c)) break;
            t = t.substring(0, t.length() - 1).trim();
        }
        return t.isEmpty() ? orig : t;
    }

    /**
     * Chart posters arrive as small CDN renditions (Douban
     * s_ratio_poster ~270px, TMDB w500); stretched over the detail
     * hero they read as blur. Upgrade the known size tokens to the
     * large rendition; unknown urls pass through untouched.
     */
    public static String hiResPoster(String url) {
        if (url == null || url.isEmpty()) return url == null ? "" : url;
        String u = url;
        u = u.replace("s_ratio_poster", "l_ratio_poster")
             .replace("m_ratio_poster", "l_ratio_poster")
             .replace("/view/photo/s/", "/view/photo/l/")
             .replace("/view/photo/m/", "/view/photo/l/");
        if (u.contains("image.tmdb.org/t/p/"))
            u = u.replace("/t/p/w185/", "/t/p/w780/")
                 .replace("/t/p/w342/", "/t/p/w780/")
                 .replace("/t/p/w500/", "/t/p/w780/");
        return u;
    }

    /** Chart entries are lists, never playable sources themselves. */
    public static boolean isChartItem(Core.Item it) {
        return it != null && it.srcId != null
                && it.srcId.startsWith("chart-");
    }

    public static String modeTitle(int homeMode) {
        switch (homeMode) {
            case 0: return "🔥 豆瓣热播";
            case 2: return "🏆 豆瓣 Top250";
            case 3: return "📊 豆瓣榜单";
            default: return "▦ 片库";
        }
    }

    public static String modeSub(int homeMode) {
        switch (homeMode) {
            case 0: return "豆瓣热门电影 + 热门剧集";
            case 2: return "豆瓣电影 Top250";
            case 3: return "一周口碑榜 + 热门电影/剧集";
            default: return "本地海报墙 · 全部影片";
        }
    }
}
