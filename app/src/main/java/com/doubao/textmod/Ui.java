package com.doubao.textmod;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** 所有交互弹窗（统一走 Skin 皮肤）。 */
public class Ui {

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public static void show(final TextView tv, final String origin) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                try { showInner(tv, origin); } catch (Throwable t) { toast(tv.getContext(), "弹窗失败: " + t); }
            }
        });
    }

    private static Activity activityOf(Context c) {
        Context cur = c;
        for (int i = 0; i < 10 && cur != null; i++) {
            if (cur instanceof Activity) return (Activity) cur;
            if (cur instanceof ContextWrapper) cur = ((ContextWrapper) cur).getBaseContext();
            else break;
        }
        return null;
    }

    private static void showInner(final TextView tv, final String origin) {
        final Activity act = activityOf(tv.getContext());
        final Context ctx = act != null ? act : tv.getContext();
        final String current = TextOverride.get(origin);
        final Dialog dlg = Skin.dialog(act);
        final LinearLayout card = Skin.card(ctx);

        card.addView(Skin.title(ctx, "自定义修改文字"));
        card.addView(Skin.subtitle(ctx, "长按消息即可改这段文字的显示内容"));

        card.addView(Skin.body(ctx, "原文：\n" + clip(origin, 260), 12, Skin.TEXT_DIM));

        if (current != null) {
            TextView cur = Skin.body(ctx, "当前显示：\n" + clip(current, 260), 12, 0xFF7FB2FF);
            cur.setPadding(0, Skin.dp(ctx, 8), 0, 0);
            card.addView(cur);
        }

        TextView gap = Skin.body(ctx, "", 6, Skin.TEXT_DIM);
        gap.setPadding(0, Skin.dp(ctx, 8), 0, 0);
        card.addView(gap);

        card.addView(Skin.button(ctx, "修改这段文字", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dlg.dismiss();
                showEditor(act, ctx, tv, origin, TextOverride.get(origin));
            }
        }));

        card.addView(Skin.button(ctx, "导出当前会话为 MD", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dlg.dismiss();
                doExport(ctx, origin, current, false);
            }
        }));

        card.addView(Skin.button(ctx, "导出全部会话为 MD", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dlg.dismiss();
                doExport(ctx, origin, current, true);
            }
        }));

        card.addView(Skin.button(ctx, "恢复原文", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dlg.dismiss();
                TextOverride.remove(origin);
                applyToAll(tv, origin, origin);
                toast(ctx, "已恢复原文");
            }
        }));

        Skin.buttonRow(ctx, card, Skin.button(ctx, "关闭", new View.OnClickListener() {
            @Override
            public void onClick(View v) { dlg.dismiss(); }
        }), null);

        dlg.setContentView(card);
        dlg.setCanceledOnTouchOutside(true);
        dlg.show();
        Skin.size(dlg, ctx, 0.9f);
    }

    public static void showPicker(final Activity act) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                try {
                    showPickerInner(act);
                } catch (Throwable t) {
                    toast(act, "打开列表失败: " + t);
                }
            }
        });
    }

    private static void showPickerInner(final Activity act) {
        final Context ctx = act;
        final Dialog dlg = Skin.dialog(act);
        final LinearLayout card = Skin.card(ctx);

        card.addView(Skin.title(ctx, "选择要修改的消息"));
        card.addView(Skin.subtitle(ctx, "点一条进入编辑，改完显示层和数据层一起生效"));

        final TextView loading = Skin.body(ctx, "正在读取当前会话的消息…", 12, Skin.TEXT_DIM);
        card.addView(loading);

        final LinearLayout list = new LinearLayout(ctx);
        list.setOrientation(LinearLayout.VERTICAL);

        ScrollView sv = new ScrollView(ctx);
        ScrollView.LayoutParams svLp = new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Skin.dp(ctx, 420));
        sv.setLayoutParams(svLp);
        sv.addView(list, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(sv);

        Skin.buttonRow(ctx, card, Skin.button(ctx, "关闭", new View.OnClickListener() {
            @Override
            public void onClick(View v) { dlg.dismiss(); }
        }), null);

        dlg.setContentView(card);
        dlg.show();
        Skin.size(dlg, ctx, 0.9f);

        new Thread(new Runnable() {
            @Override
            public void run() {
                final java.util.List<String[]> msgs = Export.latestTexts(ctx, 80);
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        loading.setVisibility(View.GONE);
                        if (msgs.isEmpty()) {
                            card.addView(Skin.body(ctx, "没读到消息，先打开一个会话再试", 13, Skin.TEXT_DIM));
                            return;
                        }
                        for (final String[] m : msgs) {
                            TextView row = new TextView(ctx);
                            String t = m[1].replace("\n", " ");
                            row.setTextSize(14);
                            row.setTextColor(Skin.TEXT);
                            row.setText(t.length() > 60 ? t.substring(0, 60) + "…" : t);
                            int p = Skin.dp(ctx, 12);
                            row.setPadding(p, p, p, p);
                            row.setBackground(Skin.rowBg(ctx));
                            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                            lp.topMargin = Skin.dp(ctx, 6);
                            row.setLayoutParams(lp);
                            row.setClickable(true);
                            row.setOnClickListener(new View.OnClickListener() {
                                @Override
                                public void onClick(View v) {
                                    dlg.dismiss();
                                    showEditor(act, ctx, null, m[1], TextOverride.get(m[1]));
                                }
                            });
                            list.addView(row);
                        }
                    }
                });
            }
        }).start();
    }

    private static void doExport(final Context ctx, final String origin, final String current, final boolean all) {
        toast(ctx, all ? "开始导出全部会话…" : "开始导出当前会话…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String result;
                String tmp;
                try {
                    String path = all
                            ? Export.exportAll(ctx)
                            : Export.exportCurrent(ctx, current, origin);
                    tmp = "已导出：\n" + path;
                } catch (Throwable t) {
                    tmp = "导出失败：" + t;
                }
                result = tmp;
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        resultDialog(ctx, all ? "导出全部会话" : "导出当前会话", result);
                    }
                });
            }
        }).start();
    }

    /** 统一的结果提示弹窗。 */
    public static void resultDialog(Context ctx, String title, String message) {
        try {
            Activity a = ctx instanceof Activity ? (Activity) ctx : activityOf(ctx);
            if (a == null) { toast(ctx, message); return; }
            final Dialog dlg = Skin.dialog(a);
            LinearLayout card = Skin.card(a);
            card.addView(Skin.title(a, title));
            card.addView(Skin.body(a, message, 13, Skin.TEXT_DIM));
            Skin.buttonRow(a, card, null, Skin.button(a, "好", new View.OnClickListener() {
                @Override
                public void onClick(View v) { dlg.dismiss(); }
            }));
            dlg.setContentView(card);
            dlg.show();
            Skin.size(dlg, a, 0.86f);
        } catch (Throwable t) {
            toast(ctx, message);
        }
    }

    private static void showEditor(final Activity act, final Context baseCtx,
                                   final TextView tv, final String origin, final String current) {
        final Context ctx = act != null ? act : baseCtx;
        final Activity a = activityOf(ctx);
        if (a == null) { toast(ctx, "拿不到界面上下文"); return; }

        final Dialog dlg = Skin.dialog(a);
        LinearLayout card = Skin.card(a);

        card.addView(Skin.title(a, "改成什么？"));
        card.addView(Skin.subtitle(a, "保存后显示层和数据层一起改，对方也能看到"));

        final EditText edit = new EditText(a);
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        edit.setMinLines(3);
        edit.setMaxLines(10);
        edit.setTextSize(15);
        edit.setTextColor(Skin.TEXT);
        edit.setHintTextColor(0x66FFFFFF);
        edit.setPadding(Skin.dp(a, 12), Skin.dp(a, 12), Skin.dp(a, 12), Skin.dp(a, 12));
        edit.setBackground(Skin.inputBg(a));

        TextOverride.bypass();
        try {
            edit.setText(current != null ? current : origin);
            edit.setSelection(edit.getText().length());
        } finally {
            TextOverride.unbypass();
        }
        card.addView(edit);

        Skin.buttonRow(a, card,
                Skin.button(a, "取消", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) { dlg.dismiss(); }
                }),
                Skin.button(a, "保存", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dlg.dismiss();
                        String newText = edit.getText().toString();
                        if (newText.trim().length() == 0) {
                            TextOverride.remove(origin);
                            applyToAll(tv, origin, origin);
                            toast(ctx, "内容为空，已恢复原文");
                        } else {
                            TextOverride.put(origin, newText);
                            applyToAll(tv, origin, newText);
                            toast(ctx, "已保存：显示层 + 数据层都改了");
                        }
                    }
                }));

        dlg.setContentView(card);
        dlg.show();
        Skin.size(dlg, a, 0.9f);
        dlg.setOnShowListener(d -> {
            edit.requestFocus();
            try {
                dlg.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
                        | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            } catch (Throwable ignored) { }
        });
    }

    private static void applyToAll(TextView anchor, String origin, String newText) {
        if (anchor == null) return;
        try {
            View root = anchor.getRootView();
            if (root != null) walk(root, origin, newText);
        } catch (Throwable ignored) { }
        try {
            if (anchor.getText() != null && anchor.getText().toString().equals(origin)) {
                TextOverride.bypass();
                try { anchor.setText(newText); } finally { TextOverride.unbypass(); }
            }
        } catch (Throwable ignored) { }
    }

    private static void walk(View v, String origin, String newText) {
        if (v instanceof TextView && !(v instanceof EditText)) {
            TextView t = (TextView) v;
            CharSequence cs = t.getText();
            if (cs != null && cs.toString().equals(origin)) {
                TextOverride.bypass();
                try { t.setText(newText); } finally { TextOverride.unbypass(); }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) walk(g.getChildAt(i), origin, newText);
        }
    }

    private static String clip(String s, int n) {
        return s.length() <= n ? s : s.substring(0, n) + "…";
    }

    private static void toast(Context c, String msg) {
        try { Toast.makeText(c.getApplicationContext(), msg, Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) { }
    }
}
