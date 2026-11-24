package dev.anvilcraft.gtouming.doge_plus.datagen.blockstate;

import com.mojang.math.Quadrant;
import dev.anvilcraft.gtouming.doge_plus.AnvilCraftDogePlus;
import dev.anvilcraft.gtouming.doge_plus.block.InlayCarrierBlock;
import dev.anvilcraft.gtouming.doge_plus.client.renderer.model.CarrierWireGeometry;
import dev.anvilcraft.gtouming.doge_plus.data.CarrierWire;
import dev.anvilcraft.lib.v2.registrum.providers.DataGenContext;
import dev.anvilcraft.lib.v2.registrum.providers.generators.RegistrumBlockModelGenerator;
import net.minecraft.client.data.models.BlockModelGenerators;
import net.minecraft.client.data.models.MultiVariant;
import net.minecraft.client.data.models.blockstates.ConditionBuilder;
import net.minecraft.client.data.models.blockstates.MultiPartGenerator;
import net.minecraft.client.renderer.block.dispatch.Variant;
import net.minecraft.client.renderer.block.dispatch.VariantMutator;
import net.neoforged.neoforge.client.model.generators.blockstate.CustomBlockStateModelBuilder;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.Property;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.List;

/**
 * 镶嵌载体方块状态生成器（仿前置 {@code RedstoneWireBlockStateGenerator}）。
 *
 * <p>以 multipart 声明「哪个状态用哪个模型（含朝向旋转）」：中心体 + 6 面通道（每面已镶嵌即画，
 * 并按面朝向旋转）+ 物流载体的 12 条棱件（两面都落在 {@link InlayCarrierBlock#edgeStates} 时画；
 * 逻辑 / 普通载体的棱件已移除）。</p>
 *
 * <p>普通通道与棱件不再分通电 / 未通电：通电与否由 overlay 那层的颜色表现（见 {@code CarrierColorHandler}），
 * 所以两者各只有一套模型，全部规则都能落在 blockstate 上。远程通道例外：它的 {@code remote} /
 * {@code remote_powered} 两个状态分别对应同信道有无信号，因此各自引用一套模型。</p>
 *
 * <p>中心体有两种取法：普通 / 逻辑载体由 {@code hub} 控制（对穿时隐藏）；物流载体则按「未编程的面」
 * （{@link CarrierWire#NONE}）各画一份——它没有通道的面要把开口堵上，条件与通道正好相反
 * （见 {@link InlayCarrierBlock#showsCoreOnFace}）。</p>
 */
public final class InlayCarrierBlockStateGenerator {

    private InlayCarrierBlockStateGenerator() {
    }

    /**
     * 默认部件模型：镶嵌载体与逻辑载体共用 {@code carrier/logic} 下的这一套，两边只有物品模型不同
     * （分别由各自的方块注册指定）。
     */
    public static <T extends Block> void generate(
            DataGenContext<Block, T> context, RegistrumBlockModelGenerator provider) {
        generate(context, provider,
                "carrier/logic/core", "carrier/logic/core_powered",
                "carrier/logic/core_cross", "carrier/logic/core_cross_powered",
                "carrier/logic/wire", "carrier/logic/wire_powered", null,
                "carrier/logic/wire_remote", "carrier/logic/wire_remote_powered",
                "carrier/logic/edge", "carrier/logic/edge_powered",
                "carrier/logic/edge_vertical", "carrier/logic/edge_vertical_powered",
                null);
    }

