# Pixel Geo（原点罗盘）UX 重设计与双端功能优化规格

- **日期**：2026-12-26
- **视觉方案**：方案 B · 现代极简原生光感风（Glacial Obsidian Minimal），参考概念图 `docs/design/concepts/concept-b-native-minimal.png`
- **适用范围**：Android（手机竖屏/横屏、平板竖屏/横屏）与 iOS（iPhone 竖屏/横屏、iPad 竖屏/横屏/分屏），100% `commonMain` Compose Multiplatform UI + 平台传感器与系统能力适配

---

## 1. 产品目标与 UX 决策

1. **保持纯单屏精密仪表定位**：不引入多 Tab 或二级页面，在单屏内以高对比度、低认知负担呈现全部定向与 WGS-84 测绘信息。
2. **修复现存双端核心缺陷**：
   - 修复表盘顶部固定指示线压盖外圈数字的问题（严格分环带，零重叠）。
   - 修复四边安全区避让（状态栏、挖孔/灵动岛、导航栏/Home Indicator），覆盖竖屏、横屏与平板。
   - 修复 GPS 精度指示灯语义色 Bug（绿 `<10m` / 黄 `10–50m` 含边界 / 红 `>50m` / 灰 无信号）。
   - 修复方位角四舍五入显示 `360°` 的边界问题（归入 `000°`）。
   - 修复定位权限拒绝无降级提示/无设置入口，以及授权后不自动重启定位流的问题。
   - 修复海拔缺失时显示 `0.0 m` 误导值的问题（改为可空 `Double?`，无有效海拔显示 `--`）。
   - 修复 Android 横屏/平板方向下传感器坐标系未按屏幕旋转重映射的问题。
   - 修复 iOS 分享使用已弃用 `keyWindow` 以及 iPad 缺少 `popoverPresentationController` 崩溃风险。
3. **新增单屏专业测绘体验**：
   - **航向锁定（Bearing Lock）**：轻点表盘或下方锁定胶囊即可锁定/解锁目标航向；表盘外轨显示青色偏航短弧与空心菱形目标标，胶囊实时显示 `锁定 042° · 偏左 9°` / `已对准` / `相反 180°`；切换真北/磁北时自动用磁偏角换算目标，保持物理地理方向不变。
   - **磁偏角与磁场校准闭环**：顶栏在真北模式下显示带符号磁偏角（如 `偏角 +4.2°`）；右侧显示磁场状态（`磁场正常` / `待检测` / `磁场干扰`），干扰态高亮警示，轻点可就地展开「8 字校准」轻提示卡片。
   - **三格式坐标与高效单行复制**：支持 `DD` / `DDM` / `DMS` 三种 WGS-84 格式（含完整进位处理）；点击任意单行（纬度/经度/海拔）直接复制该行并触发图标变勾动画 + 触觉反馈 + 轻提示。
   - **外部地图直达**：不引入任何第三方地图 SDK，直接通过 Android `geo:` URI 与 iOS Apple Maps URL 打开原始 WGS-84 坐标；若设备无可用地图应用则优雅降级为复制坐标并提示。

---

## 2. 视觉系统（方案 B · Glacial Obsidian）

独立定义语义颜色令牌 `PixelGeoColors`，避免 Material 角色误用导致信号灯语义漂移：

| Token | Hex | 用途 |
|---|---|---|
| `background` | `#070E18` | 页面全幅深曜石蓝黑背景 |
| `dialCenter` / `dialEdge` | `#0E2236` → `#070E18` | 缓存径向渐变盘底光感（零实时模糊） |
| `surface` | `#101E2D` | 悬浮坐标仪表卡片底色 |
| `surfaceElevated` | `#16283B` | 顶栏开关、锁定胶囊与次级控件底色 |
| `surfacePressed` | `#203A50` | 按压态反馈底色 |
| `ink` | `#F3F8FF` | 主读数、主刻度、固定指针、坐标数值 |
| `muted` | `#B0C7DB` | 标签、姿态数值、次要说明 |
| `tickMedium` | `#C5D9EB` | 10° 中刻度 |
| `tickMinor` | `#93B6D0` (72% alpha) | 2° 细刻度（较概念图微幅提亮以保障户外可读性） |
| `outline` | `#41617A` | 卡片 1dp 细描边与胶囊边框 |
| `divider` | `#304B61` | 卡片内行分隔线 |
| `primary` / `onPrimary` | `#93D7FF` / `#041A29` | 选中开关、格式激活态、地图打开主胶囊 |
| `north` | `#6DE7FC` | 正北箭头与「北」方位字 |
| `bearing` | `#62EBEB` | 偏航短弧、目标空心菱形、锁定胶囊描边与文字 |
| `bubble` | `#5795B6` | 未水平态透光气泡 |
| `level` | `#96F7F0` | 绝对水平（`|pitch|<1° && |roll|<1°`）闭合亮环与气泡 |
| `gpsExcellent` | `#36E6A0` | GPS `< 10m` 优秀 |
| `gpsGood` | `#FFCF5B` | GPS `10–50m`（含两端）一般 |
| `gpsPoor` | `#FF7885` | GPS `> 50m` 较差 |
| `gpsNone` | `#7C91A7` | 无信号/未授权/未知 |
| `interference` | `#FF968D` | 磁场干扰警示色 |

---

## 3. 表盘防碰撞几何规格（按半径 `R` 等比自适应）

表盘为自适应正方形 `Canvas`，依据容器尺寸动态缩放（手机竖屏约 `240–320dp`，紧凑横屏约 `190–260dp`，平板可达 `360–420dp`）。所有图层严格分区在互不相交的同心环带内：

