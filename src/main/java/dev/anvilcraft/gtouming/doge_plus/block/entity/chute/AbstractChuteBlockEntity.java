package dev.anvilcraft.gtouming.doge_plus.block.entity.chute;

import dev.dubhe.anvilcraft.AnvilCraft;
import dev.dubhe.anvilcraft.api.itemhandler.ItemHandlerUtil;
import dev.dubhe.anvilcraft.block.entity.BaseChuteBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemUtil;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;

public abstract class AbstractChuteBlockEntity extends BaseChuteBlockEntity {

    public AbstractChuteBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState blockState) {
        super(type, pos, blockState);
    }

    @Override
    protected final Direction getOutputDirection() {
        return getDirection();
    }

    @Override
    public abstract Component getDisplayName();

    @Nullable
    @Override
    public abstract AbstractContainerMenu createMenu(int i, Inventory inventory, Player player);

    public void tick() {
        if (level == null) return;
        if (getCooldown() > 0) setCooldown(getCooldown() - 1);

        boolean resetCD = false;
        if (getCooldown() <= 0 && isEnabled()) {
            if (!this.inventoryFull()) {
                ResourceHandler<ItemResource> source = ItemHandlerUtil.getSourceItemHandler(
                        getBlockPos().relative(getInputDirection()), getInputDirection().getOpposite(), level);
                if (source != null) {
                    resetCD |= ItemHandlerUtil.importFromTarget(getItemHandler(), 64, (resource, amount) -> true, source);
                } else {
                    List<ItemEntity> itemEntities = Objects.requireNonNull(getLevel()).getEntitiesOfClass(ItemEntity.class, new AABB(getBlockPos().relative(getInputDirection())), itemEntity -> !itemEntity.getItem().isEmpty());
                    for (ItemEntity itemEntity : itemEntities) {
                        ItemStack itemStack = itemEntity.getItem();
                        ItemStack remaining = ItemUtil.insertItemReturnRemaining(
                                getFilteredItemStackHandler(), itemStack, true, null);
                        if (remaining.getCount() == itemStack.getCount()) continue;
                        ItemUtil.insertItemReturnRemaining(
                                getFilteredItemStackHandler(), itemEntity.getItem(), false, null);
                        itemEntity.setItem(remaining);
                        resetCD = true;
                    }
                }
            }
        }
        level.updateNeighbourForOutputSignal(getBlockPos(), getBlockState().getBlock());
        if (resetCD) setCooldown(AnvilCraft.CONFIG.machines.chuteMaxCooldown);
    }

    private boolean inventoryFull() {
        for (int i = 0; i < getFilteredItemStackHandler().size(); i++) {
            ItemStack itemstack = ItemUtil.getStack(getFilteredItemStackHandler(), i);
            if (itemstack.isEmpty() || itemstack.getCount() != itemstack.getMaxStackSize()) return false;
        }
        return true;
    }
}