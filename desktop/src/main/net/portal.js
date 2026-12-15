'use strict';

const http = require('http');
const https = require('https');
const { build, encodeComponent } = require('./form');
const { KEY, encryptZeroPadCbc } = require('./aes');

const LOGIN_PATH = '/gportal/web/login';
const LOGOUT_PATH = '/gportal/web/logout';
const LOGIN_ACTION_PATH = '/gportal/Web/loginAction';
const LOGOUT_ACTION_PATH = '/gportal/Web/logoutAction';

const MAX_REDIRECTS = 5;

// ================= 错误类型 =================

/** 用户主动停止了正在进行的认证请求。 */
class Cancelled extends Error {
  constructor() {
    super('认证已停止');
    this.name = 'Cancelled';
    this.cancelled = true;
  }
}

/** 门户请求的可识别失败；界面只展示 message。 */
class PortalError extends Error {
  constructor(message, kind) {
    super(message);
    this.name = 'PortalError';
    this.kind = kind;
  }

  static unreachable() {
    return new PortalError('无法连接认证服务器，请确认已连接校园网 WiFi', 'unreachable');
  }

  static timeout() {
    return new PortalError('连接认证服务器超时，请稍后重试', 'timeout');
  }

  static protocol(detail) {
    return new PortalError('门户页面结构可能已变化：' + detail, 'protocol');
  }

  static httpStatus(code) {
    return new PortalError('认证服务器返回 HTTP ' + code, 'http');
  }
}

/** 把任意异常收敛成一句用户能看懂的话。 */
function userFacingMessage(error) {
  if (error instanceof PortalError) return error.message;
  if (error instanceof Cancelled) return '认证已停止';
  if (error && error.cancelled) return '认证已停止';
  return '请求异常：' + (error && error.message ? error.message : error);
}

// ================= 可打断令牌 =================

class CancelToken {
  constructor() {
    this.cancelled = false;
    this.callbacks = [];
  }

  throwIfCancelled() {
    if (this.cancelled) throw new Cancelled();
  }

  onCancel(callback) {
    if (this.cancelled) {
      callback();
      return;
    }
    this.callbacks.push(callback);
  }

  cancel() {
    if (this.cancelled) return;
    this.cancelled = true;
    const pending = this.callbacks.slice();
    this.callbacks.length = 0;
    for (const fn of pending) {
      try {
        fn();
      } catch (e) {
        /* 断开失败不影响取消语义 */
      }
    }
  }

  /** 可被打断的等待。 */
  sleep(ms) {
    return new Promise((resolve, reject) => {
      if (this.cancelled) {
        reject(new Cancelled());
        return;
      }
      const started = Date.now();
      const tick = () => {
        if (this.cancelled) {
          reject(new Cancelled());
          return;
        }
        const left = ms - (Date.now() - started);
        if (left <= 0) {
          resolve();
          return;
        }
        this.timer = setTimeout(tick, Math.min(200, Math.max(1, left)));
      };
      tick();
    });
  }
}

// ================= 单次 HTTP 请求 =================

/**
 * 发起一次请求并跟随重定向，语义与浏览器一致：
 * 301/302/303 之后 POST 改为 GET 且丢弃请求体。
 */
