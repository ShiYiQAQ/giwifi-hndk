'use strict';

const api = window.giwifi;

// ================= 图标 =================

const ICONS = {
  wifi:
    '<svg viewBox="0 0 24 24"><path d="M3.4 8.8a12.5 12.5 0 0 1 17.2 0"/>' +
    '<path d="M6.9 12.4a7.4 7.4 0 0 1 10.2 0"/>' +
    '<path d="M10.2 15.9a2.8 2.8 0 0 1 3.6 0"/>' +
    '<circle cx="12" cy="19" r="1.3" fill="currentColor" stroke="none"/></svg>',
  check:
    '<svg viewBox="0 0 24 24"><path d="M4.5 12.6l4.8 4.8 10.2-11"/></svg>',
  alert:
    '<svg viewBox="0 0 24 24"><path d="M12 7.4v6.2"/>' +
    '<circle cx="12" cy="17.2" r="1.2" fill="currentColor" stroke="none"/></svg>',
  offline:
    '<svg viewBox="0 0 24 24"><path d="M3.6 8.8a12 12 0 0 1 16.8 0"/>' +
    '<path d="M6.9 12.4a7.2 7.2 0 0 1 10.2 0"/>' +
    '<path d="M10.1 15.9a2.7 2.7 0 0 1 3.8 0"/>' +
    '<circle cx="12" cy="19" r="1.1" fill="currentColor" stroke="none"/>' +
    '<path d="M4.2 4.2l15.6 15.6"/></svg>',
  copy:
    '<svg class="ico" viewBox="0 0 24 24"><rect x="9" y="9" width="11" height="11" rx="2.6"/>' +
    '<path d="M15 9V6.4A2.4 2.4 0 0 0 12.6 4H6.4A2.4 2.4 0 0 0 4 6.4v6.2A2.4 2.4 0 0 0 6.4 15H9"/></svg>',
};

const STAGE_TEXT = {
  PREPARING: '正在准备认证…',
  SUBMITTING: '正在提交认证…',
  REBINDING: '正在处理换绑…',
  COOLING_DOWN: '门户冷却中，稍后自动重试…',
  VERIFYING: '正在确认设备上线…',
};

// ================= 状态 =================

let state = {
  settings: null,
  logs: [],
  profiles: [],
  accents: [],
  portalBase: '',
  wlanUserIp: '',
  version: '',
};

/** 界面状态机：idle / checking / working / online / offline / error */
let ui = {
  page: 'status',
  phase: 'idle',
  stage: null,
  error: null,
  duration: null,
  durationBase: null,
  durationAt: 0,
  loggingOut: false,
  stageText: '',
};

const $ = (id) => document.getElementById(id);

const els = {
  ringWrap: $('ringWrap'),
  ringIcon: $('ringIcon'),
  ringTitle: $('ringTitle'),
  ringSub: $('ringSub'),
  btnPrimary: $('btnPrimary'),
  btnRefresh: $('btnRefresh'),
  btnLogout: $('btnLogout'),

  infoPortal: $('infoPortal'),
  infoAc: $('infoAc'),
  infoIp: $('infoIp'),
  ipRow: $('ipRow'),
  ipHairline: $('ipHairline'),
  infoDevice: $('infoDevice'),
  durationRow: $('durationRow'),
  durationHairline: $('durationHairline'),
  infoDuration: $('infoDuration'),
  brandTag: $('brandTag'),

  fUser: $('fUser'),
  fPass: $('fPass'),
  fServer: $('fServer'),
  fAc: $('fAc'),
  fUa: $('fUa'),
  uaField: $('uaField'),
  profileChips: $('profileChips'),
  accentSwatches: $('accentSwatches'),
  themeSeg: $('themeSeg'),
  swRemember: $('swRemember'),
  swPureBlack: $('swPureBlack'),
  swAutoStart: $('swAutoStart'),

  logList: $('logList'),
  logEmpty: $('logEmpty'),

  sheetBackdrop: $('sheetBackdrop'),
  sheetTitle: $('sheetTitle'),
  sheetBody: $('sheetBody'),
  sheetYes: $('sheetYes'),
  sheetNo: $('sheetNo'),

  toast: $('toast'),
};

// ================= 主题 =================

const media = window.matchMedia('(prefers-color-scheme: dark)');

function resolveDark() {
  const mode = state.settings ? state.settings.theme_mode : 'system';
  if (mode === 'dark') return true;
  if (mode === 'light') return false;
  return media.matches;
}

