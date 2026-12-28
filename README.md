<div align="center">

# 剪切漫画

**复活的布卡漫画** —— 基于 Jetpack Compose 的漫画 / 轻小说阅读客户端，还原 iBuka 的视觉与交互，并在其上补齐了现代 Android 体验。

[![CI](https://github.com/ZTLiao/buka-app/actions/workflows/android.yml/badge.svg)](https://github.com/ZTLiao/buka-app/actions/workflows/android.yml)
[![Release](https://img.shields.io/github/v/release/ZTLiao/buka-app)](https://github.com/ZTLiao/buka-app/releases)
[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.1-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84?logo=android&logoColor=white)](https://developer.android.com)

![首页](docs/screenshots/home.jpg) ![书架](docs/screenshots/shelf.jpg) ![详情](docs/screenshots/detail.jpg)

</div>

---

## 简介

**剪切漫画** 是一个用 Kotlin + Jetpack Compose 重写的漫画 / 轻小说阅读 App：

- 界面与配色（朱橙红 `#DD3D1F` + 浅灰底）来自原版 **iBuka（布卡漫画）** 的资源和布局；
- 内容与账号来自 **拷贝漫画** 3.1.1 协议（登录时仍使用「拷贝漫画账号」）；
- 业务只保留 **漫画 + 轻小说** 两条线，没有社区、商城等冗余模块。

> 本项目为个人学习 / 研究用途的非官方客户端，详见文末[免责声明](#免责声明)。

## 功能特性

### 首页
- 四个分类：精彩推荐 / 热门连载 / 轻小说 / 最近更新
- 三列 3:4 封面网格，圆角卡片 + 轻投影，封面不拉伸

### 书架（收藏）
- **排序**：更新时间（默认）/ 最近阅读 / 名称，选择会记住
- **阅读进度**：每条显示「看到 第xx话」；未读显示「未读」
- **更新提醒**：有新章节时封面右上角出现小红点，「更新至 第xx话」以品牌色显示
- 右上角「检查更新」：登录状态下拉取线上收藏，本地收藏自动补全最新章节
- 登录后自动同步线上收藏（含收藏、阅读历史），并补齐头像（无头像时用 App logo 兜底）

### 阅读器
| 漫画 | 轻小说 |
| --- | --- |
| 左右翻页 / 卷纸模式 | 浅灰 / 米黄 / 夜间 三种背景 |
| 点击左右区域翻页（支持左手模式） | 字号 / 行距 / 段距 / 页边距 可调 |
| 末页「本话已完」卡片，可直接下一话 | 首行缩进排版，标题区专题样式 |
| 自动记忆阅读页码，下次进入接着看 | 自动记忆阅读段落 |
| 相邻页预加载、阅读常亮 | 菜单进度条可跳转、上一卷 / 下一卷 |
| 亮度调节、蓝屏护眼、页码浮标 | 同左（亮度 / 蓝屏 / 页码） |

### 其他
- 搜索（漫画 / 轻小说切换、热门搜索词）
- 作品详情：多分组目录、相关评论、收藏、章节下载
- 下载管理 / 本地漫画
- 自定义启动页与自适应图标（血轮眼 logo）
- 深色半透明阅读菜单，Material 3 主题
- **稳定性**：原生 BoringSSL 套接字修复 use-after-free 崩溃；全局异常兜底（后台线程吞掉、主线程无感重启、崩溃循环保护）

## 截图

| 漫画阅读 | 轻小说阅读 | 书架更新提示 |
| --- | --- | --- |
| ![阅读](docs/screenshots/reader.jpg) | ![轻小说](docs/screenshots/novel.jpg) | ![书架](docs/screenshots/shelf.jpg) |

## 下载

前往 [Releases](https://github.com/ZTLiao/buka-app/releases) 下载最新 APK（`app-release.apk`）。

- 系统要求：Android 8.0（API 26）及以上，arm64-v8a / armeabi-v7a / x86_64
- 安装：允许「安装未知来源应用」，点击 APK 即可；升级会保留书架与登录状态

## 构建

```bash
# 环境：JDK 17、Android SDK（platform 35）
./gradlew assembleDebug        # 调试包 -> app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease      # 发布包 -> app/build/outputs/apk/release/app-release.apk
```

Release 签名从项目根目录的 `keystore.properties` 读取（不入库），格式见
[`keystore.properties.example`](keystore.properties.example)。完整说明（含如何重编
`libbuka_tls.so`、如何用 Android Studio 打开）请看 [docs/BUILDING.md](docs/BUILDING.md)。

## 项目结构

```
app/
├── src/main/
│   ├── AndroidManifest.xml
│   ├── cpp/buka_tls_jni.cpp           # BoringSSL ↔ JNI 桥接（句柄表 + 引用计数）
│   ├── java/com/buka/reborn/
│   │   ├── MainActivity.kt            # 单 Activity + Compose Navigation
│   │   ├── BukaApplication.kt         # Application：图片加载器 + 全局崩溃兜底
│   │   ├── data/
│   │   │   ├── local/                 # Room（收藏 / 历史 / 下载）、DataStore 设置
│   │   │   ├── remote/                # CopyManga 3.1.1 协议、网关、TLS 还原
│   │   │   └── repository/            # 业务仓库
│   │   ├── domain/model/              # 领域模型
│   │   ├── di/                        # Hilt 模块
│   │   └── ui/                        # Compose 界面（首页 / 详情 / 阅读器 / 设置…）
│   ├── jniLibs/<abi>/libbuka_tls.so   # 预编译的原生 TLS 库（可重编）
│   └── res/                           # 原版 iBuka 资源 + 新增品牌图
├── build.gradle.kts
docs/                                  # 架构 / 构建 / 协议 / 抓包研究
tools/re/                              # BoringSSL 复原构建脚本与 ClientHello 分析工具
gradle/, gradlew, gradlew.bat
```

更详细的介绍见 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)。

## 技术要点

- **协议还原**：拷贝漫画 3.1.1 的请求头族、表单公共参数、签名与节点调度见
  [docs/PROTOCOL.md](docs/PROTOCOL.md)；HTTP 层使用 OkHttp + 自定义 `SSLSocket`。
- **TLS 指纹还原**：将 Flutter 3.13.0（Dart 3.1.0）引擎内的 BoringSSL
  `74646566e93de7551bfdfc5f49de7462f13d1d05` 交叉编译为 `libbuka_tls.so`，
  以保持与原版一致的 ClientHello（18 个默认套件、无 GREASE、无 ALPN）。
  构建脚本：[tools/re/build_all.sh](tools/re/build_all.sh)，对比数据在 `docs/research/`。
- **稳定性**：读线程阻塞在 `SSL_read` 时被另一线程 `close()` 会造成 use-after-free；
  现在的 JNI 层使用句柄表 + 引用计数，close 只摘除句柄并 `shutdown(fd)`，
  等所有在途调用返回后再释放内存。

## 参与贡献

欢迎提 Issue / PR：见 [CONTRIBUTING.md](CONTRIBUTING.md)。安全问题请按
[SECURITY.md](SECURITY.md) 私下反馈。变更记录见 [CHANGELOG.md](CHANGELOG.md)。

## 免责声明

- 本项目是**个人学习与技术研究**用的非官方客户端，与「布卡漫画」「拷贝漫画」官方**没有任何关联**。
- App 内的漫画、轻小说内容、账号体系均来自上游服务，**版权归原作者及原平台所有**；
  本项目不存储、不分发任何内容，仅做客户端界面与协议交流学习之用。
- 请于下载后 24 小时内删除，不得用于任何商业用途。如有侵权，请提交 Issue 或邮件联系，我们将第一时间处理。

## 致谢

- **iBuka**：原版布卡漫画客户端的布局与视觉资源（用于还原界面）
- [BoringSSL](https://boringssl.googlesource.com/boringssl/)（Flutter 引擎内嵌版本）
- [Jetpack Compose](https://developer.android.com/jetpack/compose)、[OkHttp](https://square.github.io/okhttp/)、
  [Coil](https://github.com/coil-kt/coil)、[Hilt](https://dagger.dev/hilt/)、
  [Room](https://developer.android.com/training/data-storage/room)、[kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization)

## 许可证

[GPL-3.0](LICENSE) © 2026 ZTLiao
