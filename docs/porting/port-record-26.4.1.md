# 26.4.1 移植记录

对应决策沿用 `docs/porting/adr/0001` ～ `0003`。本文记录 26.4.1 移植的改动、基线错误与待办，移植期间持续更新。

## 一、已完成

### 分支与工作区

- 新建分支 `26.4.1`，从 `26.1` 分叉，保留 26.1 的全部适配成果与提交历史。
- 工作区：`E:\Projects\AnvilCraft-DogePlus-26.4.1`（`git worktree`）。

### 构建层（已完成并实测）

`./gradlew dependencies --configuration compileClasspath --refresh-dependencies` 全部解析成功，无 `FAILED`：

```
dev.dubhe:anvilcraft-neoforge-26.4.1:1.6.1+build.3238
dev.anvilcraft.resource:ageratum-neoforge-26.4.1:1.0.1+build.177
dev.anvilcraft.lib:anvillib-neoforge-26.4:2.0.1+snapshot.747
mezz.jei:jei-26.4.1-neoforge:32.5.0.17
top.theillusivec4.curios:curios-neoforge:18.0.0-beta.2+26.4
maven.modrinth:jade:26.4.3+neoforge
org.appliedenergistics:appliedenergistics2:26.4.1-alpha
net.caffeinemc:sodium-neoforge:0.9.4+mc26.4
net.neoforged:neoforge:26.4.1.3-beta
```

改动文件：

- `gradle.properties`：`minecraft_version=26.4.1`、`minecraft_version_range=[26.4,26.5)`、`neo_version=26.4.1.3-beta`、`neo_version_range=[26.4.1.3-beta,)`、`loader_version_range=[13,)`。
- `gradle/libs.versions.toml`：依赖切到 26.4.1 线；AnvilCraft 1.6.1 快照、Ageratum `-26.4.1`、AnvilLib `-26.4`、JEI `-26.4.1`、Sodium 改走 CaffeineMC 仓库。
- `gradle/scripts/repositories.gradle`：Anvil 生态统一走 `https://server.cjsah.net:1002/maven/releases/`（Cjsah 与 Maven Central 共用 `exclusiveContent`），新增 CaffeineMC 仓库。
- `src/main/templates/META-INF/neoforge.mods.toml`：AnvilCraft 依赖范围升到 `[1.6.1,)`。
- `README.md` / `README_EN.md`：环境徽章与要求更新到 26.4.1。
- `.github/workflows/auto-release.yml`：自动发布触发分支加入 `26.4.1`。

### 临时移除

- **Storage Drawers**：Modrinth 暂无 26.4.1 版本，`dependencies.gradle` 已移除开发环境软兼容依赖并留 `TODO(port-26.4.1)`；代码中无直接引用。

## 二、当前编译状态

`./gradlew compileJava`：**0 个 error**（初始基线为 121 个 error / 46 个文件，已全部清零）。

`./gradlew build`：**BUILD SUCCESSFUL**。

本轮完成的主要适配：

- 方块 `codec()` / `simpleCodec` 机制移除：删除各处方块 `MapCodec` 定义与覆写。
- `PoseStack#mulPose(Quaternionf)` 移除：改用 `rotate` / `rotateDegrees`。
- `Mth.clamp` 移除：改用 `Math.clamp`。
- GUI 生命周期签名变化：`extractRenderState(GuiGraphicsExtractor)` / `extractBackground(GuiGraphicsExtractor)` 单参化，GUI 管线改用 `GuiPipeline.TEXTURED`。
- `AbstractContainerScreen` 槽位改由 `SlotWidget` 驱动：`AbstractChuteScreen` 改为覆写 `updateSlotWidgets` 并复用 `IFilterScreen` 默认槽位与提示提供器；`slotClicked` 改用 `SlotWidget`。
- 客户端输入与界面状态迁移：`GLFW` → `InputConstants`；`Minecraft.screen` / `setScreen` → `gui.screen()` / `gui.setScreen(...)`。
- 渲染层迁移：
  - `MultiBufferSource` 移除：`GiantDogeAnvilRenderer`、`GateChainPreviewRenderer` 改用 `SubmitCustomGeometryEvent` + `SubmitNodeCollector`。
  - `ExtractBlockOutlineRenderStateEvent` 自定义回调改为 `SubmitNodeCollector` 签名；高亮描边改为 26.4 的线型渲染类型。
  - 方块实体渲染器注册改走 Registrum `BlockEntityBuilder#renderer`；自定义模型类型改注册到 `NeoForgeClientRegistries.Keys.BLOCK_STATE_MODEL_TYPE`。
  - `Sheets.cutoutBlockSheet()` → `RenderTypes.cutoutMovingBlock()`；`ItemStackRenderState` 改用 `ItemQuads`。
  - `BlockPos#getCenter` / `getBottomCenter` → `Vec3.atCenterOf` / `Vec3.atBottomCenterOf`。
