package com.group.smartfood.data.api

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

data class UserProfile(
    val id: Int,
    val username: String,
    val fullName: String,
    val phone: String?,
    val role: String,
    val restaurantId: Int?,
    val loyaltyPoints: Int = 0,
    val memberTier: String = "SILVER"
)

data class AuthSessionResult(
    val token: String,
    val userId: Int,
    val role: String,
    val restaurantId: Int?,
    val user: UserProfile
)

data class RestaurantDto(
    val id: Int,
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val openTime: String? = null,
    val closeTime: String? = null,
    val brandName: String,
    val coverImageUrl: String?,
    val rating: Double,
    val isFreeship: Boolean,
    val prepTimeMinutes: Int,
    val distanceKm: Double? = null
)

data class MenuItemDto(
    val id: Int,
    val name: String,
    val description: String,
    val price: Long,
    val stockQuantity: Int,
    val isAvailable: Boolean,
    val calories: Int,
    val dietaryTags: List<String>,
    val imageUrl: String?,
    val optionsConfigJson: String?
) {
    val isSoldOut: Boolean
        get() = !isAvailable || stockQuantity <= 0

    val isLowStock: Boolean
        get() = isAvailable && stockQuantity in 1..3
}

data class MenuCategoryDto(
    val id: Int,
    val name: String,
    val displayOrder: Int,
    val items: List<MenuItemDto>
)

data class MenuResponseDto(
    val restaurantId: Int,
    val categories: List<MenuCategoryDto>
) {
    val allItems: List<MenuItemDto>
        get() = categories.flatMap { it.items }
}

data class VoucherSuggestDto(
    val voucherId: Int,
    val code: String,
    val voucherType: String,
    val discountPercent: Int,
    val maxDiscountAmount: Long,
    val minOrderAmount: Long,
    val remainingUses: Int,
    val isEligible: Boolean,
    val estimatedSaving: Long,
    val note: String
)

data class OrderRequestItem(
    val itemId: Int,
    val quantity: Int,
    val extraPrice: Long = 0L,
    val selectedOptionsJson: String? = null,
    val kitchenNote: String? = null,
    val groupMemberName: String? = null
)

data class CreateOrderRequest(
    val restaurantId: Int,
    val voucherCode: String? = null,
    val deliveryAddress: String,
    val deliveryLat: Double,
    val deliveryLng: Double,
    val paymentMethod: String = "COD",
    val takeUtensils: Boolean = false,
    val isGroupOrder: Boolean = false,
    val groupBillSplitJson: String? = null,
    val items: List<OrderRequestItem>
)

data class OrderItemDto(
    val id: Int,
    val orderId: Int,
    val itemId: Int,
    val name: String,
    val quantity: Int,
    val unitPrice: Long,
    val subtotal: Long,
    val selectedOptionsJson: String? = null,
    val kitchenNote: String? = null,
    val groupMemberName: String? = null
)

data class AuditLogDto(
    val id: Int,
    val orderId: Int,
    val oldStatus: String?,
    val newStatus: String,
    val changedByUserId: Int? = null,
    val note: String? = null,
    val changedAt: String? = null
)

data class OrderDto(
    val id: Int,
    val customerId: Int,
    val restaurantId: Int,
    val shipperId: Int? = null,
    val orderStatus: String,
    val subtotal: Long,
    val shippingFee: Long,
    val discountAmount: Long,
    val totalAmount: Long,
    val qrVerifyToken: String,
    val deliveryAddress: String,
    val deliveryLat: Double,
    val deliveryLng: Double,
    val createdAt: String? = null,
    val customerName: String? = null,
    val customerPhone: String? = null,
    val items: List<OrderItemDto> = emptyList(),
    val auditLogs: List<AuditLogDto> = emptyList()
)

data class SavedAddressOption(
    val label: String,
    val address: String,
    val lat: Double,
    val lng: Double
)

sealed class ApiResult<out T> {
    data class Success<T>(
        val data: T,
        val fromOfflineFallback: Boolean = false
    ) : ApiResult<T>()

