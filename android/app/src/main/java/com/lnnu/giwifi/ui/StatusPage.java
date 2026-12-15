package com.lnnu.giwifi.ui;

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import com.lnnu.giwifi.BuildConfig;
import com.lnnu.giwifi.MainActivity;
import com.lnnu.giwifi.data.LogEntry;
import com.lnnu.giwifi.data.Settings;
import com.lnnu.giwifi.net.OnlineStatus;

/** 状态页：圆环状态、账号、主操作、结果横幅、连接信息与最近记录。 */
public class StatusPage extends Page {

    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private RingView ring;
    private TextView chip;
    private TextView statusLabel;
    private TextView durationText;
    private TextView captionText;
    private TextView accountText;
    private TextView deviceText;
    private LinearLayout primary;
    private Glyph primaryIcon;
    private TextView primaryLabel;
    private LinearLayout checkButton;
    private Glyph checkIcon;
    private TextView checkLabel;
    private LinearLayout logoutButton;
    private Glyph logoutIcon;
    private TextView logoutLabel;
    private LinearLayout banner;
    private Glyph bannerIcon;
    private TextView bannerText;
    private TextView durationValue;
    private TextView deviceValue;
    private TextView portalValue;
    private TextView ipValue;
    private View ipRow;
    private LinearLayout recentList;

    /** 在线秒表：以门户返回的时长为基线，本地每秒推进，直到下一次同步。 */
    private final Handler ticker = new Handler(Looper.getMainLooper());
    private boolean ticking;
    private int tickBaseSeconds;
    private long tickBaseAt;
    private int tickSeq = -1;
    private final Runnable tickRun = new Runnable() {
        @Override
        public void run() {
            if (!ticking) return;
            applyTick();
            long elapsed = SystemClock.elapsedRealtime() - tickBaseAt;
            ticker.postDelayed(this, 1000L - (elapsed % 1000L));
        }
    };

    public StatusPage(MainActivity host) {
        super(host);
    }

