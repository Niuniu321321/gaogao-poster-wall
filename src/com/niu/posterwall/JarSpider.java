package com.niu.posterwall;

import android.content.Context;
import android.util.Log;

import com.github.catvod.crawler.Spider;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import dalvik.system.DexClassLoader;

/**
 * Embedded jar-spider runner (v0.7.19): downloads the spider jar
 * named by the user's own TVBox config (root "spider" field or a
 * site's "jar" field) into the app-private directory, loads it with
 * DexClassLoader against the host Spider base class plus bundled
 * Gson/Jsoup, and calls init/home/category/detail/search/player
 * serialized and time-boxed like the py/JS runners. Nothing is
 * built in: jar address and ext come from the user's config.
 */
public class JarSpider {
    private static final String TAG = "JarSpider";
    private static final ExecutorService JAR = Executors.newSingleThreadExecutor();
    private static final Map<String, ClassLoader> LOADERS = new HashMap<>();
    private static final Map<String, Spider> SPIDERS = new HashMap<>();

    public static void releaseCache() {
        JAR.execute(() -> {
            for (Spider s : SPIDERS.values()) {
                try { s.destroy(); } catch (Throwable ignored) {}
            }
            SPIDERS.clear();
            LOADERS.clear();
        });
    }

    static String md5File(File f) {
        try (InputStream in = new FileInputStream(f)) {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest()) sb.append(String.format("%02x", b & 0xff));
            return sb.toString();
        } catch (Exception e) { return ""; }
    }

    static File ensureJarFile(Context ctx, String jarUrl, String wantMd5)
            throws Exception {
        File dir = new File(ctx.getFilesDir(), "jarspiders");
        if (!dir.exists()) dir.mkdirs();
        File f = new File(dir, PySpider.md5(jarUrl) + ".jar");
        boolean fresh = f.exists() && f.length() > 0
                && (wantMd5.isEmpty()
                    ? System.currentTimeMillis() - f.lastModified() < 24L * 3600 * 1000
                    : wantMd5.equalsIgnoreCase(md5File(f)));
        if (fresh) return f;
        byte[] data;
        try {
            data = Online.fetchFollowing(u -> {
                HttpURLConnection c = (HttpURLConnection)
                        new URL(u).openConnection();
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(10000);
                c.setReadTimeout(30000);
                c.setRequestProperty("User-Agent",
                        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36");
                Online.Resp resp = new Online.Resp();
                resp.code = c.getResponseCode();
                String loc = c.getHeaderField("Location");
                resp.location = loc == null ? "" : loc;
                if (resp.code >= 200 && resp.code < 300) {
                    java.io.ByteArrayOutputStream bos =
                            new java.io.ByteArrayOutputStream();
                    byte[] buf = new byte[65536]; int n;
                    try (InputStream in = c.getInputStream()) {
                        while ((n = in.read(buf)) > 0) {
                            bos.write(buf, 0, n);
                            if (bos.size() > 64_000_000L)
                                throw new Exception("spider jar 过大");
                        }
                    }
                    resp.bytes = bos.toByteArray();
                }
                return resp;
            }, jarUrl, 5).bytes;
        } catch (Exception e) {
            if (f.exists() && f.length() > 0) return f;
            throw new Exception("下载 spider jar 失败 " + e.getMessage());
        }
        File tmp = new File(dir, f.getName() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(data);
        }
        // DexClassLoader on Android 14+ refuses writable dex files.
        tmp.setReadOnly();
        if (f.exists()) f.delete();
        if (!tmp.renameTo(f)) { tmp.delete(); throw new Exception("保存 spider jar 失败"); }
        f.setReadOnly();
        LOADERS.remove(jarUrl);
        SPIDERS.keySet().removeIf(k -> k.startsWith(jarUrl + "|"));
        return f;
    }

    static ClassLoader loaderFor(Context ctx, String jarUrl, File jarFile)
            throws Exception {
        ClassLoader existing = LOADERS.get(jarUrl);
        if (existing != null) return existing;
        File optDir = new File(ctx.getCodeCacheDir(), "jarspiders");
        if (!optDir.exists()) optDir.mkdirs();
        // Library search path = code cache dir, so shells that
        // extract a .so next to their dex can load it by name.
        ClassLoader cl = new DexClassLoader(jarFile.getAbsolutePath(),
                optDir.getAbsolutePath(), optDir.getAbsolutePath(),
                JarSpider.class.getClassLoader());
        // Jar's own Init (context/executor/handler holder) if present.
        try {
            Class<?> init = Class.forName("com.github.catvod.spider.Init", true, cl);
            Method m = init.getMethod("init", Context.class);
            m.invoke(null, ctx.getApplicationContext());
        } catch (Throwable e) {
            Log.i(TAG, "no Init.init: " + e);
        }
        LOADERS.put(jarUrl, cl);
        return cl;
    }

    static Spider spiderFor(Context ctx, Online.Site site) throws Exception {
        String[] parsed = JarCore.parseSpiderUrl(site.jar);
        String jarUrl = parsed[0];
        if (!jarUrl.startsWith("http"))
            throw new Exception("配置没给 spider jar 地址（根字段 spider 或站点 jar），"
                    + "这个 jar 源没法本地跑");
        String key = jarUrl + "|" + site.api + "|" + site.ext;
        Spider existing = SPIDERS.get(key);
        if (existing != null) return existing;
        File jarFile = ensureJarFile(ctx, jarUrl, parsed[1]);
        ClassLoader cl = loaderFor(ctx, jarUrl, jarFile);
        String clsName = JarCore.className(site.api);
        Class<?> cls;
        try {
            cls = Class.forName(clsName, true, cl);
        } catch (Throwable e) {
            throw new Exception("spider jar 里没有这个源的类 " + clsName
                    + "（jar 可能和配置不配套）");
        }
        Object obj = cls.getDeclaredConstructor().newInstance();
        if (!(obj instanceof Spider))
            throw new Exception(clsName + " 不是标准 jar 蜘蛛（没继承 Spider）");
        Spider spider = (Spider) obj;
        spider.init(ctx.getApplicationContext(), site.ext == null ? "" : site.ext);
        SPIDERS.put(key, spider);
        return spider;
    }

    /** Plain-language jar failure, or null to use the raw message. */
    static String humanJarError(Throwable cause) {
        for (Throwable t = cause; t != null; t = t.getCause()) {
            String m = t.getMessage() == null ? "" : t.getMessage();
            if (t instanceof UnsatisfiedLinkError
                    || m.contains("NativeAmns") || m.contains(".so"))
                return "这个 jar 源带原生壳（.so），本机没能加载它的原生库，"
                        + "这个源暂时跑不了，换个源试";
            if (t instanceof NoClassDefFoundError
                    || t instanceof ClassNotFoundException)
                return "这个 jar 源缺宿主类（" + m.replace('/', '.')
                        + "），暂时跑不了，换个源试";
            if (m.contains("jar not initialized"))
                return "这个 jar 源的壳没初始化成功（多半是它下载真 jar "
                        + "时网络不通），检查网络后重试";
        }
        return null;
    }

    /** Call one spider action; returns TVBox-shaped JSON. */
    public static String call(final Context ctx, final Online.Site site,
                              final String action, final String argsJson)
            throws Exception {
        Callable<String> task = () -> {
            Spider sp = spiderFor(ctx, site);
            JSONObject a = new JSONObject(
                    argsJson == null || argsJson.isEmpty() ? "{}" : argsJson);
            String r;
            switch (action) {
                case "home": {
                    r = sp.homeContent(false);
                    try {
                        String hv = sp.homeVideoContent();
                        r = JarCore.mergeHome(r, hv);
                    } catch (Throwable ignored) {}
                    break;
                }
                case "category":
                    r = sp.categoryContent(a.optString("tid"),
                            String.valueOf(a.optInt("pg", 1)), false,
                            new HashMap<>());
                    break;
                case "detail": {
                    List<String> ids = new ArrayList<>();
                    ids.add(a.optString("id"));
                    r = sp.detailContent(ids);
                    break;
                }
                case "search":
                    r = sp.searchContent(a.optString("key"), false,
                            String.valueOf(a.optInt("pg", 1)));
                    break;
                case "player":
                    r = sp.playerContent(a.optString("flag"),
                            a.optString("id"), new ArrayList<>());
                    break;
                default:
                    throw new Exception("unknown action " + action);
            }
            return r == null || r.trim().isEmpty() ? "{}" : r;
        };
        Future<String> fut = JAR.submit(task);
        try {
            return fut.get(60, TimeUnit.SECONDS);
        } catch (java.util.concurrent.TimeoutException e) {
            fut.cancel(false);
            throw new Exception("jar 源响应超时（60 秒），源可能失效或网络不通");
        } catch (java.util.concurrent.ExecutionException e) {
            Throwable cause = e.getCause();
            while (cause != null && cause.getCause() != null
                    && cause instanceof java.lang.reflect.InvocationTargetException)
                cause = cause.getCause();
            String msg = humanJarError(cause);
            if (msg == null)
                msg = cause == null ? e.getMessage() : cause.getMessage();
            if (msg == null || msg.trim().isEmpty())
                msg = cause == null ? "jar 源执行出错"
                        : cause.getClass().getSimpleName();
            throw new Exception(msg);
        }
    }
}
