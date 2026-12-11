package com.lnnu.giwifi.net;

/** 用户主动停止了正在进行的认证请求。 */
public class AuthCancelledException extends Exception {

    public AuthCancelledException() {
        super("认证已停止");
    }
}
