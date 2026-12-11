package com.lnnu.giwifi.net;

/** 门户请求的可识别失败；界面只展示 {@link #getMessage()}。 */
public abstract class PortalException extends Exception {

    PortalException(String message) {
        super(message);
    }

    /** 连不上认证服务器（未连接校园网、服务器不可达）。 */
    public static final class Unreachable extends PortalException {
        public Unreachable() {
            super("无法连接认证服务器，请确认已连接校园网 WiFi");
        }
    }

    public static final class Timeout extends PortalException {
        public Timeout() {
            super("连接认证服务器超时，请稍后重试");
        }
    }

    /** 页面结构与预期不符：缺 iv/sign、重定向循环等。 */
    public static final class ProtocolChanged extends PortalException {
        public ProtocolChanged(String detail) {
            super("门户页面结构可能已变化：" + detail);
        }
    }

    public static final class HttpStatus extends PortalException {
        public HttpStatus(int code) {
            super("认证服务器返回 HTTP " + code);
        }
    }

    /** 把任意异常收敛成一句用户能看懂的话。 */
    public static String userFacingMessage(Throwable error) {
        if (error instanceof PortalException) return error.getMessage();
        if (error instanceof AuthCancelledException) return "认证已停止";
        return "请求异常：" + error;
    }
}
