# SodaM Android 0.3.1 發行與重建

## 下載與核對

- GitHub Release 提供 `SodaM-Android-0.3.1.apk`、`SodaM-Android-0.3.1-source.zip` 和 `SHA256SUMS`。在同一個資料夾執行 `sha256sum -c SHA256SUMS` 可檢查下載結果。
- 此版為關閉除錯的 release 建置，沿用開發期測試憑證。自行建置會使用自己的簽章，Android 通常無法直接覆蓋不同簽章的同套件 App。請先保留需要的本機資料。
- 原始碼包包含該版本專案、建置腳本，以及 `third-party/` 下的 LAME、訪客版 libresoda、Android 執行期依賴原始碼與 Cargo 來源。GitHub 自動生成的 Source code 僅包含版控檔案。

## 自行建置

先依 [README](README.md#建置) 準備工具鏈。解壓縮後進入專案目錄執行下列指令，首次建置需要網路以取得工具、依賴和上游公開設定。腳本會比對固定來源的摘要。

```sh
./gradlew -I scripts/test-signing.gradle :app:assembleRelease
./gradlew :app:testDebugUnitTest :app:lintRelease
./scripts/native.sh test
adb install -r app/build/outputs/apk/release/app-release.apk
```

`scripts/test-signing.gradle` 僅在明確指定時使用本機 Android 測試簽章。勿將私鑰、憑證密碼、Cookie 或個人令牌提交至儲存庫。若要替換 LAME，可用自己的版本修改 scripts/mp3.sh 的來源、雜湊與編譯參數，使用新的建置目錄重新編譯並簽章。修改後請保留各元件授權及必要的修改說明。

## 程式碼與授權

- 本專案維持 **AGPL-3.0-or-later**。固定版本的 [libresoda](https://github.com/sodahub-org/libresoda/tree/b60422e7f49b28ba9d9851e73aa92d79661d9c72) 在 Cargo.toml 明示這個識別碼，並在 [NOTICE](licenses/libresoda-NOTICE.md) 指明移植自 [music-lib](https://github.com/guohuiyuan/music-lib)。對外發行按 AGPL v3 條件辦理。上游僅標 v3 的部分應先核對是否允許後續版本。現有組合不宜改成僅 MIT、Apache 或另加禁止商用條款。
- [AGPL 第 4 至 6、13 條](https://spdx.org/licenses/AGPL-3.0-or-later.html) 涵蓋保留授權和聲明、註明修改及日期、散布二進位時提供對應原始碼。若另設由使用者透過網路操作的修改版 AGPL 服務，須評估並落實向這些使用者提供對應原始碼的義務。手機連線第三方服務與自行營運修改版服務是不同情境。
- Android 訪客版在 scripts/native.sh 僅解出所需 Rust 原始碼與文件，將五個登入網頁資源引用置空。上游原始壓縮檔仍含這些排除項目，請勿把壓縮檔或 .work 整包發布。
- [Gradle Wrapper 和其他 Apache 2.0 元件](https://www.apache.org/licenses/LICENSE-2.0) 的條文與 Gradle 聲明見 licenses/。主要聲明見 [NOTICE.md](NOTICE.md)。GitHub 的授權辨識只處理儲存庫授權資訊，無法核准第三方服務或素材的使用。[GitHub 說明](https://docs.github.com/en/repositories/managing-your-repositorys-settings-and-features/customizing-your-repository/licensing-a-repository)

## 平台與內容

[汽水音樂協議](https://luna-web.douyin.com/terms/index.html) 第 2.4、5.1、5.3 條對個人使用、未授權垂直搜尋、自動化接入及第三方使用內容設有限制。[抖音協議](https://www.douyin.com/draft/douyin_agreement/douyin_agreement_user.html?id=6773906068725565448) 亦限制未獲許可的資料和內容利用。訪客可播放、可取得分享頁或伺服器回傳允許下載，均不足以證明可向公眾提供第三方搜尋、串流、歌詞封面重現或 MP3 匯出。需逐項確認，尤其是線上 MP3。公開示範請使用自有或已授權素材，避免混淆官方關係，另核對專案名稱和圖示權利。

[上游 SodaM](https://github.com/sodahub-org/sodam) 提供公開預設搜尋設定。Android 的編譯腳本固定來源與摘要，值未寫入 Git，但 APK 內可讀取預設端點和共用令牌。搜尋詞會傳給該服務。此服務由上游管理，使用範圍、可用性與限額依服務提供者規定。不要把私人金鑰編進客戶端。

## 第三方程式庫

- [LAME 3.100](https://deb.debian.org/debian/pool/main/l/lame/lame_3.100.orig.tar.gz) 的 COPYING 為 [GNU Library GPL v2](https://spdx.org/licenses/LGPL-2.0-or-later.html)，lame.c 許可 v2 或更新版本。APK 提供獨立的 libmp3lame.so 和聲明。原始碼包內有 LAME 原始碼、scripts/mp3.sh 和 JNI，可自行修改、重連結及除錯。
- Android 依賴明細見原始碼包內 third-party/android.tsv。空白的 Guava listenablefuture 相容套件只有中繼資料，實作由 Guava 提供。
- Rust 套件版本與摘要見 native/Cargo.lock。來源包包含 Android 建置使用的 crates，包括 option-ext 的 [MPL 2.0](https://www.mozilla.org/en-US/MPL/2.0/)、webpki-roots 的 [CDLA Permissive 2.0](https://cdla.dev/permissive-2-0/)、ring 的 Apache 與 ISC，以及 Unicode、MIT、BSD 等。各套件授權見原始碼內文。
