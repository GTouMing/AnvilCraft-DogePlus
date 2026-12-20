package dev.anvilcraft.gtouming.doge_plus;

import dev.anvilcraft.gtouming.doge_plus.event.ClientModelEvent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;

@Mod(value = AnvilCraftDogePlus.MOD_ID, dist = Dist.CLIENT)
public class AnvilCraftDogePlusClient {
    public AnvilCraftDogePlusClient(IEventBus modEventBus, ModContainer ignoredContainer) {
        ClientModelEvent.BLOCK_STATE_MODEL_TYPES.register(modEventBus);
        modEventBus.addListener(ClientModelEvent::onRegisterStandalone);
    }
}
