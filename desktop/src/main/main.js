'use strict';

const { app, BrowserWindow, ipcMain, clipboard, shell } = require('electron');
const path = require('path');
const fs = require('fs');

const store = require('./store');
const { AuthService } = require('./net/auth');
const { Cancelled, PortalError, userFacingMessage } = require('./net/portal');

const APP_NAME = 'GiWiFi';

let win = null;
let dataStore = null;
let settings = null;
let logs = [];
let auth = null;
let pendingConfirm = null;

// ================= 单实例 =================

if (!app.requestSingleInstanceLock()) {
  app.quit();
} else {
  app.on('second-instance', () => {
    if (win) {
      if (win.isMinimized()) win.restore();
      win.focus();
    }
  });
}

app.setAppUserModelId('com.lnnu.giwifi.desktop');

// ================= 开机自启动 =================

/** 开机自启动指向的 exe：便携版取原始 exe，而不是运行时临时解压副本。 */
function autoLaunchPath() {
  if (process.platform !== 'win32') return null;
  const portable = process.env.PORTABLE_EXECUTABLE_FILE;
  if (portable && fs.existsSync(portable)) return portable;
  if (app.isPackaged) return process.execPath;
  return null;
}

/** 让 Windows 开机自启动（HKCU Run）与设置保持一致；开发态不改注册表。 */
function syncAutoLaunch(enabled) {
  const target = autoLaunchPath();
  if (!target) return { ok: false, supported: false };
  try {
    app.setLoginItemSettings({
      openAtLogin: !!enabled,
      path: target,
      args: ['--autostart'],
    });
    return { ok: true, supported: true };
  } catch (error) {
    return {
      ok: false,
      supported: true,
      message: String(error && error.message ? error.message : error),
    };
  }
}

// ================= 窗口 =================

function overlayColors(dark) {
  return dark
    ? { color: '#080a0f', symbolColor: '#edf0f6' }
    : { color: '#f2f3f7', symbolColor: '#0b1220' };
}

function createWindow() {
  win = new BrowserWindow({
    width: 468,
    height: 792,
    minWidth: 404,
    minHeight: 620,
    show: false,
    backgroundColor: '#f2f3f7',
    title: APP_NAME,
    titleBarStyle: 'hidden',
    titleBarOverlay: { ...overlayColors(false), height: 40 },
    icon: path.join(__dirname, '..', '..', 'build', 'icon.ico'),
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: false,
      spellcheck: false,
    },
  });

  win.loadFile(path.join(__dirname, '..', 'renderer', 'index.html'));

  win.once('ready-to-show', () => {
    win.show();
    // 首屏淡入，避免白闪
    win.webContents.executeJavaScript(
      "document.documentElement.classList.add('ready')"
    ).catch(() => {});
  });

  win.on('closed', () => {
    win = null;
    resolveConfirm(false);
  });

  // 仅用于开发期出图：GIWIFI_SHOT_DIR 有值时才启用，正常启动不触发
  if (process.env.GIWIFI_SHOT_DIR) {
    captureShots(process.env.GIWIFI_SHOT_DIR);
  }

  // 门户是明文 http，外部链接一律交给系统浏览器
  win.webContents.setWindowOpenHandler(({ url }) => {
    if (/^https?:\/\//i.test(url)) shell.openExternal(url);
    return { action: 'deny' };
  });
}

// ================= 确认对话框桥接 =================

function askConfirm(payload) {
  return new Promise((resolve) => {
    if (!win || win.isDestroyed()) {
      resolve(false);
      return;
    }
    pendingConfirm = resolve;
    win.webContents.send('dialog:ask', payload);
  });
}

function resolveConfirm(answer) {
  if (!pendingConfirm) return;
  const done = pendingConfirm;
  pendingConfirm = null;
  done(!!answer);
}

// ================= 开发期截图（GIWIFI_SHOT_DIR 才启用） =================

const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

