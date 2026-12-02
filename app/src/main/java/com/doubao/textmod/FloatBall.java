package com.doubao.textmod;

import android.animation.ValueAnimator;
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
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** 可拖动的悬浮按钮 + 导出配置面板（不申请悬浮窗权限，直接贴到 DecorView 上）。 */
public class FloatBall {

    public static final int BALL_ID = 0x0d0b0001;

    private static final String PREF = "doubao_ball";
    private static final String KEY_DIR = "export_dir";

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    /** 通过任意 View 的 Context 反查 Activity，保证悬浮球一定能挂上。 */
    public static void attachFromView(View v) {
        try {
            if (v == null) return;
            maybeAttach(v.getContext());
        } catch (Throwable t) {
            de.robv.android.xposed.XposedBridge.log("DoubaoTextMod: attachFromView failed: " + t);
        }
    }

    public static void maybeAttach(Context c) {
        try {
            if (c == null) return;
            Context cur = c;
            for (int i = 0; i < 12 && cur != null; i++) {
                if (cur instanceof Activity) {
                    attach((Activity) cur);
                    return;
                }
                if (cur instanceof android.content.ContextWrapper) cur = ((android.content.ContextWrapper) cur).getBaseContext();
                else return;
            }
        } catch (Throwable t) {
            de.robv.android.xposed.XposedBridge.log("DoubaoTextMod: maybeAttach failed: " + t);
        }
    }

