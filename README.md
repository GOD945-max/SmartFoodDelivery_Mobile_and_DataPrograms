# 🍔 HỆ SINH THÁI ĐẶT ĐỒ ĂN & QUẢN LÝ F&B (SMART FOOD DELIVERY)

> **Trường Đại học Quản lý & Công nghệ TP. HCM (UMT) — Khoa Công nghệ Thông tin**  
> **Ngành:** Công nghệ Thông tin • **Môn học:** Lập trình Ứng dụng Di động *(tích hợp Database Programming)*  
> **Giảng viên hướng dẫn:** Nguyễn Lê Hoàng Dũng  
> **Công nghệ lõi:** `Android Native (Kotlin)` • `Node.js + Express + Socket.IO` • `PostgreSQL 16/18 (3NF + ACID)`

---

## I. ĐỘI NGŨ THỰC HIỆN (NHÓM 5 THÀNH VIÊN)

| Vai trò | Họ và tên | MSSV | Nhánh Git | Hạng mục phụ trách chính |
| :---: | :--- | :---: | :--- | :--- |
| **TV1** *(Nhóm trưởng)* | **Nguyễn Đức Trung** | `2403700287` | `feature/tv1-db-schema-acid` | Kiến trúc 3 tầng, CSDL 8 bảng chuẩn 3NF, Stored Procedures ACID (`FOR UPDATE` + Lock Ordering), 4 Composite B-Tree Indexes, `db.js` |
| **TV2** | **Bùi Thị Anh Thư** | `2403700243` | `feature/tv2-triggers-menu-api` | 3 Triggers nghiệp vụ tự động, View `v_restaurant_menu_details`, SP Báo cáo KPI, Bảo mật Bcrypt + JWT HS256 & API Auth/Menu |
| **TV3** | **Nguyễn Vũ Bảo Hoàng** | `2403700282` | `feature/tv3-order-socket-api` | Express Server, Socket.IO Rooms realtime (`restaurant_#`, `customer_#`, `shipper_#`), API Đơn hàng/QR/Báo cáo, Postman Collection |
| **TV4** | **Trần Hùng Khang** | `2403700188` | `feature/tv4-mobile-customer` | Phân hệ Mobile Khách hàng: Auth tự rẽ nhánh theo JWT, Dashboard GPS Haversine, Room SQLite giỏ hàng offline, Đặt nhóm & VietQR, ZXing QR |
| **TV5** | **Nguyễn Vạn Phúc Khoa** | `2403700325` | `feature/tv5-mobile-partner` | Phân hệ Mobile Chủ quán & Tài xế: Duyệt đơn 6 tab, Chọn Shipper động, Quản lý Thực đơn, Bản đồ OpenStreetMap (`osmdroid`) 2 chế độ GPS, Quét/Nhập QR & Biểu đồ Doanh thu (`MPAndroidChart`) |

---

## II. CẤU TRÚC THƯ MỤC DỰ ÁN (ĐỒNG BỘ THỰC TẾ)

```text
SmartFoodDelivery_Mobile_and_DataPrograms/
├── 1_backend_and_database/
│   ├── database_pgadmin/
│   │   ├── 01_schema_tables.sql                  # [TV1] 8 bảng chuẩn 3NF, PK, FK, CHECK, JSONB
│   │   ├── 02_stored_procedures_acid.sql         # [TV1] sp_create_order (FOR UPDATE + Lock Ordering), sp_cancel_order_restore_stock
│   │   ├── 03_indexes_and_explain.sql            # [TV1] 4 Composite B-Tree Indexes + script 10.000 đơn hàng đo EXPLAIN
│   │   ├── 04_triggers_and_functions.sql         # [TV2] 3 Triggers tự động (Audit Log, Auto SoldOut, Chặn Shipper >2 đơn), View & Haversine
│   │   ├── 05_report_procedures.sql              # [TV2] SP thống kê doanh thu 7 ngày & Top 5 món bán chạy
│   │   └── 06_seed_data.sql                      # [TV1 & TV2] Dữ liệu mẫu TP.HCM (4 thương hiệu, 20 món, 8 tài khoản, 5 voucher)
│   └── server_api_bridge/
│       ├── env.example                           # Mẫu cấu hình kết nối DB & JWT_SECRET (.env không đẩy lên Git)
│       ├── postman/SmartFood_TV3.postman_collection.json
│       └── src/
│           ├── server.js                         # [TV3] Khởi tạo Express + Socket.IO Server (cổng 3000)
│           ├── config/db.js                      # [TV1] Connection Pool PostgreSQL (pg, max = 20)
│           ├── middlewares/auth.jwt.js           # [TV2] Xác thực JWT HS256 & Phân quyền RBAC 3 vai trò
│           ├── socket/realtime.js                # [TV3] Xử lý Socket Rooms (Đặt nhóm + Phát tọa độ GPS Shipper)
│           └── controllers/
│               ├── auth_menu.controller.js       # [TV2] API Đăng nhập/Đăng ký, Danh sách quán GPS, CRUD Món ăn & Voucher
│               └── order_report.controller.js    # [TV3] API Đặt đơn, Duyệt trạng thái, Danh sách Shipper động, Verify QR, Báo cáo KPI
│
├── 2_mobile_android_app/                         # 1 APK hợp nhất cả 3 vai trò (Kotlin • 26 Activities • 16/16 Unit Tests)
│   └── app/src/main/java/com/group/smartfood/
│       ├── data/
│       │   ├── api/                              # OrderApi, CustomerApiRepository, CustomerModels (Retrofit 2 + OkHttp)
│       │   └── local_room/                       # CartDatabase, CartDao, CartItemEntity, CartRepository (Room SQLite)
│       ├── utils/                                # AppConfig, SessionManager, SocketManager, CustomerSocketClient, LocationHelper, VietQrHelper, GroupSplitCalculator, UiFormatters, NotificationHelper
│       ├── ui/
│       │   ├── auth/                             # LoginActivity, RegisterActivity, PartnerHandoffActivity (Tự rẽ nhánh 3 vai theo JWT)
│       │   └── customer/                         # DashboardActivity, RestaurantMenuActivity, ItemCustomizationBottomSheet, CartActivity, CustomerOrdersActivity, OrderDetailQrDialog, GroupLobbyActivity, GroupOrderActivity, GroupSplitActivity, FlagshipHubActivity...
│       └── tv5/                                  # Phân hệ Chủ quán, Tài xế & Phần cứng
│           ├── PartnerMainActivity.kt            # Khung điều phối Chủ quán (Đơn hàng + Doanh thu + Thực đơn)
│           ├── PartnerOrdersFragment.kt          # Duyệt đơn 6 tab trạng thái & Hộp thoại Chọn Shipper động (kèm tải thực tế /2 đơn)
│           ├── MenuManageActivity.kt             # Quản lý Thực đơn & Tồn kho (tự đồng bộ Trigger 2 HẾT HÀNG / ĐANG BÁN)
│           ├── RevenueChartFragment.kt           # Biểu đồ Doanh thu 7 ngày (BarChart) & Top 5 món (PieChart) bằng MPAndroidChart
│           ├── ShipperMainActivity.kt            # Danh sách đơn giao của Shipper (Đang giao / Hoàn tất)
│           ├── MapTrackingActivity.kt            # Bản đồ OpenStreetMap (osmdroid) 3 Marker + Polyline + 2 nút GPS (Lấy GPS thật & Giả lập di chuyển)
│           └── QrScannerActivity.kt              # Xác thực giao hàng QR (Quét Camera ZXing + Nhập mã QR thủ công)
│
└── Test_SongSong_Realtime.html                   # Bảng test song song realtime (Chủ quán + Shipper) chạy trên trình duyệt cạnh 1 Máy ảo Android
```

