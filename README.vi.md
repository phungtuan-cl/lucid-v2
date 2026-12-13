# Lucid Player

[English](README.md) | **Tiếng Việt**

Lucid Player là trình phát nhạc ngoại tuyến dành cho Android. Ứng dụng quét
các tệp âm thanh trên thiết bị và cung cấp thư viện, danh sách phát cùng các
điều khiển phát nhạc mà không cần dịch vụ nhạc trực tuyến.

## Tính năng

- Duyệt bài hát, nghệ sĩ, album, thư mục và danh sách phát.
- Tìm kiếm trong thư viện nhạc trên thiết bị.
- Xem bài hát đã phát gần đây và nhạc mới được thêm.
- Tạo danh sách phát và quản lý bài hát yêu thích.
- Phát một lựa chọn hoặc toàn bộ danh sách; phát ngẫu nhiên và lặp lại bài
  hát hoặc hàng đợi.
- Điều khiển phát nhạc trong ứng dụng, từ thông báo và các nút điều khiển
  media của Android.
- Hiển thị ảnh bìa được nhúng trong tệp nhạc nếu có.
- Sử dụng hẹn giờ ngủ và mở bảng hiệu ứng âm thanh hệ thống nếu thiết bị hỗ trợ.
- Quét nhạc trên thiết bị và loại trừ thư mục hoặc bài hát ngắn hơn 60 giây.
- Tùy chỉnh màu nhấn, hình nền ứng dụng và logo trong ứng dụng bằng ảnh JPG,
  PNG hoặc SVG. Có thể ghim logo tùy chỉnh làm lối tắt trên màn hình chính
  nếu trình khởi chạy hỗ trợ; biểu tượng ứng dụng đã cài đặt không thay đổi.
- Gửi trạng thái phát nhạc lên Discord Rich Presence trên máy tính thông qua
  companion tùy chọn chạy trong mạng nội bộ.
- Trên Android 16 trở lên, hiển thị Live Update có tiến trình phát nhạc.

Lucid Player cung cấp metadata và trạng thái phát qua media session của
Android. Giao diện hệ thống hoặc phần mềm của nhà sản xuất có thể sử dụng
thông tin này trên màn hình khóa hoặc bề mặt media, chẳng hạn Origin Island
của vivo trên thiết bị được hỗ trợ. Android và nhà sản xuất quyết định giao
diện cụ thể cũng như khả năng hiển thị.

## Yêu cầu

- Android 8.0 (API 26) trở lên.
- Application ID Android: `logzince.player`.
- Android Studio và Android SDK 36 để build ứng dụng.
- JDK 17, Android Gradle Plugin 8.9.1 và Gradle 8.11.1.

Đồng bộ playlist YouTube Music cần Google Play services, tài khoản Google và
OAuth Android client được đăng ký cho `logzince.player` cùng chứng chỉ ký
của APK được cài đặt. Application ID này khác `com.lucid.player` trước đây,
do đó Android xem đây là ứng dụng riêng thay vì bản cập nhật của package cũ.

## Build

Mở thư mục gốc của repository trong Android Studio và build cấu hình `app`,
hoặc chạy lệnh sau từ thư mục gốc sau khi cài Gradle 8.11.1 và cấu hình
Android SDK:

```shell
gradle assembleDebug --no-daemon
```

APK debug được tạo tại:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Repository không có Gradle wrapper. GitHub Actions cài Gradle 8.11.1, build
APK debug khi có push hoặc chạy workflow thủ công, rồi lưu artifact tên
`LucidPlayer-apk`.

## Đồng bộ playlist YouTube Music

Tính năng này đăng nhập bằng Google và sử dụng YouTube Data API v3 với scope
chỉ đọc `youtube.readonly` để sao chép tên playlist và metadata bài hát vào
Lucid Player. Ứng dụng yêu cầu xác nhận trước khi bắt đầu kết nối và hiển thị
tài khoản đăng nhập cùng số playlist sau khi đồng bộ thành công. Ứng dụng
không tải lên, chỉnh sửa hoặc xóa playlist.

