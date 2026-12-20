package dev.anvilcraft.gtouming.doge_plus.block.entity;

import dev.dubhe.anvilcraft.api.itemhandler.IItemResourceHandlerHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.transfer.DelegatingResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemUtil;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import java.util.Arrays;

/**
 * 镶嵌台 / 镶合台共用的加工台方块实体。
 *
 * <p>负责槽位数组、内部输入 handler 与「只进不出」的对外代理、配方过滤、客户端同步、
 * 顶部掉落物收集、产物掉落、音效粒子与 NBT 持久化。具体槽位规则与加工流程由子类实现。</p>
 */
public abstract class AbstractProcessingTableBlockEntity extends BlockEntity
        implements IItemResourceHandlerHolder, RecipeFilterHost, AnvilStrikeProcessor {

    protected final ItemStack[] slots;
    protected ItemStack recipeFilter = ItemStack.EMPTY;

    private final ItemStacksResourceHandler input;
    private final ResourceHandler<ItemResource> proxy;

    protected AbstractProcessingTableBlockEntity(
            BlockEntityType<?> type, BlockPos pos, BlockState state, int slotCount) {
        super(type, pos, state);
        this.slots = new ItemStack[slotCount];
        Arrays.fill(this.slots, ItemStack.EMPTY);

        this.input = new ItemStacksResourceHandler(NonNullList.of(ItemStack.EMPTY, this.slots)) {
            @Override
            public boolean isValid(int index, ItemResource resource) {
                return isValidSlot(index) && !resource.isEmpty() && canInsert(index, resource.toStack(1));
            }

            @Override
            protected int getCapacity(int index, ItemResource resource) {
                return isValidSlot(index) ? slotLimit(index) : 0;
            }

            @Override
            protected void onContentsChanged(int index, ItemStack previousContents) {
                AbstractProcessingTableBlockEntity.this.syncToClient();
            }
        };

        // 对外代理：只进不出，且基材槽优先归位、超限后顺延到其它可接受槽位。
        this.proxy = new DelegatingResourceHandler<>(this.input) {
            @Override
            public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
                if (!isValidSlot(index) || resource.isEmpty() || amount <= 0) return 0;
                int inserted = 0;
                int remaining = amount;
                // 基材槽优先：样板供应器不保证输入顺序，基材即使被请求到材料槽也先归位。
                if (input.getResource(0).isEmpty() && input.isValid(0, resource)) {
                    int moved = input.insert(0, resource, remaining, transaction);
                    inserted += moved;
                    remaining -= moved;
                    if (remaining <= 0) return inserted;
                }
                if (!(index == 0 && inserted > 0)) {
                    int moved = input.insert(index, resource, remaining, transaction);
                    inserted += moved;
                    remaining -= moved;
                    if (remaining <= 0) return inserted;
                }
                // 指定槽达到动态上限后，把剩余部分顺延到其它可接受槽位。
                for (int i = 1; i < slots.length && remaining > 0; i++) {
                    if (i == index) continue;
                    int moved = input.insert(i, resource, remaining, transaction);
                    inserted += moved;
                    remaining -= moved;
                }
                return inserted;
            }

            @Override
            public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
                return 0;
            }
        };
    }

    /** 该槽位是否接受该物品。 */
    public abstract boolean accepts(int slot, ItemStack stack);

    /** 插入前的额外校验；默认等同 {@link #accepts(int, ItemStack)}。 */
    protected boolean canInsert(int slot, ItemStack stack) {
        return accepts(slot, stack);
    }

    /** 玩家放置校验：空栈用于清空，非空必须满足槽位语义。 */
    public boolean canPlace(int slot, ItemStack stack) {
        return isValidSlot(slot) && (stack.isEmpty() || accepts(slot, stack));
    }

    /** 槽位最大堆叠量；子类可按基材/镶孔状态动态限制。 */
    protected int slotLimit(int slot) {
        return 64;
    }

    @Override
    public ResourceHandler<ItemResource> getItemHandler() {
        return proxy;
    }

    /** 内部存储，供本方块自身读写。 */
    public ItemStacksResourceHandler getInput() {
        return input;
    }
    /** 读取槽位物品（26.1 的 handler 不再提供 getStackInSlot）。 */
    public ItemStack getStackInSlot(int slot) {
        if (!isValidSlot(slot)) return ItemStack.EMPTY;
        return this.slots[slot];
    }

    /** 槽位现行上限，供方块层判定可放入量。 */
    public int getSlotLimit(int slot) {
        return isValidSlot(slot) ? slotLimit(slot) : 0;
    }

    /** 插入，返回剩余量；26.1 的 handler 不再提供 insertItem。 */
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        return ItemUtil.insertItemReturnRemaining(input, slot, stack, simulate, null);
    }

    /** 槽位总数。 */
    public int getSlots() {
        return input.size();
    }

    @Override
    public ItemStack getRecipeFilter() {
        return recipeFilter;
    }

    @Override
    public void setRecipeFilter(ItemStack stack) {
        this.recipeFilter = stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1);
        syncToClient();
    }

    protected void syncToClient() {
        setChanged();
        if (level == null || level.isClientSide()) return;
        level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), 3);
    }

    @Override
    public CompoundTag getUpdateTag(net.minecraft.core.HolderGetter.Provider registries) {
        return this.saveCustomOnly(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    // ==================== Tick：收集投入的物品 ====================

    public final void tick() {
        if (level == null || level.isClientSide()) return;

        boolean changed = false;
        // 仅收集投进顶部凹槽内（水平 2..14/16、高度 10..16 像素）的掉落物；
        // 产物生成在台体下方（见 dropItem），位于此 AABB 之外，不会被吸回。
        AABB box = new AABB(
                getBlockPos().getX() + 0.125, getBlockPos().getY() + 0.625, getBlockPos().getZ() + 0.125,
                getBlockPos().getX() + 0.875, getBlockPos().getY() + 1.0, getBlockPos().getZ() + 0.875);

        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, box)) {
            if (entity.isRemoved() || entity.getItem().isEmpty()) continue;

            ItemStack item = entity.getItem();
            ItemStack remaining = collectInto(item.copy(), entity);
            if (remaining.getCount() == item.getCount()) continue;

            changed = true;
            if (remaining.isEmpty()) {
                entity.discard();
            } else {
                entity.setItem(remaining);
            }
        }

        if (changed) syncToClient();
    }

    /** 把一份掉落物插入槽位，返回插入后的剩余；数量不变表示没有插入。 */
    protected abstract ItemStack collectInto(ItemStack stack, ItemEntity entity);

    // ==================== 槽位操作 ====================

    protected boolean isValidSlot(int slot) {
        return slot >= 0 && slot < slots.length;
    }

    public void setStackInSlot(int slot, ItemStack stack) {
        if (!isValidSlot(slot)) return;
        if (!stack.isEmpty() && (stack.getCount() > slotLimit(slot) || !canInsert(slot, stack))) return;
        slots[slot] = stack.copy();
        syncToClient();
    }

    // ==================== 产物输出 ====================

    /** 在台体正下方生成 count 份掉落物；超出单堆上限时按堆叠上限分堆。 */
    protected void dropItem(ItemStack stack, int count) {
        if (level == null || level.isClientSide() || stack.isEmpty() || count <= 0) return;
        int max = stack.getMaxStackSize();
        while (count > 0) {
            int batch = Math.min(count, max);
            dropItem(stack.copyWithCount(batch));
            count -= batch;
        }
    }

    /** 在台体正下方生成一个掉落物（位于顶部收集 AABB 外，不会被自身 tick 吸回）。 */
    protected void dropItem(ItemStack stack) {
        if (level == null || level.isClientSide() || stack.isEmpty()) return;
        BlockPos pos = getBlockPos();
        ItemEntity item = new ItemEntity(
                level,
                pos.getX() + 0.5,
                pos.getY(),
                pos.getZ() + 0.5,
                stack,
                0.0, 0.0, 0.0);
        item.setDefaultPickUpDelay();
        level.addFreshEntity(item);
    }

    protected void playEffects(Level level) {
        level.playSound(null, getBlockPos(), SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 1.0f, 1.0f);
        if (level instanceof ServerLevel server) {
            server.sendParticles(
                    ParticleTypes.CRIT,
                    getBlockPos().getX() + 0.5,
                    getBlockPos().getY() + 1.0,
                    getBlockPos().getZ() + 0.5,
                    12, 0.3, 0.2, 0.3, 0.05
            );
        }
    }

    // ==================== 持久化 ====================

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ValueOutput.TypedOutputList<ItemStack> list =
                output.list("Slots", ItemStack.OPTIONAL_CODEC);
        for (ItemStack slot : slots) {
            list.add(slot);
        }
        output.store("RecipeFilter", ItemStack.OPTIONAL_CODEC,
                recipeFilter.isEmpty() ? ItemStack.EMPTY : recipeFilter);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        int i = 0;
        for (ItemStack stack : input.listOrEmpty("Slots", ItemStack.OPTIONAL_CODEC)) {
            if (i >= slots.length) break;
            slots[i++] = stack;
        }
        recipeFilter = input.read("RecipeFilter", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
    }
}
