# 26.1 移植记录

对应决策见 `docs/porting/adr/0001` ～ `0003`。本文记录**已做的改动**与**仍被阻塞的部分**，移植期间持续更新。

## 一、已完成

### 分支

- `main` 已重命名为 `1.21.1`，本地完成，远端与默认分支未动。
- `26.1` 从 `1.21.1` 分叉，保留完整历史。

### 构建层（ADR 0002，已完成并实测）

`./gradlew dependencies --configuration compileClasspath --refresh-dependencies` 全部解析成功，无 `FAILED`：

```
dev.dubhe:anvilcraft-neoforge-26.1.2:1.6.0+snapshot.2993
dev.anvilcraft.resource:ageratum-neoforge-26.1.2:1.0.0
dev.anvilcraft.lib:anvillib-neoforge-26.1:2.0.0
mezz.jei:jei-26.1.2-neoforge:29.54.0.123
top.theillusivec4.curios:curios-neoforge:15.0.0+26.1.2
maven.modrinth:storagedrawers:K13GP4Gy（Storage Drawers 26.1.0.2）
org.appliedenergistics:appliedenergistics2:26.1.14-beta
maven.modrinth:sodium:mc26.1.2-0.9.2-neoforge
net.neoforged:neoforge:26.1.2.129
```

改动文件：

- `gradle.properties`：`java_version=25`、`minecraft_version=26.1.2`、`minecraft_version_range=[26.1,26.2)`、`neo_version=26.1.2.129`、`neo_version_range=[26.1.2.114,)`、`mod_version=0.2.0`；删除 `parchment_*`。
- `gradle/libs.versions.toml`：全部依赖升到 26.1 线；Ageratum artifact 改名 `-26.1.2`。
- `build.gradle`：`JavaLanguageVersion.of(21)` → `of(java_version as int)`。
- `gradle/scripts/moddevgradle.gradle`：删除 parchment 块。
- `gradle/scripts/repositories.gradle`：`dev.anvilcraft.lib` 从 Cjsah 独占改为锁定 Maven Central；Cjsah 只保留 `dev.dubhe` 与 `dev.anvilcraft.resource`。

> 原因：AnvilLib 26.1 的正式版 `2.0.0` 只发布到 Maven Central，Cjsah 上只有 `+snapshot` 后缀号。不改这一项，该依赖必然解析失败。

### 机械改名（已完成，60+ 文件）

| 旧 | 新 | 备注 |
|---|---|---|
| `net.minecraft.resources.ResourceLocation` | `net.minecraft.resources.Identifier` | 254 处 / 52 文件 |
| `DirectionProperty` | `EnumProperty<Direction>` | 类已移除；`BlockStateProperties.FACING` 本身就是该类型 |
| `net.minecraft.world.entity.MobSpawnType` | `net.minecraft.world.entity.EntitySpawnReason` | |
| `net.minecraft.world.item.armortrim.*` | `net.minecraft.world.item.equipment.trim.*` | 包迁移 |
| `net.minecraft.world.ItemInteractionResult` | `net.minecraft.world.InteractionResult` | 已并入 sealed interface |
| `net.minecraft.world.level.BlockAndTintGetter` | `net.minecraft.client.renderer.block.BlockAndTintGetter` | 包迁移 |
| `net.minecraft.world.inventory.ClickType` | `net.minecraft.world.inventory.ClickAction` | |
| `net.minecraft.client.renderer.LightTexture.FULL_BLOCK` | `net.minecraft.util.LightCoordsUtil.FULL_BRIGHT` | `LightTexture` 整体被 `LightCoordsUtil` 取代 |
| `net.minecraft.client.gui.GuiGraphics` | `net.minecraft.client.gui.GuiGraphicsExtractor` | 38 处 |
| `net.minecraft.client.renderer.RenderType` | `net.minecraft.client.renderer.rendertype.RenderType` | 包迁移 |
| `...block.model.BakedQuad` | `...resources.model.geometry.BakedQuad` | 包迁移 |
| `...block.model.ItemTransform(s)` | `...resources.model.cuboid.ItemTransform(s)` | 包迁移 |
| `net.neoforged.neoforge.client.model.data.*` | `net.neoforged.neoforge.model.data.*` | 包迁移 |
| `dev.dubhe.anvilcraft.item.FilterItem.filter(a,b)` | `FilterContent.filter(a,b,false)` | 类被 `FilterContent` 组件取代 |

### GUI 回调改名（已完成）

1.21.1 的 `render` 系列方法在 26.1 全部改为 `extract*`：

| 旧 | 新 |
|---|---|
| `Screen#render` | `extractRenderState` |
| `Screen#renderBackground` | `extractBackground` |
| `AbstractContainerScreen#renderBg` | `extractContents` |
| `AbstractContainerScreen#renderLabels` | `extractLabels` |
| `AbstractContainerScreen#renderSlot` | `extractSlot` |
| `AbstractContainerScreen#renderTooltip` | `extractTooltip` |
| `AbstractWidget#renderWidget` | `extractWidgetRenderState` |

已适配：`AbstractChuteScreen`、`MobileSilencerScreen`、`MobileSilencerButton`。

