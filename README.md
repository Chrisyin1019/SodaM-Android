# SodaM Android

基於 [SodaM](https://github.com/sodahub-org/sodam) 的非官方 Android 重構版。使用 Kotlin、Jetpack Compose 和 Media3，直接整合 [libresoda](https://github.com/sodahub-org/libresoda) 音樂核心，沿用 SodaM 的訪客搜尋設定。介面採繁體中文，支援搜尋、推薦、同步歌詞、背景播放和本機音訊。

[下載 Android APK](https://github.com/Chrisyin1019/SodaM-Android/releases/latest) · [建置與授權](GITHUB-RELEASE.md) · [驗收紀錄](VALIDATION.md)

**安裝需求**　Android 8.0 以上，支援 arm64-v8a 和 x86_64。即時歌詞需 Android 16 以上及系統支援。0.3.1 使用測試簽章，請核對 Release 隨附的 SHA256SUMS。

本專案與汽水音樂、抖音、SodaM 或 libresoda 維護團隊均無隸屬關係。請遵守[汽水音樂](https://luna-web.douyin.com/terms/index.html)與[抖音](https://www.douyin.com/draft/douyin_agreement/douyin_agreement_user.html?id=6773906068725565448)服務條款，只播放及儲存有權使用的內容。開源授權涵蓋程式碼，歌曲、歌詞、封面與平台服務另有權利歸屬。

## 開啟與切歌

- 啟動時有新的汽水單曲或抖音影片連結，就播放那個連結。一般冷啟動會從汽水訪客推薦中隨機選歌。從背景回來會保留播放進度與暫停狀態。
- 在首頁的封面或歌名往上滑切下一首，往下滑回上一首。右上角有搜尋和播放佇列。按搜尋頁的「隨機聽」可重新選歌。
- 從搜尋頁底部的迷你播放器上拉，或直接點歌名展開播放器。拖動頂部把手下拉收回。進度、佇列與搜尋捲動位置都會保留。左下可切換循序、列表循環和單曲循環。只有循序播放的推薦佇列會自動補歌。
- 點封面或歌詞按鈕看同步歌詞。歌詞頁可上下捲動，點一句跳到該時間。手動捲動後可按「回到目前歌詞」，或等四秒自動跟隨。
- 關閉螢幕或切換 App 仍能播放。Android 媒體卡提供封面、歌名、進度和媒體控制。點媒體卡可回播放器。

## Android 16 即時歌詞

1. 播放汽水歌曲，點封面頁頂端的聲波圖示，或點封面進入歌詞頁，選「即時歌詞」。寬度低於 360 dp 時使用歌詞頁入口。
2. 點「開啟即時歌詞」並允許通知。若通知類別或即時更新被關閉，可點「前往設定」，返回後自動套用。面板依系統實際回報顯示是否升級為 [Live Update](https://developer.android.com/develop/ui/views/notifications/live-update)。
3. 切到桌面看短句，點狀態列展開歌手、歌名、目前及下一句。前奏期間顯示歌名短句。暫停或沒有同步歌詞時收起，下一首有同步歌詞時自動恢復。可在面板或通知中關閉。實際呈現由 Android 與手機廠商決定，原有媒體控制獨立運作。

## 搜尋與播放順序

- 輸入歌名、歌手或貼上分享連結。先顯示已匯入且符合搜尋詞的「抖音原聲」，也能找分享頁標示的配樂名。其次是汽水搜尋中曲名符合關鍵字且標有抖音的版本，再列出一般歌曲。
- 搜尋頁保留各版本讓你選。點選後先播選定版本，再依排序播放不同曲名。以歌曲 ID 和去除空格、標點、版本後綴的名稱去重，略過最近聽過的歌。進入搜尋佇列會關閉先前的循環，播完就停。相同名稱的不同作品有可能合併，仍可從搜尋結果手動播放。
- 「到抖音找」會用抖音或瀏覽器開啟官方搜尋，再複製分享連結回來播放。這些原聲不必在汽水上架。尚無可用的訪客抖音全站搜尋，汽水標為「抖音版」的歌仍由汽水播放。

## 另存離線 MP3

在播放器按「↓ MP3」後，選擇儲存位置。點百分比可以取消。支援使用者選擇的本機音訊或影片、未禁止下載的公開抖音分享以及開放訪客下載的汽水音源。請只儲存有權使用的音訊。試聽、會員限定下載、付費和受保護的音源不會匯出。

線上來源的傳輸上限為 256 MB，會先放在 App 的暫存區。編碼流程用 MediaExtractor 選取音軌、MediaCodec 解碼、LAME 編成 MP3。雙聲道為 192 kbps，單聲道為 128 kbps。完成或取消後清除暫存，未整合影片下載器。離線時可由搜尋頁的資料夾選回 MP3。

## 抖音影片與剪貼簿

1. 複製公開影片的完整分享文字或短連結，回到 SodaM 即可播原聲。也可直接用 Android 分享文字傳給 SodaM，或在搜尋框貼上網址。
2. 抖音播放頁只播影片原聲，右下的隨機播放鍵可回到汽水推薦。
3. 搜尋頁的資料夾能開啟本機音訊或影片，只播音軌，無須授權整個媒體庫。
4. 搜尋頁右上「關於 SodaM」可關閉「開啟時播放剪貼簿連結」。只在回到前景取得焦點後檢查，不監聽背景剪貼簿。略過系統標記敏感的內容，只採用支援的 HTTPS 網址。透過複製時間辨識已讀連結，手動重複播放可再複製一次。Android 可能顯示貼上提示。

## 來源與限制

- 首頁向汽水網頁端的 `/luna/pc/feed/song-tab` 發送訪客請求，不帶 Cookie 和歷史紀錄。每批在本機去重、洗牌並優先選取未標示會員限定的歌曲。訪客推薦沒有登入帳戶的個人化。取得的新歌不足時，會從公開歌單補充，該曲標示「隨機聽」。
- 曲目能否播放、時長和歌詞由平台決定。試聽時會顯示實際片段長度與「試聽」。點標記可到官方頁查看帳號權益。未加入會員登入或雲端同步。
- 手動搜尋經由 [SodaM 上游](https://github.com/sodahub-org/sodam) 的公開 HTTPS 簽名服務，該服務可見搜尋詞。搜尋使用空白訪客會話，播放和歌詞另以獨立訪客會話直連平台。推薦與抖音連結不經搜尋服務。
- 抖音依賴手機分享頁實際提供的播放資訊，可能因區域、下架或頁面改版失效。圖集、直播及需要登入的內容不支援。影片只播放聲音，網路仍可能傳輸完整影片。
- 最近播放只在本機保存最近 30 首汽水歌曲或抖音原聲的公開 ID 與顯示資料，可手動清除。抖音分享網址、抖音封面短效網址及本機檔案不寫入紀錄。串流網址只留在記憶體，不寫入播放紀錄。無統計 SDK 或廣告。

## 建置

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

## 授權

請見 [GitHub 發行與重建說明](GITHUB-RELEASE.md) 和 [第三方聲明](NOTICE.md)。在 App 內可從「關於 SodaM」進入「開源授權」離線閱讀。

本專案採用 [AGPL-3.0-or-later](LICENSE)。音樂功能使用 [libresoda](https://github.com/sodahub-org/libresoda/tree/b60422e7f49b28ba9d9851e73aa92d79661d9c72)，該庫源自 [music-lib](https://github.com/guohuiyuan/music-lib)。預設搜尋服務設定來自 [SodaM](https://github.com/sodahub-org/sodam/tree/3c3d2e032d7eb82b67e6e809557b8355fad88546)。本專案與汽水音樂、抖音及上述開源專案的維護團隊無隸屬關係。

MP3 使用 [LAME 3.100 原始碼](https://deb.debian.org/debian/pool/main/l/lame/lame_3.100.orig.tar.gz) 編譯的獨立動態庫。LGPL 與授權聲明隨 APK 放在 `assets/lame`，可依 `scripts/mp3.sh` 重建或替換。

僅供個人播放有權存取的內容。歌曲、封面與歌詞的權利歸各自權利人。公開發行前請另核對上游 [NOTICE](https://github.com/sodahub-org/libresoda/blob/b60422e7f49b28ba9d9851e73aa92d79661d9c72/NOTICE.md)、授權條件與[平台服務協議](https://luna-web.douyin.com/terms/index.html)。
