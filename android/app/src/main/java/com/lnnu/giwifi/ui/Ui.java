package com.lnnu.giwifi.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 视图构造小工具：统一圆角、字号、表面层级与间距。 */
public final class Ui {

    public static final int W_NORMAL = 0;
    public static final int W_MEDIUM = 1;
    public static final int W_BOLD = 2;

    private Ui() {
    }

    public static float dp(Context c, float value) {
        return value * c.getResources().getDisplayMetrics().density;
    }

    public static int dpi(Context c, float value) {
        return Math.round(dp(c, value));
    }

    public static void padding(View v, float left, float top, float right, float bottom) {
        Context c = v.getContext();
        v.setPadding(dpi(c, left), dpi(c, top), dpi(c, right), dpi(c, bottom));
    }

    public static GradientDrawable round(Context c, int fill, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fill);
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }

    public static GradientDrawable roundStroke(Context c, int fill, float radiusDp,
                                               int strokeColor, float strokeDp) {
        GradientDrawable d = round(c, fill, radiusDp);
        if (strokeColor != 0) d.setStroke(Math.max(1, dpi(c, strokeDp)), strokeColor);
        return d;
    }

    public static GradientDrawable gradient(Context c, float radiusDp, int start, int end) {
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{start, end});
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }

    public static GradientDrawable oval(Context c, int fill) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(fill);
        return d;
    }

    public static Drawable ripple(Drawable content, int color) {
        return new RippleDrawable(ColorStateList.valueOf(color), content, null);
    }

    /** 带遮罩的水波纹：遮罩决定波纹形状，避免圆角外溢。 */
    public static Drawable ripple(Drawable content, Drawable mask, int color) {
        return new RippleDrawable(ColorStateList.valueOf(color), content, mask);
    }

    public static Typeface typeface(int weight) {
        switch (weight) {
            case W_MEDIUM:
                return Typeface.create("sans-serif-medium", Typeface.NORMAL);
            case W_BOLD:
                return Typeface.create("sans-serif", Typeface.BOLD);
            default:
                return Typeface.create("sans-serif", Typeface.NORMAL);
        }
    }

    public static TextView text(Context c, CharSequence value, float sizeSp, int color, int weight) {
        TextView tv = new TextView(c);
        tv.setText(value);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        tv.setTextColor(color);
        tv.setTypeface(typeface(weight));
        tv.setIncludeFontPadding(false);
        tv.setLineSpacing(dp(c, 2f), 1f);
        return tv;
    }

    public static TextView mono(Context c, CharSequence value, float sizeSp, int color) {
        TextView tv = new TextView(c);
        tv.setText(value);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        tv.setTextColor(color);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setIncludeFontPadding(false);
        return tv;
    }

    /** 胶囊标签：小圆点 + 文案。 */
    public static TextView pill(Context c, CharSequence label, int bg, int fg, float sizeSp) {
        TextView tv = text(c, label, sizeSp, fg, W_MEDIUM);
        tv.setBackground(round(c, bg, 999));
        padding(tv, 10, 5, 12, 5);
        return tv;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    /** 标准卡片：圆角 22dp、1dp 描边、极轻阴影。 */
    public static LinearLayout card(Context c, Palette p) {
        LinearLayout card = column(c);
        card.setBackground(roundStroke(c, p.card, 22, p.stroke, 1));
        card.setElevation(dp(c, 1.5f));
        padding(card, 18, 18, 18, 18);
        return card;
    }

    public static View vspace(Context c, float dp) {
        View v = new View(c);
        v.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dpi(c, dp)));
        return v;
    }

    public static View hspace(Context c, float dp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(dpi(c, dp), 1));
        return v;
    }

    public static View hairline(Context c, int color) {
        View v = new View(c);
        v.setBackgroundColor(color);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dpi(c, 1))));
        return v;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams lp(int w, int h, float weight) {
        return new LinearLayout.LayoutParams(w, h, weight);
    }

    public static void divider(LinearLayout parent, Context c, Palette p, float top, float bottom) {
        View line = hairline(c, p.stroke);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dpi(c, 1)));
        params.topMargin = dpi(c, top);
        params.bottomMargin = dpi(c, bottom);
        parent.addView(line, params);
    }
}