### AnvilCraft 26.1 包结构重组（已完成导入修正）

| 旧 | 新 |
|---|---|
| `block.ChuteBlock` | `block.logistics.chute.ChuteBlock` |
| `block.GiantAnvilBlock` | `block.workstation.GiantAnvilBlock` |
| `block.FishTankBlock` | `block.workstation.FishTankBlock` |
| `block.item.SimpleMultiPartBlockItem` | `item.block.SimpleMultiPartBlockItem` |
| `block.sliding.ISlidingRail` | `block.logistics.sliding.ISlidingRail` |
| `api.itemhandler.IItemHandlerHolder` | `api.itemhandler.IItemResourceHandlerHolder` |

### 模型系统重写（核心已完成）

已按 26.1 新模型系统重写的类：

- **`CarrierWireGeometry`**：从 `IUnbakedGeometry` + `IGeometryLoader` 改为
  `CustomUnbakedBlockStateModel` + `MapCodec`，`bake(ModelBaker)` 返回 `BlockStateModel`。
- **`FaceWireModel`**：从 `IDynamicBakedModel` 改为 `BlockStateModel`。port / 物流两个开关
  不再走 `ModelData` + `ModelProperty`，改为在
  `collectParts(level, pos, state, random, parts)` 内直接读世界数据；
  并以 `createGeometryKey(face, port, logistics)` 提供几何缓存键。
- **`BlockStateItemModel`**：从 `BakedModel` 改为 `ItemModel`。物品图标在构造时用
  `BlockAndTintGetter.EMPTY` 收集一次几何，`update(...)` 里写入
  `ItemStackRenderState.LayerRenderState`。
- **`ClientModelEvent`**：`RegisterGeometryLoaders` → `RegisterBlockStateModels`；
  `RegisterAdditional` → `RegisterStandalone` + `SimpleUnbakedStandaloneModel.blockStateModel(...)`。
- **资源 JSON**：30 个 `carrier/*/wire*.json` 的 `"loader"` 改为 `"type"`。

> 选择「`collectParts` 内直接读世界」而非缓存两套几何：行为最忠实，先拿到可编译且语义正确的
> 版本，性能优化留到运行期实测之后。

### 配方序列化（已完成）

`RecipeSerializer` 在 26.1 由接口变为 `record(MapCodec, StreamCodec)`。
`InlayRecipe` / `InlayCraftingRecipe` 内部的 `Serializer` 实现类已删除，改为
`serializer()` 工厂方法，注册处同步改为方法引用。

## 二、当前编译状态

`./gradlew compileJava` 剩余 **1234 个 error**（本轮：1448 → 1340 → 1244 → 1234）。

> 重要：javac 默认只报 200 个错误就截断，容易误判进度。`build.gradle` 已加
> `options.compilerArgs << "-Xmaxerrs" << "10000"`，现在能看到真实总量。

### 本轮新增完成的系统性迁移

| 旧 | 新 | 规模 |
|---|---|---|
| `level.isClientSide`（公有字段） | `level.isClientSide()`（方法） | 54 处 / 33 文件 |
| `level.getRecipeManager()` | `level.recipeAccess()` | 17 处 / 5 文件 |
| `@MethodsReturnNonnullByDefault` / `@ParametersAreNonnullByDefault` | 26.1 已删除该注解 | 25 个 `package-info.java` |
| `net.minecraft.client.renderer.block.model.multipart.*` | `...block.dispatch.multipart.*` | 包迁移 |
| `entity.vehicle.AbstractMinecartContainer` | `entity.vehicle.minecart.*` | 包迁移 |
| `entity.vehicle.ChestBoat` | `entity.vehicle.boat.*` | 包迁移 |
| `net.minecraft.world.item.UseAnim` | `ItemUseAnimation` | 改名 |
| `net.minecraft.world.item.Equipable` | `world.item.equipment.Equippable` | 包 + 改名 |
| `advancements.critereon.*` | `advancements.criterion.*` | 包迁移 |
| `InteractionResultHolder<T>` + `sidedSuccess/consume` | `InteractionResult` + `SUCCESS/SUCCESS_SERVER/CONSUME` | `sidedSuccess` 无同名替代，改为显式两端选择 |

### 剩余错误主体（按类型）

| 错误类型 | 数量 | 性质 |
|---|---|---|
| `cannot find symbol` | 746 | 多为下述断裂的连锁结果 |
| `method does not override ...` | 98 | 基类签名变化（`BlockEntityRenderer` 两参数等） |
| `CompoundTag.getList/getString/getCompound` 参数不符 | 40 + 32 + 30 | 26.1 全面 `Optional` 化 |
| `IItemHandler` ↔ `ResourceHandler<ItemResource>` 不兼容 | 22 + 8 + 4 | NeoForge 物品传输 API 换血 |
| `Optional<Reference<Item/Block>>` 不能转 `Item/Block` | 20 + 4 | 注册表查找改为返回 `Optional` |
| `ItemStack(Optional<Reference<Item>>)` 构造不存在 | 8 | 同上 |
| `Level.random` 变 protected | 10 | 需改 `getRandom()` |
| `ItemTransform.rotation/scale` 变 private | 12 | 需走 accessor |
| `saveAdditional` / `loadAdditional` 参数不符 | 8 | 26.1 改为 `ValueOutput` / `ValueInput` |

