package dev.anvilcraft.gtouming.doge_plus.client.renderer.blockentity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.anvilcraft.gtouming.doge_plus.block.entity.AbstractProcessingTableBlockEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/**
 * 镶嵌台 / 镶合台渲染器的共用部分：槽位物品与过滤图标的收集与提交。
 *
 * <p>26.1 起 BER 分两阶段：{@link #extractRenderState} 用 {@link ItemModelResolver}
 * 把槽位物品解析成 {@link ItemStackRenderState}，{@link #submit} 再按子类给定的位姿提交。</p>
 */
public abstract class AbstractTableRenderer<T extends AbstractProcessingTableBlockEntity>
        implements BlockEntityRenderer<T, AbstractTableRenderer.State> {

    protected final ItemModelResolver itemModelResolver;

    protected AbstractTableRenderer(BlockEntityRendererProvider.Context context) {
        this.itemModelResolver = context.itemModelResolver();
    }

    /** 单帧渲染状态：每个非空槽位的已解析模型，以及四个侧面的过滤图标。 */
    public static class State extends BlockEntityRenderState {
        public final List<SlotItem> slots = new ArrayList<>();
        public final List<FilterIconRenderer.SideIcon> filterIcons = new ArrayList<>();

        /** 一个槽位的物品模型与所在位置/缩放。 */
        public record SlotItem(ItemStackRenderState model, float x, float y, float z, float scale, boolean layFlat) {
        }
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    /** 子类提供各槽位的位姿（位置 + 缩放 + 是否平躺）；返回 null 表示该槽不渲染。 */
    protected SlotPose poseForSlot(int slot, ItemStack stack) {
        return null;
    }

    /** 槽位位姿。 */
    public record SlotPose(float x, float y, float z, float scale, boolean layFlat) {
    }

    /** 子类把该方块实体的槽位布局收集进 state（默认逐槽位询问 {@link #poseForSlot}）。 */
    protected void collectSlots(T blockEntity, State state) {
        for (int slot = 0; slot < blockEntity.getSlots(); slot++) {
            ItemStack stack = blockEntity.getStackInSlot(slot);
            if (stack.isEmpty()) continue;
            SlotPose pose = poseForSlot(slot, stack);
            if (pose == null) continue;
            state.slots.add(resolve(blockEntity, slot, stack, pose));
        }
    }

    /** 把一个槽位的位姿解析成可提交的模型。 */
    protected final State.SlotItem resolve(T blockEntity, int slot, ItemStack stack, SlotPose pose) {
        ItemStackRenderState model = new ItemStackRenderState();
        this.itemModelResolver.updateForTopItem(
                model, stack, ItemDisplayContext.NONE, blockEntity.getLevel(), null,
                (int) blockEntity.getBlockPos().asLong() + slot);
        return new State.SlotItem(model, pose.x(), pose.y(), pose.z(), pose.scale(), pose.layFlat());
    }

    @Override
    public void extractRenderState(T blockEntity, State state, float partialTick,
                                   net.minecraft.world.phys.Vec3 cameraPosition,
                                   net.minecraft.client.renderer.feature.ModelFeatureRenderer.CrumblingOverlay breakProgress) {
        BlockEntityRenderState.extractBase(blockEntity, state, breakProgress);
        state.slots.clear();
        state.filterIcons.clear();
        this.collectSlots(blockEntity, state);
        state.filterIcons.addAll(FilterIconRenderer.resolve(
                this.itemModelResolver, blockEntity.getLevel(), blockEntity.getBlockPos(),
                blockEntity.getRecipeFilter()));
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector,
                       net.minecraft.client.renderer.state.level.CameraRenderState camera) {
        for (State.SlotItem slot : state.slots) {
            poseStack.pushPose();
            poseStack.translate(slot.x(), slot.y(), slot.z());
            poseStack.scale(slot.scale(), slot.scale(), slot.scale());
            if (slot.layFlat()) poseStack.mulPose(Axis.XN.rotation((float) (Math.PI / 2)));
            slot.model().submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
            poseStack.popPose();
        }
        for (FilterIconRenderer.SideIcon icon : state.filterIcons) {
            FilterIconRenderer.submit(icon, poseStack, collector, state.lightCoords);
        }
    }

    @Override
    public AABB getRenderBoundingBox(T blockEntity) {
        // 过滤图标贴在四个水平侧面外侧，包围盒略外扩避免被视锥剔除。
        return new AABB(blockEntity.getBlockPos()).inflate(0.5);
    }
}