    data class Error(
        val httpCode: Int,
        val message: String
    ) : ApiResult<Nothing>()
}

/**
 * Offline display fallback matching 06_seed_data.sql verbatim.
 * Used ONLY when backend is unreachable (IOException); never swallows HTTP 4xx/5xx server errors.
 */
object SeedFallbackData {

    val defaultAddresses: List<SavedAddressOption> = listOf(
        SavedAddressOption(
            label = "Nhà riêng",
            address = "123 Nguyễn Thị Minh Khai, Quận 1, TP.HCM",
            lat = 10.7756,
            lng = 106.6924
        ),
        SavedAddressOption(
            label = "Công ty",
            address = "Bitexco Financial Tower, 2 Hải Triều, Quận 1, TP.HCM",
            lat = 10.7717,
            lng = 106.7044
        ),
        SavedAddressOption(
            label = "Nhà riêng (Lê Thánh Tôn)",
            address = "45 Lê Thánh Tôn, Quận 1, TP.HCM",
            lat = 10.7782,
            lng = 106.7012
        ),
        SavedAddressOption(
            label = "Chung cư Đồng Khởi",
            address = "88 Đồng Khởi, Quận 1, TP.HCM",
            lat = 10.7745,
            lng = 106.7035
        )
    )

    val restaurants: List<RestaurantDto> = listOf(
        RestaurantDto(
            id = 1,
            name = "Highlands Coffee - Phố Đi Bộ Nguyễn Huệ",
            address = "75 Nguyễn Huệ, Phường Bến Nghé, Quận 1, TP.HCM",
            latitude = 10.7738,
            longitude = 106.7041,
            openTime = "06:30:00",
            closeTime = "23:00:00",
            brandName = "Highlands Coffee",
            coverImageUrl = "https://images.unsplash.com/photo-1509042239860-f550ce710b93?w=800",
            rating = 4.85,
            isFreeship = true,
            prepTimeMinutes = 10,
            distanceKm = 1.29
        ),
        RestaurantDto(
            id = 2,
            name = "Phúc Long Coffee & Tea - Lê Lợi",
            address = "63 Lê Lợi, Phường Bến Nghé, Quận 1, TP.HCM",
            latitude = 10.7725,
            longitude = 106.6980,
            openTime = "07:00:00",
            closeTime = "22:30:00",
            brandName = "Phúc Long",
            coverImageUrl = "https://images.unsplash.com/photo-1556679343-c7306c1976bc?w=800",
            rating = 4.90,
            isFreeship = true,
            prepTimeMinutes = 12,
            distanceKm = 0.70
        ),
        RestaurantDto(
            id = 3,
            name = "Pizza 4P's - Bến Thành",
            address = "8 Thủ Khoa Huân, Phường Bến Thành, Quận 1, TP.HCM",
            latitude = 10.7731,
            longitude = 106.6968,
            openTime = "10:00:00",
            closeTime = "22:00:00",
            brandName = "Pizza 4P's",
            coverImageUrl = "https://images.unsplash.com/photo-1513104890138-7c749659a591?w=800",
            rating = 4.95,
            isFreeship = false,
            prepTimeMinutes = 20,
            distanceKm = 0.56
        ),
        RestaurantDto(
            id = 4,
            name = "Cơm Tấm Sài Gòn Xưa - Quận 3",
            address = "182 Võ Văn Tần, Phường 5, Quận 3, TP.HCM",
            latitude = 10.7797,
            longitude = 106.6882,
            openTime = "06:00:00",
            closeTime = "21:30:00",
            brandName = "Cơm Tấm Sài Gòn",
            coverImageUrl = "https://images.unsplash.com/photo-1512058564366-18510be2db19?w=800",
            rating = 4.75,
            isFreeship = true,
            prepTimeMinutes = 15,
            distanceKm = 0.65
        )
    )