- 其它 API 迁移：
  - `DispenseItemBehavior` → `DispenseBehavior` + `DataComponents.DISPENSE_BEHAVIOR`。
  - Loot 条件改用 `MatchBlock` 与 `ContextIntProviders`。
  - `SavedDataType` 不再带 `ServerLevel` Factory：`PowerGridManager` 改为先读坐标、绑定维度后重建节点。
  - `CuriosRendererRegistry` → `ICurioRenderer.register`；`@Config` 类型 `SERVER` → `SYNCED`。
  - `EntityType` 静态常量迁移到 `EntityTypes`；`MobEffect` 瞬时效果方法改名为 `isInstantaneous` / `applyInstantaneousEffect`。
  - 数据生成器改用 `GatherDataEvent#addProvider` 工厂。
  - 一批导入路径迁移（`StatePropertiesPredicate`、`Criterion`、`InventoryChangeTrigger`、`ItemPredicate`、`RenderPipelines` 等）。

剩余警告主要是 26.4 中标记 `[removal]` 的弃用 API（JEI 旧 `RecipeType` / `IIngredientAcceptor#addItemStack`、`DeferredRegister#create(Registry, String)`），不影响构建。

## 三、运行期验证

已修复启动阶段问题：

- `IBlockExtensionMixin`：`getFlammability` / `getFireSpreadSpeed` 在 26.4 改名为 `getIgniteOdds` / `getBurnOdds`。
- `FallingBlockEntityMixin`：`FallingBlockEntity` 改用 `Level#setBlockAndUpdate(BlockPos, BlockState)`，注入目标同步调整。
- `FallingBlockRendererMixin`：`SubmitNodeCollector#submitMovingBlock` 增加 `outlineColor` 参数，注入描述符同步更新。
- `gradle/libs.versions.toml`：Sodium 依赖从内层 `sodium-neoforge-mod` 改为完整入口 `sodium-neoforge`，避免缺少 `PlatformHelper` 类导致客户端初始化崩溃。
- 配方解锁进度 JSON（`src/generated/client-resources/data/**/advancement/recipes/**`）：`minecraft:recipe_unlocked` 条件字段由 26.3 的 `recipe` 改为 26.4 的 `recipes`。
- `src/main/resources/data/anvilcraft/recipe/active_silencer.json`：`ingredients` 条目改为 26.4 的字符串写法（移除旧的 `{"item": ...}`）。
- `gradle/libs.versions.toml` / `dependencies.gradle`：新增 Iris 26.4.1 NeoForge 开发期 `runtimeOnly` 依赖，补齐 AnvilCraft `IrisState` 类校验所需的 Iris 类，避免进入世界后渲染事件触发 `NoClassDefFoundError: net/irisshaders/iris/pipeline/WorldRenderingPipeline`。
- `ClientEventHandler.representativeItemState`：恢复特殊载体物品图标的代表状态（四个水平面 `UNPOWERED`、上下 `NONE`、`hub=true`），配合已修复的 `CarrierWireGeometry` 朝向旋转，逻辑 / 物流载体图标不再退化为只剩中心立方。
- `DogeBlockSelection`：为六向 `FACING` 的磁力溜槽补充朝上 / 朝下时的 `x` 旋转（对应 blockstate 的 `x: 270` / `x: 90`），使选中框不再沿用朝北轮廓。

客户端启动验证：已越过 mixin、方块 / 物品注册、`Minecraft` 初始化与资源 / 模型加载阶段（日志出现 `Sound engine started` 与各纹理图集创建完成），数据包注册表加载成功（`Loaded 4125 advancements`），并已实际进入世界运行渲染，无新崩溃报告。

## 四、下一步

1. 继续运行期验证：方块 / 物品 / GUI 渲染、模型与描边、电网持久化、溜槽发射行为。
2. 按需清理 26.4 弃用 API 警告。
3. 待 Storage Drawers 发布 26.4 版本后恢复软兼容依赖并补回对应集成。