| 图层（从外到内） | 半径区间（相对 `R`） | 说明 |
|---|---|---|
| 固定倒三角指针（12 点） | `0.935R – 0.990R` | 白色实心倒三角，尖端朝内，永不触碰内侧图层 |
| 航向锁定外轨（偏航短弧 + 空心菱形） | `0.865R – 0.905R` | 仅锁定时绘制；只画最短弧；`±1°` 对准时收弧留菱形 |
| 旋转角度数字（`0, 30, …, 330`） | 中心 `0.755R` | 始终反旋保持正立，与外轨及刻度环均留安全净空 |
| 旋转刻度环（2°/10°/30°） | `0.585R – 0.665R` | 2°/10°/30° 三级长度，`0°` 位置绘制外指青色北标三角 |
| 旋转四方位字（北/东/南/西） | 中心 `0.445R` | 正北使用 `north` 亮青色，始终保持正立 |
| 牛眼水平仪（十字准星 + 外环 + 气泡） | `0 – 0.315R` | 气泡中心按欧氏距离限幅在 `outerRing - bubbleRadius` 内，斜向不越界 |

- 盘面与主读数共享同一帧归一化角度；使用累积角度 + `Spring.DampingRatioNoBouncy` 消除 359°/0° 跨北反转。
- `formatHeadingDegrees`: `((round(angle).toInt() % 360) + 360) % 360`，固定三位零补齐显示（如 `033°`、`000°`）。

---

## 4. 全尺寸响应式双端布局（手机 / 横屏 / 平板）

根布局全幅铺设 `#070E18`，内部内容容器统一应用 `WindowInsets.safeDrawing` 扣除状态栏、挖孔/灵动岛及底部导航/手势条（横屏左右两侧同样扣除）。根据安全区内可用 `maxWidth` / `maxHeight` 分为三种布局模式：

1. **手机竖屏（`maxWidth < 600.dp && maxHeight >= maxWidth`）**：
   - 顶栏（真北/磁北 + 偏角 + 磁场状态）→ 居中主方位角与姿态读数 → 自适应正圆表盘（`weight(1f)`）→ 航向锁定胶囊 → 悬浮圆角坐标卡片 → 独立底部操作行（复制 / 地图打开 / 分享）。
2. **平板竖屏（`maxWidth >= 600.dp && maxHeight >= maxWidth`）**：
   - 同样纵向清晰阅读顺序，整体内容限宽居中（`widthIn(max = 640.dp)`），表盘最大可放大至 `420.dp`，主读数与卡片留白按平板尺度扩展。
3. **横屏（手机横屏 & 平板横屏：`maxWidth > maxHeight`）**：
   - 居中双栏布局（平板宽屏 `widthIn(max = 1120.dp)`，栏间距 `16–28dp`）：
     - **左栏（定向视域）**：紧凑主方位角 + 姿态读数（当高度极紧凑 `<390dp` 时自动收紧字号与间距）、自适应正圆表盘（`weight(1f)`）、锁定胶囊。
     - **右栏（控台与 WGS-84 仪表）**：顶栏（真北/磁北 + 偏角 + 磁场状态）、悬浮坐标卡片（大字号或极紧凑屏幕下仅卡片内部允许平滑滚动，顶部模式条与底部操作行始终固定可见）、独立底部操作行（复制 / 地图打开 / 分享）。

---

## 5. 架构与接口变更

- **Domain (`commonMain`)**：
  - 扩展 `CoordinateFormat` 增加 `DDM`。
  - 新增 `MagneticAccuracy`、`LockedBearing`、`BearingDelta`、`LocationPermissionState`。
  - 扩展 `CompassHeading`（增加 `magneticDeclination: Float?`、`accuracy: MagneticAccuracy`）。
  - 调整 `LocationModel`（`altitude: Double?`、`horizontalAccuracy: Double?`）。
  - 新增 `CalculateBearingDeltaUseCase`，扩展 `FormatLocationUseCase`（支持 DDM、进位修复、磁偏角与三位角度格式化）与 `BuildShareTextUseCase`。
- **Platform (`androidMain` & `iosMain`)**：
  - `AndroidCompassSensor`：依据显示旋转执行 `SensorManager.remapCoordinateSystem`、接入 `onAccuracyChanged`、发射 `magneticDeclination`、检查 `hasAltitude()`/`hasAccuracy()`、支持权限授予后安全重启定位更新。
  - `IOSLocationCompassManager`：接入 `CLHeading.headingAccuracy`、计算 `magneticDeclination`、根据设备/界面方向设置 `headingOrientation` 与修正 `CMMotionManager` 俯仰/翻滚轴、检查 `verticalAccuracy >= 0` / `horizontalAccuracy >= 0`、监听 `locationManagerDidChangeAuthorization` 自动恢复定位。
  - `PlatformActions`（原 `ShareUtil` 扩展或新增 `MapUtil`）：`openInMaps(latitude, longitude, label): Boolean`；修复 `ShareUtil.ios.kt` 使用活跃 `UIWindowScene` 顶层控制器并配置 iPad `popoverPresentationController`。
- **Unit Tests (`commonTest`)**：
  - 为 `FormatLocationUseCase`、`CalculateBearingDeltaUseCase`、`BuildShareTextUseCase`、`CompassViewModel` 编写完整边界测试（含 359.6° 归一、DDM/DMS 进位、GPS 9.9/10.0/50.0/50.1 精度边界、跨北偏航弧方向、真/磁北切换目标换算、权限状态流转）。
