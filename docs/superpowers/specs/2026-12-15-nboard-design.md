# NBoard — Design

Ngày: 2026-12-15

## Ý định

Bàn phím Android riêng cho tiếng Việt, mã nguồn mở, thay thế Laban Key + Gboard. Lý do: Laban Key lâu không cập nhật; Gboard tiện nhưng UI bảng nhớ tạm và chọn văn bản không dễ nhìn bằng Laban; cả hai không có sticker tạo từ ảnh trong máy.

## Mục tiêu

- Gõ tiếng Việt Telex (và VNI nếu rẻ) mượt, ngang trải nghiệm Laban Key.
- Bảng nhớ tạm (clipboard) và giao diện chọn văn bản dễ nhìn.
- Tab sticker cạnh tab emoji: tạo sticker từ ảnh (cắt/tách nền cơ bản), lưu trong app, gửi vào bất kỳ app nào hỗ trợ Commit Content API.
- Mã nguồn mở, không cần Internet để gõ.
- Nhẹ: không ăn nhiều RAM/CPU. IME là tiến trình thường trú nên giữ bộ nhớ thấp (mục tiêu: cùng bậc với FlorisBoard, ưu tiên dưới ~100–150MB RSS khi dùng bình thường), không giữ bitmap/ảnh chưa cần trong bộ nhớ.

## Không phải mục tiêu (MVP)

- Gõ trượt (glide typing), gợi ý từ thông minh bằng AI/cloud.
- Tách nền AI chất lượng cao (dùng tay cắt/chọn vùng trước; ML Kit/MediaPipe xem xét sau).
- Sticker marketplace, đồng bộ đám mây, iOS, tablet/foldable.
- Bàn phím tiếng Anh gợi ý từ nâng cao.

## Anti-goals

- Không gửi dữ liệu gõ ra mạng.
- Không nhồi tính năng làm nặng IME service.
- Không chạy service nền thường trú thêm, không nạp model AI vào tiến trình bàn phím.

## Ràng buộc

- Android minSdk theo FlorisBoard (kiểm tra khi fork).
- Commit Content API: Android 7.1+ (API 25). App đích phải khai báo `EditorInfo.contentMimeTypes` (PNG/GIF/WebP); app không hỗ trợ thì fallback dán ảnh hoặc share sheet.
- Dự án dùng quy trình trong `Claude_Code_Workflow.md`.

## Phương án đã xem

1. **Fork FlorisBoard (Kotlin, Apache-2.0)** — chọn. Đã có IME service, bố cục phím, dictionary đa ngôn ngữ, emoji, clipboard, theme. Giấy phép Apache-2.0 rộng rãi. Nhược: UI hiện tại của FlorisBoard phải sửa nhiều để giống Laban.
2. Fork FUTO Keyboard — engine tốt nhưng C++, nguồn mirror không rõ giấy phép trên GitHub, khó sửa UI.
3. Fork HeliBoard — gọn nhưng ít thành phần hiện đại, phải kiểm tra giấy phép.
4. Viết mới Kotlin — kiểm soát tối đa nhưng mất nhiều tháng trước khi dùng được.

## Quyết định đã chốt

- Nền: fork FlorisBoard **v0.5.2 stable** (commit `2e82060`), không dùng `main` vì `main` là keyboard3 thử nghiệm; thêm remote `upstream`, chỉ cherry-pick khi cần.
- Telex: mặc định đặt dấu **kiểu cũ** (`hòa`, `thúy`, `khỏe`) giống Gboard/Laban Key; có tùy chọn kiểu mới (`hoà`, `thuý`, `khoẻ`) trong settings.
- VNI: ngoài MVP, làm sau.
- Tạo sticker: nút `+` trong tab sticker mở Photo Picker → crop/tách nền trong màn hình NBoard. MVP lưu PNG; file chọn sẵn GIF/WebP giữ nguyên định dạng khi gửi.
- Clipboard: không bắt nội dung ở ô mật khẩu; giữ ~500 mục gần nhất, mục ghim không tự xóa. Android 10+ chỉ đọc khi bàn phím hiển thị.

## Thiết kế

### Nền tảng
Fork `florisboard/florisboard` vào repo `NBoard`, giữ giấy phép Apache-2.0 và ghi công bản gốc. Chuyển toàn bộ namespace/applicationId sang riêng (`com.nboard.keyboard` hoặc tương đương) để cài song song FlorisBoard.

### Telex
- Engine Telex tách riêng, thuần Kotlin, không phụ thuộc UI (dễ test đơn vị).
- Hỗ trợ quy tắc: đặt dấu tự do, tự khôi phục từ tiếng Anh khi gõ sai, bỏ dấu khi xoá, phân biệt `w` đầu từ (`web`, `wifi`).
- Có thể tham khảo ý tưởng/thuật toán của VietTelex (MIT), nhưng giữ bản quyền rõ ràng.
- Tích hợp vào luồng soạn thảo của FlorisBoard (composing text).

### Bảng nhớ tạm (clipboard)
- Dùng màn hình clipboard của FlorisBoard làm nền, đổi UI: danh sách dễ đọc, ghim, xoá nhanh.
- Ghi chú: Android 10+ chặn app đọc clipboard nền; chỉ đọc khi bàn phím hiển thị.

### Chọn văn bản
- UI chọn văn bản: nút di chuyển con trỏ/đánh dấu dễ nhìn, thao tác copy/cut/paste.
- Phạm vi: dùng thanh chọn văn bản trong bàn phím (nút mũi tên, chọn từ/dòng), không đụng system selection handles của app.

### Sticker
- Lưu file ảnh trong app storage, metadata trong Room DB.
- Tạo sticker: chọn ảnh từ Gallery → crop/vùng chọn → lưu PNG (nền trong suốt nếu người dùng xoá nền bằng công cụ đơn giản).
- Tab sticker nằm trong bảng emoji của bàn phím.
- Gửi: `InputConnectionCompat.commitContent()` qua `FileProvider` của NBoard với MIME `image/png` (và `image/gif`/`image/webp` khi file là các định dạng đó).
- Kiểm tra `EditorInfo.contentMimeTypes` trước khi gửi; không hỗ trợ thì fallback: dán ảnh vào clipboard hoặc mở share sheet.
- Không gọi `commitContent` khi đang có composing text.
- Bộ nhớ: thumbnail sticker decode theo kích thước cần, dùng `Bitmap` tái chế/glide hoặc tương đương, không nạp toàn bộ thư viện ảnh vào RAM; màn hình sticker chỉ giữ bitmap đang hiển thị.

### Quy trình repo
Tạo theo `Claude_Code_Workflow.md`: `CLAUDE.md`, `REVIEW.md`, `.claude/skills/verify/SKILL.md`, `.claude/skills/steward/SKILL.md`, `.github/pull_request_template.md`, `CODEOWNERS`, CI GitHub Actions (build + unit test + lint).

## Để cho người triển khai quyết

- Cấu trúc package cụ thể, tên module.
- Có bỏ bớt module/view nào của FlorisBoard không (giữ nguyên tối đa để giảm diff).
- Công cụ cắt ảnh và xoá nền đơn giản ban đầu.
- Chi tiết bố cục UI từng màn hình (làm cùng lúc với plan).
