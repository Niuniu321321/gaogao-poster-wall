import com.niu.posterwall.Core;
import com.niu.posterwall.Douban;
import com.niu.posterwall.Tmdb;
import com.niu.posterwall.JarCore;
import com.niu.posterwall.JsCore;
import com.niu.posterwall.Online;
import com.niu.posterwall.PlayProxy;
import com.niu.posterwall.Plugin;
import com.niu.posterwall.PySpider;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class TestCore {
    static int pass = 0;
    static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError("FAIL: " + name);
        pass++; System.out.println("ok - " + name);
    }
    public static void main(String[] args) throws Exception {
        String xml = "<?xml version=\"1.0\"?><D:multistatus xmlns:D=\"DAV:\">"
            + "<D:response><D:href>/dav/%E7%94%B5%E5%BD%B1/</D:href><D:propstat><D:prop>"
            + "<D:resourcetype><D:collection/></D:resourcetype></D:prop></D:propstat></D:response>"
            + "<D:response><D:href>http://192.168.1.10:29798/dav/%E7%94%B5%E5%BD%B1/%E6%AC%A2%E8%BF%8E%E6%9D%A5%E9%BE%99%E9%A4%90%E9%A6%86/movie.mp4</D:href>"
            + "<D:propstat><D:prop><D:resourcetype/><D:getlastmodified>Wed, 17 Dec 2026 01:00:00 GMT</D:getlastmodified>"
            + "<D:getcontentlength>123456</D:getcontentlength></D:prop></D:propstat></D:response>"
            + "<D:response><D:href>/dav/a&amp;b/poster.jpg</D:href><D:propstat><D:prop><D:resourcetype/></D:prop></D:propstat></D:response>"
            + "</D:multistatus>";
        List<Core.Entry> es = Core.parsePropfind(xml);
        check(es.size() == 3, "propfind count");
        check(es.get(0).isDir && es.get(0).name().equals("电影"), "dir decoded chinese");
        check(!es.get(1).isDir && es.get(1).name().equals("movie.mp4") && es.get(1).size == 123456
                && es.get(1).modified > 0, "video entry fields");
        check(es.get(2).href.contains("a&b"), "xml entity unescape");

        check("movie-poster.jpg".equals(Core.pickPoster("movie.mp4",
                Arrays.asList("poster.jpg", "movie-poster.jpg", "folder.jpg"))), "poster priority 1");
        check("poster.jpg".equals(Core.pickPoster("movie.mp4",
                Arrays.asList("folder.jpg", "poster.jpg"))), "poster priority 2");
        check(Core.pickPoster("movie.mp4", Arrays.asList("x.jpg")) == null, "poster none");
        check("poster.jpeg".equals(Core.pickPoster("movie.mp4",
                Arrays.asList("thumb.jpg", "poster.jpeg"))), "poster jpeg");
        check("folder.png".equals(Core.pickPoster("movie.mp4",
                Arrays.asList("cover.png", "folder.png"))), "poster folder png");
        check("movie-thumb.jpg".equals(Core.pickPoster("movie.mp4",
                Arrays.asList("movie-thumb.jpg"))), "poster thumb");
        check("a.nfo".equals(Core.pickNfo(Arrays.asList("poster.jpg", "a.nfo"))), "nfo pick");
        check("fanart.jpg".equals(Core.pickBackdrop("movie.mp4",
                Arrays.asList("poster.jpg", "fanart.jpg"))), "backdrop fanart");
        check("backdrop.jpg".equals(Core.pickBackdrop("movie.mp4",
                Arrays.asList("fanart.jpg", "backdrop.jpg"))), "backdrop priority");
        check("movie-backdrop.jpg".equals(Core.pickBackdrop("movie.mp4",
                Arrays.asList("movie-backdrop.jpg"))), "backdrop base");
        check(Core.pickBackdrop("movie.mp4", Arrays.asList("poster.jpg")) == null,
                "backdrop none");
        check("logo.png".equals(Core.pickLogo("movie.mp4",
                Arrays.asList("poster.jpg", "logo.png"))), "logo pick");
        check("clearlogo.png".equals(Core.pickLogo("movie.mp4",
                Arrays.asList("clearlogo.png"))), "logo clearlogo");
        check("local".equals(Core.artworkChoice(true, "local", "online")),
                "artwork local first");
        check("online".equals(Core.artworkChoice(false, "local", "online")),
                "artwork online first");
        check("local".equals(Core.artworkChoice(false, "local", "")),
                "artwork fallback local");
        check("bd".equals(Core.heroArtUrl(true, "bd", "po")), "hero backdrop first");
        check("po".equals(Core.heroArtUrl(false, "bd", "po")), "hero poster first off");
        check("po".equals(Core.heroArtUrl(true, "", "po")), "hero poster fallback");

        Core.Item it = new Core.Item();
        Core.applyNfo(it, "<movie><title>欢迎来龙餐馆</title><year>2026</year>"
                + "<plot><![CDATA[简介 &amp; 测试]]></plot></movie>");
        check(it.title.equals("欢迎来龙餐馆") && it.year.equals("2026")
                && it.plot.contains("简介"), "nfo parse");

        // v0.1.5: CDATA plot with $ / entities / attributes, outline+tagline fallback
        Core.Item c = new Core.Item();
        Core.applyNfo(c, "<movie><title lang=\"zh\">片名</title>"
                + "<plot><![CDATA[第一行 $100 &amp; 原样\n第二行 <br> 第三行]]></plot></movie>");
        check(c.title.equals("片名") && c.plot.contains("$100 &amp; 原样")
                && c.plot.contains("第二行") && c.plot.contains("第三行"), "nfo CDATA plot: " + c.plot);
        Core.Item o = new Core.Item();
        Core.applyNfo(o, "<movie><plot></plot><outline>大纲 &lt;简介&gt; &#x4E2D;&#25991;</outline></movie>");
        check(o.plot.equals("大纲 <简介> 中文"), "nfo outline fallback+entities: " + o.plot);
        Core.Item tg = new Core.Item();
        Core.applyNfo(tg, "<movie><tagline>一句话简介</tagline></movie>");
        check(tg.plot.equals("一句话简介"), "nfo tagline fallback");
        check("movie.nfo".equals(Core.pickNfo(Arrays.asList("other.nfo", "movie.nfo"), "x.mp4")),
                "nfo pick movie.nfo");
        check("x.nfo".equals(Core.pickNfo(Arrays.asList("movie.nfo", "x.nfo"), "x.mp4")),
                "nfo pick same-name first");

        Core.Item cand = new Core.Item();
        cand.videoUrl = Core.joinUrl("http://127.0.0.1:29798/dav", "电影/某片/某片.mp4");
        cand.fileName = "某片.mp4";
        List<String> cands = Core.nfoCandidates(cand);
        check(cands.size() == 2 && cands.get(0).endsWith(".nfo")
                && cands.get(1).endsWith("/movie.nfo"), "nfo candidates: " + cands);
        cand.nfoUrl = "http://127.0.0.1:29798/dav/recorded.nfo";
        check(Core.nfoCandidates(cand).get(0).equals(cand.nfoUrl), "nfo recorded first");

        // v0.1.6: loose plot tags / plain-text nfo / strip-tags longest segment
        Core.Item sy = new Core.Item();
        Core.applyNfo(sy, "<movie><title>x</title><synopsis>这是 synopsis 里的简介内容</synopsis></movie>");
        check(sy.plot.equals("这是 synopsis 里的简介内容"), "nfo synopsis tag");
        Core.Item pt = new Core.Item();
        Core.applyNfo(pt, "纯文本简介：一个厨师在小镇开餐馆，慢慢找回了生活的味道。");
        check(pt.plot.startsWith("纯文本简介"), "nfo plain text");
        Core.Item strip = new Core.Item();
        Core.applyNfo(strip, "<movie><title>短</title><year>2026</year>"
            + "<custom>这是一段没有标准标签的长简介，讲述主人公跨越山海寻找失散多年的家人。</custom>"
            + "<genre>剧情</genre></movie>");
        check(strip.plot.startsWith("这是一段没有标准标签"), "nfo strip-tags longest: " + strip.plot);
        Core.Item none = new Core.Item();
        Core.applyNfo(none, "<movie><title>短</title><year>2026</year></movie>");
        check(none.plot.isEmpty(), "nfo no plot stays empty");

        String dirXml = "<D:multistatus xmlns:D=\"DAV:\">"
            + "<D:response><D:href>/dav/%E7%94%B5%E5%BD%B1/%E6%9F%90%E7%89%87/</D:href></D:response>"
            + "<D:response><D:href>/dav/%E7%94%B5%E5%BD%B1/%E6%9F%90%E7%89%87/extra.NFO</D:href></D:response>"
            + "<D:response><D:href>/dav/%E7%94%B5%E5%BD%B1/%E6%9F%90%E7%89%87/movie.nfo</D:href></D:response>"
            + "<D:response><D:href>/dav/%E7%94%B5%E5%BD%B1/%E6%9F%90%E7%89%87/poster.jpg</D:href></D:response>"
            + "</D:multistatus>";
        List<String> inDir = Core.nfoUrlsInDir(Core.parsePropfind(dirXml),
            "http://127.0.0.1:29798/dav/%E7%94%B5%E5%BD%B1/%E6%9F%90%E7%89%87/", "某片.mp4");
        check(inDir.size() == 2 && inDir.get(0).endsWith("/movie.nfo")
            && inDir.get(1).endsWith("/extra.NFO")
            && inDir.get(0).startsWith("http://127.0.0.1:29798/"), "nfo urls in dir: " + inDir);

        check(Core.swipeSeekMs(500, 1000, 7_200_000) == 60_000, "swipe half width +60s");
        check(Core.swipeSeekMs(-250, 1000, 7_200_000) == -30_000, "swipe quarter width -30s");
        check(Core.clampSeek(5_000, -10_000, 60_000) == 0
                && Core.clampSeek(55_000, 10_000, 60_000) == 60_000, "seek clamp");

        check(Core.categoryOf(Arrays.asList("电影", "某片", "movie.mp4")).equals("电影"), "category 2-up");
        check(Core.categoryOf(Arrays.asList("某片", "movie.mp4")).equals("某片"), "category parent");
        check(Core.isVideo("a.MKV") && !Core.isVideo("a.jpg"), "video ext");
        check(Core.isVideo("a.ISO") && Core.isVideo("a.img") && Core.isIso("a.iso") && !Core.isIso("a.mkv"), "iso ext");
        check(Core.isVideo("a.m2ts") && Core.isVideo("a.vob") && Core.isVideo("a.rm") && Core.isVideo("a.mpeg") && Core.isVideo("a.ogv"), "more ext");

        String enc = Core.joinUrl("http://192.168.1.10:29798/dav", "电影/欢迎 来龙/movie 1.mp4");
        check(enc.equals("http://192.168.1.10:29798/dav/%E7%94%B5%E5%BD%B1/%E6%AC%A2%E8%BF%8E%20%E6%9D%A5%E9%BE%99/movie%201.mp4"),
                "url encode chinese+space: " + enc);

        // Mock WebDAV response body (fetched via curl; sandbox blocks Java direct TCP).
        if (args.length > 0) {
            String body = java.nio.file.Files.readString(java.nio.file.Path.of(args[0]));
            List<Core.Entry> mes = Core.parsePropfind(body);
            boolean hasVideo = false, hasPoster = false;
            for (Core.Entry e : mes) {
                if (Core.isVideo(e.name())) hasVideo = true;
                if (e.name().equals("poster.jpg")) hasPoster = true;
            }
            check(hasVideo && hasPoster, "mock library parsed (video+poster)");
        }

        // v0.1.9: speed table + human error hints
        check(Core.SPEEDS.length == 6 && Core.speedLabel(0).equals("0.5×")
                && Core.speedLabel(2).equals("1×") && Core.speedLabel(5).equals("2×")
                && Core.speedLabel(6).equals("0.5×"), "speed labels cycle");
        check(Core.errorHint(401).contains("账号或密码"), "hint 401");
        check(Core.errorHint(403).contains("没权限"), "hint 403");
        check(Core.errorHint(404).contains("/dav"), "hint 404 mentions /dav");
        check(Core.errorHint(429).contains("限流") && Core.errorHint(503).contains("限流"), "hint 429/503");
        check(Core.netHint("Failed to connect to /127.0.0.1:29798").contains("连不上"), "net hint connect");
        check(Core.netHint("Read timed out").contains("超时"), "net hint timeout");
        check(Core.netHint("HTTP 404") != null && Core.netHint("something else") == null, "net hint codes/null");

        // v0.3.7: episode parsing / series & dup keys / short category
        check(Core.parseEpisode("某剧.S01E02.1080p.mkv")[1] == 2, "ep S01E02");
        check(Core.parseEpisode("某剧 EP12.mkv")[1] == 12, "ep EP12");
        check(Core.parseEpisode("某剧 第3集.mkv")[1] == 3, "ep di3ji");
        check(Core.parseEpisode("某剧 第2季第5集.mkv")[0] == 2
                && Core.parseEpisode("某剧 第2季第5集.mkv")[1] == 5, "ep season+ep");
        check(Core.parseEpisode("某剧 - 07.mkv")[1] == 7, "ep anime dash");
        check(Core.parseEpisode("F1.2025.2160p.mkv") == null, "ep none movie");
        check(Core.parseEpisode("十一罗汉.2001.mkv") == null, "ep none year");
        Core.Item e1 = new Core.Item(); e1.title = "某剧"; e1.year = "2024";
        e1.fileName = "某剧.S01E01.mkv"; e1.srcId = "s1"; e1.videoUrl = "http://x/1";
        Core.Item e2 = new Core.Item(); e2.title = "某剧"; e2.year = "2024";
        e2.fileName = "某剧.S01E02.mkv"; e2.srcId = "s1"; e2.videoUrl = "http://x/2";
        Core.Item e3 = new Core.Item(); e3.title = "某剧"; e3.year = "2024";
        e3.fileName = "某剧.S01E02.mkv"; e3.srcId = "s2"; e3.videoUrl = "http://y/2";
        check(Core.seriesKey(e1).equals(Core.seriesKey(e2)) && !Core.seriesKey(e1).isEmpty(), "series key same");
        check(!Core.seriesKey(e1).equals(Core.seriesKey(e3)), "series key other source separate");
        Core.Item m1 = new Core.Item(); m1.title = "天才枪手"; m1.year = "2017";
        m1.fileName = "天才枪手.mkv"; m1.videoUrl = "http://x/a";
        Core.Item m2 = new Core.Item(); m2.title = "天才枪手"; m2.year = "2017";
        m2.fileName = "Bad.Genius.2017.iso"; m2.videoUrl = "http://x/b";
        check(Core.dupKey(m1).equals(Core.dupKey(m2)) && !Core.dupKey(m1).isEmpty(), "dup key movie");
        check(Core.groupKey(e1).startsWith("series|") && Core.groupKey(m1).startsWith("dup|"), "group key kinds");
        check(Core.shortCategory("[雅典娜小组@Athena][4K UHD BD蓝光原盘 DiY特效字幕电影合集][1-45部][已更新V4][3.37TB]")
                .equals("雅典娜合集"), "short category athena: "
                + Core.shortCategory("[雅典娜小组@Athena][4K UHD BD蓝光原盘 DiY特效字幕电影合集][1-45部]"));
        check(Core.shortCategory("电影").equals("电影"), "short category plain");
        check(Core.shortCategory("Proxies (2026)").equals("Proxies"), "short category paren");
        // v0.3.8: one show, partly recognised episodes -> ONE group.
        // Screenshot case: 4 recognised episodes + 4 unrecognised duplicates
        // of the same show used to render as "共4集" AND "4个线路" cards.
        java.util.List<Core.Item> show = new java.util.ArrayList<>();
        for (int i = 1; i <= 4; i++) {
            Core.Item a = new Core.Item();
            a.title = "爱上大难不死的男孩的女孩"; a.year = "2025"; a.srcId = "s1";
            a.category = "爱上大难不死的男孩的女孩";
            a.fileName = "爱上大难不死的男孩的女孩.S01E0" + i + ".1080p.mkv";
            a.videoUrl = "http://x/show/a" + i + ".mkv";
            show.add(a);
            Core.Item b = new Core.Item();
            b.title = "爱上大难不死的男孩的女孩"; b.year = ""; b.srcId = "s1";
            b.category = "爱上大难不死的男孩的女孩";
            b.fileName = "0" + i + ".mkv"; // bare number: not a recognised episode
            b.videoUrl = "http://x/show2/0" + i + ".mkv";
            show.add(b);
        }
        java.util.Map<Core.Item, String> keys = Core.resolveGroupKeys(show);
        java.util.Set<String> distinct = new java.util.HashSet<>(keys.values());
        check(distinct.size() == 1 && distinct.iterator().next().startsWith("series|"),
                "mixed recognised/unrecognised show = one series group: " + distinct);
        check(Core.episodeOf(show.get(1)) == null
                && Core.episodeOfAny(show.get(1))[1] == 1, "bare number inferred in group");
        // Year disagreement but same show category still reunites.
        Core.Item c1 = new Core.Item(); c1.title = "某剧"; c1.year = "2024"; c1.srcId = "s1";
        c1.category = "某剧"; c1.fileName = "某剧.S01E01.mkv"; c1.videoUrl = "http://x/c1";
        Core.Item c2 = new Core.Item(); c2.title = "某剧"; c2.year = "2023"; c2.srcId = "s1";
        c2.category = "某剧"; c2.fileName = "某剧.01.mkv"; c2.videoUrl = "http://x/c2";
        java.util.Map<Core.Item, String> ck = Core.resolveGroupKeys(Arrays.asList(c1, c2));
        check(ck.get(c1).equals(ck.get(c2)), "year mismatch same show category reunites");
        // Remake movies (no episodes, different years) stay separate.
        Core.Item r1 = new Core.Item(); r1.title = "重拍片"; r1.year = "2000"; r1.srcId = "s1";
        r1.fileName = "重拍片.2000.mkv"; r1.videoUrl = "http://x/r1";
        Core.Item r2 = new Core.Item(); r2.title = "重拍片"; r2.year = "2020"; r2.srcId = "s1";
        r2.fileName = "重拍片.2020.mkv"; r2.videoUrl = "http://x/r2";
        java.util.Map<Core.Item, String> rk = Core.resolveGroupKeys(Arrays.asList(r1, r2));
        check(!rk.get(r1).equals(rk.get(r2)), "remake movies stay separate");
        // Duplicate movie still one dup group; unrelated show untouched.
        java.util.Map<Core.Item, String> mk = Core.resolveGroupKeys(Arrays.asList(m1, m2, e1, e2));
        check(mk.get(m1).equals(mk.get(m2)) && mk.get(e1).equals(mk.get(e2))
                && !mk.get(m1).equals(mk.get(e1)), "dup movie + series coexist");
        // v0.4.3 scan speed: params + incremental .nfo reuse.
        int[] pn = Core.scanParams(1), ps = Core.scanParams(0);
        check(pn[0] == 3 && pn[1] == 10 && pn[2] == 3 && pn[3] == 50,
                "normal scan params adaptive 3->10, 50ms stagger");
        check(ps[0] == 1 && ps[1] == 1 && ps[2] == 1 && ps[3] == 300,
                "steady scan params serial 300ms");

        // v0.4.4 large-library caps / depth / diagnostics
        check(Core.MAX_SCAN_DIRS >= 30000 && Core.MAX_SCAN_ITEMS >= 30000
                && Core.MAX_SCAN_DEPTH >= 10, "large library caps");
        check(Core.scanDepthAllowed(10) && !Core.scanDepthAllowed(11), "depth gate");
        check(Core.isVideo("a.strm") && Core.isVideo("a.tp") && Core.isSidecar("poster.jpg")
                && !Core.isSidecar("a.xyz"), "strm + sidecar ext");
        check(Core.failReasonHttp(404).contains("404")
                && Core.failReasonHttp(403).contains("403"), "fail reason http");
        check(Core.failReasonException(new java.net.SocketTimeoutException("x"))
                .equals("超时"), "fail reason timeout");
        check(Core.systemicFailure(2, 20, 0) && Core.systemicFailure(2, 20, 5)
                && !Core.systemicFailure(100, 2, 50)
                && !Core.systemicFailure(100, 0, 0), "systemic failure判定");
        java.util.Map<String, Integer> uc = new java.util.HashMap<>();
        uc.put("xyz", 30); uc.put("abc", 5);
        check(Core.topCounts(uc, 6, true).startsWith(".xyz×30"), "unknown ext top counts");

        // Adaptive concurrency: slow successes ramp 3->10, 429 halves.
        Core.AdaptiveConcurrency ad = new Core.AdaptiveConcurrency(3, 10);
        for (int i = 0; i < 8; i++) ad.onSuccess(5000);
        check(ad.limit == 4, "adaptive ramp on slow success");
        for (int i = 0; i < 8 * 10; i++) ad.onSuccess(5000);
        check(ad.limit == 10, "adaptive caps at 10");
        check(ad.onRateLimited() == 5 && ad.onRateLimited() == 2
                && ad.onRateLimited() == 2, "adaptive halving floor 2");
        Core.AdaptiveConcurrency fast = new Core.AdaptiveConcurrency(3, 10);
        for (int i = 0; i < 40; i++) fast.onSuccess(100);
        check(fast.limit == 3, "adaptive stays low when fast");
        Core.AdaptiveConcurrency steady = new Core.AdaptiveConcurrency(1, 1);
        for (int i = 0; i < 40; i++) steady.onSuccess(5000);
        check(steady.limit == 1 && steady.onRateLimited() == 1, "steady stays serial");

        // Depth:infinity usability / fallback判定
        check(Core.infinityUsable(207, true, true, 5000, 20, 4980, 0),
                "infinity complete recursive usable");
        check(!Core.infinityUsable(403, true, true, 0, 0, 0, 0),
                "infinity 403 falls back");
        check(!Core.infinityUsable(207, true, true, 22, 22, 0, 0),
                "infinity depth1-in-disguise falls back");
        check(!Core.infinityUsable(207, false, false, 5000, 20, 4980, 0),
                "infinity truncated falls back");
        check(!Core.infinityUsable(207, true, true, 100, 5, 95, 60),
                "infinity unmapped hrefs fall back");

        // Chinese / special-char path encoding + childRel mapping
        String sp = Core.joinUrl("http://127.0.0.1:29798/dav/",
                "电影 #1/100% 好片+加/movie #%.mkv");
        check(sp.contains("%23") && sp.contains("%25") && sp.contains("%20")
                && !sp.contains(" ") && !sp.contains("#"), "encode # % space: " + sp);
        check(Core.encodeUrl("http://x/dav/%E7%94%B5%E5%BD%B1").contains("%E7%94%B5"),
                "no double encode of %XX root");
        check("电影/某片 #1".equals(Core.childRel(
                "/dav/%E7%94%B5%E5%BD%B1/%E6%9F%90%E7%89%87%20%231/",
                "http://127.0.0.1:29798/dav")), "childRel chinese+space+#");
        check("100% 好片/movie.mkv".equals(Core.childRel(
                "http://127.0.0.1:29798/dav/100%25%20%E5%A5%BD%E7%89%87/movie.mkv",
                "http://127.0.0.1:29798/dav")), "childRel percent literal");
        check("".equals(Core.childRel("/dav/", "http://127.0.0.1:29798/dav"))
                && Core.childRel("/other/x", "http://127.0.0.1:29798/dav") == null,
                "childRel self / outside");
        check(Core.normalizeRoot(" http://x/dav/// ").equals("http://x/dav"),
                "normalize root trailing slashes");

        // isDir via getcontenttype when collection/trailing-slash absent
        String ctXml = "<D:multistatus xmlns:D=\"DAV:\">"
            + "<D:response><D:href>/dav/电影</D:href><D:propstat><D:prop>"
            + "<D:getcontenttype>httpd/unix-directory</D:getcontenttype>"
            + "</D:prop></D:propstat></D:response></D:multistatus>";
        check(Core.parsePropfind(ctXml).get(0).isDir, "isDir via contenttype");

        // Streaming infinity parse: chunked-style small reads, complete body
        String infXml = "<D:multistatus xmlns:D=\"DAV:\">"
            + "<D:response><D:href>/dav/</D:href><D:propstat><D:prop>"
            + "<D:resourcetype><D:collection/></D:resourcetype></D:prop></D:propstat></D:response>"
            + "<D:response><D:href>/dav/%E7%94%B5%E5%BD%B1/%E6%9F%90%E7%89%87/movie.mkv</D:href>"
            + "<D:propstat><D:prop><D:getcontentlength>99</D:getcontentlength></D:prop></D:propstat></D:response>"
            + "</D:multistatus>";
        Core.HttpResult hr = new Core.HttpResult();
        hr.completeBody = true;
        Core.parsePropfindStream(new java.io.ByteArrayInputStream(
                infXml.getBytes(StandardCharsets.UTF_8)), hr);
        check(hr.entries.size() == 2 && hr.sawMultistatusClose && hr.completeBody,
                "infinity stream parse complete");
        Core.HttpResult hr2 = new Core.HttpResult();
        hr2.completeBody = true;
        Core.parsePropfindStream(new java.io.ByteArrayInputStream(
                infXml.substring(0, infXml.length() - 60).getBytes(StandardCharsets.UTF_8)), hr2);
        check(!hr2.sawMultistatusClose, "infinity stream truncated detected");
        check(Core.canReuseNfo(1000, 111, 1000, 111, 500, 222, 500, 222, true, true),
                "unchanged video+nfo reuses");
        check(!Core.canReuseNfo(1000, 111, 2000, 111, 500, 222, 500, 222, true, true),
                "video size changed re-reads");
        check(!Core.canReuseNfo(1000, 111, 1000, 111, 500, 222, 600, 222, true, true),
                "nfo size changed re-reads");
        check(!Core.canReuseNfo(1000, 111, 1000, 111, 500, 222, 500, 333, true, true),
                "nfo mtime changed re-reads");
        check(!Core.canReuseNfo(1000, 111, 1000, 111, 500, 222, 500, 222, false, true),
                "never read nfo re-reads");
        check(!Core.canReuseNfo(1000, 111, 1000, 111, 500, 222, 500, 222, true, false),
                "different nfo url re-reads");
        check(Core.canReuseNfo(1000, 0, 1000, 0, 0, 0, 0, 0, true, true),
                "no nfo meta falls back to video size identity");
        check(!Core.canReuseNfo(0, 0, 0, 0, 0, 0, 0, 0, true, true),
                "no identity at all re-reads");
        // v0.4.6 detail poster: full width, exact normal aspect, no letterbox
        check(Core.detailPosterHeight(1000, 800, 1024) == 1280,
                "detail poster portrait aspect");
        check(Core.detailPosterHeight(1000, 1600, 900) == 563,
                "detail poster landscape aspect");
        check(Core.detailPosterHeight(1000, 0, 0) == 1500
                && Core.detailPosterHeight(1000, 100, 10000) == 2000
                && Core.detailPosterHeight(1000, 10000, 100) == 350,
                "detail poster placeholder/extreme clamp");
        // v0.4.4 skip / cols / PIN pure logic
                check(Core.tvCols(1920) == 6 && Core.tvCols(1280) == 6
                && Core.tvCols(960) == 5 && Core.tvCols(800) == 4, "tv cols by width");
        check(Core.gridWindowForFocus(2207, 6, 60, 30, 0) == 0, "focus window stays");
        check(Core.gridWindowForFocus(2207, 6, 60, 55, 0) > 0, "focus near bottom shifts");
        int fw = Core.gridWindowForFocus(2207, 6, 60, 55, 0);
        check(55 >= fw && 55 < fw + 60, "focus inside shifted window");
        check(Core.gridWindowForFocus(2207, 6, 60, 2206, 0) == 2142, "focus last clamps");
        check(Core.gridWindowForFocus(50, 6, 60, 49, 0) == 0, "focus small library");
        check(Core.gridWindowForFocus(2207, 6, 60, 100, 84) == 84, "focus mid window stays");
        check(Core.clampCols(1) == 2 && Core.clampCols(3) == 3 && Core.clampCols(9) == 4,
                "clamp cols 2-4");
        check(Core.introSkipTarget(true, 90, 0, 3600000) == 90000, "intro skip from start");
        check(Core.introSkipTarget(true, 90, 120000, 3600000) == 120000,
                "intro no repeat past intro");
        check(Core.introSkipTarget(false, 90, 0, 3600000) == 0
                && Core.introSkipTarget(true, 0, 0, 3600000) == 0
                && Core.introSkipTarget(true, 90, 0, 60000) == 0,
                "intro off/zero/short video");
        check(Core.shouldSkipOutro(true, 60, 3540000, 3600000, false)
                && !Core.shouldSkipOutro(true, 60, 3500000, 3600000, false)
                && !Core.shouldSkipOutro(true, 60, 3540000, 3600000, true)
                && !Core.shouldSkipOutro(false, 60, 3540000, 3600000, false)
                && !Core.shouldSkipOutro(true, 60, 10000, 50000, false),
                "outro skip window/once/off/short");
        check(Core.validPin("1234") && Core.validPin("123456")
                && !Core.validPin("123") && !Core.validPin("1234567")
                && !Core.validPin("12a4"), "pin format 4-6 digits");
        String ph = Core.pinHash("1234", "abcd");
        check(!ph.equals("1234") && Core.verifyPin("1234", "abcd", ph)
                && !Core.verifyPin("1235", "abcd", ph)
                && !Core.verifyPin("1234", "wxyz", ph), "pin salted hash verify");
        check(Core.shouldRelock(1000, false) && !Core.shouldRelock(0, false)
                && !Core.shouldRelock(1000, true), "relock on return, not off biometric");
        check(Core.shouldHideBackground(true, true)
                && !Core.shouldHideBackground(true, false)
                && !Core.shouldHideBackground(false, true)
                && !Core.shouldHideBackground(false, false),
                "background mask follows privacy lock");
        // v0.4.7 scan checkpoint: serialize / restore / invalidate
        Core.ScanCheckpoint scp = new Core.ScanCheckpoint();
        scp.startedAt = 123456L; scp.updatedAt = 234567L;
        scp.onlyId = ""; scp.speed = 1; scp.sourceIndex = 1;
        scp.sourceId = "s2"; scp.sourceName = "片源2"; scp.mode = "bfs";
        scp.scannedDirs = 212; scp.foundItems = 67;
        scp.sourceIds = Arrays.asList("s1", "s2");
        String fp1 = Core.sourceFingerprint("s1", "http://127.0.0.1:29798/dav/",
                "davuser", "testpass", true);
        String fp2 = Core.sourceFingerprint("s2", "http://127.0.0.1:29798/dav",
                "otheruser", "testpass2", true);
        scp.fingerprint = fp2;
        scp.sourceFingerprints.put("s1", fp1);
        scp.sourceFingerprints.put("s2", fp2);
        scp.pendingDirs = Arrays.asList(
                new Core.ScanDir("电影/某片 #1", 2),
                new Core.ScanDir("电影/某片 #1", 2),
                new Core.ScanDir("剧集", 1));
        scp.visitedDirs = Arrays.asList(
                new Core.ScanDir("", 0),
                new Core.ScanDir("电影", 1));
        scp.payload = "{\"found\":[\"电影/某片 #1/movie.mkv\"]}";
        Core.ScanCheckpoint scp2 = Core.decodeCheckpoint(Core.encodeCheckpoint(scp));
        check(scp2.sourceIndex == 1 && scp2.sourceId.equals("s2")
                && scp2.mode.equals("bfs") && scp2.scannedDirs == 212
                && scp2.foundItems == 67 && scp2.speed == 1
                && scp2.payload.equals(scp.payload),
                "checkpoint roundtrip header+payload");
        check(scp2.pendingDirs.size() == 2
                && scp2.pendingDirs.get(0).rel.equals("电影/某片 #1")
                && scp2.pendingDirs.get(0).depth == 2,
                "checkpoint pending dedupe + chinese rel");
        boolean visitedSuperset = scp2.visitedDirs.size() == 4;
        for (Core.ScanDir d : scp2.pendingDirs) {
            boolean has = false;
            for (Core.ScanDir v : scp2.visitedDirs) if (v.rel.equals(d.rel)) has = true;
            visitedSuperset &= has;
        }
        check(visitedSuperset, "checkpoint visited superset of pending");
        Map<String, String> curFp = new HashMap<>();
        curFp.put("s1", fp1); curFp.put("s2", fp2);
        check(Core.checkpointInvalidReason(scp2, Arrays.asList("s1", "s2"), curFp)
                .isEmpty(), "checkpoint valid when config unchanged");
        check(fp1.equals(Core.sourceFingerprint("s1",
                "http://127.0.0.1:29798/dav", "davuser", "testpass", true)),
                "fingerprint ignores trailing slash");
        Map<String, String> changedFp = new HashMap<>(curFp);
        changedFp.put("s2", Core.sourceFingerprint("s2",
                "http://127.0.0.1:29798/dav", "0088", "other", true));
        check(Core.checkpointInvalidReason(scp2, Arrays.asList("s1", "s2"), changedFp)
                .contains("地址/账号/启用状态"),
                "checkpoint invalid on account change");
        Map<String, String> disabledFp = new HashMap<>(curFp);
        disabledFp.put("s2", Core.sourceFingerprint("s2",
                "http://127.0.0.1:29798/dav", "otheruser", "testpass2", false));
        check(!Core.checkpointInvalidReason(scp2, Arrays.asList("s1", "s2"), disabledFp)
                .isEmpty(), "checkpoint invalid on enabled change");
        check(!Core.checkpointInvalidReason(scp2, Arrays.asList("s2", "s1"), curFp)
                .isEmpty(), "checkpoint invalid on source order change");
        boolean scpThrew = false;
        try { Core.decodeCheckpoint("not a checkpoint"); }
        catch (IllegalArgumentException e) { scpThrew = true; }
        check(scpThrew, "checkpoint corrupt text rejected");
        // v0.4.8 large-library window: 1422-3000 cards, only 60 bound
        check(Core.GRID_WINDOW == 60, "grid window size 60");
        check(Core.gridWindowStart(1422, 3, 60, 0, 900, 640) == 0,
                "window at top");
        check(Core.gridWindowStart(1422, 3, 60, 900 + 640 * 10, 900, 640) == 18,
                "window follows scroll with 4-row buffer");
        int wEnd = Core.gridWindowStart(1422, 3, 60, 999999, 900, 640);
        check(wEnd == 1362 && Core.gridWindowEnd(1422, wEnd, 60) == 1422,
                "window clamps at library end");
        check(Core.gridWindowStart(50, 3, 60, 999999, 900, 640) == 0
                && Core.gridWindowEnd(50, 0, 60) == 50,
                "small library fully bound");
        check(Core.clampGridWindowStart(3000, 4, 60, 2999) == 2940
                && Core.clampGridWindowStart(3000, 2, 60, 61) == 60
                && Core.clampGridWindowStart(40, 3, 60, 30) == 0,
                "window clamp after shrink / column switch");
        // Synthetic 3000-item grouping: resolve once, every item keyed,
        // duplicates/series still collapse to fewer cards.
        List<Core.Item> big = new ArrayList<>();
        for (int i = 0; i < 3000; i++) {
            Core.Item x = new Core.Item();
            String code = "" + (char) ('a' + i % 26) + (char) ('a' + i / 26 % 26)
                    + (char) ('a' + i / 676 % 26);
            x.title = "合成影片" + code; x.year = "2024";
            x.fileName = "movie" + code + ".mkv"; x.category = "电影";
            x.srcId = "s1"; x.srcName = "片源1";
            x.videoUrl = "http://127.0.0.1/dav/m" + i + "/movie" + i + ".mkv";
            big.add(x);
        }
        long t0 = System.nanoTime();
        Map<Core.Item, String> bigKeys = Core.resolveGroupKeys(big);
        long groupMs = (System.nanoTime() - t0) / 1000000;
        java.util.Set<String> bigDistinct = new java.util.HashSet<>(bigKeys.values());
        check(bigKeys.size() == 3000 && bigDistinct.size() == 3000,
                "synthetic 3000 grouping keys (" + bigDistinct.size() + " cards)");
        check(groupMs < 3000, "synthetic 3000 grouping not quadratic-slow: " + groupMs + "ms");
        // v0.4.9 nfo backfill pacing + batching (synthetic 2142 queue)
        check(!Core.nfoBatchDue(49, 1000, false), "nfo batch waits under size");
        check(Core.nfoBatchDue(50, 0, false), "nfo batch flushes at 50");
        check(Core.nfoBatchDue(3, 5000, false), "nfo batch flushes by age");
        check(Core.nfoBatchDue(3, 0, true), "nfo batch force at end");
        check(!Core.nfoBatchDue(0, 99999, true), "nfo batch empty never flushes");
        int flushes = 0, pending = 0;
        for (int i = 0; i < 2142; i++) {
            pending++;
            if (Core.nfoBatchDue(pending, 0, i == 2141)) { flushes++; pending = 0; }
        }
        check(flushes == 43 && pending == 0,
                "2142 nfo results merge in 43 batches, not 2142 refreshes");
        check(Core.nfoRate(true, true, false, false)[2] == 1,
                "nfo pauses while playing");
        check(Core.nfoRate(false, false, true, false)[2] == 1,
                "nfo user pause");
        int[] fg = Core.nfoRate(true, false, false, false);
        check(fg[0] == 1 && fg[1] >= 300, "nfo foreground crawls 1-way");
        int[] bg = Core.nfoRate(false, false, false, false);
        check(bg[0] == 2 && bg[1] >= 100, "nfo background bounded 2-way");
        check(Core.nfoRate(false, false, false, true)[0] == 1,
                "nfo steady 1-way");
        // Failed-dir merge/replace for targeted retry
        List<Core.FailedDir> oldF = Arrays.asList(
                new Core.FailedDir("s1", "a/b", 2, "HTTP 503"),
                new Core.FailedDir("s2", "c", 1, "超时"));
        List<Core.FailedDir> newF = Arrays.asList(
                new Core.FailedDir("s2", "c", 1, "HTTP 500"),
                new Core.FailedDir("s2", "d/e", 2, "HTTP 503"));
        List<Core.FailedDir> mergedF = Core.mergeFailedDirs(oldF, newF);
        check(mergedF.size() == 3
                && mergedF.get(1).reason.equals("HTTP 500"),
                "failed dirs dedupe by source+rel, fresh reason wins");
        List<Core.FailedDir> replacedF = Core.replaceFailedDirs(oldF,
                new java.util.HashSet<>(Arrays.asList("s2")), newF);
        check(replacedF.size() == 3
                && replacedF.get(0).srcId.equals("s1"),
                "full scan replaces only its own source failures");
        List<Core.FailedDir> manyF = new ArrayList<>();
        for (int i = 0; i < 3000; i++)
            manyF.add(new Core.FailedDir("s2", "dir" + i, 1, "HTTP 503"));
        check(Core.mergeFailedDirs(null, manyF).size() == 500,
                "failed dir list capped at 500");
        check(Core.isWatchRecordKey("pos_abc") && Core.isWatchRecordKey("watched_abc")
                && !Core.isWatchRecordKey("fav_abc")
                && !Core.isWatchRecordKey("sources"),
                "watch record keys only progress/watched");
        check(Core.watchRecordCount(Arrays.asList(
                "pos_a", "time_a", "dur_a", "watched_b", "fav_c", "pos_d")) == 3,
                "watch record count distinct films");
        check(Core.watchRecordCount(null) == 0, "watch record count null");
        // v0.4.13 orientation state machine
        Core.OrientMachine om = new Core.OrientMachine();
        om.reset(0);
        check(!om.portrait && om.label().equals("竖屏"), "orient reset landscape, label 竖屏");
        check(om.auto(true, 100) && om.portrait && om.label().equals("横屏"),
                "orient auto portrait video -> portrait, label 横屏");
        check(!om.auto(true, 200), "orient auto same target no change");
        check(!om.toggle(true, 2000) && !om.portrait,
                "orient tap 横屏 in portrait -> landscape target");
        check(!om.auto(true, 3000) && !om.portrait,
                "orient manual wins over video auto");
        check(om.toggle(false, 4000) && om.portrait,
                "orient tap 竖屏 in landscape -> portrait target");
        // Desync: request ignored, screen still portrait long after tap
        Core.OrientMachine od = new Core.OrientMachine();
        od.reset(0); od.auto(true, 100);            // target portrait
        od.toggle(true, 2000);                      // target landscape, ignored
        check(!od.portrait && od.retryDue(true, 2900),
                "orient watchdog retry due when screen never turned");
        check(!od.retryDue(true, 3000), "orient watchdog retries only once");
        check(!od.toggle(true, 5000) && !od.portrait,
                "orient desync tap targets opposite of REAL screen, not stale flag");
        // In-flight cancel: quick second tap flips back
        Core.OrientMachine oc = new Core.OrientMachine();
        oc.reset(0); oc.auto(true, 100);
        oc.toggle(true, 2000);                      // -> landscape, turning
        check(oc.toggle(true, 2400) && oc.portrait,
                "orient quick second tap cancels in-flight request");
        // Physical grip follow: armed + sustained only
        Core.OrientMachine og = new Core.OrientMachine();
        og.reset(0); og.auto(true, 100);            // portrait screen
        check(og.onPhysical(Boolean.FALSE, true, 2000) == null,
                "orient grip landscape unarmed does not follow");
        check(og.onPhysical(Boolean.TRUE, true, 2100) == null,
                "orient grip matching screen arms follower");
        check(og.onPhysical(Boolean.FALSE, true, 2200) == null
                && og.onPhysical(Boolean.FALSE, true, 2600) == null,
                "orient brief opposite grip does not follow");
        Boolean fol = og.onPhysical(Boolean.FALSE, true, 2950);
        check(fol != null && !fol && !og.portrait && og.label().equals("竖屏"),
                "orient sustained landscape grip returns to landscape");
        check(og.onPhysical(Boolean.TRUE, false, 6000) == null,
                "orient follow disarms until grip matches again");
        og.onPhysical(Boolean.FALSE, false, 6100);  // arm in landscape
        og.onPhysical(Boolean.TRUE, false, 6200);
        fol = og.onPhysical(Boolean.TRUE, false, 6950);
        check(fol != null && fol && og.portrait,
                "orient sustained portrait grip returns to portrait");
        // Manual tap while holding opposite: no immediate bounce-back
        Core.OrientMachine ob = new Core.OrientMachine();
        ob.reset(0);                                // landscape screen
        ob.toggle(false, 2000);                     // tap 竖屏, grip landscape
        check(ob.portrait
                && ob.onPhysical(Boolean.FALSE, true, 4000) == null
                && ob.onPhysical(Boolean.FALSE, true, 6000) == null,
                "orient manual portrait not bounced by landscape grip");
        ob.onPhysical(Boolean.TRUE, true, 6500);    // grip portrait: armed
        ob.onPhysical(Boolean.FALSE, true, 6600);
        fol = ob.onPhysical(Boolean.FALSE, true, 7350);
        check(fol != null && !fol,
                "orient after grip matched, turning back follows");
        // Rotate-driven follow does not lock screen choice
        Core.OrientMachine orr = new Core.OrientMachine();
        orr.reset(0);
        check(orr.rotateTo(true, 100) && orr.portrait && !orr.manualScreen,
                "orient rotateTo portrait without manualScreen lock");
        check(!orr.auto(false, 200) && orr.portrait,
                "orient rotate manual blocks auto");
        check(orr.rotateTo(false, 300) && !orr.portrait,
                "orient rotateTo back to landscape");
        // Grip angle classification incl. dead zone
        check(Core.physicalPortrait(0) == Boolean.TRUE
                && Core.physicalPortrait(180) == Boolean.TRUE
                && Core.physicalPortrait(90) == Boolean.FALSE
                && Core.physicalPortrait(270) == Boolean.FALSE
                && Core.physicalPortrait(45) == null
                && Core.physicalPortrait(-1) == null,
                "orient grip angle classification + dead zone");
        // ---- ControlsMachine (v0.4.14): resident unless playing ----
        Core.ControlsMachine cm = new Core.ControlsMachine();
        cm.reset();
        check(cm.visible && cm.hideAt == 0 && cm.hideDelayMs(0) == -1,
                "ctrl reset visible+resident (loading)");
        check(!cm.tick(60_000, false) && cm.visible,
                "ctrl loading/paused never auto-hides");
        cm.show(1_000, true); // playback started
        check(cm.visible && cm.hideAt == 4_500 && cm.hideDelayMs(1_000) == 3_500,
                "ctrl playing arms 3.5s auto-hide");
        check(!cm.tick(4_499, true) && cm.visible, "ctrl still up before deadline");
        check(cm.tick(4_500, true) && !cm.visible && cm.hideAt == 0,
                "ctrl auto-hides at deadline while playing");
        check(cm.tap(true) == Core.ControlsMachine.TAP_SHOW_NOW,
                "ctrl tap while hidden shows immediately");
        cm.show(5_000, true);
        check(cm.tap(true) == Core.ControlsMachine.TAP_HIDE_LATER,
                "ctrl tap while visible+playing hides after dbl window");
        check(cm.hide(true) && !cm.visible, "ctrl explicit hide while playing");
        // Paused: resident, tap keeps it, explicit hide refused
        cm.show(10_000, false);
        check(cm.visible && cm.hideAt == 0, "ctrl paused show is resident");
        check(cm.tap(false) == Core.ControlsMachine.TAP_STAY,
                "ctrl tap while paused stays");
        check(!cm.hide(false) && cm.visible, "ctrl hide refused while paused");
        check(!cm.tick(99_000, false) && cm.visible,
                "ctrl paused resident forever");
        // Resume playing: tick arms a FULL window from resume moment
        check(!cm.tick(100_000, true) && cm.hideAt == 103_500,
                "ctrl resume arms full window");
        // Buffering mid-window: deadline cleared, no hide during stall
        check(!cm.tick(102_000, false) && cm.visible && cm.hideAt == 0,
                "ctrl buffering clears deadline");
        check(!cm.tick(200_000, false) && cm.visible,
                "ctrl buffering resident (isPlaying stall)");
        check(!cm.tick(201_000, true) && cm.hideAt == 204_500
                && cm.tick(204_500, true) && !cm.visible,
                "ctrl buffering end re-arms then hides");
        // Interact re-arms from the interaction, not the old deadline
        cm.show(300_000, true);
        cm.show(302_000, true);
        check(cm.hideAt == 305_500 && !cm.tick(303_500, true) && cm.visible,
                "ctrl interaction restarts visible window");

        // ---- In-app update (v0.4.15): version compare + Release JSON ----
        check(Core.compareVersions("0.4.15", "0.4.15") == 0, "ver equal");
        check(Core.compareVersions("v0.4.16", "0.4.15") > 0, "ver v-prefix newer");
        check(Core.compareVersions("0.4.9", "0.4.15") < 0, "ver numeric not lexical");
        check(Core.compareVersions("0.5", "0.4.99") > 0, "ver minor bump");
        check(Core.compareVersions("1.0.0", "0.9.9") > 0, "ver major bump");
        check(Core.compareVersions("0.4", "0.4.0") == 0, "ver missing part zero");
        check(Core.isNewerVersion("0.4.15", "v0.4.16"), "isNewer true");
        check(!Core.isNewerVersion("0.4.15", "v0.4.15"), "isNewer equal false");
        check(!Core.isNewerVersion("0.4.15", ""), "isNewer empty tag false");
        check(Core.updateHttpErrorText(403).contains("限流"), "update 403 text");
        check(Core.updateHttpErrorText(404).contains("404"), "update 404 text");
        String rel = "{\"url\":\"https://api.github.com/x\","
            + "\"html_url\":\"https://github.com/Niuniu321321/gaoda-poster-wall/releases/tag/v0.4.16\","
            + "\"tag_name\":\"v0.4.16\",\"name\":\"v0.4.16 更新\","
            + "\"assets\":[{\"name\":\"notes.txt\",\"size\":12,"
            + "\"browser_download_url\":\"https://example.com/notes.txt\"},"
            + "{\"name\":\"gaoda-poster-wall-v0.4.16.apk\",\"label\":null,"
            + "\"uploader\":{\"login\":\"someone\"},\"size\":456789,"
            + "\"browser_download_url\":\"https://github.com/Niuniu321321/gaoda-poster-wall/releases/download/v0.4.16/gaoda-poster-wall-v0.4.16.apk\"}],"
            + "\"body\":\"第一行\\n第二行 \\\"引号\\\" 与 \\u4e2d\\u6587\"}";
        Core.ReleaseInfo ri = Core.parseReleaseJson(rel);
        check(ri != null && ri.tag.equals("v0.4.16"), "release tag");
        check(ri.apkName.endsWith(".apk") && ri.apkUrl.endsWith(".apk")
                && ri.apkSize == 456789, "release apk asset picked over txt");
        check(ri.htmlUrl.contains("/releases/tag/"), "release html url");
        check(ri.notes.contains("第一行\n第二行") && ri.notes.contains("\"引号\"")
                && ri.notes.contains("中文"), "release notes unescaped");
        check(Core.parseReleaseJson("{}") == null, "release empty null");
        check(Core.parseReleaseJson("") == null, "release blank null");
        check(Core.parseReleaseJson(null) == null, "release null null");
        Core.ReleaseInfo noApk = Core.parseReleaseJson(
                "{\"tag_name\":\"v9.9.9\",\"assets\":[]}");
        check(noApk != null && noApk.apkUrl.isEmpty(), "release no apk asset");

        // ---- Online sources v0.5.0 ----
        String cfg = "{\"sites\":["
            + "{\"key\":\"a\",\"name\":\"JSON站\",\"type\":1,\"api\":\"https://example.com/api.php/provide/vod/\",\"searchable\":1},"
            + "{\"key\":\"b\",\"name\":\"XML站\",\"type\":0,\"api\":\"https://example.com/api.php/provide/vod/at/xml/\"},"
            + "{\"key\":\"c\",\"name\":\"猫源站\",\"type\":3,\"api\":\"csp_Cat\",\"ext\":\"https://example.com/ext.json\"},"
            + "{\"key\":\"d\",\"name\":\"py站\",\"type\":3,\"api\":\"https://example.com/spider.py\"}]}";
        List<Online.Site> sites = Online.parseTvBoxConfig(cfg);
        check(sites.size() == 4, "tvbox config site count");
        check(sites.get(0).supported() && sites.get(1).supported(), "type0/1 supported");
        check(sites.get(2).supported() && sites.get(2).isJar() && sites.get(3).supported() && sites.get(3).isPy(), "type3 py+jar local");
        check(sites.get(3).kindLabel().contains("py"), "py label");
        check(Online.listUrl(sites.get(0), "2", 3).contains("ac=videolist&t=2&pg=3"), "json list url");
        check(Online.searchUrl(sites.get(1), "电影", 1).contains("ac=list&wd="), "xml search url");
        check(Online.detailUrl(sites.get(0), "42").contains("ids=42"), "detail url");

        String mac = "{\"code\":1,\"page\":2,\"pagecount\":9,\"total\":180,"
            + "\"class\":[{\"type_id\":1,\"type_name\":\"电影\"},{\"type_id\":2,\"type_name\":\"电视剧\"}],"
            + "\"list\":[{\"vod_id\":42,\"vod_name\":\"测试片\",\"vod_pic\":\"https://img.example.com/p.jpg\","
            + "\"vod_remarks\":\"HD\",\"vod_year\":\"2026\",\"type_name\":\"电影\",\"vod_actor\":\"甲,乙\","
            + "\"vod_content\":\"<p>简介<br>第二行</p>\","
            + "\"vod_play_from\":\"线路A$$$线路B\","
            + "\"vod_play_url\":\"第1集$https://cdn.example.com/1.m3u8#第2集$https://cdn.example.com/2.m3u8"
            + "$$$正片$https://cdn.example.com/movie.mp4\"}]}";
        Online.Page pg = Online.parseMacJson(mac);
        check(pg.page == 2 && pg.pageCount == 9 && pg.total == 180, "mac json paging");
        check(pg.cats.size() == 2 && pg.cats.get(0).name.equals("电影"), "mac json cats");
        check(pg.vods.size() == 1 && pg.vods.get(0).name.equals("测试片")
                && pg.vods.get(0).content.contains("简介"), "mac json vod");
        List<Online.Line> lines = Online.parsePlayLines(
                pg.vods.get(0).playFrom, pg.vods.get(0).playUrl);
        check(lines.size() == 2 && lines.get(0).episodes.size() == 2
                && lines.get(1).episodes.get(0).name.equals("正片"), "play lines split");
        check(Online.isDirectPlayable(lines.get(0).episodes.get(0).url), "m3u8 direct");
        check(!Online.isDirectPlayable("https://example.com/play?id=1"), "parse page not direct");

        String macXml = "<rss><class><ty id=\"1\">电影</ty></class>"
            + "<list page=\"1\" pagecount=\"5\" recordcount=\"99\">"
            + "<video><id>7</id><name><![CDATA[XML片]]></name><pic>https://img.example.com/x.jpg</pic>"
            + "<note>更新至3集</note><year>2025</year><type>电视剧</type>"
            + "<actor>丙</actor><director>丁</director><des>剧情简介</des>"
            + "<dl><dd flag=\"线路X\"><![CDATA[第1集$https://cdn.example.com/x1.m3u8#"
            + "第2集$https://cdn.example.com/x2.m3u8]]></dd></dl></video></list></rss>";
        Online.Page xg = Online.parseMacXml(macXml);
        check(xg.pageCount == 5 && xg.total == 99 && xg.cats.size() == 1, "mac xml paging/cats");
        check(xg.vods.size() == 1 && xg.vods.get(0).name.equals("XML片"), "mac xml vod");
        List<Online.Line> xl = Online.parsePlayLines(
                xg.vods.get(0).playFrom, xg.vods.get(0).playUrl);
        check(xl.size() == 1 && xl.get(0).name.equals("线路X")
                && xl.get(0).episodes.size() == 2, "mac xml play lines");
        check(Online.parseTvBoxConfig("not json").isEmpty(), "bad config empty");
        check(Online.parsePlayLines("", "").isEmpty(), "empty play lines");
        // ---- type4 drpy-node service sources v0.5.1 ----
        String cfg4 = "{\"sites\":[{\"key\":\"drpyS_瓜子\",\"name\":\"瓜子(DS)\","
                + "\"type\":4,\"api\":\"http://127.0.0.1:5757/api/瓜子\"}]}";
        List<Online.Site> s4 = Online.parseTvBoxConfig(cfg4);
        check(s4.size() == 1 && s4.get(0).supported()
                && s4.get(0).kindLabel().contains("服务源"), "type4 supported label");
        check(Online.listUrl(s4.get(0), "", 1)
                .equals("http://127.0.0.1:5757/api/%E7%93%9C%E5%AD%90"), "type4 home url encoded");
        check(Online.listUrl(s4.get(0), "2", 3).contains("ac=list&t=2&pg=3"), "type4 cat url");
        check(Online.searchUrl(s4.get(0), "电影", 1).contains("ac=list&wd="), "type4 search url");
        check(Online.detailUrl(s4.get(0), "abc").contains("ac=list&ids=abc"), "type4 detail url");
        check(Online.playUrl(s4.get(0), "线路1", "ep9").contains("flag=")
                && Online.playUrl(s4.get(0), "线路1", "ep9").contains("play=ep9"), "type4 play url");
        String t4 = "{\"class\":[{\"type_id\":\"1\",\"type_name\":\"电影\"}],"
                + "\"list\":[{\"vod_id\":\"v1\",\"vod_name\":\"服务片\","
                + "\"vod_pic\":\"http://x/p.jpg\",\"vod_remarks\":\"HD\","
                + "\"vod_play_from\":\"线路1\",\"vod_play_url\":\"第1集$ep1#第2集$ep2\"}],"
                + "\"page\":1,\"pagecount\":3}";
        Online.Page p4 = Online.parseMacJson(t4);
        check(p4.cats.size() == 1 && p4.vods.size() == 1 && p4.pageCount == 3, "type4 page parse");
        List<Online.Line> l4 = Online.parsePlayLines(
                p4.vods.get(0).playFrom, p4.vods.get(0).playUrl);
        check(l4.size() == 1 && l4.get(0).episodes.size() == 2
                && l4.get(0).episodes.get(0).url.equals("ep1"), "type4 episode ids kept");
        Online.PlayResult pr = Online.parsePlayResult(
                "{\"parse\":0,\"url\":\"http://x/a.m3u8\","
                + "\"header\":{\"Referer\":\"http://x/\",\"User-Agent\":\"UA\"}}");
        check(pr.url.endsWith(".m3u8") && pr.parse == 0
                && "UA".equals(pr.header.get("User-Agent")), "type4 play result header");
        check(Online.serviceConfigUrl("http://127.0.0.1:5757")
                .equals("http://127.0.0.1:5757/config/1"), "service root appends config");
        check(Online.serviceConfigUrl("http://127.0.0.1:5757/config/1")
                .equals("http://127.0.0.1:5757/config/1"), "service config as-is");
        // ---- play proxy playlist rewrite v0.6.2 ----
        String pl = "#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI=\"key.bin\"\n"
                + "#EXTINF:6,\nseg1.ts\n#EXTINF:6,\nhttps://cdn2.example.com/abs.ts?tok=1\n";
        String rw = PlayProxy.rewritePlaylist(pl, "https://cdn.example.com/a/b/index.m3u8", 12345);
        check(rw.contains("127.0.0.1:12345/p?u=https%3A%2F%2Fcdn.example.com%2Fa%2Fb%2Fseg1.ts"),
                "proxy rewrites relative segment");
        check(rw.contains("URI=\"http://127.0.0.1:12345/p?u=https%3A%2F%2Fcdn.example.com%2Fa%2Fb%2Fkey.bin\""),
                "proxy rewrites key uri");
        check(rw.contains("cdn2.example.com%2Fabs.ts%3Ftok%3D1"), "proxy rewrites absolute segment");
        check(PlayProxy.isPlaylist("https://x/a.m3u8?tok=1", null)
                && PlayProxy.isPlaylist("https://x/a", "application/vnd.apple.mpegurl")
                && !PlayProxy.isPlaylist("https://x/a.mp4", "video/mp4"), "playlist detect");
        // ---- single py source v0.6.2 ----
        check(Online.pyNameFromUrl("https://x.com/py/guazi.py").equals("guazi"), "py name from file");
        check(Online.pyNameFromUrl("https://x.com/%E7%93%9C%E5%AD%90.py?tok=1").equals("瓜子"), "py name decoded");
        List<Online.Site> singles = Online.parseSinglePy(
                "[{\"name\":\"我的瓜子\",\"url\":\"https://x.com/guazi.py\"},"
                + "{\"name\":\"\",\"url\":\"https://x.com/hongguo.py\"},"
                + "{\"name\":\"坏\",\"url\":\"notaurl\"}]");
        check(singles.size() == 2 && singles.get(0).isPy() && singles.get(0).supported()
                && singles.get(1).name.equals("hongguo"), "single py parse");
        check(Online.parseSinglePy("bad").isEmpty(), "single py bad json empty");
        // ---- py compat batch v0.6.3 ----
        java.util.Map<String, String> base = new java.util.LinkedHashMap<>();
        base.put("User-Agent", "default"); base.put("Referer", "http://d/");
        java.util.Map<String, String> over = new java.util.LinkedHashMap<>();
        over.put("user-agent", "Lavf/57.83.100"); over.put("Cookie", "a=1");
        java.util.Map<String, String> merged = Online.mergeHeaders(base, over);
        check(merged.size() == 3 && "Lavf/57.83.100".equals(merged.get("user-agent"))
                && !merged.containsKey("User-Agent"), "header merge source wins case-insensitive");
        Online.PlayResult pr2 = Online.parsePlayResult(
                "{\"url\":\"http://x/a.m3u8\",\"header\":{\"user-agent\":\"Lavf\",\"Referer\":\"http://r/\"}}");
        check("Lavf".equals(pr2.header.get("user-agent"))
                && "http://r/".equals(pr2.header.get("Referer")), "play header lowercase kept");
        check(PySpider.shortPyError("Traceback...\n  File x\nModuleNotFoundError: No module named 'lxml'")
                .equals("ModuleNotFoundError: No module named 'lxml'"), "py error last line full");
        check(PySpider.shortPyError(null).contains("出错"), "py error null fallback");
        // ---- parses v0.6.3 ----
        String cfgP = "{\"sites\":[],\"parses\":["
                + "{\"name\":\"聚合\",\"type\":3,\"url\":\"Demo\"},"
                + "{\"name\":\"json解析\",\"type\":1,\"url\":\"https://jx.example.com/api?url=\"},"
                + "{\"name\":\"web解析\",\"type\":\"0\",\"url\":\"https://jx.example.com/?url=\","
                + "\"ext\":{\"flag\":[\"qq\",\"腾讯\"],\"header\":{\"user-agent\":\"UA2\"}}},"
                + "{\"name\":\"通用\",\"type\":0,\"url\":\"https://jx2.example.com/play\"}]}";
        List<Online.Parse> parses = Online.parseParses(cfgP);
        check(parses.size() == 3, "parses type3 aggregate skipped");
        check(parses.get(0).type == 1 && parses.get(1).type == 0, "parses string type parsed");
        List<Online.Parse> candQq = Online.parseCandidates(parses, "腾讯视频");
        check(candQq.size() == 3 && candQq.get(0).name.equals("web解析"),
                "parse candidates flag match first");
        List<Online.Parse> candOther = Online.parseCandidates(parses, "瓜子影视");
        check(candOther.size() == 2, "parse candidates flag-restricted skipped");
        check(Online.parseRequestUrl(parses.get(0), "https://v.qq.com/x?a=1")
                .equals("https://jx.example.com/api?url=https%3A%2F%2Fv.qq.com%2Fx%3Fa%3D1"),
                "parse request url encoded");
        check(Online.parseRequestUrl(parses.get(2), "https://a/b")
                .startsWith("https://jx2.example.com/play?url="), "parse request joins query");
        Online.PlayResult pp = Online.parseParseResponse(
                "{\"code\":200,\"url\":\"https://cdn.example.com/a.m3u8\","
                + "\"header\":{\"Referer\":\"https://r/\"}}");
        check(pp.url.endsWith(".m3u8") && "https://r/".equals(pp.header.get("Referer")),
                "parse response url+header");
        check(Online.parseParseResponse("{\"data\":{\"url\":\"https://c/b.mp4\"}}")
                .url.endsWith(".mp4"), "parse response nested data");
        check(Online.parseParseResponse("https://c/c.m3u8").url.endsWith(".m3u8"),
                "parse response plain url");
        check(Online.parseParseResponse("{\"code\":404}").url.isEmpty(),
                "parse response empty on failure");
        // ---- v0.7.23 online 400 fixes ----
        Online.PlayResult p400 = Online.parsePlayResult(
                "{\"parse\":1,\"url\":\"https://agg.example.com/play?id=1\","
                + "\"headers\":{\"Referer\":\"https://agg.example.com/\","
                + "\"Cookie\":\"sid=9\",\"Host\":\"agg.example.com\"}}");
        check(p400.parse == 1 && Online.needsParse(p400)
                && "sid=9".equals(p400.header.get("Cookie"))
                && "https://agg.example.com/".equals(p400.header.get("Referer"))
                && !p400.header.containsKey("Host"),
                "parse=1 headers plural, cookie kept, stale host dropped");
        Online.PlayResult pJx = Online.parsePlayResult(
                "{\"jx\":\"1\",\"url\":\"https://x/a.m3u8\","
                + "\"header\":\"{\\\"User-Agent\\\":\\\"UA9\\\"}\"}");
        check(Online.needsParse(pJx) && "UA9".equals(pJx.header.get("User-Agent")),
                "jx flag + header json string");
        Online.PlayResult pAt = Online.parsePlayResult(
                "{\"parse\":0,\"url\":\"https://cdn.example.com/a.m3u8@"
                + "{\\\"Referer\\\":\\\"https://r/\\\"}\"}");
        check(pAt.url.equals("https://cdn.example.com/a.m3u8")
                && "https://r/".equals(pAt.header.get("Referer")),
                "play url @headers split");
        Online.PlayResult pSplit = Online.splitUrlHeaders(
                "https://cdn.example.com/b.mp4@{\"Cookie\":\"c=2\"}");
        check(pSplit.url.endsWith("b.mp4")
                && "c=2".equals(pSplit.header.get("Cookie")),
                "episode url @headers split");
        // ---- v0.7.23 source dispatch ----
        Online.Site guazi = new Online.Site();
        guazi.type = 3;
        guazi.api = "https://cdn.jsdelivr.net/gh/Niuniu321321/tvbox@main/guazi.py";
        check(guazi.isPy() && !guazi.isJs() && !guazi.isJar()
                && guazi.spiderKind().equals("py"), "guazi.py dispatch py not jar");
        Online.Site jsSite23 = new Online.Site();
        jsSite23.type = 3; jsSite23.api = "https://x.example.com/cat.js?from=py";
        check(jsSite23.isJs() && !jsSite23.isPy() && !jsSite23.isJar(), "cat.js dispatch js");
        Online.Site jarSite23 = new Online.Site();
        jarSite23.type = 3; jarSite23.api = "csp_AppV7Amns";
        check(jarSite23.isJar() && !jarSite23.isPy() && !jarSite23.isJs(), "csp_ dispatch jar");
        Online.Site svc = new Online.Site();
        svc.type = 4; svc.api = "http://127.0.0.1:5757";
        check(!svc.isLocalSpider() && svc.supported(), "type4 service not local spider");
        List<Online.Site> singleJs = Online.parseSinglePy(
                "[{\"name\":\"猫\",\"url\":\"https://x.example.com/a.js\"}]");
        check(singleJs.size() == 1 && singleJs.get(0).isJs(), "single-added .js same dispatch");
        check(!Online.needsParse(Online.parsePlayResult(
                "{\"parse\":0,\"url\":\"https://x/a.m3u8\"}")),
                "parse=0 direct no parse");
        // vod_pic resolution (v0.6.6)
        check(Online.resolvePic("https://img.example.com/a.jpg", "https://s.example.com/api")
                .url.equals("https://img.example.com/a.jpg"), "pic absolute kept");
        check(Online.resolvePic("//img.example.com/a.jpg", "https://s.example.com/api")
                .url.equals("https://img.example.com/a.jpg"), "pic protocol-relative https");
        check(Online.resolvePic("//img.example.com/a.jpg", "http://s.example.com/api")
                .url.equals("http://img.example.com/a.jpg"), "pic protocol-relative http");
        check(Online.resolvePic("/upload/a.jpg", "https://s.example.com:8443/api.php")
                .url.equals("https://s.example.com:8443/upload/a.jpg"), "pic root-relative");
        check(Online.resolvePic("upload/a b.jpg", "https://s.example.com/api")
                .url.equals("https://s.example.com/upload/a%20b.jpg"), "pic relative+space");
        Online.Pic picH = Online.resolvePic(
                "https://img.example.com/a.jpg@{\"Referer\":\"https://s.example.com/\"}",
                "https://s.example.com/api");
        check(picH.url.equals("https://img.example.com/a.jpg")
                && "https://s.example.com/".equals(picH.header.get("Referer")),
                "pic @headers parsed");
        check(Online.resolvePic("", "https://s.example.com/api").url.isEmpty(), "pic empty");
        check(Online.resolvePic("a.jpg", "").url.isEmpty(), "pic relative no base dropped");
        check(Online.origin("https://h.example.com:8443/x/y").equals("https://h.example.com:8443/"),
                "origin with port");

        // detail page helpers (v0.7.0)
        check(Core.progressPercent(35000, 100000) == 35, "progress pct 35");
        check(Core.progressPercent(0, 100000) == -1, "progress pct none");
        check(Core.progressPercent(5000, 0) == -1, "progress pct no dur");
        check(Core.progressPercent(200000, 100000) == 100, "progress pct clamp");
        check(Core.episodeRanges(200, 10).size() == 20, "ranges 200/10");
        check(Core.rangeLabel(Core.episodeRanges(25, 10).get(2)).equals("21-25"),
                "range label tail");
        check(Core.episodeRanges(0, 10).isEmpty(), "ranges empty");
        check(Core.rangeIndexFor(170, 200, 10) == 17, "range index ep171");
        check(Core.rangeIndexFor(999, 200, 10) == 19, "range index clamp");
        check(Core.hasScore("8.3") && !Core.hasScore("0.0")
                && !Core.hasScore("") && !Core.hasScore(null), "hasScore");
        check(Core.clampOutlineRadius(9999f, 52) == 26f, "outline radius clamp");
        check(Core.clampOutlineRadius(10f, 52) == 10f, "outline radius keep");
        check(Core.clampOutlineRadius(10f, 0) == 0f, "outline radius zero height");
        check(Core.crashSummary("a\nb").equals("a\nb"), "crash summary short");
        check(Core.crashSummary(null).isEmpty(), "crash summary null");
        StringBuilder longCrash = new StringBuilder();
        for (int i = 0; i < 30; i++) longCrash.append("line").append(i).append("\n");
        check(Core.crashSummary(longCrash.toString()).length() > 0
                && !Core.crashSummary(longCrash.toString()).contains("line29"),
                "crash summary truncated");
        check(Core.lastCrumb("1 a\n2 b\n").equals("2 b"), "last crumb");
        check(Core.lastCrumb(null).isEmpty(), "last crumb null");
        check(Core.lastCrumb("").isEmpty(), "last crumb empty");
        java.util.List<String[]> mc = Core.mirrorCandidates(
                "https://github.com/a/b/releases/download/v1/x.apk");
        check(mc.size() == 5, "mirrors count");
        check(mc.get(0)[1].startsWith("https://github.com/"), "mirrors direct first");
        check(mc.get(1)[1].equals("https://ghfast.top/https://github.com/a/b/releases/download/v1/x.apk"), "mirrors prefix");
        check(Core.mirrorCandidates("https://example.com/x.apk").size() == 1, "mirrors non-github");
        check(Core.mirrorCandidates("").isEmpty() && Core.mirrorCandidates(null).isEmpty(), "mirrors empty");
        check("0".equals(Core.connSummary(0, 0, null)[0]), "conn none");
        check("1".equals(Core.connSummary(2, 2, null)[0])
                && Core.connSummary(2, 2, null)[1].contains("2/2"), "conn all ok");
        check("2".equals(Core.connSummary(2, 1, "srcA")[0])
                && Core.connSummary(2, 1, "srcA")[1].contains("srcA")
                && Core.connSummary(2, 1, "srcA")[1].contains("CD2"), "conn partial");
        check("2".equals(Core.connSummary(1, 0, null)[0]), "conn all bad");
        check(Core.connSummary(2, 0, "srcA")[1].contains("127.0.0.1")
                && Core.connSummary(2, 0, "srcA")[1].contains("\u5c40\u57df\u7f51\u540c WiFi"),
                "conn wording local vs lan");
        // quality badges / versions / health (v0.7.17)
        check(Core.qualityBadges("Movie.2024.2160p.DV.HDR10+.mkv")
                .equals(java.util.Arrays.asList("4K", "杜比视界", "HDR10+")), "badge 4k dv hdr10+");
        check(Core.qualityBadges("片名 4K 杜比视界.mp4")
                .equals(java.util.Arrays.asList("4K", "杜比视界")), "badge cn");
        check(Core.qualityBadges("Movie.1080p.HDR.mkv")
                .equals(java.util.Arrays.asList("HDR")), "badge hdr only");
        check(Core.qualityBadges("Movie.DVDRip.720p.mkv").isEmpty(), "badge dvdrip no dv");
        check(Core.qualityBadges("普通电影.mp4").isEmpty(), "badge none");
        check(Core.qualityBadges(null).isEmpty(), "badge null");
        check(Core.qualityLabel("a.2160p.mkv").equals("4K"), "quality label");
        check(Core.versionScore("a.2160p.mkv", 100) > Core.versionScore("a.1080p.mkv", 999999),
                "version 4k beats size");
        check(Core.versionScore("a.mkv", 100) > Core.versionScore("a.iso", 999999),
                "version playable beats iso");
        java.util.List<String> vUrls = java.util.Arrays.asList("u1", "u2", "u3");
        java.util.List<String> vFns = java.util.Arrays.asList(
                "a.1080p.mkv", "a.2160p.DV.mkv", "a.720p.mkv");
        java.util.List<Long> vSizes = java.util.Arrays.asList(9L, 1L, 9L);
        check(Core.pickVersionIndex(vUrls, vFns, vSizes, "") == 1, "pick best version");
        check(Core.pickVersionIndex(vUrls, vFns, vSizes, "u3") == 2, "pick remembered");
        check(Core.pickVersionIndex(vUrls, vFns, vSizes, "gone") == 1, "pick remembered gone");
        check(Core.pickVersionIndex(java.util.Collections.emptyList(), null, null, "") == -1,
                "pick empty");
        Core.Item h1 = new Core.Item(); h1.fileName = "a.mkv"; h1.nfoChecked = true;
        Core.Item h2 = new Core.Item(); h2.fileName = "b.iso";
        h2.posterUrl = "p"; h2.plot = "简介"; h2.nfoChecked = true;
        Core.Item h3 = new Core.Item(); h3.fileName = "c.mkv"; h3.posterUrl = "p";
        int[] hc = Core.healthCounts(java.util.Arrays.asList(h1, h2, h3));
        check(hc[0] == 3 && hc[1] == 1 && hc[2] == 1 && hc[3] == 1, "health counts");
        check(Core.healthFlags(h3) == 0, "health pending nfo not flagged");
        // v0.7.18 JS spiders (QuickJS local runtime)
        Online.Site jsSite = new Online.Site();
        jsSite.type = 3; jsSite.api = "https://example.com/cat.js";
        check(jsSite.isJs() && jsSite.supported()
                && jsSite.kindLabel().contains("JS"), "type3 js local");
        Online.Site jarSite = new Online.Site();
        jarSite.type = 3; jarSite.api = "csp_XBPQ";
        check(jarSite.supported() && jarSite.isJar() && jarSite.isLocalSpider()
                && jarSite.kindLabel().contains("本地运行"), "jar unlocked local");
        String[] spUrl = JarCore.parseSpiderUrl("https://x.com/spider.jar;md5;8e8021");
        check(spUrl[0].equals("https://x.com/spider.jar") && spUrl[1].equals("8e8021"),
                "spider url md5 split");
        check(JarCore.parseSpiderUrl("https://x.com/s.jar")[1].isEmpty(),
                "spider url plain");
        check(JarCore.className("csp_Gulu").equals("com.github.catvod.spider.Gulu"),
                "csp class name");
        check(JarCore.looksLikeJarApi("csp_Gulu")
                && JarCore.looksLikeJarApi("com.example.Spider")
                && !JarCore.looksLikeJarApi("https://x.com/a.py"), "jar api shape");
        java.util.List<Online.Site> cfgSites = Online.parseTvBoxConfig(
                "{\"spider\":\"https://x.com/spider.jar;md5;abc\",\"sites\":["
                + "{\"key\":\"a\",\"name\":\"A\",\"type\":3,\"api\":\"csp_Gulu\","
                + "\"ext\":{\"token\":\"t1\",\"n\":2}},"
                + "{\"key\":\"b\",\"name\":\"B\",\"type\":3,\"api\":\"csp_X\","
                + "\"jar\":\"https://y.com/own.jar\",\"ext\":\"plain\"}]}");
        check(cfgSites.size() == 2
                && cfgSites.get(0).jar.equals("https://x.com/spider.jar;md5;abc")
                && cfgSites.get(0).ext.contains("\"token\":\"t1\"")
                && cfgSites.get(1).jar.equals("https://y.com/own.jar")
                && cfgSites.get(1).ext.equals("plain"),
                "config root spider + ext object serialised");
        String mergedHome = JarCore.mergeHome(
                "{\"class\":[{\"type_id\":\"1\",\"type_name\":\"电影\"}],\"list\":[]}",
                "{\"list\":[{\"vod_id\":\"9\",\"vod_name\":\"片\"}]}");
        check(mergedHome.contains("电影") && mergedHome.contains("片"), "merge home vod list");
        check(JarCore.extToString(null).isEmpty()
                && JarCore.extToString("x").equals("x"), "ext to string");
        String transformed = JsCore.transform(
                "import {_, load} from 'assets://js/lib/cat.js';\n"
                + "let spider = { home: async () => ({}) };\n"
                + "export default __jsEvalReturn(spider);");
        check(!transformed.contains("import") && transformed.contains("globalThis.__spider"),
                "js transform strips import captures default");
        String ruleT = JsCore.transform("var rule = { title: 'x' };");
        check(ruleT.contains("__drpySpider(rule)"), "js transform drpy fallback");
        check(JsCore.looksLikeSpider("export default {}")
                && JsCore.looksLikeSpider("var rule = {}")
                && !JsCore.looksLikeSpider("hello"), "looksLikeSpider");
        check(JsCore.harness("category", "{\"tid\":\"1\",\"pg\":2}", "ext'x")
                .contains("sp.category"), "js harness category");
        check(Online.pyNameFromUrl("https://x.com/%E7%8C%AB%E6%BA%90.js").length() > 0,
                "single js name from url");

        // v0.7.20 multi-config
        java.util.List<Online.ConfigEntry> cfgs =
                Online.parseConfigs("", "https://x.com/tvbox-ok.json");
        check(cfgs.size() == 1 && cfgs.get(0).name.equals("x.com/tvbox-ok"),
                "legacy single config migrates");
        check(Online.upsertConfig(cfgs, "龙哥", "https://lg.example/api.json") == 1
                && cfgs.size() == 2, "add second config");
        check(Online.upsertConfig(cfgs, "我的", "https://x.com/tvbox-ok.json") == 0
                && cfgs.size() == 2 && cfgs.get(0).name.equals("我的"),
                "same url upsert renames no dup");
        String ser = Online.serializeConfigs(cfgs);
        java.util.List<Online.ConfigEntry> back = Online.parseConfigs(ser, "");
        check(back.size() == 2 && back.get(1).name.equals("龙哥")
                && back.get(1).url.equals("https://lg.example/api.json"),
                "configs serialize roundtrip");
        check(Online.currentConfig(back, "https://lg.example/api.json").name.equals("龙哥")
                && Online.currentConfig(back, "https://gone.example/x.json").name.equals("我的")
                && Online.currentConfig(new java.util.ArrayList<>(), "x") == null,
                "current config fallback");
        check(Online.upsertConfig(cfgs, "", "notaurl") == -1
                && Online.configNameFromUrl("http://192.168.1.5:5757/config/1")
                        .equals("192.168.1.5:5757/1"), "config url validation + name");
        java.util.List<Online.ConfigEntry> esc = new java.util.ArrayList<>();
        Online.upsertConfig(esc, "a\"b\\c", "https://e.com/a.json");
        check(Online.parseConfigs(Online.serializeConfigs(esc), "")
                .get(0).name.equals("a\"b\\c"), "config name escaping roundtrip");

        check(Core.ratingValue("8.4") == 8.4 && Core.ratingValue("") == 0
                && Core.ratingValue("abc") == 0 && Core.ratingValue("11") == 0,
                "rating value parse");
        check(Core.rankScore("8.0", "2024") > Core.rankScore("8.0", "2000")
                && Core.rankScore("", "2024") == 0, "rank score year tiebreak");
        // ---- plugin architecture phase 1 (v0.7.21) ----
        Plugin.Registry reg = Plugin.builtinRegistry("0.7.21");
        check(reg.plugins().size() == 5
                && reg.plugins().get(0).id.equals(Plugin.ID_LIBRARY)
                && reg.get(Plugin.ID_PY).canDisable()
                && !reg.get(Plugin.ID_LIBRARY).canDisable()
                && !reg.get(Plugin.ID_ONLINE).canDisable(),
                "builtin registry: 5 layers, core cannot disable");
        check(reg.entries(Plugin.ENTRY_RUNTIME).size() == 3
                && reg.entries(Plugin.ENTRY_NAV).size() == 2
                && reg.entries(Plugin.ENTRY_RUNTIME).get(0).entryId
                        .equals("runtime-python.runtime"),
                "entry registration prefixed + ordered");
        Plugin.Manifest dup = Plugin.parseManifest(
                "{\"id\":\"runtime-python\",\"name\":\"x\",\"version\":\"1\","
                + "\"builtin\":true}");
        check(!reg.register(dup).isEmpty(), "duplicate plugin id refused");
        check(Plugin.compatError(reg.get(Plugin.ID_JS), Plugin.HOST_API,
                "armeabi-v7a", 26).isEmpty(),
                "builtin runtime compat on 32-bit TV");
        String sha = "a".repeat(64);
        Plugin.Manifest ext = Plugin.parseManifest(
                "{\"id\":\"demo-ext\",\"name\":\"演示\",\"version\":\"1.2\","
                + "\"versionCode\":3,\"minHostApi\":2,\"abi\":\"arm64-v8a\","
                + "\"url\":\"https://e.com/p.zip\",\"sha256\":\"" + sha + "\"}");
        check(Plugin.compatError(ext, 1, "arm64-v8a", 34).contains("宿主 API"),
                "minHostApi refusal");
        check(Plugin.compatError(ext, 2, "armeabi-v7a", 34).contains("装不上"),
                "abi refusal on 32-bit");
        check(Plugin.compatError(ext, 2, "arm64-v8a", 34).isEmpty(),
                "external manifest compatible");
        Plugin.Manifest badSha = Plugin.parseManifest(
                "{\"id\":\"bad\",\"name\":\"b\",\"version\":\"1\","
                + "\"url\":\"https://e.com/p.zip\",\"sha256\":\"xyz\"}");
        check(Plugin.validateManifest(badSha).contains("sha256"),
                "external sha256 required");
        java.util.List<String> skipped = new java.util.ArrayList<>();
        java.util.List<Plugin.Manifest> cat = Plugin.parseCatalog(
                "{\"schemaVersion\":1,\"name\":\"m\",\"entries\":["
                + "{\"id\":\"demo-ext\",\"name\":\"演示\",\"kind\":\"plugin\","
                + "\"versions\":["
                + "{\"version\":\"1.0\",\"versionCode\":1,\"abi\":\"all\","
                + "\"url\":\"https://e.com/1.zip\",\"size\":10,\"sha256\":\"" + sha + "\"},"
                + "{\"version\":\"2.0\",\"versionCode\":2,\"abi\":\"arm64-v8a\","
                + "\"url\":\"https://e.com/2.zip\",\"size\":10,\"sha256\":\"" + sha + "\","
                + "\"minHostApi\":9}]},"
                + "{\"id\":\"old\",\"name\":\"旧\",\"kind\":\"plugin\",\"versions\":["
                + "{\"version\":\"1.0\",\"versionCode\":1,\"abi\":\"x86\","
                + "\"url\":\"https://e.com/o.zip\",\"size\":10,\"sha256\":\"" + sha + "\"}]}]}",
                1, "armeabi-v7a", 26, skipped);
        check(cat.size() == 1 && cat.get(0).version.equals("1.0")
                && skipped.size() == 1,
                "catalog picks newest compatible, skips bad entry");
        check(Plugin.parseCatalog("{\"schemaVersion\":2,\"entries\":[]}",
                1, "arm64-v8a", 34, skipped).isEmpty(),
                "catalog schema gate");
        // runtime gating locks only its own source kind
        Online.Site pySite = new Online.Site();
        pySite.type = 3; pySite.api = "https://e.com/a.py";
        Online.Site jsSite2 = new Online.Site();
        jsSite2.type = 3; jsSite2.api = "https://e.com/a.js";
        Plugin.setRuntimeEnabled(Plugin.ID_PY, false);
        check(!pySite.supported() && pySite.kindLabel().contains("已停用")
                && jsSite2.supported(), "disabled runtime locks its kind only");
        Plugin.setRuntimeEnabled(Plugin.ID_PY, true);
        check(pySite.supported(), "re-enabled runtime unlocks");

        // v0.7.24 black screen / volume / downgrade
        check(Core.restoredVolume(0, 9, 15) == 9, "volume restores saved");
        check(Core.restoredVolume(0, 0, 15) == 7, "volume never muted default");
        check(Core.restoredVolume(5, 9, 15) == 5, "volume keeps current");
        check(Core.blackScreenVerdict(false, true, false, 7000, 5000, false) == 1,
                "black verdict recover");
        check(Core.blackScreenVerdict(false, true, false, 13000, 9000, true) == 2,
                "black verdict switch");
        check(Core.blackScreenVerdict(true, true, false, 13000, 9000, true) == 0,
                "first frame ok");
        check(Core.blackScreenVerdict(false, true, true, 13000, 9000, true) == 2,
                "buffering not black");
        check(Core.codecLabel("video/hevc", 2, 6).contains("10bit"),
                "hevc10 label");
        check(Core.codecLabel("video/dolby-vision", -1, -1).contains("杜比"),
                "dv label");
        check(Core.trackScore("video/avc", 1920, 1080)
                > Core.trackScore("video/dolby-vision", 3840, 2160),
                "track prefers avc1080 over dv4k");
        check(Core.trackScore("audio/mp4a-latm", 0, 0)
                > Core.trackScore("audio/vnd.dts", 0, 0), "aac over dts");
        String master = "#EXTM3U\n"
            + "#EXT-X-STREAM-INF:BANDWIDTH=20000000,RESOLUTION=3840x2160,CODECS=\"hvc1.2.4\".toString()\n4k.m3u8\n";
        // build master without quote tricks
        master = "#EXTM3U\n"
            + "#EXT-X-STREAM-INF:BANDWIDTH=20000000,RESOLUTION=3840x2160,CODECS=hvc1\n4k.m3u8\n"
            + "#EXT-X-STREAM-INF:BANDWIDTH=4000000,RESOLUTION=1920x1080,CODECS=avc1\n1080.m3u8\n"
            + "#EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=854x480,CODECS=avc1\n480.m3u8\n";
        String dg = PlayProxy.downgradePlaylist(master,
                "https://cdn.example.com/v/master.m3u8", 9999);
        check(dg.contains("1080.m3u8") && !dg.contains("4k.m3u8"),
                "hls downgrade picks 1080 avc");
        check(Core.diagLine("HEVC 10bit", 3840, 2160, "c2.qti.hevc.decoder",
                "AAC", 2400, 1080, false).contains("未出首帧"), "diag line");

        // v0.7.25 PackageInstaller session install
        check(Core.installStatusAction(-1) == 0, "pending user action");
        check(Core.installStatusAction(0) == 1, "install success");
        check(Core.installStatusAction(2) == 2, "install aborted");
        check(Core.installStatusText(2, "").contains("重试安装"), "abort keeps retry");
        check(Core.installStatusText(6, null).contains("空间"), "storage text");
        check(Core.installStatusText(99, "x").contains("99"), "unknown status text");
        check(Core.installErrorText("提交会话", "SecurityException", "denied")
                .contains("提交会话"), "install error stage");
        check(Core.installErrorText("写入安装包", "IOException", null)
                .contains("重试安装"), "install error retry");
        check(Core.reuseDownloadedApk(40880447, 40880447), "reuse exact size");
        check(!Core.reuseDownloadedApk(100, 40880447), "no reuse truncated");
        check(Core.reuseDownloadedApk(40880447, 0), "reuse unknown size");
        check(!Core.reuseDownloadedApk(0, 0), "no reuse empty");

        // v0.7.26 Douban charts: 热播/Top250/榜单豆瓣, 片库本地
        check(Douban.isChartMode(0) && Douban.isChartMode(2)
                && Douban.isChartMode(3) && !Douban.isChartMode(1),
                "chart modes douban, library local");
        check(Douban.sectionsFor(0).size() == 2
                && Douban.sectionsFor(2).get(0).collection.equals("movie_top250")
                && Douban.sectionsFor(2).get(0).count == 250
                && Douban.sectionsFor(3).get(0).collection.equals("movie_weekly_best"),
                "chart sections");
        String hot = "{\"ok\":true,\"total\":250,\"items\":["
            + "{\"id\":\"1292052\",\"title\":\"肖申克的救赎\",\"year\":\"\","
            + "\"poster\":\"https://img3.doubanio.com/p.jpg\",\"type\":\"movie\","
            + "\"rating\":{\"value\":9.7},"
            + "\"cardSubtitle\":\"1994 / 美国 / 剧情\"},"
            + "{\"id\":\"2\",\"title\":\"峡湾\",\"year\":\"2026\",\"poster\":\"\","
            + "\"rating\":{\"value\":8},\"cardSubtitle\":\"2026 / 挪威\"}]}";
        List<Douban.Entry> es2 = Douban.parseHot(hot, "豆瓣 Top250");
        check(es2.size() == 2 && es2.get(0).year.equals("1994")
                && es2.get(0).rating == 9.7 && es2.get(0).rank == 1
                && es2.get(1).rank == 2, "parse hot year from subtitle");
        // v0.7.27 TMDB charts parse + url
        List<Douban.Entry> tm = Tmdb.parse("{\"results\":[{\"id\":1,\"title\":\"片\",\"release_date\":\"2024-01-01\",\"poster_path\":\"/a.jpg\",\"vote_average\":8.5}]}", "热门电影");
        check(tm.size() == 1 && tm.get(0).year.equals("2024")
                && tm.get(0).poster.endsWith("/w500/a.jpg"), "tmdb parse");
        check(Tmdb.url("", Tmdb.sectionsFor(0).get(0), 1, "abc")
                .contains("api_key=abc"), "tmdb api_key url");
        check(!Tmdb.url("", Tmdb.sectionsFor(0).get(0), 1, "a.b.c")
                .contains("api_key"), "tmdb bearer url");
        check(Douban.parseHot("not json", "x").isEmpty()
                && Douban.parseHot("{\"items\":[]}", "x").isEmpty(),
                "parse hot empty safe");
        List<Douban.Entry> mergedChart = Douban.merge(Arrays.asList(es2, es2));
        check(mergedChart.size() == 2, "merge dedupe by id");
        Core.Item local1 = new Core.Item();
        local1.title = "肖申克的救赎"; local1.year = "1994";
        Core.Item local2 = new Core.Item();
        local2.title = "峡湾"; local2.year = "1999";
        check(Douban.matchLocal(es2.get(0), Arrays.asList(local2, local1)) == local1,
                "match local exact+year");
        check(Douban.matchLocal(es2.get(1), Arrays.asList(local2)) == null,
                "match local year veto remake");
        Core.Item ci = Douban.toItem(es2.get(0));
        check(ci.rating.equals("9.7") && ci.posterReferer.contains("douban")
                && ci.videoUrl.startsWith("douban://"), "chart item fields");
        check(ci.srcId.equals("chart-douban")
                && Tmdb.toItem(tm.get(0)).srcId.equals("chart-tmdb"),
                "chart srcId for referer/no-auth");
        check(Tmdb.cleanToken(" Bearer a.b.c\n").equals("a.b.c")
                && Tmdb.cleanToken(" abc ").equals("abc")
                && Tmdb.isLongToken("a.b.c") && !Tmdb.isLongToken("abc"),
                "tmdb clean token");
        check(Douban.parseSubjectPoster(
                "{\"poster\":\"https://img9.doubanio.com/p.webp\"}")
                .endsWith("p.webp")
                && Douban.subjectUrl("38643086").contains("subject?id=38643086"),
                "douban subject poster backfill");

        // v0.7.28 player clock + resolution badge
        check(Core.clockLabel(9000).equals("00:09")
                && Core.clockLabel(140000).equals("02:20")
                && Core.clockLabel(3723000).equals("1:02:03")
                && Core.clockLabel(-5).equals("00:00"), "clock label");
        check(Core.resolutionBadge(1280, 720).equals("720")
                && Core.resolutionBadge(3840, 2160).equals("4K")
                && Core.resolutionBadge(0, 0).isEmpty(), "resolution badge");


        // v0.7.31 chart fake source / aggregate-in-detail fixes
        check(Douban.searchKeyword("八仙！").equals("八仙")
                && Douban.searchKeyword("八仙!？").equals("八仙")
                && Douban.searchKeyword("肖申克的救赎").equals("肖申克的救赎")
                && Douban.searchKeyword("！！").equals("！！"),
                "chart search keyword strips trailing punct");
        List<Online.Line> fake = Online.parsePlayLines("豆瓣",
                "详情$https://example.com/detail");
        check(fake.isEmpty(), "douban fake line/episode dropped");
        List<Online.Line> mixed = Online.parsePlayLines("豆瓣$$$正片",
                "详情$https://example.com/d$$$第1集$https://example.com/1.m3u8#详情$https://example.com/x");
        check(mixed.size() == 1 && mixed.get(0).name.equals("正片")
                && mixed.get(0).episodes.size() == 1,
                "fake episodes filtered, real line kept");
        check(Online.isFakeEpisode("TMDB", "第1集")
                && Online.isFakeEpisode("线路1", "详情")
                && !Online.isFakeEpisode("正片", "第1集"),
                "fake episode predicate");
        check(Douban.isChartItem(ci) && !Douban.isChartItem(local1),
                "chart item predicate");
        check(Core.playButtonLabel(true, true).equals("▶ 继续播放")
                && Core.playButtonLabel(false, true).equals("▶ 立即播放")
                && Core.playButtonLabel(false, false).equals("正在搜全部源…"),
                "play button label no episode/pct appended");
        check(Douban.hiResPoster(
                "https://img3.doubanio.com/view/photo/s_ratio_poster/public/p1.jpg")
                .contains("l_ratio_poster")
                && Douban.hiResPoster(
                "https://img3.doubanio.com/view/photo/s/public/p1.jpg")
                .contains("/view/photo/l/")
                && Douban.hiResPoster("https://image.tmdb.org/t/p/w500/a.jpg")
                .contains("/t/p/w780/")
                && Douban.hiResPoster("http://192.168.1.2/poster.jpg")
                .equals("http://192.168.1.2/poster.jpg"),
                "hero poster hi-res upgrade");
        // v0.7.31 catpaw interface + disguised config recognition
        check(Online.isCatPawInterface(
                "https://9280.kstore.vip/cat/index.js.md5")
                && Online.isCatPawInterface(
                "https://raw.githubusercontent.com/x/y/main/index.js")
                && !Online.isCatPawInterface(
                "https://9763.kstore.vip/aowu.json")
                && !Online.isCatPawInterface(
                "https://example.com/spider/guazi.js"),
                "catpaw interface recognition");
        String pngCfg = "\uFFFD\uFFFD\uFFFD\uFFFD \r\n\u001A\n"
                + "IHDR....IEND...."
                + "{\"sites\":[{\"key\":\"a\",\"name\":\"源A\",\"type\":1,"
                + "\"api\":\"https://example.com/api\"}],\"parses\":[]}";
        check(Online.parseTvBoxConfig(pngCfg).size() == 1,
                "png-disguised config json dug out");
        check(Online.configBodyKind("<html><body>官网</body></html>")
                .equals("html")
                && Online.configErrorText("嗷呜", "<html>官网</html>")
                .contains("网页")
                && Online.configErrorText("x", "exports.start = () => {}")
                .contains("猫源接口"),
                "config error human text");

        // v0.7.32 home top rows removed: charts live in the picker,
        // default 热播, title follows source + chart.
        check(Douban.CHART_MODES.length == 3
                && Douban.CHART_MODES[0] == 0 && Douban.CHART_MODES[1] == 2
                && Douban.CHART_MODES[2] == 3,
                "picker chart modes hot/top250/list");
        check(Douban.normalizeChartMode(0) == 0
                && Douban.normalizeChartMode(2) == 2
                && Douban.normalizeChartMode(3) == 3
                && Douban.normalizeChartMode(1) == 0
                && Douban.normalizeChartMode(99) == 0
                && Douban.normalizeChartMode(-1) == 0,
                "chart mode default hot, invalid resets");
        check(Douban.chartModeName(0).equals("热播")
                && Douban.chartModeName(2).equals("Top250")
                && Douban.chartModeName(3).equals("榜单"),
                "chart mode names");
        check(Douban.chartTitle(0, 0).contains("豆瓣热播")
                && Douban.chartTitle(0, 2).contains("豆瓣Top250")
                && Douban.chartTitle(0, 3).contains("豆瓣榜单")
                && Douban.chartTitle(1, 0).contains("TMDB热播")
                && Douban.chartTitle(1, 3).contains("TMDB榜单"),
                "home title follows source and chart");

        // v0.7.32 detail no-lines: pill never stuck on 正在查找
        check(Core.playButtonLabel(false, false, true)
                .equals("正在搜全部源…")
                && Core.playButtonLabel(false, false, false)
                .equals("全部源都没搜到")
                && Core.playButtonLabel(true, false, false)
                .equals("全部源都没搜到")
                && Core.aggSearchLabel(3, 101)
                .equals("正在搜全部源… 已搜 3/101")
                && Core.playButtonLabel(false, true, false)
                .equals("▶ 立即播放")
                && Core.playButtonLabel(true, true, true)
                .equals("▶ 继续播放"),
                "play pill searching vs done-empty retry");

        // v0.7.32 aggregate ranking / dedupe
        Online.Vod vExact = new Online.Vod();
        vExact.name = "欢迎来龙餐馆"; vExact.year = "2026";
        Online.Vod vExactOld = new Online.Vod();
        vExactOld.name = "欢迎来龙餐馆！"; vExactOld.year = "2019";
        Online.Vod vContains = new Online.Vod();
        vContains.name = "欢迎来龙餐馆 第二季"; vContains.year = "2026";
        Online.Vod vOther = new Online.Vod();
        vOther.name = "龙餐馆"; vOther.year = "2026";
        check(Online.matchRank("欢迎来龙餐馆", "2026", vExact) == 0
                && Online.matchRank("欢迎来龙餐馆", "2026", vExactOld) == 1
                && Online.matchRank("欢迎来龙餐馆", "2026", vContains) == 2
                && Online.matchRank("欢迎来龙餐馆", "2026", vOther) == 2,
                "agg rank exact+year, exact, contains");
        check(Online.bestVod("欢迎来龙餐馆", "2026",
                Arrays.asList(vContains, vExactOld, vExact)) == vExact,
                "agg best per source only");
        Online.Site sA = new Online.Site(); sA.key = "a"; sA.name = "A";
        Online.Site sB = new Online.Site(); sB.key = "b"; sB.name = "B";
        Online.Site sC = new Online.Site(); sC.key = "c"; sC.name = "C";
        List<Online.AggHit> hits = new ArrayList<>(Arrays.asList(
                new Online.AggHit(sB, vContains, 2, 100),
                new Online.AggHit(sA, vExact, 0, 900),
                new Online.AggHit(sC, vExactOld, 1, 50)));
        Online.sortAggHits(hits);
        check(hits.get(0).site == sA && hits.get(1).site == sC
                && hits.get(2).site == sB, "agg hits sorted by rank");
        // v0.7.32 source health store / skip / summary
        Online.Health hh = new Online.Health();
        hh.state = Online.HEALTH_DEAD; hh.ms = 8000; hh.fails = 2;
        hh.at = 123L; hh.reason = "超时|x";
        Map<String, Online.Health> hmap = new HashMap<>();
        hmap.put("cfg|a", hh);
        Online.Health hOk = new Online.Health();
        hOk.state = Online.HEALTH_OK; hOk.ms = 300;
        hmap.put("cfg|b", hOk);
        Map<String, Online.Health> hback =
                Online.healthMapDecode(Online.healthMapEncode(hmap));
        check(hback.get("cfg|a").state == Online.HEALTH_DEAD
                && hback.get("cfg|a").fails == 2
                && hback.get("cfg|a").reason.equals("超时/x")
                && hback.get("cfg|b").ms == 300,
                "health map encode/decode roundtrip");
        List<Online.Site> ordered = Online.aggOrder(
                Arrays.asList(sA, sB, sC), hmap, st -> "cfg|" + st.key);
        check(ordered.size() == 2 && ordered.get(0) == sB
                && ordered.get(1) == sC,
                "agg order skips dead, ok first, untested next");
        int[] hcounts = Online.healthCounts(
                Arrays.asList(sA, sB, sC), hmap, st -> "cfg|" + st.key);
        check(hcounts[0] == 1 && hcounts[1] == 1 && hcounts[2] == 1
                && Online.healthSummary(3, 1, 1)
                .equals("共 3 个，通 1，失效 1"),
                "health counts and summary");
        check(Online.healthReason("Read timed out").equals("超时")
                && Online.healthReason("HTTP 404").contains("404")
                && Online.healthReason("Unable to resolve host")
                .contains("域名"),
                "health reason human text");

        // v0.7.32 redirect following (嗷呜 /tv 302 -> PNG config)
        check(Online.idnaUrl("http://www.嗷呜.cc/tv")
                .equals("http://www.xn--nsr30b.cc/tv")
                && Online.resolveRedirect("http://www.嗷呜.cc/tv",
                        "/tv2").equals("http://www.xn--nsr30b.cc/tv2")
                && Online.resolveRedirect("http://a.cc/tv",
                        "//b.cc/x.json").equals("http://b.cc/x.json"),
                "idna + relative redirect resolve");
        String pngCfg2 = "\uFFFD\uFFFD\uFFFD\uFFFD \r\n\u001A\n"
                + "IHDR....IEND...."
                + "{\"sites\":[{\"key\":\"a\",\"name\":\"源A\",\"type\":3,"
                + "\"api\":\"csp_X\"}],\"parses\":[]}";
        Map<String, Online.Resp> fakeNet = new HashMap<>();
        Online.Resp r302 = new Online.Resp();
        r302.code = 302;
        r302.location = "https://nos.example.com/x.png";
        fakeNet.put("http://www.xn--nsr30b.cc/tv", r302);
        Online.Resp rPng = new Online.Resp();
        rPng.code = 200;
        rPng.bytes = pngCfg2.getBytes(StandardCharsets.UTF_8);
        fakeNet.put("https://nos.example.com/x.png", rPng);
        Online.Resp r302b = new Online.Resp();
        r302b.code = 302; r302b.location = "/real.json";
        fakeNet.put("http://a.cc/tv", r302b);
        Online.Resp rJson = new Online.Resp();
        rJson.code = 200;
        rJson.bytes = ("{\"sites\":[{\"key\":\"k\",\"name\":\"凯速\","
                + "\"type\":1,\"api\":\"https://e.cc/api\"}]}")
                .getBytes(StandardCharsets.UTF_8);
        fakeNet.put("http://a.cc/real.json", rJson);
        Online.Resp rLoop = new Online.Resp();
        rLoop.code = 302; rLoop.location = "http://loop.cc/tv";
        fakeNet.put("http://loop.cc/tv", rLoop);
        Online.Fetcher fakeFetch = u -> {
            Online.Resp r = fakeNet.get(u);
            if (r == null) throw new Exception("no fake " + u);
            return r;
        };
        try {
            String body302 = Online.fetchFollowing(fakeFetch,
                    "http://www.嗷呜.cc/tv", 5).body();
            check(Online.parseTvBoxConfig(body302).size() == 1,
                    "302 to png config dug out");
            String bodyJson = Online.fetchFollowing(fakeFetch,
                    "http://a.cc/tv", 5).body();
            check(Online.parseTvBoxConfig(bodyJson).size() == 1
                    && Online.parseTvBoxConfig(bodyJson).get(0).name
                    .equals("凯速"), "302 relative to json config");
        } catch (Exception e) {
            check(false, "redirect fetch threw " + e.getMessage());
        }
        boolean loopThrew = false;
        try {
            Online.fetchFollowing(fakeFetch, "http://loop.cc/tv", 5);
        } catch (Exception e) {
            loopThrew = String.valueOf(e.getMessage()).contains("环");
        }
        check(loopThrew, "redirect loop detected");

        System.out.println("ALL " + pass + " CHECKS PASSED");
    }
}
