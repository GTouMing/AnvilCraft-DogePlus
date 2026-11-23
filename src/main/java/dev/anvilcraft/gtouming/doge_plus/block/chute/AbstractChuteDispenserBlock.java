package dev.anvilcraft.gtouming.doge_plus.block.chute;

import dev.anvilcraft.gtouming.doge_plus.block.entity.chute.AbstractChuteBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DispenseItemBehavior;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemUtil;
import net.neoforged.neoforge.transfer.transaction.Transaction;

public abstract class AbstractChuteDispenserBlock extends AbstractChuteBlock {
    public static final BooleanProperty TRIGGERED = BlockStateProperties.TRIGGERED;

    public AbstractChuteDispenserBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(facingProperty(), Direction.WEST)
                .setValue(TRIGGERED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(facingProperty(), TRIGGERED);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, net.minecraft.world.level.redstone.Orientation orientation, boolean isMoving) {
        boolean hasPower = level.hasNeighborSignal(pos) || level.hasNeighborSignal(pos.above());
        boolean isTriggered = state.getValue(TRIGGERED);
        if (hasPower && !isTriggered) {
            level.scheduleTick(pos, this, 4);
            level.setBlock(pos, state.setValue(TRIGGERED, true), 2);
        } else if (!hasPower && isTriggered) {
            level.setBlock(pos, state.setValue(TRIGGERED, false), 2);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        dispenseFrom(level, state, pos);
    }

    void dispenseFrom(ServerLevel level, BlockState state, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof AbstractChuteBlockEntity)) return;

        ResourceHandler<ItemResource> itemHandler = ((AbstractChuteBlockEntity) be).getItemHandler();
        Direction facing = state.getValue(facingProperty());
        // 原版与 AnvilCraft 的发射器行为都会从 BlockSource 的状态中读取六向 DispenserBlock.FACING，
        // 本方块的非磁力变体使用五向 FACING_HOPPER，直接传入自身状态会抛 IllegalArgumentException，
        // 因此这里用真正的发射器状态承载朝向。
        BlockState dispenserState = Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, facing);
        boolean anyDispensed = false;

        try (Transaction transaction = Transaction.openRoot()) {
            for (int slot = 0; slot < itemHandler.size(); slot++) {
                ItemResource resource = itemHandler.getResource(slot);
                if (resource.isEmpty()) continue;

                int extracted = itemHandler.extract(slot, resource, 1, transaction);
                if (extracted <= 0) continue;
                anyDispensed = true;
                ItemStack stack = resource.toStack(extracted);

                DispenseItemBehavior behavior = DispenserBlock.DISPENSER_REGISTRY.get(stack.getItem());
                if (behavior != null) {
                    BlockSource blockSource = new BlockSource(level, pos, dispenserState, null);
                    ItemStack result = behavior.dispense(blockSource, stack);
                    if (!result.isEmpty()) {
                        ItemStack leftover = ItemUtil.insertItemReturnRemaining(
                                itemHandler, slot, result, false, transaction);
                        if (!leftover.isEmpty()) {
                            Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), leftover);
                        }
                    }
                } else {
                    ejectItem(level, pos, facing, stack);
                }
            }
            transaction.commit();
        }

        if (!anyDispensed) {
            level.levelEvent(1001, pos, 0);
        }
    }

    static void ejectItem(Level level, BlockPos pos, Direction facing, ItemStack stack) {
        double x = pos.getX() + 0.5 + facing.getStepX() * 0.7;
        double y = pos.getY() + 0.5 + facing.getStepY() * 0.7;
        double z = pos.getZ() + 0.5 + facing.getStepZ() * 0.7;
        ItemEntity itemEntity = new ItemEntity(level, x, y, z, stack, 0, 0, 0);
        itemEntity.setDeltaMovement(
                facing.getStepX() * 0.3,
                facing.getStepY() * 0.3,
                facing.getStepZ() * 0.3
        );
        itemEntity.setDefaultPickUpDelay();
        level.addFreshEntity(itemEntity);
        level.levelEvent(1000, pos, 0);
    }
}