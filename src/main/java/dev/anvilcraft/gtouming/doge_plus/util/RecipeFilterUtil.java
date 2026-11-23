package dev.anvilcraft.gtouming.doge_plus.util;

import dev.anvilcraft.gtouming.doge_plus.block.entity.InlayCraftingTableBlockEntity;
import dev.anvilcraft.gtouming.doge_plus.block.entity.InlayTableBlockEntity;
import dev.anvilcraft.gtouming.doge_plus.data.InlayEntry;
import dev.anvilcraft.gtouming.doge_plus.init.ModRecipeTypes;
import dev.anvilcraft.gtouming.doge_plus.recipe.inlay.InlayRecipe;
import dev.anvilcraft.gtouming.doge_plus.recipe.inlay.MaterialManager;
import dev.anvilcraft.gtouming.doge_plus.recipe.inlay_crafting.InlayCraftingRecipe;
import dev.anvilcraft.gtouming.doge_plus.recipe.inlay_crafting.InlayMatcher;
import dev.anvilcraft.gtouming.doge_plus.recipe.inlay_crafting.InlayOutput;
import dev.dubhe.anvilcraft.init.item.ModItems;
import dev.dubhe.anvilcraft.item.property.component.FilterContent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * 镶嵌台 / 镶合台「配方过滤」的推导与槽位接受判定。
 *
 * <p>方块实体只存一个副手设定的过滤物品（{@code recipeFilter}），这里把该物品解释成配方约束：</p>
 * <ul>
 *   <li><b>镶嵌台</b>：过滤物品是基材（可带已有镶嵌）。基材槽要求同一基材定义；材料槽在基材已带镶嵌时
 *       只接受现有镶嵌物品，否则接受该基材全部配方中的材料。</li>
 *   <li><b>镶合台</b>：过滤物品是目标产物。基材槽只接受能产出该物品的镶合配方所需的完整基材。</li>
 *   <li>若过滤物品是 {@code anvilcraft:filter}，两个槽都直接交给 {@link FilterContent#filter} 按过滤器内容判定。</li>
 * </ul>
 */
public final class RecipeFilterUtil {

    private RecipeFilterUtil() {
    }

    /**
     * 26.1 的 RecipeManager 不再提供 getAllRecipesFor，改为取全部配方后按类型过滤。
     */
    @SuppressWarnings("unchecked")
    private static <T extends Recipe<?>> java.util.List<RecipeHolder<T>> recipesOfType(
            Level level, RecipeType<T> type) {
        java.util.List<RecipeHolder<T>> result = new java.util.ArrayList<>();
        // 客户端只有同步过来的配方子集；按类型全量查询只在服务端可用。
        if (!(level.recipeAccess() instanceof RecipeManager manager)) return result;
        for (RecipeHolder<?> holder : manager.getRecipes()) {
            if (holder.value().getType() == type) {
                result.add((RecipeHolder<T>) holder);
            }
        }
        return result;
    }

    /** 是否为 AnvilCraft 的过滤器物品。 */
    public static boolean isFilterItem(ItemStack stack) {
        return stack.is(ModItems.FILTER);
    }

    // ==================== 运行时接受判定 ====================

    /** 镶嵌台某槽位是否接受该物品。{@code filter} 为空表示不过滤。 */
    public static boolean acceptsInlayTable(int slot, ItemStack filter, ItemStack stack, @Nullable Level level) {
        if (filter.isEmpty()) return true;
        if (stack.isEmpty()) return false;

        if (slot == InlayTableBlockEntity.SLOT_BASE) {
            // 基材槽始终要求有镶孔（过滤器物品也不能把普通物品放进基材槽）。
            if (!MaterialManager.hasSocket(stack)) return false;
            return isFilterItem(filter)
                    ? FilterContent.filter(filter, stack, false)
                    : MaterialManager.hasSameBase(filter, stack);
        }
        if (slot == InlayTableBlockEntity.SLOT_MATERIAL) {
            return isFilterItem(filter)
                    ? FilterContent.filter(filter, stack, false)
                    : acceptsInlayMaterial(filter, stack, level);
        }
        return false;
    }

    /** 镶合台基材槽是否接受该物品。{@code filter} 为空表示不过滤。 */
    public static boolean acceptsCraftingTable(ItemStack filter, ItemStack stack, @Nullable Level level) {
        if (stack.isEmpty()) return false;
        boolean socketed = MaterialManager.hasSocket(stack);
        if (filter.isEmpty()) return socketed || isCraftingBase(stack, level);
        if (isFilterItem(filter)) {
            return FilterContent.filter(filter, stack, false) && (socketed || isCraftingBase(stack, level));
        }
        if (level == null || level.isClientSide()) return true;
        return matchesRecipeProducing(filter, stack, level);
    }

    /** 该物品是否任意镶合配方的基材（数据包可定义未列入 material/base 的基材）。 */
    private static boolean isCraftingBase(ItemStack stack, @Nullable Level level) {
        if (level == null) return false;
        for (RecipeHolder<InlayCraftingRecipe> holder : recipesOfType(level, ModRecipeTypes.INLAY_CRAFTING_TYPE.get())) {
            if (holder.value().getBaseItem() == stack.getItem()) return true;
        }
        return false;
    }

    /**
     * 镶合台材料槽数量：基材为空时固定 0，确保基材先入槽；有基材后按剩余空镶孔开放，
     * 有目标产物过滤时再受「该配方还缺的镶孔数」限制。
     */
    public static int craftingTableMaterialSlotCount(ItemStack filter, ItemStack base, @Nullable Level level) {
        if (base.isEmpty()) return 0;

        int sockets = MaterialManager.getSocketCount(base);
        int filled = filledSockets(base);
        int remaining = Math.min(
                Math.max(0, sockets - filled),
                InlayCraftingTableBlockEntity.MATERIAL_SLOTS);
        if (filter.isEmpty() || isFilterItem(filter) || level == null) return remaining;

        int max = 0;
        for (RecipeHolder<InlayCraftingRecipe> holder : recipesOfType(level, ModRecipeTypes.INLAY_CRAFTING_TYPE.get())) {
            InlayCraftingRecipe recipe = holder.value();
            if (!produces(recipe, filter)) continue;
            if (recipe.getBaseItem() != base.getItem()) continue;
            int missing = Math.max(0, recipe.inlays().size() - filled);
            max = Math.max(max, Math.min(remaining, missing));
        }
        return max;
    }

    /** 基材上已填入的镶孔数量（空占位不计）。 */
    private static int filledSockets(ItemStack base) {
        int filled = 0;
        for (InlayEntry entry : InlayUtil.getInlays(base)) {
            if (!entry.isEmpty()) filled++;
        }
        return filled;
    }

    /**
     * 镶合台第 {@code materialIndex} 个材料槽是否接受该物品。
     *
     * @param base          当前基材槽物品；空栈表示尚未放入
     * @param materialIndex 材料槽序号（0 起）
     */
    public static boolean acceptsCraftingTableMaterial(
            ItemStack filter, ItemStack base, int materialIndex, ItemStack stack, @Nullable Level level) {
        if (stack.isEmpty() || materialIndex < 0
                || materialIndex >= InlayCraftingTableBlockEntity.MATERIAL_SLOTS) {
            return false;
        }
        if (materialIndex >= craftingTableMaterialSlotCount(filter, base, level)) return false;
        if (isFilterItem(filter)) return FilterContent.filter(filter, stack, false);
        // 客户端拿不到完整配方表，放行以避免误拒；服务端权威。
        if (level == null || level.isClientSide()) return true;

        if (filter.isEmpty()) {
            if (base.isEmpty()) return true;
            return matchesAnyCraftingRecipeMaterial(base, stack, level);
        }

        for (RecipeHolder<InlayCraftingRecipe> holder : recipesOfType(level, ModRecipeTypes.INLAY_CRAFTING_TYPE.get())) {
            InlayCraftingRecipe recipe = holder.value();
            if (!produces(recipe, filter)) continue;
            if (!base.isEmpty() && recipe.getBaseItem() != base.getItem()) continue;
            if (materialIndex >= recipe.inlays().size()) continue;
            if (recipe.inlays().get(materialIndex).testMaterial(stack)) return true;
        }
        return false;
    }

    /**
     * 自动化插入用：基材尚未到达时也允许先把材料放进材料槽，避免 AE 样板供应器
     * 在模拟/批量插入时因插入顺序不同而整批失败。玩家右键仍走
     * {@link #acceptsCraftingTableMaterial}，保持基材优先。
     */
    public static boolean acceptsCraftingTableMaterialForInsertion(
            ItemStack filter, ItemStack base, int materialIndex, ItemStack stack, @Nullable Level level) {
        if (stack.isEmpty() || materialIndex < 0
                || materialIndex >= InlayCraftingTableBlockEntity.MATERIAL_SLOTS) {
            return false;
        }
        if (!base.isEmpty()) {
            return acceptsCraftingTableMaterial(filter, base, materialIndex, stack, level);
        }
        if (filter.isEmpty()) {
            // 无基材时只让真正的镶合材料先暂存，避免把空心磁铁块之类的基材塞进材料槽。
            if (level == null || level.isClientSide()) return true;
            return isAnyCraftingMaterial(stack, level);
        }
        if (isFilterItem(filter)) return FilterContent.filter(filter, stack, false);
        if (level == null || level.isClientSide()) return true;

        for (RecipeHolder<InlayCraftingRecipe> holder : recipesOfType(level, ModRecipeTypes.INLAY_CRAFTING_TYPE.get())) {
            InlayCraftingRecipe recipe = holder.value();
            if (!produces(recipe, filter)) continue;
            if (materialIndex >= recipe.inlays().size()) continue;
            if (recipe.inlays().get(materialIndex).testMaterial(stack)) return true;
        }
        return false;
    }

    /** 该物品是否出现在任意镶合配方的材料要求中（不限定基材）。 */
    private static boolean isAnyCraftingMaterial(ItemStack stack, Level level) {
        for (RecipeHolder<InlayCraftingRecipe> holder : recipesOfType(level, ModRecipeTypes.INLAY_CRAFTING_TYPE.get())) {
            for (InlayMatcher matcher : holder.value().inlays()) {
                if (matcher.testMaterial(stack)) return true;
            }
        }
        return false;
    }

    private static boolean matchesAnyCraftingRecipeMaterial(ItemStack base, ItemStack stack, Level level) {
        for (RecipeHolder<InlayCraftingRecipe> holder : recipesOfType(level, ModRecipeTypes.INLAY_CRAFTING_TYPE.get())) {
            InlayCraftingRecipe recipe = holder.value();
            if (recipe.getBaseItem() != base.getItem()) continue;
            for (InlayMatcher matcher : recipe.inlays()) {
                if (matcher.testMaterial(stack)) return true;
            }
        }
        return false;
    }

    private static boolean acceptsInlayMaterial(ItemStack filterBase, ItemStack stack, @Nullable Level level) {
        // 副手是已镶基材：只接受基材上已有的镶嵌物品。
        boolean hasInlay = false;
        for (InlayEntry entry : InlayUtil.getInlays(filterBase)) {
            if (entry.isEmpty()) continue;
            hasInlay = true;
            if (ItemStack.isSameItem(entry.toItemStack(), stack)) return true;
        }
        if (hasInlay) return false;

        // 客户端拿不到完整配方表，放行以避免误拒；服务端权威。
        if (level == null || level.isClientSide()) return true;

        boolean resolved = false;
        for (RecipeHolder<InlayRecipe> holder : recipesOfType(level, ModRecipeTypes.INLAY_TYPE.get())) {
            InlayRecipe recipe = holder.value();
            MaterialManager.BaseMaterial baseMaterial = recipe.getBaseMaterial();
            if (baseMaterial == null || !baseMaterial.ingredient().test(filterBase)) continue;
            resolved = true;
            MaterialManager.InlayMaterial inlayMaterial = recipe.getInlayMaterial();
            if (inlayMaterial != null && inlayMaterial.ingredient().test(stack)) return true;
        }
        // 静默镶嵌已迁到镶合台：这里只按显式镶嵌配方放行。
        // 一条配方都解析不到时不锁死：放行（设定时已做合法性校验）。
        return !resolved;
    }

    private static boolean matchesRecipeProducing(ItemStack output, ItemStack stack, Level level) {
        for (RecipeHolder<InlayCraftingRecipe> holder : recipesOfType(level, ModRecipeTypes.INLAY_CRAFTING_TYPE.get())) {
            InlayCraftingRecipe recipe = holder.value();
            // 重构后基材入槽时可能尚未镶满，只校验「配方基材物品」。
            if (produces(recipe, output) && recipe.getBaseItem() == stack.getItem()) return true;
        }
        return false;
    }

    public static boolean produces(InlayCraftingRecipe recipe, ItemStack output) {
        for (InlayOutput result : recipe.results()) {
            if (result instanceof InlayOutput.Fixed fixed && fixed.item() == output.getItem()) {
                return true;
            }
        }
        return false;
    }

    // ==================== 设定时的合法性 ====================

    /** 镶嵌台过滤是否可以设定：空（清除）/ 过滤器物品恒可；普通物品须是能解析出配方的基材。 */
    public static boolean canSetInlayTableFilter(ItemStack filter, Level level) {
        if (filter.isEmpty() || isFilterItem(filter)) return true;
        if (!MaterialManager.hasSocket(filter)) return false;
        // 已镶基材：直接可以约束材料槽
        for (InlayEntry entry : InlayUtil.getInlays(filter)) {
            if (!entry.isEmpty()) return true;
        }
        for (RecipeHolder<InlayRecipe> holder : recipesOfType(level, ModRecipeTypes.INLAY_TYPE.get())) {
            MaterialManager.BaseMaterial base = holder.value().getBaseMaterial();
            if (base != null && base.ingredient().test(filter)) return true;
        }
        for (RecipeHolder<InlayCraftingRecipe> holder : recipesOfType(level, ModRecipeTypes.INLAY_CRAFTING_TYPE.get())) {
            if (filter.is(holder.value().getBaseItem())) return true;
        }
        return false;
    }

    /** 镶合台过滤是否可以设定：空（清除）/ 过滤器物品恒可；普通物品须是某条镶合配方的目标产物。 */
    public static boolean canSetCraftingTableFilter(ItemStack filter, Level level) {
        if (filter.isEmpty() || isFilterItem(filter)) return true;
        for (RecipeHolder<InlayCraftingRecipe> holder : recipesOfType(level, ModRecipeTypes.INLAY_CRAFTING_TYPE.get())) {
            if (produces(holder.value(), filter)) return true;
        }
        return false;
    }
}
