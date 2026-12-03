package com.group.smartfood.utils

import io.socket.client.Ack
import io.socket.client.IO
import io.socket.client.Socket
import org.json.JSONObject
import java.net.URI

internal class SocketManager(baseUrl: String, token: String) {
    private val server = URI(baseUrl)
    private val socket = IO.socket(
        URI(server.scheme, null, server.host, server.port, null, null, null),
        IO.Options.builder().setForceNew(true).setAuth(mapOf("token" to token)).build()
    )

    fun track(orderId: String, update: (Double, Double) -> Unit) {
        socket.on("SHIPPER_LOCATION_CHANGED") { args ->
            val data = args.firstOrNull() as? JSONObject
            if (data?.optString("order_id") == orderId) {
                val lat = data.optDouble("lat")
                val lng = data.optDouble("lng")
                if (lat in -90.0..90.0 && lng in -180.0..180.0) update(lat, lng)
            }
        }
        if (!socket.connected()) socket.connect()
    }

    fun listenNewOrderAlert(onNewOrder: (orderId: Int, totalAmount: String) -> Unit) {
        socket.off("NEW_ORDER_ALERT")
        socket.on("NEW_ORDER_ALERT") { args ->
            val data = args.firstOrNull() as? JSONObject ?: return@on
            val orderId = data.optInt("order_id", data.optInt("id", 0))
            val total = data.optString("total_amount", "0đ")
            onNewOrder(orderId, total)
        }
        if (!socket.connected()) socket.connect()
    }

    fun listenOrderStatus(targetOrderId: Int? = null, onStatusChanged: (orderId: Int, newStatus: String) -> Unit) {
        socket.off("ORDER_STATUS_CHANGED")
        socket.on("ORDER_STATUS_CHANGED") { args ->
            val data = args.firstOrNull() as? JSONObject ?: return@on
            val orderId = data.optInt("order_id", data.optInt("id", 0))
            val status = data.optString("new_status", data.optString("order_status", ""))
            if (targetOrderId == null || targetOrderId == orderId) {
                onStatusChanged(orderId, status)
            }
        }
        if (!socket.connected()) socket.connect()
    }

    fun emitShipperLocation(
        orderId: Int,
        lat: Double,
        lng: Double,
        onResult: ((ok: Boolean, error: String?) -> Unit)? = null
    ) {
        val payload = JSONObject().apply {
            put("order_id", orderId)
            put("lat", lat)
            put("lng", lng)
        }
        val send = {
            socket.emit("update_shipper_location", payload, Ack { args ->
                val res = args.firstOrNull() as? JSONObject
                val ok = res?.optBoolean("success", res.optBoolean("ok", true)) ?: true
                val err = res?.optString("error")?.takeIf { it.isNotBlank() }
                    ?: res?.optString("message")?.takeIf { !ok && it.isNotBlank() }
                onResult?.invoke(ok, err)
            })
        }
        if (socket.connected()) {
            send()
        } else {
            socket.once(Socket.EVENT_CONNECT) { send() }
            socket.connect()
        }
    }

    fun close() {
        socket.off()
        socket.disconnect()
    }
}
