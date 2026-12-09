# CI/CD 与分支合并规则

本文档说明 Sable-Fly 的 GitHub Actions 流水线、分支模型、本地测试命令、依赖 jar 的来源，
以及 `main` 分支保护规则和后续调整方法。

> 适用分支：`mc26.1.2` / `mc26.2` / `mc26.3`（三个 Minecraft 移植版本，各自有独立的
> `gradle.properties`），以及只接受 PR 的 `main`。

---

## 1. 分支模型

| 分支 | 角色 | 规则 |
| --- | --- | --- |
| `main` | 长期主干 | 只能通过 PR 合并，禁止直接 push、强推、删除（见第 5 节） |
| `mc26.1.2` | Minecraft 26.1.2 移植/发布分支 | push 触发 CI |
| `mc26.2` | Minecraft 26.2 移植/发布分支 | push 触发 CI |
| `mc26.3` | Minecraft 26.3 移植/发布分支 | push 触发 CI |

- 每个分支的 Minecraft 版本以 `gradle.properties` 里的 `minecraft_version`（以及
  `mod_version`、`fabric_version`）为准，互不影响。
- CI 的 job 名会带上版本，例如 `test (26.1.2)`；artifact 名也会带上版本，例如
  `sable-fly-26.1.2-jar`。
- 打 `v*` 标签（例如 `v3.0.0-1.1`）会额外触发 `release` job，自动创建 GitHub Release
  并上传构建出的 jar。

## 2. 本地运行命令

前置：JDK 25（项目 `java.toolchain.languageVersion = 25`），Gradle wrapper 已配置
（9.8.0，腾讯镜像），无需本机安装 Gradle。

```bash
# 全部自动化测试：JUnit 单元测试 + 真实无头服务端上的游戏内 gametest
./gradlew text

# 只跑单元测试 / 只跑游戏内 gametest
./gradlew test
./gradlew runGameTest

# 只打包（产物：build/libs/sable-fly.<version>-fabric+mc<mc>.jar）
./gradlew jar

# CI 实际执行的组合：先跑全部测试，再打包
./gradlew text jar --console=plain --no-daemon

# 全量构建（build -> check -> test + runGameTest，因此 build 也会跑 gametest）
./gradlew build

# 只跑某个过滤条件下的 gametest（对应 build.gradle 里的 -Dgametest.filter）
./gradlew text -Dgametest.filter=physics_
```

说明：

- `text` 是本项目自定义任务（`build.gradle` 中 `tasks.register('text')`），
  等价于 `test` + `runGameTest`。
- **Loom 的 `runGameTest` 不依赖 `jar`**，所以 `text` 本身不产出可安装的模组 jar。
  需要产物时请用 `./gradlew text jar`（或 `./gradlew build`）。CI 用的就是
  `text jar`，一次 Gradle 调用里先测试后打包。
- 游戏内测试的报告写到 `build/test-results/gametest/TEST-gametest.xml`，运行目录是
  `build/run/gameTest`。

## 3. CI 做了什么

工作流文件：`.github/workflows/ci.yml`。

### 触发条件

- `push` 到 `mc26.1.2` / `mc26.2` / `mc26.3`；
- `push` 任意 `v*` 标签（供 `release` job 发版）；
- `pull_request` 指向 `main`；
- 手动 `workflow_dispatch`。

`concurrency` 按 `工作流名 + ref` 分组并 `cancel-in-progress: true`，同一分支连续 push 时
只保留最新一次运行。默认权限最小化为 `contents: read`，只有 `release` job 拿到
`contents: write`。

### job 结构

1. **`meta`**：稀疏检出 `gradle.properties`，解析出 `minecraft_version` 作为 job 名和
   artifact 名的后缀（分支名形如 `mc26.1.2` / `mc26.2` 时直接取 `26.1.2` / `26.2`，
   PR / tag / workflow_dispatch 回退到 `gradle.properties`）。不下载整个仓库。
2. **`test (x.y.z)`**：
   - `actions/checkout`；
   - 校验 / 补齐 `libs/*.jar`（见第 4 节）；
   - `actions/setup-java@v4`（temurin 25）；
   - `gradle/actions/setup-gradle@v4`（Gradle 依赖与 wrapper 缓存）；
   - `chmod +x gradlew`；
   - `./gradlew text jar --console=plain --no-daemon --stacktrace`，同时用
     `tee gradle-text.log` 保留完整日志；
   - 无论成功失败（`if: always()`）都上传 artifact：
     - `sable-fly-<mc>-jar`：`build/libs/*.jar`；
     - `sable-fly-<mc>-gametest`：`build/test-results/**` 与 `gradle-text.log`；
     - `sable-fly-<mc>-crash-logs`：`build/run/gameTest/crash-reports/**`、
       `build/run/gameTest/logs/**`（存在才上传）。
   - artifact 保留 14 天。测试失败时先看 `gradle-text.log` 和
     `TEST-gametest.xml`，如果服务端崩溃再看 crash-reports。
