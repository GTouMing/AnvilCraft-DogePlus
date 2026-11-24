package dev.anvilcraft.gtouming.doge_plus.datagen.material;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.anvilcraft.gtouming.doge_plus.AnvilCraftDogePlus;
import dev.anvilcraft.gtouming.doge_plus.recipe.inlay.InlayProperty;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.List;

/**
 * 材料（material）定义构建器。
 *
 * <p>{@code ingredient} 字段本身就是一个 vanilla {@code Ingredient} 的 JSON 表达，
 * 这里仿照其设计把「匹配条件」建模为可级联的 builder 方法：</p>
 * <ul>
 *   <li>{@link #name(String)}：文件键（{@code material/base|<inlay>/<name>.json}）；</li>
 *   <li>{@link #item(ItemLike)} / {@link #tag(TagKey)} / {@link #blockTag(TagKey)} /
 *       {@link #dataComponent(ItemLike, JsonObject)}：
 *       依次追加匹配条件（可多个，对应 ingredient 数组的多个元素）；</li>
 *   <li>{@link #sockets(int)} / {@link #attributes(String...)}：基材镶孔数 / 材料属性；</li>
 *   <li>{@link #buildBase()} / {@link #buildInlay()}：校验并关闭构造器。</li>
 * </ul>
 *
 * <p>物品/标签统一以对象引用（{@link ItemLike} / {@link TagKey}）传入，内部经注册表解析为
 * id 字符串，编译期即可追踪条目改名，避免手写字面量拼错。方块条目（{@code BlockEntry} 等
 * 实现了 {@link ItemLike}）会经 {@code Block.asItem()} 关联到其同名物品。</p>
 *
 * <p>产出 JSON 与原手写文件逐字等价（含 effect 药水系列的多条件数组）。</p>
 */
public class MaterialBuilder {

    private String name;
    private final List<JsonElement> conditions = new ArrayList<>();
    private int sockets = -1;
    private final List<String> attributes = new ArrayList<>();

    private MaterialBuilder() {
    }

    /** 打开一个材料构建器。 */
    public static MaterialBuilder builder() {
        return new MaterialBuilder();
    }

    /** 定义文件键（{@code material/<base|inlay>/<name>.json}，不含 {@code .json}）。 */
    public MaterialBuilder name(String name) {
        this.name = name;
        return this;
    }

    /**
     * 追加一条「匹配某物品」条件。
     *
     * @param item 物品/方块条目（vanilla {@code Items.XXX}、Registrum {@code ItemEntry}/{@code BlockEntry}
     *             或 AnvilCraft 的 entry 常量均实现 {@link ItemLike}）；方块会自动关联其同名物品
     */
    public MaterialBuilder item(ItemLike item) {
        Identifier id = BuiltInRegistries.ITEM.getKey(item.asItem());
        if (id.equals(BuiltInRegistries.ITEM.getDefaultKey())) {
            throw new IllegalArgumentException("Item " + item + " is not registered in the item registry");
        }
        // 26.1 的 Ingredient 基于 HolderSet：单个物品直接写 id 字符串，
        // 旧的 {"item": "id"} 对象格式已不被接受。
        this.conditions.add(new JsonPrimitive(id.toString()));
        return this;
    }

    /**
     * 追加一条「匹配某物品标签」条件。
     *
     * <p>26.1 的 Ingredient 基于 HolderSet，标签写成 {@code "#namespace:path"} 字符串；
     * 旧的 {@code {"tag": "..."}} 对象形式已不被接受。</p>
     *
     * @param tag 标签键；路径型子标签（如 {@code c:tools/melee_weapon}）由 {@link TagKey} 的
     *            location 天然表达，无需额外建模
     */
    public MaterialBuilder tag(TagKey<?> tag) {
        Identifier id = tag.location();
        this.conditions.add(new JsonPrimitive("#" + id));
        return this;
    }

    /**
     * 追加一条「匹配某方块标签下各方块物品」条件（NeoForge 扩展 ingredient 格式
     * {@code neoforge:block_tag}）。
     *
     * <p>用于只有方块标签、没有对应物品标签的场合（如 {@code minecraft:pressure_plates}，
     * 前置模组也往这个方块标签里加自己的压力板）。匹配时按方块的同名物品判定，
     * 因此压力板这类「方块 + 同名物品」能正常命中。</p>
     *
     * <p>26.1 起自定义 ingredient 的判别字段是 {@code neoforge:ingredient_type}，
     * 不再是 {@code type}。</p>
     */
    public MaterialBuilder blockTag(TagKey<Block> tag) {
        JsonObject condition = new JsonObject();
        condition.addProperty("neoforge:ingredient_type", "neoforge:block_tag");
        condition.addProperty("tag", tag.location().toString());
        this.conditions.add(condition);
        return this;
    }

