package dev.anvilcraft.gtouming.doge_plus.data;

import com.mojang.serialization.Codec;
import dev.anvilcraft.gtouming.doge_plus.AnvilCraftDogePlus;
import dev.anvilcraft.gtouming.doge_plus.network.BlockInlaySyncPacket;
import dev.anvilcraft.gtouming.doge_plus.recipe.inlay.InlayProperty;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.*;

/**
 * 方块级镶嵌数据管理器：记录「该坐标的方块镶嵌了什么材料」。
 *
 * <p>方块没有逐实例数据（BlockState 是共享单例），因此带镶嵌的方块物品放置成方块后，
 * 其镶嵌属性必须用外部映射记录。本类按维度存一份 {@link SavedData}：
 * 持久化到世界存档，跨区块重载与重启存活。</p>
 *
 * <p>键为方块坐标打包成的长整型（{@link BlockPos#asLong()}），值为镶嵌材料 ID 列表（与物品
 * {@code INLAY} 组件一致，支持多个性质叠加，如「磁性 + 永恒」）。用长整型键是为了让
 * {@link #get} 这条「每次红石查询都会走」的路径不再经过 {@code BlockPos} 的 hashCode / equals。
 * 所有方法在客户端（无维度数据）静默无效。</p>
 */
public class BlockInlayManager extends SavedData {

    private static final String DATA_NAME = "doge_plus_inlaid_blocks";

    private static final Identifier DATA_ID = AnvilCraftDogePlus.of("doge_plus_inlaid_blocks");

