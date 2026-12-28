# libflutter.so BoringSSL 网络栈逆向台账

## 1. 版本定位（可复核证据）

| 项目 | 值 | 证据来源 |
|---|---|---|
| 原版 `libflutter.so` arm64-v8a | SHA256 `80e6ef6a4c9e512dd58e558c3e3431fab07e703349324ff284f9a075c030d2e8` (10 MB) | `copymanga_re/apktool-out/lib/arm64-v8a/libflutter.so` |
| 原版 `libflutter.so` x86_64 | SHA256 `015fa9c283701691582c6343ee8dc68122d12fd63fc31172548ebadf8291f0a4` (12 MB) | `copymanga_re/apktool-out/lib/x86_64/libflutter.so` |
| Dart SDK 版本串 | `3.1.0 (stable) (Tue Aug 15 21:33:36 2023 +0000) on "android_arm64"` | so 字符串 |
| Flutter 版本 | `3.13.0 stable` | `flutter/flutter@3.13.0/bin/internal/engine.version` |
| Flutter Engine commit | `1ac611c64eadbd93c5f5aba5494b8fc3b35ee952` | so 内嵌 40-hex；与 engine.version 一致 |
| Skia commit | `d58324bf653df78837bcf46685ca6141d86540ba` | so 内嵌 40-hex；与 engine DEPS 一致 |
| **BoringSSL commit** | **`74646566e93de7551bfdfc5f49de7462f13d1d05`** | `flutter/engine@1ac611c.../DEPS` 中 `dart_boringssl_rev` |
| BoringSSL 源码 | `https://boringssl.googlesource.com/boringssl/+archive/74646566e93de7551bfdfc5f49de7462f13d1d05.tar.gz` | 已下载至 `tools/re/boringssl/` |

> 注意：`copymanga_re/dart_restore/dart_project/.../libflutter.so.sym` 是后续用 Flutter 3.50 重建工程产生的带符号 so（162 MB，含 ML-KEM/ML-DSA），**不是**原版 so，不可用于原版地址反汇编。

## 2. 静态源码对应

- `ssl/extensions.cc` 的 `kExtensions[]`：ClientHello 扩展写入顺序
  `server_name, encrypted_client_hello, extended_master_secret, renegotiate, supported_groups, ec_point_formats, session_ticket, application_layer_protocol_negotiation, status_request, signature_algorithms, next_proto_neg, certificate_timestamp, channel_id, srtp, key_share, psk_key_exchange_modes, early_data, supported_versions, cookie, quic_transport_parameters, quic_transport_parameters_legacy, cert_compression, delegated_credential`
- `ssl/handshake_client.cc` 的 `ssl_write_client_cipher_list()`：
  - `ctx->grease_enabled` 控制 GREASE 伪套件；Dart 关闭 GREASE
  - TLS 1.3 套件按 `EVP_has_aes_hardware()` 决定 CHACHA20 相对 AES-GCM 的位置
  - TLS 1.2 套件按 `SSL_get_ciphers(ssl)` 默认偏好顺序输出
- `ssl/ssl_cipher.cc` 的 `ssl_create_cipher_list()`：默认 18 个套件顺序与真机抓包逐项一致

## 3. 真机 ground truth（tcpdump 抓包）

- 抓包文件：`ch.pcap`（原始 pcap 体积较大，未随仓库分发，可由 `tools/re/run_capture.py` 重新采集）（原版 `com.copymanga.app` v3.1.1/85，MuMu x86_64 真机）
- 提取结果：`docs/research/clienthello_original.json`、`docs/research/clienthello_parsed.json`
- 目标 SNI：`api.copy202602.com`（以及同源 Flutter 栈 `marketing.aiacgn.com`）

| 指纹 | 值 |
|---|---|
| JA3 | `6c28233ab3c693141413b35001c4f38d` |
| JA4 | `3731cbfe74ca` |
| JA4 raw | `t13d181000_000a,002f,0035,009c,009d,1301,1302,1303,c009,c00a,c013,c014,c02b,c02c,c02f,c030,cca8,cca9_000a,000b,000d,0017,0023,002b,002d,0033,ff01_0201,0401,0403,0501,0503,0601,0804,0805,0806` |

ClientHello 明细：
- `legacy_version=0x0303`，`supported_versions=[0x0304, 0x0303]`
- `ciphers`（18 个，无 GREASE）：`1303,1301,1302,cca9,cca8,c02b,c02f,c02c,c030,c009,c013,c00a,c014,009c,009d,002f,0035,000a`
- `extensions`（10 个，按序）：`0000,0017,ff01,000a,000b,0023,000d,0033,002d,002b`
- `supported_groups`：`001d x25519, 0017 secp256r1, 0018 secp384r1`
- `ec_point_formats`：`[0]`
- `signature_algorithms`：`0403,0804,0401,0503,0805,0501,0806,0601,0201`
- `key_share`：`001d x25519`
- `alpn`：**无**（Dart `dart:_http` 未设置 ALPN）
- `grease`：**无**（Dart 关闭 GREASE）

