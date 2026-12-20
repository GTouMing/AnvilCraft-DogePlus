package dev.anvilcraft.gtouming.doge_plus.util;

import dev.anvilcraft.gtouming.doge_plus.entity.DogeNodeEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 放置 Doge 节点：生成 {@link DogeNodeEntity}。
 */
public class DogeNodeUtil {

    public static InteractionResult placeDogeNode(Item item, UseOnContext context) {
        Player player = context.getPlayer();
        Level level = context.getLevel();
        if (player == null) return InteractionResult.PASS;
        if (!player.isShiftKeyDown()) return InteractionResult.PASS;
        BlockPos pos = context.getClickedPos();

        BlockState blockState = level.getBlockState(pos);
        if (blockState.isAir()) return InteractionResult.PASS;
        double maxY = blockState.getCollisionShape(level, pos).max(Direction.Axis.Y, 0.5, 0.5);
        // 点击处无碰撞面（空气/无碰撞方块/打开的活板门等空形状 → maxY 为 -Infinity）则不放置
        if (maxY <= 0) return InteractionResult.PASS;
        // 世界改动只在服务端：客户端到此为止，返回成功做预测（与服务端结果一致，才能正常挥臂）；
        // 否则客户端会本地生成一个只有自己看得见的节点实体。
        if (level.isClientSide()) return InteractionResult.SUCCESS;

        // 移除该位置已有的 Doge 节点
        for (DogeNodeEntity entity : level.getEntitiesOfClass(
            DogeNodeEntity.class,
            new AABB(pos).setMaxY(pos.getY() + 1.1)
        )) {
            if (entity.blockPos.equals(pos)) {
                entity.removeNodeAndRelease();
                player.getCooldowns().addCooldown(context.getItemInHand(), 5);
                return level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.SUCCESS_SERVER;
            }
        }

        Vec3 nodePos = Vec3.atBottomCenterOf(pos).add(0, maxY, 0);
        DogeNodeEntity node = new DogeNodeEntity(level, nodePos, pos);
        level.addFreshEntity(node);
        // 节点是物品传输网的端点：放置后通知周边网络重算货源，物流载体才能对它取 / 存。
        node.notifyTransferNetwork();
        player.getCooldowns().addCooldown(context.getItemInHand(), 5);
        return level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.SUCCESS_SERVER;
    }
}
