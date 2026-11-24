package dev.anvilcraft.gtouming.doge_plus.mixin;

import dev.anvilcraft.gtouming.doge_plus.data.BlockInlayManager;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PistonMovingBlockEntity.class)
public abstract class PistonMovingBlockEntityMixin {

    /** 被推动方块原本的状态；26.1 里是 private 字段。 */
    @Shadow
    private BlockState movedState;

    @Unique
    private BlockState doge_plus$movedState() {
        return this.movedState;
    }

    /**
     * 活塞移动结束时恢复镶嵌数据。
     *
     * <p>原实现用 {@code @Local(name = "blockstate")} 取局部变量，26.1 重写 tick 后
     * 该局部变量已改名，按名字取会校验失败。这里改为读实体自身的 {@link #movedState}
     * —— 它表示被推动方块的原状态，语义与原实现一致，且不依赖局部变量名。</p>
     */
    @Inject(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z",
                    ordinal = 1
            )
    )
    private static void doge_plus$onSetBlock(
            Level level, BlockPos pos, BlockState state, PistonMovingBlockEntity entity, CallbackInfo ci) {
        BlockState moved = ((PistonMovingBlockEntityMixin) (Object) entity).doge_plus$movedState();
        BlockInlayManager.restoreInlayForMove(level, pos, moved.getBlock());
    }
}
