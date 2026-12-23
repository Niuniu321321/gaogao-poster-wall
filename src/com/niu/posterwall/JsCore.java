package com.niu.posterwall;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure-Java half of the JS spider runtime (v0.7.18, learned from
 * Koreplay's plugin/runtime split; implementation is our own):
 * source transform + call harness, desktop-testable without Android.
 *
 * User-added CatVod-style JS spiders arrive as ES modules importing
 * helpers from 'assets://js/lib/cat.js' etc. We strip imports (the
 * shim provides those names as globals), capture the default export
 * into globalThis.__spider, and fall back to a drpy `var rule = {...}`
 * adapter when the file is a drpy rule instead.
 */
public class JsCore {

    private static final Pattern IMPORT_FROM = Pattern.compile(
            "(?ms)^[ \\t]*import\\s+[\\s\\S]*?\\sfrom\\s*['\"][^'\"]*['\"];?[ \\t]*$");
    private static final Pattern IMPORT_BARE = Pattern.compile(
            "(?m)^[ \\t]*import\\s*['\"][^'\"]*['\"];?[ \\t]*$");
    private static final Pattern EXPORT_DEFAULT = Pattern.compile(
            "(?m)^[ \\t]*export\\s+default\\s+");
    private static final Pattern EXPORT_NAMED_FN = Pattern.compile(
            "(?m)^[ \\t]*export\\s+(async\\s+function|function|const|let|var)\\s+([A-Za-z_$][\\w$]*)");
    private static final Pattern EXPORT_LIST = Pattern.compile(
            "(?m)^[ \\t]*export\\s*\\{[^}]*\\};?[ \\t]*$");

    /** Transform spider module source into a plain script that sets
     *  globalThis.__spider (or leaves a drpy `rule` for the adapter). */
    public static String transform(String src) {
        if (src == null) return "";
        String s = src;
        s = IMPORT_FROM.matcher(s).replaceAll("");
        s = IMPORT_BARE.matcher(s).replaceAll("");
        s = EXPORT_LIST.matcher(s).replaceAll("");
        Matcher named = EXPORT_NAMED_FN.matcher(s);
        StringBuilder names = new StringBuilder();
        while (named.find()) {
            if (names.length() > 0) names.append(',');
            names.append(named.group(2)).append(':').append(named.group(2));
        }
        s = EXPORT_NAMED_FN.matcher(s).replaceAll("$1 $2");
        boolean hasDefault = EXPORT_DEFAULT.matcher(s).find();
        s = EXPORT_DEFAULT.matcher(s).replaceFirst("globalThis.__spider = ");
        s = s.replace("module.exports", "globalThis.__spider");
        StringBuilder tail = new StringBuilder();
        if (!hasDefault && names.length() > 0) {
            tail.append("\nif (!globalThis.__spider) globalThis.__spider = {")
                .append(names).append("};");
        }
        tail.append("\nif (!globalThis.__spider && typeof rule !== 'undefined')"
                + " globalThis.__spider = globalThis.__drpySpider(rule);");
        return s + tail;
    }

    public static boolean looksLikeSpider(String src) {
        if (src == null) return false;
        return src.contains("export default") || src.contains("__jsEvalReturn")
                || src.contains("module.exports")
                || Pattern.compile("(?m)^\\s*(var|let|const)\\s+rule\\s*=").matcher(src).find()
                || src.contains("async function home") || src.contains("function home(");
    }

    /**
     * Harness: init(ext) once, then call the action with TVBox-shaped
     * args; result/error land in globals Java polls while pumping
     * timers. Actions mirror the py runner: home/category/detail/
     * search/player.
     */
    public static String harness(String action, String argsJson, String ext) {
        return "globalThis.__done=false;globalThis.__result='';globalThis.__error='';"
            + "(async function(){try{"
            + "var sp=globalThis.__spider;"
            + "if(!sp) throw new Error('JS 源没有导出 spider（export default / rule 都没找到）');"
            + "if(!globalThis.__inited){globalThis.__inited=true;"
            + "if(sp.init) await sp.init(" + jsString(ext == null ? "" : ext) + ");}"
            + "var a=" + (argsJson == null || argsJson.isEmpty() ? "{}" : argsJson) + ";"
            + "var r;"
            + "switch(" + jsString(action) + "){"
            + "case 'home': r=sp.home?await sp.home(false):{};"
            + " if(sp.homeVod){try{var hv=await sp.homeVod();"
            + "  if(hv&&hv.list&&hv.list.length) r.list=hv.list;}catch(e){}} break;"
            + "case 'category': r=await sp.category(a.tid,a.pg||1,false,{}); break;"
            + "case 'detail': r=await sp.detail(a.id); break;"
            + "case 'search': r=await sp.search(a.key,false,a.pg||1); break;"
            + "case 'player': r=await sp.play(a.flag,a.id,[]); break;"
            + "default: throw new Error('unknown action '+ " + jsString(action) + ");}"
            + "globalThis.__result=typeof r==='string'?r:JSON.stringify(r||{});"
            + "}catch(e){globalThis.__error=String(e&&e.stack||e);}"
            + "globalThis.__done=true;})();";
    }

    public static String jsString(String s) {
        StringBuilder sb = new StringBuilder("'");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '\'': sb.append("\\'"); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
            }
        }
        return sb.append('\'').toString();
    }
}
