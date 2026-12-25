# Bus+ 即時動態 (Live Updates for Bus+)

專為台灣公車 App **Bus+**（`hearsilent.busplus`）打造的輕量輔助工具，透過 Android 16 原生 **Live Updates（即時動態）** 與 `Notification.ProgressStyle`，將 Bus+ 的上車提醒通知直接升級為狀態列膠囊與鎖定螢幕即時倒數卡片。

> **100% 純本機離線運行**：本專案未申請任何網路權限（無 `INTERNET`），所有通知解析與轉發皆在裝置端完成，不會也不可能上傳任何個人資料。

---

## 主要特色（v2.0.0）

- **Android 16+ 原生即時動態（Live Updates）**
  - 使用系統原生 `setShortCriticalText`、`android.requestPromotedOngoing` 與 `Notification.ProgressStyle`，輕量穩定無額外套件負擔。
  - 通知頻道全程靜音，音效與震動提醒完全交由 Bus+ 自行處理，不重複打擾。
- **倒數進度條與深淺色自適應圖示**
  - 支援顯示公車進站倒數進度條（可於設定自由開關），進站時自動轉為橘紅色高亮提示。
  - 進度條公車圖示自動依系統主題切換（**淺色模式黑色圖示 / 深色模式白色圖示**），各種背景下都清晰可辨。
- **6 種膠囊文字格式 ＋ 即時預覽**
  - 內建「精簡英文 (`5040 · 7m`)」、「精簡中文 (`5040 · 7分`)」、「完整中文 (`5040 7分到站`)」、「極簡無點 (`5040 7m`)」、「僅剩餘時間 (`剩 7 分`)」、「路線＋站牌 (`5040 捷運大園 · 7m`)」六種格式。
  - 設定頁提供**膠囊即時預覽**，並可自訂「進站時是否顯示路線編號」。
- **智慧 Bus+ 通知解析與過濾**
  - 自動過濾 Bus+ 排程等待通知（例如 `將於 5:07 PM ~ 5:37 PM 期間及公車到站 30 內發送通知`），避免誤顯示假 `0 分鐘`。
  - 自動過濾末班車已駛離、尚未發車、今日未營運、已過站等非倒數狀態，並修正重複站名後綴（如 `捷運大園站站` → `捷運大園站`）。
  - 支援半形與全形括號 `(...)`、`[...]`、`（...）`、`【...】`、中英文倒數格式以及 `RemoteViews` 文字備援。
- **多層防殺後台復原機制**
  - 內建**電池最佳化白名單引導**、**開機與更新自動重綁（`BOOT_COMPLETED` / `MY_PACKAGE_REPLACED`）**、**每 6 小時 `JobScheduler` 輕量保活巡檢**，避免多日未搭公車導致監聽服務在背景被回收。
  - 首頁提供「**重新同步 Bus+ 通知**」按鈕，並內建下拉控制中心快捷磁貼「**Bus+ 同步**」，免開 App 即可一鍵重連並同步。
- **多語言支援**
  - 採用 Android 原生 `LocaleManager` 與 `localeConfig`，支援 **系統預設 / 繁體中文 / 简体中文 / English / 日本語** 即時切換（介面、通知與快捷磁貼同步套用）。
- **問題回報友善**
  - 設定頁內建預設關閉的「**開發者解析紀錄**」開關，需要回報解析異常時開啟即可查看並一鍵複製最近 15 筆記憶體暫存紀錄。

---

## 運作原理

```text
[ Bus+ App (hearsilent.busplus) ]
         │  (發布上車提醒通知)
         ▼
[ LiveStatusNotificationListenerService ]  (純本機監聽，自動過濾群組摘要)
         │
         ▼
[ LiveStatusNotificationParser ]  (過濾排程等待/末班訊息、提取路線/站名/剩餘分鐘)
         │
         ▼
[ Android 16 Native Live Updates API ]  (ProgressStyle + ShortCriticalText)
         │
         ▼
[ 系統狀態列膠囊 ＆ 鎖定螢幕即時動態 ]
```

---

## 系統需求與設定步驟

### 系統需求
- **作業系統**：Android 16（API 36）或以上版本
- **必備 App**：已安裝台灣公車 App **Bus+**（`hearsilent.busplus`）

### 使用方式
1. 開啟 **Bus+ 即時動態**，依首頁狀態卡或「設定 → 權限與防殺後台」依序開啟：
   - **讀取狀態通知**（通知存取權限）
   - **顯示即時通知**（`POST_NOTIFICATIONS`）
   - **即時動態 (Live Updates)** 權限
   - **關閉電池最佳化**（強烈建議開啟，防止多日未使用被系統殺後台）
2. 開啟 **Bus+ App** → 選擇要搭乘的路線與站牌 → 點擊「**上車提醒**」→ 進入「**進階通知**」→ 設定「**30 分鐘內持續通知**」（可依習慣自訂）。
3. 當公車進入提醒時間開始倒數時，狀態列與鎖定螢幕就會自動出現即時動態膠囊；若想即時預覽樣式，也可使用首頁「測試工具」發送模擬通知。

### 小米 / HyperOS 防殺後台建議
若使用 Xiaomi / Redmi / POCO 裝置，建議於「設定 → 小米 / HyperOS 防殺後台設定」依序完成：
1. 開啟本 App 的 **背景自啟動**（設定頁內建直達按鈕）。
2. 將省電策略設為 **無限制**（設定頁內建直達按鈕）。
3. 於最近使用的 App 畫面中**鎖定**本 App。
4. 可選：在下拉控制中心加入「**Bus+ 同步**」快捷磁貼，隨時一鍵喚醒與同步。

---

## 開發與建置

```bash
# 執行單元測試
./gradlew test

# 編譯 Debug APK
./gradlew assembleDebug

# 執行 Lint 檢查
./gradlew lintDebug
```

若要建置正式簽章 Release APK / AAB，請複製 `keystore.properties.example` 為 `keystore.properties` 並填入你的簽章資訊。

---

## 致謝與開源授權

- 本專案基於 Jimmy Huang（`jimmy90109`）之開源專案 [jimmy90109/live-status-reminder](https://github.com/jimmy90109/live-status-reminder) 精簡重構，專注於台灣 Bus+ 的即時動態體驗與穩定性最佳化。
- 本專案採用 [MIT License](LICENSE) 條款開放原始碼。
