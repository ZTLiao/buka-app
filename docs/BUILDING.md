# 构建指南

## 环境要求

| 工具 | 版本 | 说明 |
| --- | --- | --- |
| JDK | 17 | Gradle 8.14 / AGP 8.9 要求 |
| Android SDK | Platform 35、Build-Tools 35+ | `compileSdk = 35`、`targetSdk = 35` |
| Android NDK | 25+ | 仅在**重新编译** `libbuka_tls.so` 时需要 |
| CMake / Ninja | 3.22+ | 同上（Android Studio SDK Manager 可装） |

Android Studio（Ladybug 或更新）直接 `File ▸ Open` 本项目根目录即可；首次同步会下载依赖。

## 常用命令

```bash
./gradlew assembleDebug          # 调试包：app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease        # 发布包：app/build/outputs/apk/release/app-release.apk
./gradlew testDebugUnitTest      # 单元测试（协议指纹 / 响应解析）
./gradlew lint                   # Android Lint
```

Windows 下把 `./gradlew` 换成 `gradlew.bat`。

离线构建（依赖已在本地缓存时）：

```bash
./gradlew assembleDebug --offline
```

`local.properties` 中写好 SDK 路径（该文件不入库）：

```properties
sdk.dir=C\:\\Users\\<you>\\AppData\\Local\\Android\\Sdk
```

## Release 签名

1. 生成 keystore（只需一次，**务必备份**，丢了就无法给已安装用户升级）：

   ```bash
   keytool -genkeypair -keystore keystore/buka-release.jks -alias buka \
           -keyalg RSA -keysize 4096 -validity 10950
   ```

2. 复制 `keystore.properties.example` 为 `keystore.properties` 并填好：

   ```properties
   storeFile=keystore/buka-release.jks
   storePassword=******
   keyAlias=buka
   keyPassword=******
   ```

   `keystore.properties` 与 `*.jks` 都在 `.gitignore` 中，**不要提交**。

3. 构建并校验签名：

   ```bash
   ./gradlew assembleRelease
   $ANDROID_HOME/build-tools/<ver>/apksigner verify --print-certs \
       app/build/outputs/apk/release/app-release.apk
   ```

没有 `keystore.properties` 时也能 `assembleRelease`，产物为未签名包（CI 用这种方式做编译检查）。

## 重新编译 `libbuka_tls.so`（一般不需要）

仓库已带三套 ABI 的预编译库：`app/src/main/jniLibs/<abi>/libbuka_tls.so`。
只有改了 `app/src/main/cpp/buka_tls_jni.cpp` 或需要换 BoringSSL 版本时才需要重编：

```bash
bash tools/re/build_all.sh            # 编译 arm64-v8a / armeabi-v7a / x86_64
ABI=arm64-v8a bash tools/re/build_all.sh   # 只编一个 ABI
```

脚本会：

1. 首次运行时从 GitHub 下载 BoringSSL 源码 `74646566e93de7551bfdfc5f49de7462f13d1d05`
   到 `tools/re/boringssl/`（约 130MB，已在 `.gitignore` 中）；
2. 用 `tools/re/fake_go.bat`（Windows）/ `fake_go.sh`（*nix）把 BoringSSL 的 Go 代码生成器
   替换为等价的 Python 实现（`gen_err_data.py`），因此**不需要 Go 工具链**；
3. 用 NDK 的 clang++ 交叉编译，静态链接 BoringSSL 后输出 `libbuka_tls.so`。

脚本需要的环境变量：

- `ANDROID_HOME`（或 `local.properties` 里的 `sdk.dir`）
- `ANDROID_NDK_HOME`（不设置时自动选 `$SDK/ndk/` 下最高版本）
- 可选：`CMAKE_EXECUTABLE`、`NINJA_EXECUTABLE`（默认取 SDK 内 cmake）

> 交叉编译仍需要 perl（BoringSSL 的 CMake 会生成 x86 perlasm）。Windows 下脚本会自动
> 使用 Git for Windows 自带的 perl。

## 发布流程（维护者）

1. 更新 `app/build.gradle.kts` 的 `versionCode`（递增）/ `versionName` 与 `CHANGELOG.md`；
2. 运行单元测试：`./gradlew testDebugUnitTest`；
3. `./gradlew clean assembleRelease`；
4. 验证签名与 `aapt2 dump badging` 的应用名 / 版本 / 图标：

   ```bash
   $ANDROID_HOME/build-tools/35.0.0/apksigner verify --print-certs \
       app/build/outputs/apk/release/app-release.apk
   $ANDROID_HOME/build-tools/35.0.0/aapt2 dump badging \
       app/build/outputs/apk/release/app-release.apk | head -5
   ```

5. 提交（建议提交信息 `release: vX.Y.Z`）、打 tag（`vX.Y.Z`）并推送：
   `git push origin main --tags`；
6. 在 GitHub Releases 新建对应 tag 的发布，上传 `app-release.apk`（保持文件名不变，
   Releases 页的下载链接与 README 一致），正文复制 `CHANGELOG.md` 对应小节。

### 当前版本记录

| 版本 | versionCode | 日期 | 说明 |
| --- | --- | --- | --- |
| v1.0.0 | 1 | 2026-12-28 | 首个公开版本 |
| v1.1.0 | 2 | 2026-12-29 | 搜索筛选/联想、评论互动、资料修改、云同步、书架分组、全局夜间模式 |
| v1.1.1 | 3 | 2026-12-30 | 修复轻小说搜索验证码、移除书架封面多余小红点 |
| v1.2.0 | 4 | 2026-12-30 | 轻小说搜索双源合并（拷贝漫画 + 哔哩轻小说）、拷贝轻小说阅读全链路 |

> Release APK 使用仓库根目录 `keystore.properties` 指定的签名；CI 中无 keystore，
> 只构建未签名包用于检查编译，不会自动发布 Release。

## 常见问题

**Q：构建时报 `SDK location not found`？**
A：检查 `local.properties` 的 `sdk.dir`（反斜杠要转义）或设置 `ANDROID_HOME`。

**Q：安装到手机上闪退？**
A：确认 `app/src/main/jniLibs/<abi>/libbuka_tls.so` 存在（`libbuka_tls.so` 缺失时
`BukaTlsNative` 会加载失败）。重新执行 `tools/re/build_all.sh` 即可。

**Q：Release 包和 Debug 包能互相覆盖安装吗？**
A：不能，签名不同。切换签名前需卸载旧版本（书架数据在登录后会从线上重新同步）。
