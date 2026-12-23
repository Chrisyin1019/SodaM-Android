# SodaM Android 0.3.1 公開發行評估

2026-12-23，範圍涵蓋 Android 儲存庫、建置腳本與兩個 ABI 的 debug APK。這是工程風險盤點，未取得平台的書面許可或法律意見。

## 建議

| 發行方式 | 判斷 | 發行前要做的事 |
|---|---|---|
| 私人 GitHub 備份 | 可先準備 | 只推已審查的 Git 檔案，限制協作者，關閉自動上傳 APK 或建置快取。私人儲存庫仍須尊重第三方權利。 |
| 公開 Android 原始碼 | 有條件可行 | 保留 AGPL、上游聲明、修改日期與重建方式。優先公開播放器、本機檔案、Media3、歌詞顯示及自製測試資料。未釐清權利的線上介接先從公開版的原始碼和歷史隔離。 |
| 直接公開現有 APK 或完整線上版 | 建議暫緩 | 先確認平台、音源與預設搜尋服務的授權，完成下列二進位發行清單。現有 APK 使用測試簽章。 |

僅把線上功能藏在 UI、加入「僅供學習」或把 GitHub 設定為非商用，都無法解決平台使用權。若要拆出公開版，建議另建乾淨的來源樹與 Git 歷史，保留原專案及必要的著作權聲明。不要以新授權覆蓋上游條款。

## 程式碼與授權

- 本專案維持 **AGPL-3.0-or-later**。固定版本的 [libresoda](https://github.com/sodahub-org/libresoda/tree/b60422e7f49b28ba9d9851e73aa92d79661d9c72) 在 Cargo.toml 明示這個識別碼，並在 [NOTICE](licenses/libresoda-NOTICE.md) 指明移植自 [music-lib](https://github.com/guohuiyuan/music-lib)。對外發行按 AGPL v3 條件辦理。上游僅標 v3 的部分應先核對是否允許後續版本。現有組合不宜改成僅 MIT、Apache 或另加禁止商用條款。
- [AGPL 第 4 至 6、13 條](https://spdx.org/licenses/AGPL-3.0-or-later.html) 涵蓋保留授權和聲明、註明修改及日期、散布二進位時提供對應原始碼。若另設由使用者透過網路操作的修改版 AGPL 服務，須評估並落實向這些使用者提供對應原始碼的義務。手機連線第三方服務與自行營運修改版服務是不同情境。
- Android 訪客版在 scripts/native.sh 僅解出所需 Rust 原始碼與文件，將五個登入網頁資源引用置空。上游原始壓縮檔仍含這些排除項目，請勿把壓縮檔或 .work 整包發布。
- [Gradle Wrapper 和其他 Apache 2.0 元件](https://www.apache.org/licenses/LICENSE-2.0) 的條文與 Gradle 聲明見 licenses/。主要聲明見 [NOTICE.md](NOTICE.md)。GitHub 的授權辨識只處理儲存庫授權資訊，無法核准第三方服務或素材的使用。[GitHub 說明](https://docs.github.com/en/repositories/managing-your-repositorys-settings-and-features/customizing-your-repository/licensing-a-repository)

## 平台與內容

[汽水音樂協議](https://luna-web.douyin.com/terms/index.html) 第 2.4、5.1、5.3 條對個人使用、未授權垂直搜尋、自動化接入及第三方使用內容設有限制。[抖音協議](https://www.douyin.com/draft/douyin_agreement/douyin_agreement_user.html?id=6773906068725565448) 亦限制未獲許可的資料和內容利用。訪客可播放、可取得分享頁或伺服器回傳允許下載，均不足以證明可向公眾提供第三方搜尋、串流、歌詞封面重現或 MP3 匯出。需逐項確認，尤其是線上 MP3。公開示範請使用自有或已授權素材，避免混淆官方關係，另核對專案名稱和圖示權利。

[上游 SodaM](https://github.com/sodahub-org/sodam) 提供公開預設搜尋設定。Android 的編譯腳本固定來源與摘要，值未寫入 Git，但 APK 內可讀取預設端點和共用令牌。搜尋詞會傳給該服務。公開前應確認第三方客戶端使用範圍、限額與個資告知，或移除預設服務並由使用者選用有權使用的服務。不要把私人金鑰編進客戶端。

## 發布 APK 前

1. 以實際發行標籤在乾淨環境重建。保存該版專案、修改、建置及安裝腳本、相依版本和對應來源。在同一個下載頁免費提供完整對應原始碼，若分開託管，提供明確連結並維持可取得性。僅附 GitHub 自動產生的原始碼 ZIP 會漏掉建置時下載的依賴。
2. LAME 3.100 原始碼的 COPYING 為 [GNU Library GPL v2](https://spdx.org/licenses/LGPL-2.0-or-later.html)，lame.c 許可 v2 或更新版本。保留 libmp3lame.so、聲明與授權，隨附 [LAME 原始碼](https://deb.debian.org/debian/pool/main/l/lame/lame_3.100.orig.tar.gz)、scripts/mp3.sh、JNI 及可重建應用的材料，讓使用者可修改、重連結、使用自己的簽章安裝及為修改除錯。動態連結本身不能取代這些檢查。
3. 以實際 release 依賴樹核對 Gradle、Rust 與 NDK 的全部轉授權及署名。這次 Cargo.lock 與本機快取初查，包括 option-ext 的 [MPL 2.0](https://www.mozilla.org/en-US/MPL/2.0/)、webpki-roots 的 [CDLA Permissive 2.0](https://cdla.dev/permissive-2-0/)、ring 的 Apache 與 ISC，以及 Unicode、MIT、BSD 等。確認實際打包項目、提供相應條文及必要的來源。App 授權頁目前涵蓋主要元件。
4. 另用[正式簽章](https://developer.android.com/studio/publish/app-signing)建置非 debuggable APK，私鑰與密碼保留於儲存庫外。換簽通常無法直接覆蓋這次測試版，發行前規劃資料遷移。重測簽章、兩個架構、16 KB 對齊、離線授權頁、通知權限及升級。
5. 核對 git ls-files、所有將推送的分支及標籤、提交者、Git 歷史、CI 日誌與 APK。這次掃描原有三次提交和變更檔，未命中私人金鑰、常見憑證、使用者家目錄、上游預設值或測試 APK。規則掃描有盲點，不能保證沒有秘密。未設定遠端，未上傳任何檔案。
