package com.doubao.textmod;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

import org.json.JSONObject;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import de.robv.android.xposed.XposedHelpers;

public class TextOverride {

    public static final String TARGET = "com.larus.nova";
    private static final String PREFS = "doubao_text_override";
    private static final String KEY = "map";

    private static final ThreadLocal<Boolean> BYPASS = new ThreadLocal<Boolean>();
    private static volatile Map<String, String> cache = null;
    private static volatile long loadedAt = 0;

    public static void bypass() { BYPASS.set(Boolean.TRUE); }
    public static void unbypass() { BYPASS.remove(); }
    public static boolean isBypassed() { return BYPASS.get() != null; }

    private static Context ctx() {
        try {
            Application app = AndroidAppHelperCompat.currentApplication();
            if (app != null) return app;
        } catch (Throwable ignored) { }
        try {
            Class<?> at = XposedHelpers.findClass("android.app.ActivityThread", null);
            Object cur = XposedHelpers.callStaticMethod(at, "currentApplication");
            if (cur instanceof Application) return (Application) cur;
        } catch (Throwable ignored) { }
        return null;
    }

    private static SharedPreferences prefs() {
        Context c = ctx();
        return c == null ? null : c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static Map<String, String> load() {
        Map<String, String> m = new HashMap<String, String>();
        SharedPreferences sp = prefs();
        if (sp == null) return m;
        String json = sp.getString(KEY, "{}");
        try {
            JSONObject o = new JSONObject(json);
            Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                m.put(k, o.optString(k, ""));
            }
        } catch (Throwable ignored) { }
        return m;
    }

    public static Map<String, String> snapshot() {
        long now = SystemClock.elapsedRealtime();
        Map<String, String> m = cache;
        if (m != null && now - loadedAt < 1500) return m;
        synchronized (TextOverride.class) {
            if (cache != null && SystemClock.elapsedRealtime() - loadedAt < 1500) return cache;
            cache = load();
            loadedAt = SystemClock.elapsedRealtime();
            return cache;
        }
    }

    public static String get(String origin) { return snapshot().get(origin); }

    public static void put(String origin, String replacement) {
        Map<String, String> m = new HashMap<String, String>(snapshot());
        if (replacement == null || replacement.length() == 0) m.remove(origin);
        else m.put(origin, replacement);
        save(m);
    }

    public static void remove(String origin) {
        Map<String, String> m = new HashMap<String, String>(snapshot());
        m.remove(origin);
        save(m);
    }

    private static void save(Map<String, String> m) {
        JSONObject o = new JSONObject();
        try {
            for (Map.Entry<String, String> e : m.entrySet()) o.put(e.getKey(), e.getValue());
        } catch (Throwable ignored) { }
        SharedPreferences sp = prefs();
        if (sp != null) sp.edit().putString(KEY, o.toString()).apply();
        cache = m;
        loadedAt = SystemClock.elapsedRealtime();
    }

    /** 给 TextView 用：命中映射返回替换文 */
    public static CharSequence rewrite(CharSequence in) {
        if (in == null) return null;
        String s = in.toString();
        if (s.length() == 0) return null;
        Map<String, String> m = snapshot();
        if (m.isEmpty()) return null;
        String v = m.get(s);
        return v;
    }

    /** 给消息块构造器用：任意 String 参数命中映射就替换 */
    public static String replacementFor(String s) {
        if (s == null || s.length() == 0) return null;
        Map<String, String> m = snapshot();
        if (m.isEmpty()) return null;
        String v = m.get(s);
        if (v != null) return v;
        if (s.length() != s.trim().length()) {
            String t = s.trim();
            v = m.get(t);
            if (v != null) return v;
        }
        return null;
    }

    /** 给落库层用：在 JSON 文本里做原地替换（只处理正文块，别碰 id） */
    public static String rewriteJson(String json) {
        if (json == null || json.length() < 20) return null;
        if (!json.contains("text_block") && !json.contains("memory_tip_sub_title")) return null;
        Map<String, String> m = snapshot();
        if (m.isEmpty()) return null;
        String out = json;
        for (Map.Entry<String, String> e : m.entrySet()) {
            String k = e.getKey();
            if (k.length() == 0) continue;
            if (out.contains(k)) out = out.replace(k, e.getValue());
        }
        return out.equals(json) ? null : out;
    }

    private static class AndroidAppHelperCompat {
        static Application currentApplication() {
            try {
                Class<?> c = XposedHelpers.findClass("android.app.AndroidAppHelper", null);
                Object app = XposedHelpers.callStaticMethod(c, "currentApplication");
                return app instanceof Application ? (Application) app : null;
            } catch (Throwable t) {
                return null;
            }
        }
    }
}
