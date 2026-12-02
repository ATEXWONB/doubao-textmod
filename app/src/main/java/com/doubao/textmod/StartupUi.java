package com.doubao.textmod;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 首次启动 UI：
 * 1) 说明弹窗（作用 / 不修改聊天文本 / 只做导出）
 * 2) 自动适配扫描弹窗（转圈 + 实时列出找到的类，完成后提示重启并自杀重启）
 */
public class StartupUi {

    private static final String PREF = "doubao_textmod_ui";
    private static final String KEY_INTRO = "intro_shown";
    private static final String KEY_ADAPT = "adapted_for";

    private static final int BLUE = 0xFF3D8BFF;
    private static final int BLUE_DIM = 0xCC3D8BFF;
    private static final int CARD = 0xFF17181C;
    private static final int TEXT = 0xFFE9EEF7;
    private static final int TEXT_DIM = 0xFF9AA3B2;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static boolean introShowing = false;
    private static boolean scanShowing = false;

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    private static int dp(Context c, float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics());
    }

    private static String versionKey(Context c) {
        try {
            android.content.pm.PackageInfo pi = c.getPackageManager()
                    .getPackageInfo("com.doubao.textmod", 0);
            return pi.versionName + "|" + pi.lastUpdateTime;
        } catch (Throwable t) {
            return "unknown";
        }
    }

    public static void maybeShow(final Activity act) {
        if (act == null) return;
        try {
            if (!prefs(act).getBoolean(KEY_INTRO, false)) {
                showIntro(act);
            } else {
                maybeScan(act);
            }
        } catch (Throwable t) {
            de.robv.android.xposed.XposedBridge.log("DoubaoTextMod: startup ui failed: " + t);
        }
    }

    // ---------------- 样式 ----------------

    private static GradientDrawable cardBg(Context c) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF1D2433, CARD});
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(c, 22));
        g.setStroke(dp(c, 1.6f), BLUE);
        return g;
    }

    private static TextView title(Context c, String text, float size) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextColor(TEXT);
        t.setTextSize(size);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private static TextView body(Context c, String text, float size, int color) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextColor(color);
        t.setTextSize(size);
        t.setLineSpacing(dp(c, 4), 1f);
        return t;
    }

    private static TextView button(Context c, String text, View.OnClickListener l) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextColor(0xFFBFD8FF);
        t.setTextSize(15);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        int ph = dp(c, 18), pv = dp(c, 11);
        t.setPadding(ph, pv, ph, pv);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(c, 14));
        g.setColor(0x1A3D8BFF);
        g.setStroke(dp(c, 1.4f), BLUE_DIM);
        t.setBackground(g);
        t.setClickable(true);
        t.setOnClickListener(l);
        return t;
    }

    private static Dialog baseDialog(Activity act) {
        Dialog d = new Dialog(act);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.dimAmount = 0.55f;
            w.setAttributes(lp);
        }
        return d;
    }

    private static void sizeWindow(Dialog d, Context c, float ratio) {
        Window w = d.getWindow();
        if (w == null) return;
        int sw = c.getResources().getDisplayMetrics().widthPixels;
        w.setLayout((int) (sw * ratio), WindowManager.LayoutParams.WRAP_CONTENT);
    }

    private static LinearLayout card(Context c) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = dp(c, 22);
        box.setPadding(p, p, p, p);
        box.setBackground(cardBg(c));
        return box;
    }

    // ---------------- 说明弹窗 ----------------

    private static void showIntro(final Activity act) {
        if (introShowing) return;
        introShowing = true;
        final Context ctx = act;
        final Dialog dlg = baseDialog(act);

        LinearLayout box = card(ctx);

        box.addView(title(ctx, "豆包上下文导出", 19));

        TextView t2 = body(ctx, "Xposed 模块 · 本地只读导出", 12, 0xFF7FB2FF);
        t2.setPadding(0, dp(ctx, 3), 0, dp(ctx, 14));
        box.addView(t2);

        TextView t3 = body(ctx,
                "主要作用：把当前会话或全部会话的聊天记录，完整导出成 Markdown 文件，方便你备份、检索与整理。\n\n"
                        + "说明：本模块不会修改你的聊天文本，也不会修改或接管客户端本身；"
                        + "它只读取本地数据库，并且只提供导出功能。\n\n"
                        + "导出的文件保存在豆包自己的外部目录里，也可以指定其他路径。",
                13, TEXT_DIM);
        box.addView(t3);

        TextView ok = button(ctx, "我知道了", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try { dlg.dismiss(); } catch (Throwable ignored) { }
                introShowing = false;
                prefs(ctx).edit().putBoolean(KEY_INTRO, true).apply();
                maybeScan(act);
            }
        });
        LinearLayout.LayoutParams okLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        okLp.topMargin = dp(ctx, 18);
        box.addView(ok, okLp);

        dlg.setContentView(box);
        dlg.setCancelable(false);
        dlg.show();
        sizeWindow(dlg, ctx, 0.88f);
    }

    // ---------------- 扫描弹窗 ----------------

    private static void maybeScan(final Activity act) {
        if (scanShowing) return;
        String key = versionKey(act);
        if (key.equals(prefs(act).getString(KEY_ADAPT, ""))) return;
        scanShowing = true;
        showScan(act, key);
    }

    private static void showScan(final Activity act, final String key) {
        final Context ctx = act;
        final Dialog dlg = baseDialog(act);
        final LinearLayout box = card(ctx);

        box.addView(title(ctx, "正在寻找方法", 19));

        TextView sub = body(ctx, "首次生效或应用更新后，自动扫描 dex 定位需要挂载的类", 12, TEXT_DIM);
        sub.setPadding(0, dp(ctx, 4), 0, dp(ctx, 14));
        box.addView(sub);

        final ProgressBar bar = new ProgressBar(ctx);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(dp(ctx, 34), dp(ctx, 34));
        barLp.gravity = Gravity.CENTER_HORIZONTAL;
        box.addView(bar, barLp);

        final TextView status = body(ctx, "准备扫描…", 13, TEXT);
        status.setGravity(Gravity.CENTER_HORIZONTAL);
        status.setPadding(0, dp(ctx, 12), 0, dp(ctx, 10));
        box.addView(status);

        final TextView log = body(ctx, "", 11, 0xFF8FB6FF);
        log.setLineSpacing(dp(ctx, 3), 1f);

        ScrollView sv = new ScrollView(ctx);
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 210));
        sv.setBackground(logBg(ctx));
        int sp = dp(ctx, 10);
        sv.setPadding(sp, sp, sp, sp);
        sv.addView(log, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(sv, svLp);

        dlg.setContentView(box);
        dlg.setCancelable(false);
        dlg.show();
        sizeWindow(dlg, ctx, 0.9f);

        new Thread(new Runnable() {
            @Override
            public void run() {
                BlockHook.scan(new BlockHook.ScanListener() {
                    @Override
                    public void onStep(String line) {
                        MAIN.post(new Runnable() {
                            @Override
                            public void run() {
                                status.setText(line);
                                append(log, "· " + line);
                            }
                        });
                    }

                    @Override
                    public void onFound(String name) {
                        MAIN.post(new Runnable() {
                            @Override
                            public void run() {
                                append(log, "✓ " + name);
                            }
                        });
                    }

                    @Override
                    public void onDone(final int total, final boolean dexkit) {
                        MAIN.post(new Runnable() {
                            @Override
                            public void run() {
                                bar.setVisibility(View.GONE);
                                final String doneText = "寻找完成：共挂载 " + total + " 个类"
                                        + (dexkit ? "（DexKit）" : "（原生枚举）");
                                status.setText(doneText);
                                append(log, "准备重启应用…");
                                countdown(act, key, status, doneText, 3);
                            }
                        });
                    }
                });
            }
        }).start();
    }

    private static GradientDrawable logBg(Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(c, 12));
        g.setColor(0x1A0B1220);
        g.setStroke(dp(c, 1f), 0x333D8BFF);
        return g;
    }

    private static void append(TextView tv, String line) {
        CharSequence old = tv.getText();
        String s = (old == null ? "" : old.toString());
        if (s.length() > 4000) s = s.substring(s.length() - 4000);
        tv.setText(s.length() == 0 ? line : (s + "\n" + line));
    }

    private static void countdown(final Activity act, final String key,
                                  final TextView status, final String base, final int from) {
        if (from <= 0) {
            restart(act, key);
            return;
        }
        status.setText(base + "\n" + from + " 秒后重启应用");
        MAIN.postDelayed(new Runnable() {
            @Override
            public void run() {
                countdown(act, key, status, base, from - 1);
            }
        }, 1000);
    }

    private static void restart(Activity act, String key) {
        try {
            prefs(act).edit().putString(KEY_ADAPT, key).commit();
        } catch (Throwable ignored) { }
        try {
            Thread.sleep(600);
        } catch (Throwable ignored) { }
        try {
            android.os.Process.killProcess(android.os.Process.myPid());
        } catch (Throwable ignored) { }
        try {
            System.exit(0);
        } catch (Throwable ignored) { }
    }
}
