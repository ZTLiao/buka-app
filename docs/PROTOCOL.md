# 协议与传输层说明

> 以下内容整理自对官方客户端 `com.copymanga.app` 3.1.1（versionCode 85）的抓包与静态分析，
> 仅用于技术研究。相关证据（ClientHello 解析、JA3 对比）见 `docs/research/`。

## 1. 接口基线

| 项目 | 值 |
| --- | --- |
| 版本 | `3.1.1`（versionCode `85`） |
| API 前缀 | `/api/v3` |
| 默认入口 | `api.copy202602.com`（国内账号节点） |
| 其他节点 | 只能通过 `/api/v3/system/network2` 动态发现（按响应时间排序） |
| 传输 | HTTP/1.1（无 h2 ALPN） |

接口声明见 `app/src/main/java/com/buka/reborn/data/remote/CopyService.kt`，DTO 见同目录 `dto/CopyDtos.kt`。

## 2. 请求头族

`CopyAuthInterceptor` 统一注入，字段与原版一致（大小写敏感）：

```
Accept, User-Agent, accept-encoding, platform, source, version, versionCode, webp,
region, referer, deviceInfo, pseudoID, umString, device, dt,
X-Auth-Timestamp, X-Auth-Signature
```

| 字段 | 说明 |
| --- | --- |
| `User-Agent` | `COPY/3.1.1` |
| `source` / `platform` | `copyApp` / `3` |
| `referer` | `com.copymanga.app-3.1.1` |
| `device` / `deviceInfo` | 设备品牌型号、系统版本等画像字段 |
| `pseudoID` | 16 位 base62 安装标识，首次生成后持久化不变 |
| `dt` | 进程启动日期 `yyyy.MM.dd` |
| `X-Auth-Timestamp` | 当前 unix 秒 |
| `X-Auth-Signature` | `HMAC-SHA256(key = UTF8(tapString), msg = UTF8(unixSeconds))` 小写 hex |
| `umString` | `MD5(UTF8(tapString))` 小写 hex |

`tapString` 取自原版 APK 公共签名证书 DER 的 MD5（`3af08590311032efe0660550a0563a53`），
不是用户私钥。**未登录时不会发送 `authorization` 头**——带上空的该头会导致部分接口返回 210 反破解。

POST 表单先写业务字段，再追加 `CopyProtocol.commonFormFields()` 公共参数。

密码编码分两种：

- **登录** `/api/v3/login`：`Base64(password + "-" + salt)`，salt 随机（见 `CopyProtocol.encodePassword`）；
- **注册** `/api/v3/register`：`password` 为明文，并附带 `source=freeSite`；若注册响应不含 `token`，
  客户端会自动再调用一次登录接口获取 token。

> 注意：`210` 属于业务错误（反破解 / 风控提示），不应按网络错误处理；早期版本误把它当成
> 节点故障触发 5 分钟冷却，已在 1.1.0 修复。

## 3. 网关策略（`CopyApiClient`）

- 全局最小请求间隔 350ms，`maxRequests = 8`、`maxRequestsPerHost = 3`；
- 业务码非 200 直接作为错误抛出，**不换节点重试**；
- `210`（反破解 / 风控）、`403`、`429` → 进入 5 分钟冷却，期间请求直接失败；
- 仅网络异常或 5xx 时降级节点并尝试下一个匿名候选；
- 登录 / 收藏等账号接口只走当前账号节点一轮。

## 4. TLS 指纹还原

原版客户端是 Flutter 3.13.0（Dart 3.1.0），网络栈为引擎内嵌 BoringSSL，因此它的
ClientHello 与 Android 系统 TLS 差异很大。为了和原版一致，本项目把同一份 BoringSSL
编译成了 `libbuka_tls.so`：

| 项目 | 值 |
| --- | --- |
| BoringSSL commit | `74646566e93de7551bfdfc5f49de7462f13d1d05` |
| Flutter engine | `1ac611c64eadbd93c5f5aba5494b8fc3b35ee952` |
| 协议版本 | TLS 1.2 / 1.3 |
| GREASE | 关闭 |
| ALPN | 无（因此只能 HTTP/1.1） |
| 套件 | BoringSSL 默认 18 套件顺序 |

