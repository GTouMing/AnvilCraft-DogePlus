package dev.anvilcraft.gtouming.doge_plus.client.gui.screen;

import dev.anvilcraft.gtouming.doge_plus.util.KeyModifiers;

import dev.anvilcraft.gtouming.doge_plus.block.entity.chute.AbstractChuteBlockEntity;
import dev.dubhe.anvilcraft.api.itemhandler.SlotItemHandlerWithFilter;
import dev.dubhe.anvilcraft.client.gui.component.EnableFilterButton;
import dev.dubhe.anvilcraft.client.gui.screen.BaseMachineScreen;
import dev.dubhe.anvilcraft.client.gui.screen.IFilterScreen;
import dev.dubhe.anvilcraft.init.item.ModItems;
import dev.dubhe.anvilcraft.inventory.BaseChuteMenu;
import dev.dubhe.anvilcraft.item.property.component.FilterContent;
import dev.dubhe.anvilcraft.network.SlotDisableChangePacket;
import dev.dubhe.anvilcraft.network.SlotFilterChangePacket;
import dev.dubhe.anvilcraft.network.SlotFilterMaxStackSizeChangePacket;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

public abstract class AbstractChuteScreen<T extends BaseChuteMenu<?>> extends BaseMachineScreen<T> implements IFilterScreen<T> {
    private static final Identifier CONTAINER_LOCATION =
            Identifier.parse("anvilcraft:textures/gui/machine/background/chute.png");
    private final BiFunction<Integer, Integer, EnableFilterButton> enableFilterButtonSupplier =
            this.getEnableFilterButtonSupplier(134, 36);
    private EnableFilterButton enableFilterButton;

    public AbstractChuteScreen(T menu, Inventory playerInventory, Component title) {
        // 必须用三参构造器：BaseMachineScreen 的四参重载后两位是「方向按钮的 x/y」，
        // 误传 176/166 会把按钮顶到界面右下角外沿（imageWidth/Height 另有默认值 176/166）。
        super(menu, playerInventory, title);
    }

    protected abstract boolean shouldSkipDirection(Direction direction);

    @Override
    protected void init() {
        super.init();
        if (getMenu().getMachine() instanceof AbstractChuteBlockEntity be) {
            if (this.getDirectionButton() != null) {
                this.getDirectionButton().setDirection(be.getDirection());
            }
        }
        for (Direction value : Direction.values()) {
            if (shouldSkipDirection(value)) {
                if (this.getDirectionButton() != null) {
                    this.getDirectionButton().skip(value);
                }
            }
        }
        this.enableFilterButton = enableFilterButtonSupplier.apply(this.leftPos, this.topPos);
        this.addRenderableWidget(this.enableFilterButton);
    }

    @Override
    protected void updateSlotWidgets() {
        List<SlotWidget> widgets = new ArrayList<>();
        for (Slot slot : this.getMenu().slots) {
            widgets.add(this.createFilterSlotWidget(slot, this.minecraft, this.getImageWidth(), this.leftPos, this.topPos));
        }
        this.setSlotWidgets(widgets);
    }

    /**
     * 只画容器背景图。
     *
     * <p>26.1 的分层是：{@code extractRenderState} → {@code extractContents}（父类负责
     * labels / 槽位 / 槽位高亮 / 前景事件）→ {@code extractBackground}（本类只负责贴图）。
     * 早期移植把它写成了 {@code extractContents} 且没有调 {@code super}，
     * 结果把槽位、物品和按钮一起吞掉了——表现为 UI 里只剩一张背景图。</p>
     */
    @Override
    public void extractBackground(GuiGraphicsExtractor guiGraphics) {
        super.extractBackground(guiGraphics);
        guiGraphics.blit(GuiPipeline.TEXTURED, CONTAINER_LOCATION, this.leftPos, this.topPos, 0, 0,
                this.imageWidth, this.imageHeight, 256, 256);
    }

    @Override
    public T getFilterMenu() {
        return getMenu();
    }

    /** 26.1 移除了 Screen.hasShiftDown，改查按键绑定状态。 */
    protected static boolean isShiftDown() {
        return KeyModifiers.isShiftDown();
    }

    @Override
    public void flush() {
        this.enableFilterButton.flush();
    }

    @Override
    protected void slotClicked(SlotWidget slotWidget, int slotId, int mouseButton, ContainerInput input) {
        Slot slot = slotWidget == null ? null : slotWidget.slot();
        if (slot instanceof SlotItemHandlerWithFilter && slot.getItem().isEmpty()) {
            ItemStack carriedItem = getMenu().getCarried().copy();
            int realSlotId = slot.getContainerSlot();
            if (!carriedItem.isEmpty() && getMenu().isFilterEnabled()) {
                final ItemStack filter = getMenu().getFilter(realSlotId);
                if (getMenu().isSlotDisabled(realSlotId)) {
                    ClientPacketDistributor.sendToServer(new SlotDisableChangePacket(realSlotId, false));
                    getMenu().setSlotDisabled(realSlotId, false);
                }
                if (carriedItem.is(ModItems.FILTER) && (filter.isEmpty() || !FilterContent.filter(filter, carriedItem, false))) return;
                ClientPacketDistributor.sendToServer(new SlotFilterChangePacket(realSlotId, carriedItem));
                getMenu().setFilter(realSlotId, carriedItem);
                slot.set(carriedItem);
            } else if (KeyModifiers.isShiftDown()) {
                ClientPacketDistributor.sendToServer(new SlotDisableChangePacket(realSlotId, carriedItem.isEmpty() && !getMenu().isSlotDisabled(realSlotId)));
            }
        }
        super.slotClicked(slotWidget, slotId, mouseButton, input);
    }

    @Override
    public int getOffsetX() {
        return (this.width - this.imageWidth) / 2;
    }

    @Override
    public int getOffsetY() {
        return (this.height - this.imageHeight) / 2;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        Slot slot = this.getRawHoveredSlot();
        if (slot instanceof SlotItemHandlerWithFilter filterSlot && filterSlot.isFilter() && scrollY != 0) {
            int slotIndex = slot.getContainerSlot();
            int currentLimit = this.getSlotLimit(slotIndex);
            int scrollSpeed = KeyModifiers.isShiftDown() ? 5 : 1;
            int newLimit = currentLimit + (scrollY > 0 ? scrollSpeed : -scrollSpeed);
            newLimit = Math.clamp(newLimit, 1, 64);
            if (newLimit != currentLimit) {
                this.setSlotLimit(slotIndex, newLimit);
                ClientPacketDistributor.sendToServer(new SlotFilterMaxStackSizeChangePacket(slotIndex, newLimit));
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
}