function applyTheme() {
  const dark = resolveDark();
  const root = document.documentElement;
  root.dataset.theme = dark ? 'dark' : 'light';
  root.dataset.accent = state.settings ? state.settings.accent : 'blue';
  root.dataset.pureBlack = state.settings && state.settings.pure_black ? 'true' : 'false';
  api.applyTheme(dark);
}

media.addEventListener('change', () => {
  if (state.settings && state.settings.theme_mode === 'system') {
    applyTheme();
  }
});

// ================= 在线时长计时 =================

function pad2(n) {
  return String(n).padStart(2, '0');
}

function parseDuration(text) {
  const match = /^(\d+):(\d{2}):(\d{2})$/.exec(String(text || '').trim());
  if (!match) return null;
  return Number(match[1]) * 3600 + Number(match[2]) * 60 + Number(match[3]);
}

function formatDuration(totalSeconds) {
  const seconds = Math.max(0, Math.floor(totalSeconds));
  const h = Math.floor(seconds / 3600);
  const m = Math.floor((seconds % 3600) / 60);
  const s = seconds % 60;
  return pad2(h) + ':' + pad2(m) + ':' + pad2(s);
}

function startDurationClock(durationText) {
  const parsed = parseDuration(durationText);
  ui.durationBase = parsed == null ? 0 : parsed;
  ui.durationAt = Date.now();
  ui.duration = formatDuration(ui.durationBase);
  return ui.duration;
}

function clearDurationClock() {
  ui.duration = null;
  ui.durationBase = null;
  ui.durationAt = 0;
}

function currentDuration() {
  if (ui.durationBase == null) return null;
  const elapsed = (Date.now() - ui.durationAt) / 1000;
  return formatDuration(ui.durationBase + elapsed);
}

/** 每秒推进「已在线」计时，只改文字，不整页重绘。 */
function tickDuration() {
  if (ui.phase !== 'online' || ui.durationBase == null) return;
  const text = currentDuration();
  ui.duration = text;
  const sub = '已在线 ' + text;
  if (els.ringSub.textContent !== sub) els.ringSub.textContent = sub;
  if (els.infoDuration.textContent !== text) els.infoDuration.textContent = text;
}

// ================= 渲染：状态页 =================

function deviceLabel() {
  const profile = state.profiles.find((p) => p.id === state.settings.profile_id);
  if (!profile) return '电脑';
  return profile.id === 'custom' ? '自定义' : profile.label;
}

function renderStatus() {
  const wrap = els.ringWrap;
  wrap.className = 'ring-wrap';

  let icon = ICONS.wifi;
  let title = '待检测';
  let sub = '';
  let primary = '一键认证';
  let danger = false;
  let disabled = false;

  switch (ui.phase) {
    case 'checking':
      wrap.classList.add('is-working');
      icon = ICONS.wifi;
      title = '检测中';
      sub = '正在读取在线状态…';
      disabled = true;
      break;

    case 'working':
      wrap.classList.add('is-working');
      icon = ICONS.wifi;
      title = '认证中';
      sub = ui.stageText || '正在处理…';
      primary = '停止认证';
      danger = true;
      break;

    case 'online': {
      wrap.classList.add('is-online');
      icon = ICONS.check;
      title = '已在线';
      const clock = currentDuration();
      sub = clock ? '已在线 ' + clock : '设备已通过认证';
      primary = '重新认证';
      break;
    }

    case 'offline':
      wrap.classList.add('is-offline');
      icon = ICONS.offline;
      title = '未认证';
      sub = '点击下方按钮开始认证';
      break;

    case 'error':
      wrap.classList.add('is-error');
      icon = ICONS.alert;
      title = '认证失败';
      sub = ui.error || '请检查账号密码后重试';
      break;

    default:
      wrap.classList.add('is-idle');
      icon = ICONS.wifi;
      title = '待检测';
      sub = '点击「刷新状态」开始检测';
      break;
  }

  els.ringIcon.innerHTML = icon;
  els.ringTitle.textContent = title;
  els.ringSub.textContent = sub;

  els.btnPrimary.textContent = primary;
  els.btnPrimary.classList.toggle('is-danger', danger);
  els.btnPrimary.disabled = disabled || !state.settings;

  const busy = ui.phase === 'working';
  els.btnRefresh.disabled = busy || ui.phase === 'checking';

  const online = ui.phase === 'online';
  els.btnLogout.hidden = !online;
  els.btnLogout.disabled = busy || ui.phase === 'checking' || ui.loggingOut;
}

