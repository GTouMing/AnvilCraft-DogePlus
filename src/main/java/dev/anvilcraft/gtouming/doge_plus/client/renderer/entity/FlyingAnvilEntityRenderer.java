package dev.anvilcraft.gtouming.doge_plus.client.renderer.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.gtouming.doge_plus.entity.FlyingAnvilEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import org.joml.Matrix4f;

/**
 * 将 {@link FlyingAnvilEntity} 渲染为铁砧方块。
 *
 * <p>26.1 起实体渲染改为两阶段：{@link #extractRenderState} 收集方块模型的几何，
 * {@link #submit} 只负责提交。</p>
 */
public class FlyingAnvilEntityRenderer extends EntityRenderer<FlyingAnvilEntity, FlyingAnvilEntityRenderer.State> {

    public FlyingAnvilEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    public static class State extends EntityRenderState {
        public final BlockModelRenderState block = new BlockModelRenderState();
        public @Nullable BlockState anvilState;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(FlyingAnvilEntity entity, State state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        BlockState anvil = entity.getAnvilBlockState();
        state.anvilState = anvil;
        state.block.clear();
        if (anvil != null && entity.level() instanceof BlockAndTintGetter getter) {
            BlockPos pos = BlockPos.containing(entity.position());
            Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(anvil).collectParts(
                    getter,
                    pos,
                    anvil,
                    RandomSource.create(),
                    state.block.setupModel(new Matrix4f(), false));
        }
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.anvilState == null || state.block.isEmpty()) return;
        poseStack.pushPose();
        poseStack.translate(-0.5, 0.0, -0.5);
        state.block.submitMultiLayer(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
        poseStack.popPose();
        super.submit(state, poseStack, collector, camera);
    }
}
