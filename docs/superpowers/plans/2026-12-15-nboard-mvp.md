# NBoard MVP Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fork FlorisBoard thành NBoard, thêm Telex tiếng Việt đúng, clipboard dễ đọc, chọn văn bản nhanh và tab sticker gửi qua Commit Content.

**Architecture:** Giữ nguyên kiến trúc FlorisBoard (Kotlin, Compose, Room, K3 editor). Telex là module thuần Kotlin + lớp nối vào `ImeController`. Clipboard và sticker mở rộng trên hạ tầng Room/FileProvider có sẵn; gửi sticker dùng `InputConnectionCompat.commitContent`.

**Tech Stack:** Kotlin, Jetpack Compose, Room, Coil, Kotest/JUnit5, Gradle 9.

**Spec:** `docs/superpowers/specs/2026-12-15-nboard-design.md`

## Global Constraints

- Baseline: FlorisBoard `v0.5.2` commit `2e82060251897226c0739b9f52d1d051b02305fb` (bản stable; `main` dùng keyboard3 thử nghiệm, hardcode layout Đức và mất ký tự).
- Giữ package code `dev.patrickgold.florisboard` để giảm diff; chỉ đổi `applicationId` và tên app.
- Không thêm quyền Internet.
- Telex mặc định kiểu cũ (`hòa`, `thúy`, `khỏe`); tùy chọn kiểu mới.
- VNI ngoài MVP.
- Clipboard: bỏ qua ô mật khẩu, giữ tối đa 500 mục chưa ghim, mục ghim không tự xóa.
- Sticker: PNG cho sticker tạo mới; giữ GIF/WebP nếu file nguồn là định dạng đó.
- Nhẹ: không thêm service nền, không nạp model AI, decode ảnh theo kích thước hiển thị.

## Review Focus

- Từ tiếng Anh không bị bẻ dấu: `text`, `google`, `user`, `coffee`, `popeye` giữ nguyên.
- Gõ thêm phụ âm cuối phải dời dấu: `hoaf` → `hòa`, `hoafn` → `hoàn`.
- Backspace trong từ đã có dấu phải bỏ dấu đúng, không phá ký tự.
- Clipboard không lưu mật khẩu/OTP; mục ghim không bị xóa khi vượt 500 mục.
- Sticker gửi vào app không hỗ trợ phải fallback rõ ràng, không im lặng; bộ nhớ ảnh không tăng theo kích thước thư viện.

---

### Task 1: Nhập baseline FlorisBoard và đổi danh tính app

**Files:**
- Create: toàn bộ source FlorisBoard v0.5.2 (trừ `.git/`)
- Modify: `app/build.gradle.kts` (`applicationId`)
- Modify: `app/src/main/res/values/strings.xml` (tên app)
- Create: `NOTICE.md`
- Modify: `CLAUDE.md` (ghi commit baseline)
- Test: build hiện có của FlorisBoard

**Interfaces:**
- Produces: app cài được với `applicationId = "com.nboard.keyboard"`, IME service `dev.patrickgold.florisboard.FlorisImeService`.

- [ ] **Step 1: Import source**

Copy source FlorisBoard tag `v0.5.2` (commit `2e82060251897226c0739b9f52d1d051b02305fb`) vào repo, giữ các file `CLAUDE.md`, `REVIEW.md`, `CODEOWNERS`, `.claude/`, `.github/`, `docs/` đã có. Thêm remote:
```bash
git remote add upstream https://github.com/florisboard/florisboard.git
```

- [ ] **Step 2: Đổi applicationId và tên app**

`app/build.gradle.kts`: `applicationId = "com.nboard.keyboard"`.
`strings.xml`: `floris_app_name` thành `NBoard`.
Không đổi `namespace`.

- [ ] **Step 3: Ghi công**

`NOTICE.md`: nêu NBoard dựa trên FlorisBoard, link repo gốc, giấy phép Apache-2.0.

- [ ] **Step 4: Build và test**

Run: `./gradlew testDebugUnitTest assembleDebug`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 5: Commit**

```bash
git add -A
git commit -m "chore: import FlorisBoard baseline and rebrand as NBoard"
```

---

