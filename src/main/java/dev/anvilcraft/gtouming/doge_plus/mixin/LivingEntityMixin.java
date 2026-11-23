package dev.anvilcraft.gtouming.doge_plus.mixin;

import dev.anvilcraft.gtouming.doge_plus.api.entity.IAnvilTarget;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 生物通用扩展：铁砧目标标记与「狂暴」到期致死。
 *
 * <p>镶嵌图腾的免死由 26.1 的 {@code DataComponents.DEATH_PROTECTION} 负责，
 * 这里不再拦截 {@code checkTotemDeathProtection}——它在 26.1 已改为 private，
 * 且原版路径本身就会处理该组件。</p>
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin implements IAnvilTarget {

    @Unique
    private int doge_plus$marks;

    @Override
    public int doge_plus$getMarks() {
        return this.doge_plus$marks;
    }

    @Override
    public void doge_plus$setMarks(int marks) {
        this.doge_plus$marks = marks;
    }

    @Unique
    private boolean doge_plus$raged = false;
    @Unique
    private int doge_plus$rageTick;

    @Inject(method = "baseTick", at = @At("HEAD"))
    private void dieOfRage(CallbackInfo ci) {
        if (!this.doge_plus$raged) return;
        if (this.doge_plus$rageTick < 1200) {
            this.doge_plus$rageTick++;
            return;
        }
        LivingEntity self = (LivingEntity) (Object) this;
        // 26.1 的 kill 需要服务端世界：非服务端直接跳过。
        if (self instanceof Player player) {
            if (player instanceof ServerPlayer serverPlayer
                    && serverPlayer.level() instanceof ServerLevel level
                    && (serverPlayer.gameMode.getGameModeForPlayer() == GameType.SURVIVAL
                        || serverPlayer.gameMode.getGameModeForPlayer() == GameType.ADVENTURE)) {
                player.kill(level);
            }
        } else if (self.level() instanceof ServerLevel level) {
            self.kill(level);
        }
        this.doge_plus$raged = false;
        this.doge_plus$rageTick = 0;
    }
}
