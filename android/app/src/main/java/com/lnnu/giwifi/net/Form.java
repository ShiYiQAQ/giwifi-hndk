package com.lnnu.giwifi.net;

import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * 与门户页登录表单一致的字段顺序与百分号编码。
 *
 * <p>编码规则对齐浏览器 / Python {@code quote(s, safe='')}：仅保留
 * {@code A-Za-z0-9-._~}，其余按 UTF-8 字节百分号编码。
 */
public final class Form {

    /** 门户 aes.js 提交时按此顺序拼接 key=value&...。 */
    public static final String[] FIELD_ORDER = {
            "sign",
            "sta_vlan",
            "sta_port",
            "sta_ip",
            "nas_ip",
            "nas_name",
            "last_url",
            "request_ip",
            "device_mode",
            "device_type",
            "device_os_type",
            "is_mobile",
            "iv",
            "login_type",
            "account_type",
            "user_account",
            "user_password",
    };

    private static final char[] HEX = "0123456789ABCDEF".toCharArray();

    private Form() {
    }

    public static String encodeComponent(String value) {
        if (value == null) value = "";
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        StringBuilder sb = new StringBuilder(bytes.length + 16);
        for (byte b : bytes) {
            int c = b & 0xff;
            boolean unreserved = (c >= 'a' && c <= 'z')
                    || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9')
                    || c == '-' || c == '_' || c == '.' || c == '~';
            if (unreserved) {
                sb.append((char) c);
            } else {
                sb.append('%').append(HEX[c >> 4]).append(HEX[c & 0x0f]);
            }
        }
        return sb.toString();
    }

    public static String build(Map<String, String> fields) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < FIELD_ORDER.length; i++) {
            String key = FIELD_ORDER[i];
            if (i > 0) sb.append('&');
            String value = fields.get(key);
            sb.append(encodeComponent(key)).append('=').append(encodeComponent(value));
        }
        return sb.toString();
    }
}
