# Lucid Player 2.0

Trình phát nhạc offline cho Android 8+ (compileSdk 36, targetSdk 36 = Android 16).

## Build
- Android Studio (Meerkat 2024.3.1 Patch 1 trở lên): File > Open > Build > Build APK(s)
- Hoặc đẩy lên GitHub: tab Actions > Build APK > tải artifact LucidPlayer-apk
- Cài vào máy: adb install -r app-debug.apk

Yêu cầu: AGP 8.9.1, Gradle 8.11.1, JDK 17.

## Cấu trúc giao diện (theo video vivo Music + giao diện Lucid bản đầu)
- Thư viện: 4 tab Danh sách / Bài hát / Nghệ sĩ / Album, tìm kiếm, menu ba chấm
- Mini player ở đáy (thanh tiến trình, phát/tiếp, hàng chờ); chạm để mở màn Đang phát
- Đang phát: giữ nguyên giao diện Lucid bản đầu (ảnh bìa, tiêu đề, nút +, thanh tiến trình, điều khiển, âm lượng)
  - nút + = thêm/bỏ Yêu thích
- Chi tiết album / nghệ sĩ / thư mục / danh sách phát, có nút Phát tất cả
- Quét nhạc: lọc bài dưới 60 giây, bỏ qua thư mục
- Menu: Quét nhạc, Hiệu ứng âm thanh, Hẹn giờ tắt nhạc
- Nhấn giữ một bài: thêm Yêu thích / thêm vào danh sách phát

## Thông báo phát nhạc
- MediaSessionCompat (androidx.media) gắn vào Notification.MediaStyle
- MediaMetadata đầy đủ: tên bài, ca sĩ, album, thời lượng, ảnh bìa (ALBUM_ART, ART, DISPLAY_ICON)
- Android 16 (API 36+): xin Live Update (setRequestPromotedOngoing + setShortCriticalText)
