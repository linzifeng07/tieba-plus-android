package com.huanchengfly.tieba.post.im

import android.util.Base64
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.SecureRandom
import java.security.spec.X509EncodedKeySpec
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * 贴吧私信 WebSocket 二进制帧加解密与封装：
 * - 9 字节帧头：[flag: 1B] [cmd: 4B BE] [reqId: 4B BE] + payload
 * - flag：0x08 基础标记 | 0x40 GZip 压缩 | 0x80 AES-256-ECB + PKCS7 加密
 * - 31 字节随机 wsSecKey：握手 CMD 1001 以 RSA-2048 PKCS#1 v1.5 加密上传
 * - 对称密钥：原始字节级 RFC 2898 PBKDF2-HMAC-SHA1(wsSecKey, salt=0xa40bc834d695f313, 5 轮, 32 字节)
 */
object TiebaIMCrypto {
    private const val SPKI_PUBLIC_KEY_BASE64 =
        "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEAwQpwBZxXJV/JVRF/uNfyMSdu7YWwRNLM8+2xbniGp2iIQHOikPpTYQjlQgMi1uvq1kZpJ32rHo3hkwjy2l0lFwr3u4Hk2Wk7vnsqYQjAlYlK0TCzjpmiI+OiPOUNVtbWHQiLiVqFtzvpvi4AU7C1iKGvc/4IS45WjHxeScHhnZZ7njS4S1UgNP/GflRIbzgbBhyZ9kEW5/OO5YfG1fy6r4KSlDJw4o/mw5XhftyIpL+5ZBVBC6E1EIiP/dd9AbK62VV1PByfPMHMixpxI3GM2qwcmFsXcCcgvUXJBa9k6zP8dDQ3csCM2QNT+CQAOxthjtp/TFWaD7MzOdsIYb3THwIDAQAB"

    private val PBKDF2_SALT = byteArrayOf(
        0xa4.toByte(), 0x0b, 0xc8.toByte(), 0x34,
        0xd6.toByte(), 0x95.toByte(), 0xf3.toByte(), 0x13
    )
    private const val PBKDF2_ROUNDS = 5
    private const val MAX_DECOMPRESSED_BYTES = 16 * 1024 * 1024

    private val secureRandom = SecureRandom()

    data class UnpackedFrame(
        val payload: ByteArray,
        val cmd: Int,
        val reqId: Int,
    )

    fun generateSecretKey(): ByteArray {
        return ByteArray(31).also { secureRandom.nextBytes(it) }
    }

    fun encryptRSAKey(wsSecKey: ByteArray): ByteArray {
        val spkiBytes = Base64.decode(SPKI_PUBLIC_KEY_BASE64, Base64.DEFAULT)
        val publicKey = KeyFactory.getInstance("RSA")
            .generatePublic(X509EncodedKeySpec(spkiBytes))
        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.ENCRYPT_MODE, publicKey)
        return cipher.doFinal(wsSecKey)
    }

    /**
     * 原始字节级 RFC 2898 PBKDF2-HMAC-SHA1（避免 Java PBEKeySpec(char[]) 对非 ASCII 随机字节做 UTF-8 编码损坏密钥）。
     */
    fun deriveAESKey(wsSecKey: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec(wsSecKey, "HmacSHA1"))
        val dkLen = 32
        val hLen = mac.macLength // 20
        val blocks = (dkLen + hLen - 1) / hLen
        val out = ByteArray(blocks * hLen)
        val blockBuf = ByteArray(PBKDF2_SALT.size + 4)
        System.arraycopy(PBKDF2_SALT, 0, blockBuf, 0, PBKDF2_SALT.size)

        for (i in 1..blocks) {
            blockBuf[PBKDF2_SALT.size] = ((i ushr 24) and 0xFF).toByte()
            blockBuf[PBKDF2_SALT.size + 1] = ((i ushr 16) and 0xFF).toByte()
            blockBuf[PBKDF2_SALT.size + 2] = ((i ushr 8) and 0xFF).toByte()
            blockBuf[PBKDF2_SALT.size + 3] = (i and 0xFF).toByte()

            var u = mac.doFinal(blockBuf)
            val t = u.copyOf()
            for (round in 2..PBKDF2_ROUNDS) {
                u = mac.doFinal(u)
                for (j in t.indices) {
                    t[j] = (t[j].toInt() xor u[j].toInt()).toByte()
                }
            }
            System.arraycopy(t, 0, out, (i - 1) * hLen, hLen)
        }
        return out.copyOf(dkLen)
    }

    fun packFrame(
        payload: ByteArray,
        cmd: Int,
        reqId: Int,
        aesKey: ByteArray?,
        compress: Boolean = false,
        encrypt: Boolean = true,
    ): ByteArray {
        var flag = 0x08
        var body = payload
        if (compress) {
            body = gzipCompress(body)
            flag = flag or 0x40
        }
        if (encrypt) {
            val key = aesKey ?: error("私信通道尚未完成密钥交换")
            body = aesEcb(body, key, Cipher.ENCRYPT_MODE)
            flag = flag or 0x80
        }
        val buf = ByteBuffer.allocate(9 + body.size).order(ByteOrder.BIG_ENDIAN)
        buf.put(flag.toByte())
        buf.putInt(cmd)
        buf.putInt(reqId)
        buf.put(body)
        return buf.array()
    }

    fun unpackFrame(frame: ByteArray, aesKey: ByteArray?): UnpackedFrame {
        require(frame.size >= 9) { "私信二进制帧长度异常" }
        val buf = ByteBuffer.wrap(frame).order(ByteOrder.BIG_ENDIAN)
        val flag = buf.get().toInt() and 0xFF
        val cmd = buf.int
        val reqId = buf.int
        var body = frame.copyOfRange(9, frame.size)

        if ((flag and 0x80) != 0) {
            val key = aesKey ?: error("私信通道尚未完成密钥交换")
            body = aesEcb(body, key, Cipher.DECRYPT_MODE)
        }
        if ((flag and 0x40) != 0 && body.isNotEmpty()) {
            body = gzipDecompress(body)
        }
        return UnpackedFrame(payload = body, cmd = cmd, reqId = reqId)
    }

    private fun aesEcb(data: ByteArray, key: ByteArray, mode: Int): ByteArray {
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(mode, SecretKeySpec(key, "AES"))
        return cipher.doFinal(data)
    }

    private fun gzipCompress(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(data) }
        return out.toByteArray()
    }

    private fun gzipDecompress(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPInputStream(ByteArrayInputStream(data)).use { gis ->
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val n = gis.read(buf)
                if (n <= 0) break
                total += n
                require(total <= MAX_DECOMPRESSED_BYTES) { "私信解压载荷超出上限" }
                out.write(buf, 0, n)
            }
        }
        return out.toByteArray()
    }
}
