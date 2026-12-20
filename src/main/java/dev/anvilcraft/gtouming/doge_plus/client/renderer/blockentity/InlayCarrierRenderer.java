package dev.anvilcraft.gtouming.doge_plus.client.renderer.blockentity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.anvilcraft.gtouming.doge_plus.AnvilCraftDogePlus;
import dev.anvilcraft.gtouming.doge_plus.block.InlayCarrierBlock;
import dev.anvilcraft.gtouming.doge_plus.block.entity.InlayCarrierBlockEntity;
import dev.anvilcraft.gtouming.doge_plus.data.BlockInlayManager;
import dev.anvilcraft.gtouming.doge_plus.data.BlockInlays;
import dev.anvilcraft.gtouming.doge_plus.data.CarrierKind;
import dev.anvilcraft.gtouming.doge_plus.data.FaceMode;
import dev.anvilcraft.gtouming.doge_plus.api.block.IMultiPartBlock;
import dev.dubhe.anvilcraft.block.RedstoneWireBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.standalone.SimpleUnbakedStandaloneModel;
import net.neoforged.neoforge.client.model.standalone.StandaloneModelKey;
import net.neoforged.neoforge.client.model.standalone.UnbakedStandaloneModel;
import org.jspecify.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 镶嵌载体连接件与搬运方向指示件渲染器。
 *
 * <p>通道、中心体与棱件由 blockstate 的 multipart 绘制；这里只画两类部件：</p>
 * <ul>
 *   <li><b>红石连接件</b>（只有逻辑 / 普通载体）：取决于邻居是否为红石粉 / 红石导线；</li>
 *   <li><b>物流搬运方向指示件</b>（存入 / 取出两个手写模型）。</li>
 * </ul>
 *
 * <p>26.1 起 BER 改为两阶段：{@link #extractRenderState} 收集每个面的几何，
 * {@link #submit} 逐面用 {@code submitCustomGeometry} 按世界方向做漫反射着色。</p>
 */
public class InlayCarrierRenderer
        implements BlockEntityRenderer<InlayCarrierBlockEntity, InlayCarrierRenderer.State> {

    private static final String CONNECTED = "carrier/logic/connected";
    private static final String CONNECTED_POWERED = "carrier/logic/connected_powered";
    private static final String CONNECTED_INPUT = "carrier/logic/connected_input";
    private static final String CONNECTED_INPUT_POWERED = "carrier/logic/connected_input_powered";
    private static final String LOGISTICS_INSERT = "carrier/logistics/connected_insert";
    private static final String LOGISTICS_EXTRACT = "carrier/logistics/connected_extract";

    private static final Map<String, StandaloneModelKey<BlockStateModel>> MODEL_KEYS = new LinkedHashMap<>();
    /** 供 {@code ModelEvent.RegisterStandalone} 注册。 */
    public static final List<Map.Entry<StandaloneModelKey<BlockStateModel>, UnbakedStandaloneModel<BlockStateModel>>> STANDALONE_MODELS =
            new ArrayList<>();

    static {
        for (String path : List.of(CONNECTED, CONNECTED_POWERED, CONNECTED_INPUT,
                CONNECTED_INPUT_POWERED, LOGISTICS_INSERT, LOGISTICS_EXTRACT)) {
            Identifier id = AnvilCraftDogePlus.of("block/" + path);
            StandaloneModelKey<BlockStateModel> key =
                    new StandaloneModelKey<>(() -> AnvilCraftDogePlus.MOD_ID + ":" + path);
            MODEL_KEYS.put(path, key);
            STANDALONE_MODELS.add(Map.entry(key, SimpleUnbakedStandaloneModel.blockStateModel(id)));
        }
    }

    /**
     * 方块部件的渲染类型：必须用区块 cutout 管线。
     *
     * <p>{@code Sheets.cutoutBlockSheet()} 是 {@code entityCutoutCull}——实体管线（带
     * {@code affectsCrumbling} / {@code AFFECTS_OUTLINE}），顶点色与光照语义都按实体算；
     * 而 1.21.1 这里用的是 {@code RenderType.cutout()}，即区块方块管线。26.1 对应的就是
     * {@code cutoutMovingBlock()}，否则箭头 / 连接件会出现着色与剔除异常。</p>
     */
    private static final RenderType PART_RENDER_TYPE = RenderTypes.cutoutMovingBlock();

    // ===== 凹槽（远程面珍珠负块）与物品图标的位姿 =====
    /** 凹槽中心（方块局部坐标）：最小珍珠块处，沿面法线略靠内。 */
    private static final float SOCKET_CENTER_X = 8 / 16.0F;
    private static final float SOCKET_CENTER_Y = 8 / 16.0F;
    private static final float SOCKET_CENTER_Z = 2.001F / 16.0F;
    /** 凹槽半边长（2/16 格，取自 wire_remote 里那层 2×2×2 的珍珠块）。 */
    private static final float SOCKET_EXTENT = 2 / 16.0F;
    /** 物品占凹槽的比例，留白以免贴边。 */
    private static final float SOCKET_ITEM_FIT = 0.9F;

    /** 过滤物品图标相对一格的大小；再缩 1/3 让它略小于物流量数字。 */
    private static final float FILTER_ITEM_SCALE = 0.3F;
    private static final float FILTER_ITEM_SHRINK = 1.0F / 3.0F;
    /** 沿图标法线压扁的比例：把 GUI 的三维图标压成平面。 */
    private static final float FILTER_ITEM_FLATTEN = 0.05F;
    /** 过滤物品沿面轴的偏移：比物流量数字更靠核心。 */
    private static final float FILTER_ALONG_OFFSET = 0.3F;
    /** 物流面横向偏移：躲开通道棱件与搬运箭头。 */
    private static final float LOGISTICS_FILTER_SIDE_OFFSET = 0.16F;

    /** 判定准星命中部件所用射线长度（与交互 / HUD 一致）。 */
    private static final double RAY_LENGTH = 6.0;

    public InlayCarrierRenderer(BlockEntityRendererProvider.Context context) {
    }

    /** 单帧渲染状态：每个面的部件 quad。 */
    public static class State extends BlockEntityRenderState {
        public final List<Part> parts = new ArrayList<>();
        /** 远程面的信道物品（摆进珍珠负块凹槽）。 */
        public final List<SocketItem> channelItems = new ArrayList<>();
        /** 物流「存入」面聚焦时的过滤物品。 */
        public final List<SocketItem> filterItems = new ArrayList<>();

        public record Part(Direction face, int xRot, int yRot, int roll, QuadCollection quads) {
        }

        /** 一个要塞进凹槽的物品：面朝向、已解析的渲染状态、目标缩放、显示变换后的包围盒中心。 */
        public record SocketItem(Direction face, ItemStackRenderState model, float scale, Vector3f center) {
        }
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(
            InlayCarrierBlockEntity blockEntity,
            State state,
            float partialTick,
            Vec3 cameraPosition,
            ModelFeatureRenderer.CrumblingOverlay breakProgress) {
        BlockEntityRenderState.extractBase(blockEntity, state, breakProgress);
        state.parts.clear();
        state.channelItems.clear();
        state.filterItems.clear();
        Level level = blockEntity.getLevel();
        if (level == null) return;
        BlockPos pos = blockEntity.getBlockPos();
        BlockState blockState = blockEntity.getBlockState();
        BlockInlays inlays = BlockInlayManager.get(level, pos);
        boolean logistics = InlayCarrierBlock.kindOf(blockState.getBlock()) == CarrierKind.LOGISTICS;
        ItemModelResolver resolver = Minecraft.getInstance().getItemModelResolver();

        // 远程面的信道物品：摆进方块模型在最小珍珠块处留出的凹槽。
        // 用 GROUND 上下文：方块物品在 GUI 下带 30°/225° 倾斜，放进凹槽会歪；
        // GROUND 只有「站在地上」的旋转与缩放，与 1.21.1 对立体物品的处理一致。
        for (Direction face : Direction.values()) {
            if (!inlays.getFace(face).isRemote()) continue;
            addSocketItem(state.channelItems, resolver, level, pos, face,
                    inlays.getChannel(face).item(), SOCKET_ITEM_FIT, ItemDisplayContext.GROUND, true);
        }

        for (Direction face : Direction.values()) {
            if (logistics) {
                FaceMode mode = inlays.getFace(face);
                if (mode == FaceMode.NONE || mode.isRemote()) continue;
                if (!showsTransferArrow(level, pos, inlays, face, mode)) continue;
                QuadCollection quads = loadQuads(isInsertLike(mode) ? LOGISTICS_INSERT : LOGISTICS_EXTRACT);
                if (quads != null) {
                    state.parts.add(new State.Part(face, faceRotX(face), faceRotY(face), 0, quads));
                }
                continue;
            }
            if (!isInlaid(blockState, face)) continue;
            BlockState wire = level.getBlockState(pos.relative(face));
            if (!isRedstoneWiring(wire)) continue;
            boolean powered = blockState.getValue(InlayCarrierBlock.property(face)).isPowered();
            String model = inlays.getFace(face) == FaceMode.INPUT
                    ? (powered ? CONNECTED_INPUT_POWERED : CONNECTED_INPUT)
                    : (powered ? CONNECTED_POWERED : CONNECTED);
            int roll = wire.getBlock() instanceof RedstoneWireBlock
                    ? attachmentRoll(face, wire.getValue(RedstoneWireBlock.ATTACHMENT))
                    : (isWiringClimbing(wire, face.getOpposite()) ? 90 : 0);
            QuadCollection quads = loadQuads(model);
            if (quads != null) {
                state.parts.add(new State.Part(face, faceRotX(face), faceRotY(face), roll, quads));
            }
        }

        // 物流「存入」面在准星聚焦时才画过滤物品（与 1.21.1 一致）。
        Direction focused = focusedFace(pos, blockState);
        if (logistics && focused != null && isInlaid(blockState, focused)
                && isInsertLike(inlays.getFace(focused))) {
            addSocketItem(state.filterItems, resolver, level, pos, focused, inlays.getFilter(focused),
                    FILTER_ITEM_SCALE * FILTER_ITEM_SHRINK, ItemDisplayContext.GUI, false);
        }
    }

    /**
     * 解析物品并加入目标列表；空物品或解析失败时静默跳过。
     *
     * @param fitToSocket true 表示要塞进凹槽（按实测跨度归一化到凹槽大小）；
     *                    false 表示按 {@code scale} 固定比例缩放（过滤图标用）。
     */
    private static void addSocketItem(
            List<State.SocketItem> out, ItemModelResolver resolver, Level level, BlockPos pos,
            Direction face, ItemStack stack, float scale, ItemDisplayContext context, boolean fitToSocket) {
        if (stack.isEmpty()) return;
        ItemStackRenderState model = new ItemStackRenderState();
        resolver.updateForTopItem(model, stack, context, level, null,
                (int) pos.asLong() + face.ordinal());
        if (model.isEmpty()) return;
        if (fitToSocket) {
            float[] center = new float[3];
            float fit = socketFitScale(model, center);
            out.add(new State.SocketItem(face, model, fit,
                    new Vector3f(center[0], center[1], center[2])));
            return;
        }
        // 多方块巨构（如加速环）的物品模型是整座结构，额外缩 1/3 才能放进过滤图标。
        float multiPartShrink = stack.getItem() instanceof BlockItem blockItem
                && blockItem.getBlock() instanceof IMultiPartBlock ? 1.0F / 3.0F : 1.0F;
        out.add(new State.SocketItem(face, model, scale * multiPartShrink, new Vector3f()));
    }

    /**
     * 计算把物品放进凹槽所需的缩放，并把包围盒中心写进 {@code centerOut}。
     *
     * <p>物品模型的几何一般落在 0..1，但不同模型跨度不同，固定系数放进去会大小不一。
     * 这里量 {@link ItemStackRenderState#visitExtents} 给出的三轴跨度（含显示变换），取最大轴统一缩放到
     * 凹槽边长 {@code SOCKET_EXTENT * SOCKET_ITEM_FIT}。</p>
     *
     * <p>中心也要一并回传：{@code GROUND} 这类上下文自带位移（「站在地上」的抬升），
     * 不抵消的话物品会从凹槽里偏出去。</p>
     */
    private static float socketFitScale(ItemStackRenderState model, float[] centerOut) {
        float[] min = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
        float[] max = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        model.visitExtents(point -> {
            min[0] = Math.min(min[0], point.x());
            min[1] = Math.min(min[1], point.y());
            min[2] = Math.min(min[2], point.z());
            max[0] = Math.max(max[0], point.x());
            max[1] = Math.max(max[1], point.y());
            max[2] = Math.max(max[2], point.z());
        });
        if (centerOut != null) {
            centerOut[0] = (min[0] + max[0]) / 2.0F;
            centerOut[1] = (min[1] + max[1]) / 2.0F;
            centerOut[2] = (min[2] + max[2]) / 2.0F;
        }
        float span = Math.max(max[0] - min[0], Math.max(max[1] - min[1], max[2] - min[2]));
        return span > 1.0E-4F ? SOCKET_EXTENT * SOCKET_ITEM_FIT / span : 1.0F;
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        for (State.Part part : state.parts) {
            poseStack.pushPose();
            poseStack.translate(0.5, 0.5, 0.5);
            applyRotation(poseStack, part.xRot(), part.yRot());
            if (part.roll() != 0) {
                poseStack.rotateDegrees(Axis.ZP, part.roll());
            }
            poseStack.translate(-0.5, -0.5, -0.5);
            QuadCollection quads = part.quads();
            int light = state.lightCoords;
            collector.submitCustomGeometry(poseStack, PART_RENDER_TYPE,
                    (pose, buffer) -> renderQuadCollection(pose, buffer, quads, light));
            poseStack.popPose();
        }
        for (State.SocketItem item : state.channelItems) {
            submitChannelItem(item, poseStack, collector, state.lightCoords);
        }
        for (State.SocketItem item : state.filterItems) {
            submitFilterItem(item, poseStack, collector, state.lightCoords);
        }
    }

    /**
     * 信道物品：摆进方块模型在最小珍珠块处留出的凹槽。
     *
     * <p>与 1.21.1 一致——先按方块部件朝向摆到该面，再平移到凹槽中心；缩放按模型实测跨度归一化，
     * 并抵消显示变换自带的位移，最后交给 {@link ItemStackRenderState#submit}。上下文用
     * {@code GROUND}：方块物品在 {@code GUI} 下带 30°/225° 倾斜，放凹槽里会歪。</p>
     */
    private static void submitChannelItem(
            State.SocketItem item, PoseStack poseStack, SubmitNodeCollector collector, int light) {
        poseStack.pushPose();
        poseStack.translate(0.5F, 0.5F, 0.5F);
        applyRotation(poseStack, faceRotX(item.face()), faceRotY(item.face()));
        poseStack.translate(-0.5F, -0.5F, -0.5F);
        poseStack.translate(SOCKET_CENTER_X, SOCKET_CENTER_Y, SOCKET_CENTER_Z);
        poseStack.scale(item.scale(), item.scale(), item.scale());
        // 抵消显示变换自带的位移（GROUND 的「站在地上」抬升）：把包围盒中心挪到位姿原点。
        // 位移要放在缩放之后、且按缩放后的比例——submit 内部对顶点先作用，缩放会连位移一起放大。
        Vector3f center = item.center();
        poseStack.translate(-center.x(), -center.y(), -center.z());
        item.model().submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, 0);
        poseStack.popPose();
    }

    /**
     * 物流过滤物品：画在该面通道的<b>四周</b>——与设定值数字同一套 4 个侧向位姿，
     * 只是位置更靠核心（{@link #FILTER_ALONG_OFFSET}），且先于数字绘制，于是压在数字之下。
     *
     * <p>每个侧向面都贴一份并沿图标法线压扁成平面（{@code GUI} 显示变换的立体图标在这里
     * 必须压平，否则会立起来、凸出通道）；压扁只作用于局部 Z，因为侧向旋转后局部 +Z 即法线。</p>
     */
    private static void submitFilterItem(
            State.SocketItem item, PoseStack poseStack, SubmitNodeCollector collector, int light) {
        Direction face = item.face();
        Vector3f along = axis(face);
        for (Direction side : Direction.values()) {
            if (side.getAxis() == face.getAxis()) continue;
            Vector3f normal = axis(side);
            // (right, up, normal) 组成正交基；文本/图标的「上」沿通道朝外。
            Vector3f up = along;
            Vector3f right = new Vector3f(up).cross(normal);
            Quaternionf rotation = new Matrix3f(
                    right.x(), right.y(), right.z(),
                    up.x(), up.y(), up.z(),
                    normal.x(), normal.y(), normal.z()
            ).getNormalizedRotation(new Quaternionf());

            poseStack.pushPose();
            poseStack.translate(
                    0.5F + along.x() * FILTER_ALONG_OFFSET + normal.x() * LOGISTICS_FILTER_SIDE_OFFSET,
                    0.5F + along.y() * FILTER_ALONG_OFFSET + normal.y() * LOGISTICS_FILTER_SIDE_OFFSET,
                    0.5F + along.z() * FILTER_ALONG_OFFSET + normal.z() * LOGISTICS_FILTER_SIDE_OFFSET);
            poseStack.rotate(rotation);
            poseStack.scale(item.scale(), item.scale(), item.scale());
            poseStack.scale(1.0F, 1.0F, FILTER_ITEM_FLATTEN);
            item.model().submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, 0);
            poseStack.popPose();
        }
    }

    /** 从 ModelManager 取独立模型的烘焙 quad；未注册或未烘焙完成时返回 null。 */
    private static @Nullable QuadCollection loadQuads(String path) {
        StandaloneModelKey<BlockStateModel> key = MODEL_KEYS.get(path);
        if (key == null) return null;
        BlockStateModel model = Minecraft.getInstance().getModelManager().getStandaloneModel(key);
        if (model == null) return null;
        List<BlockStateModelPart> parts = new ArrayList<>();
        model.collectParts(RandomSource.create(), parts);
        QuadCollection.Builder builder = new QuadCollection.Builder();
        for (BlockStateModelPart part : parts) {
            for (Direction direction : Direction.values()) {
                for (BakedQuad quad : part.getQuads(direction)) {
                    builder.addCulledFace(direction, quad);
                }
            }
            for (BakedQuad quad : part.getQuads(null)) {
                builder.addUnculledFace(quad);
            }
        }
        return builder.build();
    }

    /** 逐面按世界方向做漫反射着色渲染 quad（等价于区块渲染器对静态方块的着色，无 AO）。 */
    private static void renderQuadCollection(
            PoseStack.Pose pose, VertexConsumer consumer, QuadCollection quads, int packedLight) {
        Level level = Minecraft.getInstance().level;
        for (Direction cull : Direction.values()) {
            renderQuads(pose, consumer, quads.getQuads(cull), packedLight, level);
        }
        renderQuads(pose, consumer, quads.getQuads(null), packedLight, level);
    }

    private static void renderQuads(
            PoseStack.Pose pose,
            VertexConsumer consumer,
            List<BakedQuad> quads,
            int packedLight,
            @Nullable Level level) {
        for (BakedQuad quad : quads) {
            Direction local = quad.direction();
            Vector3f n = new Vector3f(local.getStepX(), local.getStepY(), local.getStepZ());
            n.mul(pose.normal());
            Direction worldDir = Direction.getApproximateNearest(n.x(), n.y(), n.z());
            // 26.1 移除了 Level#getShade，按方向取与区块渲染一致的固定遮蔽系数。
            Direction shadeDir = quad.materialInfo().shadeDirectionOverride() != null
                    ? quad.materialInfo().shadeDirectionOverride()
                    : worldDir;
            float shade = directionShade(shadeDir);
            if (n.lengthSquared() > 1.0E-6F) n.normalize();
            emitQuad(pose, consumer, quad, n, shade, packedLight);
        }
    }

    /** 与区块渲染一致的六向漫反射系数（上亮下暗，侧面居中）。 */
    private static float directionShade(Direction direction) {
        return switch (direction) {
            case UP -> 1.0F;
            case DOWN -> 0.5F;
            default -> 0.8F;
        };
    }

    /**
     * 26.1 的 BakedQuad 是结构化 record：顶点位置与 UV 分别走 position(i) / packedUV(i)。
     *
     * <p>{@code packedUV} 是两个 float 的位模式（高 32 位 U、低 32 位 V），必须用
     * {@code UVPair} 解包；按 16 位定点数解会得到固定大值，表现为整片采样到图集同一处（红色精灵图）。
     * overlay 也必须取 {@code NO_OVERLAY}，(0,0) 落在受伤叠加图的红色区域。</p>
     */
    private static void emitQuad(
            PoseStack.Pose pose,
            VertexConsumer consumer,
            BakedQuad quad,
            Vector3f normal,
            float shade,
            int packedLight) {
        int channel = Math.round(255 * shade);
        int overlay = OverlayTexture.NO_OVERLAY;
        for (int vertex = 0; vertex < 4; vertex++) {
            Vector3f pos = new Vector3f(quad.position(vertex));
            long uv = quad.packedUV(vertex);
            consumer.addVertex(pose, pos.x(), pos.y(), pos.z())
                    .setColor(channel, channel, channel, 255)
                    .setUv(UVPair.unpackU(uv), UVPair.unpackV(uv))
                    .setUv1(overlay & 0xFFFF, overlay >>> 16 & 0xFFFF)
                    .setUv2(packedLight & 0xFFFF, packedLight >>> 16 & 0xFFFF)
                    .setNormal(normal.x(), normal.y(), normal.z());
        }
    }

    private static boolean isInlaid(BlockState state, Direction face) {
        return state.getValue(InlayCarrierBlock.property(face)).isInlaid();
    }

    /** 该面是否要画搬运方向指示件：传输链的首尾，以及「相对两面角色相同」这种接线异常处。 */
    private static boolean showsTransferArrow(
            Level level, BlockPos pos, BlockInlays inlays, Direction face, FaceMode mode) {
        FaceMode neighborMode = BlockInlayManager.get(level, pos.relative(face)).getFace(face.getOpposite());
        if (isInsertLike(mode)) {
            if (neighborMode != FaceMode.EXTRACT) return true;
        } else {
            if (!isInsertLike(neighborMode)) return true;
        }
        return inlays.getFace(face.getOpposite()) == mode;
    }

    /** 该面是否属于「存入」侧（普通存入与合成存入共用同一套箭头）。 */
    private static boolean isInsertLike(FaceMode mode) {
        return mode == FaceMode.INSERT || mode == FaceMode.CRAFT_INSERT;
    }

    /** 邻居是否为原版红石粉或铁砧工艺红石导线。 */
    private static boolean isRedstoneWiring(BlockState neighbor) {
        return neighbor.is(Blocks.REDSTONE_WIRE) || neighbor.getBlock() instanceof RedstoneWireBlock;
    }

    /** 邻居红石粉是否沿 {@code towardsUs} 面「爬升」（附着在该侧面上）。 */
    private static boolean isWiringClimbing(BlockState wireState, Direction towardsUs) {
        if (!isRedstoneWiring(wireState)) return false;
        for (var property : wireState.getProperties()) {
            if (!property.getName().equals(towardsUs.getSerializedName())) continue;
            if (property.getValueClass() != RedstoneSide.class) continue;
            @SuppressWarnings({"unchecked", "rawtypes"})
            var side = (RedstoneSide) wireState.getValue((Property) property);
            return side == RedstoneSide.UP;
        }
        return false;
    }

    /** 连接件绕本面法线的滚转角：把模型 +Y 转到导线附着面的反方向。 */
    private static int attachmentRoll(Direction face, Direction attachment) {
        if (attachment.getAxis() == face.getAxis()) return 0;
        Direction up = baseUp(face);
        Direction target = attachment.getOpposite();
        int cos = up.getStepX() * target.getStepX()
                + up.getStepY() * target.getStepY()
                + up.getStepZ() * target.getStepZ();
        if (cos == 1) return 0;
        if (cos == -1) return 180;
        int crossX = up.getStepY() * target.getStepZ() - up.getStepZ() * target.getStepY();
        int crossY = up.getStepZ() * target.getStepX() - up.getStepX() * target.getStepZ();
        int crossZ = up.getStepX() * target.getStepY() - up.getStepY() * target.getStepX();
        int sin = -(crossX * face.getStepX() + crossY * face.getStepY() + crossZ * face.getStepZ());
        return sin > 0 ? 90 : -90;
    }

    /** 基准姿态（面旋转后）下模型 +Y 指向的世界方向。 */
    private static Direction baseUp(Direction face) {
        return switch (face) {
            case UP -> Direction.SOUTH;
            case DOWN -> Direction.NORTH;
            default -> Direction.UP;
        };
    }

    /** 玩家准星指向本方块时命中的部件面；未指向本方块（或未命中）时返回 {@code null}。 */
    public static @Nullable Direction focusedFace(BlockPos pos, BlockState state) {
        Minecraft minecraft = Minecraft.getInstance();
        var player = minecraft.player;
        if (player == null) return null;
        if (!(minecraft.hitResult instanceof BlockHitResult hit)) return null;
        if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(pos)) return null;
        Vec3 from = player.getEyePosition(1.0F);
        Vec3 to = from.add(player.getViewVector(1.0F).scale(RAY_LENGTH));
        Direction picked = InlayCarrierBlock.pickFace(state, pos, from, to);
        return picked != null ? picked : hit.getDirection();
    }

    /** 与 blockstate multipart 相同的朝向旋转（rotateYXZ(-y, -x, 0)）。 */
    private static void applyRotation(PoseStack poseStack, int xRot, int yRot) {
        if (yRot != 0) poseStack.rotateDegrees(Axis.YP, -yRot);
        if (xRot != 0) poseStack.rotateDegrees(Axis.XP, -xRot);
    }

    /** 面朝向的单位向量。 */
    private static Vector3f axis(Direction face) {
        return new Vector3f(face.getStepX(), face.getStepY(), face.getStepZ());
    }

    private static int faceRotX(Direction face) {
        return switch (face) {
            case DOWN -> 90;
            case UP -> 270;
            default -> 0;
        };
    }

    private static int faceRotY(Direction face) {
        return switch (face) {
            case EAST -> 90;
            case SOUTH -> 180;
            case WEST -> 270;
            default -> 0;
        };
    }

    @Override
    public AABB getRenderBoundingBox(InlayCarrierBlockEntity blockEntity) {
        // 连接件伸出方块 3 像素，包围盒需要相应外扩，避免被视锥剔除。
        return new AABB(blockEntity.getBlockPos()).inflate(0.25);
    }
}
