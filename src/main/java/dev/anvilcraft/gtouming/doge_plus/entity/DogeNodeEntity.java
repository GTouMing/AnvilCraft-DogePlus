package dev.anvilcraft.gtouming.doge_plus.entity;

import dev.anvilcraft.gtouming.doge_plus.api.entity.ICaptured;
import dev.anvilcraft.gtouming.doge_plus.init.ModEntities;
import dev.anvilcraft.gtouming.doge_plus.transfer.ItemTransferNetworkManager;
import dev.anvilcraft.lib.v2.util.Util;
import dev.dubhe.anvilcraft.api.injection.entity.IItemEntityExtension;
import dev.dubhe.anvilcraft.block.workstation.FishTankBlock;
import dev.dubhe.anvilcraft.block.LargeCauldronBlock;
import lombok.Getter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemUtil;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;

/**
 * Doge 节点：吸附并捕获物品的节点实体（不继承前置磁化节点，自行实现等价行为）。
 *
 * <p>放置在方块顶面，两层能力：</p>
 * <ol>
 *   <li><b>磁化吸附</b>：把邻近方块碰撞体内可吸附的掉落物拉到自身中心（同前置磁化节点）；</li>
 *   <li><b>物品捕获</b>：把吸到自身位置的物品收纳为最多 {@value #MAX_CAPTURED} 组，绕节点展示，
 *       经 {@link #itemHandler} 供玩家/溜槽/漏斗存取。</li>
 * </ol>
 *
 * <p><b>方块自适应</b>：附着方块改变时按顶面承载高度调整自身位置——完整方块变为不完整方块
 * （顶面降低）时下沉；反之（顶面升高）上抬；完整↔完整不变化。</p>
 *
 * <p><b>方块被破坏时</b>：原格变空气后不立即移除，先给 {@value #SUPPORT_GONE_GRACE_TICKS} tick
 * 宽限——期内重新放下附着方块即保留节点并自适应到新方块，到期仍未恢复才移除并返还物品。
 * 承载顶面完全消失（如活板门打开、方块仍在）时仍立即移除。</p>
 *
 * <p><b>被推动时</b>：附着方块被活塞 / 滑轨当作推动实体搬走（原格变空气，方块由实体那侧承载）时，
 * 只要搬运中的方块还与节点所占这一格有重合就先不移除（且不计入上面的宽限）；等它彻底离开，
 * 再按宽限决定去留。附着面检查因此改成每 tick 做一次——搬运窗口只有几 tick，按位置自适应的
 * 5 tick 采样会整段错过。</p>
 */
public class DogeNodeEntity extends Entity {

