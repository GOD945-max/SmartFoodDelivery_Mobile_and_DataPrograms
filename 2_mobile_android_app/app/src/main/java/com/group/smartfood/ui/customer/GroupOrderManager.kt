package com.group.smartfood.ui.customer

import android.os.Handler
import android.os.Looper
import com.google.gson.JsonParser
import com.group.smartfood.data.api.MenuItemDto
import com.group.smartfood.data.api.OrderRequestItem
import com.group.smartfood.data.api.SeedFallbackData
import com.group.smartfood.utils.AppConfig
import com.group.smartfood.utils.CustomerSocketClient
import com.group.smartfood.utils.GroupMemberDto
import com.group.smartfood.utils.GroupMemberLine
import com.group.smartfood.utils.GroupRoomSnapshot
import java.util.UUID
import kotlin.random.Random

data class GroupMemberOrder(
    val lineId: String,
    val userId: Int = 0,
    val itemId: Int,
    val memberName: String,
    val itemName: String,
    val unitPrice: Long,
    val extraPrice: Long = 0L,
    val quantity: Int = 1,
    val selectedOptionsJson: String? = null,
    val optionsSummary: String = "",
    val kitchenNote: String? = null,
    val isHost: Boolean = false
) {
    val effectiveUnitPrice: Long
        get() = unitPrice + extraPrice

    val lineTotal: Long
        get() = (unitPrice + extraPrice) * quantity
}

object GroupOrderManager {
    const val PAYMENT_SELF_PAY = "Self-pay"
    const val PAYMENT_HOST_PAYS = "Host pays all"

    private val defaultRestaurant = SeedFallbackData.getRestaurantById(1)
    private val mainHandler = Handler(Looper.getMainLooper())

    var roomCode: String = ""
    var roomName: String = "Nhóm Ăn Trưa"
    var restaurantId: Int = defaultRestaurant?.id ?: 1
    var restaurantName: String = defaultRestaurant?.name ?: "Highlands Coffee - Phố Đi Bộ Nguyễn Huệ"
    var isFreeship: Boolean = defaultRestaurant?.isFreeship ?: true
    var paymentMode: String = PAYMENT_SELF_PAY
    var cutoffTime: String = "12:30"
    var hostUserId: Int = 0
    var isRealtimeSynced: Boolean = false

    val members: MutableList<GroupMemberDto> = mutableListOf()
    val memberOrders: MutableList<GroupMemberOrder> = mutableListOf()
    private val menuCache: MutableMap<Int, MenuItemDto> = mutableMapOf()

    private var socketClient: CustomerSocketClient? = null
    private var activeJwt: String = ""
    private val changeListeners = mutableSetOf<() -> Unit>()
    private var demoCounter: Int = 0

    private val demoFriendNames = listOf(
        "Minh Anh",
        "Hoàng Nam",
        "Thảo Vy",
        "Đức Huy",
        "Ngọc Linh"
    )

    fun addChangeListener(listener: () -> Unit) {
        changeListeners.add(listener)
    }

    fun removeChangeListener(listener: () -> Unit) {
        changeListeners.remove(listener)
    }

    private fun notifyChanged() {
        val snapshotListeners = changeListeners.toList()
        if (Looper.myLooper() == Looper.getMainLooper()) {
            snapshotListeners.forEach { it.invoke() }
        } else {
            mainHandler.post { snapshotListeners.forEach { it.invoke() } }
        }
    }

    fun cacheMenuItems(items: List<MenuItemDto>) {
        items.forEach { menuCache[it.id] = it }
    }

    fun isSocketConnected(): Boolean = socketClient?.isConnected() == true

    fun ensureSocketConnected(
        jwt: String,
        onConnected: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (jwt.isBlank()) {
            onError("Bạn cần đăng nhập để kết nối phòng nhóm realtime")
            return
        }
        val existing = socketClient
        if (existing != null && existing.isConnected() && activeJwt == jwt) {
            onConnected()
            return
        }

        existing?.disconnect()
        activeJwt = jwt
        val client = CustomerSocketClient(AppConfig.BASE_URL, jwt)
        client.onGroupCartUpdated { snapshot ->
            if (roomCode.isBlank() || snapshot.roomCode.equals(roomCode, ignoreCase = true)) {
                applySnapshot(snapshot)
            }
        }
        socketClient = client

        var settled = false
        val timeoutRunnable = Runnable {
            if (!settled) {
                settled = true
                onError("Hết thời gian kết nối máy chủ realtime")
            }
        }
        mainHandler.postDelayed(timeoutRunnable, 3500L)

        client.connect(
            onConnected = {
                if (!settled) {
                    settled = true
                    mainHandler.removeCallbacks(timeoutRunnable)
                    onConnected()
                }
            },
            onError = { err ->
                if (!settled) {
                    settled = true
                    mainHandler.removeCallbacks(timeoutRunnable)
                    onError(err)
                }
            }
        )
    }

