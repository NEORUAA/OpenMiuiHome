# OpenMiuiHome

用 Kotlin、Jetpack Compose 和 AGSL 重写的 HyperOS 桌面。界面采用 Miuix Glass、Miuix Icons 和 Kyant 连续圆角，窗口动画通过 Android 原生接口与系统手势联动。

[下载预发布版](https://github.com/NEORUAA/OpenMiuiHome/releases/tag/prerelease) · [提交 Issue](https://github.com/NEORUAA/OpenMiuiHome/issues/new/choose) · [查看许可证](LICENSE)

## 效果演示

<p align="center">
  <a href="docs/media/showcase.mp4"><img src="docs/media/preview.webp" width="23%" alt="手机桌面完整演示，点击查看原始录屏"></a>
  <a href="docs/media/pad-home.webp"><img src="docs/media/pad-home.webp" width="34%" alt="平板桌面、小组件、文件夹与 Dock"></a>
  <a href="docs/media/pad-settings.webp"><img src="docs/media/pad-settings.webp" width="34%" alt="平板系统设置中的 OpenMiuiHome 关于页"></a>
</p>

[原始录屏（36 秒 · 1220 × 2656 · MP4）](docs/media/showcase.mp4) · [平板桌面](docs/media/pad-home.webp) · [平板设置](docs/media/pad-settings.webp)

## 功能

- **桌面**　分页、抽屉、文件夹、图标布局、搜索、负一屏和双指编辑。
- **小组件**　Android AppWidget、MAML、堆叠切换、相册选图和尺寸调整。
- **手势与最近任务**　应用启停、打断与并行动画、任务切换、分屏和小窗。
- **大屏**　横竖屏布局、平板 Dock、工作台和多窗口交互。

项目仍在开发。部分 MAML 内容、系统导航和多窗口功能依赖具体系统版本、服务与授权。

## 选择安装版本

| 变体 | 包名 | 用途 |
| --- | --- | --- |
| `system` | `com.miui.home` | 对接 HyperOS 系统桌面、导航和最近任务，预发布版使用此变体 |
| `standalone` | `io.github.neoruaa.openhome` | 与原桌面共存，适合体验界面和调试布局 |

最低支持 Android 15（API 35）。系统版使用独立签名，覆盖安装需要系统允许该签名更新桌面并授予对应权限。替换系统桌面前，请备份原版 APK 和桌面布局，确认可以恢复。首次体验可自行构建独立版。

## 本地构建

使用 JDK 21，安装 Android SDK Platform 37.1、Platform 37.2、Build Tools 37.0.0、NDK 27.1.12297006 和 CMake 3.22.1（与 [CI 工作流](.github/workflows/main.yml) 保持一致）。设置 `ANDROID_HOME`，或在 `local.properties` 中指定 `sdk.dir`。

将 [Glasmio](https://github.com/NEORUAA/Glasmio) 的 `main` 源码放在仓库同级的 `Glasmio` 目录，已有检出可在 `local.properties` 中设置 `glasmio.sourceDir`。对应版本及主题实现见 [iOS 外观](docs/ios-theme.md)。

```sh
./gradlew :app:assembleStandaloneDebug
./gradlew :app:testSystemDebugUnitTest
./gradlew :app:assembleSystemRelease
```

APK 输出到 `app/build/outputs/apk/` 下的对应变体目录。

### 签名

本地通过环境变量指定项目证书。配置后，Debug 和 Release 使用同一密钥。缺少项目证书时，Debug 使用 Android 调试签名，Release 输出未签名 APK。

| 本地环境变量 | GitHub Actions Secret | 内容 |
| --- | --- | --- |
| `OPENMIUIHOME_KEYSTORE` | `SIGNING_KEY` | 本地填写 PKCS#12 文件路径，Actions 填写文件的 Base64 编码 |
| `OPENMIUIHOME_KEY_ALIAS` | `ALIAS` | 密钥别名，默认 `OpenMiuiHome` |
| `OPENMIUIHOME_STORE_PASSWORD` | `KEY_STORE_PASSWORD` | 密钥库密码 |
| `OPENMIUIHOME_KEY_PASSWORD` | `KEY_PASSWORD` | 私钥密码，默认与密钥库密码一致 |

项目发布证书的 SHA-256 指纹为 `A6:E4:3B:E5:25:1F:05:3E:D5:E0:5F:E2:50:83:88:2C:31:77:C0:FC:2A:C0:B7:BC:BB:59:EB:8E:C8:81:59:C9`。

### 滚动预发布

[GitHub Actions](.github/workflows/main.yml) 在合并请求中运行测试和编译。每次推送到 `main` 后，工作流构建、签名并验证系统版 APK。发布前会再次检查主分支的最新提交，更新同一个 `prerelease` 标签并替换上一次的安装包。

## 参与开发

优先保证 HyperOS 原版功能。第三方增强与可选主题通过独立接入点扩展桌面。提交前请阅读[贡献指南](CONTRIBUTING.md)和[架构约定](AGENTS.md)，在 PR 中说明原版回归情况及 AI 工具的使用情况。

## 开源致谢

感谢以下开源项目的作者、维护者和每一位贡献者。OpenMiuiHome 的许多细节都离不开你们的工作。

- [Miuix](https://github.com/compose-miuix-ui/miuix) 为桌面设置提供了 HyperOS 风格的界面组件、偏好设置项、玻璃材质和图标。
- [Glasmio](https://github.com/NEORUAA/Glasmio) 为可选的 iOS 外观提供了液态玻璃渲染、控件、导航栏、设置组件与符号图标。
- [Kyant](https://github.com/Kyant0) 的 [Shapes](https://github.com/Kyant0/Shapes) 和 [Capsule](https://github.com/Kyant0/Capsule) 让文件夹、最近任务卡片和搜索栏拥有平滑的连续圆角。
- [Kotlin](https://github.com/JetBrains/kotlin) 和 [AndroidX](https://github.com/androidx/androidx) 是项目的开发基础。桌面界面与手势交互使用 Jetpack Compose，图标取色使用 Palette。
- [Lottie for Android](https://github.com/airbnb/lottie-android) 和 [AndroidSVG](https://github.com/BigBadaboom/androidsvg) 分别用于播放矢量动画和渲染 SVG 插图。
- [gRPC Java](https://github.com/grpc/grpc-java) 的 Binder 传输层和 [Protocol Buffers](https://github.com/protocolbuffers/protobuf) 支持桌面布局迁移时的跨进程通信与数据读写。
- [JUnit 4](https://github.com/junit-team/junit4) 用于验证桌面布局、手势和动画逻辑。

## 许可证

项目代码采用 [GNU Affero General Public License v3.0](LICENSE)（`AGPL-3.0-only`）。应用内可通过「桌面设置 → 关于 → 开源许可证」离线查阅全文。

OpenMiuiHome 是独立社区项目。HyperOS、MIUI 及相关商标和原厂资源归各自权利人所有。第三方依赖及 Gradle Wrapper 遵循各自的许可证。