Lucid Player không phát trực tiếp âm thanh YouTube. Chọn bài hát đã đồng bộ
để mở trong ứng dụng YouTube Music chính thức (hoặc trình duyệt nếu chưa cài
ứng dụng). Lời bài hát được tìm riêng qua LRCLIB; Lucid Player không nhận
được vị trí phát từ ứng dụng YouTube Music bên ngoài.

### Cấu hình Google Cloud

OAuth client cần được cấu hình bởi nhà phát triển APK. Người dùng không cần
thêm client ID hoặc client secret vào ứng dụng.

1. Trong [Google Cloud Console](https://console.cloud.google.com/), tạo hoặc
   chọn một project, sau đó bật **YouTube Data API v3** tại **APIs & Services
   → Library**.
2. Cấu hình màn hình đồng ý OAuth. Nhập tên ứng dụng và email hỗ trợ; chọn
   **External** nếu dùng tài khoản Google cá nhân. Khi ứng dụng vẫn ở chế độ
   thử nghiệm, thêm tài khoản của bạn trong mục **Test users**.
3. Vào **APIs & Services → Credentials**, tạo **OAuth client ID** loại
   **Android**. Nhập chính xác application ID `logzince.player` và dấu vân
   tay SHA-1 của chứng chỉ ký APK sẽ cài. Không tạo Web application client
   cho luồng đăng nhập Android này và không đưa client secret vào mã nguồn
   Android.
4. Đăng ký mọi chứng chỉ ký được dùng để thử nghiệm và phân phối. Với APK
   debug build trên máy tính, lấy SHA-1 bằng lệnh:

   ```shell
   keytool -list -v -alias androiddebugkey \
     -keystore ~/.android/debug.keystore \
     -storepass android -keypass android
   ```

   Dùng chứng chỉ của đúng APK đang cài, không lấy dấu vân tay từ máy tính
   hoặc lần chạy CI khác. APK ký phát hành cần SHA-1 của chứng chỉ phát
   hành. Nếu dùng Google Play App Signing, đăng ký chứng chỉ **App signing
   key certificate** trong Play Console cho bản cài từ Play.
5. Cài APK, đảm bảo thiết bị có Google Play services phiên bản mới và có
   Internet.
6. Trong Lucid Player, mở **Danh sách → YouTube Music → Đồng bộ playlist
   YouTube Music** (hoặc chọn mục tương tự trong menu ứng dụng). Xem thông
   báo kết nối và nhấn **Tiếp tục**.
7. Chọn tài khoản Google. Sau khi đăng nhập tài khoản thành công, Google sẽ
   hiện một bước xác nhận riêng để cấp quyền đọc playlist YouTube. Chấp nhận
   quyền chỉ đọc này. Lucid sẽ lấy access token rồi gọi YouTube Data API v3
   để tải playlist và thông tin bài hát. Khi hoàn tất, ứng dụng xác nhận tài
   khoản cùng số playlist; playlist sẽ xuất hiện trong mục YouTube Music.
   Đăng nhập tài khoản thành công chưa đồng nghĩa đã cấp quyền truy cập API
   YouTube.

### Khắc phục lỗi đăng nhập và kết nối

- **Lỗi đăng nhập Google 10 (`DEVELOPER_ERROR`)**: thường do sai package name
  hoặc SHA-1 trong Android OAuth client. Xác nhận APK đang cài dùng
  `logzince.player`, đăng ký đúng chứng chỉ ký rồi chờ cấu hình Google Cloud
  cập nhật trước khi thử lại.
- **Từ chối hoặc hủy quyền**: thử kết nối lại và chấp nhận quyền YouTube chỉ
  đọc. Không thể đồng bộ playlist nếu thiếu quyền này.
- **Đăng nhập tài khoản thành công nhưng không tải được playlist**: hoàn tất
  bước xác nhận quyền YouTube chỉ đọc sau khi chọn tài khoản. Ứng dụng sẽ
  hiển thị mã HTTP và nguyên nhân API để phân biệt API chưa bật, thiếu scope,
  hết quota hoặc lỗi mạng. Nút **Thử lại** sẽ yêu cầu cấp quyền lại.
- **HTTP 403 / access not configured**: bật YouTube Data API v3 trong cùng
  Google Cloud project với Android OAuth client. Nếu màn hình đồng ý OAuth
  đang ở chế độ thử nghiệm, hãy kiểm tra tài khoản đã nằm trong danh sách
  **Test users**.
- **Lỗi mạng hoặc API**: kiểm tra kết nối Internet, cập nhật Google Play
  services rồi thử lại. Ứng dụng chỉ xác nhận đồng bộ sau khi các yêu cầu
  playlist hoàn tất thành công.
- **Không thấy playlist**: kiểm tra tài khoản Google đã đăng nhập có
  playlist hiển thị hay chưa, sau đó đồng bộ lại. Video riêng tư hoặc đã xóa
  có thể không xuất hiện trong danh sách bài hát.

## Discord Rich Presence companion

Discord RPC cần ứng dụng Discord trên máy tính, vì vậy Lucid Player gửi
metadata bài hát qua mạng nội bộ tới một companion nhỏ chạy trên PC.
Companion sử dụng phiên Discord trên PC; không yêu cầu mật khẩu Discord hay
OAuth token. Ứng dụng không gửi âm thanh hoặc tệp ảnh bìa. Có thể chọn hiển
thị ảnh và huy hiệu tĩnh được tải lên phần Rich Presence assets của Discord
Developer Application.

1. Tạo Discord Developer Application và sao chép Application ID. Nếu muốn,
   tải ảnh tĩnh lên và ghi lại asset key.
2. Trên PC, cài Python 3.9 trở lên rồi chạy:

   ```shell
   python -m pip install -r scripts/requirements-discord-rpc.txt
   ```

3. Đặt biến `DISCORD_CLIENT_ID` thành Application ID. Có thể đặt thêm
   `DISCORD_LARGE_IMAGE_KEY` và `DISCORD_SMALL_IMAGE_KEY` thành asset key đã
   tải lên. Ví dụ trong PowerShell:

   ```powershell
   $env:DISCORD_CLIENT_ID = "your-application-id"
   $env:DISCORD_LARGE_IMAGE_KEY = "lucid-player"
   $env:DISCORD_SMALL_IMAGE_KEY = "artist"
   ```

   Mở Discord trên máy tính, sau đó chạy:

   ```shell
   python scripts/discord_rpc_companion.py
   ```

   Companion in ra địa chỉ IPv4 riêng và pairing token ngẫu nhiên. Giữ token
   bí mật.
4. Trên Android, mở menu, chọn **Discord RPC**, nhập địa chỉ PC và pairing
   token, bật Rich Presence rồi chọn **Kiểm tra kết nối**.

Hai thiết bị phải ở cùng mạng nội bộ đáng tin cậy. Companion xác thực từng
yêu cầu bằng pairing token và chỉ nhận metadata trạng thái; không nhận lệnh
điều khiển từ xa. Kết nối LAN sử dụng HTTP, vì vậy chỉ dùng mạng đáng tin cậy
và không mở/chuyển tiếp cổng 46321 ra Internet. Android chỉ kết nối tới địa
chỉ IPv4 riêng. Discord giới hạn tần suất cập nhật RPC nên companion gộp các
thay đổi liên tiếp. Người dùng tự cấu hình Discord Application ID và asset
key tĩnh nếu muốn dùng.

## Quyền truy cập

Lucid Player cần quyền truy cập âm thanh trên thiết bị để tạo và quét thư
viện nhạc. Ứng dụng cũng sử dụng quyền thông báo và foreground service để
hiển thị thông báo phát nhạc và tiếp tục phát nhạc nền.
