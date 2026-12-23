package com.niu.posterwall;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;
import android.util.Log;

import com.whl.quickjs.wrapper.JSCallFunction;
import com.whl.quickjs.wrapper.JSObject;
import com.whl.quickjs.wrapper.QuickJSContext;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Embedded QuickJS runner for user-added CatVod-style JS spiders and
 * drpy rule files (v0.7.18). Architecture learned from Koreplay
 * (runtime as a separate layer, sources as user-added plugins);
 * implementation and shim are our own. QuickJS wrapper:
 * wang.harlon.quickjs:wrapper-android/wrapper-java 2.1.0,
 * Apache-2.0 (QuickJS itself MIT). Nothing is built in: the .js
 * file is downloaded from the user's own config into the
 * app-private directory and executed there, serialized and
 * time-boxed like the py runner.
 */
public class JsSpider {
    private static final String TAG = "JsSpider";
    private static final ExecutorService JS = Executors.newSingleThreadExecutor();
    private static final Map<String, QuickJSContext> CONTEXTS = new HashMap<>();
    private static String shimCache = null;

    public static void releaseCache() {
        JS.execute(() -> {
            for (QuickJSContext c : CONTEXTS.values()) {
                try { c.destroy(); } catch (Throwable ignored) {}
            }
            CONTEXTS.clear();
        });
    }

    static String md5(String s) { return PySpider.md5(s); }

