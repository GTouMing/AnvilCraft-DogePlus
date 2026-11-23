package dev.anvilcraft.gtouming.doge_plus.util;

import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/**
 * 按类型查询配方的辅助方法。
 *
 * <p>26.1 的 {@link RecipeManager} 不再提供 {@code getAllRecipesFor}，只能取全部配方后按类型过滤。
 * 客户端只有同步过来的配方子集（{@code RecipeAccess} 不含该能力），因此这里在客户端返回空表。</p>
 */
public final class RecipeLookup {

    private RecipeLookup() {
    }

    @SuppressWarnings("unchecked")
    public static <T extends Recipe<?>> List<RecipeHolder<T>> allOfType(Level level, RecipeType<T> type) {
        List<RecipeHolder<T>> result = new ArrayList<>();
        if (!(level.recipeAccess() instanceof RecipeManager manager)) return result;
        for (RecipeHolder<?> holder : manager.getRecipes()) {
            if (holder.value().getType() == type) {
                result.add((RecipeHolder<T>) holder);
            }
        }
        return result;
    }
}
