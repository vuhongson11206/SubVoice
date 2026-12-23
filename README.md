# SubVoice (bước 1)

## Tạo APK
Mở bằng Android Studio rồi chọn Build APK, hoặc đưa toàn bộ thư mục (cả `.github`) lên GitHub và tải APK trong tab Actions.

## Cài lên Fire TV
Bật ADB debugging trong Developer Options, rồi chạy:

    adb connect IP_CUA_TV:5555
    adb install -r app-debug.apk
    adb shell settings put secure enabled_accessibility_services com.subvoice/com.subvoice.SubService
    adb shell settings put secure accessibility_enabled 1

Lệnh thứ ba thay thế danh sách dịch vụ trợ năng đang bật (nếu có).

## Giọng tiếng Việt
Cài APK "sherpa-onnx TTS engine", bản armeabi-v7a, vi_VN-vais1000:
https://k2-fsa.github.io/sherpa/onnx/tts/apk-engine.html
Mở app đó một lần, rồi vào SubVoice bấm "Nghe thử".

## Sử dụng
Chỉnh vùng quét, bật "Đang đọc", mở phim. Nút Menu trên remote bật/tắt nhanh.
Lần đầu cần Internet để tải model dịch.
