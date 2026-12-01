package dev.anvilcraft.gtouming.doge_plus.mixin;

import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ResolvedModel;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

/**
 * 取出 {@code ModelBakery} 里已解析的模型，供 {@code DogeBlockSelection} 解码出模型几何。
 *
 * <p>26.1 把「未烘焙模型」改成了 {@link ResolvedModel} 缓存，{@code ModelBaker#getModel} 只在
 * 烘焙期间可用；烘焙完成后要从这里取。</p>
 */
@Mixin(ModelBakery.class)
public interface ModelBakeryAccessor {
    @Accessor
    Map<Identifier, ResolvedModel> getResolvedModels();
}