### Task 2: Engine Telex thuần Kotlin

**Files:**
- Create: `app/src/main/kotlin/dev/patrickgold/florisboard/ime/telex/TelexEngine.kt`
- Test: `app/src/test/kotlin/dev/patrickgold/florisboard/ime/telex/TelexEngineTest.kt`

**Interfaces:**
- Produces: `enum class ToneStyle { OLD, NEW }`
- Produces: `class TelexEngine(val toneStyle: ToneStyle = ToneStyle.OLD)`
- Produces: `fun transform(raw: String): String` — nhận chuỗi phím thô của một từ, trả chữ tiếng Việt.
- Produces: `fun isValidVietnamese(word: String): Boolean`

- [ ] **Step 1: Viết test fail**

```kotlin
class TelexEngineTest : FunSpec({
    val old = TelexEngine(ToneStyle.OLD)
    val new = TelexEngine(ToneStyle.NEW)
    test("base letters") { old.transform("tieengs") shouldBe "tiếng" }
    test("old tone style") { old.transform("hoaf") shouldBe "hòa"; old.transform("thuyf") shouldBe "thúy" }
    test("new tone style") { new.transform("hoaf") shouldBe "hoà"; new.transform("thuyf") shouldBe "thuý" }
    test("tone moves when final consonant arrives") { old.transform("hoafn") shouldBe "hoàn" }
    test("w at word start stays") { old.transform("web") shouldBe "web"; old.transform("wifi") shouldBe "wifi" }
    test("english words stay") {
        listOf("text", "google", "user", "coffee", "popeye", "thanks").forEach {
            old.transform(it) shouldBe it
        }
    }
    test("telex escapes") { old.transform("dd") shouldBe "đ"; old.transform("aas") shouldBe "ấ"; old.transform("uowngs") shouldBe "ướng" }
    test("remove tone with z") { old.transform("hoafz") shouldBe "hoa" }
})
```

- [ ] **Step 2: Chạy test, xác nhận fail**

Run: `./gradlew testDebugUnitTest --tests '*TelexEngineTest*'`
Expected: FAIL vì chưa có `TelexEngine`.

- [ ] **Step 3: Implement engine**

Tách luật thành ba bước: (1) chuyển phím Telex sang ký tự nền (`aa`, `aw`, `dd`, `ee`, `oo`, `ow`, `uw`, `w` đầu từ), (2) áp thanh theo `ToneStyle` với vị trí dấu tính lại sau mỗi lần thêm/bớt ký tự, (3) nếu chữ không phải âm tiết Việt hợp lệ thì trả lại đúng chuỗi `raw`. Không phụ thuộc Android.

- [ ] **Step 4: Chạy test pass**

