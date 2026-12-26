# CLAUDE.md

本文件为 AI 编码助手在本仓库协作时提供精简、准确的工程约定与架构参考。

> **语言约定：** 与用户交流、代码注释、文档与提交信息均使用中文。

## 项目定位

**Pixel Geo（原点罗盘）** 是基于 Kotlin Multiplatform (KMP) + Compose Multiplatform 的双端（Android / iOS）单屏指南针与 WGS-84 原始坐标测绘工具。

- **包名**：`vip.mystery0.pixel.geo`
- **核心原则**：零网络权限（`AndroidManifest.xml` 严禁引入 `INTERNET` 权限）、纯本地硬件 API 直出 WGS-84 原始坐标、纯单屏精密仪表体验。

## 常用命令

```bash
# 运行全部单元与离线地理集成测试
./gradlew :composeApp:testAndroidHostTest

# 构建 Android Debug APK
./gradlew :androidApp:assembleDebug

# 构建 Android Release AAB（签名优先读 local.properties，其次环境变量，缺省回退 debug 签名）
./gradlew :androidApp:bundleRelease

# 同步 iOS 构建版本号到 iosApp/Configuration/Config.xcconfig
./gradlew :composeApp:updateAppleBuildVersion
```

- **签名键名**（见 `signing.gradle`）：`SIGN_KEY_STORE_FILE`、`SIGN_KEY_STORE_PASSWORD`、`SIGN_KEY_ALIAS`、`SIGN_KEY_PASSWORD`。
- **iOS 构建**：在 macOS 上用 Xcode 打开 `iosApp/` 运行；Windows 上可通过 Kotlin/Native 交叉编译校验 `iosArm64` / `iosSimulatorArm64` 源码。

## 架构分层（Clean Architecture + MVI）

所有版本号统一在 `gradle/libs.versions.toml` 管理；依赖注入集中在 `composeApp/.../di/AppModule.kt` 与双端 `PlatformModule.*.kt`。

- **领域层（`commonMain/domain`）**：
  - 模型：`LocationModel`（可空 `altitude` / `horizontalAccuracy`）、`CompassHeading`（含 `magneticDeclination` 与 `MagneticAccuracy`）、`Attitude`、`NorthMode`、`CoordinateFormat`（`DD` / `DDM` / `DMS`）、`LockedBearing` / `BearingDelta`、`OfflinePlace`。
  - 用例：`FormatLocationUseCase`（含分秒进位与 `359.6° → 000°` 归一）、`CalculateBearingDeltaUseCase`（跨北最短弧与北向切换偏角换算）、`BuildShareTextUseCase`。
- **数据与平台层（`commonMain/data` + `androidMain` + `iosMain`）**：
  - `CompassSensor` / `LocationSensor`：
    - `androidMain/data/sensor/AndroidCompassSensor.kt`：`TYPE_ROTATION_VECTOR` + 四方向 `remapCoordinateSystem` + `GeomagneticField` + `FusedLocationProviderClient`（含 `lastLocation` 首帧快显与权限授予后 `restartLocationUpdates()`）。
    - `iosMain/data/sensor/IOSLocationCompassManager.kt`：`CLLocationManager` + `CMMotionManager`（按活跃 `UIWindowScene` 方向校正 `headingOrientation` 与重力矢量水平仪、授权变更自动恢复定位）。
    - 切后台或屏幕旋转时必须注销传感器与定位监听，但**仅在权限撤销时清空已缓存位置与真北基准**，避免旋转闪烁。
  - 离线逆地理编码（`commonMain/data/geocoder`）：
    - `BinaryOfflineGeocoder` 纯 Kotlin 解析 `composeResources/files/cn_counties.bin`（2,851 中国区县 WGS-84 多边形）与 `global_cities.bin`（34,313 全球城市），`Dispatchers.Default` 懒加载 + 空间网格索引；原始数据打包脚本见 `tools/build_offline_geo.py`。
  - `UserPreferencesRepository`：基于 AndroidX DataStore 持久化北向模式与坐标格式。
  - `util/ShareUtil.*.kt`：`shareText`（iOS 通过活跃 `UIWindowScene` 顶层控制器弹出并配置 iPad `popoverPresentationController`）、`copyToClipboard`、`openInMaps`（Android `geo:` / iOS `https://maps.apple.com/`）。
- **表现层（`commonMain/presentation`）**：
  - `CompassViewModel` / `CompassUiState` / `CompassIntent`：MVI 单向数据流，含 GPS 精度分级（`<10m` / `10–50m` 含边界 / `>50m`）、100m 离线地名查询防抖与权限状态联动。
  - UI 组件（`presentation/ui/`）：
    - `Theme.kt`：方案 B（Glacial Obsidian Minimal）独立语义色令牌 `PixelGeoColors`。
    - `CompassCanvas.kt`：自适应同心环带防碰撞表盘（固定指针、偏航外轨、外圈数字、刻度环、四方位字、向量限幅牛眼水平仪）。
    - `CompassScreen.kt`、`LocationDataPanel.kt`、`InstrumentControls.kt`：四边 `WindowInsets.safeDrawing` 避让，覆盖手机竖屏/横屏与平板竖屏/横屏四种窗口形态。
    - `InstrumentIcons.kt`：内置 11 个轻量 `ImageVector`，**禁止引入重量级 `material-icons-extended`** 以控制 APK 与 iOS 静态库体积。

## 双端与本地化约束

- 入口：Android 为 `androidApp/src/main/kotlin/vip/mystery0/pixel/geo/MainActivity.kt`；iOS 为 `composeApp/src/iosMain/.../MainViewController.kt` → `iosApp/iosApp/ContentView.swift`。
- 文案必须同步维护 `composeApp/src/commonMain/composeResources/values/strings.xml` 与 `values-zh/strings.xml`，禁止硬编码可见 UI 文本。
- `versionCode` 由 `git rev-list HEAD --count` 自动计算，`versionName` 读取 `gradle/libs.versions.toml` 的 `app-version`。

## CI/CD 发布流程

- `.github/workflows/google-play-internal.yml`：`master` 分支推送且最新提交信息含 `ci`（或手动触发）→ 构建签名 AAB 发布至 Google Play `internal` 渠道。
- `.github/workflows/build_android.yml`：`v*` 标签 → 构建 AAB & Universal APK 发布 GitHub Release → 自动提交至 Google Play `production` 渠道。
- `.github/workflows/build_ios.yml`：手动触发构建并上传至 TestFlight（保持独立不变）。
- 所需 Secrets：`SIGN_KEY_BASE64`、`SIGN_KEY_STORE_PASSWORD`、`SIGN_KEY_ALIAS`、`SIGN_KEY_PASSWORD`、`GOOGLE_PLAY_SERVICE_ACCOUNT_JSON` 及 `IOS_*`。
