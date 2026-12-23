package com.niu.posterwall;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Plugin architecture, phase 1 (v0.7.21, pure Java, desktop-testable).
 *
 * Shape learned from Koreplay's open plugin design (registry +
 * entry registration, host API versioning, catalog entries carrying
 * abi/sha256/minHostApi, enable/disable with failure isolation);
 * all code here is written for GAOGAO, nothing copied.
 *
 * What is real in this phase:
 *  - a manifest model + registry; the built-in layers (local
 *    library, online sources, Python / QuickJS / jar runtimes)
 *    register into it with ids, versions, entry points and
 *    capabilities, so their state is one list instead of scattered
 *    hard-coded text;
 *  - host API compatibility checks (min/max host API, abi, minSdk)
 *    with plain-language refusal reasons;
 *  - runtime plugins can be safely disabled: the online page then
 *    locks that source kind instead of running it. Core layers
 *    (local library, online sources) cannot be disabled and say so;
 *  - an external manifest / catalog validation entry point:
 *    parse + validate + pick the best compatible version. Actual
 *    downloading/loading of external plugin code is NOT wired yet;
 *    the validated manifest is the interface it will plug into.
 *
 * Nothing here adds built-in sources; the media route stays
 * 115 + CloudDrive2 WebDAV with local posters/.nfo.
 */
public class Plugin {

    /** Host API version plugins declare compatibility against. */
    public static final int HOST_API = 1;
    public static final int HOST_MIN_SDK = 26;

    public static final String KIND_CORE = "core";
    public static final String KIND_RUNTIME = "runtime";
    public static final String KIND_EXTERNAL = "external";

    // Entry point kinds a plugin may register (host consumes them
    // in registration order, like Koreplay's navTab/settings/page).
    public static final String ENTRY_NAV = "nav";
    public static final String ENTRY_SETTINGS = "settings";
    public static final String ENTRY_PAGE = "page";
    public static final String ENTRY_RUNTIME = "runtime";

    public static class Manifest {
        public String id = "";
        public String name = "";
        public String version = "";
        public int versionCode = 0;
        public String kind = KIND_EXTERNAL;
        public String category = "";
        public String description = "";
        public int minHostApi = 1;
        public int maxHostApi = 0; // 0 = no upper bound
        public int minSdk = HOST_MIN_SDK;
        public String abi = "all"; // all | arm64-v8a | armeabi-v7a
        public String entry = "";  // entry class / entry point id
        public List<String> entries = new ArrayList<>();
        public List<String> capabilities = new ArrayList<>();
        public boolean core = false;      // cannot be disabled
        public boolean builtin = false;   // ships inside the APK
        public int order = 100;
        public String sha256 = "";        // external package checksum
        public String url = "";           // external package url
        public long size = 0;

        public boolean canDisable() { return !core; }
    }

    /** One registered entry point (nav tab, settings row, page...). */
    public static class Entry {
        public String pluginId = "";
        public String entryId = ""; // "<plugin>.<name>", prefixed
        public String kind = "";
        public String title = "";
        public int order = 100;
    }

    // ---------- registry ----------
    public static class Registry {
        private final Map<String, Manifest> plugins = new LinkedHashMap<>();
        private final List<Entry> entries = new ArrayList<>();

        /** Register a plugin; duplicate or invalid ids are refused
         *  (returns the refusal reason, "" on success) so one bad
         *  plugin never takes the registry down with it. */
        public String register(Manifest m) {
            String err = validateManifest(m);
            if (!err.isEmpty()) return err;
            if (plugins.containsKey(m.id))
                return "插件 id 重复：" + m.id;
            plugins.put(m.id, m);
            for (String e : m.entries) {
                Entry en = new Entry();
                en.pluginId = m.id;
                en.entryId = m.id + "." + e;
                en.kind = e;
                en.title = m.name;
                en.order = m.order;
                entries.add(en);
            }
            return "";
        }

        public List<Manifest> plugins() {
            List<Manifest> out = new ArrayList<>(plugins.values());
            Collections.sort(out, Comparator
                    .comparingInt((Manifest m) -> m.order)
                    .thenComparing(m -> m.id));
            return out;
        }

        public Manifest get(String id) { return plugins.get(id); }

        public List<Entry> entries(String kind) {
            List<Entry> out = new ArrayList<>();
            for (Entry e : entries)
                if (kind == null || kind.equals(e.kind)) out.add(e);
            Collections.sort(out, Comparator
                    .comparingInt((Entry e) -> e.order)
                    .thenComparing(e -> e.entryId));
            return out;
        }
    }

    // ---------- validation / compatibility ----------
    public static boolean validId(String id) {
        return id != null && id.matches("[a-z][a-z0-9-]{0,39}");
    }

    public static boolean validSha256(String s) {
        return s != null && s.matches("[a-fA-F0-9]{64}");
    }