Run: `./gradlew testDebugUnitTest --tests '*TelexEngineTest*'`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/kotlin/dev/patrickgold/florisboard/ime/telex app/src/test/kotlin/dev/patrickgold/florisboard/ime/telex
git commit -m "feat(telex): add pure Kotlin Telex engine"
```

---

### Task 3: Nối Telex vào luồng gõ

**Files:**
- Create: `app/src/main/kotlin/dev/patrickgold/florisboard/ime/telex/TelexComposer.kt`
- Modify: `app/src/main/kotlin/dev/patrickgold/florisboard/lib/ext/ExtensionManager.kt` (đăng ký serializer, quanh dòng 72)
- Modify: `app/src/main/assets/ime/keyboard/org.florisboard.composers/extension.json` (thêm composer `nboard-telex`)
- Modify: `app/src/main/assets/ime/keyboard/org.florisboard.localization/extension.json` (subtype vi-VN dùng composer mới)
- Test: `app/src/test/kotlin/dev/patrickgold/florisboard/ime/telex/TelexComposerTest.kt`

**Interfaces:**
- Consumes: `TelexEngine`, `ToneStyle`, `Composer` (`app/src/main/kotlin/.../text/composing/Composer.kt`)
- Produces: `@Serializable @SerialName("nboard-telex") class TelexComposer : Composer` với `toRead = 64`
- Produces: `getActions(precedingText: String, toInsert: String): Pair<Int, String>` trả số ký tự xóa của từ hiện tại và chữ đã chuyển.

- [ ] **Step 1: Viết test composer**

```kotlin
class TelexComposerTest : FunSpec({
    test("typing builds word") {
        val c = TelexComposer()
        "tieengs".fold("" to "") { (prev, _), ch ->
            val (rm, text) = c.getActions(prev, ch.toString())
            (prev.dropLast(rm) + text) to text
        }.first shouldBe "tiếng"
    }
    test("space resets state") { /* gõ "hoaf", gọi getActions("", " ") không phá state từ trước */ }
})
```

- [ ] **Step 2: Chạy test fail**

Run: `./gradlew testDebugUnitTest --tests '*TelexComposerTest*'`
Expected: FAIL vì chưa có `TelexComposer`.

- [ ] **Step 3: Implement composer**

`TelexComposer` giữ buffer phím thô và `lastOutput`; nếu `precedingText` không kết thúc bằng `lastOutput` (backspace/đổi vùng chọn) thì đồng bộ lại buffer. Với ký tự chữ: thêm vào buffer, `transform()` cả từ, trả `lastOutput.length` và từ mới. Với space/dấu câu: reset và trả `0 to toInsert`. Đăng ký serializer trong `ExtensionManager` và trỏ subtype vi-VN sang `org.florisboard.composers:nboard-telex`.

- [ ] **Step 4: Chạy test pass + build**

Run: `./gradlew testDebugUnitTest assembleDebug`
Expected: PASS, BUILD SUCCESSFUL.

- [ ] **Step 5: Verify trên máy**

Dùng skill `verify`: gõ `tieengs vieetj`, `hoaf`, `hoafn`, `text`, `google`, `wifi`, `khuuruj`; xóa lùi trong từ có dấu. Ghi kết quả từng từ.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/kotlin/dev/patrickgold/florisboard/ime/telex app/src/main/kotlin/dev/patrickgold/florisboard/lib/ext/ExtensionManager.kt app/src/main/assets/ime/keyboard/org.florisboard.composers/extension.json app/src/main/assets/ime/keyboard/org.florisboard.localization/extension.json app/src/test/kotlin/dev/patrickgold/florisboard/ime/telex
git commit -m "feat(telex): add Telex composer for Vietnamese subtype"
```

---

### Task 4: Chính sách clipboard (mật khẩu, giới hạn 500)

**Files:**
- Modify: `app/src/main/kotlin/dev/patrickgold/florisboard/ime/clipboard/ClipboardManager.kt` (quanh `enforceExpiryDate`, dòng 264)
- Modify: `app/src/main/kotlin/dev/patrickgold/florisboard/ime/clipboard/ClipboardHistory.kt`
- Test: `app/src/test/kotlin/dev/patrickgold/florisboard/ime/clipboard/ClipboardRetentionTest.kt`

**Interfaces:**
- Produces: `const val MAX_UNPINNED_CLIPS = 500`
- Produces: `fun ClipboardHistory.itemsOverLimit(maxUnpinned: Int = MAX_UNPINNED_CLIPS): List<ClipboardItem>` — trả các mục chưa ghim cần xóa, cũ nhất trước.
- Produces: `ClipboardManager.isCaptureAllowed: (FlorisEditorInfo) -> Boolean` — mặc định `!info.isPasswordEditor`.

- [ ] **Step 1: Viết test**

```kotlin
class ClipboardRetentionTest : FunSpec({
    test("pinned never removed") { /* 600 unpinned + 1 pinned -> overdue chỉ gồm unpinned, pinned còn */ }
    test("keeps newest 500 unpinned") { /* 501 unpinned -> đúng 1 mục cũ nhất bị xóa */ }
    test("password editor blocks capture") { /* isCaptureAllowed trả false khi isPasswordEditor */ }
})
```

- [ ] **Step 2: Chạy test fail**

Run: `./gradlew testDebugUnitTest --tests '*ClipboardRetentionTest*'`
Expected: FAIL.

- [ ] **Step 3: Implement**