    /**
     * 按指定的模型名生成方块状态（各载体变体共用同一套几何，只是换部件）。
     *
     * <p>物流载体没有 hub 那一支（中心体恒渲染、见下），也没有通电变体（它的面不参与红石），
     * 相应的模型名传 {@code null}。</p>
     *
     * @param coreCrossModel         hub 为 false 时用的「贯通」中心体；没有这个变体时传 {@code null}
     * @param coreCrossPoweredModel  贯通中心体的通电变体；传 {@code null} 时贯通中心体不分通电与否
     * @param corePoweredModel       任意面通电时用的中心体；传 {@code null} 时中心体不分通电与否
     * @param wirePoweredModel       通电通道模型；传 {@code null} 时通道不分通电与否，都用 {@code wireModel}
     * @param wireGlassModel         通道的半透明面板模型（与 {@code wireModel} 同条件、同朝向一起画）；
     *                               只有面板贴图真的带半透明像素时才拆出来，实心通道传 {@code null}
     * @param wireRemoteModel        远程门面的通道模型（{@code wire_remote}，自带珍珠辉光）
     * @param wireRemotePoweredModel 远程门面的通电变体；与中心体同一条件（任意面通电即换用它）；
     *                               传 {@code null} 时远程面不分通电与否
     * @param edgePoweredModel       通电棱件模型；传 {@code null} 时棱件不分通电与否
     * @param edgeVerticalPoweredModel 通电竖棱件模型，同上
     * @param cornerModel            恒渲染的角件（物流载体的固定框架）；没有这个部件时传 {@code null}
     */
    public static <T extends Block> void generate(
            DataGenContext<Block, T> context,
            RegistrumBlockModelGenerator provider,
            String coreModel,
            @Nullable String corePoweredModel,
            @Nullable String coreCrossModel,
            @Nullable String coreCrossPoweredModel,
            String wireModel,
            @Nullable String wirePoweredModel,
            @Nullable String wireGlassModel,
            String wireRemoteModel,
            @Nullable String wireRemotePoweredModel,
            String edgeModel,
            @Nullable String edgePoweredModel,
            String edgeVerticalModel,
            @Nullable String edgeVerticalPoweredModel,
            @Nullable String cornerModel) {
        MultiPartGenerator multipart = MultiPartGenerator.multiPart(context.get());

        // 中心体：普通 / 逻辑载体由 hub 控制（对穿时隐藏）；物流载体的中心体改由「未编程的面」逐面
        // 绘制——它没有通道的面要把开口堵上，条件与通道正好相反，因此不再有 hub 这一支。
        if (InlayCarrierBlock.showsCoreOnFace(context.get())) {
            for (Direction face : Direction.values()) {
                addPart(multipart, coreModel, face,
                        new ConditionBuilder().term(InlayCarrierBlock.property(face), CarrierWire.NONE));
            }
        } else {
            addPart(multipart, coreModel, null, new ConditionBuilder().term(InlayCarrierBlock.HUB, true));
            // 任意面通电时换上通电中心体。条件只能写成「某面 = POWERED」，所以逐面各来一份：
            // 六份几何与贴图完全相同，同时命中也不会看出差别；通电件比普通件外扩 0.025，
            // 稳定盖住下面那份未通电的中心体，不会闪烁。
            if (corePoweredModel != null) {
                for (Direction face : Direction.values()) {
                    addPart(multipart, corePoweredModel, null,
                            new ConditionBuilder()
                                    .term(InlayCarrierBlock.HUB, true)
                                    .term(InlayCarrierBlock.property(face), CarrierWire.POWERED));
                }
            }
            // 与中心体互斥：hub 为 false 表示恰好一对对面已镶嵌、两条通道直接贯通，中心不能再是空的，
            // 换上十字件把中间那段接起来。十字件的四根棱管要沿贯通轴摆，所以三条轴各来一份。
            if (coreCrossModel != null) {
                for (Direction face : List.of(Direction.NORTH, Direction.EAST, Direction.UP)) {
                    Direction opposite = face.getOpposite();
                    addPart(multipart, coreCrossModel,
                            face,
                            termOf(new ConditionBuilder().term(InlayCarrierBlock.HUB, false),
                                            InlayCarrierBlock.property(face),
                                            new CarrierWire[]{CarrierWire.UNPOWERED, CarrierWire.POWERED,
                                                    CarrierWire.REMOTE, CarrierWire.REMOTE_POWERED})
                                    .term(InlayCarrierBlock.property(opposite),
                                            CarrierWire.UNPOWERED, CarrierWire.POWERED,
                                            CarrierWire.REMOTE, CarrierWire.REMOTE_POWERED));
                    // 贯通时任意一面通电就换通电十字件：两档条件即可覆盖（face 通电，或相反面通电）。
                    // 「已镶嵌」含 REMOTE：另一面是远程门时也要能命中通电件。
                    if (coreCrossPoweredModel != null) {
                        addPart(multipart, coreCrossPoweredModel,
                                face,
                                termOf(new ConditionBuilder()
                                                .term(InlayCarrierBlock.HUB, false)
                                                .term(InlayCarrierBlock.property(face), CarrierWire.POWERED),
                                        InlayCarrierBlock.property(opposite),
                                        new CarrierWire[]{CarrierWire.UNPOWERED, CarrierWire.POWERED,
                                                CarrierWire.REMOTE, CarrierWire.REMOTE_POWERED}));
                        addPart(multipart, coreCrossPoweredModel,
                                face,
                                termOf(new ConditionBuilder()
                                                .term(InlayCarrierBlock.HUB, false)
                                                .term(InlayCarrierBlock.property(opposite), CarrierWire.POWERED),
                                        InlayCarrierBlock.property(face),
                                        new CarrierWire[]{CarrierWire.UNPOWERED, CarrierWire.REMOTE,
                                                CarrierWire.REMOTE_POWERED}));
                    }
                }
            }
        }

        // 通道：远程面单独一份（wire_remote）；其余未通电 / 通电各一份模型（颜色已烘进各自的贴图）。
        // 没有通电变体时只用 base 模型，条件并列两个值表示「已镶嵌」——multipart 只能写相等，
        // 这是它表达「非 NONE」的办法。
        // 镶嵌载体的通道额外带 logistics 两套变体（面可按镶嵌材料在逻辑 / 物流样式间切换）。
        boolean inlay = wireModel.startsWith("carrier/inlay/")
                || (wirePoweredModel != null && wirePoweredModel.startsWith("carrier/inlay/"));
        for (Direction face : Direction.values()) {
            // 远程面：普通 / 通电两份模型互斥，条件只看该面自己的状态。
            addPart(multipart, wireRemoteModel, face,
                    new ConditionBuilder().term(InlayCarrierBlock.property(face), CarrierWire.REMOTE));
            if (wireRemotePoweredModel != null) {
                addPart(multipart, wireRemotePoweredModel, face,
                        new ConditionBuilder().term(InlayCarrierBlock.property(face), CarrierWire.REMOTE_POWERED));
            }
            // 通道本身（实心边框）与半透明面板是两个模型、两个渲染层：边框先写深度，面板再混合。
            // Sodium 的 multipart 会对渲染类型并集逐层发射每个子模型的全部 quad；由
            // SimpleBakedModelRenderTypeMixin 按 renderType 过滤后，边框与面板各只出现在自己的层。
            if (wirePoweredModel == null) {
                addWireParts(multipart, face, wireModel, false, inlay,
                        wireGlassModel, CarrierWire.UNPOWERED, CarrierWire.POWERED);
            } else {
                addWireParts(multipart, face, wireModel, false, inlay,
                        wireGlassModel, CarrierWire.UNPOWERED);
                addWireParts(multipart, face, wirePoweredModel, true, inlay,
                        null, CarrierWire.POWERED);
            }
        }

        CarrierWire[] edgeStates = InlayCarrierBlock.edgeStates(context.get());
        // 已镶嵌里「没通电」的那部分（即除掉所有 powered 变体），用来表达通电件的「另一面没通电」。
        CarrierWire[] edgeIdle = Arrays.stream(edgeStates)
                .filter(state -> !state.isPowered())
                .toArray(CarrierWire[]::new);
        for (InlayCarrierBlock.Edge edge : InlayCarrierBlock.edgeShapes(context.get())) {
            String plain = edge.vertical() ? edgeVerticalModel : edgeModel;
            if (edgePoweredModel == null || edgeVerticalPoweredModel == null) {
                addEdge(multipart, edge, plain, edgeStates, edgeStates);
                continue;
            }
            String powered = edge.vertical() ? edgeVerticalPoweredModel : edgePoweredModel;
            // 三份条件互不重叠：都没通电 → 普通；a 通电 → 通电件；a 没通电而 b 通电 → 通电件。
            // 「已镶嵌」按 edgeStates 展开（含 REMOTE），所以远程面参与的棱件也照样画得出来。
            addEdge(multipart, edge, plain, edgeIdle, edgeIdle);
            addEdge(multipart, edge, powered, new CarrierWire[] {CarrierWire.POWERED}, edgeStates);
            addEdge(multipart, edge, powered, edgeIdle, new CarrierWire[] {CarrierWire.POWERED});
        }

        // 角件：物流框架的固定件，任何状态下都画。multipart 不挂 condition 即恒成立。
        if (cornerModel != null) {
            multipart.with(variant(cornerModel, 0, 0));
        }

        // 把组装好的 multipart 交给 provider 落盘。26.1 的 Registrum 不会再替我们
        // 收集返回值，必须显式 accept，否则 blockstate 文件根本不会生成
        // （方块因此没有模型，表现为纹理丢失/错位）。
        provider.blockStateOutput.accept(multipart);
    }

