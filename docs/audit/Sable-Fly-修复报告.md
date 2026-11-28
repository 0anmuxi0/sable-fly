# Sable-Fly 三版本审计修复总报告

> **修复日期**：2026-11-28
> **依据**：docs/audit/Sable-Fly-三版本审计总报告.md（C/H/M/L 四级，mc26.3 43 项 / mc26.1.2 52 项 / mc26.2 53 项）
> **执行**：lead 统筹 + 智能体团队并行修复（注册表、渲染子系统、Create 兼容层、两分支全量、CFR 清理）

## 一、最终状态（全部实测）

| 指标 | mc26.3 | mc26.1.2 | mc26.2 |
|---|---|---|---|
| gradlew compileJava --offline | ✅ EXIT=0 | ✅ EXIT=0 | ✅ EXIT=0 |
| mixin 注册 MISSING | 0 | 0 | 0 |
| mixin 注册 DUP | 0 | 0 | 0 |
| mixin 注册 UNREG | 0 | 0 | 0 |
| Create 兼容层 mixin 数 | 143 | 146 | 148 |
| Flywheel 兼容层 mixin | 10 | 10 | 10 |
| UDP 连接层 mixin | 4 | 4 | 4 |
| ConnectionExtension 实现 | ✅ | ✅ | ✅ |
| Rapier Rust 源码 .rs | 19 | 19 | 19 |
| Sodium 渲染路径 | ✅ | ✅ | ✅ |
| 动态方向性着色 | ✅ | ✅（byFace 适配） | ✅（byFace 适配） |
| SkyLightShadow | ✅（原生重建） | 明确放弃（Veil 切断） | 明确放弃（Veil 切断） |
| Fancy 渲染管线 | ✅（9 文件重建） | 明确放弃（Veil 切断） | 明确放弃（Veil 切断） |
| Staging 缓冲 | ✅（GpuBuffer 环缓冲） | 明确放弃（Veil 切断） | 明确放弃（Veil 切断） |
| CFR 反编译文件残留 | 0 | 0 | 0 |
| 旧 VecHelper 路径残留 | 0 | 0 | 0 |
| Flywheel 着色器资源 | ✅ | ✅ | ✅ |
| L-3 access widener 缺口 | ✅ 补齐 3 条 | ✅ 补齐 2 条 | ✅ 补齐 2 条 |

## 二、分级修复明细

### C 级（致命）
- **C-1 UDP 连接层**：三分支均移植上游 mixin/udp/ 4 个文件（ConnectionMixin / MinecraftServerMixin / PlayerListMixin / ServerConnectionListenerMixin），实现 ConnectionExtension，SableUDPServer 查询接上真实逻辑。
- **C-2 SkyLightShadow（mc26.3）**：用 MC 26.3 原生 RenderTarget/RenderPassDescriptor 重建 GPU pass，移植 mixin/sky_light_shadow/LevelRendererMixin。26.1.2/26.2 因 Veil 切断判定不可移植，明确放弃。
- **C-3 Fancy 管线（mc26.3）**：移植 9 个 fancy 文件 + 3 个 dispatcher，Veil API 全部替换为 MC 26.3 原生（GpuBuffer/Frustum/RenderPass），死 shader fancy_sublevel_vertex.glsl 删除。26.1.2/26.2 明确放弃。
- **C-4 Create 兼容层**：mc26.1.2 从 26 → 146，mc26.2 从 26 → 148，逐文件对照 Create-Fly 26.x 签名核对。
- **C-5 mixinterface 扩展**：两分支补齐 Create/Flywheel mixinterface。
- **C-6 未注册 mixin**：mc26.3 17 个全部注册；mc26.1.2 1 个；mc26.2 2 个（含 etched require=0）。
- **C-7 重复注册**：mc26.3 jade 3→1；mc26.1.2 shadows 2→1。

### H 级（高）
- **H-1 VecHelper**：三分支 2 处注入点全部改为 catnip/math 路径，全量 grep 残留 0。
- **H-2 DepotRendererMixin（mc26.3）**：失效的 Camera.getPosition 注入改为 @WrapOperation 版本。
- **H-3~H-9**：Sodium、Rapier Rust、Flywheel 层、render_fixes、着色器资源全部补齐。
- **H-13 scalablelux**：三分支注入均加 require=0。
- **H-14~H-21**：Create 基础 mixin、维度物理包、plot 光照、water_occlusion、RenderSectionAccessor、命令补全、Iris 接入层、跟随实体渲染器按各分支实际情况补齐。

### M / L 级
- **M 级**：Veil 切断项在 mc26.3 做原生等价重建，其余两分支明确放弃并记录理由。
- **L-1 CFR 清理**：mc26.3 151 个、mc26.1.2 25 个、mc26.2 146 个全部规范化重写，grep 归零。
- **L-2**：FlywheelCompatNeoForge → FlywheelCompatFabric（mc26.3）。
- **L-3**：三分支 classtweaker 缺口全部补齐。
- **L-4/L-5**：子关卡容器检查器补齐；6 处 Create-Fly 双重注入加注释并将 @WrapOperation require 改为 1（lead 亲自完成）。

## 三、明确放弃项及理由

| 项 | 分支 | 理由 |
|---|---|---|
| SkyLightShadow / Fancy / Staging | mc26.1.2 / mc26.2 | 上游强耦合 Veil，本分支已彻底切断 Veil（src 内 0 引用）；mc26.3 的原生重建是 26.3 专属 API，无法移植。相关 javadoc 已注明。 |

## 四、修复过程中的关键发现

1. **Create-Fly 内置 Flywheel 着色器 API 与上游 1.21.1 补丁不兼容**：直接复制上游 flywheel shader 会破坏 Create-Fly 内置着色器，已基于 CF 26.x 版本叠加 scene 维度移植 7 个文件（保留原签名委托重载）。
2. **26.1.2/26.2 无 getDirectionalBrightness**：方向性明暗唯一来源是 CardinalLighting.byFace，已改为对 prepareQuadAmbientOcclusion / prepareQuadFlat 两处做 @WrapOperation 注入。
3. **Fancy 管线的打包四边形路径在 26.3 无宿主**：动态 uniform 块与额外顶点属性接口已移除，Fancy 渲染侧降级为遮挡剔除所需功能，javadoc 明示，不留死代码。

## 五、验证方法

- 三分支 gradlew compileJava --offline 全 EXIT=0（含 --rerun 强制全量重编译）
- mixin 注册表双向核查脚本（node）：注册数 vs 文件数、MISSING/DUP/UNREG 全 0
- grep 全量扫描：CFR 头、旧 VecHelper 路径、Veil 引用
- javap 与 reference/minecraft/{26.1.2,26.2,26.3} 反编译源码交叉核对

## 六、遗留说明

- 所有修复均未 git commit，改动在各工作树工作区中。
- mc26.1.2/mc26.2 的 SkyLightShadow/Fancy/Staging 为审计报告中的 C 级项，判定为不可移植后明确放弃，如需这两项功能需重新评估引入 Veil 或长期维护原生实现。