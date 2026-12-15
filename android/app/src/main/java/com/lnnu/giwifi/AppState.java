package com.lnnu.giwifi;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.lnnu.giwifi.data.LogEntry;
import com.lnnu.giwifi.data.Settings;
import com.lnnu.giwifi.data.SettingsStore;
import com.lnnu.giwifi.net.AuthCancelledException;
import com.lnnu.giwifi.net.AuthService;
import com.lnnu.giwifi.net.LoginOutcome;
import com.lnnu.giwifi.net.LoginStage;
import com.lnnu.giwifi.net.OnlineStatus;
import com.lnnu.giwifi.net.PortalException;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 全局状态与动作编排（视图只读状态、只发动作）。
 *
 * <p>进度（{@link #stage}）与结局（{@link #outcome}）分开保存：视图按 stage 画进度，
 * 按 outcome 画结果，不靠文案推断成败。
 */
public final class AppState {

    public interface Listener {
        void onStateChanged();
    }

    /** 需要用户确认时由 Activity 实现：在后台线程上调用，需阻塞到用户回答。 */
    public interface ConfirmUi extends AuthService.ConfirmHandler {
        @Override
        boolean confirmRebind(String info);

        @Override
        boolean confirmSwitch();
    }

    private static volatile AppState instance;

    public static AppState get(Context context) {
        if (instance == null) {
            synchronized (AppState.class) {
                if (instance == null) instance = new AppState(context.getApplicationContext());
            }
        }
        return instance;
    }

    private final SettingsStore store;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();

    public Settings settings = new Settings();
    public List<LogEntry> logs = new ArrayList<>();
    public LoginStage stage = LoginStage.IDLE;
    public LoginOutcome outcome;
    public String message;
    public boolean success;
    public boolean busy;
    public boolean checking;
    public boolean cancelling;
    /** 正在注销当前在线设备（下线）。 */
    public boolean loggingOut;
    public OnlineStatus onlineStatus;
    public String onlineDuration;
    /** 每次同步到新的在线时长自增，供视图重置本地秒表基线。 */
    public int durationSeq;

    private volatile AuthService active;
    private ConfirmUi confirmUi;

    private AppState(Context context) {
        store = new SettingsStore(context);
        // 首屏直接同步读取：配置文件只有几 KB，避免页面先渲染默认值再闪一下。
        settings = store.load();
        logs = store.loadLog();
    }

    // ================= 订阅 =================

    public void addListener(Listener listener) {
        listeners.add(listener);
    }

    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    public void attachConfirmUi(ConfirmUi ui) {
        this.confirmUi = ui;
    }

    public void notifyListeners() {
        for (Listener listener : listeners) {
            try {
                listener.onStateChanged();
            } catch (Exception ignored) {
                // 单个视图异常不影响其他订阅者
            }
        }
    }

    // ================= 进度与文案 =================

    /** 进行中的进度文案；没有进行中的认证时为 null。 */
    public String progressMessage() {
        if (cancelling) return "正在停止认证…";
        if (stage == null) return null;
        return stage.progressText();
    }

    public String displayMessage() {
        String progress = busy ? progressMessage() : null;
        if (progress != null) return progress;
        return message;
    }

    // ================= 动作 =================

    public void saveSettings(Settings next) {
        settings = next;
        notifyListeners();
        executor.execute(() -> {
            store.save(next);
            main.post(this::notifyListeners);
        });
    }

    public void login() {
        if (busy || loggingOut) return;
        final Settings s = settings;
        if (s.username.trim().isEmpty()) {
            success = false;
            message = "请先在「设置」里填写校园网上网账号";
            notifyListeners();
            return;
        }
        final String ua = s.userAgent();
        if (ua == null || ua.trim().isEmpty()) {
            success = false;
            message = "自定义 UA 为空，请填写或换一个设备类型";
            notifyListeners();
            return;
        }

        busy = true;
        cancelling = false;
        stage = LoginStage.PREPARING;
        outcome = null;
        message = null;
        success = false;
        notifyListeners();

        final String deviceLabel = s.profile().label;
        executor.execute(() -> {
            final AuthService service = new AuthService(s.portalBase(), s.wlanAcName, s.wlanUserIp());
            active = service;

            boolean ok = false;
            String text;
            String duration = null;
            LoginOutcome result = null;
            OnlineStatus status;
            try {
                result = service.login(s.username, s.password, ua, "2", confirmUi, stage -> {
                    main.post(() -> {
                        AppState.this.stage = stage;
                        notifyListeners();
                    });
                });
                ok = result.success();
                text = result.message();
                duration = result.onlineDuration();
                status = ok ? OnlineStatus.ONLINE : OnlineStatus.OFFLINE;
            } catch (AuthCancelledException e) {
                text = "认证已停止";
                status = OnlineStatus.UNKNOWN;
            } catch (PortalException e) {
                text = e.getMessage();
                status = OnlineStatus.UNKNOWN;
            } catch (Throwable t) {
                text = PortalException.userFacingMessage(t);
                status = OnlineStatus.UNKNOWN;
            }

            LogEntry entry = new LogEntry(System.currentTimeMillis(), deviceLabel, ok, text);
            store.appendLog(entry);

            final boolean finalOk = ok;
            final String finalText = text;
            final String finalDuration = duration;
            final OnlineStatus finalStatus = status;
            final LoginOutcome finalOutcome = result;

            main.post(() -> {
                logs.add(0, entry);
                while (logs.size() > 50) logs.remove(logs.size() - 1);
                busy = false;
                cancelling = false;
                stage = LoginStage.DONE;
                outcome = finalOutcome;
                success = finalOk;
                message = finalText;
                onlineDuration = finalDuration;
                durationSeq++;
                onlineStatus = finalStatus;
                if (active == service) active = null;
                notifyListeners();
            });
        });
    }

    public void checkOnline() {
        if (checking || busy || loggingOut) return;
        final Settings s = settings;
        final String ua = s.userAgent();
        checking = true;
        notifyListeners();

        executor.execute(() -> {
            AuthService service = new AuthService(s.portalBase(), s.wlanAcName, s.wlanUserIp());
            OnlineStatus status;
            String text;
            String duration = null;
            try {
                status = service.checkOnline(ua);
                text = status.message;
                if (status == OnlineStatus.ONLINE) {
                    // 在线时顺带取一次时长，用于状态页秒表；取不到不影响在线判定。
                    duration = service.fetchOnlineDuration(ua);
                }
            } catch (AuthCancelledException e) {
                status = OnlineStatus.UNKNOWN;
                text = "认证已停止";
            } catch (Throwable t) {
                status = OnlineStatus.UNKNOWN;
                text = PortalException.userFacingMessage(t);
            }
            final OnlineStatus finalStatus = status;
            final String finalText = text;
            final String finalDuration = status == OnlineStatus.ONLINE ? duration : null;
            main.post(() -> {
                checking = false;
                onlineStatus = finalStatus;
                onlineDuration = finalDuration;
                durationSeq++;
                success = finalStatus == OnlineStatus.ONLINE;
                message = finalText;
                notifyListeners();
            });
        });
    }

    /** 主动注销当前在线设备。下线成功后本机立即断网，需要重新认证。 */
    public void logout() {
        if (busy || checking || loggingOut) return;
        final Settings s = settings;
        final String ua = s.userAgent();
        loggingOut = true;
        message = null;
        success = false;
        notifyListeners();

        final String deviceLabel = s.profile().label;
        executor.execute(() -> {
            AuthService service = new AuthService(s.portalBase(), s.wlanAcName, s.wlanUserIp());
            boolean ok = false;
            String text;
            try {
                ok = service.logout(ua);
                text = ok ? "已下线，本机已断开校园网认证会话" : "下线失败：门户未确认，请稍后重试";
            } catch (AuthCancelledException e) {
                text = "下线已取消";
            } catch (Throwable t) {
                text = PortalException.userFacingMessage(t);
            }
            final boolean finalOk = ok;
            final String finalText = text;
            LogEntry entry = new LogEntry(System.currentTimeMillis(), deviceLabel, finalOk, finalText);
            store.appendLog(entry);
            main.post(() -> {
                loggingOut = false;
                logs.add(0, entry);
                while (logs.size() > 50) logs.remove(logs.size() - 1);
                if (finalOk) {
                    onlineStatus = OnlineStatus.OFFLINE;
                    onlineDuration = null;
                    durationSeq++;
                }
                success = finalOk;
                message = finalText;
                notifyListeners();
            });
        });
    }

    /** 中断正在进行的认证。 */
    public void cancel() {
        if (!busy) return;
        AuthService service = active;
        if (service != null) service.cancel();
        cancelling = true;
        notifyListeners();
    }

    public void clearLogs() {
        executor.execute(() -> {
            store.clearLog();
            main.post(() -> {
                logs.clear();
                notifyListeners();
            });
        });
    }
}
