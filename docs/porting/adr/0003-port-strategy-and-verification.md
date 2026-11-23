# ADR 0003：26.1 代码移植的分层策略与验收口径

- 状态：已采纳
- 日期：2026-11-23

## 背景

本仓库规模：`src/main/java` 243 个文件、约 24,905 行；`src/main/resources` 185 个文件。其中 54 个文件、128 处 `import dev.dubhe.anvilcraft.*`，直接依赖 AnvilCraft 的内部实现而非公开 API。

关键耦合点：

- 继承链：`BetterAnvilBlock`、`GiantAnvilBlock`、`BaseChuteBlockEntity`、`BaseChuteMenu`、`AnvilMenu` 等上游基类。
- mixin 26 个（18 common + 8 client），另有 AE2 软兼容 2 个，`compatibilityLevel` 全部硬编码 `JAVA_21`，注入点以上游实现细节为准。

这说明"把代码搬过去"不能用 `git merge` 或整体 `cherry-pick` 完成：编译错误会集中在 AnvilCraft API 边界和 mixin 注入点上，而不是文件搬运本身。

## 决策

1. **分层推进**，顺序固定，前一层编译通过才进入下一层：
   1. 构建层：`gradle.properties`、`libs.versions.toml`、`build.gradle`、`gradle/scripts/*`、`neoforge.mods.toml`。
   2. 注册与数据层：`init/`、`data/`、`recipe/`（纯注册和 codec，最少依赖上游行为）。
   3. 边界层：继承上游基类的 block / blockentity / menu / screen。
   4. mixin 层：逐个重验注入点，`compatibilityLevel` 升到 `JAVA_25`。
   5. 客户端渲染层：`client/renderer`、`client/gui`。
   6. 资源层：`src/main/resources` 与 `src/generated/resources`。
2. **允许临时禁用换编译**：无法在 26.1 直接对应的 API，可以先移除该注册或功能并留 `TODO(port-26.1)`，不在本轮重构玩法。被禁用的项必须在移植记录里逐条列出，不允许静默消失。
3. **bug 修复双向，功能单向**：1.21.1 的修复可以 cherry-pick 到 26.1；26.1 的新功能不回灌 1.21.1（见 ADR 0001）。
4. **验收口径**：`./gradlew build` 通过。不要求 `runClient` 可进游戏，运行期行为回归另立任务。

## 后果

- "编译通过"不等于"功能可用"：可能出现编译成功但玩法缺失的状态，必须靠移植记录的待验证清单兜住。
- mixin 是最高风险区。26.1 对上游类结构的改动会让注入点静默失效或直接报错，`defaultRequire: 1` 会让失效显性化，但这也意味着任一 mixin 未适配就会中断构建。
- 26 个 mixin 的逐个重验是本次移植的主要成本，单纯按文件数量估计工作量会严重低估。

## 不做的事

- 不借移植之名重构内部结构（如把 mixin 改成事件、统一 chute 基类）。
- 不为"将来可能要"的兼容层提前铺路。
