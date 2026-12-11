package com.lnnu.giwifi.net;

/** 一次认证尝试的结局。五个分支互斥，由 {@link #kind()} 区分。 */
public abstract class LoginOutcome {

    public enum Kind { SUCCESS, REBIND, REDIRECT, ALREADY_ONLINE, FAILED }

    public abstract Kind kind();

    public abstract String message();

    public boolean success() {
        return kind() == Kind.SUCCESS;
    }

    /** 在线时长（HH:MM:SS），仅成功结局可能有值。 */
    public String onlineDuration() {
        return null;
    }

    /** 门户确认上线且 logout 页复核通过。 */
    public static final class Success extends LoginOutcome {
        private final String duration;

        public Success(String duration) {
            this.duration = duration;
        }

        @Override
        public Kind kind() {
            return Kind.SUCCESS;
        }

        @Override
        public String message() {
            return duration == null
                    ? "认证成功"
                    : "认证成功，当前在线时长 " + duration;
        }

        @Override
        public String onlineDuration() {
            return duration;
        }
    }

    /** 服务器要求确认“更换绑定设备”（resultCode=124）。 */
    public static final class RebindRequired extends LoginOutcome {
        public final String info;
        public final String url;

        public RebindRequired(String info, String url) {
            this.info = info;
            this.url = url == null ? "" : url;
        }

        @Override
        public Kind kind() {
            return Kind.REBIND;
        }

        @Override
        public String message() {
            return info;
        }
    }

    /** 服务器要求跳转（resultCode=40）。 */
    public static final class RedirectRequired extends LoginOutcome {
        public final String url;
        private final String message;

        public RedirectRequired(String url, String message) {
            this.url = url == null ? "" : url;
            this.message = message;
        }

        @Override
        public Kind kind() {
            return Kind.REDIRECT;
        }

        @Override
        public String message() {
            return message;
        }
    }

    /** 当前设备已在线，账号密码尚未验证。 */
    public static final class AlreadyOnline extends LoginOutcome {
        @Override
        public Kind kind() {
            return Kind.ALREADY_ONLINE;
        }

        @Override
        public String message() {
            return "当前设备已在线";
        }
    }

    /** 认证失败、被取消，或门户返回了错误码。 */
    public static final class Failed extends LoginOutcome {
        private final String message;
        public final String resultCode;

        public Failed(String message, String resultCode) {
            this.message = message;
            this.resultCode = resultCode;
        }

        @Override
        public Kind kind() {
            return Kind.FAILED;
        }

        @Override
        public String message() {
            return message;
        }
    }
}
