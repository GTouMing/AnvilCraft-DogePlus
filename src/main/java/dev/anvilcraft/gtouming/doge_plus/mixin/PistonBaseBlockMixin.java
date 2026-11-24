package dev.anvilcraft.gtouming.doge_plus.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.gtouming.doge_plus.data.BlockInlayManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PistonBaseBlock.class, priority = 944)
public class PistonBaseBlockMixin {

    /**
     * 活塞推动方块前暂存镶嵌数据。
     *
     * <p>26.1 重写了 {@code moveBlocks}，局部变量名（原来的 {@code blockpos3}）已不保证稳定，
     * 按名字取 {@code @Local} 会校验失败。这里改为在解析器产出的待推动列表就绪后注入，
     * 只按类型取 {@link PistonStructureResolver}，逐个暂存其源位置。</p>
     */
    @Inject(
            method = "moveBlocks",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/block/piston/PistonStructureResolver;getToPush()Ljava/util/List;",
                    shift = At.Shift.AFTER
            )
    )
    private void doge_plus$stashInlaysOnPush(
            Level level, BlockPos pistonPos, Direction direction, boolean extending,
            CallbackInfoReturnable<Boolean> cir,
            @Local PistonStructureResolver resolver) {
        if (level.isClientSide()) return;
        for (BlockPos pos : resolver.getToPush()) {
            BlockInlayManager.stashInlayForMove(level, pos);
        }
    }
}