package dev.anvilcraft.gtouming.doge_plus.client.renderer.blockentity;

import dev.anvilcraft.gtouming.doge_plus.api.block.IMultiPartBlock;
import dev.anvilcraft.gtouming.doge_plus.block.entity.InlayCraftingTableBlockEntity;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;


/**
 * 渲染镶合台各槽位物品：基材居中，材料按当前实际放入的材料槽数量以骰子点数布局
 * （1 居中、2 分开、3 对角、4 正方、5 分岔、6 两列、7～9 三列网格）；未放入的材料槽不占位。
 * 材料缩放与镶嵌台材料槽保持一致。
 */
public class InlayCraftingTableRenderer extends AbstractTableRenderer<InlayCraftingTableBlockEntity> {

    /** 骰子点数布局（x, z）；下标即材料槽序号。 */
    private static final float[][] DICE_1 = {{0.5F, 0.5F}};
    private static final float[][] DICE_2 = {{0.34F, 0.34F}, {0.66F, 0.66F}};
    private static final float[][] DICE_3 = {{0.3F, 0.3F}, {0.5F, 0.5F}, {0.7F, 0.7F}};
    private static final float[][] DICE_4 = {{0.3F, 0.3F}, {0.7F, 0.3F}, {0.3F, 0.7F}, {0.7F, 0.7F}};
    private static final float[][] DICE_5 = {
            {0.3F, 0.3F}, {0.7F, 0.3F}, {0.5F, 0.5F}, {0.3F, 0.7F}, {0.7F, 0.7F}
    };
    private static final float[][] DICE_6 = {
            {0.3F, 0.3F}, {0.3F, 0.5F}, {0.3F, 0.7F},
            {0.7F, 0.3F}, {0.7F, 0.5F}, {0.7F, 0.7F}
    };
    private static final float[][] DICE_7 = {
            {0.25F, 0.3F}, {0.5F, 0.3F}, {0.75F, 0.3F},
            {0.35F, 0.55F}, {0.65F, 0.55F},
            {0.3F, 0.8F}, {0.7F, 0.8F}
    };
    private static final float[][] DICE_8 = {
            {0.25F, 0.3F}, {0.5F, 0.3F}, {0.75F, 0.3F},
            {0.25F, 0.55F}, {0.5F, 0.55F}, {0.75F, 0.55F},
            {0.35F, 0.8F}, {0.65F, 0.8F}
    };
    private static final float[][] DICE_9 = {
            {0.25F, 0.3F}, {0.5F, 0.3F}, {0.75F, 0.3F},
            {0.25F, 0.55F}, {0.5F, 0.55F}, {0.75F, 0.55F},
            {0.25F, 0.8F}, {0.5F, 0.8F}, {0.75F, 0.8F}
    };

    private static float[] materialPos(int count, int index) {
        float[][] layout = switch (count) {
            case 1 -> DICE_1;
            case 2 -> DICE_2;
            case 3 -> DICE_3;
            case 4 -> DICE_4;
            case 5 -> DICE_5;
            case 6 -> DICE_6;
            case 7 -> DICE_7;
            case 8 -> DICE_8;
            default -> DICE_9;
        };
        return layout[Math.min(index, layout.length - 1)];
    }

    public InlayCraftingTableRenderer(BlockEntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    protected void collectSlots(InlayCraftingTableBlockEntity blockEntity, State state) {
        int activeMaterials = Math.min(
                blockEntity.materialSlotCount(), InlayCraftingTableBlockEntity.MATERIAL_SLOTS);
        List<Integer> filledMaterialSlots = new ArrayList<>();
        for (int slot = InlayCraftingTableBlockEntity.SLOT_MATERIAL_START;
             slot < InlayCraftingTableBlockEntity.SLOT_MATERIAL_START + activeMaterials;
             slot++) {
            if (!blockEntity.getStackInSlot(slot).isEmpty()) {
                filledMaterialSlots.add(slot);
            }
        }
        int filledMaterialCount = filledMaterialSlots.size();

        for (int slot = 0; slot < InlayCraftingTableBlockEntity.SLOT_COUNT; slot++) {
            ItemStack stack = blockEntity.getStackInSlot(slot);
            if (stack.isEmpty()) continue;

            boolean isBase = slot == InlayCraftingTableBlockEntity.SLOT_BASE;
            float x = 0.5F;
            float z = 0.5F;
            if (!isBase) {
                int index = slot - InlayCraftingTableBlockEntity.SLOT_MATERIAL_START;
                // 当前过滤下未启用的材料槽不渲染（物品仍在槽里，可空手取回）。
                if (index >= activeMaterials) continue;
                int materialRank = filledMaterialSlots.indexOf(slot);
                if (materialRank < 0) continue;
                float[] pos = materialPos(filledMaterialCount, materialRank);
                x = pos[0];
                z = pos[1];
            }

            boolean isBlock = false;
            float multi = 1F;
            if (stack.getItem() instanceof BlockItem item) {
                isBlock = true;
                if (item.getBlock() instanceof IMultiPartBlock) multi = 1 / 3F;
            }

            float region = isBlock
                    ? (isBase ? 0.60F : 0.82F)
                    : (isBase ? 0.75F : 0.86F);
            // 基材占满平台；材料槽与镶嵌台的材料槽同尺寸（0.25，多方块再缩 1/3）。
            float scale = isBlock
                    ? (isBase ? 0.375F : 0.25F) * multi
                    : (isBase ? 0.75F : 0.25F);

            state.slots.add(resolve(blockEntity, slot, stack,
                    new SlotPose(x, region, z, scale, !isBlock)));
        }
    }
}
