package dev.anvilcraft.gtouming.doge_plus.client.selection;

import dev.anvilcraft.gtouming.doge_plus.AnvilCraftDogePlus;
import dev.anvilcraft.lib.v2.cube.client.CubeSelection;
import dev.anvilcraft.lib.v2.cube.client.SelectionPart;
import dev.anvilcraft.lib.v2.cube.client.model.ModelSelections;
import dev.dubhe.anvilcraft.block.multipart.IMultiPartBlockModelHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * 本模组方块的「选中描边」：直接按<b>模型几何</b>画轮廓，而不是碰撞箱（{@code getShape}）的轴对齐盒子，
 * 因此 45° 斜面也贴合模型。
 *
 * <p>26.1 起几何解码与描边绘制都由 anvillib 的 cube 模块统一提供：
 * {@link ModelSelections#bake} 把 {@code BlockState -> BlockStateModel} 解码成凸体，
 * {@code CubeSelection.install} 装上快照，渲染由 anvillib 自动注册的
 * {@code CubeHighlightEvents} 完成（见 {@code ExtractBlockOutlineRenderStateEvent}）。</p>
 *
 * <p>多方块（如巨型 Doge 砧）整套模型只挂在承载部件上，其余部件是空模型。这里按前置
 * {@code multipartOutline} 的约定，把承载格的模型<b>平移到每个部件状态</b>后存储——于是任意部件状态
 * 都能直接在自己的位置上画出整套轮廓。放置预览（{@link #outline}）也复用同一份数据。</p>
 *
 * <p>载体系列的方块状态是 multipart 拼出来的（状态数上千、几何由大量薄件拼合），按模型几何描边既庞大
 * 又杂乱，因此整族列进 {@link DogeSelectionDenylist}，落回原版碰撞箱轮廓。</p>
 */
@EventBusSubscriber(modid = AnvilCraftDogePlus.MOD_ID, value = Dist.CLIENT)
public final class DogeBlockSelection {
    private static Map<BlockState, List<SelectionPart>> selections = Map.of();

    private DogeBlockSelection() {
    }

    /** 该状态对应的整套轮廓（部件状态也已平移到自身位置）；没有几何时返回空表。 */
    public static List<SelectionPart> outline(BlockState state) {
        List<SelectionPart> parts = selections.get(state);
        return parts == null ? List.of() : parts;
    }

    /**
     * 模型烘焙前：为本模组方块烘一份几何快照，供<b>放置预览</b>（{@link #outline}）使用。
     *
     * <p>世界里的选中描边不依赖这里：anvillib 的 {@code CubeModelEvents}
     * （{@code @EventBusSubscriber(modid = anvillib_cube)}）自己监听
     * {@code ModifyBakingResult} / {@code BakingCompleted}，按
     * {@code assets/&lt;modid&gt;/anvillib/cube_selection.json} 里声明的
     * {@code namespaces} / {@code blocks} 规则烘焙并安装，绘制由 {@code CubeHighlightEvents} 完成。</p>
     *
     * <p>所以这里<b>不能</b>再调 {@code CubeSelection.install}：那是全量替换（直接把
     * {@code models} 字段赋成新快照），两边都调就会互相覆盖，谁后执行谁赢；而且
     * {@code BakingCompleted} 阶段 {@code ModelManager} 还没装配完，取到的模型是空的，
     * 选中框于是退回碰撞箱。</p>
     *
     * <p>必须挂 {@code ModifyBakingResult}：只有这里能拿到
     * {@code event.getBakingResult().blockStateModels()} 这份本阶段的权威模型表。</p>
     */
    public static void bake(ModelEvent.ModifyBakingResult event) {
        DogeSelectionDenylist.reload(Minecraft.getInstance().getResourceManager());

        // 让 anvillib 的描边框架收录本模组的命名空间（世界里的描边由它负责）。
        CubeSelection.enableNamespace(AnvilCraftDogePlus.MOD_ID);
        // 名单里的方块再显式排除一次，作为 cube_selection.json 之外的第二重保险：
        // 载体那上千个 multipart 状态按模型几何描边既庞大又杂乱，本来就该落回碰撞箱。
        for (Block block : BuiltInRegistries.BLOCK) {
            if (!AnvilCraftDogePlus.MOD_ID.equals(BuiltInRegistries.BLOCK.getKey(block).getNamespace())) continue;
            if (DogeSelectionDenylist.disablesOutline(block)) CubeSelection.exclude(block);
        }

        // 本阶段唯一可靠的数据源；ModelManager 要到 BakingCompleted 之后才装配完成。
        var modelSet = event.getBakingResult().blockStateModels();
        Map<BlockState, BlockStateModel> models = new IdentityHashMap<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (!AnvilCraftDogePlus.MOD_ID.equals(BuiltInRegistries.BLOCK.getKey(block).getNamespace())) continue;
            if (DogeSelectionDenylist.disablesOutline(block)) continue;
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                BlockState source = IMultiPartBlockModelHolder.modelHolderState(state);
                BlockStateModel model = modelSet.get(source);
                if (model != null) models.put(state, model);
            }
        }

        Predicate<Block> ours = block -> AnvilCraftDogePlus.MOD_ID.equals(
                BuiltInRegistries.BLOCK.getKey(block).getNamespace());
        ModelSelections.Snapshot snapshot = ModelSelections.bake(models, ours);

        // 放置预览走 multipartOutline，需要一份按状态查表的部件（几何已按部件位移摆好）。
        Map<BlockState, List<SelectionPart>> baked = new IdentityHashMap<>();
        snapshot.states().forEach((state, selection) -> {
            List<SelectionPart> parts = new java.util.ArrayList<>();
            selection.collect(net.minecraft.util.RandomSource.create(42L), parts);
            if (!parts.isEmpty()) baked.put(state, List.copyOf(parts));
        });
        selections = Map.copyOf(baked);
        AnvilCraftDogePlus.LOGGER.info("Prepared doge cube selection: {} states", baked.size());
    }
}