    private static final EntityDataAccessor<BlockPos> DATA_BLOCK_POS =
            SynchedEntityData.defineId(DogeNodeEntity.class, EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<BlockState> DATA_BLOCK_STATE =
            SynchedEntityData.defineId(DogeNodeEntity.class, EntityDataSerializers.BLOCK_STATE);

    public static final int MAX_CAPTURED = 8;
    private static final double CAPTURE_RADIUS = 0.5;
    private static final int MAX_STACK_SIZE = 64;
    /** 位置自适应的检测周期（tick）；附着面是否还在则每 tick 都查。 */
    private static final int ADAPT_CHECK_PERIOD = 5;
    /** 附着方块被破坏后的宽限（tick）：期内重新放下附着方块则保留节点，否则移除。 */
    private static final int SUPPORT_GONE_GRACE_TICKS = 4;

    /** 附着方块坐标（public 以兼容原 {@code MagnetizedNodeEntity#blockPos} 用法）。 */
    public BlockPos blockPos = BlockPos.ZERO;
    /** 附着方块状态（同步给客户端）。 */
    private BlockState blockState = Blocks.AIR.defaultBlockState();
    /** 附着方块已消失的持续 tick 数（4gt 宽限用）；支撑存在时为 0。 */
    private int supportGoneTicks = 0;

    /**
     * -- GETTER --
     * 被捕获物品列表（渲染用）。
     * -- GETTER --
     * 被捕获物品列表（仅服务端维护，供清理/释放逻辑使用）。

     */
    @Getter
    private final List<ItemEntity> capturedItems = new ArrayList<>();

    /** 已保存但尚未与世界中实体重新绑定的捕获物（等待区块实体加载）。 */
    private final List<PendingCaptured> pendingCaptured = new ArrayList<>();
    private int pendingCapturedTicks;

    private record PendingCaptured(UUID uuid, ItemStack stack) {
    }

    // ==================== ResourceHandler 实现 ====================

    private final ResourceHandler<ItemResource> itemHandler = new ResourceHandler<>() {
        @Override
        public int size() {
            return MAX_CAPTURED;
        }

        @Override
        public ItemResource getResource(int slot) {
            if (isSlotInvalid(slot) || slot >= capturedItems.size()) return ItemResource.EMPTY;
            ItemEntity entity = capturedItems.get(slot);
            if (isEntityInvalid(entity)) return ItemResource.EMPTY;
            return ItemResource.of(entity.getItem());
        }

        @Override
        public long getAmountAsLong(int slot) {
            if (isSlotInvalid(slot) || slot >= capturedItems.size()) return 0;
            ItemEntity entity = capturedItems.get(slot);
            if (isEntityInvalid(entity)) return 0;
            return entity.getItem().getCount();
        }

        @Override
        public long getCapacityAsLong(int slot, ItemResource resource) {
            return MAX_STACK_SIZE;
        }

        @Override
        public boolean isValid(int slot, ItemResource resource) {
            if (isSlotInvalid(slot) || resource.isEmpty() || isFull()) return false;
            // 槽位未被占用 → 有效
            if (slot >= capturedItems.size()) return true;
            // 槽位已被占用 → 检查是否可合并
            ItemEntity entity = capturedItems.get(slot);
            if (isEntityInvalid(entity)) return false;
            ItemStack existing = entity.getItem();
            return ItemEntity.areMergable(existing, resource.toStack(1))
                    && existing.getCount() < existing.getMaxStackSize();
        }

        @Override
        public int insert(int slot, ItemResource resource, int amount, TransactionContext transaction) {
            if (isSlotInvalid(slot) || resource.isEmpty() || amount <= 0) return 0;
            if (isFull()) return 0;

            ItemStack remaining = resource.toStack(amount);

            // 槽位未被占用 → 新建 ItemEntity
            if (slot >= capturedItems.size()) {
                ItemEntity entity = new ItemEntity(level(), position().x, position().y, position().z, remaining);
                entity.setPos(position());
                add(entity);
                level().addFreshEntity(entity);
                return amount;
            }

            // 槽位已被占用 → 尝试合并
            ItemEntity existing = capturedItems.get(slot);
            if (isEntityInvalid(existing)) return 0;
            ItemStack existingStack = existing.getItem();
            if (!ItemEntity.areMergable(existingStack, remaining)) return 0;

            int space = existingStack.getMaxStackSize() - existingStack.getCount();
            if (space <= 0) return 0;
            int toInsert = Math.min(amount, space);

            ItemStack merged = existingStack.copy();
            merged.grow(toInsert);
            existing.setItem(merged);
            return toInsert;
        }

        @Override
        public int extract(int slot, ItemResource resource, int amount, TransactionContext transaction) {
            if (isSlotInvalid(slot) || amount <= 0) return 0;
            if (slot >= capturedItems.size()) return 0;
            ItemEntity entity = capturedItems.get(slot);
            if (isEntityInvalid(entity)) return 0;

            ItemStack current = entity.getItem();
            if (!resource.matches(current)) return 0;
            int extracted = Math.min(amount, current.getCount());
            ItemStack updated = current.copy();
            updated.shrink(extracted);
            entity.setItem(updated);
            return extracted;
        }
    };

    /** 节点对外暴露的物品容器能力（只进不出，见上面的 ResourceHandler 实现）。 */
    public ResourceHandler<ItemResource> getItemHandler() {
        return itemHandler;
    }

    // ==================== 构造 ====================

    public DogeNodeEntity(EntityType<?> entityType, Level level) {
        super(entityType, level);
        this.noPhysics = true;
        this.setPermanentlyInvulnerable(true);
    }

    public DogeNodeEntity(Level level, Vec3 pos, BlockPos blockPos) {
        this(ModEntities.DOGE_NODE.get(), level);
        this.blockPos = blockPos.immutable();
        this.blockState = level.getBlockState(blockPos);
        this.setPos(pos);
        this.xo = pos.x;
        this.yo = pos.y;
        this.zo = pos.z;
        this.getEntityData().set(DATA_BLOCK_POS, this.blockPos);
        this.getEntityData().set(DATA_BLOCK_STATE, this.blockState);
    }

    // ==================== 基础实体属性 ====================

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_BLOCK_POS, BlockPos.ZERO).define(DATA_BLOCK_STATE, Blocks.AIR.defaultBlockState());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        this.blockPos = input.read("BlockPos", BlockPos.CODEC).orElse(BlockPos.ZERO);
        this.blockState = input.read("BlockState", BlockState.CODEC)
                .orElse(Blocks.AIR.defaultBlockState());
        this.getEntityData().set(DATA_BLOCK_POS, this.blockPos);
        this.getEntityData().set(DATA_BLOCK_STATE, this.blockState);
        if (this.level().isClientSide()) return;