    static File ensureSpiderFile(Context ctx, Online.Site site) throws Exception {
        File dir = new File(ctx.getFilesDir(), "jsspiders");
        if (!dir.exists()) dir.mkdirs();
        File f = new File(dir, md5(site.api) + ".js");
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
                            if (bos.size() > 8_000_000)
                                throw new Exception("JS 源文件过大");
                        }
                    }
                    resp.bytes = bos.toByteArray();
                }
                return resp;
            }, site.api, 5).bytes;
        } catch (Exception e) {
            if (f.exists() && f.length() > 0) return f;
            throw new Exception("下载 JS 源失败 " + e.getMessage());
        }
        File tmp = new File(dir, f.getName() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(data);
        }
        if (!tmp.renameTo(f)) { tmp.delete(); throw new Exception("保存 JS 源失败"); }
        // Source changed: drop any live context built from the old file.
        QuickJSContext old = CONTEXTS.remove(site.api);
        if (old != null) try { old.destroy(); } catch (Throwable ignored) {}
        return f;
    }

    static String shim(Context ctx) throws Exception {
        if (shimCache != null) return shimCache;
        try (InputStream in = ctx.getAssets().open("js/gaogao-shim.js")) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            shimCache = bos.toString("UTF-8");
        }
        return shimCache;
    }

    static String readFile(File f) throws Exception {
        byte[] data = java.nio.file.Files.readAllBytes(f.toPath());
        return new String(data, StandardCharsets.UTF_8);
    }

    // ---------- host bridge ----------
    static String hostReq(String url, String payloadJson) {
        try {
            JSONObject p = new JSONObject(payloadJson == null ? "{}" : payloadJson);
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            int timeout = p.optInt("timeout", 15000);
            c.setConnectTimeout(Math.min(timeout, 15000));
            c.setReadTimeout(timeout);
            c.setInstanceFollowRedirects(true);
            String method = p.optString("method", "GET");
            c.setRequestMethod(method);
            JSONObject headers = p.optJSONObject("headers");
            boolean hasUa = false;
            if (headers != null) {
                Iterator<String> keys = headers.keys();
                while (keys.hasNext()) {
                    String k = keys.next();
                    if (k.equalsIgnoreCase("user-agent")) hasUa = true;
                    c.setRequestProperty(k, headers.optString(k));
                }
            }
            if (!hasUa) c.setRequestProperty("User-Agent",
                    "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36");
            String data = p.optString("data", "");
            if (!data.isEmpty() && ("POST".equals(method) || "PUT".equals(method))) {
                c.setDoOutput(true);
                try (OutputStream out = c.getOutputStream()) {
                    out.write(data.getBytes(StandardCharsets.UTF_8));
                }
            }
            int code = c.getResponseCode();
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            String content = "";
            if (in != null) {
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[16384];
                int n, total = 0;
                while ((n = in.read(buf)) > 0 && total < 8_000_000) {
                    bos.write(buf, 0, n); total += n;
                }
                String charset = p.optString("charset", "");
                Charset cs = StandardCharsets.UTF_8;
                if (!charset.isEmpty()) {
                    try { cs = Charset.forName(charset); } catch (Exception ignored) {}
                }
                content = new String(bos.toByteArray(), cs);
            }
            JSONObject out = new JSONObject();
            out.put("code", code);
            out.put("content", content);
            JSONObject hs = new JSONObject();
            for (Map.Entry<String, java.util.List<String>> e : c.getHeaderFields().entrySet()) {
                if (e.getKey() != null && !e.getValue().isEmpty())
                    hs.put(e.getKey(), e.getValue().get(0));
            }
            out.put("headers", hs);
            return out.toString();
        } catch (Exception e) {
            try {
                JSONObject out = new JSONObject();
                out.put("code", 0);
                out.put("content", "");
                out.put("headers", new JSONObject());
                out.put("error", String.valueOf(e.getMessage()));
                return out.toString();
            } catch (Exception ignored) { return "{\"code\":0,\"content\":\"\",\"headers\":{}}"; }
        }
    }

    static String digest(String algo, String text) {
        try {
            byte[] d = MessageDigest.getInstance(algo)
                    .digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b & 0xff));
            return sb.toString();
        } catch (Exception e) { return ""; }
    }

    static byte[] keyBytes(String s) {
        byte[] raw = s.getBytes(StandardCharsets.UTF_8);
        int len = raw.length <= 16 ? 16 : raw.length <= 24 ? 24 : 32;
        byte[] out = new byte[len];
        System.arraycopy(raw, 0, out, 0, Math.min(raw.length, len));
        return out;
    }

    static String hostAes(String payloadJson) {
        try {
            JSONObject p = new JSONObject(payloadJson);
            boolean enc = p.optBoolean("enc", true);
            String mode = p.optString("mode", "CBC");
            byte[] key = keyBytes(p.optString("key", ""));
            String iv = p.optString("iv", "");
            Cipher cipher = Cipher.getInstance(
                    "AES/" + mode + "/PKCS5Padding");
            SecretKeySpec ks = new SecretKeySpec(key, "AES");
            if ("ECB".equals(mode)) cipher.init(enc ? Cipher.ENCRYPT_MODE : Cipher.DECRYPT_MODE, ks);
            else {
                byte[] ivRaw = iv.getBytes(StandardCharsets.UTF_8);
                byte[] ivb = new byte[16];
                System.arraycopy(ivRaw, 0, ivb, 0, Math.min(ivRaw.length, 16));
                cipher.init(enc ? Cipher.ENCRYPT_MODE : Cipher.DECRYPT_MODE, ks,
                        new IvParameterSpec(ivb));
            }
            if (enc) {
                byte[] out = cipher.doFinal(p.optString("text", "")
                        .getBytes(StandardCharsets.UTF_8));
                return Base64.encodeToString(out, Base64.NO_WRAP);
            }
            byte[] out = cipher.doFinal(Base64.decode(p.optString("text", ""), Base64.DEFAULT));
            return new String(out, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    static QuickJSContext contextFor(Context ctx, Online.Site site, File file)
            throws Exception {
        QuickJSContext existing = CONTEXTS.get(site.api);
        if (existing != null) return existing;
        QuickJSContext q = QuickJSContext.create();
        q.setMemoryLimit(64 * 1024 * 1024);
        SharedPreferences store = ctx.getSharedPreferences("js_spider_store", Context.MODE_PRIVATE);
        JSObject host = q.createNewJSObject();
        host.setProperty("req", (JSCallFunction) args ->
                hostReq(String.valueOf(args[0]), args.length > 1 ? String.valueOf(args[1]) : "{}"));
        host.setProperty("log", (JSCallFunction) args -> {
            Log.i(TAG, site.name + ": " + (args.length > 0 ? String.valueOf(args[0]) : ""));
            return null;
        });
        host.setProperty("md5", (JSCallFunction) args -> digest("MD5", String.valueOf(args[0])));
        host.setProperty("sha1", (JSCallFunction) args -> digest("SHA-1", String.valueOf(args[0])));
        host.setProperty("sha256", (JSCallFunction) args -> digest("SHA-256", String.valueOf(args[0])));
        host.setProperty("b64enc", (JSCallFunction) args -> Base64.encodeToString(
                String.valueOf(args[0]).getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP));
        host.setProperty("b64dec", (JSCallFunction) args -> {
            try {
                return new String(Base64.decode(String.valueOf(args[0]), Base64.DEFAULT),
                        StandardCharsets.UTF_8);
            } catch (Exception e) { return ""; }
        });
        host.setProperty("aes", (JSCallFunction) args -> hostAes(String.valueOf(args[0])));
        host.setProperty("localGet", (JSCallFunction) args ->
                store.getString(md5(site.api) + "|" + String.valueOf(args[0]), ""));
        host.setProperty("localSet", (JSCallFunction) args -> {
            store.edit().putString(md5(site.api) + "|" + String.valueOf(args[0]),
                    args.length > 1 ? String.valueOf(args[1]) : "").apply();
            return null;
        });
        q.getGlobalObject().setProperty("__host", host);
        q.evaluate(shim(ctx), "gaogao-shim.js");
        String src = readFile(file);
        if (!JsCore.looksLikeSpider(src))
            throw new Exception("这个 .js 不像猫源/drpy 源（没找到 export default 或 rule）");
        q.evaluate(JsCore.transform(src), site.name + ".js");
        CONTEXTS.put(site.api, q);
        return q;
    }

    /** Call one spider action; returns TVBox-shaped JSON. */
    public static String call(final Context ctx, final Online.Site site,
                              final String action, final String argsJson)
            throws Exception {
        final File file = ensureSpiderFile(ctx, site);
        Callable<String> task = () -> {
            QuickJSContext q = contextFor(ctx, site, file);
            q.evaluate(JsCore.harness(action, argsJson, site.ext), "harness.js");
            long deadline = System.currentTimeMillis() + 45_000;
            while (System.currentTimeMillis() < deadline) {
                Object done = q.evaluate("globalThis.__done === true");
                if (Boolean.TRUE.equals(done)) break;
                q.evaluate("globalThis.__gaogaoPump && globalThis.__gaogaoPump()");
                Thread.sleep(25);
            }
            Object done = q.evaluate("globalThis.__done === true");
            if (!Boolean.TRUE.equals(done))
                throw new Exception("JS 源响应超时（45 秒），源可能失效或用了本地运行时不支持的写法");
            Object err = q.evaluate("globalThis.__error || ''");
            if (err != null && !String.valueOf(err).isEmpty())
                throw new Exception(shortJsError(String.valueOf(err)));
            Object result = q.evaluate("globalThis.__result || '{}'");
            return result == null ? "{}" : String.valueOf(result);
        };
        Future<String> fut = JS.submit(task);
        try {
            return fut.get(60, TimeUnit.SECONDS);
        } catch (java.util.concurrent.TimeoutException e) {
            fut.cancel(false);
            throw new Exception("JS 源响应超时，源可能失效或网络不通");
        } catch (java.util.concurrent.ExecutionException e) {
            Throwable cause = e.getCause();
            String msg = cause == null ? e.getMessage() : cause.getMessage();
            throw new Exception(msg == null ? "JS 源执行出错" : msg);
        }
    }

    public static String shortJsError(String msg) {
        if (msg == null || msg.trim().isEmpty()) return "JS 源执行出错";
        String[] lines = msg.split("\n");
        String first = lines[0].trim();
        return first.isEmpty() ? msg.trim() : first;
    }
}
