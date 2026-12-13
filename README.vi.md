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

Discord Rich Presence cần ứng dụng Discord desktop đang chạy trên PC. Lucid
Player gửi metadata phát nhạc qua mạng nội bộ tới companion nhỏ trên PC.
Companion kết nối với phiên Discord trên máy tính; không yêu cầu mật khẩu
Discord hay OAuth token và không nhận âm thanh hoặc tệp ảnh bìa.

### Cài companion trên PC

1. Vào [Discord Developer Portal](https://discord.com/developers/applications),
   tạo application và sao chép **Application ID**. Đây không phải mật khẩu.
   Nếu muốn hiển thị ảnh tĩnh, tải ảnh lên Rich Presence assets và ghi lại
   asset key.
2. Cài Discord desktop, đăng nhập và để ứng dụng chạy trên PC.
3. Cài **Python 3.12 trở lên** từ
   [trang tải Python chính thức](https://www.python.org/downloads/). Chọn
   bản stable có installer phù hợp với hệ điều hành. Trang Python 3.11.18
   trong hình là bản cập nhật bảo mật chỉ phát hành mã nguồn, không có
   installer; hãy dùng trang Downloads chính. Hướng dẫn này khuyến nghị
   Python 3.12, phiên bản đã được kiểm thử với companion. Nếu cài Python 3
   phiên bản mới hơn, hãy thay số phiên bản trong các lệnh bên dưới cho phù
   hợp.
4. Tải hoặc clone repository trên PC, mở terminal tại thư mục gốc rồi tạo
   môi trường Python riêng.

   **Windows PowerShell:**

   ```powershell
   py -3.12 --version
   py -3.12 -m venv .venv
   .\.venv\Scripts\Activate.ps1
   python -m pip install --upgrade pip
   python -m pip install -r scripts\requirements-discord-rpc.txt
   ```

   Nếu lệnh `py -3.12` không nhận diện được, cài Python từ python.org và bật
   Python Launcher trong trình cài đặt. Nếu PowerShell chặn kích hoạt môi
   trường, chạy các lệnh sau trong Command Prompt:

   ```bat
   py -3.12 -m venv .venv
   .venv\Scripts\activate.bat
   python -m pip install --upgrade pip
   python -m pip install -r scripts\requirements-discord-rpc.txt
   ```

   **macOS hoặc Linux:**

   ```shell
   python3 --version
   python3 -m venv .venv
   source .venv/bin/activate
   python -m pip install --upgrade pip
   python -m pip install -r scripts/requirements-discord-rpc.txt
   ```

   Xác nhận `python3 --version` là Python 3.12 trở lên. Nếu phiên bản thấp
   hơn, dùng executable có số phiên bản bạn đã cài (ví dụ `python3.12`).
   Trên Linux, nếu không tạo được môi trường vì thiếu `venv`, hãy cài gói
   `python3-venv` của bản phân phối.
5. Đặt Application ID rồi chạy companion từ thư mục gốc repository. Các
   biến asset key là tùy chọn và phải khớp chính xác với key ảnh đã tải lên
   cùng Discord application.

   **Windows PowerShell:**

   ```powershell
   $env:DISCORD_CLIENT_ID = "your-application-id"
   $env:DISCORD_LARGE_IMAGE_KEY = "lucid-player"
   $env:DISCORD_SMALL_IMAGE_KEY = "artist"
   python scripts\discord_rpc_companion.py
   ```

   **macOS hoặc Linux:**

   ```shell
   export DISCORD_CLIENT_ID="your-application-id"
   export DISCORD_LARGE_IMAGE_KEY="lucid-player"
   export DISCORD_SMALL_IMAGE_KEY="artist"
   python scripts/discord_rpc_companion.py
   ```

   Có thể bỏ hai biến ảnh nếu không dùng asset tĩnh. Giữ terminal mở khi sử
   dụng companion. Chương trình in địa chỉ IPv4 riêng và pairing token; token
   cũng được lưu tại `~/.lucid-discord-rpc/pairing.token` (trên Windows nằm
   trong thư mục home của tài khoản).
6. Trên Android, mở menu và chọn **Discord RPC**. Nhập chỉ địa chỉ IPv4 riêng
   của PC (không nhập `http://` hoặc `:46321`), dán pairing token, bật Rich
   Presence, nhấn **Kiểm tra kết nối**, rồi lưu cài đặt. Điện thoại và PC
   phải dùng cùng mạng Wi-Fi/LAN đáng tin cậy.

### Khi Android không kết nối được

- Kiểm tra terminal companion vẫn báo đang lắng nghe, Discord desktop đang
  mở/đăng nhập và điện thoại với PC đang cùng mạng.
- Nhập đúng IPv4 riêng do companion in ra. Không nhập `localhost`, IP của
  điện thoại, IP công cộng hoặc số cổng; ứng dụng tự dùng cổng `46321`.
- Trên Windows, cho phép ứng dụng Python nhận kết nối trong mục **Private
  networks** của Windows Defender Firewall. Trên macOS/Linux, cho phép
  companion nhận kết nối từ mạng nội bộ đáng tin cậy. Không mở cổng trên
  mạng công cộng.
- Tạm tắt VPN và tránh Wi-Fi khách hoặc tùy chọn **AP/client isolation** của
  router, vì các thiết lập này chặn thiết bị trong cùng Wi-Fi liên lạc với
  nhau.
- Kiểm tra pairing token đã được sao chép đầy đủ. Nếu token bị lộ, dừng
  companion, xóa `~/.lucid-discord-rpc/pairing.token` rồi chạy lại để tạo
  token mới.

Companion xác thực yêu cầu bằng pairing token và chỉ nhận metadata phát
nhạc; không nhận lệnh điều khiển từ xa. Kết nối LAN sử dụng HTTP, vì vậy chỉ
dùng mạng đáng tin cậy và tuyệt đối không chuyển tiếp cổng `46321` ra
Internet. Android chỉ kết nối tới địa chỉ IPv4 riêng. Discord giới hạn tần
suất cập nhật presence nên companion gộp các thay đổi liên tiếp.

## Quyền truy cập

Lucid Player cần quyền truy cập âm thanh trên thiết bị để tạo và quét thư
viện nhạc. Ứng dụng cũng sử dụng quyền thông báo và foreground service để
hiển thị thông báo phát nhạc và tiếp tục phát nhạc nền.