    /** Structural validation; "" means the manifest is well-formed. */
    public static String validateManifest(Manifest m) {
        if (m == null) return "清单为空";
        if (!validId(m.id)) return "插件 id 不合法：" + m.id;
        if (m.name == null || m.name.trim().isEmpty()) return "插件没名字";
        if (m.version == null || m.version.trim().isEmpty())
            return "插件没版本号";
        if (m.minHostApi < 1) return "minHostApi 不合法";
        if (m.maxHostApi > 0 && m.maxHostApi < m.minHostApi)
            return "宿主 API 范围写反了";
        if (!"all".equals(m.abi) && !"arm64-v8a".equals(m.abi)
                && !"armeabi-v7a".equals(m.abi)
                && !"universal".equals(m.abi) && !"any".equals(m.abi))
            return "不支持的 abi：" + m.abi;
        if (!m.builtin) {
            if (!m.url.startsWith("http")) return "外部插件没给下载地址";
            if (!validSha256(m.sha256))
                return "外部插件没给合法的 sha256 校验值";
        }
        return "";
    }

    /** Compatibility against this host; "" means it can run here. */
    public static String compatError(Manifest m, int hostApi,
                                     String deviceAbi, int deviceSdk) {
        String err = validateManifest(m);
        if (!err.isEmpty()) return err;
        if (hostApi < m.minHostApi)
            return "需要宿主 API " + m.minHostApi + "，本机是 " + hostApi
                    + "，先更新 GAOGAO";
        if (m.maxHostApi > 0 && hostApi > m.maxHostApi)
            return "只支持到宿主 API " + m.maxHostApi + "，本机是 "
                    + hostApi + "，插件太旧";
        if (deviceSdk > 0 && deviceSdk < m.minSdk)
            return "需要安卓 API " + m.minSdk + " 以上，本机是 " + deviceSdk;
        if (deviceAbi != null && !deviceAbi.isEmpty()
                && !"all".equals(m.abi) && !"universal".equals(m.abi)
                && !"any".equals(m.abi) && !m.abi.equals(deviceAbi))
            return "是 " + m.abi + " 包，本机是 " + deviceAbi + "，装不上";
        return "";
    }

    // ---------- manifest / catalog parsing (external entry point) ----------
    public static Manifest parseManifest(String json) {
        Map<String, Object> m = Online.asMap(Online.parseJson(json));
        return m == null ? null : manifestFromMap(m);
    }

    static Manifest manifestFromMap(Map<String, Object> m) {
        Manifest p = new Manifest();
        p.id = Online.str(m, "id");
        p.name = Online.str(m, "name");
        p.version = Online.str(m, "version");
        p.versionCode = Online.num(m, "versionCode", 0);
        p.kind = orDefault(Online.str(m, "kind"), KIND_EXTERNAL);
        p.category = Online.str(m, "category");
        p.description = Online.str(m, "description");
        p.minHostApi = Online.num(m, "minHostApi",
                Online.num(m, "hostApi", 1));
        p.maxHostApi = Online.num(m, "maxHostApi", 0);
        p.minSdk = Online.num(m, "minSdk", HOST_MIN_SDK);
        p.abi = orDefault(Online.str(m, "abi"), "all");
        p.entry = Online.str(m, "entry");
        p.sha256 = Online.str(m, "sha256");
        p.url = Online.str(m, "url");
        try { p.size = Long.parseLong(Online.str(m, "size")); }
        catch (Exception ignored) { p.size = 0; }
        p.core = Boolean.TRUE.equals(m.get("core"));
        p.builtin = Boolean.TRUE.equals(m.get("builtin"));
        p.order = Online.num(m, "order", 100);
        p.entries = strList(m.get("entries"));
        p.capabilities = strList(m.get("capabilities"));
        return p;
    }

    static String orDefault(String s, String def) {
        return s == null || s.isEmpty() ? def : s;
    }

    static List<String> strList(Object o) {
        List<String> out = new ArrayList<>();
        List<Object> l = Online.asList(o);
        if (l != null) for (Object v : l)
            if (v != null && !String.valueOf(v).trim().isEmpty())
                out.add(String.valueOf(v).trim());
        return out;
    }

