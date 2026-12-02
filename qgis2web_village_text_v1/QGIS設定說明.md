# Module2 QGIS 設定說明 — village_text_points 圖層

本資料夾是以 `qgis2web_2026_10_11-19_18_20_376740` 為藍本建立的交付版本，
已加入 **village_text_points** 村落圖層（5 個村落點），
並完成 Module2 的 Part 1（Hover Map Tip）、Part 2（Open URL Action → VOSviewer）、
Part 3（雙視圖：左 Leaflet 地圖＋右 VOSviewer iframe）。

## 一、本資料夾新增／修改內容

| 檔案 | 說明 |
|---|---|
| `data/village_text_points_1.js` | qgis2web JSONP 格式村落圖層（5 features，變數 json_village_text_points_1） |
| `data/village_text_points.geojson` | 同一圖層的 GeoJSON，可直接拖入 QGIS |
| `Week09_Villages.gpkg` | GeoPackage（EPSG:4326，village_text_points 表，含全部屬性欄位） |
| `index.html` | 已按 jasminelau412/module_2 參考格式重寫（table popup、橙色圓點、永久標籤、雙視圖＋Step 10 腳本） |

其餘檔案（css/js/底圖影像/B24 照片點圖層）與原匯出完全相同。

## 二、村落屬性（Week09_Villages.gpkg / village_text_points）

| village_id | village_name | 經緯度 | 座標來源 |
|---|---|---|---|
| ULP | 上嶺皮村 | 113.93714, 22.27827 | mapcarta.com/15983376（沿用 week5 圖層） |
| HLP | 下嶺皮村 | 113.933329, 22.27906 | geonames（沿用 week5「下嶺皮＋沙咀頭中點」） |
| HKW | 黃家圍 | 113.934447, 22.276537 | mapcarta.com/15984538（沿用 week5「黃家圍＋龍井頭中點」） |
| SLP | 石榴埔村 | 113.930838, 22.272801 | geonames（沿用 week5 圖層） |
| MKV | 莫家村 | 113.92911, 22.27057 | mapcarta.com/N1291332940（沿用 week5 圖層） |

欄位：village_id (Text)、village_name (Text)、top_terms (Text, 多行)、
collocates (Text, 多行)、vos_url (Text)、location_note (Text)、source_files (Text)。

**位置不確定性聲明**：所有座標均沿用你自己 week5/6 圖層已記錄來源的代表點；
下嶺皮、黃家圍為「兩地約略中點」，非村落中心。代表點不代表每筆田野記錄的實際採集位置——
此聲明已寫入 location_note 欄位。

## 三、網頁版（兩個 HTML 檔）

本資料夾現有兩個獨立頁面，共用同一份村落資料（`data/village_text_points_1.js`）：

| 檔案 | 說明 |
|---|---|
| `index_blueprint.html` | **藍本格式版**：以三個 qgis2web 匯出為藍本、popup 欄位格式照 jasminelau412/module_2 參考頁（六欄 table popup、橙色 radius8 圓點、雙視圖 Step 9/10 原樣），其餘結構與參考版一致 |
| `index.html` | **美化版**（主頁面）：popup 只保留參考版的六欄欄位與 table 格式，其餘視覺全部重設計——紙墨風（米色紙底、Noto Serif TC 標題、印章紅點綴）、sepia 底圖濾鏡＋暗角、頂欄村落快速切換膠囊、右側面板卡片化（統計數字、資料來源註記）、popup 紙卡虛線表格樣式 |

美化版新增功能：頂欄／地圖膠囊按鈕點擊即飛到該村並開啟 popup（自動載入右側網絡）；
popup 與膠囊狀態雙向同步。Step 10 腳本（popupopen → iframe）與參考版逐字相同。

## 四、在 QGIS 中重現（若需要 .qgz 提交）

1. 把 `Week09_Villages.gpkg` 拖入 QGIS（或 Layer → Add Layer → Add Vector Layer）。
2. **Display Map Tips**：圖層右鍵 → Properties → Display → 勾 Enable Map Tips，
   HTML Map Tip 貼上：

```html
<div style="width:330px;padding:8px;font-family:sans-serif;line-height:1.5;">
  <h3>[% "village_name" %]</h3>
  <div>Village ID: [% "village_id" %]</div><hr>
  <b>Voyant — Top Keywords</b>
  <div style="white-space:pre-line">[% "top_terms" %]</div>
  <b>Voyant — Collocates</b>
  <div style="white-space:pre-line">[% "collocates" %]</div>
</div>
```

3. **Open URL Action**：Properties → Actions → Add：
   - Type: Open URL；Description: `Open VOSviewer Network`
   - Action text: `[% "vos_url" %]`
4. View → Show Map Tips 開啟；Attributes Toolbar 執行 Feature Action 測試。
5. 完成後另存 QGIS Project（.qgz）＋ GeoPackage（.gpkg）一併提交。

## 五、本機測試

直接雙擊 `index.html` 即可（自包含匯出，無需伺服器）。
如需伺服器：在本資料夾執行 `python -m http.server 8000` → 開啟 http://localhost:8000/

**發佈前提醒**（對應 Module 要求）：請用無痕視窗測試 VOSviewer iframe 是否成功載入；
若要公開分享，需將整個資料夾上傳到支援靜態網站的託管（GitHub Pages 等）。
