package dev.anvilcraft.gtouming.doge_plus.mixin;

import dev.anvilcraft.gtouming.doge_plus.api.entity.ICaptured;
import dev.anvilcraft.gtouming.doge_plus.api.entity.ICapturedRenderState;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.mojang.blaze3d.vertex.PoseStack;

/**
 * 被 Doge 节点捕获的掉落物不按普通物品实体渲染：渲染已移交
 * {@code DogeNodeEntityRenderer}（节点渲染器统一按鱼缸式绘制），此处仅取消默认渲染。
 *
 * <p>26.1 把实体渲染拆成 {@code extractRenderState} + {@code submit} 两阶段，原来的
 * {@code render(entity, ...)} 及其通配 {@code render*} 都不存在了。{@code submit} 只拿得到
 * 渲染状态、拿不到实体，因此改为：在 {@code extractRenderState}（能取到实体）时把
 * “是否被捕获”记到渲染状态上，再在 {@code submit} 里据此跳过绘制。</p>
 */
@Mixin(ItemEntityRenderer.class)
public class ItemEntityRendererMixin {

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void doge_plus$markCaptured(
            ItemEntity entity, ItemEntityRenderState state, float partialTicks, CallbackInfo ci) {
        ((ICapturedRenderState) state).doge_plus$setCaptured(
                entity instanceof ICaptured captured && captured.doge_plus$isCaptured());
    }

    @Inject(method = "submit", at = @At("HEAD"), cancellable = true)
    private void doge_plus$cancelCapturedRender(
            ItemEntityRenderState state, PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector, CameraRenderState camera, CallbackInfo ci) {
        if (((ICapturedRenderState) state).doge_plus$isCaptured()) {
            ci.cancel();
        }
    }
}