    public static void attach(final Activity act) {
        if (act == null) return;
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                try {
                    attachInner(act);
                } catch (Throwable t) {
                    de.robv.android.xposed.XposedBridge.log("DoubaoTextMod: ball attach failed: " + t);
                }
            }
        });
    }

    private static void attachInner(final Activity act) {
        Window w = act.getWindow();
        if (w == null) return;
        final View decor = w.getDecorView();
        if (decor == null || !(decor instanceof ViewGroup)) return;
        if (decor.findViewById(BALL_ID) != null) return;
        de.robv.android.xposed.XposedBridge.log("DoubaoTextMod: attach tried on " + act.getClass().getName());

        final int size = Skin.dp(act, 44);
        final TextView ball = new TextView(act);
        ball.setId(BALL_ID);
        ball.setText("导");
        ball.setTextColor(Color.WHITE);
        ball.setTextSize(13);
        ball.setGravity(Gravity.CENTER);
        ball.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(0xE61E88E5);
        bg.setStroke(Skin.dp(act, 1.5f), 0xD93D8BFF);
        ball.setBackground(bg);
        ball.setAlpha(0.94f);
        if (android.os.Build.VERSION.SDK_INT >= 21) ball.setElevation(Skin.dp(act, 6));

        final FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(size, size);
        lp.gravity = Gravity.TOP | Gravity.START;
        final int edgeMargin = Skin.dp(act, 4);
        lp.leftMargin = edgeMargin;
        lp.topMargin = Skin.dp(act, 160);

        final int[] start = new int[2];
        final float[] down = new float[2];
        final boolean[] moved = new boolean[]{false};
        final long[] downAt = new long[1];

        ball.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        start[0] = lp.leftMargin;
                        start[1] = lp.topMargin;
                        down[0] = e.getRawX();
                        down[1] = e.getRawY();
                        moved[0] = false;
                        downAt[0] = android.os.SystemClock.uptimeMillis();
                        v.animate().cancel();
                        v.setAlpha(1f);
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        int dx = (int) (e.getRawX() - down[0]);
                        int dy = (int) (e.getRawY() - down[1]);
                        if (Math.abs(dx) > Skin.dp(act, 4) || Math.abs(dy) > Skin.dp(act, 4)) moved[0] = true;
                        int maxX = Math.max(0, decor.getWidth() - v.getWidth());
                        int maxY = Math.max(0, decor.getHeight() - v.getHeight());
                        lp.leftMargin = Math.min(maxX, Math.max(0, start[0] + dx));
                        lp.topMargin = Math.min(maxY, Math.max(0, start[1] + dy));
                        v.setLayoutParams(lp);
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (!moved[0]) {
                            long held = android.os.SystemClock.uptimeMillis() - downAt[0];
                            if (held >= 600) Ui.showPicker(act);
                            else showPanel(act);
                        } else {
                            snapToEdge(ball, lp, decor, edgeMargin);
                        }
                        return true;
                }
                return false;
            }
        });

        ((ViewGroup) decor).addView(ball, lp);
        de.robv.android.xposed.XposedBridge.log("DoubaoTextMod: ball attached on " + act.getClass().getName());
    }

    /** 松手后回弹到最近的屏幕边缘，尽量不挡内容。 */
    private static void snapToEdge(final View ball, final FrameLayout.LayoutParams lp,
                                   final View decor, final int edgeMargin) {
        int maxX = Math.max(0, decor.getWidth() - ball.getWidth());
        int maxY = Math.max(0, decor.getHeight() - ball.getHeight());
        int center = lp.leftMargin + ball.getWidth() / 2;
        final int targetX = center <= decor.getWidth() / 2 ? edgeMargin : Math.max(0, maxX - edgeMargin);
        final int targetY = Math.min(maxY, Math.max(edgeMargin, lp.topMargin));
        final int fromX = lp.leftMargin;
        final int fromY = lp.topMargin;
        if (fromX == targetX && fromY == targetY) return;
        ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
        va.setDuration(180);
        va.setInterpolator(new DecelerateInterpolator());
        va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                float f = (float) a.getAnimatedValue();
                lp.leftMargin = (int) (fromX + (targetX - fromX) * f);
                lp.topMargin = (int) (fromY + (targetY - fromY) * f);
                ball.setLayoutParams(lp);
            }
        });
        va.start();
    }

    // ---------------- 面板 ----------------

    private static SharedPreferences pref(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static void showPanel(final Activity act) {
        try { showPanelInner(act); } catch (Throwable t) {
            Toast.makeText(act, "面板打开失败: " + t, Toast.LENGTH_SHORT).show();
        }
    }

    private static void showPanelInner(final Activity act) {
        final Context ctx = act;
        final String defPath = pref(ctx).getString(KEY_DIR, Export.dir(ctx).getAbsolutePath());

        final Dialog dlg = Skin.dialog(act);
        final LinearLayout card = Skin.card(ctx);

        card.addView(Skin.title(ctx, "豆包上下文导出"));
        card.addView(Skin.subtitle(ctx, "列表可上下滑动；选一个会话后点导出"));

        final RadioGroup rg = new RadioGroup(ctx);
        rg.setOrientation(RadioGroup.VERTICAL);

        final ScrollView sv = new ScrollView(ctx);
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Skin.dp(ctx, 360));
        sv.setLayoutParams(svLp);
        sv.setBackground(Skin.lineBg(ctx));
        int sp = Skin.dp(ctx, 8);
        sv.setPadding(sp, sp, sp, sp);
        sv.addView(rg, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(sv);

        final TextView loading = Skin.body(ctx, "正在读取会话列表…", 12, Skin.TEXT_DIM);
        card.addView(loading);

        final EditText pathEdit = Skin.input(ctx, defPath);
        LinearLayout.LayoutParams editLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        editLp.topMargin = Skin.dp(ctx, 8);
        card.addView(pathEdit, editLp);

        final TextView hint = Skin.body(ctx, "默认目录豆包自己有权限；填别的路径会自动用 su 复制过去", 11, Skin.TEXT_DIM);
        hint.setPadding(0, Skin.dp(ctx, 6), 0, 0);
        card.addView(hint);

        final TextView[] buttons = new TextView[2];
        TextView cancel = Skin.button(ctx, "取消", new View.OnClickListener() {
            @Override
            public void onClick(View v) { dlg.dismiss(); }
        });
        TextView export = Skin.button(ctx, "导出", null);
        Skin.buttonRow(ctx, card, cancel, export);

        dlg.setContentView(card);
        dlg.show();
        Skin.size(dlg, ctx, 0.92f);

        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<String[]> list = Export.allConvs(ctx);
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        loading.setVisibility(View.GONE);
                        RadioButton all = new RadioButton(ctx);
                        all.setText("全部会话（所有聊天）");
                        all.setId(2000);
                        Skin.styleRadio(all);
                        rg.addView(all);

                        int i = 0;
                        for (String[] it : list) {
                            RadioButton rb = new RadioButton(ctx);
                            String nm = it[1];
                            if (nm != null && nm.length() > 30) nm = nm.substring(0, 30) + "…";
                            rb.setText(nm);
                            rb.setId(1000 + i);
                            rb.setTag(it[0]);
                            if (i == 0) rb.setChecked(true);
                            Skin.styleRadio(rb);
                            rg.addView(rb);
                            i++;
                        }
                        if (i == 0) all.setChecked(true);
                    }
                });
            }
        }).start();

        export.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String p = pathEdit.getText().toString().trim();
                if (p.length() == 0) p = defPath;
                p = p.replace("file://", "");
                pref(ctx).edit().putString(KEY_DIR, p).apply();
                final File dir = new File(p);
                final int checked = rg.getCheckedRadioButtonId();
                final boolean all = checked == 2000;
                String cid = null;
                if (!all) {
                    View rv = rg.findViewById(checked);
                    if (rv != null && rv.getTag() instanceof String) cid = (String) rv.getTag();
                }
                final String convId = cid;
                final String[] anchors = collectTexts(ctx);
                dlg.dismiss();
                Toast.makeText(ctx, all ? "开始导出全部会话…" : "开始导出当前会话…", Toast.LENGTH_SHORT).show();
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        final String result;
                        String tmp;
                        try {
                            String f;
                            if (all) f = Export.exportAllTo(ctx, dir);
                            else if (convId != null) f = Export.exportConvTo(ctx, dir, convId);
                            else f = Export.exportCurrentTo(ctx, dir, anchors);
                            tmp = "已导出：\n" + f;
                        } catch (Throwable t) {
                            tmp = "导出失败：" + t;
                        }
                        result = tmp;
                        MAIN.post(new Runnable() {
                            @Override
                            public void run() {
                                Ui.resultDialog(ctx, all ? "导出全部会话" : "导出当前会话", result);
                            }
                        });
                    }
                }).start();
            }
        });
    }

    /** 收集当前界面上的长文本，用来反查会话 id。 */
    public static String[] collectTexts(Context ctx) {
        try {
            Activity act = (Activity) ctx;
            View decor = act.getWindow().getDecorView();
            List<String> out = new ArrayList<String>();
            walk(decor, out);
            return out.toArray(new String[0]);
        } catch (Throwable t) {
            return new String[0];
        }
    }

    private static void walk(View v, List<String> out) {
        if (v == null || out.size() >= 40) return;
        if (v.getId() == BALL_ID) return;
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            if (cs != null) {
                String s = cs.toString().trim();
                if (s.length() >= 4 && s.length() <= 2000) out.add(s);
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount() && out.size() < 40; i++) walk(g.getChildAt(i), out);
        }
    }
}
