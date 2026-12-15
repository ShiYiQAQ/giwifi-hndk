package com.lnnu.giwifi.data;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Enumeration;

/**
 * 本机当前局域网 IPv4 地址探测（仅用于界面展示“本机上网 IP”）。
 *
 * <p>认证时不再依赖这个地址：wlanuserip 留空时由门户按请求来源 IP 识别，
 * 这样手机、平板、电脑各自连校园网都能拿到自己的地址。
 */
public final class LocalIp {

    private LocalIp() {
    }

    /** 返回当前 Wi-Fi / 局域网的 IPv4；探测不到返回空串。 */
    public static String detect() {
        String fallback = "";
        try {
            Enumeration<NetworkInterface> nis = NetworkInterface.getNetworkInterfaces();
            while (nis != null && nis.hasMoreElements()) {
                NetworkInterface ni = nis.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                String name = ni.getName() == null ? "" : ni.getName();
                boolean preferred = name.startsWith("wlan") || name.startsWith("eth")
                        || name.startsWith("en");
                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress a = addrs.nextElement();
                    if (!(a instanceof Inet4Address) || a.isLoopbackAddress()) continue;
                    String ip = a.getHostAddress();
                    if (ip == null || ip.isEmpty()) continue;
                    if (preferred && a.isSiteLocalAddress()) return ip;
                    if (fallback.isEmpty() && a.isSiteLocalAddress()) fallback = ip;
                }
            }
        } catch (Exception ignored) {
            // 权限或系统限制导致探测失败时退回空串，界面隐藏该行
        }
        return fallback;
    }
}
