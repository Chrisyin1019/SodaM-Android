# 從原始碼建置 SodaM Android

[回到首頁](../README.md) ・ [發行版重建與第三方授權](../GITHUB-RELEASE.md)

目標為 Android 8.0 以上的 arm64-v8a、x86_64。開發環境使用 Linux x86_64、JDK 25、Android SDK 36、NDK 28.0.13004108、Rust 1.93.1、Bash、curl、tar 及 sha256sum。Gradle Wrapper 固定在 9.3.1。安裝 Android SDK 後設定 ANDROID_HOME，自訂 NDK 可設定 ANDROID_NDK_HOME。

使用 rustup 的環境請先安裝兩個目標平台。使用 Ubuntu 系統 Rust 且已有對應 rust-src 時，建置腳本支援從原始碼編譯標準庫，無須修改系統工具鏈。

```sh
rustup target add aarch64-linux-android x86_64-linux-android
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
./scripts/native.sh test
```

第一次建置需要網路。測試版 APK 產生於 `app/build/outputs/apk/debug/app-debug.apk`。Gradle 的 compileMp3 任務透過 `scripts/mp3.sh` 核對 LAME 原始碼摘要並以 NDK 編譯共享庫。compileSoda 任務會執行 `scripts/native.sh`。該腳本核對固定版本的公開原始碼摘要，從上游取得預設公開客戶端設定，在本機編譯兩套 JNI 動態庫。下載、生成的設定、金鑰及 APK 都不提交到 Git。APK 會包含上游公開的客戶端設定，不應將私人憑證放入其中。

## 程式結構

| 檔案 | 工作 |
|---|---|
| native/src/lib.rs、native/bridge.c | 訪客搜尋、單曲資料、合法公開串流、歌詞轉換、UTF-8 JNI |
| GuestApi.kt、Music.kt | 連結檢查、播放資料暫存、歌詞時間軸 |
| PlaybackService.kt | [Media3 背景播放服務](https://developer.android.com/media/media3/session/background-playback)、音訊焦點、耳機拔除暫停、媒體通知 |
| MusicModel.kt、MainActivity.kt | 前景啟動、剪貼簿與分享、控制器、佇列、搜尋、播放歷史 |
| Radio.kt、Douyin.kt | 汽水推薦與備援、抖音公開分享原聲播放 |
| Mp3Export.kt、Mp3Encoder.kt、native/mp3.c | 選擇儲存位置、權限檢查、音軌解碼、MP3 編碼與取消 |
| LiveLyrics.kt、LiveControls.kt | 由使用者開啟的 Android 16 即時歌詞 |
| Design.kt、SodaApp.kt、PlayerPage.kt、HomeArt.kt | Compose 主題、封面色彩、上滑切歌與播放器 |
