package dev.anvilcraft.gtouming.doge_plus.init;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import static dev.anvilcraft.gtouming.doge_plus.AnvilCraftDogePlus.MOD_ID;

/**
 * 实体附件（Data Attachment）注册。
 *
 * <p>26.1 起 {@code SynchedEntityData.defineId} 会校验调用方：只要目标实体类上被应用了
 * 任何 mixin，就拒绝为其注册同步数据（抛 {@code IllegalStateException: ...foreign entity}）。
 * 我们通过 mixin 给 {@code ItemEntity} 加过行为，因此不能再往它身上加同步字段；
 * 按 NeoForge 的建议改用数据附件。</p>
 */
public class ModAttachmentTypes {

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, MOD_ID);

    /**
     * Doge 节点捕获的物品状态：是否被捕获 + 捕获序号（决定鱼缸式排列顺序）。
     *
     * <p>序列化进实体存档，并同步到客户端供渲染使用。</p>
     */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<CapturedState>>
            CAPTURED_STATE = ATTACHMENT_TYPES.register(
                    "captured_state",
                    () -> AttachmentType.builder(CapturedState::empty)
                            .serialize(CapturedState.CODEC)
                            .sync(CapturedState.STREAM_CODEC)
                            .build()
            );

    public static void register(IEventBus bus) {
        ATTACHMENT_TYPES.register(bus);
    }

    /** 捕获状态的不可变表示。 */
    public record CapturedState(boolean captured, int index) {

        public static final MapCodec<CapturedState> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Codec.BOOL.fieldOf("captured").orElse(false).forGetter(CapturedState::captured),
                Codec.INT.fieldOf("index").orElse(0).forGetter(CapturedState::index)
        ).apply(instance, CapturedState::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, CapturedState> STREAM_CODEC =
                StreamCodec.composite(
                        ByteBufCodecs.BOOL, CapturedState::captured,
                        ByteBufCodecs.VAR_INT, CapturedState::index,
                        CapturedState::new);

        public static CapturedState empty() {
            return new CapturedState(false, 0);
        }

        public CapturedState withCaptured(boolean captured) {
            return new CapturedState(captured, this.index);
        }

        public CapturedState withIndex(int index) {
            return new CapturedState(this.captured, index);
        }
    }
}
