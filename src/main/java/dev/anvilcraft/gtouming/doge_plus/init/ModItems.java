package dev.anvilcraft.gtouming.doge_plus.init;

import dev.anvilcraft.gtouming.doge_plus.AnvilCraftDogePlus;
import dev.anvilcraft.gtouming.doge_plus.item.DogeMagnetItem;
import dev.anvilcraft.gtouming.doge_plus.item.MobileSilencer;
import dev.anvilcraft.lib.v2.registrum.util.entry.ItemEntry;
import net.minecraft.client.data.models.model.ItemModelUtils;
import net.minecraft.client.renderer.item.properties.select.DisplayContext;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;

import static dev.anvilcraft.gtouming.doge_plus.AnvilCraftDogePlus.REGISTRUM;

public class ModItems {
    static {
        REGISTRUM.defaultCreativeTab(ModCreativeTab.DOGE_PLUS_TAB.getKey());
    }

    /** Doge 钢锭：材料（高温熔炼/合成材料）。 */
    public static final ItemEntry<Item> DOGE_STEEL_INGOT =
            REGISTRUM.item("doge_steel_ingot", Item::new)
                    .properties(p -> p.stacksTo(64))
                    .register();

    /** 手持 Doge 钢：磁铁工具（可收纳/发射铁砧、放置 Doge 节点）。 */
    public static final ItemEntry<DogeMagnetItem> DOGE_MAGNET =
            REGISTRUM.item("doge_magnet", DogeMagnetItem::new)
                    .properties(p -> p.durability(255))
                    .register();

    public static final ItemEntry<MobileSilencer> MOBILE_SILENCER =
            REGISTRUM.item("mobile_silencer", MobileSilencer::new)
                    .properties(p -> p.stacksTo(1))
                    // 头戴用 3D 模型、其余场合用平面图标：替换 Registrum 默认的平面模型生成。
                    .model(() -> (ctx, generator) -> {
                        var flat = AnvilCraftDogePlus.of("item/mobile_silencer");
                        var model3d = AnvilCraftDogePlus.of("item/mobile_silencer_3d");
                        generator.itemModelOutput.accept(ctx.getEntry(), ItemModelUtils.select(
                                new DisplayContext(),
                                ItemModelUtils.plainModel(flat),
                                ItemModelUtils.when(ItemDisplayContext.HEAD,
                                        ItemModelUtils.plainModel(model3d))));
                    })
                    .register();

    public static void register() {
    }
}
