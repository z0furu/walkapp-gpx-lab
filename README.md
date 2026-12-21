# WalkApp GPX Lab

在獲授權的 Android 測試環境匯入 GPX、規劃路線及模擬定位。單一 `:app` 包含手動操作、受保護的外部排程入口及可選的 Health Connect 整合。只試 GPX 不需啟用模擬位置或授權健康寫入。安裝不會建立排程或開始行走。

## 安裝前確認

- 套件為 `com.walkapp`，版本 1.0（versionCode 1）。原先使用此套件的裝置只有在簽章相符、版本相容時才可保留資料更新。更新會沿用原有偏好、每日路線與可能已授予的權限，既有外部呼叫也可能繼續生效。先確認沒有進行中或即將啟動的行程。簽章不符請停止，勿卸載或清除資料。
- 初版公開套件 `org.routelab.manual` 與目前套件可並存。系統不會移轉其資料或權限。需要路線時先從舊版匯出 GPX，再在新版匯入並儲存，重新核對收藏及設定。開發人員選項只能指定一個模擬位置 App。
- 建議使用隔離的測試裝置及帳戶。沒有預設行程、個人路線、簽章金鑰或常駐的網路控制服務。

## 健康資料與選擇權

**模擬步數會影響健康統計。** 在支援 Health Connect 的裝置上，尚未授權時按「開始」會先顯示說明。可取消行程，或前往系統選擇是否授予寫入步數權限。拒絕後仍會開始模擬，但不能寫入。已授權時，手動和排程行程均會嘗試寫入，無須每次確認。

步數由模擬距離估算，使用 AndroidX Health Connect 的 StepsRecord，包含時段、時區位移、步數與依開始時間產生的紀錄識別碼。為維持相容，紀錄標記為手機自動記錄，並非感測器量測。獲准讀取步數的其他 App 可能將它計入活動量。本程式只要求寫入步數，不讀取健康紀錄。撤銷請到 Health Connect 的應用程式權限停用步數寫入，既有紀錄需另行管理。未支援、拒絕或寫入失敗時，畫面估算與成功同步的每日累計可能不同。

## 用 adb 指定模擬位置

先授予定位權限並將 WalkApp GPX Lab 選為模擬位置應用程式。在地圖點「座標」，開啟「允許 adb 指定座標」。開關預設關閉，切換後立即儲存。服務要求 `android.permission.DUMP`，一般 App 無法呼叫。

```sh
adb shell am start-foreground-service -n com.walkapp/.walk.WalkService \
  -a com.walkapp.JUMP --ed lat 25.0478 --ed lon 121.517
```

開啟後，指令會直接接替行程並固定在指定位置（HOLDING），不再詢問。可在數秒後用 `adb shell dumpsys location` 核對 gps。測試完按「停止」並關閉開關。單獨關閉開關不會停止已啟動的模擬。

- `lat`（−90 到 90）與 `lon`（−180 到 180）必須同時為有限的 Double，含邊界與 (0, 0)。缺一項、型別錯誤或數值無效時只記一行警告，保留原狀及待處理的選點。
- 兩項皆未提供或開關關閉時，只處理 App 待執行的瞬移。收藏捷徑與外部分享仍只選點。

## 選用的排程入口

只有自行設定的受信任系統呼叫端才需要這項功能。先在 App 確認合成路線，選「設為每日路線」。這只會儲存路線，沒有內建時間表。若不用排程，請勿設定外部呼叫端。若已有外部工作，需在該呼叫端停用。

- `com.walkapp/.walk.WalkService` 接受明確的前景服務 Intent，動作為 `com.walkapp.AUTO_START`。參數為 `steps`（Long）、`minutes`（Int）及 `run`（不含個資的識別字串）。參數無效、無可用每日路線或正在走路、暫停時會拒絕。已抵達或維持位置可能被新行程接替。成功抵達會自動收尾。
- 選用的透明頁 `com.walkapp/.ui.AutoWakeActivity` 接收相同的 `run` 和 `wakeDelay`（秒數字串），只等待服務回應或逾時，單獨開啟不會開始行走。兩個元件都要求 `android.permission.DUMP`。排程不會代為請求健康權限。
- 行程事件記在應用程式私有檔案中，可能含時間、識別字串、目標、距離、步數、結果及警告。追加時清理逾 30 日或超過 500 筆的紀錄。請勿分享日誌。此專案不提供裝置管理或排程安裝腳本。

