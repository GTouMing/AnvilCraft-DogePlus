package dev.anvilcraft.gtouming.doge_plus.block.chute;

import com.mojang.serialization.MapCodec;
import dev.anvilcraft.gtouming.doge_plus.block.entity.chute.AbstractChuteBlockEntity;
import dev.dubhe.anvilcraft.api.hammer.HammerRotateBehavior;
import dev.dubhe.anvilcraft.api.hammer.IHammerRemovable;
import dev.dubhe.anvilcraft.api.itemhandler.FilteredItemStackHandler;
import dev.dubhe.anvilcraft.block.better.BetterBaseEntityBlock;
import dev.dubhe.anvilcraft.block.entity.BaseChuteBlockEntity;
import dev.dubhe.anvilcraft.init.ModMenuTypes;
import dev.dubhe.anvilcraft.init.item.ModItemTags;
import dev.dubhe.anvilcraft.init.item.ModItems;
import dev.dubhe.anvilcraft.network.MachineEnableFilterPacket;
import dev.dubhe.anvilcraft.network.MachineOutputDirectionPacket;
import dev.dubhe.anvilcraft.network.SlotDisableChangePacket;
import dev.dubhe.anvilcraft.network.SlotFilterChangePacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.transfer.item.ItemUtil;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import static dev.dubhe.anvilcraft.block.logistics.chute.ChuteBlock.getFacing;
import static dev.dubhe.anvilcraft.block.logistics.chute.ChuteBlock.isChuteBlock;

public abstract class AbstractChuteBlock extends BetterBaseEntityBlock
        implements IHammerRemovable, HammerRotateBehavior {

    /** 非磁力变体：锤子旋转只在下 + 四个水平方向间循环。 */
    private static final Direction[] NO_UP_CYCLE = {
            Direction.DOWN, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST
    };
    /** 磁力变体：允许额外朝上，与 anvilcraft 默认六向旋转顺序一致。 */
    private static final Direction[] FULL_CYCLE = {
            Direction.DOWN, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.UP
    };

    public AbstractChuteBlock(Properties properties) {
        super(properties);
    }

    /**
     * 变体自身的朝向属性：磁力变体为六向 {@link BlockStateProperties#FACING}，
     * 非磁力变体为不含朝上的 {@link BlockStateProperties#FACING_HOPPER}（与 anvilcraft 原版溜槽一致）。
     */
    protected abstract EnumProperty<Direction> facingProperty();

    /**
     * 磁力变体允许朝上放置（输出朝上），非磁力变体强制朝下。
     */
    protected boolean canFaceUp() {
        return false;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        // 点击面的法线正指着玩家，直接取它，出/入口就朝自己；按住 Shift 取反，退回朝外。
        Direction dir = context.getClickedFace();
        if (context.getPlayer() != null && context.getPlayer().isShiftKeyDown()) dir = dir.getOpposite();
        Direction facing = canFaceUp() ? dir : (dir.getAxis() == Direction.Axis.Y ? Direction.DOWN : dir);
        BlockState result = getState(context.getLevel(), context.getClickedPos(), facing);
        Player player = context.getPlayer();
        if (result == null && player != null) {
            player.sendSystemMessage(Component.translatable("message.anvilcraft.chute.cannot_place"));
        }
        return result;
    }

    @Nullable
    BlockState getState(Level level, BlockPos pos, Direction facing) {
        BlockState result = this.defaultBlockState()
                .setValue(facingProperty(), facing);
        for (Direction dir : Direction.values()) {
            BlockPos neighborPos = pos.relative(dir);
            BlockState neighborState = level.getBlockState(neighborPos);
            if (isChuteBlock(neighborState)) {
                if (getFacing(neighborState) == dir.getOpposite()) {
                    if (dir == Direction.DOWN) {
                        if (facing == Direction.DOWN) {
                            return null;
                        }
                    } else {
                        if (facing.getOpposite() == getFacing(neighborState)) {
                            facing = facing.getOpposite();
                        }
                        BlockState backState = level.getBlockState(pos.relative(facing));
                        if (isChuteBlock(backState) && getFacing(backState) == facing.getOpposite()) {
                            return null;
                        }
                    }
                }
            }
        }
        return result;
    }

    @Override
    public boolean change(Player player, BlockPos pos, Level level, ItemStack anvilHammer) {
        BlockState state = level.getBlockState(pos);
        if (!state.is(this)) return false;
        Direction current = state.getValue(facingProperty());
        Direction[] cycle = canFaceUp() ? FULL_CYCLE : NO_UP_CYCLE;
        Direction target = cycle[0];
        for (int i = 0; i < cycle.length; i++) {
            if (cycle[i] == current) {
                target = cycle[(i + 1) % cycle.length];
                break;
            }
        }
        if (target == current) return false;
        level.setBlockAndUpdate(pos, state.setValue(facingProperty(), target));
        return true;
    }

    @Override
    public Property<?> getChangeableProperty(BlockState blockState) {
        return facingProperty();
    }

    @Override
    public abstract MapCodec<? extends BaseEntityBlock> codec();

    @Override
    public InteractionResult use(
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            InteractionHand hand,
            BlockHitResult hit) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        // 手持铁砧锤时由 change 方法处理旋转/爆炸，不打开 GUI
        if (player.getItemInHand(hand).is(ModItemTags.ANVIL_HAMMER)) {
            return InteractionResult.PASS;
        }
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (blockEntity instanceof AbstractChuteBlockEntity entity) {
            if (player.getItemInHand(hand).is(ModItems.DISK.get())) {
                return entity.useDisk(level, player, hand, player.getItemInHand(hand), hit);
            }
            if (player instanceof ServerPlayer serverPlayer) {
                ModMenuTypes.open(serverPlayer, entity, pos);
                PacketDistributor.sendToPlayer(serverPlayer, new MachineOutputDirectionPacket(entity.getDirection()));
                PacketDistributor.sendToPlayer(serverPlayer, new MachineEnableFilterPacket(entity.isFilterEnabled()));
                for (int i = 0; i < entity.getFilteredItems().size(); i++) {
                    PacketDistributor.sendToPlayer(
                            serverPlayer,
                            new SlotDisableChangePacket(
                                    i,
                                    entity.getItemHandler().getDisabled().get(i)
                            )
                    );
                    PacketDistributor.sendToPlayer(
                            serverPlayer,
                            new SlotFilterChangePacket(
                                    i,
                                    entity.getFilter(i)
                            )
                    );
                }
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> blockEntityType) {
        if (level.isClientSide()) return null;
        return (lvl, pos, st, be) -> {
            if (be instanceof AbstractChuteBlockEntity chute) {
                chute.tick();
            }
        };
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (blockEntity instanceof AbstractChuteBlockEntity be) {
            return be.getRedstoneSignal();
        }
        return 0;
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        if (level.getBlockEntity(pos) instanceof BaseChuteBlockEntity entity) {
            Vec3 vec3 = entity.getBlockPos().getCenter();
            FilteredItemStackHandler depository = entity.getItemHandler();
            for (int slot = 0; slot < depository.size(); slot++) {
                Containers.dropItemStack(level, vec3.x, vec3.y, vec3.z,
                        ItemUtil.getStack(depository, slot));
            }
            level.updateNeighbourForOutputSignal(pos, this);
        }
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
    }
}