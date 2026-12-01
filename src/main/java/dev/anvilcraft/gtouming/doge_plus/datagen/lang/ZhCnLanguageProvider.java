package dev.anvilcraft.gtouming.doge_plus.datagen.lang;

import dev.anvilcraft.gtouming.doge_plus.AnvilCraftDogePlus;
import net.minecraft.data.PackOutput;
import net.neoforged.neoforge.common.data.LanguageProvider;

/**
 * 简体中文（zh_cn）语言文件生成器。
 * <p>Registrum 的 {@code RegistrumLangProvider} 只输出 en_us/en_ud，故 zh_cn 走 vanilla
 * {@link LanguageProvider}，输出 {@code assets/anvilcraft_doge_plus/lang/zh_cn.json}。</p>
 */
public class ZhCnLanguageProvider extends LanguageProvider {

    public ZhCnLanguageProvider(PackOutput packOutput) {
        super(packOutput, AnvilCraftDogePlus.MOD_ID, "zh_cn");
    }

    @Override
    protected void addTranslations() {
        // ===== 方块 =====
        add("block.anvilcraft_doge_plus.chute_dispenser", "溜槽发射器");
        add("block.anvilcraft_doge_plus.chute_dropper", "溜槽投掷器");
        add("block.anvilcraft_doge_plus.magnetic_chute_dispenser", "磁性溜槽发射器");
        add("block.anvilcraft_doge_plus.magnetic_chute_dropper", "磁性溜槽投掷器");
        add("block.anvilcraft_doge_plus.doge_anvil", "Doge 砧");
        add("block.anvilcraft_doge_plus.giant_doge_anvil", "巨型 Doge 砧");
        add("block.anvilcraft_doge_plus.inlay_table", "镶嵌台");
        add("block.anvilcraft_doge_plus.inlay_crafting_table", "镶合台");
        add("block.anvilcraft_doge_plus.doge_steel_block", "Doge 钢块");
        add("block.anvilcraft_doge_plus.inlay_carrier", "镶嵌载体");
        add("block.anvilcraft_doge_plus.logic_carrier", "逻辑载体");
        add("block.anvilcraft_doge_plus.logistics_carrier", "物流载体");
        // ===== 容器标题 =====
        add("container.anvilcraft_doge_plus.chute_dispenser", "溜槽发射器");
        add("container.anvilcraft_doge_plus.chute_dropper", "溜槽投掷器");
        add("container.anvilcraft_doge_plus.magnetic_chute_dispenser", "磁性溜槽发射器");
        add("container.anvilcraft_doge_plus.magnetic_chute_dropper", "磁性溜槽投掷器");

        // ===== GUI =====
        add("gui.anvilcraft_doge_plus.jei.inlay", "镶嵌");
        add("gui.anvilcraft_doge_plus.jei.inlay_crafting", "镶嵌合成");
        add("gui.anvilcraft_doge_plus.jei.inlay_smithing", "镶嵌锻造");
        add("gui.anvilcraft_doge_plus.jei.inlay_crafting.property_requirement", "此配方按属性指定镶孔：");
        add("gui.anvilcraft_doge_plus.jei.inlay_crafting.property_any_of", "（以下任一属性 ×%s）");
        add("gui.anvilcraft_doge_plus.jei.inlay_crafting.property_times", " ×%s");
        add("gui.anvilcraft_doge_plus.jei.inlay_crafting.chance", "概率：%s%%");
        add("gui.anvilcraft_doge_plus.jei.inlay_crafting.transcendium.enchantments", "魔咒数量为 %s");
        add("gui.anvilcraft_doge_plus.jei.inlay_crafting.transcendium.enchantments_at_least", "%s 及以上");
        add("gui.anvilcraft_doge_plus.jei.inlay_crafting.transcendium.amount", "数量为魔咒数量 × %s");
        add("gui.anvilcraft_doge_plus.jei.inlay_crafting.transcendium.probability", "概率：(%s × (魔咒数量)) / 100");
        add("gui.anvilcraft_doge_plus.jei.inlay_crafting.shulker_count", "已镶潜影盒数为 %s");
        add("gui.anvilcraft_doge_plus.jei.inlay_crafting.void_matter_count", "已镶虚空物质块数为 %s");

        // ===== Tooltips =====
        add("tooltip.anvilcraft_doge_plus.inlay_property.fire_proof", "耐火：不会被烧毁");
        add("tooltip.anvilcraft_doge_plus.inlay_property.magnetic", "磁性：具有引力，激活时具有斥力");
        add("tooltip.anvilcraft_doge_plus.inlay_property.high_temp", "高温：在熔岩或火中越久，累加伤害越高；攻击时消耗累加伤害");
        add("tooltip.anvilcraft_doge_plus.inlay_property.high_temp_amount", "高温：当前累加伤害 %s");
        add("tooltip.anvilcraft_doge_plus.inlay_property.cold_forged", "冷锻：在水中或细雪中缓慢回复耐久");
        add("tooltip.anvilcraft_doge_plus.inlay_property.eternal", "永恒：无法破坏，免疫火焰、爆炸、仙人掌、时间与虚空");
        add("tooltip.anvilcraft_doge_plus.inlay_property.nirvana", "涅槃：死亡时触发图腾，然后该镶嵌材料碎裂");
        add("tooltip.anvilcraft_doge_plus.inlay_property.defense", "防御：手持或装备时提升 2 点盔甲值");
        add("tooltip.anvilcraft_doge_plus.inlay_property.life", "生命：手持或装备时提升 2 点生命上限");
        add("tooltip.anvilcraft_doge_plus.inlay_property.attack", "攻击：手持或装备时提升 2 点攻击力");
        add("tooltip.anvilcraft_doge_plus.inlay_property.enchant", "附魔：镶嵌时合并附魔，移除时提取附魔");
        add("tooltip.anvilcraft_doge_plus.inlay_property.effect", "效果：手持、装备或放置时提供药水效果");
        add("tooltip.anvilcraft_doge_plus.inlay_property.output", "输出：该面输出红石信号");
        add("tooltip.anvilcraft_doge_plus.inlay_property.input", "输入：该面输入红石信号");
        add("tooltip.anvilcraft_doge_plus.inlay_property.not_gate", "非门：该面输出反面输入的反信号");
        add("tooltip.anvilcraft_doge_plus.inlay_property.and_gate", "与门：该面输出邻面输入的与信号（按序查找）");
        add("tooltip.anvilcraft_doge_plus.inlay_property.counter_gate", "计数门：累计输入脉冲，达到设定次数时输出 1 tick 的红石信号");
        add("tooltip.anvilcraft_doge_plus.inlay_property.latch_gate", "锁存门：收到输入则记录并输出该信号，再收到则清除");
        add("tooltip.anvilcraft_doge_plus.inlay_property.delay_gate", "延时门：收到输入起输出该信号，持续设定 tick 数");
        add("tooltip.anvilcraft_doge_plus.inlay_property.delay_input_gate", "延时输入门：记录输入信号，等待设定 tick 数后作为本面的输入向本方块其它门送出 1 tick");
        add("tooltip.anvilcraft_doge_plus.inlay_property.remote", "远程门：同信道编号的远程面互连为一条总线；红石侧为双向导线，物品侧提供远程取货");
        add("tooltip.anvilcraft_doge_plus.inlay_property.generator", "发电：放置后产生 %s kW 电力");
        add("tooltip.anvilcraft_doge_plus.inlay_property.insert", "存入：将物品存入面朝的容器");
        add("tooltip.anvilcraft_doge_plus.inlay_property.craft_insert", "合成存入：在存入前尝试用取出源中的材料合成过滤物品，无法合成时回退普通存入");
        add("tooltip.anvilcraft_doge_plus.inlay_property.extract", "取出：从面朝的容器取出物品");
        add("tooltip.anvilcraft_doge_plus.inlay_property.resonance", "共鸣：增强其他镶孔的部分材料属性");
        add("tooltip.anvilcraft_doge_plus.inlay_property.resonance.cold_forged", "✦冷锻：在水中或细雪中较快回复耐久（仅耐久物品生效）");
        add("tooltip.anvilcraft_doge_plus.inlay_property.resonance.high_temp", "✦高温：在熔岩或火中越久，累加的伤害越高；攻击时缓慢消耗累加的伤害");
        add("tooltip.anvilcraft_doge_plus.inlay_property.resonance.nirvana", "✦涅槃：死亡时触发图腾，然后该材料 50% 的概率碎裂");
        add("tooltip.anvilcraft_doge_plus.inlay_property.resonance.defense", "✦防御：手持或装备时提升 4 点盔甲值");
        add("tooltip.anvilcraft_doge_plus.inlay_property.resonance.life", "✦生命：手持或装备时提升 4 点生命上限");
        add("tooltip.anvilcraft_doge_plus.inlay_property.resonance.attack", "✦攻击：手持或装备时提升 4 点攻击力");
        add("tooltip.anvilcraft_doge_plus.inlay_property.resonance.enchant", "✦附魔：镶嵌时合并附魔并有 50% 概率提升 1 级，移除时 50% 概率提取附魔");
        add("tooltip.anvilcraft_doge_plus.inlay_details", "按住 [Shift] 查看镶嵌信息");
        add("tooltip.anvilcraft_doge_plus.inlay_sockets_truncated", "…其余 %1$s 个镶孔未显示（共 %2$s 个）");
        add("tooltip.anvilcraft_doge_plus.material_attributes", "镶嵌属性：");
        add("tooltip.anvilcraft_doge_plus.pattern_inlay", "镶嵌：%s");

        // ===== 物品描述行（仿前置 tooltip.anvilcraft.item.<id>，代码按物品 id 自动查找） =====
        add("tooltip.anvilcraft_doge_plus.item.doge_steel_ingot", "一块可塑性良好的铁");
        add("tooltip.anvilcraft_doge_plus.item.doge_steel_block", "一大块可塑性良好的铁");
        add("tooltip.anvilcraft_doge_plus.item.chute_dispenser", "溜槽与发射器结合；最多九倍发射量");
        add("tooltip.anvilcraft_doge_plus.item.chute_dropper", "溜槽与投掷器结合；最多九倍投掷量");
        add("tooltip.anvilcraft_doge_plus.item.magnetic_chute_dispenser", "磁性溜槽与发射器结合；最多九倍发射量");
        add("tooltip.anvilcraft_doge_plus.item.magnetic_chute_dropper", "磁性溜槽与投掷器结合；最多九倍投掷量");
        add("tooltip.anvilcraft_doge_plus.item.doge_anvil", "试试喂它生肉？");
        add("tooltip.anvilcraft_doge_plus.item.giant_doge_anvil", "大狗砧");
        add("tooltip.anvilcraft_doge_plus.item.doge_magnet", "更强大的手持磁铁");
        add("tooltip.anvilcraft_doge_plus.item.mobile_silencer", "头戴式主动消音器");
        add("tooltip.anvilcraft_doge_plus.item.inlay_carrier", "逻辑和物流载体的材料");
        add("tooltip.anvilcraft_doge_plus.item.logic_carrier", "更方便地传递红石信号");
        add("tooltip.anvilcraft_doge_plus.item.logistics_carrier", "更方便地传输物品");
        add("tooltip.anvilcraft_doge_plus.item.inlay_table", "执行镶嵌配方");
        add("tooltip.anvilcraft_doge_plus.item.inlay_crafting_table", "执行镶合配方");

        // ===== 头戴铁砧锤检查信息 =====
        add("tooltip.anvilcraft_doge_plus.inspection.sockets", "镶孔：%1$s/%2$s");
        add("tooltip.anvilcraft_doge_plus.inspection.empty", "未镶嵌");
        add("tooltip.anvilcraft_doge_plus.inspection.face_empty", "%1$s：未镶嵌");
        add("tooltip.anvilcraft_doge_plus.inspection.line_material", "%1$s：%2$s");
        add("tooltip.anvilcraft_doge_plus.inspection.line_gate", "%1$s：%2$s（%3$s）");
        add("tooltip.anvilcraft_doge_plus.inspection.signal", "信号：%s");
        add("tooltip.anvilcraft_doge_plus.inspection.value", "设定：%s");
        add("tooltip.anvilcraft_doge_plus.inspection.channel", "信道：%s");
        add("tooltip.anvilcraft_doge_plus.inspection.counted", "已计数：%s");
        add("tooltip.anvilcraft_doge_plus.inspection.elapsed", "已计时：%s");
        add("tooltip.anvilcraft_doge_plus.inspection.throughput", "物流量：%s");
        add("tooltip.anvilcraft_doge_plus.inspection.filter", "过滤：%s");
        add("tooltip.anvilcraft_doge_plus.inspection.filter_none", "无");
        add("tooltip.anvilcraft_doge_plus.inspection.gate.not_gate", "非门");
        add("tooltip.anvilcraft_doge_plus.inspection.gate.and_gate", "与门");
        add("tooltip.anvilcraft_doge_plus.inspection.gate.output", "输出");
        add("tooltip.anvilcraft_doge_plus.inspection.gate.input", "输入");
        add("tooltip.anvilcraft_doge_plus.inspection.gate.counter_gate", "计数门");
        add("tooltip.anvilcraft_doge_plus.inspection.gate.latch_gate", "锁存门");
        add("tooltip.anvilcraft_doge_plus.inspection.gate.delay_gate", "延时门");
        add("tooltip.anvilcraft_doge_plus.inspection.gate.delay_input_gate", "延时输入门");
        add("tooltip.anvilcraft_doge_plus.inspection.gate.remote", "远程门");
        add("tooltip.anvilcraft_doge_plus.inspection.transfer.none", "清除");
        add("tooltip.anvilcraft_doge_plus.inspection.transfer.insert", "存入");
        add("tooltip.anvilcraft_doge_plus.inspection.transfer.craft_insert", "合成存入");
        add("tooltip.anvilcraft_doge_plus.inspection.transfer.extract", "取出");
        add("tooltip.anvilcraft_doge_plus.inspection.dir.down", "下");
        add("tooltip.anvilcraft_doge_plus.inspection.dir.up", "上");
        add("tooltip.anvilcraft_doge_plus.inspection.dir.north", "北");
        add("tooltip.anvilcraft_doge_plus.inspection.dir.south", "南");
        add("tooltip.anvilcraft_doge_plus.inspection.dir.west", "西");
        add("tooltip.anvilcraft_doge_plus.inspection.dir.east", "东");

        // ===== 消息 =====
        add("message.anvilcraft_doge_plus.doge_anvil.growth", "成长值 %1$s/%2$s");
        add("message.anvilcraft_doge_plus.doge_anvil.no_space", "空间不足，无法成长为巨型 Doge 砧");

        // ===== 物品栏标签页 =====
        add("itemGroup.anvilcraft_doge_plus.doge_plus", "铁砧工艺：Doge+");

        // ===== 物品 =====
        // Registrum 只为 en_us 自动生成 block.* 与 item.* 两份；zh_cn 走 vanilla LanguageProvider，
        // 方块物品的 item.* 必须在这里显式重复一遍，否则方块物品名会显示为未翻译的原始 key。
        add("item.anvilcraft_doge_plus.chute_dispenser", "溜槽发射器");
        add("item.anvilcraft_doge_plus.chute_dropper", "溜槽投掷器");
        add("item.anvilcraft_doge_plus.magnetic_chute_dispenser", "磁性溜槽发射器");
        add("item.anvilcraft_doge_plus.magnetic_chute_dropper", "磁性溜槽投掷器");
        add("item.anvilcraft_doge_plus.doge_anvil", "Doge 砧");
        add("item.anvilcraft_doge_plus.giant_doge_anvil", "巨型 Doge 砧");
        add("item.anvilcraft_doge_plus.inlay_table", "镶嵌台");
        add("item.anvilcraft_doge_plus.inlay_crafting_table", "镶合台");
        add("item.anvilcraft_doge_plus.doge_steel_block", "Doge 钢块");
        add("item.anvilcraft_doge_plus.inlay_carrier", "镶嵌载体");
        add("item.anvilcraft_doge_plus.logic_carrier", "逻辑载体");
        add("item.anvilcraft_doge_plus.logistics_carrier", "物流载体");
        add("item.anvilcraft_doge_plus.doge_steel_ingot", "Doge 钢锭");
        add("item.anvilcraft_doge_plus.doge_magnet", "手持 Doge 磁铁");
        add("item.anvilcraft_doge_plus.mobile_silencer", "移动式消音器");

        // ===== 实体 =====
        add("entity.anvilcraft_doge_plus.flying_anvil", "飞行铁砧");
        add("entity.anvilcraft_doge_plus.doge_node", "Doge 节点");

        // ===== 按键 =====
        add("key.categories.anvilcraft_doge_plus", "铁砧工艺：Doge+");
        add("key.anvilcraft_doge_plus.open_silencer", "打开消音器");

        // ===== 逻辑载体轮盘 =====
        add("wheel.anvilcraft_doge_plus.gate.none", "清除");
        add("wheel.anvilcraft_doge_plus.gate.not_gate", "非门");
        add("wheel.anvilcraft_doge_plus.gate.and_gate", "与门");
        add("wheel.anvilcraft_doge_plus.gate.output", "输出门");
        add("wheel.anvilcraft_doge_plus.gate.input", "输入门");
        add("wheel.anvilcraft_doge_plus.gate.counter_gate", "计数门");
        add("wheel.anvilcraft_doge_plus.gate.latch_gate", "锁存门");
        add("wheel.anvilcraft_doge_plus.gate.delay_gate", "延时门");
        add("wheel.anvilcraft_doge_plus.gate.delay_input_gate", "延时输入门");
        add("wheel.anvilcraft_doge_plus.gate.remote", "远程门");

        // ===== 物流载体轮盘 =====
        add("wheel.anvilcraft_doge_plus.transfer.none", "清除");
        add("wheel.anvilcraft_doge_plus.transfer.insert", "存入");
        add("wheel.anvilcraft_doge_plus.transfer.craft_insert", "合成存入");
        add("wheel.anvilcraft_doge_plus.transfer.extract", "取出");
    }
}
