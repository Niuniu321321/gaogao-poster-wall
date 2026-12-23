package com.niu.posterwall;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** TMDB charts (v0.7.27): same Entry shape as Douban charts. */
public class Tmdb {
    public static final String DEFAULT_PROXY = "https://1.tmdbapi.cc.cd";

    public static class Section {
        public final String path, label;
        Section(String p, String l) { path = p; label = l; }
    }

    public static List<Section> sectionsFor(int homeMode) {
        List<Section> out = new ArrayList<>();
        if (homeMode == 0) {
            out.add(new Section("/3/trending/movie/week", "本周热门电影"));
            out.add(new Section("/3/trending/tv/week", "本周热门剧集"));
        } else if (homeMode == 2) {
            out.add(new Section("/3/movie/top_rated", "TMDB 高分电影"));
        } else if (homeMode == 3) {
            out.add(new Section("/3/movie/popular", "热门电影"));
            out.add(new Section("/3/tv/popular", "热门剧集"));
            out.add(new Section("/3/movie/now_playing", "正在上映"));
        }
        return out;
    }

    /** Pasted tokens often carry a "Bearer " prefix / line breaks. */
    public static String cleanToken(String token) {
        if (token == null) return "";
        String t = token.replaceAll("\\s+", "");
        if (t.regionMatches(true, 0, "Bearer", 0, 6)) t = t.substring(6);
        return t;
    }
    public static boolean isLongToken(String token) {
        return cleanToken(token).contains(".");
    }

    public static String url(String proxy, Section s, int page, String token) {
        String base = (proxy == null || proxy.trim().isEmpty())
                ? DEFAULT_PROXY : proxy.trim();
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        String u = base + s.path + "?language=zh-CN&page=" + page;
        // Short tokens are v3 api_keys; long JWTs go in the header.
        String tok = cleanToken(token);
        if (!tok.isEmpty() && !tok.contains("."))
            u += "&api_key=" + tok;
        return u;
    }

    public static List<Douban.Entry> parse(String json, String sectionLabel) {
        List<Douban.Entry> out = new ArrayList<>();
        Object v;
        try { v = Online.parseJson(json == null ? "" : json); }
        catch (Exception e) { return out; }
        if (!(v instanceof Map)) return out;
        Object results = ((Map<?, ?>) v).get("results");
        if (!(results instanceof List)) return out;
        int rank = 0;
        for (Object o : (List<?>) results) {
            if (!(o instanceof Map)) continue;
            Map<?, ?> m = (Map<?, ?>) o;
            Douban.Entry e = new Douban.Entry();
            e.id = "tmdb:" + Douban.str(m.get("id"));
            e.title = Douban.str(m.get("title")).trim();
            if (e.title.isEmpty()) e.title = Douban.str(m.get("name")).trim();
            if (e.title.isEmpty()) continue;
            String date = Douban.str(m.get("release_date"));
            if (date.isEmpty()) date = Douban.str(m.get("first_air_date"));
            e.year = date.length() >= 4 ? date.substring(0, 4) : "";
            String poster = Douban.str(m.get("poster_path")).trim();
            e.poster = poster.isEmpty() ? ""
                    : "https://image.tmdb.org/t/p/w500" + poster;
            e.rating = Douban.num(m.get("vote_average"));
            e.subtitle = Douban.str(m.get("overview")).trim();
            e.section = sectionLabel == null ? "" : sectionLabel;
            e.rank = ++rank;
            out.add(e);
        }
        return out;
    }

    public static Core.Item toItem(Douban.Entry e) {
        Core.Item it = Douban.toItem(e);
        it.posterReferer = "https://www.themoviedb.org/";
        it.srcId = "chart-tmdb";
        it.srcName = "TMDB";
        it.videoUrl = "tmdb://" + e.id;
        return it;
    }

    public static String modeSub(int homeMode) {
        switch (homeMode) {
            case 0: return "TMDB 本周热门电影 + 剧集";
            case 2: return "TMDB 高分电影 Top";
            case 3: return "TMDB 热门 + 正在上映";
            default: return "本地海报墙 · 全部影片";
        }
    }
}
