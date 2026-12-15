package com.lnnu.giwifi.data;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 设置与操作记录的 JSON 仓储。
 *
 * <p>写操作串行执行（synchronized），并采用「临时文件 + rename」保证原子性；
 * 文件损坏或权限不足时回落默认值，不把异常抛给界面。
 */
public final class SettingsStore {

    private static final String LOG_KEY = "log";
    private static final int MAX_LOG_ENTRIES = 50;

    private final Object lock = new Object();
    private final Context context;
    private final File file;
    private JSONObject cache;

    public SettingsStore(Context context) {
        Context app = context.getApplicationContext();
        this.context = app == null ? context : app;
        File dir = new File(context.getFilesDir(), "giwifi");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        this.file = new File(dir, "settings.json");
    }

    public Settings load() {
        JSONObject raw = readAllLocked();
        Settings s = Settings.fromJson(raw);
        String stored = raw.optString("profile_id", "").trim();
        // 旧版本全平台默认 "pc"：安卓端按当前设备自动识别为手机 / 平板。
        if (stored.isEmpty() || Settings.LEGACY_PROFILE_ID.equals(stored)) {
            boolean tablet = context.getResources().getConfiguration().smallestScreenWidthDp >= 600;
            s.profileId = tablet ? "android_pad" : "android_phone";
        }
        return s;
    }

    public void save(Settings settings) {
        synchronized (lock) {
            JSONObject data = readAllLocked();
            try {
                if (settings.remember) {
                    data.put("username", settings.username);
                    data.put("password", settings.password);
                } else {
                    data.remove("username");
                    data.remove("password");
                }
                data.put("server_url", settings.serverUrl);
                data.put("wlan_ac_name", settings.wlanAcName);
                data.put("profile_id", settings.profileId);
                data.put("custom_ua", settings.customUa);
                data.put("remember", settings.remember);
                data.put("theme_mode", settings.themeMode);
                data.put("accent", settings.accent);
                data.put("pure_black", settings.pureBlack);
            } catch (Exception ignored) {
                // 基本类型写入不会失败
            }
            writeNowLocked(data);
        }
    }

    public List<LogEntry> loadLog() {
        synchronized (lock) {
            return parseLog(readAllLocked().opt(LOG_KEY));
        }
    }

    public void appendLog(LogEntry entry) {
        synchronized (lock) {
            JSONObject data = readAllLocked();
            List<LogEntry> list = parseLog(data.opt(LOG_KEY));
            list.add(0, entry);
            JSONArray array = new JSONArray();
            for (int i = 0; i < Math.min(list.size(), MAX_LOG_ENTRIES); i++) {
                array.put(list.get(i).toJson());
            }
            try {
                data.put(LOG_KEY, array);
            } catch (Exception ignored) {
                // 同上
            }
            writeNowLocked(data);
        }
    }

    public void clearLog() {
        synchronized (lock) {
            JSONObject data = readAllLocked();
            data.remove(LOG_KEY);
            writeNowLocked(data);
        }
    }

    private List<LogEntry> parseLog(Object raw) {
        List<LogEntry> entries = new ArrayList<>();
        if (!(raw instanceof JSONArray)) return entries;
        JSONArray array = (JSONArray) raw;
        for (int i = 0; i < array.length(); i++) {
            JSONObject o = array.optJSONObject(i);
            LogEntry entry = LogEntry.fromJson(o);
            if (entry != null) entries.add(entry);
        }
        return entries;
    }

    private JSONObject readAllLocked() {
        if (cache != null) return cache;
        JSONObject parsed = null;
        if (file.exists()) {
            try (FileInputStream in = new FileInputStream(file)) {
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                byte[] chunk = new byte[4096];
                int read;
                while ((read = in.read(chunk)) != -1) buffer.write(chunk, 0, read);
                parsed = new JSONObject(new String(buffer.toByteArray(), StandardCharsets.UTF_8));
            } catch (Exception ignored) {
                // 文件损坏：本次按空配置处理，不写入缓存，下次重新尝试
            }
        }
        if (parsed != null) cache = parsed;
        return parsed == null ? new JSONObject() : parsed;
    }

    private void writeNowLocked(JSONObject data) {
        File temp = new File(file.getParentFile(), "settings.json.tmp");
        try (FileOutputStream out = new FileOutputStream(temp)) {
            out.write(data.toString().getBytes(StandardCharsets.UTF_8));
            out.flush();
            out.getFD().sync();
        } catch (IOException e) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            return;
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
        if (temp.renameTo(file)) {
            cache = data;
        } else {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
        }
    }
}
