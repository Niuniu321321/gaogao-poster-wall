package com.niu.posterwall;

import android.app.Activity;
import android.app.UiModeManager;
import android.app.AlertDialog;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.AssetFileDescriptor;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.view.ViewOutlineProvider;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Shader;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaFormat;
import android.net.TrafficStats;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.Base64;
import android.util.LruCache;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.OrientationEventListener;
import android.graphics.SurfaceTexture;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.CancellationSignal;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.HorizontalScrollView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    // ---- Design tokens (v0.2.8 polish): one palette / type scale / radius set ----
    // Colors
    static final int BG = 0xFF0C1016, CARD = 0xFF171F2A, CARD2 = 0xFF1F2A38,
            TXT = 0xFFF4F7FA, SUB = 0xFF9DB0C0, FAINT = 0xFF71859A,
            ACC = 0xFF4DA3FF, ACC_DARK = 0xFF2B6FE0, STAR = 0xFFFF9F43, ACC2 = STAR,
            OK = 0xFF5BD97A, ERR = 0xFFFF8A8A, ERR_BG = 0xCC3A1414, ERR_TXT = 0xFFFFC9C9,
            LINE = 0xFF2C3A4C, FIELD = 0xFF101823, NAV_BG = 0xFF111927, NAV_SEL = 0xFF1D2C42,
            BANNER1 = 0xFF24365A, BANNER2 = 0xFF16263F, BANNER3 = 0xFF0E1B2E, ON_BANNER = 0xFFB9CBE0,
            CARD_LINE = 0xFF26364A, ACC_LINE = 0xFF7DBBFF, NEW_BG = 0xFFE64545,
            DOT_OFF = 0xFF54687C, OVERLAY = 0xB31F2A38, PANEL_BG = 0xE61A2432,
            BADGE_BG = 0xCC0C1016, PLAYER_SUB = 0xFFD8E4EE,
            PRESS = 0xFF2A3A4E, DISABLED_BG = 0xFF141C26, PRIMARY_DISABLED = 0xFF1A2A3D,
            TIP_TXT = 0x669DB0C0;
    // Type scale (sp): page title / secondary title / section / body / small / caption / button
    static final int T_TITLE = 24, T_TITLE2 = 20, T_SECTION = 17, T_BODY = 14,
            T_SMALL = 13, T_CAPTION = 12, T_BTN = 14, T_ICON = 19, T_NAV = 11, T_TIP = 10;
    // Radii (dp): card & panel / button & field & poster / pill
    static final int R_CARD = 16, R_BTN = 12, R_POSTER = 10, R_PILL = 999;
    // Spacing (dp): page margin / card padding / standard button height
    static final int PAGE_PAD = 16, CARD_PAD = 14, BTN_H = 44, BTN_H_PRIMARY = 48, FIELD_H = 46;
    static final String APP_VERSION = "0.7.32";
    // Poster decode widths (v0.7.12 海报清晰度): wall thumbs stay 360,
    // detail hero/card fetch the original art at up to 2048 wide with
    // its own cache key, never the 360/900 downscale (900 + JPEG85
    // recompress looked soft on a 1080p+ phone, user 2026-12-21).
    static final int POSTER_WALL_W = 360;
    static final int POSTER_HERO_W = 2048;
    static final int POSTER_CARD_W = 1080;
    static final String UPDATE_API =
            "https://api.github.com/repos/Niuniu321321/gaogao-poster-wall/releases/latest";
    static final String UPDATE_PAGE =
            "https://github.com/Niuniu321321/gaogao-poster-wall/releases/latest";
    // In-app update state (v0.4.15), kept across settings-page rebuilds.
    boolean updateBusy = false;
    String updateStatus = "";
    Core.ReleaseInfo pendingRelease = null;
    TextView updateStatusTv;
    // v0.7.25 PackageInstaller session install state
    File downloadedApk = null;      // verified package kept for retry
    boolean installInFlight = false;
    boolean awaitingInstallPerm = false; // sent to system settings
    Core.ReleaseInfo permPendingRelease = null;
    long installStartedAt = 0;
    int curTab = 0; // bottom nav: 0首页 1本地 2在线 3收藏 4设置 (v0.7.27)
    int homeScrollY = 0, localScrollY = 0, favScrollY = 0, onlineScrollY = 0;
    int lastChartMode = 0; // 首页上次豆瓣胶囊
    String settingsSection = null; // 设置子目录当前分类
    // 首页内容 (v0.7.27): 0豆瓣 1TMDB 2在线源
    int chartSource() { return prefs == null ? 0 : prefs.getInt("chartSource", 0); }
    int chartKey(int mode) { return chartSource() * 10 + mode; }
    ScrollView onlineSv;
    int homeMode = 0; // 0热播 1片库 2Top250 3榜单 (v0.7.20)
    // Douban charts (v0.7.26): 热播/Top250/榜单 are Douban lists from
    // the user's anonymous douban-api Worker; only 片库 is local.
    final Map<Integer, List<Douban.Entry>> chartEntries = new HashMap<>();
    final Map<String, Douban.Entry> chartByUrl = new HashMap<>();
    final Map<Integer, Long> chartFetchedAt = new HashMap<>();
    final Map<Integer, String> chartError = new HashMap<>();
    int chartLoadingMode = -1, chartToken = 0;
    boolean chartDetailOpen = false; // chart detail w/ aggregate search
    boolean chartFromCache = false;
    String pendingSearchTitle = "";
    boolean catExpanded = false;
    // Online sources (v0.5.0): TVBox type0/1 + user service entry points.
    List<Online.Site> onlineSites = new ArrayList<>();
    List<Online.Parse> onlineParses = new ArrayList<>();
    Online.Site onlineSite;
    String onlineCatId = "", onlineKeyword = "";
    int onlinePage = 1, onlinePageCount = 1;
    List<Online.Cat> onlineCats = new ArrayList<>();
    Runnable onlineReturn; // back target while playing an online episode
    long onlineResumePos = 0; String onlineResumeEp = ""; // continue-play handoff
    ImageView detailHeroBg; // released before playback starts
    ImageView detailHeroCard; // placeholder poster card until hero art lands
    boolean detailHeroBackdrop; // hero bg is backdrop/fanart (sharp, cropped)
    boolean detailHeroPosterCard; // card is the real sharp poster, keep it
    int onlineState = 0; // 0 source list, 1 category, 2 detail
    // v0.7.32 aggregate candidates for one-tap play + auto-switch
    // to the next source when a line dies.
    List<Online.AggHit> aggQueue = new ArrayList<>();
    String aggQueueTitle = "";
    final Object spiderLock = new Object();
    final Object healthLock = new Object();
    int healthFilter = 0; // 0全部 1只看通的 2只看失效
    boolean healthTesting = false;
    String healthSummaryText = "";
    String onlineAutoLoadUrl = ""; // config auto-load attempted (v0.7.29)
    java.util.Map<String, String> onlinePlayHeaders;
    int onlineGen = 0;
    // Online result cache (v0.6.6): memory + disk, short TTL, so going
    // back to a category/detail does not refetch from a slow source.
    final Map<String, Object[]> onlineCache = new HashMap<>(); // key -> {body, atMs}
    long onlineLoadStart = 0;
    TextView onlineLoadTv;
    int srcExpanded = -1; // which source card is expanded (-1 = all folded)
    Map<String, String> srcTestMsg = new HashMap<>();
    Map<String, Integer> srcTestColor = new HashMap<>();
    SharedPreferences prefs;
    List<Core.Item> items = new ArrayList<>();
    List<Core.Item> shown = new ArrayList<>();
    String curCategory = "全部", curQuery = "";
    String filterGenre = "", filterActor = ""; // detail chip filters
    int sortMode = 0; // 0 最近添加 1 片名 2 年份 (persisted)
    boolean demoMode = false, scanning = false;
    String scanStatus = ""; long lastIndexSaveAt = 0;
    ExecutorService pool = Executors.newFixedThreadPool(4);
    ExecutorService indexPool = Executors.newSingleThreadExecutor();
    boolean activityResumed = false;
    // .nfo backfill manager (v0.4.9): bounded, pausable, batch-merged.
    final java.util.ArrayDeque<Core.Item> nfoBackfillQueue = new java.util.ArrayDeque<>();
    final java.util.Set<String> nfoBackfillQueued = new java.util.HashSet<>();
    final List<Core.Item> nfoBatchResults = new ArrayList<>();
    int nfoBackfillTotal = 0, nfoBackfillDone = 0, nfoBackfillFailed = 0;
    int nfoBackfillActive = 0;
    boolean nfoBackfillPaused = false, nfoWorkersStarted = false;
    long nfoBatchSince = 0, nfoNextStartAt = 0, nfoLastUiAt = 0;
    TextView nfoCardTv; Button nfoCardBtn;
    // Failed directories kept for targeted retry (persisted JSON).
    List<Core.FailedDir> failedDirsCache;
    TextView failedCardTv;
    ExecutorService checkpointPool = Executors.newSingleThreadExecutor();
    final Object checkpointFileLock = new Object(), checkpointStateLock = new Object();
    int checkpointGeneration = 0, lastCheckpointWrittenSeq = 0;
    Core.ScanCheckpoint checkpointCache;
    String checkpointInvalidReason = "";
    long checkpointCacheStamp = Long.MIN_VALUE;
    boolean checkpointCacheLoaded = false;
    ScanJob activeScanJob;
    ExecutorService posterPool = Executors.newFixedThreadPool(5); // poster loads: 5-way + start-stagger (115 friendly)
    java.util.Set<String> newUrls = new java.util.HashSet<>(); // last scan's new arrivals
    Handler ui = new Handler(Looper.getMainLooper());
    // Bounded poster memory: the old unbounded map could retain hundreds
    // of 360x540 bitmaps in a 2000-film library and push the process into
    // GC/OOM black-screen territory while scanning.
    final LruCache<String, Bitmap> memCache = new LruCache<String, Bitmap>(
            (int) Math.min(48L * 1024 * 1024,
                    Math.max(16L * 1024 * 1024, Runtime.getRuntime().maxMemory() / 8))) {
        @Override protected int sizeOf(String key, Bitmap value) {
            return value == null ? 1 : Math.max(1, value.getByteCount());
        }
    };
    // Poster pipeline: in-flight dedup (same poster bound by row+grid+detail
    // shares ONE download), failure timestamps (no hammering), a registry of
    // bound poster views for scroll-stop refill + gentle background prefetch.
    static class PosterReq {
        Core.Item item; int maxW; boolean plainFace; String key; int state; // 0 pending 1 loading 2 done 3 failed
        int aspectWidth; // >0: detail poster, resize height to bitmap aspect
        PosterReq(Core.Item i, int w, boolean pf, String k) { item = i; maxW = w; plainFace = pf; key = k; }
    }
    final Map<String, List<ImageView>> posterWaiters = new HashMap<>();
    final Map<String, Long> posterFailAt = new HashMap<>();
    final Map<ImageView, PosterReq> posterViews =
            Collections.synchronizedMap(new java.util.WeakHashMap<>());
    final Map<String, Bitmap> placeholderCache = new HashMap<>();
    long lastPosterNetAt = 0;
    final Runnable refillPosters = this::refillVisiblePosters;
    final Runnable searchRefreshRunnable = () -> { if (homeVisible()) refresh(); };
    void scheduleRefill(long delayMs) {
        ui.removeCallbacks(refillPosters);
        ui.postDelayed(refillPosters, delayMs);
    }
    GridView grid; BaseAdapter adapter; TextView statusTv, countTv, emptyTv;
    // Home first-screen fit (v0.4.1): measured after layout, see fitHomeFirstScreen.
    int gridPosterDeltaPx = 0, hPosterHDp = 114, homeFitToken = 0;
    boolean homeBuilding = false;
    final List<ImageView> homeHPosterIvs = new ArrayList<>();
    View[] homeSpacers; View homeBanner, homeAllHeader;
    TextView homeModeSubTv; String homeModeSubBase = "";
    ScrollView homeSv; LinearLayout homePage;
    // Windowed poster grid (v0.4.8): only GRID_WINDOW cards are bound at
    // a time; spacers above/below preserve the full scroll height.
    int gridWindowStart = 0, gridRowPitchPx = 0;
    View gridTopSpacer, gridBottomSpacer;
    Button scanBtn; // home banner scan/stop toggle
    MediaPlayer player; TextureView surfaceView; Surface playSurface; SurfaceTexture playST;
    Core.Item playing; boolean playerReady = false;
    // Prepare timeout + auto line-switch (v0.7.12): if MediaPlayer
    // never reaches prepared in 15s (or errors before prepared), try
    // the next line of the same film/episode instead of black-screen
    // waiting. Each line is tried at most once per manual play
    // (autoTried), so a dead source can never loop forever.
    static final int PREPARE_TIMEOUT_MS = 15000;
    int playGen = 0; // invalidates stale player callbacks/timeouts
    final java.util.Set<String> autoTried = new java.util.HashSet<>();
    boolean autoChainActive = false; // an auto-switch chain is running
    boolean onlineAutoPending = false; // next playOnline is auto, keep tried
    Online.Site curOnlineSite; Online.Vod curOnlineVod;
    String curOnlineLine = "", curOnlineEp = "";
    int lastRequestedOrient = -1; long lastOrientTapAt = 0, lastRotateTapAt = 0;
    final Core.OrientMachine orient = new Core.OrientMachine();
    OrientationEventListener orientListener;
    boolean inPlayer = false, fillMode = false, wasPlaying = false;
    int videoW = 0, videoH = 0; long lastTapAt = 0;
    View controls; SeekBar seekBar; TextView timeTv; Button playBtn, fillBtn, speedBtn, rotateBtn;
    Button fillTopBtn, nextBtn, volBtn, orientBtn; SeekBar volBar; TextView volPctTv, durTimeTv;
    TextView clockTv, netTv, battTv, subtitleTv, tipTv, cacheTv, codecTv;
    Button lockBtn; boolean controlsLocked = false; String lastCodecBadge = "";
    View bottomBox; Button epBtn, lineBtn;
    List<Core.Cue> cues = new ArrayList<>();
    boolean subtitleOn = true; String subtitleState = "";
    long sleepAtMs = 0; boolean sleepAtEnd = false; long lastRxBytes = -1, lastRxAt = 0, lastStatusAt = 0;
    View discCol, discWrap, discIv, discHole, discGloss, panelView; LinearLayout panelBox;
    String panelTitle = ""; int resolveToken = 0;
    ObjectAnimator discAnim; boolean discPortrait = false, volSeeking = false;
    boolean playbackStarted = false; // disc only during initial waiting
    boolean playErrorShown = false; // error card up: disc stays hidden
    // v0.7.24 black-screen watchdog: prepared+playing but no first
    // frame (HEVC10/DV decode black, surface 0-size, overlay).
    boolean firstFrameSeen = false, blackRecovered = false;
    boolean pendingDowngrade = false, downgradeTried = false;
    long playStartAtMs = 0, playStartPosMs = 0;
    String lastDiag = ""; TextView diagTv;
    AudioManager audioMgr; int prevVol = -1;
    int rotateDeg = 0; // picture rotation 0/90/180/270
    View loadingBox; TextView loadTv; Button retryBtn, externalBtn; ProgressBar loadSpin;
    Map<String, String> badgeByUrl = new HashMap<>(); // merged-card badge per representative
    java.util.Set<String> newGroupUrls = new java.util.HashSet<>(); // rep urls whose group has a new file
    Map<Core.Item, String> resolvedKeys; long resolvedFingerprint;
    Map<String, List<Core.Item>> groupsByKey;
    // Coalesced scan-live UI publication (latest snapshot wins).
    List<Core.Item> pendingLiveSnapshot; String pendingLiveStatus = "";
    long lastLivePublishAt = 0, lastStatusUiAt = 0; String pendingStatusText = "";
    final Runnable livePublishRunnable = () -> {
        List<Core.Item> snap = pendingLiveSnapshot;
        String status = pendingLiveStatus;
        pendingLiveSnapshot = null; pendingLiveStatus = "";
        if (snap != null && scanning && !demoMode) applyLive(snap, status);
    };
    final Runnable statusPublishRunnable = () -> {
        if (scanning && !demoMode && homeVisible() && !pendingStatusText.isEmpty()) {
            lastStatusUiAt = System.currentTimeMillis();
            setStatus(pendingStatusText);
        }
        pendingStatusText = "";
    };
    long lastPosterRefillAt = 0;
    long loadStartedAt = 0, playResumeMs = 0; int bufferPct = -1; boolean bufferingNow = false;
    int speedIdx = 2; boolean longPressSpeed = false;
    boolean skipTempOff = false, outroTriggered = false; // per-playback skip state
    boolean locked = false; long backgroundAt = 0; // privacy lock
    // v0.7.16 entry connectivity probe: pending on cold start / unlock,
    // runs async off the home build, never blocks browsing the index.
    boolean connProbePending = true, connProbing = false;
    int connToken = 0; String connText = ""; int connColor = SUB;
    TextView connBar = null;
    boolean bioPromptActive = false, lockScreenVisible = false;
    android.view.View privacyCover = null; // v0.7.15 background mask
    boolean controlsVisible = true, seeking = false;
    final Core.ControlsMachine ctrl = new Core.ControlsMachine();
    final Runnable tick = new Runnable() {
        public void run() {
            ui.removeCallbacks(this); // singleton: drop any duplicate pending tick
            if (!inPlayer) return;
            updateProgress();
            updateSubtitle();
            checkOutroSkip();
            checkSleep();
            syncDisc();
            // Control-layer timer follows playback state transitions
            // (buffering start/end, pause/resume) even when no button
            // was tapped: resident while not playing, re-armed after.
            refreshControlsTimer();
            if (controlsVisible && System.currentTimeMillis() - lastStatusAt >= 1000)
                updateStatusBar();
            ui.postDelayed(this, 500);
        }
    };
    // Coalesced fitSurface: rotation fires config/size/focus callbacks in a
    // burst; collapse them into one layout pass instead of stacking posts.
    final Runnable fitLater = () -> fitSurface(videoW, videoH);
    void postFit() {
        ui.removeCallbacks(fitLater);
        ui.postDelayed(fitLater, 60);
    }

    // ---- Splash video (v0.4.16): cold start only, tap to skip ----
    boolean splashActive = false;
    // ---- TV mode (v0.4.17): same APK, remote-first on Android TV ----
    Boolean tvModeCache = null;
    String homeFocusUrl = ""; int homeFocusIdx = -1;
    Button moreBtn; TextView playerHint;
    boolean isTv() {
        if (tvModeCache != null) return tvModeCache;
        boolean tv = false;
        try {
            UiModeManager um = (UiModeManager) getSystemService(Context.UI_MODE_SERVICE);
            if (um != null && um.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION)
                tv = true;
        } catch (Exception ignored) {}
        if (!tv) {
            try {
                tv = !getPackageManager().hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
                        && getPackageManager().hasSystemFeature("android.software.leanback");
            } catch (Exception ignored) {}
        }
        tvModeCache = tv;
        return tv;
    }
    int padDp() { return isTv() ? 48 : PAGE_PAD; }
    // Make every clickable view remote-focusable with a clear focus
    // scale; scroll containers themselves never take focus (they would
    // swallow D-pad moves meant for the cards inside).
    void tvify(View v) {
        if (v == null || !isTv()) return;
        if (v instanceof ScrollView || v instanceof HorizontalScrollView)
            v.setFocusable(false);
        else if (v.isClickable() || v instanceof EditText || v instanceof SeekBar
                || v instanceof CheckBox || v instanceof Spinner) {
            v.setFocusable(true);
            v.setFocusableInTouchMode(false);
            if (!(v instanceof EditText) && !(v instanceof SeekBar)
                    && v.getTag(0x7f0a0001) == null) {
                v.setTag(0x7f0a0001, Boolean.TRUE);
                v.setOnFocusChangeListener((view, has) -> {
                    float sc = has ? 1.05f : 1f;
                    view.animate().scaleX(sc).scaleY(sc).setDuration(120).start();
                    if (has) view.bringToFront();
                });
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) tvify(g.getChildAt(i));
        }
    }
    void focusFirst(View root) {
        if (!isTv() || root == null) return;
        root.post(() -> { tvify(root); View f = firstFocusable(root);
            if (f != null) f.requestFocus(); });
    }
    @Override public void setContentView(View view) {
        super.setContentView(view);
        if (isTv() && view != null) view.post(() -> tvify(view));
    }
    View firstFocusable(View v) {
        if (v == null) return null;
        if (v.isFocusable() && v.getVisibility() == View.VISIBLE
                && (v instanceof Button || v instanceof EditText
                || v instanceof CheckBox || v instanceof Spinner)) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View f = firstFocusable(g.getChildAt(i));
                if (f != null) return f;
            }
        }
        return null;
    }
    MediaPlayer splashPlayer;
    final Runnable splashTimeout = this::finishSplash;

    // v0.7.2: uncaught crashes (incl. async callbacks) are written to a
    // private file synchronously, then shown on next launch with copy.
    void installCrashHandler() {
        final Thread.UncaughtExceptionHandler prev =
                Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                java.io.StringWriter sw = new java.io.StringWriter();
                e.printStackTrace(new java.io.PrintWriter(sw));
                java.io.FileOutputStream fos = openFileOutput("crash.txt", MODE_PRIVATE);
                fos.write(("v" + APP_VERSION + " " + new java.util.Date() + "\n"
                        + t.getName() + "\n" + sw).getBytes("UTF-8"));
                fos.flush(); fos.close();
            } catch (Throwable ignored) {}
            if (prev != null) prev.uncaughtException(t, e);
        });
    }
    void showCrashIfAny() {
        try {
            java.io.File f = new java.io.File(getFilesDir(), "crash.txt");
            if (!f.exists() || f.length() == 0) return;
            byte[] buf = new byte[(int) Math.min(f.length(), 65536)];
            java.io.FileInputStream fis = new java.io.FileInputStream(f);
            int n = fis.read(buf); fis.close();
            final String text = new String(buf, 0, Math.max(0, n), "UTF-8");
            f.delete();
            new AlertDialog.Builder(this)
                    .setTitle("上次闪退原因")
                    .setMessage(Core.crashSummary(text))
                    .setPositiveButton("复制全文", (d, w) -> copyText("crash", text))
                    .setNegativeButton("知道了", null)
                    .show();
        } catch (Throwable ignored) {}
    }
    // v0.7.3 breadcrumbs: online play died with no crash file (native
    // kill/OOM), so each step is appended+fsynced synchronously; the
    // surviving last line names where it died. Cleared on prepared /
    // handled error, so a leftover file means it never got that far.
    void crumb(String step) {
        try {
            java.io.FileOutputStream fos = openFileOutput("playlog.txt", MODE_APPEND);
            fos.write((System.currentTimeMillis() + " " + step + "\n").getBytes("UTF-8"));
            fos.flush(); fos.getFD().sync(); fos.close();
        } catch (Throwable ignored) {}
    }
    void clearCrumbs() {
        try { new java.io.File(getFilesDir(), "playlog.txt").delete(); }
        catch (Throwable ignored) {}
    }
    void showPlayLogIfAny() {
        try {
            java.io.File f = new java.io.File(getFilesDir(), "playlog.txt");
            if (!f.exists() || f.length() == 0) return;
            byte[] buf = new byte[(int) Math.min(f.length(), 16384)];
            java.io.FileInputStream fis = new java.io.FileInputStream(f);
            int n = fis.read(buf); fis.close();
            final String text = new String(buf, 0, Math.max(0, n), "UTF-8");
            f.delete();
            new AlertDialog.Builder(this)
                    .setTitle("上次播放在这一步中断")
                    .setMessage(Core.lastCrumb(text) + "\n\n" + text)
                    .setPositiveButton("复制全文", (d, w) -> copyText("playlog", text))
                    .setNegativeButton("知道了", null)
                    .show();
        } catch (Throwable ignored) {}
    }
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        installCrashHandler();
        prefs = getSharedPreferences("cfg", MODE_PRIVATE);
        InstallReceiver.listener = (status, msg, confirm) -> ui.post(() -> {
            if (Core.installStatusAction(status) != 0) installInFlight = false;
            setUpdateStatus(Core.installStatusText(status, msg), true);
            // Launch the system confirm sheet from the foreground
            // activity; receiver-background launches get blocked.
            Intent c = confirm != null ? confirm : InstallReceiver.pendingConfirm;
            if (status == -1 && c != null) {
                InstallReceiver.pendingConfirm = null;
                try {
                    c.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(c);
                } catch (Exception e) {
                    setUpdateStatus("系统确认弹窗拉起失败（"
                            + e.getClass().getSimpleName() + "："
                            + e.getMessage() + "），点重试安装。", true);
                }
            }
        });
        loadPluginState(); // v0.7.21 runtime plugin on/off
        applySecureFlag(); // v0.7.15 before any content shows
        if (isTv()) setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        sortMode = prefs.getInt("sortMode", 0);
        // v0.7.32: home opens on the last chart picked (default 热播).
        lastChartMode = Douban.normalizeChartMode(prefs.getInt("chartMode", 0));
        homeMode = lastChartMode;
        newUrls = new java.util.HashSet<>(prefs.getStringSet("newUrls", new java.util.HashSet<>()));
        // Splash first (cold start only: onResume never replays it);
        // the privacy lock still gates everything after it.
        if (prefs.getBoolean("splashOn", true)) showSplash();
        else startMain();
    }
    void startMain() {
        loadIndex();
        if (ScanService.running) { scanning = true; scanStatus = ScanService.statusText; }
        if (pinEnabled()) { locked = true; showLockScreen(); }
        else showHome();
        ui.postDelayed(() -> { showCrashIfAny(); showPlayLogIfAny(); }, 900);
        // Resume unfinished .nfo backfill (process killed / updated):
        // unchecked items are re-derived from the index, paced gently.
        ui.postDelayed(() -> {
            if (!demoMode && !scanning) enqueueNfoBackfill(uncheckedNfoItems());
        }, 3000);
    }
    void showSplash() {
        splashActive = true;
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF120D08); // warm dark, blends with video edges
        TextureView tv = new TextureView(this);
        int sw = getResources().getDisplayMetrics().widthPixels;
        int sh = getResources().getDisplayMetrics().heightPixels;
        // Fit 720x960 (3:4) inside the screen, never stretch.
        int vw = sw, vh = sw * 4 / 3;
        if (vh > sh) { vh = sh; vw = sh * 3 / 4; }
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(vw, vh);
        lp.gravity = Gravity.CENTER;
        root.addView(tv, lp);
        TextView hint = tv(isTv() ? "按确定或返回跳过" : "点按跳过", T_CAPTION, 0x99FFFFFF);
        FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(-2, -2);
        hp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        hp.bottomMargin = dp(28);
        root.addView(hint, hp);
        root.setOnClickListener(v -> finishSplash());
        if (isTv()) { root.setFocusable(true); root.requestFocus(); }
        setContentView(root);
        // Hard cap: whatever happens, home/lock shows within ~4.5s.
        ui.postDelayed(splashTimeout, 4500);
        tv.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
                if (!splashActive) return;
                try {
                    splashPlayer = new MediaPlayer();
                    splashPlayer.setSurface(new Surface(st));
                    AssetFileDescriptor afd = getAssets().openFd("splash.mp4");
                    splashPlayer.setDataSource(afd.getFileDescriptor(),
                            afd.getStartOffset(), afd.getLength());
                    afd.close();
                    splashPlayer.setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                            .build());
                    splashPlayer.setOnPreparedListener(mp -> {
                        if (splashActive) { try { mp.start(); } catch (Exception e) { finishSplash(); } }
                    });
                    splashPlayer.setOnCompletionListener(mp -> finishSplash());
                    splashPlayer.setOnErrorListener((mp, what, extra) -> {
                        finishSplash();
                        return true;
                    });
                    splashPlayer.prepareAsync();
                } catch (Exception e) {
                    finishSplash();
                }
            }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) {}
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
                if (splashPlayer != null) {
                    try { splashPlayer.setSurface(null); } catch (Exception ignored) {}
                }
                return true;
            }
            @Override public void onSurfaceTextureUpdated(SurfaceTexture st) {}
        });
    }
    void finishSplash() {
        if (!splashActive) return;
        splashActive = false;
        ui.removeCallbacks(splashTimeout);
        if (splashPlayer != null) {
            try { splashPlayer.stop(); } catch (Exception ignored) {}
            try { splashPlayer.release(); } catch (Exception ignored) {}
            splashPlayer = null;
        }
        startMain();
    }
    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        if (inPlayer) {
            // Only re-hide bars + relayout. Do NOT re-request orientation
            // here: config change -> enterFullscreen -> applyOrient ->
            // setRequestedOrientation(SENSOR_*) could flip-flop against
            // the physical grip and look like a freeze on rotation.
            hideSystemBars();
            boolean port = c.orientation == Configuration.ORIENTATION_PORTRAIT;
            applyPlayerRow(port);
            syncOrientUi();
            // Re-assert the layer after rotation relayout: top/bottom
            // boxes re-pin to the new edges, visibility per machine.
            applyControlsVisibility();
            refreshControlsTimer();
            if (port == orient.portrait)
                ui.removeCallbacksAndMessages("orientwatch");
            postFit();
        }
    }
    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && inPlayer) hideSystemBars();
    }
    boolean actualPortrait() {
        return getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_PORTRAIT;
    }
    void syncOrientUi() {
        if (rotateBtn != null) {
            rotateBtn.setText(rotateDeg == 0 ? "⟳旋转" : "⟳" + rotateDeg + "°");
            rotateBtn.setTextSize(T_SMALL);
            rotateBtn.setEnabled(true);
        }
        if (orientBtn != null) {
            orientBtn.setText(orient.label());
            orientBtn.setEnabled(true);
        }
    }
    void applyOrient() { applyOrient(false); }
    void applyOrient(boolean force) {
        // Fixed orientation, NOT sensor: with SENSOR_LANDSCAPE while the
        // phone is still gripped portrait, the system can bounce between
        // landscape/reverse-landscape and look like a freeze. Physical
        // rotation is handled by the OrientMachine grip follower, which
        // only issues a fixed request after a sustained, armed flip.
        // v0.4.13: never dedupe a manual tap away, and never dedupe
        // while the real screen disagrees with the target -- that is
        // how "竖屏想返回横屏" silently did nothing when an earlier
        // request had been ignored/delayed by the system.
        int want = orient.portrait
                ? ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                : ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE;
        if (force || want != lastRequestedOrient
                || actualPortrait() != orient.portrait) {
            lastRequestedOrient = want;
            setRequestedOrientation(want);
        }
        syncOrientUi();
        // Watchdog: if the screen still has not turned after 800ms,
        // force the request once more (bypassing any dedupe).
        ui.removeCallbacksAndMessages("orientwatch");
        if (inPlayer && actualPortrait() != orient.portrait) {
            ui.postDelayed(() -> {
                if (inPlayer && orient.retryDue(actualPortrait(),
                        System.currentTimeMillis())) {
                    lastRequestedOrient = orient.portrait
                            ? ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                            : ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE;
                    setRequestedOrientation(lastRequestedOrient);
                    syncOrientUi();
                    postFit();
                }
            }, "orientwatch", 800);
        }
        postFit();
    }
    // Light debounce only (350ms, per-button): the old 600ms shared
    // lock also DISABLED both buttons, so a normal tap right after a
    // rotate tap -- or while the re-enable callback had been removed
    // -- looked like the 横屏 button was dead. Buttons are never
    // disabled now; syncOrientUi() re-enables defensively.
    boolean orientTapAllowed() {
        long now = System.currentTimeMillis();
        if (now - lastOrientTapAt < 350) return false;
        lastOrientTapAt = now;
        return true;
    }
    boolean rotateTapAllowed() {
        long now = System.currentTimeMillis();
        if (now - lastRotateTapAt < 350) return false;
        lastRotateTapAt = now;
        return true;
    }
    // Auto: portrait video -> portrait, landscape video -> landscape,
    // until any manual tap (machine enforces manual-wins).
    void autoOrient(int w, int h) {
        if (w <= 0 || h <= 0) return;
        boolean swap = rotateDeg % 180 != 0;
        boolean want = swap ? w > h : h > w;
        if (orient.auto(want, System.currentTimeMillis())) applyOrient(true);
        else if (actualPortrait() != orient.portrait && !orient.manualScreen)
            applyOrient(true);
    }
    // Grip follower: turning the phone back the other way returns the
    // screen too (armed + sustained logic lives in OrientMachine).
    void startOrientListener() {
        if (orientListener == null) {
            orientListener = new OrientationEventListener(this) {
                @Override public void onOrientationChanged(int angle) {
                    if (!inPlayer) return;
                    // Online playback: video aspect owns orientation
                    // until the user taps the toggle; grip must not
                    // flip a landscape film back to cropped portrait.
                    if (playing != null && playing.srcId != null
                            && playing.srcId.startsWith("online")
                            && !orient.manualScreen) return;
                    Boolean follow = orient.onPhysical(
                            Core.physicalPortrait(angle), actualPortrait(),
                            System.currentTimeMillis());
                    if (follow != null) applyOrient(true);
                }
            };
        }
        if (orientListener.canDetectOrientation()) orientListener.enable();
    }
    void stopOrientListener() {
        if (orientListener != null) orientListener.disable();
    }
    void enterFullscreen() {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }
        hideSystemBars();
    }
    void hideSystemBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                c.hide(WindowInsets.Type.systemBars());
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
    }
    void exitFullscreen() {
        inPlayer = false;
        lastRequestedOrient = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT;
            getWindow().setAttributes(lp);
        }
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) c.show(WindowInsets.Type.systemBars());
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
        }
    }
    @Override protected void onResume() {
        super.onResume();
        activityResumed = true;
        hidePrivacyCover();
        // v0.7.14: exit and come back = lock again right away
        // (user asked 退出进入后输密码或者指纹). The biometric
        // prompt itself pauses us, so never relock off its return.
        if (bioPromptActive) { backgroundAt = 0; return; }
        if (pinEnabled() && !locked
                && Core.shouldRelock(backgroundAt, bioPromptActive)) {
            locked = true;
            backgroundAt = 0;
            showLockScreen();
            return;
        }
        if (locked && lockScreenVisible && backgroundAt > 0) {
            backgroundAt = 0;
            ui.postDelayed(() -> promptFingerprint(), 350);
            return;
        }
        backgroundAt = 0;
        maybeResumePendingInstall();
        echoInstallResult();
        if (inPlayer) {
            startOrientListener();
            if (actualPortrait() != orient.portrait) applyOrient(true);
            else syncOrientUi();
        }
        // Scan may have finished in the background while this activity was
        // paused/recreated: pick up the saved index + summary.
        if (!ScanService.running && scanning) {
            scanning = false;
            loadIndex();
            if (homeVisible()) showHome(curTab == 3 ? 1 : 0);
        } else if (ScanService.running) {
            scanning = true;
            if (!ScanService.statusText.isEmpty()) scanStatus = ScanService.statusText;
            if (homeVisible() && !scanStatus.isEmpty()) setStatus(scanStatus);
            updateScanBtn();
        }
    }
    @Override protected void onDestroy() {
        ui.removeCallbacks(splashTimeout);
        if (splashPlayer != null) {
            try { splashPlayer.release(); } catch (Exception ignored) {}
            splashPlayer = null;
        }
        splashActive = false;
        super.onDestroy();
    }
    @Override protected void onPause() { super.onPause(); activityResumed = false;
        // Backgrounded mid-splash: skip it, never replay on return.
        if (splashActive) finishSplash();
        savePos();
        stopOrientListener();
        backgroundAt = System.currentTimeMillis();
        // v0.7.15: mask content before recents snapshot; FLAG_SECURE
        // (applySecureFlag) is the hard guarantee, cover is the visible
        // fallback on OEM switchers that still draw the window.
        if (!bioPromptActive) showPrivacyCover();
        try { if (player != null && playerReady && player.isPlaying()) player.pause(); } catch (Exception ignored) {}
        if (inPlayer) { updatePlayUi(); setControlsVisible(true); } }

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }
    int navBarH() {
        int id = getResources().getIdentifier("navigation_bar_height", "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : 0;
    }
    int statusBarH() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : dp(24);
    }
    GradientDrawable strokeBg(int color, int stroke, int radiusDp) {
        GradientDrawable g = roundBg(color, radiusDp);
        g.setStroke(dp(1), stroke); return g;
    }
    GradientDrawable focusBg(int color, int radiusDp) {
        GradientDrawable g = roundBg(color, radiusDp);
        g.setStroke(dp(3), ACC); return g;
    }
    TextView label(String s) {
        TextView t = tv(s, T_CAPTION, SUB);
        t.setPadding(dp(2), dp(12), dp(2), dp(6));
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return t;
    }
    TextView tv(String s, int sp, int color) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(isTv() ? sp * 1.25f : sp); t.setTextColor(color); return t;
    }
    GradientDrawable roundBg(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color); g.setCornerRadius(dp(radiusDp)); return g;
    }
    GradientDrawable gradBg(int c1, int c2, int radiusDp) {
        GradientDrawable g = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{c1, c2});
        g.setCornerRadius(dp(radiusDp)); return g;
    }
    GradientDrawable gradBg3(int c1, int c2, int c3, int radiusDp) {
        GradientDrawable g = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{c1, c2, c3});
        g.setCornerRadius(dp(radiusDp)); return g;
    }
    GradientDrawable strokeGradBg(int c1, int c2, int stroke, int radiusDp) {
        GradientDrawable g = gradBg(c1, c2, radiusDp);
        g.setStroke(dp(1), stroke); return g;
    }
    // Stroke + pressed/disabled states (cards, chips, secondary buttons).
    android.graphics.drawable.StateListDrawable strokeStateBg(
            int normal, int pressed, int stroke, int radiusDp) {
        android.graphics.drawable.StateListDrawable st =
                new android.graphics.drawable.StateListDrawable();
        st.addState(new int[]{-android.R.attr.state_enabled},
                strokeBg(DISABLED_BG, LINE, radiusDp));
        st.addState(new int[]{android.R.attr.state_focused}, focusBg(pressed, radiusDp));
        st.addState(new int[]{android.R.attr.state_pressed},
                strokeBg(pressed, stroke, radiusDp));
        st.addState(new int[]{}, strokeBg(normal, stroke, radiusDp));
        return st;
    }
    // Gradient + stroke + pressed/disabled states (primary buttons, selected chips).
    android.graphics.drawable.StateListDrawable gradStateBg(
            int c1, int c2, int pressed, int stroke, int radiusDp) {
        android.graphics.drawable.StateListDrawable st =
                new android.graphics.drawable.StateListDrawable();
        st.addState(new int[]{-android.R.attr.state_enabled},
                roundBg(PRIMARY_DISABLED, radiusDp));
        st.addState(new int[]{android.R.attr.state_focused}, focusBg(ACC_DARK, radiusDp));
        st.addState(new int[]{android.R.attr.state_pressed},
                strokeGradBg(pressed, pressed, stroke, radiusDp));
        st.addState(new int[]{}, strokeGradBg(c1, c2, stroke, radiusDp));
        return st;
    }
    // Background with pressed + disabled states, same radius everywhere.
    android.graphics.drawable.StateListDrawable stateBg(int normal, int pressed, int radiusDp) {
        android.graphics.drawable.StateListDrawable st =
                new android.graphics.drawable.StateListDrawable();
        st.addState(new int[]{-android.R.attr.state_enabled},
                roundBg(DISABLED_BG, radiusDp));
        st.addState(new int[]{android.R.attr.state_focused}, focusBg(pressed, radiusDp));
        st.addState(new int[]{android.R.attr.state_pressed}, roundBg(pressed, radiusDp));
        st.addState(new int[]{}, roundBg(normal, radiusDp));
        return st;
    }
    android.content.res.ColorStateList btnTextColors(int normal) {
        return new android.content.res.ColorStateList(
                new int[][]{{-android.R.attr.state_enabled}, {}},
                new int[]{FAINT, normal});
    }
    Button btn(String s) {
        Button b = new Button(this); b.setText(s);
        b.setTextColor(btnTextColors(TXT)); b.setTextSize(T_BTN);
        b.setBackground(strokeStateBg(CARD2, PRESS, CARD_LINE, R_BTN)); b.setAllCaps(false);
        b.setSingleLine(true);
        b.setEllipsize(android.text.TextUtils.TruncateAt.END);
        b.setMinWidth(0); b.setMinimumWidth(0); b.setMinHeight(0); b.setMinimumHeight(0);
        b.setPadding(dp(12), dp(4), dp(12), dp(4));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(BTN_H));
        lp.setMargins(dp(3), dp(3), dp(3), dp(3)); b.setLayoutParams(lp);
        return b;
    }
    Button btnPrimary(String s) {
        Button b = btn(s);
        b.setBackground(gradStateBg(ACC, ACC_DARK, ACC_DARK, ACC_LINE, R_BTN));
        b.setElevation(dp(3));
        b.setTextColor(btnTextColors(Color.WHITE)); b.setTextSize(15);
        b.getPaint().setFakeBoldText(true); return b;
    }
    LinearLayout cardBox() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(strokeBg(CARD, CARD_LINE, R_CARD));
        l.setElevation(dp(2));
        l.setPadding(dp(CARD_PAD), dp(CARD_PAD), dp(CARD_PAD), dp(CARD_PAD));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(6), 0, dp(6)); l.setLayoutParams(lp);
        return l;
    }
    TextView sectionTitle(String s) {
        TextView t = tv(s, T_SECTION, TXT); t.getPaint().setFakeBoldText(true);
        t.setPadding(dp(2), dp(8), 0, dp(4)); return t;
    }
    // Section header: icon+title left, count small right, uniform spacing.
    View sectionHeader(String s, int count) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(6), dp(2), dp(2));
        TextView t = tv(s, T_SECTION, TXT);
        t.getPaint().setFakeBoldText(true);
        t.setLetterSpacing(0.02f);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        if (count >= 0) {
            TextView n = tv(count + " 部", T_CAPTION, FAINT);
            n.setSingleLine(true);
            row.setTag(n); // refresh() updates the live count here
            row.addView(n);
        }
        return row;
    }
    TextView chip(String s, boolean selected) {
        TextView t = tv(s, T_BODY, selected ? Color.WHITE : SUB);
        if (selected) t.getPaint().setFakeBoldText(true);
        // Trailing count ("电影 128") smaller + fainter than the label.
        java.util.regex.Matcher cm =
                java.util.regex.Pattern.compile("^(.*) (\\d+)$").matcher(s);
        if (cm.matches()) {
            android.text.SpannableString ss = new android.text.SpannableString(s);
            int from = cm.start(2) - 1;
            ss.setSpan(new android.text.style.RelativeSizeSpan(0.82f),
                    from, s.length(), android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            ss.setSpan(new android.text.style.ForegroundColorSpan(
                    selected ? 0xCCFFFFFF : FAINT),
                    from, s.length(), android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            t.setText(ss);
        }
        t.setBackground(selected
                ? gradStateBg(ACC, ACC_DARK, ACC_DARK, ACC_LINE, R_PILL)
                : strokeStateBg(CARD, CARD2, CARD_LINE, R_PILL));
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setMaxWidth(dp(220));
        t.setPadding(dp(14), dp(5), dp(14), dp(5));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(0, dp(1), dp(8), dp(1)); t.setLayoutParams(lp);
        return t;
    }
    void roundClip(View v, int radiusDp) {
        v.setClipToOutline(true);
        v.setOutlineProvider(new ViewOutlineProvider() {
            public void getOutline(View view, Outline o) {
                o.setRoundRect(0, 0, view.getWidth(), view.getHeight(),
                    Core.clampOutlineRadius(dp(radiusDp), view.getHeight()));
            }
        });
    }
    void saveScrollState() {
        try {
            if (homeSv != null && homeVisible()) {
                if (curTab == 3) favScrollY = homeSv.getScrollY();
                else if (curTab == 0) homeScrollY = homeSv.getScrollY();
                else if (curTab == 1) localScrollY = homeSv.getScrollY();
            }
            if (onlineSv != null && onlineSv.isAttachedToWindow())
                onlineScrollY = onlineSv.getScrollY();
        } catch (Exception ignored) {}
    }
    // Bottom tab bar (v0.7.27): 首页 / 本地 / 在线 / 收藏 / 设置
    View bottomNav(int active) {
        curTab = active;
        String[] icons = {"⌂", "▦", "◎", "★", "⚙"};
        String[] names = {"首页", "本地", "在线", "收藏", "设置"};
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setBackgroundColor(NAV_BG);
        View divider = new View(this);
        divider.setBackgroundColor(CARD_LINE);
        wrap.addView(divider, new LinearLayout.LayoutParams(-1, Math.max(1, dp(1) / 2)));
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackground(strokeBg(NAV_BG, CARD_LINE, 28));
        bar.setElevation(dp(6));
        bar.setPadding(dp(8), dp(6), dp(8), dp(6));
        for (int i = 0; i < 5; i++) {
            LinearLayout tab = new LinearLayout(this);
            tab.setOrientation(LinearLayout.VERTICAL);
            tab.setGravity(Gravity.CENTER);
            boolean sel = i == active;
            tab.setBackground(sel ? strokeBg(NAV_SEL, CARD_LINE, R_PILL)
                    : stateBg(0x00000000, CARD, R_PILL));
            TextView ic = tv(icons[i], T_ICON, sel ? ACC : SUB); ic.setGravity(Gravity.CENTER);
            TextView nm = tv(names[i], T_NAV, sel ? TXT : SUB); nm.setGravity(Gravity.CENTER);
            if (sel) nm.getPaint().setFakeBoldText(true);
            tab.addView(ic); tab.addView(nm);
            tab.setPadding(0, dp(4), 0, dp(4));
            final int idx = i;
            tab.setFocusable(true);
            tab.setContentDescription(names[i]);
            tab.setOnClickListener(v -> {
                saveScrollState();
                if (idx == active && !chartDetailOpen) return;
                if (chartDetailOpen) { chartDetailOpen = false; onlineGen++; }
                if (idx == 0) { if (curCategory.equals("收藏")) curCategory = "全部"; homeMode = lastChartMode; if (chartSource() == 2 && openHomeSite()) return; showHome(0); }
                else if (idx == 1) { if (curCategory.equals("收藏")) curCategory = "全部"; homeMode = 1; showHome(0); }
                else if (idx == 2) showOnline();
                else if (idx == 3) { curCategory = "收藏"; showHome(1); }
                else showSettingsPage();
            });
            LinearLayout.LayoutParams tabLp = new LinearLayout.LayoutParams(0, -2, 1);
            tabLp.setMargins(dp(3), 0, dp(3), 0);
            bar.addView(tab, tabLp);
        }
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(-1, -2);
        barLp.setMargins(dp(14), dp(6), dp(14), dp(8) + navBarH());
        wrap.addView(bar, barLp);
        return wrap;
    }
    // Wrap a scrolling page with the bottom nav pinned below it.
    View withNav(View content, int active) {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(bottomNav(active));
        return root;
    }
    EditText field(String hint, String val, boolean pwd) {
        EditText e = new EditText(this); e.setHint(hint); e.setText(val);
        e.setTextColor(TXT); e.setHintTextColor(FAINT);
        e.setBackground(strokeBg(FIELD, LINE, R_BTN)); e.setTextSize(T_BODY);
        e.setPadding(dp(12), dp(8), dp(12), dp(8)); e.setSingleLine(true);
        if (pwd) e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(FIELD_H));
        lp.setMargins(0, 0, 0, 0); e.setLayoutParams(lp);
        return e;
    }
    LinearLayout col() {
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL);
        l.setBackgroundColor(BG);
        l.setPadding(dp(padDp()), dp(isTv() ? 27 : 8), dp(padDp()), dp(isTv() ? 27 : 24)); return l;
    }


    // Status line takes no space while empty (it used to leave a blank
    // line between the banner and the search row).
    void setStatus(String t) {
        if (statusTv == null) return;
        statusTv.setText(t == null ? "" : t);
        statusTv.setVisibility(t == null || t.isEmpty() ? View.GONE : View.VISIBLE);
    }
    boolean isFav(Core.Item it) { return prefs.getBoolean("fav_" + md5(it.videoUrl), false); }
    void toggleFav(Core.Item it) {
        boolean now = !isFav(it);
        prefs.edit().putBoolean("fav_" + md5(it.videoUrl), now).apply();
        toast(now ? "已收藏 ★" : "已取消收藏");
    }
    boolean isWatched(Core.Item it) {
        if (it.demo) return false;
        if (prefs.getBoolean("watched_" + md5(it.videoUrl), false)) return true;
        long pos = prefs.getLong("pos_" + md5(it.videoUrl), 0);
        long dur = prefs.getLong("dur_" + md5(it.videoUrl), 0);
        return dur > 0 && pos * 100 >= dur * 95;
    }
    boolean hasWatchRecord(Core.Item it) {
        String h = md5(it.videoUrl);
        return prefs.getLong("pos_" + h, 0) > 0
                || prefs.getBoolean("watched_" + h, false);
    }
    void deleteWatchRecords(List<Core.Item> list) {
        SharedPreferences.Editor ed = prefs.edit();
        for (Core.Item it : list) {
            String h = md5(it.videoUrl);
            ed.remove("pos_" + h).remove("time_" + h)
                    .remove("dur_" + h).remove("watched_" + h);
        }
        ed.apply();
    }
    int watchRecordTotal() {
        return Core.watchRecordCount(prefs.getAll().keySet());
    }
    TextView watchedBadge() {
        TextView b = tv("已看", T_CAPTION, Color.WHITE);
        b.setBackground(roundBg(0xB3000000, R_PILL));
        b.setPadding(dp(6), dp(1), dp(6), dp(1));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2,
                Gravity.BOTTOM | Gravity.END);
        lp.setMargins(0, 0, dp(6), dp(6));
        b.setLayoutParams(lp);
        return b;
    }
    java.util.Set<String> disabledCache; String disabledCacheKey = null;
    int sourceCount() {
        String key = prefs.getString("sources", "");
        if (disabledCache != null && key.equals(disabledCacheKey)
                && cachedSourceCount >= 0) return cachedSourceCount;
        cachedSourceCount = loadSources().size();
        return cachedSourceCount;
    }
    int cachedSourceCount = -1;
    java.util.Set<String> disabledSrcIds() {
        // Cached: groupOf() runs per card, and loadSources() re-parses the
        // prefs JSON every call -- thousands of times on a big library.
        String key = prefs.getString("sources", "");
        if (disabledCache != null && key.equals(disabledCacheKey)) return disabledCache;
        java.util.Set<String> out = new java.util.HashSet<>();
        for (Source src : loadSources()) if (!src.enabled) out.add(src.id);
        disabledCache = out; disabledCacheKey = key;
        return out;
    }
    boolean visibleItem(Core.Item it, java.util.Set<String> disabled) {
        return it.demo || !disabled.contains(it.srcId);
    }

    // ---- Series / duplicate display grouping ----
    // Context-aware keys over the whole library (Core.resolveGroupKeys):
    // a show whose files were only partly recognised as episodes still
    // yields ONE card. Cached by a cheap fingerprint of grouping fields.
    Map<Core.Item, String> resolvedKeysFor(List<Core.Item> extra) {
        List<Core.Item> all = new ArrayList<>(items);
        if (extra != null && !extra.isEmpty()) {
            java.util.Set<Core.Item> seen = Collections.newSetFromMap(
                    new java.util.IdentityHashMap<>());
            seen.addAll(items);
            for (Core.Item x : extra) if (seen.add(x)) all.add(x);
        }
        long fp = all.size();
        for (Core.Item x : all) {
            fp = fp * 31 + x.title.hashCode();
            fp = fp * 31 + x.year.hashCode();
            fp = fp * 31 + x.fileName.hashCode();
            fp = fp * 31 + x.srcId.hashCode();
            fp = fp * 31 + x.category.hashCode();
            fp = fp * 31 + x.videoUrl.hashCode();
        }
        if (resolvedKeys != null && fp == resolvedFingerprint
                && resolvedKeys.size() == all.size()) return resolvedKeys;
        resolvedKeys = Core.resolveGroupKeys(all);
        resolvedFingerprint = fp;
        groupsByKey = new HashMap<>();
        for (Core.Item x : all) {
            String k = resolvedKeys.get(x);
            if (k == null) k = Core.groupKey(x);
            List<Core.Item> grp = groupsByKey.get(k);
            if (grp == null) { grp = new ArrayList<>(); groupsByKey.put(k, grp); }
            grp.add(x);
        }
        return resolvedKeys;
    }
    String gkey(Core.Item it) {
        String k = resolvedKeysFor(java.util.Collections.singletonList(it)).get(it);
        return k == null ? Core.groupKey(it) : k;
    }
    List<Core.Item> groupOf(Core.Item it) {
        Map<Core.Item, String> keys = resolvedKeysFor(java.util.Collections.singletonList(it));
        String key = keys.get(it);
        if (key == null) key = Core.groupKey(it);
        java.util.Set<String> disabled = disabledSrcIds();
        List<Core.Item> grp = groupsByKey == null ? null : groupsByKey.get(key);
        List<Core.Item> out = new ArrayList<>();
        if (grp != null) for (Core.Item x : grp)
            if (visibleItem(x, disabled) || x == it) out.add(x);
        if (!out.contains(it)) out.add(it);
        return out;
    }
    boolean isSeriesGroup(List<Core.Item> grp) {
        if (grp.size() < 2) return false;
        java.util.Set<String> eps = new java.util.HashSet<>();
        for (Core.Item x : grp) {
            int[] e = Core.episodeOfAny(x);
            if (e != null) eps.add(e[0] + "x" + e[1]);
        }
        return eps.size() > 1;
    }
    // One representative per distinct episode (prefer playable, then larger file).
    List<Core.Item> distinctEpisodes(List<Core.Item> grp) {
        Map<String, Core.Item> byEp = new java.util.TreeMap<>();
        for (Core.Item x : grp) {
            int[] e = Core.episodeOfAny(x);
            if (e == null) continue;
            String k = String.format("%02dx%03d", e[0], e[1]);
            Core.Item cur = byEp.get(k);
            if (cur == null || betterFile(x, cur)) byEp.put(k, x);
        }
        return new ArrayList<>(byEp.values());
    }
    boolean betterFile(Core.Item a, Core.Item b) {
        boolean ai = Core.isIso(a.fileName), bi = Core.isIso(b.fileName);
        if (ai != bi) return bi; // non-ISO wins
        boolean ap = !a.posterUrl.isEmpty(), bp = !b.posterUrl.isEmpty();
        if (ap != bp) return ap;
        return a.size > b.size;
    }
    String groupBadge(List<Core.Item> grp) {
        if (isSeriesGroup(grp)) return "共" + distinctEpisodes(grp).size() + "集";
        if (grp.size() > 1) return grp.size() + "个线路";
        return "";
    }
    // Collapse series episodes / duplicate movies to one card each, keeping
    // list order. Representative: continue mode = latest-watched episode,
    // else first in list unless a later file is clearly better (playable).
    List<Core.Item> collapse(List<Core.Item> list, boolean continueMode) {
        List<Core.Item> out = new ArrayList<>();
        Map<String, Integer> pos = new HashMap<>();
        Map<Core.Item, String> keys = resolvedKeysFor(list);
        for (Core.Item it : list) {
            String key = keys.get(it);
            if (key == null) key = Core.groupKey(it);
            Integer i = pos.get(key);
            if (i == null) { pos.put(key, out.size()); out.add(it); }
            else {
                Core.Item cur = out.get(i);
                boolean swap;
                if (continueMode) {
                    long ta = prefs.getLong("time_" + md5(it.videoUrl), 0);
                    long tc = prefs.getLong("time_" + md5(cur.videoUrl), 0);
                    swap = ta > tc;
                } else swap = Core.isIso(cur.fileName) && !Core.isIso(it.fileName);
                if (swap) out.set(i, it);
            }
        }
        java.util.Set<String> disabled = disabledSrcIds();
        for (int oi = 0; oi < out.size(); oi++) {
            Core.Item rep = out.get(oi);
            // Badge from the full group, via the once-built group cache.
            // (groupOf(rep) here re-fingerprinted the whole library per
            // card -- quadratic on a 2000-film library.)
            String rk = keys.get(rep);
            List<Core.Item> raw = groupsByKey == null ? null : groupsByKey.get(rk);
            List<Core.Item> grp = new ArrayList<>();
            if (raw != null) for (Core.Item x : raw)
                if (visibleItem(x, disabled) || x == rep) grp.add(x);
            if (!grp.contains(rep)) grp.add(rep);
            // Card shows the remembered / best version of a film
            // (v0.7.17); series cards keep their episode logic.
            if (!continueMode && grp.size() > 1 && !isSeriesGroup(grp)) {
                Core.Item pref = preferredVersion(grp, rep, rk);
                if (pref != rep) { out.set(oi, pref); rep = pref; }
            }
            String b = groupBadge(grp);
            if (!b.isEmpty()) badgeByUrl.put(rep.videoUrl, b);
            else badgeByUrl.remove(rep.videoUrl);
            boolean anyNew = false;
            for (Core.Item x : grp) if (isNew(x)) { anyNew = true; break; }
            if (anyNew) newGroupUrls.add(rep.videoUrl);
            else newGroupUrls.remove(rep.videoUrl);
        }
        return out;
    }
    TextView countBadge(String text) {
        TextView b = tv(text, T_CAPTION, Color.WHITE);
        b.getPaint().setFakeBoldText(true);
        b.setTextSize(11);
        b.setBackground(roundBg(0xCC1D4E89, R_PILL));
        b.setPadding(dp(7), dp(2), dp(7), dp(2));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2,
                Gravity.BOTTOM | Gravity.START);
        lp.setMargins(dp(6), 0, 0, dp(6));
        b.setLayoutParams(lp);
        return b;
    }
    // Quality corner badges (v0.7.17, learned from VisionMPV): 4K /
    // 杜比视界 / HDR from the file name, stacked top-left so NEW +
    // favourite (top-right), count (bottom-left) and 已看
    // (bottom-right) keep their corners. Max 2 shown on a card.
    LinearLayout qualityBadges(Core.Item it) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2,
                Gravity.TOP | Gravity.START);
        lp.setMargins(dp(6), dp(6), 0, 0);
        box.setLayoutParams(lp);
        fillQualityBadges(box, it);
        return box;
    }
    void fillQualityBadges(LinearLayout box, Core.Item it) {
        box.removeAllViews();
        List<String> badges = Core.qualityBadges(it.fileName);
        int shown = 0;
        for (String s : badges) {
            if (shown >= 2) break;
            TextView b = tv(s, T_CAPTION, s.equals("4K") ? 0xFFFFC24B : Color.WHITE);
            b.getPaint().setFakeBoldText(true);
            b.setTextSize(9);
            b.setIncludeFontPadding(false);
            b.setBackground(roundBg(0xCC000000, 4));
            b.setPadding(dp(5), dp(2), dp(5), dp(2));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-2, -2);
            if (shown > 0) blp.setMargins(0, dp(3), 0, 0);
            box.addView(b, blp);
            shown++;
        }
        box.setVisibility(shown == 0 ? View.GONE : View.VISIBLE);
    }
    // Multi-version choice remembered per film (v0.7.17): picking a
    // version in detail stores it; cards + detail play default to it,
    // else to the best version (4K/Dolby/HDR, then larger file).
    String versionPrefKey(String groupKey) { return "ver_" + md5(groupKey); }
    void rememberVersion(Core.Item it) {
        prefs.edit().putString(versionPrefKey(gkey(it)), it.videoUrl).apply();
    }
    Core.Item preferredVersion(List<Core.Item> grp, Core.Item fallback) {
        return preferredVersion(grp, fallback, null);
    }
    Core.Item preferredVersion(List<Core.Item> grp, Core.Item fallback, String groupKey) {
        if (grp == null || grp.isEmpty()) return fallback;
        List<String> urls = new ArrayList<>(), fns = new ArrayList<>();
        List<Long> sizes = new ArrayList<>();
        for (Core.Item x : grp) { urls.add(x.videoUrl); fns.add(x.fileName); sizes.add(x.size); }
        String remembered = prefs.getString(versionPrefKey(
                groupKey != null ? groupKey : gkey(grp.get(0))), "");
        int i = Core.pickVersionIndex(urls, fns, sizes, remembered);
        return i >= 0 ? grp.get(i) : fallback;
    }
    // Last-watched episode of a series (for detail play / resume), else first.
    Core.Item seriesPlayTarget(List<Core.Item> grp) {
        List<Core.Item> eps = distinctEpisodes(grp);
        if (eps.isEmpty()) return grp.get(0);
        Core.Item best = null; long bestT = -1;
        for (Core.Item x : grp) {
            long pos = prefs.getLong("pos_" + md5(x.videoUrl), 0);
            long t = prefs.getLong("time_" + md5(x.videoUrl), 0);
            if (pos > 5000 && !isWatched(x) && t > bestT) { bestT = t; best = x; }
        }
        if (best != null) {
            int[] be = Core.episodeOfAny(best);
            for (Core.Item x : eps) {
                int[] e = Core.episodeOfAny(x);
                if (e != null && be != null && e[0] == be[0] && e[1] == be[1]) return x;
            }
            return best;
        }
        return eps.get(0);
    }
    String epLabel(Core.Item it, boolean multiSeason) {
        int[] e = Core.episodeOfAny(it);
        if (e == null) return it.fileName;
        return multiSeason ? "S" + e[0] + "E" + e[1] : "第" + e[1] + "集";
    }

    boolean isNew(Core.Item it) { return !it.demo && newUrls.contains(it.videoUrl); }
    void clearNew(Core.Item it) {
        if (newUrls.remove(it.videoUrl))
            prefs.edit().putStringSet("newUrls", new java.util.HashSet<>(newUrls)).apply();
    }
    TextView newBadge() { return newBadge(false); }
    // “NEW” is a small corner tag flush with the poster's top-right
    // edge (v0.4.12): no top/right margin, top-right radius matches
    // the poster (R_POSTER), bottom-left gets a small radius, the
    // other corners are square so it reads as part of the poster
    // corner instead of a floating pill. When the favourite star is
    // also at the top-right, shift “NEW” left of it (still flush
    // with the top edge, small radii all round) so they never
    // overlap; 集数/线路 (bottom-left) and 已看 (bottom-right)
    // are clear of it.
    GradientDrawable newBadgeBg(boolean favVisible) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(NEW_BG);
        float tr = dp(favVisible ? 4 : R_POSTER), bl = dp(8);
        float tl = dp(favVisible ? 4 : 0), br = dp(favVisible ? 4 : 0);
        // Corner order: TL, TR, BR, BL (x/y pairs).
        g.setCornerRadii(new float[]{tl, tl, tr, tr, br, br, bl, bl});
        return g;
    }
    TextView newBadge(boolean favVisible) {
        TextView b = tv("NEW", T_CAPTION, Color.WHITE);
        b.getPaint().setFakeBoldText(true);
        b.setTextSize(9);
        b.setLetterSpacing(0.04f);
        b.setIncludeFontPadding(false);
        b.setPadding(dp(5), dp(2), dp(5), dp(2));
        placeNewBadge(b, favVisible);
        return b;
    }
    void placeNewBadge(TextView b, boolean favVisible) {
        b.setBackground(newBadgeBg(favVisible));
        FrameLayout.LayoutParams lp = b.getLayoutParams() instanceof FrameLayout.LayoutParams
                ? (FrameLayout.LayoutParams) b.getLayoutParams()
                : new FrameLayout.LayoutParams(-2, -2);
        lp.width = -2; lp.height = -2;
        lp.gravity = Gravity.TOP | Gravity.END;
        // Flush top; flush right unless the star needs the corner.
        lp.setMargins(0, 0, dp(favVisible ? 34 : 0), 0);
        b.setLayoutParams(lp);
    }
    // 0 稳妥 (serial, anti-ban first) 1 正常 (recommended). Default 正常
    // for users who never touched the setting; a stored choice is kept.
    int scanSpeed() { return prefs.getInt("scanSpeed", 1) == 1 ? 1 : 0; }
    // One gate for every scan request start (PROPFIND + .nfo GET):
    // starts are staggered by staggerMs no matter how many workers run,
    // so concurrency hides latency without bursting at CD2/115.
    // A 429/403 widens the stagger (penalize) for the rest of the scan.
    static class ReqGate {
        private long nextStart = 0;
        volatile int staggerMs;
        ReqGate(int staggerMs) { this.staggerMs = staggerMs; }
        void awaitTurn() throws Exception {
            long wait;
            synchronized (this) {
                long now = System.currentTimeMillis();
                long start = Math.max(now, nextStart);
                nextStart = start + staggerMs;
                wait = start - now;
            }
            for (long slept = 0; slept < wait; slept += 100) {
                if (ScanService.stopRequested) throw new Exception("SCAN_CANCELLED");
                Thread.sleep(Math.min(100, wait - slept));
            }
        }
        void penalize() { staggerMs = Math.min(600, staggerMs * 2); }
    }
    String fmtBytes(long n) {
        if (n < 1024) return n + " B";
        if (n < 1024 * 1024) return String.format("%.0f KB", n / 1024.0);
        return String.format("%.1f MB", n / 1048576.0);
    }
    long posterCacheBytes() {
        long sum = 0;
        File[] fs = getCacheDir().listFiles();
        if (fs != null) for (File f : fs) if (f.getName().startsWith("p_")) sum += f.length();
        return sum;
    }
    boolean summaryRefreshPending = false;
    // Scan-summary dialog: long text scrolls; closing refreshes home
    // exactly once (v0.4.9: rebuilding home behind the dialog while
    // 2142 .nfo reads ran was part of the post-scan freeze).
    void showSummaryDialog(String text) {
        ScrollView dsv = new ScrollView(this);
        TextView body = tv(text, T_SMALL, SUB);
        body.setLineSpacing(dp(5), 1.2f);
        body.setPadding(dp(20), dp(8), dp(20), dp(16));
        dsv.addView(body);
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle("▦ 扫库总结")
                .setView(dsv)
                .setPositiveButton("知道了", null);
        List<Core.FailedDir> failed = loadFailedDirs();
        if (!failed.isEmpty() && !scanning)
            b.setNeutralButton("重试失败文件夹（" + failed.size() + "）",
                    (d, w) -> retryFailedDirs());
        AlertDialog dlg = b.create();
        dlg.setOnDismissListener(d -> {
            if (summaryRefreshPending) {
                summaryRefreshPending = false;
                if (homeVisible()) {
                    showHome(curTab == 3 ? 1 : 0);
                    if (!scanStatus.isEmpty()) setStatus(scanStatus);
                }
            }
        });
        dlg.show();
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawable(strokeBg(CARD, CARD_LINE, R_CARD));
            int maxH = (int) (getResources().getDisplayMetrics().heightPixels * 0.82f);
            dlg.getWindow().setLayout(
                    android.view.WindowManager.LayoutParams.MATCH_PARENT, maxH);
        }
        Button ok = dlg.getButton(AlertDialog.BUTTON_POSITIVE);
        if (ok != null) ok.setTextColor(ACC);
        Button retry = dlg.getButton(AlertDialog.BUTTON_NEUTRAL);
        if (retry != null) retry.setTextColor(ACC);
    }
    // Last scan summary as a folded one-line row (home / sources / settings):
    // tap for the full dialog, ✕ dismisses until the next scan. Null if
    // never scanned or dismissed.
    View summaryCard() {
        String sum = prefs.getString("scanSummary", "");
        if (sum.isEmpty()) return null;
        if (prefs.getInt("scanSummaryDismissed", 0) == sum.hashCode()) return null;
        String[] ls = sum.split("\n");
        String head = ls.length > 0 ? ls[0] : "";
        String added = "";
        if (ls.length > 1) {
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("新增 (\\d+)").matcher(ls[1]);
            if (m.find()) added = " · 新增 " + m.group(1) + " 部";
        }
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(strokeStateBg(CARD, CARD2, CARD_LINE, R_CARD));
        row.setElevation(dp(2));
        row.setPadding(dp(CARD_PAD), dp(2), dp(6), dp(2));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.setMargins(0, dp(4), 0, 0); row.setLayoutParams(rlp);
        TextView t = tv("▦ 扫库总结 " + head + added, T_SMALL, SUB);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        Button bClose = btn("✕");
        bClose.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(32)));
        bClose.setOnClickListener(v -> {
            prefs.edit().putInt("scanSummaryDismissed", sum.hashCode()).apply();
            row.setVisibility(View.GONE);
        });
        row.addView(bClose);
        row.setOnClickListener(v -> showSummaryDialog(sum));
        return row;
    }

    // ---------- .nfo backfill manager (v0.4.9) ----------
    // 2142 deferred reads used to run at scan speed with no progress or
    // pause, competing with browsing/playback right after the summary.
    // Now: bounded workers, foreground crawl / playback pause, results
    // batch-merged (50 or 5s), index saved throttled in background,
    // wall refreshed once at the end. Unchecked items are re-derived
    // from the index after a kill/update, so nothing indexed is lost.
    List<Core.Item> uncheckedNfoItems() {
        List<Core.Item> out = new ArrayList<>();
        for (Core.Item it : items)
            if (!it.demo && !it.nfoUrl.isEmpty() && !it.nfoChecked) out.add(it);
        return out;
    }
    void enqueueNfoBackfill(List<Core.Item> list) {
        if (list == null || list.isEmpty() || demoMode) return;
        synchronized (nfoBackfillQueue) {
            int added = 0;
            for (Core.Item it : list) {
                if (it.nfoUrl.isEmpty() || it.nfoChecked) continue;
                if (nfoBackfillQueued.add(it.videoUrl)) {
                    nfoBackfillQueue.add(it); added++;
                }
            }
            if (added == 0) return;
            if (nfoBackfillTotal == 0
                    || nfoBackfillDone + nfoBackfillFailed >= nfoBackfillTotal) {
                nfoBackfillTotal = added;
                nfoBackfillDone = 0; nfoBackfillFailed = 0;
            } else nfoBackfillTotal += added;
        }
        ensureNfoWorkers();
        updateNfoCardUi(true);
    }
    void ensureNfoWorkers() {
        synchronized (nfoBackfillQueue) {
            if (nfoWorkersStarted) return;
            nfoWorkersStarted = true;
        }
        for (int w = 0; w < 2; w++) {
            final int workerIdx = w;
            Thread t = new Thread(() -> nfoWorkerLoop(workerIdx), "nfo-backfill-" + w);
            t.setDaemon(true);
            t.start();
        }
    }
    void nfoWorkerLoop(int workerIdx) {
        while (true) {
            Core.Item it;
            synchronized (nfoBackfillQueue) {
                it = nfoBackfillQueue.peek();
            }
            if (it == null) {
                flushNfoBatch(true);
                try { Thread.sleep(800); } catch (Exception ignored) {}
                continue;
            }
            int[] rate = Core.nfoRate(activityResumed, inPlayer,
                    nfoBackfillPaused, scanSpeed() == 0);
            if (rate[2] == 1 || workerIdx >= rate[0]) {
                try { Thread.sleep(600); } catch (Exception ignored) {}
                continue;
            }
            synchronized (nfoBackfillQueue) {
                it = nfoBackfillQueue.poll();
                if (it == null) continue;
                nfoBackfillActive++;
            }
            // Global start stagger, wider in foreground (rate[1]).
            long wait;
            synchronized (nfoBackfillQueue) {
                long now = System.currentTimeMillis();
                long start = Math.max(now, nfoNextStartAt);
                nfoNextStartAt = start + rate[1];
                wait = start - now;
            }
            if (wait > 0) {
                try { Thread.sleep(wait); } catch (Exception ignored) {}
            }
            boolean ok = false;
            for (int attempt = 0; attempt < 2 && !ok; attempt++) {
                int code = -1;
                try {
                    HttpURLConnection nc = conn(it.nfoUrl, "GET", authFor(it));
                    nc.setConnectTimeout(6000); nc.setReadTimeout(12000);
                    code = nc.getResponseCode();
                    if (code == 200) {
                        Core.Item tmp = copyItem(it);
                        Core.applyNfo(tmp, readAll(nc.getInputStream(), 500_000));
                        tmp.nfoChecked = true;
                        synchronized (nfoBackfillQueue) {
                            if (nfoBatchResults.isEmpty())
                                nfoBatchSince = System.currentTimeMillis();
                            nfoBatchResults.add(tmp);
                        }
                        ok = true;
                    }
                } catch (Exception ignored) {}
                if (!ok && attempt == 0
                        && (code == 429 || code == 403 || code == 500 || code == 503)) {
                    synchronized (nfoBackfillQueue) {
                        nfoNextStartAt = Math.max(nfoNextStartAt,
                                System.currentTimeMillis() + 3000);
                    }
                    try { Thread.sleep(3000); } catch (Exception ignored) {}
                }
            }
            synchronized (nfoBackfillQueue) {
                nfoBackfillActive--;
                nfoBackfillQueued.remove(it.videoUrl);
                if (ok) nfoBackfillDone++; else nfoBackfillFailed++;
            }
            flushNfoBatch(false);
            updateNfoCardUi(false);
        }
    }
    /** Apply a batch of parsed .nfo results to the live items at once.
     *  No regroup/refresh per item; index save throttled + background. */
    void flushNfoBatch(boolean force) {
        List<Core.Item> batch;
        synchronized (nfoBackfillQueue) {
            long elapsed = nfoBatchSince == 0 ? 0
                    : System.currentTimeMillis() - nfoBatchSince;
            boolean queueEmpty = nfoBackfillQueue.isEmpty()
                    && nfoBackfillActive == 0;
            if (!Core.nfoBatchDue(nfoBatchResults.size(), elapsed,
                    force && queueEmpty)) return;
            batch = new ArrayList<>(nfoBatchResults);
            nfoBatchResults.clear();
            nfoBatchSince = 0;
        }
        if (batch.isEmpty()) return;
        Map<String, Core.Item> byUrl = new HashMap<>();
        for (Core.Item it : items) byUrl.put(it.videoUrl, it);
        for (Core.Item tmp : batch) {
            Core.Item it = byUrl.get(tmp.videoUrl);
            if (it == null) continue;
            it.title = tmp.title; it.year = tmp.year; it.plot = tmp.plot;
            it.actors = tmp.actors; it.genres = tmp.genres;
            it.rating = tmp.rating; it.runtime = tmp.runtime;
            it.nfoChecked = true;
        }
        scheduleIndexSave(false);
        boolean finished;
        synchronized (nfoBackfillQueue) {
            finished = nfoBackfillQueue.isEmpty() && nfoBackfillActive == 0
                    && nfoBatchResults.isEmpty();
        }
        if (finished) {
            scheduleIndexSave(true);
            ui.post(() -> {
                updateNfoCardUi(true);
                if (homeVisible() && !scanning) refresh();
            });
        }
    }
    String nfoBackfillText() {
        synchronized (nfoBackfillQueue) {
            int left = nfoBackfillQueue.size() + nfoBackfillActive;
            if (nfoBackfillTotal == 0 || (left == 0 && nfoBatchResults.isEmpty()))
                return "";
            return "简介补全 " + (nfoBackfillDone + nfoBackfillFailed)
                    + "/" + nfoBackfillTotal + " · 还剩 " + left + " 部"
                    + (nfoBackfillFailed > 0 ? " · 失败 " + nfoBackfillFailed : "")
                    + (nfoBackfillPaused ? " · 已暂停"
                            : inPlayer ? " · 播放中暂停" : " · 后台慢慢补，不影响浏览");
        }
    }
    void updateNfoCardUi(boolean force) {
        long now = System.currentTimeMillis();
        if (!force && now - nfoLastUiAt < 2000) return;
        nfoLastUiAt = now;
        ui.post(() -> {
            String text = nfoBackfillText();
            if (nfoCardTv != null && nfoCardTv.isAttachedToWindow())
                nfoCardTv.setText(text);
            if (nfoCardBtn != null && nfoCardBtn.isAttachedToWindow())
                nfoCardBtn.setText(nfoBackfillPaused ? "继续补全" : "暂停补全");
        });
    }
    View nfoBackfillCard() {
        String text = nfoBackfillText();
        if (text.isEmpty()) return null;
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(strokeBg(CARD, CARD_LINE, R_CARD));
        card.setElevation(dp(2));
        card.setPadding(dp(CARD_PAD), dp(6), dp(6), dp(6));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.setMargins(0, dp(8), 0, dp(2));
        card.setLayoutParams(clp);
        nfoCardTv = tv(text, T_SMALL, SUB);
        nfoCardTv.setLineSpacing(dp(3), 1.1f);
        card.addView(nfoCardTv, new LinearLayout.LayoutParams(0, -2, 1));
        nfoCardBtn = btn(nfoBackfillPaused ? "继续补全" : "暂停补全");
        nfoCardBtn.setOnClickListener(v -> {
            nfoBackfillPaused = !nfoBackfillPaused;
            updateNfoCardUi(true);
            toast(nfoBackfillPaused ? "简介补全已暂停" : "简介补全继续");
        });
        card.addView(nfoCardBtn);
        return card;
    }

    // ---------- Failed directories: keep + targeted retry (v0.4.9) ----------
    File failedDirsFile() { return new File(getFilesDir(), "failed-dirs.json"); }
    synchronized List<Core.FailedDir> loadFailedDirs() {
        if (failedDirsCache != null) return new ArrayList<>(failedDirsCache);
        List<Core.FailedDir> out = new ArrayList<>();
        try {
            File f = failedDirsFile();
            if (f.exists()) {
                JSONArray arr = new JSONArray(readAll(new FileInputStream(f), 4_000_000));
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    out.add(new Core.FailedDir(o.optString("s"), o.optString("r"),
                            o.optInt("d"), o.optString("why")));
                }
            }
        } catch (Exception ignored) {}
        failedDirsCache = out;
        return new ArrayList<>(out);
    }
    void saveFailedDirs(List<Core.FailedDir> list) {
        synchronized (this) { failedDirsCache = new ArrayList<>(list); }
        List<Core.FailedDir> snap = new ArrayList<>(list);
        pool.execute(() -> {
            try {
                JSONArray arr = new JSONArray();
                for (Core.FailedDir d : snap) {
                    JSONObject o = new JSONObject();
                    o.put("s", d.srcId); o.put("r", d.rel);
                    o.put("d", d.depth); o.put("why", d.reason);
                    arr.put(o);
                }
                File tmp = new File(getFilesDir(), "failed-dirs.json.tmp");
                FileOutputStream fos = new FileOutputStream(tmp);
                fos.write(arr.toString().getBytes(StandardCharsets.UTF_8));
                fos.close();
                if (!tmp.renameTo(failedDirsFile())) tmp.delete();
            } catch (Exception ignored) {}
        });
    }
    View failedDirsCard() {
        List<Core.FailedDir> failed = loadFailedDirs();
        if (failed.isEmpty() || scanning || demoMode) return null;
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(strokeBg(CARD, CARD_LINE, R_CARD));
        card.setElevation(dp(2));
        card.setPadding(dp(CARD_PAD), dp(6), dp(6), dp(6));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.setMargins(0, dp(8), 0, dp(2));
        card.setLayoutParams(clp);
        failedCardTv = tv("有 " + failed.size() + " 个文件夹上次没扫开"
                + "（503/500/超时等），里面的影片可能还没入库", T_SMALL, SUB);
        failedCardTv.setLineSpacing(dp(3), 1.1f);
        card.addView(failedCardTv, new LinearLayout.LayoutParams(0, -2, 1));
        Button b = btn("重试失败文件夹");
        b.setOnClickListener(v -> retryFailedDirs());
        card.addView(b);
        return card;
    }
    /** Re-list only the directories that failed last time (and their
     *  subtrees), merging into the current library. No full rescan. */
    void retryFailedDirs() {
        if (scanning || ScanService.running) { toast("正在扫描中…"); return; }
        List<Core.FailedDir> failed = loadFailedDirs();
        if (failed.isEmpty()) { toast("没有失败文件夹要重试"); return; }
        List<Source> sources = loadSources();
        Map<String, List<Core.FailedDir>> bySrc = new HashMap<>();
        for (Core.FailedDir d : failed) {
            List<Core.FailedDir> l = bySrc.get(d.srcId);
            if (l == null) { l = new ArrayList<>(); bySrc.put(d.srcId, l); }
            l.add(d);
        }
        scanning = true; demoMode = false;
        scanStatus = "正在重试失败文件夹（" + failed.size() + " 个）…";
        if (homeVisible()) setStatus(scanStatus);
        updateScanBtn();
        askNotifPermission();
        ScanService.start(this, scanStatus);
        pool.execute(() -> {
            List<Core.FailedDir> remaining = new ArrayList<>();
            int addedTotal = 0;
            StringBuilder note = new StringBuilder();
            for (Source src : sources) {
                List<Core.FailedDir> dirs = bySrc.get(src.id);
                if (dirs == null || dirs.isEmpty()) continue;
                if (ScanService.stopRequested) { remaining.addAll(dirs); continue; }
                List<Core.Item> sink = Collections.synchronizedList(new ArrayList<>());
                Map<String, Core.Item> oldByUrl = new HashMap<>();
                for (Core.Item old : items)
                    if (src.id.equals(old.srcId)) {
                        sink.add(old);
                        oldByUrl.put(old.videoUrl, old);
                    }
                int before = sink.size();
                java.util.Set<String> seen = Collections.synchronizedSet(
                        new java.util.HashSet<>(oldByUrl.keySet()));
                java.util.Set<String> resumeSeen =
                        new java.util.HashSet<>(oldByUrl.keySet());
                List<Core.Item> nfoQueue =
                        Collections.synchronizedList(new ArrayList<>());
                ScanStats st = new ScanStats();
                ScanJob job = new ScanJob();
                job.cp = null; // no checkpoint for a targeted retry
                List<Core.ScanDir> pending = new ArrayList<>();
                List<Core.ScanDir> visited = new ArrayList<>();
                for (Core.FailedDir d : dirs) {
                    pending.add(new Core.ScanDir(d.rel, d.depth));
                    visited.add(new Core.ScanDir(d.rel, d.depth));
                }
                try {
                    // Gentle: 2->4 way, wide stagger; 500/503 back off.
                    scanBfs(src, Core.normalizeRoot(src.url), authOf(src),
                            new int[]{2, 4, 1, 150}, new ReqGate(150),
                            sink, seen, resumeSeen, nfoQueue, oldByUrl, 0,
                            batch -> publishLive(mergeLive(
                                    new ArrayList<>(items), batch),
                                    "正在重试失败文件夹「" + src.name + "」…"),
                            prog -> publishStatus(prog.replace(
                                    "正在扫描", "正在重试失败文件夹")),
                            st, job.statsLock, job, pending, visited);
                } catch (Exception ex) {
                    note.append(src.name).append(" 重试失败：")
                            .append(ex.getMessage()).append("；");
                }
                synchronized (sink) {
                    List<Core.Item> merged = mergeLive(new ArrayList<>(items), sink);
                    addedTotal += Math.max(0, sink.size() - before);
                    ui.post(() -> { items = merged; });
                }
                enqueueNfoBackfill(nfoQueue);
                synchronized (job.statsLock) {
                    remaining.addAll(st.failedDirs);
                }
                note.append(src.name).append(" 成功 ")
                        .append(st.dirsOk).append(" · 仍失败 ")
                        .append(st.skippedDirs).append("；");
            }
            // Sources no longer configured keep their entries listed.
            for (Map.Entry<String, List<Core.FailedDir>> e : bySrc.entrySet()) {
                boolean known = false;
                for (Source src : sources) if (src.id.equals(e.getKey())) known = true;
                if (!known) remaining.addAll(e.getValue());
            }
            saveFailedDirs(Core.mergeFailedDirs(null, remaining));
            scheduleIndexSave(true);
            String msg = "失败文件夹重试完成：新入库约 " + addedTotal + " 部 · "
                    + note + (remaining.isEmpty() ? "全部扫开了"
                            : "还剩 " + remaining.size() + " 个没扫开，可稍后再重试");
            ui.post(() -> {
                scanning = false;
                scanStatus = msg;
                ScanService.finish(this, msg);
                updateScanBtn();
                if (homeVisible()) { showHome(curTab == 3 ? 1 : 0); setStatus(msg); }
                else toast(msg);
            });
        });
    }

    // Small poster card used by 继续观看 / 最近添加 rows.
    View posterCard(Core.Item it, boolean withProgress) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(strokeStateBg(CARD, CARD2, CARD_LINE, R_CARD));
        card.setElevation(dp(2));
        card.setPadding(dp(6), dp(6), dp(6), dp(6));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(isTv() ? 140 : 92), -2);
        clp.setMargins(0, dp(2), dp(10), dp(2)); card.setLayoutParams(clp);
        FrameLayout frame = new FrameLayout(this);
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackgroundColor(CARD2);
        iv.setLayoutParams(new FrameLayout.LayoutParams(dp(isTv() ? 124 : 76), dp(hPosterHDp)));
        if (homeBuilding) homeHPosterIvs.add(iv);
        roundClip(iv, R_POSTER);
        loadPoster(it, iv);
        frame.addView(iv);
        if (isFav(it)) {
            TextView badge = tv("★", T_BODY, STAR);
            badge.setBackground(roundBg(BADGE_BG, R_PILL));
            badge.setPadding(dp(6), dp(1), dp(6), dp(1));
            FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(-2, -2,
                    Gravity.TOP | Gravity.END);
            blp.setMargins(0, dp(6), dp(6), 0);
            frame.addView(badge, blp);
        }
        if (isWatched(it)) frame.addView(watchedBadge());
        if (isNew(it) || newGroupUrls.contains(it.videoUrl)) frame.addView(newBadge(isFav(it)));
        String gb = badgeByUrl.get(it.videoUrl);
        if (gb != null && !gb.isEmpty()) frame.addView(countBadge(gb));
        frame.addView(qualityBadges(it));
        card.addView(frame);
        if (withProgress) {
            long pos = prefs.getLong("pos_" + md5(it.videoUrl), 0);
            long dur = prefs.getLong("dur_" + md5(it.videoUrl), 0);
            ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            pb.setMax(1000);
            pb.setProgress(dur > 0 ? (int) Math.min(1000, pos * 1000 / dur) : 0);
            android.graphics.drawable.LayerDrawable layers =
                    new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{
                    roundBg(LINE, R_PILL),
                    new android.graphics.drawable.ClipDrawable(
                            roundBg(ACC, R_PILL), Gravity.LEFT,
                            android.graphics.drawable.ClipDrawable.HORIZONTAL)});
            layers.setId(0, android.R.id.background);
            layers.setId(1, android.R.id.progress);
            pb.setProgressDrawable(layers);
            LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(dp(isTv() ? 124 : 76), dp(5));
            pbLp.setMargins(0, dp(4), 0, 0);
            pb.setLayoutParams(pbLp);
            card.addView(pb);
        }
        TextView tt = tv(it.title, T_SMALL, TXT);
        tt.setSingleLine(true); tt.setMaxLines(1); tt.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tt.setPadding(0, dp(2), 0, 0);
        tt.setLayoutParams(new LinearLayout.LayoutParams(dp(isTv() ? 124 : 76), -2));
        card.addView(tt);
        if (!withProgress) { // continue cards: progress bar says it, no extra line
            String sub = (it.year.isEmpty() ? "" : it.year + " · ") + Core.shortCategory(it.category);
            TextView subTv = tv(sub, T_CAPTION, SUB);
            subTv.setSingleLine(true); subTv.setMaxLines(1);
            subTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
            subTv.setPadding(0, dp(1), 0, 0);
            card.addView(subTv);
        }
        return card;
    }
    View hRow(String title, List<Core.Item> listIn, boolean withProgress) {
        List<Core.Item> list = collapse(listIn, withProgress);
        if (list.isEmpty()) return null;
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.addView(sectionHeader(title, list.size()));
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setOnScrollChangeListener((v, x, y, ox, oy) -> scheduleRefill(200));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (Core.Item it : list) {
            View card = posterCard(it, withProgress);
            if (withProgress) {
                long pos = prefs.getLong("pos_" + md5(it.videoUrl), 0);
                card.setOnClickListener(v -> { if (Core.isIso(it.fileName)) showIsoDialog(it, pos); else showPlayer(it, pos); });
                card.setOnLongClickListener(v -> {
                    prefs.edit().remove("pos_" + md5(it.videoUrl))
                            .remove("time_" + md5(it.videoUrl)).apply();
                    toast("已从继续观看移除《" + it.title + "》");
                    showHome(0);
                    return true;
                });
            } else card.setOnClickListener(v -> showDetail(it));
            row.addView(card);
        }
        hsv.addView(row);
        wrap.addView(hsv);
        return wrap;
    }
    View continueRow() {
        java.util.Set<String> disabled = disabledSrcIds();
        // Compute pos/time once per item: md5+prefs inside the sort
        // comparator was O(n log n) hashes on a 2207-item library.
        List<Object[]> scored = new ArrayList<>();
        for (Core.Item it : items) {
            if (it.demo || Douban.isChartItem(it)
                    || !visibleItem(it, disabled)) continue;
            String h = md5(it.videoUrl);
            long pos = prefs.getLong("pos_" + h, 0);
            if (pos > 5000 && !isWatched(it))
                scored.add(new Object[]{it, prefs.getLong("time_" + h, 0)});
        }
        Collections.sort(scored, (a, b) -> Long.compare((Long) b[1], (Long) a[1]));
        List<Core.Item> cont = new ArrayList<>();
        for (Object[] o : scored) cont.add((Core.Item) o[0]);
        return hRow("▶ 继续观看（长按卡片可移除）", cont, true);
    }
    View recentRow() {
        java.util.Set<String> disabled = disabledSrcIds();
        List<Core.Item> recent = new ArrayList<>();
        for (Core.Item it : items) if (visibleItem(it, disabled)) recent.add(it);
        Collections.sort(recent, (a, b) -> Long.compare(b.modified, a.modified));
        if (recent.size() > 12) recent = recent.subList(0, 12);
        return hRow("✦ 最近添加", recent, false);
    }


    // ---------- Home ----------
    // v0.7.16: lightweight per-source WebDAV probe on entry/unlock.
    // One short-timeout PROPFIND per enabled source, in parallel, no
    // scan, index untouched; result lands in the home status bar.
    void setConnBar(String text, int color) {
        connText = text; connColor = color;
        if (connBar != null) { connBar.setText(text); connBar.setTextColor(color); }
    }
    void probeConn() {
        if (connProbing || locked || demoMode) return;
        List<Source> list = new ArrayList<>();
        for (Source src : loadSources())
            if (src.enabled && src.url != null && !src.url.trim().isEmpty()) list.add(src);
        if (list.isEmpty()) {
            String[] r = Core.connSummary(0, 0, null);
            setConnBar(r[1], SUB);
            return;
        }
        connProbing = true;
        final int token = ++connToken;
        setConnBar("\u25cb \u6b63\u5728\u6d4b\u7247\u6e90\u8fde\u901a\u2026", SUB);
        final java.util.concurrent.atomic.AtomicInteger left =
                new java.util.concurrent.atomic.AtomicInteger(list.size());
        final java.util.concurrent.atomic.AtomicInteger ok =
                new java.util.concurrent.atomic.AtomicInteger(0);
        final String[] firstBad = {""};
        final long t0 = System.currentTimeMillis();
        for (Source src : list) {
            pool.execute(() -> {
                boolean good = false;
                try {
                    String base = src.url.trim();
                    if (base.endsWith("/")) base = base.substring(0, base.length() - 1);
                    Core.HttpResult res = Core.propfind(
                            Core.encodeUrl(base) + "/", authOf(src), 5000);
                    good = res.code >= 200 && res.code < 300;
                } catch (Exception e) { good = false; }
                if (good) ok.incrementAndGet();
                else synchronized (firstBad) {
                    if (firstBad[0].isEmpty())
                        firstBad[0] = src.name == null || src.name.isEmpty() ? src.url : src.name;
                }
                if (left.decrementAndGet() == 0) {
                    long ms = System.currentTimeMillis() - t0;
                    ui.post(() -> {
                        if (token != connToken) return;
                        connProbing = false;
                        String[] r = Core.connSummary(list.size(), ok.get(), firstBad[0]);
                        int color = "1".equals(r[0]) ? OK : ERR;
                        setConnBar(r[1] + ("1".equals(r[0]) ? " \u00b7 " + ms + "ms" : ""), color);
                    });
                }
            });
        }
    }
    void showHome() { showHome(curTab == 3 ? 1 : 0); }
    void showHome(int tab) {
        stopVideo();
        gridPosterDeltaPx = 0; hPosterHDp = isTv() ? 186 : 114; gridWindowStart = 0; gridRowPitchPx = 0;
        homeHPosterIvs.clear(); homeSpacers = null; homeAllHeader = null;
        final int fitToken = ++homeFitToken;
        LinearLayout page = col(); homePage = page;
        // Tight top/bottom so 最近添加 whole card shows above the nav.
        page.setPadding(dp(padDp()), dp(isTv() ? 27 : 6), dp(padDp()), 0);

        // v0.7.20 Koreplay-style home header (layout learned, self-written):
        // big capsule tabs + category bar + station title/tool row.
        if (tab == 0) {
            // v0.7.32 (Niu circled both rows): no 热播/Top250/榜单
            // capsule row and no 全部/热门电影/热门剧集 filter row on
            // the home top. Charts moved into the 豆瓣 ▾ picker; the
            // section filter is gone, so chart lists always show all.
            // The category bar below is LOCAL library only.
            if (Douban.isChartMode(homeMode)) curCategory = "\u5168\u90e8";
            java.util.Map<String, Integer> cc0 = categoryCounts();
            if (homeMode == 1) {
            LinearLayout catBar = new LinearLayout(this);
            catBar.setOrientation(LinearLayout.HORIZONTAL);
            catBar.setGravity(Gravity.CENTER_VERTICAL);
            catBar.setBackground(strokeBg(CARD, CARD_LINE, 22));
            catBar.setPadding(dp(8), dp(6), dp(8), dp(6));
            List<String> quickCats = new ArrayList<>();
            quickCats.add("\u5168\u90e8");
            for (String c : categories())
                if (!c.equals("\u5168\u90e8") && !c.equals("\u6536\u85cf") && !c.startsWith("\u7247\u6e90\uff1a")
                        && quickCats.size() < 10) quickCats.add(c);
            if (!quickCats.contains(curCategory)
                    && !curCategory.equals("\u6536\u85cf")
                    && !curCategory.startsWith("\u7247\u6e90\uff1a"))
                quickCats.add(1, curCategory);
            HorizontalScrollView catScroll = new HorizontalScrollView(this);
            catScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout catRow = new LinearLayout(this);
            catRow.setOrientation(LinearLayout.HORIZONTAL);
            catRow.setGravity(Gravity.CENTER_VERTICAL);
            for (String c : quickCats) {
                TextView t = tv(Core.shortCategory(c), T_BODY,
                        c.equals(curCategory) ? TXT : SUB);
                t.setGravity(Gravity.CENTER);
                if (c.equals(curCategory)) t.getPaint().setFakeBoldText(true);
                t.setSingleLine(true);
                t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                t.setMaxWidth(dp(150));
                t.setPadding(dp(12), dp(9), dp(12), dp(9));
                t.setFocusable(true);
                t.setOnClickListener(v -> { curCategory = c; gridWindowStart = 0; showHome(0); });
                catRow.addView(t, new LinearLayout.LayoutParams(-2, dp(40)));
            }
            catScroll.addView(catRow);
            catBar.addView(catScroll, new LinearLayout.LayoutParams(0, dp(52), 1));
            TextView expand = tv(catExpanded ? "\u2227" : "\u2228", 18, SUB);
            expand.setGravity(Gravity.CENTER);
            expand.setSingleLine(true);
            expand.setBackground(strokeBg(CARD2, CARD_LINE, R_PILL));
            expand.setFocusable(true);
            expand.setOnClickListener(v -> { catExpanded = !catExpanded; showHome(0); });
            LinearLayout.LayoutParams expLp = new LinearLayout.LayoutParams(dp(48), dp(40));
            expLp.setMargins(dp(6), 0, 0, 0);
            catBar.addView(expand, expLp);
            LinearLayout.LayoutParams catLp = new LinearLayout.LayoutParams(-1, dp(64));
            catLp.setMargins(0, dp(6), 0, dp(4));
            page.addView(catBar, catLp);
            }
            // Station title + icon tools row.
            LinearLayout stRow = new LinearLayout(this);
            stRow.setOrientation(LinearLayout.HORIZONTAL);
            stRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout stTitles = new LinearLayout(this);
            stTitles.setOrientation(LinearLayout.VERTICAL);
            String[] modeSub = chartSource() == 1
                    ? new String[]{Tmdb.modeSub(0), Tmdb.modeSub(1), Tmdb.modeSub(2), Tmdb.modeSub(3)}
                    : new String[]{Douban.modeSub(0), Douban.modeSub(1), Douban.modeSub(2), Douban.modeSub(3)};
            TextView stName = tv(homeMode == 1 ? "本地片库"
                    : (chartSource() == 1 ? "TMDB" : "豆瓣")
                        + Douban.chartModeName(homeMode) + " ▾", 20, TXT);
            stName.getPaint().setFakeBoldText(true);
            stName.setSingleLine(true);
            stName.setEllipsize(android.text.TextUtils.TruncateAt.END);
            stTitles.addView(stName);
            if (homeMode != 1) {
                stName.setFocusable(true);
                stName.setContentDescription("首页内容");
                stName.setOnClickListener(v -> showHomeContentPicker(""));
            }
            homeModeSubBase = modeSub[homeMode];
            homeModeSubTv = tv(homeModeSubBase + " · "
                    + (Douban.isChartMode(homeMode)
                        ? chartEntries.getOrDefault(chartKey(homeMode),
                            java.util.Collections.emptyList()).size()
                        : cc0.getOrDefault("全部", 0)) + " 部", 11, SUB);
            homeModeSubTv.setSingleLine(true);
            homeModeSubTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
            stTitles.addView(homeModeSubTv);
            stRow.addView(stTitles, new LinearLayout.LayoutParams(0, -2, 1));
            String[][] tools = {{"⟳", "scan"}, {"▦", "sources"}, {"★", "fav"}, {"⊞", "cols"}};
            for (String[] tool : tools) {
                TextView ic = tv(tool[0], 20, 0xFF2FD4F2);
                ic.setGravity(Gravity.CENTER);
                ic.setPadding(dp(7), dp(8), dp(7), dp(8));
                ic.setFocusable(true);
                ic.setContentDescription(tool[1].equals("scan") ? "扫描"
                        : tool[1].equals("sources") ? "片源"
                        : tool[1].equals("fav") ? "收藏" : "列数");
                ic.setOnClickListener(v -> {
                    if (tool[1].equals("scan") && Douban.isChartMode(homeMode)) {
                        ensureChart(homeMode, true);
                    }
                    else if (tool[1].equals("scan")) { if (!scanning) startScan(); }
                    else if (tool[1].equals("fav")) { curCategory = "收藏"; showHome(1); }
                    else if (tool[1].equals("sources")) { saveScrollState(); showSettings(); }
                    else {
                        int c = gridCols() % 4 + 1;
                        if (c < 2) c = 2;
                        prefs.edit().putInt("gridCols", c).apply();
                        toast("海报墙 " + c + " 列");
                        showHome(0);
                    }
                });
                stRow.addView(ic);
            }
            LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(-1, -2);
            stLp.setMargins(0, dp(6), 0, dp(2));
            page.addView(stRow, stLp);
        }
        // Header banner
        LinearLayout banner = new LinearLayout(this);
        banner.setOrientation(LinearLayout.HORIZONTAL);
        banner.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bannerBg = gradBg3(BANNER1, BANNER2, BANNER3, R_CARD);
        bannerBg.setStroke(dp(1), CARD_LINE);
        banner.setBackground(bannerBg);
        banner.setElevation(dp(3));
        banner.setPadding(dp(CARD_PAD), dp(7), dp(12), dp(7)); homeBanner = banner;
        // App logo (抱头小机器人) at the left of the title card.
        ImageView logo = new ImageView(this);
        int logoId = getResources().getIdentifier("ic_launcher", "mipmap", getPackageName());
        if (logoId != 0) logo.setImageResource(logoId);
        logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        logo.setContentDescription("GAOGAO放映厅 logo");
        logo.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(12));
            }
        });
        logo.setClipToOutline(true);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(44), dp(44));
        logoLp.rightMargin = dp(10);
        banner.addView(logo, logoLp);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView appName = tv("GAOGAO放映厅", 17, TXT);
        appName.getPaint().setFakeBoldText(true);
        appName.setLetterSpacing(0.02f);
        appName.setSingleLine(true);
        appName.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titles.addView(appName);
        countTv = tv("", T_CAPTION, ON_BANNER);
        countTv.setSingleLine(true);
        countTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        countTv.setPadding(0, dp(2), 0, 0);
        titles.addView(countTv);
        banner.addView(titles, new LinearLayout.LayoutParams(0, -2, 1));
        CheckpointState ckState = scanning ? null : loadCheckpointState();
        boolean canResume = ckState != null && ckState.cp != null
                && ckState.invalidReason.isEmpty();
        Button bScan = btn(scanning ? "■ 停止" : canResume ? "▶ 继续扫描" : "⟳ 扫描");
        scanBtn = bScan;
        bScan.setLayoutParams(new LinearLayout.LayoutParams(-2, dp(38)));
        bScan.setBackground(gradStateBg(ACC, ACC_DARK, ACC_DARK, ACC_LINE, R_PILL));
        bScan.setElevation(dp(3));
        bScan.getPaint().setFakeBoldText(true);
        bScan.setTextColor(Color.WHITE);
        bScan.setOnClickListener(v -> {
            if (scanning) requestStopScan();
            else if (canResume) resumeCheckpoint();
            else startScan();
        });
        banner.addView(bScan);
        page.addView(banner);
        // v0.7.16 connectivity status bar (tap = re-probe)
        connBar = tv(connText.isEmpty() ? "\u25cb \u6b63\u5728\u6d4b\u7247\u6e90\u8fde\u901a\u2026" : connText, T_SMALL, connColor);
        connBar.setTextSize(T_CAPTION);
        connBar.setMaxLines(2);
        connBar.setEllipsize(android.text.TextUtils.TruncateAt.END);
        connBar.setPadding(dp(12), dp(8), dp(12), dp(8));
        connBar.setBackground(strokeBg(CARD, CARD_LINE, R_BTN));
        connBar.setFocusable(true);
        LinearLayout.LayoutParams connLp = new LinearLayout.LayoutParams(-1, -2);
        connLp.setMargins(0, dp(8), 0, 0);
        connBar.setLayoutParams(connLp);
        connBar.setOnClickListener(v -> probeConn());
        page.addView(connBar);
        if (connProbePending && !locked && !demoMode) {
            connProbePending = false;
            ui.post(this::probeConn);
        }
        View sp1 = new View(this); page.addView(sp1, new LinearLayout.LayoutParams(-1, 0));
        statusTv = tv("", T_SMALL, SUB);
        statusTv.setVisibility(View.GONE);
        statusTv.setPadding(dp(4), dp(6), dp(4), 0);
        statusTv.setLineSpacing(dp(3), 1.1f);
        page.addView(statusTv);
        // Search + sort + random: 44dp tall, ~12dp breathing room above/below
        // (chip row adds its own 1dp top margin). Fit algorithm compensates
        // elsewhere; never squeeze this row back down.
        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        EditText search = field("搜索片名…", curQuery, false);
        search.setBackground(strokeBg(CARD, CARD_LINE, R_PILL));
        search.setPadding(dp(16), dp(10), dp(16), dp(10));
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                curQuery = s.toString(); gridWindowStart = 0;
                // Debounce: regrouping 2207 items per keystroke froze typing.
                ui.removeCallbacks(searchRefreshRunnable);
                ui.postDelayed(searchRefreshRunnable, 300);
            }
            public void afterTextChanged(Editable s) {}
        });
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(0, dp(44), 1);
        searchLp.setMargins(0, dp(12), dp(8), dp(11));
        searchRow.addView(search, searchLp);
        String[] sortNames = {"最近", "片名", "年份"};
        Button bSort = btn("排序·" + sortNames[sortMode % 3]);
        bSort.setBackground(strokeStateBg(CARD, CARD2, CARD_LINE, R_PILL));
        bSort.setTextSize(T_SMALL);
        bSort.setPadding(dp(12), dp(6), dp(12), dp(6));
        LinearLayout.LayoutParams sortLp = new LinearLayout.LayoutParams(-2, dp(44));
        sortLp.setMargins(0, dp(12), dp(8), dp(11));
        bSort.setLayoutParams(sortLp);
        bSort.setOnClickListener(v -> {
            sortMode = (sortMode + 1) % 3;
            prefs.edit().putInt("sortMode", sortMode).apply();
            bSort.setText("排序·" + sortNames[sortMode]);
            gridWindowStart = 0; refresh();
        });
        searchRow.addView(bSort);
        Button bRandom = btn("随机");
        bRandom.setBackground(strokeStateBg(CARD, CARD2, CARD_LINE, R_PILL));
        bRandom.setTextSize(T_SMALL);
        bRandom.setPadding(dp(12), dp(6), dp(12), dp(6));
        LinearLayout.LayoutParams randLp = new LinearLayout.LayoutParams(-2, dp(44));
        randLp.setMargins(0, dp(12), 0, dp(11));
        bRandom.setLayoutParams(randLp);
        bRandom.setOnClickListener(v -> {
            java.util.Set<String> dis = disabledSrcIds();
            List<Core.Item> poolItems = new ArrayList<>();
            for (Core.Item it : items) if (visibleItem(it, dis)) poolItems.add(it);
            poolItems = collapse(poolItems, false);
            if (poolItems.isEmpty()) { toast("还没有入库的影片，先扫描片源"); return; }
            showDetail(poolItems.get(new java.util.Random().nextInt(poolItems.size())));
        });
        searchRow.addView(bRandom);
        page.addView(searchRow);
        // Category chips with counts
        java.util.Map<String, Integer> catCounts = categoryCounts();
        HorizontalScrollView chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        for (String cat : categories()) {
            Integer n = catCounts.get(cat);
            String catLabel = cat.equals("全部") || cat.equals("收藏") || cat.startsWith("片源：")
                    ? cat : Core.shortCategory(cat);
            TextView c = chip(catLabel + (n != null ? " " + n : ""), cat.equals(curCategory));
            c.setOnClickListener(v -> {
                curCategory = cat;
                showHome(cat.equals("收藏") ? 1 : 0);
            });
            chipRow.addView(c);
        }
        chipScroll.addView(chipRow);
        if (tab != 0 || (homeMode == 1 && catExpanded)) page.addView(chipScroll);
        View sp2 = new View(this); page.addView(sp2, new LinearLayout.LayoutParams(-1, 0));
        // Active genre/actor filter (from detail chips)
        if (!filterGenre.isEmpty() || !filterActor.isEmpty()) {
            String fl = !filterActor.isEmpty() ? "演员：" + filterActor : "类型：" + filterGenre;
            TextView fc = chip(fl + "  ✕", true);
            fc.setOnClickListener(v -> { filterGenre = ""; filterActor = ""; showHome(tab); });
            LinearLayout fRow = new LinearLayout(this);
            fRow.setOrientation(LinearLayout.HORIZONTAL);
            fRow.addView(fc);
            page.addView(fRow);
        }
        // Empty state: one calm card instead of a bare line of small text.
        emptyTv = tv("", T_BODY, SUB);
        emptyTv.setGravity(Gravity.CENTER);
        emptyTv.setLineSpacing(dp(5), 1.15f);
        emptyTv.setBackground(strokeBg(CARD, CARD_LINE, R_CARD));
        emptyTv.setElevation(dp(2));
        emptyTv.setPadding(dp(20), dp(28), dp(20), dp(28));
        LinearLayout.LayoutParams emptyLp = new LinearLayout.LayoutParams(-1, -2);
        emptyLp.setMargins(0, dp(12), 0, dp(6));
        emptyTv.setLayoutParams(emptyLp);
        emptyTv.setVisibility(View.GONE);
        emptyTv.setOnClickListener(v -> {
            if (curTab == 0 && Douban.isChartMode(homeMode))
                ensureChart(homeMode, true);
        });
        page.addView(emptyTv);
        // Rows only on the plain home view
        homeBuilding = true;
        if (tab == 0 && homeMode == 1 && curCategory.equals("全部") && curQuery.isEmpty()
                && filterGenre.isEmpty() && filterActor.isEmpty()) {
            View resumeCard = resumeCard();
            if (resumeCard != null) page.addView(resumeCard);
            View sumCard = summaryCard();
            if (sumCard != null) page.addView(sumCard);
            View nfoCard = nfoBackfillCard();
            if (nfoCard != null) page.addView(nfoCard);
            View failCard = failedDirsCard();
            if (failCard != null) page.addView(failCard);
            View contRow = continueRow();
            if (contRow != null) page.addView(contRow);
            View recRow = recentRow();
            if (recRow != null) page.addView(recRow);
            View sp3 = new View(this); page.addView(sp3, new LinearLayout.LayoutParams(-1, 0));
            homeSpacers = new View[]{sp1, sp2, sp3};
            homeAllHeader = sectionHeader("▦ 全部影片", catCounts.getOrDefault("全部", 0));
            page.addView(homeAllHeader);
        } else if (tab == 1) {
            page.addView(sectionHeader("★ 我的收藏", catCounts.getOrDefault("收藏", 0)));
        } else if (tab == 0 && curQuery.isEmpty()) {
            homeAllHeader = sectionHeader(
                    Douban.chartTitle(chartSource(), homeMode), 0);
            page.addView(homeAllHeader);
        }
        homeBuilding = false;
        grid = new GridView(this);
        grid.setNumColumns(gridCols()); grid.setHorizontalSpacing(dp(10)); grid.setVerticalSpacing(dp(10));
        if (isTv()) {
            android.graphics.drawable.StateListDrawable sel =
                    new android.graphics.drawable.StateListDrawable();
            GradientDrawable foc = new GradientDrawable();
            foc.setColor(0x224DA3FF); foc.setStroke(dp(3), ACC);
            foc.setCornerRadius(dp(R_CARD));
            sel.addState(new int[]{android.R.attr.state_focused}, foc);
            sel.addState(new int[]{android.R.attr.state_selected}, foc);
            sel.addState(new int[]{}, new android.graphics.drawable.ColorDrawable(0));
            grid.setSelector(sel);
            grid.setDrawSelectorOnTop(true);
            grid.setFocusable(true);
        } else grid.setSelector(new android.graphics.drawable.ColorDrawable(0x00000000));
        grid.setVerticalScrollBarEnabled(false);
        adapter = new BaseAdapter() {
            public int getCount() {
                return Core.gridWindowEnd(shown.size(), gridWindowStart,
                        Core.GRID_WINDOW) - gridWindowStart;
            }
            public Object getItem(int i) { return shown.get(gridWindowStart + i); }
            public long getItemId(int i) { return gridWindowStart + i; }
            public View getView(int i, View cv, ViewGroup parent) {
                LinearLayout cell, qBox; ImageView iv; TextView tt, sub, badge, wBadge, nBadge, cBadge, rBadge;
                if (cv == null) {
                    cell = new LinearLayout(MainActivity.this);
                    cell.setOrientation(LinearLayout.VERTICAL);
                    cell.setBackground(strokeStateBg(CARD, CARD2, CARD_LINE, R_CARD));
                    cell.setElevation(dp(2));
                    cell.setPadding(dp(8), dp(7), dp(8), dp(7));
                    FrameLayout frame = new FrameLayout(MainActivity.this);
                    iv = new ImageView(MainActivity.this);
                    iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    iv.setBackgroundColor(CARD2);
                    int w = posterW();
                    iv.setLayoutParams(new FrameLayout.LayoutParams(w, w * 3 / 2 + gridPosterDeltaPx));
                    roundClip(iv, R_POSTER);
                    frame.addView(iv);
                    badge = tv("★", T_BODY, STAR);
                    badge.setBackground(roundBg(BADGE_BG, R_PILL));
                    badge.setPadding(dp(6), dp(1), dp(6), dp(1));
                    FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(-2, -2,
                            Gravity.TOP | Gravity.END);
                    blp.setMargins(0, dp(6), dp(6), 0);
                    frame.addView(badge, blp);
                    wBadge = tv("已看", T_CAPTION, Color.WHITE);
                    wBadge.setBackground(roundBg(0xB3000000, R_PILL));
                    wBadge.setPadding(dp(6), dp(1), dp(6), dp(1));
                    FrameLayout.LayoutParams wlp = new FrameLayout.LayoutParams(-2, -2,
                            Gravity.BOTTOM | Gravity.END);
                    wlp.setMargins(0, 0, dp(6), dp(6));
                    frame.addView(wBadge, wlp);
                    nBadge = newBadge();
                    frame.addView(nBadge);
                    cBadge = countBadge("");
                    frame.addView(cBadge);
                    rBadge = tv("", T_CAPTION, Color.WHITE);
                    rBadge.getPaint().setFakeBoldText(true);
                    rBadge.setBackground(gradBg(0xFF1FB6D4, 0xFF7B6CF0, R_PILL));
                    rBadge.setPadding(dp(8), dp(2), dp(8), dp(2));
                    FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(-2, -2,
                            Gravity.BOTTOM | Gravity.START);
                    rlp.setMargins(dp(6), 0, 0, dp(6));
                    frame.addView(rBadge, rlp);
                    qBox = new LinearLayout(MainActivity.this);
                    qBox.setOrientation(LinearLayout.VERTICAL);
                    FrameLayout.LayoutParams qlp = new FrameLayout.LayoutParams(-2, -2,
                            Gravity.TOP | Gravity.START);
                    qlp.setMargins(dp(6), dp(6), 0, 0);
                    frame.addView(qBox, qlp);
                    cell.addView(frame);
                    tt = tv("", T_SMALL, TXT); tt.setSingleLine(true); tt.setMaxLines(1);
                    tt.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    tt.setPadding(0, dp(4), 0, 0);
                    sub = tv("", T_CAPTION, SUB); sub.setSingleLine(true); sub.setMaxLines(1);
                    sub.setPadding(0, dp(1), 0, 0);
                    sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    cell.addView(tt); cell.addView(sub);
                    cell.setTag(new Object[]{iv, tt, sub, badge, wBadge, nBadge, cBadge, qBox, rBadge});
                } else {
                    cell = (LinearLayout) cv;
                    Object[] o = (Object[]) cell.getTag();
                    iv = (ImageView) o[0]; tt = (TextView) o[1];
                    sub = (TextView) o[2]; badge = (TextView) o[3]; wBadge = (TextView) o[4]; nBadge = (TextView) o[5]; cBadge = (TextView) o[6]; qBox = (LinearLayout) o[7]; rBadge = (TextView) o[8];
                }
                Core.Item it = shown.get(gridWindowStart + i);
                int pw = posterW();
                iv.setLayoutParams(new FrameLayout.LayoutParams(pw, pw * 3 / 2 + gridPosterDeltaPx));
                tt.setText(it.title);
                sub.setText((it.year.isEmpty() ? "" : it.year + " · ") + Core.shortCategory(it.category));
                String gb = badgeByUrl.get(it.videoUrl);
                Douban.Entry ce2 = chartByUrl.get(it.videoUrl);
                if (curTab == 0 && homeMode == 2 && ce2 != null)
                    gb = "#" + ce2.rank;
                cBadge.setText(gb == null ? "" : gb);
                cBadge.setVisibility(gb == null || gb.isEmpty() ? View.GONE : View.VISIBLE);
                badge.setVisibility(isFav(it) ? View.VISIBLE : View.GONE);
                wBadge.setVisibility(isWatched(it) ? View.VISIBLE : View.GONE);
                placeNewBadge(nBadge, isFav(it));
                nBadge.setVisibility(isNew(it) || newGroupUrls.contains(it.videoUrl) ? View.VISIBLE : View.GONE);
                double rv = Core.ratingValue(it.rating);
                rBadge.setText(rv > 0 ? "评分:" + it.rating : "");
                rBadge.setVisibility(rv > 0 ? View.VISIBLE : View.GONE);
                fillQualityBadges(qBox, it);
                loadPoster(it, iv);
                return cell;
            }
        };
        grid.setAdapter(adapter);
        grid.setOnScrollListener(new AbsListView.OnScrollListener() {
            public void onScrollStateChanged(AbsListView v, int st) {
                if (st == SCROLL_STATE_IDLE) scheduleRefill(100);
            }
            public void onScroll(AbsListView v, int f, int c, int t) {}
        });
        grid.setOnItemClickListener((p, v, i, id) -> {
            Core.Item selIt = shown.get(gridWindowStart + i);
            homeFocusUrl = selIt.videoUrl; homeFocusIdx = gridWindowStart + i;
            Douban.Entry ce = chartByUrl.get(selIt.videoUrl);
            if (curTab == 0 && Douban.isChartMode(homeMode) && ce != null)
                openChartEntry(ce);
            else showDetail(selIt);
        });
        grid.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> p, View v, int i, long id) {
                if (!isTv()) return;
                int idx = gridWindowStart + i;
                homeFocusIdx = idx;
                if (idx >= 0 && idx < shown.size()) homeFocusUrl = shown.get(idx).videoUrl;
                int want = Core.gridWindowForFocus(shown.size(), gridCols(),
                        Core.GRID_WINDOW, idx, gridWindowStart);
                if (want != gridWindowStart) {
                    gridWindowStart = want;
                    layoutGridWindow();
                    if (adapter != null) adapter.notifyDataSetChanged();
                    final int selPos = idx - gridWindowStart;
                    grid.post(() -> { grid.setSelection(selPos); scrollGridToFocus(idx); });
                    scheduleRefill(120);
                } else scrollGridToFocus(idx);
            }
            public void onNothingSelected(AdapterView<?> p) {}
        });
        grid.setOnItemLongClickListener((p, v, i, id) -> {
            toggleFav(shown.get(gridWindowStart + i)); refresh(); return true;
        });
        // Grid scrolls inside page: give it the remaining height
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(BG);
        page.removeView(grid);
        outer.addView(page);
        gridTopSpacer = new View(this);
        gridBottomSpacer = new View(this);
        outer.addView(gridTopSpacer, new LinearLayout.LayoutParams(-1, 0));
        int gridH = getResources().getDisplayMetrics().heightPixels;
        outer.addView(grid, new LinearLayout.LayoutParams(-1, gridH));
        outer.addView(gridBottomSpacer, new LinearLayout.LayoutParams(-1, 0));
        grid.setClipToPadding(false);
        grid.setPadding(dp(padDp()), dp(2), dp(padDp()), dp(16));
        // Bottom nav sits below the scroll view (not an overlay), so a
        // small bottom margin is enough for the last row to show fully.
        outer.setPadding(0, 0, 0, dp(16));
        sv.setClipToPadding(false);
        sv.setOnScrollChangeListener((v, x, y, ox, oy) -> {
            if (tab == 1) favScrollY = y; else if (homeMode == 1) localScrollY = y; else homeScrollY = y;
            scheduleRefill(200);
            maybeShiftGridWindow(y);
        });
        sv.addView(outer);
        homeSv = sv;
        setContentView(withNav(sv, tab == 1 ? 3 : (homeMode == 1 ? 1 : 0)));
        final int restoreY = tab == 1 ? favScrollY : (homeMode == 1 ? localScrollY : homeScrollY);
        if (restoreY > 0) sv.post(() -> sv.scrollTo(0, restoreY));
        refresh();
        if (isTv()) restoreHomeFocus();
        else if (homeSpacers != null) sv.post(() -> fitHomeFirstScreen(fitToken, 0));
        if (scanning && !scanStatus.isEmpty()) setStatus(scanStatus);
    }

    void scrollGridToFocus(int idx) {
        if (!isTv() || homeSv == null || grid == null || idx < 0) return;
        int cols = gridCols();
        int row = Math.max(0, (idx - gridWindowStart) / cols);
        int y = grid.getTop() + row * gridRowPitch()
                - Math.max(0, homeSv.getHeight() / 3);
        homeSv.smoothScrollTo(0, Math.max(0, y));
    }
    void restoreHomeFocus() {
        if (!isTv() || grid == null || shown.isEmpty()) return;
        int idx = -1;
        if (!homeFocusUrl.isEmpty())
            for (int i = 0; i < shown.size(); i++)
                if (shown.get(i).videoUrl.equals(homeFocusUrl)) { idx = i; break; }
        if (idx < 0) idx = Math.min(Math.max(0, homeFocusIdx), shown.size() - 1);
        int want = Core.gridWindowForFocus(shown.size(), gridCols(),
                Core.GRID_WINDOW, idx, gridWindowStart);
        if (want != gridWindowStart) {
            gridWindowStart = want;
            layoutGridWindow();
            if (adapter != null) adapter.notifyDataSetChanged();
        }
        final int fIdx = idx;
        grid.post(() -> {
            grid.requestFocus();
            grid.setSelection(fIdx - gridWindowStart);
            scrollGridToFocus(fIdx);
        });
    }
    // v0.4.1 first-screen fit: no half card peeking above the bottom nav.
    // Measured on the real layout (any screen height / font scale):
    //  - 全部影片 first row must show whole: if it is cut by a modest
    //    amount, shrink banner/row/grid poster heights to fit it;
    //  - if it is cut by a lot (short screen), push the whole 全部影片
    //    section below the fold instead of showing a sliver;
    //  - if the first row fits but the second row peeks, distribute the
    //    peek height as breathing room in the gaps above so the second
    //    row starts exactly at the fold.
    void fitHomeFirstScreen(int token, int pass) {
        if (token != homeFitToken || homeSv == null || grid == null
                || homeSpacers == null || shown.isEmpty()) return;
        int viewport = homeSv.getHeight();
        if (viewport <= 0 || grid.getChildCount() == 0) {
            if (pass < 3) homeSv.post(() -> fitHomeFirstScreen(token, pass + 1));
            return;
        }
        int rowH = grid.getChildAt(0).getHeight();
        if (rowH <= 0) return;
        gridRowPitchPx = rowH + grid.getVerticalSpacing();
        int gridTop = homePage.getHeight()
                + (gridTopSpacer != null ? gridTopSpacer.getHeight() : 0);
        int firstTop = gridTop + grid.getPaddingTop();
        int firstBottom = firstTop + rowH;
        if (firstBottom > viewport) {
            int deficit = firstBottom - viewport;
            if (deficit <= dp(96) && pass < 2) {
                // Shrink to fit the whole first row (+4dp margin).
                int need = deficit + dp(4);
                int gridCut = Math.min(dp(46), need / 2);
                int hCut = Math.min(dp(46), need - gridCut);
                int rest = need - gridCut - hCut;
                gridPosterDeltaPx -= gridCut;
                gridRowPitchPx = 0; // re-measure on next fit pass
                hPosterHDp = Math.max(84, hPosterHDp - hCut / Math.max(1, dp(1)));
                for (ImageView iv : homeHPosterIvs)
                    iv.setLayoutParams(new FrameLayout.LayoutParams(dp(76), dp(hPosterHDp)));
                if (homeBanner != null && rest > 0) {
                    int cut = Math.min(dp(6), rest);
                    homeBanner.setPadding(homeBanner.getPaddingLeft(),
                            Math.max(dp(3), homeBanner.getPaddingTop() - cut / 2),
                            homeBanner.getPaddingRight(),
                            Math.max(dp(3), homeBanner.getPaddingBottom() - (cut - cut / 2)));
                    rest -= cut;
                }
                layoutGridWindow();
                if (adapter != null) adapter.notifyDataSetChanged();
                homeSv.post(() -> fitHomeFirstScreen(token, 1));
                return;
            }
            // Too short to fit: push 全部影片 section below the fold.
            int headerTop = homeAllHeader != null ? homeAllHeader.getTop() : firstTop;
            int push = viewport - headerTop;
            if (push > dp(2)) distributeHomeSpacer(push);
            return;
        }
        if (shown.size() > gridCols()) {
            int secondTop = firstBottom + grid.getVerticalSpacing();
            int peek = viewport - secondTop;
            if (peek > dp(2)) distributeHomeSpacer(peek);
        }
    }
    // Spread extra height over the three home gaps so alignment to the
    // fold reads as breathing room, not one big blank block.
    void distributeHomeSpacer(int totalPx) {
        if (homeSpacers == null || totalPx <= 0) return;
        int[] weights = {1, 1, 2};
        int done = 0;
        for (int i = 0; i < homeSpacers.length; i++) {
            int h = i == homeSpacers.length - 1 ? totalPx - done
                    : totalPx * weights[i] / 4;
            done += h;
            View sp = homeSpacers[i];
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) sp.getLayoutParams();
            lp.height = Math.max(0, lp.height + h);
            sp.setLayoutParams(lp);
        }
    }
    // ---------- 播放跳过 / 列数 / 隐私锁 settings (v0.4.4) ----------
    boolean pinEnabled() {
        return prefs.getBoolean("pinOn", false)
                && !prefs.getString("pinHash", "").isEmpty();
    }
    // v0.7.15 后台隐藏内容: follows the privacy lock by default
    // (pref hideBg defaults true), switchable in settings.
    boolean hideBgEnabled() {
        return Core.shouldHideBackground(pinEnabled(),
                prefs.getBoolean("hideBg", true));
    }
    void applySecureFlag() {
        try {
            if (hideBgEnabled())
                getWindow().addFlags(
                        WindowManager.LayoutParams.FLAG_SECURE);
            else
                getWindow().clearFlags(
                        WindowManager.LayoutParams.FLAG_SECURE);
        } catch (Throwable ignored) {}
    }
    void showPrivacyCover() {
        if (!hideBgEnabled() || locked || privacyCover != null) return;
        try {
            FrameLayout cover = new FrameLayout(this);
            cover.setBackgroundColor(0xFF0B0B10);
            TextView t = tv("GAOGAO放映厅\n内容已隐藏", T_TITLE, 0xFFFFFFFF);
            t.setGravity(Gravity.CENTER);
            FrameLayout.LayoutParams lp =
                    new FrameLayout.LayoutParams(-2, -2);
            lp.gravity = Gravity.CENTER;
            cover.addView(t, lp);
            cover.setClickable(true);
            ((android.view.ViewGroup) getWindow().getDecorView())
                    .addView(cover, new FrameLayout.LayoutParams(-1, -1));
            privacyCover = cover;
        } catch (Throwable ignored) {}
    }
    void hidePrivacyCover() {
        if (privacyCover == null) return;
        try {
            ((android.view.ViewGroup) privacyCover.getParent())
                    .removeView(privacyCover);
        } catch (Throwable ignored) {}
        privacyCover = null;
    }
    void checkOutroSkip() {
        if (playing == null || player == null || !playerReady || outroTriggered)
            return;
        try {
            if (!player.isPlaying()) return;
            long pos = player.getCurrentPosition();
            long dur = player.getDuration();
            if (!Core.shouldSkipOutro(
                    prefs.getBoolean("skipOutroOn", false) && !skipTempOff,
                    prefs.getInt("skipOutroSec", 0), pos, dur, outroTriggered))
                return;
            outroTriggered = true;
            Core.Item cur = playing;
            prefs.edit().remove("pos_" + md5(cur.videoUrl))
                    .putBoolean("watched_" + md5(cur.videoUrl), true).apply();
            Core.Item nx = sleepAtEnd ? null : nextItem(cur);
            if (nx != null) {
                toast("已跳过片尾，下一集");
                long npos = prefs.getLong("pos_" + md5(nx.videoUrl), 0);
                switchTo(nx, npos > 5000 ? npos : 0);
            } else {
                player.pause();
                toast(sleepAtEnd ? "已跳过片尾（睡眠定时）" : "已跳过片尾，没有下一集了");
                updatePlayUi();
                setControlsVisible(true);
            }
        } catch (Exception ignored) {}
    }
    LinearLayout playSkipCard() {
        LinearLayout card = cardBox();
        TextView t = sectionTitle("播放与海报墙");
        t.setPadding(dp(2), 0, 0, dp(8)); card.addView(t);
        Button bIntro = btn("");
        Button bOutro = btn("");
        Button bCols = btn("");
        Button bSplash = btn("");
        Button bLocalArt = btn("");
        Button bDiag = btn("");
        Runnable upd = () -> {
            bSplash.setText("开机画面：" + (prefs.getBoolean("splashOn", true)
                    ? "开（4 秒 · 点按可跳过）" : "关") + " · 点按开关");
            bIntro.setText("跳过片头：" + (prefs.getBoolean("skipIntroOn", false)
                    ? "开（" + prefs.getInt("skipIntroSec", 0) + " 秒）" : "关")
                    + " · 点按开关");
            bOutro.setText("跳过片尾：" + (prefs.getBoolean("skipOutroOn", false)
                    ? "开（最后 " + prefs.getInt("skipOutroSec", 0) + " 秒）" : "关")
                    + " · 点按开关");
            bCols.setText("海报墙列数：" + gridCols() + " 列 · 点按切换 2/3/4");
            bDiag.setText("播放诊断行：" + (prefs.getBoolean("playDiagOn", false)
                    ? "开（编码/分辨率/解码器）" : "关") + " · 点按开关");
            bLocalArt.setText("本地海报优先：" + (prefs.getBoolean("localArtFirst", true)
                    ? "开（poster/backdrop/logo 用你自己的）" : "关（在线优先，无在线仍用本地）")
                    + " · 点按开关");
        };
        for (Button b : new Button[]{bIntro, bOutro, bCols, bSplash, bLocalArt, bDiag})
            b.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H)));
        bSplash.setOnClickListener(v -> {
            boolean on = !prefs.getBoolean("splashOn", true);
            prefs.edit().putBoolean("splashOn", on).apply();
            upd.run();
            toast(on ? "开机画面已开，下次冷启动生效" : "开机画面已关");
        });
        bLocalArt.setOnClickListener(v -> {
            boolean on = !prefs.getBoolean("localArtFirst", true);
            prefs.edit().putBoolean("localArtFirst", on).apply();
            upd.run();
            toast(on ? "本地海报优先已开，详情头图先用 backdrop/fanart"
                    : "已关：在线优先，本地库无在线图仍用你自己的");
        });
        bIntro.setOnClickListener(v -> {
            prefs.edit().putBoolean("skipIntroOn",
                    !prefs.getBoolean("skipIntroOn", false)).apply();
            upd.run();
        });
        bOutro.setOnClickListener(v -> {
            prefs.edit().putBoolean("skipOutroOn",
                    !prefs.getBoolean("skipOutroOn", false)).apply();
            upd.run();
        });
        bCols.setOnClickListener(v -> {
            int next = gridCols() >= 4 ? 2 : gridCols() + 1;
            prefs.edit().putInt("gridCols", next).apply();
            upd.run();
            toast("海报墙 " + next + " 列，首页/收藏生效");
        });
        card.addView(bIntro);
        card.addView(bOutro);
        LinearLayout secRow = new LinearLayout(this);
        secRow.setOrientation(LinearLayout.HORIZONTAL);
        EditText introSec = field("片头秒数",
                String.valueOf(prefs.getInt("skipIntroSec", 0)), false);
        introSec.setInputType(InputType.TYPE_CLASS_NUMBER);
        EditText outroSec = field("片尾秒数",
                String.valueOf(prefs.getInt("skipOutroSec", 0)), false);
        outroSec.setInputType(InputType.TYPE_CLASS_NUMBER);
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, dp(FIELD_H), 1);
        half.setMargins(0, dp(4), dp(8), dp(4));
        introSec.setLayoutParams(half);
        LinearLayout.LayoutParams half2 = new LinearLayout.LayoutParams(0, dp(FIELD_H), 1);
        half2.setMargins(0, dp(4), 0, dp(4));
        outroSec.setLayoutParams(half2);
        secRow.addView(introSec); secRow.addView(outroSec);
        card.addView(secRow);
        Button bSaveSec = btn("保存片头/片尾秒数");
        bSaveSec.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H)));
        bSaveSec.setOnClickListener(v -> {
            int a = parseSec(introSec.getText().toString());
            int b = parseSec(outroSec.getText().toString());
            prefs.edit().putInt("skipIntroSec", a).putInt("skipOutroSec", b).apply();
            upd.run();
            toast("已保存：片头 " + a + " 秒 · 片尾 " + b + " 秒");
        });
        card.addView(bSaveSec);
        bDiag.setOnClickListener(v -> {
            boolean on = !prefs.getBoolean("playDiagOn", false);
            prefs.edit().putBoolean("playDiagOn", on).apply();
            upd.run();
            toast(on ? "播放诊断行已开，播放页左上显示" : "播放诊断行已关");
        });
        card.addView(bCols);
        card.addView(bLocalArt);
        card.addView(bDiag);
        card.addView(bSplash);
        TextView tip = tv("默认关闭，设好秒数再打开开关；续播已过片头不会重复跳，"
                + "播放页「更多」里可临时开关。", T_SMALL, SUB);
        tip.setPadding(dp(2), dp(6), dp(2), 0);
        card.addView(tip);
        upd.run();
        return card;
    }
    int parseSec(String s) {
        try {
            int v = Integer.parseInt(s.trim());
            return Math.max(0, Math.min(3600, v));
        } catch (Exception e) { return 0; }
    }
    LinearLayout privacyCard() {
        LinearLayout card = cardBox();
        TextView t = sectionTitle("隐私锁");
        t.setPadding(dp(2), 0, 0, dp(8)); card.addView(t);
        TextView st = tv(pinEnabled()
                ? "已开启：冷启动、退出再进入需输密码或指纹"
                : "未开启", T_SMALL, SUB);
        card.addView(st);
        if (!pinEnabled()) {
            Button bOn = btn("开启隐私锁（设 4-6 位 PIN）");
            bOn.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H)));
            bOn.setOnClickListener(v -> new AlertDialog.Builder(this)
                    .setTitle("开启隐私锁")
                    .setMessage("忘记 PIN 只能清除应用数据才能进，"
                            + "会丢片源设置和已扫索引。确定开启？")
                    .setPositiveButton("确定", (d, w) -> setPinFlow())
                    .setNegativeButton("取消", null)
                    .show());
            card.addView(bOn);
        } else {
            Button bBio = btn("");
            bBio.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H)));
            Runnable bioUpd = () -> bBio.setText("指纹解锁："
                    + (!bioAvailable() ? "本机不可用（无指纹/未录入），用密码"
                    : prefs.getBoolean("bioOn", true) ? "开 · 点按关闭" : "关 · 点按开启"));
            bioUpd.run();
            bBio.setOnClickListener(v -> {
                if (!bioAvailable()) { toast("本机指纹不可用，先在系统设置录指纹"); return; }
                boolean on = !prefs.getBoolean("bioOn", true);
                prefs.edit().putBoolean("bioOn", on).apply();
                bioUpd.run();
                toast(on ? "指纹解锁已开" : "指纹解锁已关，只输密码");
            });
            card.addView(bBio);
            Button bHide = btn("");
            bHide.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H)));
            Runnable hideUpd = () -> bHide.setText("后台隐藏内容："
                    + (prefs.getBoolean("hideBg", true)
                    ? "开 · 点按关闭" : "关 · 点按开启"));
            hideUpd.run();
            bHide.setOnClickListener(v -> {
                boolean on = !prefs.getBoolean("hideBg", true);
                prefs.edit().putBoolean("hideBg", on).apply();
                applySecureFlag();
                hideUpd.run();
                toast(on ? "后台隐藏已开：最近任务不露海报标题，截屏也被挡"
                        : "后台隐藏已关");
            });
            card.addView(bHide);
            TextView hideTip = tv("开着时切后台/最近任务缩略图不露海报和标题，"
                    + "回来先锁屏；代价是应用内截屏也会被挡。", T_SMALL, SUB);
            hideTip.setPadding(dp(2), dp(2), dp(2), dp(6));
            card.addView(hideTip);
            Button bChange = btn("修改 PIN（需验旧 PIN）");
            bChange.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H)));
            bChange.setOnClickListener(v -> pinPrompt("验证旧 PIN", pin -> {
                if (verifyPinInput(pin)) setPinFlow();
                else toast("PIN 不对");
            }));
            card.addView(bChange);
            Button bOff = btn("关闭隐私锁（需验 PIN）");
            bOff.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H)));
            bOff.setOnClickListener(v -> pinPrompt("验证 PIN", pin -> {
                if (verifyPinInput(pin)) {
                    prefs.edit().putBoolean("pinOn", false)
                            .remove("pinHash").remove("pinSalt").remove("bioOn")
                            .remove("hideBg").apply();
                    applySecureFlag();
                    toast("隐私锁已关闭");
                    showSettingsPage();
                } else toast("PIN 不对");
            }));
            card.addView(bOff);
        }
        return card;
    }
    boolean verifyPinInput(String pin) {
        return Core.verifyPin(pin, prefs.getString("pinSalt", ""),
                prefs.getString("pinHash", ""));
    }
    void setPinFlow() {
        pinPrompt("设置 PIN（4-6 位数字）", pin1 -> {
            if (!Core.validPin(pin1)) { toast("PIN 要 4-6 位数字"); return; }
            pinPrompt("再输一次确认", pin2 -> {
                if (!pin1.equals(pin2)) { toast("两次 PIN 不一致"); return; }
                byte[] salt = new byte[16];
                new java.security.SecureRandom().nextBytes(salt);
                StringBuilder sb = new StringBuilder();
                for (byte b : salt) sb.append(String.format("%02x", b & 0xFF));
                prefs.edit().putBoolean("pinOn", true).putBoolean("bioOn", true)
                        .putString("pinSalt", sb.toString())
                        .putString("pinHash", Core.pinHash(pin1, sb.toString()))
                        .apply();
                applySecureFlag();
                toast("隐私锁已开启，后台隐藏默认开");
                showSettingsPage();
            });
        });
    }
    void pinPrompt(String title, java.util.function.Consumer<String> cb) {
        EditText e = field("PIN", "", true);
        e.setInputType(InputType.TYPE_CLASS_NUMBER
                | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setPadding(dp(20), dp(12), dp(20), dp(4));
        wrap.addView(e);
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(title).setView(wrap)
                .setPositiveButton("确定", (d, w) -> cb.accept(e.getText().toString().trim()))
                .setNegativeButton("取消", null)
                .create();
        dlg.show();
        if (dlg.getWindow() != null)
            dlg.getWindow().setBackgroundDrawable(strokeBg(CARD, CARD_LINE, R_CARD));
    }
    void unlockApp() {
        locked = false;
        connProbePending = true; // v0.7.16: re-probe after unlock
        lockScreenVisible = false;
        backgroundAt = 0;
        showHome(curTab == 3 ? 1 : 0);
        maybeResumePendingInstall();
    }
    boolean bioAvailable() {
        try {
            if (Build.VERSION.SDK_INT < 28) return false;
            if (!getPackageManager().hasSystemFeature(
                    PackageManager.FEATURE_FINGERPRINT)) return false;
            if (Build.VERSION.SDK_INT >= 30) {
                BiometricManager bm = getSystemService(BiometricManager.class);
                return bm != null && bm.canAuthenticate(
                        BiometricManager.Authenticators.BIOMETRIC_WEAK)
                        == BiometricManager.BIOMETRIC_SUCCESS;
            }
            if (Build.VERSION.SDK_INT >= 29) {
                BiometricManager bm = getSystemService(BiometricManager.class);
                return bm != null && bm.canAuthenticate()
                        == BiometricManager.BIOMETRIC_SUCCESS;
            }
            return true; // API 28: prompt exists, hardware checked above
        } catch (Throwable t) { return false; }
    }
    boolean bioEnabled() {
        return pinEnabled() && prefs.getBoolean("bioOn", true) && bioAvailable();
    }
    void promptFingerprint() {
        if (!locked || bioPromptActive || !bioEnabled()) return;
        if (!activityResumed) { ui.postDelayed(() -> promptFingerprint(), 400); return; }
        try {
            bioPromptActive = true;
            java.util.concurrent.Executor exec = cmd -> ui.post(cmd);
            BiometricPrompt prompt = new BiometricPrompt.Builder(this)
                    .setTitle("GAOGAO放映厅")
                    .setSubtitle("指纹解锁，或点输密码")
                    .setNegativeButton("输密码", exec, (d, w) -> bioPromptActive = false)
                    .build();
            prompt.authenticate(new CancellationSignal(), exec,
                    new BiometricPrompt.AuthenticationCallback() {
                @Override public void onAuthenticationSucceeded(
                        BiometricPrompt.AuthenticationResult r) {
                    bioPromptActive = false;
                    if (locked) unlockApp();
                }
                @Override public void onAuthenticationError(int code, CharSequence msg) {
                    bioPromptActive = false;
                    if (code != 13 /* negative button */
                            && code != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED
                            && code != BiometricPrompt.BIOMETRIC_ERROR_CANCELED)
                        toast("指纹没通过，输密码吧");
                }
                @Override public void onAuthenticationFailed() {
                    toast("指纹不对，再试一次");
                }
            });
        } catch (Throwable t) {
            bioPromptActive = false;
        }
    }
    // Velo-style lock screen (layout only, user reference 2026-12-21):
    // dark, app icon + name, PIN dots, big numeric keypad, bottom
    // note + entered count + forgot-password, plus a fingerprint key.
    void showLockScreen() {
        stopVideo();
        lockScreenVisible = true;
        final StringBuilder pin = new StringBuilder();
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(36), dp(36), dp(36), dp(24));
        ImageView icon = new ImageView(this);
        try { icon.setImageDrawable(getApplicationInfo().loadIcon(getPackageManager())); }
        catch (Throwable ignored) {}
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(72), dp(72));
        ilp.gravity = Gravity.CENTER_HORIZONTAL;
        icon.setLayoutParams(ilp);
        root.addView(icon);
        TextView t = tv("GAOGAO放映厅", T_TITLE, TXT);
        t.getPaint().setFakeBoldText(true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(12), 0, 0);
        root.addView(t);
        TextView sub = tv(bioEnabled() ? "输入密码或指纹解锁" : "输入密码解锁",
                T_SMALL, SUB);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(6), 0, dp(20));
        root.addView(sub);
        LinearLayout dots = new LinearLayout(this);
        dots.setOrientation(LinearLayout.HORIZONTAL);
        dots.setGravity(Gravity.CENTER);
        root.addView(dots);
        TextView entered = tv("已输入 0 位", T_CAPTION, FAINT);
        entered.setGravity(Gravity.CENTER);
        entered.setPadding(0, dp(12), 0, dp(18));
        root.addView(entered);
        Runnable drawDots = () -> {
            dots.removeAllViews();
            int n = Math.max(4, pin.length());
            for (int i = 0; i < n; i++) {
                TextView d = tv(i < pin.length() ? "●" : "○", 20,
                        i < pin.length() ? TXT : FAINT);
                d.setPadding(dp(7), 0, dp(7), 0);
                dots.addView(d);
            }
            entered.setText("已输入 " + pin.length() + " 位");
        };
        drawDots.run();
        String[] keys = {"1","2","3","4","5","6","7","8","9","指纹","0","⌫"};
        for (int row = 0; row < 4; row++) {
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(Gravity.CENTER);
            for (int col = 0; col < 3; col++) {
                String k = keys[row * 3 + col];
                Button b = btn(k);
                b.setTextSize(k.length() > 1 ? 15 : 24);
                b.setBackground(strokeBg(CARD2, CARD_LINE, R_PILL));
                LinearLayout.LayoutParams blp =
                        new LinearLayout.LayoutParams(dp(76), dp(76));
                blp.setMargins(dp(10), dp(7), dp(10), dp(7));
                b.setLayoutParams(blp);
                if (k.equals("指纹")) {
                    b.setEnabled(bioEnabled());
                    b.setAlpha(bioEnabled() ? 1f : 0.35f);
                    b.setOnClickListener(v -> promptFingerprint());
                } else if (k.equals("⌫")) {
                    b.setOnClickListener(v -> {
                        if (pin.length() > 0) pin.deleteCharAt(pin.length() - 1);
                        drawDots.run();
                    });
                } else {
                    b.setOnClickListener(v -> {
                        if (pin.length() >= 6) return;
                        pin.append(k);
                        drawDots.run();
                        if (pin.length() >= 4 && verifyPinInput(pin.toString())) {
                            unlockApp();
                        } else if (pin.length() >= 6) {
                            pin.setLength(0);
                            drawDots.run();
                            toast("密码不对");
                        }
                    });
                }
                r.addView(b);
            }
            root.addView(r);
        }
        TextView forgot = tv("忘记密码", T_SMALL, ACC);
        forgot.setGravity(Gravity.CENTER);
        forgot.setPadding(0, dp(20), 0, dp(6));
        forgot.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("忘记密码")
                .setMessage("只能在系统设置里清除应用数据才能进，"
                        + "会丢片源设置和已扫索引。")
                .setPositiveButton("知道了", null).show());
        root.addView(forgot);
        TextView tip = tv("退出再进入需解锁；指纹不可用时输密码。",
                T_CAPTION, FAINT);
        tip.setGravity(Gravity.CENTER);
        root.addView(tip);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.addView(root);
        setContentView(scroll);
        focusFirst(root);
        if (bioEnabled()) ui.postDelayed(() -> promptFingerprint(), 400);
    }

    // ---------- Plugin architecture phase 1 (v0.7.21) ----------
    void loadPluginState() {
        for (String id : new String[]{Plugin.ID_PY, Plugin.ID_JS, Plugin.ID_JAR})
            Plugin.setRuntimeEnabled(id,
                    !prefs.getBoolean("plugin_off_" + id, false));
    }
    String deviceAbi() {
        String[] abis = android.os.Build.SUPPORTED_ABIS;
        return abis != null && abis.length > 0 ? abis[0] : "";
    }
    View pluginCard() {
        LinearLayout card = cardBox();
        TextView t = sectionTitle("插件管理");
        t.setPadding(dp(2), 0, 0, dp(4)); card.addView(t);
        TextView sub = tv("宿主 API " + Plugin.HOST_API + " · 本机 "
                + deviceAbi() + "。本地片库和在线源是核心，不能停；"
                + "三个运行时可停，停了对应源在在线页会锁住、不会运行。",
                T_SMALL, SUB);
        sub.setLineSpacing(dp(3), 1.1f);
        sub.setPadding(dp(2), 0, dp(2), dp(8));
        card.addView(sub);
        Plugin.Registry reg = Plugin.builtinRegistry(APP_VERSION);
        for (Plugin.Manifest m : reg.plugins()) {
            boolean on = Plugin.runtimeEnabled(m.id);
            String compat = Plugin.compatError(m, Plugin.HOST_API,
                    deviceAbi(), android.os.Build.VERSION.SDK_INT);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView info = tv((on ? "● " : "○ ") + m.name + " v" + m.version
                    + (m.core ? " · 核心" : " · 运行时")
                    + "\n" + m.description
                    + (compat.isEmpty() ? "" : "\n⚠ " + compat),
                    T_SMALL, on ? TXT : SUB);
            info.setLineSpacing(dp(3), 1.1f);
            info.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
            info.setPadding(dp(2), dp(6), dp(6), dp(6));
            row.addView(info);
            if (m.canDisable()) {
                CheckBox sw = new CheckBox(this);
                sw.setText(on ? "开" : "关");
                sw.setChecked(on);
                sw.setOnCheckedChangeListener((v, checked) -> {
                    prefs.edit().putBoolean("plugin_off_" + m.id, !checked).apply();
                    Plugin.setRuntimeEnabled(m.id, checked);
                    toast(m.name + (checked ? " 已开启" : " 已停用，对应源已锁"));
                    showSettingsPage();
                });
                row.addView(sw);
            } else {
                TextView core = tv("核心\n不可停", T_CAPTION, FAINT);
                core.setGravity(Gravity.CENTER);
                row.addView(core);
            }
            card.addView(row);
        }
        // External plugin manifest/catalog validation entry point:
        // protocol is wired (parse + compat + checksum format),
        // downloading/loading external code is not enabled yet.
        TextView extTip = tv("外部插件：粘贴插件清单或 catalog JSON 可先校验"
                + "兼容性（宿主 API / 架构 / sha256）；外部代码下载加载还没开放。",
                T_CAPTION, FAINT);
        extTip.setLineSpacing(dp(3), 1.1f);
        extTip.setPadding(dp(2), dp(10), dp(2), dp(4));
        card.addView(extTip);
        EditText extField = field("粘贴清单 / catalog JSON", "", false);
        extField.setSingleLine(false);
        extField.setMinLines(2);
        card.addView(extField);
        TextView extStatus = tv("", T_SMALL, SUB);
        extStatus.setLineSpacing(dp(3), 1.1f);
        extStatus.setPadding(dp(2), dp(4), dp(2), dp(4));
        extStatus.setTextIsSelectable(true);
        Button bValidate = btn("校验外部插件清单");
        bValidate.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H)));
        bValidate.setOnClickListener(v -> {
            String json = extField.getText().toString().trim();
            if (json.isEmpty()) { toast("先粘贴 JSON"); return; }
            if (json.contains("\"entries\"")) {
                List<String> skipped = new ArrayList<>();
                List<Plugin.Manifest> ok = Plugin.parseCatalog(json,
                        Plugin.HOST_API, deviceAbi(),
                        android.os.Build.VERSION.SDK_INT, skipped);
                StringBuilder sb = new StringBuilder();
                for (Plugin.Manifest m : ok)
                    sb.append("✓ ").append(m.name).append(" v")
                      .append(m.version).append("（").append(m.abi)
                      .append("）兼容，可装\n");
                for (String s : skipped) sb.append("✗ ").append(s).append("\n");
                if (sb.length() == 0) sb.append("catalog 里没有插件条目");
                extStatus.setText(sb.toString().trim());
            } else {
                Plugin.Manifest m = Plugin.parseManifest(json);
                if (m == null) { extStatus.setText("✗ 不是合法的清单 JSON"); return; }
                String err = Plugin.compatError(m, Plugin.HOST_API,
                        deviceAbi(), android.os.Build.VERSION.SDK_INT);
                extStatus.setText(err.isEmpty()
                        ? "✓ " + m.name + " v" + m.version + "（" + m.abi
                          + "）兼容，清单校验通过；下载加载还没开放"
                        : "✗ " + m.name + "：" + err);
            }
        });
        card.addView(bValidate);
        card.addView(extStatus);
        return card;
    }

    // ---------- In-app update via GitHub Releases (v0.4.15) ----------
    View updateCard() {
        LinearLayout card = cardBox();
        TextView t = sectionTitle("软件更新");
        t.setPadding(dp(2), 0, 0, dp(8)); card.addView(t);
        TextView sub = tv("当前版本 v" + APP_VERSION
                + "。新版发在 GitHub，点检查更新就能下载覆盖安装，"
                + "设置、已扫索引、收藏和进度都保留。", T_SMALL, SUB);
        sub.setLineSpacing(dp(3), 1.1f);
        sub.setPadding(dp(2), 0, dp(2), dp(4));
        card.addView(sub);
        String lastLine = prefs == null ? ""
                : prefs.getString("update_line", "");
        TextView lineTv = tv("下载线路：自动竞速（GitHub直连+加速镜像，"
                + "失败自动切换，装前校验签名）"
                + (lastLine.isEmpty() ? "" : "\n上次走：" + lastLine),
                T_CAPTION, FAINT);
        lineTv.setLineSpacing(dp(3), 1.1f);
        lineTv.setPadding(dp(2), 0, dp(2), dp(8));
        card.addView(lineTv);
        final TextView status = tv(updateStatus, T_SMALL, SUB);
        updateStatusTv = status;
        status.setLineSpacing(dp(3), 1.1f);
        status.setPadding(dp(2), 0, dp(2), dp(8));
        status.setTextIsSelectable(true);
        status.setVisibility(updateStatus.isEmpty() ? View.GONE : View.VISIBLE);
        card.addView(status);
        Button bCheck = btn(updateBusy ? "处理中…" : "⟳ 检查更新");
        bCheck.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H)));
        bCheck.setEnabled(!updateBusy);
        bCheck.setOnClickListener(v -> checkUpdate());
        card.addView(bCheck);
        if (pendingRelease != null && !updateBusy) {
            Button bDl = btnPrimary("⬇ 下载并安装 v"
                    + pendingRelease.tag.replaceFirst("^[vV]", ""));
            bDl.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H_PRIMARY)));
            bDl.setOnClickListener(v -> downloadAndInstall(pendingRelease));
            card.addView(bDl);
        }
        if (downloadedApk != null && downloadedApk.isFile() && !updateBusy) {
            Button bRetry = btnPrimary("↻ 重试安装（已下载，不用重下）");
            bRetry.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H_PRIMARY)));
            bRetry.setOnClickListener(v -> launchInstaller(downloadedApk));
            card.addView(bRetry);
            Button bOpen = btn("打开已下载的安装包（" + downloadedApk.getName() + "）");
            bOpen.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H)));
            bOpen.setOnClickListener(v -> openDownloadedApk());
            card.addView(bOpen);
        }
        Button bCopy = btn("复制下载页链接");
        bCopy.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H)));
        bCopy.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager)
                    getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("update", UPDATE_PAGE));
                toast("下载页链接已复制");
            }
        });
        card.addView(bCopy);
        TextView link = tv(UPDATE_PAGE, T_CAPTION, FAINT);
        link.setPadding(dp(2), dp(6), dp(2), 0);
        link.setTextIsSelectable(true);
        card.addView(link);
        return card;
    }
    void setUpdateStatus(String msg) { setUpdateStatus(msg, false); }
    // rebuild=true when buttons must change (busy/new-version state);
    // plain status/progress updates only touch the TextView so the
    // settings scroll position survives.
    void setUpdateStatus(String msg, boolean rebuild) {
        updateStatus = msg;
        ui.post(() -> {
            if (rebuild) { if (curTab == 4) showSettingsPage(); }
            else if (updateStatusTv != null && updateStatusTv.isAttachedToWindow()) {
                updateStatusTv.setText(updateStatus);
                updateStatusTv.setVisibility(
                        updateStatus.isEmpty() ? View.GONE : View.VISIBLE);
            }
        });
    }
    void checkUpdate() {
        if (updateBusy) return;
        updateBusy = true;
        setUpdateStatus("正在检查更新…", true);
        pool.execute(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection)
                        new URL(UPDATE_API).openConnection();
                c.setConnectTimeout(10000); c.setReadTimeout(15000);
                c.setRequestProperty("Accept", "application/vnd.github+json");
                c.setRequestProperty("User-Agent", "GaodaPosterWall/" + APP_VERSION);
                int code = c.getResponseCode();
                if (code != 200) {
                    updateBusy = false;
                    setUpdateStatus(Core.updateHttpErrorText(code)
                            + "\n也可以复制下面的下载页链接，浏览器打开手动下载。", true);
                    return;
                }
                String json = readAll(c.getInputStream(), 2_000_000);
                Core.ReleaseInfo r = Core.parseReleaseJson(json);
                updateBusy = false;
                if (r == null) {
                    setUpdateStatus("没读懂 GitHub 的返回，稍后再试，"
                            + "或复制下载页链接手动下载。", true);
                    return;
                }
                if (!Core.isNewerVersion(APP_VERSION, r.tag)) {
                    pendingRelease = null;
                    setUpdateStatus("已是最新版 v" + APP_VERSION
                            + "（GitHub 最新 " + r.tag + "）。", true);
                    return;
                }
                if (r.apkUrl.isEmpty()) {
                    pendingRelease = null;
                    setUpdateStatus("有新版 " + r.tag + "，但没找到 APK 附件，"
                            + "复制下载页链接手动看看。", true);
                    return;
                }
                pendingRelease = r;
                String notes = r.notes.isEmpty() ? "" : "\n更新说明：\n" + r.notes;
                if (notes.length() > 600) notes = notes.substring(0, 600) + "…";
                setUpdateStatus("有新版 " + r.tag
                        + (r.apkSize > 0 ? "（" + fmtBytes(r.apkSize) + "）" : "")
                        + "，点「下载并安装」。" + notes, true);
            } catch (Exception e) {
                updateBusy = false;
                setUpdateStatus("检查更新失败：连不上 GitHub（国内直连可能慢）。"
                        + "\n复制下面的下载页链接，浏览器打开手动下载也行。", true);
            }
        });
    }
    // Open a URL following redirects manually (mirror prefixes 302 to
    // the real asset). Returns a connected 200/206 connection.
    HttpURLConnection openFollow(String url, int connectMs, int readMs,
            String range) throws Exception {
        String u = url;
        for (int hop = 0; hop < 6; hop++) {
            HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
            c.setConnectTimeout(connectMs); c.setReadTimeout(readMs);
            c.setInstanceFollowRedirects(false);
            c.setRequestProperty("User-Agent", "GaodaPosterWall/" + APP_VERSION);
            if (range != null) c.setRequestProperty("Range", range);
            int code = c.getResponseCode();
            if (code == 301 || code == 302 || code == 303
                    || code == 307 || code == 308) {
                String loc = c.getHeaderField("Location");
                c.disconnect();
                if (loc == null || loc.isEmpty())
                    throw new java.io.IOException("redirect without location");
                u = new URL(new URL(u), loc).toString();
                continue;
            }
            if (code != 200 && code != 206) {
                c.disconnect();
                throw new java.io.IOException("HTTP " + code);
            }
            return c;
        }
        throw new java.io.IOException("too many redirects");
    }
    // Race mirrors: probe first 32KB of each in parallel, fastest first;
    // unreachable lines go last (still tried as fallback).
    java.util.List<String[]> raceMirrors(java.util.List<String[]> cands) {
        if (cands.size() <= 1) return cands;
        final long[] ms = new long[cands.size()];
        java.util.Arrays.fill(ms, Long.MAX_VALUE);
        ExecutorService race = Executors.newFixedThreadPool(cands.size());
        java.util.List<java.util.concurrent.Future<?>> futs =
                new java.util.ArrayList<>();
        for (int i = 0; i < cands.size(); i++) {
            final int idx = i;
            futs.add(race.submit(() -> {
                long t0 = System.currentTimeMillis();
                try {
                    HttpURLConnection c = openFollow(cands.get(idx)[1],
                            6000, 8000, "bytes=0-32767");
                    try (InputStream in = c.getInputStream()) {
                        byte[] buf = new byte[8192]; int n, got = 0;
                        int b0 = in.read(), b1 = in.read();
                        if (b0 != 'P' || b1 != 'K')
                            throw new java.io.IOException("not apk");
                        got = 2;
                        while (got < 32768 && (n = in.read(buf)) > 0) got += n;
                    } finally { c.disconnect(); }
                    ms[idx] = Math.max(1, System.currentTimeMillis() - t0);
                } catch (Exception e) { ms[idx] = Long.MAX_VALUE; }
                return null;
            }));
        }
        for (java.util.concurrent.Future<?> f : futs) {
            try { f.get(12, java.util.concurrent.TimeUnit.SECONDS); }
            catch (Exception e) { /* probe timeout: line stays last */ }
        }
        race.shutdownNow();
        Integer[] order = new Integer[cands.size()];
        for (int i = 0; i < order.length; i++) order[i] = i;
        java.util.Arrays.sort(order, (a, b) -> Long.compare(ms[a], ms[b]));
        java.util.List<String[]> out = new java.util.ArrayList<>();
        for (int i : order) out.add(cands.get(i));
        return out;
    }
    // Verify a downloaded APK before install: package name must be ours
    // and signing certificate must match the running app, so an
    // untrusted mirror cannot swap the package.
    boolean verifyApkSignature(File f) {
        try {
            android.content.pm.PackageManager pm = getPackageManager();
            int flags = android.os.Build.VERSION.SDK_INT >= 28
                    ? android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES
                    : android.content.pm.PackageManager.GET_SIGNATURES;
            android.content.pm.PackageInfo cur =
                    pm.getPackageInfo(getPackageName(), flags);
            android.content.pm.PackageInfo arc =
                    pm.getPackageArchiveInfo(f.getAbsolutePath(), flags);
            if (arc == null || !getPackageName().equals(arc.packageName))
                return false;
            java.util.Set<String> a = certSet(cur), b = certSet(arc);
            return !a.isEmpty() && a.equals(b);
        } catch (Exception e) { return false; }
    }
    java.util.Set<String> certSet(android.content.pm.PackageInfo pi) {
        java.util.Set<String> out = new java.util.HashSet<>();
        try {
            if (android.os.Build.VERSION.SDK_INT >= 28
                    && pi.signingInfo != null) {
                android.content.pm.Signature[] sigs =
                        pi.signingInfo.getApkContentsSigners();
                if (sigs != null) for (android.content.pm.Signature sg : sigs)
                    out.add(sg.toCharsString());
            } else if (pi.signatures != null) {
                for (android.content.pm.Signature sg : pi.signatures)
                    out.add(sg.toCharsString());
            }
        } catch (Exception e) { /* empty set fails verification */ }
        return out;
    }
    File updateApkFile(Core.ReleaseInfo r) {
        // Fixed .apk filename (never .bin): gaogao-poster-wall-<tag>.apk
        String safeTag = r.tag.replaceAll("[^A-Za-z0-9._-]", "_");
        return new File(ApkProvider.updateDir(this),
                "gaogao-poster-wall-" + safeTag + ".apk");
    }
    void downloadAndInstall(Core.ReleaseInfo r) {
        if (updateBusy || installInFlight || r == null || r.apkUrl.isEmpty()) return;
        // Already downloaded + verified: install directly, no re-download.
        File existing = updateApkFile(r);
        if (Core.reuseDownloadedApk(existing.length(), r.apkSize)
                && verifyApkSignature(existing)) {
            downloadedApk = existing;
            launchInstaller(existing);
            return;
        }
        if (!getPackageManager().canRequestPackageInstalls()) {
            // Guide to settings; on return we continue automatically.
            awaitingInstallPerm = true;
            permPendingRelease = r;
            setUpdateStatus("先在系统设置里允许「GAOGAO放映厅」安装未知应用，"
                    + "回来会自动继续，不用重新点。", true);
            try {
                startActivity(new Intent(
                        android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception e) {
                awaitingInstallPerm = false;
                toast("打开系统设置失败，请手动允许安装未知应用");
            }
            return;
        }
        updateBusy = true;
        setUpdateStatus("正在测速选线路…", true);
        pool.execute(() -> {
            File out = updateApkFile(r);
            File dir = out.getParentFile();
            File part = new File(dir, out.getName() + ".part");
            java.util.List<String[]> lines =
                    raceMirrors(Core.mirrorCandidates(r.apkUrl));
            String lastErr = "";
            for (int li = 0; li < lines.size(); li++) {
                String lineName = lines.get(li)[0];
                try {
                    setUpdateStatus("正在下载 " + r.tag + "（" + lineName
                            + (lines.size() > 1
                                    ? "，线路 " + (li + 1) + "/" + lines.size()
                                    : "") + "）…");
                    HttpURLConnection c = openFollow(lines.get(li)[1],
                            12000, 20000, null);
                    long total = c.getContentLengthLong();
                    if (total <= 0) total = r.apkSize;
                    long done = 0, lastUi = 0, t0 = System.currentTimeMillis();
                    try (InputStream in = c.getInputStream();
                         FileOutputStream fos = new FileOutputStream(part)) {
                        byte[] buf = new byte[65536]; int n;
                        while ((n = in.read(buf)) > 0) {
                            fos.write(buf, 0, n);
                            done += n;
                            long now = System.currentTimeMillis();
                            if (now - lastUi > 400) {
                                lastUi = now;
                                final long d = done, tt = total;
                                long secs = Math.max(1, (now - t0) / 1000);
                                setUpdateStatus("正在下载 " + r.tag + "（"
                                        + lineName + "）："
                                        + fmtBytes(d)
                                        + (tt > 0 ? " / " + fmtBytes(tt)
                                                + "（" + (d * 100 / tt) + "%）"
                                                : "")
                                        + " · " + fmtBytes(d / secs) + "/s");
                            }
                        }
                    } finally { c.disconnect(); }
                    if (done <= 0 || part.length() <= 0)
                        throw new java.io.IOException("empty download");
                    if (r.apkSize > 0 && done != r.apkSize)
                        throw new java.io.IOException(
                                "size mismatch " + done + "/" + r.apkSize);
                    if (total > 0 && done != total)
                        throw new java.io.IOException(
                                "size mismatch " + done + "/" + total);
                    try (FileInputStream fis = new FileInputStream(part)) {
                        if (fis.read() != 'P' || fis.read() != 'K')
                            throw new java.io.IOException("not an apk");
                    }
                    if (!verifyApkSignature(part))
                        throw new java.io.IOException("签名校验不通过");
                    if (out.exists()) out.delete();
                    if (!part.renameTo(out))
                        throw new java.io.IOException("rename failed");
                    if (prefs != null) prefs.edit()
                            .putString("update_line", lineName).apply();
                    downloadedApk = out;
                    updateBusy = false;
                    setUpdateStatus("下载完成（" + lineName
                            + "，签名校验通过），正在拉起安装器…"
                            + "覆盖安装保留设置和已扫库。", true);
                    ui.post(() -> launchInstaller(out));
                    return;
                } catch (Exception e) {
                    lastErr = lineName + "：" + e.getMessage();
                    part.delete();
                    if (li + 1 < lines.size())
                        setUpdateStatus(lineName + " 失败，切换 "
                                + lines.get(li + 1)[0] + " 重试…");
                }
            }
            updateBusy = false;
            setUpdateStatus("下载失败（" + lastErr + "）。所有线路都试过了，"
                    + "换个网络重试，或复制下面的下载页链接手动下载。", true);
        });
    }
    /** Install ONLY via PackageInstaller Session (v0.7.30).
     *  ACTION_VIEW / ACTION_INSTALL_PACKAGE have no handler on the
     *  user's OnePlus, and the old VIEW fallback masked the real
     *  session error behind "No Activity found" (2026-12-23,
     *  v0.7.28 -> v0.7.29). No fallback now: every stage is shown
     *  in the update card and any exception is reported verbatim
     *  with its stage. Stale own sessions are abandoned first. */
    void launchInstaller(File out) {
        if (out == null || !out.isFile()) {
            setUpdateStatus("安装包不见了，重新点下载并安装。", true);
            return;
        }
        downloadedApk = out;
        if (!getPackageManager().canRequestPackageInstalls()) {
            awaitingInstallPerm = true;
            permPendingRelease = pendingRelease;
            setUpdateStatus("先在系统设置里允许「GAOGAO放映厅」安装未知应用，"
                    + "回来会自动继续安装，不用重下。", true);
            try {
                startActivity(new Intent(
                        android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception e) {
                awaitingInstallPerm = false;
                setUpdateStatus("打开系统设置失败，请手动允许安装未知应用后点重试安装。", true);
            }
            return;
        }
        if (installInFlight) {
            setUpdateStatus("安装正在进行，等系统弹窗确认…", true);
            return;
        }
        installInFlight = true;
        installStartedAt = System.currentTimeMillis();
        setUpdateStatus("正在提交系统安装（" + out.getName() + "）…", true);
        pool.execute(() -> {
            String stage = "清理旧会话";
            android.content.pm.PackageInstaller.Session session = null;
            try {
                android.content.pm.PackageInstaller pi =
                        getPackageManager().getPackageInstaller();
                for (android.content.pm.PackageInstaller.SessionInfo si
                        : pi.getMySessions()) {
                    try { pi.abandonSession(si.getSessionId()); }
                    catch (Exception ignored) {}
                }
                stage = "创建会话";
                android.content.pm.PackageInstaller.SessionParams params =
                        new android.content.pm.PackageInstaller.SessionParams(
                                android.content.pm.PackageInstaller.SessionParams
                                        .MODE_FULL_INSTALL);
                params.setAppPackageName(getPackageName());
                params.setSize(out.length());
                if (Build.VERSION.SDK_INT >= 31) {
                    params.setRequireUserAction(
                            android.content.pm.PackageInstaller.SessionParams
                                    .USER_ACTION_REQUIRED);
                }
                int sid = pi.createSession(params);
                stage = "打开会话";
                session = pi.openSession(sid);
                stage = "写入安装包";
                try (OutputStream os = session.openWrite("base.apk", 0, out.length());
                     FileInputStream fis = new FileInputStream(out)) {
                    byte[] buf = new byte[65536]; int n;
                    while ((n = fis.read(buf)) > 0) os.write(buf, 0, n);
                    session.fsync(os);
                }
                stage = "提交会话";
                Intent cb = new Intent(this, InstallReceiver.class);
                cb.setAction(InstallReceiver.ACTION);
                cb.setPackage(getPackageName());
                int flags = android.app.PendingIntent.FLAG_UPDATE_CURRENT;
                if (Build.VERSION.SDK_INT >= 31) flags |= 0x02000000; // FLAG_MUTABLE
                android.app.PendingIntent pending = android.app.PendingIntent
                        .getBroadcast(this, sid, cb, flags);
                session.commit(pending.getIntentSender());
                setUpdateStatus("已提交系统安装（会话 " + sid
                        + "），等系统弹窗确认…", true);
            } catch (Exception e) {
                installInFlight = false;
                if (session != null) {
                    try { session.abandon(); } catch (Exception ignored) {}
                }
                setUpdateStatus(Core.installErrorText(stage,
                        e.getClass().getSimpleName(),
                        String.valueOf(e.getMessage())), true);
            } finally {
                if (session != null) {
                    try { session.close(); } catch (Exception ignored) {}
                }
            }
        });
    }
    // "打开已下载的安装包" button: same session-only path, no VIEW.
    void openDownloadedApk() {
        if (downloadedApk == null || !downloadedApk.isFile()) {
            toast("已下载的安装包不在了");
            return;
        }
        launchInstaller(downloadedApk);
    }
    // Returned from unknown-sources settings: continue automatically,
    // reusing the downloaded package when it is already here.
    void maybeResumePendingInstall() {
        if (!awaitingInstallPerm || locked) return;
        if (!getPackageManager().canRequestPackageInstalls()) return;
        awaitingInstallPerm = false;
        Core.ReleaseInfo r = permPendingRelease;
        permPendingRelease = null;
        ui.postDelayed(() -> {
            if (downloadedApk != null && downloadedApk.isFile())
                launchInstaller(downloadedApk);
            else if (r != null) downloadAndInstall(r);
        }, 500);
    }
    // Echo a session result recorded while this activity was away.
    void echoInstallResult() {
        if (prefs == null || installStartedAt == 0) return;
        long at = prefs.getLong("install_at", 0);
        if (at < installStartedAt) return;
        int status = prefs.getInt("install_status", -99);
        if (status == -99) return;
        installStartedAt = 0;
        if (Core.installStatusAction(status) != 0) installInFlight = false;
        setUpdateStatus(Core.installStatusText(status,
                prefs.getString("install_msg", "")), true);
    }
    View watchHistoryCard() {
        LinearLayout card = cardBox();
        TextView t = sectionTitle("观看记录");
        t.setPadding(dp(2), 0, 0, dp(8)); card.addView(t);
        int n = watchRecordTotal();
        TextView sub = tv(n > 0
                ? "有 " + n + " 条观看记录（播放进度 / 继续观看 / 已看标记）。"
                        + "首页「继续观看」长按卡片也能单条移除，详情页也能删本片记录。"
                : "还没有观看记录。播放过的影片会在这里计数，"
                        + "首页「继续观看」长按卡片可单条移除。",
                T_SMALL, SUB);
        sub.setLineSpacing(dp(3), 1.1f);
        sub.setPadding(dp(2), 0, dp(2), dp(8));
        card.addView(sub);
        Button bClear = btn("清空观看记录");
        bClear.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H)));
        bClear.setEnabled(n > 0);
        bClear.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("清空观看记录？")
                .setMessage("将删除全部 " + watchRecordTotal()
                        + " 条播放进度、继续观看和已看标记。\n"
                        + "收藏、已入库影片和海报缓存不会删。")
                .setNegativeButton("取消", null)
                .setPositiveButton("清空", (d, w) -> {
                    SharedPreferences.Editor ed = prefs.edit();
                    for (String k : new ArrayList<>(prefs.getAll().keySet()))
                        if (Core.isWatchRecordKey(k)) ed.remove(k);
                    ed.apply();
                    toast("观看记录已清空");
                    showSettingsPage();
                })
                .show());
        card.addView(bClear);
        return card;
    }
    // Settings tab: version, scan/demo shortcuts, about.
    // Library health / 需要处理 (v0.7.17, learned from VisionMPV):
    // one place listing 无海报 / 无简介 / 失败文件夹 / ISO 原盘,
    // tap an item to open its detail. Lists capped for big libraries.
    int healthIssueCount() {
        java.util.Set<String> disabled = disabledSrcIds();
        List<Core.Item> vis = new ArrayList<>();
        for (Core.Item it : items) if (!it.demo && visibleItem(it, disabled)) vis.add(it);
        int[] c = Core.healthCounts(vis);
        return c[1] + c[2] + loadFailedDirs().size();
    }
    void showHealthPage() {
        stopVideo();
        ScrollView sv = new ScrollView(this); sv.setBackgroundColor(BG);
        LinearLayout root = col(); sv.addView(root);
        TextView h = tv("片库体检", T_TITLE, TXT); h.getPaint().setFakeBoldText(true);
        root.addView(h);
        java.util.Set<String> disabled = disabledSrcIds();
        List<Core.Item> vis = new ArrayList<>();
        for (Core.Item it : items) if (!it.demo && visibleItem(it, disabled)) vis.add(it);
        int[] c = Core.healthCounts(vis);
        List<Core.FailedDir> failed = loadFailedDirs();
        // Multi-version films count (from the once-built group cache).
        resolvedKeysFor(vis);
        int multiVer = 0;
        if (groupsByKey != null) for (List<Core.Item> g : groupsByKey.values())
            if (g.size() > 1 && !isSeriesGroup(g)) multiVer++;
        LinearLayout sum = cardBox();
        TextView sumT = sectionTitle("体检结果"); sumT.setPadding(dp(2), 0, 0, dp(8));
        sum.addView(sumT);
        StringBuilder sb = new StringBuilder();
        sb.append("已入库 ").append(c[0]).append(" 部");
        sb.append("\n无海报 ").append(c[1]).append(" 部 · 无简介 ").append(c[2]).append(" 部");
        sb.append("\n失败文件夹 ").append(failed.size()).append(" 个 · ISO/IMG 原盘 ")
                .append(c[3]).append(" 部");
        sb.append("\n多版本影片 ").append(multiVer).append(" 部（详情里选版本，会记住）");
        if (c[1] + c[2] + failed.size() == 0)
            sb.append("\n\n没有需要处理的，片库很健康 ✓");
        TextView sumTv = tv(sb.toString(), T_SMALL, SUB);
        sumTv.setLineSpacing(dp(4), 1.15f);
        sum.addView(sumTv);
        root.addView(sum);
        if (!failed.isEmpty()) {
            LinearLayout card = cardBox();
            TextView t = sectionTitle("失败文件夹 · " + failed.size() + " 个");
            t.setPadding(dp(2), 0, 0, dp(8)); card.addView(t);
            int n = 0;
            for (Core.FailedDir d : failed) {
                if (++n > 50) break;
                TextView row = tv("· " + (d.rel.isEmpty() ? "(根目录)" : d.rel)
                        + (d.reason.isEmpty() ? "" : "（" + d.reason + "）"), T_SMALL, SUB);
                row.setLineSpacing(dp(3), 1.1f);
                row.setPadding(0, dp(2), 0, dp(2));
                card.addView(row);
            }
            if (failed.size() > 50)
                card.addView(tv("…还有 " + (failed.size() - 50) + " 个没列出", T_CAPTION, FAINT));
            Button b = btn("重试失败文件夹");
            b.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H)));
            b.setOnClickListener(v -> retryFailedDirs());
            card.addView(b);
            root.addView(card);
        }
        addHealthSection(root, vis, 1, "无海报", "文件夹里放 poster.jpg 后重新扫描即可");
        addHealthSection(root, vis, 2, "无简介", ".nfo 里没有简介，或还没刮到；点开可看文件名");
        addHealthSection(root, vis, 4, "ISO/IMG 原盘", "原生播不了，详情里可用其他播放器打开");
        Button back = btn("← 返回设置");
        back.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H)));
        back.setOnClickListener(v -> showSettingsPage());
        root.addView(back);
        setContentView(withNav(sv, 4));
        focusFirst(root);
    }
    void addHealthSection(LinearLayout root, List<Core.Item> vis, int flag,
                          String title, String hint) {
        List<Core.Item> list = new ArrayList<>();
        for (Core.Item it : vis) if ((Core.healthFlags(it) & flag) != 0) list.add(it);
        if (list.isEmpty()) return;
        LinearLayout card = cardBox();
        TextView t = sectionTitle(title + " · " + list.size() + " 部");
        t.setPadding(dp(2), 0, 0, dp(4)); card.addView(t);
        TextView hintTv = tv(hint, T_CAPTION, FAINT);
        hintTv.setPadding(0, 0, 0, dp(6));
        card.addView(hintTv);
        int n = 0;
        for (Core.Item it : list) {
            if (++n > 100) break;
            TextView row = tv("· " + it.title
                    + (it.year.isEmpty() ? "" : " (" + it.year + ")")
                    + " — " + it.fileName, T_SMALL, TXT);
            row.setSingleLine(true);
            row.setEllipsize(android.text.TextUtils.TruncateAt.END);
            row.setPadding(dp(4), dp(7), dp(4), dp(7));
            row.setFocusable(true); row.setClickable(true);
            row.setBackground(stateBg(0, PRESS, 6));
            final Core.Item target = it;
            row.setOnClickListener(v -> showDetail(target));
            card.addView(row);
        }
        if (list.size() > 100)
            card.addView(tv("…还有 " + (list.size() - 100) + " 部没列出，处理完前面的再来看",
                    T_CAPTION, FAINT));
        root.addView(card);
    }

    boolean openHomeSite() {
        String k = prefs.getString("homeSiteKey", "");
        for (Online.Site st : onlineSites)
            if (st.key.equals(k) && st.supported()) {
                onlineSite = st; onlineCatId = ""; onlineKeyword = "";
                onlinePage = 1; onlineCats = recallCats(st);
                showOnlineSite(null); fetchOnlineList();
                return true;
            }
        toast("首页在线源还没加载，先在在线页加载配置");
        showOnline();
        return true;
    }
    // 首页内容选择器 (v0.7.27, layout learned from reference):
    // search + 资料库 group + 在线源 group, check = current.
    void showHomeContentPicker(String filter) {
        stopVideo();
        ScrollView sv = new ScrollView(this); sv.setBackgroundColor(BG);
        LinearLayout root = col(); sv.addView(root);
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView h = tv("首页内容", 26, TXT); h.getPaint().setFakeBoldText(true);
        head.addView(h, new LinearLayout.LayoutParams(0, -2, 1));
        TextView x = tv("✕", 22, SUB); x.setPadding(dp(10), dp(6), dp(10), dp(6));
        x.setFocusable(true); x.setContentDescription("关闭");
        x.setOnClickListener(v -> showHome(0));
        head.addView(x); root.addView(head);
        EditText search = field("查找首页内容", filter, false);
        search.setOnEditorActionListener((v, a, e) -> {
            showHomeContentPicker(search.getText().toString().trim()); return true;
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, dp(FIELD_H));
        slp.setMargins(0, dp(12), 0, dp(4)); search.setLayoutParams(slp);
        root.addView(search);
        String f = filter == null ? "" : filter.toLowerCase(Locale.ROOT);
        root.addView(tv("资料库", T_SMALL, SUB));
        LinearLayout lib = cardBox();
        String[][] libs = {{"豆", "豆瓣", "0"}, {"T", "TMDB", "1"}, {"▦", "本地片库", "3"}};
        for (String[] it : libs) {
            if (!f.isEmpty() && !it[1].toLowerCase(Locale.ROOT).contains(f)) continue;
            boolean cur = it[2].equals("3") ? homeMode == 1
                    : homeMode != 1 && chartSource() == Integer.parseInt(it[2]);
            lib.addView(pickerRow(it[0], it[1], cur, v -> {
                if (it[2].equals("3")) { homeMode = 1; }
                else {
                    prefs.edit().putInt("chartSource", Integer.parseInt(it[2])).apply();
                    homeMode = lastChartMode == 1 ? 0 : lastChartMode;
                    if (it[2].equals("1") && Tmdb.cleanToken(
                            prefs.getString("tmdbToken", "")).isEmpty())
                        toast("TMDB 还没填 Token，去设置→首页数据源填");
                }
                curCategory = "全部"; showHome(0);
                if (!it[2].equals("3")) ensureChart(homeMode, true);
            }));
        }
        root.addView(lib);
        // v0.7.32: 热播/Top250/榜单 live here now (home top rows gone).
        root.addView(tv("榜单", T_SMALL, SUB));
        LinearLayout charts = cardBox();
        String[][] chartRows = {{"🔥", "热播", "0"},
                {"🏆", "Top250", "2"}, {"📊", "榜单", "3"}};
        for (String[] it : chartRows) {
            if (!f.isEmpty() && !it[1].toLowerCase(Locale.ROOT).contains(f)) continue;
            final int mode = Integer.parseInt(it[2]);
            boolean cur = homeMode == mode && chartSource() != 2;
            charts.addView(pickerRow(it[0], it[1], cur, v -> {
                if (chartSource() == 2)
                    prefs.edit().putInt("chartSource", 0).apply();
                homeMode = mode; lastChartMode = mode;
                prefs.edit().putInt("chartMode", mode).apply();
                curCategory = "全部"; curQuery = ""; gridWindowStart = 0;
                showHome(0);
                ensureChart(mode, false);
            }));
        }
        root.addView(charts);
        root.addView(tv("在线源", T_SMALL, SUB));
        LinearLayout js = cardBox();
        int shownSites = 0;
        for (Online.Site st : onlineSites) {
            if (!st.supported()) continue;
            if (!f.isEmpty() && !st.name.toLowerCase(Locale.ROOT).contains(f)) continue;
            if (++shownSites > 60) break;
            boolean cur = chartSource() == 2
                    && st.key.equals(prefs.getString("homeSiteKey", ""));
            String icon = st.name.isEmpty() ? "◎" : st.name.substring(0, 1);
            js.addView(pickerRow(icon, st.name, cur, v -> {
                prefs.edit().putInt("chartSource", 2)
                        .putString("homeSiteKey", st.key).apply();
                openHomeSite();
            }));
        }
        if (shownSites == 0)
            js.addView(tv(onlineSites.isEmpty()
                    ? "还没加载在线配置，先去在线页加载" : "没找到这个源",
                    T_SMALL, SUB));
        root.addView(js);
        setContentView(withNav(sv, 0));
    }
    View pickerRow(String icon, String name, boolean cur,
                   View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(14), dp(12), dp(14));
        if (cur) row.setBackground(strokeBg(NAV_SEL, CARD_LINE, 16));
        TextView ic = tv(icon, 18, ACC); ic.setGravity(Gravity.CENTER);
        ic.setBackground(strokeBg(CARD2, CARD_LINE, 10));
        row.addView(ic, new LinearLayout.LayoutParams(dp(44), dp(44)));
        TextView nm = tv(name, 19, cur ? ACC : TXT);
        nm.setPadding(dp(14), 0, 0, 0);
        nm.setSingleLine(true);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(nm, new LinearLayout.LayoutParams(0, -2, 1));
        if (cur) row.addView(tv("✓", 20, ACC));
        row.setFocusable(true); row.setContentDescription(name);
        row.setOnClickListener(click);
        return row;
    }

    /** TMDB request with auth-form fallback: some proxies drop the
     *  Authorization header, some only accept api_key. 401/403 retries
     *  once with the other form before giving up. */
    String tmdbFetch(String proxy, Tmdb.Section sec, int page, String token)
            throws Exception {
        String tok = Tmdb.cleanToken(token);
        Map<String, String> hdrs = new HashMap<>();
        if (tok.contains(".")) hdrs.put("Authorization", "Bearer " + tok);
        try {
            return httpGetText(Tmdb.url(proxy, sec, page, tok), hdrs);
        } catch (Exception e) {
            String m = String.valueOf(e.getMessage());
            if (!m.contains("401") && !m.contains("403")) throw e;
            if (tok.contains(".")) {
                String u = Tmdb.url(proxy, sec, page, "")
                        + "&api_key=" + tok;
                return httpGetText(u, null);
            }
            hdrs.put("Authorization", "Bearer " + tok);
            return httpGetText(Tmdb.url(proxy, sec, page, ""), hdrs);
        }
    }
    String tmdbErrText(Exception e) {
        String m = String.valueOf(e.getMessage());
        if (m.contains("401") || m.contains("403"))
            return "Token 不对（HTTP 401）：长 Token 或短 key 都行，"
                    + "别带 Bearer 前缀，去设置→首页数据源重填";
        if (m.toLowerCase(Locale.ROOT).contains("timeout")
                || m.contains("timed out"))
            return "代理超时，换个代理地址或稍后重试";
        return m;
    }
    /** movie_hot ships poster:"" upstream; fill from /subject in
     *  parallel (bounded, best-effort) so the wall is not placeholders. */
    void backfillDoubanPosters(List<Douban.Entry> entries) {
        List<Douban.Entry> miss = new ArrayList<>();
        for (Douban.Entry e : entries)
            if (e.poster.isEmpty() && !e.id.isEmpty()) miss.add(e);
        if (miss.isEmpty()) return;
        if (miss.size() > 60) miss = miss.subList(0, 60);
        java.util.concurrent.ExecutorService ex =
                Executors.newFixedThreadPool(8);
        java.util.concurrent.CountDownLatch latch =
                new java.util.concurrent.CountDownLatch(miss.size());
        for (Douban.Entry e : miss) ex.execute(() -> {
            try {
                String p = Douban.parseSubjectPoster(
                        httpGetText(Douban.subjectUrl(e.id)));
                if (!p.isEmpty()) e.poster = p;
            } catch (Exception ignored) {}
            latch.countDown();
        });
        try { latch.await(25, java.util.concurrent.TimeUnit.SECONDS); }
        catch (InterruptedException ignored) {}
        ex.shutdownNow();
    }
    View homeSourceCard() {
        LinearLayout card = cardBox();
        TextView t = sectionTitle("首页数据源"); t.setPadding(dp(2), 0, 0, dp(6));
        card.addView(t);
        card.addView(tv("当前：" + (chartSource() == 1 ? "TMDB"
                : chartSource() == 2 ? "在线源" : "豆瓣")
                + "。首页点「豆瓣/TMDB ▾」可换。", T_SMALL, SUB));
        EditText proxy = field("TMDB 代理地址", prefs.getString("tmdbProxy", Tmdb.DEFAULT_PROXY), false);
        card.addView(proxy);
        EditText token = field("TMDB Token（只存本机）", prefs.getString("tmdbToken", ""), true);
        card.addView(token);
        TextView tmdbStatus = tv("", T_SMALL, SUB);
        card.addView(tmdbStatus);
        Button save = btn("保存并测试 TMDB");
        save.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H)));
        save.setOnClickListener(v -> {
            String px = proxy.getText().toString().trim();
            String tok = Tmdb.cleanToken(token.getText().toString());
            prefs.edit().putString("tmdbProxy", px)
                    .putString("tmdbToken", tok).apply();
            if (tok.isEmpty()) {
                tmdbStatus.setTextColor(0xFFFF7A7A);
                tmdbStatus.setText("Token 是空的：填长 Token 或短 key 都行，再点保存。");
                return;
            }
            save.setEnabled(false);
            tmdbStatus.setTextColor(SUB);
            tmdbStatus.setText("已保存，正在测试 TMDB 连通…");
            pool.execute(() -> {
                try {
                    String body = tmdbFetch(px,
                            Tmdb.sectionsFor(0).get(0), 1, tok);
                    int n = Tmdb.parse(body, "本周热门电影").size();
                    if (n == 0) throw new Exception("返回为空");
                    ui.post(() -> {
                        save.setEnabled(true);
                        tmdbStatus.setTextColor(0xFF7AE2A0);
                        tmdbStatus.setText("✓ TMDB 通了，拿到 " + n
                                + " 条，正在切到首页…");
                        toast("TMDB 通了");
                        prefs.edit().putInt("chartSource", 1).apply();
                        for (int m : new int[]{0, 2, 3}) {
                            chartEntries.remove(10 + m);
                            chartError.remove(10 + m);
                            chartFetchedAt.remove(10 + m);
                        }
                        homeMode = lastChartMode == 1 ? 0 : lastChartMode;
                        curCategory = "全部"; curQuery = "";
                        curTab = 0;
                        showHome(0);
                        ensureChart(homeMode, true);
                    });
                } catch (Exception e) {
                    ui.post(() -> {
                        save.setEnabled(true);
                        tmdbStatus.setTextColor(0xFFFF7A7A);
                        tmdbStatus.setText("✗ 没通：" + tmdbErrText(e));
                    });
                }
            });
        });
        card.addView(save);
        return card;
    }
    // 设置子目录 (v0.7.27): 分类列表 -> 子页, 返回回列表.
    void showSettingsPage() {
        if (settingsSection != null) { showSettingsSub(settingsSection); return; }
        stopVideo();
        ScrollView sv = new ScrollView(this); sv.setBackgroundColor(BG);
        LinearLayout root = col(); sv.addView(root);
        TextView h = tv("设置", T_TITLE, TXT); h.getPaint().setFakeBoldText(true);
        root.addView(h);
        root.addView(tv("GAOGAO放映厅 v" + APP_VERSION + " · 已入库 "
                + items.size() + " 部", T_SMALL, SUB));
        String[][] cats = {
            {"⟳", "常用操作", "扫描 · 管理片源 · 片库体检", "ops"},
            {"▦", "片库与缓存", "扫库总结 · 简介补全 · 观看记录 · 缓存", "library"},
            {"⌂", "首页数据源", "豆瓣 / TMDB / 在线源", "home"},
            {"▶", "播放与隐私", "片头片尾 · 隐私锁 · 小贴士", "play"},
            {"🧩", "插件管理", "运行时开关 · 外部清单", "plugin"},
            {"⬇", "软件更新", "检查更新 · 已下载包重试", "update"},
            {"ⓘ", "关于", "版本 · 入库数", "about"}};
        LinearLayout list = cardBox();
        for (String[] c : cats) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(14), dp(12), dp(14));
            TextView ic = tv(c[0], 18, ACC); ic.setGravity(Gravity.CENTER);
            ic.setBackground(strokeBg(CARD2, CARD_LINE, 10));
            row.addView(ic, new LinearLayout.LayoutParams(dp(44), dp(44)));
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setPadding(dp(14), 0, 0, 0);
            TextView nm = tv(c[1], 18, TXT);
            TextView ds = tv(c[2], T_SMALL, SUB);
            ds.setSingleLine(true);
            ds.setEllipsize(android.text.TextUtils.TruncateAt.END);
            texts.addView(nm); texts.addView(ds);
            row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(tv("›", 22, SUB));
            row.setFocusable(true); row.setContentDescription(c[1]);
            final String key = c[3];
            row.setOnClickListener(v -> { settingsSection = key; showSettingsSub(key); });
            list.addView(row);
        }
        root.addView(list);
        setContentView(withNav(sv, 4));
        focusFirst(root);
    }
    void showSettingsSub(String section) {
        stopVideo();
        ScrollView sv = new ScrollView(this); sv.setBackgroundColor(BG);
        LinearLayout root = col(); sv.addView(root);
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = tv("‹ 设置", 17, ACC);
        back.setPadding(dp(4), dp(8), dp(12), dp(8));
        back.setFocusable(true); back.setContentDescription("返回设置");
        back.setOnClickListener(v -> { settingsSection = null; showSettingsPage(); });
        head.addView(back);
        String title = section.equals("ops") ? "常用操作"
                : section.equals("library") ? "片库与缓存"
                : section.equals("home") ? "首页数据源"
                : section.equals("play") ? "播放与隐私"
                : section.equals("plugin") ? "插件管理"
                : section.equals("update") ? "软件更新" : "关于";
        TextView h = tv(title, T_TITLE, TXT); h.getPaint().setFakeBoldText(true);
        head.addView(h);
        root.addView(head);
        if (section.equals("about")) {
        LinearLayout about = cardBox();
        TextView aboutT = tv("GAOGAO放映厅", T_SECTION, TXT);
        aboutT.getPaint().setFakeBoldText(true);
        aboutT.setPadding(0, 0, 0, dp(4));
        about.addView(aboutT);
        about.addView(tv("版本 v" + APP_VERSION + " · 手搓原型", T_SMALL, SUB));
        int total = items.size();
        about.addView(tv("已入库 " + total + " 部 · 片源 " + loadSources().size() + " 个", T_SMALL, SUB));
        TextView aboutSub = tv("海报用你自己的 poster.jpg，简介读 .nfo，密码只存在本机。", T_SMALL, SUB);
        aboutSub.setLineSpacing(dp(3), 1.1f);
        aboutSub.setPadding(0, dp(2), 0, 0);
        about.addView(aboutSub);
        root.addView(about);
        }
        if (section.equals("home")) root.addView(homeSourceCard());
        if (section.equals("update")) root.addView(updateCard());
        if (section.equals("plugin")) root.addView(pluginCard());
        if (section.equals("ops")) {
        LinearLayout ops = cardBox();
        TextView opsT = sectionTitle("常用操作"); opsT.setPadding(dp(2), 0, 0, dp(8)); ops.addView(opsT);
        CheckpointState ckState = scanning ? null : loadCheckpointState();
        boolean canResume = ckState != null && ckState.cp != null
                && ckState.invalidReason.isEmpty();
        Button bScan = btnPrimary(scanning ? "■ 停止扫描"
                : canResume ? "▶ 继续上次扫描" : "⟳ 重新扫描");
        bScan.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H_PRIMARY)));
        bScan.setOnClickListener(v -> {
            if (scanning) { requestStopScan(); showSettingsPage(); }
            else if (canResume) { demoMode = false; showHome(0); resumeCheckpoint(); }
            else { demoMode = false; showHome(0); startScan(); }
        });
        ops.addView(bScan);
        Button bSrc = btn("▦ 管理片源");
        bSrc.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H)));
        bSrc.setOnClickListener(v -> showSettings());
        ops.addView(bSrc);
        int healthN = demoMode ? 0 : healthIssueCount();
        Button bHealth = btn("🩺 片库体检 · 需要处理"
                + (healthN > 0 ? " " + healthN + " 项" : " 0 项 ✓"));
        bHealth.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H)));
        bHealth.setOnClickListener(v -> showHealthPage());
        ops.addView(bHealth);
        Button bDemo = btn("✦ 演示海报墙");
        bDemo.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H)));
        bDemo.setOnClickListener(v -> { demoMode = true; items = demoItems(); curCategory = "全部"; showHome(0); });
        ops.addView(bDemo);
        root.addView(ops);
        }
        if (section.equals("library")) {
        View sumCard = summaryCard();
        if (sumCard != null) root.addView(sumCard);
        View nfoCard = nfoBackfillCard();
        if (nfoCard != null) root.addView(nfoCard);
        View failCard = failedDirsCard();
        if (failCard != null) root.addView(failCard);
        root.addView(watchHistoryCard());
        LinearLayout maint = cardBox();
        TextView maintT = sectionTitle("缓存与扫描"); maintT.setPadding(dp(2), 0, 0, dp(8)); maint.addView(maintT);
        TextView cacheTv = tv("海报缓存 " + fmtBytes(posterCacheBytes()), T_SMALL, SUB);
        maint.addView(cacheTv);
        Button bClear = btn("清理海报缓存");
        bClear.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H)));
        bClear.setOnClickListener(v -> {
            int n = 0;
            File[] fs = getCacheDir().listFiles();
            if (fs != null) for (File f : fs)
                if (f.getName().startsWith("p_") && f.delete()) n++;
            memCache.evictAll();
            synchronized (placeholderCache) { placeholderCache.clear(); }
            posterFailAt.clear();
            cacheTv.setText("海报缓存 " + fmtBytes(posterCacheBytes()));
            toast("已清理 " + n + " 张海报缓存");
        });
        maint.addView(bClear);
        Button bSpeed = btn("");
        bSpeed.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H)));
        Runnable updSpeed = () -> bSpeed.setText("扫描速度："
                + (scanSpeed() == 1
                        ? "正常（推荐 · 先试一次递归列全库，不行自适应并发，未变影片跳过简介）"
                        : "稳妥（串行慢扫，防 115 封控优先）")
                + " · 点按切换");
        updSpeed.run();
        bSpeed.setOnClickListener(v -> {
            prefs.edit().putInt("scanSpeed", scanSpeed() == 1 ? 0 : 1).apply();
            updSpeed.run();
        });
        maint.addView(bSpeed);
        TextView bgTip = tv("扫描在后台也能继续：切到其他应用或息屏都会接着扫，"
                + "进度看通知栏，扫完会通知你；通知里和应用里都能停止。"
                + "\n更新应用或进程被杀后，回首页可从断点继续扫描，不从头来。"
                + "\n一加省电策略较严：若后台扫被杀，请在系统设置里允许本应用"
                + "自启动，并把电池优化设为不优化/允许后台运行。", T_SMALL, SUB);
        bgTip.setLineSpacing(dp(3), 1.1f);
        bgTip.setPadding(dp(2), dp(8), dp(2), 0);
        maint.addView(bgTip);
        root.addView(maint);
        }
        if (section.equals("play")) {
        root.addView(playSkipCard());
        root.addView(privacyCard());
        LinearLayout tips = cardBox();
        TextView tipsT = sectionTitle("播放小贴士"); tipsT.setPadding(dp(2), 0, 0, dp(8)); tips.addView(tipsT);
        TextView tipsTv = tv("左右滑动快退/快进 · 双击左/右 -10/+10 秒"
                + "\n长按 2× 倍速 · 左半屏上下滑亮度 · 右半屏上下滑音量"
                + "\n海报墙长按海报 = 收藏 / 取消收藏", T_SMALL, SUB);
        tipsTv.setLineSpacing(dp(5), 1.15f);
        tips.addView(tipsTv);
        root.addView(tips);
        }
        statusTv = tv("", T_SMALL, SUB); root.addView(statusTv);
        setContentView(withNav(sv, 4));
        focusFirst(root);
    }
    java.util.Map<String, Integer> categoryCounts() {
        // Merged-card counts from the once-built group cache; collapse()
        // here re-ran badge/group work on every home build (v0.4.9).
        java.util.Map<String, Integer> m = new HashMap<>();
        java.util.Set<String> disabled = disabledSrcIds();
        List<Core.Item> vis = new ArrayList<>();
        for (Core.Item it : items) if (visibleItem(it, disabled)) vis.add(it);
        Map<Core.Item, String> keys = resolvedKeysFor(vis);
        java.util.Set<String> seenKeys = new java.util.HashSet<>();
        int fav = 0, total = 0;
        for (Core.Item it : vis) {
            String gk = keys.get(it);
            if (gk == null) gk = Core.groupKey(it);
            if (!seenKeys.add(gk)) continue;
            total++;
            List<Core.Item> grp = groupsByKey == null ? null : groupsByKey.get(gk);
            boolean anyFav = isFav(it);
            if (!anyFav && grp != null)
                for (Core.Item x : grp) if (isFav(x)) { anyFav = true; break; }
            if (anyFav) fav++;
            m.merge(it.category, 1, Integer::sum);
            if (!it.srcName.isEmpty()) m.merge("片源：" + it.srcName, 1, Integer::sum);
        }
        m.put("全部", total); m.put("收藏", fav);
        return m;
    }
    List<String> categories() {
        java.util.LinkedHashSet<String> cats = new java.util.LinkedHashSet<>();
        java.util.Set<String> disabled = disabledSrcIds();
        java.util.LinkedHashSet<String> srcs = new java.util.LinkedHashSet<>();
        for (Core.Item it : items) if (visibleItem(it, disabled)) {
            if (!it.srcName.isEmpty()) srcs.add(it.srcName);
            cats.add(it.category);
        }
        List<String> c = new ArrayList<>();
        c.add("全部"); c.add("收藏");
        if (srcs.size() > 1) for (String src : srcs) c.add("片源：" + src);
        c.addAll(cats);
        return c;
    }
    int gridCols() {
        if (isTv()) {
            int wDp = (int) (getResources().getDisplayMetrics().widthPixels
                    / getResources().getDisplayMetrics().density);
            return Core.tvCols(wDp);
        }
        return Core.clampCols(prefs.getInt("gridCols", 3));
    }
    // Exact poster width: screen - page margins - gaps - cell padding, /cols.
    int posterW() {
        int cols = gridCols();
        int cellW = (getResources().getDisplayMetrics().widthPixels
                - dp(padDp() * 2) - dp(10 * (cols - 1))) / cols;
        return cellW - dp(16);
    }
    int parseYear(String y) {
        try { return Integer.parseInt(y.trim()); } catch (Exception e) { return 0; }
    }
    // Estimated grid row pitch (cell height + spacing). Refined from the
    // measured first cell after layout so spacer math does not drift.
    int gridRowPitch() {
        if (gridRowPitchPx > 0) return gridRowPitchPx;
        int w = posterW();
        return w * 3 / 2 + gridPosterDeltaPx + dp(58) + dp(10);
    }
    // Size the bound window + spacers. Total scroll height stays the
    // full library height; only GRID_WINDOW cards exist as views.
    void layoutGridWindow() {
        if (grid == null) return;
        int cols = gridCols();
        gridWindowStart = Core.clampGridWindowStart(
                shown.size(), cols, Core.GRID_WINDOW, gridWindowStart);
        int end = Core.gridWindowEnd(shown.size(), gridWindowStart, Core.GRID_WINDOW);
        int pitch = gridRowPitch();
        int startRow = cols > 0 ? gridWindowStart / cols : 0;
        int endRow = cols > 0 ? (end + cols - 1) / cols : 0;
        int totalRows = cols > 0 ? (shown.size() + cols - 1) / cols : 0;
        if (gridTopSpacer != null)
            gridTopSpacer.setLayoutParams(new LinearLayout.LayoutParams(
                    -1, startRow * pitch));
        if (gridBottomSpacer != null)
            gridBottomSpacer.setLayoutParams(new LinearLayout.LayoutParams(
                    -1, Math.max(0, totalRows - endRow) * pitch));
        int winRows = Math.max(0, endRow - startRow);
        int cellH = pitch - dp(10);
        grid.setLayoutParams(new LinearLayout.LayoutParams(-1,
                winRows == 0 ? dp(18)
                        : winRows * cellH + (winRows - 1) * dp(10) + dp(18)));
    }
    // Scroll-driven window shift with hysteresis: only rebind when the
    // desired window moved by several rows, so steady scrolling does not
    // rebind 60 cards per row.
    void maybeShiftGridWindow(int scrollY) {
        if (grid == null || homePage == null || shown.size() <= Core.GRID_WINDOW)
            return;
        if (isTv() && grid.hasFocus()) return; // focus drives the window
        int cols = gridCols();
        int pitch = gridRowPitch();
        int gridTop = homePage.getHeight() + dp(2);
        int want = Core.gridWindowStart(shown.size(), cols, Core.GRID_WINDOW,
                scrollY, gridTop, pitch);
        if (Math.abs(want - gridWindowStart) < cols * 4) return;
        gridWindowStart = want;
        layoutGridWindow();
        if (adapter != null) adapter.notifyDataSetChanged();
        scheduleRefill(120);
    }
    // ---------- Douban charts (v0.7.26) ----------
    void ensureChart(int mode, boolean force) {
        if (!Douban.isChartMode(mode)) return;
        final int key = chartKey(mode);
        final int src = chartSource();
        long at = chartFetchedAt.getOrDefault(key, 0L);
        boolean fresh = chartEntries.containsKey(key)
                && System.currentTimeMillis() - at < 6L * 3600_000;
        if (!force && fresh) return;
        if (chartLoadingMode == mode) return;
        chartLoadingMode = mode;
        final int token = ++chartToken;
        if (curTab == 0 && homeMode == mode) refresh();
        pool.execute(() -> {
            List<List<Douban.Entry>> secs = new ArrayList<>();
            String err = "";
            if (src == 1) {
                String tmdbTok = Tmdb.cleanToken(
                        prefs.getString("tmdbToken", ""));
                String proxy = prefs.getString("tmdbProxy", Tmdb.DEFAULT_PROXY);
                if (tmdbTok.isEmpty()) err = "TMDB 还没填 Token，去设置→首页数据源填";
                else for (Tmdb.Section sec : Tmdb.sectionsFor(mode)) {
                    try {
                        int pages = mode == 2 ? 5 : 2;
                        List<Douban.Entry> all = new ArrayList<>();
                        for (int pg = 1; pg <= pages; pg++) {
                            String body = tmdbFetch(proxy, sec, pg, tmdbTok);
                            List<Douban.Entry> es = Tmdb.parse(body, sec.label);
                            for (Douban.Entry e : es) e.rank = all.size() + e.rank;
                            all.addAll(es);
                            if (es.size() < 20) break;
                        }
                        if (all.isEmpty()) err = sec.label + "返回为空";
                        else secs.add(all);
                    } catch (Exception e) {
                        err = sec.label + "拉取失败：" + tmdbErrText(e);
                    }
                }
            } else for (Douban.Section sec : Douban.sectionsFor(mode)) {
                try {
                    String body = httpGetText(Douban.hotUrl(sec));
                    List<Douban.Entry> es = Douban.parseHot(body, sec.label);
                    if (es.isEmpty()) err = sec.label + "返回为空";
                    else secs.add(es);
                } catch (Exception e) {
                    err = sec.label + "拉取失败：" + e.getMessage();
                }
            }
            List<Douban.Entry> merged = Douban.merge(secs);
            if (src != 1) backfillDoubanPosters(merged);
            final String errF = err;
            ui.post(() -> {
                if (token != chartToken) return;
                chartLoadingMode = -1;
                if (!merged.isEmpty()) {
                    chartEntries.put(key, merged);
                    chartFetchedAt.put(key, System.currentTimeMillis());
                    chartError.remove(key);
                    chartFromCache = false;
                    saveChartCache(key, merged);
                } else {
                    // Offline/failure: last cache, clearly labelled.
                    List<Douban.Entry> cached = loadChartCache(key);
                    if (!cached.isEmpty()
                            && !chartEntries.containsKey(key)) {
                        chartEntries.put(key, cached);
                        chartFromCache = true;
                    }
                    chartError.put(key, errF.isEmpty() ? "榜单拉取失败" : errF);
                }
                if (curTab == 0 && homeMode == mode) refresh();
            });
        });
    }
    void saveChartCache(int mode, List<Douban.Entry> entries) {
        try {
            org.json.JSONArray arr = new org.json.JSONArray();
            for (Douban.Entry e : entries) {
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("id", e.id); o.put("title", e.title);
                o.put("year", e.year); o.put("poster", e.poster);
                o.put("type", e.type); o.put("subtitle", e.subtitle);
                o.put("section", e.section); o.put("rating", e.rating);
                o.put("rank", e.rank);
                arr.put(o);
            }
            org.json.JSONObject root = new org.json.JSONObject();
            root.put("at", System.currentTimeMillis());
            root.put("items", arr);
            java.io.File f = new java.io.File(getFilesDir(),
                    "chart-" + mode + ".json");
            java.io.FileOutputStream fos = new java.io.FileOutputStream(f);
            fos.write(root.toString().getBytes("UTF-8"));
            fos.close();
        } catch (Exception ignored) {}
    }
    List<Douban.Entry> loadChartCache(int mode) {
        List<Douban.Entry> out = new ArrayList<>();
        try {
            java.io.File f = new java.io.File(getFilesDir(),
                    "chart-" + mode + ".json");
            if (!f.exists()) return out;
            byte[] buf = new byte[(int) Math.min(f.length(), 4_000_000)];
            java.io.FileInputStream fis = new java.io.FileInputStream(f);
            int n = fis.read(buf); fis.close();
            org.json.JSONObject root = new org.json.JSONObject(
                    new String(buf, 0, Math.max(0, n), "UTF-8"));
            chartFetchedAt.put(mode, root.optLong("at", 0));
            org.json.JSONArray arr = root.optJSONArray("items");
            if (arr == null) return out;
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                Douban.Entry e = new Douban.Entry();
                e.id = o.optString("id"); e.title = o.optString("title");
                e.year = o.optString("year"); e.poster = o.optString("poster");
                e.type = o.optString("type");
                e.subtitle = o.optString("subtitle");
                e.section = o.optString("section");
                e.rating = o.optDouble("rating", 0);
                e.rank = o.optInt("rank", i + 1);
                if (!e.title.isEmpty()) out.add(e);
            }
        } catch (Exception ignored) {}
        return out;
    }
    void chartRefresh() {
        final int key = chartKey(homeMode);
        List<Douban.Entry> entries = chartEntries.get(key);
        if (entries == null) {
            entries = loadChartCache(key);
            if (!entries.isEmpty()) {
                chartEntries.put(key, entries);
                chartFromCache = true;
            }
        }
        shown = new ArrayList<>();
        chartByUrl.clear();
        if (entries != null) {
            for (Douban.Entry e : entries) {
                if (!curQuery.isEmpty() && !e.title.toLowerCase()
                        .contains(curQuery.toLowerCase())) continue;
                Core.Item it = chartSource() == 1 ? Tmdb.toItem(e) : Douban.toItem(e);
                chartByUrl.put(it.videoUrl, e);
                shown.add(it);
            }
        }
        if (homeAllHeader != null && homeAllHeader.getTag() instanceof TextView)
            ((TextView) homeAllHeader.getTag()).setText(shown.size() + " 部");
        if (homeModeSubTv != null && homeModeSubTv.isAttachedToWindow()) {
            String note = "";
            if (chartLoadingMode == homeMode) note = " · 更新中…";
            else if (chartFromCache || chartError.containsKey(key)) {
                long at = chartFetchedAt.getOrDefault(key, 0L);
                note = at > 0 ? " · 上次数据 " + new java.text.SimpleDateFormat(
                        "MM-dd HH:mm", java.util.Locale.ROOT)
                        .format(new java.util.Date(at)) : " · 上次数据";
            }
            homeModeSubTv.setText(homeModeSubBase + " · " + shown.size()
                    + " 部" + note);
        }
        layoutGridWindow();
        if (adapter != null) adapter.notifyDataSetChanged();
        if (emptyTv != null && emptyTv.isAttachedToWindow()) {
            String msg = null;
            if (shown.isEmpty()) {
                if (chartLoadingMode == homeMode)
                    msg = "正在拉榜单…";
                else if (!curQuery.isEmpty())
                    msg = "榜单里没搜到「" + curQuery + "」\n清空搜索看全部。";
                else msg = (chartError.getOrDefault(key, "榜单没拉到"))
                        + "\n点这里或顶部 ⟳ 重试；\n片库是本地的，不受影响。";
            }
            emptyTv.setText(msg == null ? "" : msg);
            emptyTv.setVisibility(msg == null ? View.GONE : View.VISIBLE);
        }
    }
    void openChartEntry(Douban.Entry e) {
        Core.Item local = Douban.matchLocal(e, items);
        if (local != null) { showDetail(local); return; }
        // Not in the local library: chart detail page that aggregate-
        // searches every online source in its 播放资源 section.
        // (v0.7.30 sent the title to the FIRST source only; when that
        // source was a 豆瓣 aggregator the detail showed a fake
        // 豆瓣 line / 详情 episode and nothing playable.)
        showChartDetail(e, chartSource() == 1);
    }
    void showChartDetail(Douban.Entry e, boolean tmdb) {
        stopVideo();
        chartDetailOpen = true;
        onlineState = 0;
        curTab = 0;
        Core.Item it = tmdb ? Tmdb.toItem(e) : Douban.toItem(e);
        it.posterUrl = Douban.hiResPoster(it.posterUrl);
        StringBuilder meta = new StringBuilder();
        if (!e.year.isEmpty()) meta.append(e.year);
        if (!e.section.isEmpty())
            meta.append(meta.length() > 0 ? " · " : "").append(e.section);
        if (e.rating > 0) meta.append(meta.length() > 0 ? " · " : "")
                .append(String.format(java.util.Locale.ROOT, "%.1f", e.rating));
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(BG);
        page.addView(detailHero(it, e.title, meta.toString(), () -> {
            chartDetailOpen = false; onlineGen++; showHome(0);
        }));
        LinearLayout root = col();
        page.addView(root);
        final Online.Site[] firstSite = new Online.Site[1];
        final Online.Vod[] firstVod = new Online.Vod[1];
        final TextView[] playText = new TextView[1];
        final boolean[] aggSearching = {true};
        View actions = detailActions(
                Core.playButtonLabel(false, false), -1, () -> {
            if (firstVod[0] != null) {
                autoTried.clear();
                playAggQueueFrom(0);
            } else if (aggSearching[0])
                toast("正在全部源里找「" + e.title + "」，结果在下面");
            else showChartDetail(e, tmdb); // retry aggregate in place
        }, it, md5(it.videoUrl), () -> showMoreMenu(e.title,
                new String[]{"复制片名", "去在线页聚合搜"},
                new Runnable[]{() -> copyText("title", e.title), () -> {
                    chartDetailOpen = false; onlineGen++;
                    pendingSearchTitle = Douban.searchKeyword(e.title);
                    curTab = 2; showOnline();
                }}));
        try {
            playText[0] = (TextView) ((ViewGroup)
                    ((ViewGroup) actions).getChildAt(0)).getChildAt(1);
        } catch (Exception ignored) {}
        root.addView(actions);
        if (e.subtitle != null && e.subtitle.length() > 30)
            addPlotFold(root, e.subtitle, 10);
        root.addView(resourceHeader("本地没有 · 全部源聚合搜"));
        TextView status = tv("正在准备…", T_SMALL, SUB);
        status.setPadding(dp(4), dp(2), dp(4), dp(6));
        root.addView(status);
        LinearLayout results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        root.addView(results);
        LinearLayout emptyBox = new LinearLayout(this);
        emptyBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(emptyBox);
        page.addView(new View(this),
                new LinearLayout.LayoutParams(-1, dp(36)));
        setContentView(withNav(onlineScroll(page), 0));
        List<Online.Site> singles = Online.parseSinglePy(
                prefs.getString("online_single_py", "[]"));
        Runnable startSearch = () -> startChartAgg(e, singles, status,
                results, emptyBox, firstSite, firstVod, playText,
                aggSearching, false);
        boolean anySite = !singles.isEmpty();
        for (Online.Site s2 : onlineSites) if (s2.supported()) anySite = true;
        if (anySite) startSearch.run();
        else if (!savedConfigs().isEmpty()) {
            status.setText("正在加载在线配置，加载完自动搜「"
                    + Douban.searchKeyword(e.title) + "」…");
            autoLoadFirstValidConfig(status, startSearch, () -> {
                aggSearching[0] = false;
                if (playText[0] != null) playText[0].setText(
                        Core.playButtonLabel(false, false, false));
                status.setText("在线配置没加载出来，全部源都没法搜");
                chartAggEmpty(e, tmdb, emptyBox);
            });
        } else {
            aggSearching[0] = false;
            if (playText[0] != null) playText[0].setText(
                    Core.playButtonLabel(false, false, false));
            status.setText("还没加在线配置，没法搜播放资源");
            chartAggEmpty(e, tmdb, emptyBox);
        }
    }
    void chartAggEmpty(Douban.Entry e, boolean tmdb,
                       LinearLayout emptyBox) {
        emptyBox.removeAllViews();
        // Retry right here; sending the user to the online page to
        // press aggregate-search again was the dead end Niu hit.
        Button go = btnPrimary("聚合搜全部源「"
                + Douban.searchKeyword(e.title) + "」");
        go.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H_PRIMARY)));
        go.setOnClickListener(v -> showChartDetail(e, tmdb));
        emptyBox.addView(go);
    }
    void startChartAgg(Douban.Entry e, List<Online.Site> singles,
                       TextView status, LinearLayout results,
                       LinearLayout emptyBox, Online.Site[] firstSite,
                       Online.Vod[] firstVod, TextView[] playText,
                       boolean[] aggSearching, boolean fallbackTried) {
        String keyword = fallbackTried ? e.title
                : Douban.searchKeyword(e.title);
        runAggregateSearch(keyword, e.year, singles, status, results,
                new AggCb() {
            public void first(Online.Site s, Online.Vod v) {
                ui.post(() -> {
                    if (!chartDetailOpen) return;
                    firstSite[0] = s; firstVod[0] = v;
                    if (playText[0] != null)
                        playText[0].setText(Core.playButtonLabel(false, true));
                });
            }
            public void progress(int doneN, int totalN) {
                if (firstVod[0] == null && playText[0] != null)
                    playText[0].setText(
                            Core.aggSearchLabel(doneN, totalN));
            }
            public void done(int total) {
                if (!chartDetailOpen) return;
                if (total == 0 && !fallbackTried
                        && !keyword.equals(e.title)) {
                    status.setText("「" + keyword + "」没搜到，"
                            + "换原名「" + e.title + "」再搜一遍…");
                    startChartAgg(e, singles, status, results, emptyBox,
                            firstSite, firstVod, playText, aggSearching,
                            true);
                } else if (total == 0) {
                    aggSearching[0] = false;
                    if (playText[0] != null) playText[0].setText(
                            Core.playButtonLabel(false, false, false));
                    status.setText("全部源都没搜到能用的「" + e.title + "」");
                    chartAggEmpty(e, chartSource() == 1, emptyBox);
                }
            }
        }, null);
    }
    void refresh() {
        if (curTab == 0 && Douban.isChartMode(homeMode)
                && !curCategory.equals("收藏")) {
            chartRefresh();
            ensureChart(homeMode, false);
            return;
        }
        shown = new ArrayList<>();
        java.util.Set<String> disabled = disabledSrcIds();
        int visibleTotal = 0;
        for (Core.Item it : items) {
            if (!visibleItem(it, disabled)) continue;
            visibleTotal++;
            if (curCategory.equals("收藏")) {
                if (!isFav(it)) continue;
            } else if (curCategory.startsWith("片源：")) {
                if (!it.srcName.equals(curCategory.substring(3))) continue;
            } else if (!curCategory.equals("全部") && !it.category.equals(curCategory)) continue;
            if (!filterGenre.isEmpty() && !Core.listContains(it.genres, filterGenre)) continue;
            if (!filterActor.isEmpty() && !Core.listContains(it.actors, filterActor)) continue;
            if (!curQuery.isEmpty() && !it.title.toLowerCase().contains(curQuery.toLowerCase())) continue;
            shown.add(it);
        }
        if (sortMode == 1) {
            Collections.sort(shown, (a, b) -> a.title.compareToIgnoreCase(b.title));
        } else if (sortMode == 2) {
            Collections.sort(shown, (a, b) -> {
                int ya = parseYear(a.year), yb = parseYear(b.year);
                if (ya != yb) return Integer.compare(yb, ya); // newest first, unknown last
                return a.title.compareToIgnoreCase(b.title);
            });
        } else {
            Collections.sort(shown, (a, b) -> Long.compare(b.modified, a.modified));
        }
        shown = collapse(shown, false);
        // v0.7.26: 热播/Top250/榜单 are Douban charts (chartRefresh);
        // local 继续观看/最近添加 rows live on the 片库 page.
        // v0.7.22: header/subtitle counts follow the actual shown
        // list (热播 used to hardcode 0 above a full poster wall).
        if (homeAllHeader != null && homeAllHeader.getTag() instanceof TextView)
            ((TextView) homeAllHeader.getTag()).setText(shown.size() + " 部");
        if (homeModeSubTv != null && homeModeSubTv.isAttachedToWindow())
            homeModeSubTv.setText(homeModeSubBase + " · " + shown.size() + " 部");
        if (countTv != null) {
            java.util.Set<String> cats = new java.util.HashSet<>();
            int newCount = 0;
            for (Core.Item it : items) if (visibleItem(it, disabled)) {
                cats.add(it.category);
                if (isNew(it)) newCount++;
            }
            countTv.setText("入库 " + visibleTotal + " 部 · 片源 " + sourceCount()
                    + " · 分类 " + cats.size() + (newCount > 0 ? " · 新 " + newCount : "")
                    + (demoMode ? "（演示）" : ""));
        }
        layoutGridWindow();
        if (adapter != null) adapter.notifyDataSetChanged();
        if (emptyTv != null && emptyTv.isAttachedToWindow()) {
            String msg = null;
            if (shown.isEmpty() && !scanning) {
                if (items.isEmpty())
                    msg = "还没有入库的影片\n点顶部工具行「▦ 片源」填好 WebDAV 地址和密码，再点扫描；\n也可以先去「设置」看演示海报墙。";
                else if (!curQuery.isEmpty())
                    msg = "没搜到「" + curQuery + "」\n换个片名试试，或清空搜索看全部。";
                else if (curCategory.equals("收藏"))
                    msg = "还没有收藏\n点开一部影片点 ☆ 收藏，\n或在海报墙上长按海报。";
                else msg = "这个分类下还没有影片\n换个分类看看，或重新扫描片源。";
            }
            emptyTv.setText(msg == null ? "" : msg);
            emptyTv.setVisibility(msg == null ? View.GONE : View.VISIBLE);
        }
        // Grid height/spacers already set by layoutGridWindow() above:
        // only the bound window exists as views, spacers keep the rest.
    }

    // ---------- Settings (multiple sources) ----------
    void showSettings() { showSettings(loadSources()); }
    void showSettings(List<Source> list, int expandIdx) {
        srcExpanded = expandIdx;
        showSettings(list);
    }
    // Sources page: fixed header (title + 全部测试/添加) and fixed save bar,
    // cards scroll between them. Each source is folded to one compact row
    // (name + address + test dot + 启用 + arrow); tap to expand its form.
    void showSettings(List<Source> list) {
        if (srcExpanded >= list.size()) srcExpanded = -1;
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(BG);
        page.setPadding(dp(padDp()), dp(isTv() ? 27 : 8), dp(padDp()), dp(isTv() ? 27 : 10));
        TextView h = tv("片源", T_TITLE, TXT); h.getPaint().setFakeBoldText(true);
        page.addView(h);
        TextView sub = tv("启用的合并扫进海报墙 · 密码只存本机 · 点卡片展开编辑", T_CAPTION, SUB);
        sub.setSingleLine(true);
        sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        sub.setPadding(dp(2), dp(3), dp(2), dp(8));
        page.addView(sub);
        List<EditText[]> fields = new ArrayList<>();
        List<CheckBox> checks = new ArrayList<>();
        List<Button> testBtns = new ArrayList<>();
        List<TextView> testTvs = new ArrayList<>();
        List<TextView> sumTvs = new ArrayList<>();
        List<TextView> dotTvs = new ArrayList<>();
        // Fixed action row: always findable however many sources there are.
        LinearLayout actRow = new LinearLayout(this);
        actRow.setOrientation(LinearLayout.HORIZONTAL);
        Button bTestAll = btn("全部测试");
        Button bAddTop = btn("＋ 添加片源");
        LinearLayout.LayoutParams actLp1 = new LinearLayout.LayoutParams(0, dp(BTN_H), 1);
        actLp1.setMargins(0, 0, dp(4), 0);
        LinearLayout.LayoutParams actLp2 = new LinearLayout.LayoutParams(0, dp(BTN_H), 1);
        actLp2.setMargins(dp(4), 0, 0, 0);
        actRow.addView(bTestAll, actLp1);
        actRow.addView(bAddTop, actLp2);
        page.addView(actRow);
        View srcSum = summaryCard();
        if (srcSum != null) page.addView(srcSum);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(0, dp(4), 0, dp(24));
        sv.addView(root);
        page.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        for (int i = 0; i < list.size(); i++) {
            Source src = list.get(i);
            boolean expanded = i == srcExpanded;
            LinearLayout card = cardBox();
            card.setPadding(dp(CARD_PAD), dp(12), dp(CARD_PAD), dp(12));
            // Folded summary row (always visible)
            LinearLayout headRow = new LinearLayout(this);
            headRow.setOrientation(LinearLayout.HORIZONTAL);
            headRow.setGravity(Gravity.CENTER_VERTICAL);
            String lastMsg = srcTestMsg.get(src.id);
            Integer lastColor = srcTestColor.get(src.id);
            TextView dot = tv("●", T_NAV, lastColor != null ? lastColor : DOT_OFF);
            dot.setPadding(0, 0, dp(8), 0);
            headRow.addView(dot);
            dotTvs.add(dot);
            LinearLayout headCol = new LinearLayout(this);
            headCol.setOrientation(LinearLayout.VERTICAL);
            TextView head = tv(src.name, T_SECTION, TXT);
            head.getPaint().setFakeBoldText(true);
            head.setSingleLine(true);
            head.setEllipsize(android.text.TextUtils.TruncateAt.END);
            headCol.addView(head);
            TextView addrTv = tv(src.url.trim().isEmpty()
                    ? "还没填地址" : Core.decodePath(src.url.trim()), T_CAPTION, SUB);
            addrTv.setSingleLine(true);
            addrTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
            addrTv.setPadding(0, dp(2), 0, 0);
            headCol.addView(addrTv);
            TextView sumTv = tv(lastMsg == null ? "" : lastMsg, T_CAPTION,
                    lastColor != null ? lastColor : SUB);
            sumTv.setSingleLine(true);
            sumTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
            sumTv.setPadding(0, dp(2), 0, 0);
            sumTv.setVisibility(lastMsg == null || lastMsg.isEmpty()
                    ? View.GONE : View.VISIBLE);
            headCol.addView(sumTv);
            sumTvs.add(sumTv);
            headRow.addView(headCol, new LinearLayout.LayoutParams(0, -2, 1));
            CheckBox eEn = new CheckBox(this);
            eEn.setText("启用");
            eEn.setTextColor(TXT); eEn.setTextSize(T_SMALL);
            eEn.setChecked(src.enabled);
            eEn.setPadding(dp(2), 0, 0, 0);
            headRow.addView(eEn);
            checks.add(eEn);
            TextView arrow = tv(expanded ? "▾" : "▸", T_SECTION, SUB);
            arrow.setPadding(dp(6), 0, dp(2), 0);
            headRow.addView(arrow);
            headRow.setBackground(stateBg(0x00000000, CARD2, R_BTN));
            headRow.setPadding(dp(6), dp(4), dp(2), dp(4));
            card.addView(headRow);
            final int sidx = i;
            headRow.setOnClickListener(v -> {
                List<Source> cur = collectSources(list, fields, checks);
                showSettings(cur, srcExpanded == sidx ? -1 : sidx);
            });
            // Expanded edit form (views always exist so collect/test-all work folded)
            LinearLayout form = new LinearLayout(this);
            form.setOrientation(LinearLayout.VERTICAL);
            form.setVisibility(expanded ? View.VISIBLE : View.GONE);
            form.addView(label("名称（可空，默认片源" + (i + 1) + "）"));
            EditText eName = field("片源" + (i + 1), src.name, false); form.addView(eName);
            form.addView(label("地址（CD2 的 WebDAV）"));
            EditText eUrl = field("http://127.0.0.1:29798/dav", src.url, false); form.addView(eUrl);
            form.addView(label("用户名"));
            EditText eUser = field("DAV 用户名", src.user, false); form.addView(eUser);
            form.addView(label("密码（CD2 的 DAV 密码）"));
            EditText ePass = field("填 DAV 密码", src.pass, true);
            ePass.setPadding(dp(12), dp(8), dp(66), dp(8));
            FrameLayout passWrap = new FrameLayout(this);
            passWrap.addView(ePass, new FrameLayout.LayoutParams(-1, dp(FIELD_H)));
            Button bEye = btn("显示");
            bEye.setTextSize(T_SMALL); bEye.setTextColor(btnTextColors(ACC));
            bEye.setBackground(stateBg(0x00000000, CARD2, R_BTN));
            bEye.setPadding(dp(6), 0, dp(6), 0);
            FrameLayout.LayoutParams eyeLp = new FrameLayout.LayoutParams(dp(58), dp(40),
                    Gravity.END | Gravity.CENTER_VERTICAL);
            eyeLp.setMargins(0, 0, dp(3), 0);
            bEye.setLayoutParams(eyeLp);
            final boolean[] shown = {false};
            bEye.setOnClickListener(v -> {
                shown[0] = !shown[0];
                int sel = ePass.getSelectionEnd();
                ePass.setInputType(InputType.TYPE_CLASS_TEXT | (shown[0]
                        ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                        : InputType.TYPE_TEXT_VARIATION_PASSWORD));
                if (sel >= 0) ePass.setSelection(Math.min(sel, ePass.getText().length()));
                bEye.setText(shown[0] ? "隐藏" : "显示");
            });
            passWrap.addView(bEye);
            form.addView(passWrap);
            fields.add(new EditText[]{eName, eUrl, eUser, ePass});
            LinearLayout srcRow = new LinearLayout(this);
            srcRow.setOrientation(LinearLayout.HORIZONTAL);
            srcRow.setPadding(0, dp(8), 0, 0);
            Button bBrowse = btn("浏览目录");
            Button bOnly = btn("仅扫此源");
            Button bTest = btn("测试连接");
            bBrowse.setTextSize(T_SMALL); bOnly.setTextSize(T_SMALL); bTest.setTextSize(T_SMALL);
            bBrowse.setOnClickListener(v -> {
                List<Source> cur = collectSources(list, fields, checks);
                Source one = cur.get(sidx);
                if (one.url.trim().isEmpty()) { toast("先填这个片源的地址，再浏览目录"); return; }
                showBrowse(cur, sidx, one.url.trim());
            });
            bOnly.setOnClickListener(v -> {
                List<Source> cur = collectSources(list, fields, checks);
                cur.get(sidx).enabled = true;
                saveSources(cur);
                demoMode = false; showHome(0); startScan(cur.get(sidx).id);
            });
            TextView testTv = tv(lastMsg == null ? "" : lastMsg, T_CAPTION,
                    lastColor != null ? lastColor : SUB);
            testTv.setPadding(dp(2), dp(6), dp(2), 0);
            testTv.setVisibility(lastMsg == null || lastMsg.isEmpty()
                    ? View.GONE : View.VISIBLE);
            bTest.setOnClickListener(v -> testSource(list, fields, checks, sidx,
                    bTest, testTv, sumTv, dot, null));
            LinearLayout.LayoutParams rLp1 = new LinearLayout.LayoutParams(0, dp(BTN_H), 1);
            rLp1.setMargins(0, 0, dp(3), 0);
            LinearLayout.LayoutParams rLp2 = new LinearLayout.LayoutParams(0, dp(BTN_H), 1);
            rLp2.setMargins(dp(3), 0, dp(3), 0);
            LinearLayout.LayoutParams rLp3 = new LinearLayout.LayoutParams(0, dp(BTN_H), 1);
            rLp3.setMargins(dp(3), 0, 0, 0);
            srcRow.addView(bBrowse, rLp1);
            srcRow.addView(bOnly, rLp2);
            srcRow.addView(bTest, rLp3);
            form.addView(srcRow);
            form.addView(testTv);
            testBtns.add(bTest);
            testTvs.add(testTv);
            if (list.size() > 1) {
                LinearLayout delRow = new LinearLayout(this);
                delRow.setOrientation(LinearLayout.HORIZONTAL);
                delRow.setGravity(Gravity.END);
                Button bDel = btn("删除此源");
                bDel.setTextSize(T_SMALL);
                bDel.setTextColor(btnTextColors(ERR));
                bDel.setBackground(stateBg(0x00000000, CARD2, R_BTN));
                bDel.setLayoutParams(new LinearLayout.LayoutParams(-2, dp(40)));
                bDel.setOnClickListener(v -> {
                    List<Source> cur = collectSources(list, fields, checks);
                    srcTestMsg.remove(cur.get(sidx).id);
                    srcTestColor.remove(cur.get(sidx).id);
                    cur.remove(sidx);
                    showSettings(cur, -1);
                });
                delRow.addView(bDel);
                form.addView(delRow);
            }
            card.addView(form);
            root.addView(card);
        }
        bTestAll.setOnClickListener(v -> {
            List<Integer> on = new ArrayList<>();
            for (int i = 0; i < checks.size(); i++) if (checks.get(i).isChecked()) on.add(i);
            if (on.isEmpty()) { toast("没有启用的片源，先勾选「启用」再测"); return; }
            bTestAll.setEnabled(false);
            bTestAll.setText("全部测试中…");
            final int[] left = {on.size()};
            for (int idx : on) {
                testSource(list, fields, checks, idx, testBtns.get(idx),
                        testTvs.get(idx), sumTvs.get(idx), dotTvs.get(idx), () -> {
                    if (--left[0] <= 0) {
                        bTestAll.setEnabled(true);
                        bTestAll.setText("全部测试");
                    }
                });
            }
        });
        bAddTop.setOnClickListener(v -> {
            List<Source> cur = collectSources(list, fields, checks);
            cur.add(new Source("s" + System.currentTimeMillis(),
                    "片源" + (cur.size() + 1), "", "", ""));
            showSettings(cur, cur.size() - 1); // new source opens expanded
        });
        Button bSave = btnPrimary("保存并扫描全部片源");
        bSave.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H_PRIMARY)));
        page.addView(bSave);
        statusTv = tv("", T_CAPTION, SUB);
        statusTv.setVisibility(View.GONE);
        statusTv.setSingleLine(true);
        statusTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        page.addView(statusTv);
        bSave.setOnClickListener(v -> {
            saveSources(collectSources(list, fields, checks));
            demoMode = false; showHome(0); startScan();
        });
        setContentView(withNav(page, 1));
        focusFirst(page);
    }
    List<Source> collectSources(List<Source> list, List<EditText[]> fields,
                                 List<CheckBox> checks) {
        List<Source> out = new ArrayList<>();
        for (int i = 0; i < list.size() && i < fields.size(); i++) {
            EditText[] f = fields.get(i);
            String name = f[0].getText().toString().trim();
            Source src = new Source(list.get(i).id,
                    name.isEmpty() ? "片源" + (i + 1) : name,
                    f[1].getText().toString().trim(),
                    f[2].getText().toString().trim(),
                    f[3].getText().toString());
            src.enabled = i < checks.size() ? checks.get(i).isChecked() : list.get(i).enabled;
            out.add(src);
        }
        return out;
    }
    // Show a test result in the expanded form AND the folded summary row,
    // and remember it per source so folding/re-rendering keeps the ✓/✗.
    void showTestResult(Source src, TextView resultTv, TextView sumTv,
                        TextView dotTv, int color, String msg) {
        srcTestMsg.put(src.id, msg);
        srcTestColor.put(src.id, color);
        resultTv.setVisibility(View.VISIBLE);
        resultTv.setTextColor(color);
        resultTv.setText(msg);
        if (sumTv != null) {
            sumTv.setVisibility(View.VISIBLE);
            sumTv.setTextColor(color);
            sumTv.setText(msg);
        }
        if (dotTv != null) dotTv.setTextColor(color);
    }
    // Test one source with the values currently typed in its card:
    // one PROPFIND Depth:1, short timeout, no scan, index untouched.
    void testSource(List<Source> list, List<EditText[]> fields, List<CheckBox> checks,
                    int idx, Button btn, TextView resultTv, TextView sumTv,
                    TextView dotTv, Runnable onDone) {
        if (!btn.isEnabled()) { if (onDone != null) onDone.run(); return; }
        Source src = collectSources(list, fields, checks).get(idx);
        String url = src.url.trim();
        if (url.isEmpty()) {
            showTestResult(src, resultTv, sumTv, dotTv, ERR,
                    "✗ 还没填地址，先填这个片源的 WebDAV 地址再测");
            if (onDone != null) onDone.run();
            return;
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            showTestResult(src, resultTv, sumTv, dotTv, ERR,
                    "✗ 地址格式不对：要以 http:// 或 https:// 开头，如 http://127.0.0.1:29798/dav");
            if (onDone != null) onDone.run();
            return;
        }
        btn.setEnabled(false);
        btn.setText("测试中…");
        resultTv.setVisibility(View.VISIBLE);
        resultTv.setTextColor(SUB);
        resultTv.setText("正在连 " + Core.decodePath(url) + " …");
        if (sumTv != null) {
            sumTv.setVisibility(View.VISIBLE);
            sumTv.setTextColor(SUB);
            sumTv.setText("测试中…");
        }
        String base = url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
        pool.execute(() -> {
            long t0 = System.currentTimeMillis();
            String msg; int color;
            try {
                Core.HttpResult res = Core.propfind(Core.encodeUrl(base) + "/", authOf(src), 8000);
                long ms = System.currentTimeMillis() - t0;
                if (res.code >= 200 && res.code < 300) {
                    int dirs = 0, files = 0;
                    for (Core.Entry e : Core.parsePropfind(res.body)) {
                        if (e.name().isEmpty() || Core.isSelfHref(e.href, base)) continue;
                        if (e.isDir) dirs++; else files++;
                    }
                    color = OK;
                    msg = "✓ 通了 · 用时 " + ms + " ms · 看到 " + dirs + " 个文件夹 / "
                            + files + " 个文件（HTTP " + res.code + "）";
                } else {
                    color = ERR;
                    msg = "✗ 不通：" + Core.errorHint(res.code);
                }
            } catch (Exception ex) {
                String hint = Core.netHint(ex.getMessage());
                color = ERR;
                msg = "✗ 不通：" + (hint != null ? hint
                        : (ex.getMessage() == null ? "连接失败，检查地址和 CD2 是否在运行" : ex.getMessage()));
            }
            String fmsg = msg; int fcolor = color;
            ui.post(() -> {
                showTestResult(src, resultTv, sumTv, dotTv, fcolor, fmsg);
                btn.setEnabled(true);
                btn.setText("测试连接");
                if (onDone != null) onDone.run();
            });
        });
    }
    // Browse sub-folders of a source (PROPFIND), tap to go deeper, then
    // "选当前目录" writes the path back as the source start URL.
    void showBrowse(List<Source> list, int idx, String url) {
        Source src = list.get(idx);
        ScrollView sv = new ScrollView(this); sv.setBackgroundColor(BG);
        LinearLayout root = col(); sv.addView(root);
        TextView bh = tv("浏览目录 · " + src.name, T_TITLE, TXT); bh.getPaint().setFakeBoldText(true);
        bh.setMaxLines(1);
        bh.setEllipsize(android.text.TextUtils.TruncateAt.END);
        root.addView(bh);
        TextView curTv = tv("当前目录：" + Core.decodePath(url), T_SMALL, ACC);
        curTv.setTextIsSelectable(true);
        curTv.setPadding(0, dp(4), 0, dp(4));
        root.addView(curTv);
        TextView st = tv("正在列目录…", T_SMALL, SUB);
        st.setPadding(dp(2), dp(6), dp(2), dp(8));
        st.setLineSpacing(dp(3), 1.1f);
        root.addView(st);
        LinearLayout dirsBox = new LinearLayout(this);
        dirsBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(dirsBox);
        String parent = parentUrl(url);
        if (parent != null) {
            Button bUp = btn("↑ 上一级");
            bUp.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H)));
            bUp.setOnClickListener(v -> showBrowse(list, idx, parent));
            root.addView(bUp);
        }
        Button bPick = btnPrimary("选当前目录");
        bPick.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H_PRIMARY)));
        bPick.setOnClickListener(v -> {
            list.get(idx).url = url;
            saveSources(list);
            toast("已选：" + Core.decodePath(url));
            showSettings(list, idx);
        });
        root.addView(bPick);
        Button bBack = btn("返回片源（不改）");
        bBack.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H)));
        bBack.setOnClickListener(v -> showSettings(list, idx));
        root.addView(bBack);
        setContentView(sv);
        focusFirst(root);
        pool.execute(() -> {
            List<String[]> dirs = new ArrayList<>(); // {name, childUrl}
            String err = null;
            try {
                Core.HttpResult res = Core.propfind(Core.encodeUrl(url) + "/", authOf(src));
                if (res.code < 200 || res.code >= 300) err = Core.errorHint(res.code);
                else {
                    for (Core.Entry e : Core.parsePropfind(res.body)) {
                        if (!e.isDir || e.name().isEmpty()) continue;
                        if (Core.isSelfHref(e.href, url)) continue;
                        String child = Core.joinUrl(url, e.name());
                        boolean dup = false;
                        for (String[] d : dirs) if (d[1].equals(child)) dup = true;
                        if (!dup) dirs.add(new String[]{e.name(), child});
                    }
                    Collections.sort(dirs, (a, b) -> a[0].compareTo(b[0]));
                }
            } catch (Exception ex) {
                String hint = Core.netHint(ex.getMessage());
                err = hint != null ? hint : "列目录失败：" + ex.getMessage();
            }
            String ferr = err;
            ui.post(() -> {
                if (ferr != null) { st.setText(ferr); return; }
                st.setText(dirs.isEmpty() ? "这个目录下没有子文件夹，可以直接选当前目录。"
                        : "点文件夹进去，选好后点「选当前目录」：");
                for (String[] d : dirs) {
                    Button b = btn("▸  " + d[0]);
                    b.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H)));
                    b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                    b.setPadding(dp(14), dp(4), dp(12), dp(4));
                    b.setOnClickListener(v -> showBrowse(list, idx, d[1]));
                    dirsBox.addView(b);
                }
            });
        });
    }
    String parentUrl(String url) {
        String u = url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
        int scheme = u.indexOf("://");
        int slash = u.lastIndexOf('/');
        if (scheme < 0 || slash <= scheme + 2) return null;
        String parent = u.substring(0, slash);
        // Keep at least host + one segment (e.g. /dav) so we never browse the host root.
        String afterHost = parent.substring(scheme + 3);
        if (!afterHost.contains("/")) return null;
        return parent;
    }

    // ---------- WebDAV sources (multiple) ----------
    static class Source {
        String id = "", name = "", url = "", user = "", pass = "";
        boolean enabled = true;
        Source() {}
        Source(String id, String name, String url, String user, String pass) {
            this.id = id; this.name = name; this.url = url; this.user = user; this.pass = pass;
        }
    }
    // Sources live in prefs "sources" (JSON). The old single url/user/pass
    // setting migrates to the first source on first load, nothing is lost.
    List<Source> loadSources() {
        List<Source> out = new ArrayList<>();
        try {
            String s = prefs.getString("sources", "");
            if (!s.isEmpty()) {
                JSONArray arr = new JSONArray(s);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    Source src = new Source(o.optString("id", "s" + (i + 1)),
                            o.optString("name"), o.optString("url"),
                            o.optString("user"), o.optString("pass"));
                    src.enabled = o.optBoolean("en", true);
                    out.add(src);
                }
            }
        } catch (Exception ignored) { out = new ArrayList<>(); }
        if (out.isEmpty()) {
            out.add(new Source("s1", "片源1",
                    prefs.getString("url", ""),
                    prefs.getString("user", ""),
                    prefs.getString("pass", "")));
            saveSources(out);
        }
        for (int i = 0; i < out.size(); i++) {
            if (out.get(i).id.isEmpty()) out.get(i).id = "s" + (i + 1) + "_" + System.currentTimeMillis();
            if (out.get(i).name.trim().isEmpty()) out.get(i).name = "片源" + (i + 1);
        }
        return out;
    }
    void saveSources(List<Source> list) {
        try {
            JSONArray arr = new JSONArray();
            for (int i = 0; i < list.size(); i++) {
                Source src = list.get(i);
                if (src.name.trim().isEmpty()) src.name = "片源" + (i + 1);
                JSONObject o = new JSONObject();
                o.put("id", src.id); o.put("name", src.name.trim());
                o.put("url", src.url.trim()); o.put("user", src.user.trim());
                o.put("pass", src.pass); o.put("en", src.enabled);
                arr.put(o);
            }
            SharedPreferences.Editor ed = prefs.edit().putString("sources", arr.toString());
            if (!list.isEmpty()) // keep legacy keys in sync with the first source
                ed.putString("url", list.get(0).url.trim())
                  .putString("user", list.get(0).user.trim())
                  .putString("pass", list.get(0).pass);
            ed.apply();
        } catch (Exception ignored) {}
    }
    String authOf(Source src) {
        return "Basic " + Base64.encodeToString(
                (src.user + ":" + src.pass).getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
    }
    // Auth for an item = its own source's credentials (by id, then name,
    // then first source, then the legacy single setting).
    String authFor(Core.Item it) {
        if (it.srcId != null && (it.srcId.startsWith("online")
                || it.srcId.startsWith("chart"))) return null;
        if (it.videoUrl != null && (it.videoUrl.startsWith("douban://")
                || it.videoUrl.startsWith("tmdb://"))) return null;
        List<Source> list = loadSources();
        for (Source s : list) if (!it.srcId.isEmpty() && s.id.equals(it.srcId)) return authOf(s);
        for (Source s : list) if (!it.srcName.isEmpty() && s.name.equals(it.srcName)) return authOf(s);
        if (!list.isEmpty()) return authOf(list.get(0));
        return "Basic " + Base64.encodeToString((prefs.getString("user", "") + ":"
                + prefs.getString("pass", "")).getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
    }
    HttpURLConnection conn(String url, String method, String auth) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(10000); c.setReadTimeout(20000);
        if (auth != null) c.setRequestProperty("Authorization", auth);
        c.setInstanceFollowRedirects(true);
        return c;
    }
    String readAll(InputStream in, int limit) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192]; int n;
        while ((n = in.read(buf)) > 0) { bos.write(buf, 0, n); if (bos.size() > limit) break; }
        return bos.toString("UTF-8");
    }
    static class DirTask { String url, rel; int depth; DirTask(String u, String r, int d) { url = u; rel = r; depth = d; } }

    static class ScanJob {
        Core.ScanCheckpoint cp;
        List<Core.Item> foundBefore = new ArrayList<>();
        List<Core.Item> currentMine = Collections.synchronizedList(new ArrayList<>());
        List<String> parts = new ArrayList<>(), lines = new ArrayList<>();
        List<String> prevUrls = new ArrayList<>();
        java.util.Set<String> okIds = new java.util.HashSet<>();
        java.util.Set<String> completedIds = new java.util.HashSet<>();
        ScanStats statsTotal = new ScanStats(), currentStats = new ScanStats();
        final Object statsLock = new Object();
        boolean resumed;
        int resumeScannedDirs, resumeFoundItems;
        int generation, writeSeq;
        long lastWriteAt;
        int lastWriteDirs;
        boolean writing, dirty;
    }
    static class CheckpointState {
        Core.ScanCheckpoint cp;
        String invalidReason = "";
    }
    static class CheckpointSnapshot {
        Core.ScanCheckpoint cp;
        int generation, seq;
        List<Core.Item> foundBefore, current;
        List<String> parts, lines, prevUrls;
        java.util.Set<String> okIds, completedIds;
        ScanStats statsTotal, currentStats;
    }
    static class ResumePayload {
        List<Core.Item> foundBefore = new ArrayList<>(), current = new ArrayList<>();
        List<String> parts = new ArrayList<>(), lines = new ArrayList<>(), prevUrls = new ArrayList<>();
        java.util.Set<String> okIds = new java.util.HashSet<>();
        java.util.Set<String> completedIds = new java.util.HashSet<>();
        ScanStats statsTotal = new ScanStats(), currentStats = new ScanStats();
    }

    List<String> sourceIds(List<Source> sources) {
        List<String> out = new ArrayList<>();
        for (Source s : sources) out.add(s.id);
        return out;
    }
    Map<String, String> sourceFingerprints(List<Source> sources) {
        Map<String, String> out = new HashMap<>();
        for (Source s : sources)
            out.put(s.id, Core.sourceFingerprint(s.id, s.url, s.user, s.pass, s.enabled));
        return out;
    }
    File checkpointFile() { return new File(getFilesDir(), "scan-checkpoint.txt"); }
    CheckpointState loadCheckpointState() {
        File f = checkpointFile();
        long stamp = f.exists() ? f.lastModified() * 1000003L + f.length() : 0;
        synchronized (checkpointStateLock) {
            if (checkpointCacheLoaded && stamp == checkpointCacheStamp) {
                CheckpointState st = new CheckpointState();
                st.cp = checkpointCache;
                st.invalidReason = checkpointInvalidReason;
                return st;
            }
        }
        CheckpointState st = new CheckpointState();
        if (f.exists()) {
            try {
                String text = readAll(new FileInputStream(f), 64_000_000);
                st.cp = Core.decodeCheckpoint(text);
                List<Source> sources = loadSources();
                st.invalidReason = Core.checkpointInvalidReason(st.cp,
                        sourceIds(sources), sourceFingerprints(sources));
            } catch (Exception e) {
                st.cp = null;
                st.invalidReason = "断点文件损坏或版本不对，已失效";
            }
        }
        synchronized (checkpointStateLock) {
            checkpointCache = st.cp;
            checkpointInvalidReason = st.invalidReason;
            checkpointCacheStamp = stamp;
            checkpointCacheLoaded = true;
        }
        return st;
    }
    void clearCheckpoint() {
        synchronized (checkpointFileLock) {
            checkpointGeneration++;
            lastCheckpointWrittenSeq = 0;
            try { checkpointFile().delete(); } catch (Exception ignored) {}
            try { new File(getFilesDir(), "scan-checkpoint.txt.tmp").delete(); }
            catch (Exception ignored) {}
        }
        synchronized (checkpointStateLock) {
            checkpointCache = null;
            checkpointInvalidReason = "";
            checkpointCacheStamp = 0;
            checkpointCacheLoaded = true;
        }
    }
    void abandonCheckpoint() {
        new AlertDialog.Builder(this)
                .setTitle("放弃上次扫描断点？")
                .setMessage("已入库的影片不会删，只是下次扫描要从头扫。")
                .setNegativeButton("取消", null)
                .setPositiveButton("放弃断点", (d, w) -> {
                    clearCheckpoint();
                    toast("已放弃上次扫描断点");
                    showHome(0);
                })
                .show();
    }
    void resumeCheckpoint() {
        CheckpointState st = loadCheckpointState();
        if (st.cp == null) { toast("没有可继续的扫描断点"); return; }
        if (!st.invalidReason.isEmpty()) { toast(st.invalidReason); showHome(0); return; }
        startScan(st.cp.onlyId.isEmpty() ? null : st.cp.onlyId, st.cp);
    }
    Core.Item copyItem(Core.Item it) {
        Core.Item o = new Core.Item();
        o.title = it.title; o.year = it.year; o.plot = it.plot; o.category = it.category;
        o.videoUrl = it.videoUrl; o.posterUrl = it.posterUrl; o.fileName = it.fileName;
        o.backdropUrl = it.backdropUrl; o.logoUrl = it.logoUrl;
        o.nfoUrl = it.nfoUrl; o.srcId = it.srcId; o.srcName = it.srcName;
        o.actors = it.actors; o.genres = it.genres; o.rating = it.rating; o.runtime = it.runtime;
        o.subtitleUrl = it.subtitleUrl; o.subtitleName = it.subtitleName;
        o.nfoChecked = it.nfoChecked; o.modified = it.modified; o.size = it.size;
        o.nfoSize = it.nfoSize; o.nfoModified = it.nfoModified;
        o.demo = it.demo; o.demoSeed = it.demoSeed;
        return o;
    }
    JSONObject itemToJson(Core.Item it) throws Exception {
        JSONObject o = new JSONObject();
        o.put("t", it.title); o.put("y", it.year); o.put("p", it.plot);
        o.put("c", it.category); o.put("v", it.videoUrl); o.put("po", it.posterUrl);
                o.put("bd", it.backdropUrl); o.put("lg", it.logoUrl);
        o.put("f", it.fileName); o.put("m", it.modified); o.put("n", it.nfoUrl);
        o.put("si", it.srcId); o.put("sn", it.srcName); o.put("z", it.size);
        o.put("ac", it.actors); o.put("ge", it.genres);
        o.put("ra", it.rating); o.put("rt", it.runtime);
        o.put("su", it.subtitleUrl); o.put("sun", it.subtitleName);
        o.put("nc", it.nfoChecked); o.put("nz", it.nfoSize); o.put("nm", it.nfoModified);
        return o;
    }
    Core.Item itemFromJson(JSONObject o) {
        Core.Item it = new Core.Item();
        it.title = o.optString("t"); it.year = o.optString("y"); it.plot = o.optString("p");
        it.category = o.optString("c", "未分类"); it.videoUrl = o.optString("v");
        it.posterUrl = o.optString("po"); it.fileName = o.optString("f");
                it.backdropUrl = o.optString("bd"); it.logoUrl = o.optString("lg");
        it.modified = o.optLong("m"); it.nfoUrl = o.optString("n");
        it.srcId = o.optString("si"); it.srcName = o.optString("sn"); it.size = o.optLong("z");
        it.actors = o.optString("ac"); it.genres = o.optString("ge");
        it.rating = o.optString("ra"); it.runtime = o.optString("rt");
        it.subtitleUrl = o.optString("su"); it.subtitleName = o.optString("sun");
        it.nfoChecked = o.optBoolean("nc");
        it.nfoSize = o.optLong("nz"); it.nfoModified = o.optLong("nm");
        return it;
    }
    JSONArray itemsToJson(List<Core.Item> list) throws Exception {
        JSONArray arr = new JSONArray();
        for (Core.Item it : list) arr.put(itemToJson(it));
        return arr;
    }
    List<Core.Item> itemsFromJson(JSONArray arr) {
        List<Core.Item> out = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        if (arr != null) for (int i = 0; i < arr.length(); i++) {
            Core.Item it = itemFromJson(arr.optJSONObject(i) == null
                    ? new JSONObject() : arr.optJSONObject(i));
            if (!it.videoUrl.isEmpty() && seen.add(it.videoUrl)) out.add(it);
        }
        return out;
    }
    JSONArray stringsToJson(java.util.Collection<String> list) {
        JSONArray arr = new JSONArray();
        if (list != null) for (String s : list) arr.put(s == null ? "" : s);
        return arr;
    }
    List<String> stringsFromJson(JSONArray arr) {
        List<String> out = new ArrayList<>();
        if (arr != null) for (int i = 0; i < arr.length(); i++)
            out.add(arr.optString(i));
        return out;
    }
    ScanStats copyStats(ScanStats s) {
        ScanStats o = new ScanStats();
        if (s == null) return o;
        o.dirs = s.dirs; o.dirsOk = s.dirsOk; o.backoffs = s.backoffs;
        o.reused = s.reused; o.nfoPending = s.nfoPending; o.skippedDirs = s.skippedDirs;
        o.videosFound = s.videosFound; o.filesSeen = s.filesSeen;
        o.depthSkipped = s.depthSkipped; o.capSkippedDirs = s.capSkippedDirs;
        o.capSkippedItems = s.capSkippedItems; o.duplicateSkipped = s.duplicateSkipped;
        o.maxConcurrency = s.maxConcurrency; o.capHit = s.capHit;
        o.method = s.method; o.infinityNote = s.infinityNote;
        o.failReasons.putAll(s.failReasons);
        o.unknownExt.putAll(s.unknownExt);
        o.failedDirs.addAll(s.failedDirs);
        return o;
    }
    JSONObject statsToJson(ScanStats s) throws Exception {
        JSONObject o = new JSONObject();
        o.put("dirs", s.dirs); o.put("dirsOk", s.dirsOk); o.put("backoffs", s.backoffs);
        o.put("reused", s.reused); o.put("nfoPending", s.nfoPending);
        o.put("skippedDirs", s.skippedDirs); o.put("videosFound", s.videosFound);
        o.put("filesSeen", s.filesSeen); o.put("depthSkipped", s.depthSkipped);
        o.put("capSkippedDirs", s.capSkippedDirs); o.put("capSkippedItems", s.capSkippedItems);
        o.put("duplicateSkipped", s.duplicateSkipped); o.put("maxConcurrency", s.maxConcurrency);
        o.put("capHit", s.capHit); o.put("method", s.method);
        o.put("infinityNote", s.infinityNote);
        JSONObject fr = new JSONObject();
        for (Map.Entry<String, Integer> e : s.failReasons.entrySet()) fr.put(e.getKey(), e.getValue());
        o.put("failReasons", fr);
        JSONObject ue = new JSONObject();
        for (Map.Entry<String, Integer> e : s.unknownExt.entrySet()) ue.put(e.getKey(), e.getValue());
        o.put("unknownExt", ue);
        JSONArray fd = new JSONArray();
        for (Core.FailedDir d : s.failedDirs) {
            JSONObject x = new JSONObject();
            x.put("s", d.srcId); x.put("r", d.rel);
            x.put("d", d.depth); x.put("why", d.reason);
            fd.put(x);
        }
        o.put("failedDirs", fd);
        return o;
    }
    ScanStats statsFromJson(JSONObject o) {
        ScanStats s = new ScanStats();
        if (o == null) return s;
        s.dirs = o.optInt("dirs"); s.dirsOk = o.optInt("dirsOk");
        s.backoffs = o.optInt("backoffs"); s.reused = o.optInt("reused");
        s.nfoPending = o.optInt("nfoPending"); s.skippedDirs = o.optInt("skippedDirs");
        s.videosFound = o.optInt("videosFound"); s.filesSeen = o.optInt("filesSeen");
        s.depthSkipped = o.optInt("depthSkipped");
        s.capSkippedDirs = o.optInt("capSkippedDirs");
        s.capSkippedItems = o.optInt("capSkippedItems");
        s.duplicateSkipped = o.optInt("duplicateSkipped");
        s.maxConcurrency = o.optInt("maxConcurrency"); s.capHit = o.optBoolean("capHit");
        s.method = o.optString("method"); s.infinityNote = o.optString("infinityNote");
        JSONObject fr = o.optJSONObject("failReasons");
        if (fr != null) {
            java.util.Iterator<String> it = fr.keys();
            while (it.hasNext()) { String k = it.next(); s.failReasons.put(k, fr.optInt(k)); }
        }
        JSONObject ue = o.optJSONObject("unknownExt");
        if (ue != null) {
            java.util.Iterator<String> it = ue.keys();
            while (it.hasNext()) { String k = it.next(); s.unknownExt.put(k, ue.optInt(k)); }
        }
        JSONArray fd = o.optJSONArray("failedDirs");
        if (fd != null) for (int i = 0; i < fd.length(); i++) {
            JSONObject x = fd.optJSONObject(i);
            if (x != null) s.failedDirs.add(new Core.FailedDir(
                    x.optString("s"), x.optString("r"),
                    x.optInt("d"), x.optString("why")));
        }
        return s;
    }
    ResumePayload parseResumePayload(Core.ScanCheckpoint cp) throws Exception {
        if (cp.payload == null || cp.payload.isEmpty()) {
            if (cp.foundItems > 0) throw new Exception("checkpoint payload missing");
            return new ResumePayload();
        }
        JSONObject p = new JSONObject(cp.payload);
        ResumePayload r = new ResumePayload();
        r.foundBefore = itemsFromJson(p.optJSONArray("foundBefore"));
        r.current = itemsFromJson(p.optJSONArray("current"));
        java.util.Set<String> beforeUrls = new java.util.HashSet<>();
        for (Core.Item it : r.foundBefore) beforeUrls.add(it.videoUrl);
        List<Core.Item> cur = new ArrayList<>();
        for (Core.Item it : r.current)
            if (!beforeUrls.contains(it.videoUrl)) cur.add(it);
        r.current = cur;
        r.parts = stringsFromJson(p.optJSONArray("parts"));
        r.lines = stringsFromJson(p.optJSONArray("lines"));
        r.prevUrls = stringsFromJson(p.optJSONArray("prevUrls"));
        r.okIds = new java.util.HashSet<>(stringsFromJson(p.optJSONArray("okIds")));
        r.completedIds = new java.util.HashSet<>(stringsFromJson(p.optJSONArray("completedIds")));
        r.statsTotal = statsFromJson(p.optJSONObject("statsTotal"));
        r.currentStats = statsFromJson(p.optJSONObject("currentStats"));
        return r;
    }
    CheckpointSnapshot snapshotCheckpoint(ScanJob job) {
        CheckpointSnapshot snap = new CheckpointSnapshot();
        synchronized (checkpointStateLock) {
            Core.ScanCheckpoint src = job.cp;
            Core.ScanCheckpoint cp = new Core.ScanCheckpoint();
            cp.version = src.version; cp.startedAt = src.startedAt;
            cp.updatedAt = System.currentTimeMillis();
            cp.onlyId = src.onlyId; cp.speed = src.speed;
            cp.sourceIndex = src.sourceIndex; cp.sourceId = src.sourceId;
            cp.sourceName = src.sourceName; cp.fingerprint = src.fingerprint;
            cp.mode = src.mode;
            cp.sourceIds = new ArrayList<>(src.sourceIds);
            cp.sourceFingerprints = new HashMap<>(src.sourceFingerprints);
            cp.pendingDirs = new ArrayList<>(src.pendingDirs);
            cp.visitedDirs = new ArrayList<>(src.visitedDirs);
            snap.cp = cp;
            snap.generation = job.generation;
            snap.seq = ++job.writeSeq;
            snap.foundBefore = new ArrayList<>();
            for (Core.Item it : job.foundBefore) snap.foundBefore.add(copyItem(it));
            snap.current = new ArrayList<>();
            synchronized (job.currentMine) {
                for (Core.Item it : job.currentMine) snap.current.add(copyItem(it));
            }
            snap.parts = new ArrayList<>(job.parts);
            snap.lines = new ArrayList<>(job.lines);
            snap.prevUrls = new ArrayList<>(job.prevUrls);
            snap.okIds = new java.util.HashSet<>(job.okIds);
            snap.completedIds = new java.util.HashSet<>(job.completedIds);
            synchronized (job.statsLock) {
                snap.statsTotal = copyStats(job.statsTotal);
                snap.currentStats = copyStats(job.currentStats);
            }
            cp.scannedDirs = snap.statsTotal.dirs + snap.currentStats.dirs;
            cp.foundItems = snap.foundBefore.size() + snap.current.size();
        }
        return snap;
    }
    void writeCheckpointSnapshot(CheckpointSnapshot snap) {
        try {
            JSONObject p = new JSONObject();
            p.put("foundBefore", itemsToJson(snap.foundBefore));
            p.put("current", itemsToJson(snap.current));
            p.put("parts", stringsToJson(snap.parts));
            p.put("lines", stringsToJson(snap.lines));
            p.put("prevUrls", stringsToJson(snap.prevUrls));
            p.put("okIds", stringsToJson(snap.okIds));
            p.put("completedIds", stringsToJson(snap.completedIds));
            p.put("statsTotal", statsToJson(snap.statsTotal));
            p.put("currentStats", statsToJson(snap.currentStats));
            snap.cp.payload = p.toString();
            String text = Core.encodeCheckpoint(snap.cp);
            synchronized (checkpointFileLock) {
                if (snap.generation != checkpointGeneration) return;
                if (snap.seq < lastCheckpointWrittenSeq) return;
                File tmp = new File(getFilesDir(), "scan-checkpoint.txt.tmp");
                FileOutputStream fos = new FileOutputStream(tmp);
                fos.write(text.getBytes(StandardCharsets.UTF_8));
                fos.flush();
                try { fos.getFD().sync(); } catch (Exception ignored) {}
                fos.close();
                if (tmp.renameTo(checkpointFile()))
                    lastCheckpointWrittenSeq = snap.seq;
                else tmp.delete();
            }
            synchronized (checkpointStateLock) { checkpointCacheLoaded = false; }
        } catch (Exception ignored) {}
    }
    boolean checkpointDue(ScanJob job) {
        if (job == null || job.cp == null) return false;
        synchronized (checkpointStateLock) {
            int dirs;
            synchronized (job.statsLock) {
                dirs = job.statsTotal.dirs + job.currentStats.dirs;
            }
            return System.currentTimeMillis() - job.lastWriteAt >= 5000
                    || dirs - job.lastWriteDirs >= 50;
        }
    }
    void maybeWriteCheckpoint(ScanJob job, boolean force, boolean sync) {
        if (job == null || job.cp == null) return;
        synchronized (checkpointStateLock) {
            int dirs;
            synchronized (job.statsLock) {
                dirs = job.statsTotal.dirs + job.currentStats.dirs;
            }
            long now = System.currentTimeMillis();
            if (!force && now - job.lastWriteAt < 5000
                    && dirs - job.lastWriteDirs < 50) return;
            job.lastWriteAt = now;
            job.lastWriteDirs = dirs;
            if (!sync && job.writing) { job.dirty = true; return; }
            if (!sync) job.writing = true;
        }
        if (sync) {
            writeCheckpointSnapshot(snapshotCheckpoint(job));
            return;
        }
        checkpointPool.execute(() -> {
            CheckpointSnapshot snap = snapshotCheckpoint(job);
            writeCheckpointSnapshot(snap);
            while (true) {
                synchronized (checkpointStateLock) {
                    if (!job.dirty || job.generation != checkpointGeneration) {
                        job.writing = false;
                        job.dirty = false;
                        return;
                    }
                    job.dirty = false;
                }
                writeCheckpointSnapshot(snapshotCheckpoint(job));
            }
        });
    }
    void updateCheckpointSource(ScanJob job, int index, Source src, String mode,
                                List<Core.ScanDir> pending, List<Core.ScanDir> visited) {
        synchronized (checkpointStateLock) {
            job.cp.sourceIndex = index;
            job.cp.sourceId = src.id;
            job.cp.sourceName = src.name;
            job.cp.fingerprint = job.cp.sourceFingerprints.getOrDefault(src.id, "");
            job.cp.mode = mode;
            job.cp.pendingDirs = pending == null ? new ArrayList<>() : new ArrayList<>(pending);
            job.cp.visitedDirs = visited == null ? new ArrayList<>() : new ArrayList<>(visited);
        }
    }
    void updateCheckpointQueue(ScanJob job, String mode,
                               List<Core.ScanDir> pending, List<Core.ScanDir> visited) {
        if (job == null || job.cp == null) return;
        synchronized (checkpointStateLock) {
            job.cp.mode = mode;
            job.cp.pendingDirs = pending == null ? new ArrayList<>() : new ArrayList<>(pending);
            job.cp.visitedDirs = visited == null ? new ArrayList<>() : new ArrayList<>(visited);
        }
    }
    void setJobCurrent(ScanJob job, List<Core.Item> foundBefore,
                       List<Core.Item> currentMine, ScanStats currentStats) {
        synchronized (checkpointStateLock) {
            if (foundBefore != null) job.foundBefore = foundBefore;
            if (currentMine != null) job.currentMine = currentMine;
            if (currentStats != null) job.currentStats = currentStats;
        }
    }
    List<Core.ScanDir> rootScanDirs() {
        List<Core.ScanDir> out = new ArrayList<>();
        out.add(new Core.ScanDir("", 0));
        return out;
    }
    View resumeCard() {
        if (scanning || demoMode) return null;
        CheckpointState st = loadCheckpointState();
        if (st.cp == null && st.invalidReason.isEmpty()) return null;
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(strokeBg(CARD, ACC_LINE, R_CARD));
        card.setElevation(dp(2));
        card.setPadding(dp(CARD_PAD), dp(10), dp(CARD_PAD), dp(10));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.setMargins(0, dp(8), 0, dp(2));
        card.setLayoutParams(clp);
        boolean valid = st.cp != null && st.invalidReason.isEmpty();
        TextView title = tv(valid ? "上次扫描未完成" : "上次扫描断点已失效",
                T_SECTION, TXT);
        title.getPaint().setFakeBoldText(true);
        card.addView(title);
        String body;
        if (valid) {
            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat(
                    "MM-dd HH:mm", java.util.Locale.CHINA);
            body = "已扫 " + st.cp.scannedDirs + " 文件夹 · 找到 " + st.cp.foundItems
                    + " 部 · 待扫 " + st.cp.pendingDirs.size() + " 文件夹"
                    + (st.cp.sourceName.isEmpty() ? "" : " · " + st.cp.sourceName)
                    + (st.cp.startedAt > 0
                            ? " · 开始于 " + sdf.format(new java.util.Date(st.cp.startedAt)) : "")
                    + "\n继续扫描只扫待扫目录，已找到的保留，不从头来。";
        } else {
            body = st.invalidReason + "\n已入库的影片不会删，放弃断点后可重新扫描。";
        }
        TextView bodyTv = tv(body, T_SMALL, SUB);
        bodyTv.setLineSpacing(dp(3), 1.1f);
        bodyTv.setPadding(0, dp(4), 0, dp(8));
        card.addView(bodyTv);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        if (valid) {
            Button bResume = btnPrimary("继续扫描");
            bResume.setLayoutParams(new LinearLayout.LayoutParams(0, dp(BTN_H), 1));
            bResume.setOnClickListener(v -> resumeCheckpoint());
            row.addView(bResume);
            View gap = new View(this);
            row.addView(gap, new LinearLayout.LayoutParams(dp(8), 1));
        }
        Button bAbandon = btn(valid ? "放弃" : "放弃断点");
        bAbandon.setLayoutParams(new LinearLayout.LayoutParams(
                valid ? 0 : -1, dp(BTN_H), valid ? 1 : 0));
        bAbandon.setOnClickListener(v -> abandonCheckpoint());
        row.addView(bAbandon);
        card.addView(row);
        return card;
    }

    void startScan() { startScan(null); }
    // Live-merge freshly found items into the current wall (by videoUrl):
    // new posters appear, existing ones update in place, nothing vanishes
    // until its source finishes scanning (then stale entries drop out).
    List<Core.Item> mergeLive(List<Core.Item> base, List<Core.Item> fresh) {
        List<Core.Item> out = new ArrayList<>(base);
        Map<String, Integer> pos = new HashMap<>();
        for (int i = 0; i < out.size(); i++) pos.put(out.get(i).videoUrl, i);
        for (Core.Item it : fresh) {
            Integer i = pos.get(it.videoUrl);
            if (i == null) { pos.put(it.videoUrl, out.size()); out.add(it); }
            else out.set(i, it);
        }
        return out;
    }
    boolean homeVisible() { return grid != null && grid.isAttachedToWindow(); }
    // Publish a live snapshot from the scan thread: swap index + refresh the
    // wall in place (no page rebuild, scroll/search/focus survive). If the
    // user is in detail/player/settings, only the index updates silently.
    void publishLive(List<Core.Item> snapshot, String status) {
        ScanService.update(status);
        ui.post(() -> {
            if (!scanning || demoMode) return;
            pendingLiveSnapshot = snapshot;
            pendingLiveStatus = status;
            long now = System.currentTimeMillis();
            long interval = snapshot.size() > 2000 ? 5000
                    : snapshot.size() > 500 ? 3000 : 1200;
            long wait = lastLivePublishAt + interval - now;
            ui.removeCallbacks(livePublishRunnable);
            if (wait <= 0) livePublishRunnable.run();
            else ui.postDelayed(livePublishRunnable, wait);
        });
    }
    void applyLive(List<Core.Item> snapshot, String status) {
        lastLivePublishAt = System.currentTimeMillis();
        items = snapshot;
        scanStatus = status;
        if (homeVisible()) {
            refresh();
            setStatus(status);
            lastStatusUiAt = lastLivePublishAt;
        }
        scheduleIndexSave(false);
    }
    // Progress text only (notification + status line), no wall rebind:
    // folder counts tick even when no new video has been found yet.
    void publishStatus(String status) {
        ScanService.update(status);
        ui.post(() -> {
            if (!scanning || demoMode) return;
            scanStatus = status;
            if (!homeVisible()) return;
            pendingStatusText = status;
            long wait = lastStatusUiAt + 1000 - System.currentTimeMillis();
            ui.removeCallbacks(statusPublishRunnable);
            if (wait <= 0) statusPublishRunnable.run();
            else ui.postDelayed(statusPublishRunnable, wait);
        });
    }
    void updateScanBtn() {
        if (scanBtn != null && scanBtn.isAttachedToWindow()) {
            if (scanning) scanBtn.setText("■ 停止");
            else {
                CheckpointState st = loadCheckpointState();
                scanBtn.setText(st.cp != null && st.invalidReason.isEmpty()
                        ? "▶ 继续扫描" : "⟳ 扫描");
            }
        }
    }
    void requestStopScan() {
        if (!scanning) return;
        ScanService.requestStop();
        scanStatus = "正在停止扫描…";
        if (homeVisible()) setStatus(scanStatus);
        toast("正在停止扫描，断点会保存，可继续扫描");
    }
    // POST_NOTIFICATIONS is optional: denied just means no progress/done
    // notification; the foreground service + in-app progress still work.
    void askNotifPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                        != PackageManager.PERMISSION_GRANTED) {
            try { requestPermissions(
                    new String[]{"android.permission.POST_NOTIFICATIONS"}, 7); }
            catch (Exception ignored) {}
        }
    }
    void startScan(String onlyId) { startScan(onlyId, null); }
    void startScan(String onlyId, Core.ScanCheckpoint resumeCp) {
        if (scanning || ScanService.running) { toast("正在扫描中…"); return; }
        List<Source> sources = loadSources();
        boolean resumed = resumeCp != null;
        if (resumed) {
            onlyId = resumeCp.onlyId.isEmpty() ? null : resumeCp.onlyId;
            String invalid = Core.checkpointInvalidReason(resumeCp,
                    sourceIds(sources), sourceFingerprints(sources));
            if (!invalid.isEmpty()) { toast(invalid); showHome(0); return; }
        }
        boolean anyUrl = false;
        for (Source s : sources)
            if (!s.url.trim().isEmpty() && (onlyId != null ? s.id.equals(onlyId) : s.enabled))
                anyUrl = true; // 仅扫此源 = explicit, scans even if toggled off
        if (!anyUrl) { toast("没有启用的片源，先在设置里填地址并启用"); showSettings(); return; }
        ResumePayload payload = null;
        if (resumed) {
            try { payload = parseResumePayload(resumeCp); }
            catch (Exception e) {
                toast("断点数据损坏，已失效，请放弃断点后重新扫描");
                showHome(0);
                return;
            }
        } else {
            // Explicit fresh scan (保存并扫描 / 仅扫此源 / 重新扫描) replaces
            // any old checkpoint. Home/settings continue buttons resume instead.
            clearCheckpoint();
        }
        List<Core.Item> prev = demoMode ? new ArrayList<>() : new ArrayList<>(items);
        ScanJob job = new ScanJob();
        job.resumed = resumed;
        job.generation = checkpointGeneration;
        if (resumed) {
            job.cp = resumeCp;
            job.foundBefore = payload.foundBefore;
            job.currentMine = Collections.synchronizedList(
                    new ArrayList<>(payload.current));
            job.parts = payload.parts;
            job.lines = payload.lines;
            job.prevUrls = payload.prevUrls;
            job.okIds = payload.okIds;
            job.completedIds = payload.completedIds;
            job.statsTotal = payload.statsTotal;
            job.currentStats = payload.currentStats;
            job.resumeScannedDirs = resumeCp.scannedDirs;
            job.resumeFoundItems = resumeCp.foundItems;
            if (job.prevUrls.isEmpty())
                for (Core.Item old : prev) job.prevUrls.add(old.videoUrl);
            for (Core.Item it : job.foundBefore)
                for (Source src : sources)
                    if (src.id.equals(it.srcId)) it.srcName = src.name;
            synchronized (job.currentMine) {
                for (Core.Item it : job.currentMine)
                    for (Source src : sources)
                        if (src.id.equals(it.srcId)) it.srcName = src.name;
            }
            items = mergeLive(mergeLive(prev, job.foundBefore), job.currentMine);
        } else {
            Core.ScanCheckpoint cp = new Core.ScanCheckpoint();
            cp.startedAt = System.currentTimeMillis();
            cp.updatedAt = cp.startedAt;
            cp.onlyId = onlyId == null ? "" : onlyId;
            cp.speed = scanSpeed();
            cp.sourceIds = sourceIds(sources);
            cp.sourceFingerprints = sourceFingerprints(sources);
            cp.sourceIndex = 0;
            job.cp = cp;
            for (Core.Item old : prev) job.prevUrls.add(old.videoUrl);
            Source first = sources.get(0);
            updateCheckpointSource(job, 0, first, "pending",
                    rootScanDirs(), rootScanDirs());
        }
        activeScanJob = job;
        scanning = true; demoMode = false;
        pendingLiveSnapshot = null; pendingLiveStatus = ""; pendingStatusText = "";
        lastLivePublishAt = 0; lastStatusUiAt = 0;
        ui.removeCallbacks(livePublishRunnable);
        ui.removeCallbacks(statusPublishRunnable);
        scanStatus = resumed
                ? "正在继续扫描…上次已扫 " + job.resumeScannedDirs
                        + " 文件夹 · 已找到 " + job.resumeFoundItems + " 部"
                : "正在扫描…已找到 0 部";
        if (homeVisible()) { refresh(); setStatus(scanStatus); }
        updateScanBtn();
        askNotifPermission();
        ScanService.start(this, scanStatus);
        // Durable from the first moment: an update/kill right after tapping
        // scan still leaves a resumable checkpoint.
        maybeWriteCheckpoint(job, true, !resumed);
        final String scanOnlyId = onlyId;
        final int resumeIndex = resumed ? resumeCp.sourceIndex : -1;
        pool.execute(() -> {
            List<Core.Item> found = new ArrayList<>(job.foundBefore);
            // Wall shown while scanning: committed sources + not-yet-scanned
            // sources' old items; current source merges in as it is found.
            List<Core.Item> liveBase = mergeLive(mergeLive(prev, found), job.currentMine);
            List<String> parts = job.parts;
            List<String> lines = job.lines;
            java.util.Set<String> okSrcIds = job.okIds;
            ScanStats[] statsTotal = {job.statsTotal};
            long scanT0 = System.currentTimeMillis();
            boolean anyOk = !job.okIds.isEmpty();
            boolean[] cancelled = {false};
            boolean[] failedStop = {false};
            for (int si = resumed ? resumeIndex : 0; si < sources.size(); si++) {
                if (ScanService.stopRequested) { cancelled[0] = true; break; }
                Source src = sources.get(si);
                boolean resumeCurrent = resumed && si == resumeIndex;
                List<Core.Item> mineForJob = resumeCurrent ? job.currentMine
                        : Collections.synchronizedList(new ArrayList<>());
                ScanStats stForJob = resumeCurrent ? job.currentStats : new ScanStats();
                setJobCurrent(job, new ArrayList<>(found), mineForJob, stForJob);
                if (resumeCurrent)
                    updateCheckpointSource(job, si, src, job.cp.mode,
                            job.cp.pendingDirs, job.cp.visitedDirs);
                else
                    updateCheckpointSource(job, si, src, "pending",
                            rootScanDirs(), rootScanDirs());
                maybeWriteCheckpoint(job, false, false);
                boolean skip = (scanOnlyId != null && !src.id.equals(scanOnlyId))
                        || (scanOnlyId == null && !src.enabled)
                        || src.url.trim().isEmpty();
                if (skip) {
                    if (scanOnlyId == null && !src.enabled && !src.url.trim().isEmpty()) {
                        parts.add(src.name + " 已关闭，未扫");
                        lines.add("· " + src.name + "：已关闭，未扫（打开开关或点仅扫此源）");
                    } else if (src.url.trim().isEmpty()
                            && (scanOnlyId == null || src.id.equals(scanOnlyId))) {
                        parts.add(src.name + " 未填地址，已跳过");
                        lines.add("· " + src.name + "：未填地址，已跳过");
                    }
                    for (Core.Item old : prev)
                        if (src.id.equals(old.srcId) || (old.srcId.isEmpty() && si == 0))
                            found.add(old);
                    job.completedIds.add(src.id);
                } else {
                    List<Core.Item> mine = mineForJob;
                    int foundBefore = found.size();
                    List<Core.Item> baseAtStart = liveBase;
                    long[] lastPubAt = {0};
                    int[] lastPubSize = {0};
                    // Old items of this source, for incremental .nfo reuse.
                    Map<String, Core.Item> oldByUrl = new HashMap<>();
                    for (Core.Item old : prev)
                        if (src.id.equals(old.srcId) || (old.srcId.isEmpty() && si == 0))
                            oldByUrl.put(old.videoUrl, old);
                    String[] lastProg = {""};
                    ScanStats st = stForJob;
                    try {
                        scanSource(src, mine, foundBefore, oldByUrl, batch -> {
                            synchronized (lastPubAt) {
                                long now = System.currentTimeMillis();
                                // Big library: full-wall rebind is expensive,
                                // publish less often as it grows.
                                int minBatch = batch.size() > 2000 ? 200
                                        : batch.size() > 500 ? 50 : 10;
                                long minMs = batch.size() > 2000 ? 5000
                                        : batch.size() > 500 ? 3000 : 1200;
                                long growthMs = batch.size() > 2000 ? 2500
                                        : batch.size() > 500 ? 1500 : 600;
                                if (now - lastPubAt[0] >= minMs
                                        || (batch.size() - lastPubSize[0] >= minBatch
                                                && now - lastPubAt[0] >= growthMs)) {
                                    lastPubAt[0] = now; lastPubSize[0] = batch.size();
                                    publishLive(mergeLive(baseAtStart, batch),
                                            lastProg[0].isEmpty()
                                                    ? "正在扫描「" + src.name + "」…已找到 "
                                                            + (foundBefore + batch.size()) + " 部"
                                                    : lastProg[0]);
                                }
                            }
                        }, prog -> { lastProg[0] = prog; publishStatus(prog); },
                                st, job, resumeCurrent);
                        statsTotal[0].add(st);
                        synchronized (mine) { found.addAll(mine); }
                        anyOk = true;
                        okSrcIds.add(src.id);
                        job.completedIds.add(src.id);
                        parts.add(src.name + "：" + mine.size() + " 部");
                        java.util.Set<String> prevUrls =
                                new java.util.HashSet<>(job.prevUrls);
                        int srcNew = 0;
                        for (Core.Item it : mine) if (!prevUrls.contains(it.videoUrl)) srcNew++;
                        lines.add("· " + src.name + "：入库 " + mine.size() + " 部"
                                + (srcNew > 0 ? "，新 " + srcNew + " 部" : "")
                                + scanDiag(st));
                    } catch (Exception ex) {
                        if (ScanService.stopRequested
                                || "SCAN_CANCELLED".equals(ex.getMessage())) {
                            // Stopped mid-source: keep what this source
                            // already found; unscanned sources keep old
                            // items via the merge after the loop.
                            cancelled[0] = true;
                            synchronized (mine) { found.addAll(mine); }
                            if (!mine.isEmpty()) { anyOk = true; okSrcIds.add(src.id); }
                            parts.add(src.name + " 已停止，已扫 " + mine.size() + " 部");
                            lines.add("· " + src.name + "：已停止扫描，已扫 "
                                    + mine.size() + " 部（其余保留旧库）" + scanDiag(st));
                            break;
                        }
                        String msg = ex.getMessage() == null ? ex.toString() : ex.getMessage();
                        String hint = Core.netHint(msg);
                        if (hint != null) msg = hint;
                        // A failed source must not wipe its previously scanned
                        // items, and the checkpoint rewinds to this source so
                        // fixing the network/config and tapping 继续扫描
                        // retries it instead of rescanning completed sources.
                        int kept = 0;
                        for (Core.Item old : prev) {
                            boolean mineOld = src.id.equals(old.srcId)
                                    || (old.srcId.isEmpty() && si == 0);
                            if (mineOld) kept++;
                        }
                        failedStop[0] = true;
                        parts.add(src.name + " 失败（" + msg + "）"
                                + (kept > 0 ? "，保留旧库 " + kept + " 部" : ""));
                        lines.add("· " + src.name + "：失败（" + msg + "）"
                                + (kept > 0 ? "，保留旧库 " + kept + " 部" : "")
                                + scanDiag(st));
                        setJobCurrent(job, new ArrayList<>(found),
                                Collections.synchronizedList(new ArrayList<>()),
                                new ScanStats());
                        updateCheckpointSource(job, si, src, "pending",
                                rootScanDirs(), rootScanDirs());
                        break;
                    }
                }
                // Source settled: committed result + remaining sources' old
                // items become the new live wall (stale entries drop now).
                liveBase = new ArrayList<>(found);
                for (int sj = si + 1; sj < sources.size(); sj++)
                    for (Core.Item old : prev)
                        if (sources.get(sj).id.equals(old.srcId)
                                || (old.srcId.isEmpty() && sj == 0))
                            liveBase.add(old);
                if (si + 1 < sources.size()) {
                    Source next = sources.get(si + 1);
                    setJobCurrent(job, new ArrayList<>(found),
                            Collections.synchronizedList(new ArrayList<>()),
                            new ScanStats());
                    updateCheckpointSource(job, si + 1, next, "pending",
                            rootScanDirs(), rootScanDirs());
                    maybeWriteCheckpoint(job, true, true);
                    publishLive(new ArrayList<>(liveBase),
                            "正在扫描…已找到 " + found.size() + " 部");
                }
            }
            boolean ok = anyOk;
            if (cancelled[0] || failedStop[0]) {
                // Stop/failure is not abandon: force the latest queue/found
                // state to disk so home can offer 继续扫描. Normal
                // completion clears the checkpoint.
                maybeWriteCheckpoint(job, true, true);
            } else {
                clearCheckpoint();
            }
            activeScanJob = null;
            if (cancelled[0] && parts.isEmpty()) parts.add("已停止扫描");
            String sum = String.join("；", parts);
            // Cancelled: partial finds merge into the old wall so unscanned
            // sources keep their items and nothing already found is lost.
            List<Core.Item> result = (cancelled[0] || failedStop[0])
                    ? mergeLive(prev, found) : found;
            // Incremental diff by videoUrl (only sources that scanned OK).
            java.util.Set<String> prevAll = new java.util.HashSet<>(job.prevUrls);
            if (prevAll.isEmpty())
                for (Core.Item old : prev) prevAll.add(old.videoUrl);
            java.util.Set<String> resultAll = new java.util.HashSet<>();
            for (Core.Item it : result) resultAll.add(it.videoUrl);
            List<String> newTitles = new ArrayList<>();
            java.util.Set<String> freshUrls = new java.util.HashSet<>();
            for (Core.Item it : result)
                if (okSrcIds.contains(it.srcId) && !prevAll.contains(it.videoUrl)) {
                    freshUrls.add(it.videoUrl);
                    if (!newTitles.contains(it.title)) newTitles.add(it.title);
                }
            int deleted = 0;
            Map<String, Core.Item> prevByUrl = new HashMap<>();
            for (Core.Item old : prev) prevByUrl.put(old.videoUrl, old);
            for (String url : prevAll) {
                Core.Item old = prevByUrl.get(url);
                if (!resultAll.contains(url)
                        && (old == null || okSrcIds.contains(old.srcId))) deleted++;
            }
            int unchanged = result.size() - freshUrls.size();
            java.text.SimpleDateFormat sdf =
                    new java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA);
            StringBuilder sb = new StringBuilder();
            sb.append(sdf.format(new java.util.Date()))
                    .append(cancelled[0] ? " · 已停止扫描" : "")
                    .append(" · 共入库 ").append(result.size()).append(" 部");
            sb.append("\n新增 ").append(freshUrls.size())
                    .append(" · 删除 ").append(deleted)
                    .append(" · 未变 ").append(Math.max(0, unchanged));
            int isoCount = 0;
            for (Core.Item it : result) if (Core.isIso(it.fileName)) isoCount++;
            if (isoCount > 0)
                sb.append("\n其中 ISO/IMG 镜像 ").append(isoCount)
                        .append(" 部（已入库；点开用其他播放器打开，如 MX/VLC/Kodi）");
            for (String ln : lines) sb.append("\n").append(ln);
            ScanStats tot = copyStats(statsTotal[0]);
            if (cancelled[0]) {
                synchronized (job.statsLock) { tot.add(copyStats(job.currentStats)); }
            }
            // failedStop rewound currentStats for the retry; the failed
            // attempt's stats are already in the per-source diagnostic line.
            long scanSecs = Math.max(1, (System.currentTimeMillis() - scanT0) / 1000);
            if (tot.dirs > 0)
                sb.append("\n扫了 ").append(tot.dirs).append(" 个文件夹（成功 ")
                        .append(tot.dirsOk).append(" · 失败 ").append(tot.skippedDirs)
                        .append("）· 发现视频 ").append(tot.videosFound)
                        .append(" 个 · 用时约 ").append(scanSecs).append(" 秒")
                        .append(tot.reused > 0
                                ? " · 未变跳过简介 " + tot.reused + " 部" : "")
                        .append(tot.nfoPending > 0
                                ? " · " + tot.nfoPending + " 部简介后台补全中" : "");
            if (tot.capHit)
                sb.append("\n⚠ 已达保护上限（文件夹 ").append(Core.MAX_SCAN_DIRS)
                        .append(" / 条目 ").append(Core.MAX_SCAN_ITEMS)
                        .append("），有内容没扫完，不是完整入库");
            if (tot.backoffs > 0)
                sb.append("\n遇限流退避 ").append(tot.backoffs)
                        .append(" 次（429/403 已自动降速暂停重试，防 115 封控）");
            if (!newTitles.isEmpty()) {
                sb.append("\n新入库：");
                int showN = Math.min(newTitles.size(), 12);
                for (int i = 0; i < showN; i++)
                    sb.append(i == 0 ? "" : "、").append(newTitles.get(i));
                if (newTitles.size() > showN)
                    sb.append(" 等 ").append(newTitles.size()).append(" 部");
            }
            if (job.resumed)
                sb.append("\n断点续扫：上次已扫 ").append(job.resumeScannedDirs)
                        .append(" 文件夹 · 找到 ").append(job.resumeFoundItems)
                        .append(" 部，本次从待扫目录继续");
            if (cancelled[0] || failedStop[0])
                sb.append("\n断点已保存，回首页点「继续扫描」可接着扫，不从头来");
            String summaryText = sb.toString();
            // Keep failed folders for targeted retry; sources that just
            // completed a full scan replace their old failure list.
            if (!cancelled[0] && !failedStop[0]) {
                saveFailedDirs(Core.replaceFailedDirs(loadFailedDirs(),
                        okSrcIds, tot.failedDirs));
            } else if (!tot.failedDirs.isEmpty()) {
                saveFailedDirs(Core.mergeFailedDirs(loadFailedDirs(),
                        tot.failedDirs));
            }
            ui.post(() -> {
                scanning = false;
                updateScanBtn();
                if (!ok && result.isEmpty() && !cancelled[0]) {
                    items = prev; // nothing scanned OK: keep the old wall
                    scanStatus = "扫描失败：" + sum;
                    if (homeVisible()) {
                        refresh();
                        setStatus(scanStatus);
                    }
                    toast("扫描失败，看页面提示");
                    ScanService.finish(this, "扫描失败：" + sum);
                } else {
                    items = result; scheduleIndexSave(true);
                    newUrls = freshUrls;
                    prefs.edit().putStringSet("newUrls", new java.util.HashSet<>(newUrls))
                            .putString("scanSummary", summaryText).apply();
                    scanStatus = (failedStop[0] ? "扫描失败，断点已保存，共 "
                            : cancelled[0] ? "已停止扫描，共 " : "扫描完成，共 ")
                            + result.size() + " 部，新增 "
                            + freshUrls.size() + " 部。" + sum;
                    ScanService.finish(this, (failedStop[0] ? "扫描失败，断点已保存"
                            : cancelled[0] ? "已停止扫描" : "扫库完成")
                            + " 入库" + result.size() + " 新增" + freshUrls.size());
                    if (homeVisible()) {
                        // Refresh home once, after the dialog closes --
                        // rebuilding behind it froze the summary itself.
                        summaryRefreshPending = true;
                        showSummaryDialog(summaryText);
                    } else toast(scanStatus);
                }
            });
        });
    }

    static class ScanStats {
        int dirs, dirsOk, backoffs, reused, nfoPending, skippedDirs;
        int videosFound, filesSeen, depthSkipped, capSkippedDirs, capSkippedItems;
        int duplicateSkipped, maxConcurrency;
        boolean capHit;
        String method = "", infinityNote = "";
        final Map<String, Integer> failReasons = new HashMap<>();
        final List<Core.FailedDir> failedDirs = new ArrayList<>();
        final Map<String, Integer> unknownExt = new HashMap<>();
        void add(ScanStats o) {
            dirs += o.dirs; dirsOk += o.dirsOk; backoffs += o.backoffs;
            reused += o.reused; nfoPending += o.nfoPending;
            skippedDirs += o.skippedDirs; videosFound += o.videosFound;
            filesSeen += o.filesSeen; depthSkipped += o.depthSkipped;
            capSkippedDirs += o.capSkippedDirs; capSkippedItems += o.capSkippedItems;
            duplicateSkipped += o.duplicateSkipped;
            maxConcurrency = Math.max(maxConcurrency, o.maxConcurrency);
            capHit |= o.capHit;
            for (Map.Entry<String, Integer> e : o.failReasons.entrySet())
                failReasons.merge(e.getKey(), e.getValue(), Integer::sum);
            failedDirs.addAll(o.failedDirs);
            for (Map.Entry<String, Integer> e : o.unknownExt.entrySet())
                unknownExt.merge(e.getKey(), e.getValue(), Integer::sum);
        }
    }
    /** Per-source diagnostic suffix for the scan summary. */
    String scanDiag(ScanStats st) {
        StringBuilder sb = new StringBuilder();
        if (!st.method.isEmpty())
            sb.append("\n  方式：").append(st.method);
        if (!st.infinityNote.isEmpty())
            sb.append("\n  ").append(st.infinityNote);
        sb.append("\n  文件夹 ").append(st.dirs).append("（成功 ").append(st.dirsOk)
          .append(" · 失败 ").append(st.skippedDirs).append("）· 发现视频 ")
          .append(st.videosFound).append(" 个");
        if (st.depthSkipped > 0)
            sb.append(" · 超深度跳过 ").append(st.depthSkipped);
        if (st.duplicateSkipped > 0)
            sb.append(" · 重复跳过 ").append(st.duplicateSkipped);
        if (st.capHit)
            sb.append("\n  ⚠ 撞保护上限：文件夹跳过 ").append(st.capSkippedDirs)
              .append(" · 条目跳过 ").append(st.capSkippedItems)
              .append("，没扫完");
        if (!st.failReasons.isEmpty())
            sb.append("\n  失败原因：").append(Core.topCounts(st.failReasons, 6, false));
        int unknownTotal = 0;
        for (int v : st.unknownExt.values()) unknownTotal += v;
        if (unknownTotal >= 20 || (st.videosFound == 0 && unknownTotal > 0))
            sb.append("\n  未识别扩展名：").append(Core.topCounts(st.unknownExt, 6, true));
        if (Core.systemicFailure(st.dirsOk, st.skippedDirs, st.videosFound)
                && st.videosFound > 0)
            sb.append("\n  ⚠ 子目录失败率异常高，这次入库不完整");
        return sb.toString();
    }

    // Scan one source into out.
    // Throughput first (v0.4.4): CD2/115 per-directory PROPFIND RTT can be
    // ~5s, so Depth:1 BFS at 3-way was ~35 dirs/min on a 2000-film
    // library. Try Depth:infinity once (streaming parse, completeness
    // validated); if the server rejects/ignores/truncates it, fall back
    // to BFS with adaptive concurrency 3->10 (429/403 cuts it back).
    // .nfo reads are deferred until traversal finishes, then run in the
    // background — they never compete with directory listing.
    // Caps are runaway protection only (30k dirs/items, depth 10) and
    // every skip path is counted into ScanStats for the summary.
    // Root failure / systemic sub-folder failure throws (caller keeps
    // the old library); a few bad sub-folders are counted and skipped.
    ScanStats scanSource(Source src, List<Core.Item> out, int alreadyFound,
                         Map<String, Core.Item> oldByUrl,
                         java.util.function.Consumer<List<Core.Item>> onBatch,
                         java.util.function.Consumer<String> onProgress,
                         ScanStats st, ScanJob job, boolean resumeCurrent) throws Exception {
        String root = Core.normalizeRoot(src.url);
        String auth = authOf(src);
        int[] params = Core.scanParams(job.cp.speed);
        ReqGate gate = new ReqGate(params[3]);
        // out is already a synchronized list (job.currentMine); use it
        // directly so checkpoint snapshots can copy under the same mutex.
        List<Core.Item> sink = out;
        java.util.Set<String> seenUrls =
                java.util.Collections.synchronizedSet(new java.util.HashSet<>());
        java.util.Set<String> resumeSeen = new java.util.HashSet<>();
        List<Core.Item> nfoQueue =
                java.util.Collections.synchronizedList(new ArrayList<>());
        synchronized (sink) {
            for (Core.Item it : sink) {
                seenUrls.add(it.videoUrl);
                resumeSeen.add(it.videoUrl);
                if (!it.nfoUrl.isEmpty() && !it.nfoChecked) nfoQueue.add(it);
            }
        }
        Object lock = job.statsLock;
        String resumeMode = resumeCurrent ? job.cp.mode : "pending";
        List<Core.ScanDir> resumePending = resumeCurrent
                ? new ArrayList<>(job.cp.pendingDirs) : null;
        List<Core.ScanDir> resumeVisited = resumeCurrent
                ? new ArrayList<>(job.cp.visitedDirs) : null;

        boolean viaInfinity = false;
        if (resumeCurrent && resumeMode.equals("bfs")) {
            // Checkpoint already fell back to BFS: go straight to the
            // pending queue, do not waste another infinity attempt.
            scanBfs(src, root, auth, params, gate, sink, seenUrls, resumeSeen,
                    nfoQueue, oldByUrl, alreadyFound, onBatch, onProgress,
                    st, lock, job, resumePending, resumeVisited);
        } else {
            viaInfinity = tryInfinity(src, root, auth, sink, seenUrls, resumeSeen,
                    nfoQueue, oldByUrl, onBatch, onProgress, st, lock, job);
            if (!viaInfinity) {
                if (ScanService.stopRequested) throw new Exception("SCAN_CANCELLED");
                scanBfs(src, root, auth, params, gate, sink, seenUrls, resumeSeen,
                        nfoQueue, oldByUrl, alreadyFound, onBatch, onProgress,
                        st, lock, job, null, null);
            }
        }
        if (ScanService.stopRequested) throw new Exception("SCAN_CANCELLED");
        if (sink.isEmpty() && st.skippedDirs > 0)
            throw new Exception("子目录大批失败（" + st.skippedDirs + " 个），没扫到影片"
                    + (st.failReasons.isEmpty() ? ""
                            : "：" + Core.topCounts(st.failReasons, 4, false)));
        // Deferred .nfo fill-in via the paced backfill manager:
        // bounded, pausable, batch-merged, progress on the home card.
        st.nfoPending = nfoQueue.size();
        enqueueNfoBackfill(new ArrayList<>(nfoQueue));
        return st;
    }

    /** One video file -> wall item. Counts diagnostics; returns true if added. */
    boolean addScanVideo(Source src, String root, String rel, Core.Entry v,
                         List<String> siblings, Map<String, Core.Entry> byName,
                         Map<String, Core.Item> oldByUrl, List<Core.Item> sink,
                         java.util.Set<String> seenUrls,
                         java.util.Set<String> resumeSeen, List<Core.Item> nfoQueue,
                         ScanStats st, Object lock) {
        String videoUrl = Core.joinUrl(root, rel);
        // Already found before the interruption: keep the checkpoint copy,
        // do not re-add or double-count it on resume.
        if (resumeSeen != null && resumeSeen.contains(videoUrl)) return false;
        synchronized (lock) { st.videosFound++; }
        int depth = rel.split("/").length - 1;
        if (!Core.scanDepthAllowed(depth)) {
            synchronized (lock) { st.depthSkipped++; }
            return false;
        }
        if (!seenUrls.add(videoUrl)) {
            synchronized (lock) { st.duplicateSkipped++; }
            return false;
        }
        if (sink.size() >= Core.MAX_SCAN_ITEMS) {
            synchronized (lock) { st.capSkippedItems++; st.capHit = true; }
            return false;
        }
        Core.Item it = new Core.Item();
        it.srcId = src.id; it.srcName = src.name;
        it.fileName = v.name();
        it.videoUrl = videoUrl;
        String parentRel = rel.contains("/")
                ? rel.substring(0, rel.lastIndexOf('/')) : "";
        String nfoName = Core.pickNfo(siblings, v.name());
        if (nfoName != null) {
            it.nfoUrl = Core.joinUrl(root,
                    parentRel.isEmpty() ? nfoName : parentRel + "/" + nfoName);
            Core.Entry nfoEntry = byName.get(nfoName.toLowerCase(java.util.Locale.ROOT));
            if (nfoEntry != null) {
                it.nfoSize = nfoEntry.size;
                it.nfoModified = nfoEntry.modified;
            }
        }
        String subName = Core.pickSubtitle(v.name(), siblings);
        if (subName != null) {
            it.subtitleName = subName;
            it.subtitleUrl = Core.joinUrl(root,
                    parentRel.isEmpty() ? subName : parentRel + "/" + subName);
        }
        String poster = Core.pickPoster(v.name(), siblings);
        if (poster != null)
            it.posterUrl = Core.joinUrl(root,
                    parentRel.isEmpty() ? poster : parentRel + "/" + poster);
        String backdrop = Core.pickBackdrop(v.name(), siblings);
        if (backdrop != null)
            it.backdropUrl = Core.joinUrl(root,
                    parentRel.isEmpty() ? backdrop : parentRel + "/" + backdrop);
        String logo = Core.pickLogo(v.name(), siblings);
        if (logo != null)
            it.logoUrl = Core.joinUrl(root,
                    parentRel.isEmpty() ? logo : parentRel + "/" + logo);
        List<String> segs = new ArrayList<>();
        for (String seg : rel.split("/")) if (!seg.isEmpty()) segs.add(seg);
        it.category = Core.categoryOf(segs);
        it.modified = v.modified; it.size = v.size;
        String folder = segs.size() >= 2 ? segs.get(segs.size() - 2) : "";
        it.title = !folder.isEmpty() ? folder : Core.baseName(v.name());
        Core.Item old = oldByUrl.get(it.videoUrl);
        boolean reuse = old != null && Core.canReuseNfo(
                old.size, old.modified, it.size, it.modified,
                old.nfoSize, old.nfoModified, it.nfoSize, it.nfoModified,
                old.nfoChecked, old.nfoUrl.equals(it.nfoUrl));
        if (reuse || (old != null && !old.plot.isEmpty()
                && old.nfoUrl.equals(it.nfoUrl))) {
            // Keep old metadata on the wall; fresh poster/subtitle/category win.
            it.title = old.title; it.year = old.year;
            it.plot = old.plot; it.actors = old.actors;
            it.genres = old.genres; it.rating = old.rating;
            it.runtime = old.runtime;
            if (reuse) {
                it.nfoChecked = true;
                synchronized (lock) { st.reused++; }
            }
        }
        sink.add(it);
        if (!reuse && nfoName != null) nfoQueue.add(it);
        return true;
    }

    void countUnknownFile(String name, ScanStats st, Object lock) {
        synchronized (lock) {
            st.filesSeen++;
            if (!Core.isSidecar(name)) {
                String e = Core.ext(name);
                st.unknownExt.merge(e.isEmpty() ? "(无扩展名)" : e, 1, Integer::sum);
            }
        }
    }

    /** Depth:infinity attempt. Returns true only if a complete recursive
     *  listing was obtained and processed; otherwise records why in
     *  st.infinityNote and the caller falls back to BFS. */
    boolean tryInfinity(Source src, String root, String auth,
                        List<Core.Item> sink, java.util.Set<String> seenUrls,
                        java.util.Set<String> resumeSeen,
                        List<Core.Item> nfoQueue, Map<String, Core.Item> oldByUrl,
                        java.util.function.Consumer<List<Core.Item>> onBatch,
                        java.util.function.Consumer<String> onProgress,
                        ScanStats st, Object lock, ScanJob job) {
        // Checkpoint first: if the app is updated/killed during the long
        // infinity request, resume retries infinity (then BFS fallback),
        // with already-found items deduped by videoUrl.
        updateCheckpointQueue(job, "infinity", rootScanDirs(), rootScanDirs());
        maybeWriteCheckpoint(job, true, false);
        String badKey = "infBad_" + src.id + "_" + root.hashCode();
        long badAt = prefs.getLong(badKey, 0);
        if (System.currentTimeMillis() - badAt < 24L * 3600 * 1000) {
            st.infinityNote = "一次递归列全库此前不支持/失败，24 小时内不再试，逐目录扫";
            return false;
        }
        onProgress.accept("正在扫描「" + src.name + "」· 尝试一次递归列全库…");
        Core.HttpResult res;
        try {
            res = Core.propfindInfinity(Core.encodeUrl(root) + "/", auth, 90000);
        } catch (Exception ex) {
            if (ScanService.stopRequested) return false;
            st.infinityNote = "一次递归列全库失败（" + Core.failReasonException(ex)
                    + "），已回退逐目录扫";
            prefs.edit().putLong(badKey, System.currentTimeMillis()).apply();
            return false;
        }
        List<Core.Entry> entries = res.entries == null
                ? new ArrayList<>() : res.entries;
        int directDirs = 0, deeper = 0, unmapped = 0;
        Map<Core.Entry, String> relOf = new java.util.IdentityHashMap<>();
        for (Core.Entry e : entries) {
            String rel = Core.childRel(e.href, root);
            if (rel == null) { unmapped++; continue; }
            if (rel.isEmpty()) continue;
            relOf.put(e, rel);
            if (rel.contains("/")) deeper++;
            else if (e.isDir) directDirs++;
        }
        boolean usable = Core.infinityUsable(res.code, res.completeBody,
                res.sawMultistatusClose, entries.size(), directDirs, deeper, unmapped)
                && !res.truncated;
        if (!usable) {
            String why;
            if (res.code < 200 || res.code >= 300) why = Core.failReasonHttp(res.code);
            else if (res.truncated) why = "列表过大被截断";
            else if (!res.completeBody || !res.sawMultistatusClose) why = "列表不完整";
            else if (directDirs > 0 && deeper == 0) why = "服务端只回了第一层";
            else if (entries.isEmpty()) why = "空列表";
            else why = "路径对不上";
            st.infinityNote = "一次递归列全库不可用（" + why + "），已回退逐目录扫";
            prefs.edit().putLong(badKey, System.currentTimeMillis()).apply();
            return false;
        }
        st.method = "Depth infinity 一次递归列全库";
        // Group siblings per parent folder for poster/.nfo/subtitle picks.
        Map<String, List<String>> sibNames = new HashMap<>();
        Map<String, Map<String, Core.Entry>> sibByName = new HashMap<>();
        java.util.Set<String> dirSet = new java.util.HashSet<>();
        List<Core.Entry> files = new ArrayList<>();
        for (Map.Entry<Core.Entry, String> en : relOf.entrySet()) {
            Core.Entry e = en.getKey();
            String rel = en.getValue();
            if (e.isDir) { dirSet.add(rel); continue; }
            files.add(e);
            String parent = rel.contains("/")
                    ? rel.substring(0, rel.lastIndexOf('/')) : "";
            sibNames.computeIfAbsent(parent, k -> new ArrayList<>()).add(e.name());
            sibByName.computeIfAbsent(parent, k -> new HashMap<>())
                    .put(e.name().toLowerCase(java.util.Locale.ROOT), e);
        }
        synchronized (lock) {
            st.dirs = dirSet.size() + 1;
            st.dirsOk = st.dirs;
            if (st.dirs > Core.MAX_SCAN_DIRS) st.capHit = true;
        }
        int sinceBatch = 0;
        for (Core.Entry e : files) {
            if (ScanService.stopRequested) return true;
            String rel = relOf.get(e);
            if (!Core.isVideo(e.name())) { countUnknownFile(e.name(), st, lock); continue; }
            synchronized (lock) { st.filesSeen++; }
            String parent = rel.contains("/")
                    ? rel.substring(0, rel.lastIndexOf('/')) : "";
            boolean added = addScanVideo(src, root, rel, e,
                    sibNames.getOrDefault(parent, new ArrayList<>()),
                    sibByName.getOrDefault(parent, new HashMap<>()),
                    oldByUrl, sink, seenUrls, resumeSeen, nfoQueue, st, lock);
            if (added && ++sinceBatch >= 200) {
                sinceBatch = 0;
                synchronized (sink) { onBatch.accept(new ArrayList<>(sink)); }
                maybeWriteCheckpoint(job, false, false);
            }
        }
        synchronized (sink) { onBatch.accept(new ArrayList<>(sink)); }
        onProgress.accept("正在扫描「" + src.name + "」· 一次递归列全库完成 · 已找到 "
                + sink.size() + " 部");
        return true;
    }

    /** Depth:1 BFS fallback with adaptive concurrency + checkpoint queue. */
    void scanBfs(Source src, String root, String auth, int[] params, ReqGate gate,
                 List<Core.Item> sink, java.util.Set<String> seenUrls,
                 java.util.Set<String> resumeSeen,
                 List<Core.Item> nfoQueue, Map<String, Core.Item> oldByUrl,
                 int alreadyFound,
                 java.util.function.Consumer<List<Core.Item>> onBatch,
                 java.util.function.Consumer<String> onProgress,
                 ScanStats st, Object lock, ScanJob job,
                 List<Core.ScanDir> resumePending,
                 List<Core.ScanDir> resumeVisited) throws Exception {
        boolean resumedBfs = resumePending != null;
        st.method = (params[1] > 1 ? "逐目录扫（自适应并发）" : "逐目录扫（串行）")
                + (resumedBfs ? "（断点续扫）" : "");
        java.util.concurrent.ExecutorService dirPool =
                Executors.newFixedThreadPool(params[1]);
        java.util.concurrent.atomic.AtomicInteger pendingDirs =
                new java.util.concurrent.atomic.AtomicInteger(0);
        java.util.concurrent.atomic.AtomicInteger queuedDirs =
                new java.util.concurrent.atomic.AtomicInteger(0);
        java.util.concurrent.atomic.AtomicInteger submittedDirs =
                new java.util.concurrent.atomic.AtomicInteger(0);
        java.util.Set<String> visited =
                java.util.Collections.synchronizedSet(new java.util.HashSet<>());
        Map<String, Integer> visitedDepth = new java.util.concurrent.ConcurrentHashMap<>();
        Map<String, DirTask> allTasks = new java.util.concurrent.ConcurrentHashMap<>();
        java.util.Set<String> doneDirs =
                java.util.Collections.synchronizedSet(new java.util.HashSet<>());
        if (resumeVisited != null) {
            for (Core.ScanDir d : resumeVisited) {
                visited.add(d.rel);
                visitedDepth.put(d.rel, d.depth);
            }
            submittedDirs.set(visited.size());
            java.util.Set<String> pendingRels = new java.util.HashSet<>();
            if (resumePending != null)
                for (Core.ScanDir d : resumePending) pendingRels.add(d.rel);
            for (String rel : visited)
                if (!pendingRels.contains(rel)) doneDirs.add(rel);
        }
        Exception[] rootError = {null};
        long t0 = System.currentTimeMillis();
        long[] lastProgAt = {0};
        int sessionBaseDirs;
        synchronized (lock) { sessionBaseDirs = st.dirs; }
        Core.AdaptiveConcurrency adaptive =
                new Core.AdaptiveConcurrency(params[0], params[1]);
        int[] active = {0};
        synchronized (lock) {
            st.maxConcurrency = Math.max(st.maxConcurrency, adaptive.limit);
        }

        class Submitter {
            void snapshotQueue() {
                List<Core.ScanDir> pending = new ArrayList<>();
                for (DirTask t : allTasks.values())
                    if (!doneDirs.contains(t.rel))
                        pending.add(new Core.ScanDir(t.rel, t.depth));
                List<Core.ScanDir> visitedList = new ArrayList<>();
                for (Map.Entry<String, Integer> e : visitedDepth.entrySet())
                    visitedList.add(new Core.ScanDir(e.getKey(), e.getValue()));
                java.util.Comparator<Core.ScanDir> byDepthRel = (a, b) ->
                        a.depth != b.depth ? Integer.compare(a.depth, b.depth)
                                : a.rel.compareTo(b.rel);
                Collections.sort(pending, byDepthRel);
                Collections.sort(visitedList, byDepthRel);
                updateCheckpointQueue(job, "bfs", pending, visitedList);
            }
            void submit(DirTask cur) { submit(cur, false); }
            void submit(DirTask cur, boolean alreadyVisited) {
                if (!Core.scanDepthAllowed(cur.depth)) {
                    synchronized (lock) { st.depthSkipped++; }
                    return;
                }
                if (!alreadyVisited && !visited.add(cur.rel)) return;
                visited.add(cur.rel);
                visitedDepth.put(cur.rel, cur.depth);
                if (!alreadyVisited
                        && (submittedDirs.get() >= Core.MAX_SCAN_DIRS
                                || sink.size() >= Core.MAX_SCAN_ITEMS)) {
                    synchronized (lock) { st.capSkippedDirs++; st.capHit = true; }
                    return;
                }
                allTasks.put(cur.rel, cur);
                if (!alreadyVisited) submittedDirs.incrementAndGet();
                pendingDirs.incrementAndGet();
                queuedDirs.incrementAndGet();
                dirPool.execute(() -> {
                    queuedDirs.decrementAndGet();
                    boolean slotHeld = false;
                    boolean completedTask = false;
                    try {
                        // Adaptive slot: at most adaptive.limit requests live.
                        synchronized (lock) {
                            while (active[0] >= adaptive.limit
                                    && !ScanService.stopRequested
                                    && rootError[0] == null)
                                lock.wait(200);
                            if (ScanService.stopRequested || rootError[0] != null)
                                return;
                            active[0]++; slotHeld = true;
                        }
                        synchronized (lock) { st.dirs++; }
                        long reqT0 = System.currentTimeMillis();
                        Core.HttpResult res = null;
                        int code = -1;
                        for (int attempt = 0; attempt < 3; attempt++) {
                            gate.awaitTurn();
                            try {
                                res = Core.propfind(Core.encodeUrl(cur.url) + "/", auth);
                                code = res.code;
                            } catch (Exception netEx) {
                                // Timeout / reset: CD2 under load. Back off
                                // and retry instead of dropping the folder.
                                if (attempt == 2 || ScanService.stopRequested)
                                    throw netEx;
                                synchronized (lock) {
                                    st.backoffs++;
                                    adaptive.onRateLimited();
                                }
                                gate.penalize();
                                sleepCancellable(attempt == 0 ? 2000 : 5000);
                                continue;
                            }
                            if (code != 429 && code != 403
                                    && code != 500 && code != 503) break;
                            synchronized (lock) {
                                st.backoffs++;
                                adaptive.onRateLimited();
                            }
                            gate.penalize();
                            if (attempt < 2) sleepCancellable(attempt == 0 ? 3000 : 6000);
                        }
                        if (code < 200 || code >= 300)
                            throw new Exception("HTTP " + code + "（"
                                    + Core.failReasonHttp(code) + "）");
                        List<Core.Entry> entries = Core.parsePropfind(res.body);
                        synchronized (lock) {
                            st.dirsOk++;
                            adaptive.onSuccess(System.currentTimeMillis() - reqT0);
                            st.maxConcurrency = Math.max(st.maxConcurrency, adaptive.limit);
                            lock.notifyAll();
                        }
                        List<String> siblings = new ArrayList<>();
                        Map<String, Core.Entry> byName = new HashMap<>();
                        List<Core.Entry> videos = new ArrayList<>();
                        Map<Core.Entry, String> videoRel = new java.util.IdentityHashMap<>();
                        for (Core.Entry e : entries) {
                            String remainder = Core.childRel(e.href, cur.url);
                            if (remainder == null) remainder = e.name();
                            if (remainder.isEmpty()) continue;
                            String name = e.name();
                            if (name.isEmpty()) continue;
                            String childRel = cur.rel.isEmpty()
                                    ? remainder : cur.rel + "/" + remainder;
                            int childDepth = cur.depth
                                    + remainder.split("/").length;
                            if (e.isDir) {
                                if (Core.scanDepthAllowed(childDepth))
                                    submit(new DirTask(root + "/" + childRel,
                                            childRel, childDepth));
                                else synchronized (lock) { st.depthSkipped++; }
                            } else {
                                siblings.add(name);
                                byName.put(name.toLowerCase(java.util.Locale.ROOT), e);
                                if (Core.isVideo(name)) {
                                    videos.add(e);
                                    videoRel.put(e, childRel);
                                } else countUnknownFile(name, st, lock);
                            }
                        }
                        for (Core.Entry v : videos) {
                            if (ScanService.stopRequested) return;
                            synchronized (lock) { st.filesSeen++; }
                            addScanVideo(src, root, videoRel.get(v), v, siblings,
                                    byName, oldByUrl, sink, seenUrls, resumeSeen,
                                    nfoQueue, st, lock);
                        }
                        if (!videos.isEmpty())
                            synchronized (sink) { onBatch.accept(new ArrayList<>(sink)); }
                        completedTask = true;
                    } catch (Exception ex) {
                        if ("SCAN_CANCELLED".equals(ex.getMessage())
                                || ScanService.stopRequested) {
                            // Not done: stays in the checkpoint pending queue.
                        } else {
                            String reason;
                            java.util.regex.Matcher hm = java.util.regex.Pattern
                                    .compile("^HTTP (\\d+)").matcher(
                                            String.valueOf(ex.getMessage()));
                            reason = hm.find()
                                    ? Core.failReasonHttp(Integer.parseInt(hm.group(1)))
                                    : Core.failReasonException(ex);
                            synchronized (lock) {
                                st.failReasons.merge(reason, 1, Integer::sum);
                                if (cur.depth == 0) {
                                    if (rootError[0] == null) rootError[0] = ex;
                                } else {
                                    st.skippedDirs++;
                                    st.failedDirs.add(new Core.FailedDir(
                                            src.id, cur.rel, cur.depth, reason));
                                    completedTask = true; // counted + skipped
                                }
                            }
                        }
                    } finally {
                        if (completedTask) doneDirs.add(cur.rel);
                        if (slotHeld) synchronized (lock) {
                            active[0]--; lock.notifyAll();
                        }
                        pendingDirs.decrementAndGet();
                        long now = System.currentTimeMillis();
                        boolean due;
                        synchronized (lock) {
                            due = now - lastProgAt[0] >= 800;
                            if (due) lastProgAt[0] = now;
                        }
                        if (due && !ScanService.stopRequested) {
                            int done, failed, limit;
                            boolean cap;
                            synchronized (lock) {
                                done = st.dirs; failed = st.skippedDirs;
                                limit = adaptive.limit; cap = st.capHit;
                            }
                            int queued = queuedDirs.get()
                                    + Math.max(0, pendingDirs.get() - 1);
                            long sessionDone = Math.max(0, done - sessionBaseDirs);
                            long perMin = sessionDone * 60000L
                                    / Math.max(1, now - t0);
                            String eta = "";
                            if (perMin > 0 && queued > 0) {
                                long etaMin = (queued + perMin - 1) / perMin;
                                eta = etaMin <= 1 ? " · 约还需不到1分钟"
                                        : " · 约还需 " + etaMin + " 分钟";
                            }
                            onProgress.accept("正在扫描「" + src.name
                                    + "」· 已扫文件夹 " + done + " · 待扫 " + queued
                                    + " · 已找到 " + (alreadyFound + sink.size())
                                    + " 部 · 约 " + perMin + " 文件夹/分钟"
                                    + " · 并发 " + limit
                                    + (failed > 0 ? " · 失败 " + failed : "")
                                    + (cap ? " · ⚠已达保护上限" : "") + eta);
                        }
                        if (checkpointDue(job) || ScanService.stopRequested) {
                            snapshotQueue();
                            maybeWriteCheckpoint(job, false, false);
                        }
                        synchronized (lock) { lock.notifyAll(); }
                    }
                });
            }
        }
        Submitter submitter = new Submitter();
        if (resumedBfs && resumePending != null && !resumePending.isEmpty()) {
            for (Core.ScanDir d : resumePending)
                submitter.submit(new DirTask(
                        d.rel.isEmpty() ? root : root + "/" + d.rel,
                        d.rel, d.depth), true);
        } else {
            submitter.submit(new DirTask(root, "", 0));
        }
        submitter.snapshotQueue();
        maybeWriteCheckpoint(job, true, false);
        synchronized (lock) {
            while (pendingDirs.get() > 0 && !ScanService.stopRequested
                    && rootError[0] == null)
                lock.wait(250);
        }
        dirPool.shutdownNow();
        if (ScanService.stopRequested || rootError[0] != null) {
            // Latest pending queue, forced out before the caller summarises.
            submitter.snapshotQueue();
            maybeWriteCheckpoint(job, true, false);
        }
        if (ScanService.stopRequested) throw new Exception("SCAN_CANCELLED");
        if (rootError[0] != null) throw rootError[0];
        if (params[1] > 1)
            st.method = "逐目录扫（自适应并发，最高 " + st.maxConcurrency + " 路）"
                    + (resumedBfs ? "（断点续扫）" : "");
    }

    void sleepCancellable(long ms) throws Exception {
        for (long slept = 0; slept < ms; slept += 250) {
            if (ScanService.stopRequested) throw new Exception("SCAN_CANCELLED");
            Thread.sleep(Math.min(250, ms - slept));
        }
    }

    // ---------- Posters ----------
    // Root cause of "海报没出全" (v0.3.9): the grid is sized to ALL rows
    // inside the page ScrollView, so a big library binds every cell at once;
    // rows + grid + scan live-merge rebinds each enqueued a duplicate
    // download into a 3-thread FIFO queue with no dedup and no retry, so
    // visible posters sat behind hundreds of duplicates and any failure
    // (429/timeout/oversize) left a permanent placeholder.
    // Fix: in-flight dedup, visible-first lazy start, scroll-stop refill,
    // gentle prefetch, one retry with backoff, sampled decode, distinct
    // loading/failure placeholders with tap-to-retry.
    void loadPoster(Core.Item it, ImageView iv) { loadPoster(it, iv, 360); }
    void loadPoster(Core.Item it, ImageView iv, int maxW) { loadPoster(it, iv, maxW, false); }
    void loadPoster(Core.Item it, ImageView iv, int maxW, boolean plainFace) {
        loadPoster(it, iv, maxW, plainFace, 0);
    }
    // Detail poster: bitmap is shown full-width and uncropped. Real bitmaps
    // resize the view to their own aspect (no letterbox bars); placeholders
    // keep the standard 2:3 box so the page does not jump while loading.
    void setPosterBitmap(ImageView iv, Bitmap bmp, int aspectWidth, boolean real) {
        iv.setImageBitmap(bmp);
        if (!real || aspectWidth <= 0 || bmp == null) return;
        int h = Core.detailPosterHeight(aspectWidth, bmp.getWidth(), bmp.getHeight());
        ViewGroup.LayoutParams lp = iv.getLayoutParams();
        if (lp != null && (lp.width != aspectWidth || Math.abs(lp.height - h) > 1)) {
            lp.width = aspectWidth;
            lp.height = h;
            iv.setLayoutParams(lp);
        }
    }
    void loadPoster(Core.Item it, ImageView iv, int maxW, boolean plainFace, int aspectWidth) {
        String key = it.posterUrl + "|" + maxW;
        iv.setTag(key);
        iv.setOnClickListener(null); iv.setClickable(false);
        if (it.demo) {
            posterViews.remove(iv);
            setPosterBitmap(iv, demoPoster(it), aspectWidth, true);
            return;
        }
        if (it.posterUrl.isEmpty()) {
            posterViews.remove(iv);
            setPosterBitmap(iv, plainFace ? plainDisc() : placeholder(it.title, 2),
                    aspectWidth, false);
            if (it.srcId != null && it.srcId.startsWith("chart")) {
                iv.setClickable(true);
                iv.setOnClickListener(v -> ensureChart(homeMode, true));
            }
            return;
        }
        PosterReq req = new PosterReq(it, maxW, plainFace, key);
        req.aspectWidth = aspectWidth;
        posterViews.put(iv, req);
        Bitmap cached = memCache.get(key);
        if (cached == null && maxW <= 900)
            cached = memCache.get(it.posterUrl + "|900");
        if (cached == null && maxW <= POSTER_WALL_W)
            cached = memCache.get(it.posterUrl + "|" + POSTER_HERO_W);
        if (cached != null) {
            req.state = 2; setPosterBitmap(iv, cached, aspectWidth, true); return;
        }
        // Interim face while the big decode runs: biggest smaller tier.
        Bitmap small = maxW > 900 ? memCache.get(it.posterUrl + "|900") : null;
        if (small == null) small = memCache.get(it.posterUrl + "|" + POSTER_WALL_W);
        if (small != null) setPosterBitmap(iv, small, aspectWidth, true);
        else setPosterBitmap(iv, plainFace ? plainDisc() : placeholder(it.title, 0),
                aspectWidth, false);
        // Start after layout so visibility is known; offscreen cells wait
        // for scroll-stop refill / prefetch instead of flooding the queue.
        iv.post(() -> {
            if (!key.equals(iv.getTag())) return;
            if (maxW > 360 || plainFace || isPosterVisible(iv)) startPoster(iv, req, false);
            else scheduleRefill(700);
        });
    }
    boolean isPosterVisible(ImageView iv) {
        return iv.isAttachedToWindow() && iv.isShown()
                && iv.getGlobalVisibleRect(new Rect());
    }
    // Scroll stopped (or idle tick): start every visible pending poster,
    // retry visible failures older than 15s, then gently prefetch a few
    // offscreen ones so a big library eventually fills in completely.
    // Prefetch pauses while playing (bandwidth) or scanning (115 requests).
    void refillVisiblePosters() {
        long refillNow = System.currentTimeMillis();
        if (scanning && refillNow - lastPosterRefillAt < 2000) {
            scheduleRefill(2000 - (refillNow - lastPosterRefillAt));
            return;
        }
        lastPosterRefillAt = refillNow;
        List<Map.Entry<ImageView, PosterReq>> snap;
        synchronized (posterViews) { snap = new ArrayList<>(posterViews.entrySet()); }
        long now = System.currentTimeMillis();
        int prefetch = 0; boolean anyPending = false;
        for (Map.Entry<ImageView, PosterReq> e : snap) {
            ImageView iv = e.getKey(); PosterReq req = e.getValue();
            if (iv == null || req == null) continue;
            if (!iv.isAttachedToWindow()) { posterViews.remove(iv); continue; }
            if (!req.key.equals(iv.getTag())) continue;
            if (req.state == 0) {
                anyPending = true;
                if (isPosterVisible(iv)) startPoster(iv, req, false);
                else if (!inPlayer && !scanning && prefetch < 4) { prefetch++; startPoster(iv, req, false); }
            } else if (req.state == 3 && isPosterVisible(iv)) {
                Long fa = posterFailAt.get(req.key);
                if (fa == null || now - fa > 15_000) { req.state = 0; startPoster(iv, req, false); }
                else anyPending = true;
            }
        }
        if (anyPending) scheduleRefill(1200);
    }
    void startPoster(ImageView iv, PosterReq req, boolean force) {
        if (req.state == 1 || req.state == 2) return;
        if (!force) {
            Long fa = posterFailAt.get(req.key);
            if (fa != null && System.currentTimeMillis() - fa < 15_000) {
                req.state = 3; showPosterFailure(iv, req); return;
            }
        }
        req.state = 1;
        synchronized (posterWaiters) {
            List<ImageView> ws = posterWaiters.get(req.key);
            if (ws != null) { // same poster already downloading: just wait
                if (!ws.contains(iv)) ws.add(iv);
                return;
            }
            ws = new ArrayList<>(); ws.add(iv);
            posterWaiters.put(req.key, ws);
        }
        Core.Item it = req.item; int maxW = req.maxW; String key = req.key;
        posterPool.execute(() -> {
            Bitmap bmp = fetchPoster(it, maxW, key);
            if (bmp != null) { memCache.put(key, bmp); posterFailAt.remove(key); }
            else posterFailAt.put(key, System.currentTimeMillis());
            List<ImageView> ws;
            synchronized (posterWaiters) { ws = posterWaiters.remove(key); }
            Bitmap fb = bmp;
            ui.post(() -> {
                if (ws == null) return;
                for (ImageView w : ws) {
                    if (!key.equals(w.getTag())) continue;
                    PosterReq r = posterViews.get(w);
                    if (fb != null) {
                        if (r != null) r.state = 2;
                        w.setOnClickListener(null); w.setClickable(false);
                        // Detail hero shows art sharp (v0.7.11, user
                        // asked: no more blurred poster).
                        if (w == detailHeroBg) setHeroArt(w, fb);
                        else setPosterBitmap(w, fb, r == null ? 0 : r.aspectWidth, true);
                    } else if (r != null) {
                        r.state = 3; showPosterFailure(w, r);
                    }
                }
                scheduleRefill(400); // keep the pipeline moving / prefetching
            });
        });
    }
    void showPosterFailure(ImageView iv, PosterReq req) {
        if (req.plainFace) { iv.setImageBitmap(plainDisc()); return; }
        Bitmap small = req.maxW > 900
                ? memCache.get(req.item.posterUrl + "|900") : null;
        if (small == null) small = memCache.get(req.item.posterUrl + "|360");
        if (small != null && req.maxW > 360) {
            setPosterBitmap(iv, small, req.aspectWidth, true);
            return;
        }
        setPosterBitmap(iv, placeholder(req.item.title, 1), req.aspectWidth, false);
        iv.setClickable(true);
        iv.setOnClickListener(v -> {
            iv.setOnClickListener(null); iv.setClickable(false);
            setPosterBitmap(iv, placeholder(req.item.title, 0), req.aspectWidth, false);
            req.state = 0; startPoster(iv, req, true); // tap = retry now
        });
    }
    // Disk cache first (incl. the other size as an interim), then network
    // with one retry. Network starts are staggered >=50ms apart across the
    // 5 poster threads so 115/CD2 never sees a burst.
    Bitmap fetchPoster(Core.Item it, int maxW, String key) {
        try {
            File f = new File(getCacheDir(), "p_" + md5(key));
            if (f.exists()) {
                Bitmap b = decodeFileSampled(f, maxW);
                if (b != null) return b;
                f.delete(); // corrupt cache entry: refetch below
            }
            File alt = new File(getCacheDir(), "p_" + md5(it.posterUrl + "|" + POSTER_HERO_W));
            if (alt.exists() && maxW <= 360) {
                Bitmap b = decodeFileSampled(alt, maxW);
                if (b != null) return b;
            }
        } catch (Exception ignored) {}
        boolean online = it.srcId != null && (it.srcId.startsWith("online")
                || it.srcId.startsWith("chart"))
                || (it.posterReferer != null && !it.posterReferer.isEmpty()
                    && it.posterUrl.startsWith("http"));
        for (int attempt = 0; attempt < 2; attempt++) {
            int code = -1;
            try {
                synchronized (posterWaiters) {
                    long wait = lastPosterNetAt + 50 - System.currentTimeMillis();
                    if (wait > 0) Thread.sleep(wait);
                    lastPosterNetAt = System.currentTimeMillis();
                }
                HttpURLConnection c = conn(it.posterUrl, "GET", authFor(it));
                c.setConnectTimeout(6000); c.setReadTimeout(12000);
                if (online) {
                    // Anti-hotlink CDNs 403 the default Java UA / missing
                    // Referer. Browser UA + source-supplied headers first;
                    // retry with the pic's own origin as Referer.
                    c.setRequestProperty("User-Agent",
                            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 "
                            + "(KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36");
                    boolean hasRef = false;
                    if (it.posterHeaders != null)
                        for (Map.Entry<String, String> e : it.posterHeaders.entrySet()) {
                            c.setRequestProperty(e.getKey(), e.getValue());
                            if (e.getKey().equalsIgnoreCase("referer")) hasRef = true;
                        }
                    if (!hasRef) {
                        String ref = attempt == 0 && it.posterReferer != null
                                && !it.posterReferer.isEmpty()
                                ? it.posterReferer : Online.origin(it.posterUrl);
                        if (!ref.isEmpty()) c.setRequestProperty("Referer", ref);
                    }
                }
                code = c.getResponseCode();
                if (code == 200) {
                    byte[] data = readBytes(c.getInputStream(), maxW > 360 ? 32_000_000 : 16_000_000);
                    Bitmap bmp = decodeSampled(data, maxW);
                    if (bmp != null) {
                        bmp = scaleDown(bmp, maxW);
                        try {
                            File f = new File(getCacheDir(), "p_" + md5(key));
                            FileOutputStream fos = new FileOutputStream(f);
                            // Big tiers keep the ORIGINAL bytes: a JPEG85
                            // recompress of a downscale was half the
                            // softness. Wall thumbs stay small JPEGs.
                            if (maxW > 360) fos.write(data);
                            else bmp.compress(Bitmap.CompressFormat.JPEG, 85, fos);
                            fos.close();
                        } catch (Exception ignored) {}
                        return bmp;
                    }
                }
            } catch (Exception ignored) {}
            if (attempt == 0) {
                try { Thread.sleep(code == 429 || code == 503 ? 2500 : 800); }
                catch (InterruptedException ignored) {}
            }
        }
        // Network failed: a smaller cached tier still beats a
        // placeholder (wall <- hero original, hero/card <- old 900).
        try {
            File alt = new File(getCacheDir(),
                    "p_" + md5(it.posterUrl + "|" + (maxW > 900 ? 900 : POSTER_HERO_W)));
            if (alt.exists()) return decodeFileSampled(alt, maxW);
        } catch (Exception ignored) {}
        return null;
    }
    // Bounds-first sampled decode: a huge poster.jpg no longer decodes at
    // full resolution (OOM / >6MB truncation used to fail silently).
    Bitmap decodeSampled(byte[] data, int maxW) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, o);
        if (o.outWidth <= 0 || o.outHeight <= 0) return null;
        int maxH = maxW * 2;
        int sample = 1;
        // Only halve while BOTH dims stay at/above target: the old ||
        // halved width below maxW for tall posters, then scaleDown
        // could not bring the detail back (v0.7.12).
        while (o.outWidth / (sample * 2) >= maxW
                && o.outHeight / (sample * 2) >= maxW) sample *= 2;
        o.inJustDecodeBounds = false; o.inSampleSize = sample;
        Bitmap b = BitmapFactory.decodeByteArray(data, 0, data.length, o);
        return b == null ? null : scaleDown(b, maxW);
    }
    Bitmap decodeFileSampled(File f, int maxW) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        if (o.outWidth <= 0 || o.outHeight <= 0) return null;
        int maxH = maxW * 2;
        int sample = 1;
        // Only halve while BOTH dims stay at/above target: the old ||
        // halved width below maxW for tall posters, then scaleDown
        // could not bring the detail back (v0.7.12).
        while (o.outWidth / (sample * 2) >= maxW
                && o.outHeight / (sample * 2) >= maxW) sample *= 2;
        o.inJustDecodeBounds = false; o.inSampleSize = sample;
        Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        return b == null ? null : scaleDown(b, maxW);
    }
    byte[] readBytes(InputStream in, int limit) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192]; int n;
        while ((n = in.read(buf)) > 0) { bos.write(buf, 0, n); if (bos.size() > limit) break; }
        return bos.toByteArray();
    }
    Bitmap scaleDown(Bitmap b, int maxW) {
        int maxH = maxW * 2;
        if (b.getWidth() <= maxW && b.getHeight() <= maxH) return b;
        double scale = Math.min((double) maxW / b.getWidth(),
                (double) maxH / b.getHeight());
        int w = Math.max(1, (int) Math.round(b.getWidth() * scale));
        int h = Math.max(1, (int) Math.round(b.getHeight() * scale));
        return Bitmap.createScaledBitmap(b, w, h, true);
    }
    String md5(String s) {
        String v = s == null ? "" : s;
        try {
            byte[] d = MessageDigest.getInstance("MD5").digest(v.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte x : d) sb.append(String.format("%02x", x));
            return sb.toString();
        } catch (Exception e) { return String.valueOf(v.hashCode()); }
    }
    // Prefs typed getters throw ClassCastException if an older build (or a
    // restored backup) stored a different type under the same key. Detail /
    // play paths must never die on that: fall back to the default instead.
    long safeLong(String key, long def) {
        try { return prefs.getLong(key, def); }
        catch (Exception e) {
            try {
                Object v = prefs.getAll().get(key);
                if (v instanceof Number) return ((Number) v).longValue();
                if (v instanceof String) return Long.parseLong((String) v);
            } catch (Exception ignored) {}
            return def;
        }
    }
    boolean safeBool(String key, boolean def) {
        try { return prefs.getBoolean(key, def); }
        catch (Exception e) { return def; }
    }
    String safeString(String key, String def) {
        try {
            String v = prefs.getString(key, def);
            return v == null ? def : v;
        } catch (Exception e) { return def; }
    }
    // Play entry guard: a crash here used to exit the app with no message.
    // Surface the error in a dialog and stay on the current page instead.
    void guardPlay(String what, Runnable r) {
        try { r.run(); }
        catch (Throwable t) { showPlayError(what, t); }
    }
    void showPlayError(String what, Throwable t) {
        try {
            String msg = t == null ? "" : String.valueOf(t.getMessage());
            if ("null".equals(msg)) msg = "";
            new AlertDialog.Builder(this)
                    .setTitle("播放没打开")
                    .setMessage(what + "时出错，应用没有退出。\n"
                            + (t == null ? "" : t.getClass().getSimpleName())
                            + (msg.isEmpty() ? "" : "：" + msg)
                            + "\n再点一次，或换一集/换条线路试；还不行把这行字发我。")
                    .setPositiveButton("知道了", null)
                    .show();
        } catch (Throwable ignored) {
            try { toast("播放没打开，再点一次试试"); } catch (Throwable ignored2) {}
        }
    }
    Bitmap placeholder(String title) { return placeholder(title, 2); }
    // state: 0 loading （加载中） 1 failed （点按重试） 2 no poster （无海报）.
    // Dark gradient + big first character + title, cached per title+state
    // (generating a 360x540 bitmap on every bind was itself a jank source).
    Bitmap placeholder(String title, int state) {
        String t = title == null ? "" : title.trim();
        String ck = state + "|" + t;
        synchronized (placeholderCache) {
            Bitmap hit = placeholderCache.get(ck);
            if (hit != null) return hit;
            if (placeholderCache.size() > 48) placeholderCache.clear();
        }
        // 240x360 is plenty for a placeholder and ~55% less memory than
        // the old 360x540; dozens are alive while scrolling a big wall.
        Bitmap b = Bitmap.createBitmap(240, 360, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, 0, 360, CARD2, CARD, Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, 240, 360, p);
        p.setShader(null);
        String first = t.isEmpty() ? "影" : new String(Character.toChars(t.codePointAt(0)));
        p.setColor(state == 0 ? ACC : SUB); p.setTextSize(80); p.setFakeBoldText(true);
        cv.drawText(first, (240 - p.measureText(first)) / 2, 160, p);
        p.setFakeBoldText(false); p.setColor(TXT); p.setTextSize(19);
        for (int i = 0, line = 0; i < t.length() && line < 4; i += 9, line++) {
            String part = t.substring(i, Math.min(t.length(), i + 9));
            cv.drawText(part, Math.max(10, (240 - p.measureText(part)) / 2), 213 + line * 27, p);
        }
        p.setTextSize(16);
        p.setColor(state == 1 ? STAR : FAINT);
        String hint = state == 0 ? "加载中…" : state == 1 ? "海报加载失败 · 点按重试" : "无海报";
        cv.drawText(hint, (240 - p.measureText(hint)) / 2, 333, p);
        synchronized (placeholderCache) { placeholderCache.put(ck, b); }
        return b;
    }
    Bitmap demoPoster(Core.Item it) {
        Bitmap b = memCache.get("demo" + it.demoSeed);
        if (b != null) return b;
        b = Bitmap.createBitmap(300, 450, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        int[] cols = {0xFF274156, 0xFF5B2A4A, 0xFF1F4D3A, 0xFF6B3A1F, 0xFF333A6B, 0xFF5A1F1F};
        int c1 = cols[it.demoSeed % cols.length], c2 = cols[(it.demoSeed + 3) % cols.length];
        Paint p = new Paint();
        p.setShader(new LinearGradient(0, 0, 300, 450, c1, c2, Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, 300, 450, p);
        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        tp.setColor(Color.WHITE); tp.setTextSize(34); tp.setFakeBoldText(true);
        String t = it.title;
        cv.drawText(t, Math.max(16, (300 - tp.measureText(t)) / 2), 220, tp);
        tp.setTextSize(22); tp.setFakeBoldText(false); tp.setColor(PLAYER_SUB);
        String y = it.year + " · " + it.category;
        cv.drawText(y, Math.max(16, (300 - tp.measureText(y)) / 2), 262, tp);
        memCache.put("demo" + it.demoSeed, b);
        return b;
    }
    List<Core.Item> demoItems() {
        String[][] d = {
            {"示例影片 01", "2024", "电影"}, {"示例影片 02", "2023", "电影"},
            {"示例影片 03", "2025", "剧集"}, {"示例影片 04", "2022", "剧集"},
            {"示例影片 05", "2024", "纪录片"}, {"示例影片 06", "2021", "电影"},
            {"示例影片 07", "2025", "动画"}, {"示例影片 08", "2020", "电影"},
            {"示例影片 09", "2024", "剧集"}, {"示例影片 10", "2023", "纪录片"},
            {"示例影片 11", "2025", "电影"}, {"示例影片 12", "2019", "动画"}};
        List<Core.Item> out = new ArrayList<>();
        for (int i = 0; i < d.length; i++) {
            Core.Item it = new Core.Item();
            it.title = d[i][0]; it.year = d[i][1]; it.category = d[i][2];
            it.plot = "这是演示条目，用来预览海报墙、搜索和详情页。填好 WebDAV 并扫描后，这里会换成你 115 里的真实影片，海报用你自己的 poster.jpg，标题和简介读 .nfo。";
            it.fileName = "demo" + (i + 1) + ".mp4"; it.demo = true; it.demoSeed = i;
            it.modified = System.currentTimeMillis() - i * 86400000L;
            out.add(it);
        }
        return out;
    }

    // ---------- Detail & player ----------
    // Year + category line without duplication (category often = "Title (Year)").
    String metaText(Core.Item it) {
        StringBuilder sb = new StringBuilder();
        if (!it.year.isEmpty()) sb.append(it.year);
        String cat = it.category == null ? "" : it.category.trim();
        boolean dup = cat.isEmpty() || cat.equalsIgnoreCase(it.title)
                || cat.toLowerCase().startsWith(it.title.toLowerCase())
                || cat.equals(it.year);
        if (!dup) { if (sb.length() > 0) sb.append("　"); sb.append(Core.shortCategory(cat)); }
        return sb.toString();
    }
    // Rating/runtime/genre/actor chips; genre & actor chips filter the wall.
    void fillDetailChips(Core.Item it, LinearLayout box) {
        box.removeAllViews();
        List<String[]> chips = new ArrayList<>(); // label, kind, value
        for (String g : Core.splitList(it.genres)) chips.add(new String[]{g, "genre", g});
        for (String a : Core.splitList(it.actors)) chips.add(new String[]{a, "actor", a});
        if (chips.isEmpty()) { box.setVisibility(View.GONE); return; }
        box.setVisibility(View.VISIBLE);
        LinearLayout row = null;
        int used = 0;
        int maxW = getResources().getDisplayMetrics().widthPixels - dp(padDp() * 2);
        for (String[] c : chips) {
            boolean clickable = !c[1].isEmpty();
            TextView chip = chip(c[0], false);
            chip.setTextSize(T_SMALL);
            chip.setPadding(dp(12), dp(6), dp(12), dp(6));
            if (clickable) {
                chip.setTextColor(ACC);
                chip.setOnClickListener(v -> {
                    filterGenre = c[1].equals("genre") ? c[2] : "";
                    filterActor = c[1].equals("actor") ? c[2] : "";
                    curCategory = "全部"; curQuery = "";
                    showHome(0);
                });
            }
            chip.measure(0, 0);
            int w = chip.getMeasuredWidth() + dp(8);
            if (row == null || used + w > maxW) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_HORIZONTAL);
                box.addView(row);
                used = 0;
            }
            row.addView(chip);
            used += w;
        }
    }
    // ---------- Detail page v0.7.0 (reference layout, own assets) ----------
    // Hero (v0.7.11 sharp): backdrop/fanart fills the hero sharp with a
    // sharp poster card over it; no backdrop -> the poster itself sharp,
    // FIT_CENTER full height so faces are never cropped, gradient into
    // page bg, big centred title + meta line. No poster (e.g. 低端影视 vod_pic is
    // always "" — its mirror has no cover urls) or poster not landed yet
    // -> centred placeholder poster card with the title, never empty black.
    FrameLayout detailHero(Core.Item posterItem, String title, String meta,
                           Runnable back) {
        FrameLayout hero = new FrameLayout(this);
        hero.setBackground(gradBg3(BANNER1, BANNER2, BANNER3, 0));
        int heroH = isTv() ? 420 : Math.max(dp(430),
                (int) (getResources().getDisplayMetrics().heightPixels * 0.56f));
        hero.setLayoutParams(new LinearLayout.LayoutParams(-1, heroH));
        detailHeroBg = null; detailHeroCard = null; detailHeroPosterCard = false;
        // v0.7.9: local artwork priority — backdrop/fanart heads the
        // detail page sharp; poster sharp is the fallback. Toggle off
        // = online/poster first, local still used when nothing else.
        boolean localFirst = prefs.getBoolean("localArtFirst", true);
        String rawHeroUrl = posterItem == null ? "" : Core.heroArtUrl(localFirst,
                posterItem.backdropUrl, posterItem.posterUrl);
        detailHeroBackdrop = posterItem != null && !rawHeroUrl.isEmpty()
                && rawHeroUrl.equals(posterItem.backdropUrl);
        // Chart/online posters are small CDN renditions; upgrade the
        // size token so the hero is sharp, not a blurred upscale.
        String heroUrl = Douban.hiResPoster(rawHeroUrl);
        Core.Item heroItem = posterItem == null ? null : copyItem(posterItem);
        if (heroItem != null) heroItem.posterUrl = heroUrl;
        boolean hasPic = posterItem != null && (posterItem.demo
                || !heroUrl.isEmpty());
        Bitmap heroCached = null;
        if (hasPic) {
            heroCached = posterItem.demo ? demoPoster(posterItem)
                    : memCache.get(heroUrl + "|" + POSTER_HERO_W);
        }
        if (hasPic) {
            ImageView bg = new ImageView(this);
            detailHeroBg = bg;
            // Backdrop is wide: crop-fill. Poster is 2:3: fit whole
            // height centred, never crop faces (user: 海报清晰显示).
            // v0.7.28 reference: full-bleed poster fills the hero.
            bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
            if (detailHeroBackdrop)
                bg.setColorFilter(0xFFC2C2C2, android.graphics.PorterDuff.Mode.MULTIPLY);
            hero.addView(bg, new FrameLayout.LayoutParams(-1, -1));
            Bitmap cached = heroCached;
            if (cached != null) setHeroArt(bg, cached);
            else {
                int heroW = POSTER_HERO_W; // original art, own cache key
                loadPoster(heroItem, bg, heroW, true);
                String key = heroUrl + "|" + heroW;
                for (int d : new int[]{700, 1800, 3500, 7000})
                    bg.postDelayed(() -> {
                        try {
                            if (!bg.isAttachedToWindow() || !key.equals(bg.getTag()))
                                return;
                            Bitmap b = memCache.get(key);
                            if (b != null && !b.isRecycled()) {
                                posterViews.remove(bg); setHeroArt(bg, b);
                            } else if (d == 3500) {
                                // First fetch failed (anti-hotlink etc.):
                                // force one retry, blur check at 7s picks
                                // it up. List pic is the same cache key.
                                PosterReq r = posterViews.get(bg);
                                if (r != null && r.state != 1) {
                                    r.state = 0; startPoster(bg, r, true);
                                }
                            }
                        } catch (Throwable ignored) {}
                    }, d);
            }
        }
        boolean wantPosterCard = false && detailHeroBackdrop && posterItem != null
                && (posterItem.demo || (posterItem.posterUrl != null
                        && !posterItem.posterUrl.isEmpty()));
        if (heroCached == null || wantPosterCard) {
            // Poster card over a backdrop (sharp, real poster loaded
            // into it), else placeholder card: shown when the source
            // gives no pic at all, while the real poster is still
            // loading, and kept if the fetch fails. setHeroArt hides
            // the placeholder once art lands; a real poster card stays.
            ImageView card = new ImageView(this);
            card.setScaleType(ImageView.ScaleType.CENTER_CROP);
            card.setImageBitmap(placeholder(title, hasPic ? 0 : 2));
            card.setElevation(dp(6));
            roundClip(card, R_POSTER);
            FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(
                    dp(104), dp(156), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            cardLp.topMargin = dp(30);
            hero.addView(card, cardLp);
            detailHeroCard = card;
            if (wantPosterCard) {
                detailHeroPosterCard = true;
                Bitmap pc = posterItem.demo ? demoPoster(posterItem)
                        : memCache.get(posterItem.posterUrl + "|" + POSTER_CARD_W);
                if (pc != null && !pc.isRecycled()) card.setImageBitmap(pc);
                else loadPoster(posterItem, card, POSTER_CARD_W, true);
            }
        }
        View shade = new View(this);
        shade.setBackgroundColor(0x2E000000);
        hero.addView(shade, new FrameLayout.LayoutParams(-1, -1));
        View fade = new View(this);
        fade.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00000000, BG}));
        FrameLayout.LayoutParams fadeLp = new FrameLayout.LayoutParams(-1, dp(280),
                Gravity.BOTTOM);
        hero.addView(fade, fadeLp);
        Button bBack = btn("✕");
        bBack.setTextSize(19);
        bBack.setBackground(stateBg(0x66000000, 0x99000000, R_PILL));
        bBack.setTextColor(Color.WHITE);
        bBack.setPadding(0, 0, 0, dp(3));
        FrameLayout.LayoutParams backLp = new FrameLayout.LayoutParams(dp(52), dp(52),
                Gravity.TOP | Gravity.START);
        backLp.setMargins(dp(14), dp(14), 0, 0);
        bBack.setLayoutParams(backLp);
        bBack.setOnClickListener(v -> back.run());
        hero.addView(bBack);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setGravity(Gravity.CENTER_HORIZONTAL);
        texts.setPadding(dp(28), 0, dp(28), dp(18));
        if (posterItem != null && posterItem.logoUrl != null
                && !posterItem.logoUrl.isEmpty()) {
            ImageView logo = new ImageView(this);
            logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            logo.setVisibility(View.GONE);
            LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(
                    dp(250), dp(78));
            logoLp.gravity = Gravity.CENTER_HORIZONTAL;
            logoLp.bottomMargin = dp(4);
            texts.addView(logo, logoLp);
            loadLogo(posterItem, logo);
        }
        TextView t = tv(title, isTv() ? 40 : 32, Color.WHITE);
        t.getPaint().setFakeBoldText(true);
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(2);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setShadowLayer(dp(6), 0, dp(2), 0xCC000000);
        texts.addView(t);
        TextView m = tv(meta == null ? "" : meta, T_BODY, 0xFFC7D3E0);
        m.setGravity(Gravity.CENTER);
        m.setMaxLines(1);
        m.setEllipsize(android.text.TextUtils.TruncateAt.END);
        m.setPadding(0, dp(8), 0, 0);
        m.setShadowLayer(dp(4), 0, dp(1), 0xCC000000);
        if (meta == null || meta.isEmpty()) m.setVisibility(View.GONE);
        texts.addView(m);
        hero.addView(texts, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        hero.setTag(new TextView[]{t, m}); // for .nfo backfill updates
        return hero;
    }
    // Hero art always sharp (v0.7.11): backdrop crop-filled, poster
    // fit-centred whole. Placeholder card hides; real poster card stays.
    void setHeroArt(ImageView iv, Bitmap bmp) {
        try {
            if (bmp == null || bmp.isRecycled()) return;
            iv.setImageBitmap(bmp);
            if (iv == detailHeroBg && detailHeroCard != null
                    && !detailHeroPosterCard) {
                detailHeroCard.setVisibility(View.GONE);
                detailHeroCard = null;
            }
        } catch (Throwable ignored) {}
    }
    // logo.png/clearlogo over the hero title; stays hidden on failure.
    void loadLogo(Core.Item it, ImageView iv) {
        Core.Item logoItem = copyItem(it);
        logoItem.posterUrl = it.logoUrl;
        String key = it.logoUrl + "|360";
        Bitmap cached = memCache.get(key);
        if (cached != null && !cached.isRecycled()) {
            iv.setImageBitmap(cached); iv.setVisibility(View.VISIBLE); return;
        }
        posterPool.execute(() -> {
            Bitmap bmp = fetchPoster(logoItem, 360, key);
            if (bmp != null) memCache.put(key, bmp);
            ui.post(() -> {
                if (bmp != null && !bmp.isRecycled() && iv.isAttachedToWindow()) {
                    iv.setImageBitmap(bmp); iv.setVisibility(View.VISIBLE);
                }
            });
        });
    }
    void setBlurred(ImageView iv, Bitmap bmp) {
        try {
            if (bmp == null || bmp.isRecycled()) return;
            int w = Math.max(16, Math.min(64, bmp.getWidth() / 14));
            int h = Math.max(16, Math.min(64, bmp.getHeight() / 14));
            iv.setImageBitmap(Bitmap.createScaledBitmap(bmp, w, h, true));
            if (iv == detailHeroBg && detailHeroCard != null) {
                detailHeroCard.setVisibility(View.GONE);
                detailHeroCard = null;
            }
        } catch (Throwable e) { try { iv.setImageBitmap(null); } catch (Throwable ignored) {} }
    }
    void releaseDetailHero() {
        try {
            if (detailHeroCard != null) posterViews.remove(detailHeroCard);
            if (detailHeroBg != null) {
                posterViews.remove(detailHeroBg);
                detailHeroBg.setImageBitmap(null);
                detailHeroBg = null;
                detailHeroCard = null;
            }
        } catch (Throwable ignored) {}
    }
    // Play pill with progress fill + 收藏/喜欢/更多 capsule.
    // pct >= 0: purple fill to pct (continue); pct < 0: full accent fill.
    View detailActions(String playLabel, int pct, Runnable play,
                       Core.Item favItem, String likeKey, Runnable more) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(6), 0, dp(4));
        FrameLayout playBtn = new FrameLayout(this);
        playBtn.setBackground(strokeBg(0xFF232B36, CARD_LINE, R_PILL));
        // No clipToOutline/outline provider: suspected HWUI crash path on
        // some ROMs when the pill is tapped; pill bg radius is enough.
        playBtn.setFocusable(true); playBtn.setClickable(true);
        // Progress fill drawn clipped to the capsule outline: a rounded
        // rect background with R_PILL radius on a narrow fill view renders
        // as an oval spilling past the pill (真机 v0.7.4). Clip + rect
        // keeps the fill inside, width = pct of the pill.
        final int fillC1 = pct >= 0 ? 0xFF7B61E8 : ACC;
        final int fillC2 = pct >= 0 ? 0xFF5B4BD6 : ACC_DARK;
        View fill = new View(this) {
            final Paint fp = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c) {
                float r = getHeight() / 2f;
                Path clip = new Path();
                clip.addRoundRect(0, 0, getWidth(), getHeight(), r, r,
                        Path.Direction.CW);
                c.clipPath(clip);
                int w = pct >= 0
                        ? Math.round(getWidth() * Math.min(100, pct) / 100f)
                        : getWidth();
                if (w <= 0) return;
                fp.setShader(new LinearGradient(0, 0, Math.max(w, 1), 0,
                        fillC1, fillC2, Shader.TileMode.CLAMP));
                c.drawRect(0, 0, w, getHeight(), fp);
            }
        };
        playBtn.addView(fill, new FrameLayout.LayoutParams(-1, -1));
        TextView pt = tv(playLabel, 15, Color.WHITE);
        pt.getPaint().setFakeBoldText(true);
        pt.setGravity(Gravity.CENTER);
        pt.setSingleLine(true);
        pt.setEllipsize(android.text.TextUtils.TruncateAt.END);
        pt.setPadding(dp(14), 0, dp(14), 0);
        playBtn.addView(pt, new FrameLayout.LayoutParams(-1, -1));
        playBtn.setOnClickListener(v -> guardPlay("点播放", play));
        playBtn.setOnFocusChangeListener((v, f) -> playBtn.setBackground(
                f ? focusBg(0xFF232B36, R_PILL)
                  : strokeBg(0xFF232B36, CARD_LINE, R_PILL)));
        row.addView(playBtn, new LinearLayout.LayoutParams(0, dp(58), 1.2f));
        LinearLayout cap = new LinearLayout(this);
        cap.setOrientation(LinearLayout.HORIZONTAL);
        cap.setBackground(strokeBg(0xFF232B36, CARD_LINE, R_PILL));
        LinearLayout.LayoutParams capLp = new LinearLayout.LayoutParams(0, dp(58), 1.0f);
        capLp.setMargins(dp(10), 0, 0, 0);
        TextView fav = tv(isFav(favItem) ? "★" : "☆", 20,
                isFav(favItem) ? STAR : TXT);
        fav.setGravity(Gravity.CENTER); fav.setFocusable(true); fav.setClickable(true);
        fav.setOnClickListener(v -> {
            toggleFav(favItem);
            fav.setText(isFav(favItem) ? "★" : "☆");
            fav.setTextColor(isFav(favItem) ? STAR : TXT);
        });
        cap.addView(fav, new LinearLayout.LayoutParams(0, -1, 1));
        boolean liked = safeBool("like_" + likeKey, false);
        TextView like = tv(liked ? "♥" : "♡", 20, liked ? 0xFFFF5A76 : TXT);
        like.setGravity(Gravity.CENTER); like.setFocusable(true); like.setClickable(true);
        like.setOnClickListener(v -> {
            boolean now = !safeBool("like_" + likeKey, false);
            prefs.edit().putBoolean("like_" + likeKey, now).apply();
            like.setText(now ? "♥" : "♡");
            like.setTextColor(now ? 0xFFFF5A76 : TXT);
            toast(now ? "已喜欢 ♥" : "已取消喜欢");
        });
        cap.addView(like, new LinearLayout.LayoutParams(0, -1, 1));
        TextView dots = tv("···", 20, TXT);
        dots.setGravity(Gravity.CENTER); dots.setFocusable(true); dots.setClickable(true);
        dots.setOnClickListener(v -> guardPlay("打开更多菜单", more));
        cap.addView(dots, new LinearLayout.LayoutParams(0, -1, 1));
        row.addView(cap, capLp);
        return row;
    }
    // Score badge row; only real scores, nothing invented.
    View scoreRow(String score, String extra) {
        boolean has = Core.hasScore(score);
        if (!has && (extra == null || extra.isEmpty())) return null;
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_HORIZONTAL);
        row.setPadding(0, dp(8), 0, dp(2));
        if (has) {
            // Reference rating capsules: coloured source tag + number.
            // Only the real score we have is shown, never invented.
            TextView tag = tv("评分", T_CAPTION, Color.WHITE);
            tag.getPaint().setFakeBoldText(true);
            tag.setBackground(roundBg(0xFF0E7C86, 5));
            tag.setPadding(dp(7), dp(3), dp(7), dp(3));
            row.addView(tag);
            TextView b = tv(score.trim(), 16, Color.WHITE);
            b.getPaint().setFakeBoldText(true);
            b.setPadding(dp(7), 0, dp(12), 0);
            row.addView(b);
        }
        if (extra != null && !extra.isEmpty()) {
            TextView e = tv(extra, T_SMALL, SUB);
            e.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(e);
        }
        return row;
    }
    // Capsule with white selected state (reference lower half).
    Button capsule(String s, boolean selected) {
        Button b = btn(s);
        b.setTextSize(T_SMALL);
        b.setPadding(dp(16), dp(4), dp(16), dp(4));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(40));
        lp.setMargins(0, dp(3), dp(8), dp(3));
        b.setLayoutParams(lp);
        if (selected) {
            b.setBackground(stateBg(Color.WHITE, 0xFFE8EEF4, R_PILL));
            b.setTextColor(Color.BLACK);
            b.getPaint().setFakeBoldText(true);
        } else {
            b.setBackground(strokeStateBg(CARD2, PRESS, CARD_LINE, R_PILL));
            b.setTextColor(SUB);
        }
        return b;
    }
    View capsuleRow(List<Button> caps) {
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (Button b : caps) row.addView(b);
        hsv.addView(row);
        return hsv;
    }
    // Full-width rounded episode/file row card.
    View epRowCard(String title, String sub, boolean current, Runnable click) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(current ? strokeBg(0xFF1D2C42, ACC_LINE, R_CARD)
                : strokeStateBg(CARD, CARD2, CARD_LINE, R_CARD));
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(4), 0, dp(4));
        card.setLayoutParams(lp);
        card.setFocusable(true); card.setClickable(true);
        TextView glyph = tv("▶", 13, current ? Color.WHITE : SUB);
        glyph.setGravity(Gravity.CENTER);
        glyph.setBackground(roundBg(current ? ACC : CARD2, R_PILL));
        card.addView(glyph, new LinearLayout.LayoutParams(dp(38), dp(38)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(12), 0, dp(8), 0);
        TextView tt = tv(title, 15, TXT);
        if (current) tt.getPaint().setFakeBoldText(true);
        tt.setSingleLine(true);
        tt.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(tt);
        if (sub != null && !sub.isEmpty()) {
            TextView st = tv(sub, T_CAPTION, SUB);
            st.setSingleLine(true);
            st.setEllipsize(android.text.TextUtils.TruncateAt.END);
            st.setPadding(0, dp(3), 0, 0);
            col.addView(st);
        }
        card.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        TextView right = tv(current ? "当前" : "›", current ? T_CAPTION : 20,
                current ? ACC : FAINT);
        card.addView(right);
        card.setOnClickListener(v -> guardPlay("点选集播放", click));
        return card;
    }
    void copyText(String label, String text) {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(label, text));
        toast("已复制");
    }
    void showMoreMenu(String title, String[] labels, Runnable[] actions) {
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(title)
                .setItems(labels, (d, which) -> actions[which].run())
                .create();
        dlg.show();
        if (dlg.getWindow() != null)
            dlg.getWindow().setBackgroundDrawable(strokeBg(CARD, CARD_LINE, R_CARD));
    }
    // "播放资源" header: title left, source name right (reference lower half).
    View resourceHeader(String sourceName) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(14), dp(2), dp(4));
        TextView t = tv("播放资源", T_SECTION, TXT);
        t.getPaint().setFakeBoldText(true);
        row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        if (sourceName != null && !sourceName.isEmpty()) {
            TextView s = tv(sourceName, T_CAPTION, FAINT);
            s.setSingleLine(true);
            s.setEllipsize(android.text.TextUtils.TruncateAt.END);
            row.addView(s);
        }
        return row;
    }

    void showDetail(Core.Item it) { showDetail(it, -1, -1); }
    void showDetail(Core.Item it, int seasonSel, int rangeSel) {
        // A chart item is not a playable file: route it to the chart
        // detail (local match or aggregate search), never a fake
        // 豆瓣/TMDB line with a 详情 episode.
        if (Douban.isChartItem(it)) {
            Douban.Entry e = new Douban.Entry();
            e.title = it.title; e.year = it.year; e.poster = it.posterUrl;
            e.subtitle = it.plot; e.section = it.category;
            try { e.rating = Double.parseDouble(it.rating); }
            catch (Exception ignored) {}
            showChartDetail(e, "chart-tmdb".equals(it.srcId));
            return;
        }
        chartDetailOpen = false;
        stopVideo();
        homeFocusUrl = it.videoUrl;
        List<Core.Item> grp = groupOf(it);
        boolean series = isSeriesGroup(grp);
        Core.Item playTarget = series ? seriesPlayTarget(grp)
                : preferredVersion(grp, it);
        long pos = safeLong("pos_" + md5(playTarget.videoUrl), 0);
        long dur = safeLong("dur_" + md5(playTarget.videoUrl), 0);
        boolean watched = isWatched(playTarget);
        List<Core.Item> epsAll = series ? distinctEpisodes(grp) : new ArrayList<>();
        java.util.TreeSet<Integer> seasonSet = new java.util.TreeSet<>();
        for (Core.Item x : epsAll) {
            int[] e = Core.episodeOfAny(x);
            if (e != null) seasonSet.add(e[0]);
        }
        boolean multiSeason = seasonSet.size() > 1;
        int selSeason = seasonSel;
        if (!seasonSet.contains(selSeason)) {
            int[] pe = Core.episodeOfAny(playTarget);
            selSeason = pe != null && seasonSet.contains(pe[0]) ? pe[0]
                    : (seasonSet.isEmpty() ? 1 : seasonSet.first());
        }
        List<Core.Item> eps = new ArrayList<>();
        for (Core.Item x : epsAll) {
            int[] e = Core.episodeOfAny(x);
            if (!multiSeason || (e != null && e[0] == selSeason)) eps.add(x);
        }
        String quality = Core.qualityLabel(playTarget.fileName);
        String suffix = (quality.isEmpty() ? "" : quality + " · ")
                + (series ? "共 " + epsAll.size() + " 集"
                : (grp.size() > 1 ? grp.size() + " 个版本" : ""));
        String baseMeta = metaText(it);
        String meta = baseMeta + (suffix.isEmpty() ? ""
                : (baseMeta.isEmpty() ? "" : " · ") + suffix);
        ScrollView sv = new ScrollView(this); sv.setBackgroundColor(BG);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(BG);
        sv.addView(page);
        FrameLayout hero = detailHero(it, it.title, meta, () -> showHome());
        page.addView(hero);
        TextView[] heroTexts = (TextView[]) hero.getTag();
        heroTexts[1].setTag(suffix);
        LinearLayout root = col();
        page.addView(root);
        // Play / continue + favourite / like / more
        boolean iso = Core.isIso(playTarget.fileName);
        int pct = Core.progressPercent(pos, dur);
        boolean continuing = pos > 5000 && !it.demo && !watched && !iso;
        String playLabel = iso ? "用其他播放器打开"
                : Core.playButtonLabel(continuing, true);
        int fillPct = continuing ? (pct >= 0 ? pct : 8) : -1;
        boolean anyRecord = false;
        for (Core.Item x : grp) if (hasWatchRecord(x)) { anyRecord = true; break; }
        final boolean hasRec = anyRecord;
        String fn0 = it.fileName.isEmpty()
                ? Core.decodePath(it.videoUrl.substring(it.videoUrl.lastIndexOf('/') + 1))
                : it.fileName;
        View actions = detailActions(playLabel, fillPct, () -> {
            if (it.demo) toast("演示模式不能播放，填好 WebDAV 后扫真实库");
            else if (iso) openExternal(playTarget, continuing ? pos : 0);
            else showPlayer(playTarget, continuing ? pos : 0);
        }, it, md5(it.videoUrl), () -> {
            List<String> labels = new ArrayList<>();
            List<Runnable> acts = new ArrayList<>();
            if (continuing && !iso) {
                labels.add("从头播放");
                acts.add(() -> showPlayer(playTarget, 0));
            }
            labels.add("用其他播放器打开");
            acts.add(() -> openExternal(playTarget, continuing ? pos : 0));
            labels.add("复制文件名");
            acts.add(() -> copyText("filename", fn0));
            labels.add("复制片名");
            acts.add(() -> copyText("title", it.title));
            if (hasRec && !it.demo) {
                labels.add(series ? "删除观看记录（整部剧）" : "删除观看记录");
                acts.add(() -> new AlertDialog.Builder(this)
                        .setTitle("删除观看记录？")
                        .setMessage(series
                                ? "删除《" + it.title + "》全部集数的播放进度和已看标记，收藏不受影响。"
                                : "删除《" + it.title + "》的播放进度和已看标记，收藏不受影响。")
                        .setNegativeButton("取消", null)
                        .setPositiveButton("删除", (d, which) -> {
                            deleteWatchRecords(grp);
                            toast("观看记录已删除");
                            showDetail(it);
                        }).show());
            }
            showMoreMenu(it.title, labels.toArray(new String[0]),
                    acts.toArray(new Runnable[0]));
        });
        root.addView(actions);
        if (iso) {
            TextView isoTv = tv("ISO/IMG 光盘镜像：本应用原生播放器播不了，点「用其他播放器打开」选 MX Player / VLC / Kodi 等。地址带鉴权头传给所选播放器，不拼账号密码进链接。",
                    T_SMALL, SUB);
            isoTv.setLineSpacing(dp(4), 1.15f);
            isoTv.setPadding(dp(4), dp(8), dp(4), 0);
            root.addView(isoTv);
        }
        // Synopsis (2-line fold) + score + genre/actor chips
        PlotFold plotFold = addPlotFold(root, it.plot.isEmpty()
                ? (it.demo ? "暂无简介" : "正在读取简介…") : it.plot, 10);
        TextView plotTv = plotFold.tv;
        plotTv.setTag(it.videoUrl);
        TextView diagTv = tv("", T_CAPTION, SUB);
        diagTv.setLineSpacing(dp(3), 1.1f);
        diagTv.setPadding(dp(4), dp(4), dp(4), 0);
        diagTv.setVisibility(View.GONE);
        root.addView(diagTv);
        View score = scoreRow(it.rating,
                it.runtime.isEmpty() ? "" : it.runtime + " 分钟");
        if (score != null) root.addView(score);
        LinearLayout chipsBox = new LinearLayout(this);
        chipsBox.setOrientation(LinearLayout.VERTICAL);
        chipsBox.setGravity(Gravity.CENTER_HORIZONTAL);
        chipsBox.setPadding(0, dp(6), 0, 0);
        root.addView(chipsBox);
        fillDetailChips(it, chipsBox);
        // 播放资源: season capsules, range capsules (1-10), episode rows
        root.addView(resourceHeader(it.srcName));
        if (series) {
            if (multiSeason) {
                List<Button> caps = new ArrayList<>();
                for (int sn : seasonSet) {
                    Button cap = capsule("第 " + sn + " 季", sn == selSeason);
                    final int s2 = sn, curSeason = selSeason;
                    cap.setOnClickListener(v -> {
                        if (s2 != curSeason) showDetail(it, s2, -1);
                    });
                    caps.add(cap);
                }
                root.addView(capsuleRow(caps));
            }
            int curIdx = 0;
            for (int i = 0; i < eps.size(); i++)
                if (eps.get(i).videoUrl.equals(playTarget.videoUrl)) curIdx = i;
            List<int[]> ranges = Core.episodeRanges(eps.size(), 10);
            int selRange = rangeSel >= 0 && rangeSel < ranges.size() ? rangeSel
                    : Core.rangeIndexFor(curIdx, eps.size(), 10);
            if (ranges.size() > 1) {
                List<Button> caps = new ArrayList<>();
                for (int i = 0; i < ranges.size(); i++) {
                    Button cap = capsule(Core.rangeLabel(ranges.get(i)), i == selRange);
                    final int ri = i, curRange = selRange, curSeason2 = selSeason;
                    cap.setOnClickListener(v -> {
                        if (ri != curRange) showDetail(it, curSeason2, ri);
                    });
                    caps.add(cap);
                }
                root.addView(capsuleRow(caps));
            }
            int[] r = ranges.isEmpty() ? new int[]{0, 0} : ranges.get(selRange);
            for (int i = r[0]; i < r[1]; i++) {
                Core.Item ep = eps.get(i);
                boolean cur = ep.videoUrl.equals(playTarget.videoUrl);
                long epPos = prefs.getLong("pos_" + md5(ep.videoUrl), 0);
                long epDur = prefs.getLong("dur_" + md5(ep.videoUrl), 0);
                int epPct = Core.progressPercent(epPos, epDur);
                String sub = isWatched(ep) ? "已看"
                        : (epPos > 5000 ? "看到 " + fmtTime(epPos)
                                + (epPct >= 0 ? " · " + epPct + "%" : "") : ep.fileName);
                root.addView(epRowCard(epLabel(ep, multiSeason), sub, cur, () -> {
                    long start = epPos > 5000 && !isWatched(ep) ? epPos : 0;
                    if (Core.isIso(ep.fileName)) openExternal(ep, start);
                    else showPlayer(ep, start);
                }));
            }
            if (grp.size() > epsAll.size()) {
                root.addView(sectionTitle("线路文件 · " + grp.size() + " 个"));
                List<Core.Item> lines = new ArrayList<>(grp);
                Collections.sort(lines, (a, b) -> {
                    int[] ea = Core.episodeOfAny(a), eb = Core.episodeOfAny(b);
                    if (ea != null && eb != null && (ea[0] != eb[0] || ea[1] != eb[1]))
                        return ea[0] != eb[0] ? ea[0] - eb[0] : ea[1] - eb[1];
                    if (betterFile(a, b)) return -1;
                    if (betterFile(b, a)) return 1;
                    return a.fileName.compareToIgnoreCase(b.fileName);
                });
                for (Core.Item x : lines) {
                    String ext = Core.ext(x.fileName).toUpperCase(java.util.Locale.ROOT);
                    root.addView(epRowCard(x.fileName,
                            epLabel(x, multiSeason) + " · "
                                    + (x.srcName.isEmpty() ? "片源" : x.srcName)
                                    + " · " + ext
                                    + (x.size > 0 ? " · " + fmtSize(x.size) : ""),
                            x.videoUrl.equals(it.videoUrl), () -> {
                                long lp = prefs.getLong("pos_" + md5(x.videoUrl), 0);
                                long start = lp > 5000 && !isWatched(x) ? lp : 0;
                                if (Core.isIso(x.fileName)) openExternal(x, start);
                                else showPlayer(x, start);
                            }));
                }
            }
        } else if (grp.size() > 1) {
            // Multi-version (v0.7.17): best first, pick = remembered.
            List<Core.Item> lines = new ArrayList<>(grp);
            Collections.sort(lines, (a, b) -> {
                long sa = Core.versionScore(a.fileName, a.size);
                long sb = Core.versionScore(b.fileName, b.size);
                if (sa != sb) return sa > sb ? -1 : 1;
                return a.fileName.compareToIgnoreCase(b.fileName);
            });
            root.addView(sectionTitle("版本选择 · 选过的会记住"));
            List<Button> caps = new ArrayList<>();
            for (Core.Item x : lines) {
                boolean cur = x.videoUrl.equals(playTarget.videoUrl);
                String q = Core.qualityLabel(x.fileName);
                Button cap = capsule((q.isEmpty() ? "普通版" : q)
                        + " · " + Core.ext(x.fileName).toUpperCase(java.util.Locale.ROOT),
                        cur);
                cap.setOnClickListener(v -> {
                    rememberVersion(x);
                    toast("已记住这个版本，下次默认播它");
                    showDetail(x);
                });
                caps.add(cap);
            }
            root.addView(capsuleRow(caps));
            for (Core.Item x : lines) {
                boolean cur = x.videoUrl.equals(playTarget.videoUrl);
                String q = Core.qualityLabel(x.fileName);
                root.addView(epRowCard(x.fileName,
                        (q.isEmpty() ? "普通版" : q)
                                + " · " + (x.srcName.isEmpty() ? "片源" : x.srcName)
                                + (x.size > 0 ? " · " + fmtSize(x.size) : "")
                                + (cur ? " · 当前版本" : ""),
                        cur, () -> {
                            rememberVersion(x);
                            toast("已记住这个版本，下次默认播它");
                            showDetail(x);
                        }));
            }
        } else {
            root.addView(epRowCard(fn0,
                    Core.ext(fn0).toUpperCase(java.util.Locale.ROOT)
                            + (it.size > 0 ? " · " + fmtSize(it.size) : ""),
                    false, () -> {
                        if (it.demo) toast("演示模式不能播放，填好 WebDAV 后扫真实库");
                        else if (iso) openExternal(playTarget, continuing ? pos : 0);
                        else showPlayer(playTarget, continuing ? pos : 0);
                    }));
        }
        // File name card
        LinearLayout fnCard = cardBox();
        TextView fnT = sectionTitle("文件名字"); fnT.setPadding(dp(2), 0, 0, dp(8)); fnCard.addView(fnT);
        TextView fnTv = tv(fn0, T_BODY, TXT);
        fnTv.setLineSpacing(dp(3), 1.1f);
        fnTv.setTextIsSelectable(true);
        fnCard.addView(fnTv);
        String folder = "";
        int slash = it.videoUrl.lastIndexOf('/');
        if (slash > 0) {
            folder = it.videoUrl.substring(0, slash);
            int hostEnd = folder.indexOf('/', folder.indexOf("://") + 3);
            if (hostEnd >= 0) folder = folder.substring(hostEnd);
            folder = Core.decodePath(folder);
        }
        if (!folder.isEmpty() || !it.srcName.isEmpty()) {
            TextView folderTv = tv((folder.isEmpty() ? "" : "所在文件夹：" + folder)
                    + (it.srcName.isEmpty() ? "" : (folder.isEmpty() ? "" : "\n")
                    + "片源：" + it.srcName), T_CAPTION, SUB);
            folderTv.setTextIsSelectable(true);
            folderTv.setPadding(0, dp(6), 0, 0);
            fnCard.addView(folderTv);
        }
        root.addView(fnCard);
        // 同演员 / 同类推荐 (only when there is something to show)
        java.util.Set<String> disabled = disabledSrcIds();
        if (!it.actors.isEmpty()) {
            List<Core.Item> sameActor = new ArrayList<>();
            for (Core.Item x : items) {
                if (gkey(x).equals(gkey(it))) continue;
                if (!visibleItem(x, disabled)) continue;
                for (String a : Core.splitList(it.actors))
                    if (Core.listContains(x.actors, a)) { sameActor.add(x); break; }
                if (sameActor.size() >= 12) break;
            }
            View rowA = hRow("同演员", sameActor, false);
            if (rowA != null) root.addView(rowA);
        }
        List<Core.Item> sameCat = new ArrayList<>();
        for (Core.Item x : items) {
            if (gkey(x).equals(gkey(it))) continue;
            if (!visibleItem(x, disabled)) continue;
            if (x.category.equals(it.category)) sameCat.add(x);
            if (sameCat.size() >= 12) break;
        }
        View rowC = hRow("同类推荐", sameCat, false);
        if (rowC != null) root.addView(rowC);
        // Old library entries may lack plot/actors: backfill from .nfo once.
        if (!it.demo && (it.plot.isEmpty() || !it.nfoChecked))
            fetchPlot(it, plotFold, diagTv, heroTexts[0], heroTexts[1], chipsBox);
        page.addView(new View(this),
                new LinearLayout.LayoutParams(-1, dp(36))); // nav clearance
        setContentView(sv);
        if (isTv()) {
            View playBtn = ((ViewGroup) actions).getChildAt(0);
            playBtn.post(() -> playBtn.requestFocus());
        }
    }
    // Plot missing from the index: PROPFIND the video's folder, GET every
    // .nfo in it (then recorded/<video>.nfo/movie.nfo fallbacks), cache hit.
    // On failure show a one-line diagnosis so a screenshot pinpoints why.
    void fetchPlot(Core.Item it, PlotFold plotFold, TextView diagTv,
                   TextView titleTv, TextView metaTv, LinearLayout chipsBox) {
        pool.execute(() -> {
            String auth = authFor(it);
            Core.Item tmp = new Core.Item();
            String hitUrl = null;
            StringBuilder diag = new StringBuilder("诊断：");
            List<String> cands = new ArrayList<>();
            int slash = it.videoUrl == null ? -1 : it.videoUrl.lastIndexOf('/');
            if (slash > 0) {
                String dirUrl = it.videoUrl.substring(0, slash + 1);
                try {
                    Core.HttpResult res = Core.propfind(dirUrl, auth);
                    List<Core.Entry> entries = (res.code == 207 || res.code == 200)
                            ? Core.parsePropfind(res.body) : new ArrayList<>();
                    List<String> inDir = Core.nfoUrlsInDir(entries, dirUrl, it.fileName);
                    diag.append("同目录 PROPFIND ").append(res.code)
                            .append("，nfo ").append(inDir.size()).append(" 个");
                    // List what the folder actually holds, so one screenshot
                    // shows whether an .nfo is there at all and its exact name.
                    StringBuilder files = new StringBuilder();
                    for (Core.Entry e : entries) {
                        if (e.isDir || e.name().isEmpty()) continue;
                        if (files.length() > 0) files.append("、");
                        files.append(e.name());
                        if (files.length() > 140) { files.append("…"); break; }
                    }
                    if (files.length() > 0) diag.append("；同目录文件：").append(files);
                    cands.addAll(inDir);
                } catch (Exception e) {
                    diag.append("同目录 PROPFIND 异常（")
                            .append(e.getClass().getSimpleName()).append("）");
                }
                // Some libraries keep the .nfo one level up, named after the
                // film folder. Only take parent .nfo files whose name matches
                // this film (folder / video base / movie.nfo), never a
                // neighbour's, since the parent may hold many films.
                try {
                    String noSlash = dirUrl.endsWith("/")
                            ? dirUrl.substring(0, dirUrl.length() - 1) : dirUrl;
                    int ps = noSlash.lastIndexOf('/');
                    if (ps > 0) {
                        String parentUrl = noSlash.substring(0, ps + 1);
                        String folder = Core.decodePath(noSlash.substring(ps + 1));
                        Core.HttpResult pres = Core.propfind(parentUrl, auth);
                        if (pres.code == 207 || pres.code == 200) {
                            String[] want = {folder + ".nfo",
                                    Core.baseName(it.fileName) + ".nfo", "movie.nfo"};
                            int added = 0;
                            for (String u : Core.nfoUrlsInDir(
                                    Core.parsePropfind(pres.body), parentUrl, it.fileName)) {
                                String nm = Core.decodePath(
                                        u.substring(u.lastIndexOf('/') + 1));
                                for (String w : want) {
                                    if (nm.equalsIgnoreCase(w) && !cands.contains(u)) {
                                        cands.add(u); added++;
                                    }
                                }
                            }
                            diag.append("；上一级匹配 nfo ").append(added).append(" 个");
                        }
                    }
                } catch (Exception ignored) {}
            } else diag.append("视频地址异常");
            for (String u : Core.nfoCandidates(it)) if (!cands.contains(u)) cands.add(u);
            for (String url : cands) {
                String name = Core.decodePath(url.substring(url.lastIndexOf('/') + 1));
                if (name.length() > 40) name = name.substring(0, 40) + "…";
                try {
                    HttpURLConnection c = conn(url, "GET", auth);
                    int code = c.getResponseCode();
                    diag.append("；").append(name).append("→").append(code);
                    if (code != 200) continue;
                    Core.Item one = new Core.Item();
                    Core.applyNfo(one, readAll(c.getInputStream(), 500_000));
                    tmp.nfoChecked = true;
                    if (tmp.title.isEmpty()) tmp.title = one.title;
                    if (tmp.year.isEmpty()) tmp.year = one.year;
                    if (tmp.actors.isEmpty()) tmp.actors = one.actors;
                    if (tmp.genres.isEmpty()) tmp.genres = one.genres;
                    if (tmp.rating.isEmpty()) tmp.rating = one.rating;
                    if (tmp.runtime.isEmpty()) tmp.runtime = one.runtime;
                    if (!one.plot.isEmpty() && tmp.plot.isEmpty()) {
                        tmp.plot = one.plot; hitUrl = url;
                    }
                    if (!tmp.plot.isEmpty() && !tmp.actors.isEmpty()) break;
                    if (one.plot.isEmpty()) diag.append(" 没读到简介");
                } catch (Exception e) {
                    diag.append("；").append(name).append("→异常（")
                            .append(e.getClass().getSimpleName()).append("）");
                }
            }
            if (cands.isEmpty()) diag.append("；没有可试的 nfo");
            if (tmp.plot.isEmpty()) {
                java.util.regex.Matcher cm = java.util.regex.Pattern
                        .compile("→(401|403|404|429|503)").matcher(diag.toString());
                if (cm.find()) diag.append("\n提示：")
                        .append(Core.errorHint(Integer.parseInt(cm.group(1))));
                else if (diag.toString().contains("异常"))
                    diag.append("\n提示：").append(Core.netHint("timeout"));
            }
            String hit = hitUrl, diagText = diag.toString();
            ui.post(() -> {
                if (it.plot.isEmpty() && !tmp.plot.isEmpty()) it.plot = tmp.plot;
                if (it.actors.isEmpty()) it.actors = tmp.actors;
                if (it.genres.isEmpty()) it.genres = tmp.genres;
                if (it.rating.isEmpty()) it.rating = tmp.rating;
                if (it.runtime.isEmpty()) it.runtime = tmp.runtime;
                if (tmp.nfoChecked) it.nfoChecked = true;
                if (it.title.isEmpty() && !tmp.title.isEmpty()) it.title = tmp.title;
                if (it.year.isEmpty() && !tmp.year.isEmpty()) it.year = tmp.year;
                if (hit != null) it.nfoUrl = hit;
                if (!demoMode) saveIndex();
                if (it.videoUrl.equals(plotFold.tv.getTag())) {
                    plotFold.setText(it.plot.isEmpty() ? "暂无简介" : it.plot);
                    diagTv.setText(diagText);
                    diagTv.setVisibility(it.plot.isEmpty() ? View.VISIBLE : View.GONE);
                    titleTv.setText(it.title);
                    String suf = metaTv.getTag() instanceof String
                            ? (String) metaTv.getTag() : "";
                    String bm = metaText(it);
                    metaTv.setText(bm + (suf.isEmpty() ? ""
                            : (bm.isEmpty() ? "" : " · ") + suf));
                    metaTv.setVisibility(metaTv.getText().length() == 0
                            ? View.GONE : View.VISIBLE);
                    if (chipsBox != null) fillDetailChips(it, chipsBox);
                }
            });
        });
    }
    String fmtTime(long ms) {
        long s = ms / 1000;
        return String.format("%d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60);
    }
    // Pressed-state only background: visually slim, touch area stays >=40dp.
    android.graphics.drawable.StateListDrawable pressBg(int radiusDp) {
        android.graphics.drawable.StateListDrawable st =
                new android.graphics.drawable.StateListDrawable();
        st.addState(new int[]{android.R.attr.state_focused}, focusBg(0x334DA3FF, radiusDp));
        st.addState(new int[]{android.R.attr.state_pressed}, roundBg(0x40FFFFFF, radiusDp));
        st.addState(new int[]{}, roundBg(0x00000000, radiusDp));
        return st;
    }
    // Player buttons are plain text/icons: NO capsule background at all
    // (transparent normally, faint white only while pressed). Default
    // Button min-width/insets are zeroed so they cannot balloon.
    Button ctrlBtn(String label) {
        Button b = new Button(this);
        b.setText(label); b.setTextSize(T_BTN); b.setTextColor(btnTextColors(Color.WHITE));
        b.setBackground(pressBg(R_PILL)); b.setAllCaps(false);
        b.setMinWidth(0); b.setMinimumWidth(0); b.setMinHeight(0); b.setMinimumHeight(0);
        b.setIncludeFontPadding(false);
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        b.setPadding(dp(6), 0, dp(6), 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(36));
        lp.setMargins(0, 0, 0, 0); b.setLayoutParams(lp);
        return b;
    }
    GradientDrawable fadeBg(boolean top) {
        GradientDrawable g = new GradientDrawable(
                top ? GradientDrawable.Orientation.TOP_BOTTOM
                    : GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0xA6000000, 0x00000000});
        return g;
    }
    // ---- Loading overlay: spinner + waited seconds + buffer % + timeout retry ----
    void startLoading() {
        loadStartedAt = System.currentTimeMillis(); bufferPct = -1; bufferingNow = false;
        if (loadingBox != null) loadingBox.setVisibility(View.GONE);
        if (loadTv != null) loadTv.setVisibility(View.GONE);
        if (loadSpin != null) loadSpin.setVisibility(View.VISIBLE);
        if (retryBtn != null) retryBtn.setVisibility(View.GONE);
        if (externalBtn != null) externalBtn.setVisibility(View.GONE);
        updateLoadingText();
        syncDisc();
        ui.removeCallbacksAndMessages("loading");
        ui.postDelayed(loadTick, "loading", 500);
    }
    void stopLoading() {
        ui.removeCallbacksAndMessages("loading");
        if (loadingBox != null) loadingBox.setVisibility(View.GONE);
        bufferingNow = false;
    }
    final Runnable loadTick = new Runnable() {
        public void run() {
            ui.removeCallbacksAndMessages("loading"); // singleton, no stacking
            if (!inPlayer || loadTv == null) return;
            updateLoadingText();
            ui.postDelayed(this, "loading", 500);
        }
    };
    void updateLoadingText() {
        if (loadTv == null) return;
        long waited = Math.max(0, (System.currentTimeMillis() - loadStartedAt) / 1000);
        if (!playerReady && waited >= 15) {
            // Prepare watchdog fires at 15s and auto-switches line;
            // this text only covers the brief gap / resolve phase.
            if (loadingBox != null) loadingBox.setVisibility(View.VISIBLE);
            loadTv.setVisibility(View.VISIBLE);
            loadTv.setText("等了 " + waited + " 秒还没开始播\n"
                    + "这条线路可能播不了，正在自动换下一条；\n"
                    + "没有其他线路会退回详情。");
            if (retryBtn != null) retryBtn.setVisibility(View.GONE);
            if (externalBtn != null) externalBtn.setVisibility(View.GONE);
        } else if (bufferingNow && playerReady) {
            if (loadingBox != null) loadingBox.setVisibility(View.VISIBLE);
            loadTv.setVisibility(View.VISIBLE);
            loadTv.setText("缓冲中…" + (bufferPct >= 0 ? " " + bufferPct + "%" : ""));
        } else {
            // No waiting text over the disc (reference layout);
            // diagnosis appears only on timeout / failure above.
            loadTv.setVisibility(View.GONE);
            if (loadingBox != null) loadingBox.setVisibility(View.GONE);
        }
    }
    // Auto-hide is allowed ONLY while genuinely playing: paused,
    // buffering (isPlaying() stays true through a stall), loading,
    // seeking, volume-dragging or a side panel open all keep the
    // layer resident so 返回/横屏/进度 stay reachable.
    boolean canAutoHideControls() {
        if (!inPlayer || seeking || volSeeking || bufferingNow) return false;
        if (panelView != null && panelView.getVisibility() == View.VISIBLE)
            return false;
        if (!playbackStarted) return false;
        if (loadTv != null && loadTv.getVisibility() == View.VISIBLE)
            return false;
        try {
            return player != null && playerReady && player.isPlaying();
        } catch (Exception e) { return false; }
    }
    void applyControlsVisibility() {
        controlsVisible = ctrl.visible;
        if (controls != null)
            controls.setVisibility(ctrl.visible ? View.VISIBLE : View.GONE);
        if (!ctrl.visible && panelView != null) {
            ui.removeCallbacksAndMessages("panel");
            panelView.setVisibility(View.GONE);
            panelTitle = "";
        }
    }
    void setControlsVisible(boolean show) {
        if (show && controlsLocked) return; // lock button unlocks first
        long now = System.currentTimeMillis();
        if (show) ctrl.show(now, canAutoHideControls());
        else ctrl.hide(canAutoHideControls());
        applyControlsVisibility();
        refreshControlsTimer();
    }
    void scheduleHideControls() { refreshControlsTimer(); }
    // Single timer driven by the machine's absolute deadline: state
    // flips (buffering ends, play resumes) re-arm from that moment
    // instead of hiding on a stale schedule.
    void refreshControlsTimer() {
        ui.removeCallbacksAndMessages("controls");
        if (!inPlayer || controls == null) return;
        long now = System.currentTimeMillis();
        if (ctrl.tick(now, canAutoHideControls())) {
            applyControlsVisibility();
            return;
        }
        long delay = ctrl.hideDelayMs(now);
        if (delay >= 0)
            ui.postDelayed(this::refreshControlsTimer, "controls",
                    Math.max(50, delay));
    }
    void updateProgress() {
        if (seekBar == null || timeTv == null) return;
        long cur = 0, dur = 0;
        try {
            if (player != null && playerReady) { cur = player.getCurrentPosition(); dur = player.getDuration(); }
        } catch (Exception ignored) {}
        if (dur < 0) dur = 0;
        if (!seeking) seekBar.setProgress(dur > 0 ? (int) (cur * 1000 / dur) : 0);
        timeTv.setText(Core.clockLabel(cur));
        if (durTimeTv != null) durTimeTv.setText(Core.clockLabel(dur));
        try {
            if (player != null && playerReady && dur > 0) {
                int bufPct = bufferPct;
                seekBar.setSecondaryProgress(Math.max(0, Math.min(1000, bufPct * 10)));
                if (cacheTv != null) {
                    long ahead = Math.max(0, dur * bufPct / 100 - cur);
                    cacheTv.setText(ahead > 1000
                            ? "已缓存 " + Core.clockLabel(ahead) : "");
                }
            }
        } catch (Exception ignored) {}
    }
    void updatePlayUi() {
        boolean playingNow = false;
        try { playingNow = player != null && playerReady && player.isPlaying(); } catch (Exception ignored) {}
        if (playBtn != null) playBtn.setText(playingNow ? "❚❚" : "▶");
        if (fillBtn != null) fillBtn.setText(fillMode ? "适应" : "铺满");
        if (speedBtn != null) speedBtn.setText("倍速 " + Core.speedLabel(speedIdx));
        if (fillTopBtn != null) fillTopBtn.setText("⛶");
        syncVolume(); syncNext(); syncDisc();
        updateProgress();
    }
    void applySpeed() {
        if (player == null || !playerReady) return;
        try {
            float v = longPressSpeed ? 2f : Core.SPEEDS[speedIdx];
            player.setPlaybackParams(player.getPlaybackParams().setSpeed(v));
        } catch (Exception ignored) {}
    }
    void togglePlay() {
        if (player == null || !playerReady) return;
        try {
            if (player.isPlaying()) { player.pause(); savePos(); }
            else player.start();
        } catch (Exception ignored) {}
        updatePlayUi();
        setControlsVisible(true);
    }
    // Jump by deltaMs from fromMs (<0 = current position); persists progress.
    void seekBy(long fromMs, long deltaMs, TextView hint) {
        if (player == null || !playerReady) { showHint(hint); return; }
        try {
            long dur = player.getDuration();
            long from = fromMs >= 0 ? fromMs : player.getCurrentPosition();
            long target = Core.clampSeek(from, deltaMs, dur);
            player.seekTo((int) target);
            if (playing != null && !playing.demo && target > 0)
                prefs.edit().putLong("pos_" + md5(playing.videoUrl), target)
                        .putLong("time_" + md5(playing.videoUrl), System.currentTimeMillis())
                        .apply();
            long secs = deltaMs / 1000;
            hint.setText((secs >= 0 ? "» +" : "« ") + secs + " 秒\n"
                    + fmtTime(target) + (dur > 0 ? " / " + fmtTime(dur) : ""));
        } catch (Exception ignored) {}
        showHint(hint);
        updateProgress();
    }

    Button iconBtn(String label) {
        Button b = ctrlBtn(label);
        b.setTextSize(17);
        b.setBackground(pressBg(R_PILL));
        b.setPadding(0, 0, 0, 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(36), dp(36));
        lp.setMargins(0, 0, 0, 0); b.setLayoutParams(lp);
        return b;
    }
    // Small round seek thumb so bars look fine, not chunky.
    GradientDrawable thumbDot(int dpSize) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL); g.setColor(Color.WHITE);
        g.setSize(dp(dpSize), dp(dpSize));
        return g;
    }
    String fmtSize(long n) {
        if (n <= 0) return "";
        if (n >= 1_000_000_000L) return String.format(java.util.Locale.US, "%.2fGB", n / 1e9);
        if (n >= 1_000_000L) return String.format(java.util.Locale.US, "%.1fMB", n / 1e6);
        if (n >= 1000L) return String.format(java.util.Locale.US, "%.1fKB", n / 1e3);
        return n + "B";
    }
    String folderOf(Core.Item it) {
        String u = it.videoUrl == null ? "" : it.videoUrl;
        int i = u.lastIndexOf('/');
        return i > 0 ? u.substring(0, i) : u;
    }
    // 选集/下一集的同组条目：先同文件夹，只有一条时退到同分类，按文件名排序。
    java.util.List<Core.Item> siblingsOf(Core.Item it) {
        // Series: distinct episodes in season/episode order (next = next ep).
        List<Core.Item> grp = groupOf(it);
        if (isSeriesGroup(grp)) {
            List<Core.Item> eps = distinctEpisodes(grp);
            // Keep the actually-playing file in the list even if it is not
            // the preferred representative of its episode.
            boolean present = false;
            for (Core.Item x : eps) if (x.videoUrl.equals(it.videoUrl)) present = true;
            if (!present) {
                int[] e = Core.episodeOfAny(it);
                for (int i = 0; i < eps.size(); i++) {
                    int[] x = Core.episodeOfAny(eps.get(i));
                    if (x != null && e != null && x[0] == e[0] && x[1] == e[1]) eps.set(i, it);
                }
            }
            return eps;
        }
        java.util.Set<String> disabled = disabledSrcIds();
        java.util.List<Core.Item> same = new ArrayList<>(), cat = new ArrayList<>();
        for (Core.Item x : items) {
            if (!visibleItem(x, disabled) && x != it) continue;
            if (folderOf(x).equals(folderOf(it))) same.add(x);
            if (x.category.equals(it.category)) cat.add(x);
        }
        java.util.List<Core.Item> out = same.size() > 1 ? same : cat;
        if (!out.contains(it)) out.add(it);
        Collections.sort(out, (a, b) -> a.fileName.compareToIgnoreCase(b.fileName));
        return out;
    }
    Core.Item nextItem(Core.Item it) {
        java.util.List<Core.Item> sib = siblingsOf(it);
        int i = sib.indexOf(it);
        return i >= 0 && i + 1 < sib.size() ? sib.get(i + 1) : null;
    }
    void syncNext() {
        if (nextBtn == null || playing == null) return;
        boolean has = nextItem(playing) != null;
        nextBtn.setEnabled(has);
        nextBtn.setAlpha(has ? 1f : 0.35f);
    }
    // 线路候选：其他片源里的同名文件（或同标题）条目。
    java.util.List<Core.Item> lineCandidates(Core.Item it) {
        // Lines = other files of the same movie, or same episode of a series
        // (never other episodes), from the resolved display group so that
        // unrecognised duplicates count too. Same-file-name fallback kept.
        java.util.List<Core.Item> out = new ArrayList<>();
        int[] ep = Core.episodeOfAny(it);
        boolean series = isSeriesGroup(groupOf(it));
        for (Core.Item x : groupOf(it)) {
            if (x.videoUrl.equals(it.videoUrl)) continue;
            if (series && ep != null) {
                int[] xe = Core.episodeOfAny(x);
                if (xe == null || xe[0] != ep[0] || xe[1] != ep[1]) continue;
            }
            out.add(x);
        }
        for (Core.Item x : items) {
            if (x.videoUrl.equals(it.videoUrl) || out.contains(x)) continue;
            if (!it.fileName.isEmpty() && x.fileName.equalsIgnoreCase(it.fileName)
                    && (!x.srcId.equals(it.srcId) || !x.srcName.equals(it.srcName)))
                out.add(x);
        }
        return out;
    }
    void switchTo(Core.Item target, long resumeMs) {
        if (Core.isIso(target.fileName)) { showIsoDialog(target, resumeMs); return; }
        savePos();
        releasePlayer();
        wasPlaying = false;
        showPlayer(target, resumeMs);
    }
    boolean panelOpen() {
        return panelView != null && panelView.getVisibility() == View.VISIBLE;
    }
    /** Close side panel (选集/线路/更多) and let controls auto-hide
     *  again: an open panel keeps the layer resident, so a panel
     *  that never closes also pins the controls forever (v0.7.13). */
    void hidePanel() {
        ui.removeCallbacksAndMessages("panel");
        if (panelView != null) panelView.setVisibility(View.GONE);
        panelTitle = "";
        refreshControlsTimer();
    }
    void armPanelTimer() {
        ui.removeCallbacksAndMessages("panel");
        ui.postDelayed(() -> { if (panelOpen()) hidePanel(); },
                "panel", 3000); // 3s idle: auto-collapse
    }
    void showPanel(String title, java.util.List<String> labels,
                   java.util.List<Runnable> actions) {
        if (panelView == null || panelBox == null) return;
        // Tapping 线路/选集/更多 again toggles its panel closed.
        if (panelOpen() && title.equals(panelTitle)) { hidePanel(); return; }
        panelTitle = title;
        panelBox.removeAllViews();
        TextView t = tv(title, T_SECTION, Color.WHITE);
        t.getPaint().setFakeBoldText(true);
        t.setMaxLines(1);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setPadding(dp(6), dp(4), dp(6), dp(10));
        panelBox.addView(t);
        for (int i = 0; i < labels.size(); i++) {
            Button b = btn(labels.get(i));
            b.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
            final int idx = i;
            b.setOnClickListener(v -> {
                hidePanel(); // selecting a line/episode closes panel
                actions.get(idx).run();
            });
            b.setPadding(dp(12), dp(4), dp(12), dp(4));
            panelBox.addView(b, new LinearLayout.LayoutParams(-1, dp(BTN_H)));
        }
        panelView.setVisibility(View.VISIBLE);
        // Interacting with the panel (scroll/tap) resets idle timer.
        panelView.setOnTouchListener((v, ev) -> { armPanelTimer(); return false; });
        armPanelTimer();
        setControlsVisible(true);
        if (isTv()) panelBox.post(() -> {
            tvify(panelBox);
            View f = firstFocusable(panelBox);
            if (f != null) f.requestFocus();
        });
    }
    void updateStatusBar() {
        lastStatusAt = System.currentTimeMillis();
        if (clockTv != null)
            clockTv.setText(new java.text.SimpleDateFormat("HH:mm",
                    java.util.Locale.CHINA).format(new java.util.Date()));
        if (netTv != null) {
            long rx = TrafficStats.getTotalRxBytes();
            long now = System.currentTimeMillis();
            String txt = "↓ 0 KB/s";
            if (rx >= 0 && lastRxBytes >= 0 && now > lastRxAt) {
                double kbps = (rx - lastRxBytes) * 1000.0 / (now - lastRxAt) / 1024.0;
                txt = kbps >= 1024
                        ? String.format(java.util.Locale.US, "↓ %.1f MB/s", kbps / 1024)
                        : String.format(java.util.Locale.US, "↓ %.0f KB/s", kbps);
            }
            lastRxBytes = rx; lastRxAt = now;
            netTv.setText(txt);
        }
        if (battTv != null) {
            try {
                Intent bi = registerReceiver(null,
                        new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                int level = bi == null ? -1 : bi.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = bi == null ? -1 : bi.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                battTv.setText(level >= 0 && scale > 0
                        ? (level * 100 / scale) + "%" : "--%");
            } catch (Exception ignored) { battTv.setText("--%"); }
        }
    }
    /** v0.7.24: enter player never muted by default; restore last
     *  non-zero volume saved across sessions. */
    void restoreVolume() {
        if (audioMgr == null)
            audioMgr = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (audioMgr == null) return;
        try {
            int max = audioMgr.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            int cur = audioMgr.getStreamVolume(AudioManager.STREAM_MUSIC);
            int want = Core.restoredVolume(cur,
                    prefs.getInt("lastVol", 0), max);
            if (want != cur)
                audioMgr.setStreamVolume(AudioManager.STREAM_MUSIC, want, 0);
            if (want > 0) { prevVol = want;
                prefs.edit().putInt("lastVol", want).apply(); }
        } catch (Exception ignored) {}
    }
    void rememberVolume() {
        if (audioMgr == null) return;
        try {
            int cur = audioMgr.getStreamVolume(AudioManager.STREAM_MUSIC);
            if (cur > 0) { prevVol = cur;
                prefs.edit().putInt("lastVol", cur).apply(); }
        } catch (Exception ignored) {}
    }
    String decoderNameFor(String mime) {
        if (mime == null || mime.isEmpty()) return "";
        try {
            MediaCodecList list = new MediaCodecList(
                    MediaCodecList.REGULAR_CODECS);
            for (MediaCodecInfo info : list.getCodecInfos()) {
                if (info.isEncoder()) continue;
                for (String t : info.getSupportedTypes())
                    if (t.equalsIgnoreCase(mime)) return info.getName();
            }
        } catch (Throwable ignored) {}
        return "无可用解码器";
    }
    /** Collect track diag + prefer plainer tracks (avc/AAC, <=1080)
     *  when the stream offers a choice. */
    String collectDiag(MediaPlayer mp) {
        String vCodec = "", aCodec = "", vMime = "";
        int vw = 0, vh = 0;
        try {
            MediaPlayer.TrackInfo[] tracks = mp.getTrackInfo();
            int bestV = -1, bestVS = Integer.MIN_VALUE;
            int bestA = -1, bestAS = Integer.MIN_VALUE, vCount = 0, aCount = 0;
            for (int i = 0; i < tracks.length; i++) {
                MediaFormat f = tracks[i].getFormat();
                String mime = f == null ? "" : f.getString(MediaFormat.KEY_MIME);
                int w = 0, h = 0, prof = -1, ct = -1;
                try { w = f.getInteger(MediaFormat.KEY_WIDTH); } catch (Exception ignored) {}
                try { h = f.getInteger(MediaFormat.KEY_HEIGHT); } catch (Exception ignored) {}
                try { prof = f.getInteger(MediaFormat.KEY_PROFILE); } catch (Exception ignored) {}
                try { ct = f.getInteger(MediaFormat.KEY_COLOR_TRANSFER); } catch (Exception ignored) {}
                if (tracks[i].getTrackType() == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_VIDEO) {
                    vCount++;
                    int sc = Core.trackScore(mime, w, h);
                    if (sc > bestVS) { bestVS = sc; bestV = i;
                        vMime = mime == null ? "" : mime;
                        vCodec = Core.codecLabel(mime, prof, ct);
                        vw = w; vh = h; }
                } else if (tracks[i].getTrackType() == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO) {
                    aCount++;
                    int sc = Core.trackScore(mime, 0, 0);
                    if (sc > bestAS) { bestAS = sc; bestA = i;
                        aCodec = Core.codecLabel(mime, prof, ct); }
                }
            }
            if (vCount > 1 && bestV >= 0)
                try { mp.selectTrack(bestV); } catch (Exception ignored) {}
            if (aCount > 1 && bestA >= 0)
                try { mp.selectTrack(bestA); } catch (Exception ignored) {}
        } catch (Throwable ignored) {}
        if (vw <= 0) { try { vw = mp.getVideoWidth(); vh = mp.getVideoHeight(); }
            catch (Exception ignored) {} }
        int sw = surfaceView == null ? 0 : surfaceView.getWidth();
        int sh = surfaceView == null ? 0 : surfaceView.getHeight();
        lastDiag = Core.diagLine(vCodec, vw, vh, decoderNameFor(vMime),
                aCodec, sw, sh, firstFrameSeen);
        String res = Core.resolutionBadge(vw, vh);
        String ext2 = playing == null ? ""
                : Core.ext(playing.fileName).toUpperCase(java.util.Locale.ROOT);
        lastCodecBadge = (res.isEmpty() ? "" : res + "  ")
                + (vCodec.isEmpty() ? "" : vCodec + "  ") + ext2;
        if (codecTv != null) {
            codecTv.setText(lastCodecBadge.trim());
            codecTv.setVisibility(lastCodecBadge.trim().isEmpty()
                    ? View.GONE : View.VISIBLE);
        }
        updateDiagTv();
        return lastDiag;
    }
    void updateDiagTv() {
        if (diagTv == null) return;
        boolean on = prefs.getBoolean("playDiagOn", false);
        diagTv.setText(lastDiag);
        diagTv.setVisibility(on && !lastDiag.isEmpty()
                ? View.VISIBLE : View.GONE);
    }
    void syncVolume() {
        if (audioMgr == null) return;
        try {
            int max = audioMgr.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            int cur = audioMgr.getStreamVolume(AudioManager.STREAM_MUSIC);
            int pct = max > 0 ? cur * 100 / max : 0;
            if (volBar != null && !volSeeking) volBar.setProgress(pct);
            if (volPctTv != null) volPctTv.setText(pct + "%");
            if (volBtn != null) volBtn.setText(cur == 0 ? "静音" : "音量"); volBtn.setTextSize(T_SMALL);
        } catch (Exception ignored) {}
    }
    // Centre line (px from top) for the waiting disc / loading card:
    // middle of the area between the title block and the bottom
    // controls, nudged a little below centre so it doesn't hug the
    // subtitle. Portrait reserves room for the card below the disc.
    int discCenterY() {
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        boolean portrait = getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_PORTRAIT;
        int top = dp(portrait ? 104 : 92);          // below title block
        int bottom = dm.heightPixels - dp(portrait ? 306 : 104);
        if (bottom < top + discSizePx()) bottom = top + discSizePx();
        return (top + bottom) / 2 + dp(portrait ? 14 : 10);
    }
    // Loading card: wide enough for the full status line, placed clear
    // of the disc (right of it in landscape, below it in portrait).
    // Loading card: truly centred (Gravity.CENTER, no margins) in both
    // orientations; the disc lives inside the card above the text, so
    // nothing overlaps and nothing drifts right in landscape.
    // Loading overlay (disc + waiting text, transparent, no card
    // background): left side and low (centre ~60% of screen height,
    // per user), same in both orientations. Height is ~120dp
    // (76 disc + one text line + padding); top margin centres that
    // at 60% and is clamped so it never runs off the bottom in
    // landscape (v0.7.5 tall strip / truncated text).
    FrameLayout.LayoutParams loadingLayoutParams() {
        // Diagnosis text/buttons: bottom-left, clear of the disc.
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                -2, -2, Gravity.BOTTOM | Gravity.START);
        lp.setMargins(dp(20), 0, dp(20), dp(120));
        return lp;
    }
    // Error card: centred, clear of disc/controls, buttons tappable.
    FrameLayout.LayoutParams errorLayoutParams() {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                -2, -2, Gravity.CENTER);
        lp.setMargins(dp(24), dp(24), dp(24), dp(24));
        return lp;
    }
    int discSizePx() {
        // Reference layout: big disc on the left, ~55% of screen
        // height in landscape; portrait ~62% of width.
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        boolean portrait = getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_PORTRAIT;
        int px = portrait ? dm.widthPixels * 62 / 100
                : Math.min(dm.heightPixels * 55 / 100, dm.widthPixels * 42 / 100);
        return Math.max(dp(160), px);
    }
    // discCol is a direct child of the player root FrameLayout, so
    // its params must be FrameLayout.LayoutParams (parent type must
    // match -- the v0.7.4 ClassCastException lesson).
    FrameLayout.LayoutParams discLayoutParams() {
        int discPx = discSizePx();
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        boolean portrait = getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_PORTRAIT;
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                discPx, discPx, Gravity.TOP | Gravity.START);
        lp.leftMargin = portrait ? (dm.widthPixels - discPx) / 2
                : Math.max(dp(16), dm.widthPixels * 4 / 100);
        lp.topMargin = Math.max(dp(72),
                dm.heightPixels * (portrait ? 30 : 55) / 100 - discPx / 2);
        return lp;
    }
    void resizeDiscChildren() {
        int discPx = discSizePx();
        if (discWrap != null) discWrap.setLayoutParams(
                new FrameLayout.LayoutParams(discPx, discPx));
        if (discIv != null) discIv.setLayoutParams(
                new FrameLayout.LayoutParams(discPx, discPx));
        if (discGloss != null) discGloss.setLayoutParams(
                new FrameLayout.LayoutParams(discPx, discPx));
        if (discHole != null) {
            int holePx = Math.max(dp(36), discPx / 5);
            discHole.setLayoutParams(new FrameLayout.LayoutParams(
                    holePx, holePx, Gravity.CENTER));
        }
    }
    Bitmap plainDisc() {
        Bitmap b = Bitmap.createBitmap(720, 720, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFF161D27); cv.drawCircle(360, 360, 360, p);
        p.setStyle(Paint.Style.STROKE);
        for (int r = 340; r >= 90; r -= 26) {
            p.setColor(r % 52 == 0 ? 0xFF2C3A4C : 0xFF212B38);
            p.setStrokeWidth(4); cv.drawCircle(360, 360, r, p);
        }
        return b;
    }
    // 碟片：只在开始播放前的等待/加载阶段出现旋转，开始播放即消失且不再回来。
    void syncDisc() {
        if (discCol == null || discWrap == null) return;
        // Disc only while waiting for first playback; once started it
        // never comes back (pause/buffering show controls/small spinner).
        boolean playingNow = playbackStarted || playErrorShown;
        boolean portrait = getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_PORTRAIT;
        if (portrait != discPortrait) {
            discPortrait = portrait;
            discCol.setLayoutParams(discLayoutParams());
            resizeDiscChildren();
            if (loadingBox != null) loadingBox.setLayoutParams(loadingLayoutParams());
        }
        if (playingNow) {
            if (discAnim != null) discAnim.cancel();
            // Synchronous removal, NO alpha fade: a fading hardware
            // layer overlapping the TextureView blacked out the
            // picture on device (progress ran, screen stayed black).
            // GONE views neither draw nor occlude.
            discCol.animate().cancel();
            discCol.setAlpha(0f);
            discCol.setVisibility(View.GONE);
        } else {
            discCol.animate().cancel();
            discCol.setAlpha(1f);
            discCol.setVisibility(View.VISIBLE);
            if (discAnim == null) {
                discAnim = ObjectAnimator.ofFloat(discWrap, "rotation", 0f, 360f);
                discAnim.setDuration(14_000);
                discAnim.setRepeatCount(ValueAnimator.INFINITE);
                discAnim.setInterpolator(new LinearInterpolator());
            }
            if (!discAnim.isRunning()) {
                // resume from current angle instead of snapping back
                float cur = discWrap.getRotation() % 360f;
                discAnim.setFloatValues(cur, cur + 360f);
                discAnim.start();
            }
        }
    }
    // Portrait bottom row: tighter buttons, right margin, no tip line,
    // so 倍速 doesn't hug the right edge / get clipped.
    void applyPlayerRow(boolean portrait) {
        if (volBar != null) volBar.setLayoutParams(
                new LinearLayout.LayoutParams(dp(portrait ? 36 : 72), dp(28)));
        if (fillBtn != null) fillBtn.setVisibility(portrait ? View.GONE : View.VISIBLE);
        if (volBtn != null) volBtn.setVisibility(portrait ? View.GONE : View.VISIBLE);
        if (tipTv != null) tipTv.setVisibility(portrait ? View.GONE : View.VISIBLE);
        if (bottomBox != null) bottomBox.setPadding(
                dp(12), dp(16), dp(portrait ? 18 : 12), dp(8));
        for (Button b : new Button[]{epBtn, lineBtn, speedBtn}) {
            if (b == null) continue;
            b.setTextSize(portrait ? T_SMALL : T_BTN);
            b.setPadding(dp(portrait ? 4 : 6), 0, dp(portrait ? 4 : 6), 0);
        }
        if (subtitleTv != null) {
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2,
                    Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            lp.setMargins(dp(24), 0, dp(24), dp(portrait ? 96 : 108));
            subtitleTv.setLayoutParams(lp);
        }
    }
    void updateSubtitle() {
        if (subtitleTv == null) return;
        if (!subtitleOn || cues.isEmpty() || !playerReady) {
            if (subtitleTv.getVisibility() == View.VISIBLE)
                subtitleTv.setVisibility(View.GONE);
            return;
        }
        String text = Core.cueTextAt(cues, safePos());
        if (text.isEmpty()) subtitleTv.setVisibility(View.GONE);
        else {
            if (!text.equals(subtitleTv.getText().toString())) subtitleTv.setText(text);
            subtitleTv.setVisibility(View.VISIBLE);
        }
    }
    void checkSleep() {
        if (sleepAtMs <= 0 || System.currentTimeMillis() < sleepAtMs) return;
        sleepAtMs = 0;
        try {
            if (player != null && playerReady && player.isPlaying()) {
                player.pause(); savePos();
            }
        } catch (Exception ignored) {}
        toast("睡眠定时到了，已暂停");
        updatePlayUi();
        setControlsVisible(true);
    }
    // External subtitle: recorded at scan time, else probe same-name files
    // (old library). Downloaded with the source auth header and parsed
    // here (srt + ass) — MediaPlayer's addTimedTextSource can't carry
    // the WebDAV Authorization header.
    void loadSubtitles(Core.Item it) {
        cues = new ArrayList<>();
        subtitleState = "";
        if (it.demo) return;
        pool.execute(() -> {
            List<String[]> cand = new ArrayList<>(); // url, name
            if (!it.subtitleUrl.isEmpty())
                cand.add(new String[]{it.subtitleUrl, it.subtitleName});
            int slash = it.videoUrl.lastIndexOf('/');
            if (slash > 0 && cand.isEmpty()) {
                String dir = it.videoUrl.substring(0, slash + 1);
                String base = Core.baseName(it.fileName);
                for (String suf : new String[]{".srt", ".zh.srt", ".chs.srt",
                        ".chi.srt", ".cn.srt", ".ass", ".zh.ass"})
                    cand.add(new String[]{dir + Core.encodeSegment(base + suf), base + suf});
            }
            for (String[] c : cand) {
                try {
                    HttpURLConnection conn = conn(c[0], "GET", authFor(it));
                    if (conn.getResponseCode() != 200) continue;
                    byte[] data = readBytes(conn.getInputStream(), 3_000_000);
                    String text = new String(data, StandardCharsets.UTF_8);
                    if (text.indexOf('\uFFFD') >= 0) {
                        try { text = new String(data, "GB18030"); }
                        catch (Exception ignored) {}
                    }
                    List<Core.Cue> parsed = Core.parseSubtitles(text, c[1]);
                    if (parsed.isEmpty()) continue;
                    ui.post(() -> {
                        if (playing != it) return;
                        cues = parsed;
                        subtitleState = c[1];
                        if (it.subtitleUrl.isEmpty()) {
                            it.subtitleUrl = c[0]; it.subtitleName = c[1];
                            if (!demoMode) saveIndex();
                        }
                        updateSubtitle();
                    });
                    return;
                } catch (Exception ignored) {}
            }
        });
    }
    String mimeFor(Core.Item it) {
        switch (Core.ext(it.fileName)) {
            case "iso": return "application/x-iso9660-image";
            case "img": return "application/octet-stream";
            case "mp4": case "m4v": return "video/mp4";
            case "mkv": return "video/x-matroska";
            case "avi": case "divx": return "video/x-msvideo";
            case "mov": return "video/quicktime";
            case "webm": return "video/webm";
            case "ts": case "m2ts": case "mts": return "video/mp2t";
            case "wmv": case "asf": return "video/x-ms-wmv";
            case "flv": case "f4v": return "video/x-flv";
            case "rm": case "rmvb": return "video/vnd.rn-realvideo";
            case "3gp": return "video/3gpp";
            case "mpg": case "mpeg": case "vob": return "video/mpeg";
            case "ogv": return "video/ogg";
            default: return "video/*";
        }
    }
    // Hand the stream to another player (MX / VLC / Kodi …). The URL itself
    // carries NO credentials; the WebDAV Authorization goes in the
    // "headers" extra (MX Player convention: String[] of "Name: value"),
    // which only the player the user picks receives. 127.0.0.1 CD2 URLs
    // are reachable from other apps on the same phone.
    void openExternal(Core.Item it, long resumeMs) {
        if (it == null || it.demo || it.videoUrl == null || it.videoUrl.isEmpty()) {
            toast("没有可打开的地址"); return;
        }
        savePos();
        try {
            if (player != null && playerReady && player.isPlaying()) player.pause();
        } catch (Exception ignored) {}
        clearNew(it);
        String auth = authFor(it);
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(Uri.parse(it.videoUrl), mimeFor(it));
        intent.putExtra("headers", new String[]{"Authorization: " + auth});
        intent.putExtra("title", it.title);
        if (resumeMs > 0) {
            intent.putExtra("position", (int) Math.min(resumeMs, Integer.MAX_VALUE));
            intent.putExtra("start_position", resumeMs);
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        // Some players only register video/* (not the ISO mime): fall back
        // so the chooser still lists MX/VLC/Kodi instead of coming up empty.
        try {
            if (getPackageManager().queryIntentActivities(intent, 0).isEmpty())
                intent.setDataAndType(Uri.parse(it.videoUrl), "video/*");
            if (getPackageManager().queryIntentActivities(intent, 0).isEmpty())
                intent.setDataAndType(Uri.parse(it.videoUrl), "*/*");
        } catch (Exception ignored) {}
        try {
            startActivity(Intent.createChooser(intent, "用其他播放器打开"));
        } catch (android.content.ActivityNotFoundException e) {
            AlertDialog dlg = new AlertDialog.Builder(this)
                    .setTitle("没找到能播的播放器")
                    .setMessage("手机里还没有能打开这个格式的播放器。\\n装一个支持 ISO/多格式的播放器（如 MX Player、VLC、Kodi）再点「用其他播放器打开」。")
                    .setPositiveButton("知道了", null)
                    .create();
            dlg.show();
            if (dlg.getWindow() != null)
                dlg.getWindow().setBackgroundDrawable(strokeBg(CARD, CARD_LINE, R_CARD));
            Button ok = dlg.getButton(AlertDialog.BUTTON_POSITIVE);
            if (ok != null) ok.setTextColor(ACC);
        }
    }
    void showIsoDialog(Core.Item it, long resumeMs) {
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("ISO 镜像用其他播放器播")
                .setMessage("这是 ISO/IMG 光盘镜像，本应用原生播放器播不了。\\n点「用其他播放器打开」选 MX Player / VLC / Kodi 等支持 ISO 的播放器；鉴权走请求头，不拼账号密码进链接。")
                .setPositiveButton("用其他播放器打开", (d, w) -> openExternal(it, resumeMs))
                .setNegativeButton("知道了", null)
                .create();
        dlg.show();
        if (dlg.getWindow() != null)
            dlg.getWindow().setBackgroundDrawable(strokeBg(CARD, CARD_LINE, R_CARD));
        Button ok = dlg.getButton(AlertDialog.BUTTON_POSITIVE);
        if (ok != null) ok.setTextColor(ACC);
    }
    // Manual play entry: a fresh auto-switch chain (every line may be
    // tried once from here). Auto-switch and online-direct entries go
    // through showPlayerKeep so the tried set survives the switch.
    void showPlayer(Core.Item it, long resumeMs) {
        downgradeTried = false; pendingDowngrade = false;
        autoTried.clear();
        autoChainActive = false;
        if (it != null && it.videoUrl != null) autoTried.add(it.videoUrl);
        if (it == null || it.srcId == null || !it.srcId.startsWith("online")) {
            curOnlineSite = null; curOnlineVod = null;
            curOnlineLine = ""; curOnlineEp = "";
        }
        showPlayerGuarded(it, resumeMs);
    }
    void showPlayerKeep(Core.Item it, long resumeMs) {
        if (it != null && it.videoUrl != null) autoTried.add(it.videoUrl);
        showPlayerGuarded(it, resumeMs);
    }
    void showPlayerGuarded(Core.Item it, long resumeMs) {
        if (it == null || it.videoUrl == null || it.videoUrl.isEmpty()) {
            showPlayError("点播放", new IllegalStateException("播放地址为空"));
            return;
        }
        try { showPlayerInner(it, resumeMs); }
        catch (Throwable t) {
            // Never exit the app on a play click: tear the half-built
            // player down and report on the page underneath.
            try { stopVideo(); } catch (Throwable ignored) {}
            inPlayer = false;
            try { exitFullscreen(); } catch (Throwable ignored) {}
            showPlayError("打开播放器", t);
        }
    }
    void showPlayerInner(Core.Item it, long resumeMs) {
        crumb("6 showPlayer 进入");
        if (Core.isIso(it.fileName)) { clearCrumbs(); showIsoDialog(it, resumeMs); return; }
        releaseDetailHero(); // free hero bitmap before decoder allocates
        clearNew(it);
        playing = it; inPlayer = true; fillMode = false;
        skipTempOff = false; outroTriggered = false; videoW = 0; videoH = 0; playResumeMs = resumeMs;
        orient.reset(System.currentTimeMillis()); rotateDeg = 0; rotateBtn = null; orientBtn = null;
        if (discAnim != null) { discAnim.cancel(); discAnim = null; }
        playbackStarted = false;
        subtitleOn = prefs.getBoolean("subtitleOn", true);
        cues = new ArrayList<>(); subtitleState = "";
        panelView = null; panelBox = null;
        lastOrientTapAt = 0; lastRotateTapAt = 0;
        applyOrient(true);
        startOrientListener();
        enterFullscreen();
        FrameLayout root = new FrameLayout(this); root.setBackgroundColor(Color.BLACK);
        // The gesture listener lives on the FULL-SCREEN root (set
        // below), not the TextureView: fitSurface shrinks the video
        // to its aspect box, so in portrait the black bars above/
        // below are root, not surface -- taps there used to fall
        // into a listener-less void and the controls never came
        // back. Buttons/seekbars/panel consume their own touches
        // first (children dispatch before root's listener), so
        // only empty areas reach the gesture handler.
        root.setClickable(true);
        root.setFocusable(false);
        ctrl.reset();
        surfaceView = new TextureView(this);
        surfaceView.setOpaque(true); // non-opaque TextureView can stay black
        root.addView(surfaceView, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        TextView hint = tv("", 15, Color.WHITE); playerHint = hint;
        hint.setGravity(Gravity.CENTER);
        hint.setLineSpacing(dp(3), 1.1f);
        hint.setBackground(roundBg(OVERLAY, R_CARD)); hint.setPadding(dp(18), dp(12), dp(18), dp(12));
        hint.setVisibility(View.GONE);
        root.addView(hint, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        TextView errTv = tv("", T_BODY, ERR_TXT);
        errTv.setGravity(Gravity.CENTER);
        errTv.setLineSpacing(dp(4), 1.15f);
        errTv.setBackground(roundBg(ERR_BG, R_CARD));
        errTv.setPadding(dp(CARD_PAD), dp(12), dp(CARD_PAD), dp(12));
        errTv.setVisibility(View.GONE);
        FrameLayout.LayoutParams elp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        elp.setMargins(dp(12), 0, dp(12), dp(120));
        root.addView(errTv, elp);
        LinearLayout loadBox = new LinearLayout(this);
        loadBox.setOrientation(LinearLayout.VERTICAL);
        loadBox.setGravity(Gravity.START);
        // No card background (user request): transparent, just the
        // disc + waiting text sitting left-low over the video.
        // diagnosis card background set below
        loadBox.setPadding(dp(4), dp(6), dp(4), dp(6));
        loadBox.setMinimumWidth(dp(232));
        loadBox.setBackground(roundBg(OVERLAY, R_CARD));
        loadSpin = new ProgressBar(this);
        loadSpin.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(ACC));
        // Spinner not added: disc + waiting text only (user request).
        // loadSpin object kept so visibility toggles elsewhere stay safe.
        loadSpin.setVisibility(View.GONE);
        loadTv = tv("", T_BODY, Color.WHITE);
        loadTv.setVisibility(View.GONE);
        loadTv.setShadowLayer(dp(4), 0, dp(1), 0xCC000000);
        loadTv.setGravity(Gravity.START);
        loadTv.setLineSpacing(dp(3), 1.1f);
        loadTv.setPadding(0, dp(8), 0, 0);
        // Wide enough for "正在加载…已等待 99 秒" on one full line,
        // never ellipsised; longer diagnostics wrap instead.
        loadTv.setMinWidth(dp(200));
        loadTv.setMaxWidth(dp(280));
        loadTv.setEllipsize(null);
        loadBox.addView(loadTv);
        LinearLayout loadBtnRow = new LinearLayout(this);
        loadBtnRow.setOrientation(LinearLayout.HORIZONTAL);
        loadBtnRow.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams lbrLp = new LinearLayout.LayoutParams(-2, -2);
        lbrLp.setMargins(0, dp(14), 0, 0); lbrLp.gravity = Gravity.CENTER_HORIZONTAL;
        loadBtnRow.setLayoutParams(lbrLp);
        retryBtn = ctrlBtn("⟳ 重试");
        retryBtn.setPadding(dp(20), dp(6), dp(20), dp(6));
        retryBtn.setBackground(stateBg(ACC_DARK, ACC, R_PILL));
        retryBtn.setVisibility(View.GONE);
        retryBtn.setLayoutParams(new LinearLayout.LayoutParams(-2, dp(38)));
        loadBtnRow.addView(retryBtn);
        externalBtn = ctrlBtn("用其他播放器打开");
        externalBtn.setPadding(dp(16), dp(6), dp(16), dp(6));
        externalBtn.setBackground(stateBg(CARD2, PRESS, R_PILL));
        externalBtn.setVisibility(View.GONE);
        LinearLayout.LayoutParams ebLp = new LinearLayout.LayoutParams(-2, dp(38));
        ebLp.setMargins(dp(8), 0, 0, 0);
        externalBtn.setLayoutParams(ebLp);
        externalBtn.setOnClickListener(v -> openExternal(it, safePos()));
        loadBtnRow.addView(externalBtn);
        loadBox.addView(loadBtnRow);
        loadingBox = loadBox;
        loadingBox.setVisibility(View.GONE);
        root.addView(loadBox, loadingLayoutParams());
        retryBtn.setOnClickListener(v -> {
            errTv.setVisibility(View.GONE);
            // Manual retry: fresh chain, lines may be tried again.
            autoTried.clear(); autoChainActive = false;
            autoTried.add(it.videoUrl);
            if (curOnlineSite != null && curOnlineVod != null)
                autoTried.add(onlineLineKey(curOnlineSite, curOnlineVod,
                        curOnlineLine, curOnlineEp));
            if (surfaceView != null && surfaceView.isAvailable())
                startPlayer(it, playerReady ? safePos() : playResumeMs,
                        surfaceFor(surfaceView.getSurfaceTexture()), hint, errTv);
        });

        // ---- Disc poster: big left circular record (reference
        // layout), poster cropped round + centre hole + gloss
        // rings, spins while waiting, no card, no waiting text ----
        discCol = new FrameLayout(this);
        discWrap = new FrameLayout(this);
        ImageView discImage = new ImageView(this);
        discIv = discImage;
        discImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
        discImage.setClipToOutline(true);
        discImage.setOutlineProvider(new ViewOutlineProvider() {
            public void getOutline(View view, Outline o) {
                o.setOval(0, 0, view.getWidth(), view.getHeight());
            }
        });
        int discPx = discSizePx();
        ((FrameLayout) discWrap).addView(discImage,
                new FrameLayout.LayoutParams(discPx, discPx));
        View gloss = new View(this) {
            protected void onDraw(Canvas cv) {
                super.onDraw(cv);
                int w = getWidth(), h = getHeight();
                if (w <= 0 || h <= 0) return;
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setStyle(Paint.Style.STROKE);
                float cx = w / 2f, cy = h / 2f, r = Math.min(w, h) / 2f;
                p.setColor(0x33FFFFFF); p.setStrokeWidth(Math.max(2f, r * 0.012f));
                cv.drawCircle(cx, cy, r * 0.985f, p);
                p.setColor(0x1FFFFFFF);
                cv.drawCircle(cx, cy, r * 0.72f, p);
                cv.drawCircle(cx, cy, r * 0.46f, p);
                // soft gloss sweep
                p.setStyle(Paint.Style.FILL);
                p.setColor(0x14FFFFFF);
                android.graphics.Path path = new android.graphics.Path();
                path.addCircle(cx, cy, r, android.graphics.Path.Direction.CW);
                cv.clipPath(path);
                cv.drawOval(cx - r * 1.15f, cy - r * 1.35f,
                        cx + r * 0.25f, cy - r * 0.05f, p);
            }
        };
        discGloss = gloss;
        ((FrameLayout) discWrap).addView(gloss,
                new FrameLayout.LayoutParams(discPx, discPx));
        View hole = new View(this);
        discHole = hole;
        GradientDrawable holeBg = roundBg(Color.BLACK, R_PILL);
        holeBg.setStroke(dp(2), 0x88FFFFFF);
        hole.setBackground(holeBg);
        int holePx = Math.max(dp(36), discPx / 5);
        ((FrameLayout) discWrap).addView(hole,
                new FrameLayout.LayoutParams(holePx, holePx, Gravity.CENTER));
        ((FrameLayout) discCol).addView(discWrap,
                new FrameLayout.LayoutParams(discPx, discPx));
        discPortrait = getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_PORTRAIT;
        discCol.setVisibility(View.GONE);
        root.addView(discCol, discLayoutParams());
        if (!it.demo && it.posterUrl.isEmpty()) discImage.setImageBitmap(plainDisc());
        else loadPoster(it, discImage, POSTER_CARD_W, true);

        // ---- Visible control layer (reference layout) ----
        FrameLayout ctl = new FrameLayout(this);
        // Full-screen but never consumes touches itself: empty areas
        // fall through to the root gesture layer; only the actual
        // buttons/seekbars inside consume. Top box pins to the top
        // edge, bottom box to the bottom edge, so in portrait both
        // (incl. 横屏 in the title row) stay in the visible area,
        // clear of the letterboxed video in the middle.
        ctl.setClickable(false);
        controls = ctl;
        LinearLayout topBox = new LinearLayout(this);
        topBox.setOrientation(LinearLayout.VERTICAL);
        topBox.setBackground(fadeBg(true));
        topBox.setPadding(dp(12), dp(8), dp(12), dp(16));
        // status strip: clock | net speed + battery
        LinearLayout status = new LinearLayout(this);
        status.setOrientation(LinearLayout.HORIZONTAL);
        status.setGravity(Gravity.CENTER_VERTICAL);
        clockTv = tv("--:--", T_SMALL, Color.WHITE);
        status.addView(clockTv);
        View spacer1 = new View(this);
        status.addView(spacer1, new LinearLayout.LayoutParams(0, 1, 1));
        cacheTv = tv("", T_CAPTION, PLAYER_SUB);
        cacheTv.setPadding(0, 0, dp(12), 0);
        status.addView(cacheTv);
        netTv = tv("↓ 0 KB/s", T_CAPTION, PLAYER_SUB);
        netTv.setPadding(0, 0, dp(12), 0);
        status.addView(netTv);
        battTv = tv("--%", T_CAPTION, PLAYER_SUB);
        status.addView(battTv);
        topBox.addView(status);
        lastRxBytes = -1; lastStatusAt = 0;
        // title row: ✕ + title/subtitle | ratio / rotate / more
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        Button bBack = iconBtn("✕");
        top.addView(bBack);
        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        TextView titleTv = tv(it.title, T_TITLE2, Color.WHITE);
        titleTv.getPaint().setFakeBoldText(true);
        titleTv.setMaxLines(1);
        titleTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleCol.addView(titleTv);
        String ext = Core.ext(it.fileName).toUpperCase(java.util.Locale.ROOT);
        String sub = (it.srcName.isEmpty() ? "" : it.srcName + " · ") + it.fileName
                + (ext.isEmpty() ? "" : " · " + ext)
                + (it.size > 0 ? "  [" + fmtSize(it.size) + "]" : "");
        TextView subTv = tv(sub, T_CAPTION, PLAYER_SUB);
        subTv.setSingleLine(true); subTv.setMaxLines(1);
        subTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleCol.addView(subTv);
        titleCol.setPadding(dp(6), 0, dp(6), 0);
        top.addView(titleCol, new LinearLayout.LayoutParams(0, -2, 1));
        orientBtn = ctrlBtn(orient.label());
        orientBtn.setTextSize(T_SMALL);
        orientBtn.setContentDescription("横竖屏切换");
        top.addView(orientBtn);
        fillTopBtn = iconBtn("⛶");
        top.addView(fillTopBtn);
        rotateBtn = ctrlBtn("⟳旋转");
        rotateBtn.setTextSize(T_SMALL);
        rotateBtn.setContentDescription("画面旋转");
        rotateBtn.setLayoutParams(new LinearLayout.LayoutParams(-2, dp(36)));
        rotateBtn.setPadding(dp(6), 0, dp(6), 0);
        top.addView(rotateBtn);
        moreBtn = iconBtn("…");
        top.addView(moreBtn);
        topBox.addView(top);
        ctl.addView(topBox, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        LinearLayout bottom = new LinearLayout(this);
        bottomBox = bottom;
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setBackground(fadeBg(false));
        bottom.setPadding(dp(12), dp(16), dp(12), dp(8));
        // progress row: current | seek | duration
        LinearLayout prow = new LinearLayout(this);
        prow.setOrientation(LinearLayout.HORIZONTAL);
        prow.setGravity(Gravity.CENTER_VERTICAL);
        timeTv = tv("00:00", T_SMALL, Color.WHITE);
        prow.addView(timeTv);
        seekBar = new SeekBar(this);
        seekBar.setMax(1000);
        seekBar.setProgressTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));
        seekBar.setSecondaryProgressTintList(android.content.res.ColorStateList.valueOf(0x88FFFFFF));
        seekBar.setThumbTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));
        seekBar.setProgressBackgroundTintList(
                android.content.res.ColorStateList.valueOf(0x55FFFFFF));
        seekBar.setThumb(thumbDot(12));
        seekBar.setPadding(dp(8), 0, dp(8), 0);
        seekBar.setMinimumHeight(0);
        prow.addView(seekBar, new LinearLayout.LayoutParams(0, dp(28), 1));
        durTimeTv = tv("00:00", T_SMALL, Color.WHITE);
        prow.addView(durTimeTv);
        bottom.addView(prow);
        // controls row (horizontally scrollable so portrait doesn't overflow)
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        playBtn = iconBtn("▶");
        row.addView(playBtn);
        nextBtn = iconBtn("▶|"); nextBtn.setTextSize(15);
        row.addView(nextBtn);
        volBtn = ctrlBtn("音量"); volBtn.setTextSize(T_SMALL);
        row.addView(volBtn);
        volBar = new SeekBar(this);
        volBar.setMax(100);
        volBar.setProgressTintList(android.content.res.ColorStateList.valueOf(ACC));
        volBar.setThumbTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));
        volBar.setProgressBackgroundTintList(
                android.content.res.ColorStateList.valueOf(0x55FFFFFF));
        volBar.setThumb(thumbDot(10));
        volBar.setPadding(dp(6), 0, dp(6), 0);
        volBar.setMinimumHeight(0);
        boolean portraitNow = getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_PORTRAIT;
        row.addView(volBar, new LinearLayout.LayoutParams(dp(portraitNow ? 36 : 72), dp(28)));
        volPctTv = tv("0%", T_CAPTION, Color.WHITE);
        volPctTv.setMinWidth(dp(32));
        volPctTv.setPadding(dp(2), 0, dp(4), 0);
        row.addView(volPctTv);
        View spacer2 = new View(this);
        row.addView(spacer2, new LinearLayout.LayoutParams(0, 1, 1));
        epBtn = ctrlBtn("选集");
        row.addView(epBtn);
        lineBtn = ctrlBtn("线路");
        row.addView(lineBtn);
        speedBtn = ctrlBtn("倍速 " + Core.speedLabel(speedIdx));
        row.addView(speedBtn);
        fillBtn = ctrlBtn("铺满");
        if (portraitNow) fillBtn.setVisibility(View.GONE);
        row.addView(fillBtn);
        bottom.addView(row);
        tipTv = tv(isTv() ? "确定 暂停/继续 · 左右键 快退/快进10秒 · 上下键 音量 · 菜单键 更多 · 返回 退出" : "左右滑动快退/快进 · 双击左/右 -10/+10秒 · 长按 2× · 左滑亮度 · 右滑音量", T_TIP, TIP_TXT);
        tipTv.setGravity(Gravity.CENTER);
        tipTv.setSingleLine(true);
        tipTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tipTv.setPadding(0, dp(2), 0, 0);
        bottom.addView(tipTv);
        codecTv = tv("", T_CAPTION, Color.WHITE);
        codecTv.getPaint().setFakeBoldText(true);
        codecTv.setVisibility(View.GONE);
        codecTv.setShadowLayer(dp(4), 0, dp(1), 0xCC000000);
        FrameLayout.LayoutParams codecLp = new FrameLayout.LayoutParams(
                -2, -2, Gravity.BOTTOM | Gravity.START);
        codecLp.setMargins(dp(16), 0, dp(16), dp(118));
        ctl.addView(codecTv, codecLp);
        ctl.addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        root.addView(ctl, new FrameLayout.LayoutParams(-1, -1));
        controlsLocked = false;
        lockBtn = iconBtn("🔓");
        lockBtn.setTextSize(18);
        lockBtn.setContentDescription("锁定控制层");
        FrameLayout.LayoutParams lockLp = new FrameLayout.LayoutParams(
                dp(48), dp(48), Gravity.START | Gravity.CENTER_VERTICAL);
        lockLp.setMargins(dp(10), 0, 0, 0);
        root.addView(lockBtn, lockLp);
        lockBtn.setOnClickListener(v -> {
            controlsLocked = !controlsLocked;
            lockBtn.setText(controlsLocked ? "🔒" : "🔓");
            if (controlsLocked) {
                if (panelView != null) panelView.setVisibility(View.GONE);
                setControlsVisible(false);
                hint.setText("已锁定，点锁解锁");
            } else {
                setControlsVisible(true);
                hint.setText("已解锁");
            }
            showHint(hint);
        });
        subtitleTv = tv("", 16, Color.WHITE);
        subtitleTv.setGravity(Gravity.CENTER);
        subtitleTv.setMaxLines(2);
        subtitleTv.setBackground(roundBg(0x99000000, 8));
        subtitleTv.setPadding(dp(12), dp(6), dp(12), dp(6));
        subtitleTv.setVisibility(View.GONE);
        root.addView(subtitleTv);
        diagTv = tv("", T_TIP, 0xFF9FD8FF);
        diagTv.setBackground(roundBg(0x99000000, 8));
        diagTv.setPadding(dp(10), dp(5), dp(10), dp(5));
        diagTv.setVisibility(View.GONE);
        FrameLayout.LayoutParams diagLp = new FrameLayout.LayoutParams(
                -2, -2, Gravity.TOP | Gravity.START);
        diagLp.setMargins(dp(16), dp(96), dp(16), 0);
        root.addView(diagTv, diagLp);
        updateDiagTv();

        // side panel for 选集 / 线路 / 更多
        panelView = new ScrollView(this);
        panelView.setBackground(roundBg(PANEL_BG, R_CARD));
        panelBox = new LinearLayout(this);
        panelBox.setOrientation(LinearLayout.VERTICAL);
        panelBox.setPadding(dp(CARD_PAD), dp(12), dp(CARD_PAD), dp(12));
        ((ScrollView) panelView).addView(panelBox);
        panelView.setVisibility(View.GONE);
        int panelW = Math.min(dp(320),
                getResources().getDisplayMetrics().widthPixels - dp(24));
        FrameLayout.LayoutParams panelLp = new FrameLayout.LayoutParams(panelW, -2,
                Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        panelLp.setMargins(dp(12), dp(70), dp(12), dp(110));
        root.addView(panelView, panelLp);

        audioMgr = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        restoreVolume();
        nextBtn.setOnClickListener(v -> {
            Core.Item nx = nextItem(it);
            if (nx == null) { hint.setText("没有下一集了"); showHint(hint); return; }
            long pos = prefs.getLong("pos_" + md5(nx.videoUrl), 0);
            switchTo(nx, pos > 5000 ? pos : 0);
        });
        volBtn.setOnClickListener(v -> {
            if (audioMgr == null) return;
            int cur = audioMgr.getStreamVolume(AudioManager.STREAM_MUSIC);
            if (cur > 0) {
                prevVol = cur;
                audioMgr.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0);
            } else {
                int want = Core.restoredVolume(0, prevVol > 0 ? prevVol
                        : prefs.getInt("lastVol", 0),
                        audioMgr.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
                audioMgr.setStreamVolume(AudioManager.STREAM_MUSIC, want, 0);
            }
            rememberVolume();
            syncVolume();
            setControlsVisible(true);
        });
        volBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (fromUser && audioMgr != null) {
                    int max = audioMgr.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                    audioMgr.setStreamVolume(AudioManager.STREAM_MUSIC,
                            Math.round(progress * max / 100f), 0);
                    if (volPctTv != null) volPctTv.setText(progress + "%");
                    if (volBtn != null) volBtn.setText(progress == 0 ? "静音" : "音量");
                    rememberVolume();
                }
            }
            public void onStartTrackingTouch(SeekBar sb) {
                volSeeking = true;
                ui.removeCallbacksAndMessages("controls");
            }
            public void onStopTrackingTouch(SeekBar sb) {
                volSeeking = false;
                syncVolume();
                scheduleHideControls();
            }
        });
        epBtn.setOnClickListener(v -> {
            java.util.List<Core.Item> sib = siblingsOf(it);
            java.util.List<String> labels = new ArrayList<>();
            java.util.List<Runnable> actions = new ArrayList<>();
            boolean multiSeason = false;
            {
                java.util.Set<Integer> seasons = new java.util.HashSet<>();
                for (Core.Item x : sib) {
                    int[] e = Core.episodeOfAny(x);
                    if (e != null) seasons.add(e[0]);
                }
                multiSeason = seasons.size() > 1;
            }
            for (Core.Item x : sib) {
                labels.add((x.videoUrl.equals(it.videoUrl) ? "▶ " : "")
                        + (Core.episodeOfAny(x) != null
                                ? epLabel(x, multiSeason) + " · " + x.fileName
                                : x.fileName));
                actions.add(() -> {
                    if (x == it) return;
                    long pos = prefs.getLong("pos_" + md5(x.videoUrl), 0);
                    switchTo(x, pos > 5000 ? pos : 0);
                });
            }
            showPanel("选集（同文件夹/同分类 " + sib.size() + " 条）", labels, actions);
        });
        lineBtn.setOnClickListener(v -> {
            java.util.List<Core.Item> cand = lineCandidates(it);
            if (cand.isEmpty()) {
                hint.setText("没有其他线路（同片/同集的其他文件）");
                showHint(hint);
                setControlsVisible(true);
                return;
            }
            java.util.List<String> labels = new ArrayList<>();
            java.util.List<Runnable> actions = new ArrayList<>();
            long curPos = safePos();
            for (Core.Item x : cand) {
                labels.add(x.srcName + " · "
                        + Core.ext(x.fileName).toUpperCase(java.util.Locale.ROOT)
                        + (x.size > 0 ? " · " + fmtSize(x.size) : "")
                        + " · " + x.fileName);
                actions.add(() -> switchTo(x, curPos));
            }
            showPanel("线路（同片/同集的其他文件）", labels, actions);
        });
        moreBtn.setOnClickListener(v -> {
            java.util.List<String> labels = new ArrayList<>();
            java.util.List<Runnable> actions = new ArrayList<>();
            labels.add(isFav(it) ? "★ 取消收藏" : "☆ 收藏");
            actions.add(() -> { toggleFav(it); setControlsVisible(true); });
            labels.add("⟲ 从头播放");
            actions.add(() -> switchTo(it, 0));
            labels.add("文件名字：" + it.fileName);
            actions.add(() -> { hint.setText(it.fileName); showHint(hint); });
            labels.add("字幕：" + (cues.isEmpty() ? "无字幕文件"
                    : (subtitleOn ? "开" : "关") + "（" + subtitleState + "）"));
            actions.add(() -> {
                if (cues.isEmpty()) {
                    hint.setText("没找到同名 .srt/.ass 字幕");
                } else {
                    subtitleOn = !subtitleOn;
                    prefs.edit().putBoolean("subtitleOn", subtitleOn).apply();
                    hint.setText(subtitleOn ? "字幕已开" : "字幕已关");
                    updateSubtitle();
                }
                showHint(hint);
                setControlsVisible(true);
            });
            boolean skipOn = !skipTempOff
                    && (prefs.getBoolean("skipIntroOn", false)
                        || prefs.getBoolean("skipOutroOn", false));
            labels.add("片头片尾跳过：" + (skipOn ? "开" : "关") + "（本次点按切换）");
            actions.add(() -> {
                skipTempOff = !skipTempOff;
                if (!skipTempOff && player != null && playerReady) {
                    long target = Core.introSkipTarget(
                            prefs.getBoolean("skipIntroOn", false),
                            prefs.getInt("skipIntroSec", 0),
                            safePos(), player.getDuration());
                    if (target > safePos()) player.seekTo((int) target);
                }
                hint.setText(skipTempOff ? "本次已关片头片尾跳过" : "本次已开片头片尾跳过");
                showHint(hint);
                setControlsVisible(true);
            });
            labels.add("播放诊断行：" + (prefs.getBoolean("playDiagOn", false)
                    ? "开" : "关") + "（编码/分辨率/解码器）");
            actions.add(() -> {
                boolean on = !prefs.getBoolean("playDiagOn", false);
                prefs.edit().putBoolean("playDiagOn", on).apply();
                if (player != null && playerReady) collectDiag(player);
                updateDiagTv();
                hint.setText(on ? "诊断行已开" : "诊断行已关");
                showHint(hint); setControlsVisible(true);
            });
            labels.add("用其他播放器打开");
            actions.add(() -> openExternal(it, safePos()));
            String sleepLabel = sleepAtEnd ? "播完本集"
                    : sleepAtMs > 0 ? "约 " + Math.max(1,
                            (sleepAtMs - System.currentTimeMillis()) / 60000) + " 分钟后"
                    : "关";
            labels.add("睡眠定时：" + sleepLabel + "（点按切换）");
            actions.add(() -> {
                // cycle: 关 -> 30分钟 -> 60分钟 -> 播完本集 -> 关
                if (sleepAtEnd) {
                    sleepAtEnd = false; sleepAtMs = 0;
                    hint.setText("睡眠定时已关");
                } else if (sleepAtMs == 0) {
                    sleepAtMs = System.currentTimeMillis() + 30 * 60000L;
                    hint.setText("30 分钟后自动暂停");
                } else if (sleepAtMs - System.currentTimeMillis() <= 31 * 60000L) {
                    sleepAtMs = System.currentTimeMillis() + 60 * 60000L;
                    hint.setText("60 分钟后自动暂停");
                } else {
                    sleepAtMs = 0; sleepAtEnd = true;
                    hint.setText("播完这一集就停");
                }
                showHint(hint);
                setControlsVisible(true);
            });
            showPanel(it.title, labels, actions);
        });
        fillTopBtn.setOnClickListener(v -> fillBtn.performClick());

        bBack.setOnClickListener(v -> handlePlayerBack());
        playBtn.setOnClickListener(v -> togglePlay());
        speedBtn.setOnClickListener(v -> {
            speedIdx = (speedIdx + 1) % Core.SPEEDS.length;
            applySpeed();
            hint.setText("倍速 " + Core.speedLabel(speedIdx));
            showHint(hint);
            updatePlayUi();
            setControlsVisible(true);
        });
        orientBtn.setOnClickListener(v -> {
            if (!orientTapAllowed()) return;
            // Screen orientation toggle, separate from picture rotation:
            // manual choice wins over auto for this playback, angle kept.
            // Toggle off the REAL screen orientation (machine handles
            // in-flight cancel vs stale-flag desync) and force the
            // request so dedupe can never swallow the tap.
            orient.toggle(actualPortrait(), System.currentTimeMillis());
            applyOrient(true);
            hint.setText(orient.portrait ? "已切竖屏" : "已切横屏");
            showHint(hint);
            setControlsVisible(true);
        });
        rotateBtn.setOnClickListener(v -> {
            if (!rotateTapAllowed()) return;
            // Multi-step picture rotation: each tap turns the picture 90° clockwise,
            // for videos that lie sideways. Screen follows the effective shape.
            rotateDeg = (rotateDeg + 90) % 360;
            if (!orient.manualScreen) {
                boolean want;
                if (videoW > 0 && videoH > 0) {
                    boolean swap = rotateDeg % 180 != 0;
                    want = swap ? videoW > videoH : videoH > videoW;
                } else want = rotateDeg % 180 != 0;
                orient.rotateTo(want, System.currentTimeMillis());
            } else orient.markManualAny();
            applyOrient();
            hint.setText(rotateDeg == 0 ? "画面已转正（0°）" : "画面旋转 " + rotateDeg + "°");
            showHint(hint);
            setControlsVisible(true);
        });
        fillBtn.setOnClickListener(v -> {
            fillMode = !fillMode;
            fitSurface(videoW, videoH);
            hint.setText(fillMode ? "铺满屏幕" : "适应屏幕");
            showHint(hint);
            updatePlayUi();
            setControlsVisible(true);
        });
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (fromUser && player != null && playerReady) {
                    try {
                        long dur = player.getDuration();
                        if (dur > 0) timeTv.setText(fmtTime(dur * progress / 1000));
                    } catch (Exception ignored) {}
                }
            }
            public void onStartTrackingTouch(SeekBar sb) {
                seeking = true;
                ui.removeCallbacksAndMessages("controls");
            }
            public void onStopTrackingTouch(SeekBar sb) {
                seeking = false;
                if (player != null && playerReady) {
                    try {
                        long dur = player.getDuration();
                        if (dur > 0) player.seekTo((int) (dur * sb.getProgress() / 1000));
                        savePos();
                    } catch (Exception ignored) {}
                }
                updateProgress();
                scheduleHideControls();
            }
        });

        surfaceView.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
                if (w <= 0 || h <= 0) { postFit();
                    ui.postDelayed(() -> postFit(), "fitsettle", 300); }
                if (player != null) { // surface recreated: reattach once, keep progress
                    try {
                        // Attach the new surface BEFORE releasing the old
                        // wrapper; releasing a surface still attached to
                        // the player can hang the native decoder.
                        Surface old = playSurface;
                        playSurface = surfaceFor(st);
                        player.setSurface(playSurface);
                        if (old != null && old != playSurface) old.release();
                        postFit();
                        if (wasPlaying && playerReady && !player.isPlaying()) player.start();
                    } catch (Exception ignored) {}
                    updatePlayUi();
                } else startPlayer(it, resumeMs, surfaceFor(st), hint, errTv);
            }
            public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) {
                postFit(); // coalesced; fitSurface no-ops when size unchanged
            }
            public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
                // Stale callback for an already-replaced texture: touching
                // the player/playSurface here would detach and release the
                // NEW surface. Ignore it.
                if (st != playST) return true;
                playST = null;
                try {
                    wasPlaying = player != null && playerReady && player.isPlaying();
                    // No pause()/savePos() native churn on the main thread
                    // during rotation teardown (4K decoder pause+detach
                    // can block for seconds = apparent freeze). Playback
                    // keeps its position; video resumes on reattach.
                    // Real exit goes through stopVideo()/onPause().
                    if (player != null) player.setSurface(null);
                } catch (Exception ignored) { wasPlaying = false; }
                if (playSurface != null) { playSurface.release(); playSurface = null; }
                return true;
            }
            public void onSurfaceTextureUpdated(SurfaceTexture st) {
                // Real frames are landing (some devices never fire
                // MEDIA_INFO_VIDEO_RENDERING_START): disc goes now.
                if (playerReady && !firstFrameSeen) {
                    firstFrameSeen = true;
                    playbackStarted = true;
                    ui.removeCallbacksAndMessages("blackWatch");
                    syncDisc();
                }
            }
        });

        // Gesture map (direction decides, so they don't fight each other):
        //   horizontal swipe      = seek back/forward (release to jump)
        //   left-half vertical    = brightness, right-half vertical = volume
        //   double-tap left/right = -10s / +10s, double-tap middle = fill/fit
        //   single tap            = show/hide the control layer
        // Listener is on the full-screen ROOT, so taps on the
        // portrait black bars count too; coordinates/zones are
        // screen-relative. Buttons, seekbars and the side panel
        // consume their touches before root ever sees them.
        AudioManager am = audioMgr;
        final float[] downX = {0}, downY = {0}, lastY = {0};
        final long[] downAt = {0}, seekFrom = {0}, seekDelta = {0};
        final int[] mode = {0}; // 0 undecided, 1 horiz seek, 2 vertical, 3 long-press, 4 cancelled
        root.setOnTouchListener((v, ev) -> {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    // Tap outside the side panel closes it (panel and
                    // buttons consume their own touches first, so
                    // reaching root means empty video area).
                    if (panelOpen()) {
                        hidePanel();
                        mode[0] = 4; // swallow: no tap-toggle/seek
                        downX[0] = ev.getX(); downY[0] = lastY[0] = ev.getY();
                        return true;
                    }
                    downX[0] = ev.getX(); downY[0] = lastY[0] = ev.getY();
                    downAt[0] = System.currentTimeMillis(); mode[0] = 0; seekDelta[0] = 0;
                    // Touching pauses auto-hide and cancels a pending
                    // tap-to-hide: the layer must not vanish mid-touch
                    // or while a second tap (double-tap) is landing.
                    ui.removeCallbacksAndMessages("controls");
                    ui.removeCallbacksAndMessages("tap");
                    ui.postDelayed(() -> {
                        if (mode[0] == 0 && inPlayer) {
                            mode[0] = 3; longPressSpeed = true; applySpeed();
                            hint.setText("2× 快进中，松手恢复");
                            ui.removeCallbacksAndMessages("hint");
                            hint.setVisibility(View.VISIBLE);
                        }
                    }, "longpress", 450);
                    try { seekFrom[0] = (player != null && playerReady)
                            ? player.getCurrentPosition() : 0; }
                    catch (Exception ignored) { seekFrom[0] = 0; }
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = ev.getX() - downX[0], dyTotal = ev.getY() - downY[0];
                    if (mode[0] == 3) return true;
                    if (mode[0] == 0) {
                        if (Math.max(Math.abs(dx), Math.abs(dyTotal)) < dp(24)) return true;
                        ui.removeCallbacksAndMessages("longpress");
                        mode[0] = Math.abs(dx) > Math.abs(dyTotal) ? 1 : 2;
                    }
                    if (mode[0] == 1) { // horizontal: preview seek target
                        long dur = 0;
                        try { if (player != null && playerReady) dur = player.getDuration(); }
                        catch (Exception ignored) {}
                        seekDelta[0] = Core.swipeSeekMs(dx, v.getWidth(), dur);
                        long target = Core.clampSeek(seekFrom[0], seekDelta[0], dur);
                        long secs = seekDelta[0] / 1000;
                        hint.setText((secs >= 0 ? "» +" : "« ") + secs + " 秒\n"
                                + fmtTime(target) + (dur > 0 ? " / " + fmtTime(dur) : ""));
                        ui.removeCallbacksAndMessages("hint");
                        hint.setVisibility(View.VISIBLE);
                        return true;
                    }
                    float dy = lastY[0] - ev.getY();
                    if (Math.abs(dy) < dp(24)) return true;
                    lastY[0] = ev.getY();
                    if (downX[0] < v.getWidth() / 2f) {
                        WindowManager.LayoutParams lp = getWindow().getAttributes();
                        float cur = lp.screenBrightness < 0 ? 0.5f : lp.screenBrightness;
                        lp.screenBrightness = Math.max(0.02f, Math.min(1f, cur + dy / v.getHeight()));
                        getWindow().setAttributes(lp);
                        hint.setText("亮度 " + (int) (lp.screenBrightness * 100) + "%");
                    } else if (am != null) {
                        int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                        int cur = am.getStreamVolume(AudioManager.STREAM_MUSIC);
                        int nv = Math.max(0, Math.min(max, cur + (dy > 0 ? 1 : -1)));
                        am.setStreamVolume(AudioManager.STREAM_MUSIC, nv, 0);
                        rememberVolume();
                        hint.setText("音量 " + nv + "/" + max);
                    }
                    showHint(hint);
                    return true;
                }
                case MotionEvent.ACTION_POINTER_DOWN:
                    // Second finger: abandon this gesture cleanly so a
                    // stray UP can't toggle controls or jump-seek.
                    ui.removeCallbacksAndMessages("longpress");
                    if (mode[0] == 3) { longPressSpeed = false; applySpeed(); }
                    mode[0] = 4;
                    return true;
                case MotionEvent.ACTION_UP: {
                    ui.removeCallbacksAndMessages("longpress");
                    if (mode[0] == 3) {
                        longPressSpeed = false; applySpeed();
                        hint.setText("倍速 " + Core.speedLabel(speedIdx));
                        showHint(hint);
                        mode[0] = 0;
                        refreshControlsTimer();
                        return true;
                    }
                    if (mode[0] == 1) { // release: actually jump
                        if (seekDelta[0] != 0) seekBy(seekFrom[0], seekDelta[0], hint);
                        else showHint(hint);
                        mode[0] = 0;
                        setControlsVisible(true); // show where you landed
                        return true;
                    }
                    if (mode[0] == 2) { // brightness/volume swipe done
                        mode[0] = 0;
                        refreshControlsTimer();
                        return true;
                    }
                    if (mode[0] == 0
                            && System.currentTimeMillis() - downAt[0] < 420) {
                        long now = System.currentTimeMillis();
                        if (now - lastTapAt < 320) { // double tap, by zone
                            lastTapAt = 0;
                            ui.removeCallbacksAndMessages("tap");
                            float x = ev.getX(), w = v.getWidth();
                            if (x < w * 0.4f) seekBy(-1, -10_000, hint);
                            else if (x > w * 0.6f) seekBy(-1, 10_000, hint);
                            else {
                                fillMode = !fillMode;
                                fitSurface(videoW, videoH);
                                hint.setText(fillMode ? "铺满屏幕" : "适应屏幕");
                                showHint(hint);
                                updatePlayUi();
                            }
                            // Double-tap never hides the layer: keep it
                            // up (it was shown on the first tap) and
                            // restart its visible window.
                            setControlsVisible(true);
                        } else {
                            lastTapAt = now;
                            int act = ctrl.tap(canAutoHideControls());
                            if (act == Core.ControlsMachine.TAP_SHOW_NOW) {
                                // Hidden -> show IMMEDIATELY. Waiting
                                // out the double-tap window here is
                                // what made taps feel dead.
                                setControlsVisible(true);
                            } else if (act
                                    == Core.ControlsMachine.TAP_HIDE_LATER) {
                                // Visible+playing: hide after the
                                // double-tap window, unless a second
                                // tap turns this into a double-tap.
                                ui.postDelayed(
                                        () -> setControlsVisible(false),
                                        "tap", 320);
                                refreshControlsTimer();
                            } else {
                                // Paused/buffering/loading: resident.
                                setControlsVisible(true);
                            }
                        }
                    } else {
                        refreshControlsTimer();
                    }
                    mode[0] = 0;
                    return true;
                }
                case MotionEvent.ACTION_CANCEL:
                    ui.removeCallbacksAndMessages("longpress");
                    if (mode[0] == 3) { longPressSpeed = false; applySpeed(); }
                    mode[0] = 0;
                    refreshControlsTimer();
                    return true;
            }
            return false;
        });
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(root);
        applyPlayerRow(getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_PORTRAIT);
        loadSubtitles(it);
        // Resident while loading; onPrepared arms the auto-hide
        // window once playback actually starts.
        ctrl.reset();
        applyControlsVisibility();
        updatePlayUi();
        refreshControlsTimer();
        ui.removeCallbacks(tick);
        ui.post(tick);
    }
    void showHint(TextView hint) {
        hint.setVisibility(View.VISIBLE);
        ui.removeCallbacksAndMessages("hint");
        ui.postDelayed(() -> hint.setVisibility(View.GONE), "hint", 700);
    }
    long safePos() {
        try { return player != null && playerReady ? player.getCurrentPosition() : playResumeMs; }
        catch (Exception ignored) { return playResumeMs; }
    }
    // One Surface wrapper per SurfaceTexture, reused across retry/reattach
    // instead of stacking new wrappers around the same texture.
    Surface surfaceFor(SurfaceTexture st) {
        if (st == null) return null;
        if (playST == st && playSurface != null) return playSurface;
        playST = st;
        return new Surface(st);
    }
    String onlineLineKey(Online.Site s, Online.Vod vod, String line, String ep) {
        return "on|" + s.key + "|" + vod.id + "|" + line + "|" + ep;
    }
    /**
     * Current line died before prepared (timeout / error / bad url):
     * switch to the next untried line of the same film/episode.
     * Returns false when no untried line is left (caller then shows
     * the failure / returns to detail). Every line is marked tried
     * before it is attempted, so the chain always terminates.
     */
    boolean tryAutoSwitch(Core.Item it, long resumeMs, TextView hint) {
        if (it == null) return false;
        boolean online = it.srcId != null && it.srcId.startsWith("online");
        // Local lines need the player; online may still be resolving
        // the play address on the detail page (resolve watchdog).
        if (!online && !inPlayer) return false;
        if (online) {
            if (curOnlineSite == null || curOnlineVod == null) return false;
            List<Online.Line> lines = Online.parsePlayLines(
                    curOnlineVod.playFrom, curOnlineVod.playUrl);
            int epIdx = -1; // same-index fallback if ep names differ
            for (Online.Line l : lines) if (l.name.equals(curOnlineLine))
                for (int i = 0; i < l.episodes.size(); i++)
                    if (l.episodes.get(i).name.equals(curOnlineEp)) epIdx = i;
            for (Online.Line line : lines) {
                String key = onlineLineKey(curOnlineSite, curOnlineVod,
                        line.name, curOnlineEp);
                if (autoTried.contains(key)) continue;
                Online.Episode ep = null;
                for (Online.Episode e : line.episodes)
                    if (e.name.equals(curOnlineEp)) { ep = e; break; }
                if (ep == null && epIdx >= 0 && epIdx < line.episodes.size())
                    ep = line.episodes.get(epIdx);
                if (ep == null) continue; // this line lacks the episode
                autoTried.add(key);
                curOnlineLine = line.name;
                autoChainActive = true;
                onlineAutoPending = true;
                onlineResumePos = resumeMs;
                onlineResumeEp = curOnlineEp;
                playGen++; // stale callbacks of the dead player: ignore
                ui.removeCallbacksAndMessages("prepareTimeout");
                releasePlayer();
                loadStartedAt = System.currentTimeMillis();
                toast("这条线路播不了，正在换下一条（" + line.name + "）…");
                if (hint != null) {
                    hint.setText("这条线路播不了，正在换下一条…");
                    hint.setVisibility(View.VISIBLE);
                }
                crumb("11 自动换线 -> " + line.name);
                playOnline(curOnlineSite, curOnlineVod, line, ep);
                return true;
            }
            // Same-source lines exhausted: walk the aggregate queue
            // to the next source (v0.7.32).
            for (int i = 0; i < aggQueue.size(); i++) {
                Online.AggHit hit = aggQueue.get(i);
                String k = "agg|" + hit.site.key + "|" + hit.vod.id;
                if (autoTried.contains(k)) continue;
                autoChainActive = true;
                playGen++;
                ui.removeCallbacksAndMessages("prepareTimeout");
                releasePlayer();
                toast("这条线路播不了，正在换下一个源（"
                        + hit.site.name + "）…");
                if (hint != null) {
                    hint.setText("正在换下一个源…");
                    hint.setVisibility(View.VISIBLE);
                }
                crumb("11 自动换源 -> " + hit.site.name);
                playAggQueueFrom(i);
                return true;
            }
            return false;
        }
        for (Core.Item cand : lineCandidates(it)) {
            if (cand.videoUrl == null || autoTried.contains(cand.videoUrl))
                continue;
            autoTried.add(cand.videoUrl);
            if (Core.isIso(cand.fileName)) continue; // native player: no
            autoChainActive = true;
            playGen++;
            ui.removeCallbacksAndMessages("prepareTimeout");
            releasePlayer();
            wasPlaying = false;
            toast("这条线路播不了，正在换下一条…");
            crumb("11 自动换线 -> " + cand.fileName);
            showPlayerKeep(cand, resumeMs);
            return true;
        }
        return false;
    }
    /** Online resolve/parse failed while an auto-switch chain runs:
     *  keep walking lines; otherwise show the original message. */
    void onlineResolveFailed(String msg) {
        resolveToken++; // resolve ended, watchdog stands down
        if (autoChainActive) {
            Core.Item stub = playing;
            if (stub == null && curOnlineSite != null) {
                stub = new Core.Item();
                stub.srcId = "online:" + curOnlineSite.key;
                stub.srcName = curOnlineSite.name;
                stub.title = curOnlineVod == null ? "" : curOnlineVod.name;
            }
            if (stub != null
                    && tryAutoSwitch(stub, playResumeMs, playerHint))
                return;
        }
        boolean wasChain = autoChainActive;
        autoChainActive = false;
        clearCrumbs();
        toast(wasChain ? msg + "；没有其他线路了，这集播不了，换个源试" : msg);
    }
    /** v0.7.24: progress running + no first frame = black screen.
     *  Stage1 recover surface, stage2 HLS downgrade / auto-switch,
     *  else error card with diag (never silent black). */
    void armBlackWatchdog(Core.Item it, int gen, TextView hint, TextView errTv) {
        ui.removeCallbacksAndMessages("blackWatch");
        ui.postDelayed(() -> blackCheck(it, gen, hint, errTv),
                "blackWatch", 6000);
    }
    void blackCheck(Core.Item it, int gen, TextView hint, TextView errTv) {
        if (gen != playGen || !inPlayer || player == null || !playerReady
                || firstFrameSeen) return;
        long pos = safePos();
        boolean playingNow = false;
        try { playingNow = player.isPlaying(); } catch (Exception ignored) {}
        int verdict = Core.blackScreenVerdict(firstFrameSeen, playingNow,
                bufferingNow, System.currentTimeMillis() - playStartAtMs,
                pos - playStartPosMs, blackRecovered);
        if (verdict == 0) { // buffering/paused/slow: keep watching
            ui.postDelayed(() -> blackCheck(it, gen, hint, errTv),
                    "blackWatch", 4000);
            return;
        }
        collectDiag(player);
        if (verdict == 1) {
            blackRecovered = true;
            crumb("12 黑屏恢复Surface " + lastDiag);
            try {
                // Reattach surface + refit; buffer = video size, and
                // force disc/overlay fully GONE (no fading layer).
                if (surfaceView != null
                        && surfaceView.getSurfaceTexture() != null) {
                    Surface old = playSurface;
                    playSurface = surfaceFor(surfaceView.getSurfaceTexture());
                    player.setSurface(playSurface);
                    if (old != null && old != playSurface) old.release();
                    if (videoW > 0 && videoH > 0)
                        surfaceView.getSurfaceTexture()
                                .setDefaultBufferSize(videoW, videoH);
                }
                if (discCol != null) discCol.setVisibility(View.GONE);
                fitSurface(videoW, videoH);
                surfaceView.invalidate();
            } catch (Exception ignored) {}
            hint.setText("画面没出来，正在恢复…");
            showHint(hint);
            ui.postDelayed(() -> blackCheck(it, gen, hint, errTv),
                    "blackWatch", 5000);
            return;
        }
        // verdict 2: downgrade HLS once, else switch line, else card
        crumb("12 黑屏换线/降级 " + lastDiag);
        boolean online = it.srcId != null && it.srcId.startsWith("online");
        if (online && !downgradeTried
                && (PlayProxy.isPlaylist(it.videoUrl, null)
                    || PlayProxy.lastWasPlaylist)) {
            pendingDowngrade = true;
            toast("这条线画面黑（编码可能不支持），降级清晰度重试…");
            showPlayerKeep(it, pos);
            return;
        }
        if (tryAutoSwitch(it, pos, hint)) return;
        autoChainActive = false;
        playErrorShown = true;
        stopLoading(); syncDisc();
        try { player.pause(); } catch (Exception ignored) {}
        if (loadingBox != null) {
            loadingBox.setVisibility(View.VISIBLE);
            loadingBox.setLayoutParams(errorLayoutParams());
            loadingBox.bringToFront();
        }
        if (loadSpin != null) loadSpin.setVisibility(View.GONE);
        if (loadTv != null) { loadTv.setVisibility(View.VISIBLE);
            loadTv.setText("播放失败：有进度没画面（黑屏）\n"
                + (online ? "来源：" + it.srcName + " · " : "文件：")
                + it.fileName
                + "\n安卓原生解码器可能不支持这个编码（HEVC 10bit/杜比视界常见），没有其他线路可换。点「用其他播放器打开」换 MX/VLC/Kodi，或换个源。"
                + (downgradeTried ? "\n已降级重试过"
                    + (PlayProxy.lastVariantCount > 0
                        ? "（" + PlayProxy.lastVariantCount + " 条清晰度，选了 "
                            + PlayProxy.lastVariant + "）"
                        : "（单清晰度源，降级无可选）") : "")
                + (lastDiag.isEmpty() ? "" : "\n" + lastDiag)); }
        if (retryBtn != null) retryBtn.setVisibility(View.VISIBLE);
        if (externalBtn != null) externalBtn.setVisibility(View.VISIBLE);
        hint.setVisibility(View.GONE); errTv.setVisibility(View.GONE);
        updatePlayUi(); setControlsVisible(true);
    }
    void startPlayer(Core.Item it, long resumeMs, Surface surface, TextView hint, TextView errTv) {
        crumb("7 startPlayer");
        final int gen = ++playGen;
        ui.removeCallbacksAndMessages("prepareTimeout");
        releasePlayer();
        playerReady = false; playResumeMs = resumeMs;
        hint.setVisibility(View.GONE);
        firstFrameSeen = false; blackRecovered = false;
        playStartAtMs = 0; playStartPosMs = 0; lastDiag = "";
        updateDiagTv();
        playbackStarted = false; // disc returns on retry
        playErrorShown = false;
        startLoading();
        try {
            player = new MediaPlayer();
            if (playSurface != null && playSurface != surface) playSurface.release();
            playSurface = surface;
            player.setSurface(playSurface);
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build());
            // CD2 WebDAV 匿名关：必须带 Authorization 头，拼 URL 里的账号密码播放器不认。
            Map<String, String> headers = new HashMap<>();
            String playAuth = authFor(it);
            if (playAuth != null) headers.put("Authorization", playAuth);
            String dataUrl = it.videoUrl;
            if (it.srcId != null && it.srcId.startsWith("online")) {
                headers.put("User-Agent",
                        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36");
                try {
                    java.net.URL pu = new java.net.URL(it.videoUrl);
                    headers.put("Referer", pu.getProtocol() + "://" + pu.getHost() + "/");
                } catch (Exception ignored) {}
                if (onlinePlayHeaders != null)
                    headers = Online.mergeHeaders(headers, onlinePlayHeaders);
                // MediaPlayer drops custom headers on HLS segment requests
                // and header-checking CDNs 403; route through local proxy
                // so playlist + segments all carry the source's headers.
                crumb("8 代理启动");
                boolean dg = pendingDowngrade; pendingDowngrade = false;
                if (dg) downgradeTried = true;
                dataUrl = PlayProxy.wrap(it.videoUrl, headers, dg);
                crumb("8b 代理就绪");
            }
            crumb("9 setDataSource");
            player.setDataSource(this, Uri.parse(dataUrl), headers);
            player.setOnPreparedListener(mp -> {
                if (gen != playGen || mp != player) return; // stale player
                ui.removeCallbacksAndMessages("prepareTimeout");
                autoChainActive = false;
                clearCrumbs(); // playback reached prepared: log served
                playerReady = true;
                // Disc hides once prepared+starting: left over the
                // picture it occluded the left side during downgrade
                // retries; black-screen watchdog still watches for
                // the first frame separately.
                playbackStarted = true;
                syncDisc();
                collectDiag(mp);
                stopLoading();
                hint.setVisibility(View.GONE);
                autoOrient(mp.getVideoWidth(), mp.getVideoHeight());
                fitSurface(mp.getVideoWidth(), mp.getVideoHeight());
                long startMs = Core.introSkipTarget(
                        prefs.getBoolean("skipIntroOn", false) && !skipTempOff,
                        prefs.getInt("skipIntroSec", 0), resumeMs, mp.getDuration());
                if (startMs > 0) mp.seekTo((int) startMs);
                mp.start();
                playStartAtMs = System.currentTimeMillis();
                try { playStartPosMs = mp.getCurrentPosition(); }
                catch (Exception ignored) { playStartPosMs = startMs; }
                armBlackWatchdog(it, gen, hint, errTv);
                postFit();
                ui.postDelayed(this::postFit, "fitsettle", 400);
                applySpeed();
                updatePlayUi();
                setControlsVisible(true);
            });
            player.setOnVideoSizeChangedListener((mp, w, h) -> { autoOrient(w, h); fitSurface(w, h); });
            player.setOnBufferingUpdateListener((mp, pct) -> {
                bufferPct = pct;
                updateLoadingText();
            });
            player.setOnInfoListener((mp, what, extra) -> {
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                    firstFrameSeen = true;
                    playbackStarted = true;
                    ui.removeCallbacksAndMessages("blackWatch");
                    collectDiag(mp);
                    syncDisc(); // disc gone the moment frames render
                    postFit();
                    if (surfaceView != null) surfaceView.invalidate();
                } else if (what == MediaPlayer.MEDIA_INFO_BUFFERING_START) {
                    bufferingNow = true;
                    setControlsVisible(true); // resident while buffering
                    if (loadStartedAt == 0) loadStartedAt = System.currentTimeMillis();
                    if (loadSpin != null) loadSpin.setVisibility(View.VISIBLE);
                    if (retryBtn != null) retryBtn.setVisibility(View.GONE);
                    if (externalBtn != null) externalBtn.setVisibility(View.GONE);
                    updateLoadingText();
                    ui.removeCallbacksAndMessages("loading");
                    ui.postDelayed(loadTick, "loading", 500);
                } else if (what == MediaPlayer.MEDIA_INFO_BUFFERING_END) {
                    bufferingNow = false;
                    if (playerReady) stopLoading();
                    refreshControlsTimer(); // playing again: full window
                }
                return true;
            });
            player.setOnErrorListener((mp, what, extra) -> {
                if (gen != playGen || mp != player) return true; // stale
                ui.removeCallbacksAndMessages("prepareTimeout");
                // Died before prepared, or CDN refused (400/403/...):
                // walk to the next line first (v0.7.23, 八仙 400).
                boolean cdnRefused = it.srcId != null
                        && it.srcId.startsWith("online")
                        && PlayProxy.lastStatus >= 400;
                if ((!playerReady || cdnRefused)
                        && tryAutoSwitch(it, resumeMs, hint))
                    return true;
                autoChainActive = false;
                clearCrumbs(); // handled error, not a silent death
                playerReady = false;
                playErrorShown = true;
                stopLoading();
                syncDisc(); // disc off, never over the error card
                if (loadingBox != null) {
                    loadingBox.setVisibility(View.VISIBLE);
                    loadingBox.setLayoutParams(errorLayoutParams());
                    loadingBox.bringToFront();
                }
                if (loadSpin != null) loadSpin.setVisibility(View.GONE);
                boolean online = it.srcId != null && it.srcId.startsWith("online");
                if (loadTv != null) { loadTv.setVisibility(View.VISIBLE); loadTv.setText("播放失败（错误码 " + what + " / " + extra + "）\n"
                        + (online ? "来源：" + it.srcName + " · " + it.fileName
                                : "文件：" + it.fileName)
                        + "\n" + (online ? onlineErrHint(extra) : errHint(extra))
                        + (lastDiag.isEmpty() ? "" : "\n" + lastDiag)); }
                if (retryBtn != null) retryBtn.setVisibility(View.VISIBLE);
                if (externalBtn != null) externalBtn.setVisibility(View.VISIBLE);
                hint.setVisibility(View.GONE);
                errTv.setVisibility(View.GONE);
                updatePlayUi();
                setControlsVisible(true);
                return true;
            });
            player.setOnCompletionListener(mp -> {
                playerReady = false;
                stopLoading();
                prefs.edit().remove("pos_" + md5(it.videoUrl))
                        .putBoolean("watched_" + md5(it.videoUrl), true).apply();
                hint.setText(sleepAtEnd ? "播放结束（睡眠定时）" : "播放结束");
                sleepAtEnd = false;
                showHint(hint);
                updatePlayUi();
                setControlsVisible(true);
            });
            crumb("10 prepareAsync 调用");
            player.prepareAsync();
            crumb("10b prepareAsync 已返回，等 prepared");
            // Prepare watchdog (v0.7.12): 15s with no prepared means
            // this line is dead (CDN refuses / link expired / codec):
            // switch line automatically, or tell the user and go
            // back to detail instead of black-screen waiting.
            final MediaPlayer mpRef = player;
            ui.postDelayed(() -> {
                if (gen != playGen || player != mpRef || playerReady
                        || !inPlayer) return;
                crumb("11 prepare 超时 " + (PREPARE_TIMEOUT_MS / 1000) + "s");
                if (tryAutoSwitch(it, resumeMs, hint)) return;
                autoChainActive = false;
                clearCrumbs(); // handled: no diagnostic popup next launch
                toast("这条线路播不了（等了 " + (PREPARE_TIMEOUT_MS / 1000)
                        + " 秒没开始），没有其他线路了");
                handlePlayerBack();
            }, "prepareTimeout", PREPARE_TIMEOUT_MS);
        } catch (Exception e) {
            ui.removeCallbacksAndMessages("prepareTimeout");
            if (tryAutoSwitch(it, resumeMs, hint)) return;
            autoChainActive = false;
            playErrorShown = true;
            stopLoading();
            syncDisc();
            if (loadingBox != null) {
                loadingBox.setVisibility(View.VISIBLE);
                loadingBox.setLayoutParams(errorLayoutParams());
                loadingBox.bringToFront();
            }
            if (loadSpin != null) loadSpin.setVisibility(View.GONE);
            String hint2 = Core.netHint(e.getMessage());
            if (loadTv != null) { loadTv.setVisibility(View.VISIBLE); loadTv.setText("播放失败：打不开这个文件\n文件：" + it.fileName + "\n"
                    + (hint2 != null ? hint2 : e.getMessage())); }
            if (retryBtn != null) retryBtn.setVisibility(View.VISIBLE);
            if (externalBtn != null) externalBtn.setVisibility(View.VISIBLE);
            errTv.setVisibility(View.GONE);
            hint.setVisibility(View.GONE);
        }
    }
    /** Online-source playback error: real host/status, no CD2 wording. */
    String onlineErrHint(int extra) {
        String host = PlayProxy.lastHost == null ? "" : PlayProxy.lastHost;
        int st = PlayProxy.lastStatus;
        if (st == 403) return "播放服务器拒绝了请求（403" + (host.isEmpty() ? "" : " · " + host)
                + "）：已带源给的播放头仍被拒，多半是服务器限地区/IP 或校验播放器指纹，链接也可能已过期。换一集、换条线路或换个源试，或点「用其他播放器打开」。";
        if (st == 404) return "播放地址不存在（404" + (host.isEmpty() ? "" : " · " + host)
                + "）：链接可能已过期，返回详情重新点一集。";
        if (st >= 400) return "播放服务器返回 HTTP " + st
                + (host.isEmpty() ? "" : "（" + host + "）") + "，换一集或换个源试。";
        if (extra == MediaPlayer.MEDIA_ERROR_UNSUPPORTED)
            return "安卓原生播放器不支持这个编码，点「用其他播放器打开」换 MX/VLC/Kodi 试。";
        if (extra == MediaPlayer.MEDIA_ERROR_TIMED_OUT) return Core.netHint("timeout");
        return "在线播放读不到数据" + (host.isEmpty() ? "" : "（" + host + "）")
                + "：网络或源站问题，点重试，或换一集/换个源。";
    }
    String errHint(int extra) {
        switch (extra) {
            case MediaPlayer.MEDIA_ERROR_IO: return "读不到文件数据：可能是 CD2 没开/网络断了，或账号密码不对（401）、路径不存在（404），回设置检查片源或用「浏览目录」重选。";
            case MediaPlayer.MEDIA_ERROR_MALFORMED: return "文件数据有问题，或格式损坏。";
            case MediaPlayer.MEDIA_ERROR_UNSUPPORTED: return "安卓原生播放器不支持这个编码（mkv/rmvb/HDR/杜比常见），点「用其他播放器打开」换 MX/VLC/Kodi 试。";
            case MediaPlayer.MEDIA_ERROR_TIMED_OUT: return Core.netHint("timeout");
            default: return "安卓原生播放器可能不支持这个格式（mkv/rmvb/HDR 常见），点「用其他播放器打开」换 MX/VLC/Kodi 试。";
        }
    }
    void fitSurface(int vw, int vh) {
        if (vw > 0 && vh > 0) { videoW = vw; videoH = vh; }
        if (surfaceView == null || videoW <= 0 || videoH <= 0) return;
        View parent = (View) surfaceView.getParent();
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int sw = parent != null && parent.getWidth() > 0 ? parent.getWidth()
                : dm.widthPixels;
        int sh = parent != null && parent.getHeight() > 0 ? parent.getHeight()
                : dm.heightPixels;
        // Mid-rotation the parent can still report the old orientation's
        // size while config already flipped; fitting to that stale box
        // leaves the video tiny/off-screen black. Prefer metrics then.
        boolean land = getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
        if ((land && sw < sh) || (!land && sw > sh)) {
            sw = dm.widthPixels; sh = dm.heightPixels;
        }
        if (sw <= 0 || sh <= 0) return;
        boolean swap = rotateDeg % 180 != 0;
        int effW = swap ? videoH : videoW, effH = swap ? videoW : videoH;
        float scale = fillMode ? Math.max((float) sw / effW, (float) sh / effH)
                : Math.min((float) sw / effW, (float) sh / effH);
        // Layout keeps the unrotated size; View rotation turns the picture itself,
        // so the on-screen box is effW x effH and nothing is stretched or cropped.
        int nw = Math.max(1, Math.round(videoW * scale));
        int nh = Math.max(1, Math.round(videoH * scale));
        android.view.ViewGroup.LayoutParams cur = surfaceView.getLayoutParams();
        // Skip identical layout params: re-setting them on every size/config
        // callback caused layout -> sizeChanged -> fit feedback churn.
        if (cur == null || cur.width != nw || cur.height != nh) {
            surfaceView.setLayoutParams(new FrameLayout.LayoutParams(nw, nh, Gravity.CENTER));
            try {
                SurfaceTexture st = surfaceView.getSurfaceTexture();
                // Buffer at video size (decoder native), not the
                // scaled view box; 0-size buffer = black picture.
                if (st != null && videoW > 0 && videoH > 0)
                    st.setDefaultBufferSize(videoW, videoH);
            } catch (Exception ignored) {}
            surfaceView.requestLayout();
            surfaceView.invalidate();
        }
        if (surfaceView.getRotation() != rotateDeg) surfaceView.setRotation(rotateDeg);
    }
    void releasePlayer() {
        ui.removeCallbacksAndMessages("prepareTimeout");
        ui.removeCallbacksAndMessages("blackWatch");
        if (player != null) {
            try { player.release(); } catch (Exception ignored) {}
            player = null; playerReady = false;
        }
    }
    void savePos() {
        try {
            if (player != null && playerReady && playing != null && !playing.demo) {
                int pos = player.getCurrentPosition();
                if (pos > 0) {
                    SharedPreferences.Editor ed = prefs.edit()
                            .putLong("pos_" + md5(playing.videoUrl), pos)
                            .putLong("time_" + md5(playing.videoUrl), System.currentTimeMillis());
                    try {
                        int dur = player.getDuration();
                        if (dur > 0) {
                            ed.putLong("dur_" + md5(playing.videoUrl), dur);
                            if (pos * 100L >= dur * 95L)
                                ed.putBoolean("watched_" + md5(playing.videoUrl), true);
                        }
                    } catch (Exception ignored) {}
                    ed.apply();
                }
            }
        } catch (Exception ignored) {}
    }
    void stopVideo() {
        savePos();
        playGen++; // invalidate pending prepare timeout / callbacks
        onlineGen++; // a resolve finishing after backing out must not play
        autoChainActive = false;
        releasePlayer();
        ui.removeCallbacks(tick);
        ui.removeCallbacksAndMessages("controls");
        ui.removeCallbacksAndMessages("panel");
        ui.removeCallbacksAndMessages("tap");
        ui.removeCallbacksAndMessages("loading");
        ui.removeCallbacksAndMessages("orientwatch");
        stopOrientListener();
        orientBtn = null; rotateBtn = null;
        ui.removeCallbacks(fitLater);
        controls = null; seekBar = null; timeTv = null; playBtn = null; fillBtn = null; speedBtn = null;
        subtitleTv = null; tipTv = null; bottomBox = null; epBtn = null; lineBtn = null;
        cues = new ArrayList<>(); sleepAtMs = 0; sleepAtEnd = false;
        fillTopBtn = null; nextBtn = null; volBtn = null; volBar = null; volPctTv = null;
        moreBtn = null; playerHint = null;
        durTimeTv = null; clockTv = null; netTv = null; battTv = null;
        cacheTv = null; codecTv = null; lockBtn = null; controlsLocked = false;
        if (discAnim != null) { discAnim.cancel(); discAnim = null; }
        discCol = null; discWrap = null; panelView = null; panelBox = null;
        loadingBox = null; loadTv = null; retryBtn = null; externalBtn = null; loadSpin = null; bufferingNow = false;
        longPressSpeed = false; ui.removeCallbacksAndMessages("longpress");
        surfaceView = null; playST = null;
        if (playSurface != null) { playSurface.release(); playSurface = null; }
        rotateDeg = 0;
        wasPlaying = false;
        if (inPlayer) exitFullscreen();
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    void handlePlayerBack() {
        if (onlineReturn != null) {
            Runnable r = onlineReturn; onlineReturn = null;
            stopVideo(); r.run(); return;
        }
        savePos();
        if (playing != null) showDetail(playing);
    }
    @Override public void onBackPressed() {
        if (splashActive) { finishSplash(); return; }
        if (panelOpen()) {
            hidePanel();
            if (playBtn != null) playBtn.requestFocus();
            return;
        }
        if (inPlayer && surfaceView != null && playing != null) {
            handlePlayerBack(); return;
        }
        if (chartDetailOpen) { chartDetailOpen = false; onlineGen++; showHome(0); return; }
        if (curTab == 4 && settingsSection != null) { settingsSection = null; showSettingsPage(); return; }
        if (curTab == 2 && onlineState == 2) { onlineGen++; showOnlineSite(null); return; }
        if (curTab == 2 && onlineState == 1) { showOnline(); return; }
        super.onBackPressed();
    }
    // ---- Remote keys (v0.4.17) ----
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        if (splashActive) {
            if (down && (code == KeyEvent.KEYCODE_DPAD_CENTER
                    || code == KeyEvent.KEYCODE_ENTER
                    || code == KeyEvent.KEYCODE_SPACE
                    || code == KeyEvent.KEYCODE_BACK)) { finishSplash(); return true; }
            return super.dispatchKeyEvent(e);
        }
        if (!inPlayer || surfaceView == null) return super.dispatchKeyEvent(e);
        boolean panelOpen = panelOpen();
        if (panelOpen && down) armPanelTimer();
        if (!down) {
            // Swallow key-up for keys we handle on down, so buttons do
            // not also fire a click on release.
            if (code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                    || code == KeyEvent.KEYCODE_MENU) return true;
            return super.dispatchKeyEvent(e);
        }
        switch (code) {
            case KeyEvent.KEYCODE_MENU:
                setControlsVisible(true);
                if (moreBtn != null) moreBtn.performClick();
                return true;
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
            case KeyEvent.KEYCODE_MEDIA_PLAY:
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
                togglePlay(); setControlsVisible(true); return true;
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                seekBy(safePos(), 30000, playerHint); setControlsVisible(true); return true;
            case KeyEvent.KEYCODE_MEDIA_REWIND:
                seekBy(safePos(), -30000, playerHint); setControlsVisible(true); return true;
            case KeyEvent.KEYCODE_MEDIA_NEXT:
                if (nextBtn != null) nextBtn.performClick(); return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_SPACE:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                if (panelOpen) return super.dispatchKeyEvent(e);
                View foc = getCurrentFocus();
                if (controlsVisible && foc instanceof Button) return super.dispatchKeyEvent(e);
                if (e.getRepeatCount() == 0) { togglePlay(); setControlsVisible(true); }
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (panelOpen || controlsVisible) return super.dispatchKeyEvent(e);
                seekBy(safePos(), code == KeyEvent.KEYCODE_DPAD_LEFT ? -10000 : 10000,
                        playerHint);
                setControlsVisible(true);
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (panelOpen || controlsVisible) return super.dispatchKeyEvent(e);
                if (audioMgr != null) {
                    audioMgr.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                            code == KeyEvent.KEYCODE_DPAD_UP
                                    ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, 0);
                    syncVolume();
                }
                setControlsVisible(true);
                return true;
            default:
                return super.dispatchKeyEvent(e);
        }
    }

    // ---------- Index cache ----------
    final Object indexSaveLock = new Object();
    List<Core.Item> pendingIndexSnap;
    boolean indexSaveRunning = false;
    /** Never serialize the whole index on the UI thread (2207 items at
     *  scan completion froze the summary). Coalesced background saves:
     *  at most one running + latest snapshot queued, throttled unless
     *  forced. Snapshot copies fields so backfill mutation can't race. */
    void saveIndex() { scheduleIndexSave(false); }
    void scheduleIndexSave(boolean force) {
        if (demoMode) return;
        List<Core.Item> snap = new ArrayList<>(items.size());
        for (Core.Item it : items) snap.add(copyItem(it));
        synchronized (indexSaveLock) {
            long now = System.currentTimeMillis();
            if (!force && !indexSaveRunning
                    && now - lastIndexSaveAt < 10000
                    && pendingIndexSnap == null) {
                pendingIndexSnap = snap;
                ui.postDelayed(() -> scheduleIndexSave(true), 10000);
                return;
            }
            pendingIndexSnap = snap;
            if (indexSaveRunning) return;
            indexSaveRunning = true;
        }
        indexPool.execute(() -> {
            while (true) {
                List<Core.Item> cur;
                synchronized (indexSaveLock) {
                    cur = pendingIndexSnap;
                    pendingIndexSnap = null;
                    if (cur == null) { indexSaveRunning = false; return; }
                    lastIndexSaveAt = System.currentTimeMillis();
                }
                saveIndexSnapshot(cur);
            }
        });
    }
    /** Whole-index JSON via temp file + rename, so a kill mid-write on a
     *  10000-item library can't corrupt the previous index. Callers on
     *  hot paths pass a snapshot and run this off the UI thread. */
    void saveIndexSnapshot(List<Core.Item> snap) {
        synchronized (indexSaveLock) {
        try {
            JSONArray arr = new JSONArray();
            for (Core.Item it : snap) {
                JSONObject o = new JSONObject();
                o.put("t", it.title); o.put("y", it.year); o.put("p", it.plot);
                o.put("c", it.category); o.put("v", it.videoUrl); o.put("po", it.posterUrl);
                o.put("bd", it.backdropUrl); o.put("lg", it.logoUrl);
                o.put("f", it.fileName); o.put("m", it.modified); o.put("n", it.nfoUrl);
                o.put("si", it.srcId); o.put("sn", it.srcName); o.put("z", it.size);
                o.put("ac", it.actors); o.put("ge", it.genres);
                o.put("ra", it.rating); o.put("rt", it.runtime);
                o.put("su", it.subtitleUrl); o.put("sun", it.subtitleName);
                o.put("nc", it.nfoChecked);
                o.put("nz", it.nfoSize); o.put("nm", it.nfoModified);
                arr.put(o);
            }
            File tmp = new File(getFilesDir(), "index.json.tmp");
            FileOutputStream fos = new FileOutputStream(tmp);
            fos.write(arr.toString().getBytes(StandardCharsets.UTF_8)); fos.close();
            if (!tmp.renameTo(new File(getFilesDir(), "index.json")))
                tmp.delete();
        } catch (Exception ignored) {}
        }
    }
    void loadIndex() {
        try {
            File f = new File(getFilesDir(), "index.json");
            if (!f.exists()) return;
            String s = readAll(new FileInputStream(f), 64_000_000);
            JSONArray arr = new JSONArray(s);
            items = new ArrayList<>();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Core.Item it = new Core.Item();
                it.title = o.optString("t"); it.year = o.optString("y"); it.plot = o.optString("p");
                it.category = o.optString("c", "未分类"); it.videoUrl = o.optString("v");
                it.posterUrl = o.optString("po"); it.fileName = o.optString("f");
                it.backdropUrl = o.optString("bd"); it.logoUrl = o.optString("lg");
                it.modified = o.optLong("m"); it.nfoUrl = o.optString("n");
                it.srcId = o.optString("si"); it.srcName = o.optString("sn"); it.size = o.optLong("z");
                it.actors = o.optString("ac"); it.genres = o.optString("ge");
                it.rating = o.optString("ra"); it.runtime = o.optString("rt");
                it.subtitleUrl = o.optString("su"); it.subtitleName = o.optString("sun");
                it.nfoChecked = o.optBoolean("nc");
                it.nfoSize = o.optLong("nz"); it.nfoModified = o.optLong("nm");
                items.add(it);
            }
        } catch (Exception ignored) { items = new ArrayList<>(); }
    }
    // ---------- Online sources (v0.5.0) ----------
    // TVBox type0(XML)/type1(JSON) collection APIs run natively.
    // CatPaw JS / py / jar spiders (type3) have no local runtime here;
    // they go through a user-run CatPawOpen / drpy-node style service.
    // Nothing is built in: all addresses are typed in by the user.
    String httpGetText(String url) throws Exception {
        return httpGetText(url, null);
    }
    String httpGetConfig(String url) throws Exception {
        Map<String, String> h = new HashMap<>();
        h.put("User-Agent", "okhttp/4.9.1");
        return httpGetText(url, h);
    }
    String httpGetText(String url, Map<String, String> hdrs) throws Exception {
        return httpGetFollowing(url, hdrs, 0);
    }
    String httpGetTextTimeout(String url, int timeoutMs) throws Exception {
        return httpGetFollowing(url, null, timeoutMs);
    }
    /** Manual redirect following (<=5 hops): HttpURLConnection alone
     *  stops at http->https 302s like 嗷呜 /tv -> PNG config. */
    String httpGetFollowing(String url, Map<String, String> hdrs,
                            int timeoutMs) throws Exception {
        Online.Resp r = Online.fetchFollowing(u -> {
            HttpURLConnection c = conn(u, "GET", null);
            c.setInstanceFollowRedirects(false);
            if (timeoutMs > 0) {
                c.setConnectTimeout(timeoutMs);
                c.setReadTimeout(timeoutMs);
            }
            c.setRequestProperty("User-Agent",
                    "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36");
            if (hdrs != null)
                for (Map.Entry<String, String> e : hdrs.entrySet())
                    c.setRequestProperty(e.getKey(), e.getValue());
            Online.Resp resp = new Online.Resp();
            resp.code = c.getResponseCode();
            String loc = c.getHeaderField("Location");
            resp.location = loc == null ? "" : loc;
            if (resp.code >= 200 && resp.code < 300)
                resp.bytes = readAll(c.getInputStream(), 8_000_000)
                        .getBytes(StandardCharsets.UTF_8);
            return resp;
        }, url, 5);
        return r.body();
    }
    // ---------- Source health (v0.7.32) ----------
    String healthKey(Online.Site s) {
        String cfg = prefs.getString("online_config_current",
                prefs.getString("online_tvbox_url", ""));
        return cfg + "|" + s.key;
    }
    Map<String, Online.Health> healthMap() {
        return Online.healthMapDecode(prefs.getString("srcHealth", ""));
    }
    void saveHealth(Map<String, Online.Health> map) {
        prefs.edit().putString("srcHealth",
                Online.healthMapEncode(map)).apply();
    }
    /** explicit=true (测源): one failure marks dead, success revives.
     *  Aggregate search failures only count; two in a row mark dead. */
    void recordHealth(Online.Site s, boolean ok, long ms,
                      String reason, boolean explicit) {
        synchronized (healthLock) {
            Map<String, Online.Health> map = healthMap();
            String k = healthKey(s);
            Online.Health h = map.get(k);
            if (h == null) h = new Online.Health();
            h.at = System.currentTimeMillis();
            if (ok) {
                h.state = Online.HEALTH_OK; h.ms = ms;
                h.fails = 0; h.reason = "";
            } else {
                h.fails++;
                h.reason = Online.healthReason(reason);
                if (explicit || h.fails >= 2)
                    h.state = Online.HEALTH_DEAD;
            }
            map.put(k, h);
            saveHealth(map);
        }
    }
    ScrollView onlineScroll(LinearLayout root) {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        onlineSv = sv;
        sv.setOnScrollChangeListener((v, x, y, ox, oy) -> {
            if (onlineState == 0) onlineScrollY = y;
            scheduleRefill(200);
        });
        sv.addView(root);
        if (onlineState == 0 && onlineScrollY > 0)
            sv.post(() -> sv.scrollTo(0, onlineScrollY));
        return sv;
    }
    /** Runtime status (v0.7.18, Koreplay-style runtime layer):
     *  which local runtimes exist and how loaded sources split. */
    LinearLayout runtimeCard() {
        LinearLayout card = cardBox();
        card.addView(sectionTitle("运行时"));
        int py = 0, js = 0, jar = 0, other = 0;
        for (Online.Site s : onlineSites) {
            if (s.isPy()) py++; else if (s.isJs()) js++;
            else if (s.type == 3) jar++; else other++;
        }
        String counts = onlineSites.isEmpty() ? "还没加载配置"
                : "已加载源：采集/服务 " + other + " · py " + py
                + " · 猫源JS " + js + " · jar " + jar;
        card.addView(tv((Plugin.runtimeEnabled(Plugin.ID_PY) ? "●" : "○")
                + " Python 3.11 运行时：py 源本地运行"
                + (Plugin.runtimeEnabled(Plugin.ID_PY) ? "" : "（已停用）") + "\n"
                + (Plugin.runtimeEnabled(Plugin.ID_JS) ? "●" : "○")
                + " QuickJS 运行时：猫源 JS / drpy 规则本地运行"
                + (Plugin.runtimeEnabled(Plugin.ID_JS) ? "" : "（已停用）") + "\n"
                + (Plugin.runtimeEnabled(Plugin.ID_JAR) ? "●" : "○")
                + " jar 蜘蛛运行时：csp_ 蜘蛛本地运行"
                + (Plugin.runtimeEnabled(Plugin.ID_JAR) ? "" : "（已停用）")
                + "\n" + counts,
                T_SMALL, SUB));
        Button clear = btn("清 JS / jar 源缓存（下次进源重新下载）");
        clear.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H)));
        clear.setOnClickListener(v -> {
            JsSpider.releaseCache();
            JarSpider.releaseCache();
            try {
                for (String dn : new String[]{"jsspiders", "jarspiders"}) {
                    File dir = new File(getFilesDir(), dn);
                    File[] fs = dir.listFiles();
                    if (fs != null) for (File f : fs) {
                        f.setWritable(true);
                        f.delete();
                    }
                }
            } catch (Exception ignored) {}
            toast("JS / jar 源缓存已清");
        });
        card.addView(clear);
        return card;
    }

    // ---------- saved TVBox configs (v0.7.20) ----------
    List<Online.ConfigEntry> savedConfigs() {
        return Online.parseConfigs(prefs.getString("online_configs", ""),
                prefs.getString("online_tvbox_url", ""));
    }
    void persistConfigs(List<Online.ConfigEntry> list, String curUrl) {
        prefs.edit()
                .putString("online_configs", Online.serializeConfigs(list))
                .putString("online_config_current", curUrl == null ? "" : curUrl)
                .putString("online_tvbox_url", curUrl == null ? "" : curUrl)
                .apply();
    }
    /** Load a config; only a VALID one (parses to sources) becomes
     *  current. Invalid configs never steal the current slot. */
    void loadConfig(Online.ConfigEntry entry, TextView status) {
        List<Online.ConfigEntry> list = savedConfigs();
        Online.upsertConfig(list, entry.name, entry.url);
        Online.ConfigEntry cur = Online.currentConfig(list,
                prefs.getString("online_config_current", ""));
        persistConfigs(list, cur == null ? "" : cur.url);
        if (Online.isCatPawInterface(entry.url)) {
            // Kept in the saved list for later; never run as drpy.
            if (status != null) status.setText("「" + entry.name + "」"
                    + Online.CATPAW_MSG);
            toast(Online.CATPAW_MSG);
            return;
        }
        if (status != null) status.setText("正在加载「" + entry.name + "」…");
        int gen = ++onlineGen;
        pool.execute(() -> {
            try {
                String json = httpGetConfig(entry.url);
                List<Online.Site> sites = Online.parseTvBoxConfig(json);
                List<Online.Parse> parses = Online.parseParses(json);
                ui.post(() -> {
                    if (gen != onlineGen) return;
                    if (sites.isEmpty()) {
                        if (status != null) status.setText(
                                Online.configErrorText(entry.name, json));
                    } else {
                        onlineSites = sites;
                        onlineParses = parses;
                        persistConfigs(savedConfigs(), entry.url);
                        toast("已切换「" + entry.name + "」· " + sites.size() + " 个源");
                        showOnline();
                    }
                });
            } catch (Exception e) {
                ui.post(() -> { if (gen == onlineGen && status != null)
                    status.setText("「" + entry.name + "」加载失败：" + e.getMessage()
                            + "（未设为当前）"); });
            }
        });
    }
    /** Default entry: try current first, then the rest in saved
     *  order; first config that parses to sources wins and becomes
     *  current. No manual picking needed. */
    void autoLoadFirstValidConfig(TextView status) {
        autoLoadFirstValidConfig(status, null, null);
    }
    void autoLoadFirstValidConfig(TextView status, Runnable onLoaded,
                                  Runnable onFail) {
        List<Online.ConfigEntry> list = savedConfigs();
        if (list.isEmpty()) return;
        Online.ConfigEntry cur = Online.currentConfig(list,
                prefs.getString("online_config_current",
                        prefs.getString("online_tvbox_url", "")));
        List<Online.ConfigEntry> order = new ArrayList<>();
        if (cur != null) order.add(cur);
        for (Online.ConfigEntry e : list)
            if (cur == null || !e.url.equals(cur.url)) order.add(e);
        int gen = ++onlineGen;
        pool.execute(() -> {
            StringBuilder fails = new StringBuilder();
            for (Online.ConfigEntry e : order) {
                if (Online.isCatPawInterface(e.url)) {
                    fails.append("「").append(e.name)
                            .append("」是猫源接口，本地跑不了；");
                    continue;
                }
                try {
                    ui.post(() -> { if (gen == onlineGen && status != null
                            && status.isAttachedToWindow())
                        status.setText("正在自动加载「" + e.name + "」…"); });
                    String json = httpGetConfig(e.url);
                    List<Online.Site> sites = Online.parseTvBoxConfig(json);
                    if (sites.isEmpty()) {
                        fails.append(Online.configErrorText(e.name, json))
                                .append("；");
                        continue;
                    }
                    List<Online.Parse> parses = Online.parseParses(json);
                    ui.post(() -> {
                        if (gen != onlineGen) return;
                        onlineSites = sites;
                        onlineParses = parses;
                        persistConfigs(savedConfigs(), e.url);
                        toast("已自动加载「" + e.name + "」· "
                                + sites.size() + " 个源");
                        if (onLoaded != null) onLoaded.run();
                        else showOnline();
                    });
                    return;
                } catch (Exception ex) {
                    fails.append("「").append(e.name).append("」")
                            .append(ex.getMessage()).append("；");
                }
            }
            ui.post(() -> { if (gen != onlineGen) return;
                if (status != null && status.isAttachedToWindow())
                    status.setText("配置都没加载出来：" + fails
                            + "点下面配置条目重试，或检查网络。");
                if (onFail != null) onFail.run(); });
        });
    }
    void renameConfig(Online.ConfigEntry entry) {
        EditText f = field("配置名称", entry.name, false);
        new AlertDialog.Builder(this)
                .setTitle("改名")
                .setView(f)
                .setPositiveButton("保存", (d, w) -> {
                    String n = f.getText().toString().trim();
                    if (n.isEmpty()) { toast("名称不能为空"); return; }
                    List<Online.ConfigEntry> list = savedConfigs();
                    Online.upsertConfig(list, n, entry.url);
                    Online.ConfigEntry cur = Online.currentConfig(list,
                            prefs.getString("online_config_current", ""));
                    persistConfigs(list, cur == null ? "" : cur.url);
                    showOnline();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    interface AggCb {
        /** Current best hit changed (ranked first so far). */
        void first(Online.Site s, Online.Vod v);
        void progress(int done, int total);
        void done(int total);
    }
    /** Aggregate search: every supported source, results grouped by
     *  source as they land. Click a result -> that source's detail. */
    void showAggregateSearch(String keyword, List<Online.Site> singles) {
        stopVideo();
        chartDetailOpen = false;
        onlineState = 0;
        LinearLayout root = col();
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = tv("‹ 在线", 18, ACC);
        back.setPadding(dp(6), dp(8), dp(12), dp(8));
        back.setFocusable(true);
        back.setOnClickListener(v -> { onlineGen++; showOnline(); });
        head.addView(back);
        TextView h = tv("聚合搜索「" + keyword + "」", 20, TXT);
        h.getPaint().setFakeBoldText(true);
        h.setSingleLine(true);
        h.setEllipsize(android.text.TextUtils.TruncateAt.END);
        head.addView(h, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(head);
        TextView status = tv("正在搜全部源…", T_SMALL, SUB);
        root.addView(status);
        LinearLayout results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        root.addView(results);
        setContentView(withNav(onlineScroll(root), 2));
        runAggregateSearch(keyword, "", singles, status, results, null,
                null);
    }
    /**
     * Shared aggregate runner (online page + chart/online detail),
     * v0.7.32: known-dead sources skipped, known-good fastest first,
     * 6-way concurrent (spider calls serialised), each source keeps
     * only its best match, hits stream in ranked (exact title+year
     * first) as compact rows — no per-source group headers.
     */
    void runAggregateSearch(String keyword, List<Online.Site> singles,
                            TextView status, LinearLayout results,
                            AggCb cb) {
        runAggregateSearch(keyword, "", singles, status, results, cb,
                null);
    }
    void runAggregateSearch(String keyword, String year,
                            List<Online.Site> singles, TextView status,
                            LinearLayout results, AggCb cb,
                            String excludeKey) {
        List<Online.Site> cand = new ArrayList<>();
        for (Online.Site s : singles)
            if (s.supported() && !s.key.equals(excludeKey)) cand.add(s);
        for (Online.Site s : onlineSites)
            if (s.supported() && !s.key.equals(excludeKey)) cand.add(s);
        Map<String, Online.Health> health = healthMap();
        List<Online.Site> all = Online.aggOrder(cand, health,
                this::healthKey);
        final int skippedDead = cand.size() - all.size();
        aggQueue = new ArrayList<>();
        aggQueueTitle = keyword;
        status.setText("正在搜 " + all.size() + " 个源…"
                + (skippedDead > 0
                    ? "（跳过 " + skippedDead + " 个已知失效）" : ""));
        if (cb != null) cb.progress(0, all.size());
        final int gen = ++onlineGen;
        final List<Online.AggHit> hits =
                Collections.synchronizedList(new ArrayList<>());
        final java.util.concurrent.atomic.AtomicInteger done =
                new java.util.concurrent.atomic.AtomicInteger(0);
        final String[] bestKey = {""};
        pool.execute(() -> {
            java.util.concurrent.ExecutorService ex =
                    java.util.concurrent.Executors.newFixedThreadPool(6);
            java.util.concurrent.CountDownLatch latch =
                    new java.util.concurrent.CountDownLatch(all.size());
            for (Online.Site s : all) ex.execute(() -> {
                long t0 = System.currentTimeMillis();
                List<Online.Vod> vods = new ArrayList<>();
                String err = null;
                try {
                    String body;
                    if (s.isLocalSpider()) {
                        body = spiderCall(s, "search",
                                "{\"key\":" + org.json.JSONObject.quote(keyword)
                                        + ",\"pg\":1}");
                    } else {
                        body = httpGetTextTimeout(
                                Online.searchUrl(s, keyword, 1), 10000);
                    }
                    vods = parseOnlineBody(s, body).vods;
                } catch (Exception e) {
                    err = String.valueOf(e.getMessage());
                }
                long ms = System.currentTimeMillis() - t0;
                recordHealth(s, err == null, ms, err, false);
                Online.Vod best = err == null
                        ? Online.bestVod(keyword, year, vods) : null;
                if (best != null) hits.add(new Online.AggHit(s, best,
                        Online.matchRank(keyword, year, best), ms));
                int d = done.incrementAndGet();
                latch.countDown();
                ui.post(() -> {
                    if (gen != onlineGen) return;
                    List<Online.AggHit> sorted;
                    synchronized (hits) {
                        sorted = new ArrayList<>(hits);
                    }
                    Online.sortAggHits(sorted);
                    aggQueue = sorted;
                    status.setText(d < all.size()
                            ? "已搜 " + d + "/" + all.size() + " 个源 · "
                                    + sorted.size() + " 个源有结果"
                                    + (skippedDead > 0 ? " · 跳过失效 "
                                            + skippedDead : "")
                            : "搜完了：" + sorted.size() + "/" + all.size()
                                    + " 个源有结果"
                                    + (sorted.isEmpty()
                                        ? "，换个片名试" : ""));
                    if (cb != null) cb.progress(d, all.size());
                    renderAggHits(results, sorted);
                    if (cb != null && !sorted.isEmpty()) {
                        Online.AggHit top = sorted.get(0);
                        String k = top.site.key + "|" + top.vod.id;
                        if (!k.equals(bestKey[0])) {
                            bestKey[0] = k;
                            cb.first(top.site, top.vod);
                        }
                    }
                });
            });
            try { latch.await(180, java.util.concurrent.TimeUnit.SECONDS); }
            catch (Exception ignored) {}
            ex.shutdownNow();
            if (cb != null) ui.post(() -> {
                if (gen == onlineGen) cb.done(hits.size());
            });
        });
    }
    /** Compact aggregate rows: poster + 片名 / 源名·年份·备注. */
    void renderAggHits(LinearLayout results, List<Online.AggHit> sorted) {
        results.removeAllViews();
        for (Online.AggHit hit : sorted) {
            Online.Site s = hit.site; Online.Vod vod = hit.vod;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(6), dp(6), dp(6), dp(6));
            row.setBackground(strokeBg(CARD, CARD_LINE, 16));
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            Core.Item pit = new Core.Item();
            pit.title = vod.name; pit.posterUrl = vod.pic;
            pit.srcId = "online"; pit.srcName = s.name;
            pit.posterReferer = Online.origin(s.api);
            row.addView(iv, new LinearLayout.LayoutParams(dp(44), dp(62)));
            loadPoster(pit, iv);
            LinearLayout tx = new LinearLayout(this);
            tx.setOrientation(LinearLayout.VERTICAL);
            tx.setPadding(dp(12), 0, 0, 0);
            TextView nm = tv(vod.name, T_BODY, TXT);
            nm.setSingleLine(true);
            nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tx.addView(nm);
            StringBuilder sub = new StringBuilder(s.name);
            if (!vod.year.isEmpty()) sub.append(" · ").append(vod.year);
            if (!vod.remarks.isEmpty())
                sub.append(" · ").append(vod.remarks);
            TextView subTv = tv(sub.toString(), T_SMALL, SUB);
            subTv.setSingleLine(true);
            subTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tx.addView(subTv);
            row.addView(tx, new LinearLayout.LayoutParams(0, -2, 1));
            row.setFocusable(true);
            row.setContentDescription(s.name + " " + vod.name);
            row.setOnClickListener(v -> {
                onlineGen++;
                chartDetailOpen = false;
                curTab = 2;
                onlineSite = s;
                fetchOnlineDetail(s, vod);
            });
            LinearLayout.LayoutParams rlp =
                    new LinearLayout.LayoutParams(-1, -2);
            rlp.setMargins(0, dp(4), 0, dp(4));
            results.addView(row, rlp);
        }
    }
    /**
     * One-tap play from aggregate results: fetch the hit's detail and
     * play its first (or same-named) episode directly. Candidates
     * stay queued so a dead line auto-switches to the next source.
     */
    void playAggQueueFrom(int idx) {
        if (idx < 0 || idx >= aggQueue.size()) return;
        Online.AggHit hit = aggQueue.get(idx);
        String key = "agg|" + hit.site.key + "|" + hit.vod.id;
        if (autoTried.contains(key)) { playAggQueueFrom(idx + 1); return; }
        autoTried.add(key);
        chartDetailOpen = false;
        curTab = 2;
        onlineSite = hit.site;
        toast("正在打开「" + hit.site.name + "」的播放地址…");
        int gen = ++onlineGen;
        pool.execute(() -> {
            Online.Vod full = hit.vod;
            try {
                if (full.playUrl.isEmpty()) {
                    String body;
                    if (hit.site.isLocalSpider()) {
                        body = spiderCall(hit.site, "detail",
                                "{\"id\":" + org.json.JSONObject.quote(full.id)
                                        + "}");
                    } else {
                        body = httpGetTextTimeout(
                                Online.detailUrl(hit.site, full.id), 15000);
                    }
                    Online.Page pg = parseOnlineBody(hit.site, body);
                    if (!pg.vods.isEmpty()) {
                        String pic = full.pic;
                        full = pg.vods.get(0);
                        if (!pic.isEmpty() && full.pic.isEmpty())
                            full.pic = pic;
                    }
                }
            } catch (Exception ignored) {}
            final Online.Vod fFull = full;
            ui.post(() -> {
                if (gen != onlineGen) return;
                List<Online.Line> lines = Online.parsePlayLines(
                        fFull.playFrom, fFull.playUrl);
                Online.Line pickLine = null; Online.Episode pickEp = null;
                for (Online.Line l : lines)
                    for (Online.Episode e : l.episodes)
                        if (curOnlineEp != null
                                && e.name.equals(curOnlineEp)) {
                            pickLine = l; pickEp = e; break;
                        }
                if (pickEp == null && !lines.isEmpty()
                        && !lines.get(0).episodes.isEmpty()) {
                    pickLine = lines.get(0);
                    pickEp = pickLine.episodes.get(0);
                }
                if (pickEp == null) {
                    toast("「" + hit.site.name
                            + "」没给出播放地址，换下一个源…");
                    if (idx + 1 < aggQueue.size()) playAggQueueFrom(idx + 1);
                    else showOnlineDetail(hit.site, fFull, 0);
                    return;
                }
                autoChainActive = true;
                onlineAutoPending = true; // keep tried-set across play
                playOnline(hit.site, fFull, pickLine, pickEp);
            });
        });
    }
    /**
     * 测源 (v0.7.32): probe every source of the current config,
     * 4-way concurrent, 8s per source. Verdict: request succeeds and
     * parses to categories/vods (or a recognisable list body) = 通;
     * timeout / HTTP error / unreachable / web page = 失效 with a
     * human reason. Results persist per config+source key; a later
     * pass revives a dead source. Nothing is deleted.
     */
    void testAllSources(TextView statusTv) {
        if (healthTesting) return;
        List<Online.Site> sites = new ArrayList<>();
        for (Online.Site s : onlineSites) if (s.supported()) sites.add(s);
        if (sites.isEmpty()) { toast("当前配置没有可测的源"); return; }
        healthTesting = true;
        healthSummaryText = "正在测 " + sites.size() + " 个源…";
        if (statusTv != null) statusTv.setText(healthSummaryText);
        pool.execute(() -> {
            java.util.concurrent.ExecutorService ex =
                    java.util.concurrent.Executors.newFixedThreadPool(4);
            java.util.concurrent.CountDownLatch latch =
                    new java.util.concurrent.CountDownLatch(sites.size());
            java.util.concurrent.atomic.AtomicInteger done =
                    new java.util.concurrent.atomic.AtomicInteger(0);
            for (Online.Site s : sites) ex.execute(() -> {
                long t0 = System.currentTimeMillis();
                String err = null;
                try {
                    String body;
                    if (s.isLocalSpider()) {
                        java.util.concurrent.ExecutorService one =
                                java.util.concurrent.Executors
                                        .newSingleThreadExecutor();
                        java.util.concurrent.Future<String> f =
                                one.submit(() -> spiderCall(s, "home", "{}"));
                        one.shutdown();
                        try {
                            body = f.get(8,
                                    java.util.concurrent.TimeUnit.SECONDS);
                        } catch (java.util.concurrent.TimeoutException te) {
                            throw new Exception("timeout");
                        }
                    } else {
                        body = httpGetTextTimeout(
                                Online.searchUrl(s, "电影", 1), 8000);
                    }
                    Online.Page pg = parseOnlineBody(s, body);
                    if (pg.cats.isEmpty() && pg.vods.isEmpty()
                            && Online.configBodyKind(body).equals("html"))
                        err = "返回的是网页，不是源数据";
                } catch (Exception e) {
                    err = String.valueOf(e.getMessage());
                    if (e.getCause() != null
                            && (err == null || err.equals("null")))
                        err = String.valueOf(e.getCause().getMessage());
                }
                long ms = System.currentTimeMillis() - t0;
                recordHealth(s, err == null, ms, err, true);
                int d = done.incrementAndGet();
                latch.countDown();
                ui.post(() -> {
                    healthSummaryText = "测源中… 已测 " + d + "/"
                            + sites.size();
                    if (statusTv != null && statusTv.isAttachedToWindow())
                        statusTv.setText(healthSummaryText);
                });
            });
            try { latch.await(300, java.util.concurrent.TimeUnit.SECONDS); }
            catch (Exception ignored) {}
            ex.shutdownNow();
            ui.post(() -> {
                healthTesting = false;
                int[] hc = Online.healthCounts(onlineSites, healthMap(),
                        this::healthKey);
                healthSummaryText = Online.healthSummary(
                        onlineSites.size(), hc[0], hc[1])
                        + (hc[2] > 0 ? "，未测 " + hc[2] : "")
                        + "。聚合搜会自动跳过失效源。";
                toast(healthSummaryText);
                if (curTab == 2 && onlineState == 0) showOnline();
            });
        });
    }
    void showOnline() {
        stopVideo();
        onlineState = 0;
        onlineSite = null;
        LinearLayout root = col();
        root.addView(sectionTitle("◎ 在线"));
        // v0.7.27 分区: 源列表(常用)在前, 配置/运行时/添加/服务在后
        LinearLayout secSources = new LinearLayout(this);
        secSources.setOrientation(LinearLayout.VERTICAL);
        View runtimeView = null; View configBox = null;
        View singleBox = null; View svcBox = null;
        TextView tip = tv("TVBox 配置里的 JSON/XML 采集源、type4 服务源、py 源、猫源 JS、jar 蜘蛛都可直接用"
                + "（py / JS / jar 三层运行时都在应用内本地跑）；"
                + "地址都由你自己填，应用不内置任何片源；"
                + "py/JS/jar 源是你自己加的代码，会在应用内执行，只加你信得过的源。", T_SMALL, SUB);
        tip.setPadding(dp(2), dp(2), dp(2), dp(8));
        runtimeView = runtimeCard();

        LinearLayout box = cardBox();
        box.addView(sectionTitle("TVBox 配置（可加多个，点条目切换）"));
        List<Online.ConfigEntry> configs = savedConfigs();
        Online.ConfigEntry curCfg = Online.currentConfig(configs,
                prefs.getString("online_config_current",
                        prefs.getString("online_tvbox_url", "")));
        TextView cfgStatus = tv(onlineSites.isEmpty() ? "" :
                "当前「" + (curCfg == null ? "" : curCfg.name) + "」已加载 "
                + onlineSites.size() + " 个源", T_SMALL, SUB);
        if (configs.isEmpty()) {
            box.addView(tv("还没加配置，在下面填 URL 添加第一个。", T_SMALL, SUB));
        }
        for (Online.ConfigEntry e : configs) {
            boolean isCur = curCfg != null && curCfg.url.equals(e.url);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            Button b = btn((isCur ? "● 当前 · " : "○ ") + e.name);
            b.setLayoutParams(new LinearLayout.LayoutParams(0, dp(BTN_H), 1));
            b.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            b.setPadding(dp(14), dp(4), dp(14), dp(4));
            b.setOnClickListener(v -> loadConfig(e, cfgStatus));
            Button ren = btn("改名");
            ren.setLayoutParams(new LinearLayout.LayoutParams(dp(72), dp(BTN_H)));
            ren.setOnClickListener(v -> renameConfig(e));
            Button del = btn("删除");
            del.setLayoutParams(new LinearLayout.LayoutParams(dp(72), dp(BTN_H)));
            del.setOnClickListener(v -> {
                List<Online.ConfigEntry> list = savedConfigs();
                list.removeIf(x -> x.url.equals(e.url));
                Online.ConfigEntry cur = Online.currentConfig(list,
                        prefs.getString("online_config_current", ""));
                boolean wasCur = curCfg != null && curCfg.url.equals(e.url);
                persistConfigs(list, cur == null ? "" : cur.url);
                toast("已删除「" + e.name + "」");
                if (wasCur && cur != null) loadConfig(cur, cfgStatus);
                else if (wasCur) { onlineSites = new ArrayList<>();
                    onlineParses = new ArrayList<>(); showOnline(); }
                else showOnline();
            });
            row.addView(b); row.addView(ren); row.addView(del);
            box.addView(row);
            TextView u = tv(e.url, T_CAPTION, SUB);
            u.setPadding(dp(14), 0, dp(14), dp(6));
            box.addView(u);
        }
        EditText cfgNameField = field("名称（可空，自动取域名）", "", false);
        box.addView(cfgNameField);
        EditText cfgField = field("配置 URL（http…/xxx.json）", "", false);
        box.addView(cfgField);
        Button load = btnPrimary("添加并切换到这个配置");
        load.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H_PRIMARY)));
        load.setOnClickListener(v -> {
            String url = cfgField.getText().toString().trim();
            if (!url.startsWith("http")) { toast("先填配置 URL"); return; }
            String name = cfgNameField.getText().toString().trim();
            List<Online.ConfigEntry> list = savedConfigs();
            int idx = Online.upsertConfig(list, name, url);
            loadConfig(list.get(idx), cfgStatus);
        });
        box.addView(load);
        box.addView(cfgStatus);
        configBox = box;

        // Single .py source added by hand (saved locally, deletable).
        LinearLayout single = cardBox();
        single.addView(sectionTitle("单独添加 py / JS 源"));
        EditText pyUrlField = field("py / JS 源链接（http….py 或 ….js）", "", false);
        single.addView(pyUrlField);
        EditText pyNameField = field("名称（可空，自动取文件名）", "", false);
        single.addView(pyNameField);
        Button addPy = btnPrimary("添加 py / JS 源");
        addPy.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H_PRIMARY)));
        addPy.setOnClickListener(v -> {
            String url = pyUrlField.getText().toString().trim();
            String name = pyNameField.getText().toString().trim();
            String lowUrl = url.toLowerCase();
            if (!url.startsWith("http") || !(lowUrl.contains(".py") || lowUrl.contains(".js"))) {
                toast("先填 .py 或 .js 源链接"); return;
            }
            if (Online.isCatPawInterface(url)) {
                List<Online.ConfigEntry> list = savedConfigs();
                Online.upsertConfig(list, name, url);
                Online.ConfigEntry cur = Online.currentConfig(list,
                        prefs.getString("online_config_current", ""));
                persistConfigs(list, cur == null ? "" : cur.url);
                toast(Online.CATPAW_MSG);
                showOnline();
                return;
            }
            if (name.isEmpty()) name = Online.pyNameFromUrl(url);
            List<Online.Site> cur = Online.parseSinglePy(
                    prefs.getString("online_single_py", "[]"));
            for (Online.Site x : cur)
                if (x.api.equals(url)) { toast("这个源已经加过了"); return; }
            try {
                org.json.JSONArray arr = new org.json.JSONArray(
                        prefs.getString("online_single_py", "[]"));
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("name", name); o.put("url", url);
                arr.put(o);
                prefs.edit().putString("online_single_py", arr.toString()).apply();
            } catch (Exception e) { toast("保存失败：" + e.getMessage()); return; }
            toast("已添加「" + name + "」");
            showOnline();
        });
        single.addView(addPy);
        singleBox = single;

        List<Online.Site> singles = Online.parseSinglePy(
                prefs.getString("online_single_py", "[]"));
        if (!onlineSites.isEmpty() || !singles.isEmpty()) {
            LinearLayout aggRow = new LinearLayout(this);
            aggRow.setOrientation(LinearLayout.HORIZONTAL);
            EditText aggField = field("聚合搜索：搜全部源",
                    pendingSearchTitle, false);
            aggRow.addView(aggField, new LinearLayout.LayoutParams(0, dp(FIELD_H), 1));
            Button aggBtn = btnPrimary("聚合搜");
            aggBtn.setLayoutParams(new LinearLayout.LayoutParams(dp(96), dp(FIELD_H)));
            aggBtn.setOnClickListener(v -> {
                String kw = aggField.getText().toString().trim();
                if (kw.isEmpty()) { toast("先填片名"); return; }
                showAggregateSearch(kw, singles);
            });
            aggField.setOnEditorActionListener((v, a, e) -> {
                String kw = aggField.getText().toString().trim();
                if (!kw.isEmpty()) showAggregateSearch(kw, singles);
                return true;
            });
            aggRow.addView(aggBtn);
            secSources.addView(aggRow);
        }
        if (!singles.isEmpty()) {
            secSources.addView(sectionTitle("我添加的 py / JS 源（" + singles.size() + "）"));
            for (Online.Site s : singles) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                Button b = btn(s.name + " · " + s.kindLabel());
                b.setLayoutParams(new LinearLayout.LayoutParams(0, dp(BTN_H), 1));
                b.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
                b.setPadding(dp(14), dp(4), dp(14), dp(4));
                b.setOnClickListener(v -> {
                    onlineSite = s; onlineCatId = "";
                    onlineKeyword = pendingSearchTitle; pendingSearchTitle = "";
                    onlinePage = 1; onlineCats = recallCats(s);
                    showOnlineSite(null);
                    fetchOnlineList();
                });
                Button del = btn("删除");
                del.setLayoutParams(new LinearLayout.LayoutParams(dp(84), dp(BTN_H)));
                del.setOnClickListener(v -> {
                    try {
                        org.json.JSONArray arr = new org.json.JSONArray(
                                prefs.getString("online_single_py", "[]"));
                        org.json.JSONArray kept = new org.json.JSONArray();
                        for (int i = 0; i < arr.length(); i++) {
                            org.json.JSONObject o = arr.optJSONObject(i);
                            if (o != null && !s.api.equals(o.optString("url")))
                                kept.put(o);
                        }
                        prefs.edit().putString("online_single_py", kept.toString()).apply();
                    } catch (Exception ignored) {}
                    toast("已删除「" + s.name + "」");
                    showOnline();
                });
                row.addView(b);
                row.addView(del);
                secSources.addView(row);
            }
        }

        if (!onlineSites.isEmpty()) {
            secSources.addView(sectionTitle("源列表（" + onlineSites.size() + "）"));
            // v0.7.32 source health: 测源 + filter + summary.
            Map<String, Online.Health> health = healthMap();
            int[] hc = Online.healthCounts(onlineSites, health,
                    this::healthKey);
            TextView healthTv = tv(healthSummaryText.isEmpty()
                    ? Online.healthSummary(onlineSites.size(), hc[0], hc[1])
                            + (hc[2] > 0 ? "，未测 " + hc[2] : "")
                    : healthSummaryText, T_SMALL, SUB);
            healthTv.setPadding(dp(2), dp(2), dp(2), dp(6));
            LinearLayout healthRow = new LinearLayout(this);
            healthRow.setOrientation(LinearLayout.HORIZONTAL);
            Button testBtn = btnPrimary(healthTesting
                    ? "测源中…" : "测源（全部 " + onlineSites.size() + " 个）");
            testBtn.setLayoutParams(new LinearLayout.LayoutParams(
                    0, dp(BTN_H_PRIMARY), 1));
            testBtn.setEnabled(!healthTesting);
            testBtn.setOnClickListener(v -> testAllSources(healthTv));
            healthRow.addView(testBtn);
            String[] filters = {"全部", "只看通的", "只看失效"};
            for (int i = 0; i < filters.length; i++) {
                Button fb = btn(filters[i]);
                fb.setLayoutParams(new LinearLayout.LayoutParams(
                        -2, dp(BTN_H_PRIMARY)));
                if (healthFilter == i) {
                    fb.setBackground(strokeBg(NAV_SEL, CARD_LINE, R_PILL));
                    fb.setTextColor(ACC);
                }
                final int fi = i;
                fb.setOnClickListener(v -> {
                    healthFilter = fi; showOnline();
                });
                healthRow.addView(fb);
            }
            secSources.addView(healthRow);
            secSources.addView(healthTv);
            for (Online.Site s : onlineSites) {
                Online.Health h = health.get(healthKey(s));
                int state = h == null ? Online.HEALTH_UNTESTED : h.state;
                if (healthFilter == 1 && state != Online.HEALTH_OK)
                    continue;
                if (healthFilter == 2 && state != Online.HEALTH_DEAD)
                    continue;
                String mark = state == Online.HEALTH_OK
                        ? "● 通 " + h.ms + "ms · "
                        : state == Online.HEALTH_DEAD
                        ? "● 失效" + (h.reason.isEmpty() ? ""
                                : "（" + h.reason + "）") + " · "
                        : "○ 未测 · ";
                Button b = btn((s.supported() ? "" : "🔒 ") + mark
                        + s.name + " · " + s.kindLabel());
                b.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H)));
                b.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
                b.setPadding(dp(14), dp(4), dp(14), dp(4));
                if (state == Online.HEALTH_OK) b.setTextColor(0xFF7AE2A0);
                else if (state == Online.HEALTH_DEAD) {
                    b.setTextColor(0xFFFF7A7A);
                    b.setAlpha(0.55f);
                }
                if (s.supported()) {
                    b.setOnClickListener(v -> {
                        onlineSite = s; onlineCatId = "";
                    onlineKeyword = pendingSearchTitle; pendingSearchTitle = "";
                        onlinePage = 1; onlineCats = recallCats(s);
                        showOnlineSite(null);
                        fetchOnlineList();
                    });
                } else {
                    b.setOnClickListener(v -> toast("「" + s.name + "」是" + s.kindLabel()
                            + "，这个类型暂时进不了"));
                }
                secSources.addView(b);
            }
        }

        LinearLayout svc = cardBox();
        svc.addView(sectionTitle("猫源 / py源服务"));
        TextView svcTip = tv("填服务根地址（如 http://127.0.0.1:5757）会自动拼 /config/1；"
                + "也可直接填完整配置地址 http://127.0.0.1:5757/config/1。"
                + "盒子上用手机的局域网 IP 代替 127.0.0.1。", T_SMALL, SUB);
        svc.addView(svcTip);
        EditText svcField = field("服务地址（http://IP:端口）",
                prefs.getString("online_svc_url", ""), false);
        svc.addView(svcField);
        Button probe = btnPrimary("连接服务");
        probe.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(BTN_H_PRIMARY)));
        TextView svcStatus = tv("", T_SMALL, SUB);
        probe.setOnClickListener(v -> {
            String base = svcField.getText().toString().trim();
            while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
            if (!base.startsWith("http")) { toast("先填服务地址"); return; }
            prefs.edit().putString("online_svc_url", base).apply();
            svcStatus.setText("正在连接…");
            String cfgUrl = Online.serviceConfigUrl(base);
            svcStatus.setText("正在连接 " + cfgUrl + " …");
            pool.execute(() -> {
                try {
                    String body = httpGetText(cfgUrl);
                    List<Online.Site> sites = Online.parseTvBoxConfig(body);
                    List<Online.Parse> parses = Online.parseParses(body);
                    ui.post(() -> {
                        if (!sites.isEmpty()) {
                            onlineSites = sites;
                            onlineParses = parses;
                            toast("服务返回 " + sites.size() + " 个源");
                            showOnline();
                        } else svcStatus.setText("服务通了，但返回不是 TVBox 配置格式，"
                                + "没解析出源。返回开头："
                                + (body.length() > 120 ? body.substring(0, 120) + "…" : body));
                    });
                } catch (Exception e) {
                    ui.post(() -> svcStatus.setText("连不上服务（" + e.getMessage()
                            + "）：先确认 drpy-node 已开启，盒子与手机同 WiFi、"
                            + "地址用手机局域网 IP"));
                }
            });
        });
        svc.addView(probe);
        svc.addView(svcStatus);
        svcBox = svc;
        // v0.7.29: entering online auto-loads the current config;
        // source list sits on top, tip below it.
        if (onlineSites.isEmpty() && !configs.isEmpty()
                && !onlineAutoLoadUrl.equals("tried")) {
            onlineAutoLoadUrl = "tried";
            TextView loading = tv("正在自动加载配置…", T_BODY, SUB);
            secSources.addView(loading);
            root.addView(secSources);
            root.addView(tip);
            root.addView(sectionTitle("配置与运行时"));
            if (configBox != null) root.addView(configBox);
            if (runtimeView != null) root.addView(runtimeView);
            root.addView(sectionTitle("添加源"));
            if (singleBox != null) root.addView(singleBox);
            if (svcBox != null) root.addView(svcBox);
            setContentView(withNav(onlineScroll(root), 2));
            autoLoadFirstValidConfig(loading);
            return;
        }
        if (secSources.getChildCount() > 0) root.addView(secSources);
        else root.addView(tv(onlineSites.isEmpty() && curCfg != null
                ? "当前配置「" + curCfg.name + "」没加载出来，点下面配置条目重试。"
                : "还没有源，先在下面加一个 TVBox 配置。", T_SMALL, SUB));
        root.addView(tip);
        root.addView(sectionTitle("配置与运行时"));
        if (configBox != null) root.addView(configBox);
        if (runtimeView != null) root.addView(runtimeView);
        root.addView(sectionTitle("添加源"));
        if (singleBox != null) root.addView(singleBox);
        if (svcBox != null) root.addView(svcBox);
        setContentView(withNav(onlineScroll(root), 2));
    }

    static final long ONLINE_TTL_LIST = 10 * 60_000L;
    static final long ONLINE_TTL_DETAIL = 30 * 60_000L;
    String onlineCacheGet(String key, long ttl) {
        synchronized (onlineCache) {
            Object[] e = onlineCache.get(key);
            if (e != null && System.currentTimeMillis() - (Long) e[1] < ttl)
                return (String) e[0];
        }
        try {
            File f = new File(getCacheDir(), "online_" + md5(key));
            if (f.exists() && System.currentTimeMillis() - f.lastModified() < ttl) {
                String body = new String(java.nio.file.Files.readAllBytes(
                        f.toPath()), StandardCharsets.UTF_8);
                synchronized (onlineCache) {
                    onlineCache.put(key, new Object[]{body, f.lastModified()});
                }
                return body;
            }
        } catch (Exception ignored) {}
        return null;
    }
    void onlineCachePut(String key, String body) {
        if (body == null || body.isEmpty()) return;
        synchronized (onlineCache) {
            if (onlineCache.size() > 60) onlineCache.clear();
            onlineCache.put(key, new Object[]{body, System.currentTimeMillis()});
        }
        try {
            File f = new File(getCacheDir(), "online_" + md5(key));
            FileOutputStream fos = new FileOutputStream(f);
            fos.write(body.getBytes(StandardCharsets.UTF_8)); fos.close();
        } catch (Exception ignored) {}
    }
    void onlineCacheDrop(String key) {
        synchronized (onlineCache) { onlineCache.remove(key); }
        try { new File(getCacheDir(), "online_" + md5(key)).delete(); }
        catch (Exception ignored) {}
    }
    String onlineListKey(Online.Site s) {
        return s.api + "|list|" + onlineKeyword + "|" + onlineCatId + "|" + onlinePage;
    }
    Online.Page parseOnlineBody(Online.Site s, String body) {
        return s.type == 0 && !s.isLocalSpider()
                ? Online.parseMacXml(body) : Online.parseMacJson(body);
    }
    void rememberCats(Online.Site s, List<Online.Cat> cats) {
        if (cats == null || cats.isEmpty()) return;
        StringBuilder sb = new StringBuilder();
        for (Online.Cat c : cats)
            sb.append(c.id).append('\t').append(c.name).append('\n');
        prefs.edit().putString("cats_" + md5(s.api), sb.toString()).apply();
    }
    List<Online.Cat> recallCats(Online.Site s) {
        List<Online.Cat> out = new ArrayList<>();
        String raw = prefs.getString("cats_" + md5(s.api), "");
        for (String ln : raw.split("\n")) {
            int t = ln.indexOf('\t');
            if (t > 0) {
                Online.Cat c = new Online.Cat();
                c.id = ln.substring(0, t); c.name = ln.substring(t + 1);
                out.add(c);
            }
        }
        return out;
    }
    static class FetchRes { Online.Page pg; String body = ""; }

    void fetchOnlineList() { fetchOnlineList(false); }
    void fetchOnlineList(boolean force) {
        Online.Site s = onlineSite;
        if (s == null) return;
        final String key = onlineListKey(s);
        if (force) onlineCacheDrop(key);
        String cached = force ? null : onlineCacheGet(key, ONLINE_TTL_LIST);
        if (cached != null) {
            onlineGen++;
            Online.Page pg = parseOnlineBody(s, cached);
            if (!pg.cats.isEmpty()) { onlineCats = pg.cats; rememberCats(s, pg.cats); }
            onlinePageCount = Math.max(1, pg.pageCount);
            showOnlineSite(pg);
            return;
        }
        int gen = ++onlineGen;
        onlineLoadStart = System.currentTimeMillis();
        String url = onlineKeyword.isEmpty()
                ? Online.listUrl(s, onlineCatId, onlinePage)
                : Online.searchUrl(s, onlineKeyword, onlinePage);
        pool.execute(() -> {
            try {
                FetchRes r = new FetchRes();
                if (s.isLocalSpider()) {
                    r = fetchPyList(s);
                } else {
                    r.body = httpGetText(url);
                    r.pg = parseOnlineBody(s, r.body);
                }
                onlineCachePut(key, r.body);
                Online.Page pg = r.pg;
                ui.post(() -> {
                    if (gen != onlineGen || onlineSite != s) return;
                    if (!pg.cats.isEmpty()) {
                        onlineCats = pg.cats; rememberCats(s, pg.cats);
                    }
                    onlinePageCount = Math.max(1, pg.pageCount);
                    showOnlineSite(pg);
                    prefetchNextCat(s);
                });
            } catch (Exception e) {
                ui.post(() -> {
                    if (gen != onlineGen || onlineSite != s) return;
                    if (s.isLocalSpider()) {
                        new AlertDialog.Builder(this)
                                .setTitle(s.spiderKind() + " 源加载失败")
                                .setMessage(String.valueOf(e.getMessage()))
                                .setPositiveButton("重试", (d, w) -> {
                                    showOnlineSite(null); fetchOnlineList(true);
                                })
                                .setNegativeButton("知道了", null)
                                .show();
                    } else {
                        toast(s.type == 4
                                ? "连不上服务源（" + e.getMessage() + "）：先开 drpy-node 再试"
                                : "加载失败：" + e.getMessage());
                    }
                    showOnlineSite(new Online.Page());
                });
            }
        });
    }
    /** Warm the next category's first page into cache (one, delayed, only
     *  while still browsing this site) so tapping it feels instant. */
    void prefetchNextCat(Online.Site s) {
        if (!onlineKeyword.isEmpty() || onlineCats.size() < 2) return;
        int idx = -1;
        for (int i = 0; i < onlineCats.size(); i++)
            if (onlineCats.get(i).id.equals(onlineCatId)) idx = i;
        final Online.Cat next = onlineCats.get((idx + 1) % onlineCats.size());
        if (next.id.equals(onlineCatId)) return;
        final String key = s.api + "|list||" + next.id + "|1";
        if (onlineCacheGet(key, ONLINE_TTL_LIST) != null) return;
        ui.postDelayed(() -> {
            if (onlineSite != s || onlineState != 1) return;
            pool.execute(() -> {
                try {
                    String body;
                    if (s.isLocalSpider()) {
                        body = spiderCall(s, "category",
                                "{\"tid\":" + org.json.JSONObject.quote(next.id)
                                        + ",\"pg\":1}");
                    } else {
                        body = httpGetText(Online.listUrl(s, next.id, 1));
                    }
                    onlineCachePut(key, body);
                } catch (Exception ignored) {}
            });
        }, 3000);
    }

    /** One dispatch for config sites and single-added sources:
     *  .py -> Python, .js -> QuickJS, csp_ -> jar. (v0.7.23:
     *  type==3 must not swallow py/js into the jar loader.) */
    String spiderCall(Online.Site s, String action, String args) throws Exception {
        synchronized (spiderLock) {
        if (s.isPy()) return PySpider.call(this, s, action, args);
        if (s.isJs()) return JsSpider.call(this, s, action, args);
        if (s.isJar()) return JarSpider.call(this, s, action, args);
        }
        throw new Exception("这个源的类型认不出来（api=" + s.api
                + "），.py 走 Python、.js 走 JS、csp_ 走 jar，"
                + "其他 type3 源暂时跑不了");
    }
    FetchRes fetchPyList(Online.Site s) throws Exception {
        FetchRes r = new FetchRes();
        if (!onlineKeyword.isEmpty()) {
            r.body = spiderCall(s, "search",
                    "{\"key\":" + org.json.JSONObject.quote(onlineKeyword)
                            + ",\"pg\":" + onlinePage + "}");
            r.pg = Online.parseMacJson(r.body);
            return r;
        }
        if (onlineCatId.isEmpty() && onlinePage <= 1) {
            // Known categories (remembered from last visit): skip the home
            // call entirely and fetch the first category straight away --
            // one serial py round-trip instead of two.
            if (!onlineCats.isEmpty()) {
                onlineCatId = onlineCats.get(0).id;
                r = fetchPyList(s);
                r.pg.cats = onlineCats;
                return r;
            }
            r.body = spiderCall(s, "home", "{}");
            r.pg = Online.parseMacJson(r.body);
            if (!r.pg.vods.isEmpty() || r.pg.cats.isEmpty()) return r;
            onlineCatId = r.pg.cats.get(0).id;
            FetchRes first = fetchPyList(s);
            first.pg.cats = r.pg.cats;
            return first;
        }
        r.body = spiderCall(s, "category",
                "{\"tid\":" + org.json.JSONObject.quote(onlineCatId)
                        + ",\"pg\":" + onlinePage + "}");
        r.pg = Online.parseMacJson(r.body);
        return r;
    }

    void showOnlineSite(Online.Page pg) {
        onlineState = 1;
        Online.Site s = onlineSite;
        if (s == null) { showOnline(); return; }
        LinearLayout root = col();
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        Button back = btn("‹ 源列表");
        back.setOnClickListener(v -> showOnline());
        head.addView(back);
        TextView title = tv(s.name, T_SECTION, TXT);
        title.getPaint().setFakeBoldText(true);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(head);

        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        EditText kw = field("搜索片名", onlineKeyword, false);
        searchRow.addView(kw, new LinearLayout.LayoutParams(0, dp(FIELD_H), 1));
        Button go = btnPrimary("搜索");
        go.setOnClickListener(v -> {
            onlineKeyword = kw.getText().toString().trim();
            onlinePage = 1;
            showOnlineSite(null);
            fetchOnlineList();
        });
        searchRow.addView(go);
        root.addView(searchRow);

        if (!onlineCats.isEmpty()) {
            HorizontalScrollView hsv = new HorizontalScrollView(this);
            hsv.setHorizontalScrollBarEnabled(false);
            LinearLayout chips = new LinearLayout(this);
            chips.setOrientation(LinearLayout.HORIZONTAL);
            chips.setPadding(0, dp(6), 0, dp(6));
            TextView all = chip("全部", onlineCatId.isEmpty() && onlineKeyword.isEmpty());
            all.setFocusable(true);
            all.setOnClickListener(v -> {
                onlineCatId = ""; onlineKeyword = ""; onlinePage = 1;
                showOnlineSite(null); fetchOnlineList();
            });
            chips.addView(all);
            for (Online.Cat c : onlineCats) {
                TextView ch = chip(c.name, c.id.equals(onlineCatId));
                ch.setFocusable(true);
                ch.setOnClickListener(v -> {
                    onlineCatId = c.id; onlineKeyword = ""; onlinePage = 1;
                    showOnlineSite(null); fetchOnlineList();
                });
                chips.addView(ch);
            }
            hsv.addView(chips);
            root.addView(hsv);
        }

        if (pg != null) onlineLoadTv = null;
        if (pg == null) {
            // Skeleton wall + waited-seconds ticker while the source thinks.
            onlineLoadTv = tv("正在加载…", T_BODY, SUB);
            onlineLoadTv.setGravity(Gravity.CENTER);
            onlineLoadTv.setPadding(0, dp(18), 0, dp(10));
            root.addView(onlineLoadTv);
            final TextView tickTv = onlineLoadTv;
            final long t0 = System.currentTimeMillis();
            Runnable tick = new Runnable() {
                public void run() {
                    // Stop once this skeleton leaves the screen (result shown).
                    if (onlineLoadTv != tickTv || !tickTv.isAttachedToWindow())
                        return;
                    long sec = (System.currentTimeMillis() - t0) / 1000;
                    tickTv.setText("正在加载… 已等待 " + sec + " 秒"
                            + (sec >= 20 ? "（源比较慢，再等等或换个源）" : ""));
                    ui.postDelayed(this, 1000);
                }
            };
            ui.post(tick);
            int cols = isTv() ? 6 : 3;
            for (int i = 0; i < 2; i++) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                for (int j = 0; j < cols; j++) {
                    LinearLayout sk = new LinearLayout(this);
                    sk.setOrientation(LinearLayout.VERTICAL);
                    sk.setBackground(strokeBg(CARD, CARD_LINE, R_CARD));
                    sk.setPadding(dp(6), dp(6), dp(6), dp(6));
                    View ph = new View(this);
                    ph.setBackground(roundBg(CARD2, R_POSTER));
                    ph.setLayoutParams(new LinearLayout.LayoutParams(
                            -1, dp(isTv() ? 210 : 150)));
                    sk.addView(ph);
                    View bar = new View(this);
                    bar.setBackground(roundBg(CARD2, 4));
                    LinearLayout.LayoutParams barLp =
                            new LinearLayout.LayoutParams(-1, dp(12));
                    barLp.setMargins(0, dp(8), dp(24), dp(4));
                    bar.setLayoutParams(barLp);
                    sk.addView(bar);
                    LinearLayout.LayoutParams lp =
                            new LinearLayout.LayoutParams(0, -2, 1);
                    lp.setMargins(dp(3), dp(3), dp(3), dp(3));
                    row.addView(sk, lp);
                }
                root.addView(row);
            }
        } else if (pg.vods.isEmpty()) {
            TextView empty = tv("这里没有片子（或源返回为空）"
                    + (pg.diag.isEmpty() ? "" : "\n" + pg.diag), T_BODY, SUB);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(40), 0, dp(12));
            root.addView(empty);
            LinearLayout retryRow = new LinearLayout(this);
            retryRow.setGravity(Gravity.CENTER);
            Button retry = btnPrimary("重新加载");
            retry.setOnClickListener(v -> {
                showOnlineSite(null); fetchOnlineList(true);
            });
            retryRow.addView(retry);
            root.addView(retryRow);
        } else {
            int cols = isTv() ? 6 : 3;
            for (int i = 0; i < pg.vods.size(); i += cols) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                for (int j = i; j < Math.min(i + cols, pg.vods.size()); j++) {
                    Online.Vod vod = pg.vods.get(j);
                    View card = onlineCard(s, vod);
                    LinearLayout.LayoutParams lp =
                            new LinearLayout.LayoutParams(0, -2, 1);
                    lp.setMargins(dp(3), dp(3), dp(3), dp(3));
                    row.addView(card, lp);
                }
                for (int j = pg.vods.size() - i; j < cols; j++)
                    row.addView(new View(this), new LinearLayout.LayoutParams(0, -2, 1));
                root.addView(row);
            }
            LinearLayout pager = new LinearLayout(this);
            pager.setOrientation(LinearLayout.HORIZONTAL);
            pager.setGravity(Gravity.CENTER);
            Button prev = btn("‹ 上一页");
            prev.setEnabled(onlinePage > 1);
            prev.setOnClickListener(v -> {
                onlinePage--; showOnlineSite(null); fetchOnlineList();
            });
            TextView pageTv = tv("第 " + onlinePage + " / " + onlinePageCount + " 页",
                    T_BODY, SUB);
            pageTv.setPadding(dp(12), 0, dp(12), 0);
            Button next = btn("下一页 ›");
            next.setEnabled(onlinePage < onlinePageCount);
            next.setOnClickListener(v -> {
                onlinePage++; showOnlineSite(null); fetchOnlineList();
            });
            pager.addView(prev); pager.addView(pageTv); pager.addView(next);
            root.addView(pager);
        }
        setContentView(withNav(onlineScroll(root), 2));
    }

    /** Resolve vod_pic (relative / protocol-relative / @headers) onto an
     *  item so list and detail share one cache key + anti-hotlink headers. */
    void applyOnlinePic(Core.Item it, Online.Site s, Online.Vod vod) {
        Online.Pic p = Online.resolvePic(vod.pic, s.api);
        it.posterUrl = p.url;
        it.posterHeaders = p.header.isEmpty() ? null : p.header;
        it.posterReferer = Online.origin(s.api);
    }
    // Long synopsis: 3 lines + expand/collapse, same on local & online detail.
    static class PlotFold {
        TextView tv; Button btn; boolean expanded;
        void setText(String s) {
            tv.setText(s);
            boolean longText = s != null && (s.length() > 120
                    || s.split("\n", -1).length > 2);
            btn.setVisibility(longText ? View.VISIBLE : View.GONE);
            if (!longText) expanded = false;
            apply();
        }
        void apply() {
            tv.setMaxLines(expanded ? Integer.MAX_VALUE : 2);
            tv.setEllipsize(expanded ? null
                    : android.text.TextUtils.TruncateAt.END);
            btn.setText(expanded ? "收起简介" : "展开全文");
        }
    }
    PlotFold addPlotFold(LinearLayout parent, String text, int padTopDp) {
        PlotFold f = new PlotFold();
        f.tv = tv("", T_BODY, TXT);
        f.tv.setPadding(dp(4), dp(padTopDp), dp(4), dp(2));
        f.tv.setLineSpacing(dp(4), 1.15f);
        parent.addView(f.tv);
        f.btn = btn("展开全文");
        f.btn.setOnClickListener(v -> { f.expanded = !f.expanded; f.apply(); });
        LinearLayout row = new LinearLayout(this);
        row.addView(f.btn);
        parent.addView(row);
        f.setText(text);
        return f;
    }
    View onlineCard(Online.Site s, Online.Vod vod) {
        Core.Item it = new Core.Item();
        it.title = vod.name;
        applyOnlinePic(it, s, vod);
        it.year = vod.year;
        it.category = vod.typeName.isEmpty() ? s.name : vod.typeName;
        it.srcId = "online:" + s.key;
        it.srcName = s.name;
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(strokeStateBg(CARD, CARD2, CARD_LINE, R_CARD));
        card.setElevation(dp(2));
        card.setPadding(dp(6), dp(6), dp(6), dp(6));
        card.setFocusable(true);
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackgroundColor(CARD2);
        iv.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(isTv() ? 210 : 150)));
        roundClip(iv, R_POSTER);
        loadPoster(it, iv);
        card.addView(iv);
        TextView tt = tv(vod.name, T_SMALL, TXT);
        tt.setSingleLine(true); tt.setMaxLines(1);
        tt.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tt.setPadding(0, dp(4), 0, 0);
        card.addView(tt);
        String sub = (vod.year.isEmpty() ? "" : vod.year + " · ")
                + (vod.remarks.isEmpty() ? vod.typeName : vod.remarks);
        TextView subTv = tv(sub, T_CAPTION, SUB);
        subTv.setSingleLine(true); subTv.setMaxLines(1);
        subTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(subTv);
        card.setOnClickListener(v -> fetchOnlineDetail(s, vod));
        return card;
    }

    void fetchOnlineDetail(Online.Site s, Online.Vod vod) {
        if (!vod.playUrl.isEmpty()) { showOnlineDetail(s, vod); return; }
        final String dKey = s.api + "|detail|" + vod.id;
        String cachedDetail = onlineCacheGet(dKey, ONLINE_TTL_DETAIL);
        if (cachedDetail != null) {
            Online.Page pg = parseOnlineBody(s, cachedDetail);
            if (!pg.vods.isEmpty()) {
                Online.Vod full = pg.vods.get(0);
                if (!vod.pic.isEmpty()) full.pic = vod.pic;
                showOnlineDetail(s, full);
                return;
            }
        }
        toast("正在加载详情…");
        int gen = ++onlineGen;
        pool.execute(() -> {
            try {
                String body;
                if (s.isLocalSpider()) {
                    body = spiderCall(s, "detail",
                            "{\"id\":" + org.json.JSONObject.quote(vod.id) + "}");
                } else {
                    body = httpGetText(Online.detailUrl(s, vod.id));
                }
                onlineCachePut(dKey, body);
                Online.Page pg = parseOnlineBody(s, body);
                ui.post(() -> {
                    if (gen != onlineGen) return;
                    if (pg.vods.isEmpty()) { toast("详情为空"); return; }
                    Online.Vod full = pg.vods.get(0);
                    // Prefer the list pic: already in the shared cache, so
                    // the detail poster shows instantly; detail pic only
                    // fills in when the list had none.
                    if (!vod.pic.isEmpty()) full.pic = vod.pic;
                    showOnlineDetail(s, full);
                });
            } catch (Exception e) {
                ui.post(() -> { if (gen == onlineGen)
                    toast("详情加载失败：" + e.getMessage()); });
            }
        });
    }

    void showOnlineDetail(Online.Site s, Online.Vod vod) {
        showOnlineDetail(s, vod, 0);
    }
    /** Online detail, mainstream-player layout: compact poster+meta header,
     *  prominent play button, folded synopsis, line capsules switching the
     *  episode grid below. */
    void showOnlineDetail(Online.Site s, Online.Vod vod, int lineIdx) {
        showOnlineDetail(s, vod, lineIdx, -1);
    }
    /** Online detail v0.7.0: same hero/actions/resource layout as local. */
    void showOnlineDetail(Online.Site s, Online.Vod vod, int lineIdx, int rangeSel) {
        onlineState = 2;
        stopVideo();
        List<Online.Line> lines = Online.parsePlayLines(vod.playFrom, vod.playUrl);
        final int sel = lines.isEmpty() ? 0
                : Math.max(0, Math.min(lineIdx, lines.size() - 1));
        Core.Item it = new Core.Item();
        it.title = vod.name; applyOnlinePic(it, s, vod); it.year = vod.year;
        it.category = vod.typeName; it.srcId = "online:" + s.key; it.srcName = s.name;
        it.videoUrl = "online://" + s.key + "/" + vod.id; // fav/like key only
        // Last-played episode for this vod (line, episode, direct url).
        String lastKey = "online_last_" + md5(s.key + "|" + vod.id);
        String[] last = safeString(lastKey, "").split("\u0001", -1);
        Online.Line lastLine = null; Online.Episode lastEp = null;
        if (last.length >= 2) {
            for (Online.Line l : lines) if (l.name.equals(last[0]))
                for (Online.Episode e : l.episodes)
                    if (e.name.equals(last[1])) { lastLine = l; lastEp = e; }
        }
        long lastPos = 0, lastDur = 0;
        if (lastEp != null && last.length >= 3 && !last[2].isEmpty()) {
            lastPos = safeLong("pos_" + md5(last[2]), 0);
            lastDur = safeLong("dur_" + md5(last[2]), 0);
        }
        boolean continuing = lastEp != null && lastPos > 5000;
        int pct = Core.progressPercent(lastPos, lastDur);
        Online.Line cur = lines.isEmpty() ? null : lines.get(sel);
        int epCount = cur == null ? 0 : cur.episodes.size();
        StringBuilder meta = new StringBuilder();
        if (!vod.year.isEmpty()) meta.append(vod.year);
        if (!vod.typeName.isEmpty())
            meta.append(meta.length() > 0 ? " · " : "").append(vod.typeName);
        if (!vod.remarks.isEmpty())
            meta.append(meta.length() > 0 ? " · " : "").append(vod.remarks);
        if (epCount > 1)
            meta.append(meta.length() > 0 ? " · " : "").append("共 ").append(epCount).append(" 集");
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(BG);
        page.addView(detailHero(it, vod.name, meta.toString(),
                () -> { onlineGen++; showOnlineSite(null); }));
        LinearLayout root = col();
        page.addView(root);
        Online.Episode first = cur == null || cur.episodes.isEmpty()
                ? null : cur.episodes.get(0);
        // No lines: aggregate search auto-runs below, so the pill
        // starts as 正在查找 and flips to 立即播放 / 聚合搜全部源.
        String playLabel = Core.playButtonLabel(continuing,
                !lines.isEmpty(), true);
        int fillPct = continuing ? (pct >= 0 ? pct : 8) : -1;
        final Online.Line fLastLine = lastLine;
        final Online.Episode fLastEp = lastEp;
        final long fLastPos = lastPos;
        final Online.Site[] aggFirstSite = new Online.Site[1];
        final Online.Vod[] aggFirstVod = new Online.Vod[1];
        final boolean[] aggSearching = {!lines.isEmpty() ? false : true};
        View actions = detailActions(playLabel, fillPct, () -> {
            if (continuing) {
                onlineResumePos = fLastPos;
                onlineResumeEp = fLastEp.name;
                playOnline(s, vod, fLastLine, fLastEp);
            } else if (first != null) playOnline(s, vod, cur, first);
            else if (aggFirstVod[0] != null) {
                autoTried.clear();
                playAggQueueFrom(0);
            } else if (aggSearching[0])
                toast("正在全部源里找「" + vod.name + "」，结果在下面");
            else showOnlineDetail(s, vod, sel); // retry aggregate
        }, it, md5(it.videoUrl), () -> {
            List<String> labels = new ArrayList<>();
            List<Runnable> acts = new ArrayList<>();
            labels.add("用其他播放器打开");
            acts.add(() -> {
                Online.Episode ep = continuing ? fLastEp : first;
                if (ep != null && Online.isDirectPlayable(ep.url)) {
                    Core.Item ext = new Core.Item();
                    ext.title = vod.name; ext.videoUrl = ep.url;
                    ext.fileName = ep.name;
                    openExternal(ext, continuing ? fLastPos : 0);
                } else toast("这条不是直链，需先在应用内解析播放");
            });
            labels.add("复制片名");
            acts.add(() -> copyText("title", vod.name));
            if (fLastEp != null) {
                labels.add("删除观看记录");
                acts.add(() -> {
                    SharedPreferences.Editor ed = prefs.edit().remove(lastKey);
                    if (last.length >= 3 && !last[2].isEmpty()) {
                        String h = md5(last[2]);
                        ed.remove("pos_" + h).remove("dur_" + h)
                                .remove("time_" + h).remove("watched_" + h);
                    }
                    ed.apply();
                    toast("观看记录已删除");
                    showOnlineDetail(s, vod, sel);
                });
            }
            labels.add("重新加载详情");
            acts.add(() -> { vod.playUrl = ""; fetchOnlineDetail(s, vod); });
            showMoreMenu(vod.name, labels.toArray(new String[0]),
                    acts.toArray(new Runnable[0]));
        });
        root.addView(actions);
        if (!vod.content.isEmpty()) addPlotFold(root, vod.content, 10);
        View score = scoreRow(vod.score, "");
        if (score != null) root.addView(score);
        if (!vod.actor.isEmpty()) {
            TextView a = tv("演员：" + vod.actor, T_SMALL, SUB);
            a.setMaxLines(2);
            a.setEllipsize(android.text.TextUtils.TruncateAt.END);
            a.setPadding(dp(4), dp(8), dp(4), 0);
            root.addView(a);
        }
        if (!vod.director.isEmpty()) {
            TextView d = tv("导演：" + vod.director, T_SMALL, SUB);
            d.setMaxLines(1);
            d.setEllipsize(android.text.TextUtils.TruncateAt.END);
            d.setPadding(dp(4), dp(4), dp(4), 0);
            root.addView(d);
        }
        root.addView(resourceHeader(lines.isEmpty()
                ? "全部源聚合搜" : s.name));
        if (lines.isEmpty()) {
            // v0.7.32: this single source gave no playable line
            // (Niu: 欢迎来龙餐馆). Don't dead-end on a manual button —
            // aggregate-search every other source right here.
            TextView none = tv("「" + s.name
                    + "」没给出能用的播放地址，正在全部源里找…",
                    T_BODY, SUB);
            none.setGravity(Gravity.CENTER);
            none.setPadding(0, dp(16), 0, dp(8));
            root.addView(none);
            TextView aggStatus = tv("正在准备…", T_SMALL, SUB);
            aggStatus.setPadding(dp(4), dp(2), dp(4), dp(6));
            root.addView(aggStatus);
            LinearLayout aggResults = new LinearLayout(this);
            aggResults.setOrientation(LinearLayout.VERTICAL);
            root.addView(aggResults);
            LinearLayout aggEmpty = new LinearLayout(this);
            aggEmpty.setOrientation(LinearLayout.VERTICAL);
            root.addView(aggEmpty);
            final TextView[] playText = new TextView[1];
            try {
                playText[0] = (TextView) ((ViewGroup)
                        ((ViewGroup) actions).getChildAt(0)).getChildAt(1);
            } catch (Exception ignored) {}
            // Deferred until after setContentView below.
            page.post(() -> {
                if (page.isAttachedToWindow())
                    startDetailAgg(s, vod, aggStatus, aggResults,
                            aggEmpty, aggFirstSite, aggFirstVod, playText,
                            aggSearching, false);
            });
        } else {
            List<Button> caps = new ArrayList<>();
            for (int i = 0; i < lines.size(); i++) {
                Button cap = capsule(lines.get(i).name, i == sel);
                final int idx = i;
                cap.setOnClickListener(v -> {
                    if (idx != sel) showOnlineDetail(s, vod, idx);
                });
                caps.add(cap);
            }
            root.addView(capsuleRow(caps));
            int curIdx = 0;
            if (lastEp != null && cur == lastLine)
                for (int i = 0; i < cur.episodes.size(); i++)
                    if (cur.episodes.get(i).name.equals(lastEp.name)) curIdx = i;
            List<int[]> ranges = Core.episodeRanges(cur.episodes.size(), 10);
            int selRange = rangeSel >= 0 && rangeSel < ranges.size() ? rangeSel
                    : Core.rangeIndexFor(curIdx, cur.episodes.size(), 10);
            if (ranges.size() > 1) {
                List<Button> rcaps = new ArrayList<>();
                for (int i = 0; i < ranges.size(); i++) {
                    Button cap = capsule(Core.rangeLabel(ranges.get(i)), i == selRange);
                    final int ri = i;
                    cap.setOnClickListener(v -> {
                        if (ri != selRange) showOnlineDetail(s, vod, sel, ri);
                    });
                    rcaps.add(cap);
                }
                root.addView(capsuleRow(rcaps));
            }
            int[] r = ranges.isEmpty() ? new int[]{0, 0} : ranges.get(selRange);
            for (int i = r[0]; i < r[1]; i++) {
                Online.Episode ep = cur.episodes.get(i);
                boolean isCur = lastEp != null && cur == lastLine
                        && ep.name.equals(lastEp.name);
                String sub = cur.name + (isCur && lastPos > 5000
                        ? " · 看到 " + fmtTime(lastPos)
                                + (pct >= 0 ? " · " + pct + "%" : "") : "");
                root.addView(epRowCard(ep.name, sub, isCur,
                        () -> playOnline(s, vod, cur, ep)));
            }
        }
        page.addView(new View(this),
                new LinearLayout.LayoutParams(-1, dp(36))); // nav clearance
        setContentView(withNav(onlineScroll(page), 2));
        if (isTv()) {
            View playBtn = ((ViewGroup) actions).getChildAt(0);
            playBtn.post(() -> playBtn.requestFocus());
        }
    }

    /** In-place aggregate search for a detail with no playable lines. */
    void startDetailAgg(Online.Site s, Online.Vod vod, TextView status,
                        LinearLayout results, LinearLayout emptyBox,
                        Online.Site[] firstSite, Online.Vod[] firstVod,
                        TextView[] playText, boolean[] aggSearching,
                        boolean fallbackTried) {
        String keyword = fallbackTried ? vod.name
                : Douban.searchKeyword(vod.name);
        List<Online.Site> singles = Online.parseSinglePy(
                prefs.getString("online_single_py", "[]"));
        runAggregateSearch(keyword, vod.year, singles, status, results,
                new AggCb() {
            public void first(Online.Site fs, Online.Vod fv) {
                ui.post(() -> {
                    firstSite[0] = fs; firstVod[0] = fv;
                    if (playText[0] != null)
                        playText[0].setText(
                                Core.playButtonLabel(false, true));
                });
            }
            public void progress(int doneN, int totalN) {
                if (firstVod[0] == null && playText[0] != null)
                    playText[0].setText(
                            Core.aggSearchLabel(doneN, totalN));
            }
            public void done(int total) {
                if (total == 0 && !fallbackTried
                        && !keyword.equals(vod.name)) {
                    status.setText("「" + keyword + "」没搜到，"
                            + "换原名「" + vod.name + "」再搜一遍…");
                    startDetailAgg(s, vod, status, results, emptyBox,
                            firstSite, firstVod, playText, aggSearching,
                            true);
                } else if (total == 0) {
                    aggSearching[0] = false;
                    if (playText[0] != null) playText[0].setText(
                            Core.playButtonLabel(false, false, false));
                    status.setText("全部源都没搜到能用的「" + vod.name + "」");
                    emptyBox.removeAllViews();
                    Button retry = btnPrimary("聚合搜全部源「"
                            + Douban.searchKeyword(vod.name) + "」");
                    retry.setLayoutParams(new LinearLayout.LayoutParams(
                            -1, dp(BTN_H_PRIMARY)));
                    retry.setOnClickListener(
                            v -> showOnlineDetail(s, vod, 0));
                    emptyBox.addView(retry);
                }
            }
        }, s.key);
    }
    void playOnline(Online.Site s, Online.Vod vod, Online.Line line, Online.Episode ep) {
        if (s == null || vod == null || line == null || ep == null
                || ep.url == null || ep.url.isEmpty()) {
            showPlayError("点播放", new IllegalStateException("在线播放地址为空"));
            return;
        }
        try { playOnlineInner(s, vod, line, ep); }
        catch (Throwable t) { showPlayError("打开在线播放", t); }
    }
    void playOnlineInner(Online.Site s, Online.Vod vod, Online.Line line, Online.Episode ep) {
        // Manual online play starts a fresh auto-switch chain; an
        // auto-switch re-entry keeps the tried set (v0.7.12).
        if (onlineAutoPending) onlineAutoPending = false;
        else { autoTried.clear(); autoChainActive = false; }
        curOnlineSite = s; curOnlineVod = vod;
        curOnlineLine = line.name; curOnlineEp = ep.name;
        autoTried.add(onlineLineKey(s, vod, line.name, ep.name));
        // Resolve watchdog (v0.7.13): py/type4/parse/sniff giving no
        // address in 30s counts as this line dead -> auto-switch,
        // instead of waiting on the detail page forever. Direct
        // urls skip it (prepare watchdog covers them in-player).
        final int rtok = ++resolveToken;
        if (!Online.isDirectPlayable(ep.url)) {
            ui.postDelayed(() -> {
                if (rtok != resolveToken) return; // resolved / superseded
                onlineGen++; // late resolve result must not play
                crumb("11 解析超时 30s");
                Core.Item stub = new Core.Item();
                stub.srcId = "online:" + s.key; stub.srcName = s.name;
                stub.title = vod.name; stub.fileName = ep.name;
                if (tryAutoSwitch(stub, playResumeMs, playerHint)) return;
                autoChainActive = false;
                clearCrumbs();
                toast("这条线路等了 30 秒没给出播放地址，没有其他线路了，这集播不了，换个源试");
            }, "resolveTimeout", 30000);
        }
        clearCrumbs();
        crumb("1 点播放 " + s.name + " " + ep.name);
        if (s.isLocalSpider() && !Online.isDirectPlayable(ep.url)) {
            toast("正在向 " + s.spiderKind() + " 源要播放地址…");
            int gen = ++onlineGen;
            pool.execute(() -> {
                try {
                    crumb("2 playerContent 开始");
                    String body = spiderCall(s, "player",
                            "{\"flag\":" + org.json.JSONObject.quote(line.name)
                                    + ",\"id\":" + org.json.JSONObject.quote(ep.url) + "}");
                    crumb("3 playerContent 返回");
                    Online.PlayResult r = Online.parsePlayResult(body);
                    ui.post(() -> {
                        if (gen != onlineGen) return;
                        if (r.url.isEmpty()) { onlineResolveFailed(s.spiderKind() + " 源没给出播放地址，换条线路或换个源试"); return; }
                        resolveAndPlay(s, vod, line, ep, r);
                    });
                } catch (Exception e) {
                    ui.post(() -> { if (gen == onlineGen)
                        onlineResolveFailed("要播放地址失败：" + e.getMessage()); });
                }
            });
            return;
        }
        if (s.type == 4 && !Online.isDirectPlayable(ep.url)) {
            toast("正在向服务要播放地址…");
            int gen = ++onlineGen;
            pool.execute(() -> {
                try {
                    crumb("2 服务源要地址开始");
                    String body = httpGetText(Online.playUrl(s, line.name, ep.url));
                    crumb("3 服务源地址返回");
                    Online.PlayResult r = Online.parsePlayResult(body);
                    ui.post(() -> {
                        if (gen != onlineGen) return;
                        if (r.url.isEmpty()) { onlineResolveFailed("服务没给出播放地址，换条线路或换个源试"); return; }
                        resolveAndPlay(s, vod, line, ep, r);
                    });
                } catch (Exception e) {
                    ui.post(() -> { if (gen == onlineGen)
                        onlineResolveFailed("要播放地址失败（" + e.getMessage() + "）：先开 drpy-node 再试"); });
                }
            });
            return;
        }
        if (!Online.isDirectPlayable(ep.url)) {
            Online.PlayResult r = new Online.PlayResult();
            r.url = ep.url; r.parse = 1;
            resolveAndPlay(s, vod, line, ep, r);
            return;
        }
        Online.PlayResult split = Online.splitUrlHeaders(ep.url);
        onlinePlayHeaders = split.header.isEmpty() ? null : split.header;
        if (!split.url.equals(ep.url)) {
            Online.Episode real = new Online.Episode();
            real.name = ep.name; real.url = split.url;
            playOnlineDirect(s, vod, line, real);
        } else playOnlineDirect(s, vod, line, ep);
    }
    /** Direct url plays now; otherwise walk the user config's parses
     *  (type1 JSON API, type0 web sniff), then sniff the page itself.
     *  No parse service is built in. */
    void resolveAndPlay(Online.Site s, Online.Vod vod, Online.Line line,
                        Online.Episode ep, Online.PlayResult r) {
        crumb("4 解析判断 direct=" + Online.isDirectPlayable(r.url)
                + " parse=" + r.parse);
        List<Online.Parse> cands = Online.parseCandidates(onlineParses, line.name);
        // parse=1: aggregate/page address, must go through parses
        // first even if it looks direct (hard-playing it = CDN 400).
        // No parses in config: direct url is the only shot, play it.
        if (Online.isDirectPlayable(r.url)
                && (!Online.needsParse(r) || cands.isEmpty())) {
            onlinePlayHeaders = r.header;
            Online.Episode real = new Online.Episode();
            real.name = ep.name; real.url = r.url;
            playOnlineDirect(s, vod, line, real);
            return;
        }
        crumb("4b 走解析/嗅探");
        toast(cands.isEmpty() ? "正在嗅探播放地址…"
                : "正在解析播放地址（" + cands.size() + " 个解析接口）…");
        tryParse(s, vod, line, ep, r.url, r.header, cands, 0, ++onlineGen);
    }
    void tryParse(Online.Site s, Online.Vod vod, Online.Line line,
                  Online.Episode ep, String pageUrl,
                  Map<String, String> srcHeaders,
                  List<Online.Parse> cands, int idx, int gen) {
        if (gen != onlineGen) return;
        if (idx >= cands.size()) {
            // Parses all failed but the address itself is direct:
            // play it with the source headers rather than sniffing
            // a stream URL as a page.
            if (Online.isDirectPlayable(pageUrl)) {
                onlinePlayHeaders = srcHeaders;
                Online.Episode real = new Online.Episode();
                real.name = ep.name; real.url = pageUrl;
                playOnlineDirect(s, vod, line, real);
                return;
            }
            // Last resort: sniff the original page.
            if (pageUrl.startsWith("http")) {
                sniffUrl(pageUrl, srcHeaders, gen, found -> {
                    if (gen != onlineGen) return;
                    if (found != null) {
                        onlinePlayHeaders = srcHeaders;
                        Online.Episode real = new Online.Episode();
                        real.name = ep.name; real.url = found;
                        playOnlineDirect(s, vod, line, real);
                    } else onlineResolveFailed("解析失败：配置里的解析接口和页面嗅探都没拿到直链，"
                            + "换条线路或换个源试");
                });
            } else onlineResolveFailed("解析失败：没拿到直链，换条线路或换个源试");
            return;
        }
        Online.Parse p = cands.get(idx);
        String req = Online.parseRequestUrl(p, pageUrl);
        if (p.type == 1) {
            pool.execute(() -> {
                Online.PlayResult pr = null;
                try { pr = Online.parseParseResponse(httpGetText(req,
                        Online.mergeHeaders(srcHeaders, p.header))); }
                catch (Exception ignored) {}
                final Online.PlayResult fr = pr;
                ui.post(() -> {
                    if (gen != onlineGen) return;
                    if (fr != null && Online.isDirectPlayable(fr.url)) {
                        onlinePlayHeaders = Online.mergeHeaders(
                                Online.mergeHeaders(srcHeaders, p.header),
                                fr.header);
                        Online.Episode real = new Online.Episode();
                        real.name = ep.name; real.url = fr.url;
                        playOnlineDirect(s, vod, line, real);
                    } else tryParse(s, vod, line, ep, pageUrl, srcHeaders, cands, idx + 1, gen);
                });
            });
        } else { // type 0: load parse page in WebView and sniff media
            Map<String, String> sniffHdrs =
                    Online.mergeHeaders(srcHeaders, p.header);
            sniffUrl(req, sniffHdrs, gen, found -> {
                if (gen != onlineGen) return;
                if (found != null) {
                    onlinePlayHeaders = sniffHdrs.isEmpty() ? null : sniffHdrs;
                    Online.Episode real = new Online.Episode();
                    real.name = ep.name; real.url = found;
                    playOnlineDirect(s, vod, line, real);
                } else tryParse(s, vod, line, ep, pageUrl, srcHeaders, cands, idx + 1, gen);
            });
        }
    }
    interface SniffCb { void done(String url); }
    /** Load a page in a hidden WebView, report first m3u8/mp4 request
     *  (or <video> src). 20s timeout -> null. */
    void sniffUrl(String pageUrl, Map<String, String> hdrs, int gen, SniffCb cb) {
        android.webkit.WebView wv = new android.webkit.WebView(this);
        final boolean[] done = {false};
        android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable finish = () -> {};
        final Runnable[] timeoutRef = new Runnable[1];
        java.util.function.Consumer<String> complete = url -> {
            if (done[0]) return;
            done[0] = true;
            if (timeoutRef[0] != null) h.removeCallbacks(timeoutRef[0]);
            try { wv.stopLoading(); wv.destroy(); } catch (Exception ignored) {}
            cb.done(url);
        };
        timeoutRef[0] = () -> complete.accept(null);
        h.postDelayed(timeoutRef[0], 20000);
        wv.getSettings().setJavaScriptEnabled(true);
        wv.getSettings().setDomStorageEnabled(true);
        wv.getSettings().setMediaPlaybackRequiresUserGesture(false);
        String ua = hdrs == null ? null : hdrs.get("user-agent");
        if (ua == null && hdrs != null) ua = hdrs.get("User-Agent");
        if (ua != null) wv.getSettings().setUserAgentString(ua);
        wv.setWebViewClient(new android.webkit.WebViewClient() {
            @Override public android.webkit.WebResourceResponse shouldInterceptRequest(
                    android.webkit.WebView view, android.webkit.WebResourceRequest req) {
                String u = req.getUrl() == null ? "" : req.getUrl().toString();
                if (Online.isDirectPlayable(u) && !u.contains("favicon"))
                    h.post(() -> complete.accept(u));
                return null;
            }
            @Override public void onPageFinished(android.webkit.WebView view, String url) {
                view.evaluateJavascript(
                        "(function(){var v=document.querySelector('video');"
                        + "return v?(v.currentSrc||v.src||''):'';})()",
                        val -> {
                            String u = val == null ? "" : val.replace("\"", "").trim();
                            if (Online.isDirectPlayable(u)) complete.accept(u);
                        });
            }
        });
        Map<String, String> extra = new HashMap<>();
        if (hdrs != null) for (Map.Entry<String, String> e : hdrs.entrySet())
            if (!e.getKey().equalsIgnoreCase("user-agent")) extra.put(e.getKey(), e.getValue());
        wv.loadUrl(pageUrl, extra);
    }
    void playOnlineDirect(Online.Site s, Online.Vod vod, Online.Line line, Online.Episode ep) {
        if (s == null || vod == null || line == null || ep == null
                || ep.url == null || ep.url.isEmpty()) {
            showPlayError("点播放", new IllegalStateException("在线播放地址为空"));
            return;
        }
        try { playOnlineDirectInner(s, vod, line, ep); }
        catch (Throwable t) { showPlayError("打开在线播放", t); }
    }
    void playOnlineDirectInner(Online.Site s, Online.Vod vod, Online.Line line, Online.Episode ep) {
        resolveToken++; // address resolved, watchdog stands down
        Core.Item it = new Core.Item();
        it.title = vod.name;
        it.videoUrl = ep.url;
        applyOnlinePic(it, s, vod);
        it.fileName = ep.name;
        it.category = line.name;
        it.srcId = "online:" + s.key;
        it.srcName = s.name;
        curOnlineSite = s; curOnlineVod = vod;
        curOnlineLine = line.name; curOnlineEp = ep.name;
        onlineReturn = () -> {
            // Land back on the line last tried (auto-switch may have
            // walked past the line the user originally picked).
            List<Online.Line> ls = Online.parsePlayLines(vod.playFrom, vod.playUrl);
            int idx = 0;
            for (int i = 0; i < ls.size(); i++)
                if (ls.get(i).name.equals(curOnlineLine)) idx = i;
            showOnlineDetail(s, vod, idx);
        };
        prefs.edit().putString("online_last_" + md5(s.key + "|" + vod.id),
                line.name + "\u0001" + ep.name + "\u0001" + ep.url).apply();
        long pos = safeLong("pos_" + md5(ep.url), 0);
        if (ep.name.equals(onlineResumeEp) && onlineResumePos > pos)
            pos = onlineResumePos;
        onlineResumePos = 0; onlineResumeEp = "";
        crumb("5 直链就绪，释放缓存进播放器");
        // Decoder + proxy allocate next; drop poster/python caches so
        // a big library + hero + spider instances can't OOM the play.
        try { memCache.trimToSize(memCache.maxSize() / 4); } catch (Throwable ignored) {}
        try { placeholderCache.clear(); } catch (Throwable ignored) {}
        PySpider.releaseCache(this);
        showPlayerKeep(it, pos > 5000 ? pos : 0);
    }

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
}