    private val menusByRestaurant: Map<Int, List<MenuCategoryDto>> = mapOf(
        1 to listOf(
            MenuCategoryDto(
                id = 1,
                name = "Trà Trái Cây & Trà Sen Vàng",
                displayOrder = 1,
                items = listOf(
                    MenuItemDto(
                        id = 1,
                        name = "Trà Sen Vàng (Đặc Biệt)",
                        description = "Trà Ô Long kết hợp hạt sen bùi bùi, củ năng giòn ngọt và lớp kem phô mai macchiato béo ngậy. (Món Demo Race Condition: Tồn kho = 1)",
                        price = 49000L,
                        stockQuantity = 1,
                        isAvailable = true,
                        calories = 240,
                        dietaryTags = listOf("Best Seller", "Ít đường"),
                        imageUrl = "https://images.unsplash.com/photo-1544787219-7f47ccb76574?w=500",
                        optionsConfigJson = """{"sizes":[{"name":"S","extra":0},{"name":"M","extra":6000},{"name":"L","extra":10000}],"sugar":["30%","50%","70%","100%"],"ice":["Ít đá","Bình thường","Đá riêng"],"toppings":[{"name":"Thêm hạt sen","price":10000},{"name":"Thêm củ năng","price":10000}]}"""
                    ),
                    MenuItemDto(
                        id = 2,
                        name = "Trà Thạch Đào Cam Sả",
                        description = "Vị trà đào thanh mát hòa quyện cùng miếng đào giòn và thạch đào thơm lừng.",
                        price = 49000L,
                        stockQuantity = 50,
                        isAvailable = true,
                        calories = 190,
                        dietaryTags = listOf("Healthy", "Trái cây tươi"),
                        imageUrl = "https://images.unsplash.com/photo-1556679343-c7306c1976bc?w=500",
                        optionsConfigJson = """{"sizes":[{"name":"S","extra":0},{"name":"M","extra":6000},{"name":"L","extra":10000}],"sugar":["50%","70%","100%"],"ice":["Ít đá","Bình thường"]}"""
                    ),
                    MenuItemDto(
                        id = 3,
                        name = "Trà Thạch Vải Nhiệt Đới",
                        description = "Trà đen ủ lạnh kết hợp trái vải mọng nước và thạch vải giòn dai.",
                        price = 45000L,
                        stockQuantity = 40,
                        isAvailable = true,
                        calories = 185,
                        dietaryTags = listOf("Giải nhiệt"),
                        imageUrl = "https://images.unsplash.com/photo-1513558161293-cdaf765ed2fd?w=500",
                        optionsConfigJson = """{"sizes":[{"name":"S","extra":0},{"name":"M","extra":6000}]}"""
                    )
                )
            ),
            MenuCategoryDto(
                id = 2,
                name = "Cà Phê Phin & Freeze Đá Xay",
                displayOrder = 2,
                items = listOf(
                    MenuItemDto(
                        id = 4,
                        name = "Phin Sữa Đá Đậm Đà",
                        description = "Cà phê phin truyền thống Việt Nam pha cùng sữa đặc ngọt dịu.",
                        price = 35000L,
                        stockQuantity = 80,
                        isAvailable = true,
                        calories = 210,
                        dietaryTags = listOf("Tỉnh táo"),
                        imageUrl = "https://images.unsplash.com/photo-1514432324607-a09d9b4aefdd?w=500",
                        optionsConfigJson = """{"sizes":[{"name":"S","extra":0},{"name":"M","extra":6000},{"name":"L","extra":10000}]}"""
                    ),
                    MenuItemDto(
                        id = 5,
                        name = "Freeze Trà Xanh Matcha",
                        description = "Đá xay matcha Nhật Bản béo mịn kèm thạch trà xanh và kem tươi whipping.",
                        price = 59000L,
                        stockQuantity = 30,
                        isAvailable = true,
                        calories = 380,
                        dietaryTags = listOf("Đá xay"),
                        imageUrl = "https://images.unsplash.com/photo-1536256263959-770b48d82b0a?w=500",
                        optionsConfigJson = """{"sizes":[{"name":"M","extra":0},{"name":"L","extra":10000}]}"""
                    )
                )
            )
        ),
        2 to listOf(
            MenuCategoryDto(
                id = 3,
                name = "Trà Sữa Đậm Vị Phúc Long",
                displayOrder = 1,
                items = listOf(
                    MenuItemDto(
                        id = 6,
                        name = "Trà Sữa Phúc Long Truyền Thống",
                        description = "Trà đen ủ đậm vị đặc trưng của Phúc Long hòa quyện sữa tươi béo ngậy.",
                        price = 55000L,
                        stockQuantity = 60,
                        isAvailable = true,
                        calories = 320,
                        dietaryTags = listOf("Best Seller"),
                        imageUrl = "https://images.unsplash.com/photo-1558857563-b371033873b8?w=500",
                        optionsConfigJson = """{"sizes":[{"name":"M","extra":0},{"name":"L","extra":10000}],"sugar":["30%","50%","70%","100%"],"toppings":[{"name":"Trân châu trắng","price":10000},{"name":"Pudding trứng","price":12000}]}"""
                    ),
                    MenuItemDto(
                        id = 7,
                        name = "Trà Sữa Ô Long Sữa Tươi",
                        description = "Hương trà Ô Long nướng thơm dịu, hậu vị thanh ngọt tự nhiên.",
                        price = 55000L,
                        stockQuantity = 45,
                        isAvailable = true,
                        calories = 290,
                        dietaryTags = listOf("Ít đường"),
                        imageUrl = "https://images.unsplash.com/photo-1576092768241-dec231879fc3?w=500",
                        optionsConfigJson = """{"sizes":[{"name":"M","extra":0},{"name":"L","extra":10000}]}"""
                    )
                )
            ),
            MenuCategoryDto(
                id = 4,
                name = "Trà Trái Cây Nhiệt Đới",
                displayOrder = 2,
                items = listOf(
                    MenuItemDto(
                        id = 8,
                        name = "Trà Vải Lài Phúc Long",
                        description = "Trà hoa lài ướp hương tự nhiên kết hợp trái vải ngâm giòn ngọt.",
                        price = 50000L,
                        stockQuantity = 50,
                        isAvailable = true,
                        calories = 170,
                        dietaryTags = listOf("Healthy", "Ít calo"),
                        imageUrl = "https://images.unsplash.com/photo-1556679343-c7306c1976bc?w=500",
                        optionsConfigJson = """{"sizes":[{"name":"M","extra":0},{"name":"L","extra":10000}]}"""
                    ),
                    MenuItemDto(
                        id = 9,
                        name = "Trà Đào Đá Xay Kem Sữa",
                        description = "Trà đào xay nhuyễn mát lạnh phủ lớp kem phô mai mặn nhẹ.",
                        price = 65000L,
                        stockQuantity = 25,
                        isAvailable = true,
                        calories = 340,
                        dietaryTags = listOf("Đá xay"),
                        imageUrl = "https://images.unsplash.com/photo-1499638673689-79a0b5115d87?w=500",
                        optionsConfigJson = """{"sizes":[{"name":"M","extra":0},{"name":"L","extra":10000}]}"""
                    ),
                    MenuItemDto(
                        id = 10,
                        name = "Hồng Trà Đác Cam Mật Ong",
                        description = "Hồng trà ủ lạnh ăn kèm hạt đác rim dứa và cam vàng tươi mát.",
                        price = 60000L,
                        stockQuantity = 35,
                        isAvailable = true,
                        calories = 220,
                        dietaryTags = listOf("Healthy", "Best Seller"),
                        imageUrl = "https://images.unsplash.com/photo-1513558161293-cdaf765ed2fd?w=500",
                        optionsConfigJson = """{"sizes":[{"name":"M","extra":0},{"name":"L","extra":10000}]}"""
                    )
                )
            )
        ),
        3 to listOf(
            MenuCategoryDto(
                id = 5,
                name = "Pizza Nướng Củi Thủ Công",
                displayOrder = 1,
                items = listOf(
                    MenuItemDto(
                        id = 11,
                        name = "Pizza Burrata Parma Ham & Rau Rocket",
                        description = "Pizza nướng lò củi với nguyên khối phô mai tươi Burrata làm thủ công tại Đà Lạt và thịt nguội Parma Ham.",
                        price = 298000L,
                        stockQuantity = 20,
                        isAvailable = true,
                        calories = 780,
                        dietaryTags = listOf("Signature", "Giàu đạm"),
                        imageUrl = "https://images.unsplash.com/photo-1513104890138-7c749659a591?w=500",
                        optionsConfigJson = """{"crust":["Đế mỏng giòn","Đế truyền thống"],"extra_cheese":[{"name":"Thêm phô mai Mozzarella","price":45000}]}"""
                    ),
                    MenuItemDto(
                        id = 12,
                        name = "Pizza 4 Cheese (4 Loại Phô Mai Mật Ong)",
                        description = "Sự hòa quyện của Camembert, Mozzarella, Gorgonzola và Parmesan dùng kèm mật ong rừng.",
                        price = 258000L,
                        stockQuantity = 25,
                        isAvailable = true,
                        calories = 820,
                        dietaryTags = listOf("Best Seller", "Chay"),
                        imageUrl = "https://images.unsplash.com/photo-1574071318508-1cdbab80d002?w=500",
                        optionsConfigJson = """{"crust":["Đế mỏng giòn","Đế truyền thống"]}"""
                    ),
                    MenuItemDto(
                        id = 13,
                        name = "Pizza Cá Hồi Teriyaki Kiểu Nhật",
                        description = "Cá hồi nướng sốt Teriyaki, rong biển và phô mai tươi tan chảy.",
                        price = 268000L,
                        stockQuantity = 18,
                        isAvailable = true,
                        calories = 740,
                        dietaryTags = listOf("Omega-3"),
                        imageUrl = "https://images.unsplash.com/photo-1565299624946-b28f40a0ae38?w=500",
                        optionsConfigJson = """{"crust":["Đế truyền thống"]}"""
                    )
                )
            ),
            MenuCategoryDto(
                id = 6,
                name = "Mỳ Ý & Khai Vị Phô Mai",
                displayOrder = 2,
                items = listOf(
                    MenuItemDto(
                        id = 14,
                        name = "Mỳ Ý Cua Sốt Kem Cà Chua & Phô Mai Ricotta",
                        description = "Mỳ Spaghetti sốt kem cà chua thịt cua tươi ngọt lịm phủ phô mai Ricotta.",
                        price = 228000L,
                        stockQuantity = 30,
                        isAvailable = true,
                        calories = 650,
                        dietaryTags = listOf("Best Seller"),
                        imageUrl = "https://images.unsplash.com/photo-1563379926898-05f4575a45d8?w=500",
                        optionsConfigJson = """{"spicy_level":["Không cay","Cay nhẹ"]}"""
                    ),
                    MenuItemDto(
                        id = 15,
                        name = "Salad Trái Cây Nhiệt Đới & Phô Mai Burrata",
                        description = "Xoài cát, bơ sáp, cà chua bi, rau xanh hữu cơ trộn sốt chanh dây cùng Burrata.",
                        price = 168000L,
                        stockQuantity = 25,
                        isAvailable = true,
                        calories = 310,
                        dietaryTags = listOf("Healthy", "Chay", "Ít calo"),
                        imageUrl = "https://images.unsplash.com/photo-1540420773420-3366772f4999?w=500",
                        optionsConfigJson = """{"dressing":["Sốt chanh dây","Dầu oliu Balsamic"]}"""
                    )
                )
            )
        ),
        4 to listOf(
            MenuCategoryDto(
                id = 7,
                name = "Cơm Tấm Sườn Nướng Than Hoa",
                displayOrder = 1,
                items = listOf(
                    MenuItemDto(
                        id = 16,
                        name = "Cơm Tấm Sườn Bì Chả Trứng Ốp La Đặc Biệt",
                        description = "Dĩa cơm tấm đầy đặn với sườn cốt lết nướng mật ong than hoa, bì thính, chả trứng hấp và trứng ốp la lòng đào.",
                        price = 65000L,
                        stockQuantity = 70,
                        isAvailable = true,
                        calories = 690,
                        dietaryTags = listOf("Best Seller", "No lâu"),
                        imageUrl = "https://images.unsplash.com/photo-1512058564366-18510be2db19?w=500",
                        optionsConfigJson = """{"rice":["Cơm bình thường","Thêm cơm (+5k)"],"egg":["Ốp la lòng đào","Ốp la chín kỹ"],"fish_sauce":["Nước mắm kẹo ngọt","Nước mắm ớt cay"]}"""
                    ),
                    MenuItemDto(
                        id = 17,
                        name = "Cơm Tấm Sườn Nướng Mật Ong",
                        description = "Sườn heo bản lớn ướp gia truyền nướng vàng ươm trên lửa than hồng.",
                        price = 48000L,
                        stockQuantity = 85,
                        isAvailable = true,
                        calories = 540,
                        dietaryTags = listOf("Truyền thống"),
                        imageUrl = "https://images.unsplash.com/photo-1546069901-ba9599a7e63c?w=500",
                        optionsConfigJson = """{"fish_sauce":["Nước mắm kẹo ngọt","Nước mắm ớt cay"]}"""
                    ),
                    MenuItemDto(
                        id = 18,
                        name = "Cơm Tấm Đùi Gà Nướng Ngũ Vị",
                        description = "Đùi gà góc tư ướp ngũ vị hương nướng da giòn, thịt mềm mọng nước.",
                        price = 52000L,
                        stockQuantity = 50,
                        isAvailable = true,
                        calories = 580,
                        dietaryTags = listOf("Giàu đạm"),
                        imageUrl = "https://images.unsplash.com/photo-1598515214211-89d3c73ae83b?w=500",
                        optionsConfigJson = """{"fish_sauce":["Nước mắm kẹo ngọt","Nước mắm ớt cay"]}"""
                    )
                )
            ),
            MenuCategoryDto(
                id = 8,
                name = "Canh & Món Thêm Đặc Sắc",
                displayOrder = 2,
                items = listOf(
                    MenuItemDto(
                        id = 19,
                        name = "Canh Khổ Qua Nhồi Thịt Hầm Xương",
                        description = "Khổ qua tươi nhồi thịt heo bằm và mộc nhĩ, nước dùng ngọt thanh giải nhiệt.",
                        price = 20000L,
                        stockQuantity = 40,
                        isAvailable = true,
                        calories = 140,
                        dietaryTags = listOf("Healthy", "Giải nhiệt"),
                        imageUrl = "https://images.unsplash.com/photo-1547592166-23ac45744acd?w=500",
                        optionsConfigJson = "{}"
                    ),
                    MenuItemDto(
                        id = 20,
                        name = "Chả Trứng Hấp Nấm Hương (Phần Thêm)",
                        description = "Miếng chả trứng thịt bằm, bún tàu, nấm mèo béo thơm.",
                        price = 15000L,
                        stockQuantity = 60,
                        isAvailable = true,
                        calories = 160,
                        dietaryTags = listOf("Món thêm"),
                        imageUrl = "https://images.unsplash.com/photo-1546069901-ba9599a7e63c?w=500",
                        optionsConfigJson = "{}"
                    )
                )
            )
        )
    )

