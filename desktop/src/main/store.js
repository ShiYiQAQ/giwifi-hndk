'use strict';

const fs = require('fs');
const os = require('os');
const path = require('path');

/**
 * 河南地矿职业学院门户（校本部）。不带 wlanuserip：由门户按请求来源 IP 识别，
 * 否则手机连校园网时会拿电脑的 IP 去认证，导致“服务器提示成功但未检测到在线”。
 */
const DEFAULT_SERVER =
  'http://172.19.1.11/gportal/web/login?wlanacname=GiWiFi_HNDK';
const DEFAULT_WLAN_AC = 'GiWiFi_HNDK';

/** 仅供升级迁移识别，不再作为默认值。 */
const LEGACY_SERVER = 'http://100.100.9.2';
const LEGACY_DEFAULT_SERVER =
  'http://172.19.1.11/gportal/web/login?wlanacname=GiWiFi_HNDK&wlanuserip=172.17.32.239';
const LEGACY_WLAN_AC = 'GiWiFi_lnsfHG';

const ACCENT_KEYS = ['blue', 'gold', 'violet', 'green', 'orange'];
const ACCENT_LABELS = ['经典蓝', '学院金', '电光紫', '松针绿', '暖橙'];

const PROFILES = [
  {
    id: 'pc',
    label: '电脑',
    userAgent:
      'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) ' +
      'Chrome/126.0.0.0 Safari/537.36',
  },
  {
    id: 'android_phone',
    label: '安卓手机',
    userAgent:
      'Mozilla/5.0 (Linux; Android 14; 24031PN0DC) AppleWebKit/537.36 (KHTML, like Gecko) ' +
      'Chrome/126.0.0.0 Mobile Safari/537.36',
  },
  {
    id: 'iphone',
    label: 'iPhone',
    userAgent:
      'Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 ' +
      '(KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1',
  },
  {
    id: 'ipad',
    label: 'iPad',
    userAgent:
      'Mozilla/5.0 (iPad; CPU OS 17_5 like Mac OS X) AppleWebKit/605.1.15 ' +
      '(KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1',
  },
  { id: 'custom', label: '自定义', userAgent: '' },
];

function defaultSettings() {
  return {
    username: '',
    password: '',
    server_url: DEFAULT_SERVER,
    wlan_ac_name: DEFAULT_WLAN_AC,
    profile_id: 'pc',
    custom_ua: '',
    remember: true,
    theme_mode: 'system',
    accent: 'blue',
    pure_black: false,
    auto_start: true,
  };
}

function stripTrailingSlash(value) {
  let out = value;
  while (out.endsWith('/')) out = out.slice(0, -1);
  return out;
}

/**
 * 门户地址可能被粘成完整登录页 URL（带 /gportal/web/login 路径与查询参数）。
 * 会话层只需要协议 + 主机 + 端口，这里统一抽取。
 */
function portalBase(settings) {
  const raw = (settings.server_url || '').trim() || DEFAULT_SERVER;
  try {
    const url = new URL(raw);
    if (!url.hostname) return stripTrailingSlash(raw);
    const scheme = url.protocol || 'http:';
    const port = url.port ? ':' + url.port : '';
    return scheme + '//' + url.hostname + port;
  } catch (e) {
    return stripTrailingSlash(raw);
  }
}

/** URL 里携带的 wlanuserip；没有则返回空串，由门户按客户端真实 IP 处理。 */
function wlanUserIp(settings) {
  const raw = (settings.server_url || '').trim();
  if (!raw) return '';
  try {
    const url = new URL(raw);
    const value = url.searchParams.get('wlanuserip');
    return value ? value.trim() : '';
  } catch (e) {
    return '';
  }
}

/** 本机当前局域网 IPv4 地址探测（仅用于界面展示“本机上网 IP”）。 */
function localIpv4() {
  let fallback = '';
  try {
    const ifaces = os.networkInterfaces();
    for (const [name, list] of Object.entries(ifaces)) {
      for (const item of list || []) {
        const family = typeof item.family === 'number' ? item.family : (item.family === 'IPv4' ? 4 : 6);
        if (family !== 4 || item.internal) continue;
        if (!item.address || item.address.startsWith('169.254.')) continue;
        if (/^(en0|wlan|wi-fi|ethernet|eth)/i.test(name)) return item.address;
        if (!fallback) fallback = item.address;
      }
    }
  } catch (e) {
    /* 探测失败则隐藏该行 */
  }
  return fallback;
}

