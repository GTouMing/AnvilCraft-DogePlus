package dev.anvilcraft.gtouming.doge_plus.event;

import dev.anvilcraft.gtouming.doge_plus.AnvilCraftDogePlus;
import dev.anvilcraft.gtouming.doge_plus.attribute.AttributeManager;
import dev.anvilcraft.gtouming.doge_plus.recipe.inlay.MaterialManager;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;

/**
 * 注册数据包重载监听器（材料/镶孔数据）。
 */
@EventBusSubscriber(modid = AnvilCraftDogePlus.MOD_ID)
public class DogePlusDataPackEvent {

    private static final net.minecraft.resources.Identifier MATERIAL_MANAGER_ID =
            net.minecraft.resources.Identifier.fromNamespaceAndPath(AnvilCraftDogePlus.MOD_ID, "inlay_materials");
    private static final net.minecraft.resources.Identifier ATTRIBUTE_MANAGER_ID =
            net.minecraft.resources.Identifier.fromNamespaceAndPath(AnvilCraftDogePlus.MOD_ID, "inlay_attributes");

    @SubscribeEvent
    public static void onAddReloadListeners(AddServerReloadListenersEvent event) {
        // 26.1 的 addListener 要求显式 Identifier，用于依赖排序与去重。
        event.addListener(MATERIAL_MANAGER_ID, MaterialManager.INSTANCE);
        event.addListener(ATTRIBUTE_MANAGER_ID, AttributeManager.INSTANCE);
    }
}