Thêm `itemsOverLimit` vào `ClipboardHistory`; trong `enforceExpiryDate` gọi hàm này và xóa qua DAO. Thêm hook `isCaptureAllowed` trong `ClipboardManager`, kiểm tra ở chỗ nhận clipboard change; mặc định chặn `isPasswordEditor` và `inputType` có `TYPE_TEXT_VARIATION_PASSWORD`/`WEB_PASSWORD`/`VISIBLE_PASSWORD`.

- [ ] **Step 4: Chạy test pass**

Run: `./gradlew testDebugUnitTest --tests '*ClipboardRetentionTest*'`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/kotlin/dev/patrickgold/florisboard/ime/clipboard app/src/test/kotlin/dev/patrickgold/florisboard/ime/clipboard
git commit -m "feat(clipboard): cap history and skip password fields"
```

---

### Task 5: UI clipboard

**Files:**
- Modify: `app/src/main/kotlin/dev/patrickgold/florisboard/ime/clipboard/ClipboardInputLayout.kt`

**Interfaces:**
- Consumes: `ClipboardInputLayout`, `ClipboardHistory`, `ClipboardManager`

- [ ] **Step 1: Đổi bố cục**

Danh sách một cột thay vì staggered grid: mỗi mục cao tối thiểu 56dp, text xem trước 2 dòng, nút ghim và xóa luôn hiện; mục ghim lên đầu. Giữ `LazyColumn`, không giữ bitmap lớn.

- [ ] **Step 2: Build + verify**

Run: `./gradlew assembleDebug`
Dùng skill `verify`: copy 3 đoạn text, mở clipboard, ghim/xóa/dán. Chụp screenshot.

- [ ] **Step 3: Commit**

```bash
git add app/src/main/kotlin/dev/patrickgold/florisboard/ime/clipboard/ClipboardInputLayout.kt
git commit -m "feat(clipboard): redesign clipboard panel as readable list"
```

---

### Task 6: Chọn văn bản và di chuyển con trỏ nhanh

**Files:**
- Modify: `app/src/main/kotlin/dev/patrickgold/florisboard/ime/keyboard3/ImeActions.kt`
- Modify: `app/src/main/kotlin/dev/patrickgold/florisboard/ime/keyboard3/ImeController.kt` (nhánh xử lý action, quanh dòng 341)
- Modify: `app/src/main/res/values/strings.xml` (nhãn action)

**Interfaces:**
- Produces: `ImeActions.SelectWord`, `ImeActions.SelectLine`
- Produces: `ImeActions.MoveCursorLeft`, `MoveCursorRight`, `MoveCursorUp`, `MoveCursorDown` (dùng action arrow có sẵn nếu đủ)

- [ ] **Step 1: Thêm action**

Thêm `SelectWord`/`SelectLine` bằng `sendDownUpKeyEvent` với `KEYCODE_DPAD_LEFT`/`DOWN` + `META_SHIFT_ON`. Tái dùng action arrow hiện có cho di chuyển con trỏ.

- [ ] **Step 2: Gắn nút vào smartbar**

Thêm quick action cho các action mới trong `QuickActionsOverflowPanel`/arrangement mặc định, nhãn tiếng Việt.

- [ ] **Step 3: Build + verify**

Run: `./gradlew assembleDebug`
Dùng skill `verify`: chọn từ, chọn dòng, copy/cut/paste, di chuyển con trỏ trong một đoạn văn. Chụp screenshot.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/kotlin/dev/patrickgold/florisboard/ime/keyboard3 app/src/main/res/values/strings.xml
git commit -m "feat(selection): add word/line selection actions"
```

---

### Task 7: Lưu trữ sticker

**Files:**
- Create: `app/src/main/kotlin/dev/patrickgold/florisboard/ime/sticker/StickerEntity.kt`
- Create: `app/src/main/kotlin/dev/patrickgold/florisboard/ime/sticker/StickerDao.kt`
- Create: `app/src/main/kotlin/dev/patrickgold/florisboard/ime/sticker/StickerDatabase.kt`
- Create: `app/src/main/kotlin/dev/patrickgold/florisboard/ime/sticker/StickerRepository.kt`
- Create: `app/src/main/kotlin/dev/patrickgold/florisboard/ime/sticker/StickerFileStorage.kt`
- Modify: `app/src/main/kotlin/dev/patrickgold/florisboard/FlorisApplication.kt` (khởi tạo repository)
- Test: `app/src/test/kotlin/dev/patrickgold/florisboard/ime/sticker/StickerFileStorageTest.kt`

