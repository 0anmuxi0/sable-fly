# 贡献与合并规则

本仓库是 Sable（子关卡物理库）的 Fabric 26.x 移植。目标行为与上游 [ryanhcode/sable](https://github.com/ryanhcode/sable) 保持一致。

## 分支模型

| 分支 | 用途 | 规则 |
| --- | --- | --- |
| `main` | 主干，记录移植差异与规则 | **只允许通过 PR 合并**，禁止直接 push / 强推 / 删除 |
| `mc26.1.2` / `mc26.2` / `mc26.3` / `mc26.4` | 各 Minecraft 版本的发布分支 | 每个版本独立，改动需先在对应分支验证 |
| `feat/*` / `fix/*` | 功能与修复分支 | 从对应 `mc26.x` 分支切出，完成后向该版本分支开 PR |

## 本地验证（必须）

任何提交前先跑**全部**自动化测试。`text` 会同时执行 项目提供的独立回归测试和真实无头服务端里的游戏内 gametest：

```bash
./gradlew text
```

- 只跑单元测试：`./gradlew test`
- 只跑游戏内测试：`./gradlew runGameTest`
- 跑单个测试分组：`./gradlew text -Dgametest.filter=physics_`
- 只构建产物：`./gradlew jar`

**要求：`text` 必须全绿。** 游戏内用例会真实加载模组与 mixin，能捕获那些“改了一行导致一堆功能失效”的回归。

## 新增游戏内用例

1. 结构模板用 `tools/nbt2snbt.py` 从上游 `.nbt` 转换，输出到
   `src/gametest/resources/data/sable-gametest/gametest/structure/`。
   注意 26.x 的 gametest 结构必须是 packed 格式（`palette` 为字符串数组、`data` 记录 `pos`+`state`），
   `DataVersion` 要与当前分支一致（26.1.2 = 4790），否则模板会静默变成全空气。
2. 用例写到 `src/gametest/java/dev/ryanhcode/sable/gametest/`，并在
   `src/gametest/resources/fabric.mod.json` 的 `fabric-gametest` 入口登记测试类。
3. 关键行为写成必测项，不能用可选标记掩盖回归。

## PR 流程

1. 从对应版本分支切功能分支：`git switch -c feat/xxx mc26.1.2`。
2. 本地跑通 `./gradlew text`。
3. 推送分支，开 PR（目标为对应 `mc26.x` 分支或 `main`）。
4. 在 PR 中记录本地测试结果，确认报告无失败后再合并。
5. 合并使用 **Squash merge**，合并后自动删除分支。

## 当前规则状态

- `main`：`enforce_admins` 已开启，禁止强推与删除，必须通过 PR 合并。
- 评审数设为 0：单人仓库不会被自己的 PR 卡死；如需强制评审改为 1。
- 本仓库使用[本地回归](docs/CI-CD.md)，不依赖 GitHub Actions。