package com.group.smartfood.utils

import android.os.Handler
import android.os.Looper
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.socket.client.Ack
import io.socket.client.IO
import io.socket.client.Socket
import org.json.JSONObject
import java.net.URI
import kotlin.math.roundToLong

data class GroupMemberDto(
    val userId: Int,
    val name: String
)

data class GroupCartLineDto(
    val lineId: String,
    val userId: Int,
    val itemId: Int,
    val quantity: Int,
    val extraPrice: Long,
    val selectedOptionsJson: String?,
    val kitchenNote: String?,
    val groupMemberName: String
)

data class GroupRoomSnapshot(
    val roomCode: String,
    val restaurantId: Int,
    val hostUserId: Int,
    val members: List<GroupMemberDto>,
    val items: List<GroupCartLineDto>,
    val totalQuantity: Int
)

data class OrderStatusEvent(
    val orderId: Int,
    val oldStatus: String?,
    val newStatus: String,
    val reason: String?,
    val changedAt: String?
)

data class ShipperLocationEvent(
    val orderId: Int,
    val lat: Double,
    val lng: Double,
    val updatedAt: String?
)

/**
 * Customer-side Socket.IO client matching server.js and realtime.js on origin/develop.
 * Authenticates via IO.Options.auth = { token: jwt }; server auto-joins customer_<id>.
 * Note: SocketManager.kt is reserved for TV5.
 */