    private data class SeedVoucherSpec(
        val voucherId: Int,
        val code: String,
        val voucherType: String,
        val discountPercent: Int,
        val maxDiscountAmount: Long,
        val minOrderAmount: Long,
        val remainingUses: Int,
        val restaurantId: Int?
    )

    private val seedVouchers: List<SeedVoucherSpec> = listOf(
        SeedVoucherSpec(1, "FOODFLOW20", "DISCOUNT", 20, 50000L, 100000L, 88, null),
        SeedVoucherSpec(2, "FREESHIP15K", "FREESHIP", 100, 15000L, 50000L, 155, null),
        SeedVoucherSpec(3, "HIGHLANDS30", "DISCOUNT", 30, 40000L, 80000L, 40, 1),
        SeedVoucherSpec(4, "FLASH50_LAST1", "DISCOUNT", 50, 60000L, 80000L, 1, null),
        SeedVoucherSpec(5, "VIPDIAMOND40", "DISCOUNT", 40, 100000L, 200000L, 25, null)
    )

    fun allItems(): List<MenuItemDto> = menusByRestaurant.values.flatten().flatMap { it.items }

    fun getRestaurantById(restaurantId: Int): RestaurantDto? = restaurants.firstOrNull { it.id == restaurantId }

    fun getRestaurants(lat: Double?, lng: Double?, search: String?): List<RestaurantDto> {
        val query = search?.trim().orEmpty()
        return restaurants
            .filter { r ->
                query.isBlank() ||
                    r.name.contains(query, ignoreCase = true) ||
                    r.brandName.contains(query, ignoreCase = true) ||
                    r.address.contains(query, ignoreCase = true)
            }
            .map { r ->
                val dist = if (lat != null && lng != null) {
                    haversineKm(lat, lng, r.latitude, r.longitude)
                } else {
                    r.distanceKm
                }
                r.copy(distanceKm = dist)
            }
            .sortedWith(compareBy<RestaurantDto> { it.distanceKm ?: Double.MAX_VALUE }.thenBy { it.id })
    }

