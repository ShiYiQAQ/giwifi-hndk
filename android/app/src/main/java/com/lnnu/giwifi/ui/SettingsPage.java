package com.lnnu.giwifi.ui;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.material.switchmaterial.SwitchMaterial;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.lnnu.giwifi.BuildConfig;
import com.lnnu.giwifi.MainActivity;
import com.lnnu.giwifi.data.DeviceProfile;
import com.lnnu.giwifi.data.Settings;

/** 设置页：账号、网络、设备类型、外观与关于。改动自动保存。 */
public class SettingsPage extends Page {

    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private final Handler debounce = new Handler(Looper.getMainLooper());
    private Settings draft;

    private EditText usernameField;
    private EditText passwordField;
    private EditText serverField;
    private EditText acField;
    private EditText customUaField;
    private SwitchMaterial rememberSwitch;
    private SwitchMaterial pureBlackSwitch;
    private LinearLayout deviceChips;
    private LinearLayout customUaBox;
    private LinearLayout themeRow;
    private LinearLayout accentRow;

    public SettingsPage(MainActivity host) {
        super(host);
        draft = state.settings.copy();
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

        LinearLayout header = Ui.column(host);
        TextView title = Ui.text(host, "设置", 30, palette.text, Ui.W_BOLD);
        title.setLetterSpacing(-0.02f);
        header.addView(title);
        header.addView(Ui.text(host, "改动会自动保存到本机", 12, palette.textDim, Ui.W_NORMAL),
                params(WRAP, WRAP, 2, 0, 0, 0));
        content.addView(header);

        content.addView(buildAccountCard(), params(MATCH, WRAP, 16, 0, 0, 0));
        content.addView(buildNetworkCard(), params(MATCH, WRAP, 12, 0, 0, 0));
        content.addView(buildDeviceCard(), params(MATCH, WRAP, 12, 0, 0, 0));
        content.addView(buildAppearanceCard(), params(MATCH, WRAP, 12, 0, 0, 0));
        content.addView(buildAboutCard(), params(MATCH, WRAP, 12, 0, 0, 0));
        return scroll;
    }

    // ================= 账号 =================

    private View buildAccountCard() {
        LinearLayout card = Ui.card(host, palette);
        card.addView(sectionTitle("上网账号"));

        usernameField = addInput(card, "手机号", draft.username, false,
                InputType.TYPE_CLASS_PHONE, false, 14);
        passwordField = addInput(card, "密码", draft.password, false,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, true, 10);
        passwordField.setTypeface(Typeface.DEFAULT);

        TextView note = Ui.text(host,
                "账号密码只写在本机应用私有目录（settings.json），不会上传到任何第三方服务器。",
                11.5f, palette.textFaint, Ui.W_NORMAL);
        card.addView(note, params(MATCH, WRAP, 10, 0, 0, 0));

        rememberSwitch = buildSwitch(draft.remember, checked -> {
            draft.remember = checked;
            persist(false);
        });
        card.addView(switchRow("在本机记住账号密码", "关闭后保存设置会清掉已存凭据", rememberSwitch),
                params(MATCH, WRAP, 12, 0, 0, 0));
        return card;
    }

    // ================= 网络 =================

    private View buildNetworkCard() {
        LinearLayout card = Ui.card(host, palette);
        card.addView(sectionTitle("认证门户"));

        serverField = addInput(card, "认证服务器地址", draft.serverUrl, true,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI, false, 14);
        acField = addInput(card, "校园 AC 名称（wlanacname）", draft.wlanAcName, true,
                InputType.TYPE_CLASS_TEXT, false, 10);

        TextView note = Ui.text(host,
                "校本部默认 AC 为 GiWiFi_HNDK。可以直接粘贴整条门户登录地址，"
                        + "程序会自动取出主机与 wlanuserip。",
                11.5f, palette.textFaint, Ui.W_NORMAL);
        card.addView(note, params(MATCH, WRAP, 10, 0, 0, 0));
        return card;
    }

    // ================= 设备 =================

