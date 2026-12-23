package com.github.catvod.crawler;

import android.util.Log;

/** Log sink some jar spiders call; host-provided, own implementation. */
public class SpiderDebug {
    public static void log(String msg) {
        Log.i("JarSpider", msg == null ? "" : msg);
    }

    public static void log(Throwable e) {
        Log.i("JarSpider", e == null ? "" : String.valueOf(e));
    }
}