    fun createRoom(
        restaurantId: Int,
        restaurantName: String,
        isFreeship: Boolean,
        roomName: String,
        paymentMode: String,
        cutoffTime: String,
        displayName: String,
        currentUserId: Int,
        jwt: String,
        onResult: (roomCode: String, isRealtime: Boolean, notice: String?) -> Unit
    ) {
        this.restaurantId = restaurantId
        this.restaurantName = restaurantName
        this.isFreeship = isFreeship
        this.roomName = roomName.trim().ifBlank { "Nhóm Ăn Trưa" }
        this.paymentMode = paymentMode
        this.cutoffTime = cutoffTime
        this.memberOrders.clear()
        this.members.clear()
        this.demoCounter = 0

        val safeDisplayName = displayName.trim().ifBlank { "Chủ phòng" }

        if (jwt.isBlank()) {
            val fallbackCode = generateSixCharCode()
            initOfflineRoom(fallbackCode, currentUserId, safeDisplayName)
            onResult(fallbackCode, false, "Đang tạo phòng ở chế độ nội bộ (chưa đăng nhập)")
            return
        }

        ensureSocketConnected(
            jwt = jwt,
            onConnected = {
                val client = socketClient
                if (client == null || !client.isConnected()) {
                    val fallbackCode = generateSixCharCode()
                    initOfflineRoom(fallbackCode, currentUserId, safeDisplayName)
                    onResult(fallbackCode, false, "Không kết nối được realtime — dùng mã phòng nội bộ")
                    return@ensureSocketConnected
                }
                client.createGroupRoom(restaurantId, safeDisplayName) { success, snapshot, errorMessage ->
                    if (success && snapshot != null) {
                        this.isRealtimeSynced = true
                        applySnapshot(snapshot)
                        onResult(snapshot.roomCode, true, null)
                    } else {
                        val fallbackCode = generateSixCharCode()
                        initOfflineRoom(fallbackCode, currentUserId, safeDisplayName)
                        onResult(
                            fallbackCode,
                            false,
                            errorMessage ?: "Không thể kết nối phòng realtime — chuyển chế độ nội bộ"
                        )
                    }
                }
            },
            onError = { err ->
                val fallbackCode = generateSixCharCode()
                initOfflineRoom(fallbackCode, currentUserId, safeDisplayName)
                onResult(fallbackCode, false, "$err — chuyển chế độ nội bộ")
            }
        )
    }

    fun joinRoom(
        code: String,
        displayName: String,
        jwt: String,
        onResult: (success: Boolean, errorMessage: String?) -> Unit
    ) {
        val cleanCode = code.trim().uppercase()
        if (cleanCode.isBlank()) {
            onResult(false, "Vui lòng nhập mã phòng")
            return
        }
        val safeDisplayName = displayName.trim().ifBlank { "Thành viên" }

        ensureSocketConnected(
            jwt = jwt,
            onConnected = {
                val client = socketClient
                if (client == null || !client.isConnected()) {
                    onResult(false, "Chưa kết nối máy chủ realtime")
                    return@ensureSocketConnected
                }
                client.joinGroupRoom(cleanCode, safeDisplayName) { success, snapshot, errorMessage ->
                    if (success && snapshot != null) {
                        this.isRealtimeSynced = true
                        this.roomName = "Phòng nhóm ${snapshot.roomCode}"
                        val seedRestaurant = SeedFallbackData.getRestaurantById(snapshot.restaurantId)
                        if (seedRestaurant != null) {
                            this.restaurantName = seedRestaurant.name
                            this.isFreeship = seedRestaurant.isFreeship
                        }
                        applySnapshot(snapshot)
                        onResult(true, null)
                    } else {
                        onResult(false, errorMessage ?: "Không tìm thấy phòng $cleanCode")
                    }
                }
            },
            onError = { err ->
                onResult(false, err)
            }
        )
    }

    private fun initOfflineRoom(code: String, currentUserId: Int, displayName: String) {
        this.roomCode = code
        this.hostUserId = currentUserId
        this.isRealtimeSynced = false
        this.members.clear()
        this.members.add(GroupMemberDto(userId = currentUserId, name = displayName))
        this.memberOrders.clear()
        notifyChanged()
    }

