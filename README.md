# Bus+ 即時動態 (Live Updates for Bus+)

專為台灣公車 App **Bus+**（`hearsilent.busplus`）打造的輕量輔助工具，透過 Android 16 原生 **Live Updates（即時動態）** 與 `Notification.ProgressStyle`，將 Bus+ 的上車提醒通知直接升級為狀態列膠囊與鎖定螢幕即時倒數卡片。

> **本機運行，無連網功能**：本專案未申請任何網路權限，所有通知解析與轉發皆在裝置本機完成。

---

## 主要特色（v2.0.0）

- **Android 16+ 原生即時動態**
  - 使用系統原生 `setShortCriticalText`、`android.requestPromotedOngoing` 與 `Notification.ProgressStyle`。
  - 通知頻道全程靜音，音效與震動提醒交由 Bus+ 自行處理，不重複打擾。
- **可自訂即時動態左側圖示**
  - 支援在設定頁自由選擇狀態列左側顯示：**原本的公車圖示**、**App 圖示（透明單色剪影）**，或**上傳自訂圖案**（支援 PNG / WebP / JPG，上限 2 MB，自動安全縮放至 96×96 並自動處理白底去背）。
- **Google Maps 同款導航箭頭進度條**
  - 展開後的倒數進度條採用 Google Maps 同款導航箭頭，並自動依系統深淺色主題切換黑/白圖示，進站時進度條自動轉為橘紅色高亮提示（可於設定自由開關）。
- **6 種膠囊文字格式 ＋ 即時預覽**
  - 內建「精簡英文 (`5040 · 7m`)」、「精簡中文 (`5040 · 7分`)」、「完整中文 (`5040 7分到站`)」、「極簡無點 (`5040 7m`)」、「僅剩餘時間 (`剩 7 分`)」、「路線＋站牌 (`5040 捷運大園 · 7m`)」六種格式，並提供即時膠囊預覽與「進站時顯示路線編號」開關。
- **智慧 Bus+ 通知解析與過濾**
  - 自動過濾 Bus+ 排程等待通知（如 `將於 5:07 PM ~ 5:37 PM 期間及公車到站 30 內發送通知`），避免誤顯示假 `0 分鐘`。
  - 自動過濾末班車已駛離、尚未發車、今日未營運、已過站等非倒數狀態，並修正重複站名後綴（如 `捷運大園站站` → `捷運大園站`）。
- **多層防殺後台復原機制**
  - 內建電池最佳化設定引導、開機與更新自動重綁（`BOOT_COMPLETED` / `MY_PACKAGE_REPLACED`）、每 6 小時 `JobScheduler` 輕量保活巡檢，並提供小米 / OPPO / vivo 背景自啟動與省電策略捷徑。
  - 首頁提供「**重新同步 Bus+ 通知**」按鈕，並內建下拉控制中心快捷磁貼「**Bus+ 同步**」。
- **零閃爍多語言即時切換 ＋ 全螢幕 Edge-to-Edge 漸層介面**
  - 支援 **系統預設 / 繁體中文 / 简体中文 / English / 日本語**，切換語言免重建視窗、不閃白畫面且保留目前捲動位置。
  - 介面上下採用柔和漸層淡出淡入的 Edge-to-Edge 設計。
- **可選開發者解析紀錄**
  - 設定頁內建預設關閉的「開發者解析紀錄」開關，需要回報解析問題時開啟即可檢視並一鍵複製最近 15 筆記憶體暫存紀錄。

---

## 運作原理

```text
[ Bus+ App (hearsilent.busplus) ]
         │  (發布上車提醒通知)
         ▼
[ LiveStatusNotificationListenerService ]  (本機監聽，自動過濾群組摘要)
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

## 系統需求與使用方式

- **作業系統**：Android 16（API 36）或以上版本
- **必備 App**：已安裝台灣公車 App **Bus+**（`hearsilent.busplus`）

### 設定步驟
1. 開啟 **Bus+ 即時動態**，至「設定 → 權限設定」依序允許：
   - **讀取狀態通知**
   - **顯示即時通知**
   - **即時動態**
   - **關閉電池最佳化**
2. 若使用小米、OPPO、vivo 裝置，至「設定 → 小米、OPPO、vivo 後台啟動設定」開啟背景自啟動與省電策略。
3. 開啟 **Bus+ App** → 選擇路線與站牌 → 點擊「**上車提醒**」→ 進入「**進階通知**」→ 設定「**30 分鐘內持續通知**」。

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

- 本專案基於 Jimmy Huang（`jimmy90109`）之開源專案 [jimmy90109/live-status-reminder](https://github.com/jimmy90109/live-status-reminder) 精簡重構。
- 本專案採用 [MIT License](LICENSE) 條款開放原始碼。
