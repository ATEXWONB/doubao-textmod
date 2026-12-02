package com.doubao.textmod;

import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

import org.luckypray.dexkit.DexKitBridge;
import org.luckypray.dexkit.query.FindClass;
import org.luckypray.dexkit.query.matchers.ClassMatcher;
import org.luckypray.dexkit.result.ClassData;

/**
 * 数据层：block 构造器上替换 text 参数，界面和落库 JSON 同时拿到改后文本。
 * 自动适配：固定类名 + DexKit 全 dex 扫描双保险，扫描结果会喂给首次启动的寻找弹窗。
 */
public class BlockHook {

    public interface ScanListener {
        void onStep(String line);
        void onFound(String name);
        void onDone(int total, boolean usedDexKit);
    }

    private static final String[] FALLBACK_CLASSES = {
            "com.larus.im.bean.message.block.TextBlock",
            "com.larus.im.bean.message.block.HeadTextBlock",
            "com.larus.im.bean.message.block.MemoryAction"
    };

    private static final Set<String> HOOKED = new HashSet<String>();
    private static ClassLoader sCL;
    private static String sApk;

    public static void install(ClassLoader cl, String apkPath) {
        sCL = cl;
        sApk = apkPath;
        int ok = 0;
        for (String name : FALLBACK_CLASSES) {
            if (hookByName(cl, name)) ok++;
        }
        XposedBridge.log("DoubaoTextMod: fixed names hooked " + ok + "/" + FALLBACK_CLASSES.length);
    }

    private static boolean hookByName(ClassLoader cl, String name) {
        try {
            Class<?> clazz = XposedHelpers.findClassIfExists(name, cl);
            if (clazz == null) return false;
            hookClass(clazz);
            return true;
        } catch (Throwable t) {
            XposedBridge.log("DoubaoTextMod: hook fail " + name + " -> " + t);
            return false;
        }
    }

