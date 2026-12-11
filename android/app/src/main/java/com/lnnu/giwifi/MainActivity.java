package com.lnnu.giwifi;

import android.content.DialogInterface;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.lnnu.giwifi.data.Settings;
import com.lnnu.giwifi.ui.BottomBar;
import com.lnnu.giwifi.ui.LogsPage;
import com.lnnu.giwifi.ui.Page;
import com.lnnu.giwifi.ui.Palette;
import com.lnnu.giwifi.ui.SettingsPage;
import com.lnnu.giwifi.ui.StatusPage;
import com.lnnu.giwifi.ui.Ui;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;

/** 单 Activity + 三个页面：状态 / 设置 / 记录。 */
public class MainActivity extends AppCompatActivity
        implements AppState.ConfirmUi, AppState.Listener {

    private static final String KEY_TAB = "tab";

    private Palette palette;
    private FrameLayout container;
    private BottomBar bottomBar;
    private Page[] pages;
    private Page current;
    private int index;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);

        palette = Palette.create(this);
        applyBars();

        AppState state = AppState.get(this);
        state.attachConfirmUi(this);
        state.addListener(this);

        buildUi();

        int tab = savedInstanceState == null ? 0 : savedInstanceState.getInt(KEY_TAB, 0);
        showPage(tab, false);

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (index != 0) {
                    switchTo(0);
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
    }

    private void buildUi() {
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(palette.bg);
        root.setGravity(Gravity.CENTER_HORIZONTAL);

        // 平板 / 大屏上把内容收进一条居中的窄列，避免卡片被拉成整屏那么宽；
        // 手机上 contentWidth() 正好等于屏宽，行为与之前一致。
        LinearLayout surface = Ui.column(this);
        root.addView(surface, new LinearLayout.LayoutParams(
                contentWidth(), ViewGroup.LayoutParams.MATCH_PARENT));

        container = new FrameLayout(this);
        surface.addView(container, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        bottomBar = new BottomBar(this, palette, this::switchTo);
        surface.addView(bottomBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        pages = new Page[]{new StatusPage(this), new SettingsPage(this), new LogsPage(this)};
        for (Page page : pages) {
            View view = page.view();
            view.setVisibility(View.GONE);
            container.addView(view, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        setContentView(root);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            androidx.core.graphics.Insets bars =
                    insets.getInsets(WindowInsetsCompat.Type.systemBars());
            androidx.core.graphics.Insets ime =
                    insets.getInsets(WindowInsetsCompat.Type.ime());
            container.setPadding(0, bars.top, 0, ime.bottom);
            bottomBar.setPadding(0, 0, 0, bars.bottom);
            return insets;
        });
    }

    /** 内容列宽度：手机即屏宽，平板按屏宽收敛到 640dp 上限。 */
    private int contentWidth() {
        Configuration config = getResources().getConfiguration();
        int screenDp = config.screenWidthDp > 0 ? config.screenWidthDp : 400;
        boolean large = config.smallestScreenWidthDp >= 600;
        int widthDp = large ? Math.min(screenDp, screenDp > 1000 ? 720 : 640) : screenDp;
        return Ui.dpi(this, widthDp);
    }

    private void applyBars() {
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        controller.setAppearanceLightStatusBars(!palette.dark);
        controller.setAppearanceLightNavigationBars(!palette.dark);
    }

    public Palette palette() {
        return palette;
    }

    public void switchTo(int target) {
        showPage(target, true);
    }

    private void showPage(int target, boolean animate) {
        if (pages == null) return;
        int next = Math.max(0, Math.min(pages.length - 1, target));
        if (current != null && current != pages[next]) {
            current.view().setVisibility(View.GONE);
        }
        Page page = pages[next];
        View view = page.view();
        view.setVisibility(View.VISIBLE);
        if (animate) {
            view.setAlpha(0f);
            view.animate().alpha(1f).setDuration(180L).start();
        } else {
            view.setAlpha(1f);
        }
        current = page;
        index = next;
        bottomBar.setSelected(next);
        page.refresh();
    }

    /** 主题 / 主色 / 纯黑变化后重建界面。 */
    public void applyAppearance() {
        Settings settings = AppState.get(this).settings;
        int mode = GiWiFiApp.nightModeOf(settings.themeMode);
        if (AppCompatDelegate.getDefaultNightMode() != mode) {
            AppCompatDelegate.setDefaultNightMode(mode);
        } else {
            recreate();
        }
    }

    @Override
    public void onStateChanged() {
        if (current != null) current.refresh();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(KEY_TAB, index);
    }

    @Override
    protected void onDestroy() {
        AppState.get(this).removeListener(this);
        super.onDestroy();
    }

    // ================= 对话框 =================

    /** 非阻塞确认框。 */
    public void confirmAsync(String title, String message, String positive,
                             boolean destructive, Runnable onConfirm) {
        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setMessage(message)
                .setNegativeButton("取消", null)
                .setPositiveButton(positive, (d, w) -> onConfirm.run())
                .create();
        dialog.setOnShowListener(d -> tintDialog(dialog, destructive));
        dialog.show();
    }

    /**
     * 阻塞式确认框：认证线程在等待用户回答，因此这里必须等对话框关闭再返回。
     * 只允许从后台线程调用。
     */
    private boolean blockingConfirm(String title, String message, String positive,
                                    boolean destructive) {
        final CountDownLatch latch = new CountDownLatch(1);
        final AtomicBoolean accepted = new AtomicBoolean(false);
        Handler handler = new Handler(Looper.getMainLooper());

        handler.post(() -> {
            if (isFinishing() || isDestroyed()) {
                latch.countDown();
                return;
            }
            AlertDialog dialog = new MaterialAlertDialogBuilder(MainActivity.this)
                    .setTitle(title)
                    .setMessage(message)
                    .setNegativeButton("取消", (d, w) -> latch.countDown())
                    .setPositiveButton(positive, (d, w) -> {
                        accepted.set(true);
                        latch.countDown();
                    })
                    .setOnCancelListener(d -> latch.countDown())
                    .create();
            dialog.setOnShowListener(d -> tintDialog(dialog, destructive));
            dialog.setOnDismissListener(d -> latch.countDown());
            dialog.show();
        });

        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return accepted.get();
    }

    private void tintDialog(AlertDialog dialog, boolean destructive) {
        if (dialog.getButton(DialogInterface.BUTTON_POSITIVE) != null) {
            dialog.getButton(DialogInterface.BUTTON_POSITIVE)
                    .setTextColor(destructive ? palette.danger : palette.accent);
        }
        if (dialog.getButton(DialogInterface.BUTTON_NEGATIVE) != null) {
            dialog.getButton(DialogInterface.BUTTON_NEGATIVE).setTextColor(palette.textDim);
        }
    }

    // ================= 认证流程的确认回调（后台线程） =================

    @Override
    public boolean confirmRebind(String info) {
        return blockingConfirm("需要更换绑定设备",
                info + "\n\n确认后将自动提交换绑并重新认证；此操作会消耗一次更换设备次数。",
                "确认换绑", false);
    }

    @Override
    public boolean confirmSwitch() {
        return blockingConfirm("当前设备已在线",
                "已在线状态无法验证账号密码是否正确。是否先下线当前设备，再用所选设备类型重新认证？",
                "下线并重试", false);
    }
}
