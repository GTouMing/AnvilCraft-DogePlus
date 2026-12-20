package dev.anvilcraft.gtouming.doge_plus.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.gtouming.doge_plus.block.GiantDogeAnvil;
import dev.anvilcraft.gtouming.doge_plus.client.renderer.GiantDogeAnvilRenderer;
import dev.anvilcraft.gtouming.doge_plus.init.ModBlocks;
import dev.dubhe.anvilcraft.block.state.GiantAnvilCube;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.FallingBlockRenderer;
import net.minecraft.client.renderer.entity.state.FallingBlockRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 巨型 Doge 砧下落实体（前置 {@code FallingGiantAnvilEntity}）沿用原版 {@link FallingBlockRenderer}
 * 渲染（见前置 {@code ModEntities.FALLING_GIANT_ANVIL} 的渲染器注册）。
 *
 * <p>{@code light} 组已从方块模型 {@code giant_doge_anvil} 中移除，方块形态由
 * {@link GiantDogeAnvilRenderer} 在世界阶段事件里绘制。坠落时方块模型由本渲染器绘制，
 * light 组会一并缺失，这里在方块模型绘制完成后、姿态弹栈前补绘一次。</p>
 *
 * <p>26.1 把实体渲染拆成 {@code extractRenderState} + {@code submit} 两阶段，
 * 原来的 {@code render(entity, yaw, partialTicks, poseStack, buffer, light)} 已不存在。
 * 这里改挂在 {@code submit}：方块模型由 {@code submitNodeCollector.submitMovingBlock} 提交，
 * 呼吸灯也走同一个收集器（{@code submitCustomGeometry}），保持相同的姿态与顺序。</p>
 */
@Mixin(FallingBlockRenderer.class)
public class FallingBlockRendererMixin {

    @Inject(
            method = "submit",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitMovingBlock(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/block/MovingBlockRenderState;I)V",
                    shift = At.Shift.AFTER
            )
    )
    private void doge_plus$renderGiantDogeAnvilLight(
            FallingBlockRenderState state, PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector, CameraRenderState camera, CallbackInfo ci
    ) {
        BlockState blockState = state.movingBlockRenderState.blockState;
        if (blockState == null || !blockState.is(ModBlocks.GIANT_DOGE_ANVIL.get())) return;
        if (blockState.getValue(GiantDogeAnvil.CUBE) != GiantAnvilCube.CENTER) return;
        GiantDogeAnvilRenderer.submitBreathingLight(poseStack, submitNodeCollector, 0.0F);
    }
}
