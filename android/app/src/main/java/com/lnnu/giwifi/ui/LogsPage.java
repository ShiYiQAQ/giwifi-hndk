package com.lnnu.giwifi.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.lnnu.giwifi.MainActivity;
import com.lnnu.giwifi.data.LogEntry;

/** 记录页：最近 50 条认证记录，支持复制与清空。 */
public class LogsPage extends Page {

    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private TextView countPill;
    private LinearLayout listBox;
    private LinearLayout listCard;
    private View emptyBox;

    public LogsPage(MainActivity host) {
        super(host);
    }

    @Override
    protected View build() {
        ScrollView scroll = new ScrollView(host);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(true);

        LinearLayout content = Ui.column(host);
        content.setPadding(dp(18), dp(8), dp(18), dp(104));
        scroll.addView(content, new FrameLayout.LayoutParams(MATCH, WRAP));

        LinearLayout header = Ui.row(host);
        LinearLayout titles = Ui.column(host);
        TextView title = Ui.text(host, "记录", 30, palette.text, Ui.W_BOLD);
        title.setLetterSpacing(-0.02f);
        titles.addView(title);
        countPill = Ui.text(host, "0 条", 12, palette.textDim, Ui.W_NORMAL);
        titles.addView(countPill, params(WRAP, WRAP, 2, 0, 0, 0));
        header.addView(titles, new LinearLayout.LayoutParams(0, WRAP, 1f));
        header.addView(iconButton(Glyph.COPY, "复制全部", this::copyAll));
        header.addView(iconButton(Glyph.TRASH, "清空记录", this::clearAll),
                params(WRAP, WRAP, 0, 0, 8, 0));
        content.addView(header);

        emptyBox = buildEmpty();
        content.addView(emptyBox, params(MATCH, WRAP, 40, 0, 0, 0));

        LinearLayout card = Ui.card(host, palette);
        listBox = Ui.column(host);
        card.addView(listBox);
        listCard = card;
        content.addView(card, params(MATCH, WRAP, 16, 0, 0, 0));

        refresh();
        return scroll;
    }

    private View buildEmpty() {
        LinearLayout box = Ui.column(host);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.addView(Glyph.of(host, Glyph.LIST, alpha(palette.textFaint, 0.7f), 36));
        TextView text = Ui.text(host, "还没有认证记录", 14, palette.textDim, Ui.W_MEDIUM);
        text.setGravity(Gravity.CENTER);
        box.addView(text, params(MATCH, WRAP, 12, 0, 0, 0));
        TextView hint = Ui.text(host, "成功或失败都会记一条，最多保留 50 条", 12,
                palette.textFaint, Ui.W_NORMAL);
        hint.setGravity(Gravity.CENTER);
        box.addView(hint, params(MATCH, WRAP, 4, 0, 0, 0));
        return box;
    }

    private View iconButton(int glyph, String description, Runnable action) {
        FrameLayout button = new FrameLayout(host);
        button.setContentDescription(description);
        button.setBackground(Ui.ripple(Ui.roundStroke(host, palette.card, 999, palette.stroke, 1),
                Ui.round(host, Color.WHITE, 999), alpha(palette.text, 0.10f)));
        button.setElevation(dp(1));
        button.addView(Glyph.of(host, glyph, palette.textDim, 19),
                new FrameLayout.LayoutParams(dp(19), dp(19), Gravity.CENTER));
        button.setOnClickListener(v -> action.run());
        button.setLayoutParams(new LinearLayout.LayoutParams(dp(42), dp(42)));
        return button;
    }

    @Override
    public void refresh() {
        countPill.setText(state.logs.size() + " 条 · 仅存本机");
        boolean empty = state.logs.isEmpty();
        emptyBox.setVisibility(empty ? View.VISIBLE : View.GONE);
        // 卡片本身也要一起隐藏，否则空列表会留下一个带内边距的空白圆角块。
        listCard.setVisibility(empty ? View.GONE : View.VISIBLE);
        listBox.setVisibility(empty ? View.GONE : View.VISIBLE);

        listBox.removeAllViews();
        for (int i = 0; i < state.logs.size(); i++) {
            if (i > 0) {
                View line = Ui.hairline(host, palette.stroke);
                LinearLayout.LayoutParams lineParams = new LinearLayout.LayoutParams(MATCH,
                        Math.max(1, dp(1)));
                lineParams.leftMargin = dp(16);
                lineParams.rightMargin = dp(16);
                listBox.addView(line, lineParams);
            }
            listBox.addView(row(state.logs.get(i)));
        }
    }

    private View row(LogEntry entry) {
        LinearLayout row = Ui.row(host);
        row.setGravity(Gravity.TOP);
        row.setPadding(dp(2), dp(12), dp(2), dp(12));

        View dot = new View(host);
        dot.setBackground(Ui.oval(host, entry.success ? palette.success : palette.danger));
        LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(dp(7), dp(7));
        dotParams.rightMargin = dp(10);
        dotParams.topMargin = dp(6);
        row.addView(dot, dotParams);

        TextView time = Ui.mono(host, Fmt.logTime(entry.time), 10.5f, palette.textFaint);
        LinearLayout.LayoutParams timeParams = new LinearLayout.LayoutParams(WRAP, WRAP);
        timeParams.rightMargin = dp(8);
        timeParams.topMargin = dp(1);
        row.addView(time, timeParams);

        TextView device = Ui.pill(host, entry.device, alpha(palette.textDim, 0.10f),
                palette.textDim, 10);
        LinearLayout.LayoutParams deviceParams = new LinearLayout.LayoutParams(WRAP, WRAP);
        deviceParams.rightMargin = dp(8);
        row.addView(device, deviceParams);

        TextView message = Ui.text(host, entry.message, 12, palette.text, Ui.W_NORMAL);
        message.setMaxLines(2);
        message.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(message, new LinearLayout.LayoutParams(0, WRAP, 1f));
        return row;
    }

    private void copyAll() {
        if (state.logs.isEmpty()) {
            toast("暂无记录可复制");
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (LogEntry entry : state.logs) {
            sb.append(Fmt.logTime(entry.time)).append('\t')
                    .append(entry.device).append('\t')
                    .append(entry.message).append('\n');
        }
        ClipboardManager clipboard = (ClipboardManager) host.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("GiWiFi 认证记录", sb.toString()));
        }
        toast("已复制 " + state.logs.size() + " 条记录");
    }

    private void clearAll() {
        if (state.logs.isEmpty()) {
            toast("暂无记录");
            return;
        }
        host.confirmAsync("清空认证记录", "将删除本机保存的全部认证记录，此操作不可撤销。",
                "清空", true, () -> {
                    state.clearLogs();
                    toast("记录已清空");
                });
    }

    private void toast(String text) {
        Toast.makeText(host, text, Toast.LENGTH_SHORT).show();
    }

    private static int alpha(int color, float ratio) {
        int a = Math.round(ratio * 255f);
        return (a << 24) | (color & 0x00FFFFFF);
    }

    private int dp(float value) {
        return Ui.dpi(host, value);
    }

    private static LinearLayout.LayoutParams params(int width, int height,
                                                    int top, int bottom, int left, int right) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(width, height);
        p.setMargins(left, top, right, bottom);
        return p;
    }
}
