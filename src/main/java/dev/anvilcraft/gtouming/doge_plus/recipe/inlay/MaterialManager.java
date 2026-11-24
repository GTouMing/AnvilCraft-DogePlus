package dev.anvilcraft.gtouming.doge_plus.recipe.inlay;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.anvilcraft.gtouming.doge_plus.AnvilCraftDogePlus;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

import javax.annotation.Nullable;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 材料数据管理器：数据驱动地加载 {@code data/<ns>/material/} 文件夹，并以**文件名作键**。
 *
 * <ul>
 *   <li>{@code material/inlays/<材料>.json}：定义材料物品拥有哪些镶嵌性质（{@link InlayMaterial}）。</li>
 *   <li>{@code material/bases/<基材>.json}：定义基材（物品/方块）的镶孔数（{@link BaseMaterial}）。</li>
 * </ul>
 *
 * <p>键为「文件名」对应的 {@link Identifier}（如 {@code inlays/doge_steel_ingot} 的键为
 * {@code anvilcraft_doge_plus:doge_steel_ingot}），镶嵌配方通过该键查询材料/基材定义，
 * 值（属性 / 镶孔数）即为配方行为的依据。</p>
 */
public class MaterialManager extends SimplePreparableReloadListener<Map<Identifier, JsonElement>> {

    public static final MaterialManager INSTANCE = new MaterialManager();

    /** 未定义镶孔数据时的默认镶孔数。 */
    public static final int DEFAULT_SOCKETS = 1;

    /** 材料定义表：文件名键 → 材料定义（含 Ingredient 与性质）。 */
    private static final Map<Identifier, InlayMaterial> INLAYS = new HashMap<>();
    /** 基材定义表：文件名键 → 基材定义（含 Ingredient 与镶孔数）。 */
    private static final Map<Identifier, BaseMaterial> BASES = new HashMap<>();

    /** 26.1 的列表器按目录分派，这里两种定义同属一个目录、按路径前缀区分。 */
    private static final FileToIdConverter LISTER = FileToIdConverter.json("material");

    private MaterialManager() {
    }

    @Override
    protected Map<Identifier, JsonElement> prepare(ResourceManager manager, ProfilerFiller profiler) {
        Map<Identifier, JsonElement> result = new HashMap<>();
        for (Map.Entry<Identifier, Resource> entry : LISTER.listMatchingResources(manager).entrySet()) {
            Identifier id = LISTER.fileToId(entry.getKey());
            try (Reader reader = entry.getValue().openAsReader()) {
                result.put(id, JsonParser.parseReader(reader));
            } catch (Exception e) {
                AnvilCraftDogePlus.LOGGER.error("Failed to read inlay data {}: {}", id, e.getMessage());
            }
        }
        return result;
    }

    @Override
    protected void apply(
            Map<Identifier, JsonElement> map,
            ResourceManager resourceManager,
            ProfilerFiller profiler) {
        INLAYS.clear();
        BASES.clear();
        // 必须用「带数据包标签」的 RegistryAccess：Ingredient 解析标签（"#c:tools"）时
        // 要从 item 注册表里查标签内容。BuiltInRegistries.REGISTRY 只有注册条目、
        // 没有数据包加载的标签，用它解析会报 Missing tag。
        var registryOps = RegistryOps.create(JsonOps.INSTANCE, registryAccess());
        for (Map.Entry<Identifier, JsonElement> entry : map.entrySet()) {
            Identifier file = entry.getKey();
            String path = file.getPath();
            try {
                if (path.startsWith("inlay/")) {
                    InlayMaterial material = InlayMaterial.CODEC.codec()
                            .parse(registryOps, entry.getValue())
                            .getOrThrow();
                    INLAYS.put(file.withPath(path.substring("inlay/".length())), material);
                } else if (path.startsWith("base/")) {
                    BaseMaterial base = BaseMaterial.CODEC.codec()
                            .parse(registryOps, entry.getValue())
                            .getOrThrow();
                    BASES.put(file.withPath(path.substring("base/".length())), base);
                }
            } catch (Exception e) {
                AnvilCraftDogePlus.LOGGER.error("Failed to load inlay data {}: {}", file, e.getMessage());
            }
        }
    }

