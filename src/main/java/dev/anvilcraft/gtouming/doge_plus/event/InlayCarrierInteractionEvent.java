package dev.anvilcraft.gtouming.doge_plus.event;

import dev.anvilcraft.gtouming.doge_plus.AnvilCraftDogePlus;
import dev.anvilcraft.gtouming.doge_plus.block.InlayCarrierBlock;
import dev.anvilcraft.gtouming.doge_plus.data.BlockInlayManager;
import dev.anvilcraft.gtouming.doge_plus.data.BlockInlays;
import dev.anvilcraft.gtouming.doge_plus.data.FaceMode;
import dev.anvilcraft.gtouming.doge_plus.data.InlayEntry;
import dev.anvilcraft.gtouming.doge_plus.data.RemoteChannel;
import dev.anvilcraft.gtouming.doge_plus.logic.LogicGateNetworkManager;
import dev.anvilcraft.gtouming.doge_plus.recipe.inlay.InlayRecipe;
import dev.anvilcraft.gtouming.doge_plus.recipe.inlay.MaterialManager;
import dev.anvilcraft.gtouming.doge_plus.transfer.ItemTransferNetworkManager;
import dev.dubhe.anvilcraft.block.RedstoneWireBlock;
import dev.dubhe.anvilcraft.block.RedstoneWireNetworkManager;
import dev.dubhe.anvilcraft.init.item.ModItemTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 镶嵌载体交互：主手铁砧锤左键点击载体方块。
 *
 * <p>副手存在合法镶嵌材料 → 添加/替换点击面的镶嵌；否则移除点击面的镶嵌。
 * 被替换/移除的材料返还给玩家，镶嵌数据存于 {@link BlockInlayManager}。</p>
 *
 * <p>目标面按准星命中的<b>模型部件</b>判定（见 {@link InlayCarrierBlock#pickFace}），
 * 而不是方块面，避免从侧面看到通道时误判成侧面的镶孔。</p>
 *
 * <p>潜行左键作用于点击面的<b>反面</b>（便于在不便对准背面时操作）。</p>
 */
@EventBusSubscriber(modid = AnvilCraftDogePlus.MOD_ID)
public class InlayCarrierInteractionEvent {

    /** 部件射线检测的长度：只需覆盖到载体所在方块，取比常规触及距离略长即可。 */
    private static final double RAY_LENGTH = 6.0;

    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        Player player = event.getEntity();
        if (!event.getItemStack().is(ModItemTags.ANVIL_HAMMER)) return;

        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        Block block = state.getBlock();
        if (!(block instanceof InlayCarrierBlock carrierBlock)) return;
        // 逻辑载体没有镶孔，面属性由轮盘 / 门链编程：这里完全不拦截它的铁砧锤交互，
        // 否则「移除该面镶嵌」会把空镶孔列表重建成 directions，覆盖已编程的面属性。
        if (!carrierBlock.acceptsInlays()) return;

        Direction face = event.getFace();
        if (face == null) return;
        // 按准星命中的模型部件（通道/棱角）判定面，而不是单纯的方块面。
        Direction picked = pickPartFace(player, pos, state);
        if (picked != null) face = picked;
        // 潜行左键操作点击面的反面（同样：副手有合法材料则替换，否则移除）
        if (player.isShiftKeyDown()) face = face.getOpposite();

        // 阻止左键开始破坏方块（客户端也要拦截，避免预测破坏）
        event.setCanceled(true);
        if (level.isClientSide()) return;

        ItemStack offhand = player.getOffhandItem();
        MaterialManager.InlayMaterial material = MaterialManager.getInlayMaterial(offhand);

        if (material != null) {
            // 只有存在对应镶嵌配方（该材料 + 本载体）的组合才能镶上；
            // 前置派生的配方已改为「静默镶嵌」：无显式配方时再按镶合条件放行。
            ItemStack baseStack = new ItemStack(block.asItem());
            if (InlayRecipe.find(level, offhand, baseStack) == null
                    && !InlayRecipe.canSilentlyInlay(level, offhand, baseStack)) return;
            InlayEntry entry = InlayEntry.fromItemStack(offhand, material);
            if (entry.isEmpty()) return;
            returnToPlayer(player, addOnCarrier(level, pos, face, entry));
            if (!player.getAbilities().instabuild) offhand.shrink(1);
        } else {
            returnToPlayer(player, removeOnCarrier(level, pos, face));
        }
        level.playSound(null, pos, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
    }

    /** 沿玩家视线对普通载体的各部件做射线检测，返回命中的面；仅命中中心体时返回 null。 */
    @Nullable
    private static Direction pickPartFace(Player player, BlockPos pos, BlockState state) {
        Vec3 from = player.getEyePosition(1.0F);
        Vec3 to = from.add(player.getViewVector(1.0F).scale(RAY_LENGTH));
        return InlayCarrierBlock.pickFace(state, pos, from, to);
    }

    /** 普通载体：把镶嵌写入该面对应的槽位。 */
    private static InlayEntry addOnCarrier(Level level, BlockPos pos, Direction face, InlayEntry entry) {
        List<InlayEntry> existing = new ArrayList<>(BlockInlayManager.get(level, pos).inlays());
        int slot = face.ordinal();
        InlayEntry old = slot < existing.size() ? existing.get(slot) : InlayEntry.empty();
        applyCarrier(level, pos, face, InlayCarrierBlock.withSlot(existing, slot, entry));
        return old;
    }

    /** 普通载体：清空该面对应的槽位。 */
    private static InlayEntry removeOnCarrier(Level level, BlockPos pos, Direction face) {
        List<InlayEntry> existing = new ArrayList<>(BlockInlayManager.get(level, pos).inlays());
        int slot = face.ordinal();
        if (slot >= existing.size()) return InlayEntry.empty();
        InlayEntry old = existing.get(slot);
        if (old.isEmpty()) return InlayEntry.empty();
        existing.set(slot, InlayEntry.empty());
        applyCarrier(level, pos, face, existing);
        return old;
    }

    private static void applyCarrier(Level level, BlockPos pos, Direction face, List<InlayEntry> inlays) {
        Block block = level.getBlockState(pos).getBlock();
        BlockInlays previous = BlockInlayManager.get(level, pos);
        // 该面换料后设定值回到默认，其余面保留既有设定值。
        Map<Direction, Integer> values = new HashMap<>(previous.values());
        values.remove(face);
        BlockInlays rebuilt = BlockInlays.fromInlays(block, inlays).withValues(values);
        // 其余已编程的远程面保留其信道标识（该面换料重置；不再是远程面的也清掉）。
        Map<Direction, RemoteChannel> channels = new HashMap<>(previous.channels());
        channels.remove(face);
        channels.keySet().removeIf(dir -> rebuilt.getFace(dir) != FaceMode.REMOTE);
        BlockInlayManager.put(level, pos, rebuilt.withChannels(channels));
        // 换料会改变该面的门类型：先抹掉旧门的输出与运行时状态，否则换成有状态门
        // （计数 / 锁存 / 延时）时旧门的输出会一直被持有，红石读数不更新。
        LogicGateNetworkManager.clearFaceSignal(level, pos, face);
        InlayCarrierBlock.refreshState(level, pos);
        // 换料可能只改变门类型而面的镶嵌状态不变（外观由 refreshState 更新），
        // 这里显式补一次拓扑更新，确保门类型变更一定被逻辑网络看到。
        LogicGateNetworkManager.topologyChanged(level, pos);
        // 该面的「存入 / 取出」属性也可能跟着换掉，物品传输网同样要重建并重算货源记录。
        ItemTransferNetworkManager.topologyChanged(level, pos);
        // 该面的输出可能已经变化（例如由 15 变为 0），显式通知邻居让红石重新读取。
        level.updateNeighborsAt(pos, block);
        // 该面的镶嵌状态变化会改变 canConnectRedstone，邻居红石导线需重建拓扑以接入或断开该面。
        BlockPos wirePos = pos.relative(face);
        if (level.getBlockState(wirePos).getBlock() instanceof RedstoneWireBlock) {
            RedstoneWireNetworkManager.topologyChanged(level, wirePos);
        }
    }

    private static void returnToPlayer(Player player, InlayEntry entry) {
        if (entry == null || entry.isEmpty()) return;
        ItemStack stack = entry.toItemStack();
        if (!stack.isEmpty()) player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
    }
}