async function captureShots(dir) {
  const shots = [
    ['desktop-status', "setPage('status'); setPhase('offline'); document.documentElement.dataset.theme='light'"],
    ['desktop-status-online', "setPage('status'); clearDurationClock(); startDurationClock('00:01:05'); setPhase('online'); document.documentElement.dataset.theme='light'"],
    ['desktop-status-error', "setPage('status'); setPhase('error'); document.documentElement.dataset.theme='light'"],
    ['desktop-status-dark', "setPage('status'); setPhase('offline'); document.documentElement.dataset.theme='dark'"],
    ['desktop-settings', "setPage('settings'); document.documentElement.dataset.theme='light'"],
    ['desktop-logs', "setPage('logs'); document.documentElement.dataset.theme='light'"],
  ];

  try {
    fs.mkdirSync(dir, { recursive: true });
    // 等首屏在线检测结束（门户不可达时最多约 10 秒）
    for (let i = 0; i < 30; i++) {
      const title = await win.webContents.executeJavaScript(
        "document.getElementById('ringTitle').textContent"
      );
      if (title !== '检测中') break;
      await sleep(500);
    }
    for (const [name, script] of shots) {
      await win.webContents.executeJavaScript(script);
      await sleep(1100);
      const image = await win.webContents.capturePage();
      fs.writeFileSync(path.join(dir, name + '.png'), image.toPNG());
    }
  } catch (e) {
    process.stderr.write('capture failed: ' + e.message + '\n');
  } finally {
    app.quit();
  }
}

// ================= 状态 =================

function stateSnapshot() {
  return {
    settings,
    logs,
    profiles: store.PROFILES.map((p) => ({ id: p.id, label: p.label, userAgent: p.userAgent })),
    accents: store.ACCENT_KEYS.map((key, index) => ({
      key,
      label: store.ACCENT_LABELS[index],
    })),
    defaults: {
      server: store.DEFAULT_SERVER,
      wlanAc: store.DEFAULT_WLAN_AC,
    },
    portalBase: store.portalBase(settings),
    wlanUserIp: store.displayUserIp(settings),
    autoStartSupported: !!autoLaunchPath(),
    version: app.getVersion(),
  };
}

/** 保存设置：只接受白名单字段，避免渲染层写入任意键。 */
const SETTING_KEYS = [
  'username',
  'password',
  'server_url',
  'wlan_ac_name',
  'profile_id',
  'custom_ua',
  'remember',
  'theme_mode',
  'accent',
  'pure_black',
  'auto_start',
];

function saveSettings(partial) {
  if (partial && typeof partial === 'object') {
    for (const key of SETTING_KEYS) {
      if (Object.prototype.hasOwnProperty.call(partial, key)) {
        settings[key] = partial[key];
      }
    }
  }
  settings = dataStore.saveSettings(settings);
  if (partial && typeof partial === 'object' && Object.prototype.hasOwnProperty.call(partial, 'auto_start')) {
    const result = syncAutoLaunch(settings.auto_start);
    if (!result.ok && result.supported && win && !win.isDestroyed()) {
      win.webContents.send('app:error', '开机自启动设置失败：' + (result.message || '未知错误'));
    }
  }
  return stateSnapshot();
}

function pushLog(success, message, device) {
  const entry = {
    time: Date.now(),
    device: device || '',
    success: !!success,
    message: String(message || ''),
  };
  logs = [entry, ...logs].slice(0, 50);
  dataStore.saveLogs(logs);
  return logs;
}

function deviceLabel() {
  const profile = store.profileById(settings.profile_id);
  return profile.id === 'custom' ? '自定义' : profile.label;
}

// ================= IPC =================