function request(url, options) {
  const {
    method = 'GET',
    body = '',
    headers = {},
    timeoutMs = 10000,
    token,
    cookieJar,
  } = options;

  let current = url;
  let httpMethod = method;
  let payload = body || '';

  return new Promise((resolve, reject) => {
    let settled = false;
    const finish = (fn, arg) => {
      if (settled) return;
      settled = true;
      fn(arg);
    };

    const hop = (target, remaining) => {
      if (token && token.cancelled) {
        finish(reject, new Cancelled());
        return;
      }
      if (remaining < 0) {
        finish(reject, PortalError.protocol('重定向次数过多'));
        return;
      }

      let parsed;
      try {
        parsed = new URL(target);
      } catch (e) {
        finish(reject, PortalError.protocol('地址无效 ' + target));
        return;
      }

      const lib = parsed.protocol === 'https:' ? https : http;
      const isPost = httpMethod === 'POST';
      const payloadBytes = Buffer.from(payload, 'utf8');

      const reqHeaders = {
        'User-Agent': headers['User-Agent'] || '',
        Accept: isPost
          ? 'application/json, text/javascript, */*; q=0.01'
          : 'text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8',
        'Accept-Language': 'zh-CN,zh;q=0.9,en;q=0.8',
        'Cache-Control': 'no-cache',
      };
      if (isPost) {
        reqHeaders['Content-Type'] =
          headers['Content-Type'] || 'application/x-www-form-urlencoded; charset=UTF-8';
        reqHeaders['X-Requested-With'] = 'XMLHttpRequest';
        reqHeaders['Content-Length'] = payloadBytes.length;
      }
      const cookie = cookieJar.header(parsed.host);
      if (cookie) reqHeaders.Cookie = cookie;

      const req = lib.request(
        {
          protocol: parsed.protocol,
          hostname: parsed.hostname,
          port: parsed.port || (parsed.protocol === 'https:' ? 443 : 80),
          path: parsed.pathname + parsed.search,
          method: httpMethod,
          headers: reqHeaders,
          agent: false,
        },
        (res) => {
          const status = res.statusCode || 0;

          // 重定向：丢弃响应体后按浏览器语义改法
          if (status >= 300 && status < 400 && res.headers.location) {
            res.resume();
            let next;
            try {
              next = new URL(res.headers.location, parsed).toString();
            } catch (e) {
              finish(reject, PortalError.protocol('重定向地址无效'));
              return;
            }
            if (status === 301 || status === 302 || status === 303) {
              httpMethod = 'GET';
              payload = '';
            }
            hop(next, remaining - 1);
            return;
          }

          const chunks = [];
          res.on('data', (chunk) => chunks.push(chunk));
          res.on('end', () => {
            cookieJar.store(parsed.host, res.headers['set-cookie']);
            if (status >= 400) {
              finish(reject, PortalError.httpStatus(status));
              return;
            }
            finish(resolve, {
              status,
              headers: res.headers,
              body: Buffer.concat(chunks).toString('utf8'),
              url: parsed.toString(),
            });
          });
          res.on('error', (err) => {
            if (token && token.cancelled) finish(reject, new Cancelled());
            else finish(reject, PortalError.unreachable());
          });
        }
      );

      req.setTimeout(timeoutMs, () => {
        req.destroy();
        finish(reject, token && token.cancelled ? new Cancelled() : PortalError.timeout());
      });

      // 取消时直接断开连接，让阻塞的请求立即返回
      if (token) {
        token.onCancel(() => {
          try {
            req.destroy();
          } catch (e) {
            /* 已结束的请求无需处理 */
          }
          finish(reject, new Cancelled());
        });
      }

      req.on('error', (err) => {
        if (settled) return;
        if (token && token.cancelled) finish(reject, new Cancelled());
        else if (err && err.code === 'ENOTFOUND') finish(reject, PortalError.unreachable());
        else if (err && err.code === 'ECONNREFUSED') finish(reject, PortalError.unreachable());
        else if (err && err.code === 'ETIMEDOUT') finish(reject, PortalError.timeout());
        else finish(reject, PortalError.unreachable());
      });

      if (isPost) req.write(payloadBytes);
      req.end();
    };

    hop(current, MAX_REDIRECTS);
  });
}

// ================= Cookie 容器 =================

/** 极简 Cookie 罐：门户只用到会话 Cookie，name=value 足够。 */
class CookieJar {
  constructor() {
    this.jar = new Map();
  }

  clear() {
    this.jar.clear();
  }

  store(host, setCookie) {
    if (!setCookie) return;
    const list = Array.isArray(setCookie) ? setCookie : [setCookie];
    for (const raw of list) {
      if (!raw) continue;
      const pair = raw.split(';')[0];
      const index = pair.indexOf('=');
      if (index <= 0) continue;
      const name = pair.slice(0, index).trim();
      const value = pair.slice(index + 1).trim();
      if (!name) continue;
      this.jar.set(name, value);
    }
  }

  header() {
    if (this.jar.size === 0) return '';
    return Array.from(this.jar.entries())
      .map(([name, value]) => name + '=' + value)
      .join('; ');
  }
}

// ================= HTML 解析 =================

