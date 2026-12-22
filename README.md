# SodaM Android

繁體中文的 Android 原生汽水音樂播放器。這是獨立專案，桌面版的設定與帳號不會被匯入。第一版採用訪客模式。

## 使用

1. 在首頁輸入歌名或歌手，按鍵盤搜尋鍵或右側箭頭。也可以點首頁歌名、貼上汽水單曲分享連結，或從其他 App 用「分享」把文字送到 SodaM 後按搜尋。
2. 點歌曲開始播放，這次清單就是播放佇列。右上可切歌，左上可收合成迷你播放器。控制列左側按鈕在循序、列表循環和單曲循環間切換。
3. 點封面或右下方歌詞圖示看同步歌詞。點一句可跳到該時間。手動捲動後可按「回到目前歌詞」，也可等四秒自動跟隨。
4. 切到其他 App 或關屏後可繼續聽，Android 媒體通知及媒體按鍵能控制播放。
5. 首頁右上資料夾可用系統檔案選擇器開啟音訊或影片。影片只播放音軌。這項功能使用使用者選取的單一檔案，不要求整個媒體庫的權限。

## 來源與限制

- 曲目是否可播、時長和歌詞由平台提供。試聽時播放器顯示實際片段長度和「試聽」。點標記可前往汽水音樂官方頁確認帳號權益。此版未提供 App 內登入、會員取流或雲端同步。
- 搜尋經由 [SodaM 上游](https://github.com/sodahub-org/sodam) 的公開 HTTPS 簽名服務，該服務可見搜尋詞。送出搜尋時使用空白訪客會話，播放和歌詞另用獨立訪客會話直連平台。服務若有變動，搜尋結果可能減少或暫時無法取得。可另試汽水音樂的公開單曲連結。
- 最近播放只在本機保存最多 30 首汽水歌曲的顯示資料，可手動清除。媒體串流網址只留在記憶體，不寫入播放紀錄。未加入統計 SDK 或廣告。
- [抖音官方搜尋服務](https://developer.open-douyin.com/docs/resource/zh-CN/dop/ability/search-management/item-search)的文件說明影片卡片會跳轉抖音 App。未接入抖音分享網址或第三方代抓。若未來其他平台提供可供外部播放器使用的授權音源，可接入同一個 Media3 播放服務。

## 建置

目標為 Android 8.0 以上的 arm64-v8a、x86_64。開發環境使用 Linux x86_64、JDK 25、Android SDK 36、NDK 28.0.13004108、Rust 1.93.1、Bash、curl、tar 及 sha256sum。Gradle Wrapper 固定在 9.3.1。安裝 Android SDK 後設定 ANDROID_HOME，自訂 NDK 可設定 ANDROID_NDK_HOME。

使用 rustup 的環境請先安裝兩個目標平台。使用 Ubuntu 系統 Rust 且已有對應 rust-src 時，建置腳本支援從原始碼編譯標準庫，無須修改系統工具鏈。

```sh
rustup target add aarch64-linux-android x86_64-linux-android
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
./scripts/native.sh test
```

第一次建置需要網路。測試版 APK 產生於 `app/build/outputs/apk/debug/app-debug.apk`。Gradle 的 compileSoda 任務會執行 `scripts/native.sh`。該腳本核對固定版本的公開原始碼摘要，從上游取得預設公開客戶端設定，在本機編譯兩套 JNI 動態庫。下載、生成的設定、金鑰及 APK 都不提交到 Git。APK 會包含上游公開的客戶端設定，不應將私人憑證放入其中。

## 程式結構

| 檔案 | 工作 |
|---|---|
| native/src/lib.rs、native/bridge.c | 訪客搜尋、單曲資料、合法公開串流、歌詞轉換、UTF-8 JNI |
| GuestApi.kt、Music.kt | 連結檢查、播放資料暫存、歌詞時間軸 |
| PlaybackService.kt | [Media3 背景播放服務](https://developer.android.com/media/media3/session/background-playback)、音訊焦點、耳機拔除暫停、媒體通知 |
| MusicModel.kt | 控制器、佇列狀態、搜尋、播放歷史 |
| Design.kt、SodaApp.kt、PlayerPage.kt | Compose 主題、唱片封面、首頁與播放器 |

## 授權

本專案採用 [AGPL-3.0-or-later](LICENSE)。音樂功能使用 [libresoda](https://github.com/sodahub-org/libresoda/tree/b60422e7f49b28ba9d9851e73aa92d79661d9c72)，該庫源自 [music-lib](https://github.com/guohuiyuan/music-lib)。預設搜尋服務設定來自 [SodaM](https://github.com/sodahub-org/sodam/tree/3c3d2e032d7eb82b67e6e809557b8355fad88546)。本專案與汽水音樂、抖音及上述開源專案的維護團隊無隸屬關係。

僅供個人播放有權存取的內容。歌曲、封面與歌詞的權利歸各自權利人。公開發行前請另核對上游 [NOTICE](https://github.com/sodahub-org/libresoda/blob/b60422e7f49b28ba9d9851e73aa92d79661d9c72/NOTICE.md)、授權條件與[平台服務協議](https://luna-web.douyin.com/terms/index.html)。