    /** 存档里的物品 / 方块都只引用静态注册表，用内置注册表构建的 provider 足够。 */
    private static final HolderLookup.Provider REGISTRIES =
            RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);

    /**
     * 26.1 的 SavedData 改为 Codec 驱动。
     *
     * <p>这里沿用原先的 NBT 结构：Codec 只是把 CompoundTag 原样透传给 {@link #load} / {@link #save}，
     * 存档格式与 1.21.1 保持一致。</p>
     */
    private static final Codec<BlockInlayManager> CODEC = CompoundTag.CODEC.xmap(
            tag -> BlockInlayManager.load(tag, REGISTRIES),
            manager -> manager.save(new CompoundTag(), REGISTRIES));

    private static final SavedDataType<BlockInlayManager> TYPE =
            new SavedDataType<>(DATA_ID, BlockInlayManager::new, CODEC);

    /** 按 ServerLevel 对象身份缓存，避免热路径每次 new Factory + computeIfAbsent。 */
    private static final Map<ServerLevel, BlockInlayManager> CACHE = new IdentityHashMap<>();

    private final Long2ObjectOpenHashMap<BlockInlays> INLAID_BLOCKS = new Long2ObjectOpenHashMap<>();

    /** 获取指定维度的管理数据；客户端或不可持久化维度返回 null。 */
    @Nullable
    public static BlockInlayManager get(BlockGetter level) {
        if (!(level instanceof ServerLevel server)) return null;
        BlockInlayManager cached = CACHE.get(server);
        if (cached != null) return cached;
        BlockInlayManager manager = server.getDataStorage().computeIfAbsent(TYPE);
        CACHE.put(server, manager);
        return manager;
    }

    /** 世界卸载时释放该维度的缓存。 */
    public static void clear(ServerLevel level) {
        CACHE.remove(level);
    }

    /** 该坐标是否携带指定镶嵌性质（任一镶嵌材料带该性质即视为携带）。 */
    public static boolean hasProperty(BlockGetter level, BlockPos pos, InlayProperty property) {
        BlockInlays bi = get(level, pos);
        for (InlayEntry entry : bi.inlays()) {
            for (Identifier propertyId : entry.attributes()) {
                // 必须用 equals：存档 / 网络同步里的属性 ID 是重新解析出来的新实例，
                // 引用比较只在「刚由材料定义构造」时偶然成立（重进世界后永恒 / 发电会失效）。
                if (property.id().equals(propertyId)) return true;
            }
        }
        return false;
    }

    public static BlockInlays get(BlockGetter level, BlockPos pos) {

        // 客户端：从客户端缓存获取
        if (level instanceof Level lv && lv.isClientSide()) {
            return ClientBlockInlayData.get(pos);
        }

        // 服务端：从管理器获取
        BlockInlayManager manager = get(level);
        return manager == null ? BlockInlays.nulls() : manager.INLAID_BLOCKS.getOrDefault(pos.asLong(), BlockInlays.nulls());
    }

    /** 记录坐标的镶嵌材料列表（覆盖旧值），并广播到客户端。 */
    public static void put(BlockGetter level, BlockPos pos, BlockInlays inlays) {
        BlockInlayManager manager = get(level);
        if (manager == null) return;
        manager.INLAID_BLOCKS.put(pos.asLong(), inlays);
        manager.setDirty();
        syncToClients((Level) level, pos, inlays);
        if (level instanceof Level lv) PowerGridManager.addIfGenerator(lv, pos);
    }

    /**
     * 该记录是否仍然属于给定方块。
     *
     * <p>方块与镶嵌数据分属区块 / {@code SavedData} 两个独立持久化源，服务器崩溃时可能只存下其中一个，
     * 于是出现「方块是空气但记录还在」或「记录指向别的方块」的不同步。这类记录不再代表任何真实情况，
     * 网络建图必须把它们当成「没有记录」，否则空气会被当成幽灵门 / 传输节点。</p>
     */
    public static boolean isConsistent(Block block, BlockInlays data) {
        return data.block() != Blocks.AIR && data.block() == block;
    }

    /**
     * 清理某区块内「方块字段与当前方块不符」的陈旧记录（存档两个持久化源不同步时的自愈）。
     *
     * <p>在区块加载时调用：残留记录若不清掉，除了让网络把空气当成节点，还会被之后放回该坐标的
     * 新方块误继承（记录里的方块字段可能又是同类载体，看起来「对得上」）。</p>
     */
    public static List<Map.Entry<BlockPos, BlockInlays>> purgeAndCollect(ServerLevel level, ChunkPos chunkPos) {
        BlockInlayManager manager = get(level);
        if (manager == null) return List.of();
        long packedChunk = chunkPos.pack();
        List<Map.Entry<BlockPos, BlockInlays>> valid = new ArrayList<>();
        boolean changed = false;
        Iterator<Long2ObjectMap.Entry<BlockInlays>> it =
                manager.INLAID_BLOCKS.long2ObjectEntrySet().iterator();
        while (it.hasNext()) {
            Long2ObjectMap.Entry<BlockInlays> entry = it.next();
            long packed = entry.getLongKey();
            if (chunkOf(packed) != packedChunk) continue;
            BlockInlays inlays = entry.getValue();
            BlockPos pos = BlockPos.of(packed);
            if (inlays.block() != level.getBlockState(pos).getBlock()) {
                it.remove();
                changed = true;
                syncToClients(level, pos, BlockInlays.nulls());
                PowerGridManager.addIfGenerator(level, pos);
                continue;
            }
            valid.add(Map.entry(pos, inlays));
        }
        if (changed) manager.setDirty();
        return valid;
    }

    /** 坐标打包值所在区块（避免为筛区块反复构造 BlockPos）。 */
    private static long chunkOf(long packedPos) {
        return ChunkPos.pack(BlockPos.getX(packedPos) >> 4, BlockPos.getZ(packedPos) >> 4);
    }

    /** 清除坐标的镶嵌记录（幂等：无记录时无操作），并广播到客户端。 */
    public static void remove(BlockGetter level, BlockPos pos) {
        BlockInlayManager manager = get(level);
        if (manager == null) return;
        if (manager.INLAID_BLOCKS.remove(pos.asLong()) != null ) {
            manager.setDirty();
            syncToClients((Level) level, pos, BlockInlays.nulls());
        }
        if (level instanceof Level lv) PowerGridManager.addIfGenerator(lv, pos);
    }

    /** 向跟踪该方块所在区块的玩家广播同步包（空列表表示移除）。 */
    private static void syncToClients(Level level, BlockPos pos, BlockInlays inlays) {
        if (!(level instanceof ServerLevel server)) return;
        PacketDistributor.sendToPlayersTrackingChunk(server, server.getChunkAt(pos).getPos(),
                new BlockInlaySyncPacket(pos, inlays));
    }

    /** 把区块内所有镶嵌记录同步给指定玩家（用于玩家开始跟踪区块时补发历史数据）。 */
    public static void syncChunkToPlayer(ServerLevel level, ChunkPos chunkPos, ServerPlayer player) {
        BlockInlayManager manager = get(level);
        if (manager == null) return;
        long packedChunk = chunkPos.pack();
        for (Long2ObjectMap.Entry<BlockInlays> entry : manager.INLAID_BLOCKS.long2ObjectEntrySet()) {
            long packed = entry.getLongKey();
            if (chunkOf(packed) == packedChunk) {
                PacketDistributor.sendToPlayer(
                        player, new BlockInlaySyncPacket(BlockPos.of(packed), entry.getValue()));
            }
        }
    }

    // ==================== 方块移动（活塞/滑轨）迁移 ====================

    /** 同时移动的方块暂存队列（FIFO，防御性限长防止移动失败时无限累积）。 */
    private static final ArrayDeque<BlockInlays> PENDING_MOVES = new ArrayDeque<>();

    /**
     * 移动开始时：从旧位置取出镶嵌数据暂存
     */
    public static void stashInlayForMove(Level level, BlockPos pos) {
        try {
            if (level.isClientSide()) return;
            BlockInlayManager manager = Objects.requireNonNull(get(level));

            BlockInlays inlays = Objects.requireNonNull(manager.INLAID_BLOCKS.remove(pos.asLong()));

            if (PENDING_MOVES.size() >= 64) PENDING_MOVES.poll();
            PENDING_MOVES.add(inlays);

            syncToClients(level, pos, inlays);
            PowerGridManager.addIfGenerator(level, pos);

        } catch (Exception ignored) {}
    }

    /**
     * 移动完成时：从暂存队列恢复镶嵌数据到新位置
     */
    public static void restoreInlayForMove(Level level, BlockPos pos, Block block) {
        if (level.isClientSide()) return;
        BlockInlayManager manager = get(level);
        if (manager == null) return;

        for (Iterator<BlockInlays> it = PENDING_MOVES.iterator(); it.hasNext(); ) {
            BlockInlays pending = it.next();
            if (pending.block() == block) {
                it.remove();
                manager.INLAID_BLOCKS.put(pos.asLong(), pending);
                manager.setDirty();

                syncToClients(level, pos, pending);
                PowerGridManager.addIfGenerator(level, pos);
                return;
            }
        }
    }