**Interfaces:**
- Produces: `data class StickerEntity(val id: Long, val fileName: String, val mimeType: String, val createdAtMs: Long)`
- Produces: `class StickerRepository` với `fun all(): Flow<List<StickerEntity>>`, `suspend fun add(file: File, mimeType: String): StickerEntity`, `suspend fun delete(id: Long)`
- Produces: `StickerFileStorage` với `fun fileFor(id: Long): File`, `fun newFile(ext: String): File`

- [ ] **Step 1: Viết test lưu file**

```kotlin
class StickerFileStorageTest : FunSpec({
    test("file name round trip") { /* newFile("png") -> fileFor(id) trả cùng file */ }
})
```

- [ ] **Step 2: Chạy test fail**

Run: `./gradlew testDebugUnitTest --tests '*StickerFileStorageTest*'`
Expected: FAIL.

- [ ] **Step 3: Implement storage + Room**

Bắt chước `ClipboardFileStorage`/`ClipboardDatabase`; ảnh lưu ở thư mục riêng của app, không cần provider mới. Thêm `StickerRepository` vào `FlorisApplication`.

- [ ] **Step 4: Chạy test pass + build**

Run: `./gradlew testDebugUnitTest assembleDebug`
Expected: PASS, BUILD SUCCESSFUL.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/kotlin/dev/patrickgold/florisboard/ime/sticker app/src/main/kotlin/dev/patrickgold/florisboard/FlorisApplication.kt app/src/test/kotlin/dev/patrickgold/florisboard/ime/sticker
git commit -m "feat(sticker): add sticker storage"
```

---

### Task 8: Tạo sticker và tab sticker

**Files:**
- Create: `app/src/main/kotlin/dev/patrickgold/florisboard/ime/sticker/StickerPickerActivity.kt`
- Create: `app/src/main/kotlin/dev/patrickgold/florisboard/ime/sticker/StickerPaletteView.kt`
- Modify: `app/src/main/kotlin/dev/patrickgold/florisboard/ime/media/MediaInputLayout.kt`
- Modify: `app/src/main/AndroidManifest.xml` (activity export=false)

**Interfaces:**
- Consumes: `StickerRepository`, `StickerFileStorage`
- Produces: `@Composable fun StickerPaletteView(onPick: (StickerEntity) -> Unit)`
- Produces: `StickerPickerActivity` nhận `ACTION_OPEN_DOCUMENT`/Photo Picker, crop đơn giản, lưu PNG.

- [ ] **Step 1: Tab sticker cạnh emoji**

`MediaInputLayout`: thêm tab thứ hai "Sticker" cạnh emoji; render lưới thumbnail bằng Coil với kích thước cố định, chỉ load ảnh trong viewport.

- [ ] **Step 2: Màn hình tạo sticker**

Nút `+` mở Photo Picker (`ActivityResultContracts.PickVisualMedia`); crop vuông đơn giản, lưu PNG (hoặc giữ MIME gốc nếu GIF/WebP), gọi `StickerRepository.add`.

- [ ] **Step 3: Build + verify**

Run: `./gradlew assembleDebug`
Dùng skill `verify`: tạo sticker từ ảnh, thấy trong tab sticker, xóa sticker, kiểm tra RAM bằng `adb shell dumpsys meminfo <applicationId>` trước/sau khi mở tab.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/kotlin/dev/patrickgold/florisboard/ime/sticker app/src/main/kotlin/dev/patrickgold/florisboard/ime/media/MediaInputLayout.kt app/src/main/AndroidManifest.xml
git commit -m "feat(sticker): add sticker tab and creation flow"
```

---

### Task 9: Gửi sticker qua Commit Content + fallback