    private View buildDeviceCard() {
        LinearLayout card = Ui.card(host, palette);
        card.addView(sectionTitle("设备类型"));
        card.addView(Ui.text(host, "门户按 User-Agent 判定终端槽位（手机 / 平板 / 电脑）", 11.5f,
                palette.textFaint, Ui.W_NORMAL), params(MATCH, WRAP, 4, 0, 0, 0));

        HorizontalScrollView scroller = new HorizontalScrollView(host);
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.setClipToPadding(false);
        deviceChips = Ui.row(host);
        deviceChips.setPadding(dp(1), dp(1), dp(1), dp(1));
        scroller.addView(deviceChips, new HorizontalScrollView.LayoutParams(WRAP, WRAP));
        card.addView(scroller, params(MATCH, WRAP, 12, 0, 0, 0));

        customUaBox = Ui.column(host);
        customUaField = addInput(customUaBox, "自定义 User-Agent", draft.customUa, true,
                InputType.TYPE_CLASS_TEXT, false, 2);
        customUaField.setMinLines(2);
        customUaField.setGravity(Gravity.TOP);
        card.addView(customUaBox, params(MATCH, WRAP, 10, 0, 0, 0));

        renderChips();
        updateCustomVisibility();
        return card;
    }

    private void renderChips() {
        deviceChips.removeAllViews();
        for (DeviceProfile profile : DeviceProfile.PRESETS) {
            boolean selected = profile.id.equals(draft.profileId);
            TextView chip = Ui.text(host, profile.label, 13,
                    selected ? palette.onAccent : palette.text, Ui.W_MEDIUM);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(16), dp(9), dp(16), dp(9));
            chip.setBackground(selected
                    ? Ui.round(host, palette.accent, 999)
                    : Ui.ripple(Ui.roundStroke(host, palette.cardAlt, 999, palette.stroke, 1),
                    Ui.round(host, Color.WHITE, 999), alpha(palette.text, 0.10f)));
            chip.setOnClickListener(v -> {
                draft.profileId = profile.id;
                renderChips();
                updateCustomVisibility();
                persist(false);
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(WRAP, WRAP);
            params.rightMargin = dp(8);
            deviceChips.addView(chip, params);
        }
    }

    private void updateCustomVisibility() {
        customUaBox.setVisibility("custom".equals(draft.profileId) ? View.VISIBLE : View.GONE);
    }

    // ================= 外观 =================

    private View buildAppearanceCard() {
        LinearLayout card = Ui.card(host, palette);
        card.addView(sectionTitle("外观"));

        card.addView(Ui.text(host, "主题", 12, palette.textDim, Ui.W_NORMAL),
                params(WRAP, WRAP, 14, 0, 0, 0));
        themeRow = Ui.row(host);
        themeRow.setBackground(Ui.round(host, palette.cardAlt, 15));
        themeRow.setPadding(dp(4), dp(4), dp(4), dp(4));
        card.addView(themeRow, params(MATCH, WRAP, 8, 0, 0, 0));

        card.addView(Ui.text(host, "主色", 12, palette.textDim, Ui.W_NORMAL),
                params(WRAP, WRAP, 16, 0, 0, 0));
        accentRow = Ui.row(host);
        card.addView(accentRow, params(MATCH, WRAP, 8, 0, 0, 0));

        pureBlackSwitch = buildSwitch(draft.pureBlack, checked -> {
            draft.pureBlack = checked;
            persist(true);
        });
        card.addView(switchRow("纯黑背景", "仅深色模式下生效", pureBlackSwitch),
                params(MATCH, WRAP, 14, 0, 0, 0));

        renderTheme();
        renderAccents();
        return card;
    }

    private void renderTheme() {
        themeRow.removeAllViews();
        String[] keys = {Settings.THEME_SYSTEM, Settings.THEME_LIGHT, Settings.THEME_DARK};
        String[] labels = {"跟随系统", "浅色", "深色"};
        for (int i = 0; i < keys.length; i++) {
            boolean selected = keys[i].equals(draft.themeMode);
            TextView seg = Ui.text(host, labels[i], 12.5f,
                    selected ? palette.text : palette.textDim,
                    selected ? Ui.W_MEDIUM : Ui.W_NORMAL);
            seg.setGravity(Gravity.CENTER);
            seg.setBackground(selected ? Ui.round(host, palette.card, 12) : null);
            if (selected) seg.setElevation(dp(1));
            final String key = keys[i];
            seg.setOnClickListener(v -> {
                if (key.equals(draft.themeMode)) return;
                draft.themeMode = key;
                renderTheme();
                persist(true);
            });
            themeRow.addView(seg, new LinearLayout.LayoutParams(0, dp(38), 1f));
        }
    }

    private void renderAccents() {
        accentRow.removeAllViews();
        for (int i = 0; i < Palette.ACCENT_KEYS.length; i++) {
            String key = Palette.ACCENT_KEYS[i];
            int color = Palette.accentColor(key, palette.dark);
            boolean selected = key.equals(draft.accent);

            FrameLayout box = new FrameLayout(host);
            View circle = new View(host);
            circle.setBackground(Ui.oval(host, color));
            FrameLayout.LayoutParams circleParams =
                    new FrameLayout.LayoutParams(dp(30), dp(30), Gravity.CENTER);
            box.addView(circle, circleParams);
            if (selected) {
                Glyph check = Glyph.of(host, Glyph.CHECK, isLight(color) ? 0xFF16200A : Color.WHITE, 15);
                box.addView(check, new FrameLayout.LayoutParams(dp(15), dp(15), Gravity.CENTER));
            }
            final String id = key;
            box.setOnClickListener(v -> {
                draft.accent = id;
                renderAccents();
                persist(true);
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(46), dp(44));
            accentRow.addView(box, params);
        }
    }

    // ================= 关于 =================

    private View buildAboutCard() {
        LinearLayout card = Ui.card(host, palette);
        card.addView(sectionTitle("关于"));

        card.addView(aboutRow("版本", "v" + BuildConfig.VERSION_NAME), params(MATCH, WRAP, 12, 0, 0, 0));
        card.addView(Ui.hairline(host, palette.stroke), params(MATCH, Math.max(1, dp(1)), 10, 0, 0, 0));
        card.addView(aboutRow("认证协议", "GiWiFi gportal / AES-128-CBC"), params(MATCH, WRAP, 10, 0, 0, 0));
        card.addView(Ui.hairline(host, palette.stroke), params(MATCH, Math.max(1, dp(1)), 10, 0, 0, 0));
        card.addView(aboutRow("源码许可", "MIT · 非学校官方软件"), params(MATCH, WRAP, 10, 0, 0, 0));

        TextView hint = Ui.text(host,
                "账号、密码与认证记录只保存在本机，认证请求直接发往你填写的校园网认证服务器，"
                        + "不经过任何第三方服务器。请只用于你获准使用的账号。",
                11.5f, palette.textFaint, Ui.W_NORMAL);
        card.addView(hint, params(MATCH, WRAP, 12, 0, 0, 0));
        return card;
    }

    private View aboutRow(String label, String value) {
        LinearLayout row = Ui.row(host);
        row.addView(Ui.text(host, label, 13, palette.textDim, Ui.W_NORMAL));
        row.addView(new View(host), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView v = Ui.text(host, value, 12.5f, palette.text, Ui.W_MEDIUM);
        v.setGravity(Gravity.END);
        row.addView(v);
        return row;
    }

    // ================= 组件 =================

    private TextView sectionTitle(String text) {
        return Ui.text(host, text, 14, palette.text, Ui.W_BOLD);
    }

    /**
     * 自绘输入框：说明文字在框外，框内只有输入框（密码框右侧带显示切换）。
     * 不用 TextInputLayout 是为了避免它自带的浮动 hint 内边距，
     * 那样会让同一张卡片里的字段左边界逐级缩进。
     */
    private EditText addInput(LinearLayout parent, String label, String value,
                              boolean mono, int inputType, boolean password, int marginTop) {
        LinearLayout field = Ui.column(host);
        field.addView(Ui.text(host, label, 11.5f, palette.textDim, Ui.W_NORMAL),
                params(MATCH, WRAP, 0, 0, 2, 0));

        LinearLayout box = Ui.row(host);
        box.setBackground(Ui.roundStroke(host, palette.cardAlt, 14, palette.stroke, 1));
        box.setMinimumHeight(dp(48));
        Ui.padding(box, 12, 0, 4, 0);

        EditText edit = new EditText(host);
        edit.setId(View.generateViewId());
        edit.setText(value == null ? "" : value);
        edit.setTextSize(14);
        edit.setTextColor(palette.text);
        edit.setHintTextColor(palette.textDim);
        edit.setInputType(inputType);
        edit.setTypeface(mono ? Typeface.MONOSPACE : Typeface.DEFAULT);
        edit.setBackground(null);
        edit.setPadding(dp(2), dp(13), dp(2), dp(13));
        edit.setHighlightColor(alpha(palette.accent, 0.25f));
        edit.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                scheduleSave();
            }
        });
        box.addView(edit, new LinearLayout.LayoutParams(0, WRAP, 1f));

        if (password) {
            TextView reveal = Ui.text(host, "显示", 12, palette.accent, Ui.W_MEDIUM);
            reveal.setPadding(dp(8), dp(8), dp(8), dp(8));
            reveal.setOnClickListener(v -> {
                boolean hidden = (edit.getInputType() & InputType.TYPE_TEXT_VARIATION_PASSWORD) != 0;
                if (hidden) {
                    edit.setInputType(InputType.TYPE_CLASS_TEXT
                            | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
                    edit.setTypeface(Typeface.DEFAULT);
                    reveal.setText("隐藏");
                } else {
                    edit.setInputType(InputType.TYPE_CLASS_TEXT
                            | InputType.TYPE_TEXT_VARIATION_PASSWORD);
                    edit.setTypeface(Typeface.DEFAULT);
                    reveal.setText("显示");
                }
                edit.setSelection(edit.getText().length());
            });
            box.addView(reveal);
        }

        field.addView(box, params(MATCH, WRAP, 6, 0, 0, 0));
        parent.addView(field, params(MATCH, WRAP, marginTop, 0, 0, 0));
        return edit;
    }

    private SwitchMaterial buildSwitch(boolean initial, SwitchListener listener) {
        SwitchMaterial sw = new SwitchMaterial(host);
        sw.setChecked(initial);
        sw.setThumbTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[0]},
                new int[]{palette.accent, 0xFFF2F2F2}));
        sw.setTrackTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[0]},
                new int[]{alpha(palette.accent, 0.45f), alpha(palette.textDim, 0.35f)}));
        sw.setOnCheckedChangeListener((button, checked) -> listener.onChanged(checked));
        return sw;
    }

    private View switchRow(String title, String subtitle, SwitchMaterial sw) {
        LinearLayout row = Ui.row(host);
        LinearLayout texts = Ui.column(host);
        texts.addView(Ui.text(host, title, 13.5f, palette.text, Ui.W_MEDIUM));
        texts.addView(Ui.text(host, subtitle, 11.5f, palette.textDim, Ui.W_NORMAL),
                params(WRAP, WRAP, 3, 0, 0, 0));
        row.addView(texts, new LinearLayout.LayoutParams(0, WRAP, 1f));
        sw.setPadding(dp(4), 0, dp(4), 0);
        row.addView(sw);
        row.setOnClickListener(v -> sw.setChecked(!sw.isChecked()));
        return row;
    }

    private interface SwitchListener {
        void onChanged(boolean checked);
    }

    // ================= 保存 =================

    private void scheduleSave() {
        debounce.removeCallbacks(saveTask);
        debounce.postDelayed(saveTask, 400);
    }

    private final Runnable saveTask = () -> persist(false);

    private void collect() {
        draft.username = usernameField.getText().toString();
        draft.password = passwordField.getText().toString();
        String server = serverField.getText().toString().trim();
        String ac = acField.getText().toString().trim();
        draft.serverUrl = server.isEmpty() ? Settings.DEFAULT_SERVER : server;
        draft.wlanAcName = ac.isEmpty() ? Settings.DEFAULT_WLAN_AC : ac;
        draft.customUa = customUaField.getText().toString().trim();
    }

    private void persist(boolean applyAppearance) {
        collect();
        state.saveSettings(draft.copy());
        if (applyAppearance) host.applyAppearance();
    }

    private static boolean isLight(int color) {
        int r = (color >> 16) & 0xff;
        int g = (color >> 8) & 0xff;
        int b = color & 0xff;
        return (r * 299 + g * 587 + b * 114) / 1000 > 160;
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
