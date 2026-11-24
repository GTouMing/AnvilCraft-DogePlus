package dev.anvilcraft.gtouming.doge_plus;

import dev.anvilcraft.gtouming.doge_plus.block.placement.GiantDogeAnvilPlacementRule;
import dev.anvilcraft.gtouming.doge_plus.config.DogePlusClientConfig;
import dev.anvilcraft.gtouming.doge_plus.config.DogePlusConfig;
import dev.anvilcraft.gtouming.doge_plus.datagen.ModDataGen;
import dev.anvilcraft.gtouming.doge_plus.init.*;
import dev.anvilcraft.lib.v2.config.ConfigManager;
import dev.anvilcraft.lib.v2.network.register.NetworkRegistrar;
import dev.anvilcraft.lib.v2.registrum.Registrum;
import dev.dubhe.anvilcraft.api.block.BlockPlacementRules;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

@Mod(AnvilCraftDogePlus.MOD_ID)
public class AnvilCraftDogePlus {
    public static final String MOD_ID = "anvilcraft_doge_plus";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static final Registrum REGISTRUM = Registrum.create(MOD_ID);
    public static final DogePlusConfig CONFIG = ConfigManager.register(AnvilCraftDogePlus.MOD_ID, DogePlusConfig::new);
    public static final DogePlusClientConfig CLIENT_CONFIG = ConfigManager.register(
            AnvilCraftDogePlus.MOD_ID, DogePlusClientConfig::new);

    public AnvilCraftDogePlus(IEventBus modEventBus, ModContainer ignoredModContainer) {
        ModCreativeTab.CREATIVE_TABS.register(modEventBus);
        ModDataComponentTypes.register(modEventBus);
        ModAttachmentTypes.register(modEventBus);

        ModCurios.register();
        ModBlocks.register();
        ModItems.register();
        ModEntities.register();
        ModBlockEntities.register();
        ModMenuTypes.register();
        ModRecipeTypes.register(modEventBus);
        ModIngredients.register(modEventBus);

        // 巨狗砧等多方块的「放置物」：前置默认规则对部件状态解析不出放置物，
        // 会导致多方块转化配方在 JEI 里没有产物槽（对着物品按 R 查不到）。
        BlockPlacementRules.registerFallback(GiantDogeAnvilPlacementRule.INSTANCE);

        // datagen：注册各类数据生成回调（非 datagen 环境下为空操作）
        ModDataGen.init();
        modEventBus.addListener(ModDataGen.ModGatherDataEvents::gatherData);
        modEventBus.addListener(ModDataGen.ModGatherDataEvents::gatherServerData);

        modEventBus.addListener(AnvilCraftDogePlus::registerPayload);
        modEventBus.addListener(ModCurios.ICURIOS::onClientSetup);
    }

    public static Identifier of(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    public static void registerPayload(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        NetworkRegistrar.register(registrar, AnvilCraftDogePlus.MOD_ID);
    }
}
