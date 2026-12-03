package com.huanchengfly.tieba.post.im

import android.graphics.BitmapFactory
import android.util.Log
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.models.protos.im.CommitPersonalMsgReqIdl
import com.huanchengfly.tieba.post.api.models.protos.im.CommitPersonalMsgResIdl
import com.huanchengfly.tieba.post.api.models.protos.im.CommitReceivedPmsgReqIdl
import com.huanchengfly.tieba.post.api.models.protos.im.GetGroupMsgReqIdl
import com.huanchengfly.tieba.post.api.models.protos.im.GetGroupMsgResIdl
import com.huanchengfly.tieba.post.api.models.protos.im.ImGroupLastId
import com.huanchengfly.tieba.post.api.models.protos.im.ImMsgInfo
import com.huanchengfly.tieba.post.api.models.protos.im.PushNotifyResIdl
import com.huanchengfly.tieba.post.api.models.protos.im.UpdateClientInfoReqIdl
import com.huanchengfly.tieba.post.api.models.protos.im.UpdateClientInfoResIdl
import com.huanchengfly.tieba.post.arch.GlobalEvent
import com.huanchengfly.tieba.post.arch.GlobalEventFlow
import com.huanchengfly.tieba.post.components.ImageUploader
import com.huanchengfly.tieba.post.toMD5
import com.huanchengfly.tieba.post.utils.AccountUtil
import com.huanchengfly.tieba.post.utils.SharedPreferencesUtil
import com.huanchengfly.tieba.post.utils.helios.Base32
import com.huanchengfly.tieba.post.utils.helios.Hasher
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okio.ByteString.Companion.toByteString
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

sealed interface TiebaIMConnectionState {
    data object Disconnected : TiebaIMConnectionState
    data object Connecting : TiebaIMConnectionState
    data object Connected : TiebaIMConnectionState
    data class Failed(val message: String) : TiebaIMConnectionState
}

/**
 * 贴吧原生私信客户端（`ws://im.tieba.baidu.com:8000`）：
 * CMD 1001 RSA+AES 握手、CMD 202003 增量同步、CMD 202006 实时推送、
 * CMD 205001 发送文本/表情与图片、CMD 205006 上报已读回执。
 */
object TiebaIMClient {
    private const val TAG = "TiebaIMClient"
    private const val HOST = "im.tieba.baidu.com"
    private const val PORT = 8000
    private const val CLIENT_VERSION = "22.15.1.0"
    private const val PRIVATE_GROUP_TYPE = 6

    private const val CMD_UPDATE_CLIENT_INFO = 1001
    private const val CMD_GET_GROUP_MSG = 202003
    private const val CMD_PUSH_NOTIFY = 202006
    private const val CMD_SEND_PERSONAL_MSG = 205001
    private const val CMD_COMMIT_RECEIVED_PMSG = 205006
    private const val KEY_IM_CUID_MIGRATED = "im_cuid_v2_migrated"

