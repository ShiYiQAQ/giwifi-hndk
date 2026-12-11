'use strict';

/**
 * 与门户页登录表单一致的字段顺序与百分号编码。
 *
 * 编码规则对齐浏览器 / Python quote(s, safe='')：仅保留 A-Za-z0-9-._~，
 * 其余按 UTF-8 字节百分号编码。注意不能直接用 encodeURIComponent：
 * 它编码的保留字符集合与 Java URLEncoder 不同，门户会校验签名。
 */

const FIELD_ORDER = [
  'sign',
  'sta_vlan',
  'sta_port',
  'sta_ip',
  'nas_ip',
  'nas_name',
  'last_url',
  'request_ip',
  'device_mode',
  'device_type',
  'device_os_type',
  'is_mobile',
  'iv',
  'login_type',
  'account_type',
  'user_account',
  'user_password',
];

const HEX = '0123456789ABCDEF';

function encodeComponent(value) {
  const text = value == null ? '' : String(value);
  const bytes = Buffer.from(text, 'utf8');
  let out = '';
  for (const byte of bytes) {
    const unreserved =
      (byte >= 0x61 && byte <= 0x7a) || // a-z
      (byte >= 0x41 && byte <= 0x5a) || // A-Z
      (byte >= 0x30 && byte <= 0x39) || // 0-9
      byte === 0x2d || // -
      byte === 0x5f || // _
      byte === 0x2e || // .
      byte === 0x7e; // ~
    if (unreserved) {
      out += String.fromCharCode(byte);
    } else {
      out += '%' + HEX[byte >> 4] + HEX[byte & 0x0f];
    }
  }
  return out;
}

function build(fields) {
  return FIELD_ORDER.map(
    (key) => encodeComponent(key) + '=' + encodeComponent(fields[key])
  ).join('&');
}

module.exports = { FIELD_ORDER, encodeComponent, build };