// ==================== 持久化 ====================

    /** 26.1 移除了 ItemStack#save(Provider)，改为走 OPTIONAL_CODEC。 */
    private static Tag saveStack(ItemStack stack, HolderLookup.Provider registries) {
        return ItemStack.OPTIONAL_CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), stack)
                .result().orElse(new CompoundTag());
    }

    /** 26.1 移除了 ItemStack.parseOptional，改为走 OPTIONAL_CODEC。 */
    private static ItemStack loadStack(Tag tag, HolderLookup.Provider registries) {
        return ItemStack.OPTIONAL_CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), tag)
                .result().orElse(ItemStack.EMPTY);
    }

    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();

        for (Long2ObjectMap.Entry<BlockInlays> entry : INLAID_BLOCKS.long2ObjectEntrySet()) {
            CompoundTag entryTag = new CompoundTag();

            // 位置
            entryTag.putLong("P", entry.getLongKey());
            writeInlays(entryTag, entry.getValue(), registries);

            list.add(entryTag);
        }

        tag.put("InlaidBlocks", list);
        return tag;
    }

    /**
     * 把单个方块记录（方块 ID + 镶嵌材料 + 各面编程 / 设定值 / 物流量 / 过滤 / 信道）写入 tag。
     *
     * <p>不含坐标：世界存档由 {@link #save} 额外写入 "P"，磁盘复制则直接把这段内容装进磁盘数据。
     * 与 {@link #readInlays} 互为逆操作。</p>
     */
    public static void writeInlays(CompoundTag tag, BlockInlays inlays, HolderLookup.Provider registries) {
        // 方块 ID
        tag.putString("B", BuiltInRegistries.BLOCK.getKey(inlays.block()).toString());

        // ===== 保存 InlayEntry 列表 =====
        ListTag inlayList = new ListTag();
        for (InlayEntry inlayEntry : inlays.inlays()) {
            CompoundTag inlayTag = new CompoundTag();

            // 保存 id
            inlayTag.putString("id", inlayEntry.id().toString());

            // extra 为带类型的数据（药水效果 / 附魔条数……），按 InlayExtra 编解码写成复合标签
            ListTag extraList = new ListTag();
            for (InlayExtra extra : inlayEntry.extra()) {
                InlayExtra.CODEC.encodeStart(NbtOps.INSTANCE, extra)
                        .result().ifPresent(extraList::add);
            }
            inlayTag.put("extra", extraList);

            ListTag attributesList = new ListTag();
            for (Identifier attribute : inlayEntry.attributes()) {
                attributesList.add(StringTag.valueOf(attribute.toString()));
            }
            inlayTag.put("attributes", attributesList);

            inlayList.add(inlayTag);
        }
        tag.put("I", inlayList);

        // 保存各面方向性属性（门种 / 搬运角色统一在一张表里）
        ListTag faceList = new ListTag();
        for (Map.Entry<Direction, FaceMode> faceEntry : inlays.faces().entrySet()) {
            CompoundTag faceTag = new CompoundTag();
            faceTag.putString("dir", faceEntry.getKey().getName());
            faceTag.putString("mode", faceEntry.getValue().name());
            faceList.add(faceTag);
        }
        tag.put("M", faceList);

        // 保存各面逻辑门设定值
        ListTag valueList = new ListTag();
        for (Map.Entry<Direction, Integer> valueEntry : inlays.values().entrySet()) {
            CompoundTag valueTag = new CompoundTag();
            valueTag.putString("dir", valueEntry.getKey().getName());
            valueTag.putInt("value", valueEntry.getValue());
            valueList.add(valueTag);
        }
        tag.put("V", valueList);

        // 保存各面物流量（物流载体的「存入」面）
        ListTag throughputList = new ListTag();
        for (Map.Entry<Direction, Integer> throughputEntry : inlays.throughputs().entrySet()) {
            CompoundTag throughputTag = new CompoundTag();
            throughputTag.putString("dir", throughputEntry.getKey().getName());
            throughputTag.putInt("value", throughputEntry.getValue());
            throughputList.add(throughputTag);
        }
        tag.put("Q", throughputList);

        // 保存各面过滤物品（物流载体的「存入」面）
        ListTag filterList = new ListTag();
        for (Map.Entry<Direction, ItemStack> filterEntry : inlays.filters().entrySet()) {
            CompoundTag filterTag = new CompoundTag();
            filterTag.putString("dir", filterEntry.getKey().getName());
            filterTag.put("item", saveStack(filterEntry.getValue(), registries));
            filterList.add(filterTag);
        }
        tag.put("F", filterList);

        // 保存各面远程门信道标识（物品类型 + 数字）
        ListTag channelList = new ListTag();
        for (Map.Entry<Direction, RemoteChannel> channelEntry : inlays.channels().entrySet()) {
            CompoundTag channelTag = new CompoundTag();
            channelTag.putString("dir", channelEntry.getKey().getName());
            channelTag.put("item", saveStack(channelEntry.getValue().item(), registries));
            channelTag.putInt("number", channelEntry.getValue().number());
            channelList.add(channelTag);
        }
        tag.put("C", channelList);
    }

    // ==================== 加载 ====================

    public static BlockInlayManager load(CompoundTag tag, HolderLookup.Provider registries) {
        BlockInlayManager data = new BlockInlayManager();
        ListTag list = tag.getListOrEmpty("InlaidBlocks");

        for (int i = 0; i < list.size(); i++) {
            CompoundTag entryTag = list.getCompoundOrEmpty(i);

            // 读取位置
            data.INLAID_BLOCKS.put(entryTag.getLongOr("P", 0L), readInlays(entryTag, registries));
        }

        return data;
    }

    /**
     * 从 tag 读取单个方块记录；与 {@link #writeInlays} 互为逆操作。
     *
     * <p>兼容旧存档格式：面属性旧数据分别存在 "D"（门种）与 "T"（搬运角色）里，更旧的数据连 "D"
     * 都没有，退回从材料推导；extra 也兼容旧的纯药水 id 字符串。</p>
     */
    public static BlockInlays readInlays(CompoundTag tag, HolderLookup.Provider registries) {
        String blockId = tag.getStringOr("B", "");
        Block block = BuiltInRegistries.BLOCK.getValue(Identifier.parse(blockId));

        // ===== 读取 InlayEntry 列表 =====
        List<InlayEntry> inlayEntries = new ArrayList<>();
        ListTag inlayList = tag.getListOrEmpty("I");

        for (int j = 0; j < inlayList.size(); j++) {
            CompoundTag inlayTag = inlayList.getCompoundOrEmpty(j);

            // 读取 id
            String idStr = inlayTag.getStringOr("id", "");
            Identifier id = Identifier.parse(idStr);

            // 读取 extra：新格式为复合标签，旧格式（纯药水 id 字符串）照旧兼容
            List<InlayExtra> extra = new ArrayList<>();
            ListTag extraList = inlayTag.getListOrEmpty("extra");
            for (int k = 0; k < extraList.size(); k++) {
                InlayExtra.CODEC.parse(NbtOps.INSTANCE, extraList.get(k))
                        .result().ifPresent(extra::add);
            }
            if (extraList.isEmpty()) {
                ListTag legacyExtra = inlayTag.getListOrEmpty("extra");
                for (int k = 0; k < legacyExtra.size(); k++) {
                    extra.add(new InlayExtra.Potion(Identifier.parse(legacyExtra.getStringOr(k, ""))));
                }
            }

            List<Identifier> attributes = new ArrayList<>();
            ListTag attributesList = inlayTag.getListOrEmpty("attributes");
            for (int k = 0; k < attributesList.size(); k++) {
                attributes.add(Identifier.parse(attributesList.getStringOr(k, "")));
            }

            inlayEntries.add(new InlayEntry(id, extra, attributes));
        }

        // 读取各面方向性属性。
        // 新格式是统一表 "M"；旧数据分别存在 "D"（门种）与 "T"（搬运角色）里，读出来合并即可
        // （两类按方块类型互斥，不会冲突）；更旧的数据连 "D" 都没有，退回从材料推导。
        Map<Direction, FaceMode> faces = new HashMap<>();
        ListTag faceList = tag.getListOrEmpty("M");
        if (!faceList.isEmpty()) {
            for (int j = 0; j < faceList.size(); j++) {
                CompoundTag faceTag = faceList.getCompoundOrEmpty(j);
                Direction dir = Direction.byName(faceTag.getStringOr("dir", ""));
                if (dir == null) continue;
                faces.put(dir, parseFaceMode(faceTag.getStringOr("mode", "")));
            }
        } else {
            ListTag dirList = tag.getListOrEmpty("D");
            if (!dirList.isEmpty()) {
                for (int j = 0; j < dirList.size(); j++) {
                    CompoundTag dirTag = dirList.getCompoundOrEmpty(j);
                    Direction dir = Direction.byName(dirTag.getStringOr("dir", ""));
                    if (dir == null) continue;
                    faces.put(dir, parseFaceMode(dirTag.getStringOr("type", "")));
                }
            } else {
                faces = buildFacesFromInlays(inlayEntries);
            }
            ListTag transferList = tag.getListOrEmpty("T");
            for (int j = 0; j < transferList.size(); j++) {
                CompoundTag transferTag = transferList.getCompoundOrEmpty(j);
                Direction dir = Direction.byName(transferTag.getStringOr("dir", ""));
                if (dir == null) continue;
                faces.put(dir, parseFaceMode(transferTag.getStringOr("mode", "")));
            }
        }

        // 读取各面逻辑门设定值（旧数据无此 tag → 全部走默认值）
        Map<Direction, Integer> values = new HashMap<>();
        ListTag valueList = tag.getListOrEmpty("V");
        for (int j = 0; j < valueList.size(); j++) {
            CompoundTag valueTag = valueList.getCompoundOrEmpty(j);
            Direction dir = Direction.byName(valueTag.getStringOr("dir", ""));
            if (dir != null) {
                values.put(dir, valueTag.getIntOr("value", 0));
            }
        }

        // 读取各面物流量（旧数据无此 tag → 全部走默认值）
        Map<Direction, Integer> throughputs = new HashMap<>();
        ListTag throughputList = tag.getListOrEmpty("Q");
        for (int j = 0; j < throughputList.size(); j++) {
            CompoundTag throughputTag = throughputList.getCompoundOrEmpty(j);
            Direction dir = Direction.byName(throughputTag.getStringOr("dir", ""));
            if (dir != null) {
                throughputs.put(dir, throughputTag.getIntOr("value", 0));
            }
        }

        // 读取各面过滤物品（旧数据无此 tag → 全部无过滤）
        Map<Direction, ItemStack> filters = new HashMap<>();
        ListTag filterList = tag.getListOrEmpty("F");
        for (int j = 0; j < filterList.size(); j++) {
            CompoundTag filterTag = filterList.getCompoundOrEmpty(j);
            Direction dir = Direction.byName(filterTag.getStringOr("dir", ""));
            if (dir == null) continue;
            ItemStack filter = loadStack(filterTag.getCompoundOrEmpty("item"), registries);
            if (!filter.isEmpty()) filters.put(dir, filter.copyWithCount(1));
        }

        // 读取各面远程门信道标识（旧数据无此 tag → 全部走默认信道）
        Map<Direction, RemoteChannel> channels = new HashMap<>();
        ListTag channelList = tag.getListOrEmpty("C");
        for (int j = 0; j < channelList.size(); j++) {
            CompoundTag channelTag = channelList.getCompoundOrEmpty(j);
            Direction dir = Direction.byName(channelTag.getStringOr("dir", ""));
            if (dir == null) continue;
            ItemStack item = loadStack(channelTag.getCompoundOrEmpty("item"), registries);
            RemoteChannel channel = new RemoteChannel(item, channelTag.getIntOr("number", 0)).normalized();
            if (!channel.isDefault()) channels.put(dir, channel);
        }

        return new BlockInlays(block, inlayEntries, faces, values, throughputs, filters, channels);
    }

    /**
     * 从 InlayEntry 列表构建面属性表：更旧的数据连 "D" 都没有时的退回路径。
     */
    private static Map<Direction, FaceMode> buildFacesFromInlays(List<InlayEntry> inlays) {
        List<Direction> directionOrder = List.of(Direction.values());
        Map<Direction, FaceMode> faces = new HashMap<>();

        for (Direction dir : directionOrder) {
            faces.put(dir, FaceMode.NONE);
        }

        for (int i = 0; i < Math.min(inlays.size(), directionOrder.size()); i++) {
            InlayEntry entry = inlays.get(i);
            // 空镶孔（取出过的槽位）不携带任何方向性属性
            faces.put(directionOrder.get(i), entry.isEmpty() ? FaceMode.NONE : BlockInlays.faceModeOf(entry));
        }

        return faces;
    }

    /** 按名字解析面属性；未知名字（版本回退等）按未编程处理。 */
    private static FaceMode parseFaceMode(String name) {
        if (name == null || name.isEmpty()) return FaceMode.NONE;
        try {
            return FaceMode.valueOf(name);
        } catch (IllegalArgumentException ignored) {
            return FaceMode.NONE;
        }
    }
}
