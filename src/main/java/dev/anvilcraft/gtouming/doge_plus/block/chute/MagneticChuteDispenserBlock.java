package dev.anvilcraft.gtouming.doge_plus.block.chute;

import dev.anvilcraft.gtouming.doge_plus.block.entity.chute.MagneticChuteDispenserBlockEntity;
import dev.anvilcraft.gtouming.doge_plus.init.ModBlockEntities;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.jetbrains.annotations.Nullable;

public class MagneticChuteDispenserBlock extends AbstractChuteDispenserBlock {
    /** 磁力变体允许朝上，使用完整六向属性。 */
    public static final EnumProperty<Direction> FACING = BlockStateProperties.FACING;

    public MagneticChuteDispenserBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected boolean canFaceUp() {
        return true;
    }

    @Override
    protected EnumProperty<Direction> facingProperty() {
        return FACING;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MagneticChuteDispenserBlockEntity(ModBlockEntities.MAGNETIC_CHUTE_DISPENSER.get(), pos, state);
    }
}