package com.lurt.mobile;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.io.BufferedReader;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * User scripts, read from the app's own scripts folder.
 *
 * A script is a .user.js file with a ==UserScript== header; the parts that decide whether it
 * runs on a page are @match and @include (and @exclude to hold back), with @match written the
 * way Tampermonkey and ScriptCat write it. The script runs in the page itself, wrapped so a
 * broken one cannot take the page down with it, and has the handful of GM_* calls that most
 * scripts actually use.
 */
final class Scripts {
    private static final Pattern HEAD = Pattern.compile("//\\s*==UserScript==([\\s\\S]*?)//\\s*==/UserScript==");

    static final class Script {
        String name = "";
        String version = "";
        String runAt = "document-idle";
        final List<String> matches = new ArrayList<>();
        final List<String> includes = new ArrayList<>();
        final List<String> excludes = new ArrayList<>();
        String code = "";

        /** Whether this script wants this page. */
        boolean wants(String url) {
            for (String e : excludes) {
                if (hits(e, url)) return false;
            }
            for (String m : matches) {
                if (hits(m, url)) return true;
            }
            for (String i : includes) {
                if (hits(i, url)) return true;
            }
            return false;
        }
    }

    private final File dir;

    Scripts(Context c) {
        dir = new File(c.getFilesDir(), "scripts");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
    }

    File dir() {
        return dir;
    }

    /** Every script that could be read; a file with a broken header is skipped. */
    List<Script> all() {
        List<Script> out = new ArrayList<>();
        File[] files = dir.listFiles();
        if (files == null) return out;
        for (File f : files) {
            if (!f.isFile() || !f.getName().endsWith(".js")) continue;
            Script s = parse(read(f));
            if (s != null) out.add(s);
        }
        return out;
    }

    /** The code to run on this address, or "" when nothing wants it. */
    String injection(String url, String at) {
        StringBuilder sb = new StringBuilder();
        for (Script s : all()) {
            if (!s.wants(url)) continue;
            // @run-at document-start goes in early; everything else waits for the page.
            boolean early = "document-start".equals(s.runAt);
            if (early != "start".equals(at)) continue;
            sb.append(wrap(s));
        }
        return sb.toString();
    }

    int count() {
        return all().size();
    }

    private static String wrap(Script s) {
        String meta = "{\"script\":{\"name\":" + js(s.name) + ",\"version\":" + js(s.version) + "}}";
        // The GM calls most scripts need, kept to the ones that cost nothing to provide.
        return "(function(){try{"
                + "var __p='lurt.'+location.host+'.';"
                + "var GM_info=" + meta + ";"
                + "var unsafeWindow=window;"
                + "function GM_getValue(k,d){try{var v=localStorage.getItem(__p+k);return v===null?d:JSON.parse(v)}catch(e){return d}}"
                + "function GM_setValue(k,v){try{localStorage.setItem(__p+k,JSON.stringify(v))}catch(e){}}"
                + "function GM_deleteValue(k){try{localStorage.removeItem(__p+k)}catch(e){}}"
                + "function GM_listValues(){var o=[];for(var i=0;i<localStorage.length;i++){var k=localStorage.key(i);if(k&&k.indexOf(__p)===0)o.push(k.slice(__p.length))}return o}"
                + "function GM_log(){try{console.log.apply(console,arguments)}catch(e){}}"
                + "function GM_addStyle(c){var s=document.createElement('style');s.textContent=c;(document.head||document.documentElement).appendChild(s);return s}"
                + "function GM_notification(o){try{console.log('[GM_notification]',o&&o.text)}catch(e){}}"
                + "(function(GM_info,GM_getValue,GM_setValue,GM_deleteValue,GM_listValues,GM_log,GM_addStyle,GM_notification,unsafeWindow){\n"
                + s.code
                + "\n}).call(window,GM_info,GM_getValue,GM_setValue,GM_deleteValue,GM_listValues,GM_log,GM_addStyle,GM_notification,unsafeWindow);"
                + "}catch(e){console.error('[Lurt] script error: '+e)}})();\n";
    }

    private static String js(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"':
                    b.append("\\\"");
                    break;
                case '\\':
                    b.append("\\\\");
                    break;
                case '\n':
                    b.append("\\n");
                    break;
                case '\r':
                    break;
                default:
                    b.append(c);
            }
        }
        return b.append('"').toString();
    }

    private static String read(File f) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"))) {
            StringBuilder sb = new StringBuilder();
            char[] buf = new char[8192];
            int n;
            while ((n = r.read(buf)) > 0) sb.append(buf, 0, n);
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private static Script parse(String src) {
        if (src.isEmpty()) return null;
        Matcher m = HEAD.matcher(src);
        if (!m.find()) return null;
        Script s = new Script();
        s.code = src.substring(m.end());
        String[] lines = m.group(1).split("\n");
        for (String raw : lines) {
            String line = raw.trim();
            if (line.startsWith("//")) line = line.substring(2).trim();
            if (!line.startsWith("@")) continue;
            int sp = line.indexOf(' ');
            if (sp < 0) continue;
            String key = line.substring(1, sp).trim();
            String val = line.substring(sp + 1).trim();
            switch (key) {
                case "name":
                    s.name = val;
                    break;
                case "version":
                    s.version = val;
                    break;
                case "run-at":
                    s.runAt = val;
                    break;
                case "match":
                    s.matches.add(val);
                    break;
                case "include":
                    s.includes.add(val);
                    break;
                case "exclude":
                    s.excludes.add(val);
                    break;
                default:
                    break;
            }
        }
        if (s.name.isEmpty()) s.name = "Unnamed script";
        return s;
    }

    /** One @match pattern against one address: * stands for anything. */
    static boolean hits(String pattern, String url) {
        String p = pattern.trim();
        if (p.isEmpty()) return false;
        if (p.indexOf('*') < 0) return url.startsWith(p) || url.contains(p);
        StringBuilder re = new StringBuilder("^");
        for (char c : p.toCharArray()) {
            if (c == '*') re.append(".*");
            else re.append(Pattern.quote(String.valueOf(c)));
        }
        re.append('$');
        try {
            return url.matches(re.toString());
        } catch (Exception e) {
            return false;
        }
    }
}
