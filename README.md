<p align="center">
  <img width="160" src="screenshots/appicon.jpg" alt="Bus+ 即時動態 Logo">
</p>

<h1 align="center">Bus+ 即時動態 (Live Updates for Bus+)</h1>

<p align="center">
  由於台灣公車查詢應用程式 <strong>Bus+</strong> 尚未原生支援 Android 16 即時動態（狀態列上島顯示），因此開發此工具。<br>
  本專案以 Kotlin 與 Jetpack Compose 實作，透過 Android 原生通知監聽機制於本機端解析 Bus+ 上車提醒，將公車倒數資訊轉換為狀態列膠囊與鎖定螢幕即時進度卡片。
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-16%2B%20(API%2036)-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 16+">
  <img src="https://img.shields.io/badge/Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin">
  <img src="https://img.shields.io/badge/Jetpack%20Compose-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose">
  <img src="https://img.shields.io/badge/License-MIT-blue?style=for-the-badge" alt="MIT License">
</p>

---

## 📱 主要功能

* **🚌 Android 16 原生即時動態**：使用系統原生 `setShortCriticalText`、`android.requestPromotedOngoing` 與 `Notification.ProgressStyle`，通知頻道維持靜音，音效與震動提醒交由 Bus+ 原生通知處理。
* **🧭 倒數進度條**：展開即時動態卡片後顯示公車抵達進度條與導航箭頭追蹤圖示。
* **🔤 多種膠囊文字格式**：內建 6 種顯示格式（`5040 · 7m`、`5040 · 7分`、`5040 7分到站`、`5040 7m`、`剩 7 分`、`5040 捷運大園 · 7m`），設定頁可直接預覽效果並控制進站時是否顯示路線編號。
* **🌐 多語言與介面細節**：支援繁體中文、簡體中文、English、日本語與系統預設，透過 `LocaleManager` 與 `configChanges` 實作即時切換不重建畫面；介面採全螢幕 Edge-to-Edge 上下漸層過渡設計。

---

## ⚙️ 運作架構

```text
Bus+ App (hearsilent.busplus)
   │  發布上車提醒通知
   ▼
LiveStatusNotificationListenerService
   │  本機攔截（略過群組摘要、RemoteViews 文字讀取）
   ▼
LiveStatusNotificationParser
   │  過濾排程等待／非營運訊息，解析路線、站名與剩餘分鐘
   ▼
Android 16 Native Live Updates (ProgressStyle + ShortCriticalText)
   │
   ▼
系統狀態列膠囊 ＆ 鎖定螢幕即時動態
```

---

## 🛠️ 技術棧與系統需求

* **開發語言**：![Kotlin](https://img.shields.io/badge/kotlin-%237F52FF.svg?style=for-the-badge&logo=kotlin&logoColor=white)
* **UI 框架**：![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white) (Material 3)
* **版本控制**：![Git](https://img.shields.io/badge/git-%23F05033.svg?style=for-the-badge&logo=git&logoColor=white) ![GitHub](https://img.shields.io/badge/github-%23121011.svg?style=for-the-badge&logo=github&logoColor=white)
* **系統版本**：Android 16（API 36）或以上（`compileSdk 37` / `targetSdk 37`）
* **搭配應用**：需安裝 **Bus+**（`hearsilent.busplus`）
* **隱私與權限**：本專案未宣告任何網路權限（無 `INTERNET`），所有資料均於裝置端本地處理。

---

## 📸 介面截圖與功能展示

| 首頁狀態 | 設定頁面 | 狀態列膠囊 | 展開進度條 |
| :---: | :---: | :---: | :---: |
| ![首頁狀態](screenshots/home.png) | ![設定頁面](screenshots/settings.png) | ![狀態列膠囊](screenshots/capsule.png) | ![展開進度條](screenshots/expanded.png) |

---

## 📖 使用與權限設定

1. 安裝並開啟 **Bus+ 即時動態**，前往「設定 → 權限設定」依序啟用：
   * **讀取狀態通知**（通知存取權限）
   * **顯示即時通知**
   * **即時動態**
   * **關閉電池最佳化**（減少多日未使用後監聽服務被系統回收的機率）
2. 若使用 **小米、OPPO、vivo** 裝置，請至「設定 → 小米、OPPO、vivo 後台啟動設定」開啟背景自啟動與省電策略。
3. 開啟 **Bus+** → 選取路線與站牌 → 點擊「上車提醒」→ 進入「進階通知」→ 設定「30 分鐘內持續通知」（可依需求調整）。

### 建置與測試指令

```bash
./gradlew test           # 執行單元測試
./gradlew assembleDebug  # 編譯 Debug APK
./gradlew lintDebug      # 執行 Android Lint 檢查
```

---

## 🤖 開發方式與實作說明

本專案於開發過程中採用 **AI 輔助開發** ：

核心架構、功能規劃與實機測試由開發者主導，程式碼撰寫與重構部分由 Gemini 協作完成

---

## 📄 授權與致謝

* 本專案參考並改寫自 Jimmy Huang（`jimmy90109`）之開源專案 [jimmy90109/live-status-reminder](https://github.com/jimmy90109/live-status-reminder)，精簡並專注於 Bus+ 通知轉接需求。
* 本專案採 [MIT License](LICENSE) 釋出。
