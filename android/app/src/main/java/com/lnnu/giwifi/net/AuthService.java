package com.lnnu.giwifi.net;

/**
 * GiWiFi gportal 认证流程。
 *
 * <p>完整流程（与门户页 JS 一致）：
 * <ol>
 *   <li>以指定 UA 请求登录页，服务器据此渲染 device_type 等隐藏字段；</li>
 *   <li>组装表单 → AES-128-CBC + ZeroPadding 加密；</li>
 *   <li>POST /gportal/Web/loginAction：
 *     <ul>
 *       <li>status=1：认证成功，进一步查询在线时长；</li>
 *       <li>resultCode=124：服务器要求确认“更换绑定设备”，
 *           POST resultData 提交换绑 → 等待 6 秒冷却 → 自动再次认证；</li>
 *       <li>resultCode=40：跟随服务器要求跳转后重试；</li>
 *       <li>其余错误码直接返回服务器提示。</li>
 *     </ul>
 *   </li>
 * </ol>
 *
 * <p>HTTP 细节由 {@link PortalClient} 负责，本类只保留重试与换绑等流程编排。
 */
public final class AuthService {

    /** 需要用户确认时回调（在认证线程上调用，实现方需阻塞到用户回答）。 */
    public interface ConfirmHandler {
        /** 返回 true 表示用户确认换绑。 */
        boolean confirmRebind(String info);

        /** 返回 true 表示用户确认下线并切换设备。 */
        boolean confirmSwitch();
    }

    public interface StageListener {
        void onStage(LoginStage stage);
    }

    public static final String DEFAULT_BASE_URL = "http://172.19.1.11";
    public static final String DEFAULT_WLAN_AC_NAME = "GiWiFi_HNDK";
    public static final String DEFAULT_WLAN_USER_IP = "172.17.32.239";

    private final String baseUrl;
    private final String wlanAcName;
    private final String wlanUserIp;
    private final int timeoutMs;

    /** 提交换绑后、再次认证前的冷却时间（门户页大约 6 秒后允许再次点击）。 */
    private final int rebindCooldownMs;

    /** 门户登录接口自身的频率限制冷却（提示“请5秒后再试”，含注销后立即登录）。 */
    private final int portalCooldownMs;

    /** status=1 后轮询 logout 页确认上线的时间间隔。 */
    private final int verifyIntervalMs;

    private CancelToken token = new CancelToken();
    private PortalClient portal;

    public AuthService(String baseUrl, String wlanAcName) {
        this(baseUrl, wlanAcName, "", 10_000, 6_000, 6_000, 2_000);
    }

    public AuthService(String baseUrl, String wlanAcName, String wlanUserIp) {
        this(baseUrl, wlanAcName, wlanUserIp, 10_000, 6_000, 6_000, 2_000);
    }

    public AuthService(String baseUrl, String wlanAcName, String wlanUserIp, int timeoutMs,
                       int rebindCooldownMs, int portalCooldownMs, int verifyIntervalMs) {
        this.baseUrl = baseUrl;
        this.wlanAcName = wlanAcName;
        this.wlanUserIp = wlanUserIp == null ? "" : wlanUserIp.trim();
        this.timeoutMs = timeoutMs;
        this.rebindCooldownMs = rebindCooldownMs;
        this.portalCooldownMs = portalCooldownMs;
        this.verifyIntervalMs = verifyIntervalMs;
    }

    public boolean isCancelled() {
        return token.isCancelled();
    }

    /** 中断当前认证流程。断开 socket 后阻塞的读会立即返回。 */
    public void cancel() {
        token.cancel();
        if (portal != null) portal.close();
        portal = null;
    }

    private PortalClient session() {
        if (portal == null) {
            portal = new PortalClient(baseUrl, wlanAcName, wlanUserIp, timeoutMs,
                    verifyIntervalMs, token);
        }
        return portal;
    }

    /** 每次认证都开新会话（清空旧 Cookie）；已取消的实例可再次认证。 */
    private void resetSession() {
        if (token.isCancelled()) token = new CancelToken();
        if (portal != null) portal.close();
        portal = new PortalClient(baseUrl, wlanAcName, wlanUserIp, timeoutMs,
                verifyIntervalMs, token);
    }

    // ================= 一键认证（含换绑 + 冷却 + 二次认证） =================

