package dev.anvilcraft.gtouming.doge_plus.inventory;

import dev.anvilcraft.gtouming.doge_plus.init.ModBlocks;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Giant Doge 砧的砧菜单。
 *
 * <p>AnvilCraft 的 AnvilMenuMixin 把 AnvilMenu#isValidBlock 收紧成
 * 「前置 giant_anvil 或 {@code #minecraft:anvil}」。本模组的 giant_doge_anvil 是从
 * GiantAnvilBlock 派生出来的独立方块，两个条件都不满足，菜单打开后会被判定失效并立刻关闭。
 * 这里覆写该方法，只把本方块一并放行。</p>
 */
public class GiantDogeMenu extends AnvilMenu {
    public GiantDogeMenu(int containerId, Inventory playerInventory, ContainerLevelAccess access) {
        super(containerId, playerInventory, access);
    }

    @Override
    protected boolean isValidBlock(BlockState state) {
        return state.is(ModBlocks.GIANT_DOGE_ANVIL.get()) || state.is(BlockTags.ANVIL);
    }
}