package dev.anvilcraft.gtouming.doge_plus.client.renderer.blockentity;

import dev.anvilcraft.gtouming.doge_plus.api.block.IMultiPartBlock;
import dev.anvilcraft.gtouming.doge_plus.block.entity.InlayTableBlockEntity;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;


/**
 * 渲染镶嵌台各槽位物品：基材与镶嵌材料平躺居中于平台（基材占满平台、材料缩小至中央孔洞）。
 */
public class InlayTableRenderer extends AbstractTableRenderer<InlayTableBlockEntity> {

    private static final float[] ITEM_Y = {
            0.75F,   // SLOT_BASE 平台中央
            0.90F    // SLOT_MATERIAL 平台中央孔洞
    };
    private static final float[] BLOCK_Y = {
            0.60F,   // SLOT_BASE 平台中央
            0.90F    // SLOT_MATERIAL 平台中央孔洞
    };

    /** 各槽位的缩放（NONE 变换无内置缩放，此处即最终大小）。 */
    private static final float[] BLOCK_SCALE = {
            0.375F,   // SLOT_BASE 占满平台
            0.25F     // SLOT_MATERIAL 缩小至中央孔洞
    };

    /** 各槽位的缩放（NONE 变换无内置缩放，此处即最终大小）。 */
    private static final float[] ITEM_SCALE = {
            0.75F,   // SLOT_BASE 占满平台
            0.25F    // SLOT_MATERIAL 缩小至中央孔洞
    };

    public InlayTableRenderer(BlockEntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    protected SlotPose poseForSlot(int slot, ItemStack stack) {
        if (slot >= InlayTableBlockEntity.SLOT_COUNT) return null;
        boolean isBlock = false;
        float multi = 1F;
        if (stack.getItem() instanceof BlockItem item) {
            isBlock = true;
            if (item.getBlock() instanceof IMultiPartBlock) multi = 1 / 3F;
        }
        float region = isBlock ? BLOCK_Y[slot] : ITEM_Y[slot];
        float scale = isBlock ? BLOCK_SCALE[slot] * multi : ITEM_SCALE[slot];
        // 非方块物品在第一槽平躺。
        boolean layFlat = !isBlock && slot == 0;
        return new SlotPose(0.5F, region, 0.5F, scale, layFlat);
    }
}