    public LoginOutcome login(String username, String password, String userAgent,
                              String accountType, ConfirmHandler confirm,
                              StageListener listener)
            throws PortalException, AuthCancelledException {
        resetSession();
        PortalClient client = session();

        boolean rebindDone = false;
        for (int round = 1; round <= 6; round++) {
            token.throwIfCancelled();
            report(listener, LoginStage.SUBMITTING);

            LoginOutcome result = client.submitCredentials(username, password, userAgent, accountType);

            switch (result.kind()) {
                case ALREADY_ONLINE: {
                    // 已在线并不能证明账号密码正确。询问用户是否下线切换；
                    // 取消或注销失败时都按“未完成认证”返回，绝不显示认证成功。
                    boolean confirmed = confirm != null && confirm.confirmSwitch();
                    if (!confirmed) {
                        return new LoginOutcome.Failed(
                                "当前设备已在线，已取消切换（未验证账号密码）", null);
                    }
                    report(listener, LoginStage.PREPARING);
                    if (!client.logout(userAgent)) {
                        return new LoginOutcome.Failed(
                                "注销失败，无法切换设备；请先在网页端手动下线后重试", null);
                    }
                    report(listener, LoginStage.COOLING_DOWN);
                    client.sleep(portalCooldownMs);
                    continue;
                }
                case SUCCESS: {
                    // 只有 loginAction 返回 status=1 才算成功，且成功后还要复核设备是否真实上线，
                    // 避免“密码错误也显示成功”的假成功。门户在 status=1 后是异步放行，
                    // 需轮询 logout 页直到 si 出现。
                    report(listener, LoginStage.VERIFYING);
                    if (client.verifyOnline(userAgent) != OnlineStatus.ONLINE) {
                        return new LoginOutcome.Failed(
                                "服务器提示成功，但设备未检测到在线，请核对账号密码后重试", null);
                    }
                    String duration = client.fetchOnlineDuration(userAgent);
                    return new LoginOutcome.Success(duration);
                }
                case REBIND: {
                    String info = result.message();
                    if (rebindDone) {
                        // 已换绑一次但服务器仍要求确认，可能是绑定尚未生效，
                        // 不再重复消耗“更换设备次数”，等待后直接重试登录。
                        report(listener, LoginStage.COOLING_DOWN);
                        client.sleep(8000);
                        continue;
                    }
                    report(listener, LoginStage.REBINDING);
                    boolean confirmed = confirm != null && confirm.confirmRebind(info);
                    if (!confirmed) {
                        return new LoginOutcome.Failed("已取消换绑，认证未完成", null);
                    }
                    report(listener, LoginStage.SUBMITTING);
                    client.confirmRebind(((LoginOutcome.RebindRequired) result).url, userAgent);
                    rebindDone = true;
                    report(listener, LoginStage.COOLING_DOWN);
                    client.sleep(rebindCooldownMs);
                    continue;
                }
                case REDIRECT: {
                    String url = ((LoginOutcome.RedirectRequired) result).url;
                    if (!url.isEmpty()) {
                        report(listener, LoginStage.PREPARING);
                        try {
                            client.getText(client.abs(url), userAgent);
                        } catch (PortalException ignored) {
                            // 跳转失败不影响重试
                        }
                        continue;
                    }
                    return result;
                }
                default: {
                    String message = result.message();
                    if (message != null
                            && (message.contains("频繁") || message.contains("稍后"))) {
                        report(listener, LoginStage.COOLING_DOWN);
                        client.sleep(portalCooldownMs);
                        continue;
                    }
                    return result;
                }
            }
        }

        return new LoginOutcome.Failed("多次尝试仍未成功，请稍后重试", null);
    }

    /**
     * 当前设备在线状态。
     * 登录页在 PC 端无论在线与否都渲染表单，不能作为依据；以 logout 页是否下发 si 为准确信号。
     */
    public OnlineStatus checkOnline(String userAgent) throws AuthCancelledException {
        return session().checkOnline(userAgent);
    }

    /** 当前设备在线时长（HH:MM:SS）；离线或解析失败返回 null。 */
    public String fetchOnlineDuration(String userAgent) throws AuthCancelledException {
        return session().fetchOnlineDuration(userAgent);
    }

    /** 注销当前在线设备；返回 true 表示门户确认下线（status=1）。 */
    public boolean logout(String userAgent) throws AuthCancelledException {
        return session().logout(userAgent);
    }

    private static void report(StageListener listener, LoginStage stage) {
        if (listener == null) return;
        try {
            listener.onStage(stage);
        } catch (Exception ignored) {
            // 界面回调异常不影响认证主流程
        }
    }
}
