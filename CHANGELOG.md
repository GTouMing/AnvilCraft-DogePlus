# Changelog

本文件格式遵循 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/)，
版本号遵循 [SemVer 2.0.0](https://semver.org/lang/zh-CN/)。

## [1.0.1] - 2026-12-07

### Fixed

- 巨型 Doge 砧无法打开砧界面（前置 AnvilMenuMixin 的 `isValidBlock` 只放行 `#minecraft:anvil`，本方块不在其中；改由子菜单覆写放行）
- 巨型 Doge 砧下半部分没有选中框、无法点选（补齐 anvillib 的 `cube_selection.json`，避免空模型部件退化为无拾取）

## [1.0.0] - 2026-12-01

首个正式版。前置 [AnvilCraft](https://github.com/Anvil-Dev/AnvilCraft) 升到 **1.6.0**。

Minecraft 1.21.1 / NeoForge 21.1.152 / Java 21。

### Added

- 逻辑载体读取强充能方块
- 物流载体按物品个数搬运
- 移动式消音器按附近播放次数排序，并提供刷新按钮

### Changed

- 前置依赖由 `1.6.0+snapshot.2616` 升到正式版 `1.6.0`
- AnvilLib 升到 `2.0.1+snapshot.703`
- Ageratum 升到 `1.0.0`，JEI 升到 `19.70.0.469`

### Fixed

- 过滤物品或远程信道为空栈时存档崩溃（`Cannot encode empty ItemStack`）
- 永恒耐久、镶合台槽位与加工台自动化
- 两个消音器列表不幂等（已静音列表按操作先后堆积）

### Migration

- 存档格式未变更，可直接从 `0.1.x` 升级
- 需要前置 AnvilCraft **1.6.0 或更高**
- JEI 19.70+ 会以运行时依赖引入 `net.mezzdev.config`，仓库配置已放行

## [0.1.8] - 2026-11

- 前置依赖为 `1.6.0+snapshot` 快照版本