    /**
     * 加通道：统一条件下画实心边框与半透明面板两个模型。
     *
     * <p>两者贴图不同、渲染层也不同（{@code cutout} / {@code translucent}），但几何位置完全重合，
     * 因此朝向与条件必须完全一致；面板传 {@code null} 表示该通道没有半透明部分。</p>
     *
     * <p>Sodium 的 multipart 会对渲染类型并集逐层重复发射子模型。{@code SimpleBakedModelRenderTypeMixin}
     * 让 {@code SimpleBakedModel} 按 {@code renderType} 过滤，避免面板在 cutout 趟被画成不透明。</p>
     */
    private static void addWireParts(
            MultiPartGenerator multipart,
            Direction face,
            String frameModel,
            boolean powered,
            boolean inlay,
            @Nullable String glassModel,
            CarrierWire... states) {
        addWirePart(multipart, face, frameModel, powered, inlay, states);
        if (glassModel != null) {
            addWirePart(multipart, face, glassModel, powered, inlay, states);
        }
    }

    /**
     * 加一个通道部件模型：按面朝向旋转，条件为「该面落在 {@code states}」。
     *
     * <p>通道使用面专用的动态模型：模型自己读邻居决定画普通 wire 还是 port 变体，
     * 几何仍由这里的旋转负责。</p>
     *
     * <p><b>不能用 {@link Variant} 引用模型 id</b>：{@code Variant.bake} 走
     * {@code SimpleModelWrapper} 的普通方块模型路径，而通道模型是
     * {@code {"type": "anvilcraft_doge_plus:carrier_wire"}} 的多态模型，
     * 那条路径既不分派到自定义 codec 也不烘焙，结果是通道完全不渲染。
     * 这里改为把 {@link CarrierWireGeometry} 直接内联进 multipart。</p>
     */
    private static void addWirePart(
            MultiPartGenerator multipart,
            Direction face,
            String model,
            boolean powered,
            boolean inlay,
            CarrierWire... states) {
        ConditionBuilder condition = new ConditionBuilder();
        if (states.length == 1) {
            condition.term(InlayCarrierBlock.property(face), states[0]);
        } else {
            condition.term(InlayCarrierBlock.property(face), states[0],
                    Arrays.copyOfRange(states, 1, states.length));
        }
        multipart.with(condition, wireVariant(model, powered, inlay, face, rotX(face), rotY(face)));
    }

