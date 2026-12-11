package com.lnnu.giwifi.net;

import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * 与门户 aes.js 的 {@code CryptoJS.AES.encrypt(data, key, {mode: CBC, padding: ZeroPadding})} 等价。
 *
 * <p>零填充在明文长度已经是 16 字节整数倍时不追加整块（区别于 PKCS#5），
 * 因此这里手工补零后走 {@code AES/CBC/NoPadding}。
 */
public final class Aes {

    /** 门户 aes.js 中硬编码的密钥。 */
    public static final String KEY = "1234567887654321";

    private Aes() {
    }

    public static String encryptZeroPadCbc(String plaintext, String key, String iv) {
        byte[] keyBytes = key.getBytes(StandardCharsets.UTF_8);
        byte[] ivBytes = iv.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length != 16) {
            throw new IllegalArgumentException("AES-128 需要 16 字节密钥，实际 " + keyBytes.length);
        }
        if (ivBytes.length != 16) {
            throw new IllegalArgumentException("iv 需要 16 字节，实际 " + ivBytes.length);
        }

        byte[] data = plaintext.getBytes(StandardCharsets.UTF_8);
        int remainder = data.length % 16;
        if (remainder != 0) {
            int pad = 16 - remainder;
            byte[] padded = new byte[data.length + pad];
            System.arraycopy(data, 0, padded, 0, data.length);
            data = padded;
        }

        try {
            Cipher cipher = Cipher.getInstance("AES/CBC/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE,
                    new SecretKeySpec(keyBytes, "AES"),
                    new IvParameterSpec(ivBytes));
            byte[] out = cipher.doFinal(data);
            return Base64.encodeToString(out, Base64.NO_WRAP);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("AES 加密失败", e);
        }
    }
}
