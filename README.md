![SodaM Android 音樂播放器，支援即時歌詞](docs/sodam.svg)

**[下載 APK](https://github.com/Chrisyin1019/SodaM-Android/releases/download/v0.3.1/SodaM-Android-0.3.1.apk)**　 [版本說明](https://github.com/Chrisyin1019/SodaM-Android/releases/tag/v0.3.1)　 [操作指南](docs/guide.md)

開啟 SodaM 就能聽汽水音樂的訪客推薦，往上滑換下一首。切到其他 App 或鎖定螢幕，音樂會繼續播放。

**v0.3.1** 適用於 Android 8.0 以上的 ARM64 與 x86_64 裝置。APK 已關閉除錯，沿用 0.3.0 的測試簽章。可下載 [SHA256SUMS](https://github.com/Chrisyin1019/SodaM-Android/releases/download/v0.3.1/SHA256SUMS) 核對檔案。

## 在狀態列跟著唱

在支援 **Android 16 Live Updates** 的手機上，不用切回播放器就能看歌詞。

1. 播放有同步歌詞的汽水歌曲，點播放器頂端的聲波圖示。小螢幕可點封面進入歌詞頁。
2. 選「開啟即時歌詞」並允許通知。若系統關閉了即時更新，點「前往設定」開啟，返回後會自動套用。
3. 切到桌面，點狀態列的歌詞短句，就能看到目前和下一句。

暫停時歌詞會收起。沒有同步歌詞時，仍可用系統媒體卡切歌。顯示方式由手機系統決定。

## 播放器怎麼用

| 想做什麼 | 操作 |
| --- | --- |
| 換一首 | 在封面上滑播下一首，下滑回上一首。 |
| 跳到某一句 | 點封面打開歌詞，再點想聽的那一句。 |
| 邊聽邊找歌 | 下拉播放器頂部把手，輸入歌名或歌手。上拉底部迷你播放器即可返回。 |
| 聽分享連結 | 將汽水單曲或公開抖音影片連結分享給 SodaM。影片只播原聲，仍可能使用影片流量。 |
| 播放本機檔案 | 點搜尋頁的資料夾，選擇音訊或影片。 |
| 儲存 MP3 | 有下載權限時，點「↓ MP3」選擇儲存位置。試聽和受限制的曲目無法匯出。 |

## 隱私與音源

- 不需登入。最近播放留在手機，手動搜尋詞會送往 SodaM 上游的簽名服務。
- 開啟 App 時可辨識剪貼簿中的分享連結。可在「關於 SodaM」關閉這項功能。
- 抖音原聲來自公開分享連結，未提供抖音全站搜尋。曲庫、試聽長度及下載權限依平台而定。

## 專案與授權

這是基於 [SodaM](https://github.com/sodahub-org/sodam) 的非官方 Android 重構版，採用繁體中文介面，使用 Kotlin、Jetpack Compose 及 Media3。音樂核心採用 [libresoda](https://github.com/sodahub-org/libresoda)，源自 [music-lib](https://github.com/guohuiyuan/music-lib)。MP3 編碼採用 [LAME](https://lame.sourceforge.io/)。

程式碼採 [AGPL-3.0-or-later](LICENSE)。歌曲、歌詞、封面與第三方服務各有權利歸屬，請遵守[汽水音樂](https://luna-web.douyin.com/terms/index.html)及[抖音](https://www.douyin.com/draft/douyin_agreement/douyin_agreement_user.html?id=6773906068725565448)服務條款，僅使用有權播放及儲存的內容。本專案與上述平台和上游維護團隊均無隸屬關係。

[自行建置](docs/build.md)　 [發行版重建](GITHUB-RELEASE.md)　 [第三方聲明](NOTICE.md)　 [驗收紀錄](VALIDATION.md)