    /**
     * 把手写通道模型内联为 multipart 可用的 {@link MultiVariant}。
     *
     * <p><b>不能用 {@link Variant} 引用模型 id</b>：{@code Variant.bake} 走
     * {@code SimpleModelWrapper} 的普通方块模型路径，而通道模型是
     * {@code {"type": "anvilcraft_doge_plus:carrier_wire"}} 的多态模型，
     * 那条路径既不分派到自定义 codec 也不烘焙，结果是通道完全不渲染。</p>
     *
     * <p>手写 JSON 里的约定：normal / port 一律指向 {@code carrier/logic/wire*} 系列
     * （{@code <model>} 基名 + 可选 {@code _powered} / {@code _port} / {@code _port_powered}），
     * 只有 logistics 两套随载体不同——镶嵌载体额外提供，逻辑 / 物流载体不提供。</p>
     *
     * @param model   手写模型的基名，如 {@code carrier/logic/wire} 或 {@code carrier/logic/wire_powered}
     * @param powered 该份是否通电变体（决定 port 用 {@code _port} 还是 {@code _port_powered}）
     * @param inlay   是否镶嵌载体（决定是否带 logistics 两套变体）
     */
    private static MultiVariant wireVariant(
            String model, boolean powered, boolean inlay, Direction face, int xRot, int yRot) {
        // 手写模型命名规律：
        //   carrier/logic/wire          -> port: wire_port
        //   carrier/logic/wire_powered  -> port: wire_port_powered
        //   carrier/logistics/wire_combined -> port: wire_port_combined
        String base = model.replace("carrier/inlay/", "carrier/logic/");
        String port;
        if (powered) {
            port = base.replace("_powered", "") + "_port_powered";
        } else if (base.endsWith("_combined")) {
            port = base.replace("_combined", "") + "_port_combined";
        } else {
            port = base + "_port";
        }
        CarrierWireGeometry geometry = new CarrierWireGeometry(
                face,
                AnvilCraftDogePlus.of("block/" + base),
                AnvilCraftDogePlus.of("block/" + port),
                inlay ? AnvilCraftDogePlus.of("block/carrier/logistics/wire_combined") : null,
                inlay ? AnvilCraftDogePlus.of("block/carrier/logistics/wire_port_combined") : null);
        CustomBlockStateModelBuilder builder = new CustomBlockStateModelBuilder.Simple(geometry);
        if (xRot != 0) builder = builder.with(VariantMutator.X_ROT.withValue(Quadrant.parseJson(xRot)));
        if (yRot != 0) builder = builder.with(VariantMutator.Y_ROT.withValue(Quadrant.parseJson(yRot)));
        return MultiVariant.of(builder);
    }

