<div align="center">

<img width="112" src="app/src/main/ic_app_icon_stable-playstore.png" alt="Biểu tượng NBoard">

# NBoard

**Bàn phím tiếng Việt cho Android, nặng 6 MB. Gõ Telex, tự làm sticker, không có quyền Internet.**

[**⬇ Tải APK**](https://github.com/KunN-21/NBoard/releases/latest) · [Tính năng](#tính-năng) · [Quyền riêng tư](PRIVACY.md) · [Đóng góp](CONTRIBUTING.md)

![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-7F52FF?logo=kotlin&logoColor=white)
![Không có quyền Internet](https://img.shields.io/badge/Quy%E1%BB%81n%20Internet-kh%C3%B4ng-2F6FED)
[![Giấy phép Apache 2.0](https://img.shields.io/badge/Gi%E1%BA%A5y%20ph%C3%A9p-Apache%202.0-lightgrey)](LICENSE)

<img width="360" src="docs/images/demo.gif" alt="Gõ Telex câu “Hẹn gặp lúc sáng mai nhé”, thanh gợi ý đổi theo từng chữ">

</div>

*An open-source Vietnamese keyboard for Android 8.0+, based on [FlorisBoard](https://github.com/florisboard/florisboard). It works offline and has no Internet permission.*

## Vì sao chọn NBoard?

- 🪶 **Nhẹ**: APK khoảng 6 MB, không có dịch vụ chạy nền riêng.
- 🔒 **Riêng tư**: app không có quyền Internet nên không thể tự gửi nội dung bạn gõ lên mạng. Không quảng cáo, không cần tài khoản.
- 🇻🇳 **Làm cho tiếng Việt**: Telex, gợi ý và tự sửa lỗi theo từ điển tiếng Việt trên máy, bỏ dấu kiểu cũ hoặc kiểu mới.
- 🎨 **Sticker của riêng bạn**: biến ảnh trong máy thành sticker rồi gửi ngay từ bàn phím.

## Nhẹ đến mức nào?

| | NBoard 0.6.18 | Gboard 17.2.2 | NBoard nhẹ hơn |
|---|---:|---:|---:|
| Dung lượng APK | **6,4 MB** | 92,1 MB | **93%** |
| RAM khi bàn phím đang mở (PSS) | **61 MB** | 161 MB | **62%** |

RAM không tăng dần khi gõ liên tục: qua khoảng 600 lần chạm phím và 30 lần đóng mở, NBoard giữ ở mức 59–65 MB.

<details>
<summary><b>Cách đo, số liệu từng lần và giới hạn</b></summary>

Đo ngày 25/12/2026 trên emulator Android x86_64 (API 37). NBoard là file APK đã phát hành, Gboard là bản cài sẵn trên emulator.

**Dung lượng APK**

Lấy số byte của file APK chia cho 1.000.000: NBoard 6.373.290 byte, Gboard 92.116.274 byte.

**RAM**

PSS là RAM riêng của app cộng với phần RAM dùng chung được chia đều cho các app cùng dùng. Mỗi lần đo làm đúng các bước sau cho cả hai bàn phím:

1. Tắt hẳn bàn phím bằng `am force-stop`, rồi chọn lại nó làm bàn phím đang dùng.
2. Mở cùng một trang chat thử và chạm vào ô nhập.
3. Chạm tự động 21 phím ở cùng vị trí: `hoom nay ddi chowi nh`.
4. Chờ 12 giây.
5. Đọc dòng `TOTAL PSS`:

```sh
adb shell dumpsys meminfo com.nboard.keyboard | grep "TOTAL PSS"
adb shell dumpsys meminfo com.google.android.inputmethod.latin | grep "TOTAL PSS"
```

Đo 5 lần, xen kẽ hai bàn phím. Bảng so sánh dùng trung vị, chia cho 1.024 để đổi sang MB.

| Lần đo (KB) | 1 | 2 | 3 | 4 | 5 | Trung vị |
|---|---:|---:|---:|---:|---:|---:|
| NBoard | 61.348 | 59.166 | 63.206 | 64.055 | 62.699 | **62.699** |
| Gboard | 167.087 | 163.786 | 165.434 | 164.532 | 164.315 | **164.532** |

**Phần trăm nhẹ hơn**

Tính bằng `1 − NBoard / Gboard`:

- APK: `1 − 6.373.290 / 92.116.274` = 93%
- RAM: `1 − 62.699 / 164.532` = 62%

**Độ ổn định (chỉ đo NBoard)**

Chạy 6 đợt liên tiếp, không khởi động lại bàn phím. Mỗi đợt chạm 99 phím, đóng mở bàn phím 5 lần, chờ 10 giây rồi đọc PSS.

| Đợt | 1 | 2 | 3 | 4 | 5 | 6 |
|---|---:|---:|---:|---:|---:|---:|
| PSS (MB) | 61,5 | 58,6 | 59,9 | 59,8 | 65,2 | 60,1 |

**Giới hạn**

- Đây là số trên emulator, chưa đo trên điện thoại thật. Con số và phần trăm trên máy của bạn có thể khác.
- Gboard dùng ngôn ngữ mặc định, không phải tiếng Việt. Dung lượng tải từ Google Play có thể khác bản cài sẵn.
- Gboard có nhiều tính năng mà NBoard không có, ví dụ gõ trượt và nhiều ngôn ngữ hơn.
- Phép đo chỉ gồm việc gõ chữ, chưa gồm lúc mở bảng emoji, sticker hoặc tách nền ảnh.

</details>

## Ảnh chụp

| Gõ Telex và gợi ý | Giao diện sáng | Sticker |
|:---:|:---:|:---:|
| <img width="250" src="docs/images/go-telex.png" alt="Bàn phím tối, gõ “luc” và được gợi ý lúc, lực, lục"> | <img width="250" src="docs/images/giao-dien-sang.png" alt="Bàn phím với giao diện sáng"> | <img width="250" src="docs/images/sticker.png" alt="Bảng sticker tự tạo"> |
| **Bảng nhớ tạm** | **Ghi chú** | **Gõ tắt** |
| <img width="250" src="docs/images/bang-nho-tam.png" alt="Lịch sử bảng nhớ tạm, có mục được ghim"> | <img width="250" src="docs/images/ghi-chu.png" alt="Danh sách ghi chú"> | <img width="250" src="docs/images/go-tat.png" alt="Danh sách gõ tắt, ví dụ ko thành không"> |

## Tính năng

### Gõ tiếng Việt

- **Telex**: `tieengs vieetj` → `tiếng việt`, còn `web`, `wifi` được giữ nguyên.
- **Kiểu đặt dấu**: kiểu cũ (`hòa`, `thúy`, `khỏe`) hoặc kiểu mới (`hoà`, `thuý`, `khoẻ`). Chọn trong **Cài đặt → Gõ chữ → Kiểu đặt dấu Telex**. Gợi ý và tự sửa lỗi cũng theo kiểu bạn chọn. Mặc định là kiểu cũ.
- **Gợi ý từ**: hoàn thành từ đang gõ, đoán từ kế tiếp và học thói quen của bạn ngay trên máy.
- **Tự sửa lỗi**: dựa trên vị trí chạm, độ phổ biến của từ và từ đứng trước.
- **Gõ tắt**: ví dụ `ko` → `không`. Bạn tự thêm các từ của mình.
- **Ký hiệu**: nhấn giữ phím ở trang ký hiệu để có thêm ký tự, ví dụ `$` → `₫`, `-` → `—`, `+` → `±`.

### Sticker từ ảnh của bạn

1. Chọn ảnh trong máy và cắt khung.
2. Chạm **Xóa nền**, rồi dùng cọ **Tẩy** hoặc **Giữ lại** để chỉnh.
3. Lưu và gửi ngay từ bàn phím.

Mọi bước đều chạy trên máy. Nếu app không nhận ảnh từ bàn phím, NBoard chép sticker để bạn dán.

### Tiện ích hằng ngày

- **Bảng nhớ tạm**: xem lại, ghim và xóa từng mục. Không lưu nội dung chép khi đang ở ô mật khẩu.
- **Ghi chú**: lưu đoạn hay dùng và chèn bằng một chạm.
- **Emoji**: tìm bằng tiếng Việt, gợi ý theo từ đang gõ và học emoji bạn hay dùng sau từng từ. Dữ liệu học chỉ nằm trên máy.
- **Nhập giọng nói**: chạm micro để mở Google Voice Typing hoặc công cụ giọng nói khác trên máy. Công cụ đó xử lý âm thanh, không phải NBoard.
- **Chủ đề, hàng phím số, chế độ một tay, chế độ ẩn danh**.
- **Tách bàn phím khi xoay ngang**: xoay ngang máy rồi bật trong **Cài đặt** ngay trên bàn phím.

### Sao lưu và khôi phục

Vào **Cài đặt → Khác → Sao lưu dữ liệu**:

- **Chọn mục cần lưu**: cài đặt, sticker, ghi chú, gõ tắt, từ đã học, từ điển cá nhân, chủ đề hoặc bảng nhớ tạm.
- **Đặt mật khẩu** nếu muốn mã hóa tệp. Từ đã học chỉ lưu được khi có mật khẩu. NBoard không thể lấy lại mật khẩu đã quên.
- **Khôi phục** bằng cách gộp với dữ liệu hiện tại hoặc thay thế.

Muốn NBoard quên các từ và emoji bạn hay dùng, vào **Cài đặt → Gõ chữ → Xóa từ đã học**.

Chưa có: gõ VNI, gõ trượt cho tiếng Việt, gợi ý bằng AI hoặc đám mây.

## Quyền riêng tư

App không có quyền Internet. Xem [PRIVACY.md](PRIVACY.md).

## Cài đặt

1. Tải file APK ở trang [Releases](https://github.com/KunN-21/NBoard/releases/latest).
2. Mở file và cho phép cài từ nguồn này.
3. Mở NBoard và làm theo hướng dẫn để bật bàn phím.

**Cập nhật**: vào **Cài đặt → Giới thiệu → Kiểm tra bản mới**, tải APK mới và cài đè. Dữ liệu được giữ nguyên. NBoard không tự kiểm tra bản mới vì app không có quyền Internet.

**Micro chưa hoạt động?** Chạm micro, bật **Google Voice Typing** trong trang vừa mở, rồi chạm micro lại.

## Build

Cần JDK 17 trở lên và Android SDK 36.

```bash
./gradlew assembleDebug        # Windows: gradlew.bat assembleDebug
scripts/check.sh               # test, lint, build; Windows: chạy bằng Git Bash
./gradlew installDebug
```

Sau khi cài, mở NBoard và làm theo hướng dẫn để bật bàn phím.

Từ điển `vi.txt` được dựng bằng [`utils/build_vi_dictionary.py`](utils/build_vi_dictionary.py). Đầu file có nguồn dữ liệu và cách chạy.

## Đóng góp

Báo lỗi, góp ý và pull request đều được chào đón. Bắt đầu từ [CONTRIBUTING.md](CONTRIBUTING.md); các bước làm việc chung nằm trong [docs/WORKFLOW.md](docs/WORKFLOW.md).

## Giấy phép và ghi công

NBoard dùng giấy phép [Apache License 2.0](LICENSE).

- Dựa trên FlorisBoard v0.5.2, © The FlorisBoard Contributors.
- Từ điển tiếng Việt dựng từ Leipzig Corpora Collection (CC BY 4.0) và Tatoeba (CC BY 2.0 FR).
- Từ khóa emoji tiếng Việt lấy từ Unicode CLDR (Unicode License v3).

Chi tiết trong [NOTICE.md](NOTICE.md). NBoard không phải sản phẩm của nhóm FlorisBoard; vui lòng không báo lỗi NBoard cho họ. NBoard cũng không liên quan đến [MathieuDvv/Nboard](https://github.com/MathieuDvv/Nboard), một bàn phím Android khác có tên gần giống.
