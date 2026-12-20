package dev.anvilcraft.gtouming.doge_plus.data;

import com.mojang.serialization.Codec;
import dev.anvilcraft.gtouming.doge_plus.AnvilCraftDogePlus;
import dev.anvilcraft.gtouming.doge_plus.recipe.inlay.InlayProperty;
import dev.dubhe.anvilcraft.api.power.PowerGrid;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * 电网数据管理器 - 使用 SavedData。
 * 维护一个 InlayPowerProducer 集合，提供 add/remove 方法。
 */
public class PowerGridManager extends SavedData {

    /** 存档里的数据只引用静态注册表，用内置注册表构建的 provider 足够。 */
    private static final HolderLookup.Provider REGISTRIES =
            RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);

    private static final Codec<PowerGridManager> CODEC = CompoundTag.CODEC.xmap(
            tag -> load(tag, REGISTRIES),
            data -> data.save(new CompoundTag(), REGISTRIES));

    private static final SavedDataType<PowerGridManager> TYPE =
            new SavedDataType<>(AnvilCraftDogePlus.of("doge_plus_power_grid"), PowerGridManager::new, CODEC);

    /** 按 ServerLevel 对象身份缓存，避免热路径每次 new Factory + computeIfAbsent。 */
    private static final Map<ServerLevel, PowerGridManager> CACHE = new IdentityHashMap<>();

    /** 坐标打包值 -> 发电节点；与镶嵌表一样避开 BlockPos 哈希。 */
    private final Long2ObjectOpenHashMap<InlayPowerProducer> producers = new Long2ObjectOpenHashMap<>();
    /** 从存档读出、等待绑定到具体维度的坐标；SavedDataType 不再提供带 Level 的构造。 */
    private final List<BlockPos> pending = new ArrayList<>();
    @Nullable
    private Level level;

    public PowerGridManager() {
    }

    /** 绑定该存档所属维度，并恢复存档里待重建的发电节点。 */
    private void bind(ServerLevel server) {
        this.level = server;
        if (pending.isEmpty()) return;
        List<BlockPos> positions = List.copyOf(pending);
        pending.clear();
        for (BlockPos pos : positions) {
            add(pos, new InlayPowerProducer(server, pos));
        }
    }

    @Nullable
    public static PowerGridManager get(Level level) {
        if (!(level instanceof ServerLevel server)) return null;
        PowerGridManager cached = CACHE.get(server);
        if (cached != null) return cached;
        PowerGridManager manager = server.getDataStorage().computeIfAbsent(TYPE);
        manager.bind(server);
        CACHE.put(server, manager);
        return manager;
    }

    /** 世界卸载时释放该维度的缓存。 */
    public static void clear(ServerLevel level) {
        CACHE.remove(level);
    }

    /**
     * 添加发电节点 - 内部自动调用 PowerGrid.addComponent()。
     */
    public void add(BlockPos pos, InlayPowerProducer producer) {
        InlayPowerProducer previous = producers.put(pos.asLong(), producer);
        // 同一坐标换了节点：旧节点先从铁砧工艺电网移除，避免残留引用被继续调用。
        if (previous != null) {
            PowerGrid.removeComponent(previous);
        }
        // ⭐ 加入铁砧工艺电网
        if (!level.isClientSide()) {
            PowerGrid.addComponent(producer);
        }
        setDirty();
    }

    /**
     * 按方块当前镶嵌数据同步发电节点。
     *
     * <p>{@code BlockBehaviour.onPlace} 早于 {@code BlockItemMixin} 写入镶嵌数据，
     * 因此放置路径必须在写入后再调用一次本方法；同时它也负责清掉同一坐标上
     * 已经不携带发电属性的旧节点。</p>
     */
    public static void addIfGenerator(Level level, BlockPos pos) {
        PowerGridManager manager = get(level);
        if (manager == null) return;

        if (!BlockInlayManager.hasProperty(level, pos, InlayProperty.GENERATOR)) {
            manager.remove(pos);
            return;
        }
        // 同一坐标的镶嵌数据未变时复用；数据变了则替换，让旧的异步入队项因快照失效被跳过。
        InlayPowerProducer existing = manager.get(pos);
        if (existing != null && existing.isCurrent()) return;
        manager.add(pos, new InlayPowerProducer(level, pos));
    }

    /**
     * 移除发电节点 - 内部自动调用 PowerGrid.removeComponent()。
     */
    public void remove(BlockPos pos) {
        InlayPowerProducer producer = producers.remove(pos.asLong());
        if (producer != null) {
            // ⭐ 从铁砧工艺电网移除
            PowerGrid.removeComponent(producer);
            setDirty();
        }
    }

    /**
     * 获取发电节点。
     */
    @Nullable
    public InlayPowerProducer get(BlockPos pos) {
        return producers.get(pos.asLong());
    }

    // ==================== 持久化 ====================
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Long2ObjectMap.Entry<InlayPowerProducer> entry : producers.long2ObjectEntrySet()) {
            CompoundTag entryTag = new CompoundTag();
            entryTag.putLong("pos", entry.getLongKey());
            list.add(entryTag);
        }
        tag.put("producers", list);
        return tag;
    }

    public static PowerGridManager load(CompoundTag tag, HolderLookup.Provider ignoredRegistries) {
        PowerGridManager manager = new PowerGridManager();
        ListTag list = tag.getListOrEmpty("producers");
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entryTag = list.getCompoundOrEmpty(i);
            manager.pending.add(BlockPos.of(entryTag.getLongOr("pos", 0L)));
        }
        return manager;
    }
}