    fun getMenu(restaurantId: Int): MenuResponseDto? {
        val categories = menusByRestaurant[restaurantId] ?: return null
        return MenuResponseDto(restaurantId = restaurantId, categories = categories)
    }

    fun suggestVouchers(
        restaurantId: Int,
        subtotal: Long,
        shippingFee: Long = 15000L
    ): List<VoucherSuggestDto> {
        return seedVouchers.map { v ->
            val restaurantMatches = v.restaurantId == null || v.restaurantId == restaurantId
            val meetsMin = subtotal >= v.minOrderAmount
            val hasUses = v.remainingUses > 0
            val eligible = restaurantMatches && meetsMin && hasUses
            val saving = if (!eligible) {
                0L
            } else if (v.voucherType == "FREESHIP") {
                minOf(shippingFee, v.maxDiscountAmount)
            } else {
                val raw = (subtotal * v.discountPercent / 100.0).roundToLong()
                minOf(raw, v.maxDiscountAmount)
            }
            val note = when {
                !hasUses -> "Đã hết lượt sử dụng"
                !restaurantMatches -> "Chỉ áp dụng cho quán chỉ định"
                !meetsMin -> "Cần đặt tối thiểu ${v.minOrderAmount} đ"
                v.remainingUses == 1 -> "Còn đúng 1 lượt cuối cùng!"
                else -> "Đủ điều kiện áp dụng"
            }
            VoucherSuggestDto(
                voucherId = v.voucherId,
                code = v.code,
                voucherType = v.voucherType,
                discountPercent = v.discountPercent,
                maxDiscountAmount = v.maxDiscountAmount,
                minOrderAmount = v.minOrderAmount,
                remainingUses = v.remainingUses,
                isEligible = eligible,
                estimatedSaving = saving,
                note = note
            )
        }.sortedWith(
            compareByDescending<VoucherSuggestDto> { it.isEligible }
                .thenByDescending { it.estimatedSaving }
                .thenBy { it.voucherId }
        )
    }

    fun haversineKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        if (lat1 == lat2 && lng1 == lng2) return 0.0
        val earthRadiusKm = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2)
        return 2 * earthRadiusKm * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }
}