        this.pendingCaptured.clear();
        this.pendingCapturedTicks = 0;
        for (ValueInput entry : input.childrenListOrEmpty("CapturedItems")) {
            UUID uuid = entry.read("UUID", UUIDUtil.CODEC).orElse(null);
            if (uuid == null) continue;
            ItemStack stack = entry.read("Item", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
            if (stack.isEmpty()) continue;
            this.pendingCaptured.add(new PendingCaptured(uuid, stack));
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        output.store("BlockPos", BlockPos.CODEC, this.blockPos);
        output.store("BlockState", BlockState.CODEC, this.blockState);

        ValueOutput.ValueOutputList captured = output.childrenList("CapturedItems");
        Set<UUID> saved = new HashSet<>();
        for (ItemEntity item : this.capturedItems) {
            if (item.isRemoved() || item.getItem().isEmpty() || !saved.add(item.getUUID())) continue;
            this.writeCaptured(captured.addChild(), item.getUUID(), item.getItem());
        }
        for (PendingCaptured pending : this.pendingCaptured) {
            if (pending.stack().isEmpty() || !saved.add(pending.uuid())) continue;
            this.writeCaptured(captured.addChild(), pending.uuid(), pending.stack());
        }
    }

    private void writeCaptured(ValueOutput output, UUID uuid, ItemStack stack) {
        output.store("UUID", UUIDUtil.CODEC, uuid);
        output.store("Item", ItemStack.OPTIONAL_CODEC, stack);
    }

    @Override
    protected AABB makeBoundingBox(Vec3 position) {
        // 节点本体为 1/16 格小方块
        return EntityDimensions.scalable(1 / 16F, 1 / 16F).makeBoundingBox(position);
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    public PushReaction getPistonPushReaction() {
        return PushReaction.IGNORE_ENTITY;
    }

    /** 节点不可被伤害：26.1 把服务端伤害入口提为抽象方法。 */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return false;
    }

    // ==================== tick ====================

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) return;
        if (this.isRemoved()) return;

        if (!this.pendingCaptured.isEmpty()) {
            this.resolvePendingCaptured();
            if (this.isRemoved()) return;
        }

