# SodaM Android

SodaM Android 是獨立的 Android 客戶端，專案程式碼採 GNU AGPL-3.0-or-later，詳見 LICENSE。此軟體不提供擔保。第三方元件保留各自的著作權與授權。此聲明不授予歌曲、歌詞、封面、商標或第三方網路服務的使用權。

- [libresoda](https://github.com/sodahub-org/libresoda/tree/b60422e7f49b28ba9d9851e73aa92d79661d9c72) 採 AGPL-3.0-or-later，移植自 [music-lib](https://github.com/guohuiyuan/music-lib)。原聲明見 licenses/libresoda-NOTICE.md。2026-12-23 起，Android 訪客版在建置時修改 src/soda/http_login.rs，將五處登入網頁資源引用改為空字串，未採用該登入功能。
- [SodaM](https://github.com/sodahub-org/sodam/tree/3c3d2e032d7eb82b67e6e809557b8355fad88546) 提供訪客搜尋的預設客戶端設定。其服務由第三方管理，本專案未取得代營運授權。
- MP3 編碼使用 [LAME](https://lame.sourceforge.io/) 3.100，著作權屬 LAME 作者群。APK 隨附獨立的 libmp3lame.so，及 assets/lame 內的 COPYING 和 LICENSE。原始碼與編譯方法見 scripts/mp3.sh。允許為個人使用修改、重新連結，以及為除錯該等修改而進行逆向工程。
- AndroidX、Compose、Media3、Coil、OkHttp 與 Gradle Wrapper 採 Apache License 2.0。條文及 Gradle 聲明見 licenses/Apache-2.0.txt 和 licenses/Gradle-NOTICE.txt。

這是主要元件清單。發布二進位檔前仍須核對該次建置的遞移相依套件與聲明。
