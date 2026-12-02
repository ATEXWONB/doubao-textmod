package com.doubao.textmod;

import android.app.Activity;
import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.util.Log;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam;

public class XposedInit implements IXposedHookLoadPackage {

    static final String TAG = "DoubaoTextMod";
    private static final String ACTION_EXPORT = "com.doubao.textmod.EXPORT";
    private static volatile boolean receiverReady = false;

    @Override
    public void handleLoadPackage(LoadPackageParam lpparam) throws Throwable {
        if (!TextOverride.TARGET.equals(lpparam.packageName)) return;
        Log.e(TAG, "handleLoadPackage v1.3 " + lpparam.processName);
        try { hookSetText(); Log.e(TAG, "step setText ok"); } catch (Throwable t) { Log.e(TAG, "step setText fail " + t); }
        try { hookLongClick(); Log.e(TAG, "step longClick ok"); } catch (Throwable t) { Log.e(TAG, "step longClick fail " + t); }
        try { MemoryProbe.install(lpparam.classLoader); Log.e(TAG, "step memprobe ok"); } catch (Throwable t) { Log.e(TAG, "step memprobe fail " + t); }
        try { BlockHook.install(lpparam.classLoader, lpparam.appInfo.sourceDir); Log.e(TAG, "step block ok"); } catch (Throwable t) { Log.e(TAG, "step block fail " + t); }
        try { hookApplication(); Log.e(TAG, "step application ok"); } catch (Throwable t) { Log.e(TAG, "step application fail " + t); }
        try { hookResume(); Log.e(TAG, "step resume ok"); } catch (Throwable t) { Log.e(TAG, "step resume fail " + t); }
        try { hookViewRoot(lpparam.classLoader); Log.e(TAG, "step viewroot ok"); } catch (Throwable t) { Log.e(TAG, "step viewroot fail " + t); }
    }

    private void hookViewRoot(ClassLoader cl) {
        Class<?> vr = XposedHelpers.findClass("android.view.ViewRootImpl", cl);
        XposedBridge.hookAllMethods(vr, "setView", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    Object a0 = param.args[0];
                    Log.e(TAG, "viewroot setView");
                    if (a0 instanceof View) FloatBall.attachFromView((View) a0);
                } catch (Throwable t) {
                    Log.e(TAG, "viewroot attach fail " + t);
                }
            }
        });
    }

    private void hookApplication() {
        XC_MethodHook hook = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    Application app = (Application) param.args[0];
                    installReceiver(app);
                    MemoryProbe.attach(app);
                } catch (Throwable t) {
                    Log.e(TAG, "receiver install fail " + t);
                }
            }
        };
        XposedHelpers.findAndHookMethod("android.app.Instrumentation",
                XposedInit.class.getClassLoader(), "callApplicationOnCreate", Application.class, hook);
    }

    private void hookResume() {
        XposedHelpers.findAndHookMethod("android.app.Instrumentation",
                XposedInit.class.getClassLoader(), "callActivityOnResume", Activity.class,
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            Activity a = (Activity) param.args[0];
                            Log.e(TAG, "resume " + (a == null ? "null" : a.getClass().getName()));
                            if (a != null) { FloatBall.attach(a); StartupUi.maybeShow(a); }
                        } catch (Throwable t) {
                            Log.e(TAG, "resume attach fail " + t);
                        }
                    }
                });
    }

    private void installReceiver(final Context ctx) {
        if (receiverReady) return;
        receiverReady = true;
        BroadcastReceiver r = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                final boolean all = intent.getBooleanExtra("all", true);
                Log.e(TAG, "export request all=" + all);
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            String p = all ? Export.exportAll(ctx) : Export.exportCurrent(ctx);
                            Log.e(TAG, "exported -> " + p);
                        } catch (Throwable t) {
                            Log.e(TAG, "export failed -> " + t);
                        }
                    }
                }).start();
            }
        };
        IntentFilter f = new IntentFilter(ACTION_EXPORT);
        try {
            if (Build.VERSION.SDK_INT >= 33) ctx.registerReceiver(r, f, Context.RECEIVER_EXPORTED);
            else ctx.registerReceiver(r, f);
            Log.e(TAG, "export receiver ready");
        } catch (Throwable t) {
            receiverReady = false;
            Log.e(TAG, "registerReceiver fail " + t);
        }
    }

    private void hookSetText() {
        XC_MethodHook hook = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    Object self = param.thisObject;
                    if (self instanceof TextView) FloatBall.maybeAttach(((TextView) self).getContext());
                } catch (Throwable ignored) { }
                if (TextOverride.isBypassed()) return;
                try {
                    Object arg = param.args[0];
                    if (!(arg instanceof CharSequence)) return;
                    CharSequence out = TextOverride.rewrite((CharSequence) arg);
                    if (out != null) param.args[0] = out;
                } catch (Throwable ignored) { }
            }
        };
        try {
            XposedHelpers.findAndHookMethod(TextView.class, "setText",
                    CharSequence.class, TextView.BufferType.class, hook);
        } catch (Throwable t) {
            Log.e(TAG, "hook setText(BufferType) fail " + t);
        }
        try {
            XposedHelpers.findAndHookMethod(TextView.class, "setText", CharSequence.class, hook);
        } catch (Throwable t) {
            Log.e(TAG, "hook setText fail " + t);
        }
    }

    private void hookLongClick() {
        XposedHelpers.findAndHookMethod(View.class, "performLongClick", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    Object self = param.thisObject;
                    if (!(self instanceof TextView)) return;
                    if (self instanceof EditText) return;
                    TextView tv = (TextView) self;
                    if (tv.getId() == FloatBall.BALL_ID) return;
                    if (!tv.isShown()) return;
                    CharSequence cs = tv.getText();
                    if (cs == null) return;
                    String s = cs.toString().trim();
                    if (s.length() < 2 || s.length() > 5000) return;
                    Ui.show(tv, s);
                } catch (Throwable ignored) { }
            }
        });
    }
}