实现要点（`app/src/main/cpp/buka_tls_jni.cpp`）：

- `SSL_CTX_new(TLS_client_method())` + `SSL_CTX_set_min_proto_version(TLS1_2_VERSION)`；
- `SSL_CTX_set_grease_enabled(ctx, 0)`；不设置 ALPN、不发送 `status_request`；
- `SSL_CTX_set_verify(ctx, SSL_VERIFY_NONE)`，证书链与主机名校验仍由 OkHttp 的
  `X509TrustManager` 完成；
- 复用 OkHttp 已建好的 TCP 连接（`dup()` fd 后交给 `SSL_set_fd`），保证只有一条 TCP 连接；
- 句柄表 + 引用计数，避免读线程阻塞在 `SSL_read` 时被另一线程 `close()` 造成 use-after-free。

如何重新编译见 [BUILDING.md](BUILDING.md)。抓包证据与 JA3/JA4 对比数据在
`docs/research/`（`clienthello_*.json`、`ja3_comparison.json`、`boringssl_static_findings.md`）。

## 5. 内容与账号

### 漫画 / 轻小说

| 能力 | 接口 |
| --- | --- |
| 漫画详情 | `GET /api/v3/comic2/{path_word}`（含 `groups` / `suggestion` / `is_collect`） |
| 章节列表 / 内容 | `GET /api/v3/comic/{path_word}/group/{group}/chapters`、`/api/v3/comic/{path_word}/chapter2/{uuid}` |
| 漫画搜索 | `GET /api/v3/search/comic?q=&q_type=&limit=&offset=&_update=true` |
| 漫画列表 / 分类 | `GET /api/v3/comics?theme=&ordering=&limit=&offset=` |
| 题材计数 | `GET /api/v3/theme/comic/count` |
| 更新 / 排行 / 推荐 | `GET /api/v3/update/newest`、`/api/v3/ranks`、`/api/v3/recs` |
| 轻小说（哔哩源） | 站点 HTML 解析（列表 / 搜索（含图片验证码）/ 详情 / 目录 / 正文），见 `data/remote/bili/` |
| 轻小说（拷贝源） | `GET /api/v3/search/books`、`/api/v3/book/{path_word}`、`/api/v3/book/{path_word}/volumes`、`/api/v3/book/{path_word}/volume/{volume_id}`（`txt_addr` 卷 TXT 按 `start_lines/end_lines` 切章）、`/api/v3/bookcomments?book_id=` |

> 注意：搜索接口与 `/api/v3/comics` 列表项目前都不返回连载状态 / 题材（实测），
> 状态与题材筛选在客户端按需通过详情补齐并缓存；`finished` 参数不会被服务端识别。

### 账号 / 收藏 / 阅读进度

| 能力 | 接口 / 字段 |
| --- | --- |
| 会员信息 / 修改资料 | `GET /api/v3/member/info`、`POST /api/v3/member/update/info`（`nickname` / `avatar`） |
| 收藏列表 / 收藏操作 | `GET /api/v3/member/collect/comics\|books`、`POST /api/v3/member/collect/comic\|book` |
| 云端浏览记录（阅读进度） | `GET /api/v3/member/browse/comics\|books`，行内含 `last_chapter_id` / `last_chapter_name` |
| 评论列表 / 发表评论 | `GET /api/v3/comments?comic_id=`、`POST /api/v3/member/comment`（回复附带 `reply_id` / `parent_id`） |
| 头像上传 | `POST /api/v3/upload/image/`（multipart 字段 `image`，实测当前服务端返回 404，客户端已做本地兜底） |

图片与 TXT 走 CDN，不带 `authorization`，仅带统一 UA 与 referer。

字段含义与解析见 `CopyDtos.kt`，容错细节见 `BukaRepository.kt`。
