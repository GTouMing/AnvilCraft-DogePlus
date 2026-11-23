package dev.anvilcraft.gtouming.doge_plus.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.anvilcraft.gtouming.doge_plus.item.MobileSilencer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.client.ICurioRenderer;

/**
 * 便携消音器佩戴在头上时的渲染。
 *
 * <p>26.1 起 Curios 的渲染入口改为接收 {@link SubmitNodeCollector}；物品本身由
 * {@link ItemModelResolver} 解析成 {@link ItemStackRenderState} 后提交。</p>
 */
public class CuriosRenderer implements ICurioRenderer {

    private final ItemModelResolver resolver = Minecraft.getInstance().getItemModelResolver();

    @Override
    public <S extends LivingEntityRenderState, M extends EntityModel<? super S>> void render(
            ItemStack stack,
            SlotContext slotContext,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            int light,
            S renderState,
            RenderLayerParent<S, M> renderLayerParent,
            EntityRendererProvider.Context context,
            float yRotation,
            float xRotation) {

        if (!(stack.getItem() instanceof MobileSilencer)) return;

        EntityModel<?> model = renderLayerParent.getModel();

        poseStack.pushPose();
        if (model instanceof HumanoidModel<?> humanoidModel) {
            humanoidModel.head.translateAndRotate(poseStack);
            poseStack.rotateAround(Axis.ZP.rotation((float) Math.PI), 0F, 0F, 0F);
            poseStack.translate(0, 4 / 16.0F, 0);
        } else {
            poseStack.translate(0, renderState.eyeHeight, 0);
            poseStack.mulPose(Axis.YN.rotationDegrees(yRotation));
            poseStack.mulPose(Axis.XN.rotationDegrees(xRotation));
        }
        poseStack.scale(0.6f, 0.6f, 0.6f);

        ItemStackRenderState itemState = new ItemStackRenderState();
        this.resolver.updateForTopItem(
                itemState, stack, ItemDisplayContext.HEAD, null, null, 0);
        itemState.submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, 0);

        poseStack.popPose();
    }
}
