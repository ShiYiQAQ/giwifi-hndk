package com.lnnu.giwifi.data;

import org.json.JSONException;
import org.json.JSONObject;

/** 一条认证记录。 */
public final class LogEntry {

    public final long time;
    public final String device;
    public final boolean success;
    public final String message;

    public LogEntry(long time, String device, boolean success, String message) {
        this.time = time;
        this.device = device == null ? "" : device;
        this.success = success;
        this.message = message == null ? "" : message;
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("time", time);
            o.put("device", device);
            o.put("success", success);
            o.put("message", message);
        } catch (JSONException ignored) {
            // 基本类型写入不会失败
        }
        return o;
    }

    public static LogEntry fromJson(JSONObject o) {
        if (o == null) return null;
        Object msg = o.opt("message");
        if (!(msg instanceof String)) return null;
        return new LogEntry(o.optLong("time", 0L), o.optString("device", ""),
                o.optBoolean("success", false), (String) msg);
    }
}
