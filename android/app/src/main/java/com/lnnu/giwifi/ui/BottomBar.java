package com.lnnu.giwifi.ui;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 底部导航：三个标签，选中态用主色淡底 + 主色图标。 */
public class BottomBar extends LinearLayout {

    public interface OnSelect {
        void onSelect(int index);
    }

    private static final int[] GLYPHS = {Glyph.WIFI, Glyph.SLIDERS, Glyph.LIST};
    private static final String[] LABELS = {"状态", "设置", "记录"};

    private final Palette palette;
    private final FrameLayout[] holders = new FrameLayout[3];
    private final Glyph[] icons = new Glyph[3];
    private final TextView[] labels = new TextView[3];

    public BottomBar(Context context, Palette palette, OnSelect onSelect) {
        super(context);
        this.palette = palette;
        setOrientation(VERTICAL);

        GradientDrawable background = new GradientDrawable();
        background.setColor(palette.navBg);
        float radius = Ui.dp(context, 20);
        background.setCornerRadii(new float[]{radius, radius, radius, radius, 0, 0, 0, 0});
        setBackground(background);
        setElevation(Ui.dp(context, 12));

        ViewGroup.MarginLayoutParams hairParams = new ViewGroup.MarginLayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dpi(context, 1)));
        hairParams.leftMargin = Ui.dpi(context, 14);
        hairParams.rightMargin = Ui.dpi(context, 14);
        addView(Ui.hairline(context, palette.stroke), hairParams);

        LinearLayout row = Ui.row(context);
        row.setPadding(Ui.dpi(context, 10), Ui.dpi(context, 7),
                Ui.dpi(context, 10), Ui.dpi(context, 7));

        for (int i = 0; i < GLYPHS.length; i++) {
            LinearLayout item = Ui.column(context);
            item.setGravity(Gravity.CENTER);

            holders[i] = new FrameLayout(context);
            icons[i] = Glyph.of(context, GLYPHS[i], palette.textFaint, 20);
            holders[i].addView(icons[i],
                    new FrameLayout.LayoutParams(Ui.dpi(context, 20), Ui.dpi(context, 20), Gravity.CENTER));
            item.addView(holders[i],
                    new LinearLayout.LayoutParams(Ui.dpi(context, 50), Ui.dpi(context, 28)));

            labels[i] = Ui.text(context, LABELS[i], 10.5f, palette.textFaint, Ui.W_MEDIUM);
            LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            labelParams.topMargin = Ui.dpi(context, 3);
            item.addView(labels[i], labelParams);

            final int index = i;
            item.setOnClickListener(v -> onSelect.onSelect(index));
            row.addView(item, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }

        addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        setSelected(0);
    }

    public void setSelected(int index) {
        for (int i = 0; i < GLYPHS.length; i++) {
            boolean active = i == index;
            holders[i].setBackground(active
                    ? Ui.round(getContext(), palette.accentSoft, 999)
                    : null);
            icons[i].setColor(active ? palette.accent : palette.textFaint);
            labels[i].setTextColor(active ? palette.accent : palette.textFaint);
            labels[i].setTypeface(Ui.typeface(active ? Ui.W_MEDIUM : Ui.W_NORMAL));
        }
    }
}
