package dev.anvilcraft.gtouming.doge_plus.client.renderer.model;

import dev.anvilcraft.gtouming.doge_plus.block.InlayCarrierBlock;
import dev.anvilcraft.gtouming.doge_plus.data.ClientBlockInlayData;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.List;

/**
 * 单个面的<strong>动态</strong>通道模型：按邻居决定是否用 port，按镶嵌材料决定逻辑 / 物流 wire。
 *
 * <p>两个条件都依赖世界数据，无法写进 blockstate。这里把每个面拆成一个独立模型，模型自己知道
 * 面方向；烘焙时同时准备普通 / port / 物流 / 物流 port 四套几何，渲染时按世界数据选择。</p>
 *
 * <p>26.1 起模型系统改用 {@link BlockStateModel#collectParts}：世界数据由入参
 * {@code level} + {@code pos} 直接读取，不再经由 {@code ModelData} / {@code ModelProperty} 传递。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class FaceWireModel implements BlockStateModel {

    private final Direction face;
    private final BlockStateModelPart normal;
    private final BlockStateModelPart port;
    private final BlockStateModelPart logistics;
    private final BlockStateModelPart logisticsPort;

    public FaceWireModel(
            Direction face,
            BlockStateModelPart normal,
            BlockStateModelPart port,
            BlockStateModelPart logistics,
            BlockStateModelPart logisticsPort) {
        this.face = face;
        this.normal = normal;
        this.port = port;
        this.logistics = logistics;
        this.logisticsPort = logisticsPort;
    }

    /**
     * 几何取决于「该面是否 port」与「该面是否物流」，两者都必须进键，
     * 否则不同组合会错误复用同一份几何。
     */
    @Override
    public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
        return new GeometryKey(this.face, usesPort(level, pos), usesLogistics(pos));
    }

    @Override
    public void collectParts(
            BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> parts) {
        parts.add(this.select(usesPort(level, pos), usesLogistics(pos)));
    }

    @Override
    public void collectParts(RandomSource random, List<BlockStateModelPart> parts) {
        parts.add(this.normal);
    }

    private boolean usesPort(BlockAndTintGetter level, BlockPos pos) {
        return InlayCarrierBlock.usesPort(level, pos, this.face);
    }

    /**
     * Sodium 的模型构建线程拿到的是 LevelSlice，不是 Level；直接读客户端镜像，
     * 避免按 level 类型取数据时退回空结果。
     */
    private boolean usesLogistics(BlockPos pos) {
        return ClientBlockInlayData.get(pos).getFace(this.face).isTransfer();
    }

    private BlockStateModelPart select(boolean usePort, boolean useLogistics) {
        if (useLogistics) return usePort ? this.logisticsPort : this.logistics;
        return usePort ? this.port : this.normal;
    }

    @Override
    public Material.Baked particleMaterial() {
        return this.normal.particleMaterial();
    }

    @Override
    public int materialFlags() {
        return this.normal.materialFlags();
    }

    private record GeometryKey(Direction face, boolean port, boolean logistics) {
    }
}
