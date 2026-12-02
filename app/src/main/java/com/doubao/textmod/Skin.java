package com.doubao.textmod;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.TextView;

/** 统一的界面皮肤：蓝色描边 + 圆角深色卡片，所有弹窗共用。 */
public class Skin {

    public static final int BLUE = 0xFF3D8BFF;
    public static final int BLUE_SOFT = 0xCC3D8BFF;
    public static final int BLUE_FILL = 0x223D8BFF;
    public static final int TEXT = 0xFFE9EEF7;
    public static final int TEXT_DIM = 0xFF9AA3B2;
    public static final int BLUE_TEXT = 0xFFBFD8FF;

    public static int dp(Context c, float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics());
    }

    public static GradientDrawable cardBg(Context c) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF1D2433, 0xFF17181C});
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(c, 22));
        g.setStroke(dp(c, 1.6f), BLUE);
        return g;
    }

    public static GradientDrawable buttonBg(Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(c, 14));
        g.setColor(BLUE_FILL);
        g.setStroke(dp(c, 1.4f), BLUE_SOFT);
        return g;
    }

    public static GradientDrawable rowBg(Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(c, 12));
        g.setColor(0x14FFFFFF);
        g.setStroke(dp(c, 1f), 0x663D8BFF);
        return g;
    }

    public static GradientDrawable lineBg(Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(c, 12));
        g.setColor(0x1A0B1220);
        g.setStroke(dp(c, 1f), 0x333D8BFF);
        return g;
    }

    public static GradientDrawable inputBg(Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(c, 12));
        g.setColor(0x1AFFFFFF);
        g.setStroke(dp(c, 1f), 0x663D8BFF);
        return g;
    }

    /** 无标题、透明背景、带遮罩的 Dialog。 */
    public static Dialog dialog(Activity act) {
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

    public static void size(Dialog d, Context c, float ratio) {
        Window w = d.getWindow();
        if (w == null) return;
        int sw = c.getResources().getDisplayMetrics().widthPixels;
        w.setLayout((int) (sw * ratio), WindowManager.LayoutParams.WRAP_CONTENT);
    }

    public static LinearLayout card(Context c) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = dp(c, 22);
        box.setPadding(p, p, p, p);
        box.setBackground(cardBg(c));
        return box;
    }

    public static TextView title(Context c, String s) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextColor(TEXT);
        t.setTextSize(19);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    public static TextView subtitle(Context c, String s) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextColor(0xFF7FB2FF);
        t.setTextSize(12);
        t.setPadding(0, dp(c, 3), 0, dp(c, 12));
        return t;
    }

    public static TextView body(Context c, String s, float size, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(size);
        t.setLineSpacing(dp(c, 4), 1f);
        return t;
    }

    public static TextView button(Context c, String s, View.OnClickListener l) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextColor(BLUE_TEXT);
        t.setTextSize(15);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        int ph = dp(c, 14), pv = dp(c, 11);
        t.setPadding(ph, pv, ph, pv);
        t.setBackground(buttonBg(c));
        t.setClickable(true);
        t.setOnClickListener(l);
        return t;
    }

    /** 一行按钮：左取消、右确认（可只给一个）。 */
    public static LinearLayout buttonRow(Context c, LinearLayout card, TextView left, TextView right) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(c, 14), 0, 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        row.setLayoutParams(lp);
        if (left != null) {
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (right != null) l.rightMargin = dp(c, 10);
            row.addView(left, l);
        }
        if (right != null) {
            LinearLayout.LayoutParams r = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            row.addView(right, r);
        }
        card.addView(row);
        return row;
    }

    public static EditText input(Context c, String text) {
        EditText e = new EditText(c);
        e.setTextSize(13);
        e.setSingleLine(true);
        e.setTextColor(TEXT);
        e.setHintTextColor(0x66FFFFFF);
        int p = dp(c, 12);
        e.setPadding(p, p, p, p);
        e.setBackground(inputBg(c));
        e.setText(text);
        e.setSelection(e.getText().length());
        return e;
    }

    public static void styleRadio(RadioButton rb) {
        rb.setTextColor(TEXT);
        rb.setTextSize(14);
        rb.setPadding(0, dp(rb.getContext(), 4), 0, dp(rb.getContext(), 4));
        try {
            rb.setButtonTintList(ColorStateList.valueOf(BLUE));
        } catch (Throwable ignored) { }
    }
}