        // 附着面检查每 tick 做一次：活塞 / 滑轨推走方块的可视窗口只有几 tick，隔 ADAPT_CHECK_PERIOD
        // 采样会整段错过，「搬运中仍与节点重合就先留着」就无从生效。被推走时原格变空气、方块由
        // 实体那侧承载，这里先看推动实体是否还与节点有重合，有则本次不做任何处理。
        if (this.isSupportGone()) {
            // 附着方块被破坏后给出 SUPPORT_GONE_GRACE_TICKS 的宽限：期内重新放下附着方块即保留节点，
            // 到期仍未恢复才移除并返还物品。被搬运中的方块覆盖时不计时，等搬运结束再判断。
            if (this.isCarriedByMovingEntity()) {
                this.supportGoneTicks = 0;
                return;
            }
            this.supportGoneTicks++;
            if (this.supportGoneTicks > SUPPORT_GONE_GRACE_TICKS) {
                this.removeNodeAndRelease();
            }
            return;
        }
        this.supportGoneTicks = 0;

        // 方块自适应：每 ADAPT_CHECK_PERIOD tick 检测附着方块顶面变化
        if (this.tickCount % ADAPT_CHECK_PERIOD == 0) {
            this.adaptToBlock();
            if (this.isRemoved()) return;
        }

        // 吸附层：把方块碰撞体内可吸附的掉落物拉到节点中心
        AABB aabb = new AABB(
                blockPos.getX() - 0.01, blockPos.getY() - 0.01, blockPos.getZ() - 0.01,
                blockPos.getX() + 1.01, blockPos.getY() + 1.01, blockPos.getZ() + 1.01);
        level().getEntities(EntityTypes.ITEM, aabb, IItemEntityExtension::anvilcraft$isAdsorbable)
                .forEach(entity -> {
                    entity.teleportTo(position().x, position().y, position().z);
                    entity.setDeltaMovement(Vec3.ZERO);
                });