## 先試匯入

1. 使用 Android 8.0 以上的測試裝置。只安裝自己從原始碼建置的測試 APK。建議使用專用測試機，避免干擾日常導航或既有排程。
2. 將 [合成三角形](samples/triangle.gpx) 放到測試機，開啟 WalkApp GPX Lab，點「匯入 GPX」選檔。預期看到約 0.38 km 的封閉三角形。座標位於零度經緯線附近海面，只供幾何測試，請勿用於導航或重新規劃。
3. 可用「存成路線」及「我的路線」檢查儲存與載入，或匯出 GPX。只試匯入時不需指定模擬位置 App。匯入上限 10 MB，至少需兩個可用點。

### 匯入後核對路線

- GPX 含多段軌跡時，目前會將有效的軌跡點依檔案順序合成一條路線，段與段之間也可能被直線連接。若原檔包含中斷或不同的行程，建議先分開匯出再逐一匯入。
- 匯入會移除過近的相鄰點並簡化軌跡，最多保留 5,000 點。因此點數、距離或細節可能與原 App 不完全相同。儲存前先檢查起終點、距離以及地圖上的軌跡，尤其是跨段連線。

### 沿原軌跡反向載入與匯出

匯入 GPX 後，先按「存成路線」。在「我的路線」中點選路線名稱可載入原方向，按同一條路線旁的「反向載入」則會交換起終點，並反轉整條軌跡，而不是重新規劃起終點之間的路線。

反向載入不會覆寫原收藏、變更每日路線或自動開始行程。若想保留反向版本，可再按「存成路線」，另取名稱。

載入後可按「匯出 GPX」並選擇儲存位置；檔案會依目前路線的方向輸出軌跡點。這是路線幾何的匯出，不是原始 GPX 檔的完整備份（原檔的逐點時間、海拔等資料不會保留）。請另外保留原檔。

### 匯入失敗時

