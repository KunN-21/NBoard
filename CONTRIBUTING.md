# Đóng góp cho NBoard

Issue và pull request viết bằng tiếng Việt hoặc tiếng Anh đều được.

## Báo lỗi

Ghi rõ:

- Phiên bản NBoard, máy và phiên bản Android.
- App đang gõ, chuỗi phím đã bấm, kết quả mong đợi và kết quả thực tế.
- Nhật ký lỗi nếu bàn phím bị dừng. Hãy xóa thông tin riêng tư trước khi gửi.

## Gửi code

1. Viết code giống code xung quanh.
2. Engine Telex là Kotlin thuần, không phụ thuộc Android. Mọi thay đổi trong đó cần unit test.
3. Không thêm quyền Internet, dịch vụ chạy nền hay mô hình AI vào bàn phím.
4. Chạy `./gradlew testDebugUnitTest :app:lintDebug`, rồi gõ thử trên máy hoặc emulator.
5. Trong pull request, ghi rõ đã thử gì; thay đổi giao diện cần kèm ảnh chụp.

Dữ liệu hoặc code lấy từ nơi khác phải có giấy phép tương thích Apache-2.0 và được ghi trong `NOTICE.md`.

Đóng góp của bạn được phát hành theo giấy phép Apache-2.0.
