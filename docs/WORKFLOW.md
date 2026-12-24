# Quy trình làm việc của NBoard

Áp dụng cho mọi người góp code, dùng công cụ AI hay không.

Nguyên tắc: **chưa có bằng chứng thì chưa xong.** Bằng chứng là output của lệnh, ảnh chụp hoặc video, không phải câu "đã chạy tốt".

## Các bước

| Bước | Việc cần làm | Xong khi |
|---|---|---|
| 1. Issue | Báo lỗi hoặc đề xuất theo mẫu. Lỗi chính tả, sửa nhỏ thì bỏ qua bước này. | Người khác đọc và hiểu vấn đề |
| 2. Nhánh | Fork, tạo nhánh `fix/...`, `feat/...` hoặc `docs/...` từ `main`. | Một nhánh chỉ làm một việc |
| 3. Code | Sửa lỗi: viết test thất bại trước, rồi sửa. Tính năng lớn: chốt cách làm trong issue trước. | Test mới chạy qua |
| 4. Kiểm tra | Chạy `scripts/check.sh`, rồi gõ thử trên máy hoặc emulator. | In ra `OK` và đã thử đúng luồng vừa đổi |
| 5. Tự đọc lại | Đọc diff của mình theo [REVIEW.md](../REVIEW.md). | Không còn code thừa hoặc file lạ |
| 6. Pull request | Điền đủ mẫu, kèm bằng chứng. | CI xanh |
| 7. Review | Trả lời mọi góp ý: sửa, hoặc nêu lý do không sửa. | Người duyệt đồng ý |
| 8. Merge | Người bảo trì squash merge. | Có trên `main` |

Sau ba vòng review mà chưa thống nhất, dừng lại và chốt cách làm trong issue.

`scripts/check.sh` chạy unit test, lint, build và kiểm tra app không có quyền Internet. CI chạy cùng script này. Trên Windows, chạy bằng Git Bash.

## Mức rủi ro

| Mức | Ví dụ | Cần có |
|---|---|---|
| Thấp | Tài liệu, bản dịch, test | CI xanh |
| Vừa | Giao diện, cài đặt, sticker, bảng nhớ tạm, từ điển | Thêm ảnh chụp trước và sau |
| Cao | Telex, tự sửa lỗi, soạn thảo chữ, quyền, dữ liệu đã lưu, CI, ký APK | Thêm test, các bước đã gõ thử và cách quay lại bản cũ |

Phân vân giữa hai mức thì chọn mức cao hơn.

## Quy ước chung

- **Commit và tên PR**: `loại: mô tả ngắn`, tiếng Anh, với loại là `feat`, `fix`, `docs`, `test`, `refactor`, `build` hoặc `chore`. Ví dụ: `fix: keep the caret after pasting a note`.
- **Số phiên bản**: người bảo trì tăng khi phát hành. Đừng sửa trong PR, để tránh xung đột.
- **Dữ liệu và code từ nơi khác**: giấy phép phải tương thích Apache-2.0 và được ghi trong [NOTICE.md](../NOTICE.md).
- **Chữ trên giao diện**: thêm vào cả `values/strings.xml` và `values-vi/strings.xml`.
- **Công cụ AI**: được dùng. Người mở PR chịu trách nhiệm về từng dòng code. [CLAUDE.md](../CLAUDE.md) có các quy tắc cho công cụ AI.

## Phát hành (người bảo trì)

1. Tăng `projectVersionCode` và `projectVersionName` trong `gradle.properties`.
2. Chạy `scripts/check.sh`.
3. Build bản release và ký bằng khóa phát hành. Khóa không bao giờ nằm trong repo.
4. Cài đè lên bản trước để thử cập nhật, rồi gõ thử.
5. Tạo GitHub Release với tag `v<projectVersionName>`, kèm APK và mã SHA-256. App mở link theo đúng dạng tag này.

Bản phát hành bị lỗi: revert commit gây lỗi và phát hành bản mới với `projectVersionCode` cao hơn. Android không cho cài đè bản có số thấp hơn.

## Khi một lỗi lặp lại

Đưa bài học vào nơi máy kiểm tra được trước: unit test, rồi `scripts/check.sh`. Chỉ ghi thêm vào tài liệu khi máy không kiểm tra được.
