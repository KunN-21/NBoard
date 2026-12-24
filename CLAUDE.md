# NBoard

Bàn phím Android tiếng Việt, fork từ FlorisBoard v0.5.2 commit `2e82060251897226c0739b9f52d1d051b02305fb` (Kotlin, Apache-2.0). Design: `docs/superpowers/specs/2026-12-15-nboard-design.md`.

## Lệnh

- Build debug: `./gradlew assembleDebug` (Windows: `gradlew.bat assembleDebug`)
- Test đơn vị: `./gradlew testDebugUnitTest`
- Lint: `./gradlew lintDebug`
- Cài lên máy/emulator: `./gradlew installDebug`, rồi bật IME bằng skill `verify`.
- Trước khi commit: chạy `scripts/check.sh` (test + lint + build + kiểm tra quyền Internet) + skill `verify`.
- Quy trình từ issue đến phát hành: `docs/WORKFLOW.md`.

## Quy ước

- Viết code giống code xung quanh trong file/module đang sửa.
- Engine Telex thuần Kotlin, không phụ thuộc Android/UI, có unit test riêng.
- Không thêm quyền Internet vào app chính.
- Giữ ghi công FlorisBoard và giấy phép Apache-2.0.
- Nhẹ là yêu cầu: IME thường trú, không thêm service nền, không nạp model AI/ảnh lớn vào RAM; decode ảnh sticker theo kích thước cần.
- Non-goals MVP: glide typing, gợi ý AI/cloud, tách nền AI chất lượng cao, sticker marketplace.

## Gotchas

- Android 10+ chặn đọc clipboard nền: chỉ đọc khi bàn phím hiển thị.
- `commitContent()` không được gọi khi đang có composing text.
- Sticker chỉ gửi được vào app khai báo `EditorInfo.contentMimeTypes`; app không hỗ trợ phải fallback dán ảnh/share sheet.
- `applicationId` phải khác FlorisBoard để cài song song.

## Khi nào dừng hỏi

Chỉ dừng hỏi khi không thể tiếp tục nếu thiếu người, hoặc trước việc phá hủy/xóa dữ liệu/force-push/thay đổi ngoài repo.

## Báo cáo cuối mỗi lượt

3 mục: **Blocked on me**, **Changed**, **Found**.
