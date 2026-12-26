# 本地构建和回归

本分支不提交 GitHub Actions 工作流。所有测试在本机运行；首次构建需要联网解析 Gradle、游戏和模组依赖，缓存完整后可加 `--offline`。

使用 JDK 25。Windows 下在本工作区运行：

```powershell
.\gradlew.bat --no-scan compileJava compileGametestJava processGametestResources jar
```

编译和打包不会运行游戏测试。`test` 没有测试源时会报告 `NO-SOURCE`，这不是测试通过。

## 本地完整测试

只有已同意 Minecraft EULA 时才能运行 `text`。该任务会启动本机无头 GameTest 服务器，并重建专用测试目录。不要将其指向日常存档。

```powershell
.\gradlew.bat --no-scan text
```

核查游戏测试报告 `build/test-results/gametest/TEST-gametest.xml` 和游戏日志，确认不是空套件。提交前必须执行全套测试，不能用过滤子集或只编译代替。保护分支仍须使用 PR。

## 兼容性验收

- 配置库 v6 将世界级覆盖目录从 `serverconfig` 改为 `syncedconfig`；旧世界若有自定义的 `sable-server.toml`，请备份后手动复制，避免覆盖现有新配置。
- 先在不安装可选模组的客户端和服务端启动，再分别加装对应游戏版本的模组。
- 在移动的子关卡中测试告示牌正反面、传送等待和大存档重开。
- Flashback：录制前已存在和录制中新增的子关卡都应可见；检查暂停、向前和向后跳转、跨维度、退出回放后重新进服。
- Create-Fly 26.3 仅作为编译 API，不能将它放进 26.4 游戏目录冒充适配版。
- 外置数据分卷隔离后使用新的槽位标识。迁移前备份存档；不要用旧版回写新存档。

## 物理回归范围

重力和越障均为必测项。重力按维度阻尼、模拟子步和求解器迭代次数计算，速度与位移容差均为 0.01。原版测试坐标随机到约 1500 万格，单精度物理在该距离无法表示半格。本地常规测试使用近原点随机位置；通过 `-Dsable.test.vanillaOrigin=true` 可单独复现原版远坐标精度问题，近原点测试通过不代表极远坐标问题已解决。