function renderInfo() {
  if (!state.settings) return;
  const base = state.portalBase || '';
  els.infoPortal.textContent = base.replace(/^https?:\/\//, '') || '—';
  els.infoAc.textContent = state.settings.wlan_ac_name || '—';
  els.infoDevice.textContent = deviceLabel();

  const ip = state.wlanUserIp || '';
  const showIp = ip.length > 0;
  els.ipRow.hidden = !showIp;
  els.ipHairline.hidden = !showIp;
  els.infoIp.textContent = ip || '—';

  const showDuration = ui.phase === 'online' && ui.durationBase != null;
  els.durationRow.hidden = !showDuration;
  els.durationHairline.hidden = !showDuration;
  els.infoDuration.textContent = (showDuration && currentDuration()) || '—';

  els.brandTag.textContent = deviceLabel();
}

// ================= 渲染：设置页 =================

function renderSettings() {
  const s = state.settings;
  if (!s) return;

  els.fUser.value = s.username || '';
  els.fPass.value = s.password || '';
  els.fServer.value = s.server_url || '';
  els.fAc.value = s.wlan_ac_name || '';
  els.fUa.value = s.custom_ua || '';
  els.uaField.hidden = s.profile_id !== 'custom';

  els.swRemember.setAttribute('aria-checked', s.remember ? 'true' : 'false');
  els.swPureBlack.setAttribute('aria-checked', s.pure_black ? 'true' : 'false');
  els.swAutoStart.setAttribute('aria-checked', s.auto_start ? 'true' : 'false');

  // 设备类型芯片
  els.profileChips.innerHTML = '';
  for (const profile of state.profiles) {
    const chip = document.createElement('button');
    chip.type = 'button';
    chip.className = 'chip' + (profile.id === s.profile_id ? ' is-active' : '');
    chip.textContent = profile.label;
    chip.addEventListener('click', () => {
      if (state.settings.profile_id === profile.id) return;
      state.settings.profile_id = profile.id;
      els.uaField.hidden = profile.id !== 'custom';
      renderSettings();
      renderInfo();
      persist({ profile_id: profile.id });
    });
    els.profileChips.appendChild(chip);
  }

  // 主题分段
  for (const button of els.themeSeg.querySelectorAll('button')) {
    button.classList.toggle('is-active', button.dataset.themeMode === s.theme_mode);
  }

  // 主色
  els.accentSwatches.innerHTML = '';
  const colorOf = {
    blue: '#007aff',
    gold: '#e0ac00',
    violet: '#6e4bf0',
    green: '#0e9b63',
    orange: '#ea6b1f',
  };
  for (const accent of state.accents) {
    const dot = document.createElement('button');
    dot.type = 'button';
    dot.className = 'swatch' + (accent.key === s.accent ? ' is-active' : '');
    dot.title = accent.label;
    dot.style.background = colorOf[accent.key] || '#007aff';
    dot.addEventListener('click', () => {
      if (state.settings.accent === accent.key) return;
      state.settings.accent = accent.key;
      document.documentElement.dataset.accent = accent.key;
      renderSettings();
      persist({ accent: accent.key });
    });
    els.accentSwatches.appendChild(dot);
  }
}

// ================= 渲染：记录页 =================

function formatTime(timestamp) {
  const date = new Date(timestamp);
  if (Number.isNaN(date.getTime())) return '—';
  const now = new Date();
  const sameDay =
    date.getFullYear() === now.getFullYear() &&
    date.getMonth() === now.getMonth() &&
    date.getDate() === now.getDate();
  const time = pad2(date.getHours()) + ':' + pad2(date.getMinutes());
  return sameDay ? '今天 ' + time : pad2(date.getMonth() + 1) + '-' + pad2(date.getDate()) + ' ' + time;
}

function renderLogs() {
  els.logList.innerHTML = '';
  const entries = state.logs || [];
  els.logEmpty.hidden = entries.length > 0;

  for (const entry of entries) {
    const item = document.createElement('div');
    item.className = 'log-item' + (entry.success ? '' : ' is-fail');

    const dot = document.createElement('span');
    dot.className = 'log-dot';

    const main = document.createElement('div');
    main.className = 'log-main';

    const msg = document.createElement('div');
    msg.className = 'log-msg';
    msg.textContent = entry.message;

    const meta = document.createElement('div');
    meta.className = 'log-meta';
    const time = document.createElement('span');
    time.textContent = formatTime(entry.time);
    const badge = document.createElement('span');
    badge.textContent = entry.success ? '成功' : '失败';
    const device = document.createElement('span');
    device.className = 'mono';
    device.textContent = entry.device || '—';
    const sep = () => {
      const dot = document.createElement('span');
      dot.className = 'sep';
      dot.textContent = '·';
      return dot;
    };
    meta.append(time, sep(), badge, sep(), device);

    main.append(msg, meta);

    const copy = document.createElement('button');
    copy.type = 'button';
    copy.className = 'copy-btn';
    copy.title = '复制这条记录';
    copy.innerHTML = ICONS.copy;
    copy.addEventListener('click', () => {
      api.copy(
        [formatTime(entry.time), entry.device, entry.success ? '成功' : '失败', entry.message]
          .filter(Boolean)
          .join(' · ')
      );
      toast('已复制到剪贴板');
    });

    item.append(dot, main, copy);
    els.logList.appendChild(item);
  }
}

// ================= 页面切换 =================

function setPage(name) {
  ui.page = name;
  for (const page of document.querySelectorAll('.page')) {
    page.classList.toggle('is-active', page.dataset.page === name);
  }
  for (const tab of document.querySelectorAll('.tab')) {
    tab.classList.toggle('is-active', tab.dataset.target === name);
  }
  const active = document.querySelector('.page.is-active');
  if (active) active.scrollTop = 0;
}

// ================= 提示与确认 =================

let toastTimer = null;

function toast(message, kind) {
  els.toast.textContent = message;
  els.toast.classList.toggle('is-error', kind === 'error');
  els.toast.classList.add('is-show');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => els.toast.classList.remove('is-show'), 2800);
}