    /**
     * 取当前可用、且包含数据包标签的注册表视图。
     *
     * <p>优先取正在运行的服务端（含数据包加载的标签）；客户端连接服务器时取
     * 客户端侧注册表；都没有时退回静态内置注册表（此时解析标签会失败，但不至于崩溃）。</p>
     */
    private static RegistryAccess registryAccess() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) return server.registryAccess();
        if (FMLEnvironment.getDist().isClient()) {
            return ClientRegistries.registryAccess();
        }
        return RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    /** 客户端侧注册表访问（单独持有，避免服务端加载到客户端专用类）。 */
    private static final class ClientRegistries {
        private static RegistryAccess registryAccess() {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            return level != null
                    ? level.registryAccess()
                    : RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        }
    }

    /**
     * 查询物品堆是否属于镶嵌材料；非材料返回 null。
     * 匹配规则：优先匹配物品，然后匹配标签。
     *
     * <p>同一物品可能命中多个定义。此处优先返回**真正带性质**的定义，避免行为随
     * {@link java.util.HashMap} 的迭代顺序摇摆（否则镶嵌材料可能被解析成无属性版本）。</p>
     */
    @Nullable
    public static InlayMaterial getInlayMaterial(ItemStack stack) {
        InlayMaterial fallback = null;
        for (InlayMaterial material : INLAYS.values()) {
            if (!material.ingredient().test(stack)) continue;
            if (!material.properties().isEmpty()) return material;
            if (fallback == null) fallback = material;
        }
        return fallback;
    }

    /** 基材是否定义了镶孔数据（用于 tooltip 显示空镶孔）。 */
    public static boolean hasSocket(ItemStack baseStack) {
        for (BaseMaterial base : BASES.values()) {
            if (base.ingredient().test(baseStack)) {
                return true;
            }
        }
        return false;
    }

    /** 两个物品是否属于同一个基材定义（配方过滤按基材匹配时用）。 */
    public static boolean hasSameBase(ItemStack a, ItemStack b) {
        if (a.isEmpty() || b.isEmpty()) return false;
        for (BaseMaterial base : BASES.values()) {
            if (base.ingredient().test(a) && base.ingredient().test(b)) {
                return true;
            }
        }
        return false;
    }

    /** 查询基材的镶孔数；无定义时返回 {@link #DEFAULT_SOCKETS}。 */
    public static int getSocketCount(ItemStack baseStack) {
        for (BaseMaterial base : BASES.values()) {
            if (base.ingredient().test(baseStack)) {
                return base.sockets();
            }
        }
        return DEFAULT_SOCKETS;
    }

    /** 按材料定义文件名查询（键：{@code anvilcraft_doge_plus:doge_steel_ingot}）；未定义返回 null。 */
    @Nullable
    public static InlayMaterial getInlayMaterial(Identifier fileKey) {
        return INLAYS.get(fileKey);
    }

    /**
     * 携带给定任一属性的材料物品（去重，按物品 id 排序）。
     *
     * <p>供按属性匹配的 ingredient（{@link InlayPropertyIngredient}）枚举候选物品。
     * {@link #INLAYS} 是 {@link HashMap}，迭代顺序不稳定，这里排序后返回，
     * 保证服务端与客户端拿到同一份列表，避免展示顺序随加载顺序漂移。</p>
     */
    public static List<Item> itemsWithAnyOf(Collection<InlayProperty> properties) {
        Set<Item> items = new HashSet<>();
        for (InlayMaterial material : INLAYS.values()) {
            if (material.properties().stream().noneMatch(properties::contains)) continue;
            material.ingredient().items()
                    .map(holder -> holder.value())
                    .forEach(items::add);
        }
        return items.stream()
                .sorted(Comparator.comparing(item -> BuiltInRegistries.ITEM.getKey(item).toString()))
                .toList();
    }

    /** 按基材定义文件名查询（键：{@code anvilcraft_doge_plus:anvil}）；未定义返回 null。 */
    @Nullable
    public static BaseMaterial getBaseMaterial(Identifier fileKey) {
        return BASES.get(fileKey);
    }

    /**
     * 基材镶孔定义：优先解析数据组件格式，其次解析普通物品/标签格式。
     * JSON 格式：
     *   - 数据组件：{"ingredient": {"type": "neoforge:data_component", "items": [{"item": "minecraft:potion"}], "components": {"minecraft:potion_contents": {}}, "strict": false}, "sockets": 1}
     *   - 普通物品：{"ingredient": {"item": "minecraft:stone"}, "sockets": 3}
     *   - 物品数组：{"ingredient": [{"item": "minecraft:stone"}, {"item": "minecraft:granite"}], "sockets": 2}
     *   - 标签：{"ingredient": {"tag": "minecraft:planks"}, "sockets": 2}
     */
    public record BaseMaterial(Ingredient ingredient, int sockets) {
        public static final MapCodec<BaseMaterial> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Ingredient.CODEC.fieldOf("ingredient").forGetter(BaseMaterial::ingredient),
                ExtraCodecs.POSITIVE_INT.fieldOf("sockets").forGetter(BaseMaterial::sockets)
        ).apply(instance, BaseMaterial::new));
    }

    /**
     * 材料定义：优先解析数据组件格式，其次解析普通物品/标签格式。
     * JSON 格式：
     *   - 数据组件：{"ingredient": {"type": "neoforge:data_component", "items": [{"item": "minecraft:potion"}], "components": {"minecraft:potion_contents": {"potion": "minecraft:strength"}}, "strict": false}, "attributes": ["effect"]}
     *   - 普通物品：{"ingredient": {"item": "minecraft:diamond"}, "attributes": ["attack", "defense"]}
     *   - 物品数组：{"ingredient": [{"item": "minecraft:diamond"}, {"item": "minecraft:emerald"}], "attributes": ["defense"]}
     *   - 标签：{"ingredient": {"tag": "minecraft:logs"}, "attributes": ["life"]}
     */
    public record InlayMaterial(Ingredient ingredient, HashSet<InlayProperty> properties) {
        public static final MapCodec<InlayMaterial> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Ingredient.CODEC.fieldOf("ingredient").forGetter(InlayMaterial::ingredient),
                InlayProperty.CODEC.listOf().flatXmap(
                        list -> DataResult.success(new HashSet<>(list)),
                        set -> DataResult.success(new ArrayList<>(set))
                ).fieldOf("attributes").forGetter(InlayMaterial::properties)
        ).apply(instance, InlayMaterial::new));
    }
}