function registerIpc() {
  ipcMain.handle('state:get', () => stateSnapshot());

  ipcMain.handle('settings:save', (_event, partial) => saveSettings(partial));

  ipcMain.handle('theme:apply', (_event, dark) => {
    if (win && !win.isDestroyed()) {
      try {
        win.setTitleBarOverlay({ ...overlayColors(!!dark), height: 40 });
      } catch (e) {
        /* 旧版 Windows 可能不支持 titleBarOverlay */
      }
      win.setBackgroundColor(dark ? '#080a0f' : '#f2f3f7');
    }
    return true;
  });

  ipcMain.handle('dialog:answer', (_event, answer) => {
    resolveConfirm(answer);
    return true;
  });

  ipcMain.handle('auth:login', async () => {
    if (auth && !auth.isCancelled()) {
      return { kind: 'FAILED', message: '已有认证正在进行', resultCode: null };
    }

    const username = (settings.username || '').trim();
    const password = settings.password || '';
    if (!username) {
      return { kind: 'FAILED', message: '请先在设置页填写校园网账号', resultCode: null };
    }
    if (!password) {
      return { kind: 'FAILED', message: '请先在设置页填写密码', resultCode: null };
    }

    const service = new AuthService(
      store.portalBase(settings),
      (settings.wlan_ac_name || '').trim(),
      store.wlanUserIp(settings)
    );
    auth = service;

    const send = (stage) => {
      if (win && !win.isDestroyed()) win.webContents.send('auth:stage', stage);
    };

    try {
      const outcome = await service.login(
        username,
        password,
        store.userAgent(settings),
        '2',
        {
          confirmRebind: async (info) => {
            send('REBINDING');
            return askConfirm({ type: 'rebind', info });
          },
          confirmSwitch: async () => {
            return askConfirm({ type: 'switch', info: '当前设备已在线' });
          },
        },
        send
      );

      // 刚认证成功时门户可能还没写入计时起点，短暂补查，保证界面立刻能显示在线时长
      if (outcome.kind === 'SUCCESS' && !outcome.duration) {
        for (let i = 0; i < 5; i++) {
          await sleep(500);
          const duration = await service.onlineDuration(store.userAgent(settings));
          if (duration) {
            outcome.duration = duration;
            outcome.message = '认证成功，当前在线时长 ' + duration;
            break;
          }
        }
      }

      send('DONE');
      pushLog(outcome.kind === 'SUCCESS', outcome.message, deviceLabel());
      return outcome;
    } catch (error) {
      send('DONE');
      const message = userFacingMessage(error);
      pushLog(false, message, deviceLabel());
      return {
        kind: error instanceof Cancelled ? 'CANCELLED' : 'FAILED',
        message,
        resultCode: null,
      };
    } finally {
      if (auth === service) auth = null;
    }
  });

  ipcMain.handle('auth:cancel', () => {
    if (auth) auth.cancel();
    resolveConfirm(false);
    return true;
  });

  ipcMain.handle('auth:logout', async () => {
    if (auth && !auth.isCancelled()) {
      return { ok: false, message: '认证进行中，暂时无法下线' };
    }
    const service = new AuthService(
      store.portalBase(settings),
      (settings.wlan_ac_name || '').trim(),
      store.wlanUserIp(settings)
    );
    auth = service;
    try {
      const ok = await service.logout(store.userAgent(settings));
      if (ok) {
        pushLog(true, '已手动下线', deviceLabel());
        return { ok: true };
      }
      return { ok: false, message: '下线失败：门户未返回注销成功，可稍后重试或到门户网页手动下线' };
    } catch (error) {
      return { ok: false, message: userFacingMessage(error) };
    } finally {
      if (auth === service) auth = null;
    }
  });

  ipcMain.handle('auth:check', async () => {
    const service = new AuthService(
      store.portalBase(settings),
      (settings.wlan_ac_name || '').trim(),
      store.wlanUserIp(settings)
    );
    try {
      const status = await service.checkOnline(store.userAgent(settings));
      let duration = null;
      if (status === 'ONLINE') duration = await service.onlineDuration(store.userAgent(settings));
      return { status, duration };
    } catch (error) {
      return { status: 'UNKNOWN', duration: null, message: userFacingMessage(error) };
    } finally {
      service.cancel();
    }
  });

  ipcMain.handle('logs:clear', () => {
    logs = [];
    dataStore.saveLogs(logs);
    return logs;
  });

  ipcMain.handle('clipboard:write', (_event, text) => {
    clipboard.writeText(String(text == null ? '' : text));
    return true;
  });

  ipcMain.handle('portal:open', () => {
    const base = store.portalBase(settings);
    if (/^https?:\/\//i.test(base)) shell.openExternal(base + '/gportal/web/login');
    return true;
  });
}

// ================= 启动 =================

app.whenReady().then(() => {
  const userData = app.getPath('userData');
  try {
    fs.mkdirSync(userData, { recursive: true });
  } catch (e) {
    /* 目录通常已存在 */
  }

  dataStore = new store.Store(userData);
  settings = dataStore.loadSettings();
  logs = dataStore.loadLogs();
  syncAutoLaunch(settings.auto_start);

  registerIpc();
  createWindow();

  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) createWindow();
  });
});

app.on('window-all-closed', () => {
  if (auth) auth.cancel();
  if (process.platform !== 'darwin') app.quit();
});

// 证书/明文 http 由门户决定，这里不额外拦截
app.on('web-contents-created', (_event, contents) => {
  contents.setWindowOpenHandler(() => ({ action: 'deny' }));
});

process.on('uncaughtException', (error) => {
  if (win && !win.isDestroyed()) {
    win.webContents.send('app:error', String(error && error.message ? error.message : error));
  }
});
