package com.doubao.textmod;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);
        root.setBackgroundColor(Color.parseColor("#FF111418"));

        TextView title = new TextView(this);
        title.setText("豆包改字 v1.1（LSPosed）");
        title.setTextColor(Color.WHITE);
        title.setTextSize(20);
        title.setGravity(Gravity.CENTER_HORIZONTAL);
        root.addView(title);

        TextView body = new TextView(this);
        body.setTextSize(14);
        body.setTextColor(Color.parseColor("#FFB7C0CC"));
        body.setLineSpacing(6, 1);
        body.setText("三层 hook：\n"
                + "1) 显示层 —— TextView.setText 替换\n"
                + "2) 数据层 —— TextBlock/HeadTextBlock/MemoryAction 构造器替换 text，\n"
                + "   界面和写库用的 JSON 同时变成改后文本，重拉会话也会再次替换\n"
                + "3) 兜底层 —— SQLiteStatement.bindString 里对含 text_block 的 JSON 再替换一次\n\n"
                + "用法：LSPosed 启用本模块，作用域只勾「豆包」，强停豆包后重开；\n"
                + "然后在豆包任意界面长按一段文字 → 修改文字 / 恢复原文。\n\n"
                + "注意：改的是本机数据与显示，不会改服务端记录；\n"
                + "服务端仍在原文 → 换设备/网页端看到的还是原话。");
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = pad;
        root.addView(body, lp);

        Button open = new Button(this);
        open.setText("打开豆包");
        open.setOnClickListener(v -> {
            Intent i = getPackageManager().getLaunchIntentForPackage(TextOverride.TARGET);
            if (i != null) startActivity(i);
        });
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp2.topMargin = pad;
        root.addView(open, lp2);

        setContentView(root);
    }
}
