'use strict';

const { PortalClient, CancelToken, Cancelled } = require('./portal');

/**
 * GiWiFi gportal 认证流程（与 Android/iOS 端逐条对应）。
 *
 * 完整流程（与门户页 JS 一致）：
 *   1. 以指定 UA 请求登录页，服务器据此渲染 device_type 等隐藏字段；
 *   2. 组装表单 → AES-128-CBC + ZeroPadding 加密；
 *   3. POST /gportal/Web/loginAction：
 *        status=1        → 认证成功，轮询 logout 页复核是否真的上线，再取在线时长
 *        resultCode=124  → 确认“更换绑定设备”，POST resultData，冷却 6 秒后重试
 *        resultCode=40   → 跟随服务器跳转后重试
 *        其余错误码       → 直接返回服务器提示；提示“频繁”则冷却后自动重试
 */
class AuthService {
  constructor(baseUrl, wlanAcName, wlanUserIp, options = {}) {
    this.baseUrl = baseUrl;
    this.wlanAcName = wlanAcName;
    this.wlanUserIp = wlanUserIp == null ? '' : String(wlanUserIp).trim();
    this.timeoutMs = options.timeoutMs || 10000;
    this.rebindCooldownMs = options.rebindCooldownMs || 6000;
    this.portalCooldownMs = options.portalCooldownMs || 6000;
    this.verifyIntervalMs = options.verifyIntervalMs || 2000;

    this.token = new CancelToken();
    this.portal = null;
  }

  isCancelled() {
    return this.token.cancelled;
  }

  /** 中断当前认证流程。断开 socket 后挂起的请求立即返回。 */
  cancel() {
    this.token.cancel();
    this.portal = null;
  }

  resetSession() {
    if (this.token.cancelled) this.token = new CancelToken();
    this.portal = new PortalClient(
      this.baseUrl,
      this.wlanAcName,
      this.wlanUserIp,
      this.timeoutMs,
      this.verifyIntervalMs,
      this.token
    );
  }

  session() {
    if (!this.portal) this.resetSession();
    return this.portal;
  }

  // ================= 一键认证（含换绑 + 冷却 + 二次认证） =================

  async login(username, password, userAgent, accountType, confirm, onStage) {
    this.resetSession();
    const client = this.session();
    const report = (stage) => {
      if (typeof onStage !== 'function') return;
      try {
        onStage(stage);
      } catch (e) {
        /* 界面回调异常不影响认证主流程 */
      }
    };

    let rebindDone = false;
    for (let round = 1; round <= 6; round++) {
      this.token.throwIfCancelled();
      report('SUBMITTING');

      const result = await client.submitCredentials(
        username,
        password,
        userAgent,
        accountType
      );

      switch (result.kind) {
        case 'ALREADY_ONLINE': {
          // 已在线并不能证明账号密码正确。询问用户是否下线切换；
          // 取消或注销失败时都按“未完成认证”返回，绝不显示认证成功。
          const confirmed =
            confirm && typeof confirm.confirmSwitch === 'function'
              ? await confirm.confirmSwitch()
              : false;
          if (!confirmed) {
            return {
              kind: 'FAILED',
              message: '当前设备已在线，已取消切换（未验证账号密码）',
              resultCode: null,
            };
          }
          report('PREPARING');
          if (!(await client.logout(userAgent))) {
            return {
              kind: 'FAILED',
              message: '注销失败，无法切换设备；请先在网页端手动下线后重试',
              resultCode: null,
            };
          }
          report('COOLING_DOWN');
          await this.token.sleep(this.portalCooldownMs);
          continue;
        }

        case 'SUCCESS': {
          // 只有 loginAction 返回 status=1 才算成功，且成功后还要复核设备是否
          // 真实上线，避免“密码错误也显示成功”的假成功。门户在 status=1 后是
          // 异步放行，需轮询 logout 页直到 si 出现。
          report('VERIFYING');
          const status = await client.verifyOnline(userAgent);
          if (status !== 'ONLINE') {
            return {
              kind: 'FAILED',
              message: '服务器提示成功，但设备未检测到在线，请核对账号密码后重试',
              resultCode: null,
            };
          }
          const duration = await client.fetchOnlineDuration(userAgent);
          return {
            kind: 'SUCCESS',
            message: duration ? '认证成功，当前在线时长 ' + duration : '认证成功',
            duration: duration || null,
          };
        }

        case 'REBIND': {
          const info = result.message;
          if (rebindDone) {
            // 已换绑一次但服务器仍要求确认，可能是绑定尚未生效，
            // 不再重复消耗“更换设备次数”，等待后直接重试登录。
            report('COOLING_DOWN');
            await this.token.sleep(8000);
            continue;
          }
          report('REBINDING');
          const confirmed =
            confirm && typeof confirm.confirmRebind === 'function'
              ? await confirm.confirmRebind(info)
              : false;
          if (!confirmed) {
            return { kind: 'FAILED', message: '已取消换绑，认证未完成', resultCode: null };
          }
          report('SUBMITTING');
          await client.confirmRebind(result.url, userAgent);
          rebindDone = true;
          report('COOLING_DOWN');
          await this.token.sleep(this.rebindCooldownMs);
          continue;
        }

        case 'REDIRECT': {
          const url = result.url;
          if (url) {
            report('PREPARING');
            try {
              await client.text(client.abs(url), userAgent);
            } catch (e) {
              if (e instanceof Cancelled) throw e;
              // 跳转失败不影响重试
            }
            continue;
          }
          return result;
        }

        default: {
          const message = result.message || '';
          if (message.includes('频繁') || message.includes('稍后')) {
            report('COOLING_DOWN');
            await this.token.sleep(this.portalCooldownMs);
            continue;
          }
          return result;
        }
      }
    }

    return { kind: 'FAILED', message: '多次尝试仍未成功，请稍后重试', resultCode: null };
  }

  /**
   * 当前设备在线状态。
   * 登录页在 PC 端无论在线与否都渲染表单，不能作为依据；
   * 以 logout 页是否下发 si 为准确信号。
   */
  async checkOnline(userAgent) {
    return this.session().checkOnline(userAgent);
  }

  async onlineDuration(userAgent) {
    return this.session().fetchOnlineDuration(userAgent);
  }

  /** 注销当前设备（手动下线）。 */
  async logout(userAgent) {
    return this.session().logout(userAgent);
  }
}

const STAGE_TEXT = {
  PREPARING: '正在准备认证…',
  SUBMITTING: '正在提交认证…',
  REBINDING: '正在处理换绑…',
  COOLING_DOWN: '门户冷却中，稍后自动重试…',
  VERIFYING: '正在确认设备上线…',
};

module.exports = { AuthService, STAGE_TEXT };