    private static void hookClass(final Class<?> clazz) {
        if (!HOOKED.add(clazz.getName())) return;
        XposedBridge.hookAllConstructors(clazz, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (TextOverride.isBypassed()) return;
                Object[] args = param.args;
                if (args == null || args.length == 0) return;
                for (int i = 0; i < args.length; i++) {
                    Object a = args[i];
                    if (!(a instanceof String)) continue;
                    String rep = TextOverride.replacementFor((String) a);
                    if (rep != null) args[i] = rep;
                }
            }
        });
    }

    /** DexKit 扫描；失败则退回原生 dex 枚举。返回命中的类数 */
    public static int scan(ScanListener l) {
        int n = 0;
        boolean dexkit = false;
        try {
            List<String> names = findWithDexKit(l);
            dexkit = true;
            for (String name : names) {
                if (threadHook(name, l)) n++;
            }
        } catch (Throwable t) {
            XposedBridge.log("DoubaoTextMod: dexkit scan failed -> " + t);
            if (l != null) l.onStep("DexKit 失败，改用原生枚举：" + t);
        }
        if (!dexkit || n == 0) {
            List<String> names = findWithDexFile(l);
            for (String name : names) {
                if (threadHook(name, l)) n++;
            }
        }
        if (l != null) l.onDone(n, dexkit);
        return n;
    }

    private static boolean threadHook(String name, ScanListener l) {
        try {
            Class<?> c = XposedHelpers.findClassIfExists(name, sCL);
            if (c == null) return false;
            boolean already = HOOKED.contains(name);
            hookClass(c);
            XposedBridge.log("DoubaoTextMod: found " + name);
            if (l != null) l.onFound(name + (already ? "（已挂载）" : ""));
            return true;
        } catch (Throwable t) {
            if (l != null) l.onStep("跳过 " + name + "：" + t);
            return false;
        }
    }

    private static boolean sNativeOk = false;

    /** 加载 libdexkit.so：优先系统路径，其次从模块 apk 里抽出来再 load */
    private static boolean loadNative(ScanListener l) {
        if (sNativeOk) return true;
        try {
            System.loadLibrary("dexkit");
            sNativeOk = true;
            if (l != null) l.onStep("libdexkit.so 已加载（系统路径）");
            return true;
        } catch (Throwable ignored) { }
        android.content.Context ctx = null;
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            java.lang.reflect.Method m = at.getMethod("currentApplication");
            m.setAccessible(true);
            ctx = (android.content.Context) m.invoke(null);
        } catch (Throwable ignored) { }
        String apk = null;
        try {
            java.security.CodeSource cs = BlockHook.class.getProtectionDomain().getCodeSource();
            if (cs != null && cs.getLocation() != null) {
                apk = android.net.Uri.decode(cs.getLocation().getPath());
            }
        } catch (Throwable ignored) { }
        if (apk == null && ctx != null) {
            try {
                apk = ctx.getPackageManager().getPackageInfo("com.doubao.textmod", 0).applicationInfo.sourceDir;
            } catch (Throwable t) {
                try {
                    for (android.content.pm.PackageInfo pi : ctx.getPackageManager().getInstalledPackages(0)) {
                        if (pi.packageName.endsWith(".textmod")) { apk = pi.applicationInfo.sourceDir; break; }
                    }
                } catch (Throwable ignored) { }
            }
        }
        XposedBridge.log("DoubaoTextMod: native dbg apk=" + apk + " ctx=" + (ctx != null));
        if (apk == null || ctx == null) {
            if (l != null) l.onStep("libdexkit.so 加载失败：apk/context 不可用");
            return false;
        }
        try {
            java.util.zip.ZipFile zf = new java.util.zip.ZipFile(apk);
            String entry = null;
            for (String abi : android.os.Build.SUPPORTED_ABIS) {
                String n = "lib/" + abi + "/libdexkit.so";
                if (zf.getEntry(n) != null) { entry = n; break; }
            }
            if (entry == null) {
                XposedBridge.log("DoubaoTextMod: native dbg no so in " + apk);
                zf.close();
                if (l != null) l.onStep("模块 apk 里没有 libdexkit.so");
                return false;
            }
            java.io.File out = new java.io.File(ctx.getCacheDir(), "libdexkit_boot.so");
            java.io.InputStream in = zf.getInputStream(zf.getEntry(entry));
            java.io.FileOutputStream fo = new java.io.FileOutputStream(out);
            byte[] buf = new byte[8192];
            int r;
            while ((r = in.read(buf)) > 0) fo.write(buf, 0, r);
            fo.close();
            in.close();
            zf.close();
            out.setReadable(true, false);
            out.setExecutable(true, false);
            XposedBridge.log("DoubaoTextMod: native dbg load " + out.getAbsolutePath() + " size=" + out.length());
            System.load(out.getAbsolutePath());
            sNativeOk = true;
            if (l != null) l.onStep("libdexkit.so 已从模块 apk 加载（" + entry + "）");
            return true;
        } catch (Throwable t) {
            XposedBridge.log("DoubaoTextMod: load dexkit so failed -> " + android.util.Log.getStackTraceString(t));
            if (l != null) l.onStep("libdexkit.so 加载异常：" + t);
            return false;
        }
    }

    private static List<String> findWithDexKit(ScanListener l) throws Throwable {
        List<String> names = new ArrayList<String>();
        if (sApk == null) throw new IllegalDexKit("apk path null");
        if (!loadNative(l)) throw new IllegalDexKit("libdexkit.so not loaded");
        if (l != null) l.onStep("DexKit 初始化：" + sApk);
        DexKitBridge bridge = DexKitBridge.create(sApk);
        if (bridge == null) throw new IllegalDexKit("create returned null");
        try {
            if (l != null) l.onStep("按包名 com.larus.im 查询 block 类…");
            List<ClassData> list = bridge.findClass(FindClass.create()
                    .searchPackages("com.larus.im")
                    .matcher(ClassMatcher.create()));
            if (l != null) l.onStep("包内类总数 " + list.size());
            for (ClassData cd : list) {
                String name = cd.getName();
                if (name == null) continue;
                String simple = name.substring(name.lastIndexOf('.') + 1);
                if (name.contains("$")) continue;
                if (simple.endsWith("Block") || simple.equals("MemoryAction")) {
                    names.add(name);
                }
            }
            if (l != null) l.onStep("筛出 Block 家族 " + names.size() + " 个");
        } finally {
            try { bridge.close(); } catch (Throwable ignored) { }
        }
        return names;
    }

    private static List<String> findWithDexFile(ScanListener l) {
        List<String> names = new ArrayList<String>();
        try {
            Object pathList = XposedHelpers.getObjectField(sCL, "pathList");
            Object[] elements = (Object[]) XposedHelpers.getObjectField(pathList, "dexElements");
            for (Object e : elements) {
                try {
                    Object dexFile = XposedHelpers.getObjectField(e, "dexFile");
                    if (dexFile == null) continue;
                    Enumeration<?> en = (Enumeration<?>) XposedHelpers.callMethod(dexFile, "entries");
                    while (en != null && en.hasMoreElements()) {
                        String n = String.valueOf(en.nextElement());
                        String simple = n.substring(n.lastIndexOf('/') + 1);
                        if (n.contains("message/block/")
                                && (simple.endsWith("Block") || simple.equals("MemoryAction"))) {
                            names.add(n.replace('/', '.'));
                        }
                    }
                } catch (Throwable ignored) { }
            }
        } catch (Throwable t) {
            if (l != null) l.onStep("原生枚举失败：" + t);
        }
        if (l != null) l.onStep("原生枚举命中 " + names.size() + " 个");
        return names;
    }

    private static class IllegalDexKit extends Exception {
        IllegalDexKit(String m) { super(m); }
    }
}
