# Review instructions

## What Important means here

Kết quả gõ sai, rò rỉ dữ liệu gõ/sticker ra mạng, crash IME service, hoặc thay đổi chặn rollback.
Style và naming tối đa là Nit.

## Always check

- Engine Telex không phá composing text của app đích; có test cho Telex và các trường hợp tiếng Anh.
- App chính không thêm quyền Internet.
- `commitContent()` chỉ gọi khi không có composing text; có kiểm tra `contentMimeTypes` và fallback.
- Thay đổi UI bàn phím có bằng chứng chạy trên thiết bị/emulator (ảnh chụp hoặc output).

## Keep it quiet

- Tối đa 5 Nit.
- Bỏ qua file generated, lockfile, `app/schemas/`.
- Nhận định về hành vi phải kèm file và dòng.
- Tóm tắt bắt đầu bằng số lượng finding; nói rõ khi không có gì cần sửa.
