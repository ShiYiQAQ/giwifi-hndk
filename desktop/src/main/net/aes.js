'use strict';

const crypto = require('crypto');

/**
 * 与门户 aes.js 的 CryptoJS.AES.encrypt(data, key,
 * { mode: CBC, padding: ZeroPadding }) 等价。
 *
 * Node 的 AES-CBC 默认走 PKCS#7，会在明文长度正好是 16 字节整数倍时
 * 再追加一整块；门户用的是零填充且不留整块，所以这里手工补零并关闭自动填充。
 */

const KEY = '1234567887654321';

function encryptZeroPadCbc(plaintext, key, iv) {
  const keyBytes = Buffer.from(key, 'utf8');
  const ivBytes = Buffer.from(iv, 'utf8');
  if (keyBytes.length !== 16) {
    throw new Error(`AES-128 需要 16 字节密钥，实际 ${keyBytes.length}`);
  }
  if (ivBytes.length !== 16) {
    throw new Error(`iv 需要 16 字节，实际 ${ivBytes.length}`);
  }

  let data = Buffer.from(plaintext, 'utf8');
  const remainder = data.length % 16;
  if (remainder !== 0) {
    data = Buffer.concat([data, Buffer.alloc(16 - remainder)]);
  }

  const cipher = crypto.createCipheriv('aes-128-cbc', keyBytes, ivBytes);
  cipher.setAutoPadding(false);
  const out = Buffer.concat([cipher.update(data), cipher.final()]);
  return out.toString('base64');
}

module.exports = { KEY, encryptZeroPadCbc };
