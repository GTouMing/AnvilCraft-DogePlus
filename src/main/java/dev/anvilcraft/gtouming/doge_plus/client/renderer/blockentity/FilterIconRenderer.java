package dev.anvilcraft.gtouming.doge_plus.client.renderer.blockentity;

import com.mojang.blaze3d.vertex.PoseStack;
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
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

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

    /** 沿图标法线压扁的比例：把 GUI 的三维图标压成平面。 */
    private static final float FILTER_ITEM_FLATTEN = 0.05F;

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
     *
     * <p>尺寸按 1.21.1 的比例：{@code FILTER_ITEM_SCALE * FILTER_ITEM_SHRINK}，多方块巨构再缩 1/3。</p>
     *
     * <p><b>不再按 GUI 变换归一化</b>：26.1 的 {@link ItemStackRenderState#submit} 内部已施加
     * {@code ItemTransform}（GUI 上下文的旋转 / 缩放，方块物品还另有自己的变换），那正是 1.21.1 里
     * {@code handleCameraTransforms} 的等价物。1.21.1 除以 {@code guiScale} 是为了抵消它自己手动施加
     * 的变换，26.1 无需抵消；这里再归一化一次只会把方块物品缩得更小（实测 span≈1.078）。</p>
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
        // 让图标平面朝外：与 1.21.1 完全一致的基向量构造。
        // 用四元数而非绕 Y 欧拉角，因为东西面需要的是复合旋转，硬编码角度无法准确表达。
        Vector3f normal = new Vector3f(face.getStepX(), face.getStepY(), face.getStepZ());
        Vector3f up = new Vector3f(0.0F, 1.0F, 0.0F);
        Vector3f right = new Vector3f(up).cross(normal);
        poseStack.mulPose(new Matrix3f(
                right.x(), right.y(), right.z(),
                up.x(), up.y(), up.z(),
                normal.x(), normal.y(), normal.z()
        ).getNormalizedRotation(new Quaternionf()));
        poseStack.scale(icon.scale(), icon.scale(), icon.scale());
        // 沿图标法线压扁：GUI 的三维物品模型在这里必须压成平面，否则会立起来、凸出方块侧面。
        // 局部 +Z 在旋转后即面法线方向，故只压 Z 轴。
        poseStack.scale(1.0F, 1.0F, FILTER_ITEM_FLATTEN);
        // 注意：不再 translate(-0.5,-0.5,-0.5)。26.1 的 ItemTransform.apply 末尾已经做过这一步，
        // 1.21.1 的旧版没有才需要手动补，重复会导致图标偏离中心。
        icon.model().submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, 0);
        poseStack.popPose();
    }
}