---

## III. TÍNH NĂNG NỔI BẬT

1. **1 tệp APK hợp nhất 3 vai trò (`CUSTOMER` / `RESTAURANT` / `SHIPPER`):** Tự động định tuyến giao diện theo quyền trong JWT sau khi đăng nhập.
2. **Giao dịch ACID chống Race Condition & Deadlock:** Thủ tục `sp_create_order` khóa dòng bi quan (`SELECT ... FOR UPDATE`) kết hợp sắp xếp `item_id ASC` (Lock Ordering), chặn đặt vượt tồn kho (`HTTP 400`) và hoàn kho nguyên tử khi hủy đơn.
3. **3 Triggers nghiệp vụ tự động dưới PostgreSQL:** Tự động ghi `audit_logs`, tự tắt/mở bán món theo tồn kho (`stock = 0`), và chặn Shipper nhận quá 2 đơn `DELIVERING` cùng lúc (`HTTP 409`).
4. **Giỏ hàng Offline Room SQLite & Đặt nhóm VietQR:** Giỏ hàng vẫn còn nguyên sau khi tắt hẳn app (`force-stop`); phòng Đặt nhóm đồng bộ thời gian thực qua Socket.IO và tự sinh mã chuyển khoản **VietQR Napas**.
5. **Giao vận minh bạch (OpenStreetMap `osmdroid` + ZXing QR):** Bản đồ miễn phí hiển thị 3 marker (*Quán – Shipper – Khách*), hỗ trợ cả **Lấy GPS thật** (`FusedLocation`) lẫn **Giả lập di chuyển (+)** cho demo trong lớp; chốt đơn `COMPLETED` bắt buộc xác thực mã `FF_QR_*` (Quét Camera hoặc Nhập mã thủ công) và tự cập nhật biểu đồ doanh thu `MPAndroidChart`.

---

## IV. HƯỚNG DẪN CHẠY NHANH HỆ THỐNG

### 1. Khởi tạo Cơ sở dữ liệu (PostgreSQL / pgAdmin 4)
Tạo database `smartfood_db` rồi chạy lần lượt các file trong `1_backend_and_database/database_pgadmin/`:
1. `01_schema_tables.sql`
2. `02_stored_procedures_acid.sql`
3. `04_triggers_and_functions.sql`
4. `05_report_procedures.sql`
5. `06_seed_data.sql` *(chạy lại bất cứ lúc nào cần reset dữ liệu mẫu sạch đẹp)*
6. *(Tùy chọn đo Index 10.000 đơn)* `03_indexes_and_explain.sql`

### 2. Khởi chạy Backend Bridge (Node.js)
```bash
cd 1_backend_and_database/server_api_bridge
cp env.example .env    # Điền mật khẩu PostgreSQL & JWT_SECRET (>= 32 ký tự)
npm install
npm start              # Server chạy tại http://localhost:3000
```

### 3. Chạy Ứng dụng Android (Android Studio)
- Mở thư mục `2_mobile_android_app` trong **Android Studio** → bấm **Run (`▶`)** trên Emulator (mặc định nối tới `http://10.0.2.2:3000`).
- **Tài khoản Demo (mật khẩu chung `123456`):**
  - **Khách hàng:** `khach_trung`
  - **Chủ quán Highlands:** `chuquan_highlands`
  - **Tài xế (Shipper):** `shipper_nam`
- **Kiểm thử song song siêu nhẹ (1 Máy ảo + Chrome):** Mở trực tiếp file `Test_SongSong_Realtime.html` bằng trình duyệt đặt cạnh máy ảo Android để kiểm chứng đồng bộ Socket.IO giữa 3 vai trò.
