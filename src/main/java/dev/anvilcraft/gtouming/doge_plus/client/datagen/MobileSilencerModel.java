package dev.anvilcraft.gtouming.doge_plus.client.datagen;

import dev.anvilcraft.gtouming.doge_plus.AnvilCraftDogePlus;
import dev.anvilcraft.gtouming.doge_plus.init.ModItems;
import dev.anvilcraft.lib.v2.registrum.providers.DataGenContext;
import dev.anvilcraft.lib.v2.registrum.providers.generators.RegistrumItemModelGenerator;
import net.minecraft.client.data.models.model.ItemModelUtils;
import net.minecraft.client.renderer.item.properties.select.DisplayContext;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;

/**
 * 客户端物品模型生成逻辑。
 *
 * <p>放在 client 包并独立成类：这些 {@code ItemModelUtils} / {@code DisplayContext} 都是
 * 客户端专用类型，若写在 {@code ModItems} 的静态初始化里，专用服务器加载该类时会抛
 * {@code NoClassDefFoundError}，导致整个 mod 无法启动。</p>
 */
public final class MobileSilencerModel {

    private MobileSilencerModel() {
    }

    /**
     * 移动式消音器的物品模型：头戴时用 3D 立体模型，其余场合用平面图标。
     *
     * <p>注册 {@code .model(...)} 会整体替换 Registrum 的默认生成，因此这里必须
     * 自己把平面模型（{@code models/item/mobile_silencer.json}）也创建出来，
     * 否则 {@code items/mobile_silencer.json} 的 fallback 会指向不存在的模型，
     * 表现为图标/纹理丢失。</p>
     */
    public static <T extends Item> void register(
            DataGenContext<Item, T> ctx, RegistrumItemModelGenerator generator) {
        // 先创建平面图标模型（写 models/item/mobile_silencer.json，贴图取 textures/item/mobile_silencer.png）
        var flat = generator.createFlatItemModel(
                ctx.getEntry(), net.minecraft.client.data.models.model.ModelTemplates.FLAT_ITEM);
        var model3d = AnvilCraftDogePlus.of("item/mobile_silencer_3d");
        generator.itemModelOutput.accept(ctx.getEntry(), ItemModelUtils.select(
                new DisplayContext(),
                ItemModelUtils.plainModel(flat),
                ItemModelUtils.when(ItemDisplayContext.HEAD,
                        ItemModelUtils.plainModel(model3d))));
    }
}
