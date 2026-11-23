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
import dev.dubhe.anvilcraft.block.RedstoneWireBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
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

    private static final RenderType PART_RENDER_TYPE = Sheets.cutoutBlockSheet();

    /** 判定准星命中部件所用射线长度（与交互 / HUD 一致）。 */
    private static final double RAY_LENGTH = 6.0;

    public InlayCarrierRenderer(BlockEntityRendererProvider.Context context) {
    }

    /** 单帧渲染状态：每个面的部件 quad。 */
    public static class State extends BlockEntityRenderState {
        public final List<Part> parts = new ArrayList<>();

        public record Part(Direction face, int xRot, int yRot, int roll, QuadCollection quads) {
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
        Level level = blockEntity.getLevel();
        if (level == null) return;
        BlockPos pos = blockEntity.getBlockPos();
        BlockState blockState = blockEntity.getBlockState();
        BlockInlays inlays = BlockInlayManager.get(level, pos);
        boolean logistics = InlayCarrierBlock.kindOf(blockState.getBlock()) == CarrierKind.LOGISTICS;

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
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        for (State.Part part : state.parts) {
            poseStack.pushPose();
            poseStack.translate(0.5, 0.5, 0.5);
            applyRotation(poseStack, part.xRot(), part.yRot());
            if (part.roll() != 0) {
                poseStack.mulPose(Axis.ZP.rotationDegrees(part.roll()));
            }
            poseStack.translate(-0.5, -0.5, -0.5);
            QuadCollection quads = part.quads();
            int light = state.lightCoords;
            collector.submitCustomGeometry(poseStack, PART_RENDER_TYPE,
                    (pose, buffer) -> renderQuadCollection(pose, buffer, quads, light));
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
            float shade = quad.materialInfo().shade() ? directionShade(worldDir) : 1.0F;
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

    /** 26.1 的 BakedQuad 是结构化 record：顶点位置与 UV 分别走 position(i) / packedUV(i)。 */
    private static void emitQuad(
            PoseStack.Pose pose,
            VertexConsumer consumer,
            BakedQuad quad,
            Vector3f normal,
            float shade,
            int packedLight) {
        int channel = Math.round(255 * shade);
        for (int vertex = 0; vertex < 4; vertex++) {
            Vector3f pos = new Vector3f(quad.position(vertex));
            long uv = quad.packedUV(vertex);
            float u = (uv >>> 32 & 0xFFFF) / 65535.0F;
            float v = (uv & 0xFFFF) / 65535.0F;
            consumer.addVertex(pose, pos.x(), pos.y(), pos.z())
                    .setColor(channel, channel, channel, 255)
                    .setUv(u, v)
                    .setUv1(0, 0)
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
        if (yRot != 0) poseStack.mulPose(Axis.YP.rotationDegrees(-yRot));
        if (xRot != 0) poseStack.mulPose(Axis.XP.rotationDegrees(-xRot));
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
