package com.dsh.whiteboard;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.View;
import android.widget.Button;

/** 柔和自然风 UI 工具：暖纸白 + 灰绿主色 + 暖沙辅色，圆角胶囊按钮 */
public class Ui {
    public static final int BG = 0xFFFAF7F2;          // 暖纸白
    public static final int SURFACE = 0xFFFFFFFF;
    public static final int INK = 0xFF3D4449;         // 软墨色
    public static final int MUTED = 0xFF8A9099;
    public static final int ACCENT = 0xFF5B8A72;      // 灰绿
    public static final int ACCENT_INK = 0xFF3E6B54;
    public static final int ACCENT_SOFT = 0xFFE4EFE7;
    public static final int SAND_SOFT = 0xFFF3EADB;   // 暖沙
    public static final int SAND_INK = 0xFF8A6D3B;
    public static final int CHIP = 0xFFF1EDE6;
    public static final int CHIP_PRESS = 0xFFE4DED2;
    public static final int LINE = 0xFFE5E0D8;
    public static final int DANGER = 0xFFB0655A;

    public static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    public static GradientDrawable fill(int color, float radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radiusPx);
        return d;
    }

    public static GradientDrawable oval(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        return d;
    }

    public static StateListDrawable states(Context c, int normal, int pressed, float rDp) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, fill(pressed, dp(c, rDp)));
        s.addState(new int[]{}, fill(normal, dp(c, rDp)));
        return s;
    }

    public static Button pill(Context c, String text) {
        return pill(c, text, false);
    }

    public static Button pill(Context c, String text, boolean small) {
        Button b = new Button(c);
        b.setText(text);
        b.setTextSize(small ? 12f : 13f);
        b.setTextColor(INK);
        b.setAllCaps(false);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        int ph = dp(c, small ? 11 : 15), pv = dp(c, small ? 7 : 10);
        b.setPadding(ph, pv, ph, pv);
        b.setBackground(states(c, CHIP, CHIP_PRESS, 22));
        b.setStateListAnimator(null);
        b.setElevation(0);
        return b;
    }

    /** 次级动作：透明底、灰字 */
    public static Button ghost(Context c, String text) {
        Button b = pill(c, text, true);
        b.setTextColor(MUTED);
        b.setBackground(states(c, 0x00000000, CHIP, 22));
        return b;
    }

    /** 主行动：灰绿实底白字 */
    public static Button primary(Context c, String text) {
        Button b = pill(c, text, true);
        b.setTextColor(0xFFFFFFFF);
        b.setBackground(states(c, ACCENT, ACCENT_INK, 22));
        return b;
    }

    /** 工具选中态：灰绿浅底 */
    public static void select(Button b, boolean sel) {
        Context c = b.getContext();
        if (sel) {
            b.setBackground(fill(ACCENT_SOFT, dp(c, 22)));
            b.setTextColor(ACCENT_INK);
        } else {
            b.setBackground(states(c, CHIP, CHIP_PRESS, 22));
            b.setTextColor(INK);
        }
    }

    /** 类型选中态：暖沙浅底 */
    public static void selectSand(Button b, boolean sel) {
        Context c = b.getContext();
        if (sel) {
            b.setBackground(fill(SAND_SOFT, dp(c, 22)));
            b.setTextColor(SAND_INK);
        } else {
            b.setBackground(states(c, CHIP, CHIP_PRESS, 22));
            b.setTextColor(INK);
        }
    }

    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(LINE);
        return v;
    }
}
