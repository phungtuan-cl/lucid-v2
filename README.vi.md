# Lucid Player

[English](README.md) | **Tiếng Việt**

Lucid Player là trình phát nhạc Android tập trung vào các tệp âm thanh lưu
trên thiết bị. Ứng dụng quét và sắp xếp thư viện nhạc cục bộ, tạo danh sách
phát và điều khiển phát nhạc mà không cần kết nối tài khoản dịch vụ nhạc.

## Tính năng

- Duyệt bài hát, nghệ sĩ, album, thư mục và danh sách phát.
- Tìm kiếm nhạc cục bộ; xem bài hát phát gần đây và nhạc mới được thêm.
- Tạo danh sách phát và quản lý bài hát yêu thích.
- Phát ngẫu nhiên và lặp lại bài hát hoặc hàng đợi.
- Điều khiển phát nhạc trong ứng dụng, từ thông báo và các nút media Android.
- Hiển thị ảnh bìa được nhúng trong tệp nhạc nếu có.
- Nhập lời bài hát từ tệp `.lrc` hoặc `.txt`, hoặc tìm lời trực tuyến qua
  LRCLIB.
- Sử dụng hẹn giờ ngủ và bảng hiệu ứng âm thanh hệ thống nếu thiết bị hỗ trợ.
- Quét nhạc trên thiết bị và loại trừ thư mục hoặc bài hát ngắn hơn 60 giây.
- Tùy chỉnh màu nhấn, hình nền và logo trong ứng dụng bằng ảnh JPG, PNG hoặc
  SVG. Có thể ghim logo tùy chỉnh làm lối tắt màn hình chính nếu launcher hỗ
  trợ.
- Trên Android 16 trở lên, hiển thị Live Update có tiến trình phát nhạc.

Lucid Player cung cấp metadata phát nhạc qua media session của Android. Giao
diện tương thích có thể hiển thị nút điều khiển trên màn hình khóa hoặc các
bề mặt media khác. Giao diện và khả năng hiển thị phụ thuộc Android và nhà
sản xuất thiết bị.

## Yêu cầu

- Android 8.0 (API 26) trở lên.
- Application ID: `logzince.player`.
- Android Studio và Android SDK 36.
- JDK 17, Android Gradle Plugin 8.9.1 và Gradle 8.11.1.

## Build

Mở thư mục gốc repository trong Android Studio và build cấu hình `app`, hoặc
chạy lệnh sau tại thư mục gốc sau khi cài Gradle 8.11.1 và cấu hình Android
SDK:

```shell
gradle assembleDebug --no-daemon
```

APK debug được tạo tại
`app/build/outputs/apk/debug/app-debug.apk`. Repository không có Gradle
wrapper. GitHub Actions cài Gradle 8.11.1, build APK khi có push hoặc chạy
workflow thủ công, rồi lưu artifact tên `LucidPlayer-apk`.

## Lời bài hát

Khi đang phát bài hát cục bộ, mở giao diện lời để tìm trên LRCLIB hoặc nhập
tệp `.lrc`/`.txt` trên thiết bị. Lời LRC có mốc thời gian có thể chạy theo
tiến trình phát. Tìm lời trực tuyến cần kết nối Internet; lời đã nhập được
lưu cục bộ.

## Quyền truy cập

Lucid Player cần quyền truy cập âm thanh trên thiết bị để quét và phát thư
viện nhạc cục bộ. Ứng dụng cần Internet cho tính năng tìm lời trực tuyến,
cùng quyền thông báo và foreground service để hiển thị điều khiển và phát
nhạc nền.
