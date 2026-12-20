package dev.anvilcraft.gtouming.doge_plus.client.selection;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.gtouming.doge_plus.AnvilCraftDogePlus;
import dev.anvilcraft.gtouming.doge_plus.mixin.ModelBakeryAccessor;
import dev.anvilcraft.lib.v2.cube.client.CubeSelection;
import dev.anvilcraft.lib.v2.cube.client.OutlineRenderer;
import dev.anvilcraft.lib.v2.cube.client.SelectionPart;
import dev.anvilcraft.lib.v2.cube.geometry.ConvexShape;
import dev.anvilcraft.lib.v2.cube.geometry.PackedOutline;
import dev.anvilcraft.lib.v2.cube.geometry.SelectionGeometry;
import dev.dubhe.anvilcraft.block.multipart.AbstractMultiPartBlock;
import dev.dubhe.anvilcraft.block.multipart.IMultiPartBlockModelHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ResolvedModel;
import net.minecraft.client.resources.model.cuboid.UnbakedCuboidGeometry;
import net.minecraft.client.resources.model.geometry.UnbakedGeometry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.ExtractBlockOutlineRenderStateEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * 本模组方块的「选中描边」几何。
 *
 * <p><b>为什么不用 anvillib 的 {@code CubeSelection} 快照：</b>它的 {@code ModelCapture} 只接受
 * {@code SimpleModelWrapper} + {@code UnbakedCuboidGeometry} 的烘焙产物（见其 mixin 条件），
 * 而巨狗砧是多方块、载体是 multipart，整套模型挂在承载部件上，进不了那条记录，
 * 于是描边全部回退成 {@code getShape()} 的碰撞箱——这正是「选中框不贴合模型」的原因。</p>
 *
 * <p>这里自己走一遍未烘焙模型：{@code ModelBakery#getModel} 取 {@link ResolvedModel}，拿顶层
 * {@link UnbakedCuboidGeometry} 的元素，交给 anvillib 的 {@code CubeModelDecoder} 解成可任意旋转的
 * {@link ConvexShape}（45° 角柱 / 斜撑是真斜面）。多方块按「本部件 → 承载格」的位移把整套几何
 * 摆到本部件坐标，于是看向任意部件都能描出整套轮廓。</p>
 */
@EventBusSubscriber(modid = AnvilCraftDogePlus.MOD_ID, value = Dist.CLIENT)
public final class DogeBlockSelection {
    /** 按状态缓存整套轮廓部件（几何实例要复用以命中 {@code OutlineCache}）。 */
    private static final Map<BlockState, List<SelectionPart>> SELECTIONS = new IdentityHashMap<>();

    private DogeBlockSelection() {
    }

    @SubscribeEvent
    public static void reload(AddClientReloadListenersEvent event) {
        event.addListener(AnvilCraftDogePlus.of("doge_selection_denylist"), (ResourceManagerReloadListener)
                resources -> DogeSelectionDenylist.reload(resources));
    }

    /** 烘焙完成后解析本模组所有方块状态的轮廓。 */
    @SubscribeEvent
    public static void bake(ModelEvent.BakingCompleted event) {
        DogeSelectionDenylist.reload(Minecraft.getInstance().getResourceManager());
        Map<Identifier, ResolvedModel> models =
                ((ModelBakeryAccessor) event.getModelBakery()).getResolvedModels();
        Map<BlockState, List<SelectionPart>> baked = new IdentityHashMap<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (!AnvilCraftDogePlus.MOD_ID.equals(BuiltInRegistries.BLOCK.getKey(block).getNamespace())) continue;
            if (DogeSelectionDenylist.disablesOutline(block)) continue;
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                List<SelectionPart> parts = resolve(models, block, state);
                if (!parts.isEmpty()) baked.put(state, parts);
            }
        }
        SELECTIONS.clear();
        SELECTIONS.putAll(baked);
        AnvilCraftDogePlus.LOGGER.info("Prepared doge cube selection: {} states", baked.size());
    }

    private static List<SelectionPart> resolve(
            Map<Identifier, ResolvedModel> models, Block block, BlockState state) {
        // 整套模型只在承载部件：按承载状态取几何，再把结果平移回本部件。
        BlockState holder = IMultiPartBlockModelHolder.modelHolderState(state);
        ResolvedModel model = models.get(modelLocation(holder.getBlock()));
        if (model == null) return List.of();
        UnbakedGeometry geometry = model.getTopGeometry();
        if (!(geometry instanceof UnbakedCuboidGeometry cuboid) || cuboid.elements().isEmpty()) return List.of();

        List<ConvexShape> shapes;
        try {
            shapes = DogeModelGeometry.decode(cuboid.elements());
        } catch (IllegalArgumentException exception) {
            return List.of();
        }
        if (shapes.isEmpty()) return List.of();

        Matrix4f matrix = new Matrix4f().scale(1 / DogeModelGeometry.SCALE);
        // blockstate 的 y 旋转（如 doge_anvil 的 facing=north/east/south/west）。
        // 不施加它，所有朝向都会描成模型原始（朝北）那份几何。
        matrix = new Matrix4f(blockStateRotation(state)).mul(matrix);
        Vec3i offset = holderOffset(block, state, holder);
        if (!offset.equals(Vec3i.ZERO)) {
            matrix = new Matrix4f().translation(offset.getX(), offset.getY(), offset.getZ()).mul(matrix);
        }
        try {
            return List.of(new SelectionPart(new SelectionGeometry(shapes), matrix));
        } catch (IllegalArgumentException exception) {
            return List.of();
        }
    }

    /**
     * 从 blockstate 的 {@code facing} 属性取与 blockstate JSON 一致的旋转矩阵。
     *
     * <p>水平朝向由 blockstate 的 {@code "y": 90/180/270} 表达：绕方块中心顺时针转 90°，
     * 对应矩阵先平移到中心、绕 Y 转 -angle、再平移回来。</p>
     *
     * <p>磁力溜槽的六个朝向使用完整 {@code FACING}：朝下 / 朝上分别用 {@code "x": 90} /
     * {@code "x": 270} 旋转竖直模型；非磁力变体只有朝下且不再额外旋转，因此只在值的域为六向
     * {@link BlockStateProperties#FACING} 时施加 X 旋转。</p>
     */
    private static Matrix4f blockStateRotation(BlockState state) {
        Direction facing = null;
        boolean sixWayFacing = false;
        for (Property<?> property : state.getProperties()) {
            if (!property.getName().equals("facing")) continue;
            if (property.getValueClass() != Direction.class) continue;
            facing = (Direction) state.getValue(property);
            sixWayFacing = property == BlockStateProperties.FACING;
            break;
        }
        if (facing == null) return new Matrix4f();
        if (sixWayFacing && facing == Direction.DOWN) return xRotation(90.0F);
        if (sixWayFacing && facing == Direction.UP) return xRotation(270.0F);
        float degrees = switch (facing) {
            case SOUTH -> 180.0F;
            case WEST -> 270.0F;
            case EAST -> 90.0F;
            default -> 0.0F;
        };
        if (degrees == 0.0F) return new Matrix4f();
        return new Matrix4f()
                .translation(0.5F, 0.0F, 0.5F)
                .rotateY((float) Math.toRadians(-degrees))
                .translate(-0.5F, 0.0F, -0.5F);
    }

    private static Matrix4f xRotation(float degrees) {
        return new Matrix4f()
                .translation(0.0F, 0.5F, 0.5F)
                .rotateX((float) Math.toRadians(-degrees))
                .translate(0.0F, -0.5F, -0.5F);
    }

    private static Identifier modelLocation(Block block) {
        return BuiltInRegistries.BLOCK.getKey(block).withPrefix("block/");
    }

    /** 「本部件 → 承载格」的位移；非多方块或本身即承载格时为零。 */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Vec3i holderOffset(Block block, BlockState state, BlockState holder) {
        if (holder == state) return Vec3i.ZERO;
        if (!(block instanceof AbstractMultiPartBlock multipart)) return Vec3i.ZERO;
        return multipart.offsetFrom(state, (Enum) holder.getValue((Property) multipart.getPart()));
    }

    /** 放置预览用：该状态整套轮廓（与世界中一致）。 */
    public static List<SelectionPart> previewOutline(BlockState state) {
        List<SelectionPart> parts = SELECTIONS.get(state);
        return parts == null ? List.of() : parts;
    }

    @SubscribeEvent
    public static void highlight(ExtractBlockOutlineRenderStateEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gui.hud.isHidden()) return;

        BlockState state = event.getBlockState();
        Block block = state.getBlock();
        if (!AnvilCraftDogePlus.MOD_ID.equals(BuiltInRegistries.BLOCK.getKey(block).getNamespace())) return;
        List<SelectionPart> parts = SELECTIONS.get(state);
        if (parts == null || parts.isEmpty()) return;

        BlockPos pos = event.getBlockPos().immutable();
        float lineWidth = minecraft.gameRenderer.gameRenderState().windowRenderState.appropriateLineWidth;
        event.addCustomRenderer((renderState, collector, pose, levelState) -> {
            if (renderState.isTranslucent() != event.isInTranslucentPass()) return true;
            Vec3 camera = levelState.cameraRenderState.pos;
            pose.pushPose();
            pose.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
            for (int pass = renderState.highContrast() ? 0 : 1; pass < 2; pass++) {
                boolean secondary = pass == 0;
                int color = secondary ? 0xFF000000
                        : renderState.highContrast() ? 0xFF57FFE1 : 0x66000000;
                RenderType renderType;
                if (secondary) {
                    renderType = RenderTypes.lines();
                } else if (renderState.highContrast()) {
                    renderType = RenderTypes.linesDepthBias();
                } else if (minecraft.gameRenderer.useImprovedTransparency()) {
                    renderType = RenderTypes.linesTranslucentNoDepthWrite();
                } else {
                    renderType = RenderTypes.linesTranslucent();
                }
                collector.submitCustomGeometry(pose, renderType, (entry, consumer) -> {
                    PoseStack local = new PoseStack();
                    local.last().set(entry);
                    for (SelectionPart part : parts) {
                        local.pushPose();
                        part.apply(local);
                        PackedOutline outline = CubeSelection.outlines().get(part.geometry());
                        if (outline == null) outline = part.geometry().fallbackOutline();
                        OutlineRenderer.render(local, consumer, outline,
                                (color >> 16 & 255) / 255F,
                                (color >> 8 & 255) / 255F,
                                (color & 255) / 255F,
                                (color >>> 24) / 255F,
                                SelectionGeometry.MAX_OUTLINE_SEGMENTS,
                                secondary ? 7.0F : lineWidth);
                        local.popPose();
                    }
                });
            }
            pose.popPose();
            // 返回 true：抑制原版按 getShape() 画的碰撞箱轮廓，避免与模型描边叠加。
            return true;
        });
    }
}