3. **`release`**：仅在 `push` `v*` 标签且 `test` 通过后运行；下载 `test` 的 jar
   artifact，用 `softprops/action-gh-release@v2` 创建 Release 并附上 jar，自动生成
   release notes。

> 首次把工作流合入分支后，需要在 GitHub 上实际跑一次才可信；workflow 文件只在
> 被推送到远端后生效。

## 4. 依赖 jar（`libs/*.jar`）的来源与更新

`build.gradle` 用 `files("libs/...jar")` 引用了一批无法从公共 Maven 仓库获取的预构建
依赖（Sable、Create Fly、ForgeConfigAPIPort）。这些 jar **不能用 Gradle 依赖坐标解析**，
CI 上必须有对应文件，否则配置阶段就会失败。

### 现状

- `.gitignore` 已包含 `libs/*.jar`；不过这些 jar 目前仍被提交在 `mc26.x` 分支里，
  所以 `actions/checkout` 之后通常已经存在，CI 的下载步骤会直接跳过（输出
  `present: libs/...`）。
- 为了在 jar 未被提交（或将来从 git 中移除、`main` 上不存在）时也能构建，CI 会从
  **公共 release** 兜底下载：

  ```
  https://github.com/0anmuxi0/sable-fly/releases/download/dev-deps-26x/<文件名>
  ```

  release 页面：<https://github.com/0anmuxi0/sable-fly/releases/tag/dev-deps-26x>
  （public release，CI 下载不需要 token；单个 asset 上限 2 GB）。

- 当前 release `dev-deps-26x`（标题 “Dev dependencies (26.x)”）中的资产：

  | 文件 | 大小（字节） |
  | --- | ---: |
  | `sable-fabric-26.2-3.0.0.jar` | 9,702,679 |
  | `sable-fabric-26.3-3.0.0.jar` | 10,350,604 |
  | `ForgeConfigAPIPort-v26.1.5-mc26.1.x-Fabric.jar` | 609,711 |
  | `ForgeConfigAPIPort-v26.2.1-mc26.2.x-Fabric.jar` | 609,550 |
  | `forgeconfigapiport-fabric-26.3.1.jar` | 609,574 |
  | `create-fly-26.1.2-6.0.9-4.jar` | 21,644,966 |
  | `create-fly-26.2-6.0.9-2.jar` | 21,272,478 |
  | `create-fly-26.3-6.0.9-2.jar` | 21,541,589 |

  注意：`sable-fabric-1.21.1-2.0.6-reference.jar` 只是本地参考，**故意没有上传**，
  构建不需要它。

### 更新 / 新增依赖 jar

1. 把新 jar 放到本地 `libs/`，并在对应分支的 `build.gradle` 中引用；
2. 上传（覆盖同名资产）到 release：

   ```bash
   gh release upload dev-deps-26x libs/<文件名>.jar --clobber -R 0anmuxi0/sable-fly
   ```

   一次性上传多个：

   ```bash
   gh release upload dev-deps-26x libs/a.jar libs/b.jar --clobber -R 0anmuxi0/sable-fly
   ```

3. 如果新增了**文件名**，必须同步修改 `.github/workflows/ci.yml` 中
   `Ensure local dependency jars` 步骤里的 `jars=( ... )` 列表，否则 CI 不会下载它，
   构建会以 “缺少构建所需的本地 jar” 报错；
4. 不要删除 `dev-deps-26x` 这个 tag/release；替换资产用 `--clobber`。
   如果确实要换 tag 名，需要同步更新 workflow 顶部的 `DEPS_RELEASE_TAG` 与本文档。

## 5. 分支保护与 required status checks

### 当前 `main` 的实际设置

通过 `gh api` 设置并回读确认（`repos/0anmuxi0/sable-fly/branches/main/protection`）：

