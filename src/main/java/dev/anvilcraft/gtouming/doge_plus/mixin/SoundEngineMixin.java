package dev.anvilcraft.gtouming.doge_plus.mixin;

import dev.anvilcraft.gtouming.doge_plus.api.sound.DogePlusSoundHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SoundEngine.class)
public class SoundEngineMixin {

    /**
     * 拦截具体声音的播放。
     *
     * <p>26.1 的 {@code SoundEngine.play} 返回 {@link SoundEngine.PlayResult} 而不是 void，
     * 因此回调必须用 {@code CallbackInfoReturnable}；静音时返回 {@code NOT_STARTED}，
     * 与原实现「取消播放」的语义一致。</p>
     */
    @Inject(method = "play", at = @At(value = "HEAD"), cancellable = true)
    private void doge_plus$onPlay(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
        Level level = Minecraft.getInstance().level;
        if (level == null) return;
        if (DogePlusSoundHelper.INSTANCE.shouldMute(
                level,
                sound.getIdentifier(),
                new Vec3(sound.getX(), sound.getY(), sound.getZ())
        )) {
            cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
        }
    }
}