    fun applySnapshot(snapshot: GroupRoomSnapshot) {
        this.roomCode = snapshot.roomCode
        if (snapshot.restaurantId > 0) {
            this.restaurantId = snapshot.restaurantId
            SeedFallbackData.getRestaurantById(snapshot.restaurantId)?.let { r ->
                if (this.restaurantName.isBlank() || SeedFallbackData.restaurants.none { it.name == this.restaurantName }) {
                    this.restaurantName = r.name
                }
                this.isFreeship = r.isFreeship
            }
        }
        this.hostUserId = snapshot.hostUserId
        this.members.clear()
        this.members.addAll(snapshot.members)

        val preservedDemoOrders = this.memberOrders.filter { it.lineId.startsWith("demo_") }
        val mapped = snapshot.items.map { line ->
            val menuItem = menuCache[line.itemId]
                ?: SeedFallbackData.allItems().firstOrNull { it.id == line.itemId }
            GroupMemberOrder(
                lineId = line.lineId.ifBlank { "srv_${UUID.randomUUID()}" },
                userId = line.userId,
                itemId = line.itemId,
                memberName = line.groupMemberName.ifBlank { "Thành viên" },
                itemName = menuItem?.name ?: "Món #${line.itemId}",
                unitPrice = menuItem?.price ?: 0L,
                extraPrice = line.extraPrice,
                quantity = line.quantity.coerceAtLeast(1),
                selectedOptionsJson = line.selectedOptionsJson,
                optionsSummary = formatOptionsSummary(line.selectedOptionsJson),
                kitchenNote = line.kitchenNote,
                isHost = snapshot.hostUserId > 0 && line.userId == snapshot.hostUserId
            )
        }
        this.memberOrders.clear()
        this.memberOrders.addAll(mapped)
        this.memberOrders.addAll(preservedDemoOrders)
        notifyChanged()
    }

    fun addItemToGroup(
        itemId: Int,
        itemName: String,
        unitPrice: Long,
        extraPrice: Long,
        quantity: Int,
        selectedOptionsJson: String?,
        optionsSummary: String,
        kitchenNote: String?,
        memberName: String,
        currentUserId: Int,
        onComplete: (syncedRealtime: Boolean, errorMessage: String?) -> Unit = { _, _ -> }
    ) {
        val safeQty = quantity.coerceIn(1, 99)
        val safeMember = memberName.trim().ifBlank { "Thành viên" }
        val isHostMember = (hostUserId > 0 && currentUserId == hostUserId) ||
            (members.isNotEmpty() && members.first().name == safeMember)

        if (members.none { it.name.equals(safeMember, ignoreCase = true) }) {
            members.add(GroupMemberDto(userId = currentUserId, name = safeMember))
        }

        val client = socketClient
        if (isRealtimeSynced && client != null && client.isConnected() && roomCode.isNotBlank()) {
            client.groupAddItem(
                roomCode = roomCode,
                itemId = itemId,
                quantity = safeQty,
                extraPrice = extraPrice,
                selectedOptionsJson = selectedOptionsJson,
                kitchenNote = kitchenNote
            ) { success, lineId, errorMessage ->
                if (success) {
                    val resolvedLineId = lineId ?: "srv_${UUID.randomUUID()}"
                    if (memberOrders.none { it.lineId == resolvedLineId }) {
                        memberOrders.add(
                            GroupMemberOrder(
                                lineId = resolvedLineId,
                                userId = currentUserId,
                                itemId = itemId,
                                memberName = safeMember,
                                itemName = itemName,
                                unitPrice = unitPrice,
                                extraPrice = extraPrice,
                                quantity = safeQty,
                                selectedOptionsJson = selectedOptionsJson,
                                optionsSummary = optionsSummary,
                                kitchenNote = kitchenNote,
                                isHost = isHostMember
                            )
                        )
                        notifyChanged()
                    }
                    onComplete(true, null)
                } else {
                    addLocalOrderLine(
                        currentUserId,
                        itemId,
                        safeMember,
                        itemName,
                        unitPrice,
                        extraPrice,
                        safeQty,
                        selectedOptionsJson,
                        optionsSummary,
                        kitchenNote,
                        isHostMember
                    )
                    onComplete(false, errorMessage)
                }
            }
        } else {
            addLocalOrderLine(
                currentUserId,
                itemId,
                safeMember,
                itemName,
                unitPrice,
                extraPrice,
                safeQty,
                selectedOptionsJson,
                optionsSummary,
                kitchenNote,
                isHostMember
            )
            onComplete(false, null)
        }
    }

    private fun addLocalOrderLine(
        userId: Int,
        itemId: Int,
        memberName: String,
        itemName: String,
        unitPrice: Long,
        extraPrice: Long,
        quantity: Int,
        selectedOptionsJson: String?,
        optionsSummary: String,
        kitchenNote: String?,
        isHost: Boolean
    ) {
        memberOrders.add(
            GroupMemberOrder(
                lineId = "local_${UUID.randomUUID()}",
                userId = userId,
                itemId = itemId,
                memberName = memberName,
                itemName = itemName,
                unitPrice = unitPrice,
                extraPrice = extraPrice,
                quantity = quantity,
                selectedOptionsJson = selectedOptionsJson,
                optionsSummary = optionsSummary,
                kitchenNote = kitchenNote,
                isHost = isHost
            )
        )
        notifyChanged()
    }

