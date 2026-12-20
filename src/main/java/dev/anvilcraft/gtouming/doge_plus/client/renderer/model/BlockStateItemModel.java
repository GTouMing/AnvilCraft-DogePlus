package dev.anvilcraft.gtouming.doge_plus.client.renderer.model;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4fc;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 用某个固定方块状态的方块模型作为物品模型。
 *
 * <p>物品图标不再手写一套几何，而是直接复用 blockstate 选出的方块模型：中心体、通道、棱件 / 角件
 * 的形状与渲染类型都和该状态在世界上完全一致。</p>
 *
 * <p>26.1 的物品模型不再是 {@code BakedModel}，而是 {@link ItemModel}：在
 * {@link #update} 里把方块模型的几何收集成 quad，写入
 * {@link ItemStackRenderState} 的图层，最终由 {@code ItemStackRenderState#submit} 提交。</p>
 *
 * <p>物品图标不处在世界里，没有邻居可用于 port 判定，因此用
 * {@link BlockAndTintGetter#EMPTY} 作为查询环境。</p>
 */
public final class BlockStateItemModel implements ItemModel {

    private final BlockStateModel blockModel;
    private final BlockState state;
    private final QuadCollection quads;
    private final Material.@Nullable Baked particleMaterial;
    private final Vector3fc[] extents;

    public BlockStateItemModel(BlockStateModel blockModel, BlockState state) {
        this.blockModel = blockModel;
        this.state = state;
        this.quads = bakeIconQuads(blockModel, state);
        this.particleMaterial = blockModel.particleMaterial();
        this.extents = computeExtents(this.quads.getAll());
    }

    /**
     * 收集图标几何。空环境 + 固定状态：动态通道模型（{@link FaceWireModel}）在这里
     * 拿不到邻居，会走「无 port、非物流」的普通变体，正是物品图标需要的形态。
     */
    private static QuadCollection bakeIconQuads(BlockStateModel model, BlockState state) {
        List<BlockStateModelPart> parts = new ArrayList<>();
        model.collectParts(BlockAndTintGetter.EMPTY, BlockPos.ZERO, state, RandomSource.create(), parts);
        QuadCollection.Builder builder = new QuadCollection.Builder();
        for (BlockStateModelPart part : parts) {
            builder.addAll(toQuadCollection(part));
        }
        return builder.build();
    }

    private static QuadCollection toQuadCollection(BlockStateModelPart part) {
        QuadCollection.Builder builder = new QuadCollection.Builder();
        for (BakedQuad quad : part.getQuads(null)) {
            builder.addUnculledFace(quad);
        }
        for (net.minecraft.core.Direction direction : net.minecraft.core.Direction.values()) {
            for (BakedQuad quad : part.getQuads(direction)) {
                builder.addCulledFace(direction, quad);
            }
        }
        return builder.build();
    }

    private static Vector3fc[] computeExtents(List<BakedQuad> quads) {
        Set<Vector3fc> result = new HashSet<>();
        for (BakedQuad quad : quads) {
            for (int vertex = 0; vertex < 4; vertex++) {
                result.add(quad.position(vertex));
            }
        }
        return result.toArray(Vector3fc[]::new);
    }

    @Override
    public void update(
            ItemStackRenderState output,
            ItemStack item,
            ItemModelResolver resolver,
            ItemDisplayContext displayContext,
            @Nullable ClientLevel level,
            @Nullable ItemOwner owner,
            int seed) {
        output.appendModelIdentityElement(this);
        ItemStackRenderState.LayerRenderState layer = output.newLayer();
        layer.setUsesBlockLight(true);
        if (this.particleMaterial != null) {
            layer.setParticleMaterial(this.particleMaterial);
        }
        // 方块物品的标准 display 变换。方块模型本身没有 display 块（那是 item 模型才有的），
        // 这里直接复刻 minecraft:block/block 的值，否则 GUI 里图标既不会旋转也不会缩到 0.625。
        layer.setItemTransform(BLOCK_ITEM_TRANSFORM);
        layer.setExtents(() -> this.extents);
        layer.setQuads(ItemQuads.split(this.quads.getAll()));
    }

    /**
     * 与 {@code minecraft:block/block} 的 {@code display.gui} 一致：绕 X 30°、Y 225°，缩放到 0.625。
     *
     * <p>{@code ItemTransform} 的角度单位是度，缩放是倍数，平移是像素单位的两倍缩放后的量，
     * 与模型 JSON 的 {@code display} 完全对应。</p>
     */
    private static final ItemTransform BLOCK_ITEM_TRANSFORM = new ItemTransform(
            new org.joml.Vector3f(30.0F, 225.0F, 0.0F),
            new org.joml.Vector3f(0.0F, 0.0F, 0.0F),
            new org.joml.Vector3f(0.625F, 0.625F, 0.625F));
}
