# screen-translator (Dịch Màn Hình)

App Android (11 trở lên) dịch chữ trên màn hình và vẽ bản dịch đè lên ứng dụng đang xem.

- Build: `./gradlew assembleDebug` (cần JDK 17, Android SDK 36). File ra: `app/build/outputs/apk/debug/app-debug.apk`
- Test: `./gradlew testDebugUnitTest`

Luồng chạy (`TranslateService.kt`): chụp cửa sổ -> `ScreenTracker` đợi hình đứng yên -> `Ocr` + `LineFusion` đọc chữ
-> `Grouper` gom khung thoại -> `TextTranslator` dịch trên máy -> `OverlayView` vẽ đè.

Android 14+ chụp riêng cửa sổ ứng dụng và theo dõi liên tục. Android 11-13 chụp cả màn hình sau mỗi lần chạm/cuộn.
