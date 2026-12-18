# WalkApp GPX Lab | 手動路線測試

在自己管理、已取得測試授權的 Android 裝置上，用合成 GPX 檢查地圖、配速和定位反應。此為獨立開源專案，僅發布原始碼。套件為 `org.routelab.manual`，使用獨立資料目錄。沒有外部排程入口或健康資料整合。目標配速中的步數是本趟模擬估算。

## 先試匯入

1. 使用 Android 8.0 以上的測試裝置。只安裝自己從原始碼建置的測試 APK。建議使用專用測試機，避免干擾日常導航或既有排程。
2. 將 [合成三角形](samples/triangle.gpx) 放到測試機，開啟 WalkApp GPX Lab，點「匯入 GPX」選檔。預期看到約 0.38 km 的封閉三角形。座標位於零度經緯線附近海面，只供幾何測試，請勿用於導航或重新規劃。
3. 可用「存成路線」及「我的路線」檢查儲存與載入，或匯出 GPX。只試匯入時不需指定模擬位置 App。匯入上限 10 MB，至少需兩個可用點。

## 手動模擬與還原

**模擬定位會影響同一裝置上的其他 App。** 開始前記下原本的模擬位置選項。不同套件可以並存，但只應讓一個 App 控制模擬位置。

1. 在測試裝置啟用開發人員選項，進入「設定 → 開發人員選項 → 選取模擬位置應用程式」，指定 WalkApp GPX Lab。無須開啟 USB 偵錯。
2. 授予使用期間的精確定位，建議允許通知以便控制前景服務。匯入後手動按「開始」，或選點後按「跳到這裡」。桌面收藏捷徑和外部分享只會選點。
3. 暫停、抵達及切回桌面仍可能維持模擬位置。請在 App 或通知按「停止」，確認常駐通知消失，再把模擬位置應用程式改回「無」或原選項。若為此才開啟開發人員選項，可再關閉。用可信任的定位工具確認位置已更新，再繼續其他定位用途。若未恢復，請先停用模擬位置並重新啟動測試裝置。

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
- 建置使用 Gradle Wrapper、Android Gradle Plugin、Kotlin、AndroidX Compose、Lifecycle、協程、Serialization、OkHttp、osmdroid 與 Google Play services Location。測試使用 JUnit、Robolectric、Compose UI Test 與 MockWebServer。版本見 [依賴清單](gradle/libs.versions.toml)，各依賴適用自身條款。

## 貢獻與授權狀態

專案原始碼採 [Apache-2.0](LICENSE)，第三方元件適用其各自條款，見 [第三方說明](THIRD_PARTY.md)。這不是 Google Play 發行版，沒有提供官方 APK。貢獻時，請以合成資料提供重現步驟、預期行為及回歸測試，附上上述建置結果。請勿提交實際位置、裝置識別碼、金鑰、日誌或本機設定。
