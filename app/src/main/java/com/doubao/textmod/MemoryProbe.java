package com.doubao.textmod;

import android.content.Context;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** 把豆包从服务端拉下来的“记忆”条目抓下来落到本地文件，供导出使用。 */
public class MemoryProbe {

    static final String TAG = "DoubaoTextMod";
    static final String FILE = "memory_cache.json";

    private static Context ctx;
    private static final Object LOCK = new Object();
    private static final Map<String, JSONObject> ITEMS = new LinkedHashMap<>();

    public static void install(ClassLoader cl) {
        hook(cl, "com.larus.extension.chat_extension.impl.ltm.ListBotMemoryDataV2", "savedMemory");
        hook(cl, "com.larus.extension.chat_extension.impl.ltm.ListBotMemoryData", "memories");
        hook(cl, "com.larus.extension.chat_extension.impl.ltm.BotMemoryItemV2", null);
        hook(cl, "com.larus.extension.chat_extension.impl.ltm.BotMemory", null);
        hook(cl, "com.larus.memory.summary.api.MemorySummaryData", null);
        hookLtmU(cl);
        hookLiveData(cl);
        Log.e(TAG, "MemoryProbe installed");
    }

    public static void attach(Context c) {
        ctx = c.getApplicationContext();
        load();
    }

