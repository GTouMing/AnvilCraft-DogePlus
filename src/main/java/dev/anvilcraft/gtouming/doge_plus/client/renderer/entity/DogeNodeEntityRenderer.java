package dev.anvilcraft.gtouming.doge_plus.client.renderer.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.anvilcraft.gtouming.doge_plus.entity.DogeNodeEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;

/**
 * Doge 节点渲染器。
 *
 * <ul>
 *   <li>节点本体：渲染为一个 1×1×1 旋转小方块；</li>
 *   <li>捕获物品：参照前置鱼缸 {@code drawItemsInTank}——整体随机偏转、绕环排布、
 *       按 count 分层堆叠、每层随机微偏。</li>
 * </ul>
 *
 * <p>26.1 起物品渲染改为两阶段：{@link #extractRenderState} 里用 {@link ItemModelResolver}
 * 把物品解析成 {@link ItemStackRenderState}，{@link #submit} 里再提交几何。</p>
 */
public class DogeNodeEntityRenderer extends EntityRenderer<DogeNodeEntity, DogeNodeEntityRenderer.State> {

    /** 本体缩放：1×1×1 单位方块缩放到节点实际尺寸（1/16 格 = 1 像素）。 */
    private static final float SCALE = 1 / 16F;
    /** 本体自转速度（度/ tick）。 */
    private static final float ROTATION_SPEED = 3.0F;
    /** 捕获物环绕半径（鱼缸 drawItemsInTank 用 0.125）。 */
    private static final float ORBIT_RADIUS = 1 / 8F;

    private final ItemModelResolver itemModelResolver;

    public DogeNodeEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.itemModelResolver = context.getItemModelResolver();
    }

    /** 单帧渲染状态：本体旋转角与捕获物品的已解析模型。 */
    public static class State extends net.minecraft.client.renderer.entity.state.EntityRenderState {
        public float rotationDeg;
        public final List<ItemStackRenderState> items = new ArrayList<>();
        public int itemSeed;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(DogeNodeEntity entity, State state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.rotationDeg = (entity.tickCount + partialTick) * ROTATION_SPEED;
        state.items.clear();
        state.itemSeed = entity.getUUID().hashCode();

        Level level = entity.level();
        for (ItemEntity captured : entity.getRenderItems()) {
            if (captured.isRemoved() || captured.getItem().isEmpty()) continue;
            ItemStackRenderState renderState = new ItemStackRenderState();
            this.itemModelResolver.updateForTopItem(
                    renderState, captured.getItem(), ItemDisplayContext.GROUND, level, null, 0);
            state.items.add(renderState);
        }
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        // ===== 节点本体：1×1×1 旋转小方块 =====
        BlockStateModel model = net.minecraft.client.Minecraft.getInstance().getModelManager()
                .getBlockStateModelSet().get(net.minecraft.world.level.block.Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.WHITE).defaultBlockState());
        if (model != null) {
            List<net.minecraft.client.renderer.block.dispatch.BlockStateModelPart> parts = new ArrayList<>();
            model.collectParts(RandomSource.create(42L), parts);
            poseStack.pushPose();
            poseStack.rotateDegrees(Axis.YP, state.rotationDeg);
            poseStack.scale(SCALE, SCALE, SCALE);
            poseStack.translate(-0.5, 0, -0.5);
            int light = state.lightCoords;
            collector.submitCustomGeometry(poseStack, net.minecraft.client.renderer.rendertype.RenderTypes.cutoutMovingBlock(),
                    (pose, buffer) -> {
                        for (var part : parts) {
                            for (var cull : net.minecraft.core.Direction.values()) {
                                for (var quad : part.getQuads(cull)) emitQuad(pose, buffer, quad, light);
                            }
                            for (var quad : part.getQuads(null)) emitQuad(pose, buffer, quad, light);
                        }
                    });
            poseStack.popPose();
        }

        // ===== 捕获物品 =====
        drawCapturedItems(state, poseStack, collector);
    }

    /**
     * 26.1 的 BakedQuad 是结构化 record：位置与 UV 分别走 position(i) / packedUV(i)。
     *
     * <p>{@code packedUV} 是两个 float 的位模式，必须用 {@code UVPair} 解包；按 16 位定点数解会
     * 得到固定大值，表现为整片采样到图集同一处。overlay 取 {@code NO_OVERLAY}。</p>
     */
    private static void emitQuad(PoseStack.Pose pose, com.mojang.blaze3d.vertex.VertexConsumer consumer,
                                 net.minecraft.client.resources.model.geometry.BakedQuad quad, int light) {
        int overlay = net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY;
        for (int vertex = 0; vertex < 4; vertex++) {
            var pos = new org.joml.Vector3f(quad.position(vertex));
            long uv = quad.packedUV(vertex);
            consumer.addVertex(pose, pos.x(), pos.y(), pos.z())
                    .setColor(255, 255, 255, 255)
                    .setUv(net.minecraft.client.model.geom.builders.UVPair.unpackU(uv),
                            net.minecraft.client.model.geom.builders.UVPair.unpackV(uv))
                    .setUv1(overlay & 0xFFFF, overlay >>> 16 & 0xFFFF)
                    .setUv2(light & 0xFFFF, light >>> 16 & 0xFFFF)
                    .setNormal(0.0F, 1.0F, 0.0F);
        }
    }

    /**
     * 在节点中心绘制捕获物品（移植自鱼缸 {@code FishTankBlockEntityRenderer#drawItemsInTank}）：
     * 整体随机偏转一次；物品绕 Y 均匀环状排布（单物品置于中心）；每物品带正弦浮动；
     * 按堆叠数量分层（每 8 个一层），每层在 1/16 半径内随机微偏。
     */
    private void drawCapturedItems(State state, PoseStack pose, SubmitNodeCollector collector) {
        List<ItemStackRenderState> items = state.items;
        if (items.isEmpty()) return;
        RandomSource random = RandomSource.create(state.itemSeed);
        float randomOffsetDeg = random.nextIntBetweenInclusive(0, 50) - 25;

        pose.pushPose();
        pose.rotateDegrees(Axis.YP, randomOffsetDeg);

        int itemCount = items.size();
        float partAngleDeg = 360F / itemCount;
        float ringRadius = itemCount == 1 ? 0 : ORBIT_RADIUS;
        for (ItemStackRenderState item : items) {
            pose.pushPose();

            float angle = Mth.DEG_TO_RAD * (partAngleDeg * itemCount);
            double sin = Mth.sin(angle);
            double cos = Mth.cos(angle);
            pose.translate(ringRadius * cos, 0, -ringRadius * sin);
            pose.rotate(new Quaternionf()
                    .rotateY(Mth.DEG_TO_RAD * (partAngleDeg * itemCount + 35))
                    .rotateX(Mth.DEG_TO_RAD * 65));

            pose.pushPose();
            float radius = 1 / 16F;
            pose.translate(
                    (random.nextFloat() - 0.5F) * 2 * radius,
                    (random.nextFloat() - 0.5F) * 2 * radius,
                    (random.nextFloat() - 0.5F) * 2 * radius);
            item.submit(pose, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
            pose.popPose();

            pose.popPose();
            itemCount--;
        }
        pose.popPose();
    }
}