    /**
     * 追加一条「匹配带数据组件的物品」条件（NeoForge 扩展 ingredient 格式）。
     *
     * @param item      物品条目（见 {@link #item(ItemLike)}）
     * @param components 组件内容（如 {@code {"minecraft:potion_contents": {"potion": "minecraft:water"}}}）
     */
    public MaterialBuilder dataComponent(ItemLike item, JsonObject components) {
        Identifier id = BuiltInRegistries.ITEM.getKey(item.asItem());
        if (id.equals(BuiltInRegistries.ITEM.getDefaultKey())) {
            throw new IllegalArgumentException("Item " + item + " is not registered in the item registry");
        }
        JsonObject condition = new JsonObject();
        condition.addProperty("neoforge:ingredient_type", "neoforge:components");
        JsonArray items = new JsonArray();
        items.add(id.toString());
        condition.add("items", items);
        condition.add("components", components);
        this.conditions.add(condition);
        return this;
    }

    /** 设置基材镶孔数。 */
    public MaterialBuilder sockets(int sockets) {
        this.sockets = sockets;
        return this;
    }

    /** 追加材料属性（可多个）。 */
    public MaterialBuilder attributes(String... attributes) {
        this.attributes.addAll(List.of(attributes));
        return this;
    }

    /**
     * 追加材料属性（可多个），以性质对象引用。
     *
     * <p>与 {@link #attributes(String...)} 序列化格式一致：本模组命名空间下的性质写出
     * 裸路径（{@code "fire_proof"}），其它命名空间写出完整 ID（{@code ns:path}），
     * 与 {@link InlayProperty#CODEC} 的解析规则（裸串按本模组命名空间解析）互逆。</p>
     */
    public MaterialBuilder attributes(InlayProperty... properties) {
        for (InlayProperty property : properties) {
            Identifier id = property.id();
            this.attributes.add(id.getNamespace().equals(AnvilCraftDogePlus.MOD_ID) ? id.getPath() : id.toString());
        }
        return this;
    }

    /** 关闭构造器，产出基材定义。 */
    public BaseMaterialData buildBase() {
        if (name == null) {
            throw new IllegalStateException("Base material name must not be null");
        }
        if (conditions.isEmpty()) {
            throw new IllegalStateException("Base material '" + name + "' must have at least one ingredient condition");
        }
        if (sockets <= 0) {
            throw new IllegalStateException("Base material '" + name + "' must have positive sockets");
        }
        return new BaseMaterialData(name, sockets, ingredient());
    }

    /**
     * 关闭构造器，产出镶嵌材料定义。
     *
     * <p>允许属性为空：锻造材料 / 珠宝复制材料等只需被镶入参与合成、不需要赋予任何性质，
     * 定义文件写出 {@code "attributes": []}。</p>
     */
    public InlayMaterialData buildInlay() {
        if (name == null) {
            throw new IllegalStateException("Inlay material name must not be null");
        }
        if (conditions.isEmpty()) {
            throw new IllegalStateException("Inlay material '" + name + "' must have at least one ingredient condition");
        }
        return new InlayMaterialData(name, ingredient(), attributes.toArray(String[]::new));
    }

    /**
     * 组装 {@code ingredient} 字段。
     *
     * <p>26.1 的 {@code Ingredient} 是「HolderSet ↔ 自定义 ingredient」的 xor 联合，
     * 且顶层只接受两种形态：</p>
     * <ul>
     *   <li>裸字符串：物品 id 或标签（{@code "minecraft:stone"}、{@code "#c:tools"}）；</li>
     *   <li>单个对象：自定义类型，判别字段为 {@code neoforge:ingredient_type}。</li>
     * </ul>
     *
     * <p>数组形式（包括单元素数组）已不再被接受。因此：</p>
     * <ul>
     *   <li>只有一条条件 → 直接输出该条件；</li>
     *   <li>多条条件 → 输出 {@code neoforge:compound}，由 {@code children} 承载。</li>
     * </ul>
     */
    private JsonElement ingredient() {
        if (conditions.size() == 1) {
            return conditions.get(0);
        }

        JsonObject compound = new JsonObject();
        compound.addProperty("neoforge:ingredient_type", "neoforge:compound");
        JsonArray children = new JsonArray();
        for (JsonElement condition : conditions) {
            children.add(condition);
        }
        compound.add("children", children);
        return compound;
    }
}
