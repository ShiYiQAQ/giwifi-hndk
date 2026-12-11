package com.lnnu.giwifi.net;

/**
 * 认证流程的进度阶段。只表达“流程走到哪一步”，成败由 {@link LoginOutcome} 表达，
 * 界面不再靠文案字符串推断该显示进度还是结果。
 */
public enum LoginStage {
    /** 空闲：没有进行中的认证。 */
    IDLE,
    /** 准备中：注销在线设备、跟随门户跳转。 */
    PREPARING,
    /** 正在提交账号密码。 */
    SUBMITTING,
    /** 换绑：等待用户确认或正在提交确认。 */
    REBINDING,
    /** 冷却：门户频率限制、换绑冷却、等待重试。 */
    COOLING_DOWN,
    /** 服务器返回成功，正在复核设备是否真的上线。 */
    VERIFYING,
    /** 本次认证流程已结束。 */
    DONE;

    public String progressText() {
        switch (this) {
            case PREPARING:
                return "正在准备认证…";
            case SUBMITTING:
                return "正在提交认证…";
            case REBINDING:
                return "正在处理换绑…";
            case COOLING_DOWN:
                return "门户冷却中，稍后自动重试…";
            case VERIFYING:
                return "正在确认设备上线…";
            default:
                return null;
        }
    }
}
