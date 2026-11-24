package dev.anvilcraft.gtouming.doge_plus.mixin;

import dev.anvilcraft.gtouming.doge_plus.api.entity.ICapturedRenderState;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * 给物品实体渲染状态挂一个「已被 Doge 节点捕获」标记。
 *
 * <p>26.1 的渲染状态类无法在项目侧直接加字段，而 {@code ItemEntityRenderer.submit}
 * 只接收状态对象，因此用 mixin 附加一个 {@code @Unique} 字段承载该标记。</p>
 */
@Mixin(ItemEntityRenderState.class)
public class ItemEntityRenderStateMixin implements ICapturedRenderState {

    @Unique
    private boolean doge_plus$captured;

    @Override
    public void doge_plus$setCaptured(boolean captured) {
        this.doge_plus$captured = captured;
    }

    @Override
    public boolean doge_plus$isCaptured() {
        return this.doge_plus$captured;
    }
}
