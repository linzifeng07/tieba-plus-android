package com.huanchengfly.tieba.post.im

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.compose.runtime.Immutable
import com.huanchengfly.tieba.post.App
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class TiebaDMSendState(val code: Int) {
    SENT(0),
    SENDING(1),
    FAILED(2);

    companion object {
        fun fromCode(code: Int): TiebaDMSendState = when (code) {
            1 -> SENDING
            2 -> FAILED
            else -> SENT
        }
    }
}

@Immutable
data class TiebaDMConversation(
    val ownerUid: String,
    val peerUid: Long,
    val peerName: String,
    val peerPortrait: String,
    val lastPreview: String,
    val lastTime: Long,
    val lastMsgId: Long,
    val unreadCount: Int,
    val lastReadMsgId: Long,
    val peerReadMsgId: Long,
) {
    val displayName: String
        get() = peerName.trim().ifEmpty { "用户 $peerUid" }
}

@Immutable
data class TiebaDMMessage(
    val localId: String,
    val ownerUid: String,
    val peerUid: Long,
    val msgId: Long,
    val recordId: Long,
    val senderUid: Long,
    val isOutgoing: Boolean,
    val msgType: Int,
    val rawContent: String,
    val displayText: String,
    val imageUrl: String,
    val bigImageUrl: String,
    val imageWidth: Int,
    val imageHeight: Int,
    val localImagePath: String,
    val createTime: Long,
    val sendState: TiebaDMSendState,
    val errorMessage: String,
) {
    val isImage: Boolean
        get() = msgType == 2 || imageUrl.isNotEmpty() || bigImageUrl.isNotEmpty() || localImagePath.isNotEmpty()

    val previewSummary: String
        get() = when {
            isImage -> "[图片]"
            displayText.isNotBlank() -> displayText.trim()
            msgType == 3 -> "[语音]"
            else -> "[消息]"
        }
}

data class TiebaIMAccountCursor(
    val privGid: Long = 0L,
    val lastPulledMsgId: Long = 0L,
)

data class TiebaIMParsedContent(
    val displayText: String = "",
    val imageUrl: String = "",
    val bigImageUrl: String = "",
    val imageWidth: Int = 0,
    val imageHeight: Int = 0,
    val isImage: Boolean = false,
    val previewSummary: String = "",
)

/**
 * 贴吧私信富文本与图片报文解析/构造（对齐官方 TBClient 22.15.1）。
 */
object TiebaIMContentParser {
    fun encodeImageContent(
        smallUrl: String,
        bigUrl: String,
        width: Int,
        height: Int,
    ): String {
        val safeW = maxOf(width, 1)
        val safeH = maxOf(height, 1)
        val sizeStr = "$safeW,$safeH"
        val item = JSONObject().apply {
            put("type", "3")
            put("src", smallUrl)
            put("bsize", sizeStr)
            put("big_src", bigUrl)
            put("big_size", sizeStr)
        }
        return JSONArray().put(item).toString().replace("\\/", "/")
    }

    fun parseReadReceipt(rawContent: String): Long? {
        return runCatching {
            val obj = JSONObject(rawContent)
            if (obj.optLong("eventId") != 22001L) return null
            val param = obj.optJSONObject("eventParam") ?: return null
            val readId = param.optLong("readMsgId", 0L)
            if (readId > 0L) readId else null
        }.getOrNull()
    }