    fun removeOrderLine(
        lineId: String,
        onResult: (Boolean, String?) -> Unit = { _, _ -> }
    ) {
        val client = socketClient
        val isLocalOnly = lineId.startsWith("local_") || lineId.startsWith("demo_")
        if (!isLocalOnly && isRealtimeSynced && client != null && client.isConnected() && roomCode.isNotBlank()) {
            client.groupRemoveItem(roomCode, lineId) { success, err ->
                if (success) {
                    memberOrders.removeAll { it.lineId == lineId }
                    notifyChanged()
                }
                onResult(success, err)
            }
        } else {
            val removed = memberOrders.removeAll { it.lineId == lineId }
            if (removed) notifyChanged()
            onResult(removed, if (removed) null else "Không tìm thấy món cần xóa")
        }
    }

    /**
     * Single-device demo helper using real available menu items from the active restaurant.
     */
    fun addDemoFriendOrder(availableMenuItems: List<MenuItemDto>): GroupMemberOrder? {
        val pool = availableMenuItems.filter { !it.isSoldOut && it.stockQuantity > 1 }
            .ifEmpty { availableMenuItems.filter { !it.isSoldOut } }
            .ifEmpty {
                SeedFallbackData.getMenu(restaurantId)?.allItems?.filter { !it.isSoldOut }.orEmpty()
            }
        if (pool.isEmpty()) return null

        val friendName = demoFriendNames[demoCounter % demoFriendNames.size]
        val chosenItem = pool[demoCounter % pool.size]
        demoCounter++

        if (members.none { it.name.equals(friendName, ignoreCase = true) }) {
            members.add(GroupMemberDto(userId = 0, name = friendName))
        }

        val order = GroupMemberOrder(
            lineId = "demo_${UUID.randomUUID()}",
            userId = 0,
            itemId = chosenItem.id,
            memberName = friendName,
            itemName = chosenItem.name,
            unitPrice = chosenItem.price,
            extraPrice = 0L,
            quantity = 1,
            selectedOptionsJson = null,
            optionsSummary = "Mặc định của quán",
            kitchenNote = null,
            isHost = false
        )
        memberOrders.add(order)
        notifyChanged()
        return order
    }

    fun getTotalAmount(): Long = memberOrders.sumOf { it.lineTotal }

    fun getTotalQuantity(): Int = memberOrders.sumOf { it.quantity }

    fun getUniqueMemberNames(): List<String> {
        val ordered = LinkedHashSet<String>()
        members.forEach { if (it.name.isNotBlank()) ordered.add(it.name.trim()) }
        memberOrders.forEach { if (it.memberName.isNotBlank()) ordered.add(it.memberName.trim()) }
        return ordered.toList()
    }

    fun toGroupMemberLines(): List<GroupMemberLine> = memberOrders.map { order ->
        GroupMemberLine(
            memberName = order.memberName,
            itemName = order.itemName,
            amount = order.lineTotal,
            quantity = order.quantity
        )
    }

    fun toOrderRequestItems(): List<OrderRequestItem> = memberOrders.map { order ->
        OrderRequestItem(
            itemId = order.itemId,
            quantity = order.quantity.coerceIn(1, 99),
            extraPrice = order.extraPrice.coerceAtLeast(0L),
            selectedOptionsJson = order.selectedOptionsJson?.takeIf { it.isNotBlank() },
            kitchenNote = order.kitchenNote?.takeIf { it.isNotBlank() },
            groupMemberName = order.memberName.takeIf { it.isNotBlank() }
        )
    }

    fun clearAfterOrder() {
        memberOrders.clear()
        members.clear()
        roomCode = ""
        isRealtimeSynced = false
        socketClient?.disconnect()
        socketClient = null
        notifyChanged()
    }

    fun generateSixCharCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString(6) {
            repeat(6) { append(chars[Random.nextInt(chars.length)]) }
        }
    }

    fun formatOptionsSummary(optionsJson: String?): String {
        if (optionsJson.isNullOrBlank()) return ""
        return runCatching {
            val obj = JsonParser.parseString(optionsJson).asJsonObject
            val parts = mutableListOf<String>()
            for ((_, value) in obj.entrySet()) {
                when {
                    value.isJsonPrimitive -> {
                        val text = value.asString.trim()
                        if (text.isNotEmpty()) parts.add(text)
                    }
                    value.isJsonArray -> {
                        val list = value.asJsonArray
                            .mapNotNull { el -> if (el.isJsonPrimitive) el.asString.trim() else null }
                            .filter { it.isNotEmpty() }
                        if (list.isNotEmpty()) parts.add(list.joinToString(", "))
                    }
                }
            }
            parts.joinToString(" • ")
        }.getOrDefault("")
    }
}
