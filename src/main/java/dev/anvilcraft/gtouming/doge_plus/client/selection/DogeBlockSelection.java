package dev.anvilcraft.gtouming.doge_plus.client.selection;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.anvilcraft.gtouming.doge_plus.AnvilCraftDogePlus;
import dev.anvilcraft.lib.v2.cube.client.CubeSelection;
import dev.anvilcraft.lib.v2.cube.client.OutlineRenderer;
import dev.anvilcraft.lib.v2.cube.client.SelectionPart;
import dev.anvilcraft.lib.v2.cube.geometry.ConvexShape;
import dev.anvilcraft.lib.v2.cube.geometry.OutlineCache;
import dev.anvilcraft.lib.v2.cube.geometry.PackedOutline;
import dev.anvilcraft.lib.v2.cube.geometry.SelectionGeometry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.ExtractBlockOutlineRenderStateEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * 本模组方块的「选中描边」：把 {@code getShape()} 返回的多盒形状交给 anvillib 的
 * {@link OutlineRenderer}，求出并集的真实棱线后绘制，因此内部交界棱会被消掉，外轮廓贴合模型。
 *
 * <p><b>为什么不走 anvillib 的 {@code CubeSelection} 快照：</b>那套几何来自
 * {@code ModelCapture}，而它只接受 {@code SimpleModelWrapper} +
 * {@code UnbakedCuboidGeometry} 的烘焙产物。本模组的溜槽是 multipart、巨型砧是前置的
 * 多方块模型、载体的通道还是自定义 blockstate 模型，绝大多数状态都进不了那条记录，
 * 实测装进 {@code CubeSelection} 的只有 1 个状态，描边自然全都不生效。</p>
 *
 * <p>形状本身仍由各方块的 {@code getShape} 负责（溜槽已按模型外轮廓补齐四向形状，
 * 巨型砧由前置 {@code AbstractMultiPartBlock} 汇总全部部件），所以这里只做「形状 → 轮廓」的绘制。</p>
 */
@EventBusSubscriber(modid = AnvilCraftDogePlus.MOD_ID, value = Dist.CLIENT)
public final class DogeBlockSelection {
    /** 过薄的盒子描出来只是一堆重合的线，直接丢掉（与门链预览的判据一致）。 */
    private static final double MIN_EDGE_PRODUCT = 1.0E-4;
    /** 几何按状态缓存：{@link OutlineCache} 以几何实例为键，每次现造就永远命中不了。 */
    private static final Map<BlockState, SelectionGeometry> GEOMETRY = new IdentityHashMap<>();

    private DogeBlockSelection() {
    }

    /** 资源重载时刷新禁用名单（文件名与 id 都可随资源包覆盖，故不在静态初始化里解析）。 */
    @SubscribeEvent
    public static void reload(AddClientReloadListenersEvent event) {
        event.addListener(AnvilCraftDogePlus.of("doge_selection_denylist"), (ResourceManagerReloadListener)
                resources -> DogeSelectionDenylist.reload(resources));
    }

    @SubscribeEvent
    public static void highlight(ExtractBlockOutlineRenderStateEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options.hideGui) return;

        BlockState state = event.getBlockState();
        Block block = state.getBlock();
        if (!AnvilCraftDogePlus.MOD_ID.equals(BuiltInRegistries.BLOCK.getKey(block).getNamespace())) return;
        if (DogeSelectionDenylist.disablesOutline(block)) return;

        BlockPos pos = event.getBlockPos().immutable();
        SelectionGeometry geometry = geometry(state, event);
        if (geometry == null) return;

        float lineWidth = minecraft.gameRenderer.getGameRenderState().windowRenderState.appropriateLineWidth;
        event.addCustomRenderer((renderState, buffer, pose, translucentPass, levelState) -> {
            if (renderState.isTranslucent() != translucentPass) return true;
            Vec3 camera = levelState.cameraRenderState.pos;
            pose.pushPose();
            pose.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
            PackedOutline outline = CubeSelection.outlines().get(geometry);
            if (outline == null) outline = geometry.fallbackOutline();
            for (int pass = renderState.highContrast() ? 0 : 1; pass < 2; pass++) {
                boolean secondary = pass == 0;
                VertexConsumer consumer = buffer.getBuffer(
                        secondary ? RenderTypes.secondaryBlockOutline() : RenderTypes.lines());
                int color = secondary ? 0xFF000000
                        : renderState.highContrast() ? 0xFF57FFE1 : 0x66000000;
                OutlineRenderer.render(pose, consumer, outline,
                        (color >> 16 & 255) / 255F,
                        (color >> 8 & 255) / 255F,
                        (color & 255) / 255F,
                        (color >>> 24) / 255F,
                        SelectionGeometry.MAX_OUTLINE_SEGMENTS,
                        secondary ? 7.0F : lineWidth);
                buffer.endLastBatch();
            }
            pose.popPose();
            return true;
        });
    }

    /**
     * 放置预览用：该状态整机形状的轮廓部件（几何已按方块坐标摆好）。
     *
     * <p>预览时方块还没放进世界，用空碰撞上下文取形状即可——形状本身只依赖方块状态。</p>
     */
    public static List<SelectionPart> previewOutline(BlockState state) {
        VoxelShape shape = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        if (shape.isEmpty()) return List.of();
        SelectionGeometry geometry = toGeometry(state, shape);
        return geometry == null ? List.of() : List.of(new SelectionPart(geometry));
    }

    /** 把该状态的实际形状拆成凸盒几何；空形状或盒子过多时返回 {@code null}（退回原版轮廓）。 */
    private static SelectionGeometry geometry(BlockState state, ExtractBlockOutlineRenderStateEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        CollisionContext context = minecraft.player == null
                ? CollisionContext.empty()
                : CollisionContext.of(minecraft.player);
        VoxelShape shape = state.getShape(event.getLevel(), event.getBlockPos(), context);
        return shape.isEmpty() ? null : toGeometry(state, shape);
    }

    private static SelectionGeometry toGeometry(BlockState state, VoxelShape shape) {
        SelectionGeometry cached = GEOMETRY.get(state);
        if (cached != null) return cached;

        List<ConvexShape> boxes = new ArrayList<>();
        for (AABB box : shape.toAabbs()) {
            if (box.getXsize() * box.getYsize() < MIN_EDGE_PRODUCT
                    || box.getYsize() * box.getZsize() < MIN_EDGE_PRODUCT
                    || box.getZsize() * box.getXsize() < MIN_EDGE_PRODUCT) {
                continue;
            }
            boxes.add(ConvexShape.box(box));
        }
        if (boxes.isEmpty() || boxes.size() > SelectionGeometry.MAX_SHAPES) return null;

        if (GEOMETRY.size() >= OutlineCache.MAX_ENTRIES) GEOMETRY.clear();
        SelectionGeometry geometry = new SelectionGeometry(boxes);
        GEOMETRY.put(state, geometry);
        return geometry;
    }
}
