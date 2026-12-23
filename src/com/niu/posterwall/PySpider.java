package com.niu.posterwall;

import android.content.Context;

import com.chaquo.python.PyObject;
import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Embedded Python (Chaquopy, CPython 3.11) runner for user-added
 * type3 py spiders. Nothing is built in: the .py file is downloaded
 * from the user's own TVBox config into the app-private directory
 * and executed there. Calls are serialized (one interpreter) and
 * time-boxed so a stuck source cannot freeze the UI forever.
 */
public class PySpider {
    /** Drop cached spider instances before playback (memory). */
    public static void releaseCache(android.content.Context ctx) {
        try {
            if (!Python.isStarted()) return;
            Python.getInstance().getModule("gaogao_py").callAttr("release");
        } catch (Throwable ignored) {}
    }
    private static final ExecutorService PY = Executors.newSingleThreadExecutor();
    private static volatile boolean started = false;

    static synchronized void ensureStarted(Context ctx) {
        if (!started) {
            if (!Python.isStarted())
                Python.start(new AndroidPlatform(ctx.getApplicationContext()));
            started = true;
        }
    }

    /** Chaquopy errors may carry a whole traceback; keep the last
     *  error line so e.g. "ModuleNotFoundError: No module named
     *  'lxml'" shows in full instead of being truncated. */
    public static String shortPyError(String msg) {
        if (msg == null || msg.trim().isEmpty()) return "py 源执行出错";
        String last = "";
        for (String ln : msg.split("\n")) {
            String t = ln.trim();
            if (!t.isEmpty()) last = t;
        }
        return last.isEmpty() ? msg.trim() : last;
    }

    static String md5(String s) {
        try {
            byte[] d = MessageDigest.getInstance("MD5")
                    .digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b & 0xff));
            return sb.toString();
        } catch (Exception e) { return String.valueOf(s.hashCode()); }
    }

    /** Download (or reuse cached) spider .py; refresh if older than a day. */
    static File ensureSpiderFile(Context ctx, Online.Site site) throws Exception {
        File dir = new File(ctx.getFilesDir(), "pyspiders");
        if (!dir.exists()) dir.mkdirs();
        File f = new File(dir, md5(site.api) + ".py");
        boolean fresh = f.exists() && f.length() > 0
                && System.currentTimeMillis() - f.lastModified() < 24L * 3600 * 1000;
        if (fresh) return f;
        byte[] data;
        try {
            data = Online.fetchFollowing(u -> {
                HttpURLConnection c = (HttpURLConnection)
                        new URL(u).openConnection();
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(8000);
                c.setReadTimeout(15000);
                c.setRequestProperty("User-Agent",
                        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36");
                Online.Resp resp = new Online.Resp();
                resp.code = c.getResponseCode();
                String loc = c.getHeaderField("Location");
                resp.location = loc == null ? "" : loc;
                if (resp.code >= 200 && resp.code < 300) {
                    java.io.ByteArrayOutputStream bos =
                            new java.io.ByteArrayOutputStream();
                    byte[] buf = new byte[16384]; int n;
                    try (InputStream in = c.getInputStream()) {
                        while ((n = in.read(buf)) > 0) {
                            bos.write(buf, 0, n);
                            if (bos.size() > 4_000_000)
                                throw new Exception("py 源文件过大");
                        }
                    }
                    resp.bytes = bos.toByteArray();
                }
                return resp;
            }, site.api, 5).bytes;
        } catch (Exception e) {
            if (f.exists() && f.length() > 0) return f; // stale cache beats nothing
            throw new Exception("下载 py 源失败 " + e.getMessage());
        }
        File tmp = new File(dir, f.getName() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(data);
        }
        if (!tmp.renameTo(f)) { tmp.delete(); throw new Exception("保存 py 源失败"); }
        return f;
    }

    /**
     * Call one spider action; returns TVBox-shaped JSON.
     * action: home / category / detail / search / player.
     */
    public static String call(final Context ctx, final Online.Site site,
                              final String action, final String argsJson)
            throws Exception {
        ensureStarted(ctx);
        final File file = ensureSpiderFile(ctx, site);
        Callable<String> task = () -> {
            PyObject mod = Python.getInstance().getModule("gaogao_py");
            PyObject r = mod.callAttr("call",
                    site.key.isEmpty() ? site.name : site.key,
                    file.getAbsolutePath(),
                    site.ext == null ? "" : site.ext,
                    action, argsJson == null ? "{}" : argsJson);
            return r == null ? "{}" : r.toString();
        };
        Future<String> fut = PY.submit(task);
        try {
            return fut.get(45, TimeUnit.SECONDS);
        } catch (java.util.concurrent.TimeoutException e) {
            fut.cancel(false); // python thread may linger; UI must not
            throw new Exception("py 源响应超时（45 秒），源可能失效或网络不通");
        } catch (java.util.concurrent.ExecutionException e) {
            Throwable cause = e.getCause();
            String msg = cause == null ? e.getMessage() : cause.getMessage();
            throw new Exception(shortPyError(msg));
        }
    }
}