    private data class ImDeviceIdentity(
        val imCuid: String,
        val fullCuid: String,
        val cuidGalaxy2: String,
        val c3Aid: String,
        val androidId: String,
        val clientId: String,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val connectMutex = Mutex()
    private val syncMutex = Mutex()
    private val secureRandom = SecureRandom()
    private val migratedStalePrivGids = AtomicBoolean(false)
    private val reqIdGen = AtomicInteger((System.currentTimeMillis() / 1000L).toInt() and 0x7FFF_FFFF)
    private val pending = ConcurrentHashMap<Int, CompletableDeferred<ByteArray>>()
    private val backfillInFlight = ConcurrentHashMap.newKeySet<Long>()

    @Volatile
    private var webSocket: TiebaIMWebSocket? = null
    @Volatile
    private var aesKey: ByteArray? = null
    @Volatile
    private var connectedBduss: String = ""
    @Volatile
    private var connectedCuid: String = ""
    @Volatile
    private var verifiedHandshake: Boolean = false
    @Volatile
    private var myUid: Long = 0L
    @Volatile
    private var privGid: Long = 0L
    @Volatile
    private var serverLastMsgId: Long = 0L
    @Volatile
    private var heartbeatSeconds: Int = 60
    @Volatile
    var activeChatPeerUid: Long? = null

    private var heartbeatJob: Job? = null
    private var reconnectJob: Job? = null

    private val _connectionState = MutableStateFlow<TiebaIMConnectionState>(TiebaIMConnectionState.Disconnected)
    val connectionState: StateFlow<TiebaIMConnectionState> = _connectionState.asStateFlow()

    private val _conversations = MutableStateFlow<List<TiebaDMConversation>>(emptyList())
    val conversations: StateFlow<List<TiebaDMConversation>> = _conversations.asStateFlow()

    private val _totalUnreadCount = MutableStateFlow(0)
    val totalUnreadCount: StateFlow<Int> = _totalUnreadCount.asStateFlow()

    private val _messageUpdates = MutableSharedFlow<Long?>(extraBufferCapacity = 16)
    val messageUpdates: SharedFlow<Long?> = _messageUpdates.asSharedFlow()

    init {
        scope.launch {
            GlobalEventFlow.filterIsInstance<GlobalEvent.AccountSwitched>().collect {
                handleAccountChanged()
            }
        }
        refreshSnapshots()
    }

    val activeOwnerUid: String
        get() = AccountUtil.getUid().orEmpty().ifEmpty { if (myUid > 0) myUid.toString() else "" }

    fun refreshSnapshots(changedPeerUid: Long? = null) {
        val ownerUid = activeOwnerUid
        val list = TiebaIMStore.conversations(ownerUid)
        _conversations.value = list
        _totalUnreadCount.value = TiebaIMStore.totalUnreadCount(ownerUid)
        _messageUpdates.tryEmit(changedPeerUid)
    }

    fun messages(peerUid: Long): List<TiebaDMMessage> = TiebaIMStore.messages(activeOwnerUid, peerUid)

    fun conversation(peerUid: Long): TiebaDMConversation? = TiebaIMStore.conversation(activeOwnerUid, peerUid)

    fun ensureConversationMetadata(peerUid: Long, peerName: String, peerPortrait: String) {
        val ownerUid = activeOwnerUid
        if (ownerUid.isEmpty() || peerUid <= 0) return
        TiebaIMStore.ensureConversationMetadata(ownerUid, peerUid, peerName, peerPortrait)
        refreshSnapshots(peerUid)
    }

    fun connectAndSyncIfNeeded(forceSync: Boolean = false) {
        if (!AccountUtil.isLoggedIn()) return
        scope.launch {
            if (!isConnectedForCurrentAccount() || forceSync) {
                runCatching { syncNow() }
            }
        }
    }

    fun disconnect() {
        reconnectJob?.cancel()
        reconnectJob = null
        tearDown(TiebaIMConnectionState.Disconnected)
    }

    private fun handleAccountChanged() {
        backfillInFlight.clear()
        disconnect()
        refreshSnapshots()
        if (AccountUtil.isLoggedIn()) {
            connectAndSyncIfNeeded(forceSync = true)
        }
    }

    private fun isConnectedForCurrentAccount(): Boolean {
        val bduss = AccountUtil.getBduss().orEmpty()
        val expectedUid = AccountUtil.getUid()?.toLongOrNull() ?: 0L
        if (webSocket?.isOpen != true || aesKey == null || !verifiedHandshake) return false
        if (bduss.isEmpty() || bduss != connectedBduss) return false
        if (connectedCuid.isEmpty() || connectedCuid.startsWith("-|")) return false
        if (myUid <= 0L) return false
        if (expectedUid > 0L && myUid != expectedUid) return false
        return true
    }

    private fun migrateStalePrivGidsIfNeeded() {
        if (!migratedStalePrivGids.compareAndSet(false, true)) return
        val prefs = SharedPreferencesUtil.get(App.INSTANCE, SharedPreferencesUtil.SP_APP_DATA)
        if (prefs.getBoolean(KEY_IM_CUID_MIGRATED, false)) return
        runCatching { TiebaIMStore.clearAllPrivGids() }
        prefs.edit().putBoolean(KEY_IM_CUID_MIGRATED, true).apply()
    }

    private fun resolveDeviceIdentity(bduss: String, uid: String): ImDeviceIdentity {
        val prefs = SharedPreferencesUtil.get(App.INSTANCE, SharedPreferencesUtil.SP_APP_DATA)
        val scopeKey = if (uid.isNotEmpty()) "uid_$uid" else "bd_${sha256HexPrefix(bduss, 16)}"

        val imUuid = loadOrCreatePref(prefs, "im_uuid_$scopeKey") {
            UUID.randomUUID().toString().lowercase()
        }
        val imAndroidId = loadOrCreatePref(prefs, "im_android_id_$scopeKey") {
            randomHex(8)
        }
        val imClientId = loadOrCreatePref(prefs, "im_client_id_$scopeKey") {
            "wappc_${System.currentTimeMillis()}_${100 + secureRandom.nextInt(900)}"
        }

        val imCuid = "baidutiebaapp$imUuid"
        val md5Upper = "com.baidu$imAndroidId".toMD5().uppercase()
        val cuidGalaxy2 = "$md5Upper|V${Base32.encode(Hasher.hash(md5Upper.toByteArray()))}"
        val sha1 = MessageDigest.getInstance("SHA-1")
            .digest("com.helios$imAndroidId$imUuid".toByteArray(StandardCharsets.UTF_8))
        val rawAid = "A00-${Base32.encode(sha1)}-"
        val c3Aid = "$rawAid${Base32.encode(Hasher.hash(rawAid.toByteArray()))}"

        return ImDeviceIdentity(
            imCuid = imCuid,
            fullCuid = "$imCuid|com.baidu.tieba$CLIENT_VERSION",
            cuidGalaxy2 = cuidGalaxy2,
            c3Aid = c3Aid,
            androidId = imAndroidId,
            clientId = imClientId,
        )
    }

    private fun loadOrCreatePref(
        prefs: android.content.SharedPreferences,
        key: String,
        generator: () -> String,
    ): String {
        val existing = prefs.getString(key, null)
        if (!existing.isNullOrBlank() && existing != "-") return existing
        val generated = generator()
        prefs.edit().putString(key, generated).apply()
        return generated
    }

    private fun randomHex(byteCount: Int): String {
        val bytes = ByteArray(byteCount)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun sha256HexPrefix(input: String, length: Int): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(length)
    }

    private fun buildDeviceJson(identity: ImDeviceIdentity): String {
        return JSONObject().apply {
            put("_client_id", identity.clientId)
            put("_client_type", "2")
            put("_client_version", CLIENT_VERSION)
            put("_msg_status", "1")
            put("android_id", identity.androidId)
            put("c3_aid", identity.c3Aid)
            put("cuid", identity.imCuid)
            put("cuid_galaxy2", identity.cuidGalaxy2)
            put("cuid_gid", "")
            put("timestamp", System.currentTimeMillis().toString())
        }.toString()
    }

    suspend fun ensureConnected() {
        connectMutex.withLock {
            val bduss = AccountUtil.getBduss().orEmpty()
            val expectedUidStr = AccountUtil.getUid().orEmpty()
            val expectedUid = expectedUidStr.toLongOrNull() ?: 0L
            if (bduss.isEmpty()) {
                disconnect()
                throw IllegalStateException("请先登录百度账号后再使用私信")
            }
            if (isConnectedForCurrentAccount()) return@withLock

            migrateStalePrivGidsIfNeeded()
            tearDown(TiebaIMConnectionState.Connecting)

            val identity = resolveDeviceIdentity(bduss = bduss, uid = expectedUidStr)
            check(identity.imCuid.isNotEmpty() && identity.imCuid != "-" && !identity.fullCuid.startsWith("-|")) {
                "无效的私信设备标识"
            }

            val wsSecKey = TiebaIMCrypto.generateSecretKey()
            val derivedKey = TiebaIMCrypto.deriveAESKey(wsSecKey)
            val rsaSecret = TiebaIMCrypto.encryptRSAKey(wsSecKey)

            var wsRef: TiebaIMWebSocket? = null
            val ws = TiebaIMWebSocket(
                host = HOST,
                port = PORT,
                clientVersion = CLIENT_VERSION,
                onBinaryMessage = { frame ->
                    if (webSocket === wsRef) handleIncomingFrame(frame)
                },
                onClosed = { reason ->
                    handleSocketClosed(wsRef, reason)
                },
            )
            wsRef = ws

            try {
                ws.connect(scope)
                webSocket = ws
                aesKey = derivedKey
                connectedBduss = bduss
                connectedCuid = identity.fullCuid

                // CMD 1001 握手鉴权：严禁使用共享占位 CUID（如 "-|com.baidu.tieba..."），
                // 否则百度 IM 网关会按 CUID 串号！
                val stoken = AccountUtil.getSToken().orEmpty()
                val req = UpdateClientInfoReqIdl(
                    cuid = identity.fullCuid,
                    data_ = UpdateClientInfoReqIdl.DataReq(
                        bduss = bduss,
                        device = buildDeviceJson(identity),
                        secret_key = rsaSecret.toByteString(),
                        stoken = stoken,
                    )
                )
                val resBytes = sendRequest(
                    payload = req.encode(),
                    cmd = CMD_UPDATE_CLIENT_INFO,
                    compress = false,
                    encrypt = false,
                    timeoutMs = 12_000,
                )
                val res = UpdateClientInfoResIdl.ADAPTER.decode(resBytes)
                val err = res.error
                if (err != null && err.errorno != 0) {
                    throw IllegalStateException(err.usermsg.ifEmpty { "私信握手失败（${err.errorno}）" })
                }
                val dataRes = res.data_ ?: throw IllegalStateException("私信握手响应为空")
                val serverUid = dataRes.user_info?.user_id ?: 0L
                if (serverUid <= 0L || (dataRes.is_user_available != 0L && dataRes.is_user_available != serverUid)) {
                    throw IllegalStateException("登录态已失效，请重新登录")
                }
                if (expectedUid > 0L && serverUid != expectedUid) {
                    Log.e(TAG, "IM handshake UID mismatch expected=$expectedUid server=$serverUid")
                    throw IllegalStateException("私信会话身份校验异常，已自动断开并阻止操作，请重试或重新登录")
                }
                if (AccountUtil.getBduss().orEmpty() != bduss) {
                    throw IllegalStateException("当前账号已切换，请重试")
                }
                myUid = serverUid
                verifiedHandshake = true

                val privGroup = dataRes.group_info.firstOrNull { it.group_type == PRIVATE_GROUP_TYPE }
                if (privGroup != null) {
                    privGid = privGroup.group_id
                    serverLastMsgId = privGroup.last_msg_id
                    TiebaIMStore.saveAccountCursor(serverUid.toString(), privGroup.group_id, 0L)
                } else {
                    privGid = TiebaIMStore.accountCursor(serverUid.toString()).privGid
                }
                heartbeatSeconds = dataRes.heartbeat_interval.firstOrNull()?.takeIf { it > 0 }
                    ?.coerceIn(30, 180) ?: 60

                startHeartbeat()
                _connectionState.value = TiebaIMConnectionState.Connected
                Log.i(TAG, "IM connected uid=$serverUid privGid=$privGid")
            } catch (e: Throwable) {
                tearDown(TiebaIMConnectionState.Failed(e.message ?: "私信连接失败"))
                throw e
            }
        }
    }

    suspend fun syncNow(): Boolean = withContext(Dispatchers.IO) {
        ensureConnected()
        syncMutex.withLock {
            if (!isConnectedForCurrentAccount() || myUid <= 0L) {
                tearDown(TiebaIMConnectionState.Disconnected)
                throw IllegalStateException("私信会话身份校验异常，已自动断开，请重试")
            }
            val verifiedUid = myUid
            val verifiedCuid = connectedCuid
            val ownerUid = verifiedUid.toString()
            val saved = TiebaIMStore.accountCursor(ownerUid)
            if (privGid == 0L && saved.privGid > 0L) privGid = saved.privGid
            if (privGid <= 0L) {
                refreshSnapshots()
                return@withLock false
            }

            var cursor = saved.lastPulledMsgId
            var totalChanged = false
            var pageCount = 0
            var triedFallbackWindow = false

            while (pageCount < 5) {
                pageCount += 1
                val (batchMsgs, hasMore) = pullBatch(cursor, verifiedCuid)
                var batchMaxMsgId = cursor

                if (batchMsgs.isEmpty() && cursor == 0L && serverLastMsgId > 0L && !triedFallbackWindow) {
                    triedFallbackWindow = true
                    val fallbackCursor = maxOf(0L, serverLastMsgId - 30L)
                    if (fallbackCursor > 0L) {
                        cursor = fallbackCursor
                        continue
                    }
                }

                for (msg in batchMsgs) {
                    if (msg.msg_id > batchMaxMsgId) batchMaxMsgId = msg.msg_id
                    if (msg.msg_type == 22) {
                        val readMsgId = TiebaIMContentParser.parseReadReceipt(msg.content)
                        val fromUid = if (msg.user_id != 0L) msg.user_id else (msg.user_info?.user_id ?: 0L)
                        if (readMsgId != null && fromUid > 0L && fromUid != verifiedUid) {
                            TiebaIMStore.updatePeerReadReceipt(ownerUid, fromUid, readMsgId)
                            totalChanged = true
                        }
                        continue
                    }

                    val senderUid = if (msg.user_id != 0L) msg.user_id else (msg.user_info?.user_id ?: 0L)
                    val targetUid = if (msg.to_uid != 0L) msg.to_uid else (msg.to_user_info?.user_id ?: 0L)
                    if (senderUid != verifiedUid && targetUid != 0L && targetUid != verifiedUid) {
                        continue
                    }
                    val isOutgoing = senderUid == verifiedUid && verifiedUid > 0L
                    val peerUid = if (isOutgoing) targetUid else senderUid
                    if (peerUid <= 0L) continue
                    val peerInfo = if (isOutgoing) msg.to_user_info else msg.user_info
                    val peerName = peerInfo?.let {
                        it.user_name_show.ifEmpty { it.nick_name.ifEmpty { it.user_name } }
                    }.orEmpty()
                    val peerPortrait = peerInfo?.portrait.orEmpty()

                    val inserted = TiebaIMStore.upsertServerMessage(
                        ownerUid = ownerUid,
                        peerUid = peerUid,
                        peerName = peerName,
                        peerPortrait = peerPortrait,
                        senderUid = senderUid,
                        isOutgoing = isOutgoing,
                        msgId = msg.msg_id,
                        recordId = msg.record_id,
                        msgType = msg.msg_type,
                        rawContent = msg.content,
                        duration = msg.duration,
                        link = msg.link,
                        createTime = msg.create_time.toLong(),
                        isActiveChat = activeChatPeerUid == peerUid,
                    )
                    if (inserted) totalChanged = true
                }

                if (batchMaxMsgId > cursor) {
                    cursor = batchMaxMsgId
                    TiebaIMStore.saveAccountCursor(ownerUid, privGid, cursor)
                } else {
                    if (saved.lastPulledMsgId == 0L && serverLastMsgId > 0L) {
                        TiebaIMStore.saveAccountCursor(ownerUid, privGid, serverLastMsgId)
                    }
                    break
                }
                if (!hasMore) break
            }

            activeChatPeerUid?.let { openPeer ->
                val conv = TiebaIMStore.conversation(ownerUid, openPeer)
                if (conv != null && conv.lastMsgId > conv.lastReadMsgId) {
                    markConversationRead(openPeer)
                }
            }
            refreshSnapshots()
            backfillMissingProfiles()
            totalChanged
        }
    }

    private suspend fun pullBatch(lastMsgId: Long, cuid: String): Pair<List<ImMsgInfo>, Boolean> {
        val req = GetGroupMsgReqIdl(
            cuid = cuid,
            data_ = GetGroupMsgReqIdl.DataReq(
                width = 1080,
                height = 1920,
                small_width = 360,
                small_height = 360,
                group_mids = listOf(ImGroupLastId(group_id = privGid, last_msg_id = lastMsgId)),
                gettype = "1",
            )
        )
        val resBytes = sendRequest(
            payload = req.encode(),
            cmd = CMD_GET_GROUP_MSG,
            compress = false,
            encrypt = true,
            timeoutMs = 15_000,
        )
        val res = GetGroupMsgResIdl.ADAPTER.decode(resBytes)
        val err = res.error
        if (err != null && err.errorno != 0) {
            throw IllegalStateException(err.usermsg.ifEmpty { "私信同步失败（${err.errorno}）" })
        }
        val dataRes = res.data_ ?: return emptyList<ImMsgInfo>() to false
        val collected = mutableListOf<ImMsgInfo>()
        var hasMore = false
        for (group in dataRes.group_msg) {
            val gType = group.group_info?.group_type ?: 0
            val gId = group.group_info?.group_id ?: 0L
            if (gType == PRIVATE_GROUP_TYPE || gId == privGid || dataRes.group_msg.size == 1) {
                collected.addAll(group.msg_list)
                if (group.has_more != 0) hasMore = true
            }
        }
        dataRes.user_msg?.msgs?.let { collected.addAll(it) }
        return collected to hasMore
    }

    suspend fun sendText(
        toUid: Long,
        peerName: String,
        peerPortrait: String,
        text: String,
    ) = withContext(Dispatchers.IO) {
        val trimmed = text.trim()
        require(trimmed.isNotEmpty()) { "私信内容不能为空" }
        require(toUid > 0L) { "无效的私信对象" }
        val ownerUid = activeOwnerUid
        require(ownerUid.isNotEmpty()) { "请先登录百度账号后再使用私信" }

        val recordId = TiebaIMStore.nextRecordId(ownerUid, toUid)
        val optimistic = TiebaIMStore.insertOptimisticMessage(
            ownerUid = ownerUid,
            peerUid = toUid,
            peerName = peerName,
            peerPortrait = peerPortrait,
            senderUid = ownerUid.toLongOrNull() ?: 0L,
            recordId = recordId,
            msgType = 1,
            rawContent = trimmed,
            displayText = trimmed,
        )
        refreshSnapshots(toUid)

        try {
            val result = sendPersonalMessage(toUid, 1, trimmed, recordId)
            TiebaIMStore.markOptimisticSent(
                localId = optimistic.localId,
                ownerUid = ownerUid,
                peerUid = toUid,
                msgId = result.first,
                recordId = result.third,
            )
            refreshSnapshots(toUid)
        } catch (e: Throwable) {
            TiebaIMStore.markOptimisticFailed(optimistic.localId, e.message ?: "发送失败")
            refreshSnapshots(toUid)
            throw e
        }
    }

    suspend fun sendImage(
        toUid: Long,
        peerName: String,
        peerPortrait: String,
        localFilePath: String,
    ) = withContext(Dispatchers.IO) {
        require(toUid > 0L) { "无效的私信对象" }
        val ownerUid = activeOwnerUid
        require(ownerUid.isNotEmpty()) { "请先登录百度账号后再使用私信" }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(localFilePath, bounds)
        val localW = maxOf(bounds.outWidth, 1)
        val localH = maxOf(bounds.outHeight, 1)

        val recordId = TiebaIMStore.nextRecordId(ownerUid, toUid)
        val optimistic = TiebaIMStore.insertOptimisticMessage(
            ownerUid = ownerUid,
            peerUid = toUid,
            peerName = peerName,
            peerPortrait = peerPortrait,
            senderUid = ownerUid.toLongOrNull() ?: 0L,
            recordId = recordId,
            msgType = 2,
            rawContent = "",
            displayText = "",
            localImagePath = localFilePath,
            imageWidth = localW,
            imageHeight = localH,
        )
        refreshSnapshots(toUid)

        deliverImage(
            localId = optimistic.localId,
            ownerUid = ownerUid,
            toUid = toUid,
            localFilePath = localFilePath,
            existingRawContent = "",
            existingSmallUrl = "",
            existingBigUrl = "",
            existingW = localW,
            existingH = localH,
            recordId = recordId,
        )
    }

    suspend fun retryFailedMessage(msg: TiebaDMMessage) = withContext(Dispatchers.IO) {
        val ownerUid = activeOwnerUid
        require(ownerUid.isNotEmpty()) { "请先登录百度账号后再使用私信" }
        val recordId = TiebaIMStore.nextRecordId(ownerUid, msg.peerUid)
        TiebaIMStore.markOptimisticSending(msg.localId, recordId)
        refreshSnapshots(msg.peerUid)

        if (msg.isImage) {
            deliverImage(
                localId = msg.localId,
                ownerUid = ownerUid,
                toUid = msg.peerUid,
                localFilePath = msg.localImagePath,
                existingRawContent = msg.rawContent,
                existingSmallUrl = msg.imageUrl,
                existingBigUrl = msg.bigImageUrl,
                existingW = msg.imageWidth,
                existingH = msg.imageHeight,
                recordId = recordId,
            )
        } else {
            try {
                val content = msg.rawContent.ifEmpty { msg.displayText }
                val result = sendPersonalMessage(msg.peerUid, 1, content, recordId)
                TiebaIMStore.markOptimisticSent(
                    localId = msg.localId,
                    ownerUid = ownerUid,
                    peerUid = msg.peerUid,
                    msgId = result.first,
                    recordId = result.third,
                )
                refreshSnapshots(msg.peerUid)
            } catch (e: Throwable) {
                TiebaIMStore.markOptimisticFailed(msg.localId, e.message ?: "发送失败")
                refreshSnapshots(msg.peerUid)
                throw e
            }
        }
    }

    private suspend fun deliverImage(
        localId: String,
        ownerUid: String,
        toUid: Long,
        localFilePath: String,
        existingRawContent: String,
        existingSmallUrl: String,
        existingBigUrl: String,
        existingW: Int,
        existingH: Int,
        recordId: Long,
    ) {
        try {
            val jsonContent: String
            val smallUrl: String
            val bigUrl: String
            val width: Int
            val height: Int

            if (existingRawContent.isNotEmpty() && existingBigUrl.isNotEmpty()) {
                jsonContent = existingRawContent
                smallUrl = existingSmallUrl.ifEmpty { existingBigUrl }
                bigUrl = existingBigUrl
                width = maxOf(existingW, 1)
                height = maxOf(existingH, 1)
            } else {
                val uploaded = ImageUploader(forumName = "").uploadSinglePicture(localFilePath)
                val info = uploaded.picInfo ?: throw IllegalStateException("图片上传响应缺少 URL")
                smallUrl = info.smallPic.picUrl.ifEmpty { info.bigPic.picUrl.ifEmpty { info.originPic.picUrl } }
                bigUrl = info.bigPic.picUrl.ifEmpty { info.originPic.picUrl.ifEmpty { smallUrl } }
                width = info.bigPic.width.toIntOrNull()
                    ?: info.originPic.width.toIntOrNull()
                    ?: maxOf(existingW, 1)
                height = info.bigPic.height.toIntOrNull()
                    ?: info.originPic.height.toIntOrNull()
                    ?: maxOf(existingH, 1)
                jsonContent = TiebaIMContentParser.encodeImageContent(smallUrl, bigUrl, width, height)
            }

            val result = sendPersonalMessage(toUid, 2, jsonContent, recordId)
            TiebaIMStore.markOptimisticSent(
                localId = localId,
                ownerUid = ownerUid,
                peerUid = toUid,
                msgId = result.first,
                recordId = result.third,
                rawContent = jsonContent,
                imageUrl = smallUrl,
                bigImageUrl = bigUrl,
                width = width,
                height = height,
            )
            refreshSnapshots(toUid)
        } catch (e: Throwable) {
            TiebaIMStore.markOptimisticFailed(localId, e.message ?: "图片发送失败")
            refreshSnapshots(toUid)
            throw e
        }
    }

    private suspend fun sendPersonalMessage(
        toUid: Long,
        msgType: Int,
        content: String,
        recordId: Long,
    ): Triple<Long, Long, Long> {
        ensureConnected()
        if (!isConnectedForCurrentAccount() || myUid <= 0L) {
            tearDown(TiebaIMConnectionState.Disconnected)
            throw IllegalStateException("私信会话身份校验异常，已自动断开并阻止操作，请重试或重新登录")
        }
        val verifiedUid = myUid
        val req = CommitPersonalMsgReqIdl(
            data_ = CommitPersonalMsgReqIdl.DataReq(
                group_id = privGid,
                to_uid = toUid,
                msg_type = msgType,
                content = content,
                record_id = recordId,
            )
        )
        val resBytes = sendRequest(
            payload = req.encode(),
            cmd = CMD_SEND_PERSONAL_MSG,
            compress = false,
            encrypt = true,
            timeoutMs = 15_000,
        )
        val res = CommitPersonalMsgResIdl.ADAPTER.decode(resBytes)
        val err = res.error
        if (err != null && err.errorno != 0) {
            throw IllegalStateException(err.usermsg.ifEmpty { "私信发送失败（${err.errorno}）" })
        }
        val dataRes = res.data_ ?: throw IllegalStateException("私信发送响应为空")
        val block = dataRes.block_info
        if (block != null && block.block_errno != 0) {
            val reason = if (block.block_errmsg.isNotEmpty()) {
                "${block.block_errmsg}（${block.block_errno}）"
            } else {
                "发送受限（错误码 ${block.block_errno}），请勿频繁重试"
            }
            throw IllegalStateException(reason)
        }
        if (dataRes.msg_id <= 0L) {
            throw IllegalStateException("私信发送未成功，请勿频繁重试")
        }
        if (dataRes.to_uid > 0L && dataRes.to_uid != toUid) {
            throw IllegalStateException("私信服务端响应目标用户不匹配")
        }
        if (dataRes.group_id > 0L && dataRes.to_user_type == 0 && verifiedHandshake && myUid == verifiedUid) {
            privGid = dataRes.group_id
            TiebaIMStore.saveAccountCursor(verifiedUid.toString(), dataRes.group_id, 0L)
        }
        return Triple(
            dataRes.msg_id,
            dataRes.group_id,
            if (dataRes.record_id > 0L) dataRes.record_id else recordId,
        )
    }

    fun markConversationRead(peerUid: Long) {
        val ownerUid = activeOwnerUid
        if (ownerUid.isEmpty() || peerUid <= 0L) return
        val lastMsgId = TiebaIMStore.markConversationRead(ownerUid, peerUid)
        refreshSnapshots(peerUid)
        if (lastMsgId > 0L) {
            scope.launch { markReadOnServer(peerUid, lastMsgId) }
        }
    }

    fun markAllConversationsRead() {
        val ownerUid = activeOwnerUid
        if (ownerUid.isEmpty()) return
        val unread = TiebaIMStore.conversations(ownerUid).filter { it.unreadCount > 0 }
        val receipts = unread.mapNotNull { conv ->
            val msgId = TiebaIMStore.markConversationRead(ownerUid, conv.peerUid)
            if (msgId > 0L) conv.peerUid to msgId else null
        }
        refreshSnapshots()
        if (receipts.isNotEmpty()) {
            scope.launch {
                for ((peerUid, msgId) in receipts) {
                    markReadOnServer(peerUid, msgId)
                }
            }
        }
    }

    fun deleteConversation(peerUid: Long) {
        val ownerUid = activeOwnerUid
        if (ownerUid.isEmpty() || peerUid <= 0L) return
        TiebaIMStore.deleteConversation(ownerUid, peerUid)
        refreshSnapshots()
    }

    private suspend fun markReadOnServer(peerUid: Long, msgId: Long) {
        runCatching {
            ensureConnected()
            if (!isConnectedForCurrentAccount() || privGid <= 0L) return
            val req = CommitReceivedPmsgReqIdl(
                data_ = CommitReceivedPmsgReqIdl.DataReq(
                    group_id = privGid,
                    to_uid = peerUid,
                    msg_type = 22,
                    msg_id = msgId,
                )
            )
            sendRequest(
                payload = req.encode(),
                cmd = CMD_COMMIT_RECEIVED_PMSG,
                compress = false,
                encrypt = true,
                timeoutMs = 10_000,
            )
        }
    }

    private suspend fun sendRequest(
        payload: ByteArray,
        cmd: Int,
        compress: Boolean,
        encrypt: Boolean,
        timeoutMs: Long,
    ): ByteArray {
        val ws = webSocket ?: throw IllegalStateException("私信连接已断开")
        val reqId = reqIdGen.incrementAndGet()
        val deferred = CompletableDeferred<ByteArray>()
        pending[reqId] = deferred
        try {
            val frame = TiebaIMCrypto.packFrame(payload, cmd, reqId, aesKey, compress, encrypt)
            ws.sendBinary(frame)
            return withTimeout(timeoutMs) { deferred.await() }
        } finally {
            pending.remove(reqId)
        }
    }

    private fun handleIncomingFrame(frame: ByteArray) {
        runCatching {
            val unpacked = TiebaIMCrypto.unpackFrame(frame, aesKey)
            if (unpacked.cmd == CMD_PUSH_NOTIFY) {
                val push = runCatching { PushNotifyResIdl.ADAPTER.decode(unpacked.payload) }.getOrNull()
                val shouldSync = push == null || push.multi_msg.isEmpty() || push.multi_msg.any { item ->
                    val info = item.data_ ?: return@any false
                    info.group_type == PRIVATE_GROUP_TYPE || (privGid > 0L && info.group_id == privGid)
                }
                if (shouldSync) {
                    scope.launch { runCatching { syncNow() } }
                }
            } else {
                pending.remove(unpacked.reqId)?.complete(unpacked.payload)
            }
        }.onFailure {
            Log.w(TAG, "unpack IM frame failed", it)
        }
    }

    private fun handleSocketClosed(closedWs: TiebaIMWebSocket?, reason: String) {
        if (closedWs != null && webSocket !== closedWs) return
        Log.i(TAG, "IM socket closed: $reason")
        tearDown(TiebaIMConnectionState.Disconnected)
        if (AccountUtil.isLoggedIn()) {
            scheduleReconnect()
        }
    }

    private fun startHeartbeat() {
        heartbeatJob?.cancel()
        val intervalMs = heartbeatSeconds * 1000L
        heartbeatJob = scope.launch {
            while (isActive) {
                delay(intervalMs)
                runCatching { webSocket?.sendPing() }
            }
        }
    }

    private fun scheduleReconnect() {
        if (reconnectJob?.isActive == true) return
        reconnectJob = scope.launch {
            delay(5_000L)
            if (AccountUtil.isLoggedIn() && !isConnectedForCurrentAccount()) {
                runCatching { syncNow() }
            }
        }
    }

    private fun tearDown(newState: TiebaIMConnectionState) {
        heartbeatJob?.cancel()
        heartbeatJob = null
        val oldWs = webSocket
        webSocket = null
        aesKey = null
        connectedBduss = ""
        connectedCuid = ""
        myUid = 0L
        privGid = 0L
        serverLastMsgId = 0L
        verifiedHandshake = false
        runCatching { oldWs?.close("teardown") }
        val keys = pending.keys.toList()
        for (k in keys) {
            pending.remove(k)?.completeExceptionally(IllegalStateException("私信连接已断开"))
        }
        _connectionState.value = newState
    }

    private fun backfillMissingProfiles() {
        val ownerUid = activeOwnerUid
        if (ownerUid.isEmpty()) return
        val missing = TiebaIMStore.peerUidsNeedingProfileBackfill(ownerUid)
        for (peerUid in missing) {
            if (!backfillInFlight.add(peerUid)) continue
            scope.launch {
                try {
                    val profile = TiebaApi.getInstance().userProfileFlow(peerUid).firstOrNull()?.data_?.user
                    if (profile != null) {
                        val name = profile.nameShow.ifEmpty { profile.name }
                        val portrait = profile.portrait
                        if (name.isNotEmpty() || portrait.isNotEmpty()) {
                            TiebaIMStore.ensureConversationMetadata(ownerUid, peerUid, name, portrait)
                            refreshSnapshots(peerUid)
                        }
                    }
                } catch (_: Throwable) {
                } finally {
                    backfillInFlight.remove(peerUid)
                }
            }
        }
    }
}
