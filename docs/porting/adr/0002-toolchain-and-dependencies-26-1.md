# ADR 0002：26.1 线的工具链与依赖坐标

- 状态：已采纳
- 日期：2026-11-23

## 背景

26.1 不是 1.21.1 的小版本，而是换了 Java 基线、NeoForge 版本线、映射方案和依赖坐标的一整代。逐项照抄 `1.21.1` 分支的构建配置会导致依赖解析失败。

已核实的上游事实（来源见文末）：

- AnvilCraft `dev/26.1/1.6`：`minecraft_version_range=[26.1,26.2)`、`neo_version_range=[26.1.2.114,)`、`java_version=25`。
- 26.1 线依赖坐标：`dev.dubhe:anvilcraft-neoforge-26.1.2`（至 `1.6.0+snapshot.2993`）、`dev.anvilcraft.resource:ageratum-neoforge-26.1.2`（至 `1.0.0`）、`dev.anvilcraft.lib:anvillib-neoforge-26.1`（`2.0.0`）。
- Ageratum 在 26.1 的后缀是 `-26.1.2`，与本仓库现用的 `-1.21.1` 命名规则不同。
- 26.1 上游已弃用 parchment 映射；`modDevGradle` 升到 `2.0.147`，lombok 插件升到 `9.2.0`。
- AnvilLib 26.1 要求 Java 25+，文档要求用 `exclusiveContent` 把 `dev.anvilcraft.lib` 锁定到单一仓库。

## 决策

1. `gradle.properties`：`java_version=25`、`minecraft_version=26.1.2`、`minecraft_version_range=[26.1,26.2)`、`neo_version_range=[26.1.2.114,)`；删除 `parchment_*` 三项。
2. `gradle/libs.versions.toml`：`minecraft=26.1.2`、`neoForge=26.1.2.114`、`modDevGradle=2.0.147`、`lombok=9.2.0`；`ageratum` 升到 `1.0.0`，Artifact 名改为 `ageratum-neoforge-26.1.2`。
3. 其余依赖（JEI、Curios、Jade、AE2、Storage Drawers、Sodium）取 26.1 线对应版本，取不到则先移除并加 TODO，不阻塞编译。
4. `build.gradle` 的 `java.toolchain.languageVersion` 由硬编码 `21` 改为读 `java_version` 属性，与上游一致，避免两处版本各自漂移。
5. `moddevgradle.gradle` 删除 parchment 块。若后续需要 AT 或接口注入，按上游方式新增，不提前搭空架子。

## 后果

- 本机需要 Java 25；已确认 `E:\Java\25` 存在，但 `JAVA_HOME` 当前指向 `E:\Java\21`，构建前必须切换或由 Gradle toolchain 自行解析。
- 26.1 的依赖版本大量处于 snapshot，坐标会随上游推进而变化；锁定具体 snapshot 号可复现，但会持续落后。
- 删除 parchment 后，反混淆名依赖 NeoForge 官方映射，阅读体验与 1.21.1 不同。

## 来源

- [Minecraft 新版本编号方案（minecraft.net）](https://www.minecraft.net/en-us/article/minecraft-new-version-numbering-system)
- [AnvilLib 文档 26.1](https://lib.anvilcraft.dev/26.1/getting-started.html)
- [AnvilCraft dev/26.1/1.6 的 gradle.properties 与 libs.versions.toml](https://github.com/Anvil-Dev/AnvilCraft/tree/dev/26.1/1.6)