    /** 加一条棱件：条件为「a 面落在 {@code aStates} 且 b 面落在 {@code bStates}」。 */
    private static void addEdge(
            MultiPartGenerator multipart,
            InlayCarrierBlock.Edge edge,
            String model,
            CarrierWire[] aStates,
            CarrierWire[] bStates) {
        ConditionBuilder condition = new ConditionBuilder();
        condition.term(InlayCarrierBlock.property(edge.a()), aStates[0],
                Arrays.copyOfRange(aStates, 1, aStates.length));
        condition.term(InlayCarrierBlock.property(edge.b()), bStates[0],
                Arrays.copyOfRange(bStates, 1, bStates.length));
        multipart.with(condition, variant(model, edge.xRot(), edge.yRot()));
    }

    /** 加一个按面旋转的部件；{@code face} 为 null 时不旋转。 */
    private static void addPart(
            MultiPartGenerator multipart,
            String model,
            @Nullable Direction face,
            ConditionBuilder condition) {
        int xRot = face == null ? 0 : rotX(face);
        int yRot = face == null ? 0 : rotY(face);
        multipart.with(condition, variant(model, xRot, yRot));
    }

    /** 多值条件：ConditionBuilder.term 只接受「首值 + 可变参数」，数组需自行展开。 */
    private static ConditionBuilder termOf(
            ConditionBuilder condition, Property<CarrierWire> property, CarrierWire[] states) {
        condition.term(property, states[0], Arrays.copyOfRange(states, 1, states.length));
        return condition;
    }

    /** 引用 hand-written（Blockbench 导出）的既有模型，并按角度设置朝向。 */
    private static MultiVariant variant(String path, int xRot, int yRot) {
        Identifier id = AnvilCraftDogePlus.of("block/" + path);
        Variant variant = new Variant(id);
        if (xRot != 0) variant = variant.withXRot(Quadrant.parseJson(xRot));
        if (yRot != 0) variant = variant.withYRot(Quadrant.parseJson(yRot));
        return BlockModelGenerators.variant(variant);
    }

    /** 与 multipart 朝向旋转一致：上/下仅用 x，其余仅用 y。 */
    private static int rotX(Direction face) {
        return switch (face) {
            case DOWN -> 90;
            case UP -> 270;
            default -> 0;
        };
    }

    private static int rotY(Direction face) {
        return switch (face) {
            case EAST -> 90;
            case SOUTH -> 180;
            case WEST -> 270;
            default -> 0;
        };
    }
}
