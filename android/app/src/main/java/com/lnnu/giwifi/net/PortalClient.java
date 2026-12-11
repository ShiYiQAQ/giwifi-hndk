package com.lnnu.giwifi.net;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.CookieHandler;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * GiWiFi gportal 的 HTTP 会话层。
 *
 * <p>负责 Cookie 会话、跟随重定向、取消与异常归一化；认证流程（重试、换绑冷却、
 * 用户确认回调）留在 {@link AuthService}。整个会话复用同一个 Cookie 容器，与浏览器行为一致。
 */
public final class PortalClient {

    public static final String LOGIN_PATH = "/gportal/web/login";
    public static final String LOGOUT_PATH = "/gportal/web/logout";
    public static final String LOGIN_ACTION_PATH = "/gportal/Web/loginAction";
    public static final String LOGOUT_ACTION_PATH = "/gportal/Web/logoutAction";

    private static final int MAX_REDIRECTS = 5;

    /** 门户会话 Cookie：Android 的 HttpURLConnection 通过默认 CookieHandler 读写。 */
    private static final CookieManager COOKIES = new CookieManager(null, CookiePolicy.ACCEPT_ALL);

    static {
        CookieHandler.setDefault(COOKIES);
    }

    private static final Pattern PASSWORD_INPUT =
            Pattern.compile("type\\s*=\\s*[\"']?password", Pattern.CASE_INSENSITIVE);
    private static final Pattern SI_INPUT =
            Pattern.compile("name\\s*=\\s*[\"']?si[\\s\"'>]", Pattern.CASE_INSENSITIVE);
    private static final Pattern INPUT_TAG =
            Pattern.compile("<input\\b[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern TIMESTAMP_ATTR =
            Pattern.compile("data-timestamp=[\"']?(\\d{10})");
    private static final Pattern START_ATTR =
            Pattern.compile("start\\s*=\\s*[\"']?(\\d{10})[\"']?");

    private final String baseUrl;
    private final String wlanAcName;
    private final String wlanUserIp;
    private final int timeoutMs;
    private final int verifyIntervalMs;
    private final CancelToken token;

    /** 正在进行的连接，取消时直接断开，让阻塞的读立即返回。 */
    private volatile HttpURLConnection active;

    public PortalClient(String baseUrl, String wlanAcName, String wlanUserIp,
                        int timeoutMs, int verifyIntervalMs, CancelToken token) {
        String base = baseUrl == null ? "" : baseUrl.trim();
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        this.baseUrl = base;
        this.wlanAcName = wlanAcName == null ? "" : wlanAcName;
        this.wlanUserIp = wlanUserIp == null ? "" : wlanUserIp.trim();
        this.timeoutMs = timeoutMs;
        this.verifyIntervalMs = verifyIntervalMs;
        this.token = token;
        this.token.onCancel(this::close);
        clearCookies();
    }

    /** 相对路径 / 绝对 URL 统一解析。 */
    public String abs(String pathOrUrl) {
        try {
            return new URL(new URL(baseUrl + "/"), pathOrUrl).toString();
        } catch (IOException e) {
            return baseUrl + pathOrUrl;
        }
    }

    public void close() {
        HttpURLConnection c = active;
        active = null;
        if (c != null) {
            try {
                c.disconnect();
            } catch (Exception ignored) {
                // 断开的连接不再可用，异常可以忽略
            }
        }
    }

    private static void clearCookies() {
        try {
            COOKIES.getCookieStore().removeAll();
        } catch (Exception ignored) {
            // CookieStore 实现差异，清空失败不影响后续请求
        }
    }

    // ================= 页面与动作 =================

    /**
     * 拉取登录页 HTML。
     *
     * <p>门户对移动端 UA 返回的首页不含登录表单（页面 JS 会跳转到
     * {@code ?is_mobile=1&pagetype=login&logintype=1} 才渲染表单），这里按浏览器最终行为
     * 依次尝试，只认带密码框的登录表单页；连接失败时再带通用 wlan 参数重试一次。
     */
    public String fetchLoginPage(String userAgent) throws PortalException, AuthCancelledException {
        String ac = Form.encodeComponent(wlanAcName.trim());
        // 校方给出的登录页地址带 wlanuserip，一并带上；为空时交给门户按真实 IP 处理。
        String ipPart = wlanUserIp.isEmpty() ? "" : "&wlanuserip=" + Form.encodeComponent(wlanUserIp);
        String[] urls = {
                baseUrl + LOGIN_PATH + "?wlanacname=" + ac + ipPart,
                baseUrl + LOGIN_PATH + "?wlanacname=" + ac + ipPart
                        + "&is_mobile=1&pagetype=login&logintype=1",
                baseUrl + LOGIN_PATH,
                baseUrl + LOGIN_PATH + "?is_mobile=1&pagetype=login&logintype=1",
                baseUrl + LOGIN_PATH + "?wlanuserip=10.0.0.1&wlanacname=GiWiFi",
        };
        PortalException lastError = null;
        String firstPage = null;
        for (String url : urls) {
            try {
                String html = getText(url, userAgent);
                if (firstPage == null) firstPage = html;
                if (hasPasswordInput(html)) return html;
            } catch (AuthCancelledException e) {
                throw e;
            } catch (PortalException e) {
                lastError = e;
            }
        }
        if (firstPage != null) return firstPage;
        if (lastError != null) throw lastError;
        throw new PortalException.Unreachable();
    }

    /** 单次“拉登录页 → 加密 → 提交”并解析服务器返回。 */
    public LoginOutcome submitCredentials(String username, String password,
                                          String userAgent, String accountType)
            throws PortalException, AuthCancelledException {
        String html = fetchLoginPage(userAgent);

        if (!hasPasswordInput(html)) {
            // 移动端在线首页无表单，且页面 JS 模板里带“logout/online_duration”等字样，
            // 不能用文本提示判断在线，只能以 logout 页的 si 为准。
            if (hasActiveSession(userAgent)) {
                // 已在线不代表账号密码验证通过：绝不能当作“认证成功”返回。
                return new LoginOutcome.AlreadyOnline();
            }
            return new LoginOutcome.Failed("响应不是登录页（可能已在线，或未连接校园网）", null);
        }

        // PC 端设备已在线时登录页仍渲染表单，不能仅凭表单判断状态；
        // 实测在线时门户对任意密码都直接返回 status=1（旧会话），
        // 只有 logout 页是否下发 si 才是可靠的在线信号。
        if (hasActiveSession(userAgent)) {
            return new LoginOutcome.AlreadyOnline();
        }

        Map<String, String> hidden = parseHiddenInputs(html);
        String iv = hidden.containsKey("iv") ? hidden.get("iv") : "";
        String sign = hidden.containsKey("sign") ? hidden.get("sign") : "";
        if (iv == null || iv.isEmpty()) {
            return new LoginOutcome.Failed("登录页缺少 iv 参数，门户页面结构可能已变化", null);
        }
        if (sign == null || sign.isEmpty()) {
            return new LoginOutcome.Failed("登录页缺少 sign 参数，门户页面结构可能已变化", null);
        }

        Map<String, String> fields = new HashMap<>();
        fields.put("sign", sign);
        fields.put("sta_vlan", value(hidden, "sta_vlan"));
        fields.put("sta_port", value(hidden, "sta_port"));
        fields.put("sta_ip", value(hidden, "sta_ip"));
        fields.put("nas_ip", value(hidden, "nas_ip"));
        fields.put("nas_name", value(hidden, "nas_name"));
        fields.put("last_url", value(hidden, "last_url"));
        fields.put("request_ip", value(hidden, "request_ip"));
        fields.put("device_mode", value(hidden, "device_mode"));
        fields.put("device_type", orDefault(value(hidden, "device_type"), "1"));
        fields.put("device_os_type", orDefault(value(hidden, "device_os_type"), "3"));
        fields.put("is_mobile", orDefault(value(hidden, "is_mobile"), "0"));
        fields.put("iv", iv);
        fields.put("login_type", orDefault(value(hidden, "login_type"), "1"));
        fields.put("account_type", accountType);
        fields.put("user_account", username);
        fields.put("user_password", password);

        String form = Form.build(fields);
        String data = Aes.encryptZeroPadCbc(form, Aes.KEY, iv);

        String body = postText(
                baseUrl + LOGIN_ACTION_PATH,
                userAgent,
                "data=" + Form.encodeComponent(data)
                        + "&iv=" + Form.encodeComponent(iv),
                "application/x-www-form-urlencoded; charset=UTF-8");
        return parseLoginResponse(body);
    }

    /** 解析 loginAction 的 JSON 响应。 */
    private LoginOutcome parseLoginResponse(String body) {
        org.json.JSONObject json;
        try {
            json = new org.json.JSONObject(body == null ? "" : body.trim());
        } catch (Exception e) {
            String preview = body == null ? "" : body;
            if (preview.length() > 120) preview = preview.substring(0, 120);
            return new LoginOutcome.Failed("服务器响应解析失败：" + preview, null);
        }

        int status = json.optInt("status", -1);
        String info = json.optString("info", "未知响应");

        if (status == 1) return new LoginOutcome.Success(null);
        if (status == 0) {
            org.json.JSONObject data = json.optJSONObject("data");
            if (data != null) {
                String code = data.optString("resultCode", "");
                String resultData = data.optString("resultData", "");
                switch (code) {
                    case "124":
                        return new LoginOutcome.RebindRequired(info, resultData);
                    case "40":
                        return new LoginOutcome.RedirectRequired(resultData, info);
                    case "114":
                        return new LoginOutcome.Failed(
                                "账号需要先设置密码，请到网页端操作：" + info, code);
                    case "152":
                        return new LoginOutcome.Failed(
                                "账号需要修改密码，请到网页端操作：" + info, code);
                    default:
                        return new LoginOutcome.Failed(info, code);
                }
            }
            return new LoginOutcome.Failed(info, null);
        }
        return new LoginOutcome.Failed("未知响应：" + json, null);
    }

    /** 提交换绑确认（与门户页一致的：POST 到 resultData，body 为空）。 */
    public void confirmRebind(String url, String userAgent)
            throws PortalException, AuthCancelledException {
        if (url == null || url.isEmpty()) throw new PortalException.ProtocolChanged("换绑地址为空");
        postText(abs(url), userAgent, "",
                "application/x-www-form-urlencoded; charset=UTF-8");
    }

    /**
     * 复核设备是否真实上线：请求 logout 页。
     * 实测：logout 页带 si 隐藏域即在线；带密码框即离线。
     */
    public OnlineStatus verifyOnline(String userAgent) throws AuthCancelledException {
        for (int i = 0; i < 6; i++) {
            try {
                String html = getText(baseUrl + LOGOUT_PATH, userAgent);
                if (hasPasswordInput(html)) return OnlineStatus.OFFLINE;
                if (hasSiInput(html)) return OnlineStatus.ONLINE;
            } catch (PortalException ignored) {
                // 单次失败继续轮询
            }
            if (i < 5) {
                try {
                    sleep(verifyIntervalMs);
                } catch (AuthCancelledException e) {
                    throw e;
                }
            }
        }
        return OnlineStatus.UNKNOWN;
    }

    /** 当前设备是否已有在线会话（门户只在下发 si 时表示在线）。 */
    public boolean hasActiveSession(String userAgent) throws AuthCancelledException {
        try {
            String html = getText(baseUrl + LOGOUT_PATH, userAgent);
            return hasSiInput(html);
        } catch (PortalException e) {
            return false;
        }
    }

    /** 认证成功后查询在线时长（HH:MM:SS）；离线或解析失败返回 null。 */
    public String fetchOnlineDuration(String userAgent) throws AuthCancelledException {
        try {
            String html = getText(baseUrl + LOGOUT_PATH, userAgent);
            if (hasPasswordInput(html)) return null;
            String raw = null;
            Matcher m = TIMESTAMP_ATTR.matcher(html);
            if (m.find()) {
                raw = m.group(1);
            } else {
                Matcher alt = START_ATTR.matcher(html);
                if (alt.find()) raw = alt.group(1);
            }
            if (raw == null) return null;
            long start = Long.parseLong(raw);
            long elapsed = System.currentTimeMillis() - start * 1000L;
            if (elapsed < 0) return null;
            long seconds = elapsed / 1000L;
            long h = seconds / 3600L;
            long min = (seconds % 3600L) / 60L;
            long sec = seconds % 60L;
            return String.format(java.util.Locale.US, "%02d:%02d:%02d", h, min, sec);
        } catch (PortalException | NumberFormatException e) {
            return null;
        }
    }

    /**
     * 当前设备在线状态。
     * 登录页在 PC 端无论在线与否都渲染表单，不能作为依据；以 logout 页是否下发 si 为准确信号。
     */
    public OnlineStatus checkOnline(String userAgent) throws AuthCancelledException {
        try {
            String html = getText(baseUrl + LOGOUT_PATH, userAgent);
            if (hasSiInput(html)) return OnlineStatus.ONLINE;
            if (hasPasswordInput(html)) return OnlineStatus.OFFLINE;
            return OnlineStatus.UNKNOWN;
        } catch (PortalException e) {
            return OnlineStatus.UNKNOWN;
        }
    }

    /**
     * 注销当前在线设备（取 logout 页的 si 后 POST logoutAction）。
     * 返回 true 表示门户确认“下线成功”（status=1）。
     */
    public boolean logout(String userAgent) throws AuthCancelledException {
        try {
            String html = getText(baseUrl + LOGOUT_PATH, userAgent);
            String si = value(parseHiddenInputs(html), "si");
            if (si.isEmpty()) return false;
            String body = postText(baseUrl + LOGOUT_ACTION_PATH, userAgent,
                    "si=" + Form.encodeComponent(si),
                    "application/x-www-form-urlencoded; charset=UTF-8");
            org.json.JSONObject json = new org.json.JSONObject(body == null ? "" : body.trim());
            return json.optInt("status", -1) == 1;
        } catch (PortalException | org.json.JSONException e) {
            return false;
        }
    }

    // ================= HTTP 基础（会话复用 + 跟随重定向） =================

    public String getText(String url, String userAgent)
            throws PortalException, AuthCancelledException {
        return execute(url, userAgent, "GET", null,
                "application/x-www-form-urlencoded; charset=UTF-8");
    }

    public String postText(String url, String userAgent, String body, String contentType)
            throws PortalException, AuthCancelledException {
        return execute(url, userAgent, "POST", body, contentType);
    }

    private String execute(String url, String userAgent, String method,
                           String body, String contentType)
            throws PortalException, AuthCancelledException {
        try {
            return executeRaw(url, userAgent, method, body, contentType);
        } catch (PortalException e) {
            throw e;
        } catch (AuthCancelledException e) {
            throw e;
        } catch (java.net.SocketTimeoutException e) {
            if (token.isCancelled()) throw new AuthCancelledException();
            throw new PortalException.Timeout();
        } catch (java.net.UnknownHostException e) {
            throw new PortalException.Unreachable();
        } catch (java.net.ConnectException e) {
            if (token.isCancelled()) throw new AuthCancelledException();
            throw new PortalException.Unreachable();
        } catch (IOException e) {
            if (token.isCancelled()) throw new AuthCancelledException();
            throw new PortalException.Unreachable();
        } finally {
            active = null;
        }
    }

    private String executeRaw(String url, String userAgent, String method,
                              String body, String contentType)
            throws PortalException, AuthCancelledException, IOException {
        String current = url;
        String httpMethod = method;
        String payload = body == null ? "" : body;

        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            token.throwIfCancelled();

            HttpURLConnection conn = (HttpURLConnection) new URL(current).openConnection();
            active = conn;
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(timeoutMs);
            conn.setReadTimeout(timeoutMs);
            conn.setUseCaches(false);
            conn.setRequestProperty("User-Agent", userAgent);

            boolean posting = "POST".equals(httpMethod);
            if (posting) {
                conn.setRequestMethod("POST");
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", contentType);
                conn.setRequestProperty("X-Requested-With", "XMLHttpRequest");
                conn.setRequestProperty("Accept",
                        "application/json, text/javascript, */*; q=0.01");
                byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
                conn.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream out = conn.getOutputStream()) {
                    out.write(bytes);
                    out.flush();
                }
            } else {
                conn.setRequestMethod("GET");
                conn.setRequestProperty("Accept",
                        "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8");
            }

            int code = conn.getResponseCode();
            token.throwIfCancelled();

            String location = conn.getHeaderField("Location");
            if (code >= 300 && code < 400 && location != null && !location.isEmpty()) {
                drain(conn);
                current = new URL(new URL(current), location).toString();
                // 浏览器语义：POST 收到 301/302/303 后改为 GET
                if (code == 301 || code == 302 || code == 303) {
                    httpMethod = "GET";
                    payload = "";
                }
                continue;
            }

            if (code >= 400) {
                drain(conn);
                throw new PortalException.HttpStatus(code);
            }

            String text = readAll(conn.getInputStream());
            conn.disconnect();
            active = null;
            return text;
        }
        throw new PortalException.ProtocolChanged("重定向次数过多");
    }

    private static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream(8192);
        byte[] chunk = new byte[8192];
        int read;
        while ((read = in.read(chunk)) != -1) {
            buffer.write(chunk, 0, read);
        }
        in.close();
        return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
    }

    private static void drain(HttpURLConnection conn) {
        try {
            InputStream in = conn.getErrorStream();
            if (in == null) in = conn.getInputStream();
            if (in != null) {
                byte[] chunk = new byte[4096];
                while (in.read(chunk) != -1) {
                    // 丢弃重定向响应体
                }
                in.close();
            }
        } catch (Exception ignored) {
            // 响应体可能不存在
        }
        conn.disconnect();
    }

    // ================= HTML 解析 =================

    private static boolean hasPasswordInput(String html) {
        return html != null && PASSWORD_INPUT.matcher(html).find();
    }

    private static boolean hasSiInput(String html) {
        return html != null && SI_INPUT.matcher(html).find();
    }

    /** 提取 {@code <input type="hidden">} 的 name/value。登录页只需要这一种字段。 */
    public static Map<String, String> parseHiddenInputs(String html) {
        Map<String, String> result = new HashMap<>();
        if (html == null) return result;
        Matcher tags = INPUT_TAG.matcher(html);
        while (tags.find()) {
            String tag = tags.group();
            String type = readAttr(tag, "type");
            if (type == null || !"hidden".equalsIgnoreCase(type)) continue;
            String name = readAttr(tag, "name");
            if (name == null || name.isEmpty()) continue;
            String value = readAttr(tag, "value");
            result.put(name, value == null ? "" : value);
        }
        return result;
    }

    private static String readAttr(String tag, String name) {
        Matcher m = Pattern.compile(
                name + "\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))",
                Pattern.CASE_INSENSITIVE).matcher(tag);
        if (!m.find()) return null;
        if (m.group(1) != null) return m.group(1);
        if (m.group(2) != null) return m.group(2);
        return m.group(3);
    }

    private static String value(Map<String, String> map, String key) {
        String v = map.get(key);
        return v == null ? "" : v;
    }

    private static String orDefault(String value, String fallback) {
        return value == null || value.isEmpty() ? fallback : value;
    }

    /** 可被 {@link CancelToken} 打断的等待。 */
    void sleep(long millis) throws AuthCancelledException {
        long end = System.currentTimeMillis() + millis;
        while (System.currentTimeMillis() < end) {
            token.throwIfCancelled();
            try {
                Thread.sleep(Math.min(200L, Math.max(1L, end - System.currentTimeMillis())));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AuthCancelledException();
            }
        }
        token.throwIfCancelled();
    }
}
