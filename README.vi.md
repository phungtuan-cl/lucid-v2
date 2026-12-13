# Lucid Player

[English](README.md) | **Tiếng Việt**

Lucid Player là trình phát nhạc Android cho các tệp âm thanh trên thiết bị.
Giao diện và bộ lọc thư viện được viết bằng Rust với Slint; một lớp Kotlin
gọn nhẹ đảm nhiệm MediaStore và phát nhạc nền bằng MediaPlayer/MediaSession.

## Tính năng

- Quét và tìm kiếm nhạc được Android MediaStore lập chỉ mục; không giới hạn
  theo danh sách phần mở rộng tệp cố định.
- Nhận diện MP4/M4V có track âm thanh và hiển thị như bài hát.
- Phát, tạm dừng, chuyển bài và tua trong giao diện Slint, thông báo và các
  điều khiển media Android.
- Phát nền bằng Android MediaPlayer và MediaSession.

Lucid Player gửi metadata phát nhạc qua media session của Android. Giao diện
tương thích có thể hiển thị điều khiển trên màn hình khóa hoặc các bề mặt
media khác; hình thức và khả năng hiển thị tùy thuộc Android và nhà sản xuất.

## Yêu cầu

- Android 8.0 (API 26) trở lên.
- Application ID: `logzince.player`.
- Android SDK 36, JDK 17, Android Gradle Plugin 8.9.1 và Gradle 8.11.1.
- Rust toolchain, target `aarch64-linux-android`, Android NDK r30 trở lên và
  `cargo-ndk`.

## Build

Tạo thư viện Rust cho Android rồi build APK:

```shell
rustup target add aarch64-linux-android
cargo install cargo-ndk --locked
cargo ndk -t arm64-v8a --platform 26 -o app/src/main/jniLibs build --release --lib
gradle assembleDebug --no-daemon
```

APK debug nằm tại `app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions
cài toolchain Android và Rust, build APK khi có push hoặc chạy workflow thủ
công, rồi lưu artifact tên `LucidPlayer-apk`.

## Tương thích âm thanh

MediaStore của Android quyết định các tệp âm thanh nào được phát hiện, không
dựa trên danh sách phần mở rộng cố định. MP4/M4V chỉ được thêm khi
MediaExtractor của Android tìm thấy track âm thanh. Việc phát vẫn phụ thuộc
codec trên thiết bị; phần mở rộng hoặc container không bảo đảm tệp giải mã
được. Ứng dụng xin quyền video để kiểm tra các container này.

## Quyền truy cập

Lucid Player cần quyền âm thanh để quét và phát nhạc, quyền video để tìm
MP4/M4V có track âm thanh, cùng quyền thông báo và foreground service để phát
nhạc nền.