| 项 | 值 | 说明 |
| --- | --- | --- |
| `required_pull_request_reviews.required_approving_review_count` | `0` | 仓库只有 owner 一人；要求 review 会让自己无法合并 |
| `required_pull_request_reviews.dismiss_stale_reviews` | `true` | 新 push 后旧的 review 失效 |
| `required_pull_request_reviews.require_last_push_approval` | `false` | 同上，单人仓库不启用 |
| `enforce_admins` | `true` | owner（admin）也必须走 PR，不能直接 push |
| `required_status_checks` | `null` | **暂时不要求**，原因见下 |
| `required_conversation_resolution` | `true` | 未解决的 review comment 阻止合并 |
| `allow_force_pushes` / `allow_deletions` | `false` / `false` | 禁止强推与删分支 |
| `required_linear_history` | `false` | 允许 PR 合并产生的历史 |

同时仓库合并选项：

- `allow_squash_merge = true`，`allow_merge_commit = false`，`allow_rebase_merge = false`
  （只允许 squash 合并）；
- `delete_branch_on_merge = true`（合并后自动删除 head 分支）。

### 为什么 required checks 先设为 null

CI 还没有在 `main` 上成功跑过（`main` 的 PR 需要先带着 workflow 跑一次）。如果现在就把
检查项写成必需，而该检查从未上报，PR 会永远停在 “Expected — Waiting for status to be
reported”，相当于把仓库锁死。所以在 CI 至少成功运行过一次之前保持 `required_status_checks: null`。

### 后续把 `test (26.1.2)` 加进 required checks

1. 先开一个指向 `main` 的 PR（例如从 `mc26.1.2`），让 CI 跑完；
2. 在 PR 的 **Checks** 区域确认检查名，形如 `test (26.1.2)`（由 `ci.yml` 的
   `meta` job 输出 + `name: test (${{ needs.meta.outputs.mc }})` 生成）；
3. 确认名字后执行（注意只加当前会真正上报的那个名字）：

   ```bash
   gh api -X PATCH \
     repos/0anmuxi0/sable-fly/branches/main/protection/required_status_checks \
     -H "Accept: application/vnd.github+json" \
     --input - <<'JSON'
   {
     "strict": true,
     "contexts": ["test (26.1.2)"]
   }
   JSON
   ```

   `strict: true` 表示分支必须与 `main` 同步（up-to-date）才能合并，可按需改为 `false`。

4. **不要一次把三个 `test (26.x)` 都加进去**：一次 PR 只会跑出一个版本对应的检查，
   其余两个永远不会上报，PR 会一直 pending。`main` 跟随哪个版本就只加哪个；
   以后主线换版本时再替换名字。

5. 紧急情况下需要临时绕过硬性规则（例如必须直接 push 修复）：

   ```bash
   # 临时关闭 admin 强制（owner 可直接 push）
   gh api -X PATCH repos/0anmuxi0/sable-fly/branches/main/protection/enforce_admins \
     -F enabled=false
   # 处理完后务必恢复
   gh api -X PATCH repos/0anmuxi0/sable-fly/branches/main/protection/enforce_admins \
     -F enabled=true
   ```

### 如果经典分支保护 API 返回 403/422

本仓库是个人账号（用户）仓库。经典保护 API 的 `restrictions` / 组织级 bypass 列表在
用户仓库上可能返回 `422 Only organization repositories can have users and team restrictions`。
本次设置时已通过去掉 `bypass_pull_request_allowances` 字段解决。

若以后仍遇到 403/422，可改用 **Rulesets API**（用户仓库同样可用）：

```bash
gh api -X POST repos/0anmuxi0/sable-fly/rulesets --input - <<'JSON'
{
  "name": "main protection",
  "target": "branch",
  "enforcement": "active",
  "conditions": { "ref_name": { "include": ["refs/heads/main"], "exclude": [] } },
  "rules": [
    { "type": "deletion" },
    { "type": "non_fast_forward" },
    {
      "type": "pull_request",
      "parameters": {
        "required_approving_review_count": 0,
        "dismiss_stale_reviews_on_push": true,
        "require_code_owner_review": false,
        "require_last_push_approval": false,
        "required_review_thread_resolution": true
      }
    }
  ]
}
JSON
```

required checks 用 ruleset 的 `required_status_checks` 规则追加即可。

## 6. GitHub Actions 上跑游戏内测试的原理

- 构建脚本启用了 Fabric API 的 GameTest（`fabricApi.configureTests { enableGameTests = true }`），
  Loom 会注册一个名为 `gameTest` 的运行配置，对应 Gradle 任务 `runGameTest`
  （继承 `server` 配置，系统属性 `fabric-api.gametest`）。
- 该任务实际启动一个**真实的、无显示器的 Minecraft 专用服务端**（headless server），
  把 Sable-Fly 作为模组加载进真实游戏环境，由 Fabric API 的 gametest 框架逐个执行
  `@GameTest` 用例，跑完自动退出；服务端不需要 GPU/X11，所以能在 `ubuntu-latest` 上跑。
