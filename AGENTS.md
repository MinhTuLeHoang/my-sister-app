# Project Rules (`my-sister-app`)

## Versioning & `master` Merges
- **Always bump version before merging into `master`:** Every PR / branch merged into `master` MUST increment both `versionName` and `versionCode` in `app/build.gradle.kts`:
  - `versionName` using semantic versioning:
    - `patch` (`1.0.0` -> `1.0.1`) for bug fixes, UI tweaks, and refactors
    - `minor` (`1.0.0` -> `1.1.0`) for new features
    - `major` (`1.0.0` -> `2.0.0`) for breaking changes
  - `versionCode` incremented by `1` (`1` -> `2`) on every release so Android allows in-place upgrades.
- On every push/merge to `master`, GitHub Actions (`.github/workflows/build-apk.yml`) reads `versionName` from `app/build.gradle.kts`, builds `my-sister-app-v<versionName>.apk`, publishes a GitHub Release tagged `v<versionName>`, and prunes older releases to keep only the 3 latest versions.

## Release Update Checking
- Keep `AppUpdateChecker` using the GitHub web redirect endpoint (`https://github.com/MinhTuLeHoang/my-sister-app/releases/latest`) with `instanceFollowRedirects = false` rather than `api.github.com` to avoid the 60 req/hr unauthenticated rate limit.
- The APK asset filename in GitHub Actions (`my-sister-app-v<versionName>.apk`) must stay in sync with `AppUpdateChecker.buildApkDownloadUrl(version)`.

## UI Language (100% Vietnamese)
- **Toàn bộ text hiển thị trên UI phải 100% bằng tiếng Việt:** Mọi tiêu đề, nút bấm, placeholder/hint, nhãn, thông báo lỗi, hộp thoại (dialog), `contentDescription`, và nội dung báo cáo PDF đều phải viết bằng tiếng Việt tự nhiên, không trộn lẫn từ tiếng Anh không cần thiết (dùng *ứng dụng* thay cho *app*, *hóa đơn* thay cho *bill*, *nhãn* thay cho *tag*, *tải lên* thay cho *upload*, *bản dựng* thay cho *Build*, *giới hạn lượt gọi* thay cho *rate limit*, *màn hình* thay cho *Fragment/layout*,...).
- Chỉ giữ lại tên riêng/từ viết tắt kỹ thuật bắt buộc như `My-Sister-App`, `PDF`, `GitHub`.