    private static void hook(ClassLoader cl, String className, String listField) {
        try {
            Class<?> c = XposedHelpers.findClass(className, cl);
            XposedBridge.hookAllConstructors(c, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Object self = param.thisObject;
                        if (listField != null) {
                            Object v = XposedHelpers.getObjectField(self, listField);
                            if (v instanceof List) {
                                Log.e(TAG, "MEM list " + className.substring(className.lastIndexOf('.') + 1)
                                        + " size=" + ((List<?>) v).size());
                                for (Object o : (List<?>) v) record(o);
                            }
                        } else {
                            record(self);
                        }
                    } catch (Throwable t) {
                        Log.e(TAG, "MEM hook fail " + t);
                    }
                }
            });
        } catch (Throwable t) {
            Log.e(TAG, "MEM class miss " + className + " " + t);
        }
    }

    private static void hookLtmU(ClassLoader cl) {
        try {
            final Class<?> c = XposedHelpers.findClass("com.larus.extension.chat_extension.impl.ltm.u", cl);
            XposedBridge.hookAllConstructors(c, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        recordU(param.thisObject);
                    } catch (Throwable t) { Log.e(TAG, "MEM u fail " + t); }
                }
            });
            Log.e(TAG, "MEM hook ltm.u ok");
        } catch (Throwable t) { Log.e(TAG, "MEM class miss ltm.u " + t); }
    }

    private static void hookLiveData(ClassLoader cl) {
        try {
            Class<?> c = XposedHelpers.findClass("androidx.lifecycle.LiveData", cl);
            XposedBridge.hookAllMethods(c, "setValue", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Object v = param.args[0];
                        if (v instanceof List) {
                            for (Object o : (List<?>) v) {
                                if (o != null && o.getClass().getName().contains("chat_extension.impl.ltm")) recordU(o);
                            }
                        }
                    } catch (Throwable ignored) { }
                }
            });
            Log.e(TAG, "MEM hook livedata ok");
        } catch (Throwable t) { Log.e(TAG, "MEM class miss livedata " + t); }
    }

    private static void recordU(Object o) {
        if (o == null) return;
        try {
            String id = field(o, "a");
            String content = field(o, "b");
            String date = field(o, "d");
            if (content == null || content.trim().length() == 0) return;
            if (content.trim().equals("-1")) return;
            if (id == null || id.startsWith("-1")) id = String.valueOf(content.hashCode());
            synchronized (LOCK) {
                JSONObject it = new JSONObject();
                it.put("id", id);
                it.put("content", content);
                if (date != null && date.length() > 0) it.put("date", date);
                JSONObject oldIt = ITEMS.get(id);
                boolean same = oldIt != null && content.equals(oldIt.optString("content"))
                        && String.valueOf(date).equals(oldIt.optString("date"));
                ITEMS.put(id, it);
                if (!same) Log.e(TAG, "MEM item id=" + id + " date=" + date + " len=" + content.length());
                save();
            }
        } catch (Throwable t) {
            Log.e(TAG, "MEM u fail " + t);
        }
    }

    private static void dumpFields(String tag, Object o) {
        if (o == null) return;
        StringBuilder sb = new StringBuilder();
        for (Field f : o.getClass().getDeclaredFields()) {
            try {
                f.setAccessible(true);
                Object v = f.get(o);
                String sv = v == null ? "null" : String.valueOf(v);
                if (sv.length() > 120) sv = sv.substring(0, 120) + "…";
                sb.append(f.getName()).append("=").append(sv).append(" | ");
            } catch (Throwable ignored) { }
        }
        Log.e(TAG, "MEM dump " + tag + " " + o.getClass().getSimpleName() + " :: " + sb);
    }

    private static String field(Object o, String... names) {
        for (String n : names) {
            try {
                Object v = XposedHelpers.getObjectField(o, n);
                if (v != null) return String.valueOf(v);
            } catch (Throwable ignored) { }
        }
        return null;
    }

    private static void record(Object o) {
        if (o == null) return;
        String content = field(o, "content", "memoryContent", "text", "summary");
        if (content == null || content.trim().length() == 0) return;
        String id = field(o, "id", "memoryId", "memory_id");
        String date = field(o, "date", "createTime", "create_time", "time", "updateTime");
        if (id == null) id = String.valueOf(content.hashCode());
        synchronized (LOCK) {
            JSONObject it = new JSONObject();
            try {
                it.put("id", id);
                it.put("content", content);
                if (date != null) it.put("date", date);
            } catch (Throwable ignored) { }
            ITEMS.put(id, it);
            Log.e(TAG, "MEM item id=" + id + " date=" + date + " len=" + content.length()
                    + " head=" + content.substring(0, Math.min(40, content.length())).replace('\n', ' '));
            save();
        }
    }

    private static File file() {
        if (ctx == null) return null;
        return new File(ctx.getFilesDir(), FILE);
    }

    private static void save() {
        File f = file();
        if (f == null) return;
        try {
            JSONObject root = new JSONObject();
            root.put("updated", System.currentTimeMillis());
            JSONArray arr = new JSONArray();
            for (JSONObject o : ITEMS.values()) arr.put(o);
            root.put("items", arr);
            root.put("count", arr.length());
            FileOutputStream fos = new FileOutputStream(f);
            fos.write(root.toString().getBytes("UTF-8"));
            fos.close();
        } catch (Throwable t) {
            Log.e(TAG, "MEM save fail " + t);
        }
    }

    private static void load() {
        File f = file();
        if (f == null || !f.exists()) return;
        try {
            BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String l;
            while ((l = br.readLine()) != null) sb.append(l);
            br.close();
            JSONObject root = new JSONObject(sb.toString());
            JSONArray arr = root.optJSONArray("items");
            if (arr == null) return;
            synchronized (LOCK) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o != null) ITEMS.put(o.optString("id"), o);
                }
                Log.e(TAG, "MEM loaded " + ITEMS.size());
            }
        } catch (Throwable t) {
            Log.e(TAG, "MEM load fail " + t);
        }
    }

    /** 供导出使用：返回 {"count":n,"items":[...]} 或 null */
    public static JSONObject snapshot(Context c) {
        File f = new File(c.getFilesDir(), FILE);
        if (!f.exists()) return null;
        try {
            BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String l;
            while ((l = br.readLine()) != null) sb.append(l);
            br.close();
            return new JSONObject(sb.toString());
        } catch (Throwable t) {
            return null;
        }
    }
}
