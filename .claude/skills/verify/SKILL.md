---
name: verify
description: Chạy app và kiểm tra thay đổi end to end trên thiết bị/emulator. Dùng trước khi commit.
---

1. Build và cài: `./gradlew installDebug` (Windows: `gradlew.bat installDebug`).
2. Bật NBoard làm bàn phím:
   - `adb shell ime enable <applicationId>/dev.patrickgold.florisboard.FlorisImeService`
   - `adb shell ime set <applicationId>/dev.patrickgold.florisboard.FlorisImeService`
   - Thay `<applicationId>` bằng `applicationId` trong `app/build.gradle.kts`; nếu đổi namespace/package service thì cập nhật tên lớp.
3. Mở một app có ô nhập (Messages, Notes...), focus ô nhập để bàn phím hiện.
4. Chạy đúng luồng vừa đổi:
   - Telex: gõ `tieengs vieetj` → `tiếng việt`; gõ `web`, `wifi` giữ nguyên; gõ `thanhks` không thành `thánk`.
   - Clipboard: copy vài đoạn, mở bảng nhớ tạm, chọn dán.
   - Sticker: tạo sticker, mở tab sticker cạnh emoji, gửi vào app đích; thử app không hỗ trợ để xem fallback.
5. Chụp screenshot (`adb exec-out screencap -p > /tmp/nboard.png`) hoặc `adb logcat` liên quan làm bằng chứng.
6. Báo cáo các bước đã chạy và kết quả thấy được. Không báo thành công nếu thiếu bằng chứng.
