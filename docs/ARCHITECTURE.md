# 架构说明

## 总体分层

```
┌──────────────────────────── Compose UI ─────────────────────────────┐
│ MainActivity  →  NavHost("main" / "detail" / "reader" / "login" …)  │
│ ui/  MainScreen  DetailScreen  ReaderScreen  ExtraScreens           │
│ ui/components/  BukaWidgets（顶栏 / 底栏 / 封面 / 卡片 / 头像…）        │
└───────────────┬──────────────────────────────────────────────────────┘
                │ StateFlow<UiState> + 方法调用
┌───────────────▼──────────────── ViewModel ───────────────────────────┐
│ MainViewModel（首页 / 书架 / 搜索 / 设置 / 账号）                       │
│ DetailViewModel（详情、目录、评论、收藏、下载）                         │
│ ReaderViewModel（章节内容、阅读进度、阅读设置）                         │
└───────────────┬──────────────────────────────────────────────────────┘
                │ suspend 调用
┌───────────────▼────────────── Repository ────────────────────────────┐
│ BukaRepository —— DTO ⇄ 领域模型，本地收藏 / 历史 / 下载（Room）        │
└───────┬─────────────────────────────────────┬────────────────────────┘
        │                                     │
┌───────▼──────────── remote ─────────┐  ┌────▼──── local ─────────────┐
│ CopyApiClient（网关：节流/冷却/切节点）│  │ BukaDatabase（Room v2）      │
│ CopyService（Retrofit /api/v3）       │  │ SettingsStore（DataStore）   │
│ CopyNodeManager（network2 动态节点）   │  └─────────────────────────────┘
│ CopyProtocol（头族 / 签名 / 设备画像） │
│ CopyAuthInterceptor / CopyCookieJar   │
│ BukaSslSocketFactory / BukaSslSocket  │  ← 原生 BoringSSL（JNI）
└───────────────────────────────────────┘
```

## 关键设计

### 1. 单一 Activity + Compose Navigation

`MainActivity` 只挂一个 `NavHost`，路由：

| route | 说明 |
| --- | --- |
| `main` | 底部四 Tab：收藏 / 推荐 / 搜索 / 更多（由 `BukaTab` 控制，状态用 `rememberSaveable`） |
| `detail/{kind}/{pathWord}?title=` | 作品详情（目录 / 相关评论） |
| `reader/{kind}/{pathWord}/{chapterUuid}?title=` | 漫画 / 轻小说阅读器 |
| `login` / `account` / `settings` / `downloads` | 登录、个人中心、阅读设置、下载管理 |

参数统一 URL-encode。`MainViewModel` 在 `MainRoute` 作用域外创建并复用，登录 / 设置返回后状态不丢。

### 2. 状态与副作用

- 每个页面一个 `UiState` data class + `MutableStateFlow`，Compose 侧 `collectAsState()`；
- 所有网络 / 数据库操作都在 `viewModelScope` 的 IO 调度器里，用 `runCatching` 包住，
  失败写入 `error` 或忽略（不让异常冒泡到主线程）；
- 书架排序、阅读偏好、账号信息存在 DataStore，`Flow` 直接驱动 UI。

### 3. 网络层

- `CopyApiClient` 是唯一出口：统一节流（最小请求间隔 350ms）、单主机并发上限、
  遇到 210 / 403 / 429 进入 5 分钟冷却，仅在网络错误 / 5xx 时切换匿名节点；
- `CopyNodeManager` 启动时调用 `/api/v3/system/network2` 动态发现节点并按响应时间排序；
- TLS 传输由 `BukaSslSocketFactory` 交给自编译的 BoringSSL（`libbuka_tls.so`），
  OkHttp 只负责连接池、拦截器、Cookie 与证书校验，ClientHello 与原版 Flutter 客户端一致；
- 协议细节与抓包证据见 [PROTOCOL.md](PROTOCOL.md) 与 `docs/research/`。

### 4. 原生 TLS 桥接的线程安全

`BukaSslSocket` 的 `read()` 可能阻塞在 `SSL_read`，而 OkHttp 取消请求时会在另一个线程调用
`close()`。旧实现直接 `SSL_free + delete` 会导致 use-after-free（SIGSEGV）。

现在 `buka_tls_jni.cpp` 维护全局句柄表：

```
read / write / setTimeout / certificates → acquire(handle) 引用 +1
close()                                 → 从表里摘除、shutdown(fd) 唤醒阻塞读、引用 -1
最后一个引用释放                         → SSL_free + close(fd) + delete
```

因此 close 是幂等的，且在途操作永远看不到被释放的内存。

### 5. 崩溃兜底

`BukaApplication` 安装全局 `UncaughtExceptionHandler`：

- **后台线程 / 协程**：写日志后吞掉，进程继续；
- **主线程**：记录 `filesDir/crash_last.txt`，用 `AlarmManager` 延迟 300ms 拉起首页再退出进程，
  实现「无感重启」；60 秒内超过 5 次则不再重启，避免崩溃循环。

### 6. 书架「有更新」判定

| 数据 | 位置 |
| --- | --- |
| 作品最新话（名称 + uuid） | `FavoriteEntity.lastChapter` / `lastChapterUuid` |
| 作品更新时间 | `FavoriteEntity.updateAt`（远端 `datetime_updated`，缺失时回退收藏时间） |
| 阅读位置 | `HistoryEntity.chapterUuid` / `chapterName` / `page` |

判定：优先比较最新章节 uuid 与已读章节 uuid，取不到 uuid 时回退比较章节名。
入口：进入收藏 Tab 自动检查（3 分钟节流）+ 右上角「检查更新」；已登录时拉线上收藏更新元数据，
本地收藏缺少元数据的再逐部补拉详情（每次最多 6 部）。

### 7. 目录约定

| 目录 | 职责 |
| --- | --- |
| `data/local` | Room 实体 / DAO / 数据库迁移；DataStore 设置读写 |
| `data/remote` | Retrofit 接口、DTO、协议基线、网关、TLS 实现 |
| `data/repository` | 业务编排（DTO→模型、收藏/历史/下载、登录注册） |
| `domain/model` | `ShelfItem`、`ChapterItem`、`DetailPage`、`ShelfSort` 等 |
| `ui` | Compose 页面 + ViewModel |
| `ui/components` | 通用组件（顶栏、底栏、封面、按钮、头像、空状态…） |
| `ui/theme` | 颜色 / 字号（沿用 iBuka 配色并现代化为 Material 3） |