## 4. PASS 判据

还原后的 App 发出到 `api.copy202602.com`（或当前 CopyManga 节点）的 ClientHello 必须满足：
1. 扩展集与顺序逐项等于 `0000,0017,ff01,000a,000b,0023,000d,0033,002d,002b`（不含 ALPN、不含 GREASE）
2. `supported_groups`、`signature_algorithms`、`key_share`、`supported_versions` 逐项一致
3. 18 个密码套件集合与顺序一致；原版 Flutter 3.13.0 在 x86_64（有 AES-NI）真机上仍为 CHACHA20 居首，因此 `tools/re/boringssl/crypto/fipsmodule/cipher/e_aes.c` 中 `EVP_has_aes_hardware()` 固定返回 `0`（仅影响 ClientHello 顺序，AEAD 实现仍用硬件 AES）
4. JA3/JA4 与同 CPU 能力的原版 ClientHello 完全一致
5. 业务回归：登录、线上书架、漫画详情、章节图片、评论、轻小说正文全部通过

## 5. 端到端验收与三个隐蔽根因（2026-12-28）

### 5.1 ClientHello 逐字节对齐

`docs/research/clienthello_parsed.json`（原版）与 `docs/research/clienthello_buka_parsed.json`（还原）对 `api.copy202602.com` 的 257 字节 ClientHello 逐字段/逐扩展比对：除 32 字节 random、32 字节 session_id、32 字节 x25519 key_share 公钥外完全一致；JA3 `6c28233ab3c693141413b35001c4f38d`、JA4 `3731cbfe74ca`。

### 5.2 根因一：失效静态域名回退导致握手 RST

`docs/research/ch_rst.pcap` 逐流分析：14 条到 `api.copy202602.com` 的 ClientHello 全部握手成功，2 条 RST 流的目标 SNI 实为 `api.manga2026.xyz`（`104.21.92.209`），服务端收到 ClientHello 后 3~5ms 直接回纯 RST。设备内 `curl` 复现：

| 域名 | 结果 |
|---|---|
| `api.copy202602.com` | 200，0.87s |
| `api.manga2026.xyz` | `BoringSSL SSL_connect: Connection reset by peer`，0.01s |
| `mapi.mangacopy.com` | 超时 8s |
| `manga.aiacgn.com` | 超时 8s |

原版真机 ground truth 中只出现 `api.copy202602.com`。修复：`CopyProtocol.STATIC_DOMAINS` 收敛为单一入口，三个失效域名移入 `RETIRED_DOMAINS`；`CopyNodeManager.candidatesFor()` 只使用内置入口 + `network2` 动态节点；`CopyApiClient.request()` 对服务端业务错误直接抛出，不再换节点重放。

### 5.3 根因二：关闭 rawSocket 导致 OkHttp `exhausted all routes`

OkHttp 4.12 `RealConnection.isHealthy()` 会检查 `rawSocket.isClosed()`。`BukaSslSocketFactory.createSocket()` 在 `dup()` 出 TLS fd 后关闭了 OkHttp 的原始 TCP socket，导致每条新连接立即被判为不健康、连接池反复淘汰直至 `ExchangeFinder.findHealthyConnection` 抛 `IOException: exhausted all routes`。修复：保留 rawSocket 引用并由 `BukaSslSocket.close()` 统一关闭（`BukaSslSocket.kt`、`BukaSslSocketFactory.kt`）。

### 5.4 根因三：Coil 图片请求未走还原的 BoringSSL

`BukaApplication` 未实现 `coil.ImageLoaderFactory`，`AsyncImage` 使用 Coil 默认系统 Conscrypt 客户端，所有 `*.mangafunb.fun` 封面/章节图 TLS 指纹为 `51debd466eeb98e5124b6acd949929cc` 并伴随 9 次 RST。修复：`BukaApplication` 实现 `ImageLoaderFactory` 返回 Hilt 注入的 `ImageLoader`；`BukaSslSocketFactory.newOkHttpClientBuilder()` 成为 API、节点探测与 CDN 图片的唯一 OkHttp 构建入口。

### 5.5 最终验收

- `docs/research/ch_coil2.pcap`：App 发出的 10 条 ClientHello（4 条 API + 6 条 CDN）全部为 JA3 `6c28233ab3c693141413b35001c4f38d` / JA4 `3731cbfe74ca`，**0 条 RST**。
- 单测 11 项通过；首页、热门、轻小说、最近更新、书架、搜索、详情、阅读器原图全链路回归 **0 个 `BukaNet:E` / `AndroidRuntime:E`**。
