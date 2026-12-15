package com.lnnu.giwifi.data;

import java.util.ArrayList;
import java.util.List;

/**
 * 认证设备类型预设。
 *
 * <p>GiWiFi 门户在渲染登录页时会根据请求的 User-Agent 决定
 * device_type / device_os_type / is_mobile 等隐藏字段，认证成功后服务器把该设备
 * 计入对应终端槽位（手机 / 平板 / 电脑）。
 */
public final class DeviceProfile {

    public final String id;
    public final String label;
    public final String userAgent;

    public DeviceProfile(String id, String label, String userAgent) {
        this.id = id;
        this.label = label;
        this.userAgent = userAgent;
    }

    private static final String UA_PC = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
            + "AppleWebKit/537.36 (KHTML, like Gecko) "
            + "Chrome/126.0.0.0 Safari/537.36";

    private static final String UA_ANDROID = "Mozilla/5.0 (Linux; Android 14; 24031PN0DC) "
            + "AppleWebKit/537.36 (KHTML, like Gecko) "
            + "Chrome/126.0.0.0 Mobile Safari/537.36";

    private static final String UA_ANDROID_PAD = "Mozilla/5.0 (Linux; Android 14; SM-X710) "
            + "AppleWebKit/537.36 (KHTML, like Gecko) "
            + "Chrome/126.0.0.0 Safari/537.36";

    private static final String UA_IPHONE = "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) "
            + "AppleWebKit/605.1.15 (KHTML, like Gecko) "
            + "Version/17.5 Mobile/15E148 Safari/604.1";

    private static final String UA_IPAD = "Mozilla/5.0 (iPad; CPU OS 17_5 like Mac OS X) "
            + "AppleWebKit/605.1.15 (KHTML, like Gecko) "
            + "Version/17.5 Mobile/15E148 Safari/604.1";

    public static final List<DeviceProfile> PRESETS;

    static {
        List<DeviceProfile> list = new ArrayList<>();
        list.add(new DeviceProfile("pc", "电脑", UA_PC));
        list.add(new DeviceProfile("android_phone", "安卓手机", UA_ANDROID));
        list.add(new DeviceProfile("android_pad", "安卓平板", UA_ANDROID_PAD));
        list.add(new DeviceProfile("iphone", "iPhone", UA_IPHONE));
        list.add(new DeviceProfile("ipad", "iPad", UA_IPAD));
        list.add(new DeviceProfile("custom", "自定义", ""));
        PRESETS = java.util.Collections.unmodifiableList(list);
    }

    public static DeviceProfile byId(String id) {
        for (DeviceProfile p : PRESETS) {
            if (p.id.equals(id)) return p;
        }
        return PRESETS.get(0);
    }
}
