package dev.anvilcraft.gtouming.doge_plus.client.gui.screen;

import dev.anvilcraft.gtouming.doge_plus.client.gui.widget.MobileSilencerButton;
import dev.anvilcraft.gtouming.doge_plus.item.MobileSilencer;
import dev.anvilcraft.gtouming.doge_plus.network.SilencerUpdatePacket;
import it.unimi.dsi.fastutil.Pair;
import lombok.Getter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class MobileSilencerScreen extends Screen {
    /**
     * 记录「附近播放次数」的半径（格）。
     *
     * <p>主动消音器是方块 GUI，按 {@code blockEntity.shape()} 内的播放次数排序；移动式消音器是手持
     * 物品打开的界面、没有方块坐标，这里退化为「玩家一定半径内」。</p>
     */
    private static final double NEARBY_RADIUS = 16.0;

    /**
     * 监听附近播放的音效：界面打开期间统计各音效的播放次数，作为「由近到远」排序的依据。
     *
     * <p>由 {@code ClientEventHandler} 转发调用（本类不是事件订阅者）。用
     * {@code LOWEST} + {@code receiveCanceled}：被其它逻辑取消的播放也应计入，
     * 否则统计会明显偏少（与前置 {@code ActiveSilencerScreen#recordCanceledSound} 同策略）。</p>
     */
    public static void recordNearbySound(PlayLevelSoundEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!(minecraft.screen instanceof MobileSilencerScreen screen)) return;
        if (event.getSound() == null || minecraft.player == null || minecraft.level == null) return;
        if (!minecraft.level.dimension().equals(event.getLevel().dimension())) return;
        Vec3 pos;
        if (event instanceof PlayLevelSoundEvent.AtEntity atEntity) {
            pos = atEntity.getEntity().position();
        } else if (event instanceof PlayLevelSoundEvent.AtPosition atPosition) {
            pos = atPosition.getPosition();
        } else {
            return;
        }
        if (pos.distanceToSqr(minecraft.player.position()) > NEARBY_RADIUS * NEARBY_RADIUS) return;
        Identifier sound = event.getSound().value().location();
        minecraft.execute(() -> {
            if (minecraft.screen == screen) screen.soundCounts.merge(sound, 1, Integer::sum);
        });
    }
    private static final int IMAGE_WIDTH = 256;
    private static final int IMAGE_HEIGHT = 166;
    private static final int SCROLL_BAR_HEIGHT = 120;
    private static final int SCROLL_BAR_TOP = 35;
    private static final int START_LEFT_X = 6;
    private static final int START_RIGHT_X = 132;
    private static final int SCROLL_BAR_LEFT_X = 120;
    private static final int SCROLL_BAR_RIGHT_X = 245;
    private static final int SCROLL_BAR_WIDTH = 5;
    private static final int SCROLLER_HEIGHT = 9;
    public static final int SOUND_FILTERED = 0;
    public static final int SOUND_MUTED = 1;

    private final ItemStack stack;
    private int leftScrollOff;
    private int rightScrollOff;
    @Getter
    private String filterText = "";
    private boolean isDraggingLeft;
    private boolean isDraggingRight;
    private final List<Pair<Identifier, Component>> allSounds = new ArrayList<>();
    private final List<Pair<Identifier, Component>> filteredSounds = new ArrayList<>();
    private final List<Pair<Identifier, Component>> mutedSounds = new ArrayList<>();
    /** 每个音效在本方块范围内的播放次数：由近到远排序的依据（与前置 ActiveSilencerScreen 一致）。 */
    private final java.util.Map<Identifier, Integer> soundCounts = new java.util.HashMap<>();
    /** 当前排序规则：按播放次数降序，次数相同按 id 字典序。 */
    private java.util.Comparator<Pair<Identifier, Component>> soundOrder =
            java.util.Comparator.comparing(sound -> sound.left().toString());

    private int leftPos;
    private int topPos;

    public MobileSilencerScreen(ItemStack stack) {
        super(Component.translatable("item.anvilcraft_doge_plus.mobile_silencer"));
        this.stack = stack;
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - IMAGE_WIDTH) / 2;
        this.topPos = (this.height - IMAGE_HEIGHT) / 2;

        // 从 ItemStack 加载已静音列表
        loadMutedFromStack();

        int buttonTop = topPos + SCROLL_BAR_TOP;
        for (int i = 0; i < 8; i++) {
            int idx = i;
            this.addRenderableWidget(new MobileSilencerButton(leftPos + START_LEFT_X, buttonTop, i, SOUND_FILTERED,
                    b -> onAllSoundButtonClick(idx), this, "add")).setWidth(112);
            buttonTop += 15;
        }
        buttonTop = topPos + SCROLL_BAR_TOP;
        for (int i = 0; i < 8; i++) {
            int idx = i;
            this.addRenderableWidget(new MobileSilencerButton(leftPos + START_RIGHT_X, buttonTop, i, SOUND_MUTED,
                    b -> onMutedSoundButtonClick(idx), this, "remove"));
            buttonTop += 15;
        }

        this.addRenderableWidget(new EditBox(Objects.requireNonNull(this.minecraft).font,
                leftPos + 78, topPos + 19, 100, 12, Component.empty()))
                .setResponder(this::onSearchTextChange);

        // 刷新按钮：按「由近到远」（本方块范围内的播放次数）重新排序两个列表。
        // 坐标与前置 ActiveSilencerScreen 一致：放在 166 高的界面框下方（+170）。
        this.addRenderableWidget(net.minecraft.client.gui.components.Button
                .builder(Component.translatable("screen.anvilcraft.active_silencer.refresh"),
                        button -> this.refreshSoundOrder())
                .bounds(leftPos + 78, topPos + 170, 100, 20)
                .build());

        SoundManager manager = Minecraft.getInstance().getSoundManager();
        BuiltInRegistries.SOUND_EVENT.stream()
                .map(it -> Pair.of(it.location(), manager.getSoundEvent(it.location())))
                .filter(it -> it.second() != null)
                .filter(it -> it.second().getSubtitle() != null)
                .forEach(it -> allSounds.add(Pair.of(it.first(), it.second().getSubtitle())));
        // 打开时也按当前记录到的播放次数排序（与前置一致）。
        allSounds.sort(soundOrder);
        mutedSounds.sort(soundOrder);
        filteredSounds.addAll(allSounds);
        filteredSounds.removeAll(mutedSounds);
    }

    /**
     * 重新计算排序：按「本方块范围内的播放次数」降序，次数相同按音效 id 字典序。
     *
     * <p>与前置 {@code ActiveSilencerScreen#refreshSoundOrder} 一致：两个列表都要排，
     * 否则左侧可选列表与右侧已静音列表的顺序会对不上。</p>
     */
    private void refreshSoundOrder() {
        java.util.Map<Identifier, Integer> counts = java.util.Map.copyOf(this.soundCounts);
        this.soundOrder = java.util.Comparator
                .<Pair<Identifier, Component>>comparingInt(sound -> counts.getOrDefault(sound.left(), 0))
                .reversed()
                .thenComparing(sound -> sound.left().toString());
        this.allSounds.sort(this.soundOrder);
        this.mutedSounds.sort(this.soundOrder);
        this.rightScrollOff = 0;
        this.refreshSoundList();
    }

    private void loadMutedFromStack() {
        SoundManager manager = Minecraft.getInstance().getSoundManager();
        for (Identifier sound : MobileSilencer.getMutedSounds(stack)) {
            WeighedSoundEvents events = manager.getSoundEvent(sound);
            if (events == null || events.getSubtitle() == null) continue;
            mutedSounds.add(Pair.of(sound, events.getSubtitle()));
        }
    }

    @Override
    public void onClose() {
        // 关闭时同步到服务端
        var sounds = new ArrayList<Identifier>();
        for (var pair : mutedSounds) {
            sounds.add(pair.left());
        }
        MobileSilencer.setMutedSounds(stack, sounds);
        ClientPacketDistributor.sendToServer(new SilencerUpdatePacket(sounds));
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ===== 搜索 =====

    private void onSearchTextChange(String text) {
        leftScrollOff = 0;
        filteredSounds.clear();
        this.filterText = text;
        if (text.isEmpty()) {
            filteredSounds.addAll(allSounds);
            filteredSounds.removeAll(mutedSounds);
            return;
        }
        if (text.startsWith("#")) {
            String search = text.substring(1);
            allSounds.stream()
                    .filter(it -> it.left().toString().contains(search))
                    .filter(it -> mutedSounds.stream().noneMatch(m -> m.left().equals(it.first())))
                    .forEach(filteredSounds::add);
        } else if (text.startsWith("~")) {
            try {
                java.util.regex.Pattern search = java.util.regex.Pattern.compile(text.substring(1));
                allSounds.stream()
                        .filter(it -> search.matcher(it.left().toString()).matches())
                        .filter(it -> mutedSounds.stream().noneMatch(m -> m.left().equals(it.first())))
                        .forEach(filteredSounds::add);
            } catch (Exception ignored) {
            }
        } else {
            allSounds.stream()
                    .filter(it -> it.right().getString().contains(text))
                    .filter(it -> mutedSounds.stream().noneMatch(m -> m.left().equals(it.first())))
                    .forEach(filteredSounds::add);
        }
    }

    private void refreshSoundList() {
        onSearchTextChange(filterText);
    }

    // ===== 按钮 =====

    private void onAllSoundButtonClick(int selectedIndex) {
        int idx = selectedIndex + leftScrollOff;
        if (idx >= filteredSounds.size()) return;
        Identifier sound = filteredSounds.get(idx).left();
        addMutedSound(sound);
        refreshSoundList();
    }

    private void onMutedSoundButtonClick(int selectedIndex) {
        int idx = selectedIndex + rightScrollOff;
        if (idx >= mutedSounds.size()) return;
        Identifier sound = mutedSounds.get(idx).left();
        removeMutedSound(sound);
        refreshSoundList();
    }

    void addMutedSound(Identifier sound) {
        SoundManager manager = Minecraft.getInstance().getSoundManager();
        WeighedSoundEvents event = manager.getSoundEvent(sound);
        if (event == null) return;
        mutedSounds.add(Pair.of(sound, event.getSubtitle() == null ? Component.empty() : event.getSubtitle()));
        // 追加后按当前顺序重排，否则「已静音」列表会按操作先后堆积，
        // 与左侧同源列表的顺序发散（表现为两个列表不幂等）。
        mutedSounds.sort(soundOrder);
    }

    void removeMutedSound(Identifier sound) {
        mutedSounds.removeIf(it -> it.left().equals(sound));
    }

    // ===== 查询 =====

    public Component getSoundTextAt(int index, int variant) {
        int idx = index + (variant == SOUND_FILTERED ? leftScrollOff : rightScrollOff);
        var list = variant == SOUND_FILTERED ? filteredSounds : mutedSounds;
        if (idx >= list.size()) return Component.empty();
        return list.get(idx).right();
    }

    @Nullable
    public Identifier getSoundIdAt(int index, int variant) {
        int idx = index + (variant == SOUND_FILTERED ? leftScrollOff : rightScrollOff);
        var list = variant == SOUND_FILTERED ? filteredSounds : mutedSounds;
        if (idx >= list.size()) return null;
        return list.get(idx).left();
    }

    // ===== 输入 =====

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (this.minecraft != null && this.minecraft.options.keyInventory.matches(event)) {
            return this.getFocused() != null && this.getFocused().keyPressed(event);
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseInLeft(mouseX, mouseY)) {
            if (filteredSounds.size() > 8)
                leftScrollOff = (int) Mth.clamp(leftScrollOff - scrollY, 0, filteredSounds.size() - 7);
        } else if (mouseInRight(mouseX, mouseY)) {
            if (mutedSounds.size() > 8)
                rightScrollOff = (int) Mth.clamp(rightScrollOff - scrollY, 0, mutedSounds.size() - 7);
        }
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        isDraggingLeft = false;
        isDraggingRight = false;
        if (mouseInLeftSlider(event.x(), event.y()) && filteredSounds.size() > 8) isDraggingLeft = true;
        if (mouseInRightSlider(event.x(), event.y()) && mutedSounds.size() > 8) isDraggingRight = true;
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (isDraggingLeft) return dragSlider(event.y(), filteredSounds.size(), true);
        if (isDraggingRight) return dragSlider(event.y(), mutedSounds.size(), false);
        return super.mouseDragged(event, dragX, dragY);
    }

    private boolean dragSlider(double mouseY, int total, boolean isLeft) {
        int j = topPos + SCROLL_BAR_TOP;
        int k = j + SCROLL_BAR_HEIGHT;
        int dragMax = Math.max(total - 7, 0);
        float scroll = (float) ((mouseY - j - 13.5F) / ((k - j) - 27.0F));
        scroll = scroll * dragMax + 0.5F;
        if (isLeft) leftScrollOff = Mth.clamp((int) scroll, 0, dragMax);
        else rightScrollOff = Mth.clamp((int) scroll, 0, dragMax);
        return true;
    }

    // ===== 渲染 =====

    @Override
    public void extractRenderState(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(guiGraphics, mouseX, mouseY, partialTick);
        renderScroller(guiGraphics, leftPos + SCROLL_BAR_LEFT_X, topPos + SCROLL_BAR_TOP, filteredSounds.size(), leftScrollOff);
        renderScroller(guiGraphics, leftPos + SCROLL_BAR_RIGHT_X, topPos + SCROLL_BAR_TOP, mutedSounds.size(), rightScrollOff);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(guiGraphics, mouseX, mouseY, partialTick);
        guiGraphics.blit(RenderPipelines.GUI_TEXTURED,
                dev.dubhe.anvilcraft.constant.SharedTextures.bg("machine", "active_silencer"),
                leftPos, topPos, 0, 0, IMAGE_WIDTH, IMAGE_HEIGHT, 256, 256);
        guiGraphics.text(this.font, this.title,
                leftPos + (IMAGE_WIDTH - this.font.width(this.title)) / 2,
                dev.dubhe.anvilcraft.constant.Constant.SCREEN_TITLE_Y, 4210752, false);
    }

    private void renderScroller(GuiGraphicsExtractor guiGraphics, int posX, int posY, int totalCount, int scrollOff) {
        int items = totalCount + 1 - 8;
        if (items > 1) {
            int maxY = posY + SCROLL_BAR_HEIGHT - SCROLLER_HEIGHT;
            int scrollY = (int) (posY + (scrollOff / (float) totalCount) * SCROLL_BAR_HEIGHT);
            scrollY = Mth.clamp(scrollY, posY, maxY);
            guiGraphics.blit(RenderPipelines.GUI_TEXTURED,
                    dev.dubhe.anvilcraft.constant.SharedTextures.SMALL_MACHINE_SLIDER,
                    posX, scrollY, 0, 0, 5, 9, 10, 9);
        } else {
            guiGraphics.blit(RenderPipelines.GUI_TEXTURED,
                    dev.dubhe.anvilcraft.constant.SharedTextures.SMALL_MACHINE_SLIDER,
                    posX, posY, 0, 0, 5, 9, 10, 9);
        }
    }

    // ===== 区域检测 =====

    private boolean mouseInLeft(double mx, double my) {
        return mx >= leftPos + START_LEFT_X && mx <= leftPos + SCROLL_BAR_LEFT_X + SCROLL_BAR_WIDTH
                && my >= topPos + SCROLL_BAR_TOP && my <= topPos + SCROLL_BAR_TOP + SCROLL_BAR_HEIGHT;
    }

    private boolean mouseInRight(double mx, double my) {
        return mx >= leftPos + START_RIGHT_X && mx <= leftPos + SCROLL_BAR_RIGHT_X + SCROLL_BAR_WIDTH
                && my >= topPos + SCROLL_BAR_TOP && my <= topPos + SCROLL_BAR_TOP + SCROLL_BAR_HEIGHT;
    }

    private boolean mouseInLeftSlider(double mx, double my) {
        return mx >= leftPos + SCROLL_BAR_LEFT_X && mx <= leftPos + SCROLL_BAR_LEFT_X + SCROLL_BAR_WIDTH
                && my >= topPos + SCROLL_BAR_TOP && my <= topPos + SCROLL_BAR_TOP + SCROLL_BAR_HEIGHT;
    }

    private boolean mouseInRightSlider(double mx, double my) {
        return mx >= leftPos + SCROLL_BAR_RIGHT_X && mx <= leftPos + SCROLL_BAR_RIGHT_X + SCROLL_BAR_WIDTH
                && my >= topPos + SCROLL_BAR_TOP && my <= topPos + SCROLL_BAR_TOP + SCROLL_BAR_HEIGHT;
    }
}