/** 界面展示用的本机上网 IP：优先 URL 显式指定，否则自动探测当前局域网地址。 */
function displayUserIp(settings) {
  const explicit = wlanUserIp(settings);
  return explicit || localIpv4();
}

function profileById(id) {
  return PROFILES.find((p) => p.id === id) || PROFILES[0];
}

function userAgent(settings) {
  const profile = profileById(settings.profile_id);
  if (profile.id === 'custom') {
    return (settings.custom_ua || '').trim();
  }
  return profile.userAgent;
}

/** 读取时任何缺失或类型不符都回落默认值，不允许把存储异常抛到界面。 */
function normalizeSettings(raw) {
  const base = defaultSettings();
  if (!raw || typeof raw !== 'object') return base;
  const str = (key, fallback) =>
    typeof raw[key] === 'string' ? raw[key] : fallback;
  const bool = (key, fallback) =>
    typeof raw[key] === 'boolean' ? raw[key] : fallback;

  const settings = {
    username: str('username', base.username),
    password: str('password', base.password),
    server_url: str('server_url', base.server_url),
    wlan_ac_name: str('wlan_ac_name', base.wlan_ac_name),
    profile_id: str('profile_id', base.profile_id),
    custom_ua: str('custom_ua', base.custom_ua),
    remember: bool('remember', base.remember),
    theme_mode: str('theme_mode', base.theme_mode),
    accent: str('accent', base.accent),
    pure_black: bool('pure_black', base.pure_black),
    auto_start: bool('auto_start', base.auto_start),
  };

  if (!['system', 'light', 'dark'].includes(settings.theme_mode)) {
    settings.theme_mode = 'system';
  }
  if (!ACCENT_KEYS.includes(settings.accent)) settings.accent = 'blue';
  if (!PROFILES.some((p) => p.id === settings.profile_id)) settings.profile_id = 'pc';

  // 旧版本默认指向另一所学校，升级时把“未改动过的默认值”迁移到当前学校，
  // 用户自己填的地址保持原样。
  if (!settings.server_url || settings.server_url.trim() === LEGACY_SERVER
      || settings.server_url.trim() === LEGACY_DEFAULT_SERVER) {
    settings.server_url = DEFAULT_SERVER;
  }
  if (!settings.wlan_ac_name || settings.wlan_ac_name.trim() === LEGACY_WLAN_AC) {
    settings.wlan_ac_name = DEFAULT_WLAN_AC;
  }
  return settings;
}

/** 本机设置与认证记录的落盘（userData 目录，与移动端字段保持一致）。 */
class Store {
  constructor(dir) {
    this.dir = dir;
    this.settingsPath = path.join(dir, 'settings.json');
    this.logsPath = path.join(dir, 'logs.json');
  }

  ensureDir() {
    try {
      fs.mkdirSync(this.dir, { recursive: true });
    } catch (e) {
      /* 目录已存在或权限受限，写文件时会再报错 */
    }
  }

  readJson(file) {
    try {
      const text = fs.readFileSync(file, 'utf8');
      return JSON.parse(text);
    } catch (e) {
      return null;
    }
  }

  loadSettings() {
    return normalizeSettings(this.readJson(this.settingsPath));
  }

  saveSettings(settings) {
    this.ensureDir();
    const payload = normalizeSettings(settings);
    if (!payload.remember) {
      payload.username = '';
      payload.password = '';
    }
    try {
      fs.writeFileSync(this.settingsPath, JSON.stringify(payload, null, 2), 'utf8');
      return payload;
    } catch (e) {
      return payload;
    }
  }

  loadLogs() {
    const raw = this.readJson(this.logsPath);
    if (!Array.isArray(raw)) return [];
    return raw
      .filter((item) => item && typeof item.message === 'string')
      .map((item) => ({
        time: Number(item.time) || 0,
        device: typeof item.device === 'string' ? item.device : '',
        success: !!item.success,
        message: item.message,
      }))
      .slice(0, 50);
  }

  saveLogs(entries) {
    this.ensureDir();
    try {
      fs.writeFileSync(this.logsPath, JSON.stringify(entries.slice(0, 50), null, 2), 'utf8');
    } catch (e) {
      /* 记录写失败不影响认证 */
    }
  }
}

module.exports = {
  Store,
  DEFAULT_SERVER,
  DEFAULT_WLAN_AC,
  ACCENT_KEYS,
  ACCENT_LABELS,
  PROFILES,
  defaultSettings,
  normalizeSettings,
  portalBase,
  wlanUserIp,
  displayUserIp,
  localIpv4,
  userAgent,
  profileById,
};
