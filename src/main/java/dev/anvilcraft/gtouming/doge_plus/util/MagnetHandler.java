package dev.anvilcraft.gtouming.doge_plus.util;

import dev.anvilcraft.gtouming.doge_plus.init.ModDataComponentTypes;
import dev.anvilcraft.gtouming.doge_plus.init.ModItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.AnvilBlock;

import javax.annotation.Nullable;

public class MagnetHandler {
    public static boolean hasAnvil(ItemStack stack) {
        Identifier resourceLocation = stack.get(ModDataComponentTypes.MAGNET_HAS_ANVIL);
        if (resourceLocation == null) return false;
        return getAnvil(resourceLocation) != null;
    }

    @Nullable
    public static AnvilBlock getAnvil(Identifier location) {
        if (BuiltInRegistries.BLOCK.getValue(location) instanceof AnvilBlock anvil) return anvil;
        return null;
    }

    @Nullable
    public static Identifier getAnvilId(ItemStack stack) {
        return stack.get(ModDataComponentTypes.MAGNET_HAS_ANVIL);
    }

    public static void clearAnvilId(ItemStack stack) {
        stack.set(ModDataComponentTypes.MAGNET_HAS_ANVIL, null);
    }

    public static void setAnvil(ItemStack stack, Identifier location) {
        stack.set(ModDataComponentTypes.MAGNET_HAS_ANVIL, location);
    }

    public static boolean isMagnet(ItemStack stack) {
        return stack.is(ModItems.DOGE_MAGNET.get());
    }
}
