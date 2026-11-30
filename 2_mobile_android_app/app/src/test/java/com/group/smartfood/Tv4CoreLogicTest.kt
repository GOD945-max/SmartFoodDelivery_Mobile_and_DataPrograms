package com.group.smartfood

import com.google.gson.JsonParser
import com.group.smartfood.data.api.CreateOrderRequest
import com.group.smartfood.data.api.CustomerApiRepository
import com.group.smartfood.data.api.OrderRequestItem
import com.group.smartfood.data.api.SeedFallbackData
import com.group.smartfood.data.local_room.CartItemEntity
import com.group.smartfood.data.local_room.CartRepository
import com.group.smartfood.utils.CustomerSocketClient
import com.group.smartfood.utils.GroupMemberLine
import com.group.smartfood.utils.GroupSplitCalculator
import com.group.smartfood.utils.SplitMode
import com.group.smartfood.utils.UiFormatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Tv4CoreLogicTest {

    // -------------------------------------------------------------------------
    // GroupSplitCalculator tests
    // -------------------------------------------------------------------------

    @Test
    fun `split equal reconciles rounding remainder so sum equals grandTotal`() {
        val lines = listOf(
            GroupMemberLine("Trung", "Trà Sen Vàng", 49000L, 1),
            GroupMemberLine("Lan", "Phin Sữa Đá", 35000L, 1),
            GroupMemberLine("Minh", "Trà Thạch Đào", 49000L, 1)
        )
        // Subtotal = 133000, shipping = 15000, discount = 48000 -> grandTotal = 100000
        val summary = GroupSplitCalculator.calculate(
            lines = lines,
            shippingFee = 15000L,
            discountAmount = 48000L,
            mode = SplitMode.SPLIT_EQUAL,
            paidMembers = setOf("Trung"),
            roomCode = "AB12CD"
        )

        assertEquals(133000L, summary.itemsSubtotal)
        assertEquals(100000L, summary.grandTotal)
        assertEquals(3, summary.memberShares.size)
        assertEquals(100000L, summary.memberShares.sumOf { it.finalPayable })
        assertEquals(33334L, summary.memberShares[0].finalPayable)
        assertEquals(33333L, summary.memberShares[1].finalPayable)
        assertEquals(33333L, summary.memberShares[2].finalPayable)
        assertTrue(summary.memberShares[0].isPaid)
        assertFalse(summary.memberShares[1].isPaid)

        val jsonObj = JsonParser.parseString(summary.toGroupBillSplitJsonString()).asJsonObject
        assertEquals("SPLIT_EQUAL", jsonObj.get("mode").asString)
        assertEquals("AB12CD", jsonObj.get("room_code").asString)
        assertEquals(100000L, jsonObj.get("grand_total").asLong)
        assertEquals(3, jsonObj.getAsJsonArray("members").size())
    }

    @Test
    fun `split by item handles proportional discount, shipping remainder, and zero-item member`() {
        val lines = listOf(
            GroupMemberLine("Trung", "Trà Sen Vàng", 49000L, 1),
            GroupMemberLine("Lan", "Phin Sữa Đá", 35000L, 1),
            GroupMemberLine("Minh", "Freeze Matcha", 59000L, 1)
        )
        // Subtotal = 143000, shipping = 10000 (not divisible by 3), discount = 20000 -> grandTotal = 133000
        val summary = GroupSplitCalculator.calculate(
            lines = lines,
            allMemberNames = listOf("Trung", "Lan", "Minh", "Khách Xem"),
            shippingFee = 10000L,
            discountAmount = 20000L,
            mode = SplitMode.BY_ITEM
        )

        assertEquals(143000L, summary.itemsSubtotal)
        assertEquals(133000L, summary.grandTotal)
        assertEquals(4, summary.memberShares.size)
        assertEquals(133000L, summary.memberShares.sumOf { it.finalPayable })

        val spectator = summary.memberShares.first { it.memberName == "Khách Xem" }
        assertEquals(0L, spectator.itemsSubtotal)
        assertEquals(0L, spectator.shippingShare)
        assertEquals(0L, spectator.finalPayable)

        // Shipping distributed across the 3 active members: 3334 + 3333 + 3333 = 10000
        assertEquals(10000L, summary.memberShares.sumOf { it.shippingShare })
        assertEquals(20000L, summary.memberShares.sumOf { it.discountShare })
    }

    @Test
    fun `split clamps grandTotal to zero when discount exceeds subtotal plus shipping`() {
        val lines = listOf(
            GroupMemberLine("Trung", "Chả Trứng", 15000L, 1),
            GroupMemberLine("Lan", "Canh Khổ Qua", 20000L, 1)
        )
        val summary = GroupSplitCalculator.calculate(
            lines = lines,
            shippingFee = 15000L,
            discountAmount = 100000L,
            mode = SplitMode.BY_ITEM
        )

        assertEquals(0L, summary.grandTotal)
        assertEquals(0L, summary.memberShares.sumOf { it.finalPayable })
        assertTrue(summary.memberShares.all { it.finalPayable == 0L })
    }

    // -------------------------------------------------------------------------
    // UiFormatters tests
    // -------------------------------------------------------------------------

    @Test
    fun `formatVnd and parseVndToLong handle Vietnamese currency format`() {
        assertEquals("49.000 đ", UiFormatters.formatVnd(49000L))
        assertEquals("0 đ", UiFormatters.formatVnd(0L))
        assertEquals("1.254.000 đ", UiFormatters.formatVnd(1254000L))
        assertEquals("-15.000 đ", UiFormatters.formatVnd(-15000L))

        assertEquals(49000L, UiFormatters.parseVndToLong("49.000 đ"))
        assertEquals(180000L, UiFormatters.parseVndToLong("180,000 VNĐ"))
        assertEquals(-15000L, UiFormatters.parseVndToLong("-15.000 đ"))
        assertEquals(0L, UiFormatters.parseVndToLong("   "))
        assertEquals(0L, UiFormatters.parseVndToLong(null))
    }

    @Test
    fun `order status helpers normalize legacy aliases and return steps and cancellability`() {
        assertEquals("ACCEPTED", UiFormatters.normalizeOrderStatus("CONFIRMED"))
        assertEquals("COOKING", UiFormatters.normalizeOrderStatus("preparing"))
        assertEquals("Chờ quán xác nhận", UiFormatters.orderStatusLabel("PENDING"))
        assertEquals("Đã hoàn tất", UiFormatters.orderStatusLabel("COMPLETED"))

        assertEquals(0, UiFormatters.orderStatusStepIndex("PENDING"))
        assertEquals(1, UiFormatters.orderStatusStepIndex("ACCEPTED"))
        assertEquals(2, UiFormatters.orderStatusStepIndex("COOKING"))
        assertEquals(3, UiFormatters.orderStatusStepIndex("DELIVERING"))
        assertEquals(4, UiFormatters.orderStatusStepIndex("COMPLETED"))
        assertEquals(-1, UiFormatters.orderStatusStepIndex("CANCELLED"))

        assertTrue(UiFormatters.isOrderCancellable("PENDING"))
        assertTrue(UiFormatters.isOrderCancellable("ACCEPTED"))
        assertFalse(UiFormatters.isOrderCancellable("COOKING"))
        assertFalse(UiFormatters.isOrderCancellable("DELIVERING"))
        assertFalse(UiFormatters.isOrderCancellable("COMPLETED"))
        assertEquals("29/11 14:30", UiFormatters.formatShortTimestamp("2026-11-29T14:30:00.000Z"))
    }

    @Test
    fun `encodeOrderQrMatrix generates 400x400 QR matrix`() {
        val matrix = UiFormatters.encodeOrderQrMatrix("FF_QR_DEMO00000001", 400)
        assertEquals(400, matrix.width)
        assertEquals(400, matrix.height)
        var darkCount = 0
        for (x in 0 until matrix.width) {
            for (y in 0 until matrix.height) {
                if (matrix.get(x, y)) darkCount++
            }
        }
        assertTrue(darkCount > 1000)
        assertTrue(darkCount < 400 * 400)
    }

    // -------------------------------------------------------------------------
    // CustomerApiRepository JSON parsing & serialization tests
    // -------------------------------------------------------------------------

    @Test
    fun `parseAuthSession parses login response with nested user profile`() {
        val json = """
            {
              "success": true,
              "token": "eyJhbGciOiJIUzI1NiJ9.payload.sig",
              "user_id": 1,
              "id": 1,
              "username": "khach_trung",
              "full_name": "Nguyễn Quốc Trung",
              "phone": "0901234561",
              "role": "CUSTOMER",
              "restaurant_id": null,
              "loyalty_points": 1250,
              "member_tier": "GOLD",
              "user": {
                "id": 1,
                "username": "khach_trung",
                "full_name": "Nguyễn Quốc Trung",
                "phone": "0901234561",
                "role": "CUSTOMER",
                "restaurant_id": null,
                "loyalty_points": 1250,
                "member_tier": "GOLD"
              }
            }
        """.trimIndent()

        val session = CustomerApiRepository.parseAuthSession(json)
        assertEquals("eyJhbGciOiJIUzI1NiJ9.payload.sig", session.token)
        assertEquals(1, session.userId)
        assertEquals("CUSTOMER", session.role)
        assertNull(session.restaurantId)
        assertEquals("khach_trung", session.user.username)
        assertEquals(1250, session.user.loyaltyPoints)
        assertEquals("GOLD", session.user.memberTier)
    }

    @Test
    fun `parseRestaurants parses bare JSONArray from GET api restaurants`() {
        val raw = """
            [
              {
                "id": 1,
                "name": "Highlands Coffee - Phố Đi Bộ Nguyễn Huệ",
                "address": "75 Nguyễn Huệ, Quận 1, TP.HCM",
                "latitude": 10.7738,
                "longitude": 106.7041,
                "brand_name": "Highlands Coffee",
                "cover_image_url": "https://example.com/highlands.jpg",
                "rating": 4.85,
                "is_freeship": true,
                "prep_time_minutes": 10,
                "distance_km": 1.29
              }
            ]
        """.trimIndent()

        val list = CustomerApiRepository.parseRestaurants(raw)
        assertEquals(1, list.size)
        assertEquals(1, list[0].id)
        assertEquals("Highlands Coffee", list[0].brandName)
        assertTrue(list[0].isFreeship)
        assertEquals(1.29, list[0].distanceKm ?: 0.0, 0.001)
    }

    @Test
    fun `parseMenuResponse parses categories, dietary_tags, stock and options_config`() {
        val raw = """
            {
              "restaurant_id": 1,
              "categories": [
                {
                  "id": 1,
                  "name": "Trà Trái Cây & Trà Sen Vàng",
                  "display_order": 1,
                  "items": [
                    {
                      "id": 1,
                      "name": "Trà Sen Vàng (Đặc Biệt)",
                      "description": "Tồn kho = 1",
                      "price": 49000,
                      "stock_quantity": 1,
                      "image_url": "https://example.com/sen.jpg",
                      "is_available": true,
                      "calories": 240,
                      "dietary_tags": ["Best Seller", "Ít đường"],
                      "options_config": {"sizes":[{"name":"S","extra":0},{"name":"M","extra":6000}]}
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val menu = CustomerApiRepository.parseMenuResponse(raw)
        assertEquals(1, menu.restaurantId)
        assertEquals(1, menu.categories.size)
        val item = menu.allItems.first()
        assertEquals(1, item.id)
        assertEquals(49000L, item.price)
        assertEquals(1, item.stockQuantity)
        assertTrue(item.isLowStock)
        assertFalse(item.isSoldOut)
        assertEquals(listOf("Best Seller", "Ít đường"), item.dietaryTags)
        assertNotNull(item.optionsConfigJson)
    }

    @Test
    fun `parseVouchers parses bare JSONArray from fn_suggest_best_voucher`() {
        val raw = """
            [
              {
                "voucher_id": 4,
                "code": "FLASH50_LAST1",
                "voucher_type": "DISCOUNT",
                "discount_percent": 50,
                "max_discount_amount": "60000.00",
                "min_order_amount": "80000.00",
                "remaining_uses": 1,
                "is_eligible": true,
                "estimated_saving": "49000.00",
                "note": "Còn đúng 1 lượt cuối"
              }
            ]
        """.trimIndent()

        val vouchers = CustomerApiRepository.parseVouchers(raw)
        assertEquals(1, vouchers.size)
        assertEquals("FLASH50_LAST1", vouchers[0].code)
        assertEquals(1, vouchers[0].remainingUses)
        assertEquals(49000L, vouchers[0].estimatedSaving)
        assertTrue(vouchers[0].isEligible)
    }

    @Test
    fun `parseCustomerOrders and parseErrorMessage handle decimal money strings and P0001 errors`() {
        val raw = """
            {
              "success": true,
              "data": [
                {
                  "id": 10,
                  "customer_id": 1,
                  "restaurant_id": 1,
                  "shipper_id": 8,
                  "order_status": "DELIVERING",
                  "subtotal": "133000.00",
                  "shipping_fee": "15000.00",
                  "discount_amount": "15000.00",
                  "total_amount": "133000.00",
                  "qr_verify_token": "FF_QR_DEMO00000010",
                  "delivery_address": "123 Nguyễn Thị Minh Khai, Quận 1",
                  "delivery_lat": 10.7756,
                  "delivery_lng": 106.6924,
                  "created_at": "2026-11-29T10:15:00.000Z",
                  "customer_name": "Nguyễn Quốc Trung",
                  "items": [
                    {
                      "id": 101,
                      "order_id": 10,
                      "item_id": 1,
                      "name": "Trà Sen Vàng (Đặc Biệt)",
                      "quantity": 1,
                      "unit_price": "49000.00",
                      "subtotal": "49000.00",
                      "kitchen_note": "Ít đá"
                    }
                  ],
                  "audit_logs": [
                    {
                      "id": 201,
                      "order_id": 10,
                      "old_status": "PENDING",
                      "new_status": "ACCEPTED",
                      "note": "Quán đã nhận đơn",
                      "changed_at": "2026-11-29T10:18:00.000Z"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val orders = CustomerApiRepository.parseCustomerOrders(raw)
        assertEquals(1, orders.size)
        val order = orders[0]
        assertEquals(10, order.id)
        assertEquals(133000L, order.totalAmount)
        assertEquals("FF_QR_DEMO00000010", order.qrVerifyToken)
        assertEquals(1, order.items.size)
        assertEquals(49000L, order.items[0].unitPrice)
        assertEquals(1, order.auditLogs.size)
        assertEquals("ACCEPTED", order.auditLogs[0].newStatus)

        val errMsg = CustomerApiRepository.parseErrorMessage(
            """{"success":false,"message":"Món Trà Sen Vàng đã hết tồn kho!"}""",
            400
        )
        assertEquals("Món Trà Sen Vàng đã hết tồn kho!", errMsg)
    }

    @Test
    fun `buildCreateOrderJsonString and buildTv5CartJson match backend and TV5 schemas`() {
        val request = CreateOrderRequest(
            restaurantId = 1,
            voucherCode = "HIGHLANDS30",
            deliveryAddress = "123 Nguyễn Thị Minh Khai, Quận 1",
            deliveryLat = 10.7756,
            deliveryLng = 106.6924,
            paymentMethod = "VIETQR",
            takeUtensils = true,
            isGroupOrder = true,
            groupBillSplitJson = """{"mode":"BY_ITEM","grand_total":98000}""",
            items = listOf(
                OrderRequestItem(
                    itemId = 1,
                    quantity = 1,
                    extraPrice = 6000L,
                    selectedOptionsJson = """{"size":"M"}""",
                    kitchenNote = "Ít đá",
                    groupMemberName = "Trung"
                )
            )
        )
        val orderJson = JsonParser.parseString(
            CustomerApiRepository.buildCreateOrderJsonString(request)
        ).asJsonObject
        assertEquals("VIETQR", orderJson.get("payment_method").asString)
        assertTrue(orderJson.get("group_bill_split").isJsonObject)
        assertEquals(1, orderJson.getAsJsonArray("items").size())

        val cartItems = listOf(
            CartItemEntity(
                id = 1L,
                itemId = 1,
                restaurantId = 1,
                restaurantName = "Highlands Coffee - Phố Đi Bộ Nguyễn Huệ",
                itemName = "Trà Sen Vàng (Đặc Biệt)",
                unitPrice = 49000L,
                extraPrice = 6000L,
                quantity = 2,
                selectedOptionsJson = """{"size":"M"}""",
                kitchenNote = "Ít đá"
            )
        )
        assertEquals(110000L, CartRepository.calculateSubtotal(cartItems))
        val tv5Json = JsonParser.parseString(
            CartRepository.buildTv5CartJson(
                items = cartItems,
                restaurantLat = 10.7738,
                restaurantLng = 106.7041,
                deliveryFee = 15000L,
                takeUtensils = true
            )
        ).asJsonObject
        assertEquals(1, tv5Json.get("restaurant_id").asInt)
        assertEquals(15000L, tv5Json.get("delivery_fee").asLong)
        assertTrue(tv5Json.get("take_utensils").asBoolean)
        val tv5Item = tv5Json.getAsJsonArray("items")[0].asJsonObject
        assertEquals(1, tv5Item.get("item_id").asInt)
        assertEquals(49000L, tv5Item.get("unit_price").asLong)
        assertEquals(6000.0, tv5Item.get("extra_price").asDouble, 0.001)
    }

    @Test
    fun `seedFallbackData matches 06_seed_data sql counts and race-condition item`() {
        assertEquals(4, SeedFallbackData.restaurants.size)
        assertEquals(20, SeedFallbackData.allItems().size)
        val item1 = SeedFallbackData.getMenu(1)!!.allItems.first { it.id == 1 }
        assertEquals("Trà Sen Vàng (Đặc Biệt)", item1.name)
        assertEquals(49000L, item1.price)
        assertEquals(1, item1.stockQuantity)

        val vouchers = SeedFallbackData.suggestVouchers(restaurantId = 1, subtotal = 120000L, shippingFee = 15000L)
        assertEquals(5, vouchers.size)
        val flash = vouchers.first { it.code == "FLASH50_LAST1" }
        assertEquals(1, flash.remainingUses)
        assertEquals(60000L, flash.estimatedSaving)
        assertTrue(flash.isEligible)
    }

    @Test
    fun `customerSocketClient parses group snapshot, order status, and shipper location events`() {
        val snapshot = CustomerSocketClient.parseGroupRoomSnapshot(
            """
            {
              "room_code": "HK72MP",
              "restaurant_id": 1,
              "host_user_id": 1,
              "members": [{"user_id": 1, "name": "Trung"}, {"user_id": 2, "name": "Lan"}],
              "items": [
                {
                  "line_id": "uuid-1",
                  "user_id": 1,
                  "item_id": 1,
                  "quantity": 1,
                  "extra_price": 6000,
                  "group_member_name": "Trung"
                }
              ],
              "total_quantity": 1
            }
            """.trimIndent()
        )
        assertNotNull(snapshot)
        assertEquals("HK72MP", snapshot!!.roomCode)
        assertEquals(2, snapshot.members.size)
        assertEquals(1, snapshot.items.size)
        assertEquals(6000L, snapshot.items[0].extraPrice)

        val statusEvt = CustomerSocketClient.parseOrderStatusEvent(
            """{"order_id": 10, "old_status": "COOKING", "new_status": "DELIVERING", "changed_at": "2026-11-29T10:30:00Z"}"""
        )
        assertNotNull(statusEvt)
        assertEquals(10, statusEvt!!.orderId)
        assertEquals("DELIVERING", statusEvt.newStatus)

        val locEvt = CustomerSocketClient.parseShipperLocationEvent(
            """{"order_id": 10, "lat": 10.774, "lng": 106.701, "updated_at": "2026-11-29T10:31:00Z"}"""
        )
        assertNotNull(locEvt)
        assertEquals(10.774, locEvt!!.lat, 0.0001)
    }
}
