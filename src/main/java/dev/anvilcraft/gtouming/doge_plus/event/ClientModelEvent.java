package dev.anvilcraft.gtouming.doge_plus.event;


import com.mojang.serialization.MapCodec;
import dev.anvilcraft.gtouming.doge_plus.AnvilCraftDogePlus;
import dev.anvilcraft.gtouming.doge_plus.client.renderer.model.CarrierWireGeometry;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.block.CustomUnbakedBlockStateModel;
import net.neoforged.neoforge.client.model.standalone.SimpleUnbakedStandaloneModel;
import net.neoforged.neoforge.client.model.standalone.StandaloneModelKey;
import net.neoforged.neoforge.client.registries.NeoForgeClientRegistries;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ClientModelEvent {

    public static final DeferredRegister<MapCodec<? extends CustomUnbakedBlockStateModel>> BLOCK_STATE_MODEL_TYPES =
            DeferredRegister.create(NeoForgeClientRegistries.Keys.BLOCK_STATE_MODEL_TYPE, AnvilCraftDogePlus.MOD_ID);

    static {
        BLOCK_STATE_MODEL_TYPES.register(CarrierWireGeometry.TYPE_ID, () -> CarrierWireGeometry.CODEC);
    }

    /** 独立方块模型：不绑定方块 / 物品，供渲染器按 key 取用。 */
    public static final StandaloneModelKey<net.minecraft.client.renderer.block.dispatch.BlockStateModel> MOBILE_SILENCER_3D =
            new StandaloneModelKey<>(() -> "anvilcraft_doge_plus:item/mobile_silencer_3d");
    public static final StandaloneModelKey<net.minecraft.client.renderer.block.dispatch.BlockStateModel> GIANT_DOGE_ANVIL_LIGHT =
            new StandaloneModelKey<>(() -> "anvilcraft_doge_plus:block/giant_doge_anvil_light");

    public static void onRegisterStandalone(ModelEvent.RegisterStandalone event) {
        event.register(MOBILE_SILENCER_3D,
                SimpleUnbakedStandaloneModel.blockStateModel(AnvilCraftDogePlus.of("item/mobile_silencer_3d")));
        event.register(GIANT_DOGE_ANVIL_LIGHT,
                SimpleUnbakedStandaloneModel.blockStateModel(AnvilCraftDogePlus.of("block/giant_doge_anvil_light")));
    }
}
