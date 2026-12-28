# 参与贡献

感谢你愿意为 **剪切漫画** 出一份力！无论是问题反馈、文档补充还是代码提交都很欢迎。

## 反馈问题

- 先搜索 [Issues](https://github.com/ZTLiao/buka-app/issues) 看是否已有相同问题；
- 新开 Issue 时请使用模板，尽量写明：**设备 / 系统版本 / App 版本 / 复现步骤 / 截图或日志**；
- 崩溃日志可以用 `adb logcat -b crash -d` 抓取，或在 App 的 `files/crash_last.txt` 查看。

## 提交代码

1. Fork 仓库，从 `main` 拉出新分支：

   ```bash
   git checkout -b feat/your-feature
   ```

2. 遵守现有代码风格：Kotlin 官方风格、4 空格缩进、`Buka*` 命名的组件 / 颜色沿用 `ui/theme`；
3. 涉及数据层改动请同步写 Room 迁移（`BukaDatabase.MIGRATION_*`），不要直接破坏旧数据；
4. 本地自测：

   ```bash
   ./gradlew assembleDebug
   ./gradlew testDebugUnitTest
   ```

5. 提交信息建议使用 [Conventional Commits](https://www.conventionalcommits.org/zh-hans/)：
   `feat:` / `fix:` / `docs:` / `refactor:` / `chore:`；
6. 发起 Pull Request 时说明改动点与验证方式（真机截图最佳）。

## 方向约定

- 只做 **漫画 + 轻小说**，不新增社区 / 商城之类的模块；
- 视觉沿用 iBuka 原版配色与资源风格（`ui/theme/BukaTheme.kt`），新组件保持一致的圆角 / 间距；
- 品牌文案统一用「剪切漫画」；**登录 / 账号相关的地方保留「拷贝漫画」**（账号体系属于上游）；
- 稳定性优先：网络、解析、原生层调用都要有兜底，不允许未捕获异常直接闪退。

## 文档

- `README.md`：项目介绍与使用
- `docs/ARCHITECTURE.md`：架构与关键设计
- `docs/BUILDING.md`：构建、签名与原生库重编
- `docs/PROTOCOL.md`：协议与 TLS 指纹还原
- `CHANGELOG.md`：版本记录（发布前请补充）

## 行为准则

参与本项目即表示你同意保持友善、尊重彼此；对不同意见就事论事，不进行人身攻击。
