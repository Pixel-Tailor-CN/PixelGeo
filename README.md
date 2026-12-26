# 原点罗盘 (Pixel Geo)

<p align="center">
  <img src="androidApp/src/main/ic_launcher-playstore.png" width="180" alt="Pixel Geo Logo"/>
</p>

<p align="center">
  <strong>一款纯粹、零联网权限的跨平台高精度指南针与 WGS-84 原始坐标测绘工具。</strong>
</p>

<p align="center">
  <a href="https://github.com/Pixel-Tailor-CN/PixelGeo/releases/latest"><img src="https://img.shields.io/github/v/release/Pixel-Tailor-CN/PixelGeo" alt="GitHub Release"></a>
  <a href="https://play.google.com/store/apps/details?id=vip.mystery0.pixel.geo"><img src="https://img.shields.io/badge/Google_Play-PixelGeo-green?logo=google-play&logoColor=white" alt="Google Play"></a>
  <a href="https://apps.apple.com/cn/app/%E5%8E%9F%E7%82%B9%E7%BD%97%E7%9B%98/id6760229476"><img src="https://img.shields.io/badge/App_Store-PixelGeo-blue?logo=apple&logoColor=white" alt="App Store"></a>
  <a href="LICENSE"><img src="https://img.shields.io/github/license/Pixel-Tailor-CN/PixelGeo" alt="License"></a>
</p>

## 核心特性

- **高精度定向与航向锁定**：实时显示 `000°–359°` 方位角，支持**真北 / 磁北**切换与磁偏角读数；轻点表盘即可锁定目标航向，外轨绘制实时偏航弧与偏差方向，切换北向基准自动换算目标。
- **牛眼水平仪与磁场校准**：表盘中心集成俯仰/翻滚水平仪（绝对水平 `< 1°` 视觉高亮与触觉反馈）；磁场受干扰时实时警示并支持就地展开 8 字校准引导。
- **WGS-84 原始坐标直出**：直接调用底层硬件定位 API，绕过国内地图 SDK 的 GCJ-02 偏移；支持 **DD / DDM / DMS** 三格式切换、实时海拔与 GPS 精度分级（`<10m` 绿 / `10–50m` 黄 / `>50m` 红）。
- **100% 离线地名解析**：内置中国 2,851 个区县 WGS-84 边界多边形与全球 34,313 个城市索引，**全程不申请网络权限、不调用在线接口**，支持中英双语显示与单行快捷复制。
- **高效操作与优雅降级**：单行轻点复制位置/纬度/经度/海拔，支持一键复制全部、系统分享及外部地图直达；拒绝定位权限时降级为纯磁力计指南针，并提供系统设置快捷入口。
- **全形态双端适配**：基于 Compose Multiplatform 共享 UI，完整适配 Android 与 iOS 的手机竖屏、手机横屏、平板竖屏与平板横屏（含四边安全区避让与多方向传感器坐标系重映射）。

## 应用截图

<p align="center">
  <img src="docs/screenshots/screenshot.png" width="280" alt="手机竖屏截图"/>
  &nbsp;&nbsp;
  <img src="docs/screenshots/screenshot-landscape.png" width="460" alt="手机横屏截图"/>
</p>

## 项目结构

```text
PixelGeo/
├── androidApp/          # Android 入口、应用清单、图标与签名配置
├── composeApp/
│   ├── src/commonMain/  # 共享 UI、MVI 状态流、领域用例、离线逆地理编码引擎与双语资源
│   ├── src/androidMain/ # Android 旋转矢量传感器、FusedLocation、DataStore 与分享/地图
│   ├── src/iosMain/     # iOS CLLocationManager / CMMotionManager 桥接与系统能力
│   ├── src/commonTest/  # 跨端纯逻辑与表盘防碰撞单元测试
│   └── src/androidHostTest/ # 离线二进制地理库真实坐标集成测试
├── iosApp/              # Xcode 工程与 SwiftUI 宿主入口
├── tools/               # 离线地理数据压缩打包脚本（build_offline_geo.py）
└── docs/                # 视觉设计概念、UX 规格文档与历史设计归档
```

## 技术栈

- **跨平台框架**：Kotlin Multiplatform (KMP) + Compose Multiplatform (Android / iOS)
- **架构与状态**：Clean Architecture + MVI、Kotlin Coroutines & Flow、Jetpack Lifecycle
- **基础设施**：Koin（依赖注入）、MOKO Permissions（跨端权限）、AndroidX DataStore（偏好持久化）

## 构建与测试

### Android

```bash
# 运行全部单元与离线地理库集成测试
./gradlew :composeApp:testAndroidHostTest

# 构建 Debug APK
./gradlew :androidApp:assembleDebug

# 构建 Release AAB（需配置签名参数，未配置时本地自动回退 debug 签名）
./gradlew :androidApp:bundleRelease
```

签名信息优先读取 `local.properties`，其次读取环境变量：`SIGN_KEY_STORE_FILE`、`SIGN_KEY_STORE_PASSWORD`、`SIGN_KEY_ALIAS`、`SIGN_KEY_PASSWORD`。

### iOS

在 macOS 上使用 Xcode 打开 `iosApp/` 目录运行 `iosApp` Scheme（发布前可通过 `./gradlew :composeApp:updateAppleBuildVersion` 同步构建号）。

## 自动化发布（GitHub Actions）

- **Google Play 内部测试**（`.github/workflows/google-play-internal.yml`）：推送到 `master` 且最新提交信息包含 `ci`（或手动触发 `workflow_dispatch`）时自动构建 AAB 并发布到 Play `internal` 渠道。
- **Android 正式发布**（`.github/workflows/build_android.yml`）：推送 `v*` 标签后自动打包 AAB + Universal APK 发布 GitHub Release，并提交至 Google Play `production` 渠道。
- **iOS TestFlight**（`.github/workflows/build_ios.yml`）：手动触发构建 `.ipa` 并上传至 TestFlight。

## 相关文档与致谢

- [隐私政策](PRIVACY.md)
- [UX 重设计与架构规格](docs/superpowers/specs/2026-12-26-pixelgeo-redesign-design.md)
- **离线地理数据致谢**：
  - 中国 2,851 个区县边界来自 [AreaCity-JsSpider-StatsGov](https://github.com/xiangyuecn/AreaCity-JsSpider-StatsGov)（MIT），经 WGS-84 校准、多边形简化与二进制量化，边界交界处仅供参考。
  - 全球 34,313 个城市来自 [GeoNames](https://www.geonames.org/export/)（[CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)），最近城市不代表行政归属。

## 许可证

本项目采用 Apache License 2.0 许可证，详见 [LICENSE](LICENSE)。
