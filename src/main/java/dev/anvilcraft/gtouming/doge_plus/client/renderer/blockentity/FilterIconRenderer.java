package dev.anvilcraft.gtouming.doge_plus.client.renderer.blockentity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.anvilcraft.gtouming.doge_plus.api.block.IMultiPartBlock;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/**
 * 把「配方过滤」物品画在方块水平侧面上。
 *
 * <p>26.1 起物品渲染改为两阶段：先用 {@link ItemModelResolver} 解析成 {@link ItemStackRenderState}，
 * 再由 {@link ItemStackRenderState#submit} 提交。图标使用 {@code GUI} 显示上下文。</p>
 */
public final class FilterIconRenderer {

    /** 过滤物品图标的缩放（相对一格）。 */
    private static final float FILTER_ITEM_SCALE = 0.3F;

    /** 大小归一化之后再缩 1/3。 */
    private static final float FILTER_ITEM_SHRINK = 1.0F / 3.0F;

    /** 贴面偏移：略高于方块表面，避免与方块模型 z-fighting。 */
    private static final float SURFACE_OFFSET = 0.502F;

    /** 图标在侧面上的竖直中心（13/16 格高，落在方块顶部侧沿上）。 */
    private static final float ICON_CENTER_Y = 13.0F / 16.0F;

    private FilterIconRenderer() {
    }

    /** 一个待提交的侧面图标。 */
    public record SideIcon(Direction face, ItemStackRenderState model, float scale) {
    }

    /**
     * 解析四个水平侧面的过滤物品图标；物品为空或没有世界时返回空表。
     */
    public static List<SideIcon> resolve(
            ItemModelResolver resolver, Level level, BlockPos pos, ItemStack filter) {
        List<SideIcon> icons = new ArrayList<>();
        if (filter.isEmpty() || level == null) return icons;
        // 多方块巨构（如加速环）的物品模型是整座结构，额外缩 1/3 才能放进过滤图标。
        float multiPartShrink = filter.getItem() instanceof BlockItem blockItem
                && blockItem.getBlock() instanceof IMultiPartBlock ? 1.0F / 3.0F : 1.0F;
        float scale = FILTER_ITEM_SCALE * FILTER_ITEM_SHRINK * multiPartShrink;
        for (Direction face : Direction.Plane.HORIZONTAL) {
            ItemStackRenderState model = new ItemStackRenderState();
            resolver.updateForTopItem(model, filter, ItemDisplayContext.GUI, level, null,
                    (int) pos.asLong() + face.ordinal());
            icons.add(new SideIcon(face, model, scale));
        }
        return icons;
    }

    /** 提交一个侧面图标：平移面中心并按面朝向旋转后绘制。 */
    public static void submit(SideIcon icon, PoseStack poseStack, SubmitNodeCollector collector, int light) {
        Direction face = icon.face();
        float nx = face.getStepX();
        float nz = face.getStepZ();
        poseStack.pushPose();
        poseStack.translate(0.5F + nx * SURFACE_OFFSET, ICON_CENTER_Y, 0.5F + nz * SURFACE_OFFSET);
        // 让图标平面朝外：East/South 用各自旋转，West/North 反方向。
        poseStack.mulPose(Axis.YP.rotationDegrees(switch (face) {
            case EAST -> 90.0F;
            case SOUTH -> 180.0F;
            case WEST -> 270.0F;
            default -> 0.0F;
        }));
        poseStack.scale(icon.scale(), icon.scale(), icon.scale());
        poseStack.translate(-0.5F, -0.5F, -0.5F);
        icon.model().submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, 0);
        poseStack.popPose();
    }
}
