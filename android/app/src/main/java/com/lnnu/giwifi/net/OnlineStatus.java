package com.lnnu.giwifi.net;

/** 当前设备的门户在线状态。 */
public enum OnlineStatus {
    ONLINE("当前设备已在线"),
    OFFLINE("当前设备未认证（离线）"),
    UNKNOWN("状态未知（可能不在校园网）");

    public final String message;

    OnlineStatus(String message) {
        this.message = message;
    }
}
