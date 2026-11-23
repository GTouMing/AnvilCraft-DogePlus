package dev.anvilcraft.gtouming.doge_plus.client.renderer.model;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.Variant;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.model.block.CustomUnbakedBlockStateModel;
import org.jspecify.annotations.Nullable;

/**
 * 面专用动态通道模型的 unbaked 形态：读取一个面方向，烘焙普通 / port / 物流 / 物流 port 四套子模型。
 *
 * <p>可选提供 {@code logistics} / {@code logistics_port}：镶嵌载体的面会按镶嵌材料在
 * 逻辑 wire 与物流 wire 之间切换。未提供时物流两套与普通两套复用同一份烘焙结果。</p>
 *
 * <p>blockstate 仍按原有 {@code rotationX/rotationY} 旋转这个部件，因此子模型会跟着旋转；
 * 这里的 {@code face} 只用于 {@link FaceWireModel} 判断邻居与材料，几何旋转由 blockstate 负责。</p>
 *
 * <p>26.1 起自定义模型通过 {@code BlockStateModel.Unbaked} + {@link CustomUnbakedBlockStateModel}
 * 注册，JSON 侧由 {@code "type"} 字段分派。</p>
 */
@OnlyIn(Dist.CLIENT)
public record CarrierWireGeometry(
        Direction face,
        Identifier normal,
        Identifier port,
        @Nullable Identifier logistics,
        @Nullable Identifier logisticsPort) implements CustomUnbakedBlockStateModel {

    public static final String TYPE_ID = "carrier_wire";

    public static final MapCodec<CarrierWireGeometry> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Direction.CODEC.fieldOf("face").forGetter(CarrierWireGeometry::face),
            Identifier.CODEC.fieldOf("normal").forGetter(CarrierWireGeometry::normal),
            Identifier.CODEC.fieldOf("port").forGetter(CarrierWireGeometry::port),
            Identifier.CODEC.optionalFieldOf("logistics").forGetter(g -> java.util.Optional.ofNullable(g.logistics)),
            Identifier.CODEC.optionalFieldOf("logistics_port").forGetter(g -> java.util.Optional.ofNullable(g.logisticsPort))
    ).apply(instance, (face, normal, port, logistics, logisticsPort) ->
            new CarrierWireGeometry(face, normal, port, logistics.orElse(null), logisticsPort.orElse(null))));

    @Override
    public MapCodec<? extends CustomUnbakedBlockStateModel> codec() {
        return CODEC;
    }

    @Override
    public void resolveDependencies(ResolvableModel.Resolver resolver) {
        resolver.markDependency(this.normal);
        resolver.markDependency(this.port);
        if (this.logistics != null) resolver.markDependency(this.logistics);
        if (this.logisticsPort != null) resolver.markDependency(this.logisticsPort);
    }

    @Override
    public BlockStateModel bake(ModelBaker baker) {
        BlockStateModelPart normalBaked = new Variant(this.normal).bake(baker);
        BlockStateModelPart portBaked = new Variant(this.port).bake(baker);
        BlockStateModelPart logisticsBaked = this.logistics == null
                ? normalBaked
                : new Variant(this.logistics).bake(baker);
        BlockStateModelPart logisticsPortBaked = this.logisticsPort == null
                ? portBaked
                : new Variant(this.logisticsPort).bake(baker);
        return new FaceWireModel(this.face, normalBaked, portBaked, logisticsBaked, logisticsPortBaked);
    }
}
