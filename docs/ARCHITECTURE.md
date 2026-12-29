# 架构说明

## 总体分层

```
┌──────────────────────────── Compose UI ─────────────────────────────┐
│ MainActivity → NavHost("main"/"detail"/"reader"/"login"/"rank"/…)   │
│ ui/  MainScreen  DetailScreen  ReaderScreen  ExtraScreens  RankScreen│
│ ui/theme/  BukaTheme（可切换浅色/深色色板 + 设计 token）               │
│ ui/components/  BukaWidgets（顶栏/底栏/封面/卡片/头像/Toast/骨架屏…） │
└───────────────┬──────────────────────────────────────────────────────┘
                │ StateFlow<UiState> + 方法调用
┌───────────────▼──────────────── ViewModel ───────────────────────────┐
│ MainViewModel（首页/书架/搜索/设置/账号/主题/分组/云同步）             │
│ DetailViewModel（详情、目录、评论回复点赞排序、收藏、下载）             │
│ ReaderViewModel（章节内容、阅读进度、目录、阅读设置）                   │
│ RankViewModel（漫画/轻小说排行榜）                                    │
└───────────────┬──────────────────────────────────────────────────────┘
                │ suspend 调用
┌───────────────▼────────────── Repository ────────────────────────────┐
│ BukaRepository —— DTO ⇄ 领域模型；收藏/历史/下载(Room)；搜索筛选；     │
│ 评论；资料修改；线上收藏与阅读进度合并；下载/离线章节                   │
└───────┬─────────────────────────────────────┬────────────────────────┘
        │                                     │
┌───────▼──────────── remote ─────────┐  ┌────▼──── local ─────────────┐
│ CopyApiClient（网关：节流/冷却/切节点）│  │ BukaDatabase（Room v3）      │
│ CopyService（Retrofit /api/v3）       │  │  favorites 含 groupName 字段 │
│ CopyNodeManager（network2 动态节点）   │  │ SettingsStore（DataStore）   │
│ CopyProtocol（头族/签名/设备画像）     │  │  主题/排序/分组/点赞/历史    │
│ CopyAuthInterceptor / CopyCookieJar   │  └─────────────────────────────┘
│ bili/ BiliNovelClient + Parser        │  ← 轻小说检索/详情/目录（HTML）
│ BukaSslSocketFactory / BukaSslSocket  │  ← 原生 BoringSSL（JNI）
└───────────────────────────────────────┘
```

## 关键设计

### 1. 单一 Activity + Compose Navigation

`MainActivity` 只挂一个 `NavHost`，路由：

| route | 说明 |
| --- | --- |
| `main` | 底部四 Tab：推荐 / 收藏 / 搜索 / 更多（由 `BukaTab` 控制，状态用 `rememberSaveable`） |
| `detail/{kind}/{pathWord}?title=` | 作品详情（目录 / 相关评论 / 相关推荐） |
| `reader/{kind}/{pathWord}/{chapterUuid}?title=` | 漫画 / 轻小说阅读器（支持本地已下载章节） |
| `rank` | 排行榜（漫画 / 轻小说，日 / 周 / 月 / 总榜） |
| `login` / `account` / `settings` / `downloads` | 登录注册、个人中心（资料修改 / 同步）、设置（含主题）、下载管理 |

参数统一 URL-encode。`MainViewModel` 在 `ThemeRoot` 中创建并传入 `BukaNavHost` 复用，
登录 / 设置返回后状态不丢；`BukaTheme(darkTheme)` 根据 `MainUiState.themeMode`
（system / light / dark）切换 `BukaColors` 动态色板与系统栏图标色。

### 2. 状态与副作用

- 每个页面一个 `UiState` data class + `MutableStateFlow`，Compose 侧 `collectAsState()`；
- 所有网络 / 数据库操作都在 `viewModelScope` 的 IO 调度器里，用 `runCatching` 包住，
  失败写入 `error` 或忽略（不让异常冒泡到主线程）；
- 书架排序、阅读偏好、主题模式、书架分组、评论点赞、搜索历史、账号信息存在 DataStore，`Flow` 驱动 UI；
  `MainViewModel` 通过 `combine` 合并成单一 `MainUiState`。
- 主题模式（`system` / `light` / `dark`）由 `ThemeRoot` 读取后调用 `BukaTheme(darkTheme)`，
  同时设置 `isAppearanceLightStatusBars` / `isAppearanceLightNavigationBars`。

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
入口：进入收藏 Tab 自动检查（3 分钟节流）+ 工具栏刷新图标按钮；已登录时拉线上收藏更新元数据，
本地收藏缺少元数据的再逐部补拉详情（每次最多 6 部）。

书架视觉状态：未读（无历史或页码为 0）显示封面右上角小红点；有更新显示封面左上角 **NEW**
角标与品牌色「更新至 xxx」；已读只显示「看到 xxx」，不堆叠文字标签。有阅读进度的卡片右侧
提供圆形播放键直接续读。