    fun parse(
        msgType: Int,
        rawContent: String,
        duration: Int = 0,
        link: String = "",
    ): TiebaIMParsedContent {
        val trimmed = rawContent.trim()
        if (msgType == 3) {
            val text = if (duration > 0) "[语音 $duration\"]" else "[语音]"
            return TiebaIMParsedContent(displayText = text, previewSummary = text)
        }

        if (trimmed.startsWith("[")) {
            runCatching {
                val arr = JSONArray(trimmed)
                val textParts = StringBuilder()
                var isImage = false
                var imgUrl = ""
                var bigImgUrl = ""
                var imgW = 0
                var imgH = 0
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    when (item.optString("type")) {
                        "3" -> {
                            val src = firstNonEmpty(item, "src", "small_src", "pic_url", "big_src", "origin_src")
                            val big = firstNonEmpty(item, "big_src", "origin_src", "src", "pic_url")
                            if (src.isNotEmpty() || big.isNotEmpty()) {
                                isImage = true
                                imgUrl = toHttps(src.ifEmpty { big })
                                bigImgUrl = toHttps(big.ifEmpty { src })
                                val (w, h) = parseSizePair(firstNonEmpty(item, "big_size", "bsize"))
                                imgW = w
                                imgH = h
                            }
                        }
                        "2" -> {
                            val emo = firstNonEmpty(item, "c", "text")
                            if (emo.isNotEmpty()) {
                                textParts.append(if (emo.startsWith("#(")) emo else "#($emo)")
                            }
                        }
                        "1" -> {
                            val t = firstNonEmpty(item, "text", "link")
                            if (t.isNotEmpty()) textParts.append(t)
                        }
                        else -> {
                            val t = firstNonEmpty(item, "text", "c", "title", "content")
                            if (t.isNotEmpty()) textParts.append(t)
                        }
                    }
                }
                val joined = textParts.toString()
                val summary = if (isImage) {
                    if (joined.isEmpty()) "[图片]" else "[图片] $joined"
                } else {
                    joined.ifEmpty { "[消息]" }
                }
                return TiebaIMParsedContent(
                    displayText = joined,
                    imageUrl = imgUrl,
                    bigImageUrl = bigImgUrl,
                    imageWidth = imgW,
                    imageHeight = imgH,
                    isImage = isImage,
                    previewSummary = summary,
                )
            }
        }

        if (trimmed.startsWith("{")) {
            runCatching {
                val obj = JSONObject(trimmed)
                val src = firstNonEmpty(obj, "src", "small_src", "pic_url", "pic", "big_src", "origin_src")
                val big = firstNonEmpty(obj, "big_src", "origin_src", "src", "pic_url", "pic")
                if (msgType == 2 || (src.isNotEmpty() && (src.startsWith("http://") || src.startsWith("https://")))) {
                    val (pw, ph) = parseSizePair(firstNonEmpty(obj, "big_size", "bsize"))
                    val w = if (pw > 0) pw else obj.optInt("width", 0)
                    val h = if (ph > 0) ph else obj.optInt("height", 0)
                    return TiebaIMParsedContent(
                        imageUrl = toHttps(src.ifEmpty { big }),
                        bigImageUrl = toHttps(big.ifEmpty { src }),
                        imageWidth = w,
                        imageHeight = h,
                        isImage = true,
                        previewSummary = "[图片]",
                    )
                }
                val title = firstNonEmpty(obj, "title", "text", "content", "msg", "desc")
                if (title.isNotEmpty()) {
                    return TiebaIMParsedContent(displayText = title, previewSummary = title)
                }
                if (link.isNotEmpty()) {
                    return TiebaIMParsedContent(displayText = "[分享链接] $link", previewSummary = "[分享链接]")
                }
            }
        }

        if (msgType == 2 && (trimmed.startsWith("http://") || trimmed.startsWith("https://"))) {
            val url = toHttps(trimmed)
            return TiebaIMParsedContent(
                imageUrl = url,
                bigImageUrl = url,
                isImage = true,
                previewSummary = "[图片]",
            )
        }

        if (trimmed.isEmpty() && link.isNotEmpty()) {
            return TiebaIMParsedContent(displayText = link, previewSummary = "[分享链接]")
        }

