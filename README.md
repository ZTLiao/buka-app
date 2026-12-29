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
- 最近更新支持 72 个题材分类筛选
- 排行榜：漫画 / 轻小说 × 日榜 / 周榜 / 月榜 / 总榜

### 书架（收藏）
- **新视觉**：极简留白头部、状态标签页（全部 / 未读 / 已读 / 有更新）、轻量工具栏
- **排序**：更新时间（默认）/ 最近阅读 / 名称，下拉选择并持久化
- **分组**：支持自定义分组、按分组筛选，管理模式支持勾选后**批量移动分组 / 移出分组 / 删除**
- **状态标识**：未读封面小红点；有更新显示 **NEW** 角标与品牌色更新行；已读仅展示阅读进度
- **续读**：有阅读进度的作品显示圆形播放键，点击直接续读
- **阅读进度**：每条显示「看到 第xx话」，分组标签以文件夹图标同行展示
- 右上角图标按钮：检查更新（3 分钟节流）、管理书架
- 登录后同步线上收藏与阅读进度（`browse` 记录中的 `last_chapter_id` / `last_chapter_name`），
  本地收藏自动补全最新章节

### 搜索
- 漫画 / 轻小说切换
- **筛选面板**：题材、状态（全部 / 连载中 / 已完结）、排序（默认 / 人气 / 最近更新 / 最新上架）
- **搜索联想**：本地历史 / 书架 / 题材即时匹配 + 350ms 防抖远端候选
- 搜索历史、热门搜索词、一键清除历史

### 作品详情
- 支持拷贝风 / 哔咔风两种布局
- 多分组目录（正序 / 倒序、加载更多）、题材标签、相关推荐
- 相关评论：**按热度 / 最新排序**、**点赞**（本地持久化）、**回复评论**、发表评论
- 收藏、章节下载（离开详情页后后台继续下载）

### 阅读器
| 漫画 | 轻小说 |
| --- | --- |
| 左右翻页 / 卷纸模式 | 浅灰 / 米黄 / 夜间 三种背景 |
| 点击左右区域翻页（支持左手模式） | 字号 / 行距 / 段距 / 页边距 可调 |
| 末页「本话已完」卡片，可直接下一话 | 首行缩进排版，标题区专题样式 |
| 自动记忆阅读页码，下次进入接着看 | 自动记忆阅读段落 |
| 相邻页预加载、阅读常亮 | 菜单进度条可跳转、上一卷 / 下一卷 |
| 目录抽屉、亮度调节、蓝屏护眼、页码浮标 | 目录抽屉、同左（亮度 / 蓝屏 / 页码） |
| 已下载章节离线阅读 | — |

### 账号与云端同步
- 拷贝漫画账号登录 / 注册（注册接口使用明文密码 + `source=freeSite`，返回无 token 时自动登录）
- 个人中心：**修改昵称**、**更换头像**（上传接口不可用时落本地头像兜底）、
  一键同步线上书架与阅读进度
- 云端同步：线上收藏、浏览记录中的阅读进度、会员资料（昵称 / 头像）
- 无头像时使用 App logo 兜底

### 主题与体验
- **全局夜间模式**：跟随系统 / 浅色 / 深色，三态可选；页面色板、底栏图标、系统状态栏 / 导航栏同步适配
- 统一设计 token（`BukaColors` / `BukaRadius` / `BukaSpacing` / `BukaTextSizes`）与通用组件
- 骨架屏、空状态、Toast、回到顶部、书籍详情收藏提示
- 自定义启动页与自适应图标（血轮眼 logo）
- 下载管理 / 本地漫画

### 稳定性
- 原生 BoringSSL 套接字修复 use-after-free 崩溃
- 全局异常兜底（后台线程吞掉、主线程无感重启、崩溃循环保护）
- 修复 210 业务错误误触发 5 分钟风控的问题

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
│   │   ├── MainActivity.kt            # 单 Activity + Compose Navigation + 全局主题
│   │   ├── BukaApplication.kt         # Application：图片加载器 + 全局崩溃兜底
│   │   ├── data/
│   │   │   ├── local/                 # Room v3（收藏含分组 / 历史 / 下载）、DataStore 设置
│   │   │   ├── remote/                # CopyManga 3.1.1 协议、网关、TLS 还原
│   │   │   │   └── bili/              # 轻小说站点（哔哩轻小说）请求与 HTML 解析
│   │   │   └── repository/            # 业务仓库（收藏 / 历史 / 下载 / 搜索 / 评论 / 资料）
│   │   ├── domain/model/              # 领域模型（ShelfItem / SearchPage / CommentItem…）
│   │   ├── di/                        # Hilt 模块
│   │   └── ui/                        # Compose 界面（首页 / 书架 / 搜索 / 详情 / 阅读器 / 榜单 / 设置…）
│   │       ├── theme/                 # 可切换浅色 / 深色色板与设计 token
│   │       └── components/            # 通用组件（顶栏 / 底栏 / 封面 / 卡片 / Toast / 骨架屏…）
│   ├── jniLibs/<abi>/libbuka_tls.so   # 预编译的原生 TLS 库（可重编）
│   └── res/                           # 原版 iBuka 资源 + 新增品牌图
├── build.gradle.kts
docs/                                  # 架构 / 构建 / 协议 / 抓包研究
tools/re/                              # BoringSSL 复原构建脚本与 ClientHello 分析工具
gradle/, gradlew, gradlew.bat
```

### 文档导航

| 文档 | 内容 |
| --- | --- |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | 分层架构、状态管理、书架判定、主题与分组模型 |
| [docs/BUILDING.md](docs/BUILDING.md) | 环境要求、常用命令、Release 签名与发布流程 |
| [docs/PROTOCOL.md](docs/PROTOCOL.md) | 请求头族、签名、节点调度、TLS 指纹还原 |
| [CHANGELOG.md](CHANGELOG.md) | 版本更新记录 |
| [CONTRIBUTING.md](CONTRIBUTING.md) | 参与贡献与提交规范 |
| [SECURITY.md](SECURITY.md) | 安全问题反馈方式 |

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