class CustomerSocketClient(
    private val baseUrl: String = AppConfig.BASE_URL,
    private val jwt: String
) {
    private var socket: Socket? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private var groupCartListener: ((GroupRoomSnapshot) -> Unit)? = null
    private var orderStatusListener: ((OrderStatusEvent) -> Unit)? = null
    private var shipperLocationListener: ((ShipperLocationEvent) -> Unit)? = null

    fun connect(
        onConnected: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) {
        if (jwt.isBlank()) {
            postMain { onError?.invoke("Thiếu JWT token để kết nối realtime") }
            return
        }
        val existing = socket
        if (existing != null && existing.connected()) {
            postMain { onConnected?.invoke() }
            return
        }

        disconnect()

        try {
            val parsed = URI(baseUrl)
            val rootUri = URI(parsed.scheme, null, parsed.host, parsed.port, null, null, null)
            val options = IO.Options.builder()
                .setForceNew(true)
                .setReconnection(true)
                .setAuth(mapOf("token" to jwt))
                .build()

            val created = IO.socket(rootUri, options)
            created.on(Socket.EVENT_CONNECT) {
                postMain { onConnected?.invoke() }
            }
            created.on(Socket.EVENT_CONNECT_ERROR) { args ->
                val raw = args.firstOrNull()?.toString() ?: "Không thể kết nối Socket.IO"
                postMain { onError?.invoke(raw) }
            }
            created.on(EVENT_GROUP_CART_UPDATED) { args ->
                val raw = args.firstOrNull()?.toString() ?: return@on
                val snapshot = parseGroupRoomSnapshot(raw) ?: return@on
                postMain { groupCartListener?.invoke(snapshot) }
            }
            created.on(EVENT_ORDER_STATUS_CHANGED) { args ->
                val raw = args.firstOrNull()?.toString() ?: return@on
                val event = parseOrderStatusEvent(raw) ?: return@on
                postMain { orderStatusListener?.invoke(event) }
            }
            created.on(EVENT_SHIPPER_LOCATION_CHANGED) { args ->
                val raw = args.firstOrNull()?.toString() ?: return@on
                val event = parseShipperLocationEvent(raw) ?: return@on
                postMain { shipperLocationListener?.invoke(event) }
            }

            socket = created
            created.connect()
        } catch (ex: Exception) {
            postMain { onError?.invoke(ex.message ?: "Lỗi khởi tạo Socket.IO") }
        }
    }

    fun isConnected(): Boolean = socket?.connected() == true

    fun disconnect() {
        socket?.off()
        socket?.disconnect()
        socket = null
    }

    fun onGroupCartUpdated(listener: (GroupRoomSnapshot) -> Unit) {
        groupCartListener = listener
    }

    fun onOrderStatusChanged(listener: (OrderStatusEvent) -> Unit) {
        orderStatusListener = listener
    }

    fun onShipperLocationChanged(listener: (ShipperLocationEvent) -> Unit) {
        shipperLocationListener = listener
    }

    fun createGroupRoom(
        restaurantId: Int,
        displayName: String,
        onResult: (success: Boolean, snapshot: GroupRoomSnapshot?, errorMessage: String?) -> Unit
    ) {
        val active = socket
        if (active == null || !active.connected()) {
            postMain { onResult(false, null, "Chưa kết nối máy chủ realtime") }
            return
        }
        val payload = JSONObject().apply {
            put("restaurant_id", restaurantId)
            put("display_name", displayName.trim())
        }
        active.emit(EVENT_CREATE_GROUP_ROOM, arrayOf(payload), Ack { args ->
            val raw = args.firstOrNull()?.toString()
            val ackObj = parseJsonObject(raw)
            val ok = ackObj?.optBoolean("success") == true
            if (ok && raw != null) {
                val snapshot = parseGroupRoomSnapshot(raw)
                postMain { onResult(snapshot != null, snapshot, if (snapshot == null) "Dữ liệu phòng không hợp lệ" else null) }
            } else {
                val msg = ackObj?.optString("message") ?: "Không thể tạo phòng đặt nhóm"
                postMain { onResult(false, null, msg) }
            }
        })
    }

    fun joinGroupRoom(
        roomCode: String,
        displayName: String,
        onResult: (success: Boolean, snapshot: GroupRoomSnapshot?, errorMessage: String?) -> Unit
    ) {
        val active = socket
        if (active == null || !active.connected()) {
            postMain { onResult(false, null, "Chưa kết nối máy chủ realtime") }
            return
        }
        val payload = JSONObject().apply {
            put("room_code", roomCode.trim().uppercase())
            put("display_name", displayName.trim())
        }
        active.emit(EVENT_JOIN_GROUP_ROOM, arrayOf(payload), Ack { args ->
            val raw = args.firstOrNull()?.toString()
            val ackObj = parseJsonObject(raw)
            val ok = ackObj?.optBoolean("success") == true
            if (ok && raw != null) {
                val snapshot = parseGroupRoomSnapshot(raw)
                postMain { onResult(snapshot != null, snapshot, if (snapshot == null) "Dữ liệu phòng không hợp lệ" else null) }
            } else {
                val msg = ackObj?.optString("message") ?: "Không thể tham gia phòng đặt nhóm"
                postMain { onResult(false, null, msg) }
            }
        })
    }

    fun groupAddItem(
        roomCode: String,
        itemId: Int,
        quantity: Int,
        extraPrice: Long = 0L,
        selectedOptionsJson: String? = null,
        kitchenNote: String? = null,
        onResult: (success: Boolean, lineId: String?, errorMessage: String?) -> Unit
    ) {
        val active = socket
        if (active == null || !active.connected()) {
            postMain { onResult(false, null, "Chưa kết nối máy chủ realtime") }
            return
        }
        val itemObj = JSONObject().apply {
            put("item_id", itemId)
            put("quantity", quantity.coerceIn(1, 99))
            put("extra_price", extraPrice.coerceAtLeast(0L))
            val optStr = selectedOptionsJson?.trim()
            if (!optStr.isNullOrEmpty()) {
                runCatching { JSONObject(optStr) }.getOrNull()?.let { put("selected_options", it) }
            }
            val note = kitchenNote?.trim()
            if (!note.isNullOrEmpty()) {
                put("kitchen_note", note.take(500))
            }
        }
        val payload = JSONObject().apply {
            put("room_code", roomCode.trim().uppercase())
            put("item", itemObj)
        }
        active.emit(EVENT_GROUP_ADD_ITEM, arrayOf(payload), Ack { args ->
            val raw = args.firstOrNull()?.toString()
            val ackObj = parseJsonObject(raw)
            val ok = ackObj?.optBoolean("success") == true
            if (ok) {
                postMain { onResult(true, ackObj?.optString("line_id"), null) }
            } else {
                postMain { onResult(false, null, ackObj?.optString("message") ?: "Không thể thêm món vào giỏ nhóm") }
            }
        })
    }

    fun groupRemoveItem(
        roomCode: String,
        lineId: String,
        onResult: (success: Boolean, errorMessage: String?) -> Unit
    ) {
        val active = socket
        if (active == null || !active.connected()) {
            postMain { onResult(false, "Chưa kết nối máy chủ realtime") }
            return
        }
        val payload = JSONObject().apply {
            put("room_code", roomCode.trim().uppercase())
            put("line_id", lineId)
        }
        active.emit(EVENT_GROUP_REMOVE_ITEM, arrayOf(payload), Ack { args ->
            val raw = args.firstOrNull()?.toString()
            val ackObj = parseJsonObject(raw)
            val ok = ackObj?.optBoolean("success") == true
            if (ok) {
                postMain { onResult(true, null) }
            } else {
                postMain { onResult(false, ackObj?.optString("message") ?: "Không thể xóa món khỏi giỏ nhóm") }
            }
        })
    }

    private fun postMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    companion object {
        const val EVENT_CREATE_GROUP_ROOM = "create_group_room"
        const val EVENT_JOIN_GROUP_ROOM = "join_group_room"
        const val EVENT_GROUP_ADD_ITEM = "group_add_item"
        const val EVENT_GROUP_REMOVE_ITEM = "group_remove_item"
        const val EVENT_GROUP_CART_UPDATED = "GROUP_CART_UPDATED"
        const val EVENT_ORDER_STATUS_CHANGED = "ORDER_STATUS_CHANGED"
        const val EVENT_SHIPPER_LOCATION_CHANGED = "SHIPPER_LOCATION_CHANGED"

        fun parseGroupRoomSnapshot(rawJson: String): GroupRoomSnapshot? {
            val obj = parseJsonObject(rawJson) ?: return null
            val roomCode = obj.optString("room_code")?.takeIf { it.isNotBlank() } ?: return null
            val restaurantId = obj.optInt("restaurant_id") ?: 0
            val hostUserId = obj.optInt("host_user_id") ?: 0

            val members = (obj.optArray("members") ?: JsonArray()).mapNotNull { elem ->
                if (!elem.isJsonObject) return@mapNotNull null
                val m = elem.asJsonObject
                GroupMemberDto(
                    userId = m.optInt("user_id") ?: 0,
                    name = m.optString("name").orEmpty()
                )
            }

            val items = (obj.optArray("items") ?: JsonArray()).mapNotNull { elem ->
                if (!elem.isJsonObject) return@mapNotNull null
                val it = elem.asJsonObject
                val optEl = it.get("selected_options")
                val optStr = when {
                    optEl == null || optEl.isJsonNull -> null
                    optEl.isJsonPrimitive -> optEl.asString
                    else -> optEl.toString()
                }
                GroupCartLineDto(
                    lineId = it.optString("line_id").orEmpty(),
                    userId = it.optInt("user_id") ?: 0,
                    itemId = it.optInt("item_id") ?: 0,
                    quantity = it.optInt("quantity") ?: 1,
                    extraPrice = it.optDouble("extra_price")?.roundToLong() ?: 0L,
                    selectedOptionsJson = optStr,
                    kitchenNote = it.optString("kitchen_note"),
                    groupMemberName = it.optString("group_member_name").orEmpty()
                )
            }

            val totalQty = obj.optInt("total_quantity") ?: items.sumOf { it.quantity }
            return GroupRoomSnapshot(
                roomCode = roomCode,
                restaurantId = restaurantId,
                hostUserId = hostUserId,
                members = members,
                items = items,
                totalQuantity = totalQty
            )
        }

        fun parseOrderStatusEvent(rawJson: String): OrderStatusEvent? {
            val obj = parseJsonObject(rawJson) ?: return null
            val orderId = obj.optInt("order_id") ?: return null
            val newStatus = obj.optString("new_status")?.takeIf { it.isNotBlank() } ?: return null
            return OrderStatusEvent(
                orderId = orderId,
                oldStatus = obj.optString("old_status"),
                newStatus = newStatus.uppercase(),
                reason = obj.optString("reason"),
                changedAt = obj.optString("changed_at")
            )
        }

        fun parseShipperLocationEvent(rawJson: String): ShipperLocationEvent? {
            val obj = parseJsonObject(rawJson) ?: return null
            val orderId = obj.optInt("order_id") ?: return null
            val lat = obj.optDouble("lat") ?: return null
            val lng = obj.optDouble("lng") ?: return null
            if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
            return ShipperLocationEvent(
                orderId = orderId,
                lat = lat,
                lng = lng,
                updatedAt = obj.optString("updated_at")
            )
        }

        private fun parseJsonObject(rawJson: String?): JsonObject? {
            if (rawJson.isNullOrBlank()) return null
            return runCatching {
                val el = JsonParser.parseString(rawJson)
                if (el.isJsonObject) el.asJsonObject else null
            }.getOrNull()
        }

        private fun JsonObject.optElement(key: String): JsonElement? {
            val el = get(key) ?: return null
            return if (el.isJsonNull) null else el
        }

        private fun JsonObject.optArray(key: String): JsonArray? =
            optElement(key)?.takeIf { it.isJsonArray }?.asJsonArray

        private fun JsonObject.optString(key: String): String? =
            optElement(key)?.takeIf { it.isJsonPrimitive }?.asString

        private fun JsonObject.optInt(key: String): Int? =
            optElement(key)?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asDouble.toInt() }.getOrNull() }

        private fun JsonObject.optDouble(key: String): Double? =
            optElement(key)?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asDouble }.getOrNull() }

        private fun JsonObject.optBoolean(key: String): Boolean? =
            optElement(key)?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asBoolean }.getOrNull() }
    }
}