- **可用的點少於 2 個**：請從原 App 改匯出「軌跡」或「路線」，不要只匯出釘選地點。GPX 的獨立地標（`wpt`）不是路線；有有效的軌跡點（`trkpt`）時只使用軌跡點，沒有時才使用路線點（`rtept`）；兩種點不會合併計算。請確認所用的點至少有兩個。很接近的相鄰點也會被視為重複。各種點的定義見 [GPX 1.1 規格](https://www.topografix.com/GPX/1/1/)。
- **無法讀取檔案**：若檔案在雲端或壓縮檔中，先將 `.gpx` 檔存到 Android 的「下載」資料夾，再從 App 內選取。可先用上面的合成範例檢查檔案選擇和匯入是否正常。
- **檔案超過 10 MB**：回到來源 App 匯出較短的路段，或先簡化軌跡再匯出。不必為了匯入而開啟模擬位置或健康權限。

## 手動模擬與還原

**模擬定位會影響同一裝置上的其他 App。** 開始前記下原本的模擬位置選項。不同套件可以並存，但只應讓一個 App 控制模擬位置。

1. 在測試裝置啟用開發人員選項，進入「設定 → 開發人員選項 → 選取模擬位置應用程式」，指定 WalkApp GPX Lab。無須開啟 USB 偵錯。
2. 授予使用期間的精確定位，建議允許通知以便控制前景服務。匯入後手動按「開始」，或選點後按「跳到這裡」。桌面收藏捷徑和外部分享只會選點。
3. 手動行程暫停、抵達及切回桌面仍可能維持模擬位置。請在 App 或通知按「停止」，確認常駐通知消失，再把模擬位置應用程式改回「無」或原選項。若為此才開啟開發人員選項，可再關閉。用可信任的定位工具確認位置已更新，再繼續其他定位用途。若未恢復，請先停用模擬位置並重新啟動測試裝置。

## 自行建置

準備 JDK 17、Android SDK Platform 35 和 Build Tools，設定 ANDROID_HOME 或由 Android Studio 設定本機 SDK。首次建置需要下載依賴。在解壓後的專案根目錄執行

```sh
./gradlew clean testDebugUnitTest assembleDebug
```

Windows 使用 gradlew.bat。輸出為 `app/build/outputs/apk/debug/app-debug.apk`。本機產生的 Debug 金鑰可能不同，無法覆蓋另一簽章的安裝。此版本只供測試。

## 資料、依賴與限制

- 地圖與路線資料 © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright)。osmdroid 載入 MAPNIK 圖磚，圖磚服務可從請求推知瀏覽區域及 IP。允許定位後，開啟時會嘗試定位並以目前位置作為起點。
- 匯入 GPX 由本機解析，直接套用軌跡。編輯路線點、重新規劃或產生路線時，可能把起點、途經點和終點座標送至 routing.openstreetmap.de 的 OSRM 步行服務。搜尋地名時會把查詢文字送到 Nominatim。選點、分享或捷徑預覽可能將座標送至 nominatim.openstreetmap.org 查詢地址。勿使用敏感路線。外部服務可能限流或中斷，若要散布 APK 或大量使用，先核對 [OSM 圖磚政策](https://operations.osmfoundation.org/policies/tiles/) 與 [Nominatim 使用政策](https://operations.osmfoundation.org/policies/nominatim/)，必要時改用自管或有合約的服務。
- 路線、收藏、跳點歷史、海拔設定與圖磚快取保留在本機。收藏名稱及座標可能由系統啟動器保存，通知可顯示位置，匯出的檔案由選定的文件提供者管理。請自行管理分享與刪除。
- 前景服務使用定位及喚醒鎖。Android 測試定位提供者與 Google Play services Location 負責定位，後者可用性依裝置而異。無法保證每個 App 都會採用模擬定位或立即恢復。
- 建置使用 Gradle Wrapper、Android Gradle Plugin、Kotlin、AndroidX Compose、Lifecycle、協程、Serialization、OkHttp、AndroidX Health Connect、osmdroid 與 Google Play services Location。測試使用 JUnit、Robolectric、Compose UI Test 與 MockWebServer。版本見 [依賴清單](gradle/libs.versions.toml)，各依賴適用自身條款。

## 貢獻與授權狀態

開發前請閱讀 [專案規則](AGENTS.md)。使用 AI 協助開發時，請先完成下方的 AgentFlow 設定。

專案原始碼採 [Apache-2.0](LICENSE)，第三方元件適用其各自條款，見 [第三方說明](THIRD_PARTY.md)。這不是 Google Play 發行版，沒有提供官方 APK。貢獻時，請以合成資料提供重現步驟、預期行為及回歸測試，附上上述建置結果。請勿提交實際位置、裝置識別碼、金鑰、日誌或本機設定。

### AgentFlow

在要工作的 checkout 根目錄使用 [Skills CLI](https://github.com/vercel-labs/skills) 還原 [AgentFlow 官方技能](https://github.com/agfnow/agentflow)。每個新 worktree 都要各自安裝一次。單純建置 Android App 可略過。

```sh
npx skills install -a codex --frozen-lockfile
```

重新開啟該工作區的 Codex 對話，確認技能清單包含 `agentflow`。一般開發請求會依 [開發流程](AGENTS.md#agentflow-開發流程) 啟用技能。回到相同工作區可輸入 `godev` 接續任務。筆記只存在本機，切換工作區或重新 clone 不會帶入舊筆記。含敏感資訊的請求請先移除敏感內容，並以 `nolog:` 開頭避免記錄該回合。

更新時在專用工作區執行 `npx skills update agentflow --project`，檢查上游變更及 `skills-lock.json` 差異，驗證後透過 PR 提交鎖檔。其他工作區同步後重新執行安裝指令並加上 `--force`，再開新對話。鎖檔讓團隊可還原相同內容，毋須在開發規則中維護版本號。
