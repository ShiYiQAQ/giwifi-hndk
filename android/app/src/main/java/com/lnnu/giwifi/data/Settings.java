package com.lnnu.giwifi.data;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * 本机保存的登录、网络与外观设置。
 *
 * <p>读取时任何缺失或类型不符都回落默认值，不允许把存储异常抛到界面。
 */
public final class Settings {

    /**
     * 河南地矿职业学院门户（校本部）。不带 wlanuserip：由门户按请求来源 IP 识别，
     * 否则手机连校园网时会拿电脑的 IP 去认证，导致“服务器提示成功但未检测到在线”。
     */
    public static final String DEFAULT_SERVER =
            "http://172.19.1.11/gportal/web/login?wlanacname=GiWiFi_HNDK";
    public static final String DEFAULT_WLAN_AC = "GiWiFi_HNDK";

    /** 旧版本全平台默认 "pc"；安卓端按设备形态自动选手机或平板。 */
    public static final String LEGACY_PROFILE_ID = "pc";
    public static final String DEFAULT_PROFILE_ID = "android_phone";

    /** 仅供升级迁移识别，不再作为默认值。 */
    private static final String LEGACY_SERVER = "http://100.100.9.2";
    private static final String LEGACY_WLAN_AC = "GiWiFi_lnsfHG";
    private static final String LEGACY_DEFAULT_SERVER =
            "http://172.19.1.11/gportal/web/login?wlanacname=GiWiFi_HNDK&wlanuserip=172.17.32.239";

    public static final String THEME_SYSTEM = "system";
    public static final String THEME_LIGHT = "light";
    public static final String THEME_DARK = "dark";

    public String username = "";
    public String password = "";
    public String serverUrl = DEFAULT_SERVER;
    public String wlanAcName = DEFAULT_WLAN_AC;
    public String profileId = DEFAULT_PROFILE_ID;
    public String customUa = "";
    public boolean remember = true;
    public String themeMode = THEME_SYSTEM;
    public String accent = "blue";
    public boolean pureBlack = false;

    /**
     * 门户地址可能被粘成完整登录页 URL（带 /gportal/web/login 路径与查询参数）。
     * 会话层只需要协议 + 主机 + 端口，这里统一抽取，任何多余路径都会被忽略。
     */
    public String portalBase() {
        String raw = serverUrl == null ? "" : serverUrl.trim();
        if (raw.isEmpty()) raw = DEFAULT_SERVER;
        try {
            android.net.Uri uri = android.net.Uri.parse(raw);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (host == null || host.isEmpty()) return stripTrailingSlash(raw);
            if (scheme == null || scheme.isEmpty()) scheme = "http";
            int port = uri.getPort();
            return scheme + "://" + host + (port > 0 ? ":" + port : "");
        } catch (Exception e) {
            return stripTrailingSlash(raw);
        }
    }

    /** URL 里携带的 wlanuserip；没有则返回空串，由门户按客户端真实 IP 处理。 */
    public String wlanUserIp() {
        String raw = serverUrl == null ? "" : serverUrl.trim();
        try {
            String value = android.net.Uri.parse(raw).getQueryParameter("wlanuserip");
            return value == null ? "" : value.trim();
        } catch (Exception e) {
            return "";
        }
    }

    /** 界面展示用的本机上网 IP：优先 URL 显式指定，否则自动探测当前 Wi-Fi 地址。 */
    public String displayUserIp() {
        String explicit = wlanUserIp();
        return explicit.isEmpty() ? LocalIp.detect() : explicit;
    }

    private static String stripTrailingSlash(String value) {
        String out = value;
        while (out.endsWith("/")) out = out.substring(0, out.length() - 1);
        return out;
    }

    public DeviceProfile profile() {
        if ("custom".equals(profileId)) {
            return new DeviceProfile("custom", "自定义", customUa == null ? "" : customUa.trim());
        }
        return DeviceProfile.byId(profileId);
    }

    public String userAgent() {
        return profile().userAgent;
    }

    public Settings copy() {
        Settings s = new Settings();
        s.username = username;
        s.password = password;
        s.serverUrl = serverUrl;
        s.wlanAcName = wlanAcName;
        s.profileId = profileId;
        s.customUa = customUa;
        s.remember = remember;
        s.themeMode = themeMode;
        s.accent = accent;
        s.pureBlack = pureBlack;
        return s;
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("username", username);
            o.put("password", password);
            o.put("server_url", serverUrl);
            o.put("wlan_ac_name", wlanAcName);
            o.put("profile_id", profileId);
            o.put("custom_ua", customUa);
            o.put("remember", remember);
            o.put("theme_mode", themeMode);
            o.put("accent", accent);
            o.put("pure_black", pureBlack);
        } catch (JSONException ignored) {
            // 键值均为字符串/布尔，不会失败
        }
        return o;
    }

    public static Settings fromJson(JSONObject o) {
        Settings s = new Settings();
        if (o == null) return s;
        s.username = str(o, "username", "");
        s.password = str(o, "password", "");
        s.serverUrl = str(o, "server_url", DEFAULT_SERVER);
        s.wlanAcName = str(o, "wlan_ac_name", DEFAULT_WLAN_AC);
        s.profileId = str(o, "profile_id", DEFAULT_PROFILE_ID);
        if (s.profileId.trim().isEmpty()) s.profileId = DEFAULT_PROFILE_ID;
        s.customUa = str(o, "custom_ua", "");
        s.remember = o.optBoolean("remember", true);
        String theme = str(o, "theme_mode", THEME_SYSTEM);
        if (!THEME_LIGHT.equals(theme) && !THEME_DARK.equals(theme)) theme = THEME_SYSTEM;
        s.themeMode = theme;
        s.accent = str(o, "accent", "blue");
        s.pureBlack = o.optBoolean("pure_black", false);
        // 旧版本默认指向另一所学校，升级时把“未改动过的默认值”迁移到当前学校，
        // 用户自己填的地址保持原样。
        if (s.serverUrl.isEmpty() || LEGACY_SERVER.equals(s.serverUrl.trim())
                || LEGACY_DEFAULT_SERVER.equals(s.serverUrl.trim())) {
            s.serverUrl = DEFAULT_SERVER;
        }
        if (s.wlanAcName.isEmpty() || LEGACY_WLAN_AC.equals(s.wlanAcName.trim())) {
            s.wlanAcName = DEFAULT_WLAN_AC;
        }
        return s;
    }

    private static String str(JSONObject o, String key, String fallback) {
        Object v = o.opt(key);
        return v instanceof String ? (String) v : fallback;
    }
}
