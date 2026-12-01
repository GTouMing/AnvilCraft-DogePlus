package dev.anvilcraft.gtouming.doge_plus.event;


import dev.anvilcraft.gtouming.doge_plus.AnvilCraftDogePlus;
import dev.anvilcraft.gtouming.doge_plus.client.renderer.model.CarrierWireGeometry;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterBlockStateModels;
import net.neoforged.neoforge.client.model.standalone.SimpleUnbakedStandaloneModel;
import net.neoforged.neoforge.client.model.standalone.StandaloneModelKey;

import java.util.List;

@EventBusSubscriber(modid = AnvilCraftDogePlus.MOD_ID, value = Dist.CLIENT)
public class ClientModelEvent {

    /** 独立方块模型：不绑定方块 / 物品，供渲染器按 key 取用。 */
    public static final StandaloneModelKey<net.minecraft.client.renderer.block.dispatch.BlockStateModel> MOBILE_SILENCER_3D =
            new StandaloneModelKey<>(() -> "anvilcraft_doge_plus:item/mobile_silencer_3d");
    public static final StandaloneModelKey<net.minecraft.client.renderer.block.dispatch.BlockStateModel> GIANT_DOGE_ANVIL_LIGHT =
            new StandaloneModelKey<>(() -> "anvilcraft_doge_plus:block/giant_doge_anvil_light");

    @SubscribeEvent
    public static void onRegisterStandalone(ModelEvent.RegisterStandalone event) {
        event.register(MOBILE_SILENCER_3D,
                SimpleUnbakedStandaloneModel.blockStateModel(AnvilCraftDogePlus.of("item/mobile_silencer_3d")));
        event.register(GIANT_DOGE_ANVIL_LIGHT,
                SimpleUnbakedStandaloneModel.blockStateModel(AnvilCraftDogePlus.of("block/giant_doge_anvil_light")));
    }

    @SubscribeEvent
    public static void registerBlockStateModels(RegisterBlockStateModels event) {
        event.registerModel(AnvilCraftDogePlus.of(CarrierWireGeometry.TYPE_ID), CarrierWireGeometry.CODEC);
    }
}
