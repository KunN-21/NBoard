<div align="center">

<img width="112" src="app/src/main/ic_app_icon_stable-playstore.png" alt="Biểu tượng NBoard">

# NBoard

**Bàn phím tiếng Việt cho Android: mã nguồn mở, nhẹ, chạy hoàn toàn trên máy.**

![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-7F52FF?logo=kotlin&logoColor=white)
![Không có quyền Internet](https://img.shields.io/badge/Quy%E1%BB%81n%20Internet-kh%C3%B4ng-2F6FED)
[![Giấy phép Apache 2.0](https://img.shields.io/badge/Gi%E1%BA%A5y%20ph%C3%A9p-Apache%202.0-lightgrey)](LICENSE)

<img width="360" src="docs/images/demo.gif" alt="Gõ Telex câu “Hẹn gặp lúc sáng mai nhé”, thanh gợi ý đổi theo từng chữ">

</div>

*An open-source Vietnamese keyboard for Android 8.0+, based on [FlorisBoard](https://github.com/florisboard/florisboard). It works offline and has no Internet permission.*

## Điểm nổi bật

- 🔒 **Riêng tư**: không có quyền Internet, không quảng cáo, không cần tài khoản.
- 🪶 **Nhẹ**: file APK khoảng 6 MB, không có dịch vụ chạy nền riêng.
- 🇻🇳 **Làm cho tiếng Việt**: gõ Telex, gợi ý và tự sửa lỗi bằng từ điển tiếng Việt có sẵn trên máy.
- 🎨 **Sticker của riêng bạn**: tạo từ ảnh trong máy, xóa nền rồi gửi ngay từ bàn phím.

## Ảnh chụp

| Gõ Telex và gợi ý | Giao diện sáng | Sticker |
|:---:|:---:|:---:|
| <img width="250" src="docs/images/go-telex.png" alt="Bàn phím tối, gõ “luc” và được gợi ý lúc, lực, lục"> | <img width="250" src="docs/images/giao-dien-sang.png" alt="Bàn phím với giao diện sáng"> | <img width="250" src="docs/images/sticker.png" alt="Bảng sticker tự tạo"> |
| **Bảng nhớ tạm** | **Ghi chú** | **Gõ tắt** |
| <img width="250" src="docs/images/bang-nho-tam.png" alt="Lịch sử bảng nhớ tạm, có mục được ghim"> | <img width="250" src="docs/images/ghi-chu.png" alt="Danh sách ghi chú"> | <img width="250" src="docs/images/go-tat.png" alt="Danh sách gõ tắt, ví dụ ko thành không"> |

## Tính năng

- **Gõ Telex**: giữ nguyên từ tiếng Anh như `web`, `wifi`.
- **Kiểu đặt dấu**: chọn kiểu cũ (`hòa`, `thúy`, `khỏe`) hoặc kiểu mới (`hoà`, `thuý`, `khoẻ`) trong **Cài đặt → Gõ chữ → Kiểu đặt dấu Telex**. Gợi ý và tự sửa lỗi cũng theo kiểu bạn chọn. Mặc định là kiểu cũ.
- **Gợi ý từ**: hoàn thành từ đang gõ và đoán từ kế tiếp, học theo thói quen của bạn ngay trên máy.
- **Tự sửa lỗi gõ**: dựa trên vị trí chạm, độ phổ biến của từ và từ đứng trước.
- **Sticker**: tạo từ ảnh trong máy, xóa nền, gửi vào app nhận ảnh từ bàn phím.
- **Bảng nhớ tạm**: lịch sử, ghim, xóa từng mục. Không lưu nội dung chép khi đang ở ô mật khẩu.
- **Ghi chú và gõ tắt**: lưu đoạn hay dùng và chèn bằng một chạm.
- **Emoji, chủ đề, chế độ một tay, chế độ ẩn danh** từ nền FlorisBoard.

Chưa có: gõ VNI, gõ trượt cho tiếng Việt, gợi ý bằng AI hoặc đám mây.

## Quyền riêng tư

App không có quyền Internet. Xem [PRIVACY.md](PRIVACY.md).

## Cài đặt

Tải file APK ở trang [Releases](https://github.com/KunN-21/NBoard/releases/latest), mở file và cho phép cài từ nguồn này. Sau đó mở NBoard và làm theo hướng dẫn để bật bàn phím.

## Build

Cần JDK 17 trở lên và Android SDK 36.

```bash
./gradlew assembleDebug        # Windows: gradlew.bat assembleDebug
./gradlew testDebugUnitTest
./gradlew :app:lintDebug
./gradlew installDebug
```

Sau khi cài, mở NBoard và làm theo hướng dẫn để bật bàn phím.

Từ điển `vi.txt` được dựng bằng [`utils/build_vi_dictionary.py`](utils/build_vi_dictionary.py). Đầu file có nguồn dữ liệu và cách chạy.

## Đóng góp

Xem [CONTRIBUTING.md](CONTRIBUTING.md).

## Giấy phép và ghi công

NBoard dùng giấy phép [Apache License 2.0](LICENSE).

- Dựa trên FlorisBoard v0.5.2, © The FlorisBoard Contributors.
- Từ điển tiếng Việt dựng từ Leipzig Corpora Collection (CC BY 4.0) và Tatoeba (CC BY 2.0 FR).

Chi tiết trong [NOTICE.md](NOTICE.md). NBoard không phải sản phẩm của nhóm FlorisBoard; vui lòng không báo lỗi NBoard cho họ. NBoard cũng không liên quan đến [MathieuDvv/Nboard](https://github.com/MathieuDvv/Nboard), một bàn phím Android khác có tên gần giống.