let sheetOpen = false;

function openSheet(payload) {
  sheetOpen = true;
  const rebind = payload.type === 'rebind';
  els.sheetTitle.textContent = rebind ? '需要更换绑定设备' : '当前设备已在线';
  els.sheetBody.textContent = rebind
    ? (payload.info || '账号已绑定其他设备') +
      '\n\n确认后会占用一次「更换设备」次数，随后自动继续认证。'
    : '该设备当前已在线，账号密码尚未验证。\n\n确认将先注销当前设备再重新认证；取消则不做任何改动。';
  els.sheetYes.textContent = rebind ? '确认换绑' : '下线并切换';
  els.sheetBackdrop.classList.add('is-open');
}

function closeSheet(answer) {
  if (!sheetOpen) return;
  sheetOpen = false;
  els.sheetBackdrop.classList.remove('is-open');
  api.answer(answer);
}

// ================= 认证流程 =================

function setPhase(phase) {
  ui.phase = phase;
  renderStatus();
  renderInfo();
}

async function doLogin() {
  if (!state.settings) return;
  ui.error = null;
  ui.stageText = '';
  clearDurationClock();
  setPhase('working');

  const outcome = await api.login();

  if (outcome.kind === 'SUCCESS') {
    startDurationClock(outcome.duration);
    setPhase('online');
    toast(outcome.message || '认证成功');
  } else if (outcome.kind === 'CANCELLED') {
    clearDurationClock();
    setPhase('offline');
    toast('已停止认证');
  } else {
    ui.error = outcome.message;
    clearDurationClock();
    setPhase('error');
    toast(outcome.message || '认证失败', 'error');
  }

  const fresh = await api.getState();
  state.logs = fresh.logs;
  renderLogs();
}

async function doCheck() {
  clearDurationClock();
  setPhase('checking');
  const result = await api.checkOnline();

  if (result.status === 'ONLINE') {
    startDurationClock(result.duration);
    setPhase('online');
  } else if (result.status === 'OFFLINE') {
    setPhase('offline');
  } else {
    ui.error = result.message || '无法连接认证门户，请确认已连接校园网 WiFi';
    setPhase('error');
  }
}

async function doLogout() {
  if (ui.loggingOut || ui.phase !== 'online') return;
  ui.loggingOut = true;
  renderStatus();

  const result = await api.logout();
  ui.loggingOut = false;

  if (result && result.ok) {
    clearDurationClock();
    setPhase('offline');
    toast('已下线，可随时重新认证');
    const fresh = await api.getState();
    state.logs = fresh.logs;
    renderLogs();
  } else {
    renderStatus();
    toast((result && result.message) || '下线失败，请稍后重试', 'error');
  }
}

// ================= 设置保存 =================

let saveTimer = null;

function persist(partial) {
  clearTimeout(saveTimer);
  saveTimer = setTimeout(async () => {
    const snapshot = await api.saveSettings(partial);
    state.settings = snapshot.settings;
    state.portalBase = snapshot.portalBase;
    state.wlanUserIp = snapshot.wlanUserIp;
    renderInfo();
  }, 320);
}

