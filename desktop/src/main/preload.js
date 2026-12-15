'use strict';

const { contextBridge, ipcRenderer } = require('electron');

/**
 * 渲染层只能看到这几个方法：设置、认证、在线检测、记录、剪贴板。
 * 不暴露 ipcRenderer 本体，避免页面脚本拿到任意通道。
 */
contextBridge.exposeInMainWorld('giwifi', {
  getState: () => ipcRenderer.invoke('state:get'),
  saveSettings: (partial) => ipcRenderer.invoke('settings:save', partial),
  applyTheme: (dark) => ipcRenderer.invoke('theme:apply', dark),

  login: () => ipcRenderer.invoke('auth:login'),
  cancel: () => ipcRenderer.invoke('auth:cancel'),
  logout: () => ipcRenderer.invoke('auth:logout'),
  checkOnline: () => ipcRenderer.invoke('auth:check'),

  clearLogs: () => ipcRenderer.invoke('logs:clear'),
  copy: (text) => ipcRenderer.invoke('clipboard:write', text),
  openPortal: () => ipcRenderer.invoke('portal:open'),

  answer: (value) => ipcRenderer.invoke('dialog:answer', value),

  onStage: (callback) =>
    ipcRenderer.on('auth:stage', (_event, stage) => callback(stage)),
  onAsk: (callback) =>
    ipcRenderer.on('dialog:ask', (_event, payload) => callback(payload)),
  onError: (callback) =>
    ipcRenderer.on('app:error', (_event, message) => callback(message)),

  platform: process.platform,
});
