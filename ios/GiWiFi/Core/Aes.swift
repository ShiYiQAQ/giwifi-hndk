import Foundation
import CommonCrypto

/// 与门户 aes.js 的 `CryptoJS.AES.encrypt(data, key, {mode: CBC, padding: ZeroPadding})` 等价。
///
/// 零填充在明文长度已经是 16 字节整数倍时不追加整块（区别于 PKCS#5），
/// 因此这里手工补零后走 `AES/CBC/NoPadding`。
enum Aes {
    /// 门户 aes.js 中硬编码的密钥。
    static let key = "1234567887654321"

    static func encryptZeroPadCBC(plaintext: String, key: String, iv: String) throws -> String {
        let keyBytes = Array(key.utf8)
        let ivBytes = Array(iv.utf8)
        guard keyBytes.count == 16 else {
            throw PortalError.protocolChanged("AES-128 需要 16 字节密钥")
        }
        guard ivBytes.count == 16 else {
            throw PortalError.protocolChanged("iv 需要 16 字节，实际 \(ivBytes.count)")
        }

        var data = Array(plaintext.utf8)
        let remainder = data.count % 16
        if remainder != 0 {
            data.append(contentsOf: [UInt8](repeating: 0, count: 16 - remainder))
        }

        var out = [UInt8](repeating: 0, count: data.count + kCCBlockSizeAES128)
        var written = 0
        let status = data.withUnsafeBytes { dataPtr in
            ivBytes.withUnsafeBytes { ivPtr in
                keyBytes.withUnsafeBytes { keyPtr in
                    CCCrypt(
                        CCOperation(kCCEncrypt),
                        CCAlgorithm(kCCAlgorithmAES),
                        CCOptions(0), // 0 = CBC + NoPadding，由 IV 决定链式模式
                        keyPtr.baseAddress, keyBytes.count,
                        ivPtr.baseAddress,
                        dataPtr.baseAddress, data.count,
                        &out, out.count,
                        &written
                    )
                }
            }
        }
        guard status == kCCSuccess else {
            throw PortalError.protocolChanged("AES 加密失败 (\(status))")
        }
        return Data(out.prefix(written)).base64EncodedString()
    }
}