- `runGameTest` 的 report-file 被 `build.gradle` 指定为
  `build/test-results/gametest/TEST-gametest.xml`，运行目录为
  `build/run/gameTest`（日志 `logs/latest.log`，崩溃报告 `crash-reports/`）。
- 因为 Loom 让 `check` 依赖 `runGameTest`，所以 `./gradlew build`（含 `check`）会自动
  跑一遍游戏内测试；本项目又把 `test` + `runGameTest` 包成了 `text` 任务。
- CI 上常见失败定位顺序：`gradle-text.log` → `TEST-gametest.xml`（哪条用例失败/超时）
  → `build/run/gameTest/logs/latest.log` → `crash-reports`。
- 完整 gametest 较慢，`test` job 设了 `timeout-minutes: 90`，防止死锁时无限占用 runner。

---

## 7. 快速排查

| 现象 | 处理 |
| --- | --- |
| CI 报 “缺少构建所需的本地 jar” | 到 `dev-deps-26x` release 补资产，或检查 workflow 的 `jars=(...)` 列表 |
| 本地能构建、CI 不能 | 确认是否漏提交 `libs/` 里的 jar（本地存在不代表仓库/ release 有） |
| PR 一直等 required check | 检查名字是否与 job 实际上报名一致；见第 5 节第 4 点 |
| gametest 挂起 | 看 `build/run/gameTest/logs/latest.log`；必要时用 `-Dgametest.filter=` 缩小范围 |
| 发版没有 jar | 确认 tag 以 `v` 开头（`v*`），且 `test` job 成功产出 `build/libs/*.jar` |

## 7. 测试覆盖与维护

### 7.1 当前游戏内用例

`./gradlew text` 会拉起一个真实无头 Minecraft 服务端，加载 `sable` 并执行 Fabric Game Test API 注册的全部用例：

| 用例 | 结构模板 | 验证内容 |
| --- | --- | --- |
| serverBootsWithSable | 默认 | 子关卡容器、物理系统、ActiveSableCompanion 均已就位 |
| subLevelLifecycle | 默认 | 子关卡分配、方块写入、容器注册、空间查询、移除 |
| structureTemplateLoaded | brittlebreak | 测试结构模板可用（26.x 的 packed .snbt 格式） |
| commandsRegistered | 默认 | /sable 命令树注册完整 |
| testBrittleBreaking | brittlebreak | 世界方块 → 子关卡装配的往返一致性（上游 AssemblyTest） |
| testContinuousCollision | continuouscollision | 运动中的子关卡被墙体正确阻挡（上游 PhysicsTest） |
| testGravity | gravity | 子关卡速度跟随维度重力（上游 PhysicsTest，可选） |
| testSnag | snag | 子关卡撞击墙体后停住（上游 PhysicsTest，可选） |

testGravity / testSnag 与上游一样标记为 required = false：它们依赖物理求解的收敛，
偶发失败不代表回归，重跑即可；required = true 的用例一旦失败，CI 立即变红。

### 7.2 新增用例的步骤

1. 若需要新结构，从上游 reference/sable/common/src/main/resources/data/sable/structure/*.nbt
   转换：python tools/nbt2snbt.py（输出到 src/gametest/resources/data/sable-gametest/gametest/structure/）。
   注意 26.x 的 gametest 结构必须是 packed 格式（palette 为字符串数组、data 记录 pos+state），
   并且 DataVersion 要与当前分支一致（26.1.2 = 4790），否则模板会静默变成全空气。
2. 在 src/gametest/java/dev/ryanhcode/sable/gametest/ 下写用例，并在
   src/gametest/resources/fabric.mod.json 的 fabric-gametest 入口中登记测试类。
3. 本地执行 ./gradlew text 确认，再推送触发 CI。

### 7.3 规则

- main 只能通过 PR 合并：已开启分支保护（enforce_admins、禁止强推/删除、必须解决讨论），
  并关闭 merge commit / rebase merge，仅允许 squash merge，合并后自动删除分支。
- required_approving_review_count 为 0，保证单人仓库不会被自己的 PR 卡死；
  如需强制评审，把该值设为 1 即可。
- required status checks 暂未开启：避免在 main 首次 PR 跑通之前锁死合并。等第一个 PR 的
  test (x.y.z) 上报后，用 gh api -X PATCH .../branches/main/protection 只添加当前真正上报的那个
  check 名（一次只加一个，否则 PR 会因缺少其他版本的 check 被拦截）。