已确认 26.1 的对应便利方法：`CompoundTag.getListOrEmpty(name)`、
`getCompoundOrEmpty(name)`、`getStringOr(name, default)`、`getBooleanOr(name, default)`、
`getInt(...)` 返回 `Optional<Integer>`。

错误来源集中：

| 已移除的 26.1 类型 | 出现次数 |
|---|---|
| `BakedModel` | 54 |
| `ModelResourceLocation` | 26 |
| `ModelData`（旧签名用法） | 22 |
| `ItemOverrides` | 14 |
| `ChunkRenderTypeSet` | 10 |
| `ItemRenderer` | 8 |
| `IDynamicBakedModel` / `ModelProperty` | 各 4 |
| `IGeometryBakingContext` / `IUnbakedGeometry` / `IGeometryLoader` | 各 2～4 |
| `BlockModelShaper` / `MultiVariant` / `Variant` | 各 2 |

## 三、被阻塞：模型系统重写

这是本次移植唯一剩下的硬骨头，**不是改名能解决的**。26.1 把物品/方块模型系统整体换掉了：

| 1.21.1 | 26.1 |
|---|---|
| `BakedModel` | `BlockStateModel` + `BlockStateModelPart` |
| `IDynamicBakedModel` | `DynamicBlockStateModel` |
| `getQuads(state, side, random, ModelData, renderType)` | `collectParts(level, pos, state, random, List<BlockStateModelPart>)` |
| `getModelData(level, pos, state, data)` | `BlockStateModelExtension#createGeometryKey(level, pos, state, random)`（几何缓存键） |
| `ChunkRenderTypeSet` / `getRenderTypes` | `BakedQuad.MaterialFlags` + 逐 quad 的 `materialInfo()` |
| `ModelResourceLocation` | `StandaloneModelKey<BlockStateModel>` |
| `ItemRenderer#renderStatic` | `ItemStackRenderState#submit(pose, collector, light, overlay, outline)` |
| `BlockEntityRenderer<T>` | `BlockEntityRenderer<T, S>` + `extractRenderState` / `submit` 两阶段 |
| `GuiGraphics` | `GuiGraphicsExtractor` |

受影响文件（按错误数）：

- `client/renderer/model/FaceWireModel.java`（50）
- `client/renderer/model/BlockStateItemModel.java`（44）
- `client/renderer/blockentity/InlayCarrierRenderer.java`（36）
- `client/renderer/model/CarrierWireGeometry.java`（30）
- `client/selection/DogeBlockSelection.java`（10）
- `client/renderer/entity/DogeNodeEntityRenderer.java`（6）
- 其余零散：`InlayIconDecorator`、`FilterIconRenderer`、`GiantDogeAnvilRenderer`、`AbstractTableRenderer`、`FlyingAnvilEntityRenderer`、`CuriosRenderer`、`InlayRecipe`、`InlayCraftingRecipe`、`LogicGateStateData`

### 重写要点（已核实上游 API）

- `DynamicBlockStateModel.collectParts(BlockAndTintGetter, BlockPos, BlockState, RandomSource, List<BlockStateModelPart>)` 是动态模型的入口；世界数据不再走 `ModelProperty`，改由 `collectParts` 直接读 `level` + `pos`。
- `BlockStateModelExtension#createGeometryKey` 返回的键用于缓存几何，必须正确实现 `equals`/`hashCode`，否则要么复用错误要么永不命中。
- 物品模型不再是 `BakedModel.getRenderPasses`，改由 `ItemModel#update(ItemStackRenderState, ...)` 填充渲染状态，最终 `ItemStackRenderState#submit` 提交。
- `BlockEntityRenderer` 必须是两参数：`extractRenderState` 里算状态（旋转、光照、物品），`submit` 里只做提交。

## 四、待决定

1. `BlockStateItemModel` 原本靠替换 `ModelResourceLocation.inventory(...)` 实现「用方块模型当物品图标」。26.1 对应机制是 standalone model + `ItemModel`，需确认 `StandaloneModelKey` 能否直接满足，还是必须实现自定义 `ItemModel.Unbaked`。
2. `FaceWireModel` 的 port / logistics 两个布尔开关原来走 `ModelData`，26.1 需改为在 `collectParts` 内直接读 `level`/`pos`，或实现 `createGeometryKey` 并缓存两套几何。
3. `IItemResourceHandlerHolder.getItemHandler()` 现返回 `ResourceHandler<ItemResource>` 而非 `IItemHandler`，`AbstractProcessingTableBlockEntity` 等基于 `ItemStackHandler` 的实现需按新 API 改写。

## 五、未做

- 远端分支改名、默认分支切换、`auto-release.yml` 触发分支调整（ADR 0001 待办）。
- `src/main/resources` 与 `src/generated/resources` 的 26.1 适配。
- 26 个 mixin 的注入点重验。
- `./gradlew build` 尚未通过。
