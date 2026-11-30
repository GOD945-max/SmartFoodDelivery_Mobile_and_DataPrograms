package com.group.smartfood.data.api

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.group.smartfood.utils.AppConfig
import com.group.smartfood.utils.SessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import java.io.IOException
import java.util.UUID
import kotlin.math.roundToLong

/**
 * Coroutine-friendly customer API repository wrapping OrderApi (ApiService / RetrofitClient).
 * Matches origin/develop backend contracts in auth_menu.controller.js and order_report.controller.js.
 */
class CustomerApiRepository(
    private val baseUrl: String = AppConfig.BASE_URL,
    private val jwtProvider: () -> String = { "" }
) {
    constructor(sessionManager: SessionManager, baseUrl: String = AppConfig.BASE_URL) :
        this(baseUrl = baseUrl, jwtProvider = { sessionManager.getJwtToken() })

    private fun api(overrideJwt: String? = null): ApiService {
        val token = overrideJwt ?: jwtProvider()
        return RetrofitClient.create(baseUrl, token)
    }

    suspend fun login(username: String, password: String): ApiResult<AuthSessionResult> =
        withContext(Dispatchers.IO) {
            val payload = JsonObject().apply {
                addProperty("username", username.trim())
                addProperty("password", password)
            }
            executeCall(
                call = { api("").login(payload.toJsonRequestBody()) },
                parser = { body -> parseAuthSession(body) }
            )
        }

    suspend fun register(
        username: String,
        password: String,
        fullName: String,
        phone: String? = null
    ): ApiResult<AuthSessionResult> = withContext(Dispatchers.IO) {
        val payload = JsonObject().apply {
            addProperty("username", username.trim())
            addProperty("password", password)
            addProperty("full_name", fullName.trim())
            val cleanedPhone = phone?.trim()
            if (!cleanedPhone.isNullOrEmpty()) {
                addProperty("phone", cleanedPhone)
            }
        }
        executeCall(
            call = { api("").register(payload.toJsonRequestBody()) },
            parser = { body -> parseAuthSession(body) }
        )
    }

    suspend fun getRestaurants(
        lat: Double? = AppConfig.DEFAULT_LAT,
        lng: Double? = AppConfig.DEFAULT_LNG,
        search: String? = null,
        allowOfflineFallback: Boolean = true
    ): ApiResult<List<RestaurantDto>> = withContext(Dispatchers.IO) {
        // Backend requires BOTH lat and lng when either is supplied
        val sendLat = if (lat != null && lng != null) lat else null
        val sendLng = if (lat != null && lng != null) lng else null
        val cleanSearch = search?.trim()?.takeIf { it.isNotEmpty() }

        executeCall(
            call = { api().restaurants(sendLat, sendLng, cleanSearch) },
            parser = { body -> parseRestaurants(body) },
            offlineFallback = if (allowOfflineFallback) {
                { SeedFallbackData.getRestaurants(sendLat, sendLng, cleanSearch) }
            } else {
                null
            }
        )
    }

    suspend fun getMenu(
        restaurantId: Int,
        allowOfflineFallback: Boolean = true
    ): ApiResult<MenuResponseDto> = withContext(Dispatchers.IO) {
        executeCall(
            call = { api().menu(restaurantId) },
            parser = { body -> parseMenuResponse(body) },
            offlineFallback = if (allowOfflineFallback) {
                { SeedFallbackData.getMenu(restaurantId) }
            } else {
                null
            }
        )
    }

    suspend fun suggestVouchers(
        restaurantId: Int,
        subtotal: Long,
        shippingFee: Long = 15000L,
        allowOfflineFallback: Boolean = true
    ): ApiResult<List<VoucherSuggestDto>> = withContext(Dispatchers.IO) {
        executeCall(
            call = { api().vouchers(restaurantId, subtotal.coerceAtLeast(0L), shippingFee.coerceAtLeast(0L)) },
            parser = { body -> parseVouchers(body) },
            offlineFallback = if (allowOfflineFallback) {
                { SeedFallbackData.suggestVouchers(restaurantId, subtotal, shippingFee) }
            } else {
                null
            }
        )
    }

    /**
     * Submits POST /api/orders. Never uses offline fallback so real P0001 HTTP 400 errors
     * (out-of-stock / voucher exhausted) are surfaced verbatim to the user.
     */
    suspend fun createOrder(
        request: CreateOrderRequest,
        idempotencyKey: String = UUID.randomUUID().toString()
    ): ApiResult<OrderDto> = withContext(Dispatchers.IO) {
        val bodyJson = buildCreateOrderJsonString(request)
        executeCall(
            call = { api().create(bodyJson.toRequestBody(JSON_MEDIA_TYPE), idempotencyKey) },
            parser = { body -> parseOrderEnvelope(body) },
            offlineFallback = null
        )
    }

    suspend fun getCustomerOrders(
        customerId: Int,
        limit: Int = 50,
        offset: Int = 0
    ): ApiResult<List<OrderDto>> = withContext(Dispatchers.IO) {
        executeCall(
            call = { api().customerOrders(customerId, limit, offset) },
            parser = { body -> parseCustomerOrders(body) },
            offlineFallback = null
        )
    }

    suspend fun getOrderDetail(orderId: Int): ApiResult<OrderDto> = withContext(Dispatchers.IO) {
        executeCall(
            call = { api().details(orderId.toString()) },
            parser = { body -> parseOrderEnvelope(body) },
            offlineFallback = null
        )
    }

    suspend fun cancelOrder(
        orderId: Int,
        reason: String = "Khách hàng hủy đơn"
    ): ApiResult<String> = withContext(Dispatchers.IO) {
        val payload = JsonObject().apply {
            addProperty("reason", reason.trim().ifBlank { "Khách hàng hủy đơn" })
        }
        executeCall(
            call = { api().cancel(orderId.toString(), payload.toJsonRequestBody()) },
            parser = { body ->
                val obj = parseObjectOrNull(body)
                obj?.optString("message")?.takeIf { it.isNotBlank() }
                    ?: "Đã hủy đơn, tồn kho và voucher đã được hoàn lại"
            },
            offlineFallback = null
        )
    }

    private fun <T> executeCall(
        call: () -> retrofit2.Call<ResponseBody>,
        parser: (String) -> T,
        offlineFallback: (() -> T?)? = null
    ): ApiResult<T> {
        return try {
            val response: Response<ResponseBody> = call().execute()
            if (response.isSuccessful) {
                val raw = response.body()?.string().orEmpty()
                ApiResult.Success(parser(raw), fromOfflineFallback = false)
            } else {
                val errRaw = response.errorBody()?.string()
                val msg = parseErrorMessage(errRaw, response.code())
                ApiResult.Error(httpCode = response.code(), message = msg)
            }
        } catch (ioe: IOException) {
            val fallback = offlineFallback?.invoke()
            if (fallback != null) {
                ApiResult.Success(fallback, fromOfflineFallback = true)
            } else {
                ApiResult.Error(
                    httpCode = 0,
                    message = "Không thể kết nối máy chủ (${ioe.localizedMessage ?: "mất mạng"})"
                )
            }
        } catch (ex: Exception) {
            ApiResult.Error(
                httpCode = -1,
                message = ex.message ?: "Lỗi xử lý dữ liệu từ máy chủ"
            )
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private fun JsonObject.toJsonRequestBody(): RequestBody =
            toString().toRequestBody(JSON_MEDIA_TYPE)

        fun parseErrorMessage(errorBody: String?, httpCode: Int): String {
            val obj = parseObjectOrNull(errorBody)
            val serverMsg = obj?.optString("message")?.takeIf { it.isNotBlank() }
                ?: obj?.optString("error")?.takeIf { it.isNotBlank() }
            if (serverMsg != null) return serverMsg
            return when (httpCode) {
                400 -> "Yêu cầu không hợp lệ (HTTP 400)"
                401 -> "Phiên đăng nhập hết hạn hoặc sai thông tin (HTTP 401)"
                403 -> "Bạn không có quyền thực hiện thao tác này (HTTP 403)"
                404 -> "Không tìm thấy dữ liệu yêu cầu (HTTP 404)"
                409 -> "Dữ liệu bị trùng hoặc xung đột trạng thái (HTTP 409)"
                in 500..599 -> "Lỗi máy chủ nội bộ (HTTP $httpCode)"
                else -> "Lỗi HTTP $httpCode"
            }
        }

        fun parseAuthSession(rawJson: String): AuthSessionResult {
            val root = JsonParser.parseString(rawJson).asJsonObject
            val userObj = root.optObject("user") ?: root
            val token = root.optString("token").orEmpty()
            val userId = root.optInt("user_id") ?: userObj.optInt("id") ?: 0
            val role = (root.optString("role") ?: userObj.optString("role")).orEmpty().uppercase()
            val restaurantId = root.optNullableInt("restaurant_id") ?: userObj.optNullableInt("restaurant_id")

            val profile = UserProfile(
                id = userObj.optInt("id") ?: userId,
                username = userObj.optString("username").orEmpty(),
                fullName = userObj.optString("full_name").orEmpty(),
                phone = userObj.optString("phone"),
                role = role,
                restaurantId = restaurantId,
                loyaltyPoints = userObj.optInt("loyalty_points") ?: 0,
                memberTier = userObj.optString("member_tier") ?: "SILVER"
            )
            return AuthSessionResult(
                token = token,
                userId = userId,
                role = role,
                restaurantId = restaurantId,
                user = profile
            )
        }

        /**
         * Parses GET /api/restaurants which returns a bare JSONArray (or {"data": [...]} defensively).
         */
        fun parseRestaurants(rawJson: String): List<RestaurantDto> {
            val array = parseRootArray(rawJson)
            return array.mapNotNull { elem ->
                if (!elem.isJsonObject) return@mapNotNull null
                val o = elem.asJsonObject
                RestaurantDto(
                    id = o.optInt("id") ?: return@mapNotNull null,
                    name = o.optString("name").orEmpty(),
                    address = o.optString("address").orEmpty(),
                    latitude = o.optDouble("latitude") ?: AppConfig.DEFAULT_LAT,
                    longitude = o.optDouble("longitude") ?: AppConfig.DEFAULT_LNG,
                    openTime = o.optString("open_time"),
                    closeTime = o.optString("close_time"),
                    brandName = o.optString("brand_name").orEmpty(),
                    coverImageUrl = o.optString("cover_image_url"),
                    rating = o.optDouble("rating") ?: 4.8,
                    isFreeship = o.optBoolean("is_freeship") ?: false,
                    prepTimeMinutes = o.optInt("prep_time_minutes") ?: 15,
                    distanceKm = o.optDouble("distance_km")
                )
            }
        }

        fun parseMenuResponse(rawJson: String): MenuResponseDto {
            val root = JsonParser.parseString(rawJson).asJsonObject
            val restaurantId = root.optInt("restaurant_id") ?: 0
            val catArray = root.optArray("categories") ?: JsonArray()
            val categories = catArray.mapNotNull { cElem ->
                if (!cElem.isJsonObject) return@mapNotNull null
                val c = cElem.asJsonObject
                val itemsArray = c.optArray("items") ?: JsonArray()
                val items = itemsArray.mapNotNull { iElem ->
                    if (!iElem.isJsonObject) return@mapNotNull null
                    parseMenuItem(iElem.asJsonObject)
                }
                MenuCategoryDto(
                    id = c.optInt("id") ?: 0,
                    name = c.optString("name").orEmpty(),
                    displayOrder = c.optInt("display_order") ?: 0,
                    items = items
                )
            }.sortedBy { it.displayOrder }
            return MenuResponseDto(restaurantId = restaurantId, categories = categories)
        }

        fun parseMenuItem(o: JsonObject): MenuItemDto {
            val tags = o.optArray("dietary_tags")
                ?.mapNotNull { el -> if (el.isJsonPrimitive) el.asString else null }
                ?: emptyList()
            val optionsEl = o.get("options_config")
            val optionsJson = when {
                optionsEl == null || optionsEl.isJsonNull -> null
                optionsEl.isJsonPrimitive -> optionsEl.asString
                else -> optionsEl.toString()
            }
            return MenuItemDto(
                id = o.optInt("id") ?: o.optInt("item_id") ?: 0,
                name = o.optString("name") ?: o.optString("item_name").orEmpty(),
                description = o.optString("description").orEmpty(),
                price = o.optMoneyLong("price"),
                stockQuantity = o.optInt("stock_quantity") ?: 0,
                isAvailable = o.optBoolean("is_available") ?: true,
                calories = o.optInt("calories") ?: 0,
                dietaryTags = tags,
                imageUrl = o.optString("image_url"),
                optionsConfigJson = optionsJson
            )
        }

        /**
         * Parses GET /api/vouchers/suggest which returns a bare JSONArray of fn_suggest_best_voucher rows.
         */
        fun parseVouchers(rawJson: String): List<VoucherSuggestDto> {
            val array = parseRootArray(rawJson)
            return array.mapNotNull { elem ->
                if (!elem.isJsonObject) return@mapNotNull null
                val o = elem.asJsonObject
                VoucherSuggestDto(
                    voucherId = o.optInt("voucher_id") ?: o.optInt("id") ?: 0,
                    code = o.optString("code").orEmpty(),
                    voucherType = o.optString("voucher_type") ?: "DISCOUNT",
                    discountPercent = o.optInt("discount_percent") ?: 0,
                    maxDiscountAmount = o.optMoneyLong("max_discount_amount"),
                    minOrderAmount = o.optMoneyLong("min_order_amount"),
                    remainingUses = o.optInt("remaining_uses") ?: 0,
                    isEligible = o.optBoolean("is_eligible") ?: false,
                    estimatedSaving = o.optMoneyLong("estimated_saving"),
                    note = o.optString("note").orEmpty()
                )
            }
        }

        fun buildCreateOrderJsonString(request: CreateOrderRequest): String {
            val normalizedPayment = when (request.paymentMethod.trim().uppercase()) {
                "VIETQR" -> "VIETQR"
                else -> "COD"
            }
            val root = JsonObject().apply {
                addProperty("restaurant_id", request.restaurantId)
                val voucher = request.voucherCode?.trim()
                if (!voucher.isNullOrEmpty()) {
                    addProperty("voucher_code", voucher)
                }
                addProperty("delivery_address", request.deliveryAddress.trim())
                addProperty("delivery_lat", request.deliveryLat)
                addProperty("delivery_lng", request.deliveryLng)
                addProperty("payment_method", normalizedPayment)
                addProperty("take_utensils", request.takeUtensils)
                addProperty("is_group_order", request.isGroupOrder)
                val splitJson = request.groupBillSplitJson?.trim()
                if (!splitJson.isNullOrEmpty()) {
                    val parsedSplit = runCatching { JsonParser.parseString(splitJson) }.getOrNull()
                    if (parsedSplit != null && parsedSplit.isJsonObject) {
                        add("group_bill_split", parsedSplit.asJsonObject)
                    }
                }
                val itemsArr = JsonArray()
                request.items.forEach { item ->
                    val itemObj = JsonObject().apply {
                        addProperty("item_id", item.itemId)
                        addProperty("quantity", item.quantity.coerceIn(1, 99))
                        addProperty("extra_price", item.extraPrice.coerceAtLeast(0L))
                        val optStr = item.selectedOptionsJson?.trim()
                        if (!optStr.isNullOrEmpty()) {
                            val parsedOpt = runCatching { JsonParser.parseString(optStr) }.getOrNull()
                            if (parsedOpt != null && parsedOpt.isJsonObject) {
                                add("selected_options", parsedOpt.asJsonObject)
                            }
                        }
                        val note = item.kitchenNote?.trim()
                        if (!note.isNullOrEmpty()) {
                            addProperty("kitchen_note", note.take(500))
                        }
                        val member = item.groupMemberName?.trim()
                        if (!member.isNullOrEmpty()) {
                            addProperty("group_member_name", member.take(100))
                        }
                    }
                    itemsArr.add(itemObj)
                }
                add("items", itemsArr)
            }
            return root.toString()
        }

        fun parseOrderEnvelope(rawJson: String): OrderDto {
            val root = JsonParser.parseString(rawJson).asJsonObject
            val orderObj = root.optObject("data") ?: root
            return parseOrderObject(orderObj)
        }

        fun parseCustomerOrders(rawJson: String): List<OrderDto> {
            val element = JsonParser.parseString(rawJson)
            val arr = when {
                element.isJsonArray -> element.asJsonArray
                element.isJsonObject -> element.asJsonObject.optArray("data") ?: JsonArray()
                else -> JsonArray()
            }
            return arr.mapNotNull { elem ->
                if (elem.isJsonObject) parseOrderObject(elem.asJsonObject) else null
            }
        }

        fun parseOrderObject(o: JsonObject): OrderDto {
            val itemsArr = o.optArray("items") ?: JsonArray()
            val items = itemsArr.mapNotNull { elem ->
                if (!elem.isJsonObject) return@mapNotNull null
                val it = elem.asJsonObject
                val optsEl = it.get("selected_options")
                val optsJson = when {
                    optsEl == null || optsEl.isJsonNull -> null
                    optsEl.isJsonPrimitive -> optsEl.asString
                    else -> optsEl.toString()
                }
                OrderItemDto(
                    id = it.optInt("id") ?: 0,
                    orderId = it.optInt("order_id") ?: o.optInt("id") ?: 0,
                    itemId = it.optInt("item_id") ?: 0,
                    name = it.optString("name").orEmpty(),
                    quantity = it.optInt("quantity") ?: 1,
                    unitPrice = it.optMoneyLong("unit_price"),
                    subtotal = it.optMoneyLong("subtotal"),
                    selectedOptionsJson = optsJson,
                    kitchenNote = it.optString("kitchen_note"),
                    groupMemberName = it.optString("group_member_name")
                )
            }

            val logsArr = o.optArray("audit_logs") ?: JsonArray()
            val logs = logsArr.mapNotNull { elem ->
                if (!elem.isJsonObject) return@mapNotNull null
                val lg = elem.asJsonObject
                AuditLogDto(
                    id = lg.optInt("id") ?: 0,
                    orderId = lg.optInt("order_id") ?: o.optInt("id") ?: 0,
                    oldStatus = lg.optString("old_status"),
                    newStatus = lg.optString("new_status").orEmpty(),
                    changedByUserId = lg.optNullableInt("changed_by_user_id"),
                    note = lg.optString("note"),
                    changedAt = lg.optString("changed_at")
                )
            }

            return OrderDto(
                id = o.optInt("id") ?: 0,
                customerId = o.optInt("customer_id") ?: 0,
                restaurantId = o.optInt("restaurant_id") ?: 0,
                shipperId = o.optNullableInt("shipper_id"),
                orderStatus = o.optString("order_status").orEmpty().uppercase(),
                subtotal = o.optMoneyLong("subtotal"),
                shippingFee = o.optMoneyLong("shipping_fee"),
                discountAmount = o.optMoneyLong("discount_amount"),
                totalAmount = o.optMoneyLong("total_amount"),
                qrVerifyToken = o.optString("qr_verify_token").orEmpty(),
                deliveryAddress = o.optString("delivery_address").orEmpty(),
                deliveryLat = o.optDouble("delivery_lat") ?: AppConfig.DEFAULT_LAT,
                deliveryLng = o.optDouble("delivery_lng") ?: AppConfig.DEFAULT_LNG,
                createdAt = o.optString("created_at"),
                customerName = o.optString("customer_name"),
                customerPhone = o.optString("customer_phone"),
                items = items,
                auditLogs = logs
            )
        }

        private fun parseRootArray(rawJson: String): JsonArray {
            val trimmed = rawJson.trim()
            if (trimmed.isEmpty()) return JsonArray()
            val elem = JsonParser.parseString(trimmed)
            return when {
                elem.isJsonArray -> elem.asJsonArray
                elem.isJsonObject -> elem.asJsonObject.optArray("data") ?: JsonArray()
                else -> JsonArray()
            }
        }

        private fun parseObjectOrNull(rawJson: String?): JsonObject? {
            if (rawJson.isNullOrBlank()) return null
            return runCatching {
                val elem = JsonParser.parseString(rawJson)
                if (elem.isJsonObject) elem.asJsonObject else null
            }.getOrNull()
        }

        private fun JsonObject.optElement(key: String): JsonElement? {
            val el = get(key) ?: return null
            return if (el.isJsonNull) null else el
        }

        private fun JsonObject.optObject(key: String): JsonObject? =
            optElement(key)?.takeIf { it.isJsonObject }?.asJsonObject

        private fun JsonObject.optArray(key: String): JsonArray? =
            optElement(key)?.takeIf { it.isJsonArray }?.asJsonArray

        private fun JsonObject.optString(key: String): String? =
            optElement(key)?.takeIf { it.isJsonPrimitive }?.asString

        private fun JsonObject.optInt(key: String): Int? =
            optElement(key)?.takeIf { it.isJsonPrimitive }?.let { prim ->
                runCatching { prim.asDouble.toInt() }.getOrNull()
            }

        private fun JsonObject.optNullableInt(key: String): Int? = optInt(key)

        private fun JsonObject.optDouble(key: String): Double? =
            optElement(key)?.takeIf { it.isJsonPrimitive }?.let { prim ->
                runCatching { prim.asDouble }.getOrNull()
            }

        private fun JsonObject.optBoolean(key: String): Boolean? =
            optElement(key)?.takeIf { it.isJsonPrimitive }?.let { prim ->
                runCatching { prim.asBoolean }.getOrNull()
            }

        private fun JsonObject.optMoneyLong(key: String): Long {
            val el = optElement(key) ?: return 0L
            if (!el.isJsonPrimitive) return 0L
            val str = el.asString.trim()
            if (str.isEmpty()) return 0L
            return runCatching { str.toBigDecimal().toDouble().roundToLong() }.getOrDefault(0L)
        }
    }
}