        return TiebaIMParsedContent(
            displayText = rawContent,
            previewSummary = trimmed.ifEmpty { "[消息]" },
        )
    }

    fun cleanPortrait(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return trimmed.substringBefore("?")
    }

    private fun toHttps(url: String): String {
        return if (url.startsWith("http://")) "https://${url.removePrefix("http://")}" else url
    }

    private fun firstNonEmpty(obj: JSONObject, vararg keys: String): String {
        for (k in keys) {
            val v = obj.optString(k, "").trim()
            if (v.isNotEmpty() && v != "null") return v
        }
        return ""
    }

    private fun parseSizePair(raw: String): Pair<Int, Int> {
        if (raw.isEmpty()) return 0 to 0
        val parts = raw.split(",").mapNotNull { it.trim().toIntOrNull() }
        return if (parts.size >= 2 && parts[0] > 0 && parts[1] > 0) parts[0] to parts[1] else 0 to 0
    }
}

/**
 * 独立 SQLite 私信存储（`tieba_plus_im.db`，WAL 模式，与主 Room 库隔离，避免升级迁移冲突）。
 * 所有记录按 `owner_uid` 隔离，切换账号不串号。
 */
object TiebaIMStore {
    private val lock = Any()

    private class DbHelper(context: Context) : SQLiteOpenHelper(context, "tieba_plus_im.db", null, 1) {
        override fun onConfigure(db: SQLiteDatabase) {
            super.onConfigure(db)
            db.enableWriteAheadLogging()
        }

        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS im_account_cursor (
                    owner_uid TEXT PRIMARY KEY,
                    priv_gid INTEGER NOT NULL DEFAULT 0,
                    last_pulled_msg_id INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS im_conversations (
                    owner_uid TEXT NOT NULL,
                    peer_uid INTEGER NOT NULL,
                    peer_name TEXT NOT NULL DEFAULT '',
                    peer_portrait TEXT NOT NULL DEFAULT '',
                    last_preview TEXT NOT NULL DEFAULT '',
                    last_time INTEGER NOT NULL DEFAULT 0,
                    last_msg_id INTEGER NOT NULL DEFAULT 0,
                    unread_count INTEGER NOT NULL DEFAULT 0,
                    last_read_msg_id INTEGER NOT NULL DEFAULT 0,
                    peer_read_msg_id INTEGER NOT NULL DEFAULT 0,
                    PRIMARY KEY (owner_uid, peer_uid)
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS im_messages (
                    local_id TEXT PRIMARY KEY,
                    owner_uid TEXT NOT NULL,
                    peer_uid INTEGER NOT NULL,
                    msg_id INTEGER NOT NULL DEFAULT 0,
                    record_id INTEGER NOT NULL DEFAULT 0,
                    sender_uid INTEGER NOT NULL DEFAULT 0,
                    is_outgoing INTEGER NOT NULL DEFAULT 0,
                    msg_type INTEGER NOT NULL DEFAULT 1,
                    raw_content TEXT NOT NULL DEFAULT '',
                    display_text TEXT NOT NULL DEFAULT '',
                    image_url TEXT NOT NULL DEFAULT '',
                    big_image_url TEXT NOT NULL DEFAULT '',
                    image_width INTEGER NOT NULL DEFAULT 0,
                    image_height INTEGER NOT NULL DEFAULT 0,
                    local_image_path TEXT NOT NULL DEFAULT '',
                    create_time INTEGER NOT NULL DEFAULT 0,
                    send_state INTEGER NOT NULL DEFAULT 0,
                    error_message TEXT NOT NULL DEFAULT ''
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS idx_im_msg_conv ON im_messages (owner_uid, peer_uid, create_time, msg_id)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS idx_im_msg_msgid ON im_messages (owner_uid, msg_id)"
            )
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }

    private val dbHelper: DbHelper by lazy { DbHelper(App.INSTANCE) }

    fun accountCursor(ownerUid: String): TiebaIMAccountCursor = synchronized(lock) {
        if (ownerUid.isEmpty()) return TiebaIMAccountCursor()
        dbHelper.readableDatabase.rawQuery(
            "SELECT priv_gid, last_pulled_msg_id FROM im_account_cursor WHERE owner_uid = ?",
            arrayOf(ownerUid)
        ).use { c ->
            if (c.moveToFirst()) {
                TiebaIMAccountCursor(privGid = c.getLong(0), lastPulledMsgId = c.getLong(1))
            } else {
                TiebaIMAccountCursor()
            }
        }
    }

    fun saveAccountCursor(ownerUid: String, privGid: Long, lastPulledMsgId: Long): Unit = synchronized(lock) {
        if (ownerUid.isEmpty()) return
        val existing = accountCursor(ownerUid)
        val mergedGid = if (privGid > 0) privGid else existing.privGid
        val mergedMid = maxOf(lastPulledMsgId, existing.lastPulledMsgId)
        val cv = ContentValues().apply {
            put("owner_uid", ownerUid)
            put("priv_gid", mergedGid)
            put("last_pulled_msg_id", mergedMid)
        }
        dbHelper.writableDatabase.insertWithOnConflict(
            "im_account_cursor", null, cv, SQLiteDatabase.CONFLICT_REPLACE
        )
        Unit
    }

    /**
     * 清空所有本地缓存的 priv_gid（用于升级迁移，清除旧版共享 CUID 可能缓存的错误会话组 ID；保留本地消息记录）。
     */
    fun clearAllPrivGids(): Unit = synchronized(lock) {
        dbHelper.writableDatabase.execSQL("UPDATE im_account_cursor SET priv_gid = 0")
    }

    fun conversations(ownerUid: String): List<TiebaDMConversation> = synchronized(lock) {
        if (ownerUid.isEmpty()) return emptyList()
        val result = mutableListOf<TiebaDMConversation>()
        dbHelper.readableDatabase.rawQuery(
            """
            SELECT owner_uid, peer_uid, peer_name, peer_portrait, last_preview, last_time,
                   last_msg_id, unread_count, last_read_msg_id, peer_read_msg_id
            FROM im_conversations
            WHERE owner_uid = ?
            ORDER BY last_time DESC, last_msg_id DESC
            """.trimIndent(),
            arrayOf(ownerUid)
        ).use { c ->
            while (c.moveToNext()) {
                result.add(
                    TiebaDMConversation(
                        ownerUid = c.getString(0),
                        peerUid = c.getLong(1),
                        peerName = c.getString(2),
                        peerPortrait = c.getString(3),
                        lastPreview = c.getString(4),
                        lastTime = c.getLong(5),
                        lastMsgId = c.getLong(6),
                        unreadCount = c.getInt(7),
                        lastReadMsgId = c.getLong(8),
                        peerReadMsgId = c.getLong(9),
                    )
                )
            }
        }
        result
    }

    fun conversation(ownerUid: String, peerUid: Long): TiebaDMConversation? = synchronized(lock) {
        if (ownerUid.isEmpty() || peerUid <= 0) return null
        dbHelper.readableDatabase.rawQuery(
            """
            SELECT owner_uid, peer_uid, peer_name, peer_portrait, last_preview, last_time,
                   last_msg_id, unread_count, last_read_msg_id, peer_read_msg_id
            FROM im_conversations
            WHERE owner_uid = ? AND peer_uid = ?
            """.trimIndent(),
            arrayOf(ownerUid, peerUid.toString())
        ).use { c ->
            if (!c.moveToFirst()) null else TiebaDMConversation(
                ownerUid = c.getString(0),
                peerUid = c.getLong(1),
                peerName = c.getString(2),
                peerPortrait = c.getString(3),
                lastPreview = c.getString(4),
                lastTime = c.getLong(5),
                lastMsgId = c.getLong(6),
                unreadCount = c.getInt(7),
                lastReadMsgId = c.getLong(8),
                peerReadMsgId = c.getLong(9),
            )
        }
    }

    fun totalUnreadCount(ownerUid: String): Int = synchronized(lock) {
        if (ownerUid.isEmpty()) return 0
        dbHelper.readableDatabase.rawQuery(
            "SELECT COALESCE(SUM(unread_count), 0) FROM im_conversations WHERE owner_uid = ?",
            arrayOf(ownerUid)
        ).use { c ->
            if (c.moveToFirst()) maxOf(c.getInt(0), 0) else 0
        }
    }

    fun messages(ownerUid: String, peerUid: Long, limit: Int = 200): List<TiebaDMMessage> = synchronized(lock) {
        if (ownerUid.isEmpty() || peerUid <= 0) return emptyList()
        val result = mutableListOf<TiebaDMMessage>()
        dbHelper.readableDatabase.rawQuery(
            """
            SELECT local_id, owner_uid, peer_uid, msg_id, record_id, sender_uid, is_outgoing,
                   msg_type, raw_content, display_text, image_url, big_image_url,
                   image_width, image_height, local_image_path, create_time, send_state, error_message
            FROM im_messages
            WHERE owner_uid = ? AND peer_uid = ?
            ORDER BY create_time ASC, CASE WHEN msg_id > 0 THEN msg_id ELSE 9223372036854775807 END ASC, rowid ASC
            LIMIT ?
            """.trimIndent(),
            arrayOf(ownerUid, peerUid.toString(), limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                result.add(
                    TiebaDMMessage(
                        localId = c.getString(0),
                        ownerUid = c.getString(1),
                        peerUid = c.getLong(2),
                        msgId = c.getLong(3),
                        recordId = c.getLong(4),
                        senderUid = c.getLong(5),
                        isOutgoing = c.getInt(6) != 0,
                        msgType = c.getInt(7),
                        rawContent = c.getString(8),
                        displayText = c.getString(9),
                        imageUrl = c.getString(10),
                        bigImageUrl = c.getString(11),
                        imageWidth = c.getInt(12),
                        imageHeight = c.getInt(13),
                        localImagePath = c.getString(14),
                        createTime = c.getLong(15),
                        sendState = TiebaDMSendState.fromCode(c.getInt(16)),
                        errorMessage = c.getString(17),
                    )
                )
            }
        }
        result
    }

    fun ensureConversationMetadata(
        ownerUid: String,
        peerUid: Long,
        peerName: String,
        peerPortrait: String,
    ): Unit = synchronized(lock) {
        if (ownerUid.isEmpty() || peerUid <= 0) return
        val existing = conversation(ownerUid, peerUid)
        val cleanName = peerName.trim().ifEmpty { existing?.peerName.orEmpty() }
        val cleanPortrait = TiebaIMContentParser.cleanPortrait(peerPortrait).ifEmpty { existing?.peerPortrait.orEmpty() }
        val cv = ContentValues().apply {
            put("owner_uid", ownerUid)
            put("peer_uid", peerUid)
            put("peer_name", cleanName)
            put("peer_portrait", cleanPortrait)
            put("last_preview", existing?.lastPreview.orEmpty())
            put("last_time", existing?.lastTime ?: 0L)
            put("last_msg_id", existing?.lastMsgId ?: 0L)
            put("unread_count", existing?.unreadCount ?: 0)
            put("last_read_msg_id", existing?.lastReadMsgId ?: 0L)
            put("peer_read_msg_id", existing?.peerReadMsgId ?: 0L)
        }
        dbHelper.writableDatabase.insertWithOnConflict(
            "im_conversations", null, cv, SQLiteDatabase.CONFLICT_REPLACE
        )
        Unit
    }

    fun peerUidsNeedingProfileBackfill(ownerUid: String): List<Long> = synchronized(lock) {
        if (ownerUid.isEmpty()) return emptyList()
        val list = mutableListOf<Long>()
        dbHelper.readableDatabase.rawQuery(
            "SELECT peer_uid FROM im_conversations WHERE owner_uid = ? AND (peer_name = '' OR peer_portrait = '') LIMIT 20",
            arrayOf(ownerUid)
        ).use { c ->
            while (c.moveToNext()) list.add(c.getLong(0))
        }
        list
    }

    fun nextRecordId(ownerUid: String, peerUid: Long): Long = synchronized(lock) {
        val nowMs = System.currentTimeMillis()
        var maxRec = 0L
        dbHelper.readableDatabase.rawQuery(
            "SELECT COALESCE(MAX(record_id), 0) FROM im_messages WHERE owner_uid = ? AND peer_uid = ?",
            arrayOf(ownerUid, peerUid.toString())
        ).use { c ->
            if (c.moveToFirst()) maxRec = c.getLong(0)
        }
        maxOf(nowMs, maxRec + 1L)
    }

    fun upsertServerMessage(
        ownerUid: String,
        peerUid: Long,
        peerName: String,
        peerPortrait: String,
        senderUid: Long,
        isOutgoing: Boolean,
        msgId: Long,
        recordId: Long,
        msgType: Int,
        rawContent: String,
        duration: Int,
        link: String,
        createTime: Long,
        isActiveChat: Boolean,
    ): Boolean = synchronized(lock) {
        if (ownerUid.isEmpty() || peerUid <= 0 || msgId <= 0) return false
        val db = dbHelper.writableDatabase

        // 去重：按 msg_id 或同 record_id（乐观发送落地回显）匹配
        val alreadyExists = db.rawQuery(
            "SELECT local_id FROM im_messages WHERE owner_uid = ? AND msg_id = ? LIMIT 1",
            arrayOf(ownerUid, msgId.toString())
        ).use { it.moveToFirst() }
        if (alreadyExists) return false

        val parsed = TiebaIMContentParser.parse(msgType, rawContent, duration, link)
        val ts = if (createTime > 0) createTime else System.currentTimeMillis() / 1000L

        val matchedOptimisticId = if (isOutgoing && recordId > 0) {
            db.rawQuery(
                "SELECT local_id FROM im_messages WHERE owner_uid = ? AND peer_uid = ? AND record_id = ? AND is_outgoing = 1 LIMIT 1",
                arrayOf(ownerUid, peerUid.toString(), recordId.toString())
            ).use { if (it.moveToFirst()) it.getString(0) else null }
        } else null

        val localId = matchedOptimisticId ?: "srv_${ownerUid}_${msgId}"
        val cv = ContentValues().apply {
            put("local_id", localId)
            put("owner_uid", ownerUid)
            put("peer_uid", peerUid)
            put("msg_id", msgId)
            put("record_id", recordId)
            put("sender_uid", senderUid)
            put("is_outgoing", if (isOutgoing) 1 else 0)
            put("msg_type", msgType)
            put("raw_content", rawContent)
            put("display_text", parsed.displayText)
            put("image_url", parsed.imageUrl)
            put("big_image_url", parsed.bigImageUrl)
            put("image_width", parsed.imageWidth)
            put("image_height", parsed.imageHeight)
            put("local_image_path", "")
            put("create_time", ts)
            put("send_state", TiebaDMSendState.SENT.code)
            put("error_message", "")
        }
        db.insertWithOnConflict("im_messages", null, cv, SQLiteDatabase.CONFLICT_REPLACE)

        val existing = conversation(ownerUid, peerUid)
        val nextName = peerName.trim().ifEmpty { existing?.peerName.orEmpty() }
        val nextPortrait = TiebaIMContentParser.cleanPortrait(peerPortrait).ifEmpty { existing?.peerPortrait.orEmpty() }
        val isNewer = existing == null || ts > existing.lastTime || msgId >= existing.lastMsgId
        val nextLastPreview = if (isNewer) parsed.previewSummary else existing!!.lastPreview
        val nextLastTime = maxOf(ts, existing?.lastTime ?: 0L)
        val nextLastMsgId = maxOf(msgId, existing?.lastMsgId ?: 0L)
        val prevReadId = existing?.lastReadMsgId ?: 0L
        val nextReadId = if (isOutgoing || isActiveChat) maxOf(prevReadId, msgId) else prevReadId
        val nextUnread = when {
            isOutgoing -> existing?.unreadCount ?: 0
            isActiveChat -> 0
            msgId > prevReadId -> (existing?.unreadCount ?: 0) + 1
            else -> existing?.unreadCount ?: 0
        }

        val convCv = ContentValues().apply {
            put("owner_uid", ownerUid)
            put("peer_uid", peerUid)
            put("peer_name", nextName)
            put("peer_portrait", nextPortrait)
            put("last_preview", nextLastPreview)
            put("last_time", nextLastTime)
            put("last_msg_id", nextLastMsgId)
            put("unread_count", nextUnread)
            put("last_read_msg_id", nextReadId)
            put("peer_read_msg_id", existing?.peerReadMsgId ?: 0L)
        }
        db.insertWithOnConflict("im_conversations", null, convCv, SQLiteDatabase.CONFLICT_REPLACE)
        true
    }

    fun insertOptimisticMessage(
        ownerUid: String,
        peerUid: Long,
        peerName: String,
        peerPortrait: String,
        senderUid: Long,
        recordId: Long,
        msgType: Int,
        rawContent: String,
        displayText: String,
        localImagePath: String = "",
        imageWidth: Int = 0,
        imageHeight: Int = 0,
    ): TiebaDMMessage = synchronized(lock) {
        val localId = "loc_${UUID.randomUUID()}"
        val nowSec = System.currentTimeMillis() / 1000L
        val msg = TiebaDMMessage(
            localId = localId,
            ownerUid = ownerUid,
            peerUid = peerUid,
            msgId = 0L,
            recordId = recordId,
            senderUid = senderUid,
            isOutgoing = true,
            msgType = msgType,
            rawContent = rawContent,
            displayText = displayText,
            imageUrl = "",
            bigImageUrl = "",
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            localImagePath = localImagePath,
            createTime = nowSec,
            sendState = TiebaDMSendState.SENDING,
            errorMessage = "",
        )
        val cv = ContentValues().apply {
            put("local_id", msg.localId)
            put("owner_uid", msg.ownerUid)
            put("peer_uid", msg.peerUid)
            put("msg_id", 0L)
            put("record_id", msg.recordId)
            put("sender_uid", msg.senderUid)
            put("is_outgoing", 1)
            put("msg_type", msg.msgType)
            put("raw_content", msg.rawContent)
            put("display_text", msg.displayText)
            put("image_url", "")
            put("big_image_url", "")
            put("image_width", msg.imageWidth)
            put("image_height", msg.imageHeight)
            put("local_image_path", msg.localImagePath)
            put("create_time", msg.createTime)
            put("send_state", TiebaDMSendState.SENDING.code)
            put("error_message", "")
        }
        dbHelper.writableDatabase.insertWithOnConflict("im_messages", null, cv, SQLiteDatabase.CONFLICT_REPLACE)

        val existing = conversation(ownerUid, peerUid)
        val convCv = ContentValues().apply {
            put("owner_uid", ownerUid)
            put("peer_uid", peerUid)
            put("peer_name", peerName.trim().ifEmpty { existing?.peerName.orEmpty() })
            put("peer_portrait", TiebaIMContentParser.cleanPortrait(peerPortrait).ifEmpty { existing?.peerPortrait.orEmpty() })
            put("last_preview", msg.previewSummary)
            put("last_time", maxOf(nowSec, existing?.lastTime ?: 0L))
            put("last_msg_id", existing?.lastMsgId ?: 0L)
            put("unread_count", existing?.unreadCount ?: 0)
            put("last_read_msg_id", existing?.lastReadMsgId ?: 0L)
            put("peer_read_msg_id", existing?.peerReadMsgId ?: 0L)
        }
        dbHelper.writableDatabase.insertWithOnConflict("im_conversations", null, convCv, SQLiteDatabase.CONFLICT_REPLACE)
        msg
    }

    fun markOptimisticSending(localId: String, recordId: Long) = synchronized(lock) {
        val cv = ContentValues().apply {
            put("record_id", recordId)
            put("send_state", TiebaDMSendState.SENDING.code)
            put("error_message", "")
        }
        dbHelper.writableDatabase.update("im_messages", cv, "local_id = ?", arrayOf(localId))
    }

    fun markOptimisticSent(
        localId: String,
        ownerUid: String,
        peerUid: Long,
        msgId: Long,
        recordId: Long,
        rawContent: String? = null,
        imageUrl: String? = null,
        bigImageUrl: String? = null,
        width: Int? = null,
        height: Int? = null,
    ): Unit = synchronized(lock) {
        val cv = ContentValues().apply {
            put("msg_id", msgId)
            put("record_id", recordId)
            put("send_state", TiebaDMSendState.SENT.code)
            put("error_message", "")
            if (rawContent != null) put("raw_content", rawContent)
            if (imageUrl != null) put("image_url", imageUrl)
            if (bigImageUrl != null) put("big_image_url", bigImageUrl)
            if (width != null) put("image_width", width)
            if (height != null) put("image_height", height)
        }
        dbHelper.writableDatabase.update("im_messages", cv, "local_id = ?", arrayOf(localId))

        val existing = conversation(ownerUid, peerUid) ?: return
        val convCv = ContentValues().apply {
            put("last_msg_id", maxOf(msgId, existing.lastMsgId))
            put("last_read_msg_id", maxOf(msgId, existing.lastReadMsgId))
        }
        dbHelper.writableDatabase.update(
            "im_conversations",
            convCv,
            "owner_uid = ? AND peer_uid = ?",
            arrayOf(ownerUid, peerUid.toString())
        )
        Unit
    }

    fun markOptimisticFailed(localId: String, errorMessage: String): Unit = synchronized(lock) {
        val cv = ContentValues().apply {
            put("send_state", TiebaDMSendState.FAILED.code)
            put("error_message", errorMessage)
        }
        dbHelper.writableDatabase.update("im_messages", cv, "local_id = ?", arrayOf(localId))
        Unit
    }

    fun markConversationRead(ownerUid: String, peerUid: Long): Long = synchronized(lock) {
        val existing = conversation(ownerUid, peerUid) ?: return 0L
        val targetMsgId = maxOf(existing.lastMsgId, existing.lastReadMsgId)
        val cv = ContentValues().apply {
            put("unread_count", 0)
            put("last_read_msg_id", targetMsgId)
        }
        dbHelper.writableDatabase.update(
            "im_conversations",
            cv,
            "owner_uid = ? AND peer_uid = ?",
            arrayOf(ownerUid, peerUid.toString())
        )
        targetMsgId
    }

    fun updatePeerReadReceipt(ownerUid: String, peerUid: Long, readMsgId: Long): Unit = synchronized(lock) {
        if (ownerUid.isEmpty() || peerUid <= 0 || readMsgId <= 0) return
        val existing = conversation(ownerUid, peerUid) ?: return
        if (readMsgId <= existing.peerReadMsgId) return
        val cv = ContentValues().apply {
            put("peer_read_msg_id", readMsgId)
        }
        dbHelper.writableDatabase.update(
            "im_conversations",
            cv,
            "owner_uid = ? AND peer_uid = ?",
            arrayOf(ownerUid, peerUid.toString())
        )
        Unit
    }

    fun deleteConversation(ownerUid: String, peerUid: Long): Unit = synchronized(lock) {
        if (ownerUid.isEmpty() || peerUid <= 0) return
        val args = arrayOf(ownerUid, peerUid.toString())
        dbHelper.writableDatabase.delete("im_messages", "owner_uid = ? AND peer_uid = ?", args)
        dbHelper.writableDatabase.delete("im_conversations", "owner_uid = ? AND peer_uid = ?", args)
        Unit
    }
}