const PASSWORD_INPUT = /type\s*=\s*["']?password/i;
const SI_INPUT = /name\s*=\s*["']?si[\s"'>]/i;
const INPUT_TAG = /<input\b[^>]*>/gi;
const TIMESTAMP_ATTR = /data-timestamp=["']?(\d{10})/;
const START_ATTR = /start\s*=\s*["']?(\d{10})["']?/;

function hasPasswordInput(html) {
  return !!html && PASSWORD_INPUT.test(html);
}

function hasSiInput(html) {
  return !!html && SI_INPUT.test(html);
}

/** 提取 <input type="hidden"> 的 name/value。 */
function parseHiddenInputs(html) {
  const result = {};
  if (!html) return result;
  const tags = html.match(INPUT_TAG) || [];
  for (const tag of tags) {
    const type = readAttr(tag, 'type');
    if (!type || type.toLowerCase() !== 'hidden') continue;
    const name = readAttr(tag, 'name');
    if (!name) continue;
    const value = readAttr(tag, 'value');
    result[name] = value == null ? '' : value;
  }
  return result;
}

function readAttr(tag, name) {
  const pattern = new RegExp(
    name + '\\s*=\\s*(?:"([^"]*)"|\'([^\']*)\'|([^\\s>]+))',
    'i'
  );
  const m = pattern.exec(tag);
  if (!m) return null;
  if (m[1] != null) return m[1];
  if (m[2] != null) return m[2];
  return m[3];
}

function value(map, key) {
  const v = map[key];
  return v == null ? '' : v;
}

function orDefault(v, fallback) {
  return v == null || v === '' ? fallback : v;
}

// ================= 门户会话 =================

/**
 * GiWiFi gportal 的 HTTP 会话层。
 *
 * 负责 Cookie 会话、跟随重定向、取消与异常归一化；认证流程
 * （重试、换绑冷却、用户确认回调）留在 auth.js。
 */
class PortalClient {
  constructor(baseUrl, wlanAcName, wlanUserIp, timeoutMs, verifyIntervalMs, token) {
    let base = baseUrl == null ? '' : String(baseUrl).trim();
    while (base.endsWith('/')) base = base.slice(0, -1);
    this.baseUrl = base;
    this.wlanAcName = wlanAcName == null ? '' : wlanAcName;
    this.wlanUserIp = wlanUserIp == null ? '' : String(wlanUserIp).trim();
    this.timeoutMs = timeoutMs;
    this.verifyIntervalMs = verifyIntervalMs;
    this.token = token;
    this.cookies = new CookieJar();
    this.cookies.clear();
  }

  async text(url, userAgent) {
    const res = await request(url, {
      method: 'GET',
      headers: { 'User-Agent': userAgent },
      timeoutMs: this.timeoutMs,
      token: this.token,
      cookieJar: this.cookies,
    });
    return res.body;
  }

  async post(url, userAgent, body, contentType) {
    const res = await request(url, {
      method: 'POST',
      body: body || '',
      headers: {
        'User-Agent': userAgent,
        'Content-Type': contentType || 'application/x-www-form-urlencoded; charset=UTF-8',
      },
      timeoutMs: this.timeoutMs,
      token: this.token,
      cookieJar: this.cookies,
    });
    return res.body;
  }

  abs(pathOrUrl) {
    try {
      return new URL(pathOrUrl, this.baseUrl + '/').toString();
    } catch (e) {
      return this.baseUrl + pathOrUrl;
    }
  }

  /**
   * 拉取登录页 HTML。
   *
   * 门户对移动端 UA 返回的首页不含登录表单（页面 JS 会跳转到
   * ?is_mobile=1&pagetype=login&logintype=1 才渲染表单），这里按浏览器最终
   * 行为依次尝试，只认带密码框的登录表单页。
   */
  async fetchLoginPage(userAgent) {
    const ac = encodeComponent(this.wlanAcName.trim());
    const ipPart = this.wlanUserIp
      ? '&wlanuserip=' + encodeComponent(this.wlanUserIp)
      : '';
    const urls = [
      this.baseUrl + LOGIN_PATH + '?wlanacname=' + ac + ipPart,
      this.baseUrl +
        LOGIN_PATH +
        '?wlanacname=' +
        ac +
        ipPart +
        '&is_mobile=1&pagetype=login&logintype=1',
      this.baseUrl + LOGIN_PATH,
      this.baseUrl + LOGIN_PATH + '?is_mobile=1&pagetype=login&logintype=1',
      this.baseUrl + LOGIN_PATH + '?wlanuserip=10.0.0.1&wlanacname=GiWiFi',
    ];

    let lastError = null;
    let firstPage = null;
    for (const url of urls) {
      try {
        const html = await this.text(url, userAgent);
        if (firstPage == null) firstPage = html;
        if (hasPasswordInput(html)) return html;
      } catch (e) {
        if (e instanceof Cancelled) throw e;
        lastError = e;
      }
    }
    if (firstPage != null) return firstPage;
    if (lastError) throw lastError;
    throw PortalError.unreachable();
  }

  /** 单次“拉登录页 → 加密 → 提交”并解析服务器返回。 */
  async submitCredentials(username, password, userAgent, accountType) {
    let html = await this.fetchLoginPage(userAgent);

    if (!hasPasswordInput(html)) {
      // 移动端在线首页无表单，且页面 JS 模板里带 logout/online_duration 等字样，
      // 不能用文本提示判断在线，只能以 logout 页的 si 为准。
      if (await this.hasActiveSession(userAgent)) {
        return { kind: 'ALREADY_ONLINE', message: '当前设备已在线' };
      }
      // 刚注销/切换设备后门户可能短暂返回非登录页（过渡页或错误页），
      // 有限次等待后重试，避免把设备直接留在离线状态。
      for (let i = 0; i < 3; i++) {
        await this.token.sleep(2000);
        html = await this.fetchLoginPage(userAgent);
        if (hasPasswordInput(html)) break;
        if (await this.hasActiveSession(userAgent)) {
          return { kind: 'ALREADY_ONLINE', message: '当前设备已在线' };
        }
      }
      if (!hasPasswordInput(html)) {
        return {
          kind: 'FAILED',
          message: '响应不是登录页（可能已在线，或未连接校园网）',
          resultCode: null,
        };
      }
    }

    // PC 端设备已在线时登录页仍渲染表单，不能仅凭表单判断状态；
    // 实测在线时门户对任意密码都直接返回 status=1（旧会话），
    // 只有 logout 页是否下发 si 才是可靠的在线信号。
    if (await this.hasActiveSession(userAgent)) {
      return { kind: 'ALREADY_ONLINE', message: '当前设备已在线' };
    }

    const hidden = parseHiddenInputs(html);
    const iv = hidden.iv || '';
    const sign = hidden.sign || '';
    if (!iv) {
      return {
        kind: 'FAILED',
        message: '登录页缺少 iv 参数，门户页面结构可能已变化',
        resultCode: null,
      };
    }
    if (!sign) {
      return {
        kind: 'FAILED',
        message: '登录页缺少 sign 参数，门户页面结构可能已变化',
        resultCode: null,
      };
    }

    const fields = {
      sign,
      sta_vlan: value(hidden, 'sta_vlan'),
      sta_port: value(hidden, 'sta_port'),
      sta_ip: value(hidden, 'sta_ip'),
      nas_ip: value(hidden, 'nas_ip'),
      nas_name: value(hidden, 'nas_name'),
      last_url: value(hidden, 'last_url'),
      request_ip: value(hidden, 'request_ip'),
      device_mode: value(hidden, 'device_mode'),
      device_type: orDefault(value(hidden, 'device_type'), '1'),
      device_os_type: orDefault(value(hidden, 'device_os_type'), '3'),
      is_mobile: orDefault(value(hidden, 'is_mobile'), '0'),
      iv,
      login_type: orDefault(value(hidden, 'login_type'), '1'),
      account_type: accountType || '2',
      user_account: username,
      user_password: password,
    };

    const form = build(fields);
    const data = encryptZeroPadCbc(form, KEY, iv);

    const body = await this.post(
      this.baseUrl + LOGIN_ACTION_PATH,
      userAgent,
      'data=' + encodeComponent(data) + '&iv=' + encodeComponent(iv),
      'application/x-www-form-urlencoded; charset=UTF-8'
    );
    return parseLoginResponse(body);
  }

  /** 提交换绑确认（与门户页一致：POST 到 resultData，body 为空）。 */
  async confirmRebind(url, userAgent) {
    if (!url) throw PortalError.protocol('换绑地址为空');
    await this.post(
      this.abs(url),
      userAgent,
      '',
      'application/x-www-form-urlencoded; charset=UTF-8'
    );
  }

  /**
   * 复核设备是否真实上线：请求 logout 页。
   * 实测：logout 页带 si 隐藏域即在线；带密码框即离线。
   */
  async verifyOnline(userAgent) {
    for (let i = 0; i < 6; i++) {
      try {
        const html = await this.text(this.baseUrl + LOGOUT_PATH, userAgent);
        if (hasPasswordInput(html)) return 'OFFLINE';
        if (hasSiInput(html)) return 'ONLINE';
      } catch (e) {
        if (e instanceof Cancelled) throw e;
        // 单次失败继续轮询
      }
      if (i < 5) await this.token.sleep(this.verifyIntervalMs);
    }
    return 'UNKNOWN';
  }

  /** 当前设备是否已有在线会话（门户只在下发 si 时表示在线）。 */
  async hasActiveSession(userAgent) {
    try {
      const html = await this.text(this.baseUrl + LOGOUT_PATH, userAgent);
      return hasSiInput(html);
    } catch (e) {
      if (e instanceof Cancelled) throw e;
      return false;
    }
  }

  /** 认证成功后查询在线时长（HH:MM:SS）；离线或解析失败返回 null。 */
  async fetchOnlineDuration(userAgent) {
    try {
      const html = await this.text(this.baseUrl + LOGOUT_PATH, userAgent);
      if (hasPasswordInput(html)) return null;
      let raw = null;
      let m = TIMESTAMP_ATTR.exec(html);
      if (m) {
        raw = m[1];
      } else {
        m = START_ATTR.exec(html);
        if (m) raw = m[1];
      }
      if (raw == null) return null;
      const start = parseInt(raw, 10);
      const elapsed = Date.now() - start * 1000;
      if (elapsed < 0) return null;
      const seconds = Math.floor(elapsed / 1000);
      const h = Math.floor(seconds / 3600);
      const min = Math.floor((seconds % 3600) / 60);
      const sec = seconds % 60;
      const pad = (n) => String(n).padStart(2, '0');
      return `${pad(h)}:${pad(min)}:${pad(sec)}`;
    } catch (e) {
      if (e instanceof Cancelled) throw e;
      return null;
    }
  }

  /**
   * 当前设备在线状态。
   * 登录页在 PC 端无论在线与否都渲染表单，不能作为依据；
   * 以 logout 页是否下发 si 为准确信号。
   */
  async checkOnline(userAgent) {
    try {
      const html = await this.text(this.baseUrl + LOGOUT_PATH, userAgent);
      if (hasSiInput(html)) return 'ONLINE';
      if (hasPasswordInput(html)) return 'OFFLINE';
      return 'UNKNOWN';
    } catch (e) {
      if (e instanceof Cancelled) throw e;
      return 'UNKNOWN';
    }
  }

  /** 注销当前在线设备（取 logout 页的 si 后 POST logoutAction）。 */
  async logout(userAgent) {
    try {
      const html = await this.text(this.baseUrl + LOGOUT_PATH, userAgent);
      const si = value(parseHiddenInputs(html), 'si');
      if (!si) return false;
      const body = await this.post(
        this.baseUrl + LOGOUT_ACTION_PATH,
        userAgent,
        'si=' + encodeComponent(si),
        'application/x-www-form-urlencoded; charset=UTF-8'
      );
      const json = JSON.parse((body || '').trim());
      return json.status === 1 || json.status === '1';
    } catch (e) {
      if (e instanceof Cancelled) throw e;
      return false;
    }
  }
}

/** 解析 loginAction 的 JSON 响应。 */
function parseLoginResponse(body) {
  let json;
  try {
    json = JSON.parse((body || '').trim());
  } catch (e) {
    let preview = body || '';
    if (preview.length > 120) preview = preview.slice(0, 120);
    return {
      kind: 'FAILED',
      message: '服务器响应解析失败：' + preview,
      resultCode: null,
    };
  }

  const status = Number(json.status);
  const info = json.info || '未知响应';

  if (status === 1) return { kind: 'SUCCESS', message: '认证成功', duration: null };
  if (status === 0) {
    const data = json.data;
    if (data) {
      const code = data.resultCode == null ? '' : String(data.resultCode);
      const resultData = data.resultData == null ? '' : String(data.resultData);
      switch (code) {
        case '124':
          return { kind: 'REBIND', message: info, url: resultData };
        case '40':
          return { kind: 'REDIRECT', message: info, url: resultData };
        case '114':
          return {
            kind: 'FAILED',
            message: '账号需要先设置密码，请到网页端操作：' + info,
            resultCode: code,
          };
        case '152':
          return {
            kind: 'FAILED',
            message: '账号需要修改密码，请到网页端操作：' + info,
            resultCode: code,
          };
        default:
          return { kind: 'FAILED', message: info, resultCode: code || null };
      }
    }
    return { kind: 'FAILED', message: info, resultCode: null };
  }
  return { kind: 'FAILED', message: '未知响应：' + JSON.stringify(json), resultCode: null };
}

module.exports = {
  PortalClient,
  PortalError,
  Cancelled,
  CancelToken,
  userFacingMessage,
  parseHiddenInputs,
  parseLoginResponse,
  LOGIN_PATH,
  LOGOUT_PATH,
  LOGIN_ACTION_PATH,
  LOGOUT_ACTION_PATH,
};