    /**
     * Parse a plugin catalog (Koreplay-market shape: schemaVersion +
     * entries[] each with versions[] carrying abi/url/size/sha256/
     * minHostApi) and return, per entry, the newest version that is
     * compatible with this host. Incompatible entries are dropped
     * with their reason kept in {@code skipped} when non-null, so a
     * bad entry never blocks the rest of the catalog.
     */
    public static List<Manifest> parseCatalog(String json, int hostApi,
            String deviceAbi, int deviceSdk, List<String> skipped) {
        List<Manifest> out = new ArrayList<>();
        Map<String, Object> root = Online.asMap(Online.parseJson(json));
        if (root == null) {
            if (skipped != null) skipped.add("catalog 不是 JSON 对象");
            return out;
        }
        int schema = Online.num(root, "schemaVersion", 0);
        if (schema != 1) {
            if (skipped != null)
                skipped.add("catalog schemaVersion=" + schema + "，只认 1");
            return out;
        }
        List<Object> entries = Online.asList(root.get("entries"));
        if (entries == null) return out;
        for (Object eo : entries) {
            Map<String, Object> e = Online.asMap(eo);
            if (e == null) continue;
            String id = Online.str(e, "id");
            List<Object> versions = Online.asList(e.get("versions"));
            if (versions == null || versions.isEmpty()) {
                if (skipped != null) skipped.add(id + "：没给版本");
                continue;
            }
            Manifest best = null;
            String lastErr = "";
            for (Object vo : versions) {
                Map<String, Object> v = Online.asMap(vo);
                if (v == null) continue;
                Map<String, Object> merged = new LinkedHashMap<>(e);
                merged.putAll(v);
                Manifest cand = manifestFromMap(merged);
                cand.kind = KIND_EXTERNAL;
                cand.builtin = false;
                String err = compatError(cand, hostApi, deviceAbi, deviceSdk);
                if (!err.isEmpty()) { lastErr = err; continue; }
                if (best == null || cand.versionCode > best.versionCode)
                    best = cand;
            }
            if (best != null) out.add(best);
            else if (skipped != null)
                skipped.add(id + "：" + lastErr);
        }
        return out;
    }

    // ---------- built-in layers ----------
    public static final String ID_LIBRARY = "local-library";
    public static final String ID_ONLINE = "online-source";
    public static final String ID_PY = "runtime-python";
    public static final String ID_JS = "runtime-quickjs";
    public static final String ID_JAR = "runtime-jar";

    private static Manifest builtin(String id, String name, String version,
            String kind, String desc, boolean core, int order,
            String[] entries, String[] caps) {
        Manifest m = new Manifest();
        m.id = id; m.name = name; m.version = version;
        m.kind = kind; m.description = desc;
        m.core = core; m.builtin = true; m.order = order;
        m.minHostApi = 1; m.abi = "all";
        Collections.addAll(m.entries, entries);
        Collections.addAll(m.capabilities, caps);
        return m;
    }

    /** The layers already inside the APK, registered uniformly. */
    public static Registry builtinRegistry(String appVersion) {
        Registry r = new Registry();
        r.register(builtin(ID_LIBRARY, "本地片库", appVersion, KIND_CORE,
                "115 + CloudDrive2 WebDAV 扫海报墙，认自有 poster.jpg / .nfo",
                true, 10,
                new String[]{ENTRY_NAV, ENTRY_SETTINGS},
                new String[]{"webdav", "poster-wall", "nfo"}));
        r.register(builtin(ID_ONLINE, "在线源", appVersion, KIND_CORE,
                "TVBox 配置 / 采集源 / type4 服务源，配置自己加、不内置源",
                true, 20,
                new String[]{ENTRY_NAV, ENTRY_SETTINGS},
                new String[]{"tvbox-config", "type0", "type1", "type4"}));
        r.register(builtin(ID_PY, "Python 运行时", "3.11", KIND_RUNTIME,
                "py 源本地运行（Chaquopy CPython 3.11，双 ABI）",
                false, 30,
                new String[]{ENTRY_RUNTIME},
                new String[]{"spider-py"}));
        r.register(builtin(ID_JS, "QuickJS 运行时", "2.1.0", KIND_RUNTIME,
                "猫源 JS / drpy 规则本地运行（QuickJS，双 ABI）",
                false, 40,
                new String[]{ENTRY_RUNTIME},
                new String[]{"spider-js", "drpy"}));
        r.register(builtin(ID_JAR, "jar 蜘蛛运行时", appVersion, KIND_RUNTIME,
                "csp_ jar 蜘蛛本地运行（DexClassLoader + 宿主基类）",
                false, 50,
                new String[]{ENTRY_RUNTIME},
                new String[]{"spider-jar"}));
        return r;
    }

    // ---------- runtime enable state (failure isolation) ----------
    // Static flags the online page consults before running a source
    // kind. MainActivity loads them from prefs at startup and flips
    // them from the plugin page; default all on.
    private static volatile boolean pyOn = true;
    private static volatile boolean jsOn = true;
    private static volatile boolean jarOn = true;

    public static void setRuntimeEnabled(String pluginId, boolean on) {
        if (ID_PY.equals(pluginId)) pyOn = on;
        else if (ID_JS.equals(pluginId)) jsOn = on;
        else if (ID_JAR.equals(pluginId)) jarOn = on;
    }

    public static boolean runtimeEnabled(String pluginId) {
        if (ID_PY.equals(pluginId)) return pyOn;
        if (ID_JS.equals(pluginId)) return jsOn;
        if (ID_JAR.equals(pluginId)) return jarOn;
        return true; // core layers are always on
    }

    /** Which runtime plugin a spider kind belongs to. */
    public static String runtimeIdForKind(String spiderKind) {
        if ("JS".equals(spiderKind)) return ID_JS;
        if ("jar".equals(spiderKind)) return ID_JAR;
        return ID_PY;
    }
}