        // 捕获层：清理失效，捕获上方掉落物
        capturedItems.removeIf(item ->
                !((ICaptured) Util.cast(item)).doge_plus$isCaptured()
                        || item.isRemoved()
                        || !position().equals(item.position()));
        if (isFull()) return;
        captureNearby(new AABB(above(), above()).inflate(CAPTURE_RADIUS));
    }

    /**
     * 重载后把保存的捕获物重新绑定到世界中仍存在的 ItemEntity；等待实体加载几个 tick，
     * 仍找不到（例如实体已丢失）才用保存的物品堆叠重建。
     */
    private void resolvePendingCaptured() {
        List<PendingCaptured> unresolved = new ArrayList<>();
        for (PendingCaptured pending : this.pendingCaptured) {
            ItemEntity found = this.level().getEntitiesOfClass(
                    ItemEntity.class,
                    new AABB(this.position(), this.position()).inflate(1.0),
                    entity -> !entity.isRemoved() && entity.getUUID().equals(pending.uuid())
            ).stream().findFirst().orElse(null);
            if (found != null) {
                if (!this.capturedItems.contains(found)) this.add(found);
            } else {
                unresolved.add(pending);
            }
        }
        this.pendingCaptured.clear();
        if (unresolved.isEmpty()) {
            this.pendingCapturedTicks = 0;
            return;
        }
        if (++this.pendingCapturedTicks <= 5) {
            this.pendingCaptured.addAll(unresolved);
            return;
        }
        for (PendingCaptured pending : unresolved) {
            if (pending.stack().isEmpty()) continue;
            ItemEntity entity = new ItemEntity(
                    this.level(), this.position().x, this.position().y, this.position().z,
                    pending.stack().copy());
            entity.setPos(this.position());
            this.level().addFreshEntity(entity);
            this.add(entity);
        }
        this.pendingCapturedTicks = 0;
    }

    // ==================== 方块自适应 ====================

    /**
     * 依据附着方块顶面承载高度调整节点位置。
     *
     * <p>顶面高度取方块碰撞体在 (0.5, 0.5) 处的 Y 最大值：完整方块为 1.0，
     * 台阶/半砖等不完整方块小于 1.0；形状在该处为空时返回 -Infinity（如空气、打开的活板门）。
     * 比较上一检测周期的承载高度：</p>
     * <ul>
     *   <li>承载顶面完全消失（如活板门打开）→ 节点消失（返还物品）；原格上出现移动活塞标记
     *       （正有方块被推进 / 推出这一格）时先留着，等搬运结束再判断；</li>
     *   <li>承载高度升高（不完整→完整）→ 节点上抬；</li>
     *   <li>承载高度降低（完整→不完整）→ 节点下沉；</li>
     *   <li>同为完整（1.0↔1.0）→ 位置不变。</li>
     * </ul>
     *
     * <p>附着方块被推走（原格变空气）由 {@link #tick()} 里的每 tick 检查处理，不在这里重复。</p>
     */
    private void adaptToBlock() {
        if (this.level().isClientSide()) return;
        BlockState current = this.level().getBlockState(blockPos);
        double maxY = current.getCollisionShape(this.level(), blockPos).max(Direction.Axis.Y, 0.5, 0.5);
        double prevMaxY = this.blockState.getCollisionShape(this.level(), blockPos).max(Direction.Axis.Y, 0.5, 0.5);

        // 承载顶面完全消失：碰撞形状在该处为空时 maxY 为 -Infinity（如活板门打开）。原格是移动活塞标记，
        // 说明正有方块被推进 / 推出这一格（推动实体搬运中）→ 先留着，等搬运结束、附着面定下来再判断。
        if (maxY <= 0) {
            if (current.is(Blocks.MOVING_PISTON)) return;
            this.removeNodeAndRelease();
            return;
        }

        boolean full = maxY >= 1.0;
        boolean wasFull = prevMaxY >= 1.0;
        boolean sameShape = !full && !wasFull && Math.abs(maxY - prevMaxY) < 1.0E-4;
        // 完整↔完整、或承载面高度不变（同为不完整且等高的）→ 不做位置改变
        if ((full && wasFull) || sameShape) {
            // 仍刷新记录的方块状态（完整方块换成另一种完整方块等）
            if (!this.blockState.equals(current)) {
                this.blockState = current;
                this.getEntityData().set(DATA_BLOCK_POS, blockPos);
                this.getEntityData().set(DATA_BLOCK_STATE, current);
            }
            return;
        }

        double targetY = blockPos.getY() + maxY;
        if (Math.abs(this.getY() - targetY) > 1.0E-4) {
            this.setPos(this.getX(), targetY, this.getZ());
            this.xo = this.getX();
            this.yo = this.getY();
            this.zo = this.getZ();
            // 已捕获物品跟随节点移动（保持与节点重合）
            for (ItemEntity item : capturedItems) {
                if (!item.isRemoved()) item.setPos(this.getX(), this.getY(), this.getZ());
            }
        }

        this.blockState = current;
        this.getEntityData().set(DATA_BLOCK_POS, blockPos);
        this.getEntityData().set(DATA_BLOCK_STATE, current);
    }

    /** 附着方块是否已不在原格：原格变空气，而记忆里还记着一个方块（被推走或破坏）。 */
    private boolean isSupportGone() {
        return !this.blockState.isAir() && this.level().getBlockState(blockPos).isAir();
    }

    /**
     * 附着方块是否正被推动实体（活塞 / 滑轨）搬运，且与节点所占这一格仍有重合。
     *
     * <p>搬运中的方块在原格是空气 / 移动活塞标记，实体那一侧放在目标格，由
     * {@link PistonMovingBlockEntity} 承载（前置的可搬运方块走的也是它）。这里扫节点自己这一格与六个邻格，
     * 按进度还原方块<b>这一帧</b>实际占的盒子：进度 0 还在原格、进度 1 才到目标格；与节点所占这一格
     * （与右击判定同一块区域）相交即算还有重合——此时先不移除节点，等搬运结束、方块彻底离开，再按
     * 附着面是否合法（顶面是否还有支撑）决定去留。</p>
     */
    private boolean isCarriedByMovingEntity() {
        AABB nodeArea = new AABB(blockPos).expandTowards(0.0, 0.0625, 0.0);
        if (this.movingBlockOverlaps(blockPos, nodeArea)) return true;
        for (Direction direction : Direction.values()) {
            if (this.movingBlockOverlaps(blockPos.relative(direction), nodeArea)) return true;
        }
        return false;
    }

    /** 该格若是搬运中的方块，且这一帧实际占据的盒子与给定区域相交，返回 true。 */
    private boolean movingBlockOverlaps(BlockPos pos, AABB area) {
        if (!this.level().getBlockState(pos).is(Blocks.MOVING_PISTON)) return false;
        if (!(this.level().getBlockEntity(pos) instanceof PistonMovingBlockEntity moving)) return false;
        // 推出时沿活塞朝向走、拉回时反向，与前置取真实搬运方向的方式一致。
        Direction movement = moving.isExtending() ? moving.getDirection() : moving.getDirection().getOpposite();
        // 实体那一侧放在目标格：进度 0 时方块仍在原格，故整体回退 (1 - 进度) 格。
        double shift = moving.getProgress(1.0F) - 1.0;
        AABB box = moving.getMovedState()
                .getCollisionShape(this.level(), pos)
                .bounds()
                .move(movement.getStepX() * shift, movement.getStepY() * shift, movement.getStepZ() * shift);
        return box.intersects(area);
    }

    // ==================== 物品捕获 ====================

    private void captureNearby(AABB box) {
        // 节点位于鱼缸 / 大型炼药锅等物品容器内部时，优先把物品放行给容器；
        // 容器装不下（已满）才继续捕获。容器自身的 entityInside 会完成入料。
        ResourceHandler<ItemResource> container = this.supportContainer();
        for (ItemEntity entity : level().getEntitiesOfClass(ItemEntity.class, box)) {
            if (capturedItems.contains(entity)) continue;

            ItemStack stack = entity.getItem();
            if (stack.isEmpty()) continue;

            if (container != null
                    && entity.blockPosition().equals(this.blockPos)
                    && ItemUtil.insertItemReturnRemaining(container, stack.copy(), true, null)
                            .getCount() < stack.getCount()) {
                continue;
            }

            // 1. 先尝试合并到现有物品
            for (ItemEntity existing : capturedItems) {
                if (stack.isEmpty()) break;

                if (!ItemEntity.areMergable(existing.getItem(), stack)) continue;

                int maxStack = existing.getItem().getMaxStackSize();
                int space = maxStack - existing.getItem().getCount();
                if (space <= 0) continue;

                int toMerge = Math.min(stack.getCount(), space);
                existing.getItem().grow(toMerge);
                stack.shrink(toMerge);
            }

            if (isFull()) return;

            // 2. 捕获新物品
            entity.setPos(position());
            add(entity);

            if (isFull()) return;
        }
    }

    // ==================== 辅助方法 ====================

    private boolean isFull() {
        return capturedItems.size() >= MAX_CAPTURED;
    }

    /**
     * 节点坐落其内部的物品容器（鱼缸 / 大型炼药锅）的处理器，用于在容器未满时让位。
     *
     * <p>这两种容器的缸底 / 锅底都很低，节点是「坐进容器内部」而非站在顶面，故物品应优先
     * 放行给容器；从上方（UP）查询能力才能拿到可注入的输入槽（大型炼药锅底部是只读输出面）。</p>
     */
    @Nullable
    private ResourceHandler<ItemResource> supportContainer() {
        if (this.level().isClientSide()) return null;
        Block block = this.level().getBlockState(this.blockPos).getBlock();
        if (!(block instanceof FishTankBlock) && !(block instanceof LargeCauldronBlock)) return null;
        return this.level().getCapability(Capabilities.Item.BLOCK, this.blockPos, Direction.UP);
    }

    private Vec3 above() {
        return position().add(0, CAPTURE_RADIUS, 0);
    }

    private boolean isSlotInvalid(int slot) {
        return slot < 0 || slot >= MAX_CAPTURED;
    }

    private boolean isEntityInvalid(ItemEntity entity) {
        return entity.isRemoved() || entity.getItem().isEmpty();
    }

    /** 把一个掉落物登记为被捕获（绕节点展示、不可拾取、无限存活）。 */
    public void add(ItemEntity entity) {
        entity.setUnlimitedLifetime();
        entity.setNeverPickUp();
        ((ICaptured) entity).doge_plus$setIndex(capturedItems.size());
        ((ICaptured) entity).doge_plus$setCaptured(true);
        capturedItems.add(entity);
    }

    /**
     * 供渲染使用的最新被捕获物品列表（按槽位 index 排序）。
     *
     * <p>服务端直接返回内部列表；客户端不维护 {@code capturedItems}，改为扫描节点邻域中
     * 标记为「已捕获」的 {@link ItemEntity}，并按槽位 index 排序以稳定环状布局。</p>
     *
     * <p>为避免误扫：① 相邻节点捕获的物品（在本节点邻域内）② 被吸附到节点中心但尚未
     * 捕获的滞留物——候选必须同时满足「{@code ICaptured} 已捕获」与「位置与本节点中心
     * 重合」两个条件。被捕获物品由服务端 {@code setPos} 到节点中心且移动被禁用，
     * 客户端位置即为节点中心（误差极小），故用紧容差即可精确归属。</p>
     */
    public List<ItemEntity> getRenderItems() {
        if (this.level().isClientSide()) {
            AABB area = new AABB(this.position(), this.position()).inflate(0.6);
            List<ItemEntity> found = this.level().getEntitiesOfClass(ItemEntity.class, area,
                    e -> !e.isRemoved()
                            && ((ICaptured) e).doge_plus$isCaptured()
                            && e.position().distanceToSqr(this.position()) < 0.01);
            found.sort(java.util.Comparator.comparingInt(e -> ((ICaptured) e).doge_plus$getIndex()));
            return found;
        }
        return capturedItems;
    }

    // ==================== 对外接口 ====================

    public void releaseToPlayer(Player player) {
        if (level().isClientSide()) return;

        Inventory inventory = player.getInventory();
        for (ItemEntity item : capturedItems) {
            ((ICaptured) Util.cast(item)).doge_plus$setCaptured(false);
            item.setNoPickUpDelay();
            ItemStack stack = item.getItem();
            // 能放入背包的直接放入，移除对应的掉落物实体
            if (inventory.add(stack) || stack.isEmpty()) {
                item.discard();
            } else {
                // 背包放不下 → 剩余部分以掉落物形式出现在玩家身上（随后被拾取）
                item.setPos(player.getX(), player.getY() + 0.5, player.getZ());
            }
        }
        capturedItems.clear();
    }

    public void removeNodeAndRelease() {
        if (level().isClientSide()) return;

        for (ItemEntity item : capturedItems) {
            ((ICaptured) Util.cast(item)).doge_plus$setCaptured(false);
            item.setNoPickUpDelay();
        }
        capturedItems.clear();
        discard();
        // 节点已移除后再通知：让周边传输网重算货源时确实找不到它。
        this.notifyTransferNetwork();
    }

    /**
     * 通知物品传输网重算周边货源：本节点是传输网的端点，出现 / 消失都会改变「取出」有效性。
     *
     * <p>节点是实体，网络只在拓扑变化时重算记录，因此放置 / 移除节点后必须主动通知，
     * 否则物流载体编程时算出的端点记录里不会有这个节点。</p>
     */
    public void notifyTransferNetwork() {
        if (this.level().isClientSide()) return;
        ItemTransferNetworkManager.topologyChanged(this.level(), this.blockPos);
        ItemTransferNetworkManager.topologyChanged(this.level(), this.blockPosition());
    }
}