    @Override
    protected View build() {
        ScrollView scroll = new ScrollView(host);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        scroll.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                stopTicker();
            }
        });

        LinearLayout content = Ui.column(host);
        content.setPadding(dp(18), dp(6), dp(18), dp(96));
        scroll.addView(content, new FrameLayout.LayoutParams(MATCH, WRAP));

        content.addView(buildHeader());
        content.addView(buildHero(), params(MATCH, WRAP, 14, 0, 0, 0));
        content.addView(buildBanner(), params(MATCH, WRAP, 12, 0, 0, 0));
        content.addView(buildInfo(), params(MATCH, WRAP, 12, 0, 0, 0));
        content.addView(buildRecent(), params(MATCH, WRAP, 12, 0, 0, 0));

        refresh();
        return scroll;
    }

    private View buildHeader() {
        LinearLayout header = Ui.row(host);

        LinearLayout titles = Ui.column(host);
        TextView title = Ui.text(host, "GiWiFi", 28, palette.text, Ui.W_BOLD);
        title.setLetterSpacing(-0.02f);
        titles.addView(title);
        TextView sub = Ui.text(host, "河南地矿职业学院 · 校园网认证", 12, palette.textDim, Ui.W_NORMAL);
        titles.addView(sub, params(WRAP, WRAP, 3, 0, 0, 0));
        header.addView(titles, new LinearLayout.LayoutParams(0, WRAP, 1f));

        TextView version = Ui.pill(host, "v" + BuildConfig.VERSION_NAME,
                palette.cardAlt, palette.textDim, 11);
        header.addView(version);
        return header;
    }

    private View buildHero() {
        LinearLayout hero = Ui.column(host);
        // 卡片本身保持中性表面，仅在顶部叠一层极淡主色：既有层次又不牺牲文字对比度。
        int tintTop = ColorUtils.blendARGB(palette.card, palette.accent, palette.dark ? 0.13f : 0.07f);
        GradientDrawable bg = Ui.gradient(host, 26, tintTop, palette.card);
        bg.setStroke(Math.max(1, dp(1)), palette.stroke);
        hero.setBackground(bg);
        hero.setElevation(dp(2));
        Ui.padding(hero, 18, 16, 18, 18);

        LinearLayout top = Ui.row(host);
        chip = Ui.pill(host, "待检测", palette.accentSoft, palette.accent, 11.5f);
        top.addView(chip);
        top.addView(new View(host), new LinearLayout.LayoutParams(0, 1, 1f));
        top.addView(Ui.mono(host, "gportal", 11, palette.textFaint));
        hero.addView(top, params(MATCH, WRAP, 0, 0, 0, 0));

        FrameLayout ringBox = new FrameLayout(host);
        ring = new RingView(host);
        ring.configure(alpha(palette.text, 0.08f), palette.accent, palette.accentLight,
                alpha(palette.accent, 0.03f), 12);
        ringBox.addView(ring, new FrameLayout.LayoutParams(dp(176), dp(176), Gravity.CENTER));

        LinearLayout center = Ui.column(host);
        center.setGravity(Gravity.CENTER_HORIZONTAL);
        // 宽度铺满、文字居中：不依赖 WRAP 测量，避免长文案被裁掉末尾字符。
        statusLabel = Ui.text(host, "待检测", 22, palette.text, Ui.W_BOLD);
        statusLabel.setGravity(Gravity.CENTER);
        statusLabel.setMaxLines(1);
        durationText = Ui.mono(host, "--:--:--", 12.5f, palette.textDim);
        durationText.setGravity(Gravity.CENTER);
        captionText = Ui.text(host, "尚未认证", 10.5f, palette.textFaint, Ui.W_NORMAL);
        captionText.setGravity(Gravity.CENTER);
        center.addView(statusLabel, params(MATCH, WRAP, 0, 0, 0, 0));
        center.addView(durationText, params(MATCH, WRAP, 5, 0, 0, 0));
        center.addView(captionText, params(MATCH, WRAP, 2, 0, 0, 0));
        ringBox.addView(center, new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.CENTER));
        hero.addView(ringBox, params(MATCH, dp(196), 6, 0, 0, 0));

        accountText = Ui.text(host, "未填写账号", 15, palette.text, Ui.W_MEDIUM);
        accountText.setGravity(Gravity.CENTER);
        accountText.setMaxLines(1);
        accountText.setEllipsize(android.text.TextUtils.TruncateAt.END);
        hero.addView(accountText, params(MATCH, WRAP, 2, 0, 0, 0));

        deviceText = Ui.text(host, "当前设备 · 电脑", 11.5f, palette.textDim, Ui.W_NORMAL);
        deviceText.setGravity(Gravity.CENTER);
        hero.addView(deviceText, params(MATCH, WRAP, 3, 0, 0, 0));

        primary = Ui.row(host);
        primary.setGravity(Gravity.CENTER);
        primary.setElevation(dp(6));
        primaryIcon = Glyph.of(host, Glyph.POWER, palette.onAccent, 18);
        primary.addView(primaryIcon);
        primaryLabel = Ui.text(host, "一键认证", 16, palette.onAccent, Ui.W_MEDIUM);
        LinearLayout.LayoutParams primaryLabelParams = new LinearLayout.LayoutParams(WRAP, WRAP);
        primaryLabelParams.leftMargin = dp(8);
        primary.addView(primaryLabel, primaryLabelParams);
        primary.setOnClickListener(v -> {
            if (state.busy) {
                state.cancel();
            } else {
                state.login();
            }
        });
        hero.addView(primary, params(MATCH, dp(54), 18, 0, 0, 0));

        LinearLayout actions = Ui.row(host);
        actions.setGravity(Gravity.CENTER_VERTICAL);

        checkButton = Ui.row(host);
        checkButton.setGravity(Gravity.CENTER);
        checkIcon = Glyph.of(host, Glyph.REFRESH, palette.textDim, 14);
        checkButton.addView(checkIcon);
        checkLabel = Ui.text(host, "检查状态", 13.5f, palette.text, Ui.W_MEDIUM);
        LinearLayout.LayoutParams checkLabelParams = new LinearLayout.LayoutParams(WRAP, WRAP);
        checkLabelParams.leftMargin = dp(7);
        checkButton.addView(checkLabel, checkLabelParams);
        checkButton.setOnClickListener(v -> state.checkOnline());
        actions.addView(checkButton, new LinearLayout.LayoutParams(0, dp(46), 1f));

        logoutButton = Ui.row(host);
        logoutButton.setGravity(Gravity.CENTER);
        logoutButton.setVisibility(View.GONE);
        logoutIcon = Glyph.of(host, Glyph.POWER, palette.danger, 14);
        logoutButton.addView(logoutIcon);
        logoutLabel = Ui.text(host, "下线", 13.5f, palette.danger, Ui.W_MEDIUM);
        LinearLayout.LayoutParams logoutLabelParams = new LinearLayout.LayoutParams(WRAP, WRAP);
        logoutLabelParams.leftMargin = dp(7);
        logoutButton.addView(logoutLabel, logoutLabelParams);
        logoutButton.setOnClickListener(v -> {
            if (state.busy || state.loggingOut) return;
            host.confirmAsync("下线当前设备", "下线后本机将立即断网，需要重新认证才能恢复上网。",
                    "确认下线", true, () -> state.logout());
        });
        LinearLayout.LayoutParams logoutParams = new LinearLayout.LayoutParams(0, dp(46), 1f);
        logoutParams.leftMargin = dp(10);
        actions.addView(logoutButton, logoutParams);

        hero.addView(actions, params(MATCH, WRAP, 10, 0, 0, 0));

        return hero;
    }

    private View buildBanner() {
        banner = Ui.row(host);
        banner.setVisibility(View.GONE);
        banner.setGravity(Gravity.TOP);
        Ui.padding(banner, 14, 12, 14, 12);
        bannerIcon = Glyph.of(host, Glyph.ALERT, palette.danger, 16);
        banner.addView(bannerIcon);
        bannerText = Ui.text(host, "", 12.5f, palette.danger, Ui.W_NORMAL);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(0, WRAP, 1f);
        textParams.leftMargin = dp(10);
        banner.addView(bannerText, textParams);
        return banner;
    }

    private View buildInfo() {
        LinearLayout card = Ui.card(host, palette);
        card.addView(sectionTitle("连接信息"));

        durationValue = Ui.mono(host, "--:--:--", 13.5f, palette.text);
        deviceValue = Ui.text(host, "电脑", 13.5f, palette.text, Ui.W_MEDIUM);
        portalValue = Ui.mono(host, "172.19.1.11", 12, palette.textDim);
        ipValue = Ui.mono(host, "172.17.32.239", 12, palette.textDim);

        card.addView(infoRow("在线时长", durationValue), params(MATCH, WRAP, 14, 0, 0, 0));
        card.addView(Ui.hairline(host, palette.stroke), params(MATCH, Math.max(1, dp(1)), 12, 0, 0, 0));
        card.addView(infoRow("认证设备", deviceValue), params(MATCH, WRAP, 12, 0, 0, 0));
        card.addView(Ui.hairline(host, palette.stroke), params(MATCH, Math.max(1, dp(1)), 12, 0, 0, 0));
        card.addView(infoRow("认证门户", portalValue), params(MATCH, WRAP, 12, 0, 0, 0));
        ipRow = infoRow("本机上网 IP", ipValue);
        card.addView(ipRow, params(MATCH, WRAP, 12, 0, 0, 0));
        return card;
    }

    private View buildRecent() {
        LinearLayout card = Ui.card(host, palette);
        LinearLayout head = Ui.row(host);
        head.addView(sectionTitle("最近记录"));
        head.addView(new View(host), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView all = Ui.text(host, "全部记录", 12, palette.accent, Ui.W_MEDIUM);
        all.setPadding(dp(6), dp(4), dp(2), dp(4));
        all.setOnClickListener(v -> host.switchTo(2));
        head.addView(all);
        card.addView(head);

        recentList = Ui.column(host);
        card.addView(recentList, params(MATCH, WRAP, 6, 0, 0, 0));
        return card;
    }

    private TextView sectionTitle(String text) {
        return Ui.text(host, text, 13.5f, palette.text, Ui.W_BOLD);
    }

    private View infoRow(String label, TextView value) {
        LinearLayout row = Ui.row(host);
        TextView l = Ui.text(host, label, 12.5f, palette.textDim, Ui.W_NORMAL);
        row.addView(l);
        row.addView(new View(host), new LinearLayout.LayoutParams(0, 1, 1f));
        value.setGravity(Gravity.END);
        row.addView(value);
        return row;
    }

    @Override
    public void refresh() {
        Settings settings = state.settings;
        boolean busy = state.busy;
        boolean loggingOut = state.loggingOut;
        OnlineStatus status = state.onlineStatus;
        boolean online = status == OnlineStatus.ONLINE || (status == null && state.success);

        String label;
        int tone;
        if (busy) {
            label = "认证中";
            tone = palette.accent;
        } else if (loggingOut) {
            label = "正在下线";
            tone = palette.danger;
        } else if (online) {
            label = "已在线";
            tone = palette.success;
        } else if (status == OnlineStatus.OFFLINE) {
            label = "未认证";
            tone = palette.warning;
        } else {
            label = "待检测";
            tone = palette.textDim;
        }

        chip.setText(label);
        chip.setTextColor(tone);
        chip.setBackground(Ui.round(host, alpha(tone, 0.14f), 999));

        statusLabel.setText(label);
        statusLabel.setTextColor(tone == palette.textDim ? palette.text : tone);
        // 时长只在真正有数据时出现：待检测/未认证时显示 "--:--:--" 只是噪声
        boolean showDuration = busy || (online && !loggingOut && state.onlineDuration != null);
        durationText.setVisibility(showDuration ? View.VISIBLE : View.GONE);
        if (busy) {
            durationText.setText("正在进行…");
        } else if (online && state.onlineDuration != null) {
            durationText.setText(state.onlineDuration);
        } else {
            durationText.setText("");
        }
        captionText.setText(online
                ? (loggingOut ? "正在注销在线会话" : "当前在线时长")
                : (busy ? "认证进行中" : "尚未认证"));

        ring.configure(alpha(palette.text, 0.08f), tone,
                ColorUtils.blendARGB(tone, Color.WHITE, palette.dark ? 0.45f : 0.3f),
                alpha(tone, 0.03f), 12);
        ring.setSpinning(busy || loggingOut);
        ring.setProgress(online ? 1f : 0f, true);

        accountText.setText(settings.username.isEmpty() ? "未填写账号" : settings.username);
        deviceText.setText("当前设备 · " + settings.profile().label);
        deviceValue.setText(settings.profile().label);
        portalValue.setText(settings.portalBase().replace("http://", "").replace("https://", ""));
        String userIp = settings.displayUserIp();
        if (userIp.isEmpty()) {
            ipRow.setVisibility(View.GONE);
        } else {
            ipRow.setVisibility(View.VISIBLE);
            ipValue.setText(userIp);
        }
        durationValue.setText(state.onlineDuration == null ? "--:--:--" : state.onlineDuration);
        syncTicker(online, busy || loggingOut);

        int start = busy ? palette.danger : palette.accent;
        int end = busy
                ? ColorUtils.blendARGB(palette.danger, Color.WHITE, 0.22f)
                : palette.accentLight;
        int fg = busy ? Color.WHITE : palette.onAccent;
        primary.setBackground(Ui.ripple(Ui.gradient(host, 27, start, end),
                Ui.round(host, Color.WHITE, 27), alpha(fg, 0.22f)));
        primaryIcon.setGlyph(busy || loggingOut ? Glyph.CLOSE : Glyph.POWER);
        primaryIcon.setColor(fg);
        primaryLabel.setText(busy ? "停止认证" : (loggingOut ? "正在下线…" : "一键认证"));
        primaryLabel.setTextColor(fg);
        primary.setAlpha(loggingOut ? 0.55f : 1f);

        boolean checkDisabled = busy || loggingOut || state.checking;
        checkButton.setEnabled(!checkDisabled);
        checkButton.setAlpha(checkDisabled ? 0.45f : 1f);
        checkButton.setBackground(state.checking
                ? Ui.round(host, alpha(palette.accent, 0.12f), 23)
                : Ui.ripple(Ui.roundStroke(host, palette.cardAlt, 23, palette.stroke, 1),
                Ui.round(host, Color.WHITE, 23), alpha(palette.text, 0.10f)));
        checkIcon.setColor(state.checking ? palette.accent : palette.textDim);
        checkLabel.setText(state.checking ? "正在检测…" : "检查状态");
        checkLabel.setTextColor(state.checking ? palette.accent : palette.text);

        // 下线按钮仅在在线且不在认证过程中出现；注销中点按无效并给出进度文案。
        boolean showLogout = online && !busy;
        logoutButton.setVisibility(showLogout ? View.VISIBLE : View.GONE);
        if (showLogout) {
            logoutButton.setEnabled(!loggingOut);
            logoutButton.setAlpha(loggingOut ? 0.6f : 1f);
            logoutButton.setBackground(Ui.ripple(
                    Ui.roundStroke(host, alpha(palette.danger, 0.08f), 23,
                            alpha(palette.danger, 0.32f), 1),
                    Ui.round(host, Color.WHITE, 23), alpha(palette.danger, 0.10f)));
            logoutIcon.setColor(palette.danger);
            logoutLabel.setText(loggingOut ? "正在下线…" : "下线");
            logoutLabel.setTextColor(palette.danger);
        }

        String message = state.displayMessage();
        if (message == null || message.isEmpty()) {
            banner.setVisibility(View.GONE);
        } else {
            int bannerTone;
            int glyphType;
            if (busy) {
                bannerTone = palette.accent;
                glyphType = Glyph.WIFI;
            } else if (state.success) {
                bannerTone = palette.success;
                glyphType = Glyph.CHECK;
            } else {
                bannerTone = palette.danger;
                glyphType = Glyph.ALERT;
            }
            banner.setVisibility(View.VISIBLE);
            banner.setBackground(Ui.round(host, alpha(bannerTone, 0.10f), 18));
            bannerIcon.setGlyph(glyphType);
            bannerIcon.setColor(bannerTone);
            bannerText.setText(message);
            bannerText.setTextColor(bannerTone);
        }

        rebuildRecent();
    }

    private void rebuildRecent() {
        recentList.removeAllViews();
        if (state.logs.isEmpty()) {
            TextView empty = Ui.text(host, "还没有认证记录", 12, palette.textFaint, Ui.W_NORMAL);
            recentList.addView(empty, params(WRAP, WRAP, 10, 2, 0, 0));
            return;
        }
        int count = Math.min(3, state.logs.size());
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                recentList.addView(Ui.hairline(host, palette.stroke), params(MATCH, Math.max(1, dp(1)), 0, 0, 0, 0));
            }
            recentList.addView(logRow(state.logs.get(i)), params(MATCH, WRAP, 9, 9, 0, 0));
        }
    }

    private View logRow(LogEntry entry) {
        LinearLayout row = Ui.row(host);
        row.setGravity(Gravity.TOP);
        View dot = new View(host);
        dot.setBackground(Ui.oval(host, entry.success ? palette.success : palette.danger));
        LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(dp(7), dp(7));
        dotParams.rightMargin = dp(10);
        dotParams.topMargin = dp(6);
        row.addView(dot, dotParams);

        LinearLayout texts = Ui.column(host);
        LinearLayout line = Ui.row(host);
        line.addView(Ui.text(host, entry.device, 12.5f, palette.text, Ui.W_MEDIUM));
        line.addView(new View(host), new LinearLayout.LayoutParams(0, 1, 1f));
        line.addView(Ui.mono(host, Fmt.logTime(entry.time), 10.5f, palette.textFaint));
        texts.addView(line, params(MATCH, WRAP, 0, 0, 0, 0));
        TextView msg = Ui.text(host, entry.message, 11.5f, palette.textDim, Ui.W_NORMAL);
        msg.setMaxLines(2);
        msg.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(msg, params(MATCH, WRAP, 2, 0, 0, 0));
        row.addView(texts, new LinearLayout.LayoutParams(0, WRAP, 1f));
        return row;
    }

    private void syncTicker(boolean online, boolean busy) {
        if (!busy && online && state.onlineDuration != null) {
            if (!ticking || tickSeq != state.durationSeq) {
                tickSeq = state.durationSeq;
                tickBaseSeconds = parseDuration(state.onlineDuration);
                tickBaseAt = SystemClock.elapsedRealtime();
                if (!ticking) {
                    ticking = true;
                    ticker.postDelayed(tickRun, 1000L);
                }
            }
            applyTick();
        } else {
            stopTicker();
            tickSeq = -1;
        }
    }

    private void stopTicker() {
        if (ticking) {
            ticking = false;
            ticker.removeCallbacks(tickRun);
        }
    }

    private void applyTick() {
        if (!ticking) return;
        long elapsed = Math.max(0L, (SystemClock.elapsedRealtime() - tickBaseAt) / 1000L);
        String text = formatDuration(tickBaseSeconds + (int) elapsed);
        durationText.setText(text);
        durationValue.setText(text);
    }

    private static int parseDuration(String text) {
        if (text == null) return 0;
        String[] parts = text.split(":");
        if (parts.length != 3) return 0;
        try {
            return Integer.parseInt(parts[0].trim()) * 3600
                    + Integer.parseInt(parts[1].trim()) * 60
                    + Integer.parseInt(parts[2].trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String formatDuration(int seconds) {
        int s = Math.max(0, seconds);
        return String.format(java.util.Locale.US, "%02d:%02d:%02d",
                s / 3600, (s % 3600) / 60, s % 60);
    }

    private int dp(float value) {
        return Ui.dpi(host, value);
    }

    private static int alpha(int color, float ratio) {
        int a = Math.round(ratio * 255f);
        return (a << 24) | (color & 0x00FFFFFF);
    }

    private static LinearLayout.LayoutParams params(int width, int height,
                                                    int top, int bottom, int left, int right) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(width, height);
        p.setMargins(left, top, right, bottom);
        return p;
    }
}
