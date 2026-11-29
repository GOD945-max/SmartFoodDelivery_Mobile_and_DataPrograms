package com.group.smartfood.ui.customer
import com.group.smartfood.R
data class GroupMemberOrder(
    val memberName:String,
    val itemName:String,
    val customization:String,
    val price:Double,
    val isHost:Boolean=false
)
object GroupOrderManager{
    var roomCode:String="GRP-4829"
    var roomName:String="Lunch Squad"
    var restaurantName:String="Cơm Tấm Ba Ghiền"
    var paymentMode:String="Self-pay"
    var cutoffTime:String="12:30"
    val memberOrders=mutableListOf<GroupMemberOrder>()

    fun initDefaultSampleLobby(){
        memberOrders.clear()
        memberOrders.add(GroupMemberOrder("Member 1 (Host)","Cơm Tấm Sườn Bì Chả","Size L | Iced | Sugar",75000.0,isHost=true))
        memberOrders.add(GroupMemberOrder("Member 2","Cà Phê Sữa Đá","Size M | Iced | Sugar",39000.0))
        memberOrders.add(GroupMemberOrder("Member 3","Trà Đào Cam Sả","Standard | Iced | No Sugar",49000.0))
    }
    fun addPlaceholderMember(){
        val nextIndex=memberOrders.size+1
        val sampleItems=listOf(
            "Cơm Tấm Sườn Bì Chả" to 75000.0,
            "Cà Phê Sữa Đá" to 39000.0,
            "Trà Đào Cam Sả" to 49000.0,
            "Bánh Mì Thịt Nướng" to 45000.0,
            "Phở Bò Đặc Biệt" to 85000.0
        )
        val (dishName,price)=sampleItems[(nextIndex-1)%sampleItems.size]
        memberOrders.add(
            GroupMemberOrder(
                memberName="Member $nextIndex",
                itemName=dishName,
                customization="Size M | Iced | Sugar",
                price=price
            )
        )
    }
    fun getTotalAmount():Double=memberOrders.sumOf{it.price}
    fun formatVnd(amount:Double):String="${"%,d".format(amount.toLong()).replace(',','.')} VNĐ"
}