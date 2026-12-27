# screen-translator (Dịch Màn Hình)

Ứng dụng Android dịch chữ ngay trên màn hình và vẽ bản dịch đè lên ứng dụng bạn đang xem: trang manga trên trình duyệt, webtoon, hay ứng dụng khác. Khi bạn cuộn, app chờ màn hình dừng rồi tự dịch phần mới.

- Dịch từ tiếng Nhật, Anh, Hàn, Trung (tự nhận diện hoặc chọn cố định), mặc định sang tiếng Việt.
- Nhận diện chữ và dịch chạy trên máy bằng Google ML Kit. Không cần API key, dùng được khi không có mạng sau khi tải gói ngôn ngữ.
- Ảnh màn hình không được lưu và không được gửi đi.

## Yêu cầu

- Điện thoại Android 11 trở lên.
- Khoảng 120 MB để tải gói ngôn ngữ (Việt, Nhật, Hàn, Trung).

## Cài đặt

### 1. Tạo file APK

Repo không kèm sẵn APK. Cần JDK 17 và Android SDK 36; đặt biến `ANDROID_HOME` hoặc tạo file `local.properties` có dòng `sdk.dir=<đường dẫn Android SDK>`.

```bash
git clone https://github.com/AlexVo18/screen-translator.git
cd screen-translator
./gradlew assembleDebug
```

File tạo ra: `app/build/outputs/apk/debug/app-debug.apk`

### 2. Cài lên điện thoại

Chép file APK sang điện thoại, mở lên và cho phép cài từ nguồn này. Hoặc cắm cáp, bật Gỡ lỗi USB rồi chạy:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### 3. Thiết lập lần đầu

1. Mở **Dịch Màn Hình**, chọn ngôn ngữ ở **Dịch từ** và **Dịch sang**.
2. Bấm **Tải gói ngôn ngữ** và chờ tải xong (cần mạng).
3. Bấm **Mở cài đặt Trợ năng**, chọn **Dịch Màn Hình** và bật lên. Nút tròn **Dịch** sẽ hiện ở cạnh màn hình.

Nếu máy báo cài đặt bị hạn chế: bấm **Mở Thông tin ứng dụng**, bấm **⋮** ở góc trên, chọn **Cho phép cài đặt bị hạn chế**, rồi làm lại bước 3.

App cần quyền Trợ năng để chụp màn hình và vẽ bản dịch đè lên ứng dụng khác mà không chặn thao tác chạm, cuộn.

## Sử dụng

Mở trang hoặc ứng dụng cần đọc rồi dùng nút **Dịch**:

| Thao tác | Kết quả |
| --- | --- |
| Chạm | Bật dịch (nút màu xanh); chạm lần nữa để tắt (nút màu xám) |
| Kéo | Dời nút sang chỗ khác |
| Giữ lâu | Mở lại app để đổi ngôn ngữ |

Nếu chỉ đọc một thứ tiếng, chọn hẳn tiếng đó ở **Dịch từ** để app chạy nhẹ hơn.

## Hạn chế

- Bản dịch trên máy có lúc cứng hoặc sai nghĩa.
- Chữ Nhật viết dọc nhận diện chưa ổn định, có thể sót cột.
- Không dịch được ứng dụng chặn chụp màn hình (ngân hàng, một số app xem phim).
- Android 11–13 chỉ dịch lại sau khi bạn chạm hoặc cuộn; Android 14 trở lên theo dõi màn hình liên tục.

## Phát triển

```bash
./gradlew testDebugUnitTest
```

Mã nguồn nằm ở `app/src/main/java/vn/dichmanhinh/`. Luồng chạy, bắt đầu từ `TranslateService.kt`:

1. Chụp cửa sổ đang xem.
2. `ScreenTracker` đợi hình đứng yên.
3. `Ocr` và `LineFusion` đọc chữ, chọn ngôn ngữ cho từng dòng.
4. `Grouper` gom các dòng thành khung thoại.
5. `TextTranslator` dịch.
6. `OverlayView` vẽ bản dịch đè lên màn hình.
