package com.group.smartfood.utils

import android.content.Context
import android.content.SharedPreferences
import com.group.smartfood.data.api.AuthSessionResult

/**
 * Shared session persistence using AppConfig.PREFS_NAME ("smartfood_session_prefs")
 * and canonical keys compatible across TV4 & TV5.
 */
class SessionManager(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(AppConfig.PREFS_NAME, Context.MODE_PRIVATE)

    fun saveAuthSession(session: AuthSessionResult) {
        saveSession(
            token = session.token,
            userId = session.userId,
            role = session.role,
            restaurantId = session.restaurantId,
            username = session.user.username,
            fullName = session.user.fullName,
            phone = session.user.phone,
            loyaltyPoints = session.user.loyaltyPoints,
            memberTier = session.user.memberTier
        )
    }

    fun saveSession(
        token: String,
        userId: Int,
        role: String,
        restaurantId: Int? = null,
        username: String = "",
        fullName: String = "",
        phone: String? = null,
        loyaltyPoints: Int = 0,
        memberTier: String = "SILVER"
    ) {
        prefs.edit()
            .putString(AppConfig.KEY_JWT_TOKEN, token)
            .putInt(AppConfig.KEY_USER_ID, userId)
            .putString(AppConfig.KEY_USER_ROLE, role.trim().uppercase())
            .putInt(AppConfig.KEY_RESTAURANT_ID, restaurantId ?: -1)
            .putString(KEY_USERNAME, username)
            .putString(KEY_FULL_NAME, fullName)
            .putString(KEY_PHONE, phone.orEmpty())
            .putInt(KEY_LOYALTY_POINTS, loyaltyPoints)
            .putString(KEY_MEMBER_TIER, memberTier.ifBlank { "SILVER" })
            .apply()
    }

    fun getJwtToken(): String = prefs.getString(AppConfig.KEY_JWT_TOKEN, "").orEmpty()

    fun getUserId(): Int = prefs.getInt(AppConfig.KEY_USER_ID, -1)

    fun getUserRole(): String = prefs.getString(AppConfig.KEY_USER_ROLE, "").orEmpty()

    fun getRestaurantId(): Int? {
        val id = prefs.getInt(AppConfig.KEY_RESTAURANT_ID, -1)
        return if (id > 0) id else null
    }

    fun getUsername(): String = prefs.getString(KEY_USERNAME, "").orEmpty()

    fun getFullName(): String = prefs.getString(KEY_FULL_NAME, "").orEmpty()

    fun getPhone(): String = prefs.getString(KEY_PHONE, "").orEmpty()

    fun getLoyaltyPoints(): Int = prefs.getInt(KEY_LOYALTY_POINTS, 0)

    fun getMemberTier(): String = prefs.getString(KEY_MEMBER_TIER, "SILVER").orEmpty().ifBlank { "SILVER" }

    fun saveDeliveryAddress(address: String, lat: Double, lng: Double) {
        val safe = LocationHelper.resolveSafeVietnamLocation(lat, lng)
        prefs.edit()
            .putString(KEY_DELIVERY_ADDRESS, address.trim())
            .putString(KEY_DELIVERY_LAT, safe.first.toString())
            .putString(KEY_DELIVERY_LNG, safe.second.toString())
            .apply()
    }

    fun getDeliveryAddress(): String {
        val stored = prefs.getString(KEY_DELIVERY_ADDRESS, "").orEmpty()
        return stored.ifBlank { DEFAULT_DELIVERY_ADDRESS }
    }

    fun getDeliveryLat(): Double {
        val raw = prefs.getString(KEY_DELIVERY_LAT, null)?.toDoubleOrNull()
        return LocationHelper.resolveSafeVietnamLocation(raw, getRawDeliveryLng()).first
    }

    fun getDeliveryLng(): Double {
        val raw = getRawDeliveryLng()
        val rawLat = prefs.getString(KEY_DELIVERY_LAT, null)?.toDoubleOrNull()
        return LocationHelper.resolveSafeVietnamLocation(rawLat, raw).second
    }

    private fun getRawDeliveryLng(): Double? =
        prefs.getString(KEY_DELIVERY_LNG, null)?.toDoubleOrNull()

    fun isLoggedIn(): Boolean = getJwtToken().isNotBlank() && getUserId() > 0 && getUserRole().isNotBlank()

    fun clearSession() {
        prefs.edit().clear().apply()
    }

    companion object {
        const val KEY_USERNAME: String = "username"
        const val KEY_FULL_NAME: String = "full_name"
        const val KEY_PHONE: String = "phone"
        const val KEY_LOYALTY_POINTS: String = "loyalty_points"
        const val KEY_MEMBER_TIER: String = "member_tier"
        const val KEY_DELIVERY_ADDRESS: String = "delivery_address"
        const val KEY_DELIVERY_LAT: String = "delivery_lat"
        const val KEY_DELIVERY_LNG: String = "delivery_lng"

        const val DEFAULT_DELIVERY_ADDRESS: String = "123 Nguyễn Thị Minh Khai, Quận 1, TP.HCM"
    }
}