### 7. 书架分组模型

- `FavoriteEntity.groupName: String`（空串 = 未分组），Room `version = 3`，迁移 `MIGRATION_2_3`
  使用 `ALTER TABLE favorites ADD COLUMN groupName TEXT NOT NULL DEFAULT ''` 保留旧数据；
- 自定义分组名保存在 `SettingsStore.shelfGroups`（DataStore），收藏列表中出现但未登记的分组名
  也会合并进分组菜单；
- `BukaDao.moveFavorites(keys, group)` 一条 SQL 批量更新；`BukaRepository.moveFavorites` 去掉首尾空白；
- 管理模式下勾选后可从工具栏「移动」选择已有分组 / 新建分组 / 未分组（移出）。

### 8. 搜索筛选与联想

- `BukaRepository.search()` 返回 `SearchPage(items, rawCount)`：`rawCount` 是服务端原始分页数，
  供 ViewModel 维护独立游标（`searchRawOffset`），本地过滤后分页不丢页；
- 漫画关键词搜索走 `/api/v3/search/comic`；该接口不返回状态 / 题材元数据，因此仅在用户选择状态或题材
  筛选时按需调用详情补齐（`enrichComicMeta`，内存缓存），失败或元数据缺失时不误过滤；
- 空关键词 + 题材 / 排序走 `/api/v3/comics`（服务端过滤）；状态筛选本地判定；
- 联想 `loadSuggestions()`：本地历史 / 书架标题 / 题材名即时匹配，再 350ms 防抖请求远端候选，
  `MainViewModel` 用独立 `suggestJob` 取消过期请求。

### 9. 评论交互

- `CommentItem` 增加 `id` / `uuid` / `replyTo` / `replies` / `liked` 与 `stableId`、`replyTargetId`；
- 排序在 UI 层完成：热度按点赞数（含本地 +1）降序，最新保持服务端顺序；
- 点赞状态持久化到 `SettingsStore.likedComments`（`stringSetPreferencesKey`），列表订阅该 Flow；
- 回复：点击「回复」记录 `replyingTo`，输入框显示回复条；提交时同时携带 `reply_id` / `parent_id`，
  成功后把新回复插入本地楼中楼（失败不污染本地列表）。

### 10. 个人资料与云端同步

- 昵称：`POST /api/v3/member/update/info`（字段 `nickname`），成功后写回 `SettingsStore.username`；
- 头像：相册图片压缩到 512px JPEG → `POST /api/v3/upload/image/`（multipart 字段 `image`，
  并附带公共表单字段）→ 成功后 `update/info` 写 `avatar`；上传失败则保存到
  `filesDir/avatar_local.jpg` 并以 `file://` 作为本地头像兜底，`normalizeAvatar` 保留 `file://`；
- 云端同步 `syncRemoteShelf()`：拉取 `member/collect/comics|books` 写入本地收藏；
  拉取 `member/browse/comics|books`，用 `last_chapter_id` / `last_chapter_name`
  （兼容 `last_browse_*`）合并到本地 `HistoryEntity`：缺失时补建，云端更新时间更晚或本地无进度时更新章节，
  同章节保留本地页码，避免丢失进度。

### 11. 主题色板

- `BukaColors` 改为读取快照状态 `paletteState` 的对象，`BukaTheme` 根据 `darkTheme` 写入
  `LightPalette` / `DarkPalette`，既有 `BukaColors.X` 调用点随主题自动重组；
- 色板覆盖 `Bg / Card / CardAlt / ImgBg / ListTitle / Text / TextLight / TopTabText /
  Emphasize / EmphasizeDeep / EmphasizeSoft / Divider / Outline / Shadow` 等 token；
- 底栏 PNG 图标、顶栏返回键、更多页图标在深色模式下通过 `ColorFilter.tint` 适配；
  阅读器正文背景仍使用独立的阅读少见主题（浅灰 / 米黄 / 夜间）。

### 12. 目录约定

| 目录 | 职责 |
| --- | --- |
| `data/local` | Room 实体 / DAO / 数据库迁移；DataStore 设置读写 |
| `data/remote` | Retrofit 接口、DTO、协议基线、网关、TLS 实现 |
| `data/remote/bili` | 轻小说站点请求与 HTML 解析（列表 / 搜索 / 详情 / 目录 / 正文） |
| `data/repository` | 业务编排（DTO→模型、收藏/历史/下载、搜索、评论、资料修改、云同步） |
| `domain/model` | `ShelfItem`、`SearchPage`、`CommentItem`、`ChapterItem`、`DetailPage` 等 |
| `ui` | Compose 页面 + ViewModel（含 `RankScreen` / `RankViewModel`） |
| `ui/components` | 通用组件（顶栏、底栏、封面、按钮、头像、空状态、Toast、骨架屏…） |
| `ui/theme` | 设计 token 与浅色 / 深色动态色板 |