**Files:**
- Modify: `app/src/main/kotlin/dev/patrickgold/florisboard/ime/media/MediaInputLayout.kt`
- Modify: `app/src/main/kotlin/dev/patrickgold/florisboard/ime/keyboard3/ImeController.kt`
- Modify: `app/src/main/AndroidManifest.xml` (FileProvider cho sticker nếu cần)
- Create: `app/src/main/res/xml/sticker_paths.xml`
- Test: `app/src/test/kotlin/dev/patrickgold/florisboard/ime/sticker/StickerCommitTest.kt`

**Interfaces:**
- Produces: `fun canCommitSticker(info: FlorisEditorInfo, mimeType: String): Boolean`
- Produces: `fun commitSticker(editor: ImeEditor, uri: Uri, mimeType: String): Boolean`

- [ ] **Step 1: Viết test logic hỗ trợ MIME**

```kotlin
class StickerCommitTest : FunSpec({
    test("png accepted") { /* contentMimeTypes=["image/png"] -> true */ }
    test("png rejected") { /* contentMimeTypes=["text/plain"] -> false */ }
    test("empty list rejected") { /* contentMimeTypes=[] -> false */ }
})
```

- [ ] **Step 2: Chạy test fail**

Run: `./gradlew testDebugUnitTest --tests '*StickerCommitTest*'`
Expected: FAIL.

- [ ] **Step 3: Implement gửi và fallback**

Trong `ImeController`: trước khi gửi, `finishComposingText()`; kiểm tra `info.contentMimeTypes`; gọi `InputConnectionCompat.commitContent` với URI từ FileProvider của sticker và cờ `INPUT_CONTENT_GRANT_READ_URI_PERMISSION`. Nếu không hỗ trợ hoặc trả false: dán ảnh vào clipboard bằng `ClipData` + `setPrimaryClip`, hiện toast "Đã sao chép sticker — dán để gửi".

- [ ] **Step 4: Chạy test pass + build**

Run: `./gradlew testDebugUnitTest assembleDebug`
Expected: PASS.

- [ ] **Step 5: Verify trên máy**

Dùng skill `verify`: gửi sticker vào Google Messages (hỗ trợ), Zalo/Messenger (kiểm tra thực tế), Notes (không hỗ trợ) để xem fallback. Ghi app nào nhận sticker, app nào nhận ảnh/clipboard.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/kotlin/dev/patrickgold/florisboard/ime app/src/main/res/xml/sticker_paths.xml app/src/main/AndroidManifest.xml app/src/test/kotlin/dev/patrickgold/florisboard/ime/sticker
git commit -m "feat(sticker): send stickers via Commit Content with fallback"
```

---

### Task 10: Settings kiểu dấu và tài liệu

**Files:**
- Modify: `app/src/main/kotlin/dev/patrickgold/florisboard/app/AppPrefs.kt`
- Modify: màn hình settings ngôn ngữ/tiếng Việt tương ứng trong `app/src/main/kotlin/dev/patrickgold/florisboard/app/settings/`
- Modify: `README.md`, `CLAUDE.md`

**Interfaces:**
- Produces: preference `toneStyle: ToneStyle` mặc định `OLD`
- Consumes: `TelexInputSession`

- [ ] **Step 1: Thêm preference**

Thêm mục "Kiểu đặt dấu" (Cũ/Mới) vào settings tiếng Việt; `TelexInputSession` đọc preference khi khởi tạo lại.

- [ ] **Step 2: Cập nhật README/CLAUDE.md**

Ghi trạng thái MVP, lệnh build, cách verify; ghi app nào đã test sticker.

- [ ] **Step 3: Chạy full check**

Run: `./gradlew testDebugUnitTest lintDebug assembleDebug`
Expected: PASS hoặc chỉ warning không chặn.

- [ ] **Step 4: Commit**

```bash
git add -A
git commit -m "feat(settings): add Vietnamese tone style preference and docs"
```

---

## Self-review

- Spec coverage: baseline, Telex, clipboard, chọn văn bản, sticker, settings, nhẹ/RAM đều có task.
- Ngoài MVP: VNI, tách nền AI, glide typing — không có task, đúng spec.
- Review Focus đã gắn test vào Task 2/3 (tiếng Anh, dời dấu, backspace), Task 4 (clipboard), Task 9 (fallback sticker); RAM kiểm ở Task 8.
