package com.huanchengfly.tieba.post.im

import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 轻量 RFC 6455 明文 WebSocket 客户端（直连 `ws://im.tieba.baidu.com:8000`）。
 * 之所以不走 OkHttp RealWebSocket：OkHttp 显式禁止调用方传入自定义 `Sec-WebSocket-Extensions` 头，
 * 而贴吧 IM 服务端要求握手携带 `Sec-WebSocket-Protocol: chat` 与 `Sec-WebSocket-Extensions: im_version=2.3`。
 */
internal class TiebaIMWebSocket(
    private val host: String,
    private val port: Int,
    private val clientVersion: String,
    private val onBinaryMessage: (ByteArray) -> Unit,
    private val onClosed: (String) -> Unit,
) {
    private val random = SecureRandom()
    private val writeLock = Any()
    private val closed = AtomicBoolean(false)

    @Volatile
    private var socket: Socket? = null
    @Volatile
    private var output: BufferedOutputStream? = null
    private var readJob: Job? = null

    val isOpen: Boolean
        get() = !closed.get() && socket?.isConnected == true && socket?.isClosed == false

    suspend fun connect(scope: CoroutineScope, timeoutMs: Int = 10_000) = withContext(Dispatchers.IO) {
        val sock = Socket()
        try {
            sock.tcpNoDelay = true
            sock.soTimeout = timeoutMs
            sock.connect(InetSocketAddress(host, port), timeoutMs)
            val input = BufferedInputStream(sock.getInputStream(), 16 * 1024)
            val out = BufferedOutputStream(sock.getOutputStream(), 16 * 1024)

            val keyBytes = ByteArray(16).also { random.nextBytes(it) }
            val secKey = Base64.encodeToString(keyBytes, Base64.NO_WRAP)

            val handshake = buildString {
                append("GET / HTTP/1.1\r\n")
                append("Host: ").append(host).append(':').append(port).append("\r\n")
                append("Upgrade: websocket\r\n")
                append("Connection: Upgrade\r\n")
                append("Sec-WebSocket-Key: ").append(secKey).append("\r\n")
                append("Sec-WebSocket-Version: 13\r\n")
                append("Sec-WebSocket-Protocol: chat\r\n")
                append("Sec-WebSocket-Extensions: im_version=2.3\r\n")
                append("Accept-Encoding: gzip\r\n")
                append("User-Agent: tieba/").append(clientVersion).append("\r\n")
                append("\r\n")
            }
            out.write(handshake.toByteArray(Charsets.UTF_8))
            out.flush()

            val headerText = readHttpResponseHeaders(input)
            val lines = headerText.split("\r\n")
            val statusLine = lines.firstOrNull().orEmpty()
            if (!statusLine.contains(" 101 ")) {
                throw IOException("WebSocket 握手失败：$statusLine")
            }
            val expectedAccept = computeAcceptKey(secKey)
            val acceptHeader = lines.drop(1)
                .firstOrNull { it.startsWith("Sec-WebSocket-Accept:", ignoreCase = true) }
                ?.substringAfter(':')
                ?.trim()
            if (acceptHeader != null && acceptHeader != expectedAccept) {
                throw IOException("WebSocket 校验头不匹配")
            }

            // 握手完成后放开读取超时（由应用层 Ping 心跳保活）
            sock.soTimeout = 0
            socket = sock
            output = out
            closed.set(false)

            readJob = scope.launch(Dispatchers.IO) {
                readLoop(input)
            }
        } catch (e: Throwable) {
            runCatching { sock.close() }
            throw e
        }
    }

    fun sendBinary(payload: ByteArray) {
        sendFrame(opcode = 0x2, payload = payload)
    }

    fun sendPing(payload: ByteArray = ByteArray(0)) {
        sendFrame(opcode = 0x9, payload = payload)
    }

    fun close(reason: String = "client closed") {
        if (!closed.compareAndSet(false, true)) return
        runCatching { sendFrame(opcode = 0x8, payload = ByteArray(0)) }
        readJob?.cancel()
        readJob = null
        runCatching { output?.close() }
        runCatching { socket?.close() }
        output = null
        socket = null
        onClosed(reason)
    }

    private fun sendFrame(opcode: Int, payload: ByteArray) {
        val out = output ?: throw IOException("私信连接已断开")
        val mask = ByteArray(4).also { random.nextBytes(it) }
        val len = payload.size
        synchronized(writeLock) {
            out.write(0x80 or (opcode and 0x0F))
            when {
                len < 126 -> out.write(0x80 or len)
                len <= 0xFFFF -> {
                    out.write(0x80 or 126)
                    out.write((len ushr 8) and 0xFF)
                    out.write(len and 0xFF)
                }
                else -> {
                    out.write(0x80 or 127)
                    val longLen = len.toLong()
                    for (shift in 56 downTo 0 step 8) {
                        out.write(((longLen ushr shift) and 0xFF).toInt())
                    }
                }
            }
            out.write(mask)
            val masked = ByteArray(len)
            for (i in 0 until len) {
                masked[i] = (payload[i].toInt() xor mask[i and 3].toInt()).toByte()
            }
            out.write(masked)
            out.flush()
        }
    }

    private fun readLoop(input: BufferedInputStream) {
        val fragmented = ByteArrayOutputStream()
        var fragmentedOpcode = -1
        try {
            while (!closed.get() && readJob?.isActive != false) {
                val b0 = input.read()
                if (b0 == -1) throw EOFException("server EOF")
                val b1 = input.read()
                if (b1 == -1) throw EOFException("server EOF")

                val fin = (b0 and 0x80) != 0
                val opcode = b0 and 0x0F
                val masked = (b1 and 0x80) != 0
                var payloadLen = (b1 and 0x7F).toLong()
                if (payloadLen == 126L) {
                    val hi = readExactByte(input)
                    val lo = readExactByte(input)
                    payloadLen = ((hi shl 8) or lo).toLong()
                } else if (payloadLen == 127L) {
                    var v = 0L
                    repeat(8) {
                        v = (v shl 8) or readExactByte(input).toLong()
                    }
                    payloadLen = v
                }
                if (payloadLen < 0 || payloadLen > 16 * 1024 * 1024) {
                    throw IOException("帧长度异常: $payloadLen")
                }
                val maskKey = if (masked) readExactBytes(input, 4) else null
                val payload = readExactBytes(input, payloadLen.toInt())
                if (maskKey != null) {
                    for (i in payload.indices) {
                        payload[i] = (payload[i].toInt() xor maskKey[i and 3].toInt()).toByte()
                    }
                }

                when (opcode) {
                    0x8 -> { // Close
                        close("server closed")
                        return
                    }
                    0x9 -> { // Ping -> Pong
                        runCatching { sendFrame(opcode = 0xA, payload = payload) }
                    }
                    0xA -> { // Pong
                        // ignore
                    }
                    0x1, 0x2 -> { // Text / Binary
                        if (fin) {
                            if (opcode == 0x2) onBinaryMessage(payload)
                        } else {
                            fragmented.reset()
                            fragmented.write(payload)
                            fragmentedOpcode = opcode
                        }
                    }
                    0x0 -> { // Continuation
                        if (fragmentedOpcode != -1) {
                            fragmented.write(payload)
                            if (fin) {
                                val full = fragmented.toByteArray()
                                val op = fragmentedOpcode
                                fragmented.reset()
                                fragmentedOpcode = -1
                                if (op == 0x2) onBinaryMessage(full)
                            }
                        }
                    }
                }
            }
        } catch (e: Throwable) {
            if (!closed.get()) {
                close(e.message ?: "connection error")
            }
        }
    }

    private fun readHttpResponseHeaders(input: BufferedInputStream): String {
        val out = ByteArrayOutputStream()
        var state = 0
        while (out.size() < 16 * 1024) {
            val b = input.read()
            if (b == -1) throw EOFException("握手响应提前中断")
            out.write(b)
            state = when {
                state == 0 && b == '\r'.code -> 1
                state == 1 && b == '\n'.code -> 2
                state == 2 && b == '\r'.code -> 3
                state == 3 && b == '\n'.code -> 4
                b == '\r'.code -> 1
                else -> 0
            }
            if (state == 4) break
        }
        return out.toString("UTF-8")
    }

    private fun readExactByte(input: BufferedInputStream): Int {
        val v = input.read()
        if (v == -1) throw EOFException("unexpected EOF")
        return v
    }

    private fun readExactBytes(input: BufferedInputStream, length: Int): ByteArray {
        val out = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val n = input.read(out, offset, length - offset)
            if (n <= 0) throw EOFException("unexpected EOF")
            offset += n
        }
        return out
    }

    private fun computeAcceptKey(secKey: String): String {
        val sha1 = MessageDigest.getInstance("SHA-1")
            .digest((secKey + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(sha1, Base64.NO_WRAP)
    }
}
