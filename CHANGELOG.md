# Changelog

本文件格式遵循 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/)，
版本号遵循 [SemVer 2.0.0](https://semver.org/lang/zh-CN/)。

## [1.0.2] - 2026-12-21

适配 Minecraft 26.4.1 / NeoForge 26.4.1.3-beta / Java 25。

### Changed

- 移植到 Minecraft 26.4.1，更新 AnvilCraft 1.6.1、AnvilLib 2.0.1、JEI 32.5、Curios 18.0.0 等依赖
- 开发环境暂时移除 Storage Drawers（暂无 26.4.1 版本）

### Fixed

- 逻辑载体 / 物流载体的物品模型退化为只剩中心立方
- 磁力溜槽发射器 / 投掷器朝上或朝下放置时，选中框仍显示朝北轮廓
- 26.4.1 数据包加载：配方解锁进度字段与 active_silencer 配方格式适配
- 启动 / 进入世界阶段的 mixin、配方注册表与 Iris 渲染兼容问题

## [1.0.1] - 2026-12-07

### Fixed

- 巨型 Doge 砧无法打开砧界面（前置 AnvilMenuMixin 的 `isValidBlock` 只放行 `#minecraft:anvil`，本方块不在其中；改由子菜单覆写放行）

## [1.0.0] - 2026-12-01

首个正式版。前置 [AnvilCraft](https://github.com/Anvil-Dev/AnvilCraft) 升到 **1.6.0**。

Minecraft 26.1.2 / NeoForge 26.1.2.129 / Java 25。

### Added

- 移动式消音器按附近播放次数排序，并提供刷新按钮

### Changed

- 前置依赖由 `1.6.0+snapshot.2993` 升到正式版 `1.6.0`
- AnvilLib 升到 `2.0.1+snapshot.709`（仅发布在 Cjsah 仓库，仓库配置同步放开）
- 方块物品的 `item.*` 中文翻译补充完整（此前只有 `block.*`，物品名显示为原始 key）

### Fixed

- 巨型 Doge 砧发光模型渲染成精灵图、颜色偏红
- 巨型 Doge 砧与溜槽的选中描边不贴合模型（改由 anvillib 按模型几何绘制）
- 逻辑载体 / 物流载体的信道物品、过滤物品不渲染或变换错误
- 过滤物品图标尺寸与四朝向旋转错误
- 溜槽变体看不见方位按钮
- 移动式消音器与主动式消音器的按钮文字、tooltip 不一致
- 两个消音器列表不幂等（已静音列表按操作先后堆积）

### Migration

- 存档格式未变更，可直接从 `0.1.x` 升级
- 需要前置 AnvilCraft **1.6.0 或更高**

## [0.1.8] - 2026-11

- 前置依赖为 `1.6.0+snapshot` 快照版本
