package com.github.catvod.crawler;

import android.content.Context;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Host-side base class for user-added TVBox jar spiders (v0.7.19).
 * The spider jar downloaded from the user's own config contains
 * subclasses of this class; the host must provide it with the
 * standard TVBox spider API surface. Written from the API shape
 * (method names/signatures spiders override), no third-party code.
 */
public abstract class Spider {

    public void init(Context context) throws Exception {
    }

    public void init(Context context, String extend) throws Exception {
        init(context);
    }

    public String homeContent(boolean filter) throws Exception {
        return "";
    }

    public String homeVideoContent() throws Exception {
        return "";
    }

    public String categoryContent(String tid, String pg, boolean filter,
                                  HashMap<String, String> extend)
            throws Exception {
        return "";
    }

    public String detailContent(List<String> ids) throws Exception {
        return "";
    }

    public String searchContent(String key, boolean quick)
            throws Exception {
        return "";
    }

    public String searchContent(String key, boolean quick, String pg)
            throws Exception {
        return searchContent(key, quick);
    }

    public String playerContent(String flag, String id,
                                List<String> vipFlags) throws Exception {
        return "";
    }

    public boolean isVideoFormat(String url) {
        return false;
    }

    public boolean manualVideoCheck() {
        return false;
    }

    public void destroy() {
    }

    public Object[] proxyLocal(Map<String, String> params)
            throws Exception {
        return null;
    }

    public String action(String action) throws Exception {
        return "";
    }

    public String liveContent(String url) throws Exception {
        return "";
    }

    // Host HTTP client some spider shells call (v0.7.23: 嗷呜 Amns
    // shell downloads its real jar through Spider.client()).
    private static okhttp3.OkHttpClient sharedClient;

    public okhttp3.OkHttpClient client() {
        synchronized (Spider.class) {
            if (sharedClient == null)
                sharedClient = new okhttp3.OkHttpClient.Builder()
                        .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
                        .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
                        .writeTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
                        .build();
            return sharedClient;
        }
    }

    public okhttp3.Dns safeDns() {
        return okhttp3.Dns.SYSTEM;
    }
}
