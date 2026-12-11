package com.lnnu.giwifi.ui;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;

import androidx.core.graphics.ColorUtils;

import com.lnnu.giwifi.data.Settings;

/**
 * 运行时配色。浅色 / 深色两套表面层级 + 可选主色，全部在代码里算，
 * 换肤只需要重建 Activity，不依赖资源限定符。
 */
public final class Palette {

    public static final String[] ACCENT_KEYS = {"blue", "gold", "violet", "green", "orange"};
    public static final String[] ACCENT_LABELS = {"经典蓝", "学院金", "电光紫", "松针绿", "暖橙"};

    public final boolean dark;
    public final String accentKey;

    public final int bg;
    public final int card;
    public final int cardAlt;
    public final int stroke;
    public final int text;
    public final int textDim;
    public final int textFaint;

    public final int accent;
    public final int accentLight;
    public final int accentSoft;
    public final int accentSofter;
    public final int onAccent;

    public final int success;
    public final int successSoft;
    public final int danger;
    public final int dangerSoft;
    public final int warning;
    public final int warningSoft;

    public final int navBg;

    private Palette(boolean dark, String accentKey, boolean pureBlack) {
        this.dark = dark;
        this.accentKey = accentKey;

        if (dark) {
            bg = pureBlack ? Color.BLACK : 0xFF080A0F;
            card = pureBlack ? 0xFF0C0C0E : 0xFF12151D;
            cardAlt = pureBlack ? 0xFF121214 : 0xFF171B25;
            stroke = pureBlack ? 0xFF222228 : 0xFF232936;
            text = 0xFFEDF0F6;
            textDim = 0xFF9AA3B2;
            textFaint = 0xFF69717F;
            navBg = pureBlack ? 0xFF08080A : 0xFF0E1117;
            success = 0xFF34D399;
            successSoft = 0x1F34D399;
            danger = 0xFFFF6B6B;
            dangerSoft = 0x1FFF6B6B;
            warning = 0xFFFFB020;
            warningSoft = 0x1FFFB020;
        } else {
            bg = 0xFFF2F3F7;
            card = 0xFFFFFFFF;
            cardAlt = 0xFFF7F8FA;
            stroke = 0xFFE5E7EE;
            text = 0xFF0B1220;
            textDim = 0xFF5A6472;
            textFaint = 0xFF98A1AE;
            navBg = 0xFFFFFFFF;
            success = 0xFF12885A;
            successSoft = 0x1A12885A;
            danger = 0xFFE0362C;
            dangerSoft = 0x1AE0362C;
            warning = 0xFFB86A00;
            warningSoft = 0x1AB86A00;
        }

        switch (accentKey) {
            case "gold":
                accent = dark ? 0xFFFFD24D : 0xFFE0AC00;
                accentLight = dark ? 0xFFFFE39B : 0xFFF4C542;
                break;
            case "violet":
                accent = dark ? 0xFF9B85FF : 0xFF6E4BF0;
                accentLight = dark ? 0xFFB9A9FF : 0xFF8E74FF;
                break;
            case "green":
                accent = dark ? 0xFF34D399 : 0xFF0E9B63;
                accentLight = dark ? 0xFF6EE7B7 : 0xFF35BE85;
                break;
            case "orange":
                accent = dark ? 0xFFFF8A5C : 0xFFEA6B1F;
                accentLight = dark ? 0xFFFFB08A : 0xFFF79150;
                break;
            default:
                accent = dark ? 0xFF3D9BFF : 0xFF007AFF;
                accentLight = dark ? 0xFF7CBBFF : 0xFF4DA3FF;
                break;
        }

        accentSoft = ColorUtils.setAlphaComponent(accent, dark ? 46 : 30);
        accentSofter = ColorUtils.setAlphaComponent(accent, dark ? 20 : 12);
        onAccent = ColorUtils.calculateLuminance(accent) > 0.55 ? 0xFF16160C : 0xFFFFFFFF;
    }

    public static Palette create(Context context) {
        boolean darkMode = (context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        return new Palette(darkMode, SettingsHolder.accent(context), SettingsHolder.pureBlack(context));
    }

    public static Palette create(boolean dark, String accentKey, boolean pureBlack) {
        return new Palette(dark, accentKey, pureBlack);
    }

    public static int accentColor(String key, boolean dark) {
        return new Palette(dark, key, false).accent;
    }

    /** 避免 Palette 反向依赖 AppState，取当前设置的极简入口。 */
    private static final class SettingsHolder {
        static String accent(Context c) {
            String value = com.lnnu.giwifi.AppState.get(c).settings.accent;
            return value == null ? "blue" : value;
        }

        static boolean pureBlack(Context c) {
            return com.lnnu.giwifi.AppState.get(c).settings.pureBlack;
        }
    }
}
