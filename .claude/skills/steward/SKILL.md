---
name: steward
description: Luật trông PR: lockfile, test flaky, lệnh trước khi push. Dùng khi trông PR hoặc trước khi push.
---

- Chạy `git status` trước khi commit/push; không commit secret hoặc file local.
- Trước khi push: `scripts/check.sh` + skill `verify` (Windows: chạy script bằng Git Bash).
- Không tự sửa hoặc bỏ qua lockfile/generated file nếu không cần.
- Test flaky: không skip, không thêm sleep/retry để pass. Không tìm được nguyên nhân thì xóa và ghi lý do.
- Mọi finding review phải được trả lời (sửa hoặc resolve kèm lý do) trước khi merge.
- Không tự approve hoặc merge PR.