function bindSettings() {
  els.fUser.addEventListener('input', () => {
    state.settings.username = els.fUser.value;
    persist({ username: els.fUser.value });
  });

  els.fPass.addEventListener('input', () => {
    state.settings.password = els.fPass.value;
    persist({ password: els.fPass.value });
  });

  els.fServer.addEventListener('input', () => {
    state.settings.server_url = els.fServer.value;
    persist({ server_url: els.fServer.value });
  });

  els.fAc.addEventListener('input', () => {
    state.settings.wlan_ac_name = els.fAc.value;
    persist({ wlan_ac_name: els.fAc.value });
  });

  els.fUa.addEventListener('input', () => {
    state.settings.custom_ua = els.fUa.value;
    persist({ custom_ua: els.fUa.value });
  });

  $('btnReveal').addEventListener('click', () => {
    const hidden = els.fPass.type === 'password';
    els.fPass.type = hidden ? 'text' : 'password';
    $('btnReveal').textContent = hidden ? '隐藏' : '显示';
  });

  els.swRemember.addEventListener('click', () => {
    const next = !state.settings.remember;
    state.settings.remember = next;
    els.swRemember.setAttribute('aria-checked', next ? 'true' : 'false');
    persist({ remember: next });
    toast(next ? '已开启记住账号' : '已关闭，本机不再保存账号密码');
  });

  els.swPureBlack.addEventListener('click', () => {
    const next = !state.settings.pure_black;
    state.settings.pure_black = next;
    els.swPureBlack.setAttribute('aria-checked', next ? 'true' : 'false');
    applyTheme();
    persist({ pure_black: next });
  });

  els.swAutoStart.addEventListener('click', () => {
    const next = !state.settings.auto_start;
    state.settings.auto_start = next;
    els.swAutoStart.setAttribute('aria-checked', next ? 'true' : 'false');
    persist({ auto_start: next });
    if (!next) {
      toast('已关闭开机自启动');
    } else if (state.autoStartSupported === false) {
      toast('已开启（打包后的 exe 生效）');
    } else {
      toast('已开启开机自启动');
    }
  });

  for (const button of els.themeSeg.querySelectorAll('button')) {
    button.addEventListener('click', () => {
      const mode = button.dataset.themeMode;
      if (state.settings.theme_mode === mode) return;
      state.settings.theme_mode = mode;
      applyTheme();
      renderSettings();
      persist({ theme_mode: mode });
    });
  }

  $('btnOpenPortal').addEventListener('click', () => {
    api.openPortal();
    toast('已在浏览器打开门户');
  });

  $('btnClearLogs').addEventListener('click', async () => {
    if (!state.logs.length) {
      toast('暂无记录');
      return;
    }
    state.logs = await api.clearLogs();
    renderLogs();
    toast('记录已清空');
  });
}

// ================= 事件绑定 =================

function bindEvents() {
  for (const tab of document.querySelectorAll('.tab')) {
    tab.addEventListener('click', () => setPage(tab.dataset.target));
  }

  els.btnPrimary.addEventListener('click', () => {
    if (ui.phase === 'working') {
      api.cancel();
      return;
    }
    doLogin();
  });

  els.btnRefresh.addEventListener('click', () => {
    if (ui.phase === 'working' || ui.phase === 'checking' || ui.loggingOut) return;
    doCheck();
  });

  els.btnLogout.addEventListener('click', () => {
    if (ui.phase !== 'online' || ui.loggingOut) return;
    doLogout();
  });

  els.sheetYes.addEventListener('click', () => closeSheet(true));
  els.sheetNo.addEventListener('click', () => closeSheet(false));
  els.sheetBackdrop.addEventListener('click', (event) => {
    if (event.target === els.sheetBackdrop) closeSheet(false);
  });

  document.addEventListener('keydown', (event) => {
    if (event.key === 'Escape' && sheetOpen) {
      closeSheet(false);
      return;
    }
    if (event.key === 'Enter' && ui.page === 'status' && !sheetOpen) {
      if (ui.phase !== 'working' && !ui.loggingOut) doLogin();
    }
  });

  api.onStage((stage) => {
    if (stage === 'DONE') return;
    ui.stage = stage;
    ui.stageText = STAGE_TEXT[stage] || '';
    if (ui.phase === 'working') renderStatus();
  });

  api.onAsk((payload) => openSheet(payload));

  api.onError((message) => toast(message, 'error'));
}

// ================= 启动 =================

async function boot() {
  state = await api.getState();

  applyTheme();
  renderSettings();
  renderInfo();
  renderStatus();
  renderLogs();
  bindSettings();
  bindEvents();

  // 「已在线」计时每秒刷新
  setInterval(tickDuration, 1000);

  // 首屏直接检测一次在线状态
  await doCheck();
}

boot().catch((error) => {
  toast('初始化失败：' + error.message, 'error');
});
